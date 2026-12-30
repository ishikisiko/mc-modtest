"""给已接地的宗门铺路：拆掉旧路，修整地面，再铺路面、石阶、挡墙、栏杆和灯。

走向和用料在 blueprints/sects/roads/<布局>.json，坐标都用布局坐标，feet 是站立高度。
由 grounding.py 在接地后调用。单独重铺时，--source 应指向尚未铺路的接地形制。
"""
from __future__ import annotations

import argparse
from copy import deepcopy
import gzip
import hashlib
import json
from pathlib import Path
import sys

import numpy as np

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'tools'))
from sect_blueprints.road_network import HALF, Network
from sect_blueprints.routines import Walks, furnished, load_assets, route

FIELD = np.dtype([('height', '<i2'), ('weight', 'u1'), ('surface', 'u1')])
EARTH = {'minecraft:' + k for k in ('stone', 'sandstone', 'andesite', 'deepslate', 'grass_block', 'dirt', 'moss_block')}
AIR, WATER = 'minecraft:air', 'minecraft:water'
STEP = {'south': (0, 1), 'north': (0, -1), 'east': (1, 0), 'west': (-1, 0)}
SIDES = tuple(STEP.values())
REACH = 9           # 路旁修整地面的宽度
FALL = 3            # 路边落差到这么多就砌墙、设栏杆
CUT = 4             # 山坡比路面高出这么多就砌护坡


class Site:
    def __init__(self, folder, plan):
        self.folder, self.plan = folder, plan
        self.spec = json.loads((folder / 'form.json').read_text())
        self.W, _, self.D = self.spec['size']
        self.field = np.frombuffer(gzip.decompress((folder / 'terrain.bin.gz').read_bytes()), FIELD).reshape(self.D, self.W).copy()
        runs = np.frombuffer(gzip.decompress((folder / 'form.bin.gz').read_bytes()), '<u2').reshape(-1, 5).astype(int)
        self.mats = self.spec['form']['materials']
        self.indices = {(m['state'], m['landform']): i for i, m in enumerate(self.mats, 1)}
        self.H = int(max((runs[:, 2] + runs[:, 3]).max(), self.field['height'].max())) + 24
        self.g = np.zeros((self.H, self.D, self.W), np.uint16)      # 0 表示没有分段：地表以下是石头，以上是空气
        for x, z, y, n, k in runs.tolist():
            self.g[y:y + n, z, x] = k + 1
        self.h = self.field['height'].astype(int)
        self.old = self.g.copy(), self.h.copy()
        self.repaired = {}
        self.deck = {}          # (x, z) → [feet, 路面方块, 种类]
        self.over = {}          # (x, z) → 路面以上的方块
        self.lamps, self.faced = [], {}

    # 材质
    def code(self, state, land=False):
        key = state, land
        if key not in self.indices:
            self.mats.append({'state': state, 'landform': land})
            self.indices[key] = len(self.mats)
        return self.indices[key]

    def use(self, name):
        return self.plan['stone'][name]

    def refresh(self):
        self.names = np.array([''] + [m['state'] for m in self.mats])
        self.land = np.array([True] + [m['landform'] for m in self.mats])
        self.void = np.array([False] + [m['state'] in (AIR, WATER) for m in self.mats])
        # 崖壁里的磨制安山岩是岩脉，按岩土处理
        self.earth = np.array([True] + [m['state'] in EARTH and m['landform'] or m['state'] == 'minecraft:polished_andesite' for m in self.mats])

    def solid(self, x, y, z):
        c = self.g[y, z, x]
        return y <= self.h[z, x] if c == 0 else not self.void[c]

    def made(self, x, y, z):
        """这一格是不是建筑（不含空气、水和岩土）。"""
        c = self.g[y, z, x]
        return c != 0 and not self.void[c] and not self.earth[c]

    def inside(self, x, z):
        return 0 <= x < self.W and 0 <= z < self.D

    def top(self, x, z, feet, up=8):
        """路边这一列在 feet 附近的地面高度（站立高度）。"""
        y = min(feet + up, self.H - 2)
        while y > 0 and not (self.solid(x, y, z) and not self.solid(x, y + 1, z)):
            y -= 1
        return y + 1

    # 旧路
    def clear(self):
        gone = np.zeros((self.D, self.W), bool)
        for x0, y0, z0, x1, y1, z1 in self.plan.get('clear', ()):
            box = self.g[y0:y1 + 1, z0:z1 + 1, x0:x1 + 1]
            hit = ~self.earth[box] & (box != 0)
            box[hit] = 0
            gone[z0:z1 + 1, x0:x1 + 1] |= hit.any(0)
        for a, b in self.plan.get('move', ()):
            self.g[b[1], b[2], b[0]], self.g[a[1], a[2], a[0]] = self.g[a[1], a[2], a[0]], 0
        paving = np.array([n.split('[')[0] in ('minecraft:smooth_stone', 'minecraft:stone_brick_stairs') for n in self.names])
        for x0, z0, x1, z1, y0, y1 in self.plan['old_roads']:
            for y in range(y0, y1 + 1):
                box, above = (self.g[y + k, z0:z1 + 1, x0:x1 + 1] for k in (0, 1))
                open_air = np.where(above == 0, self.h[z0:z1 + 1, x0:x1 + 1] < y + 1, self.void[above])
                hit = paving[box] & open_air
                box[hit] = 0
                gone[z0:z1 + 1, x0:x1 + 1] |= hit
        self.heal(gone)

    def heal(self, gone):
        """旧路挖出的沟和垫出的埂，按两侧地面补平。"""
        near = gone.copy()
        for _ in range(3):
            p = np.pad(near, 1)
            near = p[1:-1, 1:-1] | p[2:, 1:-1] | p[:-2, 1:-1] | p[1:-1, 2:] | p[1:-1, :-2]
        cells = [(z, x) for z, x in np.argwhere(near).tolist() if not self.busy(x, z)]
        free = np.zeros((self.D, self.W), bool)
        if cells:
            free[tuple(np.array(cells).T)] = True
        a = self.h.astype(float)
        a[free] = np.nan
        for _ in range(40):
            hole = np.isnan(a)
            if not hole.any():
                break
            p = np.pad(a, 1, constant_values=np.nan)
            with np.errstate(all='ignore'):
                near4 = np.stack([p[:-2, 1:-1], p[2:, 1:-1], p[1:-1, :-2], p[1:-1, 2:]])
                count = (~np.isnan(near4)).sum(0)
                fill = np.nansum(near4, 0) / np.maximum(count, 1)
            a[hole & (count > 0)] = fill[hole & (count > 0)]
        for _ in range(120):
            p = np.pad(a, 1, 'edge')
            a = np.where(free, (p[:-2, 1:-1] + p[2:, 1:-1] + p[1:-1, :-2] + p[1:-1, 2:]) / 4, a)
        for z, x in cells:
            self.ground(x, z, int(np.floor(a[z, x] + .5)))

    def busy(self, x, z):
        """建筑脚下和水面不动。"""
        y = int(self.h[z, x])
        for k in range(max(0, y - 2), min(self.H, y + 7)):
            c = self.g[k, z, x]
            if c and (self.names[c] == WATER or self.made(x, k, z)):
                return True
        return False

    def ground(self, x, z, level):
        """把一列地面改到 level，清掉挡在中间的岩土分段。"""
        level = max(1, level)
        old = int(self.h[z, x])
        col = self.g[:, z, x]
        lo, hi = max(0, min(old, level) - 5), self.H
        part = col[lo:hi]
        part[self.earth[part] & (part != 0)] = 0
        below = col[:level + 1]
        below[(below != 0) & self.void[below]] = 0
        above = col[level + 1:]
        above[(above != 0) & self.void[above]] = 0
        self.h[z, x] = level

    # 路面
    def put(self, x, z, feet, state, kind):
        self.deck[x, z] = [feet, state, kind]
        self.over.pop((x, z), None)

    def pads(self):
        for pad in self.plan['pads']:
            x0, z0, x1, z1 = pad['box']
            cx, cz = (x0 + x1) / 2, (z0 + z1) / 2
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    ring = min(x - x0, x1 - x, z - z0, z1 - z)
                    dx, dz = abs(x - cx), abs(z - cz)
                    name = 'pave'
                    if ring == 0:
                        name = 'kerb'
                    elif ring == 1:
                        name = 'band'
                    elif pad.get('grid') and (int(x - x0) % pad['grid'] == 1 or int(z - z0) % pad['grid'] == 1):
                        name = 'band'
                    r = pad.get('rose', 0)
                    if r and dx + dz <= r:
                        name = 'mark' if dx + dz == 0 else 'kerb' if dx + dz == r else 'mark' if dx + dz == 1 else 'band'
                    self.put(x, z, pad['feet'], self.use(name), 'pave')
            for x, z in pad.get('lamps', ()):
                self.lamps.append((x, z, 'deck'))

    def ways(self):
        for way in self.plan['ways']:
            (x0, z0), (x1, z1) = way['from'], way['to']
            half = HALF[way['kind']]
            along_x = z0 == z1 and way.get('axis') != 'z'
            if not along_x and x0 != x1:
                raise ValueError(f'道路须横平竖直 {way}')
            a, b = sorted((x0, x1) if along_x else (z0, z1))
            for s in range(a, b + 1):
                for u in range(-half, half + 1):
                    x, z = (s, z0 + u) if along_x else (x0 + u, s)
                    name = self.lay(way['kind'], s, u)
                    was = self.deck.get((x, z))
                    if was and was[2] == 'pave' and abs(u) == half and way['kind'] != 'path':
                        continue        # 路口沿用平台的铺法
                    self.put(x, z, way['feet'], self.use(name), 'pave')
            gap = way.get('lamps')
            if gap:
                for i, s in enumerate(range(a + way.get('first', 4), b - 1, gap)):
                    sides = (-1, 1) if way['kind'] == 'main' else ((-1, 1)[i % 2],)
                    for side in sides:
                        u = side * (half + 1)
                        self.lamps.append((*((s, z0 + u) if along_x else (x0 + u, s)), way['feet']))

    def lay(self, kind, s, u):
        u = abs(u)
        if kind == 'main':
            if u == 4:
                return 'kerb'
            if u == 3:
                return 'band'
            style = self.plan['palette']
            if style == '照月':
                return 'band' if (s - u) % 12 in (0, 3) else 'pave'
            if style == '云阙':
                return 'band' if abs(s % 16 - 8) + u == 2 else 'pave'
            if style == '松崖':
                return 'band' if s % 14 in (0, 2) else 'pave'
            return 'band' if s % 12 == 0 else 'pave'
        if kind == 'branch':
            return 'kerb' if u == 2 else 'band' if s % 9 == 0 else 'pave'
        return 'band'

    def flights(self):
        for way in self.plan['flights']:
            (x, z), feet, (dx, dz) = way['from'], way['feet'], STEP[way['dir']]
            half, landing, runs = way['half'], way.get('landing', 4), way['runs']
            cheek = way.get('cheek', True)
            stair = f"{self.use('stair')}[facing={way['dir']},half=bottom,shape=straight,waterlogged=false]"
            slope = f"{self.use('slope')}[facing={way['dir']},half=bottom,shape=straight,waterlogged=false]"
            wide = half + bool(cheek)

            def row(level, state, side, top):
                for u in range(-wide, wide + 1):
                    p = x + u * abs(dz), z + u * abs(dx)
                    if abs(u) <= half:
                        self.put(*p, level, state if state != 'flat' else self.use('band' if abs(u) == half else 'pave'), 'stair' if state != 'flat' else 'pave')
                    else:
                        self.put(*p, level, side, 'cheek')
                        self.over[p] = top
            for i, count in enumerate(runs):
                for k in range(count):
                    feet += 1
                    row(feet, stair, self.use('kerb'), [slope])
                    x, z = x + dx, z + dz
                if i + 1 < len(runs):
                    for k in range(landing):
                        post = k in (0, landing - 1)
                        row(feet, 'flat', self.use('kerb'), [self.use('post'), 'lamp'] if post and way.get('lit', True) and k else [self.use('kerb')])
                        x, z = x + dx, z + dz

    # 路基、护坡和两侧地面
    def works(self):
        cells, hits = sorted(self.deck), []
        for x, z in cells:
            feet, state, kind = self.deck[x, z]
            for y in range(feet, feet + 3):
                if self.made(x, y, z):
                    hits.append((x, y, z, str(self.names[self.g[y, z, x]])))
        if hits:
            raise ValueError(f'道路撞上建筑 {len(hits)} 处 ' + '\n'.join(map(str, hits[:60])))
        self.join = set()
        kind = {}
        for x, z in cells:
            feet = self.deck[x, z][0]
            for dx, dz in SIDES:
                p = x + dx, z + dz
                if p in self.deck or not self.inside(*p):
                    continue
                if any(self.made(p[0], y, p[1]) for y in (feet - 1, feet)):
                    self.join.add(((x, z), p))
                    continue
                gap = np.median([self.top(x + dx * k, z + dz * k, feet) - feet for k in (1, 2, 3) if self.inside(x + dx * k, z + dz * k)])
                kind[x, z, dx, dz] = 'cut' if gap >= CUT else 'fill' if gap <= -FALL else 'grade'
        # 同一条边上零碎的几格跟着左右走
        for _ in range(2):
            new = {}
            for (x, z, dx, dz), k in kind.items():
                row = [kind.get((x + abs(dz) * s, z + abs(dx) * s, dx, dz)) for s in range(-3, 4)]
                row = [r for r in row if r]
                new[x, z, dx, dz] = max(('cut', 'fill', 'grade'), key=lambda r: (row.count(r), r == k))
            kind = new
        self.side = kind
        for x, z in cells:
            self.ground(x, z, self.deck[x, z][0] - 1)

        # 每个路外格找最近的路边
        near = {}
        steps = sorted(((a * a + b * b) ** .5, a, b) for a in range(-REACH, REACH + 1) for b in range(-REACH, REACH + 1) if a or b)
        edge = {(x, z) for x, z, _, _ in kind}
        for d, a, b in steps:
            if d > REACH:
                break
            for x, z in edge:
                p = x + a, z + b
                if p not in self.deck and p not in near and self.inside(*p):
                    near[p] = d, (x, z)
        wall, kerb = self.code(self.use('wall')), self.code(self.use('kerb'))
        self.refresh()
        raised = {}
        for (x, z), (d, (ex, ez)) in near.items():
            if self.busy(x, z):
                continue
            feet = self.deck[ex, ez][0]
            kinds = [kind[k] for k in ((ex, ez, dx, dz) for dx, dz in SIDES) if k in kind]
            facing = 0 if abs(x - ex) >= abs(z - ez) else 1
            pick = [kind[k] for k in ((ex, ez, np.sign(x - ex), 0), (ex, ez, 0, np.sign(z - ez))) if k in kind]
            what = pick[facing % len(pick)] if pick else kinds[0]
            level, h = feet - 1, int(self.h[z, x])
            if what == 'grade':
                band = int(max(0, d - 1.5) * .5)
                new = int(np.clip(h, level - band, level + band))
                if new != h and abs(new - h) <= 5:
                    self.ground(x, z, new)
            elif what == 'cut' and d < 1.5 and h > level:
                raised[x, z] = level, h, True
            elif what == 'fill' and level - h >= 7:
                # 高墙往外分级放脚，台面取平，压一道石缘
                ledge = (level - 2 - 6 * int(np.ceil(d))) // 6 * 6 + 1
                if ledge > h + 1:
                    raised[x, z] = h + 1, ledge, True
        for (x, z), (low, high, coping) in raised.items():
            self.g[low:high + 1, z, x] = wall
            if coping:
                self.g[high, z, x] = kerb
        self.raised = raised
        for bank in self.plan.get('banks', ()):
            x0, z0, x1, z1 = bank['box']
            for z in range(z0, z1 + 1):
                for x in range(x0, x1 + 1):
                    d, e = near.get((x, z), (0, None))
                    if e and not self.busy(x, z):
                        self.ground(x, z, max(int(self.h[z, x]), self.deck[e][0] - 1 - bank.get('under', 1)))

        for x0, z0, x1, z1, level in self.plan.get('level', ()):
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    if (x, z) not in self.deck:
                        self.g[level + 1:level + 24, z, x] = 0
                        self.ground(x, z, level)
        for x, z in cells:
            feet, state, _ = self.deck[x, z]
            self.g[feet - 1, z, x] = self.code(state)
        self.refresh()
        # 露出来的路基贴石
        for x, z in cells:
            feet = self.deck[x, z][0]
            low = feet
            for dx, dz in SIDES:
                p = x + dx, z + dz
                if self.inside(*p):
                    low = min(low, self.deck[p][0] if p in self.deck else self.top(*p, feet, 0))
            for y in range(max(0, low - 2), feet - 1):
                c = self.g[y, z, x]
                if c == 0 or self.earth[c]:
                    self.g[y, z, x] = wall

    def repave(self):
        """建筑和旧桥原有的地坪只换面材。"""
        old = {i for i, n in enumerate(self.names) if n == 'minecraft:smooth_stone'}
        for item in self.plan.get('repave', ()):
            x0, z0, x1, z1 = item['box']
            y = item['feet'] - 1
            for z in range(z0, z1 + 1):
                for x in range(x0, x1 + 1):
                    if self.g[y, z, x] in old:
                        s, u = (x, z - item['mid']) if item['axis'] == 'x' else (z, x - item['mid'])
                        self.g[y, z, x] = self.code(self.use('band' if abs(u) >= item['half'] or s % 9 == 0 else 'pave'))
        self.refresh()

    def rails(self):
        """平台和路边落差大的地方设石栏杆，转角和每隔六格立望柱。"""
        rail = set()
        for (x, z), (feet, _, kind) in self.deck.items():
            if kind != 'pave' or (x, z) in self.over:
                continue
            for dx, dz in SIDES:
                p = x + dx, z + dz
                if not self.inside(*p) or ((x, z), p) in self.join:
                    continue
                low = self.deck[p][0] if p in self.deck else self.top(*p, feet, 0)
                if p in self.deck and self.deck[p][2] in ('stair', 'cheek') and self.deck[p][0] >= feet - 1:
                    continue
                if feet - low >= FALL:
                    rail.add((x, z))
        rail -= {tuple(p) for p in self.plan.get('open', ())}
        for x, z in rail:
            sides = [(dx, dz) for dx, dz in SIDES if (x + dx, z + dz) in rail and self.deck[x + dx, z + dz][0] == self.deck[x, z][0]]
            corner = len(sides) != 2 or sides[0][0] != -sides[1][0] or sides[0][1] != -sides[1][1]
            along = x if any(dx for dx, _ in sides) else z
            if corner or along % 6 == 0:
                self.over[x, z] = [self.use('post'), self.use('cap')]
            else:
                self.over[x, z] = ['rail']
        self.rail = rail

    def light(self):
        for x, z, feet in self.lamps:
            if feet == 'deck':
                feet = self.deck[x, z][0]
            elif (x, z) in self.deck or not self.inside(x, z) or self.busy(x, z) or (x, z) in self.raised:
                continue
            elif abs(self.h[z, x] + 1 - feet) > 1:
                continue
            else:
                self.ground(x, z, feet - 1)
                self.g[feet - 1, z, x] = self.code(self.use('kerb'))
                self.refresh()
            self.over[x, z] = [self.use('post'), 'lamp'] if (x, z) in self.rail else ['lamp']
            self.deck.setdefault((x, z), [feet, self.use('kerb'), 'lamp'])

    def finish(self):
        for (x, z), pile in self.over.items():
            feet = self.deck[x, z][0]
            for i, state in enumerate(pile):
                if state == 'lamp':
                    for part in (0, 1):
                        self.g[feet + i + part, z, x] = self.code(f"{self.use('lamp')}[facing=north,part={part},waterlogged=false]")
                elif state != 'rail':
                    self.g[feet + i, z, x] = self.code(state)
        self.refresh()
        want = {(x, self.deck[x, z][0] + i, z) for (x, z), pile in self.over.items() for i, s in enumerate(pile) if s == 'rail'}
        for x, y, z in want:
            arms = {}
            for name, (dx, dz) in STEP.items():
                p = x + dx, y, z + dz
                arms[name] = 'low' if p in want or self.full(*p) else 'none'
            line = [n for n, v in arms.items() if v != 'none']
            straight = set(line) in ({'east', 'west'}, {'north', 'south'})
            state = f"{self.use('rail')}[east={arms['east']},north={arms['north']},south={arms['south']},up={str(not straight).lower()},waterlogged=false,west={arms['west']}]"
            self.g[y, z, x] = self.code(state)
        self.refresh()
        for x0, y0, z0, x1, y1, z1, state in self.plan.get('blocks', ()):
            c = self.code(self.use(state) if state in self.plan['stone'] else state)
            self.refresh()
            self.g[y0:y1 + 1, z0:z1 + 1, x0:x1 + 1] = 0 if state == AIR else c

    def full(self, x, y, z):
        if not self.inside(x, z):
            return False
        n = self.names[self.g[y, z, x]]
        return n in {self.use(k) for k in ('kerb', 'post', 'pave', 'band', 'wall', 'mark')} or n in ('minecraft:smooth_sandstone', 'minecraft:cut_sandstone')

    def restore(self):
        """旧稿有些廊柱、窗墙在接地之前就被旧路截断。先从完整开间取样，再让新路绕开。"""
        def place(x, y, z, state):
            if not self.inside(x, z) or not 0 <= y < self.H:
                raise ValueError(f'修缮范围越界：{self.folder.name} {(x, y, z)}')
            code = self.code(state, state in (AIR, WATER)) if state != AIR or y <= self.h[z, x] else 0
            self.g[y, z, x] = code
            self.repaired[x, y, z] = code

        for work in self.plan.get('repairs', ()):
            for (x0, y0, z0, x1, y1, z1), *targets in work.get('copy', ()):
                if not (0 <= x0 <= x1 < self.W and 0 <= y0 <= y1 < self.H and 0 <= z0 <= z1 < self.D):
                    raise ValueError(f"修缮取样范围无效：{work['name']}")
                # 一律从铺路前的原稿读取，避免后一处取到前一处的修补结果。
                source = self.old[0][y0:y1+1, z0:z1+1, x0:x1+1]
                for dy, dz, dx in np.ndindex(source.shape):
                    code = source[dy, dz, dx]
                    if code == 0 or self.void[code]:
                        continue
                    for x, y, z in targets:
                        place(x + dx, y + dy, z + dz, self.mats[code-1]['state'])
            for x0, y0, z0, x1, y1, z1, state in work.get('fill', ()):
                if x0 > x1 or y0 > y1 or z0 > z1:
                    raise ValueError(f"修缮填充范围无效：{work['name']}")
                for y in range(y0, y1+1):
                    for z in range(z0, z1+1):
                        for x in range(x0, x1+1):
                            place(x, y, z, state)
        self.refresh()

    def connect(self, runs):
        # 和最终导出共用陈设、开门和楼梯的判定，避免在还没摆家具的空地上找通路。
        spec = deepcopy(self.spec)
        heights = self.field.tobytes()
        walks = Walks(spec, furnished(spec, runs, heights), heights)
        layout = ROOT / 'blueprints/sects/furnishings/layouts' / (self.folder.name + '.json')
        rooms = json.loads(layout.read_bytes())['rooms']
        reachable = walks.access(rooms)
        arena = self.spec['arena']
        arena['from_entry'] = route(reachable, tuple(arena['path'][0]))
        occupied = {tuple(self.spec['steward'])}
        for i, cell in enumerate(self.spec['courtyard_cells']):
            if cell == self.spec['steward']:
                continue
            x, y, z = cell
            choices = [(abs(a-x) + abs(c-z) + abs(b-y), (a, b, c))
                       for a in range(x-4, x+5) for c in range(z-4, z+5) for b in range(y-3, y+4)
                       if (a, b, c) in reachable and (a, b, c) not in occupied]
            if not choices:
                raise ValueError(f'山门站位被占用：{cell}')
            point = min(choices)[1]
            occupied.add(point)
            self.spec['courtyard_cells'][i] = list(point)

    def write(self, target):
        for (x, y, z), expected in self.repaired.items():
            if self.g[y, z, x] != expected:
                raise ValueError(f'铺路覆盖修缮构件：{self.folder.name} {(x, y, z)}')
        g0, h0 = self.old
        n = min(len(g0), len(self.g))
        changed = (self.g[:n] != g0[:n]).any(0) | (self.h != h0)
        if (self.field['weight'][changed] != 255).any():
            bad = np.argwhere(changed & (self.field['weight'] != 255))
            raise ValueError(f'道路伸进了外坡过渡带 {bad[:4].tolist()}')
        rows = []
        code = self.g
        for z in range(self.D):
            col = code[:, z]
            cut = np.vstack([np.ones((1, self.W), bool), col[1:] != col[:-1]])
            for x in range(self.W):
                at = np.flatnonzero(cut[:, x])
                for a, b in zip(at, [*at[1:], self.H]):
                    if col[a, x]:
                        rows.append((x, z, a, b - a, col[a, x] - 1))
        runs = np.array(rows, dtype=np.int64)
        runs = runs[np.lexsort((runs[:, 2], runs[:, 0], runs[:, 1]))]
        used, compact = np.unique(runs[:, 4], return_inverse=True)
        self.spec['form']['materials'] = [self.mats[i] for i in used]
        runs[:, 4] = compact.reshape(-1)
        grass = self.spec['surfaces'].index('minecraft:grass_block')
        moved = self.h != h0
        self.field['height'] = self.h
        slope = np.hypot(*np.gradient(self.h.astype(float)))
        self.field['surface'][moved & (slope < 1.2)] = grass | 128
        self.spec['max_y'] = int(max(self.h.max(), (runs[:, 2] + runs[:, 3]).max() - 1))
        self.field['surface'][changed] |= 128
        raw = runs.astype('<u2').tobytes()
        self.connect(raw)
        target.mkdir(parents=True, exist_ok=True)

        def pack(kind, raw):
            data = gzip.compress(raw, mtime=0)
            (target / kind).write_bytes(data)
            return hashlib.sha256(data).hexdigest()
        self.spec['terrain']['sha256'] = pack('terrain.bin.gz', self.field.tobytes())
        self.spec['form'].update(sha256=pack('form.bin.gz', raw), runs=len(runs))
        (target / 'form.json').write_text(json.dumps(self.spec, ensure_ascii=False, indent=2) + '\n')
        return changed

    def build(self):
        self.refresh()
        if 'ways' not in self.plan:
            return
        self.clear()
        self.pads()
        self.ways()
        self.flights()
        self.works()
        self.repave()
        self.rails()
        self.light()
        self.finish()


def build(name, source, target):
    plans = ROOT / 'blueprints/sects/roads'
    plan = json.loads((plans / f'{name}.json').read_bytes())
    plan['stone'] = json.loads((plans / 'palettes.json').read_bytes())[plan['palette']]
    site = Site(source / name, plan)
    site.build()
    site.restore()
    rooms = load_assets().furnishings.arrange(site.spec, name.rsplit('_', 1)[0])
    network = Network(site, rooms)
    network.build()
    changed = site.write(target / name)
    lights = np.count_nonzero(site.g == network.lamp[0])
    print(name, '改动', int(changed.sum()), '列  路面', len(site.deck) + len(network.paved),
          '格  路灯', lights, '盏  山门至各入口通行正常', flush=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('names', nargs='*')
    parser.add_argument('--source', type=Path, required=True)
    parser.add_argument('--out', type=Path, default=ROOT / 'blueprints/sects/forms')
    args = parser.parse_args()
    for one in args.names or sorted(p.parent.name for p in args.source.glob('*/form.json')):
        build(one, args.source, args.out)
