"""在整座州城的原址上修整分阁。保留现成的书柜、工位、铜星盘、勘图窗和相连的水廊。"""

import json
from copy import copy

from tools.architecture_kit import Piece
from tools.architecture_kit.catalogue import from_state
from tools.province_capitals.regional.v2.common import DIRECTIONS, FACING, ROOT, rotate
from tools.qianji import branch_facades
from tools.qianji.enclosure import rules

from .briefs import LOCAL
from .interiors import Floor
from .roofs import Course, cover, pitch, rect
from .sites import Draft, annex


def branch(city, read, wares):
    town = city["qianji"]
    spec = json.loads((ROOT / "blueprints/qianji" / (town["variant"] + ".json")).read_bytes())
    w, d = spec["size"]
    # 分阁图纸的入口朝 -Z，围院经过街坊与新城两次旋转。用实际门槛取回局部坐标。
    turn = (FACING[town["facing"]] + 2) % 4
    x, feet, _ = spec["paths"][0]
    a, y, b = town["entry"]
    dx, dz = rotate(w // 2 - x, d // 2, turn)
    peak = max(
        room["floor_y"] + sum(level["height"] for level in room["levels"]) + min(room["box"][2:]) // 4 + 5
        for room in spec["rooms"]
    )
    data = annex(
        "qianji",
        town["name"] + "全院",
        "qianji",
        (a + dx, y, b + dz),
        (w, d),
        DIRECTIONS[turn],
        entrance=town["entry"],
    )
    h = Draft(city, data, read, wares, ceiling=peak)
    h.face = 2
    h.front = x, 0
    h.stands.update(h.local(p["position"]) for p in town["targets"])
    h.fixtures.add(h.local(town["board"]["position"]))
    u, v, wz = spec["reader"]
    if h.entry != (x, 0, 0) or feet != 1 or h.local(town["board"]["reader"]) != (u, v - 1, wz):
        raise ValueError(("院门与委托榜坐标不一致", h.region))
    for room, placed in zip(spec["rooms"], town["rooms"], strict=True):
        u, v, width, _ = room["box"]
        if h.world((u + width // 2, room["floor_y"] - 1, v)) != tuple(placed["entry"]):
            raise ValueError(("分阁位置不符", h.region, room["id"], h.local(placed["entry"])))
    return h, spec


def levels(room):
    """分阁每层的高度不同；回廊、梯井和原有的挑窗按本层尺寸避让。"""
    x, z, w, d = room["box"]
    y = room["floor_y"] - 1
    for level in room["levels"]:
        inset = level["inset"]
        box = x + inset, z + inset, x + w - 1 - inset, z + d - 1 - inset
        yield box, y, level["height"], level["use"]
        y += level["height"]


def take(h, legacy, area):
    for p in area:
        legacy.remove(p)
        h.remove(p, cover=True)


def crown(h, room, legacy):
    (a, b, c, d), y, height, _ = list(levels(room))[-1]
    bounds = a - 2, b - 2, c + 2, d + 2
    top = y + height
    old = {p for p in legacy if p[1] >= top and a - 2 <= p[0] <= c + 2 and b - 2 <= p[2] <= d + 2}
    take(h, legacy, old)
    span = min(c - a, d - b) + 5
    octagonal = room["roof"] == "pyramidal_roof"
    hip = span // 2 - 1 if octagonal else max(3, span // 3)
    tiles = {}
    pitch(tiles, bounds, top, "x" if c - a >= d - b else "z", hip=hip, steep=h.region == "beiyuan")
    if octagonal:
        # 八角水阁沿原斜墙出挑。斜檐在两个直段之间连续转向，角脊从斜檐的中点向上延伸。
        for x, z in tuple(tiles):
            dx = min(x - a + 2, c + 2 - x)
            dz = min(z - b + 2, d + 2 - z)
            depth = dx + dz - span // 5
            if depth < 0:
                del tiles[x, z]
            elif depth < 2:
                turn = (1 if x < a + span // 2 else 3) if dx < dz else (2 if z < b + span // 2 else 0)
                tiles[x, z] = Course(top, "drip" if not depth else "roll_high", turn)
    if {(x, z) for x, _, z in old} != tiles.keys():
        raise ValueError(("分阁最上层屋面投影不符", h.region, room["id"]))
    cover(h, tiles, top, open_sides=True)
    for (x, z), course in tiles.items():
        if course.cut == "end":
            h.set((x, course.height + 1, z), h.ware("螭吻脊饰", course.turn), cover=True)


def roof_edge(h, p, cut, turn):
    """低檐、门窗小披与围墙压顶贴回原来的承口，不占楼梯和勘图窗。"""
    x, y, z = p
    h.before_roof.add(p)
    h.blocks[p] = Piece(h.style.tile, cut, turn).state()
    h.roof.add(p)
    below = x, y - 1, z
    if cut in ("drip", "rise", "tip") and below not in h.blocks:
        h.set(below, h.ware("飞椽与连檐", turn), cover=True)


def waist(h, room, legacy, bar):
    floors = list(levels(room))
    for n, ((a, b, c, d), y, height, _) in enumerate(floors[:-1]):
        recess = floors[n + 1][0][0] - a
        sill = y + height - 2
        for x, z in rect(a - 2, b - 2, c + 2, d + 2):
            edges = (d + 2 - z, x - a + 2, z - b + 2, c + 2 - x)
            depth = min(edges)
            if depth == 3 and recess >= 2 and (x, sill + 1, z) not in h.blocks:
                h.set(
                    (x, sill + 1, z), Piece(h.style.tile, "roll_high", edges.index(depth)).state(), cover=True
                )
            if depth > 2:
                continue
            pos = x, sill + depth // 2, z
            if pos not in legacy:
                continue
            legacy.remove(pos)
            # 旧柱头横挑的半砖高过腰檐，会在瓦面上露出一排短木条。柱头上方改让给连续的坡瓦。
            if depth == 1 and h.blocks.get((x, sill + 1, z)) == bar:
                h.remove((x, sill + 1, z))
            cut = ("drip", "roll_high", "roll_low")[depth]
            if depth == 0 and sum(v <= 1 for v in edges) > 1:
                cut = "tip" if edges.count(0) > 1 else "rise"
            roof_edge(h, pos, cut, edges.index(depth))


def entrance(h, legacy):
    gate = rules()["gate"]
    cx, _ = h.front
    half = gate["width"] // 2
    lintel = gate["clear_height"]
    depth = gate["depth"]
    old = {p for p in legacy if p[2] <= depth and abs(p[0] - cx) <= half + 3 and p[1] > lintel}
    take(h, legacy, old)
    for x in (cx - half - 1, cx + half + 1):
        for z in (0, depth - 2):
            for k in range(lintel):
                cut = "plinth" if not k else "corbel" if k == lintel - 1 else "pier"
                h.blocks[x, k, z] = Piece("pine", cut).state()
    for z in (0, depth - 2):
        for x in range(cx - half - 1, cx + half + 2):
            h.blocks[x, lintel, z] = h.ware("青地描金枋", 2 if not z else 0)
    tiles = {}
    pitch(tiles, (cx - half - 3, 0, cx + half + 3, depth + 1), lintel + 1, "x", hip=2)
    cover(h, tiles, lintel + 1, open_sides=True)
    for sign, goods in ((-1, "纸 · 陈列"), (1, LOCAL[h.region].counter)):
        x = cx + sign * (half + 2)
        facing = 3 if sign == -1 else 1
        h.set((x, 0, 2), Piece(h.style.wood, "cabinet", facing).state(), decor=True)
        h.set((x, 1, 2), h.ware(goods, facing), decor=True)
        h.set((x, 0, 3), Piece("cedar", "bench", 1).state(), decor=True)
    for x, z in rect(cx - half, 0, cx + half, depth - 1):
        if (x, -1, z) not in h.blocks or any((x, k, z) in h.blocks for k in range(lintel)):
            raise ValueError(("门洞净空受阻", h.region, x, z))


def enclosure(h, legacy):
    wall = rules()["wall"]
    for x, z in rect(0, 0, h.w - 1, h.d - 1):
        if x not in (0, h.w - 1) and z not in (0, h.d - 1):
            continue
        if z == 0 and abs(x - h.front[0]) <= rules()["gate"]["width"] // 2:
            continue
        turn = int(x in (0, h.w - 1))
        for y in range(wall["height"] + 2):
            p = x, y, z
            state = h.original.get(p)
            if p in legacy:
                legacy.remove(p)
                if (x, y + 1, z) in legacy:
                    h.blocks[p] = h.ware("栗木方柱")
                    h.before_roof.add(p)
                    h.roof.add(p)
                else:
                    roof_edge(h, p, "ridge", turn)
            elif state == wall["body"]:
                h.blocks[p] = h.ware("细砂粉墙", turn)
            elif state == wall["post"]:
                h.blocks[p] = h.ware("栗木方柱", turn)


def gallery_tiles(h, legacy):
    # 廊顶与楼体的小披在端部交叠。保留原来各层实际存在的瓦格，按相邻排的高低确定出水方向。
    heights = {}
    for x, y, z in legacy:
        heights.setdefault((x, z), set()).add(y)
    for x, y, z in sorted(legacy):

        def neighbour(u, v, y=y):
            same = heights.get((u, v), ())
            return min((n for n in same if abs(n - y) <= 1), default=y - 2, key=lambda n: abs(n - y))

        around = [neighbour(x, z + 1), neighbour(x - 1, z), neighbour(x, z - 1), neighbour(x + 1, z)]
        turn = min(range(4), key=lambda q: (around[q], -around[(q + 2) % 4], q))
        low, high = around[turn], around[(turn + 2) % 4]
        if low == y - 2:
            cut = "tip" if around.count(low) >= 2 else "drip"
        elif low < y and high < y:
            cut = "ridge"
        elif high > y or low == y:
            cut = "roll_high"
        else:
            cut = "roll_low"
        roof_edge(h, (x, y, z), cut, turn)


def skin(h, spec):
    original = branch_facades.BranchFacade(h.region).materials
    materials = json.loads((ROOT / "blueprints/qianji/materials.json").read_bytes())
    legacy = {p for p, state in h.original.items() if state in (materials["roof"], materials["roof_slab"])}
    for room in spec["rooms"]:
        crown(h, room, legacy)
        waist(h, room, legacy, original["bar"])
    entrance(h, legacy)
    enclosure(h, legacy)
    gallery_tiles(h, legacy)
    for (x, y, z), state in h.original.items():
        if not 0 < x < h.w - 1 or not 0 < z < h.d - 1 or h.blocks.get((x, y, z)) != state:
            continue
        # 铜盘、花格、挑窗、护墙板和原来的梁枋收口保留，只更新墙心和实柱。
        if state == original["plaster"] and h.region not in ("moyu", "ximo"):
            h.blocks[x, y, z] = h.ware("细砂粉墙")
        elif state == original["post"]:
            h.blocks[x, y, z] = h.ware("栗木方柱")
    if any(state in (materials["roof"], materials["roof_slab"]) for state in h.blocks.values()):
        raise ValueError(("分阁仍有旧瓦", h.region))


# 依次对应各院的楼层。收录柜、图桌、屏风和会席沿用分阁原图，另加存取小柜和灯架。
ROOMS = {
    "donghuang": {"office": ("paper", "supply"), "archive": ("library", "map", "tea")},
    "lingyue": {"office": ("paper",), "supply": ("supply", "field"), "archive": ("map", "library", "tea")},
    "beiyuan": {"office": ("paper", "tea"), "archive": ("supply", "map", "tea")},
    "donghai": {"office": ("paper",), "supply": ("supply", "dispatch"), "command": ("map", "dispatch", "tea")},
    "ximo": {
        "office": ("paper",),
        "supply": ("supply", "night"),
        "archive_w": ("map", "dispatch"),
        "command": ("library", "tea", "map"),
    },
    "nanjiang": {
        "office": ("paper",),
        "supply": ("supply", "field"),
        "archive_w": ("library", "map"),
        "command": ("paper", "dispatch", "tea"),
    },
    "moyu": {
        "office": ("paper",),
        "supply": ("supply", "night"),
        "archive_w": ("map", "dispatch"),
        "command": ("paper", "dispatch", "library"),
    },
}
USE = {
    "paper": ("纸 · 陈列", "书 · 陈列", "委托簿和纸张放在接待案旁。"),
    "library": ("书 · 陈列", "白瓷", "取卷道旁增设一张存放借阅簿的小柜。"),
    "map": ("纸 · 陈列", "书 · 陈列", "图纸与卷宗分开放，给勘图桌留出摊图的位置。"),
    "tea": ("茶 · 陈列", "白瓷", "茶水放在会席旁，桌边可供来客落座。"),
    "dispatch": ("书 · 陈列", "纸 · 陈列", "联络案旁加两处放置信笺和文册的柜面。"),
    "supply": ("备料锭", None, "发放物资的柜面另放本地补给，原来的木桶仍能取用。"),
    "field": ("刀 · 陈列", None, "出门前可以在整装案旁清点刀具和补给。"),
    "night": ("白瓷", "茶 · 陈列", "值守用的茶具和书案相邻，寝具仍在屏风后。"),
}


def companion(f, box, duty):
    h = f.h
    a, b, c, d = box
    item, other, _ = USE[duty]
    if other is None:
        other = LOCAL[h.region].cargo
    supports = []
    desks = []
    for x, z in f.inner:
        piece = from_state(h.original.get((x, f.y, z), ""))
        if not piece:
            continue
        if piece.cut == "cabinet" and (x, f.y + 1, z) not in h.blocks:
            supports.append((x, z, piece.turn))
        if piece.cut in ("trestle", "counter"):
            desks.append((x, z))
        # 不能把小柜推到原有座位正前方，或占据通向制图台和储物桶的空地。
        if piece.cut in ("bench", "chair", "bolster", "blanket"):
            f.empty.difference_update(((x + 1, z), (x - 1, z), (x, z + 1), (x, z - 1)))
    if len(supports) >= 2:
        for title, (x, z, turn) in zip((item, other), (min(supports), max(supports))):
            h.set((x, f.y + 1, z), h.ware(title, turn), decor=True)
            h.furnishings.add((x, f.y, z))
        return
    center = (a + c) // 2, (b + d) // 2
    # 贴着原案加矮柜。过道窄的房间沿墙安放。
    target = min(desks, key=lambda p: ((p[0] - center[0]) ** 2 + (p[1] - center[1]) ** 2, p), default=center)
    f.empty.difference_update((center[0] + i, z) for z in range(b, d + 1) for i in (-1, 0, 1))
    if not f.cabinet(target, [item, other], wall=False):
        raise ValueError(("分阁的补给柜没有落位", h.region, box, duty))


def lanterns(f, box):
    """在楼梯上方不架横梁。两端须搭着实墙，垂灯下至少空四格。"""
    h = f.h
    a, b, c, d = box
    y = f.y + f.height - 2
    # 人踏上回梯的下一阶时头顶还要再升一格，整根灯梁须绕过梯段和转身平台。
    stair_rows = {z + offset for _, z in f.stairs for offset in (-1, 0, 1)}
    zs = [(b + d) // 2] if d - b < 23 else [(2 * b + d) // 3, (b + 2 * d) // 3]
    for target in zs:
        for z in sorted(range(b + 3, d - 2), key=lambda z: (abs(z - target), z)):
            if z in stair_rows or not all((x, y, z) in h.blocks for x in (a, c)):
                continue
            if any((x, k, z) in h.blocks for x in range(a + 1, c) for k in range(y - 2, y + 1)):
                continue
            lamps = 2 if c - a < 28 else 3
            points = {round(a + (c - a) * i / (lamps + 1)) for i in range(1, lamps + 1)}
            drop = min(4, f.height - 6)
            if any((x, k, z) in h.blocks for x in points for k in range(f.y + 3, y)):
                continue
            for x in range(a + 1, c):
                h.set((x, y, z), Piece("pine", "lintel" if x in points else "beam").state(), cover=True)
            for x in sorted(points):
                for k in range(1, drop):
                    h.set((x, y - k, z), "minecraft:chain[axis=y,waterlogged=false]", cover=True)
                h.set((x, y - drop, z), Piece("lantern", "lamp").state(), decor=True)
            break


def arrange(h, spec):
    for room in spec["rooms"]:
        jobs = ROOMS[h.region][room["id"]]
        for (box, y, height, _), duty in zip(levels(room), jobs, strict=True):
            cells = set(rect(*box))
            f = Floor(h, cells, y, height)
            companion(f, box, duty)
            lanterns(f, box)
    h.details = ["院门两侧放了文书柜和坐凳，五格宽的门洞保持畅通。楼内的制图台、委托榜和上下层楼梯都在原位。"]
    h.rooms = spec["rooms"]


def design_branch(city, read, wares):
    h, spec = branch(city, read, wares)
    skin(h, spec)
    arrange(h, spec)
    return h


def hall_view(h, room):
    """单楼机位从同一座完整围院中裁出；整城写入仍以围院为单位，只落一次。"""
    x, z, w, d = room["box"]
    a, b = x - 2, z - 3
    base = room["floor_y"] - 1
    sub = copy(h)
    sub.key = "qianji_" + room["id"]
    sub.name = room["name"]
    sub.w, sub.d = w + 4, d + 5
    sub.ctr = sub.w // 2, sub.d // 2
    sub.levels = len(room["levels"])
    sub.front = x + w // 2 - a, z - b
    sub.entry = sub.front[0], 0, sub.front[1]
    sub.plan = annex(
        sub.key,
        sub.name,
        h.role,
        h.world((a + sub.ctr[0], base, b + sub.ctr[1])),
        (sub.w, sub.d),
        h.plan["facing"],
        stories=sub.levels,
        roof=room["roof"],
    )
    sub.plan["volumes"] = [
        {"bounds_cells": (u - a, v - b, r - a, s - b), "stories": n}
        for n, ((u, v, r, s), _, _, _) in enumerate(levels(room), 1)
    ]
    sub.floors = [y - base for _, y, _, _ in levels(room)]
    sub.uses = [
        (use, USE[k][2]) for (_, _, _, use), k in zip(levels(room), ROOMS[h.region][room["id"]], strict=True)
    ]
    sub.details = ["，".join(f"{'一二三'[i]}层用于{use}" for i, (use, _) in enumerate(sub.uses)) + "。"]
    # 高台的墙脚在相邻楼的屋檐下。单楼图只取自己的台基，整院图完整显示接缝。
    neighbours = set()
    for other in h.rooms:
        if other is room:
            continue
        u, v, du, dv = other["box"]
        neighbours.update(rect(u - 2, v - 2, u + du + 1, v + dv + 1))

    def includes(i, j, k):
        if (i, k) in neighbours or j < base - 1:
            return False
        if j == base - 1:
            return x - 1 <= i <= x + w and z - 1 <= k <= z + d
        return a <= i < a + sub.w and b <= k < b + sub.d

    def crop(cells):
        return {(i - a, j - base, k - b): v for (i, j, k), v in cells.items() if includes(i, j, k)}

    sub.original = crop(h.original)
    sub.blocks = crop(h.blocks)
    for name in ("roof", "before_roof", "furnishings", "stands", "fixtures"):
        local = {(i - a, j - base, k - b) for i, j, k in getattr(h, name) if includes(i, j, k)}
        setattr(sub, name, local)
    return sub


def halls(h):
    for room in h.rooms:
        yield hall_view(h, room)
