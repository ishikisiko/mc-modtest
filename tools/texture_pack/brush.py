"""工作方块贴图的通用画法：木板、青砖、铁、石、竹。明暗只走离散色阶，不做平滑渐变。"""
import numpy as np
from PIL import Image, ImageDraw

from .relief import write


def ramp(s):
    return [tuple(bytes.fromhex(c)) for c in s.split()]


# 每种材料除了颜色，还带高度和反光：
# z 中间色阶的高度，dz 每升一档色阶高多少；sm、ds 光滑度同理；f0 反射率（230 起是金属，255 取本色）；por 孔隙 0–64 或透光 65–255；glow 自发光
TONE, MATS = {}, []


def mat(codes, z=214, dz=6, sm=40, ds=3, f0=10, por=12, glow=0, metal=99, shine=230):
    R = ramp(codes); mid = (len(R) - 1) / 2; k = len(MATS); MATS.append(dict(sm=sm, ds=ds, f0=f0, por=por, glow=glow, metal=metal, shine=shine, mid=mid))
    for i, c in enumerate(R):
        assert c not in TONE, ("颜色重复", c); TONE[c] = (k, i, int(np.clip(z[i] if np.ndim(z) else z + dz * (i - mid), 1, 255)))
    return R


def ink(c):
    """颜色 → 颜色、不透明、材料号、色阶、高度。临时调的颜色归到最接近的材料。"""
    c = tuple(int(v) for v in c[:3])
    if c not in TONE: TONE[c] = TONE[min(TONE, key=lambda q: sum((a - b) ** 2 for a, b in zip(q, c)))]
    return (*c, 255, *TONE[c])


# 由暗到亮。暗部偏冷，亮部偏暖。
ELM = mat("2c1f18 412f22 57402d 6b4f37 7d5e42 8f6d4e 9f7d5b b08f6b")                         # 榆木，台面和箱板
DATE = mat("1c1412 2a1d18 3a2820 4a3428 5a4132 6a4f3d 7b5f4a", sm=62)                       # 枣木，框和腿
FIR = mat("4d3d29 675338 806a48 97805a ab946b bda67d cdb891 dac8a5", sm=34, por=16)          # 杉木，浅色板
CAMPHOR = mat("34211a 4c3023 65402d 7b5037 8d6042 9d714f ad835e bd9671", sm=70)              # 樟木箱
RED = mat("241210 381a16 4d231d 632d24 78392d 8b4938", dz=5, sm=104, ds=5, por=0)            # 旧朱漆
BRICK = mat("2f3536 3f4748 4e5758 5d6766 6c7674 7b8581 8b948f 9ba39c", dz=9, sm=24, por=44)  # 青砖
SEAM = mat("2c3131", z=[166], sm=10, por=60)                                                 # 砖缝
STONE = mat("363b3b 4a5050 5d6463 6e7573 7f8683 909692 a1a6a1 b1b5ae", z=218, dz=7, sm=44, por=24)      # 条石
IRON = mat("141618 1f2224 2b2f32 383d40 464c50 565d61 697176 838b8f a3aaac", z=222, dz=5, sm=104, ds=13, f0=26, por=0, metal=7)      # 黑铁；磨亮的棱边和刃口才算金属
BRASS = mat("33230f 523816 73511f 936b2d b0863e c8a058 dcbc7a", z=228, dz=5, sm=128, ds=12, f0=60, por=0, metal=5, shine=255)      # 旧铜件，只有磨亮的地方按金属反光
COPPER = mat("2e1a12 4b2a1b 6c3d26 8a5132 a56842 bb8157", z=226, dz=6, sm=116, ds=12, f0=56, por=0, metal=5, shine=255)
CLAY = mat("3a2a22 523c30 6a4e3e 80604c 93725b a5846b b5967c", dz=8, sm=16, por=52)          # 耐火泥
BAMBOO = mat("3e381f 574f2b 716839 8a8048 a1975a b6ad70 c9c18a", dz=11, sm=72, por=10)
PAPER = mat("7f7056 a08f70 bfae8b d4c5a3 e3d7ba ede4cb", z=226, dz=2, sm=26, por=34)
INDIGO = mat("161e2c 202c41 2c3c57 3a4e6e 4c6386", z=220, dz=4, sm=20, por=38)
JADE = mat("15302a 1f463c 2d5f51 3f7866 55917d 74aa95 98c1ae", z=230, dz=4, sm=196, ds=5, f0=14, por=150)
CINNABAR = mat("4a1611 6e2018 93301f b04530", z=222, dz=4, sm=30, por=36)
STRAW = mat("5a4a26 786434 957f45 af9959 c5b073 d8c791", dz=9, sm=60, por=14)                # 蒸笼竹
FIRE = mat("3a1009 7a200b b93c0c e2681a f49a34 fbcb62 ffeeb0", z=[84, 92, 100, 108, 114, 118, 122], sm=0, ds=0, por=0, glow=[30, 80, 140, 185, 220, 245, 254])
EMBER = mat("1f0d08 38150a 5c220e 4a1a0a", z=[58, 66, 78, 70], sm=0, ds=0, por=0, glow=[14, 34, 66, 48])      # 炉膛被火照红的内壁
HOT = mat("8a4526", z=[204], sm=20, por=30, glow=[26])                                        # 炉口发红的砖沿
WARM = mat("a8704a a98662", z=[218, 220], sm=34, por=24)
BARS = mat("2f1a12 4e2c1c", z=[214, 224], sm=70, f0=26, por=0, glow=[10, 26])                # 烧热的炉门铁条
RUST = mat("4a3226 5a3c2c", z=[216, 219], sm=14, por=40)
VOID = mat("0b0a0a 141211 1e1a18 2a2420", z=[56, 64, 78, 100], sm=0, ds=0, por=0)
LINE = mat("3b2a21", z=[214], sm=36)                                                        # 弹在木面上的墨线，不凹
CREVICE = mat("33291a", z=[172], sm=6)


class Art:
    def __init__(s, w=32, h=32, seed=0):
        s.w, s.h = w, h
        s.a = np.zeros((h, w, 7), np.uint8)      # 颜色、不透明、材料号、色阶、高度
        s.rng = np.random.default_rng(seed)

    # ---- 基本笔
    def px(s, x, y, c):
        if 0 <= x < s.w and 0 <= y < s.h:
            s.a[y, x] = ink(c)

    def rect(s, x0, y0, x1, y1, c):
        s.a[max(y0, 0):y1 + 1, max(x0, 0):x1 + 1] = ink(c)

    def mask(s, fn):
        im = Image.new("L", (s.w, s.h)); fn(ImageDraw.Draw(im)); return np.array(im) > 0

    def fill(s, m, c):
        s.a[m] = ink(c)

    def poly(s, pts, c):
        s.fill(s.mask(lambda d: d.polygon(pts, fill=1)), c)

    def line(s, pts, c, w=1):
        s.fill(s.mask(lambda d: d.line(pts, fill=1, width=w)), c)

    def disc(s, cx, cy, r, c=None):
        y, x = np.mgrid[0:s.h, 0:s.w]
        m = (x - cx) ** 2 + (y - cy) ** 2 <= r * r
        if c is not None:
            s.fill(m, c)
        return m

    def glyph(s, x, y, rows, pal):
        for j, r in enumerate(rows):
            for i, k in enumerate(r):
                if k in pal:
                    s.px(x + i, y + j, pal[k])

    def shade(s, m, k):
        s.a[m, :3] = np.clip(s.a[m, :3] * np.array(k if np.ndim(k) else [k] * 3), 0, 255).astype(np.uint8)

    def put(s, t, x, y):
        """把另一张画贴上来，透明处不盖。"""
        b = t.a if isinstance(t, Art) else t
        h, w = b.shape[:2]; v = s.a[y:y + h, x:x + w]; m = b[..., 3] > 0; v[m] = b[m]

    def sink(s, x0, y0, x1, y1, k):
        """整片往里退，比如框后面的背板。"""
        v = s.a[y0:y1 + 1, x0:x1 + 1, 6]; v[:] = np.clip(v.astype(int) - k, 1, 255)

    def ease(s, x0, y0, x1, y1, to, k):
        """把一片的高低往 to 收拢，明暗不动。"""
        v = s.a[y0:y1 + 1, x0:x1 + 1, 6]; v[:] = np.clip(to + (v.astype(float) - to) * k, 1, 255)

    def hang(s, fn, dx=1, dy=1, k=.55, lift=26):
        """挂在板上的东西：先落影，再画本体，本体比底板高 lift。"""
        t = Art(s.w, s.h); t.rng = s.rng; fn(t); m = t.a[..., 3] > 0
        q = np.zeros_like(m); q[dy:, dx:] = m[:s.h - dy, :s.w - dx]; q &= ~m; q &= s.a[..., 3] > 0
        s.shade(q, k); under = s.a[m, 6].astype(int); has = s.a[m, 3] > 0; s.a[m] = t.a[m]; s.a[m, 6] = np.clip(np.where(has, under * .5 + s.a[m, 6] * .5, s.a[m, 6]) + lift, 1, 255)

    # ---- 材料
    def board(s, x0, y0, x1, y1, R, t=4, along="x", seam=2, lit=True, busy=1.):
        """一块刨光的木板：宽窄色带打底，长纹顺着板走，末边压一道板缝。"""
        g = s.rng; W, L = (y1 - y0 + 1, x1 - x0 + 1) if along == "x" else (x1 - x0 + 1, y1 - y0 + 1)
        d = np.full((W, L), t)
        if W > 3:
            r = g.integers(0, W - 1); d[r:r + max(1, W // 3)] = t - 1
        for _ in range(max(1, round(W * .75 * busy))):
            r, l = g.integers(W), int(g.integers(max(3, L // 3), max(4, L))); a = int(g.integers(-l // 3, max(1, L - l // 2)))
            d[r, max(a, 0):a + l] = t + g.choice([-1, -1, 1])
        if W > 4 and g.random() < .5 * busy:                     # 一处小节疤，木纹从两边绕开
            r, a = int(g.integers(1, W - 2)), int(g.integers(3, max(4, L - 5))); d[r, a:a + 2] = t - 2; d[r + 1, a - 1:a + 3] = t - 1
        if lit and W > 2:
            a = int(g.integers(0, max(1, L // 4))); d[0, a:a + int(L * .7)] = t + 1
        if seam:
            d[-1] = t - seam
        c = np.array([ink(q) for q in R], np.uint8)[np.clip(d, 0, len(R) - 1)]; s.a[y0:y1 + 1, x0:x1 + 1] = c if along == "x" else c.transpose(1, 0, 2)

    def boards(s, x0, y0, x1, y1, R, sizes, along="x", tones=(4, 5, 4, 3), **k):
        p = y0 if along == "x" else x0
        for i, n in enumerate(sizes):
            e = p + n - 1; t = tones[i % len(tones)]
            if along == "x": s.board(x0, p, x1, min(e, y1), R, t, "x", **k)
            else: s.board(p, y0, min(e, x1), y1, R, t, "y", **k)
            p += n

    def endgrain(s, x0, y0, x1, y1, R, t=5):
        """榫头或板端的断面：两三圈年轮。"""
        cx, cy = (x0 + x1) / 2 + .7, (y0 + y1) / 2 + 1
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                r = int(max(abs(x - cx), abs(y - cy) * 1.2)); s.px(x, y, R[max(0, min(len(R) - 1, t - (r % 2)))])

    def bricks(s, x0, y0, x1, y1, R, joint, high=5, long=(11, 10, 9), tones=(4, 5, 4, 3, 4, 5), first=0):
        """磨砖对缝的青砖：每块深浅略有不同，上沿断续一笔亮，下沿断续一笔暗。"""
        g = s.rng; s.rect(x0, y0, x1, y1, joint); y, n = y0, first
        while y <= y1:
            x = x0 - [0, 6, 3, 8][n % 4]; i = 0
            while x <= x1:
                w = long[(i + n) % len(long)]; a, b, c, d = max(x, x0), min(x + w - 1, x1), y, min(y + high - 1, y1); t = tones[(i * 2 + n * 3) % len(tones)]
                if a <= b:
                    s.rect(a, c, b, d, R[t])
                    if b - a > 3:
                        q = int(g.integers(0, 3)); s.rect(a + q, c, min(b, a + q + int(g.integers(3, 7))), c, R[min(t + 1, len(R) - 1)])
                        if d - c > 2:
                            q = int(g.integers(0, 4)); s.rect(a + q, d, min(b, a + q + int(g.integers(3, 8))), d, R[t - 1])
                            for _ in range(int(g.integers(1, 3))):
                                u, v = int(g.integers(a, b)), int(g.integers(c + 1, d)); s.rect(u, v, min(b, u + int(g.integers(0, 2))), v, R[t - 1 if g.random() < .7 else t + 1])
                x += w + 1; i += 1
            y += high + 1; n += 1

    def facets(s, m, R, t, n=9, size=(3, 7), spread=1):
        """锤打过的铁面或凿过的石面：大小不一的硬边块面。"""
        g = s.rng; s.fill(m, R[t]); ys, xs = np.nonzero(m)
        if not len(xs): return
        for _ in range(n):
            k = g.integers(len(xs)); x, y = xs[k], ys[k]; w, h = g.integers(size[0], size[1] + 1), g.integers(2, max(3, size[1] * 2 // 3) + 1)
            q = s.mask(lambda d: d.polygon([(x - w // 2, y), (x - w // 4, y - h // 2), (x + w // 2, y - h // 3), (x + w // 3, y + h // 2), (x - w // 4, y + h // 2)], fill=1))
            s.fill(q & m, R[int(np.clip(t + g.choice([-spread, -spread, spread]), 0, len(R) - 1))])

    def slab(s, x0, y0, x1, y1, R, t=5, n=8, strokes=6):
        """条石：几片深浅的石面，加短凿痕。"""
        m = np.zeros((s.h, s.w), bool); m[y0:y1 + 1, x0:x1 + 1] = True; s.facets(m, R, t, n, (5, 11)); g = s.rng
        for _ in range(strokes):
            x, y, l = int(g.integers(x0, x1 + 1)), int(g.integers(y0, y1 + 1)), int(g.integers(2, 5)); q = s.mask(lambda d: d.line([(x, y), (x + l, y - g.integers(0, 2))], fill=1)); s.fill(q & m, R[t - 1 if g.random() < .6 else t + 1])

    def hoop(s, y, R=BAMBOO, x0=0, x1=None, high=3, phase=0):
        """竹篾箍：斜绞成一股，明暗分得清但不抢眼。"""
        x1 = s.w - 1 if x1 is None else x1
        for x in range(x0, x1 + 1):
            for j in range(high):
                k = (x + j + phase) % 6; s.px(x, y + j, R[(4 if k < 3 else 3 if k < 5 else 1) - (j == high - 1) + (j == 0 and k in (1, 2))])

    def weave(s, x0, y0, x1, y1, R, t=4, a=4, b=3):
        """竹编：横篾一压一挑，挑起的地方露出两像素宽的立篾。"""
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                u, v = (x - x0) // a, (y - y0) // b; i, j = (x - x0) % a, (y - y0) % b
                if (u + v) % 2 == 0: k = t + (j == 0) - (j == b - 1)
                else: k = t - 2 if i in (0, a - 1) else t - (j == b - 1)
                s.px(x, y, R[int(np.clip(k, 0, len(R) - 1))])

    def nail(s, x, y, R=IRON, t=4):
        s.rect(x, y, x + 1, y + 1, R[t]); s.px(x, y, R[t + 2]); s.px(x + 1, y + 1, R[t - 2])

    def flames(s, m, frame, base, tongues, back=1):
        """火：一簇簇尖舌，根部最亮。m 是炉膛范围，tongues 是 (横坐标, 半宽, 高, 每帧增减)。"""
        y, x = np.mgrid[0:s.h, 0:s.w]; best = np.full((s.h, s.w), 9.)
        for cx, hw, hi, dv in tongues:
            h = hi + dv[frame % len(dv)]; u = base + 1 - y; lean = (frame % 2 * 2 - 1) * .8 * np.clip(u / h, 0, 1); r = np.abs(x - cx - lean) / hw
            q = np.clip(u / h, 0, 2) + r ** 1.5 * (.45 + .55 * np.clip(u / h, 0, 1)); best = np.where(u > 0, np.minimum(best, q), best)
        for lim, k in [(1., back + 1), (.82, 3), (.6, 4), (.4, 5), (.2, 6)]:
            s.fill((best < lim) & m, FIRE[k])

    def flip(s, how):
        return {"lr": s.a[:, ::-1], "ud": s.a[::-1], "180": s.a[::-1, ::-1]}[how]

    def save(s, path, *, frame=None, depth=.45):
        path.parent.mkdir(parents=True, exist_ok=True); Image.fromarray(s.a[..., :4]).save(path); k, i = s.a[..., 4], s.a[..., 5]
        pull = lambda f: np.array([[f(q, t) for t in range(10)] for q in MATS], float)[k, i]; at = lambda v, t: v[min(t, len(v) - 1)] if np.ndim(v) else v
        write(path, s.a[..., 6], s.a[..., 3], pull(lambda q, t: np.clip(q["sm"] + q["ds"] * (t - q["mid"]), 0, 235)), pull(lambda q, t: q["shine"] if t >= q["metal"] else q["f0"]), pull(lambda q, t: q["por"]), pull(lambda q, t: at(q["glow"], t)), frame=frame, depth=depth)


def stack(frames):
    t = Art(frames[0].w, frames[0].h * len(frames)); t.a = np.concatenate([f.a for f in frames]); return t
