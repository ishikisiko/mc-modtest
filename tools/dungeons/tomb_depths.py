"""镇棺殿下三层墓道。主路和尸王殿常开，各支路从靠近主路的一间向里开凿。"""

from copy import deepcopy
from functools import partial

from . import components, tomb
from .craft import casket, lamp, shelf, stone_lamp
from .geometry import World
from .tomb_layouts import lifted, move_chest, move_room, moved, paste, stair_treads


def dress(g, x, y, z, kind):
    """家具靠两侧，保留中央十字通行和守卫净空。"""
    for side in (-1, 1):
        for end in (-1, 1):
            u, v = x + side * 6, z + end * 7
            tomb.column(g, u, y, v, 9, 1.15, kind in (1, 4))
            lamp(g, u, y + 5, v - end, 0.96, kind % 2 == 0, 3)
        u = x + side * 5
        if kind == 0:
            for v in (z - 4, z + 4):
                g.box("tomb", u, y + 3, v, 2.5, 1.1, 4)
                g.box("patina", u, y + 4.1, v, 2.8, 0.35, 4.2)
                for end in (-1, 1):
                    g.box("iron", u, y + 4.45, v + end * 1.5, 0.22, 4.55, 0.22)
        elif kind == 1:
            for v in (z - 7, z + 7):
                shelf(g, x + side * 3, y, v, 4, h=5)
        elif kind == 2:
            for v in (z - 4, z + 4):
                g.oct("granite", u, y, v, 2)
                tomb.censer(g, u, y + 1, v, 1.15, True)
        elif kind == 3:
            g.floor("pond", u - 1, y, z - 8, u + 1, z + 8)
            g.floor("flag", u - 1, y, z - 2, u + 1, z + 2)
            for v in (z - 5, z + 5):
                g.set("dark", u, y - 1, v)
                stone_lamp(g, u, y, v, True)
        elif kind == 4:
            for v in (z - 5, z + 5):
                g.box("tomb", u, y, v, 4.5, 1, 2.6)
                for dx in (-1, 1):
                    casket(g, u + dx, y + 1, v, 1.2)
        else:
            for v in (z - 5, z + 5):
                tomb.guardian(g, u, y, v, 0.8)


def hall(g, y, z, number, layout):
    """两侧柱列之间是主路。每层一侧留给下行阶，另一侧通到支室。"""
    tomb.chamber(g, 0, y, z, 24, 10, 9)
    edge = {"well": "jade2", "rift": "bronze", "tide": "jade", "spire": "wine"}[layout]
    for side in (-1, 1):
        g.floor(edge, side * 4, y, z - 10, side * 4, z + 10)
        for x in (8, 17):
            for end in (-1, 1):
                u, v = side * x, z + end * 6
                tomb.column(g, u, y, v, 9, 1.8, number % 2 == 1)
                lamp(g, u, y + 5.5, v - end * 1.5, 1.12, number % 2 == 0, 2.5)
                if number == 1:
                    g.box("tomb", u - side * 2, y, v, 2.8, 1.6, 4.5)
                    g.box("bronze", u - side * 2, y + 1.6, v, 3, 0.42, 4.8)
                elif number == 2:
                    g.floor("pond", u - 2, y, v - 2, u + 2, v + 2)
                    g.oct("dark", u, y - 1, v, 1)
                elif number == 3:
                    shelf(g, u, y, z + end * 9, 7, h=5)
                else:
                    tomb.guardian(g, u + side * 2, y, v, 0.94)


def throne(g, y, altar, layout):
    tomb.chamber(g, 0, y, 22, 24, 20, 11)
    for r, material in ((12, "dark"), (11, "jade2"), (10, "flag"), (6, "bronze"), (5, "tomb"), (2, "jade")):
        g.oct(material, 0, y - 1, 22, r)
    for side in (-1, 1):
        for z in (8, 18, 28, 38):
            tomb.column(g, side * 14, y, z, 11, 2.4)
            lamp(g, side * 12, y + 6, z, 1.5, True, 4)
            tomb.guardian(g, side * 20, y, z, 1.1)
        for z in (9, 36):
            tomb.censer(g, side * 8, y, z, 1.3, True)
        if layout == "tide":
            for z in (11, 23, 33):
                g.floor("pond", side * 12, y, z - 2, side * 18, z + 2)
        elif layout == "rift":
            for z in (13, 23, 33):
                g.box("tomb", side * 18, y + 4, z, 2.6, 1.28, 4.8)
                for end in (-1, 1):
                    g.box("iron", side * 18, y + 5, z + end * 2, 0.27, 6, 0.27)
        elif layout == "spire":
            for z in (12, 22, 32):
                shelf(g, side * 23, y, z, 7, side=True, h=6)
        g.box("iron", altar + side * 2, y + 3.5, 38, 0.35, 7.5, 0.35)
    g.fill("granite", altar - 5, y, 36, altar + 5, y, 40)
    g.fill("tomb", altar - 3, y + 1, 37, altar + 3, y + 2, 39)
    g.fill("patina", altar - 3, y + 3, 37, altar + 3, y + 3, 39)
    for x in (-2, 2):
        g.set("blue", altar + x, y + 2, 37)
    g.chest(2, altar + 6, y, 38, "镇陵尸王匣")


def branch(g, y, sx, sz, layer, spec, rooms, wings, point):
    """支路沿外墙折回。封闭范围含本室入口，不能覆盖相邻房间或主路。"""
    plan = [
        (39, 12, 11, 10, (25, 1, 51, 23), (24, 12, 29, 12)),
        (39, 36, 11, 10, (28, 23, 51, 47), (39, 22, 39, 27)),
        (18, 36, 8, 10, (9, 24, 27, 47), (26, 36, 29, 36)),
    ]
    if layer == 2:
        plan = plan[:2]
    parent = ""
    for slot, (x, z, rx, rz, cut, door) in enumerate(plan):
        x, z = sx * x, sz * z
        tomb.chamber(g, x, y, z, rx, rz, 9)
        kind = (layer * 2 + (sx < 0) + 3 * (sz < 0) + slot) % len(spec["wings"])
        dress(g, x, y, z, kind)
        wing = ("西" if sx < 0 else "东") + ("北" if sz < 0 else "南")
        key = f"crypt_{layer}_{int(sx > 0)}{int(sz > 0)}_{slot}"
        room = deepcopy(spec["wings"][kind])
        room.update(id=key, name="上中下"[layer] + "层" + wing + room["name"], band=min(2, layer + 1),
                    bounds=[x - rx, y, z - rz, x + rx, y + 8, z + rz])
        move_room(room, point)
        rooms.append(room)
        a, b, c, d = cut
        lo, hi = point((a * sx, y - 1, b * sz)), point((c * sx, y + 9, d * sz))
        wings.append(dict(room=key, parent=parent, seal=list(map(min, lo, hi)) + list(map(max, lo, hi))))
        parent = key
    # 所有外墙落成后再打通门洞。
    for *_, (a, b, c, d) in plan:
        tomb.link(g, sx * a, sz * b, sx * c, sz * d, y, 2, 5)


def stairs(g, point, top, parts):
    """五格宽的连续石阶与横向回廊。照井环陵的前殿较高，多走两折。"""
    cells = {}

    def step(x, y, z, edge=False):
        x, y, z = point((x, y, z))
        g.fill(None, x, y, z, x, y + 4, z)
        g.set("brass" if edge else "flag", x, y - 1, z)
        for dy in range(-1, 5):
            parts.pop((x, y + dy, z), None)
        cells[x, y, z] = 2 if edge else 0

    def passage(x0, z0, x1, z1, y):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                step(x, y, z)

    def flight(x, y, z, drop, direction):
        for i in range(drop + 1):
            for dx in range(-2, 3):
                step(x + dx, y - i, z + direction * i, abs(dx) == 2)
            if 2 <= i <= drop - 2 and i % 4 == 2:
                for dx in (-3, 3):
                    u, h, v = point((x + dx, y - i, z + direction * i))
                    g.set("lamp", u, h + 2, v)
                    g.set("bronze", u, h + 1, v)

    if top > 44:
        if top != 68:
            raise ValueError(("前殿与墓道标高不符", top))
        flight(0, top, -31, 12, 1)
        passage(-14, -19, 2, -15, 56)
        flight(-12, 56, -19, 12, -1)
        passage(-14, -35, 2, -31, 44)
    flight(0, 44, -31, 14, 1)
    for y, direction in ((30, 1), (17, -1)):
        flight(0, y, direction * 22, 13, direction)
        for z in range(21, 40):
            for x in range(-2 if z >= 35 else 4, 9):
                step(direction * x, y - 13, direction * z)
    parts.update(stair_treads(cells, "well"))


def extend(scene, form, parts, spec, turn):
    drop = spec["drop"]
    original = len(form["rooms"])
    g = lifted(scene, drop)
    up = partial(moved, target=(0, drop, 0))
    parts = {tuple(up(key)): value for key, value in parts.items()}
    for room in form["rooms"]:
        move_room(room, up)
    for key, points in form["signals"].items():
        form["signals"][key] = [up(p) for p in points]
    former = next(r for r in form["rooms"] if r["id"] == "boss")
    boss = deepcopy(former)
    former.update(id="antechamber", **spec["antechamber"])
    former.pop("activation")
    former.pop("relic")
    former["altar"] = moved((6, former["bounds"][1], -25), turn)
    g.treasure[15]["name"] = "前殿守灯匣"

    # 新地层共用一张施工底图。未选中的支室保留实岩，不能留下空室和印石。
    vault = World(g.key, g.title, (51, 51, 51, drop), 45)
    vault.fill("shale", -51, 0, -51, 51, drop - 1, 51)
    point = partial(moved, turn=turn)
    wings = []
    altar = -4 if form["layout"] == "tide" else 0
    for layer, y in enumerate((30, 17, 4)):
        for sign in (-1, 1):
            if layer == 2 and sign == 1:
                throne(vault, y, altar, form["layout"])
                continue
            index = 2 * layer + int(sign == (-1 if layer == 1 else 1))
            z = 12 * sign
            hall(vault, y, z, index, form["layout"])
            room = deepcopy(spec["halls"][index])
            room.update(bounds=[-24, y, z - 10, 24, y + 8, z + 10], band=min(2, layer + 1))
            move_room(room, point)
            form["rooms"].append(room)
            for side in (-1, 1):
                branch(vault, y, side, sign, layer, spec, form["rooms"], wings, point)
        tomb.link(vault, 0, -2, 0, 2, y, 3, 6)

    boss.update(bounds=[-24, 4, 2, 24, 14, 42], relic=[altar - 3, 5, 37, altar + 3, 7, 39], altar=[altar, 4, 31])
    boss.pop("activation")
    move_room(boss, point)
    form["rooms"].append(boss)
    reward = vault.treasure[0]
    move_chest(reward, turn, point)
    g.treasure[16] = reward
    # 上层已经烘焙过装饰和树木，只为新层编译细构件。
    g.parts = []
    g.plantings = []
    paste(g, vault, [-51, 0, -51, 51, drop - 1, 51], turn, (0, 0, 0))
    parts.update(components.profiles(g))
    stairs(g, point, former["bounds"][1], parts)
    low, high = spec["added_percent"]
    minimum = original + (original * low + 99) // 100
    maximum = original + original * high // 100
    if not len(form["rooms"]) - len(wings) <= minimum <= maximum <= len(form["rooms"]):
        raise ValueError(("地宫房间数量超过可开凿范围", original, minimum, maximum))
    form["expansion"] = dict(original=original, minimum=minimum, maximum=maximum, wings=wings)
    return g, form, parts
