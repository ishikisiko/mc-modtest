"""负雪玄武。龟、蛇与暖炉共用一座卧兽的连通石胎。"""

import numpy as np
from .volume import Field, paint, band, waves, radial, profile


def make():
    g = Field("beiyuan", 34)
    # 檐状的甲缘覆在两对前后足上。留出贴近地面的火门。
    terrain(g)
    g.oval((-4, 8.8, 0), (16.2, 6.5, 10.97), "carving", 2.38)
    for side in (-1, 1):
        limb(g, side, True)
        limb(g, side, False)
    # 背后沿轮廓升起的蛇尾与龟背合在同一截面里。
    serpent(g)
    dome(g)
    hearth(g)
    dragon(g)
    g.primary(2.5)
    return g


def terrain(g):
    a, x, y, z = g.block(-28.5, 0, -15.45, 27.95, 3.4, 14.49)
    t = radial((x + 1) / 26.85, (z + 0.46) / 14.62, 3.6)
    edge = t + 0.021 * waves(x * 0.49, 0, z * 0.60) + 0.016 * np.sin(x * 1.04 + z * 0.45)
    # 东南角顺城主府坡道收边，坡道本身占五格宽。
    edge = np.maximum(edge, (z + 0.55 * x) / 21.04)
    paint(a, (edge < 1.013) & (y < 0.76), "slab")
    paint(a, (edge < 0.998) & (y < 1.26), "bluegrey")
    paint(a, (edge < 0.96) & (y < 1.72), "cloudstone")
    paint(a, (edge < 0.905) & (y < 1.79) & (y > 1.1), "ice")
    winds = waves(x * 0.48, 0, z * 0.46) + 0.38 * np.cos(x * 0.7 + z * 0.31)
    ice = (edge < 0.983) & (y > 1.21) & (y < 1.83 + 0.31 * winds + 0.11 * np.cos(z * 2 + x * 0.6))
    paint(a, ice, "neve")
    paint(a, ice & (winds > -0.12), "snow")
    paint(a, (t < 0.95) & (y > 1.69) & (abs(x + 4.25) < 4.5) & (z > 6), "air")
    g.steps(-4.25, 14.47, 2.0, 7.8, "bluegrey", 4)
    g.box((-4.25, 1.28, 10.65), (8.55, 1.4, 4.18), "bluegrey", 0.2)
    g.box((-4.25, 1.86, 10.87), (7.7, 0.38, 4.17), "cloudstone")


def limb(g, s, front):
    x0 = 10.2 if front else -17.75
    b = 1 if front else -1

    def foot(x, y, z, r):
        return (x0 + b * x, y, s * z, r)

    row = [
        foot(-5.1, 11.2, 6.7, 5.3),
        foot(-2.05, 9.21, 8.76, 4.35),
        foot(-1.15, 6.24, 9.74, 3.36),
        foot(-0.32, 4.14, 10.07, 3.44),
    ]
    g.sweep(row, "slab", scale=(1.05, 1, 0.96))
    g.oval((x0 + b * 0.19, 3.85, s * 10.3), (4.18, 2.56, 3.75), "bluegrey", 2.46)
    g.oval((x0 - b * 1.52, 8.97, s * 10.89), (3.59, 3.61, 2.6), "carving", 2.24)
    for step in range(3):
        yy = 6.6 + step * 1.92
        g.sweep(
            [
                foot(-4.24, yy + 0.6, 11.37, 0.48 + step * 0.12),
                foot(-2.1, yy - 0.35, 12.92, 0.78),
                foot(0.63, yy + 0.36, 12.72, 0.62),
                foot(1.57, yy + 1.1, 11.63, 0.30),
            ],
            "bluegrey" if step < 2 else "rock",
            scale=(1.0, 0.86, 0.74),
        )
    for j in range(4):
        dz = (j - 1.50) * 1.69
        toe = x0 + b * (2.48 - 0.11 * dz * dz)
        g.oval((toe, 3.15, s * (10.5 + dz)), (2.19, 1.67, 0.95), "bluegrey", 2.35)
        g.sweep(
            [
                (toe + 0.78 * b, 3.42, s * (10.55 + dz), 0.84),
                (toe + 1.99 * b, 3.05, s * (10.51 + dz * 1.08), 0.77),
                (toe + 3.04 * b, 2.33, s * (10.43 + dz * 1.09), 0.36),
            ],
            "claw",
            scale=(1.0, 1.04, 1.03),
        )


def serpent(g):
    route = [
        (-16, 9.1, -1.4, 3.65),
        (-21.96, 8.55, -2.28, 2.95),
        (-25.32, 11.5, -2.77, 2.22),
        (-24.83, 16.27, -2.85, 2.01),
        (-21.95, 20.18, -2.17, 1.74),
        (-22.22, 24.82, -1.10, 1.56),
        (-20.03, 27.04, -0.58, 1.46),
        (-16.6, 26.94, -0.16, 1.36),
    ]
    g.sweep(route, "teal")
    g.sweep(
        [(x + r * 0.68, y - r * 0.2, z + r * 0.55, r * 0.41) for x, y, z, r in route], "green", scale=(0.71, 1.0, 1)
    )
    for sign in (-1, 1):
        g.sweep(
            [(x + 0.54 * r, y - r * 0.11, z + sign * 0.922 * r, max(0.215, r * 0.154)) for x, y, z, r in route[:-1]],
            "brass",
        )
    g.oval((-16.9, 26.31, 0.15), (3.03, 1.69, 1.64), "petrol", 2.35)
    g.oval((-15.49, 25.91, 0.25), (2.31, 1.19, 1.33), "teal", 2.46)
    for s in (-1, 1):
        g.sweep(
            [
                (-19.8, 27.12, 0.17 + 1.12 * s, 0.39),
                (-17.3, 27.15, 0.2 + s * 1.32, 0.59),
                (-15.61, 26.97, 0.21 + s * 1.03, 0.26),
            ],
            "verdigris",
        )
        g.oval((-16.42, 26.58, 0.19 + 1.37 * s), (0.65, 0.43, 0.31), "recess", 2.3)
        g.oval((-16.27, 26.6, 0.20 + 1.56 * s), (0.46, 0.26, 0.21), "honey", 2.6)
        g.sweep(
            [
                (-16.3, 27.1, 0.25 + s * 1.21, 0.41),
                (-17.8, 27.8, 0.18 + s * 1.32, 0.56),
                (-19.54, 28.44, 0.14 + s * 1.52, 0.38),
                (-20.09, 29.18, 0.1 + s * 1.78, 0.18),
            ],
            "verdigris",
        )
    g.sweep(
        [(-16.82, 25.29, 0.28, 0.62), (-14.96, 25.12, 0.35, 0.59), (-13.74, 25.24, 0.39, 0.25)],
        "brass",
        scale=(1, 0.61, 1.72),
    )


def dome(g):
    a, x, y, z = g.block(-23.25, 8, -13.25, 14.5, 26.5, 13.25)
    cx = x + 4.4
    rho = radial(cx / 17.85, z / 12.7, 2.28)
    angle = np.arctan2(z / 12.7, cx / 17.85)
    ripple = np.cos(angle * 14.0)
    rim = 10.45 + 0.64 * rho + 0.18 * ripple - 0.59 * np.cos(angle * 2.0)
    arch = profile(
        rho, [(0, 12.26), (0.21, 11.91), (0.5, 10.55), (0.75, 7.85), (0.88, 5.1), (0.965, 2.57), (1.021, 0.71)]
    )
    # 将六角沟槽刻进同一层连续拱壳，积雪停在甲面上。
    u = (cx * 0.86 + 0.16 * np.sin(z * 0.48)) * (1.0 + rho**3 * 0.36)
    v = z * 1.12 * (1.0 + rho**3 * 0.32)
    sep = 6.65

    def metric(xx, zz):
        xx = abs((xx + sep * 0.5) % sep - sep * 0.5)
        zz = abs((zz + sep * 0.8660254) % (sep * 1.73205) - sep * 0.8660254)
        return np.maximum(xx, 0.5 * xx + 0.8660254 * zz)

    distance = np.minimum(metric(u, v), metric(u + sep * 0.5, v + sep * 0.8660254))
    groove = sep * 0.5 - distance
    upper = rim + arch + 0.17 * np.sin(cx * 0.5) * np.cos(z * 0.56)
    carapace = upper + 0.41 * np.clip(groove - 0.39, 0, 1) - 0.46 * np.clip((0.36 - groove) / 0.33, 0, 1)
    s = (rho < 1.015) & (y >= rim - 0.26) & (y <= carapace)
    paint(a, s, "carving")
    paint(a, s & (groove > 0.19) & (y > upper - 0.76), "rock")
    paint(a, s & (groove > 0.54) & (y > upper - 1.3), "bluegrey")
    paint(a, s & (groove > 1.02) & (y > upper - 0.66), "carving")
    paint(a, s & (groove < 0.175) & (y > upper - 1.0), "low")
    # 甲缘翻出口沿，薄雪顺着甲缘的起伏退入根部。
    e = rho + 0.004 * ripple
    paint(a, (e < 1.04) & (e > 0.67) & (y > rim - 0.53) & (y < rim + 1.38), "slab")
    paint(a, band(e, 0.965, 1.047) & band(y - rim, -0.28, 0.98), "bluegrey")
    paint(a, band(e, 0.935, 1.052) & band(y - rim, 0.12, 0.48), "brass")
    paint(a, band(e, 0.907, 1.04) & band(y - rim, 1.05, 1.57), "slab")
    drift = waves(x * 0.42, 0, z * 0.47) * 0.55 + 0.27 * np.sin(0.68 * z + 0.16 * x) + waves(x, 0, z) * 0.13
    cover = (0.88 - rho) * 2.11 + drift + 0.34 * groove - 0.7
    cap = (
        (cover > 0.05)
        & (rho < 0.94)
        & (groove > 0.48)
        & (y >= carapace - 0.31)
        & (y <= carapace + np.clip(cover, 0.05, 1.13))
    )
    paint(a, cap, "neve")
    paint(a, cap & (y > carapace + 0.17), "snow")
    # 背甲上收成炉颈，下部与侧面火门共用炉体。
    b, X, Y, Z = g.block(-11.7, 4.5, -6.7, 3, 27.4, 6.7)
    d = radial((X + 4.3) / 1.14, Z, 2.68)
    r = profile(
        Y, [(18.8, 6.37), (22, 5.64), (23.42, 4.87), (24.48, 4.19), (25.13, 4.51), (25.8, 4.55), (26.07, 4.14)]
    )
    hood = (d <= r) & band(Y, 19.7, 26.0)
    paint(b, hood, "carving")
    paint(b, hood & band(Y, 23.8, 24.32), "brass")
    paint(b, hood & band(Y, 24.33, 24.9), "teal")
    paint(b, hood & band(Y, 24.9, 25.65), "bronze")
    paint(b, hood & (Y > 25.65), "brass")
    paint(b, hood & (Y > 25.6) & (d < 3.87), "gold")
    paint(b, (d < 3.32) & band(Y, 15.45, 25.97), "throat")
    paint(b, (d < 3.37) & (Y >= 19.3), "air")
    paint(b, (d < 3.15) & band(Y, 21.8, 23.42 + waves(X, 0, Z) * 0.52), "ember")
    paint(b, (d < 2.89) & band(Y, 21.8, 23.61 + waves(X, 0, Z) * 0.46), "hot")
    paint(b, (d < 2.36) & band(Y, 21.8, 23.69 + waves(X, 0, Z) * 0.46), "honey")
    # 圈内炭床与壁相接。
    paint(b, (d < 3.5) & band(Y, 18.75, 21.97), "coal")


def hearth(g):
    # 炉门直接凿在腹甲内，外沿与顶甲一体。
    a, x, y, z = g.block(-11.3, 1.3, 2.66, 2.75, 12.92, 13.25)
    dx = x + 4.25
    arch = np.hypot(dx, np.maximum(y - 5.2, 0))
    front = 10.9 + 0.87 * np.clip((y - 3) / 7, 0, 1) - 0.066 * dx**2
    base = (arch < 6.55) & (z > 5) & (z < front) & (y > 1.98)
    paint(a, base, "slab")
    paint(a, base & (arch < 4.37) & (z > front - 0.87), "bronze")
    paint(a, base & (arch < 3.96) & (z > front - 0.88), "gold")
    paint(a, base & (arch < 3.67) & (z > front - 1.11), "shadow")
    opening = (arch < 3.12) & (y > 2.58) & (z > 6.33)
    paint(a, opening, "air")
    paint(a, opening & (z < 7.66), "coal")
    for mat, h, w in [("ember", 4.87, 1.33), ("hot", 4.27, 1.0), ("warm", 3.80, 0.53)]:
        paint(a, opening & (z < 8.49) & (y < h + w * waves(x * 0.85, 0, z)), mat)
    for sx in (-2.05, -0.73, 0.73, 2.05):
        paint(a, opening & (abs(dx - sx) < 0.19) & (abs(z - front + 0.79) < 0.18), "bronze")
    for side in (-1, 1):
        g.sweep(
            [
                (-4.25 + side * 3.93, 2.55, 9.99, 0.66),
                (-4.25 + side * 4.53, 5.11, 9.58, 0.84),
                (-4.25 + side * 3.66, 8.56, 10.12, 0.92),
                (-4.25 + side * 2.4, 10.48, 10.47, 0.89),
                (-4.25 + side * 0.34, 11.83, 10.96, 0.74),
            ],
            "bluegrey",
        )
    g.box((-4.25, 2.35, 11.24), (8.32, 0.68, 2.28), "pewter", 0.18)


def dragon(g):
    # 向前拱起的脖颈和上扬的头颅。额骨、颊骨、上唇分层切出眼窝。
    g.sweep(
        [(5.6, 10.35, 0, 5.48), (10.4, 10.4, 0, 5.12), (14.1, 11.28, 0, 4.49), (17.48, 13.38, 0, 4.28)],
        "slab",
        scale=(1, 1, 1.17),
    )
    g.oval((18.53, 14.29, 0), (6.29, 5.42, 5.34), "bluegrey", 2.28)
    g.oval((21.3, 12.43, 0), (4.96, 3.05, 4.28), "carving", 2.27)
    g.oval((23.89, 14.46, 0), (3.51, 2.31, 3.62), "rock", 2.65)
    g.oval((20.59, 15.45, 0), (4.29, 2.77, 3.6), "bluegrey", 2.6)
    g.oval((22.73, 11.04, 0), (4.01, 1.97, 3.77), "bluegrey", 2.56)
    g.oval((22.66, 12.49, 0), (4.12, 0.46, 4.33), "recess", 2.3)
    g.oval((23.11, 13.64, 0), (4.26, 1.06, 4.09), "rock", 2.38)
    g.sweep(
        [
            (16.6, 19.25, 0, 1.08),
            (19.5, 19.53, 0, 1.03),
            (21.58, 18.64, 0, 0.92),
            (23.24, 17.13, 0, 0.57),
            (25.28, 16.62, 0, 0.27),
        ],
        "cloudstone",
        scale=(1, 0.62, 1.4),
    )
    for s in (-1, 1):
        g.oval((16.12, 13.34, 3.81 * s), (3.42, 3.79, 1.64), "carving", 2.5)
        g.oval((19.85, 15.49, s * 4.65), (2.41, 1.43, 0.93), "carving", 2.27)
        g.oval((20.06, 15.65, s * 5.053), (1.69, 1.01, 0.70), "recess", 2.31)
        g.oval((20.37, 15.69, s * 5.46), (1.03, 0.65, 0.41), "honey", 2.17)
        g.oval((20.75, 15.73, s * 5.79), (0.26, 0.53, 0.18), "mask")
        g.sweep(
            [(21.93, 15.96, s * 4.55, 0.38), (20.51, 16.08, s * 5.49, 0.3), (19.09, 16.67, s * 5.24, 0.26)], "carving"
        )
        g.sweep(
            [
                (22.68, 16.02, s * 3.69, 0.53),
                (20.37, 16.79, s * 5.04, 0.83),
                (18.13, 17.77, s * 4.97, 0.97),
                (15.89, 18.51, s * 4.56, 0.89),
                (13.12, 19.01, s * 4.77, 0.31),
            ],
            "bluegrey",
            scale=(1, 1, 0.95),
        )
        g.sweep(
            [
                (22.99, 16.62, s * 3.27, 0.42),
                (21.67, 17.02, s * 4.66, 0.35),
                (19.15, 18.28, s * 4.84, 0.44),
                (16.2, 18.99, s * 4.76, 0.48),
                (13.3, 19.27, s * 4.84, 0.19),
            ],
            "cloudstone",
        )
        # 角根并入头骨，向后卷过肩甲。
        horn = [
            (17.92, 17.38, s * 2.86, 1.98),
            (15.72, 19.73, s * 3.33, 1.73),
            (12.68, 20.48, s * 4.1, 1.12),
            (10.16, 21.71, s * 4.72, 0.75),
            (8.81, 23.25, s * 5.15, 0.26),
        ]
        g.sweep(horn, "carving")
        g.sweep([(x, y + 0.69 * r, z + 0.39 * s * r, max(0.21, 0.39 * r)) for x, y, z, r in horn], "cloudstone")
        g.sweep(
            [(13.48, 20.25, s * 3.94, 1.0), (13.39, 21.82, s * 4.19, 0.66), (12.61, 23.25, s * 4.52, 0.25)],
            "bluegrey",
        )
        g.sweep([(14.3, 20.12, s * 3.66, 1.52), (13.66, 20.34, s * 3.84, 1.47)], "brass", scale=(0.42, 1, 1))
        for j in range(3):
            g.sweep(
                [
                    (18.8 - 0.3 * j, 14.06 - 1.31 * j, s * 4.61, 0.59),
                    (16.93 - 0.61 * j, 14.71 - 1.52 * j, s * 5.38, 0.85),
                    (14.9 - 0.85 * j, 15.18 - 1.73 * j, s * 5.51, 0.71),
                    (12.71 - 0.65 * j, 16.76 - 1.85 * j, s * 5.84, 0.22),
                ],
                "bluegrey",
                scale=(1, 1, 0.84),
            )
        g.sweep(
            [
                (20.18, 13.26, 4.1 * s, 0.42),
                (18.18, 12.38, 4.95 * s, 0.46),
                (15.42, 10.21, 5.27 * s, 0.45),
                (13.95, 10.2, 5.22 * s, 0.27),
            ],
            "brass",
        )
        g.sweep(
            [(24.12, 13.27, 3.75 * s, 0.53), (23.47, 12.06, 4.27 * s, 0.43), (22.25, 10.7, 4.17 * s, 0.17)], "claw"
        )
        g.oval((25.51, 15.78, 2.31 * s), (1.54, 0.99, 1.01), "bluegrey", 2.44)
        g.oval((26.7, 16.15, 2.48 * s), (0.45, 0.51, 0.62), "low", 2.4)
        # 两束向后翻的下颌须和鼻端卷纹。
        g.sweep(
            [
                (24.06, 10.66, s * 2.53, 0.84),
                (23.13, 9.15, s * 2.92, 0.72),
                (20.39, 8.09, s * 3.25, 0.49),
                (18.26, 8.7, s * 3.11, 0.26),
            ],
            "cloudstone",
        )
        g.sweep(
            [(16.37, 10.27, s * 4.38, 0.48), (13.36, 8.76, s * 4.59, 0.78), (10.51, 9.53, s * 4.45, 1.34)], "carving"
        )
    # 下颏内缩，正面和侧面都可读出鼻梁的斜面。
    g.sweep(
        [(23.7, 10.0, 0, 1.17), (22.67, 8.42, 0, 1.21), (20.77, 7.29, 0, 0.69), (18.28, 7.8, 0, 0.24)],
        "bluegrey",
        scale=(1, 1, 1.36),
    )
