#!/usr/bin/env python3
"""校验当前宗门蓝图、形制分段回读、设施连通和正式资源身份。"""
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
    post_count = 0
    for x, z, y, _, i in ROW.iter_unpack(runs):
        if names[i] in posts:
            post_count += 1
            if y == 0 or walks.grid[z, x, y-1] not in (1, 2):
                raise ValueError(f"{manifest['id']} 柱础悬空：{(x, y, z)}")
        if names[i] in windows and y and walks.grid[z, x, y-1] == 0:
            # 山墙上的高窗可以下临敞廊，不能把这些窗下方一律封死。
            floor = y - 1
            while floor and walks.grid[z, x, floor] == 0:
                floor -= 1
            if walks.made[z, x, floor] == 2:
                raise ValueError(f"{manifest['id']} 路面上方的格窗缺少窗台：{(x, y, z)}")
    return post_count


def check_interiors(target, manifest):
    """按正式压缩列检查房门到原设施，以及弟子使用的每段路线。"""
    layout = manifest['id'].split(':')[1]
    rooms = json.loads((ROOT/'blueprints/sects/furnishings/layouts'/f'{layout}.json').read_bytes())['rooms']
    folder = target/'data/yuanxian/sect_blueprints'/layout
    runs = restore(gzip.decompress((folder/'form.bin.gz').read_bytes()))
    heights = gzip.decompress((folder/'terrain.bin.gz').read_bytes())
    walks = Walks(manifest, runs, heights)

    posts = check_supports(manifest, runs, walks)
    walks.access(rooms)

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
            'posts': posts, 'stops': len(routes['stops'])}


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
                            'source_identity','column_support','roadside_windows','room_entries','facility_access','disciple_routes'],
                  'runtime':'not_run'}
        report.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n')
        return 0
    except Exception as error:
        report.write_text(json.dumps({'status':'fail','error':str(error)},ensure_ascii=False,indent=2)+'\n')
        raise


if __name__=='__main__':sys.exit(main())
