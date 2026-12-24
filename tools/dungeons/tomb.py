"""沉渊古陵。神道从两阙之间下行；地下三层围绕同一口采光井展开。"""

from math import cos, hypot, pi, sin

from .craft import (
    arch,
    brush,
    casket,
    flag,
    ground,
    hip_roof,
    lamp,
    line,
    pine,
    post,
    rail,
    seal_disk,
    shelf,
    stone_lamp,
    suspended,
    tree,
    vine,
    water_fall,
)
from .geometry import LAND, MATERIAL, ROOF, World, noise, octdist
from .trees import limb

WELL = 19
SURFACE, CRYPT = 2048, 4096


def landscape(g):
    # 两组崖峰之间留出凹形山门。三层地室的外廓埋进同一片山体。
    peaks = [
        (-40, -21, 91, 14),
        (-30, -15, 87, 13),
        (-54, -18, 76, 12),
        (28, -21, 85, 17),
        (40, -24, 98, 12),
        (46, -12, 83, 13),
        (10, -18, 84, 18),
        (-5, -15, 83, 15),
        (-53, 19, 77, 14),
        (43, 31, 81, 16),
        (-33, 43, 74, 16),
        (9, 51, 70, 16),
        (-45, -47, 73, 11),
        (37, -46, 66, 10),
        (-38, -60, 63, 10),
        (56, 11, 75, 10),
    ]
    with g.layer(LAND):
        for z in range(-77, 67):
            for x in range(-65, 66):
                n = noise(x, z, 7, 53)
                v = noise(x, z, 2.8, 13)
                r = (abs(x / 63) ** 3.2 + abs((z + 4) / 70) ** 3.2) ** 0.3125
                # 转角外墙与室内空气都须归入地宫，接坡不能从墓室内穿过。
                basement = abs(x) <= 54 and -48 <= z <= 60 and (z >= -32 or abs(x) >= 27)
                if not basement and r > 1.018 + 0.042 * n and not (abs(x) < 8 and z < -69):
                    continue
                h = 47 + round(3 * n + 1.5 * v)
                for a, b, H, R in peaks:
                    d = hypot(x - a, z - b) / R
                    if d < 1.53:
                        t = H - (H - 47) * min(1, d**2.35) + n * 5 + v * 2.4
                        h = max(h, round(t))
                if -32 <= z <= -5 and abs(x) < 33:
                    h = max(h, round(81 - max(0, abs(x) - 14) * 0.64 + 5 * n + v * 3 - max(0, z + 17)))
                if z < -32 and abs(x) < 31:
                    h = min(h, 42 + round(1.2 * n + v))
                if z >= -32 and abs(x) < 50 and z <= 52:
                    h = max(h, 46)
                if abs(x) < 9 and z < -67:
                    h = min(h, 43)
                if abs(x) < 22 and z < -69:
                    h = min(h, 42)
                if abs(x) >= 27 and z < -32:
                    h = max(h, round(44 + (min(13, abs(x) - 26)) * (1.24 + n * 0.6) + v * 3))
                if 30 < abs(x) < 36 and -41 < z <= -28:
                    h = round(69 + n * 2 + v)
                h = max(12, min(98, h))
                cap = "moss" if n < 0.15 else "grass"
                if h > 60 and v < 0.02:
                    cap = "rock2"
                if h < 43:
                    cap = "shale"
                bottom = 0 if basement else max(0, int((r - 0.84) * 120))
                ground(g, x, z, h, cap, "shale", bottom)
                if h < 43:
                    g.fill("pond", x, h, z, x, 42, z)
        for s in (-1, 1):
            for x in range(27, 31):
                g.fill("shale", s * x, 43, -34, s * x, 67, -26)
                g.fill("water", s * x, 68, -34, s * x, 68, -26)
            water_fall(g, 29 * s, 68, -35, 43, 4)
            for x, z, h in [
                (46, -37, 13),
                (38, -51, 14),
                (51, -32, 15),
                (33, -28, 15),
                (43, -21, 11),
                (26, -15, 12),
                (55, 4, 15),
                (52, 24, 14),
                (41, 33, 15),
                (27, 36, 16),
                (36, 51, 17),
                (15, 52, 14),
                (21, -2, 11),
                (30, 12, 14),
                (44, -8, 16),
                (35, -55, 12),
                (34, -62, 11),
            ]:
                z += g.rng.randint(-3, 3)
                y = g.surface(s * x, z)
                if 43 < y < 90:
                    pine(g, s * x, y, z, h, g.rng.randint(-3, 3))
            for x, z, h in [
                (24, -30, 9),
                (35, -38, 13),
                (46, -49, 11),
                (39, 10, 10),
                (17, 45, 12),
                (25, 54, 9),
                (16, -21, 12),
                (48, -26, 11),
            ]:
                y = g.surface(s * x, z)
                if 43 < y < 90:
                    tree(g, s * x, y, z, h, "olive" if z < 0 else "green")
        for _ in range(222):
            x, z = g.rng.randint(-56, 55), g.rng.randint(-55, 54)
            if abs(x) > 30 or (z > 0 and octdist(x, z - WELL) > 22) or (-28 < z < -8):
                brush(g, x, g.surface(x, z), z, g.rng.choice((1, 2, 2, 3)))
        # 崖缝垂藤，避开石阙和中央的门洞。
        for _ in range(73):
            x, z = g.rng.randint(-52, 52), g.rng.randint(-57, 10)
            if abs(x) <= 25 or abs(x) > 40:
                continue
            h = g.surface(x, z)
            lower = g.surface(x, z - 1)
            if h - lower > 3 and h > 47:
                for j in range(g.rng.randint(2, min(10, h - lower))):
                    g.box("fern" if j % 3 == 0 else "pine", x, h - j - 1, z - 0.61, 0.56, 0.99, 0.24)


def chamber(g, x, y, z, rx, rz, h, octagon=False):
    x0, x1 = x - rx, x + rx
    z0, z1 = z - rz, z + rz
    if octagon:
        g.oct("basalt", x, y - 2, z, rx + 2, height=h + 3)
        g.oct(None, x, y, z, rx, height=h)
        g.oct("flag", x, y - 1, z, rx)
        g.oct("jade2", x, y - 1, z, rx - 2, rx - 3)
        for layer in (0, 1, h - 2, h - 1):
            g.oct("granite" if layer % 2 == 0 else "jade2", x, y + layer, z, rx + 1, rx)
    else:
        g.fill("basalt", x0 - 1, y - 2, z0 - 1, x1 + 1, y + h, z1 + 1)
        g.fill(None, x0, y, z0, x1, y + h - 1, z1)
        g.floor("flag", x0, y, z0, x1, z1)
        for j in (1, 2, 4):
            if j >= min(rx, rz):
                continue
            mat = "dark" if j == 1 else "jade2" if j == 2 else "granite"
            for s in (-1, 1):
                g.floor(mat, x0 + j, y, z + s * (rz - j), x1 - j, z + s * (rz - j))
                g.floor(mat, x + s * (rx - j), y, z0 + j, x + s * (rx - j), z1 - j)
        for level in (0, h - 1):
            for s in (-1, 1):
                g.fill("granite", x0 - 1, y + level, z + s * (rz + 1), x1 + 1, y + level, z + s * (rz + 1))
                g.fill("granite", x + s * (rx + 1), y + level, z0, x + s * (rx + 1), y + level, z1)
        with g.layer(ROOF):
            for i in range(min(3, h // 4)):
                for s in (-1, 1):
                    g.fill(
                        "tomb" if i != 1 else "jade2",
                        x0,
                        y + h - 2 + i // 2,
                        z + s * (rz - i),
                        x1,
                        y + h - 2 + i // 2,
                        z + s * (rz - i),
                    )
                    g.fill(
                        "tomb" if i != 1 else "jade2",
                        x + s * (rx - i),
                        y + h - 2 + i // 2,
                        z0,
                        x + s * (rx - i),
                        y + h - 2 + i // 2,
                        z1,
                    )
    with g.layer(ROOF):
        if octagon:
            g.oct("dark", x, y + h, z, rx + 1)
        else:
            g.fill("dark", x0, y + h, z0, x1, y + h, z1)


def link(g, x0, z0, x1, z1, y, r=3, h=7):
    # 直廊在两端穿进原有墙体一格，后开洞，避免封死侧室。
    xa, xb = min(x0, x1), max(x0, x1)
    za, zb = min(z0, z1), max(z0, z1)
    horizontal = x0 != x1
    if horizontal:
        za -= r
        zb += r
    else:
        xa -= r
        xb += r
    for t in (-1, 1):
        if horizontal:
            g.fill("basalt", xa + 1, y - 1, z0 + t * (r + 1), xb - 1, y + h, z0 + t * (r + 1))
        else:
            g.fill("basalt", x0 + t * (r + 1), y - 1, za + 1, x0 + t * (r + 1), y + h, zb - 1)
    g.fill(None, xa, y, za, xb, y + h - 1, zb)
    g.floor("flag", xa, y, za, xb, zb)
    with g.layer(ROOF):
        g.fill("tomb", xa, y + h, za, xb, y + h, zb)
    for i in range(1, max(xb - xa, zb - za), 6):
        if (horizontal and xa + i > xb) or (not horizontal and za + i > zb):
            continue
        x, z = (xa + i, z0) if horizontal else (x0, za + i)
        for t in (-1, 1):
            a, b = (x, z + t * r) if horizontal else (x + t * r, z)
            g.box("granite", a, y, b, 0.92, h, 0.92)
            g.box("brass", a, y + h - 1.76, b, 1.06, 0.23, 1.06)
            g.box("jade2", a, y + h - 1.45, b, 1.4, 0.72, 1.4)
            if i % 12 == 1:
                lamp(
                    g,
                    a if horizontal else a - t * 0.84,
                    y + 3.9,
                    b - t * 0.84 if horizontal else b,
                    0.85,
                    True,
                    h - 3.9,
                )
        g.box(
            "granite",
            x,
            y + h - 0.89,
            z,
            1.13 if horizontal else 2 * r + 0.3,
            0.9,
            2 * r + 0.3 if horizontal else 1.13,
        )


def column(g, x, y, z, h, size=1.45, warm=False):
    mats = (
        ("granite", "flag", "dark", "patina", "brass")
        if not warm
        else ("granite", "stone", "dark", "bronze", "brass")
    )
    g.box(mats[0], x, y, z, size, h, size)
    for mat, dy, width, height in [
        (2, 0, 1.68, 0.47),
        (1, 0.44, 1.47, 0.37),
        (3, 0.81, 1.3, 0.38),
        (4, 1.18, 1.12, 0.16),
        (4, h - 2.25, 1.1, 0.22),
        (3, h - 2.03, 1.27, 0.6),
        (1, h - 1.48, 1.46, 0.48),
        (2, h - 1, 1.77, 0.99),
    ]:
        g.box(mats[mat], x, y + dy, z, width * size, height, width * size)
    for t in (-1, 1):
        for side in (True, False):
            g.box(
                "tablet",
                x + t * size * 0.505 if side else x,
                y + 1.42,
                z if side else z + t * size * 0.505,
                0.08 if side else 0.64 * size,
                h - 3.84,
                0.64 * size if side else 0.08,
            )


def censer(g, x, y, z, scale=1, cool=False):
    s = scale
    for m, v, w, h in [
        ("dark", 0, 1.8, 0.25),
        ("bronze", 0.25, 1.14, 0.34),
        ("brass", 0.58, 1.56, 0.16),
        ("patina" if cool else "bronze", 0.75, 2.02, 0.49),
        ("brass", 1.22, 2.28, 0.21),
        ("blue" if cool else "ember", 1.42, 1.8, 0.12),
        ("aqua" if cool else "lamp", 1.53, 1.06, 0.58),
        ("blue" if cool else "core", 2.08, 0.52, 0.38),
    ]:
        g.box(m, x, y + v * s, z, w * s, h * s, w * s)
    for i in (-1, 1):
        g.box("brass", x + i * 1.11 * s, y + 1.12 * s, z, 0.19 * s, 0.93 * s, 0.32 * s)


def guardian(g, x, y, z, s=1):
    # 石兽面朝神道。宽爪、前倾额骨、两侧獠牙和沿脊鬃纹分别成形。
    def p(m, u, v, t, w, h, d):
        g.box(m, x + u * s, y + v, z + t, w, h, d)

    p("granite", 0, 0, 0, 7, 0.66, 5)
    p("flag", 0, 0.64, 0, 6.4, 0.37, 4.32)
    p("jade2", 0, 1, 0, 6.27, 0.24, 4.13)
    p("stone", 0, 1.22, 0, 6.64, 0.31, 4.56)
    for t in (-1, 1):
        p("tomb", -0.35, 1.53, t * 1.23, 4.7, 0.82, 1.03)
        p("stone", -1.46, 2.28, t * 1.06, 1.67, 1.55, 1.29)
        p("granite", 1.59, 1.59, t * 1.11, 1.15, 2.21, 0.95)
        for d in (-1, 0, 1):
            p("flag", 2.28, 1.53, t * 1.23 + d * 0.34, 0.88, 0.48, 0.28)
    p("tomb", -0.21, 2, 0, 4.8, 2.2, 2.53)
    p("granite", 0.14, 3.72, 0, 3.76, 1.23, 2.03)
    p("stone", 1.29, 3.15, 0, 2.37, 2.84, 3.04)
    p("granite", 1.94, 4.08, 0, 2.47, 1.96, 2.75)
    p("flag", 2.99, 4.32, 0, 1.38, 0.93, 2.17)
    p("dark", 3.51, 4.74, 0, 0.47, 0.59, 1.3)
    p("tomb", 2.81, 3.84, 0, 1.58, 0.36, 1.82)
    for t in (-1, 1):
        p("granite", 1.03, 5.51, 1.21 * t, 0.85, 1.14, 0.7)
        p("tomb", 2.92, 5.25, t * 0.89, 0.53, 0.48, 0.6)
        p("brass", 3.23, 5.32, t * 0.89, 0.13, 0.3, 0.29)
        p("stone", 2.88, 5.73, t * 0.89, 1.34, 0.43, 1.17)
        p("limestone", 3.24, 3.8, t * 0.93, 0.28, 0.86, 0.24)
        for j in range(3):
            p("flag", 0.3 + j * 0.54, 4.15 + j * 0.22, t * 1.48, 0.45, 1.13, 0.49)
    for j in range(4):
        p("granite", -2.5 + j * 0.7, 4.02 + j * 0.16, 0, 0.58, 1.03, 0.69)
    p("granite", -2.42, 3.6, 0, 0.88, 1.9, 0.64)
    p("stone", -2.84, 5, 0, 1.2, 0.65, 0.75)


def que(g, x, y, z):
    # 石阙的台、阙身、斗层、顶盖四段单独收分。
    for m, v, w, h in [
        ("granite", 0, 7, 1),
        ("flag", 1, 6.5, 0.52),
        ("tomb", 1.5, 5.75, 1.52),
        ("jade2", 3, 6, 0.4),
        ("granite", 3.4, 4.9, 7.4),
        ("dark", 10.75, 5.48, 0.66),
        ("patina", 11.41, 6, 0.37),
        ("stone", 11.78, 6.86, 0.64),
        ("brass", 12.37, 6.93, 0.17),
        ("granite", 12.55, 5.76, 1.54),
        ("tomb", 14.04, 7.35, 0.71),
        ("jade", 14.72, 8, 0.34),
    ]:
        g.box(m, x, y + v, z, w, h, w)
    for s in (-1, 1):
        g.box("tablet", x, y + 4, z + s * 2.5, 2.64, 6.2, 0.22)
        g.box("tablet", x + s * 2.5, y + 4, z, 0.22, 6.2, 2.64)
        for t in (-1, 1):
            g.box("flag", x + s * 2.32, y + 3.52, z + t * 2.32, 0.52, 7.17, 0.52)
            g.box("bronze", x + s * 2.61, y + 12.51, z + t * 2.61, 0.66, 1.57, 0.66)
            g.box("brass", x + s * 2.61, y + 13.4, z + t * 2.61, 0.79, 0.24, 0.79)
            if t == -1:
                lamp(g, x + s * 3.19, y + 10.64, z - 3.22, 0.84, True, 1.18)
    hip_roof(g, x, y + 15.36, z, 3, 3, 2.67, 1, "tomb")
    g.box("patina", x, y + 18.62, z, 2.29, 0.68, 2.29)
    g.box("brass", x, y + 19.21, z, 1.62, 0.44, 1.6)
    g.box("jade", x, y + 19.61, z, 0.89, 0.95, 0.9)


def cliff_portal(g):
    # 阶梯式崖门、深券门洞与浮雕整壁
    g.fill("tomb", -22, 43, -34, 22, 73, -27)
    g.fill("basalt", -14, 46, -35, 14, 77, -28)
    g.fill("granite", -11, 59, -36, 11, 76, -30)
    g.fill("dark", -9, 60, -37, 9, 76, -36)
    g.fill("flag", -10, 48, -38, 10, 49, -30)
    for i in range(4):
        g.fill("granite", -12 + i, 77 + i, -36, 12 - i, 77 + i, -28)
    for s in (-1, 1):
        for i in range(3):
            x = s * (12 + i * 4)
            top = 77 - i * 3
            g.fill("granite", x - 2, 44, -36 + i, x + 2, top, -29)
            g.fill("tomb", x - 1, 50, -37 + i, x + 1, top - 1, -36 + i)
            g.box("tablet", x, 60 - i * 2, -37.6 + i, 2.42, 14, 0.43)
            for t in (-1, 1):
                g.box("stone", x + 1.74 * t, 51, -37 + i, 0.61, top - 52, 0.93)
            for j, m in enumerate(("flag", "dark", "patina", "flag")):
                g.box(m, x, top + j * 0.57, -33 + i, 5.8 + j * 0.54, 0.62, 8.56 + j * 0.41)
            if i != 1:
                lamp(g, x, top - 6.7, -38.26 + i, 1.64, True, 6.83)
        column(g, s * 6.52, 50, -37, 11, 2.52)
        column(g, s * 9.13, 50, -39.15, 14, 2.32)
        for j in range(4):
            g.fill("stone", s * (17 + j), 48, -39 + j, s * (21 + j), 55 + j * 3, -36 + j)
            g.box("flag", s * (19 + j), 56 + j * 3, -37.5 + j, 5.33, 0.61, 4.44)
        for x in (12, 17, 21):
            g.box("dark", s * x, 47, -40, 4.31, 5.68, 6.71)
            g.box("flag", s * x, 52.6, -40, 4.63, 0.64, 6.95)
        censer(g, s * 12, 53.24, -41, 1.18, True)
        for j in range(5):
            g.box("patina", s * (9 + j * 1.27), 69 + j * 0.7, -38 + j * 0.04, 1.24, 1 + 0.41 * j, 0.86)
            g.box("brass", s * (9 + j * 1.27), 68.7 + j * 0.7, -38 + j * 0.04, 1.3, 0.24, 0.93)
        g.box("bronze", s * 8.79, 62, -38.15, 0.31, 13.7, 1.1)
        for yy in (62, 65, 68, 71, 74):
            g.box("brass", s * 8.78, yy, -38.71, 0.58, 0.6, 0.41)
    g.fill(None, -4, 50, -40, 4, 57, -23)
    g.fill(None, -3, 58, -40, 3, 58, -23)
    g.fill(None, -2, 59, -40, 2, 59, -23)
    for j in range(3):
        g.box(
            ("granite", "jade2", "stone")[j], 0, 59.46 + j * 0.47, -37.6, 15.4 + j * 2, 0.52, 3.1 + j * 0.34
        )
    for j in range(3):
        g.box(
            ("patina", "stone", "tomb")[j], 0, 76.65 + j * 0.55, -35.32, 22 + j * 1.42, 0.61, 6.43 + j * 0.63
        )
    g.box("border", 0, 61, -38.55, 16.5, 1, 1)
    seal_disk(g, 0, 68.83, -38.7, 7.48)
    g.box("dark", 0, 67.56, -37.99, 3.2, 3.23, 0.23)
    g.box("blue", 0, 68.52, -38.28, 1.2, 1.23, 0.24)
    hip_roof(g, 0, 79.5, -33, 12, 4, 3.9, 2, "tomb")
    for s in (-1, 1):
        for j in range(3):
            g.box("dark", s * (11.5 + j * 0.7), 79.07 + j * 0.57, -33, 1.9 - 0.23 * j, 2.6, 3.91 - j)
            g.box("jade", s * (11.5 + j * 0.7), 81.58 + j * 0.57, -33, 1.98 - 0.23 * j, 0.38, 4.09 - j)
        g.box("brass", s * 12.94, 83.02, -33, 0.97, 0.82, 1.4)
        for j in range(4):
            g.box("bronze", s * (3.52 + j * 1.15), 82.83, -33, 0.84, 0.74, 0.87)
            g.box("patina", s * (3.52 + j * 1.15), 83.48, -33, 1, 0.27, 1.07)
        # 厚门往里打开，铜钉在暗廊两侧形成两条清晰的边线。
        g.box("dark", s * 4.09, 50, -33.4, 0.57, 7.85, 6.49)
        for h in (50.54, 52.47, 55.37, 57.25):
            g.box("bronze", s * 3.77, h, -33.42, 0.27, 0.37, 6.63)
            for z in (-36, -34.42, -32.74, -31):
                g.box("brass", s * 3.58, h + 0.01, z, 0.23, 0.34, 0.32)
        for z in (-35, -30, -25):
            lamp(g, 3.38 * s, 56.5, z, 1.21, False, 1.61)
        for j in range(3):
            g.box("jade2", s * (4.7 + j * 0.54), 57.6 + j * 0.77, -37, 3.4 + j * 0.53, 0.77, 2.41)
        suspended(g, (s * 8.87, 69.5, -38.7), (s * 14.86, 64.73, -47), 3.91, "bronze", 0.25)
        suspended(g, (s * 8.87, 68.5, -38.7), (s * 14.86, 64.34, -47), 5.36, "iron", 0.21)
        for x, h, z, n in [
            (19, 73.6, -35.8, 6),
            (21, 70.6, -36, 11),
            (16, 75.2, -36.6, 4),
            (15.9, 61.83, -51, 3),
            (12, 80, -39, 4),
            (23, 72, -36, 8),
        ]:
            vine(g, x * s, h, z, n)
        g.box("patina", s * 5.28, 50, -38.26, 0.45, 7.92, 0.85)
        g.box("brass", s * 5.28, 52, -38.26, 0.5, 0.55, 1.21)
    for z in (-23.8, -27.4, -30.6):
        g.box("tomb", 0, 56.8, z, 9.1, 1.46, 0.95)
        g.box("jade2", 0, 56.28, z, 8.41, 0.58, 0.81)
    g.floor("flag", -5, 50, -39, 5, -34)


def avenue(g):
    g.fill("granite", -7, 39, -74, 7, 44, -38)
    # 石道前端逐级沉到水面，外沿露出拱券与水位线。
    for j in range(3):
        w = 9 - j
        g.fill("tomb", -w, 39, -77 + j, w, 42 + j, -77 + j)
        g.floor("flag", -w, 43 + j, -77 + j, w, -77 + j)
    for s in (-1, 1):
        for a in (10, 22):
            for z in (-53, -64):
                for j in range(6):
                    xx = a * s + g.rng.randrange(-3, 4)
                    zz = z + g.rng.randrange(-4, 5)
                    if abs(xx) >= 18 and g.get(xx, 42, zz) == MATERIAL["pond"]:
                        g.box("moss", xx, 43, zz, 0.9, 0.12, 0.79)
        for z in (-72.4, -69.25):
            g.box("granite", s * 7.36, 43.5, z, 1.25, 2.52, 1.34)
            g.box("flag", s * 7.36, 46, z, 1.37, 0.37, 1.38)
        g.box("jade2", s * 7.46, 44.67, -70.28, 0.46, 0.33, 7.8)
    g.floor("flag", -7, 46, -74, 7, -37)
    for x in (-4, 4):
        g.floor("dark", x, 46, -74, x, -42)
        g.floor("brass", x + (-1 if x < 0 else 1), 46, -74, x + (-1 if x < 0 else 1), -42)
    for z in (-70, -62, -54):
        g.oct("jade2", 0, 45, z, 3, 2)
        g.oct("granite", 0, 45, z, 2)
        g.oct("inlay", 0, 45, z, 1)
    for s in (-1, 1):
        g.fill("tomb", s * 8, 41, -67, s * 17, 44, -36)
        g.floor("flag", s * 8, 46, -67, s * 17, -36)
        for z in (-64, -54):
            guardian(g, 11 * s, 46, z, -s)
        for z in (-70, -60, -49):
            stone_lamp(g, s * 6.4, 46, z, True, 1.14)
        que(g, s * 15, 46, -47)
        for z in (-68, -58, -45):
            g.fill("granite", 20 * s - 2, 38, z - 2, 20 * s + 2, 44, z + 2)
            g.fill("tomb", 20 * s - 1, 45, z - 1, 20 * s + 1, 51 + (z % 3), z + 1)
            g.box("jade2", 20 * s, 51.72 + (z % 3), z, 3.61, 0.62, 3.61)
            g.box("tablet", 20 * s, 46.47, z - 1.52, 2, 4.21, 0.23)
        for z in range(-68, -42, 5):
            g.box("flag", s * 7.33, 46, z, 0.67, 1.28, 0.74)
            g.box("jade2", s * 7.33, 47.21, z, 0.8, 0.29, 0.78)
        for a, b in ((-69, -59), (-56, -52), (-48, -42)):
            line(g, "granite", s * 7.31, a, s * 7.31, b, 46.18, 0.72, 0.47)
            line(g, "jade", s * 7.31, a, s * 7.31, b, 46.91, 0.21, 0.58)
        g.fill("basalt", s * 8, 42, -43, s * 22, 46, -34)
        g.fill("flag", s * 8, 46, -43, s * 22, 46, -34)
    g.stair(0, 46, -42, 4, 11, "flag", solid=5)
    for t in (-1, 1):
        for i in range(4):
            g.fill("tomb", 6 * t, 46, -42 + i, 7 * t, 47 + i, -42 + i)
            g.box("patina", 6.5 * t, 48 + i, -42 + i, 2.09, 0.32, 1)
        censer(g, 6 * t, 46, -44, 1.02)
    cliff_portal(g)
    g.chest(0, 10, 46, -47, "神道东阙背后")


def spiral(g):
    # 石井各层走廊从同一根柱列向外扩。最下层蓄水，天光可以一直落到底部。
    g.oct("basalt", 0, 1, WELL, 20, height=45)
    g.oct(None, 0, 3, WELL, 18, height=96)
    g.oct("deepwater", 0, 2, WELL, 17)
    g.oct("pond", 0, 2, WELL, 12, 10)
    for y in (4, 19, 33, 47):
        g.oct("tomb", 0, y - 2, WELL, 19, 11)
        g.oct("flag", 0, y - 1, WELL, 19, 11)
        g.oct("jade", 0, y - 1, WELL, 12, 11)
        g.oct("dark", 0, y - 1, WELL, 17, 16)
        g.oct("jade2", 0, y - 3, WELL, 18, 12)
        for s in (-1, 1):
            for t in (-1, 1):
                a, b = 12.2 * s, 5.2 * t
                g.beam("patina", (a, y + 1, WELL + b), (5.2 * s, y + 1, WELL + 12.2 * t), 0.31)
                g.beam("granite", (a, y + 0.31, WELL + b), (5.2 * s, y + 0.31, WELL + 12.2 * t), 0.47)
                for j in range(4):
                    u, v = (12 - j * 2.26) * s, (5.2 + j * 2.26) * t
                    g.box("granite", u, y, WELL + v, 0.55, 1.22, 0.55)
                    g.box("jade", u, y + 1.13, WELL + v, 0.72, 0.24, 0.72)
            for p in (-1, 1):
                rail(g, s * 12.1, WELL + p * 2.9, s * 12.1, WELL + p * 5.26, y, "tomb")
                rail(g, p * 2.91, WELL + s * 12.1, p * 5.18, WELL + s * 12.1, y, "tomb")
    for i in range(8):
        a = (i + 0.5) * pi / 4
        x = round(cos(a) * 15.75)
        z = WELL + round(sin(a) * 15.75)
        for y, h in [(4, 13), (19, 12), (33, 12)]:
            column(g, x, y, z, h, 1.65)
            lamp(g, x * 0.882, y + h - 3.11, WELL + (z - WELL) * 0.882, 1.33, i % 2 == 0, 3.34)
        stone_lamp(g, x, 47, z, True, 1.11)
        column(g, x, 47, z, 4 + i % 3, 1.4)
    # 铺在井中的两座窄桥，分别对应不同楼层。
    for y, axis in ((33, "x"), (19, "z")):
        for t in range(-12, 13):
            x, z = (t, WELL) if axis == "x" else (0, WELL + t)
            xh, zh = (0, 2) if axis == "x" else (2, 0)
            g.floor("granite", x - xh, y, z - zh, x + xh, z + zh)
            g.floor("jade2", x, y, z, x, z)
            for s in (-1, 1):
                g.set("brass", x + xh * s, y - 1, z + zh * s)
        for s in (-1, 1):
            if axis == "x":
                rail(g, -12, WELL + s * 2.43, 12, WELL + s * 2.43, 33, "tomb", 4)
                arch(g, 0, 27.68, WELL + s * 1.8, 12, 3.51, "tomb", 1, thick=1.1)
            else:
                rail(g, s * 2.43, WELL - 12, s * 2.43, WELL + 12, 19, "tomb", 4)
                arch(g, s * 1.8, 13.76, WELL, 12, 3.48, "tomb", 1, "z", 1.1)
    # 悬环从井口吊下，四条受力链条连接檐墩。
    for r, y, m in [(8, 40, "patina"), (7, 40, "brass"), (6, 40, "dark"), (8, 41, "jade2")]:
        g.oct(m, 0, y, WELL, r, r - 1)
    for i in range(8):
        a = pi * 0.25 * i
        x = round(7 * cos(a))
        z = round(7 * sin(a))
        g.box("brass", x, 39.68, WELL + z, 1.13, 2.66, 1.13)
        g.box("blue", x, 39.39, WELL + z, 1.24, 0.47, 1.24)
        anchor = (16 * cos(a), 50.7, WELL + 16 * sin(a))
        g.box("granite", anchor[0], 47, anchor[2], 1.77, 4.18, 1.77)
        g.box("jade2", anchor[0], 50.47, anchor[2], 2.23, 0.54, 2.23)
        g.box("brass", anchor[0], 51.01, anchor[2], 1.26, 0.44, 1.26)
        suspended(g, (x, 42.04, WELL + z), anchor, 1.33, "bronze", 0.36, 20)
        if i % 2:
            for j in range(7):
                g.box("brass" if j % 2 == 0 else "bronze", x, 38.92 - j * 0.4, WELL + z, 0.18, 0.41, 0.19)
            lamp(g, x, 36.39, WELL + z, 1.08, False, 0.35)
    # 两侧石壁落水。
    for t in (-1, 1):
        for j in range(-1, 2):
            g.fill("stream", t * 11, 3, WELL + 4 + j, t * 11, 46, WELL + 4 + j)
            g.set("foam", t * 11, 2, WELL + 3 + j)
            g.fill("water", t * 12, 46, WELL + 4 + j, t * 20, 46, WELL + 4 + j)
            g.box("foam", t * 10.48, 6 + j * 2, WELL + 4 + j, 0.053, 33 - j * 3, 0.1)
    # 双梯在正环外缘穿过，不占井内桥面。
    for s in (-1, 1):
        g.fill("tomb", s * 17, 17, 7, s * 23, 41, 28)
        g.fill(None, s * 17, 19, 8, s * 22, 39, 27)
        g.fill(None, s * 15, 33, 7, s * 21, 39, 10)
        g.fill(None, s * 14, 19, 23, s * 22, 25, 26)
        g.floor("flag", s * 15, 33, 7, s * 22, 10)
        g.floor("flag", s * 15, 19, 23, s * 22, 26)
        g.stair(20 * s, 33, 10, 14, 5, "flag", down=True, clear=6, solid=1)
        for z, y in [(10, 37), (16, 31), (22, 25)]:
            lamp(g, 22.32 * s, y, z, 1.08, False, 1.91)
    # 中轴梯进入第三层主殿。
    g.fill("basalt", -5, 1, -10, 5, 18, 7)
    g.fill(None, -4, 4, -10, 4, 12, -7)
    g.stair(0, 19, 7, 15, 7, "granite", direction=-1, down=True, clear=7, solid=1)
    g.floor("flag", -4, 4, -11, 4, -8)
    for z, y in ((5, 20), (0, 15), (-5, 10)):
        for s in (-1, 1):
            lamp(g, 3.86 * s, y, z, 0.95, False, 2.36)
    g.chest(0, -12, 19, WELL - 2, "二层西浮桥口")


def first_hall(g):
    chamber(g, 0, 33, -9, 14, 9, 12)
    for s in (-1, 1):
        chamber(g, s * 38, 33, -9, 12, 11, 12, s < 0)
        link(g, s * 13, -9, s * 27, -9, 33, 3, 7)
        for z in (-15, -3):
            column(g, s * 9, 33, z, 12, 1.8)
            censer(g, s * 6, 33, z, 0.88, z == -3)
        g.chest(0, s * 11, 33, -14, ("东" if s > 0 else "西") + "祭殿壁龛")
        for x in (4, 9, 13):
            g.box("tablet", s * x, 35, -18.39, 2.34, 6.64, 0.42)
        for z in (-11, -7):
            g.box("inlay", s * 13.3, 35, z, 0.5, 4.4, 1.09)
    g.oct("dark", 0, 32, -9, 5)
    g.oct("patina", 0, 32, -9, 4, 3)
    g.oct("brass", 0, 32, -9, 2, 1)
    g.set("blue", 0, 32, -9)
    link(g, 0, -2, 0, 4, 33, 4, 9)
    g.stair(0, 50, -33, 17, 7, "flag", down=True, clear=7, solid=2)
    for s in (-1, 1):
        for z in (-30, -24, -18):
            h = 49 - (z + 33)
            g.fill(None, s * 4, h, z, s * 4, h + 5, z)
            lamp(g, s * 3.89, h + 4.5, z, 1.08, False, 1.6)
    # 八角丹室：多足炉身、铜耳、围炉石座与壁龛。
    x, z = -38, -9
    g.oct("granite", x, 33, z, 5)
    g.oct("patina", x, 33, z, 5, 4)
    g.oct("bronze", x, 34, z, 3)
    g.oct("patina", x, 35, z, 3, height=3)
    for dy, r, h, m in [
        (34, 3.89, 0.44, "bronze"),
        (34.36, 3.51, 0.27, "brass"),
        (35.21, 3.73, 0.21, "copper"),
        (35.4, 3.7, 0.33, "bronze"),
        (36.52, 3.69, 0.36, "bronze"),
        (36.83, 3.78, 0.19, "brass"),
        (37, 3.91, 0.73, "patina"),
        (37.68, 4.23, 0.26, "brass"),
        (37.93, 4.47, 0.19, "copper"),
        (38.13, 4.03, 0.29, "dark"),
        (38.36, 3.61, 0.42, "patina"),
        (38.72, 3.07, 0.3, "jade2"),
        (39, 2.44, 0.52, "patina"),
        (39.45, 1.65, 0.36, "bronze"),
        (39.77, 1.04, 0.38, "brass"),
        (40.12, 0.61, 0.61, "patina"),
        (40.71, 0.97, 0.34, "brass"),
    ]:
        for i in range(3):
            g.box(
                m,
                x,
                dy,
                z + (-1 if i == 1 else 1 if i == 2 else 0) * r * 0.7,
                r * (1.33 if i else 2),
                h,
                r * (0.61 if i else 1.09),
            )
    for s in (-1, 1):
        for t in (-1, 1):
            g.box("bronze", x + 2.45 * t, 34, z + 2.5 * s, 0.7, 2.83, 0.76)
            g.box("brass", x + 2.45 * t, 34, z + 2.5 * s, 0.95, 0.3, 0.9)
            g.box("patina", x + 2.45 * t, 36.21, z + 2.5 * s, 1.03, 0.41, 1.19)
        g.box("copper", x + 4.68 * s, 37.88, z, 0.53, 1.91, 0.76)
        g.box("brass", x + 4.24 * s, 39.71, z, 1.43, 0.26, 0.79)
        g.box("copper", x + 3.72 * s, 38.08, z, 0.41, 1.72, 0.72)
        g.box("brass", x + 4.03 * s, 37.96, z, 1.36, 0.38, 0.67)
        for k in (-1, 0, 1):
            g.box("brass", x + s * 3.96, 37.22, z + 1.47 * k, 0.13, 0.36, 0.42)
        for t in (-1, 1):
            column(g, x + s * 7, 33, z + t * 7, 11, 1.22)
            censer(g, x + s * 5.9, 33, z + t * 5.9, 0.79)
            casket(g, x + s * 3.4, 33, z + t * 9, 1.22, True)
        g.box("ember", x, 35.37, z + 3.47 * s, 2.73, 1.03, 0.36)
    g.chest(1, -46, 33, -8, "一层八角丹室")
    # 甲库里的矮柜、带铆钉的盾牌与高架。
    for s in (-1, 1):
        for j in (-1, 0, 1):
            shelf(g, 38 + j * 7, 33, -9 + 9 * s, 5, books=False, h=5)
            g.box("dark", 38 + j * 7, 33, -9 + 6.62 * s, 4.78, 1.2, 1.41)
            for n in (-1, 1):
                g.box("bronze", 38 + j * 7 + n, 34.13, -9 + 6.5 * s, 1.34, 1.94, 0.44)
                g.box("brass", 38 + j * 7 + n, 34.53, -9 + 6.28 * s, 0.76, 1.02, 0.33)
        column(g, 43, 33, -9 + 4 * s, 12, 1.49)
        lamp(g, 43, 40.14, -9 + s * 3.16, 1.48, False, 4.92)
        for j in range(4):
            casket(g, 47, 33, -9 + (3 + j * 1.54) * s)
    g.chest(0, 31, 33, -12, "一层镇兵甲库前架")
    g.chest(1, 47, 33, -8, "一层镇兵甲库内库")


def waterwheel(g, x, y, z, r, side=1):
    for dx in (-0.75, 0.75):
        for j in range(28):
            a = 2 * pi * j / 28
            b = 2 * pi * (j + 1) / 28
            g.beam(
                "cedar",
                (x + dx, y + r * cos(a), z + r * sin(a)),
                (x + dx, y + r * cos(b), z + r * sin(b)),
                0.43,
            )
    for i in range(12):
        a = 2 * pi * i / 12
        g.beam("pole", (x, y, z), (x, y + r * cos(a), z + r * sin(a)), 0.27, 0.34)
        g.box("cap", x, y + r * cos(a) - 0.22, z + r * sin(a), 2.58, 0.51, 0.82)
    g.box("bronze", x, y - 0.55, z, 4.94, 1.1, 1.1)
    g.box("brass", x - 2.5 * side, y - 0.39, z, 0.38, 0.78, 0.78)


def second_level(g):
    for s in (-1, 1):
        x = s * 40
        for z in (-9, 19, 47):
            chamber(g, x, 19, z, 12, 11, 12, z == 47)
        for z in (-9, 19):
            link(g, x, z + 9, x, z + 19, 19, 3, 7)
        link(g, s * 16, 26, s * 30, 26, 19, 2, 6)
        g.fill(None, s * 17, 19, 23, s * 22, 24, 24)
        g.floor("flag", s * 17, 19, 23, s * 22, 24)
        # 环廊绕过水井侧壁，连到两间尽端大室。
        for z, t in ((-9, 5), (47, 33)):
            link(g, x - s * 10, z, 4 * s, z, 19, 3, 7)
            link(g, 0, z, 0, t, 19, 4, 7)
        for z in (-9, 19, 47):
            for a in (-1, 1):
                for b in (-1, 1):
                    column(g, x + a * 7, 19, z + b * 7, 11, 1.12)
                    # 藏经阁西南角的吊灯退到书架内侧，避开上夹层的踏步。
                    reach = 3.5 if (x, z, a, b) == (-40, 19, -1, -1) else 6.5
                    lamp(g, x + a * reach, 25, z + b * 6.4, 1.05, b > 0, 5)
    # 南北横廊中央连通。北廊只到井的桥头。
    for z in (-9, 47):
        g.fill(None, -6, 19, z - 3, 6, 25, z + 3)
        g.floor("flag", -7, 19, z - 3, 7, z + 3)
        for s in (-1, 1):
            censer(g, 5 * s, 19, z - 2, 0.69, True)
    # 石梯上口需要让出两级踏步的头顶空间。
    g.fill(None, -3, 18, 3, 3, 22, 5)
    # 西南守墓值房与东南闸室
    for s in (-1, 1):
        for j in range(4):
            x = -40 + s * 7.07
            z = -13.6 + j * 3.1
            g.box("cedar", x, 19, z, 4.48, 0.56, 1.96)
            g.box("sage", x, 19.59, z, 4.21, 0.22, 1.8)
            g.box("cloth", x + s * 1.44, 19.79, z, 0.84, 0.32, 1.5)
        flag(g, -40 + s * 3, 26, -17, 2.1, 5.8, black=True)
    g.box("wood", -40, 19.75, -12, 4.13, 0.32, 2.1)
    for i in (-1, 1):
        g.box("pole", -40 + i * 1.6, 19, -12, 0.42, 0.81, 1.72)
    g.chest(0, -49, 19, -17, "二层守墓营")
    for j in range(3):
        g.floor("water", 42 + j, 19, -18, 42 + j, 0)
    waterwheel(g, 43, 23.44, -10, 4.11)
    for x in (40, 46):
        for z in (-15, -5):
            post(g, x, 19, z, 8, "pole", 0.93)
        g.box("cedar", x, 26.56, -10, 1.1, 0.78, 12)
    g.chest(0, 48, 19, -5, "二层水闸房")
    # 木阁山墙、背面层架和可走的上层平台
    g.floor("wood", -50, 25, 10, -45, 28)
    g.floor("cedar", -45, 25, 23, -32, 28)
    g.stair(-46, 19, 12, 6, 3, "cedar", clear=4)
    for z in (13, 19, 25):
        shelf(g, -50, 19, z, 5, True, h=5)
        shelf(g, -50, 25, z, 5, True, h=4)
        post(g, -45, 19, z, 5.6, "pole", 0.78)
    for y in (19, 25):
        for x in (-43, -36):
            shelf(g, x, y, 28, 6, h=4)
    rail(g, -45, 18, -45, 23, 25, "log")
    rail(g, -45, 23, -33, 23, 25, "log")
    g.chest(1, -47, 25, 22, "二层藏经阁夹层")
    # 枯圃的水沟、方形种植池和接到顶板下的枯树。
    for s in (-1, 1):
        for t in (-1, 1):
            a, b = 40 + s * 4, 19 + t * 4
            g.floor("jade2", a - 2, 19, b - 2, a + 2, b + 2)
            g.floor("moss", a - 1, 19, b - 1, a + 1, b + 1)
            for j in range(7):
                g.box(
                    "fern",
                    a + g.rng.uniform(-1.3, 1.3),
                    19,
                    b + g.rng.uniform(-1.3, 1.3),
                    0.45,
                    g.rng.uniform(0.3, 1.15),
                    0.4,
                )
    g.fill("bark", 44, 19, 19, 45, 29, 20)
    # 东侧留出宝箱和开盖位，根须避开种植池，顶部四枝沿不同高度伸展。
    branches = {}
    for start, end in [
        ((44, 21, 19), (42, 19, 19)), ((45, 20, 19), (46, 19, 17)),
        ((44, 20, 20), (42, 19, 22)), ((45, 21, 20), (47, 19, 21)),
        ((44, 25, 19), (40, 29, 17)), ((45, 26, 19), (47, 29, 15)),
        ((44, 26, 20), (42, 29, 24)), ((45, 25, 20), (48, 29, 22)),
    ]:
        limb(branches, start, end)
    for pos, role in branches.items():
        if g.get(*pos) not in (0, MATERIAL["bark"]):
            raise ValueError(("枯圃原木枝与建筑相交", pos))
        if not g.get(*pos):
            g.set(role, *pos)
    for z in (13, 24):
        g.fill("stream", 49, 19, z, 49, 27, z)
        g.floor("water", 48, 19, z - 1, 50, z + 1)
    g.chest(0, 47, 19, 19, "二层枯灵药圃")
    # 两间八角大室分别围绕断碑与蓄火炉布置
    for s in (-1, 1):
        x, z = 40 * s, 47
        for r, m in [(6, "dark"), (5, "flag"), (4, "patina"), (3, "brass"), (2, "granite")]:
            g.oct(m, x, 18, z, r)
        for j in range(6):
            a = pi * j / 3
            xx, zz = x + 6.3 * cos(a), z + 6.3 * sin(a)
            if s < 0:
                g.box("granite", xx, 19, zz, 2.15, 1.17, 1.91)
                g.box("tablet", xx, 20.1, zz, 1.45, 2 + j % 3, 0.73)
                g.box("jade2", xx, 22 + j % 3, zz, 1.64, 0.19, 1.03)
            else:
                censer(g, xx, 19, zz, 0.88)
        if s < 0:
            g.oct("tomb", x, 19, z, 2, height=2)
            g.box("jade", x, 21, z, 2.81, 5.75, 1.77)
            g.box("tablet", x, 21, z - 1, 1.93, 5, 0.27)
            g.box("bronze", x, 26.55, z, 3.26, 0.52, 2.14)
            g.box("blue", x, 26.99, z, 1.55, 0.27, 1.1)
            g.chest(1, -48, 19, 46, "二层剑冢石阵")
        else:
            g.oct("basalt", x, 19, z, 4, 2, height=3)
            g.oct("brass", x, 22, z, 4, 2)
            g.oct("ember", x, 21, z, 2)
            g.oct("lamp", x, 21, z, 1)
            g.oct("iron", x, 26, z, 3, 1)
            g.oct("dark", x, 27, z, 2, height=3)
            for i in (-1, 1):
                for j in (-1, 1):
                    g.box("bronze", x + i * 2.1, 22, z + j * 2.1, 0.36, 5, 0.35)
            g.chest(1, 48, 19, 46, "二层蓄火炉室")


def great_tomb(g):
    # 主殿下沉一层，凭叠涩拱券与横梁缩小顶部跨度。
    chamber(g, 0, 4, -27, 19, 18, 13)
    for s in (-1, 1):
        chamber(g, s * 34, 4, -28, 10, 13, 12)
        link(g, s * 17, -28, s * 28, -28, 4, 3, 8)
        for j in (-1, 1):
            for i in (-1, 1):
                column(g, s * 34 + j * 5, 4, -28 + i * 7, 11, 1.34)
            for i in range(3):
                x = s * (34 + (i - 1) * 3.58)
                z = -28 + j * 6
                g.box("tomb", x, 4, z, 2.47, 1.37, 3.35)
                g.box("brass", x, 5.35, z, 2.33, 0.15, 3.24)
                g.box("patina", x, 5.5, z, 2.11, 1.2, 2.9)
                casket(g, x, 6.68, z, 1, True)
            censer(g, s * 39, 4, -28 + j * 3, 0.9, s < 0)
        g.chest(2 if s < 0 else 1, s * 40, 4, -28, "三层" + ("西殉器密室" if s < 0 else "东殉器室"))
        for z in (-39, -28, -17):
            column(g, 10 * s, 4, z, 13, 2.37)
            column(g, 17 * s, 4, z + 3, 12, 1.23)
            censer(g, 8 * s, 4, z + 1, 1.11, z == -28)
            lamp(g, s * 8.6, 13.63, z + 1, 1.54, False, 3.45)
        for z in (-41, -34, -23, -13):
            g.box("tablet", s * 18.59, 5.78, z, 0.73, 8.8, 3.5)
            g.box("border", s * 18.44, 14.54, z, 1.21, 1.04, 4.11)
            g.box("granite", s * 18.53, 4, z, 1.51, 1.8, 4.36)
        for p in range(5):
            g.box("tomb", s * (17.52 - p * 1.22), 12.7 + p * 0.84, -27, 2.54, 1.04, 36)
        g.box("patina", s * 5, 4, -43.95, 0.73, 12.97, 0.77)
        # 宝座两侧引水
        g.floor("pond", 12 * s, 4, -43, 14 * s, -10)
        for z in (-39, -28, -17):
            g.floor("granite", 11 * s, 4, z - 2, 15 * s, z + 2)
    for z in (-39, -28, -17):
        arch(g, 0, 12.6, z, 10, 3.36, "tomb", 1.13, thick=1.54)
        arch(g, 0, 12.23, z, 10, 3.36, "jade2", 0.51, thick=1.49)
        for s in (-1, 1):
            g.box("brass", 6 * s, 14.8, z, 1.19, 1.37, 1.87)
    for j in range(3):
        for s in (-1, 1):
            g.box("patina" if j != 1 else "bronze", s * (7 - j), 16.4, -28, 0.77, 0.49, 17 - j * 2)
            g.box("patina" if j != 1 else "bronze", 0, 16.4, -28 + s * (8 - j), 14 - j * 2, 0.49, 0.75)
    for r, m in [
        (8, "dark"),
        (7, "patina"),
        (6, "flag"),
        (4, "bronze"),
        (3, "dark"),
        (2, "jade2"),
        (1, "inlay"),
    ]:
        g.oct(m, 0, 3, -26, r)
    for i in range(3):
        g.fill("granite" if i % 2 == 0 else "flag", i - 8, 4 + i, -44, 8 - i, 4 + i, -34 - i)
        g.fill("brass", i - 8, 4 + i, -34 - i, 8 - i, 4 + i, -34 - i)
    g.stair(0, 4, -34, 3, 7, "granite", direction=-1)
    g.fill("dark", -3, 7, -43, 3, 7, -40)
    g.box("bronze", 0, 8, -41.68, 5.9, 1.53, 2.84)
    g.box("patina", 0, 9.49, -41.68, 6.37, 0.65, 3.22)
    for x in (-2, 2):
        g.box("brass", x, 7.96, -41.68, 0.38, 2.27, 3.29)
        g.box("blue", x, 8.53, -40.07, 0.76, 0.71, 0.31)
    seal_disk(g, 0, 11.16, -44.32, 4.73, reverse=True)
    tomb_relief(g)
    for s in (-1, 1):
        g.chest(2, 4 * s, 7, -38, "主墓祭台" + ("西匣" if s < 0 else "东匣"), 2)


def build():
    g = World("tomb", "沉渊古陵地宫", (68, 79, 69, 112), 45)
    landscape(g)
    with g.layer(SURFACE):
        avenue(g)
    with g.layer(CRYPT):
        great_tomb(g)
    spiral(g)
    first_hall(g)
    second_level(g)
    rooms_finish(g)
    g.entry = (0, 46, -72)
    return g


def tomb_relief(g):
    # 背壁兽面采用对称的角、双睛、卷云纹和齿列，中心留出玉璧位置。
    pattern = [
        "p       p   ",
        "pp     ppp  ",
        " ggpppgppp  ",
        "  ppppp  p  ",
        " ggggppppp  ",
        "  p  g  pgp ",
        " ppjbbjpppg ",
        " ppgllgppgp ",
        " ppjbbjppp  ",
        " ggppppg pg ",
        " ppgppggggg ",
        "p pgppmmpgp ",
        "p  pmm  ppp ",
        "ggg mm  pgp ",
        "  gppppppg  ",
    ]
    colors = {"p": "patina", "g": "brass", "b": "dark", "l": "blue", "j": "jade", "m": "limestone"}
    for s in (-1, 1):
        x = s * 10.81
        g.box("dark", x, 4.7, -44.74, 10.27, 11.28, 0.64)
        g.box("bronze", x, 4.93, -44.36, 9.31, 10.37, 0.38)
        g.box("tomb", x, 5.12, -44.13, 8.96, 10.06, 0.3)
        for j, row in enumerate(pattern):
            for i, c in enumerate(row):
                if c == " ":
                    continue
                g.box(
                    colors[c],
                    x + s * (i - 5.4) * 0.72,
                    14.53 - j * 0.639,
                    -43.85,
                    0.724,
                    0.64,
                    0.77 if c in "lg" else 0.47,
                )
        g.box("jade2", s * 1.38, 9.98, -41.67, 0.41, 1.02, 2.79)
        g.box("brass", s * 1.37, 10.91, -41.67, 0.6, 0.38, 3.1)
        column(g, 15.88 * s, 4, -42, 13, 1.64)
        censer(g, 12.77 * s, 4, -40, 1.04, True)
        for z in (-15, -26):
            suspended(g, (s * 10, 14.88, z - 2), (s * 10, 14.88, z - 10), 2.14, "bronze", 0.14)
    for j in range(5):
        g.box("patina", 0, 8.24, -40.2 + j * 0.02, 4.6 - j * 0.71, 0.27 + j * 0.16, 0.29 + j * 0.08)
    g.box("brass", 0, 8.61, -39.85, 1.06, 0.73, 0.28)
    g.box("dark", 0, 8.76, -39.64, 0.57, 0.42, 0.28)


def rooms_finish(g):
    # 藏经阁：书案与书匣沿短边排开，左墙的书本朝向室内。
    for y in (19, 25):
        for z in (13, 19, 25):
            g.box("book", -49.43, y + 0.14, z, 0.29, 3.93, 5)
            for i in range(5):
                g.box("pole", -49.26, y + i, z, 0.38, 0.14, 5.1)
    for z in (14, 21):
        g.box("cedar", -38, 19.81, z, 4.52, 0.34, 1.91)
        for s in (-1, 1):
            g.box("log", -38 + 1.78 * s, 19, z, 0.47, 0.85, 1.44)
            g.box("paper", -38 + 0.94 * s, 20.17, z, 1.19, 0.11, 0.77)
        g.box("sage", -38.13, 20.15, z, 0.73, 0.28, 1)
        g.box("pole", -38.02, 19.54, z - 1.58, 2.67, 0.21, 0.86)
        for dx in (-0.82, 0.82):
            g.box("log", -38.02 + dx, 19, z - 1.58, 0.23, 0.61, 0.67)
    for x, z in [(-42, 16), (-42, 22), (-35, 25)]:
        lamp(g, x, 26.88, z, 1.17, False, 3.2)
    g.box("rug", -40, 19.006, 18, 7.51, 0.03, 2.61)
    for z in (15, 22):
        g.box("cedar", -40, 29.3, z, 20.91, 0.72, 0.71)
        g.box("wood", -40, 28.92, z, 19.6, 0.43, 0.44)
    for y in (19.6, 25.6):
        lamp(g, -48.86, y + 2.85, 19, 0.77, False, 1.35)
    # 水闸石渠和轮轴
    for z in (-15, -5):
        g.box("pole", 43, 27, z, 6.81, 0.68, 0.87)
        lamp(g, 39.18, 25.68, z + 0.82, 0.89, False, 1.49)
    for s in (-1, 1):
        g.box("jade2", 43 + s * 1.79, 19, -8.84, 0.38, 0.33, 18.72)
        g.box("pole", 43 + s * 2.74, 23.11, -10, 0.86, 0.56, 10.22)
    g.floor("pole", 41, 20, -4, 45, -2)
    g.box("wood", 43, 19.78, -3, 5.22, 0.19, 3.12)
    for j in range(3):
        g.fill("stream", 42 + j, 19, -19, 42 + j, 26, -19)
    for h in (20.16, 25.17, 26.33):
        g.box("bronze", 43, h, -18.51, 5.76, 0.39, 0.46)
    for x in (42, 43, 44):
        g.box("iron", x, 19, -18.41, 0.16, 7.37, 0.23)
    # 炉室四面有火口，环箍和四角吊架承载排烟罩。
    for i in (-1, 1):
        for j in (-1, 1):
            g.box("iron", 40 + 2.3 * i, 22.88, 47 + 2.3 * j, 0.58, 3.31, 0.55)
            g.box("brass", 40 + 2.3 * i, 25.4, 47 + 2.3 * j, 0.84, 0.65, 0.84)
            suspended(
                g, (40 + i * 2.4, 26.7, 47 + j * 2.4), (40 + 7 * i, 28.44, 47 + 7 * j), 1.03, "iron", 0.18, 9
            )
        for side in (False, True):
            a, b = (40 + i * 4.54, 47) if side else (40, 47 + i * 4.54)
            g.box("iron", a, 19, b, 0.31 if side else 3.37, 2.55, 3.37 if side else 0.31)
            g.box(
                "ember",
                a + 0.18 * i * side,
                19.36,
                b + 0.18 * i * (not side),
                0.21 if side else 2.31,
                1.69,
                2.31 if side else 0.21,
            )
            for dx in (-0.8, 0, 0.8):
                g.box(
                    "bronze",
                    a + 0.33 * i if side else a + dx,
                    19.23,
                    b + dx if side else b + 0.33 * i,
                    0.16,
                    1.91,
                    0.16,
                )
        g.box("dark", 40, 22.78, 47 + 4 * i, 5.39, 0.26, 1.46)
        g.box("copper", 40, 22.44, 47 + 4.42 * i, 5.3, 0.28, 0.27)
        g.box("iron", 40, 25.79, 47 + 3 * i, 5.29, 0.52, 1.16)
        lamp(g, 40 + i * 6.33, 26, 47, 0.99, False, 3.97)
    g.oct("lamp", 40, 22, 47, 2)
    g.oct("ember", 40, 23, 47, 1)
    g.set("core", 40, 24, 47)
    # 井壁的上下层用连续石券连接，桥身嵌铜，栏边吊灯照出台阶。
    for h in (4, 19, 33):
        for s in (-1, 1):
            for t in (-1, 1):
                column(g, 10.22 * s, h, WELL + 10.22 * t, 12.3, 1.08)
                g.beam(
                    "granite",
                    (s * 5.6, h + 10.41, WELL + 14.6 * t),
                    (s * 14.6, h + 10.41, WELL + t * 5.6),
                    0.9,
                )
            for j in (-1, 1):
                g.box("jade2", s * 18.46, h + 2.8, WELL + j * 4.4, 0.32, 5.7, 3.41)
                g.box("tablet", s * 18.14, h + 3.1, WELL + j * 4.4, 0.42, 5.11, 2.58)
            if h == 19:
                arch(g, 0, 26.4, WELL + s * 14, 6, 3.4, "jade2", 0.71, thick=1.13)
    for j in range(8):
        a = j * pi / 4
        x, z = 7.3 * cos(a), WELL + 7.3 * sin(a)
        g.box("brass", x, 41.95, z, 1.09, 0.34, 1.1)
        g.box("jade3", x, 42.26, z, 0.74, 0.25, 0.74)
    for i in range(4):
        a = (i + 0.5) * pi / 2
        g.box("blue", 8.94 * cos(a), 3, WELL + 8.94 * sin(a), 1.1, 0.14, 1.19)
    # 丹室大炉有出丹口、铜箍与脊饰。
    for t in (-1, 1):
        g.box("patina", -38, 39.13, -9 + t * 2.37, 3.28, 0.57, 0.83)
        g.box("brass", -38, 39.65, -9 + 2 * t, 2.46, 0.22, 0.83)
        for s in (-1, 1):
            g.box("copper", -38 + s * 2.37, 34.42, -9 + t * 2.37, 0.63, 3.85, 0.62)
            g.box("brass", -38 + s * 2.37, 38.06, -9 + t * 2.37, 0.74, 0.46, 0.72)
        g.box("iron", -38 + t * 3.51, 35.23, -9, 0.25, 1.31, 2.47)
        g.box("lamp", -38 + t * 3.76, 35.48, -9, 0.24, 0.92, 1.94)
        for z in (-9.6, -9, -8.4):
            g.box("bronze", -38 + t * 3.91, 35.28, z, 0.21, 1.21, 0.12)
    for x, z in [(-32.5, -9), (-38, -15), (-43, -8), (-38, -3)]:
        lamp(g, x, 41, z, 1.21, False, 3.96)
