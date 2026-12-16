"""灵岳山墙：两翼接南关腰线，沿墙外沿的实际格序砌成对石垛。"""
from itertools import pairwise, product

import numpy as np
from PIL import Image, ImageFilter

from . import lingyue_gate as gate
from .gate_gallery import block

FOOT = block('deepslate_bricks')


def terraces(ground, center, heights, entrance):
    """每个墙心向四周扩一格。斜墙内外两排都参与收坡，避免马道比旁边的墙帽低两格。"""
    crown = np.zeros_like(ground)
    for (x, z), top in zip(center, heights):
        if entrance:
            cx, floor, cz = entrance
            if abs(x-cx) <= gate.WING+12 and abs(z-cz) <= 10:
                top = max(top, floor+gate.BELT)
        patch = crown[z-1:z+2, x-1:x+2]
        np.maximum(patch, top, out=patch)

    z, x = np.nonzero(crown)
    if z.min() < 1 or z.max() >= ground.shape[0]-1 or x.min() < 1 or x.max() >= ground.shape[1]-1:
        raise ValueError('灵岳墙线过于靠近地形边缘')
    while True:
        high = np.maximum.reduce([crown[z+dz, x+dx] for dz, dx in product((-1, 0, 1), repeat=2)])
        raised = high-1 > crown[z, x]
        if not raised.any():
            return crown
        crown[z[raised], x[raised]] = high[raised]-1


def column(world, x, z, top):
    """深板岩基脚沿山脚收放，给凝灰岩砖墙身和磨制压顶各留至少一层。"""
    ground = int(world.ground[z, x])
    low = int(world.ground[z-1:z+2, x-1:x+2].min())
    footing = min(top-2, max(ground+2, low+3))
    world.blocks[low+1:footing+1, z, x] = world.code(FOOT)
    world.blocks[footing+1:top, z, x] = world.code(gate.BASE)
    world.set(x, top, z, gate.TRIM)


def outer_edge(crown, inside, entrance):
    """从门心沿城外一侧逐格走一圈，拐角按实际经过的两条边计长。"""
    mask = crown > 0
    outside = Image.fromarray((~(inside | mask)).astype('uint8'))
    rim = mask & np.asarray(outside.filter(ImageFilter.MaxFilter(3)), bool)
    pending = set(zip(*np.nonzero(rim)))
    cx, _, cz = entrance
    first = min(pending, key=lambda p: (abs(p[0]-cz)+abs(p[1]-cx), p))
    z, x = first
    while pending:
        pending.remove((z, x))
        yield x, z
        for pos in ((z, x-1), (z, x+1), (z-1, x), (z+1, x)):
            if pos in pending:
                z, x = pos
                break
        else:
            if pending or abs(z-first[0])+abs(x-first[1]) != 1:
                raise ValueError(f'灵岳墙外沿在 {(x, z)} 处断开')


def build(world, crown, inside, entrance, towers, tower_radius):
    for z, x in zip(*np.nonzero(crown)):
        column(world, x, z, int(crown[z, x]))
    cx, _, cz = entrance
    reserved = np.zeros_like(inside)
    reserved[cz+gate.BACK:cz+gate.FRONT+1, cx-gate.WING:cx+gate.WING+1] = True
    for x, z in towers:
        reserved[z-tower_radius:z+tower_radius+1, x-tower_radius:x+tower_radius+1] = True

    # 两格一垛，垛间空两格。变坡处移到下一个同高的格对，避开门台和角楼。
    next_pair = 0
    for i, ((x, z), (u, v)) in enumerate(pairwise(outer_edge(crown, inside, entrance))):
        if i < next_pair or reserved[z, x] or reserved[v, u] or crown[z, x] != crown[v, u]:
            continue
        y = int(crown[z, x])+1
        world.set(x, y, z, gate.BRICK)
        world.set(u, y, v, gate.BRICK)
        next_pair = i+4
