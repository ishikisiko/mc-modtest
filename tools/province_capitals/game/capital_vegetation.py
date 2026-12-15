"""为当前州城导出装饰保留区；城外的空地仍使用当地群系。"""
import json

from province_capitals.game.compile import write
from province_capitals.game.market_support import ground_reader, load_tiles
from province_capitals.vegetation import enclosed_columns
from worldplan.decoration import encode_columns


def protect_columns(inside, top_block, ground, slices):
    mask = inside.copy()
    # 施工图会用草地和泥地表现地表斑块，即使所在城市的默认地基材质是石头。
    natural_tops = {top_block, 'minecraft:grass_block', 'minecraft:mud'}
    for ref, _, cells, _ in slices:
        tx, tz = ref['x'], ref['z']
        for (u,y,v), row in cells.items():
            x,z = tx+u,tz+v
            if not mask[z,x]:
                top = ground(x,z)
                # 保护结构占格、显式净空及铺地。自然表层和地基可以承托群系装饰。
                if y > top or (y == top and row[0].partition('[')[0] not in natural_tops):
                    mask[z,x] = True
    return mask


def compile_columns(out, definition):
    path = out/f"data/yuanxian/capitals/v4/{definition['city_id']}/city.json"
    city = json.loads(path.read_text())
    w,h,d = city['size']
    boundary = city['town_wall']['points'] if 'town_wall' in city else city['city_polygon']
    inside = enclosed_columns(w,d,boundary)
    ground = ground_reader(out,city)
    mask = protect_columns(inside, city['terrain']['top_block'], ground,
                           load_tiles(out,city,(0,0,0,w-1,h-1,d-1)))
    city['terrain']['decoration_columns'] = encode_columns(mask)
    write(path,city)
    return int(mask.size-mask.sum())
