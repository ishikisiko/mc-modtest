"""按各房图纸拼装通用木作。画屏、乐器等单独雕制的陈设保留细网格。"""
from __future__ import annotations

from collections import defaultdict
from dataclasses import dataclass, field
import gzip
import json
from pathlib import Path
import struct

import numpy as np
from PIL import Image

from province_capitals.regional.v2.common import write_json
from sect_blueprints import joinery
from sect_blueprints.furniture_mesh import Atlas, FACE, Piece
from tools.architecture_kit.catalogue import FACINGS

BANK_SIZE = 32
RUG = 'sect_detail_rug'
DECK = 'minecraft:spruce_slab[type=top,waterlogged=false]'
# 地毯与地面齐平，侧面和底面沿用原方块的纹理。灯、台阶和落差处不铺。
SUBSTRATES = {
    'minecraft:spruce_planks': ('spruce_planks', 'spruce_planks'),
    'minecraft:smooth_stone': ('smooth_stone', 'smooth_stone'),
    'minecraft:cut_sandstone': ('cut_sandstone', 'sandstone_bottom'),
    'minecraft:smooth_sandstone': ('sandstone_top', 'sandstone_top'),
}


def weave(palette, width, depth, pattern):
    """以整条地毯为单位织出边线和菱花，最后再按格切图。"""
    def rgb(key):
        return np.array(list(bytes.fromhex(palette['carpet_' + key])), dtype=float)

    deep, silk, thread = rgb('deep'), rgb('cloth'), rgb('gold')
    if pattern == 'hall':
        base = deep * .21 + silk * .79
    elif pattern == 'indigo':
        base = deep * .52 + silk * .48
    elif pattern == 'reed':
        base = np.array([186, 128, 75]) * .68 + silk * .32
    else:
        raise ValueError('未知宗门织纹：' + pattern)
    gold = thread * .83 + base * .17
    y, x = np.mgrid[:depth*16, :width*16]
    edge = np.minimum(np.minimum(x, width*16-1-x), np.minimum(y, depth*16-1-y))
    local = np.abs(x+.5-width*8)
    turn = np.abs((y+16) % 32-16)
    knot = np.abs((y+4) % 8-4)
    line = local + turn
    color = np.full((*x.shape, 3), base)
    if pattern != 'reed':
        if width >= 5:
            accent = .48 * ((line >= 11) & (line < 13)) + .36 * ((line >= 8) & (line < 9))
            accent += .46 * ((np.abs(turn-local) < 1) & (local < 5))
            accent += .31 * ((turn > 4) & (np.abs(local-18-knot) < 1))
        else:
            accent = .37 * ((line >= 5) & (line < 6)) + .36 * (line < 2)
        color += (gold - base) * (.72 * accent[:, :, None])
    color[edge < 7] = deep
    color[(edge < 5) & (np.abs(edge-2-knot) < 1)] = deep*.2 + gold*.8
    color[(edge == 1) | (edge == 5)] = gold
    color[edge == 0] = deep*.68
    color += ((x+y) % 2 - .5)[:, :, None] * 6
    return np.clip(np.rint(color), 0, 255).astype(np.uint8)


def transform(x, z, turns):
    return ((x, z), (z, -x), (-x, -z), (-z, x))[turns]


def state_name(ident, slot, facing=None):
    # 第零款是注册时的默认值。因而后续图纸即使只用到这一款，也不用增设 shape 属性。
    props = [f'facing={facing}'] if facing else []
    if slot:
        props.append(f'shape={slot}')
    suffix = '[' + ','.join(props) + ']' if props else ''
    return f'yuanxian:{ident}{suffix}'


@dataclass
class Arrangement:
    blocks: dict = field(default_factory=dict)
    supports: set = field(default_factory=set)
    carpets: dict = field(default_factory=dict)

    def put(self, pos, state):
        if pos in self.blocks:
            raise ValueError(f'两件宗门陈设在 {pos} 相交')
        self.blocks[pos] = state

    def add(self, tiles, x, y, z):
        for (i, j, k), state in tiles:
            self.put((x+i, y+j, z+k), state)
            if j == 0:
                self.supports.add((x+i, y-1, z+k))


def profile(boxes, light):
    return {'boxes': boxes, 'collision': boxes, 'occlusion': [], 'translucent': {}, 'light': light}


class Furnishings:
    def __init__(self, source: Path, lighting):
        self.source = source
        self.lighting = lighting
        self.palettes = json.loads((source/'palettes.json').read_bytes())
        self.titles = {RUG: '宗门织毯地板'}
        self.variants = {}
        self.finishes = {}
        self.pieces = {}
        self.tiles = {}
        self.groups = defaultdict(list)
        self.facings = defaultdict(list)
        self.slots = {}
        self.states = set()
        self.atlas = Atlas()
        self.rugs = {}

    def piece(self, key, family):
        if key not in self.titles:
            path = self.source/'pieces'/f'{key}.json'
            definition = json.loads(path.read_bytes())
            self.titles[key] = definition['name']
            if 'finish' in definition:
                self.finishes[key] = definition['finish']
            for variant in definition['variants']:
                for style in variant['families']:
                    if (key, style) in self.variants:
                        raise ValueError(f'同一宗门形制重复定义家具：{key} {style}')
                    self.variants[key, style] = variant
        variant = self.variants[key, family]
        ref = key, tuple(variant['families'])
        if ref not in self.pieces:
            self.pieces[ref] = Piece(variant)
        return self.pieces[ref]

    def register(self, key, boxes, light, model):
        # 一种材质的一款切面只占一个编号，方向由方块状态携带。
        tag = key, tuple(map(tuple, boxes)), light, model
        if tag not in self.slots:
            category = RUG if key == RUG else 'sect_detail_furniture_' + key
            bank, shape = divmod(len(self.groups[key]), BANK_SIZE)
            ident = f'{category}_{bank:03d}'
            self.groups[key].append((ident, profile(boxes, light), model))
            self.slots[tag] = ident, shape
        return self.slots[tag]

    def template(self, family, key, turns, scale):
        if turns not in range(4):
            raise ValueError('陈设方向无效')
        item = self.piece(key, family)
        finish = self.finishes.get(key, family)
        ref = item, finish, scale
        if ref not in self.tiles:
            parts = item.tiles(scale, self.palettes[finish], self.atlas, self.lighting['block_light'])
            self.tiles[ref] = [(cell, self.register(key, boxes, light, mesh))
                               for cell, boxes, light, mesh in parts]
            if not self.tiles[ref]:
                raise ValueError('宗门家具缺少构件：' + key)
        # 图纸以旋转后包围盒的最小角定位：+Z 朝向转一刻后指向 +X。
        width, _, depth = item.size(scale)
        ox, oz = transform(width-1, depth-1, turns)
        ox, oz = min(0, ox), min(0, oz)
        facing = FACINGS[-turns]
        placed = []
        for (x, y, z), (ident, slot) in self.tiles[ref]:
            i, k = transform(x, z, turns)
            # 固定陈设没有物品。只声明图纸实际使用的朝向，首个方向是本组的默认值。
            seen = self.facings[ident]
            if facing not in seen:
                seen.append(facing)
            state = state_name(ident, slot, None if facing == seen[0] else facing)
            self.states.add(state)
            placed.append(((i-ox, y, k-oz), state))
        return placed

    def rug(self, tile, substrate):
        if tile not in self.rugs:
            self.rugs[tile] = len(self.rugs)
        slot = self.register(RUG, [[0, 0, 0, 16, 16, 16]], 0, (self.rugs[tile], substrate))
        state = state_name(*slot)
        self.states.add(state)
        return state

    def arrange(self, spec, family):
        name = spec['id'].split(':')[1]
        source = self.source/'layouts'/f'{name}.json'
        rooms = json.loads(source.read_bytes())['rooms']
        result = Arrangement()
        for room in rooms:
            if not room.get('pieces') and not room.get('joinery'):
                raise ValueError(f"空置的宗门房间：{name} {room['name']}")
            joinery.place(room, result)
            for key, x, y, z, turns, scale in room.get('pieces', ()):
                result.add(self.template(family, key, turns, scale), x, y, z)
            if 'deck' in room:
                x, y, z, width, depth, turns = room['deck']
                for i in range(width):
                    for j in range(depth):
                        u, v = transform(i, j, turns)
                        result.put((x+u, y-1, z+v), DECK)
            for x, y, z, width, depth, turns, pattern in room.get('runners', ()):
                image = weave(self.palettes[family], width, depth, pattern)
                for i in range(width):
                    for j in range(depth):
                        u, v = transform(i, j, turns)
                        piece = image[j*16:j*16+16, i*16:i*16+16]
                        result.carpets[x+u, y-1, z+v] = np.rot90(piece, turns).tobytes()
        w, _, d = spec['size']
        for x, y, z in result.blocks.keys() | result.carpets.keys():
            if not (0 <= x < w and 0 <= y <= spec['max_y'] and 0 <= z < d):
                raise ValueError(f'宗门陈设超出蓝图：{name} {(x,y,z)}')
        return result

    def place(self, name, layout, state, columns, material):
        for (x, y, z), block in layout.blocks.items():
            existing = state(x, y, z)
            if existing != 'minecraft:air':
                raise ValueError(f'宗门陈设与原构件相交：{name} {(x,y,z)} {existing}')
            columns[z, x][y] = material(block)
        for x, y, z in layout.supports:
            if state(x, y, z) in ('minecraft:air', 'minecraft:water'):
                raise ValueError(f'宗门陈设缺少承托：{name} {(x,y,z)}')
        for (x, y, z), tile in layout.carpets.items():
            substrate = state(x, y, z)
            if substrate in SUBSTRATES:
                columns[z, x][y] = material(self.rug(tile, substrate))

    def export(self, assets, banks, names):
        folder = assets/'textures/block/sect_furniture'
        self.atlas.write(folder/'materials.png')
        for pixels, i in self.rugs.items():
            Image.frombytes('RGB', (16, 16), pixels).save(folder/f'rug_{i}.png')
        base = 'yuanxian:block/sect_furniture'
        write_json(assets/'models/block/sect_furniture.json', {
            'parent': 'minecraft:block/block',
            'textures': {'particle': 'minecraft:block/spruce_planks', 'surface': base+'/materials'}})
        meshes = {}
        for key, entries in self.groups.items():
            for first in range(0, len(entries), BANK_SIZE):
                rows = entries[first:first+BANK_SIZE]
                ident = rows[0][0]
                names['block.yuanxian.' + ident] = self.titles[key]
                bank = dict(id=ident, full_cube=key == RUG, profiles=[p for _, p, _ in rows])
                banks.append(bank)
                if key != RUG:
                    # 细木作仍以 1/128 格网格编网。碰撞、光照和方块入口由总目录提供。
                    bank['mesh'] = base
                    bank['facings'] = self.facings[ident]
                    meshes[ident] = [mesh for _, _, mesh in rows]
                    continue
                bank['palette'] = {}
                for i, (_, piece, model) in enumerate(rows):
                    tex, block = model
                    side, bottom = SUBSTRATES[block]
                    role = f'rug_{tex}_{block.split(":")[1]}'
                    bank['palette'][role] = dict(texture='minecraft:block/' + side, layer='solid',
                                                 sides=dict(up=f'{base}/rug_{tex}', down='minecraft:block/' + bottom))
                    bank['profiles'][i] = dict(piece, boxes=[[0, 0, 0, 16, 16, 16, role]],
                                               model_path='block/sect_furniture/' + role)
        # 模型只发给客户端。每组记录实际切格数，四个朝向共读一份局部网格。
        stream = bytearray(struct.pack('>4sH', b'YXF2', len(meshes)))
        for name, cells in meshes.items():
            raw = name.encode('ascii')
            stream.extend(struct.pack('>H', len(raw)))
            stream.extend(raw)
            stream.extend(struct.pack('>H', len(cells)))
            for mesh in cells:
                stream.extend(struct.pack('>H', len(mesh) // FACE.size))
                stream.extend(mesh)
        path = assets/'models/block/sect_furniture/mesh.bin.gz'
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(gzip.compress(stream, mtime=0))
