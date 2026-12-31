"""和这批贴图配套的树形。都用原木和树叶整格拼，返回 {(x, y, z): 方块}，根在原点；后缀 _x、_y、_z 是原木朝向，_w 是六面都是皮的木块。"""
from math import cos, hypot, pi, sin
from random import Random

import numpy as np

WIND = 0.55          # 树一律朝这个方向偏


def limb(wood, a, b, name):
    at, steps = list(a), []
    for axis, (lo, hi) in enumerate(zip(a, b)):
        n = abs(hi - lo)
        steps += [((i + .5) / n, axis, 1 if hi > lo else -1) for i in range(n)]
    for _, axis, s in sorted(steps):
        at[axis] += s
        wood.setdefault(tuple(at), f"{name}_{'wyw'[axis]}")
    return tuple(at)


def stem(wood, a, b, name):
    """弯干：横向一次只挪一格、分在不同高度上，挪的那一格上下都连着，看上去是弯的，不会像断成两截。"""
    x, y, z = a; steps = [(0, 1 if b[0] > x else -1)] * abs(b[0] - x) + [(2, 1 if b[2] > z else -1)] * abs(b[2] - z); steps = steps[::2] + steps[1::2]; rise = b[1] - y; at = [x, y, z]; marks = {y + max(2, round(rise * (i + 1) / (len(steps) + 1))): [] for i in range(len(steps))}
    for i, q in enumerate(steps): marks[y + max(2, round(rise * (i + 1) / (len(steps) + 1)))].append(q)
    while at[1] < b[1]:
        at[1] += 1; wood.setdefault(tuple(at), name + "_y")
        for axis, s in marks.get(at[1], ()): at[axis] += s; wood.setdefault(tuple(at), name + "_y")
    return tuple(at)


def pad(leaves, tip, r, name, rng, thick=2, flat=.0, hang=.0):
    """一片云片状的叶冠：中间厚、边缘薄，下沿平。"""
    x, y, z = tip
    n = int(r + 1)
    ph = rng.random() * 6.28
    for dz in range(-n, n + 1):
        for dx in range(-n, n + 1):
            a = np.arctan2(dz, dx)
            e = r * (1 + .10 * sin(3 * a + ph) + .07 * sin(5 * a - ph)) + rng.uniform(-.35, .35)
            d = (dx * dx + dz * dz) ** .5
            if d > e:
                continue
            h = round(thick * (1 - (d / (e + .01)) ** 2) ** .5 - .2)
            for i in range(0, max(1, h + 1)):
                leaves.setdefault((x + dx, y + i, z + dz), name(rng, i, h) if callable(name) else name)
            if hang and d > e * .55 and rng.random() < hang:
                for i in range(1, 1 + rng.randint(1, 3)):
                    leaves.setdefault((x + dx, y - i, z + dz), name(rng, 0, h) if callable(name) else name)


def clump(leaves, tip, r, name, rng, tall=.7):
    """一团圆叶：上圆下略平，边上有几格凹凸，不成薄板。"""
    x, y, z = tip; n = int(r) + 1; ph = rng.random() * 6.28
    for dy in range(-n, n + 1):
        for dx in range(-n, n + 1):
            for dz in range(-n, n + 1):
                e = 1 + .12 * sin(3 * np.arctan2(dz, dx) + ph) + rng.uniform(-.10, .10); v = dy / (r * (tall if dy >= 0 else tall * .62))
                if (hypot(dx, dz) / r) ** 2 + v * v <= e * e: leaves.setdefault((x + dx, y + dy, z + dz), name)


def clean(wood, leaves):
    """只留从原木沿格面走得到、且离原木不超过六格的树叶。"""
    out, queue = dict(wood), [(p, 0) for p in wood]
    for p, k in queue:
        if k == 6:
            continue
        x, y, z = p
        for q in ((x - 1, y, z), (x + 1, y, z), (x, y, z - 1), (x, y, z + 1), (x, y - 1, z), (x, y + 1, z)):
            if q in leaves and q not in out:
                out[q] = leaves[q]
                queue.append((q, k + 1))
    return out


def barked(cells):
    """竖着的原木，顶上或底下露在外面的换成六面都是皮的木块，树身上不露截断面。"""
    log = lambda q: "leaves" not in cells.get(q, "leaves")
    return {p: n[:-2] + "_w" if n.endswith("_y") and p[1] > 0 and not (log((p[0], p[1] + 1, p[2])) and log((p[0], p[1] - 1, p[2]))) else n[:-2] + "_w" if n.endswith("_y") and p[1] <= 0 and not log((p[0], p[1] + 1, p[2])) else n for p, n in cells.items()}


def wind_oak(seed, h=8):
    """橡树：短直干，顶上三四根枝往四面开，每根枝头一团圆叶，高低错开；顺风那根伸得最远，枝底露在外面。平地上最常见的树。"""
    r = Random(f"oak{seed}")
    w, l = {(0, 0, 0): "oak_y"}, {}
    a = WIND + r.uniform(-.5, .5)
    top = limb(w, (0, 0, 0), (0, h - 1, 0), "oak"); clump(l, (top[0], top[1] + 1, top[2]), r.uniform(2.6, 3.0), "oak_leaves", r, .75)
    n = r.choice((3, 4, 4)); drop = r.sample((0, 1, 1, 2), 4)
    for i in range(n):
        b = a + i * 2 * pi / n + r.uniform(-.35, .35); out = (3.4 if i == 0 else 2.7) + r.uniform(-.3, .5); y = h - 1 - drop[i]
        t = limb(w, (0, max(3, y - (i == 0)), 0), (round(out * cos(b)), y, round(out * sin(b))), "oak")
        clump(l, t, r.uniform(2.0, 2.6), "oak_leaves", r, .72); clump(l, (round(t[0] / 2), t[1], round(t[2] / 2)), 1.8, "oak_leaves", r, .8)
    return barked(clean(w, l))


def elder_oak(seed, h=17, *, planter=False):
    """古栎：灵脉沿线的大树。两格粗的干，板根，几条横枝各托一片大叶冠。"""
    r = Random(f"elder{seed}")
    w, l = {}, {}
    for x in (0, 1):
        for z in (0, 1):
            limb(w, (x, -1, z), (x, round(h * .55), z), "dark_oak")
    for i in range(0 if planter else 7):
        a = i * 2 * pi / 7 + r.uniform(-.3, .3)
        n = r.uniform(2.4, 4.2)
        limb(w, (round(.5 + cos(a)), r.randint(2, 4), round(.5 + sin(a))), (round(.5 + n * cos(a)), -1, round(.5 + n * sin(a))), "dark_oak")
    turn = r.random() * 6.28
    tops = []
    for i in range(6):
        a = turn + i * 2.4 + r.uniform(-.2, .2)
        y = round(h * (.42 + .085 * i))
        n = r.uniform(5.5, 8) * (1 - .07 * i)
        q = (round(n * cos(a)), y + r.randint(1, 3), round(n * sin(a)))
        limb(w, (0, y, 0), q, "dark_oak")
        limb(w, (1, y - 1, 1), (round(n * .5 * cos(a)), y, round(n * .5 * sin(a))), "dark_oak")
        tops.append((q, r.uniform(3.6, 4.9)))
    limb(w, (0, round(h * .55), 0), (1, h, 1), "dark_oak")
    tops.append(((1, h, 1), 5.2))
    mix = lambda g, i, n: "elder_leaves" if g.random() < .93 else "azalea_leaves"
    for q, s in tops:
        pad(l, q, s, mix, r, 2.6, hang=.14)
    return barked(clean(w, l))


def maple(seed, h=11):
    """赤枫：细干分叉，层层叶片外低内高。叶用古迹已有的枫叶方块。"""
    r = Random(f"maple{seed}")
    w, l = {(0, 0, 0): "dark_oak_y"}, {}
    a = WIND + r.uniform(-.6, .6)
    fork = limb(w, (0, 0, 0), (0, round(h * .42), 0), "dark_oak")
    pal = r.choice((("redleaf", "vermilion", "russet"), ("redleaf", "redleaf", "russet"), ("vermilion", "autumn", "redleaf")))
    leaf = lambda c: lambda g, i, n: c if g.random() < .9 else pal[1]       # 一片叶冠一个颜色，只夹几块别的，不碎成花斑
    top = stem(w, fork, (round(cos(a)), h - 1, round(sin(a))), "dark_oak")
    pad(l, top, r.uniform(2.4, 2.9), leaf(pal[0]), r, 2)
    for i in range(6):
        b = a + 1.1 + i * 2.4
        y = round(h * (.42 + .085 * i))
        n = r.uniform(3.4, 4.6) * (1 - .08 * i)
        base = min((q for q in w if q[1] == y and hypot(q[0], q[2]) < 3.2), key=lambda q: hypot(q[0] - 2 * cos(b), q[2] - 2 * sin(b)))
        q = limb(w, base, (base[0] + round(n * cos(b)), y + (1 if i % 2 else 0), base[2] + round(n * sin(b))), "dark_oak")
        c = leaf(pal[(0, 1, 0, 0, 2, 0)[i]]); pad(l, q, r.uniform(2.3, 3.0), c, r, 1.7); pad(l, (round((q[0] + base[0]) / 2), q[1], round((q[2] + base[2]) / 2)), 1.7, c, r, 1.2)
    return barked(clean(w, l))


def birch(seed, h=12):
    """白桦：细高的白干，中段顺风挪一格；叶子分成小团，绕着干一层层错开，外侧垂下几缕，干从叶团之间露出来。偶尔两根挨着长。"""
    r = Random(f"birch{seed}")
    w, l = {}, {}
    stems = [(0, 0, h)] + ([(r.choice((-2, 2)), r.choice((-1, 1, 2)), h - r.randint(2, 4))] if r.random() < .3 else [])
    for x, z, hh in stems:
        w.setdefault((x, 0, z), "birch_y"); a = WIND + r.uniform(-.8, .8)
        p = limb(w, (x, 0, z), (x, round(hh * r.uniform(.45, .6)), z), "birch")
        t = stem(w, p, (x + round(cos(a)), hh, z + round(sin(a))), "birch")
        turn, n = r.random() * 6.28, max(4, round(hh * .42))
        for k in range(n):
            f = k / (n - 1); y = round(hh * (.42 + .52 * f)); b = turn + k * 2.4; c = p if y <= p[1] else t
            out, size = 1.7 - .8 * f, 1.75 - .45 * abs(f - .3) - .35 * f
            pad(l, (c[0] + round(out * cos(b)), y, c[2] + round(out * sin(b))), size, "birch_leaves", r, 1.3, hang=.16 * (1 - .6 * f))
        for q in ((0, 1, 0), (1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (1, 1, 0), (-1, 1, 0), (0, 1, 1), (0, 1, -1)): l.setdefault((t[0] + q[0], t[1] + q[1], t[2] + q[2]), "birch_leaves")
    return barked(clean(w, l))


def cherry(seed, h=8):
    """樱：矮干斜着起，离地三格分成三四根大枝，弯着朝外平伸；每根枝头压一片花，高低差一两格，连成一把不齐的伞，伞下看得见黑枝，外沿垂下几缕。"""
    r = Random(f"cherry{seed}")
    w, l = {(0, 0, 0): "cherry_y"}, {}
    a = WIND + r.uniform(-.7, .7)
    knee = limb(w, (0, 0, 0), (round(1.4 * cos(a)), 3, round(1.4 * sin(a))), "cherry")
    n = r.choice((3, 4, 4)); drop = r.sample((0, 1, 2, 1), 4)
    for i in range(n):
        b = a + .5 + i * 2 * pi / n + r.uniform(-.3, .3); out = r.uniform(3.6, 5.2); y = h - 1 - drop[i]
        m = limb(w, knee, (knee[0] + round(out * .55 * cos(b)), max(4, y - 1), knee[2] + round(out * .55 * sin(b))), "cherry")
        t = limb(w, m, (knee[0] + round(out * cos(b)), y, knee[2] + round(out * sin(b))), "cherry")
        pad(l, t, r.uniform(2.5, 3.2), "cherry_leaves", r, 1.9)
        for q in [q for q in l if (q[0], q[1] - 1, q[2]) not in l and hypot(q[0] - t[0], q[2] - t[2]) > 1.9 and r.random() < .2]: l.setdefault((q[0], q[1] - 1, q[2]), "cherry_leaves")
    t = limb(w, knee, (knee[0] + round(cos(a)), h - 1, knee[2] + round(sin(a))), "cherry"); pad(l, t, r.uniform(2.9, 3.4), "cherry_leaves", r, 2.4)
    return barked(clean(w, l))


def willow(seed, h=9):
    """垂柳：矮干歪着起，三四根大枝往上斜开，顶上一团圆冠；冠沿垂下长短不一的柳帘，帘与帘之间留口子，站在外面看得见干。"""
    r = Random(f"willow{seed}")
    w, l = {(0, 0, 0): "mangrove_y"}, {}
    a = WIND + r.uniform(-.8, .8)
    fork = limb(w, limb(w, (0, 0, 0), (0, 3, 0), "mangrove"), (round(cos(a)), 5, round(.6 * sin(a))), "mangrove")
    n = r.choice((3, 4, 4)); tips = [(limb(w, fork, (fork[0], h - 1, fork[2]), "mangrove"), r.uniform(2.6, 3.1), 2.4)]
    for i in range(n):
        b = a + .4 + i * 2 * pi / n + r.uniform(-.3, .3); out = r.uniform(3.0, 4.2)
        m = limb(w, fork, (fork[0] + round(out * .45 * cos(b)), h - 2, fork[2] + round(out * .45 * sin(b))), "mangrove")
        tips.append((limb(w, m, (fork[0] + round(out * cos(b)), h - 2 + r.randint(0, 1), fork[2] + round(out * sin(b))), "mangrove"), r.uniform(2.3, 2.9), 1.7))
    for t, s, k in tips: pad(l, t, s, "mangrove_leaves", r, k)
    cols = {(x, z) for x, _, z in l}; ph = r.random() * 6.28
    for x, z in sorted(cols):                                              # 冠沿一圈往下垂，按方位分成几幅，幅与幅之间断开
        gap = sum((x + i, z + j) not in cols for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        b = np.arctan2(z - fork[2], x - fork[0]); lob = sin(3 * b + ph) * .6 + sin(7 * b - ph) * .5
        if not gap or lob < -.25: continue
        y = min(q[1] for q in l if (q[0], q[2]) == (x, z))
        for i in range(1, 1 + min(y - 1, max(1, round(2.6 + 1.6 * lob + r.uniform(-1, 1))))): l.setdefault((x, y - i, z), "mangrove_leaves")
    return barked(clean(w, l))


def azalea(seed, h=6, bloom=.4):
    """老杜鹃：矮干离地两格分杈，三四根枝从不同高度平着出去；每根枝头一团圆冠，把枝盖住，团与团高低错开。"""
    r = Random(f"azalea{seed}")
    w, l = {(0, 0, 0): "oak_y"}, {}
    a = WIND + r.uniform(-1, 1); n = r.choice((3, 4)); limb(w, limb(w, (0, 0, 0), (0, 2, 0), "oak"), (round(cos(a + 2)), h - 1, round(sin(a + 2))), "oak"); full = r.sample(range(n + 1), max(1, round((n + 1) * bloom))) if bloom > .1 else []
    leaf = lambda k: lambda g, i, t: "flowering_azalea_leaves" if g.random() < (.8 if k in full else .06 * (bloom > .1)) else "azalea_leaves"
    for i in range(n):
        b = a + i * 2 * pi / n + r.uniform(-.35, .35); out = r.uniform(2.6, 3.6); y = max(3, h - 2 - (i * 2) % 3)
        base = min((q for q in w if q[1] == y and hypot(q[0], q[2]) < 1.6), key=lambda q: hypot(q[0] - out * cos(b), q[2] - out * sin(b)))
        t = limb(w, base, (round(out * cos(b)), y, round(out * sin(b))), "oak"); pad(l, t, r.uniform(1.9, 2.5), leaf(i), r, 2.2)
    t = (round(cos(a + 2)), h - 1, round(sin(a + 2))); pad(l, t, r.uniform(2.1, 2.6), leaf(n), r, 2.3)
    return barked(clean(w, l))


def acacia(seed, h=8):
    """金合欢：干先直后斜，在半腰分成两三杈，各自撑到差不多高；叶冠是平平的一片，中间两格厚、边上一格，冠下很空。"""
    r = Random(f"acacia{seed}")
    w, l = {(0, 0, 0): "acacia_y"}, {}
    a = WIND + r.uniform(-.5, .5); fork = limb(w, limb(w, (0, 0, 0), (0, 2, 0), "acacia"), (round(cos(a)), 4, round(sin(a))), "acacia")
    for i, (turn, out, y, s) in enumerate([(0, r.uniform(3.2, 4.2), h, r.uniform(3.7, 4.4)), (pi + r.uniform(-.5, .5), r.uniform(2.4, 3.4), h - 2, r.uniform(2.8, 3.4))] + ([(r.choice((-1, 1)) * 1.6, r.uniform(2.6, 3.4), h - 1, r.uniform(2.3, 2.8))] if r.random() < .6 else [])):
        b = a + turn; t = limb(w, fork, (fork[0] + round(out * cos(b)), y, fork[2] + round(out * sin(b))), "acacia"); pad(l, t, s, "acacia_leaves", r, 1.35)
    return barked(clean(w, l))


def banyan(seed, h=12, *, planter=False):
    """榕：两格见方的粗干，板根张开；五六根大枝平着伸出去，叶冠连成宽宽的一大片，枝上落下几根气根扎进土里。"""
    r = Random(f"banyan{seed}")
    w, l = {}, {}
    top = round(h * .55); turn = r.random() * 6.28
    for x in (0, 1):
        for z in (0, 1):
            # 单格树池的榕树从上段才开始分叉，板根和落地的气根留给野外大树。
            base = top - 2 if planter and (x or z) else -1
            limb(w, (x, base, z), (x, top - (x ^ z), z), "jungle")
    for x, z, ox, oz in ((-1, r.randint(0, 1), -1, 0), (2, r.randint(0, 1), 1, 0), (r.randint(0, 1), -1, 0, -1), (r.randint(0, 1), 2, 0, 1)):      # 板根：贴着干从高到低，一格一级，底下不留空
        for k, t in enumerate((r.randint(3, 4), r.randint(1, 2), r.choice((0, 0, 1)))):
            if not planter:
                for y in range(-1, t): w.setdefault((x + ox * k, y, z + oz * k), "jungle_y")
    for x, z in r.sample(((-1, 0), (2, 1), (0, 2), (1, -1)), 2):                # 早年落地的气根长在了干上，一直通到分枝处
        if not planter:
            for y in range(-1, top + 1): w[x, y, z] = "jungle_y"
    tips = [(limb(w, (0, top, 0), (0, h - 1, 1), "jungle"), r.uniform(3.4, 4.0))]
    for i in range(6):
        a = turn + .4 + i * 2 * pi / 6 + r.uniform(-.25, .25); n = r.uniform(4.6, 7); y = top + (i % 3) - 1; at = (round(.5 + .6 * cos(a)), y, round(.5 + .6 * sin(a)))
        for k in range(top - 1, y + 1): w.setdefault((at[0], k, at[2]), "jungle_y")                # 大枝从干里长出来，不留缝
        m = limb(w, at, (round(n * .55 * cos(a)), y + 1, round(n * .55 * sin(a))), "jungle")
        t = limb(w, m, (round(n * cos(a)), y + 2 + r.randint(0, 1), round(n * sin(a))), "jungle"); tips.append((t, r.uniform(2.9, 3.7)))
        if i == 4 and not planter:
            for k in range(-1, t[1]):
                w.setdefault((t[0], k, t[2]), "jungle_y")
    for t, s in tips: pad(l, t, s, "jungle_leaves", r, 2.1, hang=.06)
    return barked(clean(w, l))


def fir(seed, h=13):
    """平地上的松：干微微扭着往上，下面一截光；五六根枝左右错开平伸，每根托一片薄薄的针叶，越往上越短，顶上压一片小的。"""
    r = Random(f"fir{seed}")
    w, l = {(0, 0, 0): "spruce_y"}, {}
    a = WIND + r.uniform(-.7, .7); p, joints = (0, 0, 0), []
    for f, o in ((.36, 0), (.62, 1.1), (.84, .4), (1, 1)): p = stem(w, p, (round(o * cos(a)), round(h * f) - (f == 1), round(o * sin(a))), "spruce"); joints.append(p)
    n = max(5, round(h * .45)); turn = r.random() * 6.28
    for i in range(n):
        f = i / (n - 1); y = round(h * (.40 + .48 * f)); b = turn + i * 2.5 + r.uniform(-.25, .25); out = (4.4 - 2.6 * f) * r.uniform(.85, 1.1)
        c = min((q for q in w if q[1] == y and hypot(q[0], q[2]) < 2.3), key=lambda q: hypot(q[0] - out * cos(b), q[2] - out * sin(b))); t = limb(w, c, (c[0] + round(out * cos(b)), y + (r.random() < .4), c[2] + round(out * sin(b))), "spruce")
        pad(l, t, 2.9 - 1.1 * f + r.uniform(-.1, .3), "spruce_leaves", r, 1.7); m = (round((t[0] + c[0]) / 2), t[1], round((t[2] + c[2]) / 2)); pad(l, m, 1.6 - .4 * f, "spruce_leaves", r, 1.0)
    pad(l, p, 1.8, "spruce_leaves", r, 1.5)
    return barked(clean(w, l))


def pine(seed, h=5, out=(1, 0), reach=2.4):
    """崖松：干先探出再折回向上，三四片平展的针叶。out 是探出的方向。"""
    r = Random(f"pine{seed}")
    w, l = {(0, 0, 0): "spruce_y"}, {}
    ox, oz = out
    p = limb(w, (0, 0, 0), (round(ox * reach * .5), 1, round(oz * reach * .5)), "spruce")
    p = limb(w, p, (round(ox * reach), max(2, round(h * .55)), round(oz * reach)), "spruce")
    t = limb(w, p, (round(ox * reach * .8), h, round(oz * reach * .8)), "spruce")
    pad(l, t, r.uniform(1.3, 1.7), "spruce_leaves", r, 1.1)
    a0 = np.arctan2(oz, ox)
    for y, s in ((.55, 1), (.80, -1)):
        b = a0 + (0 if s > 0 else pi) + r.uniform(-.8, .8)
        n = 2.6 if s > 0 else 1.6
        base = (p[0], max(2, round(h * y)), p[2])
        limb(w, p, base, "spruce")
        q = limb(w, base, (base[0] + round(n * cos(b)), base[1], base[2] + round(n * sin(b))), "spruce")
        pad(l, q, r.uniform(1.5, 2.0) * (1 if s > 0 else .85), "spruce_leaves", r, 1.0)
    return clean(w, l)
