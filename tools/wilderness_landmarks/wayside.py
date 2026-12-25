"""九座行旅小结构：林溪歇脚棚、赭溪望兽台、悬根索台、背风火塘、雪脊量风标、潮沟旧网架、贝脊引航灯、苇沼浮筏渡、曲水寄笺桥。"""
from math import cos, pi, sin

from .geometry import Model
from .joinery import (PX, boards, brace, coursed, firewood, glyph, jar, lantern, line, lobes, pole, ribbon, seat, stroke, table, thatch)
from .pavilions import beam, bear_roof, octagon, rail, rocks, roof, steps
from .towers import flight, stair_posts

CREEK_TILE = ("dark_tile", "ink_tile_deep", "slate")
RAIN_TILE = ("rain_tile", "rain_tile_deep", "rain_tile_cap")
WINTER_TILE = ("winter_tile", "ink_tile_deep", "winter_tile_rim")
SEA_TILE = ("teal_tile", "rain_tile_deep", "pagoda_glaze_edge")

BEASTS = {
    "deer": """
..#.#.........
#.##..........
.##...........
.###..........
#####.........
..############
...##########.
...##########.
...#.#....#.#.
...#.#....#.#.
...#.#....#.#.""",
    "boar": """
.....####.....
...########...
..###########.
.############.
##############
#.###########.
...#.#...#.#..
...#.#...#.#..""",
    "crane": """
.##.......
#.#.......
..#.......
..#.......
..######..
...#######
....####..
.....#....
.....#....
....##....""",
}


def silhouette(m, name, x, y, z, mat):
    """贴在板面上的一像素厚剪影，板面朝东，图案沿 z 展开。"""
    rows = BEASTS[name].strip("\n").split("\n")
    for j, row in enumerate(reversed(rows)):
        start = None
        for i, char in enumerate(row+"."):
            if char == "#" and start is None:
                start = i
            elif char != "#" and start is not None:
                m.part(x, y+j*PX, z+start*PX, x+PX, y+(j+1)*PX, z+i*PX, mat)
                start = None


def ridge(m, x0, z0, x1, z1, y, deep, cap, end="bronze_pat"):
    """屋脊：垫瓦、脊筒和两头的脊饰。"""
    along = x1-x0 > z1-z0
    m.part(x0, y-.1875, z0, x1, y+.0625, z1, deep, True)
    if along:
        m.part(x0+.0625, y+.0625, z0+.125, x1-.0625, y+.25, z1-.125, cap, True)
        for a, b in ((x0, x0+.4375), (x1-.4375, x1)):
            m.part(a, y+.125, z0+.0625, b, y+.375, z1-.0625, deep, True)
            c = a+.0625 if a == x0 else a+.1875
            m.part(c, y+.375, z0+.125, c+.1875, y+.5625, z1-.125, end, True)
    else:
        m.part(x0+.125, y+.0625, z0+.0625, x1-.125, y+.25, z1-.0625, cap, True)
        for a, b in ((z0, z0+.4375), (z1-.4375, z1)):
            m.part(x0+.0625, y+.125, a, x1-.0625, y+.375, b, deep, True)
            c = a+.0625 if a == z0 else a+.1875
            m.part(x0+.125, y+.375, c, x1-.125, y+.5625, c+.1875, end, True)


def creek_rest():
    m = Model(11, 9, 3)
    m.ground("oakbank", lambda x, z: -1 if x <= 1 else (1 if z == 0 and x >= 8 else 0))
    m.water(0, 0, 2, 9, -1, 0)
    # 石台一格高，前面两级踏步。
    m.fill(3, -1, 1, 10, 0, 7, "dressed", alternate="mossstone")
    m.part(3.0625, 0, 1.0625, 9.9375, .5625, 6.9375, "dressed")
    m.part(3, .5625, 1, 10, .8125, 7, "pave_edge")
    for x in (4.5, 6.25, 8.0):
        m.part(x, 0, 6.875, x+.125, .5625, 6.9375, "dark_stone")
    boards(m, 3.1875, 1.1875, 9.8125, 6.8125, 1, "oak", "dark_oak", depth=.1875)
    steps(m, 5, 8, 3, 2, material="dressed")
    for x in (4.5, 8.0625):
        m.part(x, 0, 7, x+.4375, .6875, 7.8125, "mossstone")
        m.part(x, .6875, 7, x+.4375, .8125, 7.5, "pave_edge")

    xl, xr, zb, zf = 3.5, 9.5, 1.5, 6.5
    band = lambda *ys: [(y, .125, "bronze_pat") for y in ys]
    for x in (xl, xr):
        pole(m, x, zb, 1, 3.375, .1875, "cedar", "pave_edge", band(1.4375))
        pole(m, x, zf, 1, 4.25, .1875, "cedar", "pave_edge", band(1.4375))
    beam(m, (xl-.6, zb), (xr+.6, zb), 3.125, "cedar", .375)
    beam(m, (xl-.6, zf), (xr+.6, zf), 3.9375, "cedar", .375)
    for x in (xl, xr):
        m.part(x-.15, 2.875, zb-.5, x+.15, 3.125, zf+.5, "cedar")
        m.part(x-.21, 2.8125, zf-.625, x+.21, 2.9375, zf+.6875, "wood_trim")
        m.part(x-.125, 3.125, 5.3125, x+.125, 4.5, 5.5625, "cedar")
        m.part(x-.21, 4.25, 5.125, x+.21, 4.5, 5.75, "wood_trim")
        brace(m, (zf-.1, 3.2), (5.6, 4.1), .125, "wood_trim", ("x", x))
    m.part(2.4375, 4.4375, 5.3125, 10.5625, 4.6875, 5.5625, "cedar", True)

    def cover(x, z):
        end = max(0, (abs(x-6.5)-3.1)/1.4)
        fall = 4.95-1.95*((5.5-z)/5.5)**.82 if z < 5.5 else 4.95-1.08*((z-5.5)/3)**.84
        edge = max(0, (abs(z-4.6)-2.6)/2)
        return fall+.22*end*edge
    roof(m, (2, 0), (18, 17), cover, CREEK_TILE, "z")
    ridge(m, 2.1875, 5.1875, 10.8125, 5.6875, 5.125, "ink_tile_deep", "slate")
    for i in range(10):
        x = 2.25+i*.9375
        for a, b, low in ((7.375, 8.3125, cover(x, 8.25)), (.1875, 1.0, cover(x, .25))):
            m.part(x, low-.4375, a, x+.125, low-.3125, b, "wood_trim", True)
    bear_roof(m, ((xl, zb), (xr, zb), (xl, zf), (xr, zf)), 3.5, "wood_trim")

    # 背墙半截板、半截直棂，里侧一条货架。
    for i in range(11):
        x = 3.75+i*.5
        m.part(x, 1.0625, 1.4375, x+.4375, 2.125, 1.5625, "spruce")
    for x0, x1 in ((3.6875, 9.3125),):
        m.part(x0, 1.0, 1.375, x1, 1.125, 1.625, "cedar")
        m.part(x0, 2.125, 1.375, x1, 2.25, 1.6875, "cedar")
    for i in range(14):
        x = 3.9375+i*.375
        m.part(x, 2.25, 1.46875, x+.0625, 3.125, 1.53125, "wood_trim")
    m.part(5.5, 2.3125, 1.5625, 9.25, 2.375, 1.9375, "oak")
    for x in (5.6875, 7.25, 8.9375):
        m.part(x, 2.125, 1.625, x+.125, 2.3125, 1.875, "cedar")
    for x, r, h, mat, lid in ((5.95, .16, .4, "fired_clay", "linen"), (6.45, .13, .3, "slate", None),
                              (6.9, .17, .44, "fired_clay", "burgundy"), (7.55, .13, .32, "slate", "linen"), (8.6, .16, .38, "fired_clay", None)):
        jar(m, x, 1.75, 2.375, r, h, mat, lid)
    m.fix("barrel[facing=up]", 8, 1, 2, "exchange")
    # 米袋靠在木桶旁。
    m.part(7.125, 1, 2.0625, 7.8125, 1.5, 2.5625, "linen")
    m.part(7.25, 1.5, 2.125, 7.6875, 1.625, 2.5, "linen")
    m.part(7.375, 1.625, 2.25, 7.5625, 1.75, 2.4375, "straw")
    m.part(6.5, 1, 2.125, 7.0625, 1.375, 2.625, "straw")
    m.part(6.625, 1.375, 2.25, 6.9375, 1.5, 2.5, "rope")
    rail(m, (xl, 2.2), (xl, 6.1), 1, "cedar")
    rail(m, (xr, 2.0), (xr, 6.1), 1, "cedar")
    # 茶桌、条凳、壶和碗。
    table(m, 5.5, 3.3125, 7.25, 4.3125, 1, "oak", "cedar", .75)
    jar(m, 6.0, 3.8, 1.75, .14, .3, "slate", "bronze_pat")
    m.part(6.125, 1.875, 3.75, 6.25, 1.9375, 3.8125, "slate")
    for x, z in ((6.55, 3.62), (6.9, 4.0), (6.5, 4.06)):
        m.part(x-.06, 1.75, z-.06, x+.07, 1.8125, z+.07, "white")
    seat(m, 5.4375, 4.625, 7.3125, 5.0, 1, "oak", "cedar")
    seat(m, 3.875, 3.25, 4.25, 5.75, 1, "oak", "cedar")
    # 前檐挂灯、草帽和两束晾着的草药。
    lantern(m, 4.6, 3.0, 6.5, .9375, "cedar")
    lantern(m, 8.4, 3.0, 6.5, .9375, "cedar")
    for i, (z, mat) in enumerate(((3.1, "straw"), (3.65, "green_cloth"), (4.2, "straw"))):
        m.part(9.4375, 2.6875, z, 9.5, 2.875, z+.0625, "rope")
        m.part(9.375, 2.1875, z-.0625, 9.5625, 2.6875, z+.125, mat)
        m.part(9.3125, 2.0625, z-.125, 9.625, 2.25, z+.1875, mat)
    # 屋侧柴垛和茶幌。
    firewood(m, 10.0625, 2.5, 10.75, 5.5, 0, 1.25)
    for z in (2.375, 5.5):
        m.part(10.125, 0, z, 10.25, 1.5, z+.125, "cedar")
        m.part(10.5625, 0, z, 10.6875, 1.5, z+.125, "cedar")
    pole(m, 9.75, 8.25, 0, 3.125, .09, "cedar", "mossstone")
    m.part(8.75, 2.875, 8.1875, 9.9375, 2.9375, 8.3125, "cedar")
    m.part(8.8125, 1.3125, 8.21875, 9.5, 2.875, 8.28125, "linen")
    for y in (1.3125, 2.75):
        m.part(8.8125, y, 8.1875, 9.5, y+.125, 8.3125, "indigo")
    glyph(m, "茶", 8.8125, 1.6875, 8.28125, "burgundy")
    m.fix("oak_sign[rotation=0]", 3, 0, 8, "guide")
    m.path([(6, 0, 8), (5, 0, 8), (7, 0, 8)])
    rocks(m, [(2, 0, 0, "mossstone", .9), (2, 0, 6, "mossstone", .45), (10, 0, 7, "mossstone", .6), (1, -1, 3, "mossstone", 1.1)])
    m.approach(6.4, 0, 8.6)
    return m


def creek_lookout():
    m = Model(12, 11, 4)
    floor = lambda x, z: -2 if z < 2+x//5 else (-1 if z < 4+x//7 else 0)
    m.ground("ochre", floor)
    m.water(0, 0, 12, 5, -2, 0)
    # 溪岸一侧架空，木柱落在毛石脚上。
    xs, zf, zb = (2.5, 6.0, 9.5), 3.5, 8.5
    for x in xs:
        for z in (zf, zb):
            base = floor(int(x), int(z))
            m.part(x-.4375, base-.25, z-.4375, x+.4375, base+.3125, z+.4375, "red_rock")
            m.part(x-.3125, base+.3125, z-.3125, x+.3125, base+.4375, z+.3125, "canyon_stone")
            pole(m, x, z, base+.4375, 6.0 if z == zf and x != 6.0 else 1.5, .21875, "cedar")
    for z in (zf, zb):
        m.part(2, 1.4375, z-.15, 10, 1.6875, z+.15, "cedar")
    for x in (2.1875, 3.25, 4.3125, 5.375, 6.4375, 7.5, 8.5625, 9.625):
        m.part(x, 1.625, 3.0625, x+.1875, 1.8125, 9, "wood_trim")
    boards(m, 2, 3, 10, 9, 2, "oak", "dark_oak", depth=.1875)
    m.part(2, 1.75, 3, 10, 1.9375, 3.0625, "cedar")
    for x0, x1 in ((2.5, 6.0), (6.0, 9.5)):
        for z in (zf, zb):
            brace(m, (x0+.15, .5), (x0+.85, 1.45), .125, "wood_trim", ("z", z))
            brace(m, (x1-.15, .5), (x1-.85, 1.45), .125, "wood_trim", ("z", z))
    flight(m, 5, 8, 11, 0, 4, -1, "oak", "cedar")
    for x in (5.1, 7.9):
        stair_posts(m, x, 11, 0, 4, -1, "cedar")
        m.part(x-.0625, 2, 8.84375, x+.0625, 2.9375, 8.96875, "cedar")

    # 门架：双层横梁夹直棂，梁头出榫，压一条瓦顶。
    for x in (2.5, 9.5):
        for y, w in ((4.625, .3125), (4.875, .4375), (5.8125, .4375)):
            m.part(x-w, y, zf-.21875, x+w, y+.1875, zf+.21875, "wood_trim")
        m.part(x-.21875, 5.9375, zf-.625, x+.21875, 6.125, zf+.625, "wood_trim")
        for side in (-1, 1):
            brace(m, (zf+side*.2, 5.1), (zf+side*.85, 5.9), .125, "cedar", ("x", x))
    beam(m, (1.75, zf), (10.25, zf), 5.0625, "cedar", .3125)
    beam(m, (1.5, zf), (10.5, zf), 5.875, "cedar", .375)
    # 梁背垫一条脊檩，挑头上各搁一条檐檩，瓦顶落在三条檩上。
    m.part(1.5, 6.125, zf-.125, 10.5, 6.375, zf+.125, "cedar")
    for z in (zf-.625, zf+.5):
        m.part(1.5, 6.0625, z, 10.5, 6.1875, z+.125, "cedar")
    for i in range(13):
        x = 3.125+i*.53125
        m.part(x, 5.3125, zf-.0625, x+.0625, 5.8125, zf+.0625, "wood_trim")
    m.part(4.9375, 4.8125, zf+.125, 7.0625, 5.8125, zf+.3125, "cedar")
    m.part(5.0625, 4.9375, zf+.3125, 6.9375, 5.6875, zf+.375, "paper")
    glyph(m, "望", 5.1875, 4.96875, zf+.375, "black_wood")
    glyph(m, "溪", 6.125, 4.96875, zf+.375, "black_wood")

    def cap(x, z):
        end = max(0, (abs(x-6)-3.6)/1.4)
        return 6.75-.5*(abs(z-3.5)/1.5)**.85+.2*end
    roof(m, (1, 2), (20, 6), cap, CREEK_TILE, "z")
    ridge(m, 1.125, 3.25, 10.875, 3.75, 6.9375, "ink_tile_deep", "slate")
    lantern(m, 3.5, 4.0, 3.5, 1.0625, "cedar")
    lantern(m, 8.5, 4.0, 3.5, 1.0625, "cedar")

    for a, b in (((2.8, 3.25), (9.2, 3.25)), ((2.1875, 3.9), (2.1875, 8.75)), ((9.8125, 3.9), (9.8125, 8.75)),
                 ((2.2, 8.8125), (4.8, 8.8125)), ((8.2, 8.8125), (9.8, 8.8125))):
        rail(m, a, b, 2, "cedar")
    # 认兽板钉在左栏内侧，画着溪边常见的三种野兽。
    for z in (4.0625, 6.8125):
        m.part(2.375, 2, z, 2.5625, 4.0625, z+.1875, "cedar")
    m.part(2.4375, 2.9375, 4.25, 2.5625, 3.9375, 6.8125, "light_wood")
    for y in (2.875, 3.875):
        m.part(2.40625, y, 4.1875, 2.625, y+.0625, 6.875, "cedar")
    m.part(2.25, 4.0625, 3.9375, 2.8125, 4.1875, 7.125, "cedar")
    m.part(2.3125, 4.1875, 3.9375, 2.75, 4.25, 7.125, "dark_tile")
    silhouette(m, "deer", 2.5625, 3.0625, 4.3125, "black_wood")
    silhouette(m, "boar", 2.5625, 3.0625, 5.25, "black_wood")
    silhouette(m, "crane", 2.5625, 3.0625, 6.1875, "black_wood")
    seat(m, 8.9375, 4.5, 9.375, 7.5, 2, "oak", "cedar")
    seat(m, 4.75, 3.9375, 7.25, 4.3125, 2, "oak", "cedar")
    jar(m, 9.15, 8.2, 2, .2, .45, "fired_clay", "linen")

    # 树和台子分开生，枝叶从左后方探过来。
    for box in ((.8125, -.25, 8.0625, 1.8125, 2.5, 9.0625), (.875, 2.5, 7.875, 1.75, 4.75, 8.75), (1.0, 4.75, 7.625, 1.75, 6.25, 8.375),
                (1.625, 4.5, 7.8125, 2.6875, 5.0625, 8.3125), (.5625, -.25, 8.375, .8125, .75, 8.9375), (1.8125, -.25, 8.25, 2.1875, .5625, 8.8125),
                (1.125, -.25, 9.0625, 1.625, .6875, 9.4375)):
        m.part(*box, "bark")
    lobes(m, ((1.2, 6.9, 7.9, 2.2, 1.5, 2.2), (2.9, 5.9, 8.3, 1.6, 1.0, 1.4), (.9, 5.8, 9.3, 1.5, 1.1, 1.6)), (0, 5, 5, 11), ("leaf", "yellow_leaf"), 5)
    rocks(m, [(4, -1, 2, "red_rock", .7), (0, -1, 3, "red_rock", .8), (10, -1, 4, "red_rock", 1.0), (10, 0, 8, "red_rock", 1.3), (3, 0, 10, "red_rock", .5)])
    m.approach(6.5, .5, 10.66)
    return m


def station(m, x0, x1, z0, z1, y, toward):
    """索台：石脚、木台、四柱、翘角瓦顶和滑轮梁。toward 指向索道一侧。"""
    m.fill(x0, y-1, z0, x1, y, z1, "dressed")
    for x in range(x0, x1):
        for z in (z0, z1-1):
            m.cell(x, y-2, z, "mossstone" if (x+z) % 3 else "cobble")
    posts = [(x, z) for x in (x0+.5, x1-.5) for z in (z0+.5, z1-.5)]
    for x, z in posts:
        pole(m, x, z, y, y+3.75, .1875, "cedar", "pave_edge", [(y+.4375, .125, "bronze_pat")])
        m.part(x-.34, y+3.375, z-.21, x+.34, y+3.5625, z+.21, "wood_trim")
        m.part(x-.21, y+3.5, z-.4375, x+.21, y+3.6875, z+.4375, "wood_trim")
    xa, xb, za, zb = x0+.5, x1-.5, z0+.5, z1-.5
    for a, b in (((xa, za-.4), (xa, zb+.4)), ((xb, za-.4), (xb, zb+.4)), ((xa, za), (xb, za)), ((xa, zb), (xb, zb))):
        beam(m, a, b, y+3.6875, "cedar", .3125)
    cx = (x0+x1)/2+toward*.0
    low, high = (x0-.5, x1) if toward < 0 else (x0, x1+.5)
    mid = (low+high)/2

    def cover(x, z):
        fall = abs(x-mid)/((high-low)/2)
        end = max(0, (abs(z-(z0+z1)/2)-(z1-z0)/2+.6)/1.1)
        return y+5.375-1.1875*fall**.8+.42*end*max(0, fall-.35)
    roof(m, (low, z0-.5), (round((high-low)*2), (z1-z0)*2+2), cover, RAIN_TILE, "x")
    ridge(m, mid-.25, z0-.375, mid+.25, z1+.375, y+5.5, "rain_tile_deep", "rain_tile_cap")
    bear_roof(m, posts, y+4.0, "wood_trim")
    m.part(mid-.125, y+3.9375, za, mid+.125, y+4.6875, za+.1875, "cedar")
    m.part(mid-.125, y+3.9375, zb-.1875, mid+.125, y+4.6875, zb, "cedar")
    m.part(mid-.125, y+4.5625, z0-.1875, mid+.125, y+4.8125, z1+.1875, "cedar")
    return posts, cx


def pulley(m, x, y, z, r=.4375):
    """竖着的大滑轮，轴沿 z。"""
    k = round(r*.55*16)/16
    m.part(x-r, y-k, z-.0625, x+r, y+k, z+.0625, "bronze_pat")
    m.part(x-k, y-r, z-.0625, x+k, y+r, z+.0625, "bronze_pat")
    m.part(x-.125, y-.125, z-.1875, x+.125, y+.125, z+.1875, "iron")


def root_cable():
    m = Model(16, 16, 5)
    low, _ = station(m, 13, 16, 2, 8, 0, -1)
    high, _ = station(m, 0, 2, 9, 15, 18, 1)
    m.fix("yuanxian:sect_lift_terminal[facing=west,upper=false,wide=true]", 14, 0, 6, "lift_low")
    m.fix("yuanxian:sect_lift_terminal[facing=east,upper=true,wide=true]", 0, 18, 10, "lift_high")
    for z in (3, 4, 5):
        m.fix("yuanxian:sect_lift_gate[facing=west,open=false]", 13, 0, z)
    for z in (11, 12, 13):
        m.fix("yuanxian:sect_lift_gate[facing=east,open=false]", 1, 18, z)
    m.marks |= {"lower_entry": [15, 0, 4], "upper_entry": [1, 18, 12], "lift_low_center": [11, 0, 4], "lift_high_center": [3, 18, 12]}
    # 两站檐下的地面：下站落地，上站悬出崖沿。
    m.landings = [[13, 1, 15, 8, 0], [0, 8, 1, 15, 18]]
    # 上站悬出崖沿，下面两层斜撑。
    for z in (9.5, 12.0, 14.5):
        brace(m, (1.75, 16.0), (.25, 13.75), .1875, "cedar", ("z", z))
        m.part(.0625, 13.5, z-.125, .375, 16.0, z+.125, "cedar")
        m.part(0, 15.75, z-.125, 2, 16.0, z+.125, "cedar")
    for x in (.1875, 1.6875):
        m.part(x-.1, 15.8125, 9.125, x+.1, 16.0, 14.875, "wood_trim")
    # 塔架立在柱列外侧，两条承重索各走一边，中间留出吊台的行程。
    ends = []
    for (x, z), y, side in (((13.5, 2.5), 0, -1), ((13.5, 7.5), 0, 1), ((1.5, 9.5), 18, -1), ((1.5, 14.5), 18, 1)):
        top = y+7.0
        m.part(x-.15, y+4.0, z-.15, x+.15, top+.375, z+.15, "cedar")
        m.part(x-.21, y+5.75, z-.21, x+.21, y+5.875, z+.21, "bronze_pat")
        m.part(x-.21, top+.375, z-.21, x+.21, top+.5, z+.21, "bronze_pat")
        m.part(x-.3125, top-.125, z-.09, x+.3125, top+.125, z+.09, "wood_trim")
        away = -1 if y == 0 else 1
        pulley(m, x+away*.5, top, z)
        brace(m, (x-away*.9, y+5.4), (x-away*.1, top), .125, "wood_trim", ("z", z))
        ends.append((x+away*.5, top, z))
    for a, b in ((ends[0], ends[2]), (ends[1], ends[3])):
        line(m, (a[0], a[1]+.4375, a[2]), (b[0], b[1]+.4375, b[2]), .125, "rope", .5)
        line(m, (a[0], a[1]-.4375, a[2]), (b[0], b[1]-.4375, b[2]), .0625, "iron", .75)
    for z in (2.5, 7.5):
        line(m, (13.6, 7.25, z), (15.75, 4.375, z), .0625, "rope", .1)
    for z in (9.5, 14.5):
        line(m, (1.4, 25.25, z), (.2, 22.375, z), .0625, "rope", .1)
    # 绞盘、备用绳盘和站内挂灯。
    for x, y, z in ((15.5, 0, 5.6875), (.5, 18, 11.375)):
        m.part(x-.375, y, z-.25, x+.375, y+.125, z+.25, "cedar")
        for dz in (-.25, .125):
            m.part(x-.125, y+.125, z+dz, x+.125, y+.8125, z+dz+.125, "cedar")
        m.part(x-.1875, y+.5, z-.125, x+.1875, y+.8125, z+.125, "rope")
        m.part(x-.25, y+.59375, z-.3125, x+.25, y+.71875, z-.25, "bronze_pat")
    for x, y, z in ((14.5, 2.875, 2.5), (14.5, 2.875, 7.5), (1.0, 20.875, 9.5), (1.0, 20.875, 14.5)):
        lantern(m, x, y, z, .875, "cedar")
    for z in (2.5, 7.5):
        for y in (.4375, .875):
            m.part(13.6875, y, z-.0625, 15.3125, y+.125, z+.0625, "cedar")
        m.part(14.4375, 0, z-.0625, 14.5625, 1.0625, z+.0625, "cedar")
    for z in (9.5, 14.5):
        for y in (18.4375, 18.875):
            m.part(.6875, y, z-.0625, 1.3125, y+.125, z+.0625, "cedar")
    # 崖上垂下的老根缠着上站石脚。
    for x, z, y0 in ((.35, 9.2, 13.0), (.9, 14.8, 12.4), (.3, 12.9, 12.8)):
        line(m, (x, 16.8, z), (x+.15, y0, z), .1875, "bark")
        line(m, (x+.1, 15.2, z), (x+.5, y0+.7, z+.12), .125, "bark")
    m.room(13, 0, 3, 16, 3, 7)
    m.room(0, 18, 10, 2, 21, 14)
    m.approach(1, 18, 12)
    return m


def wind_hearth():
    m = Model(12, 10, 9)
    m.ground("snow", lambda x, z: 2 if (z == 0 or x == 0 and z < 6) else (1 if z < 2 or x == 1 and z < 5 else 0))
    m.fill(3, -1, 3, 10, 0, 8, "slate", alternate="dressed")
    stones = ("cobble", "slate", "mossstone")
    # 三面干砌石墙，墙头高低不齐，风口留在朝南一侧。
    back = [2.6, 2.6, 2.75, 2.75, 2.6, 2.6, 2.45, 2.45, 2.6, 2.6, 2.75, 2.75, 2.6, 2.3, 2.3, 2.0, 2.0, 2.0]
    coursed(m, 2, 2, 11, 3, 0, back, stones, cap="ash_sill")
    coursed(m, 2, 3, 3, 7.5, 0, [2.6, 2.45, 2.45, 2.3, 2.3, 2.0, 1.75, 1.3, .9], stones, cap="ash_sill")
    coursed(m, 10, 3, 11, 8.5, 0, [1.9, 1.75, 1.6, 1.6, 1.3, 1.3, 1.3, 1.15, 1.15, .9, .9], stones, cap="ash_sill")
    coursed(m, 2, 8, 5, 9, 0, [.7, .9, 1.1, 1.1, .9, .7], stones, cap="ash_sill")
    coursed(m, 8, 8.5, 11, 9.5, 0, [.7, .9, .9, 1.1, 1.1, .9], stones, cap="ash_sill")
    # 背风一侧搭木架，薄石瓦压雪。
    for x in (3.3125, 7.6875):
        pole(m, x, 5.625, 0, 3.0, .15, "tower_pine", "ash_sill")
        m.part(x-.3125, 2.8125, 5.5, x+.3125, 3.0, 5.75, "wood_trim")
        m.part(x-.1, 2.75, 2.75, x+.1, 2.9375, 5.875, "tower_pine")
    beam(m, (2.5625, 5.625), (8.4375, 5.625), 3.0, "tower_pine", .25)
    beam(m, (2.5625, 3.0625), (8.4375, 3.0625), 2.8125, "tower_pine", .1875)

    def lean(x, z):
        return 3.0625+.24*(z-1.75)**.9+.12*max(0, (abs(x-5.5)-2.4))*(z > 5.4)
    tiles = roof(m, (2, 1.5), (14, 10), lean, WINTER_TILE, "z")
    for (i, j), y in tiles.items():
        if j < 3 or j == 3 and i % 3 != 1 or j == 4 and i % 5 in (0, 3):
            x, z = 2+i*.5, 1.5+j*.5
            m.part(x, y-.0625, z, x+.5, y+(.25 if j < 2 else .1875 if j < 3 else .125), z+.5, "snow", True)
    for x, w, h in ((8.6, 1.3, .125), (10.0, .75, .1875)):
        m.part(x, 2.125, 2.125, x+w*.55, 2.1875+h, 2.875, "snow")
    # 灶台和砧板用厨房的真实方块。
    m.fix("yuanxian:kitchen_stove[facing=south]", 4, 0, 3, "stove")
    m.fix("yuanxian:kitchen_board[facing=south]", 6, 0, 3, "board")
    m.part(5.0625, 0, 3.125, 5.9375, .8125, 3.875, "dressed")
    m.part(5, .8125, 3.0625, 6, 1, 3.9375, "ash_sill")
    jar(m, 5.3, 3.4, 1, .17, .42, "fired_clay", "linen")
    jar(m, 5.7, 3.55, 1, .13, .3, "slate")
    firewood(m, 7.125, 3.125, 7.9375, 4.0625, 0, 1.0, along="z")
    # 火塘：一圈卧石，中间炭火，铁架吊壶。
    cx, cz = 6.5, 6.4375
    for i in range(10):
        a = i*pi/5
        x, z = cx+.72*cos(a), cz+.66*sin(a)
        s = .2 if i % 2 else .24
        m.part(x-s, 0, z-s, x+s, .25 if i % 3 else .3125, z+s, stones[i % 2])
    m.part(cx-.5625, 0, cz-.5, cx+.5625, .0625, cz+.5, "ash")
    for dx, dz, w, d in ((-.3125, -.0625, .6875, .125), (-.0625, -.3125, .125, .625), (-.25, .125, .375, .125)):
        m.part(cx+dx, .0625, cz+dz, cx+dx+w, .1875, cz+dz+d, "black_wood")
    for dx, dz in ((-.1875, -.1875), (.125, .125), (.1875, -.125), (-.0625, .0625)):
        m.part(cx+dx, .0625, cz+dz, cx+dx+.125, .1875, cz+dz+.125, "ember")
    for dx, dz in ((-.8, -.55), (.8, -.55), (0, .85)):
        line(m, (cx+dx, 0, cz+dz), (cx, 1.75, cz), .0625, "iron")
    m.part(cx-.0625, 1.6875, cz-.0625, cx+.0625, 1.875, cz+.0625, "iron")
    m.part(cx-.03, 1.0, cz-.03, cx+.03, 1.6875, cz+.03, "iron")
    m.part(cx-.1875, .5625, cz-.1875, cx+.1875, .8125, cz+.1875, "black_brick")
    m.part(cx-.125, .8125, cz-.125, cx+.125, .875, cz+.125, "iron")
    m.part(cx-.15625, .875, cz-.03, cx+.15625, 1.0, cz+.03, "iron")
    # 围着火的半圆木和毛毡。
    for x0, x1, z0, z1 in ((8.0, 8.4375, 5.4375, 7.375), (5.5, 7.5, 7.5625, 8.0)):
        m.part(x0, .125, z0, x1, .4375, z1, "pine_bark")
        m.part(x0+.0625, .4375, z0+.0625, x1-.0625, .5, z1-.0625, "wood_trim")
        for t in (.15, .75):
            if x1-x0 > z1-z0:
                a = x0+(x1-x0)*t
                m.part(a, 0, z0+.0625, a+.1875, .125, z1-.0625, "slate")
            else:
                a = z0+(z1-z0)*t
                m.part(x0+.0625, 0, a, x1-.0625, .125, a+.1875, "slate")
    m.part(8.0, .5, 5.875, 8.4375, .5625, 6.625, "burgundy")
    m.part(7.9375, .25, 5.875, 8.0, .5625, 6.625, "burgundy")
    m.part(6.0, .5, 7.5625, 6.75, .5625, 8.0, "indigo")
    m.part(9.0625, 0, 3.125, 9.8125, .5, 4.375, "linen")
    m.part(9.125, .5, 3.1875, 9.75, .6875, 4.0, "linen")
    m.part(9.0625, 0, 4.5, 9.75, .375, 5.125, "straw")
    # 棚檐挂风干肉、干草和一盏灯。
    for x, mat, h in ((4.1, "burgundy", .5), (4.5, "red_brick", .4375), (4.9, "burgundy", .5625), (6.4, "straw", .5), (6.9, "straw", .4375)):
        m.part(x-.03, 2.6875, 5.59, x+.03, 3.0, 5.65, "rope")
        m.part(x-.0625, 2.6875-h, 5.5625, x+.0625, 2.6875, 5.6875, mat)
    lantern(m, 5.6, 2.3125, 5.625, .6875, "tower_pine")
    m.path([(x, 0, z) for x in (5, 6, 7) for z in (8, 9)], "gravel")
    rocks(m, [(1, 0, 8, "slate", .7), (11, 0, 6, "slate", .8), (0, 0, 9, "slate", .5)])
    m.approach(6.5, 0, 9.5)
    return m


def snow_windsock():
    m = Model(9, 9, 11)
    m.ground("snow", lambda x, z: 1 if z < 3 or x <= 1 and z < 7 else 0)
    # 两层石台，台面刻着八方方位。
    m.fill(2, -1, 2, 7, 0, 7, "slate", alternate="frost_stone")
    m.part(2.0625, 0, 2.0625, 6.9375, .75, 6.4375, "frost_stone")
    for x in (3.0, 4.125, 5.25, 6.125):
        m.part(x, .0625, 6.4375, x+.6875, .6875, 6.5, "slate")
    m.part(2, .75, 2, 7, 1, 6.5, "ash_sill")
    m.part(3, 0, 6.5, 6, .5, 7.5, "ash_sill")
    m.part(3.125, 0, 7.5, 5.875, .25, 8, "ash_sill")
    for x in (2.4375, 6.0625):
        m.part(x, 0, 6.5, x+.5, .75, 7.25, "frost_stone")
        m.part(x, .75, 6.5, x+.5, .875, 7.25, "snow")
    cx, cz = 4.5, 4.0
    for r, mat, y in ((1.3125, "slate", 1.0625), (1.1875, "ash_sill", 1.0625)):
        k = round(r*.6*16)/16
        for a, b in ((r, k), (k, r), (r*.82, r*.82)):
            m.part(cx-a, 1, cz-b, cx+a, y+(0 if mat == "slate" else PX), cz+b, mat)
    for i in range(8):
        a = i*pi/4
        s = .125 if i % 2 == 0 else .0625
        x, z = cx+.98*cos(a), cz+.98*sin(a)
        m.part(x-s, 1.125, z-s, x+s, 1.1875, z+s, "bronze_pat" if i % 2 == 0 else "iron")
    # 八角石座托起松木桅杆。
    for r, y0, y1, mat in ((.625, 1.125, 1.375, "frost_stone"), (.5, 1.375, 1.6875, "ash_sill"), (.375, 1.6875, 1.875, "frost_stone")):
        k = round(r*.62*16)/16
        m.part(cx-r, y0, cz-k, cx+r, y1, cz+k, mat)
        m.part(cx-k, y0, cz-r, cx+k, y1, cz+r, mat)
    pole(m, cx, cz, 1.875, 4.5, .21875, "tower_pine", None, [(2.0, .125, "iron"), (3.1875, .125, "iron")])
    pole(m, cx, cz, 4.5, 7.0, .15625, "tower_pine", None, [(4.5, .1875, "iron"), (5.9375, .125, "iron")])
    for i in range(4):
        a = i*pi/2+pi/4
        line(m, (cx+.8*cos(a), 1.125, cz+.8*sin(a)), (cx+.1*cos(a), 2.6, cz+.1*sin(a)), .125, "tower_pine")
    # 横担两头翘起，挂三条长短不一的布幡。
    m.part(1.6875, 5.25, cz-.125, 7.3125, 5.4375, cz+.125, "tower_pine")
    m.part(2.4375, 5.4375, cz-.09, 6.5625, 5.5625, cz+.09, "wood_trim")
    for side in (-1, 1):
        x = cx+side*2.8125
        m.part(min(x, x+side*.25), 5.3125, cz-.125, max(x, x+side*.25), 5.5625, cz+.125, "tower_pine")
        m.part(min(x+side*.125, x+side*.3125), 5.5, cz-.0625, max(x+side*.125, x+side*.3125), 5.75, cz+.0625, "bronze_pat")
        brace(m, (cx+side*.15, 4.5), (cx+side*1.0, 5.2), .125, "wood_trim", ("z", cz))
    for x, length, width, mat, phase in ((1.9375, 2.3, .75, "linen", 0), (3.25, 2.6, .8125, "indigo", 1.3), (5.4375, 2.9, .75, "burgundy", 2.4)):
        m.part(x-.0625, 4.25, cz-.0625, x+.0625, 5.25, cz+.0625, "iron")
        ribbon(m, x+.0625, 5.125, cz, 1, length, width, mat, phase, joined=True)
    # 杆顶相风铜乌，尾羽朝风来的一侧张开。
    m.part(cx-.25, 7.0, cz-.25, cx+.25, 7.125, cz+.25, "bronze_pat")
    m.part(cx-.03, 7.125, cz-.03, cx+.03, 7.5, cz+.03, "iron")
    for box in ((-.3125, 7.5, -.125, .3125, 7.75, .125), (.25, 7.6875, -.09, .5, 7.9375, .09), (.5, 7.75, -.03, .6875, 7.8125, .03),
                (-.5625, 7.5625, -.0625, -.3125, 7.6875, .0625), (-.875, 7.625, -.125, -.5625, 7.75, .125), (-1.0, 7.6875, -.1875, -.8125, 7.8125, .1875),
                (-.1875, 7.75, -.25, .125, 7.8125, .25), (-.3125, 7.8125, -.3125, 0, 7.875, .3125)):
        m.part(cx+box[0], box[1], cz+box[2], cx+box[3], box[4], cz+box[5], "bronze_pat")
    # 过路人垒的敖包小石堆。
    for x, y, z, w, d, h, mat in ((2.125, 1, 2.125, 1.125, 1.0, .25, "slate"), (2.25, 1.25, 2.1875, .875, .8125, .25, "frost_stone"),
                                  (2.375, 1.5, 2.3125, .625, .5625, .1875, "slate"), (2.5, 1.6875, 2.4375, .375, .3125, .1875, "ash_sill"), (2.4375, 1.875, 2.375, .5, .4375, .0625, "snow")):
        m.part(x, y, z, x+w, y+h, z+d, mat)
    line(m, (2.6875, 1.9, 2.6), (cx-.15, 4.4, cz-.1), .0625, "rope", .25)
    for i, mat in enumerate(("linen", "burgundy", "indigo", "linen", "green_cloth")):
        t = .16+i*.16
        x, y, z = 2.6875+(cx-.15-2.6875)*t, 1.9+2.5*t-.25*4*t*(1-t), 2.6+(cz-.1-2.6)*t
        m.part(x, y-.25, z-.03, x+.1875, y, z+.03, mat)
    m.part(5.5, 1, 2.0625, 6.9375, 1.125, 2.75, "snow")
    m.part(6.3125, 1, 2.75, 6.9375, 1.0625, 3.5, "snow")
    m.part(2.0625, 1, 5.75, 2.875, 1.0625, 6.4375, "snow")
    rocks(m, [(0, 0, 7, "slate", .8), (8, 0, 5, "slate", .9), (7, 0, 7, "slate", .7), (1, 1, 3, "slate", .67), (8, 1, 1, "slate", 1.0)])
    m.path([(4, 0, 8), (3, 0, 8), (5, 0, 8)], "gravel")
    m.approach(4.5, 0, 8.5)
    return m


def tidal_nets():
    m = Model(15, 11, 13)

    def shape(x, z):
        if z < 8 and (x in (2, 3, 4, 5) or x in (9, 10, 11, 12)):
            return -2 if z < 6 else -1
        return 0
    m.ground("tidal", shape, bottom=-4)
    m.water(0, 0, 15, 8, -2, 0)
    # 十字栈道，横木架在两条潮沟上。
    for x in (1.5, 5.5, 9.5, 13.5):
        for z in (5.1875, 6.8125):
            pole(m, x, z, shape(int(x), int(z)), 1.1875, .15625, "spruce", None, [(.625, .125, "rope")])
            m.part(x-.125, 1.1875, z-.125, x+.125, 1.25, z+.125, "wood_end")
    for z in (5.25, 6.625):
        m.part(1, 0, z, 14, .1875, z+.1875, "spruce")
    boards(m, 1, 5, 14, 7, .5, "spruce", "dark_oak", along="z", depth=.3125)
    boards(m, 5.75, 7, 9.25, 10, .5, "spruce", "dark_oak", depth=.3125)
    for x in (5.875, 7.5, 8.9375):
        m.part(x, 0, 7, x+.1875, .25, 9.9375, "spruce")
    # 左边是罾网：两根弯竹交叉撑开网角，长杆挑着，绳子收到绞盘上。
    cx, cz, w = 3.75, 3.0, 1.6875
    sag = lambda u, v: .75-1.0*(1-u*u)*(1-v*v)
    marks = [k/10-1 for k in range(21)]
    for i in range(9):
        u = i/4-1
        mat = "white" if i in (0, 8) else "linen"
        stroke(m, [(cx+u*w, sag(u, v), cz+v*w) for v in marks], PX, mat)
        stroke(m, [(cx+v*w, sag(u, v), cz+u*w) for v in marks], PX, mat)
    for sx in (-1, 1):
        for sz in (-1, 1):
            stroke(m, [(cx+sx*w*k/8, 2.75-2.0*(k/8)**2.1, cz+sz*w*k/8) for k in range(9)], .125, "wet_bamboo")
            m.part(cx+sx*w-.09, .6875, cz+sz*w-.09, cx+sx*w+.09, .875, cz+sz*w+.09, "rope")
    m.part(cx-.1875, 2.6875, cz-.1875, cx+.1875, 2.9375, cz+.1875, "rope")
    line(m, (cx, 2.9, cz), (cx, 3.75, cz+.05), .0625, "rope")
    line(m, (cx, .4, 6.0), (cx, 4.0, cz), .1875, "wet_bamboo", -.12, .125)
    m.part(cx-.375, .5, 5.75, cx+.375, .8125, 6.25, "spruce")
    line(m, (cx, 4.0, cz), (6.9, 1.0, 5.75), .0625, "rope", .2)
    # 右边是晒网架，网从横杆上垂下来，底边坠着石沉子。
    for x in (9.375, 12.5):
        pole(m, x, 3.5, -2 if x < 13 else 0, 2.75, .125, "spruce", None, [(2.3125, .125, "rope")])
        line(m, (x, .2, 4.4), (x, 1.9, 3.55), .125, "spruce")
        m.part(x-.0625, .1875, 4.3125, x+.0625, .375, 5.0, "spruce")
    m.part(8.9375, 2.5625, 3.375, 12.9375, 2.6875, 3.5, "wet_bamboo")
    m.part(9.125, 2.5625, 3.5, 12.75, 2.625, 3.6875, "wet_bamboo")
    for i in range(13):
        x = 9.5625+i*.21875
        foot = .5+.35*abs(sin(i*.52))
        m.part(x, foot, 3.4375, x+PX, 2.5625, 3.5, "linen")
        if i % 3 == 0:
            m.part(x-PX, foot-.125, 3.375, x+.125, foot, 3.5625, "slate")
    for j in range(7):
        y = 2.3125-j*.25
        for i in range(12):
            if y > .5+.35*abs(sin((i+.5)*.52)):
                m.part(9.5625+i*.21875, y, 3.4375, 9.78125+i*.21875, y+PX, 3.5, "linen")
    for i, x in enumerate((9.6875, 10.375, 11.0625, 11.75)):
        m.part(x, 2.6875, 3.375, x+.1875, 2.875, 3.5625, "white" if i % 2 else "indigo")
    # 栈道外侧晾着几尾鱼。
    for x in (10.1875, 12.8125):
        m.part(x-.0625, .5, 6.75, x+.0625, 2.0, 6.875, "spruce")
    m.part(10.0, 1.9375, 6.78125, 13.0, 2.0, 6.84375, "rope")
    for i in range(5):
        x = 10.5625+i*.4375
        m.part(x, 1.8125, 6.78125, x+PX, 1.9375, 6.84375, "rope")
        m.part(x-.0625, 1.375, 6.78125, x+.125, 1.8125, 6.84375, "frost_tile" if i % 2 else "ash_sill")
        m.part(x-.125, 1.1875, 6.78125, x+.1875, 1.3125, 6.84375, "frost_tile" if i % 2 else "ash_sill")
        m.part(x, 1.3125, 6.78125, x+.0625, 1.375, 6.84375, "frost_tile" if i % 2 else "ash_sill")
    # 旧船帆搭成的棚子，罩住绞盘和木桶。
    for x, z, top in ((5.9375, 7.4375, 3.0), (9.0625, 7.4375, 3.0), (5.9375, 9.75, 2.75), (9.0625, 9.75, 2.75)):
        pole(m, x, z, 0, top, .125, "spruce", None, [(1.0625, .125, "rope"), (top-.375, .125, "rope")])
    for z, y in ((7.4375, 2.9375), (9.75, 2.6875)):
        m.part(5.5, y, z-.0625, 9.5, y+.125, z+.0625, "spruce")
    for j in range(12):
        z = 7.1875+j*.25
        t = j/11
        for i in range(8):
            x = 5.625+i*.46875
            dip = .16*(1-(2*(i+.5)/8-1)**2)+.1*4*t*(1-t)
            y = 3.125-.25*t-dip
            m.part(x, y-.0625, z, x+.46875, y+(.125 if j in (3, 7) else .0625), z+.25, "dune_fabric" if i in (2, 3) and 4 < j < 9 else "linen", True)
    m.part(5.625, 2.4375, 10.125, 9.375, 2.875, 10.1875, "linen", True)
    for i in range(6):
        m.part(5.75+i*.625, 2.3125, 10.125, 6.0+i*.625, 2.4375, 10.1875, "indigo", True)
    # 绞盘、鱼篓、绳圈和桶。
    m.part(6.375, .5, 5.5625, 7.4375, .625, 6.1875, "spruce")
    for x in (6.4375, 7.25):
        m.part(x, .625, 5.6875, x+.125, 1.3125, 6.0625, "spruce")
    m.part(6.5625, .875, 5.75, 7.25, 1.125, 6.0, "rope")
    m.part(6.5, .9375, 5.6875, 6.5625, 1.0625, 6.0625, "bronze_pat")
    for a, b in (((7.4375, .6875), (7.4375, 1.375)), ((7.4375, 1.0), (7.4375, 1.0625))):
        m.part(a[0], a[1], 5.8125, b[0]+.0625, b[1], 5.9375, "wood_trim")
    m.part(7.4375, .96875, 5.5, 7.5, 1.03125, 6.25, "wood_trim")
    m.part(7.25, .9375, 5.8125, 7.4375, 1.0625, 5.9375, "bronze_pat")
    m.barrel(6, .5, 8, "spruce", "iron")
    jar(m, 6.45, 9.25, .5, .22, .5, "fired_clay")
    for k, (r, y) in enumerate(((.3125, .5), (.28, .5625), (.25, .625))):
        m.part(8.6-r, y, 9.3-r, 8.6+r, y+.0625, 9.3+r, "rope")
    m.part(8.55, .5, 9.25, 8.65, .75, 9.35, "spruce")
    m.part(8.5, .5, 5.25, 9.0, .8125, 5.75, "straw")
    m.part(8.5625, .8125, 5.3125, 8.9375, .875, 5.6875, "rope")
    for x, z in ((8.6, 5.4), (8.75, 5.55)):
        m.part(x, .875, z, x+.25, .9375, z+.125, "frost_tile")
    lantern(m, 5.9375, 2.1875, 7.125, .8125, "spruce")
    m.part(5.90625, 2.9375, 6.96875, 5.96875, 3.0, 7.4375, "spruce")
    # 栈道头压着石块，一根木桩晒着浮子。
    pole(m, 13.5, 5.1875, 1.25, 2.0, .09, "spruce")
    for y, mat in ((1.75, "white"), (1.5, "burgundy"), (1.3125, "white")):
        m.part(13.3125, y, 5.0, 13.6875, y+.1875, 5.375, mat)
    rocks(m, [(0, 0, 1, "mossstone", .8), (13, 0, 2, "mossstone", .56), (0, 0, 8, "mossstone", .9), (14, 0, 7, "mossstone", .76), (7, 0, 3, "mossstone", .5)])
    m.room(1, 1, 5, 14, 3, 7)
    m.room(6, 1, 7, 9, 3, 10)
    m.approach(7.5, 0, 10.5)
    return m


def shell_beacon():
    m = Model(12, 10, 15)
    m.ground("tidal", lambda x, z: -2 if x <= 2 else (1 if z < 3 else 0))
    m.water(0, 0, 3, 10, -2, 0)
    m.fill(3, -1, 2, 10, 0, 7, "dressed", alternate="chalk")
    m.part(3.0625, 0, 2.0625, 9.9375, .75, 6.9375, "light_brick")
    m.part(3, .75, 2, 10, 1, 7, "chalk")
    for x in (3.75, 4.5, 8.25, 9.0):
        m.part(x, .125, 6.9375, x+.5, .625, 7, "chalk")
    steps(m, 5, 8, 3, 2, material="chalk")
    m.part(5, 0, 8, 8, .25, 8.4375, "chalk")
    for x in (4.5, 8.0625):
        m.part(x, 0, 7, x+.4375, .75, 7.875, "light_brick")
        m.part(x, .75, 7, x+.4375, .875, 7.875, "chalk")
    cx, cz = 6.5, 4.5
    niche = (6, 7, 5.0)

    def slab(a, b, y0, y1, mat, cut=False):
        """八角塔身的一层，底层给神龛让开一格。"""
        for w, d in ((a, b), (b, a), ((a+b)/2+.0625, (a+b)/2+.0625)):
            box = (cx-w, y0, cz-d, cx+w, y1, cz+d)
            if y0 < 2 and box[5] > niche[2]:
                m.part(box[0], y0, box[2], box[3], y1, niche[2], mat, cut)
                m.part(box[0], y0, niche[2], niche[0], y1, box[5], mat, cut)
                m.part(niche[1], y0, niche[2], box[3], y1, box[5], mat, cut)
            else:
                m.part(*box, mat, cut)
    slab(1.8125, 1.0625, 1, 1.25, "light_brick")
    slab(1.6875, 1.0, 1.25, 1.4375, "chalk")
    y = 1.4375
    for k in range(8):
        half = 1.5625-.03125*k
        high = 2.0 if y < 2 < y+.4375 else y+.4375
        slab(half, round(half*.6*16)/16, y, high, "chalk")
        slab(half-.0625, round(half*.6*16)/16-.0625, high, high+.0625, "light_brick")
        y = high+.0625
    slab(half, round(half*.6*16)/16, y, 5.4375, "chalk")
    for h, w in ((2.875, .0625), (4.4375, .0625)):
        slab(1.4375+w, .875+w, h, h+.1875, "verdigris")
    # 神龛的拱边，用一圈贝片拼成。
    for x0, x1, y0, y1 in ((5.75, 6.0, 1.4375, 2.0625), (7.0, 7.25, 1.4375, 2.0625), (5.8125, 6.125, 2.0625, 2.3125), (6.875, 7.1875, 2.0625, 2.3125),
                           (6.0, 7.0, 2.25, 2.5), (6.375, 6.625, 2.5, 2.6875)):
        m.part(x0, y0, 5.9375, x1, y1, 6.1875, "reef_lip")
    m.part(6, 2, 5.0, 7, 2.25, 6, "chalk")
    for i in range(5):
        x = 6.0625+i*.1875
        m.part(x, 2.0, 5.9375, x+.0625, 2.25, 6.125, "light_brick")
    # 塔身上的圆窗和扇贝。
    for y0 in (3.3125,):
        for w, h in ((.3125, .1875), (.1875, .3125)):
            m.part(cx-w, y0+.3125-h, 5.8125, cx+w, y0+.3125+h, 6.0625, "verdigris")
        m.part(cx-.1875, y0+.125, 6.0625, cx+.1875, y0+.5, 6.09375, "cool")
        m.part(cx-.03, y0+.0625, 6.0625, cx+.03, y0+.5625, 6.125, "verdigris")
        m.part(cx-.25, y0+.28, 6.0625, cx+.25, y0+.34, 6.125, "verdigris")
    for x in (5.25, 7.4375):
        for i, (w, h) in enumerate(((.5, .125), (.4375, .125), (.3125, .125), (.125, .125))):
            m.part(x+.25-w/2, 4.0625-i*.125, 5.5, x+.25+w/2, 4.1875-i*.125, 5.875, "reef_lip" if i % 2 == 0 else "white")
    # 塔檐三道线脚层层挑出，托住回廊石板。
    base = 6.0
    for k, (half, mat) in enumerate(((1.4375, "light_brick"), (1.6875, "chalk"), (1.875, "verdigris"))):
        slab(half, round(half*.62*16)/16, base-.5625+k*.125, base-.4375+k*.125, mat)
    m.part(cx-1.9375, base-.1875, cz-1.9375, cx+1.9375, base, cz+1.9375, "chalk")
    for i in range(-3, 4):
        for a in (-1.8125, 1.6875):
            m.part(cx+i*.5-.0625, base-.4375, cz+a, cx+i*.5+.0625, base-.1875, cz+a+.125, "verdigris")
            m.part(cx+a, base-.4375, cz+i*.5-.0625, cx+a+.125, base-.1875, cz+i*.5+.0625, "verdigris")
    for a, b in (((4.6875, 2.6875), (8.3125, 2.6875)), ((4.6875, 6.3125), (8.3125, 6.3125)), ((4.6875, 2.6875), (4.6875, 6.3125)), ((8.3125, 2.6875), (8.3125, 6.3125))):
        rail(m, a, b, base, "bronze_pat")
    # 灯室：三盏铜灯并排，四面是疏木格。
    m.part(5, 6, 3.6875, 8, 7, 5.3125, "chalk")
    m.part(4.9375, 6.0, 3.625, 8.0625, 6.1875, 5.375, "verdigris")
    for i, name in enumerate(("light_left", "light_center", "light_right")):
        m.fix("copper_bulb", 5+i, 7, 4, name)
    corners = ((4.8125, 3.3125), (8.1875, 3.3125), (4.8125, 5.6875), (8.1875, 5.6875))
    for x, z in corners:
        pole(m, x, z, base, 8.75, .125, "bronze_pat", "chalk", [(8.25, .125, "verdigris")])
    for z in (3.3125, 5.6875):
        for y0 in (6.9375, 8.125):
            m.part(4.8125, y0, z-.0625, 8.1875, y0+.125, z+.0625, "verdigris")
        for i in range(5):
            m.part(5.40625+i*.53125, 7.0625, z-.03, 5.46875+i*.53125, 8.125, z+.03, "verdigris")
    for x in (4.8125, 8.1875):
        for y0 in (6.9375, 8.125):
            m.part(x-.0625, y0, 3.3125, x+.0625, y0+.125, 5.6875, "verdigris")
        for i in range(3):
            m.part(x-.03, 7.0625, 3.875+i*.59375, x+.03, 8.125, 3.9375+i*.59375, "verdigris")
    for a, b in ((corners[0], corners[1]), (corners[2], corners[3]), (corners[0], corners[2]), (corners[1], corners[3])):
        beam(m, a, b, 8.5, "chalk", .25)

    def cap(x, z):
        u, v = abs(x-cx)/3.0, abs(z-cz)/3.0
        r = max(u, v)
        if r > 1:
            return None
        return 8.9375+2.125*(1-r)**1.55+.55*max(0, min(u, v)-.45)*max(0, r-.5)*2
    roof(m, (3.5, 1.5), (12, 12), cap, SEA_TILE)
    # 角柱和每面当中的短柱从圈梁顶到屋面底。
    bear_roof(m, (*corners, (cx, 3.3125), (cx, 5.6875), (4.8125, cz), (8.1875, cz)), 8.8125, "chalk")
    for i in range(9):
        d = 2.8125-i*.3125
        h = cap(cx+d-.05, cz+d-.05)
        for sx in (-1, 1):
            for sz in (-1, 1):
                x, z = cx+sx*d, cz+sz*d
                m.part(x-.15625, h-.125, z-.15625, x+.15625, h+.125, z+.15625, "reef_lip", True)
    m.part(cx-.375, 10.8125, cz-.375, cx+.375, 11.0625, cz+.375, "chalk", True)
    m.part(cx-.25, 11.0625, cz-.25, cx+.25, 11.1875, cz+.25, "bronze_pat", True)
    for w, h in ((.3125, .1875), (.1875, .3125)):
        m.part(cx-w, 11.5-h, cz-w, cx+w, 11.5+h, cz+w, "white", True)
    m.part(cx-.0625, 11.75, cz-.0625, cx+.0625, 12.0, cz+.0625, "bronze_pat", True)
    # 塔脚：铜柄、绞链、告示牌和一对贝灯。
    m.fix("lever[face=floor,facing=south]", 8, 1, 6, "beacon")
    m.fix("oak_sign[rotation=0]", 4, 0, 8, "guide")
    line(m, (8.3, 1.0, 5.2), (8.05, 5.6, 5.2), .0625, "iron")
    m.part(8.1875, 1, 5.0625, 8.5, 1.3125, 5.375, "bronze_pat")
    for x in (3.5, 9.5):
        z = 6.4375
        m.part(x-.25, 1, z-.25, x+.25, 1.125, z+.25, "light_brick")
        m.part(x-.125, 1.125, z-.125, x+.125, 1.5, z+.125, "chalk")
        m.part(x-.25, 1.5, z-.25, x+.25, 1.625, z+.25, "reef_lip")
        m.part(x-.15625, 1.625, z-.15625, x+.15625, 1.9375, z+.15625, "warm")
        for dx in (-.1875, .125):
            for dz in (-.1875, .125):
                m.part(x+dx, 1.625, z+dz, x+dx+.0625, 1.9375, z+dz+.0625, "verdigris")
        m.part(x-.3125, 1.9375, z-.3125, x+.3125, 2.0625, z+.3125, "teal_tile")
        m.part(x-.1875, 2.0625, z-.1875, x+.1875, 2.1875, z+.1875, "teal_tile")
    # 岸边系缆石和指向泊位的木牌。
    m.fill(2, -2, 7, 3, -1, 8, "chalk")
    m.part(2.125, -1, 7.125, 2.875, .3125, 7.875, "chalk")
    m.part(2.0625, .3125, 7.0625, 2.9375, .5625, 7.9375, "reef_lip")
    for y0 in (-.0625, .0625, .1875):
        m.part(2.0625, y0, 7.0625, 2.9375, y0+.0625, 7.9375, "rope")
    pole(m, 10.5, 3.5, 0, 2.5, .09, "spruce", "light_brick")
    for y0, a, b, mat in ((2.0, 10.125, 11.25, "indigo"), (1.625, 9.75, 10.8125, "white")):
        m.part(a, y0, 3.59375, b, y0+.25, 3.65625, mat)
        tip = b if mat == "indigo" else a-.125
        m.part(tip, y0+.0625, 3.59375, tip+.125, y0+.1875, 3.65625, mat)
    for x, z, mat in ((3.4, 2.6, "reef_lip"), (9.2, 2.5, "white"), (3.35, 3.4, "white")):
        for i, w in enumerate((.4375, .3125, .1875)):
            m.part(x, 1+i*.0625, z, x+w, 1.0625+i*.0625, z+w, mat)
    rocks(m, [(1, -2, 8, "chalk", 1.3), (1, -2, 3, "chalk", 1.15), (10, 0, 7, "chalk", .8), (11, 0, 8, "chalk", 1.1)])
    m.approach(6.5, .25, 9.2)
    return m


def reed_landing():
    m = Model(14, 11, 22)
    bank = (4, 4, 5, 5, 4, 4, 4, 4, 5, 5, 4)

    def depth(x, z):
        return 0 if x < bank[z] else (-1 if x == bank[z] else -2)
    m.ground("fen", depth, bottom=-3)
    m.water(0, 0, m.w, m.d, -2, 0, "marsh")
    for x in range(2):
        for z in (5, 6, 7):
            m.cell(x, -1, z, "gravel")
    # 木台接岸，前半截换成竹排，桩脚落进水里。
    boards(m, 2, 3, 5, 8, .5, "oak", "dark_oak", along="z", depth=.25)
    for z in (3.0625, 5.375, 7.75):
        m.part(2, .0625, z, 5, .25, z+.1875, "cedar")
    m.part(4.8125, .1875, 4.375, 7.5, .3125, 7.625, "rain_wood")
    for i in range(13):
        z = 4.375+i*.25
        shift = PX*(i % 3)
        m.part(4.875, .3125, z, 7.5-shift, .5, z+.1875, "wet_bamboo")
        m.part(4.875, .3125, z+.1875, 7.4375, .4375, z+.25, "rain_wood")
        for x in (5.4375+(i % 2)*.375, 6.6875-(i % 2)*.3125):
            m.part(x, .375, z, x+PX, .53125, z+.1875, "rain_wood")
    for x in (5.0625, 7.125):
        m.part(x, .40625, 4.375, x+.09375, .5625, 7.625, "rope")
    for z in (4.625, 7.1875):
        m.part(4.8125, 0, z, 7.4375, .1875, z+.1875, "cedar")
    posts = ((2.3125, 3.3125), (4.6875, 3.3125), (2.3125, 5.8125), (4.6875, 5.8125))
    for x, z in ((5.0, 4.375), (5.0, 7.625), (7.375, 4.375), (7.375, 7.625), (2.3125, 7.75)):
        ground = depth(int(x), int(z))
        pole(m, x, z, ground, 1.375, .15625, "cedar", None, [(.75, .1875, "rope"), (1.1875, .0625, "rope")])
        m.part(x-.125, 1.375, z-.125, x+.125, 1.4375, z+.125, "wood_end")
    for x, z in posts:
        ground = depth(int(x), int(z))
        pole(m, x, z, ground, 3.0, .125, "cedar", None, [(.5625, .125, "rope"), (2.5, .125, "rope")])
    for a, b in (((5.125, 4.375), (7.25, 4.375)), ((5.125, 7.625), (7.25, 7.625))):
        for y in (.8125, 1.125):
            line(m, (a[0], y, a[1]), (b[0], y, b[1]), .0625, "rope", .09)
    # 渡口草棚：绑扎木架，三层压草。
    for z in (3.3125, 5.8125):
        m.part(1.875, 2.8125, z-.09, 5.125, 3.0, z+.09, "cedar")
    for x in (2.3125, 4.6875):
        m.part(x-.09, 2.9375, 2.9375, x+.09, 3.0625, 6.1875, "cedar")
        brace(m, (3.35, 3.0), (4.5625, 3.75), .125, "cedar", ("x", x))
        brace(m, (5.775, 3.0), (4.5625, 3.75), .125, "cedar", ("x", x))
        for z in (3.3125, 5.8125):
            m.part(x-.1875, 2.75, z-.1875, x+.1875, 2.875, z+.1875, "rope")
    m.part(1.8125, 3.75, 4.5, 5.1875, 3.875, 4.625, "cedar")

    def shelter(x, z):
        t = abs(z-4.5625)/2.1
        end = max(0, abs(x-3.5)-1.5)
        return 4.1875-1.1875*t**.95-.16*end
    thatch(m, 1.5, 2.5, 5.5, 6.625, shelter)
    for x0, x1 in ((1.5, 5.5),):
        m.part(x0, 4.0, 4.375, x1, 4.3125, 4.75, "straw", True)
        for x in (1.625, 2.5, 3.4375, 4.375, 5.25):
            m.part(x, 3.9375, 4.25, x+.125, 4.375, 4.875, "rope", True)
    for i in range(16):
        x = 1.5+i*.25
        for z, low in ((2.5, shelter(x, 2.75)), (6.4375, shelter(x, 6.4))):
            drop = .4375+PX*(i*7 % 4)
            m.part(x, low-drop, z, x+.1875, low-.25, z+.125, "straw" if i % 5 else "oak", True)
    # 棚下条凳、斗笠、鱼篓，柱上挂着渡牌。
    seat(m, 2.625, 3.4375, 4.4375, 3.8125, .5, "cedar", "rain_wood")
    for i in range(7):
        x = 2.5625+i*.28125
        m.part(x, .5, 3.1875, x+.0625, 1.8125, 3.25, "wet_bamboo")
    for y in (.8125, 1.6875):
        m.part(2.4375, y, 3.1875, 4.5625, y+.0625, 3.3125, "rain_wood")
    for i, w in enumerate((.3125, .25, .1875, .0625)):
        m.part(3.5-w, 1.375, 3.3125+i*.0625, 3.5+w, 1.375+w*2, 3.375+i*.0625, "straw")
    m.part(4.8125, 1.625, 5.375, 4.9375, 2.4375, 6.25, "cedar")
    m.part(4.9375, 1.6875, 5.4375, 5.0, 2.375, 6.1875, "light_wood")
    glyph(m, "渡", 5.0, 1.6875, 6.15625, "black_wood", "east")
    lantern(m, 2.3125, 2.0, 6.25, .8125, "cedar")
    m.part(2.28125, 2.8125, 5.8125, 2.34375, 2.875, 6.28125, "cedar")
    # 台尾立一根高灯，给夜里靠岸的人看。
    pole(m, 7.375, 7.625, 1.4375, 3.4375, .09, "cedar")
    m.part(7.34375, 3.3125, 7.0625, 7.40625, 3.4375, 7.6875, "cedar")
    lantern(m, 7.375, 2.6875, 7.125, .625, "cedar")
    for x0, z0, r in ((2.6875, 7.3125, .25), (6.75, 4.8125, .1875)):
        for i in range(3):
            m.part(x0-r+i*PX, .5+i*.0625, z0-r+i*PX, x0+r-i*PX, .5625+i*.0625, z0+r-i*PX, "rope")
    m.part(3.875, .5, 7.1875, 4.4375, .875, 7.6875, "wet_bamboo")
    m.part(3.9375, .875, 7.25, 4.375, .9375, 7.625, "rain_wood")
    line(m, (3.4, .5, 7.5), (2.45, 2.4, 6.05), .0625, "wet_bamboo")
    line(m, (6.4, .55, 7.35), (7.3, 1.45, 7.75), .0625, "wet_bamboo")
    # 岸边码着刚割下来的芦苇捆。
    for x0, z0, y0 in ((.25, 3.5, 0), (.25, 4.0, 0), (.25, 3.75, .375)):
        m.part(x0, y0+.0625, z0, x0+1.5, y0+.375, z0+.4375, "straw")
        m.part(x0+.0625, y0, z0+.0625, x0+1.4375, y0+.4375, z0+.375, "straw")
        for x in (.3125, 1.0625):
            m.part(x0+x, y0, z0, x0+x+.125, y0+.4375, z0+.4375, "rope")
    rocks(m, [(1, 0, 1, "mossstone", .54), (2, 0, 9, "mossstone", .61), (3, 0, 9, "mossstone", .41), (5, -1, 2, "mossstone", .9)])
    m.marks["raft"] = [9, 0, 6]
    m.room(0, 0, 5, 2, 3, 8)
    m.room(2, 1, 4, 8, 3, 7)
    m.approach(.78, 0, 6.66)
    return m


def note_kiosk(m, x, z, toward):
    """石座上的小笺亭，罩着一块告示牌。x、z 为告示牌所在的格子。"""
    far = min(z+2, m.d)
    m.fill(x-1, -2, z-1, x+2, -1, far, "dressed", alternate="mossstone")
    m.fill(x-1, -1, z-1, x+2, 0, far, "dressed")
    for a in (x-.3125, x+1.3125):
        for b in (z-.3125, z+1.3125):
            pole(m, a, b, 0, 1.875, .09, "lacquer", "pave_edge")
    for b in (z-.3125, z+1.3125):
        m.part(x-.5, 1.75, b-.06, x+1.5, 1.875, b+.06, "lacquer")
        m.part(x-.3125, 1.5, b-.03, x+1.3125, 1.5625, b+.03, "lacquer_trim")
    for a in (x-.3125, x+1.3125):
        m.part(a-.06, 1.8125, z-.5, a+.06, 1.9375, z+1.5, "lacquer")
    cx, cz = x+.5, z+.5

    # 四层收分的小攒尖顶，檐角各翘一像素。
    for k, inset in enumerate((0, .1875, .4375, .6875, .875)):
        a, y0 = 1.0-inset, 1.9375+k*.1875
        m.part(cx-a, y0, cz-a, cx+a, y0+.0625, cz+a, "roof_back" if k else "cedar", True)
        m.part(cx-a, y0+.0625, cz-a, cx+a, y0+.1875, cz+a, "pagoda_glaze_edge" if k == 0 else "teal_tile", True)
        r = .125 if k < 3 else .0625
        for sx in (-1, 1):
            for sz in (-1, 1):
                px, pz = cx+sx*(a-r), cz+sz*(a-r)
                m.part(px-r, y0+.125, pz-r, px+r, y0+.25, pz+r, "rain_tile_deep", True)
        for i in range(int(a*8)):
            u = -a+.125+i*.25
            if k < 4 and u < a-.1:
                for sign in (-1, 1):
                    m.part(cx+u, y0+.1875, min(cz+sign*a, cz+sign*(a-.1875)), cx+u+.0625, y0+.21875, max(cz+sign*a, cz+sign*(a-.1875)), "pagoda_glaze_edge", True)
                    m.part(min(cx+sign*a, cx+sign*(a-.1875)), y0+.1875, cz+u, max(cx+sign*a, cx+sign*(a-.1875)), y0+.21875, cz+u+.0625, "pagoda_glaze_edge", True)
    m.part(cx-.1875, 2.875, cz-.1875, cx+.1875, 3.0, cz+.1875, "bronze_pat", True)
    m.part(cx-.125, 3.0, cz-.125, cx+.125, 3.1875, cz+.125, "lotus_carve", True)
    m.part(cx-.0625, 3.1875, cz-.0625, cx+.0625, 3.3125, cz+.0625, "bronze_pat", True)
    b = z+1.375 if toward > 0 else z-.375
    m.part(x+.0625, 1.5625, min(b, b+toward*.0625), x+.9375, 2.125, max(b, b+toward*.0625), "light_wood")
    m.part(x+.0625, 2.0625, min(b, b+toward*.125), x+.9375, 2.125, max(b, b+toward*.125), "lacquer_trim")


def river_note_bridge():
    m = Model(13, 11, 29)
    m.ground("river", lambda x, z: -2 if 3+x//7 <= z <= 7+x//10 else (1 if x == 0 and z <= 3 else 0), bottom=-4)
    m.water(0, 3, 13, 9, -2, 0)
    top = lambda z: .25+1.4375*(1-((z-5.5)/5.5)**2)

    def soffit(z):
        t = (z-5.5)/2.9
        return -1.75+2.6875*(1-t*t)**.5 if abs(t) < 1 else None
    # 拱腹、拱圈和两侧实墙。
    for i in range(44):
        z = i*.25
        low = soffit(z+.125)
        high = top(z+.125)-.1875
        m.part(4.375, -3 if low is None and 1.5 < z < 9.25 else max(-3, low) if low is not None else -1, z, 8.625, high, z+.25, "dressed")
        if low is not None:
            ring = ("light_brick", "pave_light")[(i//2) % 2]
            for x0, x1 in ((4.25, 4.5), (8.5, 8.75)):
                m.part(x0, low, z, x1, min(high, low+.4375), z+.25, ring)
    for z0, z1 in ((1.75, 2.75), (8.25, 9.25)):
        for x0, x1 in ((4.125, 4.5), (8.5, 8.875)):
            m.part(x0, -3, z0, x1, -.25, z1, "dressed")
            m.part(x0, -.25, z0, x1, -.0625, z1, "pave_edge")
    # 拱顶石刻着吸水兽。
    for side, x in ((-1, 4.25), (1, 8.75)):
        a, b = sorted((x, x+side*.1875))
        m.part(a, .8125, 5.1875, b, 1.3125, 5.8125, "pave_edge")
        m.part(a, 1.1875, 5.125, b, 1.375, 5.3125, "pave_edge")
        m.part(a, 1.1875, 5.6875, b, 1.375, 5.875, "pave_edge")
        c, d = sorted((x+side*.1875, x+side*.25))
        for z in (5.3125, 5.5625):
            m.part(c, 1.125, z, d, 1.1875, z+.125, "dark_stone")
        m.part(c, .875, 5.3125, d, .9375, 5.6875, "dark_stone")
    # 桥面每半格一级，踩上去不用跳。
    for i in range(22):
        z = i*.5
        h = round(top(z+.25)*16)/16
        for x0, x1, mat in ((4.6875, 6.125, "pave_light"), (6.1875, 6.8125, "pave_edge"), (6.875, 8.3125, "pave_light")):
            m.part(x0, h-.25, z, x1, h, z+.5-(PX if i % 2 else 0), mat)
        m.part(4.375, h-.3125, z, 8.625, h-.0625, z+.5, "dressed")
        for x0, x1 in ((4.25, 4.6875), (8.3125, 8.75)):
            m.part(x0, h-.25, z, x1, h+.1875, z+.5, "pave_edge")
            if i % 3 != 1:
                m.part(x0+.125, h+.1875, z+(.0625 if i % 3 == 0 else 0), x1-.125, h+.5, z+.5-(.0625 if i % 3 == 2 else 0), "dressed")
                m.part(x0+.0625, h+.25, z+.125, x1-.0625, h+.4375, z+.375, "light_brick")
            m.part(x0+.0625, h+.5, z, x1-.0625, h+.625, z+.5, "pave_light")
    for i in (1, 4, 7, 10, 13, 16, 19):
        z = i*.5+.25
        h = round(top(z)*16)/16
        for x in (4.46875, 8.53125):
            m.part(x-.1875, h, z-.1875, x+.1875, h+.75, z+.1875, "pave_light")
            m.part(x-.21875, h+.75, z-.21875, x+.21875, h+.8125, z+.21875, "pave_edge")
            for w, y0, y1 in ((.125, .8125, .9375), (.1875, .9375, 1.0625), (.125, 1.0625, 1.1875), (.0625, 1.1875, 1.25)):
                m.part(x-w, h+y0, z-w, x+w, h+y1, z+w, "lotus_carve")
    # 两岸各一座笺亭，过桥的人把纸条留给对岸。
    note_kiosk(m, 10, 9, 1)
    note_kiosk(m, 2, 1, -1)
    m.fix("oak_sign[rotation=0]", 10, 0, 9, "note_a")
    m.fix("oak_sign[rotation=8]", 2, 0, 1, "note_b")
    glyph(m, "寄", 10.15625, 1.59375, 10.4375, "burgundy", "south")
    glyph(m, "笺", 2.84375, 1.59375, .5625, "burgundy", "north")
    # 桥栏到亭角牵两道绳，夹着旧笺。
    for a, b, count in (((8.6, 1.4, 8.25), (9.9, 1.7, 8.9), 4), ((4.4, 1.4, 2.75), (3.1, 1.7, 2.1), 4)):
        line(m, a, b, .0625, "rope", .12)
        for k in range(count):
            t = (k+.7)/(count+.3)
            x, y, z = [p+(q-p)*t for p, q in zip(a, b)]
            y -= .12*4*t*(1-t)
            m.part(x-.03, y-.3125-PX*(k % 2)*2, z-.0625, x+.03, y, z+.09, ("paper", "white", "linen", "paper")[k])
    for x, z in ((9.25, 10.25), (3.75, .75)):
        m.part(x-.25, 0, z-.25, x+.25, .125, z+.25, "pave_edge")
        m.part(x-.125, .125, z-.125, x+.125, .75, z+.125, "pave_light")
        m.part(x-.25, .75, z-.25, x+.25, .875, z+.25, "pave_edge")
        m.part(x-.15625, .875, z-.15625, x+.15625, 1.1875, z+.15625, "warm")
        for dx in (-.21875, .15625):
            for dz in (-.21875, .15625):
                m.part(x+dx, .875, z+dz, x+dx+.0625, 1.1875, z+dz+.0625, "pave_light")
        m.part(x-.3125, 1.1875, z-.3125, x+.3125, 1.3125, z+.3125, "pave_edge")
        m.part(x-.1875, 1.3125, z-.1875, x+.1875, 1.4375, z+.1875, "pave_light")
    m.fill(9, -2, 0, 11, 0, 2, "dressed")
    rocks(m, [(0, 0, 4, "mossstone", .8), (2, -2, 6, "mossstone", 1.9), (10, -2, 5, "mossstone", 2.3), (12, 0, 8, "mossstone", .69)])
    m.room(5, 1, 0, 8, 2, 2)
    m.room(5, 1, 9, 8, 2, 11)
    m.room(5, 2, 0, 8, 4, 11)
    m.approach(6.5, .25, 10.6)
    return m
