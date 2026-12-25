"""栎冠树屋、冰封旧渡、盐壳商车、熔沟铁索桥和晶噬小庙。"""
from math import atan2, ceil, cos, degrees, floor, hypot, pi, radians, sin

from .geometry import Model
from .joinery import (PX, boards, brace, glyph, jar, lantern, line, lobes, pole, ribbon, roll, seat, stroke, table)
from .pavilions import beam, rail, roof
from .wayside import ridge


def bough(m, a, b, log="oak_log"):
    """从 a 到 b 用原版原木接一根枝，木纹朝向与原版大橡树的取法一致。"""
    n = max(abs(q-p) for p, q in zip(a, b))
    spots = [a]
    for i in range(1, n+1):
        goal = [round(p+(q-p)*i/n) for p, q in zip(a, b)]
        # 一次只挪一个方向，相邻两块总是面贴面。
        for k in (0, 2, 1):
            if spots[-1][k] != goal[k]:
                spots.append((*spots[-1][:k], goal[k], *spots[-1][k+1:]))
    for x, y, z in spots:
        dx, dz = abs(x-a[0]), abs(z-a[2])
        axis = "y" if not max(dx, dz) else "x" if dx >= dz else "z"
        if (x, y, z) not in m.fixed:
            m.fix(f"{log}[axis={axis}]", x, y, z)


def give_way(m, spare=()):
    """细构件伸进真实方块的部分裁掉。spare 是留给宝箱的格子。"""
    kept, held = [], {*m.fixed, *spare}
    for p in m.parts:
        spans = [range(floor(p[i]), ceil(p[i+3])) for i in range(3)]
        cells = [(x, y, z) for x in spans[0] for y in spans[1] for z in spans[2]]
        if not any(c in held for c in cells):
            kept.append(p)
            continue
        for c in cells:
            if c not in held:
                kept.append((*(max(p[i], c[i]) for i in range(3)), *(min(p[i+3], c[i]+1) for i in range(3)), *p[6:]))
    m.parts = kept


def grow(m, state, spots):
    """真实花草。被构件占住的格子跳过。"""
    for x, y, z in spots:
        if (x, y, z) in m.cells or (x, y, z) in m.fixed or any(
                p[0] < x+1 and p[3] > x and p[1] < y+1 and p[4] > y and p[2] < z+1 and p[5] > z for p in m.parts):
            continue
        m.fix(state, x, y, z)


def oak_treehouse():
    m = Model(16, 15, 35)
    tx, tz = 10.5, 8.5

    def land(x, z):
        d = hypot((x-1.5)/6.3, (z-9.5)/6.0)
        if d < .78:
            return -2
        if d < 1:
            return -1
        return 1 if x >= 14 and z <= 3 or x == 15 and z <= 5 else 0
    m.ground("oak_hollow", land, bottom=-4)
    m.water(0, 0, 9, 15, -2, 0)

    # 老栎全用原版橡木和树叶：树身三格见方，往上收成十字。
    for y in range(9):
        for x in (9, 10, 11):
            for z in (7, 8, 9):
                if x == 10 or z == 8 or y < 2 or y < 4 and (x, z) in ((11, 7), (9, 7)):
                    m.fix("oak_log[axis=y]", x, y, z)
    for x, y, z, axis in ((12, 0, 8, "x"), (13, 0, 8, "x"), (12, 0, 7, "x"), (12, 1, 8, "x"), (10, 0, 6, "z"), (10, 0, 5, "z"), (11, 0, 6, "z"),
                          (10, 1, 6, "z"), (8, 0, 8, "x"), (8, 0, 7, "x"), (7, -1, 8, "x"), (7, 0, 8, "x"), (12, 0, 5, "z")):
        m.fix(f"oak_wood[axis={axis}]", x, y, z)
    for x, z in ((10, 8), (10, 7), (11, 8)):
        m.fix("oak_log[axis=y]", x, 9, z)
    for a, b in (((10, 10, 8), (10, 13, 8)), ((11, 8, 7), (14, 11, 4)), ((9, 8, 9), (4, 11, 11)), ((9, 9, 7), (6, 12, 3)),
                 ((11, 8, 9), (13, 10, 12)), ((10, 9, 9), (9, 12, 12))):
        bough(m, a, b)

    # 十一级踏板绕树半圈多，每级一根托木插进树身，最后一步踏上连着台面的歇脚板。
    outer = []
    for i in range(11):
        a = radians(122-22.6*i)
        dx, dz = cos(a), sin(a)
        x, z, y = tx+2.02*dx, tz+2.02*dz, (i+1)*.5
        hx, hz = abs(dx)*.66+abs(dz)*.44, abs(dx)*.44+abs(dz)*.66
        m.part(x-hx, y-.125, z-hz, x+hx, y, z+hz, "oak")
        m.part(x-hx+PX, y-.1875, z-hz+PX, x+hx-PX, y-.125, z+hz-PX, "dark_oak")
        line(m, (tx+1.15*dx, y-.3, tz+1.15*dz), (tx+2.55*dx, y-.3, tz+2.55*dz), .1875, "cedar")
        line(m, (tx+1.25*dx, y-1.05, tz+1.25*dz), (tx+2.3*dx, y-.36, tz+2.3*dz), .125, "cedar")
        if i % 2 == 0:
            px, pz = tx+2.62*dx, tz+2.62*dz
            m.part(px-.0625, y-.3125, pz-.0625, px+.0625, y+1.0, pz+.0625, "cedar")
            m.part(px-.09, y+.8125, pz-.09, px+.09, y+.9375, pz+.09, "rope")
            outer.append((px, y+.875, pz))
    for a, b in zip(outer, outer[1:]):
        line(m, a, b, .0625, "rope", .14)
        line(m, (a[0], a[1]-.45, a[2]), (b[0], b[1]-.45, b[2]), .0625, "rope", .1)

    # 台面：两根主梁、一排横枋，外侧木桩立在水里的石脚上。
    deck, x0, x1, z0, z1 = 6, 1, 8, 1.5, 12.5
    for x in (1.625, 7.25):
        m.part(x-.1875, 5.375, z0+.0625, x+.1875, 5.6875, z1-.0625, "cedar")
    for i in range(10):
        z = z0+.1875+i*1.1875
        m.part(x0+.0625, 5.6875, z-.0625, x1-.0625, 5.8125, z+.125, "wood_trim")
    boards(m, x0, z0, x1, z1, deck, "oak", "dark_oak", depth=.1875)
    m.part(x0, 5.6875, z1-.0625, x1, 5.9375, z1, "cedar")
    m.part(x1-.0625, 5.6875, 9.0, x1, 5.9375, z1, "cedar")
    boards(m, 8, 5.5, 9.25, 9.0, deck, "oak", "dark_oak", depth=.1875)
    for z in (5.75, 6.8):
        m.part(7.4, 5.5, z, 9.2, 5.8125, z+.1875, "wood_trim")
    for x, z in ((1.625, 2.25), (1.625, 6.75), (1.625, 11.75), (7.25, 11.75), (7.25, 2.25)):
        base = land(int(x), int(z))
        m.part(x-.4375, base, z-.4375, x+.4375, base+.375, z+.4375, "cobble")
        m.part(x-.3125, base+.375, z-.3125, x+.3125, base+.5625, z+.3125, "mossstone")
        pole(m, x, z, base+.5625, 5.375, .1875, "cedar", None, [(4.5, .125, "rope")])
    for z in (2.25, 11.75):
        brace(m, (1.8, 4.2), (2.9, 5.35), .125, "wood_trim", ("z", z))
        brace(m, (7.1, 4.2), (6.0, 5.35), .125, "wood_trim", ("z", z))
    for a, b in (((9.2, 3.7, 8.5), (6.9, 5.4, 8.6)), ((10.2, 3.2, 7.6), (7.2, 5.4, 4.4)), ((10.2, 3.4, 9.4), (7.4, 5.4, 10.6))):
        line(m, a, b, .25, "cedar")

    # 木屋：立柱、横板墙、朝南开门。
    top = 8.5
    for x, z in ((1.5, 1.8125), (7.25, 1.8125), (1.5, 6.25), (7.25, 6.25), (3.4375, 6.25), (5.0625, 6.25)):
        pole(m, x, z, deck, top, .15625, "cedar")
    for a, b in (((1.2, 1.8125), (7.55, 1.8125)), ((1.2, 6.25), (7.55, 6.25)), ((1.5, 1.5), (1.5, 6.6)), ((7.25, 1.5), (7.25, 6.6))):
        beam(m, a, b, top, "cedar", .3125)

    def wall(axis, at, a, b, y0, y1):
        y = y0
        while y < y1-.01:
            h = y1 if y1-y < .47 else y+.3125
            mat = "oak" if roll(at, y, a, 4) < .74 else "spruce"
            if axis == "x":
                m.part(a, y, at-.09375, b, h-PX, at+.09375, mat)
                m.part(a, h-PX, at-.0625, b, h, at+.0625, "dark_oak")
            else:
                m.part(at-.09375, y, a, at+.09375, h-PX, b, mat)
                m.part(at-.0625, h-PX, a, at+.0625, h, b, "dark_oak")
            y = h

    def window(axis, at, a, b, y0, y1, out):
        """方格窗，out 为窗板撑出的方向。"""
        put = (lambda u0, v0, u1, v1, d0, d1, mat: m.part(u0, v0, at+d0, u1, v1, at+d1, mat)) if axis == "x" else \
              (lambda u0, v0, u1, v1, d0, d1, mat: m.part(at+d0, v0, u0, at+d1, v1, u1, mat))
        put(a-.09, y0-.125, b+.09, y0, -.125, .1875, "cedar")
        put(a-.09, y1, b+.09, y1+.125, -.125, .125, "cedar")
        for u in (a-.09, b-.03):
            put(u, y0, u+.125, y1, -.125, .125, "cedar")
        n = round((b-a)/.3125)
        for i in range(1, n):
            u = a+(b-a)*i/n
            put(u-PX/2, y0, u+PX/2, y1, -PX/2, PX/2, "wood_trim")
        for k in (1, 2):
            v = y0+(y1-y0)*k/3
            put(a, v-PX/2, b, v+PX/2, -PX/2, PX/2, "wood_trim")
        for k in range(6):
            lo, hi = sorted((out*(.125+k*.125), out*(.125+(k+1)*.125)))
            put(a, y1-.02-k*.07, b, y1+.06-k*.07, lo, hi, "spruce")

    wall("x", 1.8125, 1.65, 7.1, deck, top)
    wall("z", 1.5, 1.97, 6.1, deck, 6.9375)
    wall("z", 1.5, 1.97, 2.9, 6.9375, top)
    wall("z", 1.5, 5.1, 6.1, 6.9375, top)
    window("z", 1.5, 3.0, 5.0, 7.0625, 8.125, -1)
    wall("z", 7.25, 1.97, 6.1, deck, 6.9375)
    wall("z", 7.25, 1.97, 2.9, 6.9375, top)
    wall("z", 7.25, 4.9, 6.1, 6.9375, top)
    window("z", 7.25, 3.0, 4.8, 7.0625, 8.125, 1)
    wall("x", 6.25, 1.65, 3.3, deck, top)
    wall("x", 6.25, 5.2, 7.1, deck, 7.0)
    window("x", 6.25, 5.375, 6.9375, 7.0625, 8.0, 1)
    # 门框上挂半截布帘。
    m.part(3.4375, 8.1875, 6.15, 5.0625, 8.4375, 6.35, "cedar")
    for i in range(3):
        a = 3.625+i*.4375
        m.part(a, 7.4375+.0625*(i % 2), 6.21875, a+.40625, 8.1875, 6.28125, "burgundy")

    mid, half = 4.375, 3.875

    def cover(x, z):
        d = abs(x-mid)/half
        if d > 1:
            return None
        lift = max(0, abs(z-4.0)-2.6)*.16
        return 8.5+2.55*(1-d)**1.22+lift*(.35+.65*d)
    for z in (1.8125, 6.25):
        for i in range(12):
            a = 1.6+i*.46
            high = min(cover(a, z), cover(min(a+.46, 7.2), z))-.34
            if high > top+.3:
                m.part(a, top+.25, z-.0625, a+.4375, high, z+.0625, "spruce" if i % 3 else "oak")
    m.part(mid-.125, 8.8, 6.1875, mid+.125, 10.6, 6.4375, "cedar")
    m.part(2.9, 9.375, 6.25, 5.85, 9.5625, 6.4375, "cedar")
    rows = roof(m, (.5, .75), (16, 14), cover, ("shake", "shake_deep", "shake_rim"), "x")
    for (i, j), y in rows.items():
        if roll(i, j, 21) < .16 and i not in (0, 15):
            x, z = .5+i*.5, .75+j*.5
            m.part(x+.03, y, z+.06, x+.47, y+.0625, z+.44, "moss", True)
    ridge(m, mid-.25, .875, mid+.25, 7.625, 11.05, "shake_deep", "shake_rim", "wood_trim")
    for x in (.7, 8.05):
        for i in range(5):
            m.part(x-.0625, cover(min(x, 8.0), 1+i*1.5)-.4375, .9+i*1.5, x+.0625, cover(min(x, 8.0), 1+i*1.5)-.1875, 1.05+i*1.5, "wood_trim", True)
    # 檐下木鸮，圆眼对着廊外。
    m.part(4.1875, 9.5625, 6.4375, 4.5625, 10.125, 6.6875, "wood_trim")
    for x in (4.1875, 4.4375):
        m.part(x, 10.125, 6.4375, x+.125, 10.25, 6.625, "wood_trim")
        m.part(x, 9.9375, 6.6875, x+.125, 10.0625, 6.75, "brass")
    m.part(4.34375, 9.8125, 6.6875, 4.40625, 9.9375, 6.75, "black_wood")

    # 屋里：草铺、矮桌、搁架和一盏灯。
    m.fix("yuanxian:straw_way_bed[facing=north,part=head]", 6, 6, 2)
    m.fix("yuanxian:straw_way_bed[facing=north,part=foot]", 6, 6, 3, "bed")
    table(m, 2.0, 3.75, 2.9375, 5.0625, 6, "oak", "cedar", .5)
    jar(m, 2.3, 4.1, 6.5, .13, .3, "fired_clay")
    m.part(2.5, 6.5, 4.5, 2.75, 6.5625, 4.8125, "paper")
    m.part(2.0, 7.625, 1.90625, 5.0, 7.6875, 2.25, "oak")
    for x, r, h, mat in ((2.3, .13, .32, "slate"), (2.75, .15, .4, "fired_clay"), (3.5, .12, .28, "slate"), (4.5, .14, .36, "fired_clay")):
        jar(m, x, 2.0625, 7.6875, r, h, mat, "linen")
    lantern(m, mid, 8.0, 4.0, 2.75, "cedar")

    # 廊台：栏杆、茶座、灯竿，角上一根吊臂往下放篮子。
    for a, b in (((1.125, 6.7), (1.125, 12.375)), ((1.125, 12.375), (7.875, 12.375)), ((7.875, 9.0), (7.875, 12.3)), ((7.875, 8.875), (9.0, 8.875)), ((7.95, 5.625), (9.1, 5.625))):
        rail(m, a, b, deck, "cedar")
    seat(m, 1.4375, 7.75, 1.875, 11.25, 6, "oak", "cedar")
    table(m, 2.4375, 8.875, 3.75, 10.125, 6, "oak", "cedar", .5625)
    jar(m, 3.0, 9.3, 6.5625, .15, .32, "slate", "bronze_pat")
    for x, z in ((3.4, 9.7), (2.75, 9.8)):
        m.part(x-.06, 6.5625, z-.06, x+.07, 6.625, z+.07, "white")
    for x, z in ((4.3, 9.1), (3.1, 10.6)):
        m.part(x-.25, 6, z-.25, x+.25, 6.3125, z+.25, "pine_bark")
        m.part(x-.21875, 6.3125, z-.21875, x+.21875, 6.375, z+.21875, "wood_end")
    for x, z, arm in ((7.875, 12.375, -1), (1.125, 12.375, 1)):
        pole(m, x, z, deck, 8.75, .09, "cedar", None, [(8.125, .125, "rope")])
        a, b = sorted((x, x+arm*.75))
        m.part(a, 8.5625, z-.0625, b, 8.6875, z+.0625, "cedar")
        lantern(m, x+arm*.625, 7.75, z, .8125, "cedar")
    m.part(5.0, 8.3125, 12.3125, 5.125, 8.4375, 13.6875, "cedar")
    m.part(5.0, 6, 12.3125, 5.125, 8.4375, 12.4375, "cedar")
    line(m, (5.0625, 7.2, 12.4), (5.0625, 8.3, 13.3), .125, "cedar")
    m.part(4.9375, 8.0625, 13.4375, 5.1875, 8.3125, 13.625, "bronze_pat")
    line(m, (5.0625, 8.1, 13.53), (5.0625, 2.6, 13.53), .0625, "rope")
    for w, y, h, mat in ((.3125, 1.75, .375, "straw"), (.34375, 2.125, .0625, "wood_trim")):
        m.part(5.0625-w, y, 13.53-w, 5.0625+w, y+h, 13.53+w, mat)
    m.part(4.875, 2.125, 13.35, 5.25, 2.3125, 13.7, "burgundy")
    for dx in (-.28, .28):
        line(m, (5.0625+dx, 2.18, 13.53), (5.0625, 2.75, 13.53), .0625, "rope")
    # 横枝上垂两盏灯和一串木风铃。
    lantern(m, 6.5, 8.6875, 10.5, 1.3125, "cedar")
    lantern(m, 4.5, 9.375, 11.5, 1.625, "cedar")
    for x, z, high, low in ((13.5, 12.5, 10, 8.5), (14.5, 4.5, 11, 9.4), (12.5, 6.5, 9, 7.7)):
        line(m, (x, high, z), (x, low, z), .0625, "rope")
        m.part(x-.09, low-.3125, z-.09, x+.1, low, z+.1, "wood_trim")
        m.part(x-.125, low, z-.125, x+.125, low+.09, z+.125, "cedar")

    give_way(m)
    lobes(m, ((9.9, 14.3, 7.4, 4.3, 1.9, 4.0), (13.3, 12.2, 5.0, 2.8, 1.7, 3.2), (4.0, 12.6, 11.9, 3.1, 1.25, 2.4),
              (6.0, 13.8, 3.4, 3.6, 1.4, 2.9), (13.2, 11.6, 11.9, 2.5, 1.35, 2.3), (8.8, 13.3, 11.4, 2.9, 1.3, 2.5), (1.9, 12.9, 6.4, 1.7, .9, 1.9)),
          (0, 0, 16, 15), ("leaf", "leaf"), 10)
    m.path([(9, 0, 13), (9, 0, 14), (10, 0, 14), (9, 0, 12), (8, 0, 13)], "gravel")
    grow(m, "mossy_cobblestone", [(14, 0, 10), (15, 1, 1)])
    grow(m, "mossy_cobblestone_slab", [(12, 0, 13), (13, 0, 10), (8, 0, 1)])
    grow(m, "short_grass", [(x, 0, z) for x, z in ((12, 2), (13, 7), (14, 11), (11, 13), (9, 1), (13, 14), (15, 8), (11, 2))])
    grow(m, "fern", [(14, 0, 6), (15, 0, 11), (10, 0, 2)])
    grow(m, "lily_pad", [(3, 0, 13), (1, 0, 9), (4, 0, 8), (6, 0, 10), (2, 0, 5)])
    m.approach(9.6, 0, 14.4)
    return m


def icebound_ferry():
    m = Model(16, 13, 36)
    cz = 7.0
    lake = lambda x, z: 1 if z <= 1 or z == 2 and x in (0, 1, 2, 11, 12, 13, 14, 15) else 0
    m.ground("mirror_ice", lake, bottom=-4)
    for z in range(13):
        for x in range(16):
            if lake(x, z) == 0 and z > 2:
                drift = z == 3 and roll(x, z) < .5 or x+z > 25 or x == 0 and z > 10
                for y in range(-3, 0):
                    m.earth[x, y, z] = "snow_block" if y == -1 and drift else "packed_ice"
    # 雪岸包住树脚的种植土。
    for x in (12, 13, 14):
        m.earth[x, 0, 3] = "snow_block"
    along = lambda x: (x-1.5)/13.5
    clamp = lambda v: max(0, min(1, v))

    def half(x):
        s = along(x)
        return 2.15*clamp((s+.14)/.36)**.55*(1-.87*clamp((s-.5)/.5)**1.9)

    def gunwale(x):
        s = along(x)
        return .95+.17*(x-7.5)+.95*clamp((s-.62)/.38)**1.7+.4*clamp((.18-s)/.18)

    def keel(x):
        s = along(x)
        return gunwale(x)-2.15+.95*clamp((s-.6)/.4)**1.4

    def side(x, y):
        """船身在这一高度的半宽，船底以下和船舷以上没有。"""
        a, b = keel(x), gunwale(x)
        return None if y < a or y > b else half(x)*(.58+.42*((y-a)/(b-a))**.55)

    # 船身压进冰里：碰到的格子先挖开，再把船壳外侧用冰补满。
    hull = [1.5+i*.125 for i in range(108)]
    for X in range(16):
        for Y in range(-3, 0):
            for Z in range(13):
                rows = []
                for i in range(4):
                    for j in range(4):
                        x, y = X+i*.25+.125, Y+j*.25+.125
                        w = side(x, y) if 1.5 <= x <= 15 else None
                        rows.append((X+i*.25, Y+j*.25, w))
                if not any(w and cz-w < Z+1 and cz+w > Z for _, _, w in rows):
                    continue
                m.earth.pop((X, Y, Z), None)
                m.room(X, Y, Z, X+1, Y+1, Z+1)
                for x, y, w in rows:
                    for a, b in ((Z, Z+1),) if not w else ((Z, min(Z+1, cz-w)), (max(Z, cz+w), Z+1)):
                        if b-a > .03:
                            m.part(x, y, a, x+.25, y+.25, b, "lake_ice")
    gap = lambda x: 8.6 < x < 10.3
    for x in hull:
        c = x+.0625
        a, b = keel(c), gunwale(c)
        n = 7
        for k in range(n):
            y0, y1 = a+(b-a)*k/n, a+(b-a)*(k+1)/n
            w = side(c, (y0+y1)/2)
            for s in (-1, 1):
                if s > 0 and gap(c) and y1 > -.12+.5*abs(c-9.45)**2:
                    continue
                if s > 0 and k == 4 and 5.4 < c < 6.3 or s > 0 and k == 5 and 11.5 < c < 12.2:
                    continue
                lo, hi = sorted((cz+s*(w-.1875), cz+s*w))
                m.part(x, y0, lo, x+.125, y1, hi, "dark_oak" if k in (0, 3) else "spruce")
        w = side(c, a+(b-a)/n/2)
        m.part(x, a, cz-w, x+.125, a+.125, cz+w, "dark_oak")
        w = half(c)
        for s in (-1, 1):
            if s > 0 and gap(c):
                continue
            lo, hi = sorted((cz+s*(w-.3125), cz+s*(w+.0625)))
            m.part(x, b, lo, x+.125, b+.1875, hi, "cedar")
    # 船尾封板和船头立柱。
    for k in range(6):
        y = keel(1.6)+k*.36
        w = side(1.6, y+.1)
        m.part(1.375, y, cz-w, 1.5625, y+.34, cz+w, "spruce" if k % 2 else "dark_oak")
    for k in range(9):
        x = 14.72+k*.045
        m.part(x-.16, 1.7+k*.28, cz-.16, x+.16, 2.0+k*.28, cz+.16, "cedar")
    m.part(14.85, 4.2, cz-.25, 15.35, 4.375, cz+.25, "cedar")

    # 舱底木板、肋骨和前后甲板。
    for i in range(18):
        x = 2.0+i*.5
        c = x+.25
        y, w = keel(c)+.125, side(c, keel(c)+.3)-.125
        m.part(x, y, cz-w, x+.4375, y+.125, cz+w, "oak" if i % 3 else "spruce")
    for x in (3.0, 4.6, 6.2, 7.8, 9.9):
        a, b = keel(x), gunwale(x)
        for k in range(6):
            y0, y1 = a+(b-a)*k/6, a+(b-a)*(k+1)/6
            w = side(x+.1, (y0+y1)/2)-.1875
            for s in (-1, 1):
                if s > 0 and gap(x) and y1 > -.1:
                    continue
                lo, hi = sorted((cz+s*(w-.1875), cz+s*w))
                m.part(x, y0, lo, x+.1875, y1, hi, "cedar")
    for i in range(18):
        x = 10.5+i*.25
        if x > 14.6:
            break
        y, w = gunwale(x+.125)-.3125, half(x+.125)-.125
        if w > .15:
            m.part(x, y-.125, cz-w, x+(.25 if i % 2 else .1875), y, cz+w, "oak")
    for i in range(6):
        x = 1.5625+i*.25
        y, w = gunwale(x+.125)-.25, half(x+.125)-.125
        m.part(x, y-.125, cz-w, x+(.25 if i % 2 else .1875), y, cz+w, "oak")
    m.part(10.375, keel(10.4)+.25, cz-1.5, 10.5, gunwale(10.4)-.3, cz+1.5, "spruce")

    # 乌篷：竹圈撑着黑席，前后各破一块，顶上压雪。
    def arch(x, dz):
        k = 1-(dz/2.2)**2
        return gunwale(x)+.1+1.75*max(0, k)**.5
    cut = lambda i, dz: i >= 8 and dz > .2+roll(i, 3) or i == 9 and dz > -.9 or i <= 1 and dz < -.5-roll(i, 6)
    steps_ = [k*.25-2.0 for k in range(16)]
    for i in range(10):
        x = 3.25+i*.5
        for dz in steps_:
            a, b = arch(x+.25, dz), arch(x+.25, dz+.25)
            lo, hi = min(a, b), max(a, b)
            if hi-lo > 1.2:
                lo = hi-1.2
            if i % 3 == 0:
                m.part(x+.15, lo-.1875, cz+dz, x+.275, hi-.0625, cz+dz+.25, "wet_bamboo")
            if cut(i, dz):
                continue
            m.part(x, lo-.0625, cz+dz, x+.5, hi+.0625, cz+dz+.25, "roof_back" if (i+int(dz*4)) % 5 else "black_wood")
            if abs(dz+.125) < 1.3+.4*roll(i, dz, 8):
                m.part(x, hi+.0625, cz+dz, x+.5, hi+.125+.1875*(1-abs(dz+.125)/1.9)+.0625*(roll(i, dz) < .5), cz+dz+.25, "snow")
    for i in range(20):
        x = 3.3+i*.25
        for s in (-1, 1):
            if x > 7.2 or s < 0 and x < 4.3:
                continue
            h = .125+.5*roll(i, s, 5)
            y = arch(x, s*2.0)-.05
            m.part(x, y-h, cz+s*1.96-.03, x+.0625, y+.15, cz+s*1.96+.04, "ice_edge")

    # 桅杆后仰，破帆冻硬了，横杆上挂着冰凌。
    mast = lambda y: 11.2-.13*(y-1.5)
    y = 1.2
    while y < 8.4:
        r = .1875-.0125*(y-1.2)
        m.part(mast(y)-r, y, cz-r, mast(y)+r, y+.25, cz+r, "spruce")
        if roll(y, 4) < .2:
            m.part(mast(y)-r-PX, y, cz-r-PX, mast(y)+r+PX, y+.125, cz+r+PX, "rope")
        y += .25
    m.part(mast(8.4)-.06, 8.4, cz-.1, mast(8.4)+.12, 8.75, cz+.06, "spruce")
    battens = [3.6, 4.6, 5.6, 6.6, 7.6]
    for k, by in enumerate(battens):
        a, b = mast(by)-.5, mast(by)+2.7-.22*k
        stroke(m, [(a, by-.1, cz+.2), (b, by+.25, cz+.2)], .125, "wet_bamboo")
        for i in range(9):
            x = a+.2+i*.32
            h = .125+.45*roll(i, by, 5)
            if roll(i, by, 1) < .55 and x < b:
                m.part(x, by-.1+.35*(x-a)/(b-a)-h, cz+.2, x+.0625, by-.1+.35*(x-a)/(b-a), cz+.2625, "ice_edge")
    for k in range(4):
        y0, y1 = battens[k], battens[k+1]
        a, b = mast(y0)-.4, mast(y0)+2.55-.22*k
        n = round((b-a)/.25)
        for i in range(n):
            x = a+i*.25
            rise = .35*(i/n)
            tear = roll(i//2, k, 9)
            low = y0-.05+rise+(.62*tear if k == 0 or i > n-4 else 0)
            if k == 1 and i in (5, 6) or k == 0 and i > n-5:
                continue
            m.part(x, low, cz+.14, x+.25, y1-.1+rise, cz+.2, "linen" if (k+i) % 7 else "dune_fabric")
            if tear < .4:
                m.part(x, low, cz+.2, x+.25, low+.125, cz+.24, "frost")
    head = (mast(8.2), 8.2, cz)
    for end, sag in (((15.1, 4.3, cz), .5), ((7.6, gunwale(7.6)+.2, cz-half(7.6)), .35), ((7.6, gunwale(7.6)+.2, cz+half(7.6)), .35)):
        line(m, head, end, .0625, "rope", sag)
        for i in range(1, 9):
            t = i/9
            x, y, z = [p+(q-p)*t for p, q in zip(head, end)]
            y -= sag*4*t*(1-t)
            if roll(i, end[2], 2) < .6:
                m.part(x-.03, y-.125-.25*roll(i, 7), z-.03, x+.03, y, z+.03, "ice_edge")
    # 船头挂灯，甲板上搁着锚。
    m.part(15.1, 3.9, cz-.06, 15.75, 4.0, cz+.06, "cedar")
    lantern(m, 15.6, 3.2, cz, .7, "cedar")
    y = gunwale(13.2)-.3125
    m.part(12.9, y, cz+.2, 13.9, y+.125, cz+.32, "iron")
    m.part(12.9, y, cz-.1, 13.05, y+.16, cz+.62, "iron")

    # 舱里：灯、货箱和酒坛，前脸冻了一层冰。
    lantern(m, 6.0, 1.05, cz, 1.5, "cedar")
    for x, z, w, h, mat in ((5.9, 5.6, .8, .7, "spruce"), (6.8, 5.65, .7, .55, "oak"), (5.95, 5.7, .6, .5, "oak")):
        y = keel(x)+.25+(.7 if mat == "oak" and w == .6 else 0)
        m.part(x, y, z, x+w, y+h, z+w, mat)
        for a in (x+.06, x+w-.15):
            m.part(a, y-PX/2, z-PX, a+.09, y+h+PX, z+w+PX, "cedar")
    for x, z in ((3.0, 6.3), (3.1, 7.7), (5.3, 8.3)):
        jar(m, x, z, keel(x)+.25, .22, .55, "fired_clay", "burgundy")
    m.part(2.2, keel(2.8)+.2, cz-1.1, 2.9, keel(2.8)+.45, cz+1.1, "lake_ice")

    def shard(x, z, w, h, lean, mat="lake_ice", across=False):
        """翘起的冰板，一层层往外错。"""
        n = max(3, round(h/.1875))
        for i in range(n):
            t = i/n
            size = w*(1-.55*t)
            a, b = (x+lean*t*h, z) if not across else (x, z+lean*t*h)
            dx, dz = (.14, size/2) if not across else (size/2, .14)
            m.part(max(0, a-dx), i*h/n, max(0, b-dz), min(16, a+dx), (i+1)*h/n, min(13, b+dz), mat if i < n-1 else "ice_edge")
    for x, h, lean in ((2.4, .9, .5), (3.6, 1.35, .45), (4.7, .7, .7), (6.1, 1.0, .5), (7.4, .6, .6), (11.0, .8, .5), (12.1, 1.2, .35), (13.1, .7, .5)):
        w = side(x, .02) or half(x)*.7
        shard(x, cz+w+.38, 1.0+.5*roll(x, 1), h, lean, across=True)
    for x, h, lean in ((2.6, .8, -.5), (4.2, 1.1, -.4), (9.4, .9, -.5), (10.8, 1.25, -.4), (12.2, .8, -.5)):
        w = side(x, .02) or half(x)*.7
        shard(x, cz-w-.38, 1.0+.5*roll(x, 1), h, lean, across=True)
    for z, h in ((5.6, .8), (6.7, 1.3), (7.8, .9), (8.7, .6)):
        shard(1.05, z, 1.0, h, -.35)
    for x, z, h in ((13.4, 6.4, 1.2), (14.1, 7.3, 1.0), (13.0, 7.6, .8)):
        shard(x, z, .9, h, .25)
    # 岸边旧码头：栈板塌了一头，木牌写着“渡”。
    for x in (4.2, 6.8):
        for z, y1 in ((1.4, 1.9), (3.4, 1.35)):
            pole(m, x, z, 0 if z > 2 else 1, y1, .14, "spruce", None, [(y1-.375, .125, "rope")])
            m.part(x-.17, y1, z-.17, x+.17, y1+.09, z+.17, "snow")
    for x in (4.55, 6.45):
        stroke(m, [(x, .93, 1.1), (x, .4, 3.7)], .1875, "cedar")
    for i in range(6):
        z = 1.1+i*.44
        if i == 4:
            continue
        y = 1.15-.09*i-(.12 if i == 5 else 0)
        m.part(4.3-.1*(i % 2), y-.125, z, 6.7+.12*(i % 3), y, z+.375, "spruce" if i % 2 else "oak")
        if i % 3 != 2:
            m.part(4.5, y, z, 5.4+.3*i, y+.0625, z+.3, "snow")
    line(m, (4.2, 1.6, 3.4), (3.6, gunwale(3.6)+.25, cz-half(3.6)), .0625, "rope", .25)
    for x in (1.0, 2.75):
        pole(m, x, 1.6, 1, 3.5, .11, "cedar")
    m.part(.875, 2.0, 1.53, 2.875, 3.1875, 1.66, "spruce")
    m.part(1.0, 2.125, 1.66, 2.75, 3.0625, 1.72, "linen")
    glyph(m, "渡", 1.53, 2.25, 1.72, "black_wood")
    m.part(.5625, 3.5, 1.15, 3.1875, 3.625, 2.05, "cedar")
    m.part(.625, 3.625, 1.2, 3.125, 3.8125, 2.0, "snow")
    give_way(m)
    # 背坡的云杉只在每列最高的树叶上积雪。
    m.native_tree(13, 2, "beiyuan_6")
    crown = {}
    for (x, y, z), state in m.fixed.items():
        if state.startswith("minecraft:spruce_leaves["):
            crown[x, z] = max(y, crown.get((x, z), y))
    grow(m, "snow[layers=2]", [(x, y+1, z) for (x, z), y in crown.items()])
    grow(m, "stone", [(0, 1, 0), (9, 1, 0)])
    grow(m, "stone_slab", [(1, 1, 0), (15, 0, 12), (0, 0, 12)])
    grow(m, "snow[layers=2]", [(0, 2, 0), (9, 2, 0), (10, 1, 0)])
    m.approach(9.4, 0, 11.9)
    m.marks["bank"] = [5, 1, 0]
    return m


def disc(m, plane, u, v, r0, r1, w0, w1, mat, gap=None):
    """逐像素的圆环，r0 为 0 时是圆饼。plane 为 xy 时竖着，xz 时平放。gap(角度) 为真的地方缺一块。"""
    runs = []
    n = ceil(r1*16)
    for k in range(-n, n):
        h = (k+.5)/16
        if abs(h) >= r1:
            continue
        far, near = (r1*r1-h*h)**.5, max(0, r0*r0-h*h)**.5
        for a, b in ((-far, -near), (near, far)) if near else ((-far, far),):
            a, b = round((u+a)*16)/16, round((u+b)*16)/16
            if b <= a or gap and gap(degrees(atan2(h, (a+b)/2-u))):
                continue
            last = next((r for r in runs if r[0] == a and r[1] == b and r[3] == k), None)
            if last:
                last[3] = k+1
            else:
                runs.append([a, b, k, k+1])
    for a, b, k0, k1 in runs:
        c, d = v+k0/16, v+k1/16
        m.part(*((a, c, w0, b, d, w1) if plane == "xy" else (a, w0, c, b, w1, d)), mat)


def wheel(m, plane, u, v, r, w0, w1, spokes=10, missing=(), gap=None):
    """木轮：铁箍、轮圈、辐条和轮毂。"""
    disc(m, plane, u, v, r-.0625, r, w0, w1, "black_iron", gap)
    disc(m, plane, u, v, r-.3125, r-.0625, w0, w1, "wood_trim", gap)
    mid = (w0+w1)/2
    for i in range(spokes):
        if i in missing:
            continue
        a = 2*pi*i/spokes+.16
        ends = [(u+q*cos(a), v+q*sin(a)) for q in (.2, r-.28)]
        stroke(m, [(x, y, mid) if plane == "xy" else (x, mid, y) for x, y in ends], .125, "oak")
    disc(m, plane, u, v, 0, .28, w0-.125, w1+.125, "cedar")
    disc(m, plane, u, v, .2, .3, w1+.0625, w1+.1875, "rust")
    disc(m, plane, u, v, 0, .125, w1+.125, w1+.25, "black_iron")


def mound(m, cx, cz, rx, rz, h, mats, y=0, keep=None):
    """贴地结起来的一片壳，边缘薄、中间高，高低不匀。"""
    for i in range(floor((cx-rx)*4), ceil((cx+rx)*4)):
        for k in range(floor((cz-rz)*4), ceil((cz+rz)*4)):
            x, z = i/4, k/4
            d = ((x+.125-cx)/rx)**2+((z+.125-cz)/rz)**2
            if d >= 1 or x < 0 or z < 0 or x+.25 > m.w or z+.25 > m.d or keep and not keep(x, z):
                continue
            top = h*(1-d)**.7*(.55+.45*roll(i, k, 3))
            m.part(x, y, z, x+.25, y+max(.0625, top), z+.25, mats[0] if roll(i, k, 8) < .72 else mats[-1])


def halite(m, x, z, s, mat="salt_crystal", y=0):
    """盐是立方晶体，大小几块方晶互相咬在一起。"""
    m.part(x-s/2, y, z-s/2, x+s/2, y+s*.95, z+s/2, mat)
    for i, (dx, dz, k, up) in enumerate(((.55, .1, .55, 0), (-.35, .5, .62, 0), (.1, -.55, .48, 0), (.15, .12, .5, .8), (-.4, -.3, .36, .72))):
        q = s*k
        if q < .1:
            continue
        a, b = x+dx*s, z+dz*s
        lo = max(0, a-q/2), max(0, b-q/2)
        hi = min(m.w, a+q/2), min(m.d, b+q/2)
        if hi[0]-lo[0] > .06 and hi[1]-lo[1] > .06:
            m.part(lo[0], y+up*s, lo[1], hi[0], y+up*s+q, hi[1], mat if i % 3 else "salt_crust")


def bolt(m, x0, x1, y, z, r, mat):
    """一匹布，轴向东西，两头露出卷芯。"""
    k = r*.62
    m.part(x0, y, z-k, x1, y+2*r, z+k, mat)
    m.part(x0, y+r-k, z-r, x1, y+r+k, z+r, mat)
    for a, b in ((x0-PX, x0), (x1, x1+PX)):
        m.part(a, y+r-k*.7, z-k*.7, b, y+r+k*.7, z+k*.7, "linen")
        m.part(a-PX/2, y+r-.06, z-.06, b+PX/2, y+r+.06, z+.06, "cedar")
    c = x0+(x1-x0)*.3
    m.part(c, y-PX, z-k-PX, c+.0625, y+2*r+PX, z+k+PX, "rope")
    m.part(c, y+r-k, z-r-PX, c+.0625, y+r+k, z+r+PX, "rope")


def crate(m, x, y, z, w, h, d, mat="oak", lid=True):
    m.part(x+PX, y, z+PX, x+w-PX, y+h-(PX if lid else .125), z+d-PX, mat)
    for a in (x, x+w-.125):
        for b in (z, z+d-.125):
            m.part(a, y, b, a+.125, y+h, b+.125, "cedar")
    for c in (y, y+h-.125):
        for b in (z, z+d-.0625):
            m.part(x+.125, c, b, x+w-.125, c+.125, b+.0625, "cedar")
        for a in (x, x+w-.0625):
            m.part(a, c, z+.125, a+.0625, c+.125, z+d-.125, "cedar")


def salt_caravan():
    m = Model(15, 13, 37)
    pool = lambda x, z: x+z*1.1 > 23.4
    m.ground("salt_mirror", lambda x, z: -1 if pool(x, z) else 0)
    m.water(0, 0, 15, 13, -1, 0)

    # 车身：车头栽在地上，外侧轮子还在轴上，里侧轮子断了，整车往北歪。
    x0, x1, z0, z1, zc = 2.375, 8.625, 4.0, 7.2, 5.6
    tilt = .24
    bed = lambda x, z: 1.05-.115*(x-5.4)+tilt*(z-zc)
    for j in range(8):
        z = z0+j*.4
        for i in range(10):
            x = x0+i*.625
            if j == 6 and i in (7, 8) or j == 2 and i == 9:
                continue
            y = bed(x+.3, z+.2)
            m.part(x, y-.125, z, x+.625, y, z+.4-PX, "cedar" if (j+i//4) % 4 else "dark_oak")
    for z in (4.55, 6.65):
        for i in range(11):
            x = x0-.1+i*.6
            y = bed(x+.3, z)
            m.part(x, y-.4, z-.125, x+.6, y-.125, z+.125, "dark_oak")
    for x in (2.6, 4.0, 6.8, 8.2):
        for j in range(8):
            z = z0+j*.4
            y = bed(x, z+.2)
            m.part(x, y-.25, z, x+.1875, y-.125, z+.4, "dark_oak")
    # 两侧栏板，外侧中间掉了两块。
    for z, out in ((z0-.0625, -1), (z1, 1)):
        for i in range(10):
            x = x0+i*.625
            y = bed(x+.3, z)
            for k in range(3):
                if out > 0 and (i in (6, 7) and k or i == 8 and k == 2 or i == 5 and k == 2):
                    continue
                m.part(x, y-.05+k*.25, z-.0625, x+.625, y+.1875+k*.25, z+.0625, "cedar" if (i//3+k) % 3 else "wood_trim")
        for x in (2.4, 3.9, 5.4, 6.9, 8.4):
            y = bed(x, z)
            a, b = sorted((z+out*.03, z+out*.16))
            m.part(x, y-.35, a, x+.1875, y+.8, b, "dark_oak")
            m.part(x-PX, y+.3, a, x+.1875+PX, y+.4, b+(PX if out > 0 else 0), "rust")
    for j in range(8):
        z = z0+j*.4
        y = bed(x0, z)
        for k in range(3):
            if not (j > 5 and k == 2):
                m.part(x0-.0625, y+k*.25, z, x0+.0625, y+.21+k*.25, z+.4, "cedar" if k != 1 else "wood_trim")

    # 车轴和两只大轮。
    ax, ay = 5.1, 1.06
    line(m, (ax, ay-.7, z0-.1), (ax, ay, 8.1), .25, "dark_oak")
    wheel(m, "xy", ax, ay, 1.45, 7.6, 7.85, missing=(6,))
    m.part(ax-.09, ay-.09, 7.85, ax+.1, ay+.1, 8.15, "black_iron")
    wheel(m, "xz", 2.4, 10.4, 1.4, .0625, .3125, missing=(2, 3), gap=lambda a: 48 < a < 84)

    # 篷：五道弯木，北侧篷布还在，南侧撕开，垂着几条破边。
    span, rise = 1.62, 2.05
    norm = hypot(1, tilt)

    def arch(x, a, lift=0.0):
        u, v = span*cos(a), (rise+lift)*max(0, sin(a))**.8
        return zc+(u-v*tilt)/norm, bed(x, zc)+.35+(u*tilt+v)/norm
    for n, x in enumerate((2.5, 3.9, 5.3, 6.7, 8.2)):
        last = pi if n < 4 else pi*.62
        pts = [arch(x, last*i/16) for i in range(17)]
        stroke(m, [(x+.06, y, z) for z, y in pts], .125, "wet_bamboo")
    edge = lambda i: .62+.5*roll(i, 5)+(.9 if i in (6, 7) else 0)+(.35 if i > 8 else 0)
    for i in range(13):
        x = 2.5+i*.4375
        frac = ((x+.2-2.5) % 1.4)/1.4
        sag = -.16*sin(pi*frac)
        a = edge(i)
        while a < pi-.03:
            b = min(pi, a+.075)
            if not (i in (9, 10) and 1.6 < a < 1.95 or i == 3 and 2.2 < a < 2.4 or i == 12 and a < 1.5):
                (p, q), (r, s) = arch(x+.2, a, sag+.06), arch(x+.2, b, sag+.06)
                m.part(x, min(q, s)-PX/2, min(p, r)-PX/2, x+.4375, max(q, s)+PX/2, max(p, r)+PX/2,
                       "burgundy" if i in (0, 12) or i == 6 else "dune_fabric" if (i+int(a*3)) % 4 else "linen")
            a = b
        z, y = arch(x+.2, edge(i), sag+.06)
        if i % 3 != 2 and i < 11:
            drop = .3+.8*roll(i, 6)
            m.part(x+.06, y-drop, z-.03, x+.3125, y, z+.04, "dune_fabric" if i % 2 else "linen")

    # 车里没滑走的货。
    y = bed(3.2, 5.0)
    crate(m, 2.625, y, 4.3, 1.0, .8, 1.0)
    crate(m, 2.75, y+.8, 4.35, .75, .55, .8, "spruce")
    for k, (x, z, r, mat) in enumerate(((3.9, 4.5, .24, "indigo"), (3.95, 5.0, .22, "burgundy"), (3.85, 5.45, .23, "brass"), (4.0, 4.75, .22, "linen"))):
        bolt(m, x, x+1.9, bed(5, z)+(0 if k < 3 else .42), z, r, mat)
    for x, z, r, h, mat in ((6.4, 4.6, .3, .85, "fired_clay"), (7.1, 4.55, .26, .75, "slate"), (6.6, 5.4, .27, .8, "fired_clay"), (7.7, 4.8, .3, .85, "fired_clay")):
        jar(m, x, z, bed(x, z), r, h, mat, "linen")

    # 从破栏板滚下来的货，宝箱夹在中间。
    crate(m, 9.1875, 0, 9.1875, 1.0, .9, 1.0)
    crate(m, 7.1, 0, 9.0, .75, .6, .7, "spruce", False)
    m.part(7.2, .475, 9.1, 7.75, .56, 9.6, "brass")
    for x, z, r, h, mat in ((10.5, 8.5, .28, .8, "fired_clay"), (6.75, 8.55, .24, .66, "slate")):
        jar(m, x, z, 0, r, h, mat, "linen")
    bolt(m, 7.3, 8.9, .0, 10.2, .22, "burgundy")
    bolt(m, 7.0, 8.4, .0, 10.72, .2, "indigo")
    bolt(m, 7.6, 8.8, .36, 10.45, .19, "brass")
    for x, z in ((9.6, 11.3), (9.95, 11.5), (9.3, 11.55)):
        m.part(x, 0, z, x+.125, .0625, z+.125, "brass")
    # 倒扣的陶罐碎了一只。
    disc(m, "xz", 5.9, 10.9, .16, .28, 0, .22, "fired_clay", lambda a: -40 < a < 50)
    for x, z in ((6.4, 10.7), (6.3, 11.2), (6.65, 11.0)):
        m.part(x, 0, z, x+.19, .0625, z+.125, "fired_clay")

    # 车辕一根折了，铜铃和颈圈还拴在驼骨上。
    line(m, (8.5, bed(8.5, 4.6)-.2, 4.6), (13.0, .75, 4.35), .1875, "cedar")
    line(m, (8.5, bed(8.5, 6.6)-.2, 6.7), (10.1, .32, 7.0), .1875, "cedar")
    line(m, (10.5, .1, 7.15), (12.2, .1, 7.75), .1875, "cedar")

    # 驼骨：跪卧着死在辕里，脊突还高高立着。
    cz = 5.35
    spine = lambda x: 1.22+.22*sin(pi*max(0, min(1, (x-9.7)/3.6)))
    for i in range(11):
        x = 9.65+i*.3125
        y = spine(x)
        m.part(x, y-.125, cz-.11, x+.25, y+.09, cz+.12, "old_bone")
        m.part(x, y-.06, cz-.06, x+.375, y+.03, cz+.07, "bone_shade")
        up = .16+.46*sin(pi*i/10)**2
        m.part(x+.06, y+.09, cz-.04, x+.1875, y+.09+up, cz+.05, "old_bone")
        m.part(x+.03, y-.06, cz-.2, x+.16, y+.03, cz+.2, "bone_shade")
    for i in range(7):
        x = 10.45+i*.36
        y = spine(x)
        w = .78+.14*sin(pi*(i+1)/8)
        for s in (-1, 1):
            if s > 0 and i == 4:
                stroke(m, [(x, y, cz+.1), (x+.02, y-.12, cz+.5), (x+.05, y-.4, cz+.74)], .125, "old_bone")
                continue
            stroke(m, [(x, y, cz+s*.1), (x+.03, y-.1, cz+s*w*.62), (x+.08, y-.42, cz+s*w), (x+.12, y-.85, cz+s*w*.95), (x+.1, .1, cz+s*w*.6)], .125,
                   "old_bone" if (i+s) % 3 else "bone_shade")
    m.part(12.95, .12, cz-.12, 13.1, .95, cz+.12, "bone_shade")
    for s in (-1, 1):
        # 髋骨、后腿、肩胛和前腿。
        stroke(m, [(9.45, 1.0, cz+s*.42), (9.8, 1.4, cz+s*.3), (10.15, 1.18, cz+s*.14)], .1875, "old_bone")
        stroke(m, [(9.8, 1.05, cz+s*.42), (10.55, .3, cz+s*1.12)], .1875, "old_bone")
        stroke(m, [(10.6, .2, cz+s*1.16), (9.35, .12, cz+s*1.2)], .125, "old_bone")
        m.part(10.47, .15, cz+s*1.12-.13, 10.75, .42, cz+s*1.12+.13, "bone_shade")
        a, b = sorted((cz+s*.42, cz+s*.5))
        for k in range(4):
            m.part(12.55+k*.05, .72+k*.16, a, 12.95+k*.07, .88+k*.16, b, "old_bone")
        stroke(m, [(12.75, .75, cz+s*.52), (12.4, .28, cz+s*.82)], .1875, "old_bone")
        stroke(m, [(12.4, .16, cz+s*.86), (13.55, .1, cz+s*.98)], .125, "old_bone")
    stroke(m, [(9.7, 1.25, cz), (9.27, 1.03, cz), (8.85, .3, cz)], .125, "bone_shade")
    for i in range(4):
        m.part(9.2-i*.14, .95-i*.24, cz-.06, 9.34-i*.14, 1.12-i*.24, cz+.07, "bone_shade")
    neck = [(13.1, 1.22, cz), (13.6, .78, cz+.25), (13.95, .42, cz+.8), (13.95, .3, cz+1.45), (13.75, .28, cz+2.0)]
    stroke(m, neck, .125, "bone_shade")
    path_ = []
    for p, q in zip(neck, neck[1:]):
        n = round(hypot(*(b-a for a, b in zip(p, q)))/.26)
        path_ += [tuple(a+(b-a)*k/n for a, b in zip(p, q)) for k in range(n)]
    for i, (x, y, z) in enumerate(path_):
        m.part(x-.12, y-.1, z-.1, x+.12, y+.1, z+.1, "old_bone")
        m.part(x-.19, y-.03, z-.04, x+.19, y+.04, z+.05, "bone_shade")
    # 头骨侧躺，眼窝朝外。
    hx, hz = 13.1, 7.55
    m.part(hx+.15, 0, hz-.25, hx+.8, .5, hz+.25, "old_bone")
    m.part(hx+.3, .5, hz-.19, hx+.72, .59, hz+.19, "old_bone")
    m.part(hx-.3, .1, hz-.19, hx+.15, .4, hz+.19, "old_bone")
    m.part(hx-.62, .1, hz-.16, hx-.3, .32, hz+.16, "old_bone")
    m.part(hx-.72, .14, hz-.13, hx-.62, .28, hz+.13, "bone_shade")
    m.part(hx-.55, 0, hz-.14, hx+.3, .07, hz+.14, "bone_shade")
    for z in (hz+.25, hz-.25-PX):
        m.part(hx+.2, .22, z-.02, hx+.42, .42, z+PX+.02, "black_wood")
    for i in range(5):
        m.part(hx-.56+i*.12, .06, hz+.1, hx-.5+i*.12, .12, hz+.17, "salt_crystal")
    m.part(hx-.2, .1, hz-.21, hx-.12, .42, hz+.22, "burgundy")
    for x, z in ((13.55, 6.55), (13.7, 7.05)):
        m.part(x-.3, 0, z+.12, x-.06, .22, z+.36, "bronze_pat")
        m.part(x-.24, .22, z+.18, x-.12, .3, z+.3, "bronze_pat")

    # 歪杆上的旧商旗。
    stroke(m, [(1.35, 0, 2.3), (.95, 5.3, 1.95)], .1875, "cedar")
    m.part(.85, 4.95, 1.6, 1.05, 5.08, 2.35, "wood_trim")
    m.part(.8, 5.3, 1.8, 1.1, 5.55, 2.1, "bronze_pat")
    ribbon(m, 1.1, 5.1, 1.95, 1, 3.0, .8, "burgundy", .5, .32, True)
    ribbon(m, 1.05, 4.2, 1.95, 1, 1.7, .22, "brass", 1.6, .5, True)
    line(m, (1.05, 4.6, 2.05), (2.45, bed(2.45, 4.0)+.7, 4.0), .0625, "rope", .2)

    # 盐：从低的一侧往上爬，裹住车底、下轮和骨头。
    mound(m, 5.4, 3.9, 3.7, 1.1, .85, ("salt_crust", "salt_crystal"))
    mound(m, 8.7, 5.2, 1.0, 1.5, .55, ("salt_crust", "salt_crystal"))
    mound(m, 5.3, 7.75, 2.5, .8, .62, ("salt_crust", "salt_rose"))
    mound(m, 8.4, 7.1, .9, .8, .6, ("salt_crust", "salt_crystal"))
    mound(m, 2.2, 10.2, 1.9, 1.7, .26, ("salt_crust", "salt_crystal"), keep=lambda x, z: x+z < 13.2)
    mound(m, 11.4, 4.5, 2.6, 1.0, .5, ("salt_crust", "salt_crystal"))
    mound(m, 1.3, 2.3, .95, .9, .45, ("salt_crust", "salt_crystal"))
    mound(m, 13.8, 6.0, .8, 1.2, .24, ("salt_crust", "salt_rose"))
    for x, z, s, mat in ((3.1, 3.4, .75, "salt_crystal"), (4.5, 3.2, .95, "salt_crystal"), (6.0, 3.45, .7, "salt_rose"), (7.4, 3.3, .85, "salt_crystal"),
                         (8.9, 4.3, .6, "salt_crystal"), (6.35, 7.95, .45, "salt_crystal"), (3.75, 7.9, .5, "salt_rose"), (4.3, 8.15, .3, "salt_crystal"),
                         (1.3, 9.5, .5, "salt_crystal"), (1.7, 11.3, .36, "salt_rose"), (10.9, 4.0, .5, "salt_crystal"), (12.6, 4.0, .62, "salt_crystal"),
                         (14.2, 5.2, .5, "salt_rose"), (11.5, 6.7, .36, "salt_crystal"), (12.3, 9.0, .5, "salt_crystal"), (11.3, 10.2, .34, "salt_rose"),
                         (12.9, 8.6, .32, "salt_crystal"), (9.6, 12.4, .44, "salt_crystal"), (.7, 5.2, .55, "salt_crystal"), (.9, 1.6, .5, "salt_crystal"),
                         (11.6, 1.4, .6, "salt_crystal"), (12.2, 1.9, .4, "salt_rose"), (3.4, 1.1, .4, "salt_crystal")):
        halite(m, x, z, s, mat)
    # 晶簇也长在高处：车辕、篷顶和栏板边。
    for x, z, s in ((2.7, 7.2, .3), (4.3, 7.22, .22), (8.3, 7.2, .26), (2.45, 4.1, .34)):
        halite(m, x, z, s, "salt_crystal", bed(x, z)+.68)
    for i in range(26):
        x = 2.5+roll(i, 1, 2)*6
        z, y = z1+.1, bed(x, z1)-.04+(.1 if 5.3 < x < 8.3 else .5)*roll(i, 4)**1.6
        s = .14+.16*roll(i, 9)
        m.part(x, y, z-.06, x+s, y+s, z+s*.7, "salt_crystal" if i % 4 else "salt_rose")
        m.part(x+s*.6, y-s*.5, z-.06, x+s*1.2, y+s*.1, z+s*.45, "salt_crust")
    grow(m, "dead_bush", [(0, 0, 7), (10, 0, 2), (14, 0, 2)])
    m.approach(6.5, 0, 12.4)
    return m


def chain(m, points, mat="black_iron", *, link=.5, gap=.125, thick=.125):
    """一环横、一环竖的铁链，沿折线首尾相扣。"""
    spans = [hypot(*(b-a for a, b in zip(p, q))) for p, q in zip(points, points[1:])]
    total = sum(spans)
    pitch = link-thick*1.25
    n = max(1, round(total/pitch))

    def at(s):
        s = min(max(s, 0), total)
        for (p, q), span in zip(zip(points, points[1:]), spans):
            if s <= span+1e-6:
                return [a+(b-a)*s/span for a, b in zip(p, q)]
            s -= span
        return points[-1]
    for i in range(n):
        c = (i+.5)*total/n
        p, q = at(c-link/2+thick/2), at(c+link/2-thick/2)
        d = [b-a for a, b in zip(p, q)]
        run = hypot(d[0], d[2]) or 1e-6
        size = hypot(run, d[1])
        side = (-d[2]/run, 0, d[0]/run) if run > .02 else (0, 0, 1)
        up = (-d[0]*d[1]/run/size, run/size, -d[2]*d[1]/run/size) if run > .02 else (1, 0, 0)
        off = side if i % 2 else up
        rails = [[tuple(v+s*(gap+thick)/2*o for v, o in zip(e, off)) for e in (p, q)] for s in (-1, 1)]
        for a, b in rails:
            stroke(m, [a, b], thick, mat)
        for a, b in zip(*rails):
            stroke(m, [a, b], thick, mat)


def lava_chain_bridge():
    m = Model(16, 10, 38)

    def land(x, z):
        if 3 <= z <= 6 and x in (2, 13):
            return 0
        side = min(x, 15-x)
        if side <= 1 or side == 2 and roll(x, z, 3) < .75:
            return 0
        n = roll(x, z, 7)
        return -1-int(n*2.5) if side == 2 else -2-int(n*4) if side == 3 else -5-int(n*2.4) if side == 4 and n > .45 else -7
    m.ground("ash_ridge", land, bottom=-9)
    for (x, y, z), role in list(m.earth.items()):
        if 2 <= min(x, 15-x) <= 4 and y > -8:
            m.earth[x, y, z] = "basalt" if roll(x, z, 5) < .7 else "smooth_basalt"
        elif y <= -7:
            m.earth[x, y, z] = "magma_block" if roll(x, y, z) < .3 else "blackstone"
    # 熔岩面上结了几块壳，都是原版方块。
    for x, z, role in ((6, 1, "magma_block"), (7, 1, "blackstone"), (9, 3, "magma_block"), (6, 6, "blackstone"), (6, 7, "magma_block"), (9, 8, "blackstone"), (10, 8, "magma_block"), (8, 5, "magma_block")):
        m.earth[x, -7, z] = "blackstone"
        m.earth[x, -6, z] = role
    m.water(0, 0, 16, 10, -7, -5, "lava")
    # 施工时用这一格对齐天然熔岩的最上层，桥外的熔沟保持原貌。
    m.marks["lava"] = [7, max(y for _, y, _ in m.pools), 5]
    m.marks["far_end"] = [15, 0, 5]

    mid = 8.0
    deck = lambda x: .52-.36*(1-min(1, abs(x-mid)/4.6)**2)
    # 桥台：挑出沟沿的叠涩黑石，两级踏步。
    for s in (-1, 1):
        def span(a, b):
            return (a, b) if s < 0 else (16-b, 16-a)
        for k, (reach, low) in enumerate(((3.85, -.4375), (3.55, -.9375), (3.2, -1.5), (3.05, -2.25))):
            a, b = span(1.9 if k == 0 else 2.6, reach)
            z = 2.9+k*.12
            n = 5 if k % 2 else 4
            for i in range(n):
                lo, hi = z+(10-2*z)*i/n, z+(10-2*z)*(i+1)/n
                m.part(a, low, lo, b, low+(.4375 if k < 2 else .5 if k == 2 else .6875), hi-PX, "black_brick" if (i+k) % 3 else "void_tile_deep")
            m.part(a, low, z+.06, b, low+.5625 if k else low+.4375, 10-z-.06, "ash")
        a, b = span(2.1, 3.85)
        for i in range(4):
            m.part(a, 0, 3+i, b, .5, 4+i-PX, "black_brick" if i % 2 else "ash")
        m.part(*[v for v in (a, .5, 3)], b, .53, 7, "void_tile")
        a, b = span(1.55, 2.1)
        m.part(a, 0, 3.1, b, .25, 6.9, "black_brick")

        # 四根桥柱：须弥座、开缝里透着火光，顶上一对弯角。
        for z in (1.85, 8.15):
            x = 2.75 if s < 0 else 13.25
            for w, y0, y1, mat in ((.72, -.6, .3, "black_brick"), (.62, .3, .45, "void_tile_rim"), (.52, .45, .6, "black_brick"), (.6, .6, .72, "void_tile_rim")):
                m.part(x-w, y0, z-w, x+w, y1, z+w, mat)
            for i in range(9):
                y = .72+i*.4375
                w = .44 if i % 2 else .4
                m.part(x-w, y, z-w, x+w, y+.4375-PX, z+w, "black_brick" if i % 4 != 2 else "ash")
                m.part(x-.37, y+.4375-PX, z-.37, x+.37, y+.4375, z+.37, "void_tile_deep")
            for i in range(5):
                y = 1.45+i*.5
                for a, b in ((z-.47, z-.38), (z+.38, z+.47)):
                    m.part(x-.06, y, a, x+.07, y+.3125, b, "ember")
                    m.part(x-(.19 if i % 2 else -.06), y+.09, a, x+(.06 if i % 2 else .19), y+.1875, b, "ember")
            top = .72+9*.4375
            for w, h0, h1, mat in ((.5, 0, .14, "void_tile_rim"), (.58, .14, .34, "black_brick"), (.68, .34, .46, "void_tile_rim"),
                                   (.52, .46, .68, "void_tile"), (.36, .68, .88, "void_tile_deep"), (.2, .88, 1.06, "void_tile")):
                m.part(x-w, top+h0, z-w, x+w, top+h1, z+w, mat)
            for t in (-1, 1):
                horn = [(x, top+.24, z+t*.5), (x, top+.32, z+t*.95), (x, top+.62, z+t*1.2), (x, top+1.05, z+t*1.22), (x, top+1.4, z+t*1.02)]
                for k, (p, q) in enumerate(zip(horn, horn[1:])):
                    stroke(m, [p, q], (.3125, .25, .1875, .125)[k], "old_bone" if k else "bone_shade")
            m.part(x-.44-PX, top-1.0, z-.44-PX, x+.44+PX, top-.9, z+.44+PX, "rust")

        # 两柱之间的横额：兽面、小瓦檐和垂链。
        x = 2.75 if s < 0 else 13.25
        m.part(x-.2, 3.55, 2.2, x+.2, 3.9, 7.8, "black_wood")
        m.part(x-.16, 4.1, 2.2, x+.16, 4.35, 7.8, "black_wood")
        for z in (2.75, 3.5, 6.25, 7.0):
            m.part(x-.12, 3.9, z-.09, x+.12, 4.1, z+.09, "rust")
        for i in range(12):
            z = 2.3125+i*.45
            for k, (w, h) in enumerate(((.62, .0), (.42, .13), (.2, .26))):
                m.part(x-w, 4.4+h, z, x+w, 4.53+h, z+.45, "void_tile" if (i+k) % 4 else "void_tile_deep")
            m.part(x-.66, 4.36, z+.14, x+.66, 4.45, z+.3, "void_tile_rim")
        m.part(x-.14, 4.79, 2.35, x+.14, 4.98, 7.65, "void_tile_deep")
        for z in (2.4, 7.35):
            m.part(x-.1, 4.98, z, x+.1, 5.2, z+.25, "old_bone")
        for out in (-1, 1):
            f = lambda d0, y0, z0, d1, y1, z1, mat: m.part(min(x+out*d0, x+out*d1), y0, z0, max(x+out*d0, x+out*d1), y1, z1, mat)
            f(.2, 3.25, 4.35, .3, 4.3, 5.65, "black_iron")
            f(.3, 3.4, 4.5, .37, 4.15, 5.5, "rust")
            f(.37, 3.95, 4.45, .5, 4.1, 4.95, "black_iron")
            f(.37, 3.95, 5.05, .5, 4.1, 5.55, "black_iron")
            for z in (4.62, 5.2):
                f(.37, 3.76, z, .44, 3.93, z+.19, "ember")
            f(.37, 3.55, 4.87, .53, 3.8, 5.13, "black_iron")
            f(.37, 3.42, 4.55, .43, 3.52, 5.45, "black_wood")
            for z in (4.58, 4.8, 5.1, 5.32):
                f(.37, 3.3 if z in (4.58, 5.32) else 3.4, z, .46, 3.5, z+.1, "old_bone")

        # 背索锚在地里的石墩上。
        for z, t in ((1.85, 1), (8.15, 1)):
            a, b = span(.0625, .9)
            m.part(a, 0, z-.42, b, .35, z+.42, "black_brick")
            m.part(a+.1, .35, z-.3, b-.1, .5, z+.3, "ash")
            far = .5 if s < 0 else 15.5
            chain(m, [(x+s*.45, 4.2, z), (far, .5, z)])

        # 火盆立在踏步两旁。
        for z in (2.72, 7.28):
            a = 1.15 if s < 0 else 14.85
            for t in range(3):
                q = 2*pi*t/3+.5
                stroke(m, [(a+.24*cos(q), 0, z+.24*sin(q)), (a+.1*cos(q), .75, z+.1*sin(q))], .0625, "black_iron")
            for r, h0, h1 in ((.16, .7, .78), (.25, .78, .88), (.31, .88, 1.0)):
                disc(m, "xz", a, z, 0, r, h0, h1, "black_iron")
            disc(m, "xz", a, z, 0, .24, 1.0, 1.07, "ember")
            for dx, dz, h in ((-.1, .02, .3), (.06, -.08, .42), (.05, .1, .24)):
                m.part(a+dx-.05, 1.07, z+dz-.05, a+dx+.05, 1.07+h, z+dz+.05, "ember")

    # 主索两条，从柱身垂下来；桥面底下再兜两条。
    main = lambda x: 1.42+2.75*(abs(x-mid)/4.85)**2
    for z, zt in ((2.0, 3.15), (8.0, 6.85)):
        pts = []
        for i in range(21):
            x = 3.15+9.7*i/20
            pts.append((x, main(x), zt+(z-zt)*(abs(x-mid)/4.85)**2))
        chain(m, pts, link=.5625, gap=.125, thick=.125)
    for z in (3.75, 6.25):
        chain(m, [(3.5+i*.45, deck(3.5+i*.45)-.25, z) for i in range(21)], link=.5, gap=.0625)
    # 桥板：旧木板夹着铁板，有几块断了口。
    n = 20
    for i in range(n):
        x = 3.85+i*(8.3/n)
        y = deck(x+.2)
        a, b = 3.42+.1*roll(i, 1), 6.58-.1*roll(i, 2)
        if i % 5 == 2:
            m.part(x, y-.125, 3.3, x+.375, y, 6.7, "black_iron")
            for z in (3.45, 4.95, 6.45):
                m.part(x+.12, y, z, x+.25, y+PX/2, z+.12, "rust")
            continue
        if i in (8, 14):
            cut = 5.7 if i == 8 else 4.3
            for lo, hi in ((a, cut), (cut+.25, b)) if i == 8 else ((a, cut), (cut+.3, b)):
                m.part(x, y-.125, lo, x+.375, y, hi, "black_wood")
            continue
        m.part(x, y-.125, a, x+.375, y, b, "black_wood" if roll(i, 7) < .62 else "dark_oak")
    for x in (4.6, 6.3, 8.0, 9.7, 11.4):
        m.part(x-.09, deck(x)-.3, 3.05, x+.09, deck(x)-.125, 6.95, "black_iron")
    # 吊杆和扶手链，旧布条和符纸系在上头。
    for z, t in ((3.15, -1), (6.85, 1)):
        spots = [4.6, 5.45, 6.3, 7.15, 8.0, 8.85, 9.7, 10.55, 11.4]
        for i, x in enumerate(spots):
            y0, y1 = deck(x)-.2, main(x)-.05
            if i == 6 and t > 0:
                y0 = y1-.7
            zc = z+t*1.15*(abs(x-mid)/4.85)**2
            stroke(m, [(x, y0, z if not (i == 6 and t > 0) else zc), (x, y1, zc)], .0625, "black_iron")
            m.part(x-.09, deck(x)-.2, z-.09, x+.09, deck(x)-.08, z+.09, "rust")
        for a, b in zip([3.6]+spots, spots+[12.4]):
            line(m, (a, deck(a)+.92, z), (b, deck(b)+.92, z), .0625, "rust", .1)
        for i, x in enumerate((4.95, 5.85, 7.5, 9.2, 10.2, 11.0)):
            y = deck(x)+.86
            if (i+t) % 2:
                m.part(x-.09, y-.5, z-.02, x+.1, y, z+.03, "paper")
                m.part(x-.02, y-.42, z-.04, x+.03, y-.1, z+.05, "burgundy")
                m.part(x-.06, y-.3, z-.04, x+.07, y-.25, z+.05, "burgundy")
            else:
                m.part(x-.06, y-.62, z-.02, x+.07, y, z+.03, "burgundy")
                m.part(x-.03, y-.78, z-.02, x+.03, y-.62, z+.03, "burgundy")
    m.approach(.7, 0, 5)
    return m


def crystal(m, base, tip, r, *, bud=.3, phase=0):
    """六棱晶柱，朝 tip 斜着长。左面亮、右面暗，棱上一线透光，尖上收成锥。"""
    n = round((tip[1]-base[1])*8)
    last = None
    for i in range(n):
        t = (i+.5)/n
        x, y, z = [a+(b-a)*t for a, b in zip(base, tip)]
        k = r*(.9+.1*min(1, t*4)) if t < 1-bud else r*max(.12, (1-t)/bud)
        y0, y1 = base[1]+i/8, base[1]+(i+1)/8
        faces = ((-1, -.62, "crystal_face"), (-.62, -.18, "crystal_mid" if phase else "crystal_face"), (-.18, .42, "crystal_face" if phase else "crystal_mid"),
                 (.42, .74, "crystal_dark"), (.74, 1, "crystal_dark"))
        for a, b, mat in faces:
            c = min(abs(a), abs(b)) if a*b > 0 else 0
            depth = k*min(.87, (1-c)*1.7)
            box = [x+a*k, y0, z-depth, x+b*k, y1, z+depth]
            box[0], box[2], box[3], box[5] = max(0, box[0]), max(0, box[2]), min(m.w, box[3]), min(m.d, box[5])
            if box[3]-box[0] > .04 and box[5]-box[2] > .04:
                m.part(*box, "crystal_lit" if t > .965 else mat)
        # 透光的棱线。
        for a, side in ((-.62, 1), (.42, 1), (-.4, -1)):
            depth = k*min(.87, (1-abs(a))*1.7)
            e = z+side*(depth+.03)
            if k > .18 and .06 < x+a*k < m.w-.06 and .04 < e < m.d-.04 and roll(i//5, a, phase) < .8:
                m.part(x+a*k-.03, y0, e-.03, x+a*k+.03, y1, e+.03, "crystal_lit")


def crystal_shrine():
    m = Model(14, 14, 39)
    m.ground("crystal_rift", lambda x, z: 1 if z == 0 and x >= 6 or z == 1 and x >= 9 or x == 13 and z <= 4 else 0)
    # 三根大晶从庙后顶出来，屋面和后墙给它们让开。
    big = (((8.7, 0, 3.6), (11.3, 12.2, 1.9), 1.1), ((6.3, 0, 3.4), (4.7, 10.2, 2.6), .82), ((10.9, 0, 4.6), (13.1, 7.4, 5.0), .62), ((9.0, 1, 5.1), (8.1, 10.4, 7.5), .66))

    def struck(x, y, z, pad=.12):
        for a, b, r in big:
            t = (y-a[1])/(b[1]-a[1])
            if 0 <= t < .98:
                k = r if t < .7 else r*(1-t)/.3
                if hypot(x-a[0]-(b[0]-a[0])*t, z-a[2]-(b[2]-a[2])*t) < k+pad:
                    return True
        return False
    for i, (a, b, r) in enumerate(big):
        crystal(m, a, b, r, phase=i % 2)

    # 石台一格高，压边石，南面三级窄踏步。
    m.fill(2, 0, 3, 12, 1, 11, "black_brick", alternate="ash")
    m.part(1.875, .75, 2.9375, 12.125, 1.0, 11.125, "void_tile_rim")
    for i in range(10):
        for k in range(8):
            if not (i, k) in ((2, 6), (7, 7), (8, 2)):
                m.part(2+i+PX/2, .97, 3+k+PX/2, 3+i-PX, 1.0, 4+k-PX, "ash" if roll(i, k, 6) < .3 else "dark_stone")
    for i in range(2):
        m.part(5.5, 0, 11.125+.4375*(1-i), 8.5, .3333*(i+1), 11.125+.4375*(2-i), "dark_stone")
        for x in (5.25, 8.5):
            m.part(x, 0, 11.125, x+.25, .72-.3*(1-i), 11.125+.4375*(i+1) if i == 0 else 12.0, "void_tile_rim")

    floor_, top = 1.0, 4.75
    px = (3.6, 5.6, 8.4, 10.4)
    zf, zb = 8.0, 4.4
    for x in px:
        for z in (zf, zb):
            if z == zb and struck(x, 2.5, z, .1):
                continue
            pole(m, x, z, floor_, top if not struck(x, 4.4, z, .1) else 3.1, .2, "lacquer", "void_tile_rim", [(1.6, .09, "bronze_pat")])
    pole(m, 3.6, 6.2, floor_, top, .2, "lacquer", "void_tile_rim")
    beam(m, (3.1, zf), (10.9, zf), 4.45, "lacquer", .3125)
    beam(m, (3.6, zb-.3), (3.6, zf+.4), 4.45, "lacquer", .3125)
    pole(m, 10.4, 6.2, floor_, top, .2, "lacquer", "void_tile_rim")
    beam(m, (10.4, 5.2), (10.4, zf+.4), 4.45, "lacquer", .3125)
    beam(m, (5.6, zb), (5.6, zf), 4.45, "lacquer", .3125)
    beam(m, (3.1, zb), (6.0, zb), 4.45, "lacquer", .3125)
    m.part(5.75, 4.0, zf-.09, 8.25, 4.45, zf+.09, "lacquer_trim")
    for x in px:
        for dz in (.32,):
            m.part(x-.28, 4.78, zf-.45, x+.28, 4.95, zf+.45, "lacquer_trim")
            m.part(x-.12, 4.62, zf+.1, x+.12, 4.8, zf+dz+.3, "bronze_pat")

    # 山墙和后墙：下半砖、上半抹灰，被晶体撑出缺口。
    def wall(axis, at, a, b, ragged):
        u = a
        while u < b-.01:
            w = min(.4375, b-u)
            for k in range(9):
                y0 = floor_+k*.4
                y1 = min(y0+.4, 4.45)
                x, z = (u+w/2, at) if axis == "x" else (at, u+w/2)
                if y0 > 4.4 or struck(x, (y0+y1)/2, z, .16) or ragged(u, y0):
                    continue
                low = k < 3
                d = .14 if low else .1
                mat = ("black_brick" if (k+int(u*3)) % 3 else "ash") if low else "winter_plaster"
                e = w-(PX if low else 0)
                if axis == "x":
                    m.part(u, y0, at-d, u+e, y1-(PX if low else 0), at+d, mat)
                    if low:
                        m.part(u, y0, at-.08, u+w, y1, at+.08, "basalt")
                else:
                    m.part(at-d, y0, u, at+d, y1-(PX if low else 0), u+e, mat)
                    if low:
                        m.part(at-.08, y0, u, at+.08, y1, u+w, "basalt")
            u += w
    wall("z", 3.6, zb, zf, lambda u, y: False)
    wall("x", zb, 3.7, 10.4, lambda u, y: u > 6 and y > 2.4+1.4*roll(u, 3) or u > 9.3 and y > 1.5)
    wall("z", 10.4, 5.4, zf, lambda u, y: y > 1.6+(u-5.2)*1.35+.5*roll(u, 4))

    # 前檐：左边一扇格子门还在，右边那扇歪倒在台上。
    for a, b in ((3.8, 5.4), (8.6, 10.2)):
        m.part(a, floor_, zf-.08, b, 1.9, zf+.08, "lacquer")
        for c in (a+.1, (a+b)/2+.05):
            m.part(c, 1.15, zf+.08, c+(b-a)/2-.16, 1.75, zf+.11, "lacquer_trim")
        broken = a > 6
        for i in range(8):
            u = a+(b-a)*(i+.5)/8
            m.part(u-.03, 1.9, zf-.03, u+.03, 4.0 if not broken else 2.3+1.5*roll(i, 11), zf+.03, "wood_trim")
        for i in range(8):
            y = 2.1+i*.25
            if not broken:
                m.part(a, y, zf-.025, b, y+.05, zf+.035, "wood_trim")
            elif i < 3:
                m.part(a, y, zf-.025, b-.25*i, y+.05, zf+.035, "wood_trim")
        m.part(a, 4.0, zf-.09, b, 4.12, zf+.09, "lacquer")
        if not broken:
            m.part(a, 1.95, zf-.06, b, 4.0, zf-.03, "paper")
    for x in (9.0, 10.6):
        m.part(x, 1.0, 8.9, x+.125, 1.12, 10.7, "lacquer")
    for z in (8.9, 9.7, 10.58):
        m.part(9.0, 1.0, z, 10.72, 1.12, z+.125, "lacquer")
    for i in range(6):
        m.part(9.25+i*.24, 1.02, 9.0, 9.3+i*.24, 1.08, 10.6, "wood_trim")
    for i in range(6):
        m.part(9.1, 1.02, 9.1+i*.25, 10.65, 1.08, 9.15+i*.25, "wood_trim")

    # 匾只剩一头挂着。
    for i in range(15):
        x = 5.95+i*.14
        y = 3.62-i*.03
        m.part(x, y, zf+.12, x+.14, y+.98, zf+.22, "black_wood")
        m.part(x, y, zf+.12, x+.14, y+.08, zf+.26, "bronze_pat")
        m.part(x, y+.9, zf+.12, x+.14, y+.98, zf+.26, "bronze_pat")
    glyph(m, "山", 6.2, 3.7, zf+.22, "brass")
    glyph(m, "神", 7.1, 3.5, zf+.22, "brass")
    line(m, (6.05, 4.5, zf+.15), (6.05, 4.8, zf+.15), .0625, "black_iron")

    # 屋面：四角起翘的黑瓦顶，晶体穿过的地方瓦全掀了。
    rz, half, wide = 6.2, 3.4, 5.3

    def cover(x, z):
        d, e = abs(z-rz)/half, abs(x-7)/wide
        if d > 1 or e > 1:
            return None
        lift = max(0, e-.55)/.45
        y = 4.7+2.35*(1-d)**1.3+.62*lift**2*(.35+.65*d)
        if d < .3:
            y = max(y, 4.7+2.35*.7**1.3+.05)
        return None if struck(x, y, z, .3) or struck(x, y-.5, z, .2) else y
    rows = roof(m, (7-5.25, rz-3.25), (21, 13), cover, ("void_tile", "void_tile_deep", "void_tile_rim"), "x")
    for a, b in ((2.0, 6.2), (9.9, 12.0)):
        x = a
        while x < b-.01:
            e = min(b, x+.5)
            if not struck((x+e)/2, 7.0, rz, .3):
                up = .5*max(0, abs((x+e)/2-7)/wide-.55)**2/.2
                m.part(x, 6.7+up, rz-.22, e, 7.12+up, rz+.22, "void_tile_deep")
                m.part(x, 7.12+up, rz-.14, e, 7.3+up, rz+.14, "void_tile_rim")
            x = e
    for x, s in ((2.0, -1), (12.0, 1)):
        for k in range(4):
            a, b = sorted((x-s*.3+s*k*.02, x+s*(.05+k*.06)))
            m.part(a, 7.1+k*.22, rz-.16+k*.02, b, 7.32+k*.22, rz+.16-k*.02, "void_tile_rim" if k < 3 else "bronze_pat")

    def under(x, z):
        """这一格瓦面的底，檩条和灯绳都顶到这里。"""
        i, j = floor((x-1.75)/.5), floor((z-2.95)/.5)
        if (i, j) not in rows:
            return None
        return min([rows[i, j]-.3]+[rows[n]-.14 for n in ((i-1, j), (i+1, j), (i, j-1), (i, j+1)) if n in rows])

    def low(x, z, r=.1):
        found = [under(x, z-r), under(x, z+r)]
        return None if None in found else min(found)
    # 梁架：五道檩托着瓦面，檩压在短梁上，短梁由瓜柱立在下面的大梁上。
    for z in (zb, 5.2, rz, 7.2, zf):
        for i in range(21):
            x = 1.75+i*.5
            u = low(x+.25, z)
            if u and not struck(x+.25, u, z, .2):
                m.part(max(x, 1.8), u-.25, z-.125, min(x+.5, 12.2), u+.04, z+.125, "lacquer")
    for x in (3.6, 5.6, 10.4):
        u, peak = low(x, 7.2), low(x, rz)
        if u:
            for z in (5.2, 7.2):
                if not struck(x, 5, z, .15):
                    m.part(x-.16, top, z-.16, x+.16, top+.12, z+.16, "bronze_pat")
                    m.part(x-.11, top, z-.11, x+.11, u-.2, z+.11, "lacquer")
            m.part(x-.13, u-.48, 4.95 if not struck(x, u, 5.2, .15) else 5.7, x+.13, u-.24, 7.45, "lacquer")
        if peak:
            m.part(x-.11, u-.24 if u else top, rz-.11, x+.11, peak-.2, rz+.11, "lacquer")
    # 山尖用灰泥封到瓦底，外面压一道顺着屋面走的博风板。
    for x in (3.6, 10.4):
        for i in range(18):
            z = zb+i*.2
            u = low(x, z+.1, .09)
            if u and u > top+.05 and not struck(x, (u+top)/2, z+.1, .16):
                m.part(x-.07, top-.02, z, x+.07, u+.03, z+.2, "winter_plaster")
    for face, x in ((1.6875, 2.0), (12.1875, 12.0)):
        for i in range(52):
            z = rz-3.25+i*.125
            y = cover(x, z+.0625)
            if y:
                m.part(face, y-.44, z, face+.125, y-.04, z+.125, "lacquer")
        if cover(x, rz):
            m.part(face-.03, 6.1, rz-.16, face+.155, 6.62, rz+.16, "bronze_pat")
            m.part(face-.03, 5.92, rz-.08, face+.155, 6.1, rz+.08, "bronze_pat")
    # 檐下一排飞椽。
    for i in range(21):
        x = 2.0+i*.5
        for z in (3.2, 3.7, 8.7, 9.2):
            u = under(x, z)
            if u:
                m.part(x-.0625, u-.1, z-.25, x+.0625, u+.03, z+.25, "lacquer_trim")
    for x, z in ((2.1, 9.2), (11.9, 9.2)):
        u = under(x, z)
        m.part(x-.03, u-.35, z-.03, x+.03, u+.03, z+.03, "black_iron")
        m.part(x-.12, u-.62, z-.12, x+.12, u-.34, z+.12, "bronze_pat")
        m.part(x-.05, u-.74, z-.05, x+.05, u-.62, z+.05, "black_iron")

    # 神像坐在石座上，头和肩已经结了晶。
    sx, sz = 6.9, 5.35
    m.part(sx-.85, 1, sz-.55, sx+.75, 1.3, sz+.6, "black_brick")
    m.part(sx-.75, 1.3, sz-.5, sx+.65, 1.45, sz+.52, "void_tile_rim")
    for w, d, y0, y1, mat in ((.68, .45, 1.45, 1.85, "burgundy"), (.56, .38, 1.85, 2.35, "burgundy"), (.62, .34, 2.35, 2.75, "pagoda_ochre"), (.5, .3, 2.75, 2.92, "pagoda_ochre")):
        m.part(sx-w-.05, y0, sz-d, sx+w-.05, y1, sz+d, mat)
    m.part(sx-.13, 1.5, sz+.34, sx+.03, 2.7, sz+.47, "brass")
    for x in (sx-.72, sx+.44):
        m.part(x, 1.95, sz, x+.2, 2.6, sz+.5, "burgundy")
    m.part(sx-.35, 1.95, sz+.38, sx+.25, 2.15, sz+.56, "old_bone")
    m.part(sx-.28, 2.92, sz-.24, sx+.18, 3.46, sz+.24, "old_bone")
    m.part(sx-.33, 3.4, sz-.28, sx+.23, 3.62, sz+.28, "black_wood")
    m.part(sx-.2, 3.62, sz-.15, sx+.1, 3.78, sz+.15, "bronze_pat")
    for x in (sx-.22, sx+.03):
        m.part(x, 3.26, sz+.24, x+.125, 3.3125, sz+.28, "black_wood")
        m.part(x, 3.13, sz+.24, x+.125, 3.19, sz+.26, "bone_shade")
    m.part(sx-.08, 3.06, sz+.24, sx-.02, 3.25, sz+.3, "old_bone")
    m.part(sx-.18, 2.98, sz+.24, sx+.08, 3.04, sz+.29, "black_wood")
    for k, w in enumerate((.12, .1, .07, .04)):
        m.part(sx-.05-w, 2.86-k*.125, sz+.24+k*.03, sx-.05+w, 2.985-k*.125, sz+.34+k*.03, "black_wood")
    for x, y, z, h, r, lean in ((sx+.14, 3.15, sz+.1, 1.0, .125, .22), (sx+.26, 3.0, sz-.06, .75, .1, .4), (sx-.02, 3.5, sz-.08, .8, .09, -.08), (sx+.46, 2.65, sz+.06, .95, .14, .3),
                                (sx+.62, 2.5, sz-.1, .6, .1, .5), (sx+.3, 2.75, sz+.22, .45, .08, .12), (sx-.52, 2.7, sz-.05, .5, .09, -.35), (sx+.5, 1.9, sz+.42, .5, .1, .3), (sx+.66, 1.4, sz+.3, .5, .11, .3)):
        n = round(h*8)
        for i in range(n):
            t = i/n
            c, w = x+lean*t*h, r if t < .6 else r*(1-t)/.4+.02
            m.part(c-w, y+i/8, z-w, c+w*.2, y+(i+1)/8, z+w, "crystal_lit" if i == n-1 else "crystal_face")
            m.part(c+w*.2, y+i/8, z-w*.8, c+w, y+(i+1)/8, z+w*.8, "crystal_mid")

    # 供桌底下压着宝箱，桌上香炉、残烛和一盘干果。
    m.part(5.4, 2.0, 5.98, 7.95, 2.125, 7.05, "lacquer")
    for x in (5.4, 7.8):
        for z in (6.02, 6.87):
            m.part(x, 1, z, x+.15, 2.0, z+.15, "lacquer")
    for x in (5.4, 7.55):
        m.part(x, 1.55 if x < 6 else 1.8, 7.02, x+.42, 2.14, 7.07, "burgundy")
    for r, h0, h1 in ((.1, 2.125, 2.2), (.17, 2.2, 2.32), (.2, 2.32, 2.4)):
        disc(m, "xz", 6.7, 6.6, 0, r, h0, h1, "bronze_pat")
    for x, h in ((5.8, .32), (7.55, .22)):
        m.part(x-.09, 2.125, 6.5, x+.09, 2.18, 6.68, "bronze_pat")
        m.part(x-.05, 2.18, 6.54, x+.05, 2.18+h, 6.64, "burgundy")
        m.part(x-.03, 2.18+h, 6.56, x+.03, 2.27+h, 6.62, "warm")
    m.part(6.05, 2.125, 6.42, 6.4, 2.18, 6.78, "white")
    for x, z in ((6.1, 6.48), (6.24, 6.5), (6.16, 6.62)):
        m.part(x, 2.18, z, x+.11, 2.28, z+.11, "burgundy")
    for x in (6.3, 7.4):
        disc(m, "xz", x, 9.1, 0, .32, 1.0, 1.14, "straw")
        disc(m, "xz", x, 9.1, .2, .26, 1.14, 1.17, "wood_trim")
    for x in (4.4, 9.5):
        lantern(m, x, 3.2, zf+.75, under(x, zf+.75)+.03-3.2, "black_wood", "warm" if x < 6 else "linen")

    # 台前石灯，一盏立着一盏倒了。
    lx, lz = 3.9, 12.2
    for w, y0, y1, mat in ((.36, 0, .2, "black_brick"), (.16, .2, 1.05, "dark_stone"), (.3, 1.05, 1.2, "void_tile_rim"), (.2, 1.2, 1.6, "warm"), (.4, 1.6, 1.75, "void_tile"), (.26, 1.75, 1.92, "void_tile_deep"), (.1, 1.92, 2.08, "void_tile_rim")):
        m.part(lx-w, y0, lz-w, lx+w, y1, lz+w, mat)
    for dx in (-.24, .16):
        for dz in (-.24, .16):
            m.part(lx+dx, 1.2, lz+dz, lx+dx+.08, 1.6, lz+dz+.08, "dark_stone")
    m.part(9.3, 0, 11.85, 10.02, .2, 12.55, "black_brick")
    m.part(10.05, 0, 12.05, 10.85, .32, 12.37, "dark_stone")
    m.part(11.0, 0, 11.85, 11.12, .6, 12.5, "void_tile_rim")
    m.part(11.12, .06, 11.98, 11.5, .46, 12.38, "dark_stone")
    m.part(11.55, 0, 11.75, 11.7, .78, 12.6, "void_tile")

    # 地上的晶簇用原版紫水晶，庙后两簇下方铺实底。
    m.fix("amethyst_block", 8, 0, 1)
    m.fix("amethyst_block", 9, 1, 0)
    for x, y, z in ((9, 0, 2), (8, 0, 2), (9, 0, 1), (10, 0, 2), (6, 0, 2), (5, 0, 2), (6, 0, 1), (12, 0, 4), (12, 0, 5), (10, 1, 2), (8, 1, 1)):
        if not any(p[0] < x+1 and p[3] > x and p[1] < y+1 and p[4] > y and p[2] < z+1 and p[5] > z and p[6] not in ("crystal_face", "crystal_dark", "crystal_lit", "crystal_mid") for p in m.parts):
            m.fix("amethyst_block" if roll(x, z, 2) < .6 else "budding_amethyst", x, y, z)
    give_way(m)
    grow(m, "amethyst_cluster[facing=up]", [(x, 0, z) for x, z in ((7, 2), (11, 2), (4, 2), (12, 7), (1, 4), (12, 10), (12, 12), (2, 12))] + [(9, 1, 1), (12, 1, 5), (10, 1, 0), (13, 1, 2), (9, 2, 0), (5, 1, 2)])
    grow(m, "large_amethyst_bud[facing=up]", [(x, 0, z) for x, z in ((12, 6), (3, 2), (1, 7), (11, 11), (13, 9), (8, 12))] + [(11, 1, 1), (7, 1, 0), (11, 1, 7), (12, 1, 3)])
    grow(m, "medium_amethyst_bud[facing=up]", [(x, 0, z) for x, z in ((1, 2), (13, 6), (1, 10), (13, 12), (0, 8), (5, 13))] + [(13, 1, 0), (2, 1, 9), (11, 1, 5)])
    m.approach(7, 0, 13.3)
    return m
