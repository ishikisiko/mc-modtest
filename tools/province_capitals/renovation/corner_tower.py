"""东荒和灵岳共用七格台身、九格垛口台面和四柱角亭，各自沿用本城的石作和木料。"""
from itertools import product

from . import lingyue_gate, lingyue_wall
from .gate_gallery import STONE, ROOF_RISE, block, fence_state, slate_roof

BODY, RING, POSTS, ROOF = 3, 4, 2, 5
DECK_OFFSET = 2  # 台面比相邻墙帽高两格，保留试放标高关系。


def build(world, x, z, crown, inside, *, lingyue=False):
    wood = 'dark_oak' if lingyue else 'spruce'
    trim = 'polished_tuff' if lingyue else 'stone_brick'
    paving = lingyue_gate.TRIM if lingyue else STONE
    ground = world.ground[z-RING:z+RING+1, x-RING:x+RING+1]
    wall = crown[z-RING:z+RING+1, x-RING:x+RING+1]
    if not (ROOF <= x < world.w - ROOF and ROOF <= z < world.d - ROOF):
        raise ValueError(f'角亭的屋檐超出城市：{x}, {z}')
    deck = max(int(wall.max()), int(ground.max())) + DECK_OFFSET
    beam = deck + 4
    if beam + 1 + max(ROOF_RISE) // 2 >= world.h:
        raise ValueError(f'角亭的攒尖顶超出城市高度：{x}, {z}')

    # 用封闭墙线判断内侧。比较檐下四边各有多少格落在城内，栏杆入口朝向城内的一边。
    inner_x, inner_z = max(((0, -1), (1, 0), (0, 1), (-1, 0)), key=lambda vec: sum(
        inside[z + vec[1]*ROOF + vec[0]*i, x + vec[0]*ROOF - vec[1]*i] for i in range(-BODY, BODY + 1)))

    def put(dx, y, dz, state):
        world.set(x + dx, y, z + dz, state)

    brick = world.code(STONE)
    for dx, dz in product(range(-BODY, BODY + 1), repeat=2):
        u, v = x + dx, z + dz
        if lingyue:
            lingyue_wall.column(world, u, v, deck)
        else:
            world.blocks[int(world.ground[v, u])+1:deck, v, u] = brick
    for dx, dz in product(range(-RING, RING + 1), repeat=2):
        extent = max(abs(dx), abs(dz))
        if extent == RING:
            if abs(dx) == abs(dz):
                state = block(trim + '_slab', type='top', waterlogged='false')
            else:
                facing = ('west' if dx > 0 else 'east') if abs(dx) == RING else ('north' if dz > 0 else 'south')
                state = block(trim + '_stairs', facing=facing, half='top', shape='straight', waterlogged='false')
            put(dx, deck - 1, dz, state)
            if dx % 2 == dz % 2 == 0:
                put(dx, deck + 1, dz, STONE)
        put(dx, deck, dz, block('spruce_planks') if extent <= POSTS else paving)
    for dx, dz in product(range(-POSTS, POSTS + 1), repeat=2):
        if max(abs(dx), abs(dz)) != POSTS:
            continue
        along_x = abs(dz) == POSTS
        put(dx, beam, dz, block('stripped_' + wood + '_log', axis='x' if along_x else 'z'))
        if abs(dx) == abs(dz) == POSTS:
            for y in range(deck + 1, beam):
                put(dx, y, dz, block('stripped_' + wood + '_log', axis='y'))
        elif (dx, dz) != (inner_x * POSTS, inner_z * POSTS):
            put(dx, deck + 1, dz, fence_state('x' if along_x else 'z', wood))
    for dx, dz in product(range(-ROOF, ROOF + 1), repeat=2):
        for y, state in slate_roof(dx, dz, ROOF - abs(dx), ROOF - abs(dz), beam + 1):
            put(dx, y, dz, state)
    for side in (-1, 1):
        dx = (-inner_x + inner_z * side) * RING
        dz = (-inner_z - inner_x * side) * RING
        if lingyue:
            put(dx, beam + 1, dz, lingyue_gate.TILE)
        put(dx, beam, dz, block('lantern', hanging='true', waterlogged='false'))
