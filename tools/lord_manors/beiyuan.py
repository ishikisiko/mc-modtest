"""朔仓府。两道内隔墙给各进的门楼让位，卷柜靠厅背，后寝留出两条更衣通道。"""


def covered_walk(f, owner, wall, inward, start, stop, columns, steps, windows=()):
    """外面挡风，里侧开敞。两条木铺板夹在石边之间，檐下的一排柱与墙内的立枋相对。"""
    f.rebuild(owner, "body", "detail", "floor", "roof")
    left = min(wall+inward, wall+2*inward)
    f.floor(owner, left, start, left+2, stop, 1, "wood_light")
    post = wall+3*inward
    turn = 1 if inward == 1 else 3
    for z in range(start, stop):
        if z in columns:
            f.column(post, z, 1, 4, "pine")
        else:
            f.put(post, 4, z, "pine", "beam", 1)
        panel = "stud" if z in columns else "infill"
        f.put(wall, 1, z, "whitewash", panel, turn)
        for y in (2, 3):
            f.put(wall, y, z, "whitewash", "casement" if z in windows else panel, turn)
        f.put(wall, 4, z, "whitewash", "header", turn)
    for z in steps:
        f.doorstep(post+inward, 0, z, "dressed", 3 if inward == 1 else 1)
    ridge = wall+2*inward
    snow = {(ridge+dx, z) for dx in (-2, -1, 1, 2) for z in range(start+1, stop-1)}
    f.gable(ridge, start, stop-start, 6, 3, 3, "winter_tile", turn=1, wood="pine", snow=snow)


def draw(f):
    f.rebuild("outer_wall", "roof")
    f.rebuild("threshold_wall", "roof")
    f.rebuild("inner_wall", "roof")
    for z in (*range(66), *range(71, 91)):
        f.put(-27, 4, z, "winter_tile", "snow_cap", 1)
        f.put(-26, 4, z, "winter_tile", "snow_cap", 3)
    for z in range(91):
        f.put(26, 4, z, "winter_tile", "snow_cap", 1)
        f.put(27, 4, z, "winter_tile", "snow_cap", 3)
    for x in range(-25, 26):
        f.put(x, 4, 89, "winter_tile", "snow_cap", 2)
        f.put(x, 4, 90, "winter_tile", "snow_cap")
    for x in (*range(-25, -12), *range(12, 26)):
        f.put(x, 4, 0, "winter_tile", "snow_cap", 2)
    for x in (*range(-25, -14), *range(14, 25)):
        f.put(x, 4, 1, "winter_tile", "snow_cap")
    for x in (*range(-25, -9), *range(10, 25)):
        f.put(x, 3, 28, "winter_tile", "snow_cap", 2)
        f.put(x, 3, 29, "winter_tile", "snow_cap")
    for x in range(-25, -15):
        f.put(x, 3, 63, "winter_tile", "snow_cap", 2)
        f.put(x, 3, 64, "winter_tile", "snow_cap")
    for x in (15, 16, 24):
        f.put(x, 3, 65, "winter_tile", "snow_cap", 2)
        f.put(x, 3, 66, "winter_tile", "snow_cap")

    # 暖廊的踏步正对横院路。后两道廊沿殿台留出狭巷，在前后两个柱间各开一处台阶。
    covered_walk(f, "warm_w", -16, 1, 33, 43, (33, 37, 41), (34, 35, 36, 38, 39, 40))
    covered_walk(f, "warm_e", 15, -1, 33, 43, (33, 37, 41), (34, 35, 36, 38, 39, 40))
    covered_walk(f, "service_w", -24, 1, 48, 63, (48, 52, 56, 60, 62), (49, 50, 57, 58),
                 windows=(50, 51, 58, 59))
    covered_walk(f, "private_e", 23, -1, 48, 62, (48, 52, 56, 61), (49, 50, 58, 59),
                 windows=(50, 59))

    # 卫房靠外侧安榻，值守案与进门方向错开。
    f.rebuild("guard_w", "floor", "furniture", "body", "detail")
    f.floor("guard_w", -25, 1, -14, 8, 1, "wood_light")
    f.room(-25, -15, 1, 7, 1, 4, "whitewash", shared={(x, 1) for x in range(-25, -14)},
           doors={(-21, 7), (-20, 7)}, windows={(-23, 7), (-17, 7), (-15, 4)},
           studs={(-22, 7), (-19, 7), (-25, 4), (-15, 3)})
    f.couch(-23, 1, 6, "felt", 2)
    f.desk(-21, 1, 4, 3, "pine")
    f.put(-20, 1, 5, "pine", "chair", 2)
    f.rebuild("guard_e", "floor", "furniture", "body", "detail")
    f.floor("guard_e", 14, 1, 25, 8, 1, "wood_light")
    f.room(14, 24, 1, 7, 1, 4, "whitewash", shared={(x, 1) for x in range(14, 25)},
           doors={(19, 7), (20, 7)}, windows={(22, 7), (16, 7), (14, 4)},
           studs={(21, 7), (18, 7), (24, 4), (14, 3)})
    f.couch(22, 1, 6, "felt", 2)
    f.desk(18, 1, 4, 3, "pine")
    f.put(19, 1, 5, "pine", "chair", 2)
    for x in (-21, -20, 19, 20):
        f.doorstep(x, 0, 9, "dressed", 0)

    # 两侧分署的案头朝向院心。记录院卷柜在背墙，属官院的柜子靠东墙。
    f.rebuild("records", "base", "floor", "furniture", "body", "detail")
    f.floor("records", -26, 11, -16, 26, 1, "stone")
    f.floor("records", -25, 12, -17, 25, 1, "wood_light")
    f.room(-25, -18, 12, 24, 1, 4, "whitewash",
           doors={(-18, z) for z in (17, 18, 19)}, windows={(-18, z) for z in (14, 15, 21, 22)},
           studs={(-18, 16), (-18, 20), (-21, 12), (-21, 24)})
    f.shelf(-20, 1, 23, 4, 3, "pine", 2)
    f.desk(-20, 1, 19, 3, "pine", 3)
    f.put(-21, 1, 18, "pine", "chair", 3)
    f.put(-22, 1, 14, "cedar", "bench")
    f.rebuild("officers", "base", "floor", "furniture", "body", "detail")
    f.floor("officers", 16, 11, 26, 26, 1, "stone")
    f.floor("officers", 17, 12, 25, 25, 1, "wood_light")
    f.room(17, 24, 12, 24, 1, 4, "whitewash",
           doors={(17, z) for z in (17, 18, 19)}, windows={(17, z) for z in (14, 15, 21, 22)},
           studs={(17, 16), (17, 20), (20, 12), (20, 24)})
    for z in (13, 16, 20, 23):
        f.column(-17, z, 1, 4, "pine")
        f.column(16, z, 1, 4, "pine")
    for z in range(16, 21):
        f.doorstep(-16, 0, z, "dressed", 3)
        f.doorstep(15, 0, z, "dressed", 1)
    f.shelf(23, 1, 19, 4, 3, "pine", 1)
    f.desk(19, 1, 17, 3, "pine", 1)
    f.put(20, 1, 18, "pine", "chair", 1)
    f.put(22, 1, 14, "pine", "cabinet")

    # 两间议事房沿长轴对坐。主厅左右各两案，正中保留觐见通道。
    for owner, left, centre, front in (("council_w", -25, -22, -19), ("council_e", 18, 21, 18)):
        f.rebuild(owner, "floor", "furniture", "body", "detail")
        f.floor(owner, left, 35, left+7, 46, 1, "wood_light")
        f.room(left, left+6, 35, 45, 1, 4, "whitewash", doors={(front, z) for z in (39, 40, 41)},
               windows={(front, z) for z in (37, 43)}, studs={(front, 38), (front, 42), (centre, 35), (centre, 45)})
        f.shelf(centre+1, 1, 44, 3, 3, "pine", 2)
        f.desk(centre-1, 1, 40, 3, "pine")
        for x in (centre-1, centre+1):
            f.put(x, 1, 39, "pine", "chair")
            f.put(x, 1, 41, "pine", "chair", 2)
    f.rebuild("main_hall", "floor", "furniture")
    f.floor("main_hall", -15, 47, 15, 61, 3, "wood_light")
    f.floor("main_hall", -5, 56, 5, 60, 4, "stone_dark")
    for x in range(-3, 3):
        f.put(x, 3, 55, "dressed", "stair", 2)
    f.desk(-3, 4, 57, 6, "pine")
    for x in (-1, 0):
        f.put(x, 4, 58, "pine", "chair", 2)
    for x in (-10, 7):
        for z in (50, 53):
            f.desk(x, 3, z, 3, "pine")
            f.put(x+1, 3, z+1, "pine", "chair", 2)

    f.rebuild("kitchen", "floor", "furniture", "body", "detail")
    f.floor("kitchen", -25, 68, -17, 85, 1, "wood_light")
    f.room(-25, -18, 68, 84, 1, 4, "whitewash", doors={(-18, z) for z in (75, 76, 77)},
           windows={(x, z) for x in (-25, -18) for z in (71, 72, 80, 81)},
           studs={(x, z) for x in (-25, -18) for z in (70, 74, 78, 82)})
    for z in (71, 74):
        f.put(-24, 1, z, "stove", "stove", 3)
        f.put(-24, 1, z+1, "logs", "logs")
    f.desk(-22, 1, 76, 3, "pine")
    for z in (79, 80, 82, 83):
        f.put(-24, 1, z, "pine", "cabinet", 3)

    f.rebuild("private_study", "floor", "furniture", "body", "detail")
    f.floor("private_study", 18, 73, 25, 85, 1, "wood_light")
    f.room(18, 24, 73, 84, 1, 4, "whitewash", doors={(18, 78), (18, 79)},
           windows={(18, z) for z in (75, 76, 81, 82)}, studs={(18, 77), (18, 80), (21, 73)})
    f.shelf(23, 1, 83, 4, 3, "pine", 2)
    f.desk(20, 1, 78, 3, "pine")
    f.put(21, 1, 79, "pine", "chair", 2)
    f.rebuild("residence", "floor", "furniture")
    f.floor("residence", -14, 78, 14, 88, 1, "wood_light")
    f.desk(-2, 1, 83, 4, "pine")
    f.put(-1, 1, 84, "cedar", "bench")
    f.shelf(-3, 1, 86, 3, 3, "pine", 2)
    for x in (-10, 9):
        f.couch(x, 1, 85, "felt", 2)
        f.put(x-1, 1, 85, "pine", "cabinet", 2)
    for x in (-6, 5):
        for z in range(82, 86):
            f.put(x, 1, z, "pine", "panel", 1)
            f.put(x, 2, z, "pine", "lattice", 1)
