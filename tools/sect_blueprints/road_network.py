"""把宗门路网的中线放样到接地后的形制。坐标取脚面；同一列可以有桥、桥下路和洞廊。"""
from __future__ import annotations

from collections import defaultdict
from dataclasses import dataclass
import math

import numpy as np

DIRECTIONS = {(0, -1): 'north', (1, 0): 'east', (0, 1): 'south', (-1, 0): 'west'}
HALF = {'main': 4, 'branch': 2, 'path': 1}
AIR = 'minecraft:air'
WATER = 'minecraft:water'
OLD = {'minecraft:smooth_stone', 'minecraft:stone_brick_stairs'}
BASE_STONES = {'minecraft:sandstone', 'minecraft:polished_andesite'}
FLOORS = OLD | {'minecraft:spruce_planks', 'minecraft:spruce_stairs', 'minecraft:stone_bricks',
                'minecraft:cut_sandstone', 'minecraft:smooth_sandstone', 'minecraft:smooth_quartz',
                'minecraft:polished_deepslate', 'minecraft:polished_andesite', 'minecraft:dark_oak_planks',
                'minecraft:polished_granite', 'minecraft:polished_diorite', 'minecraft:deepslate_bricks',
                'minecraft:quartz_bricks', 'minecraft:red_terracotta', 'minecraft:tuff_bricks', 'minecraft:sandstone'}
HEADROOM = 5
BANK = 5
OPEN_CUT = 8


def flight(length, rise):
    """把高差收成整跑，先留转弯处的平地，再把剩余长度分给中途的歇脚台。"""
    if rise > length:
        raise ValueError(f'坡长 {length} 容不下 {rise} 级台阶')
    if not rise:
        return set()
    count = math.ceil(rise / 7)
    flats = length - rise
    landing = min(4, flats // (count + 1))
    margin = (flats - landing * (count - 1)) // 2
    edges = set()
    for i in range(count):
        start = i * rise // count
        stop = (i + 1) * rise // count
        edges.update(range(margin + i * landing + start, margin + i * landing + stop))
    return edges


def profile(nodes):
    """控制点之间按直线放样。已建廊桥的坡脚、坡顶也是控制点，保留门槛和原梁架的标高。"""
    line = [tuple(nodes[0])]
    for (x, y, z), (a, b, c) in zip(nodes, nodes[1:]):
        if (x == a) == (z == c):
            raise ValueError(f'中线需给出转角 {(x, y, z)} → {(a, b, c)}')
        n = abs(x - a) + abs(z - c)
        dx, dz = (a - x) // n, (c - z) // n
        edges = flight(n, abs(b - y))
        for i in range(n):
            if i in edges:
                y += 1 if b > y else -1
            line.append((x + (i + 1) * dx, y, z + (i + 1) * dz))
    return line


def stair(state, facing):
    return f'{state}[facing={facing},half=bottom,shape=straight,waterlogged=false]'


@dataclass(frozen=True)
class Tile:
    height: int
    state: str
    offset: int
    half: int
    station: int
    facing: str | None
    covered: bool
    priority: int

    @property
    def rim(self):
        return self.half > 1 and self.offset == self.half


class Network:
    def __init__(self, site, rooms):
        self.site = site
        self.paint = site.use
        self.columns = defaultdict(dict)
        self.lights = set()
        self.rails = set()
        self.foot = set()
        self.center = set()
        self.reserved = set(rooms.blocks)
        self.reserved.update(site.repaired)
        self.reserved.update(rooms.supports)
        self.reserved.update((x, y + 1, z) for x, y, z in rooms.carpets)
        for lift in site.spec['arena']['lifts']:
            for line in lift['approaches']:
                self.reserved.update(map(tuple, line))
        for k in ('lower', 'upper'):
            for lift in site.spec['arena']['lifts']:
                self.reserved.add(tuple(lift[k]))
        for fix in site.spec['furniture']:
            self.reserved.add(tuple(fix['position']))
        for fix in [site.spec['linlang'], *site.spec['shelves']]:
            self.reserved.add(tuple(fix['position']))
            self.reserved.add(tuple(fix['reader']))

    def offer(self, x, z, tile):
        s, y = self.site, tile.height
        if not s.inside(x, z) or s.field['weight'][z, x] < 250:
            return
        column = self.columns[x, z]
        near = [h for h, other in column.items()
                if abs(y - h) < (HEADROOM if tile.facing or other.facing else 3)]
        if any(column[h].priority >= tile.priority for h in near):
            return
        for h in near:
            del column[h]
        column[y] = tile

    def square(self, x, y, z, rx, rz):
        """压角石坪。两圈镶边在出入口断开，中央嵌与本宗石阶同色的菱花。"""
        for u in range(-rx, rx + 1):
            for v in range(-rz, rz + 1):
                d = min(rx - abs(u), rz - abs(v), rx + rz - abs(u) - abs(v) - 2)
                if d < 0:
                    continue
                ring = abs(u) + abs(v)
                name = 'kerb' if d == 0 else 'band' if d == 1 else 'pave'
                if min(rx, rz) >= 5 and ring <= 3:
                    name = ('mark', 'mark', 'band', 'kerb')[ring]
                self.offer(x + u, z + v, Tile(y, self.paint(name), int(d == 0) * 2, 2, -1,
                                               None, False, 35 if d < 2 else 55))

    def route(self, line, kind, covered=False, required=False):
        half = HALF[kind]
        facing = {}
        for a, b in zip(line, line[1:]):
            if a[1] != b[1]:
                lo, hi = (a, b) if a[1] < b[1] else (b, a)
                facing[hi] = DIRECTIONS[hi[0] - lo[0], hi[2] - lo[2]]
        self.center.update(line)
        for i, (x, y, z) in enumerate(line):
            point = x, y, z
            sides = {(abs(z - b[2]), abs(x - b[0])) for b in line[max(0, i-1):i] + line[i+1:i+2]}
            face = facing.get(point)
            if len(sides) == 2 and not face and not covered:
                self.square(x, y, z, half + 1, half + 1)
            for dx, dz in sorted(sides):
                for off in range(-half, half + 1):
                    u, v = x + dx * off, z + dz * off
                    dist = abs(off)
                    if required and dist <= 1:
                        self.foot.add((u, y, v))
                    name = self.site.lay(kind, i, off)
                    state = self.paint(name)
                    if face:
                        if dist == half and half > 1:
                            state = self.paint('kerb')
                        else:
                            state = stair(self.paint('stair'), face)
                    priority = 40 - 4 * dist + half
                    if face:
                        priority += 20
                    if dist == 0:
                        priority += 40
                    if required and dist <= 1:
                        priority += 70
                    self.offer(u, v, Tile(y, state, dist, half, i, face, covered, priority))
                if not covered and half > 1 and not face and 4 <= i < len(line) - 3 and i % 12 == 6:
                    for side in (-1, 1):
                        self.lights.add((x + side * dx * half, y, z + side * dz * half))

    def survey(self):
        s = self.site
        for pad in s.plan.get('squares', ()):
            self.square(*pad)
        for route in s.plan.get('routes', ()):
            self.route(profile(route['nodes']), route['kind'], route.get('gallery', False))
        approach = s.spec['approach']
        if not all((x, z) in s.deck for x, _, z in approach):
            self.route(list(map(tuple, approach)), 'branch', required=True)
        court = s.spec['arena']
        if 'court' in s.plan:
            path = profile(s.plan['court'])
            if path[0] != tuple(court['path'][0]) or path[-1] != tuple(court['door_path'][0]):
                raise ValueError('比试院支路没有接在原来的路口和院门')
            court['path'] = list(map(list, path))
        self.route(list(map(tuple, court['path'])), 'branch', required=True)

    def prepare(self):
        """只在指定门洞内开口。拆掉坡道改线后留下的旧石带，保留屋檐、楼板和水下廊壁。"""
        s = self.site
        self.air = s.code(AIR, True)
        self.stone = s.code(self.paint('wall'))
        self.edge = s.code(self.paint('kerb'))
        self.post = s.code(self.paint('post'))
        self.cap = s.code(self.paint('cap'))
        self.lamp = [s.code(f"{self.paint('lamp')}[facing=north,part={i},waterlogged=false]") for i in (0, 1)]
        for column in self.columns.values():
            for tile in column.values():
                s.code(tile.state)
                if tile.facing:
                    s.code(stair(self.paint('slope'), tile.facing))
        s.refresh()
        self.codes = {name: i for i, name in enumerate(s.names)}
        self.old = np.array([n.split('[')[0] in OLD for n in s.names])
        self.floor = np.array([n.split('[')[0] in FLOORS or n.startswith(('yuanxian:road_', 'yuanxian:manor_town_'))
                               for n in s.names])
        for x0, y0, z0, x1, y1, z1 in s.plan.get('openings', ()):
            for z in range(z0, z1 + 1):
                for x in range(x0, x1 + 1):
                    self.dig(x, z, y0, y1 + 1)
        for x0, y0, z0, x1, y1, z1 in s.plan.get('remove', ()):
            for z in range(z0, z1 + 1):
                for x in range(x0, x1 + 1):
                    for y in range(y0, y1 + 1):
                        if self.old[s.g[y, z, x]] and not s.solid(x, y + 1, z):
                            s.g[y, z, x] = 0

    def dig(self, x, z, start, end):
        s = self.site
        stop = max(start, min(end, s.h[z, x] + 1))
        s.g[start:stop, z, x] = self.air
        s.g[stop:end, z, x] = 0

    def supports_building(self, x, y, z):
        # 砂岩墙脚、磨制安山岩窗台和吊桥栏柱底座也用崖壁材料，按上方相接的构件区分。
        s = self.site
        if y + 3 >= s.H or s.names[s.g[y, z, x]] not in BASE_STONES:
            return False
        above = y + 1
        if s.names[s.g[above, z, x]] in BASE_STONES:
            above += 1
            # 门楣边框的两端各有一列三格高的包边。
            if s.names[s.g[above, z, x]] == 'minecraft:polished_andesite':
                above += 1
        # 桥下的石砖路基仍要给下方的楼梯留净空。
        code = s.g[above, z, x]
        return s.made(x, above, z) and (not self.floor[code] or s.names[code] in (
            'minecraft:smooth_sandstone', 'minecraft:polished_deepslate'))

    def available(self, x, z, tile):
        s, y = self.site, tile.height
        point = x, y, z
        under = s.g[y - 1, z, x]
        if point in self.reserved or (x, y - 1, z) in self.reserved or (x, y + 1, z) in self.reserved:
            return False
        if point in self.foot:
            return True
        if tile.covered and point not in self.center and not self.floor[under]:
            return False
        if s.made(x, y - 1, z) and not self.floor[under]:
            return False
        for h in (y, y + 1):
            if self.supports_building(x, h, z) or s.made(x, h, z) and not self.old[s.g[h, z, x]]:
                return False
        return True

    def carve(self):
        s = self.site
        self.paved = {}
        self.shoulders = {}
        for (x, z), column in self.columns.items():
            for y, tile in sorted(column.items()):
                if not self.available(x, z, tile):
                    continue
                base = s.g[y - 1, z, x]
                # 延伸外缘支路经过的极小权重过渡（最多五个单位）在桥脚收实。
                s.field['weight'][z, x] = 255
                level = s.h[z, x]
                grade = y - 1 - level
                shallow = not tile.covered and len(column) == 1 and -OPEN_CUT <= grade <= BANK
                desired = max(y + HEADROOM, level + 1) if shallow else y + HEADROOM
                top = min(s.H, desired, *(h - 1 for h in column if h > y))
                clear_to = y + 3 if (x, y, z) in self.foot else y + 2
                for h in range(clear_to, top):
                    if ((x, h, z) in self.reserved or self.supports_building(x, h, z)
                            or s.made(x, h, z) and not self.old[s.g[h, z, x]]):
                        top = h
                        break
                if (shallow and top == desired and s.names[base] != WATER
                        and not any(s.names[c] == WATER for c in s.g[min(level, y - 1):max(level, y - 1) + 1, z, x])):
                    s.h[z, x] = y - 1
                    self.shoulders[x, z] = y - 1
                self.dig(x, z, y, top)
                s.g[y - 1, z, x] = self.codes[tile.state]
                self.paved[x, y, z] = tile
                if top == y + HEADROOM and not tile.covered and top < s.H:
                    self.vault(x, y, z, tile)

    def vault(self, x, y, z, tile):
        """深挖段的拱顶收口；仅包覆已有岩土，不在敞开的路面上另起顶棚。"""
        s = self.site
        top = y + HEADROOM
        if not s.solid(x, top, z) or not s.earth[s.g[top, z, x]] or self.supports_building(x, top, z):
            return
        rib = tile.station >= 0 and tile.station % 8 == 0
        s.g[top, z, x] = self.edge if rib else self.stone
        if tile.rim or rib:
            s.g[top - 1, z, x] = self.post if rib else self.stone
        if tile.rim and rib:
            s.g[top - 2, z, x] = self.edge

    def verge(self):
        """缓坡接回地表。落差太大的边缘砌护坡，给桥下和崖下的道路留净空。"""
        s = self.site
        bank = {}
        for (x, z), level in self.shoulders.items():
            for dx, dz in DIRECTIONS:
                for d in range(1, BANK + 1):
                    u, v = x + dx * d, z + dz * d
                    if (u, v) in self.columns or not s.inside(u, v) or s.field['weight'][v, u] != 255:
                        break
                    if (u, v) not in bank or d < bank[u, v][0]:
                        bank[u, v] = d, level
        for (x, z), (d, level) in bank.items():
            h = int(s.h[z, x])
            if h == level or s.busy(x, z):
                continue
            if abs(h - level) <= BANK:
                target = level + round((h - level) * (d - 1) / BANK)
                s.g[min(h, target):max(h, target) + 1, z, x] = 0
                s.h[z, x] = target
        for (x, y, z), tile in self.paved.items():
            if tile.covered:
                continue
            self.foundation(x, y, z, tile)
            for dx, dz in DIRECTIONS:
                u, v = x + dx, z + dz
                if (u, v) in self.columns or not s.inside(u, v) or s.field['weight'][v, u] != 255:
                    continue
                h = int(s.h[v, u])
                if h < y + 2:
                    continue
                coping = min(h, y + OPEN_CUT - 1)
                for k in range(y - 1, coping + 1):
                    if s.solid(u, k, v) and s.earth[s.g[k, v, u]]:
                        s.g[k, v, u] = self.edge if k == coping else self.stone

    def foundation(self, x, y, z, tile):
        s = self.site
        # 洞顶下、桥上和桥下允许不同方向的通行，桥墩只落在没有下层路的列。
        if len(self.columns[x, z]) > 1:
            return
        depth = 2
        pier = False
        if (x, z) in self.shoulders:
            neighbour = min(s.h[z, x], *(s.h[z + dz, x + dx] for dx, dz in DIRECTIONS
                                         if s.inside(x + dx, z + dz)))
            depth = min(BANK + 2, max(2, y - neighbour))
        elif tile.station < 0:
            depth = 2 if tile.rim else 4
        else:
            # 桥跨收成台阶拱，云阙悬廊随浮岛挑出；水桥和山桥的墩脚一直落到实地。
            end = min(tile.station % 12, 11 - tile.station % 12)
            if not tile.rim:
                depth += max(0, 3 - end)
            if end == 0 and tile.offset in (tile.half - 2, tile.half - 1) and s.plan['palette'] != '云阙':
                pier = True
                depth = y
        for h in range(y - 2, max(0, y - depth - 1), -1):
            c = s.g[h, z, x]
            if c == self.air or s.made(x, h, z) or (x, h, z) in self.reserved:
                break
            if h < y - 3 and s.solid(x, h, z) and (x, z) not in self.shoulders:
                break
            s.g[h, z, x] = self.edge if pier and h == y - 5 else self.stone

    def trim(self):
        s = self.site
        lit = set()
        for (x, y, z), tile in self.paved.items():
            p = x, y, z
            if (not tile.rim or tile.covered or p in self.center or p in self.foot or p in self.reserved
                    or not all(not s.solid(x, j, z) for j in range(y, y + 3))):
                continue
            adjacent = [(x + dx, z + dz) for dx, dz in DIRECTIONS if s.inside(x + dx, z + dz)]
            if any((u, y, v) in self.center and (u, y, v) not in self.paved for u, v in adjacent):
                continue
            exposed = [(u, v) for u, v in adjacent if not any((u, y + dy, v) in self.paved for dy in (-1, 0, 1))]
            if not exposed:
                continue
            if tile.facing:
                s.g[y, z, x] = self.codes[stair(self.paint('slope'), tile.facing)]
                continue
            if (x, y + 1, z) in self.reserved:
                continue
            if p in self.lights and not any(s.made(x, h, z) for h in range(y + 3, min(s.H, y + 14))):
                s.g[y:y + 2, z, x] = self.lamp
                lit.add(p)
            elif any(not any(s.solid(u, j, v) for j in range(y - 3, y)) for u, v in exposed):
                self.rails.add(p)
                if tile.station % 6 == 0:
                    s.g[y:y + 2, z, x] = self.post, self.cap
        railing = {}
        for x, y, z in sorted(self.rails):
            if s.g[y, z, x] == self.post:
                continue
            arms = []
            for (dx, dz), name in DIRECTIONS.items():
                u, v = x + dx, z + dz
                if (u, y, v) in self.rails or (u, y, v) in lit or s.full(u, y, v):
                    arms.append(name)
            up = set(arms) not in ({'east', 'west'}, {'north', 'south'})
            states = {name: 'low' if name in arms else 'none' for name in DIRECTIONS.values()}
            states.update(up=str(up).lower(), waterlogged='false')
            state = self.paint('rail') + '[' + ','.join(f'{k}={v}' for k, v in sorted(states.items())) + ']'
            railing[x, y, z] = s.code(state)
        for (x, y, z), code in railing.items():
            s.g[y, z, x] = code
        s.refresh()

    def build(self):
        self.survey()
        self.prepare()
        self.carve()
        self.verge()
        self.trim()
