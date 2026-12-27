"""西漠泉驿：上层露台、汲水院和驼棚共用一条有遮阴的巷子。"""

from tools.architecture_kit import Frame, ring

from .craft import GRASS, NORTH, Style, mc, rect
from .ward import Ward

WALL = mc("smooth_sandstone")
STONE = mc("cut_sandstone")
SAND = mc("sand")
WELL = (39, 11)
STABLE = (25, 53)


def shade(h, x, y, z, span, depth, cloth):
    frame = Frame()
    for u in (x-span, x+span):
        for v in (z-depth, z+depth):
            frame.column(u, v, y, y+3)
    for v in (z-depth, z+depth):
        for u in range(x-span+1, x+span):
            frame.put(u, y+3, v, "cedar", "beam")
        frame.put(x, y+2, v, "lantern", "lamp")
    h.frame(frame)
    for i, j in rect(x-span-1, z-depth-1, x+span+1, z+depth+1):
        edge = j in (z-depth-1, z+depth+1)
        h.join(i, y+4, j, "canvas" if edge else cloth, "valance" if edge else "canopy",
               2 if j < z else 0)
        h.roof.add((i, y+4, j))


def terraces(h):
    h.pave((2, 2, 28, 21), STONE)
    # 两户错开三格。楼梯从两墙中间升到屋顶，顶层有遮阳篷和晾晒衣被的露台。
    for x, z, color in ((8, 9, "orange"), (21, 12, "yellow")):
        for a, b, turn, corner in ring(x-5, x+5, z-5, z+5):
            for y in range(5):
                if b == z+5 and abs(a-x) <= 1 and y < 4:
                    continue
                window = (b in (z-5, z+5) and abs(a-x) == 3) or (a in (x-5, x+5) and abs(b-z) == 2)
                if window and y in (1, 2, 3):
                    h.join(a, y, b, "pine", "lattice", turn)
                else:
                    h.set(a, y, b, STONE if corner else WALL)
            if a not in (13, 16) or not 8 <= b <= 10:
                h.join(a, 6, b, "sandstone", "coping", turn)
        for a, b in rect(x-5, z-5, x+5, z+5):
            h.set(a, 5, b, mc("terracotta"))
            h.roof.add((a, 5, b))
        h.bed(x-4, 0, z-4, color)
        h.kitchen(x-1, 0, z-4, "south")
        h.tea(x+2, 0, z)
        h.join(x, 4, z, "lantern", "lamp")
        h.pave((x-1, z+5, x+1, 23), WALL)
        for u in range(x-3, x+4):
            h.join(u, 4, z+6, "indigo", "canopy")
            h.join(u, 4, z+7, "canvas", "valance")
        for u in (x-3, x+3):
            h.join(u, 3, z+6, "cedar", "brace", 1)
            h.join(u, 3, z+7, "lantern", "lamp")
    h.steps_up(14, 16, 0, 6, width=2, face=NORTH, block="sandstone")
    h.plinth((14, 8, 15, 10), 6, WALL)
    h.rail(14, 6, 8, 2)
    shade(h, 8, 6, 9, 3, 2, "indigo")
    h.tea(7, 6, 9)
    h.tea(9, 6, 9)
    for a, b in rect(21, 12, 24, 14):
        h.join(a, 6, b, "felt", "blanket")
    h.barrels(18, 6, 8, 4)
    h.roof.update(p for p in h.blocks if p[1] >= 5)
    h.stops.update({"西户": (8, 0, 11), "东户": (21, 0, 14),
                    "屋顶茶席": (8, 6, 9), "晒毡台": (20, 6, 13)})


def date_tree(h, root, form, side=None):
    x, z = root
    for dx, y, dz, index in form["cells"]:
        h.set(x+dx, y, z+dz, form["palette"][index])
        h.trees.add((x+dx, y, z+dz))
    if side:
        for dx, y, dz in form["fruit"][side]:
            h.set(x+dx, y, z+dz, "yuanxian:wangquan_cluster[age=2]")
            h.trees.add((x+dx, y, z+dz))


def well(h, dates):
    h.pave((36, 2, 68, 21), STONE)
    h.pave((44, 5, 62, 18), WALL)
    h.pave((48, 19, 54, 24), WALL)
    h.pond([(7, 7, 47, 51), (8, 13, 46, 52), (14, 14, 47, 51)])
    # 横木从池两侧落地，辘轳下方是井绳。右侧汲水口不设围栏。
    frame = Frame()
    for x in (45, 53):
        frame.column(x, 11, 0, 4)
    for x in range(46, 53):
        frame.put(x, 4, 11, "cedar", "lintel")
    frame.put(49, 3, 11, "bronze", "pulley")
    for y in range(3):
        frame.put(49, y, 11, "rope", "tie")
    h.frame(frame)
    h.join(54, 0, 11, "bronze", "winch", 1)
    for z in range(8, 14):
        h.join(44, 0, z, "sandstone", "bench", 1)
    shade(h, 61, 0, 11, 4, 6, "canvas")
    for z in (8, 11, 14):
        h.tea(61, 0, z, 1)
    if dates:
        h.pave((37, 4, 42, 18), SAND)
        date_tree(h, WELL, dates[0], "east")
    else:
        h.pave((37, 4, 42, 18), GRASS)
        h.garden([(40, 7, "ximo_2"), (39, 15, "ximo_1")],
                 [(38, 5), (39, 6), (41, 16), (42, 17)])
    h.stops.update({"汲水口": (53, 0, 13), "井旁凉棚": (59, 0, 12)})


def stable(h, dates):
    h.pave((3, 28, 29, 58), STONE)
    h.pave((4, 30, 24, 56), SAND)
    h.porch(10, 0, 43, 13, 6, turn=1, height=6)
    # 背墙朝风口，横栏分出三间歇驼位，朝巷一侧完全敞开。
    for z in range(31, 56):
        for y in range(5):
            if y > 2 and z % 5:
                h.join(6, y, z, "cedar", "lattice", 1)
            else:
                h.set(6, y, z, WALL)
    for z in (32, 39, 47, 54):
        for x in range(7, 14):
            h.join(x, 0, z, "cedar", "rail")
        h.join(14, 0, z, "cedar", "bollard")
    for z in (35, 43, 51):
        h.set(7, 0, z, mc("water_cauldron", level=3))
        h.set(7, 0, z+1, mc("hay_block", axis="y"))
        h.join(12, 0, z, "felt", "blanket")
    h.pave((16, 41, 34, 45), WALL)
    shade(h, 25, 0, 34, 4, 3, "indigo")
    h.barrels(22, 0, 33, 5, height=2)
    for a, b in rect(22, 35, 26, 36):
        h.join(a, 0, b, "felt", "blanket")
    if dates:
        h.pave((21, 49, 29, 57), SAND)
        date_tree(h, STABLE, dates[1])
    else:
        h.pave((21, 49, 29, 57), GRASS)
        h.tree(25, 53, "ximo_4")
    h.stops.update({"驼棚": (12, 0, 44), "备鞍处": (27, 0, 35), "留地旁": (35, 0, 44)})


def build(plan, wares, *, dates=None):
    h = Ward(plan, Style("rain_tile", "cedar", footing=STONE),
             "沿西泉密巷进来，驼棚和货包棚之间留了卸货道。向北转到汲水院，横巷另一头的两户人家共用一条上屋顶的石梯。",
             surface=SAND)
    h.pave((29, 9, 35, 60), STONE)
    h.pave((4, 22, 65, 25), STONE)
    terraces(h)
    well(h, dates)
    stable(h, dates)
    for x in (57, 58, 59):
        h.set(x, 0, 16, wares["酒坛"])
    h.set(28, 0, 35, wares["陶 · 陈列"])
    h.lanterns((30, 0, 30), (30, 0, 54), (34, 0, 19), (46, 0, 18), (53, 0, 18))
    h.views = [
        ("西泉巷口", (36.5, 1.7, 64.2), (27, 2.4, 37)),
        ("驼棚", (27, 1.7, 44.5), (9, 2.5, 43)),
        ("汲水院", (51, 2.3, 18.2), (48.8, 2.2, 10)),
        ("两户之间", (15, 1.7, 24), (14.5, 5, 9)),
        ("屋顶凉篷", (5.5, 7.65, 9.5), (18, 7.3, 12)),
    ]
    return h
