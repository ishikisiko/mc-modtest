"""双岸水坊：从露天晒药架沿雨廊转向架空的两户人家。"""

from tools.architecture_kit import Frame

from .craft import EAST, FLAG, GRAVEL, NORTH, SOUTH, Style, mc
from .ward import Ward

BOARDS = mc("bamboo_planks")


def drying(h, wares):
    h.pave((3, 3, 32, 18), GRAVEL)
    h.pave((7, 5, 30, 16), mc("mud_bricks"))
    h.pave((7, 19, 63, 22), FLAG)
    # 靠近雨廊的两架已经收了一半，竹面上留出一段空位。
    for start in (8, 17, 25):
        for z in (7, 11, 15):
            for x in range(start, start+6):
                h.join(x, 0, z, "bamboo", "deck")
                if start != 25 or z == 7 or x < start+2:
                    h.set(x, 1, z, wares["药 · 陈列"])
    for z in (8, 12, 15):
        h.set(5, 0, z, wares["竹器竹篓"])
    h.pave((8, 17, 16, 19), FLAG)
    h.stops.update({"晒药架": (15, 0, 11), "收篓处": (28, 0, 14)})


def gallery(h, wares):
    h.pave((39, 5, 68, 17), BOARDS)
    h.pave((40, 17, 44, 38), BOARDS)
    h.porch(54, 0, 10, 14, 6, openings=(43, 54))
    h.porch(42, 0, 25, 8, 3, turn=1, height=4, openings=(21,))
    for x in (48, 59):
        h.desk(x, 0, 12, 7)
        for i in (1, 2, 5):
            h.set(x+i, 1, 12, wares["药 · 陈列"])
        h.set(x+4, 1, 12, mc("potted_fern"))
        h.barrels(x, 0, 6, 6, height=2)
        h.join(x+3, 4, 10, "lantern", "lamp")
    for z in (25, 28, 31):
        h.join(43, 0, z, "cedar", "bench", 1)
    h.set(46, 0, 12, wares["竹器竹篓"])
    h.stops.update({"收药柜": (50, 0, 13), "雨廊转角": (42, 0, 17), "雨廊南口": (42, 0, 33)})


def stilt_houses(h, wares):
    # 水沟从楼下穿过，柱脚落在两岸。第一层檐下可以走到水边取水。
    h.pond([(24, 58, 48, 50), (56, 59, 51, 57)])
    h.pave((51, 26, 62, 55), GRAVEL)
    h.pave((38, 39, 47, 43), FLAG)
    h.pave((39, 56, 47, 58), FLAG)
    frame = Frame()
    for x in (46, 51, 57, 62):
        for z in (27, 32, 38, 45, 50, 55):
            frame.column(x, z, 0, 2)
        for z in (40, 43):
            if x != 46:
                frame.column(x, z, 0, 2)
    h.frame(frame)
    h.hall("北楼", (54, 32), (7, 4), 4, {SOUTH: (50, 58)})
    h.hall("南楼", (54, 51), (7, 4), 4, {NORTH: (50, 58)})
    h.pave((46, 39, 62, 44), BOARDS, 3)
    h.steps_up(42, 40, 0, 4, face=EAST, block="bamboo")
    for z in (39, 43):
        for i in range(4):
            for y in range(i+1):
                h.set(42+i, y, z, BOARDS)
            h.join(42+i, i+1, z, "bamboo", "rail", 1)
    for z in range(39, 45):
        h.join(62, 4, z, "bamboo", "rail", 1)
    for x in (46, 62):
        for z in (*range(26, 38), *range(46, 58)):
            h.join(x, 4, z, "bamboo", "rail", 1)
    for z in (32, 51):
        h.bed(48, 4, z-3, "green")
        h.kitchen(55, 4, z-2, "south")
        h.table(56, 4, z+1)
        h.shelves(60, 4, z+3, 4)
        h.join(54, 8, z, "lantern", "lamp")
    h.desk(58, 4, 41, 3)
    h.set(59, 5, 41, mc("potted_bamboo"))
    h.barrels(54, 0, 28, 5)
    h.barrels(54, 0, 52, 4)
    h.set(54, 0, 53, wares["竹器竹篓"])
    h.stops.update({"竹梯口": (46, 4, 41), "楼间晒台": (57, 4, 41), "楼下水沟": (47, 0, 42),
                    "北楼床边": (49, 4, 29), "南楼灶前": (57, 4, 50)})


def build(plan, wares):
    h = Ward(plan, Style("green_tile", "cedar", "green_plaster", floor=BOARDS),
             "采药小径通到南边的巷口。两户人家从同一段竹梯上楼，楼下有水沟。雨天从晒药场向东穿过长廊，就能把药送到柜前。")
    drying(h, wares)
    gallery(h, wares)
    stilt_houses(h, wares)
    h.garden([(5, 2, "nanjiang_1"), (35, 6, "nanjiang_3"), (35, 16, "nanjiang_2"),
              (67, 27, "nanjiang_1"), (66, 40, "nanjiang_4"), (67, 54, "nanjiang_2"),
              (41, 50, "nanjiang_3"), (44, 61, "nanjiang_2"), (56, 61, "nanjiang_1")],
             [(34, 15), (35, 14), (66, 28), (65, 30), (41, 51), (42, 53), (42, 55),
              (63, 52), (64, 49), (64, 50), (53, 60), (60, 58)],
             [(2, 9, 7), (2, 10, 6), (2, 12, 8), (34, 10, 8),
              (64, 35, 8), (65, 36, 7), (43, 52, 7), (44, 53, 9)])
    h.lanterns((35, 0, 57), (39, 0, 45), (35, 0, 26), (14, 0, 18), (31, 0, 18))
    h.stops["留地旁"] = (34, 0, 43)
    h.views = [
        ("南巷口", (36.5, 1.7, 65.3), (39, 3.5, 31)),
        ("干栏民居", (35.5, 2.5, 44), (54, 5.2, 38)),
        ("楼下水沟", (46.7, 1.7, 58.5), (50, 1.2, 41)),
        ("收药雨廊", (42.5, 1.7, 30), (42, 1.8, 10)),
        ("晒药场", (8, 2.7, 19), (26, 1.5, 8)),
    ]
    return h
