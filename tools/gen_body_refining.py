#!/usr/bin/env python3
"""淬体和飞剑祭炼共用的材料标签，浴桶的模型、贴图、方块数据，以及两套玩法的中文文字。

--check 只核对不写盘；--preview PATH 画一张离线自查图（依赖 numpy、Pillow）。
"""
from __future__ import annotations

import argparse
import json
import math
import struct
import sys
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))
from tools.language_assets import language_text, load_language

RES = ROOT / 'src/main/resources'
NS = 'yuanxian'
LANG = RES / 'assets/yuanxian/lang/zh_cn.json'
AXE = RES / 'data/minecraft/tags/block/mineable/axe.json'

# ---------------------------------------------------------------- 材料标签
REALMS = {'qi_refining': '炼气', 'foundation_establishment': '筑基', 'golden_core': '金丹',
          'nascent_soul': '元婴', 'spirit_transformation': '化神'}
RARITIES = ('common', 'uncommon', 'rare', 'legendary')
ELEMENTS = ('metal', 'wood', 'water', 'fire', 'earth')

SWORD = {
    'feather': 'oak_owl_flight_feather frost_plume windcut_vulture_stiff_feather windcut_vulture_primary '
               'stonebank_plume pine_crested_plume',
    'wing': 'parawing_membrane layered_rock_fin green_spotted_pad reed_parasol_membrane ember_elytron',
    'scale': 'cascade_salamander_plate blind_eel_balm salt_lizard_crusted_scale reef_glow_gel tree_gecko_scale',
    'scale_prime': 'tide_dragon_scale lotus_guard_plate',
}
BODY = {
    'skin': 'sandy_bristle leaf_pattern_velvet ochre_boar_clay_plate winter_underfur waterproof_otter_fur '
            'cascade_salamander_plate frost_wolf_guard_fur tide_shrimp_belly_shell reef_scorpionfish_hide '
            'salt_lizard_crusted_scale hook_jaw_shell tree_gecko_scale reed_turtle_bark_shell ember_elytron '
            'crystal_belly_down pine_fox_resin_tail_fur pine_fox_forked_smoke_down',
    'bone': 'ochre_claw ochre_boar_curved_tusk moss_horn ice_boring_tooth root_fiend_hook_palm combspine_bone '
            'runner_toe_sheath reef_scorpionfish_spines packed_sand_stinger buttress_mantis_hook rift_echo_bone '
            'echo_beast_whole_spike river_guard_pivot_tenon',
    'sinew': 'oak_owl_flight_feather oak_owl_quiet_down parawing_membrane marten_grip_pad frost_wolf_heel_tendon '
             'root_fiend_tough_vine tide_shrimp_spring_joint windcut_vulture_stiff_feather windcut_vulture_primary '
             'green_spotted_pad reed_parasol_membrane reed_turtle_neck_sinew stonebank_plume heron_sinew '
             'pine_crested_plume',
    'organ': 'oak_scent_gland blind_eel_balm cascade_salamander_red_gill reef_glow_gel salt_lizard_filter_sac '
             'tide_salt_sac fen_frog_gel buttress_mantis_resin lava_golem_heat_chamber resin_gizzard_grit',
}


def tags() -> dict[str, list[str]]:
    result = {}
    for realm in REALMS:
        if realm != 'qi_refining':
            result['beast_cores/' + realm] = [f'beast_core_{e}_{realm}_{r}' for e in ELEMENTS for r in RARITIES]
        for kind in ('hide', 'bone'):
            result[f'beast_{kind}s/{realm}'] = [f'beast_{kind}_{realm}_{r}' for r in RARITIES]
            result[f'beast_{kind}s/{realm}_fine'] = [f'beast_{kind}_{realm}_{r}' for r in RARITIES[1:]]
    result.update({'sword_refining/' + line: items.split() for line, items in SWORD.items()})
    result.update({'body_tempering/' + part: items.split() for part, items in BODY.items()})
    return result


# ---------------------------------------------------------------- 浴桶：以桶心为原点，单位是十六分之一格，火口朝 +z
OAK, OAK_DARK, WALNUT = '#a9713c', '#9a6534', '#6f4422'
COPPER, NAIL = '#c9924f', '#f0c887'
INNER = 13.4
WATER_LINE = 15
CORNERS = ((-1, -1), (1, -1), (-1, 1), (1, 1))


def rgb(color):
    return tuple(int(color[i:i + 2], 16) / 255 for i in (1, 3, 5))


def shade(points):
    """和原版方块相同的六面明暗，斜板按朝向过渡。写进材质颜色，避免桶板在四十五度处突然变暗。"""
    a, b, c = points[:3]
    u, v = [b[i] - a[i] for i in range(3)], [c[i] - a[i] for i in range(3)]
    n = (u[1] * v[2] - u[2] * v[1], u[2] * v[0] - u[0] * v[2], u[0] * v[1] - u[1] * v[0])
    size = math.sqrt(sum(x * x for x in n))
    x, y, z = (value / size for value in n)
    return min(1, x * x * .6 + y * y * (3 + y) / 4 + z * z * .8), (x, y, z)


def box(lo, hi, color, *, yaw=0, pivot=(0, 0), uv=(0, 0), along=False, texture='grain'):
    (x0, y0, z0), (x1, y1, z1) = lo, hi
    c, s = math.cos(math.radians(yaw)), math.sin(math.radians(yaw))
    sides = (((x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)), ((x1, y0, z0), (x0, y0, z0), (x0, y1, z0), (x1, y1, z0)),
             ((x1, y0, z1), (x1, y0, z0), (x1, y1, z0), (x1, y1, z1)), ((x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)),
             ((x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)), ((x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)))
    faces = []
    for side in sides:
        w, h = min(1, math.dist(side[0], side[1]) / 16), min(1, math.dist(side[1], side[2]) / 16)
        grid = ((0, w), (0, 0), (h, 0), (h, w)) if along else ((0, h), (w, h), (w, 0), (0, 0))
        span = (h, w) if along else (w, h)
        shift = [min(uv[i], 1 - span[i]) for i in range(2)]
        points = []
        for x, y, z in side:
            dx, dz = x - pivot[0], z - pivot[1]
            points.append((pivot[0] + dx * c + dz * s, y, pivot[1] - dx * s + dz * c))
        faces.append({'points': points, 'uv': [(a + shift[0], b + shift[1]) for a, b in grid], 'color': color, 'texture': texture})
    return faces


def plain(lo, hi, color, **options):
    return box(lo, hi, color, texture='plain', **options)


def floor():
    """桶底：八块扇形拼成一个面，互不重叠。"""
    ring = [(INNER * 1.02 * math.sin(math.radians(i * 22.5)), INNER * 1.02 * math.cos(math.radians(i * 22.5))) for i in range(16)]
    faces = []
    for i in range(0, 16, 2):
        points = [(0, 3, 0)] + [(x, 3, z) for x, z in (ring[i], ring[(i + 1) % 16], ring[(i + 2) % 16])]
        faces.append({'points': points, 'uv': [((x + 14) / 28, (z + 14) / 28) for x, _, z in points], 'color': WALNUT, 'texture': 'grain'})
    return faces


def tub():
    faces = floor()
    for i in range(16):
        yaw = i * 22.5
        faces += box((-2.97, 2, INNER), (2.97, 17.4, INNER + 1.5), OAK_DARK if i % 2 == 0 else OAK, yaw=yaw, uv=((i * 5 % 10) / 16, 0))
        faces += box((-3.2, 17.4, INNER - .4), (3.2, 18.5, INNER + 1.9), WALNUT, yaw=yaw, uv=((i * 3 % 10) / 16, .4))
        faces += box((-2.97, 2, INNER + 1.5), (2.97, 3.2, INNER + 1.85), WALNUT, yaw=yaw)
        for y in (5, 13.2):
            faces += plain((-3.08, y, INNER + 1.5), (3.08, y + 1.2, INNER + 1.9), COPPER, yaw=yaw)
            if i % 4 == 2:
                faces += plain((-.45, y + .3, INNER + 1.9), (.45, y + .9, INNER + 2.15), NAIL, yaw=yaw)
    for i in range(8):
        yaw = i * 45 + 22.5
        faces += plain((-4.4, 0, 9.2), (-.15, 1.05, 12.8), '#75706a' if i % 2 else '#69645e', yaw=yaw)
        faces += plain((.15, 0, 9.2), (4.4, 1.05, 12.8), '#6d6862' if i % 2 else '#7a756e', yaw=yaw)
        faces += plain((-2.2, 1.1, 9.4), (2.2, 2, 12.5), '#827c74', yaw=yaw)
    faces += plain((-2.9, .15, 12.6), (2.9, 1.9, 13.1), '#3a2b26')
    for side in (-1, 1):
        near, far = side * 14.1 - .55, side * 14.1 + .55
        faces += box((-2.3, 18.5, near), (2.3, 19.6, far), WALNUT)
        faces += box((-2.3, 19.6, near), (-1.2, 21.6, far), WALNUT)
        faces += box((1.2, 19.6, near), (2.3, 21.6, far), WALNUT)
        faces += box((-2.3, 21.6, near), (2.3, 22.6, far), WALNUT)
    # 矮凳和药罐斜放在火口右边的空角里，不出两格见方。
    corner = dict(yaw=45, pivot=(12.72, 12.72))
    cx, cz = corner['pivot']
    faces += box((cx - 2.2, 5.2, cz - 2.2), (cx + 2.2, 6.2, cz + 2.2), OAK, uv=(.1, .1), **corner)
    for x in (-1.9, 1.0):
        for z in (-1.9, 1.0):
            faces += box((cx + x, 0, cz + z), (cx + x + .9, 5.2, cz + z + .9), OAK_DARK, **corner)
    for lo, hi, low, high, color in ((-1.5, 1.5, 6.2, 8.9, '#8d4f36'), (-1.15, 1.15, 8.9, 9.5, '#6f3c29'),
                                     (-1.5, 1.5, 9.5, 10.1, '#9d5c40'), (-.8, .8, 10.1, 10.7, COPPER)):
        faces += plain((cx + lo, low, cz + lo), (cx + hi, high, cz + hi), color, **corner)
    # 水瓢横搁在桶沿上，瓢和柄都压着桶边。
    faces += box((-12.4, 18.5, -10.8), (-8.6, 20.2, -7), OAK)
    faces += box((-11, 18.7, -7), (-10, 19.4, 10.9), OAK_DARK, along=False)
    return faces


def herbs():
    """开始淬体后水面的花叶和炉膛的火。"""
    faces = []
    for i, (x, z, color) in enumerate(((8, 5, '#6a9a4c'), (-8.6, 5, '#86b25a'), (4.6, 9, '#c9574a'), (-5, -8.4, '#6a9a4c'),
                                       (9.4, -4, '#dfae48'), (-2.6, 9.4, '#86b25a'), (2, -10, '#c9574a'), (-7.2, -1.6, '#dfae48'))):
        leaf = dict(yaw=i * 47, pivot=(x, z))
        faces += plain((x - 1.3, WATER_LINE + .06, z - .55), (x + 1.3, WATER_LINE + .4, z + .55), color, **leaf)
        faces += plain((x - .5, WATER_LINE + .06, z - 1.1), (x + .5, WATER_LINE + .32, z + 1.1), color, **leaf)
    for lo, hi in (((-2.3, .2, 13), (-.8, 1.1, 13.35)), ((1, .2, 13), (2.3, .95, 13.3))):
        faces += plain(lo, hi, '#ff8b34')
    return faces + plain((-.7, .2, 13.05), (.9, 1.6, 13.4), '#ffc65a')


def cell(faces, corner):
    """面归它中心所在的那一格，坐标换到那一格的左下角。"""
    sx, sz = CORNERS[corner]
    result = []
    for face in faces:
        x, z = (sum(p[i] for p in face['points']) for i in (0, 2))
        if (x >= 0) == (sx > 0) and (z >= 0) == (sz > 0):
            dx, dz = 16 if sx < 0 else 0, 16 if sz < 0 else 0
            result.append(dict(face, points=[(p[0] + dx, p[1], p[2] + dz) for p in face['points']]))
    return result


def obj(faces, name, *, glow=()):
    """颜色和明暗都放进材质，贴图只有灰度木纹和细颗粒两张。"""
    materials, lines, tables, body = {}, [], ({}, {}, {}), []
    current = None
    for face in faces:
        light, normal = shade(face['points'])
        if face['color'] in glow:
            light = 1
        paint = tuple(round(value * round(light * 24) / 24, 4) for value in rgb(face['color']))
        key = materials.setdefault((face['texture'], paint), 'm' + str(len(materials)))
        if key != current:
            body.append('usemtl ' + key)
            current = key
        refs = []
        for point, uv in zip(face['points'], face['uv'], strict=True):
            row = (tuple(round(v / 16, 6) + 0. for v in point), tuple(round(v, 5) + 0. for v in uv), tuple(round(v, 5) + 0. for v in normal))
            refs.append('/'.join(str(table.setdefault(values, len(table) + 1)) for table, values in zip(tables, row)))
        body.append('f ' + ' '.join(refs))
    lines = ['# tools/gen_body_refining.py 生成，勿手改', f'mtllib {NS}:models/block/bath_tub/{name}.mtl', 'g geometry']
    for prefix, table in zip(('v', 'vt', 'vn'), tables):
        lines += [prefix + ' ' + ' '.join(format(v, 'g') for v in values) for values in table]
    mtl = [f'newmtl {key}\nKd {" ".join(format(v, "g") for v in paint)}\nKa 0 0 0\nd 1\nmap_Kd {NS}:block/bath_tub/{texture}\n'
           for (texture, paint), key in materials.items()]
    return ('\n'.join(lines + body) + '\n').encode(), '\n'.join(mtl).encode()


def obj_model(name, **extra):
    return {'loader': 'neoforge:obj', 'model': f'{NS}:models/block/bath_tub/{name}.obj', 'automatic_culling': False,
            'shade_quads': False, 'flip_v': False, 'emissive_ambient': False, 'ambientocclusion': False,
            'textures': {'particle': f'{NS}:block/bath_tub/particle'}, **extra}


def water_rows():
    """圆形水面切成横条，边缘藏在桶板里：够得到内壁，又不露出外壁。"""
    edges = [0, 5.83, 8.24, 10.09, 11.66, 13.03, 14.2]
    seam = INNER / math.cos(math.radians(11.25))
    rows = [(low, high, round(math.sqrt(seam ** 2 - low ** 2), 3)) for low, high in zip(edges, edges[1:])]
    if any(math.hypot(reach, high) > INNER + 1.48 for _, high, reach in rows):
        raise ValueError('水面露出桶外')
    return rows


def water(corner):
    sx, sz = CORNERS[corner]
    elements = []
    for low, high, reach in water_rows():
        x0, x1 = (16 - reach, 16) if sx < 0 else (0, reach)
        z0, z1 = (16 - high, 16 - low) if sz < 0 else (low, high)
        elements.append({'from': [round(x0, 3), WATER_LINE - .5, round(z0, 3)], 'to': [round(x1, 3), WATER_LINE, round(z1, 3)],
                         'faces': {'up': {'texture': '#water', 'tintindex': 0}}})
    return {'render_type': 'minecraft:translucent', 'ambientocclusion': False,
            'textures': {'water': 'minecraft:block/water_still', 'particle': f'{NS}:block/bath_tub/particle'}, 'elements': elements}


def blockstate():
    parts = []
    for turn, facing in enumerate(('south', 'west', 'north', 'east')):
        for corner in range(4):
            def add(model, **when):
                apply = {'model': f'{NS}:block/bath_tub/{model}_{corner}'}
                if turn:
                    apply['y'] = turn * 90
                parts.append({'when': {'facing': facing, 'corner': str(corner), **when}, 'apply': apply})
            add('tub')
            add('water', bath='water|skin|bone|sinew|organ')
            add('herbs', bath='skin|bone|sinew|organ')
    return {'multipart': parts}


# ---------------------------------------------------------------- 贴图
def png(size, pixel):
    raw = b''.join(b'\0' + b''.join(bytes(pixel(x, y)) for x in range(size)) for y in range(size))
    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', size, size, 8, 2, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


def noise(seed):
    while True:
        seed = seed * 16807 % 2147483647
        yield seed / 2147483647


def textures():
    roll = noise(7)
    grain = [[0.] * 16 for _ in range(16)]
    for x in range(16):
        base, run, drift = .84 + next(roll) * .14, 0, 0
        for y in range(16):
            if run <= 0:
                run, drift = 2 + int(next(roll) * 5), (next(roll) - .5) * .09
            run -= 1
            grain[y][x] = (base + drift) * (.8 if x % 4 == 3 else 1)
    roll = noise(31)
    speck = [[.93 + next(roll) * .07 for _ in range(16)] for _ in range(16)]
    grey = lambda table: png(16, lambda x, y: (min(255, round(table[y][x] * 255)),) * 3)
    oak = rgb(OAK)
    return {'grain': grey(grain), 'plain': grey(speck),
            'particle': png(16, lambda x, y: tuple(min(255, round(grain[y][x] * c * 255)) for c in oak))}


# ---------------------------------------------------------------- 文字
def language():
    lines = {
        'item.yuanxian.xinghe_flying_sword': '星河飞剑', 'item.yuanxian.taixu_flying_sword': '太虚飞剑',
        'message.yuanxian.flying_sword.unable': '现在的状态不能唤剑',
        'message.yuanxian.flying_sword.tribulation': '渡劫时不能唤剑',
        'message.yuanxian.flying_sword.submerged': '水里不能唤剑',
        'message.yuanxian.flying_sword.footing_water': '在平地或水面上唤剑',
        'message.yuanxian.flying_sword.footing': '在干燥的平地上唤剑',
        'message.yuanxian.flying_sword.realm': '修为达到%s才能御使这把剑',
        'message.yuanxian.flying_sword.qi': '灵力不够起飞',
        'message.yuanxian.flying_sword.space': '头顶或周围太挤，换个开阔处',
        'message.yuanxian.flying_sword.low_qi': '灵力不足，不能催剑',
        'message.yuanxian.flying_sword.controls': '空格升，潜行降，疾跑键催剑；空手右键收剑',
        'tooltip.yuanxian.flying_sword.realm': '%s可御使',
        'tooltip.yuanxian.flying_sword.speed': '巡航 %s　催剑 %s　升降 %s 格/秒',
        'tooltip.yuanxian.flying_sword.cost': '每秒耗灵 巡航 %s　催剑 %s',
        'tooltip.yuanxian.flying_sword.refining': '祭炼 %s / %s 格',
        'screen.yuanxian.ingot_forge.sword.upgrade': '炼成下一把',
        'screen.yuanxian.ingot_forge.sword.refine': '祭炼',
        'screen.yuanxian.ingot_forge.sword.feather': '剑翎', 'screen.yuanxian.ingot_forge.sword.wing': '剑翼',
        'screen.yuanxian.ingot_forge.sword.scale': '剑鳞',
        'screen.yuanxian.ingot_forge.sword.next': '炼成%s', 'screen.yuanxian.ingot_forge.sword.highest': '已是最高一档',
        'screen.yuanxian.ingot_forge.sword.cruise': '巡航 %s → %s', 'screen.yuanxian.ingot_forge.sword.boost': '催剑 %s → %s',
        'screen.yuanxian.ingot_forge.sword.vertical': '升降 %s → %s', 'screen.yuanxian.ingot_forge.sword.slots': '祭炼 %s / %s 格',
        'screen.yuanxian.ingot_forge.sword.after': '炼这一格后',
        'screen.yuanxian.ingot_forge.sword.effect.feather': '巡航和催剑 +%s%%',
        'screen.yuanxian.ingot_forge.sword.effect.wing': '升降和转向 +%s%%',
        'screen.yuanxian.ingot_forge.sword.effect.scale': '耗灵 −%s%%',
        'screen.yuanxian.ingot_forge.sword.prime': '以下任一份可代替全部特产',
        'screen.yuanxian.ingot_forge.upgrades.insert': '放入套装兵器、工具、防具或飞剑',
        'tag.item.yuanxian.sword_refining.feather': '剑翎材料', 'tag.item.yuanxian.sword_refining.wing': '剑翼材料',
        'tag.item.yuanxian.sword_refining.scale': '剑鳞材料', 'tag.item.yuanxian.sword_refining.scale_prime': '首领鳞甲',
        'block.yuanxian.bath_tub': '浴桶', 'entity.yuanxian.bath_seat': '浴桶',
        'message.yuanxian.bath_tub.busy': '有人正在泡', 'message.yuanxian.bath_tub.mounted': '先下来再入浴',
        'message.yuanxian.bath_tub.left': '半途起身，药材退回，这一层没练成',
        'message.yuanxian.bath_tub.progress': '淬%s第 %s 层　还要 %s 秒',
        'message.yuanxian.bath_tub.done': '%s练到第 %s 层',
        'message.yuanxian.bath_tub.stage': '%s已成，生命上限 +%s',
        'screen.yuanxian.bath_tub.skin': '皮', 'screen.yuanxian.bath_tub.bone': '骨',
        'screen.yuanxian.bath_tub.sinew': '筋', 'screen.yuanxian.bath_tub.organ': '脏',
        'screen.yuanxian.bath_tub.effect.skin': '五行抗性 +%s%%', 'screen.yuanxian.bath_tub.effect.bone': '韧性 +%s%%',
        'screen.yuanxian.bath_tub.effect.sinew': '闪身冷却 −%s%%', 'screen.yuanxian.bath_tub.effect.organ': '药食时长 +%s%%',
        'screen.yuanxian.bath_tub.effect.air': '空中余量 +%s 秒',
        'screen.yuanxian.bath_tub.effect.air_later': '第 %s 层起另加空中余量',
        'screen.yuanxian.bath_tub.effect.organ_detail': '丹药和灵膳的持续时间',
        'screen.yuanxian.bath_tub.next': '第 %s 层', 'screen.yuanxian.bath_tub.start': '入浴',
        'screen.yuanxian.bath_tub.stage': '%s　生命 +%s',
        'screen.yuanxian.bath_tub.stage_next': '四处都到第 %s 层成%s，生命上限再 +%s',
        'screen.yuanxian.bath_tub.stage.0': '铜身', 'screen.yuanxian.bath_tub.stage.1': '铁身', 'screen.yuanxian.bath_tub.stage.2': '玉身',
        'screen.yuanxian.bath_tub.stage.3': '琉璃身', 'screen.yuanxian.bath_tub.stage.4': '金身',
        'screen.yuanxian.bath_tub.status.water': '先用水桶添水', 'screen.yuanxian.bath_tub.status.realm': '%s后再练',
        'screen.yuanxian.bath_tub.status.full': '已练满', 'screen.yuanxian.bath_tub.status.missing': '材料不够',
        'screen.yuanxian.bath_tub.status.stones': '灵石不够', 'screen.yuanxian.bath_tub.status.busy': '有人正在泡',
        'screen.yuanxian.bath_tub.boss': '%s 1 份可代替全部材料',
        'tag.item.yuanxian.body_tempering.skin': '淬皮药材', 'tag.item.yuanxian.body_tempering.bone': '淬骨药材',
        'tag.item.yuanxian.body_tempering.sinew': '淬筋药材', 'tag.item.yuanxian.body_tempering.organ': '淬脏药材',
    }
    for realm, name in REALMS.items():
        if realm != 'qi_refining':
            lines[f'tag.item.yuanxian.beast_cores.{realm}'] = name + '妖丹'
        for kind, noun in (('hides', '兽皮'), ('bones', '兽骨')):
            lines[f'tag.item.yuanxian.beast_{kind}.{realm}'] = name + noun
            lines[f'tag.item.yuanxian.beast_{kind}.{realm}_fine'] = name + noun + '（不凡以上）'
    return lines


def dump(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + '\n').encode()


def outputs() -> dict[Path, bytes]:
    result = {}
    for name, items in tags().items():
        result[RES / f'data/{NS}/tags/item/{name}.json'] = dump({'replace': False, 'values': [f'{NS}:{item}' for item in items]})
    models = RES / f'assets/{NS}/models/block/bath_tub'
    shell, bath = tub(), herbs()
    for corner in range(4):
        for name, faces in (('tub', shell), ('herbs', bath)):
            data, mtl = obj(cell(faces, corner), f'{name}_{corner}', glow=('#ff8b34', '#ffc65a'))
            result[models / f'{name}_{corner}.obj'], result[models / f'{name}_{corner}.mtl'] = data, mtl
            result[models / f'{name}_{corner}.json'] = dump(obj_model(f'{name}_{corner}'))
        result[models / f'water_{corner}.json'] = dump(water(corner))
    whole = [dict(face, points=[(p[0] + 8, p[1], p[2] + 8) for p in face['points']]) for face in shell]
    from tools.equipment import mesh
    display = mesh.item_display([dict(face, part='tub') for face in whole], gui_rotation=[28, 205, 0])
    result[models / 'item.obj'], result[models / 'item.mtl'] = obj(whole, 'item')
    result[RES / f'assets/{NS}/models/item/bath_tub.json'] = dump(obj_model('item', gui_light='side', display=display))
    result[RES / f'assets/{NS}/blockstates/bath_tub.json'] = dump(blockstate())
    for name, data in textures().items():
        result[RES / f'assets/{NS}/textures/block/bath_tub/{name}.png'] = data
    result[RES / f'data/{NS}/loot_table/blocks/bath_tub.json'] = dump({'type': 'minecraft:block', 'pools': [{
        'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'{NS}:bath_tub'}],
        'conditions': [{'condition': 'minecraft:block_state_property', 'block': f'{NS}:bath_tub', 'properties': {'corner': '0'}},
                       {'condition': 'minecraft:survives_explosion'}]}]})
    result[RES / f'data/{NS}/recipe/bath_tub.json'] = dump({'type': 'minecraft:crafting_shaped', 'category': 'misc',
        'pattern': ['P P', 'C C', 'PPP'], 'key': {'P': {'tag': 'minecraft:planks'}, 'C': {'item': 'minecraft:copper_ingot'}},
        'result': {'id': f'{NS}:bath_tub', 'count': 1}})
    axe = json.loads(AXE.read_text())
    if f'{NS}:bath_tub' not in axe['values']:
        axe['values'].append(f'{NS}:bath_tub')
    result[AXE] = dump(axe)
    current = load_language(LANG.read_text())
    result[LANG] = language_text(current, {**current, **language()}).encode()
    return result


def preview(path: Path):
    import numpy as np
    from PIL import Image
    faces = [dict(f, points=[(x, y, z) for x, y, z in f['points']]) for f in tub() + herbs()]
    for low, high, reach in water_rows():
        for sx, sz in CORNERS:
            quad = [(0, low), (0, high), (reach, high), (reach, low)]
            quad = [(sx * x, WATER_LINE, sz * z) for x, z in quad]
            faces.append({'points': quad if sx * sz > 0 else quad[::-1], 'uv': [(0, 0)] * 4, 'color': '#a9512d', 'texture': 'plain'})
    size, sheets = 520, []
    for yaw, pitch in ((25, 26), (205, 26), (25, 62)):
        image, depth = np.full((size, size, 3), 150.), np.full((size, size), -1e9)
        cy, sy, cp, sp = (f(math.radians(a)) for a in (yaw, pitch) for f in (math.cos, math.sin))
        for face in faces:
            light, _ = shade(face['points'])
            pts = []
            for x, y, z in face['points']:
                rx, rz = x * cy + z * sy, -x * sy + z * cy
                pts.append((size / 2 + rx * 13, size * .62 - ((y * cp) - rz * sp) * 13, y * sp + rz * cp))
            for tri in ((0, 1, 2), (0, 2, 3)):
                (ax, ay, az), (bx, by, bz), (dx, dy, dz) = (pts[i] for i in tri)
                area = (bx - ax) * (dy - ay) - (by - ay) * (dx - ax)
                if area >= 0:
                    continue
                x0, x1 = max(0, int(min(ax, bx, dx))), min(size - 1, int(max(ax, bx, dx)) + 1)
                y0, y1 = max(0, int(min(ay, by, dy))), min(size - 1, int(max(ay, by, dy)) + 1)
                if x0 > x1 or y0 > y1:
                    continue
                gx, gy = np.meshgrid(np.arange(x0, x1 + 1) + .5, np.arange(y0, y1 + 1) + .5)
                w1 = ((gx - ax) * (dy - ay) - (gy - ay) * (dx - ax)) / area
                w2 = ((bx - ax) * (gy - ay) - (by - ay) * (gx - ax)) / area
                z = az + w1 * (bz - az) + w2 * (dz - az)
                view = depth[y0:y1 + 1, x0:x1 + 1]
                hit = (w1 >= 0) & (w2 >= 0) & (w1 + w2 <= 1) & (z > view)
                view[hit] = z[hit]
                image[y0:y1 + 1, x0:x1 + 1][hit] = np.array(rgb(face['color'])) * light * 255
        sheets.append(image)
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(np.hstack(sheets).clip(0, 255).astype('uint8')).save(path)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    parser.add_argument('--preview', type=Path)
    args = parser.parse_args()
    stale = []
    for path, data in outputs().items():
        if path.is_file() and path.read_bytes() == data:
            continue
        stale.append(str(path.relative_to(ROOT)))
        if not args.check:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    if args.preview:
        preview(args.preview)
    if args.check and stale:
        raise SystemExit('需要重新生成：\n' + '\n'.join(stale))
    print(f'共 {len(outputs())} 个文件，{"过期" if args.check else "写入"} {len(stale)} 个')


if __name__ == '__main__':
    main()
