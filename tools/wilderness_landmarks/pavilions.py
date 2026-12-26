"""临瀑听雨亭与松台观云亭。"""
from tools.architecture_kit.drawing import ring, skirt

from .geometry import Model


def rain_pavilion():
    m=Model(13,12,7)
    def surface(x,z):
        if x<3:
            if z<2: return 4 if x==0 else 3
            if z<4: return 2
            if z<6: return 1
            if z<11: return -1
        if z<2 and x<6: return 1
        return 0
    m.ground("cliff",surface,bottom=-3)
    m.fill(0,3,0,2,4,2,"slate",alternate="mossstone")
    m.fill(0,1,2,1,3,5,"slate",alternate="mossstone")
    m.fill(2,0,4,3,2,6,"slate",alternate="mossstone")
    m.fill(0,-1,8,1,1,10,"mossstone",alternate="slate")
    # 泉眼藏在顶岩下，水沿一格宽的石槽跌两级落进潭里。水位写成游戏里流稳后的样子。
    m.clear(1,2,1,2,3,2)
    m.clear(1,1,2,2,2,4)
    m.clear(1,0,4,2,1,6)
    for y,z,level in ((2,1,0),(2,2,1),(1,2,8),(1,3,1),(1,4,2),(0,4,8),(0,5,1),(0,6,2)):
        m.stream(1,y,z,level)
    m.water(0,6,3,11,-1,0)

    # 抬高铺石完成面到箱底。临潭侧不再在半块地板上切柱脚。
    m.fill(3, 0, 2, 12, 1, 9, "mossstone", alternate="slate")
    m.fill(3, 1, 2, 12, 2, 9, "pave_light")
    m.fill(6, 0, 9, 9, 1, 11, "pave_light")
    frame = m.frame
    for x in range(6, 9):
        frame.put(x, 0, 11, "dressed", "half")
        frame.put(x, 1, 9, "dressed", "stair")
    for x in (5, 9):
        for z in (9, 10):
            m.cell(x, 0, z, "dressed")
            frame.put(x, 1, z, "dressed", "coping")
        frame.put(x, 2, 8, "cedar", "rail")

    # 正脊沿溪，长檐压在落水链上方，端头挑出两格。
    supports = ((4, 3), (4, 8), (10, 3), (10, 8))
    frame.gable(7, 1, 10, 6, 5, 5, "rain_tile", turn=1, supports=supports)
    for x, z in supports:
        frame.column(x, z, 2, 4)
    for z in (3, 8):
        for x in range(5, 10):
            frame.put(x, 4, z, "cedar", "lintel" if x in (5, 9) else "beam")
        for x in (5, 9):
            frame.put(x, 3, z, "lantern", "lamp")
    for x in range(4, 11):
        frame.put(x, 2, 2, "cedar", "rail")
    for x in range(5, 10):
        frame.put(x, 2, 3, "cedar", "bench")
    for x in (3, 11):
        for z in range(3, 9):
            frame.put(x, 2, z, "cedar", "rail", 1)
    m.fix("water_cauldron[level=3]", 2, 2, 5)
    m.fix("chain[axis=y,waterlogged=false]", 2, 3, 5)
    m.pin("瀑布一侧的长檐", 2.5, 4.5, 7.5)
    m.pin("沿岩纳凉的长凳", 6.5, 2.5, 3.5)
    m.pin("亭外的小落水", 1.87, 2.39, 3.4)
    m.approach(7.53, .5, 11.67)
    return m


def cloud_pavilion():
    m = Model(15, 14, 28)

    def surface(x, z):
        if x <= 2 and z < 7 or z == 0 and x < 8:
            return 1
        if x > 11 and z > 10 and x+z > 24:
            return -1
        return 0

    m.ground("pine", surface, bottom=-3)
    m.native_tree(2, 2, "donghai_4")
    f = m.frame
    # 切去台基四角，西边另挑出一方树下石桌。正中敞开，视线穿过前后柱列。
    for z, left, right in ((2, 6, 10), (3, 5, 11), (4, 2, 12), (5, 2, 12),
                           (6, 2, 12), (7, 2, 12), (8, 4, 12), (9, 4, 12),
                           (10, 5, 11), (11, 6, 10)):
        for x in range(left, right+1):
            m.cell(x, 0, z, "dressed")
            m.cell(x, 1, z, "pave_light")
    for x in (7, 8, 9):
        f.put(x, 0, 13, "dressed", "stair")
        m.cell(x, 0, 12, "dressed")
        f.put(x, 1, 12, "dressed", "stair")
    for x in (6, 10):
        f.put(x, 0, 13, "dressed", "coping")
        m.cell(x, 0, 12, "dressed")
        f.put(x, 1, 12, "dressed", "coping")
        for z in (2, 10):
            f.column(x, z, 2, 4, "lacquer")
    for x in (4, 12):
        for z in (4, 8):
            f.column(x, z, 2, 4, "lacquer")
        for z in (5, 6, 7):
            f.put(x, 4, z, "lacquer", "beam", 1)
            if x == 12:
                f.put(x, 2, z, "dressed", "parapet", 1)
    for x in (7, 8, 9):
        for z in (2, 10):
            f.put(x, 4, z, "lacquer", "beam")
        f.put(x, 2, 2, "dressed", "parapet")
        f.put(x, 2, 3, "cedar", "bench")
    for z in range(4, 8):
        f.put(2, 2, z, "dressed", "parapet", 1)
    f.put(3, 2, 5, "dressed", "table")
    f.put(3, 2, 6, "dressed", "bench")
    f.put(4, 2, 5, "dressed", "bench", 1)
    for x in (4, 12):
        f.put(x, 4, 9, "lacquer", "lintel", 1)
        f.put(x, 3, 9, "lantern", "lamp")

    skirt(f, 3, 13, 1, 11, 5, "ink_tile")
    for x in range(5, 12):
        for z in range(3, 10):
            f.put(x, 5, z, "ink_tile", "deck")
    for x, z, turn, corner in ring(6, 10, 4, 8):
        f.put(x, 6, z, "lacquer", "post" if corner else "lattice", turn)
    skirt(f, 5, 11, 3, 9, 7, "ink_tile")
    for x, z, turn, _ in ring(7, 9, 5, 7):
        f.put(x, 7, z, "ink_tile", "deck")
        f.put(x, 8, z, "ink_tile", "lower", turn)
    f.put(8, 7, 6, "ink_tile", "deck")
    f.put(8, 8, 6, "ink_tile", "foot")
    f.put(8, 9, 6, "ink_tile", "crown")
    for x, z in ((0, 7), (3, 8), (11, 13), (13, 12), (14, 7)):
        f.put(x, surface(x, z), z, "slate", "rock", z % 4)
    m.pin("重檐之间的木格", 9.65, 6.5, 8.3)
    m.pin("松下石桌", 3.35, 2.45, 5.76)
    m.pin("向谷面敞开的停望处", 8.89, 2.25, 9.18)
    m.approach(8.53, .5, 13.65)
    return m
