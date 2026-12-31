"""古陵共享祭殿与六间守灯房，各布局独立开凿通路、下层和主墓。"""

import json
from collections import deque
from copy import copy, deepcopy
from functools import partial
from itertools import pairwise

import numpy as np

from tools.lord_manors.geometry import canonical

from . import components, navigation, tomb, tomb_landmarks
from .geometry import LAND, MATERIAL, TIERS, World


def moved(pos, turn=0, start=(0, 0, 0), target=(0, 0, 0)):
    x, y, z = [v - a for v, a in zip(pos, start)]
    for _ in range(turn):
        x, z = -z, x
    return [x + target[0], y + target[1], z + target[2]]


def move_part(part, turn, point):
    if len(part) == 7:
        material, x, y, z, w, h, d = part
        if turn % 2:
            w, d = d, w
        return material, *point((x, y, z)), w, h, d
    return part[0], *point(part[1:4]), *point(part[4:7]), *part[7:]


def move_room(room, point):
    for field in ("bounds", "relic"):
        if field in room:
            a = point(room[field][:3])
            b = point(room[field][3:])
            room[field] = list(map(min, a, b)) + list(map(max, a, b))
    for field in ("loft", "altar"):
        if field in room:
            room[field] = point(room[field])


def move_chest(chest, turn, point):
    chest.update(pos=point(chest["pos"]), face=(chest["face"] + turn) % 4)


def lifted(source, depth):
    """向下多留一层。各版的入口相对地表高度和外沿接坡完全相同。"""
    other = copy(source)
    other.h += depth
    other.terrain = np.where(source.terrain, source.terrain + depth, 0).astype(np.uint8)
    other.cells = np.pad(source.cells, ((depth, 0), (0, 0), (0, 0)))
    x, z = -source.x0, -source.z0
    other.cells[:depth, z - 48 : z + 61, x - 54 : x + 55] = MATERIAL["shale"]
    offset = partial(moved, target=(0, depth, 0))
    other.parts = [move_part(part, 0, offset) for part in source.parts]
    other.plantings = [(x, y + depth, z, h, kind, lean) for x, y, z, h, kind, lean in source.plantings]
    other.tree_states = {(x, y + depth, z): s for (x, y, z), s in source.tree_states.items()}
    other.entry = tuple(offset(source.entry))
    other.treasure = deepcopy(source.treasure)
    for chest in other.treasure:
        move_chest(chest, 0, offset)
    return other


def base_layout(source, raw, spec):
    depth = spec["depth"]
    form = deepcopy(raw)
    up = partial(moved, target=(0, depth, 0))
    for room in form["rooms"]:
        move_room(room, up)
    for key, points in form["signals"].items():
        form["signals"][key] = [up(p) for p in points]
    form.update(layout=spec["base"]["id"], layout_name=spec["base"]["name"])
    g = lifted(source, depth)
    seal_water(g)
    return g, form


def surface(source, depth):
    """共用原有神道和祭殿；祭殿后的路径由各张布局自行开凿。"""
    g = World(
        source.key, source.title, (source.x1, -source.z0, source.z1, source.h), 45
    )
    tomb.landscape(g)
    with g.layer(tomb.SURFACE):
        tomb.avenue(g)
    tomb.first_hall(g)
    g.entry = source.entry
    g.treasure = source.treasure
    return lifted(g, depth)


def paste(g, source, bounds, turn, target, origin=(0, 0, 0)):
    """将整间屋子的方块、雕花和梁柱按门洞方向一同移动。"""
    x0, y0, z0, x1, y1, z1 = bounds
    point = partial(moved, turn=turn, start=origin, target=target)

    a, b = point(bounds[:3]), point(bounds[3:])
    x, y, z = map(min, a, b)
    if not (
        g.x0 <= x <= max(a[0], b[0]) <= g.x1
        and g.z0 <= z <= max(a[2], b[2]) <= g.z1
        and 0 <= y <= max(a[1], b[1]) < g.h
    ):
        raise ValueError(("古陵房间越界", bounds, target))
    block = source.cells[
        y0 : y1 + 1,
        z0 - source.z0 : z1 - source.z0 + 1,
        x0 - source.x0 : x1 - source.x0 + 1,
    ]
    block = np.rot90(block, -turn, axes=(1, 2))
    if turn % 2:
        # 原木轴向跟着房间旋转，保留地层等高位标记。
        original = block & 255
        block = block.copy()
        for old, new in (("bark_x", "bark_z"), ("bark_z", "bark_x")):
            selected = original == MATERIAL[old]
            block[selected] = (block[selected] & 0xff00) | MATERIAL[new]
    h, d, w = block.shape
    g.cells[y : y + h, z - g.z0 : z - g.z0 + d, x - g.x0 : x - g.x0 + w] = block
    for part in source.parts:
        px, py, pz = part[1:4]
        if (
            x0 - 0.5 <= px < x1 + 0.5
            and y0 <= py < y1 + 1
            and z0 - 0.5 <= pz < z1 + 0.5
        ):
            g.parts.append(move_part(part, turn, point))
    return point


def crypt(g, form, rooms, layout):
    turn = layout["crypt_turn"]
    vault = World(g.key, g.title, (46, 47, 2, 20), 45)
    vault.fill("shale", -46, 0, -47, 46, 18, 0)
    tomb.great_tomb(vault)
    tomb_landmarks.burial_floor(vault, layout["id"])
    point = paste(g, vault, [-46, 0, -47, 46, 18, 0], turn, (0, 0, 0))
    for key in ("boss", "west", "east"):
        move_room(rooms[key], point)
    for key in ("east", "west"):
        x, _, z = rooms[key]["bounds"][:3]
        side = ("南" if z > 0 else "北") if turn % 2 else ("东" if x > 0 else "西")
        rooms[key]["name"] = "地底" + side + "殉器室"
    for n in (9, 15, 16, 17):
        chest = g.treasure[n - 1]
        move_chest(chest, turn, point)
        if n in (9, 15):
            chest["name"] = rooms["east" if n == 9 else "west"]["name"] + (
                "密匣" if n == 15 else ""
            )
        else:
            x, _, z = chest["pos"]
            side = ("南" if z > 0 else "北") if turn % 2 else ("东" if x > 0 else "西")
            chest["name"] = "主墓祭台" + side + "匣"
    for key in ("west_lamp", "east_lamp"):
        form["signals"][key][2] = point(form["signals"][key][2])


def relocate(g, source, room, slot):
    u, v, t, right, _, back = room["bounds"]
    cx, cz = (u + right) // 2, (t + back) // 2
    x, y, z, turn = slot
    octagon = room["id"] in ("grave", "kiln")
    rx, rz = (11, 12) if turn % 2 and not octagon else (12, 11)
    tomb.chamber(g, x, y, z, rx, rz, 11, octagon)
    point = paste(
        g, source, [u, v - 1, t, right, v + 10, back], turn, (x, y, z), (cx, v, cz)
    )
    move_room(room, point)
    room["name"] = ("西侧" if x < 0 else "东侧") + room["name"].split("侧")[-1]
    for n in room["boxes"]:
        move_chest(g.treasure[n - 1], turn, point)


def surface_material(layout, x, y, z):
    if layout == "rift" and y >= 32 and 14 <= z <= 25:
        return "cedar", "bronze"
    # 上闸长阶跨过水岸分界，五格宽的踏面都用栈道木料。
    if layout == "tide" and (z > 6 or (y >= 35 and x >= -2 and z >= 5)):
        return "oak", "heart"
    if layout == "spire" and (y >= 32 or (y == 11 and 29 <= x <= 31 and 12 <= abs(z) <= 16)):
        return "wood", "wine"
    return "flag", "jade2"


def cut_paths(g, layout):
    """每条路线按足底标高开出五格宽的路。上下交错的通道各保留自己的地板和净空。"""
    cells = {}
    for chain in layout["paths"]:
        for a, b in pairwise(chain):
            x, y, z = a
            dx, dy, dz = [v - u for u, v in zip(a, b)]
            length = abs(dx) + abs(dz)
            if dx * dz or not length or abs(dy) > length:
                raise ValueError(("通道需沿单轴且每步至多一格", a, b))
            ux, uz = dx // length, dz // length
            lead = (length - abs(dy)) // 2
            for i in range(length + 1):
                h = y + min(abs(dy), max(0, i - lead)) * (1 if dy > 0 else -1)
                for d in range(-2, 3):
                    p = (x + ux * i + uz * d, h, z + uz * i + ux * d)
                    cells[p] = min(abs(d), cells.get(p, 3))
    for (x, y, z), edge in sorted(cells.items(), key=lambda kv: kv[0][1]):
        g.fill(None, x, y, z, x, y + 5, z)
        g.set("basalt", x, y - 2, z)
        main, border = surface_material(layout["id"], x, y, z)
        g.set(border if edge == 2 else main, x, y - 1, z)
    return cells


def finish_paths(g, cells, theme):
    for (x, y, z), edge in sorted(cells.items()):
        if edge != 2:
            continue
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            u, v = x + dx, z + dz
            if not any((x - dx, y + h, z - dz) in cells for h in (-1, 0, 1)):
                continue
            if any((u, y + h, v) in cells for h in (-1, 0, 1)):
                continue
            if not g.get(u, y - 1, v) and not g.get(u, y, v):
                g.set("granite", u, y - 1, v)
                g.set("heart" if theme in ("rift", "spire") else "dark", u, y, v)
                if (x + z) % 6 == 0:
                    g.set("brass", u, y + 1, v)
                    g.set("lamp", u, y + 2, v)
                else:
                    g.box(
                        "brass" if theme == "rift" else "jade2",
                        u,
                        y + 1,
                        v,
                        0.98,
                        0.16,
                        0.98,
                    )
            elif (
                g.get(u, y, v)
                and (x + z) % 8 == 0
                and all(g.get(u, y + h, v) for h in (1, 2, 3))
            ):
                g.set("bronze", u, y + 1, v)
                g.set("blue" if theme == "tide" else "lamp", u, y + 2, v)
                g.set("brass", u, y + 3, v)
                g.set("wine" if theme == "spire" else "tomb", u, y + 4, v)
            break


def stair_treads(cells, theme):
    """沿用原陵的半格踏步：下一格地板前伸半格，保留平地与转角。"""
    for x, y, z in sorted(cells):
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            if (x + dx, y + 1, z + dz) not in cells:
                continue
            main, border = surface_material(theme, x, y, z)
            material = border if cells[x, y, z] == 2 else main
            yield (
                (x, y, z),
                canonical(
                    (
                        (
                            8 if dx == 1 else 0,
                            0,
                            8 if dz == 1 else 0,
                            8 if dx == -1 else 16,
                            8,
                            8 if dz == -1 else 16,
                            material,
                        ),
                    )
                ),
            )
            break


def seal_water(g):
    """井壁落水要封到源头，池沿封住下面和侧面；保留山体外的天然瀑布。"""
    cells = g.cells
    authored = (cells & LAND) == 0
    cells[authored & ((cells & 255) == MATERIAL["stream"])] = MATERIAL["aqua"]
    liquid = authored & np.isin(cells & 255, [MATERIAL[k] for k in components.WATER])
    exposed = np.roll(cells == 0, 1, axis=0)
    for axis in (1, 2):
        for shift in (-1, 1):
            exposed |= np.roll(cells == 0, shift, axis=axis)
    cells[liquid & exposed] = MATERIAL["jade2"]


def create(source, shell, raw, layout):
    g = copy(shell)
    g.cells = shell.cells.copy()
    g.parts = shell.parts.copy()
    g.terrain = shell.terrain.copy()
    g.treasure = deepcopy(source.treasure)
    form = deepcopy(raw)
    form.update(layout=layout["id"], layout_name=layout["name"])
    rooms = {r["id"]: r for r in form["rooms"]}
    shift = g.h - source.h
    up = partial(moved, target=(0, shift, 0))
    move_chest(g.treasure[0], 0, up)
    for key in ("offering", "alchemy", "arsenal"):
        room = rooms[key]
        move_room(room, up)
        for n in room["boxes"]:
            move_chest(g.treasure[n - 1], 0, up)
    crypt(g, form, rooms, layout)
    landing = layout["landing"]
    rooms["well"].update(name=landing["name"], bounds=landing["bounds"])
    g.treasure[1].update(pos=landing["box"], name=landing["name"], face=0)
    for i, k in enumerate(("west_lamp", "east_lamp")):
        form["signals"][k][:2] = [up(form["signals"][k][0]), landing["lights"][i]]

    tomb_landmarks.THEMES[layout["id"]](g)
    for key, slot in layout["rooms"].items():
        relocate(g, source, rooms[key], slot)
    form["objectives"] = list(layout["rooms"])
    form["rooms"].extend(deepcopy(layout["halls"]))
    paths = cut_paths(g, layout)
    finish_paths(g, paths, layout["id"])
    seal_water(g)
    clearance = {(x, y + dy, z) for x, y, z in paths for dy in range(4)}
    parts = components.profiles(g, clearance=clearance)
    chests = {tuple(chest["pos"]) for chest in g.treasure}
    for pos in clearance:
        if g.get(*pos) or pos in parts or pos in chests:
            raise ValueError((layout["id"], "阶道净空被占用", pos))
    parts.update(stair_treads(paths, layout["id"]))
    return g, form, parts


def distances(g, walk, start):
    visited, occupied = walk
    parent = {start: None}
    steps = {start: 0}
    queue = deque([start])
    while queue:
        x, y, z = pos = queue.popleft()
        for dx, dz in navigation.DIRECTIONS:
            for dy in (0, 1, -1):
                point = x + dx, y + dy, z + dz
                if (
                    point in visited
                    and point not in parent
                    and navigation.step_clear(g, occupied, pos, point)
                ):
                    queue.append(point)
                    parent[point] = pos
                    steps[point] = steps[pos] + 1
    return steps, parent


def lamp_routes(g, form, walk):
    """从各入口沿可走地面查找门口印记，并计算两种顺序走完两盏守灯到主墓的步数。"""
    points = {}
    for room in form["rooms"]:
        x, y, z = room["marker"]
        points[room["id"]] = (x, y + 1, z)
    arms = form["objectives"]
    reserved = set(points.values())
    distances_by_room = {}
    for start in ("offering", "well", *arms):
        steps, parent = distances(g, walk, points[start])
        if not set(points.values()) <= steps.keys():
            raise ValueError(
                (
                    "地宫通路中断",
                    form["layout"],
                    start,
                    points.keys() - {k for k, p in points.items() if p in steps},
                )
            )
        distances_by_room[start] = {key: steps[p] for key, p in points.items()}
        if start != "well":
            continue
        # 每个战区至少有一条只经过自身及其上游支室的路线。抽掉其余支室不能切断主墓或印石。
        seals = {}
        allowed = {"": set()}
        for wing in form["expansion"]["wings"]:
            key = wing["room"]
            allowed[key] = allowed[wing["parent"]] | {key}
            x0, y0, z0, x1, y1, z1 = wing["seal"]
            for pos in walk[0]:
                x, y, z = pos
                if x0 <= x <= x1 and y0 <= y <= y1 and z0 <= z <= z1:
                    seals[pos] = key
        for key, pos in points.items():
            while pos is not None:
                if pos in seals and seals[pos] not in allowed.get(key, ()):
                    raise ValueError(("通路被随机支室截断", form["layout"], key, seals[pos], pos))
                pos = parent[pos]
        for room in form["rooms"]:
            key = room["id"]
            if key not in arms:
                continue
            # 从室内回溯到入口；进门第一眼可以看到地面印记，不能铺在踏板下。
            a, y, b, c, _, d = room["bounds"]
            point = points[key]
            choices = []
            while point:
                x, h, z = point
                if not (a <= x <= c and b <= z <= d and h == y):
                    break
                if point not in reserved and not walk[1][y, z - g.z0, x - g.x0]:
                    choices.append([x, y - 1, z])
                point = parent[point]
            if not choices:
                raise ValueError(("守灯房缺少门口印记", form["layout"], key))
            form["signals"][key] = [choices[-1]]

    def cost(a, b):
        steps = distances_by_room
        return steps["offering"][a] + steps[a][b] + steps[b]["boss"]

    side = len(arms) // 2
    return [min(cost(a, b), cost(b, a)) for a in arms[:side] for b in arms[side:]]


def layouts(source, raw):
    from . import tomb_depths

    spec = json.loads((components.AUTHOR / "tomb_layouts.json").read_text())
    # 箱号按稀有度固定；移动整间屋子时沿用原房间的战果条件和箱号。
    source.treasure.sort(key=lambda box: TIERS.index(box["tier"]))
    base, form = base_layout(source, raw, spec)
    yield tomb_depths.extend(base, form, components.profiles(base), spec["depths"], 0)
    shell = surface(source, spec["depth"])
    for layout in spec["layouts"]:
        slots = layout["rooms"]
        if (
            set(slots) != set(raw["objectives"])
            or len(slots) % 2
            or any(
                (slot[0] < 0) != (index < len(slots) // 2)
                for index, slot in enumerate(slots.values())
            )
        ):
            raise ValueError(("守灯房必须按西、东两侧各排一半", layout["id"]))
        yield tomb_depths.extend(*create(source, shell, raw, layout), spec["depths"], layout["crypt_turn"])
