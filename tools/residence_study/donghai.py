"""东海西宅巷：北面有补网架和上架待修的渔舟，南院在自家廊前晒鱼。"""

from tools.architecture_kit import Frame

from .craft import EAST, FLAG, GRAVEL, NORTH, WEST, Style, mc
from .ward import Ward


def net_shed(h):
    h.pave((27, 3, 58, 31), FLAG)
    h.pave((28, 5, 56, 15), mc("dark_oak_planks"))
    h.porch(42, 0, 10, 14, 5, openings=(37, 47))
    for x in (31, 39, 47):
        frame = Frame()
        for u in (x, x+5):
            frame.column(u, 8, 0, 3)
        for u in range(x+1, x+5):
            frame.put(u, 3, 8, "cedar", "lintel")
            for y in (1, 2):
                frame.put(u, y, 8, "net", "hanging_net")
        h.frame(frame)
        h.desk(x+1, 0, 11, 4)
        h.join(x+2, 1, 11, "bronze", "winch")
        h.join(x+4, 1, 11, "indigo", "pad")
    h.barrels(53, 0, 9, 3, turn=1, height=2)
    # 三组枕木横托船底，舷板向两头收拢。两端挑高，船中留三道横凳。
    h.pave((30, 18, 55, 26), mc("andesite"))
    for x in (36, 42, 48):
        for z in range(19, 26):
            h.set(x, 0, z, mc("stripped_dark_oak_log", axis="z"))
    for x in range(32, 53):
        distance = abs(x-42)
        beam = min(3, 10-distance)
        for z in range(22-beam, 23+beam):
            h.join(x, 1, z, "spruce", "deck")
            if abs(z-22) == beam:
                h.set(x, 2, z, mc("dark_oak_planks"))
                if beam:
                    h.join(x, 3, z, "spruce", "gunwale", 2 if z < 22 else 0)
                else:
                    h.set(x, 3, z, mc("dark_oak_stairs", facing="west" if x < 42 else "east",
                                      shape="straight", half="bottom", waterlogged=False))
            elif x in (36, 42, 48):
                h.set(x, 2, z, mc("spruce_slab", type="top", waterlogged=False))
    h.set(39, 2, 22, mc("barrel", facing="up", open=False))
    h.set(45, 2, 23, mc("barrel", facing="up", open=False))
    h.barrels(29, 0, 19, 4, turn=1)
    h.barrels(54, 0, 25, 3, turn=1)
    h.join(54, 0, 22, "bronze", "winch", 1)
    h.stops.update({"补网桌": (43, 0, 12), "网架": (37, 0, 9),
                    "船架": (43, 0, 27), "绞盘": (54, 0, 23)})


def lane_homes(h):
    h.pave((3, 5, 20, 29), GRAVEL)
    h.pave((18, 5, 23, 29), FLAG)
    for z in h.row(11, 1, 16, EAST):
        h.steps_up(18, z-1, 0, 1, face=WEST)
        h.kitchen(9, 1, z+3)
        h.bed(8, 1, z-3, "light_blue")
        h.tea(12, 1, z)
    h.pave((20, 17, 25, 34), FLAG)
    h.pave((2, 31, 22, 35), FLAG)
    h.pave((6, 35, 16, 64), GRAVEL)
    h.hall("小院正屋", (11, 58), (7, 3), 1, {NORTH: (11,)})
    h.steps_up(10, 52, 0, 1)
    h.kitchen(11, 1, 60)
    h.bed(5, 1, 58, "cyan")
    h.tea(8, 1, 57)
    # 晒鱼架放在洗网池外侧，正屋到主巷的过道从池的东面经过。
    h.pond([(41, 45, 5, 11), (42, 44, 12, 13)])
    h.pave((14, 34, 17, 51), FLAG)
    h.pave((10, 49, 24, 51), FLAG)
    frame = Frame()
    for x in (4, 8, 12):
        frame.column(x, 47, 0, 2)
    for x in (5, 6, 7, 9, 10, 11):
        frame.put(x, 2, 47, "cedar", "beam")
        frame.put(x, 1, 47, "fish", "fish")
    h.frame(frame)
    h.barrels(4, 0, 48, 3)
    h.stops.update({"北坊": (10, 1, 11), "南坊": (10, 1, 21),
                    "池东晾架": (13, 0, 47), "留地旁": (26, 0, 47)})


def build(plan, wares):
    h = Ward(plan, Style("ink_tile", "cedar", "whitewash", floor=mc("dark_oak_planks")),
             "从东口进来，朝北能看见上架的木船，后面长棚里挂着三幅渔网。沿西边的坊屋往南转，晾鱼杆旁有一方洗网池。")
    h.pave((23, 1, 26, 65), GRAVEL)
    h.pave((25, 31, 62, 35), GRAVEL)
    h.pave((26, 36, 26, 63), FLAG)
    net_shed(h)
    lane_homes(h)
    h.set(31, 0, 17, wares["竹器竹篓"])
    h.set(30, 0, 17, wares["竹器竹篓"])
    for x in (4, 5, 6):
        h.set(x, 1, 48, wares["鱼 · 陈列"])
    h.garden([(61, 9, "donghai_2"), (60, 22, "donghai_3"), (60, 30, "donghai_4"),
              (20, 41, "donghai_1"), (5, 38, "donghai_3"), (20, 66, "donghai_2")],
             [(18, 41), (18, 42), (21, 43), (20, 61), (21, 61), (60, 13)])
    for x, z in ((26, 30), (26, 36), (57, 30), (22, 36), (22, 54), (22, 61)):
        h.join(x, 0, z, "limestone", "post_light")
    h.rail(5, 0, 65, 12, material="limestone")
    h.views = [
        ("西宅巷口", (65.1, 1.7, 36.5), (39, 1.8, 31)),
        ("船架与网棚", (54.5, 7.8, 32.5), (41, 2.1, 17)),
        ("网架下", (37.5, 1.7, 14.2), (43, 1.9, 7)),
        ("两户前廊", (24, 1.8, 28), (14, 3, 13)),
        ("洗网池", (15.5, 1.8, 39.5), (8, 2, 53)),
    ]
    return h
