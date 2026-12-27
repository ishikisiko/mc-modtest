"""同高翼体先合屋面，再立山墙。坡瓦从各自的檐口向正脊收，交接处只留上层那一片。"""

from dataclasses import dataclass
from functools import cache

from tools.architecture_kit import Piece
from tools.province_capitals.regional.v2.buildings import adjacent


def rect(a, b, c, d):
    for x in range(a, c + 1):
        for z in range(b, d + 1):
            yield x, z


def footprint(h, level):
    return {p for wing in h.plan["volumes"] if wing["stories"] > level for p in rect(*wing["bounds_cells"])}


def boundary(floor):
    return {p for p in floor if any(q not in floor for q in adjacent(p))}


@dataclass(frozen=True)
class Course:
    height: int
    cut: str
    turn: int
    frame: bool = False

    @property
    def priority(self):
        return self.height, self.cut in ("ridge", "end"), self.cut.startswith("rib_"), self.frame


@cache
def slope(run, rise):
    """先缓后陡。偶数开间两边相差一格，较短的一面多用一排陡坡瓦，汇到同一根脊。"""
    if not 1 <= rise < run <= 16 or 2 * rise < run:
        raise ValueError(("瓦坡长度和起举不匹配", run, rise))
    steps = [(0, "drip"), (0, "high")]
    for i in range(1, run - rise):
        steps.extend(((i, "low"), (i, "high")))
    steps.extend((y, "steep") for y in range(run - rise, rise))
    return steps


def pitch(tiles, bounds, eave, axis, *, hip=0, steep=False):
    """沿脊为 u，坡向为 v。两端山面可侧收一到数格，角部按对角线接戗脊。"""
    x0, z0, x1, z1 = bounds
    turn = int(axis == "z")
    a, b, c, d = (z0, -x1, z1, -x0) if turn else bounds
    mid = (b + d) // 2
    near, far = mid - b, d - mid
    hip = min(hip, near - 1, (c - a) // 2 - 1)
    rise = min(near - 1, (far + 1) // 2 + int(steep and near >= 5))
    if near < 2 or 2 * rise < far:
        raise ValueError(("屋面太窄", bounds, axis))
    frames = max(1, round((c - a - 2) / 5))
    trusses = {a + 1 + round(i * (c - a - 2) / frames) for i in range(frames + 1)}
    for u, v in rect(a, b, c, d):
        end, edge = min(u - a, c - u), min(v - b, d - v)
        corner = end + edge
        side = 3 if u - a > c - u else 1
        angle = 0 if v >= mid else 2
        if v == mid and end >= hip:
            cut = "end" if end == hip else "ridge"
            direction, lift = 2 if side == 1 else 0, rise
        elif (not end and hip) or not edge:
            cut = "tip" if not corner else "rise" if corner == 1 else "drip"
            direction, lift = (side if edge else angle), 0
        else:
            along = end < min(hip, edge)
            direction = side if along else angle
            lift, form = slope(near if v < mid else far, rise)[end if along else edge]
            if end == edge < hip and form == "high":
                cut = "hip_right" if (side == 3) == (v > mid) else "hip_left"
            else:
                rib = end == hip and edge >= hip or end == edge < hip
                cut = ("rib_" if rib else "roll_") + form
        pos = (-v, u) if turn else (u, v)
        tile = Course(eave + lift, cut, (turn + direction) % 4, u in trusses)
        if pos not in tiles or tile.priority > tiles[pos].priority:
            tiles[pos] = tile


def cover(h, tiles, eave, walls=(), *, open_sides=False):
    """瓦当下留椽尾；室内不做实心屋顶，山墙封到瓦底，梁架之间可仰看檩木。"""
    for (x, z), tile in tiles.items():
        y, cut, turn = tile.height, tile.cut, tile.turn
        cap = (x, y, z)
        h.set(cap, Piece(h.style.tile, cut, turn).state(), cover=True)
        # 戗脊末端的勾头朝外。正脊只在完整的大屋顶上安脊饰。
        if cut == "tip" and (x, y + 1, z) not in h.blocks and sum(n in tiles for n in adjacent((x, z))) == 2:
            along = (1, 0) if turn % 2 == 0 else (0, 1)
            reverse = (x + along[0], z + along[1]) in tiles
            angle = turn % 2 + 2 * int(reverse)
            h.set((x, y + 1, z), h.ware("翘角勾头", angle), cover=True)
        if cut == "end" and h.role in ("gate", "inn", "market") and len(tiles) > 110:
            h.set((x, y + 1, z), h.ware("螭吻脊饰", turn), cover=True)
        below = x, eave - 1, z
        if cut in ("tip", "rise", "drip") and below not in h.blocks:
            h.set(below, h.ware("飞椽与连檐", turn), cover=True)
        if (x, z) in walls:
            for k in range(eave, y):
                if y - k == 1 or k == eave:
                    state = h.ware("栗木梁", turn)
                else:
                    state = h.ware("细砂粉墙") if h.region != "moyu" else h.ware("漆木板壁")
                h.set((x, k, z), state, cover=True)
            continue
        if y <= eave:
            continue
        ridge = cut in ("ridge", "end")
        if tile.frame and (ridge or y > eave + 1):
            h.set((x, eave, z), Piece("pine", "deck", turn).state(), cover=True)
        if ridge and tile.frame:
            for k in range(eave + 1, y - 1):
                h.set((x, k, z), Piece("pine", "post").state(), cover=True)
        # 坡端与高低交线从侧面可见，封板一直落到相邻檐面。
        side = min((tiles[n].height for n in adjacent((x, z)) if n in tiles), default=y)
        exposed = any(n not in tiles for n in adjacent((x, z)))
        low = eave if exposed and not open_sides else max(eave, side)
        for k in range(low, y - 1):
            if (x, k, z) not in h.blocks:
                h.set((x, k, z), h.ware("栗木梁", turn), cover=True)
        if (x, y - 1, z) not in h.blocks:
            if ridge:
                state = Piece("pine", "deck", turn).state()
            elif cut.endswith(("_low", "_steep")) or cut.startswith("rib_") or exposed or side < y:
                state = h.ware("上半瓦", turn)
            else:
                state = Piece("pine", "purlin", turn).state()
            h.set((x, y - 1, z), state, cover=True)


def roof_span(h, room, axis):
    a, b, c, d = room["bounds_cells"]
    x0, z0, x1, z1 = a - 1, b - 1, c + 1, d + 1
    if axis == "x" and (z1 - z0) % 2:
        if z1 + 1 < h.d:
            z1 += 1
        elif z0 > 0:
            z0 -= 1
    if axis == "z" and (x1 - x0) % 2:
        if x1 + 1 < h.w:
            x1 += 1
        elif x0 > 0:
            x0 -= 1
    if h.family == "stilt_longhouse":
        x0 = 0
    return x0, z0, x1, z1


def strip_roofs(h, upper):
    """保留真实二楼楼板、梯井和上层房间。东海鱼市廊厅南端邻铺有两格挑檐伸入。"""
    for pos, state in h.original.items():
        x, y, z = pos
        if y < h.height + (h.storey if (x, z) in upper else 0):
            continue
        if state.startswith(("yuanxian:quarter_", "yuanxian:building_")):
            continue
        h.remove(pos, cover=True)


def clerestory(h, tiles):
    """铁作院的脊顶气楼。两条花格高窗之间架小坡顶，随主炉堂的屋脊转向。"""
    ridges = [p for p, t in tiles.items() if t.cut == "ridge"]
    if not ridges:
        return
    x, z = max(ridges, key=lambda p: tiles[p].height)
    y = tiles[x, z].height
    turn = tiles[x, z].turn % 2
    dx, dz = 1 - turn, turn
    line = sorted((u, v) for u, v in ridges if tiles[u, v].height == y and x * dz + z * dx == u * dz + v * dx)
    half = min(6, (len(line) - 3) // 2)
    if half < 3:
        return
    x, z = line[len(line) // 2]
    for i in range(-half, half + 1):
        u, v = x + dx * i, z + dz * i
        h.blocks[u, y, v] = h.ware("栗木梁", turn)
        state = h.ware("透空木窗", turn) if i % 4 and abs(i) != half else h.ware("栗木方柱")
        h.set((u, y + 1, v), state, cover=True)
    top = {}
    rx, rz = (2, half + 1) if turn else (half + 1, 2)
    pitch(top, (x - rx, z - rz, x + rx, z + rz), y + 2, "z" if turn else "x")
    cover(h, top, y + 2, open_sides=True)


def pitched_rooms(h, floors):
    rooms = h.plan["volumes"]
    if h.family in ("row_pair", "lane_house") and len(rooms) > 1:
        xs, zs = zip(*floors[0])
        rooms = [{"bounds_cells": [min(xs), min(zs), max(xs), max(zs)], "stories": 1, "ridge_axis": "x"}]
    for level, floor in enumerate(floors):
        eave = level * h.storey + h.height
        upper = floors[level + 1] if level + 1 < len(floors) else set()
        tiles = {}
        for room in rooms:
            if room["stories"] != level + 1:
                continue
            a, b, c, d = room["bounds_cells"]
            axis = room["ridge_axis"]
            if (c - a) * 3 < (d - b) * 2:
                axis = "z"
            if (d - b) * 3 < (c - a) * 2:
                axis = "x"
            hip = 2 if h.role in ("market", "inn", "guide") else 1
            if h.family in ("row_pair", "stilt_longhouse") or h.role in ("warehouse", "smith"):
                hip = 0
            pitch(
                tiles,
                roof_span(h, room, axis),
                eave,
                axis,
                hip=hip,
                steep=(h.region == "beiyuan" and not upper) or (h.role == "inn" and level == 1),
            )
        for p in upper:
            tiles.pop(p, None)
        if not floor - upper <= set(tiles):
            raise ValueError((h.key, "漏盖房间", floor - upper - set(tiles)))
        # 低翼收在楼身，不占用二层墙体或梯井。
        cover(h, tiles, eave, boundary(floor) - upper)
        if h.role == "smith":
            clerestory(h, tiles)


def terrace_roofs(h, floors):
    """泉驿城保留可辨的平顶。砂岩压边，临院加一座低瓦凉棚，不把整片屋面盖成斜坡。"""
    for level, floor in enumerate(floors):
        eave = h.height + h.storey * level
        upper = floors[level + 1] if level + 1 < len(floors) else set()
        top = floor - upper
        rim = boundary(floor) - upper
        for x, z in sorted(top):
            h.set((x, eave, z), "minecraft:smooth_sandstone", cover=True)
            if (x, z) in rim:
                h.set((x, eave + 1, z), Piece("sandstone", "coping").state(), cover=True)
        if level != len(floors) - 1:
            continue
        main = max(
            (v for v in h.plan["volumes"] if v["stories"] == h.levels),
            key=lambda v: len(list(rect(*v["bounds_cells"]))),
        )
        a, b, c, d = main["bounds_cells"]
        axis = "x" if c - a >= d - b else "z"
        half = min(7, max(c - a, d - b) // 2)
        depth = min(3, min(c - a, d - b) // 2)
        if min(half, depth) < 2:
            raise ValueError(("凉棚宽度", h.key))
        cx, cz = (a + c) // 2, (b + d) // 2
        rx, rz = (half, depth) if axis == "x" else (depth, half)
        shade = {}
        pitch(shade, (cx - rx, cz - rz, cx + rx, cz + rz), eave + 4, axis, hip=1)
        for i in (-rx + 1, rx - 1):
            for j in (-rz + 1, rz - 1):
                for n, form in enumerate(("foot", "post", "joint"), 1):
                    h.set((cx + i, eave + n, cz + j), Piece("cedar", form).state(), cover=True)
        for i in range(2 - rx, rx - 1):
            for j in (1 - rz, rz - 1):
                h.set((cx + i, eave + 3, cz + j), Piece("cedar", "beam").state(), cover=True)
        cover(h, shade, eave + 4, open_sides=True)
