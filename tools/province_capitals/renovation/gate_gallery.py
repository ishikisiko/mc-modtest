"""谷口南关低翼墙与木廊的作者尺寸。局部原点在门台路面，正 Z 朝城外。"""
from itertools import product

AIR = 'minecraft:air'
STONE = 'minecraft:stone_bricks'
STONE_FACES = {'yuanxian:manor_donghuang_stone', 'yuanxian:manor_town_grey_ashlar'}
CHESTNUT = 'yuanxian:manor_town_chestnut_frame'
SIGN = (0, 13, 6)
SIGN_BACK = (0, 13, 5)
GATE_WIDTH = 20  # 门台施工件最大横向偏移。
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
ROOF_RISE = (0, 1, 2, 3, 5, 6)  # 从檐口向内抬高的半格数，木廊和角亭共用。


def block(name, **properties):
    state = 'minecraft:' + name
    if properties:
        state += '[' + ','.join(f'{k}={v}' for k, v in sorted(properties.items())) + ']'
    return state


def slab(name, half='bottom'):
    return block(name + '_slab', type=half, waterlogged='false')


def stairs(name, facing, half='bottom'):
    return block(name + '_stairs', facing=facing, half=half, shape='straight', waterlogged='false')


def hip_gable(put, center, radius, depth, beam, *, snow=False):
    """望楼和矮廊用同一副歇山顶。两山只起一级斜坡，正背两坡逐级收到石砖脊。"""
    surface = 'polished_diorite' if snow else 'deepslate_tile'
    ridge = 'deepslate_tile' if snow else 'stone_brick'
    timber = 'stripped_spruce_log' if snow else 'stripped_dark_oak_log'
    for dx, z in product(range(-radius, radius+1), range(-depth, depth+1)):
        x = center+dx
        end, edge = radius-abs(dx), depth-abs(z)
        if min(end, edge) == 0:
            put(x, beam, z, slab('deepslate_tile', 'top' if end+edge <= 1 else 'bottom'))
            continue

        if edge == 1 or end == 1:
            put(x, beam, z, block('deepslate_tiles'))
            if end == edge:
                put(x, beam+1, z, slab('deepslate_tile'))
            elif edge == 1:
                put(x, beam+1, z, stairs('deepslate_tile', 'north' if z > 0 else 'south'))
            else:
                put(x, beam+1, z, stairs('deepslate_tile', 'west' if dx > 0 else 'east'))
            continue

        # 山面收在端柱上方；脊底补足一整格，避免两坡的楼梯高过脊瓦。
        y = beam+edge
        if end == 2 or edge == 2:
            put(x, beam, z, block(timber, axis='x' if edge == 2 else 'z'))
        if end == 2:
            for level in range(beam+1, y-1):
                put(x, level, z, block('deepslate_tiles'))
        put(x, y-1, z, block('deepslate_tiles'))
        if z == 0:
            put(x, y, z, block('deepslate_tiles' if snow else 'stone_bricks') if end == 2 else slab(ridge))
        elif end == edge == 2 and depth == 4:
            put(x, y, z, slab(surface))
        else:
            put(x, y, z, stairs(surface, 'north' if z > 0 else 'south'))


def stone_test(original):
    """保持每一格的轮廓，仅将门身石面、亮色石带换作同一种石砖。"""
    return {p: STONE if state in STONE_FACES else state for p, state in original.items()}


def fence_state(direction, wood='spruce'):
    along_x = direction == 'x'
    return block(wood+'_fence', east='true' if along_x else 'false',
                 north='false' if along_x else 'true', south='false' if along_x else 'true',
                 west='true' if along_x else 'false', waterlogged='false')


def slate_roof(x, z, xe, ze, base, *, raised_ridge=False):
    """给出当前板岩瓦列的出檐、坡面及内侧垫砖。"""
    tier = min(xe, ze)
    rise = ROOF_RISE[tier]
    y = base + rise // 2
    if tier >= 3:
        yield y - 1, block('deepslate_tiles')
    if tier == 4 and xe != ze:
        facing = ('east' if x < 0 else 'west') if xe < ze else ('south' if z < 0 else 'north')
        yield y, block('deepslate_tile_stairs', facing=facing, half='bottom', shape='straight', waterlogged='false')
    else:
        top = rise % 2 or xe + ze <= 1 or (tier == 5 and raised_ridge)
        yield y, block('deepslate_tile_slab', type='top' if top else 'bottom', waterlogged='false')


def gallery_test(masonry):
    """降低两翼，在原石券上置一层通透的木廊。门扇、门槽和道路不在编辑范围内。"""
    cells = masonry.copy()
    for (x, y, z), state in masonry.items():
        if y < 1 or (x, y, z) in (SIGN, SIGN_BACK) or state not in REPLACEABLE:
            continue
        wing_top = 10 if abs(x) <= 12 else 8 if abs(x) <= 16 else 6
        if state in APPLIQUES or y >= DECK or (abs(x) >= 9 and (y > wing_top or (z > 4 and y > 3))):
            cells.pop((x, y, z))
        elif z >= FRONT - 1 and state == CHESTNUT:
            if y == DECK - 1:  # 关匾下沿接到石券，匾背原位保留。
                cells[x, y, z] = STONE
            else:
                cells.pop((x, y, z))

    def put(x, y, z, state):
        p = (x, y, z)
        if p in (SIGN, SIGN_BACK) or any(k not in allowed for k, allowed in zip(p, SCOPE)):
            raise ValueError(f'木廊超出施工范围：{p}')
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
    for x, z in product(range(-roof_span, roof_span + 1), range(BACK, FRONT + 1)):
        xe, ze = roof_span - abs(x), min(z - BACK, FRONT - z)
        for y, state in slate_roof(x, z, xe, ze, BEAM + 1, raised_ridge=z == 0):
            put(x, y, z, state)
    return cells


def check_samples(original, masonry, gallery):
    if original.keys() != masonry.keys() or not any(original[p] != masonry[p] for p in original):
        raise ValueError('换材版未保持原门台的逐格轮廓')
    if any(original[p] != state and (original[p] not in STONE_FACES or state != STONE)
           for p, state in masonry.items()):
        raise ValueError('换材版改动了石面以外的方块')
    if any(sample.get(p) != original.get(p) for sample in (masonry, gallery) for p in (SIGN, SIGN_BACK)):
        raise ValueError('木廊改造覆盖了关匾或匾背')
    if any(any(k not in allowed for k, allowed in zip(p, SCOPE)) for p in original.keys() | gallery.keys()):
        raise ValueError('找到了门体施工范围以外的写入')
    for x, z in product(range(POSTS[0], POSTS[-1] + 1), range(PORCH_RANGE[0], PORCH_RANGE[1] + 1)):
        if gallery.get((x, DECK - 1, z)) != STONE or gallery.get((x, DECK, z)) != block('spruce_planks'):
            raise ValueError(f'木廊地板没有完整石台承托：{x}, {z}')
    for x, z in product(POSTS, PORCH_RANGE):
        if any(gallery.get((x, y, z)) != block('stripped_spruce_log', axis='y') for y in range(DECK + 1, BEAM)):
            raise ValueError(f'木廊的柱子不连续：{x}, {z}')
    for x, z in product(range(POSTS[0] + 1, POSTS[-1]), PORCH_RANGE):
        if x not in POSTS and (gallery.get((x, DECK + 1, z)) != fence_state('x') or (x, DECK + 2, z) in gallery):
            raise ValueError(f'木廊的栏杆断开或上方不透空：{x}, {z}')


def apply(world, point, label, backing, mechanism, passage, plane):
    """从已完成的门台取格，保住原通道、门槽、绞盘和匾额。"""
    if tuple(point(*SIGN)) != label or point(*SIGN_BACK) != backing or label not in world.entities:
        raise ValueError('谷口南关的关匾已偏离木廊设计位置')
    original = {}
    for p in product(*SCOPE):
        x, y, z = point(*p)
        if not (0 <= x < world.w and 0 <= y < world.h and 0 <= z < world.d):
            raise ValueError(f'谷口南关木廊范围超出城市：{p}')
        code = world.blocks[y, z, x]
        if code:
            original[p] = world.states[code]
    masonry = stone_test(original)
    gallery = gallery_test(masonry)
    check_samples(original, masonry, gallery)

    protected = set(world.entities) | {tuple(backing), tuple(mechanism['controller'])}
    for x, y, z in passage['surface_columns']:
        protected.update((x, y + dy, z) for dy in range(-1, passage['height']))
    width, height = mechanism['span'], mechanism['height']
    protected.update(tuple(point(x, y, z)) for x, y, z in product(
        range(-width - 1, width + 2), range(height + 3), (plane - 1, plane)))
    delta = [(tuple(point(*p)), gallery.get(p, AIR)) for p in sorted(original.keys() | gallery.keys())
             if original.get(p, AIR) != gallery.get(p, AIR)]
    for pos, _ in delta:
        if pos in protected:
            raise ValueError(f'谷口南关木廊覆盖了既有通道、机关或匾额：{pos}')
    for pos, state in delta:
        world.set(*pos, state)
