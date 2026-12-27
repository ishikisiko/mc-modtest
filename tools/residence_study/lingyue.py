"""灵岳原宅田。果菜摊已经在分包内，新茶廊退到摊后的上一级石台。"""

from .craft import EAST, FLAG, GRASS, GRAVEL, NORTH, SOUTH, STONE, Style, mc
from .ward import Ward


def homes(h):
    # 两组门阶分别接入北台。分户墙正下方的台壁前有一座夹在两段石阶间的树池。
    h.plinth((6, 6, 28, 18), 2, mc("tuff_bricks"))
    doors = h.row(17, 3, 12, SOUTH)
    for x in doors:
        h.steps_up(x-1, 21, 0, 3, face=NORTH)
        h.pave((x-2, 22, x+2, 28), FLAG)
    h.bed(8, 3, 9, "cyan")
    h.kitchen(11, 3, 9, "south")
    h.tea(14, 3, 13)
    h.shelves(8, 3, 12, 3, turn=1)
    h.bed(24, 3, 9, "blue")
    h.kitchen(18, 3, 9, "south")
    h.table(21, 3, 12)
    h.join(25, 3, 14, "pine", "reading")
    h.join(25, 3, 13, "indigo", "pad")
    h.pave((8, 26, 18, 28), FLAG)
    h.pave((20, 24, 35, 25), GRAVEL)
    h.pave((29, 10, 33, 25), GRAVEL)
    h.garden([(4, 23, "lingyue_1"), (17, 22, "lingyue_2"), (32, 5, "lingyue_5")],
             [(5, 22), (6, 22), (18, 22), (16, 21), (28, 21), (27, 21)],
             [(3, 7, 6), (3, 9, 7), (4, 10, 6), (3, 14, 4), (4, 15, 5)])
    h.stops.update({"西户窗下": (11, 3, 13), "东户灶前": (20, 3, 10), "北台廊下": (17, 3, 17)})


def tea_gallery(h):
    # 水渠贴着西侧石脚，临水一排檐柱间留开口，来客可由正阶或池边小梯上台。
    h.pond([(6, 8, 40, 42), (9, 20, 39, 43), (21, 24, 39, 42), (25, 25, 40, 41)])
    h.plinth((44, 6, 60, 27), 3, mc("tuff_bricks"))
    h.pave((44, 6, 60, 27), FLAG, -1)
    h.porch(52, 3, 16, 10, 7, turn=1, openings=(17,))
    h.steps_up(50, 30, 0, 3, width=5, face=NORTH)
    h.steps_up(41, 17, 0, 3, face=EAST)
    h.pave((37, 16, 43, 20), STONE)
    h.pave((37, 17, 40, 19), FLAG)
    h.rail(44, 3, 7, 9, turn=1)
    h.rail(44, 3, 21, 7, turn=1)
    h.rail(60, 3, 7, 20, turn=1)
    h.rail(45, 3, 27, 5)
    h.rail(55, 3, 27, 5)
    h.desk(50, 3, 13, 5)
    h.shelves(55, 3, 9, 7)
    h.join(53, 4, 13, "stove", "stove")
    h.set(51, 4, 13, mc("potted_bamboo"))
    for x, z in ((48, 12), (56, 13), (48, 22), (56, 22)):
        h.tea(x, 3, z)
        h.join(x, 7, z, "lantern", "lamp")
    for x, z in ((49, 18), (55, 18)):
        h.join(x, 3, z, "pine", "low")
        h.join(x-1, 3, z, "indigo", "pad")
        h.join(x+1, 3, z, "indigo", "pad")
    h.pave((39, 31, 59, 34), FLAG)
    h.pave((50, 31, 54, 38), FLAG)
    h.pave((36, 29, 43, 32), GRAVEL)
    h.pave((36, 4, 38, 15), GRASS)
    h.pave((43, 30, 45, 34), GRASS)
    h.garden([(38, 6, "lingyue_3"), (38, 13, "lingyue_2"), (60, 31, "lingyue_1"),
              (44, 33, "lingyue_4")], [(40, 26), (41, 27), (43, 30), (45, 31)])
    h.stops.update({"临渠石桥": (40, 0, 18), "廊下茶席": (49, 3, 22),
                    "茶柜": (52, 3, 14), "上台南阶": (52, 3, 27)})


def build(plan, wares):
    h = Ward(plan, Style("ink_tile", "pine", "green_plaster"),
             "从南侧石阶下来，穿过歇脚院就能到原来的果菜摊。沿水渠往北走，池边小梯和正面宽阶都通向高处的茶廊。")
    h.steps_up(31, 71, 0, 1, face=SOUTH)
    h.pave((32, 27, 38, 68), GRAVEL)
    homes(h)
    tea_gallery(h)
    h.set(52, 4, 13, wares["茶 · 陈列"])
    h.set(54, 4, 13, wares["陶 · 陈列"])
    # 东南角两摊之间有一个穿堂，正对石桌和水池。铺面在 x=51 处接回原街。
    h.pave((38, 39, 50, 70), GRAVEL)
    h.pave((37, 54, 50, 56), FLAG)
    h.pave((40, 42, 48, 50), FLAG)
    h.porch(44, 0, 46, 5, 4, height=4)
    h.tea(42, 0, 46)
    h.tea(46, 0, 46)
    h.join(44, 3, 46, "lantern", "lamp")
    h.pond([(59, 61, 42, 48), (62, 64, 43, 47)])
    h.pave((37, 36, 40, 40), GRASS)
    h.pave((37, 58, 41, 65), GRASS)
    h.pave((39, 67, 47, 70), GRASS)
    h.pave((32, 30, 33, 37), GRASS)
    h.garden([(38, 38, "lingyue_1"), (39, 60, "lingyue_4"), (43, 68, "lingyue_5")],
             [(33, 32), (33, 33), (41, 60), (40, 61), (41, 62)])
    h.lanterns((33, 0, 41), (33, 0, 57), (38, 0, 53), (38, 0, 57), (49, 0, 31), (55, 0, 31))
    h.stops.update({"留地旁": (32, 0, 50), "池边歇脚院": (44, 0, 47),
                    "原菜摊前": (61, 0, 46), "原果摊前": (61, 0, 65), "摊间穿堂": (56, 0, 55)})
    h.views = [
        ("南巷口", (32.5, 2.6, 73.4), (36, 2.8, 42)),
        ("果菜摊", (62.5, 1.7, 55.7), (57, 2.7, 44)),
        ("临渠小梯", (36.5, 4.5, 26), (50, 5.5, 15)),
        ("茶廊", (52.4, 4.7, 22.5), (51, 4.5, 12)),
        ("北台两户", (28, 2.2, 28), (16, 4.5, 12)),
    ]
    return h
