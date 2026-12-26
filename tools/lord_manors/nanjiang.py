"""镇澜府。保留临水吊脚、抬梁和重檐，廊栏在交汇处让出通道。"""


def pier(f, owner, x, z, bed, deck):
    """高台落在一格粗的木桩上。伸入河道的桩脚用整石砌到水面。"""
    footing = max(bed+1, 8)
    f.solid(owner, (x, bed, z, x+1, footing, z+1), "stone_dark", "structure")
    f.solid(owner, (x, footing, z, x+1, deck, z+1), "frame", "structure")


def riverside(f):
    # 镇澜殿从河床跨上东岸。中间一排的桩脚逐级踏上斜岸。
    f.open_bay("main_hall", (-18, 4, 31, 18, 20, 57), "structure")
    f.floor("main_hall", -18, 32, 18, 56, 20, "stone")
    for z, bank in ((32, 7), (37, 8), (41, 8), (46, 9), (51, 8), (55, 7)):
        pier(f, "main_hall", -17, z, 5, 19)
        pier(f, "main_hall", -13, z, bank, 19)
        pier(f, "main_hall", -8, z, 13 if z == 55 else 14, 19)
        for x in (-3, 2, 7, 12, 16):
            pier(f, "main_hall", x, z, 14, 19)

    # 殿前高台靠正殿的一边共用后面一排木桩，两端各补一根。
    f.rebuild("ceremony", "structure")
    f.floor("ceremony", -22, 28, 22, 32, 20, "stone")
    for z in (28, 31):
        pier(f, "ceremony", -22, z, 5, 19)
        pier(f, "ceremony", 21, z, 14, 19)
    pier(f, "ceremony", -17, 28, 5, 19)
    pier(f, "ceremony", -13, 28, 7, 19)
    pier(f, "ceremony", -8, 28, 13, 19)
    for x in (-3, 2, 7, 12, 16):
        pier(f, "ceremony", x, 28, 14, 19)

    # 下院的两道承梁穿到三门府楼下。石阶与院面原有的半格接缝留在上方。
    f.rebuild("middle", "structure")
    for z in (18, 23):
        f.bearing("ceremony", (-22, 16, z, 50, 16.5, z+1), "frame")
        for x, bed in ((-22, 5), (-17, 5), (-13, 6), (-8, 13)):
            pier(f, "ceremony", x, z, bed, 16)
        for x in (-3, 2, 7, 12, 16, 21, 26, 30, 35, 40, 45, 49):
            pier(f, "ceremony", x, z, 14, 16)


def timber_decks(f):
    # 三门府楼有两格宽的前廊，前檐和外墙共用一排柱脚。
    f.open_bay("gate", (25, 13, 0, 54, 17, 18), "structure")
    for z in (1, 4, 8, 12, 16):
        f.bearing("gate", (27, 16, z, 49, 16.5, z+1), "frame")
        for x in (27, 31, 35, 40, 44, 48):
            f.column(x, z, 14, 15, "greenwood")

    # 侧厅和外台共用一整副柱网。朝南的最后一跨接后阁走廊。
    f.open_bay("office", (30, 13, 31, 44, 17, 47), "structure")
    f.rebuild("office_terrace", "structure")
    for z in (24, 29, 34, 39, 44, 49):
        f.bearing("office_terrace", (27, 16, z, 47, 16.5, z+1), "frame")
        for x in (27, 32, 37, 41, 46):
            f.column(x, z, 14, 15, "greenwood")

    # 膳房西侧随岸下降。运货木桥上来的两个踏面仍接在原来的楼板上。
    f.open_bay("kitchen", (-8, 10, 65, 8, 17, 79), "structure")
    f.rebuild("kitchen_terrace", "structure")
    for z, bank in ((63, 12), (67, 11), (72, 10), (76, 9), (80, 9)):
        f.bearing("kitchen_terrace", (-9, 16, z, 9, 16.5, z+1), "frame")
        f.column(-9, z, bank, 15, "greenwood")
        for x in (-5, 0, 4, 8):
            f.column(x, z, 14, 15, "greenwood")

    # 后阁前廊东端与折廊共柱，不在原柱旁边再立一根。
    f.open_bay("residence", (22, 13, 55, 50, 17, 83), "structure")
    for z in (55, 58):
        f.bearing("residence", (22, 16, z, 46, 16.5, z+1), "frame")
        for x in (22, 27, 31, 36, 40, 45):
            f.column(x, z, 14, 15, "greenwood")
    for z in (60, 64, 69, 74, 78, 82):
        f.bearing("residence", (26, 16, z, 48, 16.5, z+1), "frame")
        for x in (26, 30, 35, 39, 43, 47):
            f.column(x, z, 14, 15, "greenwood")


def draw(f):
    riverside(f)
    timber_decks(f)
    # 镇澜殿的夹层在二十四格处接藏档廊。下层大门通到夹层梁底，楼上的门在东山墙。
    f.open_bay("main_hall", (-19, 20, 31, 19, 23, 57), "body", "detail", "structure")
    f.seven_bays(20, 32, "green_plaster", "greenwood", archive_door=39)

    # 四坡顶下是一整圈采光窗。侧窗比旧东窗后退一格，窗棂不再穿瓦。
    f.room(-12, 11, 35, 52, 29, 5, "green_plaster", doors=(), window="casement", window_rows=(2, 3),
           windows={(x, z) for x in range(-11, 11) for z in (35, 52)}
           | {(x, z) for x in (-12, 11) for z in range(36, 52)},
           studs={(x, z) for x in (-8, -3, 2, 7) for z in (35, 52)}
           | {(x, z) for x in (-12, 11) for z in (40, 47)})
    for z in (35, 52):
        f.bearing("main_hall", (-11, 34, z, 11, 34.5, z+1), "frame")
    for x in (-13, 11):
        f.bearing("main_hall", (x, 34, 35, x+2, 34.5, 53), "frame")
    f.rebuild("main_hall", "furniture")
    f.desk(-3, 20, 49, 6, "greenwood")
    f.put(0, 20, 50, "greenwood", "chair", 2)
    for z in (37, 42):
        f.desk(-12, 20, z, 4, "greenwood")
        f.desk(8, 20, z, 4, "greenwood")
        for x in (-10, 9):
            f.put(x, 20, z+1, "greenwood", "chair", 2)

    # 侧厅临门的两架书案隔着通道相向，门侧的长窗对着入府平台。
    f.open_bay("office", (29, 17, 30, 45, 21, 48), "body", "structure", "detail")
    f.room(30, 43, 31, 46, 17, 4, "green_plaster",
           doors={(x, 31) for x in range(35, 39)} | {(43, 42), (43, 43)},
           windows={(x, z) for x in (31, 32, 33, 40, 41, 42) for z in (31, 46)}
           | {(x, z) for x in (30, 43) for z in (33, 34, 35, 38, 39, 40, 44)},
           studs={(34, 31), (39, 31), (34, 46), (39, 46), (30, 36), (43, 36), (30, 41), (43, 41)})
    f.rebuild("office", "furniture")
    f.shelf(39, 17, 45, 6, 3, "greenwood", 2)
    f.desk(33, 17, 40, 3, "greenwood", 3)
    f.desk(40, 17, 38, 3, "greenwood", 1)
    f.put(32, 17, 39, "greenwood", "chair", 3)
    f.put(41, 17, 39, "greenwood", "chair", 1)

    # 三层后阁保留东北的折返梯井和通到高廊的门，最上层殿身内收。
    for y in (17, 24):
        f.gallery_floor(26, 48, 59, 83, y+7)
        f.open_bay("residence", (25, y, 58, 49, y+6, 84), "body", "detail", "structure")
        f.room(26, 47, 59, 82, y, 6, "green_plaster", clear=4, window="casement",
               doors={(x, 59) for x in (35, 36, 37, 38)},
               windows={(x, z) for x in range(27, 47) for z in (59, 82)}
               | {(x, z) for x in (26, 47) for z in range(60, 82)},
               studs={(x, z) for x in (30, 34, 39, 44) for z in (59, 82)}
               | {(x, z) for x in (26, 47) for z in (64, 69, 74, 79)})
    # 望川阁正脸的铜条承着题匾。两侧的栏杆在柱间收头，正面敞向高廊。
    f.open_bay("residence", (25, 31, 58, 49, 36, 84), "body", "detail", "structure",
               materials=("wall", "window", "wood", "frame"))
    for z in (59, 82):
        for x in (26, 30, 34, 39, 43, 47):
            f.column(x, z, 31, 34, "greenwood")
        f.bearing("residence", (26, 35, z+0.5, 48, 36, z+0.875), "frame")
    for x in (26, 47):
        f.bearing("residence", (x+0.25, 36, 59, x+0.75, 36.5, 83), "frame")
        for z in range(60, 82):
            if z in (64, 70, 76):
                f.column(x, z, 31, 35, "greenwood")
            else:
                f.put(x, 31, z, "greenwood", "rail", 1)
    f.bearing("residence", (27, 36, 82.5, 47, 36.5, 82.875), "frame")
    f.bearing("residence", (31, 35, 72, 44, 35.3125, 82), "frame")
    f.room(31, 43, 72, 81, 31, 4, "green_plaster", doors={(36, 72), (37, 72)},
           windows={(x, z) for x in (32, 33, 34, 40, 41, 42) for z in (72, 81)}
           | {(x, z) for x in (31, 43) for z in (74, 75, 78, 79)},
           studs={(35, 72), (38, 72), (35, 81), (38, 81), (31, 76), (43, 76)})
    f.rebuild("residence", "furniture")
    f.desk(31, 17, 75, 4, "greenwood")
    f.put(33, 17, 76, "greenwood", "chair", 2)
    for x in (28, 34):
        f.couch(x, 24, 78, "felt", 2)
        f.put(x+1, 24, 78, "greenwood", "cabinet", 2)
    f.desk(30, 24, 66, 4, "greenwood")
    f.put(32, 24, 67, "greenwood", "chair", 2)
    f.shelf(38, 24, 81, 4, 3, "greenwood", 2)
    f.desk(34, 31, 77, 6, "greenwood")
    f.put(37, 31, 78, "greenwood", "chair", 2)
    f.shelf(30, 31, 81, 4, 3, "greenwood", 2)
    f.floor("residence", 27, 73, 31, 78, 31, "jade")

    # 东廊靠外一面通长，朝内的一面在三门府楼旁开口。柱位由旧屋盖下原有柱脚承接。
    f.rebuild("public_gallery", "detail", "floor")
    f.open_bay("public_gallery", (53, 13, -10, 59, 17, 93), "structure")
    posts = range(-9, 88, 8)
    for z in range(-10, 92):
        for x in range(53, 58):
            f.put(x, 16, z, "greenwood", "deck")
        if z in range(-9, 92, 4):
            for x in (53, 57):
                f.column(x, z, 14, 15, "greenwood")
        if z in posts:
            continue
        f.put(57, 17, z, "greenwood", "rail", 1)
        if z < 8 or z >= 12:
            f.put(53, 17, z, "greenwood", "rail", 1)
    f.rebuild("upper_balcony", "detail")
    for x in range(25, 50):
        f.put(x, 31, 55, "greenwood", "rail")
    for z in range(56, 59):
        f.put(49, 31, z, "greenwood", "rail", 1)
    f.rebuild("upper_gallery", "detail")
    for x in range(18, 26):
        f.put(x, 24, 38, "greenwood", "rail")
    for x in range(18, 22):
        f.put(x, 24, 41, "greenwood", "rail")
    for z in range(39, 55):
        if z not in (43, 51):
            f.put(25, 24, z, "greenwood", "rail", 1)
            if z >= 42:
                f.put(22, 24, z, "greenwood", "rail", 1)
    for x in range(26, 50):
        f.put(x, 24, 55, "greenwood", "rail")
    for z in range(56, 59):
        f.put(49, 24, z, "greenwood", "rail", 1)
    f.rebuild("archive", "detail", "furniture")
    for z in range(36, 55):
        f.put(12, 24, z, "greenwood", "rail", 1)
    f.shelf(16, 24, 54, 4, 3, "greenwood", 2)
    f.rebuild("dock", "detail", "furniture")
    for z in range(37, 54):
        f.put(-25, 11, z, "greenwood", "rail", 1)
        f.put(-19, 11, z, "greenwood", "rail", 1)
    for z in (42, 46):
        f.put(-22, 11, z, "greenwood", "cabinet", 3)
        f.put(-22, 11, z+1, "greenwood", "cabinet", 3)

    f.rebuild("gate", "furniture")
    f.desk(30, 17, 12, 2, "greenwood")
    f.triple_gate(38, 18, "green_plaster", side_doors={(48, 9), (48, 10)})
    f.rebuild("kitchen", "furniture")
    f.open_bay("kitchen", (-9, 17, 64, 9, 20, 80), "body", "detail", "structure")
    f.room(-8, 7, 65, 78, 17, 3, "green_plaster", clear=3,
           doors={(-8, 70), (-8, 71), (7, 72), (7, 73)},
           windows={(x, z) for x in (-6, -5, -2, -1, 0, 1, 4, 5) for z in (65, 78)}
           | {(x, z) for x in (-8, 7) for z in (67, 68, 75, 76)},
           studs={(x, z) for x in (-4, 3) for z in (65, 78)})
    for x in (-5, 2):
        f.put(x, 17, 76, "stove", "stove", 2)
        f.put(x+1, 17, 76, "logs", "logs")
    f.desk(-4, 17, 67, 4, "greenwood")
    f.rebuild("workbay", "furniture")
    f.desk(3, 14, 43, 4, "greenwood")
    for x in (4, 5, 9, 10):
        f.put(x, 14, 51, "greenwood", "cabinet")
