"""风雨廊桥和官道上的州界碑亭。"""
from tools.architecture_kit.drawing import ring as frame_ring, skirt

from .frontier import grow
from .geometry import Model


def covered_bridge():
    """桥下保留三排承重墩和伸到河心的分水尖，桥上两廊夹一座三重檐亭。"""
    m = Model(16, 12, 65)

    def bed(x, z):
        if x < 3 or x > 12:
            return 1
        return -1 if x in (3, 12) else (-2 if x in (4, 11) else -3)

    m.ground("rainforest", bed, bottom=-4)
    m.water(3, 0, 13, 12, -3, 0)
    frame = m.frame
    for x in (2, 3, 12, 13):
        m.fill(x, -3, 3, x+1, 1, 9, "slate")
    m.fill(7, -3, 1, 9, 1, 11, "slate")
    for x in (7, 8):
        for z in (1, 2, 10):
            frame.put(x, 1, z, "slate", "coping")
    for x in range(2, 14):
        for z in range(3, 10):
            frame.put(x, 1, z, "cedar", "joint" if (x, 0, z) in m.cells else "beam")
            if x not in (2, 13) or z not in (5, 6, 7):
                frame.put(x, 2, z, "cedar", "deck")
        frame.put(x, 2, 2, "rain_tile", "eave", 2)
        frame.put(x, 2, 10, "rain_tile", "eave")
    for z in (5, 6, 7):
        for x, step, turn in ((0, 1, 1), (15, -1, 3)):
            frame.put(x, 1, z, "dressed", "half")
            m.cell(x+step, 1, z, "dressed")
            frame.put(x+2*step, 2, z, "dressed", "stair", turn)

    for z in (3, 9):
        for x in range(1, 15):
            if x in (2, 4, 12, 13):
                frame.column(x, z, 3, 5)
                continue
            if x not in (1, 14):
                frame.put(x, 3, z, "cedar", "rail")
            if x in (3, 6, 10):
                frame.put(x, 5, z, "cedar", "lintel")
                frame.put(x, 4, z, "lantern", "lamp")
            else:
                frame.put(x, 5, z, "cedar", "beam")
    for x in (5, 11):
        frame.column(x, 8, 3, 5, "lacquer")
    # 箱子在南侧长凳右端。中线整条留空，北侧茶案两边各一张凳。
    for x in range(6, 10):
        frame.put(x, 3, 8, "cedar", "bench")
    frame.put(6, 3, 4, "oak", "table")
    for x in (5, 7):
        frame.put(x, 3, 4, "oak", "bench", 1)

    for start, length, end in ((0, 4, 3), (13, 3, 13)):
        frame.gable(start, 6, length, 7, 3, 3, "rain_tile", supports={(end, 5), (end, 7)})
        for z in (5, 7):
            frame.put(end, 6, z, "cedar", "joint")
        frame.put(end, 6, 6, "cedar", "panel", 1)
    for x in (0, 15):
        frame.put(x, 8, 6, "rain_tile", "crown")
    for level, radius in ((6, 4), (8, 3), (10, 2)):
        skirt(frame, 8-radius, 8+radius, 6-radius, 6+radius, level, "rain_tile")
        core = radius-2
        for x in range(8-core, 9+core):
            for z in range(6-core, 7+core):
                frame.put(x, level, z, "cedar", "deck")
        if core:
            for x, z, turn, corner in frame_ring(8-core, 8+core, 6-core, 6+core):
                frame.put(x, level+1, z, "lacquer", "post" if corner else "lattice", turn)
    frame.put(8, 11, 6, "rain_tile", "foot")
    frame.put(8, 12, 6, "rain_tile", "crown")
    grow(m, "fern", [(0, 1, 1), (1, 1, 10), (14, 1, 1), (15, 1, 10)])
    grow(m, "short_grass", [(0, 1, 10), (1, 1, 1), (2, 1, 0), (2, 1, 11), (13, 1, 0), (13, 1, 11), (15, 1, 1), (14, 1, 11), (0, 1, 2)])
    m.approach(.6, 1.5, 6)
    m.marks["far_end"] = [15, 1, 6]
    return m


NAMES = {
    "donghuang": ("dong", "huang"), "lingyue": ("ling", "yue"), "beiyuan": ("bei", "yuan"),
    "donghai": ("dong", "hai"), "ximo": ("xi", "mo"), "nanjiang": ("nan", "jiang"),
}


def border_stele(west="donghuang", east="lingyue", *, preview_road=False):
    """官道过州界处的碑亭。碑的两个宽面朝着来路，走过来看见的是前面那一州的名字。"""
    m = Model(16, 16 if preview_road else 10, 66)
    m.ground("roadside")
    # 官道只用来给预览看位置，正式落地时接现成的路。
    if preview_road:
        for x in range(16):
            for z in range(9, 16):
                kind = "manor_town_grey_ashlar" if z in (9, 15) else "manor_town_grey_setts" if z in (10, 14) else "manor_town_grey_flagstone"
                m.earth[x, -1, z] = "yuanxian:"+kind
                if z in (9, 15) and not (z == 9 and 6 <= x <= 9):
                    m.earth[x, 0, z] = "yuanxian:road_grey_ashlar_slab[type=bottom,waterlogged=false]"
    f = m.frame
    m.fill(4, 0, 1, 12, 1, 8, "pagoda_stone")
    for x in (6, 7, 8, 9):
        f.put(x, 0, 8, "dressed", "stair")
    # 赑屃的两块甲背相向，爪子和螭首扣住石台。过界的人读到的是对面州名。
    for x, turn in ((7, 0), (8, 2)):
        f.put(x, 1, 4, "carving", "shell", turn)
        f.put(x, 1, 3, "carving", "paw", 2)
        f.put(x, 1, 5, "carving", "paw")
        f.put(x, 5, 4, "slate", "band")
    f.put(9, 1, 4, "carving", "beast", 3)
    for x, province, turn in ((7, east, 1), (8, west, 3)):
        for index, glyph in enumerate((*NAMES[province], "jie")):
            f.put(x, 4-index, 4, "tablet", glyph, turn)

    for x, z, turn, corner in frame_ring(5, 10, 1, 7):
        if corner:
            f.column(x, z, 1, 5, "lacquer")
        else:
            f.put(x, 5, z, "lacquer", "beam", turn)
            if x in (6, 9) or z in (2, 6):
                f.put(x, 1, z, "dressed", "finial", turn)
    for x in (5, 10):
        f.put(x, 5, 8, "lantern", "lamp")
    # 两道檐圈分别向内收一格，腰窗下面让出读碑的空间。
    skirt(f, 4, 11, 0, 8, 6, "ink_tile")
    for x in range(6, 10):
        for z in range(2, 7):
            f.put(x, 6, z, "cedar", "deck")
    for x, z, turn, corner in frame_ring(6, 9, 2, 6):
        f.put(x, 7, z, "lacquer", "post" if corner else "lattice", turn)
    skirt(f, 5, 10, 1, 7, 8, "ink_tile")
    for x in (7, 8):
        for z in (3, 4, 5):
            f.put(x, 8, z, "ink_tile", "deck")
        f.put(x, 9, 4, "ink_tile", "foot")
        f.put(x, 10, 4, "ink_tile", "crown")

    for x in (2, 13):
        f.put(x, 0, 7, "slate", "band")
        f.put(x, 1, 7, "cedar", "bollard")
    for z in (3, 4):
        f.put(13, 0, z, "dressed", "bench", 1)
    f.put(1, 0, 5, "slate", "cairn")
    f.put(0, 0, 2, "slate", "rock")
    f.put(15, 0, 1, "slate", "rock", 2)
    m.path([(7, 0, 8), (8, 0, 8), (6, 0, 9), (7, 0, 9), (8, 0, 9), (9, 0, 9)], "pave_light")
    grow(m, "poppy", [(3, 0, 6), (14, 0, 7)])
    grow(m, "short_grass", [(0, 0, 1), (2, 0, 3), (1, 0, 7), (3, 0, 0), (13, 0, 1), (15, 0, 4), (12, 0, 0), (15, 0, 8), (5, 0, 8), (0, 0, 8), (12, 0, 8), (3, 0, 8)])
    grow(m, "fern", [(0, 0, 4), (14, 0, 0), (2, 0, 1), (15, 0, 6)])
    if preview_road:
        m.approach(4.2, 0, 12.4)
    else:
        m.approach(8, 0, 9.5)
    return m
