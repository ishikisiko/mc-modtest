"""东海：主船横卧在浅礁边，另两艘分别陷在外湾和岸边。"""

from math import cos, pi, sin

from .. import craft
from ..geometry import noise, octarea, octdist
from .common import ACTIVE, REST, die, landscape, lantern, tiled_roof

SEA = 10
DECK = 14.2


def coast(g):
    # 海岸练剑坪与半截碓礁
    for x in range(-17, 18):
        for z in range(-30, -14):
            d = octdist(x * 0.8, z + 23)
            if d > 9.2:
                continue
            g.fill("reef", x, SEA - 2, z, x, SEA + 1, z)
            g.fill(None, x, SEA + 2, z, x, g.h - 1, z)
            g.set("flag" if d <= 8.23 else "masonry", x, SEA + 1, z)
    for cx, cz, r, h in [
        (-25, 1, 3, 2),
        (-20, -5, 3, 1),
        (-24, -16, 2, 1),
        (-16, -13, 2, 2),
        (28, 3, 5, 6),
        (24, 8, 3, 2),
        (23, -7, 3, 2),
        (-9, -15, 2, 3),
        (12, -18, 3, 4),
        (-6, 10, 2, 2),
        (2, 22, 2, 3),
    ]:
        for x, z in octarea(r):
            j = round(SEA + h * (1 - 0.74 * octdist(x, z) / r) + noise(x, z, 2))
            g.fill("shale", x + cx, SEA - 1, z + cz, x + cx, j, z + cz)
            g.set("reef", x + cx, j, z + cz)
    for i in (-1, 1):
        for j in range(5):
            x = i * (5.2 + j * 0.91)
            z = -20.2 - 0.63 * j
            h = 1.77 + j * 0.86 + g.rng.random() * 0.73
            g.box("rock2", x, 11.16, z, 1.44, h, 1.36)
            g.box("reef", x, 11.16 + h, z, 1.38, 0.23, 1.29)
            for k in range(2):
                yy = 12.7 + j * 0.46 + k * 0.24
                g.beam("slate", (x - 0.71, yy, z - 0.706), (x + 0.71, yy + 0.38, z - 0.706), 0.086, 0.12)
                g.beam("crag", (x - 0.71, yy - 0.046, z - 0.727), (x + 0.71, yy + 0.33, z - 0.727), 0.06, 0.05)
        craft.stone_lamp(g, 4.6 * i, 12, -16.7, False, 0.76)


class Hull:
    """龙骨轴可以有偏航。板条与缆绳均以船本地坐标绘制。"""

    def __init__(self, g, cx, cz, deck, L, R, yaw):
        self.g, self.cx, self.cz = g, cx, cz
        self.y, self.L, self.r = deck, L, R
        self.a = yaw * pi / 180

    def pos(self, x, y, z):
        return (
            self.cx + x * cos(self.a) - z * sin(self.a),
            self.y + y,
            self.cz + x * sin(self.a) + z * cos(self.a),
        )

    def box(self, m, x, y, z, w, h, d):
        if not self.a:
            self.g.box(m, *self.pos(x, y, z), w, h, d)
        else:
            # 把斜船板沿长边裁成条，再转向。整块船板的宽度不参与垂直截面计算。
            axis = w >= d
            length = w if axis else d
            steps = max(1, round(length * 4))
            for i in range(steps):
                offset = ((i + 0.5) / steps - 0.5) * length
                u, v = (x + offset, z) if axis else (x, z + offset)
                a, b = (length / steps, d) if axis else (w, length / steps)
                self.g.box(
                    m,
                    *self.pos(u, y, v),
                    abs(a * cos(self.a)) + abs(b * sin(self.a)),
                    h,
                    abs(a * sin(self.a)) + abs(b * cos(self.a)),
                )

    def beam(self, m, a, b, w=0.21, d=None):
        self.g.beam(m, self.pos(*a), self.pos(*b), w, d)

    def cable(self, a, b, drop=0.5, m="twine", w=0.092):
        craft.suspended(self.g, self.pos(*a), self.pos(*b), drop, m, w, 14)

    def breadth(self, t):
        return self.r * (0.14 + 0.86 * sin(pi * (t**1.35) * 0.75) ** 0.64)

    def sheer(self, t):
        return 2.65 * max(0, 1 - t * 3.4) ** 2 + 1.57 * max(0, (t - 0.75) * 4) ** 1.3

    def skin(self, main=False, broken=False):
        # 船首和艉楼略高于中段。每道压舷板、金线沿整条船身连续。
        L = self.L
        g = self.g
        plank = "deck" if main else "harbor"
        tints = ["keel", "hull", "hull", "keel", "aged", "hull", "cinnabar" if main else "bluegreen", "hull"]
        for i in range(L * 2):
            x = -L / 2 + i * 0.5 + 0.25
            t = (i + 0.5) / (L * 2)
            r = self.breadth(t)
            top = self.sheer(t)
            if broken and 0.22 < t < 0.51:
                r *= 0.91
            for k in range(8):
                y = top - (8 - k) * 0.63
                w = r * (0.52 + 0.48 * min(1, (k + 1) / 6))
                if y + self.y < SEA - 0.73:
                    continue
                self.box(tints[k], x, y, 0, 0.514, 0.645, 2 * w)
            self.box(plank, x, top - 0.23, 0, 0.516, 0.238, 2 * r)
            for side in (-1, 1):
                if broken and 0.23 < t < 0.52 and side < 0:
                    if i % 4 == 0:
                        self.beam(
                            "keel", (x, top - 0.64, -r + 0.37), (x, top + 0.92 - g.rng.random(), -r - 0.23), 0.29
                        )
                    continue
                if main and (
                    (-2.6 < x < 2.6 and side < 0)
                    or (0.18 < x < 4.1 and side > 0)
                    or (-15.6 < x < -12.4 and side < 0)
                ):
                    continue
                if broken and L < 28 and x > 8 and side > 0:
                    continue
                if broken and L > 32 and x > 7 and x < 12 and side < 0:
                    continue
                self.box("keel", x, top - 0.26, side * r, 0.53, 0.49, 0.39)
                self.box("goldchain" if main else "sandwood", x, top - 0.32, side * (r + 0.2), 0.512, 0.081, 0.054)
                self.box("cinnabar" if main else "bluegreen", x, top + 0.74, side * r, 0.543, 0.169, 0.33)
                if i % 3 == 0:
                    self.box("keel", x, top + 0.14, side * r, 0.24, 0.73, 0.3)
                    self.box("oldgold" if main else "endgrain", x, top + 0.88, side * r, 0.29, 0.114, 0.38)
                if i % 6 == 0:
                    self.beam(
                        "keel", (x, top - 2.58, side * r * 0.92), (x, top + 0.05, side * (r + 0.04)), 0.2, 0.2
                    )
                if 0.16 < t < 0.91 and i % 8 in [0, 1]:
                    self.box("blackiron", x, top - 1.65, side * (r + 0.052), 0.511, 0.61, 0.16)
                    self.box("copper", x, top - 1.12, side * (r + 0.12), 0.519, 0.09, 0.21)
        # 甲板中心纵向铺板，保留船舷通道
        flat = L * 0.4
        for i in range(round(self.r * 2.6)):
            z = (i - (round(self.r * 2.6) - 1) / 2) * 0.52
            self.box(plank, 0.012 * L, -0.025, z, flat, 0.085, 0.503)
        # 船首挑梁和金睛
        for side in (-1, 1):
            self.beam("keel", (-L * 0.42, 1.2, side * 1.2), (-L * 0.53, 4.23, side * 0.36), 0.56, 0.37)
            self.beam("oldgold", (-L * 0.486, 3.69, side * 0.41), (-L * 0.54, 4.8, side * 0.26), 0.19)
        self.beam("keel", (-L * 0.48, 2.67, 0), (-L * 0.585, 4, 0), 0.49)
        self.box("oldgold", -L * 0.58, 3.76, 0, 0.33, 0.53, 0.6)
        self.box("twine", -L * 0.565, 3.8, 0, 0.09, 0.51, 0.61)
        lantern(g, *self.pos(-L * 0.577, 3.45, 0), 0.8, False, 0.42)

    def mast(self, x, h, cloth, width, sign, bars, damage=False):
        self.box("pole", x, -0.17, 0, 0.68, h + 0.17, 0.67)
        for y in [0.1, 0.52, 1.2, h * 0.48, h - 0.61]:
            self.box("iron", x, y, 0, 0.79, 0.19, 0.79)
        self.box("brassband", x, h - 0.28, 0, 0.71, 0.39, 0.71)
        for side in (-1, 1):
            self.cable(
                (x, h - 0.32, 0), (x + side * min(self.L * 0.29, 9), 1.17, side * self.r * 0.79), 0.8, w=0.091
            )
            self.cable((x, h * 0.8, 0), (x - side * 2, 0.06, side * self.r * 0.86), 0.29, w=0.077)
        # 板帆分成弧度不同的几扇，以深色横竹作骨，边缘破口按片留出。
        low = h * 0.31
        high = h - 1.85

        def rim_at(a):
            y = low + (high - low) * a
            left = x - (0.26 + 0.17 * sin(a * pi) - 0.08 * a) * width
            right = x + (0.62 + 0.12 * sin(a * pi) - 0.25 * a * a) * width
            return left, right, y

        def pt(u, a):
            l, r, y = rim_at(a)
            s = l + (r - l) * u
            v = 0.53 + sign * (s - x) * 0.46 + sin(pi * u) * 0.81 + sin(a * pi) * 0.62
            return (s, y + (u - 0.35) * (0.72 + a * a * 2.82), v)

        for j in range(bars + 1):
            a = j / bars
            for k in range(7):
                self.beam(
                    "tea" if j not in (0, bars) else "hull",
                    pt(k / 7, a),
                    pt((k + 1) / 7, a),
                    0.16 if j not in (0, bars) else 0.24,
                )
            if j == bars:
                self.cable((x, h, 0), pt(1, 1), 0.17, w=0.089)
            if j == bars:
                continue
            # 帆面沿横竹铺设，风兜形成弧度；只在绳索脱落的边缘有破洞。
            holes = {(0, 0), (0, 1), (0, 2), (1, 2), (4, 0), (5, 6), (2, 7), (0, 8)}
            for row in range(6):
                mid = (j + (row + 0.5) / 6) / bars
                for k in range(10):
                    if damage and ((j, k) in holes or (j, k) == (1, 9) and row < 3):
                        continue
                    left, right = k / 10, (k + 1) / 10
                    p1 = pt(left, mid)
                    p2 = pt(right, mid)
                    bend = 0.14 * sin((row + 0.5) * pi / 6)
                    m = "sailhide" if k in (0, 9) else cloth
                    self.beam(
                        m,
                        (p1[0], p1[1], p1[2] + bend),
                        (p2[0], p2[1], p2[2] + bend),
                        (high - low + 6 * mid) / (bars * 6) + 0.08,
                        0.198,
                    )
            for side in (0, 1):
                self.beam("sandwood", pt(side, a), pt(side, a + 1 / bars), 0.13)
        for i in range(15):
            self.box(
                "verm" if cloth != "sailred" else "saffron",
                x - 0.17 - i * 0.26,
                h - 0.5 + 0.26 * sin(i * 0.33),
                0.14 * cos(i * 0.52),
                0.29,
                0.44 - 0.012 * i,
                0.1,
            )

    def broken(self, x, h, sign=1):
        self.box("pole", x, 0, 0, 0.61, h, 0.61)
        self.box("iron", x, h - 0.52, 0, 0.72, 0.19, 0.72)
        self.box("endgrain", x, h, 0, 0.53, 0.21, 0.37)
        self.beam("log", (x, h, 0.05), (x + 4.72, h * 0.46, sign * 6.73), 0.51)
        self.cable((x, h - 0.42, 0), (x - 4, 0.25, -sign * 2.8), 0.8, "twine", 0.09)
        self.cable((x + 4.72, h * 0.46, sign * 6.73), (x + 5, -2.4, sign * 5.36), 1.15, "twine", 0.09)
        for i in range(7):
            self.box(
                "ivorycloth",
                x + 2.54 + i * 0.29,
                h * 0.76 - i * 0.13 - 0.6 - (i % 3) * 0.21,
                sign * (3.83 + 0.4 * i),
                0.33,
                0.92 + i % 3 * 0.25,
                0.36,
            )


def cabin(g):
    y = DECK + 0.07
    x, z = 14, 2
    # 艉楼下的船舱与侧廊
    g.box("hull", x, y, z, 9, 0.55, 9)
    for side in (-1, 1):
        craft.facade(g, x, y + 0.52, z + 4 * side, 8, 4.1, door=2.43 if side < 0 else 0, sign=side)
        craft.facade(g, z, y + 0.52, x + 4 * side, 8, 4.1, door=2.41 if side < 0 else 0, side=True, sign=side)
        for dx in (-4, 4):
            craft.post(g, x + dx, y, z + 4.62 * side, 4.96, "cedar", 0.48)
            lantern(g, x + dx, y + 3.68, z + 4.95 * side, 0.75)
        g.box("cinnabar", x, y + 4.32, z + side * 4.57, 9.78, 0.58, 0.49)
        g.box("golden", x, y + 4.22, z + side * 4.8, 9.53, 0.25, 0.11)
    g.box("hull", x, y + 4.91, z, 10.35, 0.36, 10.61)
    g.box("deck", x, y + 5.26, z, 10.18, 0.16, 10.65)
    craft.nameplate(g, x, y + 3.57, z - 4.89, "沉舟剑坞", 1.06)
    for side in (-1, 1):
        craft.rail(g, x - 4.86, z + 4.86 * side, x + 4.86, z + 4.86 * side, y + 5.47, "log", 2.25)
        for dx in (-3, 3):
            craft.post(g, x + dx, y + 5.45, z + 2.71 * side, 3.5, "wine", 0.42)
        g.box("cedar", x, y + 8.43, z + 2.72 * side, 6.49, 0.44, 0.4)
        craft.rail(g, x + 4.89 * side, z - 4.76, x + 4.89 * side, z + 4.79, y + 5.43, "log", 2.3)
        g.box("sailred", x, y + 7.86, z + 2.74 * side, 5.94, 0.62, 0.18)
        for dx in (-2, 2):
            lantern(g, x + dx, y + 8.15, z + side * 3.25, 0.68, False, 0.6)
    tiled_roof(
        g, x, y + 9, z, 4, 3, 2.78, "hall", 1, {"glaze": "greytile", "edge": "bluegreen", "jade": "oldgold"}
    )
    for i in range(7):
        craft.casket(g, 12 + i * 0.64, y + 0.56, 4.42, 0.61, jar=bool(i % 2))
    for i in range(12):
        g.box("tea", 18.56, y + i * 0.44, 2.85 - i * 0.42, 1.2, 0.21, 0.46)


def dock(g, x, start, end, base, top, w, rope=True):
    count = round(abs(end - start) / 0.69)

    def lerp(t):
        return (base + (top - base) * t, start + (end - start) * t)

    for i in range(count):
        h, z = lerp((i + 0.5) / count)
        g.box("tea", x, h - 0.26, z, w, 0.27, abs((end - start) / count) - 0.031)
    for side in (-1, 1):
        a = x + (w * 0.5 - 0.29) * side
        g.beam("hull", (a, base - 0.43, start), (a, top - 0.43, end), 0.33, 0.37)
        if not rope:
            continue
        last = None
        for k in range(4):
            h, z = lerp(k / 3)
            g.box("pole", a, h - 0.39, z, 0.29, 1.47, 0.29)
            g.box("twine", a, h + 0.79, z, 0.38, 0.19, 0.38)
            if last:
                craft.suspended(g, last, (a, h + 0.92, z), 0.22, "twine", 0.085, 9)
            last = (a, h + 0.92, z)


def sword(g):
    x, y, z = -16.67, DECK + 1.46, 1.96
    die(g, "keel", x, y - 0.69, z, 0.75, 0.43)
    die(g, "endgrain", x, y - 0.26, z, 0.65, 0.17)
    die(g, "iron", x, y - 0.21, z, 0.68, 0.1)
    with g.layer(REST):
        g.box("moonsilver", x, y - 0.13, z, 0.23, 1.47, 0.071)
        g.box("bluegreen", x, y - 0.12, z - 0.042, 0.094, 1.41, 0.052)
        g.box("oldgold", x, y + 1.32, z, 0.75, 0.132, 0.21)
        g.box("jade", x, y + 1.42, z, 0.21, 0.14, 0.21)
        g.box("charcoal", x, y + 1.53, z, 0.136, 0.51, 0.16)
        g.box("brassband", x, y + 2.01, z, 0.18, 0.12, 0.18)
        for k in (-1, 1):
            g.beam("brass", (x + 0.28 * k, y + 1.39, z), (x + 0.45 * k, y + 1.26, z), 0.099)
        g.beam("verm", (x, y + 2.04, z), (x + 0.34, y + 1.82, z))
        g.box("verm", x + 0.35, y + 1.42, z, 0.09, 0.46, 0.11)
        # 鱼竿从陆停舟手边探出，避开船头正前方的礁石。拔剑时连竿带线一起收走。
        tip = (-25.25, SEA + 8.5, 8)
        g.beam("pole", (-18.5, SEA + 6.63, 3.25), (-22, SEA + 8, 5.5), 0.1)
        g.beam("pole", (-22, SEA + 8, 5.5), tip, 0.08)
        g.box("twine", tip[0], SEA + 0.22, tip[2], 0.0625, tip[1] - SEA - 0.22, 0.0625)
        g.box("verm", tip[0], SEA, tip[2], 0.16, 0.24, 0.16)


def build():
    g = landscape("lu", "沉舟剑坞", 94, 58, 40)
    coast(g)
    main = Hull(g, 0, 2, DECK, 44, 6.1, 0)
    main.skin(main=True)
    main.mast(-7.6, 21, "sailred", 13.4, 1, 7, True)
    main.cable((-21.8, 3, 0), (-7.6, 20.1, 0), 0.77, w=0.13)
    main.cable((-7.6, 19.6, 0), (18, 6, -3), 1.43, "iron", 0.085)
    # 留在海侧的半根桅杆，接战后的折断方向避开岸边的舷梯。
    for px in (3.4, 6.7):
        g.box("keel", px, DECK, 5.82, 0.75, 0.44, 0.72)
        g.box("goldchain", px, DECK + 0.44, 5.82, 0.72, 0.125, 0.7)
        with g.layer(REST):
            g.box("pole", px, DECK + 0.52, 5.82, 0.52, 5.22, 0.47)
            g.box("iron", px, DECK + 4.32, 5.82, 0.61, 0.24, 0.52)
        with g.layer(ACTIVE):
            g.box("pole", px, DECK + 0.52, 5.82, 0.52, 1.14, 0.47)
            g.beam("pole", (px, DECK + 1.64, 5.82), (px + 0.7, DECK + 0.18, 9.22), 0.52)
            g.box("endgrain", px, DECK + 1.66, 5.82, 0.44, 0.1, 0.4)
    with g.layer(REST):
        craft.suspended(g, (3.4, DECK + 4.52, 5.82), (6.7, DECK + 4.52, 5.82), 0.44)
    cabin(g)
    back = Hull(g, -8.7, 18, 12.36, 35, 4.5, -11)
    back.skin(broken=True)
    back.mast(-7.3, 15.8, "ivorycloth", 11, 1, 6, True)
    back.broken(6, 6.05)
    side = Hull(g, -23.65, -10.9, 11.73, 23, 3.5, 21)
    side.skin(broken=True)
    side.broken(-3, 6.9, -1)
    for i in range(4):
        craft.casket(g, -20.3 + i, 11.81, -9.3 + i * 0.33, 0.79, jar=not i % 3)
    craft.suspended(g, (-7.6, DECK + 17.8, 2), back.pos(-7.3, 15.3, 0), 2.63, "twine", 0.126)
    dock(g, 0, -15.15, -3.34, 12.04, DECK + 0.08, 4.38)
    dock(g, 1.75, 7.1, 13.02, DECK + 0.13, 12.59, 3)
    dock(g, -14, -1.34, -6.93, DECK + 0.58, 13.08, 2.72, False)
    for x, z in [(-7.82, -1.9), (-5.7, 6.3), (7, -2.3), (8.32, -1.05), (8.07, -2.81), (12.3, 6.66)]:
        craft.casket(g, x, DECK + 0.05, z, 0.91, jar=x > 8.3)
    sword(g)
    return g
