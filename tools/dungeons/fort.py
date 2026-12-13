"""黑风悬崖大寨。木栈道、门楼与储粮棚沿绝壁分台架设。"""

from math import cos, hypot, pi, sin

from .craft import (
    bracket,
    brush,
    casket,
    facade,
    flag,
    ground,
    hip_roof,
    lamp,
    line,
    nameplate,
    panel,
    pine,
    post,
    rail,
    shelf,
    suspended,
    tree,
)
from .geometry import LAND, ROOF, World, noise, octarea

GATE = -6


def mountains(g):
    with g.layer(LAND):
        for x in range(-66, 67):
            for z in range(-70, 68):
                n = noise(x, z, 6, 38)
                v = noise(x, z, 2.6, 16)
                rim = (abs(x / 63) ** 3.3 + abs(z / 68) ** 3.3) ** (1 / 3.3)
                if rim > 1 + 0.049 * n:
                    continue
                # 前方窄脊和涧谷；山尖在最后一进形成暗色衬景。
                h = round(6 + 2 * n + v)
                cliff = -32 + round(5 * n + 3 * v)
                if z >= cliff:
                    h += round(11 + n * 3 + v)
                if z < -57 + 6 * n and abs(x + 7) < 26 + n * 8:
                    h = round(23 - abs(x + 7) * 0.36 + 2 * v + 3 * n)
                if z <= -59 and abs(x - GATE) < 7:
                    h = 23
                if -27 <= z < 12 and abs(x) <= 40:
                    h = 23
                if 8 <= z <= 35 and abs(x) <= 40:
                    h = 33
                if z >= 32 and abs(x + 3) < 29:
                    h = round(44 + max(0, z - 55) * 0.82 + 3 * n)
                if z >= -21 + 6 * n and abs(x) > 39 and z <= 40:
                    h = round(max(h, 27 + z * 0.29 + n * 7 + v * 2))
                if z > 35 and x >= 26:
                    h = round(14 + n * 5 + v * 2)
                for cx, cz, H, r in [
                    (-43, 50, 66, 17),
                    (-32, 56, 67, 18),
                    (-44, 32, 52, 18),
                    (-54, 12, 44, 14),
                    (-48, -15, 32, 8),
                    (48, 17, 50, 14),
                    (53, -4, 38, 12),
                    (4, 59, 62, 14),
                    (26, 57, 69, 14),
                    (39, 55, 39, 11),
                    (45, 47, 34, 10),
                    (55, 37, 23, 7),
                    (-30, -53, 25, 11),
                    (36, -54, 26, 13),
                ]:
                    rr = hypot((x - cx) * 0.9, z - cz) / r
                    if rr < 1.15:
                        h = max(h, round(H * (1 - 0.6 * rr**2.5) + n * 4.6 + v * 2.7))
                if abs(x) <= 39 and -26 <= z < 9:
                    h = 23
                if abs(x) <= 40 and 9 <= z < 34:
                    h = 33
                if -24 <= x < 23 and 33 <= z <= 57:
                    h = 44
                if -59 < z < -33 and abs(x - GATE) < 16:
                    h = min(h, round(2 + 1.3 * n + v))
                if abs(x) > 43 and z < -30:
                    h = max(2, round((h + 2 * n) * (1 - abs(x - 43) * 0.003)))
                h = max(1, h)
                cap = "goldgrass" if n < 0.1 else "grass"
                if v < -0.25 or 11 < h < 17:
                    cap = "rock"
                if h < 6:
                    cap = "ocher"
                b = max(0, int((rim - 0.89) * 24))
                ground(g, x, z, h, cap, "ocher" if z < 28 else "rock2", bottom=b)
                if h < 6:
                    g.fill("water", x, h, z, x, 5, z)
        for a, z, h in [
            (-46, 51, 16),
            (-39, 41, 14),
            (-33, 47, 19),
            (-31, 32, 13),
            (-37, 29, 14),
            (-44, -4, 14),
            (-56, 12, 16),
            (-47, 22, 16),
            (45, -10, 11),
            (49, -18, 12),
            (52, 0, 13),
            (45, 8, 13),
            (52, 21, 9),
            (57, 39, 9),
            (36, 55, 12),
            (29, 57, 14),
            (25, 60, 19),
            (14, 60, 16),
            (-13, 60, 19),
            (-24, 55, 14),
            (-20, -62, 12),
            (-32, -50, 10),
            (37, -53, 10),
            (33, -46, 9),
            (43, -33, 13),
            (-53, -26, 11),
            (18, -57, 9),
        ]:
            y = g.surface(a, z)
            if y > 6:
                pine(g, a, y, z, h, g.rng.randint(-3, 3))
        for x, z, h in [
            (-34, 42, 12),
            (-29, 51, 12),
            (-47, 23, 12),
            (-50, -16, 10),
            (-49, -28, 8),
            (-27, -56, 9),
            (24, 55, 11),
            (56, 20, 8),
            (45, -6, 9),
            (31, -49, 9),
            (12, -61, 10),
            (-20, 58, 12),
        ]:
            y = g.surface(x, z)
            if y > 6:
                tree(g, x, y, z, h, "gold" if x < 0 else "red")
        for _ in range(200):
            a, b = g.rng.randrange(-57, 58), g.rng.randrange(-59, 59)
            if abs(a) > 41 or b < -33 or b > 57:
                brush(g, a, g.surface(a, b), b, g.rng.choice((1, 2, 2, 3)))
    # 三层台地用连续的砌石边沿固定，保留原生岩体的外轮廓。
    g.fill("fort", -40, 18, -27, 40, 22, 9)
    g.floor("grit", -40, 24, -27, 40, 9)
    g.fill("rubble", -40, 22, 9, 40, 32, 34)
    g.floor("grit", -40, 34, 9, 40, 34)
    g.fill("rubble", -25, 29, 33, 22, 43, 58)
    g.floor("fort", -25, 45, 33, 22, 58)
    for y, z, lo, hi in [(34, 9, -40, 40), (45, 33, -25, 22)]:
        g.fill("fort", lo, y - 10, z, hi, y - 2, z + 1)
        g.fill("granite", lo, y - 3, z, hi, y - 2, z)
        g.fill("ashlar", lo, y - 1, z, hi, y - 1, z)
        for x in range(lo + 2, hi - 1, 6):
            if abs(x - (0 if y == 45 else -5)) < 7:
                continue
            g.box("fort", x, y - 10, z - 0.83, 1.76, 8.91, 1.46)
            g.box("ashlar", x, y - 1.1, z - 0.74, 2.08, 0.95, 1.77)
            g.box("pole", x, y - 7, z - 1.64, 0.69, 6.4, 0.52)
            for a in (-1, 1):
                g.beam("log", (x, y - 5.35, z - 1.43), (x + a * 2.6, y - 1.28, z - 1.53), 0.53)
    for s in (-1, 1):
        g.fill("fort", s * 40, 17, -26, s * 40, 23, 8)
        g.fill("fort", s * 40, 24, 10, s * 40, 33, 33)


def fire(g, x, y, z, w=1):
    for m, v, a, h in [
        ("fort", 0, 1.46, 0.32),
        ("log", 0.3, 0.74, 1.22),
        ("iron", 1.37, 1.12, 0.4),
        ("iron", 1.73, 1.68, 0.24),
        ("ember", 1.94, 1.46, 0.38),
        ("lamp", 2.3, 1.11, 0.49),
        ("core", 2.76, 0.53, 0.61),
    ]:
        g.box(m, x, y + w * v, z, w * a, w * h, w * a)
    for s in (-1, 1):
        for t in (-1, 1):
            g.box("iron", x + s * 0.78 * w, y + 1.74 * w, z + t * 0.76 * w, 0.16 * w, 0.95 * w, 0.15 * w)


def braces(g, x0, base, z0, x1, z1, h, wood="log", double=True, size=0.56):
    g.beam(wood, (x0, base, z0), (x1, base + h, z1), size)
    if double:
        g.beam(wood, (x1, base, z1), (x0, base + h, z0), size)


def mast(g, x, y, z, h=8, side=False, black=False, signal=None):
    g.box("log", x, y, z, 0.36, h, 0.36)
    g.box("iron", x, y + h - 0.57, z, 0.48, 1.18, 0.48)
    for a in (0.9, h - 1.4):
        g.box("twine", x, y + a, z, 0.45, 0.34, 0.44)
    if side:
        g.box("pole", x, y + h - 1, z + 1.69, 0.17, 0.14, 3.73)
        flag(g, x + 0.16, y + h - 1, z + 1.98, 2.57, 4.75, side=True, black=black)
    else:
        start = len(g.parts)
        g.box("pole", x + 1.69, y + h - 1, z, 3.73, 0.14, 0.17)
        flag(g, x + 1.98, y + h - 1, z - 0.16, 2.57, 4.75, black=black)
        if signal:
            # 哨楼失守后横杆降至檐上，旗面收卷。两种形态共用桅杆和屋面。
            end = len(g.parts)
            low = y + h - 4.78
            g.box("pole", x + 1.62, low, z, 3.26, 0.14, 0.17)
            for offset in (0.28, 0.55, 0.82):
                g.box("ink" if black else "drape", x + 1.98, low - offset, z - 0.16, 2.57, 0.24, 0.14)
            for delta in (-0.84, 0.84):
                g.box("brass", x + 1.98 + delta, low - 0.84, z - 0.16, 0.14, 0.97, 0.19)
            g.standards[signal] = (start, end, g.parts[end:])
            del g.parts[end:]


def log_wall(g, x0, z0, x1, z1, y, h=3):
    l = abs(x1 - x0) + abs(z1 - z0)
    dx, dz = (x1 - x0) // l, (z1 - z0) // l
    for i in range(l + 1):
        x = x0 + i * dx
        z = z0 + i * dz
        high = h + (0.63 if i % 4 == 0 else -0.6 if i % 4 == 2 else 0)
        g.box("pole", x, y, z, 0.88, high, 0.88)
        g.box("endgrain", x, y + high, z, 0.71, 0.14, 0.71)
        if i % 4 == 0:
            g.box("iron", x, y + high - 0.54, z, 1, 0.32, 1)
            g.box("oak", x, y + high + 0.13, z, 0.38, 0.37, 0.38)
    for v in (0.43, h - 0.81):
        g.box("log", (x0 + x1) / 2, y + v, (z0 + z1) / 2, abs(x1 - x0) + 1.1, 0.37, abs(z1 - z0) + 1.1)


def crossing(g):
    x = GATE
    g.fill("rubble", x - 6, 13, -66, x + 6, 22, -60)
    g.floor("grit", x - 6, 24, -66, x + 6, -60)
    g.fill("fort", x - 8, 11, -33, x + 8, 22, -26)
    g.floor("fort", x - 8, 24, -33, x + 8, -26)
    g.floor("slab", x - 4, 24, -33, x + 4, -23)
    for z in (-60, -33):
        for s in (-1, 1):
            xx = x + s * 4.49
            g.box("fort", xx, 16, z, 2.19, 8.28, 2.19)
            g.box("log", xx, 24, z, 1.18, 7.62, 1.25)
            for y in (24.1, 24.91, 28, 30.71):
                g.box("twine" if y == 28 else "iron", xx, y, z, 1.25, 0.42, 1.35)
            g.box("wood", xx, 31.59, z, 1.54, 0.38, 1.5)
            g.box("endgrain", xx, 31.96, z, 0.99, 0.28, 0.9)
            g.beam("pole", (xx, 28, z), (xx + s * 1.54, 24, z), 0.43)
            lamp(g, xx, 29.81, z - 0.92, 1.06, False, 1.81)
            for dz in (-1, 1):
                if z == -60 and dz == 1 or z == -33 and dz == -1:
                    continue
                g.beam("twine", (xx, 30.42, z), (xx, 24, z + dz * 5.47), 0.28)
    for z in range(-59, -33):
        t = (z + 60) / 27
        y = 24 - round(2.46 * 4 * t * (1 - t))
        g.floor("oak", x - 3, y, z, x + 3, z)
        g.box("log", x, y - 0.91, z - 0.48, 8.53, 1.02, 0.075)
        if z % 3 == 0:
            g.box("pole", x, y - 1.41, z, 9.16, 0.5, 0.74)
        for s in (-1, 1):
            xx = x + s * 4.07

            def cable(i):
                p = (i + 60) / 27
                return (xx, 30.23 - 6.4 * 4 * p * (1 - p), i)

            a = cable(z)
            b = cable(z + 1)
            if z == -59:
                g.beam("twine", cable(-60), a, 0.27)
            g.beam("twine", a, b, 0.27)
            g.box("log", xx, y - 1.26, z, 0.66, 0.89, 1.035)
            if z % 2:
                g.box("twine", xx, y - 0.51, z, 0.166, a[1] - y + 0.48, 0.17)
                g.box("pole", xx, y - 0.64, z, 0.29, 1.94, 0.29)
                g.box("iron", xx, y + 1.26, z, 0.39, 0.24, 0.39)
            g.box("twine", xx, y + 0.95, z, 0.22, 0.22, 1.08)
    for s in (-1, 1):
        fire(g, x + s * 4.84, 24, -64, 0.87)
        flag(g, x + s * 4.77, 21.75, -46.5, 3.66, 6, True)


def watch(g, signal, x, y, z, size=5, extra=0):
    # 底层为石砌值房，平台用整圈挑梁托住。
    r = size
    top = y + 9
    g.fill("rubble", x - r, max(2, y - 13), z - r, x + r, y - 1, z + r)
    g.floor("fort", x - r, y, z - r, x + r, z + r)
    g.fill(None, x - r, y, z - r, x + r, top - 1, z + r)
    for s in (-1, 1):
        g.fill("fort", x - r, y, z + r * s, x + r, y + 6, z + r * s)
        g.fill("fort", x + r * s, y, z - r, x + r * s, y + 6, z + r)
        for dz in (-2, 2):
            g.fill(None, x + dz, y + 3, z + r * s, x + dz, y + 4, z + r * s)
            g.fill(None, x + r * s, y + 3, z + dz, x + r * s, y + 4, z + dz)
        if s == 1:
            g.fill(None, x - 1, y, z + r, x + 1, y + 4, z + r)
        if (s < 0 and x > 0) or (s > 0 and x < 0):
            g.fill(None, x + r * s, y, z - 1, x + r * s, y + 4, z + 1)
        for k in (-r, r):
            xx, zz = x + k, z + r * s
            g.box("log", xx, y - 4, zz, 1.41, 12.8, 1.38)
            for dy in (-2.5, 2, 5.2, 7.24):
                g.box("iron", xx, y + dy, zz, 1.5, 0.41, 1.52)
            g.beam("pole", (xx, y + 4.2, zz), (xx + 1.53 * k / r, top - 1, zz + 1.52 * s), 0.78)
        for v in (0, 6.48):
            if s == -1 or v:
                line(g, "pole", x - r, z + (r + 0.29) * s, x + r, z + (r + 0.29) * s, y + v, 0.72, 0.76)
            else:
                for t in (-1, 1):
                    line(g, "pole", x + 2 * t, z + r + 0.29, x + r * t, z + r + 0.29, y, 0.72, 0.76)
            line(g, "pole", x + (r + 0.29) * s, z - r, x + (r + 0.29) * s, z + r, y + v, 0.72, 0.76)
        for n in (-3, 0, 3):
            g.beam("log", (x + n, y + 4.46, z + r * s), (x + n, top - 1, z + (r + 1.79) * s), 0.58)
            g.box("pole", x + n, top - 1.6, z, 1.04, 0.61, r * 2 + 4.22)
        flag(g, x + r * s * 0.58, y + 6.61, z - r - 0.57, 2.1, 5.26, black=s == 1)
    g.floor("wood", x - r - 1, top, z - r - 1, x + r + 1, z + r + 1)
    for s in (-1, 1):
        for t in (-1, 1):
            post(g, x + s * (r - 0.57), top, z + t * (r - 0.57), 5.73, "log", 0.8)
            g.beam(
                "pole",
                (x + s * (r - 0.57), top + 3.34, z + t * (r - 0.57)),
                (x + s * 2, top + 5.25, z + t * (r - 0.57)),
                0.44,
            )
        for side in (-1, 1):
            rail(g, x + side * (r + 1), z + s * 1.54, x + side * (r + 1), z + s * (r + 1), top, "log")
        rail(g, x - r - 1, z + s * (r + 1), x + r + 1, z + s * (r + 1), top, "log")
        line(g, "cedar", x - r, z + s * (r - 0.59), x + r, z + s * (r - 0.59), top + 5.16, 0.58, 0.68)
        lamp(g, x + s * 3.8, top + 4.56, z - r - 0.44, 1, stem=1.15)
    # 前方两座角楼经沿墙走道进入。东北角楼从校场边缘单独登楼。
    if y == 34:
        g.stair(31, y, 29, 9, 3, "pole", direction=-1, solid=1)
        g.floor("wood", 30, top, 19, 33, 20)
    if extra:
        g.floor("wood", x - 4, top + 6, z - 4, x + 4, z + 4)
        for s in (-1, 1):
            for t in (-1, 1):
                post(g, x + 3 * s, top + 6, z + 3 * t, 4.65, "log", 0.69)
            rail(g, x - 4, z + 4 * s, x + 4, z + 4 * s, top + 6, "log")
            rail(g, x + 4 * s, z - 4, x + 4 * s, z + 4, top + 6, "log")
        hip_roof(g, x, top + 5.67, z, r, r, 1.43, 2, "shed", belt=2)
        hip_roof(g, x, top + 10.65, z, 3, 3, 3.89, 2, "fort")
        mast(g, x - 0.2, top + 14.63, z, 7.24, signal=signal)
    else:
        hip_roof(g, x, top + 5.79, z, r, r, 5.24, 2, "fort")
        mast(g, x - 1, top + 11.78, z, 6.23, black=x > 0, signal=signal)
    if y == 24:
        g.chest(0, x + 2, y, z + 2, ("东" if x > 0 else "西") + "角楼哨室")
        g.chest(1, x - 2, top, z - 2, ("东" if x > 0 else "西") + "角楼守台")
    else:
        g.chest(1, x + 2, top, z - 2, "东北高台哨楼")


def winch(g, x, y, z, r=2.54):
    for k in (-1, 1):
        for i in range(16):
            a = i * pi / 8
            b = (i + 1) * pi / 8
            g.beam(
                "wood",
                (x + cos(a) * r, y + sin(a) * r, z + k * 0.44),
                (x + cos(b) * r, y + sin(b) * r, z + k * 0.44),
                0.37,
            )
        for i in range(4):
            a = i * pi / 4
            g.beam(
                "pole",
                (x + cos(a) * r, y + sin(a) * r, z + k * 0.4),
                (x - cos(a) * r, y - sin(a) * r, z + k * 0.4),
                0.27,
            )
    g.box("iron", x, y - 0.5, z, 1, 1, 2.4)
    g.box("brass", x, y - 0.27, z - 1.19, 0.54, 0.54, 0.14)


def rampart(g):
    # 带木挑廊的前墙，左边门外接崖栈道。
    for a, b in [(-40, GATE - 5), (GATE + 5, 38)]:
        g.fill("fort", a, 12, -28, b, 30, -24)
        g.fill("rubble", a, 15, -29, b, 19, -29)
        g.fill("granite", a, 29, -29, b, 30, -28)
        g.floor("wood", a, 33, -29, b, -24)
        for x in range(a + 1, b, 5):
            if abs(x + 34) < 6 or abs(x - 32) < 6:
                continue
            g.fill("rubble", x - 1, 14, -30, x + 1, 24, -29)
            g.box("log", x, 19.44, -29.49, 1.13, 13.47, 1.15)
            for yy in (21, 27, 31.18):
                g.box("iron", x, yy, -29.48, 1.21, 0.42, 1.26)
            braces(g, x, 26, -29.35, x + 4.1, -29.35, 5.5, "pole", True, 0.49)
        line(g, "log", a, -29.23, b, -29.23, 31.37, 0.77, 0.91)
        line(g, "pole", a, -24, b, -24, 31.33, 0.77, 0.91)
    for a, b in [(-27, -15), (4, 25)]:
        log_wall(g, a, -29, b, -29, 33, 2.41)
        rail(g, a, -24, b, -24, 33, "log")
        for x in range(a + 2, b, 8):
            flag(g, x, 32.1, -30, 2.85, 6.17, black=False)
    x = GATE
    for s in (-1, 1):
        g.fill("log", x + 4 * s, 24, -29, x + 4 * s, 31, -24)
        g.box("pole", x + 4.22 * s, 23.77, -29.73, 1.67, 10.48, 1.4)
        g.box("cedar", x + 3.36 * s, 24, -26, 0.41, 6.1, 5.05)
        for y in (24.36, 27.68, 30.53):
            g.box("iron", x + 4.22 * s, y, -29.7, 1.82, 0.45, 1.62)
            g.box("iron", x + 3.34 * s, y, -26, 0.52, 0.38, 5.13)
        fire(g, x + 6.8 * s, 24, -30.08, 0.97)
        g.beam("log", (x + 3.6 * s, 28.45, -29), (x + 1.79 * s, 30.63, -29), 0.81)
    g.fill("pole", x - 5, 30, -29, x + 5, 31, -23)
    g.floor("wood", x - 9, 33, -30, x + 9, -23)
    for j in range(-3, 4):
        g.box("iron", x + j, 29.6, -28.6, 0.37, 0.93, 0.43)
    g.box("log", x, 30.47, -30.02, 11.58, 1.1, 0.92)
    g.box("iron", x, 30.77, -30.56, 10, 0.43, 0.28)
    for t in (-1, 1):
        z = -26 + t * 4
        g.box("log", x, 38.23, z, 19.21, 0.84, 1.02)
        g.box("log", x, 32.08, z, 20.13, 0.98, 0.91)
        for a in (-8, -4, 4, 8):
            post(g, x + a, 33, z, 6.07, "pole", 0.96)
            bracket(g, x + a, 38.89, z, 0, t, False)
        for s in (-1, 1):
            braces(g, x + 4 * s, 33.84, z, x + s * 8, z, 4.32, "cedar", True, 0.44)
        for a in (-7.9, 7.9):
            lamp(g, x + a, 37.48, z + t * 0.77, 1.21, False, 1.25)
    g.box("cedar", x, 33, -29.81, 8.01, 4.58, 0.45)
    g.box("pole", x, 34, -30.26, 7.54, 3.31, 0.44)
    flag(g, x, 38.6, -30.62, 3.9, 5.07, black=True)
    nameplate(g, x, 30.36, -30.71, "黑风寨", 1.85)
    for a in (-5, 5):
        winch(g, x + a, 35.53, -30.42, 1.72)
        g.beam("twine", (x + a, 35.47, -31), (x + a * 0.91, 30.55, -33), 0.18)
    hip_roof(g, x, 39.25, -26, 9, 4, 5, 3, "fort")
    for a in (-7.3, 7.3):
        mast(g, x + a, 43.91, -26, 7.3)
    for a in (-1, 1):
        flag(g, x + 9.2 * a, 37.9, -30.3, 2.37, 7.59)
    g.stair(4, 24, -14, 9, 3, "pole", direction=-1, solid=1)
    g.floor("wood", 2, 33, -23, 6, -23)
    g.chest(0, x, 33, -26, "寨门绞盘楼")
    watch(g, "wpost", -34, 24, -26, 5, 1)
    watch(g, "epost", 32, 24, -25, 5)
    for s in (-1, 1):
        log_wall(g, s * 40, -19, s * 40, 6, 24, 3.32)
        log_wall(g, s * 40, 10, s * 40, 32, 34, 3.78)
    watch(g, "npost", 37, 34, 20, 4, 1)


def flank(g):
    # 悬岩一侧的木路从吊桥尽头分岔，背后绕上中寨。
    g.floor("wood", -45, 24, -35, -11, -33)
    g.floor("wood", -18, 24, -33, -12, -31)
    g.floor("wood", -46, 24, -35, -44, -2)
    for a in range(-43, -13, 4):
        g.box("log", a, 22.47, -32.22, 0.84, 0.62, 6.72)
        g.beam("pole", (a, 17.52, -28), (a, 22.56, -35), 0.63)
    for z in range(-33, -1, 4):
        g.box("pole", -42.76, 22.45, z, 7.9, 0.62, 0.8)
        g.beam("log", (-39, 16.32, z), (-46, 22.53, z), 0.73)
    g.fill(None, -46, 24, -35, -44, 37, 9)
    g.floor("wood", -46, 24, -35, -44, -2)
    g.stair(-45, 24, -1, 10, 3, "wood", solid=1)
    g.floor("wood", -46, 34, 9, -36, 11)
    rail(g, -46, -35, -12, -35, 24, "log", 4)
    rail(g, -46, -34, -46, -2, 24, "log", 4)
    for z in (-31, -17, -3):
        post(g, -46, 24, z, 4.68, "pole", 0.48, False)
        g.box("pole", -45.33, 28.48, z, 1.95, 0.28, 0.35)
        lamp(g, -44.74, 27.7, z, 0.79, False, 0.84)
    casket(g, -44, 24, -16.83, 0.69)
    g.chest(0, -45, 24, -20, "西崖栈道")


def gable(g, x, y, z, r, h, front=True, decor=True):
    """山墙上方的叉手、短柱和横向额枋。"""
    s = -1 if front else 1
    g.box("log", x, y - 0.18, z, 2 * r + 0.91, 0.68, 0.86)
    g.box("pole", x, y, z, 0.6, h, 0.61)
    for t in (-1, 1):
        g.beam("wood", (x + t * r, y + 0.13, z), (x, y + h, z), 0.51, 0.48)
        g.beam("pole", (x + t * (r * 0.58), y + 0.27, z), (x, y + h * 0.59, z), 0.42)
        g.box("endgrain", x + t * (r - 0.44), y - 0.26, z + 0.54 * s, 0.69, 0.8, 0.42)
        g.box("iron", x + t * (r - 0.53), y - 0.17, z + 0.82 * s, 0.45, 0.54, 0.18)
    if decor:
        g.box("iron", x, y + 0.26, z + 0.43 * s, 1.31, 1.31, 0.37)
        g.box("brass", x, y + 0.57, z + 0.64 * s, 0.73, 0.72, 0.22)


def canopy(g, x, y, z, w, length, material="awning", dx=1):
    for j in range(length):
        t = y + 3.75 - j * 0.36
        xx = x + j * dx
        g.box(material, xx, t, z, 1.11, 0.41, w)
        for v in (-1, 1):
            g.box("cloth", xx, t - 0.03, z + v * (w / 2 - 0.24), 1.115, 0.48, 0.34)
    edge = x + dx * (length - 1)
    line(g, "log", edge, z - w * 0.5, edge, z + w * 0.5, t - 0.4, 0.43, 0.4)
    for a in (-1, 1):
        g.box("pole", edge, y, z + a * (w / 2 - 0.2), 0.31, t - y, 0.31)
    for j in range(w):
        g.box(material, edge + dx * 0.46, t - 0.67, z - w / 2 + j + 0.5, 0.12, 0.94 if j % 2 else 0.81, 0.99)


def hut(g, x, y, z, rx, rz, style="shed", door=3, open_side=0, high=6.3):
    g.floor("cedar", x - rx, y, z - rz, x + rx, z + rz)
    for s in (-1, 1):
        facade(g, x, y, z + rz * s, rx * 2, high, door if s == -1 else 0, False, s, False)
        if s != open_side:
            facade(g, z, y, x + rx * s, rz * 2, high, 3 if open_side == 0 else 0, True, s, False)
        for t in (-1, 1):
            post(g, x + rx * t, y, z + rz * s, high, "pole", 0.86)
            g.beam(
                "pole",
                (x + rx * t, y + high * 0.5, z + rz * s),
                (x + (rx - 2.05) * t, y + high - 0.4, z + rz * s),
                0.41,
            )
        line(g, "log", x + rx * s, z - rz, x + rx * s, z + rz, y + high - 0.57, 0.59, 0.84)
        lamp(g, x + s * (rx - 0.94), y + high - 1.43, z - rz - 1, 0.9, False, 1.48)
    hip_roof(g, x, y + high, z, rx, rz, 4.2, 2, style)
    if open_side:
        s = open_side
        for j in (-2.7, 2.7):
            post(g, x + rx * s, y, z + j, high, "pole", 0.76)
        canopy(g, x + s * rx, y, z, 6, 4, "awning" if x < 0 else "cloth", s)


def workshop(g):
    # 前场地面绕过门楼的梯井，主路在营棚间偏折。
    g.floor("slab", -10, 24, -24, -2, 0)
    for z in (-18, -7, -2):
        g.floor("fort", -10, 24, z, -2, z)
    g.floor("fort", -22, 24, -10, 16, -7)
    for z in (-15, -12, -5):
        g.box("pole", -14, 24, z, 0.5, 5.51, 0.5)
        g.box("twine", -14, 28.58, z, 0.64, 0.28, 0.64)
    for j in range(8):
        g.box(
            "drape", -14, 28.49 - 0.45 * sin(j / 7 * pi), -14.88 + j * 0.41, 0.18, 0.97 + 0.32 * (j % 2), 0.38
        )
    hut(g, -28, 24, -10, 7, 4, "shed", 3, 1)
    hut(g, -29, 24, 2, 8, 4, "shed", 3, 1)
    for j in range(4):
        for h in (0, 1):
            g.box("log", -32.4, 24 + h * 1.52, -13 + j * 1.85, 3.74, 0.37, 1.57)
            g.box("straw", -32.4, 24.4 + h * 1.52, -13 + j * 1.85, 3.44, 0.23, 1.37)
            g.box("cloth", -33.57, 24.61 + h * 1.52, -13 + j * 1.85, 0.8, 0.23, 1.19)
    for x in (-33, -30, -27):
        for j in range(2):
            for z in (2.25, 4):
                casket(g, x, 24 + j * 1.2, z)
        casket(g, x, 24, -0.42, 0.94, True)
    for n in (-1, 1):
        casket(g, -19, 24, 2 + n * 2.51, 1.3, True)
    g.box("log", -23, 24, 1, 2.29, 0.75, 2.29)
    g.box("bronze", -23, 24.77, 1, 2.01, 1.44, 2.01)
    g.box("brass", -23, 26.1, 1, 2.29, 0.18, 2.29)
    for s in (-1, 1):
        g.box("bronze", -23 + 1.25 * s, 25.8, 1, 0.26, 0.83, 0.62)
    g.chest(0, -26, 24, -9, "外寨哨兵长屋")
    g.chest(0, -25, 24, 3, "丹棚粮仓")
    hut(g, 22, 24, -9, 7, 5, "fort", 3, -1, 6.63)
    for i in range(2):
        x = 23 + i * 3
        g.fill("fort", x - 1, 24, -11, x + 1, 28, -7)
        g.fill("granite", x - 1, 29, -10, x + 1, 36 + i * 2, -8)
        g.fill("rubble", x - 1, 36 + i * 2, -10, x + 1, 37 + i * 2, -8)
        g.set("dark", x, 37 + i * 2, -9)
        g.box("iron", x, 35 + i * 2, -9, 3.23, 0.56, 3.2)
    g.fill("basalt", 20, 24, -11, 22, 28, -7)
    g.fill("ember", 20, 25, -10, 20, 26, -8)
    for s in (-1, 1):
        g.box("iron", 19.43, 24, -9 + s * 2.1, 0.49, 5.32, 0.86)
        g.box("bronze", 19.13, 24.23, -9 + s * 2.1, 0.47, 1.18, 0.99)
        g.box("brass", 19.13, 28.53, -9 + s * 2.1, 0.47, 0.26, 1)
        g.box("pole", 22, 30.04, -9 + s * 3.56, 14.21, 0.77, 0.71)
        lamp(g, 17.29, 28.78, -9 + s * 3.38, 0.95, False, 1.52)
    g.box("iron", 19.39, 27.03, -9, 0.87, 0.68, 4.74)
    g.box("steel", 19.33, 24.73, -9, 1.44, 0.27, 4.65)
    for j in range(-2, 3):
        g.box("iron", 19.21, 25, -9 + j * 0.58, 0.19, 2.1, 0.13)
        g.box("lamp", 19.41, 25.03, -9 + j * 0.58, 0.35, 0.7 + (j % 2) * 0.41, 0.47)
    for z in (-12.71, -5.18):
        g.box("cedar", 23, 24, z, 5.97, 1.27, 1.53)
        for x in (21, 23, 25):
            casket(g, x, 25.27, z, 0.8)
    g.box("granite", 15.81, 24, -12.11, 1.34, 0.91, 1.11)
    g.box("water", 15.81, 24.93, -12.11, 1.08, 0.06, 0.91)
    g.box("iron", 18, 24, -6.4, 2.6, 0.64, 1.69)
    g.box("iron", 18, 24.6, -6.4, 1.28, 0.71, 1.12)
    g.box("steel", 18, 25.29, -6.4, 3.07, 0.4, 1.48)
    for i in range(3):
        for j in range(2):
            g.box("steel", 13, 24 + 0.4 * j, -11 + i * 0.74, 2.86, 0.39, 0.67)
    for z in (0, 2, 4):
        for j in (0, 1):
            casket(g, 26, 24 + j * 1.23, z, 1.02)
    g.chest(0, 17, 24, -12, "外寨锻坊")
    # 地坑直接从地面台阶下行；顶上有绞架和悬斗。
    g.fill("granite", 8, 17, -3, 21, 22, 6)
    g.fill(None, 9, 19, -2, 20, 24, 5)
    g.floor("fort", 9, 19, -2, 20, 5)
    g.stair(9, 24, 1, 5, 3, "fort", axis="x", down=True, clear=4)
    for x in (10, 20):
        for z in (-3, 6):
            post(g, x, 24, z, 5.89, "log", 0.87, False)
    for z in (-3, 6):
        g.box("pole", 15, 29.37, z, 12, 0.87, 0.75)
        rail(g, 9, z, 21, z, 24, "log")
    rail(g, 21, -3, 21, 6, 24, "log")
    for z in range(-2, 6):
        if z not in (0, 1, 2):
            g.box("iron", 15, 19, z, 0.24, 4.51, 0.23)
    g.box("iron", 15, 23.19, 1.51, 0.38, 0.41, 8.16)
    g.box("log", 16, 29.56, 1.5, 0.82, 0.75, 10.51)
    g.box("twine", 16, 26.04, 1.5, 0.17, 4.51, 0.17)
    g.box("pole", 16, 25.28, 1.5, 1.41, 1.28, 1.45)
    lamp(g, 19.06, 23.13, 4, 1.14, False, 1.77)
    g.chest(0, 18, 19, 3, "东院地牢")
    for x in (-14, 7):
        fire(g, x, 24, -13, 0.8)


def altar(g, x, y, z):
    g.oct("granite", x, y - 1, z, 2)
    g.box("iron", x, y, z, 2.24, 0.43, 2.24)
    g.box("brass", x, y + 0.42, z, 1.76, 0.26, 1.76)
    g.box("drape", x, y + 0.63, z, 1.45, 3.66, 1.45)
    g.box("carved", x, y + 1, z - 0.74, 1.27, 2.99, 0.19)
    g.box("iron", x, y + 4.3, z, 1.86, 0.56, 1.86)
    g.box("ember", x, y + 4.83, z, 1.56, 0.36, 1.56)
    g.box("pole", x, y + 5.13, z, 2.3, 0.42, 2.33)
    g.box("iron", x, y + 5.51, z, 1.37, 0.41, 1.37)


def middle(g):
    for x, y, z, n in [(-5, 24, -1, 10), (0, 34, 22, 11)]:
        g.stair(x, y, z, n, 9, "slab", solid=n - 1)
        for s in (-1, 1):
            for j in range(n):
                g.fill("fort", x + s * 5, y, z + j, x + s * 5, y + j + 1, z + j)
                g.box("ashlar", x + s * 5, y + j + 2, z + j, 1.08, 0.19, 1)
            for j in (0, n - 1):
                fire(g, x + s * 5, y + j + 2.2, z + j, 0.83)
    # 板铺校场，靶架与两座偏堂退让出中间的完整战斗场地。
    g.floor("wood", -13, 34, 11, 11, 21)
    for s in (-1, 1):
        g.floor("pole", -13, 34, 16 + 5 * s, 11, 16 + 5 * s)
        g.floor("log", -1 + s * 12, 34, 11, -1 + s * 12, 21)
        g.floor("log", s * 9, 34, 11, s * 9, 21)
        x = -23 if s < 0 else 19
        hut(g, x, 34, 21, 8 if s < 0 else 7, 6, "fort", 5, 0, 7.11)
        for t in (-1, 1):
            post(g, x + t * 4, 34, 19, 7.1, "log", 0.83)
            shelf(g, x + t * 4, 34, 26, 5, books=False, h=3)
            flag(g, x + t * 5.7, 40.22, 14.26, 2.82, 4.81, black=s > 0)
            casket(g, x + t * 6.6, 34, 22, 1.1, True)
        g.box("cedar", x, 34.73, 23, 5.17, 0.44, 1.9)
        for t in (-1, 1):
            g.box("log", x + 1.88 * t, 34, 23, 0.58, 0.89, 1.47)
        g.chest(1, x + 3 * s, 34, 21, ("西" if s < 0 else "东") + "护法堂")
        a, b = (-34, -11) if s < 0 else (2, 36)
        rail(g, a, 9.1, b, 9.1, 34, "log")
        for j in range(3):
            g.box("iron", s * 8, 34, 13 + j * 3, 0.87, 0.35, 0.81)
            g.box("pole", s * 8, 34.36, 13 + j * 3, 0.47, 2.14, 0.44)
            g.box("straw", s * 8, 35.31, 13 + j * 3, 0.94, 1.33, 0.97)
            g.box("twine", s * 8, 35.68, 13 + j * 3, 1, 0.27, 1.01)
        flag(g, x, 33.63, 7.59, 4, 6.88, black=s < 0)
        fire(g, s * 14, 34, 12, 0.93)
    for x, y, z in [(-12, 24, -2), (-33, 34, 15), (29, 34, 11)]:
        altar(g, x, y, z)
    for x in (-34, -16, 14, 33):
        mast(g, x, 34, 10, 8.19, black=x > 0)
    # 西线从断崖木道直接到左堂外侧。
    g.floor("wood", -46, 34, 9, -34, 12)
    g.fill(None, -46, 34, 9, -36, 41, 12)
    g.floor("wood", -46, 34, 9, -34, 12)
    for x, z in [(-35, 27), (-17, 29)]:
        for dx, dz in octarea(2):
            g.set("goldgrass", x + dx, 33, z + dz)
        tree(g, x, 34, z, 11, "gold")


def hall(g):
    # 主殿后部抵岩，正面突出山花。两段较低的屋面压在翼部的廊柱上。
    g.floor("wood", -16, 45, 37, 16, 57)
    g.floor("log", -16, 45, 36, 16, 36)
    for z in (38, 55):
        facade(g, 0, 45, z, 30, 9.37, 7 if z == 38 else 0, False, -1 if z == 38 else 1, False)
    for t in (-1, 1):
        facade(g, 46, 45, 15 * t, 17, 9.37, 5, True, t, False)
        for j in (-1, 1):
            post(g, 15 * t, 45, 46.5 + j * 9, 10.31, "log", 1.24)
            post(g, t * 11, 45, 46 + j * 4, 10.54, "log", 1.04)
            g.beam("pole", (t * 11, 52, 46 + 4 * j), (t * 7, 55, 46 + 4 * j), 0.8)
        for a in (4.74, 10.22, 15.4):
            post(g, a * t, 45, 35.94, 9.16, "log", 1.11)
            bracket(g, a * t, 54, 35.94, 0, -1, False)
            g.beam("wood", (a * t, 51.03, 35.94), ((a - 2.49) * t, 53.87, 35.94), 0.51)
        for a in (6.7, 13):
            flag(g, t * a, 53.66, 35.47, 2.93, 6.83, black=a > 12)
        lamp(g, t * 4.37, 52, 34.83, 1.59, False, 1.86)
        fire(g, 8.47 * t, 45, 35, 1.15)
        mast(g, t * 18.6, 45, 34.11, 11, black=t > 0)
        for n in range(3):
            casket(g, 12.5 * t, 45, 49 + n * 1.83, 1.12)
        g.box("log", t * 7, 45.73, 48, 1.47, 0.49, 10.82)
        for dz in (-4, 0, 4):
            g.box("cedar", t * 7, 45, 48 + dz, 1.19, 0.84, 0.52)
            casket(g, t * 7, 46.24, 48 + dz, 0.58, True)
            g.box("pole", t * 8.61, 45, 48 + dz, 1, 0.74, 2.22)
        flag(g, t * 6, 54.22, 54.21, 3.17, 7.64)
        lamp(g, t * 4, 53.35, 49, 1.45, False, 2.41)
    for z in (36, 55):
        g.box("log", 0, 53.22, z, 33.14, 1.06, 1.08)
        g.box("wood", 0, 54.19, z, 33.67, 0.39, 1.15)
    g.box("iron", 0, 51.04, 35.74, 8.7, 2.26, 0.85)
    nameplate(g, 0, 51.21, 35.14, "聚义堂", 1.96)
    hip_roof(g, 0, 54.58, 46, 16, 10, 8.7, 3, "fort")
    # 明间的正面山墙和叉手挑出主脊，抬高山寨上层轮廓。
    with g.layer(ROOF):
        g.box("log", 0, 54.41, 41, 14.73, 5.64, 11.13)
        g.box("cedar", 0, 55.03, 35.34, 13.83, 4.68, 0.44)
        for x in (-5.84, -3.33, 0, 3.33, 5.84):
            g.box("log", x, 54.94, 35.08, 0.51, 5.73, 0.46)
        for x in (-4.57, -1.67, 1.67, 4.57):
            panel(g, x, 55.56, 35.08, 2.1, 3.43, False, "amber", "pole")
        hip_roof(g, 0, 60, 41, 7, 6, 6.39, 2, "fort", "z")
        gable(g, 0, 59.88, 33.22, 8.24, 6.76)
        g.box("log", 0, 59.5, 34, 18.76, 0.78, 1.26)
        g.box("wood", 0, 59.4, 34, 17, 0.28, 1.52)
    for i in range(3):
        g.fill("pole" if i % 2 == 0 else "wood", i - 4, 45 + i, 49 + i, 4 - i, 45 + i, 54)
    g.floor("rug", -2, 45, 38, 2, 48)
    for s in (-1, 1):
        g.box("brass", s * 2.4, 45.02, 43, 0.13, 0.05, 10.25)
    for s in (-1, 1):
        g.box("pole", 1.8 * s, 48, 52, 1.04, 3.12, 3.11)
        g.box("brass", 1.8 * s, 50.87, 52, 1.13, 0.25, 3.15)
        fire(g, 4 * s, 45, 48, 0.86)
    g.box("log", 0, 48, 53.44, 4.83, 5.53, 0.84)
    g.box("drape", 0, 48.01, 53.02, 3.09, 5.04, 0.44)
    flag(g, 0, 54.83, 52.63, 2.74, 3.78, black=True)
    g.chest(2, 0, 48, 52, "聚义堂主座")
    g.chest(1, -12, 45, 44, "聚义堂西厢")
    for a, b in [(-24, -7), (7, 20)]:
        rail(g, a, 33.13, b, 33.13, 45, "log")
    # 侧面坡棚与粮袋
    hip_roof(g, -20, 50.3, 45, 3, 8, 3.52, 1, "shed", "z")
    for z in (37, 42, 48, 53):
        post(g, -22.77, 45, z, 5.46, "log", 0.67)
        casket(g, -20, 45, z)


def treasury(g):
    # 东崖阁由落在两处岩台上的立架托住，中间留出可见断崖。
    x, z = 43, 45
    for s in (-1, 1):
        for t in (-1, 1):
            a, b = x + s * 5, z + t * 5
            h = min(31, g.surface(a, b))
            g.fill("fort", a - 1, max(3, h - 5), b - 1, a + 1, 32, b + 1)
            g.box("log", a, 32, b, 1.16, 12.19, 1.24)
            for y in (33, 39, 43):
                g.box("iron", a, y, b, 1.34, 0.49, 1.41)
            g.beam("pole", (a, 36, b), (a + s * 3.94, 44, b + t * 3.93), 0.84)
        braces(g, x - 5, 33, z + s * 5, x + 5, z + s * 5, 10.67, "pole", True, 0.74)
        braces(g, x + s * 5, 33, z - 5, x + s * 5, z + 5, 10.67, "pole", True, 0.74)
    for v in range(-8, 9, 3):
        g.box("log", x, 43.12, z + v, 19.48, 0.88, 0.92)
    g.fill(None, 34, 45, 36, 52, 56, 54)
    g.floor("wood", x - 9, 45, z - 9, x + 9, z + 9)
    hut(g, x, 45, z, 6, 6, "fort", 3, 0, 7.3)
    for s in (-1, 1):
        rail(g, x - 9, z + s * 9, x + 9, z + s * 9, 45, "log")
        rail(g, x - 9, z + s * 9, x - 9, z + s * 3, 45, "log")
        shelf(g, x + 4, 45, z + s * 2.52, 4, True, False, 4)
        casket(g, x - 2, 45, z + s * 4, 1.2)
        for a in (-1, 1):
            g.box("log", x + s * 8, 43.16, z + a * 8, 1, 3, 1)
            fire(g, x + s * 8, 46, z + a * 8, 0.68)
    rail(g, x + 9, z - 9, x + 9, z + 9, 45, "log")
    g.floor("oak", 18, 45, 43, 35, 47)
    for s in (-1, 1):
        rail(g, 20, z + s * 2.27, 34, z + s * 2.27, 45, "log")
        g.box("log", 27.5, 43.36, z + s * 2, 15, 0.76, 0.78)
        for a in (21, 34):
            g.box("pole", a, 39, z + s * 2, 0.98, 10.33, 0.97)
            lamp(g, a, 48.47, z + s * 2.99, 0.87, False, 0.86)
        g.beam("pole", (21, 38.92, z + s * 2), (27, 43.44, z + s * 2), 0.72)
        g.beam("pole", (34, 38.92, z + s * 2), (28, 43.44, z + s * 2), 0.72)
    g.chest(2, 43, 45, 43, "东崖库楼前匣")
    g.chest(2, 43, 45, 47, "东崖库楼后匣")


def build():
    g = World("fort", "黑风悬崖大寨", (69, 73, 70, 102), 508)
    mountains(g)
    crossing(g)
    rampart(g)
    flank(g)
    workshop(g)
    middle(g)
    hall(g)
    treasury(g)
    craft_finish(g)
    g.clear_land(32, 34, 15, 42, 56, 25)
    g.clear_land(-16, 45, 36, 16, 64, 56)
    g.clear_land(-31, 34, 15, -15, 45, 27)
    g.clear_land(-37, 24, -2, -21, 34, 6)
    g.entry = (GATE, 24, -64)
    return g


def craft_finish(g):
    # 檩头和承重叉手沿屋面成组布置。
    for x, y, z, r, d, rise in [
        (GATE, 39.25, -26, 12, 7, 5),
        (-34, 43.65, -26, 5, 5, 3.89),
        (32, 38.79, -25, 7, 7, 5.24),
        (37, 53.65, 20, 5, 5, 3.89),
        (-23, 41.11, 21, 10, 8, 4.2),
        (19, 41.11, 21, 9, 8, 4.2),
        (22, 30.63, -9, 9, 7, 4.2),
        (43, 52.3, 45, 8, 8, 4.2),
        (0, 54.58, 46, 19, 13, 8.7),
    ]:
        with g.layer(ROOF):
            for side in (-1, 1):
                x0 = x + side * (r - 1.03)
                # 檐面木架只在山花露出的区域绘制。
                g.box("log", x0, y - 0.11, z, 0.59, 0.61, d * 1.82)
                g.box("pole", x0, y + 0.19, z, 0.59, rise, 0.57)
                for s in (-1, 1):
                    g.beam("pole", (x0, y + 0.41, z + s * (d - 0.99)), (x0, y + rise - 0.31, z), 0.42, 0.37)
                    g.beam("wood", (x0, y + 0.19, z + s * d * 0.53), (x0, y + rise * 0.55, z), 0.33)
                    g.box("iron", x0, y + 0.36, z + s * (d - 1.01), 0.64, 0.52, 0.51)
                g.box("iron", x0, y + 0.69, z, 0.78, 0.89, 0.88)
                g.box("brass", x0 + side * 0.39, y + 0.83, z, 0.18, 0.53, 0.49)
                for j in range(-r + 1, r, 2):
                    g.box("log", x + j, y - 0.51, z + side * (d - 0.52), 0.49, 0.51, 1.89)
                    g.box("endgrain", x + j, y - 0.4, z + side * (d + 0.46), 0.33, 0.3, 0.1)
    # 拱桥内侧的作业区；行进路线从中间通过。
    for x, z, t in [(-34, -26, 1), (32, -25, -1), (37, 20, -1)]:
        y = 24 if z < 0 else 34
        for j in (-2, 1):
            casket(g, x + j, y, z - 2.52, 1.17)
            casket(g, x + j, y + 1.4, z - 2.52, 0.81)
        g.box("wood", x, y + 0.86, z - 1, 4.1, 0.31, 1.31)
        for p in (-1, 1):
            g.box("log", x + p * 1.52, y, z - 1, 0.46, 0.92, 1.11)
            lamp(g, x + p * 2, y + 5.06, z - 1.18, 1.02, False, 2.86)
        g.box("cloth", x, y + 1.19, z - 1, 1.61, 0.07, 0.92)
    # 吊桥桥头的索环与横向脚撑。
    for a in (-60, -33):
        for s in (-1, 1):
            x = GATE + s * 4.49
            for h in (26.37, 26.64, 26.91):
                g.box("twine", x, h, a, 1.24, 0.18, 1.34)
            g.box("iron", x, 28.62, a - 0.61, 0.76, 0.68, 0.3)
            g.box("brass", x, 28.77, a - 0.83, 0.38, 0.38, 0.16)
            g.beam("pole", (x, 17.23, a), (GATE + s * 2.45, 23.37, a + (3 if a == -60 else -3)), 0.59)
    # 只在有吊装需要的檐下加木桁和绳轮。
    for s in (-1, 1):
        g.box("log", 43 + 6 * s, 44.5, 36.4, 0.64, 9.3, 0.6)
        g.beam("log", (43 + 6 * s, 48, 36.4), (43 + 6 * s, 52.21, 30.1), 0.51)
        g.box("pole", 43 + 6 * s, 52.14, 33.94, 0.67, 0.64, 10.24)
    g.box("log", 43, 52.7, 29.8, 13.56, 0.68, 0.71)
    for x in (39, 47):
        g.box("iron", x, 52.59, 29.8, 0.66, 0.94, 0.99)
        g.box("twine", x, 44.83, 29.8, 0.21, 8.67, 0.22)
        winch(g, x, 52.6, 29.17, 1.04)
    g.box("wood", 43, 44.38, 29.8, 8.97, 0.56, 3.31)
    for x in (40, 42, 45):
        casket(g, x, 44.9, 29.8, 1.19)
    for t in (-1, 1):
        g.box("pole", 43, 45.04, 29.8 + 1.16 * t, 8.9, 0.41, 0.24)
        for x in (39, 47):
            g.beam("twine", (x, 47.23, 29.8), (x, 44.41, 29.8 + t * 1.42), 0.15)
    # 箩筐、货车、棚架和外寨堆放的木料
    for s in (-1, 1):
        winch(g, -15.5, 25.22, -6.5 + 1.24 * s, 1.16)
        g.box("pole", -12.12, 24.93, -6.5 + 0.88 * s, 5, 0.25, 0.23)
        g.box("cedar", -15.6, 25.51, -6.5 + s * 1.16, 4.93, 0.88, 0.17)
    g.box("wood", -15.5, 25.01, -6.5, 4.78, 0.54, 2.4)
    casket(g, -16.77, 25.5, -6.5, 0.91)
    casket(g, -15.2, 25.5, -6.5, 0.87, True)
    for i in range(4):
        for j in range(4 - i):
            z = 3.89 + j + i * 0.51
            g.box("pole", 33, 24 + i * 0.87, z, 6.41, 0.84, 0.87)
            g.box("endgrain", 29.77, 24 + i * 0.87, z, 0.17, 0.64, 0.67)
            g.box("endgrain", 36.23, 24 + i * 0.87, z, 0.17, 0.64, 0.67)
    for a in (-18, 11):
        z = -12
        g.box("log", a, 24, z, 0.32, 5.6, 0.32)
        g.box("twine", a, 29.27, z, 0.48, 0.33, 0.45)
    suspended(g, (-18, 29.34, -12), (-13, 28.37, -3), 1.6, "twine", 0.1, 12)
    g.box("log", -13, 24, -3, 0.41, 4.67, 0.45)
    for i in range(5):
        t = 0.12 + 0.168 * i
        x, z = -18 + 5 * t, -12 + 9 * t
        h = 29.34 - 0.97 * t - 6.4 * t * (1 - t)
        g.box("cloth" if i % 2 else "sage", x, h - 1.26, z, 0.51, 1.26, 0.97)
    # 主殿内的承重木架、灯架与两排长案。
    for z in (40.5, 46, 51.5):
        g.box("log", 0, 53.85, z, 30, 1.06, 1.11)
        g.box("wood", 0, 53.52, z, 30, 0.34, 0.8)
        for s in (-1, 1):
            g.beam("pole", (s * 12, 51.18, z), (s * 8.8, 54.1, z), 0.77)
            g.box("iron", s * 7.73, 53.28, z, 0.51, 1.78, 1.28)
            lamp(g, s * 6.43, 52.69, z, 0.88, False, 1.03)
            g.box("carved", s * 3.4, 45.04, z, 1.76, 0.1, 2.39)
    for x in (-6.84, 6.84):
        g.box("rug", x, 46.25, 48, 0.92, 0.08, 10.27)
        for j in range(4):
            g.box("cloth", x, 46.29, 43.95 + 2.09 * j, 0.64, 0.11, 0.97)
    for y, x, z, n in [(24, -5, -1, 10), (34, 0, 22, 11)]:
        for i in range(n):
            for s in (-1, 1):
                g.box("pole", x + 3.78 * s, y + 0.92 + i, z + i, 0.5, 0.18, 0.99)
                if i % 3 == 0:
                    g.box("cedar", x + s * 4.9, y + 2.2 + i, z + i, 0.56, 0.84, 0.54)
                    g.box("iron", x + s * 4.9, y + 2.84 + i, z + i, 0.67, 0.17, 0.66)
