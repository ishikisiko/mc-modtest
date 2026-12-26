"""镇谷重楼府。两列朱墙长屋以楼梯间、横廊和登楼口为分界，院内保留玉阙、剑庭和原来的铜饰。"""
from tools.architecture_kit import ring
from tools.architecture_kit.catalogue import SASH


def east_and_west(f):
    f.rebuild("window_frame", "detail")
    f.rebuild("outer_frame", "detail")
    f.rebuild("office", "body", "detail", "furniture")
    f.rebuild("residence", "body", "detail", "furniture")
    # 木架嵌在朱墙里面。柱间长窗逐层对齐，转角处不用半扇窗。
    for left, right, street, court, centre in ((-35, -27, -35, -27, -31), (26, 34, 34, 26, 30)):
        posts = {(street, z) for z in (15, 21, 27, 33, 39, 45, 51, 57, 63)}
        for x, z in sorted(posts):
            f.solid("office", (x, 26, z, x+1, 40, z+1), "frame", "structure")
        front = (left, right, 15, 63)
        for y in (26, 34):
            # 西边楼梯在末两间，二楼门朝着上来的平台，不朝梯井。
            last = 61 if court < 0 and y == 34 else 58
            doors = {(court, z) for z in (24, 25, 36, 37, 47, 48, last, last+1)}
            doors.update({(centre, 63), (centre+1, 63)})
            windows = {(street, z) for z in (18, 24, 30, 36, 42, 48, 54, 60)}
            windows.update((court, z) for z in (18, 30, 42, 55))
            windows.add((centre, 15))
            f.window_band("office", front, y, 33 if y == 26 else 40, y+2, windows, doors, y+4,
                          retained=posts, stone="pine", lights=SASH)
        f.open_bay("office", (street, 33, 15, street+1, 34, 64), "floor")
        for x, z, _, _ in ring(*front):
            if (x, z) in posts:
                continue
            if x == street:
                f.put(x, 33, z, "pine", "frieze", 1)
            else:
                f.solid("office", (x, 33, z, x+1, 34, z+1), "frame", "structure")

        # 后寝多一层。中层南端连着文案厅，顶层北端留空通向望谷楼。
        back = (left, right, 64, 107)
        posts = {(street, z) for z in (64, 70, 76, 82, 88, 94, 100, 107)}
        for x, z in sorted(posts):
            f.solid("residence", (x, 26, z, x+1, 48, z+1), "frame", "structure")
        for y in (26, 34, 42):
            doors = {(court, z) for z in (71, 72, 87, 88, 102, 103)}
            if y < 42:
                doors.update({(centre, 64), (centre+1, 64)})
            windows = {(street, z) for z in (67, 73, 79, 85, 91, 97, 104)}
            if y == 42:
                windows.add((centre, 64))
            else:
                windows.update((court, z) for z in (67, 79, 85, 92, 98))
            if centre > 0:
                windows.add((centre, 107))
            f.window_band("residence", back, y, 48 if y == 42 else y+7, y+2, windows, doors, y+4,
                          retained=posts, stone="pine", lights=SASH)
        for y in (33, 41):
            f.open_bay("residence", (street, y, 64, street+1, y+1, 108), "floor")
            for x, z, _, _ in ring(*back):
                if (x, z) in posts:
                    continue
                if x == street:
                    f.put(x, y, z, "pine", "frieze", 1)
                else:
                    f.solid("residence", (x, y, z, x+1, y+1, z+1), "frame", "structure")

    # 案子不堵门。临街归档、临廊接待，西北房的内梯落地处不设榻。
    for x in (-33, 28):
        for z in (21, 34, 45):
            f.desk(x, 26, z, 4, "pine")
            f.put(x+1, 26, z+1, "pine", "chair", 2)
        f.shelf(x+4, 34, 32, 4, 3, "pine", 2)
        f.desk(x, 34, 28, 4, "pine")
        f.put(x+1, 34, 29, "pine", "chair", 2)
        for z in (79, 86):
            f.couch(x, 34, z, "felt", 2)
            f.put(x+1, 34, z, "pine", "cabinet", 2)
        f.desk(x, 42, 83, 4, "pine")
        f.put(x+1, 42, 84, "pine", "chair", 2)
        f.shelf(x+4, 26, 105, 5, 3, "pine", 2)


def passages(f):
    # 原屋顶和夹层位置不变。府门上层的横桥要与外廊齐平，三层另有一条跨庭长廊。
    f.rebuild("high_gallery", "detail")
    for x in (-24, 23):
        for z in range(15, 63):
            if z not in (16, 17, 23, 24, 30, 31, 37, 38, 42, 43, 44, 45, 46, 47, 51, 52, 58, 59):
                f.put(x, 34, z, "pine", "rail", 1)
        for z in range(68, 108):
            if z in (68, 72, 73, 79, 80, 86, 87, 93, 94, 104) or (x < 0 and 99 <= z <= 103):
                continue
            f.put(x, 42, z, "pine", "rail", 1)
    for left, right in ((-23, -16), (15, 22)):
        for x in range(left, right+1):
            f.put(x, 34, 42, "pine", "rail")
            f.put(x, 34, 46, "pine", "rail")
    for x in range(-23, 23):
        f.put(x, 42, 64, "pine", "rail")
        f.put(x, 42, 67, "pine", "rail")
    for x in (-23, -22):
        f.put(x, 42, 99, "pine", "rail")
        f.put(x, 42, 103, "pine", "rail")

    # 双阙背后的窗带与两侧廊桥错开，避开正面的玉柱、题额和两面长篆。
    f.open_bay("inner_gate", (-15, 37, 47, 15, 41, 64), "body", "detail")
    for left, right, centre in ((-14, -7, -11), (6, 13, 10)):
        f.window_band("inner_gate", (left, right, 47, 62), 37, 41, 38,
                      {(x, z) for x in (left, right) for z in (49, 54, 59)} | {(centre, 62)},
                      retained={(x, 47) for x in range(left+1, right)}, stone="pine", lights=SASH)


def twin_towers(f):
    """两面玉阙。柱身分三次收分，外沿压通长铜条，剑纹落在中间两格。"""
    f.open_bay("inner_gate", (-15, 28, 37, 15, 57, 41), "body", materials=("gate_jade",))
    f.open_bay("inner_gate", (-15, 28, 37, 15, 56, 38), "detail", materials=("bronze", "sigil"))
    for centre in (-12, 12):
        for base, top, radius in ((28, 33, 2.375), (33, 41, 2.125), (41, 50, 2), (50, 56, 1.875)):
            f.bearing("inner_gate", (centre-radius, base, 37.5, centre+radius, top, 41), "gate_jade", "body")
            for x in (centre-radius, centre+radius-.1875):
                f.bearing("inner_gate", (x, base, 37.375, x+.1875, top, 37.5), "bronze", "detail")
        f.bearing("inner_gate", (centre-1, 34, 37.375, centre+1, 50, 37.5), "sigil", "detail")


def jade_portico(f):
    # 檐下保留原铜斗与足座。玉柱用整块素玉续长，靠近柱头和柱脚的卷纹各占两格。
    f.open_bay("main_hall", (-22, 34, 80, 22, 44, 82), "structure", materials=("jade_column",))
    for x in (-22, -16, -10, -5, 4, 9, 15, 21):
        f.solid("main_hall", (x, 35, 80, x+1, 37, 81), "jade_column", "structure")
        f.solid("main_hall", (x, 37, 80, x+1, 40, 81), "gate_jade", "structure")
        f.solid("main_hall", (x, 40, 80, x+1, 42, 81), "jade_column", "structure")


def jade_court(f):
    # 庭心留一块完整的「镇谷」玉牌，四周由素玉和一圈铜线嵌入，面层仍与廊下齐平。
    f.open_bay("sword_court", (-8, 33, 68, 8, 34, 80), "detail", materials=("court_jade",))
    f.solid("sword_court", (-8, 33, 68, 8, 34, 80), "gate_jade", "floor")
    f.bearing("sword_court", (-4, 33.875, 70, 4, 34, 78), "court_jade", "detail")
    for z in (69, 78.8125):
        f.bearing("sword_court", (-7, 33.875, z, 7, 34, z+.1875), "bronze", "detail")
    for x in (-7, 6.8125):
        f.bearing("sword_court", (x, 33.875, 69.1875, x+.1875, 34, 78.8125), "bronze", "detail")

    # 后院井口与夹层不动。前两根柱穿过正殿后檐，穿檐处内收，保留原有瓦面和收口。
    f.rebuild("sword_court", "structure")
    for x, z, crossing in ((13, 109, (46, 48)), (26, 109, (45, 46)), (13, 122, None), (26, 122, None)):
        f.solid("sword_court", (x, 34, z, x+1, 35, z+1), "jade_dark", "structure")
        f.solid("sword_court", (x, 35, z, x+1, 37, z+1), "jade_column", "structure")
        f.solid("sword_court", (x, 37, z, x+1, 42, z+1), "gate_jade", "structure")
        f.solid("sword_court", (x, 42, z, x+1, 44, z+1), "jade_column", "structure")
        if crossing:
            low, top = crossing
            f.solid("sword_court", (x, 44, z, x+1, low, z+1), "gate_jade", "structure")
            f.bearing("sword_court", (x+.0625, low, z+.0625, x+.9375, top, z+.9375), "gate_jade")
            f.solid("sword_court", (x, top, z, x+1, 49, z+1), "gate_jade", "structure")
        else:
            f.solid("sword_court", (x, 44, z, x+1, 49, z+1), "gate_jade", "structure")
        f.solid("sword_court", (x, 49, z, x+1, 51, z+1), "jade_column", "structure")
        f.solid("sword_court", (x, 51, z, x+1, 52, z+1), "bronze", "structure")


def halls(f):
    f.rebuild("under_court", "body", "detail", "furniture", "structure")
    # 北面紧贴正殿的实心基座，南面紧贴双阙的两段也不开窗。
    f.window_band("under_court", (-23, 22, 63, 84), 26, 33, 28,
                  {(x, 63) for x in (-21, -4, 3, 20)}
                  | {(x, z) for x in (-23, 22) for z in (66, 77, 82)},
                  {(x, 63) for x in (-18, -17, -16, -15, 14, 15, 16, 17)}
                  | {(x, z) for x in (-23, 22) for z in (71, 72)}, 30, stone="pine", lights=SASH,
                  retained={(x, 84) for x in range(-23, 23)})
    for x in (-16, -8, 7, 15):
        for z in (68, 78):
            f.column(x, z, 26, 32, "pine")
    # 承台从下层柱头铺到仙庭地面底部，不盖住中央嵌玉。
    f.bearing("under_court", (-23, 33, 63, 23, 33.1875, 84), "stone")
    f.desk(-14, 26, 78, 4, "pine")
    f.put(-12, 26, 79, "pine", "chair", 2)
    f.shelf(17, 26, 81, 6, 3, "pine", 2)

    # 正殿的上窗分为两圈。挂匾和正面的雕花在窗线以外，西窗给二层连桥让路。
    for bay in ((-22, 41, 85.625, 22, 45, 88), (-22, 41, 106, 22, 45, 109),
                (-22, 41, 88, -19, 45, 106), (19, 41, 88, 22, 45, 106)):
        f.open_bay("main_hall", bay, "body", "detail")
    for x in (-17, 13):
        f.bearing("main_hall", (x, 41, 85.5625, x+4, 43.5, 86), "palace_wall")
    f.window_band("main_hall", (-21, 20, 86, 107), 41, 45, 42,
                  {(x, z) for x in (-12, -6, 5, 11) for z in (86, 107)} | {(-18, 86), (17, 86)}
                  | {(x, z) for x in (-21, 20) for z in (89, 94)} | {(20, 100), (-21, 104)},
                  {(-21, z) for z in (100, 101, 102)} | {(x, 107) for x in (15, 16, 17, 18)},
                  45, stone="pine", lights=SASH, wall="palace_wall")
    f.open_bay("main_hall", (-16, 46, 88, 16, 49, 105), "body", "detail")
    f.window_band("main_hall", (-15, 14, 89, 103), 46, 49, 46,
                  {(x, z) for x in (-12, -6, 0, 6, 11) for z in (89, 103)}
                  | {(x, z) for x in (-15, 14) for z in (92, 96, 100)},
                  stone="pine", lights=SASH, wall="palace_wall")
    f.rebuild("main_hall", "furniture")
    f.desk(-3, 34, 103, 6, "pine")
    f.put(-1, 34, 104, "pine", "chair", 2)
    for x in (-11, 7):
        for z in (92, 98):
            f.desk(x, 34, z, 4, "pine")
            f.put(x+1, 34, z+1, "pine", "chair", 2)


def rear_courts(f):
    # 剑庭地宫只在东侧开门，玉剑柱、阵印与二层的井口保留。
    f.open_bay("sword_court", (11, 26, 107, 29, 33, 125), "body", "detail")
    f.window_band("sword_court", (12, 27, 108, 123), 26, 33, 28,
                  {(x, 123) for x in (15, 20, 24)} | {(24, 108)}
                  | {(x, z) for x in (12, 27) for z in (111, 120)} | {(12, 116)},
                  {(27, 116), (27, 117)}, 30, stone="pine", lights=SASH)
    # 望谷楼的一层题额按原梁保留，二层墙色随主殿，内梯和露台不动。
    for y, mat in ((34, "wall"), (42, "palace_wall")):
        f.open_bay("lookout", (-36, y+1, 107, -16, y+5, 127), "body", "detail")
        f.window_band("lookout", (-35, -18, 108, 125), y+1, y+5, y+2,
                      {(x, 125) for x in (-32, -26, -20)}
                      | {(-35, 111), (-35, 116), (-35, 122), (-18, 116), (-18, 122)},
                      {(x, 108) for x in (-26, -25, -24, -23)}, y+4,
                      stone="pine", lights=SASH, wall=mat)

    # 望谷楼原来的六根柱子只到铜枋，外檐比柱顶低，柱网上方的坡瓦却高两格。
    # 栌斗紧贴铜枋，托住四边的承檩，在瓦口的搭接条内侧收头。
    for z, turn in ((108, 2), (125, 0)):
        for x in (-35, -26, -18):
            f.put(x, 61, z, "pine", "corbel", turn)
        f.bearing("lookout", (-34.875, 62, z+0.125, -17.125, 63, z+0.875), "frame")
    for x in (-35, -18):
        f.bearing("lookout", (x+0.125, 62, 108.875, x+0.875, 63, 125.125), "frame")


def draw(f):
    f.title = "东荒·镇谷重楼府"
    east_and_west(f)
    passages(f)
    halls(f)
    rear_courts(f)
    twin_towers(f)
    jade_portico(f)
    jade_court(f)
