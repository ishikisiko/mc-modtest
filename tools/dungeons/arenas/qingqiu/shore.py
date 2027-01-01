"""青丘祠院、九尾照壁、月洞门和三孔石桥。尺寸与确认的月泽样稿一致。"""

from itertools import pairwise
from math import ceil, cos, floor, hypot, pi, sin, sqrt, tau
from random import Random

import numpy as np

from ...geometry import SCENERY, World
from .basin import BARK, CAP, CLIFF, LEAF, MOSS, PINE, SHALE, TRAIL, Basin, R

Y = 2
either = (-1, 1)
GRASS, BLOOM, LOTUS, SHIMMER, REED, LEAF_CARD, WILLOW = range(100, 107)


class Courtyard(Basin):
    def __init__(self, radius, extent):
        super().__init__(radius, extent)
        self.garden_rng = Random(8089)
        self.scene = World("qingqiu", "青丘月泽", (extent, extent, extent, 64), 8089)
        self.plants = {}
        self.shrine()
        self.landing()
        self.footbridge()

    def box(self, x, y, z, w, h, d, mat):
        if mat in (GRASS, BLOOM, REED, SHIMMER, LOTUS):
            self.plants[floor(x), floor(z)] = mat
            return
        if mat == LEAF_CARD:
            with self.scene.layer(SCENERY):
                self.scene.box(
                    "sprig",
                    round(x * 2) / 2 - 0.5,
                    round(y * 2) / 2 + Y,
                    round(z * 2) / 2 - 0.5,
                    0.75,
                    0.375,
                    0.5,
                )
            return
        if mat == WILLOW:
            if hypot(floor(x), floor(z)) <= self.radius:
                return
            with self.scene.layer(SCENERY):
                self.scene.box(
                    "leaf", floor(x), round(y) + Y, floor(z), 0.5, round(h), 0.5
                )
            return
        self.scene.box(mat, x - 0.5, y + Y, z - 0.5, w, h, d)

    def grade(self, a, b, c, d, h, soil=CAP):
        # 平台整平后，清掉原来穿过台面的树冠。
        self.fill(a, h, c, b - a, 110, d - c, 0)
        if h:
            self.fill(a, 0, c, b - a, h, d - c, CLIFF)
            self.fill(a, h - 1, c, b - a, 1, d - c, soil)
        self.ground[c + R : d + R, a + R : b + R] = h

    def letters(self, text, x, y, z, pitch, vertical=False):
        for i, char in enumerate(text):
            shift = (i - (len(text) - 1) * 0.5) * pitch
            cx = x + (0 if vertical else shift)
            cy = y - (shift if vertical else 0)
            role = ("ink_" if vertical else "glyph_") + char
            self.box(cx, cy - pitch / 2, z + 0.035, pitch, pitch, 0.092, role)

    def signboard(self, text, x, y, z, pitch):
        w = pitch * (len(text) + 0.73)
        h = pitch * 1.47
        self.box(x, y - h / 2, z, w, h, 0.38, "aged")
        self.box(x, y - h / 2 + 0.10, z + 0.2, w - 0.18, h - 0.2, 0.15, "onyx")
        for s in either:
            self.box(
                x + s * (w * 0.5 - 0.21),
                y - h / 2 + 0.19,
                z + 0.301,
                0.055,
                h - 0.38,
                0.09,
                "brassband",
            )
            self.box(
                x, y + s * (h / 2 - 0.2), z + 0.30, w - 0.39, 0.062, 0.09, "brassband"
            )
            for sy in either:
                self.box(
                    x + s * (w * 0.5 - 0.37),
                    y + sy * (h * 0.5 - 0.34),
                    z + 0.319,
                    0.22,
                    0.19,
                    0.125,
                    "brassband",
                )
        self.letters(text, x, y, z + 0.33, pitch)

    def palace_light(self, x, y, z, s=1):
        # 木框包住纸灯的四角。
        self.box(x, y - 0.47 * s, z, 0.07 * s, 0.51 * s, 0.07 * s, "aged")
        for h, w, d, m in [
            (-0.52, 0.22, 0.52, "aged"),
            (-0.72, 0.19, 0.87, "heart"),
            (-1.75, 1.03, 0.73, "lamp"),
            (-1.88, 0.14, 0.9, "heart"),
            (-2.06, 0.21, 0.52, "aged"),
            (-2.21, 0.17, 0.15, "brassband"),
        ]:
            self.box(x, y + h * s, z, d * s, w * s, d * s, m)
        for dx in either:
            for dz in either:
                self.box(
                    x + dx * 0.38 * s,
                    y - 1.77 * s,
                    z + dz * 0.38 * s,
                    0.072 * s,
                    1.13 * s,
                    0.072 * s,
                    "aged",
                )
        for h in (-0.85, -1.63):
            self.box(x, y + h * s, z, 0.795 * s, 0.044 * s, 0.795 * s, "bronze")

    def stone_post(self, x, y, z, s=1):
        for v, h, w, mat in [
            (0, 0.19, 0.81, "pale"),
            (0.19, 0.19, 0.64, "slab"),
            (0.38, 1.04, 0.48, "pale"),
            (1.42, 0.1, 0.57, "slab"),
            (1.52, 0.15, 0.69, "pale"),
            (1.67, 0.12, 0.46, "slab"),
            (1.79, 0.20, 0.32, "pale"),
        ]:
            self.box(x, y + s * v, z, w * s, h * s, w * s, mat)

    def stone_rail(self, x, y, z, length, along=False, s=1):
        n = max(1, round(length / (3.45 * s)))

        def bar(u, h, w, d, v, m):
            a, b = (x, z + u) if along else (x + u, z)
            self.box(
                a, y + s * h, b, d * s if along else w, s * v, w if along else d * s, m
            )

        bar(0, 0, length, 0.66, 0.21, "slab")
        bar(0, 0.23, length, 0.35, 0.24, "pale")
        bar(0, 1.07, length, 0.31, 0.14, "pale")
        bar(0, 1.21, length, 0.46, 0.14, "pale")
        for i in range(n + 1):
            u = length * (i / n - 0.5)
            self.stone_post(x if along else x + u, y, z + u if along else z, s)
            if i == n:
                break
            w = length / n
            bar(u + w * 0.5, 0.47, w * 0.43, 0.28, 0.62, "pale")
            bar(u + w * 0.5, 0.59, w * 0.34, 0.31, 0.38, "slab")
            for a in [0.205, 0.795]:
                bar(u + w * a, 0.46, 0.20 * s, 0.26, 0.64, "pale")

    def wooden_rail(self, x, y, z, length, along=False):
        def beam(at, h, w, d, v, m):
            a, b = (x, z + at) if along else (x + at, z)
            self.box(a, y + h, b, d if along else w, v, w if along else d, m)

        beam(0, 0, length, 0.45, 0.19, "heart")
        beam(0, 0.93, length, 0.37, 0.22, "cedar")
        beam(0, 0.42, length, 0.18, 0.12, "aged")
        n = max(1, round(length / 2.8))
        for k in range(n + 1):
            a = (k / n - 0.5) * length
            beam(a, 0, 0.28, 0.28, 1.24, "cedar")
            beam(a, 1.24, 0.31, 0.31, 0.087, "bronze")
            if k < n:
                for f in [0.2, 0.5, 0.8]:
                    beam(a + f * length / n, 0.12, 0.121, 0.20, 0.89, "aged")

    def pillar(self, x, y, z, height, size=1):
        self.box(x, y, z, size * 1.37, 0.29 * size, size * 1.37, "slab")
        self.box(x, y + 0.285 * size, z, size * 1.20, 0.29 * size, size * 1.2, "pale")
        self.box(x, y + 0.54 * size, z, size * 0.97, 0.29 * size, size * 0.97, "slab")
        self.box(
            x,
            y + 0.80 * size,
            z,
            size * 0.80,
            height - 0.73 * size,
            size * 0.80,
            "cedar",
        )
        self.box(
            x,
            y + height - 0.61 * size,
            z,
            size * 0.94,
            0.20 * size,
            size * 0.94,
            "aged",
        )
        for k in range(3):
            h = height - (0.39 - 0.22 * k) * size
            span = size * (1.15 + 0.63 * k)
            self.box(
                x,
                y + h,
                z,
                span,
                size * 0.23,
                size * 0.73,
                "aged" if k != 1 else "bluegreen",
            )
            self.box(
                x, y + h + 0.093 * size, z, size * 0.62, size * 0.24, span, "cedar"
            )
            if k == 2:
                for a in either:
                    self.box(
                        x + a * (span / 2 - 0.16 * size),
                        y + h + 0.16 * size,
                        z,
                        0.42 * size,
                        0.35 * size,
                        0.8 * size,
                        "aged",
                    )

    def lattice(self, x, y, z, w, h, lit=True, side=False, screen=False):
        def slat(u, t, width, height, depth, material, p=0.0):
            if side:
                self.box(x + p * side, y + t, z + u, depth, height, width, material)
            else:
                self.box(x + u, y + t, z + p, width, height, depth, material)

        if not screen:
            slat(0, 0.05, w - 0.08, h - 0.1, 0.12, "window" if lit else "dark")
        for a in either:
            slat(a * (w * 0.5 - 0.085), 0, 0.17, h, 0.22, "heart", 0.115)
        for k in [0, 0.16, h - 0.26, h - 0.11]:
            slat(0, k, w, 0.11, 0.22, "aged", 0.14)
        count = max(3, int(w / 0.43))
        for k in range(1, count):
            u = w * (k / count - 0.5)
            slat(u, 0.2, 0.066, h - 0.4, 0.14, "aged", 0.139)
        module = w / count
        for s in either:
            h0 = h - 0.26 - 2 * module if s == 1 else 0.25
            for j in [0, 1, 2]:
                slat(0, h0 + j * module, w, 0.076, 0.18, "aged", 0.164)
            for j in range(0, count, 2):
                slat(
                    w * ((j + 0.5) / count - 0.5),
                    h0 + 0.5 * module,
                    0.07,
                    module,
                    0.14,
                    "aged",
                    0.153,
                )
        if h > 4:
            slat(0, h * 0.51, w, 0.089, 0.19, "aged", 0.17)

    def eave_trim(self, x, y, z, w, depth):
        for h, d, m in [
            (0, 0.0, "aged"),
            (0.25, 0.37, "bluegreen"),
            (0.47, 0.86, "cedar"),
            (0.8, 1.08, "heart"),
        ]:
            self.box(x, y + h, z, w + d, 0.27 if h < 0.47 else 0.35, depth + d, m)
        n = max(2, round((w + 1.0) / 0.82))
        for i in range(n):
            a = x + ((i + 0.5) / n - 0.5) * w
            for s in either:
                self.box(
                    a, y + 0.49, z + s * (depth * 0.5 + 0.64), 0.23, 0.24, 1.0, "aged"
                )
                self.box(
                    a,
                    y + 0.515,
                    z + s * (depth * 0.5 + 1.161),
                    0.19,
                    0.19,
                    0.05,
                    "slab",
                )

    def tiled_roof(self, x, y, z, half, depth, rise, kind="xie", detail=True):
        """Rolled grey tiles and a continuous eave line. Gantry ends turn up at
        the last two brackets only. 'xie' has a raised gable over a lower hip."""
        hip = min(depth, half - 0.5) * (
            1 if kind == "hip" else 0.54 if kind == "xie" else 0.0
        )
        step = 0.5
        n = max(1, round(depth / step))
        crest_len = half - hip
        tip = min(2.22, depth * 0.29)

        def at(k):
            return rise * (k / n) ** 1.59

        def up(u):
            return tip * max(0.0, 1.0 - u / (depth * 0.53)) ** 2.09

        for j in range(n):
            a = j * step
            edge = half - min(hip, a)
            height = y + at(j)
            height2 = y + at(j + 1)
            thick = height2 - height + 0.37
            lift = up(a)
            for s in either:
                zz = z + s * (depth - a - 0.25)
                margin = max(1, min(floor(edge - 0.5), ceil(depth * 0.48)))
                if lift > 0.06:
                    self.box(
                        x,
                        height - 0.27,
                        zz,
                        2 * (edge - margin),
                        thick,
                        0.5,
                        "greytile",
                    )
                    for k in range(margin):
                        u = lift * (1.0 - (k + 0.19) / margin) ** 2.7
                        for side in either:
                            self.box(
                                x + side * (edge - k - 0.5),
                                height - 0.27 + u,
                                zz,
                                1.0,
                                thick,
                                0.5,
                                "greytile",
                            )
                else:
                    self.box(x, height - 0.27, zz, 2 * edge, thick, 0.5, "greytile")
                if j == 0:
                    for k in range(-int(half), int(half)):
                        u = (
                            lift
                            * max(0.0, 1.0 - (half - abs(k + 0.5) - 0.31) / margin)
                            ** 2.7
                        )
                        self.box(
                            x + k + 0.5, height - 0.65 + u, zz, 1.0, 0.46, 0.61, "heart"
                        )
                        self.box(
                            x + k + 0.5,
                            height - 0.36 + u,
                            zz + s * 0.061,
                            1.0,
                            0.14,
                            0.66,
                            "slatecap",
                        )
                        if detail:
                            for side in either:
                                self.box(
                                    x + k + 0.5 + 0.25 * side,
                                    height - 0.17 + u,
                                    zz + s * 0.226,
                                    0.27,
                                    0.26,
                                    0.28,
                                    "glaze",
                                )
                    self.box(
                        x,
                        height - 0.86,
                        z + s * (depth - 1.18),
                        2 * half - 4,
                        0.44,
                        0.52,
                        "aged",
                    )
            if a < hip:
                for s in either:
                    end = depth - a - 0.5
                    if end > 0.02:
                        xx = x + s * (edge - 0.25)
                        self.box(xx, height - 0.27, z, 0.50, thick, 2 * end, "greytile")
                        if j == 0:
                            self.box(xx, height - 0.71, z, 0.55, 0.45, 2 * end, "heart")
                    for side in either:
                        xx = x + s * (edge - 0.35)
                        zz = z + side * (depth - a - 0.37)
                        self.box(
                            xx,
                            height + lift - 0.15,
                            zz,
                            0.74,
                            thick + 0.23,
                            0.74,
                            "glaze",
                        )
                        self.box(
                            xx,
                            height + lift + 0.30,
                            zz,
                            0.45,
                            thick + 0.12,
                            0.45,
                            "slatecap",
                        )
            else:
                for s in either:
                    xx = x + s * (edge - 0.21)
                    for side in either:
                        zz = z + side * (depth - a - 0.25)
                        self.box(
                            xx, height - 0.2, zz, 0.42, thick + 0.20, 0.53, "slatecap"
                        )
                        self.box(
                            xx - s * 0.19, height - 0.72, zz, 0.31, 0.65, 0.51, "aged"
                        )
        if kind == "xie":
            # 山墙内收，深色木肋在下方展开。
            for s in either:
                for j in range(ceil(hip * 2), n):
                    edge = depth - j * 0.5
                    base = y + at(j) - 0.57
                    self.box(
                        x + s * (crest_len - 0.95),
                        base,
                        z,
                        0.56,
                        at(j + 1) - at(j) + 0.12,
                        edge * 2,
                        "wall",
                    )
                xx = x + s * (crest_len - 0.57)
                base = y + at(ceil(hip * 2)) - 0.85
                self.box(xx, base, z, 0.4, 0.35, (depth - hip) * 2, "aged")
                self.box(xx, base, z, 0.36, rise - (base - y) - 0.33, 0.41, "cedar")
        if crest_len < 0.67:
            level = y + rise
            for k, (w, h, m) in enumerate(
                [
                    (1.66, 0.37, "glaze"),
                    (1.29, 0.32, "slatecap"),
                    (0.83, 0.62, "bronze"),
                    (0.43, 0.66, "glaze"),
                    (0.22, 0.55, "brassband"),
                ]
            ):
                self.box(x, level, z, w, h, w, m)
                level += h
        else:
            self.box(x, y + rise - 0.19, z, crest_len * 2 + 0.48, 0.57, 0.86, "glaze")
            self.box(
                x, y + rise + 0.38, z, 2 * crest_len + 1.11, 0.23, 0.98, "slatecap"
            )
            for s in either:
                for i in range(4):
                    u = x + s * (crest_len + 0.23 * i - 0.3)
                    self.box(
                        u,
                        y + rise + 0.39 + i * 0.23,
                        z,
                        1.29 - 0.20 * i,
                        0.36,
                        0.78 - i * 0.065,
                        "glaze",
                    )
                self.box(
                    x + s * (crest_len + 0.17),
                    y + rise + 1.27,
                    z,
                    0.67,
                    0.18,
                    0.58,
                    "pale",
                )
        # 翼角与筒瓦同色。
        for dx in either:
            for dz in either:
                for i in range(3):
                    self.box(
                        x + dx * (half - 0.43 + i * 0.29),
                        y + tip + 0.34 + i * 0.26,
                        z + dz * (depth - 0.43 + i * 0.24),
                        0.64 - 0.1 * i,
                        0.4,
                        0.58 - 0.09 * i,
                        "glaze",
                    )

    def plinth(self, x, y, z, w, d, base=0, material="greybrick"):
        self.box(x, base - 0.03, z, w, y - base - 0.18, d, material)
        self.box(x, y - 0.76, z, w + 0.18, 0.17, d + 0.23, "granite")
        self.box(x, y - 0.39, z, w + 0.48, 0.32, d + 0.46, "slab")
        self.box(x, y - 0.125, z, w + 0.52, 0.125, d + 0.51, "yard")

    def stairs(self, x, z, width, y, n, h=0.5, run=0.9):
        for j in range(n):
            u = z - (j + 0.5) * run
            floor_y = y + (j + 1) * h
            self.box(x, y - 0.076, u, width, floor_y - y, run, "greybrick")
            self.box(x, floor_y - 0.214, u + 0.053, width, 0.227, run + 0.10, "yard")
            for side in either:
                a = x + side * (width * 0.5 + 0.36)
                self.box(a, y - 0.15, u, 0.79, floor_y - y + 0.37, run, "stone")
                self.box(a, floor_y + 0.21, u, 0.89, 0.23, run + 0.086, "pale")
                if j == 0 or j == n - 1:
                    self.stone_post(a, floor_y + 0.415, u, 0.82)

    def entry_doors(self, x, y, z, width, h):
        self.box(x, y, z, width, h, 0.21, "onyx")
        for side in either:
            u = x + side * width * 0.264
            self.box(u, y + 0.1, z + 0.145, width * 0.455, h - 0.22, 0.19, "cedar")
            for dy in [0.42, 1.4, h - 1.03]:
                self.box(u, y + dy, z + 0.29, width * 0.43, 0.16, 0.09, "aged")
            leaf_width = width * 0.37
            self.lattice(u, y + 2.5, z + 0.29, leaf_width, h - 3.19, True)
            self.box(x + side * 0.47, y + 1.67, z + 0.35, 0.49, 0.61, 0.12, "bronze")
            self.box(x + side * 0.47, y + 1.82, z + 0.46, 0.26, 0.25, 0.16, "brassband")
            for j in [0, 1, 2]:
                for k in range(4):
                    self.box(
                        u + (k - 1.5) * width * 0.073,
                        y + 0.65 + j * 0.27,
                        z + 0.27,
                        0.09,
                        0.1,
                        0.12,
                        "brassband",
                    )

    def main_hall(self, x, y, z):
        # 五开间共用一座屋顶，外柱退到滴水线内。
        self.plinth(x, y, z, 35, 22, y - 1.66)
        wall = z + 5.65
        self.box(x, y, z - 1.4, 28, 10, 14, "wall")
        self.box(x, y, wall + 0.08, 27.94, 9.73, 0.27, "aged")
        for k in range(-2, 3):
            u = x + k * 5.5
            if k == 0:
                self.entry_doors(u, y, wall + 0.30, 5.39, 8.19)
            else:
                for s in either:
                    pane = u + s * 1.267
                    self.lattice(pane, y + 1.64, wall + 0.26, 2.415, 6.14, lit=True)
                    self.box(pane, y + 0.17, wall + 0.27, 2.45, 1.39, 0.23, "cedar")
                    self.box(pane, y + 0.44, wall + 0.43, 2.06, 0.88, 0.12, "aged")
            for s in either:
                self.box(u, y + 7.96, wall + 0.28, 5.38, 0.18, 0.41, "bluegreen")
                self.box(u, y + 8.26, wall + 0.31, 5.38, 0.42, 0.39, "cedar")
        for k in range(-3, 3):
            xx = x + (k + 0.5) * 5.52
            self.box(xx, y, z + 6.017, 0.47, 9.19, 0.65, "heart")
            self.pillar(xx, y, z + 8.55, 10.07, 1.32)
            if k != 0 and k != -1:
                self.box(xx, y + 8.5, z + 8.55, 1.76, 0.30, 1.41, "aged")
        for side in either:
            xx = x + side * 14.1
            for k in [-1, 0, 1]:
                self.lattice(
                    xx + side * 0.08,
                    y + 2.1,
                    z - 1.33 + 4.32 * k,
                    3.46,
                    5.25,
                    lit=True,
                    side=side,
                )
                self.pillar(x + side * 15.27, y, z - 1.25 + 6.52 * k, 10.08, 1.0)
            self.box(x + side * 14.08, y, z - 1.45, 0.41, 1.13, 14.1, "greybrick")
            self.wooden_rail(x + side * 16.04, y + 0.07, z - 1.48, 16.01, True)
            self.wooden_rail(x + side * 11.43, y + 0.08, z + 10.3, 10.49)
            for d in [5.54, 13.66]:
                self.palace_light(
                    x + side * d, y + 9.71, z + 9.52, 0.94 if d < 7 else 0.77
                )
        for entrance in [-1, 1]:
            self.box(x, y + 8.56, z + 8.46 * entrance, 30.72, 0.33, 1.08, "cedar")
            self.box(x, y + 8.92, z + 8.46 * entrance, 31.77, 0.78, 1.22, "aged")
            self.box(x, y + 9.26, z + 9.17 * entrance, 31.64, 0.25, 0.26, "bluegreen")
        for k in [-2, -1, 0, 1, 2]:
            pillar_tip = x + 5.52 * k
            self.box(pillar_tip, y + 9.72, z + 8.99, 1.9, 0.26, 1.12, "bluegreen")
            self.box(pillar_tip, y + 9.94, z + 9.37, 2.44, 0.29, 0.62, "aged")
            for i in [-1, 0, 1]:
                self.box(
                    pillar_tip + 0.65 * i, y + 9.96, z + 9.98, 0.32, 0.46, 0.93, "cedar"
                )
        self.signboard("青丘祠", x, y + 8.69, z + 9.92, 2.31)
        self.eave_trim(x, y + 10.37, z, 32.36, 18.21)
        self.tiled_roof(x, y + 11.86, z, 19, 12, 8.62)
        for sign in either:
            for j in range(4):
                xx = x + sign * (10.51 - 0.79 * j)
                self.box(xx, y + 20.98, z, 0.47, 0.47 - 0.03 * j, 0.64, "glaze")

    def upper_gallery(self, x, y, z):
        self.plinth(x, y, z, 19, 17, 4)
        self.box(x, y, z, 13, 8.4, 11.7, "wall")
        for s in either:
            for j in [-1, 0, 1]:
                self.lattice(x + j * 4.11, y + 1.35, z + s * 6.28, 3.48, 5.44, lit=True)
                self.pillar(x + s * 7.5, y, z + j * 6.55, 8.21, 1.01)
                self.box(x + s * 6.5, y, z + j * 4, 0.58, 8.35, 0.58, "cedar")
            for k in [-0.5, 0.5]:
                self.pillar(x + k * 4.85, y, z + s * 6.55, 8.21, 0.99)
            self.wooden_rail(x, y + 0.04, z + s * 7.81, 16.4)
        self.eave_trim(x, y + 8.24, z, 16.49, 13.56)
        self.tiled_roof(x, y + 9.63, z, 10, 8, 2.8, "hip")
        self.plinth(x, y + 12.44, z, 15, 12, y + 10, "aged")
        self.box(x, y + 12.44, z, 10, 6.85, 8.47, "cedar")
        for s in either:
            for k in range(-1, 2):
                self.lattice(
                    x + k * 3.13, y + 13.22, z + s * 4.39, 2.69, 4.64, lit=True
                )
                self.lattice(
                    x + s * 5.12, y + 13.22, z + k * 2.81, 2.35, 4.64, lit=True, side=s
                )
            self.wooden_rail(x, y + 12.51, z + s * 5.9, 14.52)
            self.wooden_rail(x + s * 7.03, y + 12.51, z, 11.79, True)
            for g in [-1, -0.34, 0.34, 1]:
                self.pillar(x + g * 6.42, y + 12.49, z + s * 5.34, 6.47, 0.78)
            for v in [-1, 1]:
                self.palace_light(x + s * 6.75, y + 18.66, z + v * 5.7, 0.72)
        self.eave_trim(x, y + 19, z, 13.51, 11.13)
        self.tiled_roof(x, y + 20.36, z, 9, 7.5, 4.96)

    def pavilion(self, x, y, z, scale=1):
        s = scale
        self.plinth(x, y, z, 12 * s, 10 * s, 0)
        for a in either:
            for b in either:
                self.pillar(x + a * 4.65 * s, y, z + b * 3.79 * s, 7.69 * s, 0.91 * s)
            self.wooden_rail(x, y + 0.04, z + a * 4.14 * s, 9.44 * s)
            self.wooden_rail(x + a * 5.1 * s, y + 0.04, z, 7.98 * s, True)
            self.lattice(
                x + a * 3.99 * s,
                y + 1 * s,
                z - 2.55 * s,
                1.41 * s,
                5.92 * s,
                lit=False,
                screen=True,
            )
            self.palace_light(x + a * 3.01 * s, y + 7.5 * s, z + 3.71 * s, 0.88 * s)
            self.box(
                x, y + 6.75 * s, z + a * 3.84 * s, 10.42 * s, 0.43 * s, 0.58 * s, "aged"
            )
        self.box(x, y, z - 3 * s, 5.82 * s, 1.22 * s, 0.75 * s, "aged")
        self.lattice(x, y + 1.06 * s, z - 3.42 * s, 6.16 * s, 5.53 * s, lit=True)
        self.eave_trim(x, y + 7.78 * s, z, 10.51 * s, 8.4 * s)
        self.tiled_roof(
            x, y + 7.78 * s + 1.5, z, round(7 * s), round(7 * s), 4.85 * s, "hip"
        )

    def water_gallery(self, x0, x1, y, z):
        count = round((x1 - x0) / 4.83)
        run = x1 - x0
        x = (x0 + x1) / 2
        self.box(x, y - 0.7, z, run + 0.72, 0.73, 5.97, "aged")
        self.box(x, y - 0.67, z + 2.81, run + 0.83, 0.30, 0.61, "granite")
        for k in range(count + 1):
            u = x0 + k * run / count
            for side in either:
                self.plinth(u, y - 0.47, z + side * 2.05, 0.98, 1.04, 0)
                self.pillar(u, y, z + side * 2.05, 4.92, 0.68)
            if k < count:
                a = u + run / count * 0.5
                self.wooden_rail(a, y + 0.03, z + 2.62, run / count - 0.02)
                self.lattice(
                    a,
                    y + 0.79,
                    z - 2.02,
                    run / count - 0.32,
                    3.48,
                    lit=k % 3 != 1,
                    screen=k % 3 == 1,
                )
        self.eave_trim(x, y + 4.93, z, run + 0.32, 4.48)
        self.tiled_roof(x, y + 6.39, z, round(run / 2) + 1, 3.5, 1.78, "gable", False)

    def horsewall(self, x, y, z, w, height):
        # 临湖一面做白墙黑瓦的马头墙。
        self.box(x, y, z, w, height, 1.0, "wall")
        self.box(x, y, z + 0.12, w + 0.15, 1.23, 1.16, "greybrick")
        self.box(x, y + 1.16, z + 0.17, w + 0.17, 0.21, 1.24, "slab")
        for side in either:
            for k in range(3):
                u = x + side * w * (k + 0.5) / 6
                h = height + 1.17 * (3 - k)
                self.box(u, y + height, z, w / 6, h - height + 0.07, 1, "wall")
                self.box(u, y + h, z, w / 6 + 0.18, 0.21, 1.15, "slab")
                self.box(u, y + h + 0.21, z, w / 6 + 0.42, 0.27, 1.4, "greytile")
                self.box(u, y + h + 0.48, z, w / 6 + 0.54, 0.23, 0.85, "slatecap")
                self.box(
                    u + side * (w / 12 - 0.13),
                    y + h + 0.48,
                    z,
                    0.72,
                    0.42,
                    0.81,
                    "glaze",
                )
            self.lattice(
                x + side * w * 0.22, y + 2.1, z + 0.56, w * 0.29, 3.55, lit=False
            )

    def bronze_ding(self, x, y, z):
        # 铜鼎的腹部逐层收口，两侧各立一耳。
        self.box(x, y, z, 5.08, 0.18, 3.83, "granite")
        self.box(x, y + 0.19, z, 4.75, 0.18, 3.53, "pale")

        def band(h, r, t, m):
            n = max(5, round(r * 9))
            step = 2 * r / n
            for i in range(n):
                v = (i + 0.5) * step - r
                width = 2 * sqrt(max(0.001, r * r - v * v))
                self.box(x, y + h, z + v, width, t, step, m)

        for dx, dz in [(-0.78, 0.59), (0.78, 0.59), (0, -1.0)]:
            for i in range(6):
                t = i / 5
                self.box(
                    x + dx * (1.39 - t * 0.45),
                    y + 0.38 + 0.162 * i,
                    z + dz * (1.2 - 0.2 * t),
                    0.32 + 0.08 * t,
                    0.173,
                    0.38,
                    "patinated",
                )
            self.box(x + dx * 1.36, y + 0.38, z + dz * 1.19, 0.52, 0.17, 0.52, "bronze")
            self.box(x + dx * 1.04, y + 1.24, z + dz, 0.47, 0.2, 0.47, "brassband")
        for h, r, t, m in [
            (1.23, 0.88, 0.14, "bronze"),
            (1.37, 1.18, 0.23, "patinated"),
            (1.60, 1.38, 0.28, "patinated"),
            (1.88, 1.46, 0.09, "brassband"),
            (1.97, 1.51, 0.43, "patinated"),
            (2.4, 1.48, 0.083, "brassband"),
            (2.48, 1.33, 0.19, "patinated"),
            (2.65, 1.57, 0.18, "bronze"),
            (2.83, 1.64, 0.12, "brassband"),
            (2.95, 1.51, 0.09, "patinated"),
            (3.04, 1.31, 0.05, "coal"),
        ]:
            band(h, r, t, m)
        for side in either:
            for u in [1.2, 1.66]:
                self.box(x + side * u, y + 2.83, z, 0.156, 0.83, 0.43, "bronze")
            self.box(x + side * 1.425, y + 3.59, z, 0.633, 0.16, 0.45, "brassband")
        for i in range(18):
            phi = tau * i / 18
            self.box(
                x + cos(phi) * 1.52,
                y + 2.02,
                z + sin(phi) * 1.52,
                0.21,
                0.32,
                0.19,
                "bronze",
            )
            self.box(
                x + cos(phi) * 1.59,
                y + 2.105,
                z + sin(phi) * 1.59,
                0.117,
                0.135,
                0.123,
                "brassband",
            )
        for k in [-1, 0, 1]:
            self.box(x + k * 0.29, y + 3.1, z, 0.06, 0.93, 0.06, "aged")
            self.box(x + k * 0.29, y + 4.03, z, 0.067, 0.081, 0.063, "lamp")

    def relief(self, x, y, z):
        # 将九尾奔狐的轮廓逐层切片，紧贴青石照壁。
        def carve(points, mat="pale", offset=0.0):
            lo = floor(min(b for a, b in points) * 32)
            hi = ceil(max(b for a, b in points) * 32)
            for j in range(lo, hi):
                v = (j + 0.5) / 32
                crossings = []
                for (a, b), (c, d) in zip(points, points[1:] + points[:1]):
                    if (b <= v < d) or (d <= v < b):
                        crossings.append(a + (c - a) * (v - b) / (d - b))
                crossings.sort()
                for p, q in zip(crossings[::2], crossings[1::2]):
                    if q - p < 0.01:
                        continue
                    self.box(
                        x + (p + q) / 2,
                        y + v - 0.015625,
                        z + offset,
                        q - p,
                        0.032,
                        0.126,
                        mat,
                    )

        def stroke_line(u, v, length, height, mat):
            self.box(x + u, y + v, z + 0.06, length, height, 0.08, mat)

        self.box(x, y - 1.963, z - 0.32, 15.28, 3.92, 0.38, "slab")
        self.box(x, y - 1.827, z - 0.186, 14.95, 3.654, 0.32, "stoneink")
        for s in either:
            self.box(x, y + 1.72 * s, z - 0.011, 14.68, 0.055, 0.09, "pale")
            self.box(x + s * 7.27, y - 1.73, z - 0.011, 0.068, 3.49, 0.09, "pale")
        # 明月和卷云与狐尾使用同种浅色石材。
        for j in range(35):
            dy = (j - 17) / 32.0
            half = sqrt(max(0.0, 0.54**2 - dy**2))
            if half > 0.004:
                stroke_line(-6.21, 0.82 + dy, half * 2, 0.032, "marble")
        for j in range(3):
            stroke_line(
                -6.33 + j * 0.29, -0.01 - j * 0.17, 1.39 + 0.14 * j, 0.053, "slab"
            )
        for u, v, a in [(6.31, 0.73, 1.0), (5.89, -1.26, 0.72), (-6.34, -1.07, 0.62)]:
            stroke_line(u, v, a * 1.46, 0.049, "pale")
            stroke_line(u + 0.11, v + 0.13, a, 0.065, "slab")
            for j in range(10):
                phi = j / 9 * pi
                stroke_line(
                    u - 0.056 + 0.22 * a * cos(phi),
                    v + 0.09 + 0.263 * a * sin(phi),
                    0.122,
                    0.087,
                    "pale",
                )
        for k in range(9):
            f = (k - 4) / 4
            reach = 6.62 - 2.1 * abs(f) ** 1.8 + (0.37 if k % 2 else -0.26)
            a, b = [], []
            for j in range(45):
                t = j / 44
                u = -1.45 + reach * t
                v = (
                    0.24
                    + f * 1.36 * (1 - (1 - t) ** 3.8)
                    - 0.19 * t
                    + 0.243 * sin(t * 6.56 + f * 0.35) * t
                )
                v += 0.101 * t**4 * sin(2.38 * k)
                thickness = (0.123 - 0.018 * abs(f)) * (sin(pi * t) ** 0.77) + 0.013 * (
                    1 - t
                )
                a.append((u, v + thickness))
                b.append((u, v - thickness))
            carve(a + b[::-1], "pale" if k % 2 else "marble", 0.017 * k)

        carve(
            [
                (-1.75, 0.38),
                (-0.92, 0.28),
                (-0.25, -0.39),
                (0.25, -0.64),
                (0.73, -1.11),
                (0.34, -1.03),
                (-0.37, -0.76),
                (-1.1, -0.56),
                (-1.98, -0.24),
            ],
            "slab",
            0.17,
        )
        carve(
            [
                (-3.35, 0.12),
                (-3.5, -0.62),
                (-3.18, -1.08),
                (-3.63, -1.45),
                (-3.19, -1.39),
                (-2.91, -1.06),
                (-3.02, -0.4),
                (-2.63, -0.15),
            ],
            "slab",
            0.17,
        )
        carve(
            [
                (-5.31, 0.35),
                (-4.67, 0.61),
                (-4.38, 0.83),
                (-4.33, 0.89),
                (-4.44, 1.41),
                (-3.98, 1.03),
                (-3.46, 1.51),
                (-3.57, 0.84),
                (-2.84, 0.68),
                (-3.16, 0.5),
                (-2.64, 0.39),
                (-2.27, 0.4),
                (-1.83, 0.64),
                (-1.22, 0.67),
                (-0.89, 0.58),
                (-0.65, 0.34),
                (-0.45, 0.15),
                (-0.85, -0.24),
                (-1.32, -0.78),
                (-0.45, -1.12),
                (-0.19, -1.48),
                (-0.77, -1.4),
                (-2.02, -0.84),
                (-1.82, -0.23),
                (-2.31, -0.07),
                (-2.67, -0.07),
                (-3.2, -0.38),
                (-3.73, -0.38),
                (-4.61, -1.05),
                (-5.61, -1.28),
                (-5.45, -1.04),
                (-4.84, -0.9),
                (-4.07, -0.16),
                (-4.27, -0.12),
                (-4.11, 0.19),
                (-4.72, 0.18),
            ],
            "marble",
            0.181,
        )
        carve([(-4.61, 0.58), (-4.01, 0.73), (-4.16, 0.577)], "ink", 0.29)
        carve([(-5.34, 0.37), (-5.11, 0.465), (-5.14, 0.297)], "ink", 0.30)
        carve(
            [
                (-4.08, 0.34),
                (-3.53, 0.49),
                (-3.81, 0.25),
                (-3.53, 0.275),
                (-3.93, -0.115),
            ],
            "slab",
            0.28,
        )
        carve([(-3.93, 0.911), (-3.6, 1.31), (-3.74, 0.83)], "slab", 0.22)

        for i in range(4):
            stroke_line(-3.4 + 1.72 * i, -1.59, 1.25, 0.045, "slab")

    def garden_wall(self, x, y, z, w):
        self.plinth(x, y, z, w, 1.2, 0)
        self.box(x, y, z, w, 5.6, 1.01, "wall")
        self.box(x, y, z, w + 0.07, 1.08, 1.14, "greybrick")
        self.box(x, y + 5.5, z, w + 0.15, 0.24, 1.32, "slab")
        self.box(x, y + 5.74, z, w + 0.3, 0.26, 1.62, "greytile")
        self.box(x, y + 5.992, z, w + 0.36, 0.21, 0.97, "slatecap")
        self.box(x, y + 6.202, z, w + 0.45, 0.22, 0.54, "glaze")
        self.relief(x, y + 3.27, z + 0.88)

    def pine_tree(self, x, y, z, h, bend):
        p = (x, y, z)
        for t, r in [
            (0.31, 0.06),
            (0.47, 0.47),
            (0.59, 0.38),
            (0.81, 0.87),
            (0.93, 0.90),
        ]:
            q = (x + round(bend * r), y + round(t * h), z + round(1.56 * sin(t * 5)))
            self.stroke(p, q, 2 if h >= 10 and t < 0.68 else 1, BARK)
            p = q
        for k in range(6):
            a = k * 2.43
            s = 0.41 + k * 0.105
            radius = (1.0 - s * 0.57) * h * 0.58
            u = round(x + bend * s + cos(a) * radius)
            v = round(z + sin(a) * radius * 0.72)
            cy = round(y + h * s)
            self.stroke((x + round(bend * s), cy - 1, z), (u, cy + 1, v), 1, BARK)
            r = max(1, round(h * (0.34 - 0.113 * s)))
            self.fill(u - r, cy + 1, v - 1, 2 * r + 1, 1, 3, PINE)
            self.fill(u - r + 1, cy + 1, v - 2, 2 * r - 1, 1, 5, PINE)
            self.fill(u - r + 1, cy + 2, v - 1, 2 * r - 1, 1, 3, LEAF)
        self.fill(p[0] - 2, p[1] + 1, p[2] - 1, 5, 1, 3, LEAF)
        self.fill(p[0] - 1, p[1] + 2, p[2] - 1, 3, 1, 3, LEAF)

    def rushes(self, x, y, z, n, spread):
        for k in range(n):
            u, v = (
                x + self.garden_rng.uniform(-spread, spread),
                z + self.garden_rng.uniform(-0.59, 0.59),
            )
            h = self.garden_rng.uniform(0.52, 1.41)
            self.box(u, y, v, h * 0.91, h, h * 0.81, BLOOM if k % 3 == 0 else GRASS)

    def pond(self, x, z, rx, rz):
        for i in range(43):
            u, v = (
                x + self.garden_rng.gauss(0, rx * 0.58),
                z + self.garden_rng.gauss(0, rz * 0.58),
            )
            if u * u + v * v < 91.15**2:
                continue
            w = self.garden_rng.uniform(0.49, 1.21)
            self.box(u, self.garden_rng.uniform(0.018, 0.05), v, w, 0.043, w, LOTUS)
            if i % 5 == 1:
                self.box(u, 0.1, v, w * 0.76, w * 0.62, w * 0.76, SHIMMER)
            if i % 8 == 2:
                self.box(
                    u, -0.1, v, 1.0, self.garden_rng.uniform(0.61, 1.39), 0.86, REED
                )

    def cliff(self, x, y, z, height, width):
        # 太湖石主峰旁配一座矮峰。
        for j in range(height):
            t = j / height
            u = x + round(0.29 * width * sin(4.1 * t))
            w = max(1, round(width * (1.0 - t * 0.39 + sin(t * 7.4 + 0.46) * 0.14)))
            d = max(1, round(0.75 * width * (1 - 0.31 * t)))
            self.fill(u - w // 2, y + j, z - d // 2, w, 1, d, CLIFF)
            if j > 1 and j < height - 2 and j % 3:
                self.fill(u - w // 2, y + j, z + d // 2, 1, 1, 1, SHALE)
            if j == height - 1:
                self.fill(u - w // 2, y + j, z - d // 2, max(1, w - 1), 1, d, MOSS)
        self.fill(x - width // 2 - 1, y, z, 2, max(1, round(height * 0.64)), 2, SHALE)
        self.fill(x + width // 2, y, z - 1, 2, max(1, round(height * 0.51)), 2, CLIFF)

    def shrine(self):
        # 正殿靠山，西廊和临水白墙围出偏院。
        original = self.blocks[-139 + R : -75 + R, 0:36, R + 5 : R + 95]
        original[(original >= BARK) & (original <= TRAIL)] = 0
        self.grade(9, 92, -139, -90, 0)
        self.grade(29, 87, -94, -78, 0)
        self.grade(19, 89, -138, -105, 4)
        self.grade(25, 68, -128, -100, 6)
        self.grade(61, 87, -134, -108, 10)
        self.grade(12, 25, -130, -116, 6)
        self.grade(13, 26, -137, -126, 10)
        self.grade(69, 88, -139, -129, 15)
        self.plinth(48, 5.0, -103.5, 43, 23, 0)
        self.plinth(48, 6.85, -115, 38.0, 27.0, 4.45)
        self.plinth(48, 5.0, -95.5, 30, 9, 0)
        self.stairs(48, -83.2, 12, 0, 10, 0.5, 0.84)
        self.stairs(48, -95.86, 10.5, 5.0, 7, 0.5, 1.04)
        for s in either:
            self.stone_rail(48 + s * 10.88, 5.04, -91.35, 7.05, s=0.87)
            if s < 0:
                self.stone_rail(48 + s * 16.6, 5.03, -92.47, 6.81, s=0.81)
            self.stone_rail(48 + s * 12.53, 6.86, -101.75, 11.69, s=0.82)
        self.bronze_ding(48, 5.06, -94.11)
        self.main_hall(48, 8.5, -114)
        self.upper_gallery(75, 13.37, -120)
        self.plinth(74.5, 5.0, -101, 23.5, 21.0, 0)
        # 从上层台阶通到照壁正面。
        self.plinth(71, 5.0, -89, 24, 5, 0)
        self.horsewall(78.0, 5.09, -102, 16.34, 7.2)
        self.tiled_roof(78.0, 12.5, -109.5, 7.5, 6, 3.3, "gable", False)
        self.garden_wall(72.61, 5.0, -91.33, 17.46)
        self.water_gallery(11.5, 32.5, 4.0, -104)
        self.pavilion(11.0, 4.0, -103)
        self.plinth(21.2, 3.18, -111.0, 10.0, 9.0, 0)
        self.horsewall(23, 4.4, -116, 15.0, 6.8)
        self.tiled_roof(23, 11.73, -123.0, 7.0, 6.0, 3.08, "gable", False)
        for x, z, w, h in [
            (26, -98, 6, 3),
            (30, -94, 4, 5),
            (66, -89, 5, 4),
            (75, -86, 5, 4),
            (83, -88, 5, 7),
            (89, -94, 5, 5),
            (6, -103, 4, 4),
            (17, -99, 3, 3),
        ]:
            self.boulder(x, 0, z, w, h)
        self.cliff(28, 1, -96, 9, 4)
        self.cliff(31, 2, -96, 5, 3)
        self.cliff(82, 3, -90, 10, 4)
        self.cliff(78, 2, -86, 5, 4)
        self.cliff(87, 2, -91, 7, 4)
        self.pine_tree(28, 4, -96, 10, -2)
        self.pine_tree(66, 4, -97, 10, 2)
        self.pine_tree(85, 6, -90, 13, 2)
        self.pine_tree(13, 10, -123, 18, -5)
        self.flower_tree(14, 4, -118, 14, -0.27, True)
        self.flower_tree(89, 4, -88, 12, -0.19, True)
        self.flower_tree(20, 5, -114, 10, -0.10)
        for x, z, h in [
            (5, -107, 9),
            (7, -116, 12),
            (26, -135, 13),
            (83, -105, 15),
            (91, -116, 12),
        ]:
            if self.surface(x, z) < 3:
                self.boulder(x, 0, z, 4, 4)
            self.flower_tree(x, max(4, self.surface(x, z)), z, h, -0.06)
        for lo, hi, z0, z1, height in [
            (4, 18, -110, -96, 18),
            (17, 32, -108, -100, 13),
            (30, 67, -128, -102, 32),
            (66, 84, -128, -111, 42),
            (65, 87, -109, -100, 16),
        ]:
            court = self.blocks[R + z0 : R + z1, 4:height, R + lo : R + hi]
            court[(court >= BARK) & (court <= TRAIL)] = 0
        for k in range(18):
            x = 88 + self.garden_rng.randrange(4, 20)
            z = -125 + self.garden_rng.randrange(28)
            if self.surface(x, z) < 8:
                self.boulder(x, 0, z, 6, 7)
        for u, v in [(22, -96), (35, -89), (58, -86), (69, -84)]:
            self.pond(u, v, 3.9, 1.32)
        for u, v in [(73, -87), (33, -94), (28, -95), (68, -88), (84, -88)]:
            for k in range(10):
                dx, dz = (
                    round(u + self.garden_rng.gauss(0, 2)),
                    round(v + self.garden_rng.gauss(0, 0.8)),
                )
                soil = self.blocks[dz + R, :, R + dx]
                y = np.nonzero((soil == CAP) | (soil == MOSS))[0]
                if len(y):
                    self.rushes(dx + 0.51, int(y[-1]) + 1, dz + 0.5, 3, 0.28)

    def octagonal_window(self, x, y, z, w, h):
        # 漏窗的四角切斜，用方格窗棂收边。
        for s in either:
            self.box(x + s * (w * 0.5 + 0.26), y - h / 2, z, 0.5, h, 0.99, "wall")
            self.box(x + s * w * 0.5, y - h / 2, z + 0.16, 0.17, h, 0.69, "slab")
            self.box(x, y + s * h * 0.5 - 0.095, z + 0.14, w + 0.25, 0.19, 0.73, "pale")
            for t in either:
                for k in range(7):
                    self.box(
                        x + s * (w * 0.5 - 0.50 + 0.076 * k),
                        y + t * (h * 0.50 - 0.085 - 0.076 * k) - 0.05,
                        z + 0.23,
                        0.17,
                        0.17,
                        0.53,
                        "slab",
                    )
        for k in [-1, 0, 1]:
            v = x + k * w * 0.25
            self.box(v, y - h / 2, z + 0.07, 0.075, h, 0.14, "aged")
            self.box(x, y + k * h * 0.25, z + 0.09, w, 0.067, 0.14, "aged")
            for j in [-1, 0, 1]:
                b = y + j * h * 0.25
                for s in either:
                    self.box(
                        v + s * 0.17, b - 0.168, z + 0.14, 0.054, 0.34, 0.13, "aged"
                    )
                    self.box(v, b + s * 0.17, z + 0.14, 0.34, 0.057, 0.13, "aged")

    def round_gate(self, z):
        radius = 4.29
        outside = radius + 0.50
        centre = 6.03
        n = 108
        step = outside * 2 / n
        for j in range(n):
            dy = (j + 0.5) * step - outside
            h = centre + dy - step * 0.5
            r = [
                round(64 * sqrt(max(0, q * q - dy * dy))) / 64
                for q in (radius, radius + 0.093, radius + 0.4, outside)
            ]
            for side in either:

                def layer(a, b, d, mat, side=side, h=h):
                    if b - a > 0.01:
                        self.box(side * (a + b) * 0.5, h, z, b - a, step, d, mat)

                layer(r[0], r[1], 1.29, "slab")
                layer(r[1], r[2], 1.165, "stone")
                layer(r[2], r[3], 1.244, "pale")
                layer(r[3], 5.515625, 1.0, "wall")
        self.box(0, 0, z, 11.04, centre - outside, 1.0, "greybrick")
        self.box(0, centre + outside, z, 11.04, 11.84 - (centre + outside), 1.0, "wall")

        self.box(-9, 0, z, 6.98, 4.51, 1.0, "wall")
        self.box(-9, 7.8, z, 6.98, 4.04, 1.0, "wall")
        self.box(-10.42, 4.51, z, 4.17, 3.3, 1.0, "wall")
        self.box(-5.67, 4.51, z, 0.34, 3.3, 1.0, "wall")
        self.octagonal_window(-6.99, 6.15, z, 2.5, 3.19)
        self.box(9.0, 0, z, 6.98, 11.84, 1.0, "wall")
        for s in either:
            self.box(s * 8.71, 1.87, z, 7.63, 1.46, 1.13, "greybrick")
            self.box(s * 8.71, 3.33, z, 7.72, 0.16, 1.24, "pale")
            self.box(s * 12.27, 0, z, 0.74, 12.25, 1.4, "slab")
        # 月洞门外侧门墩刻地名。
        xx = 5.99
        self.box(xx, 4.03, z + 0.56, 1.52, 4.89, 0.21, "stone")
        self.box(xx, 4.13, z + 0.66, 1.39, 4.69, 0.28, "pale")
        self.box(xx, 4.20, z + 0.79, 1.22, 4.53, 0.073, "marble")
        self.letters("青丘月泽", xx, 6.55, z + 0.839, 1.026, vertical=True)
        self.box(xx - 0.34, 4.37, z + 0.842, 0.17, 0.18, 0.04, "red")
        self.box(0, 11.78, z, 25.15, 0.30, 1.56, "granite")
        self.tiled_roof(0, 12.56, z, 13, 1.5, 0.45, "gable", False)
        self.box(7.2, 4.73, z - 0.557, 2.83, 3.18, 0.16, "pale")
        self.box(7.2, 4.85, z - 0.707, 2.53, 2.94, 0.19, "stoneink")
        for j in range(-2, 3):
            for k in range(-2, 3):
                if abs(k) + abs(j) > 3:
                    continue
                self.box(
                    7.2 + 0.44 * j,
                    6.29 + 0.42 * k,
                    z - 0.81,
                    0.145,
                    0.14,
                    0.087,
                    "slab",
                )
        self.box(7.2, 5.07, z - 0.81, 0.112, 2.54, 0.16, "granite")
        self.box(7.2, 6.26, z - 0.81, 2.04, 0.12, 0.16, "granite")

    def bamboo(self, x, y, z, height, drift):
        n = max(2, round(height * 9))
        for i in range(n):
            t = i / n
            u = x + drift * t * t * 0.72
            level = y + t * height
            girth = 0.073 + 0.029 * (1.0 - t)
            self.box(u, level, z, girth, height / n + 0.028, girth, "pole")
            if i % 10 == 0:
                self.box(u, level, z, girth + 0.037, 0.047, girth + 0.033, "sprig")
            if i >= n - 3 or (i % 5 == 0 and t > 0.36):
                sign = self.garden_rng.choice(either)
                width = self.garden_rng.uniform(0.65, 1.21)
                self.box(
                    u + sign * width * 0.34,
                    level - 0.21,
                    z,
                    width,
                    0.67,
                    width * 0.32,
                    LEAF_CARD,
                )

    def plum_bough(self):
        z = 100.82

        def twig(points, width):
            for i, ((a, b), (c, d)) in enumerate(pairwise(points)):
                n = max(2, ceil(max(abs(a - c), abs(b - d)) / 0.042))
                for j in range(n):
                    t = j / n
                    dia = max(0.051, width * (1.0 - 0.73 * (i + t) / (len(points) - 1)))
                    self.box(
                        a + (c - a) * t,
                        b + (d - b) * t,
                        z,
                        0.079 + dia * 0.45,
                        dia,
                        dia,
                        "aged",
                    )

        twig(
            [
                (9.1, 4.31),
                (8.2, 6.33),
                (8.3, 7.47),
                (7.35, 8.42),
                (6.42, 8.41),
                (5.69, 8.82),
                (4.89, 8.63),
                (4.19, 8.71),
                (3.66, 8.53),
                (3.19, 8.66),
            ],
            0.21,
        )
        twig([(5.7, 8.82), (5.46, 9.09), (4.81, 9.34), (4.27, 9.21)], 0.102)
        twig([(4.15, 8.71), (3.87, 8.24), (3.72, 8.21), (3.33, 8.05)], 0.104)
        twig([(4.83, 8.63), (4.50, 9.04), (4.02, 9.2), (3.48, 9.12)], 0.084)
        twig([(3.67, 8.55), (3.38, 8.87), (2.96, 8.91), (2.56, 9.28)], 0.071)
        for i, (x, y) in enumerate(
            [
                (5.59, 8.92),
                (5.18, 8.71),
                (4.75, 8.8),
                (4.26, 8.64),
                (4.47, 9.10),
                (3.33, 8.6),
                (3.01, 8.93),
                (3.76, 8.29),
                (3.39, 8.13),
                (3.57, 9.11),
            ]
        ):
            r = 0.078 + 0.019 * cos(i)
            for k in range(5):
                a = k * tau / 5 + i * 0.48
                self.box(
                    x + cos(a) * r,
                    y + sin(a) * r,
                    z + 0.067,
                    0.103,
                    0.10,
                    0.116,
                    "marble",
                )
            self.box(x, y + 0.009, z + 0.13, 0.075, 0.071, 0.079, "gilt")
            if i % 2 == 1:
                self.box(x + 0.16, y + 0.11, z + 0.094, 0.086, 0.109, 0.091, "pale")

    def landing(self):
        # 透过月洞门能看见湖心。
        previous = self.blocks[R + 86 : R + 121, :32, R - 15 : R + 16]
        previous[(previous >= BARK) & (previous <= TRAIL)] = 0
        self.grade(-13, 13, 91, 111, 0)
        self.grade(-13, 13, 100, 110, 3)
        self.grade(-8, 8, 110, 119, 5)
        self.grade(-6, 8, 119, 132, 6)
        self.grade(8, 17, 123, 131, 6)
        for n in range(14):
            self.box(3.82 + n, 6.0, 127.55, 1.01, 0.24, 4.99, "yard")
        for n in range(7):
            self.box(0, 6.0, 123.34 + n, 6.62, 0.24, 1.0, "yard")
        for n in range(9):
            self.fill(1 - n, 6, 131, 1, 6, 4, CAP if n % 3 else CLIFF)
        self.pine_tree(4, 6, 131, 10, -4)
        for i in range(31):
            z = 92.5 + i
            y = 0.5 + min(8, max(0, i - 1) // 2) * 0.5 + max(0, (i - 23) // 2) * 0.5
            half = 3.15 if i < 6 else 2.78 if i < 11 else 3.3
            self.fill(-ceil(half), max(0, int(y) - 1), int(z), 2 * ceil(half), 12, 1, 0)
            self.box(0, -0.17, z, 2 * half, y + 0.13, 1, "greybrick")
            self.box(0, y - 0.1875, z, 2 * half, 0.1875, 1.0, "yard")
            for s in either:
                self.box(s * (half + 0.19), -0.21, z, 0.4, y + 0.29, 1.0, "granite")
                self.box(s * (half + 0.19), y + 0.08, z, 0.45, 0.111, 1.0, "pale")
        self.round_gate(98.41)
        for side in either:
            self.plinth(side * 8.95, 2.47, 97.37, 6.86, 3.68, 0, "greybrick")
            for u in range(4, 11):
                yy = 2 + int(u > 8)
                self.fill(u * side, 0, 100, 1, yy, 11, CLIFF)
                self.fill(u * side, yy, 100, 1, 1, 10, CAP)
            for x, z in [(7, 95), (9, 93), (12, 96)]:
                self.boulder(x * side, 0, z, 3, 2)
            self.pond(side * 5.89, 93, 2.0, 1.24)
            self.flower_tree(side * 14, 3, 97, 12, -side * 0.052, True)
        for k in range(5):
            self.bamboo(
                self.garden_rng.uniform(-7.58, -6.92),
                3.76,
                self.garden_rng.uniform(100.14, 100.42),
                self.garden_rng.uniform(2.83, 5.43),
                self.garden_rng.uniform(0.47, 1.33),
            )
        self.bamboo(-5.54, 3.76, 100.52, 5.12, 1.28)
        self.bamboo(-5.17, 3.76, 100.62, 4.31, 0.6)

        self.rushes(6.61, 3.68, 100.51, 11, 1.28)

        self.rushes(-5.37, 3.68, 101.46, 15, 1.44)
        self.cliff(10, 3, 102, 5, 3)
        self.cliff(-11, 4, 100, 3, 4)
        self.pine_tree(12, 5, 102, 9, -4)
        self.pine_tree(-12, 4, 98, 10, -3)
        # 门洞两侧都留出净空。
        for z in range(86, 109):
            opening = 13 if z < 100 else 11
            layer = self.blocks[z + R, 5:24, R - opening : R + opening]
            layer[(layer >= BARK) & (layer <= TRAIL)] = 0
        for side in either:
            self.box(side * 8.88, 0.05, 98.42, 7, 2.47, 1.03, "greybrick")
            self.box(side * 8.8, 2.55, 97.83, 6.8, 0.22, 0.36, "slab")
        # 墙内留出摆台、石边和竹窗。
        for side in either:
            self.box(side * 6.72, 3.125, 101.66, 5.69, 0.53, 3.88, "greybrick")
            self.box(side * 6.72, 3.62, 101.66, 5.8, 0.115, 3.97, "slab")
            self.box(side * 6.72, 3.725, 101.66, 5.45, 0.112, 3.72, "lichen")
        self.box(-7.04, 8.03, 97.74, 0.16, 0.16, 1.03, "aged")
        self.box(-7.04, 7.57, 97.35, 0.102, 0.53, 0.087, "aged")
        self.palace_light(-7.04, 7.53, 97.35, 0.71)
        self.plum_bough()
        reed_line = [(-6.67, 94.5), (6.82, 94.19)]
        for x, z in reed_line:
            for i in range(18):
                self.box(
                    x + self.garden_rng.uniform(-1.2, 1.2),
                    -0.03,
                    z + self.garden_rng.uniform(-0.7, 0.8),
                    0.83,
                    1.14,
                    0.83,
                    REED,
                )

    def willow(self, x, y, z, h, dir):
        self.stroke((x, y - 1, z), (x + dir, y + round(0.5 * h), z), 2, BARK)
        crown = (x + dir * 2, y + round(0.7 * h), z)
        self.stroke((x + dir, y + round(0.44 * h), z), crown, 1, BARK)
        for k in range(7):
            phi = k * 2.403
            u, v = (
                x + dir * 2 + round(h * 0.37 * cos(phi)),
                z + round(h * 0.37 * sin(phi)),
            )
            yy = round(y + h * (0.73 + 0.21 * self.garden_rng.random()))
            self.stroke(crown, (u, yy, v), 1, BARK)
            self.fill(u - 3, yy, v - 2, 7, 1, 4, LEAF, "empty")
            self.fill(u - 2, yy + 1, v - 1, 5, 1, 3, LEAF, "empty")
            for i in range(11):
                a = u + self.garden_rng.uniform(-2.62, 3.42)
                b = v + self.garden_rng.uniform(-1.87, 2.16)
                w = self.garden_rng.uniform(0.84, 1.86)
                fall = self.garden_rng.uniform(h * 0.17, h * 0.58)
                self.box(a, yy + 0.26 - fall, b, w, fall, w, WILLOW)

    def arch_crossing(self, x, z):
        # 三孔石拱从桥心向桥台逐渐降低。
        def crown(pos):
            return 4.0 + 0.25 * round(
                10.7 * max(0, cos(min(1.0, abs(pos) / 19) * pi * 0.5)) ** 1.26
            )

        for j in range(-84, 84):
            u = (j + 0.5) * 0.25
            level = crown(u)
            v = z + u
            floor_y = 0
            border = 0
            for center, rad, rise in [
                (0, 6.2, 4.85),
                (-11.46, 3.68, 2.74),
                (11.46, 3.68, 2.74),
            ]:
                dx = u - center
                if abs(dx) < rad:
                    floor_y = 0.56 + rise * sqrt(max(0.0, 1.0 - (dx / rad) ** 2))
                if abs(dx) < rad + 0.63:
                    border = 0.56 + (rise + 0.6) * sqrt(
                        max(0.0, 1.0 - (dx / (rad + 0.63)) ** 2)
                    )
            self.box(
                x, floor_y - 0.16, v, 5.48, level - floor_y + 0.17, 0.25, "greybrick"
            )
            self.box(x, level - 0.12, v, 5.95, 0.19, 0.25, "yard")
            for side in either:
                if border:
                    self.box(
                        x + side * 2.78,
                        floor_y - 0.16,
                        v,
                        0.19,
                        border - floor_y + 0.16,
                        0.25,
                        "pale",
                    )
                    self.box(
                        x + side * 2.80, border - 0.03, v, 0.185, 0.14, 0.25, "slab"
                    )
                self.box(x + side * 2.76, level - 0.45, v, 0.61, 0.24, 0.25, "granite")
                self.box(x + side * 2.76, level - 0.21, v, 0.66, 0.37, 0.25, "pale")
                self.box(x + side * 2.65, level + 0.14, v, 0.34, 0.18, 0.25, "slab")
                self.box(x + side * 2.65, level + 0.33, v, 0.222, 0.18, 0.25, "pale")
                self.box(x + side * 2.65, level + 1.11, v, 0.31, 0.23, 0.25, "pale")
        for s in either:
            for k in range(-7, 8):
                t = k * 2.98
                a = x + s * 2.65
                self.stone_post(a, crown(t) + 0.13, z + t, 0.78)
                if k < 7:
                    pos = t + 1.49
                    base = crown(pos)
                    self.box(a, base + 0.42, z + pos, 0.28, 0.73, 1.42, "slab")
                    self.box(a, base + 0.53, z + pos, 0.30, 0.49, 1.14, "pale")
                    for b in either:
                        self.box(
                            a,
                            crown(pos + b * 0.94) + 0.38,
                            z + pos + b * 0.94,
                            0.21,
                            0.8,
                            0.17,
                            "pale",
                        )
                if abs(k) == 6:
                    self.box(x, -0.116, z + t, 6.71, crown(t) - 0.37, 2.91, "stone")
            for center in [-11.46, 0, 11.46]:
                w = 0.87 if not center else 1.27
                h = 5.5 if not center else 3.43
                self.box(x + 2.92 * s, h - 0.41, z + center, 0.33, 0.89, w, "slab")
                self.box(
                    x + 3.08 * s, h - 0.16, z + center, 0.31, 0.46, w * 0.66, "pale"
                )

    def footbridge(self):
        original = self.blocks[R - 30 : R + 22, :26, R + 88 : R + 149]
        original[(original >= BARK) & (original <= TRAIL)] = 0
        self.grade(91, 146, -26, 19, 0)
        self.grade(98, 134, -30, -21, 4)
        self.grade(95, 136, 14, 24, 4)
        self.grade(132, 146, -24, 19, 3)
        self.grade(129, 146, -11, 2, 1)
        self.arch_crossing(111, -4)
        for side in either:
            for k in range(5):
                z = -4 + side * (18 + k)
                x = round(97 + k * 2.4)
                self.boulder(x, 0, z, 4, k // 2 + 2)
            for k in range(6):
                z = -4 + side * (17 + k)
                self.boulder(118 + k * 3, 0, z, 4, k // 2 + 3)
            self.boulder(101, 0, -4 + side * 17, 4, 4)
            self.boulder(96, 0, -4 + side * 14, 3, 2)
            self.flower_tree(109, 4, -4 + side * 25, 12, -0.37, True)
            self.pond(95, -4 + side * 11, 4.2, 2.25)
            self.rushes(100, 4, -4 + side * 17, 12, 2.0)
        self.pavilion(127.0, 4.2, -20.0, 1.145)
        # 水亭朝向溪口，溪水从桥下穿过。
        for v in [-1, 1]:
            self.lattice(123.65, 5.72, -20 + v * 2.754, 4.57, 5.92, lit=True, side=-1)
        self.water_gallery(118.0, 131.0, 3.84, -24.5)
        for k in range(17):
            z = -23 + round(2.5 * k)
            x = 135 + round(cos(k * 1.39) * 4.73)
            h = 2 + self.garden_rng.randint(0, 4)
            self.boulder(x, 0, z, 5, h)
            if k % 3 == 0:
                fir_spire = x + 3
                self.pine_tree(fir_spire, h, z, 9, 2)
        for x, z, h in [(134, 12, 16), (141, -11, 11), (127, 18, 13), (131, -30, 9)]:
            self.flower_tree(x, 4, z, h, -0.2)
        self.cliff(132, 0, 4, 10, 3)
        self.cliff(137, 0, -5, 8, 4)
        self.pond(122, -2, 3, 5)
        self.pond(102, 5, 3, 1.29)
        self.willow(98, 3, -21, 12, -1)
        self.willow(94, 2, 12, 13, 1)
        self.pine_tree(126, 4, 12, 11, -4)
        self.cliff(97, 1, 11, 5, 4)
        self.cliff(96, 2, -22, 7, 4)
        self.cliff(129, 1, 6, 9, 4)
        for lo, hi, z0, z1, height in [
            (117, 137, -30, -11, 24),
            (107, 115, -23, 18, 11),
            (117, 122, -12, 15, 16),
        ]:
            court = self.blocks[R + z0 : R + z1, 4:height, R + lo : R + hi]
            court[(court >= BARK) & (court <= TRAIL)] = 0
        for side in either:
            for k in range(3):
                x = 93 + k * 2
                z = -4 + side * (12 + k)
                self.boulder(x, 0, z, 2, 1 + k)
                self.rushes(x, 1 + k, z, 9, 1.4)
        self.pond(91, 7.9, 1.34, 1.26)
        for side in either:
            for z in range(3):
                u = -4 + side * (22 + z)
                self.box(111, 3.65, u, 5.87, 0.41, 1, "yard")
