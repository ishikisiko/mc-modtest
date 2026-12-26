"""Architectural elements for three revised scenery maquettes."""
from .geometry import Model


def reef_window():
    m = Model(15, 12, 14)

    def land(x, z):
        if x <= 1 and z <= 4 or x == 14 and z <= 4:
            return -2
        if x <= 2 and z <= 5 or x >= 12 and z <= 6 or z <= 1 or z >= 10 and x >= 10:
            return -3
        return -4

    m.ground("reef", land, bottom=-6)
    f = m.frame
    # 水门、墙面和整片压顶都在干室边界内。正中三格通窗不设实心中柱。
    m.room(3, -4, 3, 12, 1, 8)
    m.fill(3, -4, 3, 12, -3, 8, "reef_lime")
    m.fill(3, -3, 3, 12, 0, 4, "reef_lime")
    for x in range(3, 12):
        for z in range(3, 8):
            f.put(x, 0, z, "enamel", "flute" if x % 2 else "canopy")
        if x in (3, 5, 9, 11):
            m.fill(x, -3, 7, x+1, -1, 8, "reef_lime")
            f.put(x, -1, 7, "limestone", "band")
        else:
            f.put(x, -3, 7, "limestone", "sill")
            f.put(x, -2, 7, "limestone", "pane")
            f.put(x, -1, 7, "limestone", "fanlight" if x in (4, 7, 10) else "pane")
    m.fill(3, -3, 4, 4, 0, 5, "reef_lime")
    for z in (4, 5, 6):
        for y, cut in ((-3, "sill"), (-2, "pane"), (-1, "fanlight")):
            f.put(11, y, z, "limestone", cut, 3)
    for z, hinge in ((5, "left"), (6, "right")):
        for y, half in ((-3, "lower"), (-2, "upper")):
            m.fix(f"warped_door[facing=east,half={half},hinge={hinge},open=false,powered=false]", 3, y, z)
        f.put(3, -1, z, "limestone", "fanlight", 1)
    for x in (6, 7, 8):
        f.put(x, -3, 4, "limestone", "bench")
    for x in (4, 10):
        f.put(x, -3, 4, "limestone", "post_light")

    # 台阶在水里，一直升到海面。珊瑚用原版活珊瑚，礁石和灯桩随水位含水。
    m.fill(1, -4, 5, 3, -3, 8, "reef_lime")
    for x in (1, 2):
        for z, y in ((8, -3), (9, -2), (10, -1)):
            m.fill(x, -4, z, x+1, y, z+1, "reef_lime")
            f.put(x, y, z, "limestone", "stair", 2)
        m.fill(x, -4, 11, x+1, 0, 12, "reef_lime")
        f.put(x, 0, 11, "limestone", "half")
    for x, z in ((0, 10), (3, 11)):
        for y in range(land(x, z), 0):
            f.put(x, y, z, "limestone", "post")
        f.put(x, 0, z, "limestone", "post_light")
    for x, z, coral in ((4, 9, "brain"), (5, 10, "tube"), (10, 9, "fire"),
                        (12, 8, "tube"), (13, 6, "brain"), (13, 2, "horn")):
        y = land(x, z)
        m.fix(coral+"_coral_block", x, y, z)
        m.fix(coral+"_coral_fan[waterlogged=true]", x, y+1, z)
    for x, z in ((0, 4), (4, 11), (6, 10), (12, 10), (14, 6), (14, 9)):
        f.put(x, land(x, z), z, "limestone", "rock", x % 4)
    for x in range(m.w):
        for z in range(m.d):
            m.water(x, z, x+1, z+1, 0 if 3 <= x < 12 and 3 <= z < 8 else -4, 1, "reef_water")
    m.pin("灯桩旁下潜", 1.94, .98, 10.81)
    m.pin("室内观潮位", 7.29, -1.24, 6.11)
    m.pin("窗前珊瑚鱼道", 7.98, -1.94, 9.74)
    m.approach(2.04, .5, 11.66)
    return m


def red_windbreak():
    m = Model(12, 9, 17)

    def land(x, z):
        if x < 6 and z <= 1:
            return 2
        if z <= 1 or x == 0 and z < 6 or x == 1 and z <= 3:
            return 1
        return 0

    m.ground("red_dune", land, bottom=-3)
    f = m.frame
    # 挡风墙的两端随沙坡收低，外侧几个转角共用同一块削角岩。
    for x in range(2, 10):
        height = 3 if 3 <= x <= 8 else 2
        m.fill(x, 0, 2, x+1, height, 3, "canyon_stone")
        f.put(x, height, 2, "sandstone", "coping")
    for x, z, height, turn in ((1, 2, 2, 2), (10, 2, 2, 3), (1, 5, 2, 1), (2, 5, 1, 0), (10, 4, 2, 0)):
        for y in range(land(x, z), height):
            f.put(x, y, z, "canyon", "bevel", turn)
        f.put(x, height, z, "sandstone", "coping")
    for x, z in ((1, 3), (1, 4), (10, 3)):
        m.fill(x, land(x, z), z, x+1, 2, z+1, "canyon_stone")
        f.put(x, 2, z, "sandstone", "coping")
    m.fill(7, 0, 7, 12, 1, 8, "canyon_stone")
    for x in (7, 8, 9, 10, 11):
        if x == 9:
            f.put(x, 1, 7, "canyon", "slit")
        elif x != 7:
            m.cell(x, 1, 7, "canyon_stone")
        f.put(x, 1 if x == 7 else 2, 7, "sandstone", "coping")

    for x in (3, 7):
        f.column(x, 4, 0, 2)
    for x in range(3, 8):
        f.put(x, 3, 3, "canvas", "canopy")
        f.put(x, 3, 4, "canvas", "valance")
        if x not in (3, 7):
            f.put(x, 2, 4, "cedar", "beam")
            f.put(x, 0, 3, "sandstone", "bench")
    for x, z in ((4, 7), (5, 7), (5, 6), (5, 5), (6, 5), (7, 5), (8, 5), (9, 5), (10, 5), (11, 5)):
        m.cell(x, -1, z, "sandstone")
    for x, z in ((0, 3), (1, 8), (10, 1), (11, 1), (0, 7)):
        f.put(x, land(x, z), z, "canyon", "rock", z % 4)
    m.pin("从墙端折入", 5.41, .77, 7.61)
    m.pin("背风坐凹", 5.40, 1.21, 3.86)
    m.pin("砂岩观景缝", 9.5, 1.44, 7.39)
    m.approach(5.45, 0, 8.53)
    return m


def rain_tree(m):
    # 丛林树沿岸生长。板根从岸边转向竹台，只用完整的丛林木衔接横梁。
    m.native_tree(2, 2, "nanjiang_4")
    for x, y, z, axis in ((2, 1, 3, "z"), (2, 0, 3, "y"), (3, 0, 3, "x"),
                          (3, 0, 4, "z"), (3, -1, 4, "y")):
        m.fix(f"jungle_wood[axis={axis}]", x, y, z)


def root_porcher():
    m = Model(13, 12, 21)

    def land(x, z):
        if x < 4 and z >= 4 or x <= 4 and z >= 9:
            return -1
        if x < 6 and z <= 2:
            return 1
        return 0

    m.ground("jungle", land, bottom=-3)
    m.water(0, 4, 5, 12, -1, 0, "marsh")
    rain_tree(m)
    f = m.frame
    for z in range(4, 10):
        for x in range(4, 11):
            f.put(x, 0, z, "bamboo", "deck", 1)
    f.put(4, -1, 9, "cedar", "post")
    for x in (7, 8, 9):
        f.put(x, 0, 10, "bamboo", "deck", 1)
        f.put(x, 0, 11, "bamboo", "stair")
    for z in (6, 7):
        f.put(11, 0, z, "bamboo", "deck")
        f.put(12, 0, z, "bamboo", "stair", 3)
    # 山墙朝向入口，大坡直接承在两排柱头上，西侧落水沿铁链流入原版炼药锅。
    f.gable(7, 3, 8, 5, 3, 3, "rain_tile", 1)
    for z in (4, 9):
        for x in (4, 10):
            f.column(x, z, 1, 3)
        for x in range(5, 10):
            f.put(x, 3, z, "cedar", "beam")
    for x in range(5, 10):
        f.put(x, 1, 4, "bamboo", "panel")
        f.put(x, 2, 4, "bamboo", "lattice")
    for x in (5, 6):
        f.put(x, 1, 9, "bamboo", "rail")
    for z in (5, 8):
        f.put(10, 1, z, "bamboo", "rail", 1)
        f.put(4, 1, z, "bamboo", "rail", 1)
    for z in (6, 7):
        m.fix("water_cauldron[level=3]", 4, 1, z)
        for y in (2, 3):
            m.fix("chain[axis=y,waterlogged=false]", 4, y, z)
    for x in (6, 7, 8):
        f.put(x, 1, 5, "cedar", "bench")
    f.put(10, 3, 10, "lantern", "lamp")
    for x, z in ((0, 3), (12, 0), (12, 3), (10, 11)):
        f.put(x, land(x, z), z, "slate", "rock", x % 4)
    m.pin("板根托住竹台", 4.06, 1.68, 4.69)
    m.pin("沿檐口看落雨", 4.77, 1.93, 6.69)
    m.pin("临水回廊", 5.65, 1.40, 8.95)
    m.approach(8.85, .5, 11.65)
    return m
