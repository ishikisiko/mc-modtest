"""从实际放置规则、矿物掉落和工具标签生成可选的客户端 JEI 数据。"""

import json
from pathlib import Path


REGIONS = {'donghuang': '东荒', 'lingyue': '灵岳', 'beiyuan': '北原', 'donghai': '东海',
           'ximo': '西漠', 'nanjiang': '南疆', 'moyu': '魔域', 'zhongzhou': '中州'}

# 只有采集方式的说明写在这里。产区、产量、层高、工具和附魔支持都取自正式数据。
HINTS = {
    'xuantie_ore': '粗玄铁可在熔炉或高炉炼成锭。',
    'spirit_stone_ore': '普通矿与深层矿都掉落下品灵石。',
    'edge_tempering_sand_deposit': '用铲采集浅水和岸边的砂层。',
    'tin_ore': '矿井二层的铜矿旁也有锡石。',
    'green_vein_jade_ore': '青纹玉直接入鼎，无需烧炼。',
    'meteoric_iron_ore': '深板岩中生成，粗陨铁须用高炉。',
    'silver_ore': '银矿常伴生于铜矿旁，也可独立成脉。',
    'cinnabar_ore': '辰砂可与墨囊、下品灵石合成灵墨。',
    'magnetite_ore': '只在铁矿旁生成，不替换原来的铁矿。',
    'cold_iron_ore': '沿浅蓝色霜纹岩寻找寒铁矿。',
    'tide_crystal_ore': '只采晶簇，座上留两格水源可再生。',
    'thunder_sand_ore': '雷击或引雷符可把雷砂矿变成雷晶矿。',
    'amber_ore': '沿硅化木找树心，树心掉落虫珀。',
    'gengjin_ore': '循金纹找矿母，留母搭站可持续采砂。',
}

RELATED = {
    'cold_iron_ore': ['frost_trace'],
    'tide_crystal_ore': ['tide_crystal_bed'],
    'thunder_sand_ore': ['thunder_crystal_ore'],
    'amber_ore': ['amber_heart', 'petrified_log'],
    'gengjin_ore': ['gengjin_mother'],
    'spirit_stone_ore': ['deepslate_spirit_stone_ore'],
}


def band(placement, config):
    frequency = placement[0]
    result = {'attempts': frequency.get('count', 1), 'rarity': frequency.get('chance', 1),
              'size': config.get('size', config.get('max_blocks'))}
    height = next((row['height'] for row in placement if row['type'] == 'minecraft:height_range'), None)
    if height:
        def value(anchor):
            return anchor['absolute'] if 'absolute' in anchor else -64 + anchor['above_bottom']
        result.update(low=value(height['min_inclusive']), high=value(height['max_inclusive']),
                      triangle=height['type'] == 'minecraft:trapezoid')
    return result


def harvest(loot):
    entry = loot['pools'][0]['entries'][0]
    choices = entry.get('children', [entry])
    result = choices[-1]
    functions = result.get('functions', [])
    size = next((op['count'] for op in functions if op['function'] == 'minecraft:set_count'), {'min': 1, 'max': 1})
    return {'item': result['name'], 'min': int(size['min']), 'max': int(size['max']),
            'silk': 'minecraft:silk_touch' in json.dumps(choices),
            'fortune': any(op.get('enchantment') == 'minecraft:fortune' for op in functions)}


def export(root, out, put, specs):
    data = Path('data/yuanxian')

    def read(rel):
        path = root / 'src/main/resources' / rel
        return json.loads(out[path] if path in out else path.read_bytes())

    def profile(placed):
        placement = read(data/f'worldgen/placed_feature/{placed.split(":")[1]}.json')
        config = read(data/f'worldgen/configured_feature/{placement["feature"].split(":")[1]}.json')['config']
        return band(placement['placement'], config), config

    regions = json.loads((root/'blueprints/worldplan/provincial_biomes.json').read_text())['biomes']
    provinces = {'yuanxian:'+row['id']: REGIONS[row['region']] for row in regions}
    provinces.update({'yuanxian:three_tidal_flats': '东海', 'yuanxian:red_gravel_windcuts': '西漠'})
    tools = {}
    for tier in ('stone', 'iron', 'diamond', 'netherite', 'poyue'):
        namespace = 'minecraft' if tier in ('stone', 'iron', 'diamond') else 'yuanxian'
        for item in read(f'data/{namespace}/tags/block/needs_{tier}_tool.json')['values']:
            tools[item] = tier
    shovel = set(read('data/minecraft/tags/block/mineable/shovel.json')['values'])
    special = read(data/'forging/mineral_rules.json')
    rows = []
    for ore in ['xuantie_ore', 'spirit_stone_ore', 'edge_tempering_sand_deposit', *specs]:
        spec = specs.get(ore, {})
        if ore == 'spirit_stone_ore':
            modifier = 'add_spirit_stone_ores'
        elif ore == 'edge_tempering_sand_deposit':
            modifier = 'add_edge_tempering_sand'
        else:
            modifier = 'add_'+ore
        rules = read(data/f'neoforge/biome_modifier/{modifier}.json')
        biomes = rules['biomes']
        if biomes in ('#minecraft:is_overworld', '#yuanxian:has_spirit_stone_ore'):
            biomes = []
        elif biomes == '#yuanxian:has_edge_tempering_sand':
            biomes = read(data/'tags/worldgen/biome/has_edge_tempering_sand.json')['values']
        places = {}
        for key in biomes:
            places.setdefault(provinces.get(key, ''), []).append(key)
        mode = 'height'
        bands = []
        for placed in rules['features']:
            info, config = profile(placed)
            if 'surface_depth' in spec:
                mode = 'depth'
                info['low'], info['high'] = spec['surface_depth']
            elif spec.get('floor') == 'underwater':
                mode = 'seabed'
                info.update(low=2, high=special['seabed_depth']-1)
            elif 'max_water_depth' in config:
                mode = 'shore'
                info.update(low=0, high=config['max_water_depth'])
            if not info['size'] or info['low'] > info['high']:
                raise ValueError(f'Invalid generation profile for {ore}')
            bands.append(info)
        blocks = [ore, *RELATED.get(ore, [])]
        drops = []
        for block in blocks:
            drop = harvest(read(data/f'loot_table/blocks/{block}.json'))
            key = 'yuanxian:'+block
            drops.append({'block': key, 'tool': 'shovel' if key in shovel else tools.get(key, 'wood'), **drop})
        tool = drops[0]['tool']
        ingot = 'xuantie_ingot' if ore == 'xuantie_ore' else spec.get('ingot')
        rows.append({'id': ore, 'tool': tool, 'mode': mode, 'bands': bands, 'drops': drops,
                     'ingot': 'yuanxian:'+ingot if ingot else '', 'hint': HINTS[ore],
                     'areas': [{'region': region, 'biomes': group} for region, group in places.items()]})
        if 'ordinary' in spec:
            # 富矿与普通区互斥，不能像同一产区内的多层矿脉那样叠加权重。
            ordinary = read(data/f'neoforge/biome_modifier/{modifier}_ordinary.json')
            info, _ = profile(ordinary['features'][0])
            info['low'], info['high'] = spec['ordinary']['surface_depth']
            rows[-1]['ordinary'] = info
    put('data/yuanxian/forging/ore_guide.json', rows)
