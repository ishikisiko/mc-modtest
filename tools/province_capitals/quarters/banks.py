"""双埠和中州天衡殿的桥、临水翼楼及展廊。"""

from tools.architecture_kit import Frame as Drawing

from . import interiors
from .architecture import divisions, facade, highwall, lip, patio, roof
from .hall import (
    arcade,
    assembly,
    bookshop,
    bronze_scale,
    court_floor,
    framed_pond,
    garden,
    gatehouse,
    grey_rail,
    perimeter,
    plaque,
    podium,
    rostrum,
    seat_deck,
    stone_lamp,
    walk,
)
from .kit import DIRS, WATER, stair, vmat
from .streetlife import bamboo_blind, basket, chimney, cloud_brace, split_banner


def skiff(p, cover="black_mat", long=5):
    """左右两侧共用弧篷。船端留出放灯和系缆的位置。"""
    for x in (-1, 0, 1):
        bow = long - abs(x)
        p.fill(x, -1, -bow, x, -1, bow, p.k.plank)
    for x, turn in ((-1, 1), (1, 3)):
        for v in range(1-long, long):
            if abs(v) == 2:
                p.join(x, 0, v, "cedar", "post")
                p.join(x, 1, v, "cedar", "post")
            else:
                p.join(x, 0, v, "spruce", "gunwale", turn)
        for v in range(-2, 3):
            p.join(x, 2, v, cover, "awning", turn, 2)
    for v in range(-2, 3):
        p.join(0, 2, v, cover, "vault", 1, 2)
    for v in (-long, long):
        p.join(0, 0, v, "cedar", "bollard")
    p.put(0, 0, -3, "minecraft:barrel[facing=up,open=false]")
    p.put(0, 0, 3, "minecraft:lantern[hanging=false,waterlogged=false]")
    p.join(0, 0, 2, "cedar", "bench")


def winch(p, tall):
    """两榀木架共承一根吊臂，岸侧收绳，水面上方悬货。"""
    frame = Drawing()
    cap = tall - 1
    for x in (-1, 1):
        frame.column(x, -2, 0, cap, cross=2)
        frame.column(x, 0, 0, cap, cross=2)
        frame.put(x, 2, -1, "cedar", "beam", 1)
        frame.put(x, cap, -1, "cedar", "beam", 1)
    frame.put(0, cap, 0, "cedar", "joint")
    for v in (-1, 1, 2, 3):
        frame.put(0, cap, v, "cedar", "beam", 1)
    for v in (-2, 4):
        frame.put(0, cap, v, "bronze", "pulley")
    frame.put(0, 0, -2, "dressed", "pedestal")
    frame.put(0, 1, -2, "bronze", "winch")
    for y in range(2, cap):
        frame.put(0, y, -2, "rope", "tie")
    for y in range(cap-3, cap):
        frame.put(0, y, 4, "rope", "tie")
    p.install(frame)
    p.put(0, cap-4, 4, "minecraft:barrel[facing=up,open=false]")


def bell(p):
    for i in (-1, 1):
        p.pillar(i, 0, 0, 4, 1)
    p.join(0, 4, 0, "cedar", "lintel")
    p.put(0, 3, 0, "minecraft:chain[axis=y,waterlogged=false]")
    p.join(0, 2, 0, "bronze", "bell")
    roof(p, 2, 1, 5, 1, 1)


def sail(p, span, cloth):
    """池上长篷和市集短篷的坡布相同，后端旋转半圈，篷心按进深续接。"""
    for v, turn, inset in ((0, 0, 1), (span, 2, span-1)):
        for x in (-2, 2):
            p.join(x, 0, v, "cedar", "foot")
            for y in range(1, 6):
                p.join(x, y, v, "cedar", "post")
            p.join(x, 6, v, "cedar", "joint")
        for x in (-1, 0, 1):
            p.join(x, 6, v, "cedar", "beam")
        for x in range(-2, 3):
            p.join(x, 6, inset, cloth, "drape", turn, 2)
    for x in range(-2, 3):
        for v in range(2, span-1):
            p.join(x, 6, v, cloth, "canopy", tag=2)


def brazier(p):
    p.join(0, 0, 0, "basalt", "ember_post")
    p.join(0, 1, 0, "brass", "basin")


def bridge(p, covered=True, span=5):
    k = p.k
    for u in range(-span, span + 1):
        h = 0 if abs(u) == span else 1
        for v in range(-2, 3):
            p.put(u, -1, v, k.plank)
            p.put(u, 0, v, k.floor if h else stair("spruce", p.q + (1 if u < 0 else -1)))
            if h and abs(v) == 2:
                p.put(u, 1, v, k.rail(p.q, True))
            if abs(u) in (span, span - 1) and abs(v) == 2:
                p.fill(u, -2, v, u, 1, v, k.beam)
                p.put(u, 2, v, k.light("白", False))
    if covered:
        for v in (-2, 2):
            for u in (-span + 1, 0, span - 1):
                p.pillar(u, v, 1, 5)
            for u in range(-span + 1, span):
                if u not in (-span + 1, 0, span - 1):
                    p.put(u, 5, v, k.beamx(p.q))
        roof(p, span + 1, 3, 6, 2)
        for u in [-2, 2]:
            p.light(u, 4, 2)


def landing_house(p, title, wide, arrange, *, upper=True, riverfront=False):
    k = p.k
    p.fill(-wide, -1, -5, wide, -1, 7, k.floor)
    highwall(p, wide, 5, 5, "open" if riverfront else "hall", "wall", "screen", 0, 5, "长")
    side = p.local(0, 0, 5)
    posts = divisions(-wide, wide, 5)
    patio(side, posts, 5, 2)
    cloud_brace(side.local(0, 0, 2), posts, 5)
    for u in (-wide + 2, wide - 2):
        side.light(u, 4, 2, "朱", 1)
    if upper:
        p.fill(-wide, 5, -5, wide, 5, 6, k.floor, 4)
        top = p.local(0, 6, 0)
        highwall(top, wide - 1, 4, 4, "hall", "wall", "wall", 0, 4, "回")
        patio(top.local(0, 0, 4), divisions(-wide + 1, wide - 1, 5), 4, 2, 0, True)
        roof(top, wide + 1, 7, 5, 3, 1)
        lip(side, wide + 1, 6, 3, posts=posts)
        interiors.loft_stairs(p, wide - 2)
    else:
        roof(p, wide + 1, 8, 6, 3)
    plaque(p.local(0, 5, 8), title)
    arrange(p)


def paint_moyu(p):
    k = p.k
    for u in (-3, 0, 3):
        col = p.local(u, 0, 0)
        col.fill(-1, 0, -1, 1, 3, 1, vmat("polished_blackstone_bricks"))
        col.put(0, 1, 1, vmat("blast_furnace[facing=" + DIRS[p.q] + ",lit=true]"))
        col.put(
            0,
            2,
            1,
            k.unit(
                "hearth",
                "燃炭炉膛",
                [
                    (k.mat("metal"), 0, 0, 0, 16, 16, 16),
                    (k.mat("red_lamp"), 2, 1, 14, 14, 11, 16),
                    (k.gilt, 2, 11, 15, 14, 12, 16),
                ],
                p.q,
            ),
        )
        chimney(col.local(0, 4, 0), 7 if u else 9)
    for u in (-3, 3):
        p.put(u, 0, 3, "minecraft:anvil[facing=north]")
        basket(p.local(u + 1, 0, 3), "炭薪")


def hall_two(p):
    k = p.k
    r = k.r
    court_floor(p, -17, -76, 66, 1)
    # 现有双埠的七格水道。旧的院门、读者格与两侧看台坐标不变。
    for z in range(-73, 0):
        for u in range(18, 31):
            if 21 <= u <= 27:
                p.put(u, -2, z, k.foot)
                p.put(u, -1, z, WATER)
            else:
                p.put(u, -1, z, k.floor)
                p.put(u, -2, z, k.beam if z % 5 == 1 else k.foot)
                if u in [20, 28] and z % 5 == 1:
                    if z % 10 == 1:
                        stone_lamp(p.local(u, 0, z))
                    else:
                        p.join(u, 0, z, "cedar", "bollard")
    walk(p, 72, 4)
    for z in (-10, -43, -67):
        walk(p.local(-16, 0, z, 3), 81, 2 if z != -10 else 3)
    for u in (-17, 66):
        perimeter(p.local(u, 0, -1, 1), 75)
    perimeter(p.local(-17, 0, -76), 84, 3, True)
    grey_rail(p.local(-17, 0, 1), 84, (17, 41))
    gatehouse(p, 7, 6, 6)
    # 主堂前左为展架，右为琳琅阁。下檐把入阁处收入同一座避雨廊。
    assembly(p.local(0, 0, -26), 11, 10)
    shopfront = p.local(8, 0, -14)
    interiors.shop_counter(shopfront)
    for u in range(-2, 3):
        shopfront.put(u, 4, 0, k.beamx(p.q, True))
    for u in (-3, 3):
        shopfront.pillar(u, 0, 0, 4, 1)
    for u in (-2, 2):
        shopfront.light(u, 3, 0, "白")
    plaque(shopfront.local(0, 4, 1), "琳琅阁")
    rostrum(p.local(-6, 0, -20, 1))
    for u, q in ((-7, 1), (8, 3)):
        seat_deck(p.local(u, 0, -29, q), 4, 3)
    podium(p.local(0, 0, -33), 3)
    for u in (-10, 10):
        stone_lamp(p.local(u, 0, -8))
    for u in (-14, 15):
        garden(p.local(u, 0, -6), 2, 3)
        arcade(p.local(u, 0, -27, 1 if u > 0 else 3), 9, 4, False, True, (0,), 1)
    for z in (-10, -43, -67):
        bridge(p.local(24, 0, z), z == -43 or (r == "nanjiang" and z == -10))
    # 泊船处的流水不穿过陆桥基座。
    for z in (-23, -54):
        if r == "ximo":
            skiff(p.local(24, 0, z), "canvas", 4)
        else:
            skiff(p.local(24, 0, z))
    landing_house(p.local(0, 0, -58), "寄宝楼", 10, interiors.deposit)
    for x in (-12, 12):
        garden(p.local(x, 0, -46), 3, 4)
        garden(p.local(x, 0, -66), 3, 4)
    for z in (-18, -33, -54, -69):
        for u in [17, 31]:
            stone_lamp(p.local(u, 0, z))
    # 对岸的建筑按各处营生重新排布，不将同一座副殿反复换色。
    if r == "donghai":
        landing_house(p.local(48, 0, -27, 3), "验货栈", 11, interiors.freight, riverfront=True)
        landing_house(p.local(47, 0, -57, 3), "听涛阁", 8, interiors.listen, upper=False)
        for v in [-17, -32, -58]:
            winch(p.local(30, 0, v, 3), 8)
        arcade(p.local(47, 0, -6), 14, 4, True, False, (0,), 1)
        for u, v in ((34, -22), (35, -22), (35, -23), (34, -28)):
            p.put(u, 0, v, "minecraft:barrel[facing=up,open=false]")
        for z in (-22, -51, -65):
            garden(p.local(60, 0, z), 3, 5)
        framed_pond(p.local(46, 0, -43), 6, 4, True)
    elif r == "nanjiang":
        landing_house(p.local(50, 0, -41, 3), "水榭茶楼", 9, interiors.tea_house, riverfront=True)
        arcade(p.local(33, 0, -24, 3), 12, 4, False, True, (0,), 2)
        arcade(p.local(33, 0, -56, 3), 10, 4, False, True, (0,), 2)
        for u in (43, 57):
            for z in (-16, -62):
                garden(p.local(u, 0, z), 5, 7)
        framed_pond(p.local(49, 0, -25), 8, 5, True)
        for z in (-17, -22, -56, -60):
            bamboo_blind(p.local(31, 4, z, 3), 3)
        bell(p.local(36, 0, -41, 3))
    elif r == "ximo":
        landing_house(p.local(50, 0, -57, 3), "藏珍楼", 10, interiors.treasures)
        for u in (35, 60):
            arcade(p.local(u, 0, -24, 3 if u < 40 else 1), 12, 4, True, False, (0,), 2)
        framed_pond(p.local(47, 0, -24), 5, 7, True)
        for v in (-16, -35):
            sail(p.local(39, 0, v, 1), 16, "indigo")
        bell(p.local(34, 0, -45, 3))
    else:
        landing_house(p.local(51, 0, -51, 3), "验器厅", 10, interiors.inspection)
        landing_house(p.local(47, 0, -21, 3), "熔金栈", 9, interiors.smelter, upper=False, riverfront=True)
        paint_moyu(p.local(45, 0, -21, 3))
        winch(p.local(31, 0, -25, 3), 9)
        winch(p.local(31, 0, -50, 3), 8)
        for u in (34, 39):
            for z in (-13, -34, -59, -68):
                brazier(p.local(u, 0, z))
        for x, z in ((60, -13), (60, -34), (63, -59), (60, -68)):
            brazier(p.local(x, 0, z))
        for z in (-30, -62):
            garden(p.local(59, 0, z), 3, 3)
        bronze_scale(p.local(36, 0, -39, 3))
        arcade(p.local(49, 0, -70), 13, 4, False, False, (0,), 2)


def zhong_gallery(p, dye, title):
    k = p.k
    arcade(p, 15, 5, True, False, (0,), 2)
    for x in (-12, -6, 0, 6, 12):
        b = p.local(x, 0, 0)
        for u in (-1, 0, 1):
            b.put(u, 4, 1, k.bar(b.q))
        b.put(0, 5, 1, k.beamx(b.q))
        b.put(0, 5, 0, k.beamx(b.q))
        b.light(1, 4, 0, "白", 1)
        split_banner(b.local(-1, 3, 1), 3, dye)
    plaque(p.local(0, 5, 3), title)


def hall_three(p):
    from .rear import rear_court
    k = p.k
    court_floor(p, -58, -32, 58, 2)
    court_floor(p, -58, -79, 58, -33, 5)
    for u in range(-58, 59):
        for v in (-33, -79):
            p.fill(u, 0, v, u, 4, v, k.st)
        for v in range(-79, -33, 8):
            if u % 6 == 0:
                p.fill(u, 0, v, u, 4, v, k.foot)
    for u in (-58, 58):
        p.fill(u, 0, -79, u, 4, -33, k.st)
    for u in (-35, 0, 35):
        width = 8 if not u else 4
        for d in range(-width, width + 1):
            for j in range(6):
                p.fill(u + d, -1, -27 - j, u + d, j - 1, -27 - j, k.st)
                if abs(d) == width:
                    p.put(u + d, j, -27 - j, k.coping(p.q))
                    if j in (0, 5):
                        stone_lamp(p.local(u + d, j + 1, -27 - j))
                else:
                    p.put(u + d, j, -27 - j, k.step(p.q + 2))
        walk(p.local(u, 0, -1), 26, width - 1)
    gatehouse(p, 10, 8, 8, "天衡殿", 2)
    for u in (-31, 31):
        arcade(p.local(u, 0, -4), 16, 4, True, False, (0,), 2)
        for x in (-12, 12):
            stone_lamp(p.local(u + x, 0, 1), 3)
    scrolls = p.local(31, 0, -15, 2)
    zhong_gallery(scrolls, "青", "经籍廊")
    for x in (-12, 0, 12):
        for u in (-1, 0, 1):
            scrolls.join(x+u, 0, 0, "pine", "cabinet")
        scrolls.put(x, 1, 0, k.goods(scrolls.q, "书"))
    for x in (-6, 6):
        scrolls.join(x, 0, 0, "cedar", "bench")
    wares = p.local(-31, 0, -15, 2)
    zhong_gallery(wares, "朱", "器物廊")
    for x, material, cut in ((-12, "dressed", "censer"), (-6, "lotus", "lotus"),
                             (0, "bronze", "dial"), (6, "amethyst", "cluster"), (12, "bronze", "bird")):
        wares.join(x, 0, 0, "dressed", "pedestal")
        wares.join(x, 1, 0, material, cut)
    for i in (-1, 1):
        for v in (-8, -23):
            garden(p.local(52 * i, 0, v), 4, 5)
        framed_pond(p.local(12 * i, 0, -20), 4, 5, i == -1)
        arcade(p.local(i * 50, 6, -56, 1 if i < 0 else 3), 20, 5, True, True, (0,), 2)
        garden(p.local(i * 22, 6, -56), 4, 7)
        garden(p.local(i * 23, 6, -71), 6, 5)
    top = p.local(0, 6, 0)
    walk(top.local(0, 0, -33), 30, 6)
    assembly(top.local(0, 0, -54), 14, 12, 8, 6)
    podium(top.local(0, 0, -61), 4)
    rostrum(top.local(-17, 0, -42, 1))
    for u in (-34, 35):
        q = 1 if u < 0 else 3
        stand = top.local(u, 0, -51, q)
        seat_deck(stand, 5, 4)
        for x in (-6, 6):
            for z in (3, -4):
                stand.pillar(x, z, 0, 8, 1)
        facade(stand.local(0, 0, -4, 2), 6, 8, "screen", grade=1)
        roof(stand, 8, 6, 9, 3, 1)
        for x in (-5, 5):
            stand.light(x, 7, 3, "朱", 1)
        plaque(stand.local(0, 8, 4), "观礼台")
    bookshop(top.local(35, 0, -39), 7)
    landing_house(top.local(-35, 0, -40), "典藏楼", 7, interiors.archives, upper=False)
    landing_house(top.local(-34, 0, -69), "鉴宝院", 7, interiors.west_appraisal, upper=False)
    landing_house(top.local(35, 0, -69), "鉴宝院", 7, interiors.east_appraisal, upper=False)
    arcade(top.local(0, 0, -75), 15, 4, True, False, (0,), 2)
    grey_rail(top.local(-58, 0, -33), 117, (23, 58, 93))
    for x in (-51, -43, -26, -17, 17, 26, 43, 51):
        stone_lamp(top.local(x, 0, -33))
    for x in (-8, 8):
        stone_lamp(top.local(x, 0, -39), 3)
    rear_court(p)
