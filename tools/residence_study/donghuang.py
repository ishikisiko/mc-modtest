"""东荒原宅田的立体试排。公共设施与住宅只占分区图中的街坊用地。"""

from tools.architecture_kit import Frame

from .craft import EAST, FLAG, GRASS, GRAVEL, NORTH, SOUTH, STONE, WEST, House, Style, mc, rect
from .parcels import cells


def houses(h):
    # 两户隔巷相望，较短的南屋向东留出树庭。
    h.hall("北屋", (15, 13), (8, 3), 1, {SOUTH: (15,)})
    h.steps_up(14, 19, 0, 1, face=NORTH)
    h.kitchen(16, 1, 11, "south")
    h.table(18, 1, 14)
    h.bed(9, 1, 13, "green")
    h.hall("南屋", (11, 31), (7, 3), 1, {NORTH: (11,)})
    h.steps_up(10, 25, 0, 1)
    h.bed(6, 1, 31, "orange")
    h.shelves(17, 1, 33, 4)
    h.kitchen(12, 1, 29, "south")
    for x in (21, 22, 23, 24):
        h.join(x, 0, 28, "cedar", "bench")
    h.garden([(6, 22, "donghuang_3"), (24, 31, "donghuang_2"), (24, 36, "lingyue_2")],
             [(5, 23), (7, 24), (24, 30), (22, 33), (23, 34)])
    h.stops["巷口"] = (24, 0, 22)


def booth(h, center, back, sign, cloth, stock):
    """货柜朝向集场，柱脚和后架在篷下，前方留足一整条穿行巷。"""
    frame = Frame()
    turn = 0 if sign > 0 else 2
    for x in range(center-4, center+5):
        for z in range(5):
            layer = "canvas" if z < 3 else cloth
            frame.put(x, 4, back+z*sign, layer, "canopy", turn)
            h.roof.add((x, 4, back+z*sign))
        for z in (back, back+3*sign):
            if abs(x-center) == 3:
                frame.column(x, z, 0, 3)
            else:
                frame.put(x, 3, z, "cedar", "lintel" if abs(x-center) == 2 else "beam")
    for x in range(center-2, center+3):
        h.set(x, 0, back+3*sign, mc("barrel", facing="up", open=False))
    for i, item in enumerate(stock):
        h.set(center-2+i, 1, back+3*sign, mc(item))
    for dx in (-2, 2):
        frame.put(center+dx, 2, back+3*sign, "lantern", "lamp")
        h.set(center+dx, 0, back+sign, mc("barrel", facing="up", open=False))
    h.frame(frame)


def market(h):
    booth(h, 7, 50, 1, "indigo", ("melon", "pumpkin", "melon"))
    booth(h, 18, 50, 1, "canvas", ("potted_bamboo", "potted_fern", "potted_azalea_bush"))
    booth(h, 17, 68, -1, "indigo", ("bookshelf", "potted_red_tulip"))
    booth(h, 30, 68, -1, "canvas", ("hay_block", "hay_block", "pumpkin"))
    # 南北两排摊之间保留整条通道，巷子拐弯处设歇脚茶棚。
    h.pave((33, 48, 36, 54), GRASS)
    h.tree(35, 51, "donghuang_1")
    h.pave((24, 49, 26, 55), mc("spruce_planks"))
    posts = Frame()
    for z in (50, 54):
        for x in (24, 26):
            posts.column(x, z, 0, 3)
    h.frame(posts)
    h.cover(25, 4, 52, 3, 2, 1)
    h.join(25, 0, 52, "oak", "table")
    h.join(25, 0, 51, "cedar", "bench")
    h.join(25, 0, 53, "cedar", "bench")
    h.join(25, 3, 52, "lantern", "lamp")
    h.pave((4, 63, 7, 67), GRASS)
    h.tree(6, 65, "donghuang_4")
    h.join(9, 0, 64, "dressed", "table")
    for z in (63, 65):
        h.join(9, 0, z, "dressed", "bench")
    h.stops.update({"篷下": (18, 0, 52), "集场": (18, 0, 59),
                    "树下": (8, 0, 64), "茶棚": (26, 0, 52)})


def unloading(h):
    h.hall("仓屋", (54, 59), (4, 8), 1, {WEST: (55, 63)})
    for z in (54, 62):
        h.steps_up(47, z, 0, 1, face=EAST)
    for z in (53, 54, 55, 57, 58, 59, 62, 63, 65):
        for y in (1, 2):
            h.set(57, y, z, mc("barrel", facing="west", open=False))
    for x, z in rect(41, 63, 44, 65):
        h.join(x, 0, z, "logs", "logs")
    for x, z in rect(53, 53, 55, 56):
        h.set(x, 1, z, mc("hay_block", axis="y"))
    # 卸货口停着一辆单轴木车，车辕朝向仓屋。
    for z in (51, 55):
        for x, turn in ((42, 2), (43, 0)):
            h.join(x, 0, z, "rim", "rim_bottom", turn)
            h.join(x, 1, z, "rim", "rim_top", turn)
    for x, z in rect(41, 52, 44, 54):
        h.join(x, 0, z, "oak", "deck")
        if x <= 42:
            h.set(x, 1, z, mc("hay_block", axis="x"))
    for z in (52, 54):
        for x in (45, 46):
            h.join(x, 0, z, "cedar", "beam")
    h.stops["卸货坪"] = (44, 0, 58)


def build(plan, wares):
    w, d = plan["size"]
    x, _ = plan["path"][0]
    h = House({"size": [w,0,d]}, Style("blue_tile", "pine"), x,
              "从北边原来的路口下石阶，巷子一侧是两户人家，另一侧是给玩家留的草地。往南走到集场，东边是卸货坪和仓屋。")
    h.pave((0, 0, w-1, d-1), GRAVEL)
    h.pave((0, 6, 26, 39), GRASS)
    h.pave((2, 1, 24, 5), GRASS)
    h.pave((2, 40, 23, 45), GRASS)
    h.pave((2, 47, 61, 69), STONE)
    h.pave((3, 48, 36, 68), FLAG)
    h.pave((41, 49, 60, 67), mc("polished_andesite"))
    h.pave((8, 20, 30, 24))
    h.pave((0, 57, 47, 61))
    h.path([(29, 45), (29, 58), (42, 58), (42, 48)], block=FLAG)
    h.garden([(5, 3, "donghuang_1"), (15, 3, "donghuang_3"), (22, 3, "donghuang_2"),
              (6, 42, "donghuang_4"), (18, 42, "donghuang_2")],
             [(5, 4), (7, 3), (16, 3), (21, 3), (19, 42), (19, 43), (7, 44)])
    for i in range(3, 25):
        h.join(i, 0, 6, "dressed", "end_post" if i in (3, 24) else "balustrade")
    h.steps_up(x-1, 0, 0, 1, face=NORTH)
    h.lanterns((27,0,5), (27,0,19), (27,0,26), (27,0,40), (32,0,43), (38,0,55), (38,0,63))
    houses(h)
    market(h)
    unloading(h)
    h.set(19, 1, 65, wares["陶 · 陈列"])
    h.set(32, 1, 65, wares["稻谷竹篓"])
    h.set(45, 0, 63, wares["竹器竹篓"])
    # 最后核对预留区，包括檐角、树冠和路肩，不能伸进入户一侧的净地。
    reserve = cells(plan["reserve"])
    if any((a,b) in reserve and y >= 0 for a,y,b in h.blocks):
        raise ValueError("公共建筑越过玩家留地")
    for i, j in reserve:
        if h.blocks[i,-1,j] != GRAVEL:
            raise ValueError(("街道占用预留地", i, j))
        h.blocks[i,-1,j] = GRASS
    h.stops["留地临巷口"] = (31,0,22)
    h.views = [
        ("站在原入口", (32.5, 2.65, -.5), (29.5, 2, 17)),
        ("巷内看留地", (22.5, 1.65, 22.5), (39, 1.7, 24)),
        ("两户之间", (29.5, 1.65, 22.5), (10, 3, 22)),
        ("折街集场", (33, 2.6, 60), (12, 2.2, 57)),
        ("卸货坪", (36.5, 2.65, 58.5), (52, 2.8, 55)),
    ]
    return h
