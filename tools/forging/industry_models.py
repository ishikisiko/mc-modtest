"""工坊机械的尺寸、分段模型与像素材质。每格 16 个模型单位，正面朝北。"""
import math

from tools.gen_alchemy_assets import Canvas, png


COLORS = {
    'iron': '485664', 'dark': '242b36', 'slate': '394357', 'rim': '8796a1',
    'copper': 'bd6938', 'gold': 'e8ad58', 'bronze': '825032', 'coal': '141923',
    'wood': '824123', 'red': '952f25', 'jade': '237872', 'cold': '51d6cd',
    'ceramic': '306575', 'cream': 'e0cab0', 'steel': '9ba8ad', 'flame': 'ff9b35',
    'gears': '39434b', 'screen': '43454a', 'runes': '704331', 'pool': '248b8e',
    'liquid': '36917b', 'fire': '6e301e', 'dial': 'a67246', 'seal': '853523',
    'crystal': '72cded', 'indigo': '364777', 'lapis': '436aad', 'violet': '8fa2ed',
    'pipe': 'e18c48', 'sky': 'b9ffff', 'grain': 'a88050', 'reed': 'b28446',
}
SIDES = ('north', 'south', 'west', 'east', 'up', 'down')
ORNAMENT = {'gears', 'screen', 'runes', 'pool', 'liquid', 'fire', 'dial', 'seal', 'crystal', 'grain'}
TILE = 32
ATLAS = TILE * 8


def color(name):
    return tuple(bytes.fromhex(COLORS.get(name, name)))


def pixel(name, u, v):
    base = color(name)
    n = (u * 23 + v * 31 + (u ^ v) * 11 + u * v * 37) % 17 - 8
    n += ((u // 4 * 9 ^ v // 3 * 13) % 12) - 5
    if name in ('iron', 'slate', 'rim', 'steel', 'dark', 'bronze', 'copper', 'pipe', 'gold', 'jade', 'ceramic', 'red'):
        n += (13, 4, 2, 0, -3, -5, -9, -15)[v % 8] if name in ('steel', 'pipe', 'rim') else 0
        n += 13 if (u + v // 2) % 16 in (2, 3) else -9 if (u + v // 2) % 16 in (10, 11) else 0
        n += 18 if u == 0 or v == 0 else -17 if u == 31 or v == 31 else 0
        if name in ('copper', 'bronze') and (u * 37 ^ v * 17) % 67 < 3:
            base = color('678174')
    if name in ('wood', 'reed'):
        n += (u // 7 + v * 13) % 23 - 11
        if v % 8 in (0, 7):
            n += 9 if v % 8 == 0 else -28
    if name in ('cold', 'sky', 'flame', 'violet'):
        n += 22 if (u + v) % 7 < 3 else 0
    if name == 'crystal':
        base = color(('2c6a97', '428eba', '74cbe6', 'bef9ff', '7adfe6', '488ace')[(u // 6 + v // 27) % 6])
        if abs(u - v + 7) < 2 or (u in (9, 10, 23) and v < 21):
            base = color('e4ffff')
    if name in ('liquid', 'pool'):
        n += 11 if (v + u // 5) % 6 < 2 else -7
        if min(u, v, 31-u, 31-v) < 2:
            n -= 32
        if (v in (5, 6, 18, 26) and (u * 5 + v) // 23 % 3 == 0) or (u-6)**2+(v-9)**2 in (4, 5):
            base = color('92efda')
    if name == 'screen':
        base = color('988373' if u % 4 == 1 or v % 4 == 1 else '544c40' if u % 4 == 0 or v % 4 == 0 else '15171c')
    if name == 'grain':
        base = color(('765739', '9d774b', 'ddaf68', '6f7e76', 'bc854e')[(u // 3 * 7 + v // 3 * 13) % 5])
    if name == 'fire':
        h = 9 + int(10 * (math.cos(u * .6) * .45 + math.sin(u * .3))) + n // 3
        base = color('341e20' if v < h else 'a34023' if v < h+6 else 'ed732c' if v < h+14 else 'ffc459')
    if name == 'seal':
        if min(u, v, 31-u, 31-v) in (1, 2) or (6 < u < 25 and v in (7, 8, 13, 14, 22, 23)) or (6 < v < 26 and u in (7, 8, 15, 16, 23, 24)):
            base = color('ffc574')
    if name in ('gears', 'dial', 'runes'):
        x, y = u-15.5, v-15.5
        radius = math.hypot(x, y)
        a = math.atan2(y, x)
        if name == 'gears':
            base = color('252535')
            if 9 < radius < 12 or (11 <= radius < 15 and math.cos(12*a) > .04) or (radius < 10 and math.cos(6*a) > .67):
                base = color('ba7138' if v > 15 else 'e4a056')
            if radius < 5:
                base = color('61442e' if radius > 3.5 else 'efbd79')
        elif name == 'dial':
            base = color('292b36' if radius > 14 else 'c88f53' if radius > 11.8 else 'e3ce9c')
            if 9 < radius < 11.4 and math.cos(a*16) > .56:
                base = color('632e22')
            if radius < 2 or (x > 0 and abs(x + y) < 1.6 and radius < 9):
                base = color('a52f21')
        else:
            base = color('263644')
            if 13 < radius < 14.3 or 8 < radius < 9.2 or (9 < radius < 13 and math.cos(16*a) > .55):
                base = color('e8ac55')
            if 5 < abs(x)+abs(y) < 7 or (min(abs(x), abs(y)) < .6 and radius < 8):
                base = color('69e5d9')
            if radius < 2.9:
                base = color('e9ffe7')
    return tuple(max(0, min(255, c+n)) for c in base)


def texture():
    canvas = Canvas(ATLAS)
    for i, name in enumerate(COLORS):
        for v in range(TILE):
            for u in range(TILE):
                canvas.put(i%8*TILE+u, i//8*TILE+v, pixel(name, u, v))
    return png(canvas.rows)


class Model:
    def __init__(self):
        self.boxes = []

    def box(self, material, x, y, z, w, h, d, *, top=None, front=None, side=None):
        assert min(w, h, d) > 0
        self.boxes.append(([x, y, z], [x+w, y+h, z+d], [front or material, material, side or material,
                             side or material, top or material, material]))

    def disk(self, mat, x, y, z, radius, height, axis='y'):
        # 方切八边形的三个相邻截面没有重叠外表面。
        r = radius
        for a, b, c, d in [(-r, -.60*r, -.65*r, .65*r), (-.60*r, .60*r, -r, r), (.60*r, r, -.65*r, .65*r)]:
            if axis == 'y':
                self.box(mat, x+a, y, z+c, b-a, height, d-c)
            elif axis == 'x':
                self.box(mat, x, y+a, z+c, height, b-a, d-c)
            else:
                self.box(mat, x+a, y+c, z, b-a, d-c, height)

    def frame(self, mat, x, y, z, w, h, d, lip=1):
        self.box(mat, x, y, z, w, h, lip)
        self.box(mat, x, y, z+d-lip, w, h, lip)
        for u in (x, x+w-lip):
            self.box(mat, u, y, z+lip, lip, h, d-2*lip)

    def foot(self, width=16, trim='bronze'):
        for x in (1, width-4.5):
            for z in (1, 11.5):
                self.box('dark', x, 0, z, 3.5, 1, 3.5)
                self.box(trim, x+.25, 1, z+.25, 3, .75, 3)
        self.box('slate', .75, 1.75, .75, width-1.5, 1.25, 14.5)
        self.box('iron', 1.25, 3, 1.25, width-2.5, .5, 13.5)

    def bolts(self, x1, x2, y1, y2, z, material='gold'):
        for x in sorted({x1, x2}):
            for y in (y1, y2):
                self.box(material, x, y, z, .65, .65, .4)

    def valve(self, x, y, z):
        self.disk('bronze', x, y, z+.45, 1.6, .55, 'z')
        self.box('red', x-1.75, y-.42, z+.2, 3.5, .84, .4)
        self.box('red', x-.42, y-1.75, z+.1, .84, 3.5, .4)
        self.box('gold', x-.5, y-.5, z, 1, 1, .45)


def rolling_mill(m):
    b = m.box
    m.foot()
    b('coal', 3.5, 3.5, 3, 9, 1, 10)
    for x in (1.25, 12.5):
        b('iron', x, 3.5, 2.5, 2.25, 10, 10.5)
        b('copper', x-.25, 12.5, 2.25, 2.75, 1.25, 11)
        b('bronze', x+.25, 4, 1.75, 1.75, 8, .75)
        b('gold', x+.6, 5, 1.5, 1, 1, .25)
        b('gold', x+.6, 10.4, 1.5, 1, 1, .25)
        b('dark', x, 13.75, 5.5, 2, 1.25, 3)
        b('rim', x-.25, 15, 5.25, 2.5, .75, 3.5)
    b('slate', 3.5, 4.5, 11.5, 9, 7.25, 2)
    for y in (6.3, 10.9):
        m.disk('steel', 3.5, y, 5.65, 1.95, 9, 'x')
        for x in (3.65, 11.75):
            m.disk('bronze', x, y, 5.65, 2.07, .6, 'x')
        m.disk('dark', 0, y, 6, 1.6, 1.25, 'x')
    for x in (0, 14.75):
        b('dark', x, 4, 3, 1.25, 8.25, 8.25, side='gears')
    b('rim', 3.55, 7.55, .45, 8.9, .65, 3)
    b('copper', 4.8, 8.28, 0, 6.4, .49, 5.5, top='gold')
    b('iron', 3.45, 13, 4.5, 9.1, 1.3, 5.75)
    b('copper', 4.2, 13.1, 4.12, 7.6, 1, .4)
    for x in (5, 7.5, 10):
        b('bronze', x, 14.3, 5, 1, .5, 4.75)


def ore_grinder(m):
    b = m.box
    m.foot(trim='copper')
    b('iron', 1.75, 3.5, 2, 12.5, 6.5, 12)
    b('dark', 3, 3.75, 1, 10, 4, 1.25)
    b('wood', 3.5, 4.12, .65, 9, 3.15, .75)
    b('gold', 6.25, 5, .3, 3.5, .8, .75)
    b('coal', 3.4, 7.9, 1.55, 9.2, 1.55, .75)
    for x in (4, 6.25, 8.5, 10.75):
        b('rim', x, 8, 1.4, .65, 1.35, .45)
    for x in (1, 13):
        b('copper', x, 3.5, 1.6, 2, 6.5, 1.6)
        b('bronze', x, 3.5, 12.2, 2, 6.5, 1.6)
        m.bolts(x+.7, x+.7, 4.25, 8.57, 1.3)
    for x in (.55, 14.25):
        b('dark', x, 3.6, 4.75, 1.2, 6.25, 6.25, side='gears')
    m.disk('bronze', 8, 9.8, 8, 6.65, 1.2)
    m.disk('rim', 8, 11, 8, 5.8, 1.1)
    b('wood', 2, 12, 2, 12, .85, 12, top='screen')
    m.frame('copper', 1, 12.45, 1, 14, 1.75, 14)
    m.frame('gold', .75, 14.2, .75, 14.5, .55, 14.5, .85)
    for x, z, h, mat in ((4, 10, 1.1, 'rim'), (5, 8.5, 1.7, 'iron'), (7, 10, 1, 'copper'),
                         (8.5, 7, 1.5, 'rim'), (5.5, 5, 1, 'bronze'), (10, 9, 1, 'gold')):
        b(mat, x, 12.85, z, h*1.35, h, h)


def extraction_kettle(m):
    b = m.box
    m.foot(trim='copper')
    b('slate', 2, 3.5, 2, 12, 4.5, 12)
    b('coal', 4, 3.75, 1.2, 8, 3.4, .8, front='fire')
    for x in (4.2, 6.5, 8.8, 11.1):
        b('bronze', x, 3.75, 1, .6, 3.5, .35)
    for y, r, h, mat in [(7.6,6.5,1,'copper'), (8.6,5.2,1,'bronze'), (9.6,6.6,1.75,'copper'),
                                       (11.35,7.1,6.3,'jade'), (17.65,7.25,1,'gold'), (18.65,6.75,2.4,'copper'),
                                       (21.05,5.5,1.45,'bronze'), (22.5,4.1,1.45,'copper'), (23.95,2.2,1,'gold')]:
        m.disk(mat, 8, y, 8, r, h)
    for x in (3.8, 11.1):
        b('bronze', x, 10.8, .7, 1.1, 7, .7)
        b('gold', x+.15, 13.95, .5, .8, .8, .35)
    b('bronze', 5.6, 12.1, .45, 4.8, 4.8, .65, front='dial')
    b('pipe', 7, 24.95, 7, 2, 4.5, 2)
    b('pipe', .85, 27.7, 7, 6.25, 1.75, 2)
    b('bronze', .45, 27.4, 6.5, 2.85, 2.5, 3)
    b('pipe', .85, 19.2, 7, 1.5, 8.25, 2)
    for y in (20, 23, 26.2):
        b('gold', .6, y, 6.7, 2.05, .7, 2.6)
    b('bronze', 10.4, 19.5, 9, 2.7, 5.3, 2.7)
    b('gold', 10.05, 24.4, 8.65, 3.4, 1, 3.4)
    b('dark', 10.55, 25.4, 9.15, 2.4, .4, 2.4)
    m.valve(12.5, 6, 0)


def plating_bath(m):
    b = m.box
    m.foot(32, 'copper')
    b('dark', 1.4, 3.5, 1.6, 29.2, 6.4, 12.8)
    b('jade', 2, 4.1, 1.2, 28, 5, 13.6)
    for x in (1, 8.8, 21.2, 29):
        b('bronze', x, 3.5, 1, 1.6, 6, 14)
        m.bolts(x+.4, x+.4, 4.25, 8.1, .7)
    m.frame('copper', .45, 9.4, .45, 31.1, 1.65, 15.1, 1.3)
    m.frame('gold', .45, 11.05, .45, 31.1, .45, 15.1, 1.3)
    b('pool', 1.75, 9.95, 1.75, 28.5, .55, 12.5)
    for x in (4, 25.8):
        b('iron', x, 10, 1.5, 2.2, 5.25, 2)
        b('bronze', x, 10, 12.5, 2.2, 5.25, 2)
        b('steel', x+.6, 14, 3.5, 1, 1.2, 9)
        b('gold', x-.2, 15.25, 1.25, 2.6, .5, 2.5)
    for x in (8, 13, 18, 23):
        b('bronze', x, 10.3, 5, 1.8, 2.5, 6)
        b('copper', x+.25, 12.8, 4.7, 1.3, .6, 6.6)
    b('dark', 5, 14, 7.25, 22, 1, 1.5)
    for x in (8.45,13.45,18.45,23.45):
        b('gold', x, 13.4, 7.5, .9, 1.85, 1)
    b('bronze', 13.5, 4.2, .4, 5, 4.25, 1, front='seal')
    m.valve(26, 6, .1)


def etching_table(m):
    b = m.box
    m.foot(trim='copper')
    for x in (1.5, 11.5):
        for z in (1.5, 11.5):
            b('wood', x, 3.5, z, 3, 5.2, 3)
            b('gold', x-.15, 4.5, z-.15, 3.3, .7, 3.3)
    b('red', 3, 4, 2, 10, 4, 12)
    b('bronze', 5.75, 4.5, 1.25, 4.5, 3.6, .9, front='seal')
    b('dark', .5, 8, .5, 15, 1.4, 15)
    b('copper', 1, 9.4, 1, 14, .8, 14)
    b('slate', 2, 10.2, 2, 12, .6, 12, top='runes')
    m.frame('gold', 1.45, 10.2, 1.45, 13.1, .45, 13.1, .55)
    for x in (1.3, 13):
        b('bronze', x, 10.2, 10.9, 1.7, 4.7, 2.6)
        b('gold', x-.2, 14.75, 10.6, 2.1, 1, 3.2)
        b('violet', x+.4, 10.4, 1.45, 1, 1.2, 1.15)
    b('copper', 3, 13.6, 11.35, 10, 1.35, 1.55)
    b('gold', 7.3, 13.65, 7.2, 1.4, 1.1, 4.4)
    b('jade', 6.8, 13, 6.75, 2.4, 2.4, 2.4)
    b('cold', 7.55, 11.6, 7.55, .9, 1.4, .9)


def crystal_tower(m):
    b = m.box
    m.foot(trim='copper')
    m.disk('indigo', 8, 3.5, 8, 6.45, 5.5)
    b('dark', 5.7, 4, .9, 4.6, 4.6, .9, front='dial')
    for x in (2.5, 12.3):
        b('gold', x, 4.25, 3, 1.2, 4, 10)
    for y, r, h, mat in [(9,7.35,1.1,'copper'),(10.1,6.75,1,'gold'),(11.1,5.4,1.5,'dark'),
                         (31.2,5.4,1.5,'dark'),(32.7,6.7,.7,'gold'),(33.4,7.35,1.2,'copper'),
                         (34.6,6.8,1.9,'indigo'),(36.5,5.7,1.65,'lapis'),(38.15,4,1,'gold'),
                         (39.15,3.1,1.2,'dark'),(40.35,2.5,1.1,'gold')]:
        m.disk(mat, 8, y, 8, r, h)
    for x in (2.25, 12.35):
        for z in (2.25, 12.35):
            b('bronze', x, 11, z, 1.4, 22, 1.4)
            for y in (12.2,20.95,30.45):
                b('gold', x-.3, y, z-.3, 2, 1.05, 2)
    m.disk('crystal', 8, 12.6, 8, 4.15, 18.6)
    m.disk('cold', 8, 20.6, 8, 4.4, 1.35)
    for y in (15.3, 19.3, 24.0, 28.0):
        m.disk('copper', 8, y, 8, 4.65, .8)
    for x, z in ((7.35, 1.5), (13.4, 7.35), (1.25, 7.35), (7.35, 13.35)):
        b('bronze', x, 33.75, z, 1.2, 4.55, 1.2)
        b('gold', x-.3, 38.3, z-.3, 1.8, .9, 1.8)
    m.disk('crystal', 8, 41.45, 8, 1.65, 3.1)
    m.disk('sky', 8, 44.55, 8, .85, 1.85)
    b('gold', 7.55, 46.4, 7.55, .9, 1.45, .9)


BUILDERS = {fn.__name__: fn for fn in (rolling_mill, ore_grinder, extraction_kettle, plating_bath, etching_table, crystal_tower)}


def geometry(machine):
    result = Model()
    BUILDERS[machine['id']](result)
    return result.boxes


def uv(mat, width, height):
    i = list(COLORS).index(mat)
    u, v = (i % 8) * 2, (i // 8) * 2
    w, h = (2, 2) if mat in ORNAMENT else (min(2, width/8), min(2, height/8))
    return [u, v, round(u+w, 5), round(v+h, 5)]
