"""天枢浑仪。两条承臂在下方合拢，子午圈、地平圈与共轴游圈在真实轴头处连接。"""

import numpy as np
from .volume import Field, paint, profile, folded, band, radial

CENTER = np.array([0.0, 23.7, 0.0])
P = np.array([0.51449576, 0.85749293, 0.0], np.float32)
U = np.array([P[1], -P[0], 0], np.float32)
Z = np.array([0.0, 0.0, 1.0], np.float32)
X = np.array([1.0, 0.0, 0.0], np.float32)


def make():
    g = Field("zhongzhou", 46)
    terrace(g)
    yoke(g)
    # 所有环以同一中心定位，用扁带断面形成能承载刻度的面。
    ring(g, X, np.array([0, 1.0, 0]), 17.47, 1.05, 1.33, "bronze", "gold", 72)
    ring(g, X, Z, 16.63, 1.02, 1.06, "teal", "brass", 64)
    for tilt, r, b, w, metal, edge, n in [
        (-55, 13.37, 0.695, 1.11, "bronze", "gold", 48),
        (37, 10.41, 0.54, 0.83, "metalblue", "gold", 36),
    ]:
        a = np.deg2rad(tilt)
        ring(g, P, np.cos(a) * U + np.sin(a) * Z, r, b, w, metal, edge, n)
    axles(g)
    sphere(g)
    g.primary(4.5)
    return g


def terrace(g):
    # 上湖水下的四个支墩中心在 (±14,±14)，台板底面完整覆盖四个 5×5 墩顶。
    a, x, y, z = g.block(-21.5, 0, -17.8, 21.5, 4.0, 17.8)
    r = radial(x / 21.40, z / 17.72, 10.0)
    edge = np.maximum(r, (abs(x) + abs(z)) / 33.49)
    paint(a, (edge < 1.0) & (y < 0.84), "slab")
    paint(a, (edge < 0.986) & (y < 1.20), "agate")
    paint(a, (edge < 0.934) & (y < 1.92), "bluegrey")
    paint(a, (edge < 0.918) & (y < 2.27), "marbled")
    paint(a, (edge < 0.84) & (y < 2.51), "agate")
    radius = np.hypot(x, z)
    paint(a, (radius <= 11.55) & band(y, 2.08, 2.51), "teal")
    paint(a, (radius <= 11.12) & band(y, 2.13, 2.71), "brass")
    paint(a, (radius <= 10.7) & band(y, 2.12, 2.86), "indigo")
    paint(a, (radius <= 10.17) & band(y, 2.09, 2.58), "still")
    paint(a, (radius <= 10.17) & (y > 2.60), "air")
    paint(a, (radius <= 8.09) & band(y, 2.53, 2.78), "azure")
    paint(a, (radius <= 7.81) & (radius > 7.58) & band(y, 2.62, 2.91), "brass")
    # 湖面没有南桥。南端收成与石台齐平的观测位，登台口只在西桥一侧。
    g.box((0, 1.31, 14.17), (8.76, 2.61, 4.64), "marbled", 0.52)
    g.disk(2.51, 2.89, 3.72, 1.85, "brass", 2.42, 0, 13.92)
    g.disk(2.86, 3.02, 3.34, 1.54, "teal", 2.3, 0, 13.92)
    g.disk(3.01, 3.35, 1.76, 0.97, "gold", 2.2, 0, 13.92)
    g.disk(3.26, 3.43, 1.35, 0.73, "heaven", 2.2, 0, 13.92)
    # 西桥至观星台的最后两级与护沿相接。
    paint(a, (x < -19.5) & band(z, 6.49, 9.51), "air")
    g.box((-20.48, 1.0, 8.0), (2.03, 2.0, 3.0), "agate")
    g.box((-22.0, 0.75, 8.0), (1.0, 1.50, 3.0), "marbled")
    # 四支墩成对接入左右承臂，保留中央观测位。
    for s in (-1, 1):
        for t in (-1, 1):
            g.box((s * 12.66, 2.60, t * 5.54), (6.28, 1.74, 6.05), "marbled", 0.56)
            g.box((s * 12.66, 3.41, t * 5.54), (5.43, 0.74, 5.16), "brass", 0.22)
            g.box((s * 12.66, 3.97, t * 5.54), (5.13, 0.77, 4.81), "green", 0.26)


def yoke(g):
    # 叉座的下缘延作一道上弦月。下方开口让水台从正面可见。
    a, x, y, z = g.block(-20.9, 2.4, -5.5, 20.9, 25.45, 5.5)
    u = abs(x)
    r = np.hypot(x, y - CENTER[1])
    center = profile(
        u, [(0, 3.83), (7.1, 4.42), (10.32, 5.76), (14.77, 8.76), (17.47, 13.07), (19.48, 18.9), (20.66, 22.2)]
    )
    inside = profile(u, [(0, 6.23), (5.12, 6.53), (11, 9.08), (15.4, 13.77), (17.23, 18.99), (17.64, 23.8)])
    shape = (y > center) & (y < inside) & (u < 20.05) & (abs(z) < 2.65 - 0.036 * u)
    paint(a, shape, "petrol")
    paint(a, shape & (y < center + 0.54), "bronze")
    paint(a, shape & (y > inside - 0.38), "brass")
    paint(a, shape & (r > 19.2) & (r < 19.67), "gold")
    for s in (-1, 1):
        for t in (-1, 1):
            leg = [
                (s * 12.52, 3.49, t * 5.34, 2.08),
                (s * 13.66, 6.08, t * 5.42, 1.96),
                (s * 15.83, 8.95, t * 4.63, 1.73),
                (s * 17.49, 13.61, t * 2.9, 1.43),
                (s * 18.22, 18.58, t * 1.4, 1.27),
                (s * 18.26, 23.13, t * 0.66, 1.62),
            ]
            g.sweep(leg, "teal", scale=(1.16, 1, 1.02))
            g.sweep([(x + 0.59 * s * w, y, z + 0.71 * t * w, w * 0.244) for x, y, z, w in leg], "gold")
            g.sweep(
                [
                    (s * 17.42, 13.82, t * 3.16, 1.14),
                    (s * 15.86, 11.62, t * 4.06, 0.99),
                    (s * 13.46, 9.76, t * 4.92, 0.83),
                    (s * 10.86, 9.72, t * 5.15, 0.76),
                    (s * 9.48, 11.11, t * 5.32, 0.65),
                    (s * 10.18, 12.34, t * 5.04, 0.48),
                    (s * 11.38, 12.21, t * 4.84, 0.25),
                ],
                "brass",
            )
            g.sweep(
                [
                    (s * 12.28, 4.26, t * 5.62, 1.01),
                    (s * 10.1, 5.49, t * 5.22, 0.90),
                    (s * 7.46, 5.55, t * 4.26, 0.74),
                    (s * 5.92, 4.91, t * 3.06, 0.49),
                    (s * 5.35, 4.41, t * 1.78, 0.27),
                ],
                "green",
            )
    g.disk(2.52, 4.46, 5.3, 3.46, "bronze")
    g.disk(3.07, 4.02, 5.49, 3.62, "teal")


def ring(g, ax, other, radius, depth, width, main, trim, graduations):
    # 在本地正交坐标中雕出环体和刻度；轴向宽度与半径方向厚度分开。
    limit = radius + max(depth, width) + 0.63
    extent = np.ceil(np.sqrt(ax**2 + other**2) * limit + 1.75)
    a, x, y, z = g.block(*(CENTER - extent), *(CENTER + extent))
    y = y - CENTER[1]

    def along(v):
        return x * v[0] + y * v[1] + z * v[2]

    u = along(ax)
    v = along(other)
    side = abs(along(np.cross(ax, other)))
    r = np.hypot(u, v)
    angle = np.arctan2(v, u)
    d = abs(r - radius)
    body = (d < depth) & (side < width) & ((d / depth + side / width) < 1.82)
    paint(a, body, main)
    paint(a, body & ((side > width * 0.73) | (d > depth * 0.73)), trim)
    paint(a, body & (d > depth * 0.74) & (side < width * 0.58), main)
    if radius > 17.0:
        paint(a, body & (d < depth * 0.39) & (side > width * 0.62), "bronze")
    # 两面及外弧上的刻度同位。
    graduation = abs(folded(angle, graduations)) * radius
    major = abs(folded(angle, graduations // 4)) * radius
    paint(a, body & (graduation < 0.17) & (side < 0.61 * width) & (r > radius), "bright")
    paint(a, body & (graduation < 0.15) & (r > radius + 0.03), "gold")
    paint(a, body & (major < 0.21) & (d < depth * 0.95), "bright")
    paint(a, body & (major < 0.115) & (d < depth * 0.3), "bronze")
    if radius == 17.47:
        q = abs(folded(angle, 12)) * radius
        clasp = (q + 0.82 * d < 1.39) & (d < 1.32) & (side < 1.58)
        paint(a, clasp, "gold")
        paint(a, (d + q < 0.86) & (side < 1.83), "teal")
        paint(a, (d + q < 0.48) & (side < 1.98), "celadon")


def axles(g):
    def point(d, r):
        return (*list(CENTER + d * P), r)

    g.sweep([point(-17.85, 0.49), point(18.45, 0.49)], "brass")
    for s in (-1, 1):
        # 贯穿内圈的倾斜极轴只在交点增厚。
        for y, w, r in [
            (6.04, 0.68, 1.61),
            (9.7, 0.42, 0.94),
            (10.56, 0.67, 0.96),
            (13.44, 0.96, 1.3),
            (17.66, 1.13, 1.67),
        ]:
            g.sweep([point(s * (y - w), r), point(s * (y + w), r)], "bronze", scale=(1, 0.65, 1))
            g.sweep([point(s * y, r * 1.08), point(s * (y + 0.23), r * 1.09)], "gold", scale=(1, 0.66, 1))
        # 两侧外置轴盖将承臂和地平环锁合。
        g.sweep([(s * 15.5, 23.7, 0, 1.78), (s * 19.72, 23.7, 0, 2.10)], "bronze", scale=(0.65, 1.0, 1.0))
        g.sweep([(s * 18.72, 23.7, 0, 2.3), (s * 19.65, 23.7, 0, 2.39)], "gold", scale=(0.44, 1.0, 1))
        g.oval((s * 20.31, 23.7, 0), (1.28, 1.78, 1.78), "jade")
        g.oval((s * 21.35, 23.7, 0), (0.51, 1.1, 1.10), "celadon")
    g.sweep([point(18.47, 0.95), point(21.26, 0.17)], "bright")
    g.oval((0, 41.26, 0), (1.63, 1.55, 1.67), "bronze")
    for t in (-1, 1):
        g.oval((0, 41.24, t * 1.34), (1.15, 1.18, 0.62), "gold")
        g.oval((0, 41.24, t * 1.77), (0.83, 0.83, 0.49), "turquoise")


def sphere(g):
    a, x, y, z = g.block(-6.7, 17, -6.7, 6.7, 30.5, 6.7)
    y = y - CENTER[1]
    r = np.sqrt(x * x + y * y + z * z)
    h = P[0] * x + P[1] * y
    u = U[0] * x + U[1] * y
    angle = np.arctan2(z, u)
    body = r < 6.17
    paint(a, body, "heaven")
    paint(a, body & (h < -1.7), "space")
    paint(a, body & (h < -4.19), "night")
    boundary = (abs(h) < 0.121) | (abs(abs(h) - 3.31) < 0.071)
    paint(a, body & boundary, "orbit")
    paint(a, body & (abs(folded(angle, 8)) < 0.017), "orbit")
    paint(a, body & (abs(h) > 5.61), "gold")
    # 星宿沿球面连续定位，星点是嵌在球面的金钉。
    for side in (-1, 1):
        for x0, y0, r0 in [
            (-4.37, 1.23, 0.24),
            (-2.42, 2.08, 0.33),
            (-1.02, 1.95, 0.23),
            (0.19, 0.26, 0.32),
            (2.56, 0.69, 0.27),
            (3.26, -1.24, 0.33),
            (0.83, -1.44, 0.21),
            (-2.92, -2.22, 0.15),
            (1.61, 3.14, 0.18),
            (0.07, -4.51, 0.17),
        ]:
            z0 = np.sqrt(6.17**2 - x0**2 - y0**2)
            g.oval((x0, 23.7 + y0, side * z0), (r0 + 0.11, r0 + 0.11, r0 + 0.09), "stars")
