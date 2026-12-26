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

    f.floor("main_hall", -18, 90, 18, 114, 45, "stone")
    f.open_bay("main_hall", (-19, 45, 89, 19, 48, 115), "body", "detail", "structure")
    f.seven_bays(45, 90, "whitewash", "pine", archive_door=103)
    # 硬山屋顶的两片封火墙在檐下收头，采光窗只开在前后两面。
    f.room(-12, 11, 93, 110, 54, 4, "whitewash", doors=(), window="casement", window_rows=(2,),
           windows={(x, z) for x in range(-11, 11) for z in (93, 110)},
           studs={(x, z) for x in (-8, -3, 2, 7) for z in (93, 110)}
           | {(x, z) for x in (-12, 11) for z in (98, 105)})
    for z in (93, 110):
        f.bearing("main_hall", (-12, 58, z, 12, 58.5, z+1), "frame")
    for x in (-12.5, 11):
        f.bearing("main_hall", (x, 58, 94, x+1.5, 58.5, 110), "frame")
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
        f.gallery_floor(18, 38, 122, 138, y+7)
        f.open_bay("residence", (17, y, 121, 39, y+6, 139), "body", "detail", "structure")
        f.room(18, 37, 122, 137, y, 6, "whitewash", clear=4, window="casement",
               doors={(x, 122) for x in range(26, 30)},
               windows={(x, z) for x in range(19, 37) for z in (122, 137)}
               | {(x, z) for x in (18, 37) for z in range(123, 137)},
               studs={(x, z) for x in (22, 25, 30, 33) for z in (122, 137)}
               | {(x, z) for x in (18, 37) for z in (127, 132)})
    # 观岳阁匾额钉在北面靠西的立柱上。保留这一根的出挑和挂点。
    f.open_bay("residence", (17, 56, 121, 39, 61, 139), "body", "detail")
    f.open_bay("residence", (17, 56, 121, 25, 61, 139), "structure")
    f.open_bay("residence", (27, 56, 121, 39, 61, 139), "structure")
    f.open_bay("residence", (25, 56, 123, 27, 61, 139), "structure")
    for x in (18, 22, 30, 34, 37):
        f.column(x, 122, 56, 60, "pine")
    for x in (18, 22, 26, 30, 34, 37):
        f.column(x, 137, 56, 60, "pine")
    for x in (18, 37):
        f.bearing("residence", (x+0.25, 61, 123, x+0.75, 62, 138), "frame")
        for z in range(123, 137):
            if z in (127, 132):
                f.column(x, z, 56, 60, "pine")
            else:
                f.put(x, 56, z, "pine", "rail", 1)
    f.bearing("residence", (18, 61, 122.25, 38, 61.5, 122.75), "frame")
    f.bearing("residence", (19, 61, 137.25, 37, 61.5, 137.75), "frame")
    f.bearing("residence", (20, 60, 131, 30, 60.3125, 137), "frame")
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

    # 西面沿原来送膳的石路进门。东墙退到上院石台外，檐口只伸到栏杆上方。
    f.rebuild("kitchen", "floor", "body", "detail", "structure", "furniture", "roof")
    f.floor("kitchen", -30, 106, -23, 124, 42, "wood_floor")
    f.room(-30, -24, 106, 123, 42, 6, "whitewash", clear=4,
           doors={(-30, 112), (-30, 113)},
           windows={(-30, z) for z in (108, 109, 110, 116, 117, 118, 120, 121)}
           | {(-24, z) for z in (116, 117, 118, 120, 121)}
           | {(x, z) for x in (-29, -28, -26, -25) for z in (106, 123)},
           studs={(x, z) for x in (-30, -24) for z in (111, 114, 119)}
           | {(-27, 106), (-27, 123)})
    for z in (106, 123):
        f.put(-27, 48, z, "pine", "lattice", 2 if z == 106 else 0)
        for x in (-28, -26):
            f.put(x, 48, z, "whitewash", "infill")
    supports = {(x, z) for x in (-30, -24) for z in range(106, 124)}
    supports.update((x, z) for x in (-28, -26) for z in (106, 123))
    f.gable(-27, 104, 22, 49, 5, 5, "blue_tile", turn=1, wood="pine", supports=supports)
    for z in (117, 120):
        f.put(-25, 42, z, "stove", "stove", 3)
        f.put(-25, 42, z+1, "logs", "logs")
    f.desk(-28, 42, 109, 3, "pine")
