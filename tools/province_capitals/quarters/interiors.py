"""天衡殿各楼室内。书阁由柜心退一格定位，沿河楼房以一层地面中心定位。"""

from tools.architecture_kit import Frame as Drawing

from .streetlife import jars


def loft_stairs(p, x):
    """自前往后升六级。楼上右边是外墙，最后一级从左侧下梯。"""
    stairs = Drawing()
    stairs.flight(x, 0, 3, 6, 1, "oak")
    for z in (0, -1):
        p.put(x, 5, z, None)
        p.join(x-1, 6, z, "oak", "rail", 1)
    p.install(stairs)


def shop_counter(p):
    # 中格由天衡殿的交易方块接管，在柜两端陈列一叠书和一盏灯。
    p.put(0, 0, 0, p.k.counter(p.q))
    for x in (-2, -1, 1, 2):
        p.join(x, 0, 0, "pine", "cabinet")
    p.put(-2, 1, 0, p.k.goods(p.q, "书"))
    p.join(2, 1, 0, "dressed", "lantern")


def books(p):
    room = Drawing()
    if p.k.r == "donghuang":
        # 自西坡侧阶进门，西壁放卷柜，靠东登楼看书。
        room.shelf(-5, 0, 2, 5, 3, "pine", 3)
        room.shelf(-3, 0, -3, 5, 2, "pine")
        room.desk(-3, 6, 0, 4, "pine")
        room.put(-2, 6, 1, "pine", "chair", 2)
        room.put(0, 6, 1, "pine", "chair", 2)
        room.shelf(-3, 6, -2, 5, 3, "pine")
    elif p.k.r == "lingyue":
        # 听泉廊侧的两扇窗留给阅卷席。
        room.shelf(-4, 0, -3, 6, 3, "greenwood")
        room.put(-4, 0, 1, "cedar", "bench", 1)
        room.put(-4, 0, 2, "cedar", "bench", 1)
        room.shelf(-4, 6, 1, 4, 2, "greenwood", 3)
        room.desk(0, 6, -1, 3, "greenwood", 1)
        room.put(-1, 6, 0, "greenwood", "chair", 3)
        room.put(1, 6, 0, "greenwood", "chair", 1)
    elif p.k.r == "beiyuan":
        room.shelf(-5, 0, 1, 4, 3, "pine", 3)
        room.shelf(-4, 0, -3, 4, 1, "pine")
        room.put(-3, 1, -3, "logs", "logs")
        room.put(-2, 6, 0, "stove", "stove")
        for z in (-1, 1):
            room.put(-3, 6, z, "cedar", "bench")
            room.put(-2, 6, z, "cedar", "bench")
        room.shelf(0, 6, -2, 3, 2, "pine")
    else:
        # 中州总店。两层各留一道横穿的走道，二层内阁加两席。
        room.shelf(-6, 0, 2, 5, 3, "pine", 3)
        room.shelf(-3, 0, -3, 7, 3, "pine")
        room.shelf(-5, 6, 2, 5, 3, "pine", 3)
        room.shelf(-2, 6, -2, 6, 3, "pine")
        for x in (-2, 2):
            room.desk(x-1, 6, 0, 3, "pine")
            room.put(x, 6, 1, "pine", "chair", 2)
    p.install(room)


def front_arcade(p):
    """单院靠街的低廊，中间对着月池的过道留空。"""
    room = Drawing()
    if p.k.r == "donghuang":
        room.desk(-43, 0, -4, 4, "pine")
        room.put(-42, 0, -5, "pine", "chair")
        room.put(-31, 0, -4, "dressed", "pedestal")
        jars(p.local(-31, 1, -4), "青瓷")
    elif p.k.r == "beiyuan":
        room.shelf(-44, 0, -5, 3, 1, "pine")
        room.put(-43, 1, -5, "logs", "logs")
        room.put(-41, 0, -5, "stove", "stove")
        for x in (-31, -30, -29):
            room.put(x, 0, -5, "cedar", "bench")
    else:
        for x in (-44, -43, -42, -31, -30):
            room.put(x, 0, -5, "cedar", "bench")
        room.put(-41, 0, -5, "oak", "table")
        room.put(-29, 0, -5, "oak", "table")
    p.install(room)



def deposit(p):
    """寄宝楼的东北角通向楼梯，楼下只在左边受理寄存。"""
    f = Drawing()
    f.shelf(-8, 0, -4, 6, 1, "pine")
    f.shelf(-8, 0, 0, 6, 1, "pine")
    f.put(-5, 0, -1, "pine", "chair")
    f.put(-7, 1, 0, "dressed", "lantern")
    for x in (-7, -2, 3):
        f.shelf(x, 6, -3, 3, 2, "pine")
        f.shelf(x, 6, 1, 3, 1, "pine")
    if p.k.r == "donghai":
        # 进门右侧连着埠头，留一大片地面接桶。
        f.desk(2, 0, -3, 4, "pine")
        for x, z in ((4, 2), (5, 2), (5, 1), (6, 1)):
            p.put(x, 0, z, "minecraft:barrel[facing=up,open=false]")
    elif p.k.r == "nanjiang":
        f.shelf(2, 0, -4, 5, 1, "greenwood")
        jars(p.local(3, 1, -4), "青瓷")
        for x in (3, 4, 5):
            f.put(x, 0, 1, "cedar", "bench")
    elif p.k.r == "ximo":
        f.put(4, 0, -2, "dressed", "pedestal")
        f.put(4, 1, -2, "salt", "cluster")
        f.desk(2, 0, 2, 4, "pine")
        f.put(3, 0, 1, "pine", "chair")
    else:
        f.shelf(2, 0, -4, 4, 1, "pine")
        f.put(4, 1, -4, "bronze", "winch")
        f.desk(5, 0, -1, 4, "pine", 1)
        f.put(6, 0, 1, "pine", "chair", 1)
    p.install(f)


def freight(p):
    """东海验货栈。两处货堆之间留出直达长案的推车道。"""
    f = Drawing()
    f.desk(-4, 0, -2, 9, "pine")
    f.put(-2, 0, -3, "pine", "chair")
    f.put(2, 0, -3, "pine", "chair")
    for x, v in ((-8, 1), (-7, 1), (-7, 2), (-6, 1), (5, 1), (6, 1), (6, 2)):
        p.put(x, 0, v, "minecraft:barrel[facing=up,open=false]")
    for y in (1, 2, 3):
        f.put(-7, y, 1, "rope", "tie")
    f.put(-7, 4, 1, "bronze", "pulley")
    f.shelf(-9, 6, 2, 5, 2, "pine", 3)
    f.shelf(-6, 6, -3, 4, 1, "pine")
    f.desk(1, 6, 0, 5, "pine")
    f.put(3, 6, 1, "pine", "chair", 2)
    p.install(f)


def listen(p):
    """听涛阁的两席面向河道，背后留出一条横廊。"""
    f = Drawing()
    for x in (-4, 4):
        for i in (-1, 0, 1):
            f.put(x+i, 0, -1, "cedar", "bench")
        f.put(x, 0, 1, "oak", "table")
    f.shelf(-2, 0, -4, 5, 1, "greenwood")
    jars(p.local(0, 1, -4), "白瓷")
    p.install(f)


def tea_house(p):
    f = Drawing()
    f.shelf(-7, 0, -4, 6, 1, "greenwood")
    f.put(-6, 1, -4, "stove", "stove")
    jars(p.local(-3, 1, -4), "青瓷")
    for x in (-5, 3):
        f.desk(x-1, 0, 1, 3, "greenwood")
        for v, turn in ((0, 0), (2, 2)):
            f.put(x, 0, v, "greenwood", "chair", turn)
    # 二楼靠窗设小座，不占往外廊的中门。
    for x in (-5, 3):
        f.put(x, 6, 1, "oak", "table")
        f.put(x-1, 6, 1, "greenwood", "chair", 3)
        f.put(x+1, 6, 1, "greenwood", "chair", 1)
    f.shelf(-3, 6, -3, 5, 1, "greenwood")
    jars(p.local(-2, 7, -3), "白瓷")
    p.install(f)


def treasures(p):
    """西漠藏珍楼放盐晶和紫晶。前厅可绕台看展，二层沿墙收存。"""
    f = Drawing()
    for x, z, mineral in ((-5, 1, "salt"), (3, -1, "amethyst")):
        f.put(x, 0, z, "dressed", "pedestal")
        f.put(x, 1, z, mineral, "cluster")
    f.shelf(-6, 0, -4, 5, 1, "pine")
    f.put(-4, 1, -4, "lotus", "lotus")
    f.shelf(-8, 6, 2, 5, 1, "pine", 3)
    f.shelf(-6, 6, -3, 6, 2, "pine")
    f.desk(3, 6, -1, 3, "pine", 1)
    f.put(4, 6, 0, "pine", "chair", 1)
    p.install(f)


def inspection(p):
    # 验器厅分出试装和记账两处，梯口正对的过道直达窗边。
    f = Drawing()
    f.shelf(-9, 0, 1, 5, 1, "pine", 3)
    f.put(-9, 1, 0, "bronze", "pulley", 3)
    f.desk(-5, 0, -2, 5, "pine", 1)
    f.shelf(1, 0, -4, 5, 2, "pine")
    f.desk(2, 0, 1, 4, "pine")
    f.put(3, 0, 0, "pine", "chair")
    f.shelf(-6, 6, -3, 5, 3, "pine")
    f.shelf(1, 6, -3, 5, 3, "pine")
    f.desk(-3, 6, 0, 6, "pine")
    for x in (-2, 1):
        f.put(x, 6, 1, "pine", "chair", 2)
    p.install(f)


def smelter(p):
    # 熔金栈的三个炉膛和烟道贯穿前半间，柴与工具靠后墙放。
    f = Drawing()
    f.shelf(-7, 0, -4, 4, 1, "pine")
    f.desk(3, 0, -3, 5, "pine")
    for x in (-1, 0, 1):
        f.put(x, 0, -4, "logs", "logs")
    f.put(-7, 1, -4, "bronze", "winch")
    p.install(f)


def archives(p):
    f = Drawing()
    for x in (-6, -3):
        f.shelf(x, 0, 2, 6, 3, "pine", 3)
        f.shelf(-x, 0, -3, 6, 3, "pine", 1)
    f.desk(-1, 0, -2, 3, "pine")
    f.put(0, 0, -3, "pine", "chair")
    p.install(f)


def west_appraisal(p):
    f = Drawing()
    f.shelf(-5, 0, -4, 6, 2, "pine")
    f.desk(-3, 0, -1, 5, "pine")
    f.put(-1, 0, -2, "pine", "chair")
    f.put(0, 0, 0, "pine", "chair", 2)
    f.put(4, 0, 1, "dressed", "pedestal")
    f.put(4, 1, 1, "dressed", "censer")
    p.install(f)


def east_appraisal(p):
    f = Drawing()
    f.shelf(2, 0, -4, 4, 1, "greenwood")
    f.put(4, 1, -4, "dressed", "lantern")
    f.desk(3, 0, -1, 4, "greenwood", 1)
    f.put(4, 0, 0, "greenwood", "chair", 1)
    f.put(-3, 0, -1, "dressed", "pedestal")
    f.put(-3, 1, -1, "lotus", "lotus")
    for x in (-4, -3, -2):
        f.put(x, 0, 2, "cedar", "bench")
    p.install(f)
