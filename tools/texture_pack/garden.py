"""柳（红树）、杜鹃、金合欢、榕（丛林木）、竹。叶片一律圆头，枝头收成一团，不让单片叶戳出去。"""
from functools import partial
from math import cos, pi, sin
from random import Random

import numpy as np
from PIL import Image

from . import bark, ink
from .ink import polygon
from .leaf import Sheet, cap, pal, three, tree

export = partial(ink.export, group="trees")
D = pi / 2


# ---------------------------------------------------------------- 柳：一条条细枝垂下来，小叶圆头，左右互生，顺着枝往下贴
WIL = pal("2f4a1e 446227 5a7a30 74953c 8fae4b abc463 c6d889", "33260f 6a5526 7d7a34")
def wand(s, f, y0, y1, lv, step=5, L=9, W=2.7, first=0, spread=.3, twig="v"):
    s.lay([(f(y), y, twig) for y in range(y0, y1)], 0)
    for i, y in enumerate(range(y0, y1 - 4, step)): side = 1 if (i + first) % 2 else -1; s.oval(f(y) + side, y, D - side * spread, L, W, lv + (i % 3 == 0 and lv > 3), e=2.8)
def willow():
    s = Sheet(31, 31, True, WIL); f = lambda x, b=1.2: lambda y: x + b * sin(2 * pi * y / 31 + x)
    for x, y in ((5, 2), (15, 4), (26, 0)): wand(s, f(x), y, y + 35, 2, step=31 / 5 and 6, first=x, twig="2")
    for x, y in ((0, 1), (10, 4), (21, 2)): wand(s, f(x), y, y + 34, 4, step=5, first=x)
    B = lambda *q: lambda s: [s.oval(x, y, D - d * .75, 9, 2.8, lv, e=2.8) for x, y, d, lv in q]
    three("mangrove_leaves", s, [B((12, 9, -.4, 5), (17, 15, .4, 5)), B((9, 14, .4, 5), (22, 11, -.4, 5)), B((15, 11, .4, 5), (13, 18, -.4, 5))], lambda s, x, y, a: s.oval(x, y, D + (a - 1.2) * .3, 9, 2.8, 3, e=2.8))
    for k in range(3):                                                     # 伸出去的几条长枝，条与条之间空着，末梢一片叶朝下收圆
        s = Sheet(64, 64, False, WIL)
        for x0, x1, top, end in [[(26, 11, 14, 50), (29, 20, 20, 59), (33, 34, 24, 54), (36, 45, 18, 60), (38, 54, 13, 47)], [(25, 9, 16, 56), (30, 23, 22, 49), (34, 40, 20, 60), (39, 53, 15, 53)], [(26, 13, 13, 60), (30, 27, 22, 55), (35, 43, 20, 48), (38, 55, 14, 57)]][k]:
            g = lambda y: x0 + (x1 - x0) * min(1, max(0, y - top) / 14) ** .7; wand(s, g, top, end - 3, 4, step=5, L=9, W=2.8, first=x0, spread=.36, twig="u"); s.oval(g(end), end - 7, D, 7, 2.8, 5, e=2.8)
        s.save(tree(f"mangrove_leaves_bush_{k}"))


# ---------------------------------------------------------------- 杜鹃：叶子五六片一轮，中脉清楚；花两三朵一簇，大红偏粉，上瓣有斑
AZA = pal("1f3320 2b4a2b 3a5e34 4b753c 648f4a 82ab5c a9c97c", "291a16 5a3c2e 7d5a44", dim=dict(e="d", d="c", c="b", b="a", y="d", s="a"), a="6d0f2c", b="a51f3f", c="cf3d59", d="e8687a", e="f79a9e", f="fdc9c4", s="8c1734", y="ffe3b0")
TRUMP = ["...eee.....", "..eeesd.ee.", ".eeesddeeed", ".eesdsdeedd", "..ddcbcddd.", ".eedcycddd.", "eeeddcdcddc", "eeddd.ddddc", ".ddd..dddc.", "..d....cc.."]
BACKF = ["..ee..dd.", ".eeeedddd", "eeeeddddc", "eedddddcc", ".ddddccc.", "..dcccb..", "...cbb..."]
BUDF = [".e.", "eed", "edd", ".c."]
ROSE = [["...655.....", "..66554.55.", "..655442655", "655.4442555", "66554325554", ".5544325444", "...432.4443", ".655532.33.", "6655443....", ".54433....."],
        ["....55.....", ".55.655.66.", "6655654.655", "6555.4.5554", ".5443235543", "..443.3443.", ".5554.43...", "66554.5555.", "6544..65554", ".44....544."],
        ["..65...65..", ".6655.6655.", ".5554.65544", "..5543544..", "655.3235655", "6654324554.", ".5443.3443.", "....554....", "...66544...", "....544...."]]
def whorl(s, x, y, lv, r, n=5, size=5.6, turn=0.):
    """一轮叶：五片圆头的叶围着枝尖排开，片与片之间留一道暗缝，读起来像一朵绿花。压在后面的几轮只画影子。"""
    if lv > 2: k = int(turn * 7 + x) % 6; s.glyph(round(x) - 5, round(y) - 5, ROSE[k % 3], {str(i): str(max(1, min(7, lv + i - 5))) for i in range(2, 7)}, flip=k > 2); return
    for a in sorted(((turn + i * 2 * pi / n + r.uniform(-.08, .08)) for i in range(n)), key=lambda a: -sin(a)): s.oval(x + 1.7 * cos(a), y + 1.7 * sin(a), a, size, 4.4, lv, shade=1, flat=True)
def rhodo():
    r, s = Random(9), Sheet(31, 31, True, AZA)
    for x, y in ((1, 2), (16, 6), (8, 14), (24, 16), (0, 24), (16, 24)): whorl(s, x, y, 2, r, turn=x)
    s.twig((-2, 20), (6, 17), (13, 18), (21, 11), (29, 13), (31, 14)); s.twig((13, 18), (17, 26), (16, 33), thick=1)
    for x, y in ((23, 1), (5, 8), (28, 25)): whorl(s, x, y, 3, r, turn=y)
    three("azalea_leaves", s, [lambda s: [whorl(s, 11, 11, 5, r, turn=.3), whorl(s, 19, 20, 3, r, turn=.9)], lambda s: [whorl(s, 19, 13, 5, r, turn=1.2), whorl(s, 11, 19, 3, r, turn=.1)], lambda s: [whorl(s, 12, 19, 5, r, turn=.7), whorl(s, 18, 11, 3, r, turn=.4)]], lambda s, x, y, a: s.oval(x, y, a, 6, 4.6, 3))
    s.glyph(24, 21, BACKF); s.glyph(-1, 3, TRUMP)
    three("flowering_azalea_leaves", s, [lambda s: [whorl(s, 14, 10, 4, r), s.glyph(12, 15, BACKF, flip=True), s.glyph(9, 9, TRUMP), s.glyph(20, 13, BUDF)], lambda s: [whorl(s, 17, 20, 4, r), s.glyph(17, 7, BACKF), s.glyph(11, 11, TRUMP, flip=True), s.glyph(8, 21, BUDF)], lambda s: [whorl(s, 12, 13, 4, r), s.glyph(16, 14, TRUMP), s.glyph(9, 19, BACKF, flip=True)]], lambda s, x, y, a: s.oval(x, y, a, 6, 4.6, 3))
    for fl in (0, 1):
        for k in range(3):
            r = Random(50 + k); s = Sheet(64, 64, False, AZA)
            for w, (a, n) in enumerate([[(-2.7, 21), (-1.7, 20), (-.6, 22), (.5, 20), (2.4, 20)], [(-3.0, 21), (-1.2, 21), (-.2, 22), (1.2, 19), (2.2, 21)], [(-2.3, 22), (-1.0, 21), (.2, 21), (1.0, 20), (2.9, 21)]][k]):
                x, y = 32 + n * cos(a), 32 + n * sin(a); s.twig((32, 32), (32 + n * .5 * cos(a), 31 + n * .5 * sin(a)), (x, y), thick=2); whorl(s, x - 7 * cos(a) + 5 * sin(a), y - 7 * sin(a) - 5 * cos(a), 3, r, size=5, turn=a + 1); whorl(s, x, y, 4, r, turn=a)
                if fl and w in ((0, 2, 3), (1, 2, 4), (0, 1, 3))[k]: s.glyph(round(x) - 8, round(y) - 4, BACKF); s.glyph(round(x) - 3, round(y) - 6, TRUMP, flip=cos(a) < 0)
            s.save(tree(f"{'flowering_' if fl else ''}azalea_leaves_bush_{k}"))
        n = "flowering_azalea" if fl else "azalea"; r = Random(60); s = Sheet(31, 31, True, AZA)          # 矮丛：顶面、侧面、中间的枝
        for x, y in ((3, 3), (13, 1), (24, 4), (8, 12), (19, 11), (29, 14), (3, 22), (14, 21), (24, 24)): whorl(s, x, y, 2 + (x + y) % 3, r, turn=x)
        if fl: [s.glyph(x, y, TRUMP, flip=x % 2) for x, y in ((2, 5), (17, 3), (11, 16), (22, 19))]
        s.save(tree(f"{n}_top")); s = Sheet(32, 32, False, AZA, 0); r = Random(61)
        for x, y in ((0, 9), (10, 11), (21, 10), (31, 9), (5, 14), (16, 15), (27, 14)): whorl(s, x, y, 2, r, turn=x)
        for x, y in ((0, 2), (8, 3), (16, 2), (24, 3), (31, 2), (4, 8), (13, 8), (21, 8), (28, 8)): whorl(s, x, y, 3 + (x % 3 == 1), r, turn=y)
        if fl: [s.glyph(x, y, TRUMP, flip=x % 2) for x, y in ((3, 3), (18, 5))]
        s.save(tree(f"{n}_side"))
    s = Sheet(32, 32, False, AZA, 0); s.twig((15, 31), (15, 24), (9, 15), (6, 9), thick=3); s.twig((16, 26), (20, 17), (25, 10), thick=3); s.twig((14, 21), (16, 13), (15, 7), thick=2); r = Random(62)
    for x, y in ((6, 10), (25, 11), (15, 7), (11, 16), (20, 17)): whorl(s, x, y, 2 + (y < 12), r, size=5, turn=x)
    s.save(tree("azalea_plant"))


# ---------------------------------------------------------------- 金合欢：羽状叶，小叶片圆圆的一对一对，点几簇金黄的绒球花
ACA = pal("29341c 3b4a26 516332 698041 859a54 a2b26c bcc78c", "2b231d 5a4a3e 7c6959", dim=dict(q="p", o="q", w="o"), p="a8650f", q="e3a322", o="ffd257", w="fff0ad")
PUFF = [".oo.", "owoq", "ooqq", ".qp."]
def plume(s, x, y, a, n, lv):
    """一枝羽叶：细叶轴，两边一对一对的圆小叶，尖上再收一片，整枝是一条圆边的带子。"""
    c, d = cos(a), sin(a)
    for i in range(n):
        X, Y = x + (2 + i * 4) * c, y + (2 + i * 4) * d
        for side in (1, -1): b = a + side * 1.25; s.oval(X, Y, b, 5, 3.7, lv + (sin(b) < -.2), e=2.4, flat=True)
    s.oval(x + (n * 4 - 1.5) * c, y + (n * 4 - 1.5) * d, a, 5, 4.4, lv + 1, e=2.4, flat=True)
    s.lay([(x + i * c, y + i * d, str(max(1, lv - 1))) for i in range(n * 4 + 1)], 0)
def wattle():
    s = Sheet(31, 31, True, ACA)
    for q in ((13, 2, 1.7, 3), (6, 22, .2, 3)): plume(s, *q, 1)
    for q in ((1, 2, .6, 3), (30, 5, 2.5, 3), (4, 30, -.5, 3), (31, 25, 3.3, 3)): plume(s, *q, 2)
    s.twig((-3, 13), (6, 11), (14, 14), (23, 11), (28, 13)); s.twig((14, 14), (17, 22), (24, 25), (30, 24))
    for q in ((22, 11, -.7, 3), (5, 12, 2.2, 3), (24, 25, .6, 3)): plume(s, *q, 3)
    three("acacia_leaves", s, [lambda s: [plume(s, 14, 14, -2.3, 2, 4), plume(s, 17, 18, 2.9, 3, 4), s.glyph(15, 11, PUFF), s.glyph(18, 9, PUFF), s.glyph(18, 13, PUFF)], lambda s: [plume(s, 8, 13, -.6, 3, 4), plume(s, 16, 17, 2.2, 2, 4)], lambda s: [plume(s, 21, 13, 3.3, 3, 4), plume(s, 15, 16, 2.1, 2, 4), s.glyph(16, 15, PUFF), s.glyph(18, 18, PUFF)]], lambda s, x, y, a: plume(s, x, y, a, 1, 2))
    for k in range(3):
        s = Sheet(64, 64, False, ACA)
        for a, n in [[(-3.0, 15), (-2.2, 14), (-.9, 14), (-.15, 16), (.7, 13), (2.6, 13)], [(-2.75, 15), (-1.6, 12), (-.4, 16), (.35, 14), (2.85, 15)], [(-3.05, 16), (-1.9, 13), (-1.1, 13), (.1, 16), (2.4, 12)]][k]:
            x, y = 32 + n * cos(a), 32 + n * sin(a) * .8; s.twig((32, 32), (x, y), thick=2); [plume(s, x, y, a + o, m, q) for o, m, q in ((1.0, 2, 3), (-1.0, 2, 3), (0, 3, 4))]; (int(a * 10) % 2 or s.glyph(round(x) - 2, round(y) - 5, PUFF), int(a * 10) % 2 or s.glyph(round(x) + 1, round(y) - 3, PUFF))
        s.save(tree(f"acacia_leaves_bush_{k}"))


# ---------------------------------------------------------------- 榕：叶子又大又厚，圆头，一片占小半格，叶腋里结小红果
BAN = pal("152d1c 1f4529 2c6037 3e7b43 57954f 78ad5e 9cc67a", "24180b 543b1c 7a5829", dim=dict(q="p", o="q"), p="8a2a1c", q="c94f33", o="f0936a")
FIG = [".oq", "oqq", "qqp", ".p."]
def fig_leaf(s, x, y, a, lv, L=10): s.oval(x, y, a, min(L, 10), 7, lv, rib=lv > 2, e=2.3)
def banyan():
    s = Sheet(31, 31, True, BAN)
    for x, y, a in ((22, 1, .4), (10, 5, 2.6), (12, 20, 2.9), (27, 15, 1.3), (3, 27, 2.4)): fig_leaf(s, x, y, a, 1, 11)
    for x, y, a in ((0, 2, .6), (14, 0, 2.2), (28, 6, 2.4), (6, 10, 1.1), (20, 12, .7), (1, 19, .5), (16, 20, 2.0), (28, 22, 1.9), (9, 27, .3), (19, 29, 1.0)): fig_leaf(s, x, y, a, 2)
    s.twig((-3, 14), (6, 12), (14, 14), (22, 9), (28, 14)); s.twig((14, 14), (17, 22), (25, 27), (28, 28))
    for x, y, a, lv in ((23, 8, -.5, 3), (4, 13, 2.2, 4), (25, 26, .3, 4), (17, 23, 2.6, 3)): fig_leaf(s, x, y, a, lv)
    three("jungle_leaves", s, [lambda s: [fig_leaf(s, 14, 13, 1.0, 4), fig_leaf(s, 15, 13, 3.6, 4, 11), s.glyph(12, 11, FIG)], lambda s: [fig_leaf(s, 18, 11, 2.2, 4), fig_leaf(s, 13, 17, .4, 4, 11), s.glyph(18, 9, FIG), s.glyph(20, 11, FIG)], lambda s: [fig_leaf(s, 16, 9, 1.4, 4), fig_leaf(s, 10, 19, -.4, 4, 11)]])
    for k in range(3):
        r = Random(70 + k); s = Sheet(64, 64, False, BAN)
        for w, (a, n) in enumerate([[(-2.8, 21), (-1.8, 16), (-.8, 20), (.15, 18), (1.3, 14), (2.3, 20)], [(-3.1, 19), (-2.1, 20), (-1.2, 15), (-.3, 21), (.8, 17), (2.0, 19)], [(-2.5, 18), (-1.4, 19), (-.5, 21), (.5, 16), (1.7, 18), (2.9, 21)]][k]):
            c, d = cos(a), sin(a); x, y = 32 + n * c, 32 + n * d; s.twig((32, 32), (x, y), thick=2); h = 1 if w % 2 else -1
            for t, o, lv in ((-8, 1.0 * h, 3), (-5, -1.2 * h, 3), (-3, .6 * h, 4), (-2, -.35 * h, 4)): fig_leaf(s, x + t * c, y + t * d, a + o, lv)
            if w % 3 == k: s.glyph(round(x) - 2, round(y) - 2, FIG)
        s.save(tree(f"jungle_leaves_bush_{k}"))


# ---------------------------------------------------------------- 竹：叶子放大，圆头，三四片一组垂着；竿和叶都压在中等亮度，节上一圈浅色
BAM = pal("192d18 24401f 325427 426831 557b3d 6c8f4d 87a566", "30462a 556c36 6e8447")
def spray(s, x, y, side, k, lv, r):
    for d, L in [(.85, 9), (-.45, 10), (.42, 11), (0, 11)][k % 2:]: s.oval(x + side * d * 3, y - abs(d) * 2, D - side * d + r.uniform(-.05, .05), L, 3.1, lv + (d > .6), shade=2, e=2.6)
def bamboo():
    for kind, arms in (("large", [(45, 1, 21, 10), (38, -1, 18, 11), (31, 1, 15, 13), (27, -1, 22, 12), (25, 1, 19, 9), (22, -1, 13, 5)]), ("small", [(42, -1, 19, 9), (32, 1, 20, 11), (22, -1, 13, 8)])):
        r = Random(len(kind)); s = Sheet(64, 64, False, BAM)
        for i, (y, side, n, up) in enumerate(arms):
            p = [(32 + side * j, y - up * sin(min(1.2, j / n * 1.25) * pi / 1.7)) for j in range(0, n + 1, 2)]; s.twig(*p)
            spray(s, *p[len(p) // 2], side, i, 3, r); spray(s, *p[-1], side, i + 1, 4, r)
        if kind == "large":                                                    # 竿顶：一团叶子从尖上披下来，把竿头盖住
            for x, y, d, L, lv in ((30, 17, 1.1, 10, 3), (34, 17, -1.1, 10, 3), (30, 16, .6, 11, 4), (34, 16, -.6, 11, 4)): s.oval(x, y, D + d, L, 3.3, lv, shade=2, e=2.6)
        s.save(tree(f"bamboo_{kind}_leaves"))
    export("bamboo_stalk", bark.stalk(), "1b3018 284522 385a2b 496d35 5c8042 739454 8ea76f a8b88e 77733f", tile=False)
    s = Sheet(32, 32, False, BAM, 0); s.oval(4, 6, .55, 18, 6, 4); s.oval(4, 6, 1.35, 13, 5, 3); s.save(tree("bamboo_singleleaf"))
    export("bamboo_stage0", bark.shoot(), "2e1f16 4a3323 684a32 886546 a88560 6f9a48 a9c56c", tile=False)


# ---------------------------------------------------------------- 树皮和断面：深浅、芯色各按原版的记号来
def dash(k):
    """金合欢皮：深灰，细密的竖纹长短错开。"""
    art = Image.new("L", (31, 31), 3); r = Random(30 + k); same = Random(30); x = 0
    for i, w in enumerate((2, 3, 2, 3, 3, 2, 3, 2, 3, 3, 2, 3)):
        g = same if i in (0, 11) else r; y = g.randint(-8, 0); end = y + 31
        while y < end:
            h = g.randint(6, 13); h = end - y if end - y - h < 4 else h; t = g.choice((2, 3, 3, 3)); polygon(art, t, (x, y), (x + w - 1, y), (x + w - 1, y + h - 1), (x, y + h - 1))
            if g.random() < .5: polygon(art, t + 1, (x, y + 1), (x, y + h - 3))
            if g.random() < .4: polygon(art, 1, (x + w - 1, y + 2), (x + w - 1, y + min(h - 1, 7)))
            y += h
        x += w
    a = np.array(art)
    if k: a[[0, -1]] = dash.a[[0, -1]]; a[:, [0, -1]] = dash.a[:, [0, -1]]
    else: dash.a = a
    return Image.fromarray(a)
def barks():
    for k in range(2):
        export(f"acacia_log_{k}", dash(k), "332e2a 47413b 5a534b 6d655b 81786c")
        export(f"mangrove_log_{k}", bark.cross_bark(k), "1a130d 2a2018 3c2f22 4f3f2d 62503a 7a6549")
        a = np.array(bark.root_bark(k)); m = np.zeros((31, 31), bool); r = Random(80)
        for x, y, w, h in ((3, 5, 5, 3), (4, 8, 3, 3), (18, 17, 4, 3), (19, 20, 3, 4), (10, 25, 4, 2)): m[y:y + h, x:x + w] = True
        a = np.where(m & (a > 2), a + 6, a); export(f"jungle_log_{k}", Image.fromarray(a.astype(np.uint8)), "1a130b 291e12 3a2c1b 4b3a25 5d4a31 725d40 897352 272d14 343c1b 434d24 545f2e 67723a 7a8547")
    cap(tree("acacia_log_top"), "3a342f", "5a534b", "d98a52", "c2622f", "a34d22", "9a4520", "7f3517")
    cap(tree("mangrove_log_top"), "231a12", "42342a", "a2514a", "7c2f33", "611f26", "581a21", "451218", wob=4)
    cap(tree("jungle_log_top"), "2a1c0c", "4a3417", "d3a07c", "bd8763", "a3704f", "9a6647", "835337", wob=5)


def build():
    for f in (willow, rhodo, wattle, banyan, bamboo, barks): f()
