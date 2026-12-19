"""先在通行轴线上定半格标高，再把踏面整排铺到路肩。高度 2*y 表示 y 层整砖。"""

from collections import defaultdict
from functools import lru_cache
from heapq import heapify, heappop, heappush
from itertools import groupby
import json

from .access import DESIGN, DIRECTIONS, FACING
from .terrain import ROOT, STONE, PAVE


@lru_cache(maxsize=1)
def materials():
    style = json.loads((ROOT / 'config/roads/prototype.json').read_text())['style']
    return {
        kind: {spec['full']: 'yuanxian:' + spec['id'] for spec in style[family]}
        for kind, family in [('slab', 'slabs'), ('stairs', 'stairs')]
    }


def tread(full, direction=None):
    kind = 'stairs' if direction else 'slab'
    if full.endswith('_planks'):
        block = full.removesuffix('_planks') + '_' + kind
    elif full == 'minecraft:polished_blackstone_bricks':
        block = 'minecraft:polished_blackstone_brick_' + kind
    else:
        block = materials()[kind][full]
    if direction:
        return f'{block}[facing={FACING[direction]},half=bottom,shape=straight,waterlogged=false]'
    return f'{block}[type=bottom,waterlogged=false]'


def axis(points, index, radius):
    """按一段路的走向取横断面。中心线只偏一格时不随之反复转向。"""
    a = points[max(0, index - radius)]
    b = points[min(len(points) - 1, index + radius)]
    return 0 if abs(b[0] - a[0]) > abs(b[2] - a[2]) else 2


def sections(points, width):
    """横排优先，沿行进方向只在端头和转角补空格。"""
    offsets = range(1 + width // 2 - width, width // 2 + 1)
    strip = {}
    for i, (x, y, z) in enumerate(points):
        along = axis(points, i, max(2, width // 2))
        for dx in offsets:
            for dz in offsets:
                key = x + dx, z + dz
                rank = (abs(dx), abs(dz)) if along == 0 else (abs(dz), abs(dx))
                if key not in strip or rank < strip[key][0]:
                    strip[key] = rank, y, i
    return strip


def passes(w):
    """道路点记承托层，接巷清单记脚底。门巷末级也参加同一次标高计算。"""
    for road in w.route_rows:
        yield road['points'], road['width'], 0
    for road in getattr(w, 'gate_approaches', ()):
        yield road['points'], road['width'], 0
    if hasattr(w, 'parcel_approach'):
        yield w.parcel_approach, DESIGN['lane_width'], 0
    for path in w.city.get('access_paths', ()):
        yield path['points'], DESIGN['lane_width'], 1


def direction(a, b):
    return b[0] - a[0], b[1] - a[1]


def network(routes):
    heights = {}
    edges = defaultdict(dict)
    landings = set()
    runs = []
    for points, width, feet in routes:
        path = [(x, z) for x, _, z in points]
        for x, y, z in points:
            heights.setdefault((x, z), 2 * (y - feet))
        if feet:
            landings.update((path[0], path[-1]))
        for a, b in zip(path, path[1:]):
            if a != b:
                edges[a][b] = edges[b][a] = 1

        def slope(i):
            a, b = path[i], path[i + 1]
            delta = heights[b] - heights[a]
            step = direction(a, b)
            return (step, delta) if abs(delta) == 2 and step in FACING else None

        for key, indices in groupby(range(len(path) - 1), slope):
            group = list(indices)
            if key and len(group) >= 2:
                row = path[group[0] : group[-1] + 2]
                runs.append((row if key[1] > 0 else row[::-1], width))
    return heights, edges, landings, runs


def envelope(seeds, edges):
    """从所有控制点同时放坡，交叉点只有一个标高，不依赖各道路的绘制顺序。"""
    values = dict(seeds)
    queue = [(level, p) for p, level in seeds.items()]
    heapify(queue)
    while queue:
        y, p = heappop(queue)
        if y != values[p]:
            continue
        for q, step in edges.get(p, {}).items():
            if y + step < values.get(q, float('inf')):
                values[q] = y + step
                heappush(queue, (y + step, q))
    return values


def section(p, step, side):
    x, z = p
    dx, dz = step
    return x + dz * side, z - dx * side


def flight_strip(w, path, heights, step, offsets, blocked, flights):
    border = DESIGN['flight_border']
    strip = {}
    for p in path:
        y = heights[p] // 2
        for side in offsets:
            q = section(p, step, side)
            x, z = q
            if not (0 <= x < w.w and 0 <= z < w.d) or blocked[z, x] or q in flights:
                return None
            if q in heights and heights[q] != heights[p]:
                return None
            if q not in heights and w.blocks[max(y, int(w.ground[z, x])) + 1 : y + 3, z, x].any():
                return None
            stair = p != path[0] and offsets.start + border <= side < offsets.stop - border
            strip[q] = y, step if stair else None, p
    return strip


def plan_flights(w, runs, heights, edges, blocked):
    """只允许直线连续爬升且能同时施工两道封边的梯段。空间不足则由半格标高场延长坡道。"""
    border = DESIGN['flight_border']
    minimum = DESIGN['minimum_flight_width']
    fixed = {}
    flights = {}
    for path, width in runs:
        # 另一条通行轴线经过坡口时必须从平台通过，不能横穿直梯。
        if any(len(edges[p]) > 2 for p in path[1:-1]):
            continue
        step = direction(path[0], path[1])
        span = max(minimum + 2 * border, width)
        for shift in (0, -1, 1):
            offsets = range(1 + span // 2 - span + shift, span // 2 + 1 + shift)
            strip = flight_strip(w, path, heights, step, offsets, blocked, flights)
            if not strip:
                continue
            flights.update(strip)
            for p in path:
                fixed[p] = heights[p]
            for a, b in zip(path, path[1:]):
                edges[a][b] = edges[b][a] = 2
            break
    return flights, fixed


def levels(w, routes, blocked):
    heights, edges, landings, runs = network(routes)
    flights, fixed = plan_flights(w, runs, heights, edges, blocked)
    fixed.update((p, heights[p]) for p in landings)
    for gate in w.city.get('city_gates', ()):
        x, feet, z = gate['door']
        for p in heights:
            if abs(p[0] - x) <= 2 and abs(p[1] - z) <= 3 and heights[p] == 2 * (feet - 1):
                fixed[p] = heights[p]
    # 直角和岔口尽量留整块平台。对角微弯仍可沿长轴以半格爬坡。
    floor = envelope({p: -y for p, y in fixed.items()}, edges)
    ceiling = envelope(fixed, edges)
    for p, links in edges.items():
        if p in fixed:
            continue
        directions = {direction(p, q) for q in links}
        turn = (
            len(directions) == 2
            and directions <= FACING.keys()
            and not any((-x, -z) in directions for x, z in directions)
        )
        if turn or len(links) > 2:
            for q in links:
                if (
                    q not in fixed
                    and heights[q] == heights[p]
                    and max(-floor.get(p, 0), -floor.get(q, 0))
                    <= min(ceiling.get(p, w.h * 2), ceiling.get(q, w.h * 2))
                ):
                    edges[p][q] = edges[q][p] = 0
    upper = envelope(heights, edges)
    lower = envelope({p: -y for p, y in heights.items()}, edges)
    floor = envelope({p: -y for p, y in fixed.items()}, edges)
    ceiling = envelope(fixed, edges)
    fitted = {}
    for p in heights:
        low = -floor.get(p, 0)
        high = ceiling.get(p, w.h * 2)
        if low > high:
            raise ValueError(('街坡控制点间距不足', w.city['region_id'], p, low, high))
        fitted[p] = max(low, min(high, (upper[p] - lower[p]) // 2))
    return fitted, flights


def project(routes, levels, deck):
    """只把通行断面的高度传到同一路幅内。不沿广场边缘逐格找低邻。"""
    result = {}
    for points, width, feet in routes:
        for (x, z), (rank, y, index) in sections(points, width).items():
            if not (0 <= z < deck.shape[0] and 0 <= x < deck.shape[1]):
                continue
            old = int(deck[z, x])
            if old < 0 or abs(old - y + feet) > 1:
                continue
            a, _, b = points[index]
            if (x, z) not in result or rank < result[x, z][0]:
                result[x, z] = rank, levels[a, b]
    return {p: h for p, (_, h) in result.items()}


def open_corners(points, deck, blocked):
    """斜向变层实际需要经过两个正交格，转向格沿低侧接半砖，避免把它算成一级直梯。"""
    path = [points[0]]
    for a, b in zip(points, points[1:]):
        x, y, z = a
        u, h, v = b
        if x != u and z != v and y != h:
            for i, j in ((x, v), (u, z)):
                if deck[j, i] >= 0 and not blocked[j, i] and abs(int(deck[j, i]) - y) <= 1:
                    path.append([i, y, j])
                    break
        path.append(b)
    # 微弯处若两排直梯刚好从偏移格开始，将横移提前一排，让人在整砖上转弯。
    for _ in range(2):
        aligned = []
        for i, (x, y, z) in enumerate(path):
            if aligned and i + 2 < len(path):
                u, h, v = path[i + 1]
                dx, dz = u - x, v - z
                if (dx, dz) in FACING and h == y - 1 and path[i + 2] == [u + dx, h - 1, v + dz]:
                    landing = [x - dx, y, z - dz]
                    ax, ay, az = aligned[-1]
                    inside = 0 <= x - dx < deck.shape[1] and 0 <= z - dz < deck.shape[0]
                    if (
                        inside
                        and ay == y
                        and (ax, az) != (x - dx, z - dz)
                        and not blocked[z - dz, x - dx]
                        and deck[z - dz, x - dx] >= 0
                    ):
                        if (ax - x) * dx + (az - z) * dz == 0:
                            aligned.pop()
                        aligned.append(landing)
            aligned.append([x, y, z])
        path = aligned[::-1]
    points[:] = path


def finish(w, deck, profile, blocked):
    for road in getattr(w, 'gate_approaches', ()):
        radius = road['width'] // 2
        for x, y, z in road['points']:
            deck[z, x - radius : x + radius + 1] = y
            blocked[z, x - radius : x + radius + 1] = False
    for road in w.route_rows:
        open_corners(road['points'], deck, blocked)
    routes = list(passes(w))
    fitted, flights = levels(w, routes, blocked)
    paving = project(routes, fitted, deck)
    paving.update(fitted)
    paving.update({p: 2 * y for p, (y, _, _) in flights.items()})
    for points, _, feet in routes:
        for i, (x, _, z) in enumerate(points):
            points[i] = [x, (paving[x, z] + 1) // 2 + feet, z]
    old = deck.copy()
    flight_surface = {
        p: w.states[w.blocks[y, z, x]].partition('[')[0] for p, (y, _, (x, z)) in flights.items()
    }
    for (x, z), height in paving.items():
        deck[z, x] = (height + 1) // 2
    w.treads = {}
    special = getattr(w, 'frontage_paving', {})
    for (x, z), height in paving.items():
        y = int(deck[z, x])
        prev = int(old[z, x])
        ground = int(w.ground[z, x])
        if prev < 0:
            prev = ground
        original = flight_surface.get((x, z), w.states[w.blocks[prev, z, x]].partition('[')[0])
        bridge = original.endswith('_planks') or original == 'minecraft:polished_blackstone_bricks'
        outer = any(
            not (0 <= x + dx < w.w and 0 <= z + dz < w.d) or deck[z + dz, x + dx] < 0
            for dx, dz in DIRECTIONS.values()
        )
        material = profile['shoulder' if outer else 'main']
        if bridge:
            material = original
        elif original == PAVE and hasattr(w, 'bridge_landings') and w.bridge_landings[z, x]:
            material = PAVE
        elif (x, z) in w.walkways and original in (profile['lane'], profile['civic']):
            material = original
        elif (x, z) in special:
            material = profile['main']
        step = flights[x, z][1] if (x, z) in flights else None
        cap = (
            (x, z) in flights
            and not step
            and any(
                (x + dx, z + dz) in flights and flights[x + dx, z + dz][1] and flights[x + dx, z + dz][0] == y
                for dx, dz in DIRECTIONS.values()
            )
        )
        if cap:
            material = profile['shoulder']
        state = tread(material, step) if height % 2 or step else material
        if state != material or cap:
            w.treads[x, z] = y, state
        if (x, z) in special:
            special[x, z] = y, state
        if (x, z) in w.walkways:
            w.walkways[x, z] = y + 1
        if prev > y:
            w.blocks[y + 1 : prev + 1, z, x] = 0
            w.ground[z, x] = min(ground, y)
        if not bridge and y > ground:
            w.blocks[ground:y, z, x] = w.code(STONE)
        w.set(x, y, z, state)
    # 完整石基向下接到外露面的底部。保留水下桥孔和原有地下空间。
    for x, z in paving:
        y = int(deck[z, x])
        if y > int(w.ground[z, x]) + DESIGN['bridge_gap'] or '_planks' in w.states[w.blocks[y, z, x]]:
            continue
        bottom = min(
            (
                int(w.ground[z + dz, x + dx])
                for dx, dz in DIRECTIONS.values()
                if 0 <= x + dx < w.w and 0 <= z + dz < w.d and deck[z + dz, x + dx] < 0
            ),
            default=y,
        )
        for h in range(bottom + 1, y):
            if w.states[w.blocks[h, z, x]] in (
                'minecraft:air',
                'minecraft:dirt',
                'minecraft:grass_block',
                'minecraft:gravel',
            ):
                w.set(x, h, z, STONE)
