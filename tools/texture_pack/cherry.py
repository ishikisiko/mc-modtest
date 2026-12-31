"""樱：先有枝，花落在枝上；一朵花占三分之一格，五瓣、花心、花萼都画清楚，花与花之间留暗缝。"""
from functools import partial
from math import cos, sin
from random import Random

import numpy as np
from PIL import Image

from . import ink
from .ink import polygon
from .leaf import tree

export = partial(ink.export, group="trees")
C = {k: tuple(bytes.fromhex(v)) for k, v in dict(t="2a1620", u="472a36", v="6a4450", a="a4527a", b="c26d93", c="da8fae", d="eaa8c1", e="f3bed1", f="f8cfdd", g="fbdee8", h="feedf2", r="d5527f", s="ab3361", y="ffe2a0", G="4f5a2a", H="7b8a3a", I="a9b45a").items()}
A = ["....554....", "...55444...", ".552544244.", "55542432444", "55443c33444", ".443cyc344.", "..442c244..", ".544323443.", ".5544.4443.", "..44...33.."]
B = ["..55...54..", ".5554.5544.", ".555424544.", "..542c244..", ".553cyc344.", "55443c33444", "55424342443", ".442443243.", "...44433...", "....443...."]
TILT = ["..55.54..", ".5554544.", "554424443", "5443c3443", ".44cyc33.", "..443332.", "...332..."]
SIDE = ["...s...", "..ss3..", ".44343.", "5543443", "5454343", ".54.43.", "..4.3.."]
BUD = [".s.", ".s.", "544", "543", ".3."]
LEAF = [".....H.", "...IIH.", "..IHHG.", ".HHGG..", "GG....."]
TONE = {"front": {"5": "h", "4": "g", "3": "f", "2": "d", "c": "r", "y": "y", "s": "s"}, "mid": {"5": "f", "4": "e", "3": "d", "2": "c", "c": "s", "y": "r", "s": "s"}, "back": {"5": "c", "4": "c", "3": "b", "2": "a", "c": "a", "y": "a", "s": "a"}}
DIM = {"h": "e", "g": "e", "f": "d", "e": "c", "d": "b", "c": "a", "b": "a", "I": "H", "H": "G", "v": "t", "u": "t"}


class Sheet:
    def __init__(s, w, h, wrap): s.g = np.full((h, w), ".", "<U1"); s.w, s.h, s.wrap = w, h, wrap
    def at(s, x, y):
        if s.wrap: return x % s.w, y % s.h
        return (x, y) if 2 <= x < s.w - 2 and 2 <= y < s.h - 2 else None
    def dot(s, x, y, c):
        q = s.at(x, y)
        if q: s.g[q[1], q[0]] = c
    def flower(s, x, y, shape, tone, flip=False, shade=True):
        px = [(x + i, y + j, c) for j, row in enumerate(shape) for i, c in enumerate(row[::-1] if flip else row) if c != "."]; own = {(a, b) for a, b, _ in px}
        if shade:                                                    # 花压在后面的东西上，下沿和右下沿落一道影子，花才分得开
            for a, b, _ in px:
                for q in ((a, b + 1), (a + 1, b + 1)):
                    k = s.at(*q)
                    if k and q not in own: s.g[k[1], k[0]] = DIM.get(s.g[k[1], k[0]], s.g[k[1], k[0]])
        for a, b, c in px: s.dot(a, b, TONE[tone].get(c, c))
    def twig(s, *pts, thick=1):
        for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
            n = max(abs(x1 - x0), abs(y1 - y0), 1)
            for i in range(n + 1):
                x, y = round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n); s.dot(x, y, "u"); s.dot(x, y + 1, "t")
                if thick > 1: s.dot(x, y - 1, "v")
    def save(s, name, border=None):
        g = np.pad(s.g, ((0, 1), (0, 1)), mode="wrap") if s.wrap else s.g; im = np.zeros((*g.shape, 4), np.uint8)
        for k, c in C.items(): im[g == k] = (*c, 255)
        Image.fromarray(im).save(tree(name))


def leaves(k):
    s = Sheet(31, 31, True)
    for x, y, q, f in ((-4, 9, B, 0), (9, -4, A, 0), (12, 13, A, 1), (20, 26, B, 0), (25, 1, TILT, 1), (3, 24, TILT, 0), (-2, 18, SIDE, 0), (4, 6, TILT, 1), (23, 13, A, 1), (12, 22, B, 1), (18, -3, TILT, 0)): s.flower(x, y, q, "back", f, False)
    s.twig((-3, 25), (6, 21), (13, 22), (20, 15), (28, 12), (34, 7)); s.twig((13, 22), (18, 28), (19, 33)); s.twig((20, 15), (16, 8), (17, 3))
    for x, y, f in ((13, 5, 0), (26, 17, 1), (-1, 27, 1)): s.flower(x, y, LEAF, "mid", f)
    s.flower(24, 24, A, "mid"); s.flower(-3, 3, TILT, "mid", True)
    if k == 0: s.flower(19, 14, SIDE, "mid"); s.flower(3, 13, A, "front"); s.flower(16, 4, B, "front"); s.flower(12, 21, TILT, "front", True)
    if k == 1: s.flower(4, 8, SIDE, "mid", True); s.flower(8, 4, LEAF, "mid"); s.flower(15, 9, A, "front", True); s.flower(5, 17, B, "front"); s.flower(19, 21, BUD, "front")
    if k == 2: s.flower(18, 5, TILT, "mid"); s.flower(20, 20, LEAF, "mid", True); s.flower(8, 5, B, "front", True); s.flower(12, 17, A, "front"); s.flower(3, 18, SIDE, "front"); s.flower(23, 12, BUD, "front")
    s.flower(26, 9, TILT, "front") if k != 1 else s.flower(26, 9, TILT, "front")
    s.save(f"cherry_leaves_{k}")


def spray(k):
    """枝叶面：四五根看得清的花枝从中间伸出去，枝与枝之间空着。只插在一部分叶块上。"""
    s, r = Sheet(64, 64, False), Random(40 + k)
    arms = [[(-2.75, 25), (-1.9, 24), (-.75, 25), (.1, 27), (2.2, 25), (.95, 26)], [(-3.0, 27), (-1.2, 24), (-.35, 27), (.6, 25), (1.75, 24), (2.6, 26)], [(-2.4, 26), (-1.5, 23), (-.55, 26), (.35, 27), (1.3, 25), (2.85, 27)]][k]
    for a, n in arms:
        mid = (round(32 + n * .5 * cos(a)), round(32 + n * .5 * sin(a) - 2)); tip = (round(32 + n * cos(a)), round(32 + n * sin(a) + 3)); s.twig((32, 32), mid, tip, thick=2 if n > 25 else 1)
        side = (round(mid[0] + 7 * cos(a - .9)), round(mid[1] + 7 * sin(a - .9))); s.twig(mid, side)
        left = cos(a) < 0
        s.flower(side[0] - 5, side[1] - 5, r.choice((A, B)), "mid", left); s.flower(mid[0] - 4, mid[1] - 2, r.choice((LEAF, TILT)), "mid", left)
        s.flower(tip[0] - 3, tip[1], SIDE, "mid", left); s.flower(tip[0] - (3 if left else 8), tip[1] - 8, r.choice((A, B)), "front", left); s.flower(tip[0] + (-6 if left else 4), tip[1] - 1, BUD, "front", left)
    s.save(f"cherry_leaves_bush_{k}")


def bark(k):
    """樱木：近黑的紫褐，横向一片一片的薄皮，皮孔是细细的横纹，隔几处才有一道亮的。"""
    ramp = "1d1018 291621 341d29 412532 523040 6b4350 93636a"; art = Image.new("L", (31, 31), 3); r = Random(7 + k); same = Random(7); y = 0
    for h in (3, 2, 4, 3, 2, 3, 4, 2, 3, 3, 2):
        x = same.randint(-6, 4) if k == 0 else r.randint(-6, 4); end = x + 31
        while x < end:
            w = min(end - x, r.randint(8, 16)); w = end - x if end - x - w < 5 else w; t = r.choice((2, 3, 3, 4)); d = r.choice((0, 0, 1))
            polygon(art, t, (x, y), (x + w - 1, y + d), (x + w - 2, y + h - 1 + d), (x + 1, y + h - 1))
            if r.random() < .55: a = r.randint(1, 3); polygon(art, t + 1, (x + a, y), (x + a + r.randint(3, max(4, w - 5)), y))      # 薄皮上沿受光
            polygon(art, max(1, t - 1), (x + 2, y + h - 1), (x + w - 3, y + h - 1)); x += w
        y += h
    for x, y, w in ([(3, 4, 7), (17, 8, 9), (9, 15, 6), (22, 19, 7), (5, 23, 8), (15, 27, 6)], [(12, 3, 8), (2, 10, 7), (20, 13, 7), (8, 18, 9), (23, 24, 6), (12, 28, 5)])[k]:
        polygon(art, 1, (x, y + 1), (x + w, y + 1)); polygon(art, 5, (x, y), (x + w, y)); polygon(art, 6, (x + 1, y), (x + w - 2, y)); art.putpixel(((x + w // 3) % 31, y), 7)
    a = np.array(art)
    if k: b = bark.first; m = np.ones_like(a, bool); m[1:-1, 1:-1] = False; a[m] = b[m]
    else: bark.first = a
    export(f"cherry_log_{k}", Image.fromarray(a), ramp)


def top():
    """断面：一圈薄薄的黑皮，里面是浅粉的木头，年轮细、色差小。"""
    yy, xx = np.mgrid[:32, :32] - 15.5; q = (abs(xx) ** 6 + abs(yy) ** 6) ** (1 / 6); d = q + .5 * np.sin(np.arctan2(yy, xx) * 3 + 1); im = np.zeros((32, 32, 4), np.uint8); im[..., 3] = 255
    pal = {k: tuple(bytes.fromhex(v)) for k, v in dict(bark="2c1823", edge="4a2b38", sap="ecc3ba", wood="e4b2a9", ring="d59c95", heart="c98a86", core="b77676").items()}
    def put(m, c): im[m, :3] = pal[c]
    put(q > 0, "wood"); put((d > 10.6) & (q < 13), "sap"); [put((d > a) & (d < a + 1.05), "ring") for a in (3.4, 6.2, 8.6, 10.9)]; put(d < 2.4, "heart"); put(d < 1.1, "core"); put(q > 13, "edge"); put(q > 14.2, "bark"); put((q > 14.2) & (((xx + yy * 2) // 5) % 4 == 0), "edge")
    for x, y in ((21, 8), (22, 8), (23, 7), (24, 6), (25, 6)): im[y, x, :3] = pal["heart"]
    Image.fromarray(im).save(tree("cherry_log_top"))


def build():
    for i in range(3): leaves(i); spray(i)
    for i in range(2): bark(i)
    top()
