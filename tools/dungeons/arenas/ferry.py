"""悬棺渡。绞盘、悬棺和石锚都在渡台两侧，台心留给冲阵。"""

from math import cos, pi, sin

from .. import craft
from ..geometry import noise
from .common import ACTIVE, REST, TAU, landscape, lantern, rim, tiled_roof, torch

Y = 30
CHANNEL_DEPTH = 16
BED = Y - CHANNEL_DEPTH


def bank(x, z):
    """沟心沿着渡台，靠岸的石壁在相邻石锚间逐渐收窄。"""
    edge = min(x + 36, 35 - x, z + 24, 31 - z)
    depth = CHANNEL_DEPTH - 3 + noise(x, z, 6) * 3
    slope = min(1, max(0, (edge + 2 * noise(x, z, 4, 17)) / 5))
    return -round(depth * slope)


def amethyst(g, x, y, z, scale):
    for j in range(7):
        t = j * 2.4
        r = scale * (0.1 + 0.5 * (j > 0)) * g.rng.uniform(0.55, 1.63)
        k = scale * g.rng.uniform(0.46, 1.08)
        b = (x + r * cos(t), y - 0.64, z + r * sin(t))
        h = k * (4.6 if j == 0 else 2.65)
        tilt = (0.12 if j == 0 else 0.45) * h

        def at(a, b=b, t=t, tilt=tilt, h=h):
            return (b[0] + cos(t) * tilt * a, b[1] + h * a, b[2] + sin(t) * tilt * a)

        for m, a, c, w in [
            ("shard", 0, 0.54, 1.22),
            ("shard2", 0.54, 0.78, 1.1),
            ("shard3", 0.78, 0.94, 0.72),
            ("shard3", 0.94, 1.018, 0.38),
        ]:
            g.beam(m, at(a - 0.029), at(c), k * w * 0.79, k * w * 0.72)
        if j == 0:
            g.box("shard3", *at(0.94), k * 0.31, k * 0.49, k * 0.32)


def chain(g, a, b, drop, w=0.27):
    n = max(3, round(sum((i - j) ** 2 for i, j in zip(a, b)) ** 0.5 / 1.13))

    def pt(k):
        q = k / n
        return (
            a[0] + q * (b[0] - a[0]),
            a[1] + q * (b[1] - a[1]) - drop * q * (1 - q) * 4,
            a[2] + q * (b[2] - a[2]),
        )

    for i in range(n):
        A, B = pt(i), pt(i + 1)
        g.beam("blackiron", A, B, w, w * 1.3)
        c = pt(i + 0.5)
        g.box(
            "darkbronze",
            c[0],
            c[1] - w * 0.76,
            c[2],
            w * (2.03 if i % 2 else 1.3),
            w * 1.65,
            w * (1.34 if i % 2 else 1.92),
        )
        if i % 6 == 3:
            g.box("oldgold", c[0], c[1] - 0.047, c[2], w * 1.66, 0.085, w * 1.91)


def coffin(g, x, y, z, s, closed=True):
    def plank(m, u, v, w, a, b, c):
        g.box(m, x + s * u, y + s * v, z + s * w, a * s, b * s, c * s)

    # 棺身中段略宽，底托和棺口都是完整的铜边。
    for m, l, w, h in [
        ("onyx", 0, 3.4, 0.38),
        ("oldgold", 0.39, 3.59, 0.15),
        ("wine", 0.55, 3.12, 6.58),
        ("heart", 7.1, 3.67, 0.29),
        ("brassband", 7.39, 3.8, 0.16),
        ("onyx", 7.55, 3.98, 0.3),
    ]:
        plank(m, 0, l, 0, w, h, 2.65)
    for sign in [-1, 1]:
        plank("cinnabar", 1.53 * sign, 0.49, -0.13, 0.32, 6.9, 2.76)
        plank("bronze", 1.46 * sign, 0.31, -1.53, 0.35, 7.05, 0.32)
        plank("oldgold", 1.54 * sign, 0.4, -1.7, 0.084, 6.72, 0.089)
        for v in (0.83, 2.23, 5.51, 6.68):
            plank("oldgold", 1.53 * sign, v, -0.1, 0.48, 0.22, 3.13)
            plank("brassband", 1.36 * sign, v - 0.02, -1.75, 0.2, 0.26, 0.21)
    plank("coal", 0, 0.67, -1.37, 2.68, 6.4, 0.16)
    if not closed:
        plank("ferry_silk", 0, 4.57, -1.5, 0.25, 1.72, 0.09)
        plank("shard3", 0, 5.29, -1.56, 0.34, 0.34, 0.095)
        return
    plank("cinnabar", 0, 0.4, -1.62, 2.76, 6.84, 0.31)
    plank("wine", 0, 0.81, -1.8, 2.34, 6, 0.14)
    for v in [1, 6.47]:
        plank("golden", 0, v, -1.92, 2.61, 0.36, 0.1)
    for sign in [-1, 1]:
        g.beam(
            "darkbronze",
            (x - sign * 1.58 * s, y + 1.56 * s, z - 2 * s),
            (x + sign * 1.58 * s, y + 6.24 * s, z - 2 * s),
            0.27 * s,
            0.25 * s,
        )
    plank("ink", 0, 1.42, -2.09, 0.74, 5.11, 0.08)
    plank("paper", 0, 1.81, -2.16, 0.57, 4.48, 0.08)
    for k in range(11):
        plank("cinnabar", 0.085 * sin(k * 4.62), 2.02 + k * 0.325, -2.23, 0.27 + 0.09 * sin(k * 1.4), 0.094, 0.085)
    plank("oldgold", 0, 3.45, -2.36, 1.1, 1.11, 0.18)
    plank("red", 0, 3.62, -2.48, 0.76, 0.76, 0.16)
    plank("ember", 0, 3.79, -2.63, 0.39, 0.4, 0.17)


def tower(g, x, z, h):
    for mat, w, l, r in [
        ("stoneink", 3.96, 0, 1),
        ("patinated", 3.37, 1, 1.36),
        ("oldgold", 3.46, 2.35, 0.29),
        ("onyx", 2.63, 2.63, h - 3.14),
        ("oldgold", 3.23, h - 0.49, 0.29),
        ("darkbronze", 3.61, h - 0.18, 0.67),
    ]:
        g.box(mat, x, Y + l, z, w, r, w)
    for sign in [-1, 1]:
        g.box("wine", x + sign * 1.19, Y + 2.57, z - 1.2, 0.26, h - 3, 0.65)
        g.box("brass", x + sign * 1.19, Y + 3.14, z - 1.51, 0.082, h - 4, 0.093)
    g.box("ferry_silk", x, Y + 4.4, z - 1.39, 1.21, h - 5.1, 0.14)
    for k in range(round(h - 7)):
        g.box("inlay", x, Y + 5.36 + k, z - 1.51, 0.82, 0.31, 0.11)
    g.box("oldgold", x, Y + 4, z - 1.51, 1.45, 0.19, 0.19)
    for j in (-0.52, -0.26, 0, 0.26, 0.52):
        g.box("ferry_silk", x + j, Y + 3.1 + abs(j) * 0.74, z - 1.53, 0.19, 1.12 - abs(j) * 0.67, 0.135)
    tiled_roof(g, x, Y + h + 0.5, z, 2, 2, 1.65, "tomb", 1)
    for s in [-1, 1]:
        lantern(g, x + s * 1.71, Y + h - 0.48, z - 1.94, 1.16, False, 1.11)


def platform(g):
    # 40 × 36 格连续石面，铰盘、灯座和铁索均在外侧。
    g.fill("charrock", -21, BED, -20, 20, Y - 4, 27)
    g.fill("slate", -23, Y - 4, -20, 22, Y - 2, 28)
    g.floor("stoneink", -23, Y, -20, 22, 28)
    g.floor("duskstone", -20, Y, -18, 19, 17)
    g.floor("granite", -20, Y, 18, 19, 24)
    for sign in (-1, 1):
        g.box("copper", -0.5 + 20.28 * sign, Y, -0.5, 0.13, 0.026, 36.34)
        g.box("oldgold", -0.5, Y, -0.5 + 18.22 * sign, 40.51, 0.026, 0.12)
        g.box("bronze", -0.5 + 14 * sign, Y, -0.5, 0.22, 0.024, 35.87)
        for j in range(-15, 17, 4):
            g.box("steel", -0.5 + 14 * sign, Y + 0.023, j, 0.43, 0.014, 0.67)
        for z in [-17, -9, 0, 10, 17]:
            x = -0.5 + sign * 21.88
            torch(g, x, Y, z, 1.27)
        for j in range(6):
            z = -16 + j * 6
            x = sign * 22.48 - 0.5
            g.box("blackiron", x, Y, z, 0.74, 1.48, 0.74)
            g.box("brass", x, Y + 1.21, z, 0.81, 0.12, 0.81)
            if j < 5:
                chain(g, (x, Y + 1.09, z), (x, Y + 1.09, z + 6), 0.41, 0.116)
        # 悬棺带沿侧崖展开
        for j, z in enumerate([-13, -2, 11, 20]):
            x = sign * (26 + j % 2 * 1.9) - 0.5
            h = Y + 1.4 + (3 * j + sign) % 5
            coffin(g, x, h, z, 0.91 if j % 2 else 0.74)
            for k in [-1, 1]:
                chain(
                    g, (x + k * 0.88, h + 5.63, z), (x + sign * 8 + k * 1.54, h + 10 + j * 1.89, z + 4), 0.54, 0.21
                )
    # 木板和石板相接的渡桥
    for j in range(29):
        z = -21 - j
        g.box("aged", -0.5, Y - 0.38, z, 8.5, 0.39, 0.973)
    for s in [-1, 1]:
        x = -0.5 + s * 4
        g.box("log", x, Y - 0.8, -35, 0.68, 0.73, 30)
        craft.rail(g, x, -49, x, -20, Y, "log", 3.5)
        for k in range(4):
            z = -23 - 8 * k
            g.box("onyx", x, Y, z, 0.48, 4.31, 0.48)
            g.box("oldgold", x, Y + 3.64, z, 0.58, 0.21, 0.58)
            g.box("coal", x - 0.54 * s, Y + 4.32, z, 1.64, 0.25, 0.28)
            lantern(g, x - 1.12 * s, Y + 3.91, z, 0.92)
        # 入口两侧的绞盘与拉索
        x = -0.5 + s * 7
        g.box("slate", x, Y, -19.86, 3.13, 0.59, 2.55)
        for k in (-1, 1):
            g.box("log", x + 1.15 * k, Y + 0.56, -19.87, 0.37, 1.74, 0.52)
        g.box("iron", x, Y + 1.49, -19.82, 3.97, 0.43, 0.42)
        for j in range(12):
            g.box("twine", x - 0.88 + j * 0.16, Y + 1.16, -19.82, 0.125, 1.13, 1.01)
        g.box("brass", x + 1.79 * s, Y + 0.7, -19.83, 0.24, 2.05, 0.25)
        g.box("wood", x + 2.14 * s, Y + 2.52, -19.8, 0.94, 0.26, 0.28)
        chain(g, (x + 1.63 * s, Y + 1.78, -19.86), (21 * s, Y + 5.4, -21), 0.9, 0.18)
        # 绞盘的两座桥墩与下方的沟底咬合，沿桥面向渡台逐渐加厚。
        pier = 21 * s
        g.fill("charrock", pier - 1, BED, -23, pier + 1, Y, -20)
        g.fill("basanite", pier - 2, BED, -24, pier + 2, Y - 8, -20)
        g.box("onyx", 21 * s, Y, -21, 0.72, 6.07, 0.78)
        g.box("brass", 21 * s, Y + 5.37, -21, 0.92, 0.18, 0.98)
    g.fill("basanite", -11, 5, -54, 10, Y - 1, -50)
    # 贯穿渡台的铜轨在地面镶平。
    for r, w, m in [
        (10.5, 0.11, "copper"),
        (9.91, 0.17, "bronze"),
        (4.1, 0.1, "oldgold"),
        (3.6, 0.13, "darkbronze"),
    ]:
        rim(g, m, -0.5, Y + 0.001, -0.5, r, w, 0.016, 16, pi / 16)
    for j in range(16):
        a = j * TAU / 16
        for q in (5.1, 5.9, 6.7):
            g.beam(
                "bronze",
                (-0.5 + q * cos(a), Y + 0.015, -0.5 + q * sin(a)),
                (-0.5 + (q + 0.47) * cos(a), Y + 0.015, -0.5 + (q + 0.47) * sin(a)),
                0.019,
                0.255,
            )
    # 起棺架
    for side in (-1, 1):
        tower(g, -0.5 + side * 11, 22, 16)
        tower(g, -0.5 + side * 19.6, 23.84, 10.5)
        for j in (0, 1):
            chain(
                g,
                (-0.5 + side * 11, Y + 15 - j, 22 + 1.06 * j),
                (-0.5 + side * 20, Y + 9.9, 23.84),
                1.5 + j * 0.67,
                0.35,
            )
        for j in range(5):
            x = -0.5 + side * (5.9 + j * 2.67)
            g.box("onyx", x, Y + 13.65, 25, 0.29, 1.65, 0.36)
            lantern(g, x, Y + 13.71, 25, 1.01, False, 0.19)
    for m, high, thick, w in [
        ("heart", 14.96, 0.81, 25),
        ("ink", 15.7, 1.04, 26.2),
        ("oldgold", 16.73, 0.17, 27),
        ("onyx", 16.91, 0.42, 27),
        ("greytile", 17.33, 0.5, 26.54),
    ]:
        g.box(m, -0.5, Y + high, 22, w, thick, 2.27)
    for dx in (-7.1, -5.32, 5.32, 7.1):
        g.box("ferry_silk", -0.5 + dx, Y + 5.61, 22, 1.36, 9.78, 0.12)
        g.box("golden", -0.5 + dx, Y + 6.01, 21.85, 1.37, 0.39, 0.21)
        for i in range(6):
            g.box("oldgold", -0.5 + dx, Y + 9.64 + i * 0.57, 21.85, 0.65 * sin(i * 0.59) + 0.17, 0.18, 0.14)
    for tag, base in [(REST, 3.3), (ACTIVE, 0.13)]:
        with g.layer(tag):
            coffin(g, -0.5, Y + base, 22, 1.5, tag == REST)
            for side in [-1, 1]:
                for z in [20.8, 23.4]:
                    chain(
                        g, (-0.5 + side * 1.91, Y + base + 10.6, z), (-0.5 + side * 4.5, Y + 14.98, z), 0.22, 0.25
                    )
            if tag == ACTIVE:
                g.box("cinnabar", -0.5, Y + 0.03, 18.4, 9.75, 0.42, 1.58)
                g.box("oldgold", -0.5, Y + 0.45, 18.4, 9.63, 0.12, 1.52)
    for s in (-1, 1):
        for j in range(3):
            x = -0.5 + s * (4.3 + j * 1.5)
            torch(g, x, Y, 19.36, 1.04 if j != 1 else 0.78)
    for x in (-16, 15):
        for z in (21, 25):
            amethyst(g, x, Y, z, 1.48)


def build():
    g = landscape("pei", "裴守灯", 83, 112, 221)
    platform(g)
    # 铁索末端锚入紫晶石壁，悬棺下方保留深沟。
    for sign in (-1, 1):
        for j, z in enumerate([-13, -2, 11, 20]):
            x = sign * (26 + j % 2 * 1.9) - 0.5
            h = Y + 1.4 + (3 * j + sign) % 5
            for k in (-1, 1):
                xx = round(x + sign * 8 + k * 1.54)
                height = round(h + 10 + j * 1.89)
                g.fill("basanite", xx - 1, BED, z + 3, xx + 1, height, z + 5)
                # 主岩柱贯入沟底，较矮的石脊接回两侧的天然崖面。
                for dz in (-1, 1):
                    foot = z + 4 + dz * 2
                    cap = Y + round(2 + 4 * noise(xx, foot, 3, 74))
                    g.fill("basanite", xx - 1, BED, foot, xx + 1, cap, foot + dz)
                if k == sign:
                    amethyst(g, xx, height, z + 4, 1.19)
    for i in range(7):
        x = -24 + i * 8
        h = Y + g.rng.randint(2, 7)
        g.fill("charrock", x - 4, BED, 30, x + 3, h, 33)
        if i % 2 == 0:
            amethyst(g, x, h, 31, 1.61)
    return g
