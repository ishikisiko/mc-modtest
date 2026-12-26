"""通天之阶。前半段沿刀脊直上，过断桥后在主峰正面折返，峰顶以外的石阶断在空中。

登云关以下是宽阶：每级高一格、深两格，两侧另有半格一级的步道。
坐标沿用 tools/dungeons：x 向右，z 向山里，y 向上。G 是山脚地坪，台名后的高度都从 G 起算。
"""

from contextlib import contextmanager
from math import cos, hypot, pi, sin

import numpy as np

from tools.dungeons import geometry
from tools.dungeons.craft import (
    bracket, brush, facade, hip_roof, lamp, line, nameplate, panel, post, rail, stone_lamp, suspended,
)
from tools.dungeons.geometry import LAND, MATERIAL, ROOF, World, octarea
from tools.dungeons.trees import limb

from .terrain import Profile, ledges, noise, noise3, spread
from .trees import pine, plant, tree

PEOPLE, CLOUD = 1024, 2048
G = 16
FRONT, BACK = 320, 248
MID, DEEP = (BACK - FRONT) / 2, (BACK + FRONT) / 2 - 2
GLYPHS = "通天之阶登云关问心断桥观"

for _name, _tint, _sample in [
    ("robe_white", "d9d6c8", "qianji_cloth"),
    ("robe_blue", "4d6f86", "qianji_cloth"),
    ("robe_green", "54745a", "qianji_cloth"),
    ("robe_brown", "7b5f45", "qianji_cloth"),
    ("robe_grey", "777a78", "qianji_cloth"),
    ("skin", "c99a6c", "qianji_plaster"),
    ("hair", "241f20", "qianji_cloth"),
    ("cloud", "f7f8f5", "cloud"),
]:
    if _name not in MATERIAL:
        geometry.material(_name, _tint, _sample)
for _glyph in GLYPHS:
    if "glyph_" + _glyph not in MATERIAL:
        geometry.material("glyph_" + _glyph, "232a28", "sign")

STONES = {MATERIAL[m] for m in ("rock", "rock2", "crag")}

# 九处平台，e 为离山脚的高度。带 arena 的五处是战台：圆心 x、z 和空地半径，圈内不放任何东西。
TERRACES = [
    dict(n=1, name="碑亭", e=18, realm="炼气", x=(-32, 32), z=(-184, -149), arena=(0, -167, 17)),
    dict(n=2, name="歇脚廊", e=36, realm="炼气", x=(-24, 24), z=(-112, -97)),
    dict(n=3, name="登云关", e=54, realm="筑基", x=(-23, 23), z=(-60, -12), arena=(0, -42, 16.5)),
    dict(n=4, name="问心台", e=72, realm="筑基", x=(-19, 19), z=(7, 45), arena=(0, 26, 16.5)),
    dict(n=5, name="断桥", e=88, realm="金丹", x=(-13, 13), z=(62, 71)),
    dict(n=6, name="钟台", e=114, realm="金丹", x=(29, 70), z=(84, 135), arena=(50, 104, 17)),
    dict(n=7, name="悬阁", e=140, realm="元婴", x=(-41, -19), z=(104, 129)),
    dict(n=8, name="雷松台", e=166, realm="元婴", x=(7, 34), z=(122, 137)),
    dict(n=9, name="问天观", e=190, realm="化神", x=(-32, 32), z=(137, 193), arena=(0, 155, 16.5)),
]
ARENAS = {t["n"]: t["arena"] for t in TERRACES if "arena" in t}
# 石阶：起点、级数、净宽、走向、起始高度。d 为踏面深度，lane 为宽阶两侧步道的宽度。
FLIGHTS = [
    dict(x=0, z=-220, n=18, w=21, axis="z", dir=1, e=0, side="white", d=2, lane=3),
    dict(x=0, z=-148, n=18, w=17, axis="z", dir=1, e=18, side="white", d=2, lane=2),
    dict(x=0, z=-96, n=18, w=17, axis="z", dir=1, e=36, side="white", d=2, lane=2),
    dict(x=0, z=-11, n=18, w=15, axis="z", dir=1, e=54, side="stone"),
    dict(x=0, z=46, n=16, w=15, axis="z", dir=1, e=72, side="stone"),
    dict(x=3, z=110, n=26, w=7, axis="x", dir=1, e=88, side="chain"),
    dict(x=28, z=118, n=26, w=5, axis="x", dir=-1, e=114, side="chain"),
    dict(x=-18, z=126, n=26, w=5, axis="x", dir=1, e=140, side="chain"),
    dict(x=6, z=134, n=24, w=5, axis="x", dir=-1, e=166, side="chain"),
]
# 登阶镇按牌坊在 z=-166 的位置编排，整体往山外挪这么多。
TOWN = -60
# 旁边的石柱：位置、柱高、柱顶半径。
PILLARS = [
    (-66, 16, 86, 6), (-86, 54, 108, 5), (-50, 42, 52, 4), (70, 2, 66, 5), (84, 40, 100, 6),
    (62, 66, 60, 4), (96, 92, 74, 5), (-98, 104, 78, 5), (-82, 150, 128, 4), (84, 152, 134, 4),
    (-40, -22, 40, 3), (35, 20, 56, 4), (-34, 53, 72, 4), (27, 58, 62, 3), (-58, 118, 108, 4), (80, 124, 130, 4),
    (44, -64, 38, 3),
]
# 峰顶后面的山脊：位置、高度、峰头半径。
PEAKS = [
    (5, 203, 213, 2), (-19, 199, 204, 2), (25, 200, 201, 2), (-44, 182, 181, 3), (47, 180, 174, 3),
    (-12, 217, 178, 3), (33, 214, 158, 3), (-60, 184, 142, 3), (64, 188, 138, 3),
]
SPRING = -27
STREAM = [
    (26, 88), (-20, 88), (-58, 82), (-98, 46), (-104, -10), (-98, -76), (-86, -194), (-66, -240), (-58, -284),
    (-30, -298), (30, -299), (58, -291),
]
POND = (62, -289)


@contextmanager
def shifted(g, dz):
    """里面的坐标整体沿 z 挪 dz。"""
    first, seeds = len(g.parts), len(g.plantings)
    g.z0, g.z1 = g.z0 - dz, g.z1 - dz
    try:
        yield
    finally:
        g.z0, g.z1 = g.z0 + dz, g.z1 + dz
        for k in range(first, len(g.parts)):
            p = list(g.parts[k])
            for i in (3,) if len(p) == 7 else (3, 6):
                p[i] = round(p[i] + dz, 3)
            g.parts[k] = tuple(p)
        for k in range(seeds, len(g.plantings)):
            x, y, z, *rest = g.plantings[k]
            g.plantings[k] = (x, y, z + dz, *rest)


def cells(f):
    """石阶沿走向的每一格：第几格，以及它属于第几级。"""
    depth = f.get("d", 1)
    return [(j, j // depth) for j in range(f["n"] * depth)]


def segments(points, x, z):
    """各列到折线的最短距离，以及沿线的里程。"""
    best, along = np.full(x.shape, 1e9), np.zeros(x.shape)
    travelled = 0
    for (ax, az), (bx, bz) in zip(points, points[1:]):
        length = hypot(bx - ax, bz - az)
        t = np.clip(((x - ax) * (bx - ax) + (z - az) * (bz - az)) / length**2, 0, 1)
        d = np.hypot(x - ax - t * (bx - ax), z - az - t * (bz - az))
        near = d < best
        best = np.where(near, d, best)
        along = np.where(near, travelled + t * length, along)
        travelled += length
    return best, along


def mountain(g):
    z, x = np.mgrid[g.z0 : g.z1 + 1, g.x0 : g.x1 + 1].astype(float)
    core = np.full(x.shape, np.nan)
    path = np.zeros(x.shape, bool)

    def rect(a, b, c, d):
        return (x >= a) & (x <= b) & (z >= c) & (z <= d)

    wobble = noise(x, z, 5, 3) * 1.7
    for f in FLIGHTS:
        half = f["w"] // 2
        for j, i in cells(f):
            if f["axis"] == "z":
                here = z == f["z"] + j
                margin = np.abs(x) <= half + 3 + wobble
                inner = np.abs(x) <= half + 1
            else:
                here = x == f["x"] + i * f["dir"]
                margin = np.abs(z - f["z"]) <= half + 0.5
                inner = np.abs(z - f["z"]) <= half
            core[here & margin] = f["e"] + i
            core[here & inner] = f["e"] + i + 1
            path |= here & inner
    for t in TERRACES:
        (a, b), (c, d) = t["x"], t["z"]
        if t["n"] <= 3:
            shape = rect(a, b, c, d)
        elif t["n"] == 4:
            r = np.maximum.reduce([np.abs(x), np.abs(z - 26), (np.abs(x) + np.abs(z - 26)) / 1.44])
            shape = r <= 19.4
        elif t["n"] == 5:
            shape = rect(a, b, c, d) | rect(-12, 2, 104, 114)
        elif t["n"] == 6:
            # 石坪从崖上伸出来，钟亭退在后面靠山的凹处。
            shape = np.hypot(x - 50, z - 104) + noise(x, z, 6, 53) * 0.8 <= 19.6
            shape |= rect(29, 42, 104, 121) | rect(47, 65, 116, 135)
        elif t["n"] == 7:
            # 悬阁前半悬空，岩台只托住后半。
            shape = rect(-38, -19, 114, 129)
        elif t["n"] == 9:
            shape = (np.abs(x / 31) ** 2.6 + np.abs((z - 165) / 28) ** 2.6 + noise(x, z, 13, 44) * 0.3 < 1)
            shape |= rect(-33, -17, 131, 142) | rect(-18, 21, 139, 192) | rect(20, 32, 146, 154)
        else:
            shape = rect(a, b, c, d) & (
                np.abs(x - (a + b) / 2) / ((b - a) / 2 + 0.6) + np.abs(z - (c + d) / 2) / ((d - c) / 2 + 0.6)
                < 1.62 + wobble * 0.05
            )
        core[shape & ~path] = t["e"]
        path |= shape
    for f in FLIGHTS:
        # 平台边缘不得盖住相接的踏步。
        half = f["w"] // 2
        for j, i in cells(f):
            a = (0, f["z"] + j) if f["axis"] == "z" else (f["x"] + i * f["dir"], f["z"])
            strip = rect(-half, half, a[1], a[1]) if f["axis"] == "z" else rect(a[0], a[0], a[1] - half, a[1] + half)
            core[strip] = f["e"] + i + 1

    cliff = Profile([(0, 0.8), (20, 1.7), (46, 3.6)])
    needle = Profile([(0, 0.9), (9, 2.2), (22, 6.5)])
    ridge = Profile([(0, 0.9), (20, 1.8), (60, 3.1), (165, 2.0), (188, 1.5)])
    # 岩壁靠大起伏分出山梁和深沟；紧挨石阶的一圈只许往里凹，免得石头压到路上。
    away = -spread(np.where(np.isnan(core), np.nan, 0), Profile([(0, 1)]), 24)
    flute = noise(x, z, 23, 41) * 6 + noise(x, z, 9, 11) * 2.7 + noise(x, z, 3.4, 12) * 1.2
    flute = np.where(flute > 0, flute * np.clip((away - 1) / 8, 0, 1), flute * np.clip(away / 5, 0.3, 1))
    phase = noise(x, z, 34, 13) * 16 + noise(x, z, 12, 14) * 5

    def fold(h, period):
        # 有的山面分层，有的山面整块直下。
        amount = np.clip(noise(x, z, 27, 42) + 0.45, 0, 1)
        return h + (ledges(h, phase, period) - h) * amount

    body = fold(cliff.height(spread(core, cliff, 130) + flute - 1.0), 21)

    def raised(points, rough):
        out = np.full(x.shape, np.nan)
        for px, pz, top, r in points:
            disc = np.hypot(x - px, z - pz) + noise(x, z, 4, 15) * rough <= r
            out[disc] = np.fmax(np.nan_to_num(out[disc], nan=-1), top)
        return out

    towers, tips = raised(PILLARS, 1.1), raised(PEAKS, 0.8)
    spires = fold(needle.height(spread(towers, needle, 60) + noise(x, z, 9, 11) * 1.7 + noise(x, z, 3.4, 12) * 0.8), 15)
    spires = np.where(np.isnan(towers), spires, towers + np.round(noise(x, z, 5, 16)))
    apex = -spread(np.where(np.isnan(tips), np.nan, 0), Profile([(0, 1)]), 16)
    peaks = fold(ridge.height(spread(tips, ridge, 110) + flute * 0.8 * np.clip(apex / 14, 0.08, 1)), 17)
    peaks = np.where(np.isnan(tips), peaks, tips)

    rim = (np.abs(x / 125) ** 3.2 + np.abs((z - MID) / DEEP) ** 3.2) ** (1 / 3.2) + noise(x, z, 17, 17) * 0.018
    plain = 1.6 + noise(x, z, 32, 18) * 2.2 + noise(x, z, 13, 19) * 0.8 + np.clip((z + 40) / 60, 0, 1) * 4
    town = np.clip(np.maximum((np.abs(x) - 47) / 14, (z - TOWN + 162) / 12), 0, 1)
    plain = plain * town
    h = np.maximum.reduce([body, spires, peaks, plain])

    # 断桥下的裂谷横穿整道山脊。
    warp = np.maximum(0, noise(x, z, 13, 20) * 4 + noise(x, z, 5, 21) * 1.8) * np.clip((np.abs(x) - 5) / 6, 0, 1)
    gap = 5 + np.maximum(0, np.abs(z - 88) - 13.2 - warp) * (6 + 3 * noise(x, z, 8, 43))
    gap = np.where(np.abs(x) > 34, gap + (np.abs(x) - 34) * 3.2, gap)
    # 钟台的石坪立在谷口右侧，崖脚往外张开。
    gap = np.maximum(gap, 114 - 6.5 * np.maximum(0, np.hypot(x - 50, z - 104) - 20 + noise(x, z, 9, 54) * 2.5))
    h = np.where(path, h, np.minimum(h, gap))
    # 悬阁脚下的岩壁有一道窄槽，泉水从槽顶落进谷里。
    slot = (np.abs(x - SPRING) < 4.2 + noise(z, x, 7, 48) * 1.4) & (z > 96) & (z < 112)
    h = np.where(slot & ~path, np.minimum(h, 5), h)
    # 溪水从谷里出来，绕过左坡，从镇口流走。
    bank, along = segments(STREAM, x, z)
    bank = np.minimum(bank, np.hypot(x - POND[0], z - POND[1]) - 5 + noise(x, z, 6, 52) * 1.4)
    width = 3.2 + noise(along, along * 0, 21, 22) * 0.9 + np.clip(along / 120, 0, 1) * 1.7
    fall = np.interp(along, [0, 60, 130, 190], [4, 2, -1, -2])
    shore = np.maximum(0, bank - width) * (0.55 + 0.35 * noise(x, z, 9, 23))
    shore = shore * np.where(z > 60, 6, 1.3) + np.maximum(0, bank - width - 7) * 7
    h = np.where(path, h, np.minimum(h, fall + 1 + shore))
    wet = (bank < width) & ~path
    h = np.where(wet, fall - 2, h)
    h = np.where(np.isnan(core), h, core)
    skirt = 3 + 4.6 * np.clip((1 - rim) / 0.02, 0, 50) ** 1.62
    h = np.where(np.isnan(core), np.minimum(h, skirt), h)
    h = np.round(h).astype(int)
    alive = rim < 1
    top = np.where(alive, G + h, 0)
    floor = np.where(alive, np.clip(np.round((rim - 0.45) * 13 + noise(x, z, 6, 24) * 1.6), 0, 12), 0).astype(int)

    # 山石按凹凸选材：沟里色深，山梁色浅，另有几条细岩层。平缓处才长草。
    around = np.pad(top, 1, mode="edge")
    sides = np.stack([np.abs(around[1:-1, 2:] - top), np.abs(around[1:-1, :-2] - top),
                      np.abs(around[2:, 1:-1] - top), np.abs(around[:-2, 1:-1] - top)])
    slope, flat = sides.max(axis=0), (sides <= 1).sum(axis=0)
    M = {k: MATERIAL[k] | LAND for k in ("rock", "rock2", "crag", "silt", "grass", "moss", "lichen")}
    wide = np.pad(top.astype(float), 3, mode="edge")
    mean = sum(wide[3 + a : 3 + a + top.shape[0], 3 + b : 3 + b + top.shape[1]] for a in range(-3, 4) for b in range(-3, 4)) / 49
    swell = np.clip((top - mean) / 9, -1.6, 1.6) + noise(x, z, 30, 45) * 0.55 + noise(x, z, 7, 46) * 0.3
    stone = np.where(swell > 0.62, M["crag"], np.where(swell < -0.62, M["rock2"], M["rock"]))
    vein = np.where(swell > 0.62, M["rock"], M["rock2"])
    bend = noise(x, z, 40, 25) * 9 + noise(x, z, 11, 26) * 2.2
    broken = noise(x, z, 10, 47)
    for y in range(g.h):
        body = (y < top) & (y >= floor)
        if not body.any():
            continue
        s = np.floor(y + bend)
        thin = (np.mod(s, 23) < 2) | (np.mod(s + 9, 37) < 1)
        g.cells[y][body] = np.where(thin & (broken > -0.15), vein, stone)[body]
    soft = noise(x, z, 15, 27) + noise(x, z, 5, 28) * 0.5
    e = top - G
    cap = np.where(e < 66, np.where(soft > 0.52, M["moss"], M["grass"]), np.where(e < 118, np.where(soft > 0.1, M["moss"], M["lichen"]), M["lichen"]))
    grows = alive & ((slope <= np.where(e < 40, 3, 2)) | ((flat >= 2) & (e < 150) & (soft > -0.25))) & ~wet
    grows &= (e < 118) | (soft > 0.2)
    paved = ~np.isnan(core)
    grows &= ~paved
    iz, ix = np.nonzero(grows)
    g.cells[top[iz, ix] - 1, iz, ix] = cap[iz, ix]
    low = (e[iz, ix] < 60) & (slope[iz, ix] <= 3)
    g.cells[top[iz, ix][low] - 2, iz[low], ix[low]] = M["silt"]
    weather(g, top, paved)
    top = np.where(g.cells.any(axis=0), g.h - np.argmax(g.cells[::-1] > 0, axis=0), 0)
    level = np.round(G + fall).astype(int)
    iz, ix = np.nonzero(wet & alive)
    for y_offset in (0, 1):
        g.cells[level[iz, ix] - 1 - y_offset, iz, ix] = MATERIAL["water" if y_offset == 0 else "pond"] | LAND
    g.terrain = np.clip(top, 0, 255).astype(np.uint8)
    return dict(top=top, alive=alive, wet=wet, slope=slope, flat=flat, path=~np.isnan(core), bank=bank, x=x, z=z)


def weather(g, top, paved):
    """把石阶之间过平的岩面蚀出竖沟和横缝。路面以下留四格实石，路面上方不长石头。"""
    y0, y1, a, b, c, d = G + 22, G + 186, 8 - g.z0, 206 - g.z0, -62 - g.x0, 84 - g.x0
    cells = g.cells[y0:y1, a:b, c:d]
    solid = cells > 0
    rng = np.random.default_rng(12)
    ribs = noise3(cells.shape, (26, 6, 6), rng) + 0.55 * noise3(cells.shape, (9, 4, 4), rng)
    seams = noise3(cells.shape, (4, 13, 13), rng)
    cut = ribs * 0.8 + seams * 0.55
    level = np.arange(y0, y1)[:, None, None]
    road, height = paved[a:b, c:d], top[a:b, c:d]
    keep = road & (level >= height - 4)

    def open_side(s):
        air = ~np.pad(s, ((0, 0), (1, 1), (1, 1)), constant_values=True)
        return air[:, 2:, 1:-1] | air[:, :-2, 1:-1] | air[:, 1:-1, 2:] | air[:, 1:-1, :-2]

    for need in (0.12, 0.42, 0.66):
        solid &= ~(open_side(solid) & ~keep & (cut > need))
    # 沟旁再垒出几道凸棱，只加在没有路的列上。
    stone = np.broadcast_to(cells.max(axis=0), cells.shape)
    for need in (-0.42, -0.72):
        solid |= open_side(~solid) & ~solid & ~road & (cut < need) & (level < G + 186)
    lone = np.pad(solid, 1).astype(np.int8)
    near = lone[2:, 1:-1, 1:-1] + lone[:-2, 1:-1, 1:-1] + lone[1:-1, 2:, 1:-1] + lone[1:-1, :-2, 1:-1] + lone[1:-1, 1:-1, 2:] + lone[1:-1, 1:-1, :-2]
    solid &= (near > 1) | keep
    for _ in range(3):
        # 太细的石条站不住，削掉。
        lone = np.pad(solid, ((0, 0), (1, 1), (1, 1)), constant_values=True).astype(np.int8)
        beside = lone[:, 2:, 1:-1] + lone[:, :-2, 1:-1] + lone[:, 1:-1, 2:] + lone[:, 1:-1, :-2]
        solid &= (beside > 1) | keep
    fresh = solid & (cells == 0)
    rock = np.array([MATERIAL[m] | LAND for m in ("rock", "rock2", "crag")], dtype=cells.dtype)
    cells[fresh] = np.where(np.isin(stone, rock), stone, rock[0])[fresh]
    cells[~solid] = 0
    # 蚀断了的石头不能悬着：从底面往上连，连不到的去掉。
    shape = [n + 2 for n in g.cells.shape]
    rock = np.pad(g.cells > 0, 1).ravel()
    steps = [k * s for k in (shape[1] * shape[2], shape[2], 1) for s in (1, -1)]
    held = np.zeros_like(rock)
    front = np.flatnonzero(rock[: steps[0] * 14])
    held[front] = True
    while len(front):
        near = np.concatenate([front + s for s in steps])
        front = np.unique(near[rock[near] & ~held[near]])
        held[front] = True
    g.cells[~held.reshape(shape)[1:-1, 1:-1, 1:-1]] = 0


def cascade(g):
    """泉水从悬阁下的岩槽里涌出，一路落到谷底。"""
    y = G + 116
    with g.layer(LAND):
        g.fill(None, SPRING - 1, y - 2, 112, SPRING + 1, y, 113)
        g.fill("stream", SPRING - 1, y - 3, 111, SPRING + 1, y - 3, 114)
        for x in range(SPRING - 3, SPRING + 4):
            d = abs(x - SPRING)
            top = y - 3 - [0, 0, 26, 61][d]
            g.fill("stream", x, G + 3, 111, x, top, 111)
            for _ in range(9 - 2 * d):
                g.box("foam", x + g.rng.uniform(-0.3, 0.3), g.rng.uniform(G + 6, top - 6), 110.47,
                      g.rng.uniform(0.14, 0.4), g.rng.uniform(1.8, 5.5), 0.04)
        for dx in range(-4, 5):
            for zz in range(96, 111):
                if g.get(SPRING + dx, G + 4, zz) and not g.get(SPRING + dx, G + 6, zz):
                    g.fill(None, SPRING + dx, G + 4, zz, SPRING + dx, G + 5, zz)
                    g.set("water", SPRING + dx, G + 3, zz)
        for _ in range(26):
            g.box("foam", SPRING + g.rng.uniform(-3.4, 3.4), G + 3.98, g.rng.uniform(107, 110.4), g.rng.uniform(0.5, 1.2), 0.16, 0.6)


def grand_flight(g, f):
    """宽阶。中间每级高一格、深两格；垂带石外侧是步道，每半格一级，可以直接走上去。"""
    n, half, lane, y, z0 = f["n"], f["w"] // 2, f["lane"], G + f["e"], f["z"]
    curb = half - lane
    side = curb + (lane + 1) / 2
    for s in (-1, 1):
        g.box("ashlar", s * side, y, z0 - 1, lane, 0.5, 1)
        g.box("limestone", s * side, y + 0.41, z0 - 1.5, lane, 0.1, 0.1)
        g.box("granite", s * curb, y, z0 - 1.2, 1.3, 0.5, 1.8)
        g.box("ivory", s * curb, y + 0.5, z0 - 1.1, 0.9, 1.15, 1.2)
        g.box("limestone", s * curb, y + 1.65, z0 - 1.1, 1.1, 0.22, 1.4)
    for j, i in cells(f):
        z, top = z0 + j, y + i + 1
        g.fill("limestone", -half, top - 3, z, half, top - 1, z)
        front, last = j % 2 == 0, i == n - 1
        if front:
            g.box("ivory", 0, top - 0.2, z - 0.46, 2 * curb - 1, 0.215, 0.24)
        for s in (-1, 1):
            g.fill("ashlar", s * (curb + 1), top - 1, z, s * half, top - 1, z)
            g.box("limestone", s * side, top - 0.09, z - 0.5, lane, 0.1, 0.1) if front else None
            if not front and not last:
                g.box("ashlar", s * side, top, z, lane, 0.5, 1)
                g.box("limestone", s * side, top + 0.41, z - 0.5, lane, 0.1, 0.1)
            if not last:
                g.box("ivory", s * curb, top, z, 0.94, 0.5 if front else 1.0, 1)
            # 外侧石栏，头尾各立一根高柱。
            px = s * (half + 1)
            g.fill("sandstone", px, top - 4, z, px, top, z)
            g.box("ivory", px, top + 1, z, 1.12, 0.17, 1.02)
            if j in (0, 2 * n - 1):
                g.box("sandstone", px, top + 1, z, 1.0, 2.2, 1.0)
                g.box("ivory", px, top + 3.2, z, 1.3, 0.3, 1.3)
                g.box("ivory", px, top + 3.5, z, 0.7, 0.6, 0.7)
            elif j % 6 == 5:
                g.box("sandstone", px, top + 1.1, z, 0.76, 1.3, 0.76)
                g.box("ivory", px, top + 2.4, z, 0.96, 0.24, 0.96)
                g.box("ivory", px, top + 2.64, z, 0.5, 0.36, 0.5)


def flight(g, f):
    if "lane" in f:
        return grand_flight(g, f)
    n, w, half, y = f["n"], f["w"], f["w"] // 2, G + f["e"]
    rough = f["side"] == "chain"
    tread = "limestone"
    g.stair(f["x"], y, f["z"], n, w, tread, f["axis"], f["dir"], solid=2)

    def at(i, off):
        return (f["x"] + off, f["z"] + i) if f["axis"] == "z" else (f["x"] + i * f["dir"], f["z"] + off)

    for s in (-1, 1):
        if rough:
            last = None
            for i in range(0, n, 4):
                px, pz = at(i, s * (half + 0.08))
                yy = y + i + 1
                g.box("iron", px, yy, pz, 0.26, 1.24, 0.26)
                g.box("bronze", px, yy + 1.16, pz, 0.36, 0.18, 0.36)
                if last:
                    suspended(g, last, (px, yy + 1.08, pz), 0.3, "iron", 0.13, 5)
                last = (px, yy + 1.08, pz)
            continue
        wall, cap = "ashlar", "limestone"
        for i in range(n):
            px, pz = at(i, s * (half + 1))
            g.fill(wall, px, y + i - 3, pz, px, y + i + 1, pz)
            g.box(cap, px, y + i + 2, pz, 1.12, 0.17, 1.02)
            if i % 6 == 2:
                g.box(wall, px, y + i + 2.1, pz, 0.72, 1.18, 0.72)
                g.box(cap, px, y + i + 3.24, pz, 0.92, 0.22, 0.92)
                g.box(cap, px, y + i + 3.44, pz, 0.46, 0.34, 0.46)


def terrace_floor(g, a, b, c, d, y, wall=True, edge="ashlar"):
    g.floor("paving", a, y, c, b, d)
    for z in (c, d):
        g.floor(edge, a, y, z, b, z)
    for x in (a, b):
        g.floor(edge, x, y, c, x, d)
    if wall:
        for x in (a, b):
            for z in range(c, d + 1):
                g.fill("masonry", x, y - 7, z, x, y - 2, z)
        for x in range(a, b + 1):
            for z in (c, d):
                g.fill("masonry", x, y - 7, z, x, y - 2, z)


def person(g, x, y, z, robe="robe_blue", seat=False, face=0, staff=False):
    """face 为面朝方向：0 向山里，1 向右，2 向山外，3 向左。"""
    dx, dz = [(0, 1), (1, 0), (0, -1), (-1, 0)][face]
    with g.layer(PEOPLE):
        if seat:
            g.box("cloth", x, y, z, 1.06, 0.13, 1.06)
            g.box(robe, x, y + 0.13, z, 0.94, 0.27, 0.84)
            y += 0.36 - 0.61
        else:
            for s in (-0.13, 0.13):
                g.box("hair", x + s * abs(dz), y, z + s * abs(dx), 0.23, 0.2, 0.23)
            g.box(robe, x, y + 0.17, z, 0.5 if dz else 0.34, 0.47, 0.5 if dx else 0.34)
        g.box(robe, x, y + 0.61, z, 0.5 if dz else 0.3, 0.68, 0.5 if dx else 0.3)
        g.box("hair", x, y + 0.72, z, 0.54 if dz else 0.33, 0.1, 0.54 if dx else 0.33)
        for s in (-0.34, 0.34):
            g.box(robe, x + s * abs(dz), y + 0.64, z + s * abs(dx), 0.21, 0.62, 0.21)
        g.box("skin", x, y + 1.31, z, 0.47, 0.47, 0.47)
        g.box("hair", x - dx * 0.05, y + 1.62, z - dz * 0.05, 0.51, 0.21, 0.51)
        g.box("hair", x - dx * 0.22, y + 1.3, z - dz * 0.22, 0.49 if dz else 0.1, 0.45, 0.49 if dx else 0.1)
        g.box("hair", x, y + 1.82, z, 0.2, 0.15, 0.2)
        if staff:
            g.box("pole", x + 0.48 * abs(dz) + dx * 0.2, y, z + 0.48 * abs(dx) + dz * 0.2, 0.09, 1.9, 0.09)


def gable_roof(g, cx, base, cz, rx, rz, rise, axis="z", over=2, end=1):
    """民居的双坡顶：直檐、平脊、两头露出封檐板，不起翘角。"""
    a, b = (rx, rz) if axis == "x" else (rz, rx)
    b += over
    long = 2 * (a + end) + 1

    def part(mat, u, v, y, w, d, h):
        if axis == "x":
            g.box(mat, cx + u, base + y, cz + v, w, h, d)
        else:
            g.box(mat, cx + v, base + y, cz + u, d, h, w)

    def course(i):
        return round(2 * rise * (i / b) ** 1.16) / 2

    with g.layer(ROOF):
        for i in range(b + 1):
            t, thick = course(i), max(0.6, course(i) - course(max(0, i - 1)) + 0.16)
            for sign in (-1, 1) if i < b else (1,):
                v = (b - i) * sign
                part("glaze", 0, v, t + 0.52 - thick, long, 1.008, thick)
                for s in (-1, 1):
                    part("log", s * (a + end + 0.42), v, t - 0.28, 0.2, 1.03, 0.66)
                    if i >= over and t > 0.3:
                        part("wall", s * a, v, -0.05, 0.72, 1, t)
                if i == 0:
                    part("edge", 0, v + 0.47 * sign, 0.12, long, 0.14, 0.3)
                    for k in range(int(long // 2)):
                        part("pole", (k + 0.5) * 2 - long / 2 + 0.3, v - 0.2 * sign, -0.32, 0.34, 1.2, 0.26)
        for s in (-1, 1):
            part("log", s * (a + 0.4), 0, 0, 0.2, 0.42, rise)
            part("edge", s * (a + end + 0.1), 0, rise + 0.86, 0.9, 0.62, 0.44)
        part("edge", 0, 0, rise + 0.42, long + 0.5, 0.86, 0.46)


def plaster(g, c, y, plane, length, h, side, sign, windows=()):
    """白灰墙，木柱露在外面。windows 为窗的中心和宽。"""
    def course(m, u, v, t, w, r, d):
        if side:
            g.box(m, plane + sign * t, y + v, c + u, d, r, w)
        else:
            g.box(m, c + u, y + v, plane + sign * t, w, r, d)

    course("masonry", 0, 0, 0, length, 0.95, 0.8)
    course("wall", 0, 0.95, 0, length, h - 0.95, 0.7)
    course("log", 0, h - 0.5, 0, length + 0.4, 0.5, 0.94)
    n = max(2, round(length / 4))
    for k in range(n + 1):
        course("log", length * (k / n - 0.5), 0, 0, 0.46, h, 0.92)
    for u, w in windows:
        a, b = (plane, c + u) if side else (c + u, plane)
        panel(g, a + (sign * 0.26 if side else 0), y + 1.9, b + (0 if side else sign * 0.26), w, 1.9, side, "amber", "log", sign)


def house(g, x, z, rx, rz, face, h=5, upper=False, shop=True):
    """临街铺屋。屋脊顺着街向，门脸是木板，其余是白灰墙。"""
    y = G + 1
    g.clear_land(x - rx - 2, G, z - rz - 2, x + rx + 2, G + 22, z + rz + 2)
    g.fill("masonry", x - rx - 1, G - 2, z - rz - 1, x + rx + 1, G, z + rz + 1)
    g.fill("cedar", x - rx + 1, G, z - rz + 1, x + rx - 1, G, z + rz - 1)
    front, back = x + face * rx, x - face * rx
    g.fill("ashlar", front + face * 2, G - 1, z - 2, front + face * 2, G - 1, z + 2)
    g.box("ashlar", front + face * 2, G, z, 1, 0.5, 4.4)
    facade(g, z, y, front, 2 * rz, h, 3, True, face, False)
    plaster(g, z, y, back, 2 * rz, h, True, -face, [(-rz * 0.5, 1.8), (rz * 0.5, 1.8)])
    for s in (-1, 1):
        plaster(g, x, y, z + s * rz, 2 * rx, h, False, s, [(-face * rx * 0.3, 1.7)])
    lamp(g, front + face * 1.1, y + h - 1.0, z + 2.4, 0.8, stem=0.5, frame="iron")
    top = y + h
    if upper:
        # 楼下只在门脸一侧出腰檐，楼上退进一格。
        with g.layer(ROOF):
            for i in range(3):
                g.box("glaze", front + face * (2.4 - i), top - 0.6 + i * 0.5, z, 1.01, 0.66, 2 * rz + 3)
            g.box("edge", front + face * 2.9, top - 0.62, z, 0.14, 0.3, 2 * rz + 3)
        g.fill("cedar", x - rx, round(top), z - rz, x + rx, round(top), z + rz)
        top += 1
        facade(g, z, top, front, 2 * rz, 4.4, 0, True, face, False)
        plaster(g, z, top, back, 2 * rz, 4.4, True, -face, [(0, 1.8)])
        for s in (-1, 1):
            plaster(g, x, top, z + s * rz, 2 * rx, 4.4, False, s, [(0, 1.8)])
        top += 4.4
    gable_roof(g, x, top, z, rx, rz, 3.5 + 0.5 * (rx > 5))
    if shop:
        # 门边挑一面布招。
        zz = z - rz * 0.72
        g.box("pole", front + face * 1.4, y + 4.4, zz, 2.6, 0.18, 0.18)
        g.box("sage" if upper else "silk", front + face * 2.0, y + 1.9, zz, 1.1, 2.4, 0.12)


def stall(g, x, z, cloth="awning"):
    for s in (-1, 1):
        for t in (-1, 1):
            g.box("pole", x + s * 1.4, G, z + t * 1.9, 0.24, 3.1 + (0.4 if s * x < 0 else 0), 0.24)
    for k in range(5):
        g.box(cloth if k % 2 == 0 else "cloth", x, G + 3.12, z - 1.8 + k * 0.9, 3.7, 0.14, 0.9)
    g.box("oak", x, G + 0.8, z, 1.5, 0.16, 3.6)
    g.box("cedar", x, G, z, 1.2, 0.8, 3.2)
    for k, m in enumerate(("straw", "jade", "red", "gilt")):
        g.box(m, x, G + 0.96, z - 1.2 + k * 0.8, 0.7, 0.3, 0.52)


def paifang(g, z):
    y = G
    for x, h, w in [(-7.4, 17.2, 1.7), (7.4, 17.2, 1.7), (-16, 12.4, 1.5), (16, 12.4, 1.5)]:
        g.box("ashlar", x, y, z, w + 1.7, 1.2, 4.6)
        g.box("limestone", x, y + 1.2, z, w + 1.0, 0.5, 3.8)
        g.box("ivory", x, y + 1.7, z, w, h - 1.7, w)
        for s in (-1, 1):
            g.box("limestone", x, y + 1.7, z + s * 1.3, w * 0.6, 2.7, 0.96)
            g.box("limestone", x, y + 4.3, z + s * 1.1, w * 0.5, 0.8, 0.6)
        for k in (0.36, 0.62, 0.86):
            g.box("brass", x, y + h * k, z, w + 0.16, 0.24, w + 0.16)
    for a, b, h in [(-7.4, 7.4, 10.6), (-16, -7.4, 7.9), (7.4, 16, 7.9)]:
        for dy, m, t, d in [(0, "limestone", 1.0, 1.25), (1.08, "jade2", 1.6, 0.8), (2.75, "limestone", 0.76, 1.25)]:
            g.box(m, (a + b) / 2, y + h + dy, z, b - a, t, d)
        n = 7 if b - a > 9 else 4
        for k in range(n):
            u = a + (b - a) * (k + 0.5) / n
            for s in (-1, 1):
                g.box("jade3", u, y + h + 1.3, z + s * 0.47, (b - a) / n * 0.66, 1.1, 0.14)
                bracket(g, u, y + h + 3.5, z, 0, s, True)
    g.box("limestone", 0, y + 14.1, z, 14.8, 3.3, 1.9)
    nameplate(g, 0, y + 14.35, z - 1.05, "通天之阶", 2.85)
    with g.layer(0):
        hip_roof(g, 0, y + 18, z, 8, 1, 3, 2, "temple")
        for s in (-1, 1):
            hip_roof(g, s * 12, y + 12.7, z, 4, 1, 2.4, 1, "temple")
    for s in (-1, 1):
        lamp(g, s * 5.4, y + 10.5, z - 0.9, 1.3, stem=0.8)


def pavilion(g, x, y, z, r, h, style="temple", double=False, size=0.8):
    for s in (-1, 1):
        for t in (-1, 1):
            post(g, x + s * r, y, z + t * r, h, "red", size)
        g.box("wine", x, y + h - 0.6, z + s * r, 2 * r, 0.55, 0.7)
        g.box("wine", x + s * r, y + h - 0.6, z, 0.7, 0.55, 2 * r)
        lamp(g, x + s * r * 0.8, y + h - 0.7, z - r - 0.7, 0.86, stem=0.7)
    if double:
        hip_roof(g, x, y + h, z, r, r, 1.5, 2, style, belt=2)
        g.fill("wine", x - r + 1, int(y + h) + 1, z - r + 1, x + r - 1, int(y + h) + 2, z + r - 1)
        for s in (-1, 1):
            panel(g, x, y + h + 1.4, z + s * (r - 0.6), 2 * r - 2.4, 1.6, False, "amber", "wine", s)
            panel(g, x + s * (r - 0.6), y + h + 1.4, z, 2 * r - 2.4, 1.6, True, "amber", "wine", s)
        hip_roof(g, x, y + h + 3, z, r - 1, r - 1, r * 0.95, 2, style)
    else:
        hip_roof(g, x, y + h, z, r, r, r * 0.95, 2, style)


def stele(g, x, y, z, w=2.2, h=5.2, base=True, lean=0):
    if base:
        g.box("granite", x, y, z, w + 1.5, 0.75, 2.9)
        g.box("stone", x, y + 0.75, z, w + 0.7, 0.5, 1.9)
        g.box("granite", x, y + 0.5, z - 1.9, 1.1, 1.05, 1.3)
        y += 1.2
    g.box("tablet", x + lean, y, z, w, h, 0.72)
    g.box("jade2", x + lean, y + h, z, w + 0.4, 0.9, 0.9)
    g.box("jade", x + lean, y + h + 0.9, z, w * 0.6, 0.42, 0.8)


def village(g):
    with shifted(g, TOWN):
        town(g)


def town(g):
    g.floor("paving", -4, G, -257, 4, -167)
    for s in (-1, 1):
        g.floor("ashlar", 5 * s, G, -257, 5 * s, -167)
    g.floor("limestone", -20, G, -175, 20, -161)
    # 镇口石桥跨过溪水。
    def rise(z):
        return max(0, round(2.2 - ((z + 238.5) / 5.2) ** 2))

    for z in range(-247, -230):
        arch = rise(z)
        g.fill("ashlar", -5, G - 1, z, 5, G - 1 + arch, z)
        g.fill("limestone", -4, G - 1 + arch, z, 4, G - 1 + arch, z)
        if arch < rise(z + 1) or arch < rise(z - 1):
            g.box("limestone", 0, G + arch, z, 9, 0.5, 1)
        if abs(z + 238.5) < 4:
            g.fill(None, -5, G - 4, z, 5, G - 2, z)
            g.fill("water", -5, G - 3, z, 5, G - 3, z)
        for s in (-1, 1):
            g.box("limestone", s * 5, G + arch, z, 0.5, 0.95, 1)
            if z % 3 == 0:
                g.box("ivory", s * 5, G + arch, z, 0.72, 1.45, 0.72)
    left = [(-16, -220, 6, 7, True), (-15, -201, 5, 6, False), (-15, -184, 5, 6, False)]
    right = [(15, -221, 5, 6, False), (16, -202, 6, 7, True), (15, -184, 5, 6, False)]
    for x, z, rx, rz, up in left + right:
        house(g, x, z, rx, rz, 1 if x < 0 else -1, upper=up)
    for x, z, rx, rz in [(-35, -210, 5, 6), (-34, -190, 5, 5), (35, -212, 5, 5), (34, -193, 5, 6)]:
        house(g, x, z, rx, rz, 1 if x < 0 else -1, shop=False)
        a, b = (x + rx + 2, -11) if x < 0 else (11, x - rx - 2)
        g.floor("grit", min(a, b), G, z - 1, max(a, b), z + 1)
    for x, z, c in [(-7.6, -210.5, "awning"), (7.6, -211.5, "sage"), (-7.6, -192.5, "silk"), (7.6, -192.8, "awning")]:
        stall(g, x, z, c)
    for z in range(-226, -176, 12):
        for s in (-1, 1):
            stone_lamp(g, 6 * s, G, z, scale=0.9)
    # 登阶人把用旧的竹杖留在牌坊边。
    for s in (-1, 1):
        x, z = s * 24, -168
        for t in (-1, 1):
            g.box("cedar", x + t * 2, G, z, 0.3, 1.7, 0.3)
        for yy in (0.6, 1.5):
            g.box("wood", x, G + yy, z, 4.4, 0.18, 0.3)
        for k in range(9):
            g.beam("straw" if k % 3 else "pole", (x - 1.8 + k * 0.45, G, z - 0.5), (x - 1.7 + k * 0.45, G + 2.3 + (k % 3) * 0.2, z + 0.2), 0.12)
    paifang(g, -166)
    for x, z, h, kind in [(-29, -172, 11, "red"), (29, -173, 12, "red"), (-24, -230, 10, "gold"), (25, -232, 10, "red"),
                          (-44, -200, 10, "green"), (45, -202, 11, "green"), (-26, -201, 9, "red"), (26, -182, 9, "gold")]:
        tree(g, x, G, z, h, kind)


def arena(g, n, y, ring="ashlar", inner="limestone", base="paving"):
    """战台地面：外圈一道镶边标出交手的范围，内圈细一道，四个正方向各嵌一枚石钉。"""
    cx, cz, r = ARENAS[n]
    for x in range(-18, 19):
        for z in range(-18, 19):
            d = hypot(x, z)
            m = ring if r - 1.2 < d <= r + 0.3 else inner if abs(d - r * 0.55) < 0.55 else base if d <= r else None
            if m and d > r - 3.4 and min(abs(x), abs(z)) < 1.5:
                m = ring
            if m and g.get(cx + x, y - 1, cz + z):
                g.set(m, cx + x, y - 1, cz + z)


def parapet(g, floor, y, skip=()):
    """沿平台外缘垒一圈矮石栏，skip 里的格子留作通路。"""
    edge = [(x, z) for x, z in floor if (x, z) not in skip and any((x + a, z + b) not in floor for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1)))]
    for x, z in edge:
        if g.get(x, y, z) or not g.get(x, y - 1, z):
            continue
        g.box("sandstone", x, y, z, 1, 0.78, 1)
        g.box("ivory", x, y + 0.78, z, 1.06, 0.17, 1.06)
        if (x * 3 + z * 5) % 11 == 0:
            g.box("sandstone", x, y + 0.9, z, 0.7, 0.9, 0.7)
            g.box("ivory", x, y + 1.8, z, 0.92, 0.22, 0.92)


def banner(g, x, y, z, cloth="wine", face=1):
    """战旗：石座、长杆、一幅竖旗。"""
    g.box("granite", x, y, z, 1.5, 0.6, 1.5)
    g.box("limestone", x, y + 0.6, z, 1.0, 0.4, 1.0)
    g.box("pole", x, y + 1, z, 0.34, 9.4, 0.34)
    g.box("brass", x, y + 10.4, z, 0.56, 0.4, 0.56)
    g.box("pole", x + face * 0.95, y + 9.5, z, 2.3, 0.2, 0.2)
    g.box(cloth, x + face * 1.1, y + 4.1, z, 1.7, 5.4, 0.12)
    g.box("gilt", x + face * 1.1, y + 4.1, z, 1.74, 0.24, 0.16)
    g.box("gilt", x + face * 1.1, y + 8.7, z, 1.74, 0.24, 0.16)


def lower_terraces(g):
    # 第一台：中间是整块战坪，碑亭退到右边，历代碑林靠在左边。
    y = G + 18
    terrace_floor(g, -32, 32, -184, -149, y)
    arena(g, 1, y)
    for s in (-1, 1):
        rail(g, s * 32, -184, s * 32, -149, y, "white")
        rail(g, s * 12.6, -184, s * 32, -184, y, "white")
        rail(g, s * 11, -149, s * 32, -149, y, "white")
        for z in (-182.4, -150.6):
            stone_lamp(g, s * 13, y, z)
    g.fill("ashlar", 20, y, -172, 30, y, -162)
    pavilion(g, 25, y + 1, -167, 4, 7.8, "temple", True, 0.9)
    stele(g, 25, y + 1, -167, 3.2, 4.7)
    for k, (x, z, h) in enumerate([(-29.4, -181, 3.4), (-24.6, -180.6, 4.6), (-29.2, -175.6, 2.9), (-24.4, -174.8, 5.2), (-29.4, -170, 4.4),
                                   (-22.6, -167, 3.6), (-29.2, -163.6, 4.1), (-24.6, -159.6, 3.1), (-29.4, -157, 5.0), (-24.4, -153.4, 3.8)]):
        stele(g, x, y, z, 1.5 + 0.1 * (k % 3), h, k % 3 == 0, 0.0)
    with shifted(g, -42):
        rest_terrace(g)
    # 第三台：关前一片广场，两边立战旗，关楼骑在路上。
    y = G + 54
    terrace_floor(g, -23, 23, -60, -12, y)
    arena(g, 3, y, "granite")
    for s in (-1, 1):
        rail(g, s * 23, -60, s * 23, -12, y, "white")
        rail(g, s * 11, -60, s * 23, -60, y, "white")
        rail(g, s * 9.6, -12, s * 23, -12, y, "white")
        for z in (-57, -42, -27.5):
            banner(g, s * 20.6, y, z, "wine" if z != -42 else "robe_blue", -s)
        for z in (-49.5, -34.5):
            stone_lamp(g, s * 20.6, y, z)
    with shifted(g, -9):
        gate(g)


def rest_terrace(g):
    # 第二台：靠左一排长廊，右边引来一眼山泉。
    y = G + 36
    terrace_floor(g, -24, 24, -70, -55, y)
    for s in (-1, 1):
        rail(g, s * 24, -70, s * 24, -55, y, "white")
        rail(g, s * 9.6, -70, s * 24, -70, y, "white")
        rail(g, s * 12.6, -55, s * 24, -55, y, "white")
        stone_lamp(g, s * 11, y, -56)
    g.floor("cedar", -22, y + 1, -69, -15, -56)
    for z in (-68, -64, -60.5, -57):
        for x in (-21.4, -15.6):
            post(g, x, y + 1, z, 4.9, "red", 0.6)
    for x in (-21.4, -15.6):
        line(g, "wine", x, -68, x, -57, y + 5.4, 0.5, 0.6)
    rail(g, -21.4, -68, -21.4, -57, y + 1, "red")
    hip_roof(g, -18, y + 5.9, -62, 3, 6, 2.7, 2, "hall", "z")
    for z in (-65.5, -59.5):
        g.box("oak", -18.6, y + 1.75, z, 1.5, 0.16, 2.2)
        g.box("cedar", -18.6, y + 1, z, 0.5, 0.75, 1.2)
        for s in (-1, 1):
            g.box("wood", -18.6 + s * 1.25, y + 1, z, 0.55, 0.48, 1.9)
        lamp(g, -18.6, y + 5.3, z, 0.8, stem=0.8)
    for dx, dz in octarea(3):
        g.set("water", 17 + dx, y - 1, -62 + dz)
    for k in range(16):
        a = 2 * pi * k / 16
        g.box("rock2" if k % 2 else "rock", 17 + 3.9 * cos(a), y - 0.1, -62 + 3.9 * sin(a), 1.3, 0.5 + 0.35 * (k % 3), 1.3)
    tree(g, 21, y, -57, 8, "red")


def gate(g):
    """关楼骑在路上，门洞是唯一通道。两扇门板平时推开，靠在门洞两壁。"""
    y = G + 54
    for s in (-1, 1):
        g.box("lacquer", s * 4.28, y, -13.0, 0.34, 5.7, 4.2)
        for a in range(4):
            for b in range(5):
                g.box("brass", s * 4.06, y + 0.7 + b * 1.05, -14.5 + a, 0.12, 0.24, 0.24)
    g.fill("masonry", -16, y, -15, 16, y + 8, -7)
    for x in (-16, 16):
        g.fill("ashlar", x, y, -15, x, y + 8, -7)
    g.fill(None, -4, y, -15, 4, y + 5, -7)
    g.fill(None, -3, y + 6, -15, 3, y + 6, -7)
    g.floor("limestone", -16, y + 10, -15, 16, -7)
    for z in (-15.6, -6.4):
        for s in (-1, 1):
            g.box("ashlar", s * 4.6, y, z, 1.1, 6.6, 0.5)
            g.box("ashlar", s * 3.4, y + 6.2, z, 1.6, 0.9, 0.5)
            lamp(g, s * 6.8, y + 6.4, z + (-0.5 if z < -10 else 0.5), 1.15, stem=0.6)
        g.box("ashlar", 0, y + 6.9, z, 6.2, 0.9, 0.55)
    g.box("iron", 0, y + 7.7, -15.6, 8.4, 2.3, 0.4)
    nameplate(g, 0, y + 7.8, -15.86, "登云关", 2.05)
    for s in (-1, 1):
        for z in range(-15, -6, 2):
            g.fill("masonry", 16 * s, y + 10, z, 16 * s, y + 10, z)
        rail(g, 12.6 * s, -15, 16 * s, -15, y + 10, "white")
    for z in (-14, -8):
        facade(g, 0, y + 10, z, 22, 6, 3, False, -1 if z == -14 else 1)
    for s in (-1, 1):
        facade(g, -11, y + 10, 11 * s, 6, 6, 0, True, s)
        for z in (-14, -8):
            for x in (4, 7.6, 11):
                post(g, x * s, y + 10, z + (-0.7 if z == -14 else 0.7), 6.1, "red", 0.7)
    hip_roof(g, 0, y + 15.7, -11, 11, 3, 1.5, 3, "temple", belt=2)
    g.fill("wine", -9, y + 17, -12, 9, y + 18, -10)
    for z in (-12.6, -9.4):
        panel(g, 0, y + 17.1, z, 17.4, 1.9, False, "amber", "wine", -1 if z < -11 else 1)
    hip_roof(g, 0, y + 19.2, -11, 9, 2, 3.4, 2, "temple")


def heart_terrace(g):
    y, (cx, cz, r) = G + 72, ARENAS[4]
    g.oct("paving", 0, y - 1, cz, 19)
    g.oct("ashlar", 0, y - 1, cz, 19, 17)
    g.oct("jade2", 0, y - 1, cz, 14, 13)
    g.oct("limestone", 0, y - 1, cz, 8)
    g.oct("jade3", 0, y - 1, cz, 5, 4)
    g.oct("brass", 0, y - 1, cz, 1)
    floor = {(x, cz + z) for x, z in octarea(19)}
    parapet(g, floor, y, {(x, z) for x, z in floor if abs(x) <= 8})
    # 八根旧柱围在台边，断柱不补。
    for k in range(8):
        # 每边四根，中间留出石阶的宽度。
        a = [20, 48, 132, 160, 200, 228, 312, 340][k] * pi / 180
        x, z = 18.5 * cos(a), cz + 18.5 * sin(a)
        h = [9.4, 9.4, 3.1, 9.4, 5.2, 9.4, 9.4, 2.2][k]
        g.box("granite", x, y, z, 2.1, 0.6, 2.1)
        g.box("limestone", x, y + 0.6, z, 1.25, h, 1.25)
        for q in (0.2, 0.75):
            g.box("jade2", x, y + 0.6 + h * q, z, 1.38, 0.24, 1.38)
        if h > 9:
            g.box("granite", x, y + h + 0.6, z, 1.9, 0.5, 1.9)
            g.box("blue", x, y + h + 1.1, z, 0.8, 0.8, 0.8)
            g.box("granite", x, y + h + 1.9, z, 1.6, 0.35, 1.6)
        else:
            g.box("limestone", x + 0.2, y + h + 0.6, z - 0.1, 0.8, 0.4, 0.7)
    robes = ["robe_grey", "robe_green", "robe_brown", "robe_white"]
    for k, a in enumerate((34, 146, 214, 326)):
        person(g, 17.4 * cos(a * pi / 180), y, cz + 17.4 * sin(a * pi / 180), robes[k], True, 1 if k in (1, 2) else 3)


def broken_bridge(g):
    y = G + 88
    g.floor("paving", -13, y, 62, 13, 71)
    for s in (-1, 1):
        for z in (62, 71):
            stone_lamp(g, s * 10.6, y, z, True)
        rail(g, s * 13, 63, s * 13, 71, y, "white")
        rail(g, s * 4.8, 71.4, s * 13, 71.4, y, "white")
    g.floor("paving", -12, y, 104, 2, 114)
    rail(g, -12, 104, -4.8, 104, y, "white")
    rail(g, -12, 104, -12, 113, y, "white")
    # 两头的石拱各剩一截，断口参差，中段换成铁索木板。
    broken = [0, -1, 1, 0, 2, 1, 0]
    for end, sign in ((72, 1), (103, -1)):
        for i in range(12):
            z = end + sign * i
            for k, x in enumerate(range(-3, 4)):
                if i > 9 + broken[k] * 0.9:
                    continue
                depth = 1 + round(9 * (1 - i / 11.5) ** 2.1)
                g.fill("limestone", x, y - 1, z, x, y - 1, z)
                g.fill("ashlar", x, y - 1 - depth, z, x, y - 2, z)
            if i < 9:
                for s in (-1, 1):
                    g.box("limestone", s * 3.1, y, z, 0.4, 0.9, 1)
                    if i % 3 == 0:
                        g.box("ivory", s * 3.1, y, z, 0.7, 1.5, 0.7)
    a, b = 80.5, 94.5
    for s in (-1, 1):
        for z in (a, b):
            g.box("iron", s * 2.2, y, z, 0.5, 2.1, 0.5)
            g.box("bronze", s * 2.2, y + 2.1, z, 0.7, 0.3, 0.7)
        suspended(g, (s * 2.2, y + 1.8, a), (s * 2.2, y + 1.8, b), 1.5, "iron", 0.22, 16)
        suspended(g, (s * 1.7, y - 0.2, a), (s * 1.7, y - 0.2, b), 1.5, "iron", 0.26, 16)
    for k in range(14):
        z = a + 0.5 + k
        t = (z - a) / (b - a)
        if k in (4, 9):
            continue
        g.box("cedar" if k % 3 else "pole", 0.1 * (k % 2), y - 0.12 - 6 * t * (1 - t), z, 3.9, 0.2, 0.82)


def bell_terrace(g):
    """崖上伸出的大石坪。前面整块留空，钟亭退在后面靠山处。"""
    y, x, z = G + 114, 56, 128
    floor = set()
    for px in range(26, 74):
        for pz in range(82, 137):
            if g.get(px, y - 1, pz) in STONES and not g.get(px, y, pz):
                floor.add((px, pz))
                n = float(noise(px, pz, 5, 55))
                g.set("ashlar" if n < 0.3 else "moss" if n > 0.5 else "slab", px, y - 1, pz)
    # 山石凿平的台面，石色深，接缝里长着苔。
    arena(g, 6, y, "granite", "granite", "ashlar")
    for px, pz in floor:
        n = float(noise(px, pz, 4, 56)) + 0.4 * float(noise(px, pz, 1.7, 57))
        if n > 0.62 and g.get(px, y - 1, pz) == MATERIAL["ashlar"]:
            g.set("moss" if n > 0.86 else "slab", px, y - 1, pz)
    steps = {(px, pz) for px, pz in floor if px <= 31 and 105 <= pz <= 121}
    parapet(g, floor, y, steps | {(px, pz) for px, pz in floor if pz > 121})
    for px, pz in ((36, 90), (64, 90), (67.4, 113.5)):
        stone_lamp(g, px, y, pz)
    g.fill("ashlar", x - 6, y, z - 6, x + 6, y, z + 6)
    g.box("limestone", x, y, z - 6.75, 5, 0.5, 0.5)
    g.floor("limestone", x - 5, y + 1, z - 5, x + 5, z + 5)
    pavilion(g, x, y + 1, z, 5, 8.6, "temple", True, 0.95)
    for m, yy, w, h in [("brass", 2.3, 4.0, 0.34), ("patina", 2.64, 3.7, 1.0), ("brass", 3.64, 3.66, 0.18), ("patina", 3.82, 3.5, 1.5),
                        ("brass", 5.32, 3.4, 0.18), ("patina", 5.5, 3.1, 0.8), ("patina", 6.3, 2.2, 0.5), ("bronze", 6.8, 0.8, 1.9)]:
        g.box(m, x, y + 1 + yy - 1, z, w, h, w * 0.74)
        g.box(m, x, y + 1 + yy - 1, z, w * 0.74, h, w)
    g.box("log", x, y + 3.2, z - 4.0, 0.62, 0.62, 3.2)
    for t in (-5, -3):
        g.beam("iron", (x, y + 3.8, z + t), (x, y + 8.8, z + t), 0.12)


def hanging_hall(g):
    y = G + 140
    # 栈道从石阶口贴着岩壁通到悬阁。
    g.fill(None, -20, y, 104, 2, y + 9, 120)
    g.fill(None, -42, y, 100, -18, y + 26, 114)
    g.floor("cedar", -18, y, 113, 2, 118)
    g.floor("sandstone", -2, y, 115, 2, 121)
    for x in range(-18, 2, 4):
        g.box("log", x, y - 1.5, 115.5, 0.6, 0.6, 6.6)
        g.beam("log", (x, y - 1.3, 112.8), (x, y - 8, 118.6), 0.55)
    rail(g, -18, 112.8, 2, 112.8, y, "red")
    for x in range(-16, 2, 6):
        post(g, x, y, 113.3, 4.4, "red", 0.5)
        post(g, x, y, 117.8, 4.4, "red", 0.5)
        lamp(g, x + 3, y + 3.8, 113.6, 0.8, stem=0.5)
    hip_roof(g, -9, y + 4.4, 116, 8, 2, 1.9, 1, "hall")
    # 悬阁：后半落在岩台，前半由斜撑挑出。
    g.floor("cedar", -41, y, 103, -19, 114)
    g.fill("log", -41, y - 2, 103, -19, y - 2, 103)
    for x in range(-40, -18, 5):
        g.box("log", x, y - 2.4, 109, 0.8, 0.8, 13)
        g.beam("log", (x, y - 2, 104), (x, y - 15, 115.5), 0.85)
        g.beam("wood", (x, y - 2, 109), (x, y - 11, 115.5), 0.6)
    g.floor("paving", -38, y, 115, -19, 129)
    rail(g, -41, 103, -19, 103, y, "red")
    rail(g, -41, 103, -41, 114, y, "red")
    rail(g, -19, 103, -19, 112, y, "red")
    cx, cz = -30, 109
    for z in (cz - 4, cz + 4):
        facade(g, cx, y, z, 16, 5.6, 3, False, -1 if z < cz else 1)
    for s in (-1, 1):
        facade(g, cz, y, cx + s * 8, 8, 5.6, 0, True, s)
        for t in (-1, 1):
            post(g, cx + s * 9.4, y, cz + t * 5.2, 5.7, "red", 0.66)
            lamp(g, cx + s * 4.4, y + 4.6, cz + t * 5.4, 0.9, stem=0.7)
    hip_roof(g, cx, y + 5.4, cz, 9, 5, 1.5, 2, "temple", belt=2)
    y2 = y + 7
    g.fill("cedar", cx - 7, y2 - 1, cz - 3, cx + 7, y2 - 1, cz + 3)
    for z in (cz - 3, cz + 3):
        facade(g, cx, y2, z, 13, 4.6, 0, False, -1 if z < cz else 1)
    for s in (-1, 1):
        facade(g, cz, y2, cx + s * 6.5, 6, 4.6, 0, True, s)
    hip_roof(g, cx, y2 + 4.5, cz, 7, 3, 3.4, 2, "temple")
    # 岩壁上的坐关洞。
    for k, x in enumerate((-36, -31, -26)):
        z = 130
        g.fill(None, x - 1, y, z - 1, x + 1, y + 2, z + 3)
        g.fill("sandstone", x - 1, y - 1, z, x + 1, y - 1, z + 3)
        for s in (-1, 1):
            g.box("cedar", x + s * 1.7, y, z - 0.9, 0.45, 3.4, 0.5)
        g.box("cedar", x, y + 3.2, z - 0.9, 4.1, 0.5, 0.6)
        g.box("lamp", x + 0.9, y + 1.9, z + 2.6, 0.4, 0.5, 0.4)
        if k != 1:
            person(g, x, y, z + 1.6, ["robe_white", "", "robe_grey"][k], True, 2)


def thunder_terrace(g):
    y = G + 166
    # 遭过雷的老松靠外崖生长：朝石阶的一面焦黑，枝叶全压向崖外。
    trunk = [(26, 0, 130), (26, 4, 129), (28, 8, 128), (30, 12, 126), (32, 14, 124)]
    wood = {}
    for a, b in zip(trunk, trunk[1:]):
        limb(wood, a, b)
    for a, b in [((29, 11, 127), (23, 14, 128)), ((28, 8, 128), (32, 10, 131)), ((31, 13, 125), (37, 15, 125)), ((32, 14, 124), (30, 18, 122))]:
        limb(wood, a, b)
    wood[26, 0, 130] = "bark"
    burnt = {}
    for px, py, pz in wood:
        if py <= 12 and pz >= 126:
            burnt[px - 1, py, pz] = "coal"
            if py <= 5:
                burnt[px, py, pz - 1] = "coal"
                wood = {**wood, (px + 1, py, pz): "bark"}
    for (px, py, pz), role in [*burnt.items(), *wood.items()]:
        g.set(role, px, y + py, pz)
    for a, b in zip(trunk[:3], trunk[1:4]):
        g.beam("blue", (a[0] - 1.56, y + a[1] + 0.4, a[2]), (b[0] - 1.56, y + b[1] - 0.4, b[2]), 0.14)
    # 劈断的一枝留着白茬。
    g.beam("coal", (25, y + 5.5, 129), (22, y + 7.5, 127), 0.75)
    g.beam("endgrain", (22, y + 7.5, 127), (21.5, y + 8, 126.5), 0.5)
    with g.layer(LAND):
        for cx, cy, cz, r in [(38, 15, 125, 3), (34, 16, 122, 4), (30, 18, 122, 3), (35, 18, 125, 3), (23, 15, 128, 3), (33, 10, 132, 3), (28, 16, 126, 2)]:
            for dx, dz in octarea(r):
                d = hypot(dx, dz)
                if d > r - 0.4 and g.rng.random() < 0.4:
                    continue
                for v in range(1 + (d < r * 0.8) + (d < r * 0.4)):
                    if not g.get(cx + dx, y + cy + v, cz + dz):
                        g.set("needles" if v == 0 else "pine", cx + dx, y + cy + v, cz + dz)
    for x in range(6, 36):
        for z in range(121, 138):
            if g.get(x, y - 1, z) in STONES and not g.get(x, y, z) and float(noise(x, z, 5, 51)) > 0.1:
                g.set("moss", x, y - 1, z)
    for x, z, h in [(32, 135, 4.6), (22, 136, 2.4), (15, 136, 1.3)]:
        g.box("granite", x, y, z, 1.8, 0.5, 1.8)
        g.box("ashlar", x, y + 0.5, z, 1.15, h, 1.15)
        g.box("ashlar", x + 0.2, y + 0.5 + h, z, 0.6, 0.45, 0.7)
    g.box("ashlar", 21.5, y, 123, 4.2, 1.1, 1.1)


def summit(g):
    y = G + 190
    for x in range(-18, 22):
        for z in range(139, 193):
            if g.get(x, y - 1, z) and not g.get(x, y, z):
                g.set("paving", x, y - 1, z)
    for x in range(-32, 33):
        for z in range(136, 195):
            if g.get(x, y - 1, z) in STONES and not g.get(x, y, z):
                n = float(noise(x, z, 7, 50))
                if n > -0.1:
                    g.set("moss" if n > 0.15 else "lichen", x, y - 1, z)
    g.floor("sandstone", -31, y, 131, -18, 137)
    g.floor("sandstone", -26, y, 138, -4, 141)
    arena(g, 9, y, "jade2", "limestone")
    # 正殿坐在两级台基上，背靠后峰，前檐留出廊步。
    cz = 184
    g.fill("masonry", -14, y, cz - 9, 14, y, cz + 8)
    g.fill("ashlar", -13, y + 1, cz - 8, 13, y + 1, cz + 7)
    g.floor("limestone", -13, y + 2, cz - 8, 13, cz + 7)
    g.stair(0, y, cz - 11, 2, 7, "limestone", solid=1)
    base = y + 2
    for z in (cz - 4, cz + 5):
        facade(g, 0, base, z, 20, 6.8, 5 if z < cz else 0, False, -1 if z < cz else 1)
    for s in (-1, 1):
        facade(g, cz + 0.5, base, 10 * s, 9, 6.8, 0, True, s)
        for a in (3.6, 7.6, 11.6):
            post(g, a * s, base, cz - 7.2, 6.9, "red", 0.86)
            bracket(g, a * s, base + 6.8, cz - 7.2, 0, -1)
        post(g, 11.6 * s, base, cz + 6, 6.9, "red", 0.86)
        lamp(g, 5.6 * s, base + 5.7, cz - 7.6, 1.05, stem=1.0)
        rail(g, 4 * s, cz - 8, 13 * s, cz - 8, base, "white")
        rail(g, 13 * s, cz - 8, 13 * s, cz + 7, base, "white")
    nameplate(g, 0, base + 5.0, cz - 7.9, "问天观", 1.7)
    hip_roof(g, 0, base + 6.9, cz - 0.5, 12, 7, 1.6, 2, "temple", belt=3)
    # 中层与上层各收一圈，远处能看出三重檐。
    g.fill("wine", -9, int(base + 8), cz - 4, 9, int(base + 9), cz + 4)
    up = base + 9.2
    for z in (cz - 4.4, cz + 3.4):
        facade(g, 0, up, z, 17, 4.8, 0, False, -1 if z < cz else 1)
    for s in (-1, 1):
        facade(g, cz - 0.5, up, 8.5 * s, 7.6, 4.8, 0, True, s)
        for a in (2.9, 8.5):
            post(g, a * s, up, cz - 4.9, 4.9, "red", 0.6)
    hip_roof(g, 0, up + 4.8, cz - 0.5, 9, 4, 1.5, 2, "temple", belt=2)
    top = up + 6.4
    g.fill("wine", -6, int(top), cz - 2, 6, int(top) + 1, cz + 1)
    for s in (-1, 1):
        panel(g, 0, top + 0.1, cz - 0.5 + s * 2.9, 12.4, 1.8, False, "amber", "wine", s)
        panel(g, 6.4 * s, top + 0.1, cz - 0.5, 5, 1.8, True, "amber", "wine", s)
    hip_roof(g, 0, top + 2, cz - 0.5, 7, 3, 4.2, 2, "temple")
    # 殿前两尊铜炉，摆在战坪外的两角。
    for x in (-15.5, 15.5):
        z = 170.4
        for m, dy, w, h in [("granite", 0, 3, 0.4), ("bronze", 1.1, 2.2, 1.2), ("brass", 2.2, 2.5, 0.2), ("bronze", 2.4, 2.1, 0.3)]:
            g.box(m, x, y + dy, z, w, h, w * 0.8)
        for s in (-1, 1):
            for t in (-1, 1):
                g.box("bronze", x + s * 0.8, y + 0.4, z + t * 0.6, 0.34, 0.8, 0.34)
            g.box("brass", x + s * 1.0, y + 2.6, z, 0.24, 0.8, 0.7)
    for x, z in ((-15, 141), (15, 141), (19, 164), (-19, 164)):
        stone_lamp(g, x, y, z)
    rail(g, -15, 138.4, 20, 138.4, y, "white")
    g.fill("ashlar", -29, y - 1, 155, -21, y - 1, 163)
    pavilion(g, -25, y, 159, 3, 5.6, "temple", False, 0.66)
    for x, z, h, lean in [(-22, 148, 7, -2), (24, 160, 8, 2), (-20, 172, 7, -1), (21, 172, 6, 2), (-20, 184, 7, -1), (22, 183, 7, 2)]:
        g.fill("moss", x - 1, y - 1, z - 1, x + 1, y - 1, z + 1)
        pine(g, x, y, z, h, lean)


def sky_stair(g):
    """峰顶往外的最后一段。前面有托石，后面逐渐断开，尽头是一对石阙。"""
    y, z0 = G + 190, 150
    g.floor("limestone", 20, y, z0 - 3, 32, z0 + 3)
    lost = {12: (3,), 13: (-3, 3), 14: (-3, 2, 3), 15: (-2, -3, 1), 16: (0, 2, -3), 17: (-2, -1, 3)}
    for i in range(18):
        x = 32 + i
        for dz in range(-3, 4):
            if dz in lost.get(i, ()):
                continue
            drift = 0.0 if i < 12 else round(g.rng.uniform(-0.3, 0.3), 2)
            thick = max(1, 11 - i - abs(dz) // 2) if i < 11 else 1
            top = y + i + 1
            if i < 12:
                g.fill("limestone", x, top - 1, z0 + dz, x, top - 1, z0 + dz)
                if thick > 1:
                    g.fill("ashlar", x, top - thick, z0 + dz, x, top - 2, z0 + dz)
                g.box("ivory", x - 0.5, top - 0.09, z0 + dz, 0.1, 0.09, 1)
                g.box("limestone", x - 0.75, top - 1, z0 + dz, 0.5, 0.5, 1)
            else:
                # 碎阶在邀战前停在通道下方，给升起的整阶留出连续的落脚面。
                offset = drift - 2.3 - .18 * (i - 12)
                g.box("limestone", x, top - 0.8 + offset, z0 + dz, 0.96, 0.8, 0.96)
                g.box("ashlar", x + drift, top - 1.4 + offset, z0 + dz + drift * 0.6, 0.6, 0.62, 0.6)
        if i < 12 and i % 4 == 0:
            for s in (-1, 1):
                g.box("limestone", x, y + i + 1, z0 + s * 3, 0.7, 1.1, 0.7)
                g.box("ivory", x, y + i + 2.1, z0 + s * 3, 0.9, 0.25, 0.9)
    top = y + 18
    for x, dy, dz, w in [(51.5, 0.4, -1.6, 1.6), (53, 0.9, 1.4, 1.4), (47.6, -3.4, 4.2, 0.9), (50.8, -2.7, -4.4, 1.0),
                         (45, -5.8, -2.2, 0.9)]:
        g.box("limestone", x, top + dy, z0 + dz, w, 0.7, w)
        g.box("ashlar", x + 0.1, top + dy - 0.55, z0 + dz, w * 0.6, 0.6, w * 0.6)
    # 双阙之间有一座悬空石台，台面比第十二级高八格，断口补齐后才走得到。
    floor = y + 20
    g.fill("rock", 57, floor - 4, z0 - 1, 61, floor - 4, z0 + 1)
    g.fill("rock2", 56, floor - 3, z0 - 2, 63, floor - 3, z0 + 2)
    g.fill("ashlar", 55, floor - 2, z0 - 3, 64, floor - 2, z0 + 3)
    g.floor("limestone", 55, floor, z0 - 3, 64, z0 + 3)
    g.floor("paving", 56, floor, z0 - 2, 63, z0 + 2)
    rail(g, 64.3, z0 - 3, 64.3, z0 + 3, floor, "white")
    # 双阙各自立在一块悬石上，一高一低。
    for s, lift in ((-1, 0.0), (1, 0.8)):
        x, z, b = 59.5, z0 + s * 7.5, top + 1.6 + lift
        for m, dy, w in [("rock2", -7.6, 1.6), ("rock2", -6.2, 3.0), ("rock", -4.8, 4.6), ("rock", -3.4, 6.2), ("crag", -2.0, 7.4)]:
            g.box(m, x + 0.2 * dy * s * 0.3, b + dy, z, w, 1.45, w * 0.92)
        g.box("ashlar", x, b - 0.6, z, 7.8, 0.7, 7.8)
        g.box("limestone", x, b + 0.1, z, 6.0, 0.6, 6.0)
        g.box("ivory", x, b + 0.7, z, 4.2, 8.6, 4.2)
        for q in (1.6, 4.6, 7.6):
            g.box("jade2", x, b + q, z, 4.4, 0.4, 4.4)
        for k, w in enumerate((5.0, 5.8, 6.6)):
            g.box("limestone", x, b + 9.3 + k * 0.45, z, w, 0.46, w)
        with g.layer(ROOF):
            for k, (w, h) in enumerate([(8.6, 0.6), (7.0, 0.6), (5.2, 0.7), (3.4, 0.7), (1.8, 0.9)]):
                g.box("tile" if k < 4 else "jade", x, b + 10.65 + k * 0.6, z, w, h, w)
            for a in (-1, 1):
                for c in (-1, 1):
                    g.box("jade", x + a * 4.1, b + 11.0, z + c * 4.1, 0.9, 1.0, 0.9)
        for f in (-1, 1):
            g.box("blue", x + f * 2.14, b + 2.6, z, 0.14, 1.7, 1.5)
            g.box("blue", x, b + 2.6, z + f * 2.14, 1.5, 1.7, 0.14)


def greenery(g, land):
    top, slope = land["top"], land["slope"]
    x, z = land["x"].astype(int), land["z"].astype(int)
    pad = np.pad(land["path"], 4)
    near = np.zeros_like(land["path"])
    for dx in range(9):
        for dz in range(9):
            near |= pad[dz : dz + near.shape[0], dx : dx + near.shape[1]]
    ok = land["alive"] & ~near & ~land["wet"] & (slope <= 3) & (land["bank"] > 7)
    near |= np.hypot(x + 66, z - 16) < 9
    ok &= ~near
    ok &= ~((np.abs(x) < 47) & (z < TOWN - 160)) & (np.abs(x) < 114) & (z < BACK - 16) & (z > TOWN - 246)
    iz, ix = np.nonzero(ok)
    order = np.random.default_rng(7).permutation(len(iz))
    taken = []
    for k in order:
        px, pz = int(x[iz[k], ix[k]]), int(z[iz[k], ix[k]])
        e = int(top[iz[k], ix[k]]) - G
        space = 8 if e < 30 else 6
        if any(abs(px - a) < space and abs(pz - b) < space for a, b in taken):
            continue
        taken.append((px, pz))
        if e < 24 and g.rng.random() < 0.3:
            tree(g, px, G + e, pz, g.rng.randint(8, 11), g.rng.choice(["red", "gold", "green", "olive", "olive"]))
        else:
            high = g.rng.randint(9, 13) if e < 40 else g.rng.randint(6, 9) if e < 110 else g.rng.randint(4, 6)
            pine(g, px, G + e, pz, high, g.rng.choice([-2, -1, 1, 2]))
        if len(taken) >= 320:
            break
    for k in order[-700:]:
        px, pz = int(x[iz[k], ix[k]]), int(z[iz[k], ix[k]])
        if top[iz[k], ix[k]] - G < 100:
            brush(g, px, int(top[iz[k], ix[k]]), pz, 2)
    # 岩缝里的小松，只长在崖面的窄台上。
    ledge = land["alive"] & ~near & (slope > 3) & (land["flat"] >= 2) & (top - G > 34) & (np.abs(x) < 110) & (z < BACK - 40)
    iz, ix = np.nonzero(ledge)
    hung = []
    for k in np.random.default_rng(8).permutation(len(iz)):
        px, pz = int(x[iz[k], ix[k]]), int(z[iz[k], ix[k]])
        if any(abs(px - a) + abs(pz - b) < 11 for a, b in hung):
            continue
        hung.append((px, pz))
        pine(g, px, g.soil(px, pz), pz, g.rng.randint(4, 6), 2 if px > 0 else -2)
        if len(hung) >= 70:
            break
    # 左侧石柱顶上有一处孤亭。
    y = G + 86
    pavilion(g, -66, y + 1, 16, 2, 4.8, "temple", False, 0.56)
    for x0, z0, h in [(84, 40, 9), (-86, 54, 8), (80, 124, 7), (-58, 118, 7)]:
        if g.soil(x0, z0) > G + 40:
            pine(g, x0, g.soil(x0, z0), z0, h, 2 if x0 > 0 else -2)
    return len(taken)


def travellers(g):
    robes = ["robe_brown", "robe_blue", "robe_green", "robe_grey", "robe_white"]
    crowd = [(-2, -250, 0), (2, -226, 2), (-3, -214, 1), (3, -205, 3), (1, -194, 0), (-2, -182, 0), (4, -178, 2), (-9, -171, 0), (11, -172, 3), (-6, -168, 0), (-3, -220, 0), (6, -200, 1), (-6, -164, 0), (4, -163, 0)]
    for k, (x, z, f) in enumerate(crowd):
        person(g, x, G, z + TOWN, robes[k % 4], face=f, staff=k % 3 == 0)
    climbers = [
        (0, 1, -4), (0, 2, -3), (0, 4, 9), (0, 5, 2), (0, 6, 3), (0, 9, -9), (0, 11, -2), (0, 13, 5), (0, 15, 9), (1, 2, 1), (1, 4, -7),
        (1, 7, 3), (1, 11, -3), (1, 14, 7), (2, 3, -2), (2, 6, 0), (2, 7, 2), (2, 12, -7), (3, 3, 4), (3, 8, -2), (4, 5, 1), (4, 9, -4),
    ]
    for k, (fl, i, off) in enumerate(climbers):
        f = FLIGHTS[fl]
        person(g, f["x"] + off, G + f["e"] + i + 1, f["z"] + i * f.get("d", 1), robes[(k * 2) % 5], staff=k % 2 == 0)
    for x, e, z, robe, seat, f in [
        (18.8, 18, -160, "robe_blue", False, 1), (-21, 18, -172, "robe_grey", False, 3), (11, 36, -105, "robe_green", True, 1),
        (-9.6, 54, -14, "robe_brown", True, 0), (6, 88, 66, "robe_white", True, 0),
        (-7, 88, 108, "robe_blue", True, 2), (56, 115, 123.4, "robe_grey", False, 0), (-35, 140, 121, "robe_white", False, 0),
        (13, 166, 128, "robe_white", True, 2), (31, 190, 151, "robe_blue", True, 1),
    ]:
        person(g, x, G + e, z, robe, seat, f)
    # 每座战台上站两个人，相隔十来格，用来比大小。
    for t in TERRACES:
        if "arena" in t:
            cx, cz, _ = t["arena"]
            person(g, cx, G + t["e"], cz - 6, "robe_blue", False, 0, True)
            person(g, cx, G + t["e"], cz + 6, "robe_white", False, 2, True)


def clouds(g, land):
    """两层云海。山前和左坡留空，免得挡住石阶。"""
    top = land["top"]
    with g.layer(CLOUD):
        for level, scale, need, seed in [(58, 40, -0.02, 31), (65, 30, 0.3, 32), (132, 32, 0.34, 33)]:
            cell = 7
            for cz in range(-170, 270, cell):
                for cx in range(-200, 201, cell):
                    v = float(noise(cx, cz, scale, seed)) + 0.4 * float(noise(cx, cz, 14, seed + 5))
                    open_ = cx > 66 + max(0, 40 - cz) * 0.35 or cz > 190
                    if not open_ or v < need or hypot(cx, (cz - 40) * 0.9) > 205 + 14 * float(noise(cx, cz, 25, 40)):
                        continue
                    if g.x0 <= cx <= g.x1 and g.z0 <= cz <= g.z1:
                        a = max(0, cz - g.z0 - 4)
                        b = max(0, cx - g.x0 - 4)
                        if (top[a : a + 9, b : b + 9] > G + level - 3).any():
                            continue
                    g.box("cloud", cx, G + level + (1 if v > need + 0.3 else 0), cz, cell, 3 if v > need + 0.22 else 2, cell)


def route():
    """登阶路线的脚底坐标，每级一个点。"""
    points = [(0, G, TOWN - 254), (0, G, TOWN - 249), (0, G + 2, TOWN - 239), (0, G, TOWN - 229)] + [(0, G, TOWN + z) for z in range(-224, -160, 4)]
    marks = []

    def go(f):
        depth = f.get("d", 1)
        for i in range(f["n"]):
            j = i * depth + (depth - 1) / 2
            x, z = (f["x"], f["z"] + j) if f["axis"] == "z" else (f["x"] + j * f["dir"], f["z"])
            points.append((x, G + f["e"] + i + 1, z))

    def mark(n):
        marks.append(dict(n=n, at=len(points) - 1))

    def walk(*path):
        for x, e, z in path:
            points.append((x, G + e, z))

    go(FLIGHTS[0]); mark(1); walk((0, 18, -178), (0, 18, -167), (0, 18, -155))
    go(FLIGHTS[1]); mark(2); walk((0, 36, -104))
    go(FLIGHTS[2]); mark(3); walk((0, 54, -54), (0, 54, -42), (0, 54, -30), (0, 54, -20))
    go(FLIGHTS[3]); mark(4); walk((0, 72, 14), (0, 72, 26), (0, 72, 38))
    go(FLIGHTS[4]); mark(5); walk((0, 88, 66), (0, 88, 74), (0, 88, 80), (0, 86.6, 87.5), (0, 88, 95), (0, 88, 104), (0, 88, 110))
    go(FLIGHTS[5]); mark(6); walk((31, 114, 110), (40, 114, 106), (50, 114, 104), (41, 114, 113), (31, 114, 118))
    go(FLIGHTS[6]); mark(7); walk((1, 140, 118), (-2, 140, 115.5), (-18, 140, 115.5), (-21, 140, 118), (-21, 140, 126))
    go(FLIGHTS[7]); mark(8); walk((9, 166, 126), (10, 166, 133))
    go(FLIGHTS[8]); mark(9); walk((-20, 190, 134), (-20, 190, 140), (-8, 190, 147), (0, 190, 155), (12, 190, 152), (20, 190, 150), (31, 190, 150))
    walk(*[(32 + i, 191 + i, 150) for i in range(12)])
    return points, marks


def build(dressed=True):
    """dressed 为假时不放行人和云海，游戏取用这一份。"""
    g = World("heaven_stair", "通天之阶", (126, FRONT, BACK, 246), 29)
    land = mountain(g)
    greenery(g, land)
    cascade(g)
    for f in FLIGHTS:
        flight(g, f)
    village(g)
    lower_terraces(g)
    heart_terrace(g)
    broken_bridge(g)
    bell_terrace(g)
    hanging_hall(g)
    thunder_terrace(g)
    summit(g)
    sky_stair(g)
    g.planted = plant(g)
    if dressed:
        travellers(g)
        clouds(g, land)
    g.route, g.marks = route()
    return g
