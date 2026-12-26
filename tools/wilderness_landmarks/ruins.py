"""四州的破庙。每座都留着一处还能遮雨的角落，铺位就搭在那里。"""
from .frontier import grow
from .geometry import Model
from .joinery import roll


def earth_temple():
    """东荒：三间小庙，灰瓦白墙，西山墙和半边屋面塌了。"""
    m = Model(15, 15, 61)
    m.ground("pine", lambda x, z: 1 if z == 0 and x < 5 else 0)
    f = m.frame
    m.fill(2, 0, 2, 13, 1, 9, "dressed")
    for x in (6, 7, 8):
        f.put(x, 0, 9, "dressed", "stair")
    for x in (5, 9):
        f.put(x, 0, 9, "dressed", "coping")
    # 西侧只剩断墙和外露的椽子，东间的床上方还留着整坡瓦。
    for z, crest in ((2, 2), (3, 2), (4, 2), (5, 3), (6, 4), (7, 4)):
        m.cell(2, 1, z, "dressed")
        m.fill(2, 2, z, 3, crest, z+1, "old_plaster")
        m.cell(12, 1, z, "dressed")
        m.fill(12, 2, z, 13, 4, z+1, "old_plaster")
        if z in (3, 4, 5, 6, 7):
            f.put(12, 4, z, "cedar", "panel", 1)
    f.put(12, 5, 5, "cedar", "panel", 1)
    for x in range(3, 12):
        m.cell(x, 1, 2, "dressed")
        if x >= 5:
            m.fill(x, 2, 2, x+1, 4, 3, "old_plaster")
    for x in (2, 5, 9, 12):
        f.column(x, 8, 1, 4, "lacquer")
    for x in (3, 4, 10, 11):
        m.cell(x, 1, 8, "dressed")
        f.put(x, 4, 8, "lacquer", "beam")
        if x >= 10:
            for y in (2, 3):
                f.put(x, y, 8, "lacquer", "lattice")
    for x, card in ((6, "earth"), (7, "land"), (8, "temple")):
        f.put(x, 4, 8, "lacquer", "lintel")
        f.put(x, 3, 8, "board", card)
    f.put(6, 1, 8, "lacquer", "panel", 1)
    f.put(6, 2, 8, "lacquer", "panel", 1)
    breach = {(x, z) for x in range(1, 6) for z in range(5)}
    breach.update(((1, 5), (1, 6), (1, 7), (1, 8), (1, 9), (1, 10), (6, 0), (6, 1), (6, 2)))
    f.gable(1, 5, 13, 6, 5, 5, "blue_tile", supports={(x, 8) for x in range(2, 13)},
            openings=breach, bare={(x, z) for x in (2, 3, 4, 5) for z in (6, 7, 8, 9)})
    for x, z in ((3, 3), (4, 3), (3, 4), (4, 5), (5, 3)):
        f.put(x, 1, z, "slate", "rock", z % 4)
    m.cell(7, 1, 4, "pave_edge")
    f.put(7, 2, 4, "clay", "idol")
    f.put(5, 1, 5, "clay", "head", 3)
    f.put(7, 1, 6, "oak", "table")
    m.bed("straw", 11, 1, 4)
    m.fix("campfire[facing=north,lit=false]", 9, 1, 6)
    f.put(11, 1, 6, "logs", "logs")

    for x in (0, 1, 2, 12, 13, 14):
        m.cell(x, 0, 13, "dressed")
        f.put(x, 1, 13, "slate", "coping")
    for x in (3, 4, 10, 11):
        f.put(x, 0, 13, "dressed", "parapet")
    f.put(4, 0, 11, "dressed", "censer")
    for z in range(10, 15):
        m.cell(7, -1, z, "pave_light")
    grow(m, "short_grass", [(x, 0, z) for x, z in ((0, 9), (2, 11), (2, 12), (5, 12), (10, 11), (12, 12),
                                                    (13, 12), (10, 14), (3, 14), (14, 3), (14, 6), (0, 6), (13, 9), (9, 12))])
    grow(m, "fern", [(1, 0, 9), (14, 0, 8), (4, 0, 14), (12, 0, 10)])
    grow(m, "oxeye_daisy", [(11, 0, 12), (1, 0, 11)])
    m.approach(7.5, 0, 14.4)
    return m


def mountain_shrine():
    """北原：毛石墙陡屋面的山神庙，积雪压塌了东坡后半边。"""
    m = Model(15, 15, 62)
    m.ground("snow", lambda x, z: 1 if z == 0 and x > 8 or x == 14 and z < 5 else 0)
    f = m.frame
    m.fill(2, 0, 1, 13, 1, 11, "slate")
    for x in (6, 7, 8):
        f.put(x, 0, 11, "dressed", "stair")
    for x in (2, 12):
        m.fill(x, 1, 1, x+1, 4, 11, "frost_stone")
        for z in (1, 10):
            f.put(x, 4, z, "pine", "joint")
    for x in range(3, 12):
        m.fill(x, 1, 1, x+1, 4, 2, "frost_stone")
        f.put(x, 4, 1, "pine", "panel")
        if x in (3, 4, 10, 11):
            m.fill(x, 1, 10, x+1, 4, 11, "frost_stone")
            f.put(x, 4, 10, "pine", "panel")
    for x in (5, 9):
        f.column(x, 10, 1, 5, "pine")
    for x, card in ((6, "hill"), (7, "spirit"), (8, "temple")):
        f.put(x, 5, 10, "pine", "lintel")
        f.put(x, 4, 10, "board", card)
    f.put(7, 6, 10, "pine", "panel")
    for y in (1, 2, 3):
        f.put(6, y, 10, "pine", "panel", 1)
    for x in range(5, 10):
        f.put(x, 5, 1, "pine", "panel")
    f.put(7, 6, 1, "pine", "panel")
    # 雪从东坡的洞灌入后室，靠墙的一列椽子还连着前山面。
    gap = {(x, z) for x in range(10, 13) for z in range(2, 6)}
    gap.update(((11, 1), (10, 1), (11, 6), (12, 6)))
    ribs = {(9, z) for z in range(1, 6)} | {(10, 6), (11, 7), (12, 7)}
    snow = {(x, z) for x in (1, 2, 4, 5, 6, 8, 9, 11, 12, 13) for z in range(1, 11)}
    f.gable(7, 0, 12, 7, 7, 7, "winter_tile", 1, wood="pine", snow=snow, openings=gap, bare=ribs,
            supports={(2, 1), (2, 10), (12, 1), (12, 10)})
    m.cell(7, 1, 3, "dark_stone")
    f.put(7, 2, 3, "pine", "idol")
    f.put(7, 3, 3, "pine", "head")
    f.put(7, 1, 4, "dressed", "censer")
    m.fix("campfire[facing=north,lit=false]", 6, 1, 6)
    m.bed("fur", 3, 1, 7)
    f.put(4, 1, 8, "logs", "logs")
    f.put(5, 1, 7, "cedar", "bench", 1)

    # 从屋顶破口灌进来的雪，压着断梁。
    for x, y, z in ((10, 1, 2), (11, 1, 2), (11, 1, 3), (10, 1, 3), (11, 1, 4), (11, 2, 2)):
        m.fix("snow_block", x, y, z)
    for (x, z), n in {(9, 2): 6, (9, 3): 4, (10, 4): 5, (11, 5): 6, (10, 5): 3, (9, 4): 2, (11, 6): 3, (10, 6): 1}.items():
        m.fix(f"snow[layers={n}]", x, 1, z)
    for (x, z), n in {(10, 2): 5, (11, 3): 4, (10, 3): 2}.items():
        m.fix(f"snow[layers={n}]", x, 2, z)
    m.fix("snow[layers=3]", 11, 3, 2)
    # 屋外的雪堆和门前的石灯。
    for (x, y, z), n in {(13, 0, 8): 6, (13, 0, 7): 7, (13, 0, 6): 5, (13, 0, 9): 4, (13, 0, 10): 2, (1, 0, 3): 5, (1, 0, 4): 6, (1, 0, 5): 6, (1, 0, 6): 4, (1, 0, 7): 3, (0, 0, 4): 3, (0, 0, 5): 2,
                         (12, 0, 11): 3, (11, 0, 11): 2, (13, 0, 11): 1, (2, 0, 11): 3, (3, 0, 11): 2, (1, 0, 8): 1, (13, 0, 5): 3}.items():
        m.fix(f"snow[layers={n}]", x, y, z)
    f.put(4, 0, 12, "slate", "band")
    f.put(4, 1, 12, "basalt", "post_light")
    for x, z in ((11, 13), (0, 12), (14, 12)):
        f.put(x, 0, z, "slate", "rock", z % 4)
    m.path([(7, 0, 12), (7, 0, 13), (8, 0, 13), (7, 0, 14)], "gravel")
    m.approach(7.5, 0, 13.9)
    return m


def desert_grotto():
    """西漠：夯土平顶的小佛堂，东南角连墙带顶都塌了，流沙漫进屋里。"""
    m = Model(16, 15, 63)
    dune = lambda x, z: 1 if x >= 13 and z <= 8 or x >= 12 and z <= 3 else 0
    m.ground("desert", dune)
    m.fill(2, 0, 2, 12, 1, 10, "sandstone")
    f = m.frame
    for x in range(5, 9):
        f.put(x, 0, 10, "sandstone", "stair")
    # 四道墙分别收头。东南塌角保留两根挑出的木梁，椽头不盖住流沙。
    m.fill(2, 1, 2, 12, 4, 3, "rammed")
    for z in range(3, 10):
        m.cell(2, 1, z, "rammed")
        if z in (5, 7):
            f.put(2, 2, z, "earth", "slit", 1)
        else:
            m.cell(2, 2, z, "rammed")
        m.cell(2, 3, z, "rammed")
    for z, cap in ((3, 4), (4, 4), (5, 3), (6, 2)):
        m.fill(11, 1, z, 12, cap, z+1, "rammed")
        if cap < 4:
            f.put(11, cap, z, "earth", "coping")
    for x in (3, 4, 9):
        m.fill(x, 1, 9, x+1, 4, 10, "rammed")
    f.put(9, 4, 9, "earth", "coping")
    for x in (5, 8):
        f.put(x, 3, 9, "sandstone", "soffit", 3 if x == 5 else 1)
    for x in range(2, 12):
        extent = 9 if x < 9 else {9: 6, 10: 5, 11: 4}[x]
        for z in range(2, extent+1):
            f.put(x, 4, z, "earth", "deck", 1)
        if x in (9, 10):
            f.put(x, 4, extent+1, "cedar", "beam", 1)
    for x in range(2, 12):
        f.put(x, 5, 2, "earth", "coping")
        if x <= 8:
            f.put(x, 5, 9, "earth", "coping")
    for z in range(3, 9):
        f.put(2, 5, z, "earth", "coping")
    for z in (3, 4):
        f.put(11, 5, z, "earth", "coping")

    for x in (6, 7, 8):
        f.put(x, 1, 3, "earth", "band")
    f.put(7, 2, 3, "clay", "idol")
    f.put(7, 3, 3, "clay", "head")
    for x in (6, 8):
        f.put(x, 2, 3, "board", "halo")
        f.put(x, 3, 3, "earth", "arch")
    f.put(7, 1, 4, "dressed", "censer")
    m.bed("rug", 3, 1, 7)
    f.put(5, 1, 7, "cedar", "bench", 1)
    m.fix("decorated_pot[facing=south]", 3, 1, 5)
    # 墙外积沙越过缺口。整块用原版沙，坡脚用同一种碎石收边。
    for z in range(4, 11):
        m.fix("sand", 12, 0, z)
    for x, y, z in ((13, 0, 9), (11, 0, 10), (12, 1, 8), (12, 1, 7), (11, 1, 8), (11, 1, 7), (10, 1, 8)):
        m.fix("sand", x, y, z)
    for x, y, z in ((10, 1, 7), (9, 1, 8), (12, 1, 9), (12, 1, 6), (11, 1, 9), (10, 0, 10)):
        f.put(x, y, z, "earth", "rock", x % 4)
    for x in (5, 8):
        f.column(x, 12, 0, 2)
    for x in range(5, 9):
        f.put(x, 3, 10, "canvas", "canopy")
        f.put(x, 3, 11, "canvas", "canopy")
        f.put(x, 3, 12, "canvas", "valance")
    for x in (6, 7):
        f.put(x, 2, 12, "cedar", "beam")
    f.put(2, 0, 12, "sandstone", "band")
    f.put(2, 1, 12, "lotus", "lotus")
    f.put(2, 2, 12, "brass", "crown")
    m.path([(6, 0, 11), (7, 0, 11), (7, 0, 12), (6, 0, 13), (7, 0, 14), (6, 0, 14)], "gravel")
    grow(m, "dead_bush", [(13, 0, 12), (0, 0, 9), (10, 0, 13), (14, 0, 11), (1, 0, 5)])
    m.approach(7.0, 0, 14.2)
    return m


def rooted_hall():
    """南疆：老树骑在庙墙上，树根顺着台阶爬下来，后墙被根顶开了口子。"""
    m = Model(16, 15, 64)
    m.ground("rainforest", lambda x, z: 0)
    m.fill(3, 0, 3, 14, 1, 11, "mossstone")
    f = m.frame
    for x in (7, 8, 9, 10):
        f.put(x, 0, 11, "dressed", "stair")
    # 西北角留给丛林木。后墙从树根尽头起，南面的两扇竹窗之间留入口。
    for x in range(6, 14):
        m.cell(x, 1, 3, "pagoda_stone")
        for y in (2, 3):
            f.put(x, y, 3, "bamboo", "panel")
    for z in range(4, 10):
        m.cell(13, 1, z, "pagoda_stone")
        for y in (2, 3):
            f.put(13, y, z, "bamboo", "panel", 1)
    for x in (3, 7, 10, 13):
        f.column(x, 10, 1, 4)
    for x in (7, 10):
        f.column(x, 4, 1, 4)
    for x in (4, 5, 6, 8, 9, 11, 12):
        f.put(x, 4, 10, "cedar", "beam")
        if x not in (8, 9):
            m.cell(x, 1, 10, "pagoda_stone")
            if x in (11, 12):
                f.put(x, 2, 10, "bamboo", "lattice")
                f.put(x, 3, 10, "bamboo", "lattice")
    f.gable(2, 7, 13, 6, 5, 5, "rain_tile",
            supports={(x, 10) for x in range(3, 14)} | {(7, 4), (10, 4)},
            openings={(x, z) for x in range(2, 6) for z in range(2, 9)} | {(6, 3), (6, 4)},
            bare={(6, 5), (6, 6), (5, 9)})
    for z in (5, 6, 7, 8, 9):
        f.put(13, 4, z, "bamboo", "panel", 1)
    f.put(13, 5, 7, "bamboo", "panel", 1)
    f.put(11, 3, 12, "lantern", "lamp")
    f.put(8, 1, 4, "dressed", "finial")
    f.put(8, 2, 4, "carving", "idol")
    f.put(8, 3, 4, "carving", "mask")
    f.put(8, 1, 5, "oak", "table")
    m.bed("bamboo", 12, 1, 6)
    m.fix("campfire[facing=north,lit=false]", 10, 1, 7)
    f.put(12, 1, 8, "logs", "logs")
    f.put(13, 0, 12, "slate", "rock")
    f.put(8, 0, 1, "slate", "rock", 1)

    trunk = [(2, 2), (3, 2), (2, 3), (3, 3)]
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
    def taken(pos):
        return pos in m.fixed or pos in m.cells or pos in f.pieces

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
    m.approach(8.75, 0, 13.6)
    return m
