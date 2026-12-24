#!/usr/bin/env python3
"""校验当前宗门蓝图、形制分段回读、设施连通和正式资源身份。"""
from collections import deque
import gzip
import json
from pathlib import Path
import sys
import tempfile

ROOT=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'tools'))
from sect_blueprints.columns import restore
from sect_blueprints.routines import Walks
from sect_blueprints.runtime import export_catalog


def check_interiors(target, manifest):
    """按正式压缩列检查房门到原设施，以及弟子使用的每段路线。"""
    layout = manifest['id'].split(':')[1]
    rooms = json.loads((ROOT/'blueprints/sects/furnishings/layouts'/f'{layout}.json').read_bytes())['rooms']
    folder = target/'data/yuanxian/sect_blueprints'/layout
    runs = restore(gzip.decompress((folder/'form.bin.gz').read_bytes()))
    heights = gzip.decompress((folder/'terrain.bin.gz').read_bytes())
    walks = Walks(manifest, runs, heights)

    for room in rooms:
        if not walks.ok(tuple(room['entry'])):
            raise ValueError(f"{layout} {room['name']} 入口无法落脚")
    for site in [*manifest['shelves'], manifest['linlang']]:
        entry, = (tuple(r['entry']) for r in rooms if r['name'] == site['building'])
        reader = tuple(site['reader'])
        queue, visited = deque([entry]), {entry}
        while queue and reader not in visited:
            for next_cell in walks.near(queue.popleft()):
                if next_cell not in visited:
                    visited.add(next_cell)
                    queue.append(next_cell)
        if reader not in visited:
            raise ValueError(f"{layout} {site['building']} 入口至操作位不通")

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
    return {'rooms': len(rooms), 'pieces': sum(len(r['pieces']) for r in rooms),
            'stops': len(routes['stops'])}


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
                            'source_identity','room_entries','facility_access','disciple_routes'],
                  'runtime':'not_run'}
        report.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n')
        return 0
    except Exception as error:
        report.write_text(json.dumps({'status':'fail','error':str(error)},ensure_ascii=False,indent=2)+'\n')
        raise


if __name__=='__main__':sys.exit(main())
