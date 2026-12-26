"""找出没有和地面连在一起的构件。相邻的面、棱、角碰到都算接上。"""
import numpy as np

from tools.lord_manors.geometry import clockwise

NEAR = [(a, b, c) for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1) if (a, b, c) >= (0, 0, 0)]


def floating(site):
    """返回悬空的各块：体积（像素）、范围（格）和材质，从大到小。"""
    land = {*site.model.earth, *site.model.pools}
    # 索道中间的坡面由世界决定。只把 LandmarkGround 保证平整的站台外侧接岸列当作承托。
    for x0, z0, x1, z1, y in site.model.landings:
        shore = x0-1 if x0 == 0 else x1+1
        land.update((shore, y-1, z) for z in range(z0, z1+1))
    cells = {p: [(0, 0, 0, 16, 16, 16, "地面")] for p in land}
    cells |= {p: [(0, 0, 0, 16, 16, 16, role)] for p, role in site.solid.items()}
    cells |= {p: [(0, 0, 0, 16, 16, 16, state)] for p, state in site.fixed.items()}
    for pos, (profile, turn) in site.carved.items():
        for _ in range(turn):
            profile = clockwise(profile)
        cells[pos] = profile
    boxes, first = [], {}
    for pos, shape in cells.items():
        first[pos] = len(boxes), len(boxes)+len(shape)
        boxes += [(*(pos[i % 3]*16+b[i] for i in range(6)), b[6]) for b in shape]
    span = np.array([b[:6] for b in boxes])
    root = list(range(len(boxes)))

    def find(i):
        while root[i] != i:
            root[i] = i = root[root[i]]
        return i
    for pos, (a, b) in first.items():
        for step in NEAR:
            other = first.get(tuple(p+s for p, s in zip(pos, step)))
            if not other:
                continue
            c, d = other
            p, q = span[a:b, None], span[None, c:d]
            for i, j in np.argwhere((p[..., :3] <= q[..., 3:]).all(-1) & (q[..., :3] <= p[..., 3:]).all(-1)):
                root[find(a+int(i))] = find(c+int(j))
    ground = {find(first[p][0]) for p in land}
    groups = {}
    for i in range(len(boxes)):
        if find(i) not in ground:
            groups.setdefault(find(i), []).append(i)
    out = []
    for ids in groups.values():
        part = span[ids]
        out.append((int(np.prod(part[:, 3:]-part[:, :3], 1).sum()), [round(float(v)/16, 2) for v in (*part[:, :3].min(0), *part[:, 3:].max(0))], sorted({boxes[i][6] for i in ids})))
    return sorted(out, reverse=True)
