"""东荒折街、石拱桥、临街民居和各州共用的店铺、摊棚。"""

from functools import cache

from province_capitals.regional.v2.common import CITY_INPUT, point, read_json

from .architecture import bench, divisions, facade, highwall, lip, roof
from .kit import DIRS, FLAG, STREET, qdir, slab, stair, vec
from .neighbourhood import house_life, trading_house
from .streetlife import (
    bamboo_blind,
    basket,
    cabinet,
    chimney,
    cloud_brace,
    fish_lamp,
    jars,
    lane_gate,
    lanterns,
    path_run,
    post_sign,
    split_banner,
    tray,
)


def awning(p, extent, h, shade, pillars=False):
    k = p.k
    for u in range(-extent, extent + 1):
        p.put(u, h, 1, k.blind(p.q, shade))
        if extent >= 3 and abs(u) == extent or extent <= 2 and abs(u) == extent - 1:
            p.put(u, h - 1, 1, k.blind(p.q, shade, True))
    if pillars:
        for u in [-extent, extent]:
            for y in range(h):
                p.put(u, y, 1, k.post(6))
            p.put(u, h, 1, k.beamx(p.q))
    else:
        for u in [-extent, extent]:
            p.put(u, h - 1, 1, k.support(p.q))


def shop(
    p,
    rx,
    depth,
    title,
    ware,
    *,
    two=False,
    canopy="",
    counter=1,
    offset=0,
    hip=1,
    front=2,
    hotel=False,
    high=4,
    sign=True,
    openend=False,
    stilt=False,
    overhang=1,
    decor=True,
    gable=False,
    roof_shift=0,
):
    k = p.k
    rz = depth // 2
    middle = p.local(0, 0, -rz)
    if stilt:
        p.fill(-rx, -1, -2 * rz, rx, -1, front, k.floor)
        for u in divisions(-rx, rx):
            for v in (-2 * rz, 0, front):
                p.fill(u, -5, v, u, -2, v, k.beam)
    else:
        p.level(-rx, -2 * rz, rx, front, k.st, k.foot)
        p.fill(-rx + 1, -1, -2 * rz + 1, rx - 1, -1, 0, k.floor)
    side = "open" if openend else "wall"
    highwall(middle, rx, rz, high, "open", "wall", side, span=4, trim="长")
    posts = divisions(-rx, rx, 5)
    for u in range(-rx + 1, rx):
        for y in range(high):
            p.put(u, y, 0, None)
        p.put(u, high, 0, k.beamx(p.q))
    for i, u in enumerate(posts):
        if abs(u - offset) <= 1 and abs(u) != rx:
            continue
        p.pillar(u, 0, 0, high)
    for u in (-rx, rx):
        for v in range(1, front + 1):
            p.put(u, high, v, k.beamx((p.q + 1) % 4))
        p.pillar(u, front, 0, high)
        p.put(u, high, front + 1, k.support(p.q), 2)
        if not openend:
            p.put(u, 0, front - 1, k.rail((p.q + 1) % 4))
    for x in range(-rx + 1, rx):
        p.put(x, high, front, k.beamx(p.q))
    cloud_brace(p.local(0, 0, front), [-rx, rx], high)
    if two:
        p.fill(-rx, high, -rz * 2, rx, high, front - 1, k.floor, 4)
        upper = middle.local(0, high + 1, 0)
        highwall(
            upper,
            rx,
            rz,
            3,
            "screen" if not hotel else "door",
            "wall",
            "wall",
            span=4,
            trim="回" if hotel else "长",
        )
        for x in range(-rx, rx + 1):
            p.put(x, high + 1, front - 1, k.rail(p.q, True))
            if x in posts:
                p.pillar(x, front - 1, high + 1, high + 4)
        for x in range(-rx, rx + 1):
            p.put(x, high + 4, front - 1, k.beamx(p.q))
        for u in (-rx, rx):
            p.put(u, high + 4, front, k.support(p.q), 2)
        for v in range(-2 * rz + 2, -2 * rz + min(high + 3, 2 * rz)):
            inc = v + 2 * rz - 2
            p.put(rx - 1, inc, v, stair("spruce", p.q))
            if inc >= high - 2 and inc < high:
                p.put(rx - 1, high, v, None)
        top = upper.local(0, 0, roof_shift)
        if gable:
            roof(top.local(0, 0, 0, 1), rz + front, rx + overhang, 4, hip)
        else:
            roof(top, rx + overhang, rz + front, 4, hip)
        lip(p.local(0, 0, front - 1), rx + 1, high, 2, posts=(-rx, rx))
        for u in posts:
            if abs(u) < rx:
                p.put(u, high + 4, front, k.support(p.q), 2)
        for u in range(-rx + 1, rx):
            if u not in posts:
                p.put(u, high + 3, front - 1, k.grille(p.q, "冰", False))
        for u in (-rx + 1, rx - 1):
            p.light(u, high + 3, front, "朱" if hotel else "白")
        if not hotel:
            cabinet(p.local(-1, high + 1, -2 * rz + 1), max(1, rx - 2), "书", 1)
            for u in (-rx + 2, rx - 2):
                p.put(u, high + 1, -2, k.goods(p.q, "案"))
                p.put(u, high + 2, -2, k.goods(p.q, "茶"))
        else:
            for u in (-rx + 2, 0, rx - 2):
                p.put(u, high + 1, -2 * rz + 2, slab("spruce"))
                p.put(u, high + 1, -2 * rz + 3, "minecraft:red_bed[part=foot,facing=north,occupied=false]")
    else:
        top = middle.local(0, 0, 1 if front > 1 else 0)
        if gable:
            roof(top.local(0, 0, 0, 1), rz + front, rx + overhang, high + 1, hip)
        else:
            roof(top, rx + overhang, rz + front, high + 1, hip)
        for u in range(-rx + 1, rx):
            p.put(u, high, front + 1, k.soffit(p.q), 2)
    if not hotel:
        stallw = 1 if rx < 5 else 2
        for x in range(offset - stallw, offset + stallw + 1):
            if abs(x) >= rx:
                continue
            p.put(x, 0, counter, k.counter(p.q))
            if x == offset or (x - offset) % 2 or x == offset - stallw:
                tray(p.local(x, 1, counter), ware, abs(x - offset))
            else:
                p.put(x, 1, counter, None)
        if decor:
            cabinet(p.local(-1, 0, -2 * rz + 1), max(1, min(rx - 1, 3)), ware, 3)
            if rz >= 3 and not openend:
                cabinet(p.local(rx - 1, 0, -rz, 3), min(2, rz - 2), ware, 3 if not two else 1)
            p.put(-rx + 1, 0, -2, "minecraft:barrel[facing=up,open=false]")
            if ware in ["面", "馒", "鱼", "鲜"]:
                p.put(-rx + 1, 0, -3, "minecraft:smoker[facing=" + DIRS[p.q] + ",lit=false]")
                p.put(-rx + 1, 1, -3, "minecraft:cauldron")
            elif ware in ["纸", "书"]:
                p.put(-rx + 1, 0, -3, "minecraft:bookshelf")
            elif ware == "铁":
                p.put(-rx + 1, 0, -3, "minecraft:anvil[facing=north]")
                p.put(-rx + 1, 0, -4, "minecraft:blast_furnace[facing=south,lit=true]")
            else:
                p.put(-rx + 1, 0, -3, "minecraft:barrel[facing=up,open=false]")
    if canopy:
        awning(p.local(0, 0, front), max(1, rx - 2), high - 1, canopy)
    if sign:
        p.sign(0, high, front + 1, title)
        if len(title) == 2:
            for u in (-2, 1):
                p.put(u, high, front + 1, k.fascia(p.q))
    if decor:
        for u in [-rx + 1, rx - 1]:
            p.light(u, high - 1, front, "朱" if two or k.r == "donghuang" else "白", 1 if high > 4 else 0)
            p.put(u, high, front, k.beamx(p.q))
        if rx > 3:
            p.put(rx - 1, 0, front, k.pot())
    if hotel:
        for u in (-rx + 2, rx - 2):
            for j in (-1, -4):
                p.put(u, 0, j, k.goods(p.q, "案"))
                p.put(u, 1, j, k.goods(p.q, "茶"))
                for v in (-1, 1):
                    p.put(u, 0, j + v, slab("spruce"))
        p.put(0, 0, -rz * 2 + 1, "minecraft:bookshelf")
        cabinet(p.local(-1, 0, -rz * 2 + 1), min(3, rx - 1), "茶", 3)
        for edge in (-rx + 1, rx - 1):
            p.put(edge, 0, 0, k.panel(p.q))
            for j in range(1, high - 1):
                p.put(edge, j, 0, k.grille(p.q, "长"))
        split_banner(p.local(-rx + 1, high - 2, front - 1), 2, "青")
        split_banner(p.local(rx - 2, high - 2, front - 1), 2, "青")
    if not hotel and rx >= 3:
        for side in (-1, 1):
            u = (rx - 1) * side
            p.put(u, 0, 0, k.panel(p.q))
            p.put(u, 1, 0, k.grille(p.q, "长"))
            p.put(u, 2, 0, k.grille(p.q, "长", False))
            if high > 3:
                p.put(u, 3, 0, k.fascia(p.q))
        for u in range(-rx + 2, rx - 1):
            p.put(u, high - 1, 0, k.grille(p.q, "冰" if two else "长", False))
        if counter == 1 and rx >= 3:
            for u in (-rx + 1, rx - 1):
                p.put(u, 0, 1, k.panel(p.q))
                if abs(u - offset) > 1:
                    p.put(u, 1, 1, k.pot() if u > 0 else k.goods(p.q, "陶"))


def booth(p, label, ware, shade="朱", w=2, height=3):
    k = p.k
    for u in range(-w, w + 1):
        for v in (-1, 0, 1):
            if v:
                p.put(u, height, v, k.blind((p.q + (2 if v < 0 else 0)) % 4, shade), 2)
            else:
                p.put(
                    u,
                    height,
                    v,
                    k.unit(
                        "tent" + shade,
                        shade + "色布脊",
                        [
                            (k.mat("cloth" + shade), 0, 8, 0, 16, 11, 16),
                            (k.mat("cloth" + shade), 0, 11, 4, 16, 13, 12),
                            (k.frame + "x", 0, 5, 5, 16, 8, 11),
                        ],
                        p.q,
                    ),
                    2,
                )
        if u in (-w, w):
            p.fill(u, 0, 0, u, height - 1, 0, k.post(4))
            p.put(
                u,
                height,
                0,
                k.unit(
                    "tentend" + shade,
                    "篷架端头",
                    [
                        (k.frame, 6, 0, 6, 10, 14, 10),
                        (k.frame + "x", 0, 5, 5, 16, 9, 11),
                        (k.mat("cloth" + shade), 0, 9, 0, 16, 11, 16),
                    ],
                    p.q,
                ),
                2,
            )
        else:
            p.put(u, 0, 0, k.counter(p.q))
            tray(p.local(u, 1, 0), ware, abs(u))
        if w > 1 and abs(u) == w:
            p.put(u, height - 1, 1, k.blind(p.q, shade, True))
    p.sign(0, height, 1, label, "linen")
    if w > 1:
        p.light(-w, height - 1, 0, "白")


@cache
def house_geometry():
    return read_json(CITY_INPUT / "donghuang.json")["construction"]


def entrance_lamps(w, building, facing, floor):
    k = w.k
    e = w.frame(*building["entrance"], facing)
    # 门牌坐标在宅地边缘。曲尺院的门和门灯应退到院内第一道墙。
    for _ in range(building["size"][1]):
        if (e.x, e.z) in floor:
            break
        e = e.local(0, 0, -1)
    else:
        raise ValueError(("住宅入口未对准墙线", building["id"]))
    for u in (-2, 2):
        if e.get(u, 2, 1):
            continue
        e.put(u, 3, 1, k.bracket(facing))
        e.light(u, 2, 1, "白")


def house_floors(building):
    """按原翼体的朝向合并每层平面，共墙和内院都以实际房间为准。"""
    floors = [set() for _ in range(building["stories"])]
    for room in building["volumes"]:
        a, b, A, B = room["bounds_cells"]
        for u in range(a, A + 1):
            for v in range(b, B + 1):
                x, _, z = point(building, u, 0, v)
                for level in range(room["stories"]):
                    floors[level].add((x, z))
    return floors


def house_walls(w, floor, base, upper):
    top = base + house_geometry()["wall_height"]
    for x, z in floor:
        for q in range(4):
            dx, dz = vec(0, 1, q)
            if (x + dx, z + dz) not in floor:
                break
        else:
            continue
        for y in range(base, top - 1):
            if "glass_pane" in w.get((x, y, z), ""):
                w.put(x, y, z, w.k.grille(q, "方"))
        # 敞廊的叠梁底下留空，封闭墙头改用整根实梁。
        w.put(x, top - 1, z, w.k.plank)
        if (x, z) in upper:
            continue
        # 退进的山墙可能比外檐多一层。先补齐整格墙，再接瓦下不足一格的缝。
        y = top
        if not w.get((x, y, z)):
            w.put(x, y, z, w.k.wall)
            y += 1
        state = w.get((x, y, z))
        if not state:
            raise ValueError(("墙头缺少屋盖", x, y, z))
        if state.startswith("@"):
            w.put(x, y, z, w.k.seated(state), 2)


def two_storey_roofs(p, building, upper, rx):
    """先铺低屋面，再还原二楼平面内的原楼板、楼梯净空、床位和墙体。"""
    w = p.w
    eave = house_geometry()["wall_height"]
    upper_eave = eave + house_geometry()["storey_height"]
    staggered = building["id"] == "house_003"
    if staggered:
        p.fill(-2, eave, -4, 5, eave, 4, p.k.floor, 4)
        roof(p.local(2, 0, 0, 1), 5, 5, eave, hip=2)
    else:
        back = 1 if building["facing"] == "north" else -1
        low = p.local(0, 0, -3 * back)
        roof(low.local(0, 0, 0, 1), 3, rx, eave, hip=1)

    for x, z in upper:
        for y in range(p.y + eave - 1, p.y + upper_eave):
            w.put(x, y, z, w.lookup((x, y, z)))
    if staggered:
        roof(p.local(-3, 0, 2), 4, 4, upper_eave, hip=2)
    else:
        roof(p.local(0, 0, 3 * back), rx + 1, 3, upper_eave, hip=2)


def residential(w, id):
    c = next(b for b in w.c["buildings"] if b["id"] == id)
    a, y, b = c["bounds"]["min"]
    A, Y, B = c["bounds"]["max"]
    cx, cz = (a + A) // 2, (b + B) // 2
    p = w.frame(cx, y + 1, cz, 0)
    k = p.k
    rx, rz = (A - a) // 2, (B - b) // 2
    facing = qdir(c["facing"])
    # 门、床、楼板和日常活动点保留在原屋；仅处理外墙、临街廊、屋面。
    floors = house_floors(c)
    eave = house_geometry()["wall_height"]
    w.clear(a, b, A + 1, B + 1, p.y + eave, Y + 2)
    if len(floors) == 2:
        two_storey_roofs(p, c, floors[1], rx)
    elif c["family"] == "l_court":
        # 两翼各六格进深，院内挑出两格，外侧一格；正脊在内角上方转弯。
        corner = p.local(0, 0, 0, facing + 2)
        roof(corner.local(0, 0, 3), rx, 4, eave, hip=2, join=1)
        roof(corner.local(3, 0, 0, 1), rz, 4, eave, hip=2, join=-1)
    else:
        roofp = p.local(0, 0, 0, 1) if rz > rx else p
        roof(roofp, max(rx, rz), min(rx, rz), eave, hip=2 if max(rx, rz) >= 6 else 1)
    if id == "house_014":
        # 北侧正对三驿主街。偏右设晒台，西山墙退成檐下坐凳。
        back = p.local(0, 0, -rz + 1, 2)
        facade(back, rx - 1, 3, "wall", span=5, trim="方")
        for u in (-7, -2, 3, 7):
            back.pillar(u, 1, 0, 3)
            back.put(u, 3, 2, k.support(2), 2)
        for u in range(-7, 8):
            back.put(u, -1, 1, k.st)
            back.put(u, 3, 1, k.beamx(2))
        lip(back, 8, 4, 2)
        for u in (-6, -5, -4, 4, 5):
            back.put(u, 0, 1, slab("spruce"))
        for u in (-6, 6):
            back.put(u, 3, 1, k.beamx(2))
        back.put(0, 0, 1, slab("spruce"))
        west = p.local(-rx + 1, 0, 0, 3)
        facade(west, rz - 1, 3, "wall", trim="长")
        bench(west.local(0, 0, 1), 1)
        # 独立的小坡顶从主屋挑到西山墙，窗下留长凳。
        roof(back.local(4, 0, 0), 4, 2, 4, hip=1)
    elif id == "house_002":
        e = p.local(0, 0, -rz + 1, 2)
        lip(e, rx, 3, 2, posts=(-3, 3))
        for u in [-3, 3]:
            e.pillar(u, 1, 0, 2)
        e.light(-2, 2, 1, "白")
        e.put(2, 0, 1, k.pot())
    elif id == "house_012":
        e = p.local(0, 0, rz - 1)
        facade(e, rx - 1, 3, "living", span=3, trim="方")
        facade(e.local(0, 5, 0), rx - 1, 3, "screen", span=3, trim="长")
        for u in (-3, 0, 3):
            e.pillar(u, 1, 0, 3)
        for u in range(-3, 4):
            e.put(u, -1, 1, k.st)
            e.put(u, 4, 1, k.floor, 4)
            e.put(u, 5, 1, k.rail(0))
        for u in (-3, 3):
            e.pillar(u, 1, 5, 8)
        for u in (-2, 2):
            e.put(u, 3, 1, k.beamx(0))
        lip(e.local(0, 0, 1), 4, 4, 2)
        for u in (-2, 2):
            e.put(u, 0, 1, slab("spruce"))
    for level, floor in enumerate(floors):
        upper = floors[level + 1] if level + 1 < len(floors) else ()
        house_walls(w, floor, p.y + house_geometry()["storey_height"] * level, upper)
    entrance_lamps(w, c, facing, floors[0])


def kiosk(p, title):
    k = p.k
    p.level(-4, -8, 4, 0, k.st)
    p.fill(-3, -1, -7, 3, -1, -1, k.floor)
    for u in (-4, 0, 4):
        for v in (-8, 0):
            if v == 0 and not u:
                continue
            p.pillar(u, v, 0, 4)
    for v in [-8, 0]:
        for u in range(-4, 5):
            if u not in (-4, 4):
                p.put(u, 4, v, k.beamx(p.q))
    for u in (-4, 4):
        for v in range(-8, 1):
            if not v % 4:
                p.pillar(u, v, 0, 4)
            if v % 4:
                p.put(u, 0, v, k.rail((p.q + 1) % 4))
            if v < -4 and v % 4:
                for y in (1, 2, 3):
                    p.put(u, y, v, k.grille((p.q + 1) % 4, "长", False))
    facade(p.local(0, 0, -8, 2), 4, 4, "wall")
    roof(p.local(0, 0, -4), 5, 5, 5, hip=4, grand=1)
    for u in (-3, 3):
        p.light(u, 3, 0, "朱")
    p.sign(0, 4, 1, title)
    for u in (-1, 0, 1):
        p.put(u, 0, -3, k.counter(p.q))
        p.put(u, 1, -3, k.goods(p.q, "书"))
    bench(p.local(3, 0, -4, 3), 1)
    p.put(-3, 0, -2, k.pot())


def east_fronts(w):
    k = w.k
    shop(w.frame(81, 16, 277, 1), 3, 7, "纸墨", "纸", two=False, high=4, canopy="青")
    shop(w.frame(99, 16, 275, 3), 4, 7, "桥头杂货", "豆", two=True, hip=2)
    shop(w.frame(80, 16, 268, 1), 4, 7, "竹纸行", "纸", two=True, hip=2)
    shop(w.frame(99, 16, 266, 3), 3, 7, "醋坊", "茶", two=False, hip=1)
    # 石拱桥由半砖、整石、反向台阶和望柱逐格搭出。
    for z in range(283, 296):
        r = abs(z - 289)
        top = 15 if r > 4 else 16
        for x in range(89, 96):
            w.put(x, top, z, k.st)
            if r == 5:
                w.put(x, 16, z, slab("stone_brick"))
            if r <= 4 and r >= 3:
                w.put(x, 15, z, slab("stone_brick", "top"))
            if r == 5:
                w.put(x, 14, z, k.foot)
            if r == 6:
                for y in (13, 14):
                    w.put(x, y, z, k.foot)
            if x in (89, 95):
                if r in (0, 5, 6):
                    w.put(x, top + 1, z, k.foot)
                else:
                    w.put(
                        x,
                        top + 1,
                        z,
                        "minecraft:stone_brick_wall[east=none,north=low,south=low,up=false,waterlogged=false,west=none]",
                    )
                if r == 5:
                    w.put(x, top + 2, z, k.light("白", False))
                if r == 0:
                    w.put(x, top + 2, z, slab("andesite"))


def east_market(w):
    k = w.k
    east_fronts(w)

    # 两排不同进深的临街店。原有五个交易锚点和柜前站位不变。
    def plot(x, z, q=1):
        return w.frame(x, 16, z, q)

    path_run(plot(91, 320, 0), 4, -24, 23)
    for x in (*range(84, 87), *range(96, 100)):
        for z in range(295, 343):
            if w.get((x, 15, z)) in [STREET, FLAG, "minecraft:gravel", "minecraft:dirt_path"]:
                w.put(x, 15, z, k.flag((x * 45 + z) % 3, True))
    shop(plot(84, 302), 4, 7, "驿粮", "粮", high=5, gable=True, hip=2)
    for x, z in ((86, 299), (86, 304), (85, 305)):
        basket(plot(x, z), "稻谷")
    for off in [-3, 2]:
        bamboo_blind(plot(85, 302 - off).local(0, 3, 0), 2)
    shop(plot(82, 311), 3, 7, "灯彩", "灯", offset=-1, canopy="青", hip=1)
    for i in (-2, -1, 0, 1, 2):
        plot(83, 311).light(i, 3, 0, "朱" if i % 2 == 0 else "白", int(i % 2 == 0))
    shop(plot(82, 320), 4, 9, "茶寮", "茶", two=True, offset=1, hip=2, high=5)
    tea = plot(82, 320)
    bamboo_blind(tea.local(-3, 3, 1), 2)
    bamboo_blind(tea.local(2, 3, 1), 2)
    for u in (-3, 3):
        tea.put(u, 6, 1, k.pot())
    tea.sign(2, 5, 3, "茶寮")
    tea.put(-1, 5, 3, k.drip(1), 2)
    tea.put(0, 5, 3, k.drip(1), 2)
    tea.put(-2, 5, 3, k.drip(1), 2)
    fish = plot(86, 321)
    booth(fish, "糖", "糖", "朱", 1)
    fish_lamp(fish.local(0, 4, 0))
    shop(plot(83, 329), 3, 7, "汤面", "面", offset=1, canopy="黛", gable=True)
    noodle = plot(83, 329)
    chimney(noodle.local(-2, 0, -3), 9)
    for u in (-2, -1):
        noodle.put(u, 0, -2, "minecraft:smoker[facing=east,lit=true]")
        noodle.put(u, 1, -2, k.goods(1, "面"))
    split_banner(noodle.local(-1, 2, 1), 2, "赭")
    shop(plot(81, 338), 3, 7, "竹篾行", "竹", hip=2, high=4, sign=False)
    bamboo_blind(plot(83, 338).local(-3, 3, 0), 3)
    post_sign(plot(82, 340), "竹篾", "linen", 4, 1)
    for x, z in [(84, 335), (84, 338), (83, 341)]:
        basket(plot(x, z), "竹器")
    booth(plot(85, 337), "竹器", "竹", "茶", 2)
    shop(plot(97, 319, 3), 4, 9, "长谷客舍", "茶", hotel=True, two=True, hip=2, high=5, gable=True)
    shop(plot(97, 329, 3), 4, 7, "绫罗庄", "布", high=4, canopy="朱", hip=2)
    for u, i in zip([-3, -2, 2, 3], ["黛", "绿", "黄", "赭"]):
        for h in [2, 3]:
            plot(97, 329, 3).put(
                u, h, 1, k.one("bolt" + i, "垂挂绫罗", k.mat("trim" + i), (1, 0, 6, 15, 16, 10), 3)
            )
    shop(plot(102, 337, 3), 3, 5, "陶记", "陶", hip=1, gable=True)
    chimney(plot(105, 338, 3), 8)
    for x in range(95, 103):
        for z in range(335, 343):
            if not w.get((x, 16, z)):
                w.put(x, 15, z, k.flag((x + z) % 3, True))
    for z, j in [(335, "酱瓮"), (336, "青瓷"), (340, "白瓷")]:
        jars(plot(99, z, 3), j)
    for x, z in [(94, 319), (94, 323), (87, 330), (87, 334)]:
        for dz in (-1, 1):
            w.put(x, 16, z + dz, slab("spruce"))
        w.put(x, 16, z, k.goods(3, "案"))
        w.put(x, 17, z, k.goods(3, "茶" if x == 94 else "面"))
    lane_gate(plot(91, 298, 0), "三驿折街", 5, 5)
    for u in [310, 334]:
        p = plot(91, u, 0)
        lanterns(p, 5, 6 if u != 334 else 5)
    for x, z, shade in [(95, 322, "朱"), (95, 317, "白"), (85, 325, "白"), (85, 331, "朱"), (100, 338, "白")]:
        p = w.frame(x, 16, z, 1 if x <= 90 else 3)
        jars(p, "酱瓮" if shade == "白" else "青瓷")
    for z, wording in [(315, "长谷客舍"), (325, "绸缎"), (335, "青瓷")]:
        p = plot(102 if z == 335 else 97, z, 3)
        post_sign(p, wording, "red" if z == 315 else "linen", 7 if z == 315 else 5, 3 if z == 315 else 2, 3)
    for x, z in ((86, 308), (87, 324), (95, 333), (96, 342), (95, 314)):
        w.put(x, 16, z, k.pot())
    for name in [
        "house_014",
        "house_002",
        "house_003",
        "house_008",
        "house_001",
        "house_004",
        "house_010",
        "house_031",
        "house_030",
    ]:
        residential(w, name)
    trading_house(w)
    house_life(w, "house_014")
    for x, z in [(103, 344), (83, 342)]:
        w.put(x, int(w.ground[z, x]) + 1, z, k.pot())
    # 竹行边的半墙隔开后巷和住宅，墙脊用同色盖瓦。
    for z in range(324, 345):
        if 329 <= z <= 331:
            continue
        y = int(w.ground[z, 72]) + 1
        p = w.frame(72, y, z, 1)
        p.put(0, 0, 0, k.st)
        p.put(0, 1, 0, k.wall if z % 4 else k.beam)
        p.put(0, 2, 0, k.drip(p.q), 2)
    for x in range(74, 83):
        for z in (343, 344):
            p = w.frame(x, int(w.ground[z, x]) + 1, z)
            p.put(0, -1, 0, k.flag((x + z) % 3, True))
    for x, z in [(86, 312), (86, 313), (95, 302), (95, 303), (96, 306)]:
        if not w.get((x, 16, z)):
            basket(w.frame(x, 16, z), "山果" if x == 86 else "稻谷")
    for name in ("house_012", "house_009", "house_015"):
        residential(w, name)
    house_life(w, "house_012")
    w.clear(97, 417, 108, 428, 14, 25)
    kiosk(w.frame(106, 14, 422, 1), "问程亭")
    # 市厅的工作桶和问程亭的讲台仍由原岗位控制。
    for place in w.c["life"]["places"]:
        if place["id"] in ("market_work", "guide_work"):
            pos = tuple(place["block_pos"])
            w.put(*pos, w.lookup(pos))
