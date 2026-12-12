"""镇海巨盘。后沿向上翻涌，刻度、宽水面、前方溢口和承潮槽都从海盘本体成形。"""

import numpy as np
from .volume import Field, paint, profile, lerp, folded, waves, band, radial

Z0 = -1.12


def make():
    g = Field("donghai", 26)
    footing(g)
    # 北侧石壁和临街挑出的檐角不能侵入盘沿；主盘、针、潮尺与流槽一起等比内收。
    axes = g.axes
    g.axes = [axes[0] / 0.913, axes[1], (axes[2] - 1.50) / 0.913]
    water_disc(g)
    needle(g)
    wave(g, 1)
    wave(g, -1)
    spill(g)
    g.axes = axes
    g.primary(4.5)
    return g


def footing(g):
    a, x, y, z = g.block(-22.5, 0, -19.45, 22.5, 4.75, 19.4)
    r = radial(x / 21.54, (z + 0.13) / 18.77, 2.26)
    shoal = 0.021 * np.cos(x * 0.55 + z * 0.38) + 0.022 * waves(x * 0.62, 0, z * 0.74)
    toe = r + shoal
    paint(a, (toe < 1.01) & (y < 0.84), "slab")
    paint(a, (toe < 0.99) & (y < 1.23), "rock")
    paint(a, (toe < 0.933) & (y < 1.7), "jadegrey")
    paint(a, (toe < 0.88) & (y < 1.83), "facing")
    # 受浪面的海床石压低，后侧礁体沿铜盘上拱。
    reef = (abs(x) > 12.9) & (z < 9.2) & (r > 0.69)
    ht = 1.2 + np.maximum(0.0, np.abs(x) - 14) * 0.35 - 0.067 * z + 1.03 * waves(x * 0.5, 0, z * 0.45)
    paint(a, reef & (toe < 0.935) & (y < ht), "rock")
    paint(a, reef & (toe < 0.952) & (y < ht) & (y > ht - 0.53), "bluegrey")


def water_disc(g):
    a, x, y, z = g.block(-19, 1.0, -19.5, 19, 10.2, 17.5)
    z = z - Z0
    r = np.hypot(x, z)
    ang = np.arctan2(z, x)
    wall = profile(
        y,
        [
            (1, 13.59),
            (1.9, 15.1),
            (2.49, 15.3),
            (2.76, 14.64),
            (3.12, 14.58),
            (3.86, 15.63),
            (4.92, 16.94),
            (5.76, 17.38),
            (6.12, 17.85),
            (6.6, 18.07),
            (7.2, 18.11),
            (7.7, 18.29),
            (8, 18.1),
            (8.25, 17.56),
        ],
    )
    wave_line = np.sin(ang * 12 + 0.7)
    wake = wave_line + 0.31 * np.sin(ang * 24 + 1.8)
    limit = (r <= wall) & (y < 8.15)
    paint(a, limit, "teal")
    paint(a, limit & band(y, 1.86, 2.38), "bronze")
    paint(a, limit & band(y, 2.41, 2.76), "brass")
    paint(a, limit & (y > 3.5 + 0.63 * wake), "sea")
    paint(a, limit & (y > 3.84 + 0.63 * wake), "verdigris")
    paint(a, limit & (y > 4.17 + 0.63 * wake), "salt")
    paint(a, limit & (y > 4.64 + 0.63 * wake), "sea")
    paint(a, limit & (y > 5.50), "bronze")
    paint(a, limit & (y > 5.93), "gold")
    paint(a, limit & (y > 6.17), "tide")
    paint(a, limit & (y > 7.31), "bronze")
    paint(a, limit & (y > 7.84), "brass")
    paint(a, (r < 17.37) & (y > 6.6), "air")
    # 盘心沉入水面，几道同心铜肋从静水中露出。
    paint(a, (r < 17.26) & band(y, 5.6, 6.61), "azure")
    paint(a, (r < 15.05) & band(y, 6.01, 6.78), "water")
    paint(a, (r < 13.98) & band(y, 6.01, 6.78), "current")
    paint(a, (r < 10.3) & band(y, 6.01, 6.78), "lake")
    paint(a, (r < 9.65) & band(y, 6.01, 6.78), "azure")
    for rin, rout, h, mat in [
        (14.5, 17.72, 7.8, "salt"),
        (14.32, 14.91, 8.02, "bronze"),
        (14.37, 14.76, 8.12, "gold"),
        (13.21, 13.43, 6.94, "foam"),
        (10.89, 11.21, 6.96, "brass"),
        (9.43, 9.76, 6.96, "shallows"),
        (4.23, 4.47, 7.19, "bright"),
    ]:
        paint(a, band(r, rin, rout) & band(y, 6.46, h), mat)
    # 盘缘细分七十二格，十二条主刻压在厚壁上，俯看能读出长短差异。
    short = abs(folded(ang, 72)) * r
    medium = abs(folded(ang, 24)) * r
    major = abs(folded(ang, 12)) * r
    paint(a, (short < 0.142) & band(r, 16.24, 17.41) & band(y, 7.73, 8.04), "brass")
    paint(a, (medium < 0.274) & band(r, 15.51, 17.46) & band(y, 7.6, 8.22), "gold")
    paint(a, (major < 0.64) & band(r, 14.87, 17.67) & band(y, 7.65, 8.27), "bronze")
    paint(a, (major < 0.41) & band(r, 14.91, 17.64) & band(y, 7.91, 8.39), "bright")
    paint(a, (major < 0.77) & band(r, 17.61, 18.33) & band(y, 6.39, 7.9), "gold")
    # 海面下的罗纹向外收尖，四条长芒略凸出水面。
    zoom = abs(folded(ang, 8)) * r
    long = abs(folded(ang, 4)) * r
    petal = ((zoom < 1.83 - 0.19 * r) & (r < 8.65)) | ((long < 1.69 - 0.149 * r) & (r < 11.01))
    paint(a, petal & band(y, 6.69, 6.96), "shallows")
    paint(a, petal & (zoom < 1.05 - 0.088 * r) & band(y, 6.79, 7.01), "current")
    paint(a, (r < 4.12) & band(y, 6.53, 7.56), "teal")
    paint(a, (r < 3.82) & band(y, 7.43, 8.16), "bronze")
    paint(a, (r < 3.64) & band(y, 8.01, 8.36), "gold")
    paint(a, (r < 3.41) & band(y, 8.25, 9.07), "teal")
    paint(a, (r < 2.89) & band(y, 8.53, 9.96), "bronze")


def needle(g):
    a, x, y, z = g.block(-15.5, 8.65, -15.5, 15.5, 13, 12.2)
    v = z - Z0
    angle = -0.48
    u = x * np.cos(angle) - v * np.sin(angle)
    b = x * np.sin(angle) + v * np.cos(angle)
    # 箭尾留出燕尾孔；两条斜面在针脊相接。
    w = lerp(
        u,
        [
            (-11.5, 3.84),
            (-9.4, 3.53),
            (-6.62, 2.40),
            (-3.5, 1.34),
            (0, 1.52),
            (6.3, 1.13),
            (7.52, 1.02),
            (7.92, 0.94),
            (8.14, 2.39),
            (10.64, 1.45),
            (13.48, 0.12),
        ],
    )
    w = np.maximum(w, 0.14)
    fluke = u > -11.63 + np.maximum(0, 3.07 - abs(b) * 0.95)
    thick = 1.28 - 0.81 * abs(b) / w
    plane = (abs(b) <= w) & fluke & (u < 13.46) & (abs(y - 10.31) < thick)
    paint(a, plane, "bronze")
    paint(a, plane & (y > 10.11), "bright")
    paint(a, plane & (b < 0) & (y > 10.21), "gold")
    paint(a, plane & (abs(b) < 0.70 * w) & (u < -4.7) & (y > 10.17), "tide")
    paint(a, plane & (abs(b) < 0.42 * w) & (u < -5.45) & (y > 10.21), "jade")
    paint(a, plane & (abs(b) < 0.21 * w) & (u > 2.33) & (u < 10.91) & (y > 10.14), "bronze")
    g.disk(9.82, 11.46, 2.72, 2.72, "bronze", cx=0, cz=Z0)
    g.disk(11.09, 11.88, 2.52, 2.52, "gold", cx=0, cz=Z0)
    g.disk(11.87, 12.06, 2.12, 2.12, "deepglaze", cx=0, cz=Z0)
    g.oval((0, 11.77, Z0), (1.78, 1.65, 1.78), "celadon")


def wave(g, side):
    # 沿后半圆把边铸成两道回头浪。潮尺从浪脚的竖筋上直接刻出。
    a, x, y, z = g.block(-19.33, 4, -19.4, 19.33, 22, 2.55)
    x = x * side
    z = z - Z0
    angle = np.arctan2(-z, x)
    radius = np.hypot(x, z)
    along = angle * 16.5
    rim = 16.41 + 0.96 * np.cos(angle * 2)
    height = profile(
        along,
        [
            (-1, 7.62),
            (1, 8.4),
            (4.41, 9.63),
            (7.99, 12.42),
            (12.09, 17.2),
            (15.98, 18.55),
            (18.12, 18.2),
            (20.51, 16.76),
            (20.99, 15.3),
        ],
    )
    inside = profile(
        along,
        [
            (-1, 6),
            (7.13, 5.85),
            (8.7, 6.18),
            (10.61, 8.24),
            (11.9, 13.07),
            (13.53, 15.51),
            (15.77, 16.22),
            (17.51, 15.67),
            (19.36, 13.7),
            (21.12, 15.3),
        ],
    )
    width = profile(along, [(-1, 1.36), (6.2, 1.83), (11.51, 1.71), (16.76, 1.34), (20.59, 0.64)])
    cross = (y - inside) / np.maximum(height - inside, 0.11)
    f = abs(radius - rim + np.clip(cross, 0, 1) * 0.65)
    w = width * (1.0 - 0.57 * (cross - 0.36) ** 2)
    shell = band(along, -1, 20.98) & band(cross, 0, 1) & (f < w)
    paint(a, shell, "teal")
    paint(a, shell & (cross > 0.31), "sea")
    paint(a, shell & ((cross < 0.145) | (cross > 0.74)), "bronze")
    paint(a, shell & ((cross < 0.094) | (cross > 0.88)), "brass")
    paint(a, shell & (cross > 0.68) & (f < w * 0.4), "teal")
    paint(a, shell & (cross > 0.936) & (f > w * 0.52), "gold")
    paint(a, shell & (radius < rim - 0.74) & band(along, 5.26, 10.68) & (y > 7.66) & (cross < 0.79), "indigo")
    paint(
        a,
        shell & (radius < rim - 0.75) & band(along, 5.62, 10.29) & (y > 7.66) & (cross < 0.74) & ((y % 0.94) < 0.28),
        "bright",
    )

    # 内涡与外浪在底部融合，透孔保留完整的断面。
    def at(a, h, r, t):
        return (side * r * np.cos(a / 16.5), h, Z0 - r * np.sin(a / 16.5), t)

    path = [
        at(7.74, 8.05, 16.0, 1.82),
        at(10.4, 8.76, 16.33, 1.51),
        at(12.52, 10.66, 16.71, 1.08),
        at(15.65, 12.55, 16.59, 0.99),
        at(17.82, 11.63, 16.37, 0.83),
        at(17.52, 10.13, 16.12, 0.66),
        at(16.05, 10.06, 16.04, 0.33),
    ]
    g.sweep(path, "jade")
    g.sweep([(u, h + t * 0.81, v, 0.24 + t * 0.19) for u, h, v, t in path], "brass")
    g.sweep(
        [
            at(18.76, 15.82, 15.35, 0.88),
            at(20.29, 14.71, 15.52, 1.13),
            at(20.27, 13.63, 15.44, 0.78),
            at(19.35, 13.57, 15.31, 0.36),
        ],
        "gold",
    )


def spill(g):
    # 前槽和盘壁共用流道，两侧是盘底折入的铜肋。
    a, x, y, z = g.block(-6.62, 0.25, 11.7, 6.62, 10.24, 19.4)
    river = np.hypot(x, (z - 16.20) * 1.36)
    paint(a, (river < 4.49) & (y < 2.38), "teal")
    paint(a, (river < 4.09) & (y < 2.56), "gold")
    paint(a, (river < 3.79) & band(y, 2.12, 2.83), "air")
    paint(a, (river < 3.79) & (y < 2.14), "water")
    paint(a, (river < 3.54) & band(y, 2.04, 2.36), "shallows")
    w = profile(z, [(12.1, 1.28), (14.8, 1.46), (16.13, 1.83), (17.16, 2.03), (17.81, 2.12)])
    h = profile(
        z,
        [
            (11.7, 6.72),
            (13.22, 6.72),
            (14.69, 6.52),
            (15.27, 6.19),
            (16.24, 4.94),
            (16.68, 3.44),
            (17.29, 2.28),
            (18.68, 2.21),
        ],
    )
    paint(a, (abs(x) < w + 0.88) & (y > h) & (z > 12.66) & (z < 18.46), "air")
    paint(a, (abs(x) < w) & (y <= h) & (y >= h - 1.07) & (z < 18.48), "water")
    paint(a, (abs(x) < w) & (y <= h) & ((y > h - 0.34) | (abs(x) > w - 0.28)) & (z < 18.38), "shallows")
    for s in (-1, 1):
        rail = [
            (s * 3.59, 7.32, 14.4, 1.11),
            (s * 2.83, 6.61, 15.93, 1.05),
            (s * 2.89, 4.51, 17.38, 0.85),
            (s * 3.17, 2.66, 17.26, 0.72),
        ]
        g.sweep(rail, "teal")
        g.sweep([(u, h, v + 0.81 * r, 0.36) for u, h, v, r in rail], "gold")
