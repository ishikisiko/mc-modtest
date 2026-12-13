"""镇妖浮屠塔院。各层高度、柱网、侧廊和楼梯共用局部坐标。"""

from math import cos, floor, hypot, pi, sin

from .craft import (
    arch,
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
    octroof,
    panel,
    pine,
    post,
    rail,
    seal_disk,
    shelf,
    stone_lamp,
    suspended,
    tree,
    water_fall,
)
from .geometry import LAND, MATERIAL, ROOF, World, noise, octarea, octdist

Z = 11
LEVELS = [(20, 13), (30, 12), (39, 11), (48, 10), (57, 9), (66, 8), (75, 8)]


def landscape(g):
    with g.layer(LAND):
        for z in range(-60, 58):
            for x in range(-61, 62):
                n = noise(x, z, 6, 13)
                fine = noise(x, z, 2, 48)
                r = (abs(x / 59) ** 3.4 + abs((z + 1) / 56) ** 3.4) ** (1 / 3.4)
                if r > 1 + 0.042 * n and (abs(x) > 6 or z > -54):
                    continue
                h = 12 + round(1.8 * n + 0.6 * fine)
                if z > 31 or (abs(x) > 45 and z > -12):
                    foot = max(0, (z - 31) + n * 5, (abs(x) - 46) * 1.32 + n * 6)
                    h += round(foot * (0.39 + 0.2 * sin(x * 0.15) + 0.24 * n) + 1)
                for a, b, peak, radius in [
                    (-39, 35, 28, 13),
                    (24, 42, 27, 14),
                    (-19, 49, 26, 10),
                    (46, 27, 32, 13),
                    (-51, 5, 22, 9),
                ]:
                    t = hypot((x - a) * 0.9, z - b)
                    if t < radius:
                        h = max(h, round(peak - (t / radius) ** 2.4 * (peak - 12) + n * 3 + fine * 1.7))
                if abs(x) <= 44 and -32 <= z <= 34:
                    h = 13
                if -52 <= z <= -34:
                    h = min(h, round(4.5 + 0.109 * (z + 43 + 1.58 * sin(x * 0.21)) ** 2 + n * 2.5))
                if abs(x) > 44 and -38 < z < 19:
                    h = min(h, round(5 + (abs(x) - 50) ** 2 * 0.33 + 1.8 * n + max(0, -z - 30) * 0.18))
                if abs(x - 50) < 5 and 14 <= z <= 22:
                    h = 29
                if abs(x) < 7 and z <= -52:
                    h = 12
                if h > 14 and ((abs(x) > 50 and z < -2) or (abs(x) > 55 and z < 25)):
                    h = round(12 + 1.2 * n + fine)
                cap = "grass" if n > -0.2 else "moss"
                if h > 18 and fine < 0.05:
                    cap = "crag"
                if h <= 9:
                    cap = "grit"
                ground(g, x, z, h, cap, bottom=max(0, round((r - 0.86) * 36)))
                if h < 9:
                    g.fill("water", x, h, z, x, 8, z)
        water_fall(g, 50, 29, 13, 9, 5)
        for x, z, h, dx in [
            (-49, -14, 14, 1),
            (46, 26, 17, -2),
            (-34, 44, 17, 2),
            (19, 44, 17, 3),
            (29, 44, 15, 3),
            (-20, 48, 13, 1),
            (-43, 20, 18, -3),
            (-48, 11, 14, 2),
            (51, 18, 15, 2),
            (41, 34, 12, 2),
            (-31, -42, 13, -2),
            (26, -44, 11, 2),
            (-20, -54, 9, -1),
            (-13, 44, 14, -2),
            (-53, -24, 10, 1),
        ]:
            yy = g.surface(x, z)
            if yy > 9:
                pine(g, x, yy, z, h, dx)
        for x, z, h in [
            (-26, -47, 10),
            (34, -39, 11),
            (-41, -34, 10),
            (34, 38, 13),
            (49, 26, 13),
            (-39, 36, 15),
            (-11, 44, 12),
            (-45, -4, 11),
        ]:
            yy = g.surface(x, z)
            if yy > 9:
                tree(g, x, yy, z, h)
        for _ in range(112):
            x, z = g.rng.randrange(-54, 55), g.rng.randrange(-51, 51)
            if abs(x) > 44 or (abs(x) > 8 and z < -35) or z > 35:
                brush(g, x, g.surface(x, z), z, g.rng.choice((1, 1, 2)))
    for x, z in [(-21, -37), (-12, -41), (16, -45), (10, -47), (-17, -48), (25, -45), (43, -43), (-37, -42)]:
        for j in range(9):
            dx = g.rng.randint(-3, 3)
            dz = g.rng.randint(-2, 2)
            if g.get(x + dx, 8, z + dz) == MATERIAL["water"]:
                with g.layer(LAND):
                    g.box("fern", x + dx, 8.99, z + dz, 0.77, 0.09, 0.77)
                    if j % 3 == 0:
                        g.box("ivory", x + dx, 9.07, z + dz, 0.39, 0.19, 0.39)
    # 双岸及拱桥
    g.fill("masonry", -5, 7, -56, 5, 10, -52)
    g.floor("paving", -5, 12, -56, 5, -52)
    g.fill("masonry", -7, 6, -35, 7, 12, -31)
    g.floor("paving", -7, 14, -35, 7, -30)
    for z in range(-51, -34):
        t = z + 43
        y = 16 - max(0, (abs(t) - 1) // 2)
        g.floor("paving", -3, y, z, 3, z)
        g.floor("limestone", -1, y, z, 1, z)
        dy = 13 - floor((abs(t) / 8) ** 2.1 * 4.15)
        g.fill("sandstone", -3, dy, z, 3, y - 2, z)
        for s in (-1, 1):
            g.fill("limestone", 4 * s, dy - 1, z, 4 * s, y - 1, z)
            g.box("sandstone", 4.53 * s, dy - 1, z, 0.16, 0.88, 1.01)
            g.box("limestone", 4.58 * s, y - 0.5, z, 0.2, 0.43, 1)
            g.box("ivory", 4 * s, y, z, 0.44, 0.66, 1)
            g.box("sandstone", 4 * s, y + 0.66, z, 0.36, 0.19, 0.31)
            g.box("limestone", 4 * s, y + 0.85, z, 0.55, 0.23, 1.05)
            if t % 2 == 0:
                g.box("sandstone", 4 * s, y, z, 0.68, 1.4, 0.61)
                g.box("ivory", 4 * s, y + 1.36, z, 0.75, 0.24, 0.74)
                g.box("limestone", 4 * s, y + 1.6, z, 0.44, 0.39, 0.46)
    g.stair(0, 12, -51, 1, 7, "paving")
    for z in (-49, -47, -45):
        h = g.surface(0, z)
        g.stair(0, h - 1, z, 1, 7, "paving")
    for x in (-4, 4):
        for z, y in ((-52, 12), (-35, 14)):
            stone_lamp(g, x, y, z, scale=1.1)
    g.fill("masonry", -44, 8, -32, 44, 12, 35)
    g.floor("paving", -44, 14, -32, 44, 35)
    for s in (-1, 1):
        g.floor("limestone", s * 4, 14, -30, s * 5, -9)
        g.floor("sandstone", s * 6, 14, -30, s * 6, -9)
        for x in range(9, 24):
            for z in range(-24, -9):
                d = max(abs(x - 16), abs(z + 17), (abs(x - 16) + abs(z + 17)) * 0.715)
                if d <= 7.35:
                    g.set("limestone", s * x, 13, z)
                if d <= 6.32:
                    g.set(None, s * x, 13, z)
                    g.set("water", s * x, 12, z)
                    if g.rng.random() > 0.86:
                        g.box("fern", s * x, 13.015, z, 0.77, 0.05, 0.71)
                        if g.rng.random() > 0.57:
                            g.box("ivory", s * x, 13.06, z, 0.41, 0.19, 0.4)
        for z in (-23, -11):
            stone_lamp(g, 8 * s, 14, z)
        for a, b, r in [(21, -12, 3), (23, 19, 4), (14, 29, 4), (42, -12, 2), (32, 29, 4)]:
            for x, z in octarea(r):
                g.set("moss" if (x - z) % 5 else "grass", s * (a + x), 13, b + z)
            tree(g, s * a, 14, b, 10 if b < 0 else 13, "red" if b != 29 else "green")
            brush(g, s * (a + 1), 14, b + 1, 2)
        for z in (-6, 5, 17, 29):
            stone_lamp(g, 21 * s, 14, z)
        g.fill("ivory", s * 44, 14, -30, s * 44, 17, 34)
        g.fill("masonry", s * 44, 14, -30, s * 44, 14, 34)
        g.fill("ivory", 0, 14, 34, s * 44, 17, 34)
        for x in range(0, 44, 6):
            g.fill("wine", s * x, 14, 34, s * x, 18, 34)
        hip_roof(g, 44 * s, 18, -1, 0, 33, 1, 1, "hall", "z")
    for s in (-1, 1):
        hip_roof(g, 25 * s, 18, 34, 18, 0, 1, 1, "hall")
    hip_roof(g, 0, 20.1, 35, 6, 1, 2.64, 2, "hall")


def entrance(g):
    for s in (-1, 1):
        # 长廊留下通向鼓楼和钟楼的豁口
        g.fill("wall", s * 13, 14, -31, s * 43, 18, -31)
        g.fill("ashlar", s * 13, 14, -31, s * 43, 14, -31)
        for a in (17, 23, 29, 35, 41):
            g.fill(None, s * (a - 1), 16, -31, s * (a + 1), 17, -31)
            panel(g, s * a, 15.91, -31, 3.11, 2.18, False, "panel")
        for a in (14, 20, 26, 32, 38, 43):
            post(g, s * a, 14, -28, 5.3, "wine", 0.59)
        for z in (-31, -28):
            line(g, "wine", s * 13, z, s * 43, z, 18.63, 0.61, 0.62)
        hip_roof(g, s * 28, 19.32, -30, 14, 1, 1.72, 2, "hall")
        for z in (-32.7, -27.3):
            # 内廊中柱离开两侧值房的门洞，给穿过门框的玩家留整格净空。
            for a in (4.5, 8.5 if z < -30 else 6.5, 13):
                post(g, s * a, 14, z, 7.1, "red", 0.9)
                bracket(g, s * a, 20.75, z, 0, -1 if z < -30 else 1)
        for z in (-32, -28):
            facade(g, 9 * s, 14, z, 7.7, 6.4, 0 if z == -32 else 3, False, -1 if z == -32 else 1)
        for x in (5 * s, 13 * s):
            facade(g, -30, 14, x, 5, 6.4, side=True, sign=s)
        for a in (4.5, 12.9):
            lamp(g, a * s, 19.42, -33.43, 1.05, False, 1.53)
        g.chest(0, s * 10, 14, -30, ("东" if s > 0 else "西") + "山门值守房")
        stone_lamp(g, 6 * s, 14, -34)
    for z in (-32.75, -27.25):
        g.box("wine", 0, 19.97, z, 27.2, 0.93, 1.05)
        g.box("jade2", 0, 20.87, z, 28.6, 0.44, 1.21)
        g.box("brass", 0, 20.81, z, 27.7, 0.12, 1.24)
    g.box("heart", 0, 18.52, -33.33, 7.63, 2.31, 0.46)
    nameplate(g, 0, 18.68, -33.59, "镇妖浮屠", 1.94)
    for s in (-1, 1):
        g.box("jade2", 9.03 * s, 17.45, -32.37, 6.65, 0.28, 0.18)
        g.box("brass", 9.03 * s, 18.94, -32.37, 6.65, 0.13, 0.21)
    hip_roof(g, 0, 21.44, -30, 13, 3, 4.9, 3, "temple")
    # 正门上方的挑高楼座
    g.fill("wine", -6, 23, -32, 6, 25, -28)
    for x in (-5, -2, 2, 5):
        post(g, x, 23.5, -32.4, 3.2, "red", 0.57)
    for z in (-32.48, -27.52):
        panel(g, 0, 23.86, z, 9.8, 2.29, False, "amber", "wine", -1 if z < -30 else 1)
    hip_roof(g, 0, 26.4, -30, 6, 2, 2.85, 2, "temple")


def belfry(g, s):
    x, z = s * 33, -19
    g.fill("sandstone", x - 6, 13, z - 6, x + 6, 14, z + 6)
    g.floor("limestone", x - 6, 15, z - 6, x + 6, z + 6)
    g.stair(x - 7 * s, 14, z, 1, 3, "limestone", "x", s)
    for v in (-4, 4):
        facade(g, x, 15, z + v, 8, 5.9, 3, sign=v // 4)
        facade(g, z, 15, x + v, 8, 5.9, 3, side=True, sign=v // 4)
    g.floor("cedar", x - 5, 22, z - 5, x + 5, z + 5)
    for dx in (-5, 5):
        for dz in (-5, 5):
            post(g, x + dx, 15, z + dz, 5.97, "red", 0.76)
            post(g, x + dx * 0.75, 22, z + dz * 0.75, 5.35, "red", 0.7)
        rail(g, x - 4, z + dx * 0.84, x + 4, z + dx * 0.84, 22, "red")
        rail(g, x + dx * 0.84, z - 4, x + dx * 0.84, z + 4, 22, "red")
        g.box("wine", x, 26.77, z + dx * 0.75, 8.7, 0.54, 0.83)
        g.box("wine", x + dx * 0.75, 26.77, z, 0.83, 0.54, 8.7)
    hip_roof(g, x, 20.6, z, 5, 5, 1.55, 2, "hall", belt=2)
    hip_roof(g, x, 27.3, z, 4, 4, 4, 2, "temple")
    if s == 1:
        for m, y, w, h in [
            ("bronze", 23, 3.25, 0.42),
            ("brass", 23.4, 2.8, 0.17),
            ("copper", 23.57, 2.38, 1.8),
            ("brass", 25.32, 2.1, 0.22),
            ("bronze", 25.53, 1.66, 0.58),
            ("brass", 26.1, 0.66, 1.72),
        ]:
            g.box(m, x, y, z, w, h, w)
    else:
        for pos in (-1.39, 1.39):
            g.box("heart", x + pos, 22, z, 0.44, 3.05, 0.9)
        g.box("red", x, 23.14, z, 2.86, 2.64, 2.38)
        for dz in (-1.23, 1.23):
            g.box("brass", x, 23.18, z + dz, 2.87, 2.56, 0.2)
            g.box("cloth", x, 23.38, z + dz * 1.09, 2.46, 2.16, 0.14)
    for a in (-3.78, 3.78):
        lamp(g, x + a, 26.12, z - 4.65, 0.9, stem=0.88)
    g.chest(0, x + s * 2, 15, z + 2, ("东钟楼" if s > 0 else "西鼓楼") + "下层")


def wing(g, s):
    x = s * 38
    z = Z
    g.fill("ashlar", x - 9, 10, z - 9, x + 9, 17, z + 9)
    g.floor("limestone", x - 9, 19, z - 9, x + 9, z + 9)
    g.stair(x, 14, z - 14, 5, 5, "limestone", solid=4)
    for a in (-3, 3):
        for j in range(5):
            g.fill("sandstone", x + a, 14, z - 14 + j, x + a, 15 + j, z - 14 + j)
            g.box("limestone", x + a, 16 + j, z - 14 + j, 1, 0.19, 1)
    for i, y in enumerate([19, 29, 39]):
        r = [7, 6, 6][i]
        if i:
            g.floor("cedar", x - r - 2, y, z - r - 2, x + r + 2, z + r + 2)
        for t in (-1, 1):
            for side in (False, True):
                a = x if not side else z
                b = z if not side else x
                wall = b + t * r
                facade(
                    g, a, y, wall, 2 * r, 7.85, 3 if (i < 2 or side and t == -s or not side) else 0, side, t
                )
                line(
                    g,
                    "wine",
                    x + t * (r + 1) if side else x - r - 1,
                    z - r - 1 if side else z + t * (r + 1),
                    x + t * (r + 1) if side else x + r + 1,
                    z + r + 1 if side else z + t * (r + 1),
                    y + 7.23,
                    0.7,
                    0.86,
                )
                for k in (-r - 1, -3, 3, r + 1):
                    xx = x + (t * (r + 1) if side else k)
                    zz = z + (k if side else t * (r + 1))
                    if not side or abs(k) < r:
                        post(g, xx, y, zz, 8, "red", 0.78)
                    bracket(g, xx, y + 7.81, zz, t if side else 0, 0 if side else t)
                if i:
                    for p in (-1, 1):
                        end = 2.6 if side and t == -s and i == 2 else 0
                        if side:
                            rail(g, x + t * (r + 2), z + p * end, x + t * (r + 2), z + p * (r + 2), y)
                        else:
                            rail(g, x + p * end, z + t * (r + 2), x + p * (r + 2), z + t * (r + 2), y)
            lamp(g, x + 5.6 * t, y + 6.66, z - r - 1.8, 0.91, stem=1.4)
        if i != 2:
            hip_roof(g, x, y + 7.98, z, r + 1, r + 1, 2.1, 3, "hall", belt=3)
        else:
            hip_roof(g, x, y + 7.97, z, r + 1, r + 1, 6.24, 3, "temple")
        if i == 0:
            shelf(g, x, 19, z + 5, 6, books=False)
            g.chest(0, x + s * 3, 19, z + 2, ("东剑阁" if s == 1 else "西符阁") + "前厅")
        if i == 1:
            for j in (-3, 3):
                shelf(g, x + j, y, z + 4, 3, h=5)
        if i == 2:
            g.oct("rug", x, y - 1, z, 3)
            g.oct("inlay", x, y - 1, z, 3, 2)
            g.box("bronze", x, y, z, 2.58, 0.41, 2.58)
            g.box("patina", x, y + 0.4, z, 1.45, 2.36, 1.45)
            g.box("brass", x, y + 2.7, z, 1.61, 0.23, 1.61)
            g.box("blue", x, y + 2.91, z, 0.76, 0.8, 0.76)
            g.chest(1, x + s * 3, 39, z - 2, ("东剑阁" if s == 1 else "西符阁") + "三层阵枢")
    g.stair(x + s * 4, 19, z - 5, 10, 3, "cedar", clear=4)
    g.stair(x + s * 5, 29, z - 4, 10, 3, "cedar", axis="x", direction=-s, clear=4)
    # 三层廊桥的荷载落在两座楼的外柱和中间的一组叉撑上。
    g.floor("oak", s * 11, 39, z - 2, s * 31, z + 2)
    for t in (-1, 1):
        line(g, "heart", s * 13, z + 2 * t, s * 30, z + 2 * t, 37.49, 0.63, 0.7)
        rail(g, s * 13, z + 2.4 * t, s * 30, z + 2.4 * t, 39)
        for a in (15, 20, 25, 30):
            post(g, s * a, 39, z + 2.4 * t, 4.85, "wine", 0.47)
        line(g, "wine", s * 13, z + 2.4 * t, s * 31, z + 2.4 * t, 43.48, 0.47, 0.6)
        arch(g, s * 22, 33.2, z + 2 * t, 8, 3.9, "wine", 1.1, thick=0.93)
        for a in (17, 22, 27):
            lamp(g, s * a, 43, z + t * 3, 0.77, stem=0.66)
    hip_roof(g, 22 * s, 44, z, 8, 2, 2.1, 1, "hall")


def tower_wall(g, y, h, r, index):
    cut = floor(1.44 * (r + 0.34)) - r
    # 斜面按八角逐格砌筑，四个正面嵌入独立的门窗框。
    for x, z in octarea(r):
        if max(abs(x), abs(z)) == r and min(abs(x), abs(z)) < cut:
            continue
        if octdist(x, z) < r - 0.67:
            continue
        if index == 6:
            continue
        g.fill("wall", x, y, Z + z, x, y + h - 3, Z + z)
        g.set("wine", x, y, Z + z)
        g.set("wine", x, y + h - 3, Z + z)
        if abs(x) == abs(z) or abs(abs(x) - abs(z)) == 1:
            g.fill("amber", x, y + 2, Z + z, x, y + h - 5, Z + z)
    # 每面斜墙的窗洞用立枋收边，窄框沿八角外缘转折。
    for sx in (-1, 1):
        for sz in (-1, 1):
            c = (r + cut) * 0.5
            corner = (sx * c, Z + sz * c)
            if index != 6:
                half = 1.54 if r >= 10 else 1.12
                for xc, zc in octarea(r):
                    if xc * sx < cut or zc * sz < cut:
                        continue
                    if abs(xc) + abs(zc) != r + cut:
                        continue
                    a, b = xc + 0.48 * sx, Z + zc + 0.48 * sz
                    for level in (y + 1.61, y + h - 4.04):
                        g.box("wine", a, level, b, 1.21, 0.28, 1.21)
                    if abs(abs(xc) - c) <= half:
                        g.box("heart", a, y + 1.69, b, 0.95, h - 5.63, 0.95)
                        g.box("lattice", a + 0.058 * sx, y + 1.89, b + 0.058 * sz, 0.94, h - 6.03, 0.94)
                    elif abs(abs(xc) - c) < half + 1:
                        g.box("red", a, y + 0.73, b, 0.66, h - 3.39, 0.66)
                if index in (0, 2, 4):
                    lamp(g, corner[0] + 1.8 * sx, y + h - 3.51, corner[1] + 1.8 * sz, 0.85, stem=1.28)
            else:
                post(g, corner[0], y, corner[1], h - 2.1, "wine", 0.74)
    for s in (-1, 1):
        for side in (False, True):
            if index != 6:
                door = 5 if index == 0 and not side else 3
                facade(g, Z if side else 0, y, s * r if side else Z + s * r, 2 * cut, h - 2, door, side, s)
            for k in (-cut, cut):
                px = s * r if side else k
                pz = Z + k if side else Z + s * r
                post(g, px, y, pz, h - 1.85, "red", 0.96)
            for k in (-cut - 1, -2.4, 2.4, cut + 1):
                x = s * (r + 1.68) if side else k
                z = Z + k if side else Z + s * (r + 1.68)
                post(g, x, y, z, h - 2.07, "red", 0.84)
                bracket(g, x, y + h - 2.11, z, s if side else 0, 0 if side else s)
            p = s * (r + 1.7)
            for dy, dw, mat, dd in [
                (-2.86, 1.03, "wine", 0.72),
                (-2.25, 1.16, "jade2", 0.39),
                (-1.95, 1.44, "heart", 0.25),
            ]:
                if side:
                    g.box(mat, p, y + h + dy, Z, dw, dd, 2 * cut + 3.27)
                else:
                    g.box(mat, 0, y + h + dy, Z + p, 2 * cut + 3.27, dd, dw)
            if not side:
                for dx in (-cut + 0.4, cut - 0.4):
                    lamp(g, dx, y + h - 3.48, Z + s * (r + 2.33), 0.77, stem=0.9)
                if not index:
                    if s < 0:
                        nameplate(g, 0, y + h - 4.56, Z - r - 2.28, "伏妖殿", 1.68)
            if index > 0:
                end = 2.7 if index == 2 and side else 0
                for t in (-1, 1):
                    if side:
                        rail(g, s * (r + 2.48), Z + t * end, s * (r + 2.48), Z + t * (cut + 1.12), y)
                    else:
                        rail(g, t * end, Z + s * (r + 2.48), t * (cut + 1.12), Z + s * (r + 2.48), y)
        for t in (-1, 1):
            for level, thick, mat in [(h - 2.67, 0.82, "wine"), (h - 2.14, 0.54, "jade2")]:
                g.beam(
                    mat,
                    (s * (r + 1.7), y + level, Z + t * (cut + 1)),
                    (s * (cut + 1), y + level, Z + t * (r + 1.7)),
                    thick,
                )
            if index:
                for dy, thick in ((0.28, 0.2), (0.96, 0.19)):
                    g.beam(
                        "red",
                        (s * (r + 2.48), y + dy, Z + t * (cut + 1.12)),
                        (s * (cut + 1.12), y + dy, Z + t * (r + 2.48)),
                        thick,
                    )
                for a in (0.25, 0.5, 0.75):
                    u = (r + 2.48) * (1 - a) + (cut + 1.12) * a
                    v = (cut + 1.12) * (1 - a) + (r + 2.48) * a
                    g.box("red", s * u, y, Z + t * v, 0.23, 1.1, 0.23)


def tower(g):
    for y, r, material in [
        (13, 20, "ashlar"),
        (14, 20, "limestone"),
        (15, 19, "sandstone"),
        (16, 19, "ashlar"),
        (17, 19, "ashlar"),
        (18, 19, "sandstone"),
        (19, 20, "limestone"),
    ]:
        g.oct(material, 0, y, Z, r)
    for sign in (-1, 1):
        g.stair(0, 14, Z - 25 * sign, 6, 9, "limestone", direction=sign, solid=5)
        for i in range(6):
            z = Z - sign * (25 - i)
            g.fill("limestone", -4, 14, z, 4, 14 + i, z)
            for s in (-1, 1):
                g.fill("sandstone", 5 * s, 14, z, 5 * s, 15 + i, z)
                g.box("ivory", 5 * s, 16 + i, z, 1.05, 0.23, 1)
        for x in (-7, 7):
            stone_lamp(g, x, 20, Z - sign * 18)
            rail(g, x, Z - sign * 19.78, 8.75 * (1 if x > 0 else -1), Z - sign * 19.78, 20, "white")
        rail(g, sign * 19.82, Z - 8.7, sign * 19.82, Z + 8.7, 20, "white")
        for t in (-1, 1):
            for dy in (0.32, 0.97):
                g.beam(
                    "limestone",
                    (sign * 19.77, 20 + dy, Z + 8.7 * t),
                    (sign * 8.7, 20 + dy, Z + 19.77 * t),
                    0.28,
                )
            for j in range(1, 6):
                g.box("ivory", sign * (19.8 - 1.85 * j), 20, Z + t * (8.7 + 1.85 * j), 0.4, 1.28, 0.4)
    for i, (y, r) in enumerate(LEVELS):
        h = LEVELS[i + 1][0] - y if i < 6 else 10
        if i:
            g.oct("heart", 0, y - 1, Z, r + 3)
            g.oct("cedar", 0, y - 1, Z, r + 2)
        g.oct("oak" if i else "paving", 0, y - 1, Z, r - 1)
        g.oct("wine", 0, y - 1, Z, r - 2, r - 3)
        g.oct("inlay", 0, y - 1, Z, min(5, r - 3), min(5, r - 3) - 1)
        g.oct("rug" if i % 2 == 0 else "jade2", 0, y - 1, Z, 3)
        g.oct("inlay", 0, y - 1, Z, 1)
        tower_wall(g, y, h, r, i)
        if i < 6:
            octroof(g, 0, y + h - 2.14, Z, r + 6, r + 1, 1.72, "temple")
        else:
            octroof(g, 0, y + h - 2.1, Z, r + 6, 0, 8.7, "temple")
        for s in (-1, 1):
            for t in (-1, 1):
                if i <= 3:
                    post(g, s * 4.5, y, Z + t * 5, h - 1, "wine", 0.82)
                    lamp(g, s * 4.5, y + h - 2.29, Z + t * 4.18, 0.93, stem=1.23)
                if i == 4:
                    shelf(g, 3.65 * s, y, Z + t * 6.11, 4, h=5)
        if i == 0:
            for s in (-1, 1):
                stone_lamp(g, s * 3.8, y, Z - 7)
                g.box("wine", s * 3.85, y, Z + 8, 2, 0.78, 1.6)
                casket(g, s * 3.85, y + 0.78, Z + 8, 0.87, True)
        if i == 1:
            for s in (-1, 1):
                for t in (-1, 1):
                    flag(g, 3.5 * s, y + 6.3, Z + 7 * t, 2.25, 4.45)
        if i == 2:
            for s in (-1, 1):
                shelf(g, 0, y, Z + 8 * s, 4, books=False, h=3)
        if i == 3:
            for s in (-1, 1):
                for t in (-1, 1):
                    stone_lamp(g, s * 3.1, y, Z + 3.1 * t, True, 0.9)
        if i == 5:
            for s in (-1, 1):
                g.box("heart", s * 3, y, Z + 4.05, 2.8, 0.87, 1)
                casket(g, s * 3.4, y + 0.88, Z + 4.05, 0.76, True)
        if i == 6:
            g.fill("wine", -3, y, Z + 3, 3, y, Z + 5)
            g.fill("inlay", -3, y, Z + 3, 3, y, Z + 3)
            seal_disk(g, 0, y + 3.9, Z + 5.9, 2.65)
            for s in (-1, 1):
                lamp(g, s * 3.8, y + 6, Z + 3.6, 1.16, stem=3)
    for i, ((y, r), (nexty, nr)) in enumerate(zip(LEVELS, LEVELS[1:])):
        s = (-1) ** i
        first_z = Z + 1 if i == 1 else Z - 4 * s
        g.stair(s * (nr - 2), y, first_z, nexty - y, 3, "cedar", direction=s, clear=4)
    # 铜质相轮与莲座
    with g.layer(ROOF):
        for h, w, mat in [
            (91.8, 4.8, "jade"),
            (92.45, 3.6, "bronze"),
            (93.25, 3.95, "brass"),
            (93.8, 2.52, "gilt"),
        ]:
            g.box(mat, 0, h, Z, w, 0.81, w)
        g.box("brass", 0, 94, Z, 0.93, 8.54, 0.93)
        for i in range(7):
            w = 3.4 - 0.32 * i
            g.box("gilt" if i % 2 == 0 else "brass", 0, 94.54 + i * 0.91, Z, w, 0.37, w)
        g.box("gilt", 0, 101.31, Z, 1.78, 1.06, 1.78)
        g.box("brass", 0, 102.32, Z, 1.22, 0.7, 1.22)
        g.box("gilt", 0, 103, Z, 0.52, 1.59, 0.52)
    # 塔底甬道从后院进入，避开主殿的登塔梯。
    g.oct("granite", 0, 2, Z, 14, height=11)
    g.oct(None, 0, 4, Z, 12, height=9)
    g.oct("flag", 0, 3, Z, 11)
    g.oct("brass", 0, 3, Z, 7, 6)
    g.oct("jade2", 0, 3, Z, 4)
    g.fill("granite", 4, 2, 17, 25, 12, 28)
    g.fill(None, 5, 4, 23, 23, 10, 27)
    g.fill(None, 5, 4, 17, 9, 10, 26)
    g.stair(23, 14, 25, 10, 5, "granite", "x", -1, down=True, clear=5)
    for a in (8, 12):
        lamp(g, a, 8.6, 25, 0.8, True, 2.4)
    g.fill(None, -6, 14, 33, 6, 20, 38)
    g.fill("ashlar", -6, 9, 36, 6, 12, 40)
    g.floor("paving", -6, 14, 37, 6, 40)
    g.stair(0, 14, 36, 6, 9, "limestone", direction=-1, solid=5)
    for s in (-1, 1):
        post(g, s * 5.55, 14, 36, 6.29, "wine", 0.83)
        g.box("limestone", s * 5.46, 14, 39, 0.62, 1.53, 2.85)
        lamp(g, s * 5, 18.71, 35.18, 0.83, stem=1.32)
    for x in (-4, 4):
        stone_lamp(g, x, 14, 39)
    for x in (-6, 6):
        for z in (5, 17):
            post(g, x, 4, z, 9, "heart", 1.48)
            stone_lamp(g, x * 0.7, 4, z, True)
            g.beam("iron", (x, 12, z), (0, 7.3, Z), 0.18)
    g.oct("dark", 0, 4, Z, 2)
    seal_disk(g, 0, 7, Z, 2.35, reverse=True)
    for a in (0, 1):
        g.chest(2, (-2, 2)[a], 76, Z + 4, "七层镇塔主坛" + ("西匣" if a == 0 else "东匣"))
    g.chest(2, 0, 4, Z - 5, "塔底石室")
    g.chest(0, -6, 20, Z + 6, "一层伏妖殿")
    g.chest(1, 6, 30, Z - 6, "二层弓阵回廊")
    g.chest(1, -2, 48, Z - 5, "四层试剑殿")
    g.chest(1, 0, 57, Z + 6, "五层藏经阁")
    g.chest(1, -3, 66, Z - 3, "六层观风台")


def build():
    g = World("pagoda", "镇妖浮屠塔院", (64, 62, 59, 108), 21)
    landscape(g)
    entrance(g)
    for s in (-1, 1):
        belfry(g, s)
        wing(g, s)
    tower(g)
    temple_finish(g)
    # 东岸沿崖石台
    g.fill("ashlar", 44, 7, -6, 48, 12, -2)
    g.floor("paving", 44, 14, -6, 48, -2)
    g.fill(None, 44, 14, -5, 44, 17, -3)
    g.chest(0, 47, 14, -4, "东崖观瀑台")
    for s in (-1, 1):
        g.clear_land(s * 38 - 8, 19, 3, s * 38 + 8, 52, 19)
        g.clear_land(s * 33 - 5, 15, -24, s * 33 + 5, 27, -14)
    g.entry = (0, 12, -54)
    return g


def temple_finish(g):
    # 伏妖殿的梁枋围出方井。琉璃供塔在殿后，留出中央地坪。
    for y, mat, r, w, h in [
        (27.82, "wine", 4.65, 0.61, 0.64),
        (28.44, "jade2", 4.03, 0.58, 0.43),
        (28.74, "brass", 3.54, 0.23, 0.23),
    ]:
        for s in (-1, 1):
            g.box(mat, 0, y, Z + r * s, r * 2 + w, h, w)
            g.box(mat, r * s, y, Z, w, h, r * 2 + w)
    for i in range(4):
        a = pi / 4 + i * pi / 2
        g.beam(
            "heart",
            (4.6 * cos(a) * 1.4, 28.32, Z + 4.6 * sin(a) * 1.4),
            (1.64 * cos(a), 27.06, Z + 1.64 * sin(a)),
            0.39,
        )
    for y, w, m in [
        (27.43, 3.56, "brass"),
        (27.12, 3.14, "wine"),
        (26.84, 2.48, "lamp"),
        (26.6, 1.8, "brass"),
    ]:
        g.box(m, 0, y, Z, w, 0.31, w)
    for s in (-1, 1):
        g.box("wine", s * 2.9, 20, Z + 10.45, 1.43, 7.31, 0.69)
        g.box("inlay", s * 2.9, 20.68, Z + 9.97, 0.72, 6.08, 0.31)
        g.box("brass", s * 2.9, 20, Z + 10.45, 1.52, 0.6, 0.8)
        lamp(g, s * 2.72, 26, Z + 8.9, 0.94, False, 2.33)
        panel(g, s * 2.1, 22.18, Z + 10.58, 1.34, 4.91, False, "panel", "wine")
        for t in (-1, 1):
            g.box("wine", s * 4.52, 27.49, Z + t * 5, 2.26, 0.44, 1.31)
            g.box("jade2", s * 4.52, 27.87, Z + t * 5, 1.57, 0.32, 2.14)
    g.box("heart", 0, 20, Z + 10.68, 5.73, 7.29, 0.56)
    g.box("border", 0, 20.76, Z + 10.36, 4.99, 0.66, 0.24)
    for mat, y, w, h in [
        ("granite", 20, 4.31, 0.44),
        ("limestone", 20.43, 3.96, 0.41),
        ("bronze", 20.84, 3.37, 0.28),
        ("patina", 21.09, 2.46, 0.92),
        ("brass", 22, 2.91, 0.2),
        ("jade2", 22.13, 2.21, 0.27),
    ]:
        g.box(mat, 0, y, Z + 8, w, h, w)
    for i in range(3):
        w = 1.57 - 0.28 * i
        y = 22.4 + 1.09 * i
        g.box("lamp", 0, y, Z + 8, 0.68, 0.91, 0.68)
        for s in (-1, 1):
            for t in (-1, 1):
                g.box("bronze", s * 0.42 * w, y, Z + 8 + t * 0.42 * w, 0.21, 0.97, 0.21)
        g.box("brass", 0, y + 0.82, Z + 8, w + 0.69, 0.19, w + 0.69)
        g.box("patina", 0, y + 0.99, Z + 8, w + 0.2, 0.14, w + 0.2)
    g.box("gilt", 0, 25.62, Z + 8, 0.35, 1.19, 0.35)
    # 塔座的束腰包边与栏杆之间设四个小石龛。
    for s in (-1, 1):
        for t in (-1, 1):
            for a in (8, 13):
                x, z = s * a, Z + t * (23 - a)
                g.box("sandstone", x, 20, z, 1.42, 0.37, 1.42)
                g.box("limestone", x, 20.37, z, 0.91, 1.11, 0.91)
                g.box("jade2", x, 21.44, z, 1.48, 0.33, 1.48)
                g.box("jade", x, 21.78, z, 0.8, 0.32, 0.8)
                g.box("brass", x, 22.08, z, 0.31, 0.38, 0.31)
        for t in (-1, 1):
            suspended(
                g, (s * 15.7, 39.06, Z + t * 2.43), (s * 28.7, 39.06, Z + t * 2.43), 3.22, "bronze", 0.17, 20
            )
            for p in (18, 22, 26):
                lamp(g, s * p, 36.47, Z + t * 2.44, 0.74, False, 1.23)
    # 地宫立壁的浅龛与八方拱座。
    for i in range(8):
        a = pi * i / 4
        x = round(10.74 * cos(a))
        z = Z + round(10.74 * sin(a))
        if x > 0 and z > Z:
            continue
        g.box("dark", x, 4, z, 1.64, 8.94, 1.64)
        for y in (4.4, 10.81, 12):
            g.box("patina", x, y, z, 1.87, 0.52, 1.87)
        lamp(g, x * 0.86, 10.3, Z + (z - Z) * 0.86, 0.87, True, 2.8)
    for r in (3, 5, 8, 10):
        for s in (-1, 1):
            for t in (-1, 1):
                g.beam("dark", (s * r, 12.53, Z + t * r * 0.42), (s * r * 0.42, 12.53, Z + t * r), 0.63)
            g.box("jade2", r * s, 12.25, Z, 0.4, 0.47, r * 0.86 + 0.42)
            g.box("jade2", 0, 12.25, Z + r * s, r * 0.86 + 0.42, 0.47, 0.4)
