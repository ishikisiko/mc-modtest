"""千机阁各院的整格木作。图纸使用楼体原点和标高，落到山地时由 infill 连同原屋面一起平移。"""
from tools.architecture_kit import ring


def return_stair(s, x, z, floor, landing, top, *, half_step=False):
    """每跑两格宽，两侧上梯栏。五格宽的转台用两根柱子支在下层实地板上。"""
    first, second = landing-floor, top-landing
    if second < 1 or first-second not in (0, 1) or (half_step and first == second):
        raise ValueError(("折梯两跑无法接到同一座转台", s.part, floor, landing, top))
    f = s.kit
    turn = z+first
    f.flight(x+1, floor, z, first, 2, "oak", 2)
    f.flight(x+3, landing, turn-1, second, 2, "oak", 0)
    for i in range(first):
        f.put(x, floor+i+1, z+i, "oak", "stair_rail", 2)
        f.put(x+1, floor+i+1, z+i, "oak", "left_stair_rail", 2)
    for i in range(second):
        f.put(x+3, landing+i+1, turn-1-i, "oak", "left_stair_rail")
        f.put(x+4, landing+i+1, turn-1-i, "oak", "stair_rail")
    for dx in (0, 4):
        f.column(x+dx, turn+1, floor, landing-2, "pine")
    for dx in range(5):
        f.put(x+dx, landing-1, turn, "oak", "deck")
        f.put(x+dx, landing-1, turn+1, "oak", "deck")
        f.put(x+dx, landing, turn+1, "oak", "rail")
    for dx in (3, 4):
        f.put(x+dx, landing-1, turn-1, "oak", "inverted")
        if first != second:
            # 档库夹层标高为 10.6，最后一块半板把剩余高差收进一小步。
            f.put(x+dx, top-1, z, "oak", "deck")
            if half_step:
                f.put(x+dx, top, z, "oak", "half")


def shell(s, bounds, floor, cap, *, openings, windows, sill, lights, piers=(), clear=(), studs=(),
          wall="plaster", dado="brick", wood="pine", top=1):
    """上枋架在 cap 标高。窗台与门净高各自指定，敞廊、抱厦和楼梯间按开间留空。"""
    x0, x1, z0, z1 = bounds
    sill += floor
    if not floor <= sill < sill+len(lights) <= cap:
        raise ValueError(("门窗范围不合", s.part, bounds, floor))
    available = {(x, z) for x, z, _, _ in ring(*bounds)}
    for role, cells in (("留空", clear), ("柱", piers), ("门", openings),
                        ("墙骨", studs), ("窗", windows)):
        invalid = set(cells) - available
        if invalid:
            raise ValueError(("墙线外或重复落点", s.part, floor, role, sorted(invalid)))
        available.difference_update(cells)
    for x, z, turn, corner in ring(*bounds, mitred=True):
        p = x, z
        if p in clear:
            continue
        if p in piers:
            s.kit.pier(x, z, floor, cap-1, wood, turn)
        elif p in openings:
            start = floor + openings[p]
            if start > cap:
                raise ValueError(("门高越过上枋", s.part, p))
            s.box(x, start, z, 1, cap-start, 1, "wood_dark", "frame")
        elif p in studs or (corner and p not in windows):
            s.box(x, floor, z, 1, cap-floor, 1, "wood_dark", "frame")
        else:
            s.box(x, floor, z, 1, sill-floor, 1, dado, "wall")
            start = sill
            if p in windows:
                for light in lights:
                    s.kit.put(x, start, z, wood, light, turn)
                    start += 1
            s.box(x, start, z, 1, cap-start, 1, wall, "wall")
    for end in (z0, z1):
        s.box(x0, cap, end, x1-x0+1, top, 1, "wood_dark", "frame")
    for end in (x0, x1):
        s.box(end, cap, z0+1, 1, top, z1-z0-1, "wood_dark", "frame")
    return [(x+.25, cap+top, z+.25) for x in (x0, x1) for z in (z0, z1)]


def office(s):
    """办事廊的三张案从同一侧接待，第二张案前留出委托榜和阅读位。"""
    s.floor(15, 0, 32, 28, 13, "floor")
    for x in (17, 25, 33):
        s.kit.desk(x, 0, 34, 6, "pine")
        s.kit.put(x+2, 0, 35, "pine", "chair", 2)
    piers = {(x, 32) for x in (15, 21, 26, 31, 37, 42)}
    return shell(s, (15, 42, 32, 44), 0, 6, top=.625,
                 openings={(x, 32): 6 for x in range(16, 42) if (x, 32) not in piers},
                 piers=piers, sill=3, lights=("crosslight",),
                 studs={(15, 38), (42, 38), (23, 44), (31, 44)},
                 windows={(x, z) for x in (15, 42) for z in (35, 36, 39, 40)}
                 | {(x, 44) for x in (17, 18, 21, 22, 25, 26, 29, 30, 33, 34, 37, 38, 40)})



def review(s):
    """核验房向西侧候客凳开窗。两根挑檐柱放在檐下，不与门框共用柱脚。"""
    s.floor(125, 0, 36, 27, 14, "floor")
    s.kit.desk(130, 0, 45, 6, "pine")
    s.kit.put(132, 0, 46, "pine", "chair", 2)
    for z in (39, 45):
        for i in range(3):
            s.kit.put(125, 0, z+i, "cedar", "bench", 1)
    for x in (132, 145):
        s.box(x, -.0625, 32, 1, .0625, 1, "stone", "floor")
        s.kit.pier(x, 32, 0, 4)
        s.box(x, 5, 32, 1, .75, 1, "wood_dark", "frame")
    for x in (135, 142):
        s.kit.pier(x, 36, 0, 5)
        s.box(x, 6, 36, 1, 1, 1, "wood_dark", "frame")
    return shell(s, (126, 151, 36, 49), 0, 7, top=.875,
                 openings={(x, 36): 5 for x in range(136, 142)},
                 piers={(126, 36), (151, 36)}, clear={(135, 36), (142, 36)},
                 studs={(126, 43), (151, 43), (134, 49), (142, 49)},
                 windows={(x, 36) for x in (129, 130, 131, 132, 145, 146, 147, 148)}
                 | {(x, 49) for x in (129, 130, 136, 137, 143, 144, 149)}
                 | {(x, z) for x in (126, 151) for z in (39, 40, 45, 46)},
                 sill=2, lights=("glazed", "crosslight", "glazed"), dado="plaster")


def threshold(s):
    """两墩之间前后各一对柱。正门的半格地坪仍对齐外阶，柱脚用半格石座找平。"""
    s.floor(72, .5, 9, 24, 16, "floor")
    for z in (10, 23):
        for x in (79, 88):
            s.box(x, .5, z, 1, .5, 1, "stone", "frame")
            s.kit.pier(x, z, 1, 10, "lacquer")
        s.box(72, 11, z, 24, 1, 1, "wood_dark", "frame")
    for x in (72, 94):
        s.box(x, 7.5, 9, 2, 3.5, 16, "plaster", "wall")
    for z in (9, 24):
        s.box(71, 11, z, 26, .75, 1, "wood_red", "frame")


def gate_tower(s):
    s.floor(76, 17.5, 13, 16, 9, "floor")
    for x, z, _, _ in ring(76, 91, 13, 21):
        s.box(x, 17.5, z, 1, .5, 1, "stone", "wall")
    return shell(s, (76, 91, 13, 21), 18, 21, top=.625,
                 openings={}, sill=1, lights=("crosslight",),
                 studs={(x, z) for x in (81, 86) for z in (13, 21)},
                 windows={(x, z) for x in (78, 79, 80, 83, 84, 87, 88, 89) for z in (13, 21)}
                 | {(x, z) for x in (76, 91) for z in (15, 17, 19)}, dado="plaster")


def west_watch(s):
    s.floor(53, 0, 12, 13, 14, "floor")
    return shell(s, (53, 65, 12, 25), 0, 6, top=.5,
                 openings={(x, 12): 4 for x in (58, 59, 60)},
                 piers={(x, 12) for x in (53, 57, 61, 65)},
                 studs={(53, 18), (65, 18)},
                 windows={(54, 12), (55, 12), (63, 12), (64, 12)}
                 | {(x, z) for x in (53, 65) for z in (15, 16, 20, 21)}
                 | {(x, 25) for x in (55, 56, 59, 62, 63)},
                 sill=2, lights=("glazed", "crosslight", "glazed"), dado="stone")


def east_watch(s):
    s.floor(102, 0, 12, 12, 14, "floor")
    posts = {(x, 12) for x in (102, 105, 110, 113)}
    for x, z in sorted(posts):
        s.kit.pier(x, z, 0, 3)
        s.box(x, 4, z, 1, 3, 1, "wood_dark", "frame")
    seats = shell(s, (102, 113, 12, 25), 0, 7, top=.875,
          openings={(x, 12): 5 for x in range(106, 110)},
          clear=posts, studs={(102, 18), (113, 18)},
          windows={(x, 12) for x in (103, 104, 111, 112)}
          | {(x, 25) for x in (104, 105, 107, 108, 110, 111)}
          | {(x, z) for x in (102, 113) for z in (15, 16, 19, 20, 22, 23)},
          sill=1, lights=("sash_foot", "sash", "sash_top"), dado="stone")
    s.kit.desk(104, 0, 18, 5, "pine")
    s.kit.put(106, 0, 19, "pine", "chair", 2)
    return seats



def great_hall(s):
    """总务大殿。六柱外廊后留出悬灯排，前后门都从总图左右绕行。"""
    s.floor(60, 3, 70, 48, 28, "floor")
    for x in (60, 69, 79, 88, 98, 107):
        s.kit.put(x, 3, 70, "lacquer", "plinth")
        s.box(x, 4, 70, 1, 6, 1, "wood_red", "frame")
        s.kit.put(x, 10, 70, "lacquer", "corbel")
        s.box(x, 11, 70, 1, 1, 1, "wood_red", "frame")
        s.beam([x+.5, 11.8, 70.5], [x+.5, 15.6, 77], .65, .8, "wood_red", "frame")
    for x in (68, 95):
        for z in (81, 90):
            s.kit.desk(x, 3, z, 5, "pine")
            s.kit.put(x+2, 3, z+1, "pine", "chair", 2)
    return shell(s, (60, 107, 77, 97), 3, 15, top=.875, wood="lacquer",
                 openings={(x, z): 8 for x in range(80, 88) for z in (77, 97)},
                 studs={(x, z) for x in (69, 79, 88, 98) for z in (77, 97)}
                 | {(x, z) for x in (60, 107) for z in (83, 90)},
                 windows={(x, z) for x in (*range(62, 68), *range(71, 78), *range(90, 97), *range(100, 106))
                          for z in (77, 97)}
                 | {(x, z) for x in (60, 107) for z in (79, 80, 81, 85, 86, 87, 88, 92, 93, 94, 95)},
                 sill=2, lights=("glazed", "glazed", "crosslight", "glazed", "glazed"), dado="plaster")


def side_offices(s):
    """西翼藏卷只开高窗，东翼接待室的窗台降到案边。"""
    s.floor(48, 3, 80, 10, 17, "floor")
    west = shell(s, (48, 57, 80, 96), 3, 9, top=1.25, openings={(x, 80): 4 for x in range(52, 55)},
          studs={(51, 80), (55, 80), (48, 88), (57, 88)},
          windows={(50, 80), (56, 80), (50, 96), (53, 96), (56, 96)}
          | {(x, z) for x in (48, 57) for z in (83, 84, 86, 90, 92, 93)},
          sill=3, lights=("crosslight",))
    s.floor(110, 3, 80, 10, 17, "floor")
    east = shell(s, (110, 119, 80, 96), 3, 9, top=1.25, openings={(x, 80): 4 for x in range(113, 117)},
          studs={(112, 80), (117, 80), (110, 88), (119, 88)},
          windows={(111, 80), (118, 80), (112, 96), (113, 96), (116, 96), (117, 96)}
          | {(x, z) for x in (110, 119) for z in (83, 84, 85, 86, 90, 91, 92, 93)},
          sill=1, lights=("glazed", "crosslight", "glazed"), dado="plaster")
    s.kit.shelf(55, 3, 95, 6, 3, "pine", 2)
    s.kit.desk(112, 3, 90, 5, "pine")
    s.kit.put(114, 3, 91, "pine", "chair", 2)
    return west, east


def archive(s):
    """万卷档库两层共用柱位。灯和匾挂在挑出的额枋上，后排书柜不占窗洞。"""
    s.floor(13, 3, 76, 26, 24, "floor")
    s.box(22, 8, 75.5, 8, 2, 1.5, "wood_dark", "frame")
    s.box(13, 9.5, 75.5, 26, .5, 1.5, "wood_dark", "frame")
    for y, cap, stop in ((3, 10, 11), (11, 17, 17.5)):
        studs = {(x, z) for x in (18, 23, 28, 33) for z in (77, 99)}
        studs.update((x, z) for x in (13, 38) for z in (82, 88, 94))
        slits = {(x, z) for x in (15, 16, 20, 21, 30, 31, 35, 36) for z in (77, 99)}
        if y == 3:  # 二层山墙贴着防火墙，仅在前后两面开窗。
            slits.update((x, z) for x in (13, 38) for z in (79, 80, 84, 85, 90, 91, 96, 97))
        slits.update({(25, 99), (26, 99)})
        if y > 3:
            slits.update({(25, 77), (26, 77)})
        shell(s, (13, 38, 77, 99), y, cap, top=stop-cap, studs=studs,
              openings={(x, 77): 5 for x in range(24, 28)} if y == 3 else {},
              windows=slits, sill=3, lights=("sash_foot", "sash_top"))


def atlas(s):
    """勘图楼逐层收进，二层卷柜靠北。东山墙的上层门留给勘图楼高廊。"""
    s.floor(15, 6, 113, 26, 23, "floor")
    front = (15, 40, 114, 135)
    shell(s, front, 6, 12, top=2, openings={(x, 114): 5 for x in (26, 27, 28, 29)},
          windows={(x, z) for x in (17, 18, 19, 22, 23, 24, 31, 32, 33, 36, 37, 38) for z in (114, 135)}
          | {(x, z) for x in (15, 40) for z in (117, 118, 122, 123, 127, 128, 132, 133)},
          studs={(x, z) for x in (20, 25, 30, 35) for z in (114, 135)},
          sill=1, lights=("glazed", "crosslight", "glazed"), dado="plaster")
    shell(s, (16, 39, 114, 134), 14, 20, top=2.5, openings={},
          windows={(x, z) for x in (18, 19, 22, 23, 27, 28, 32, 33, 36, 37) for z in (114, 134)}
          | {(x, z) for x in (16, 39) for z in (117, 118, 122, 123, 127, 128, 131, 132)},
          studs={(x, z) for x in (20, 25, 30, 35) for z in (114, 134)},
          sill=2, lights=("glazed", "crosslight", "glazed"), dado="plaster")
    for x, z, _, _ in ring(17, 39, 115, 133):
        s.box(x, 22.5, z, 1, .5, 1, "wood_dark", "frame")
    return shell(s, (17, 39, 115, 133), 23, 29, top=.5, openings={(39, z): 4 for z in (122, 123, 124, 125)},
                 windows={(x, z) for x in (19, 20, 23, 24, 27, 28, 32, 33, 36, 37) for z in (115, 133)}
                 | {(x, z) for x in (17, 39) for z in (118, 119, 128, 129, 130)} | {(17, 123), (17, 124)},
                 studs={(x, z) for x in (21, 25, 30, 35) for z in (115, 133)},
                 sill=1, lights=("glazed", "crosslight", "glazed"), dado="plaster")



def workshop(s):
    """两台机床之间通到山侧门。落地斜撑只在两边，中央屋架由横梁承接。"""
    s.floor(128, 3, 68, 24, 24, "floor")
    seats = shell(s, (128, 151, 68, 91), 3, 11, top=1,
                  openings={(x, 68): 8 for x in range(129, 151) if x not in (135, 144)}
                  | {(x, 91): 5 for x in range(138, 142)},
                  piers={(135, 68), (144, 68)}, studs={(x, 91) for x in (133, 137, 142, 146)}
                  | {(x, z) for x in (128, 151) for z in (74, 80, 86)},
                  windows={(x, 91) for x in (130, 131, 132, 134, 135, 145, 148, 149)}
                  | {(x, z) for x in (128, 151) for z in (71, 72, 73, 76, 77, 78, 82, 83, 84, 88, 89)},
                  sill=2, lights=("glazed", "crosslight", "glazed"))
    s.box(128, 10, 69, 24, 1, 1, "wood_red", "frame")
    for x in (130, 143):
        s.kit.desk(x, 3, 88, 6, "pine")
        s.kit.put(x+1, 3, 89, "pine", "cabinet", 2)
    return seats


def ventilator(s):
    """风楼仅在长边开横窗，山墙落在主脊上。"""
    return shell(s, (131, 148, 76, 83), 16, 19, top=.75, openings={}, sill=2,
                 windows={(x, z) for x in (133, 134, 135, 138, 139, 140, 141, 144, 145, 146)
                          for z in (76, 83)}, studs={(x, z) for x in (136, 143) for z in (76, 83)},
                 lights=("crosslight",), dado="plaster")


def storage(s):
    """大门对着搬运通道。两翼沿墙放木箱和取用柜。"""
    s.floor(127, 3, 96, 27, 9, "floor")
    shell(s, (127, 153, 96, 104), 3, 8, top=.75, openings={(x, 96): 4 for x in range(138, 143)},
          studs={(x, z) for x in (132, 137, 143, 148) for z in (96, 104)},
          windows={(x, z) for x in (129, 130, 134, 135, 145, 146, 150, 151) for z in (96, 104)}
          | {(127, 100), (153, 100)}, sill=2, lights=("glazed", "crosslight"), dado="stone")
    for x in (129, 134, 144, 149):
        s.box(x, 3, 101, 3, 2, 2, "wood", "interior")
        s.box(x, 4, 101, 3, .1875, 2, "bronze_dark", "interior")
        for u in range(x, x+3):
            s.kit.put(u, 3, 100, "pine", "cabinet", 2)


def western_files(s):
    """西侧楼首层靠后存档，内梯在西侧。二层留出落脚平台，值事案朝窗。"""
    s.floor(43, 10, 151, 12, 21, "floor")
    shell(s, (43, 54, 151, 171), 10, 17, top=1.5,
          openings={(x, 151): 5 for x in (47, 48, 49, 50)},
          studs={(46, 151), (51, 151)} | {(x, z) for x in (43, 54) for z in (157, 164)},
          windows={(44, 151), (45, 151), (52, 151), (53, 151)}
          | {(x, z) for x in (43, 54) for z in (153, 155, 159, 161, 166, 168)},
          sill=3, lights=("sash_foot", "sash_top"))
    s.kit.shelf(52, 10, 170, 8, 3, "pine", 2)
    s.kit.desk(46, 19, 166, 5, "pine")
    s.kit.put(48, 19, 167, "pine", "chair", 2)
    s.box(45, 18.5, 164, 8, .5, 5, "floor", "floor")
    for x, z, _, _ in ring(44, 53, 152, 170):
        s.box(x, 18.5, z, 1, .5, 1, "wood_dark", "frame")
    return shell(s, (44, 53, 152, 170), 19, 24, top=1, openings={},
                 studs={(47, 152), (50, 152)} | {(x, z) for x in (44, 53) for z in (158, 164)},
                 windows={(x, z) for x in (45, 46, 48, 49, 51, 52) for z in (152, 170)}
                 | {(x, z) for x in (44, 53) for z in (155, 161, 167)},
                 sill=1, lights=("glazed", "crosslight", "glazed"), dado="plaster")


def eastern_guests(s):
    """来客内厅从背面入内。主案靠前，两侧设相向的条凳。"""
    s.floor(115, 10, 151, 11, 18, "floor")
    s.kit.desk(118, 10, 155, 5, "pine")
    s.kit.put(120, 10, 154, "pine", "chair")
    for z in (159, 160, 161):
        s.kit.put(117, 10, z, "cedar", "bench", 1)
        s.kit.put(123, 10, z, "cedar", "bench", 1)
    return shell(s, (115, 125, 151, 168), 10, 16, top=1,
                 openings={(x, 168): 5 for x in (119, 120, 121)},
                 windows={(x, 151) for x in (117, 118, 120, 122, 123)}
                 | {(117, 168), (123, 168)}
                 | {(x, z) for x in (115, 125) for z in (153, 154, 158, 159, 160, 164, 165, 166)},
                 studs={(119, 151), (121, 151)} | {(x, z) for x in (115, 125) for z in (156, 162)},
                 sill=1, lights=("sash_foot", "sash", "sash_top"), dado="plaster")



def guest_court(s):
    """听雨院一楼向街迎客，二楼朝水阁开门。楼梯贴东墙，栏杆在挑台最外沿。"""
    s.floor(129, 6, 114, 22, 13, "floor")
    shell(s, (129, 150, 114, 126), 6, 13, openings={(x, 114): 5 for x in range(138, 142)},
          studs={(x, z) for x in (133, 137, 142, 146) for z in (114, 126)}
          | {(129, 120), (150, 120)},
          windows={(x, z) for x in (131, 132, 134, 135, 136, 143, 144, 145, 147, 148) for z in (114, 126)}
          | {(x, z) for x in (129, 150) for z in (116, 117, 118, 122, 123, 124)},
          sill=1, lights=("sash_foot", "sash", "sash_top"), dado="plaster")
    s.kit.desk(133, 6, 122, 6, "pine")
    s.kit.put(136, 6, 123, "pine", "chair", 2)
    s.kit.desk(134, 14, 123, 6, "pine")
    s.kit.put(137, 14, 124, "pine", "chair", 2)
    for x in range(128, 152):
        s.kit.put(x, 14, 112, "pine", "rail")
    return shell(s, (130, 149, 115, 125), 14, 20, top=.75,
                 openings={(x, 125): 5 for x in range(138, 142)},
                 studs={(x, z) for x in (136, 143) for z in (115, 125)},
                 windows={(x, 115) for x in (132, 133, 134, 135, 138, 139, 140, 141, 144, 145, 146, 147)}
                 | {(x, 125) for x in (132, 133, 134, 145, 146, 147)}
                 | {(x, z) for x in (130, 149) for z in (117, 118, 121, 122, 123)},
                 sill=1, lights=("sash_foot", "sash", "sash_top"), dado="plaster")


def water_walk(s):
    """入水一截为实心木桩。长廊折向八角亭处只在外沿立柱。"""
    for x, z in ((128, 128), (131, 128), (128, 134), (131, 134), (128, 140), (131, 140),
                 (128, 146), (131, 146), (128, 152), (131, 152), (128, 158),
                 (134, 155), (134, 158), (138, 158)):
        s.box(x+.3125, 5, z+.3125, .375, 2, .375, "wood_dark", "frame")
        for y in (7, 8):
            s.kit.put(x, y, z, "pine", "post")
        s.kit.put(x, 9, z, "pine", "joint")
        s.box(x+.25, 10, z+.25, .5, 1, .5, "wood_dark", "frame")


def pavilion(s):
    """亭身沿八边放柱，西南两段留作入口。下段栏杆与柱脚共格，上段用通用柱身。"""
    posts = [(147, 153), (144, 156), (141, 156), (138, 152),
             (138, 150), (141, 147), (144, 147), (147, 150)]
    for i, (x, z) in enumerate(posts):
        s.box(x+.125, 6.8, z+.125, .75, .375, .75, "carved", "frame")
        s.box(x+.3125, 7.125, z+.3125, .375, .875, .375, "wood_dark", "frame")
        for y in (8, 9, 10):
            s.kit.put(x, y, z, "pine", "post")
        s.kit.put(x, 11, z, "pine", "joint", i//2)
        s.box(x+.25, 12, z+.25, .5, .5, .5, "wood_dark", "frame")
    # 三面直栏坐在沿板上。栏片旋转一次就能用在东边，两头短枋接到柱心。
    for z in (147, 156):
        s.box(142, 6.8125, z+.3125, 2, .1875, .375, "wood_dark", "frame")
        for x in (142, 143):
            s.kit.put(x, 7, z, "pine", "rail")
    s.box(147.3125, 6.8125, 151, .375, .1875, 2, "wood_dark", "frame")
    for z in (151, 152):
        s.kit.put(147, 7, z, "pine", "rail", 1)
    for y, thickness in ((7.1875, .125), (7.75, .25)):
        for z in (147, 156):
            for x in (141.6875, 144):
                s.box(x, y, z+.5-thickness/2, .3125, .125, thickness, "wood_red", "frame")
        for z in (150.6875, 153):
            s.box(147.5-thickness/2, y, z, thickness, .125, .3125, "wood_red", "frame")
        # 三道斜边只在水平面内转向。保持横木顶面水平，避免斜剖方木产生碎片。
        for x, z, yaw in ((146, 155, 45), (140, 149, 45), (146, 149, -45)):
            s.box(x-2, y, z-thickness/2, 4, .125, thickness, "wood_red", "frame", yaw)
    s.box(140, 6.8, 150, 6, .2, 4, "floor", "floor")
    s.kit.desk(141, 7, 151, 4, "pine")
    s.kit.put(142, 7, 153, "pine", "chair", 2)
