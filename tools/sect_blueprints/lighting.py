"""在已完成的室内地板和屋盖之间布灯。坐标均为蓝图局部格。"""

from collections import defaultdict
from math import ceil
import struct

from sect_blueprints.columns import ROW
from sect_blueprints.court_routes import lift_cells

NEIGHBOURS = ((-1, 0), (1, 0), (0, -1), (0, 1))


def groups(points):
    remaining = set(points)
    for start in sorted(remaining):
        if start not in remaining:
            continue
        stack = [start]
        remaining.remove(start)
        cluster = []
        while stack:
            x, z = stack.pop()
            cluster.append((x, z))
            for dx, dz in NEIGHBOURS:
                other = x + dx, z + dz
                if other in remaining:
                    remaining.remove(other)
                    stack.append(other)
        yield cluster


def spaced_lamps(lamps, spacing):
    """短排取中间一盏，长排保留两端并均匀间隔。转角处也不能相邻。"""
    layers = defaultdict(set)
    for x, y, z in sorted(lamps):
        if (x, z) not in layers.get(y - 1, ()):
            layers[y].add((x, z))
    for y, layer in layers.items():
        for cluster in groups(layer):
            line = sorted(cluster)
            count = 1 + (len(line) - 1) // spacing
            chosen = []
            for i in range(count):
                index = round((len(line) - 1) * (i / (count - 1) if count > 1 else .5))
                x, z = line[index]
                if all(abs(x - u) + abs(z - v) >= spacing for u, v in chosen):
                    chosen.append((x, z))
                    yield x, y, z


def ceiling_bays(spec, runs, heights, rules):
    """只选同列有承重屋盖、层间为空、下方铺有室内地板的位置。"""
    mats = spec['form']['materials']
    floor = {i for i, mat in enumerate(mats) if not mat['landform'] and mat['state'] in rules['floors']}
    roof = {i for i, mat in enumerate(mats) if not mat['landform']
            and mat['state'].split('[')[0] in rules['ceilings']}
    excluded = {(x, z) for lift in spec['arena']['lifts'] for x, _, z in lift_cells(lift)[1]}
    air = next(i for i, mat in enumerate(mats) if mat['state'] == 'minecraft:air')
    width = spec['size'][0]
    levels = defaultdict(dict)
    previous = None
    for x, z, y, n, index in ROW.iter_unpack(runs):
        if previous is not None and (index in roof or index == air):
            u, v, foot, clear_to = previous
            if (u, v) == (x, z):
                # 山腹里的空段必须由蓝图明确凿空。山体之外，省略的格子本来就是空气。
                ground, = struct.unpack_from('<h', heights, (z * width + x) * 4)
                if clear_to >= y or clear_to > ground:
                    if index == air:
                        previous = x, z, foot, y + n
                        continue
                    if (x, z) not in excluded and y - foot > rules['minimum_floor_clearance']:
                        levels[foot][x, z] = y
        previous = (x, z, y + n, y + n) if index in floor else None
    return levels


def rooms(spec, levels):
    # 琳琅柜和经架所在的房间有明确的边界。外廊的灯不一定照得到隔墙后的室内。
    for site in [*spec['shelves'], spec['linlang']]:
        floor = site['reader'][1]
        x0, z0, x1, z1 = site['room']
        roofs = levels[floor]
        interior = {}
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                roof = roofs.pop((x, z), None)
                if roof is not None and x0 < x < x1 and z0 < z < z1:
                    interior[x, z] = roof
        if interior:
            yield floor, interior, [list(interior)], True
    for floor, roofs in sorted(levels.items()):
        yield floor, roofs, groups(roofs), False


def room_lights(spec, levels, sources, rules):
    spacing = rules['ceiling_spacing']
    reach = rules['block_light'] - rules['target_floor_light']
    for floor, roofs, areas, service in rooms(spec, levels):
        for bay in areas:
            # 间隔从室内的两侧对称收进；过窄的墙头、室外挑檐和零碎石阶不挂灯。
            xs, zs = zip(*bay)
            x0, z0 = min(xs), min(zs)
            width, depth = max(xs) - x0 + 1, max(zs) - z0 + 1
            if min(width, depth) < 3 or len(bay) < spacing:
                continue
            nx, nz = ceil(width / spacing), ceil(depth / spacing)
            tiles = defaultdict(list)
            for x, z in bay:
                tiles[(x - x0) * nx // width, (z - z0) * nz // depth].append((x, z))
            for (i, j), cells in sorted(tiles.items()):
                cx = x0 - .5 + (i + .5) * width / nx
                cz = z0 - .5 + (j + .5) * depth / nz
                x, z = min(cells, key=lambda p: (abs(p[0] - cx) + abs(p[1] - cz), p))
                roof = roofs[x, z]
                y = max(floor + rules['minimum_floor_clearance'], roof - rules['maximum_drop'] - 1)
                if y - floor > reach:
                    # 水下礼殿的穹顶高出地面四十余格，沿地坪嵌灯，避免垂下过长的铁链。
                    if not service:
                        continue
                    y, roof = floor - 1, None
                if any(abs(x-u) + abs(z-v) + abs(y-h) < spacing - rules['floor_spacing']
                       for u, h, v in sources):
                    continue
                sources.add((x, y, z))
                yield x, y, z, roof
