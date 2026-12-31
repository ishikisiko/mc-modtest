"""按毛流排布的像素材质。主尾的朱色是弧面上的卷云纹。"""

import numpy as np

from .geometry import BRUSH, FUR, LIGHT, SILVER, TUFT, VELVET, rgb


def smooth(x):
    f = np.clip(x, 0.0, 1.0)
    return f * f * (3 - 2 * f)


def mix(a, b, f):
    return a + (b - a) * f[:, :, None]


def atlas(*, mirage=False):
    w, h = 224, 144
    tiles = np.zeros((7, h, w, 3))
    tiles[0] = 255
    tiles[LIGHT] = 255
    seed = np.random.default_rng(3793)
    y, x = np.mgrid[0:h, 0:w]
    u = (x + 0.5) / w
    v = (y + 0.5) / h

    def noise(nx, ny):
        table = seed.uniform(-1, 1, (ny, nx))
        return table[(y * ny // h) % ny, (x * nx // w) % nx]

    # 像素小块沿毛流拉长，在束端形成有方向的破边。
    a = noise(17, 44)
    b = noise(44, 73)
    c = noise(103, 144)
    d = noise(9, 16)
    grain = 8 * a + 6 * b + 4 * c + 6 * d
    bright = 4 * np.floor(1.9 * np.sin(2 * np.pi * (v * 17 - u * 2 - 0.17 * a)))
    flecks = 1 - np.abs(2 * ((u * 8 + 0.1 * c + 0.2 * b + v * 3) % 1) - 1)
    fur = 235 + grain + bright + np.where(flecks < 0.25, -8, 3)
    tiles[FUR] = fur[:, :, None] * [1.013, 0.991, 1.022]
    tiles[TUFT] = np.clip(242 + grain * 0.694 + bright * 0.674 + 4 * u, 202, 255)[:, :, None] * [
        1.012,
        1.004,
        1.0,
    ]
    tiles[VELVET] = np.clip(239 + grain * 0.91 + 4 * b, 201, 255)[:, :, None]
    # 沿双侧各放一条长焰，再用负形刻出卷云。
    q = (v + 0.25) % 0.5 - 0.25
    bend = q - 0.045 * np.sin((u - 0.54) * 11) - 0.013 * np.sin(u * 33)
    wave = 0.017 * a + 0.007 * b + 0.003 * c + 0.017 * np.sin(v * np.pi * 16 + u * 5)
    arc = bend - 0.002
    width = 0.026 + np.power(np.maximum(u - 0.652, 0), 1.43)
    inside = width - np.abs(arc + wave * 0.43)
    inside = np.minimum(inside, u - 0.522 - wave + 0.043 * np.cos(q * 71))
    # 末梢加深，保留少量浅色飞白。
    end = u - 0.839 + 0.062 * np.cos(q * np.pi * 8) + wave
    field = np.maximum(end, inside)
    for yy, x0, reach, sgn in ((0.06, 0.681, 0.099, 1), (-0.091, 0.792, 0.071, -1)):
        dx = (u - x0) / reach
        dy = (q - yy + 0.04 * (u - x0)) / sgn / (reach * 1.04)
        radius = np.hypot(dx, dy)
        distance = np.full(u.shape, 5.0)
        for t in np.linspace(0, 1, 76):
            theta = -1.69 - 1.178 * 2 * np.pi * t
            d = 1.088 - 0.975 * t
            delta = np.hypot(dx - d * np.cos(theta), dy - d * np.sin(theta))
            distance = np.minimum(distance, delta - (0.325 - 0.171 * t))
        field = np.where(radius < 1.06, -distance * 0.094, np.maximum(field, -distance * 0.094))
    # 薄薄的焰线伴着主纹，尖端留白。
    line = 0.014 - np.abs(q - 0.164 + 0.036 * np.sin(u * 21) + wave * 0.37)
    field = np.maximum(field, np.minimum(line, np.minimum(u - 0.581, 0.852 - u)))
    cream = np.clip(241 + grain * 0.77 + bright * 0.61, 195, 255)[:, :, None] * [1.02, 0.99, 1.021]
    dark = np.clip(0.29 + 1.36 * (u - 0.676) + 0.12 * a + 0.148 * np.cos(v * 56) - 0.23 * c, 0, 1)
    ink = mix(rgb("df5561"), rgb("9e2441"), dark)
    ink = mix(ink, rgb("821836"), smooth((u - 0.8) / 0.20))
    ink += grain[:, :, None] * 0.481
    # 幻身仍保留卷云和飞白。尾尖的朱纹在纹理里，不能只靠顶点着色淡化。
    if mirage:
        ink = 0.46 * ink + 0.54 * rgb("ffe0f1")
    tinted = mix(cream, rgb("ffd1c7"), smooth((field + 0.033) / 0.044))
    tiles[BRUSH] = mix(tinted, ink, smooth((field + 0.003) / 0.006))
    tiles[SILVER] = mix(
        cream, ink, smooth((np.minimum(field - 0.013, u - 0.676) + wave * 0.13) / 0.006) * 0.645
    )
    return np.clip(tiles, 0, 255).astype("u1")
