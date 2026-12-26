"""天枢总阁五层。数值为作者图纸上的开间位置，标高、挑檐和楼梯井由总阁原图给出。"""
from tools.architecture_kit import ring
from .joinery import shell


def registry(s, bounds, y, cap):
    """八州总图前后通行。夹廊另设高四格的东门。"""
    doors = {(x, z): 9 for x in range(80, 88) for z in (132, 173)}
    doors.update({(110, z): 8 for z in (151, 152, 153, 154)})
    for z in (151, 152, 153, 154):
        s.box(110, y, z, 1, 4, 1, "wood_dark", "wall")
    front = (60, 61, 62, 63, 64, 65, 66, 71, 72, 73, 74, 75, 76, 77,
             90, 91, 92, 93, 94, 95, 96, 101, 102, 103, 104, 105, 106, 107)
    windows = {(x, z) for x in front for z in (132, 173)}
    windows.update((57, z) for z in (135, 136, 137, 138, 143, 144, 145, 146, 151, 152,
                                     153, 154, 159, 160, 161, 162, 167, 168, 169, 170))
    windows.update((110, z) for z in (135, 136, 137, 138, 141, 142, 143, 165, 166, 167, 168))
    shell(s, bounds, y, cap, top=1.5, openings=doors, windows=windows,
          studs={(x, z) for x in (68, 79, 88, 99) for z in (132, 173)}
          | {(x, z) for x in (57, 110) for z in (140, 148, 156, 164)},
          sill=2, lights=("glazed", "glazed", "crosslight", "glazed", "glazed"), wood="lacquer")
    for x in (68, 99):
        for z in (138, 151, 165):
            s.kit.put(x, y, z, "lacquer", "plinth")
            s.box(x, y+1, z, 1, 11, 1, "wood_red", "frame")
            s.kit.put(x, y+12, z, "lacquer", "corbel")
        s.box(x, y+13, 136, 1, 1, 31, "wood_dark", "frame")
    for z in (138, 165):
        s.box(68, y+13, z, 32, 1, 1, "wood_red", "frame")
    for x in (62, 98):
        s.kit.desk(x, y, 140, 7, "pine")
        s.kit.put(x+3, y, 141, "pine", "chair", 2)
    for left, z in ((60, 147), (98, 158)):
        for x in range(left, left+10):
            if x in (left, left+5, left+9):
                s.kit.column(x, z, y, y+2, "pine")
            else:
                s.kit.put(x, y, z, "pine", "panel")
                s.kit.put(x, y+1, z, "pine", "lattice")
                s.kit.put(x, y+2, z, "pine", "lattice")


def clerks(s, bounds, y, cap):
    """二层的西墙有一道内门直通值事房，门外仍是原来的挑梁。"""
    doors = {(x, 135): 7 for x in range(80, 88)}
    doors.update({(60, z): 6 for z in range(150, 156)})
    windows = {(x, z) for x in (*range(62, 68), *range(72, 78), *range(90, 96), *range(100, 106))
               for z in (135, 170)}
    windows.update((x, 170) for x in range(81, 87))
    windows.update((x, z) for x in (60, 107) for z in (137, 138, 139, 141, 142, 143, 160, 161, 162, 165, 166, 167))
    windows.update((107, z) for z in (147, 148, 149, 153, 154, 155))
    shell(s, bounds, y, cap, top=1.5, openings=doors, windows=windows,
          studs={(x, z) for x in (69, 79, 88, 98) for z in (135, 170)}
          | {(x, z) for x in (60, 107) for z in (145, 158, 164)},
          sill=2, lights=("glazed", "crosslight", "glazed", "glazed"), dado="plaster", wood="lacquer")
    for x, z in ((63, 139), (83, 139), (93, 154), (63, 163)):
        s.kit.desk(x, y, z, 7, "pine")
        s.kit.put(x+3, y, z+1, "pine", "chair", 2)


def strongroom(s, bounds, y, cap):
    """封存层不设外门。高窗避开书架，朝南保留铜印。"""
    groups = (66, 67, 68, 74, 75, 76, 82, 83, 84, 91, 92, 93, 99, 100, 101)
    shell(s, bounds, y, cap, top=1.5, openings={},
          windows={(x, z) for x in groups for z in (137, 168)}
          | {(x, z) for x in (63, 104) for z in (140, 141, 146, 147, 152, 153, 158, 159, 164, 165)},
          studs={(x, z) for x in (71, 79, 88, 96) for z in (137, 168)}
          | {(x, z) for x in (63, 104) for z in (144, 150, 156, 162)},
          sill=5, lights=("sash_foot", "sash_top"), dado="plaster")
    s.box(64, y+8, 136.75, 40, 1.5, .25, "bronze_dark", "detail")
    s.seal(84, y+8.75, 136.75, .68)


def meeting(s, bounds, y, cap):
    """议事层只在正面和东抱厦开门，圆案周围用成对的靠椅。"""
    doors = {(x, 140): 8 for x in range(79, 89)}
    doors.update({(101, z): 6 for z in range(150, 154)})
    windows = {(x, 140) for x in (*range(68, 77), *range(91, 100))}
    windows.update((x, 165) for x in (68, 69, 70, 73, 74, 75, 78, 79, 80, 98, 99))
    windows.update((66, z) for z in (142, 143, 144, 147, 148, 149, 152, 153, 154, 158, 159, 160, 161, 162))
    windows.update((101, z) for z in (141, 142, 158, 159, 160, 161, 162))
    shell(s, bounds, y, cap, top=1.5, openings=doors, windows=windows,
          studs={(78, 140), (89, 140), (66, 146), (66, 151), (66, 156), (101, 156)},
          sill=2, lights=("glazed", "glazed", "crosslight", "glazed"), dado="plaster", wood="lacquer")
    for x in (85, 89):
        s.kit.put(x, y, 143, "pine", "chair")
        s.kit.put(x, y, 154, "pine", "chair", 2)
    for z in (147, 151):
        s.kit.put(81, y, z, "pine", "chair", 3)
        s.kit.put(92, y, z, "pine", "chair", 1)
    s.kit.desk(69, y, 141, 6, "pine")
    s.kit.put(72, y, 142, "pine", "chair", 2)


def study(s, bounds, y, cap):
    """顶层由四面柱廊围住独立书房。西侧楼梯口与入口隔开两格。"""
    posts = {(x, z) for x in (70, 79, 88, 97) for z in (142, 163)}
    posts.update((x, z) for x in (70, 97) for z in (149, 156))
    for x, z, turn, _ in ring(*bounds):
        if (x, z) in posts:
            s.kit.pier(x, z, y, cap-1, "lacquer", turn)
        elif z != 142:
            s.kit.put(x, y, z, "lacquer", "rail", turn)
        s.box(x, cap, z, 1, 1.75, 1, "wood_dark", "frame")
    shell(s, (81, 92, 154, 162), y, y+5, openings={(x, 154): 4 for x in range(85, 89)},
          windows={(82, 154), (83, 154), (90, 154), (91, 154), (81, 157), (81, 159), (92, 157), (92, 159)},
          studs={(84, 154), (89, 154)}, sill=1, lights=("sash_foot", "sash", "sash_top"), dado="plaster")
    s.kit.desk(84, y, 159, 6, "pine")
    s.kit.put(87, y, 158, "pine", "chair")


def storey(s, index, level):
    x0 = 84 - level["width"]//2
    z0 = 153 - level["depth"]//2
    bounds = x0, x0+level["width"]-1, z0, 153+level["depth"]//2-1
    (registry, clerks, strongroom, meeting, study)[index](s, bounds, level["y"], level["y"]+level["height"]-1)


def portico(s):
    for x in (61, 72, 95, 106):
        s.box(x, 9.9375, 127, 1, .0625, 1, "stone", "frame")
        s.kit.put(x, 10, 127, "lacquer", "plinth")
        s.box(x, 11, 127, 1, 6, 1, "wood_red", "frame")
        s.kit.put(x, 17, 127, "lacquer", "corbel")
        s.box(x, 18, 127, 1, 1.5, 1, "wood_dark", "frame")
    s.box(61, 18, 127, 46, .75, 1, "wood_red", "frame")


def west_annex(s):
    s.floor(50, 25, 145, 12, 14, "floor")
    shell(s, (51, 60, 146, 157), 25, 30, top=1.25,
          openings={(x, 146): 4 for x in (54, 55, 56, 57)},
          clear={(60, z) for z in range(146, 158)},
          windows={(52, 146), (58, 146), (51, 149), (51, 150), (51, 153), (51, 154),
                   (53, 157), (54, 157), (56, 157), (57, 157)},
          sill=1, lights=("glazed", "crosslight", "glazed"), dado="plaster")
    s.kit.desk(53, 25, 155, 4, "pine")
    s.kit.put(55, 25, 156, "pine", "chair", 2)


def east_annex(s):
    s.floor(99, 51, 145, 11, 10, "floor")
    shell(s, (101, 108, 146, 153), 51, 56, top=.5,
          openings={(104, 146): 4, (105, 146): 4},
          clear={(101, z) for z in range(146, 154)},
          windows={(102, 146), (107, 146), (108, 148), (108, 149), (108, 150), (104, 153), (105, 153)},
          sill=1, lights=("glazed", "crosslight", "glazed"), dado="plaster")
    for x in (102, 107):
        s.kit.put(x, 51, 149, "pine", "chair", 3 if x == 102 else 1)
