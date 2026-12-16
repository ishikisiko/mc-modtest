"""长谷北关的双亭和朔仓南关的雪楼。局部正 Z 朝城外，Y 从门槛起算。"""
from itertools import product

from province_capitals.central.game_models import rotate_state
from .gate_gallery import AIR, block, fence_state, hip_gable, slab, stairs
from .terrain import FRAME

DECK = 12
LAMP = block('lantern', hanging='true', waterlogged='false')
POST = block('stripped_spruce_log', axis='y')
FLOOR = block('spruce_planks')
PLINTH = block('deepslate_bricks')


def lookout(put, center, deck, *, snow=False):
    """北关两侧朝中间开口。北原的独立角楼两面留门，廊下可横穿。"""
    a, b = (4, 3) if snow else (3, 2)
    beam = deck+5
    for dx, z in product(range(-a, a+1), range(-b, b+1)):
        x = center+dx
        put(x, deck, z, FLOOR)
        if abs(z) != b and abs(dx) != a:
            continue
        axis = 'x' if abs(z) == b else 'z'
        put(x, beam-1, z, block('stripped_spruce_log', axis=axis))
        if abs(dx) == a and abs(z) == b:
            for y in range(deck+1, beam-1):
                put(x, y, z, POST)
        elif z or dx*center > 0:
            put(x, deck+1, z, fence_state(axis))
    for side in (-1, 1):
        put(center+side*(a-1), beam-2, b, LAMP)
        for z in (-b, b):
            put(center+side*a, beam-1, z+(-1 if z < 0 else 1),
                stairs('spruce', 'south' if z < 0 else 'north', 'top'))
    hip_gable(put, center, a+2, b+2, beam, snow=snow)


def snow_hall(put):
    """朔仓楼的窗和灰泥墙退到外柱后，山面两侧开门接巡道。"""
    beam = DECK+6
    for x, z in product(range(-8, 9), range(-3, 4)):
        put(x, DECK, z, FLOOR)
        if abs(x) != 8 and abs(z) != 3:
            continue
        post = abs(z) == 3 and x % 4 == 0
        for y in range(DECK+1, beam):
            if post:
                state = POST
            elif abs(x) == 8 and z == 0 and y <= DECK+3:
                state = AIR
            elif y in (DECK+1, beam-1):
                state = FLOOR
            elif abs(z) == 3 and y < beam-2 and x % 4 == 2:
                state = fence_state('x')
            else:
                state = 'yuanxian:manor_town_warm_plaster'
            put(x, y, z, state)
    for z in (-4, 4):
        for x in range(-8, 9):
            if x % 4 == 0:
                for y in range(DECK+1, beam-1):
                    put(x, y, z, POST)
                put(x, beam-1, z, block('stripped_spruce_log', axis='z'))
            else:
                put(x, DECK+1, z, fence_state('x'))
                put(x, beam-1, z, slab('spruce', 'top'))
        for x in (-6, 6):
            put(x, beam-1, z, block('stripped_spruce_log', axis='x'))
            put(x, beam-2, z, LAMP)
    hip_gable(put, 0, 11, 5, beam, snow=True)


def north_steps(world, cx, end):
    """谷口到北边界只隔六格。按门街原有标高铺台阶，路肩一直砌到河岸。"""
    for z in range(end+1):
        y = int(world.ground[z, cx])
        drop = z and world.ground[z-1, cx] == y-1
        for x in range(cx-2, cx+3):
            world.set(x, y, z, stairs('stone_brick', 'south') if drop else block('polished_andesite'))
            world.set(x, y-1, z, block('stone_bricks'))
        for x in (cx-3, cx+3):
            for level in range(min(int(world.ground[z, x])-1, y-2), y):
                world.set(x, level, z, PLINTH)
            world.set(x, y, z, block('polished_andesite'))


def build(world, point, gate, materials, plane, facing):
    snow = gate['id'] == 'beiyuan'
    turn = 2 if facing == 'north' else 0
    half, front = gate['span']//2, gate['depth']//2
    # 北关东侧紧邻水洞，最外一列石墩让给铁栏。门槽的九层活动面由共用城防写入。
    wing = gate['width']//2 - (0 if snow else 1)
    stone, cap = materials['stone'], materials['cut']
    cx, floor, _ = point(0, 0, 0)

    def put(x, y, z, state):
        world.set(*point(x, y, z), rotate_state(state, turn))

    for x, z in product(range(-wing, wing+1), range(plane, front+1)):
        edge = abs(x)
        if edge <= half:
            arch = 10 if z == plane else 10-max(0, edge-1)
            for y in range(arch, DECK):
                put(x, y, z, cap if y == arch and z in (plane, front) else stone)
        else:
            u, _, v = point(x, 0, z)
            bottom = min(1, int(world.ground[v, u])-floor-1)
            for y in range(bottom, DECK):
                if z == front and edge == half+1:
                    state = cap
                elif z == plane and edge in (half+1, gate['span']+1):
                    state = cap
                else:
                    state = PLINTH if y <= bottom+3 else stone
                put(x, y, z, state)
        put(x, DECK, z, cap)

    for x in range(-wing, wing+1):
        edge = abs(x)
        if edge in (wing-3, wing-7):
            for y in (6, 7):
                put(x, y, front, AIR)
                put(x, y, front-1, block('polished_blackstone'))
            put(x, 8, front+1, slab('stone_brick'))
        if edge >= wing-1:
            u, _, v = point(x, 0, front+1)
            bottom = int(world.ground[v, u])-floor-1
            for y in range(bottom, 10):
                put(x, y, front+1, PLINTH if y <= bottom+3 else stone)
            put(x, 10, front+1, cap)
        put(x, DECK-1, front+1, stairs('polished_andesite', 'north', 'top'))
        for z in (plane, front):
            if z == front and edge <= 5:
                for y in range(DECK, DECK+3):
                    put(x, y, z, FRAME)
            else:
                put(x, DECK+1, z, stone)
                if edge % 3 != 1:
                    put(x, DECK+2, z, slab('polished_andesite'))

    if snow:
        snow_hall(put)
    else:
        for center in (-9, 9):
            lookout(put, center, DECK)
        north_steps(world, cx, point(0, 0, front+1)[2])
