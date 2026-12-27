"""高岸药街：相向的两级石台、街坊钟亭和分药院。"""

from tools.architecture_kit import Frame

from .craft import FLAG, GRASS, GRAVEL, NORTH, SOUTH, WEST, Style, mc, rect
from .ward import Ward

ROCK = mc("polished_blackstone_bricks")
SLATE = mc("polished_deepslate")


def terraces(h):
    # 北屋升四级，南屋升两级。两边共用的入户坪从东巷平接。
    h.pave((2, 3, 20, 35), SLATE)
    h.pave((6, 19, 24, 22), FLAG)
    h.plinth((4, 5, 18, 15), 3, ROCK)
    h.hall("高台北屋", (11, 10), (6, 3), 4, {SOUTH: (11,)})
    h.steps_up(10, 19, 0, 4, face=NORTH, block="polished_blackstone_brick")
    h.plinth((4, 24, 18, 34), 1, ROCK)
    h.hall("低台南屋", (11, 29), (6, 3), 2, {NORTH: (11,)})
    h.steps_up(10, 22, 0, 2, block="polished_blackstone_brick")
    for z, y in ((10, 4), (29, 2)):
        h.rail(4, y, z-4, 9, turn=1, material="inkstone")
        h.rail(18, y, z-4, 9, turn=1, material="inkstone")
        h.bed(6, y, z-1, "purple")
        h.kitchen(11, y, z-2, "south")
        h.join(14, y, z+1, "pine", "reading")
        h.join(14, y, z+2, "burgundy", "pad")
        h.join(11, y+4, z, "lantern", "lamp")
    for x in (8, 14):
        h.join(x, 0, 18, "basalt", "post_light")
        h.join(x, 0, 23, "basalt", "post_light")
    h.stops.update({"台间小巷": (11, 0, 20), "北屋檐下": (11, 4, 14), "南屋檐下": (11, 2, 25)})


def belfry(h):
    h.pave((3, 43, 28, 68), SLATE)
    h.pave((5, 45, 26, 65), mc("tuff_bricks"))
    h.pave((12, 41, 16, 67), FLAG)
    h.pave((18, 53, 43, 57), FLAG)
    h.plinth((9, 50, 19, 60), 2, ROCK)
    h.steps_up(12, 48, 0, 2, width=5, block="polished_blackstone_brick")
    h.steps_up(21, 53, 0, 2, width=5, face=WEST, block="polished_blackstone_brick")
    frame = Frame()
    for x in (10, 18):
        for z in (51, 59):
            frame.pier(x, z, 2, 8)
    for i in range(-3, 4):
        for side in (-4, 4):
            frame.put(14+i, 8, 55+side, "pine", "frieze")
            frame.put(14+side, 8, 55+i, "pine", "frieze", 1)
        frame.put(14+i, 8, 55, "pine", "beam")
    frame.put(14, 7, 55, "iron", "tie")
    frame.put(14, 3, 55, "bronze", "bell")
    h.frame(frame)
    # 铜钟下口放宽，肩部收成斜面。悬着的木槌正对钟身，台上另有一条通路。
    shell = mc("waxed_exposed_cut_copper")
    for x, z in rect(12, 53, 16, 57):
        if 1 <= abs(x-14)+abs(z-55) <= 3:
            h.set(x, 3, z, mc("waxed_exposed_cut_copper_slab", type="top", waterlogged=False))
    for y in (4, 5):
        for x, z in rect(13, 54, 15, 56):
            if (x, z) != (14, 55):
                h.set(x, y, z, shell)
            else:
                h.join(x, y, z, "iron", "tie")
    h.set(14, 6, 55, shell)
    for x, z, face in ((13, 55, "east"), (15, 55, "west"), (14, 54, "south"), (14, 56, "north")):
        h.set(x, 6, z, mc("waxed_exposed_cut_copper_stairs", facing=face, shape="straight",
                          half="bottom", waterlogged=False))
    for x in (11, 12):
        h.set(x, 4, 55, mc("stripped_dark_oak_log", axis="x"))
        for y in (5, 6, 7):
            h.join(x, y, 55, "rope", "tie")
    h.cover(14, 9, 55, 7, 6, close=False)
    h.rail(9, 2, 50, 11, turn=1, material="inkstone")
    h.rail(10, 2, 60, 10, material="inkstone")
    h.tea(25, 0, 49)
    h.tea(24, 0, 62, 1)
    h.stops.update({"钟亭北阶": (14, 2, 51), "钟旁": (17, 2, 54), "街坊茶桌": (24, 0, 49)})


def dispensary(h, wares):
    h.pave((33, 43, 60, 68), SLATE)
    h.pave((44, 39, 48, 56), FLAG)
    h.pave((31, 53, 48, 54), FLAG)
    h.hall("分药堂", (46, 61), (10, 4), 1, {NORTH: (46,)}, glass=True)
    h.steps_up(44, 54, 0, 1, width=5)
    # 柜身和整面抽屉沿后墙连续排开，两侧有通往柜后的走道。
    for x in range(38, 55):
        for y in (1, 2, 3):
            h.join(x, y, 64, "pine", "cabinet", 2)
    h.desk(40, 1, 62, 13)
    for x in (41, 42, 45, 46, 49, 50):
        h.set(x, 2, 62, wares["药 · 陈列"])
    for x in (39, 52):
        h.set(x, 1, 59, wares["草药竹篓"])
        h.join(x, 5, 61, "lantern", "lamp")
    # 北边的两排吊架，拣好的药束从同一根横梁挂下。
    for x in (35, 51):
        h.pave((x-1, 44, x+7, 51), mc("dark_oak_planks"))
        for z in (46, 50):
            frame = Frame()
            for u in (x, x+6):
                frame.column(u, z, 0, 3)
            for u in range(x+1, x+6):
                frame.put(u, 3, z, "cedar", "beam")
                h.set(u, 2, z, wares["干药束"])
            h.frame(frame)
        for u in (x, x+6):
            h.set(u, 0, 48, wares["草药竹篓"])
    h.stops.update({"分药长柜": (48, 1, 61), "药柜内侧": (46, 1, 63), "晾束架": (38, 0, 48)})


def build(plan, wares):
    h = Ward(plan, Style("violet_tile", "pine", footing=ROCK, floor=mc("dark_oak_planks")),
             "原来的东口接入两座高低不同的台屋。转到街坊石坪，钟亭下能歇脚，药束从横架取下就能送到隔壁的分药堂。", surface=GRAVEL)
    h.pave((20, 5, 25, 36), SLATE)
    h.pave((2, 37, 61, 42), SLATE)
    h.pave((58, 1, 63, 35), SLATE)
    terraces(h)
    belfry(h)
    dispensary(h, wares)
    for x, z, sample in ((21, 3, "moyu_1"),
                          (4, 46, "moyu_1"), (6, 65, "moyu_2"), (29, 64, "moyu_1")):
        h.pave((x-2, z-2, x+2, z+2), GRASS)
        h.tree(x, z, sample)
    for x, z in ((11, 45), (17, 45), (30, 50), (35, 42), (57, 42), (25, 33)):
        h.join(x, 0, z, "basalt", "post_light")
    h.stops.update({"留地旁": (25, 0, 24), "石坪路口": (30, 0, 55)})
    h.views = [
        ("高岸东巷", (64.2, 1.7, 36.5), (26, 2, 43)),
        ("入户石阶", (23.5, 1.8, 21), (11, 4.1, 14)),
        ("街坊钟亭", (21, 2.3, 43), (13.8, 5.7, 55)),
        ("分药院", (47, 1.8, 41), (46, 3.4, 60)),
        ("药柜", (40.3, 2.7, 58.2), (47, 2.4, 63.4)),
    ]
    return h
