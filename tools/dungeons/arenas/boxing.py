"""风脊冻原：练功坪嵌进山谷，入口在南坡，钟楼和小屋错开。"""

from math import cos, pi, sin

from .. import craft
from ..geometry import ROOF, noise, octarea, octdist
from .common import (
    ACTIVE,
    REST,
    TAU,
    die,
    floor_steps,
    landscape,
    lantern,
    rim,
    tiled_roof,
    torch,
    wind_flag,
)

Y = 15


def mountains(g):
    # 练拳的石壁。裂痕顺着岩层伸开，三个拳印的指节留有凹口。
    for x in range(-8, 9):
        front = 15
        top = Y + 7 + round(noise(x, 1, 3, 11) * 2)
        g.fill("gneiss", x, Y - 3, front, x, top, 22)
        g.fill("north", x, top + 1, front, x, top + 1, 23)
        g.box("snow", x, top + 2, front + 2, 1, 0.28, 5)
        for j in range(4):
            if x in (-8, 8):
                g.box("north", x, Y - 1 + j * 2, front - 0.45, 1.23, 2.01, 0.34 + g.rng.random() * 0.35)
    # 用真正凹入的底面和厚侧壁表现拳印，按相邻的石壁连续合并。
    punches = [(-3.7, 18.37, 0.87), (0.55, 19.2, 1.38), (4.3, 18.18, 0.71)]

    def gap(x, y):
        for cx, cy, sc in punches:
            u = (x - cx) / sc
            v = (y - cy) / sc
            if -0.8 < u < 0.62 and -0.5 < v < 0.14 or 0.4 < u < 0.97 and -0.26 < v < 0.32:
                return True
            for index, off in enumerate([-0.63, -0.24, 0.14, 0.52]):
                if abs(u - off) < 0.161 and 0 < v < [0.67, 0.85, 0.78, 0.54][index]:
                    return True
        return False

    for i in range(68):
        y = 14 + i * 0.125
        left = None
        for j in range(-60, 61):
            x = j * 0.125
            if j < 60 and not gap(x + 0.0625, y + 0.0625):
                if left is None:
                    left = x
            elif left is not None:
                g.box("bluewall", 0.5 * (x + left), y, 14.302, x - left, 0.125, 0.42)
                left = None
    for x, y, sc in punches:
        for a in (0.13, 1.04, 2.21, 2.96, 4.88, 5.65):
            p = (x + 0.78 * sc * cos(a), y + 0.78 * sc * sin(a), 14.083)
            for j in range(3):
                a += g.rng.uniform(-0.56, 0.56)
                q = (p[0] + sc * cos(a) * 0.55, p[1] + sc * sin(a) * 0.56, 14.083)
                g.beam("gneiss", p, q, 0.074 - 0.017 * j, 0.025)
                p = q


def snowhouse(g):
    x, y, z = -14, Y + 1, 7
    g.fill("greybrick", x - 7, y - 4, z - 5, x + 7, y - 2, z + 5)
    g.floor("yard", x - 7, y, z - 5, x + 7, z + 5)
    floor_steps(g, x, y, 1.5, 5, 6, material="pale", trim="greybrick")
    g.box("deck", x, y, z + 1, 11.7, 0.14, 7)
    for side in (-1, 1):
        g.fill("greybrick", x + 6 * side, y, z - 3, x + 6 * side, y + 4, z + 4)
        g.box("log", x + side * 6, y + 4.78, z + 0.5, 0.71, 0.5, 8.45)
        for dx in (2, 6):
            craft.post(g, x + side * dx, y, z - 4.15, 5.12, "log", 0.48)
        for dx in (4.1 * side,):
            g.box("cedar", x + dx, y, z - 3, 3.9, 5, 0.44)
            craft.panel(g, x + dx, y + 1.26, z - 3.27, 3.25, 2.27, m="amber", frame="log")
    g.fill("greybrick", x - 5, y, z + 4, x + 5, y + 4, z + 4)
    g.box("cedar", x, y + 3.78, z - 3, 4, 1.32, 0.55)
    for i in (-1, 1):
        g.box("log", x + 1.72 * i, y, z - 3, 0.4, 4.28, 0.71)
        g.box("iron", x + 1.72 * i, y + 0.44, z - 3, 0.49, 0.17, 0.76)
        lantern(g, x + 3.19 * i, y + 4.35, z - 4.5, 0.85, False, 0.52)
    g.box("log", x, y + 4.5, z - 4.1, 13.32, 0.61, 0.67)
    craft.nameplate(g, x, y + 3.94, z - 4.59, "伏山拳场", 1.04)
    # 屋脊积雪，山墙和檩条在檐下可见
    with g.layer(ROOF):
        for k in range(7):
            t = 5.18 + (6 - k) * 0.53
            for s in (-1, 1) if k else (1,):
                g.box("greytile", x, y + t - 0.29, z + k * s, 16.2, 0.63, 1.02)
                g.box("snow", x, y + t + 0.32, z + k * s, 16.05, 0.23, 1.01)
                for dx in (-1, 1):
                    g.box("greybrick", x + 6 * dx, y + 4.92, z + k * s, 0.75, t - 4.85, 1.02)
                    g.box("slatecap", x + 7.88 * dx, y + t + 0.23, z + k * s, 0.52, 0.23, 1.02)
                if k == 6:
                    g.box("charcoal", x, y + t - 0.56, z + s * k, 16.3, 0.32, 0.65)
                    for tx in range(-15, 16):
                        g.box("cedar", x + tx * 0.49, y + t - 0.66, z + s * (k + 0.02), 0.22, 0.25, 0.86)
                        if s < 0 and g.rng.random() < 0.45:
                            drop = 0.15 + g.rng.random() ** 2 * 0.78
                            g.box(
                                "icicle", x + tx * 0.49, y + t - 0.22 - drop, z + s * (k + 0.54), 0.11, drop, 0.13
                            )
        g.box("slatecap", x, y + 8.52, z, 16.7, 0.45, 0.72)
        g.box("snow", x, y + 8.96, z, 16.69, 0.18, 0.67)
    craft.shelf(g, x - 3, y + 0.15, z + 3, 4, h=3)
    g.box("log", x + 3, y + 0.15, z + 2, 4.5, 0.52, 2.4)
    g.box("straw", x + 3, y + 0.67, z + 2, 4.14, 0.23, 2.2)
    g.box("rug", x + 2.2, y + 0.9, z + 2, 1.1, 0.24, 2)
    torch(g, x, y + 0.17, z + 0.59, 0.56)
    for i in range(5):
        for j in range(3 if i not in (0, 4) else 2):
            g.box("log", x - 4.8 + i * 0.55, y + j * 0.51, z - 4.7, 0.52, 0.5, 1.26)
            g.box("endgrain", x - 4.8 + i * 0.55, y + 0.04 + j * 0.51, z - 5.339, 0.43, 0.41, 0.035)


def bell(g, x, y, z):
    g.fill("greybrick", x - 4, y - 4, z - 3, x + 4, y - 2, z + 3)
    g.floor("pale", x - 4, y, z - 3, x + 4, z + 3)
    floor_steps(g, x, y, z - 3.5, 4, 4, material="yard", trim="paveedge")
    for dx in (-3, 3):
        for dz in (-2, 2):
            craft.post(g, x + dx, y, z + dz, 7.1, "wine", 0.68)
            g.box("brass", x + dx, y + 1.1, z + dz, 0.74, 0.16, 0.74)
        g.box("wine", x + dx, y + 6.4, z, 0.62, 0.7, 5.36)
    g.box("heart", x, y + 6.64, z, 7.3, 0.73, 0.74)
    for t in (-1, 1):
        g.box("wine", x, y + 6.43, z + 2 * t, 7.64, 0.62, 0.72)
        g.box("oldgold", x, y + 6.81, z + 2.44 * t, 7.18, 0.15, 0.13)
        lantern(g, x + 2 * t, y + 5.69, z - 2, 0.78, False, 0.7)
    tiled_roof(
        g,
        x,
        y + 7.18,
        z,
        3,
        2,
        2.18,
        "hall",
        2,
        {"glaze": "drift", "edge": "greytile", "jade": "slatecap", "wine": "charcoal"},
    )
    # 钟钮、合口、乳钉和撞木
    g.box("blackiron", x, y + 5.35, z, 0.31, 1.42, 0.31)
    for a in range(12):
        t = TAU * a / 12
        g.box("brass", x + 0.56 * cos(t), y + 5.15 + 0.58 * sin(t), z, 0.27, 0.27, 0.44)
    for mat, dy, r, h in [
        ("darkbronze", 1.54, 1.74, 0.26),
        ("oldgold", 1.79, 1.68, 0.1),
        ("patinated", 1.88, 1.57, 0.43),
        ("oldgold", 2.31, 1.54, 0.12),
        ("darkbronze", 2.43, 1.44, 1.32),
        ("golden", 3.74, 1.44, 0.32),
        ("darkbronze", 4.06, 1.29, 0.42),
        ("oldgold", 4.46, 1.24, 0.12),
        ("patinated", 4.58, 1.11, 0.25),
        ("brass", 4.82, 0.67, 0.27),
    ]:
        die(g, mat, x, y + dy, z, r, h)
    for s in (-1, 1):
        for dx in (-0.9, -0.53, 0.53, 0.9):
            for dy in (2.63, 3.04, 3.47):
                g.box("oldgold", x + dx, y + dy, z + 1.43 * s, 0.16, 0.158, 0.145)
        g.box("oldgold", x, y + 2.34, z + 1.45 * s, 0.11, 1.41, 0.11)
        g.box("verm", x + 3 * s, y + 3.5, z - 2.45, 0.42, 2.48, 0.12)
    g.box("log", x, y + 2.4, z - 3.6, 0.49, 0.52, 3.39)
    g.box("brass", x, y + 2.36, z - 5.19, 0.59, 0.61, 0.23)
    for dz in (-2.36, -4.52):
        for s in (-1, 1):
            g.beam("twine", (x + 0.86 * s, y + 6.53, z - 2.16), (x + 0.17 * s, y + 2.5, z + dz), 0.083)
        g.box("iron", x, y + 2.32, z + dz, 0.63, 0.67, 0.23)


def yard(g):
    for dx, dz in octarea(11):
        r = octdist(dx, dz)
        g.fill("greybrick", dx, Y - 3, dz - 3, dx, Y - 2, dz - 3)
        g.set("paveedge" if r > 10.29 else "yard", dx, Y - 1, dz - 3)
    for r, w, m in [
        (10.88, 0.17, "pale"),
        (10.3, 0.1, "brass"),
        (8.08, 0.17, "paveedge"),
        (7.7, 0.13, "pale"),
        (2.4, 0.16, "paveedge"),
        (1.9, 0.1, "oldgold"),
    ]:
        rim(g, m, 0, Y + 0.006, -3, r, w, 0.035)
    for a in range(8):
        angle = a * pi / 4
        for j in range(3):
            dist = 7.28 - 0.28 * j
            x = cos(angle) * dist
            z = -3 + sin(angle) * dist
            g.beam(
                "paveedge",
                (x + sin(angle) * 0.68, Y + 0.028, z - cos(angle) * 0.68),
                (x - sin(angle) * 0.68, Y + 0.028, z + cos(angle) * 0.68),
                0.04,
                0.131,
            )
    floor_steps(g, 0, Y, 8.49, 5, 4, material="yard", trim="paveedge", d=1)
    floor_steps(g, 0, Y, -14.49, 6, 6, material="yard", trim="paveedge")
    for i in range(13):
        g.box("pale", 0.48 * sin(i * 0.6), 11.96, -19.25 - i * 1.4, 3.65 + g.rng.random(), 0.125, 1.32)
    for s in (-1, 1):
        wind_flag(g, 5 * s, Y - 1, -13, 6.2, s, "verm", 3.4)
        wind_flag(g, 7 * s, Y - 2, 7.9, 7.7, -s, "verm", 2.85)
        torch(g, s * 3.94, Y - 2.36, -16.73, 0.91)
        for j in range(5):
            x = s * (9 if j in (0, 4) else 10)
            z = -10 + j * 3.2
            with g.layer(REST):
                g.box("log", x, Y, z, 0.65, 2.45, 0.65)
                g.box("endgrain", x, Y + 2.45, z, 0.67, 0.065, 0.67)
                for yy in (0.37, 1.1, 2.23):
                    g.box("twine", x, Y + yy, z, 0.73, 0.14, 0.73)
                g.box("verm", x, Y + 1.65, z, 0.7, 0.26, 0.71)
                for sign in (-1, 1):
                    g.beam(
                        "wood",
                        (x, Y + 1.33 + 0.36 * sign, z),
                        (x - 0.85 * s, Y + 1.56 + 0.36 * sign, z + sign * 0.56),
                        0.21,
                    )
            with g.layer(ACTIVE):
                g.box("log", x, Y, z, 0.65, 0.51, 0.65)
                g.box("endgrain", x, Y + 0.51, z, 0.49, 0.13, 0.6)
                g.beam("log", (x + 0.38, Y + 0.55, z), (x + 2.2, Y - 1.36, z + 0.5), 0.59)
                g.beam("verm", (x + 0.54, Y + 0.5, z), (x + 0.8, Y + 0.24, z + 0.09), 0.69)
    for s in (-1, 1):
        craft.rail(g, 12 * s, -12, 12 * s, -0.3, 13.17, "log", 3)
        for j in (-12, -6, 0):
            g.box("snow", 12 * s, 14.56, j - 0.1, 0.47, 0.12, 0.47)


def build():
    g = landscape("han", "伏山拳场", 70, 76, 11)
    mountains(g)
    snowhouse(g)
    bell(g, 12, Y, 7)
    yard(g)
    return g
