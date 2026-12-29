#!/usr/bin/env python3
"""独立检查五境十五套和玄铁的正式资源；不生成资源，不启动游戏。"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
from pathlib import Path
import re
import struct
import subprocess
import sys
import zlib

ROOT = Path(__file__).resolve().parents[1]
SLOTS = {'head': 'helmet', 'chest': 'chestplate', 'legs': 'leggings', 'feet': 'boots'}
SKIRTS = {'skirt_front', 'skirt_front_l', 'skirt_front_r', 'skirt_back'}
SLOT_BONES = {'head': {'head'}, 'chest': {'body', 'right_arm', 'left_arm', *SKIRTS},
              'legs': {'body', 'right_leg', 'left_leg', *SKIRTS}, 'feet': {'right_leg', 'left_leg'}}
EFFECTS = 'yuanxian:textures/immortal_equipment/effects.png'


def require(condition, message):
    if not condition:
        raise ValueError(message)


def finite(value):
    return isinstance(value, (int, float)) and not isinstance(value, bool) and math.isfinite(value)


def vector(value, length, label):
    require(isinstance(value, list) and len(value) == length and all(finite(n) for n in value), label + '：需要有限数值向量')


def read_json(path):
    return json.loads(path.read_text(encoding='utf-8'))


def decode_png(image, expected_size=None):
    require(image[:8] == b'\x89PNG\r\n\x1a\n', 'PNG头错误')
    cursor, chunks, header = 8, [], None
    while cursor < len(image):
        size = struct.unpack('>I', image[cursor:cursor + 4])[0]
        kind, data = image[cursor + 4:cursor + 8], image[cursor + 8:cursor + 8 + size]
        crc = struct.unpack('>I', image[cursor + 8 + size:cursor + 12 + size])[0]
        require(zlib.crc32(kind + data) & 0xffffffff == crc, 'PNG CRC错误')
        if kind == b'IHDR':
            header = struct.unpack('>IIBBBBB', data)
        elif kind == b'IDAT':
            chunks.append(data)
        cursor += 12 + size
    require(header[2:] == (8, 6, 0, 0, 0) and expected_size in (None, header[:2]), '像素材质尺寸/格式改变')
    width, height = header[:2]
    raw = zlib.decompress(b''.join(chunks));stride = width * 4
    require(len(raw) == height * (stride + 1), 'PNG行数据长度错误')
    previous = bytearray(stride);decoded = []
    for y in range(height):
        offset = y * (stride + 1);mode = raw[offset];line = bytearray(raw[offset + 1:offset + 1 + stride])
        require(mode in range(5), 'PNG过滤类型错误')
        for i in range(stride):
            left, up, upper_left = line[i - 4] if i >= 4 else 0, previous[i], previous[i - 4] if i >= 4 else 0
            if mode == 1: prediction = left
            elif mode == 2: prediction = up
            elif mode == 3: prediction = (left + up) // 2
            elif mode == 4:
                p = left + up - upper_left;distances = [abs(p - n) for n in (left, up, upper_left)]
                prediction = (left, up, upper_left)[distances.index(min(distances))]
            else: prediction = 0
            line[i] = (line[i] + prediction) % 256
        decoded.append(bytes(line))
        previous = line
    return decoded


def resource(root, identity, kind='assets'):
    require(isinstance(identity, str) and re.fullmatch(r'yuanxian:[a-z0-9_/.-]+', identity) is not None
            and not identity.split(':')[1].startswith('/') and '..' not in identity.split(':')[1].split('/'), '非法资源引用：' + str(identity))
    namespace, name = identity.split(':')
    return root / 'src/main/resources' / kind / namespace / name


def source_designs(root):
    rows = read_json(root / 'equipment/immortal/sets.json')['sets']
    designs = {row['id']: row for row in rows}
    require(len(rows) == len(designs) == 15, '作者数据必须十五套且身份不重复')
    require(all(sum(r['level'] == level for r in rows) == 3 for level in range(1, 6)), '每境必须三套')
    return designs


def load_texture(root, identity):
    """返回贴图各行的透明度，用来确认每个面确实取到了像素。"""
    path = resource(root, identity)
    rows = decode_png(path.read_bytes())
    metadata = read_json(Path(str(path) + '.mcmeta'))
    require(metadata.get('texture', {}).get('blur') is False, identity + '：纹理没有Nearest采样')
    return [row[3::4] for row in rows]


def validate_quad(quad, alpha, label):
    vector(quad, 23, label)
    normal, corners = quad[:3], [quad[k:k + 5] for k in range(3, 23, 5)]
    require(abs(sum(n * n for n in normal) - 1) < 1e-3, label + '：法线未单位化')
    require(all(0 <= v <= 1 for c in corners for v in c[3:]), label + '：UV越界')
    a, b, c, d = (corner[:3] for corner in corners)
    ab, ac = [b[k] - a[k] for k in range(3)], [c[k] - a[k] for k in range(3)]
    cross = [ab[1]*ac[2]-ab[2]*ac[1], ab[2]*ac[0]-ab[0]*ac[2], ab[0]*ac[1]-ab[1]*ac[0]]
    area = math.sqrt(sum(v * v for v in cross))
    require(area > 1e-6, label + '：退化的四边形')
    require(sum(x * y for x, y in zip(cross, normal)) > .99 * area, label + '：法线与正面朝向不符')
    require(abs(sum(cross[k] * (d[k] - a[k]) for k in range(3))) < .02 * area, label + '：四角不共面')
    height, width = len(alpha), len(alpha[0])
    us, vs = [c[3] * width for c in corners], [c[4] * height for c in corners]
    left, right, top, bottom = round(min(us)), round(max(us)), round(min(vs)), round(max(vs))
    require(right > left and bottom > top, label + '：没有贴图像素')
    require(any(any(alpha[y][left:right]) for y in range(top, bottom)), label + '：整面透明')


def validate_mesh(data, identity, level, textures):
    """textures 为 贴图引用 -> 各行透明度。"""
    require(data.get('version') == 2 and data.get('set_id') == identity and data.get('level') == level, identity + '：网格身份/版本错误')
    require(data.get('texture') == f'yuanxian:textures/immortal_equipment/{identity}.png', identity + '：贴图引用不符')
    moves, lights, sprites = data.get('moves', []), data.get('lights', []), data.get('sprites')
    for move in moves:
        require(move['kind'] in ('sway', 'bob', 'spin', 'grow') and move['axis'] in ('x', 'y', 'z'), identity + '：动作类型错误')
        vector(move['pivot'], 3, identity + '转轴'); vector(move['lift'], 3, identity + '位移')
        require(all(finite(move[k]) for k in ('angle', 'offset', 'walk')) and move['period'] > 0, identity + '：动作参数错误')
    for light in lights:
        require(light['period'] > 0 and 0 <= light['min'] <= light['max'] <= 1 and light['power'] > 0, identity + '：明灭参数错误')
    for emit in data.get('emits', []):
        require(emit['slot'] in SLOTS and emit['bone'] in set().union(*SLOT_BONES.values()), identity + '：飘散物槽位/骨骼错误')
        require(0 <= emit['sprite'] < sprites and emit['count'] > 0 and emit['life'] > 0 and emit['every'] > 0, identity + '：飘散物参数错误')
    seen, solid = set(), {}
    for surface in data.get('surfaces', []):
        slot, bone, profile = surface['slot'], surface['bone'], surface['profile']
        label = f'{identity}/{slot}/{bone}'
        require(slot in SLOTS and bone in SLOT_BONES[slot], label + '：槽位/骨骼错误')
        require(surface['material'] in ('cloth', 'glow', 'glass'), label + '：材质错误')
        require(profile == 'both' or profile in ('standard', 'slim') and bone.endswith('_arm'), label + '：细臂改变了非手臂部件')
        require(all(type(i) is int and 0 <= i < len(moves) for i in surface['moves']), label + '：未知动作')
        light = surface.get('light')
        require(light is None or type(light) is int and 0 <= light < len(lights), label + '：未知明灭')
        texture = data['texture'] if light is None else data.get('light_texture')
        require(texture in textures, label + '：缺少贴图')
        require(surface['quads'], label + '：空部件')
        for quad in surface['quads']:
            validate_quad(quad, textures[texture], label)
        if light is None:
            seen |= {(slot, p) for p in (('standard', 'slim') if profile == 'both' else (profile,))}
            if profile != 'slim':
                solid[slot] = solid.get(slot, 0) + len(surface['quads'])
    require(seen == {(s, p) for s in SLOTS for p in ('standard', 'slim')}, identity + '：四槽或两种身形不完整')
    return solid


def validate_gui_icon(root, identity):
    model = read_json(resource(root, f'yuanxian:models/item/{identity}.json'))
    require(model.get('loader') == 'neoforge:separate_transforms', identity + '：缺少独立GUI分支')
    require(model.get('base', {}).get('loader') == 'neoforge:obj', identity + '：非GUI视角必须保留OBJ')
    perspectives = model.get('perspectives', {})
    require(set(perspectives) == {'gui'}, identity + '：GUI图标覆盖了其他物品视角')
    gui = perspectives['gui'];texture = f'yuanxian:item/{identity}'
    require(gui.get('parent') == 'minecraft:item/generated' and gui.get('textures') == {'layer0': texture},
            identity + '：GUI图标引用与物品身份不符')
    require(model.get('gui_light') == gui.get('gui_light') == 'front', identity + '：GUI光照必须为front')
    require(not gui.get('display'), identity + '：GUI图标不得叠加三维显示变换')
    rows = decode_png(resource(root, f'yuanxian:textures/item/{identity}.png').read_bytes(), (16, 16))
    alpha = {value for row in rows for value in row[3::4]}
    require(alpha == {0, 255}, identity + '：GUI图标需要透明背景和不抗锯齿的实体像素')


def validate_item(root, identity, texture, quads):
    model = read_json(resource(root, f'yuanxian:models/item/{identity}.json'))
    if model.get('loader') == 'neoforge:separate_transforms': model = model['base']
    require(model.get('loader') == 'neoforge:obj', identity + '：手持和地面视角不是三维OBJ')
    positions, uvs, faces, libraries = [], [], [], []
    for line in resource(root, model['model']).read_text().splitlines():
        words = line.split()
        if not words: continue
        tag, values = words[0], words[1:]
        if tag in ('v', 'vt'):
            row = [float(n) for n in values]
            vector(row, 2 if tag == 'vt' else 3, identity + '/' + tag)
            {'v': positions, 'vt': uvs}[tag].append(row)
        elif tag == 'f': faces.append(values)
        elif tag == 'mtllib': libraries.append(values[0])
    require(len(faces) == quads and len(libraries) == 1, identity + '：OBJ面数与穿戴模型不一致')
    for face in faces:
        require(len(face) == 4, identity + '：OBJ不是四边形')
        for corner in face:
            ix = corner.split('/')
            require(len(ix) >= 2 and all(n.isdigit() for n in ix[:2]), identity + '：OBJ缺UV索引')
            require(1 <= int(ix[0]) <= len(positions) and 1 <= int(ix[1]) <= len(uvs), identity + '：OBJ索引越界')
    require(all(0 <= n <= 1 for uv in uvs for n in uv), identity + '：OBJ UV越界')
    maps = [line.split()[1] for line in resource(root, libraries[0]).read_text().splitlines() if line.startswith('map_Kd')]
    require(maps and set(maps) == {texture}, identity + '：OBJ没有使用本套贴图')


def validate_ingot(root, identity):
    model = read_json(resource(root, f'yuanxian:models/item/{identity}.json'))
    require(model == {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'yuanxian:item/{identity}'}},
            identity + '：锭必须引用对应的手绘物品贴图')
    source = root / 'equipment/immortal/ingots' / (identity + '.png')
    texture = resource(root, f'yuanxian:textures/item/{identity}.png').read_bytes()
    require(texture == source.read_bytes(), identity + '：锭贴图与作者原稿不一致')
    rows = decode_png(texture, (32, 32))
    require({value for row in rows for value in row[3::4]} == {0, 255}, identity + '：锭贴图需要二值透明度')
    for extension in ('.obj', '.mtl'):
        require(not resource(root, f'yuanxian:models/immortal_equipment/{identity}{extension}').exists(),
                identity + '：残留旧锭模型')


def validate(root=ROOT):
    designs = source_designs(root)
    assets, data = root / 'src/main/resources/assets/yuanxian', root / 'src/main/resources/data/yuanxian'
    manifest_path = assets / 'immortal_equipment/provenance.json'
    manifest = read_json(manifest_path)
    require(manifest.get('set_count') == 15 and manifest.get('item_count') == 75 and manifest.get('inputs'), '导出来源清单缺身份')
    for name, expected in manifest['inputs'].items():
        require(not Path(name).is_absolute() and '..' not in Path(name).parts, '导出来源清单路径越界')
        require(hashlib.sha256((root / name).read_bytes()).hexdigest() == expected, '导出来源漂移：' + name)
    catalogue = read_json(data / 'immortal_equipment/catalogue.json')
    require(catalogue.get('version') == 1, '目录版本错误')
    balance = read_json(root / 'equipment/immortal/balance.json')
    require(catalogue.get('tiers') == balance['tiers'], '耐久与附魔档位不是作者输入原值')
    require(catalogue.get('armor_curve') == balance['armor_curve'], '护甲曲线与作者输入不符')
    sets = catalogue.get('sets', [])
    require(len(sets) == 15 and {s['id'] for s in sets} == set(designs), '目录十五套身份错误')
    # 玄铁是普通装备，目录单独一份，外观走同一套格式。
    plain = read_json(data / 'equipment/catalogue.json')['items']
    require({i['slot'] for i in plain} == set(SLOTS) and len({(i['model'], i['texture']) for i in plain}) == 1, '玄铁四件目录不完整')
    looks = [(row['id'], row['level'], row, row['armor']) for row in sets] + [('xuantie', 0, plain[0], plain)]
    atlas = {row['sprite'] for row in read_json(root / 'src/main/resources/assets/minecraft/atlases/blocks.json')['sources'] if 'sprite' in row}
    sprites = decode_png(resource(root, EFFECTS).read_bytes())
    require(len(sprites[0]) // 4 % len(sprites) == 0, '飘散物贴图不是横排方格')
    for identity, level, row, armor in looks:
        require(row['model'] == f'yuanxian:immortal_equipment/{identity}.json', identity + '：网格引用不符')
        model = read_json(resource(root, row['model']))
        require(row['texture'] == model['texture'], identity + '：目录与网格的贴图不一致')
        require(model['sprites'] == len(sprites[0]) // 4 // len(sprites), identity + '：飘散物贴图格数不符')
        textures = {name: load_texture(root, name) for name in (model['texture'], model.get('light_texture')) if name}
        quads = validate_mesh(model, identity, level, textures)
        sprite = f'yuanxian:immortal_equipment/{identity}'
        require(sprite in atlas, identity + '：立体物品贴图没有进入方块图集')
        require(len(armor) == 4 and {a['slot'] for a in armor} == set(SLOTS), identity + '：四件目录不完整')
        for item in armor:
            expected = f"{identity}_{SLOTS[item['slot']]}"
            require(item['id'] == 'yuanxian:' + expected, '物品ID不符：' + item['id'])
            validate_item(root, expected, sprite, quads[item['slot']])
            validate_gui_icon(root, expected)
    ids = []
    lang = read_json(assets / 'lang/zh_cn.json')
    for row in sets:
        identity, spec = row['id'], designs[row['id']]
        require(row['level'] == spec['level'] and row['name'] == spec['name'], identity + '：套装名/境界改变')
        require(row['bonuses'] == balance['sets'][identity]['bonuses'], identity + '：套装规则与作者输入不符')
        for item in [*row['armor'], row['ingot']]:
            expected = item['id'].split(':')[1]
            ids.append(item['id'])
            require(item.get('name') and lang.get('item.yuanxian.' + expected) == item['name'], expected + '：中文名未接入')
            require(re.search('[\u4e00-\u9fff]', item['name']), expected + '：名称不是中文')
            if 'slot' in item:
                require(item['stats'] == balance['sets'][identity]['parts'][item['slot']], expected + '：基础属性与作者输入不符')
            else:
                require(expected == identity + '_ingot', '物品ID不符：' + item['id'])
                validate_ingot(root, expected)
    require(len(ids) == 75 and len(set(ids)) == 75, '必须75个唯一ID')
    return {'status': 'passed', 'sets': 15, 'looks': len(looks), 'armor': 60, 'ingots': 15, 'gui_icons': 4 * len(looks),
            'git_head': subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=root, text=True).strip(),
            'export_provenance_sha256': hashlib.sha256(manifest_path.read_bytes()).hexdigest(),
            'runtime': 'not_verified', 'owner_appearance': 'not_verified'}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=ROOT)
    parser.add_argument('--report', type=Path)
    args = parser.parse_args()
    try:
        result = validate(args.root.resolve())
    except (ValueError, KeyError, OSError, subprocess.CalledProcessError) as error:
        result = {'status': 'failed', 'error_type': type(error).__name__, 'error': str(error), 'runtime': 'not_verified'}
    output = json.dumps(result, ensure_ascii=False, indent=2) + '\n'
    if args.report:
        args.report.parent.mkdir(parents=True, exist_ok=True);args.report.write_text(output, encoding='utf-8')
    print(output, end='')
    return 0 if result['status'] == 'passed' else 1


if __name__ == '__main__':
    sys.exit(main())
