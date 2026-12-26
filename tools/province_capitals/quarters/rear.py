"""中州天衡殿后院。沿用重檐总殿的柱线、两翼屋盖和衡台标高。"""
from tools.architecture_kit import Frame as Drawing

from .hall import bronze_scale, stone_lamp
from .kit import GRASS, HANGING_CHAIN, slab


def glass(p, x, y, z, width, height, turn):
    """窗洞两侧保留原来的实木窗套。长扇在窗腰处接横棂。"""
    dx, dz = (1, 0) if turn % 2 == 0 else (0, 1)
    for i in range(width):
        for j in range(height):
            cut = "crosslight" if j == height // 2 else "glazed"
            p.join(x+i*dx, y+j, z+i*dz, "lacquer", cut, turn)


def curtain(p):
    """从前院望去，底层门洞连通两侧，铜衡背后保留两条下行梯。"""
    p.fill(71, 11, 98, 87, 28, 98, "yuanxian:tianheng_ink_jade")
    for x in (70, 88):
        p.fill(x, 11, 98, x, 28, 98, "yuanxian:tianheng_lacquer")
    p.fill(69, 29, 98, 89, 29, 98, "yuanxian:tianheng_beam")
    for x in range(69, 90):
        p.join(x, 29, 97, "pine", "frieze", 2)
        p.join(x, 30, 98, "rain_tile", "upper", 2)
        p.join(x, 30, 97, "rain_tile", "lower", 2)
        p.join(x, 30, 96, "rain_tile", "eave", 2)

    # 玉璧用整块碧玉砌心，斜肩与倒斜肩围出铜边，庭池里的铜衡在这里重用一次。
    for y, radius in enumerate((3, 4, 5, 6, 6, 6, 6, 6, 6, 6, 5, 4, 3), 14):
        p.fill(79-radius, y, 97, 79+radius, y, 97, "yuanxian:tianheng_jade")
        if radius < 6:
            cut = "under_rake" if y < 20 else "rake"
            p.join(78-radius, y, 97, "brass", cut, 2)
            p.join(80+radius, y, 97, "brass", cut)
    for x in (78, 79, 80):
        p.join(x, 16, 96, "pine", "frieze", 2)
    bronze_scale(p.local(79, 17, 96, 2))
    stairs = Drawing()
    for x in (68, 89):
        stairs.flight(x, 8, 101, 3, 2, "oak")
    for x in (57, 105):
        stairs.flight(x, 8, 88, 3, 6, "oak", 2)
    stairs.flight(83, 8, 88, 3, 10, "oak", 2)
    p.install(stairs)


def canopy(p, left, right, top):
    """大殿前檐向街伸出四格。下两列瓦为檐口，角上换翘檐。"""
    for x in range(left, right+1):
        p.join(x, top, 90, "rain_tile", "upper", 2, tag=2)
        p.join(x, top, 89, "rain_tile", "lower", 2, tag=2)
        p.join(x, top-1, 89, "pine", "purlin", 2, tag=2)
        p.join(x, top-1, 88, "rain_tile", "upper", 2, tag=2)
        p.join(x, top-1, 87, "rain_tile", "wing" if x in (left, right) else "eave", 2, tag=2)
        p.join(x, top-1, 90, "pine", "frieze", 2)


def great_gallery(p):
    # 旧窗套的八个开间。中间两个开间的首层是通往后院的过道。
    for x in (26, 40, 54, 68, 82, 96, 110, 124):
        if x not in (68, 82):
            glass(p, x, 12, 100, 7, 8, 2)
        glass(p, x, 28, 100, 7, 8, 2)
    for x in (24, 36, 50, 64, 92, 106, 120, 132):
        floor = 11 if 44 <= x < 114 else 8
        p.fill(x, floor, 91, x+1, floor+1, 92, "yuanxian:tianheng_porcelain")
        p.fill(x, floor+2, 91, x+1, 42, 92, "yuanxian:tianheng_lacquer")
        p.fill(x, 23, 91, x+1, 23, 99, "yuanxian:tianheng_beam")
        p.fill(x, 41, 91, x+1, 42, 99, "yuanxian:tianheng_beam")
        for a in (x, x+1):
            p.join(a, 22, 90, "lacquer", "corbel", 2)
            p.join(a, 42, 90, "lacquer", "corbel", 2)
    # 中间一跨抬高，人在前院看衡纹时，横枋只在玉璧上方经过。
    for left, right, y in ((22, 65, 23), (92, 135, 23), (65, 92, 33), (22, 135, 43)):
        p.fill(left, y, 91, right, y, 91, "yuanxian:tianheng_beam")
        for x in range(left, right+1):
            p.join(x, y, 90, "pine", "frieze", 2)
    p.fill(22, 44, 91, 135, 44, 91, "yuanxian:tianheng_lacquer")
    canopy(p, 21, 136, 45)
    canopy(p, 49, 108, 65)
    # 东西两侧的栏分别在上台阶处断开。
    for left, right in ((45, 48), (58, 63), (94, 99), (109, 112)):
        for x in range(left, right+1):
            p.join(x, 11, 91, "inkstone", "balustrade", 2)
    for x in (31, 43, 57, 100, 114, 126):
        p.fill(x, 18, 91, x, 22, 91, HANGING_CHAIN)
        p.join(x, 17, 91, "lantern", "lamp")
    for x in (64, 93):
        p.fill(x, 30, 96, x, 40, 96, HANGING_CHAIN)
        p.join(x, 29, 96, "lantern", "lamp")


def crossbeams(p, left, right):
    f = Drawing()
    for z in (115, 138):
        p.fill(left-7, 32, z, right+6, 32, z, "yuanxian:tianheng_beam")
        for x in (left, right):
            f.pier(x, z, 8, 31, "lacquer")
        for x in (left+6, right-6):
            p.fill(x, 20, z, x, 31, z, HANGING_CHAIN)
            p.join(x, 19, z, "lantern", "lamp")
    p.install(f)


def west_store(p):
    """外侧转运，内侧清点。门前的纵横两道都不放柜子。"""
    f = Drawing()
    crossbeams(p, 37, 61)
    for z in (114, 119, 134, 139):
        f.shelf(33, 8, z, 8, 3, "pine")
        f.shelf(64, 8, z, 8, 2, "pine", 2)
    f.desk(42, 8, 123, 9, "pine", 1)
    for z in range(125, 130):
        f.put(40, 8, z, "cedar", "bench", 1)
    p.install(f)


def east_office(p):
    """长案分设两侧，回廊的来客可从侧门走到后院。"""
    f = Drawing()
    crossbeams(p, 96, 120)
    for x in (95, 115):
        f.desk(x, 8, 119, 8, "greenwood")
        f.desk(x, 8, 133, 8, "greenwood")
        for i in (2, 5):
            f.put(x+i, 8, 118, "greenwood", "chair")
            f.put(x+i, 8, 134, "greenwood", "chair", 2)
    f.shelf(126, 8, 113, 28, 3, "pine", 1)
    f.shelf(91, 8, 121, 10, 3, "pine", 3)
    f.shelf(91, 8, 142, 10, 3, "pine", 3)
    p.install(f)


def wings(p):
    # 两翼迎院的正门、通往卸货处的侧门和后门分别避让。
    for z, turn in ((107, 2), (146, 0)):
        for x in (33, 63, 93, 123):
            glass(p, x, 12, z, 3, 6, turn)
        for x in (33, 43, 53, 63, 93, 103, 113, 123):
            glass(p, x, 21, z, 3, 6, turn)
    for x, turn in ((29, 1), (68, 3), (89, 1), (128, 3)):
        for z in (111, 121, 131, 141):
            if x in (29, 128) or z in (111, 141):
                glass(p, x, 12, z, 3, 6, turn)
            glass(p, x, 21, z, 3, 6, turn)
    west_store(p)
    east_office(p)


def rear_court(front):
    # 以总殿原图的整格原点为准。街区正门的位置与整座殿院的朝向一起传入。
    p = front.local(79, -2, 10, 2)
    great_gallery(p)
    curtain(p)
    wings(p)
    # 两翼外侧留出树池。树干和树冠只由原版树采集器提供。
    for x, z in ((16, 102), (141, 102), (16, 139), (141, 139)):
        for a in range(x-2, x+3):
            for c in range(z-2, z+3):
                if max(abs(a-x), abs(c-z)) == 2:
                    p.put(a, 8, c, slab("stone_brick"))
                else:
                    p.put(a, 7, c, GRASS)
    for x in (72, 85):
        stone_lamp(p.local(x, 8, 136), 3)
    # 门外窄地的两端各留一个卸货口，低栏把两侧的存物台与后门台阶分开。
    for x in (70, 83):
        for i in range(5):
            p.join(x+i, 8, 143, "dressed", "balustrade")
        p.join(x-1, 8, 143, "dressed", "end_post", 1)
        p.join(x+5, 8, 143, "dressed", "end_post")
    for x in (72, 85):
        p.join(x, 8, 118, "dressed", "plinth")
        p.join(x, 9, 118, "dressed", "pier")
        p.join(x, 10, 118, "dressed", "lantern")
    f = Drawing()
    f.shelf(73, 8, 114, 4, 1, "pine")
    f.shelf(84, 8, 114, 4, 1, "pine")
    p.install(f)
