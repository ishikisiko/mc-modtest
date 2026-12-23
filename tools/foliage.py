"""古迹和天衡殿庭树共用的像素叶片。"""

import io

import numpy as np
from PIL import Image

from tools.block_relief import color, seed


def foliage(base, ident):
    """带透明空隙的像素叶簇，跨边界的叶片从另一侧接回。"""
    rng = np.random.default_rng(seed(ident))
    rgb = color(base)
    # 同一色系内的亮缘偏黄，暗面略偏冷。轮廓与阴影共用同一个叶形。
    maple = rgb[0] > rgb[1] * 1.5
    highlights = np.array([34, 24, 2]) if maple else np.array([21, 23, 5])
    if maple:
        shape = ("..2..", ".232.", "14341", ".232.", "1.1.1")
    else:
        shape = ("...2.", ".2332", "1342.", "132..", ".1...")
    size = 16
    pixels = np.zeros((size, size, 4), dtype=np.uint8)
    for _ in range(21):
        x, y = rng.integers(0, size, 2)
        shift = rng.uniform(-.08, .23)
        flip = rng.choice((-1, 1))
        for j, row in enumerate(shape):
            for i, value in enumerate(row):
                if value == ".":
                    continue
                shade = int(value) - 3
                tone = rgb * (1 + shift + .105 * shade) + highlights * (.46 * shade + .25)
                pixel = pixels[(y + j) % size, (x + i * flip) % size]
                pixel[:3] = np.clip(tone, 0, 255)
                pixel[3] = 255
    stream = io.BytesIO()
    Image.fromarray(pixels).resize((32, 32), Image.Resampling.NEAREST).save(stream, format="PNG")
    return stream.getvalue()
