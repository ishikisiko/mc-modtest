"""天衡殿院落。保留院址、入院方向、交易点与座席标高；局部坐标的 +v 朝街。"""

from .architecture import divisions, highwall, lip, patio, roof
from .interiors import books, front_arcade, loft_stairs, shop_counter
from .kit import GRASS, WATER, qdir, slab, stair, vmat
from .streetlife import cloud_brace, lane_gate


def hall_frame(w):
    q = qdir(next(i["facing"] for i in w.c["entries"] if i["id"] == "tianheng"))
    return w.frame(*w.c["tianheng"]["entry"], q)


def approach(p, u, h, v, state):
    x, y, z = p.at(u, h, v)
    p.w.put(x, y, z, state)
    p.w.entrance[x, z] = y, state


def court_floor(p, x, z, X, Z, y=-1, edge=True, fill=False):
    k = p.k
    for i in range(x, X + 1):
        for j in range(z, Z + 1):
            d = min(i - x, X - i, j - z, Z - j)
            state = k.flag((i * 5 + j * 3 + i * j) % 3)
            if d == 0 and edge:
                state = k.foot
            if d == 1 and edge:
                state = k.st
            p.put(i, y, j, state)
            if fill or not p.get(i, y - 1, j):
                p.put(i, y - 1, j, k.foot)


def walk(p, length, width=2, start=0):
    k = p.k
    for j in range(start, start + length):
        for i in range(-width, width + 1):
            s = k.flag((i * 3 + j + i * j) % 3, abs(i) == width - 1)
            if abs(i) == width:
                s = k.foot
            p.put(i, -1, -j, s)


def stone_lamp(p, h=2):
    p.join(0, 0, 0, "dressed", "foot")
    for j in range(1, h-1):
        p.join(0, j, 0, "dressed", "post")
    p.join(0, h-1, 0, "dressed", "lantern")


def lattice_panel(p, bands=2):
    """门两旁用窗槛收口，上槛与檐枋相接。"""
    p.join(0, 0, 0, "pine", "sash_foot")
    for y in range(1, bands+1):
        p.join(0, y, 0, "pine", "sash")
    p.join(0, bands+1, 0, "pine", "sash_top")


def perimeter(p, n, h=3, screen=True):
    k = p.k
    for i in range(n):
        p.put(i, 0, 0, k.st)
        p.fill(i, 1, 0, i, h - 1, 0, k.wall)
        if screen and 2 <= i % 7 <= 4:
            for y in range(1, h - 1 if h > 3 else h):
                p.put(i, y, 0, k.grille(p.q, "冰", False))
        if i % 7 == 0 or i == n - 1:
            p.fill(i, 0, 0, i, h - 1, 0, k.beam)
        p.put(i, h, 0, k.drip(p.q), 2)


def arcade(p, rx, h=4, screens=False, rail=True, open_at=(), depth=1):
    k = p.k
    posts = divisions(-rx, rx, 5)
    for turn in (0, 2):
        side = p.local(0, 0, 0, turn).local(0, 0, depth)
        for u in range(-rx, rx + 1):
            side.put(u, h, 0, k.beamx(side.q, turn == 0))
            if u in posts:
                side.pillar(u, 0, 0, h, 0)
                side.put(u, h, 1, k.support(side.q), 2)
                for v in range(1, 2 * depth):
                    side.put(u, h, -v, k.beamx((side.q + 1) % 4))
                continue
            if min((abs(u - s * (1 if not turn else -1)) for s in open_at), default=6) > 1:
                if turn == 2 and screens:
                    lattice_panel(side.local(u, 0, 0), h - 2)
                elif rail and turn == 2:
                    side.put(u, 0, 0, k.rail(side.q))
        cloud_brace(side, posts, h, False)
        for a, b in zip(posts, posts[1:]):
            if turn == 0 and a % 2 == 0:
                side.light((a + b) // 2, h - 1, 0, "白")
    roof(p, rx + 1, depth + 1, h + 1, 1)


def doorleaf(p):
    k = p.k
    frame = k.frame
    g = k.gilt
    for j in range(4):
        b = [(k.finish, 1, 0, 5, 15, 16, 11), (frame, 0, 0, 4, 2, 16, 12), (frame, 14, 0, 4, 16, 16, 12)]
        for x in (4, 11):
            for y in (4, 12):
                b.append((g, x, y, 11, x + 2, y + 2, 13))
        if j == 1:
            b.extend([(g, 5, 5, 11, 11, 12, 14), (k.mat("metal"), 6, 2, 13, 10, 8, 15)])
        if j == 0:
            b.append((frame, 0, 0, 4, 16, 4, 12))
        p.put(0, j, 0, k.unit("doorgong" + str(j), "铜钉朱扉", b, p.q))


def plaque(p, txt):
    k = p.k
    left = -(len(txt) // 2)
    right = left + len(txt) - 1
    p.sign(0, 0, 0, txt)
    for u, mirror in ((left - 1, 0), (right + 1, 1)):
        b = [
            (k.frame + "x", 0, 3, 6, 16, 13, 11),
            (k.edge, 2, 5, 5, 14, 11, 12),
            (k.gilt, 3, 7, 12, 13, 9, 13),
            (k.gilt, 6, 5, 12, 10, 11, 13),
        ]
        p.put(u, 0, 0, k.unit("plaqueEnds", "匾额如意头", b, p.q))


def gatehouse(p, wide=7, h=7, depth=7, title="天衡殿", grand=1):
    k = p.k
    pillars = [-wide, -3, 3, wide] if wide <= 8 else [-wide, -7, -4, 4, 7, wide]
    for n in (0, -depth):
        front = p.local(0, 0, n, 2 if n else 0)
        for u in range(-wide, wide + 1):
            front.put(u, h, 0, k.beamx(front.q, True))
            if u in pillars:
                front.pillar(u, 0, 0, h, 1)
                front.put(u, h, 1, k.support(front.q, 1), 2)
            else:
                front.put(u, h - 1, 0, k.grille(front.q, "冰", False))
                if abs(u) > 3:
                    front.put(u, 0, 0, k.rail(front.q, 1))
                    if n == 0:
                        front.put(u, h - 2, 0, k.grille(front.q, "回", False))
        for pair in zip(pillars, pillars[1:]):
            a, b = pair
            for u, right in [(a + 1, False), (b - 1, True)]:
                front.put(u, h - 2, 0, k.haunch(front.q, right, True))
        for i in (-wide + 2, wide - 2):
            front.put(i, h - 1, 1, k.support(front.q, 1))
            front.light(i, h - 2, 1, "朱", 1)
        for i in (-3, 3):
            front.put(i, h - 1, 1, k.support(front.q, 1))
            front.light(i, h - 2, 1, "朱", 1)
        plaque(front.local(0, h - 1, 1), title)
        for u in (-2, 2):
            front.put(u, h, 1, k.support(front.q, 1))
    for u in pillars:
        for v in range(1 - depth, 0):
            p.put(u, h, v, k.beamx((p.q + 1) % 4, True))
            if v == -depth // 2:
                p.pillar(u, v, 0, h, 1)
            elif abs(u) == wide and v in (-2, 1 - depth):
                lattice_panel(p.local(u, 0, v, 1 if u > 0 else 3), h - 3)
    for side in (-1, 1):
        doorleaf(p.local(side * 3, 0, -2, 1 if side < 0 else 3))
        doorleaf(p.local(side * 3, 0, -3, 1 if side < 0 else 3))
        for u in range(4, wide):
            p.put(side * u, h - 2, -3, k.grille(p.q, "长"))
            lattice_panel(p.local(side * u, 0, -3), h - 4)
        if wide >= 7:
            stone_lamp(p.local(side * (wide - 1), 0, 1), 2)
    for v in (-1, -depth + 1):
        for u in range(-wide, wide + 1):
            if u not in pillars:
                p.put(u, h, v, k.beamx(p.q))
    roof(p.local(0, 0, -depth // 2), wide + 2, depth // 2 + 2, h + 1, hip=3, grand=grand)
    for u in (-wide, wide):
        p.put(u, h - 1, 1, k.support(p.q, 1))
    if grand >= 2:
        part = p.local(0, h + 3, -depth // 2)
        highwall(part, wide - 3, 2, 4, "screen", "screen", "wall", 1, 4, "冰")
        roof(part, wide, 4, 5, 2, 1)


def bookshop(p, rx):
    # p 为柜心；前方一格永远留给读者，展架向两侧退让。
    k = p.k
    deep, high = 4, 5
    mid = p.local(0, 0, -1)
    mid.fill(-rx, -1, -deep, rx, -1, deep, k.floor)
    highwall(mid, rx, deep, high, "open", "screen", "wall", 0, 4, "回")
    front = mid.local(0, 0, deep)
    for x in range(-rx + 1, rx):
        front.fill(x, 0, 0, x, high - 1, 0, None)
        if abs(x) >= 4:
            lattice_panel(front.local(x, 0, 0), high - 2)
        front.put(x, high, 0, k.beamx(front.q, True))
    for u in (-rx, -3, 3, rx):
        front.pillar(u, 0, 0, high, 1)
        front.put(u, high, 1, k.support(p.q, 1), 2)
    cloud_brace(front, [-rx, -3, 3, rx], high, True)
    for u in (-3, 3):
        front.light(u, high - 1, 1, "白", 1)
    shop_counter(p)
    mid.fill(-rx, high, -deep, rx, high, deep + 1, k.floor, 4)
    top = mid.local(0, high + 1, 0)
    highwall(top, rx - 1, deep - 1, 4, "hall", "wall", "screen", 0, 4, "冰")
    gallery = top.local(0, 0, deep + 1)
    patio(top.local(0, 0, deep - 1), [-rx + 1, -2, 2, rx - 1], 4, 2, 1, True)
    for u in (-rx + 2, rx - 2):
        gallery.light(u, 3, 0, "朱")
        gallery.put(u, 0, -1, k.pot())
    roof(top, rx + 1, deep + 2, 5, 3, 1)
    lip(front, rx + 1, high, 2, grand=1, posts=(-rx, -3, 3, rx))
    loft_stairs(mid, rx - 2)
    books(mid)
    plaque(front.local(0, high, 1), "琳琅阁")


def bronze_scale(p, base=0):
    """庭内铜衡和总殿的衡纹共用横担、吊耳、吊索和托盘。左右翻边由同一块旋转。"""
    for u in (-1, 0, 1):
        p.join(u, base, 0, "dressed", "pedestal")
    for h in range(1, 5):
        p.join(0, base+h, 0, "brass", "post")
    p.join(0, base+5, 0, "brass", "through")
    p.join(0, base+6, 0, "brass", "crown")
    for side in (-1, 1):
        for offset in (1, 2):
            p.join(side*offset, base+5, 0, "brass", "beam")
        u = side*3
        p.join(u, base+5, 0, "brass", "lug", 0 if side == 1 else 2)
        p.join(u, base+4, 0, "brass", "tie")
        p.join(u, base+3, 0, "brass", "fork")
        p.join(u, base+2, 0, "brass", "pan")
        p.join(u-1, base+2, 0, "brass", "lip", 2)
        p.join(u+1, base+2, 0, "brass", "lip")


def framed_pond(p, rx, rz, scale=False):
    k = p.k
    for u in range(-rx, rx + 1):
        for v in range(-rz, rz + 1):
            d = min(rx - abs(u), rz - abs(v))
            if d == 0:
                p.put(u, -1, v, k.foot)
                p.put(u, 0, v, slab("stone_brick"))
            else:
                p.put(u, -2, v, k.foot)
                p.put(u, -1, v, WATER)
                if k.r != "beiyuan" and (not scale or max(abs(u), abs(v)) > 1) and (u * 7 + v * 3) % 13 == 1:
                    p.put(u, 0, v, "minecraft:lily_pad")
    if scale:
        p.fill(-1, -1, -1, 1, -1, 1, k.foot)
        bronze_scale(p)


def grey_rail(p, n, openings=()):
    for u in range(n):
        if any(abs(u - o) <= 2 for o in openings):
            continue
        end = u % 4 == 0 or u+1 == n
        p.join(u, 0, 0, "dressed", "finial" if end else "parapet")


def assembly(p, rx=11, rz=10, h=7, upper=5):
    k = p.k
    p.fill(-rx, -1, -rz, rx, -1, rz, k.floor)
    highwall(p, rx, rz, h, "open", "screen", "wall", 1, 5, "回")
    outer = p.local(0, 0, rz)
    posts = [-rx, -7, -3, 3, 7, rx] if rx >= 11 else [-rx, -3, 3, rx]
    for x in range(-rx + 1, rx):
        outer.fill(x, 0, 0, x, h - 1, 0, None)
        outer.put(x, h, 0, k.beamx(p.q, True))
        if abs(x) > 3 and abs(x) != 7:
            lattice_panel(outer.local(x, 0, 0), h - 3)
        outer.put(x, h - 1, 0, k.grille(p.q, "冰", False))
    for u in posts:
        outer.pillar(u, 0, 0, h, 1)
    patio(outer, posts, h, 2, 1)
    front = outer.local(0, 0, 2)
    cloud_brace(front, posts, h, 1)
    for u in (-rx + 2, -5, 5, rx - 2):
        front.light(u, h - 2, 0, "朱", 1)
        front.put(u, h - 1, 0, k.grille(p.q, "冰", False))
    for u in (-3, 3):
        front.put(u, h - 1, 1, k.support(front.q, 1))
        front.light(u, h - 2, 1, "朱", 1)
        doorleaf(outer.local(u, 0, -1, 1 if u < 0 else 3))
    for u in [-rx + 1, rx - 1]:
        stone_lamp(outer.local(u, 0, 3))
    # 屋架落在内柱上。重檐之间设透光花窗，避免两层实心大屋顶直接相叠。
    a, b = rx - 3, rz - 3
    for u in (-a, a):
        for v in (-b, 0, b):
            p.pillar(u, v, 0, h + 2, 1)
    for v in (-b, 0, b):
        for u in range(-a + 1, a):
            p.put(u, h + 1, v, k.beamx(p.q, True))
            if u % 4 == 0:
                p.light(u, h, v, "白", 1)
    for side in [-1, 1]:
        for v in range(-b, b + 1):
            p.put(side * a, h + 1, v, k.beamx((p.q + 1) % 4, True))
    low = h + 1
    roof(p, rx + 3, rz + 3, low, 4, 1, (a, b))
    top = p.local(0, h + 3, 0)
    highwall(top, a, b, upper, "screen", "screen", "screen", 1, 4, "冰")
    for turn in range(4):
        side = top.local(0, 0, 0, turn)
        d = b if turn % 2 == 0 else a
        w = a if turn % 2 == 0 else b
        for u in range(-w, w + 1):
            side.put(u, -1, d, k.beamx(side.q, True))
            side.put(u, 0, d + 1, k.rail(side.q, True))
            side.put(u, -1, d + 1, k.beamx(side.q, True))
        for u in divisions(-w, w):
            side.pillar(u, d + 1, 0, upper, 1)
            side.put(u, upper, d + 2, k.support(side.q, 1), 2)
        for u in range(-w, w + 1):
            if u not in divisions(-w, w):
                side.put(u, upper, d + 1, k.beamx(side.q, True))
    roof(top, a + 3, b + 3, upper + 1, 5, 2)
    for u in (-a + 2, a - 2):
        top.light(u, upper - 1, b + 1, "朱", 1)
    plaque(front.local(0, h - 1, 1), "拍卖厅")
    plaque(top.local(0, upper - 1, b + 1), "天衡殿")
    # 连续的脊下横梁，从檐下和屋顶剖开后都能看见其承托关系。
    for v in (-b + 1, b - 1):
        top.fill(-a, upper, v, a, upper, v, k.plank)
    for u in (-a + 1, 0, a - 1):
        for v in range(-b, b + 1):
            top.put(u, upper + 1, v, k.beamx((p.q + 1) % 4))
    return front


def rostrum(p):
    k = p.k
    p.put(0, 0, 0, k.counter(p.q))
    for x in (-2, -1, 1, 2):
        p.join(x, 0, 0, "pine", "cabinet")
    for x in (-2, 2):
        p.join(x, 1, 0, "dressed", "lantern")
    for x in [-2, 2]:
        p.pillar(x, -1, 0, 4, 1)
    for x in range(-1, 2):
        p.put(x, 4, -1, k.beamx(p.q, True))
        p.put(x, 3, -1, k.grille(p.q, "冰", True))
        for h in range(3):
            p.put(x, h, -1, k.paint)
    p.sign(0, 3, 0, "竞价席")


def seat_deck(p, half, h, aisle=1):
    k = p.k
    # 两格深的座席前廊和沿墙台阶。座标格是站位，不放挡路的实体座椅。
    p.fill(-half, 0, -2, half, h - 1, 1, k.plank)
    for u in range(-half, half + 1):
        p.put(u, h - 1, 1, k.floor)
        if abs(u) > aisle:
            p.join(u, h, -1, "cedar", "bench")
        if u in (-half, half):
            p.join(u, h, 0, "pine", "rail", 1)
    for u in range(-aisle, aisle + 1):
        for j in range(h):
            p.fill(u, 0, 1 + h - j, u, j - 1, 1 + h - j, k.plank)
            p.put(u, j, 1 + h - j, stair("spruce", p.q + 2))
    for u in (-half, half):
        p.join(u, h, 1, "dressed", "lantern")


def garden(p, rx, rz):
    k = p.k
    if k.r != "moyu":
        p.w.bed(p, rx, rz)
        return
    for x in range(-rx, rx + 1):
        for z in range(-rz, rz + 1):
            d = min(rx - abs(x), rz - abs(z))
            p.put(x, -1, z, k.foot if d == 0 else GRASS)
            if not d:
                p.put(x, 0, z, slab("stone_brick"))
            elif (x * 2 + z * 5) % 7 in (0, 1):
                p.put(x, 0, z, vmat("azalea"))
    p.fill(-1, 0, 0, 1, 1, 0, vmat("tuff"))
    p.fill(0, 1, 0, 0, 3, 0, vmat("polished_basalt[axis=y]"))
    p.put(0, 4, 0, k.light("朱"))


def podium(p, width=3):
    k = p.k
    p.fill(-width, 0, -2, width, 0, 1, k.floor)
    for u in range(-width, width + 1):
        p.put(u, 0, 2, stair("spruce", p.q + 2))
        if abs(u) == width:
            p.pillar(u, -2, 1, 5, 1)
            p.light(u, 4, -1, "朱", 1)
        else:
            p.put(u, 5, -2, k.beamx(p.q, True))
            for j in range(1, 5):
                if abs(u) > 1:
                    p.put(u, j, -2, k.grille(p.q, "冰"))
                else:
                    p.put(u, j, -2, k.paint)
    p.join(0, 1, 0, "dressed", "pedestal")
    p.put(
        0,
        2,
        0,
        k.unit(
            "sellpot",
            "拍品 · 铜炉",
            [
                (k.gilt, 3, 0, 3, 5, 3, 13),
                (k.gilt, 11, 0, 3, 13, 3, 13),
                (k.accent, 2, 3, 2, 14, 10, 14),
                (k.gilt, 1, 8, 1, 15, 10, 15),
                (k.accent, 4, 10, 4, 12, 12, 12),
                (k.gilt, 6, 12, 6, 10, 15, 10),
                (k.gilt, 0, 5, 4, 2, 12, 12),
                (k.gilt, 14, 5, 4, 16, 12, 12),
            ],
            p.q,
        ),
    )
    plaque(p.local(0, 4, -1), "鉴宝台")
    for u in (-width + 1, width - 1):
        p.join(u, 1, -1, "dressed", "pedestal")
        p.join(u, 2, -1, "dressed", "lantern")


def auction_interior(p):
    # 主门留出通道，两侧沿原来的看席坐标布置高台。展台、竞价柜台分开。
    k = p.k
    for z in (5, -8):
        seat_deck(p.local(-3, 0, z), 3, 2)
    seat_deck(p.local(6, 0, 5), 2, 2)
    seat_deck(p.local(6, 0, -3), 2, 2)
    podium(p.local(1, 0, -5), 3)
    for z in range(-1, 10):
        for u in (1, 2, 3):
            p.put(u, -1, z, k.paint if u == 2 else k.plank)


def hall_one(p):
    k = p.k
    court_floor(p, -47, -53, 10, 2)
    walk(p, 43, 3)
    walk(p.local(1, 0, -28, 1), 39, 3)
    walk(p.local(0, 0, -2, 1), 22, 2)
    walk(p.local(-18, 0, 1), 10, 2)
    # 顺着前檐向左到书阁，过月池再转向正堂。迎街一侧收在同一条青石台基上。
    grey_rail(p.local(-47, 0, 2), 58, (47,))
    perimeter(p.local(-47, 0, -53), 58)
    perimeter(p.local(-47, 0, 1, 1), 54, 3, True)
    for v in [-50, -44, -38, -32, -26, -20, -14, -8, -2]:
        for j in range(6):
            if v + j <= 1:
                p.put(10, 0, v + j, k.st)
                p.put(10, 1, v + j, k.wall)
                p.put(10, 2, v + j, k.grille((p.q + 1) % 4, "冰", False) if 1 < j < 5 else k.wall)
                p.put(10, 3, v + j, k.drip((p.q + 1) % 4), 2)
    gatehouse(p, 7, 7, 7, "天衡殿")
    bookshop(p.local(-18, 0, -9), 6)
    # 左端低廊与藏品展壁。保留通向内院的穿堂。
    arcade(p.local(-36, 0, -4), 9, 4, True, True, (0,), 2)
    front_arcade(p)
    for u in [-44, -32, -23, -14, -9, 8]:
        stone_lamp(p.local(u, 0, 1))
    arcade(p.local(7, 0, -31, 3), 18, 4, True, False, (0,), 1)
    arcade(p.local(-27, 0, -49), 15, 4, False, True, (-8, 0, 8), 1)
    # 厅前有四格以上的完整步道；露天铜衡在池中另设基座。
    if k.r == "lingyue":
        framed_pond(p.local(-10, 0, -37, 1), 6, 4, True)
        framed_pond(p.local(-5, 0, -19, 1), 4, 3)
        garden(p.local(-11, 0, -19), 2, 3)
        lane_gate(p.local(-15, 0, -28, 1), "听泉廊", 3, 4)
    elif k.r == "beiyuan":
        framed_pond(p.local(-8, 0, -21, 1), 5, 4, True)
        for u in range(-11, -4):
            for v in range(-25, -16):
                if p.get(u, -1, v) == WATER:
                    p.put(u, -1, v, "minecraft:ice")
        arcade(p.local(-6, 0, -32), 9, 4, True, False, (0,), 1)
        garden(p.local(-7, 0, -42), 5, 5)
    else:
        framed_pond(p.local(-8, 0, -20, 1), 5, 4, True)
        garden(p.local(-7, 0, -39), 5, 6)
        garden(p.local(-16, 0, -41), 2, 4)
        for v in (-46, -40):
            stone_lamp(p.local(-1, 0, v))
    garden(p.local(-35, 0, -12), 5, 2)
    garden(p.local(-28, 0, -11), 2, 3)
    for i in [-40, -30, -15, -11, -5]:
        if i not in (-15, -11) and i < -10:
            p.put(i, 0, -9, k.pot())
    assembly(p.local(-32, 0, -29, 1))
    rostrum(p.local(-40, 0, -22, 1))
    auction_interior(p.local(-32, 0, -29, 1))
    for v in [-16, -24, -32, -40, -47]:
        stone_lamp(p.local(4, 0, v))
    for i in (-23, -13):
        p.put(i, 0, -4, k.pot())
    # 不扩大院址，门外保留原路落脚；旧入口升差处补齐两侧踏步与垂带。
    if k.r == "donghuang":
        for u in range(-5, 6):
            for v in range(3, 8):
                y = -min(4, v - 2)
                if 3 < v < 7 or abs(u) == 5 and v == 3:
                    p.put(u, y, v, k.foot)
                if abs(u) == 5 and v < 7:
                    approach(p, u, y + 1, v, k.coping(p.q))
                    if v == 3:
                        stone_lamp(p.local(u, y + 2, v))
                elif v in (4, 5, 6):
                    approach(p, u, y + 1, v, k.step(p.q + 2))
                else:
                    approach(p, u, y, v, k.flag((u + v) % 3))
        for u in range(-47, 11):
            for v in (2, 3):
                if abs(u) <= 5:
                    continue
                for j in range(-2, -5, -1):
                    p.put(u, j, v, k.st if j == -3 else k.foot)
                p.put(u, -1, v, k.foot)
        # 桥头通书阁的侧阶与正门共用平台，留出穿过临街回廊的第二条短路。
        for u in range(-22, -13):
            # 四级侧阶在西坡坊巷的路缘内落地，不跨越巷道。
            for v in range(1, 5):
                base = -1 - v
                p.fill(u, base, v, u, 2, v, None)
                p.fill(u, -5, v, u, base, v, k.foot)
                if abs(u + 18) == 4:
                    approach(p, u, base + 1, v, k.coping(p.q))
                    if v == 1:
                        stone_lamp(p.local(u, base + 2, v))
                else:
                    approach(p, u, base + 1, v, k.step(p.q + 2))
        for u in (-11, -27, -44):
            garden(p.local(u, -3, 6), 2, 2)


def build_hall(w):
    from .banks import hall_three, hall_two

    r = w.r
    s = w.c["tianheng"]
    a, b, A, B = s["bounds"]
    y = s["entry"][1]
    g = s["scheme"]
    if r == "zhongzhou":
        # 重檐总殿只清除门前两进，后院在原有台基与瓦顶之间接木作。
        A = s["entry"][0] + 81
        b, B = s["entry"][2] - 60, s["entry"][2] + 61
    w.clear(a, b, A, B, y - 1)
    p = hall_frame(w)
    if g == "1B":
        hall_one(p)
    else:
        if g == "2B":
            hall_two(p)
        else:
            hall_three(p)
    if r != "donghuang":
        k = w.k
        # 保留院外房屋，只在门前接入本地街面。
        depth = {"beiyuan": 4, "lingyue": 9, "donghai": 8, "nanjiang": 9, "ximo": 8, "moyu": 7, "zhongzhou": 7}[r]
        drop = {"beiyuan": 0, "lingyue": 3, "donghai": 0, "nanjiang": 2, "ximo": 0, "moyu": 1, "zhongzhou": 2}[r]
        side = 7 if g == "3A" else (3 if r == "moyu" else 4)
        for v in range(2, depth + 1):
            dh = max(0, min(drop, v - 3))
            h = -1 - dh
            for u in range(-side - 1, side + 2):
                # 灵岳的门前路在平台上北折接原台阶，魔域的车道贴着东侧路缘。
                if r == "lingyue" and v >= 4 and u >= -1:
                    if u == -1 and v <= drop + 3:
                        p.fill(u, -4, v, u, h, v, k.foot)
                        approach(p, u, h + 1, v, k.coping(p.q))
                    continue
                if r == "moyu" and (v > 4 or v == 4 and u < 0):
                    continue
                p.fill(u, h, v, u, 5, v, None)
                for j in range(max(-6, h - 3), h):
                    p.put(u, j, v, k.st)
                if abs(u) > side or 3 < v <= drop + 3:
                    p.put(u, h, v, k.foot)
                if drop == 1 and v == 4:
                    # 魔域门前只降一级，垂带在横街前收头，给地火鼎路留出完整路幅。
                    approach(p, u, h + 1, v, k.step(None))
                elif abs(u) > side:
                    approach(p, u, h + 1, v, k.coping(p.q))
                    if v in (3, depth) and v != 4:
                        stone_lamp(p.local(u, h + 2, v))
                elif 3 < v <= drop + 3:
                    approach(p, u, h + 1, v, k.step(p.q + 2))
                else:
                    approach(p, u, h, v, k.flag((u + v) % 3))
        if g == "3A":
            for sign in [-1, 1]:
                for u in range(9, 16):
                    for v in range(3, 7):
                        p.fill(sign * u, -1, v, sign * u, 11, v, None)
                        p.put(sign * u, -2, v, k.st)
                garden(p.local(sign * 12, -1, 5), 3, 2)
    # 街面从门槛接到上平台。读回已砌好的地坪，不把门柱及两侧柜台计入路幅。
    for v in range(3):
        for u in range(-1, 2):
            x, h, z = p.at(u, -1, v)
            ground = w.get((x, h, z))
            if ground and not p.get(u, 0, v) and not p.get(u, 1, v):
                w.entrance.setdefault((x, z), (h, ground))
    for key in ("store", "auction"):
        x, y, z = s[key]["position"]
        if w.info((x, y, z)) != "交易柜台":
            raise ValueError((w.r, key, "柜身没有落在原址"))
        w.put(x, y, z, "yuanxian:linlang_counter")
    for xyz in [s["entry"], s["store"]["reader"], s["auction"]["reader"], *s["seats"]]:
        x, y, z = xyz
        if not w.get((x, y - 1, z)) or w.get((x, y, z)) or w.get((x, y + 1, z)):
            raise ValueError((w.r, "天衡殿站位受阻", xyz))
