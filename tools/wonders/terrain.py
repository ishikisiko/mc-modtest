"""奇观地形的共用算法：先画出必须站得住的地面，再让岩壁从边缘落到平原。"""

import numpy as np

STEPS = [
    (dx, dz, (dx * dx + dz * dz) ** 0.5)
    for dx, dz in [
        (1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1),
        (2, 1), (2, -1), (-2, 1), (-2, -1), (1, 2), (1, -2), (-1, 2), (-1, -2),
    ]
]


def noise(x, z, scale, seed):
    x, z = np.asarray(x) / scale, np.asarray(z) / scale
    ix, iz = np.floor(x).astype(np.int64), np.floor(z).astype(np.int64)
    a, b = x - ix, z - iz
    a, b = a * a * (3 - 2 * a), b * b * (3 - 2 * b)

    def sample(i, j):
        n = ((i + seed * 5) * 374761393 + j * 668265263) & 0xFFFFFFFF
        n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
        return ((n ^ (n >> 16)) & 0xFFFF) / 32767.5 - 1

    return (1 - b) * ((1 - a) * sample(ix, iz) + a * sample(ix + 1, iz)) + b * (
        (1 - a) * sample(ix, iz + 1) + a * sample(ix + 1, iz + 1)
    )


def noise3(shape, scales, rng):
    """体噪声，scales 为三个方向的起伏尺度。"""
    axes = []
    grid = rng.uniform(-1, 1, [int(n / s) + 3 for n, s in zip(shape, scales)])
    for n, s in zip(shape, scales):
        t = np.arange(n) / s
        i = t.astype(int)
        f = t - i
        axes.append((i, f * f * (3 - 2 * f)))
    for axis, (i, f) in enumerate(axes):
        f = f.reshape([-1 if k == axis else 1 for k in range(3)])
        grid = np.take(grid, i, axis) * (1 - f) + np.take(grid, i + 1, axis) * f
    return grid


class Profile:
    """岩壁剖面。segments 为（起始高度，每格水平距离上升的格数），越高越陡。"""

    def __init__(self, segments, top=260):
        h = np.arange(0, top + 1, dtype=float)
        slope = np.zeros_like(h)
        for start, value in segments:
            slope[h >= start] = value
        self.h = h
        self.d = np.concatenate([[0], np.cumsum(1 / slope[:-1])])

    def distance(self, h):
        return np.interp(h, self.h, self.d)

    def height(self, d):
        return np.interp(d, self.d, self.h, left=-1)


def spread(core, profile, limit):
    """core 为已定高的地面，其余为 nan。返回各列离岩顶的剖面距离。"""
    phi = np.where(np.isnan(core), -1e6, profile.distance(np.nan_to_num(core)))
    nz, nx = phi.shape
    for _ in range(limit):
        before = phi.copy()
        for dx, dz, cost in STEPS:
            to = phi[max(0, dz) : nz + min(0, dz), max(0, dx) : nx + min(0, dx)]
            source = phi[max(0, -dz) : nz + min(0, -dz), max(0, -dx) : nx + min(0, -dx)]
            np.maximum(to, source - cost, out=to)
        if np.array_equal(before, phi):
            break
    return phi


def ledges(h, phase, period, tread=0.55, rise=0.15):
    """把连续岩坡折成一段平台、一段直壁。phase 让各处的岩层错开。"""
    u = (h + phase) / period
    base = np.floor(u)
    f = u - base
    f = np.where(f < tread, rise * f / tread, rise + (1 - rise) * (f - tread) / (1 - tread))
    return np.minimum((base + f) * period - phase, h)
