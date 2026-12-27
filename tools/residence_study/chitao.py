"""赤陶桥院楼：西楼和东阶共用一座桥厅，下层沿石券贯通前后院。"""

from tools.architecture_kit import Frame, Piece, ring

from .craft import EAST, FLAG, GRASS, GRAVEL, NORTH, SOUTH, WEST, House, Style, mc, rect


BRICK = mc("bricks")
CLAY = mc("red_terracotta")
TILE = "red_tile"
BOARD = mc("spruce_planks")
DECK = Piece("pine", "deck").state()


def _arcade(home, start, end, line, foot, head, posts, *, along_z=False, lights=(), rail=False, gaps=()):
    """每排柱和上层的梁共用同一组轴线。桥头和楼梯的出口不装栏杆。"""
    frame = Frame()
    turn = int(along_z)
    for i in range(start, end + 1):
        x, z = (line, i) if along_z else (i, line)
        if i in posts:
            frame.pier(x, z, foot, head, "lacquer", turn)
            continue
        frame.put(x, head, z, "pine", "lintel" if i in lights else "beam", turn)
        if i in lights:
            frame.put(x, head - 1, z, "lantern", "lamp")
        if rail and i not in gaps:
            frame.put(x, foot, z, "pine", "rail", turn)
    home.frame(frame)


def _screen(home, x, z, y, *, turn=0):
    for h, cut in enumerate(("panel", "lattice", "lattice", "lattice", "beam")):
        home.join(x, y + h, z, "pine", cut, turn)


def _west_house(home):
    # 靠院一面分别进起居室和饭厅。前檐下的第三个入口在书房露台正下方。
    home.pave((3, 9, 17, 35), BRICK)
    home.pave((3, 9, 17, 35), BOARD, 0)
    home.steps_up(9, 8, 0, 1, block="brick")
    for z in (13, 29):
        home.steps_up(18, z, 0, 1, face=WEST, block="brick")
    for x, z, turn, corner in ring(5, 15, 10, 34, mitred=True):
        if corner:
            for y in range(1, 6):
                home.set(x, y, z, mc("stripped_dark_oak_log", axis="y"))
            continue
        end = z in (10, 34)
        door = (z == 10 and 9 <= x <= 11) or (x == 15 and z in (13, 14, 15, 29, 30, 31))
        if end:
            window = x in (6, 7, 13, 14) if z == 10 else 9 <= x <= 11
        else:
            window = 21 <= z <= 23 or (x == 5 and (12 <= z <= 14 or 29 <= z <= 31))
        for y in range(1, 5):
            if door:
                continue
            if window and y > 1:
                home.join(x, y, z, "whitewash", "casement" if y == 4 else "shutter", turn)
            else:
                home.set(x, y, z, CLAY)
        home.join(x, 5, z, "pine", "frieze", turn)

    home.steps_up(6, 17, 1, 6, width=3, face=SOUTH, block="spruce", indoor=True)
    for x, z in rect(3, 9, 17, 35):
        if 6 <= x <= 8 and 19 <= z <= 22:
            continue
        home.set(x, 6, z, BOARD if 5 <= x <= 15 and 10 <= z <= 34 else DECK)
    for z in range(19, 23):
        home.join(9, 7, z, "pine", "rail", 1)
    home.room((5, 10, 15, 34), 7, {NORTH: (10,), EAST: (23,)})
    for x in (3, 17):
        posts = (10, 17, 21, 25, 28, 34) if x == 17 else (10, 16, 22, 28, 34)
        for y in (1, 7):
            _arcade(home, 10, 34, x, y, y+4, posts, along_z=True, rail=y == 7,
                    gaps=range(22, 25) if x == 17 else (), lights=(14, 30))
    home.pave((5, 6, 15, 8), DECK, 6)
    _arcade(home, 5, 15, 6, 0, 5, (5, 8, 12, 15), lights=(10,))
    for x in range(3, 18):
        home.join(x, 7, 35, "pine", "rail")
        home.join(x, 7, 6 if 5 <= x <= 15 else 9, "pine", "rail")
    for x in (5, 15):
        for z in (7, 8, 9):
            home.join(x, 7, z, "pine", "rail", 1)
    home.cover(10, 12, 22, 14, 8, 1, close=True)

    # 楼梯在西墙边，上层落脚处正对廊桥。书房和卧房分别从过厅进入。
    for z, y in ((25, 1), (18, 7), (26, 7)):
        for x in range(6, 15):
            if 9 <= x <= 11:
                home.join(x, y+4, z, "pine", "beam")
            elif z == 26:
                for h in range(5):
                    home.join(x, y+h, z, "whitewash", "header" if h == 4 else "infill")
            else:
                _screen(home, x, z, y)
    home.table(10, 1, 15)
    home.shelves(14, 1, 17, 4, turn=1)
    home.join(7, 1, 12, "cedar", "bench", 1)
    home.set(6, 1, 11, mc("potted_bamboo"))
    home.table(10, 1, 29)
    home.kitchen(8, 1, 33)
    home.shelves(14, 7, 11, 6, turn=1)
    home.join(9, 7, 14, "pine", "reading")
    home.join(9, 7, 15, "indigo", "pad")
    home.shelves(6, 7, 16, 5, turn=3)
    home.bed(8, 7, 32, "red")
    for z in range(28, 32):
        home.join(14, 7, z, "pine", "cabinet", 1)
    home.set(14, 8, 31, mc("potted_fern"))
    home.join(12, 7, 32, "pine", "low")
    home.join(11, 7, 32, "burgundy", "pad")
    for y, z in ((5, 15), (5, 23), (5, 29), (11, 14), (11, 23), (11, 30)):
        home.join(10, y, z, "lantern", "lamp")
    home.stops.update(起居室=(10, 1, 13), 餐厅=(12, 1, 29), 厨房=(10, 1, 32),
                      过厅=(10, 7, 23), 书房=(10, 7, 14), 书房露台=(10, 7, 7), 卧房=(9, 7, 31))


def _vault(home, z, turn):
    # 拱脚贴着砖墩起券。两道券之间不砌实墙，桥下也能横穿到两侧柱廊。
    for side in (-1, 1):
        x = 30 + side * 5
        for y in range(6):
            home.set(x, y, z, BRICK)
        for i in range(4):
            u = x - side * (i+1)
            home.join(u, i+2, z, "dressed", "springer" if i < 2 else "soffit", 3 if side < 0 else 1)
            for y in range(i+3, 6):
                home.set(u, y, z, BRICK)
    home.join(30, 5, z, "dressed", "keystone", turn)


def _tea_bridge(home):
    # 桥面从五格放宽到十一格；中段的屋脊转过九十度，山面朝向院门。
    home.pave((25, 18, 35, 28), DECK, 6)
    for z, turn in ((18, 2), (28, 0)):
        _vault(home, z, turn)
        _arcade(home, 25, 35, z, 7, 11, (25, 28, 32, 35), lights=(30,), rail=True)
        for x in (26, 27, 33, 34):
            for y in (8, 9, 10):
                home.join(x, y, z, "pine", "lattice", turn)
    for x in (25, 35):
        _arcade(home, 19, 27, x, 7, 11, (21, 25), rail=True, gaps=range(22, 25), along_z=True)
        for z in (19, 20, 26, 27):
            for y in (8, 9, 10):
                home.join(x, y, z, "pine", "lattice", 1)
    for z in (21, 25):
        _arcade(home, 25, 35, z, 0, 5, (25, 35), lights=(27, 33))
    home.cover(30, 12, 23, 6, 6, 1, close=True)
    # 大桌靠前，面向池水的整扇开间留给人倚栏。两侧矮案都在格扇后。
    home.table(30, 7, 20, "lacquer")
    for x in (27, 33):
        home.join(x, 7, 26, "pine", "reading" if x == 27 else "low")
        home.join(x, 7, 25, "burgundy", "pad")
        home.join(x, 7, 27, "burgundy", "pad")

    for left, right, posts, lights in ((18, 24, (21,), (19, 23)), (36, 48, (40, 44, 48), (38, 42, 46))):
        home.pave((left, 21, right, 25), DECK, 6)
        for z in (21, 25):
            _arcade(home, left, right, z, 0, 5, posts, lights=lights)
            _arcade(home, left, right, z, 7, 10, posts, lights=lights, rail=True,
                    gaps=range(45, 48) if z == 21 else ())
    home.cover(21, 11, 23, 2, 3)
    home.cover(43, 11, 23, 6, 3)
    for z in (22, 23, 24):
        home.join(48, 7, z, "pine", "rail", 1)
        home.join(48, 10, z, "pine", "beam", 1)
    for x in (41, 42, 43):
        home.join(x, 0, 25, "cedar", "bench")
    home.stops.update(西廊=(21, 7, 23), 桥心茶厅=(30, 7, 23), 茶厅后栏=(30, 7, 27),
                      东廊=(42, 7, 23), 拱门下=(30, 0, 23), 桥下柱廊=(41, 0, 23))


def _east_stair(home):
    # 东侧两跑砖梯之间留出一处能坐下的转台。上段宽三格，和桥头开口对齐。
    home.steps_up(37, 12, 0, 4, face=EAST, block="brick")
    home.steps_up(45, 16, 4, 3, face=SOUTH, block="brick")
    for y in range(4):
        home.pave((41, 11, 48, 15), FLAG if y == 3 else CLAY if y else BRICK, y)
        home.pave((45, 16, 47, 18), CLAY if y else BRICK, y)
    for x, z, turn, corner in ring(41, 48, 11, 15, mitred=True):
        if (x == 41 and 12 <= z <= 14) or (z == 15 and 45 <= x <= 47):
            continue
        home.join(x, 4, z, "dressed", "end_post" if corner else "balustrade", turn)
    home.join(43, 4, 14, "cedar", "bench")
    home.set(42, 4, 14, mc("potted_fern"))
    for y in range(7):
        home.pave((44, 19, 48, 20), FLAG if y == 6 else CLAY if 0 < y < 5 else BRICK, y)
    for x in (44, 48):
        for z in (19, 20):
            home.join(x, 7, z, "pine", "rail", 1)
    for i in range(4):
        home.join(37+i, i+1, 12, "oak", "left_stair_rail", EAST)
        home.join(37+i, i+1, 14, "oak", "stair_rail", EAST)
    for i in range(3):
        home.join(45, i+5, 16+i, "oak", "stair_rail", SOUTH)
        home.join(47, i+5, 16+i, "oak", "left_stair_rail", SOUTH)
    home.stops.update(东阶转台=(44, 4, 13), 登桥口=(46, 7, 20))


def _pottery(home):
    home.hall("陶作间", (43, 40), (8, 4), 1, {NORTH: (38, 48), WEST: (40,)})
    for x in (37, 47):
        home.steps_up(x, 33, 0, 1, block="brick")
    home.steps_up(33, 39, 0, 1, face=EAST, block="brick")
    for z in (37, 38, 42, 43):
        _screen(home, 43, z, 1, turn=1)
    for z in range(39, 42):
        home.join(43, 5, z, "pine", "beam", 1)
    for x in (37, 38, 39):
        home.set(x, 1, 43, mc("furnace", facing="north", lit=False))
    home.set(40, 1, 43, mc("crafting_table"))
    home.set(41, 1, 43, mc("stonecutter", facing="north"))
    for x in (45, 46, 47, 48, 49):
        home.set(x, 1, 43, mc("barrel", facing="up", open=False))
    for x in range(45, 48):
        home.join(x, 1, 39, "pine", "cabinet")
        home.set(x, 2, 39, mc(("potted_fern", "flower_pot", "potted_bamboo")[x-45]))
    for x in (39, 48):
        home.join(x, 5, 40, "lantern", "lamp")
    home.stops["陶作间"] = (39, 1, 41)
    home.stops["储物间"] = (48, 1, 41)


def _gate(home):
    for z in (1, 5):
        _arcade(home, 26, 34, z, 0, 3, (26, 34), lights=(28, 32))
    home.cover(30, 4, 3, 5, 3)
    for x in (*range(2, 27), *range(34, 54)):
        home.set(x, 0, 3, BRICK)
        section = abs(x-30) % 8
        wall = "stud" if section == 0 else "infill"
        home.join(x, 1, 3, "whitewash", wall)
        if section in (3, 4, 5):
            home.join(x, 2, 3, "pine", "lattice")
        else:
            home.join(x, 2, 3, "whitewash", wall)
        home.join(x, 3, 3, TILE, "ridge")
    for x, z, turn, _ in ring(2, 53, 3, 49):
        if z != 3:
            home.set(x, 0, z, BRICK)
            home.join(x, 1, z, "dressed", "coping", turn)


def _courts(home):
    home.pave((26, 0, 34, 6), GRAVEL)
    home.pave((6, 5, 22, 8), GRAVEL)
    home.pave((18, 8, 24, 34), GRAVEL)
    home.pave((25, 12, 39, 32), GRAVEL)
    home.pave((36, 20, 50, 33), GRAVEL)
    home.pave((29, 32, 35, 35), GRAVEL)
    home.pave((32, 36, 34, 42), GRAVEL)
    home.pave((28, 0, 32, 35), BRICK)
    home.pave((29, 0, 31, 35), FLAG)
    home.path([(10, 6), (28, 6)])
    home.path([(19, 14), (28, 14)], block=FLAG)
    home.path([(32, 13), (37, 13)], block=FLAG)
    home.path([(19, 30), (47, 30)], block=FLAG)
    for x in (38, 48):
        home.path([(x, 31), (x, 33)], block=FLAG)
    home.pave((27, 34, 32, 36), FLAG)
    home.pave((5, 4, 7, 6), GRASS)
    home.pave((19, 8, 25, 11), GRASS)
    home.pave((36, 16, 40, 19), GRASS)
    home.pave((10, 36, 13, 38), GRAVEL)
    home.pave((9, 39, 11, 42), GRAVEL)
    home.steps_up(10, 36, 0, 1, face=NORTH, block="brick")
    for z in (39, 40, 41):
        home.join(9, 0, z, "dressed", "bench", 1)
    home.pond([(34, 34, 19, 24), (35, 36, 18, 26), (37, 38, 14, 31),
               (39, 41, 12, 31), (42, 43, 14, 26), (44, 45, 17, 24)])
    for x, z in ((15, 38), (16, 39), (18, 38), (22, 44), (24, 43), (29, 40)):
        home.set(x, 0, z, mc("lily_pad"))
    home.garden([(6, 43, "moyu_1"), (11, 46, "donghuang_4"), (18, 46, "beiyuan_3"),
                 (28, 42, "cherry"),
                 (21, 9, "donghuang_3"), (39, 7, "donghuang_1"), (49, 7, "beiyuan_5"),
                 (51, 23, "lingyue_5")],
                [(5, 5), (6, 5), (14, 4), (19, 9), (20, 10), (24, 8), (25, 9), (24, 10),
                 (36, 8), (37, 8), (40, 8), (48, 8), (49, 9), (46, 8), (50, 13), (51, 12),
                 (38, 17), (37, 18), (37, 19), (15, 36), (14, 36), (8, 39), (15, 44),
                 (19, 46), (27, 44), (27, 43), (29, 42), (30, 43), (30, 44), (31, 45),
                 (16, 45), (17, 46), (20, 47), (22, 46), (24, 46), (25, 44), (26, 45)],
                [(50, 16, 6), (51, 17, 8), (51, 19, 5), (50, 18, 7),
                 (7, 37, 6), (6, 38, 7), (8, 38, 5), (9, 37, 4)])
    home.lanterns((27, 0, 9), (33, 0, 9), (27, 0, 35), (32, 0, 35), (17, 0, 36), (35, 0, 32))
    home.stops.update(门廊=(30, 0, 3), 前院=(30, 0, 11), 池畔=(30, 0, 36), 池西石凳=(11, 0, 40))


def build(info):
    home = House(info, Style(TILE, "pine", footing=BRICK, floor=BOARD), 30,
                 "从西楼书房出门，沿廊走到桥心的茶厅，能望见后池的樱树。桥东的折梯通回前院，沿石板路穿过两道砖石拱门就到了水边。")
    _courts(home)
    _gate(home)
    _west_house(home)
    _tea_bridge(home)
    _east_stair(home)
    _pottery(home)
    home.views = [
        ("前院看桥", (30.5, 1.65, 5.3), (30.5, 8.95, 21.6)),
        ("桥下望池", (29.8, 1.65, 16.3), (30.2, 2.1, 34)),
        ("西楼过桥", (16.5, 8.65, 23.5), (39.5, 8.9, 23.5)),
        ("茶厅临池", (30.45, 8.65, 27.85), (24.5, 2.8, 40.5)),
        ("东阶回望", (45.5, 5.65, 12.5), (26, 7.8, 22.5)),
        ("隔池看桥", (13.6, 1.65, 44.4), (30, 5.9, 23.5)),
    ]
    return home
