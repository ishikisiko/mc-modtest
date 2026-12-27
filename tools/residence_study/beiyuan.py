"""北原：理粮棚前的横街，一边卸粮，另一边围炉。"""

from tools.architecture_kit import Frame

from .craft import FLAG, GRASS, GRAVEL, NORTH, SOUTH, STONE, Style, mc, rect
from .ward import Ward


def grain(h):
    h.pave((38, 3, 61, 34), GRAVEL)
    h.pave((45, 15, 55, 39), FLAG)
    h.hall("谷仓", (51, 10), (7, 3), 1, {SOUTH: (51,)}, glass=True)
    h.steps_up(50, 16, 0, 1, face=NORTH)
    for x in (45, 54):
        for a, z in rect(x, 8, x+2, 11):
            h.set(a, 1, z, mc("hay_block", axis="y"))
            if z < 10:
                h.set(a, 2, z, mc("hay_block", axis="x"))
    h.barrels(49, 1, 8, 4, height=2)
    # 理粮用的长桌靠西，东侧空出一车宽。绞盘和垂绳在同一根梁下。
    h.porch(51, 0, 26, 9, 5, height=5, openings=(51,))
    h.desk(45, 0, 24, 5, 1)
    h.barrels(47, 0, 24, 2)
    h.plinth((54, 26, 57, 28), 1, mc("spruce_planks"))
    h.join(56, 1, 27, "bronze", "winch")
    for y in (2, 3):
        h.join(56, y, 27, "rope", "tie")
    h.join(56, 4, 27, "bronze", "pulley")
    for i in (23, 24, 25, 27, 28, 29):
        h.join(56, 5, i, "cedar", "beam", 1)
    h.barrels(43, 0, 31, 4, height=2)
    for z in (19, 20):
        for x in (56, 57, 58):
            h.set(x, 0, z, mc("hay_block", axis="z"))
    h.stops.update({"仓口": (51, 1, 14), "理粮桌": (46, 0, 27), "起吊台": (53, 0, 27)})


def hearth(h):
    h.pave((6, 43, 31, 68), STONE)
    h.pave((10, 45, 27, 59), mc("polished_andesite"))
    h.pave((16, 40, 20, 48), FLAG)
    # 三面挡风，南边用有窗的木廊围起来。柴堆放在背墙下，留出添柴的小道。
    for x in (6, 31):
        for z in range(45, 68):
            h.set(x, 0, z, mc("tuff_bricks"))
            for y in (1, 2):
                h.set(x, y, z, mc("stripped_spruce_log", axis="z"))
            h.join(x, 3, z, "winter_tile", "ridge", 1)
    h.porch(18, 0, 63, 11, 4, height=5)
    for x in range(8, 29):
        for y in range(5):
            cut = "stud" if (x-8) % 5 == 0 else "shutter" if y in (2, 3) else "infill"
            h.join(x, y, 65, "whitewash", cut)
    for x in (12, 19, 25):
        h.tea(x, 0, 63, 1)
    for x in (8, 29):
        for z in (48, 49, 50, 54, 55, 56):
            h.join(x, 0, z, "logs", "logs")
    # 石炉留出贯通的排烟口。悬罩从四根角柱向上收窄，最上面另盖小瓦檐。
    frame = Frame()
    for x in (15, 21):
        for z in (49, 55):
            frame.column(x, z, 0, 4, "pine")
    for i in range(-2, 3):
        for side in (-3, 3):
            frame.put(18+i, 4, 52+side, "pine", "beam")
            frame.put(18+side, 4, 52+i, "pine", "beam", 1)
    h.frame(frame)
    for x, z in rect(16, 50, 20, 54):
        if abs(x-18) == 2 or abs(z-52) == 2:
            h.set(x, 0, z, mc("polished_blackstone_brick_slab", type="bottom", waterlogged=False))
        else:
            h.set(x, 0, z, mc("campfire", lit=True, facing="north", waterlogged=False, signal_fire=False))
    for y, r in ((5, 3), (6, 2), (7, 1), (8, 1)):
        for x, z in rect(18-r, 52-r, 18+r, 52+r):
            if max(abs(x-18), abs(z-52)) == r:
                h.set(x, y, z, mc("deepslate_bricks"))
                h.roof.add((x, y, z))
    for x, z in rect(17, 51, 19, 53):
        if x != 18 and z != 52:
            h.set(x, 9, z, mc("deepslate_brick_wall", up=True, waterlogged=False))
            h.roof.add((x, 9, z))
    h.cover(18, 10, 52, 2, 2)
    for x in (12, 24):
        for z in range(49, 56):
            h.join(x, 0, z, "cedar", "bench", 1)
    h.stops.update({"炉前": (18, 0, 49), "添柴口": (22, 0, 52), "避风廊": (14, 0, 62)})


def build(plan, wares):
    h = Ward(plan, Style("winter_tile", "pine"),
             "从西边的宅田巷转进横街，向北能到理粮棚和谷仓。对面炉院的矮墙遮住两侧的风，居民从廊下取柴，不必穿过卸粮场。",
             surface=mc("snow_block"))
    h.pave((3, 36, 60, 42), GRAVEL)
    h.pave((38, 36, 60, 40), FLAG)
    h.pave((36, 43, 60, 64), GRAVEL)
    grain(h)
    hearth(h)
    for z in (25, 26, 28):
        h.set(45, 1, z, wares["稻谷竹篓"])
    h.set(9, 0, 54, wares["炭薪竹篓"])
    h.set(28, 0, 50, wares["炭薪竹篓"])
    for x in h.row(48, 1, 56, NORTH, glass=True):
        h.steps_up(x-1, 49, 0, 1)
        h.pave((x-1, 40, x+1, 48), FLAG)
        h.kitchen(x-2, 1, 59)
        h.bed(x+2, 1, 53, "red")
        h.join(x-2, 1, 55, "stove", "stove")
        h.tea(x-1, 1, 56)
    for x, z, sample in ((3, 48, 4), (3, 57, 3), (34, 52, 8), (34, 59, 2),
                          (39, 6, 5), (39, 16, 1), (60, 46, 7), (58, 67, 9), (38, 68, 3)):
        h.pave((x-1, z-1, x+1, z+1), GRASS)
        h.tree(x, z, "beiyuan_"+str(sample))
    h.lanterns((5, 0, 37), (14, 0, 43), (22, 0, 43), (39, 0, 35), (53, 0, 35))
    h.stops.update({"留地旁": (4, 0, 33), "西户": (43, 1, 55), "东户": (53, 1, 55), "横街": (50, 0, 39)})
    h.views = [
        ("宅田巷口", (-1.5, 1.8, 33.5), (10, 1.5, 39)),
        ("炉院", (22.5, 2, 38.7), (18.5, 4.2, 53)),
        ("取暖长凳", (13.7, 1.7, 55.7), (19, 1.4, 51)),
        ("理粮棚", (51.5, 2, 31.5), (47, 1.9, 22)),
        ("仓边人家", (41.5, 2.65, 39.5), (48, 4, 54)),
    ]
    return h
