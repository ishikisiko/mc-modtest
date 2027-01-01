"""青丘月泽的坡地、白花林和山涧。只导出林带以内的地形，远山沿用灵岳地表。"""

from math import ceil, cos, floor, hypot, pi, sin, tau
from random import Random

import numpy as np

R, H = 216, 140
W = 2 * R
(
    AIR,
    CLIFF,
    SHALE,
    CAP,
    MOSS,
    BARK,
    PINE,
    LEAF,
    SHADE,
    PETAL,
    SNOW,
    TRAIL,
    WATER,
    CREST,
) = range(14)


def ease(t):
    t = np.clip(t, 0, 1)
    return t * t * (3 - t * 2)


class Basin:
    def __init__(self, radius, extent):
        self.radius = radius
        self.extent = extent
        self.blocks = np.zeros((W, H, W), dtype=np.uint8)
        self.rng = Random(273369)
        self.noise_rng = np.random.default_rng(273369)
        self.ground = self.landscape()
        self.forest()
        self.cascades()

    def noise(self, pitch):
        k = ceil(W / pitch) + 2
        grid = self.noise_rng.uniform(-1, 1, (k, k))
        u = (np.arange(W) + 0.5) / pitch
        i = u.astype(int)
        a = ease(u - i)
        rows = grid[:, i] * (1 - a) + grid[:, i + 1] * a
        return rows[i] * (1 - a[:, None]) + rows[i + 1] * a[:, None]

    def landscape(self):
        X, Z = np.meshgrid(np.arange(-R, R) + 0.5, np.arange(-R, R) + 0.5)
        A, D = np.arctan2(Z, X), np.hypot(X, Z)
        broad = self.noise(27)
        fine = self.noise(7)
        fleck = self.noise(3)
        warp = self.noise(14)
        # 压低水线附近的起伏，留出平缓的湖滩。
        shore = (
            101
            + 5 * np.sin(5 * A + 0.2)
            + 4 * np.cos(8 * A)
            + 3 * np.sin(13 * A)
            + 3 * fine
            + 4 * broad
        )
        shore = np.maximum(93, shore)
        landing = ease((18 - abs(X)) / 10) * ease((Z - 70) / 18)
        shore = (
            shore * (1 - landing) + (96 + 1.5 * fine + 1.1 * np.sin(X * 0.57)) * landing
        )
        d = D - shore
        low = 0.9 + 0.23 * np.maximum(d, 0) + 2.5 * broad + 1.3 * fine + 0.8 * fleck
        low = np.minimum(low, 1.7 + 0.30 * np.maximum(d, 0))
        low = np.maximum(1, low)
        high = 5 + (d - 20) * (0.14 + 0.29 * abs(broad)) + 13 * broad + fine * 2
        peaks = np.zeros_like(d)
        # 山脊中间留一处低口，两侧峰顶高低错落。
        summits = [
            (-193, -130, 47, 50, 97),
            (-162, -99, 31, 37, 62),
            (-137, -157, 32, 43, 98),
            (-114, -155, 34, 41, 80),
            (-83, -181, 17, 26, 56),
            (-65, -178, 10, 27, 31),
            (-32, -175, 21, 35, 22),
            (-6, -184, 16, 29, 51),
            (15, -156, 13, 19, 36),
            (42, -199, 13, 19, 52),
            (57, -188, 26, 49, 66),
            (96, -162, 27, 46, 87),
            (118, -135, 32, 31, 106),
            (162, -144, 42, 51, 76),
            (177, -78, 54, 35, 71),
            (153, -43, 32, 23, 46),
            (196, 3, 40, 40, 102),
            (163, 21, 35, 32, 69),
            (179, 76, 47, 32, 78),
            (142, 99, 30, 31, 53),
            (131, 158, 51, 52, 81),
            (95, 163, 33, 29, 91),
            (50, 148, 25, 36, 44),
            (24, 183, 22, 27, 65),
            (-18, 189, 37, 37, 56),
            (-70, 165, 27, 39, 80),
            (-96, 179, 41, 44, 97),
            (-133, 134, 35, 28, 55),
            (-173, 114, 49, 44, 71),
            (-142, 73, 29, 29, 48),
            (-186, 28, 42, 35, 86),
            (-162, -20, 35, 27, 62),
            (-199, -64, 39, 50, 93),
            (-92, -100, 24, 25, 51),
            (-115, -78, 29, 24, 36),
            (-78, -119, 26, 28, 45),
            (129, -64, 31, 32, 39),
            (62, -138, 30, 26, 27),
            (-128, 23, 22, 18, 21),
            (13, 137, 32, 25, 23),
            (-54, 127, 24, 23, 39),
        ]
        xx = X + 7 * broad + 3.2 * fine + 1.35 * fleck
        zz = Z + 5 * warp - 2 * fine + fleck
        for x, z, rx, rz, h in summits:
            k = np.maximum(
                0, 1 - (abs((xx - x) / rx) ** 2.35 + abs((zz - z) / rz) ** 2.35)
            )
            peaks = np.maximum(peaks, h * (k**0.66))
        terraces = peaks + 3 * fine + 1.6 * fleck + broad * 4
        ridges = np.maximum(high, terraces)
        ramp = ease((d - 4) / 25)
        ground = low * (1 - ramp) + ramp * np.maximum(ridges, low)
        # 青丘祠基座与穿出花林的山道。
        forecourt = (
            ease((35 - abs(X - 50)) / 9) * ease((Z + 134) / 15) * ease((-Z - 78) / 12)
        )
        ground = ground * (1 - forecourt) + np.minimum(ground, 3.6 + fine) * forecourt
        path = ease((14 - abs(X)) / 6) * ease((Z - 75) / 15) * ease((142 - Z) / 24)
        ground = (
            ground * (1 - path)
            + np.maximum(0.7, 1.2 + (Z - 96) * 0.18 + 1.3 * fine) * path
        )
        # 瀑口下方留水潭，崖边保留陡坎。
        edge = -99 + fine * 1.5 + 3.2 * np.cos(X * 0.23)
        shelf = ease((23 - abs(X + 69)) / 5) * ease((Z + 127) / 12)
        plateau = ease((edge - Z) / 3) * shelf
        ground = np.maximum(ground, plateau * (31 + 6 * fine + 3 * fleck))
        stream = (abs(X + 69) < 12) & (Z >= -106) & (Z < -70)
        ground = np.where(
            stream & (Z > -97),
            np.minimum(ground, np.maximum(0, (-Z - 79) * 0.4)),
            ground,
        )
        ground[(d < 0) & (plateau < 0.04)] = 0
        valley = ease((-Z - 139) / 35) * ease((40 - abs(X + 42)) / 14)
        ground *= 1.0 - valley * 0.38
        # 东岸溪汊从石桥下穿过。
        course = Z + 4 - 2.8 * np.sin((X - 110) * 0.24)
        creek = ease((X - 79) / 14) * ease((156 - X) / 21)
        shelf = ease((20 - abs(course)) / 8) * creek
        ground = ground * (1 - shelf) + shelf * np.minimum(
            ground, 3.8 + 0.4 * fine + 0.05 * (X - 100)
        )
        trench = ease((10.0 + 1.75 * warp - abs(course)) / 5.0) * creek
        ground *= 1.0 - trench
        # 山肩先降低，再交给外围接坡带衔接原生地形。
        ground = np.minimum(ground, np.maximum(4.0, (self.extent - D) * 1.36 + 4))
        ground[D < self.radius + 2] = 0
        field = np.rint(np.clip(ground, 0, H - 18)).astype(int)
        slope = np.maximum.reduce(
            [abs(field - np.roll(field, i, a)) for i in [-1, 1] for a in [0, 1]]
        )
        for y in range(field.max()):
            mat = np.where(
                (broad + 0.55 * fine + 0.2 * fleck + 0.17 * sin(y * 0.29)) < -0.35,
                SHALE,
                CLIFF,
            )
            top = np.where((field < 14) | (slope < 3) | (fine > 0.23), CAP, CLIFF)
            mat = np.where(field == y + 1, top, mat)
            mat = np.where(
                (field == y + 2) & (top == CAP) & (fine > -0.4) & (y >= 1), MOSS, mat
            )
            self.blocks[:, y] = np.where(field > y, mat, 0)
        return field

    def zyx(self, x, y, z, dx, dy, dz):
        return (
            slice(max(0, z + R), max(0, z + dz + R)),
            slice(max(0, y), max(0, y + dy)),
            slice(max(0, x + R), max(0, x + dx + R)),
        )

    def fill(self, x, y, z, dx, dy, dz, mat, mode="set"):
        s = self.zyx(x, y, z, dx, dy, dz)
        if mode == "empty":
            t = self.blocks[s]
            t[t == 0] = mat
        else:
            self.blocks[s] = mat

    def stroke(self, a, b, thickness, mat, mode="set"):
        steps = max(1, max(abs(round(i) - round(j)) for i, j in zip(a, b)))
        for k in range(steps + 1):
            x, y, z = [round(i + (j - i) * k / steps) for i, j in zip(a, b)]
            t = max(1, round(thickness * (1 - 0.45 * k / steps)))
            self.fill(x - t // 2, y, z - t // 2, t, t, t, mat, mode)

    def surface(self, x, z):
        return int(self.ground[z + R, x + R])

    def boulder(self, x, y, z, size, height, moss=True):
        drift = self.rng.uniform(-0.28, 0.28)
        width = self.rng.uniform(0.54, 1.0)
        base = min(0, y - 2) if y <= 2 else y - 2
        for h in range(base, y + height):
            f = max(0.0, (h - y) / height)
            r = size * (1.02 - 0.5 * f**3)
            t = floor(r * width)
            for j in range(-t, t + 1):
                edge = max(0.0, 1 - (abs(j) / (t + 0.5)) ** 2.5)
                a = round(r * edge**0.4)
                self.fill(
                    x - a + round(drift * (h - y)),
                    h,
                    z + j,
                    2 * a + 1,
                    1,
                    1,
                    CAP if moss and h == y + height - 1 else SHALE,
                    "empty",
                )

    def fir(self, x, y, z, h, wind=False):
        bend = (
            self.rng.choice([-1, 1]) * self.rng.uniform(0.10, 0.29)
            if wind
            else self.rng.uniform(-0.07, 0.07)
        )
        trunk = x + round(bend * h)
        self.stroke((x, y - 1, z), (trunk, y + h - 1, z), 1, BARK, "empty")
        n = 3 if h < 9 else 4
        for k in range(n):
            u = k / (n - 1)
            v = y + round(h * (0.43 + 0.53 * u))
            width = max(1, round((1 - 0.76 * u) * h * (0.34 if wind else 0.24)))
            dz = max(1, round(width * self.rng.uniform(0.56, 0.96)))
            a = (
                x
                + round((v - y) * bend)
                + (self.rng.choice([-1, 0, 1]) if k < n - 1 else 0)
            )
            self.fill(
                a - width, v, z - dz + 1, 2 * width + 1, 1, 2 * dz - 1, PINE, "empty"
            )
            self.fill(
                a - width + 1, v, z - dz, 2 * width - 1, 1, 2 * dz + 1, PINE, "empty"
            )
            self.fill(
                a - width // 2,
                v + 1,
                z - dz // 2,
                2 * (width // 2) + 1,
                1,
                2 * (dz // 2) + 1,
                LEAF,
                "empty",
            )
        if not wind:
            self.fill(trunk, y + h, z, 1, 2, 1, LEAF, "empty")

    def flower_tree(self, x, y, z, h, lean=0, hero=False):
        span = h * (0.77 if hero else 0.67)
        reach = lean * h
        stem = (
            x + round(reach * 0.26),
            y + round(h * 0.27),
            z + self.rng.choice([-1, 0, 1]),
        )
        crown = (
            x + round(reach * 0.72),
            y + round(h * 0.59),
            z + self.rng.choice([-1, 0, 1]),
        )
        width = 3 if hero else (2 if h >= 10 else 1)
        self.stroke((x, y - 1, z), stem, width, BARK)
        self.stroke(stem, crown, width, BARK)
        for angle in np.arange(0, tau, tau / 5):
            dx, dz = round(cos(angle) * width * 1.45), round(sin(angle) * width * 1.45)
            self.stroke(
                (x, y + 1, z), (x + dx, y, z + dz), max(1, width - 1), BARK, "empty"
            )
        clusters = []
        n = 7 if hero else 5
        twist = self.rng.random() * pi
        for k in range(n + 1):
            a = k * 2.4 + twist
            reach_k = self.rng.uniform(0.52, 0.94) if k != n else 0.05
            dx, dz = int(cos(a) * span * reach_k), int(sin(a) * span * reach_k)
            cy = y + round(h * (1.0 if k == n else self.rng.uniform(0.61, 0.88)))
            cx, cz = x + round(reach) + dx, z + dz
            elbow = (
                round(crown[0] + (cx - crown[0]) * 0.62),
                cy - self.rng.randint(1, 3),
                z + round(dz * 0.53),
            )
            self.stroke(crown if k % 3 else stem, elbow, 2 if hero else 1, BARK)
            self.stroke(elbow, (cx, cy, cz), 1, BARK)
            r = max(2, int(h * self.rng.uniform(0.24, 0.37))) + int(hero)
            clusters.append((cx, cy, cz, r))
        for cx, cy, cz, r in sorted(clusters, key=lambda p: p[1], reverse=True):
            rz = max(2, r + self.rng.choice([-1, 0, 0, 1]))
            for dx in range(-r, r + 1):
                for dz in range(-rz, rz + 1):
                    d = (dx / (r + 0.25)) ** 2 + (dz / (rz + 0.25)) ** 2
                    if d > self.rng.uniform(0.81, 1.18):
                        continue
                    top = cy + round((1 - d) * r * 0.49 + self.rng.uniform(-0.38, 0.38))
                    under = cy - self.rng.choices([0, 1, 2], [0.24, 0.66, 0.1])[0]
                    if d > 0.38 and self.rng.random() < (0.28 if hero else 0.14):
                        drop = 1
                        self.fill(
                            cx + dx, under - drop, cz + dz, 1, drop, 1, TRAIL, "empty"
                        )
                    self.fill(
                        cx + dx,
                        under,
                        cz + dz,
                        1,
                        max(1, top - under),
                        1,
                        SHADE if d < 0.61 else PETAL,
                        "empty",
                    )
                    self.fill(
                        cx + dx,
                        top,
                        cz + dz,
                        1,
                        1,
                        1,
                        SNOW if d < 0.66 else PETAL,
                        "empty",
                    )

    def forest(self):
        locked = []
        for x, z, h, tilt in [
            (-11, 100, 15, 0.02),
            (12, 99, 14, -0.05),
            (-14, 112, 16, 0.19),
            (11, 114, 15, -0.21),
            (28, -94, 12, -0.18),
            (73, -90, 15, -0.28),
            (16, -109, 16, -0.24),
            (-89, -67, 14, 0.35),
            (-47, -91, 13, 0.17),
            (-101, 8, 14, 0.32),
            (92, 44, 13, -0.17),
            (-49, 89, 13, -0.19),
            (-38, 94, 16, 0.22),
            (-24, 101, 12, -0.15),
            (29, 98, 15, -0.16),
        ]:
            y = max(1, self.surface(x, z))
            if not self.surface(x, z):
                self.boulder(x, 0, z, 4, 2)
            self.flower_tree(x, y, z, h, tilt, True)
            locked.append((x, z, 11))
        for k in range(1350):
            a = self.rng.uniform(0, tau)
            d = self.rng.uniform(94, 143)
            x, z = round(d * cos(a)), round(d * sin(a))
            y = self.surface(x, z)
            if (
                hypot(x, z) > self.extent - 10
                or y < 1
                or y > 18
                or (21 < x < 80 and -129 < z < -78)
                or (abs(x) < 12 and z > 78)
            ):
                continue
            if (-94 < x < -52 and -110 < z < -68) or (x > 89 and abs(z + 4) < 16):
                continue
            if any(hypot(x - u, z - v) < r for u, v, r in locked):
                continue
            if sin(6 * a + 1) + 0.68 * cos(11 * a) < -0.4 and self.rng.random() < 0.83:
                continue
            h = self.rng.randint(7, 12)
            self.flower_tree(x, y, z, h, self.rng.uniform(-0.34, 0.34))
            locked.append((x, z, self.rng.randint(7, 11)))
        for k in range(3100):
            x, z = self.rng.randint(9 - R, R - 10), self.rng.randint(9 - R, R - 10)
            y = self.surface(x, z)
            if (
                hypot(x, z) > self.extent - 9
                or y < 4
                or (y < 15 and self.rng.random() < 0.55)
                or (18 < x < 82 and -129 < z < -74)
            ):
                continue
            if (
                (-95 < x < -50 and -122 < z < -68)
                or (abs(x) < 14 and z > 77)
                or (x > 85 and abs(z + 4) < 21)
            ):
                continue
            if any(hypot(x - u, z - v) < r * 0.8 for u, v, r in locked):
                continue
            if self.blocks[z + R, y, x + R] or self.surface(x + 2, z) - y > 4:
                continue
            self.fir(x, y, z, self.rng.randint(5, 14), self.rng.random() < 0.47)
        for k in range(100):
            a = self.rng.uniform(0, tau)
            d = self.rng.uniform(96, 115)
            x, z = round(d * cos(a)), round(d * sin(a))
            if (
                (abs(x) < 18 and z > 65)
                or (19 < x < 83 and -126 < z < -68)
                or (x > 85 and abs(z + 4) < 22)
            ):
                continue
            if self.surface(x, z) > 6 or any(
                hypot(x - u, z - v) < r * 0.25 for u, v, r in locked
            ):
                continue
            r = self.rng.randrange(1, 5)
            self.boulder(
                x, self.surface(x, z), z, r, self.rng.randint(1, round(1.5 * r) + 2)
            )

    def cascades(self):
        for x, z, sz, h in [
            (-93, -100, 11, 43),
            (-83, -103, 8, 39),
            (-52, -107, 11, 32),
            (-89, -91, 8, 17),
            (-58, -94, 6, 14),
            (-79, -88, 5, 7),
            (-73, -92, 4, 4),
        ]:
            self.boulder(x, 0, z, sz, h)
            self.fir(x, h, z, self.rng.randint(8, 13), True)
        # 主瀑两侧的小瀑从不同高度流下。
        for x, z, w, h in [
            (-82, -94, 2, 28),
            (-78, -97, 3, 37),
            (-74, -98, 6, 36),
            (-66, -99, 3, 33),
            (-62, -99, 1, 29),
            (-59, -92, 2, 17),
        ]:
            self.fill(x - 2, 0, z - 12, w + 4, h, 12, SHALE)
            self.fill(x - 2, h - 2, z - 12, w + 4, 2, 12, CLIFF)
            self.fill(x - 1, h, z - 11, w + 2, 6, 12, AIR)
            self.fill(x, h, z - 11, w, 1, 11, WATER)
            self.fill(x, 0, z, w, h + 1, 1, WATER)
            self.fill(x, 0, z + 1, w, 1, 2, CREST)
            self.fill(x, 1, z + 1, w, h + 2, 10, AIR)
            for i in range(w):
                m = round(10 + 3 * sin(x + i) + 1.6 * cos((x + i) * 0.64))
                if i == 0 or i == w - 1:
                    m -= 4
                self.fill(x + i, 0, z + 1, 1, m, 2, WATER)
                self.fill(x + i, 0, z + 3, 1, max(1, m - 1), 1, WATER)
                self.fill(x + i, m - 1, z + 1, 1, 1, 2, CREST)
                if i == 0:
                    self.boulder(x - 1, m - 5, z + 1, 2, 5)
        # 上游峡口保留岩脊、苔台和迎风的松树。
        for x, z, sz, h in [
            (-76, -119, 13, 52),
            (-55, -113, 11, 41),
            (-85, -114, 12, 47),
            (-82, -87, 5, 5),
            (-72, -86, 2, 2),
            (-54, -86, 4, 5),
            (-69, -86, 2, 1),
            (-66, -93, 3, 3),
            (-86, -85, 3, 7),
            (-79, -93, 4, 13),
            (-64, -91, 4, 6),
        ]:
            self.boulder(x, 0, z, sz, h)
            if h >= 40 or h == 13:
                self.fir(x, h, z, 8, True)
        for x, z, h in [(-86, -97, 34), (-80, -96, 32), (-68, -97, 32), (-63, -96, 16)]:
            for k in range(4):
                offset = int(k > 2)
                self.fill(x - offset, 0, z - 4, 2 + offset, h + 3 - k * 4, 6 + k, CLIFF)
                self.fill(x - offset, h + 3 - k * 4, z - 4, 2 + offset, 1, 6 + k, CAP)
        # 下潭溢水形成第二层瀑布，水帘背后补足岩壁。
        for x in range(-77, -68):
            h = round(6.2 + 1.3 * cos(x * 2.43))
            z = round(-87.0 + 1.2 * cos(x * 0.87))
            self.fill(x, 0, -96, 1, h, z + 96, CLIFF)
            self.fill(x, h, -95, 1, 1, z + 96, WATER)
            self.fill(x, 0, z, 1, h, 1, WATER)
            self.fill(x, 0, z + 1, 1, h + 1, 4, AIR)
            self.fill(x, 0, z + 1, 1, 1, 1, CREST)

        for x, z in [(-86, -95), (-59, -111), (-89, -109)]:
            column = self.blocks[z + R, :, x + R]
            soil = np.nonzero((column == CLIFF) | (column == SHALE) | (column == CAP))[
                0
            ]
            if len(soil):
                self.fir(x, int(soil[-1]) + 1, z, 11, True)
