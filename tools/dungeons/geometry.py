"""整格以 (x, y, z) 表示，细构件的 x/z 是整格中心，y 是底面。"""

import random
from contextlib import contextmanager
from math import floor

import numpy as np

TIERS = ("common", "rare", "legendary")
LAND, ROOF = 256, 512
SCENERY = 1 << 14  # 只绘制细构件，碰撞仍由同格的地板、墙体等实体部分提供。
MATERIAL = {}
PALETTE = [None]


def material(key, tint, sample, light=0):
    MATERIAL[key] = len(PALETTE)
    PALETTE.append((key, tint, sample, light))


# 主色依构件分配；别在墙面上随机交换不同方块。
for key, tint, sample in [
    ("rock", "777b76", "rock"),
    ("rock2", "5c6667", "rock"),
    ("crag", "93988a", "rock"),
    ("shale", "4d5b60", "rock"),
    ("slate", "38494f", "rock"),
    ("ocher", "87705c", "rock"),
    ("silt", "66513e", "earth"),
    ("grit", "a48a65", "earth"),
    ("grass", "799456", "grass"),
    ("moss", "557644", "grass"),
    ("lichen", "9aaa64", "grass"),
    ("goldgrass", "a8a059", "grass"),
    ("bark", "533931", "bark"),
    ("needles", "274e3e", "leaves"),
    ("pine", "3b694d", "leaves"),
    ("sprig", "588455", "leaves"),
    ("bush", "829538", "leaves"),
    ("fern", "688a42", "leaves"),
    ("redleaf", "ad3122", "leaves"),
    ("vermilion", "d34823", "leaves"),
    ("autumn", "e3872d", "leaves"),
    ("ochreleaf", "ba611e", "leaves"),
    ("russet", "923921", "leaves"),
    ("water", "338d90", "water"),
    ("foam", "9ee6d7", "water"),
    ("stream", "5ab9c1", "water"),
    ("pond", "22656b", "water"),
    ("deepwater", "1a4954", "water"),
    ("limestone", "d6ccae", "stone"),
    ("sandstone", "ada48a", "stone"),
    ("ivory", "eee1c0", "plaster"),
    ("ashlar", "989484", "qianji_stone"),
    ("paving", "c1b798", "qianji_paving"),
    ("slab", "8b897c", "stone"),
    ("masonry", "717970", "qianji_brick"),
    ("stone", "737b78", "stone"),
    ("granite", "525d61", "qianji_stone_dark"),
    ("fort", "66645b", "stone"),
    ("rubble", "5c574d", "rock"),
    ("tomb", "485559", "qianji_stone_dark"),
    ("dark", "25343a", "stone"),
    ("basalt", "344249", "qianji_brick"),
    ("flag", "6e8180", "qianji_paving_dark"),
    ("tile", "24444a", "tile"),
    ("wave", "345c5e", "tile"),
    ("jade", "548781", "stone"),
    ("jade2", "306663", "stone"),
    ("jade3", "89b5a3", "stone"),
    ("glaze", "243740", "tile"),
    ("edge", "597276", "ridge"),
    ("groove", "162831", "ridge"),
    ("roof", "414141", "shingle"),
    ("shingle", "574536", "shingle"),
    ("cap", "74614b", "bark"),
    ("cedar", "77442b", "qianji_wood"),
    ("wood", "995e36", "qianji_wood"),
    ("oak", "ad7544", "qianji_floor"),
    ("log", "593625", "bark"),
    ("pole", "70472f", "bark"),
    ("endgrain", "b4814e", "qianji_wood"),
    ("heart", "41251f", "qianji_wood_dark"),
    ("coal", "292523", "qianji_wood_dark"),
    ("wine", "63201e", "qianji_wood_red"),
    ("red", "a53724", "qianji_red"),
    ("lacquer", "ca4827", "qianji_red"),
    ("wall", "ede1c3", "qianji_plaster"),
    ("paper", "e0b781", "qianji_paper"),
    ("panel", "403325", "lattice"),
    ("lattice", "723720", "lattice"),
    ("blind", "5d4330", "slats"),
    ("iron", "3a3836", "stone"),
    ("steel", "6c6e68", "stone"),
    ("gilt", "eaba5e", "qianji_bronze"),
    ("brass", "bb843f", "qianji_bronze"),
    ("copper", "996133", "qianji_bronze"),
    ("bronze", "65462b", "qianji_bronze_dark"),
    ("patina", "39736a", "qianji_bronze_dark"),
    ("drape", "92231c", "qianji_cloth"),
    ("silk", "c3351e", "qianji_cloth"),
    ("awning", "b3532b", "qianji_cloth"),
    ("cloth", "c39962", "qianji_cloth"),
    ("ink", "282b2d", "qianji_cloth"),
    ("sage", "366454", "qianji_cloth"),
    ("book", "865631", "books"),
    ("carved", "805432", "qianji_carved"),
    ("straw", "be974e", "slats"),
    ("twine", "bc9061", "bark"),
    ("rug", "a33620", "carpet"),
    ("inlay", "b79057", "frieze"),
    ("border", "4c8d87", "frieze"),
    ("tablet", "526767", "engrave"),
]:
    material(key, tint, sample)
for key, tint, sample, light in [
    ("lamp", "ffbf56", "qianji_lamp", 1),
    ("core", "fff0a6", "qianji_lamp", 1),
    ("ember", "f37221", "qianji_lamp", 1),
    ("blue", "6de4ce", "qianji_lamp", 2),
    ("amber", "eaa55e", "lattice", 0.38),
    ("window", "dfa362", "qianji_paper_window", 0.42),
    ("aqua", "45b6ac", "water", 0.32),
]:
    material(key, tint, sample, light=light)
for glyph in "镇妖浮屠伏殿黑风寨聚义堂":
    material("glyph_" + glyph, "232a28", "sign")
for axis in ("x", "z"):
    material("bark_" + axis, "533931", "bark")
assert len(PALETTE) < 256


def octdist(x, z):
    return max(abs(x), abs(z), (abs(x) + abs(z)) / 1.44)


def octarea(r):
    for x in range(-r, r + 1):
        for z in range(-r, r + 1):
            if octdist(x, z) <= r + 0.34:
                yield x, z


def between(a, b):
    return range(min(a, b), max(a, b) + 1)


def smooth(a):
    return a * a * (3 - 2 * a)


def noise(x, z, scale=1, seed=1):
    x, z = x / scale, z / scale
    ix, iz = floor(x), floor(z)
    a, b = smooth(x - ix), smooth(z - iz)

    def sample(i, j):
        n = ((i + seed * 5) * 374761393 + j * 668265263) & 0xFFFFFFFF
        n = (n ^ (n >> 13)) * 1274126177
        return ((n ^ (n >> 16)) & 0xFFFF) / 32767.5 - 1

    return (1 - b) * ((1 - a) * sample(ix, iz) + a * sample(ix + 1, iz)) + b * (
        (1 - a) * sample(ix, iz + 1) + a * sample(ix + 1, iz + 1)
    )


class World:
    def __init__(self, key, title, bounds, seed):
        self.key, self.title = key, title
        rx, front, back, h = bounds
        self.x0, self.z0 = -rx, -front
        self.x1, self.z1 = rx, back
        self.h = h
        self.cells = np.zeros((h, front + back + 1, rx * 2 + 1), dtype="<u2")
        self.bits = 0
        self.terrain = np.zeros(self.cells.shape[1:], dtype=np.uint8)
        self.parts = []
        self.plantings = []
        self.tree_states = {}
        self.standards = {}
        self.treasure = []
        self.rng = random.Random(seed)
        self.entry = None

    @contextmanager
    def layer(self, bits):
        old = self.bits
        self.bits |= bits
        try:
            yield
        finally:
            self.bits = old

    def value(self, m):
        return (MATERIAL[m] | self.bits) if m else 0

    def set(self, m, x, y, z):
        if self.x0 <= x <= self.x1 and self.z0 <= z <= self.z1 and 0 <= y < self.h:
            self.cells[y, z - self.z0, x - self.x0] = self.value(m)
        elif not self.bits & LAND:
            raise IndexError((m, x, y, z))

    def get(self, x, y, z):
        if self.x0 <= x <= self.x1 and self.z0 <= z <= self.z1 and 0 <= y < self.h:
            return int(self.cells[y, z - self.z0, x - self.x0]) & 255
        return 0

    def fill(self, m, x, y, z, u, v, w):
        x, u = min(x, u), max(x, u)
        y, v = min(y, v), max(y, v)
        z, w = min(z, w), max(z, w)
        if not self.bits & LAND:
            assert self.x0 <= x <= u <= self.x1 and 0 <= y <= v < self.h and self.z0 <= z <= w <= self.z1, (
                m,
                x,
                y,
                z,
                u,
                v,
                w,
            )
        self.cells[
            max(0, y) : v + 1, max(0, z - self.z0) : w - self.z0 + 1, max(0, x - self.x0) : u - self.x0 + 1
        ] = self.value(m)

    def floor(self, m, x, y, z, u, w):
        self.fill(m, x, y - 1, z, u, y - 1, w)

    def oct(self, m, cx, y, cz, r, inside=-1, height=1):
        for x, z in octarea(r):
            if inside < 0 or octdist(x, z) > inside + 0.34:
                if height == 1:
                    self.set(m, cx + x, y, cz + z)
                else:
                    self.fill(m, cx + x, y, cz + z, cx + x, y + height - 1, cz + z)

    def box(self, m, x, y, z, w, h, d):
        if min(w, h, d) <= 0:
            raise ValueError((m, x, y, z, w, h, d))
        self.parts.append(
            (self.value(m), round(x, 3), round(y, 3), round(z, 3), round(w, 3), round(h, 3), round(d, 3))
        )

    def beam(self, m, a, b, w=0.25, d=None):
        # 向量梁用于绳索与斜撑；方形截面，保留像素棱角。
        if a == b:
            return
        self.parts.append((self.value(m), *[round(i, 3) for i in (*a, *b, w, d or w)]))

    def clear_land(self, x, y, z, u, v, w):
        region = self.cells[y : v + 1, z - self.z0 : w - self.z0 + 1, x - self.x0 : u - self.x0 + 1]
        region[(region & LAND) != 0] = 0

    def surface(self, x, z):
        c = self.cells[:, z - self.z0, x - self.x0]
        cols = np.flatnonzero(c)
        return int(cols[-1]) + 1 if len(cols) else 0

    def soil(self, x, z):
        line = self.cells[:, z - self.z0, x - self.x0] & 255
        ground = np.flatnonzero((line > 0) & (line <= MATERIAL["goldgrass"]))
        return int(ground[-1]) + 1 if len(ground) else 0

    def chest(self, tier, x, y, z, name, face=0):
        assert not self.get(x, y, z) and not self.get(x, y + 1, z), (name, x, y, z, "箱体或上方被遮挡")
        assert self.get(x, y - 1, z), (name, x, y, z, "无支撑")
        self.treasure.append(dict(tier=TIERS[tier], pos=[x, y, z], name=name, face=face))

    def stair(self, x, y, z, n, width, m, axis="z", direction=1, down=False, clear=0, solid=0):
        # 每格爬升一层，途中开出贯通的楼梯井。起点和终点各留一格平台。
        dx, dz = (0, direction) if axis == "z" else (direction, 0)
        sx, sz = abs(dz) * (width // 2), abs(dx) * (width // 2)
        for i in range(n):
            a, b = x + dx * i, z + dz * i
            h = y + (-i - 1 if down else i + 1)
            if clear:
                self.fill(None, a - sx, h, b - sz, a + sx, h + clear - 1, b + sz)
            self.fill(m, a - sx, h - 1 - solid, b - sz, a + sx, h - 1, b + sz)
            # 正面一级的踏步沿伸出半格。
            sign = -1 if down else 1
            self.box(
                m,
                a - 0.75 * dx * sign,
                h - 1,
                b - 0.75 * dz * sign,
                0.5 if dx else width,
                0.5,
                0.5 if dz else width,
            )
            # 踏鼻是一条连续窄边；侧视能看清台阶。
            lip = {
                "limestone": "ivory",
                "flag": "stone",
                "granite": "stone",
                "slab": "ashlar",
                "cedar": "wood",
                "pole": "cap",
                "wood": "oak",
                "fort": "slab",
            }.get(m, m)
            for shift, dy in ((0.5, 0), (0.99, -0.5)):
                self.box(
                    lip,
                    a - dx * shift * sign,
                    h + dy - 0.09,
                    b - dz * shift * sign,
                    0.095 if dx else width,
                    0.09,
                    0.095 if dz else width,
                )
