"""四州的破庙。每座都留着一处还能遮雨的角落，铺位就搭在那里。"""
from math import sin

from .carpentry import Gable, coat, heap, lattice, log, masonry, shards
from .frontier import disc, give_way, grow, mound
from .geometry import Model
from .joinery import PX, blotch, boards, firewood, glyph, jar, lantern, line, pole, roll, stroke
from .pavilions import rocks

GREY = ("grey_tile", "grey_tile_deep", "grey_tile_rim")


def fallen_head(m, x, z, y, skin, hair, brow="black_wood"):
    """滚落在地上的神像头，脸朝南，微微歪着。"""
    m.part(x-.28, y, z-.25, x+.28, y+.56, z+.25, skin)
    m.part(x-.31, y+.38, z-.28, x+.31, y+.6, z+.2, hair)
    m.part(x-.18, y+.6, z-.18, x+.18, y+.72, z+.12, hair)
    for s in (-1, 1):
        a, b = sorted((x+s*.05, x+s*.2))
        m.part(a, y+.31, z+.25, b, y+.34, z+.28, brow)
        m.part(a, y+.24, z+.25, b, y+.29, z+.27, "bone_shade")
        c, d = sorted((x+s*.28, x+s*.34))
        m.part(c, y+.16, z-.06, d, y+.38, z+.08, skin)
    m.part(x-.04, y+.17, z+.25, x+.04, y+.3, z+.31, skin)
    m.part(x-.12, y+.1, z+.25, x+.12, y+.14, z+.28, brow)


def seated(m, x, z, y, robe, inner, trim, skin):
    """没了头的坐像，断口露出草胎。"""
    for w, d0, d1, y0, y1, mat in ((.78, .42, .62, 0, .34, robe), (.66, .4, .5, .34, .62, robe), (.44, .34, .26, .62, 1.0, robe),
                                   (.5, .32, .24, 1.0, 1.42, robe), (.42, .28, .2, 1.42, 1.56, robe), (.16, .16, .14, 1.56, 1.66, "straw")):
        m.part(x-w, y+y0, z-d0, x+w, y+y1, z+d1, mat)
    m.part(x-.15, y+.4, z+.2, x+.15, y+1.5, z+.3, inner)
    for s in (-1, 1):
        a, b = sorted((x+s*.12, x+s*.19))
        m.part(a, y+.62, z+.22, b, y+1.52, z+.32, trim)
        a, b = sorted((x+s*.42, x+s*.66))
        m.part(a, y+.62, z-.2, b, y+1.24, z+.2, robe)
        a, b = sorted((x+s*.2, x+s*.62))
        m.part(a, y+.56, z+.1, b, y+.82, z+.5, robe)
        a, b = sorted((x+s*.3, x+s*.76))
        m.part(a, y, z+.3, b, y+.3, z+.72, robe)
        m.part(a, y, z+.72, b, y+.06, z+.76, trim)
    m.part(x-.2, y+.6, z+.36, x+.2, y+.76, z+.6, skin)
    m.part(x-.44, y+.56, z-.34, x+.44, y+.66, z+.28, trim)
    m.part(x-.03, y+1.6, z-.03, x+.03, y+1.86, z+.03, "wood_end")


def earth_temple():
    """东荒：三间小庙，灰瓦白墙，西山墙和半边屋面塌了。"""
    m = Model(15, 15, 61)
    m.ground("pine", lambda x, z: 1 if z == 0 and x < 5 else 0)
    m.fill(2, 0, 2, 13, 1, 9, "dressed", alternate="mossstone")
    m.part(1.875, .8125, 1.875, 13.125, 1, 9.125, "pave_edge")
    for x in range(3, 12):
        for z in range(3, 8):
            if (x, z) not in ((3, 3), (4, 3), (3, 4), (3, 5)):
                m.part(x+PX/2, .95, z+PX/2, x+1-PX/2, 1, z+1-PX/2, "light_brick" if roll(x, z, 4) < .3 else "pave_light")
    for i in range(2):
        m.part(6.1, 0, 9+.5*(1-i), 8.9, .5*(i+1), 9.5+.5*(1-i), "pave_edge" if i else "dressed")
    for x in (5.75, 8.9):
        m.part(x, 0, 9, x+.35, .62, 10.1, "dressed")
        m.part(x-.04, .62, 9, x+.39, .75, 10.14, "pave_edge")

    f, top = 1, 4.4
    xs, zb, zf = (2.7, 6.0, 9.0, 12.3), 2.7, 8.3
    ragged = lambda x, z: 5.5+.3*(5.5-z)+1.1*roll(x, z, 5)
    lost = lambda x, z: x < ragged(0, z) and not (z > 8.0 and 2.6 < x < 4.4)
    roof = Gable(m, "x", (1.5, 13.5), 5.5, 4.0, 4.62, 2.75, GREY, curve=1.35, lift=.3, lost=lost)
    rows = (zb, 4.1, 5.5, 6.9, zf)
    kept = lambda x, z: x > 4.9 or z > 6 and x > 2.2 or z == 5.5 and x > 3.6
    roof.purlins(rows, "faded_trim", keep=kept)
    roof.rafters([2.5+i*.42 for i in range(13)], "weathered", lambda x, z: x < 7 and (z > 5.5 and z < 8.9+.5*roll(x, 2) or z <= 5.5 and x > 4.9+.6*roll(x, 7) and z > 2.1+1.4*roll(x, 4)))
    for x in xs:
        for z in (zb, zf):
            if (x, z) == (2.7, zb):
                pole(m, x, z, f, 2.6, .2, "faded_red", "pave_edge")
            else:
                pole(m, x, z, f, top, .2, "faded_red", "pave_edge")
    roof.trusses((6.0, 9.0, 12.3), (zb, zf), rows, top, "faded_red", "faded_trim")
    m.part(2.4, top-.4, zf-.12, 12.6, top-.05, zf+.12, "faded_red")
    m.part(5.8, top-.4, zb-.12, 12.6, top-.05, zb+.12, "faded_red")
    for x in xs:
        m.part(x-.3, top-.05, zf-.14, x+.3, top+.1, zf+.5, "faded_trim")
    roof.eaves("weathered")
    roof.barge(13.5, 1, "faded_red", boss="weathered_dark")
    roof.ridge("grey_tile_deep", "grey_tile_rim", ends="grey_tile_rim")

    # 墙：下半青砖，上半土坯抹灰，灰皮掉了大半。
    gable = lambda z: (roof.under(12.3, z, True) or top)+.05
    masonry(m, "z", 12.3, zb, zf, f, lambda z: 2.2, .42, ("dressed", "dark_stone", "mossstone"), "slate")
    masonry(m, "z", 12.3, zb, zf, 2.2, lambda z: gable(z)-.02, .36, ("adobe", "adobe_dark"), "adobe_dark", course=.3)
    skin = lambda s: lambda u, y: blotch(u, y, .9, s)*.7+roll(u, y, s)*.12+max(0, y-3.4)*.12 > .36
    coat(m, "z", 12.3, zb, zf, 2.2, gable, skin(3), "old_plaster", reach=.18)
    fall = lambda z: 1.6+max(0, z-3.4)*.62+.5*roll(z, 6)
    west = lambda z: min(gable(z), fall(z))
    masonry(m, "z", 2.7, zb+.3, zf, f, lambda z: min(2.2, west(z)), .42, ("dressed", "mossstone", "dark_stone"), "slate")
    masonry(m, "z", 2.7, zb+.3, zf, 2.2, west, .36, ("adobe", "adobe_dark"), "adobe_dark", course=.3)
    coat(m, "z", 2.7, zb+1.2, zf, 2.2, west, skin(8), "old_plaster", reach=.18)
    back = lambda x: 4.35 if x > 5.8 else 1.5+max(0, x-3.6)*.95+.5*roll(x, 9)
    masonry(m, "x", zb, 2.9, 12.2, f, lambda x: min(2.2, back(x)), .42, ("dressed", "dark_stone", "mossstone"), "slate")
    masonry(m, "x", zb, 2.9, 12.2, 2.2, back, .36, ("adobe", "adobe_dark"), "adobe_dark", course=.3)
    coat(m, "x", zb, 3.4, 12.0, 2.2, back, skin(5), "old_plaster", reach=.18)

    # 前檐：东间的格子窗还好，西间只剩窗框，门板一扇歪着一扇倒在地上。
    for a, b in ((2.9, 5.8), (9.2, 12.1)):
        masonry(m, "x", zf, a, b, f, lambda x: 1.95, .34, ("dressed", "dark_stone"), "slate")
        m.part(a, 1.95, zf-.2, b, 2.05, zf+.2, "faded_trim")
        broken = a < 5
        lattice(m, "x", zf, a, b, 2.05, top-.4, "faded_red", "weathered",
                gone=(lambda u, y: y > 2.5+.9*roll(u, 5) and u < 5.1 or roll(u, y, 2) < .015) if broken else (lambda u, y: (u-10.9)**2+(y-3.2)**2 < .12),
                paper=None if broken else (lambda u, y: roll(u, y, 12) < .7))
    for x in (6.25, 8.63):
        m.part(x, f, zf-.09, x+.12, top-.4, zf+.09, "faded_trim")
    m.part(6.2, 1, zf-.12, 8.8, 1.1, zf+.12, "faded_trim")
    for i in range(18):                                             # 半开的门板，向里转了一个角度
        a = i/18
        x, z = 6.4+.95*a, zf-.1-.75*a
        for y0, y1, mat, t in ((1.12, 3.9, "faded_red", .03), (1.12, 1.3, "faded_trim", .05), (2.4, 2.55, "faded_trim", .05), (3.75, 3.9, "faded_trim", .05)):
            m.part(x, y0, z-t-.03, x+.07, y1, z+t, mat)
    m.part(7.5, 1, 6.05, 8.6, 1.1, 8.0, "faded_red")
    for z in (6.05, 6.95, 7.87):
        m.part(7.5, 1, z, 8.6, 1.14, z+.13, "faded_trim")

    # 匾挂在门楣上，一头的绳断了，斜斜地垂着。
    for i in range(21):
        x, y = 6.12+i*.13, 3.42-i*.014
        m.part(x, y, zf+.3, x+.13, y+.92, zf+.38, "black_wood")
        m.part(x, y, zf+.3, x+.13, y+.07, zf+.42, "faded_trim")
        m.part(x, y+.86, zf+.3, x+.13, y+.93, zf+.42, "faded_trim")
    for i, c in enumerate("土地庙"):
        glyph(m, c, 6.3+i*.85, 3.53-i*.09, zf+.38, "brass")
    for x, y in ((6.3, 4.3), (8.55, 4.05)):
        m.part(x-.03, y, zf+.1, x+.03, y+.12, zf+.36, "iron")
        m.part(x-.03, y+.06, zf+.1, x+.03, 4.4, zf+.16, "iron")

    # 石台上的坐像，头滚在台前。
    m.part(5.8, 1, 3.3, 7.95, 1.25, 5.1, "dark_stone")
    m.part(5.9, 1.25, 3.4, 7.85, 1.75, 5.0, "dressed")
    m.part(5.75, 1.75, 3.25, 7.98, 1.95, 5.15, "pave_edge")
    for x in (6.05, 6.7, 7.35):
        m.part(x, 1.33, 5.0, x+.35, 1.66, 5.06, "dark_stone")
    seated(m, 6.87, 4.15, 1.95, "faded_red", "old_plaster", "brass", "old_bone")
    fallen_head(m, 5.35, 5.55, 1, "old_bone", "black_wood")
    # 供桌断了一条腿，垫着三块砖。
    m.part(6.0, 1.86, 5.55, 8.0, 2.0, 6.25, "faded_trim")
    m.part(6.1, 1.74, 5.62, 7.9, 1.86, 6.18, "faded_red")
    for x, z in ((6.08, 5.6), (7.8, 5.6), (6.08, 6.08)):
        m.part(x, 1, z, x+.12, 1.8, z+.12, "faded_red")
    for k, (a, b) in enumerate(((0, .05), (.04, -.02), (-.03, .02))):
        m.part(7.6+a, 1+k*.25, 5.9+b, 7.95+a, 1.24+k*.25, 6.2+b, "adobe" if k % 2 else "dressed")
    disc(m, "xz", 7.0, 5.9, 0, .2, 2.0, 2.06, "bronze_pat")
    disc(m, "xz", 7.0, 5.9, 0, .15, 2.06, 2.24, "bronze_pat")
    for x, z in ((6.95, 5.86), (7.05, 5.93)):
        m.part(x, 2.2, z, x+.05, 2.46, z+.05, "burgundy")
    m.part(6.35, 2.0, 5.8, 6.6, 2.05, 6.05, "white")
    m.part(6.42, 2.05, 5.86, 6.54, 2.16, 5.98, "burgundy")
    # 梁上挂下来的旧幡，下摆烂成一条条。
    for x, z, mat in ((5.72, 5.6, "burgundy"), (8.42, 5.6, "indigo")):
        m.part(x-.03, 4.0, z-.03, x+.6, 4.06, z+.03, "weathered")
        for i in range(9):
            y = 2.5+.7*roll(i, x, 3)
            m.part(x+i*PX, y, z-PX/2, x+(i+1)*PX, 4.0, z+PX/2, mat if i not in (0, 8) else "linen")
        m.part(x+.25, 4.06, z-.03, x+.31, 4.75, z+.03, "rope")

    # 塌角：碎瓦、断梁，杂草从砖缝里长出来。
    h = heap(m, 3.9, 3.9, 2.1, 1.9, 1.3, ("adobe", "grey_tile", "adobe_dark", "grey_tile_deep", "dressed"), 1, keep=lambda x, z: x > 2.95 and z > 2.95 and x < 5.85)
    shards(m, 3.1, 4.6, 5.6, 7.7, 1, ("grey_tile", "adobe", "grey_tile_rim"), 22, 3, keep=lambda x, z: h(x, z) == 1 and not (4.95 < x < 5.8 and 5.2 < z < 5.95))
    heap(m, 1.3, 3.4, 1.4, 2.2, .75, ("adobe_dark", "grey_tile", "dressed", "mossstone"), 0, keep=lambda x, z: x < 1.85)
    log(m, ((3.6, 1.08, 6.9), (4.6, 4.0, 3.1)), .25, "faded_red", "wood_end")
    log(m, ((3.1, 1.9, 4.6), (5.5, 1.2, 6.6)), .1875, "weathered", "wood_end")
    shards(m, .4, 6.4, 1.8, 13.4, 0, ("grey_tile", "dressed", "adobe_dark"), 9, 7)

    # 东间没漏雨，铺了一张草铺，旁边是冷透的火堆。
    m.fix("yuanxian:straw_way_bed[facing=north,part=head]", 11, 1, 3)
    m.fix("yuanxian:straw_way_bed[facing=north,part=foot]", 11, 1, 4, "bed")
    m.fix("campfire[facing=north,lit=false]", 9, 1, 6)
    for x, z in ((8.86, 5.7), (10.1, 5.9), (9.9, 7.05), (8.8, 6.95), (9.4, 5.6)):
        m.part(x-.14, 1, z-.12, x+.14, 1.2, z+.12, "cobble" if x > 9 else "slate")
    jar(m, 10.55, 3.3, 1, .22, .5, "fired_clay")
    m.part(10.35, 1, 5.05, 10.85, 1.3, 5.45, "wood_trim")
    m.part(10.3, 1.3, 5.0, 10.9, 1.36, 5.5, "straw")
    lantern(m, 10.6, 3.05, 5.5, roof.seat(10.6, 5.5)-.22-3.05, "black_wood")

    # 院里：半截院墙、石香炉和一条石板小路。
    left = lambda x: 1.55-.9*max(0, (x-2.6)/2.6)-.25*roll(x, 4)
    right = lambda x: 1.6 if x > 11.2 else .5+.9*(x-9.6)/1.6*roll(x, 3)+.2
    for a, b, cap in ((.3, 5.2, left), (9.6, 14.7, right)):
        masonry(m, "x", 13.5, a, b, 0, cap, .44, ("dressed", "mossstone", "dark_stone"), "slate", course=.3)
    for a, b in ((.3, 2.6), (11.5, 14.7)):
        n = round((b-a)/.5)
        for i in range(n):
            u = a+(b-a)*i/n
            y = min((left if a < 5 else right)(v) for v in (u+.05, u+.25, u+.42))
            m.part(u, y-.25, 13.16, u+(b-a)/n-PX, y+.14, 13.84, "grey_tile" if i % 3 else "grey_tile_rim")
    for z in range(10, 15):
        for i in range(3):
            if roll(i, z, 6) > .25:
                w = 6.45+i*.75
                m.part(w, 0, z+.06*(i % 2), w+.68, PX, z+.86, "pave_light" if roll(i, z, 2) < .7 else "mossstone")
    bx, bz = 4.1, 11.3
    m.part(bx-.5, 0, bz-.4, bx+.5, .22, bz+.4, "dark_stone")
    for s in (-1, 1):
        m.part(bx+s*.34-.08, .22, bz-.26, bx+s*.34+.08, .5, bz+.26, "dressed")
    m.part(bx-.52, .5, bz-.36, bx+.52, .95, bz+.36, "dressed")
    m.part(bx-.58, .95, bz-.42, bx+.58, 1.06, bz+.42, "pave_edge")
    m.part(bx-.46, 1.02, bz-.3, bx+.46, 1.1, bz+.3, "ash")
    for x, y in ((-.2, .3), (.05, .22), (.16, .34)):
        m.part(bx+x, 1.1, bz-.03, bx+x+.05, 1.1+y, bz+.02, "burgundy")
    rocks(m, [(1, 0, 12, "mossstone", .5), (13, 0, 10, "mossstone", .8)])
    give_way(m, [(8, 1, 3)])
    grow(m, "short_grass", [(x, 0, z) for x, z in ((0, 9), (2, 11), (2, 12), (5, 12), (10, 11), (12, 12), (13, 12), (10, 14), (3, 14), (14, 3), (14, 6), (0, 6), (13, 9), (9, 12))])
    grow(m, "fern", [(x, 0, z) for x, z in ((1, 9), (14, 8), (4, 14), (12, 10))])
    grow(m, "oxeye_daisy", [(11, 0, 12), (1, 0, 11)])
    m.approach(7.5, 0, 14.4)
    return m


def snowfall(roof, seed, *, deep=.3, bare=.36, keep=None):
    """瓦面上的积雪：檐口厚，近脊处露出几片瓦。"""
    u0, v0 = roof.origin
    for (i, j), y in roof.rows.items():
        u, v = u0+i*.5, v0+j*.5
        d = abs(v+.25-roof.mid)/roof.half
        n = blotch(u, v, 1.3, seed)
        if keep and not keep(u+.25, v+.25) or n+d*.25 < bare:
            continue
        thick = max(2*PX, round((deep*(.45+.55*d)*(.6+.7*n))*16)/16)
        roof.part(u, y-PX, v, u+.5, y+thick, v+.5, "snow", True)


def mountain_shrine():
    """北原：毛石墙陡屋面的山神庙，积雪压塌了东坡后半边。"""
    m = Model(15, 15, 62)
    m.ground("snow", lambda x, z: 1 if z == 0 and x > 8 or x == 14 and z < 5 else 0)
    m.fill(2, 0, 1, 13, 1, 11, "slate", alternate="cobble")
    for x in range(3, 12):
        for z in range(2, 10):
            m.part(x+PX/2, .95, z+PX/2, x+1-PX/2, 1, z+1-PX/2, "dark_stone" if roll(x, z, 3) < .7 else "slate")
    m.part(1.9, .8125, .9, 13.1, 1, 11.1, "ash_sill")
    for i in range(2):
        m.part(6.0, 0, 11+.5*(1-i), 9.0, .5*(i+1), 11.5+.5*(1-i), "dark_stone")
        m.part(6.3, .5*(i+1)-PX, 11.04+.5*(1-i), 8.7, .5*(i+1)+PX, 11.5+.5*(1-i), "snow")

    f, cx, wall, za, zb = 1, 7.5, 3.1, 1.6, 9.9
    xa, xb = 2.65, 12.35
    lost = lambda z, x: x > 8.2+.35*max(0, z-3.4)+.9*roll(z, x, 4) and z < 6.6+1.2*roll(x, 2) and x < 12.3+(z < 2.2)*2
    roof = Gable(m, "z", (.6, 11.6), cx, 6.0, 3.1, 4.7, ("winter_tile", "ink_tile_deep", "winter_tile_rim"), curve=1.12, lift=.2, lost=lost, crown=.1)
    rows = (xa, 4.6, 6.0, cx, 9.0, 10.4, xb)
    roof.purlins(rows, "tower_pine", keep=lambda z, x: x < 9.5 or z > 4.6+.5*(x-9) or x > 12)
    roof.rafters([1.7+i*.45 for i in range(13)], "weathered", lambda z, x: cx+.4 < x < 9.4+1.5*roll(z, 9)+max(0, z-4.4)*1.2 and z < 7.6)
    # 墙是毛石干垒的，只有内侧抹过一层泥。
    masonry(m, "z", xa, za, zb, f, lambda z: wall+.12, .62, ("frost_stone", "slate", "dark_stone", "cobble"), "basalt", course=.42, unit=.8, batter=.02)
    east = lambda z: wall+.12 if z > 6.2 else 2.0+1.1*abs(z-4)/2.6*roll(z, 5)+.25
    masonry(m, "z", xb, za, zb, f, east, .62, ("frost_stone", "slate", "dark_stone", "cobble"), "basalt", course=.42, unit=.8, batter=.02)
    inner = lambda x: roof.under(za, x) if roof.under(za, x) else 3.2+.5*roll(x, 7)
    masonry(m, "x", za, xa+.3, xb-.3, f, lambda x: min(inner(x)+.05, 5.0), .6, ("frost_stone", "slate", "dark_stone", "cobble"), "basalt", course=.42, unit=.8)
    roof.tympanum(za, 5.2, 9.75, 4.9, .3, "tower_pine", keep=lambda x, y: x < 9.2)
    masonry(m, "x", zb, xa+.3, 5.9, f, lambda x: wall+.1, .56, ("frost_stone", "slate", "dark_stone"), "basalt", course=.42, unit=.8)
    masonry(m, "x", zb, 9.1, xb-.3, f, lambda x: wall+.1, .56, ("frost_stone", "slate", "dark_stone"), "basalt", course=.42, unit=.8)
    # 前山面露着大叉手木架，门两边是整根的松木柱。
    for x in (5.9, 9.1):
        pole(m, x, zb+.1, f, 4.6, .24, "tower_pine", "ash_sill", [(2.2, .12, "iron")])
    m.part(2.4, wall+.02, zb-.2, 12.6, wall+.4, zb+.24, "tower_pine")
    m.part(5.6, 3.95, zb-.1, 9.4, 4.2, zb+.3, "tower_pine")
    roof.tympanum(zb, 2.9, 12.1, wall+.38, .2, "weathered_dark")
    for s in (-1, 1):
        stroke(m, [(cx+s*4.6, wall+.45, zb+.18), (cx+s*.15, 6.9, zb+.18)], .25, "tower_pine")
    m.part(cx-.14, wall+.35, zb+.06, cx+.14, 7.1, zb+.3, "tower_pine")
    for x in (4.35, 10.65):
        m.part(x-.1, wall+.35, zb+.06, x+.1, 4.9, zb+.26, "tower_pine")
    # 屋里不设低梁，两榀大叉手从墙头直撑到脊檩，高处拉一道横木。
    for z in (3.9, 6.8):
        for side, line_ in ((-1, (xa, 4.6, 6.0, cx)), (1, (xb, 10.4, 9.0, cx) if z > 5 else (9.0, cx))):
            stroke(m, [(x, roof.seat(z, x)-.33, z) for x in line_], .25, "tower_pine")
        m.part(4.7, 5.05, z-.11, 10.3 if z > 5 else 8.4, 5.28, z+.11, "tower_pine")
        m.part(cx-.1, 5.2, z-.1, cx+.1, roof.seat(z, cx)-.2, z+.1, "tower_pine")
    m.part(8.4, 5.07, 3.81, 8.7, 5.26, 3.99, "wood_end")
    roof.barge(11.6, 1, "tower_pine", depth=.5, thick=.1875, boss="bronze_pat")
    roof.barge(.6, -1, "tower_pine", depth=.5, thick=.125)
    roof.ridge("ink_tile_deep", "winter_tile_rim", keep=lambda z: z > 1.4)
    snowfall(roof, 4)
    for i in range(20):
        z = .8+i*.52
        if roof.tiled(z, cx-.1) and blotch(z, 3, 1.1, 8) > .35:
            m.part(cx-.2, roof.top(z, cx)+.5, z, cx+.2, roof.top(z, cx)+.62+.2*blotch(z, 3, 1.1, 8), min(11.5, z+.52), "snow")
    # 檐口的冰溜子。
    for x, side in ((cx-6.0+.12, 1), (cx+6.0-.12, 1)):
        for i in range(34):
            z = 1.0+i*.31
            y = roof.under(z, x)
            if y is None or roll(z, x, 3) < .35:
                continue
            n = .18+.62*roll(z, x, 6)
            m.part(x-PX, y-n*.55, z, x+PX, y+.03, z+.125, "ice_edge")
            m.part(x-PX/2, y-n, z+PX/2, x+PX/2, y-n*.5, z+PX*1.4, "lake_ice")

    # 门：左扇还挂着，右扇卸下来当了挡风板。
    m.part(6.1, 1, zb-.16, 8.9, 1.12, zb+.16, "ash_sill")
    for x in (6.14, 8.7):
        m.part(x, 1.1, zb-.12, x+.16, 3.95, zb+.12, "weathered_dark")
    for i in range(20):
        a = i/20
        x, z = 6.35+.42*a, zb-.1-1.15*a
        m.part(x, 1.14, z-.09, x+.09, 3.9, z+.03, "weathered")
        for y in (1.5, 3.3):
            m.part(x, y, z-.1, x+.12, y+.18, z+.04, "iron")
    m.part(9.35, 1, 9.3, 10.65, 3.2, 9.42, "weathered")
    for y in (1.35, 2.7):
        m.part(9.35, y, 9.26, 10.65, y+.18, 9.45, "iron")
    # 匾横在门楣上，字是刻完描的白。
    m.part(5.95, 4.24, zb+.3, 9.05, 5.12, zb+.4, "black_wood")
    for y in (4.2, 5.06):
        m.part(5.9, y, zb+.28, 9.1, y+.1, zb+.45, "bronze_pat")
    for i, c in enumerate("山神庙"):
        glyph(m, c, 6.15+i*.98, 4.36, zb+.4, "white")

    # 神台上是一尊披熊皮的山神木像，右臂和半张脸已经朽掉。
    m.part(5.7, 1, 2.0, 9.3, 1.3, 3.55, "slate")
    m.part(5.85, 1.3, 2.05, 9.15, 1.7, 3.4, "frost_stone")
    m.part(5.75, 1.7, 2.0, 9.25, 1.85, 3.5, "ash_sill")
    sx, sz, y = 7.5, 2.65, 1.85
    for w, d0, d1, a, b, mat in ((.62, .4, .46, 0, .3, "weathered_dark"), (.5, .34, .38, .3, 1.25, "weathered"), (.58, .32, .34, 1.25, 1.95, "weathered"),
                                 (.7, .36, .1, 1.35, 2.1, "hide"), (.66, .4, -.18, .1, 1.4, "hide_dark"), (.2, .2, .2, 1.95, 2.12, "weathered")):
        m.part(sx-w, y+a, sz-d0, sx+w, y+b, sz+d1, mat)
    m.part(sx-.3, y+2.08, sz-.28, sx+.3, y+2.68, sz+.28, "weathered")
    m.part(sx-.36, y+2.42, sz-.34, sx+.36, y+2.86, sz+.12, "hide")
    for s in (-1, 1):
        a, b = sorted((sx+s*.2, sx+s*.38))
        m.part(a, y+2.8, sz-.2, b, y+3.0, sz-.02, "hide")
    m.part(sx-.21, y+2.4, sz+.28, sx-.07, y+2.46, sz+.31, "black_wood")
    m.part(sx-.19, y+2.32, sz+.28, sx-.09, y+2.38, sz+.3, "white")
    m.part(sx-.05, y+2.24, sz+.28, sx+.05, y+2.42, sz+.36, "weathered")
    for k, w in enumerate((.24, .2, .15, .08)):
        m.part(sx-w, y+2.16-k*.16, sz+.27, sx+w*.5, y+2.32-k*.16, sz+.38, "pelt")
    m.part(sx+.08, y+2.12, sz+.12, sx+.32, y+2.66, sz+.3, "weathered_dark")
    m.part(sx-.82, y+1.0, sz-.12, sx-.54, y+1.9, sz+.2, "weathered")
    m.part(sx-.84, y+.9, sz+.1, sx-.56, y+1.14, sz+.62, "weathered")
    m.part(sx-.75, 1.85, sz+.5, sx-.62, y+2.9, sz+.62, "bark")
    m.part(sx-.82, y+2.9, sz+.42, sx-.55, y+3.06, sz+.7, "bronze_pat")
    m.part(sx+.52, y+1.5, sz-.1, sx+.7, y+1.9, sz+.14, "wood_end")
    m.part(sx-.52, y+.72, sz-.36, sx+.52, y+.86, sz+.4, "rope")
    # 台前供着兽角和一只空碗。
    for x in (6.15, 8.75):
        for k, (dx, h) in enumerate(((0, .22), (.06, .2), (.14, .16))):
            s = 1 if x > 7 else -1
            m.part(x+s*dx-.06, 1.85+k*.2, 3.1, x+s*dx+.06, 1.85+k*.2+h, 3.22, "old_bone")
    disc(m, "xz", 7.5, 3.32, 0, .16, 1.85, 1.98, "fired_clay")

    # 屋里的火塘和背风铺位。
    m.fix("campfire[facing=north,lit=false]", 6, 1, 6)
    for x, z in ((5.75, 5.7), (7.2, 5.72), (7.25, 7.1), (5.78, 7.2), (6.5, 7.35), (6.5, 5.5), (5.6, 6.5), (7.4, 6.4)):
        m.part(x-.17, 1, z-.15, x+.17, 1.24, z+.15, "slate" if roll(x, z) < .6 else "cobble")
    m.fix("yuanxian:fur_way_bed[facing=north,part=head]", 3, 1, 6)
    m.fix("yuanxian:fur_way_bed[facing=north,part=foot]", 3, 1, 7, "bed")
    firewood(m, 3.0, 8.5, 4.6, 9.5, 1, 1.0, along="z")
    lantern(m, 5.4, 3.3, 6.8, 1.85, "black_wood")
    jar(m, 4.4, 5.55, 1, .24, .55, "fired_clay", "wood_end")
    m.part(4.1, 1, 6.2, 4.6, 1.34, 6.7, "bark")
    m.part(4.12, 1.34, 6.22, 4.58, 1.36, 6.68, "wood_end")

    # 从屋顶破口灌进来的雪，压着断梁。
    for x, y, z in ((10, 1, 2), (11, 1, 2), (11, 1, 3), (10, 1, 3), (11, 1, 4), (11, 2, 2)):
        m.fix("snow_block", x, y, z)
    for (x, z), n in {(9, 2): 6, (9, 3): 4, (10, 4): 5, (11, 5): 6, (10, 5): 3, (9, 4): 2, (11, 6): 3, (10, 6): 1}.items():
        m.fix(f"snow[layers={n}]", x, 1, z)
    for (x, z), n in {(10, 2): 5, (11, 3): 4, (10, 3): 2}.items():
        m.fix(f"snow[layers={n}]", x, 2, z)
    m.fix("snow[layers=3]", 11, 3, 2)
    log(m, ((9.7, 1.2, 6.4), (11.3, 3.9, 1.9)), .25, "tower_pine", "wood_end")
    log(m, ((8.9, 1.12, 4.6), (11.6, 2.9, 4.9)), .1875, "weathered", "wood_end")
    # 屋外的雪堆和门前的石灯。
    for (x, y, z), n in {(13, 0, 8): 6, (13, 0, 7): 7, (13, 0, 6): 5, (13, 0, 9): 4, (13, 0, 10): 2, (1, 0, 3): 5, (1, 0, 4): 6, (1, 0, 5): 6, (1, 0, 6): 4, (1, 0, 7): 3, (0, 0, 4): 3, (0, 0, 5): 2,
                         (12, 0, 11): 3, (11, 0, 11): 2, (13, 0, 11): 1, (2, 0, 11): 3, (3, 0, 11): 2, (1, 0, 8): 1, (13, 0, 5): 3}.items():
        m.fix(f"snow[layers={n}]", x, y, z)
    lx, lz = 4.6, 12.6
    for w, y0, y1, mat in ((.36, 0, .22, "slate"), (.17, .22, 1.0, "frost_stone"), (.32, 1.0, 1.14, "ash_sill"), (.2, 1.14, 1.55, "linen"), (.4, 1.55, 1.7, "winter_tile"), (.26, 1.7, 1.86, "winter_tile")):
        m.part(lx-w, y0, lz-w, lx+w, y1, lz+w, mat)
    m.part(lx-.4, 1.68, lz-.4, lx+.4, 1.8, lz+.36, "snow")
    m.part(lx-.24, 1.86, lz-.24, lx+.24, 2.0, lz+.24, "snow")
    for dx in (-.24, .16):
        for dz in (-.24, .16):
            m.part(lx+dx, 1.14, lz+dz, lx+dx+.08, 1.55, lz+dz+.08, "slate")
    rocks(m, [(11, 0, 13, "slate", .9), (0, 0, 12, "slate", .6), (14, 0, 12, "slate", .5)])
    m.path([(7, 0, 12), (7, 0, 13), (8, 0, 13), (7, 0, 14)], "gravel")
    give_way(m, [(9, 1, 7)])
    m.approach(7.5, 0, 13.9)
    return m


def desert_grotto():
    """西漠：夯土平顶的小佛堂，东南角连墙带顶都塌了，流沙漫进屋里。"""
    m = Model(16, 15, 63)
    dune = lambda x, z: 1 if x >= 13 and z <= 8 or x >= 12 and z <= 3 else 0
    m.ground("desert", dune)
    m.fill(2, 0, 2, 12, 1, 10, "sandstone", alternate="dune_stone")
    m.part(1.9, .8125, 1.9, 12.1, 1, 10.1, "wind_sill")
    for x in range(3, 11):
        for z in range(3, 9):
            m.part(x+PX/2, .95, z+PX/2, x+1-PX/2, 1, z+1-PX/2, "clay_course" if (x+z) % 2 else "wind_sill")
    for i in range(2):
        m.part(5.4, 0, 10+.5*(1-i), 8.6, .5*(i+1), 10.5+.5*(1-i), "wind_sill")
    f, top, thick = 1, 4.55, .8
    xa, xb, za, zb = 2.6, 11.4, 2.6, 9.4
    parapet = 5.35

    # 夯土墙一版一版地夯出来，墙脚厚墙头薄，风把棱角都磨圆了。
    def rammed(axis, at, a, b, crest, hole=None):
        k, step = 0, .5
        while f+k*step < max(crest(a+(b-a)*i/40) for i in range(41))-.02:
            low = f+k*step
            u, n = a, round((b-a)/.5)
            half = thick/2+.1-.035*k*step*2
            for i in range(n):
                p, q = a+(b-a)*i/n, a+(b-a)*(i+1)/n
                y = min(low+step, crest((p+q)/2))
                if y-low < PX or hole and hole((p+q)/2, low+step/2):
                    continue
                worn = PX*int(blotch(p, low, .8, 5 if axis == "x" else 9)*2.6)
                mat = "rammed" if blotch(p, low, 1.4, 3) > .42 else "rammed_dark"
                m.part(*((p, low, at-half+worn, q, y, at+half-worn) if axis == "x" else (at-half+worn, low, p, at+half-worn, y, q)), mat)
                m.part(*((p, low, at-half+worn+PX, q, low+PX, at+half-worn-PX) if axis == "x" else (at-half+worn+PX, low, p, at+half-worn-PX, low+PX, q)), "adobe_dark")
            k += 1
    south = lambda x: parapet if x < 8.6 else max(1.35, parapet-1.5*(x-8.4)-.6*roll(x, 4))
    east = lambda z: parapet if z < 5.0 else max(1.3, parapet-1.35*(z-4.8)-.7*roll(z, 6))
    door = lambda x, y: 6.1 < x < 7.9 and y < 3.6 or 6.35 < x < 7.65 and y < 4.0
    rammed("x", za, xa-.4, xb+.4, lambda x: parapet)
    rammed("z", xa, za+.4, zb-.4, lambda z: parapet, lambda z, y: 5.5 < z < 6.5 and 2.5 < y < 3.5)
    rammed("z", xb, za+.4, zb-.4, east)
    rammed("x", zb, xa-.4, xb+.4, south, door)
    # 墙头压一道泥坯，四角起墩。
    for a, b, axis, at, crest in ((xa-.4, xb+.4, "x", za, None), (za+.5, zb-.4, "z", xa, None), (za+.5, 5.0, "z", xb, None), (xa-.4, 8.4, "x", zb, None)):
        n = round((b-a)/.5)
        for i in range(n):
            p, q = a+(b-a)*i/n, a+(b-a)*(i+1)/n
            h = parapet+(.18 if i % 2 else .1)
            m.part(*((p, parapet-PX, at-.4, q, h, at+.4) if axis == "x" else (at-.4, parapet-PX, p, at+.4, h, q)), "wind_sill" if i % 2 else "rammed")
    for x, z in ((xa, za), (xb, za), (xa, zb)):
        for w, y0, y1, mat in ((.5, parapet, parapet+.35, "rammed"), (.42, parapet+.35, parapet+.6, "wind_sill"), (.26, parapet+.6, parapet+.8, "rammed")):
            m.part(x-w, y0, z-w, x+w, y1, z+w, mat)
    # 门洞是土坯发的圆拱，外面抹过白灰。
    for i in range(24):
        t = i/23
        x = 6.0+2.0*t
        y = 3.05+(1-(2*t-1)**2)**.5*1.0
        m.part(max(6.0, x-.07), y, zb-.44, min(8.0, x+.07), y+.24, zb+.5, "wind_sill")
    for x in (5.8, 7.95):
        m.part(x, 1, zb-.44, x+.25, 3.2, zb+.5, "wind_sill")
        m.part(x-.06, 2.95, zb-.46, x+.31, 3.1, zb+.54, "clay_course")

    # 平顶：密排的胡杨椽子，铺红柳枝，最上面压一层土。
    hole = lambda x, z: x > 7.4+.7*roll(z, 5) and z > 5.0+.6*roll(x, 8) and x+z > 13.4+.8*roll(x, z)
    m.part(3, top-.62, 5.85, 8.9, top-.3, 6.2, "bark")
    m.part(8.9, top-.56, 5.9, 9.05, top-.36, 6.14, "wood_end")
    for x in (4.9,):
        pole(m, x, 6.02, f, top-.62, .19, "bark", "wind_sill")
        m.part(x-.5, top-.8, 5.85, x+.5, top-.6, 6.2, "wood_trim")
    pole(m, 8.1, 6.02, f, top-.62, .19, "bark", "wind_sill")
    m.part(7.6, top-.8, 5.85, 8.6, top-.6, 6.2, "wood_trim")
    for i in range(16):
        x = 3.2+i*.52
        stop = 10.1
        z = 5.4
        while z < 10 and not hole(x, z):
            z += .125
        if z < 9.9:
            stop = min(z+.2+.5*roll(i, 3), 9)
        r = .11
        m.part(x-r, top-.3, 1.75, x+r, top-.08, stop, "bark")
        m.part(x-r+PX/2, top-.27, 1.7, x+r-PX/2, top-.11, 1.76, "wood_end")
        m.part(x-r+PX/2, top-.27, stop-.01, x+r-PX/2, top-.11, stop+.06, "wood_end")
    for i in range(32):
        for k in range(24):
            x, z = 3.0+i*.25, 3.0+k*.25
            if hole(x+.12, z+.12):
                continue
            m.part(x, top-.12, z, x+.25, top, z+.25, "straw" if (i+k) % 3 else "wood_trim")
            if not hole(x+.4, z+.12) and not hole(x+.12, z+.4):
                m.part(x, top, z, x+.25, top+.3+.08*(blotch(x, z, 1, 4) > .5), z+.25, "rammed" if blotch(x, z, 1.3, 6) > .4 else "desert_sand")

    # 北墙正中的龛：背光画成一圈圈，颜色还在，佛像的脸磨平了。
    nx, nz = 6.9, 3.02
    for i in range(30):
        t = i/29
        x = nx-1.25+2.5*t
        y = 2.75+(1-(2*t-1)**2)**.5*1.25
        m.part(max(nx-1.3, x-.06), y, nz-.1, min(nx+1.3, x+.06), y+.16, nz+.16, "wind_sill")
    for x in (nx-1.36, nx+1.2):
        m.part(x, 1.9, nz-.1, x+.16, 2.85, nz+.16, "wind_sill")
    for r0, r1, mat in ((0, .3, "old_plaster"), (.3, .46, "burgundy"), (.46, .56, "brass"), (.56, .78, "indigo"), (.78, .86, "old_plaster"), (.86, 1.04, "verdigris"), (1.04, 1.12, "brass")):
        disc(m, "xy", nx, 3.02, r0, r1, nz-.06, nz+PX, mat, gap=lambda a, r=r1: blotch(a/40+4, r*3, 1, 7) < .3 and r > .5)
    m.part(nx-1.2, 1.9, nz-.04, nx+1.2, 2.35, nz+PX, "plaster_stain")
    # 龛两边的壁画残片，一列小供养人，掉得只剩几块。
    for side in (-1, 1):
        for k in range(3):
            x = nx+side*(1.75+k*.55)
            if not 3.1 < x < 10.8 or roll(k, side+4, 3) < .15:
                continue
            m.part(x-.2, 1.95, nz-.03, x+.2, 3.2, nz+PX, "old_plaster")
            m.part(x-.11, 2.05, nz, x+.11, 2.6, nz+2*PX, ("burgundy", "indigo", "verdigris")[k])
            m.part(x-.07, 2.6, nz, x+.07, 2.78, nz+2*PX, "dune_stone")
            m.part(x-.09, 2.76, nz, x+.09, 2.84, nz+2*PX, "black_wood")
            disc(m, "xy", x, 2.7, .12, .18, nz, nz+PX*1.5, "brass")
    m.part(3.1, 3.55, nz-.03, 10.7, 3.7, nz+PX, "burgundy")
    for i in range(14):
        x = 3.3+i*.53
        if blotch(x, 9, 1.1, 2) > .36:
            m.part(x, 3.58, nz, x+.22, 3.68, nz+2*PX, "brass" if i % 2 else "indigo")
    # 佛坐在仰莲座上。
    m.part(nx-1.15, 1, 3.1, nx+1.15, 1.35, 4.7, "clay_course")
    m.part(nx-1.05, 1.35, 3.15, nx+1.05, 1.5, 4.6, "wind_sill")
    for k in range(9):
        a = nx-1.0+k*.225
        m.part(a, 1.5, 4.36-.1*abs(k-4)/4, a+.2, 1.78, 4.58-.1*abs(k-4)/4, "lotus_carve" if k % 2 else "wind_sill")
    m.part(nx-.98, 1.5, 3.2, nx+.98, 1.74, 4.4, "wind_sill")
    y, z = 1.74, 3.85
    for w, d0, d1, a, b, mat in ((.86, .42, .56, 0, .36, "pagoda_ochre"), (.46, .36, .2, .36, 1.12, "pagoda_ochre"), (.56, .32, .16, .8, 1.18, "pagoda_ochre"),
                                 (.15, .14, .14, 1.18, 1.3, "dune_stone"), (.27, .25, .25, 1.28, 1.84, "dune_stone"), (.29, .27, .2, 1.68, 1.94, "slate"), (.13, .12, .12, 1.94, 2.08, "slate")):
        m.part(nx-w, y+a, z-d0, nx+w, y+b, z+d1, mat)
    m.part(nx-.05, y+.4, z+.18, nx+.46, y+1.1, z+.24, "dune_stone")
    for k in range(5):
        m.part(nx-.5+k*.11, y+.4+k*.14, z+.19, nx-.34+k*.11, y+.62+k*.14, z+.27, "burgundy")
    m.part(nx-.72, y+.36, z-.1, nx-.5, y+1.0, z+.2, "pagoda_ochre")
    m.part(nx-.66, y+.34, z+.1, nx+.02, y+.52, z+.5, "dune_stone")
    m.part(nx+.5, y+.7, z-.1, nx+.7, y+1.02, z+.14, "adobe_dark")
    for s in (-1, 1):
        a, b = sorted((nx+s*.27, nx+s*.33))
        m.part(a, y+1.32, z-.06, b, y+1.66, z+.08, "dune_stone")
    m.part(nx-.12, y+1.5, z+.25, nx+.14, y+1.58, z+.28, "adobe_dark")
    m.part(nx+.6, 1, 4.86, nx+.95, 1.24, 5.2, "dune_stone")
    m.part(nx+.52, 1, 4.98, nx+.62, 1.18, 5.12, "dune_stone")
    # 供灯和经卷。
    for x in (5.95, 7.85):
        m.part(x-.12, 1, 5.0, x+.12, 1.12, 5.24, "bronze_pat")
        m.part(x-.04, 1.12, 5.08, x+.04, 1.5, 5.16, "bronze_pat")
        m.part(x-.14, 1.5, 4.98, x+.14, 1.6, 5.26, "bronze_pat")

    # 西窗下的铺位，头顶这一片屋顶还在。
    m.fix("yuanxian:rug_way_bed[facing=north,part=head]", 3, 1, 6)
    m.fix("yuanxian:rug_way_bed[facing=north,part=foot]", 3, 1, 7, "bed")
    jar(m, 3.5, 5.5, 1, .26, .7, "fired_clay", "wood_trim")
    jar(m, 4.25, 8.55, 1, .22, .55, "clay_course")
    jar(m, 3.55, 8.6, 1, .3, .8, "fired_clay", "linen")
    m.part(5.35, 1, 7.4, 6.0, 1.36, 8.0, "wood_trim")
    m.part(5.28, 1.36, 7.34, 6.07, 1.43, 8.06, "burgundy")
    m.part(5.5, 1.43, 7.55, 5.72, 1.6, 7.77, "bronze_pat")
    lantern(m, 6.2, 2.85, 6.02, top-.6-2.85, "bark")

    # 流沙从塌角灌进来，越往里越薄。
    for (x, z), (y0, y1) in {(12, 9): (0, 1), (12, 8): (0, 1), (12, 7): (0, 1), (12, 6): (0, 1), (12, 5): (0, 1), (12, 4): (0, 1), (12, 10): (0, 1), (11, 10): (0, 1), (13, 9): (0, 1)}.items():
        for y in range(y0, y1):
            m.fix("sand", x, y, z)
    level = lambda x, z: (dune(int(x), int(z)) if x < 16 and z < 15 else 0)
    slope = lambda x, z: 1.5*max(0, 1-((x-12.2)/4.6)**2-((z-8.2)/2.9)**2)**.9
    for i in range(12*4, 64):
        for k in range(0, 48):
            x, z = i/4, k/4
            base = 1 if (int(x), 0, int(z)) in m.fixed or dune(int(x), int(z)) else 0
            h = (.42+.4*blotch(x, z, 2.2, 6))*max(0, min(1, (x-11.6)/1.2))*(1 if base else 0)
            if h > PX and (int(x), base, int(z)) not in m.fixed:
                m.part(x, base, z, x+.25, base+h, z+.25, "desert_sand")
    for i in range(7*4, 13*4):
        for k in range(5*4, 11*4):
            x, z = i/4, k/4
            h = slope(x+.12, z+.12)*(.88+.24*blotch(x, z, .8, 3))
            if h > PX and not (z >= 9 and x < 10.4):
                m.part(x, 1, z, x+.25, 1+h, z+.25, "desert_sand")
    sandy = {(x, z) for x, y, z in m.fixed if y == 0 and m.fixed[x, y, z].endswith("sand")} | {(x, z) for x in range(16) for z in range(15) if dune(x, z)}
    for i in range(8*4, 64):
        for k in range(0, 60):
            x, z = i/4, k/4
            if (int(x), int(z)) in sandy or (int(x), 0, int(z)) in m.cells:
                continue
            d = min(max(0, a-x-.12, x+.12-a-1)**2+max(0, b-z-.12, z+.12-b-1)**2 for a, b in sandy)**.5
            h = .95-(d+.25*blotch(x, z, .9, 5))/1.7
            if h > PX:
                m.part(x, 0, z, x+.25, h, z+.25, "desert_sand")
    for x0, z0, x1, z1 in ((9.2, 6.4, 9.9, 6.9), (8.6, 8.2, 9.1, 8.6), (9.9, 5.4, 10.5, 5.9)):
        m.part(x0, 1, z0, x1, 1.75, z1, "rammed_dark")
        m.part(x0+.1, 1.75, z0+.1, x1-.12, 1.9, z1-.1, "rammed")
    log(m, ((8.3, 1.12, 7.3), (10.8, 3.0, 9.1)), .22, "bark", "wood_end")
    log(m, ((7.9, 1.1, 8.3), (10.2, 1.9, 6.3)), .1875, "bark", "wood_end")

    # 门前搭着破凉棚，角上立一座小塔。
    for x in (5.3, 8.7):
        pole(m, x, 12.2, 0, 3.1, .12, "bark", None, [(2.75, .12, "rope")])
    m.part(5.0, 3.05, 12.12, 9.0, 3.2, 12.28, "bark")
    for x in (5.3, 8.7):
        stroke(m, [(x, 3.12, 12.2), (x, 3.72, 9.85)], .125, "bark")
    for i in range(27):
        for k in range(10):
            x, z = 5.1+i*.14, 9.9+k*.25
            torn = x > 7.1 and z > 11.2-.9*roll(i, 5) or x < 6 and z > 12.1-.5*roll(i, 9)
            if not torn:
                y = 3.72-.6*(z-9.85)/2.35-.14*(1-((x-7)/1.9)**2)*(.4+(z-9.9)/2.6)
                m.part(x, y, z, x+.14, y+PX+.02, z+.25, "burgundy" if int((x-5.1)/.56) % 2 else "dune_fabric")
    tx, tz = 2.2, 12.4
    for w, y0, y1, mat in ((.85, 0, .3, "dune_stone"), (.72, .3, .5, "wind_sill"), (.6, .5, .9, "rammed"), (.68, .9, 1.02, "wind_sill")):
        m.part(tx-w, y0, tz-w, tx+w, y1, tz+w, mat)
    for r, y0, y1 in ((.5, 1.02, 1.3), (.56, 1.3, 1.62), (.48, 1.62, 1.86), (.34, 1.86, 2.0)):
        disc(m, "xz", tx, tz, 0, r, y0, y1, "old_plaster")
    m.part(tx-.24, 2.0, tz-.24, tx+.24, 2.2, tz+.24, "wind_sill")
    for k in range(5):
        disc(m, "xz", tx, tz, 0, .24-k*.04, 2.2+k*.14, 2.28+k*.14, "clay_course")
        m.part(tx-.07, 2.26+k*.14, tz-.07, tx+.07, 2.36+k*.14, tz+.07, "wind_sill")
    m.part(tx-.05, 2.88, tz-.05, tx+.05, 3.12, tz+.05, "bronze_pat")
    jar(m, 10.3, 11.6, 0, .34, .85, "fired_clay")
    m.path([(6, 0, 11), (7, 0, 11), (7, 0, 12), (6, 0, 13), (7, 0, 14), (6, 0, 14)], "gravel")
    give_way(m, [(4, 1, 3)])
    grow(m, "dead_bush", [(13, 0, 12), (0, 0, 9), (10, 0, 13), (14, 0, 11), (1, 0, 5)])
    m.approach(7.0, 0, 14.2)
    return m


def rooted_hall():
    """南疆：老树骑在庙墙上，树根顺着台阶爬下来，后墙被根顶开了口子。"""
    m = Model(16, 15, 64)
    m.ground("rainforest", lambda x, z: 0)
    m.fill(3, 0, 3, 14, 1, 11, "mossstone", alternate="cobble")
    m.part(2.9, .8125, 2.9, 14.1, 1, 11.1, "pagoda_stone")
    for x in range(4, 13):
        for z in range(4, 10):
            m.part(x+PX/2, .95, z+PX/2, x+1-PX/2, 1, z+1-PX/2, "moss" if blotch(x, z, 1.7, 3) > .62 else "pagoda_stone" if roll(x, z) < .6 else "mossstone")
    for i in range(2):
        m.part(7.2, 0, 11+.5*(1-i), 10.3, .5*(i+1), 11.5+.5*(1-i), "pagoda_stone")
    for x in (6.85, 10.3):
        m.part(x, 0, 11, x+.35, .7, 12.1, "mossstone")
        m.part(x-.04, .7, 10.95, x+.39, .85, 12.15, "pagoda_stone_cap")
    f, top = 1, 4.35
    xs, zb, zf = (3.7, 7.1, 10.4, 13.3), 3.7, 10.2

    trunk = [(2, 2), (3, 2), (2, 3), (3, 3)]
    lost = lambda x, z: x < 5.7+.9*roll(z, 3)-.35*max(0, z-6) and z < 8.2+.8*roll(x, 6) or x < 4.6 and z < 9
    roof = Gable(m, "x", (2.5, 14.5), 6.95, 4.45, 4.55, 3.0, ("forest_shingle", "rain_tile_deep", "rain_tile_cap"), curve=1.4, lift=.55, lost=lost)
    rows = (zb, 5.3, 6.95, 8.6, zf)
    roof.purlins(rows, "rain_wood", keep=lambda x, z: x > 5.2 or z > 8)
    roof.rafters([4.9+i*.45 for i in range(6)], "weathered", lambda x, z: x > 4.8+.9*roll(x, z > 7) and (3.4 < z < 8.6))
    for x in xs:
        for z in (zb, zf):
            if (x, z) != (3.7, zb):
                pole(m, x, z, f, top, .22, "rain_wood", "pagoda_stone_cap", [(1.9, .1, "bronze_pat")])
    roof.trusses((7.1, 10.4, 13.3), (zb, zf), rows, top, "rain_wood", "wood_trim")
    for z, a in ((zf, 3.3), (zb, 5.4)):
        m.part(a, top-.4, z-.12, 13.7, top-.05, z+.12, "rain_wood")
    for x in xs:
        m.part(x-.3, top-.05, zf-.14, x+.3, top+.1, zf+.55, "wood_trim")
        m.part(x-.12, top-.35, zf+.1, x+.12, top-.05, zf+.42, "verdigris")
    roof.eaves("wood_trim")
    roof.barge(14.5, 1, "rain_wood", boss="verdigris")
    roof.ridge("rain_tile_deep", "rain_tile_cap", ends="rain_tile_cap")
    for (i, j), y in roof.rows.items():
        x, z = 2.5+i*.5, 2.5+j*.5
        if blotch(x, z, 1.4, 12) > .6 and x < 11:
            m.part(x, y-PX, z, x+.5, y+PX, z+.5, "moss", True)

    # 石墙只砌到腰，上半是竹编的壁板，靠树的这边早没了。
    stones = ("mossstone", "pagoda_stone", "cobble")
    masonry(m, "x", zb, 5.4, 13.1, f, lambda x: 2.1 if x > 6.2 else 1.3+.7*roll(x, 3), .46, stones, "slate", course=.36)
    masonry(m, "z", 13.3, zb+.2, zf-.2, f, lambda z: 2.1, .46, stones, "slate", course=.36)
    masonry(m, "x", zf, 3.9, 6.9, f, lambda x: 1.7, .4, stones, "slate", course=.36)
    masonry(m, "x", zf, 10.6, 13.1, f, lambda x: 1.7, .4, stones, "slate", course=.36)

    def woven(axis, at, a, b, y0, y1, gone=None):
        """竹篾编的壁，经纬交错。"""
        put = lambda p, ya, r, q, yb, mat: m.part(*((p, ya, at-r, q, yb, at+r) if axis == "x" else (at-r, ya, p, at+r, yb, q)), mat)
        n, k = round((b-a)/.25), round((y1-y0)/.25)
        row = [round((y0+(y1-y0)*j/k)*16)/16 for j in range(k+1)]
        for i in range(n):
            for j in range(k):
                u, y = a+(b-a)*i/n, y0+(y1-y0)*j/k
                if gone and gone(u, y):
                    continue
                put(u, row[j], PX, u+(b-a)/n, row[j+1], "wet_bamboo" if (i+j) % 2 else "bamboo")
        for u in (a, (a+b)/2-.05, b-.1):
            put(u, y0, .09, u+.1, y1, "rain_wood")
        put(a, y0, .11, b, y0+.1, "rain_wood")
        put(a, y1-.1, .09, b, y1, "rain_wood")
    woven("x", zb, 7.3, 10.2, 2.0, top-.4, lambda x, y: x < 7.9 and y > 2.9+blotch(x, y, .5, 2))
    woven("x", zb, 10.6, 13.1, 2.0, top-.4)
    woven("z", 13.3, zb+.2, zf-.2, 2.0, top-.05, lambda z, y: blotch(z, y, .7, 5) > .74)
    roof.tympanum(13.3, zb, zf, top-.08, .125, "wet_bamboo")
    lattice(m, "x", zf, 10.65, 13.05, 1.7, top-.4, "rain_wood", "wood_trim", gone=lambda u, y: blotch(u, y, .6, 4) > .78)
    for x in (4.0, 6.75):
        m.part(x, 1.7, zf-.07, x+.12, top-.4, zf+.07, "rain_wood")

    # 供着的是石刻的傩面神，长角、阔口，坐在鼓形石墩上。
    sx, sz = 8.75, 5.0
    for r, y0, y1, mat in ((.95, 1, 1.18, "pagoda_stone"), (.82, 1.18, 1.62, "mossstone"), (.92, 1.62, 1.78, "pagoda_stone_cap")):
        disc(m, "xz", sx, sz, 0, r, y0, y1, mat)
    y = 1.78
    for w, d0, d1, a, b, mat in ((.62, .4, .5, 0, .34, "pagoda_stone"), (.48, .34, .32, .34, .95, "pagoda_stone"), (.56, .32, .28, .72, .98, "mossstone"),
                                 (.5, .32, .34, 1.0, 1.78, "pagoda_stone"), (.56, .34, .26, 1.3, 1.62, "pagoda_stone"), (.44, .3, .3, 1.78, 1.94, "mossstone")):
        m.part(sx-w, y+a, sz-d0, sx+w, y+b, sz+d1, mat)
    face = sz+.34
    for s in (-1, 1):
        a, b = sorted((sx+s*.1, sx+s*.4))
        m.part(a, y+1.4, face-.02, b, y+1.62, face+.06, "pagoda_stone_cap")
        a, b = sorted((sx+s*.16, sx+s*.31))
        m.part(a, y+1.44, face, b, y+1.57, face+.1, "black_wood")
        a, b = sorted((sx+s*.2, sx+s*.27))
        m.part(a, y+1.48, face+.02, b, y+1.55, face+.13, "cool")
        a, b = sorted((sx+s*.08, sx+s*.44))
        m.part(a, y+1.62, face-.02, b, y+1.7, face+.12, "mossstone")
        a, b = sorted((sx+s*.56, sx+s*.68))
        m.part(a, y+1.3, sz-.1, b, y+1.62, sz+.1, "pagoda_stone_cap")
        for k in range(4):
            c, w = sx+s*(.3+k*.13), .1-k*.018
            m.part(c-w, y+1.86+k*.15, sz-.08+k*.01, c+w, y+2.03+k*.15, sz+.1-k*.01, "old_bone")
        a, b = sorted((sx+s*.3, sx+s*.7))
        m.part(a, y+.1, sz+.1, b, y+.42, sz+.66, "pagoda_stone")
        m.part(a, y+.28, sz+.3, b, y+.5, sz+.56, "mossstone" if s > 0 else "pagoda_stone")
        a, b = sorted((sx+s*.48, sx+s*.7))
        m.part(a, y+.4, sz-.1, b, y+.96, sz+.24, "pagoda_stone")
    m.part(sx-.07, y+1.2, face, sx+.07, y+1.48, face+.14, "pagoda_stone_cap")
    m.part(sx-.36, y+1.04, face-.02, sx+.36, y+1.2, face+.06, "black_wood")
    for k in range(5):
        x = sx-.32+k*.135
        m.part(x, y+1.06+(.06 if k in (0, 4) else 0), face, x+.09, y+1.17, face+.09, "old_bone")
    disc(m, "xy", sx, y+1.82, 0, .1, face-.06, face+.05, "verdigris")
    m.part(sx-.4, y+.55, sz+.3, sx+.4, y+.72, sz+.36, "burgundy")
    m.part(sx-.09, y+.1, sz+.3, sx+.09, y+.72, sz+.38, "burgundy")
    # 供品：陶碗、果子，还有挂满的布条。
    for x, z, mat in ((7.95, 6.25, "fired_clay"), (8.75, 6.45, "bronze_pat"), (9.55, 6.25, "fired_clay")):
        disc(m, "xz", x, z, 0, .2, 1, 1.1, mat)
        disc(m, "xz", x, z, .12, .22, 1.1, 1.2, mat)
    for x, z in ((7.88, 6.18), (8.0, 6.3), (9.5, 6.2)):
        m.part(x-.06, 1.1, z-.06, x+.06, 1.24, z+.06, "burgundy" if x < 9 else "yellow_leaf")
    for i in range(11):
        x = 7.45+i*.26
        if abs(x+.06-sx) < .62:
            continue
        n = .55+.5*roll(i, 4)
        m.part(x, top-.42-n, 7.0, x+.12, top-.3, 7.05, ("burgundy", "indigo", "linen", "green_cloth")[i % 4])
    m.part(7.1, top-.34, 6.96, 10.4, top-.26, 7.08, "rope")

    # 右边干爽，竹榻靠着壁板。
    m.fix("yuanxian:bamboo_way_bed[facing=north,part=head]", 12, 1, 5)
    m.fix("yuanxian:bamboo_way_bed[facing=north,part=foot]", 12, 1, 6, "bed")
    m.fix("campfire[facing=north,lit=false]", 10, 1, 7)
    for x, z in ((9.8, 6.8), (11.2, 6.75), (11.25, 8.15), (9.75, 8.2), (10.5, 8.3)):
        m.part(x-.15, 1, z-.13, x+.15, 1.2, z+.13, "mossstone" if x > 10 else "cobble")
    jar(m, 12.6, 8.5, 1, .27, .75, "fired_clay", "wood_trim")
    jar(m, 12.05, 9.2, 1, .22, .5, "red_brick")
    m.part(12.35, 1, 4.1, 12.95, 1.4, 4.7, "wet_bamboo")
    m.part(12.3, 1.36, 4.05, 13.0, 1.44, 4.75, "rain_wood")
    lantern(m, 11.8, 2.95, 7.6, 2.0, "rain_wood")
    m.part(10.5, top-.14, 7.54, 13.2, top-.02, 7.66, "rain_wood")
    m.part(11.77, 4.3, 7.57, 11.83, 4.32, 7.63, "rain_wood")

    # 大树用原版丛林木：树干骑在西北角，树根翻过墙基、台面和台阶。
    logs = {}
    for x, z in trunk:
        for y in range(0, 10):
            logs[x, y, z] = "y"
    for x, y, z, axis in ((1, 0, 2, "x"), (0, 0, 2, "x"), (1, 0, 4, "z"), (1, 0, 5, "z"), (2, 0, 1, "z"), (4, 1, 2, "x"), (4, 0, 2, "y"), (5, 0, 2, "x"), (6, 0, 2, "x"), (4, 1, 3, "x"),
                          (2, 1, 4, "z"), (2, 0, 4, "y"), (2, 0, 5, "z"), (2, 0, 6, "z"), (2, 0, 7, "z"), (3, 1, 4, "z"), (3, 1, 5, "z"), (4, 1, 5, "x"), (4, 1, 6, "z"), (4, 1, 7, "z"), (5, 1, 8, "z"), (4, 1, 8, "x"),
                          (1, 1, 3, "y"), (1, 0, 3, "y"), (3, 2, 4, "y"), (2, 2, 4, "y"), (1, 0, 6, "x"), (0, 0, 6, "x"), (2, 0, 8, "x"), (1, 0, 8, "x"), (1, 0, 9, "z"),
                          (4, 7, 3, "x"), (5, 7, 3, "x"), (5, 8, 3, "y"), (6, 8, 3, "x"), (1, 8, 3, "x"), (0, 8, 3, "x"), (3, 8, 4, "z"), (3, 8, 5, "z"), (3, 9, 6, "z")):
        logs[x, y, z] = axis
    for (x, y, z), axis in logs.items():
        m.cells.pop((x, y, z), None)
        m.fix(f"jungle_{'log' if axis == 'y' and (x, z) in trunk else 'wood'}[axis={axis}]", x, y, z)
    give_way(m, [(6, 1, 4)])
    taken = lambda c: c in m.fixed or c in m.cells or any(p[0] < c[0]+1 and p[3] > c[0] and p[1] < c[1]+1 and p[4] > c[1] and p[2] < c[2]+1 and p[5] > c[2] for p in m.parts)
    crown = set()
    for a, b, c, rx, ry, rz in ((2.8, 10.4, 2.8, 3.0, 1.9, 2.9), (6.0, 9.6, 3.2, 2.4, 1.3, 2.3), (3.4, 10.0, 6.2, 2.4, 1.4, 2.0), (1.0, 9.4, 3.4, 1.7, 1.2, 2.1)):
        for x in range(0, 10):
            for z in range(0, 10):
                for y in range(8, 13):
                    d = ((x+.5-a)/rx)**2+((y+.5-b)/ry)**2+((z+.5-c)/rz)**2
                    if d < 1.0-.22*roll(x, y, z) and not taken((x, y, z)):
                        crown.add((x, y, z))
    for c in sorted(crown):
        m.fix("jungle_leaves[persistent=true]", *c)
    # 藤蔓贴着树干和树冠边缘垂下来。
    solid = {c for c, s in m.fixed.items() if "jungle_" in s}
    sides = (("north", 0, -1), ("south", 0, 1), ("west", -1, 0), ("east", 1, 0))
    for x, y, z, n in ((4, 6, 2, 3), (1, 6, 2, 4), (4, 5, 3, 0), (0, 7, 2, 0), (2, 7, 4, 4), (6, 7, 3, 3), (3, 7, 5, 0), (4, 8, 5, 3), (1, 7, 3, 3), (3, 6, 4, 3), (2, 8, 8, 3), (7, 8, 4, 2), (2, 5, 1, 4)):
        faces = [k for k, dx, dz in sides if (x+dx, y, z+dz) in solid]
        if not faces:
            continue
        state = "vine[" + ",".join(f"{k}={'true' if k == faces[0] else 'false'}" for k in ("east", "north", "south", "up", "west")) + "]"
        for i in range(n):
            if taken((x, y-i, z)):
                break
            m.fix(state, x, y-i, z)
    grow(m, "fern", [(x, 0, z) for x, z in ((0, 4), (0, 10), (5, 12), (11, 12), (14, 7), (14, 12), (12, 13), (4, 13), (13, 2), (15, 4))] + [(5, 1, 5), (4, 1, 9)])
    grow(m, "short_grass", [(x, 0, z) for x, z in ((1, 11), (3, 12), (6, 13), (12, 11), (14, 10), (9, 2), (11, 1), (0, 12), (15, 9), (2, 13), (15, 13))])
    grow(m, "moss_carpet", [(x, 0, z) for x, z in ((1, 7), (3, 11), (5, 11), (7, 1), (14, 4))] + [(5, 1, 4)])
    rocks(m, [(13, 0, 12, "mossstone", .8), (8, 0, 1, "mossstone", .6)])
    m.approach(8.75, 0, 13.6)
    return m
