"""镇岳玄璧精修。云、山、水线在整璧正反面共用极坐标，岫玉上下通透。"""

from .volume import Field, paint, band, radial, profile, lerp, waves
import numpy as np


def make():
    g = Field("lingyue", 44)
    stone(g)
    disc(g)
    cradle(g)
    g.primary(7.75)
    return g


def stone(g):
    a, x, y, z = g.block(-19.5, 0, -10.5, 19.5, 4.9, 11.5)
    edge = np.maximum(radial(x / 19.34, (z + 0.31) / 10.0, 4.34), (abs(x) + abs(z) * 1.26) / 25.1)
    paint(a, (edge < 1.0) & (y < 1.13), "slab")
    paint(a, (edge < 0.969) & (y < 1.64), "jadegrey")
    paint(a, (edge < 0.929) & (y < 1.97), "facing")
    paint(a, (edge < 0.854) & (y < 2.29), "agate")
    paint(a, band(edge, 0.83, 0.855) & band(y, 2.0, 2.31), "slab")
    paint(a, (abs(x) < 6.4) & (z > 6.36) & (y < 2.71), "air")
    g.box((0, 1.13, 6.55), (12.93, 2.26, 2.28), "agate")
    g.steps(0, 11.42, 2.48, 11.82, "marbled", 6)
    g.disk(1.85, 2.75, 12.49, 5.24, "bluegrey", 2.68)
    g.disk(2.75, 3.03, 12.11, 5.04, "brass", 2.68)
    g.disk(2.94, 3.62, 11.82, 4.99, "teal", 2.68)
    # 一块被水蚀成断层的青灰山岩承托整个铜座。
    for cx, cz, rx, rz, h, bend in [
        (-0.7, -1.3, 10.4, 5.74, 5.8, 0.09),
        (-10.82, -2.61, 6.9, 4.62, 8.01, -0.23),
        (-14.72, -0.47, 3.97, 4.11, 6.29, -0.23),
        (10.86, -2.14, 6.31, 4.85, 7.15, 0.27),
        (14.56, -0.54, 4.35, 3.67, 5.67, 0.21),
        (-4.86, 1.3, 4.73, 3.22, 4.81, -0.13),
        (4.63, 0.98, 4.61, 3.92, 4.93, 0.11),
    ]:
        m, u, v, w = g.block(-19.25, 2.0, -9.48, 19.25, h + 1.2, 7.39)
        r = radial((u - cx - (v - 2.2) * bend) / rx, (w - cz) / rz, 2.36)
        height = (v - 2.0) / (h - 2.0)
        top = h + 0.41 * waves(u * 0.68, 0, w * 0.59)
        profile_r = (
            1.0
            - 0.66 * height**1.65
            + 0.093 * np.sin(0.44 * u + 0.73 * w + 2.97 * v)
            + 0.10 * waves(u * 0.57, 0.0, w * 0.71)
        )
        patch = (r < profile_r) & (v < top)
        paint(m, patch, "rock")
        paint(m, patch & (np.sin(v * 2.98 + u * 0.44 + w * 0.73) > 0.16), "jadegrey")
        paint(m, patch & (np.sin(v * 2.98 + u * 0.44 + w * 0.73) < -0.56), "slab")
        paint(m, patch & (top - v < 0.49), "facing")


def disc(g):
    a, x, y, z = g.block(-16.75, 6.71, -3.48, 16.75, 40.3, 3.48)
    v = y - 23.5
    r = np.hypot(x, v)
    edge = np.minimum(r - 6.04, 16.36 - r)
    # 连续收分的侧面和内外两道浅凸弦纹。
    thick = 0.81 + 1.34 * np.sqrt(np.clip(edge / 1.62, 0.0, 1.0))
    thick += 0.19 * np.exp(-(((r - 14.98) / 0.33) ** 2)) + 0.17 * np.exp(-(((r - 7.28) / 0.26) ** 2))
    outer = lerp(
        x,
        [
            (-16, -2.34),
            (-13.43, -1.67),
            (-11.06, 1.12),
            (-9.27, -1.32),
            (-7.53, 0.73),
            (-6.32, -0.46),
            (-4.23, -4.37),
            (-1.0, -5.79),
            (1.36, -6.51),
            (4.11, -3.89),
            (7.46, -0.17),
            (8.52, -1.89),
            (11.11, 2.53),
            (13.88, -1.58),
            (16.0, -3.84),
        ],
    )
    mid = lerp(
        x,
        [
            (-16, -5.51),
            (-12.66, -3.73),
            (-10.91, -5.81),
            (-8.64, -2.24),
            (-5.72, -6.58),
            (-3.62, -4.82),
            (-1.47, -7.79),
            (2.26, -8.31),
            (4.92, -5.32),
            (6.68, -6.15),
            (9.34, -1.28),
            (10.84, -3.54),
            (12.35, -2.42),
            (14.85, -4.58),
        ],
    )
    near = lerp(
        x,
        [
            (-16.0, -9.93),
            (-12.52, -6.19),
            (-11.24, -7.51),
            (-10.16, -6.88),
            (-6.81, -9.99),
            (-3.47, -7.86),
            (0.73, -10.67),
            (3.39, -10.05),
            (4.53, -9.27),
            (5.85, -9.85),
            (10.27, -5.32),
            (13.59, -6.25),
            (16.0, -6.12),
        ],
    )
    center = band(r, 7.54, 14.51)
    ridge = (
        np.where((v <= outer) & center, 0.25, 0.0)
        + np.where((v <= mid) & center, 0.24, 0.0)
        + np.where((v <= near) & center, 0.31, 0.0)
    )
    thick += ridge
    shape = (edge >= 0) & (abs(z) <= thick)
    paint(a, shape, "bigjade")
    paint(a, shape & (r > 15.47), "lightjade")
    paint(a, shape & (r > 16.02), "lightjade")
    paint(a, shape & (r < 7.31), "lightjade")
    paint(a, shape & (r < 6.53), "palejade")
    paint(a, shape & band(r, 14.53, 14.83), "peakjade")
    paint(a, shape & band(r, 15.18, 15.53), "palejade")
    paint(a, shape & band(r, 7.28, 7.54), "basejade")
    paint(a, shape & band(r, 6.76, 6.94), "milkjade")
    paint(a, shape & center & (v < outer), "ridgejade")
    paint(a, shape & center & (v < outer) & (v >= outer - 0.31), "lightjade")
    paint(a, shape & center & (v < mid), "peakjade")
    paint(a, shape & center & (v < mid) & (v >= mid - 0.21), "cloudjade")
    paint(a, shape & center & (v < near), "basejade")
    paint(a, shape & center & (v < near) & (v >= near - 0.22), "ridgejade")
    # 另以连续局部坐标绘制云头和水线，造型不受方块边界影响。


def cradle(g):
    a, x, y, z = g.block(-16.86, 2.28, -4.71, 16.86, 19.03, 4.71)
    u = abs(x)
    r = np.hypot(x, y - 23.5)
    d = abs(z)
    # 一弧从两端贴玉上扬，正面中央让出山纹全景。
    upper = profile(u, [(0, 15.67), (5.0, 15.63), (8.8, 15.07), (11.54, 15.59), (14.91, 15.77), (16.67, 16.1)])
    thickness = profile(u, [(0, 4.19), (3.7, 3.06), (8.0, 3.06), (12.61, 2.5), (14.2, 1.67), (16.7, 0.63)])
    finish = profile(u, [(0, 10.1), (6.4, 9.26), (9.1, 12.27), (13.0, 13.94), (15.9, 17.61), (16.83, 18.79)])
    cup = band(r, upper, upper + thickness) & (d < 3.47 - 0.067 * u) & (y < finish)
    paint(a, cup, "teal")
    paint(a, cup & (r < upper + 0.53), "gold")
    paint(a, cup & (r > upper + thickness - 0.46), "bronze")
    paint(a, cup & (u > 13.91), "brass")
    paint(a, cup & (u > 15.36), "gold")
    paint(a, cup & (d > 2.95 - 0.071 * u) & (abs(r - upper - 0.98) < 0.13), "brass")
    for s in (-1, 1):
        for front in (-1, 1):
            g.sweep(
                [
                    (s * 1.8, 4.06, front * 3.74, 1.08),
                    (s * 6.89, 5.19, front * 3.17, 1.32),
                    (s * 10.21, 8.01, front * 2.71, 1.02),
                    (s * 13.43, 11.86, front * 2.34, 0.71),
                    (s * 15.39, 15.51, front * 2.03, 0.45),
                    (s * 15.67, 17.52, front * 1.78, 0.19),
                ],
                "bronze",
            )
        # 两个铜托从中段的承座下折，便于在平台上放卷。
        g.sweep(
            [
                (s * 9.23, 8.34, 1.61, 1.32),
                (s * 10.14, 6.73, 3.28, 1.44),
                (s * 9.92, 4.74, 4.66, 1.25),
                (s * 9.81, 3.32, 6.39, 1.49),
            ],
            "teal",
        )
        x0 = s * 9.81
        g.disk(1.85, 2.73, 2.77, 2.36, "bronze", 2.62, x0, 6.92)
        g.disk(2.67, 3.53, 2.52, 2.17, "teal", 2.66, x0, 6.92)
        g.disk(3.36, 3.84, 2.79, 2.38, "bronze", 3.28, x0, 7.07)
        g.disk(3.78, 4.14, 2.94, 2.48, "gold", 3.42, x0, 7.07)
        g.disk(3.93, 4.28, 2.58, 2.13, "metalblue", 3.19, x0, 7.07)
        seat, xx, yy, zz = g.block(x0 - 2.44, 4.06, 5.02, x0 + 2.44, 4.93, 9.44)
        bed = radial((xx - x0) / 2.28, (zz - 7.26) / 1.81, 3.51)
        slope = 4.46 - (zz - 7.26) * 0.275
        paint(seat, (bed < 1.0) & (yy < slope), "brass")
        paint(seat, (bed < 0.88) & (yy < slope - 0.09), "nephrite")
        paint(seat, (bed < 0.53) & (yy < slope - 0.16), "jade")
        paint(seat, (bed < 0.86) & (zz < 7.35) & (yy >= slope - 0.09), "air")
    g.oval((0, 5.43, 0), (3.22, 2.22, 4.8), "bronze", 1.66)
    for s in (-1, 1):
        g.oval((0, 5.47, s * 4.14), (2.08, 1.71, 1.04), "gold", 1.31)
        g.oval((0, 5.47, s * 4.87), (1.62, 1.29, 0.72), "jade", 1.37)
