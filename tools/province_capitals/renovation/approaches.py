"""将落在原地表的巷尾接到可步行街面，不改变房屋和已经砌好的梯段。"""

from heapq import heappop, heappush

import numpy as np

from province_capitals.blueprint_plan import road_surfaces
from . import checks, steps
from .access import COST, DESIGN, DIRECTIONS
from .terrain import STONE


def terrain_mask(w):
    """只在露天土石和铺地上补短坡，保留树池、门槛、建筑、街道和细木作。"""
    z, x = np.indices(w.ground.shape)
    materials = set(steps.materials()['slab'])
    materials.update(
        'minecraft:' + name
        for name in (
            'air',
            'grass_block',
            'dirt',
            'gravel',
            'sand',
            'mud',
            'sandstone',
            'smooth_sandstone',
            'terracotta',
            'orange_terracotta',
            'tuff',
            'polished_blackstone',
            'polished_blackstone_bricks',
            'snow_block',
        )
    )
    materials.update(
        'yuanxian:manor_' + w.city['region_id'] + '_' + suffix for suffix in ('earth', 'stone', 'paving')
    )
    ground = np.array([state.partition('[')[0] in materials for state in w.states])
    free = ground[w.blocks[w.ground, z, x]] & (w.street < 0)
    for offset in range(1, DESIGN['landing_depth'] + 4):
        free &= w.blocks[w.ground + offset, z, x] == 0
    for row in w.city['buildings']:
        a, _, b = row['bounds']['min']
        A, _, B = row['bounds']['max']
        free[b : B + 1, a : A + 1] = False
    return free


def connection(w, points, free, walk, visited):
    """以半格为单位搜索，和普通铺路一样优先少动土。每一步最多升降半格。"""
    x, feet, z = points[-1]
    y = feet - 1
    first = x, 2 * y - int('type=bottom' in w.states[w.blocks[y, z, x]]), z
    landing = w.treads.get((x, z), (0, ''))[1]
    forward = DIRECTIONS[landing.split('facing=')[1].split(',')[0]] if '_stairs[' in landing else None
    via = {first: (None, False)}
    used = {first: frozenset((u, v) for u, _, v in points)}
    costs = {first: 0}
    queue = [(0, first)]
    while queue:
        cost, p = heappop(queue)
        if cost != costs[p]:
            continue
        x, h, z = p
        y = (h + 1) // 2
        if visited[y, z, x] and not via[p][1]:
            path = []
            while p != first:
                previous, edit = via[p]
                path.append((*p, edit))
                p = previous
            return path[::-1]
        for dx, dz in DIRECTIONS.values():
            if p == first and forward and (dx, dz) != forward:
                continue
            u, v = x + dx, z + dz
            if not (0 < u < w.w - 1 and 0 < v < w.d - 1) or (u, v) in used[p]:
                continue
            for level in (h, h - 1, h + 1):
                if p == first and forward and level != h:
                    continue
                q = u, level, v
                top = (level + 1) // 2
                if not 0 < top < w.h - 3:
                    continue
                state = w.states[w.blocks[top, v, u]]
                edit = not (walk[top, v, u] and 2 * top - int('type=bottom' in state) == level)
                change = abs(top - int(w.ground[v, u]))
                limit = DESIGN['bridge_gap'] - 1 if p == first and forward else DESIGN['landing_depth']
                if edit and (not free[v, u] or change > limit):
                    continue
                if not edit and top < y and w.blocks[y + 2, v, u]:
                    continue
                if top > y and not via[p][1] and w.blocks[top + 2, z, x]:
                    continue
                price = cost + COST['step'] + COST['grade'] * abs(h - level)
                if edit:
                    price += COST['earthwork'] * (1 + change)
                if price < costs.get(q, float('inf')):
                    costs[q] = price
                    via[q] = p, edit
                    used[q] = used[p] | {(u, v)}
                    heappush(queue, (price, q))
    raise ValueError(('巷尾没有可用接坡', w.city['region_id'], points[-1]))


def connect(w):
    """有些吊脚楼原稿只走到河岸。市集和景观全部落位后，再接通被地形隔开的巷尾。"""
    walk, feet = checks.walking_space(w)
    visited = checks.reachable(w, walk, feet, walking=True)
    free = terrain_mask(w) & ~visited.any(axis=0)
    material = road_surfaces.settings()['profiles'][w.city['region_id']]['lane']
    for path in w.city['access_paths']:
        x, y, z = path['points'][-1]
        if visited[y - 1, z, x]:
            continue
        link = connection(w, path['points'], free, walk, visited)
        for u, level, v, edit in link:
            h = (level + 1) // 2
            if edit or (free[v, u] and h == w.ground[v, u]):
                old = int(w.ground[v, u])
                w.blocks[min(h, old) : max(h, old) + 1, v, u] = 0
                w.blocks[old:h, v, u] = w.code(STONE)
                w.ground[v, u] = min(h, old)
                state = steps.tread(material) if level % 2 else material
                w.set(u, h, v, state)
                if level % 2:
                    w.treads[u, v] = h, state
                walk[:, v, u] = False
                walk[h, v, u] = True
            free[v, u] = False
            w.walkways[u, v] = h + 1
            if w.street[v, u] < 0:
                w.street[v, u] = h
            visited[h, v, u] = True
            path['points'].append([u, h + 1, v])
        path['length'] = len(path['points']) - 1
