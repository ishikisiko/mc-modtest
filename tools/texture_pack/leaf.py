"""画叶子用的底子：一张字符画布。数字 1–7 是叶色由暗到亮，字母是枝、花、果。叶片按真实叶形一片片画，压住的地方落影。"""
from math import cos, hypot, pi, sin
import numpy as np
from PIL import Image
from . import paths


def tree(name): return paths.file("trees", name)


class Sheet:
    def __init__(s, w, h, wrap, pal, edge=1): s.g = np.full((h, w), ".", "<U1"); s.w, s.h, s.wrap, s.pal, s.edge = w, h, wrap, pal, edge
    def copy(s): t = Sheet(s.w, s.h, s.wrap, s.pal, s.edge); t.g = s.g.copy(); return t
    def at(s, x, y): return (x % s.w, y % s.h) if s.wrap else (x, y) if s.edge <= x < s.w - s.edge and s.edge <= y < s.h - s.edge else None
    def dark(s, c, n=2): return str(max(1, int(c) - n)) if c.isdigit() else {"v": "u", "u": "t"}.get(c, s.pal.get("dim", {}).get(c, c))
    def lay(s, px, shade=1):
        """px 是 [(x, y, 字符)]。先给右下的邻点落影，再落色。"""
        px = [(round(x), round(y), c) for x, y, c in px]; own = {(x, y) for x, y, _ in px}
        for q in {(x + i, y + j) for x, y in own for i, j in ((0, 1), (1, 1))[:2 if shade else 0]} - own:
            k = s.at(*q)
            if k and s.g[k[1], k[0]] != ".": s.g[k[1], k[0]] = s.dark(s.g[k[1], k[0]], shade)
        for x, y, c in px:
            k = s.at(x, y)
            if k: s.g[k[1], k[0]] = c
    def blade(s, x, y, a, L, W, lv, rib=True, belly=.42, shade=2, tip=.6):
        """一片叶：(x, y) 叶柄，a 朝向（向下为 pi/2），L 长，W 宽，lv 明暗。迎光的半片亮一档，背光的半片暗一档，中脉最亮。"""
        c, d, px = cos(a), sin(a), []; R = int(L + W) + 2
        for j in range(-R, R + 1):
            for i in range(-R, R + 1):
                u, v = (i * c + j * d) / L, -i * d + j * c
                if not -.02 <= u <= 1.02: continue
                half = W / 2 * ((max(0, u) / belly) ** .7 if u < belly else (max(0, 1 - ((u - belly) / (1 - belly)) ** 1.6)) ** tip)
                if abs(v) > max(half, .52): continue
                lit = (-d * v) * -.5 + (c * v) * -.85 > 0; t = lv + (1 if lit else -1 if W > 2.4 else 0)
                if rib and W >= 3 and abs(v) < .52 and .08 < u < .82: t = lv + 2
                if u < .1: t = lv - 1
                px.append((round(x) + i, round(y) + j, str(max(1, min(7, t)))))
        s.lay(px, shade)
    def oval(s, x, y, a, L, W, lv, shade=1, rib=False, e=2.4, flat=False):
        """一片圆钝的叶：两头都是圆的，没有尖。上沿亮一档，下沿暗一档，中间一个平色；大叶子可以压一道暗中脉。"""
        c, d, px = cos(a), sin(a), []; R = int(L + W) + 2; cx, cy = x + c * L / 2, y + d * L / 2; X, Y = round(cx), round(cy)
        for j in range(-R, R + 1):
            for i in range(-R, R + 1):
                p, q = X + i - cx, Y + j - cy; u, v = (p * c + q * d) / (L / 2), (q * c - p * d) / (W / 2)
                if abs(u) ** e + abs(v) ** e > 1: continue
                n = (u * c - v * d) * -.45 + (u * d + v * c) * -.9; t = lv if flat else lv + (n > .5) - (n < -.55)
                if rib and abs(v) * W / 2 < .55 and u < .45: t = lv - 1
                px.append((X + i, Y + j, str(max(1, min(7, t)))))
        s.lay(px, shade)
    def lobed(s, x, y, a, L, W, lv, n=3, cut=.2, shade=1):
        """圆裂的叶（橡树）：每边 n 个圆鼓的裂片，凹口很浅，叶尖也是圆的；中脉压暗一档。"""
        c, d, px = cos(a), sin(a), []; R = int(L + W) + 2; cx, cy = x + c * L / 2, y + d * L / 2; X, Y = round(cx), round(cy)
        for j in range(-R, R + 1):
            for i in range(-R, R + 1):
                p, q = X + i - cx, Y + j - cy; u, v = (p * c + q * d) / (L / 2), q * c - p * d
                if abs(u) > 1: continue
                half = W / 2 * (1 - abs(u) ** 2.6) ** .42 * (1 - cut + cut * cos(2 * pi * n * (u + 1) / 2 + pi)) * (.86 + .14 * min(1, u + 1))
                if abs(v) > half: continue
                t = lv + (1 if -d * v * -.45 + c * v * -.9 > W * .16 else -1 if -d * v * -.45 + c * v * -.9 < -W * .2 else 0)
                if abs(v) < .55 and u < .55: t = lv - 1
                px.append((X + i, Y + j, str(max(1, min(7, t)))))
        s.lay(px, shade)
    def palm(s, x, y, a, R, lv, shade=1):
        """一片枫叶：五个圆鼓的裂片连在宽叶身上，裂片之间只有浅浅的凹口；(x, y) 是叶心，a 是叶尖朝向；中脉压暗一档。"""
        px, lobes = [], [(0, 0, .56)] + [(k * cos(a + o), k * sin(a + o), q) for o, k, q in ((0, .66, .36), (1.08, .62, .35), (-1.08, .62, .35), (2.15, .50, .30), (-2.15, .50, .30))]; X, Y = round(x), round(y); n = int(R) + 2
        for j in range(-n, n + 1):
            for i in range(-n, n + 1):
                u, v = (X + i - x) / R, (Y + j - y) / R
                if not any(hypot(u - p, v - q) < r for p, q, r in lobes): continue
                m = u * -.45 + v * -.9; f, g = u * cos(a) + v * sin(a), v * cos(a) - u * sin(a); t = lv + (m > .34) - (m < -.40)
                if abs(g) * R < .55 and -.75 < f < .6: t = lv - 1
                px.append((X + i, Y + j, str(max(1, min(7, t)))))
        s.lay(px, shade)
    def tuft(s, x, y, a, R, lv, spread=1.25, shade=1):
        """一团松针：照画松的办法画成圆扇，针是扇里一明一暗的细条，外沿齐成圆弧，不出刺。"""
        px = []
        for j in range(-int(R) - 1, int(R) + 2):
            for i in range(-int(R) - 1, int(R) + 2):
                r = (i * i + j * j) ** .5; o = (np.arctan2(j, i) - a + pi) % (2 * pi) - pi
                if r > R + .2 or r > 1.5 and abs(o) > spread: continue
                t = lv + (int((o + 3) / .36) % 2 if r > 2 else -1) + (r > R * .62) * (-sin(a + o) > .1) - (r < R * .4)
                px.append((round(x) + i, round(y) + j, str(max(1, min(7, t)))))
        s.lay(px, shade)
    def close(s, n=4, c="1"):
        """碎洞补掉：不到 n 个像素的空洞填成最暗的叶色，留下的空处才看得出是空。"""
        seen = set()
        for y, x in zip(*np.nonzero(s.g == ".")):
            if (x, y) in seen: continue
            seen.add((x, y)); q = [(x, y)]
            for a, b in q:
                for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    k = s.at(a + i, b + j)
                    if k and k not in seen and s.g[k[1], k[0]] == ".": seen.add(k); q.append(k)
            if len(q) < n:
                for a, b in q: s.g[b, a] = c
    def twig(s, *pts, thick=1, shade=0):
        px = {}
        for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
            n = max(abs(x1 - x0), abs(y1 - y0), 1); n = int(np.ceil(n))
            for i in range(n + 1):
                x, y = round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n); steep = abs(y1 - y0) > abs(x1 - x0); px.setdefault((x, y), "u"); o = (x + 1, y) if steep else (x, y + 1)
                if thick > 1: px[o] = "t"
                if thick > 2: px[(x - 1, y) if steep else (x, y - 1)] = "v"
        s.lay([(*k, c) for k, c in px.items()], shade)
    def glyph(s, x, y, rows, tone=None, flip=False, shade=2): s.lay([(x + i, y + j, (tone or {}).get(c, c)) for j, r in enumerate(rows) for i, c in enumerate(r[::-1] if flip else r) if c != "."], shade)
    def save(s, path):
        g = np.pad(s.g, ((0, 1), (0, 1)), mode="wrap") if s.wrap else s.g; im = np.zeros((*g.shape, 4), np.uint8)
        for k, c in s.pal.items():
            if len(k) == 1: im[g == k] = (*bytes.fromhex(c), 255)
        miss = set(np.unique(g)) - {"."} - set(s.pal); assert not miss, (path.name, miss); Image.fromarray(im).save(path)


def pal(ramp, twig, dim=None, **more): return {**{str(i + 1): c for i, c in enumerate(ramp.split())}, **dict(zip("tuv", twig.split())), **more, "dim": dim or {}}


def cap(path, bark, edge, sap, wood, ring, heart, core, *, inner=8.6, rings=(3.4, 6.2, 8.6, 10.9), wob=3):
    """断面：薄薄一圈皮，一圈边材，里面是这种木头自己的颜色。"""
    yy, xx = np.mgrid[:32, :32] - 15.5; q = (abs(xx) ** 6 + abs(yy) ** 6) ** (1 / 6); d = q + .5 * np.sin(np.arctan2(yy, xx) * wob + 1); im = np.zeros((32, 32, 4), np.uint8); im[..., 3] = 255
    def put(m, c): im[m, :3] = tuple(bytes.fromhex(c))
    put(q > 0, wood); put((d > inner + 2) & (q < 13), sap); [put((d > a) & (d < a + 1.05), ring) for a in rings]; put(d < 2.4, heart); put(d < 1.1, core); put(q > 13, edge); put(q > 14.2, bark); put((q > 14.2) & (((xx + yy * 2) // 5) % 4 == 0), edge); Image.fromarray(im).save(path)


def seam(s):
    """接缝两侧的差和格内相邻行列的差之比，取横竖里大的；另看缝边那几行的明暗偏离。越小越看不出格子。"""
    lum = {k: (.2126 * int(c[:2], 16) + .7152 * int(c[2:4], 16) + .0722 * int(c[4:], 16)) for k, c in s.pal.items() if len(k) == 1}; L = np.vectorize(lambda c: lum.get(c, 0.))(s.g); out = []
    for ax in (0, 1): d = abs(np.roll(L, -1, ax) - L).mean(1 - ax); m = L.mean(1 - ax); out += [d[-1] / d.mean() / 1.35, abs(m[[0, -1, 1]].mean() - m.mean()) / m.std() / 1.7]
    return max(out)


def bridge(s, leaf, n=2):
    """在接缝上补一两片叶子，挑最能把缝遮住的位置。"""
    for _ in range(n):
        old, best = seam(s), None
        if old < .9: return
        for v in range(0, 31, 2):
            for w in (26, 28, 30):
                for x, y in ((w, v), (v, w)):
                    for a in (.2, .9, 1.6, 2.4):
                        t = s.copy(); leaf(t, x, y, a); q = seam(t)
                        if q < old - .02 and (best is None or q < best[0]): best = (q, x, y, a)
        if best: leaf(s, *best[1:])


def moved(s, i, j): t = s.copy(); t.g = np.roll(s.g, (i, j), (0, 1)); return t
def three(name, base, extra, leaf=None, n=2, roll=0):
    """三张变体共用底图，只在格子中间换几片，外圈一样，拼起来接得上。"""
    if leaf: bridge(base, leaf, n)
    def whole(i, j): t = moved(base, i, j); extra[0](t); return seam(t)
    if roll and whole(0, 0) > .9:                                          # 缝正好落在太密或太空的一行上：底图整张挪几个像素
        k = min(((i, j) for i in range(-roll, roll + 1) for j in range(-roll, roll + 1)), key=lambda q: (max(.85, whole(*q)), abs(q[0]) + abs(q[1]))); base = moved(base, *k)
    for k, f in enumerate(extra): s = base.copy(); f(s); s.save(tree(f"{name}_{k}"))

