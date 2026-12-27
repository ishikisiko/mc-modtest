"""杉廊双院宅。西院做饭、种菜，东院临水；从茶室到后厅全程走檐下。"""

from tools.architecture_kit import Frame, Piece, ring

from .craft import EAST, FLAG, GRAVEL, NORTH, SOUTH, STONE, WEST, House, Style, mc, rect


def enclosure(home):
    home.screen(home.entry, 3, 5, gate=True)
    for x, z, turn, corner in ring(1, 52, 3, 48, mitred=True):
        if z == 3 and abs(x - home.entry) <= 5:
            continue
        i = z if turn % 2 else x
        stud = i % 6 == 1
        light = (x == 52 and 19 <= z <= 31) or (z == 3 and (x < 12 or 26 <= x <= 42))
        home.set(x, 0, z, STONE)
        for y in (1, 2):
            if corner or stud:
                home.join(x, y, z, "whitewash", "corner" if corner else "stud", turn)
            elif light and y == 2 and i % 6 in (3, 4, 5):
                home.join(x, y, z, "cedar", "lattice", turn)
            else:
                home.join(x, y, z, "whitewash", "infill", turn)
        home.join(x, 3, z, "blue_tile", "end" if corner else "ridge", turn)


def screen_row(home, x, z, length, y, *, along_z=False):
    """内隔扇下段挡视线，上段透光。"""
    for n in range(length):
        a, b = (x, z+n) if along_z else (x+n, z)
        for h in range(5):
            if h == 4:
                home.join(a, y+h, b, "cedar", "beam", int(along_z))
            else:
                home.join(a, y+h, b, "cedar", "panel" if h < 2 else "lattice", int(along_z))


def gallery(home):
    # 五个开间共用两列杉木柱。跨廊枋下悬灯，柱内始终留出三格宽的直路。
    frame = Frame()
    for x, z in rect(22, 8, 28, 33):
        frame.put(x, 0, z, "cedar", "deck", 1)
    bays = (8, 13, 18, 23, 28, 32)
    for z in bays:
        for x in (22, 28):
            frame.column(x, z, 1, 4)
        for x in range(23, 28):
            lamp = x in (23, 27) and z in (8, 18, 28)
            frame.put(x, 4, z, "cedar", "lintel" if lamp else "beam")
            if lamp:
                frame.put(x, 3, z, "lantern", "lamp")
    for x in (22, 28):
        for z in range(9, 32):
            if z in bays:
                continue
            frame.put(x, 4, z, "cedar", "beam", 1)
            if 14 <= z <= 17:
                for y in range(1, 4):
                    frame.put(x, y, z, "cedar", "panel" if y == 1 else "lattice", 1)
            elif 19 <= z <= 22:
                frame.put(x, 1, z, "cedar", "rail", 1)
    for x in range(23, 28):
        frame.put(x, 1, 8, "cedar", "rail")
    for x in range(24, 27):
        frame.put(x, 1, 9, "cedar", "bench")
    frame.put(27, 1, 9, "pine", "cabinet")
    home.set(27, 2, 9, mc("potted_spruce_sapling"))
    for z in (19, 20, 21):
        frame.put(27, 1, z, "cedar", "bench", 1)
    frame.put(27, 1, 22, "stove", "stove")
    frame.put(23, 1, 20, "pine", "reading", 1)
    frame.put(23, 1, 21, "indigo", "pad")
    home.frame(frame)
    home.cover(25, 5, 20, 12, 4, 1)

    # 横向短廊接饭厅。茶室山墙外的两格踏板接到另一侧檐下。
    link = Frame()
    for x, z in rect(15, 23, 21, 27):
        link.put(x, 0, z, "cedar", "deck")
    for z in (23, 27):
        for x in range(15, 22):
            if x in (16, 20):
                link.column(x, z, 1, 4)
            else:
                link.put(x, 4, z, "cedar", "beam")
                link.put(x, 1, z, "cedar", "rail")
    for x, z in rect(29, 8, 30, 12):
        link.put(x, 0, z, "cedar", "deck")
        if z in (8, 12):
            link.put(x, 1, z, "cedar", "rail")
    home.frame(link)
    home.cover(18, 5, 25, 2, 3)
    home.steps_up(21, 10, 0, 1, face=EAST)
    home.steps_up(21, 29, 0, 1, face=EAST)
    home.steps_up(29, 29, 0, 1, face=WEST)
    home.stops.update({"杉木长廊": (25, 1, 14), "檐下茶炉": (26, 1, 21), "饭厅短廊": (18, 1, 25)})


def west_wing(home):
    home.hall("饭厅", (8, 26), (4, 10), 1, {NORTH: (8,), EAST: (19, 25, 33), SOUTH: (8,)})
    home.steps_up(7, 14, 0, 1)
    home.steps_up(7, 38, 0, 1, face=NORTH)
    for z in (18, 32):
        home.steps_up(15, z, 0, 1, face=WEST)
    for z in (23, 30):
        screen_row(home, 5, z, 3, 1)
        screen_row(home, 11, z, 1, 1)
    for z, item in enumerate(("barrel", "smoker", "furnace", "crafting_table", "barrel"), 17):
        if item == "barrel":
            state = mc(item, facing="up", open=False)
        elif item == "crafting_table":
            state = mc(item)
        else:
            state = mc(item, facing="east", lit=False)
        home.set(5, 1, z, state)
    home.set(6, 1, 22, mc("water_cauldron", level=3))
    home.join(11, 1, 17, "pine", "cabinet", 1)
    home.set(11, 2, 17, mc("potted_fern"))
    home.table(8, 1, 26)
    home.shelves(5, 1, 28, 4, 3)
    home.set(5, 1, 31, mc("loom", facing="east"))
    home.set(5, 1, 32, mc("crafting_table"))
    home.set(5, 1, 33, mc("smithing_table"))
    for z in (34, 35):
        home.set(5, 1, z, mc("barrel", facing="up", open=False))
    home.set(11, 1, 35, mc("barrel", facing="up", open=False))
    home.join(10, 1, 35, "pine", "cabinet", 2)
    home.stops.update({"厨房": (8, 1, 19), "饭厅": (10, 1, 25), "手作间": (8, 1, 33)})


def tea_room(home):
    home.hall("茶室", (39, 10), (7, 3), 1, {WEST: (10,), SOUTH: (36, 43)}, glass=True)
    home.steps_up(42, 16, 0, 1, face=NORTH)
    home.shelves(45, 1, 8, 4, 1)
    frame = Frame()
    frame.couch(33, 1, 8, "felt", 3)
    for x in (36, 37):
        frame.put(x, 1, 10, "pine", "low")
        frame.put(x, 1, 9, "indigo", "pad")
        frame.put(x, 1, 11, "indigo", "pad")
    frame.put(35, 1, 10, "stove", "stove")
    frame.desk(41, 1, 8, 3, "pine")
    frame.put(42, 1, 9, "pine", "chair", 2)
    for x in range(38, 41):
        frame.put(x, 1, 15, "cedar", "bench")
    home.frame(frame)
    home.stops["茶室"] = (39, 1, 11)


def bed_alcove(home):
    # 床帐四角落柱，床脚和通往阳台的过道都留在两柱之间。
    frame = Frame()
    for x in (41, 46):
        for z in (41, 43):
            for y in (7, 8):
                frame.put(x, y, z, "cedar", "post")
            frame.put(x, 9, z, "cedar", "joint")
        frame.put(x, 7, 42, "cedar", "panel", 1)
        frame.put(x, 8, 42, "cedar", "lattice", 1)
        frame.put(x, 9, 42, "cedar", "beam", 1)
    for z in (41, 43):
        for x in range(42, 46):
            frame.put(x, 9, z, "cedar", "beam")
    for x, z in rect(41, 41, 46, 43):
        frame.put(x, 10, z, "indigo", "canopy")
    home.frame(frame)
    home.bed(44, 7, 42, "cyan")
    for z, part in ((42, "foot"), (43, "head")):
        home.set(43, 7, z, mc("cyan_bed", facing="south", part=part, occupied=False))
    home.join(42, 7, 43, "pine", "cabinet", 2)
    home.set(42, 8, 43, mc("potted_fern"))
    home.pave((42, 40, 45, 40), mc("light_gray_carpet"), 7)
    home.join(46, 7, 39, "pine", "reading", 1)
    home.join(45, 7, 39, "felt", "pad")


def rear_house(home):
    # 西端是通高的小厅。寝楼退到池后，低厅屋脊在楼前收住。
    home.pave((18, 34, 48, 46), home.style.floor, 0)
    home.room((19, 36, 47, 44), 1, {NORTH: (25, 39)}, glass=True)
    home.steps_up(37, 33, 0, 1, 5)
    home.steps_up(31, 40, 1, 6, 3, EAST, "spruce", indoor=True)
    for x in range(31, 37):
        for z in (39, 43):
            top = min(5, x-30)
            for y in range(1, top+1):
                home.join(x, y, z, "cedar", "panel")
            if top < 5:
                home.join(x, top+1, z, "cedar", "rail")
    # 从第二级开始开楼板，给上楼时身体前缘留出额外的净空。
    for x, z in rect(28, 34, 48, 46):
        if 32 <= x <= 36 and 40 <= z <= 42:
            continue
        home.join(x, 6, z, "cedar", "deck")
    for x in range(31, 37):
        for z in (39, 43):
            home.join(x, 7, z, "cedar", "rail")
    for z in range(40, 43):
        home.join(31, 7, z, "cedar", "rail", 1)

    home.room((29, 36, 47, 44), 7, {NORTH: (34, 43), SOUTH: (37,)}, glass=True)
    for z in (34, 46):
        home.colonnade(19, 47, z, 1, 5, False, (25, 39) if z == 34 else ())
        home.colonnade(28, 48, z, 7, 5, False, rail=True)
    for x in (28, 48):
        for z in range(35, 46):
            home.join(x, 7, z, "cedar", "rail", 1)
    home.cover(22, 6, 40, 5, 7, close=True)
    home.cover(38, 12, 40, 11, 7, close=True)

    home.shelves(20, 1, 42, 5, 3)
    frame = Frame()
    frame.couch(22, 1, 43, "felt", 3)
    frame.put(22, 1, 41, "pine", "reading")
    frame.put(22, 1, 40, "indigo", "pad")
    frame.desk(25, 1, 43, 3, "pine")
    frame.shelf(46, 1, 38, 5, 3, "pine", 1)
    for x in (43, 44):
        frame.put(x, 1, 43, "pine", "cabinet", 2)
    home.frame(frame)
    home.table(42, 1, 40)
    screen_row(home, 28, 40, 4, 1, along_z=True)
    screen_row(home, 39, 40, 4, 7, along_z=True)
    home.shelves(30, 7, 42, 5, 3)
    home.join(32, 7, 37, "pine", "reading")
    home.join(32, 7, 38, "indigo", "pad")
    bed_alcove(home)
    home.stops.update({"西厅书榻": (24, 1, 40), "起居厅": (39, 1, 40), "楼梯下": (30, 1, 41),
                       "楼上书房": (35, 7, 38), "卧房": (43, 7, 39),
                       "楼上望池": (43, 7, 35), "后窗外廊": (35, 7, 45)})


def kitchen_garden(home):
    home.path([(17, 1), (17, 11), (20, 11)], block=FLAG)
    home.path([(17, 11), (17, 19), (16, 19)])
    home.path([(17, 11), (14, 11), (14, 13), (8, 13)])
    home.pave((6, 13, 14, 14), GRAVEL)
    home.pave((13, 7, 14, 12), GRAVEL)
    home.pave((6, 8, 12, 12), mc("farmland", moisture=7))
    home.pond([(8, 12, 9, 9)])
    for x, z in rect(6, 8, 12, 12):
        if x != 9:
            home.set(x, 0, z, mc("wheat" if x < 9 else "carrots", age=7))
    home.set(6, 0, 7, mc("composter", level=5))
    home.set(14, 0, 7, mc("barrel", facing="up", open=False))
    home.path([(20, 30), (20, 31), (17, 31), (17, 33), (16, 33)])
    home.path([(8, 39), (8, 42), (11, 42)])
    home.pave((11, 41, 14, 44), FLAG)
    home.join(13, 0, 43, "dressed", "table")
    for z in (42, 44):
        home.join(13, 0, z, "dressed", "bench")
    home.stops.update({"菜畦边": (13, 0, 10), "林下石桌": (12, 0, 43)})


def water_garden(home):
    home.path([(43, 17), (49, 17), (49, 31), (39, 31)])
    home.path([(30, 30), (30, 32), (39, 32)], block=FLAG)
    home.pond([(18, 18, 35, 39), (19, 20, 34, 41), (21, 21, 32, 42),
               (22, 22, 30, 44), (23, 25, 29, 46), (26, 27, 29, 43),
               (28, 28, 32, 42), (29, 29, 34, 40), (30, 30, 36, 38)])
    # 木台下保留水面。四个支点使用可含水的柱脚，余下水格保持原版水源。
    for x, z in rect(29, 23, 33, 27):
        home.join(x, 0, z, "cedar", "deck")
        if x in (29, 33) and z in (23, 27):
            home.blocks[x, -1, z] = Piece("cedar", "foot").state(wet=True, flooded=True)
        if z in (23, 27):
            home.join(x, 1, z, "cedar", "rail")
    home.join(32, 1, 25, "pine", "low", 1)
    for z in (24, 26):
        home.join(32, 1, z, "indigo", "pad")
    for x, z in ((34, 20), (35, 20), (36, 19), (39, 28), (40, 29), (43, 26), (45, 24)):
        home.set(x, 0, z, mc("lily_pad"))
    home.stops.update({"池边木台": (31, 1, 25), "东院小径": (49, 0, 25)})


def planting(home):
    home.garden(
        [(4, 6, "lingyue_3"), (4, 11, "beiyuan_5"), (12, 6, "donghai_2"),
         (25, 5, "lingyue_4"), (19, 16, "donghai_1"), (18, 29, "lingyue_5"),
         (4, 41, "lingyue_3"), (7, 45, "beiyuan_1"), (14, 45, "beiyuan_4"),
         (31, 19, "donghai_1"), (43, 20, "moyu_1"), (45, 28, "beiyuan_5"),
         (50, 6, "lingyue_1"), (50, 12, "lingyue_2"), (50, 43, "donghai_2")],
        [(4, 8), (5, 10), (3, 12), (12, 5), (11, 6), (24, 6), (26, 5),
         (20, 15), (19, 17), (20, 17), (16, 29), (17, 29), (20, 28),
         (5, 40), (4, 42), (6, 44), (10, 45), (11, 46), (15, 45),
         (30, 18), (31, 20), (32, 19), (33, 20), (42, 19), (45, 21), (46, 22),
         (47, 26), (44, 27), (44, 29), (46, 29), (50, 9), (50, 42), (49, 44),
         (27, 2), (28, 1), (29, 2), (39, 2), (40, 2), (45, 1), (46, 2)],
        [(17, 36, 6), (17, 35, 4), (16, 37, 7), (17, 38, 6), (16, 39, 5),
         (47, 20, 6), (46, 19, 7), (47, 19, 5), (51, 33, 6), (50, 35, 8), (51, 36, 5),
         (28, 2, 5), (30, 2, 4), (43, 2, 5), (44, 1, 6), (45, 2, 7)])
    home.lanterns((15, 0, 8), (20, 0, 13), (6, 0, 39), (32, 0, 30), (46, 0, 18))
    for x, z, turn in ((20, 16, 2), (30, 21, 3), (31, 21, 1), (42, 20, 1),
                       (46, 26, 0), (43, 28, 1), (45, 29, 2), (15, 44, 0)):
        home.join(x, 0, z, "slate", "rock", turn)


def build(info):
    home = House(info, Style("blue_tile", "cedar"), 17,
                 "厨房和菜畦在西院。沿杉木廊走过隔扇，就能看见东院的池水。檐下的长凳旁摆着茶炉，卧房在后厅楼上。")
    enclosure(home)
    kitchen_garden(home)
    water_garden(home)
    gallery(home)
    west_wing(home)
    tea_room(home)
    rear_house(home)
    planting(home)
    home.views = [
        ("杉木长廊", (25.5, 2.63, 31.5), (25.5, 2.8, 9)),
        ("进门看西院", (17.5, 1.65, 7.5), (22.5, 3.7, 19.5)),
        ("西院菜畦", (14.5, 1.65, 8.5), (8, 3, 15)),
        ("檐下茶炉", (24.5, 2.65, 18.8), (30, 2.1, 23)),
        ("东院池边", (41.5, 1.65, 18.5), (28.5, 3.4, 27.5)),
        ("楼上看树梢", (42.5, 8.65, 35.5), (33, 4.3, 19)),
        ("卧房窗边", (42.5, 8.65, 37.5), (44, 8.3, 42.5)),
    ]
    return home
