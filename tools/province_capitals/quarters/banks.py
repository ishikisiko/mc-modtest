"""双埠和中州天衡殿的桥、临水翼楼及展廊。"""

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
from .kit import DIRS, WATER, slab, stair, vmat
from .streetlife import (
    bamboo_blind,
    basket,
    cabinet,
    chimney,
    cloud_brace,
    split_banner,
    tray,
)


def skiff(p, dye="青", long=5):
    k = p.k
    for u in [-1, 0, 1]:
        for v in range(-long + abs(u), long + 1 - abs(u)):
            p.put(u, -1, v, k.plank)
            if u:
                p.put(u, 0, v, k.one("boat_side", "舷板", k.frame + "x", (0, 0, 12, 16, 7, 16), (p.q + u) % 4))
            elif abs(v) == long:
                p.put(u, 0, v, k.footpost())
            elif abs(v) == long - 1:
                p.put(u, 0, v, slab("spruce"))
    for v in (-2, 2):
        for u in (-1, 1):
            p.fill(u, 0, v, u, 1, v, k.post(6))
        p.put(0, 0, v, slab("spruce"))
    for v in range(-2, 3):
        for u in (-1, 0, 1):
            if not u:
                p.put(u, 2, v, k.one("junk" + dye, "舱篷顶", k.mat("cloth" + dye), (0, 6, 0, 16, 10, 16)), 2)
            else:
                p.put(u, 2, v, k.blind((p.q + u) % 4, dye), 2)
    p.light(0, 1, 2, "朱")
    p.put(0, 0, -3, k.goods(p.q, "鱼" if k.r == "donghai" else "粮"))


def winch(p, tall=7):
    k = p.k
    for u in (-1, 1):
        p.put(u, 0, 0, k.foot)
        p.fill(u, 1, 0, u, tall - 2, 0, k.beam)
        p.put(u, tall - 1, 0, k.bracket(p.q))
        for j in range(1, 4):
            p.put(u, tall - 1 - j, -j, k.beam)
            p.put(u, tall - 1 - j, 1 - j, k.beam)
        p.fill(u, 0, -3, u, tall - 5, -3, k.post(10))
    for j in range(-3, 5):
        p.put(0, tall - 1, j, k.beamx((p.q + 1) % 4))
        p.put(0, tall, j, k.plank)
    p.put(0, tall + 1, 4, k.drip(p.q))
    p.fill(0, tall - 4, 4, 0, tall - 2, 4, "minecraft:chain[axis=y,waterlogged=false]")
    p.put(0, tall - 5, 4, "minecraft:barrel[facing=up,open=false]")
    p.put(0, 1, 0, "minecraft:barrel[facing=east,open=false]")
    p.put(0, 2, 0, k.grille(p.q, "冰", False))


def bell(p):
    k = p.k
    p.put(0, 0, 0, k.foot)
    for i in [-1, 1]:
        p.pillar(i, 0, 0, 4, 1)
    p.put(0, 4, 0, k.beamx(p.q, True))
    p.put(0, 3, 0, "minecraft:chain[axis=y,waterlogged=false]")
    p.put(
        0,
        2,
        0,
        k.unit(
            "bell",
            "铜铃",
            [
                (k.gilt, 6, 12, 6, 10, 16, 10),
                (k.accent, 4, 6, 4, 12, 12, 12),
                (k.accent, 2, 2, 2, 14, 6, 14),
                (k.gilt, 0, 1, 0, 16, 3, 16),
                (k.gilt, 4, 8, 4, 12, 10, 12),
            ],
        ),
    )
    roof(p, 2, 1, 5, 1, 1)


def sail(p, w, span, h, color):
    k = p.k
    for x in range(-w, w + 1):
        for v in range(span + 1):
            dy = abs(2 * v - span)
            mat = k.mat("trim" + color if abs(x) == w else "cloth" + color)
            off = min(12, dy)
            if v == 0 or v == span:
                p.put(x, h, v, k.bar(p.q), 2)
            else:
                p.put(
                    x,
                    h - 1,
                    v,
                    k.one(
                        "sail" + color + str(off) + str(abs(x) == w),
                        "遮阳帆布",
                        mat,
                        (0, off + 1, 0, 16, off + 3, 16),
                        p.q,
                    ),
                    2,
                )
    for z in (0, span):
        for x in (-w, w):
            p.pillar(x, z, 0, h)


def brazier(p):
    k = p.k
    iron = k.mat("metal")
    gold = k.gilt
    p.put(0, 0, 0, k.footpost())
    p.put(
        0,
        1,
        0,
        k.unit(
            "coal",
            "燃炭火盆",
            [
                (iron, 3, 0, 3, 13, 3, 13),
                (iron, 1, 3, 1, 15, 6, 15),
                (gold, 0, 6, 0, 16, 8, 16),
                (k.mat("red_lamp"), 1, 8, 1, 15, 10, 15),
                (k.mat("light"), 4, 10, 5, 10, 13, 12),
                (k.mat("red_lamp"), 10, 10, 1, 13, 15, 6),
            ],
        ),
    )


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


def landing_house(p, title, wide=7, upper=True, open=False):
    k = p.k
    p.fill(-wide, -1, -5, wide, -1, 7, k.floor)
    highwall(p, wide, 5, 5, "open" if open else "hall", "wall", "screen", 0, 5, "长")
    side = p.local(0, 0, 5)
    posts = divisions(-wide, wide, 5)
    patio(side, posts, 5, 2)
    cloud_brace(side.local(0, 0, 2), posts, 5)
    for u in (-wide + 2, wide - 2):
        side.light(u, 4, 2, "朱", 1)
    if upper:
        p.fill(-wide, 5, -5, wide, 5, 6, k.floor, 4)
        top = p.local(0, 6, 0)
        highwall(top, wide - 1, 4, 4, "screen", "wall", "wall", 0, 4, "回")
        patio(top.local(0, 0, 4), divisions(-wide + 1, wide - 1, 5), 4, 2, 0, True)
        roof(top, wide + 1, 7, 5, 3, 1)
        lip(side, wide + 1, 6, 3, posts=posts)
        for i in range(6):
            p.put(wide - 1, i, 3 - i, stair("spruce", p.q + 2))
            if i >= 3 and i < 5:
                p.put(wide - 1, 5, 3 - i, None)
    else:
        roof(p, wide + 1, 8, 6, 3)
    plaque(p.local(0, 5, 8), title)
    for side in (-1, 1):
        cabinet(p.local(side * 3, 0, -4), 2, "书" if side > 0 else "陶")
        for z in range(-2, 3):
            p.put(4 * side, 0, z, k.goods(p.q, "案"))
            if z % 2:
                p.put(4 * side, 1, z, k.goods(p.q, "纸" if side < 0 else "茶"))
            p.put(5 * side, 0, z, stair("spruce", p.q + side))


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
                    p.put(u, 0, z, k.footpost())
                    if z % 10 == 1:
                        p.put(u, 1, z, k.light("白", False))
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
    for u in range(-2, 3):
        shopfront.put(u, 0, 0, k.counter(p.q))
        tray(shopfront.local(u, 1, 0), "书" if u % 2 else "陶", abs(u))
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
        skiff(p.local(24, 0, z), k.fabric, 4 if r == "ximo" else 5)
    landing_house(p.local(0, 0, -58), "寄宝楼", 10, True)
    for x in (-12, 12):
        garden(p.local(x, 0, -46), 3, 4)
        garden(p.local(x, 0, -66), 3, 4)
    for z in (-18, -33, -54, -69):
        for u in [17, 31]:
            stone_lamp(p.local(u, 0, z))
    # 对岸的建筑按各处营生重新排布，不将同一座副殿反复换色。
    if r == "donghai":
        landing_house(p.local(48, 0, -27, 3), "验货栈", 11, True, True)
        landing_house(p.local(47, 0, -57, 3), "听涛阁", 8, False)
        for v in [-17, -32, -58]:
            winch(p.local(30, 0, v, 3), 8)
        arcade(p.local(47, 0, -6), 14, 4, True, False, (0,), 1)
        for v in (-22, -25, -28):
            for u in (34, 35):
                p.put(u, 0, v, "minecraft:barrel[facing=up,open=false]")
                p.put(u, 1, v, k.goods(p.q, "鱼"))
        for z in (-22, -51, -65):
            garden(p.local(60, 0, z), 3, 5)
        framed_pond(p.local(46, 0, -43), 6, 4, True)
    elif r == "nanjiang":
        landing_house(p.local(50, 0, -41, 3), "水榭茶楼", 9, True, True)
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
        landing_house(p.local(50, 0, -57, 3), "藏珍楼", 10, True)
        for u in (35, 60):
            arcade(p.local(u, 0, -24, 3 if u < 40 else 1), 12, 4, True, False, (0,), 2)
        framed_pond(p.local(47, 0, -24), 5, 7, True)
        for v in (-16, -35):
            sail(p.local(39, 0, v, 1), 2, 16, 6, "青")
        bell(p.local(34, 0, -45, 3))
    else:
        landing_house(p.local(51, 0, -51, 3), "验器厅", 10, True)
        landing_house(p.local(47, 0, -21, 3), "熔金栈", 9, False, True)
        paint_moyu(p.local(45, 0, -21, 3))
        winch(p.local(31, 0, -25, 3), 9)
        winch(p.local(31, 0, -50, 3), 8)
        for u in (34, 39, 60):
            for z in (-13, -34, -59, -68):
                brazier(p.local(u, 0, z))
        for z in (-30, -62):
            garden(p.local(59, 0, z), 3, 3)
        bronze_scale(p.local(36, 0, -39, 3))
        arcade(p.local(49, 0, -70), 13, 4, False, False, (0,), 2)


def zhong_gallery(p, dye, title, wares):
    k = p.k
    arcade(p, 15, 5, True, False, (0,), 2)
    for i, name in enumerate(wares):
        x = -12 + i * 6
        b = p.local(x, 0, 0)
        for u in (-1, 0, 1):
            b.put(u, 0, 0, k.counter(p.q))
            tray(b.local(u, 1, 0), name, abs(u))
        for u in (-1, 0, 1):
            b.put(u, 4, 1, k.bar(b.q))
        b.put(0, 5, 1, k.beamx(b.q))
        b.put(0, 5, 0, k.beamx(b.q))
        b.light(1, 4, 0, "白", 1)
        split_banner(b.local(-1, 3, 1), 3, dye)
    plaque(p.local(0, 5, 3), title)


def hall_three(p):
    # 展示总殿临街和前两进；后山院落在本次剖切范围以外。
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
    zhong_gallery(p.local(31, 0, -15, 2), "青", "经籍廊", ("书", "纸", "香", "书", "陶"))
    zhong_gallery(p.local(-31, 0, -15, 2), "朱", "器物廊", ("陶", "铁", "玉", "灯", "纸"))
    for i in (-1, 1):
        for v in (-8, -23):
            garden(p.local(52 * i, 0, v), 4, 5)
        framed_pond(p.local(12 * i, 0, -20), 4, 5, i == -1)
        for u in (17, 26, 43, 51):
            stone_lamp(p.local(i * u, 6, -33))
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
    bookshop(top.local(35, 0, -39), 7, 4, 5, True)
    landing_house(top.local(-35, 0, -40), "典藏楼", 7, False)
    for u in (-34, 35):
        landing_house(top.local(u, 0, -69), "鉴宝院", 7, False)
    arcade(top.local(0, 0, -75), 15, 4, True, False, (0,), 2)
    grey_rail(top.local(-58, 0, -33), 117, (23, 58, 93))
    for x in (-8, 8):
        stone_lamp(top.local(x, 0, -39), 3)
