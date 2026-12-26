"""筒瓦的垄面和压缝。街区檐脊与通用瓦件沿用同一套像素画法。"""
import numpy as np


def color(c):
    return np.array(list(bytes.fromhex(c)), dtype=float)


def ramp(c, d, shade=None):
    base = color(c) if type(c) == str else c
    d = np.asarray(d)
    # 暗部向深棕或石青偏。颜色遵守原木和釉的明度层。
    step = np.where(d[..., None] > 0, np.array([1.1, 1, 0.84]), np.array([1, 0.94, 0.84]))
    if shade == "slate":
        step = np.where(d[..., None] > 0, np.array([0.87, 0.99, 1.06]), np.array([0.87, 0.9, 0.9]))
    return np.clip(base + step * d[..., None], 5, 255).astype("uint8")


def setup(seed):
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[:32, :32]
    g = rng.integers(-1, 2, (32, 32)) * 2 + rng.integers(-1, 2, (16, 16))[y // 2, x // 2] * 3
    return rng, y, x, g


def tile(c, mode="field", seed=0):
    rng, y, x, g = setup(4700 + seed)
    if mode == "field":
        # 一格两垄。瓦当置于外沿，阴沟居中；每排瓦片有背阴压缝与薄亮边。
        a = x % 16
        b = (y + np.where((a >= 4) & (a <= 11), 0, 3)) % 10
        g += np.array([-18, -24, -14, -9, -6, -2, 2, 3, 5, 6, 3, 0, -5, -8, -13, -14])[a]
        g += np.where(b == 0, -24, np.where(b == 1, -13, np.where(b == 9, 19, np.where(b == 8, 7, 0))))
        g += rng.integers(-7, 8, (4, 2))[y // 10, x // 16]
    elif mode == "roll":
        a = x % 16
        b = y % 12
        g += np.array([-8, -4, 6, 11, 15, 18, 24, 30, 28, 20, 15, 10, 4, -6, -11, -17])[a]
        g += np.where(b == 0, -13, np.where(b == 11, 13, 0))
    elif mode == "side":
        g += np.array([12, 6, 2, 0, -3, -8, -14, -24])[y % 8]
        g += np.where((x + (y // 8 % 2) * 8) % 16 == 2, -18, 0)
    elif mode == "ridge":
        g += np.where(y % 16 == 0, -24, np.where(y % 16 == 1, 19, 0))
        g += np.where((x % 16 == 0) | (x % 16 == 15), -10, 6)
    return ramp(c, g, "slate")
