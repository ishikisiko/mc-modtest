"""将家具整件的像素木作切成施工格。整件先消隐，格边不长出剖面。"""
from __future__ import annotations

from collections import defaultdict
from itertools import product
from math import ceil
import struct

import numpy as np
from PIL import Image

# 作者坐标每格 32 分。缩放后保留 1/128 格，足以区分最细的半像素线脚。
UNIT = 128
FACE = struct.Struct('>5BH')
WOOD = ('wood_x', 'wood_y', 'wood_z')


def surfaces(voxels):
    """每个方向的平面先按同材质连片。轴 a 的两个切向依次为 a+1、a+2。"""
    for side in range(6):
        axis = side // 2
        plane = voxels.transpose(axis, (axis + 1) % 3, (axis + 2) % 3)
        skin = plane.copy()
        if side % 2:
            skin[:-1][plane[1:] != 0] = 0
        else:
            skin[1:][plane[:-1] != 0] = 0
        for layer in np.flatnonzero(skin.any(axis=(1, 2))).tolist():
            sheet = skin[layer]
            for u, v in np.argwhere(sheet).tolist():
                paint = int(sheet[u, v])
                if not paint:
                    continue
                end = v + 1
                while end < sheet.shape[1] and sheet[u, end] == paint:
                    end += 1
                stop = u + 1
                while stop < sheet.shape[0] and (sheet[stop, v:end] == paint).all():
                    stop += 1
                sheet[u:stop, v:end] = 0
                start = layer + side % 2
                low, high = [start, u, v], [start, stop, end]
                yield low[-axis:] + low[:-axis] + high[-axis:] + high[:-axis] + [side, paint - 1]


def rotate(boxes, size, turns):
    """正面朝 +Z，转一刻后朝 +X。全部格共用同一个旋转中心。"""
    for _ in range(turns):
        boxes[:, [0, 2, 3, 5]] = np.column_stack((
            boxes[:, 2], size[0] - boxes[:, 3], boxes[:, 5], size[0] - boxes[:, 0]))
        if boxes.shape[1] == 8:
            boxes[:, 6] = np.take([5, 4, 2, 3, 0, 1], boxes[:, 6])
        size = size[2], size[1], size[0]
    return boxes


def split_volumes(boxes):
    by_cell = defaultdict(list)
    for x, y, z, X, Y, Z in boxes.tolist():
        for i, j, k in product(range(x // UNIT, (X - 1) // UNIT + 1),
                               range(y // UNIT, (Y - 1) // UNIT + 1),
                               range(z // UNIT, (Z - 1) // UNIT + 1)):
            by_cell[i, j, k].append((
                max(x - i * UNIT, 0), max(y - j * UNIT, 0), max(z - k * UNIT, 0),
                min(X - i * UNIT, UNIT), min(Y - j * UNIT, UNIT), min(Z - k * UNIT, UNIT)))
    return by_cell


def collision(boxes):
    """小构件直接采用原盒；密集书页、织纹和铜饰按实际占据的分区合并。"""
    boxes = sorted(set(boxes))
    if len(boxes) <= 8:
        return [[n / 8 for n in box] for box in boxes]
    # 保留薄席、台面和灯柱的外缘，侧向 4 分、竖向 8 分；不填平桌底和架内的孔洞。
    unit = (32, 16, 32)
    mask = np.zeros((4, 8, 4), dtype=bool)
    for x, y, z, X, Y, Z in boxes:
        mask[x//32:(X+31)//32, y//16:(Y+15)//16, z//32:(Z+31)//32] = True
    result = []
    for x, y, z in np.argwhere(mask).tolist():
        if not mask[x, y, z]:
            continue
        X, Y, Z = x + 1, y + 1, z + 1
        while X < 4 and mask[X, y, z]:
            X += 1
        while Z < 4 and mask[x:X, y, Z].all():
            Z += 1
        while Y < 8 and mask[x:X, Y, z:Z].all():
            Y += 1
        mask[x:X, y:Y, z:Z] = False
        lo = [p * step for p, step in zip((x, y, z), unit)]
        hi = [p * step for p, step in zip((X, Y, Z), unit)]
        inside = [b for b in boxes if all(b[a] < hi[a] and b[a+3] > lo[a] for a in range(3))]
        low = [max(lo[a], min(b[a] for b in inside)) / 8 for a in range(3)]
        high = [min(hi[a], max(b[a+3] for b in inside)) / 8 for a in range(3)]
        result.append(low + high)
    return result


class Piece:
    def __init__(self, variant):
        colors = {}
        parts = []
        for *bounds, material, color in variant['boxes']:
            index = colors.setdefault((material, color), len(colors) + 1)
            parts.append([*bounds, index])
        self.paints = list(colors)
        boxes = np.array(parts, dtype=np.int32)
        if boxes.shape[1] != 7 or (boxes[:, 3:6] <= boxes[:, :3]).any():
            raise ValueError('家具盒体尺寸无效')
        origin = boxes[:, :3].min(axis=0)
        self.span = boxes[:, 3:6].max(axis=0) - origin
        if origin[1] != 0 or self.span.max() > 512:
            raise ValueError('家具原点或范围异常')
        self.boxes = boxes[:, :6] - np.tile(origin, 2)
        voxels = np.zeros(self.span, dtype=np.uint16)
        for (x, y, z, X, Y, Z), paint in zip(self.boxes, boxes[:, 6]):
            voxels[x:X, y:Y, z:Z] = paint
        self.faces = np.array(list(surfaces(voxels)), dtype=np.int32)

    def tiles(self, scale, turns, palette, atlas, light_level):
        if not 0.5 <= scale <= 3 or turns not in range(4):
            raise ValueError('家具缩放或方向无效')
        size = tuple(UNIT * ceil(n * scale / 32 - 1e-7) for n in self.span)
        margin = (np.array(size) - self.span * (scale * 4)) / 2
        margin[1] = 0

        def fit(raw):
            parts = raw.copy()
            parts[:, :6] = np.rint(parts[:, :6] * (scale * 4) + np.tile(margin, 2))
            return rotate(parts, size, turns)

        bodies = split_volumes(fit(self.boxes))
        pigments = [atlas.paint(kind, color[1:] if color.startswith('#') else palette[color],
                                turns, axis) for axis in range(3) for kind, color in self.paints]
        cells = defaultdict(bytearray)
        lamps = set()
        for x, y, z, X, Y, Z, side, material in fit(self.faces).tolist():
            a = side // 2
            u, v = (a+1) % 3, (a+2) % 3
            start, stop = (x, y, z), (X, Y, Z)
            tile = [0, 0, 0]
            # 正向的末面属于分界线左侧的格，负向的起面属于右侧。
            tile[a] = (start[a] - side % 2) // UNIT
            pos = [0, 0, 0]
            pos[a] = start[a] - tile[a] * UNIT
            tex = pigments[a * len(self.paints) + material]
            for i in range(start[u] // UNIT, (stop[u] - 1) // UNIT + 1):
                tile[u] = i
                pos[u] = max(0, start[u] - i * UNIT)
                width = min(UNIT, stop[u] - i * UNIT) - pos[u]
                for j in range(start[v] // UNIT, (stop[v] - 1) // UNIT + 1):
                    tile[v] = j
                    pos[v] = max(0, start[v] - j * UNIT)
                    height = min(UNIT, stop[v] - j * UNIT) - pos[v]
                    key = tuple(tile)
                    cells[key].extend(FACE.pack(*pos, width, height, (side << 10) | tex))
                    if tex & 8192:
                        lamps.add(key)
        if not cells.keys() <= bodies.keys():
            raise ValueError('家具外表面超出碰撞体')
        for cell, boxes in sorted(bodies.items()):
            profile = collision(boxes)
            yield cell, profile, light_level if cell in lamps else 0, bytes(cells[cell])


def grain(kind, color):
    """32 像素单元含四周各 4 像素的延边，远处 mipmap 不会串色。"""
    rgb = np.array(list(bytes.fromhex(color)))
    rng = np.random.default_rng(int(color, 16))
    noise = rng.normal(size=(24, 24))
    y, x = np.mgrid[:24, :24]
    if kind in ('grain_u', 'grain_v'):
        # 平行木纹和几道不规则的木节。木纹方向随构件及摆放朝向变化。
        row = rng.normal(size=24)
        y1 = y + np.rint(np.exp(-((x - 8)**2 + (y - 15)**2 * 4) / 26) * 2).astype(int)
        tone = noise * 2.3 + row[y1 % 24] * 5.4 + rng.normal(size=(24, 5))[y, x//5] * 3.7
        if kind == 'grain_v':
            tone = tone.T
    elif kind == 'end':
        tone = noise * 3.4 + np.sin(np.hypot(x - 15, y - 9) * 2) * 3
    elif kind in ('bamboo', 'silk'):
        tone = noise * 2.3 + ((x + y) % 2 - .5) * 5
        if kind == 'bamboo':
            tone += ((x//3 + y//2) % 2 - .5) * 11
    elif kind == 'stone':
        tone = noise * 4 + rng.normal(size=(8, 8))[y//3, x//3] * 5
    elif kind in ('metal', 'glaze', 'light', 'paper'):
        tone = noise * 2 + (np.sin((x+y)*.45)*3 if kind == 'metal' else 0)
    else:
        raise ValueError('未识别的家具材质：' + kind)
    pixels = np.clip(rgb + np.rint(tone)[:, :, None], 0, 255).astype(np.uint8)
    return np.pad(pixels, ((4, 4), (4, 4), (0, 0)), mode='edge')


class Atlas:
    def __init__(self):
        self.colors = {}

    def paint(self, kind, color, turns, axis):
        if kind in WOOD:
            along = WOOD.index(kind)
            if turns % 2:
                along = 2 - along
            kind = ('end', 'grain_u', 'grain_v')[(along - axis) % 3]
        index = self.colors.setdefault((kind, color), len(self.colors))
        if index >= 1024:
            raise ValueError('家具材质超过 32 × 32 色格')
        return index | (8192 if kind == 'light' else 0)

    def write(self, path):
        atlas = Image.new('RGB', (1024, 1024))
        for (kind, color), i in self.colors.items():
            pixels = grain(kind, color)
            atlas.paste(Image.fromarray(pixels), (32 * (i % 32), 32 * (i // 32)))
        path.parent.mkdir(parents=True, exist_ok=True)
        atlas.save(path)
