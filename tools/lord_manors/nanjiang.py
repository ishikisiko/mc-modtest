"""镇澜府。保留临水吊脚、抬梁和重檐，廊栏在交汇处让出通道。"""


def draw(f):
    # 堂内整铺石板，吊脚在楼板下收头，四边仍留出原有的木包边。
    f.floor("main_hall", -17, 32, 17, 56, 20, "stone")
    # 镇澜殿的夹层在二十四格处接藏档廊。下层大门通到夹层梁底，楼上的门在东山墙。
    for y in (20, 24):
        f.open_bay("main_hall", (-19, y, 31, 19, y+3, 57), "body", "detail", "structure")
    f.seven_bays(20, 32, "green_plaster", archive_door=39)
    # 东侧腰窗嵌在下层屋瓦里，保留这一面和屋瓦的原接缝。
    f.open_bay("main_hall", (-14, 28, 34, 12, 32, 54), "body", "detail")
    f.room(-13, 12, 35, 52, 28, 4, "green_plaster", doors=(), window="casement",
           shared={(12, z) for z in range(35, 53)},
           windows={(x, z) for x in range(-12, 12) for z in (35, 52)}
           | {(x, z) for x in (-13, 12) for z in range(36, 52)},
           studs={(x, z) for x in (-8, -3, 2, 7) for z in (35, 52)}
           | {(x, z) for x in (-13, 12) for z in (40, 47)})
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
        f.open_bay("residence", (25, y, 58, 49, y+6, 84), "body", "detail", "structure")
        f.room(26, 47, 59, 82, y, 6, "green_plaster", clear=4, window="casement",
               doors={(x, 59) for x in (35, 36, 37, 38)},
               windows={(x, z) for x in range(27, 47) for z in (59, 82)}
               | {(x, z) for x in (26, 47) for z in range(60, 82)},
               studs={(x, z) for x in (30, 34, 39, 44) for z in (59, 82)}
               | {(x, z) for x in (26, 47) for z in (64, 69, 74, 79)})
    f.open_bay("residence", (30, 31, 71, 45, 35, 82), "body", "detail")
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
