"""南疆落翎洲：水道环绕可以交手的硬地，苇丛和石脊沿外圈分布。"""

import itertools
from math import cos, pi, sin

from .. import craft
from ..geometry import noise, octdist
from .common import REST, TAU, landscape, rim

Y = 14


def on_bank(x, z):
    return octdist((x + 0.5) * 0.89, z + 0.5) <= 25 + 2.4 * noise(x, z, 5)


def fringe(original, changed, flat):
    """战斗区以外的草岸才长苇丛。沿水线成片分布，给石拱、栈桥和拾翎入口留空。"""
    x0, x1, z0, z1 = flat
    for x in range(-32, 32):
        for z in range(-28, 28):
            if x0 <= x <= x1 and z0 <= z <= z1 or abs(x) < 5 and z < 0 or not on_bank(x, z):
                continue
            if any((x, y, z) in original for y in (-1, 0, 1)):
                continue
            patch = noise(x, z, 3.8, 46)
            if patch < -0.32:
                original[x, -1, z] = changed[x, -1, z] = "moss"
            if patch + noise(x, z, 1, 60) < 0.45:
                continue
            if patch > 0.3:
                original[x, 0, z] = changed[x, 0, z] = "rush_bottom"
                original[x, 1, z] = changed[x, 1, z] = "rush_top"
            else:
                original[x, 0, z] = changed[x, 0, z] = "bank_grass" if patch >= 0 else "bank_fern"


def stone_eye(g, x, y, z, h):
    # 立石图案和尾羽的眼斑方向相同。
    for m, dy, w, d in [("rock2", -0.65, 2.8, 1.9), ("alga", 0.25, 2.33, 1.54), ("jade2", 0.58, 2.04, 1.48)]:
        g.box(m, x, y + dy, z, w, h - dy, d)
    for m, dy, w, n in [
        ("sandstone", 0.11, 2.53, 0.32),
        ("border", 0.45, 2.36, 0.26),
        ("jade", h - 0.8, 2.33, 0.68),
        ("oldgold", h - 0.12, 2.18, 0.16),
        ("moss", h + 0.05, 1.95, 0.35),
    ]:
        g.box(m, x, y + dy, z, w, n, 1.82)
    for i, (color, s) in enumerate(
        [("border", 1), ("oldgold", 0.79), ("ink", 0.66), ("jade", 0.45), ("glint", 0.22)]
    ):
        v = y + h - 2.41 + 0.035 * i
        g.box(color, x, v - s * 0.62, z - 0.85 - 0.067 * i, 1.42 * s, 1.36 * s, 0.12)
        g.box(color, x, v - 0.85 * s, z - 0.85 - 0.067 * i, 0.82 * s, 1.81 * s, 0.12)
    for side in [-1, 1]:
        g.box("goldchain", x + side * 0.83, y + 0.5, z - 0.83, 0.08, h - 1.25, 0.13)
        craft.vine(g, x + side * 0.97, y + h, z - 0.98, 2 + g.rng.randrange(2))


def field(g):
    # 中心平地的旧石板从主色过渡到外圈草甸，盘羽图案在面层内。
    for t in range(16):
        a = TAU * t / 16

        def p(u, v, a=a):
            return (-0.5 + u * cos(a) - v * sin(a), Y + 0.018, -0.5 + u * sin(a) + v * cos(a))

        for sign in (-1, 1):
            edge = [(2.1, 0), (5.5, 0.55), (8.4, 1.36), (10.2, 0.9), (11.71, 0)]
            for (d, b), (e, c) in itertools.pairwise(edge):
                g.beam("ashlar", p(d, sign * b), p(e, sign * c), 0.021, 0.13)
        for j, (r, m) in enumerate([(0.75, "jade"), (0.46, "sandstone")]):
            a1 = p(8.72 - r, 0)
            a2 = p(8.72, r * 0.66)
            a3 = p(8.72 + r, 0)
            a4 = p(8.72, -r * 0.66)
            for f, b in [(a1, a2), (a2, a3), (a3, a4), (a4, a1)]:
                g.beam(m, f, b, 0.021, 0.14)
    for r, m in [(1.94, "oldgold"), (2.3, "jade"), (12.7, "ashlar"), (13.21, "jade3")]:
        rim(g, m, -0.5, Y, -0.5, r, 0.13, 0.024, 32, pi / 32)
    for i in [-1, 1]:
        for t, (x, z, h) in enumerate(
            [(24, -9, 5.6), (24, 5, 4.2), (19, 20.98, 6.6), (10, 23, 4.5), (6, -23, 4.86)]
        ):
            stone_eye(g, i * x - 0.5, Y, z, h + g.rng.uniform(-0.57, 0.67))
    for k in range(16):
        z = -42 + k * 1.06
        g.box("harbor", -0.5, Y - 0.25, z, 4.67, 0.26, 1.013)
        if k % 3 == 0:
            for s in [-1, 1]:
                g.box("bark", -0.5 + s * 2.21, Y - 3, z, 0.34, 3.53, 0.34)
                g.box("twine", -0.5 + s * 2.21, Y + 0.2, z, 0.43, 0.19, 0.43)
    for x, z, d in [(-30, -1, 1), (29, -16, -1), (-30, 16, 1), (29, 14, -1)]:
        # 雨林边缘盘曲的石拱与垂藤
        for k in range(15):
            q = k / 14
            xx = x + d * 3.82 * sin(pi * q)
            zz = z - 6 + q * 11.22
            y = Y - 1 + 6.41 * sin(pi * q)
            g.box("alga", xx, y - 0.7, zz, 1.97, 2.58, 1.39)
            g.box("moss", xx, y + 1.81, zz, 2.08, 0.41, 1.41)
            if k % 2 == 1:
                craft.vine(g, xx + 0.81 * d, y + 1.75, zz - 0.8, 2 + g.rng.randrange(3))


def build():
    g = landscape("que", "照魄孔雀", 78, 83, 850)
    # 岛心石坪以外沿用泥岸和苇沼，不复制预览中的山林。
    for x in range(-20, 20):
        for z in range(-20, 20):
            r = octdist((x + 0.5) * 0.92, z + 0.5)
            if r < 18.34:
                g.set("sandstone" if r >= 17.2 else "paving" if r >= 16.05 else "slab", x, Y - 1, z)
    field(g)
    # 栈桥尽头的金翎。开战时由施工差分移除。
    with g.layer(REST):
        x, z = -2.2, -25
        g.beam("oldgold", (x, Y, z), (x - 0.7, Y + 2.1, z), 0.16, 0.15)
        for j in range(4):
            for sign in (-1, 1):
                g.beam(
                    "brassband",
                    (x - 0.11 * j, Y + 0.33 * j, z),
                    (x - 0.11 * j + 0.42 * sign, Y + 0.47 + 0.33 * j, z),
                    0.17,
                    0.13,
                )
        for i, (m, size) in enumerate([("oldgold", 0.84), ("jade2", 0.65), ("ink", 0.44), ("glint", 0.24)]):
            g.box(m, x - 0.6, Y + 1.93 - size / 2, z - 0.06 * i, size, size, 0.16)
    return g
