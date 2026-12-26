"""镇潮海阙。拱脚、夹层和两道海廊的高度由各自的接岸标高决定。"""
from tools.architecture_kit import ring


def breakwater(f):
    # 两道拱桥借殿前、殿后的横墙承压。留出中间一整段高券，船从下方穿过。
    f.rebuild("vault", "structure")
    for z in (46, 47, 73, 74):
        for left, right, base, cut in ((-14, 13, 6, "inverted"), (-13, 12, 7, "springer"),
                                       (-12, 11, 8, "springer"), (-11, 10, 9, "springer"),
                                       (-10, 9, 10, "soffit"), (-9, 8, 10, "inverted"),
                                       (-8, 7, 11, "soffit")):
            for x, turn in ((left, 3), (right, 1)):
                f.put(x, base, z, "slate", cut, turn)
                if base+1 < 12:
                    f.solid("vault", (x, base+1, z, x+1, 12, z+1), "stone_dark", "structure")
        for x in range(-7, 7):
            f.put(x, 11, z, "slate", "inverted", 0 if z < 50 else 2)

    # “潮”印只贴在船道两侧。印面取正方形，贴紧墩壁，不把半张字板埋进石墩里。
    f.rebuild("pier_seal", "detail")
    for x in (-14, 13.875):
        f.bearing("pier_seal", (x, 7, 55, x+0.125, 11, 59), "rune", "detail")
    for owner, x, turn in (("west_pier", -25, 1), ("east_pier", 24, 3)):
        for y in (5, 10):
            f.open_bay(owner, (x, y, 46, x+1, y+1, 75), "structure")
            for z in range(46, 75):
                f.put(x, y, z, "slate", "band", turn)

    # 西边只有上层连廊，下层的海堤一直通到转角。东边在两层都要留出入口。
    f.rebuild("ceremony", "detail")
    for x, z, turn, corner in ring(-28, 27, 44, 75, mitred=True):
        if (z == 44 and -8 <= x < 8) or (x == 27 and 62 <= z <= 67):
            continue
        f.put(x, 13, z, "limestone", "end_post" if corner else "balustrade", turn)


def dragon(f):
    # 龙脊仍向东探出。脊身分三段起伏，西端伸进翘尾的第一节，避免两者悬空。
    f.open_bay("dragon_ridge", (-20, 33, 60, 19, 36, 63), "roof", materials=("jade_dark",))
    for left, right, top in ((-20.25, -14, 35.5), (-14, -4, 36), (-4, 19, 35.5)):
        f.bearing("dragon_ridge", (left, 34.25, 60.5, right, top, 62.5), "jade_dark", "roof")
    # 原来两颗眼珠都陷在眉骨里面。贴到两侧外表面，龙角、颔和须仍保留原来的做法。
    f.open_bay("dragon_ridge", (22, 35, 60, 23, 37, 63), "roof", materials=("crystal",))
    for z in (60.125, 62.75):
        f.bearing("dragon_ridge", (22.25, 35.75, z, 22.75, 36.25, z+0.125), "crystal", "roof")


def turn_roof(f, x, z, run_x, run_z, toward):
    """两坡各出三格。转角的七格见方按斜线分给两条脊，角上只铺一层瓦。"""
    elbow = {(x+i, z+j) for i in range(-3, 4) for j in range(-3, 4)}
    cross = {(u, v) for u, v in elbow if (u-x + v-z)*toward >= 0}
    f.gable(run_x.start, z, len(run_x), 25, 3, 3, "winter_tile", openings=elbow-cross)
    f.gable(x, run_z.start, len(run_z), 25, 3, 3, "winter_tile", 1, openings=cross)


def galleries(f):
    # 西廊从内府三层先往北，转向东接到镇潮殿夹层。
    f.rebuild("sky_gallery", "detail", "floor", "structure", "roof")
    turn_roof(f, -38, 54, range(-41, -27), range(41, 58), 1)
    # 夹层梯井的石栏从第 54 列开始，转角加宽一格，把两列进门通路留在石栏前。
    f.floor("sky_gallery", -40, 40, -35, 51, 20, "paving")
    f.floor("sky_gallery", -40, 51, -23, 57, 20, "paving")
    for x, z, foot in ((-40, 42, 8), (-36, 42, 8), (-40, 49, 8), (-36, 49, 7),
                       (-29, 51, 1), (-29, 56, 1)):
        f.solid("sky_gallery", (x, foot, z, x+1, 19, z+1), "stone_dark", "structure")
        f.column(x, z, 20, 23, "greenwood")
    for z in (42, 49):
        f.bearing("sky_gallery", (-39, 23.3125, z+0.3125, -36, 23.6875, z+0.6875), "frame")
    f.bearing("sky_gallery", (-28.6875, 23.3125, 52, -28.3125, 23.6875, 56), "frame")
    for z in range(40, 51):
        if z not in (42, 49):
            f.put(-40, 20, z, "limestone", "balustrade", 1)
            f.put(-36, 20, z, "limestone", "balustrade", 3)
    for z in range(51, 56):
        f.put(-40, 20, z, "limestone", "balustrade", 1)
    f.put(-40, 20, 56, "limestone", "end_post", 1)
    f.put(-36, 20, 51, "limestone", "end_post", 1)
    for x in range(-39, -23):
        if x != -29:
            f.put(x, 20, 56, "limestone", "balustrade")
            if x > -36:
                f.put(x, 20, 51, "limestone", "balustrade", 2)

    # 东双廊往望海阁拐。下层在殿台外另落五个石墩，上层与阁门齐平。
    f.rebuild("east_gallery", "detail", "floor", "structure", "roof")
    turn_roof(f, 41, 65, range(27, 45), range(62, 69), -1)
    f.floor("east_gallery", 28, 62, 44, 68, 13, "paving")
    f.floor("east_gallery", 23, 62, 44, 68, 20, "paving")
    posts = {(28, 62), (28, 67), (37, 62), (37, 67), (43, 68)}
    for x, z in sorted(posts):
        f.solid("east_gallery", (x, 1, z, x+1, 12, z+1), "stone_dark", "structure")
        f.column(x, z, 13, 18, "greenwood")
        f.column(x, z, 20, 23, "greenwood")
    for x in (28, 37):
        f.bearing("east_gallery", (x+0.3125, 23.3125, 63, x+0.6875, 23.6875, 67), "frame")
    for y in (13, 20):
        f.floor("east_gallery", 39, 68, 44, 69, y, "paving")
        for x in range(24, 43):
            if (x, 62) not in posts:
                f.put(x, y, 62, "limestone", "balustrade", 2)
            if x < 38 and (x, 67) not in posts:
                f.put(x, y, 67, "limestone", "balustrade")
        f.put(43, y, 62, "limestone", "end_post", 3)
        f.put(38, y, 67, "limestone", "end_post", 3)
        for z in range(63, 68):
            f.put(43, y, z, "limestone", "balustrade", 3)


def draw(f):
    breakwater(f)
    galleries(f)
    dragon(f)
    windows = dict(stone="limestone", lights=("sill", "pane", "fanlight"))

    # 门楼三道券门沿用门前七根海青柱。两厢从内院进，坐在案后可看见来人。
    f.open_bay("gate", (-16, 8, 0, 16, 14, 13), "body")
    f.window_band("gate", (-15, 14, 1, 11), 8, 14, 10,
                  {(x, z) for x in (-15, 14) for z in (4, 8)},
                  {(x, z) for x in (-11, -10, -9, -8, -2, -1, 0, 1, 7, 8, 9, 10) for z in (1, 11)},
                  12, **windows)
    f.open_bay("office", (-32, 8, 15, 32, 13, 30), "body", "detail")
    f.rebuild("office", "furniture")
    for left, right, entrance, centre in ((-31, -19, -19, -25), (18, 30, 18, 24)):
        f.window_band("office", (left, right, 16, 28), 8, 13, 9,
                      {(x, z) for x in (centre-3, centre+3) for z in (16, 28)}
                      | {(x, z) for x in (left, right) for z in (19, 25)},
                      {(entrance, z) for z in (21, 22, 23)}, 12, **windows)
        f.desk(centre-2, 8, 23, 4, "greenwood")
        f.put(centre, 8, 24, "greenwood", "chair", 2)
        f.shelf(centre+2, 8, 27, 5, 3, "greenwood", 2)

    # 后寝楼梯靠西，三层出口与西廊相接。中层给两张榻留足侧身走道。
    f.open_bay("residence", (-59, 8, 13, -34, 25, 41), "body", "detail")
    f.rebuild("residence", "furniture")
    for y in (13, 19):
        for x, z, _, _ in ring(-58, -36, 14, 39):
            f.solid("residence", (x, y, z, x+1, y+1, z+1), "frame", "structure")
    for y, doors in ((8, {(-48, 14), (-47, 14), (-46, 14), (-45, 14)}),
                     (14, set()), (20, {(-39, 39), (-38, 39), (-37, 39)})):
        openings = {(x, z) for x in (-55, -50, -44, -39) for z in (14, 39)}
        openings.update((x, z) for x in (-58, -36) for z in (18, 25, 31, 36))
        f.window_band("residence", (-58, -36, 14, 39), y, y+5, y+1,
                      openings-doors, doors, y+4, **windows)
    f.desk(-45, 8, 29, 5, "greenwood")
    f.put(-43, 8, 30, "greenwood", "chair", 2)
    for x in (-44, -39):
        f.couch(x, 14, 36, "felt", 2)
        f.put(x-1, 14, 36, "greenwood", "cabinet", 2)
    f.desk(-44, 20, 32, 4, "greenwood")
    f.put(-42, 20, 33, "greenwood", "chair", 2)
    f.shelf(-44, 20, 37, 6, 3, "greenwood", 2)

    # 镇潮殿正堂与两侧通廊高度不同。二层西门比东门偏南十格。
    f.open_bay("hall_stair_guard", (-23, 20, 54, -22, 22, 66), "detail")
    f.open_bay("main_hall", (-24, 20, 50, 24, 23, 74), "body", "detail")
    f.window_band("main_hall", (-23, 22, 51, 72), 20, 23, 20,
                  {(x, z) for x in (-19, -14, -8, 7, 13, 18) for z in (51, 72)}
                  | {(x, z) for x in (-23, 22) for z in (59, 69)} | {(22, 54), (-23, 64)},
                  {(-23, z) for z in (52, 53)} | {(22, z) for z in (63, 64, 65, 66)}, 23, **windows)
    f.open_bay("main_hall", (-17, 25, 53, 17, 28, 70), "body", "detail")
    f.window_band("main_hall", (-16, 15, 54, 68), 25, 28, 25,
                  {(x, z) for x in (-12, -6, 5, 11) for z in (54, 68)}
                  | {(x, z) for x in (-16, 15) for z in (58, 64)}, **windows)
    f.rebuild("main_hall", "furniture")
    f.desk(-3, 13, 68, 6, "greenwood")
    f.put(-1, 13, 69, "greenwood", "chair", 2)
    for x in (-12, 8):
        for z in (56, 62):
            f.desk(x, 13, z, 4, "greenwood")
            f.put(x+2, 13, z+1, "greenwood", "chair", 2)

    # 望海阁西南角两层开门，通向观潮台的折梯保持原位。
    f.open_bay("lookout", (31, 13, 68, 53, 26, 90), "body", "detail")
    f.rebuild("lookout", "furniture")
    for x, z, _, _ in ring(32, 51, 69, 88):
        f.solid("lookout", (x, 19, z, x+1, 20, z+1), "frame", "structure")
    for y in (13, 20):
        f.window_band("lookout", (32, 51, 69, 88), y, y+6, y+2,
                      {(35, 69), (48, 69), (35, 88), (41, 88), (48, 88)}
                      | {(x, z) for x in (32, 51) for z in (73, 79, 84)},
                      {(x, 69) for x in (39, 40, 41, 42)}, y+4, **windows)
    f.desk(36, 13, 84, 4, "greenwood")
    f.put(37, 13, 85, "greenwood", "chair", 2)
    f.shelf(39, 20, 85, 6, 3, "greenwood", 2)
