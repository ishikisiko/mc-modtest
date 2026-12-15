"""谷口南关两版试放。局部原点在门台中心的路面，正 Z 朝城外。"""
from itertools import product

AIR = 'minecraft:air'
STONE = 'minecraft:stone_bricks'
STONE_FACES = {'yuanxian:manor_donghuang_stone', 'yuanxian:manor_town_grey_ashlar'}
CHESTNUT = 'yuanxian:manor_town_chestnut_frame'
SIGN = (0, 13, 6)
SIGN_BACK = (0, 13, 5)
GATE_WIDTH = 20  # 门台施工件最大横向偏移；两侧正式城墙在此范围外保留原样。
FRONT = 6
BACK = -5  # z=-6 是门扇移动平面；其后留给门槽和绞盘。
SCOPE = (range(-GATE_WIDTH, GATE_WIDTH + 1), range(-4, 32), range(BACK, FRONT + 1))
APPLIQUES = {'yuanxian:manor_donghuang_cloth', 'yuanxian:manor_town_forged_iron'}
REPLACEABLE = STONE_FACES | APPLIQUES | {
    STONE, CHESTNUT, 'yuanxian:manor_donghuang_roof', 'yuanxian:manor_donghuang_stone_dark',
}
POSTS = (-8, -3, 3, 8)
PORCH_RANGE = (-4, 3)
DECK = 13
BEAM = 17


def block(name, **properties):
    state = 'minecraft:' + name
    if properties:
        state += '[' + ','.join(f'{k}={v}' for k, v in sorted(properties.items())) + ']'
    return state


def stone_test(original):
    """保持每一格的轮廓，仅将门身石面、亮色石带换作同一种石砖。"""
    return {p: STONE if state in STONE_FACES else state for p, state in original.items()}


def fence_state(direction):
    along_x = direction == 'x'
    return block('spruce_fence', east='true' if along_x else 'false',
                 north='false' if along_x else 'true', south='false' if along_x else 'true',
                 west='true' if along_x else 'false', waterlogged='false')


def gallery_test(masonry):
    """降低两翼，在原石券上置一层通透的木廊。门扇、门槽和道路不在编辑范围内。"""
    cells = masonry.copy()
    for (x, y, z), state in masonry.items():
        if y < 1 or (x, y, z) in (SIGN, SIGN_BACK) or state not in REPLACEABLE:
            continue
        wing_top = 10 if abs(x) <= 12 else 8 if abs(x) <= 16 else 6
        if (state in APPLIQUES or y >= DECK or (abs(x) >= 9 and (y > wing_top or (z > 4 and y > 3)))):
            cells.pop((x, y, z))
        elif z >= FRONT - 1 and state == CHESTNUT:
            if y == DECK - 1:  # 关匾下沿接到石券，匾背原位保留。
                cells[x, y, z] = STONE
            else:
                cells.pop((x, y, z))

    def put(x, y, z, state):
        p = (x, y, z)
        if p in (SIGN, SIGN_BACK) or any(k not in allowed for k, allowed in zip(p, SCOPE)):
            raise ValueError(f'木廊超出试放范围：{p}')
        if cells.get(p, AIR) not in REPLACEABLE | {AIR}:
            raise ValueError(f'木廊与既有非建筑格重合：{p} {cells[p]}')
        cells[p] = state

    front, back = PORCH_RANGE[1], PORCH_RANGE[0]
    for x, z in product(range(POSTS[0], POSTS[-1] + 1), range(back, front + 1)):
        put(x, DECK, z, block('spruce_planks'))
    for z in PORCH_RANGE:
        for x in range(POSTS[0] - 1, POSTS[-1] + 2):
            if x in POSTS:
                for y in range(DECK + 1, BEAM):
                    put(x, y, z, block('stripped_spruce_log', axis='y'))
            elif POSTS[0] < x < POSTS[-1]:
                put(x, DECK + 1, z, fence_state('x'))
            put(x, BEAM, z, block('stripped_spruce_log', axis='x'))
        if z == front:
            for x in (-6, 6):
                put(x, BEAM - 1, z, block('lantern', hanging='true', waterlogged='false'))
    for x in POSTS:
        for z in range(back + 1, front):
            put(x, BEAM, z, block('stripped_spruce_log', axis='z'))
            if x in (POSTS[0], POSTS[-1]):
                put(x, DECK + 1, z, fence_state('z'))

    # 半格檐口逐段起坡，内坡用楼梯收向正脊。檐角只抬半格。
    roof_span = 11
    half_rise = (0, 1, 2, 3, 5, 6)
    for x, z in product(range(-roof_span, roof_span + 1), range(BACK, FRONT + 1)):
        xe, ze = roof_span - abs(x), min(z - BACK, FRONT - z)
        tier = min(xe, ze)
        rise = half_rise[tier]
        y = BEAM + 1 + rise // 2
        if tier >= 3:
            put(x, y - 1, z, block('deepslate_tiles'))
        if tier == 4 and xe != ze:
            facing = ('east' if x < 0 else 'west') if xe < ze else ('south' if z < 0 else 'north')
            roof_state = block('deepslate_tile_stairs', facing=facing, half='bottom',
                               shape='straight', waterlogged='false')
        else:
            top = rise % 2 or xe + ze <= 1 or (tier == 5 and z == 0)
            roof_state = block('deepslate_tile_slab', type='top' if top else 'bottom', waterlogged='false')
        put(x, y, z, roof_state)
    return cells


def check_samples(original, masonry, gallery):
    if original.keys() != masonry.keys() or not any(original[p] != masonry[p] for p in original):
        raise ValueError('换材版未保持原门台的逐格轮廓')
    if any(original[p] != state and (original[p] not in STONE_FACES or state != STONE)
           for p, state in masonry.items()):
        raise ValueError('换材版改动了石面以外的方块')
    if any(sample.get(p) != original.get(p) for sample in (masonry, gallery) for p in (SIGN, SIGN_BACK)):
        raise ValueError('试放覆盖了关匾或匾背')
    if any(any(k not in allowed for k, allowed in zip(p, SCOPE)) for p in original.keys() | gallery.keys()):
        raise ValueError('找到了门体试放范围以外的写入')
    for x, z in product(range(POSTS[0], POSTS[-1] + 1), range(PORCH_RANGE[0], PORCH_RANGE[1] + 1)):
        if gallery.get((x, DECK - 1, z)) != STONE or gallery.get((x, DECK, z)) != block('spruce_planks'):
            raise ValueError(f'木廊地板没有完整石台承托：{x}, {z}')
    for x, z in product(POSTS, PORCH_RANGE):
        if any(gallery.get((x, y, z)) != block('stripped_spruce_log', axis='y') for y in range(DECK + 1, BEAM)):
            raise ValueError(f'木廊的柱子不连续：{x}, {z}')
    for x, z in product(range(POSTS[0] + 1, POSTS[-1]), PORCH_RANGE):
        if x not in POSTS and (gallery.get((x, DECK + 1, z)) != fence_state('x') or (x, DECK + 2, z) in gallery):
            raise ValueError(f'木廊的栏杆断开或上方不透空：{x}, {z}')
