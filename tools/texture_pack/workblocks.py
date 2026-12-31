"""原版工作方块的贴图，每格 32×32，写到 textures/blocks/block 和 textures/blocks/entity。"""
import json
from copy import copy

import numpy as np

from . import paths
from .brush import *

DRAWN, MOVING = {}, {}          # 导入时画好，build() 再写盘
JOINT = SEAM[0]


# 只露出一部分贴图的模型，视差太深会从边上采到别处，高度压浅
SHALLOW = ("anvil", "chipped_anvil", "damaged_anvil", "grindstone", "brewing_stand", "lectern", "stonecutter_saw", "stonecutter_side", "hopper", "cauldron", "composter", "enchanting_table_side")


def keep(path, art, **how):
    c = copy(art); c.a = art.a.copy(); DRAWN[path] = c, how


def save(name, art):
    keep(f"block/{name}", art, frame=32, depth=.2 if name.startswith(SHALLOW) else .45)


def meta(name, time, smooth=False):
    MOVING[f"block/{name}"] = {"animation": {"frametime": time, "interpolate": smooth}}


# ------------------------------------------------------------------ 炉灶

def stove(seed):
    """青砖灶身：条石灶台、砖墙、石脚。"""
    s = Art(seed=seed); s.bricks(0, 6, 31, 28, BRICK, JOINT); s.slab(0, 0, 31, 4, STONE, 5, 5, 4)
    s.rect(0, 0, 31, 0, STONE[6]); s.rect(6, 0, 11, 0, STONE[5]); s.rect(22, 0, 25, 0, STONE[7]); s.rect(0, 4, 31, 4, STONE[3]); s.rect(0, 5, 31, 5, BRICK[1])
    s.slab(0, 29, 31, 31, STONE, 3, 4, 3); s.rect(0, 29, 31, 29, STONE[4]); s.rect(14, 29, 14, 31, STONE[1]); return s


def furnace_front(on, frame=0):
    s = stove(11); y, x = np.mgrid[0:32, 0:32]
    # 熏黑的墙面，从火口往上散
    soot = s.mask(lambda d: d.polygon([(10, 13), (8, 9), (12, 6), (19, 6), (24, 9), (22, 13)], fill=1)); s.shade(soot, .8)
    # 拱券：九块立砖围一圈，两侧直砌
    r = np.hypot(x - 15.5, y - 19.5); hole = ((r < 7.7) & (y < 20)) | ((abs(x - 15.5) < 7.7) & (y >= 20) & (y < 29)); ring = (((r < 11.8) & (y < 20)) | ((abs(x - 15.5) < 11.8) & (y >= 20) & (y < 29))) & ~hole
    ang = np.degrees(np.arctan2(19.5 - y, x - 15.5)); wedge = np.clip(np.floor(ang / 20), 0, 8).astype(int); k = np.where(y < 20, wedge, 9 + (y - 20) // 5 + (x > 15) * 3); near = ((r < 8.8) & (y < 20)) | ((abs(x - 15.5) < 8.6) & (y >= 20))
    for i, t in enumerate((5, 6, 5, 6, 7, 6, 5, 6, 5, 5, 6, 5, 5, 6, 5)): s.fill(ring & (k == i), BRICK[t])
    gap = np.zeros_like(ring); gap[:, 1:] |= k[:, 1:] != k[:, :-1]; s.fill(ring & gap & (y < 20), BRICK[2]); s.fill(ring & (y >= 20) & ((y - 20) % 5 == 4), BRICK[2]); s.fill(ring & near, BRICK[2])
    solid = ring | hole; out = np.zeros_like(ring); out[1:] |= ~solid[:-1]; out[:, 1:] |= ~solid[:, :-1]; out[:, :-1] |= ~solid[:, 1:]; s.fill(out & ring & (y < 20), BRICK[1])
    s.fill(hole, VOID[1]); s.fill(hole & (r < 6.4) & (y < 20), VOID[0]); s.fill(hole & (abs(x - 15.5) > 6.6) & (y >= 19), VOID[3])
    if on:
        H = EMBER[:3] + HOT; s.fill(hole, H[0]); s.fill(hole & (y > 16), H[1]); s.fill(hole & (y > 21), H[2]); s.fill(ring & near, H[3])
        s.flames(hole, frame, 28, [(10.4, 2.4, 7, (0, 2, 1, -1)), (13.8, 2.9, 11, (0, -2, 1, 2)), (18.3, 2.9, 9, (1, 2, -2, 0)), (21.4, 2., 6, (0, -1, 2, 1)), (16.1, 2.2, 13, (-2, 1, 0, -3))])
    # 两段柴，端面朝外
    logs = s.a[..., 6].copy()
    for a, b in ((9, 25), (16, 25)):
        s.rect(a, b, a + 5, b + 3, DATE[1 if on else 2]); s.rect(a + 1, b + 1, a + 4, b + 2, DATE[3 if on else 4]); s.px(a + 2, b + 1, DATE[1])
        if on: s.rect(a, b, a + 5, b, FIRE[2]); s.px(a + 3, b, FIRE[4])
    s.a[25:29, 9:22, 6] = np.maximum(logs[25:29, 9:22], 118)
    s.rect(8, 29, 23, 29, STONE[5] if not on else WARM[1])
    return s


save("furnace_front", furnace_front(False)); save("furnace_front_on", stack([furnace_front(True, i) for i in range(4)])); meta("furnace_front_on", 5)
save("furnace_side", stove(12))


def furnace_top():
    """石灶台，中间一只铸铁炉圈，圈盖一层套一层。"""
    s = Art(seed=13); s.slab(0, 0, 31, 31, STONE, 5, 16, 16); s.rect(0, 0, 31, 0, STONE[6]); s.rect(0, 31, 31, 31, STONE[3]); s.rect(0, 0, 0, 31, STONE[4]); s.rect(31, 0, 31, 31, STONE[4])
    s.line([(16, 0), (16, 4)], STONE[2]); s.line([(15, 28), (15, 31)], STONE[2]); s.line([(0, 17), (3, 17)], STONE[2]); s.line([(28, 14), (31, 14)], STONE[2])
    s.disc(16, 16.4, 12, STONE[2]); m = s.disc(15.5, 15.5, 11.6); s.facets(m, IRON, 4, 12)
    for r, k in ((11.6, 6), (10.6, 4), (8.1, 1), (7.2, 5), (4.9, 1), (4.0, 4)):
        y, x = np.mgrid[0:32, 0:32]; q = np.hypot(x - 15.5, y - 15.5); s.fill((q <= r) & (q > r - .95), IRON[k])
    s.disc(15.5, 15.5, 3, IRON[3]); s.rect(13, 15, 18, 16, IRON[1]); s.rect(13, 14, 18, 14, IRON[6])          # 提盖用的铁鼻
    for a, b in ((8, 8), (22, 8), (8, 22), (22, 22)): s.px(a, b, IRON[6])
    return s


save("furnace_top", furnace_top())


def kiln(seed):
    """高炉炉身：耐火泥外壁，三道铁箍。"""
    s = Art(seed=seed); m = np.ones((32, 32), bool); s.facets(m, CLAY, 4, 26, (5, 12)); g = s.rng
    for x, y0, y1 in ((5, 4, 12), (24, 3, 9), (12, 17, 24), (28, 18, 25)):                                      # 泥皮开裂
        s.line([(x, y0), (x + 1, (y0 + y1) // 2), (x - 1, y1)], CLAY[2])
    for y in (0, 13, 28):
        s.rect(0, y, 31, y + 3, IRON[4]); s.rect(0, y, 31, y, IRON[6]); s.rect(0, y + 3, 31, y + 3, IRON[1]); a = int(g.integers(0, 12)); s.rect(a, y, a + 6, y, IRON[5]); s.rect(a + 14, y + 1, a + 19, y + 1, IRON[3])
        if y < 28: s.shade(np.arange(32)[:, None].repeat(32, 1) == y + 4, .72)
        for x in (3, 11, 19, 27): s.px(x, y + 1, IRON[8]); s.px(x + 1, y + 1, IRON[5]); s.px(x, y + 2, IRON[2])
    return s


def blast_front(on, hot=0):
    s = kiln(21); s.shade(s.mask(lambda d: d.polygon([(9, 13), (7, 5), (12, 4), (21, 4), (24, 6), (22, 13)], fill=1)), .86)
    s.rect(6, 12, 25, 29, IRON[1]); s.rect(6, 11, 25, 28, IRON[4]); s.rect(6, 11, 25, 11, IRON[7]); s.rect(6, 12, 6, 27, IRON[5]); s.rect(25, 12, 25, 28, IRON[2]); s.rect(7, 28, 25, 28, IRON[2])
    s.rect(9, 14, 22, 25, VOID[1])
    if on:
        A, B, C = (FIRE[3], FIRE[5], FIRE[4]) if hot else (FIRE[2], FIRE[4], FIRE[3])
        s.rect(9, 14, 22, 25, FIRE[1]); s.rect(9, 17, 22, 25, A); s.rect(9, 20, 22, 25, C); s.rect(10, 22, 21, 25, B)
        for x, h in ((10, 18), (13, 16), (16, 19), (19, 17), (21, 19)): s.rect(x, h - hot, x, 21, C)
    for x in (9, 13, 17, 21):                                                                                    # 炉门铁条
        s.rect(x, 13, x + 1, 26, IRON[5] if not on else BARS[1]); s.rect(x + 1, 13, x + 1, 26, IRON[2] if not on else BARS[0])
    s.sink(9, 13, 22, 26, 34); s.a[14:26, 9:23, 6] = np.maximum(s.a[14:26, 9:23, 6], 120)
    s.rect(8, 13, 23, 13, IRON[2]); s.rect(8, 26, 23, 26, IRON[6]); s.rect(7, 19, 7, 21, IRON[1]); s.rect(24, 18, 27, 19, IRON[7]); s.rect(27, 18, 27, 22, IRON[6]); s.rect(24, 20, 26, 20, IRON[1])
    for x, y in ((7, 12), (23, 12), (7, 27), (23, 27)): s.px(x, y, IRON[8])
    return s


save("blast_furnace_front", blast_front(False)); save("blast_furnace_front_on", stack([blast_front(True, 0), blast_front(True, 1)])); meta("blast_furnace_front_on", 12, True)
save("blast_furnace_side", kiln(22))


def blast_top():
    s = Art(seed=23); s.facets(np.ones((32, 32), bool), CLAY, 4, 20, (5, 11)); y, x = np.mgrid[0:32, 0:32]; r = np.hypot(x - 15.5, y - 15.5)
    q = np.maximum(abs(x - 15.5), abs(y - 15.5)); s.fill(q > 14.4, IRON[4]); s.fill((q > 13.4) & (q <= 14.4), IRON[1]); s.rect(0, 0, 31, 0, IRON[6])
    s.fill(r < 11, CLAY[2]); s.fill(r < 10, IRON[5]); s.fill((r < 10) & (y < 9), IRON[6]); s.fill(r < 8, VOID[1]); s.fill((r < 8) & (y < 11), VOID[0])
    for k in (9, 13, 17, 21): s.fill((r < 8.4) & (x == k), IRON[4]); s.fill((r < 8.4) & (x == k + 1), IRON[2])
    s.fill((r < 8.4) & (y == 15), IRON[5]); s.fill((r < 8.4) & (y == 16), IRON[2])
    for a, b in ((2, 2), (28, 2), (2, 28), (28, 28)): s.nail(a, b)
    return s


save("blast_furnace_top", blast_top())


def steamer(seed, face):
    """烟熏炉：下面是砖灶，上面坐两屉竹笼。"""
    s = Art(seed=seed); s.bricks(0, 19, 31, 31, BRICK, JOINT, first=1); s.slab(0, 17, 31, 19, STONE, 4, 3, 3); s.rect(0, 17, 31, 17, STONE[6]); s.rect(0, 20, 31, 20, BRICK[0])
    for y in (0, 9):
        s.board(0, y + 2, 31, y + 6, STRAW, 4, "x", seam=1, lit=True, busy=.6)
        for k, t in ((y, 5), (y + 1, 3), (y + 7, 4), (y + 8, 1)): s.rect(0, k, 31, k, STRAW[t] if t > 1 else CREVICE[0])
        for x in (4, 20) if y else (12, 28):                                                                       # 藤皮扎口：三道斜线
            for j in range(3): s.rect(x + j * 2 - (j > 1), y + 2, x + j * 2 - (j > 1), y + 6, STRAW[1]); s.px(x + j * 2 - (j > 1) + 1, y + 2 + j, STRAW[5])
        for x in range(2 + y, 32, 11): s.rect(x, y + 7, x + 1, y + 7, STRAW[2]); s.rect(x + 4, y, x + 4, y + 1, STRAW[1])
    return s


def smoker_front(on, frame=0):
    s = steamer(31, True); s.rect(5, 21, 26, 29, BRICK[2]); hole = s.mask(lambda d: d.polygon([(7, 29), (7, 24), (9, 22), (22, 22), (24, 24), (24, 29)], fill=1)); s.rect(5, 21, 26, 21, BRICK[5]); s.fill(hole, VOID[1])
    for x in (9, 14, 19): s.rect(x, 21, x, 21, BRICK[1])
    if on:
        s.fill(hole, EMBER[3]); s.flames(hole, frame, 29, [(9.5, 2.2, 5, (0, 1, -1)), (13, 2.6, 7, (0, -2, 1)), (17, 2.6, 6, (1, 2, -1)), (21, 2.4, 6, (0, -1, 1))]); s.rect(5, 21, 26, 21, WARM[0])
    for a in (8, 14, 19): s.rect(a, 28, a + 4, 29, DATE[2]); s.rect(a, 28, a + 3, 28, FIRE[2] if on else DATE[4])
    s.a[28:30, 8:24, 6] = 118; s.rect(0, 30, 31, 31, STONE[3]); s.rect(0, 30, 31, 30, STONE[5])
    return s


save("smoker_front", smoker_front(False)); save("smoker_front_on", stack([smoker_front(True, i) for i in range(3)])); meta("smoker_front_on", 5)
t = steamer(32, False); t.rect(0, 30, 31, 31, STONE[3]); t.rect(0, 30, 31, 30, STONE[5]); save("smoker_side", t)


def smoker_top():
    """笼盖：一圈竹边，中间斜编，正中一只篾环。"""
    s = Art(seed=33); y, x = np.mgrid[0:32, 0:32]; r = np.hypot(x - 15.5, y - 15.5); s.slab(0, 0, 31, 31, STONE, 4, 10, 8)
    for a in range(32):
        for b in range(32):
            if r[b, a] < 15.2:                                                                                     # 斜编：两向篾条各宽 3，一压一挑
                u, v = a + b, a - b + 63; k = 4 if (u // 4 + v // 4) % 2 else 3; e = (v if (u // 4 + v // 4) % 2 else u) % 4; s.px(a, b, STRAW[k - (e == 3) + (e == 0 and k == 4)])
    s.fill((r < 15.9) & (r > 13), STRAW[4]); s.fill((r < 15.9) & (r > 15), STRAW[2]); s.fill((r < 13.9) & (r > 13), STRAW[1]); s.fill((r < 15) & (r > 14) & (y < 12), STRAW[5])
    for a in range(0, 360, 45):
        p, q = 15.5 + 14.3 * np.cos(np.radians(a + 12)), 15.5 + 14.3 * np.sin(np.radians(a + 12)); s.px(int(round(p)), int(round(q)), STRAW[0])
    y0 = 15; s.hang(lambda t: (t.rect(11, y0 - 1, 20, y0 + 1, STRAW[4]), t.rect(11, y0 - 1, 20, y0 - 1, STRAW[5]), t.rect(11, y0 + 1, 20, y0 + 1, STRAW[2]), t.rect(10, y0 - 2, 11, y0 + 2, STRAW[1]), t.rect(20, y0 - 2, 21, y0 + 2, STRAW[1])), 1, 3)
    return s


save("smoker_top", smoker_top()); t = Art(seed=34); t.bricks(0, 0, 31, 31, BRICK, JOINT, high=7, long=(15, 15)); save("smoker_bottom", t)


# ------------------------------------------------------------------ 工作台

def saw(t, x, y):
    """框锯：工字木架，一边绷锯条，一边绞绳。"""
    t.rect(x, y, x + 1, y + 15, FIR[4]); t.rect(x + 1, y, x + 1, y + 15, FIR[2]); t.rect(x + 9, y, x + 10, y + 15, FIR[4]); t.rect(x + 10, y, x + 10, y + 15, FIR[2])
    t.rect(x + 2, y + 7, x + 8, y + 8, FIR[5]); t.rect(x + 2, y + 8, x + 8, y + 8, FIR[2]); t.rect(x + 2, y + 13, x + 8, y + 14, IRON[7])
    for k in range(x + 2, x + 9): t.px(k, y + 15, IRON[6] if k % 2 else IRON[3])
    for k in range(x + 2, x + 9): t.px(k, y + 1 + (k % 2), STRAW[4]); t.px(k, y + 2 - (k % 2), STRAW[1])
    t.rect(x + 5, y + 2, x + 5, y + 5, FIR[1])


def chisel(t, x, y, wide=3):
    t.rect(x, y, x + 2, y + 5, ELM[6]); t.rect(x + 2, y, x + 2, y + 5, ELM[2]); t.rect(x, y, x + 2, y, DATE[2]); t.rect(x, y + 6, x + 2, y + 6, IRON[3]); t.rect(x + 1 - wide // 2, y + 7, x + 1 + wide // 2, y + 12, IRON[6]); t.rect(x + 1 + wide // 2, y + 7, x + 1 + wide // 2, y + 12, IRON[3]); t.rect(x + 1 - wide // 2, y + 12, x + 1 + wide // 2, y + 12, IRON[8])


def axe(t, x, y):
    t.rect(x + 5, y + 1, x + 6, y + 16, ELM[6]); t.rect(x + 6, y + 1, x + 6, y + 16, ELM[2]); t.rect(x + 5, y, x + 6, y, ELM[4])
    t.poly([(x + 8, y + 2), (x + 3, y + 2), (x, y + 1), (x, y + 8), (x + 3, y + 6), (x + 8, y + 6)], IRON[5]); t.rect(x, y + 1, x, y + 8, IRON[8]); t.rect(x + 1, y + 2, x + 1, y + 7, IRON[7]); t.rect(x + 3, y + 6, x + 8, y + 6, IRON[2]); t.rect(x + 4, y + 2, x + 8, y + 2, IRON[7])


def square(t, x, y):
    """曲尺，尺边有刻度。"""
    t.rect(x, y, x + 2, y + 14, BRASS[5]); t.rect(x + 2, y, x + 2, y + 11, BRASS[2]); t.rect(x, y + 12, x + 9, y + 14, BRASS[5]); t.rect(x, y + 14, x + 9, y + 14, BRASS[2])
    for k in range(y + 1, y + 12, 2): t.px(x, k, BRASS[1])
    for k in range(x + 3, x + 9, 2): t.px(k, y + 12, BRASS[1])


def bench(seed, R=ELM, F=DATE, back=(5, 6, 6)):
    """木作案子：厚台面，两条腿，中间一块背板。"""
    s = Art(seed=seed); s.boards(4, 7, 27, 28, R, back + (28 - 7 + 1 - sum(back),), "x", (3, 4, 3, 4))
    s.shade(np.pad(np.ones((3, 32), bool), ((7, 22), (0, 0))), .72); s.sink(4, 7, 27, 28, 44)
    for x in (0, 28): s.board(x, 7, x + 3, 31, F, 4, "y", seam=2)
    s.board(4, 28, 27, 31, F, 3, "x"); s.board(0, 0, 31, 6, R, 5, "x", seam=3); s.rect(0, 6, 31, 6, F[0]); s.rect(0, 0, 31, 0, R[6]); s.rect(9, 0, 15, 0, R[5])
    for x in (0, 27): s.endgrain(x + 1, 2, x + 3, 5, F, 4)                                                         # 腿顶的出榫
    s.rect(3, 8, 3, 31, F[1]); s.rect(28, 8, 28, 31, F[5]); return s


def crafting_top():
    s = Art(seed=41); s.boards(0, 3, 31, 28, ELM, (9, 8, 9), "x", (5, 6, 5)); s.board(0, 0, 31, 2, DATE, 4, "x"); s.board(0, 29, 31, 31, DATE, 4, "x"); s.board(0, 0, 2, 31, DATE, 4, "y"); s.board(29, 0, 31, 31, DATE, 4, "y")
    for x in (0, 29):
        for y in (0, 29): s.endgrain(x, y, x + 2, y + 2, ELM, 5)
    for i in range(3):                                                                                             # 九宫：一格凿低，一格留平
        for j in range(3):
            x, y = 5 + i * 7, 5 + j * 7
            if (i + j) % 2 == 0: s.shade(s.mask(lambda d: d.rectangle([x + 1, y + 1, x + 6, y + 6], fill=1)), .86); s.sink(x + 1, y + 1, x + 6, y + 6, 14)
    for k in (5, 12, 19, 26): s.rect(5, k, 26, k, LINE[0]); s.rect(k, 5, k, 26, LINE[0])
    for x, y in ((12, 9), (19, 22), (8, 19), (26, 12)): s.px(x, y, ELM[3]); s.px(y, x, ELM[3])                      # 墨线断续
    s.line([(14, 8), (17, 6)], ELM[3]); s.line([(21, 15), (24, 17)], ELM[3]); s.line([(7, 23), (10, 24)], ELM[3])
    return s


save("crafting_table_top", crafting_top())
t = bench(42); t.hang(lambda a: saw(a, 6, 10)); t.hang(lambda a: chisel(a, 20, 10)); t.hang(lambda a: chisel(a, 24, 11, 1)); save("crafting_table_front", t)
t = bench(43); t.hang(lambda a: axe(a, 5, 10)); t.hang(lambda a: square(a, 16, 11)); save("crafting_table_side", t)


# ------------------------------------------------------------------ 木桶

def staves(s, y0, y1, seed=0):
    x = 0
    for n, t in ((5, 4), (4, 4), (5, 3), (4, 4), (5, 5), (4, 4), (5, 3)): s.board(x, y0, x + n - 1, y1, ELM, t, "y", seam=2, busy=.35); x += n


def barrel_side():
    s = Art(seed=51); staves(s, 0, 31); s.rect(0, 0, 31, 0, ELM[6]); s.rect(0, 1, 31, 1, ELM[2]); s.shade(np.arange(32)[:, None].repeat(32, 1) > 29, .7)
    for y, p in ((5, 0), (8, 3), (22, 2), (25, 5)):
        s.hoop(y, phase=p); s.shade(np.arange(32)[:, None].repeat(32, 1) == y + 3, .66)
    return s


def barrel_top(kind):
    s = Art(seed=52); y, x = np.mgrid[0:32, 0:32]; q = np.maximum(abs(x - 15.5), abs(y - 15.5)); ang = np.degrees(np.arctan2(y - 15.5, x - 15.5)) % 360
    s.boards(0, 0, 31, 31, ELM, (7, 6, 7, 6, 6), "x", (4, 5, 3, 5, 4), busy=.8)
    rim = q > 12.6; k = np.floor((ang + 7) / 15).astype(int); s.fill(rim, ELM[4]); s.fill(rim & (k % 3 == 0), ELM[5]); s.fill(rim & (k % 3 == 1), ELM[3]); e = np.zeros_like(rim); e[:, 1:] |= k[:, 1:] != k[:, :-1]; e[1:] |= k[1:] != k[:-1]; s.fill(rim & e, ELM[1])
    s.fill(q > 14.6, BAMBOO[3]); s.fill((q > 14.6) & ((x + y) % 4 < 2), BAMBOO[4]); s.fill((q > 14.6) & ((x + y) % 8 == 5), BAMBOO[1]); s.fill((q > 11.6) & (q <= 12.6), ELM[0])
    if kind == "open":
        s.fill(q <= 12, VOID[1]); s.fill((q <= 12) & (y < 9), VOID[0]); s.fill((q <= 12) & (y > 25), ELM[1]); s.fill((q <= 12) & (q > 11) & (x > 16), ELM[1]); m = s.mask(lambda d: d.ellipse([6, 9, 25, 24], fill=1)); s.fill(m, VOID[2])
    elif kind == "top":                                                                                            # 盖上一道横梁，中间掏了手窝
        s.hang(lambda t: (t.board(4, 13, 27, 18, DATE, 4, "x"), t.rect(12, 15, 19, 16, DATE[0]), t.rect(12, 17, 19, 17, DATE[5]), t.nail(6, 15), t.nail(24, 15)), 0, 2, .6)
    else:
        s.hang(lambda t: (t.board(4, 8, 27, 11, DATE, 3, "x"), t.board(4, 20, 27, 23, DATE, 3, "x"), t.nail(6, 9), t.nail(24, 9), t.nail(6, 21), t.nail(24, 21)), 0, 1, .7)
    return s


save("barrel_side", barrel_side()); save("barrel_top", barrel_top("top")); save("barrel_top_open", barrel_top("open")); save("barrel_bottom", barrel_top("bottom"))


# ------------------------------------------------------------------ 箱子：先画正着看的各面，再按展开图摆放

def wrap(s, x, y, dx, dy, M):
    """铜包角，角上带一颗钉。(x, y) 是角点，dx、dy 指向箱面里侧。"""
    for i in range(6):
        for j in range(6):
            if i + j < 7 and not (i > 3 and j > 3): s.px(x + i * dx, y + j * dy, M[4 - (i == 0) - (j == 0) - (i + j == 6) * 2])
    s.px(x + 2 * dx, y + 2 * dy, M[6]); s.px(x + 3 * dx, y + 2 * dy, M[1])


def face(w, h, seed, st, grain="x"):
    s = Art(w, h, seed); R, M, F = st["wood"], st["metal"], st["edge"]
    if st.get("lacquer"):
        s.facets(np.ones((h, w), bool), R, 3, w * h // 60, (5, 12)); g = s.rng
        N = JADE
        def bloom(x, y): [s.px(x + i, y + j, N[6 if i + j < 0 else 5]) for i, j in ((0, -1), (-1, 0), (1, 0), (0, 1))]; s.px(x, y, BRASS[5])
        if h == 28:                                                                                                # 箱盖
            s.disc(18, 9, 5, N[4]); s.disc(17, 8, 3.4, N[5]); s.line([(5, 24), (9, 19), (14, 17), (19, 12), (23, 12)], N[3]); s.line([(9, 19), (8, 13), (10, 9)], N[3]); s.line([(14, 17), (20, 19), (23, 17)], N[3])
            for x, y in ((8, 12), (11, 8), (14, 16), (20, 13), (23, 18), (6, 21)): bloom(x, y)
            s.px(17, 20, N[5]); s.px(12, 20, N[5])
        elif h == 20 and st.get("plain"): [bloom(x, y) for x, y in ((6, 9), (21, 9))]; s.line([(6, 11), (9, 14)], N[3]); s.line([(21, 11), (18, 14)], N[3])
        elif h == 20:
            s.line([(4, 15), (8, 11), (14, 12), (18, 8)], N[3]); s.line([(8, 11), (9, 7)], N[3]); s.line([(14, 12), (20, 14), (23, 12)], N[3]); [bloom(x, y) for x, y in ((9, 6), (14, 11), (23, 11), (18, 7))]
        elif h == 10 and not st.get("plain"): s.line([(8, 5), (12, 4), (19, 5)], N[3]); bloom(10, 4); s.px(17, 4, N[5])
    else:
        n = [h // 2 + (h % 2), h // 2] if h < 14 else [h // 3 + 1, h // 3, h - h // 3 * 2 - 1]; s.boards(0, 0, w - 1, h - 1, R, n, "x", st["tones"])
    s.rect(0, 0, w - 1, 0, F[4]); s.rect(0, h - 1, w - 1, h - 1, F[1]); s.rect(0, 0, 0, h - 1, F[3]); s.rect(w - 1, 0, w - 1, h - 1, F[2]); return s


def plate(s, cx, cy, st):
    """圆形铜锁面。单箱、双箱、箱盖和箱身各露出一部分。"""
    M = st["metal"]; y, x = np.mgrid[0:s.h, 0:s.w]; r = np.hypot(x - cx, y - cy)
    if st.get("cord"): s.fill(r < 8.1, CINNABAR[0]); s.fill((r < 7.7) & (r > 6), CINNABAR[2]); s.fill((r < 7.7) & (r > 6) & ((x + y) % 4 == 0), CINNABAR[3])
    else: s.fill(r < 7.2, M[0])
    s.fill(r < 6.3, M[4]); s.fill((r < 6.3) & (r > 5.2), M[2]); s.fill((r < 5.2) & (x + y < cx + cy - 3), M[5]); s.fill((r < 5.2) & (x + y > cx + cy + 4), M[3])


def chest(name, st, side=None):
    """side 为空是单箱；left、right 是大箱的两半，图按原版的 64×64 展开放大一倍。"""
    U = 2; W = 15 if side else 14; img = Art(128, 128); D = 14 * U; w = W * U
    def full(h, seed, kind):                                                                                        # 大箱先画整张 30 格宽，再切开，木纹才接得上
        f = face(30 * U if side else w, h * U, seed, st)
        n = f.w
        if kind == "front" and st.get("lacquer"): f = face(n, h * U, seed, dict(st, plain=True))
        if kind == "front": plate(f, n / 2 - .5, (h * U - 1) + 2 if h == 5 else -3.5, st)
        if h == 5:
            for x, dx in ((0, 1), (n - 1, -1)): wrap(f, x, 0, dx, 1, st["metal"])
        else:
            for x, dx in ((0, 1), (n - 1, -1)): wrap(f, x, h * U - 1, dx, -1, st["metal"])
        if not side: return f
        t = Art(w, h * U); left_view = (side == "right") == (kind == "front")                                      # 从正面看，right 那半在左手；从背面看相反
        t.a = f.a[:, :w].copy() if left_view else f.a[:, w:].copy(); return t
    def end(h, seed):
        f = face(D, h * U, seed, st)
        for x, dx in ((0, 1), (D - 1, -1)): wrap(f, x, 0 if h == 5 else h * U - 1, dx, 1 if h == 5 else -1, st["metal"])
        if h == 10 and not st.get("lacquer"):                                                                      # 两头的提环
            M = st["metal"]; f.hang(lambda t: (t.rect(8, 4, 10, 6, M[4]), t.rect(17, 4, 19, 6, M[4]), t.px(9, 4, M[6]), t.px(18, 4, M[6]), t.line([(9, 6), (9, 10), (11, 12), (16, 12), (18, 10), (18, 6)], M[3], 2), t.line([(11, 12), (16, 12)], M[5])), 1, 2)
        return f
    def flat(kind, seed):
        n = 30 * U if side else w; f = Art(n, D, seed)
        if kind == "lid":
            f = face(n, D, seed, st); f.rect(0, 0, n - 1, 0, st["edge"][2])
            for x, dx in ((0, 1), (n - 1, -1)):
                for y, dy in ((0, 1), (D - 1, -1)): wrap(f, x, y, dx, dy, st["metal"])
        elif kind == "bottom": f.boards(0, 0, n - 1, D - 1, st["edge"], (10, 9, 9), "x", (2, 3, 2))
        else:                                                                                                      # 箱口：一圈厚边，里面是暗的；箱盖里侧同样留边
            f.boards(0, 0, n - 1, D - 1, st["wood"], (9, 10, 9), "x", (2, 1, 2)); inner = Art(n - 6, D - 6, seed + 1)
            if kind == "mouth": inner.rect(0, 0, n - 7, D - 7, VOID[1]); inner.rect(0, 0, n - 7, 4, VOID[0]); inner.rect(0, D - 9, n - 7, D - 7, VOID[2])
            else: inner.boards(0, 0, n - 7, D - 7, st["wood"], (8, 7, 7), "x", (1, 2, 1))
            for a, b, c, d in ((0, 0, n - 1, 2), (0, D - 3, n - 1, D - 1), (0, 0, 2, D - 1), (n - 3, 0, n - 1, D - 1)): f.rect(a, b, c, d, st["wood"][5])
            f.rect(0, 0, n - 1, 0, st["wood"][6]); f.rect(2, 2, n - 3, 2, st["wood"][2]); f.rect(2, 2, 2, D - 3, st["wood"][2]); f.put(inner, 3, 3)
        if side: t = Art(w, D); t.a = f.a[:, :w].copy() if side == "right" else f.a[:, w:].copy(); return t
        return f
    def lay(v, h, seed):
        y0 = v * U; low, up = ("inside", "lid") if h == 5 else ("bottom", "mouth")
        img.put(flat(low, seed).a[::-1], D, y0); img.put(flat(up, seed + 1).a[::-1], D + w, y0); y1 = y0 + D
        if side != "left": img.put(end(h, seed + 2).flip("180"), 0, y1)                                            # 西面
        img.put(full(h, seed + 3, "back").flip("180"), D, y1)
        if side != "right": img.put(end(h, seed + 4).flip("180"), D + w, y1)                                       # 东面
        img.put(full(h, seed + 5, "front").flip("180"), D + w + D, y1)
    lay(0, 5, st["seed"]); lay(19, 10, st["seed"] + 20)
    # 锁扣：宽 2（大箱每半 1）、高 4、厚 1
    M = st["metal"]; lw = (1 if side else 2) * U; lock = Art(4, 8); lock.rect(0, 0, 3, 7, M[5]); lock.rect(3, 0, 3, 7, M[3]); lock.rect(0, 7, 3, 7, M[1]); lock.rect(0, 0, 3, 0, M[6]); lock.rect(1, 3, 2, 5, M[0]); lock.rect(1, 2, 2, 2, M[3])
    if st.get("cord"): lock.rect(0, 1, 3, 1, CINNABAR[3]); lock.rect(0, 6, 3, 6, CINNABAR[2])
    front = lock if not side else Art(2, 8)
    if side: front.a = lock.a[:, :2].copy() if side == "right" else lock.a[:, 2:].copy()
    img.rect(U, 0, U + lw * 2 - 1, U - 1, M[4]); img.rect(0, U, U - 1, U + 7, M[3]); img.rect(U, U, U + lw - 1, U + 7, M[2]); img.rect(U + lw, U, U * 2 + lw - 1, U + 7, M[3]); img.put(front.flip("180"), U * 2 + lw, U)
    keep(f"entity/chest/{name}", img, depth=0)


WOOD = dict(wood=CAMPHOR, edge=DATE, metal=BRASS, tones=(4, 5, 4), seed=60)
SNARE = dict(WOOD, cord=True)
NIGHT = dict(wood=mat("0c0f10 111617 171d1f 1d2527 263032 303c3e 3c4a4c 4a5a5b", dz=3, sm=176, ds=4, f0=14, por=0), edge=mat("0a0d0e 101516 182022 243033 34454a", dz=5, sm=150, por=0), metal=mat("1d2524 34403e 53615d 74857f 93a59e b0c1b9 d0ddd6", z=228, dz=5, sm=140, ds=12, f0=60, por=0, metal=5, shine=237), lacquer=True, tones=(3, 3, 3), seed=64)
for tail, side in (("", None), ("_left", "left"), ("_right", "right")):
    chest("normal" + tail, WOOD, side); chest("trapped" + tail, SNARE, side); chest("christmas" + tail, WOOD, side)
chest("ender", NIGHT)


# ------------------------------------------------------------------ 铁作

def anvil_body():
    s = Art(seed=71); s.facets(np.ones((32, 32), bool), IRON, 3, 34, (4, 9))
    for x, y in ((3, 8), (20, 5), (27, 19), (9, 25), (15, 15)): s.rect(x, y, x + 1, y, RUST[1]); s.px(x + 2, y + 1, RUST[0])      # 几点锈
    s.rect(4, 0, 27, 0, IRON[5]); s.rect(4, 24, 27, 24, IRON[5]); s.rect(0, 4, 0, 27, IRON[5]); s.rect(31, 0, 31, 31, IRON[1]); return s                      # 只在各段的上沿和底沿收边


def anvil_top(cracks):
    s = Art(seed=72); m = np.zeros((32, 32), bool); m[:, 6:26] = True; s.facets(m, IRON, 4, 16, (4, 9)); face_ = np.zeros_like(m); face_[7:25, 8:24] = True; s.facets(face_, IRON, 6, 12, (4, 9)); s.rect(8, 7, 23, 7, IRON[7]); s.rect(8, 24, 23, 24, IRON[3])
    s.rect(6, 0, 6, 31, IRON[5]); s.rect(25, 0, 25, 31, IRON[2]); s.rect(6, 0, 25, 0, IRON[5]); s.rect(6, 31, 25, 31, IRON[2]); s.rect(11, 3, 13, 4, IRON[0]); s.rect(18, 3, 19, 4, IRON[0]); s.rect(11, 5, 13, 5, IRON[6])              # 方孔和圆孔
    for x, y in ((11, 11), (18, 14), (13, 19), (20, 20)): s.rect(x, y, x + 1, y, IRON[4]); s.px(x, y + 1, IRON[8])     # 锤印
    if cracks > 0:
        for p in ([(24, 9), (20, 11), (18, 14), (14, 15)], [(18, 14), (19, 18)], [(8, 22), (11, 20)]): s.line(p, IRON[0])
        s.poly([(25, 9), (22, 10), (25, 13)], IRON[1])
    if cracks > 1:
        for p in ([(14, 15), (11, 17), (9, 21)], [(19, 18), (17, 22), (19, 27), (17, 31)], [(12, 7), (14, 10), (13, 13)], [(6, 13), (11, 17)]): s.line(p, IRON[0], 1)
        s.poly([(6, 23), (11, 24), (9, 28), (6, 28)], IRON[1]); s.poly([(20, 0), (25, 0), (25, 5), (22, 4)], IRON[1]); s.poly([(16, 20), (19, 19), (20, 23), (17, 24)], IRON[1]); s.rect(16, 25, 19, 25, IRON[6])
    return s


save("anvil", anvil_body()); [save(n, anvil_top(k)) for k, n in enumerate(("anvil_top", "chipped_anvil_top", "damaged_anvil_top"))]


def tongs(t, x, y):
    t.line([(x + 1, y), (x, y + 3), (x + 4, y + 7), (x + 5, y + 15)], IRON[6], 2); t.line([(x + 6, y), (x + 7, y + 3), (x + 3, y + 7), (x + 1, y + 15)], IRON[6], 2); t.rect(x + 3, y + 6, x + 4, y + 7, IRON[8]); t.px(x + 4, y + 7, IRON[2]); t.rect(x + 1, y, x + 2, y + 1, IRON[4]); t.rect(x + 5, y, x + 6, y + 1, IRON[4])


def hammer(t, x, y, big=False):
    w = 10 if big else 8; t.rect(x + w // 2 - 1, y + 4, x + w // 2, y + 15, ELM[6]); t.rect(x + w // 2, y + 4, x + w // 2, y + 15, ELM[3]); t.rect(x, y, x + w - 1, y + 4, IRON[5]); t.rect(x, y, x + w - 1, y, IRON[7]); t.rect(x, y + 4, x + w - 1, y + 4, IRON[2]); t.rect(x + w - 1, y + 1, x + w - 1, y + 4, IRON[3]); t.rect(x, y + 1, x, y + 3, IRON[7])


def forge_side(seed):
    """锻台：厚铁面，下面是旧朱漆木座。"""
    s = Art(seed=seed); s.boards(3, 8, 28, 29, RED, (8, 7, 7), "x", (3, 2, 3), busy=.7); s.facets(np.pad(np.ones((7, 32), bool), ((0, 25), (0, 0))), IRON, 4, 9, (4, 9)); s.rect(0, 0, 31, 0, IRON[6]); s.rect(5, 0, 12, 0, IRON[7]); s.rect(0, 6, 31, 6, IRON[1]); s.rect(0, 7, 31, 8, RED[0])
    for x in (0, 28): s.board(x, 7, x + 3, 31, DATE, 3, "y"); s.rect(x, 7, x + 3, 9, IRON[3]); s.rect(x, 7, x + 3, 7, IRON[1]); s.nail(x + 1, 8); s.rect(x, 28, x + 3, 31, IRON[3]); s.rect(x, 28, x + 3, 28, IRON[5]); s.nail(x + 1, 29)
    s.sink(4, 8, 27, 27, 44); s.board(4, 28, 27, 31, DATE, 3, "x"); return s


def forge_top():
    s = Art(seed=74); s.facets(np.ones((32, 32), bool), IRON, 4, 30, (5, 11)); m = np.zeros((32, 32), bool); m[8:24, 8:24] = True; s.facets(s.mask(lambda d: d.polygon([(7, 9), (12, 6), (22, 7), (25, 12), (24, 22), (17, 26), (9, 24), (6, 17)], fill=1)), IRON, 5, 14, (4, 8))
    for k in (0, 31): s.rect(0, k, 31, k, IRON[2 if k else 6]); s.rect(k, 0, k, 31, IRON[2 if k else 5])
    s.rect(2, 2, 29, 2, IRON[2]); s.rect(2, 29, 29, 29, IRON[6]); s.rect(2, 2, 2, 29, IRON[2]); s.rect(29, 2, 29, 29, IRON[6])
    for x, y in ((3, 3), (27, 3), (3, 27), (27, 27)): s.nail(x, y, t=5)
    for x, y in ((12, 12), (18, 10), (20, 17), (14, 20), (10, 16), (17, 15)): s.rect(x, y, x + 2, y, IRON[3]); s.rect(x, y + 1, x + 2, y + 1, IRON[7])
    return s


save("smithing_table_top", forge_top()); t = forge_side(75); t.hang(lambda a: tongs(a, 6, 11)); t.hang(lambda a: hammer(a, 17, 11)); save("smithing_table_front", t)
t = forge_side(76); t.hang(lambda a: hammer(a, 5, 11, True)); t.hang(lambda a: chisel(a, 18, 12, 1)); t.hang(lambda a: chisel(a, 23, 12, 3)); save("smithing_table_side", t)
t = Art(seed=77); t.boards(0, 0, 31, 31, RED, (11, 10, 11), "x", (1, 2, 1)); save("smithing_table_bottom", t)


def cutter_top():
    s = Art(seed=78); s.slab(0, 0, 31, 31, STONE, 5, 18, 14)
    for a, b in ((0, 0), (0, 28), (28, 0), (28, 28)): s.endgrain(a, b, a + 3, b + 3, DATE, 4)
    s.rect(4, 0, 27, 0, STONE[6]); s.rect(4, 31, 27, 31, STONE[3]); s.rect(1, 15, 30, 16, IRON[0]); s.rect(1, 14, 30, 14, STONE[2]); s.rect(1, 17, 30, 17, STONE[7])        # 锯缝
    s.shade(s.mask(lambda d: d.polygon([(3, 13), (28, 13), (24, 10), (8, 11)], fill=1)), 1.07)
    for x in (6, 11, 16, 21, 26): s.px(x, 23, STONE[2]); s.px(x, 24, STONE[2])                                      # 台面刻度
    s.rect(6, 25, 26, 25, STONE[3]); return s


def cutter_side():
    s = Art(seed=79); s.slab(0, 14, 31, 31, STONE, 4, 9, 8); s.rect(0, 14, 31, 14, STONE[6]); s.rect(0, 17, 31, 17, STONE[2]); s.rect(0, 18, 31, 18, STONE[5])
    for x in (0, 27): s.board(x, 14, x + 4, 31, DATE, 4, "y"); s.endgrain(x + 1, 15, x + 3, 17, ELM, 4)
    s.board(5, 24, 26, 27, DATE, 4, "x"); s.rect(5, 28, 26, 28, STONE[1]); s.rect(5, 23, 26, 23, DATE[5]); s.nail(7, 25); s.nail(23, 25); s.fill(np.arange(32)[:, None].repeat(32, 1) < 14, STONE[4]); return s


def cutter_saw(f):
    s = Art(); y, x = np.mgrid[0:32, 0:32]; cx, cy = 15.5, 31.5; r = np.hypot(x - cx, y - cy); a = np.degrees(np.arctan2(cy - y, x - cx)) + f * 6; tooth = (a % 18) / 18; m = (r < 11.4 + tooth * 2.4) & (y > 17); s.fill(m, IRON[6]); s.fill(m & (r > 11), IRON[8]); s.fill(m & (tooth < .2) & (r > 10.6), IRON[4])
    s.fill(m & (r < 9.4) & (r > 8.5), IRON[4]); s.fill(m & (r < 8.5) & ((a % 90) < 24), IRON[7]); s.fill(m & (r < 4.5), IRON[3]); s.fill(m & (r < 3), BRASS[4]); return s


save("stonecutter_top", cutter_top()); save("stonecutter_side", cutter_side()); t = Art(seed=80); t.slab(0, 0, 31, 31, STONE, 3, 16, 12); save("stonecutter_bottom", t); save("stonecutter_saw", stack([cutter_saw(i) for i in range(3)])); meta("stonecutter_saw", 1)

GRIT = mat("4a443a 645c4e 7d7463 938975 a69b86 b8ad98 c8bea9", dz=8, sm=18, por=50)                                                    # 黄砂石


def grind_side():
    s = Art(seed=81); y, x = np.mgrid[0:32, 0:32]; m = (x < 24) & (y < 24); s.facets(m, GRIT, 4, 16, (4, 9)); r = np.hypot(x - 11.5, y - 11.5); q = np.maximum(abs(x - 11.5), abs(y - 11.5))
    s.fill(m & (abs(r - 9.6) < .5), GRIT[3]); s.fill(m & (abs(r - 6.6) < .5) & (x + y < 26), GRIT[5]); s.fill(m & (q > 10.6), GRIT[3]); s.fill(m & (y == 0), GRIT[6]); s.fill(m & (y == 23), GRIT[1]); s.fill(m & (x == 23), GRIT[2]); s.fill(r < 3.6, DATE[2]); s.fill(r < 2.6, DATE[5]); s.rect(11, 11, 12, 12, IRON[5]); s.rect(5, 20, 8, 20, GRIT[2]); s.rect(16, 4, 19, 4, GRIT[2]); return s


def grind_round():
    s = Art(seed=82); m = np.zeros((32, 32), bool); m[:24, :16] = True; s.facets(m, GRIT, 4, 10, (4, 8)); s.facets(m & (np.arange(32)[None] > 3) & (np.arange(32)[None] < 12), GRIT, 5, 6, (3, 6))
    for y, a, b in ((3, 4, 10), (8, 5, 12), (13, 3, 9), (18, 6, 11), (21, 4, 8)): s.rect(a, y, b, y, GRIT[3])
    s.rect(0, 0, 0, 23, GRIT[5]); s.rect(15, 0, 15, 23, GRIT[2]); s.rect(0, 0, 15, 0, GRIT[6]); s.rect(0, 23, 15, 23, GRIT[2]); return s


def grind_pivot():
    s = Art(seed=83); s.board(0, 0, 11, 11, DATE, 4, "y"); s.rect(0, 0, 11, 0, DATE[6]); s.rect(11, 0, 11, 11, DATE[1]); s.disc(5.5, 5.5, 3.4, IRON[2]); s.disc(5.5, 5.5, 2.5, IRON[5]); s.rect(4, 5, 7, 6, IRON[7]); s.board(12, 0, 15, 11, DATE, 4, "y"); s.board(16, 0, 19, 11, DATE, 5, "y"); return s


save("grindstone_side", grind_side()); save("grindstone_round", grind_round()); save("grindstone_pivot", grind_pivot())


# ------------------------------------------------------------------ 案子

def cloth(s, x0, y0, x1, y1):
    """蓝印花布：靛蓝底，留白的四瓣小花，错行排。"""
    s.rect(x0, y0, x1, y1, INDIGO[2])
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            n = (y - y0) // 5; u, v = (x - x0 + n * 4) % 8 - 3, (y - y0) % 5 - 2
            if abs(u) + abs(v) == 1: s.px(x, y, PAPER[4])
            elif u == 4 and v == 0: s.px(x, y, INDIGO[4])
            elif (x + y * 3) % 5 == 0: s.px(x, y, INDIGO[1])


def warp(s, x0, y0, x1, y1, k=0):
    for x in range(x0, x1 + 1):
        s.rect(x, y0, x, y1, PAPER[[4, 1, 3, 0][x % 4]] if x % 2 == 0 else PAPER[0] if x % 4 == 1 else ELM[1])


def loom_front():
    s = Art(seed=91); s.rect(0, 0, 31, 31, ELM[1]); warp(s, 3, 3, 28, 14); s.rect(3, 3, 28, 3, PAPER[1]); cloth(s, 3, 17, 28, 25); s.rect(3, 25, 28, 25, INDIGO[0]); s.rect(3, 26, 28, 28, VOID[2])
    s.hang(lambda t: (t.board(0, 13, 31, 16, FIR, 4, "x"), t.rect(0, 13, 31, 13, FIR[6]), t.rect(0, 16, 31, 16, FIR[1])), 0, 2, .6)
    s.board(0, 0, 31, 2, FIR, 5, "x"); s.board(0, 28, 31, 31, FIR, 4, "x")
    for x in (0, 29): s.board(x, 0, x + 2, 31, FIR, 5, "y")
    s.rect(2, 3, 2, 27, FIR[1]); s.hang(lambda t: (t.poly([(8, 8), (11, 6), (19, 6), (22, 8), (19, 10), (11, 10)], ELM[6]), t.rect(11, 8, 19, 9, INDIGO[3]), t.rect(11, 10, 19, 10, ELM[2])), 1, 1)      # 梭子
    return s


def loom_top():
    s = Art(seed=92); s.rect(0, 0, 31, 31, ELM[0]); warp(s, 3, 0, 28, 31); cloth(s, 3, 23, 28, 28)
    for y, t in ((0, 5), (10, 4), (20, 4), (29, 5)): s.hang(lambda a: a.board(0, y, 31, y + 2, FIR, t, "x"), 0, 1, .55)
    for x in (0, 29): s.board(x, 0, x + 2, 31, FIR, 5, "y")
    return s


def loom_side():
    s = Art(seed=93); s.boards(3, 3, 28, 28, ELM, (9, 8, 9), "x", (3, 4, 3)); s.board(0, 0, 31, 2, FIR, 5, "x"); s.board(0, 28, 31, 31, FIR, 4, "x"); s.hang(lambda t: t.board(3, 14, 28, 16, FIR, 4, "x"), 0, 1)
    for x in (0, 29): s.board(x, 0, x + 2, 31, FIR, 5, "y")
    s.rect(2, 3, 2, 27, FIR[1])
    s.hang(lambda t: (t.disc(22, 22, 4.4, INDIGO[1]), t.fill(t.disc(22, 22, 3.4), PAPER[4]), t.fill(t.disc(22, 22, 2.3), INDIGO[2]), t.disc(22, 22, 1.2, ELM[5])), 1, 2)                                 # 布卷的端头
    s.hang(lambda t: (t.disc(9, 8, 3.4, ELM[5]), t.disc(9, 8, 2.4, PAPER[4]), t.disc(9, 8, 1, ELM[1])), 1, 1); return s


save("loom_front", loom_front()); save("loom_top", loom_top()); save("loom_side", loom_side()); t = Art(seed=94); t.boards(0, 0, 31, 31, FIR, (11, 10, 11), "x", (2, 1, 2)); save("loom_bottom", t)


def desk(seed, drawers=()):
    s = Art(seed=seed); s.boards(0, 0, 31, 31, DATE, (4, 10, 9, 9), "x", (5, 3, 4, 3), busy=.8); s.rect(0, 0, 31, 0, DATE[6]); s.rect(0, 4, 31, 5, DATE[0])
    for x in (0, 29): s.board(x, 4, x + 2, 31, DATE, 5, "y")
    s.rect(3, 29, 28, 31, DATE[4]); s.rect(3, 29, 28, 29, DATE[6])
    for x0, y0, x1, y1 in drawers:
        s.rect(x0 - 1, y0 - 1, x1 + 1, y1 + 1, DATE[0]); s.board(x0, y0, x1, y1, ELM, 4, "x", busy=.8); s.rect(x0, y0, x1, y0, ELM[6]); c = (x0 + x1) // 2
        s.hang(lambda t: (t.rect(c - 1, y0 + 2, c + 2, y0 + 3, BRASS[4]), t.rect(c - 1, y0 + 2, c + 1, y0 + 2, BRASS[6]), t.rect(c - 1, y0 + 4, c + 2, y0 + 5, BRASS[2]), t.rect(c, y0 + 4, c + 1, y0 + 4, DATE[1])), 1, 1)
    return s


def map_top():
    """案上摊着一张舆图，压着砚和笔。"""
    s = Art(seed=101); s.boards(0, 0, 31, 31, DATE, (8, 8, 8, 8), "x", (4, 5, 4, 3)); s.rect(0, 0, 31, 0, DATE[6]); s.rect(0, 31, 31, 31, DATE[1])
    def sheet(t):
        t.poly([(3, 4), (23, 3), (24, 26), (4, 28)], PAPER[4]); t.poly([(3, 4), (6, 4), (7, 27), (4, 28)], PAPER[5]); t.poly([(16, 20), (23, 18), (24, 26), (15, 27)], PAPER[3])
        t.line([(23, 5), (21, 9), (17, 12), (16, 16), (12, 19), (12, 23), (9, 27)], INDIGO[4], 2); t.line([(16, 15), (20, 17), (23, 17)], INDIGO[4])                 # 河
        for x, y, h in ((9, 11, 5), (13, 9, 4), (6, 13, 3), (19, 23, 4), (15, 24, 3)): t.poly([(x - h + 1, y), (x, y - h), (x + h - 1, y)], JADE[3]); t.line([(x, y - h), (x + h - 1, y)], JADE[1]); t.px(x, y - h, JADE[5])
        for x, y in ((8, 17), (20, 13), (18, 7)): t.rect(x, y, x + 1, y + 1, DATE[1])                                                                          # 城
        t.rect(18, 24, 18, 24, JADE[5]); t.rect(5, 23, 7, 25, CINNABAR[2]); t.px(6, 24, PAPER[4])
    s.hang(sheet, 1, 2, .6)
    s.hang(lambda t: (t.rect(25, 18, 30, 27, IRON[2]), t.rect(25, 18, 30, 18, IRON[5]), t.rect(26, 20, 29, 23, VOID[0]), t.rect(26, 25, 29, 26, IRON[3])), 1, 1); s.hang(lambda t: (t.rect(27, 3, 28, 10, BAMBOO[5]), t.rect(28, 3, 28, 10, BAMBOO[2]), t.rect(27, 11, 28, 13, PAPER[3]), t.px(27, 14, VOID[1]), t.px(28, 13, VOID[1])), 1, 1)
    return s


def scrolls():
    """卷轴格：六个格子，轴头朝外。"""
    s = desk(102); s.rect(3, 6, 28, 28, DATE[0])
    for j in range(2):
        for i in range(3):
            x, y = 4 + i * 8, 7 + j * 11; s.rect(x, y, x + 7, y + 9, VOID[2]); s.rect(x, y, x + 7, y + 1, VOID[0])
            for a, b, c in [((3, 7, 0), (6, 7, 1)), ((3, 6, 2), (6, 8, 0)), ((2, 7, 1),), ((3, 7, 2),), ((2, 7, 0), (6, 7, 2), (4, 4, 1)), ((3, 7, 1), (6, 7, 0))][j * 3 + i]:
                p, q = x + a, y + b; s.rect(p - 1, q - 1, p + 1, q + 1, [PAPER[3], INDIGO[3], CINNABAR[1]][c]); s.px(p, q, DATE[1]); s.rect(p - 1, q - 2, p, q - 2, PAPER[2])
    s.sink(4, 7, 27, 28, 56); s.rect(3, 17, 28, 17, DATE[5]); s.rect(12, 6, 12, 28, DATE[4]); s.rect(20, 6, 20, 28, DATE[4]); return s


save("cartography_table_top", map_top()); save("cartography_table_side1", scrolls()); save("cartography_table_side3", desk(103, ((5, 8, 26, 15), (5, 19, 26, 26))))
t = desk(104, ((5, 21, 26, 27),))
for x, h, c in ((7, 9, PAPER[2]), (12, 11, INDIGO[3]), (17, 8, PAPER[3]), (22, 10, DATE[2])): t.hang(lambda a: (a.rect(x, 7, x + 1, 6 + h, BAMBOO[5]), a.rect(x + 1, 7, x + 1, 6 + h, BAMBOO[2]), a.rect(x, 6 + h, x + 1, 8 + h, c), a.px(x, 9 + h, c)), 1, 1)
t.rect(4, 6, 27, 6, FIR[4]); t.rect(4, 7, 27, 7, DATE[1]); save("cartography_table_side2", t)


def arrow(t, x, y, n, c=PAPER, down=False):
    """竖着的一支箭：铁镞、竹杆、羽。"""
    t.rect(x, y, x, y + n, BAMBOO[5]); a = y + n; t.px(x, y - 2, IRON[7]); t.rect(x - 1, y - 1, x + 1, y, IRON[6]); t.px(x + 1, y, IRON[3])
    for k in range(6): t.px(x - 1, a - k, c[4 if k % 2 else 3]); t.px(x + 1, a - k, c[2 if k % 2 else 3])
    t.px(x - 1, a, c[1])


def fletch_box(seed):
    s = Art(seed=seed); s.boards(3, 5, 28, 28, FIR, (8, 8, 8), "x", (4, 5, 4)); s.board(0, 0, 31, 4, FIR, 6, "x", seam=3); s.rect(0, 5, 31, 5, FIR[0]); s.board(3, 29, 28, 31, ELM, 5, "x")
    for x in (0, 29): s.board(x, 5, x + 2, 31, ELM, 5, "y")
    s.rect(3, 6, 28, 7, FIR[2]); s.sink(3, 6, 28, 28, 44); return s


def bow(t, x, y):
    t.line([(x + 6, y), (x + 2, y + 3), (x + 1, y + 9), (x + 2, y + 15), (x + 6, y + 18)], ELM[5], 2); t.line([(x + 6, y), (x + 3, y + 3), (x + 2, y + 9)], ELM[7]); t.rect(x + 1, y + 7, x + 2, y + 11, RED[4]); t.line([(x + 7, y), (x + 7, y + 18)], PAPER[4])


def feather(t, x, y, k):
    """一根翎：斜的羽轴，两侧羽枝，尖上一截深色。"""
    rows = ["..ab......", ".aabb.....", ".aawbb....", "aaawbb....", "aacwbbb...", ".aaawbb...", ".aaawbbb..", "..aacwbb..", "..aaawbb..", "...aaawb..", "....aawb..", ".....aaw..", ".......w..", "........w."]
    t.glyph(x, y, rows, {"a": PAPER[4 - k], "b": PAPER[3 - k], "w": PAPER[0], "c": PAPER[1]}); [t.px(x + i, y + j, IRON[5 - k]) for i, j in ((2, 0), (3, 0), (1, 1), (2, 1), (3, 1), (4, 1))]


def fletch_top():
    s = Art(seed=113); s.boards(0, 0, 31, 31, FIR, (11, 10, 11), "x", (5, 6, 5)); s.board(0, 0, 31, 1, ELM, 5, "x"); s.board(0, 30, 31, 31, ELM, 4, "x"); s.board(0, 0, 1, 31, ELM, 5, "y"); s.board(30, 0, 31, 31, ELM, 4, "y")
    for x, y, n in ((6, 7, 18), (10, 6, 20), (14, 8, 17)): s.hang(lambda t: arrow(t, x, y, n), 1, 1)
    s.hang(lambda t: feather(t, 18, 5, 0)); s.hang(lambda t: (t.rect(19, 22, 27, 24, IRON[6]), t.rect(19, 24, 27, 24, IRON[8]), t.rect(17, 22, 18, 24, ELM[3]), t.rect(28, 21, 28, 25, ELM[3])))                                           # 刮刀
    return s


def quiver():
    s = fletch_box(112)
    def box(t):
        for x, y, c in ((9, 8, PAPER), (12, 7, CINNABAR * 2), (15, 8, PAPER), (18, 7, INDIGO + PAPER[3:])): 
            for k in range(6): t.rect(x - 1, y + k, x + 1, y + k, c[3 if k % 2 else 2]); t.px(x, y + k, BAMBOO[5])
        t.poly([(7, 13), (20, 13), (19, 27), (9, 27)], ELM[3]); t.poly([(7, 13), (10, 13), (11, 27), (9, 27)], ELM[4]); t.rect(7, 13, 20, 14, BRASS[4]); t.rect(8, 21, 19, 22, BRASS[3]); t.rect(9, 27, 19, 27, ELM[1])
    s.hang(box); s.hang(lambda t: (t.line([(25, 9), (25, 25)], PAPER[3], 2), t.rect(23, 9, 27, 11, ELM[5]), t.rect(23, 23, 27, 25, ELM[5]), t.rect(24, 13, 26, 21, PAPER[3]), t.line([(24, 14), (26, 15)], PAPER[1]), t.line([(24, 18), (26, 19)], PAPER[1])))                                    # 弦线轴
    return s


save("fletching_table_top", fletch_top()); t = fletch_box(111); t.hang(lambda a: bow(a, 5, 8)); t.hang(lambda a: arrow(a, 18, 11, 15)); t.hang(lambda a: arrow(a, 23, 11, 15, CINNABAR + PAPER[3:])); save("fletching_table_front", t); save("fletching_table_side", quiver())


# ------------------------------------------------------------------ 附魔台、酿造台、锅、堆肥、讲台、漏斗

INK = mat("101314 171b1d 20262a 2b3338 374147 46525a", dz=6, sm=124, ds=6, f0=12, por=0)                                                            # 黑石


def array_top():
    """黑石案，刻一圈八卦，中间朱砂圆心，四角嵌玉。"""
    s = Art(seed=121); y, x = np.mgrid[0:32, 0:32]; r = np.hypot(x - 15.5, y - 15.5); s.slab(0, 0, 31, 31, INK, 3, 20, 10); s.fill(r < 14, INK[2]); s.fill((r < 14) & (r > 13), BRASS[3]); s.fill((r < 14) & (r > 13) & (y > 15), BRASS[2]); s.fill((r < 7) & (r > 6), BRASS[4]); s.fill(r < 6, CINNABAR[0]); s.fill(r < 5, CINNABAR[1]); s.fill((r < 5) & (x + y < 29), CINNABAR[2])
    tri = [0b111, 0b011, 0b101, 0b001, 0b000, 0b100, 0b010, 0b110]
    for k, bits in enumerate(tri):                                                                                 # 乾兑离震坤艮坎巽
        a = np.radians(k * 45 - 90); ux, uy, vx, vy = np.cos(a), np.sin(a), -np.sin(a), np.cos(a)
        for j in range(3):
            for w in np.arange(-2.2, 2.3, .5):
                if not bits >> j & 1 and abs(w) < .8: continue
                d = 8.2 + j * 1.9; s.px(int(round(15.5 + ux * d + vx * w)), int(round(15.5 + uy * d + vy * w)), BRASS[5])
    s.rect(15, 14, 16, 17, BRASS[5]); s.rect(14, 15, 17, 16, BRASS[5]); s.rect(15, 15, 16, 16, CINNABAR[0])
    for a, b in ((0, 0), (26, 0), (0, 26), (26, 26)):
        s.rect(a, b, a + 5, b + 5, BRASS[2]); s.rect(a + 1, b + 1, a + 4, b + 4, JADE[4]); s.rect(a + 1, b + 1, a + 3, b + 1, JADE[6]); s.rect(a + 2, b + 4, a + 4, b + 4, JADE[2]); s.px(a + 2, b + 2, JADE[5])
    return s


def array_side():
    s = Art(seed=122); s.slab(0, 8, 31, 31, INK, 2, 14, 8); s.rect(0, 8, 31, 11, INK[4]); s.rect(0, 8, 31, 8, INK[5]); s.rect(0, 11, 31, 11, INK[0]); s.rect(0, 28, 31, 31, INK[3]); s.rect(0, 28, 31, 28, INK[5]); s.rect(0, 27, 31, 27, INK[0])
    s.hang(lambda t: (t.poly([(8, 8), (23, 8), (23, 20), (16, 24), (15, 24), (8, 20)], CINNABAR[1]), t.poly([(8, 8), (12, 8), (12, 22), (8, 20)], CINNABAR[2]), t.line([(8, 19), (15, 23), (16, 23), (23, 19)], BRASS[4]), t.line([(9, 21), (15, 24)], BRASS[2]), t.rect(8, 8, 23, 8, CINNABAR[3])), 1, 1)
    s.rect(14, 12, 17, 12, BRASS[5]); s.rect(14, 14, 17, 14, BRASS[5]); s.rect(14, 16, 17, 16, BRASS[5]); s.px(15, 14, CINNABAR[1]); s.px(16, 14, CINNABAR[1])
    for x in (0, 26): s.rect(x, 8, x + 5, 14, BRASS[2]); s.rect(x + 1, 9, x + 4, 13, JADE[4]); s.rect(x + 1, 9, x + 3, 9, JADE[6]); s.rect(x + 2, 13, x + 4, 13, JADE[2])
    for x in (2, 26): s.rect(x, 17, x + 3, 25, INK[1]); s.rect(x + 3, 17, x + 3, 25, INK[4]); s.rect(x, 25, x + 3, 25, INK[4])
    s.rect(0, 0, 31, 7, INK[2]); return s


save("enchanting_table_top", array_top()); save("enchanting_table_side", array_side()); t = Art(seed=123); t.slab(0, 0, 31, 31, INK, 2, 18, 10); save("enchanting_table_bottom", t)


def book():
    """附魔台和讲台上的书：蓝布面的线装书。"""
    s = Art(128, 64, 124)
    for u in (0, 32):                                                                                              # 左右封皮，各 6×10
        s.rect(u, 0, u + 23, 19, INDIGO[2])
        for x, y in ((u, 0), (u + 12, 0)):
            s.rect(x, y, x + 11, y + 19, INDIGO[2]); s.rect(x, y, x + 11, y, INDIGO[4]); s.rect(x, y + 19, x + 11, y + 19, INDIGO[0]); s.rect(x + 2, y + 2, x + 4, y + 11, PAPER[4]); s.rect(x + 3, y + 4, x + 3, y + 9, VOID[2])
            for k in (3, 8, 13, 17): s.rect(x + 9, y + k, x + 11, y + k, PAPER[3])
            s.rect(x + 9, y, x + 9, y + 19, INDIGO[3])
    s.rect(24, 0, 31, 19, INDIGO[1]); s.rect(24, 0, 24, 19, INDIGO[3])
    def leaf(x, y, w, h):
        s.rect(x, y, x + w - 1, y + h - 1, PAPER[5]); s.rect(x, y, x + w - 1, y, PAPER[3]); s.rect(x, y + h - 1, x + w - 1, y + h - 1, PAPER[3])
        for i, k in enumerate(range(x + 1, x + w - 1, 2)): s.rect(k, y + 2, k, y + h - 3 - [0, 3, 1, 5][i % 4], VOID[3]); s.px(k, y + 5 + i % 3, PAPER[4])
    s.rect(0, 20, 24 * 2 - 1, 20 + 17, PAPER[3])
    for x in range(0, 48, 2): s.rect(x, 20, x, 37, PAPER[2])                                                       # 书口
    for u in (0, 24): leaf(u + 2, 22, 10, 16); leaf(u + 14, 22, 10, 16)
    for u in (48, 58): leaf(u, 20, 10, 16)
    keep("entity/enchanting_table_book", s, depth=0)


book()


GOURD = mat("4a2f16 6e4720 93632d b4823f cd9f5a e0bb7c", z=226, dz=6, sm=130, ds=6, por=0)


def gourds():
    """铜架，三只挂着的葫芦。左半是挂了葫芦的一臂，右半是空臂，正中是立柱。"""
    s = Art(seed=131)
    for x0, x1, tip in ((3, 13, 3), (18, 28, 28)):
        s.line([(x0, 6), (x1, 6)] if x0 < 10 else [(x0, 6), (x1, 6)], COPPER[4]); s.line([(x0, 7), (x1, 7)], COPPER[1]); s.rect(tip, 4, tip + (1 if x0 < 10 else 0), 7, COPPER[5]); s.px(tip, 3, COPPER[4])
    s.line([(13, 11), (10, 8)], COPPER[3]); s.line([(18, 11), (21, 8)], COPPER[3])
    s.rect(24, 8, 24, 10, COPPER[3]); s.rect(24, 11, 25, 11, COPPER[2])
    G = GOURD
    s.rect(6, 8, 6, 9, CINNABAR[2]); s.rect(5, 10, 7, 11, DATE[3]); s.disc(6, 14.4, 2.9, G[3]); s.disc(6, 21, 4.7, G[3]); s.rect(4, 17, 8, 17, CINNABAR[2]); s.rect(8, 17, 9, 19, CINNABAR[1])
    for x, y in ((4, 13), (5, 12), (3, 19), (3, 20), (4, 18)): s.px(x, y, G[5])
    for x, y in ((8, 14), (8, 15), (9, 22), (9, 21), (8, 24), (7, 25), (10, 20), (10, 21), (9, 23)): s.px(x, y, G[1])
    s.rect(4, 25, 7, 25, G[1])
    s.rect(14, 4, 17, 31, COPPER[3]); s.rect(14, 4, 14, 31, COPPER[5]); s.rect(17, 4, 17, 31, COPPER[1])
    for y in (4, 10, 20, 27): s.rect(14, y, 17, y + 1, COPPER[4]); s.rect(14, y + 1, 17, y + 1, COPPER[1]); s.px(14, y, COPPER[5])
    return s


def gourd_base():
    s = Art(seed=132); s.slab(0, 0, 31, 31, INK, 3, 18, 8); s.rect(0, 28, 31, 28, INK[5])
    for cx, cy in ((8, 8), (8, 24), (24, 16)):
        y, x = np.mgrid[0:32, 0:32]; r = np.hypot(x - cx + .5, y - cy + .5); s.fill((r < 4.8) & (r > 3.6), COPPER[3]); s.fill((r < 4.8) & (r > 3.6) & (y < cy), COPPER[5]); s.fill(r <= 3.6, INK[1])
    return s


save("brewing_stand", gourds()); save("brewing_stand_base", gourd_base())


def cauldron(part):
    s = Art(seed=141); y, x = np.mgrid[0:32, 0:32]; q = np.maximum(abs(x - 15.5), abs(y - 15.5)); full = np.ones((32, 32), bool)
    if part == "side":                                                                                             # 铸铁大锅：口沿、两道箍、一排乳钉，兽环在中间
        s.facets(full, IRON, 3, 26, (5, 11)); s.rect(0, 0, 31, 3, IRON[4]); s.rect(0, 0, 31, 0, IRON[7]); s.rect(8, 0, 15, 0, IRON[6]); s.rect(0, 3, 31, 3, IRON[1]); s.rect(0, 4, 31, 4, IRON[1])
        for a in (8, 20): s.rect(0, a, 31, a, IRON[5]); s.rect(0, a + 1, 31, a + 1, IRON[1])
        for a in range(2, 32, 6):
            if not 11 < a < 19: s.rect(a, 5, a + 1, 6, IRON[6]); s.px(a + 1, 6, IRON[2])
        s.hang(lambda t: (t.rect(13, 9, 18, 12, IRON[5]), t.rect(13, 9, 18, 9, IRON[7]), t.px(14, 10, IRON[1]), t.px(17, 10, IRON[1]), t.fill(t.disc(15.5, 14.5, 4.4) & ~t.disc(15.5, 14.5, 2.9) & (y > 12), IRON[6]), t.rect(14, 18, 17, 18, IRON[4])), 1, 1)
        s.rect(0, 25, 31, 25, IRON[1]); s.rect(8, 26, 23, 31, IRON[1])
        for a in (0, 24): s.rect(a, 26, a + 7, 31, IRON[4]); s.rect(a, 26, a + 7, 26, IRON[5]); s.rect(a, 30, a + 7, 31, IRON[2]); s.rect(a + 7, 26, a + 7, 31, IRON[2])
        for a, b in ((4, 15), (25, 13), (22, 22), (7, 23)): s.rect(a, b, a + 1, b, RUST[1])
    elif part == "top":
        m = q > 11.4; s.facets(m, IRON, 5, 20, (3, 7)); s.fill(m & (q > 14.6), IRON[4]); s.rect(0, 0, 31, 0, IRON[7]); s.fill(m & (q < 12.6), IRON[2])
        for a, b in ((1, 1), (29, 1), (1, 29), (29, 29)): s.nail(a, b, t=5)
    elif part == "inner":
        s.facets(full, IRON, 2, 26, (5, 11)); s.fill(q > 14.6, IRON[3]); s.disc(15.5, 15.5, 8, IRON[1]); s.disc(15.5, 15.5, 5, IRON[2])
    else:
        m = (abs(x - 15.5) > 7.4) & (abs(y - 15.5) > 7.4) & ~((abs(x - 15.5) < 11.4) & (abs(y - 15.5) < 11.4)); s.fill(m, IRON[2]); s.fill(m & (y % 16 == 0), IRON[4])
    return s


for p in ("side", "top", "inner", "bottom"): save("cauldron_" + p, cauldron(p))


def basket_side():
    """竹篓：密编，三道绞边。"""
    s = Art(seed=151); s.weave(0, 4, 31, 27, BAMBOO, 3, 4, 3)
    for y, p in ((0, 0), (28, 2)): s.hoop(y, high=4, phase=p); s.shade(np.arange(32)[:, None].repeat(32, 1) == y + 4, .6)
    return s


HEAP = mat("231a12 32261a 443423 57432c 6a5337", z=205, dz=13, sm=8, por=60)


def compost(ready):
    s = Art(seed=152); g = s.rng; s.facets(np.ones((32, 32), bool), HEAP, 2, 40, (3, 8)); C = [BAMBOO[3], JADE[2], ELM[5], DATE[1], BAMBOO[1]]
    for _ in range(46):
        x, y, a = g.integers(0, 30), g.integers(0, 31), g.integers(4); s.line([(x, y), (x + [3, 2, 0, -2][a], y + [0, 2, 3, 2][a])], C[int(g.integers(5))])
    if ready:
        for _ in range(30): x, y = int(g.integers(4, 27)), int(g.integers(4, 27)); s.rect(x, y, x + 1, y, PAPER[4]); s.px(x, y + 1, PAPER[2])
    y, x = np.mgrid[0:32, 0:32]; s.a[np.maximum(abs(x - 15.5), abs(y - 15.5)) > 12] = 0; return s


save("composter_side", basket_side()); t = Art(seed=153); t.weave(0, 0, 31, 31, BAMBOO, 2, 4, 4); save("composter_bottom", t); save("composter_compost", compost(False)); save("composter_ready", compost(True))
t = Art(seed=154); [t.hoop(y, high=4, phase=p) for y, p in ((0, 0), (28, 4))]; q = Art(); [q.hoop(y, high=4, phase=p) for y, p in ((0, 2), (28, 6))]; t.a[4:28] = q.a.transpose(1, 0, 2)[4:28]; save("composter_top", t)


def lectern(part):
    """经案：斜面读架，方柱，厚底座。"""
    s = Art(seed=161)
    if part == "top":                                                                                              # 读架面，带挡书的横条
        s.boards(0, 0, 31, 31, ELM, (8, 8, 8, 8), "x", (5, 4, 5, 4)); 
        for x in (0, 30): s.board(x, 0, x + 1, 31, DATE, 4, "y")
        s.board(0, 0, 31, 3, DATE, 4, "x"); s.board(0, 26, 31, 29, DATE, 4, "x"); s.rect(2, 4, 29, 4, ELM[2]); s.rect(5, 8, 26, 8, ELM[2]); s.rect(5, 22, 26, 22, ELM[2]); s.rect(5, 8, 5, 22, ELM[2]); s.rect(26, 8, 26, 22, ELM[2]); s.rect(5, 23, 26, 23, ELM[7])
    elif part == "base":
        s.boards(0, 0, 31, 31, ELM, (8, 8, 8, 8), "x", (4, 5, 4, 5)); s.rect(0, 12, 31, 12, ELM[6]); s.rect(0, 15, 31, 15, DATE[1]); s.board(0, 28, 31, 31, ELM, 4, "x"); s.rect(0, 28, 31, 28, ELM[6]); s.rect(0, 31, 31, 31, DATE[1]); s.rect(9, 9, 22, 22, ELM[3])
    elif part == "front":                                                                                          # 左半 8×13 是柱子背后的书格，右半是柱子正面
        s.boards(0, 0, 15, 31, ELM, (8, 8), "y", (4, 3)); s.rect(1, 2, 14, 12, VOID[2]); s.rect(1, 2, 14, 3, VOID[0]); s.rect(1, 13, 14, 13, ELM[6]); s.rect(1, 15, 14, 24, VOID[2]); s.rect(1, 15, 14, 16, VOID[0]); s.rect(1, 25, 14, 25, ELM[6])
        for x, y, w, c in ((2, 5, 3, INDIGO[3]), (5, 6, 2, PAPER[3]), (7, 5, 3, INDIGO[2]), (11, 6, 3, RED[4])): s.rect(x, y, x + w - 1, 12, c); s.rect(x, y, x, 12, [min(255, v + 22) for v in c]); s.rect(x, y + 2, x + w - 1, y + 2, PAPER[4])
        for x, y, w, h, c in ((2, 22, 9, 3, INDIGO[3]), (3, 20, 9, 2, PAPER[3]), (2, 18, 8, 2, RED[4])): s.rect(x, y, x + w - 1, y + h - 1, c); s.rect(x, y, x + w - 1, y, [min(255, v + 20) for v in c]); s.px(x + 1, y, PAPER[4])
        s.boards(16, 0, 31, 31, ELM, (8, 8), "y", (5, 4)); s.rect(16, 0, 16, 31, ELM[6]); s.rect(31, 0, 31, 31, DATE[2]); s.rect(19, 10, 28, 27, ELM[2]); s.boards(20, 11, 28, 27, ELM, (5, 4), "y", (4, 5)); s.hang(lambda t: (t.disc(23.8, 18, 2.8, BRASS[4]), t.disc(23.8, 18, 1.5, DATE[1])))
    else:
        s.boards(0, 0, 31, 31, ELM, (8, 8, 8, 8), "x", (5, 4, 4, 5)); s.rect(0, 0, 31, 0, ELM[7]); s.rect(0, 7, 31, 7, DATE[1]); s.rect(0, 15, 31, 15, DATE[1]); s.rect(0, 16, 31, 16, ELM[6]); s.rect(0, 31, 31, 31, DATE[2])
    return s


for p in ("top", "base", "front", "sides"): save("lectern_" + p, lectern(p))


def hopper(part):
    s = Art(seed=171); y, x = np.mgrid[0:32, 0:32]; q = np.maximum(abs(x - 15.5), abs(y - 15.5)); full = np.ones((32, 32), bool)
    if part == "outside":
        s.facets(full, IRON, 4, 28, (5, 11)); s.rect(0, 0, 31, 0, IRON[7]); s.rect(0, 9, 31, 9, IRON[2]); s.rect(0, 10, 31, 10, IRON[6]); s.rect(0, 11, 31, 11, IRON[1])
        for a in (3, 11, 19, 27): s.nail(a, 4, t=5)
        s.rect(8, 12, 8, 23, IRON[6]); s.rect(23, 12, 23, 23, IRON[2]); s.rect(8, 23, 23, 23, IRON[2]); s.rect(12, 24, 12, 31, IRON[6]); s.rect(19, 24, 19, 31, IRON[2]); s.rect(12, 30, 19, 30, IRON[6])
    elif part == "top":
        m = q > 11.4; s.facets(m, IRON, 5, 20, (3, 7)); s.fill(m & (q > 14.6), IRON[4]); s.rect(0, 0, 31, 0, IRON[7]); s.fill(m & (q < 12.6), IRON[2]); [s.nail(a, b, t=5) for a, b in ((1, 1), (29, 1), (1, 29), (29, 29))]
    else:
        s.facets(full, IRON, 2, 24, (5, 11)); s.fill(q < 6, IRON[1]); s.fill(q < 4, VOID[0])
    return s


for p in ("outside", "top", "inside"): save("hopper_" + p, hopper(p))


# ------------------------------------------------------------------ 发射器、投掷器：条石匣子，正面一只兽首

def casket(seed):
    s = Art(seed=seed); s.slab(0, 0, 31, 31, STONE, 4, 22, 14)
    for a in (0, 31): s.rect(0, a, 31, a, STONE[2 if a else 6]); s.rect(a, 0, a, 31, STONE[3 if a else 5])
    for a, b, c in ((2, 2, 29), (2, 29, 29)): s.rect(a, b, c, b, STONE[2 if b < 9 else 6]); s.rect(b, a, b, c, STONE[2 if b < 9 else 6])
    return s


def beast(s, wide):
    y, x = np.mgrid[0:32, 0:32]
    def head(t):
        for a in range(-144, 145, 36):                                                                             # 一圈卷鬃
            p, q = 15.5 + 11 * np.sin(np.radians(a)), 14.5 - 10.4 * np.cos(np.radians(a)); m = np.hypot(x - p, y - q); t.fill(m < 4.3, STONE[3]); t.fill(m < 3.5, STONE[4]); t.fill((m < 3.5) & (x + y < p + q - 1.5), STONE[5]); t.fill(m < 1., STONE[2])
        t.poly([(8, 9), (12, 6), (19, 6), (23, 9), (24, 17), (22, 26), (9, 26), (7, 17)], STONE[5])
        t.poly([(8, 10), (12, 6), (14, 6), (11, 11), (9, 17)], STONE[6]); t.poly([(23, 11), (24, 17), (22, 25), (21, 17)], STONE[3])
    s.hang(head, 1, 2)
    for a in (0, 1):                                                                                               # 粗眉压着深窝眼
        X = (lambda v: v) if a == 0 else (lambda v: 31 - v)
        for u, v, c in [(8, 11, 7), (9, 10, 7), (10, 10, 7), (11, 11, 7), (12, 12, 7), (13, 12, 6), (8, 12, 2), (9, 11, 2), (10, 11, 2), (11, 12, 2), (12, 13, 2)]: s.px(X(u), v, STONE[c])
        for u, v in ((9, 12), (10, 12), (9, 13), (10, 13), (11, 13), (10, 14), (11, 14)): s.px(X(u), v, VOID[1])
        s.px(X(9), 14, STONE[5]); s.px(X(10), 15, STONE[5]); s.px(X(11), 15, STONE[5])
    s.rect(14, 8, 17, 13, STONE[6]); s.rect(17, 8, 17, 13, STONE[4]); s.rect(12, 14, 19, 17, STONE[6]); s.rect(12, 14, 19, 14, STONE[7]); s.rect(12, 18, 19, 18, STONE[2]); s.rect(13, 16, 14, 17, VOID[1]); s.rect(17, 16, 18, 17, VOID[1])
    if wide: s.rect(9, 19, 22, 26, STONE[3]); s.rect(10, 20, 21, 25, VOID[0]); s.rect(9, 26, 22, 27, STONE[5]); s.rect(9, 27, 22, 27, STONE[3]); teeth = (11, 20)                                                        # 投掷器：扁口
    else: s.disc(15.5, 23, 5.2, STONE[3]); s.disc(15.5, 23, 4.2, VOID[0]); s.rect(13, 28, 18, 28, STONE[5]); teeth = (12, 19)                                                                                      # 发射器：圆口
    for k in teeth: s.rect(k, 19, k, 21, STONE[7]); s.px(k, 22, STONE[5])
    for u in (8, 18): s.ease(u, 10, u + 5, 15, 224, .12)                                                          # 眼窝浅一点，斜看不散
    s.ease(3, 3, 28, 18, 230, .6)


t = casket(181); save("dispenser_side", t); t = casket(182); save("dispenser_top", t)
t = casket(183); beast(t, False); save("dispenser_front", t); t = casket(184); beast(t, True); save("dropper_front", t)
t = casket(185); t.disc(15.5, 15.5, 7.4, STONE[6]); t.disc(15.5, 16, 6.6, STONE[2]); t.disc(15.5, 15.8, 5.4, VOID[0]); save("dispenser_front_vertical", t)
t = casket(186); t.rect(7, 10, 24, 21, STONE[6]); t.rect(8, 11, 24, 21, STONE[2]); t.rect(9, 12, 22, 19, VOID[0]); save("dropper_front_vertical", t)


def build():
    for path, (art, how) in DRAWN.items(): art.save(paths.file("blocks", path), **how)
    for path, note in MOVING.items():
        for tail in ("", "_n", "_s"): paths.file("blocks", path + tail).with_suffix(".png.mcmeta").write_text(json.dumps(note) + "\n")
