"""在共享材质表中，按 Z、X、Y 顺序保存变体覆盖的竖直段，包括需要挖空的格子。"""

import numpy as np


def changes(base, variant):
    if base.shape != variant.shape or base.ndim != 3:
        raise ValueError("结构变体的尺寸必须一致")
    runs = []
    for z, x, y in zip(*np.nonzero((base != variant).transpose(1, 2, 0))):
        x, y, z = int(x), int(y), int(z)
        material = int(variant[y, z, x])
        if runs:
            u, start, v, height, previous = runs[-1]
            if u == x and v == z and start + height == y and previous == material:
                runs[-1][3] += 1
                continue
        runs.append([x, y, z, 1, material])
    if not runs:
        raise ValueError("结构变体没有改变任何方块")
    return runs
