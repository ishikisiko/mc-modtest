"""用玩家的真实体型在 1/16 格碰撞体上走一遍：能否不跳跃从入口走到箱前和各处用途点。"""
from collections import deque

import numpy as np

from tools.lord_manors.geometry import clockwise

from .carve import collision

WIDTH, HEIGHT, STEP = 10, 29, 9     # 0.6、1.8、0.6 格
MARGIN, LOW = 2, 10                  # 四周留出两格平地


class Volume:
    """x、z 向外各放两格，地面按选址高程补齐。"""

    def __init__(self, site):
        w, d = site.size
        occupied = {*site.solid, *site.carved, *site.fixed}
        top = max(y for _, y, _ in occupied) + 4
        grid = np.zeros(((top + LOW) * 16, (d + 2*MARGIN) * 16, (w + 2*MARGIN) * 16), bool)
        for z in range(-MARGIN, d + MARGIN):
            for x in range(-MARGIN, w + MARGIN):
                level = site.surface[min(max(z, 0), d-1)][min(max(x, 0), w-1)]
                grid[:(level + LOW)*16, (z+MARGIN)*16:(z+MARGIN+1)*16, (x+MARGIN)*16:(x+MARGIN+1)*16] = True
        for pos in occupied | site.air:
            cell = self.cell(*pos)
            grid[cell] = False
            if pos in site.carved:
                profile, turn = site.carved[pos]
                for _ in range(turn):
                    profile = clockwise(profile)
                view = grid[cell]
                for a, b, c, e, f, g in collision(profile):
                    view[b:f, c:g, a:e] = True
            elif "_way_bed[" in site.fixed.get(pos, ""):
                grid[cell][:9] = True
            elif pos in site.solid or pos in site.fixed and not any(k in site.fixed[pos] for k in ("_sign", "lever", "_door", "lift_gate")):
                grid[cell] = True
        self.solid = grid

    @staticmethod
    def cell(x, y, z):
        a, b, c = (y+LOW)*16, (z+MARGIN)*16, (x+MARGIN)*16
        return slice(a, a+16), slice(b, b+16), slice(c, c+16)


def swept(solid, axis, before, after):
    """位置 i 的窗口 [i-before, i+after) 内有没有实体。越界处按空处理。"""
    total = np.cumsum(np.moveaxis(solid, axis, 0), axis=0, dtype=np.int16)
    total = np.concatenate((np.zeros((1, *total.shape[1:]), np.int16), total))
    n = total.shape[0]-1
    index = np.arange(n)
    found = total[np.minimum(index+after, n)] > total[np.maximum(index-before, 0)]
    return np.moveaxis(found, 0, axis)


def reach(volume, entry):
    """返回可站位置的布尔体。每步移动 1/16 格，向上不超过 0.6 格，向下不超过 1 格。"""
    blocked = swept(swept(volume.solid, 1, WIDTH//2, WIDTH//2), 2, WIDTH//2, WIDTH//2)
    body = swept(blocked, 0, 0, HEIGHT)
    stand = ~body
    stand[1:] &= blocked[:-1]
    stand[0] = False
    height, depth, width = stand.shape
    x, y, z = entry
    start = int((x+MARGIN)*16), int((z+MARGIN)*16)
    column = np.flatnonzero(stand[:, start[1], start[0]])
    if not column.size:
        raise ValueError("入口没有落脚处")
    first = int(column[np.abs(column - (y+LOW)*16).argmin()])
    seen = np.zeros_like(stand)
    seen[first, start[1], start[0]] = True
    queue = deque([(first, start[1], start[0])])
    free = ~body
    while queue:
        h, v, u = queue.popleft()
        for dv, du in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            b, a = v+dv, u+du
            if not (0 <= b < depth and 0 <= a < width):
                continue
            if free[h, b, a]:
                low = h
                while low > h-16 and low > 0 and free[low-1, b, a]:
                    low -= 1
                if not stand[low, b, a]:
                    continue
                to = low
            else:
                for to in range(h+1, min(h+STEP, height-1)+1):
                    if free[to, b, a]:
                        break
                else:
                    continue
                if not stand[to, b, a] or not free[h:to+1, v, u].all():
                    continue
            if not seen[to, b, a]:
                seen[to, b, a] = True
                queue.append((to, b, a))
    return seen


def reachable(seen, x, y, z, radius=1.6, rise=1.6):
    """离用途点足够近的地方是否走得到。"""
    a, b, c = int((y+LOW)*16), int((z+MARGIN)*16), int((x+MARGIN)*16)
    r, h = int(radius*16), int(rise*16)
    return bool(seen[max(0, a-h):a+h+1, max(0, b-r):b+r+1, max(0, c-r):c+r+1].any())


def levels(seen):
    """可到达的地面高度，单位为格。"""
    return sorted({round(int(y)/16 - LOW, 2) for y in np.flatnonzero(seen.any(axis=(1, 2)))})
