"""地火玄鼎。以同一圆胎铸出兽面、流火脊、镂空双耳和外撇三足。"""

import numpy as np
from .volume import Field, paint, profile, folded, radial, waves, band, pi


def make():
    g = Field("moyu", 42)
    rock(g)
    for a in [pi / 3, -pi / 3, pi]:
        foot(g, a)
    vessel(g)
    for side in (-1, 1):
        ear(g, side)
    g.primary(3.25)
    return g


def rock(g):
    a, x, y, z = g.block(-21.5, 0, -16.5, 21.5, 3.25, 16.5)
    edge = radial(x / 20.1, z / 15.6, 2.8)
    t = edge + 0.021 * np.sin(x * 0.71 + z * 0.27) + 0.036 * waves(x * 0.6, 0, z * 0.64)
    h = 1.54 + 0.52 * waves(x * 0.4, 0, z * 0.48) + 0.30 * np.sin(z * 0.5)
    h = np.clip(h, 1.03, 2.33)
    theta = np.arctan2(x, z)
    d = np.hypot(x, z)
    valley = abs(folded(theta - pi, 3)) * d + 0.34 * waves(x * 0.82, 0, z * 0.80)
    paint(a, (t < 1.0) & (y < h + 0.39), "darkrock")
    paint(a, (t < 0.97) & (y < h + 0.39) & (y > h - 0.24), "volcanic")
    paint(a, (t < 0.92) & (y < 1.8), "shale")
    paint(a, (d < 12.84) & (y < 2.06), "darkrock")
    trench = ((valley < 1.0) | (abs(d - 6.8 + 0.33 * waves(x * 0.6, 0, z * 0.6)) < 0.64)) & (t < 0.92)
    paint(a, trench & (y > 1.51), "air")
    paint(a, trench & band(y, 1.11, 1.54), "coal")
    paint(a, trench & band(y, 1.32, 1.61) & ((valley < 0.48) | (abs(d - 6.8) < 0.36)), "ember")
    # 前庭留一处接近鼎身的低台。
    g.box((0, 0.88, 11.29), (10.5, 1.77, 6.57), "volcanic", 0.53)
    g.steps(0, 16.47, 1.75, 9.6, "shale", 4)


def foot(g, angle):
    sn, cs = np.sin(angle), np.cos(angle)

    def p(r, y, b, s):
        return (r * sn + b * cs, y, r * cs - b * sn, s)

    # 三条鼎足在腹底内合拢，根部很宽，足端向外踏在地裂上。
    axis = [
        p(8.55, 14.0, 0, 4.96),
        p(10.27, 11.28, 0, 3.69),
        p(11.19, 7.33, 0, 2.36),
        p(12.35, 4.32, 0, 2.33),
        p(12.92, 3.51, 0, 2.45),
    ]
    g.sweep(axis, "cast")
    g.oval(p(12.38, 4.0, 0, 2)[:3], (2.61, 1.66, 2.66), "bronze", 2.49)
    for s in (-1, 0, 1):
        g.sweep(
            [
                p(12.0, 3.77, s * 1.24, 1.51),
                p(13.32, 3.09, s * 1.52, 1.44),
                p(14.85 - abs(s) * 0.46, 2.30, s * 1.89, 1.04),
            ],
            "forge",
        )
        g.sweep(
            [
                p(14.22, 3.31, s * 1.69, 0.74),
                p(15.34 - 0.56 * abs(s), 2.52, s * 1.86, 0.68),
                p(15.65 - 0.56 * abs(s), 2.05, s * 1.91, 0.31),
            ],
            "bronze",
        )
    g.sweep(
        [p(12.67, 13.2, 0, 1.31), p(13.15, 11.25, 0, 1.35), p(13.24, 8.6, 0, 0.91), p(13.94, 5.26, 0, 0.72)], "bronze"
    )
    g.sweep(
        [p(14.05, 12.11, 0, 0.61), p(13.96, 9.84, 0, 0.47), p(14.03, 7.61, 0, 0.31), p(14.48, 5.76, 0, 0.21)], "ember"
    )
    for s in (-1, 1):
        g.sweep(
            [
                p(11.31, 12.18, s * 3.13, 0.82),
                p(12.56, 10.36, s * 2.62, 0.63),
                p(12.87, 7.35, s * 1.65, 0.54),
                p(13.54, 5.95, s * 0.51, 0.33),
            ],
            "rim",
        )


def vessel(g):
    a, x, y, z = g.block(-16.5, 8.5, -16.5, 16.5, 27.75, 16.5)
    r = np.hypot(x, z)
    theta = np.arctan2(x, z)
    # 胎体、束颈、盘口连续回转。内腔有收弧，俯看能见到完整内唇。
    outer = profile(
        y,
        [
            (8.5, 3.9),
            (9.48, 8.58),
            (11.18, 11.42),
            (14.25, 13.47),
            (17.89, 14.23),
            (20.56, 13.94),
            (21.76, 13.72),
            (22.46, 13.19),
            (23.22, 12.98),
            (24.07, 13.23),
            (24.55, 14.44),
            (25.44, 15.13),
            (26.18, 15.26),
            (26.71, 14.77),
            (27.0, 14.4),
        ],
    )
    inner = profile(
        y,
        [
            (10.83, 1.12),
            (11.48, 6.12),
            (14.39, 10.33),
            (17.78, 11.42),
            (20.16, 11.65),
            (23.5, 11.34),
            (24.81, 11.80),
            (26.39, 12.46),
            (27.0, 12.63),
        ],
    )
    shell = (r <= outer) & ((y < 10.85) | (r >= inner)) & (y < 27.0)
    paint(a, (r < inner) & (y >= 10.85), "air")
    paint(a, shell, "forge")
    paint(a, shell & (r < inner + 0.66) & (y >= 11.0), "firecast")
    for lo, hi, mat in [
        (9.8, 10.61, "bronze"),
        (11.04, 11.45, "burnish"),
        (11.45, 12.11, "blackened"),
        (12.18, 12.43, "rust"),
        (20.9, 21.32, "bronze"),
        (21.32, 21.64, "burnish"),
        (21.64, 23.77, "char"),
        (23.83, 24.46, "bronze"),
        (24.55, 25.21, "firecast"),
        (25.18, 26.56, "bronze"),
        (26.43, 27.07, "relief"),
    ]:
        paint(a, shell & band(y, lo, hi), mat)
    paint(a, shell & band(y, 25.56, 25.96) & (r > 14), "gold")
    paint(a, shell & band(y, 24.64, 24.94) & (r > 13.51), "ember")
    paint(a, shell & (r < inner + 0.48) & band(y, 15.81, 23.86), "clinker")
    paint(a, shell & band(r, 13.1, 13.62) & (y > 26.74), "cast")
    paint(a, shell & band(r, 13.65, 14.16) & (y > 26.74), "gold")
    # 束颈窃曲纹随角度绕一周。
    zig = abs(folded(theta, 24)) * 7.64
    levels = abs((y - 22.66) - 0.41 * np.where(zig < 0.5, -1.0, 1.0))
    keyline = (levels < 0.17) | ((abs(zig - 0.5) < 0.117) & (abs(y - 22.66) < 0.54))
    paint(a, keyline & (r > outer - 0.19) & (r < outer + 0.23) & band(y, 21.83, 23.54), "relief")

    # 三面兽纹通过弧长参数投到鼎胎，鼻梁、目窝和卷角都在本体上起伏。
    u = abs(folded(theta, 3)) * 13.84
    plinth = (y >= 11.28) & (y < 21.58)

    def cast(mask, amount, material):
        paint(a, plinth & mask & (r >= outer - 0.74) & (r <= outer + amount), material)

    brow = profile(
        u,
        [
            (0, 18.23),
            (1.11, 18.72),
            (3.41, 19.77),
            (6.19, 20.22),
            (8.64, 19.73),
            (10.19, 18.44),
            (10.65, 17.16),
            (11.13, 16.9),
            (14, 16.42),
        ],
    )
    lower = profile(
        u,
        [
            (0, 12.97),
            (2.32, 13.93),
            (4.57, 14.14),
            (6.41, 14.77),
            (8.38, 16.22),
            (9.51, 16.65),
            (10.79, 15.04),
            (12, 13.5),
            (14, 12.8),
        ],
    )
    cast((u < 11.04) & band(y, lower - 0.5, brow + 0.55), 0.31, "blackened")
    cast((u < 10.0) & band(y, lower, brow), 0.36, "char")
    # 颧骨向外翻出，火纹收在其下。
    cast((u < 9.76) & (abs(y - lower) < 0.59), 0.76, "bronze")
    cast((u < 9.24) & (abs(y - lower) < 0.155), 0.82, "relief")
    ring = np.hypot(u - 9.65, (y - 17.71) * 1.09)
    cast(ring < 2.57, 0.63, "bronze")
    cast(ring < 1.77, 0.73, "cast")
    cast(ring < 1.09, 0.85, "relief")
    cast(ring < 0.49, 0.91, "char")
    cast((u < 10.92) & (abs(y - brow) < 0.78), 0.98, "bronze")
    cast((u < 10.06) & (abs(y - brow + 0.15) < 0.27), 1.14, "gold")
    lid = 16.54 + (u - 4.41) * 0.34
    eye = (abs(u - 4.57) / 3.22) ** 1.62 + ((y - lid) / 1.13) ** 2
    cast(eye < 1.85, 0.64, "firecast")
    cast(eye < 1.35, 0.72, "hollow")
    cast(eye < 0.84, 0.79, "ember")
    cast(eye < 0.41, 0.86, "hot")
    cast(eye < 0.17, 0.90, "warm")
    cast((u < 1.36) & band(y, 12.0, 20.93), 1.20, "bronze")
    cast((u < 0.52) & band(y, 11.77, 20.93), 1.64, "relief")
    cast((u < 0.79) & band(y, 18.0, 20.71), 1.79, "burnish")
    cast((u < 0.95) & band(y, 13.0, 13.75), 1.47, "firecast")
    for i in range(3):
        cast((u < 1.45) & band(y, 14.32 + 1.39 * i, 14.73 + 1.39 * i), 1.70, "gold")
    # 三处扉棱沿鼎足上行，转角处合成铸脊。
    rib = 14.49 - u
    cast(rib < 1.36, 0.71, "rim")
    cast(rib < 0.74, 1.33, "bronze")
    cast((rib < 0.44) & (y % 2.4 < 1.74), 1.69, "relief")
    # 来自底部的一整床地火，不做漂浮粒子。
    bed = (r < inner + 0.12) & band(y, 11.04, 15.67 + 0.44 * waves(x * 0.69, 0, z * 0.54))
    paint(a, bed, "coal")
    veins = waves(x * 1.28, 0, z * 1.28) + 0.27 * np.cos(0.71 * x + 1.83 * z) + 0.15 * waves(x * 3.0, 0, z * 3.0)
    paint(a, bed & (veins < 0.49), "ember")
    paint(a, bed & (veins < 0.04), "hot")
    paint(a, bed & (veins < -0.44), "fire")
    paint(a, bed & (veins < -0.96), "warm")


def ear(g, s):
    # 足端张开包进宽口，耳孔向上反挑，内外两棱共用一片器壁。
    a, x, y, z = g.block(-21.25, 21.4, -3.65, 21.25, 40.75, 3.65)
    u = x * s
    w = abs(z)
    outer = profile(
        y,
        [
            (21.4, 13.62),
            (23.94, 15.21),
            (27.82, 16.84),
            (31.82, 18.15),
            (34.62, 19.82),
            (36.70, 20.07),
            (38.84, 19.63),
            (39.19, 19.31),
        ],
    )
    inner = profile(
        y,
        [
            (21.4, 11.46),
            (24.73, 11.35),
            (26.7, 9.1),
            (28.23, 8.83),
            (31.44, 9.12),
            (34.96, 10.06),
            (35.71, 11.26),
            (37.41, 16.77),
            (39.12, 19.14),
        ],
    )
    lower = profile(
        u, [(8, 25.85), (10, 25.74), (12.26, 25.33), (13.41, 21.54), (14.32, 22.28), (16.25, 25.65), (20.0, 33.68)]
    )
    high = profile(
        u,
        [
            (8.7, 33.43),
            (10.02, 34.41),
            (12.55, 35.20),
            (15.44, 36.02),
            (17.74, 36.82),
            (19.58, 39.04),
            (20.11, 39.41),
        ],
    )
    vx = profile(y, [(26.12, 11.78), (27, 11.45), (28.93, 11.37), (31.57, 11.56), (32.83, 12.15), (35.17, 13.44)])
    wx = profile(y, [(26.14, 12.26), (27.78, 13.85), (31.34, 15.10), (33.09, 15.72), (34.11, 15.54)])
    top = 32.23 + 0.28 * (u - 12.88)
    hole = (u > vx) & (u < wx) & (y > 26.21) & (y < top)
    depth = profile(y, [(21.76, 3.3), (26.54, 2.44), (32, 1.58), (36.53, 1.39), (39.48, 0.39)])
    edge = np.minimum(np.minimum(u - inner, outer - u), high - y)
    shape = (
        (u > inner)
        & (u < outer)
        & (y > lower)
        & (y < high)
        & (~hole)
        & (w < depth - 0.37 * np.clip(1.0 - edge, 0, 1))
    )
    paint(a, shape, "forge")
    paint(a, shape & ((edge < 0.79) | (w < 0.43)), "bronze")
    paint(a, shape & (edge < 0.37), "relief")
    # 贴内孔的火线是胎面嵌槽，绕过整只耳而不脱开。
    innerhole = (u > vx - 0.46) & (u < wx + 0.46) & (y > 25.92) & (y < top + 0.52)
    paint(a, shape & innerhole, "burnish")
    paint(a, shape & innerhole & (w > depth - 0.42), "gold")
    for side in (-1, 1):
        g.sweep(
            [
                (s * 13.34, 24.23, side * 2.22, 0.74),
                (s * 14.73, 26.42, side * 2.14, 0.65),
                (s * 16.39, 30.17, side * 1.74, 0.52),
                (s * 17.8, 34.22, side * 1.44, 0.44),
                (s * 19.53, 37.16, side * 1.14, 0.21),
            ],
            "bronze",
        )
