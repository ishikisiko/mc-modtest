"""双院水廊宅。西廊从岸上伸到池心，茶亭朝月洞门的一面接露桥。"""

from tools.architecture_kit import Frame, Piece, ring
from tools.architecture_kit.drawing import skirt
from tools.architecture_kit.pitched import GALLERY, pitched

from .craft import DIRT, EAST, FLAG, GRASS, GRAVEL, NORTH, SOUTH, STONE, WATER, WEST, House, Style, mc, rect


def _grounds(home):
    # 入口与西厨之间有一条沿岸的近路。水从桥下穿过，绕过东边的小洲。
    home.pave((7, 0, 13, 9), GRAVEL)
    home.pave((9, 0, 11, 10))
    home.path([(8, 8), (6, 8), (6, 18), (10, 18)])
    home.pave((7, 16, 11, 20))
    home.pave((15, 22, 39, 27), STONE)
    home.pave((15, 24, 39, 26))
    home.pave((24, 22, 28, 27))
    home.pond([
        (5, 5, 23, 36), (6, 6, 18, 43), (7, 7, 16, 47), (8, 9, 14, 48),
        (10, 11, 13, 50), (12, 15, 13, 51), (16, 17, 13, 50),
        (18, 19, 15, 49), (20, 20, 16, 46), (21, 21, 18, 38), (22, 22, 20, 35),
    ])
    for strip in ((35, 8, 39, 10), (36, 7, 38, 11), (34, 9, 40, 9)):
        home.pave(strip, DIRT, -2)
        home.pave(strip, GRASS)
    home.pave((24, 22, 28, 22), STONE)

    # 前墙在池边降成石栏，让门外可以望见亭顶。其余三面用矮粉墙收边。
    home.screen(10, 3, 8, gate=True)
    for x, z, turn, corner in ring(1, 54, 3, 50, mitred=True):
        if z == 3 and not corner:
            if x > 18:
                home.join(x, 0, z, "dressed", "end_post" if x % 6 == 0 else "balustrade")
            continue
        home.set(x, 0, z, STONE)
        home.join(x, 1, z, "whitewash", "corner" if corner else "infill", turn)
        home.join(x, 2, z, "rain_tile", "hip" if corner else "ridge", turn)
    gate = Frame()
    for x in (7, 13):
        gate.column(x, 5, 0, 4)
        gate.put(x, 4, 4, "cedar", "beam", 1)
    home.frame(gate)
    home.stops["门厅"] = (10, 0, 7)

    # 南岸的石埠承接短桥和东西两翼，月洞后的竹径直达正厅。
    home.screen(26, 27, 11)
    home.cover(26, 5, 27, 4, 2)
    for x in (38, 39):
        home.set(x, 0, 27, STONE)
        for y in range(1, 4):
            home.join(x, y, 27, "whitewash", "infill")
        home.join(x, 4, 27, "rain_tile", "ridge")
    for left, right in ((16, 23), (29, 38)):
        for x in range(left, right+1):
            home.join(x, 0, 23, "dressed", "finial" if x in (left, right) else "parapet")
    home.path([(26, 28), (26, 34)], block=FLAG)
    home.path([(26, 32), (38, 32), (38, 34), (46, 34)])
    home.path([(46, 33), (46, 39), (42, 39), (42, 43), (40, 43)])
    home.pave((23, 34, 29, 35))
    home.stops["月洞门前"] = (26, 0, 25)
    home.stops["竹院"] = (26, 0, 32)


def _pier(home, x, z):
    if home.blocks[x, -1, z] == WATER:
        home.blocks[x, -1, z] = Piece("cedar", "foot").state(wet=True, flooded=True)


def _tile_ring(roof, cx, cz, rx, rz, y, slope):
    """瓦当在檐角前一格起翘，戗脊沿两条对角线斜接。"""
    for x, z, turn, corner in ring(cx-rx, cx+rx, cz-rz, cz+rz):
        dx, dz = x-cx, z-cz
        if slope == "drip":
            near_tip = rx-abs(dx) + rz-abs(dz) == 1
            cut = "tip" if corner else "rise" if near_tip else "drip"
        elif corner and slope == "high":
            cut = "hip_right" if dx*dz > 0 else "hip_left"
        else:
            cut = ("rib_" if corner else "roll_") + slope
        roof.put(x, y, z, "rain_tile", cut, turn)
        if slope in ("low", "steep"):
            roof.put(x, y-1, z, "cedar", "purlin", turn)


def _pavilion_roof(home):
    """攒尖顶从四角收坡，檐下只在柱列和两道过心梁上铺板。"""
    roof = Frame()
    for x, z in rect(22, 9, 30, 17):
        if x in (22, 26, 30) or z in (9, 13, 17):
            roof.put(x, 7, z, "cedar", "deck")
    for radius, level, slope in ((5, 8, "drip"), (4, 8, "high"), (3, 9, "low"),
                                  (2, 9, "high"), (1, 10, "steep")):
        _tile_ring(roof, 26, 13, radius, radius, level, slope)
    for y in (8, 9, 10):
        roof.put(26, y, 13, "cedar", "post")
    roof.put(26, 11, 13, "rain_tile", "foot")
    roof.put(26, 12, 13, "rain_tile", "crown")
    home.frame(roof, cover=True)


def _water_walk(home):
    frame = Frame()
    for bounds in ((8, 11, 21, 15), (22, 9, 30, 17), (24, 18, 28, 21)):
        for x, z in rect(*bounds):
            frame.put(x, 1, z, "cedar", "deck", int(z >= 18))
    home.pave((8, 11, 12, 15), STONE, 0)
    home.steps_up(9, 9, 0, 2)
    home.steps_up(9, 17, 0, 2, face=NORTH)
    home.steps_up(25, 23, 0, 2, face=NORTH)
    for x in (24, 28):
        home.set(x, 0, 22, STONE)
        home.join(x, 1, 22, "dressed", "lantern")

    # 桥上净宽三格。入口一跨前后敞开，尽端的横梁插入亭西的双柱之间。
    for z in (11, 15):
        for x in range(8, 22):
            if x in (8, 12, 16, 20):
                frame.column(x, z, 2, 4)
                if x > 12:
                    _pier(home, x, z)
                    frame.put(x, 0, z, "cedar", "post")
            else:
                lamp = x in (14, 18)
                frame.put(x, 4, z, "cedar", "lintel" if lamp else "beam")
                if lamp:
                    frame.put(x, 3, z, "lantern", "lamp")
                if x > 12:
                    frame.put(x, 2, z, "cedar", "rail")
    for z in range(12, 15):
        frame.put(8, 2, z, "cedar", "bench", 1)
        for x in (8, 12, 16, 20):
            frame.put(x, 4, z, "cedar", "beam", 1)
    home.cover(14, 5, 13, 6, 3)

    posts = {(22, 11), (22, 15), (24, 17), (28, 17), (26, 9), (30, 13)}
    lights = {(24, 9), (28, 9), (30, 11), (30, 15)}
    for x, z, turn, corner in ring(22, 30, 9, 17):
        if corner or (x, z) in posts:
            frame.column(x, z, 2, 6)
            if x == 22 and z in (11, 15):
                frame.pieces[x, 4, z] = Piece("cedar", "through")
            _pier(home, x, z)
            frame.put(x, 0, z, "cedar", "post")
            continue
        lamp = (x, z) in lights
        frame.put(x, 6, z, "cedar", "lintel" if lamp else "beam", turn)
        if lamp:
            frame.put(x, 5, z, "lantern", "lamp")
        if not (x == 22 and 12 <= z <= 14 or z == 17 and 25 <= x <= 27):
            frame.put(x, 2, z, "cedar", "rail", turn)
    for x in (24, 28):
        for z in range(18, 22):
            frame.put(x, 2, z, "cedar", "bollard" if z == 21 else "rail", 1)
        _pier(home, x, 21)
        frame.put(x, 0, 21, "cedar", "post")
    for x in range(23, 26):
        frame.put(x, 2, 10, "cedar", "bench")
    frame.put(28, 2, 12, "greenwood", "low")
    frame.put(28, 2, 13, "greenwood", "reading")
    for z in (12, 13):
        frame.put(27, 2, z, "indigo", "pad")
        frame.put(29, 2, z, "felt", "pad")
    home.frame(frame)
    _pavilion_roof(home)
    home.stops.update({"水廊": (15, 2, 13), "池心茶亭": (26, 2, 13), "露桥": (26, 2, 20)})


def _porch(home, fixed, posts, inward, *, along_z=False):
    """按各门的位置定柱距，檐柱与墙之间留一格穿行，柱头上方用短枋拉回墙内。"""
    frame = Frame()
    lamps = {(posts[0]+posts[1])//2, (posts[-2]+posts[-1]+1)//2}
    for i in range(posts[0], posts[-1]+1):
        x, z = (fixed, i) if along_z else (i, fixed)
        if i in posts:
            frame.column(x, z, 1, 5)
            dx, dz = (inward, 0) if along_z else (0, inward)
            frame.put(x+dx, 5, z+dz, "cedar", "beam", int(not along_z))
        else:
            frame.put(x, 5, z, "cedar", "lintel" if i in lamps else "beam", int(along_z))
            if i in lamps:
                frame.put(x, 4, z, "lantern", "lamp")
    home.frame(frame)


def _west_wing(home):
    home.pave((3, 21, 14, 43), home.style.floor, 0)
    home.room((4, 22, 12, 42), 1, {NORTH: (8,), EAST: (25, 37)})
    _porch(home, 14, (22, 27, 32, 35, 39, 42), -1, along_z=True)
    home.cover(8, 6, 32, 12, 7, 1, close=True)
    home.steps_up(7, 20, 0, 1)
    home.steps_up(15, 24, 0, 1, face=WEST)
    home.pave((15, 36, 15, 42), home.style.floor, 0)
    for x in range(5, 12):
        for y in range(1, 6):
            if y == 5 or x not in (7, 8, 9):
                home.join(x, y, 32, "whitewash", "header" if y == 5 else "infill")
    for z, name in enumerate(("barrel", "crafting_table", "furnace", "smoker", "barrel"), 26):
        props = {}
        if name == "barrel":
            props = dict(facing="up", open=False)
        elif name in ("furnace", "smoker"):
            props = dict(facing="east", lit=False)
        home.set(5, 1, z, mc(name, **props))
    home.table(8, 1, 26)
    for z in (34, 35, 36, 38, 39, 40):
        for y in (1, 2):
            home.set(5, y, z, mc("barrel", facing="east", open=False))
    home.shelves(11, 1, 41, 5)
    home.set(11, 1, 34, mc("crafting_table"))
    home.set(10, 1, 34, mc("barrel", facing="up", open=False))
    home.stops.update({"西厨": (8, 1, 29), "储藏间": (8, 1, 37)})


def _studio(home):
    # 书斋的北檐伸到水上，最外一排留作露台，南门通竹院东侧的小径。
    home.pave((40, 20, 52, 31), home.style.floor, 0)
    home.pave((40, 17, 52, 19), Piece("cedar", "deck").state(), 0)
    home.room((41, 21, 51, 29), 1, {NORTH: (46,), WEST: (25,), SOUTH: (46,)}, glass=True)
    _porch(home, 19, (41, 44, 48, 51), 1)
    _porch(home, 31, (41, 44, 48, 51), -1)
    home.cover(46, 6, 25, 7, 7, close=True)
    home.steps_up(39, 24, 0, 1, face=EAST)
    home.steps_up(45, 32, 0, 1, face=NORTH)
    for x in range(40, 53):
        home.join(x, 1, 17, "cedar", "bollard" if x in (40, 52) else "rail")
    for x in (40, 52):
        for z in range(18, 21):
            home.join(x, 1, z, "cedar", "rail", 1)
    for x in (41, 46, 51):
        _pier(home, x, 17)
        _pier(home, x, 19)
    for x in (42, 43, 44, 48, 49, 50):
        home.join(x, 1, 18, "cedar", "bench")
    home.shelves(50, 1, 22, 7, 1)
    home.shelves(44, 1, 28, 3)
    desk = Frame()
    desk.desk(48, 1, 23, 4, "pine", 1)
    desk.put(49, 1, 25, "pine", "chair", 1)
    desk.put(43, 1, 23, "pine", "reading")
    desk.put(43, 1, 24, "felt", "pad")
    home.frame(desk)
    home.stops.update({"东书斋": (46, 1, 25), "临池露台": (46, 1, 18)})


def _upper_roof(home):
    """后楼收山两格。上部双坡的檐口换成接坡瓦，下部四边绕檐。"""
    roof = Frame()
    pitched(roof, (27, 13, 43), 9, GALLERY, 0, "rain_tile", ends="horn")
    for x in range(18, 37):
        cut = "rib_low" if x in (18, 36) else "roll_low"
        for z, turn in ((38, 2), (48, 0)):
            roof.pieces[x, 14, z] = Piece("rain_tile", cut, turn)
            roof.put(x, 13, z, "cedar", "purlin", turn)
    _tile_ring(roof, 27, 43, 11, 7, 13, "drip")
    _tile_ring(roof, 27, 43, 10, 6, 13, "high")
    for x, z in rect(17, 37, 37, 49):
        if x in (17, 18, 23, 27, 31, 36, 37) or z in (37, 49) or 40 <= z <= 47:
            roof.put(x, 12, z, "cedar", "deck")
    for x in (23, 32):
        roof.put(x, 11, 43, "lantern", "lamp")
    for x in (18, 36):
        for z in range(39, 48):
            for y in range(13, 17):
                stock = roof.pieces.get((x, y, z))
                if stock and stock.material == "rain_tile":
                    break
                if not stock:
                    cut = "shutter" if y == 14 and 41 <= z <= 45 else "infill"
                    roof.put(x, y, z, "whitewash", cut, 1)
    home.frame(roof, cover=True)


def _residence(home):
    # 下层围廊比二楼多出两格，腰檐托住一圈挑檐，上层看池的栏杆连续封口。
    home.pave((16, 36, 38, 48), home.style.floor, 0)
    home.room((17, 39, 37, 47), 1, {NORTH: (26,), WEST: (41,), EAST: (43,)})
    _porch(home, 37, (17, 21, 24, 28, 33, 37), 1)
    home.steps_up(24, 35, 0, 1, 5)
    home.steps_up(39, 42, 0, 1, face=WEST)
    skirt_frame = Frame()
    skirt(skirt_frame, 16, 38, 35, 49, 6, "rain_tile")
    home.frame(skirt_frame, cover=True)
    home.steps_up(19, 44, 1, 6, 2, EAST, "spruce", indoor=True)
    for x, z in rect(18, 37, 36, 47):
        if 21 <= x <= 24 and z in (44, 45):
            continue
        home.set(x, 6, z, home.style.floor)
    for x in range(20, 25):
        for z in (43, 46):
            home.join(x, 7, z, "cedar", "rail")
    for z in (44, 45):
        home.join(20, 7, z, "cedar", "rail", 1)
    home.room((18, 40, 36, 47), 7, {NORTH: (23, 31)}, glass=True)
    home.colonnade(18, 36, 37, 7, 5, False, rail=True)
    for x in (18, 36):
        for z in (38, 39):
            home.join(x, 7, z, "cedar", "rail", 1)
    _upper_roof(home)
    for z in range(41, 47):
        for y in range(7, 12):
            if z in (42, 43) and y < 10:
                continue
            cut = "panel" if y in (7, 11) else "sash"
            home.join(28, y, z, "pine", cut, 1)
    home.table(28, 1, 43)
    home.shelves(36, 1, 46, 5)
    home.join(34, 1, 41, "greenwood", "low")
    home.join(35, 1, 41, "indigo", "pad")
    home.join(33, 1, 41, "indigo", "pad")
    home.shelves(27, 7, 46, 3)
    home.join(26, 7, 41, "pine", "reading")
    home.join(26, 7, 42, "felt", "pad")
    home.bed(32, 7, 45, "cyan")
    home.join(31, 7, 46, "pine", "cabinet", 2)
    home.shelves(35, 7, 42, 3, 1)
    home.stops.update({"正厅": (26, 1, 41), "楼梯口": (18, 1, 44), "楼上小间": (25, 7, 44),
                       "卧房": (32, 7, 43), "二楼檐廊": (26, 7, 38)})


def _ceilings(home):
    # 两厢的屋架高于墙头，横梁之间补齐木顶棚，从檐廊仍能看见坡底。
    ceiling = Frame()
    for bounds in ((4, 22, 12, 42), (41, 21, 51, 29)):
        for x, z in rect(*bounds):
            if (x, 6, z) not in home.roof:
                ceiling.put(x, 6, z, "pine", "deck")
    home.frame(ceiling, cover=True)
    for x, start, end in ((8, 23, 31), (8, 33, 41), (46, 22, 28), (28, 40, 46), (34, 40, 46)):
        lamp = (start+end)//2
        for z in range(start, end+1):
            home.join(x, 5, z, "cedar", "lintel" if z == lamp else "beam", 1)
        home.join(x, 4, lamp, "lantern", "lamp")


def _garden(home):
    home.garden(
        [(4, 12, "donghuang_3"), (37, 8, "cherry"), (50, 7, "lingyue_3"),
         (5, 46, "donghuang_4"), (12, 47, "lingyue_1"), (44, 46, "beiyuan_4"),
         (51, 43, "donghuang_1"), (50, 36, "lingyue_4")],
        [(4, 6), (3, 10), (4, 15), (4, 17), (15, 7), (18, 5), (22, 5), (40, 9),
         (36, 10), (38, 8), (47, 6), (50, 9), (52, 12), (52, 15), (17, 21),
         (18, 32), (19, 34), (23, 31), (29, 30), (33, 34), (41, 36), (44, 37),
         (49, 37), (49, 43), (48, 46), (42, 47), (40, 46), (13, 45), (6, 48),
         (3, 2), (4, 1), (5, 2), (16, 2), (17, 2), (19, 1), (21, 2), (22, 2),
         (47, 2), (49, 2), (50, 1), (51, 2), (52, 2)],
        [(16, 30, 7), (17, 31, 6), (18, 30, 9), (19, 31, 7), (20, 30, 7),
         (21, 33, 6), (22, 34, 8), (22, 32, 5), (23, 33, 7),
         (30, 29, 6), (31, 30, 8), (32, 29, 6), (34, 30, 4), (35, 29, 5),
         (39, 37, 7), (40, 38, 8), (41, 37, 6), (49, 40, 8), (50, 39, 6), (51, 40, 7)],
    )
    for x, z in ((16, 9), (17, 9), (20, 18), (18, 19), (19, 19), (28, 7),
                 (32, 15), (33, 15), (34, 14), (41, 10), (42, 11), (46, 14)):
        home.set(x, 0, z, mc("lily_pad"))
    for x, z in ((14, 7), (35, 9), (38, 11), (51, 10), (17, 33), (20, 31),
                 (35, 30), (41, 38), (48, 43), (49, 44), (50, 44)):
        home.join(x, 0, z, "slate", "rock")
    home.lanterns((8, 0, 10), (12, 0, 10), (13, 0, 18), (23, 0, 34), (29, 0, 34), (44, 0, 36))


def build(info):
    home = House(info, Style("rain_tile", "cedar"), 10,
                 "沿西岸木廊走到池心茶亭，右转过桥，穿过月洞门便是竹院。站在卧房外的檐廊上能望见池中的樱树。")
    _grounds(home)
    _water_walk(home)
    _west_wing(home)
    _studio(home)
    _residence(home)
    _ceilings(home)
    _garden(home)
    home.views = [
        ("廊下望茶亭", (10.5, 3.62, 13.5), (26.5, 3.6, 13.5)),
        ("亭中看月洞", (26.5, 3.62, 14.5), (26.5, 3, 28)),
        ("隔水看茶亭", (41.5, 2.62, 18.35), (28, 4.9, 12)),
        ("竹院小径", (36.5, 1.62, 32.5), (23, 4.5, 37)),
        ("楼梯与隔扇", (19.5, 8.62, 41.5), (28, 8.35, 44)),
        ("楼上看水", (35, 8.62, 38.1), (32, 3.7, 14)),
    ]
    return home
