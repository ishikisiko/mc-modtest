"""镇谷古剑精修：保留原倾角、环首、赤崖和两侧共 82 格拓纹石。"""

from .volume import Field, MAT, paint, profile, band, radial, waves
import numpy as np

STATIONS = ((-12, 7), (12, 7))


def rubbing_stones(cx, cz):
    for x in range(cx - 2, cx + 3):
        for z in range(cz - 2, cz + 3):
            yield x, 2, z
            if abs(x - cx) == 2 or abs(z - cz) == 2:
                yield x, 3, z


def make():
    g = Field("donghuang", 61)
    terrace(g)
    monument(g)
    crown(g)
    g.primary(10.5)
    return g


def terrace(g):
    a, x, y, z = g.block(-18.5, 0, -12.5, 18.5, 3, 12.5)
    edge = np.maximum(radial(x / 18.14, z / 11.66, 6.0), (abs(x) + abs(z) * 1.02) / 25.88)
    # 西边切去两角，避开接上山坡的草方块与回折支路。
    edge = np.maximum(edge, (-x + abs(z)) / 23.15)
    paint(a, (edge < 1.0) & (y < 1.12), "strata")
    paint(a, (edge < 0.974) & (y < 1.62), "loess")
    paint(a, (edge < 0.949) & (y < 2.0), "sandstone")
    paint(a, (edge < 0.88) & (y < 2.01) & (y > 1.6), "loess")
    paint(a, band(edge, 0.91, 0.93) & (y > 1.68) & (y < 2.03), "jasper")
    g.steps(0, 12.43, 2.0, 8.86, "sandstone", 4)
    # 由同一组砂岩层理接向崖心。两侧平面让开拓纹石。
    for cx, cz, rx, rz, h, tilt, phase in [
        (-5.0, -0.9, 8.21, 5.95, 9.76, -0.32, 1.0),
        (-11.34, -2.26, 4.88, 4.41, 6.83, 0.18, 2.0),
        (-1.57, -4.32, 5.68, 4.91, 8.32, -0.16, 3.0),
        (4.84, -0.61, 5.88, 4.13, 8.84, 0.30, 4.0),
        (9.63, -1.44, 4.97, 3.78, 5.92, 0.15, 2.0),
        (1.12, 2.67, 5.02, 3.57, 5.09, 0.25, 3.0),
        (-6.11, 3.96, 3.76, 3.23, 4.02, 0.21, 3.0),
        (-10.16, -6.46, 4.59, 3.29, 4.2, 0.26, 4.0),
        (7.94, -5.45, 5.59, 3.17, 4.09, 0.21, 2.0),
    ]:
        v, X, Y, Z = g.block(cx - rx - 1.7, 1.36, cz - rz - 1.4, cx + rx + 1.7, h + 1.17, cz + rz + 1.4)
        height = (Y - 1.6) / (h - 1.6)
        u = X - cx - (Y - 2.0) * tilt
        d = Z - cz
        r = radial(u / rx, d / rz, 3.08)
        ff = 0.057 * waves(X * 0.68, 0, Z * 0.54) + 0.022 * waves(X * 1.82, Y * 0.44, Z * 1.81)
        scale = 1.04 - 0.31 * height - 0.33 * np.maximum(height - 0.53, 0) + 0.055 * np.sin(Y * 2.17 + phase)
        top = h + 0.39 * waves(X * 0.77, 0, Z * 0.45) + 0.19 * waves(X, 0, Z)
        fog = np.sin(Y * 2.15 + 0.33 * np.cos(Z * 0.56) + 0.31 * X + phase * 0.36)
        stone = (r + ff < scale) & (Y <= top) & (Y >= 1.37)
        stone &= ~((abs(X) > 8.48) & (Z > 4.5))
        paint(v, stone, "redrock")
        paint(v, stone & (fog > 0.32), "loess")
        paint(v, stone & (fog < -0.72), "strata")
        paint(v, stone & (Y > top - 0.28), "sandstone")
    # 旧交互石的位置和归属保持不动，补上从基脚延至石面的云头嵌边。
    for side in (-1, 1):
        g.sweep(
            [
                (side * 10.41, 2.05, 6.14, 0.73),
                (side * 8.05, 2.08, 4.72, 0.64),
                (side * 7.38, 2.08, 2.68, 0.52),
                (side * 4.35, 2.08, 1.42, 0.43),
            ],
            "bronze",
            scale=(1, 0.56, 1),
        )
        g.sweep(
            [
                (side * 10.41, 2.39, 6.14, 0.21),
                (side * 8.05, 2.31, 4.72, 0.19),
                (side * 7.38, 2.31, 2.68, 0.18),
                (side * 4.35, 2.31, 1.42, 0.16),
            ],
            "gold",
        )
    for cx, cz in STATIONS:
        for bx, by, bz in rubbing_stones(cx, cz):
            g.box((bx, by + 0.5, bz), (1, 1, 1), "carving")
        v, X, Y, Z = g.block(cx - 2.5, 2.0, cz - 2.5, cx + 2.5, 4.0, cz + 2.5)
        r = radial(X - cx, Z - cz, 2.72)
        solid = v == MAT["carving"]
        paint(v, solid & band(Y, 2.22, 2.51), "bronze")
        paint(v, solid & band(Y, 3.52, 3.74), "brass")
        paint(v, solid & band(r, 1.52, 1.86) & (Y > 3.74), "gold")
        paint(v, solid & (r < 1.34) & (Y > 3.69), "teal")
        paint(v, solid & (abs(X - cx) + abs(Z - cz) < 1.06) & (Y > 3.73), "jade")
        paint(v, solid & (abs(X - cx) + abs(Z - cz) < 0.49) & (Y > 3.73), "pale")


def monument(g):
    a, x, y, z = g.block(-10.0, 3.0, -3.27, 8.0, 42.1, 3.27)
    centre = -4.0 + (y - 5.5) * 0.155
    u = x - centre
    w = profile(y, [(3, 2.14), (9.3, 4.15), (22.0, 4.68), (34.1, 5.11), (38.8, 5.36), (41.45, 4.89)])
    q = abs(u) / w
    thick = profile(
        q,
        [
            (0.0, 2.86),
            (0.11, 2.81),
            (0.21, 2.21),
            (0.32, 2.17),
            (0.39, 2.32),
            (0.67, 1.94),
            (0.79, 1.64),
            (1.0, 0.35),
        ],
    )
    blade = (abs(z) < thick) & (q <= 1.0) & (y < 41.6)
    paint(a, blade, "steel")
    paint(a, blade & (q < 0.34), "coldsteel")
    paint(a, blade & (q < 0.15), "bladecore")
    paint(a, blade & (q < 0.062), "steelside")
    paint(a, blade & (q > 0.73), "steelside")
    paint(a, blade & (q > 0.82), "silver")
    paint(a, blade & (q > 0.946), "frostedge")
    # 完整的青铜领圈向下包住刃根；两层收尖错开。
    cut = 35.46 + 3.57 * abs(u) / 5.04 + 1.12 * np.cos(1.33 * u)
    lip = (y > cut) & (q < 1.025) & (abs(z) < thick + 0.39) & (y < 41.72)
    paint(a, lip, "bronze")
    paint(a, lip & (y < cut + 0.37), "gold")
    paint(a, lip & (y > cut + 0.72), "teal")
    paint(a, lip & (y > cut + 1.05), "petrol")
    paint(a, lip & (q < 0.11), "brass")


def crown(g):
    a, x, y, z = g.block(-14.12, 35.4, -4.47, 17.71, 59.0, 4.47)
    u = x - 1.94
    q = abs(u)
    h = profile(q, [(0, 42.65), (3.01, 42.12), (6.23, 41.89), (9.37, 42.74), (12.28, 44.61), (14.47, 46.24)])
    floor = profile(
        q, [(0, 37.78), (3.61, 38.22), (6.29, 38.75), (8.47, 39.37), (11.19, 40.84), (13.63, 43.84), (14.47, 45.94)]
    )
    v = (y - floor) / np.maximum(0.3, h - floor)
    d = profile(q, [(0, 3.06), (3.27, 2.78), (7.62, 2.13), (10.36, 1.88), (12.91, 1.31), (14.55, 0.53)])
    relief = d * np.sqrt(np.clip(1.0 - 0.58 * (v * 2.0 - 1.0) ** 2, 0.12, 1.0))
    shoulder = (q < 14.49) & (v >= 0) & (v < 1.0) & (abs(z) < relief)
    paint(a, shoulder, "bronze")
    paint(a, shoulder & (v > 0.62), "brass")
    paint(a, shoulder & (v > 0.79), "gold")
    paint(a, shoulder & (v < 0.24), "burnish")
    paint(a, shoulder & (v < 0.11), "bright")
    paint(a, shoulder & band(v, 0.33, 0.51), "darkgold")
    # 护手下缘回卷，穿口沿两翼延伸。
    for s in (-1, 1):
        path = [
            (1.94 + s * 11.68, 41.9, 0, 1.0),
            (1.94 + s * 10.37, 39.55, 0, 0.81),
            (1.94 + s * 8.48, 37.46, 0, 0.72),
            (1.94 + s * 6.61, 37.31, 0, 0.63),
            (1.94 + s * 6.12, 38.01, 0, 0.48),
            (1.94 + s * 6.64, 38.35, 0, 0.26),
        ]
        g.sweep(path, "gold", scale=(1, 0.79, 1.38))
        for face in (-1, 1):
            path = [
                (1.94 + s * 2.27, 40.26, face * 2.53, 0.54),
                (1.94 + s * 4.69, 40.76, face * 2.51, 0.53),
                (1.94 + s * 7.25, 40.31, face * 2.03, 0.44),
                (1.94 + s * 9.58, 41.42, face * 1.79, 0.32),
                (1.94 + s * 12.07, 43.31, face * 1.35, 0.23),
                (1.94 + s * 13.63, 44.92, face * 1.03, 0.14),
            ]
            g.sweep(path, "teal")
    # 中央的杏形玉扣和外圈铜錾。
    q0 = radial(u / 3.21, (y - 40.73) / 3.86, 1.55)
    button = (q0 < 1.0) & (abs(z) < 3.30 + 0.78 * (1 - q0))
    paint(a, button, "bronze")
    paint(a, button & (q0 < 0.885), "gold")
    paint(a, button & (q0 < 0.716), "teal")
    paint(a, button & (q0 < 0.58), "jade")
    paint(a, button & (q0 < 0.31), "mint")
    # 绛色缠带有起伏的两股交叠纹；柄首与圆环相扣。
    dx = x - (2.03 + 0.18 * (y - 42.0))
    r = np.hypot(dx, z)
    t = np.arctan2(z, dx)
    grip = profile(y, [(41, 1.89), (43.62, 1.91), (44.65, 1.42), (48.51, 1.28), (51.5, 1.55), (52.57, 1.25)])
    weave = np.sin(t * 2.0 + (y - 43.2) * 4.36) * 0.5 + 0.5
    wrap = (r < grip + 0.19 * weave) & band(y, 42.7, 51.38)
    paint(a, wrap, "silk")
    paint(a, wrap & (weave > 0.63), "redsilk")
    for h0, w0, d0 in [(43.37, 0.8, 2.14), (44.21, 0.34, 1.83), (50.26, 0.4, 1.72), (51.0, 0.68, 1.96)]:
        paint(a, (r < d0) & band(y, h0 - w0 * 0.55, h0 + w0 * 0.55), "bronze")
        paint(a, (r < d0 + 0.05) & band(y, h0 - w0 * 0.23, h0 + w0 * 0.23), "gold")
    rr = np.hypot(x - 4.01, y - 53.98)
    ring = (rr > 1.39) & (rr < 3.12) & (abs(z) < 1.33 - 0.48 * ((rr - 2.26) / 0.88) ** 2)
    paint(a, ring, "bronze")
    paint(a, ring & band(rr, 1.73, 2.75), "gold")
    paint(a, ring & band(rr, 1.98, 2.51), "green")
    paint(a, (r < 1.53) & band(y, 51.17, 51.91), "bronze")
    paint(a, (r < 1.61) & band(y, 51.27, 51.54), "gold")
