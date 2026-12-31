"""LabPBR 1.3：_n = 法线 XY（Y 朝下）、环境遮蔽、高度（255 为表面，1 为陷入四分之一格）；_s = 光滑度、F0/金属、孔隙或透光、自发光。"""
import numpy as np
from PIL import Image

from . import paths

PER = 32            # 每格像素
DEPTH = .25 * PER   # 高度 0 到 255 对应的像素深度


def shift(z, dx, dy, wrap):
    if wrap: return np.roll(z, (-dy, -dx), (0, 1))
    p = np.pad(z, 2, mode="edge"); h, w = z.shape; return p[2 + dy:2 + dy + h, 2 + dx:2 + dx + w]


def normal(z, alpha, wrap=False, strength=.55):
    """z 是 0–255 的高度。镂空处不参与求坡度，免得叶边出现硬坎。"""
    z = z.astype(float); solid = alpha > 0; grad = []
    for dx, dy in ((1, 0), (0, 1)):
        a, b = shift(z, dx, dy, wrap), shift(z, -dx, -dy, wrap); sa, sb = shift(solid.astype(float), dx, dy, wrap) > 0, shift(solid.astype(float), -dx, -dy, wrap) > 0
        a, b = np.where(sa, a, z), np.where(sb, b, z); grad.append((a - b) / 2 / 255 * DEPTH * strength)
    n = np.dstack([-grad[0], -grad[1], np.ones_like(z)]); n /= np.linalg.norm(n, axis=2, keepdims=True)
    blur = sum(shift(z, i, j, wrap) for i in (-1, 0, 1) for j in (-1, 0, 1)) / 9; blur = (blur + sum(shift(blur, i, j, wrap) for i in (-2, 0, 2) for j in (-2, 0, 2)) / 9) / 2
    ao = np.clip(255 - np.maximum(blur - z, 0) * 2.2, 90, 255); return n, ao


def frames(fn, z, alpha, h):
    """动画贴图逐帧算，不让上一帧的底边影响下一帧。"""
    parts = [fn(z[i:i + h], alpha[i:i + h]) for i in range(0, len(z), h)]; return [np.concatenate(p) for p in zip(*parts)]


def write(path, z, alpha, smooth, f0, b, emit, *, wrap=False, strength=.55, depth=.45, frame=None):
    n, ao = frames(lambda q, a: normal(q, a, wrap, strength), z, alpha, frame or len(z)); u8 = lambda v: np.clip(np.round(v), 0, 255).astype(np.uint8)
    height = np.clip(255 - (255 - z.astype(float)) * depth, 1, 255); keep = alpha > 0
    N = np.dstack([u8(127.5 + 127.5 * n[..., 0]), u8(127.5 + 127.5 * n[..., 1]), u8(ao), u8(height)]); N[~keep] = (128, 128, 255, 255)
    S = np.dstack([u8(smooth), u8(f0), u8(b), u8(np.minimum(emit, 254))]); S[~keep] = 0
    Image.fromarray(N).save(path.with_name(path.stem + "_n.png")); Image.fromarray(S).save(path.with_name(path.stem + "_s.png"))


# 前缀：高度中值、明暗换算成高度的倍数、光滑度、孔隙或透光、法线力度、是否四边相接
GROUND_RULES = [("mushroom_stem", 222, .4, 60, 90, .7, True), ("mushroom_block_wall", 226, .5, 112, 90, .7, True),
         ("grass_block_side_overlay", 232, .5, 34, 120, .6, False), ("grass_block_top", 226, 1., 34, 120, .7, True), ("moss_block", 222, 1., 18, 64, .8, True), ("mossy_cobblestone", 212, .9, 30, 40, .85, True), ("gravel", 206, .8, 34, 30, .85, True),
         ("dirt", 214, .8, 10, 56, .8, True), ("stone", 212, .95, 42, 24, .85, True), ("andesite", 212, .95, 46, 24, .85, True), ("tuff", 212, .95, 36, 30, .85, True), ("", 240, .1, 44, 140, .5, False)]


def ground():
    """野外地面的图没有分层记录，高度按明暗推：亮的叶片、岩面、草叶在前，暗的缝隙在后。"""
    for f in paths.colors("ground"):
        a = np.array(Image.open(f).convert("RGBA")).astype(float); key, mid, k, sm, por, st, wrap = next(r for r in GROUND_RULES if r[0] in f.stem); L = a[..., :3] @ [.299, .587, .114]; keep = a[..., 3] > 0
        if key in ("stone", "andesite", "tuff", "mossy_cobblestone", "gravel", "dirt"):                                   # 大块明暗是受光面，不是高低：压低大尺度，保留裂纹和石棱
            blur = sum(shift(L, i, j, True) for i in range(-2, 3) for j in range(-2, 3)) / 25; L = L * .45 + (L - blur) * .9 + L[keep].mean() * .55
        z = np.clip(mid + (L - L[keep].mean()) * k, 120, 255); moss = (a[..., 1] > a[..., 0] + 14) if "mossy" in f.stem else np.zeros_like(keep)
        z = np.where(moss, np.clip(z + 14, 0, 255), z); write(f, z, a[..., 3], np.where(moss, 16, sm + (L - L[keep].mean()) * .2), np.full_like(L, 10), np.where(moss, 64, por), np.zeros_like(L), wrap=wrap, strength=st * .6, depth=.12 if "bush" in f.stem or not wrap else .4)


# 高度中值、明暗换成高度的倍数、光滑度、孔隙或透光、法线力度、四边相接
TREE_RULES = [("bamboo_stalk", 0, 0, 0, 0, 1., True), ("bamboo_stage0", 226, .5, 46, 30, .7, False), ("bamboo", 238, .28, 74, 150, .7, False), ("leaves_bush", 236, .28, 58, 150, .7, False), ("leaves", 214, .45, 58, 150, .7, True), ("azalea_top", 214, .45, 58, 150, .7, True), ("azalea_side", 230, .35, 58, 150, .7, False), ("azalea_plant", 236, .3, 50, 120, .7, False),
         ("log_top", 220, .5, 26, 16, .7, True), ("cherry_log", 216, .55, 62, 14, .8, True), ("birch_log", 226, .22, 54, 14, .8, True), ("log", 208, .75, 22, 20, .8, True)]


def trees():
    """叶子、树皮同样按明暗推高度，竹竿按圆柱算，花瓣比叶子高一点。"""
    for f in paths.colors("trees"):
        a = np.array(Image.open(f)).astype(float); key, mid, k, sm, por, st, wrap = next(r for r in TREE_RULES if r[0] in f.stem); L = a[..., :3] @ [.299, .587, .114]; keep = a[..., 3] > 0; mean = L[keep].mean(); flat = np.ones_like(L); depth = .12 if "bush" in f.stem or not wrap else .4
        if key == "bamboo_stalk":                                               # 四根竹竿：中间鼓、两侧落下去，竹节一圈凸起，节缝凹下
            z = np.full_like(L, 235); joint = [(5, 21), (11, 27), (8, 24), (3, 18)]
            for c in range(4):
                w = 4 if c == 0 else 6; p = (np.arange(w) + .5) / w * 2 - 1; z[:, c * 6:c * 6 + w] = 150 + 90 * np.sqrt(1 - p * p * .92)
                for y in joint[c]: z[(y - 1) % 32, c * 6:c * 6 + w] += 10; z[(y + 1) % 32, c * 6:c * 6 + w] += 14; z[y, c * 6:c * 6 + w] -= 22
            z[:, 24:] = 240; write(f, np.clip(z, 1, 255), a[..., 3], 128 + (L - mean) * .3, flat * 11, flat * 8, flat * 0, wrap=True, strength=.6, depth=.35); continue
        if "log" in key and key != "log_top": blur = sum(shift(L, i, j, True) for i in range(-2, 3) for j in range(-2, 3)) / 25; L = L * .45 + (L - blur) * .9 + mean * .55; mean = L[keep].mean()
        z = np.clip(mid + (L - mean) * k, 120, 255); petal = (a[..., 0] > a[..., 1] + 26) & ("flowering" in f.stem)
        z = np.where(petal, np.clip(mid + 16 + (L - 150) * .15, 0, 255), z); write(f, z, a[..., 3], np.where(petal, 40, sm + (L - mean) * .2), flat * 10, flat * por, flat * 0, wrap=wrap, strength=st * .6, depth=depth)
