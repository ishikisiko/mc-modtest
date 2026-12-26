"""九座行旅小结构：林溪歇脚棚、赭溪望兽台、悬根索台、背风火塘、雪脊量风标、潮沟旧网架、贝脊引航灯、苇沼浮筏渡、曲水寄笺桥。"""
from tools.architecture_kit.drawing import eave_ring, ring

from .geometry import Model


def ridge(m, x0, z0, x1, z1, y, deep, cap, end="bronze_pat"):
    """屋脊：垫瓦、脊筒和两头的脊饰。"""
    along = x1-x0 > z1-z0
    m.part(x0, y-.1875, z0, x1, y+.0625, z1, deep, True)
    if along:
        m.part(x0+.0625, y+.0625, z0+.125, x1-.0625, y+.25, z1-.125, cap, True)
        for a, b in ((x0, x0+.4375), (x1-.4375, x1)):
            m.part(a, y+.125, z0+.0625, b, y+.375, z1-.0625, deep, True)
            c = a+.0625 if a == x0 else a+.1875
            m.part(c, y+.375, z0+.125, c+.1875, y+.5625, z1-.125, end, True)
    else:
        m.part(x0+.125, y+.0625, z0+.0625, x1-.125, y+.25, z1-.0625, cap, True)
        for a, b in ((z0, z0+.4375), (z1-.4375, z1)):
            m.part(x0+.0625, y+.125, a, x1-.0625, y+.375, b, deep, True)
            c = a+.0625 if a == z0 else a+.1875
            m.part(x0+.125, y+.375, c, x1-.125, y+.5625, c+.1875, end, True)


def creek_rest():
    """背墙朝溪，前檐短而高；茶牌独立落在右边石座上。"""
    m = Model(11, 9, 3)
    m.ground("oakbank", lambda x, z: -1 if x <= 1 else (1 if z == 0 and x >= 8 else 0))
    m.water(0, 0, 2, 9, -1, 0)
    m.fill(3, -1, 1, 10, 0, 7, "dressed", alternate="mossstone")
    frame = m.frame
    for x in range(3, 10):
        for z in range(1, 7):
            frame.put(x, 0, z, "oak", "base")
        frame.put(x, 1, 1, "cedar", "panel")
        frame.put(x, 2, 1, "cedar", "lattice")
    for x in (5, 6, 7):
        frame.put(x, 0, 7, "dressed", "stair")
    for x in (4, 8):
        frame.put(x, 0, 7, "dressed", "coping")
        frame.put(x, 3, 8, "lantern", "lamp")
    posts = {(3, 2), (9, 2), (3, 6), (9, 6)}
    frame.gable(2, 5, 9, 5, 5, 3, "blue_tile", supports=posts)
    for x in (3, 9):
        frame.column(x, 2, 1, 3)
        frame.column(x, 6, 1, 4, cross=3)
        for z in range(3, 6):
            frame.put(x, 1, z, "cedar", "rail", 1)
            frame.put(x, 3, z, "cedar", "beam", 1)

    m.fix("barrel[facing=up]", 8, 1, 2, "exchange")
    frame.put(6, 1, 3, "oak", "table")
    for x in (5, 7):
        frame.put(x, 1, 3, "oak", "bench", 1)
    frame.put(10, 0, 2, "logs", "logs")
    frame.put(9, 0, 8, "cedar", "foot")
    frame.put(9, 1, 8, "board", "tea")
    m.fix("oak_sign[rotation=0]", 3, 0, 8, "guide")
    m.path([(6, 0, 8), (5, 0, 8), (7, 0, 8)])
    m.approach(6.4, 0, 8.6)
    return m


def creek_lookout():
    """面溪的门架压一排薄檐。左栏挂认兽图，右边留给原版橡树。"""
    m = Model(15, 11, 4)

    def floor(x, z):
        return -2 if z < 2+x//5 else (-1 if z < 4+x//7 else 0)

    m.ground("ochre", floor)
    m.water(0, 0, m.w, 6, -2, 0)
    frame = m.frame
    for x in range(2, 10):
        for z in range(3, 9):
            if z != 8 or x not in (5, 6, 7):
                frame.put(x, 1, z, "oak", "deck")
    for z in (3, 8):
        for x in (2, 5, 9):
            bottom = floor(x, z)
            for y in range(bottom, 0):
                frame.put(x, y, z, "cedar", "foot" if y == bottom else "post")
            frame.put(x, 0, z, "cedar", "through")
        for x in (3, 4, 6, 7, 8):
            frame.put(x, 0, z, "cedar", "beam")
    for x in (5, 6, 7):
        frame.put(x, 0, 10, "oak", "half")
        frame.put(x, 0, 9, "oak", "deck")
        frame.put(x, 1, 8, "oak", "stair")

    frame.gable(1, 3, 10, 6, 1, 1, "blue_tile")
    for x in (2, 9):
        frame.column(x, 3, 2, 5)
    for x in range(3, 9):
        frame.put(x, 5, 3, "cedar", "beam" if x in (4, 7) else "lintel")
        frame.put(x, 2, 3, "cedar", "rail")
    for x in (3, 8):
        frame.put(x, 4, 3, "lantern", "lamp")
    frame.put(5, 4, 3, "board", "look")
    frame.put(6, 4, 3, "board", "creek")
    for z, animal in ((4, "crane"), (5, "boar"), (6, "deer")):
        frame.put(2, 2, z, "cedar", "panel", 3)
        frame.put(2, 3, z, "board", animal, 3)
    frame.put(2, 2, 7, "cedar", "rail", 1)
    for z in range(4, 8):
        frame.put(9, 2, z, "cedar", "rail", 1)
    for x in (2, 3, 4, 8, 9):
        frame.put(x, 2, 8, "cedar", "rail")
    for x in (4, 5, 6):
        frame.put(x, 2, 4, "oak", "bench")
    for z in (5, 6, 7):
        frame.put(8, 2, z, "oak", "bench", 1)
    m.native_tree(12, 8, "donghuang_4")
    m.approach(6.5, .5, 10.66)
    return m


def station(m, left, right, rear, floor, ridge, masts):
    frame = m.frame
    front = rear+5
    m.fill(left, floor-1, rear, right+1, floor, front+1, "dressed")
    for z in (rear, front):
        for x in range(left, right+1):
            m.cell(x, floor-2, z, "cobble")
        for x in (left, right):
            frame.column(x, z, floor, floor+3)
        if right-left == 2:
            frame.put(ridge, floor, z, "cedar", "rail")
            frame.put(ridge, floor+3, z, "cedar", "lintel")
            frame.put(ridge, floor+2, z, "lantern", "lamp")
        else:
            frame.put(ridge, floor+3, z+(-1 if z == rear else 1), "lantern", "lamp")
    for x in (left, right):
        for z in range(rear+1, front):
            frame.put(x, floor+3, z, "cedar", "beam", 1)
    frame.gable(ridge, rear-1, 8, floor+4, 1, 1, "rain_tile", turn=1, masts=masts)


def root_cable():
    m = Model(16, 16, 5)
    station(m, 13, 15, 2, 0, 14, (1, 5))
    station(m, 0, 1, 9, 18, 1, (2, 6))
    m.fix("yuanxian:sect_lift_terminal[facing=west,upper=false,wide=true]", 14, 0, 6, "lift_low")
    m.fix("yuanxian:sect_lift_terminal[facing=east,upper=true,wide=true]", 0, 18, 10, "lift_high")
    for z in (3, 4, 5):
        m.fix("yuanxian:sect_lift_gate[facing=west,open=false]", 13, 0, z)
    for z in (11, 12, 13):
        m.fix("yuanxian:sect_lift_gate[facing=east,open=false]", 1, 18, z)
    m.marks |= {"lower_entry": [15, 0, 4], "upper_entry": [1, 18, 12], "lift_low_center": [11, 0, 4], "lift_high_center": [3, 18, 12]}
    # 两站檐下的地面：下站落地，上站悬出崖沿。
    m.landings = [[13, 1, 15, 8, 0], [0, 8, 1, 15, 18]]
    frame = m.frame
    # 上站的挑台压在三道支架上。下面只向崖壁一侧收，不伸进吊台的轨迹。
    for z in (9, 12, 14):
        frame.put(0, 15, z, "cedar", "joint")
        frame.put(1, 15, z, "cedar", "joint")
        frame.put(0, 14, z, "cedar", "through")
        frame.put(1, 14, z, "cedar", "brace")
        frame.put(0, 13, z, "cedar", "post")
    for z in (10, 11, 13):
        frame.put(0, 15, z, "cedar", "beam", 1)
    for x in (0, 1):
        frame.put(x, 16, 12, "cedar", "joint")

    # 两端高差 18 格。下塔多升一格，上塔少升一格，让两条索各重复八节。
    for z in (2, 6):
        for y in (5, 6, 7):
            frame.put(14, y, z, "cedar", "post")
        frame.put(14, 8, z, "cedar", "through")
        frame.put(13, 8, z, "cedar", "beam")
        frame.put(12, 8, z, "bronze", "pulley")
        for y in (23, 24):
            frame.put(1, y, z+8, "cedar", "post")
        frame.put(1, 25, z+8, "cedar", "through")
        for x in (2, 3):
            frame.put(x, 25, z+8, "cedar", "beam")
        frame.put(4, 25, z+8, "bronze", "pulley")
        for step in range(8):
            x, y, row = 12-step, 9+2*step, z+step
            frame.put(x, y, row, "rope", "start")
            frame.put(x-1, y, row, "rope", "west")
            frame.put(x-1, y+1, row, "rope", "south")
            frame.put(x-1, y+1, row+1, "rope", "finish")
    frame.put(15, 0, 5, "bronze", "winch")
    frame.put(0, 18, 11, "bronze", "winch", 2)
    m.room(13, 0, 3, 16, 3, 7)
    m.room(0, 18, 10, 2, 21, 14)
    m.approach(1, 18, 12)
    return m


def wind_hearth():
    m = Model(12, 10, 9)
    m.ground("snow", lambda x, z: 2 if z == 0 or x == 0 and z < 6 else (1 if z < 2 or x == 1 and z < 5 else 0))
    m.fill(3, -1, 3, 10, 0, 5, "dressed")
    m.fill(3, -1, 5, 10, 0, 8, "slate")
    frame = m.frame
    # 西墙多挡一格风，南墙让出三格入口。石面连续，压顶随墙高退台。
    heights = {(x, 2): 3 if x < 9 else 2 for x in range(2, 11)}
    for z in range(3, 9):
        heights[2, z] = 2 if z <= 5 else 1
        heights[10, z] = 2 if z <= 4 else 1
    for x in (3, 4, 8, 9):
        heights[x, 8] = 1
    for (x, z), height in heights.items():
        m.fill(x, 0, z, x+1, height, z+1, "slate")
        if height < 3:
            frame.put(x, height, z, "slate", "coping")
    snow = {(x, 3) for x in range(2, 9)} | {(x, 4) for x in (6, 7, 8)}
    frame.gable(8, 2, 7, 4, 3, 0, "winter_tile", turn=2, wood="pine", snow=snow)
    for x in (3, 7):
        frame.column(x, 5, 0, 2, "pine")
    for x in range(3, 8):
        frame.put(x, 3, 2, "pine", "lattice")
    for x in (4, 5, 6):
        frame.put(x, 2, 5, "pine", "beam")
    frame.put(8, 2, 5, "lantern", "lamp")

    m.fix("yuanxian:kitchen_stove[facing=south]", 4, 0, 3, "stove")
    m.fix("yuanxian:kitchen_board[facing=south]", 6, 0, 3, "board")
    frame.put(5, 0, 3, "oak", "table")
    for x in (7, 8):
        frame.put(x, 0, 3, "logs", "logs")
    frame.put(6, 0, 6, "stove", "stove")
    for x in (5, 6, 7):
        frame.put(x, 0, 7, "oak", "bench")
    for z in (5, 6):
        frame.put(8, 0, z, "oak", "bench", 1)
    m.path([(x, 0, z) for x in (5, 6, 7) for z in (8, 9)])
    m.approach(6.5, 0, 9.5)
    return m


def snow_windsock():
    m = Model(9, 9, 11)
    m.ground("snow", lambda x, z: 1 if z < 3 or x <= 1 and z < 7 else 0)
    m.fill(2, -1, 2, 7, 0, 7, "slate")
    m.fill(2, 0, 2, 7, 1, 7, "frost_stone")
    frame = m.frame
    for x in (3, 4, 5):
        frame.put(x, 0, 7, "dressed", "stair")
    # 八方刻度只占桅杆座一格；上方穿枋沿同一条轴向两边伸出。
    frame.put(4, 1, 4, "bronze", "dial")
    for y in (2, 3, 4, 6):
        frame.put(4, y, 4, "pine", "post")
    frame.put(4, 5, 4, "pine", "through")
    frame.put(4, 7, 4, "bronze", "bird")
    for x in (0, 1, 2, 3, 5, 6, 7):
        frame.put(x, 5, 4, "pine", "lintel" if x in (0, 2, 5) else "beam")
    for x, length, fabric in ((0, 2, "linen"), (2, 2, "indigo"), (5, 4, "burgundy")):
        frame.put(x, 4, 4, fabric, "flag")
        for tail in range(1, length):
            frame.put(x+tail, 4, 4, fabric, "tail")
    frame.put(2, 1, 2, "slate", "cairn")
    for x, y, z, turn in ((0, 0, 7, 2), (8, 0, 5, 3), (7, 0, 7, 1), (1, 1, 3, 0), (8, 1, 1, 1)):
        frame.put(x, y, z, "slate", "rock", turn)
    for x, z in ((5, 2), (6, 2), (6, 3), (2, 6)):
        m.fix("snow[layers=2]", x, 1, z)
    m.path([(4, 0, 8), (3, 0, 8), (5, 0, 8)], "gravel")
    m.approach(4.5, 0, 8.5)
    return m


def tidal_nets():
    m = Model(15, 11, 13)

    def shape(x, z):
        if z < 8 and (x in (2, 3, 4, 5) or x in (9, 10, 11, 12)):
            return -2 if z < 6 else -1
        return 0
    m.ground("tidal", shape, bottom=-4)
    m.water(0, 0, 15, 8, -2, 0)
    frame = m.frame
    for x in range(1, 14):
        for z in (5, 6):
            frame.put(x, 0, z, "cedar", "deck")
    for x in range(5, 10):
        for z in range(7, 10):
            frame.put(x, 0, z, "cedar", "deck", 1)
    for x in (6, 7, 8):
        frame.put(x, 0, 10, "oak", "stair")
    for x, z in ((5, 5), (5, 6), (9, 5), (9, 6), (3, 4), (9, 3), (12, 3)):
        for y in range(shape(x, z), 0):
            frame.put(x, y, z, "cedar", "post")

    # 左沟的罾网由一根挑梁悬起。四面弯竹转向同一只吊头。
    for x in range(2, 5):
        for z in range(1, 4):
            frame.put(x, 0, z, "net", "lift_net")
    frame.column(3, 4, 0, 3)
    frame.put(3, 3, 3, "cedar", "beam", 1)
    frame.put(3, 3, 2, "cedar", "lintel", 1)
    frame.put(3, 2, 2, "rope", "tie")
    frame.put(3, 1, 2, "cedar", "joint")
    for x, z, turn in ((2, 2, 0), (3, 1, 1), (4, 2, 2), (3, 3, 3)):
        frame.put(x, 1, z, "bamboo", "bow", turn)
    frame.put(4, 1, 5, "bronze", "winch")

    # 右沟的同款网竖起晾晒。晾鱼杆接在栈道外栏上，留出另一侧通行。
    for x in (9, 12):
        frame.column(x, 3, 0, 2)
        frame.put(x, 1, 5, "cedar", "rail")
    for x in (10, 11):
        frame.put(x, 2, 3, "cedar", "lintel")
        for y in (0, 1):
            frame.put(x, y, 3, "net", "hanging_net")
        frame.put(x, 1, 5, "fish", "fish")

    # 帆布棚的南边正对来路。宝箱在右柱内侧，箱前一格留空。
    for x in (5, 9):
        for z in (7, 9):
            frame.column(x, z, 1, 3)
        frame.put(x, 3, 8, "cedar", "beam", 1)
    for x in range(5, 10):
        for z in (7, 8, 9):
            frame.put(x, 4, z, "linen", "canopy")
        if x not in (5, 9):
            for z in (7, 9):
                frame.put(x, 3, z, "cedar", "beam")
    m.fix("barrel[facing=up]", 6, 1, 8)
    frame.put(5, 1, 8, "bronze", "winch", 2)
    m.approach(7.5, 0, 10.5)
    return m


def shell_beacon():
    m = Model(12, 10, 15)
    m.ground("tidal", lambda x, z: -2 if x <= 2 else (1 if z < 3 else 0))
    m.water(0, 0, 3, 10, -2, 0)
    m.fill(3, -1, 2, 10, 0, 7, "dressed")
    m.fill(3, 0, 3, 10, 1, 7, "chalk")
    frame = m.frame
    for x in (5, 6, 7):
        frame.put(x, 0, 7, "chalk", "stair")
    for x in (3, 9):
        frame.put(x, 1, 6, "chalk", "lantern")

    # 白垩塔身用四块削角石收角。南边嵌箱龛，圆灯窗只开在朝岸一面。
    for y in range(1, 6):
        m.cell(6, y, 4, "chalk")
        for x, z, turn in ((7, 5, 0), (5, 5, 1), (5, 3, 2), (7, 3, 3)):
            frame.put(x, y, z, "chalk", "bevel_band" if y in (2, 5) else "bevel", turn)
        for x, z, turn in ((6, 3, 2), (5, 4, 1), (7, 4, 3)):
            if y in (2, 5):
                frame.put(x, y, z, "chalk", "band", turn)
            else:
                m.cell(x, y, z, "chalk")
    frame.put(6, 2, 5, "chalk", "arch")
    frame.put(6, 3, 5, "chalk", "porthole")
    m.cell(6, 4, 5, "chalk")
    frame.put(6, 5, 5, "chalk", "band")

    # 灯室三盏原版铜灯仍由塔脚手柄控制，栏杆和透光窗分别落在两圈。
    for x in range(4, 9):
        for z in range(2, 7):
            frame.put(x, 6, z, "chalk", "cornice")
    for x, z, turn, corner in ring(4, 8, 2, 6):
        frame.put(x, 7, z, "cedar" if corner else "oak", "post" if corner else "rail", turn)
    for i, name in enumerate(("light_left", "light_center", "light_right")):
        m.fix("copper_bulb", 5+i, 7, 4, name)
    for x, z, turn, corner in ring(5, 7, 3, 5):
        if z != 4:
            frame.put(x, 7, z, "cedar" if corner else "oak", "post" if corner else "lattice", turn)
        frame.put(x, 8, z, "cedar" if corner else "oak", "post" if corner else "lattice", turn)
        frame.put(x, 9, z, "cedar", "joint" if corner else "purlin", turn)
        frame.put(x, 10, z, "rain_tile", "lower", turn)
    eave_ring(frame, 3, 9, 1, 7, 9, "rain_tile")
    for x, z, turn, _ in ring(4, 8, 2, 6):
        frame.put(x, 9, z, "rain_tile", "upper", turn)
    frame.put(6, 8, 4, "cedar", "post")
    frame.put(6, 9, 4, "cedar", "deck")
    frame.put(6, 10, 4, "rain_tile", "foot")
    frame.put(6, 11, 4, "rain_tile", "crown")

    m.fix("lever[face=floor,facing=south]", 8, 1, 6, "beacon")
    m.fix("oak_sign[rotation=0]", 4, 0, 8, "guide")
    m.fill(2, -2, 7, 3, 0, 8, "chalk")
    frame.put(2, 0, 7, "bronze", "winch")
    frame.put(10, 0, 7, "chalk", "rock")
    frame.put(11, 0, 8, "chalk", "rock", 1)
    m.approach(6.5, 0, 9.2)
    return m


def reed_landing():
    m = Model(14, 11, 22)
    bank = (4, 4, 5, 5, 4, 4, 4, 4, 5, 5, 4)

    def depth(x, z):
        return 0 if x < bank[z] else (-1 if x == bank[z] else -2)
    m.ground("fen", depth, bottom=-3)
    m.water(0, 0, m.w, m.d, -2, 0, "marsh")
    for x in range(2):
        for z in (5, 6, 7):
            m.cell(x, -1, z, "gravel")
    f = m.frame
    for z in (5, 6, 7):
        f.put(1, 0, z, "oak", "stair", 1)
    for z in range(3, 8):
        for x in (2, 3, 4):
            f.put(x, 0, z, "oak", "deck", 1)
    # 竹排比岸台低半格，留出正东三格水面上下船。
    for z in range(4, 8):
        for x in (5, 6):
            f.put(x, 0, z, "bamboo", "raft")
    for z in (4, 7):
        for x in (4, 5, 7):
            for y in range(depth(x, z), 0):
                f.put(x, y, z, "cedar", "post")
        f.put(7, 0, z, "cedar", "post")
        f.put(7, 1, z, "cedar", "bollard")
    f.put(4, -1, 6, "cedar", "post")
    for z in (3, 6):
        for x in (2, 4):
            f.column(x, z, 1, 3)
        f.put(3, 3, z, "cedar", "beam")
    for x in (2, 4):
        for z in (4, 5):
            f.put(x, 3, z, "cedar", "beam", 1)
    for z in range(2, 8):
        f.put(3, 4, z, "thatch", "deck", 1)
        f.put(3, 5, z, "thatch", "sheaf", 1)
        for x, step, turn in ((2, -1, 1), (4, 1, 3)):
            f.put(x, 4, z, "thatch", "upper", turn)
            f.put(x+step, 4, z, "thatch", "eave", turn)
    f.put(3, 1, 3, "cedar", "bench")
    f.put(5, 3, 6, "lantern", "lamp")
    for x in (0, 1):
        f.put(x, 0, 3, "thatch", "sheaf")
    for x, z in ((1, 1), (2, 9), (3, 9)):
        f.put(x, 0, z, "slate", "rock", x)
    m.marks["raft"] = [9, 0, 6]
    m.room(0, 0, 5, 2, 3, 8)
    m.room(2, 1, 4, 8, 3, 7)
    m.approach(.78, 0, 6.66)
    return m


def note_kiosk(f, x, z, card, turn):
    for a in (x-1, x+1):
        for c in (z-1, z+1):
            f.column(a, c, 0, 2, "lacquer")
        f.put(a, 2, z, "lacquer", "joint")
    outside = z+1 if turn == 0 else z-1
    for c in (z-1, z+1):
        f.put(x, 2, c, "lacquer", "lintel" if c == outside else "beam")
    f.put(x, 2, z, "lacquer", "joint")
    f.put(x, 1, outside, "board", card, turn)
    eave_ring(f, x-1, x+1, z-1, z+1, 3, "rain_tile")
    f.put(x, 3, z, "rain_tile", "foot")
    f.put(x, 4, z, "rain_tile", "crown")


def river_note_bridge():
    m = Model(13, 11, 29)
    m.ground("river", lambda x, z: -2 if 3+x//7 <= z <= 7+x//10 else (1 if x == 0 and z <= 3 else 0), bottom=-4)
    m.water(0, 3, 13, 9, -2, 0)
    f = m.frame
    # 五格桥身的拱脚从两岸对砌，中央一格桥板下给过水留空。
    for x in range(4, 9):
        outer = x in (4, 8)
        for end, step, turn in ((0, 1, 0), (10, -1, 2)):
            for z in (end+step, end+2*step):
                m.fill(x, -3, z, x+1, 0, z+1, "dressed")
            if outer:
                m.fill(x, 0, min(end, end+step), x+1, 1, max(end, end+step)+1, "dressed")
            else:
                f.put(x, 0, end, "dressed", "half")
                f.put(x, 0, end+step, "dressed", "stair", (turn+2) % 4)
            m.cell(x, 0, end+2*step, "dressed")
            f.put(x, 0, end+3*step, "dressed", "springer", turn)
            if outer:
                m.cell(x, 1, end+3*step, "dressed")
            else:
                f.put(x, 1, end+3*step, "dressed", "half")
            f.put(x, 1, end+4*step, "dressed", "soffit", turn)
        if outer:
            f.put(x, 1, 5, "dressed", "keystone", 1 if x == 4 else 3)
            for z in range(11):
                f.put(x, 2 if 3 <= z <= 7 else 1, z, "dressed", "finial" if z in (0, 2, 3, 5, 7, 8, 10) else "parapet", 1)
        else:
            m.cell(x, 1, 5, "dressed")
    for x, z in ((2, 1), (10, 9)):
        m.fill(x-1, -2, z-1, x+2, 0, z+2, "dressed")
    note_kiosk(f, 10, 9, "post", 0)
    note_kiosk(f, 2, 1, "note", 2)
    m.fix("oak_sign[rotation=0]", 10, 0, 9, "note_a")
    m.fix("oak_sign[rotation=8]", 2, 0, 1, "note_b")
    m.fill(9, -2, 0, 11, 0, 2, "dressed")
    f.put(0, 0, 4, "slate", "rock")
    f.put(12, 0, 9, "slate", "rock", 2)
    m.room(5, 1, 0, 8, 2, 2)
    m.room(5, 1, 9, 8, 2, 11)
    m.room(5, 2, 0, 8, 4, 11)
    m.approach(6.5, .5, 10.6)
    return m
