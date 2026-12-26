"""盐镜荒盆泉眼旁的院子。主屋与荫棚拱卫药炉，水从西北角流向盐沼。"""

import itertools
from math import cos, hypot, pi, sin

from .. import craft
from ..geometry import MATERIAL, noise
from .common import (
    REST,
    TAU,
    die,
    floor_steps,
    landscape,
    lantern,
    rack,
    rim,
    tiled_roof,
)

Y = 10


def wall(g, x0, z0, x1, z1, y, h):
    x, z = (x0 + x1) * 0.5, (z0 + z1) * 0.5
    for m, dy, height, w in [
        ("saltside", -0.24, 0.6, 1.04),
        ("adobe", 0.36, h - 0.32, 0.73),
        ("cedar", h, 0.18, 0.92),
        ("greentile", h + 0.18, 0.24, 1.14),
    ]:
        g.box(m, x, y + dy, z, abs(x1 - x0) + w, height, abs(z1 - z0) + w)
    n = max(1, round((abs(x1 - x0) + abs(z1 - z0)) / 6))
    for j in range(n + 1):
        u = x0 + (x1 - x0) * j / n
        v = z0 + (z1 - z0) * j / n
        g.box("brick", u, y, v, 1.03, h + 0.07, 1.03)
        g.box("patina", u, y + h + 0.42, v, 1.22, 0.12, 1.22)


def spring(g):
    # 红色砂砾石从泉后续上自然崖壁；三层石槽间有落水。
    for x in range(-23, -10):
        for z in range(9, 19):
            t = 1 - hypot((x + 17) * 0.74, z - 15) / 7
            h = max(0, round(t * 8 + noise(x, z, 2) * 1.5))
            if h:
                g.fill("ironstone", x, Y, z, x, Y + h - 1, z)
                g.set("clay", x, Y + h - 1, z)
                if h > 3:
                    g.set("peach", x, Y + 2, z)
    for x in range(-20, -6):
        for z in range(13):
            d = hypot((x + 13.7) * 0.86, z - 6.2) + noise(x, z, 2) * 0.75
            if d < 5.3:
                g.fill(None, x, Y - 1, z, x, Y + 8, z)
                g.set("oasis" if d > 3.22 else "tidal", x, Y - 1, z)
            elif d < 6.32:
                g.box("alga" if d < 5.73 else "saltside", x, Y, z, 0.97, 0.17 + g.rng.random() * 0.32, 0.96)
    for i in range(3):
        x, y, z = -16 + i, Y + 4.5 - i * 1.52, 11 - i * 1.2
        g.box("saltside", x, Y - 1, z, 3.4, y - Y + 0.92, 1.96)
        g.box("oasis", x, y - 0.09, z, 2.9, 0.12, 1.95)
        for j in (-1, 1):
            g.box("grit", x + 1.57 * j, y - 0.08, z, 0.3, 0.34, 1.95)
        for k in range(6):
            off = -0.99 + k * 0.322
            g.box("stream" if k % 3 else "surf", x + off + 0.37, y - 1.56, z - 1.01, 0.324, 1.58, 0.21)
            g.box("foam", x + off + 0.37, y - 1.55, z - 1.2, 0.3, 0.14, 0.33 + g.rng.random() * 0.3)
    for _ in range(46):
        x = g.rng.uniform(-18.8, -9.5)
        z = g.rng.uniform(2, 9)
        if g.get(round(x), Y - 1, round(z)) not in [MATERIAL["oasis"], MATERIAL["tidal"]]:
            continue
        g.box("leaf", x, Y + 0.03, z, 0.55, 0.07, 0.47)
        if g.rng.random() < 0.31:
            g.box("blossom", x, Y + 0.08, z, 0.27, 0.17, 0.23)
            g.box("flower", x, Y + 0.25, z, 0.13, 0.13, 0.14)
    for x, z in [(-16, 3), (-9, 7), (-17, 6), (-13, 1), (-14, 7), (-10, 9)]:
        for _ in range(6):
            g.box(
                "reed",
                x + g.rng.uniform(-0.52, 0.52),
                Y,
                z + g.rng.uniform(-0.57, 0.5),
                0.083,
                g.rng.uniform(0.47, 1.29),
                0.087,
            )


def herbs(g):
    for n, (x, z) in enumerate(
        [(-24.3, -11.1), (-24.3, -17), (-24.3, -22), (-17.6, -11.1), (-17.6, -17), (-17.6, -22)]
    ):
        w = 4.17
        g.box("farm", x, Y, z, w, 0.36, 3.45)
        for sign in (-1, 1):
            g.box("sandstone", x + sign * w / 2, Y, z, 0.19, 0.44, 3.8)
            g.box("brick", x, Y, z + sign * 1.75, w + 0.17, 0.44, 0.22)
        for i in range(round(w)):
            for j in range(4):
                u = x + (i - (round(w) - 1) / 2) * 0.89 + g.rng.uniform(-0.09, 0.09)
                v = z + (j - 1.5) * 0.75 + g.rng.uniform(-0.13, 0.13)
                h = g.rng.uniform(0.48, 1.07)
                for k in range(6):
                    a = TAU * k / 6 + 0.45 * j
                    g.beam(
                        "leaf" if k % 2 else "young",
                        (u, Y + 0.35, v),
                        (u + 0.37 * cos(a), Y + 0.35 + (0.39 + 0.08 * (k % 3)) * h, v + 0.37 * sin(a)),
                        0.15,
                        0.24,
                    )
                g.box("olive", u, Y + 0.4, v, 0.078, h, 0.078)
                m = ["blossom", "flower", "violet", "fruit", "lemon", "autumn"][n]
                for k in range(3):
                    g.box(
                        m,
                        u + 0.11 * cos(k * 2.1),
                        Y + 0.23 + h - k * 0.048,
                        v + 0.11 * sin(k * 2.1),
                        0.19,
                        0.19,
                        0.2,
                    )
                g.box("lemon", u, Y + 0.36 + h, v, 0.14, 0.145, 0.14)


def house(g):
    y = Y + 1.5
    g.box("brick", 1, Y, 13.5, 21.8, 1.2, 10.3)
    g.box("paving", 1, Y + 1.2, 13.5, 22.1, 0.3, 10.65)
    floor_steps(g, 1, y, 8.17, 7, 3, material="sandtile", trim="brick")
    # 屋身与露廊之间留一整条通道
    g.box("deck", 1, y, 14.6, 17.93, 0.14, 6.8)
    for z, sgn in [(11, -1), (18, 1)]:
        craft.facade(g, 1, y, z, 18, 5, 3.8 if sgn < 0 else 0, sign=sgn)
    for x, sgn in [(-8, -1), (10, 1)]:
        craft.facade(g, 14.5, y, x, 7, 5, side=True, sign=sgn)
    for x in [-8, -3.5, 5.5, 10]:
        for z in (9.2, 18):
            craft.post(g, x, y, z, 5.41, "wine", 0.51)
            craft.bracket(g, x, y + 5.34, z, 0, -1 if z < 11 else 1)
        lantern(g, x, y + 4.15, 8.38, 0.82)
    for s in (-1, 1):
        for j in (0, 1):
            x = 1 + s * (2.16 + j * 3.89)
            craft.shelf(g, x, y + 0.14, 16.8, 3, books=j == 1, h=4)
        g.box("red", 1 + s * 8.7, y + 4.18, 13.63, 0.4, 0.7, 9.36)
    g.box("cedar", 1, y + 4.48, 9.28, 19.62, 0.68, 0.44)
    g.box("border", 1, y + 4.38, 8.99, 19.58, 0.27, 0.17)
    craft.nameplate(g, 1, y + 3.7, 8.77, "丹砂别院", 1.21)
    for x in [-7.6, -6.4, -5.18]:
        craft.casket(g, x, y + 0.04, 9.95, 0.82, jar=True)
    # 大屋的两层檐口共用一套檩柱，二层为通风气楼。
    swap = {"glaze": "greentile", "edge": "tealrim", "jade": "patina"}
    tiled_roof(g, 1, y + 5.44, 13.5, 9, 4, 3.37, "hall", 2, swap)
    for x in [-4.7, -1, 3, 6.7]:
        g.box("cedar", x, y + 8.1, 13.5, 0.39, 2.34, 3.9)
    for s in [-1, 1]:
        g.box("heart", 1, y + 8.02, 13.5 + s * 1.71, 11.8, 2.12, 0.22)
        for x in range(-4, 7):
            g.box("amber", x, y + 8.19, 13.5 + s * 1.86, 0.86, 1.43, 0.14)
        g.box("wine", 1, y + 9.56, 13.5 + s * 1.92, 11.94, 0.34, 0.23)
    tiled_roof(g, 1, y + 9.9, 13.5, 5, 2, 1.85, "hall", 2, swap)


def drying_shed(g):
    for i in range(8):
        craft.casket(g, 12.6 + 1.13 * (i % 3), Y, 8 + (i // 3) * 1.4, 0.86 + g.rng.random() * 0.3, jar=bool(i % 2))
    # 竹棚、晾药架。每张竹匾只铺一种药材。
    for z in (2, 8):
        for x in (12, 17):
            craft.post(g, x, Y, z, 3.46, "pole", 0.28, brackets=False)
    for x in (12, 17):
        g.box("pole", x, Y + 3.49, 5, 0.22, 0.21, 7.3)
    for i in range(23):
        t = i / 22
        y = Y + 3.69 + sin(t * pi) * 0.39
        g.box("saffron" if i in [0, 1, 21, 22] else "ivorycloth", 11.46 + t * 6.08, y, 5, 0.29, 0.18, 7.45)
        g.box("verm", 11.46 + t * 6.08, y - 0.34, 1.31, 0.29, 0.43, 0.1)
    for z in (3, 6.6):
        rack(g, 14.56, Y, z, 3.88)


def censer(g, x, y, z):
    # 炉鼎做出独立的三足、膛口、莲瓣、云耳、通气层和层叠顶盖。
    die(g, "brick", x, y, z, 3.33, 0.27)
    die(g, "marble", x, y + 0.27, z, 3.02, 0.18)
    rim(g, "oldgold", x, y + 0.47, z, 2.82, 0.146, 0.052)
    for i in range(3):
        a = i * TAU / 3 + pi * 0.5

        def at(r, h, a=a):
            return (x + cos(a) * r, y + h, z + sin(a) * r)

        g.box("darkbronze", *at(1.48, 0.45), 0.68, 0.26, 0.64)
        g.beam("patinated", at(1.49, 0.69), at(1.07, 1.7), 0.44, 0.43)
        g.box("oldgold", *at(1.21, 1.27), 0.55, 0.18, 0.54)
    for mat, h, r, t in [
        ("darkbronze", 1.27, 1.26, 0.25),
        ("patina", 1.52, 1.46, 0.31),
        ("patinated", 1.83, 1.71, 0.46),
        ("patinated", 2.28, 1.85, 0.78),
        ("golden", 3.04, 1.87, 0.28),
        ("darkbronze", 3.31, 1.78, 0.26),
        ("patinated", 3.55, 1.51, 0.24),
        ("oldgold", 3.78, 1.44, 0.16),
        ("blackiron", 3.94, 1.2, 0.24),
        ("furnace", 4.16, 1.18, 0.29),
        ("patina", 4.44, 1.53, 0.23),
        ("oldgold", 4.66, 1.56, 0.14),
        ("patinated", 4.79, 1.25, 0.23),
        ("patina", 5.01, 0.97, 0.23),
        ("oldgold", 5.22, 0.69, 0.17),
        ("darkbronze", 5.38, 0.41, 0.3),
        ("brassband", 5.67, 0.28, 0.29),
        ("jade3", 5.96, 0.16, 0.21),
    ]:
        die(g, mat, x, y + h, z, r, t)
    for a in range(8):
        th = a * pi / 4
        g.box("darkbronze", x + 1.21 * cos(th), y + 4.1, z + 1.21 * sin(th), 0.17, 0.39, 0.19)
        g.box("brassband", x + 1.92 * cos(th), y + 2.64, z + 1.92 * sin(th), 0.22, 0.23, 0.17)
    for side in [-1, 1]:
        for a, b in [
            ((1.54, 2.63), (2.33, 3.23)),
            ((2.33, 3.23), (2.67, 4.21)),
            ((2.67, 4.21), (1.88, 4.05)),
            ((1.88, 4.05), (1.81, 3.62)),
        ]:
            g.beam("oldgold", (x + a[0] * side, y + a[1], z), (x + b[0] * side, y + b[1], z), 0.27, 0.44)
        g.box("brassband", x + 2.65 * side, y + 4.12, z, 0.46, 0.32, 0.45)
    for j in (-1, 1):
        g.box("darkbronze", x, y + 1.88, z + 1.84 * j, 1.23, 1.19, 0.21)
        g.box("furnace", x, y + 2.04, z + 1.97 * j, 0.98, 0.82, 0.14)
        for dx in (-0.32, 0, 0.32):
            g.box("darkbronze", x + dx, y + 2.01, z + 2.05 * j, 0.082, 0.94, 0.11)


def bench(g):
    x, z = 6.7, 4.45
    for dx in (-1.28, 1.28):
        for dz in (-0.45, 0.45):
            g.box("heart", x + dx, Y, z + dz, 0.19, 1, 0.19)
    g.box("tea", x, Y + 0.9, z, 3.43, 0.19, 1.42)
    g.box("bluecloth", x - 0.13, Y + 1.09, z, 0.96, 0.042, 1.39)
    for i in (-1, 1):
        die(g, "oldgold", x - 0.12 + i * 0.29, Y + 1.13, z - 0.28, 0.22, 0.063)
        die(g, "celadon", x - 0.12 + i * 0.29, Y + 1.192, z - 0.28, 0.188, 0.052)
        with g.layer(REST if i > 0 else 0):
            for j, w in enumerate([0.05, 0.084, 0.1, 0.085, 0.053]):
                die(
                    g,
                    "goldchain" if j == 3 else "cinnabar",
                    x - 0.12 + i * 0.29,
                    Y + 1.245 + j * 0.037,
                    z - 0.28,
                    w,
                    0.038,
                )
    craft.casket(g, x - 1.03, Y + 1.09, z, 0.47, jar=True)
    g.box("paper", x + 0.98, Y + 1.11, z + 0.05, 0.72, 0.05, 0.86)
    for j in range(4):
        g.box("heart", x + 0.99 + j * 0.094, Y + 1.17, z + 0.09, 0.027, 0.017, 0.57 - j * 0.064)


class Shifted:
    def __init__(self, g, dx, dy=0, dz=0):
        self.g, self.dx, self.dy, self.dz = g, dx, dy, dz

    def __getattr__(self, key):
        return getattr(self.g, key)

    def pos(self, x, y, z):
        return (x + self.dx, y + self.dy, z + self.dz)

    def box(self, mat, x, y, z, *size):
        self.g.box(mat, *self.pos(x, y, z), *size)

    def beam(self, mat, a, b, *size):
        self.g.beam(mat, self.pos(*a), self.pos(*b), *size)

    def fill(self, m, x0, y0, z0, x1, y1, z1):
        self.g.fill(m, *self.pos(x0, y0, z0), *self.pos(x1, y1, z1))

    def get(self, x, y, z):
        return self.g.get(*self.pos(x, y, z))

    def set(self, m, x, y, z):
        self.g.set(m, *self.pos(x, y, z))

    def floor(self, m, x, y, z, u, w):
        self.g.floor(m, *self.pos(x, y, z), u + self.dx, w + self.dz)


def place(g, part, dx=0, dy=0, dz=0):
    offset = Shifted(g, dx, dy, dz)
    part(offset)


def ground(g):
    g.floor("brick", -29, Y, -26, 29, 19)
    g.floor("sandtile", -28, Y, -25, 28, 18)
    for z in range(-39, -25):
        g.floor("sandtile", 1, Y if z >= -30 else Y - 1, z, 6, z)
    floor_steps(g, 3.5, Y, -30.5, 6, 2, material="sandtile", trim="brick")
    for a, b in [(-30, -1), (8, 30)]:
        wall(g, a, -27, b, -27, Y, 1.31)
    wall(g, 30, -27, 30, 20, Y, 1.8)
    wall(g, -30, -27, -30, 6, Y, 1.48)
    wall(g, -30, 20, 30, 20, Y, 1.75)
    for x in (-1, 8):
        craft.post(g, x, Y, -27, 4.24, "cedar", 0.54)
        g.box("brick", x, Y + 3.03, -27, 1.24, 0.42, 1.24)
        g.box("greentile", x, Y + 3.41, -27, 1.58, 0.26, 1.58)
        lantern(g, x, Y + 3, -27.68, 0.84, False, 0.38)
        g.box("pole", x, Y + 3.5, -27, 0.19, 1.34, 0.21)
    for i in range(26):
        t = i / 25
        y = Y + 4.78 - sin(t * pi) * 0.6
        g.box("saffron" if i in (1, 2, 23, 24) else "verm", -1 + 9 * t, y, -27, 0.39, 0.12, 1.96)
        g.box("oldgold", -1 + 9 * t, y - 0.14, -28, 0.39, 0.19, 0.1)
        if i % 3 == 1:
            g.box("verm", -1 + 9 * t, y - 0.4, -27.99, 0.08, 0.28, 0.09)


def lotus_mosaic(g):
    # 所有图案只在地面贴一层薄面，内圈没有立柱、灯台或高差。
    x, y, z = 3.5, Y, -9.5
    for dx, dz in [(16, 14), (16.35, 14.35), (16.56, 14.56)]:
        for s in (-1, 1):
            m = "patina" if dx == 16.35 else "oldgold"
            w = 0.20 if dx == 16.35 else 0.082
            g.box(m, x + dx * s, y + 0.001, z, w, 0.013, 2 * dz + 0.08)
            g.box(m, x, y + 0.001, z + dz * s, 2 * dx + 0.08, 0.013, w)
    # 外圈每四格有一枚刻度，用于俯看尺度。
    for s in (-1, 1):
        for j in range(-12, 13, 4):
            g.box("oldgold", x + j, y + 0.016, z + s * 14.34, 0.28, 0.013, 0.36)
        for j in range(-10, 11, 4):
            g.box("oldgold", x + s * 16.34, y + 0.016, z + j, 0.38, 0.014, 0.27)
        for t in (-1, 1):
            for r, m in [(1.25, "brick"), (0.97, "oldgold"), (0.67, "paving")]:
                die(g, m, x + 14.42 * s, y + 0.008 + 0.008 * (1.35 - r), z + 12.45 * t, r, 0.008)
    # 铜镶莲纹中心与切磋中心重合。
    for r, m, w in [
        (0.85, "oldgold", 0.08),
        (1.09, "jade", 0.105),
        (4.72, "oldgold", 0.085),
        (4.95, "brick", 0.14),
    ]:
        rim(g, m, x, y + 0.012, z, r, w, 0.011, steps=32, offset=pi / 32)
    for i in range(8):
        a = TAU * i / 8

        def pt(u, v, a=a):
            return (x + u * cos(a) - v * sin(a), y + 0.018, z + u * sin(a) + v * cos(a))

        for side in (-1, 1):
            half = [(1.09, 0), (2.13, 0.65), (3.1, 0.7), (4.37, 0)]
            for p, q in itertools.pairwise(half):
                g.beam("grit", pt(p[0], side * p[1]), pt(q[0], side * q[1]), 0.019, 0.11)
            g.beam("saltside", pt(1.78, 0), pt(2.68, side * 0.21), 0.014, 0.1)
            g.beam("saltside", pt(2.68, side * 0.21), pt(3.6, 0), 0.014, 0.1)
    die(g, "brick", x, y + 0.003, z, 0.66, 0.012)
    die(g, "paving", x, y + 0.015, z, 0.37, 0.011)


def rear_galleries(g):
    # 药桌和药柜都在正屋雨棚下。转角有两条可通行的走廊。
    for a, b in [(-15, -7), (15, 23)]:
        x = (a + b) / 2
        for i in (a, (a + b) / 2, b):
            for j in (12.1, 16.2):
                craft.post(g, i, Y, j, 4.45, "cedar", 0.45)
        for j in (12.1, 16.2):
            g.box("wine", x, Y + 3.83, j, b - a + 0.8, 0.58, 0.44)
            g.box("border", x, Y + 3.87, j - 0.28, b - a + 0.87, 0.24, 0.18)
        for i in (a + 1.3, b - 1.3):
            lantern(g, i, Y + 3.7, 11.78, 0.68, False, 0.6)
        tiled_roof(g, x, Y + 4.6, 14.1, 4, 2, 1.73, "hall", 1, {"glaze": "greentile", "edge": "tealrim"})
        craft.shelf(g, x, Y, 16, 6, books=False, h=3)
        for i in (a + 0.62, b - 0.61):
            craft.casket(g, i, Y, 14, 0.77, jar=True)


def detail(g):
    # 药圃左侧砌池。渠道沿田埂伸向南墙，东边最外一条在战区之外。
    for x0, z0, x1, z1 in [
        (-28, -24, -28, 4),
        (-27, -24, -14, -24),
        (-14, -24, -14, 4),
        (-28, -8, -14, -8),
        (-26, -20, -15, -20),
        (-26, -14, -14, -14),
        (-21, -23, -21, -8),
    ]:
        g.floor("oasis", x0, Y, z0, x1, z1)
    for zz in [-6, -12, -18]:
        for j in range(6):
            x = -15.76 + 0.55 * j
            g.box("deck", x, Y + 0.025 + sin(pi * j / 5) * 0.24, zz, 0.52, 0.17, 2)
        for x in (-15.82, -12.96):
            for side in (-1, 1):
                g.box("cedar", x, Y, zz + side, 0.16, 0.81, 0.16)
        for side in (-1, 1):
            g.beam("cedar", (-15.85, Y + 0.71, zz + side), (-12.97, Y + 0.71, zz + side), 0.12)
    for x0, z0 in [(24, -11), (24, -17)]:
        g.box("grit", x0, Y, z0, 4.66, 0.32, 3.2)
        for j in range(12):
            dx = x0 - 1.87 + j % 4 * 1.25
            dz = z0 - 1 + j // 4
            craft.casket(g, dx, Y + 0.34, dz, 0.69, jar=True)
    for x, z in [(-13.64, -24.91), (20.71, -24.91), (-13.66, 5.88), (20.71, 5.88), (-22.6, -6.64), (-16.6, -6.64)]:
        craft.stone_lamp(g, x, Y, z, scale=0.75)
    for x, z in [(21.5, -21.5), (21.92, -7.6), (27.7, -8.2), (26.3, -20.9)]:
        craft.casket(g, x, Y, z, 1.12, jar=True)


def build():
    g = landscape("wen", "丹砂别院", 78, 56, 85)
    ground(g)
    place(g, spring, -8, 0, 1)
    herbs(g)
    place(g, house, 3)
    place(g, drying_shed, 10, 0, -5)
    censer(g, -20, Y, -3)
    place(g, bench, 4.05, 1.5, 4.5)
    rear_galleries(g)
    detail(g)
    lotus_mosaic(g)
    return g
