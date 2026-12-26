"""两座瞭望塔。木石两种折梯分别连接转台和顶层洞口。"""
from tools.architecture_kit.drawing import ring

from .geometry import Model


def snow_watch_tower():
    m = Model(13, 12, 31)

    def land(x, z):
        if z <= 1 and x <= 2:
            return 2
        if x == 0 and z < 8 or z == 0 or x == 12 and z < 5:
            return 1
        return 0

    m.ground("snow", land, bottom=-3)
    f = m.frame
    m.fill(2, 0, 2, 11, 1, 10, "frost_stone")
    for x in (5, 6, 7):
        m.cell(x, 0, 10, "pave_light")
        f.put(x, 0, 11, "dressed", "stair")
    for x in (4, 8):
        f.put(x, 0, 10, "slate", "coping")
    # 一层用整面冻岩承重，只在楼梯两侧开窄窗。留出三格宽门洞。
    for x, z, turn, corner in ring(2, 10, 2, 9):
        if z == 9 and 5 <= x <= 7:
            if x != 6:
                f.put(x, 3, z, "dressed", "soffit", 3 if x == 5 else 1)
            f.put(x, 4, z, "slate", "arch" if x == 6 else "band")
            continue
        for y in (1, 2, 3):
            if z == 5 and y == 3:
                f.put(x, y, z, "slate", "slit", turn)
            else:
                m.cell(x, y, z, "frost_stone")
        f.put(x, 4, z, "slate", "band", turn)

    # 面朝后墙上四级，横过转台再从东边折回。楼板洞口避开第二段梯子。
    f.flight(4, 1, 7, 4, 2, "oak")
    for x in range(3, 10):
        f.put(x, 4, 3, "pine", "deck")
    f.put(6, 5, 4, "pine", "rail")
    f.flight(8, 5, 4, 4, 2, "oak", 2)
    for x, z, turn, corner in ring(2, 10, 2, 9):
        if corner:
            f.column(x, z, 5, 7, "pine")
        else:
            f.put(x, 5, z, "pine", "panel", turn)
            f.put(x, 6, z, "pine", "lattice", turn)
            f.put(x, 7, z, "pine", "lattice", turn)
    for x in range(2, 11):
        for z in range(2, 10):
            if x not in (7, 8) or z not in range(4, 8):
                f.put(x, 8, z, "pine", "deck", 1)
    for z in (4, 5, 6, 7):
        f.put(6, 9, z, "pine", "rail", 1)
        f.put(9, 9, z, "pine", "rail", 1)
    for x in (7, 8):
        f.put(x, 9, 3, "pine", "rail")
    for x in (3, 4, 5):
        f.put(x, 9, 3, "cedar", "bench")
    posts = {(2, 2), (10, 2), (2, 8), (10, 8)}
    for x, z in sorted(posts):
        f.column(x, z, 9, 12, "pine")
    for x, z, turn, _ in ring(2, 10, 2, 9):
        if (x, z) not in posts:
            f.put(x, 9, z, "pine", "rail", turn)
    for x in (2, 10):
        for z in range(3, 8):
            f.put(x, 12, z, "pine", "beam", 1)
    f.gable(1, 5, 11, 14, 5, 5, "winter_tile", wood="pine", supports=posts,
            snow={(2, 3), (2, 4), (3, 3), (4, 3), (9, 7), (9, 8), (10, 7), (10, 8), (10, 9)})
    for x in (3, 9):
        f.put(x, 11, 10, "lantern", "lamp")
    for x, z in ((0, 9), (2, 11), (11, 7), (12, 2)):
        f.put(x, land(x, z), z, "slate", "rock", x % 4)
    m.pin("拱门进塔", 6.55, 3.56, 9.34)
    m.pin("楼梯转台", 6.72, 5.91, 3.62)
    m.pin("楼顶回望官道", 5.78, 9.83, 9.19)
    m.fix("spruce_sign[rotation=0]", 10, 0, 10, "guide")
    m.approach(6.55, .5, 11.64)
    return m


def red_wind_tower():
    m = Model(14, 13, 32)

    def land(x, z):
        if x <= 1 and z <= 1:
            return 2
        if x < 3 and z < 2 or x < 2 and z < 5 or x > 11 and z < 4:
            return 1
        return 0

    m.ground("red_dune", land, bottom=-3)
    f = m.frame
    for x in range(2, 12):
        for z in range(2, 11):
            m.cell(x, 0, z, "red_rock" if x in (2, 11) or z in (2, 10) else "wind_sill")
    for x in range(5, 9):
        m.cell(x, 0, 11, "wind_sill")
        f.put(x, 0, 12, "sandstone", "stair")
    # 下层收去四角，南面的两片拱石朝门洞相对。腰线出挑一格，上层跟着楼梯收窄。
    for x, z, turn, corner in ring(2, 11, 2, 10, mitred=True):
        for y in range(1, 4):
            if corner:
                f.put(x, y, z, "canyon", "bevel", turn)
            elif z == 10 and 5 <= x <= 8:
                if y == 3 and x in (5, 8):
                    f.put(x, y, z, "sandstone", "soffit", 3 if x == 5 else 1)
            elif z == 6 and y == 3:
                f.put(x, y, z, "sandstone", "slit", turn)
            elif z == 10 and x in (4, 9):
                m.cell(x, y, z, "fired_clay")
            else:
                m.cell(x, y, z, "dune_stone")
        f.put(x, 4, z, "sandstone", "cornice", turn)
    for x, z, turn, _ in ring(3, 10, 2, 10):
        if z not in (2, 10):
            m.cell(x, 4, z, "dune_stone")
        m.cell(x, 5, z, "dune_stone")
        if z in (2, 10) and x in (4, 6, 7, 9) or x in (3, 10) and z in (4, 6, 8):
            f.put(x, 6, z, "sandstone", "slit", turn)
            f.put(x, 7, z, "sandstone", "slit", turn)
        else:
            m.fill(x, 6, z, x+1, 8, z+1, "dune_stone")

    f.flight(4, 1, 7, 4, 2, "sandstone")
    for x in range(4, 10):
        f.put(x, 4, 3, "sandstone", "base")
    for x in (6, 7):
        f.put(x, 5, 4, "canyon", "rail")
    f.flight(9, 5, 4, 4, 2, "sandstone", 2)
    for x in range(3, 11):
        for z in range(2, 11):
            if x not in (8, 9) or z not in range(4, 8):
                if z in (2, 10) or x in (3, 10):
                    f.put(x, 8, z, "sandstone", "band")
                else:
                    m.cell(x, 8, z, "wind_sill")
    for z in (4, 5, 6, 7):
        f.put(7, 9, z, "canyon", "rail", 1)
    # 挡风座背后的长窗与塔门共用起券的石料，上面一条红色贯枋。
    for x in range(3, 11):
        if x in (3, 4, 9, 10):
            m.fill(x, 9, 2, x+1, 12, 3, "dune_stone")
        else:
            f.put(x, 9, 2, "sandstone", "band")
            if x in (5, 8):
                f.put(x, 11, 2, "sandstone", "soffit", 3 if x == 5 else 1)
        f.put(x, 12, 2, "canyon", "through" if x in (4, 9) else "beam")
        if x in (4, 9):
            f.put(x, 13, 2, "sandstone", "coping")
        if x in (5, 6, 7):
            f.put(x, 9, 3, "sandstone", "bench")
    for x in (3, 10):
        for z in (3, 4):
            m.fill(x, 9, z, x+1, 15-z, z+1, "dune_stone")
            f.put(x, 15-z, z, "sandstone", "coping")
        for z in range(5, 10):
            f.put(x, 9, z, "sandstone" if z % 2 else "canyon", "finial" if z % 2 else "rail", 1)
    for x in range(3, 11):
        if x in (3, 5, 8, 10):
            f.put(x, 9, 10, "sandstone", "finial")
        else:
            f.put(x, 9, 10, "canyon", "rail")
    for x, z in ((1, 4), (2, 11), (12, 6), (13, 2), (12, 1)):
        f.put(x, land(x, z), z, "canyon", "rock", z % 4)
    m.pin("砂岩拱门", 7.0, 3.39, 10.46)
    m.pin("楼梯转台", 7.15, 5.89, 3.81)
    m.pin("俯看风槽的顶台", 6.23, 10.25, 9.65)
    m.approach(7.0, .5, 12.67)
    return m
