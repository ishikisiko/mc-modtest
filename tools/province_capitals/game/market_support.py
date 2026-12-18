"""清理灵岳下市在样件栅格化、切出铺面和道路后失去支撑的灯笼、棚布和碎片。"""
from collections import defaultdict
import gzip
import json
import struct

from buildgen.nbtread import read_gzipped_nbt, state_string
from province_capitals.blueprint_plan.nbt_entities import block_entities, write_tile
from province_capitals.game.compile import resource_file, sha, write

AIR = {'minecraft:air', 'minecraft:cave_air', 'minecraft:water', 'minecraft:light'}
SCENERY = {'yuanxian:market_paper_lamp', 'yuanxian:market_awning_red', 'yuanxian:market_awning_teal',
           'yuanxian:manor_town_chestnut_frame', 'yuanxian:manor_town_grey_flagstone',
           'yuanxian:manor_town_warm_plaster', 'minecraft:deepslate_tiles', 'minecraft:spruce_planks'}
NEIGHBORS = ((1,0,0), (-1,0,0), (0,1,0), (0,-1,0), (0,0,1), (0,0,-1))


def unsupported(blocks, ground, bounds):
    """在低市包络内追踪六向连接。保留连到地基或继续伸出包络的构件。"""
    x0,y0,z0,x1,y1,z1 = bounds
    above = {p for p,s in blocks.items()
             if x0 <= p[0] <= x1 and z0 <= p[2] <= z1 and max(ground(p[0],p[2])+1,y0) <= p[1] <= y1
             and s.split('[',1)[0] not in AIR}
    seeds = [p for p in above if blocks[p].split('[',1)[0] in SCENERY]
    removed = set()
    for root in seeds:
        if root not in above:
            continue
        above.remove(root)
        component = [root]
        supported = False
        for x,y,z in component:
            if x in (x0,x1) or y in (y0,y1) or z in (z0,z1):
                supported = True
            for dx,dy,dz in NEIGHBORS:
                p = xx,yy,zz = x+dx,y+dy,z+dz
                if yy <= ground(xx,zz) and blocks.get(p,'minecraft:stone').split('[',1)[0] not in AIR:
                    supported = True
                if p in above:
                    above.remove(p)
                    component.append(p)
        if not supported:
            removed.update(p for p in component if blocks[p].split('[',1)[0] in SCENERY)
    return removed


def ground_reader(out, city):
    width, _, depth = city['size']
    field = struct.unpack(f'<{width*depth}h', gzip.decompress(resource_file(out, city['terrain']['resource']).read_bytes()))
    return lambda x,z: field[z*width+x]


def load_tiles(out, city, bounds):
    a,_,b,A,_,B = bounds
    for ref in city['tiles']:
        x,z = ref['x'],ref['z']
        if x>A or x+15<a or z>B or z+15<b:
            continue
        path = resource_file(out, ref['template'], template=True)
        if sha(path.read_bytes()) != ref['sha256']:
            raise ValueError(f'城镇切片摘要不符：{path}')
        _, tile = read_gzipped_nbt(path)
        palette = [state_string(row) for row in tile['palette']]
        cells = {tuple(row['pos']): (palette[row['state']], '', '') for row in tile['blocks']}
        yield ref, path, cells, tile


def repair(out, bounds):
    city_path = out/'data/yuanxian/capitals/v4/capital_lingyue/city.json'
    city = json.loads(city_path.read_text())
    ground = ground_reader(out, city)
    tiles = list(load_tiles(out, city, bounds))
    blocks = {(ref['x']+x,y,ref['z']+z): row[0] for ref,_,cells,_ in tiles for (x,y,z),row in cells.items()}
    removed = unsupported(blocks, ground, bounds)
    if not removed:
        return 0
    per_tile = defaultdict(set)
    for x,y,z in removed:
        per_tile[x&~15,z&~15].add((x&15,y,z&15))
    for ref,path,cells,tile in tiles:
        marks = per_tile.get((ref['x'],ref['z']))
        if not marks:
            continue
        tags = block_entities(path)
        if any(p in tags for p in marks):
            raise ValueError('下市支撑清理碰到功能方块')
        for p in marks:
            del cells[p]
        count,palette,_ = write_tile(path,cells,city['size'][1],tags,market_horses=tile.get('market_horses',[]))
        ref.update(bytes=path.stat().st_size, sha256=sha(path.read_bytes()), block_count=count, palette_count=palette)
    city['coverage']['recorded_blocks'] = sum(ref['block_count'] for ref in city['tiles'])
    write(city_path, city)
    return len(removed)


def verify_spawn_street(out, street):
    """从成品切片确认街面及出生落脚区，检查范围含原生落脚搜索的五格宽。"""
    city = json.loads((out/f"data/yuanxian/capitals/v4/capital_{street['region']}/city.json").read_text())
    x,z = street['local']
    if not (2 <= x < city['size'][0]-2 and 2 <= z < city['size'][2]-2):
        raise ValueError('初始城街道出生点越界')
    ground = ground_reader(out, city)
    floor = ground(x,z)
    road = next((r for r in city['roads'] if r['id'] == street['road']), None)
    if road is None or [x,floor,z] not in road['points']:
        raise ValueError('初始城出生点必须位于铺好的主街地面')
    tiles = load_tiles(out, city, (x-2, floor, z-2, x+2, floor+2, z+2))
    blocks = {(ref['x']+u,y,ref['z']+v): row[0] for ref,_,cells,_ in tiles for (u,y,v),row in cells.items()}
    for xx in range(x-2,x+3):
        for zz in range(z-2,z+3):
            if ground(xx,zz) > floor or any((xx,y,zz) in blocks and blocks[xx,y,zz] not in ('minecraft:air','minecraft:cave_air')
                                             for y in (floor+1,floor+2)):
                raise ValueError(f'初始城主街出生区上方受阻：{xx} {zz}')
    support = blocks.get((x,floor,z), '').split('[', 1)[0]
    if support.startswith('yuanxian:manor_town_'):
        return
    # 分城施工先检查本城清单；合并导出时构件已归入八城共用目录。
    directory = out/'data/yuanxian/quarters'
    local = directory/(street['region']+'.json')
    catalog = json.loads((local if local.exists() else directory/'catalog.json').read_bytes())
    if not any(support == 'yuanxian:'+bank['id'] and bank['full'] and bank['sound'] == 'stone'
               for bank in catalog['banks']):
        raise ValueError('初始城出生点缺少主街铺面支撑')
