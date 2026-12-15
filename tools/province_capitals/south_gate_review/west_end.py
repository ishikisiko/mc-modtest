"""谷口南关西端试放：崖脚角台、低水洞和贴坡登崖的城墙。

正式稿的墙顶从崖顶按每格降一格摊下来，到崖脚仍高出地面十五格以上，河口处整片
铺着含水铁栏。本稿把角台以西的墙顶改为「附近地面 +5，平地不低于门东普通墙」，
水洞只开到水面以上一格，角台用与城门相同的原版石砖，台上起一座小角亭。
坐标除注明外均为切片局部坐标，体素按 [x, y, z] 索引。
"""
from itertools import product

import numpy as np
from PIL import Image, ImageDraw

from province_capitals.renovation.terrain import FRAME, PAVE, STONE
from . import design

AIR = design.AIR
BRICK = design.STONE  # minecraft:stone_bricks，与门台试放同一种石砖
WATER = 'minecraft:water[level=0]'
TOWER = (64, 430)  # 正式角台中心，城市绝对坐标
OLD_TOWER = (60, 426, 67, 433)  # 正式角台连同平板挑檐的 X/Z 范围（含两端）
WALL_EAST = 67  # 此列（绝对 X）及以西的墙按新墙顶重砌；东侧普通墙不动
WALL_TOP = 17  # 平地墙顶，与门东普通墙同高
BODY, DECK_RING, POSTS, ROOF = 3, 4, 2, 5  # 台身、台顶、角亭柱网和屋面的半宽
DECK = 19  # 台顶铺面所在格，人站在其上一格
BEAM = DECK + 4
ROOF_RISE = (0, 1, 2, 3, 5, 6)  # 由檐口往里逐圈抬高的半格数，与门楼木廊相同
GATE_SIDE = (0, -POSTS)  # 角亭朝城内一面的栏杆缺口


def bars(waterlogged):
    return design.block('iron_bars', east='true', north='true', south='true', west='true',
                        waterlogged='true' if waterlogged else 'false')


def wall_centers(points):
    """与正式城防相同的墙心逐格走线。"""
    center = []
    for (x, z), (X, Z) in zip(points, points[1:]):
        n = max(abs(X - x), abs(Z - z))
        for j in range(n):
            k = (round(x + (X - x) * j / n), round(z + (Z - z) * j / n))
            if not center or k != center[-1]:
                center.append(k)
    return center


def crown_heights(heights, centers, origin):
    """墙心取 3×3 范围内最高地面 +5，平地不低于普通墙顶；墙宽内取两格内墙心的最高值。"""
    x0, z0 = origin
    w, d = heights.shape
    tops = np.zeros((w, d), int)
    exact = {}
    for x, z in centers:
        lx, lz = x - x0, z - z0
        if x > WALL_EAST or not (0 <= lx < w and 0 <= lz < d):
            continue
        ground = int(heights[max(0, lx-1):lx+2, max(0, lz-1):lz+2].max())
        exact[lx, lz] = max(WALL_TOP, ground + 5)
        patch = tops[max(0, lx-2):lx+3, max(0, lz-2):lz+3]
        np.maximum(patch, exact[lx, lz], out=patch)
    for p, y in exact.items():
        tops[p] = y
    return tops, set(exact)


def wall_mask(shape, origin, points):
    x0, z0 = origin
    w, _, d = shape
    local = [(x - x0, z - z0) for x, z in points]
    line = Image.new('1', (w, d))
    ImageDraw.Draw(line).line(local, fill=1, width=3, joint='curve')
    inside = Image.new('1', (w, d))
    ImageDraw.Draw(inside).polygon(local, fill=1)
    mask = np.array(line, bool).T.copy()
    mask[max(0, WALL_EAST + 1 - x0):] = False
    return mask, np.array(inside, bool).T


def rebuild(volume, ids, origin, heights, points, wall):
    """返回改好的体素和改动格数。只拆正式墙料、墙帽、垛口、旧角台和水洞铁栏。"""
    x0, z0 = origin
    out = volume.copy()
    w, h, d = out.shape

    def code(state):
        return ids.setdefault(state, len(ids))

    mask, inside = wall_mask(out.shape, origin, points)
    region = mask.copy()
    a, b, A, B = OLD_TOWER
    region[a-x0:A-x0+1, b-z0:B-z0+1] = True
    old_bars = [i for s, i in ids.items() if s.startswith('minecraft:iron_bars[')]
    architecture = [ids[s] for s in (wall, PAVE, STONE, FRAME) if s in ids] + old_bars
    levels = np.arange(h)[None, :, None]
    hit = np.isin(out, architecture) & region[:, None, :]
    barred = np.isin(out, old_bars) & region[:, None, :]
    if not barred.any():
        raise ValueError('切片里找不到正式水洞铁栏，请按新切片核对西端范围')
    # 水面取铁栏周围四格内最高的静水格。
    xs, zs = np.nonzero(barred.any(axis=1))
    around = out[max(0, xs.min()-4):xs.max()+5, :, max(0, zs.min()-4):zs.max()+5]
    water = np.nonzero((around == ids.get(WATER, -1)).any(axis=(0, 2)))[0]
    if not water.size:
        raise ValueError('水洞附近没有水面')
    surface = int(water.max())
    river = barred.any(axis=1) & mask
    out[hit] = 0
    out[barred & (levels <= surface)] = code(WATER)

    tops, centers = crown_heights(heights, wall_centers(points), origin)
    body, pave, cap = code(wall), code(PAVE), code(STONE)
    for lx, lz in zip(*np.nonzero(mask)):
        ground = int(heights[lx, lz])
        top = max(int(tops[lx, lz]), ground + 2)
        if not tops[lx, lz]:
            raise ValueError(f'墙线上有一格离墙心太远：{lx+x0}, {lz+z0}')
        start = ground + 1
        if river[lx, lz]:
            for y in range(start, surface + 2):
                out[lx, y, lz] = code(bars(y <= surface))
            start = surface + 2
        out[lx, start:top, lz] = body
        out[lx, top, lz] = pave
        x, z = lx + x0, lz + z0
        if (lx, lz) not in centers and not inside[lx, lz] and (x + z) % 4 < 2:
            out[lx, top + 1, lz] = cap
    build_tower(out, code, origin, heights)
    return out, int((out != volume).sum())


def build_tower(out, code, origin, heights):
    """七格石砖台身，挑出一圈的台顶，垛口内起四柱攒尖角亭。"""
    tx, tz = TOWER[0] - origin[0], TOWER[1] - origin[1]

    def put(dx, y, dz, state):
        out[tx + dx, y, tz + dz] = code(state)

    brick = code(BRICK)
    for dx, dz in product(range(-BODY, BODY + 1), repeat=2):
        out[tx + dx, int(heights[tx + dx, tz + dz]) + 1:DECK, tz + dz] = brick
    ring = [(dx, dz) for dx, dz in product(range(-DECK_RING, DECK_RING + 1), repeat=2)
            if max(abs(dx), abs(dz)) == DECK_RING]
    for dx, dz in ring:
        # 台顶下一圈倒置台阶挑出，角上用上半砖收口。
        if abs(dx) == abs(dz):
            put(dx, DECK - 1, dz, design.block('stone_brick_slab', type='top', waterlogged='false'))
        else:
            facing = ('west' if dx > 0 else 'east') if abs(dx) == DECK_RING else ('north' if dz > 0 else 'south')
            put(dx, DECK - 1, dz, design.block('stone_brick_stairs', facing=facing, half='top',
                                               shape='straight', waterlogged='false'))
        if dx % 2 == 0 and dz % 2 == 0:
            put(dx, DECK + 1, dz, BRICK)
    for dx, dz in product(range(-DECK_RING, DECK_RING + 1), repeat=2):
        inner = max(abs(dx), abs(dz)) <= POSTS
        put(dx, DECK, dz, design.block('spruce_planks') if inner else BRICK)
    for dx, dz in product(range(-POSTS, POSTS + 1), repeat=2):
        edge = max(abs(dx), abs(dz)) == POSTS
        if not edge:
            continue
        if abs(dx) == abs(dz) == POSTS:
            for y in range(DECK + 1, BEAM):
                put(dx, y, dz, design.block('stripped_spruce_log', axis='y'))
            put(dx, BEAM, dz, design.block('stripped_spruce_log', axis='x'))
            continue
        along_x = abs(dz) == POSTS
        put(dx, BEAM, dz, design.block('stripped_spruce_log', axis='x' if along_x else 'z'))
        if (dx, dz) != GATE_SIDE:
            put(dx, DECK + 1, dz, design.fence_state('x' if along_x else 'z'))
    base = BEAM + 1
    for dx, dz in product(range(-ROOF, ROOF + 1), repeat=2):
        xe, ze = ROOF - abs(dx), ROOF - abs(dz)
        tier = min(xe, ze)
        rise = ROOF_RISE[tier]
        y = base + rise // 2
        if tier >= 3:
            put(dx, y - 1, dz, design.block('deepslate_tiles'))
        if tier == 4 and xe != ze:
            facing = ('east' if dx < 0 else 'west') if xe < ze else ('south' if dz < 0 else 'north')
            state = design.block('deepslate_tile_stairs', facing=facing, half='bottom',
                                 shape='straight', waterlogged='false')
        else:
            top = rise % 2 or xe + ze <= 1
            state = design.block('deepslate_tile_slab', type='top' if top else 'bottom', waterlogged='false')
        put(dx, y, dz, state)
    for dx in (-DECK_RING, DECK_RING):
        put(dx, base - 1, DECK_RING, design.block('lantern', hanging='true', waterlogged='false'))
