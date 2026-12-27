"""叠台书楼宅。东阶在树下和桥头各转一次，西厢只在后半段起楼。"""

from tools.architecture_kit import Frame, Piece, ring

from .craft import (
    DIRECTIONS, EAST, FLAG, GRASS, NORTH, SOUTH, STONE, WEST, House, Style, mc, rect,
)


DECK = Piece("pine", "deck").state()
LAMP = mc("lantern", hanging=False, waterlogged=False)


def _room(home, bounds, y, height, doors, paper, views):
    """按开间留门窗。临案的一面只装窗台和上楣，视线从两者之间穿过。"""
    a, b, c, d = bounds

    def runs(bays):
        cells = set()
        for side, lo, hi in bays:
            fixed = (b, c, d, a)[side]
            for i in range(lo, hi+1):
                cells.add((fixed, i) if side in (EAST, WEST) else (i, fixed))
        return cells

    entries, lights, open_bays = map(runs, (doors, paper, views))
    gaps = entries | lights | open_bays
    studs = {(x+dx, z+dz) for x, z in gaps for dx, dz in DIRECTIONS} - gaps
    frame = Frame()
    frame.room(a, c, b, d, y, height, home.style.wall, doors=entries, windows=lights,
               studs=studs, shared=open_bays, window_rows=range(1, height-1))
    for x, z, turn, _ in ring(a, c, b, d):
        if (x, z) in open_bays:
            frame.put(x, y, z, "pine", "panel", turn)
            frame.put(x, y+height-2, z, "pine", "lattice", turn)
            frame.put(x, y+height-1, z, home.style.wall, "header", turn)
        elif (x, z) in lights:
            frame.pieces[x, y+height-2, z] = Piece(home.style.wall, "casement", turn)
    home.frame(frame)


def _upper_floor(home, bounds, y, sx, sz):
    """两处室内梯都向后上六级。梯口在三面设栏，第四面接楼上的过道。"""
    home.steps_up(sx, sz, y-6, 6, 2, SOUTH, "spruce", indoor=True)
    for x, z in rect(*bounds):
        if sx <= x <= sx+1 and sz+2 <= z < sz+6:
            continue
        home.set(x, y-1, z, DECK)
        if x in (sx-1, sx+2) and sz+2 <= z < sz+6:
            home.join(x, y, z, "pine", "rail", 1)
        if sx <= x <= sx+1 and z == sz+1:
            home.join(x, y, z, "pine", "rail")


def _eave_windows(home, bounds, y):
    """两面墙的额枋接到檐下。桁架之间装一排高窗，案前的长窗仍然敞开。"""
    x0, z0, x1, z1 = bounds
    frame = Frame()
    along_z = z1-z0 > x1-x0
    for x, z, turn, corner in ring(x0, x1, z0, z1):
        if corner or bool(turn % 2) != along_z:
            continue
        if (x, y, z) not in home.roof:
            frame.put(x, y, z, home.style.wall, "infill", turn)
        frame.put(x, y+1, z, home.style.wall, "casement", turn)
    # 山墙的横梁和脊柱各只占部分格宽，从室内一侧补上护板和脊下窄窗。
    low, high, gables = (x0, x1, (z0+1, z1-1)) if along_z else (z0, z1, (x0+1, x1-1))
    for end in gables:
        for i in range(low+1, high):
            x, z = (i, end) if along_z else (end, i)
            if (x, y, z) not in home.roof:
                frame.put(x, y, z, "pine", "panel", int(not along_z))
            if i == (low+high)//2:
                for j in range(1, (high-low)//2):
                    frame.put(x, y+j, z, home.style.wall, "shutter", int(not along_z))
    home.frame(frame, cover=True)


def _stone_steps(home, x, z, base, rise, face):
    """五格宽，两边砌石帮。第二折的踏步由下层实台承托。"""
    dx, dz = DIRECTIONS[face]
    home.steps_up(x, z, base, rise, 5, face, "polished_andesite")
    for n in range(rise):
        for side in range(-1, 6):
            u, v = x+dx*n+dz*side, z+dz*n+dx*side
            edge = side in (-1, 5)
            for h in range(base+n+1 if edge else base):
                home.set(u, h, v, STONE)
            if edge:
                home.join(u, base+n+1, v, "dressed", "lantern" if not n else "coping")


def _terraces(home):
    _stone_steps(home, 26, 10, 0, 4, SOUTH)
    for y in range(3):
        home.pave((23, 14, 33, 20), STONE, y)
    for x, z in rect(23, 14, 33, 20):
        home.set(x, 3, z, GRASS if 24 <= x <= 27 and 15 <= z <= 19 else FLAG)
    home.tree(27, 16, "cherry", 4)
    for x, z, plant in ((24, 16, "fern"), (25, 18, "flowering_azalea"), (26, 19, "azalea")):
        home.set(x, 4, z, mc(plant))
    for x, z, count in ((25, 15, 2), (26, 16, 4), (27, 17, 3), (26, 18, 2)):
        home.set(x, 4, z, mc("pink_petals", facing="north", flower_amount=count))
    for x, z, turn, corner in ring(23, 33, 14, 20, mitred=True):
        if (z == 14 and 26 <= x <= 30) or (x == 33 and 15 <= z <= 19):
            continue
        home.join(x, 4, z, "dressed", "end_post" if corner else "balustrade", turn)
    _stone_steps(home, 34, 15, 4, 3, EAST)

    # 第二折落到架空的晒书台。前部台下摆茶桌，后部让出一条穿院的沙砾路。
    home.pave((37, 14, 44, 28), DECK, 6)
    frame = Frame()
    for z in (14, 20, 24, 28):
        for x in (37, 44):
            frame.pier(x, z, 0, 5)
        for x in range(38, 44):
            frame.put(x, 5, z, "pine", "lintel" if x == 41 else "beam")
        frame.put(41, 4, z, "lantern", "lamp")
    for x in (40, 41, 42):
        frame.put(x, 7, 16, "pine", "reading" if x == 41 else "low")
    frame.put(41, 7, 17, "felt", "pad")
    frame.shelf(37, 0, 18, 3, 2, "pine", 3)
    for z in (21, 22, 23):
        frame.put(43, 7, z, "cedar", "bench", 1)
    home.frame(frame)
    home.table(41, 0, 17)
    home.set(37, 0, 15, mc("barrel", facing="east", open=False))
    for z in range(15, 28):
        home.join(44, 7, z, "pine", "rail", 1)
    for x in range(37, 45):
        home.join(x, 7, 14, "pine", "rail")
        if x > 41:
            home.join(x, 7, 28, "pine", "rail")
    for z in range(20, 24):
        home.join(37, 7, z, "pine", "rail", 1)
    home.join(43, 7, 16, "pine", "cabinet", 1)
    home.set(43, 8, 16, LAMP)

    # 最后一折换木梯。侧面的梯栏不占五格踏面，底下仍能走人。
    home.steps_up(37, 29, 7, 3, 5, SOUTH, "spruce", indoor=True)
    home.pave((36, 29, 42, 29), DECK, 6)
    for x, rail in ((36, "stair_rail"), (42, "left_stair_rail")):
        for n in range(3):
            if n:
                home.join(x, 6+n, 29+n, "oak", "inverted", SOUTH)
            home.join(x, 7+n, 29+n, "oak", "stair", SOUTH)
            home.join(x, 8+n, 29+n, "oak", rail, SOUTH)
    home.stops.update({"樱树石台": (29, 4, 17), "台下茶座": (39, 0, 17),
                       "晒书台": (39, 7, 17), "书楼阶前": (39, 7, 26)})


def _bridge(home):
    # 西半段遮雨，东半段敞开，让书楼长窗越过桥面看见樱树。
    home.pave((16, 24, 36, 28), DECK, 6)
    frame = Frame()
    for z in (24, 28):
        for x in range(16, 37):
            if x in (17, 25, 33):
                frame.column(x, z, 0, 5)
            else:
                frame.put(x, 5, z, "pine", "beam")
            if x == 16 or x > 25:
                frame.put(x, 7, z, "pine", "rail")
        home.colonnade(17, 25, z, 7, 4, False, rail=True)
    home.frame(frame)
    home.cover(21, 11, 26, 4, 3)
    for x in (20, 21, 22):
        home.join(x, 7, 27, "cedar", "bench")
    home.stops["跨院高廊"] = (22, 7, 26)


def _living(home):
    home.pave((3, 10, 15, 33), STONE)
    home.pave((3, 10, 15, 33), home.style.floor, 0)
    for z in (16, 25):
        home.steps_up(16, z, 0, 1, face=WEST)
    home.steps_up(8, 34, 0, 1, face=NORTH)
    _room(home, (5, 11, 13, 32), 1, 5,
          [(EAST, 16, 18), (EAST, 25, 27), (SOUTH, 8, 10)],
          [(NORTH, 7, 10), (WEST, 13, 16), (WEST, 21, 23), (WEST, 28, 30)],
          [(EAST, 12, 14), (EAST, 29, 31)])
    home.kitchen(6, 1, 12, "south")
    home.table(9, 1, 16)
    home.shelves(12, 1, 20, 4, 1)
    home.join(11, 1, 29, "greenwood", "reading", 3)
    home.join(10, 1, 29, "indigo", "pad")
    for x in (3, 15):
        home.colonnade(10, 32, x, 1, 5, True, (17, 26) if x == 15 else ())
    home.cover(9, 6, 14, 7, 5, close=True)
    for x, z in rect(5, 11, 13, 18):
        if (x, 6, z) not in home.roof:
            home.set(x, 6, z, DECK)
            home.roof.add((x, 6, z))

    # 前半段厨房只有一层。过了饭桌，沿西墙上楼，右手通桥，转身进卧房。
    _upper_floor(home, (3, 19, 15, 33), 7, 7, 20)
    _room(home, (5, 20, 13, 32), 7, 5,
          [(EAST, 25, 27)], [(NORTH, 7, 9), (WEST, 28, 30), (EAST, 29, 31)],
          [(EAST, 21, 23), (SOUTH, 9, 11)])
    for x in (3, 15):
        home.colonnade(20, 32, x, 7, 5, True, (26,) if x == 15 else (), True)
    for x in range(3, 16):
        home.join(x, 7, 33, "pine", "rail")
    for x in (4, 14):
        home.join(x, 7, 20, "pine", "rail")
    for x in (6, 7, 8):
        for y, cut in enumerate(("sash_foot", "sash", "sash_top"), 7):
            home.join(x, y, 28, "pine", cut)
    home.bed(7, 7, 30, "green")
    home.shelves(10, 7, 21, 3, 0)
    home.join(11, 7, 30, "pine", "reading", 2)
    home.join(11, 7, 29, "felt", "pad")
    home.set(6, 7, 31, mc("barrel", facing="up", open=False))
    home.cover(9, 12, 26, 7, 7, 1, close=True)
    _eave_windows(home, (5, 20, 13, 32), 12)
    home.stops.update({"厨房": (9, 1, 13), "饭厅": (11, 1, 17), "西厢小坐": (9, 1, 29),
                       "楼上卧房": (9, 7, 29), "卧房窗下": (10, 7, 30)})


def _waist_roof(home):
    """书楼下层挑出两进瓦，上层登楼处断开，两端以边垄收口。"""
    apron = Frame()
    for reach in (1, 2):
        for x, z, turn, corner in ring(24-reach, 50+reach, 32-reach, 46+reach, mitred=True):
            if z < 32 and 36 <= x <= 42:
                continue
            end = z < 32 and x in (35, 43)
            if reach == 1:
                cut = "hip_right" if corner else "rib_high" if end else "roll_high"
            else:
                near = min(x-22, 52-x) + min(z-30, 48-z)
                cut = "tip" if corner or end else "rise" if near == 1 else "drip"
            apron.put(x, 9, z, home.style.tile, cut, turn)
    home.frame(apron, cover=True)


def _library(home):
    # 楼下从池边进，楼上正门朝着高台。楼梯靠东墙，西窗下整间留给书案。
    for y in range(3):
        home.pave((24, 32, 50, 46), STONE, y)
    home.pave((24, 32, 50, 46), home.style.floor, 3)
    _stone_steps(home, 20, 37, 0, 4, EAST)
    _room(home, (25, 34, 49, 44), 4, 5,
          [(WEST, 37, 41)], [(NORTH, 35, 39), (NORTH, 42, 44), (EAST, 40, 42)],
          [(SOUTH, 28, 32), (SOUTH, 39, 43)])
    home.shelves(26, 4, 35, 8, 0)
    home.shelves(37, 4, 43, 5, 2)
    for i, item in enumerate(("barrel", "crafting_table", "cartography_table", "barrel")):
        state = mc(item, facing="up", open=False) if item == "barrel" else mc(item)
        home.set(36+i, 4, 35, state)
    frame = Frame()
    frame.desk(34, 4, 39, 6, "pine")
    for x in (34, 36, 39):
        frame.put(x, 4, 40, "pine", "chair", SOUTH)
    frame.couch(27, 4, 42, "felt", 3)
    frame.put(30, 4, 42, "pine", "reading", 2)
    home.frame(frame)
    _upper_floor(home, (24, 32, 50, 46), 10, 46, 36)
    _room(home, (25, 34, 49, 44), 10, 6,
          [(NORTH, 37, 41)], [(NORTH, 44, 47), (EAST, 37, 40), (SOUTH, 45, 47)],
          [(NORTH, 27, 32), (WEST, 36, 39), (SOUTH, 35, 38)])
    for y, height in ((4, 5), (10, 6)):
        home.colonnade(25, 49, 46, y, height, False, rail=True)
        front = Frame()
        for x in range(25, 50):
            if x in (25, 33, 36, 42, 49):
                front.column(x, 32, y, y+height-1, "pine")
                continue
            lamp = x in (28, 39, 46)
            front.put(x, y+height-1, 32, "pine", "lintel" if lamp else "beam")
            if lamp:
                front.put(x, y+height-2, 32, "lantern", "lamp")
            if y == 4 or not 37 <= x <= 41:
                front.put(x, y, 32, "pine", "rail")
        home.frame(front)
        for z in range(32, 47):
            if y != 4 or not 37 <= z <= 41:
                home.join(24, y, z, "pine", "rail", 1)
            home.join(50, y, z, "pine", "rail", 1)
    _waist_roof(home)
    home.cover(37, 16, 39, 13, 8, close=True)
    _eave_windows(home, (25, 34, 49, 44), 16)

    frame = Frame()
    frame.shelf(33, 10, 43, 8, 4, "pine", 2)
    frame.shelf(43, 10, 43, 4, 4, "pine", 2)
    frame.shelf(33, 10, 38, 4, 3, "pine", 1)
    frame.shelf(34, 10, 41, 4, 3, "pine", 3)
    for x in (29, 38, 45):
        frame.put(x, 15, 39, "lantern", "lamp")
    for x in (31, 37, 43):
        frame.put(x, 8, 39, "lantern", "lamp")
    frame.desk(37, 10, 39, 5, "pine")
    for x in (37, 40):
        frame.put(x, 10, 40, "pine", "chair", SOUTH)
    frame.put(41, 10, 38, "pine", "chair")
    for x in (29, 30, 31):
        frame.put(x, 10, 36, "greenwood", "reading" if x == 30 else "low")
    frame.put(30, 10, 37, "indigo", "pad")
    frame.put(28, 10, 36, "pine", "cabinet")
    home.frame(frame)
    home.set(28, 11, 36, LAMP)
    home.set(35, 10, 39, mc("lectern", facing="east", has_book=False, powered=False))
    home.stops.update({"楼下整书间": (31, 4, 39), "制图桌": (38, 4, 36),
                       "藏书楼": (39, 10, 36), "校书长案": (39, 10, 40),
                       "临窗书案": (31, 10, 37), "卷柜": (31, 10, 42)})


def _garden(home):
    home.path([(20, 8), (48, 8), (48, 22), (20, 22), (20, 8)])
    home.path([(20, 22), (20, 34), (18, 34), (18, 39), (9, 39), (9, 35)])
    for z in (17, 26):
        home.path([(16, z), (20, z)])
    home.pave((17, 37, 19, 41), FLAG)
    home.pave((37, 14, 44, 20), FLAG)
    home.pave((26, 0, 30, 9), FLAG)
    home.pave((23, 14, 36, 20), STONE)
    home.pave((24, 32, 50, 46), STONE)
    # 门前两段短墙转入花木间，中间不设门楼，站在宅地前缘也能看全第一段石阶。
    for lo, hi, end, turn in ((16, 24, 16, 2), (32, 40, 40, 3)):
        for x in range(lo, hi+1):
            home.set(x, 0, 3, STONE)
            for y in (1, 2):
                if x == end:
                    home.join(x, y, 3, "whitewash", "corner", turn)
                    continue
                cut = "stud" if x in (lo, hi) else "lattice" if 3 <= x-lo <= 5 else "infill"
                home.join(x, y, 3, "pine" if cut == "lattice" else "whitewash", cut)
            home.join(x, 3, 3, "ink_tile", "end" if x in (lo, hi) else "ridge", 2 if x == lo else 0)
        for z in (4, 5, 6):
            home.set(end, 0, z, STONE)
            for y in (1, 2):
                home.join(end, y, z, "whitewash", "stud" if z == 6 else "infill", 1)
            home.join(end, 3, z, "ink_tile", "end" if z == 6 else "ridge", 1)
    home.lanterns((25, 0, 3), (31, 0, 3), (22, 0, 12), (22, 0, 30), (16, 0, 36))
    home.pond([(41, 41, 7, 12), (42, 43, 5, 14), (44, 46, 4, 15),
               (47, 47, 6, 13), (48, 48, 8, 11)])
    for x, z in ((6, 43), (7, 44), (13, 46)):
        home.set(x, 0, z, mc("lily_pad"))
    home.pave((7, 38, 12, 40), FLAG)
    for x in (9, 10, 11):
        home.join(x, 0, 40, "dressed", "bench")
    home.stops["池畔石凳"] = (10, 0, 39)
    home.garden(
        [(5, 5, "lingyue_3"), (12, 5, "donghuang_2"), (18, 12, "donghuang_3"),
         (49, 4, "lingyue_5"), (44, 10, "donghuang_1"), (51, 17, "beiyuan_4"),
         (48, 28, "donghuang_2"), (3, 38, "lingyue_4"), (18, 45, "moyu_1"),
         (29, 49, "donghuang_3"), (46, 49, "beiyuan_3")],
        [(6, 6), (7, 5), (14, 4), (18, 13), (22, 18), (22, 17), (32, 12),
         (34, 11), (46, 12), (45, 16), (46, 17), (50, 21), (47, 28), (29, 30),
         (5, 41), (6, 40), (16, 44), (14, 47), (16, 46), (20, 43), (27, 48), (31, 48),
         (9, 7), (10, 6), (15, 5), (19, 2), (20, 2), (23, 4), (24, 5), (32, 4), (34, 5),
         (36, 2), (37, 2), (41, 4), (42, 6), (43, 6), (23, 11), (24, 12), (33, 13),
         (23, 29), (24, 30), (31, 31), (32, 31), (43, 30), (44, 29), (49, 30),
         (4, 42), (5, 47), (7, 49), (18, 42), (12, 48), (4, 40), (21, 45), (37, 48)],
        [(2, 18, 6), (1, 16, 6), (1, 18, 9), (2, 15, 6),
         (46, 18, 8), (45, 19, 10), (46, 20, 7), (46, 19, 6),
         (22, 16, 5), (22, 15, 7), (22, 14, 4), (31, 30, 4), (32, 30, 5),
         (39, 49, 8), (38, 50, 10), (37, 49, 7), (40, 50, 9)])


def build(info):
    home = House(info, Style("ink_tile", "pine", floor=mc("oak_planks")), 28,
                 "在樱树下转上晒书台，再走一段木梯就到书楼。坐在长窗下能看见树冠，沿高廊可以直接回卧房。")
    _garden(home)
    _terraces(home)
    _bridge(home)
    _living(home)
    _library(home)
    home.views = [
        ("登台两折", (16.5, 14.3, 0.5), (32.5, 7.4, 20)),
        ("樱树下登台", (27.5, 1.65, 2.5), (29, 5.2, 15.5)),
        ("桥头望书楼", (31.5, 8.65, 25.5), (39, 12.5, 34)),
        ("长窗书案", (31.5, 11.65, 40.5), (29.8, 11.15, 35.5)),
        ("卷柜与长案", (43.5, 11.8, 36.6), (36, 11.5, 41.3)),
        ("过廊回西厢", (34, 8.65, 26.5), (17, 9.1, 25.5)),
        ("池畔回望", (10.5, 1.65, 49.5), (16, 6, 30)),
    ]
    return home
