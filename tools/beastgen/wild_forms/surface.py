"""四足兽的硬边表面和双档 UV。作者坐标用格为单位，Y 朝上，Z 指向鼻尖。"""

import itertools
from collections import defaultdict
from dataclasses import dataclass
from types import SimpleNamespace

import numpy as np

from .. import cuboid
from . import ATLAS_SIZE

GUTTER = 1
DETAIL_MATERIALS = {"brow", "mask", "ear_in", "nose", "eyes", "chin", "socket"}


def _normal(a, b, c):
    ab, ac = b - a, c - a
    # 逐面调用；避免在小数组上反复扩展广播轴。
    v = np.array((ab[1] * ac[2] - ab[2] * ac[1], ab[2] * ac[0] - ab[0] * ac[2], ab[0] * ac[1] - ab[1] * ac[0]))
    length = np.linalg.norm(v)
    if length < 1e-9:
        raise ValueError(f"表面顶点共线：{a}, {b}, {c}")
    return v / length


@dataclass
class Panel:
    bone: str
    material: str
    points: np.ndarray
    normal: np.ndarray
    fine: bool
    light: float
    distant: bool


@dataclass(frozen=True)
class Region:
    """面在图集上的实际占位，包含防串色的边缘，供着色与 UV 检查共用。"""

    bone: str
    material: str
    x: int
    y: int
    width: int
    height: int

    @property
    def area(self):
        return np.s_[self.y : self.y + self.height, self.x : self.x + self.width]


def _section(row, axes, cut):
    """在截面上切出等宽斜边，正交轮廓供远景共用。"""
    center = np.asarray(row[:3], float)
    width, height = np.multiply(row[3:5], 0.5)
    if width <= 0 or height <= 0:
        raise ValueError(f"无效截面：{row}")
    bevel = min(width, height) * (row[5] if len(row) == 6 else cut)
    if bevel:
        a, b = 1 - bevel / width, 1 - bevel / height
        corners = ((-a, 1), (a, 1), (1, b), (1, -b), (a, -1), (-a, -1), (-1, -b), (-1, b))
    else:
        corners = ((-1, 1), (1, 1), (1, -1), (-1, -1))
    loop = np.tile(center, (len(corners), 1))
    loop[:, axes] += np.asarray(corners) * (width, height)
    return center, loop


@dataclass
class Island:
    axes: list
    depth: int
    offset: np.ndarray
    uv: np.ndarray
    width: int
    height: int
    density: float

    @classmethod
    def project(cls, face, density):
        # 选绝对值最大的法向分量作深度，避免窄斜面 UV 塌缩。
        depth = np.argmax(np.abs(face.normal))
        axes = [i for i in range(3) if i != depth]
        density = 16 if face.distant else density * (1.5 if face.material in DETAIL_MATERIALS else 1)
        uv = face.points[:, axes] * density
        offset = np.floor(uv.min(axis=0))
        uv -= offset
        w, h = np.maximum(1, np.ceil(uv.max(axis=0)).astype(int))
        return cls(axes, depth, offset, uv, w + 2 * GUTTER, h + 2 * GUTTER, density)

    def samples(self, face):
        """把每个纹素中心还原到静止体表。相邻表面按同一空间函数绘制花纹。"""
        v, u = np.mgrid[-GUTTER : self.height - GUTTER, -GUTTER : self.width - GUTTER]
        points = np.zeros((*u.shape, 3))
        points[:, :, self.axes[0]] = (u + 0.5 + self.offset[0]) / self.density
        points[:, :, self.axes[1]] = (v + 0.5 + self.offset[1]) / self.density
        n = face.normal
        points[:, :, self.depth] = (face.points[0] @ n - points @ n) / n[self.depth]
        return points


class Sculpt:
    def __init__(self, name, model):
        self.name = name
        self.model = model
        self.density = 40
        self.panels = []
        self.regions = []
        self.emission = {}
        self.samples = defaultdict(list)
        self._distant = False
        self.rest = model.rest_matrices()
        self.rig = getattr(model, "rig", None)
        if self.rig is None:
            # 老式四足兽在绑定姿势中已有肢体旋转。位置由原骨架反算，不乘渲染倍率。
            self.rig = SimpleNamespace(
                bones={
                    name: {"origin": (m[0][3] / 16, (24 - m[1][3]) / 16, -m[2][3] / 16)}
                    for name, m in self.rest.items()
                },
                distance=26,
            )

    def panel(self, bone, mat, corners, outward, *, fine=False, light=False):
        p = np.asarray(corners, float)
        a = _normal(p[0], p[1], p[2])
        b = _normal(p[0], p[2], p[3])
        if np.dot(a, b) < 0.999997:
            # 游戏双档只收共面四边形。对三角面拆分其对边，避免任一半退化。
            self._triangle(bone, mat, p[0], p[1], p[2], outward, fine, light)
            self._triangle(bone, mat, p[0], p[2], p[3], outward, fine, light)
            return
        if np.dot(a, outward) < 0:
            p = p[[0, 3, 2, 1]]
            a = -a
        strength = 0.32 if light else self.emission.get(mat, 0)
        self.panels.append(Panel(bone, mat, p, a, fine, strength, self._distant))

    def _triangle(self, bone, mat, a, b, c, outward, fine, light):
        self.panel(bone, mat, [a, b, (b + c) * 0.5, c], outward, fine=fine, light=light)

    def loft(self, bone, mat, rows, axis=2, cut=0.22, *, fine=False, cap=(True, True)):
        """沿轴连接各截面，行内依次给中心坐标、另两轴的全宽、可选的切角比例。"""
        if cut and not fine:
            self._distant = True
            scale = 1 - cut * 0.165
            coarse = [(*r[:3], r[3] * scale, r[4] * scale) for r in rows]
            self.loft(bone, mat, coarse, axis, 0, cap=cap)
            self._distant = False
            fine = True
        axes = [i for i in range(3) if i != axis]
        rings = [_section(row, axes, cut) for row in rows]
        for j, ((p, front), (q, back)) in enumerate(itertools.pairwise(rings)):
            if len(front) != len(back):
                raise ValueError(f"{self.name}/{bone} 相邻截面顶点数不同")
            style = mat[j] if isinstance(mat, list) else mat
            for i, (v, u) in enumerate(zip(front, back)):
                poly = [front[i - 1], v, u, back[i - 1]]
                direction = (poly[0] + v + u + poly[3]) * 0.25 - (p + q) * 0.5
                self.panel(bone, style, poly, direction, fine=fine)
        for enabled, index, neighbor in ((cap[0], 0, 1), (cap[-1], -1, -2)):
            if not enabled:
                continue
            center, loop = rings[index]
            outward = center - rings[neighbor][0]
            style = mat[index] if isinstance(mat, list) else mat
            if len(loop) == 4:
                self.panel(bone, style, loop, outward, fine=fine)
            else:
                for indices in ([7, 0, 1, 2], [7, 2, 3, 6], [6, 3, 4, 5]):
                    self.panel(bone, style, loop[indices], outward, fine=fine)

    def prism(self, bone, mat, polygon, back, *, fine=False):
        """把凸轮廓向背面挤出，适用于眉骨、耳廓、鳞甲等实心细节。"""
        p = np.asarray(polygon, float)
        q = p + back
        center = (p.mean(axis=0) + q.mean(axis=0)) / 2
        for ring, direction in ((p, -np.array(back)), (q, back)):
            if len(ring) == 4:
                self.panel(bone, mat, ring, direction, fine=fine)
            else:
                for i in range(1, len(ring) - 1):
                    self._triangle(bone, mat, ring[0], ring[i], ring[i + 1], direction, fine, False)
        for i in range(len(p)):
            face = [p[i - 1], p[i], q[i], q[i - 1]]
            self.panel(bone, mat, face, np.mean(face, axis=0) - center, fine=fine)

    def project(self):
        islands = [Island.project(face, self.density) for face in self.panels]
        rects = [(i, island.width, island.height) for i, island in enumerate(islands)]
        rects.sort(key=lambda r: (-r[2], -r[1]))
        packed = cuboid._skyline_pack(rects, ATLAS_SIZE)
        if not packed or packed[1] > ATLAS_SIZE:
            raise ValueError(f"{self.name}: 纹理超出 {ATLAS_SIZE}，请降低采样密度或简化网格")
        slots, _ = packed
        near, far = {}, {}
        for i, (face, island) in enumerate(zip(self.panels, islands)):
            x, y = slots[i]
            uv = (island.uv + [x + GUTTER, y + GUTTER]) / ATLAS_SIZE
            local = (face.points - self.rig.bones[face.bone]["origin"]) * (16, -16, -16)
            # 行向量右乘绑定旋转矩阵，等价于对列向量施加逆旋转。
            rotation = np.asarray(self.rest[face.bone])[:3, :3]
            quad = np.column_stack((local @ rotation, uv)).round(7).ravel().tolist()
            if face.distant:
                levels = (far,)
            elif face.fine:
                levels = (near,)
            else:
                levels = (near, far)
            for level in levels:
                part = level.setdefault(face.bone, {"bone": face.bone, "quads": [], "glow": []})
                if face.light:
                    part["glow"].append(len(part["quads"]))
                part["quads"].append(quad)
            region = Region(face.bone, face.material, x, y, island.width, island.height)
            self.regions.append(region)
            self.samples[face.material].append((region, island.samples(face), face.normal, face.light))
        count = sum(len(part["quads"]) for level in (near, far) for part in level.values())
        if not near or not far or count * 2 > 8192:
            raise ValueError(f"{self.name}: 双档表面缺失或三角形超限 ({count * 2})")
        self.surface = {
            "schema": 1,
            "id": self.model.id,
            "parts": list(near.values()),
            "far_parts": list(far.values()),
            "far_distance": self.rig.distance,
        }

    def _tiles(self, painter, channels, **kwargs):
        for material, tiles in self.samples.items():
            positions = np.concatenate([p.reshape(-1, 3) for _, p, _, _ in tiles])
            normals = np.concatenate([np.broadcast_to(n, p.shape).reshape(-1, 3) for _, p, n, _ in tiles])
            colors = painter(material, positions, normals, **kwargs)
            if colors.shape != (len(positions), channels) or colors.dtype != np.uint8:
                raise ValueError(f"{self.name}/{material}: 颜色应为每点 {channels} 个字节")
            start = 0
            for region, _, _, lit in tiles:
                end = start + region.width * region.height
                yield region.area, colors[start:end].reshape(region.height, region.width, channels), lit
                start = end

    def paint(self, painter, **options):
        skin = np.zeros((ATLAS_SIZE, ATLAS_SIZE, 4), np.uint8)
        glow = np.zeros_like(skin)
        for area, rgb, strength in self._tiles(painter, 3, **options):
            skin[area][..., :3] = rgb
            skin[area][..., 3] = 255
            if strength:
                glow[area][..., :3] = rgb * strength
                glow[area][..., 3] = 255
        return skin, glow

    def overlay(self, painter):
        rgba = np.zeros((ATLAS_SIZE, ATLAS_SIZE, 4), np.uint8)
        for area, tile, _ in self._tiles(painter, 4):
            rgba[area] = tile
        return rgba
