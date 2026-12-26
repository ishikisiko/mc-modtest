"""按正式形制的实际方块，算出山门到各处的步行路线，以及山门以内的范围。

结果写在 src/main/resources/data/yuanxian/sect_routes/。它不进宗门清单，重算不会改变已建宗门的摘要。
改动建筑后重跑本文件；--check 只核对现有结果。
"""
from __future__ import annotations

import argparse
from collections import deque
from concurrent.futures import ProcessPoolExecutor
import gzip
import heapq
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT/'src/main/resources/data/yuanxian/sect_routes'
sys.path[:0] = [str(ROOT), str(ROOT/'tools')]

DIRECTIONS = ((1, 0), (-1, 0), (0, 1), (0, -1))
AIR = 'minecraft:air'
WATER = 'minecraft:water'
# 这些方块不是整格，不能当地面，也不能穿过。
PARTIAL = ('_wall[', '_fence[', 'ladder[', 'lily_pad', '_bed[', 'chain[', '_leaves', 'scripture_shelf[',
           'linlang_counter[', 'sect_lift_', 'glass', 'bookshelf', 'furnace[', 'crafting_table', 'sect_detail_', '_door[',
           'low_street_lamp[', 'yuanxian:building_')
COURTS = 4          # 除有名目的地点外，最多再取几处开阔处
COURT_SPACING = 36  # 开阔处彼此以及与其他地点的最小间距
COURT_CLEARANCE = 3
GATE_STEP = 2       # 山门线在执事站位外两格，线外照常刷怪
WALK_MARGIN = 10    # 路线两侧仍算宗门以内的宽度
ARENA_MARGIN = 4    # 比试台外的院边
NOISY = .4          # 山体里掺了大量非地貌方块的形制，不能靠方块判断建筑范围


def is_floor(state):
    if '_slab[' in state:
        return 'type=top' in state or 'type=double' in state
    if state.startswith('yuanxian:sect_detail_rug_'):
        return True  # 齐平织毯保留整格地板，其他雕构不作为踏面。
    if state in (AIR, WATER):
        return False
    return not any(key in state + ('' if '[' in state else '[') if key.endswith('[') else key in state
                   for key in PARTIAL)


def grid_of(spec, runs, heights):
    """0 空气，1 可站立的整格方块，2 其他实体，3 水。"""
    import numpy as np
    width, height, depth = spec['size']
    materials = spec['form']['materials']
    # NpcEntity 的 OpenDoorGoal 可以开木门；石墙、灯柱和玻璃仍然阻挡通行。
    # 照月的漆木铺地是整格。导出后按原稿材质判定，不能和同组前缀的半格木作混为一类。
    names = [m.get('source', m['state']) for m in materials]
    codes = np.array([0 if name == AIR or name.startswith('minecraft:spruce_door[') else
                      3 if name.startswith(WATER) else 1 if is_floor(name) else 2 for name in names], dtype=np.uint8)
    built = [0 if m['landform'] else 2 if m['state'].startswith(('yuanxian:manor_town_', 'yuanxian:road_')) else 1
             for m in materials]
    faces = {'east': (1, 0), 'west': (-1, 0), 'north': (0, -1), 'south': (0, 1)}
    steps = {i: faces[name.split('facing=')[1].split(',')[0]] for i, name in enumerate(names)
             if '_stairs[' in name and 'half=bottom' in name}
    stairs = {}
    field = np.frombuffer(heights, dtype=[('h', '<i2'), ('w', 'u1'), ('s', 'u1')]).reshape(depth, width)
    grid = (np.arange(height)[None, None, :] <= field['h'][:, :, None]).astype(np.uint8)
    made = np.zeros(grid.shape, dtype=np.uint8)
    rows = np.frombuffer(runs, dtype='<u2').reshape(-1, 5)
    for x, z, y, count, index in rows.tolist():
        grid[z, x, y:y+count] = codes[index]
        made[z, x, y:y+count] = built[index]
        if index in steps:
            stairs[x, y+count, z] = steps[index]
    return grid, made, field['w'] == 255, stairs


class Walks:
    def __init__(self, spec, runs, heights):
        import numpy as np
        self.np = np
        self.spec = spec
        grid, made, firm, self.stairs = grid_of(spec, runs, heights)
        stand = np.zeros(grid.shape, dtype=bool)
        stand[:, :, 1:-1] = ((grid[:, :, :-2] == 1) & (made[:, :, :-2] != 0)
                             & (grid[:, :, 1:-1] == 0) & (grid[:, :, 2:] == 0))
        stand &= firm[:, :, None]
        # 只沿人工铺地、廊桥和楼板走，野地上以后可能长树。
        self.stand, self.grid, self.made = stand, grid, made
        self.width, self.height, self.depth = spec['size']

    def ok(self, p):
        x, y, z = p
        return 0 <= x < self.width and 0 <= z < self.depth and 1 <= y < self.height-2 and bool(self.stand[z, x, y])

    def near(self, p):
        x, y, z = p
        for dx, dz in DIRECTIONS:
            for yy in (y, y+1, y-1):
                q = (x+dx, yy, z+dz)
                if yy != y:
                    high, direction = (q, (dx, dz)) if yy > y else (p, (-dx, -dz))
                    if self.stairs.get(high) != direction:
                        continue
                if self.ok(q) and self.grid[(z+dz, x+dx) if yy < y else (z, x)][max(y, yy)+1] == 0:
                    yield q

    def cost(self, p):
        """避开崖边、水边和贴墙的窄缝，优先走铺好的路。"""
        x, y, z = p
        value = 1.0 if self.made[z, x, y-1] == 2 else 1.5
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                if not dx and not dz:
                    continue
                u, v = x+dx, z+dz
                if not (0 <= u < self.width and 0 <= v < self.depth):
                    value += 3
                    continue
                column = self.grid[v, u]
                if column[y] in (1, 2) and column[y+1] != 0:
                    value += .25
                elif not (column[max(0, y-2):y+1] == 1).any():
                    value += 1.5
        return value

    def spread(self, start):
        best, parent = {start: 0.0}, {start: None}
        done = set()
        costs = {}
        queue = [(0.0, start)]
        while queue:
            distance, p = heapq.heappop(queue)
            if p in done:
                continue
            done.add(p)
            for q in self.near(p):
                if q in done:
                    continue
                if q not in costs:
                    costs[q] = self.cost(q)
                value = distance + costs[q] + (1.5 if q[1] != p[1] else 0)
                if value < best.get(q, float('inf')):
                    best[q] = value
                    parent[q] = p
                    heapq.heappush(queue, (value, q))
        return best, parent

    def clearance(self, p, reach=COURT_CLEARANCE):
        x, y, z = p
        return all(self.ok((x+dx, y, z+dz)) for dx in range(-reach, reach+1) for dz in range(-reach, reach+1))

    def access(self, rooms):
        """从山门复核每个房间和设施，不允许跨越未铺路的地面、跳整格或穿过陈设。"""
        spec = self.spec
        gate = tuple(spec['entry_anchor'])
        if not self.ok(gate):
            raise ValueError(f"山门缺落脚点：{spec['id']} {gate}")
        parent = {gate: None}
        queue = deque([gate])
        while queue:
            p = queue.popleft()
            for q in self.near(p):
                if q not in parent:
                    parent[q] = p
                    queue.append(q)
        goals = [(room['name'], room['entry']) for room in rooms]
        goals += [(site['building'], site['reader']) for site in [*spec['shelves'], spec['linlang']]]
        goals += [('外路', spec['road_port']['position']), ('比试院支路', spec['arena']['path'][0]),
                  ('比试台', spec['arena']['center'])]
        missing = [(name, pos) for name, pos in goals if tuple(pos) not in parent]
        if missing:
            raise ValueError(f"{spec['id']} 从山门无法免跳到达：{missing}")
        return parent


def route(parent, end):
    cells = []
    while end is not None:
        cells.append(end)
        end = parent[end]
    return cells[::-1]


def beside(best, position, reach=3):
    x, y, z = position
    options = [(abs(u-x)+abs(v-z)+abs(w-y), best[u, w, v], (u, w, v))
               for u in range(x-reach, x+reach+1) for v in range(z-reach, z+reach+1) for w in range(y-1, y+2)
               if (u, w, v) in best]
    return min(options)[2] if options else None


def front_line(spec):
    """沿引道方向的宗门外沿。若比试台在山门前，保留前院和步行余量，外路接口始终在界外。"""
    dx, dz = {'north': (0, -1), 'south': (0, 1), 'west': (-1, 0), 'east': (1, 0)}[spec['road_port']['facing']]
    x, _, z = spec['entry_anchor']
    cx, _, cz = spec['arena']['center']
    px, _, pz = spec['road_port']['position']
    gate = dx * x + dz * z
    arena = dx * cx + dz * cz
    limit = gate + GATE_STEP
    if arena > gate:
        limit = arena + spec['arena']['width'] // 2 + ARENA_MARGIN + WALK_MARGIN
    return dx, dz, min(limit, dx * px + dz * pz - 1)


def plan(spec, runs, heights):
    walks = Walks(spec, runs, heights)
    entry = tuple(spec['entry_anchor'])
    if not walks.ok(entry):
        raise ValueError(f"山门站位无法落脚：{spec['id']} {entry}")
    best, parent = walks.spread(entry)
    stops = []

    def add(kind, cell):
        if cell is not None and cell in parent and all(cell != s[1] for s in stops):
            stops.append((kind, cell))
            return True
        return False

    missing = []
    named = [('arena', tuple(spec['arena']['door_path'][min(3, len(spec['arena']['door_path'])-1)]))]
    named += [('scripture', tuple(s['reader'])) for s in spec['shelves']]
    named.append(('linlang', tuple(spec['linlang']['reader'])))
    for kind, cell in named:
        if not add(kind, cell if cell in parent else beside(best, cell)):
            missing.append(kind)
    for kind, block in (('quarters', '_bed['), ('alchemy', 'furnace[')):
        rows = [r['position'] for r in spec.get('furniture', []) if block in r['state'] or r['state'].endswith(block[:-1])]
        if kind == 'quarters':
            rows = [r['position'] for r in spec.get('furniture', []) if '_bed[' in r['state'] and 'part=foot' in r['state']]
        found = sorted((c for c in (beside(best, r) for r in rows) if c is not None), key=best.get)
        if rows and not found:
            missing.append(kind)
        for cell in found[:3]:
            add(kind, cell)
    dx, dz, limit = front_line(spec)
    open_cells = [p for p in best if walks.made[p[2], p[0], p[1]-1] and dx * p[0] + dz * p[2] <= limit]
    taken = [entry, *(cell for _, cell in stops)]
    # 优先沿用稀疏采样顺序。陈设或边界排除了原候选时，按相同间距和净空补选其余位置。
    for p in sorted(open_cells, key=lambda p: ((p[0]*7+p[2]*13) % 9 != 0, best[p], p)):
        if sum(kind == 'court' for kind, _ in stops) >= COURTS:
            break
        if any(abs(p[0]-q[0]) + abs(p[2]-q[2]) + 2*abs(p[1]-q[1]) < COURT_SPACING for q in taken):
            continue
        if walks.clearance(p):
            add('court', p)
            taken.append(p)
    paths = [(kind, route(parent, cell)) for kind, cell in stops]
    result = {'schema': 1, 'grounds': grounds(spec, heights, paths),
              'floor': min(y for _, path in paths for _, y, _ in path) - 12,
              'stops': [{'kind': kind, 'path': corners(path)} for kind, path in paths]}
    return result, missing, len(best)


def corners(path):
    """只留转折点，中间各格由读取端按相同步长补回。"""
    keep = [path[0]]
    for a, b, c in zip(path, path[1:], path[2:]):
        if any(b[i]-a[i] != c[i]-b[i] for i in range(3)):
            keep.append(b)
    keep.append(path[-1])
    return [list(p) for p in keep]


def grounds(spec, heights, paths):
    """建筑、比试台和路线的凸包，沿山门线截断。山门外的进山路不算宗门以内。"""
    import numpy as np
    width, _, depth = spec['size']
    field = np.frombuffer(heights, dtype=[('h', '<i2'), ('w', 'u1'), ('s', 'u1')]).reshape(depth, width)
    ex, _, ez = spec['entry_anchor']
    dx, dz, limit = front_line(spec)
    cx, _, cz = spec['arena']['center']
    half = spec['arena']['width'] // 2 + ARENA_MARGIN
    points = [(cx+a*half, cz+b*half) for a in (-1, 1) for b in (-1, 1)]
    points += [(x+a*WALK_MARGIN, z+b*WALK_MARGIN) for _, path in paths for x, _, z in path[::4] for a in (-1, 1) for b in (-1, 1)]
    built = field['s'] >= 128
    if built.mean() < NOISY:
        zz, xx = np.nonzero(built)
        outward = (xx-ex)*dx + (zz-ez)*dz
        aside = np.abs((xx-ex)*dz) + np.abs((zz-ez)*dx)
        keep = ~((outward > 0) & (aside <= 4))
        points += list(zip(xx[keep].tolist(), zz[keep].tolist()))
    points += [(ex+GATE_STEP*dx+side*WALK_MARGIN*dz, ez+GATE_STEP*dz+side*WALK_MARGIN*dx) for side in (-1, 1)]
    points = [p for p in points if dx * p[0] + dz * p[1] <= limit]
    # 听泉双岸主宗的弟子院向西突出山门线。只截掉外围缓冲，保留弟子的实际落脚点。
    points += [(x, z) for _, path in paths for x, _, z in path]
    return convex({(min(max(x, 0), width-1), min(max(z, 0), depth-1)) for x, z in points})


def convex(points):
    """逆时针凸包，相邻边叉积为正。"""
    def half(row):
        out = []
        for p in row:
            while len(out) > 1 and ((out[-1][0]-out[-2][0])*(p[1]-out[-2][1])
                                    - (out[-1][1]-out[-2][1])*(p[0]-out[-2][0])) <= 0:
                out.pop()
            out.append(p)
        return out[:-1]
    row = sorted(points)
    return [list(p) for p in half(row) + half(row[::-1])]


def final_runs(folder):
    """与导出相同，把阁内设施和补灯并入后再判断净空。"""
    from sect_blueprints.forms import COLUMN, ROW, checked_bytes
    spec = json.loads((folder/'form.json').read_text())
    width, _, depth = spec['size']
    _, heights = checked_bytes(folder/'terrain.bin.gz', spec['terrain']['sha256'], width*depth*COLUMN.size)
    _, runs = checked_bytes(folder/'form.bin.gz', spec['form']['sha256'], spec['form']['runs']*ROW.size)
    return spec, furnished(spec, runs, heights), heights


def furnished(spec, runs, heights):
    from sect_blueprints import interiors
    facilities = interiors.fixture_blocks(spec)
    family = spec['id'].split(':')[1].rsplit('_', 1)[0]
    return interiors.apply(spec, runs, heights, facilities, load_assets(), family)


_ASSETS = None


def load_assets():
    global _ASSETS
    if _ASSETS is None:
        import tempfile
        from sect_blueprints.court_assets import export_court_assets
        with tempfile.TemporaryDirectory() as out:
            _ASSETS = export_court_assets(ROOT/'blueprints/sects', Path(out))
    return _ASSETS


def work(folder):
    spec, runs, heights = final_runs(folder)
    result, missing, reached = plan(spec, runs, heights)
    text = json.dumps(result, ensure_ascii=False, separators=(',', ':')) + '\n'
    return folder, text, missing, reached, [(s['kind'], len(s['path'])) for s in result['stops']]


def main():
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument('--check', action='store_true', help='只核对现有 walks.json 是否与形制一致')
    args.add_argument('--jobs', type=int, default=2)
    args.add_argument('names', nargs='*')
    opts = args.parse_args()
    folders = [p.parent for p in sorted((ROOT/'blueprints/sects/forms').glob('*/form.json'))
               if not opts.names or p.parent.name in opts.names]
    stale = []
    with ProcessPoolExecutor(max_workers=opts.jobs) as pool:
        for folder, text, missing, reached, stops in pool.map(work, folders):
            path = OUT/(folder.name + '.json')
            if opts.check:
                if not path.exists() or path.read_text() != text:
                    stale.append(folder.name)
            else:
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(text)
            print(folder.name, '可达', reached, '缺', missing or '无', stops, flush=True)
    if stale:
        raise SystemExit('宗门步行路线已过期：' + '、'.join(stale))


if __name__ == '__main__':
    main()
