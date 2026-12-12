"""承露天瓶：整条旋胎母线生成足、肩、腹与收露口，耳和流在泥胎处加宽。"""

from .volume import Field, paint, profile, folded, waves, pi, band
import numpy as np

CX = -3.5


def make():
    g = Field("ximo", 44)
    # 地表的低矮砂岩从圈足下延入承露池，雕出一条完整的分水沟。
    a, x, y, z = g.block(-20, 0, -12.3, 21.4, 3.5, 12.3)
    basin = np.hypot(x - 16.1, z)
    body = np.hypot((x - CX) / 13.5, z / 11.85)
    shore = np.sqrt(((x - 9.7) / 10.3) ** 2 + ((z - 0.35) / 6.7) ** 2)
    out = np.minimum(np.minimum(body, shore), basin / 5.15) + 0.014 * waves(x, 0, z)
    paint(a, (out <= 1) & (y < 0.9), "ochre")
    paint(a, (out < 0.974) & (y < 1.4), "sand")
    paint(a, (out < 0.916) & (y < 1.68), "chalk")
    paint(a, (out < 0.895) & (y < 1.75) & (y > 1.5), "sand")
    # 低池完整嵌在同一块台石中。
    paint(a, (basin < 4.75) & (y < 2.35), "ochre")
    paint(a, (basin < 4.56) & (y < 2.65), "chalk")
    paint(a, (basin < 4.30) & (y < 2.68) & (y > 2.23), "bronze")
    paint(a, (basin < 4.02) & (y < 2.70) & (y > 2.23), "gold")
    paint(a, (basin < 3.78) & (y >= 1.4), "air")
    lip = (x > 14.7) & (x < 17.3) & (z > 0.5) & (z < 6.0)
    paint(a, lip & (y > 1.24), "air")
    paint(a, lip & (y < 1.3), "spring")
    paint(a, (basin < 3.78) & (y > 1.27) & (y < 2.02), "shallows")
    paint(a, (basin < 3.24) & (y > 1.6) & (y < 2.02), "spring")
    g.steps(CX, 11.9, 1.75, 6.6, "chalk", 4)

    pot(g)
    handle(g)
    beak(g)
    g.primary(3.0)
    return g


def pot(g):
    a, x, y, z = g.block(-15.5, 1.5, -12, 8.5, 42.5, 12)
    r = np.hypot(x - CX, z)
    angle = np.arctan2(z, x - CX)
    # 外翻莲口和长颈由同一器壁上卷；口沿有高低，内侧同样有釉面。
    petal = 0.5 + 0.5 * np.cos(8 * angle)
    flute = 0.5 + 0.5 * np.cos(12 * angle)
    hem = 38.5 + petal**2 * 2.2
    outer = profile(
        y,
        [
            (1.5, 7.2),
            (1.88, 7.8),
            (2.2, 7.86),
            (2.69, 7.15),
            (3.1, 6.1),
            (3.7, 6.05),
            (4.18, 6.7),
            (5, 7.8),
            (8, 10.13),
            (11.5, 10.96),
            (14, 10.62),
            (16.8, 9.6),
            (19.4, 7.25),
            (21.4, 5.25),
            (24.6, 3.34),
            (28.2, 2.7),
            (31.7, 2.77),
            (33.65, 3.40),
            (35.25, 4.62),
            (36.45, 6.66),
            (37.8, 8.04),
            (39.4, 8.65),
            (41, 8.87),
        ],
    )
    scallop = np.clip((y - 33) / 6, 0, 1)
    lower = np.clip((y - 3.5) / 4, 0, 1) * np.clip((21 - y) / 5, 0, 1)
    d = outer + 0.32 * lower * flute + 0.58 * scallop * (petal - 0.5) - r
    thick = profile(y, [(1.5, 1.75), (16, 1.4), (23, 1.05), (34, 0.88), (37, 1.04), (41, 0.61)])
    shell = (d >= 0) & ((y < 5.1) | (d < thick)) & (y < hem)
    paint(a, shell, "porcelain")
    # 钴青内釉和外层的垂釉分开。釉线沿瓶的纬度连续绕行。
    paint(a, shell & (d > thick - 0.46) & (y >= 5.0), "malachite")
    paint(a, shell & (y < 4.23), "deepglaze")
    for lo, hi, metal in [(1.78, 2.18, "gold"), (2.22, 2.52, "bronze"), (3.5, 3.75, "gold"), (4.01, 4.32, "bright")]:
        paint(a, shell & band(y, lo, hi), metal)
    # 瓶肩的大瓣下垂，腹底的细金萼向上伸展。
    droop = abs(folded(angle, 8)) * 8 / pi
    drop = 10.8 + 6.38 * droop**0.61 + 0.35 * np.cos(angle * 4)
    paint(a, shell & (y > drop - 0.54), "bronze")
    paint(a, shell & (y > drop - 0.26), "gold")
    paint(a, shell & (y > drop + 0.04), "deepglaze")
    paint(a, shell & (y > drop + 0.49), "turquoise")
    paint(a, shell & (y > drop + 1.04), "glaze")
    paint(a, shell & (y > 19.2 + droop * 1.52), "celadon")
    paint(a, shell & (y > 21.2 + droop * 1.7), "glaze")
    paint(a, shell & (y > 24.25), "deepglaze")
    paint(a, shell & (y > 26.02), "malachite")
    paint(a, shell & (y > 27.25), "glaze")
    paint(a, shell & (y > 29.3), "turquoise")
    paint(a, shell & (y > 31.78), "deepglaze")
    paint(a, shell & (y > 33.75), "turquoise")
    paint(a, shell & (y > 35.62 + 1.23 * petal), "glaze")
    paint(a, shell & (y > 36.82 + 1.44 * petal), "celadon")
    paint(a, shell & (y > hem - 0.86), "deepglaze")
    paint(a, shell & (y > hem - 0.52), "gold")
    paint(a, shell & (y > hem - 0.24), "bright")
    # 细长的金色花脉与眼形镶嵌画在器身上。
    paint(a, shell & (y > 33.55) & (y < hem - 0.52) & (petal < 0.025), "gold")
    # 细线以连续瓶面坐标取样，见 surface.js 中的釉下花纹。
    base_leaf = abs(folded(angle + pi / 16, 16)) * 16 / pi
    tip = 6.0 + 2.75 * (1 - base_leaf) ** 1.58
    paint(a, shell & band(y, 4.15, tip), "gold")
    paint(a, shell & band(y, 4.32, tip - 0.56), "jade")
    paint(a, shell & band(y, 4.3, tip - 1.12), "deepglaze")
    # 颈上的凸弦纹和口沿承重环。
    for h, w, t, mat in [
        (23.3, 0.45, 0.26, "bronze"),
        (23.62, 0.25, 0.37, "gold"),
        (24.2, 0.55, 0.24, "deepglaze"),
        (24.64, 0.25, 0.27, "gold"),
        (31.6, 0.29, 0.17, "gold"),
        (32.18, 0.51, 0.38, "bronze"),
        (32.43, 0.31, 0.39, "gold"),
        (33.18, 0.22, 0.2, "bright"),
    ]:
        paint(a, band(y, h - w * 0.5, h + w * 0.5) & (d > -t) & (d < 0.62), mat)


def handle(g):
    # 两端藏在肩颈、腹部之内。内缘留出一个上窄下宽的水滴形空隙。
    path = [
        (-5.2, 29.6, 0, 1.52),
        (-8.25, 29.32, 0, 1.33),
        (-12.4, 27.24, 0, 1.24),
        (-16.85, 23.56, 0, 1.1),
        (-18.54, 19.26, 0, 1.09),
        (-17.7, 16.22, 0, 1.18),
        (-15.38, 14.15, 0, 1.41),
        (-12.44, 13.73, 0, 2.14),
    ]
    g.sweep(path, "deepglaze", scale=(1, 1, 1.21))
    for s in (-1, 1):
        g.sweep(
            [(x, y, s * (w * 1.06), 0.27 if i not in (0, 7) else 0.38) for i, (x, y, z, w) in enumerate(path)],
            "gold",
            scale=(1, 1, 0.69),
        )
    g.sweep(
        [(-14.85, 14.45, 0, 1.19), (-14.84, 16.62, 0, 0.59), (-15.44, 17.27, 0, 0.53), (-16.15, 16.91, 0, 0.28)],
        "gold",
    )
    g.sweep(
        [(-6, 29.65, 0, 1.09), (-8.76, 30.07, 0, 0.75), (-10.37, 31.16, 0, 0.4), (-10.57, 32.19, 0, 0.19)], "gold"
    )


def beak(g):
    # 从胎内开始扫掠流嘴，然后贯穿内孔；下沿的曲率与瓶腹相切。
    path = [
        (3.6, 11.94, 0, 3.87),
        (6.78, 12.84, 0, 3.35),
        (9.52, 14.2, 0, 2.67),
        (11.3, 17.48, 0, 1.84),
        (13.09, 20.51, 0, 1.42),
        (15.17, 21.49, 0, 1.21),
        (16.91, 21.27, 0, 1.20),
        (18.12, 20.81, 0, 1.37),
    ]
    g.sweep(path, "turquoise", scale=(1, 1, 0.93))
    g.sweep([(x, y - 0.68 * r, 0, 0.58 * r) for x, y, z, r in path], "glaze", scale=(1, 0.79, 1))
    for s in (-1, 1):
        g.sweep(
            [(x, y - 0.15 * r, s * 0.917 * r, max(0.245, 0.134 * r)) for x, y, z, r in path],
            "gold",
            scale=(1, 1, 0.82),
        )
    g.sweep(
        [(16.92, 21.31, 0, 1.29), (17.46, 21.13, 0, 1.41), (18.12, 20.80, 0, 1.48)], "deepglaze", scale=(0.67, 1, 1)
    )
    g.sweep([(17.9, 20.9, 0, 1.49), (18.33, 20.72, 0, 1.49)], "gold", scale=(0.43, 1, 1))
    g.sweep([(x, y, 0, r * 0.55) for x, y, z, r in path] + [(20.7, 19.81, 0, 0.88)], "air")
