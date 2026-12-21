"""城镇完成面：authored 色板和纹理类型 -> 可注册实心营造方块。"""
from pathlib import Path
import json
import math


ROOT=Path(__file__).resolve().parents[2]
SOURCE=Path('blueprints/lord_manors/town_materials.json')


def load():
    config=json.loads((ROOT/SOURCE).read_text())
    if config['schema']!=1:raise ValueError('城镇材质 schema 不符')
    result=[];seen=set()
    for raw in config['materials']:
        if raw['id'] in seen:raise ValueError('城镇材质ID重复')
        seen.add(raw['id'])
        result.append({'collides':True,'opaque':True,'role':'town_paving',
                       **raw,'texture_rules':config['texture_rules']})
    return result


def coursed_stone(material, size):
    """城砖每格两皮，上下错开半块。砌缝、凿边与石纹按同一格距画到方块和街坊图集。"""
    spec = material['pattern']
    rules = material['texture_rules']
    color = bytes.fromhex(material['color'])
    accent = bytes.fromhex(spec['accent'])
    finish = spec['finish']
    rows = []
    length = rules['stone_span']
    height = length//2
    for y in range(size):
        row = []
        for x in range(size):
            u, v = x*length//size, y*length//size
            course = v//height
            a, b = (u+course*length//2) % length, v % height
            grain = (a*13+b*31+a*b*17+course*7) % 19 - 9
            facet = ((a//4)*11+(b//3)*17+course*3) % 9 - 4
            relief = grain*rules['grain_strength']*1.6 + facet + (course-.5)*7
            if min(a,b) < rules['joint_width'] or min(a,length-a)+min(b,height-b) <= 2:
                relief = grain*.4 - 2*rules['mortar_shade']
            elif min(a,b) == rules['joint_width']:
                relief += 3*rules['cut_highlight']
            elif a == length-1 or b == height-1:
                relief -= rules['mortar_shade']
            elif min(a,b) <= 3 and grain < -6:
                relief -= 10
            # 每种石料的风化方向不同，色差只落在砖面内，整面墙不必插入别的方块。
            if finish == 'frost':
                tint = .38 if grain >= 8 and facet > 0 else .04
            elif finish == 'salt':
                tint = .28 if b < 3+facet and (a+course*7) % 13 < 5 else 0
            elif finish == 'strata':
                tint = .18 + .16*math.sin(b*1.5 + math.sin(a*.32+course))
            elif finish == 'moss':
                tint = max(0, min(.68, (b-height+3+facet+grain*.12)*.19))
            elif finish == 'veins':
                tint = .33 if (a+2*b+facet//3+course*9) % 27 == 0 else 0
            else:
                raise ValueError('城砖表面处理未定义：'+finish)
            row.append(tuple(max(0, min(255, round(c+(t-c)*tint+relief))) for c,t in zip(color,accent))+(255,))
        rows.append(row)
    return rows


def finish(material):
    kind = material['pattern']['kind']
    return {
        'ashlar': 'stone', 'compacted': 'earth', 'ash': 'earth', 'flagstone': 'paving',
        'hammered_iron': 'metal', 'coursed': None,
    }.get(kind, kind)


def texture(material, size, variant=0):
    if material['pattern']['kind'] == 'coursed':
        # 这五种城砖还用于街坊图集，与原来的砌缝、色板保持一致。
        from tools.gen_alchemy_assets import png
        return png(coursed_stone(material, size))
    from tools import block_relief
    return block_relief.png(finish(material), material['color'], material['id'], variant,
                            accent=material['pattern'].get('accent'))
