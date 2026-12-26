"""松崖浮屠与石莲浮屠。"""
from tools.architecture_kit.drawing import eave_ring, ring, skirt

from .geometry import Model


def timber_storey(m, y, radius, *, door=False, view=False):
    """朱柱之间的白灰夹壁与通风木格。首层门和三层望口都朝南。"""
    f = m.frame
    for x, z, turn, corner in ring(7-radius, 7+radius, 7-radius, 7+radius):
        if corner:
            f.column(x, z, y, y+2, "lacquer")
        elif z == 7+radius and 6 <= x <= 8 and (door or view):
            if view:
                f.put(x, y, z, "lacquer", "rail")
            f.put(x, y+2, z, "lacquer", "beam")
        else:
            f.put(x, y, z, "lacquer", "panel", turn)
            if x == 7 or z == 7:
                f.put(x, y+1, z, "lacquer", "lattice", turn)
            else:
                f.put(x, y+1, z, "plaster", "framed", turn)
            f.put(x, y+2, z, "plaster", "framed", turn)


def wood_pagoda():
    m = Model(16, 16, 33)

    def land(x, z):
        if x <= 1 and z <= 3:
            return 2
        if z <= 1 or x <= 1 and z <= 7 or x >= 14 and z <= 3 or x >= 13 and z >= 13:
            return 1
        return 0

    m.ground("cliff", land, bottom=-3)
    m.native_tree(13, 13, "lingyue_1")
    f = m.frame
    for z in range(2, 13):
        cut = max(0, abs(z-7)-3)
        m.fill(2+cut, 0, z, 13-cut, 1, z+1, "pagoda_stone")
    for x in (6, 7, 8):
        m.cell(x, 0, 13, "pagoda_stone")
        f.put(x, 0, 14, "dressed", "stair")
    for x in (5, 9):
        f.put(x, 0, 13, "dressed", "coping")
    for x, z in ((0, 1), (1, 6), (0, 8), (14, 1), (14, 9), (15, 10)):
        f.put(x, land(x, z), z, "slate", "rock", z % 4)

    # 第一檐越过入口，二、三层的梯井分别留在西边和东边。
    timber_storey(m, 1, 4, door=True)
    skirt(f, 2, 12, 2, 12, 4, "rain_tile")
    f.flight(5, 1, 9, 4, 2, "oak")
    for x in range(4, 11):
        for z in range(4, 11):
            if x not in (5, 6) or z not in range(6, 10):
                f.put(x, 4, z, "oak", "deck")
    for x in (3, 11):
        f.put(x, 3, 12, "lantern", "lamp")
    timber_storey(m, 5, 3)
    eave_ring(f, 3, 11, 3, 11, 8, "rain_tile")
    f.flight(9, 5, 6, 4, 2, "oak", 2)
    for x in range(4, 11):
        for z in range(4, 11):
            if x not in (8, 9) or z not in range(6, 10):
                f.put(x, 8, z, "oak", "deck", 1)
    timber_storey(m, 9, 3, view=True)
    for z in (6, 7, 8):
        f.put(7, 5, z, "lacquer", "rail", 1)
        f.put(7, 9, z, "lacquer", "rail", 1)

    # 上两层只收分塔身，三层以上不再留洞。
    for y, extent in ((12, 4), (16, 3), (20, 2)):
        skirt(f, 7-extent, 7+extent, 7-extent, 7+extent, y, "rain_tile")
        for x in range(9-extent, 6+extent):
            for z in range(9-extent, 6+extent):
                f.put(x, y, z, "oak", "deck")
    timber_storey(m, 13, 2)
    timber_storey(m, 17, 1)
    f.put(7, 21, 7, "brass", "spindle")
    f.put(7, 22, 7, "brass", "crown")
    m.pin("上塔的石阶", 7.75, 1.62, 13.73)
    m.pin("二层折返处", 6.92, 6.27, 5.0)
    m.pin("三层望瀑口", 7.63, 10.0, 10.15)
    m.marks["waterfall_view"] = [7, 10, 10]
    m.approach(7.75, .50, 14.64)
    return m


def stone_pagoda():
    m = Model(16, 13, 34)

    def land(x, z):
        if x <= 1 and z <= 1:
            return 2
        if z <= 1 or x >= 11 and z <= 3 or x <= 1 and z <= 5:
            return 1
        return 0

    m.ground("ochre", land, bottom=-3)
    m.native_tree(13, 2, "donghuang_1")
    f = m.frame
    for z in range(1, 12):
        cut = max(0, abs(6-z)-3)
        m.fill(1+cut, 0, z, 12-cut, 1, z+1, "lotus_carve")
    for x in (5, 6, 7):
        f.put(x, 0, 12, "dressed", "stair")
    for x in (3, 9):
        m.fix("lantern[hanging=false,waterlogged=false]", x, 1, 10)
    for x, z in ((0, 1), (0, 9), (14, 7), (13, 11)):
        f.put(x, land(x, z), z, "canyon", "rock", z % 4)

    # 南面凿进一格安莲座。龛外起券，山面只留两条竖向窗缝。
    m.fill(4, 1, 4, 9, 5, 9, "lotus_stone")
    for x, z, turn, corner in ring(3, 9, 3, 9, mitred=True):
        if z == 9 and x in (5, 6, 7):
            f.put(x, 1, z, "lotus", "band")
            if x == 6:
                f.put(x, 2, z, "lotus", "lotus")
                f.put(x, 4, z, "lotus", "arch")
            else:
                f.put(x, 3, z, "lotus", "soffit", 3 if x == 5 else 1)
                m.cell(x, 4, z, "lotus_stone")
            continue
        for y in range(1, 5):
            if corner:
                f.put(x, y, z, "lotus", "bevel", turn)
            elif z == 6 and y in (2, 3):
                f.put(x, y, z, "lotus", "slit", turn)
            else:
                m.cell(x, y, z, "lotus_stone")

    # 七道密檐每隔一格半错开。同一截面靠上、下两种放法紧贴塔芯。
    for low, top, radius in ((5, 7, 3), (7, 12, 2), (12, 15, 1)):
        for x in range(6-radius, 7+radius):
            for z in range(6-radius, 7+radius):
                for y in range(low, top):
                    if x == 6 and z == 6+radius and y in (5, 7, 8, 10, 12, 13):
                        f.put(x, y, z, "lotus", "niche")
                    else:
                        m.cell(x, y, z, "lotus_stone")
    for y, extent, cut in ((5, 4, "ledge"), (6, 4, "high_ledge"),
                           (8, 3, "ledge"), (9, 3, "high_ledge"), (11, 3, "ledge"),
                           (12, 2, "high_ledge"), (14, 2, "ledge")):
        for x, z, turn, corner in ring(6-extent, 6+extent, 6-extent, 6+extent, mitred=True):
            if corner:
                f.put(x, y, z, "lotus", "mitre" if cut == "ledge" else "high_mitre", turn)
            else:
                f.put(x, y, z, "lotus", cut, turn)
    for x, z, turn, _ in ring(5, 7, 5, 7):
        f.put(x, 15, z, "lotus", "ledge", turn)
    f.put(6, 15, 6, "lotus", "lotus")
    f.put(6, 16, 6, "lotus", "spindle")
    f.put(6, 17, 6, "lotus", "crown")
    m.pin("莲座龛", 6.5, 2.83, 9.60)
    m.pin("绕塔的石台", 10.90, 1.2, 6.45)
    m.pin("莲形塔刹", 6.5, 17.8, 6.0)
    m.approach(6.5, .50, 12.67)
    return m
