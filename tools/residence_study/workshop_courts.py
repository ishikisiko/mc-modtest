"""曲院作坊宅。大门和料库共用平地，侧廊绕过炉房才升到后宅。"""

from tools.architecture_kit import Frame, Piece
from tools.architecture_kit.pitched import BROAD, NARROW, pitched

from .craft import DIRT, EAST, FLAG, GRAVEL, NORTH, SOUTH, STONE, WEST, WOOD, House, Style, mc, rect


def _forecourt(home):
    home.pave((2, 2, 39, 2), DIRT)
    home.pave((2, 3, 2, 15), DIRT)
    home.pave((15, 0, 21, 6), STONE)
    home.pave((17, 0, 19, 6), FLAG)
    home.screen(18, 2, 10, gate=True)
    home.pave((9, 5, 30, 16), GRAVEL)
    home.pave((5, 9, 12, 15), GRAVEL)
    home.pave((11, 6, 28, 16), mc("polished_andesite"))
    home.pave((12, 7, 27, 15), FLAG)
    home.pave((2, 16, 29, 29), STONE)
    home.pave((10, 17, 27, 28), mc("polished_andesite"))
    home.pave((29, 4, 40, 16), STONE)
    home.pave((34, 6, 38, 14), WOOD)
    home.pave((29, 17, 33, 33), STONE)
    home.pave((30, 5, 32, 33), FLAG)
    home.stops["卸货前场"] = (18, 0, 10)
    for x in (*range(2, 8), *range(29, 40)):
        home.set(x, 0, 2, STONE)
        home.join(x, 1, 2, "whitewash", "stud" if x in (2, 34, 39) else "infill")
        home.join(x, 2, 2, home.style.tile, "ridge")
    for z in range(3, 17):
        home.set(2, 0, z, STONE)
        home.join(2, 1, z, "dressed", "parapet", 1)

    # 木车连轮宽三格，能通过宅门。卸完车停靠在树边，主路留给下一车。
    cart = Frame()
    for z in (11, 13):
        for x, turn in ((7, 2), (8, 0)):
            cart.put(x, 0, z, "rim", "rim_bottom", turn)
            cart.put(x, 1, z, "rim", "rim_top", turn)
    for x in range(6, 10):
        cart.put(x, 0, 12, "oak", "deck")
        cart.put(x, 1, 12, "logs", "logs", 1)
    for z in (11, 13):
        for x in (9, 10, 11, 12):
            cart.put(x, 0, z, "cedar", "beam")
    home.frame(cart)
    home.stops["柴车"] = (11, 0, 12)


def _forge_roof(home):
    # 抬起正脊中段。主坡只铺到气窗的下槛，炉口上部通向两侧直棂。
    roof = Frame()
    pitched(roof, (15, 6, 23), 14, BROAD, 0, home.style.tile)
    for x, y, z in tuple(roof.pieces):
        if 9 <= x <= 21 and 22 <= z <= 24 and y > 6:
            del roof.pieces[x, y, z]
    # 这两道檩木托住转坡处，气窗底下留一条连续的排烟缝。
    for x in range(3, 28):
        for z in (19, 27):
            roof.put(x, 7, z, "pine", "deck")
        for z in (21, 25):
            roof.put(x, 8, z, "pine", "deck")
    for x in range(9, 22):
        for z in (22, 24):
            if (x, z) != (17, 24):  # 炉膛正上方一直通到气窗。
                roof.put(x, 9, z, "pine", "deck")
        for z in (21, 25):
            for y in (10, 11):
                roof.put(x, y, z, "pine", "post" if x in (9, 15, 21) else "lattice")
    for x in (9, 21):
        roof.put(x, 9, 23, "pine", "deck", 1)
        for z in (22, 23, 24):
            for y in (10, 11):
                roof.put(x, y, z, "pine", "lattice", 1)
    pitched(roof, (15, 12, 23), 8, NARROW, 0, home.style.tile)
    for x in (9, 22):
        for z in range(18, 29):
            if z != 23:
                roof.put(x, 6, z, "pine", "deck", 1)
    for x in (2, 28):
        for z in range(18, 29):
            for y in range(7, 10):
                if (x, y, z) not in roof.pieces and y <= 6 + BROAD[6-abs(z-23)][0]:
                    roof.put(x, y, z, "pine", "lattice", 1)
    # 敞开的炉房能仰看两层屋面。转坡处铺带横梁的望板，遮住筒瓦背缝。
    for point, piece in roof.pieces.items():
        if piece.cut == "purlin":
            roof.pieces[point] = Piece("pine", "deck", piece.turn)
    home.frame(roof, cover=True)


def _forge(home):
    frame = Frame()
    # 前檐四间敞开。东尽间的吊盘和绞盘悬在同一根横梁下。
    frame.room(2, 28, 17, 29, 0, 6, "whitewash",
               shared={(x, 17) for x in range(2, 29)},
               doors={(28, z) for z in range(19, 22)} | {(x, 29) for x in range(23, 26)},
               studs={(x, 29) for x in (9, 15, 22)} | {(2, 23), (28, 23)},
               windows={(x, 29) for x in (5, 6, 7, 11, 12, 13, 19, 20, 21)}
               | {(x, z) for x in (2, 28) for z in (19, 20, 21, 25, 26, 27)},
               window_rows=(2, 3, 4), window="shutter")
    for x in range(2, 29):
        if x in (2, 9, 15, 22, 28):
            frame.pier(x, 17, 0, 5, "lacquer")
        elif x == 23:
            frame.put(x, 5, 17, "bronze", "pulley")
            frame.put(x, 0, 17, "bronze", "winch")
            for y in range(1, 5):
                frame.put(x, y, 17, "rope", "tie")
        elif x == 26:
            frame.put(x, 5, 17, "bronze", "pulley")
            for y, cut in enumerate(("pan", "fork", "tie", "tie"), 1):
                frame.put(x, y, 17, "brass", cut)
        elif x in (5, 12, 18):
            frame.put(x, 5, 17, "lacquer", "lintel")
            frame.put(x, 4, 17, "lantern", "lamp")
        else:
            frame.put(x, 5, 17, "lacquer", "beam")
    home.frame(frame)
    _forge_roof(home)
    home.stops["吊料处"] = (25, 0, 18)
    home.stops["锻造间"] = (16, 0, 20)

    # 炉膛退进石砌炉墙，锻台和淬水槽分列两旁，炉前有一条贯通两端的横道。
    brick = mc("polished_blackstone_bricks")
    for y in range(3):
        home.pave((13, 25, 21, 25), brick, y)
        for x in (13, 15, 19, 21):
            home.set(x, y, 24, brick)
    for x in (14, 20):
        home.set(x, 0, 24, mc("blast_furnace", facing="north", lit=True))
        home.set(x, 1, 24, mc("furnace", facing="north", lit=False))
        home.set(x, 2, 24, brick)
    for x, facing in ((16, "west"), (18, "east")):
        home.set(x, 0, 24, mc("magma_block"))
        home.set(x, 2, 24, mc("polished_blackstone_brick_stairs", facing=facing, half="top",
                              shape="straight", waterlogged=False))
    home.set(17, 0, 24, mc("campfire", facing="north", lit=True, signal_fire=False, waterlogged=False))
    for y, left, right in ((3, 13, 21), (4, 15, 19), (5, 16, 18)):
        home.pave((left, 25, right, 25), brick, y)
        for x in range(left, right + 1):
            if x != 17:
                home.set(x, y, 24, brick)
    for x in range(13, 22):
        home.join(x, 3, 23, "inkstone", "band")
    home.set(14, 0, 21, mc("anvil", facing="east"))
    home.set(13, 0, 21, mc("smithing_table"))
    home.set(12, 0, 21, mc("crafting_table"))
    home.set(23, 0, 24, mc("grindstone", face="floor", facing="north"))
    home.set(24, 0, 24, mc("stonecutter", facing="north"))
    home.pond([(24, 25, 25, 26)])
    for z in (24, 25):
        home.join(27, 0, z, "dressed", "coping")
    home.stops["炉膛"] = (17, 0, 22)
    home.stops["淬水槽"] = (25, 0, 23)


def _loft(home):
    # 阁楼只占西侧一跨。上层楼板与扶栏绕开两格宽的梯井。
    home.steps_up(4, 19, 0, 4, 2, block="spruce", indoor=True)
    deck = Frame()
    for x, z in rect(3, 18, 9, 28):
        if x in (4, 5) and 19 <= z <= 22:
            continue
        deck.put(x, 3, z, "pine", "deck")
        if x == 9:
            deck.put(x, 4, z, "pine", "rail", 1)
        elif z == 18:
            deck.put(x, 4, z, "pine", "rail")
        elif x in (3, 6) and 19 <= z <= 22:
            deck.put(x, 4, z, "pine", "rail", 1)
    for z in (18, 23, 28):
        deck.column(9, z, 0, 2, "pine")
    deck.desk(4, 0, 25, 4, "pine")
    for x in range(3, 9):
        deck.put(x, 0, 28, "logs", "logs")
        home.set(x, 0, 27, mc("barrel", facing="up", open=False))
    home.frame(deck)
    home.join(7, 4, 24, "pine", "reading", 1)
    home.join(6, 4, 24, "indigo", "pad")
    home.shelves(7, 4, 28, 4)
    home.stops["柴料间"] = (7, 0, 26)
    home.stops["账房小阁"] = (7, 4, 22)


def _ceiling(home, bounds, y, lights):
    """房间的平顶接到原有梁架上，剖开瓦面时一并隐藏。"""
    deck = Frame()
    for x, z in rect(*bounds):
        if (x, y, z) not in home.roof:
            deck.put(x, y, z, "cedar", "deck")
    home.frame(deck, cover=True)
    for x, z in lights:
        home.join(x, y-1, z, "lantern", "lamp")


def _store_and_walk(home):
    home.room((33, 5, 39, 15), 0, {WEST: (9, 13), EAST: (10,)})
    home.colonnade(4, 15, 30, 0, 5, True, openings=(9,))
    home.cover(35, 5, 9, 7, 6, 1, close=True)
    _ceiling(home, (33, 5, 39, 15), 5, ((36, 10),))
    for x in range(34, 39):
        for z, face in ((6, "south"), (14, "north")):
            for y in (0, 1):
                home.set(x, y, z, mc("barrel", facing=face, open=False))
    rack = Frame()
    rack.desk(35, 0, 11, 3, "pine")
    home.frame(rack)
    home.stops["料库"] = (36, 0, 9)
    home.stops["收料廊"] = (31, 0, 11)

    # 几处开间对准作坊侧门、樱树和住宅石阶，行路的人从树下转入后院。
    roof = Frame()
    pitched(roof, (31, 4, 26), 9, NARROW, 1, home.style.tile)
    for z in range(17, 30):
        del roof.pieces[28, 5, z]  # 西侧这段直接接入高屋的山墙。
    home.frame(roof, cover=True)
    frame = Frame()
    for x, posts in ((29, (17, 23, 29, 34)), (33, (17, 22, 26, 31, 34))):
        for z in range(17, 35):
            if z in posts:
                frame.column(x, z, 0, 3, "lacquer")
            elif z in (20, 24, 32):
                frame.put(x, 3, z, "lacquer", "lintel", 1)
                frame.put(x, 2, z, "lantern", "lamp")
            else:
                frame.put(x, 3, z, "lacquer", "beam", 1)
            if x == 33 and z not in posts and not 27 <= z <= 30:
                frame.put(x, 0, z, "lacquer", "rail", 1)
    for x in range(34, 43):
        frame.put(x, 0, 17, "whitewash", "infill")
        frame.put(x, 1, 17, "pine", "lattice" if 36 <= x <= 40 else "panel")
        frame.put(x, 2, 17, "whitewash", "header")
        frame.put(x, 3, 17, home.style.tile, "ridge")
    home.frame(frame)
    home.stops["东侧廊"] = (31, 0, 23)


def _living_quarters(home):
    # 东厨与后屋共用两格高的台基，廊下的路一直通到厨房南门。
    for bounds in ((17, 36, 47, 48), (43, 17, 53, 35)):
        home.pave(bounds, DIRT)
        home.pave(bounds, STONE, 0)
        home.pave(bounds, WOOD, 1)
    home.pave((30, 34, 32, 35), FLAG)
    home.pave((41, 27, 42, 29), FLAG)
    home.pave((47, 15, 49, 16), FLAG)
    home.steps_up(30, 34, 0, 2)
    home.steps_up(41, 27, 0, 2, face=EAST)
    home.steps_up(47, 15, 0, 2)
    home.room((45, 18, 51, 32), 2, {NORTH: (48,), WEST: (28,), SOUTH: (48,)})
    home.colonnade(18, 32, 43, 2, 5, True, openings=(28,), rail=True)
    home.colonnade(18, 32, 53, 2, 5, True, rail=True)
    home.cover(48, 7, 25, 9, 6, 1, close=True)
    _ceiling(home, (45, 18, 51, 32), 7, ((48, 21), (48, 26), (48, 30)))
    home.set(50, 2, 20, mc("barrel", facing="up", open=False))
    home.set(50, 2, 21, mc("crafting_table"))
    home.set(50, 2, 22, mc("furnace", facing="west", lit=False))
    home.set(50, 2, 23, mc("smoker", facing="west", lit=False))
    home.table(48, 2, 25)
    for x in (46, 50):
        home.join(x, 2, 31, "pine", "cabinet", 2)
    home.stops["厨房"] = (48, 2, 22)
    home.stops["饭桌"] = (48, 2, 27)

    # 后檐下留一道窄廊。卧房和书房都开后门，回来晚了可以绕开正厅。
    home.room((18, 38, 46, 46), 2, {NORTH: (24, 31), WEST: (42,), SOUTH: (25, 39)})
    home.colonnade(18, 46, 36, 2, 5, False, openings=(24, 31, 42))
    home.colonnade(18, 46, 48, 2, 5, False, rail=True)
    home.cover(32, 7, 42, 15, 7, close=True)
    _ceiling(home, (18, 38, 46, 46), 7, ((22, 42), (32, 43), (42, 42)))
    # 前廊靠院边设长凳，避开两处台阶和通往东厨的转角。
    for z, a, b in ((17, 43, 46), (17, 50, 53), (35, 48, 53),
                    (36, 18, 29), (36, 33, 42)):
        for x in range(a, b+1):
            if (x, 2, z) not in home.blocks:
                if z == 36 and x in (20, 21, 22, 39, 40, 41):
                    home.join(x, 2, z, "cedar", "bench")
                else:
                    home.join(x, 2, z, "lacquer", "rail")
    for x, a, b in ((53, 33, 34), (43, 33, 35), (47, 36, 48), (17, 46, 48)):
        for z in range(a, b+1):
            home.join(x, 2, z, "lacquer", "rail", 1)
    for x in (27, 37):
        for z in range(39, 46):
            for y in range(2, 7):
                if y == 6:
                    home.join(x, y, z, "whitewash", "header", 1)
                elif z not in (40, 41):
                    cut = ("sash_foot", "sash", "sash", "sash_top")[y-2]
                    home.join(x, y, z, "pine", cut, 1)
    home.table(32, 2, 42, "lacquer")
    for x in (29, 30, 34, 35):
        home.join(x, 2, 45, "pine", "cabinet", 2)
    home.join(32, 2, 45, "brass", "basin")
    home.set(29, 3, 45, mc("potted_bamboo"))
    home.set(35, 3, 45, mc("lantern", hanging=False, waterlogged=False))
    home.shelves(23, 2, 45, 4)
    home.join(21, 2, 41, "pine", "reading", 1)
    home.join(22, 2, 41, "indigo", "pad")
    home.join(41, 2, 45, "pine", "cabinet", 2)
    home.set(41, 3, 45, mc("potted_red_tulip"))
    home.bed(43, 2, 44, "orange")
    for z, part in ((44, "foot"), (45, "head")):
        home.set(42, 2, z, mc("orange_bed", facing="south", occupied=False, part=part))
    home.pave((41, 43, 44, 43), mc("red_carpet"), 2)
    home.shelves(38, 2, 44, 3, 3)
    home.join(40, 2, 42, "lacquer", "low")
    home.join(40, 2, 43, "burgundy", "pad")
    home.stops["起居厅"] = (31, 2, 40)
    home.stops["西书房"] = (23, 2, 42)
    home.stops["卧房"] = (42, 2, 42)
    home.stops["后檐回廊"] = (32, 2, 47)


def _garden(home):
    home.path([(24, 30), (24, 32), (14, 32), (14, 35)])
    home.path([(24, 32), (28, 32)])
    home.path([(35, 28), (39, 28)])
    home.path([(41, 10), (48, 10), (48, 13)])
    home.pave((13, 36, 15, 37), FLAG)
    home.pond([(34, 34, 6, 8), (35, 36, 5, 10), (37, 38, 4, 11),
               (39, 42, 4, 14), (43, 44, 6, 14), (45, 46, 8, 12)])
    for x, z in ((6, 36), (7, 37), (5, 41), (9, 44)):
        home.set(x, 0, z, mc("lily_pad"))

    # 临水平台西角收进一格，接书房西门；沿后墙过来也可直接上平台。
    home.steps_up(13, 36, 0, 2)
    deck = Frame()
    for x, z in rect(12, 38, 16, 46):
        if x == 12 and z in (38, 46):
            continue
        deck.put(x, 1, z, "cedar", "deck")
        if x == 12:
            deck.put(x, 2, z, "cedar", "rail", 1)
        elif z == 46:
            deck.put(x, 2, z, "cedar", "rail")
    for z in (39, 44):
        home.blocks[12, -1, z] = Piece("cedar", "foot").state(wet=True, flooded=True)
        deck.put(12, 0, z, "cedar", "post")
        deck.put(16, 0, z, "cedar", "foot")
    for x in (13, 14, 15):
        deck.put(x, 2, 45, "cedar", "bench")
    deck.put(14, 2, 43, "pine", "low")
    deck.put(14, 2, 42, "burgundy", "pad")
    home.frame(deck)
    home.stops["水边茶台"] = (15, 2, 42)
    home.stops["樱树院"] = (37, 0, 28)
    home.lanterns((10, 0, 6), (27, 0, 6), (40, 0, 26), (36, 0, 30), (11, 0, 33), (16, 2, 38))
    for z in range(21, 24):
        home.join(35, 0, z, "dressed", "bench", 1)
    for x, z, count in ((37, 22, 4), (38, 23, 2), (39, 23, 3), (40, 24, 1), (37, 24, 2)):
        home.set(x, 0, z, mc("pink_petals", flower_amount=count, facing="south"))
    bamboo = [(2, 38, 5), (3, 37, 7), (2, 40, 6), (3, 41, 7),
              (44, 12, 6), (45, 14, 5), (43, 13, 8), (49, 46, 6), (50, 47, 5),
              (40, 33, 6), (41, 34, 7), (41, 32, 5),
              (38, 49, 6), (40, 49, 5), (41, 49, 7)]
    for x, z, _ in bamboo:
        home.pave((x, z, x, z), DIRT)
    home.garden([(5, 6, "moyu_1"), (4, 13, "donghuang_2"), (38, 20, "cherry"),
                 (44, 6, "donghuang_4"), (51, 5, "beiyuan_4"), (52, 12, "donghuang_1"),
                 (4, 33, "donghuang_4"), (3, 45, "lingyue_3"), (7, 47, "donghuang_2"),
                 (51, 42, "moyu_1")],
                [(4, 5), (7, 5), (3, 7), (3, 11), (3, 12), (4, 15),
                 (35, 19), (37, 21), (39, 20), (41, 24), (38, 25), (40, 25),
                 (36, 32), (37, 33), (39, 31), (42, 32), (45, 5), (46, 7),
                 (50, 8), (52, 9), (53, 14), (5, 34), (4, 36), (3, 39),
                 (10, 34), (7, 46), (50, 39), (52, 40), (50, 46), (54, 44)],
                bamboo)


def build(info):
    home = House(info, Style("green_tile", "lacquer"), 18,
                 "前场留出十五格宽的卸货空地，炉台上方开了一排气窗。收工后沿料库旁的长廊绕过樱树院，登两级石阶就到后宅。")
    _forecourt(home)
    _forge(home)
    _loft(home)
    _store_and_walk(home)
    _living_quarters(home)
    _garden(home)
    home.views = [
        ("门前望炉", (18.5, 1.65, 0.5), (17.8, 3.5, 23.5)),
        ("作坊气窗", (21.5, 3.4, 6.3), (16.5, 6.4, 22.5)),
        ("炉前锻台", (23.5, 1.65, 20.5), (16.5, 1.9, 23.5)),
        ("小阁看吊盘", (8.95, 5.65, 21.5), (23.5, 2.1, 17.5)),
        ("料库长廊", (31.5, 1.65, 10.5), (31.5, 2.7, 35.5)),
        ("樱树院", (38.5, 3.65, 37.4), (37.5, 3.7, 22.5)),
        ("临水书房", (7.4, 4.2, 34.8), (15.5, 2.9, 42.5)),
        ("后宅卧房", (39.5, 3.65, 39.5), (42.5, 3.1, 44.5)),
    ]
    return home
