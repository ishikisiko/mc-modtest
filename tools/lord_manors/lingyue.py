"""镇岳府。承岳堂通向上山的宽阶，镇岳殿、藏档廊和观岳阁分处三个标高。"""


def draw(f):
    f.triple_gate(0, 29, "whitewash")

    # 二进是穿堂门。背面四格正对原有山阶，门口不摆案椅。
    f.open_bay("ceremonial_gate", (-10, 35, 39.75, 10, 40, 50), "body", "detail", "structure")
    f.room(-9, 8, 40, 48, 35, 5, "whitewash", clear=4,
           doors={(x, z) for x in range(-2, 2) for z in (40, 48)},
           windows={(x, z) for x in (-8, -7, -6, -4, 3, 4, 6, 7) for z in (40, 48)}
           | {(x, z) for x in (-9, 8) for z in (42, 43, 45, 46)},
           studs={(x, z) for x in (-5, -3, 2, 5) for z in (40, 48)})

    # 西侧文案厅从南面和东面进入。保留两条门到桌前的通道。
    f.open_bay("office", (-28, 35, 38, -12, 39, 55), "body", "detail", "structure")
    f.rebuild("office", "furniture")
    f.room(-27, -14, 39, 53, 35, 4, "whitewash",
           doors={(-21, 39), (-20, 39), (-14, 45), (-14, 46)},
           windows={(x, z) for x in (-25, -24, -23, -18, -17, -16) for z in (39, 53)}
           | {(x, z) for x in (-27, -14) for z in (41, 42, 43, 49, 50, 51)},
           studs={(-22, 39), (-19, 39), (-27, 44), (-27, 48), (-14, 44), (-14, 47)})
    f.shelf(-18, 35, 52, 5, 3, "pine", 2)
    f.desk(-22, 35, 48, 4, "pine")
    f.put(-20, 35, 49, "pine", "chair", 2)
    f.put(-25, 35, 44, "cedar", "bench", 1)

    # 临崖木桥在两处接进台地，东边的栏片只从第二个平台开始。
    f.rebuild("upper_bridge", "detail")
    for z in range(54, 70):
        f.put(-4, 42, z, "cedar", "rail", 1)
        if z >= 61:
            f.put(1, 42, z, "cedar", "rail", 1)
    f.rebuild("upper_ground_gallery", "detail")
    for z in range(70, 116):
        if z in (70, 78, 86, 94, 102, 110, 115):
            continue
        f.put(30, 42, z, "pine", "rail", 1)
        if z > 78:
            f.put(26, 42, z, "pine", "rail", 1)

    # 下殿西后角骑在膳房屋面上。保留两座建筑相交的位置，换掉其余墙段。
    f.floor("main_hall", -17, 90, 17, 104, 45, "stone")
    f.floor("main_hall", -13, 104, 17, 114, 45, "stone")
    f.open_bay("main_hall", (-19, 45, 89, 19, 48, 104), "body", "detail", "structure")
    f.open_bay("main_hall", (-13, 45, 104, 19, 48, 115), "body", "detail", "structure")
    f.open_bay("main_hall", (-19, 49, 89, 19, 52, 115), "body", "detail", "structure")
    f.seven_bays(45, 90, "whitewash", archive_door=103,
                 shared={(-18, z) for z in range(104, 114)} | {(x, 113) for x in range(-17, -13)})
    # 两侧腰窗嵌进坡瓦，前后两面重排横披窗。
    f.open_bay("main_hall", (-12, 53, 92, 12, 57, 112), "body", "detail")
    f.room(-13, 12, 93, 110, 53, 4, "whitewash", doors=(), window="casement",
           shared={(x, z) for x in (-13, 12) for z in range(93, 111)},
           windows={(x, z) for x in range(-12, 12) for z in (93, 110)},
           studs={(x, z) for x in (-8, -3, 2, 7) for z in (93, 110)})
    f.rebuild("main_hall", "furniture")
    f.desk(-3, 45, 109, 6, "pine")
    f.put(0, 45, 110, "pine", "chair", 2)
    for z in (97, 102):
        f.desk(-12, 45, z, 4, "pine")
        f.desk(8, 45, z, 4, "pine")
        for x in (-11, 10):
            f.put(x, 45, z+1, "cedar", "bench")

    # 藏档廊比下层门高四格，从东山墙转两次到后阁。
    f.rebuild("archive", "detail", "furniture")
    for z in range(94, 113):
        f.put(12, 49, z, "pine", "rail", 1)
    f.shelf(16, 49, 112, 4, 3, "pine", 2)
    f.rebuild("upper_gallery", "detail")
    for x in range(18, 24):
        f.put(x, 49, 102, "pine", "rail")
    for x in (18, 19):
        f.put(x, 49, 105, "pine", "rail")
    for z in range(103, 118):
        if z in (107, 115):
            continue
        f.put(23, 49, z, "pine", "rail", 1)
        if z >= 106:
            f.put(20, 49, z, "pine", "rail", 1)
    f.rebuild("upper_balcony", "detail")
    for y, start in ((49, 24), (56, 17)):
        for x in range(start, 41):
            f.put(x, y, 118, "pine", "rail")
        for z in (119, 120, 121):
            f.put(40, y, z, "pine", "rail", 1)

    # 后阁东西宽、南北浅，内侧两铺和上层望山书案都避开东侧梯井。
    f.rebuild("residence", "furniture")
    for y in (42, 49):
        f.open_bay("residence", (17, y, 121, 39, y+6, 139), "body", "detail", "structure")
        f.room(18, 37, 122, 137, y, 6, "whitewash", clear=4, window="casement",
               doors={(x, 122) for x in range(26, 30)},
               windows={(x, z) for x in range(19, 37) for z in (122, 137)}
               | {(x, z) for x in (18, 37) for z in range(123, 137)},
               studs={(x, z) for x in (22, 25, 30, 33) for z in (122, 137)}
               | {(x, z) for x in (18, 37) for z in (127, 132)})
    f.open_bay("residence", (19, 56, 130, 31, 60, 137), "body", "detail")
    f.room(20, 29, 131, 136, 56, 4, "whitewash",
           doors={(24, 131), (25, 131)},
           windows={(x, z) for x in (21, 22, 27, 28) for z in (131, 136)}
           | {(x, z) for x in (20, 29) for z in (133, 134)}, studs={(23, 131), (26, 131)})
    f.desk(22, 42, 134, 3, "pine")
    f.put(23, 42, 135, "pine", "chair", 2)
    for x in (20, 25):
        f.couch(x, 49, 135, "felt", 2)
        f.put(x+1, 49, 135, "pine", "cabinet", 2)
    f.desk(22, 49, 126, 3, "pine")
    f.put(23, 49, 127, "pine", "chair", 2)
    f.desk(23, 56, 134, 4, "pine")
    f.put(25, 56, 135, "pine", "chair", 2)

    f.open_bay("kitchen", (-29, 42, 105, -22, 45, 125), "body", "detail", "structure")
    f.open_bay("kitchen", (-22, 42, 116, -14, 45, 125), "body", "detail", "structure")
    f.rebuild("kitchen", "furniture")
    f.room(-28, -16, 106, 123, 42, 3, "whitewash", clear=3,
           shared={(-16, z) for z in range(106, 116)} | {(x, 106) for x in range(-22, -16)},
           doors={(-28, 112), (-28, 113)},
           windows={(x, z) for x in (-28, -16) for z in (108, 109, 110, 118, 119, 120)}
           | {(x, z) for x in (-26, -25, -23, -22, -19, -18) for z in (106, 123)},
           studs={(-28, 111), (-28, 114), (-16, 113), (-16, 116)})
    for z in (117, 120):
        f.put(-25, 42, z, "stove", "stove", 3)
        f.put(-25, 42, z+1, "logs", "logs")
    f.desk(-26, 42, 109, 3, "pine")
