"""朔仓城：雪岭、冰湖、巡墙道与街灯采用整城定稿，设施从正式模板搬入。

夜市的摊位、灯串、炉火广场、桌凳和行人由 beiyuan_preview.py 从 12-12 体素预览换成 1/64 细木作。
"""
import json

import numpy as np

from . import gate_fittings, masonry, northern_gate
from .gate_gallery import block
from .donghuang_market import counters, open_counters
from .street_details import install
from .terrain import FRAME, LAMP, PAVE, SOURCE, STONE, WARM, market_field, route_rows, wall_points
from province_capitals.vegetation import collect_trees, enclosed_columns

PLAN = SOURCE.with_name('beiyuan.json')
FIELD = SOURCE.with_name('beiyuan.npz')
MARKET = market_field('beiyuan')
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
        points = wall_points(cfg, plan, 'beiyuan')
        inside = enclosed_columns(w.w, w.d, points)
        collect_trees(w, scenery, field['palette'].tolist(), ground, inside, palette, lift)
        y, z, x = np.nonzero(scenery)
        w.blocks[y+lift, z, x] = palette[scenery[y, z, x]]
        masonry.cladding(w, cfg, points, MATERIALS['青灰砌石'])
        snow_towers(w, cfg, plan)
    w.routes = [(name, width, [[x, int(w.ground[z, x])-lift, z] for x, z in path])
                for name, width, path in plan['routes']]
    route_rows(w, cfg['scale'], lift)
    return plan


def snow_towers(w, cfg, plan):
    style = cfg['masonry']
    replace = [w.ids[MATERIALS[k]] for k in ('梁柱', '青黑瓦', '檐上雪瓦', '瓦脊', '积雪', '灯芯')]
    for i in cfg['tower_vertices']:
        x, z = plan['wall'][i]
        deck = masonry.tower_deck(w, x, z, 5, style)
        # 两侧登岭的巡道有时高出台面，只撤换台上的旧木楼和雪瓦。
        old = w.blocks[deck+1:deck+13, z-6:z+7, x-6:x+7]
        old[np.isin(old, replace)] = 0

        def put(dx, y, dz, state):
            w.set(x+dx, y, z+dz, state)

        northern_gate.lookout(put, 0, deck, snow=True)


def public_lights(w, plan, cfg):
    # 巡墙灯坐在垛口，墙脚灯和街灯分别用矮座、木灯杆。宅院沿用已有屋檐。
    roads = {(x, z) for r in w.route_rows for x, _, z in r['points']}
    roads.update((p['position'][0], p['position'][2]) for p in w.city['market'])
    towers = [plan['wall'][i] for i in cfg['tower_vertices']]
    for x, h, z, kind in plan['lights']:
        y = h + cfg['lift']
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
        if kind == 'wall-tower' or any(abs(x-u) <= 5 and abs(z-v) <= 5 for u, v in towers):
            continue  # 角楼的檐灯已经随楼体放置。
        if (x, z) in roads:
            continue
        floor = int(w.ground[z, x])
        if kind in ('wall-top', 'pier', 'bollard', 'wall-inside', 'wall-outside'):
            while floor+1 < w.h and w.blocks[floor+1, z, x]:
                floor += 1
        height = 3 if kind == 'street' else 2
        if not w.blocks[floor+1:floor+height+1, z, x].any():
            if kind in ('wall-top', 'wall-inside', 'wall-outside'):
                w.set(x, floor+1, z, block('polished_andesite'))
                w.set(x, floor+2, z, block('lantern', hanging='false', waterlogged='false'))
                continue
            w.set(x, floor+1, z, FRAME if height == 3 else STONE)
            if height == 3:
                w.set(x, floor+2, z, 'minecraft:spruce_fence')
            w.set(x, floor+height, z, LAMP)


def dress(w, cfg, plan, out):
    """八处夜市摊位、灯串、炉火广场和桌凳照 12-12 体素预览落成细木作，柜台和买家站位随预览柜面确定。"""
    city = w.city
    w.walkways = getattr(w, 'walkways', {})
    with np.load(MARKET, allow_pickle=False) as data:
        field = {k: data[k] for k in data.files}
    names = field['shops'].tolist()
    shops = [dict(id=shop, name=name) for name, *_, shop in plan['market'] if shop is not None]
    wanted = [row['name'] for row in shops]
    found = counters(w, field, dict(zip(names, field['floors'].tolist())), wanted)
    missing = [name for name in wanted if name not in found]
    if missing:
        raise ValueError(('预览里找不到这些摊位的柜面', missing))
    targets = open_counters(w, [(row, found[row['name']]) for row in shops])
    city['market'] = shops
    city['street_signs'] = [dict(name=title, position=[round(v) for v in position])
                            for title, position in zip(field['signs'].tolist(), field['sign_positions'].tolist())]
    public_lights(w, plan, cfg)
    gate_fittings.hang(w, field)
    install(w, field, targets, out)
