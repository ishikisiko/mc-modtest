"""灵岳石阶南关。以门台路面为原点，正 Z 朝来路，内侧的绞盘、门扇和门槽沿用共用城防。"""
from itertools import product

from .gate_gallery import AIR, block, fence_state, hip_gable, slab, stairs
from .terrain import FRAME, STONE

BRICK = block('stone_bricks')
BASE = block('tuff_bricks')
TRIM = block('polished_tuff')
PLASTER = 'yuanxian:manor_town_warm_plaster'
POST = block('stripped_dark_oak_log', axis='y')
FLOOR = block('spruce_planks')
TILE = block('deepslate_tiles')
BACK, FRONT = -5, 5
WING, BELT, DECK = 18, 6, 12
STEP = stairs('stone_brick', 'north')


def watchtower(put, side):
    """柱廊内退一格砌粉墙，三格高的窗上端装竖起的木扇。两楼从内侧通往矮廊。"""
    center, beam = side*11, DECK+6
    for dx, z in product(range(-4, 5), range(-3, 4)):
        put(center+dx, DECK, z, FLOOR)
    for dx, z in product(range(-4, 5), (-3, 3)):
        x = center+dx
        if dx in (-4, 0, 4):
            put(x, DECK+1, z, TRIM)
            for y in range(DECK+2, beam):
                put(x, y, z, POST)
        else:
            put(x, DECK+1, z, fence_state('x', 'dark_oak'))
            if abs(dx) == 2:
                bracket = slab('dark_oak', 'top')
            else:
                bracket = stairs('dark_oak', 'west' if dx in (-3, 1) else 'east', 'top')
            put(x, beam-1, z, bracket)
    for dx, z in product((-4, 4), range(-2, 3)):
        if dx != -side*4 or z != 0:
            put(center+dx, DECK+1, z, fence_state('z', 'dark_oak'))
        put(center+dx, beam-1, z, slab('dark_oak', 'top'))

    for dx, z in product(range(-3, 4), range(-2, 3)):
        if abs(z) != 2 and abs(dx) != 3:
            continue
        for y in range(DECK+1, beam):
            material = FLOOR if y == DECK+1 else PLASTER
            put(center+dx, y, z, POST if dx == 0 else material)
    for dx, z in product((-2, 2), (-2, 2)):
        for y in (DECK+2, DECK+3):
            put(center+dx, y, z, AIR)
        shutter = block('spruce_trapdoor', facing='north' if z > 0 else 'south',
                        half='bottom', open='true', powered='false', waterlogged='false')
        put(center+dx, DECK+4, z, shutter)
    for y in (DECK+2, DECK+3):
        put(center+side*3, y, 0, AIR)
        put(center-side*3, y, 0, AIR)
    put(center-side*3, DECK+1, 0, AIR)
    hip_gable(put, center, 6, 4, beam)


def gallery(put):
    beam = DECK+4
    for x, z in product(range(-4, 5), (-2, 2)):
        if abs(x) == 4:
            for y in range(DECK+1, beam):
                put(x, y, z, POST)
        else:
            put(x, DECK+1, z, fence_state('x', 'dark_oak'))
            put(x, beam-1, z, slab('dark_oak', 'top'))
    hip_gable(put, 0, 5, 3, beam)


def approach(world, cx, floor, cz):
    """沿用道路的实测标高。整格落差改成向城内上行的石阶，路肩砌到相邻地面。"""
    for z in range(cz+FRONT, world.d):
        top = int(world.ground[z, cx])
        drop = z+1 < world.d and world.ground[z+1, cx] == top-1
        for x in range(cx-2, cx+3):
            world.set(x, top, z, STEP if drop else STONE)
            world.set(x, top-1, z, BRICK)
        for side in (-1, 1):
            # 最初几级铺满门洞宽度，向外收至一道压顶石。
            landing = z <= cz+11
            for offset in range(3, 7 if landing else 4):
                x = cx+side*offset
                shoulder = int(world.ground[z, x])
                cap = floor if landing else max(top, shoulder)
                for y in range(min(top, shoulder)-2, cap):
                    world.set(x, y, z, BASE)
                world.set(x, cap, z, STONE)


def build(world, point, gate):
    if gate['span'] != 9 or gate['facing'] != 'south' or gate['door'] != point(0, 1, BACK):
        raise ValueError('石阶南关的门槽位置或跨度与门楼不符')

    def put(x, y, z, state):
        world.set(*point(x, y, z), state)

    cx, floor, cz = point(0, 0, 0)
    # 后沿中央九列留给整幅活动门扇。石券从下一排开始，门洞向上逐格收窄。
    for x, z in product(range(-WING, WING+1), range(BACK, FRONT+1)):
        edge = abs(x)
        if edge <= 4:
            arch = gate['height']+1
            if z != BACK:
                arch -= max(0, edge-1)
            put(x, arch, z, TRIM if z in (BACK, FRONT) else BRICK)
            for y in range(arch+1, DECK):
                put(x, y, z, BRICK)
        else:
            ground = int(world.ground[cz+z, cx+x])
            for y in range(min(ground-floor-2, 1), DECK):
                if z == FRONT and edge == 5 and y <= BELT:
                    material = TRIM
                else:
                    material = BASE if y <= 3 else BRICK
                put(x, y, z, material)
        put(x, DECK, z, TRIM)

    for x in range(-WING, WING+1):
        edge = abs(x)
        if edge >= 7:
            ground = int(world.ground[cz+FRONT+1, cx+x])
            for y in range(ground-floor-2, BELT if edge >= 8 else 1):
                put(x, y, FRONT+1, BASE)
            if edge >= 8:
                put(x, BELT, FRONT+1, TRIM)
        if edge in (10, 15):
            for y in (8, 9):
                put(x, y, FRONT, block('polished_blackstone'))
            put(x, 10, FRONT+1, slab('stone_brick'))

        put(x, DECK-1, FRONT+1, stairs('polished_tuff', 'north', 'top'))
        for z in (BACK, FRONT):
            if z == FRONT and edge <= 5:
                for y in range(DECK, DECK+3):
                    put(x, y, z, FRAME)
            else:
                put(x, DECK+1, z, TRIM)
                if edge % 2 == 0:
                    put(x, DECK+2, z, slab('polished_tuff'))

    for side in (-1, 1):
        facing = 'west' if side > 0 else 'east'
        for z in range(FRONT-1, FRONT+1):
            put(side*WING, BELT, z, TRIM)
        for z in range(BACK+1, FRONT+1):
            put(side*(WING+1), DECK-1, z, stairs('polished_tuff', facing, 'top'))
            put(side*WING, DECK+1, z, TRIM)
            if z % 2 == 0:
                put(side*WING, DECK+2, z, slab('polished_tuff'))
        put(side*(WING+1), DECK-1, FRONT+1, slab('polished_tuff', 'top'))
        watchtower(put, side)
    gallery(put)
    approach(world, cx, floor, cz)
