"""岩台水庭居。前池两岸以栈道相连，东边的泉水从亭下岩缝流入池中。"""

from tools.architecture_kit import Frame, Piece, ring

from .craft import DIRECTIONS, DIRT, EAST, GRASS, GRAVEL, NORTH, SOUTH, WATER, House, Style, mc, rect


TUFF = mc("tuff")
STONE = mc("polished_andesite")
MOSS = mc("moss_block")


def _waterfront(home):
    home.path([(13, 1), (13, 7), (18, 7), (18, 10)])
    home.pave((11, 2, 15, 6), STONE)
    home.pave((16, 9, 20, 10), STONE)
    home.pond([
        (4, 4, 34, 40), (5, 6, 29, 43), (7, 7, 25, 45), (8, 9, 23, 46),
        (10, 10, 21, 47), (11, 12, 17, 47), (13, 15, 14, 49), (16, 18, 14, 48),
        (19, 20, 14, 46), (21, 22, 16, 44), (23, 23, 21, 37), (24, 24, 23, 30),
        (25, 25, 25, 28),
    ])
    # 池底是黏土。西岸在廊柱下收直，东岸沿山脚留一圈裸岩。
    for (x, y, z), state in home.blocks.items():
        if y != -1 or state != GRASS:
            continue
        if any(home.blocks.get((x+dx, -1, z+dz)) == WATER
               for dx, dz in ((-1, 0), (1, 0), (0, -1), (0, 1))):
            home.blocks[x, -1, z] = GRAVEL if z < 10 and x < 37 else TUFF
    home.pave((3, 9, 15, 25), mc("tuff_bricks"))

    # 四柱门廊两边的矮墙止于松树和石滩，入门后向东转到第一段栈道。
    gate = Frame()
    for z in (3, 5):
        for x in (11, 15):
            gate.column(x, z, 0, 3)
        for x in (12, 13, 14):
            gate.put(x, 3, z, "cedar", "beam" if x == 13 else "lintel")
            if x != 13:
                gate.put(x, 2, z, "lantern", "lamp")
    for x in (11, 15):
        gate.put(x, 3, 4, "cedar", "beam", 1)
    for x in (*range(6, 12), *range(15, 21)):
        home.pave((x, 4, x, 4), TUFF)
        home.set(x, 0, 4, home.style.footing)
        gate.put(x, 1, 4, "cedar", "lattice" if x in (8, 9, 17, 18) else "panel")
        gate.put(x, 2, 4, home.style.tile, "ridge")
    home.frame(gate)
    home.cover(13, 4, 4, 4, 2)
    home.steps_up(17, 10, 0, 1, block="polished_andesite")
    home.stops["门廊"] = (13, 0, 4)


def _mountain(home):
    # 数值是各处的落脚高度。岩层在水里分成两道石指，分别承托茶亭两根前柱。
    levels = {}
    paving = {}

    def shelf(h, *strips):
        for z0, z1, x0, x1 in strips:
            for p in rect(x0, z0, x1, z1):
                levels[p] = h

    shelf(1, (24, 25, 1, 2), (25, 25, 16, 22), (26, 27, 1, 30), (28, 45, 1, 49),
          (46, 47, 5, 44), (23, 27, 28, 50), (20, 22, 35, 50), (17, 19, 42, 48))
    shelf(2, (26, 26, 4, 6), (26, 27, 12, 14), (25, 27, 27, 30), (28, 43, 2, 48),
          (44, 46, 4, 45), (23, 27, 30, 49), (21, 22, 36, 49), (19, 20, 43, 47))
    shelf(3, (28, 36, 4, 46), (37, 45, 3, 44), (26, 27, 24, 28), (24, 27, 29, 48),
          (22, 23, 37, 47), (20, 21, 42, 46))
    shelf(4, (29, 42, 4, 45), (43, 45, 6, 40), (27, 28, 20, 38), (25, 27, 30, 47),
          (23, 24, 35, 46), (21, 22, 41, 45))
    shelf(5, (30, 44, 5, 41), (45, 45, 7, 30), (28, 29, 25, 47), (25, 27, 34, 46),
          (23, 24, 39, 45))
    shelf(6, (26, 27, 30, 42), (28, 30, 33, 45), (31, 40, 35, 45), (41, 43, 37, 42))
    shelf(7, (25, 27, 31, 36), (26, 30, 37, 46), (31, 37, 36, 44), (38, 41, 38, 43))
    shelf(8, (27, 28, 32, 36), (26, 27, 39, 44), (28, 32, 36, 45), (33, 38, 38, 43))
    shelf(9, (29, 34, 37, 44), (35, 37, 39, 43))
    shelf(10, (26, 28, 39, 45), (29, 30, 44, 45), (34, 37, 42, 44))
    shelf(11, (26, 27, 39, 45), (35, 36, 43, 44))
    shelf(1, (15, 17, 36, 39), (18, 19, 37, 40), (14, 16, 45, 47))
    shelf(2, (15, 17, 37, 39), (16, 19, 44, 47))
    shelf(3, (16, 17, 38, 39), (15, 18, 45, 47))
    shelf(4, (16, 17, 45, 46))
    shelf(5, (16, 16, 46, 46))

    # 西坡缓，东坡陡。几段向外伸出的石脊把边缘连起来，檐下仍有完整的走廊。
    shelf(0, (28, 31, 1, 1), (37, 39, 1, 1), (43, 45, 1, 2), (40, 45, 48, 49),
          (44, 45, 45, 47), (47, 47, 5, 12), (47, 47, 33, 44))
    shelf(2, (33, 36, 1, 3), (41, 43, 2, 4), (15, 16, 42, 44), (18, 19, 40, 42))
    shelf(3, (32, 35, 2, 3), (40, 41, 3, 4), (18, 21, 40, 44), (29, 34, 46, 49),
          (36, 39, 44, 47), (42, 44, 41, 45))
    shelf(4, (34, 35, 2, 3), (18, 20, 42, 45), (21, 22, 47, 48), (31, 32, 47, 49),
          (37, 39, 45, 46), (41, 43, 42, 44))
    shelf(5, (19, 20, 43, 44), (22, 24, 45, 47), (29, 33, 46, 47), (38, 39, 45, 45))
    shelf(6, (23, 25, 43, 44), (30, 32, 46, 46), (33, 34, 45, 46), (42, 42, 41, 42))
    shelf(7, (24, 25, 41, 43), (30, 31, 45, 46), (38, 39, 41, 43))

    # 两级跌水。上游和转折处都有槽底，最后两格水柱直接落到池面。
    for x in (32, 33):
        for z, h in ((26, 6), (25, 3), (24, 3), (23, 0)):
            levels[x, z] = h
        for z, y, level in ((26, 6, 0), (25, 6, 1), (25, 5, 8), (25, 4, 8),
                            (25, 3, 8), (24, 3, 1), (23, 3, 2), (23, 2, 8),
                            (23, 1, 8), (23, 0, 8)):
            home.set(x, y, z, mc("water", level=level))
    for x in (31, 34):
        levels[x, 24] = 5
        levels[x, 23] = 4

    # 桥头和主屋的前场各是一块平地。西侧的窄阶从厨房后门回到前场。
    for h, bounds, surface in (
        (1, (16, 23, 22, 25), STONE), (5, (5, 30, 30, 44), STONE),
        (5, (6, 33, 30, 45), home.style.floor), (9, (35, 30, 43, 34), STONE),
        (11, (39, 26, 45, 27), STONE),
    ):
        for p in rect(*bounds):
            levels[p] = h
            paving[p] = surface

    # 在山体中预留整段踏步及收边，踏步下按实际坡度填石。
    for x, z, bottom, rise, width, face in (
        (8, 26, 1, 4, 3, SOUTH), (16, 26, 1, 4, 5, SOUTH),
        (31, 31, 5, 4, 4, EAST), (40, 29, 9, 2, 4, NORTH),
    ):
        home.steps_up(x, z, bottom, rise, width, face, "polished_andesite")
        dx, dz = DIRECTIONS[face]
        for i in range(rise):
            for side in range(-1, width+1):
                p = x+dx*i+side*abs(dz), z+dz*i+side*abs(dx)
                if 0 <= side < width:
                    levels[p] = bottom
                    continue
                height = bottom+i+1
                levels[p] = height
                paving[p] = home.style.footing
                home.join(p[0], height, p[1], "dressed", "coping")

    # 浅水石洲与外岸石丛。
    shelf(1, (10, 12, 27, 30), (11, 12, 26, 26), (13, 13, 28, 30),
          (6, 7, 43, 46), (8, 9, 45, 47), (7, 8, 22, 23), (22, 22, 25, 26))
    shelf(2, (11, 12, 28, 29), (7, 8, 45, 46), (22, 22, 26, 26))
    shelf(3, (7, 7, 46, 46))
    groves = ((4, 29, "lingyue_4"), (34, 43, "beiyuan_4"), (39, 38, "lingyue_5"),
              (44, 35, "beiyuan_5"), (28, 11, "beiyuan_2"), (28, 26, "lingyue_1"),
              (2, 40, "lingyue_1"), (47, 37, "donghuang_2"), (49, 25, "lingyue_6"))
    for x, z, _ in groves:
        paving[x, z] = DIRT
    ferns = ((3, 31), (4, 37), (3, 39), (4, 43), (6, 28), (12, 28), (13, 28), (24, 26),
             (26, 27), (29, 27), (30, 26), (34, 27), (36, 28), (37, 27), (41, 25),
             (46, 27), (47, 27), (48, 24), (48, 29), (48, 33), (45, 37), (41, 39),
             (44, 40), (36, 43), (37, 44), (31, 42), (26, 11), (29, 13), (44, 6))
    for p in ferns:
        paving[p] = MOSS
    for (x, z), height in levels.items():
        if not height:
            continue
        home.blocks[x, -1, z] = TUFF
        for y in range(height-1):
            home.set(x, y, z, mc("andesite") if y == 2 else TUFF)
        # 岩台的缓坡留苔，垂直断面露石。
        drop = max(height-levels.get((x+dx, z+dz), 0) for dx, dz in DIRECTIONS)
        top = MOSS if drop <= 1 else TUFF
        home.set(x, height-1, z, paving.get((x, z), top))
    for x, z, sample in groves:
        home.tree(x, z, sample, levels[x, z])
    for i, (x, z) in enumerate(ferns):
        home.set(x, levels[x, z], z, mc(("fern", "azalea", "fern", "flowering_azalea")[i % 4]))
    for x, z in ((27, 10), (29, 12), (30, 12), (45, 8), (46, 7), (22, 8), (26, 22),
                 (30, 24), (34, 24), (36, 15), (39, 17), (44, 16), (47, 19), (48, 26),
                 (33, 27), (43, 36), (37, 41), (32, 45), (2, 33), (6, 27)):
        home.join(x, levels[x, z], z, "slate", "rock", (x+z) % 4)
    for lo, hi in ((5, 7), (11, 14), (22, 29)):
        for x in range(lo, hi+1):
            home.join(x, 5, 30, "dressed", "finial" if x in (lo, hi) else "parapet")
    for x in range(36, 40):
        home.join(x, 9, 30, "dressed", "finial" if x == 39 else "parapet")
    home.lanterns((15, 1, 25), (22, 1, 25), (15, 5, 30), (21, 5, 30),
                  (30, 5, 30), (35, 9, 30), (39, 11, 26), (45, 11, 26))
    home.stops.update({"阶前石坪": (18, 1, 24), "主屋前庭": (18, 5, 31),
                       "瀑边转台": (36, 9, 32), "亭后石径": (42, 11, 27)})
    return levels


def _water_walk(home):
    # 两次折向让开石洲。最东的一段加宽，留一排朝瀑布的坐凳。
    walk = set(rect(17, 11, 20, 17)) | set(rect(16, 13, 16, 21))
    walk.update(rect(17, 17, 22, 21))
    walk.update(rect(18, 22, 20, 22))
    walk.update(rect(23, 18, 25, 21))
    frame = Frame()
    for x, z in sorted(walk):
        frame.put(x, 0, z, "cedar", "deck")
    for x, z in ((17, 11), (20, 11), (17, 16), (20, 16), (17, 20), (21, 18),
                 (21, 21), (25, 18), (25, 21), (18, 22), (20, 22)):
        home.blocks[x, -1, z] = Piece("cedar", "foot").state(wet=True, flooded=True)
    for x in (23, 24):
        frame.put(x, 1, 18, "cedar", "bench")
    for x, z in ((20, 11), (20, 16), (22, 17), (25, 18), (25, 21), (21, 21), (17, 21)):
        frame.put(x, 1, z, "cedar", "bollard")
    for z in (12, 13, 14, 15):
        frame.put(20, 1, z, "cedar", "rail", 1)
    for x in (20, 21):
        frame.put(x, 1, 17, "cedar", "rail")
    home.frame(frame)
    home.stops.update({"水上栈道": (18, 1, 14), "观瀑坐台": (24, 1, 20)})


def _kitchen(home):
    home.pave((3, 9, 15, 25), home.style.floor, 0)
    home.room((5, 10, 13, 24), 1, {EAST: (14, 20), SOUTH: (9,)}, glass=True)
    for x in (3, 15):
        for z0 in (10, 18):
            home.colonnade(z0, z0+6, x, 1, 5, True, (z0+3,), rail=x == 3)
        home.join(x, 5, 17, "cedar", "beam", 1)
    home.cover(9, 6, 17, 9, 7, 1, close=True)
    home.kitchen(7, 1, 11, facing="south")
    home.table(9, 1, 20)
    for z in (13, 14, 15):
        home.set(6, 1, z, mc("barrel", facing="east", open=False))
    for x in (6, 7, 11, 12):
        home.join(x, 1, 17, "pine", "cabinet")
        for y in range(2, 5):
            home.join(x, y, 17, "cedar", "lattice")
        home.join(x, 5, 17, "cedar", "beam")
    for x in (8, 9, 10):
        home.join(x, 5, 17, "cedar", "beam")
    home.stops.update({"溪边厨房": (9, 1, 13), "储物柜": (7, 1, 15),
                       "用膳间": (11, 1, 20), "厨后小径": (9, 1, 25)})


def _main_house(home):
    # 正面当中五扇敞开，两侧房间从内厅进。卧房、书房各留一面连续的长窗。
    frame = Frame()
    windows = {(x, z) for x in (9, 10, 11, 12, 24, 25, 26, 27) for z in (35, 43)}
    windows.update((x, z) for x in (7, 29) for z in (37, 38, 39, 40, 41))
    studs = {(x, z) for x in (8, 13, 15, 21, 23, 28) for z in (35, 43)}
    frame.room(7, 29, 35, 43, 5, 5, home.style.wall, doors={(x, 35) for x in range(16, 21)},
               windows=windows, studs=studs, window_rows=(1, 2, 3))
    for x, z in windows:
        for y in (6, 7, 8):
            turn = frame.pieces[x, y, z].turn
            frame.pieces[x, y, z] = Piece("pine", "crosslight" if y == 8 else "glazed", turn)
    for x in (14, 22):
        for z in range(36, 43):
            if z in (37, 41):
                frame.column(x, z, 5, 9)
            else:
                frame.put(x, 9, z, "cedar", "beam", 1)
                if z in (36, 42):
                    frame.put(x, 5, z, "cedar", "panel", 1)
                    for y in (6, 7, 8):
                        frame.put(x, y, z, "cedar", "lattice", 1)
    home.frame(frame)
    for z in (33, 45):
        home.colonnade(7, 29, z, 5, 5, False, (18,) if z == 33 else (), rail=z == 45)
    _hip_roof(home, 18, 39, 10, 13, 7)

    home.bed(9, 5, 41, "cyan")
    home.join(12, 5, 36, "pine", "cabinet")
    home.join(11, 5, 36, "pine", "cabinet")
    home.table(18, 5, 40, "greenwood")
    home.shelves(28, 5, 42, 6)
    for x in (24, 25, 26):
        home.join(x, 5, 37, "pine", "reading" if x == 25 else "low")
    home.join(25, 5, 38, "indigo", "pad")
    for x in (16, 20):
        home.join(x, 5, 42, "pine", "cabinet")
        home.set(x, 6, 42, mc("lantern", hanging=False, waterlogged=False))
    for x in (5, 30):
        for z in range(35, 45):
            home.join(x, 5, z, "cedar", "rail", 1)
    home.stops.update({"起居厅": (18, 5, 37), "卧房": (10, 5, 39), "书房": (26, 5, 39)})


def _hip_roof(home, cx, cz, base, rx, rz):
    """四面收坡。长脊接两枚脊头，方亭中心留出小一圈的透气木格。"""
    roof = Frame()
    square = rx == rz
    tile = home.style.tile
    for inset in range(4 if square else rz):
        a, b = rx-inset, rz-inset
        for x, z, turn, corner in ring(cx-a, cx+a, cz-b, cz+b, mitred=True):
            y = base+1+inset//2
            if inset == 0:
                edge = a+b-abs(x-cx)-abs(z-cz)
                cut = "tip" if corner else "rise" if edge == 1 else "drip"
            elif inset % 2:
                cut = "hip_right" if corner else "roll_high"
            else:
                cut = ("rib_" if corner else "roll_") + ("steep" if inset == 6 else "low")
                roof.put(x, y-1, z, "cedar", "purlin", turn)
            roof.put(x, y, z, tile, cut, turn)
            if inset == 1:
                roof.put(x, base, z, "cedar", "deck", turn % 2)
    if square:
        # 茶亭不封顶棚，三道横梁托起木格气窗。
        for z in (cz-4, cz, cz+4):
            for x in range(cx-3, cx+4):
                roof.put(x, base, z, "cedar", "deck")
        for x in (cx-2, cx+2):
            roof.put(x, base+1, cz, "cedar", "post")
        for x, z in rect(cx-2, cz-2, cx+2, cz+2):
            roof.put(x, base+2, z, "cedar", "deck")
        for x, z, turn, corner in ring(cx-2, cx+2, cz-2, cz+2):
            for h in (3, 4):
                roof.put(x, base+h, z, "cedar", "post" if corner else "lattice", turn)
        for x, z in rect(cx-1, cz-1, cx+1, cz+1):
            roof.put(x, base+5, z, "cedar", "deck")
        for d in (3, 2, 1):
            for x, z, turn, corner in ring(cx-d, cx+d, cz-d, cz+d, mitred=True):
                if d == 3:
                    roof.put(x, base+5, z, tile, "tip" if corner else "drip", turn)
                elif d == 2:
                    roof.put(x, base+5, z, tile, "hip_right" if corner else "roll_high", turn)
                else:
                    roof.put(x, base+6, z, tile, "rib_steep" if corner else "roll_steep", turn)
        roof.put(cx, base+6, cz, tile, "foot")
        roof.put(cx, base+7, cz, tile, "crown")
    else:
        for x in range(cx-rx+rz, cx+rx-rz+1):
            end = abs(x-cx) == rx-rz
            roof.put(x, base+4, cz, "cedar", "deck")
            roof.put(x, base+5, cz, tile, "end" if end else "ridge", 2 if x < cx else 0)
    for x in ((cx-4, cx+4) if square else (cx-11, cx-4, cx+4, cx+11)):
        for z in range(cz-rz+2, cz+rz-1):
            roof.put(x, base, z, "cedar", "deck", 1)
        if not square and abs(x-cx) == 4:
            for h in range(1, 4):
                roof.put(x, base+h, cz, "cedar", "post")
    home.frame(roof, cover=True)


def _teahouse(home, levels):
    # 最前一对柱子落在池中岩指上。两根通长梁伸过最前一排柱头，托住临水的一格挑台。
    frame = Frame()
    for x in (38, 46):
        for z in range(15, 26):
            if z in (16, 20, 24):
                frame.pier(x, z, levels[x, z], 9)
                frame.pieces[x, 7, z] = Piece("cedar", "through")
            else:
                frame.put(x, 9, z, "cedar", "beam", 1)
    for z in (16, 20, 24):
        frame.put(39, 9, z, "cedar", "brace")
        frame.put(45, 9, z, "cedar", "brace", 2)
        for x in range(39, 46):
            if z == 16 and x in (40, 44):
                frame.put(x, 7, z, "cedar", "lintel")
                frame.put(x, 6, z, "lantern", "lamp")
            else:
                frame.put(x, 7, z, "cedar", "beam")
    for x, z in rect(37, 15, 47, 25):
        frame.put(x, 10, z, "cedar", "deck")
    for x, z, turn, corner in ring(37, 47, 15, 25):
        if z != 25 or x not in range(40, 45):
            frame.put(x, 11, z, "cedar", "bollard" if corner else "rail", turn)
    for x, z, turn, corner in ring(38, 46, 16, 24):
        if corner or z == 20:
            frame.column(x, z, 11, 15)
        elif x in (40, 44):
            frame.put(x, 15, z, "cedar", "lintel")
            frame.put(x, 14, z, "lantern", "lamp")
        else:
            frame.put(x, 15, z, "cedar", "beam", turn)
    # 茶席一头放书卷，另一头悬壶。做饭和制作仍在西厢的原版工位。
    frame.put(40, 11, 19, "greenwood", "reading")
    frame.put(44, 11, 19, "stove", "stove")
    for x in (41, 42, 43):
        frame.put(x, 11, 19, "greenwood", "low")
    for x in (41, 43):
        for z in (18, 20):
            frame.put(x, 11, z, "indigo", "pad")
    for z in (21, 22, 23):
        frame.put(46, 11, z, "cedar", "bench", 1)
    home.frame(frame)
    _hip_roof(home, 42, 20, 16, 6, 6)
    home.stops.update({"临空茶亭": (42, 11, 21), "亭前挑台": (42, 11, 16)})


def build(info):
    home = House(info, Style("rain_tile", "cedar", "green_plaster", mc("tuff_bricks")), 13,
                 "栈道经过厨房门前，沿池岸折向主屋。登上瀑布旁的石阶，就能走到茶亭，隔着栏杆俯看水庭。")
    _waterfront(home)
    levels = _mountain(home)
    _water_walk(home)
    _kitchen(home)
    _main_house(home)
    _teahouse(home, levels)
    bamboo = [(8, 6, 6), (7, 6, 7), (19, 2, 5), (20, 1, 7), (21, 3, 6)]
    for x, z, _ in bamboo:
        home.pave((x, z, x, z), DIRT)
    home.garden([(4, 4, "donghuang_4"), (24, 3, "cherry"), (39, 2, "beiyuan_3"),
                 (49, 11, "lingyue_4"), (49, 5, "beiyuan_2")],
                [(7, 2), (9, 3), (20, 6), (16, 2), (24, 6), (26, 5), (29, 3),
                 (36, 2), (41, 3), (48, 7), (50, 12), (51, 14), (1, 18)],
                bamboo)
    for x, z in ((22, 12), (23, 12), (26, 14), (28, 14), (33, 8), (36, 7), (37, 7),
                 (43, 11), (45, 12), (46, 11), (30, 22), (29, 21), (41, 14)):
        home.set(x, 0, z, mc("lily_pad"))
    home.views = [
        ("栈道望亭", (18.5, 2.65, 12.5), (41, 10, 21)),
        ("岩缝跌水", (25.5, 2.65, 19.5), (33, 3.9, 23)),
        ("主屋前庭", (22.5, 2.65, 20.5), (17.5, 8.7, 35)),
        ("石阶回望", (36.5, 10.65, 32.5), (24, 5.8, 31)),
        ("亭内茶席", (45.5, 12.65, 23.5), (42, 11.8, 19.5)),
        ("亭上看水庭", (38.04, 12.65, 18.5), (12.5, 3.9, 22)),
        ("窗边书案", (27.5, 6.65, 40.5), (25.5, 5.7, 37.5)),
    ]
    return home
