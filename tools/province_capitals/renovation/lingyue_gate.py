"""灵岳石阶南关。以门台路面为原点，正 Z 朝来路，内侧的绞盘、门扇和门槽沿用共用城防。"""
from itertools import product

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from .gate_gallery import block
from .street_details import UNIT
from .terrain import FRAME, ROOT, STONE

FONT = ROOT / 'src/main/resources/assets/yuanxian/font/brush.ttf'
BRICK = block('stone_bricks')
BASE = block('tuff_bricks')
STEP = block('stone_brick_stairs', facing='north', half='bottom', shape='straight', waterlogged='false')
BEAM = block('stripped_spruce_log', axis='x')
POST = block('stripped_spruce_log', axis='y')
AIR = block('air')
FRONT = 5
DECK = 12


def gallery(put, center, radius, height, depth):
    """两座望楼与中间矮廊。檐口挑出柱外两格，四角和两端脊兽座抬半格。"""
    for z in (-depth+2, depth-2):
        for x in range(-radius+1, radius):
            put(center+x, height, z, BEAM)
            if abs(x) == radius-2 or (x == 0 and center):
                for y in range(DECK+1, height):
                    put(center+x, y, z, POST)
                for dx in (-1, 1):
                    put(center+x+dx, height-1, z, block('spruce_slab', type='top', waterlogged='false'))
                put(center+x, height, z+(1 if z > 0 else -1), FRAME)
    # 两排柱头用穿梁连接，沿脊、两侧瓦坡下各设一道檩木。
    for x in (2-radius, 0, radius-2):
        for z in range(3-depth, depth-2):
            put(center+x, height, z, block('stripped_spruce_log', axis='z'))
    for x, z in product(range(1-radius, radius), range(2-depth, depth-1)):
        put(center+x, height+1, z, BEAM)
        if depth == 4 and z == 0:
            put(center+x, height+2, z, BEAM)
    for x, z in product(range(-radius, radius+1), range(-depth, depth+1)):
        edge = radius-abs(x)
        rise = depth-abs(z) + int(edge+depth-abs(z) <= 1)
        y = height+1+rise//2
        put(center+x, y, z, block('dark_prismarine_slab', type='top' if rise % 2 else 'bottom', waterlogged='false'))
        if not z:
            put(center+x, y, z, block('dark_prismarine'))
            if not edge:
                put(center+x, y+1, z, block('dark_prismarine_slab', type='bottom', waterlogged='false'))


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
    if gate['span'] != 9 or gate['facing'] != 'south' or gate['door'] != point(0, 1, -5):
        raise ValueError('石阶南关的门槽位置或跨度与门楼不符')

    def put(x, y, z, state):
        world.set(*point(x, y, z), state)

    # 留住下部与山墙交接的原轮廓。只拆掉门台上的旧整格屋顶和正面凸出的旧饰面。
    for x, z in product(range(-19, 20), range(-4, 7)):
        for y in range(1, 22):
            u, v, b = point(x, y, z)
            if not world.blocks[v, b, u]:
                continue
            if y > DECK or z > FRONT:
                put(x, y, z, AIR)
            elif y <= 3:
                put(x, y, z, BASE)
            else:
                put(x, y, z, STONE if y == DECK else BRICK)

    # 浅色石券，从两旁的门柱逐级收向拱心。下方留足九格门宽。
    for x in range(-18, 19):
        edge = abs(x)
        for y in range(1, DECK+1):
            arch = 10-max(0, edge-1)
            if edge <= 4 and y < arch:
                material = AIR
            elif y == DECK or (edge <= 4 and y == arch) or (edge == 5 and y <= 6):
                material = STONE
            else:
                material = BASE if y <= 3 else BRICK
            put(x, y, FRONT, material)
        if edge > 5:
            put(x, DECK+1, FRONT, STONE)
            if edge % 3 != 1:
                put(x, DECK+2, FRONT, STONE)
        if edge >= 8:
            for y in range(1, 7):
                put(x, y, FRONT+1, STONE if y == 6 else BASE)
            if edge in (10, 15):
                for y in (8, 9):
                    put(x, y, FRONT, block('polished_blackstone'))
                put(x, 10, FRONT+1, block('stone_brick_slab', type='bottom', waterlogged='false'))
    for side in (-1, 1):
        gallery(put, side*11, 6, 17, 4)
    gallery(put, 0, 5, 15, 3)
    for x, y in product(range(-5, 6), range(12, 15)):
        put(x, y, FRONT, FRAME)
    cx, floor, cz = point(0, 0, 0)
    # 山脚左右不等高，两翼和门柱下沿逐列落到坡面，包住临空的土层。
    for side, offset, dz in product((-1, 1), range(7, 19), range(FRONT-1, FRONT+2)):
        x, z = cx+side*offset, cz+dz
        for y in range(int(world.ground[z, x])-2, floor+1):
            world.set(x, y, z, BASE)
    approach(world, cx, floor, cz)


def fittings(world, field, title):
    """街市网格共用的字面、边框和挑灯。所有尺寸按 1/64 格写入。"""
    gate, = world.city['city_gates']
    x, y, z = gate['door']
    origin = np.array([x*UNIT+UNIT//2, y*UNIT, (z+5+FRONT+1)*UNIT])
    pixels, flags, boxes = [], [], []

    def material(rgb, glyph=None, light=0):
        tile = Image.new('RGB', (32, 32), rgb)
        if glyph:
            draw = ImageDraw.Draw(tile)
            font = ImageFont.truetype(str(FONT), 29)
            a, b, c, d = draw.textbbox((0, 0), glyph, font=font)
            draw.text((16-(a+c)//2, 16-(b+d)//2), glyph, '#ffe6a4', font=font)
        pixels.append(np.asarray(tile))
        flags.append((light, int(bool(glyph))))
        return len(field['pixels'])+len(pixels)-1

    def box(left, bottom, back, width, height, depth, mat):
        boxes.append([*(origin + [left, bottom, back]), width, height, depth, mat])

    wood = material('#492721')
    brass = material('#cfac6d')
    iron = material('#382a25')
    silk = material('#ffbf56', light=245)
    box(-352, 704, 0, 704, 192, 8, wood)
    for v in (711, 884):
        box(-344, v, 8, 688, 5, 4, brass)
    for u in (-344, 339):
        box(u, 716, 8, 5, 168, 4, brass)
    if len(title) != 4:
        raise ValueError('石阶南关横匾需要四字关名')
    for i, ch in enumerate(title):
        box(-286+i*148, 736, 8, 128, 128, 3, material('#492721', ch))

    for side in (-1, 1):
        u = side*7*UNIT
        box(u-12, 501, 0, 24, 22, 126, wood)
        box(u-5, 455, 92, 10, 46, 10, iron)
        box(u-39, 444, 58, 78, 11, 78, iron)
        box(u-32, 350, 65, 64, 94, 64, silk)
        box(u-36, 340, 61, 72, 10, 72, iron)
        box(u-6, 314, 91, 12, 26, 12, brass)
        for dx, dz in product((-32, 28), (65, 125)):
            box(u+dx, 350, dz, 4, 94, 4, wood)
    for name, extra in [('pixels', pixels), ('flags', flags), ('details', boxes)]:
        field[name] = np.concatenate((field[name], np.asarray(extra, dtype=field[name].dtype)))
