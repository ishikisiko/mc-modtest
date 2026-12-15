"""朔仓城：雪岭、冰湖、巡墙道与街灯采用整城定稿，设施从正式模板搬入。"""
import json
from math import hypot

import numpy as np

from qianji.runtime_export import sign_payload
from .terrain import FRAME, LAMP, PAVE, SOURCE, STONE, WARM, route_rows, wall_points
from province_capitals.vegetation import enclosed_columns, prune_tree_scenery

PLAN = SOURCE.with_name('beiyuan.json')
FIELD = SOURCE.with_name('beiyuan.npz')
MATERIALS = {
    'air': 'minecraft:air',
    '积雪': 'minecraft:snow_block', '风扫薄雪': 'yuanxian:manor_beiyuan_snow',
    '风脊层岩': 'minecraft:andesite', '砾石冰岸': 'minecraft:gravel',
    '冰湖': 'minecraft:packed_ice', '深冰': 'minecraft:blue_ice', '冰纹': 'minecraft:calcite',
    '青灰砌石': 'yuanxian:manor_beiyuan_stone', '压顶条石': STONE,
    '深灰墙基': 'yuanxian:manor_beiyuan_stone_dark',
    '街面石板': PAVE, '货道石板': 'yuanxian:manor_beiyuan_paving', '踏步': STONE,
    '梁柱': FRAME, '木铺板': 'minecraft:spruce_planks',
    '青黑瓦': 'yuanxian:manor_beiyuan_roof', '檐上雪瓦': 'yuanxian:manor_beiyuan_snow',
    '瓦脊': 'yuanxian:manor_beiyuan_edge', '乌铁': 'yuanxian:manor_town_forged_iron',
    '暗赭旗布': 'yuanxian:manor_beiyuan_cloth', '灯芯': LAMP, '货箱': 'minecraft:barrel',
    '整平的待建地': 'minecraft:grass_block', '旧街青石': PAVE,
    '青石路沿': STONE, '廊下片石': WARM, '泥灰薄雪': 'yuanxian:manor_beiyuan_snow',
    'minecraft:spruce_log': 'minecraft:spruce_log[axis=y]',
    'minecraft:spruce_leaves': 'minecraft:spruce_leaves[persistent=true,distance=1,waterlogged=false]',
    'minecraft:snow·积雪': 'minecraft:snow[layers=1]',
}


def native_sites(city):
    sites = {}
    for building in city['buildings']:
        x, _, z = building['bounds']['min']
        X, _, Z = building['bounds']['max']
        key = 'manor' if building['id'] == 'lord_manor' else building['id']
        sites[key] = dict(box=[x, z, X+1, Z+1], entry_y=building['entrance'][1])
    for key, row in [('qianji', city['qianji']), ('player_land', city['player_housing'][0])]:
        sites[key] = dict(box=row['bounds'], entry_y=row['entry'][1])
    for row in city['waystones']:
        x, y, z = row['position']
        sites[row['id']] = dict(box=[x-4, z-4, x+5, z+5], entry_y=y)
    return sites


def layout(w, cfg):
    plan = json.loads(PLAN.read_text())
    plan['old'] = native_sites(w.city)
    # 原城的街面读回和园林审计只对应旧地块。
    w.city['status'].pop('street_readback', None)
    for key in ('checks', 'construction_audit'):
        w.city['blueprint'].pop(key, None)
    lift = cfg['lift']
    # 地表按 Z,X 排列，地上构件按 Y,Z,X 排列。东、南边缘补齐到整区块。
    with np.load(FIELD, allow_pickle=False) as field:
        ground = field['ground']
        d, width = ground.shape
        pad = ((0, w.d-d), (0, w.w-width))
        w.ground = np.pad(ground.astype(np.int16), pad, mode='edge') + lift
        palette = np.array([w.code(MATERIALS[key]) for key in field['palette']], np.uint16)
        z, x = np.indices(w.ground.shape)
        w.blocks[w.ground, z, x] = palette[np.pad(field['surface'], pad, mode='edge')]
        scenery = field['scenery']
        inside = enclosed_columns(w.w, w.d, wall_points(cfg, plan, 'beiyuan'))
        prune_tree_scenery(scenery, field['palette'].tolist(), ground, inside)
        y, z, x = np.nonzero(scenery)
        w.blocks[y+lift, z, x] = palette[scenery[y, z, x]]
    w.routes = [(name, width, [[x, int(w.ground[z, x])-lift, z] for x, z in path])
                for name, width, path in plan['routes']]
    route_rows(w, cfg['scale'], lift)
    return plan


GOODS = {
    'soup': 'yuanxian:market_food_serving', 'candy': 'yuanxian:market_candy_rack',
    'noodles': 'yuanxian:market_food_serving', 'fur': 'minecraft:light_gray_wool',
    'wood': 'minecraft:spruce_log[axis=x]', 'skewer': 'yuanxian:market_food_serving',
    'tea': 'yuanxian:market_ceramic_jars', 'grain': 'yuanxian:market_provision_sack',
}
AWNINGS = {
    'oat': 'minecraft:brown_wool', 'rice': 'minecraft:white_wool',
    'russet': 'yuanxian:market_awning_red', 'blue': 'yuanxian:market_awning_indigo',
}


def stall(w, name, x, z, width, depth, turn, cloth, roof, shop):
    y = int(w.ground[z, x])
    dx, dz, facing = [(0, 1, 'south'), (1, 0, 'east'), (0, -1, 'north'), (-1, 0, 'west')][turn]

    def pos(side, height, front):
        return x + side*dz + front*dx, y + height, z - side*dx + front*dz

    left, right = -(width//2), (width-1)//2
    back, front = -(depth//2), (depth-1)//2
    enclosed = roof in ('gable', 'shed')
    for side in range(left, right+1):
        for row in range(back, front+1):
            u, _, v = pos(side, 0, row)
            w.ground[v, u] = y
            w.set(u, y, v, 'minecraft:spruce_planks')
            if row == back and enclosed:
                for h in range(1, 4):
                    w.set(u, y+h, v, 'minecraft:spruce_planks')
            if side in (left, right) and row in (back, front):
                for h in range(1, 5):
                    w.set(u, y+h, v, FRAME)
            if enclosed:
                rise = min(row-back, front-row) if roof == 'gable' else (front-row)//3
                w.set(u, y+5+rise, v, MATERIALS['青黑瓦'])
                if rise:
                    w.set(u, y+4+rise, v, MATERIALS['青黑瓦'])
                    w.set(u, y+6+rise, v, 'minecraft:snow[layers=1]')
            else:
                w.set(u, y+4, v, AWNINGS[cloth])
        w.set(*pos(side, 4, front), FRAME)
        w.set(*pos(side, 4, front+1), AWNINGS[cloth])
        if side in (left, right):
            w.set(*pos(side, 3, front+1), 'yuanxian:market_red_lamp' if cloth == 'russet' else LAMP)
        elif side:
            w.set(*pos(side, 1, front), 'yuanxian:market_counter')
            if abs(side) == 1:
                w.set(*pos(side, 2, front), GOODS[shop])
    w.set(*pos(left+1, 1, back+1), 'yuanxian:market_shelf')
    if roof == 'braze':
        w.set(*pos(right-1, 1, back+1), 'minecraft:smoker')
    counter = pos(0, 1, front)
    w.set(*counter, 'yuanxian:market_trade_'+shop)
    buyer = pos(0, 1, front+1)
    w.set(*pos(0, 0, front+1), PAVE)
    label = pos(0, 3, front+1)
    w.set(*pos(0, 3, front), FRAME)
    w.set(*label, f'minecraft:dark_oak_wall_sign[facing={facing},waterlogged=false]')
    w.entities[label] = dict(block='minecraft:dark_oak_wall_sign', payload=sign_payload(name))
    w.city['street_signs'].append(dict(name=name, position=list(label)))
    a, _, b = pos(left, 0, back)
    A, _, B = pos(right, 0, front)
    w.city['market'].append(dict(id=shop, name=name, counter=list(counter), position=list(buyer),
                                 bounds=[min(a,A), min(b,B), max(a,A)+1, max(b,B)+1]))


def lantern_span(w, x, z, X, Z, y):
    for u, v in ((x, z), (X, Z)):
        w.blocks[w.ground[v, u]+1:y+1, v, u] = w.code(FRAME)
    length = hypot(X-x, Z-z)
    steps = max(abs(X-x), abs(Z-z))
    axis = 'x' if abs(X-x) >= abs(Z-z) else 'z'
    for i in range(1, steps):
        u, v = round(x+(X-x)*i/steps), round(z+(Z-z)*i/steps)
        w.set(u, y, v, f'minecraft:chain[axis={axis},waterlogged=false]')
    for i, distance in enumerate(np.arange(2, length-1, 2.75)):
        u, v = round(x+(X-x)*distance/length), round(z+(Z-z)*distance/length)
        drop = 2 if length/4 < distance < 3*length/4 else 1
        if drop == 2:
            w.set(u, y-1, v, 'minecraft:chain[axis=y,waterlogged=false]')
        w.set(u, y-drop, v, LAMP if i%3 else 'yuanxian:market_red_lamp')


def public_lights(w, plan, lift):
    # 巡墙灯坐在垛口，墙脚灯和街灯分别用矮座、木灯杆。宅院沿用已有屋檐。
    roads = {(x, z) for r in w.route_rows for x, _, z in r['points']}
    roads.update((p['position'][0], p['position'][2]) for p in w.city['market'])
    for x, h, z, kind in plan['lights']:
        y = h + lift
        if kind in ('sconce', 'wall-gate', 'eave', 'door', 'court-lamp'):
            if w.blocks[y, z, x]:
                continue
            if w.blocks[y+1, z, x] or w.blocks[y-1, z, x]:
                w.set(x, y, z, LAMP)
                continue
            # 挑檐下的灯用短链吊住；没有檐口的院内灯改落在矮座上。
            if w.blocks[y+2, z, x]:
                w.set(x, y+1, z, 'minecraft:chain[axis=y]')
                w.set(x, y, z, LAMP)
                continue
        if kind == 'wall-tower':
            continue  # 角楼的檐灯已经随楼体放置。
        if (x, z) in roads:
            continue
        floor = int(w.ground[z, x])
        if kind in ('wall-top', 'pier', 'bollard', 'wall-inside', 'wall-outside'):
            while floor+1 < w.h and w.blocks[floor+1, z, x]:
                floor += 1
        height = 3 if kind == 'street' else 2
        if not w.blocks[floor+1:floor+height+1, z, x].any():
            w.set(x, floor+1, z, FRAME if height == 3 else STONE)
            if height == 3:
                w.set(x, floor+2, z, 'minecraft:spruce_fence')
            w.set(x, floor+height, z, LAMP)


def dress(w, cfg, plan):
    w.city.update(market=[], street_signs=[])
    for row in plan['market']:
        stall(w, *row)
    for x, z, X, Z, h in plan['spans']:
        lantern_span(w, x, z, X, Z, h+cfg['lift'])
    for x, z in plan['tables']:
        y = int(w.ground[z, x])
        for dx in (-1, 0, 1):
            w.set(x+dx, y+1, z, 'yuanxian:market_counter')
            for dz in (-1, 1):
                w.set(x+dx, y+1, z+dz, 'minecraft:spruce_slab[type=bottom]')
        w.set(x, y+2, z, 'yuanxian:market_food_serving')
    x, z = plan['brazier']
    y = int(w.ground[z, x])
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            w.set(x+dx, y+1, z+dz, 'minecraft:polished_andesite_slab[type=bottom]')
    w.set(x, y+1, z, 'minecraft:campfire[lit=true]')
    public_lights(w, plan, cfg['lift'])
    for shop in w.city['market']:
        x, y, z = shop['position']
        if not w.blocks[y-1, z, x] or w.blocks[y:y+2, z, x].any() or y <= w.ground[z, x]:
            raise ValueError(('摊位前缺少交易站位', shop['name']))
