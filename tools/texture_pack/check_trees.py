"""检查树的图：格式、透明、接缝、变体外圈、亮度和起伏；树形检查每根原木都连着根。"""
import numpy as np
from PIL import Image

from . import paths, tree_shapes

BAD = []
# 名称：亮度范围、起伏% 范围、镂空% 范围。原版这几种叶子镂空在 16%（樱花）到 44%（白桦）之间，上限照这个取
LEAF = {"cherry": ((150, 222), (9, 36), (12, 24)), "acacia": ((70, 130), (18, 50), (15, 44)), "mangrove": ((90, 160), (15, 45), (15, 44)), "azalea": ((60, 125), (20, 50), (6, 24)), "flowering_azalea": ((65, 130), (20, 50), (6, 24)), "jungle": ((50, 125), (20, 60), (12, 44)),
        "oak": ((60, 110), (15, 45), (15, 44)), "dark_oak": ((50, 100), (15, 45), (12, 44)), "birch": ((70, 110), (15, 45), (15, 44)), "spruce": ((55, 95), (15, 45), (12, 44)), "redleaf": ((45, 100), (15, 45), (12, 40)), "vermilion": ((60, 115), (15, 45), (12, 40)), "russet": ((45, 100), (15, 45), (12, 40)), "ochreleaf": ((55, 110), (15, 45), (12, 40)), "autumn": ((85, 150), (15, 45), (12, 40))}
LOG = {"cherry": (20, 80), "acacia": (60, 100), "mangrove": (30, 80), "jungle": (35, 85), "oak": (70, 105), "dark_oak": (35, 65), "birch": (195, 225), "spruce": (35, 65)}


def load(n, size):
    f = paths.file("trees", n)
    if not f.exists(): BAD.append(n + " 缺图"); return None
    im = Image.open(f); a = np.array(im)
    if im.mode != "RGBA" or im.size != (size, size): BAD.append(f"{n} 格式 {im.mode} {im.size}")
    if not np.isin(a[..., 3], (0, 255)).all(): BAD.append(n + " 半透明像素")
    return a
def stat(a): q = a[a[..., 3] > 0][:, :3] @ [.2126, .7152, .0722]; return q.mean(), 100 * q.std() / q.mean(), 100 * (a[..., 3] == 0).mean()
def closed(n, a):
    if not (np.array_equal(a[0], a[-1]) and np.array_equal(a[:, 0], a[:, -1])): BAD.append(n + " 边没有闭合")
def rng(n, k, v, lim):
    if not lim[0] <= v <= lim[1]: BAD.append(f"{n} {k} {v:.1f} 不在 {lim}")


def check():
    BAD.clear()
    seen = set()
    for s, (b, c, h) in LEAF.items():
        first = None
        for i in range(3):
            n = f"{s}_leaves_{i}"; a = load(n, 32); seen.add(n); closed(n, a); m = stat(a); [rng(n, k, v, l) for k, v, l in zip(("亮度", "起伏", "镂空"), m, (b, c, h))]
            rim = np.ones((32, 32), bool); rim[2:-2, 2:-2] = False
            if first is None: first = a
            elif not np.array_equal(first[rim], a[rim]): BAD.append(n + " 外圈与第一张不同")
            n = f"{s}_leaves_bush_{i}"; q = load(n, 64); seen.add(n); o = q[..., 3] > 0
            if o[[0, -1]].any() or o[:, [0, -1]].any(): BAD.append(n + " 碰到画布边")
            print(f"{s:18}{i}  亮 {m[0]:5.1f} 起伏 {m[1]:4.1f}% 镂空 {m[2]:4.1f}%   枝叶面 亮 {stat(q)[0]:5.1f} 占 {100 * o.mean():4.1f}%")
        L = (first[..., :3] @ [.2126, .7152, .0722]) * (first[..., 3] > 0); L = L[:-1, :-1]                       # 接缝两侧的差和格内相邻行列的差相比
        for ax, w in ((0, "横"), (1, "竖")):
            d = abs(np.roll(L, -1, ax) - L).mean(1 - ax); m = L.mean(1 - ax); z = abs(m[[0, -1, 1]].mean() - m.mean()) / m.std()
            if d[-1] > 1.35 * d.mean() or z > 1.7: BAD.append(f"{s}_leaves {w}缝 差 {d[-1] / d.mean():.2f} 偏 {z:.2f}")
    for s, b in LOG.items():
        for i in range(2): n = f"{s}_log_{i}"; a = load(n, 32); seen.add(n); closed(n, a); m = stat(a); rng(n, "亮度", m[0], b); print(f"{n:18} 亮 {m[0]:5.1f} 起伏 {m[1]:4.1f}%"); m[2] and BAD.append(n + " 有洞")
        n = s + "_log_top"; load(n, 32); seen.add(n)      # 断面外圈是一圈皮，不和邻格接花纹
    for n, z in (("bamboo_stalk", 32), ("bamboo_large_leaves", 64), ("bamboo_small_leaves", 64), ("bamboo_stage0", 32), ("bamboo_singleleaf", 32), ("azalea_plant", 32), ("azalea_top", 32), ("azalea_side", 32), ("flowering_azalea_top", 32), ("flowering_azalea_side", 32)): load(n, z); seen.add(n)
    extra = {f.stem for f in paths.colors("trees")} - seen
    if extra: BAD.append("多出的图 " + " ".join(sorted(extra)))
    print("树", len(seen), "张")
    return [*BAD, *joined()]


# 每种树形试的高度
HEIGHTS = dict(cherry=(7, 8, 9), willow=(9, 10, 11), azalea=(5, 6, 7), acacia=(7, 8, 9), banyan=(11, 12, 14), wind_oak=(8, 10, 11), elder_oak=(15, 16, 17), birch=(11, 13, 14), fir=(12, 14, 16), maple=(10, 12, 13))


def joined(count=40):
    """从地面沿格面走，走不到的原木就是悬空的。"""
    bad = []
    for name, tall in HEIGHTS.items():
        for seed in range(1, count + 1):
            wood = {p for p, n in getattr(tree_shapes, name)(seed, tall[seed % 3]).items() if "leaves" not in n and n not in ("redleaf", "vermilion", "russet", "autumn")}; walk = [p for p in wood if p[1] <= 0]; seen = set(walk)
            for x, y, z in walk:
                for q in ((x + 1, y, z), (x - 1, y, z), (x, y + 1, z), (x, y - 1, z), (x, y, z + 1), (x, y, z - 1)):
                    if q in wood and q not in seen: seen.add(q); walk.append(q)
            if seen != wood: bad.append(f"树形 {name} {seed}：{len(wood - seen)} 块原木悬空")
    print("树形", len(HEIGHTS), "种，每种", count, "棵")
    return bad
