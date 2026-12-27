"""根据原街区和改稿共同的遮挡高度，挑选能看清屋面的街景机位。"""

from math import ceil, hypot

from tools.province_capitals.regional.v2.common import rotate


def skyline(source, edits):
    top = source.ground.copy()
    for y, layer in enumerate(source.blocks):
        top[(layer != 0) & (top < y)] = y
    # 此时施工格已换成新稿，原稿更高的部分也要避开。
    for (x, y, z), (before, _) in edits.items():
        if before and y > top[z, x]:
            top[z, x] = y
    return top


def direction(site, top, wide):
    """从屋子中心、两翼和檐口向外试探。挨着城墙或崖壁时，优先退到街道另一边。"""
    x, y, z = site["position"]
    w, d = site["size"]
    high = max(site["heights"])
    turn = site["turn"]
    front = turn + site["face"]
    distance = max(29, max(d, w / 1.15, high * 1.1) * 2.12 + 8)
    if wide:
        distance = max(128, distance * 1.45)
    depth, width = top.shape
    corners = [rotate(i - w // 2, j - d // 2, turn) for i in (0, w - 1) for j in (0, d - 1)]
    a, b = map(min, zip(*corners))
    c, e = map(max, zip(*corners))
    # 视线只检查地块外的遮挡。保留正面构图的余地，两个版本按同一方向取景。
    samples = [(0, 0), *((i * 0.62, j * 0.62) for i, j in corners)]

    def blocked(vector):
        dx, dy, dz = vector
        scale = distance / hypot(*vector)
        steps = ceil(scale * hypot(dx, dz) * 2)
        for u, v in samples:
            for n in range(1, steps + 1):
                t = n / steps
                i = round(u * (1 - t) + dx * scale * t)
                j = round(v * (1 - t) + dz * scale * t)
                if a <= i <= c and b <= j <= e:
                    continue
                if not (0 <= x + i < width and 0 <= z + j < depth):
                    break
                if top[z + j, x + i] + 1.5 > y + high * 0.35 + dy * scale * t:
                    return True
        return False

    skew = -0.47 if wide else 0.34
    for rise in (1.75, 2.3, 3.4) if wide else (1.17, 1.75, 2.4, 3.4):
        for offset, slide in ((0, skew), (0, -skew), (0, 0), (1, -skew), (-1, skew), (2, skew)):
            dx, dz = rotate(slide, 1, front + offset)
            vector = [dx, rise, dz]
            if not blocked(vector):
                return vector
    return [0, 1, 0.01]


def town_sites(rows, source, edits):
    top = skyline(source, edits)
    fields = ("id", "name", "role", "turn", "face", "position", "size", "heights")
    return [
        {**{k: s[k] for k in fields}, "near": direction(s, top, False), "street": direction(s, top, True)}
        for s in rows
    ]
