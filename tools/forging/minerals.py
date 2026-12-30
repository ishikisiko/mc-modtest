"""Generate forge minerals and material tags from the authored mineral catalogue."""

import json

from tools.gen_alchemy_assets import Canvas, png
from tools.ingot_shape import draw as draw_ingot
from tools.forging import mineral_art, mineral_icons


EXTRA_BLOCKS = {
    'frost_trace': '霜纹岩', 'tide_crystal_bed': '潮晶座', 'thunder_crystal_ore': '雷晶矿',
    'petrified_log': '硅化木', 'amber_heart': '木珀树心', 'gengjin_mother': '庚金矿母',
}
EXTRA_ITEMS = {
    'silver_wire': '银丝', 'thunder_crystal': '雷晶', 'insect_amber': '虫珀', 'gengjin_core': '完整庚金',
}
VARIANTS = {'amber_ore': 'amber_heart', 'thunder_sand_ore': 'thunder_crystal_ore'}
ALTERNATIVES = {
    'moon_metal': ('寒铁锭或玄铁锭', ['yuanxian:cold_iron_ingot', 'yuanxian:xuantie_ingot']),
    'lightning_crystal': ('雷晶或紫水晶碎片', ['yuanxian:thunder_crystal', 'minecraft:amethyst_shard']),
    'sea_crystal': ('潮晶或海晶砂粒', ['yuanxian:tide_crystal', 'minecraft:prismarine_crystals']),
    'tree_resin': ('木珀或镰背树脂', ['yuanxian:wood_amber', 'yuanxian:buttress_mantis_resin']),
}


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
        'operation.0': '炼锭', 'operation.1': '压块', 'operation.2': '拆块', 'operation.3': '构件',
        'action.0': '开炉炼锭', 'action.1': '压成锭块', 'action.2': '拆回金属锭', 'action.3': '炼制构件',
        'station': '需要%s成型', 'result': '%s ×%s', 'realm': '需要%s境界', 'realm_array': '需要%s境界和完整玄枢鼎',
        'status.0': '从背包和灵石袋扣取所列材料',
        'status.1': '制作完成，请取出右侧产物',
        'status.2': '请先取出产物',
        'status.3': '修为还没达到这张配方的要求',
        'status.4': '请在完整的玄枢炼器鼎操作',
        'status.5': '炼器鼎正在使用，请等当前炉次结束',
        'status.6': '背包或灵石袋中的材料不足',
        'status.7': '当前鼎的档位不足，请查看配方要求',
        'status.8': '请先取回装备', 'status.9': '这件装备无法执行该工序',
        'upgrades.open': '装备改造', 'upgrades.insert': '放入套装兵器、工具、防具或飞剑',
    }
    names.update({f'screen.yuanxian.ingot_forge.{key}': text for key, text in menu.items()})
    names.update({f'block.yuanxian.{key}': title for key, title in EXTRA_BLOCKS.items()})
    names.update({f'item.yuanxian.{key}': title for key, title in EXTRA_ITEMS.items()})
    names.update({f'tag.item.yuanxian.forging_materials.{key}': title for key, (title, _) in ALTERNATIVES.items()})
    for ore, spec in catalogue(root).items():
        names[f'block.yuanxian.{ore}'] = spec['name']
        names[f'item.yuanxian.{spec["raw"]}'] = spec['raw_name']
        if 'ingot' in spec:
            names[f'item.yuanxian.{spec["ingot"]}'] = spec['ingot_name']
    return names


def ore_tags(specs):
    return [f'#c:ores/{ore.removesuffix("_ore")}' for ore in specs]


def fixed_drop(item):
    return {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [
        {'type': 'minecraft:item', 'name': item, 'functions': [{'function': 'minecraft:explosion_decay'}]}]}]}


def drop(ore, raw, *, fortune=True):
    silk = {'condition': 'minecraft:match_tool', 'predicate': {'predicates': {'minecraft:enchantments': [
        {'enchantments': 'minecraft:silk_touch', 'levels': {'min': 1}}
    ]}}}
    functions = []
    if fortune:
        functions.append({'function': 'minecraft:apply_bonus', 'enchantment': 'minecraft:fortune',
                          'formula': 'minecraft:ore_drops'})
    functions.append({'function': 'minecraft:explosion_decay'})
    return {'type': 'minecraft:block', 'pools': [{'rolls': 1, 'entries': [
        {'type': 'minecraft:alternatives', 'children': [
            {'type': 'minecraft:item', 'name': f'yuanxian:{ore}', 'conditions': [silk]},
            {'type': 'minecraft:item', 'name': raw if ':' in raw else f'yuanxian:{raw}', 'functions': functions}
        ]}
    ]}]}


def extra_recipes(put):
    def ingredient(key):
        return {'tag': key[1:]} if key.startswith('#') else {'item': key}

    def craft(name, output, count, *inputs):
        put(f'data/yuanxian/recipe/{name}.json', {
            'type': 'minecraft:crafting_shapeless', 'category': 'misc',
            'ingredients': [ingredient(key) for key in inputs], 'result': {'id': output, 'count': count}})

    stone = '#c:spirit_stones/low_grade'
    craft('spiritual_ink_from_cinnabar', 'yuanxian:spiritual_ink', 8, 'yuanxian:cinnabar', 'minecraft:ink_sac', stone)
    craft('silver_wire', 'yuanxian:silver_wire', 4, 'yuanxian:silver_ingot')
    craft('silver_talisman_paper', 'yuanxian:talisman_paper', 12, 'minecraft:paper', 'yuanxian:silver_wire', stone)
    craft('silver_crystal_channel', 'yuanxian:crystal_channel', 4, 'yuanxian:silver_wire', 'yuanxian:silver_wire',
          'minecraft:polished_deepslate_slab', 'minecraft:polished_deepslate_slab')
    craft('magnetic_mine_head', 'yuanxian:mine_head', 1, 'yuanxian:magnetite', 'minecraft:iron_pickaxe',
          'minecraft:copper_ingot', 'minecraft:redstone')
    craft('magnetic_hopper', 'minecraft:hopper', 1, 'yuanxian:magnetite', 'minecraft:chest',
          'minecraft:iron_ingot', 'minecraft:iron_ingot')
    craft('tide_seal_disc', 'yuanxian:seal_disc_crystal', 1, 'yuanxian:tide_crystal', 'minecraft:copper_ingot', 'minecraft:paper')
    craft('thunder_rod', 'minecraft:lightning_rod', 1, 'yuanxian:thunder_sand', 'minecraft:copper_ingot')
    craft('amber_soil', 'yuanxian:spirit_soil', 2, 'yuanxian:wood_amber', 'minecraft:dirt', 'minecraft:dirt', stone)
    craft('insect_amber_soil', 'yuanxian:spirit_soil', 4, 'yuanxian:insect_amber', *['minecraft:dirt'] * 4, stone)
    craft('gengjin_ingot_from_core', 'yuanxian:gengjin_ingot', 2, 'yuanxian:gengjin_core')


def replacement(target):
    if target.startswith('#'):
        return {'predicate_type': 'minecraft:tag_match', 'tag': target[1:]}
    return {'predicate_type': 'minecraft:block_match', 'block': target}


def heights(spec):
    if spec.get('floor') == 'underwater':
        return [{'type': 'minecraft:heightmap', 'heightmap': 'WORLD_SURFACE_WG'}]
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


def deposit(put, name, ore_id, spec):
    data = 'data/yuanxian/'
    feature_id = 'yuanxian:' + name
    feature = 'yuanxian:' + spec['feature'] if 'feature' in spec else 'minecraft:ore'
    put(f'{data}worldgen/configured_feature/{name}.json', {'type': feature, 'config': {
        'size': spec['size'], 'discard_chance_on_air_exposure': 0.0,
        'targets': [{'target': replacement(target), 'state': {'Name': ore_id}} for target in spec['targets']],
    }})
    frequency = ({'type': 'minecraft:rarity_filter', 'chance': spec['rarity']} if 'rarity' in spec
                 else {'type': 'minecraft:count', 'count': spec['attempts']})
    put(f'{data}worldgen/placed_feature/{name}.json', {'feature': feature_id, 'placement': [
        frequency, {'type': 'minecraft:in_square'}, *heights(spec), {'type': 'minecraft:biome'},
    ]})
    put(f'{data}neoforge/biome_modifier/add_{name}.json', {'type': 'neoforge:add_features',
        'biomes': spec['biomes'], 'features': [feature_id],
        'step': 'underground_decoration' if 'feature' in spec else 'underground_ores'})


def export(root, out, put, block_tag):
    base = root / 'src/main/resources'
    data = 'data/yuanxian/'
    assets = 'assets/yuanxian/'
    specs = catalogue(root)
    blocks = [f'yuanxian:{ore}' for ore in (*specs, *EXTRA_BLOCKS)]
    block_tag('minecraft', 'mineable/pickaxe', blocks)
    rock = json.loads((root / 'tools/ore_textures/textures.json').read_text())['bases']

    def item_model(item, sprite):
        put(f'{assets}models/item/{item}.json', {'parent': 'minecraft:item/generated',
            'textures': {'layer0': f'yuanxian:item/{item}'}})
        out[base / f'{assets}textures/item/{item}.png'] = sprite

    def block_model(name, model=None, variants=None):
        ref = f'yuanxian:block/{name}'
        put(f'{assets}blockstates/{name}.json', {'variants': variants or {'': {'model': ref}}})
        put(f'{assets}models/block/{name}.json', model or {'parent': 'minecraft:block/cube_all', 'textures': {'all': ref}})
        put(f'{assets}models/item/{name}.json', {'parent': ref})

    details = mineral_art.details(specs, rock)
    for name, rows in details.items():
        out[base / f'{assets}textures/block/{name}.png'] = png(rows)
    for name in EXTRA_BLOCKS:
        if name == 'petrified_log':
            ref = f'yuanxian:block/{name}'
            block_model(name, {'parent': 'minecraft:block/cube_column', 'textures': {'side': ref, 'end': ref+'_end'}},
                        {'axis=y': {'model': ref}, 'axis=x': {'model': ref, 'x': 90, 'y': 90},
                         'axis=z': {'model': ref, 'x': 90}})
        else:
            block_model(name)
    put(data+'loot_table/blocks/frost_trace.json', drop('frost_trace', 'minecraft:cobblestone', fortune=False))
    put(data+'loot_table/blocks/petrified_log.json', fixed_drop('yuanxian:petrified_log'))
    put(data+'loot_table/blocks/gengjin_mother.json', fixed_drop('yuanxian:gengjin_core'))
    put(data+'loot_table/blocks/tide_crystal_bed.json', fixed_drop('minecraft:prismarine_shard'))
    put(data+'loot_table/blocks/amber_heart.json', drop('amber_heart', 'insect_amber'))
    put(data+'loot_table/blocks/thunder_crystal_ore.json', drop('thunder_crystal_ore', 'thunder_crystal'))
    # 重新分配矿物时只替换本目录维护的成员，避免旧的最低等级继续生效。
    ranks = {ore: spec['tool'] for ore, spec in specs.items()}
    ranks.update(tide_crystal_bed=ranks['tide_crystal_ore'], thunder_crystal_ore='netherite',
                 amber_heart='poyue', gengjin_mother='poyue')
    managed = {'yuanxian:'+ore for ore in ranks}
    for tier in ('stone', 'iron', 'diamond', 'netherite', 'poyue'):
        namespace = 'minecraft' if tier in ('stone', 'iron', 'diamond') else 'yuanxian'
        path = f'data/{namespace}/tags/block/needs_{tier}_tool.json'
        file = base / path
        prior = json.loads(out[file] if file in out else file.read_bytes()) if file.exists() or file in out else {}
        values = [item for item in prior.get('values', []) if item not in managed]
        values.extend('yuanxian:'+ore for ore, required in ranks.items() if required == tier)
        put(path, {'replace': False, 'values': values})
    # 原版物品依据 incorrect_for_* 排除不能采集的方块；钻石与下界合金原本没有差别。
    for tier in ('wooden', 'gold', 'stone', 'iron', 'diamond', 'netherite'):
        denied = ['#yuanxian:needs_poyue_tool']
        if tier != 'netherite':
            denied.append('#yuanxian:needs_netherite_tool')
        block_tag('minecraft', f'incorrect_for_{tier}_tool', denied)
    put('data/yuanxian/tags/block/incorrect_for_poyue_tool.json', {'replace': False, 'values': []})
    for item in EXTRA_ITEMS:
        item_model(item, mineral_icons.icon(item))
    for ore, spec in specs.items():
        raw = spec['raw']
        ore_id = f'yuanxian:{ore}'
        shades = spec['shades']
        if ore == 'tide_crystal_ore':
            variants = {f'facing={face}': {'model': 'yuanxian:block/tide_crystal_ore', 'x': x, 'y': y}
                        for face, x, y in [('up', 0, 0), ('down', 180, 0), ('north', 90, 0), ('east', 90, 90),
                                           ('south', 90, 180), ('west', 90, 270)]}
            block_model(ore, mineral_art.crystal_model(), variants)
        else:
            block_model(ore)
            out[base / f'{assets}textures/block/{ore}.png'] = png(mineral_art.ore(spec, rock))
        if raw in {'raw_silver', 'raw_cold_iron', 'cinnabar', 'magnetite', 'thunder_sand', 'gengjin_sand',
                   'tide_crystal', 'wood_amber'}:
            item_model(raw, mineral_icons.icon(raw))
        else:
            item_model(raw, item_art(shades, jade='ingot' not in spec))
        put(f'{data}loot_table/blocks/{ore}.json', drop(ore, raw))
        members = [ore_id]
        if ore in VARIANTS:
            members.append('yuanxian:' + VARIANTS[ore])
        for registry in ('item', 'block'):
            put(f'data/c/tags/{registry}/ores/{ore.removesuffix("_ore")}.json', {'replace': False, 'values': members})
        deposit(put, ore, ore_id, spec)
        if 'ordinary' in spec:
            name = ore + '_ordinary'
            put(f'{data}tags/worldgen/biome/has_{name}.json', {
                'replace': False, 'values': ['#minecraft:is_overworld'], 'remove': spec['biomes']})
            ordinary = {**spec['ordinary'], 'targets': spec['targets'], 'biomes': '#yuanxian:has_' + name}
            deposit(put, name, ore_id, ordinary)
        if 'ingot' in spec:
            ingot = spec['ingot']
            item_model(ingot, mineral_icons.icon(ingot) if ingot in {'silver_ingot', 'cold_iron_ingot', 'gengjin_ingot'}
                       else item_art(shades, ingot=True))
            for kind in spec['cooking']:
                put(f'{data}recipe/{ingot}_from_{kind}.json', {'type': f'minecraft:{kind}', 'category': 'misc',
                    'ingredient': {'item': f'yuanxian:{raw}'}, 'result': {'id': f'yuanxian:{ingot}', 'count': 1},
                    'experience': 0.7, 'cookingtime': 200 if kind == 'smelting' else 100})

    for name, (_, values) in ALTERNATIVES.items():
        put(f'{data}tags/item/forging_materials/{name}.json', {'replace': False, 'values': values})
    extra_recipes(put)
    beast_materials = json.loads((root / 'tools/beast_materials/catalogue.json').read_text())
    rarities = [rarity['id'] for rarity in beast_materials['rarities']]
    for kind, realm in [('bone', 'qi_refining'), ('bone', 'foundation_establishment')]:
        put(f'{data}tags/item/forging_materials/{kind}_{realm}.json', {'replace': False, 'values': [
            f'yuanxian:beast_{kind}_{realm}_{rarity}' for rarity in rarities]})
    # 炼器只看妖丹的境界，五行都能用。
    put(f'{data}tags/item/forging_materials/core_nascent_soul.json', {'replace': False, 'values': [
        f'yuanxian:beast_core_{element["id"]}_nascent_soul_{rarity}'
        for element in beast_materials['elements'] for rarity in rarities]})
    put(f'{data}tags/item/forging_materials/sun_amber_heat.json', {'replace': False,
        'values': ['yuanxian:cooled_ember_core', 'yuanxian:lava_golem_heat_chamber']})
