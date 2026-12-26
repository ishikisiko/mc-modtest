"""镜冰洼地的古祭坛：湖下为蜿蜒的冰渊，两种状态共享同一套冰川轮廓。"""

from math import cos, hypot, pi, sin

from .. import craft
from ..geometry import noise
from .common import ACTIVE, REST, TAU, die, floor_steps, landscape, rim, smooth, torch

Y = 32


def lake(g):
    # 冰盖下是有实体底面的裂谷。外圈的镜冰洼地保留原来的起伏。
    for x in range(-34, 35):
        for z in range(-19, 22):
            slit = min(
                hypot(0.65 * (x + 4), 0.83 * (z - 0.6)),
                hypot(0.59 * (x - 14), z - 4 + 0.06 * x),
                abs(z - 3 * sin(0.15 * x)) + abs(x) * 0.22 + 1,
            )
            drop = round(27 * smooth(14.4, 5, slit + noise(x, z, 5, 25) * 1.35 + noise(x, z, 2.4, 11) * 0.45))
            if z < -10:
                drop = round(drop * smooth(-14, -10, z))
            if drop > 2:
                g.set("rift" if drop > 11 else "cobalt", x, Y - drop - 1, z)
                g.set("glassice", x, Y - 1, z)
                g.terrain[z - g.z0, x - g.x0] = Y - drop - 1
    # 近处的冰瀑从岩架下面垂落，侧面能看见蓝冰夹层。
    for cx, cz, r, h in [
        (-31, 8, 3, 12),
        (-28, -11, 2, 7),
        (-21, 21, 3, 11),
        (-13, 25, 4, 13),
        (25, 19, 4, 15),
        (33, 9, 3, 9),
        (34, -9, 3, 12),
        (16, 24, 3, 9),
    ]:
        for _ in range(7):
            x = cx + g.rng.randint(-r, r)
            z = cz + g.rng.randint(-r, r)
            width = g.rng.choice([1, 1.6, 2.1, 2.6, 3])
            height = h * g.rng.uniform(0.44, 1.14)
            base = Y - 1
            drift = g.rng.choice([-0.16, -0.06, 0.09, 0.2])
            for k in range(5):
                w = width * (1 - 0.148 * k)
                g.box(
                    ("iceblue", "glacier", "glassice", "ice", "firn")[k],
                    x + k * drift,
                    base + k * height / 5,
                    z,
                    w,
                    height / 5 + 0.061,
                    w * 1.1,
                )
            g.box("snow", x + drift * 4, base + height, z, width * 0.43, 0.14, width * 0.49)


def arch(g, x, y, z):
    # 古铜日晷立在湖边；右上象限残缺。八枚玉嵌正对角灯。
    def pt(a, r, d=0):
        return (x + r * cos(a), y + r * sin(a), z + d)

    for k in range(40):
        if k in range(4, 12):
            continue
        a, b = TAU * k / 40, TAU * (k + 1) / 40
        for mat, r, h, d in [
            ("darkbronze", 5.3, 0.87, 0.95),
            ("oldgold", 5.81, 0.14, 0.99),
            ("patinated", 4.89, 0.24, 0.97),
            ("goldchain", 4.68, 0.1, 0.62),
        ]:
            # 两端各有独立的伸缩缝和金属包边
            g.beam(mat, pt(a - 0.003, r), pt(b + 0.003, r), h, d)
        m = (a + b) * 0.5
        for sign in (-1, 1):
            g.beam("brassband", pt(m, 4.99, 0.5 * sign), pt(m, 5.66, 0.5 * sign), 0.09)
        if k in (0, 3, 12, 15, 18, 22, 36, 39):
            g.box("darkbronze", *pt(m, 5.05, -0.54), 0.73, 0.71, 0.25)
            g.box("golden", *pt(m, 5.13, -0.68), 0.54, 0.52, 0.15)
            g.box("iceshard", *pt(m, 5.21, -0.81), 0.35, 0.34, 0.151)
        if k % 4 == 0:
            g.box("oldgold", *pt(m, 5.47), 0.52, 0.62, 1.23)
    for side in (-1, 1):
        cx = x + 3.11 * side
        for mat, h, w, t in [
            ("stoneink", 0, 2.04, 0.52),
            ("patinated", 0.51, 1.77, 1.31),
            ("oldgold", 1.79, 1.87, 0.16),
            ("darkbronze", 1.92, 1.63, 0.57),
        ]:
            g.box(mat, cx, y - 3.6 + h, z, w, t, 2.3)
        g.box("pattern", cx, y - 3.08, z - 1.21, 1.35, 1.24, 0.135)


def altar(g):
    x, z = 0, -19
    for y, r, m in [(Y - 2, 8, "stoneink"), (Y - 1, 8, "paveedge"), (Y, 7, "paveedge"), (Y + 1, 6, "stoneink")]:
        g.oct(m, x, y, z, r)
    for rr, w in [(7.54, 0.24), (6.35, 0.34), (5.98, 0.15), (4.6, 0.18), (3.18, 0.12), (2.12, 0.18)]:
        rim(g, "oldgold", x, Y + (2 if rr < 6.6 else 1) + 0.03, z, rr, w, 0.065)
    floor_steps(g, 0, Y + 2, z - 6.47, 5, 4, material="greybrick", trim="oldgold")
    # 石板通道与残破灯座，保持面对龙的视野
    for k in range(13):
        g.box("pale" if k % 4 else "paveedge", 0, Y - 0.12, -28.5 - k, 4.67, 0.28, 0.954)
    for side in (-1, 1):
        g.box("golden", side * 2.62, Y + 0.06, -34, 0.38, 0.17, 12.7)
        for k in range(4):
            cx, cz = side * (4.16 + k * 0.45), -29.1 - k * 3.51
            torch(g, cx, Y + 0.1, cz, 1 if k % 2 == 0 else 0.77, cold=True)
    # 祭坛顶部的圆盘与八个铜盏
    die(g, "blackiron", 0, Y + 2, z, 2.3, 0.28)
    die(g, "darkbronze", 0, Y + 2.28, z, 2.14, 0.14)
    die(g, "patinated", 0, Y + 2.42, z, 1.77, 0.17)
    for i in range(8):
        a = i * TAU / 8 + pi / 8
        g.beam(
            "brassband",
            (0.65 * cos(a), Y + 2.605, z + 0.65 * sin(a)),
            (1.72 * cos(a), Y + 2.605, z + 1.72 * sin(a)),
            0.052,
            0.132,
        )
        xx, zz = 4.89 * cos(a), z + 4.89 * sin(a)
        die(g, "darkbronze", xx, Y + 2, zz, 0.6, 0.37)
        die(g, "oldgold", xx, Y + 2.37, zz, 0.47, 0.18)
        with g.layer(REST):
            die(g, "ice", xx, Y + 2.55, zz, 0.32, 0.14)
        with g.layer(ACTIVE):
            die(g, "core", xx, Y + 2.55, zz, 0.31, 0.31)
    die(g, "golden", 0, Y + 2.59, z, 0.73, 0.14)
    die(g, "blackiron", 0, Y + 2.73, z, 0.56, 0.07)
    die(g, "iceshard", 0, Y + 2.8, z, 0.37, 0.18)
    arch(g, 0, Y + 5.1, -14.83)
    for side in (-1, 1):
        for d in (-1, 1):
            cx, cz = side * (11 + (d == 1) * 4), -20 + 6 * d
            h = 6 + (d == side) * 3 + (d == -1) * 1.5
            if side == 1 and d == -1:
                h = 3.8
            g.box("greybrick", cx, Y - 1, cz, 2.74, 1.18, 2.74)
            g.box("patinated", cx, Y + 0.18, cz, 2.21, 0.69, 2.21)
            g.box("stoneink", cx, Y + 0.87, cz, 1.55, h, 1.55)
            for k in [-1, 1]:
                g.box("oldgold", cx + 0.79 * k, Y + 1.12, cz, 0.125, h - 0.56, 0.97)
                g.box("pattern", cx, Y + 1.35, cz + 0.79 * k, 1.08, h - 1.26, 0.17)
            g.box("darkbronze", cx, Y + h + 0.71, cz, 1.87, 0.52, 1.87)
            g.box("brass", cx, Y + h + 1.14, cz, 2.13, 0.19, 2.13)
            g.box("ice", cx, Y + h + 1.32, cz, 1.84, 0.38, 1.84)
            g.box("snow", cx, Y + h + 1.7, cz, 1.67, 0.24, 1.67)
            if d == 1:
                craft.suspended(
                    g, (cx, Y + h + 0.8, cz), (5.55 * side, Y + 5.1, -14.8), 1.65, "darkbronze", 0.185, 18
                )
            else:
                craft.suspended(
                    g, (cx, Y + h + 0.86, cz), (5.6 * side, Y + 1.27, -23), 1.4, "darkbronze", 0.18, 17
                )


def build():
    g = landscape("zhu", "昼夜冰渊", 85, 100, 217)
    lake(g)
    altar(g)
    return g
