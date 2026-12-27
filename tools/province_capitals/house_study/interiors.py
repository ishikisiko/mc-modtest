"""室内家具按实墙、门扇、梯井和岗位选位。桌椅或连柜要整组放下，保留原来连通的空地。"""

import itertools
from collections import deque

from tools.architecture_kit import Piece
from tools.province_capitals.regional.v2.buildings import adjacent
from tools.province_capitals.regional.v2.common import rotate, rotated_state

from .briefs import LOCAL, household
from .facades import frame_point
from .roofs import boundary, rect

ACCESS = (
    "_bed",
    "barrel",
    "crafting_table",
    "furnace",
    "lectern",
    "brewing_stand",
    "anvil",
    "smithing_table",
    "cauldron",
    "heating_kiln",
    "assembly_table",
    "forging_table",
    "forging_anvil",
    "quenching_trough",
    "grindstone",
)


def flood(walk, start):
    queue = deque([start])
    seen = {start}
    while queue:
        for p in adjacent(queue.popleft()):
            if p in walk and p not in seen:
                queue.append(p)
                seen.add(p)
    return seen


def groups(walk):
    left = set(walk)
    while left:
        connected = flood(left, min(left))
        left.difference_update(connected)
        yield connected


def walk_through(state):
    return not state or "_door[" in state


def room_cells(h, level):
    bounds = [v["bounds_cells"] for v in h.plan["volumes"] if v["stories"] > level]
    pieces = [set(rect(*box)) for box in bounds]
    # 交接间分给主屋；两翼都按自己剩下的进深布置，避免在同一处叠桌。
    assigned = set()
    for wing in sorted(pieces, key=len, reverse=True):
        yield wing - assigned
        assigned.update(wing)


class Floor:
    def __init__(self, h, floor, y, height):
        self.h = h
        self.y = y
        self.height = height
        self.floor = floor
        self.inner = floor - boundary(floor)
        blocked = set()
        fixed = set()
        doors = set()
        stairs = set()
        self.reserved = {(x, z) for x, b, z in h.stands if b == y}

        for x, z in floor:
            tile = h.blocks.get((x, y, z), "")
            if "_door[" in tile:
                doors.add((x, z))
            if tile.partition("[")[0].endswith(ACCESS):
                fixed.add((x, z))
            if any("_stairs[" in h.blocks.get((x, k, z), "") for k in range(max(0, y - 1), y + height)):
                stairs.add((x, z))
            below = h.blocks.get((x, y - 1, z), "")
            if (
                not below
                or "water[" in below
                or not walk_through(tile)
                or not walk_through(h.blocks.get((x, y + 1, z)))
            ):
                blocked.add((x, z))

        walk = floor - blocked
        self.stairs = stairs
        self.paths = list(groups(walk))
        self.neighbours = []
        for p in fixed | stairs:
            choices = set(adjacent(p)) & walk
            if choices:
                self.neighbours.append(choices)
        # 首阶、最后一级和门扇后面都留出站人的位置。
        for p in doors | (walk - self.inner) | stairs:
            self.reserved.update(adjacent(p))
            self.reserved.add(p)
        self.empty = (self.inner & walk) - self.reserved
        self.empty.difference_update(doors)
        self.placed = set()
        self.space = set(self.inner)

    def admits(self, cells):
        if any(not (choices - cells) for choices in self.neighbours):
            return False
        for group in self.paths:
            if cells.isdisjoint(group):
                continue
            left = group - cells
            if not left or flood(left, next(iter(left))) != left:
                return False
        return True

    def focus(self, space):
        self.space = space & self.inner

    def fit(self, pattern, target, *, wall=False, turns=(0, 1, 2, 3)):
        """以家具正面为 +Z，优先靠指定的墙或案边，使用整格走道验算。"""
        if not self.space:
            return False
        base = {(a, b) for a, k, b in pattern if k == 0}
        tx, tz = target
        possible = self.empty & self.space
        candidates = []
        for q in turns:
            shape = [rotate(a, b, q) for a, b in sorted(base)]
            for x, z in possible:
                if not all((x + u, z + v) in possible for u, v in shape):
                    continue
                if wall and frame_point((x, z), 0, -1, q) in self.inner:
                    continue
                cost = (x - tx) ** 2 + (z - tz) ** 2
                candidates.append((cost, turns.index(q), x, z, q))
        for _, _, x, z, q in sorted(candidates):
            cells = {frame_point((x, z), a, b, q) for a, b in base}
            block_list = []
            for (a, k, b), state in pattern.items():
                u, v = frame_point((x, z), a, b, q)
                pos = u, self.y + k, v
                if pos in self.h.blocks:
                    break
                block_list.append((pos, rotated_state(state, q)))
            else:
                if not self.admits(cells):
                    continue
                for pos, state in block_list:
                    self.h.set(pos, state, decor=True)
                self.placed.update(cells)
                self.empty.difference_update(cells)
                for group in self.paths:
                    group.difference_update(cells)
                for choices in self.neighbours:
                    choices.difference_update(cells)
                return True
        return False

    def cabinet(self, target, goods, *, shelving=False, wall=True):
        wood = self.h.style.wood
        pattern = {}
        for n, item in enumerate(goods):
            u = n - len(goods) // 2
            pattern[u, 0, 0] = Piece(wood, "cabinet").state()
            if shelving:
                pattern[u, 1, 0] = Piece(wood, "shelf").state()
            if item:
                pattern[u, 1 + int(shelving), 0] = self.h.ware(item)
        return self.fit(pattern, target, wall=wall)

    def desk(self, target, goods, *, narrow=False):
        wood = self.h.style.wood
        pattern = {}
        # 街铺的摆件从格底起形。选用通高的陈列案，案面才会贴住书册和茶碗的底面。
        for i, item in enumerate(goods):
            x = i - len(goods) // 2
            pattern[x, 0, 0] = self.h.ware("案 · 陈列")
            if item:
                pattern[x, 1, 0] = self.h.ware(item)
        if narrow:
            pattern[0, 0, 1] = Piece(wood, "chair", 2).state()
        else:
            for d in (-1, 1):
                for x in (-1, 1):
                    pattern[x, 0, d] = Piece(wood, "chair", 2 if d > 0 else 0).state()
        return self.fit(pattern, target)

    def niche(self, target, *, book=False):
        return self.fit(
            {
                (0, 0, 0): Piece(self.h.style.wood, "reading" if book else "low").state(),
                (0, 0, 1): Piece("indigo" if book else "burgundy", "pad", 2).state(),
            },
            target,
            wall=True,
        )

    def couch(self, target):
        return self.fit(
            {(0, 0, 0): Piece("felt", "bolster").state(), (0, 0, 1): Piece("felt", "blanket").state()},
            target,
            wall=True,
        )

    def tea(self, target):
        return self.fit(
            {
                (0, 0, 0): Piece("oak", "table").state(),
                (0, 0, -1): Piece("cedar", "bench").state(),
                (0, 0, 1): Piece("cedar", "bench").state(),
            },
            target,
        )

    def heat(self, target):
        return self.fit(
            {(0, 0, 0): Piece("stove", "stove").state(), (1, 0, 0): Piece("logs", "logs").state()},
            target,
            wall=True,
        )

    def light(self, space):
        # 贴着横梁吊灯。光源和垂绳都在同一格内，下面至少两格净空。
        if not space:
            return
        x0, z0, x1, z1 = limits(space)
        y = self.y + self.height - 1
        for x, z in sorted(space, key=lambda p: ((2 * p[0] - x0 - x1) ** 2 + (2 * p[1] - z0 - z1) ** 2, p)):
            if (x, z) not in self.inner or (x, z) in self.reserved or (x, z) in self.placed:
                continue
            if any((x, y - j, z) in self.h.blocks for j in range(4)):
                continue
            if (x, y + 1, z) not in self.h.blocks:
                # 横跨当前开间的檩木，不能穿到相邻房间或楼梯井。
                ends = []
                for sign in (-1, 1):
                    wall = x
                    while (wall, z) in self.inner and (wall, y, z) not in self.h.blocks:
                        wall += sign
                    ends.append(wall)
                if not all((u, y, z) in self.h.blocks for u in ends):
                    continue
                for u in range(ends[0] + 1, ends[1]):
                    cut = "lintel" if u == x else "beam"
                    self.h.set((u, y, z), Piece("pine", cut).state(), cover=True)
                y -= 1
            self.h.set((x, y, z), Piece("lantern", "lamp").state(), decor=True)
            return


def limits(cells):
    x, z = zip(*cells)
    return min(x), min(z), max(x), max(z)


def living(f, order):
    a, b, c, d = limits(f.space)
    center = (a + c) // 2, (b + d) // 2
    large = len(f.space) >= 23
    slot = order.furnish
    if f.h.family == "shop_house" and not f.y:
        f.cabinet((a + 1, d - 1), [order.display, None, "书 · 陈列"], wall=False)
    if slot == "stove" or f.h.region == "beiyuan":
        f.heat((c, b))
    if slot in ("desk", "library"):
        if large:
            f.desk((c - 1, b + 1), [order.display, None, "书 · 陈列"], narrow=True)
        f.niche((a, d), book=True)
    if slot == "tools" and large:
        # 锻锤挂板需要实墙，住宅柜后常是低窗。这里平放刀具和修整用料。
        f.cabinet((a + 1, b), ["刀 · 陈列", "炭 · 陈列", order.display])
    if slot in ("supply", "dispensary"):
        f.cabinet((c - 1, b), [order.display, "白瓷"] if large else [order.display])
    if large and slot == "tea":
        f.desk(center, ["白瓷", order.display, "茶 · 陈列"])
    if len(f.placed & f.space) < 4:
        f.tea(center)
    if large and len(f.placed & f.space) < 8:
        f.cabinet((c, d), ["书 · 陈列", None], shelving=slot == "library")
    if len(f.placed & f.space) < 2:
        f.niche((a, b), book=slot in ("desk", "library"))
    # 小巷宅中，柜面或靠窗的案几也应看得出这户人家在做什么。
    if not f.h.has_display(order.display):
        f.cabinet((a, d), [order.display])
    if not f.placed:
        f.cabinet((c, d), [order.display], wall=False)


def intervals(low, high, span):
    count = max(1, (high - low + 1) // span)
    return [round(low + (high - low) * (i + 0.5) / count) for i in range(count)]


def guest_rooms(f):
    """沿实际隔墙分间。已有双格床原位保留，空房间补榻、矮案和枕边柜。"""
    a, b, c, d = limits(f.inner)
    along = c - a > d - b
    splits = [row["door"][0 if along else 2] for row in f.h.plan["guest_room_partitions"] if row["level"] == 1]
    low, high = (a, c) if along else (b, d)
    walls = [low - 1, *sorted(splits), high + 1]
    for start, end in itertools.pairwise(walls):
        f.focus({p for p in f.inner if start < p[int(not along)] < end})
        if not f.space:
            continue
        x, z, u, v = limits(f.space)
        if not any((i, k) in f.space and "_bed[" in s for (i, y, k), s in f.h.blocks.items() if y == f.y):
            f.couch((x + 1, z))
        f.cabinet((x, z), ["白瓷"])
        if len(f.space) > 20:
            f.niche((u, z), book=True)
        if len(f.space) > 36:
            f.tea(((x + u) // 2, (z + v) // 2))
        f.light(f.space)


def public_room(f, room, n):
    h = f.h
    local = LOCAL[h.region]
    f.focus(room)
    if not f.space:
        return
    a, b, c, d = limits(f.space)
    cx, cz = (a + c) // 2, (b + d) // 2
    if h.role == "guide":
        f.cabinet((a + 1, b), ["书 · 陈列", None], shelving=True)
        f.niche((c, b), book=True)
        f.fit({(0, 0, 0): Piece("cedar", "bench").state()}, (c, d), wall=True)
    elif h.role == "inn":
        if n:
            f.cabinet((a + 1, b), (local.pantry, "酒坛", "青菜竹篓"))
            f.cabinet((c - 1, d), ("白瓷", "茶 · 陈列", "酒坛"))
        else:
            f.cabinet((c - 3, b + 1), ("书 · 陈列", None, "纸 · 陈列"), wall=False)
            f.cabinet((a + 2, b), (None, "酒坛", None), shelving=True)
        meals = [("面 · 陈列", None, "茶 · 陈列"), ("白瓷", "酒坛", None), (local.pantry, None, "白瓷")]
        for i, x in enumerate(intervals(a, c, 6)):
            for j, z in enumerate(intervals(b, d, 6)):
                order = (i + j + n) % 4
                if order == 3 or not f.desk((x, z), meals[order]):
                    f.tea((x, z))
        if h.region == "beiyuan":
            f.heat((a, d))
    elif h.role == "market":
        rows = (local.counter, local.pantry, local.cargo, "白瓷")
        for x in intervals(a, c, 6):
            for z in intervals(b, d, 6):
                i = (x + z + n) % len(rows)
                f.cabinet((x, z), [rows[i], None, rows[i - 1]], wall=False)
        for x in intervals(a, c, 7):
            f.cabinet((x, b), [None, "书 · 陈列", None], shelving=True)
        f.niche((a, d), book=True)
    elif h.role == "apothecary":
        # 药柜沿背墙，前方是分药长案和两人候诊席；酿造台留给原来的药师。
        for x in intervals(a, c, 5):
            f.cabinet((x, b), [None, local.medicine, None], shelving=True)
        for z in intervals(b, d, 6):
            f.cabinet((a, z), ["白瓷", local.medicine, "陶 · 陈列"])
        f.cabinet((cx, cz), [local.medicine, "书 · 陈列", None, "白瓷", local.medicine], wall=False)
        f.desk((c - 3, d - 3), ("白瓷", "纸 · 陈列", None), narrow=True)
        f.tea((a + 3, d - 2))
        if n:
            f.niche((c, b), book=True)
    elif h.role == "smith":
        # 锻造台、烧锭窑、淬火槽及水池已经由铁作院布置。试装和成品展示放到对面。
        f.cabinet((a + 2, d), ("刀 · 陈列", "剑 · 陈列", "备料锭"))
        f.desk((cx, cz), ("备料锭", None, "刀 · 陈列"), narrow=True)
        f.cabinet((c, d), ("矿料箱", "炭 · 陈列"))
        if len(f.space) > 100:
            f.tea((a + 3, d - 3))
    elif h.role == "warehouse":
        cargo = local.cargo
        if h.region == "donghai":
            cargo = "鱼 · 陈列" if h.key == "warehouse_south" else "稻谷竹篓"
        for x in intervals(a, c, 5):
            for z in intervals(b, d, 5):
                f.cabinet((x, z), [cargo, local.pantry, cargo], wall=False)
        f.desk((c - 1, d - 2), ("书 · 陈列", None, "纸 · 陈列"), narrow=True)
    f.light(f.space)


def furnish(h, floors):
    for level, floor in enumerate(floors):
        f = Floor(h, floor, level * h.storey, h.height)
        if h.role == "inn" and level:
            guest_rooms(f)
        else:
            for i, space in enumerate(room_cells(h, level)):
                if h.role == "house":
                    f.focus(space)
                    if f.space:
                        if i and h.family in ("row_pair", "l_court", "u_court"):
                            a, b, c, d = limits(f.space)
                            f.niche((a, d), book=True)
                            f.cabinet((c, b), ["白瓷", "书 · 陈列"])
                            if len(f.space) > 22:
                                f.tea(((a + c) // 2, (b + d) // 2))
                        else:
                            living(f, household(h))
                        f.light(f.space)
                else:
                    public_room(f, space, i)
        if not f.placed:
            raise ValueError(("楼层未布置", h.name, level))
