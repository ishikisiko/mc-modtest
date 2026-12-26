"""镇烬玄府。门楼和巨印各画一道回锋的弧线，两侧用同样的斜肩石相向砌筑。"""
from tools.architecture_kit import ring
from tools.architecture_kit.catalogue import SASH


def mirrored(side, left, right):
    return (left, right) if side > 0 else (-right, -left)


def crescent(f, owner, front, base, courses, *, gilded=()):
    """各皮按内外两道墨线砌。相邻两皮共用交界线，直段不用斜石。"""
    for y, (row, next_row) in enumerate(zip(courses, courses[1:]), base):
        inside, outside, depth = row
        inner, outer = next_row[:2]
        rise, run = inner-inside, outer-outside
        if abs(rise) > 2 or abs(run) > 2 or max(inside, inner) > min(outside, outer):
            raise ValueError(("弧线在两皮之间断开", owner, y))
        for side in (-1, 1):
            def edge(x, cut, turn, *, gilt=False):
                pos = mirrored(side, x, x+1)[0]
                for z in range(front, front+depth):
                    material = "brass" if gilt and z == front else "inkstone"
                    f.put(pos, y, z, material, cut, turn)

            def core(x0, x1, z0, z1, stone="jade_dark"):
                if x0 < x1:
                    left, right = mirrored(side, x0, x1)
                    f.solid(owner, (left, y, z0, right, y+1, z1), stone)

            inward, outward = (2, 0) if side == 1 else (0, 2)
            if abs(rise) == 1:
                edge(min(inside, inner), "rake" if rise > 0 else "under_rake", inward, gilt=y in gilded)
            elif rise == 2:
                edge(inside, "rake_low", inward)
                edge(inside+1, "rake_high", inward)
            elif rise == -2:
                edge(inner, "under_high", inward)
                edge(inner+1, "under_low", inward)
            if abs(run) == 1:
                edge(min(outside, outer), "under_rake" if run > 0 else "rake", outward)
            elif run == 2:
                edge(outside, "under_low", outward)
                edge(outside+1, "under_high", outward)
            elif run == -2:
                edge(outer, "rake_high", outward)
                edge(outer+1, "rake_low", outward)

            a, b = max(inside, inner), min(outside, outer)
            if y in gilded:
                if a >= b or abs(rise) > 1:
                    raise ValueError(("内圈无法续接铜线", y))
                if rise:
                    x = mirrored(side, a, a+1)[0]
                    f.put(x, y, front, "inkstone", "rake_inlay" if rise > 0 else "under_inlay", inward)
                else:
                    core(a, a+1, front, front+1, "bronze")
                core(a, a+1, front+1, front+depth)
                a += 1
            core(a, b, front, front+depth)


def seal(f):
    # 额印、眼窝、面甲与门额留在原位。内缘的铜片直接嵌在墨玉上。
    for lo, hi in ((-25, -9), (9, 25)):
        f.open_bay("great_seal", (lo, 80, 104, hi, 104, 109.25), "body")
    crescent(f, "great_seal", 104, 80, (
        (9, 13, 5), (9, 15, 5), (10, 17, 5), (12, 18, 5), (14, 20, 5), (16, 21, 5),
        (17, 22, 4), (18, 22, 4), (19, 23, 4), (20, 23, 4), (20, 24, 4), (21, 24, 4),
        (21, 24, 4), (21, 24, 4), (21, 24, 3), (21, 24, 3), (21, 24, 3), (20, 23, 3),
        (20, 23, 3), (19, 22, 3), (18, 21, 3), (17, 20, 2), (16, 19, 2), (15, 17, 2), (13, 15),
    ), gilded=range(85, 100))

    # 从两块原有墩座起脚，四段收进，上端抬高越过西侧后寝的脊顶。
    for side in (-1, 1):
        a, b = mirrored(side, 14, 46)
        f.open_bay("great_seal", (a, 41, 95, b, 67, 108), "structure", "detail",
                   materials=("jade_dark", "bronze"))
        for near, y, z, top in ((41, 41, 96, 46), (41, 46, 97, 50), (40, 50, 98, 54),
                                (39, 54, 99, 58)):
            left, right = mirrored(side, near, near+4)
            f.solid("great_seal", (left, y, z+1, right, top, z+4), "jade_dark", "structure")
            for x in (left, right-1):
                f.solid("great_seal", (x, y, z, x+1, top, z+1), "jade_dark", "structure")
            for x in (left+1, left+2):
                for h in range(y, top):
                    f.put(x, h, z, "inkstone", "inlay", 2)
        for near, far, y, z in ((38, 43, 58, 100), (34, 38, 60, 100), (30, 34, 61, 101),
                                (26, 30, 62, 101), (22, 26, 62, 102), (18, 22, 63, 102)):
            left, right = mirrored(side, near, far)
            strap = left+1 if side > 0 else right-2
            f.solid("great_seal", (left, y, z+1, right, y+4, z+4), "jade_dark", "structure")
            for x in range(left, right):
                if x == strap:
                    for h in range(y, y+4):
                        f.put(x, h, z, "inkstone", "inlay", 2)
                else:
                    f.solid("great_seal", (x, y, z, x+1, y+4, z+1), "jade_dark", "structure")
        a, b = mirrored(side, 15, 18)
        f.solid("great_seal", (a, 63, 103, b, 67, 107), "jade_dark", "structure")

    # 两侧门角前伸到檐口以外，底下有四格宽的根与门房相咬，尖端只留两格厚。
    for lo, hi in ((-19, -8), (8, 19)):
        f.open_bay("gate", (lo, 33, 13, hi, 51, 17), "body", materials=("jade_dark", "bronze"))
    for a, b in ((-12, -8), (8, 12)):
        f.solid("gate", (a, 35, 13, b, 36, 16), "jade_dark")
    crescent(f, "gate", 11, 33, (
        (8, 11, 2), (8, 13, 2), (8, 14, 2), (10, 16, 2), (12, 17, 2), (13, 17, 3),
        (14, 18, 3), (15, 18, 3), (16, 18, 3), (16, 18, 3), (16, 18, 3), (16, 18, 3),
        (16, 18, 3), (15, 17, 3), (15, 17, 2), (14, 16, 2), (13, 15, 2), (12, 14, 2), (10, 12),
    ))


def watch(f):
    f.rebuild("lookout", "structure", "detail")
    for z in (79, 92):
        f.open_bay("lookout", (-47, 48, z, -38, 49, z+3), "floor")
        f.solid("lookout", (-39, 32, z, -38, 48, z+3), "stone_dark", "structure")
        for depth in range(z, z+3):
            f.put(-39, 48, depth, "inkstone", "band", 1)
        for x, y in ((-40, 29), (-41, 31), (-42, 33), (-43, 35),
                     (-44, 37), (-45, 39), (-46, 41), (-47, 43)):
            f.solid("lookout", (x, y+1, z, x+1, 48, z+3), "stone_dark", "structure")
            for depth in range(z, z+3):
                f.put(x, y, depth, "inkstone", "springer" if x >= -43 else "soffit", 1)
                f.put(x, 48, depth, "inkstone", "band", 1)
    for x, z, turn, corner in ring(-48, -38, 78, 95, mitred=True):
        if x == -38:
            continue
        f.put(x, 49, z, "inkstone", "end_post" if corner else "balustrade", turn)


def courts(f):
    # 火井的铜沿沿口闭合，原有红色竖线和井底刻纹不动。
    f.open_bay("fire_well", (-20, 37, 69, 20, 39, 76), "detail")
    for left, right in ((-20, -12), (11, 19)):
        for x, z, turn, corner in ring(left, right, 69, 75, mitred=True):
            f.put(x, 37, z, "inkstone", "end_post" if corner else "balustrade", turn)
    f.rebuild("court_parapet", "detail")
    for x, z, turn, corner in ring(-24, 26, 59, 80, mitred=True):
        if (z == 59 and -7 <= x < 7) or (z == 80 and -9 <= x < 9):
            continue
        if x in (-24, 26) and 65 <= z <= 70:
            continue
        if x == -24 and z >= 76:
            continue
        f.put(x, 37, z, "inkstone", "end_post" if corner else "balustrade", turn)


def chambers(f):
    high = dict(stone="pine", lights=SASH)
    # 西文案厅朝主阶开三扇门，东卫房开两扇。留空每扇门进来的直路。
    f.open_bay("office", (-38, 27, 30, -24, 34, 73), "body", "detail")
    f.window_band("office", (-37, -26, 31, 71), 27, 34, 29,
                  {(-31, 31), (-31, 71)} | {(-37, z) for z in (35, 43, 51, 59, 67)}
                  | {(-26, z) for z in (43, 51)},
                  {(-26, z) for z in (34, 35, 46, 47, 65, 66)}, 31, **high)
    f.bearing("office", (-25, 33, 33, -24.4375, 34, 36), "frame")
    f.rebuild("office", "furniture")
    for z in (40, 61):
        f.desk(-35, 27, z, 4, "pine")
        f.put(-33, 27, z+1, "pine", "chair", 2)
    f.shelf(-36, 27, 51, 5, 3, "pine", 3)
    f.open_bay("guard", (25, 27, 30, 40, 34, 57), "body", "detail")
    f.window_band("guard", (26, 38, 31, 55), 27, 34, 29,
                  {(32, 31), (32, 55), (26, 43), (38, 36), (38, 43), (38, 50)},
                  {(26, z) for z in (35, 36, 49, 50)}, 31, **high)
    f.rebuild("guard", "furniture")
    for z in (40, 47):
        f.desk(31, 27, z, 4, "pine")
        f.put(33, 27, z+1, "pine", "chair", 2)

    # 印房楼梯两次折回，西门要接住二层平台。最上层窗前只安放一张案。
    for y, sill, top in ((27, 33, 36), (37, 39, 44), (45, 47, 51)):
        f.open_bay("seal_office", (26, y, 58, 40, top, 79), "body", "detail")
        f.window_band("seal_office", (27, 38, 59, 77), y, top, sill,
                      {(33, 77)} | {(x, z) for x in (27, 38) for z in (64, 73)},
                      {(x, 59) for x in (31, 32, 33, 34)} | {(27, z) for z in (66, 67, 68, 69)}, y+4, **high)
    f.rebuild("seal_office", "furniture")
    f.desk(31, 45, 74, 4, "pine")
    f.put(33, 45, 75, "pine", "chair", 2)

    # 后寝首层、夹层和顶层的窗下高度不同。顶层西面保留望台出口。
    for y, sill, top in ((27, 33, 36), (37, 45, 48), (49, 51, 55)):
        f.open_bay("residence", (-38, y, 76, -24, top, 110), "body", "detail")
        # 夹层下方有两道拱脚，只有顶层能在 98 处直通正殿。
        back = 98 if y == 49 else 92
        doors = {(-25, 79), (-25, 80)} | {(-25, z) for z in range(back, back+4)}
        doors.update((x, 108) for x in (-33, -32, -31, -30))
        if y == 49:
            doors.update((-37, z) for z in (79, 80, 81, 82))
        windows = {(-31, 77), (-37, 81)} | {(x, z) for x in (-37, -25) for z in (89, 97, 105)}
        f.window_band("residence", (-37, -25, 77, 108), y, top, sill, windows-doors,
                      doors, y+4, **high)
    f.rebuild("residence", "furniture")
    f.shelf(-36, 27, 84, 5, 3, "pine", 3)
    for z in (82, 105):
        f.couch(-35, 37, z, "felt", 2)
        f.put(-34, 37, z, "pine", "cabinet", 2)
    f.desk(-33, 49, 103, 4, "pine")
    f.put(-31, 49, 104, "pine", "chair", 2)

    # 正殿两侧夹层各有一扇门，北面正对巨印。主案上保留红漆屏风。
    f.open_bay("main_hall", (-23, 49, 86, 23, 52, 105), "body", "detail")
    f.window_band("main_hall", (-22, 21, 87, 103), 49, 52, 49,
                  {(x, z) for x in (-18, -9, 8, 17) for z in (87, 103)} | {(-22, 91), (21, 91)},
                  {(x, z) for x in (-22, 21) for z in (98, 99, 100, 101)}
                  | {(x, 103) for x in (-2, -1, 0, 1)}, 52, **high)
    f.rebuild("main_hall", "furniture")
    f.desk(-3, 42, 99, 6, "pine")
    f.put(-1, 42, 100, "pine", "chair", 2)
    for x in (-14, 10):
        for z in (91, 96):
            f.desk(x, 41, z, 4, "pine")
            f.put(x+2, 41, z+1, "pine", "chair", 2)


def draw(f):
    seal(f)
    courts(f)
    chambers(f)
    watch(f)
