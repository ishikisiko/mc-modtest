"""保留整城稿的墙线、巡道、角台与船道，在原砌体上分出基脚和压顶。"""
from itertools import product

import numpy as np
from PIL import Image, ImageDraw

from lord_manors import town_materials
from . import gate_gallery as gate
from .terrain import STONE
from .street_details import UNIT


def cladding(w, cfg, points, original):
    """北原的青灰砌石还用于城内，只有墙线及外挑角台范围内的墙列换料。"""
    style = cfg['masonry']
    band = Image.new('L', (w.w, w.d))
    ImageDraw.Draw(band).line(points, fill=1, width=17, joint='curve')
    z, x = np.nonzero(np.asarray(band))
    columns = w.blocks[:, z, x]
    stone = columns == w.ids[original]
    height = stone.sum(axis=0)
    trim = columns == w.ids[STONE]
    # 北原另有同料的矮座，沿坡的矮墙可由顶上的条石或踏步识别。
    body = height > 0
    if not cfg.get('streetscape'):
        body &= (height >= 3) | trim.any(axis=0)
    # 水关上方的券身与水中的桥脚分开处理，不在拱顶上画一道墙基。
    ground = w.ground[z, x].astype(int)
    foot = stone & (height >= 3) & (np.arange(w.h)[:, None] <= ground + 2)
    columns[stone & body] = w.code(style['body'])
    columns[foot] = w.code(style['foot'])
    columns[trim & body] = w.code(style['cap'])
    w.blocks[:, z, x] = columns


def tower_deck(w, x, z, radius, style):
    """给出挑的台沿加承托，原有巡道接入台面处留空。"""
    deck = int(np.flatnonzero(w.blocks[:, z, x] == w.ids[style['cap']])[-1])
    trim = style['corbel']
    for dx, dz in product(range(-radius, radius+1), repeat=2):
        if max(abs(dx), abs(dz)) != radius:
            continue
        u, v = x+dx, z+dz
        if w.blocks[deck, v, u] != w.ids[STONE]:
            continue
        w.set(u, deck, v, style['cap'])
        if w.blocks[deck-1, v, u]:
            continue
        if abs(dx) == abs(dz):
            support = gate.slab(trim, 'top')
        else:
            face = ('west' if dx > 0 else 'east') if abs(dx) == radius else ('north' if dz > 0 else 'south')
            support = gate.stairs(trim, face, 'top')
        w.set(u, deck-1, v, support)
    return deck


def corbels(w, data, style):
    for x, z in data['towers']:
        tower_deck(w, x, z, 6, style)

    # 船道上方的石券宽度各异，两面檐口按闸墩间距收头，不动水线和原有的券石。
    trim = style['corbel']
    for x, z, y, turn, width, _ in data['water_gates']:
        for side in (-1, 1):
            face = ('west' if side > 0 else 'east') if turn%2 else ('north' if side > 0 else 'south')
            for along in range(1-width//2, width//2):
                dx, dz = (side*4, along) if turn%2 else (along, side*4)
                w.set(x+dx, y+14, z+dz, gate.stairs(trim, face, 'top'))
                if abs(along) == width//2-2:
                    w.set(x+dx, y+13, z+dz, gate.stairs(trim, face, 'top'))


def gate_bricks(field, data, cfg, models):
    """城门细木作单列砖面。市场、府邸和其他建筑仍用各自原有的材质。"""
    materials = field['materials'].tolist()
    x, _, z, width, height, depth, kind = field['details'].astype(int).T
    u, v = (x+width/2)/UNIT, (z+depth/2)/UNIT
    selected = np.zeros(len(x), dtype=bool)
    for name, cx, cz, _, _ in cfg['gates']:
        spec = models[name]
        selected |= ((kind == materials.index('wallBase')) &
                     (abs(u-cx) <= spec['width']/2+2) & (abs(v-cz) <= spec['depth']/2+4))
    for cx, cz, _, turn, span, _ in data['water_gates']:
        side, across = (u-cx, v-cz) if turn%2 else (v-cz, u-cx)
        selected |= ((kind == materials.index('stone')) & (height >= 3*UNIT) &
                     (abs(side) < 6) & (abs(across) < span/2+6))
    if not selected.any():
        raise ValueError('没有找到陆门的石作构件')
    material = next(m for m in town_materials.load() if 'yuanxian:'+m['id'] == cfg['masonry']['body'])
    pixels = town_materials.coursed_stone(material, field['pixels'].shape[1])
    field['details'][selected, 6] = len(field['pixels'])
    field['pixels'] = np.concatenate((field['pixels'], np.asarray([pixels], np.uint8)[...,:3]))
    field['flags'] = np.concatenate((field['flags'], np.zeros((1, 2), field['flags'].dtype)))
