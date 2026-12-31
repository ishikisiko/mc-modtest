"""九尾妖狐的可编辑网格。坐标 X 指向尾根，Y 向上，Z 为近侧。"""

from functools import lru_cache
from math import cos, pi, sin

import numpy as np

X, Y, Z = np.eye(3)
ZERO = np.zeros(3)
WHITE = "fff7ee"
SILK = "ede6ef"
PEARL = "d9d2e2"
VIOLET = "b5a7c1"
ICE = "e2e4f4"
SHADOW = "928298"
WINE = "6a213f"
RED = "c53349"

SOLID, FUR, TUFT, BRUSH, SILVER, VELVET, LIGHT = range(7)


def vec(v):
    return np.array(v, dtype=float)


def normalized(v):
    length = float(np.sqrt(v @ v))
    if length < 1e-9:
        raise ValueError(f"不能归一化：{v}")
    return v / length


def cross(a, b):
    return np.array([a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]])


def tangent(vectors):
    return vectors / np.linalg.norm(vectors, axis=-1, keepdims=True).clip(1e-10)


def lerp(a, b, f):
    return a + (b - a) * f


def ease(t):
    t = min(max(t, 0.0), 1.0)
    return t * t * (3.0 - 2.0 * t)


def fade(t, a, b):
    return ease((t - a) / (b - a))


def basis(axis, up):
    first = normalized(axis)
    third = normalized(cross(first, up))
    return np.column_stack((first, cross(third, first), third))


def transform(R, t):
    return np.column_stack((R, t))


def anchor(rotation, home, target):
    return transform(rotation, target - rotation @ home)


def apply(mat, p):
    return mat[:, :3] @ p + mat[:, 3]


def rot_x(a):
    s, c = sin(a), cos(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def rot_y(a):
    s, c = sin(a), cos(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])


def rot_z(a):
    s, c = sin(a), cos(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def spline(points, t):
    # 非循环的 Catmull–Rom。调用者用开放的首末点定义羽尖切线。
    path = np.asarray(points, float)
    u = np.clip(t, 0.0, 1.0) * (len(path) - 1)
    i = min(int(u), len(path) - 2)
    f = u - i
    p, q = path[i : i + 2]
    b = path[i - 1] if i else 2 * p - q
    r = path[i + 2] if i + 2 < len(path) else 2 * q - p
    return p + 0.5 * f * (q - b + f * (2 * b - 5 * p + 4 * q - r + f * (3 * (p - q) + r - b)))


def sweep_frames(points, hint):
    axes = tangent(np.gradient(points, axis=0))
    us, vs = [], []
    for axis in axes:
        v = normalized(cross(axis, hint))
        hint = cross(v, axis)
        us.append(hint)
        vs.append(v)
    return np.asarray(us), np.asarray(vs)


def blend(a, b, f):
    return a, b, max(0.0, min(1.0, f))


def along(joints, t):
    u = max(0.0, min(1.0, t)) * (len(joints) - 1)
    i = min(int(u), len(joints) - 2)
    return blend(joints[i], joints[i + 1], u - i)


@lru_cache(None)
def hex_color(value):
    return np.frombuffer(bytes.fromhex(value), dtype="u1").astype(float)


def rgb(v):
    return hex_color(v) if isinstance(v, str) else np.asarray(v, float)


def tint(a, b, amount):
    return lerp(rgb(a), rgb(b), amount)


class Mesh:
    def __init__(self):
        self.vertices = []
        self.faces = []
        self.mats = []
        self.bones = {}
        self.groups = {}
        self.active = "body"
        self.legs = []
        self.tails = {}

    def group(self, name):
        self.active = name
        self.groups.setdefault(name, [])

    def joint(self, name):
        return self.bones.setdefault(name, len(self.bones))

    def vertex(self, p, joint, color, u=0.5, v=0.5):
        i = len(self.vertices)
        a, b, f = (joint, joint, 0.0) if isinstance(joint, str) else joint
        self.vertices.append((*p, u, v, *rgb(color), self.joint(a), self.joint(b), f))
        return i

    def tri(self, a, b, c, mat):
        self.faces.append((a, b, c))
        self.mats.append(mat)
        self.groups.setdefault(self.active, []).append(len(self.faces) - 1)

    def quad(self, a, b, c, d, mat):
        self.tri(a, b, c, mat)
        self.tri(a, c, d, mat)

    def patch(self, points, joint, color, mat=SOLID):
        # 凸多边形首尾连贯；眉弧等狭长形状使用 ribbon。
        verts = [self.vertex(p, joint, color) for p in points]
        for i in range(2, len(verts)):
            self.tri(verts[0], verts[i - 1], verts[i], mat)

    def ribbon(self, pairs, joint, color, mat=SOLID):
        previous = None
        for i, (a, b) in enumerate(pairs):
            t = i / (len(pairs) - 1)
            col = color(t) if callable(color) else color
            row = [self.vertex(p, joint, col, t, v) for p, v in ((a, 0), (b, 1))]
            if previous is not None:
                self.quad(previous[0], previous[1], row[1], row[0], mat)
            previous = row

    def rings(self, sections, joints, colors, mat=FUR, *, us=None, phase=0.0, cap=True, value=None):
        count = len(sections[0])
        if us is None:
            us = np.linspace(0, 1, len(sections))
        last = None
        for i, (section, joint, col, u) in enumerate(zip(sections, joints, colors, us, strict=True)):
            row = []
            for k in range(count + 1):
                v = k / count
                color = rgb(col)
                if value is not None:
                    color = value(color, i, k % count, u, v)
                row.append(self.vertex(section[k % count], joint, color, u, v + phase))
            if last is not None:
                for a in range(count):
                    self.quad(last[a], last[a + 1], row[a + 1], row[a], mat)
            if cap and i in (0, len(sections) - 1):
                for k in range(1, count - 1):
                    if i == 0:
                        self.tri(row[0], row[k + 1], row[k], mat)
                    else:
                        self.tri(row[0], row[k], row[k + 1], mat)
            last = row

    def tube(
        self,
        points,
        widths,
        depths,
        axis,
        joints,
        colors,
        mat=FUR,
        *,
        sides=10,
        fixed=None,
        cut=1.0,
        phase=0.0,
        cap=True,
        value=None,
        us=None,
    ):
        points = np.asarray(points, float)
        if fixed is None:
            left, up = sweep_frames(points, vec(axis))
        else:
            left = np.repeat([vec(axis)], len(points), 0)
            up = np.repeat([vec(fixed)], len(points), 0)
        ang = 2 * pi * np.arange(sides) / sides
        powers = lambda x: np.sign(x) * np.abs(x) ** cut
        u = np.outer(widths, powers(np.cos(ang)))
        v = np.outer(depths, powers(np.sin(ang)))
        sections = points[:, None, :] + u[:, :, None] * left[:, None, :] + v[:, :, None] * up[:, None, :]
        if isinstance(joints, (str, tuple)):
            joints = [joints] * len(points)
        if isinstance(colors, str):
            colors = [colors] * len(points)
        self.rings(sections, joints, colors, mat, us=us, phase=phase, cap=cap, value=value)

    def lock(self, path, width, depth, normal, joint, colors=None, *, mat=TUFT, form=None):
        """三维弧形毛束：横截面有主脊、背腹和薄缘，尖端顺毛流回挑。"""
        path = vec(path)
        n = len(path)
        if n < 6 and not self.active.startswith("tail_"):
            path = np.array([spline(path, t) for t in np.linspace(0, 1, n + 2)])
            n = len(path)
        if form is None:
            form = np.interp(
                np.linspace(0, 1, n), [0, 0.21, 0.39, 0.61, 0.8, 1], [0.046, 0.85, 1.0, 0.762, 0.355, 0.016]
            )
        varying = callable(joint)
        colors = colors if colors is not None else [VIOLET, PEARL, SILK, WHITE]

        def gradient(t):
            pos = t * (len(colors) - 1)
            index = min(int(pos), len(colors) - 2)
            return tint(colors[index], colors[index + 1], pos - index)

        # 第一个轴垂直于毛流并沿毛束的宽度；脊朝面向外部的方向。
        normals = vec(normal)
        if normals.ndim == 1:
            normals = np.tile(normals, (n, 1))
        dirs = tangent(np.gradient(path, axis=0))
        across = tangent(np.cross(normals, dirs))
        up = np.cross(dirs, across)
        profile = vec([(1.0, 0), (0.24, 1.0), (-0.64, 0.56), (-1.0, -0.08), (-0.18, -0.65), (0.69, -0.47)])
        sections = path[:, None, :] + np.asarray(form)[:, None, None] * (
            width * across[:, None, :] * profile[None, :, 0, None]
            + depth * up[:, None, :] * profile[None, :, 1, None]
        )
        t = np.linspace(0, 1, n)
        joints = [joint(f) if varying else joint for f in t]
        self.rings(
            sections,
            joints,
            [gradient(f) for f in t],
            mat,
            value=lambda c, i, j, u, v: c * (0.986, 1.035, 0.996, 0.953, 0.825, 0.86)[j],
            cap=True,
        )

    def export(self):
        v = vec(self.vertices)
        faces = np.asarray(self.faces, dtype=int)
        assert len(v) < 65536 and np.all(np.isfinite(v))
        triangles = v[faces, :3]
        area = np.linalg.norm(
            np.cross(triangles[:, 1] - triangles[:, 0], triangles[:, 2] - triangles[:, 0]), axis=1
        )
        assert area.min() > 1e-11, (area.min(), triangles[area.argmin()])
        return v.astype("<f4"), faces.astype("<u2"), np.asarray(self.mats, dtype="u1")
