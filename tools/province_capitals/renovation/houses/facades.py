"""在原有门洞和楼板间重排柱网、窗扇与门廊。额枋以下的通道按实际成品留空。"""

from itertools import groupby, pairwise

from tools.architecture_kit import Piece
from tools.province_capitals.quarters.architecture import divisions
from tools.province_capitals.regional.v2.common import rotate

from .briefs import LOCAL, household
from .roofs import boundary, footprint, pitched_rooms, strip_roofs, terrace_roofs


def frame_point(p, along, outward, turn):
    dx, dz = rotate(along, outward, turn)
    return p[0] + dx, p[1] + dz


def fronts(pos, floor):
    return [q for q in range(4) if frame_point(pos, 0, 1, q) not in floor]


def gaps(h, floor, level):
    result = set()
    for x, z in boundary(floor):
        old = h.original.get((x, level, z), "")
        if "_door[" in old or not old and (x, level + 1, z) not in h.original:
            result.add((x, z))
    return result


def wall_lines(floor):
    # 把转角两侧分别成排；凹院的里角由两面墙的端柱共同收口。
    groups = {}
    for x, z in boundary(floor):
        for q in fronts((x, z), floor):
            u, v = rotate(x, z, -q)
            groups.setdefault((q, v), []).append(u)
    for (q, v), coords in sorted(groups.items()):
        for _, line in groupby(enumerate(sorted(coords)), key=lambda item: item[1] - item[0]):
            yield q, [rotate(u, v, q) for _, u in line]


def bay_layout(h, floor, openings):
    framing = {}
    front = household(h).frontage if h.role == "house" else "堂窗"
    pane = {"侧窗": "casement", "廊凳": "long", "堂窗": "wide", "晒架": "lattice", "花窗": "carved"}[front]
    if h.role == "warehouse":
        pane = "high"
    elif h.role == "smith":
        pane = "lattice"
    elif h.role == "apothecary":
        pane = "carved"
    for q, line in wall_lines(floor):
        length = len(line)
        doors = {i for i, p in enumerate(line) if p in openings}
        studs = {0, length - 1}
        for i in doors:
            studs.update([i - 1, i + 1])
        anchors = sorted(i for i in studs if 0 <= i < length)
        for a, b in pairwise(anchors):
            if b - a < 2:
                continue
            spans = divisions(a, b, 6 if pane in ("wide", "high") else 5)
            studs.update(spans)
            for start, end in pairwise(spans):
                width = end - start - 1
                count = 1 if width < 3 or pane == "high" else min(width, 3 if width % 2 else 2)
                if width == 1 and h.role in ("warehouse", "smith"):
                    continue
                if pane == "casement" and q % 2 == 0:
                    count = 1
                for i in range(start + 1, end):
                    if abs(2 * i - start - end) < count:
                        framing[line[i]] = (q, pane)
        for i, p in enumerate(line):
            if i in studs:
                framing[p] = (q, "stud")
            else:
                framing.setdefault(p, (q, "infill"))
    return framing


def join_wall(h, q, form, row):
    if row == h.height - 1:
        if h.region == "moyu":
            return h.ware("栗木梁", q)
        return Piece(h.style.wall, "header", q).state()
    if form == "stud":
        return Piece(h.style.wall, "stud", q).state()
    if row > 0 and form != "infill":
        if form == "carved":
            return h.ware("回格糊纸窗" if row == 1 else "长格糊纸窗", q)
        if form == "lattice":
            return h.ware("透空木窗", q)
        if form != "high" or row == 2:
            if h.region == "donghai" and form == "wide":
                return Piece("pine", "glazed" if row == 1 else "crosslight", q).state()
            return Piece(h.style.wall, "casement" if row == 2 else "shutter", q).state()
    if not row and h.role in ("market", "warehouse", "smith", "inn"):
        return h.ware("青砖墙脚", q)
    if h.region == "ximo":
        return "minecraft:smooth_sandstone"
    if h.region == "moyu":
        return h.ware("漆木板壁", q)
    if h.region == "nanjiang" and row == 0:
        return Piece("bamboo", "panel", q).state()
    return Piece(h.style.wall, "infill", q).state()


def walls(h, floor, level):
    openings = gaps(h, floor, level)
    framing = bay_layout(h, floor, openings)
    for (x, z), (turn, form) in framing.items():
        faces = fronts((x, z), floor)
        corner = next((q for q in faces if (q - 1) % 4 in faces), None)
        for row in range(h.height):
            pos = x, level + row, z
            if (x, z) in openings and row < h.height - 1:
                if row == 2 and pos in h.blocks:
                    h.blocks[pos] = h.ware("栗木梁", turn)
                continue
            if pos in h.fixtures:
                continue
            if corner is not None:
                state = Piece(h.style.wall, "corner", corner).state()
            else:
                state = join_wall(h, turn, form, row)
            h.blocks[pos] = state
            # 魔域的厚墙有一格内衬。只在同一窗洞连续使用两排窗扇。
            if h.plan["wall_thickness"] == 2 and len(faces) == 1 and row in (1, 2):
                a, b = frame_point((x, z), 0, -1, turn)
                inside = a, level + row, b
                if inside not in h.blocks:
                    continue
                if form not in ("stud", "infill") or "_pane[" in h.blocks[inside]:
                    h.blocks[inside] = state
    return openings


def entrances(h, ground, openings):
    """包括后巷另开的门；按实际洞口选灯位，正门优先。"""
    ordered = []
    for p in openings:
        for q in fronts(p, ground):
            if frame_point(p, 0, -1, q) not in ground:
                continue
            distance = abs(p[0] - h.entry[0]) + abs(p[1] - h.entry[2])
            ordered.append((distance, p, q))
    if not ordered:
        raise ValueError((h.key, "找不到门"))
    _, p, q = min(ordered)
    return p, q


def porch(h, ground, front, q):
    # 门外进深允许时，用柱列把入口接到院中。紧贴巷道的小宅只悬灯，不占门前地面。
    def loc(u, y, v):
        x, z = frame_point(front, u, v, q)
        return x, y, z

    def free(u, v):
        x, _, z = loc(u, 0, v)
        return (
            0 <= x < h.w
            and 0 <= z < h.d
            and (x, z) not in ground
            and (x, -1, z) in h.blocks
            and (x, 0, z) not in h.stands
            and not any((x, y, z) in h.blocks for y in range(3))
        )

    canopy = h.role in ("inn", "apothecary", "smith", "market", "warehouse") or h.family in (
        "u_court",
        "l_court",
    )
    width = 3 if h.role in ("inn", "market", "warehouse") else 2
    deep = 3 if h.role in ("market", "inn") else 2
    if canopy and all(free(u, v) for u in range(-width, width + 1) for v in range(1, deep + 1)):
        for side in (-width, width):
            for y, cut in enumerate(("plinth", "pier", "corbel")):
                h.set(loc(side, y, deep), Piece("pine", cut, q).state())
        for u in range(-width, width + 1):
            for v in range(1, deep + 1):
                pos = loc(u, 3, v)
                if pos in h.roof and h.blocks[pos].partition("[")[0].startswith("yuanxian:quarter_"):
                    h.roof.remove(pos)
                    h.blocks.pop(pos)
                if pos in h.blocks:
                    raise ValueError(("门廊与梁架相交", h.key, pos))
                cut = "drip" if v == deep else "roll_high"
                if v == deep and abs(u) == width:
                    cut = "tip"
                if v == 1 and deep == 3:
                    h.set(pos, h.ware("檐下叠梁", q), cover=True)
                else:
                    h.set(pos, Piece(h.style.tile, cut, q).state(), cover=True)
        for side in (-width + 1, width - 1):
            h.set(loc(side, 2, deep), h.ware(h.style.light, q))
        if width == 3:
            for i in (-2, 2):
                h.set(loc(i, 2, 1), h.ware("出挑托木", q))
        return "门廊"
    for side in (-1, 1):
        u = next((i * side for i in (2, 1) if free(i * side, 1)), None)
        if u is None:
            continue
        hanger = loc(u, 3, 1)
        if hanger not in h.blocks:
            h.set(hanger, h.ware("出挑托木", q))
        else:
            h.blocks[hanger] = h.ware("出挑托木", q)
        h.set(loc(u, 2, 1), h.ware(h.style.light, q))
    if h.family == "shop_house" or h.role in ("market", "apothecary"):
        for i in (-1, 0, 1):
            if free(i, 1) and loc(i, 3, 1) in h.blocks:
                h.set(loc(i, 2, 1), h.ware(LOCAL[h.region].shade, q))
    return "挑檐"


def waist(h, ground, upper):
    """两层同墙处用整道腰檐；退进的围墙交给低厢屋面。"""
    for turn, line in wall_lines(upper):
        for i, p in enumerate(line):
            x, z = frame_point(p, 0, 1, turn)
            if (x, z) in ground or not (0 <= x < h.w and 0 <= z < h.d):
                continue
            y = h.storey - 1
            if (x, y, z) not in h.blocks:
                cut = "rise" if i in (0, len(line) - 1) else "drip"
                h.set((x, y, z), Piece(h.style.tile, cut, turn).state(), cover=True)
            if i % 4 == 0 and (x, y - 1, z) not in h.blocks:
                h.set((x, y - 1, z), h.ware("出挑托木", turn))


def clear_porch_snow(h):
    # 朔仓城的雪坡遮住了客栈北门的上半扇。沿用下扇的朝向、合页和开合状态。
    for (x, y, z), state in h.original.items():
        if y <= 0 or not state.startswith("minecraft:snow"):
            continue
        below = h.blocks.get((x, y - 1, z), "")
        if "_door[" in below and "half=lower" in below:
            h.blocks[x, y, z] = below.replace("half=lower", "half=upper")
        elif not below:
            h.remove((x, y, z))


def exterior(h):
    if h.region == "beiyuan" and h.role == "inn":
        clear_porch_snow(h)
    floors = [footprint(h, level) for level in range(h.levels)]
    strip_roofs(h, floors[1] if h.levels > 1 else set())
    for level, floor in enumerate(floors):
        openings = walls(h, floor, level * h.storey)
        if level == 0:
            h.front, h.face = entrances(h, floor, openings)
    if h.region == "ximo":
        terrace_roofs(h, floors)
    else:
        pitched_rooms(h, floors)
    h.canopy = porch(h, floors[0], h.front, h.face)
    if h.levels > 1:
        waist(h, floors[0], floors[1])
    return floors
