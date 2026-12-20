"""折街市厅以及正对东荒主街和城门的两处住宅。"""

from .architecture import bench, facade, lip, patio, roof
from .hall import court_floor, garden, lattice_panel, plaque, stone_lamp
from .kit import FLAG, GRASS, STREET, slab, stair
from .streetlife import (
    bamboo_blind,
    cabinet,
    cloud_brace,
    jars,
    path_run,
    split_banner,
    tray,
)


def market_steps(w):
    """市厅前阶沿接巷的实际半格标高向东拓宽，西侧让开 09 号联宅。"""
    path = next(row["points"] for row in w.c["access_paths"] if row["building_id"] == "market")
    start, _, head = path[0]
    left, right = start - 1, start + 5
    for x, feet, z in path:
        y = feet - 1
        surface = w.get((x, y, z))
        if x != start or not surface:
            raise ValueError(("市厅前阶缺少直行接巷", x, y, z))
        # 两端灯座只落在整砖上，下面仍沿用三格宽的巷道。
        full = "_slab[" not in surface and "_stairs[" not in surface
        landing = y == w.ground[z, x] and full
        if z == head and not full:
            raise ValueError(("市厅门台缺少整砖", x, y, z))
        for u in range(left, right + 1):
            for h in range(int(w.ground[z, u]), y):
                w.put(u, h, z, w.k.foot)
            w.put(u, y, z, surface)
            if u in (left, right) and (z == head or landing):
                w.put(u, y + 1, z, w.k.foot)
                stone_lamp(w.frame(u, y + 2, z))
        if landing:
            return
    raise ValueError("市厅前阶缺少落地平台")


def trading_house(w):
    # 谷中折街市厅：原址 25 x 23，门在南侧。两翼摊廊夹三开间中厅，中间保留过道。
    k = w.k
    p = w.frame(122, 18, 359)
    w.clear(110, 348, 135, 371, 18)
    court_floor(p, -12, -11, 12, 11)
    p.fill(-11, -1, -10, 11, -1, 7, k.floor)
    path_run(p, 3, -10, 11, False)
    for side in (-1, 1):
        wing = p.local(9 * side, 0, 0)
        for z in (-9, -4, 1, 6):
            for u in (-2, 2):
                wing.pillar(u, z, 0, 4)
                wing.put(u, 4, z + 1, k.support(wing.q))
            for u in (-1, 0, 1):
                wing.put(u, 4, z, k.beamx(wing.q))
        for z in range(-9, 7):
            if z not in (-9, -4, 1, 6):
                for u in (-2, 2):
                    wing.put(u, 4, z, k.beamx(1))
                wing.put(side * 2, 0, z, k.st)
                for j in range(1, 4):
                    wing.put(side * 2, j, z, k.grille(1 if side > 0 else 3, "方") if z % 5 != 0 else k.wall)
        for z in (-7, -2, 3):
            t = wing.local(0, 0, z, 3 if side > 0 else 1)
            for u in (-1, 0, 1):
                t.put(u, 0, 0, k.counter(t.q))
                ware = (
                    ("粮" if side < 0 else "布")
                    if z == -7
                    else (("陶" if side < 0 else "茶") if z == -2 else ("竹" if side < 0 else "果"))
                )
                tray(t.local(u, 1, 0), ware, abs(u))
            split_banner(t.local(-1, 3, 1), 3, "青" if side > 0 else "棕")
            t.light(0, 3, 2, "白")
        roof(wing.local(0, 0, -1, 1), 10, 3, 5, 2)
        stone_lamp(wing.local(1, 0, 8))
        wing.light(0, 3, 6, "朱")
    # 中厅柱廊架在进深方向。山花下嵌一扇采光木窗，走到门前可看到秤与交易桌。
    main = p.local(0, 0, -1)
    for u in (-6, 6):
        long = main.local(u, 0, 0, 1 if u > 0 else 3)
        pos = facade(long, 8, 7, "open", span=5)
        cloud_brace(long, pos, 7)
        for x in range(-7, 8):
            if x not in pos:
                long.put(x, 5, 0, k.plank)
                long.put(x, 6, 0, k.grille(long.q, "长", True))
    facade(main.local(0, 0, -8, 2), 6, 7, "screen", trim="回")
    front = main.local(0, 0, 8)
    posts = (-6, -3, 3, 6)
    for u in range(-6, 7):
        front.put(u, 7, 0, k.beamx(0, True))
        if u in posts:
            front.pillar(u, 0, 0, 7)
            front.put(u, 7, 1, k.support(0, 1))
        else:
            front.put(u, 6, 0, k.grille(0, "冰", False))
            if abs(u) > 3:
                lattice_panel(front.local(u, 0, 0), 4)
    patio(front, posts, 5, 2)
    cloud_brace(front.local(0, 0, 2), posts, 5)
    lip(front, 7, 6, 4, posts=posts)
    roof(main.local(0, 0, 0, 1), 10, 7, 8, 3)
    plaque(front.local(0, 5, 3), "折街市厅")
    for u in (-4, 4):
        front.light(u, 4, 2, "朱", 1)
        front.put(u, 0, 1, k.pot())
    for v in (-7, -1, 5):
        for u in range(-5, 6):
            p.put(u, 7, v, k.beamx(0))
        for u in (-4, 0, 4):
            p.light(u, 6, v, "白", 1)
    for side in (-1, 1):
        cabinet(p.local(side * 3, 0, -8), 2, "粮" if side > 0 else "书", 3)
        for v in (2, -3):
            t = p.local(side * 4, 0, v, 3 if side > 0 else 1)
            for x in range(-1, 2):
                t.put(x, 0, 0, k.goods(t.q, "案"))
                t.put(x, 1, 0, k.goods(t.q, "纸" if x else "茶"))
            for x in (-1, 1):
                t.put(x, 0, 1, slab("spruce"))
    for x in range(110, 135):
        for h in [15, 16]:
            w.put(x, h, 370, k.st)
    market_steps(w)
    # 市厅的工作位和聚谈位。
    for x, z in ((112, 351), (123, 360)):
        p.w.put(x, 18, z, None)
        p.w.put(x, 19, z, None)


def house_life(w, which):
    k = w.k
    if which == "house_014":
        b = w.frame(100, 15, 347, 2)
        for u in range(-7, 8):
            if u not in (-7, -2, 3, 7):
                b.put(u, 0, 0, k.panel(b.q))
                b.put(u, 1, 0, k.grille(b.q, "长" if u < 0 else "回"))
                b.put(u, 2, 0, k.grille(b.q, "方"))
            b.put(u, -1, 2, k.flag(u % 3, True))
        for u in (-7, -2, 3, 7):
            b.pillar(u, 1, 0, 3)
            b.put(u, 3, 2, k.support(b.q))
        for x in (0, 5):
            b.light(x, 2, 1, "白")
        for x in (-1, 1, 2):
            b.put(x, 2, 0, k.wall)
            b.put(x, 1, 0, k.wall)
        for u in (
            -5,
            -4,
            -3,
        ):
            b.put(u, 0, 1, slab("spruce"))
        bamboo_blind(b.local(-5, 2, 1), 3)
        for x in (-6, 2, 6):
            b.put(x, 0, 1, k.pot())
        # 在西北角把檐廊折回来，给从折街走到住区的人留一处靠坐的位置。
        west = w.frame(93, 15, 351, 3)
        for u in (-4, -1, 4):
            west.pillar(u, 1, 0, 3)
            west.put(u, 3, 2, k.support(3))
        for u in range(-4, 5):
            west.put(u, -1, 1, k.st)
            if u not in (-4, -1, 4):
                west.put(u, 3, 1, k.beamx(3))
        lip(west, 4, 4, 2, posts=(-4, -1, 4))
        west.light(2, 2, 1, "白")
        west.fill(-4, 0, 1, -4, 2, 1, None)
        b.fill(7, 0, 0, 7, 2, 0, k.wall)
        bench(west.local(1, 0, 1), 1, False)
        west.put(3, 0, 1, k.pot())
        jars(west.local(-3, 0, 1), "酱瓮")
        b.put(-6, 0, 2, k.pot())
        for x in range(94, 107):
            if w.get((x, 15, 345)) and not w.tags.get((x, 15, 345)):
                w.put(x, 15, 345, None)
            if not w.tags.get((x, 14, 345)):
                w.put(x, 14, 345, k.flag(x % 3))
        for z in range(344, 349):
            for x in (89, 90, 91):
                if w.info((x, 15, z)) in (STREET, FLAG):
                    w.put(x, 15, z, k.flag(z % 3))
        for v in (-2, -1, 0, 1, 2):
            if not west.get(v, 0, 2):
                west.put(v, -1, 2, k.flag(v % 3))
    elif which == "house_012":
        p = w.frame(116, 13, 412)
        for x in (-3, 0, 3):
            p.pillar(x, 1, 0, 3)
            p.pillar(x, 1, 5, 8)
            p.put(x, 8, 2, k.support(0), 2)
        for x in (-2, -1, 1, 2):
            p.put(x, 0, 0, k.panel(0))
            p.put(x, 5, 1, k.rail(0, True))
            p.put(x, 1, 0, k.grille(0, "长"))
            p.put(x, 2, 0, k.grille(0, "方"))
            p.put(x, 6, 0, k.grille(0, "冰"))
            p.put(x, 7, 0, k.grille(0, "回"))
        for x in (-2, 2):
            p.light(x, 2, 1, "白")
            p.light(x, 7, 1, "白")
        for x in range(-3, 4):
            p.put(x, 8, 1, k.beamx(0))
        for x in (-3, 0, 3):
            p.put(x, 8, 1, k.bracket(0))
        p.put(1, 0, 1, k.pot())
        jars(p.local(-1, 0, 1), "酱瓮")
        for u in range(-4, 5):
            for v in (2, 3, 4):
                p.put(u, -1, v, k.flag((u + v) % 3, True))
                if p.get(u, 0, v) in (GRASS, "minecraft:dirt"):
                    p.put(u, 0, v, None)
        for u in (-3, 3):
            p.put(u, 0, 3, k.pot())
        for u in range(-2, 3):
            p.put(u, -1, 5, stair("stone_brick", 2))
        garden(p.local(10, -1, 3), 2, 2)
        # 二楼两侧的小檐落在同一排柱头上，空出门前的开间。
        for side in (-1, 1):
            e = p.local(side * 3, 0, -2, 1 if side > 0 else 3)
            lip(e, 2, 4, 2)
            for u in range(-2, 3):
                if u % 2:
                    e.put(u, 3, 1, k.beamx(e.q))
                else:
                    e.pillar(u, 1, 0, 3)
                    e.put(u, 3, 2, k.support(e.q))
        for i in (-1, 1):
            p.put(i, 3, 1, k.haunch(0, i < 0))
