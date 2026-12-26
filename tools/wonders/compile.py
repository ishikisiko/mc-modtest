"""把通天之阶编成游戏逐列读取的施工数据。细构件并入古迹的构件库，不另开方块。

山体按列行程编码。山脚外另存一圈地面高和到山脚的距离，地形、群系和山路都从这两张图取边界。
"""

from __future__ import annotations

import gzip
import hashlib
from dataclasses import dataclass

import numpy as np

from tools.dungeons import components
from tools.dungeons.geometry import PALETTE
from tools.tianheng.components import DATA, encode

from . import heaven_stair as design

BASE = DATA / "worldplan"
# 山脚外的接坡宽度。INSIDE 起的数值表示列在山体内，减去 INSIDE 为到山脚的距离。
MARGIN, FAR, INSIDE = 64, 127, 128
AIR = "minecraft:air"
WATER = ("water", "stream", "pond")
STONE = {"rock": "minecraft:stone", "rock2": "minecraft:tuff", "crag": "minecraft:andesite"}
GROWTH = [(0.17, "short_grass"), (0.20, "fern"), (0.208, "azure_bluet"), (0.214, "oxeye_daisy"), (0.218, "cornflower")]


@dataclass
class Stair:
    scene: design.World
    parts: dict
    plantings: list

    @property
    def bank(self):
        return {profile for profile, _ in self.parts.values()}

    @property
    def roles(self):
        used = {PALETTE[n][0] for n in np.unique(self.scene.cells & 255) if n}
        return used - components.NATURAL.keys()


def load():
    scene = design.build(False)
    dressed = design.PEOPLE | design.CLOUD
    scene.cells[(scene.cells & dressed) > 0] = 0
    # 水沫在网页里是贴片，游戏里的水自己会流。
    scene.parts = [
        p for p in scene.parts if not p[0] & dressed and PALETTE[p[0] & 255][0] != "foam"
    ]
    # 不交给古迹的静态树模型合并器，避免它把根位提前烘成原木和树叶。
    plantings, scene.plantings = scene.plantings, []
    return Stair(scene, components.profiles(scene), plantings)


def outline(alive):
    """外扩后的地面高度范围内，每一列到山脚线的直线距离。"""
    def distance(mask):
        far = 1 << 14
        row = np.where(mask, 0, far)
        for order in (range(1, mask.shape[1]), range(mask.shape[1] - 2, -1, -1)):
            step = 1 if order.step > 0 else -1
            for x in order:
                row[:, x] = np.minimum(row[:, x], row[:, x - step] + 1)
        square = np.minimum(row, far).astype(np.int64) ** 2
        best = square.copy()
        for dz in range(1, FAR):
            best[dz:] = np.minimum(best[dz:], square[:-dz] + dz * dz)
            best[:-dz] = np.minimum(best[:-dz], square[dz:] + dz * dz)
        return np.sqrt(best)

    outside, inside = distance(alive), distance(~alive)
    return np.where(
        alive,
        INSIDE + np.clip(np.rint(inside), 0, 127),
        np.where(outside > MARGIN, FAR, np.clip(np.rint(outside), 1, MARGIN)),
    ).astype(np.uint8)


def skirt(ground):
    """山脚线的地面高向外延伸，越远越平均，接坡时不带出山脚的锯齿。"""
    heights = np.pad(ground.astype(float), MARGIN)
    for _ in range(MARGIN * 2):
        known = heights > 0
        count, total = np.zeros_like(heights), np.zeros_like(heights)
        for axis in (0, 1):
            for delta in (-1, 1):
                near = np.roll(heights, delta, axis)
                count += near > 0
                total += near
        fresh = ~known & (count > 0)
        if not fresh.any():
            break
        heights[fresh] = total[fresh] / count[fresh]
    return np.rint(heights).astype(np.uint8)


def pour(scene, states, code):
    """静水、溪阶和瀑布换成可以自己站住的原版水：落差处有流水，水边不留缺口。"""
    source, low = code("minecraft:water"), code("minecraft:water[level=1]")
    falling = code("minecraft:water[level=8]")
    role = scene.cells & 255
    wet = np.isin(role, [design.MATERIAL[m] for m in WATER])
    at = lambda x, y, z: (y, z - scene.z0, x - scene.x0)  # noqa: E731
    lip, pool = design.G + 113, design.G + 3
    face = 111
    sheet = np.zeros_like(wet)
    for x in range(design.SPRING - 3, design.SPRING + 4):
        top = lip - [0, 0, 26, 61][abs(x - design.SPRING)]
        sheet[at(x, slice(pool + 1, top + 1), face)] = True
    still = wet & ~sheet
    states[wet] = 0
    states[still] = source
    for x in range(design.SPRING - 3, design.SPRING + 4):
        d = abs(x - design.SPRING)
        top = lip - [0, 0, 26, 61][d]
        states[at(x, slice(pool + 1, top), face)] = falling
        states[at(x, top, face)] = low
        states[at(x, pool, face)] = source
        still[at(x, pool, face)] = True
        if d > 1:
            # 两侧较低的水帘从岩缝里出水，泉眼四周必须是实石。
            for spot in [(x, top, face + 1), (x, top - 1, face + 1), (x, top + 1, face + 1),
                         (x, top, face + 2), (x - 1, top, face + 1), (x + 1, top, face + 1)]:
                if states[at(*spot)] == 0:
                    states[at(*spot)] = code("minecraft:stone")
            states[at(x, top, face + 1)] = source
    banks = 0
    steps = 0
    grass, stone = code("minecraft:grass_block"), code("minecraft:stone")
    for y, z, x in np.argwhere(still):
        for dz, dx in ((0, 1), (0, -1), (1, 0), (-1, 0)):
            a, b = z + dz, x + dx
            if not (0 <= a < states.shape[1] and 0 <= b < states.shape[2]) or states[y, a, b]:
                continue
            if y and still[y - 1, a, b]:
                states[y, a, b] = low
                steps += 1
            else:
                states[y, a, b] = stone if states[y + 1, a, b] else grass
                banks += 1
    print(f"通天之阶的溪水：{int(still.sum())} 格静水，{steps} 格流水，补岸 {banks} 格")


def grow(scene, states, code, shape):
    """山上的草坡长草，石面和铺过的地方不长。"""
    tall = {limit: code("minecraft:" + name) for limit, name in GROWTH}
    turf = [code(components.solid_state(m)) for m in ("grass", "moss")]
    rng = np.random.default_rng(29)
    luck = rng.random(states.shape[1:])
    z, x = np.mgrid[scene.z0 : scene.z1 + 1, scene.x0 : scene.x1 + 1].astype(float)
    luck = np.clip(luck - design.noise(x, z, 9, 61) * 0.09, 0, 1)
    top = scene.terrain.astype(int)
    for z, x in np.argwhere(shape >= INSIDE):
        y = top[z, x]
        if not y or y + 1 >= scene.h or states[y, z, x] or states[y - 1, z, x] not in turf:
            continue
        for limit, state in tall.items():
            if luck[z, x] < limit:
                states[y, z, x] = state
                break


def write(out, stair, indices):
    scene = stair.scene
    palette = {AIR: 0}

    def code(name):
        return palette.setdefault(name, len(palette))

    mapping = np.zeros(256, dtype=np.uint16)
    for key in np.unique(scene.cells & 255):
        if key:
            role = PALETTE[key][0]
            mapping[key] = code(STONE.get(role) or components.solid_state(role))
    states = mapping[scene.cells & 255]
    for (x, y, z), (profile, turn) in sorted(stair.parts.items()):
        states[y, z - scene.z0, x - scene.x0] = code(components.carved_state(indices[profile], turn, len(indices)))
    pour(scene, states, code)
    alive = scene.terrain > 0
    # 山脚线以外不施工，细碎草丛除外。
    loose = {PALETTE[n][0] for n in np.unique((scene.cells & 255)[:, ~alive]) if n}
    if loose - {"sprig", "fern", "bush"} or any(
        not alive[z - scene.z0, x - scene.x0] for x, _, z in stair.parts
    ):
        raise ValueError(("山脚线以外有悬空的构件", loose))
    states[:, ~alive] = 0
    shape = outline(np.pad(alive, MARGIN))
    core = shape[MARGIN:-MARGIN, MARGIN:-MARGIN]
    # 只存根位。上方已有屋檐、牌楼或步道的位置不挪走建筑去种树。
    trees = {}
    for x, y, z, _, kind, _ in stair.plantings:
        u, v = x - scene.x0, z - scene.z0
        if not alive[v, u] or y < 1 or not states[y-1, v, u] or states[y:y+7, v, u].any():
            continue
        feature = {"pine": "spruce", "gold": "birch", "red": "cherry"}.get(kind, "oak")
        trees[x, z] = [int(x), int(y), int(z), "minecraft:" + feature]
    grow(scene, states, code, core)

    height, depth, width = states.shape
    grid = np.pad(states.transpose(1, 2, 0).reshape(-1, height).astype(np.int32), ((0, 0), (1, 1)))
    filled = grid > 0
    first = np.argmax(filled, axis=1)
    last = height + 1 - np.argmax(filled[:, ::-1], axis=1)
    level = np.arange(height + 2)
    grid[(level < first[:, None]) | (level > last[:, None]) | ~filled.any(axis=1)[:, None]] = -1
    flat = grid.ravel()
    begin = np.flatnonzero(np.r_[True, flat[1:] != flat[:-1]] | (np.arange(flat.size) % (height + 2) == 0))
    length = np.diff(np.r_[begin, flat.size])
    keep = flat[begin] >= 0
    begin, length = begin[keep], length[keep]
    count = np.bincount(begin // (height + 2), minlength=grid.shape[0])
    if length.max() > 255 or count.max() > 255 or len(palette) > 65535:
        raise ValueError("山体施工列超出编码范围")
    runs = np.empty((len(begin), 3), dtype=np.uint8)
    runs[:, 0], runs[:, 1], runs[:, 2] = flat[begin] >> 8, flat[begin] & 255, length
    start = np.where(filled.any(axis=1), first - 1, 0).astype(np.uint8)
    ground = skirt(scene.terrain)
    raw = b"".join(a.tobytes() for a in (ground, shape, start, count.astype(np.uint8), runs))
    out.put(BASE / "heaven_stair.bin.gz", gzip.compress(raw, compresslevel=6, mtime=0))
    _, _, gate = design.route()[0][0]
    summit = next(t for t in design.TERRACES if t["n"] == 9)
    meta = encode(dict(
        schema=1, name=scene.title, origin=[scene.x0, scene.z0], size=[width, height, depth], margin=MARGIN,
        foot=design.G, gate=[0, design.G, int(np.flatnonzero(alive[:, -scene.x0])[0]) + scene.z0],
        summit=[0, design.G + summit["e"], summit["arena"][1]],
        arenas=[dict(name=t["name"], center=[t["arena"][0], design.G + t["e"], t["arena"][1]], radius=t["arena"][2])
                for t in design.TERRACES if "arena" in t],
        trees=list(trees.values()), palette=list(palette), runs=len(runs), columns_sha256=hashlib.sha256(raw).hexdigest(),
    ))
    out.put(BASE / "heaven_stair.json", meta)
    print(f"通天之阶 {width}×{depth}，{len(runs)} 段，{int((states > 0).sum())} 格，{len(palette)} 种状态，镇口 z={gate}")
    return hashlib.sha256(meta).hexdigest()
