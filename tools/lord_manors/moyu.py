"""镇烬玄府。玄岩拱座从两口火井之后起脚，罩住议政殿前阶和上面的登临廊。"""
from tools.architecture_kit import ring
from tools.architecture_kit.catalogue import SASH
from tools.architecture_kit.drawing import subtract_box


def mirrored(side, left, right):
    return (left, right) if side > 0 else (-right, -left)


def crescent(f, front, base, courses):
    """各皮按内外两道墨线砌。相邻两皮共用交界线，直段不用斜石。"""
    for y, (row, next_row) in enumerate(zip(courses, courses[1:]), base):
        inside, outside, depth = row
        inner, outer = next_row[:2]
        rise, run = inner-inside, outer-outside
        if abs(rise) > 2 or abs(run) > 2 or max(inside, inner) > min(outside, outer):
            raise ValueError(("前阙的两皮石料断开", y))
        for side in (-1, 1):
            def edge(x, cut, turn):
                pos = mirrored(side, x, x+1)[0]
                for z in range(front, front+depth):
                    f.put(pos, y, z, "inkstone", cut, turn)

            inward, outward = (2, 0) if side == 1 else (0, 2)
            if abs(rise) == 1:
                edge(min(inside, inner), "rake" if rise > 0 else "under_rake", inward)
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
            if a < b:
                left, right = mirrored(side, a, b)
                f.solid("gate", (left, y, front, right, y+1, front+depth), "jade_dark")


def gate(f):
    # 两侧门角前伸到檐口以外，底下有四格宽的根与门房相咬，尖端只留两格厚。
    for lo, hi in ((-19, -8), (8, 19)):
        f.open_bay("gate", (lo, 33, 13, hi, 51, 17), "body", materials=("jade_dark", "bronze"))
    for a, b in ((-12, -8), (8, 12)):
        f.solid("gate", (a, 35, 13, b, 36, 16), "jade_dark")
    crescent(f, 11, 33, (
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
        if (z == 59 and -7 <= x < 7) or (z == 80 and -20 <= x < 20):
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

    # 正殿两侧夹层各有一扇门，北门通往挑台。主案上保留红漆屏风。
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


def span(f, bounds, material="frame", opening=None):
    """楼座、横梁和层板用整材。楼梯洞从承梁层一直留到楼面。"""
    pieces = subtract_box(bounds, opening) if opening else (bounds,)
    for part in pieces:
        f.solid("main_hall", part, material, "structure")


def balcony(f):
    # 后门外挑三格，梁尾搭在后墙上。台面与两侧夹廊都在 49 层。
    span(f, (-9, 48, 104, 9, 49, 108), "wood_floor")
    for x in (-8, -3, 2, 7):
        span(f, (x, 47, 104, x+1, 48, 108))
        span(f, (x, 46, 104, x+1, 47, 106))
    for x, z, turn, corner in ring(-9, 8, 104, 107, mitred=True):
        if z != 104 or corner:
            f.put(x, 49, z, "inkstone", "end_post" if corner else "balustrade", turn)


def gallery_floor(f, level, half, depth, opening):
    span(f, (1-half, level-1, 97-depth, half-1, level, 95+depth), "wood_floor", opening)
    for x, z, turn, corner in ring(-half, half-1, 96-depth, 95+depth, mitred=True):
        span(f, (x, level-1, z, x+1, level, z+1))
        post = corner or (x % 8 == 0 and turn % 2 == 0)
        f.put(x, level, z, "inkstone", "end_post" if post else "balustrade", turn)


def gallery_post(f, x, z, base, top):
    span(f, (x, base, z, x+1, top, z+1), "wood")
    for y in (base, top-3):
        span(f, (x, y, z, x+1, y+1, z+1), "bronze")
    span(f, (x-1, top-2, z, x+2, top-1, z+1), "wood")
    span(f, (x, top-2, z-1, x+1, top-1, z+2), "wood")
    span(f, (x-2, top-1, z-1, x+3, top, z+2))


def record_gallery(f):
    # 檐下两端安窗，窗后各藏一架折梯。两扇之间空出前后通行的绕廊。
    for x in (-19, -11, -5, 4, 10, 18):
        for z in (88, 103):
            gallery_post(f, x, z, 64, 74)
    for z, turn in ((88, 2), (103, 0)):
        span(f, (-20, 73, z, 20, 74, z+1), "wood")
        for x in (-18, 11):
            span(f, (x, 64, z, x+7, 66, z+1))
            span(f, (x, 71, z, x+7, 73, z+1))
            for a in (x, x+3, x+6):
                span(f, (a, 66, z, a+1, 71, z+1))
            for a in (x+1, x+2, x+4, x+5):
                for y, cut in enumerate(("sash_foot", "sash", "sash", "sash", "sash_top"), 66):
                    f.put(a, y, z, "pine", cut, turn)
        for x in (-11, -5, 3, 9):
            span(f, (x, 64, z, x+2, 72, z+1), "wood")
        for x in (-9, 5):
            span(f, (x, 71, z, x+4, 73, z+1), "wood")

    # 中间退入四格做值守间。案后用封闭的朱木隔扇，正面留四格宽的入口。
    for z in (92, 99):
        for x in (-10, 2):
            span(f, (x, 64, z, x+8, 73, z+1))
            span(f, (x+1, 65, z, x+7, 72, z+1), "red")
        span(f, (-2, 70, z, 2, 73, z+1))
    span(f, (-2, 64, 99, 2, 70, 100), "red")
    for y in (65, 69):
        span(f, (-8, y, 99, 8, y+1, 100), "wood")
    for x in (-10, 9):
        span(f, (x, 64, 93, x+1, 73, 99))
        for z in (94, 97):
            span(f, (x, 66, z, x+1, 71, z+1), "window")
    f.desk(-3, 64, 96, 6, "pine")
    f.put(0, 64, 97, "pine", "chair", 2)


def grand_stairs(f):
    # 台阶铺到栏根；下院两道压条与栏墙等宽，尤其是左边不能伸进踏面。
    flights = (("grand_stair", "stair_guard", 39, 20, 7, 27),
               ("hall_stair", "hall_stair_guard", 73, 8, 9, 37))
    for owner, guard, front, count, half, level in flights:
        f.rebuild(owner, "stairs")
        f.rebuild(guard, "detail")
        for i in range(count):
            y, z = level+i*.5, front+i
            f.bearing(owner, (-half, level-.5, z, half, y+.5, z+1), "stone", "stairs")
            top = y+1.3125 if guard == "stair_guard" else y+1.25
            for x in (-half-1, half):
                f.bearing(guard, (x, level, z, x+1, top, z+1), "stone_dark", "detail")
                if guard == "stair_guard":
                    f.bearing(guard, (x, top, z, x+1, y+1.5, z+1), "bronze", "detail")


def upper_hall(f):
    f.rebuild("great_seal", "structure", "body", "detail")
    f.rebuild("seal_buttress_foot", "structure", "floor")
    f.open_bay("main_hall", (-23, 59, 84, 23, 72, 108), "roof", "body", "detail")
    f.open_bay("main_hall", (-20, 54, 88, -15, 59, 99), "roof", "body", "detail", "roof_joint")
    f.open_bay("main_hall", (-22, 53, 77, 22, 59, 87), "roof", "roof_joint")
    balcony(f)

    # 西阶从书房通来的夹层起步。转身踏上第二跑的第一级时，头顶的横梁须再退一格。
    west = (-17, 57, 90, -15, 65, 97)
    span(f, (-20, 57, 87, -15, 59, 88), "wall")
    span(f, (-21, 57, 88, -20, 59, 99), "wall")
    span(f, (-21, 59, 87, 21, 60, 105), opening=(-17, 59, 89, -15, 60, 97))
    span(f, (-20, 56, 88, -15, 57, 90), "wood_floor")
    f.flight(-20, 49, 97, 8, 2, "oak")
    f.flight(-16, 57, 90, 7, 2, "oak", 2)
    span(f, (-22, 60, 87, 22, 63, 105), opening=west)
    gallery_floor(f, 64, 21, 9, west)
    for x in (-18, -15):
        for z in range(90, 97):
            f.put(x, 64, z, "inkstone", "balustrade", 1)
    for x in (-17, -16):
        f.put(x, 64, 89, "inkstone", "balustrade", 2)
    record_gallery(f)

    # 绕过值守间，沿东边的两段七级楼梯上到顶层。
    east = (11, 71, 91, 13, 79, 98)
    span(f, (11, 70, 89, 16, 71, 91), "wood_floor")
    f.flight(14, 64, 97, 7, 2, "oak")
    f.flight(12, 71, 91, 7, 2, "oak", 2)
    span(f, (-21, 74, 87, 21, 77, 105), opening=east)
    span(f, (-22, 77, 77, 22, 78, 106), "wood", opening=east)
    for x in (10, 13):
        for z in range(91, 98):
            f.put(x, 78, z, "inkstone", "balustrade", 1)
    for x, z, turn, corner in ring(-22, 21, 77, 105, mitred=True):
        f.put(x, 78, z, "inkstone", "end_post" if corner else "balustrade", turn)


def pair(f, x, y, z, end, top, back, material):
    """沿殿中轴对称砌两侧整材，给出东侧的起止线。"""
    for side in (-1, 1):
        left, right = mirrored(side, x, end)
        span(f, (left, y, z, right, top, back), material)


def recess(f):
    # 门柱立在内殿前沿，朱木隔扇退到门楣后。空出原题匾所在的通长额枋。
    f.open_bay("main_hall", (-8, 41, 80, 8, 42, 81), "structure", materials=("stone_dark",))
    pair(f, 12, 37, 76, 20, 78, 81, "stone_dark")
    pair(f, 12, 41, 81, 20, 78, 87, "stone_dark")
    pair(f, 20, 57, 84, 22, 78, 87, "jade_dark")
    pair(f, 6, 41, 81, 8, 53, 84, "wood")
    for y in (41, 50):
        pair(f, 6, y, 81, 8, y+1, 84, "bronze")
    pair(f, 4, 41, 85, 12, 52, 87, "red")
    for x in (4, 10):
        pair(f, x, 41, 84, x+1, 52, 86, "frame")
    span(f, (-12, 53, 85, 12, 64, 87), "red")
    for x in (-12, -7, -2, 1, 6, 11):
        span(f, (x, 53, 84, x+1, 64, 86))
    for y in (53, 62):
        span(f, (-12, y, 84, 12, y+1, 86), "wood")
    span(f, (-12, 63, 85, 12, 64, 87), "edge")


def abutments(f):
    # 井后起石脚，沿着殿阶逐层收进。
    pair(f, 10, 37, 76, 20, 42, 81, "stone_dark")
    pair(f, 11, 42, 76, 20, 45, 81, "jade_dark")
    pair(f, 11, 44, 76, 20, 45, 78, "edge")
    pair(f, 11, 45, 76, 20, 60, 80, "stone_dark")
    # 两条嵌铜肋夹住退进两格的朱色长槽。
    pair(f, 14, 49, 76, 17, 64, 77, "red")
    pair(f, 12, 45, 74, 14, 72, 77, "jade_dark")
    pair(f, 17, 45, 74, 20, 72, 77, "jade_dark")
    pair(f, 11, 69, 73, 21, 74, 77, "stone_dark")
    pair(f, 11, 72, 73, 21, 73, 77, "bronze")
    pair(f, 12, 46, 74, 20, 49, 77, "stone_dark")
    pair(f, 12, 47, 74, 20, 48, 75, "bronze")
    pair(f, 12, 60, 74, 13, 69, 75, "stone_dark")
    for x in (-20, -13, 12, 19):
        f.put(x, 48, 73, "inkstone", "band")
        for y in range(49, 69):
            f.put(x, y, 73, "inkstone", "inlay", 2)
    pair(f, 9, 74, 74, 22, 77, 82, "stone_dark")
    pair(f, 17, 59, 76, 21, 73, 79, "stone_dark")
    pair(f, 14, 64, 74, 17, 65, 77, "bronze")
    pair(f, 14, 65, 74, 17, 69, 77, "jade_dark")
    pair(f, 14, 49, 75, 17, 50, 77, "bronze")
    # 石肩向外逐皮挑出，接到下一层檐下。
    for x, y in ((20, 65), (21, 67), (22, 69), (23, 71)):
        pair(f, x, y, 74, x+1, 76, 83, "stone_dark")


def arch(f):
    # 从拱心向外放线，靠柱处加陡。铜线在台阶外侧续到相邻一皮，避免露出断口。
    levels = (70, 69.5, 69, 68.5, 68, 67.5, 67, 66, 65, 64, 62, 60, 56)
    for side in (-1, 1):
        for d, (inner, outer) in enumerate(zip(levels, levels[1:])):
            drop = (inner-outer)/4
            for step in range(4):
                left, right = mirrored(side, d+step/4, d+(step+1)/4)
                y = inner - drop*step
                f.bearing("main_hall", (left, y, 75, right, y+.5, 84), "jade_dark")
                f.bearing("main_hall", (left, y+.5, 75, right, 77, 84), "stone_dark")
                f.bearing("main_hall", (left, y+1.25, 74.5, right, y+2.75, 75), "jade_dark")
                f.bearing("main_hall", (left, y+1.5, 74.375, right, y+1.875+drop, 74.5), "bronze")
                f.bearing("main_hall", (left, y+3.25, 74, right, y+4.75, 75), "jade_dark")
    # 拱心石沿用门角的两面斜肩，铜包边在两侧合拢。
    for d in range(3):
        for side, turn in ((-1, 2), (1, 0)):
            x, right = mirrored(side, d, d+1)
            y = 69+d
            f.put(x, y, 72, "brass", "under_rake", turn)
            f.put(x, 74-d, 72, "brass", "rake", turn)
            f.put(x, y, 73, "inkstone", "under_rake", turn)
            span(f, (x, y+1, 73, right, 76, 75), "jade_dark")
            if d < 2:
                f.put(x, y+1, 72, "inkstone", "under_inlay", turn)
                span(f, (x, y+2, 72, right, 74-d, 73), "red")
    span(f, (-21, 76, 76, 21, 77, 88), "stone_dark")


def loggia(f):
    # 登临层前后两排柱承三道横梁，中间留出贯穿大拱正上方的视线。
    span(f, (-24, 77, 76, 24, 78, 78), "stone_dark")
    for x in (-20, -13, -6, 5, 12, 19):
        for z in (79, 102):
            span(f, (x, 78, z, x+1, 85, z+2), "red")
            span(f, (x-1, 83, z-1, x+2, 84, z+3))
    pair(f, 15, 78, 84, 20, 85, 89, "frame")
    pair(f, 8, 78, 89, 15, 84, 90, "red")
    pair(f, 8, 78, 101, 15, 84, 102, "frame")
    for x in (-14, -9, 8, 13):
        span(f, (x, 78, 87, x+1, 84, 89), "wood")
        span(f, (x, 82, 86, x+1, 83, 87))
        f.put(x, 81, 86, "lantern", "lamp")
    pair(f, 12, 78, 82, 16, 85, 85, "wood")
    beams = (-21, -14, -7, 5, 12, 19)
    for z in (78, 90, 101):
        span(f, (-29, 84, z, 29, 85, z+2))
        for x in beams:
            span(f, (x, 82, z-1, x+2, 84, z+3), "wood")
    for x in beams:
        span(f, (x, 84, 75, x+2, 85, 109))
    for z in (79, 102):
        pair(f, 20, 79, z, 22, 84, z+2, "stone_dark")
        for step in range(4):
            pair(f, 22+step, 80+step, z, 23+step, 84, z+2, "stone_dark")


def swept_eaves(f, level, half, front, back, *, upper):
    """前后两重檐共用四皮筒瓦，下檐只挑角，上檐多铺两皮并从两翼提前起翘。"""
    courses = ("drip", "roll_high", "roll_low", "roll_high")
    if upper:
        courses += ("roll_low", "roll_high")
    for row, slope in enumerate(courses):
        lo, hi = -half+row, half-row-1
        near, far = front+row, back-row
        for x, z, turn, corner in ring(lo, hi, near, far, mitred=True):
            edge = min(x-lo, hi-x) + min(z-near, far-z)
            if upper:
                lift = max(0, (12-row*2-edge)//3)
            elif row == 0 and corner:
                lift = 2
            else:
                lift = int((row == 0 and edge <= 4) or (row == 1 and edge <= 1))
            y = level + row//2 + lift
            if row == 0:
                f.put(x, y-1, z, "inkstone", "band", turn)
                if lift:
                    span(f, (x, y-2, z, x+1, y-1, z+1), "roof")
            else:
                bottom = level-1 + (max(lift-1, 0) if upper and row < 3 else 0)
                span(f, (x, bottom, z, x+1, y, z+1), "roof")
            cut = slope
            if corner:
                cut = "hip_right" if upper and row else "tip"
            elif upper and row == 0 and edge < 3:
                cut = "rise"
            f.put(x, y, z, "violet_tile", cut, turn)


def roof(f):
    swept_eaves(f, 85, 34, 71, 112, upper=True)
    # 四坡向短脊收进，瓦板厚一格半。屋顶内保留梁架与空腔。
    heights = (88.5, 89, 89.5, 90, 90.5, 91, 91.5, 92, 92.75, 93.5, 94.25, 95, 96, 97)
    for course, top in enumerate(heights):
        half, front, back = 28-course, 77+course, 106-course
        for z in (front, back):
            f.bearing("main_hall", (-half, top-1.5, z, half, top, z+1), "roof", "roof")
        for x in (-half, half-1):
            f.bearing("main_hall", (x, top-1.5, front+1, x+1, top, back), "roof", "roof")
            for z in (front, back):
                f.bearing("main_hall", (x, top, z, x+1, top+.5, z+1), "edge", "roof")
    span(f, (-14, 96, 91, 14, 98, 93), "roof")
    span(f, (-15, 98, 91, 15, 99, 93), "edge")
    for x in (-14, -7, 5, 12):
        span(f, (x, 85, 91, x+2, 96, 93))
        span(f, (x, 84, 90, x+2, 86, 94))
    for x, y in ((14, 98), (15, 98), (16, 99), (17, 100), (18, 101)):
        pair(f, x, y if x == 14 else y-1, 91, x+1, y+2, 93, "roof")
        pair(f, x, y+2, 91, x+1, y+3, 93, "bronze")


def lower_eaves(f):
    # 两侧的通长窗遮住折梯，腰檐从石肩延伸到后墙。
    pair(f, 20, 65, 89, 21, 73, 103, "wall")
    for z in (91, 95, 99):
        pair(f, 20, 67, z, 21, 72, z+1, "red")
    for x in (-21, 20):
        for z in range(90, 102):
            f.put(x, 73, z, "inkstone", "band", 1)
    span(f, (-23, 76, 75, 23, 77, 78), "jade_dark")
    swept_eaves(f, 74, 29, 68, 111, upper=False)
    pair(f, 21, 74, 74, 25, 77, 107, "roof")
    span(f, (-25, 75, 105, 25, 77, 108), "roof")
    span(f, (-25, 75, 72, 25, 77, 76), "roof")


def council(f):
    f.rebuild("throne", "furniture")
    f.bearing("main_hall", (-3, 41, 86, 3, 41.0625, 95), "cloth", "floor")
    # 殿后四柱承住夹层；两侧长窗与朱木座屏齐高。
    span(f, (-15, 41, 102, 15, 48, 103), "wood")
    for x in (-15, -9, 7, 13):
        span(f, (x, 41, 100, x+2, 49, 102), "stone_dark")
        for y in (41, 47):
            span(f, (x, y, 100, x+2, y+1, 102), "bronze")
    for x in (-13, 9):
        span(f, (x, 42, 101, x+4, 47, 102), "red")
        for a in (x, x+3):
            for y in range(42, 47):
                f.put(a, y, 100, "lacquer", "lattice")
        span(f, (x, 46, 99, x+4, 47, 100), "wood")
    span(f, (-7, 41, 101, 7, 48, 102))
    span(f, (-6, 42, 101, 6, 47, 102), "red")
    for x in (-5, 4):
        span(f, (x, 42, 100, x+1, 48, 101))
    span(f, (-7, 47, 100, 7, 48, 102), "wood")
    # 从大门看不到背后的挑台门。屏后空出夹廊，仍能走到后门。
    span(f, (-15, 48, 100, 15, 49, 102))
    span(f, (-4, 49, 101, 4, 53, 102))
    span(f, (-3, 49, 101, 3, 52, 102), "red")
    for x in (*range(-15, -4), *range(4, 15)):
        f.put(x, 49, 101, "inkstone", "end_post" if x in (-15, 14) else "balustrade")
    for x in (-15, -8, 7, 14):
        span(f, (x, 50, 101, x+1, 56, 102), "wood")
    span(f, (-16, 53, 100, 16, 54, 102))
    for x in (-6, 5):
        span(f, (x, 47, 98, x+1, 48, 101), "wood")
        f.put(x, 46, 98, "lantern", "lamp")


def draw(f):
    f.title = "魔域·镇烬玄府"
    f.views = {
        "overview": dict(eye=[-114, 143, -53], target=[0, 53, 65], fov=40, label="镇烬玄府全景"),
        "hall": dict(eye=[-3.5, 38.62, 60], target=[0, 54, 82], fov=79, label="从仪庭仰望议政殿"),
        "seal": dict(eye=[26, 77, 44], target=[0, 69, 78], fov=68, label="玄岩大拱与铜边拱心石"),
    }
    gate(f)
    chambers(f)
    watch(f)
    courts(f)
    grand_stairs(f)
    upper_hall(f)
    recess(f)
    abutments(f)
    arch(f)
    loggia(f)
    roof(f)
    lower_eaves(f)
    council(f)
