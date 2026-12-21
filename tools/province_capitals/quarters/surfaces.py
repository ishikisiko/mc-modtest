"""州城的单格像素材质。每处缝线是瓦垄、木纹或砌缝，材面不依赖世界坐标。"""

import numpy as np
from PIL import Image, ImageDraw
from tools import block_relief

# 瓦、栗木、浅杉、粉壁、条砖、地石、漆、枋心、罩金
PALETTES = {
    "donghuang": ("46515b", "623821", "a26a3c", "e6d5b1", "978777", "a4937f", "8f3023", "2f5751", "bc8541"),
    "lingyue": ("444f65", "504033", "907450", "e5e0cb", "949b9b", "9daba8", "2e5a5b", "396a61", "b39a5f"),
    "beiyuan": ("384856", "573624", "a26c40", "dcd2bd", "797d7e", "989c9e", "893022", "434754", "af7640"),
    "donghai": ("364e5b", "513928", "aa794b", "ebe2c9", "93a29c", "aab3a8", "345466", "326069", "c68c48"),
    "ximo": ("276064", "6a3e24", "bc7a3d", "e3bf82", "b99059", "c9aa75", "803522", "305766", "c99851"),
    "nanjiang": ("354f49", "543923", "a6763e", "cfbc92", "738475", "8c9585", "843823", "365b43", "ae8047"),
    "moyu": ("3a3941", "503126", "9d6036", "c1a58d", "716561", "746b67", "812a1a", "3d4845", "b76532"),
    "zhongzhou": ("2f4848", "542d1d", "946037", "e4d3b0", "a7997e", "b8ab93", "922d20", "345953", "c99348"),
}
DYES = {
    "朱": "b73426",
    "赭": "c6652e",
    "白": "e7d3a5",
    "青": "36596a",
    "黛": "34465f",
    "绿": "376656",
    "黄": "d39631",
    "棕": "995032",
    "紫": "744060",
    "茶": "6c7751",
    "蓝": "2c476a",
    "褐": "6b402d",
}


def color(c):
    return np.array(list(bytes.fromhex(c)), dtype=float)


def ramp(c, d, shade=None):
    base = color(c) if type(c) == str else c
    d = np.asarray(d)
    # 暗部向深棕或石青偏。颜色遵守原木和釉的明度层。
    step = np.where(d[..., None] > 0, np.array([1.1, 1, 0.84]), np.array([1, 0.94, 0.84]))
    if shade == "slate":
        step = np.where(d[..., None] > 0, np.array([0.87, 0.99, 1.06]), np.array([0.87, 0.9, 0.9]))
    return np.clip(base + step * d[..., None], 5, 255).astype("uint8")


def setup(seed):
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[:32, :32]
    g = rng.integers(-1, 2, (32, 32)) * 2 + rng.integers(-1, 2, (16, 16))[y // 2, x // 2] * 3
    return rng, y, x, g


def wood(c, dark=False, planks=False, seed=1):
    rng, y, x, g = setup(913 + seed)
    # 年轮在木疤处绕开，纵向劈丝和断续反光。
    grain = np.mod(x + np.rint(np.clip(3 - np.abs(x - 11) * 0.32 - np.abs(y - 13) * 0.54, 0, 2.5)).astype(int), 32)
    g += np.array(
        [
            -19,
            -6,
            12,
            6,
            3,
            0,
            -7,
            4,
            2,
            13,
            4,
            -8,
            -1,
            -3,
            7,
            -4,
            -9,
            -1,
            11,
            2,
            8,
            0,
            -7,
            2,
            5,
            8,
            2,
            -9,
            -5,
            2,
            15,
            -12,
        ]
    )[grain]
    g += rng.integers(-7, 7, (6, 32))[(y + (x * 3) % 7) // 7, x]
    for i in range(68):
        u, v = rng.integers(0, 32, 2)
        g[v : v + rng.integers(2, 11), u] += rng.choice([-13, -9, 7, 14])
    for i in (0, 15, 31) if planks else ():
        g[:, i] -= 21
        if i < 31:
            g[:, i + 1] += 17
    if planks:
        g[:, 16:] += 6
        for u, v in [(4, 4), (27, 27), (12, 26), (19, 4)]:
            g[v : v + 2, u : u + 2] = -34
            g[v + 2, u : u + 2] = 19
    a = ramp(c, g * 0.8 if dark else g)
    return a


def endgrain(c):
    rng, y, x, g = setup(1)
    f = np.fmax(abs(x - 16), abs(y - 14))
    g += np.array([-13, -5, 15, 5, -3])[f % 5]
    g[(x < 1) | (x > 30) | (y < 1) | (y > 30)] -= 18
    return ramp(c, g)


def render_stone(c, kind, seed):
    rng, y, x, g = setup(433 + seed)
    g += rng.integers(-5, 6, (8, 8))[y // 4, x // 4]
    size, span = {"brick": (12, 20), "pave": (16, 32), "ashlar": (32, 32), "wall": (44, 44), "path": (8, 16)}[kind]
    if kind == "wall":
        g = g // 2
        for _ in range(32):
            j, i = rng.integers(0, 32, 2)
            g[j : j + 2, i : i + rng.integers(1, 4)] -= rng.integers(2, 10)
        g += np.where(y >= 30, -6, 0)
    else:
        offsets = [0, 12, 0, 12]
        row = y // size
        a = np.minimum(size - 1, y % size)
        b = (x + np.take(offsets, row)) % span
        if kind == "brick":
            a = np.where(y < 10, y, np.where(y < 22, y - 10, y - 22))
            row = np.where(y < 10, 0, np.where(y < 22, 1, 2))
            b = (x + np.take([3, 15, 4], row)) % 16
            span = 16
        g += rng.integers(-7, 9, (4, 4))[row, (x + np.take([3, 15, 4, 12], row)) // span]
        g += np.where((a == 1) | (b == 1), 15, 0)
        g += np.where((a == size - 1) | (b == span - 1), -12, 0)
        g -= np.where((a == 0) | (b == 0), 29, 0)
        g -= np.where(((a == 1) | (b == 1)) & ((a < 2) & (b < 2)), 32, 0)
        for _ in range(46):
            j, i = rng.integers(0, 32, 2)
            g[j : j + rng.integers(1, 3), i : i + rng.integers(1, 5)] += rng.choice([-13, -7, 6, 11])
        if kind == "ashlar":
            g //= 2
    return ramp(c, g)


def tile(c, mode="field", seed=0):
    rng, y, x, g = setup(4700 + seed)
    if mode == "field":
        # 一格两垄。瓦当置于外沿，阴沟居中；每排瓦片有背阴压缝与薄亮边。
        a = x % 16
        b = (y + np.where((a >= 4) & (a <= 11), 0, 3)) % 10
        g += np.array([-18, -24, -14, -9, -6, -2, 2, 3, 5, 6, 3, 0, -5, -8, -13, -14])[a]
        g += np.where(b == 0, -24, np.where(b == 1, -13, np.where(b == 9, 19, np.where(b == 8, 7, 0))))
        g += rng.integers(-7, 8, (4, 2))[y // 10, x // 16]
    elif mode == "roll":
        a = x % 16
        b = y % 12
        g += np.array([-8, -4, 6, 11, 15, 18, 24, 30, 28, 20, 15, 10, 4, -6, -11, -17])[a]
        g += np.where(b == 0, -13, np.where(b == 11, 13, 0))
    elif mode == "side":
        g += np.array([12, 6, 2, 0, -3, -8, -14, -24])[y % 8]
        g += np.where((x + (y // 8 % 2) * 8) % 16 == 2, -18, 0)
    elif mode == "ridge":
        g += np.where(y % 16 == 0, -24, np.where(y % 16 == 1, 19, 0))
        g += np.where((x % 16 == 0) | (x % 16 == 15), -10, 6)
    return ramp(c, g, "slate")


def decor(c, mode, metal):
    rng, y, x, g = setup(5206)
    a = ramp(c, g + np.array([5, 2, -1, -5])[x % 4])
    ink = Image.fromarray(a)
    d = ImageDraw.Draw(ink)

    def line(ps, v, brass=False):
        d.line(ps, fill=tuple(ramp(metal if brass else c, v)))

    if mode == "frame":
        for i in range(0, 32, 8):
            line([(0, i + 1), (31, i + 1)], 17)
            line([(0, i + 6), (31, i + 6)], -24)
            line([(0, i + 7), (31, i + 7)], -34)
            for j in range(0, 32, 16):
                line(
                    [
                        (j, i + 4),
                        (j + 4, i + 4),
                        (j + 4, i + 2),
                        (j + 8, i + 2),
                        (j + 8, i + 4),
                        (j + 11, i + 4),
                        (j + 11, i + 3),
                        (j + 10, i + 3),
                    ],
                    0,
                    True,
                )
                line([(j + 8, i + 5), (j + 15, i + 5), (j + 15, i + 3)], 14)
    if mode == "weave":
        for v in range(2, 32, 6):
            line([(0, v), (31, v)], -9)
            line([(0, v + 1), (31, v + 1)], 8)
        for j in [0, 31]:
            line([(j, 0), (j, 31)], -14)
    if mode == "dragons":
        for i in range(0, 32, 16):
            for j in range(0, 32, 16):
                line([(i + 1, j + 1), (i + 14, j + 1), (i + 14, j + 14), (i + 1, j + 14), (i + 1, j + 1)], -25)
                line([(i + 2, j + 2), (i + 13, j + 2), (i + 13, j + 13), (i + 2, j + 13), (i + 2, j + 2)], 23)
                line([(i + 8, j + 4), (i + 11, j + 7), (i + 8, j + 10), (i + 5, j + 7), (i + 8, j + 4)], 0, True)
    if mode == "drape":
        for i in range(0, 32, 8):
            line([(i + 1, 0), (i + 1, 31)], -12)
            line([(i + 3, 0), (i + 3, 31)], 10)
        for v in [3, 25, 28]:
            line([(0, v), (31, v)], 14, True)
        for j in range(0, 32, 8):
            line([(j, 22), (j + 3, 19), (j + 6, 22), (j + 8, 22)], -5, True)
    if mode == "lamp":
        for i in range(0, 32, 4):
            line([(i + 1, 0), (i + 1, 31)], -18)
            line([(i + 2, 0), (i + 2, 31)], 9)
        for j in (8, 10, 22, 24):
            line([(0, j), (31, j)], 13, True)
    return np.asarray(ink)


def approach_stone(region, target):
    """踏步、垂带和压顶都取本地道路石料。中州总殿用暖灰石。"""
    from lord_manors import town_materials
    from province_capitals.blueprint_plan import road_surfaces

    road = ("yuanxian:manor_town_warm_setts" if region == "zhongzhou"
            else road_surfaces.settings()["profiles"][region]["main"])
    material = next(m for m in town_materials.load() if "yuanxian:" + m["id"] == road)
    tone = color(material.get("tread_color", material["color"]))
    for name, kind, delta in [("cheek", "block", -18), ("cap", "cap", 20)]:
        key = f"quarter:{region}/{name}"
        target[key] = Image.fromarray(block_relief.pixels(kind, tone + delta, key)).convert("RGBA")
    return road


def palette(r, target):
    t, f, l, g, s, h, red, edge, gold = PALETTES[r]
    base = "quarter:" + r + "/"

    def add(code, arr, rot=False):
        name = base + code
        target[name] = Image.fromarray(arr).convert("RGBA")
        if rot:
            target[name + "x"] = target[name].transpose(Image.Transpose.TRANSPOSE)
        return name

    out = [
        add("tile", tile(t), True),
        add("frame", wood(f), True),
        add("honey", wood(l, planks=True), True),
        add("wall", render_stone(g, "wall", 2)),
        add("stone", render_stone(s, "brick", 3)),
        add("block", block_relief.pixels("block", h, base + "block")),
        add("paint", wood(red, True), True),
    ]
    add("end", endgrain(f))
    add("fascia", decor(edge, "frame", gold))
    add("roll", tile(t, "roll"), True)
    add("edge", tile(t, "side"))
    add("ridge", tile(t, "ridge"))
    add("gold", wood(gold, True), True)
    add("painted", decor(red, "frame", gold))
    add("bronze", wood(edge, True), True)
    add("engrave", decor(f, "dragons", gold))
    add("lattice", wood(f, True), True)
    add("light", decor("ffd68b", "lamp", "ba732a"))
    add("red_lamp", decor("e04725", "lamp", "ffad44"))
    add("silk", render_stone("f2d89e", "wall", 17))
    add("metal", render_stone("544c3e", "ashlar", 16))
    for key, c in DYES.items():
        add("cloth" + key, decor(c, "weave", "e2b772"))
        add("trim" + key, decor(c, "drape", "efd59a"))
    for i in range(3):
        add("pave" + str(i), block_relief.pixels("paving", h, base + "pave", i))
        add("setts" + str(i), render_stone(s, "path", 42 + i))
        add("course" + str(i), tile(t, seed=i + 11), True)
    return out
