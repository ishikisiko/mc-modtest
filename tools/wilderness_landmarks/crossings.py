"""风雨廊桥和官道上的州界碑亭。"""
from .carpentry import Gable, lattice, masonry
from .frontier import disc, give_way, grow
from .geometry import Model
from .joinery import BIG, PX, blotch, boards, glyph, jar, lantern, line, pole, roll, stroke
from .pavilions import rocks, roof

GREY = ("grey_tile", "grey_tile_deep", "grey_tile_rim")
RAIN = ("rain_tile", "rain_tile_deep", "rain_tile_cap")


def tier(m, cx, cz, half, inner, base, rise, palette, *, lift=.35, curve=1.35, rim=None, under=None):
    """方亭的一层攒尖或腰檐，四角起翘。inner 之内留空，给上一层的亭身。返回查瓦面高度的函数。"""
    n = round(half*4)

    def height(x, z):
        u, v = abs(x-cx), abs(z-cz)
        r = max(u, v)
        if r < inner or r > half:
            return None
        t = (half-r)/(half-inner)
        corner = min(u, v)/half
        return base+rise*t**curve+lift*max(0, corner-.45)**2/.3*(1-t)
    rows = roof(m, (cx-half, cz-half), (n, n), height, palette)
    for (i, j), y in rows.items():
        x, z = cx-half+i*.5, cz-half+j*.5
        if rim:
            for on, box in ((i == 0, (x, z, x+PX*1.5, z+.5)), (i == n-1, (x+.5-PX*1.5, z, x+.5, z+.5)),
                            (j == 0, (x, z, x+.5, z+PX*1.5)), (j == n-1, (x, z+.5-PX*1.5, x+.5, z+.5))):
                if on:
                    m.part(box[0], y-.2, box[1], box[2], y-PX, box[3], rim, True)
        # 四条戗脊压着筒瓦。
        if min(i, n-1-i) == min(j, n-1-j):
            m.part(x+.12, y-PX, z+.12, x+.38, y+.2, z+.38, palette[1], True)
            m.part(x+.17, y+.2, z+.17, x+.33, y+.27, z+.33, palette[2], True)
    # 翼角挑出去的尖。
    for i, j, sx, sz in ((0, 0, -1, -1), (n-1, 0, 1, -1), (0, n-1, -1, 1), (n-1, n-1, 1, 1)):
        y = rows[i, j]
        x, z = cx+sx*(half-.25), cz+sz*(half-.25)
        for k in range(3):
            c, d = x+sx*(.04+k*.07), z+sz*(.04+k*.07)
            m.part(c-.09, y+.06+k*.1, d-.09, c+.09, y+.2+k*.12, d+.09, palette[2] if k < 2 else rim or palette[2], True)
    if under:
        # 檐下一圈椽头。
        for k in range(1, n):
            p = -half+k*.5
            for side in (-1, 1):
                for flat in (0, 1):
                    i, j = (k, 0 if side < 0 else n-1) if not flat else (0 if side < 0 else n-1, k)
                    y = min(rows[i, j], rows[(i-1, j) if not flat else (i, j-1)])-.3
                    a, b = sorted((side*(half-.08), side*(half-.62)))
                    box = (cx+p-PX, cz+a, cx+p+PX, cz+b) if not flat else (cx+a, cz+p-PX, cx+b, cz+p+PX)
                    m.part(box[0], y-.1, box[1], box[2], y+.05, box[3], under)
    return lambda x, z: rows.get((int((x-cx+half)*2+1e-6), int((z-cz+half)*2+1e-6)))


def ring(m, cx, cz, half, y0, y1, thick, mat):
    """一圈方框枋子，四边首尾相接。"""
    r = thick/2
    for s in (-1, 1):
        m.part(cx-half-r, y0, cz+s*half-r, cx+half+r, y1, cz+s*half+r, mat)
        m.part(cx+s*half-r, y0, cz-half-r, cx+s*half+r, y1, cz+half+r, mat)


def covered_bridge():
    """南疆、灵岳：石墩上叠木挑梁，桥面整个罩着瓦廊，中间升起三重檐的亭子。"""
    m = Model(16, 12, 65)
    cx, cz = 8, 6
    bed = lambda x, z: 1 if x < 3 or x > 12 else (-1 if x in (3, 12) else -2 if x in (4, 11) else -3)
    m.ground("rainforest", bed, bottom=-4)
    m.water(3, 0, 13, 12, -3, 0)
    stone = ("mossstone", "pagoda_stone", "cobble")
    deck = 3
    # 两岸桥台和踏步。
    for side in (-1, 1):
        far = lambda a, b: sorted((cx+side*a, cx+side*b))
        a, b = far(4.75, 6)
        m.part(a, -3, 3.3, b, .9, 8.7, "slate")
        masonry(m, "x", 3.3, a, b, -1.6, lambda x: .95, .3, stone, "slate", course=.36)
        masonry(m, "x", 8.7, a, b, -1.6, lambda x: .95, .3, stone, "slate", course=.36)
        masonry(m, "z", cx+side*4.75, 3.2, 8.8, -1.6, lambda x: .95, .3, stone, "slate", course=.36)
        p, q = far(4.55, 6)
        m.part(p, .9375, 3.1, q, 1.125, 8.9, "pagoda_stone_cap")
        a, b = far(5.6, 6.1)
        m.part(a, 1.1, 3.3, b, 2.72, 8.7, "slate")
        masonry(m, "z", cx+side*5.6, 3.3, 8.7, 1.1, lambda x: 2.7, .36, stone, "slate", course=.32)
        for k in range(4):
            a, b = far(6, 6.45+.5*(3-k))
            m.part(a, 1+.5*k, 3.95, b, 1.5+.5*k, 8.05, "pagoda_stone" if k % 2 else "mossstone")
            c, d = far(6+.5*(3-k), 6.5+.5*(3-k))
            m.part(c, 1.5+.5*k-.1, 3.9, d, 1.5+.5*k, 8.1, "pagoda_stone_cap")
        for z in (3.6, 8.4):
            for k in range(4):
                a, b = far(6+.5*(3-k), 6.5+.5*(3-k))
                m.part(a, 1, z-.3, b, 1.75+.5*k, z+.3, "mossstone")
                m.part(a, 1.75+.5*k, z-.34, b, 1.9+.5*k, z+.34, "pagoda_stone_cap")
            a, b = far(7.5, 8)
            m.part(a, 1.9, z-.22, b, 2.15, z+.22, "pagoda_stone")
            a, b = far(7.58, 7.92)
            m.part(a, 2.15, z-.15, b, 2.45, z+.15, "pagoda_stone_cap")
    # 江心石墩，两头收成分水尖。
    for z0, z1, w in ((2.9, 9.1, 1.0), (2.4, 9.6, .8), (1.95, 10.05, .56), (1.55, 10.45, .3)):
        m.part(cx-w, -3, z0, cx+w, .85, z1, "slate")
        for k in range(8):
            y = -2.6+k*.43
            m.part(cx-w-PX*(k % 2 == 0), y, z0-PX*(k % 2 == 0), cx+w+PX*(k % 2 == 0), min(.85, y+.38), z1+PX*(k % 2 == 0), stone[0 if roll(k, w, 3) < .5 else 1])
        m.part(cx-w-.1, .8125, z0-.1, cx+w+.1, 1.0, z1+.1, "pagoda_stone_cap")
    m.part(cx-.95, 1.0, 3.1, cx+.95, 1.125, 8.9, "pagoda_stone")

    # 三层挑梁一层比一层伸得远，圆木头都露在外面。
    rows = (3.95, 4.8, 5.6, 6.4, 7.2, 8.05)
    for k, (reach, back) in enumerate(((1.55, 4.05), (2.15, 3.45), (2.75, 2.85))):
        y = 1.125+k*.4375
        for z in rows:
            m.part(cx-reach, y, z-.17, cx+reach, y+.3125, z+.17, "rain_wood")
            for side in (-1, 1):
                a, b = sorted((cx+side*reach, cx+side*(reach+PX)))
                m.part(a, y+.06, z-.11, b, y+.25, z+.11, "wood_end")
                a, b = sorted((cx+side*back, cx+side*5.6))
                m.part(a, y, z-.17, b, y+.3125, z+.17, "rain_wood")
                a, b = sorted((cx+side*back, cx+side*(back-PX)))
                m.part(a, y+.06, z-.11, b, y+.25, z+.11, "wood_end")
        for at in (reach-.25, back+.25):
            for side in (-1, 1):
                x = cx+side*at
                m.part(x-.1, y+.3125, 3.55, x+.1, y+.4375, 8.45, "cedar")
    for z in rows:
        m.part(2.3, 2.4375, z-.17, 13.7, 2.72, z+.17, "rain_wood")
    boards(m, 2, 3.5, 14, 8.5, deck, "cedar", "bark", along="z", depth=.3)
    for z in (3.42, 8.58):
        m.part(1.95, 2.6, z-.1, 14.05, 3.0625, z+.1, "wood_trim")
    # 桥身两侧的披檐，替挑梁挡雨。
    for z0, up in ((2.0, 1), (8.5, -1)):
        skirt = roof(m, (2.0, z0+(0 if up > 0 else .0)), (24, 3), lambda x, z: 2.95-.24*(3.5-z if up > 0 else z-8.5)-.02*abs(x-8)/6, RAIN, "z")
        for (i, j), y in skirt.items():
            if j == (0 if up > 0 else 2):
                z = z0+j*.5+(0 if up > 0 else .5-PX*1.5)
                m.part(2+i*.5, y-.2, z, 2.5+i*.5, y-PX, z+PX*1.5, "old_plaster", True)
    for x in (2.6, 4.2, 5.8, 7.4, 8.6, 10.2, 11.8, 13.4):
        for s in (-1, 1):
            stroke(m, [(x, 2.5, cz+s*2.5), (x, 2.28, cz+s*3.7)], .15, "rain_wood")

    # 廊柱、坐凳和向外斜出去的靠背。
    za, zb, top = 3.7, 8.3, 5.45
    cols = (2.35, 4.3, 6.2, 9.8, 11.7, 13.65)
    for x in cols:
        for z in (za, zb):
            pole(m, x, z, deck, top, .17, "cedar", None, [(deck, .16, "pagoda_stone_cap")])
    for s, z in ((-1, za), (1, zb)):
        for a, b in zip(cols, cols[1:]):
            if s > 0 and a == 9.8:
                spans = ((a, 9.95), (11.05, b))
            else:
                spans = ((a, b),)
            for p, q in spans:
                if q-p < .5:
                    continue
                m.part(p, 3.4, min(z-s*.32, z+s*.12), q, 3.5, max(z-s*.32, z+s*.12), "wood_trim")
                for u in (p+.3, q-.3):
                    m.part(u-.06, deck, z-.14-(.06 if s > 0 else -.06), u+.06, 3.42, z+.14-(.06 if s > 0 else -.06), "cedar")
            m.part(a, 3.1, z-PX, b, 3.22, z+PX, "cedar")
            m.part(a, 4.02, z+s*.42-.06, b, 4.14, z+s*.42+.06, "wood_trim")
            n = round((b-a-.3)/.26)
            for i in range(n):
                u = a+.24+(b-a-.48)*i/max(1, n-1)
                stroke(m, [(u, 3.42, z+s*.08), (u, 3.72, z+s*.34), (u, 4.06, z+s*.42)], .07, "cedar")
            for u in (a+.15, b-.15):
                stroke(m, [(u, 4.06, z+s*.42), (u, 3.95, z+s*.1)], .1, "cedar")
    # 廊子的梁架和瓦顶，两头抬高一截做门楼。
    lost = lambda x, z: abs(x-cx) < 1.75 and abs(z-cz) < 1.75
    main = Gable(m, "x", (4.0, 12.0), cz, 3.25, 5.35, 1.45, RAIN, curve=1.2, lost=lost)
    beams = (za, 4.9, 6, 7.1, zb)
    main.purlins(beams, "cedar", keep=lambda x, z: not (abs(x-cx) < 1.8 and abs(z-cz) < 1.8))
    main.trusses((4.3, 11.7), (za, zb), beams, top, "cedar", "wood_trim")
    main.ridge("rain_tile_deep", "rain_tile_cap", keep=lambda x: abs(x-cx) > 1.8)
    main.eaves("wood_trim")
    ends = []
    for a, b in ((.75, 4.75), (11.25, 15.25)):
        gate = Gable(m, "x", (a, b), cz, 3.5, 5.95, 1.65, RAIN, curve=1.25, lift=.3)
        ends.append(gate)
        out = -1 if a < 8 else 1
        x = 2.35 if out < 0 else 13.65
        inner = 4.3 if out < 0 else 11.7
        gate.purlins(beams, "cedar")
        gate.trusses((x, inner), (za, zb), beams, 6.02, "cedar", "wood_trim")
        for u in (x, inner):
            for z in (za, zb):
                pole(m, u, z, top-.1, 5.8, .17, "cedar")
        for z in (za, zb):
            c, d = sorted((x, inner))
            m.part(c-.2, top-.02, z-.11, d+.2, top+.26, z+.11, "cedar")
        m.part(x-.12, 5.0, za, x+.12, 5.3, zb, "wood_trim")
        for z in (za, zb):
            for k in range(3):
                s = 1 if z < 6 else -1
                c, d = sorted((z, z+s*(.62-.18*k)))
                m.part(x-.09, 4.86-.14*k, c, x+.09, 5.02-.14*k, d, "wood_trim")
        gate.ridge("rain_tile_deep", "rain_tile_cap", ends="rain_tile_cap")
        gate.barge(a if out < 0 else b, out, "cedar", depth=.45, boss="verdigris")
        gate.eaves("wood_trim")
        gate.tympanum(x, za, zb, 6.0, .16, "old_plaster")
        gate.tympanum(inner, za-.2, zb+.2, 5.95, .16, "old_plaster")
        # 门额。
        c, d = sorted((x+out*.12, x+out*.22))
        m.part(c, 5.24, 4.62, d, 6.18, 7.38, "black_wood")
        c, d = sorted((x+out*.12, x+out*.28))
        for y in (5.2, 6.12):
            m.part(c, y, 4.56, d, y+.1, 7.44, "bronze_pat")
        for k, char in enumerate("风雨桥"):
            if out < 0:
                glyph(m, char, x-.22, 5.4, 4.74+k*.92, "brass", "west")
            else:
                glyph(m, char, x+.22, 5.4, 7.26-k*.92, "brass", "east")
        lantern(m, x+out*.5, 4.72, 4.3, 1.2, "cedar")
        lantern(m, x+out*.5, 4.72, 7.7, 1.2, "cedar")
    for g in [main, *ends]:
        for (i, j), y in g.rows.items():
            if j in (0, round(g.half*4)-1):
                z = g.origin[1]+j*.5+(0 if j == 0 else .5-PX*1.5)
                x = g.origin[0]+i*.5
                m.part(x, y-.2, z, x+.5, y-PX, z+PX*1.5, "old_plaster", True)

    # 桥亭：四根通柱从桥面一直上去，三重檐，层层收小。
    h1, h2 = 1.8, 1.2
    for sx in (-1, 1):
        for sz in (-1, 1):
            pole(m, cx+sx*h1, cz+sz*h1, deck, 8.75, .19, "lacquer", None, [(deck, .18, "pagoda_stone_cap"), (5.1, .1, "bronze_pat")])
            pole(m, cx+sx*h2, cz+sz*h2, 8.2, 10.4, .15, "lacquer")
    ring(m, cx, cz, h1, 5.5, 5.8, .2, "lacquer")
    ring(m, cx, cz, h1, 6.95, 7.2, .2, "lacquer")
    ring(m, cx, cz, h1, 8.45, 8.7, .2, "lacquer")
    ring(m, cx, cz, h2, 8.8, 9.0, .16, "lacquer")
    ring(m, cx, cz, h2, 10.1, 10.35, .16, "lacquer")
    for s in (-1, 1):
        m.part(cx-h1, 8.2, cz+s*h2-.13, cx+h1, 8.45, cz+s*h2+.13, "lacquer")
    for s in (-1, 1):
        lattice(m, "x", cz+s*h1, cx-h1+.15, cx+h1-.15, 5.8, 6.98, "cedar", "wood_trim")
        lattice(m, "z", cx+s*h1, cz-h1+.15, cz+h1-.15, 5.8, 6.98, "cedar", "wood_trim")
        # 腰檐上面的亭身封板，白底画彩。
        for axis in "xz":
            for half, y0, y1, r in ((h1, 7.2, 8.47, .06), (h2, 9.0, 10.12, .05)):
                a, b = -half+.12, half-.12
                box = lambda p, q, u, v, w0, w1: (cx+p, u, cz+w0, cx+q, v, cz+w1) if axis == "x" else (cx+w0, u, cz+p, cx+w1, v, cz+q)
                w = sorted((s*half-r, s*half+r))
                m.part(*box(a, b, y0-.02, y1+.02, *w), "old_plaster")
                face = sorted((s*(half+r), s*(half+r+PX)))
                n = round((b-a)/.4)
                for i in range(n):
                    p = a+(b-a)*(i+.5)/n
                    m.part(*box(p-.1, p+.1, y1-.34, y1-.12, *face), ("indigo", "burgundy", "verdigris")[i % 3])
                    m.part(*box(p-.05, p+.05, y1-.44, y1-.34, *face), "brass")
                m.part(*box(a, b, y1-.1, y1-.02, *face), "lacquer_trim")
    # 每层檐下挑出两跳斗拱。
    def brackets(half, y, count, reach):
        for k in range(count):
            p = -half+2*half*k/(count-1)
            for s in (-1, 1):
                for hop in range(2):
                    out = .16+hop*reach
                    a, b = sorted((s*(half-.05), s*(half+out)))
                    u, v = y+hop*.16, y+.14+hop*.16
                    m.part(cx+p-.07, u, cz+a, cx+p+.07, v, cz+b, "wood_trim")
                    m.part(cx+a, u, cz+p-.07, cx+b, v, cz+p+.07, "wood_trim")
                    e, f = sorted((s*(half+out-.12), s*(half+out+.02)))
                    m.part(cx+p-.18, v-.02, cz+e, cx+p+.18, v+.06, cz+f, "lacquer_trim")
                    m.part(cx+e, v-.02, cz+p-.18, cx+f, v+.06, cz+p+.18, "lacquer_trim")
    brackets(h1, 6.98, 4, .26)
    brackets(h1, 8.44, 4, .2)
    brackets(h2, 10.06, 3, .2)
    tier(m, cx, cz, 3.0, 1.75, 7.55, .85, RAIN, rim="old_plaster", under="wood_trim")
    tier(m, cx, cz, 2.5, 1.0, 9.0, .95, RAIN, rim="old_plaster", under="wood_trim")
    peak = tier(m, cx, cz, 2.0, 0, 10.62, 1.55, RAIN, rim="old_plaster", under="wood_trim", curve=1.5)
    # 上两层的檐子落在挑出来的枋上。
    ring(m, cx, cz, h1+.3, 8.62, 8.78, .2, "lacquer")
    y = 12.05
    for r, h, mat in ((.42, .18, "rain_tile_deep"), (.3, .16, "pagoda_stone_cap"), (.38, .2, "rain_tile_cap"), (.24, .3, "verdigris"), (.32, .3, "verdigris"), (.18, .16, "verdigris"), (.24, .22, "verdigris"), (.1, .5, "bronze_pat")):
        disc(m, "xz", cx, cz, 0, r, y, y+h, mat)
        y += h
    # 亭心挂一盏大灯，两侧挂着祈雨布条。
    m.part(cx-h1, 6.98, cz-.1, cx+h1, 7.18, cz+.1, "lacquer")
    lantern(m, cx, 5.7, cz, 1.32, "bronze_pat", size=.28)

    # 施茶的条案、水缸，梁下挂着给过路人换的草鞋。
    m.part(6.75, deck+.62, 3.98, 8.75, deck+.72, 4.55, "wood_trim")
    for x in (6.85, 8.55):
        for z in (4.05, 4.4):
            m.part(x, deck, z, x+.1, deck+.64, z+.1, "cedar")
    m.part(6.9, deck+.2, 4.1, 8.6, deck+.28, 4.46, "cedar")
    jar(m, 7.2, 4.27, deck+.72, .2, .5, "fired_clay", "wood_trim")
    for k in range(3):
        x = 7.7+k*.3
        m.part(x-.09, deck+.72, 4.18, x+.09, deck+.82, 4.36, "pagoda_stone_cap")
    jar(m, 9.25, 4.45, deck, .32, .85, "fired_clay", "wood_trim")
    m.part(9.2, deck+.84, 4.4, 9.28, deck+1.12, 4.48, "wet_bamboo")
    for k in range(4):
        x = 4.75+k*.36
        m.part(x-PX/2, 5.0, 3.72, x+PX/2, 5.24, 3.78, "rope")
        m.part(x-.1, 4.72, 3.67, x+.1, 5.02, 3.84, "straw")
    m.part(4.3, 5.2, 3.68, 6.2, 5.28, 3.82, "cedar")
    # 廊柱上贴着旧红纸。
    for x in (6.2, 9.8):
        for z, s in ((4.2, -1), (7.8, 1)):
            m.part(x-.1, 3.7, z-s*.19-PX/2, x+.1, 4.8, z-s*.19+PX/2, "burgundy")
    give_way(m, [(10, 3, 7)])
    rocks(m, [(3, -1, 1, "mossstone", 1.2), (12, -1, 10, "mossstone", 1.3), (4, -2, 11, "mossstone", 1.4), (11, -2, 0, "cobble", 1.6)])
    grow(m, "fern", [(0, 1, 1), (1, 1, 10), (14, 1, 1), (15, 1, 10)])
    grow(m, "short_grass", [(0, 1, 10), (1, 1, 1), (2, 1, 0), (2, 1, 11), (13, 1, 0), (13, 1, 11), (15, 1, 1), (14, 1, 11), (0, 1, 2)])
    m.approach(.6, 1.5, 6)
    return m


NAMES = {"donghuang": "东荒", "lingyue": "灵岳", "beiyuan": "北原", "donghai": "东海", "ximo": "西漠", "nanjiang": "南疆"}


def border_stele(west="donghuang", east="lingyue"):
    """官道过州界处的碑亭。碑的两个宽面朝着来路，走过来看见的是前面那一州的名字。"""
    m = Model(16, 16, 66)

    def land(x, z):
        return 0
    m.ground("roadside", land)
    # 官道只用来给预览看位置，正式落地时接现成的路。
    for x in range(16):
        for z in range(9, 16):
            kind = "manor_town_grey_ashlar" if z in (9, 15) else "manor_town_grey_setts" if z in (10, 14) else "manor_town_grey_flagstone"
            m.earth[x, -1, z] = "yuanxian:"+kind
            if z in (9, 15) and not (z == 9 and 6 <= x <= 9):
                m.earth[x, 0, z] = "yuanxian:road_grey_ashlar_slab[type=bottom,waterlogged=false]"
    cx, cz = 8, 4.25
    # 两层石台，四面压条石。
    for half, y0, y1, mat in ((3.75, 0, .3125, "pagoda_stone"), (3.6, .3125, .5, "pave_edge"), (3.3, .5, .8125, "pagoda_stone"), (3.4, .8125, 1, "pagoda_stone_cap")):
        m.part(cx-half, y0, cz-half, cx+half, y1, cz+half, mat)
    for i in range(12):
        p = -3.6+i*.6
        for s in (-1, 1):
            a, b = sorted((s*3.75, s*3.82))
            if roll(i, s+2, 3) < .75:
                m.part(cx+p+PX, 0, cz+a, cx+p+.6-PX, .25, cz+b, "mossstone" if roll(i, s+2) < .4 else "pave_light") if cz+a >= 0 else None
            a, b = sorted((s*3.3, s*3.36))
            m.part(cx+p*.88+PX, .55, cz+a, cx+p*.88+.5, .78, cz+b, "lotus_carve" if i % 2 else "pagoda_stone_cap")
            m.part(cx+a, .55, cz+p*.88+PX, cx+b, .78, cz+p*.88+.5, "lotus_carve" if i % 2 else "pagoda_stone_cap")
    for i in range(6):
        for k in range(6):
            x, z = cx-3+i, cz-3+k
            m.part(x+PX/2, .97, z+PX/2, x+1-PX/2, 1.03, z+1-PX/2, "pave_light" if (i+k) % 2 else "pagoda_stone")
    for k in range(2):
        m.part(6.6, 0, cz+3.3+.45*(1-k), 9.4, .5*(k+1), cz+3.75+.45*(1-k), "pave_edge")
        m.part(6.55, .5*(k+1)-.1, cz+3.3+.45*(1-k), 9.45, .5*(k+1), cz+3.79+.45*(1-k), "pagoda_stone_cap")
    for x in (6.35, 9.65):
        m.part(x-.2, 0, cz+3.3, x+.2, .75, cz+4.2, "pagoda_stone")
        m.part(x-.24, .75, cz+3.3, x+.24, .9, cz+4.25, "pagoda_stone_cap")
    # 赑屃驮碑：头朝东，爪子扣着石台。
    y = 1.03
    m.part(cx-1.75, y, cz-1.15, cx+1.75, y+.16, cz+1.15, "pagoda_stone_cap")
    y += .16
    for rx, rz, y0, y1, mat in ((1.3, .86, .14, .4, "slate"), (1.36, .92, .4, .56, "pave_edge"), (1.22, .8, .56, .74, "slate"), (1.0, .64, .74, .88, "slate")):
        for k in range(4):
            u, v = rx*(1-.11*k), rz*(.62+.127*k)
            m.part(cx-u, y+y0, cz-v, cx+u, y+y1, cz+v, mat)
    for i in range(3):
        for k in range(-1, 2):
            x = cx-.85+i*.85
            if i == 1:
                continue
            m.part(x-.2, y+.74, cz+k*.42-.15, x+.2, y+.8, cz+k*.42+.15, "pagoda_stone")
    for sx in (-1, 1):
        for sz in (-1, 1):
            x, z = cx+sx*.95, cz+sz*.82
            m.part(x-.24, y, z-.2, x+.24, y+.36, z+.2, "slate")
            for k in range(3):
                a, b = sorted((x+sx*.2, x+sx*.36))
                m.part(a, y, z-.17+k*.13, b, y+.12, z-.09+k*.13, "pagoda_stone_cap")
    m.part(cx+1.15, y+.3, cz-.3, cx+1.6, y+.72, cz+.3, "slate")
    m.part(cx+1.45, y+.42, cz-.34, cx+2.05, y+.98, cz+.34, "slate")
    m.part(cx+1.95, y+.46, cz-.26, cx+2.3, y+.76, cz+.26, "slate")
    m.part(cx+1.98, y+.58, cz-.28, cx+2.32, y+.62, cz+.28, "black_wood")
    for s in (-1, 1):
        a, b = sorted((cz+s*.18, cz+s*.36))
        m.part(cx+1.78, y+.8, a, cx+2.02, y+.94, b, "lotus_carve")
        a, b = sorted((cz+s*.3, cz+s*.38))
        m.part(cx+1.84, y+.84, a, cx+1.94, y+.92, b, "black_wood")
        a, b = sorted((cz+s*.3, cz+s*.46))
        m.part(cx+1.4, y+.7, a, cx+1.62, y+.9, b, "pave_edge")
        a, b = sorted((cz+s*.1, cz+s*.16))
        m.part(cx+2.3, y+.66, a, cx+2.34, y+.7, b, "black_wood")
    for k in range(4):
        m.part(cx-1.3-.14*(k+1), y+.3-.05*k, cz-.12+.03*k, cx-1.3-.14*k+.02, y+.46-.06*k, cz+.12-.03*k if k < 3 else cz+.06, "slate")
    # 碑身：宽面朝东西两头。
    low = y+.86
    m.part(cx-.42, low, cz-.95, cx+.42, low+.2, cz+.95, "pagoda_stone_cap")
    foot = low+.2
    tall = 3.56
    m.part(cx-.22, foot, cz-.78, cx+.22, foot+tall, cz+.78, "dark_stone")
    for s in (-1, 1):
        for sz in (-1, 1):
            a, b = sorted((cx+s*.22, cx+s*.28))
            c, d = sorted((cz+sz*.78, cz+sz*.66))
            m.part(a, foot, c, b, foot+tall, d, "pagoda_stone")
        a, b = sorted((cx+s*.22, cx+s*.28))
        for y0 in (foot, foot+tall-.1):
            m.part(a, y0, cz-.78, b, y0+.1, cz+.78, "pagoda_stone")
    for k, char in enumerate(NAMES[east]+"界"):
        glyph(m, char, cx-.22, foot+tall-.18-1.08*(k+1), cz-.47, "white", "west", font=BIG)
    for k, char in enumerate(NAMES[west]+"界"):
        glyph(m, char, cx+.22, foot+tall-.18-1.08*(k+1), cz+.47, "white", "east", font=BIG)
    # 碑首盘着双螭，正中一块圭形额。
    head = foot+tall
    for w, y0, y1, t in ((.86, 0, .5, .3), (.78, .5, .72, .28), (.6, .72, .88, .26), (.36, .88, .98, .22)):
        m.part(cx-t, head+y0, cz-w, cx+t, head+y1, cz+w, "pagoda_stone")
    for s in (-1, 1):
        a, b = sorted((cx+s*.3, cx+s*.36))
        for sz in (-1, 1):
            for dz, y0, h, w in ((.62, .06, .16, .14), (.5, .2, .16, .12), (.62, .34, .14, .12), (.42, .44, .16, .12), (.24, .56, .14, .12)):
                c, d = sorted((cz+sz*(dz-w), cz+sz*(dz+w)))
                m.part(a if y0 < .4 else min(a, cx+s*.28) if s > 0 else a, head+y0, c, b, head+y0+h, d, "pagoda_stone_cap")
        m.part(a, head+.06, cz-.24, b, head+.42, cz+.24, "dark_stone")
        for i in range(2):
            m.part(*((b, head+.12+.14*i, cz-.13, b+PX, head+.2+.14*i, cz+.13) if s > 0 else (a-PX, head+.12+.14*i, cz-.13, a, head+.2+.14*i, cz+.13)), "white")

    # 四根外柱撑下檐，四根内柱直上托起攒尖。
    f, ho, hi = 1, 2.75, 1.85
    for sx in (-1, 1):
        for sz in (-1, 1):
            pole(m, cx+sx*ho, cz+sz*ho, f, 5.0, .2, "faded_red", "pagoda_stone_cap", [(4.3, .1, "bronze_pat")])
            pole(m, cx+sx*hi, cz+sz*hi, f, 7.55, .18, "faded_red", "pagoda_stone_cap", [(6.3, .1, "bronze_pat")])
    ring(m, cx, cz, ho, 4.62, 4.95, .22, "faded_red")
    ring(m, cx, cz, ho, 4.95, 5.1, .32, "faded_trim")
    ring(m, cx, cz, hi, 5.7, 5.95, .2, "faded_red")
    ring(m, cx, cz, hi, 7.2, 7.5, .2, "faded_red")
    for sx in (-1, 1):
        for sz in (-1, 1):
            x, z = cx+sx*ho, cz+sz*ho
            for k in range(3):
                a, b = sorted((x, x-sx*(.8-.22*k)))
                m.part(a, 4.48-.15*k, z-.07, b, 4.64-.15*k, z+.07, "verdigris" if k < 2 else "faded_trim")
                a, b = sorted((z, z-sz*(.8-.22*k)))
                m.part(x-.07, 4.48-.15*k, a, x+.07, 4.64-.15*k, b, "verdigris" if k < 2 else "faded_trim")
            # 内外柱之间的穿插枋。
            m.part(min(x, cx+sx*hi), 4.95, cz+sz*hi-.1, max(x, cx+sx*hi), 5.2, cz+sz*hi+.1, "faded_red")
            m.part(cx+sx*hi-.1, 4.95, min(z, cz+sz*hi), cx+sx*hi+.1, 5.2, max(z, cz+sz*hi), "faded_red")
    # 额枋上的彩画褪了色，还分得出青绿和退晕。
    for s in (-1, 1):
        for i in range(11):
            p = -2.5+i*.5
            if blotch(p+9, s+2, .9, 4) < .26:
                continue
            tone = ("indigo", "verdigris", "old_plaster")[i % 3]
            a, b = sorted((s*(ho+.11), s*(ho+.11+PX)))
            m.part(cx+p-.17, 4.7, cz+a, cx+p+.17, 4.88, cz+b, tone)
            m.part(cx+a, 4.7, cz+p-.17, cx+b, 4.88, cz+p+.17, tone)

    def brackets(half, y, count):
        for k in range(count):
            p = -half+2*half*k/(count-1)
            for s in (-1, 1):
                for hop in range(2):
                    out = .16+hop*.24
                    a, b = sorted((s*(half-.05), s*(half+out)))
                    u, v = y+hop*.15, y+.13+hop*.15
                    for flat in (0, 1):
                        box = lambda p0, p1, q0, q1: (cx+p0, cz+q0, cx+p1, cz+q1) if not flat else (cx+q0, cz+p0, cx+q1, cz+p1)
                        for (p0, p1, q0, q1), (h0, h1), mat in (((p-.07, p+.07, a, b), (u, v), "verdigris"),
                                                                ((p-.17, p+.17, *sorted((s*(half+out-.12), s*(half+out+.02)))), (v-.02, v+.06), "faded_trim")):
                            x0, z0, x1, z1 = box(p0, p1, q0, q1)
                            m.part(x0, h0, z0, x1, h1, z1, mat)
    brackets(ho, 5.08, 6)
    brackets(hi, 7.48, 4)
    lower = tier(m, cx, cz, 4.0, 1.75, 5.55, 1.25, GREY, lift=.5, rim="pagoda_stone_cap", under="faded_trim")
    upper = tier(m, cx, cz, 3.0, 0, 8.0, 2.05, GREY, lift=.5, rim="pagoda_stone_cap", under="faded_trim", curve=1.55)
    for s in (-1, 1):
        lattice(m, "x", cz+s*hi, cx-hi+.14, cx+hi-.14, 6.55, 7.22, "faded_trim", "verdigris", step=.26)
        lattice(m, "z", cx+s*hi, cz-hi+.14, cz+hi-.14, 6.55, 7.22, "faded_trim", "verdigris", step=.26)
        m.part(cx-hi, 5.95, cz+s*hi-.06, cx+hi, 6.6, cz+s*hi+.06, "faded_red")
        m.part(cx+s*hi-.06, 5.95, cz-hi, cx+s*hi+.06, 6.6, cz+hi, "faded_red")
    # 屋里抬头能看见的斜梁。
    for sx in (-1, 1):
        for sz in (-1, 1):
            stroke(m, [(cx+sx*hi, 7.6, cz+sz*hi), (cx+sx*.25, 9.3, cz+sz*.25)], .2, "faded_red")
    m.part(cx-.24, 8.7, cz-.24, cx+.24, 9.9, cz+.24, "faded_red")
    m.part(cx-.3, 8.55, cz-.3, cx+.3, 8.75, cz+.3, "verdigris")
    y = 9.85
    for r, h, mat in ((.5, .2, "grey_tile_deep"), (.36, .16, "pagoda_stone_cap"), (.46, .16, "grey_tile_rim"), (.26, .16, "grey_tile_deep"), (.36, .3, "pagoda_stone_cap"), (.24, .2, "pagoda_stone_cap"), (.1, .3, "bronze_pat")):
        disc(m, "xz", cx, cz, 0, r, y, y+h, mat)
        y += h
    # 四面留出门口，柱间是石栏板带坐凳。
    for sx in (-1, 1):
        for axis in "xz":
            for s in (-1, 1):
                p, q = sorted((sx*(ho-.2), sx*1.35))
                box = lambda u0, u1, v0, v1: (cx+u0, cz+v0, cx+u1, cz+v1) if axis == "x" else (cx+v0, cz+u0, cx+v1, cz+u1)
                for (u0, u1), (w0, w1), (y0, y1), mat in (((p, q), (-.09, .09), (1, 1.62), "pagoda_stone"), ((p, q), (-.17, .17), (1.62, 1.76), "pagoda_stone_cap"),
                                                          ((p+.14, q-.14), (-.13, .13), (1.14, 1.5), "lotus_carve"), ((sx*1.35-.13, sx*1.35+.13), (-.15, .15), (1, 1.95), "pagoda_stone"),
                                                          ((sx*1.35-.18, sx*1.35+.18), (-.2, .2), (1.95, 2.05), "pagoda_stone_cap"), ((sx*1.35-.1, sx*1.35+.1), (-.1, .1), (2.05, 2.3), "lotus_carve")):
                    x0, z0, x1, z1 = box(u0, u1, s*ho+w0, s*ho+w1)
                    m.part(x0, y0, z0, x1, y1, z1, mat)
    for sx in (-1, 1):
        lantern(m, cx+sx*2.3, 3.72, cz+ho, .92, "faded_trim")

    # 路边的拴马桩，桩头蹲着小狮子。
    for x, turn in ((2.3, 1), (13.7, -1)):
        z = 7.6
        m.part(x-.3, 0, z-.3, x+.3, .2, z+.3, "pave_edge")
        m.part(x-.17, .2, z-.17, x+.17, 1.7, z+.17, "pagoda_stone")
        m.part(x-.2, 1.2, z-.2, x+.2, 1.3, z+.2, "lotus_carve")
        m.part(x-.24, 1.7, z-.24, x+.24, 1.86, z+.24, "pagoda_stone_cap")
        m.part(x-.17, 1.86, z-.15, x+.17, 2.12, z+.15, "lotus_carve")
        c, d = sorted((x+turn*.0, x+turn*.24))
        m.part(c, 2.06, z-.15, d, 2.38, z+.15, "lotus_carve")
        c, d = sorted((x-turn*.06, x+turn*.12))
        m.part(c, 2.02, z-.19, d, 2.42, z+.19, "pagoda_stone_cap")
        disc(m, "xy", x, 1.0, .08, .15, z+.17, z+.23, "black_iron")
    # 里程小碑和一块歇脚石。
    m.part(1.0, 0, 5.1, 1.5, .16, 5.9, "pave_edge")
    m.part(1.14, .16, 5.2, 1.36, 1.05, 5.8, "pagoda_stone")
    m.part(1.16, 1.05, 5.28, 1.34, 1.16, 5.72, "pagoda_stone")
    for i in range(4):
        m.part(1.36, .35+.15*i, 5.35, 1.36+PX, .42+.15*i, 5.65-.08*(i % 2), "white")
    m.part(13.6, 0, 3.0, 14.3, .42, 5.2, "pagoda_stone")
    m.part(13.52, .42, 2.9, 14.38, .56, 5.3, "pagoda_stone_cap")
    m.path([(7, 0, 8), (8, 0, 8), (6, 0, 9), (7, 0, 9), (8, 0, 9), (9, 0, 9)], "pave_light")
    for x in range(6, 10):
        m.earth.pop((x, 0, 9), None)
    give_way(m, [(8, 1, 1)])
    grow(m, "poppy", [(3, 0, 6), (14, 0, 7)])
    grow(m, "short_grass", [(0, 0, 1), (2, 0, 3), (1, 0, 7), (3, 0, 0), (13, 0, 1), (15, 0, 4), (12, 0, 0), (15, 0, 8), (5, 0, 8), (0, 0, 8), (12, 0, 8), (3, 0, 8)])
    grow(m, "fern", [(0, 0, 4), (14, 0, 0), (2, 0, 1), (15, 0, 6)])
    rocks(m, [(0, 0, 2, "mossstone", .7), (15, 0, 1, "mossstone", .8)])
    m.approach(4.2, 0, 12.4)
    return m


BORDERS = (("donghuang", "lingyue"), ("lingyue", "beiyuan"), ("beiyuan", "donghai"), ("donghai", "ximo"), ("ximo", "nanjiang"))
