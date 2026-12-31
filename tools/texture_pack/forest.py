"""橡（含深色橡）、白桦、云杉、枫。叶形一律圆头。枫叶按五种颜色各出一套，对应古迹的五种枫叶方块。"""
from functools import partial
from math import cos, pi, sin
from random import Random

import numpy as np
from PIL import Image

from . import leaf
from .bark import pine_bark, trunk
from .leaf import Sheet, cap, pal, tree

three = partial(leaf.three, n=5, roll=5); D = pi / 2
# ---------------------------------------------------------------- 橡：圆裂叶三四片一簇，偶尔两颗橡子。深色橡叶子更大更暗
OAK = pal("1f3018 2f4720 44632b 5a7f38 749b4b 90b362 aecb82", "2a1c10 5a4024 7d5d38", dim=dict(q="p", o="q", k="p"), p="5b3a1a", q="a8702f", o="d3a052", k="74502a")
DOAK = pal("17271a 213a23 2f522e 41693a 578449 719c5d 93b57c", "1d140d 43301e 604a31", dim=dict(q="p", o="q", k="p"), p="4a2f16", q="8a5c2a", o="b48848", k="5d4022")
ACORN = [".kk.", "kkkk", "oqqp", ".qp."]
def oak(name, P, L, W, arms):
    leaf = lambda s, x, y, a, lv, k=1.: s.lobed(x, y, a, L * k, W * k, lv, n=2, cut=.1)
    s = Sheet(31, 31, True, P)
    for x, y, a in ((2, 1, .5), (15, 3, 2.4), (27, 8, 1.9), (8, 13, 2.8), (20, 16, .3), (3, 22, .2), (13, 26, 2.2), (28, 25, 2.9)): leaf(s, x, y, a, 2)
    s.twig((-3, 12), (5, 14), (13, 13), (21, 9), (28, 12)); s.twig((13, 13), (18, 21), (26, 24), (30, 30))
    for x, y, a, lv in ((23, 9, -.7, 3), (26, 12, .7, 3), (4, 14, 2.1, 3), (24, 23, -.2, 3), (19, 22, 1.9, 3)): leaf(s, x, y, a, lv)
    s.close(5); three(f"{name}_leaves", s, [lambda s: [leaf(s, 13, 13, -2.3, 4), leaf(s, 14, 13, -.8, 4), leaf(s, 13, 14, 1.9, 4), s.glyph(14, 13, ACORN)], lambda s: [leaf(s, 9, 14, -.9, 4), leaf(s, 16, 19, 2.7, 4), leaf(s, 16, 12, .5, 4)], lambda s: [leaf(s, 19, 11, -2.6, 4), leaf(s, 17, 18, 2.4, 4), leaf(s, 15, 14, .3, 4)]], lambda s, x, y, a: leaf(s, x, y, a, 3, .8))
    for k in range(3):
        s = Sheet(64, 64, False, P)
        for w, (a, n) in enumerate(arms[k]):
            c, d = cos(a), sin(a); x, y = 32 + n * c, 32 + n * d; s.twig((32, 32), (32 + n * .5 * c, 31 + n * .5 * d), (x, y), thick=2)
            for t, o, lv in ((-9, 1.2 if w % 2 else -1.2, 3), (-3, 1.3, 3), (-3, -1.2, 4), (-2, .05, 4)): leaf(s, x + t * c, y + t * d, a + o, lv, .92)
            if w % 3 == k: s.glyph(round(x) - 2, round(y), ACORN)
        s.save(tree(f"{name}_leaves_bush_{k}"))


# ---------------------------------------------------------------- 白桦：细枝软软垂下，小圆叶左右互生，很透
BIR = pal("2b3c1e 3b5226 4e6a30 648140 7c9852 98b06c b5c78c", "4a4a26 63592f 8a7a48")
def string(s, f, y0, y1, lv, step=5, size=5.8, first=0, twig="u"):
    s.twig(*[(f(y), y) for y in range(y0, y1)]) if twig == "u" else s.lay([(f(y), y, twig) for y in range(y0, y1)], 0)
    for i, y in enumerate(range(y0, y1 - 2, step)): side = 1 if (i * 3 + first) % 5 < 3 and i % 2 or (i + first) % 4 == 0 else -1; s.oval(f(y) + side * .6, y + i % 2, D - side * (.5 + .3 * (i % 3 == 1)), size, size * .72, lv + (i % 3 == 0 and lv > 3), e=2.1)
def birch():
    s = Sheet(31, 31, True, BIR); f = lambda x, b=1.3: lambda y: x + b * sin(2 * pi * y / 31 + x)
    for x, y in ((5, 3), (16, 0), (27, 2)): string(s, f(x), y, y + 30, 2, step=5, first=x, twig="2")
    for x, y, n in ((0, 1, 22), (11, 6, 24), (21, 3, 21)): string(s, f(x), y, y + n, 4, step=5, first=x)
    B = lambda *q: lambda s: [s.oval(x, y, a, 5.8, 4.2, lv, e=2.2) for x, y, a, lv in q]
    three("birch_leaves", s, [B((8, 10, .9, 5), (17, 13, 2.2, 5), (13, 20, 1.0, 5)), B((15, 9, .8, 5), (9, 18, 2.2, 5), (20, 20, 2.0, 4)), B((19, 9, 2.1, 5), (12, 14, .9, 5), (8, 21, 1.2, 4))], lambda s, x, y, a: s.oval(x, y, a, 5.8, 4.2, 3, e=2.2))
    for k in range(3):
        s = Sheet(64, 64, False, BIR)
        for x0, x1, top, end in [[(27, 10, 17, 44), (30, 21, 21, 55), (33, 33, 24, 50), (36, 44, 20, 57), (38, 54, 16, 42)], [(26, 12, 18, 52), (30, 24, 22, 45), (34, 38, 21, 57), (39, 52, 17, 47)], [(27, 9, 16, 48), (31, 27, 23, 57), (35, 42, 21, 46), (38, 54, 18, 53)]][k]:
            g = lambda y: x0 + (x1 - x0) * min(1, max(0, y - top) / 13) ** .7; string(s, g, top, end, 4, step=6, size=6.4, first=x0); s.oval(g(end), end - 4, D, 6.2, 4.6, 5, e=2.2)
        s.save(tree(f"birch_leaves_bush_{k}"))


# ---------------------------------------------------------------- 云杉：游戏里当松树用。圆扇形的松针一团压一团，枝平着伸
SPR = pal("1b2a1b 253a24 33502f 45683d 5b7f4e 779866 9bb487", "1c120c 45301f 65492f")
def spruce():
    s = Sheet(31, 31, True, SPR); up = -D
    for x, y, a in ((3, 5, up - .5), (13, 9, up + .4), (24, 3, up - .1), (29, 14, up + .6), (7, 19, up - .3), (18, 21, up + .1), (28, 25, up - .5), (9, 30, up + .5)): s.tuft(x, y, a, 6.6, 2)
    s.twig((-2, 14), (6, 9), (14, 12), (20, 17), (29, 14)); s.twig((14, 12), (12, 20), (17, 27), (24, 30))
    for x, y, a in ((28, 9, up + .8), (3, 24, up - .9), (24, 28, up + .2), (15, 4, up - .3)): s.tuft(x, y, a, 6.6, 3)
    s.close(5); three("spruce_leaves", s, [lambda s: [s.tuft(11, 14, up - .5, 6.8, 4), s.tuft(20, 19, up + .5, 6.8, 4)], lambda s: [s.tuft(19, 12, up + .4, 6.8, 4), s.tuft(12, 21, up - .4, 6.8, 4)], lambda s: [s.tuft(15, 17, up, 7.2, 4), s.tuft(9, 11, up - .7, 6, 3)]], lambda s, x, y, a: s.tuft(x, y, up + (a - 1.2) * .5, 6, 3))
    for k in range(3):
        r = Random(90 + k); s = Sheet(64, 64, False, SPR)
        for a, n in [[(-2.9, 20), (-2.2, 13), (-1.1, 14), (-.2, 21), (.35, 15), (2.7, 14)], [(-3.05, 18), (-1.7, 12), (-.6, 18), (.1, 21), (2.85, 21), (.6, 12)], [(-2.6, 18), (-1.5, 13), (-.35, 19), (.25, 17), (2.95, 21), (2.4, 12)]][k]:
            c, d = cos(a), sin(a); x, y = 32 + n * c, 34 + n * d * .8; s.twig((32, 34), (x, y), thick=2); h = 1 if c > 0 else -1
            for t, o, lv in ((.45, -.2 * h, 3), (.8, .35 * h, 4), (1., .75 * h, 4)): s.tuft(32 + (x - 32) * t, 34 + (y - 34) * t, up + o, 7.5 if t < 1 else 7, lv)
        s.save(tree(f"spruce_leaves_bush_{k}"))


# ---------------------------------------------------------------- 枫：五裂的叶，裂片是圆头；一根枝上挂两三片，叶柄细红
MAP = dict(redleaf="521513 742019 962c20 b53b29 cb5237 dc7350 eb9c7b", vermilion="622412 87360f ab4a18 c86024 dc7b38 ea9c5a f3bf88", russet="431a13 602819 7f3a25 9a5036 b0694c c48769 d8a98e", ochreleaf="4c2510 6b3716 8f4d1f b0662c c67f43 d79c66 e7bf96", autumn="6a4312 8f5f1a b27c26 cc9738 dcb053 e8c677 f2dca2")
def maple():
    for name, ramp in MAP.items():
        P = pal(ramp, "2b1512 5c2f26 8a4a38"); s = Sheet(31, 31, True, P); leaf = lambda s, x, y, a, lv, R=5.4: s.palm(x, y, a, R, lv)
        for x, y, a in ((3, 3, 1.2), (14, 0, 2.2), (25, 5, .6), (8, 12, 2.6), (29, 15, 1.9), (18, 11, 1.), (3, 21, .5), (13, 23, 1.7), (23, 25, 2.5)): leaf(s, x, y, a, 2)
        s.twig((-3, 10), (5, 8), (13, 13), (22, 9), (28, 10)); s.twig((13, 13), (18, 20), (25, 21), (29, 28))
        for x, y, a in ((26, 9, .4, ), (3, 14, 2.3), (27, 21, 1.3), (8, 27, 1.9), (16, 4, 1.1)): leaf(s, x, y, a, 3)
        s.close(6)
        three(f"{name}_leaves", s, [lambda s: [leaf(s, 11, 14, 1.9, 4), leaf(s, 20, 18, .9, 4)], lambda s: [leaf(s, 19, 12, 1.1, 4), leaf(s, 12, 20, 2.1, 4)], lambda s: [leaf(s, 10, 12, 2.4, 4), leaf(s, 18, 19, 1.4, 4)]], lambda s, x, y, a: leaf(s, x, y, a, 3))
        for k in range(3):
            s = Sheet(64, 64, False, P)
            for w, (a, n) in enumerate([[(-2.8, 20), (-1.8, 19), (-.8, 20), (.15, 21), (1.2, 17), (2.4, 19)], [(-3.1, 21), (-2.1, 18), (-1.1, 19), (-.2, 21), (.8, 18), (2.1, 18)], [(-2.5, 20), (-1.4, 18), (-.5, 21), (.5, 19), (1.6, 17), (2.8, 21)]][k]):
                c, d = cos(a), sin(a); x, y = 32 + n * c, 32 + n * d; s.twig((32, 32), (32 + n * .5 * c, 31 + n * .5 * d), (x, y), thick=2); leaf(s, x - 9 * c - 5 * d, y - 9 * d + 5 * c, a + .9, 3); leaf(s, x, y, a + (w % 3 - 1) * .3, 4, 6.)
            s.save(tree(f"{name}_leaves_bush_{k}"))


# ---------------------------------------------------------------- 树皮：橡、深色橡、云杉的裂纹沿用上一批，颜色照原版的深浅重配；白桦重画
def recolor(art, name, ramp, first=None):
    """按明暗画稿里用到的几档，从 ramp 里均匀取色。第二张的外圈沿用第一张，拼起来接得上。"""
    a = np.pad(np.array(art), ((0, 1), (0, 1)), mode="wrap")
    if first is not None: rim = np.ones_like(a, bool); rim[2:-2, 2:-2] = False; a[rim] = first[rim]
    used = sorted(set(a.flat)); c = [bytes.fromhex(q) for q in ramp.split()]; im = np.full((32, 32, 4), 255, np.uint8)
    for i, k in enumerate(used): im[a == k, :3] = tuple(c[round(i * (len(c) - 1) / max(1, len(used) - 1))])
    Image.fromarray(im).save(tree(name)); return a
def white(k):
    """白桦皮：干净的暖白，横向浅皮纹，黑色的横疤两头收圆，几道短皮孔。"""
    r, same, g = Random(200 + k), Random(200), np.full((31, 31), 4); C = {1: "2a2622", 2: "57504a", 3: "c3bcb0", 4: "e2ddd2", 5: "f1ede4"}
    for y in range(0, 31, 2):
        q = same if y in (0, 30) else r
        for _ in range(2): x, n, t = q.randrange(31), q.randint(5, 13), q.choice((3, 5, 5)); g[y, [(x + i) % 31 for i in range(n)]] = t
    for x, y, n in [[(4, 5, 9), (19, 13, 10), (8, 23, 7)], [(16, 4, 10), (3, 14, 8), (18, 24, 9)]][k]:
        for j, (o, m, t) in enumerate(((1, n - 2, 2), (0, n, 1), (2, n - 3, 1), (3, n - 6, 2))): g[(y + j) % 31, [(x + o + i) % 31 for i in range(max(1, m))]] = t
    for _ in range(5): x, y, n = r.randint(2, 25), r.randint(2, 28), r.randint(2, 4); g[y, x:x + n] = 2
    g[[0], :] = white.g[[0], :] if k else g[[0], :]; g[:, 0] = white.g[:, 0] if k else g[:, 0]
    if not k: white.g = g.copy()
    g = np.pad(g, ((0, 1), (0, 1)), mode="wrap"); im = np.zeros((32, 32, 4), np.uint8); im[..., 3] = 255
    for t, c in C.items(): im[g == t, :3] = tuple(bytes.fromhex(c))
    Image.fromarray(im).save(tree(f"birch_log_{k}"))
def barks():
    art = dict(oak=lambda k: trunk(k, False), dark_oak=lambda k: trunk(k, True), spruce=pine_bark)
    for n, ramp in dict(oak="33261a 473522 5f472c 785a37 907046 a68658", dark_oak="19120c 261c13 35281a 463523 594630 6c593f", spruce="1a100a 281a10 382616 48331f 5a432b 6d553a").items():
        first = recolor(art[n](0), f"{n}_log_0", ramp); recolor(art[n](1), f"{n}_log_1", ramp, first)
    for k in range(2): white(k)
    cap(tree("oak_log_top"), "4b3723", "684d30", "cfab6a", "b89152", "98753d", "8d6a35", "79582b", wob=3)
    cap(tree("dark_oak_log_top"), "281d14", "3a2b1d", "7d5230", "613c22", "4b2c18", "452812", "361e0d", wob=4)
    cap(tree("spruce_log_top"), "2e1f14", "43301f", "ad8553", "8f693c", "72512c", "694927", "563a1e", wob=5)
    cap(tree("birch_log_top"), "e2ddd2", "b4ada0", "e3d29d", "d3be83", "b7a066", "ab9359", "957d48", wob=3)


def build():
    oak("oak", OAK, 10, 7.6, [[(-2.8, 20), (-1.7, 18), (-.7, 20), (.2, 21), (1.3, 16), (2.4, 19)], [(-3.1, 20), (-2.1, 19), (-1.1, 17), (-.2, 21), (.9, 18), (2.1, 18)], [(-2.5, 20), (-1.4, 17), (-.5, 20), (.5, 20), (1.6, 16), (2.8, 21)]])
    oak("dark_oak", DOAK, 11.5, 8.8, [[(-2.7, 18), (-1.5, 17), (-.4, 19), (.7, 18), (2.2, 18)], [(-3.0, 19), (-1.9, 17), (-.8, 18), (.3, 19), (1.7, 16)], [(-2.4, 18), (-1.1, 18), (.1, 19), (1.2, 17), (2.8, 19)]])
    for f in (birch, spruce, maple, barks): f()
