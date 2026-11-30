"""Generate forge minerals and material tags from the authored mineral catalogue."""

import json

from tools.gen_alchemy_assets import Canvas, png
from tools.ingot_shape import draw as draw_ingot
from tools.ore_textures.generate import overlay


def catalogue(root):
    return json.loads((root / 'tools/forging/minerals.json').read_text())


def language(root):
    names = {
        'tag.item.yuanxian.forging_materials.foundation_set_ingots': '任意筑基套装锭',
        'tag.item.yuanxian.forging_materials.golden_set_ingots': '任意金丹套装锭',
        'tag.item.yuanxian.forging_materials.bone_qi_refining': '炼气妖兽骨',
        'tag.item.yuanxian.forging_materials.bone_foundation_establishment': '筑基妖兽骨',
        'tag.item.yuanxian.forging_materials.core_nascent_soul': '元婴妖丹',
        'tag.item.yuanxian.forging_materials.sun_amber_heat': '凝火芯或灰傀蓄热腔',
    }
    menu = {
        'title': '炉方',
        'operation.0': '炼锭', 'operation.1': '压块', 'operation.2': '拆块', 'operation.3': '扩建件',
        'action.0': '开炉炼锭', 'action.1': '压成锭块', 'action.2': '拆回金属锭', 'action.3': '炼制扩建件',
        'station': '需要%s成型', 'result': '%s ×%s', 'realm': '需要%s境界', 'realm_array': '需要%s境界和完整玄枢鼎',
        'status.0': '从背包和灵石袋扣取所列材料',
        'status.1': '制作完成，请取出右侧产物',
        'status.2': '请先取出产物',
        'status.3': '修为还没达到这张配方的要求',
        'status.4': '请在完整的玄枢炼器鼎操作',
        'status.5': '炼器鼎正在使用，请等当前炉次结束',
        'status.6': '背包或灵石袋中的材料不足',
        'status.7': '当前鼎的档位不足，请查看配方要求',
    }
    names.update({f'screen.yuanxian.ingot_forge.{key}': text for key, text in menu.items()})
    for ore, spec in catalogue(root).items():
        names[f'block.yuanxian.{ore}'] = spec['name']
        names[f'item.yuanxian.{spec["raw"]}'] = spec['raw_name']
        if 'ingot' in spec:
            names[f'item.yuanxian.{spec["ingot"]}'] = spec['ingot_name']
    return names


def ore_tags(specs):
    return [f'#c:ores/{ore.removesuffix("_ore")}' for ore in specs]


def drop(ore, raw):
    silk = {'condition': 'minecraft:match_tool', 'predicate': {'predicates': {'minecraft:enchantments': [
        {'enchantments': 'minecraft:silk_touch', 'levels': {'min': 1}}
    ]}}}
    return {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [
        {'type': 'minecraft:alternatives', 'children': [
            {'type': 'minecraft:item', 'name': f'yuanxian:{ore}', 'conditions': [silk]},
            {'type': 'minecraft:item', 'name': f'yuanxian:{raw}', 'functions': [
                {'function': 'minecraft:apply_bonus', 'enchantment': 'minecraft:fortune',
                 'formula': 'minecraft:ore_drops'},
                {'function': 'minecraft:explosion_decay'}]}
        ]}
    ]}]}


def replacement(target):
    if target.startswith('#'):
        return {'predicate_type': 'minecraft:tag_match', 'tag': target[1:]}
    return {'predicate_type': 'minecraft:block_match', 'block': target}


def heights(spec):
    if 'height' in spec:
        low, high = spec['height']
        return [{'type': 'minecraft:height_range', 'height': {'type': 'minecraft:uniform',
                 'min_inclusive': {'absolute': low}, 'max_inclusive': {'absolute': high}}}]
    shallow, deep = spec['surface_depth']
    if not 0 < shallow <= deep <= 64 or deep - shallow > 32:
        raise ValueError(f'Invalid ore depth: {shallow}, {deep}')
    # The vanilla placement codec permits only -16..16 per offset. Apply the
    # fixed descent in steps, then sample the remaining interval uniformly.
    center = (shallow + deep) // 2
    result = [{'type': 'minecraft:heightmap', 'heightmap': 'WORLD_SURFACE_WG'}]
    remaining = center
    while remaining:
        step = min(16, remaining)
        result.append({'type': 'minecraft:random_offset', 'xz_spread': 0, 'y_spread': -step})
        remaining -= step
    result.append({'type': 'minecraft:random_offset', 'xz_spread': 0,
                   'y_spread': {'type': 'minecraft:uniform', 'min_inclusive': center - deep,
                                'max_inclusive': center - shallow}})
    return result


def item_art(shades, *, ingot=False, jade=False):
    shadow, body, light, shine = [tuple(color) for color in shades]
    canvas = Canvas()
    if ingot:
        draw_ingot(canvas, shadow, body, light)
        canvas.line(9, 12, 24, 9, shine)
        canvas.line(8, 21, 23, 17, shine)
        canvas.line(7, 24, 25, 20, body)
    elif jade:
        canvas.poly([(4, 20), (9, 9), (19, 6), (27, 13), (28, 23), (21, 27), (9, 26)], shadow)
        canvas.poly([(5, 20), (9, 9), (19, 6), (27, 13), (22, 16), (12, 22)], body)
        canvas.poly([(9, 9), (19, 6), (23, 10), (16, 14), (12, 11)], light)
        canvas.poly([(12, 22), (16, 14), (22, 16), (21, 25)], light)
        canvas.line(10, 10, 19, 7, shine)
        canvas.line(12, 21, 17, 15, shine)
    else:
        canvas.poly([(4, 23), (7, 15), (13, 14), (16, 9), (23, 10), (28, 15), (28, 23),
                     (21, 26), (15, 25), (11, 28), (5, 27)], shadow)
        canvas.poly([(6, 23), (8, 16), (14, 16), (16, 10), (23, 11), (27, 15), (23, 19),
                     (15, 20), (10, 25)], body)
        canvas.poly([(8, 17), (13, 16), (15, 19), (11, 22), (8, 21)], light)
        canvas.poly([(16, 11), (22, 11), (25, 14), (21, 17), (16, 15)], light)
        canvas.line(17, 11, 22, 12, shine)
        canvas.line(9, 17, 13, 17, shine)
        canvas.put(23, 19, shine)
    canvas.outline((18, 22, 27))
    return png(canvas.rows)


def export(root, out, put, block_tag):
    base = root / 'src/main/resources'
    data = 'data/yuanxian/'
    assets = 'assets/yuanxian/'
    specs = catalogue(root)
    blocks = [f'yuanxian:{ore}' for ore in specs]
    block_tag('minecraft', 'mineable/pickaxe', blocks)
    rock = json.loads((root / 'tools/ore_textures/textures.json').read_text())['bases']

    def item_model(item, sprite):
        put(f'{assets}models/item/{item}.json', {'parent': 'minecraft:item/generated',
            'textures': {'layer0': f'yuanxian:item/{item}'}})
        out[base / f'{assets}textures/item/{item}.png'] = sprite

    for ore, spec in specs.items():
        raw = spec['raw']
        ore_id = f'yuanxian:{ore}'
        ore_model = f'yuanxian:block/{ore}'
        shades = spec['shades']
        block_tag('minecraft', f'needs_{spec["tool"]}_tool', [ore_id])
        put(f'{assets}blockstates/{ore}.json', {'variants': {'': {'model': ore_model}}})
        put(f'{assets}models/block/{ore}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': ore_model}})
        put(f'{assets}models/item/{ore}.json', {'parent': ore_model})
        out[base / f'{assets}textures/block/{ore}.png'] = png(overlay(
            rock[spec['base']], spec['clusters'], dict(zip('smlh', shades, strict=True))))
        item_model(raw, item_art(shades, jade='ingot' not in spec))
        put(f'{data}loot_table/blocks/{ore}.json', drop(ore, raw))
        for registry in ('item', 'block'):
            put(f'data/c/tags/{registry}/ores/{ore.removesuffix("_ore")}.json', {'replace': False, 'values': [ore_id]})
        put(f'{data}worldgen/configured_feature/{ore}.json', {'type': 'minecraft:ore', 'config': {
            'size': spec['size'], 'discard_chance_on_air_exposure': 0.0,
            'targets': [{'target': replacement(target), 'state': {'Name': ore_id}} for target in spec['targets']],
        }})
        put(f'{data}worldgen/placed_feature/{ore}.json', {'feature': ore_id, 'placement': [
            {'type': 'minecraft:count', 'count': spec['attempts']}, {'type': 'minecraft:in_square'},
            *heights(spec), {'type': 'minecraft:biome'},
        ]})
        put(f'{data}neoforge/biome_modifier/add_{ore}.json', {'type': 'neoforge:add_features',
            'biomes': spec['biomes'], 'features': [ore_id], 'step': 'underground_ores'})
        if 'ingot' in spec:
            ingot = spec['ingot']
            item_model(ingot, item_art(shades, ingot=True))
            for kind in spec['cooking']:
                put(f'{data}recipe/{ingot}_from_{kind}.json', {'type': f'minecraft:{kind}', 'category': 'misc',
                    'ingredient': {'item': f'yuanxian:{raw}'}, 'result': {'id': f'yuanxian:{ingot}', 'count': 1},
                    'experience': 0.7, 'cookingtime': 200 if kind == 'smelting' else 100})

    beast_materials = json.loads((root / 'tools/beast_materials/catalogue.json').read_text())
    for kind, realm in [('bone', 'qi_refining'), ('bone', 'foundation_establishment'), ('core', 'nascent_soul')]:
        put(f'{data}tags/item/forging_materials/{kind}_{realm}.json', {'replace': False, 'values': [
            f'yuanxian:beast_{kind}_{realm}_{rarity["id"]}' for rarity in beast_materials['rarities']]})
    put(f'{data}tags/item/forging_materials/sun_amber_heat.json', {'replace': False,
        'values': ['yuanxian:cooled_ember_core', 'yuanxian:lava_golem_heat_chamber']})
