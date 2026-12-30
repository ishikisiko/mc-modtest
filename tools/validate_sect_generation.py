#!/usr/bin/env python3
"""校验当前宗门蓝图、形制分段回读、设施连通和正式资源身份。"""
from collections import deque
from functools import cache
import gzip
import json
from pathlib import Path
import sys
import tempfile

ROOT=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'tools'))
from sect_blueprints.columns import ROW, restore
from sect_blueprints.court_assets import block_state
from sect_blueprints.road_network import HALF, profile
from sect_blueprints.routines import Walks
from sect_blueprints.runtime import export_catalog


@cache
def support_profiles():
    """按作者构件的几何和用材识别带柱础的立柱、格窗，不依赖各宗门的运行时编号。"""
    source = ROOT/'blueprints/sects/court_components.json.gz'
    components = json.loads(gzip.decompress(source.read_bytes()))
    lattice = {key for key, mat in components['materials'].items() if mat['side'].endswith('_lattice_wood')}
    posts, windows = set(), set()
    for i, boxes in enumerate(components['profiles']):
        base = any(box[:3] == [0, 0, 0] and box[3] == box[5] == 16 and box[4] < 16 for box in boxes)
        shaft = any(0 < x0 < x1 < 16 and 0 < z0 < z1 < 16 and y0 == 0 and y1 == 16
                    for x0, y0, z0, x1, y1, z1, _ in boxes)
        if base and shaft:
            posts.add(block_state(i))
        if any(box[6] in lattice for box in boxes):
            windows.add(block_state(i))
    return posts, windows


def check_supports(manifest, runs, walks):
    posts, windows = support_profiles()
    names = [m.get('source', m['state']) for m in manifest['form']['materials']]
    # 云阙吊桥的栏柱由原版方块拼成，用木柱顶上的黑石压顶将它和横梁区分开。
    caps = {(x, y, z) for x, z, y, _, i in ROW.iter_unpack(runs)
            if names[i] == 'minecraft:polished_blackstone_bricks'}
    post_count = rail_count = 0
    for x, z, y, height, i in ROW.iter_unpack(runs):
        post = names[i] in posts
        rail = names[i] == 'minecraft:spruce_wood' and (x, y+height, z) in caps
        if post or rail:
            post_count += int(post)
            rail_count += int(rail)
            if y == 0 or walks.grid[z, x, y-1] not in (1, 2):
                part = '桥栏柱' if rail else '柱础'
                raise ValueError(f"{manifest['id']} {part}悬空：{(x, y, z)}")
        if names[i] in windows and y and walks.grid[z, x, y-1] == 0:
            # 山墙上的高窗可以下临敞廊，不能把这些窗下方一律封死。
            floor = y - 1
            while floor and walks.grid[z, x, floor] == 0:
                floor -= 1
            if walks.made[z, x, floor] == 2:
                raise ValueError(f"{manifest['id']} 路面上方的格窗缺少窗台：{(x, y, z)}")
    return post_count, rail_count


def check_road(layout, road, walks):
    """山门到房间可能另有通路，单独检查本路段能否走通。"""
    line = profile(road['nodes'])
    for a, b in zip(line, line[1:]):
        if a[1] != b[1] and walks.ok(a) and walks.ok(b) and b not in walks.near(a):
            raise ValueError(f"{layout} {road['name']} 石阶不通：{a} → {b}")
    if all(walks.ok(p) for p in line):
        return

    # 中线偶尔穿过保留的廊柱，允许在路肩以内绕开，但不能借另一座桥绕回终点。
    def nearby(point, radius):
        x, y, z = point
        return {(x+dx, y, z+dz) for dx in range(-radius, radius+1) for dz in range(-radius, radius+1)
                if abs(dx) + abs(dz) <= radius and walks.ok((x+dx, y, z+dz))}

    radius = HALF[road['kind']] + 1
    corridor = {q for p in line for q in nearby(p, radius)}
    start, end = nearby(line[0], 2), nearby(line[-1], 2)
    queue = deque(start)
    corridor -= start
    while queue:
        p = queue.popleft()
        if p in end:
            return
        for q in walks.near(p):
            if q in corridor:
                corridor.remove(q)
                queue.append(q)
    raise ValueError(f"{layout} {road['name']} 路面被截断：{line[0]} → {line[-1]}")


def check_interiors(target, manifest):
    """按正式压缩列检查房门到原设施，以及弟子使用的每段路线。"""
    layout = manifest['id'].split(':')[1]
    rooms = json.loads((ROOT/'blueprints/sects/furnishings/layouts'/f'{layout}.json').read_bytes())['rooms']
    folder = target/'data/yuanxian/sect_blueprints'/layout
    runs = restore(gzip.decompress((folder/'form.bin.gz').read_bytes()))
    heights = gzip.decompress((folder/'terrain.bin.gz').read_bytes())
    walks = Walks(manifest, runs, heights)

    posts, rails = check_supports(manifest, runs, walks)
    walks.access(rooms)
    plan = json.loads((ROOT/'blueprints/sects/roads'/f'{layout}.json').read_bytes())
    for road in plan.get('routes', ()):
        check_road(layout, road, walks)

    routes = json.loads((ROOT/'src/main/resources/data/yuanxian/sect_routes'/f'{layout}.json').read_bytes())
    for stop in routes['stops']:
        path = stop['path']
        for a, b in zip(path, path[1:]):
            delta = [v-u for u, v in zip(a, b)]
            steps = abs(delta[0]) + abs(delta[2])
            if not steps or any(d % steps for d in delta):
                raise ValueError(f'{layout} 折线路径无效：{a} → {b}')
            step = [n // steps for n in delta]
            pos = tuple(a)
            for _ in range(steps):
                end = tuple(p + d for p, d in zip(pos, step))
                if end not in walks.near(pos):
                    raise ValueError(f'{layout} 弟子通路受阻：{pos} → {end}')
                pos = end
    return {'rooms': len(rooms), 'pieces': sum(len(r.get('pieces', ())) for r in rooms),
            'posts': posts, 'rail_posts': rails, 'roads': len(plan.get('routes', ())), 'stops': len(routes['stops'])}


def main():
    report=ROOT/'reports/sect_generation_validation.json';report.parent.mkdir(parents=True,exist_ok=True)
    try:
        with tempfile.TemporaryDirectory(prefix='sect-blueprint-check-') as folder:
            target=Path(folder);export_catalog(target)
            catalog=json.loads((target/'data/yuanxian/sect_blueprints/catalog.json').read_text())
            layouts=[]
            for row in catalog['layouts']:
                manifest=json.loads((target/('data/'+row['resource'].replace(':','/',1))).read_text())
                layouts.append({'id':manifest['id'],'tiles':len(manifest['tiles']),
                                'courtyard_cells':len(manifest['courtyard_cells']),'shelves':len(manifest['shelves']),
                                **check_interiors(target, manifest)})
            assert len(layouts)==18, '正式目录必须覆盖六类三级宗门'
            data={'status':'pass','layouts':layouts,
                  'checks':['terrain_fields','geometry_runs','facility_blocks','facility_clearances','road_port',
                            'source_identity','column_support','bridge_posts','roadside_windows','road_steps','road_corridors','room_entries',
                            'facility_access','disciple_routes'],
                  'runtime':'not_run'}
        report.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n')
        return 0
    except Exception as error:
        report.write_text(json.dumps({'status':'fail','error':str(error)},ensure_ascii=False,indent=2)+'\n')
        raise


if __name__=='__main__':sys.exit(main())
