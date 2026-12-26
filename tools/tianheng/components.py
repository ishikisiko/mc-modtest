"""天衡殿底图负责院址、交易站位和总殿后院的整块主体。檐廊与陈设由街区图纸施工。"""
from __future__ import annotations

import argparse
import base64
from functools import lru_cache
import gzip
import io
import json
from pathlib import Path
import struct

import numpy as np
from PIL import Image
from tools import block_relief

ROOT = Path(__file__).resolve().parents[2]
AUTHOR = ROOT / 'blueprints/tianheng'
ASSETS = Path('assets/yuanxian')
DATA = Path('data/yuanxian')
NAMES = {
    'foot':'深色台基', 'stone':'青石', 'pave':'街坪', 'ashlar':'石砌饰面',
    'wall':'灰泥墙', 'earth':'赭砖', 'beam':'梁木', 'wood':'深木',
    'deck':'楼板', 'ridge':'青脊', 'gold':'铜线',
    'grille':'格窗纸', 'red':'朱毯',
    'jade':'碧玉', 'porcelain':'浅玉', 'relief':'浮雕石',
    'gilt':'鎏金', 'lacquer':'漆木', 'slate':'墨瓦', 'ink_jade':'深青饰面',
}


def encode(value):
    return (json.dumps(value, ensure_ascii=False, separators=(',', ':'))+'\n').encode()


def blob(value):
    return gzip.decompress(base64.b64decode(value, validate=True))


class Output:
    def __init__(self, directory):
        self.directory = Path(directory)

    def put(self, path, value):
        destination = self.directory / path
        destination.parent.mkdir(parents=True, exist_ok=True)
        destination.write_bytes(value)

    def json(self, path, value):
        self.put(path, encode(value))


def rear_structure(solid, frame, roles):
    """保留总殿后墙、两翼殿身、石台和整块瓦顶。旧货堆、灯柱和树在这段主体之后。"""
    width, height, depth = frame['size']
    raw = np.zeros((height, depth, width), np.uint8)
    commands = blob(frame['commands'])
    count = frame['structural_commands']
    if len(commands) % 8 or not 0 < count <= len(commands)//8:
        raise ValueError('总殿后院主体指令长度错误')
    for x, y, z, X, Y, Z, value, _ in struct.iter_unpack('<8B', commands[:count * 8]):
        if not (0 <= x < X <= width and 0 <= y < Y <= height and 0 <= z < Z <= depth and value < len(roles)):
            raise ValueError(('总殿后院体块越界', x, y, z, X, Y, Z))
        raw[y:Y, z:Z, x:X] = value
    x, z = frame['origin']
    front = frame['front']
    _, d, w = solid.shape
    solid[:, front-z:, :] = raw[:, front:z+d, x:x+w]


@lru_cache(maxsize=1)
def compile_architecture():
    data = json.loads((AUTHOR/'architecture.json').read_bytes())
    roles = [''] + data['role_order']
    if data['schema'] != 2 or len(set(roles)) != len(roles):
        raise ValueError('天衡殿材质目录无效')
    choices = {}
    used = set()
    for key, plan in data['plans'].items():
        w, h, d = plan['size']
        solid = np.zeros((h, d, w), np.uint8)
        for x, y, z, X, Y, Z, role in plan['courses']:
            if not (0 <= x < X <= w and 0 <= y < Y <= h and 0 <= z < Z <= d):
                raise ValueError((key, '天衡殿台基越界', x, y, z))
            solid[y:Y, z:Z, x:X] = roles.index(role)
        if 'rear_frame' in plan:
            rear_structure(solid, plan['rear_frame'], roles)
        if (solid[0] == 0).any():
            raise ValueError((key, '缺少完整院落地基'))
        used.update(roles[i] for i in np.unique(solid) if i)
        choices[key] = plan, solid
    mats = {role: {
        'id': 'tianheng_'+role, 'role': role, 'name': '天衡殿·'+NAMES[role],
        'collides': True, 'opaque': True,
        'sound': 'wood' if role in ('beam', 'wood', 'deck', 'lacquer') else 'stone',
        'light_level': 0,
    } for role in sorted(used)}
    return roles, mats, data['textures'], choices


FINISHES = {
    'foot': 'block', 'stone': 'stone', 'pave': 'paving', 'ashlar': 'stone',
    'wall': 'plaster', 'earth': 'stone', 'jade': 'jade', 'porcelain': 'jade',
    'beam': 'wood', 'wood': 'wood', 'deck': 'planks', 'lacquer': 'wood',
    'ridge': 'tile', 'slate': 'tile', 'gold': 'metal', 'gilt': 'metal',
    'red': 'cloth', 'relief': 'relief', 'grille': 'paper',
}


def export(directory, write_language=False):
    _,mats,images,choices=compile_architecture()
    out=Output(directory)
    names={}
    for role,material in mats.items():
        ident=material['id']
        texture='yuanxian:block/tianheng/'+ident
        original = base64.b64decode(images[role], validate=True)
        kind = FINISHES.get(role)
        model = {'parent':'minecraft:block/cube_all','textures':{'all':texture}}
        base = np.asarray(Image.open(io.BytesIO(original)).convert('RGB')).mean(axis=(0, 1))
        block_relief.cube(out, ASSETS, ident, model,
                          lambda i: block_relief.png(kind, base, ident, i) if kind else original, kind)
        out.json(ASSETS/f'models/item/{ident}.json',{'parent':'yuanxian:block/'+ident})
        out.json(DATA/f'loot_table/blocks/{ident}.json',{
            'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':'yuanxian:'+ident}]}],
        })
        names['block.yuanxian.'+ident]=material['name']
    # 街区的白灯罩仍使用旧灯芯贴面，可直接取材，无须单独注册整立方灯芯。
    lamp = Image.open(io.BytesIO(base64.b64decode(images['lamp'], validate=True))).convert('RGB')
    out.put(ASSETS/'textures/block/tianheng/tianheng_lamp.png',
            block_relief.png('lamp', np.asarray(lamp).mean(axis=(0, 1)), 'tianheng_lamp', 0))
    out.json(DATA/'tianheng/components/catalog.json',dict(schema=1,materials=list(mats.values()),
             banks=[],layout={},strength=2.0,explosion_resistance=5.0))
    # 古迹箱表等独立任务只用 Output，不读取天衡殿的中文名。
    from tools.language_assets import language_text, load_language
    language = ROOT/'src/main/resources/assets/yuanxian/lang/zh_cn.json'
    original = load_language(language.read_text())
    wanted = {k: v for k, v in original.items() if not k.startswith('block.yuanxian.tianheng_')} | names
    if write_language:
        language.write_text(language_text(original, wanted))
    elif original != wanted:
        raise ValueError('天衡殿建材已变更，请用 tools.tianheng.components --language 同步中文')
    print(json.dumps(dict(materials=len(mats),buildings=list(choices)),ensure_ascii=False))


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out',type=Path,required=True)
    parser.add_argument('--language',action='store_true',help='同步天衡殿建材的中文名称')
    args = parser.parse_args()
    export(args.out, args.language)
