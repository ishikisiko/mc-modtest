"""单栋预览的资源和机位。屋内视点在新旧两版都能站人的位置，镜头避开实墙。"""

from collections import Counter
from copy import copy
from math import hypot

from tools.architecture_kit.catalogue import FACINGS, STOCK
from tools.equipment.mesh import read_obj
from tools.residence_study.models import Models
from tools.wilderness_landmarks.preview import rotate

from ..renovation.houses.branches import ROOMS as BRANCH_ROOMS
from ..renovation.houses.branches import USE, levels
from ..renovation.houses.briefs import NORTH, household
from ..renovation.houses.homesteads import ROOMS
from ..renovation.houses.roofs import boundary, footprint, rect
from ..renovation.houses.sites import ROLES, annex


class HouseModels(Models):
    def put(self, text, neighbours):
        # 城内的栅栏已写明与柱、门相接的方向。裁出单栋后，不能只靠相邻同类栅栏重算。
        block, _, fields = text.rstrip("]").partition("[")
        if not block.endswith("_fence") or not fields:
            return super().put(text, neighbours)
        links = dict(v.split("=", 1) for v in fields.split(","))

        def connection(side):
            if side not in links:
                return neighbours(side)
            return block if links[side] == "true" else ""

        return super().put(text, connection)

    def sign(self, block, state):
        if not block.endswith("_wall_sign"):
            return super().sign(block, state)
        wood = block.split(":")[1].removesuffix("_wall_sign")
        key = self.texture("minecraft:block/" + wood + "_planks")
        return self.box((0.03, 0.25, 0.89), (0.97, 0.75, 1), key, -90 * FACINGS.index(state["facing"]))

    def specs(self, block, state):
        if block.endswith("_fence_gate"):
            state = {"in_wall": "false", **state}
        return super().specs(block, state)

    def bake(self, desc, spec, tint):
        if desc.get("loader") != "neoforge:obj":
            return super().bake(desc, spec, tint)
        path = "assets/" + desc["model"].replace(":", "/", 1)
        faces = read_obj(self.res.read(path), self.res.read(path.removesuffix(".obj") + ".mtl"))
        result = []
        for face in faces:
            points = [rotate([k / 16 for k in p], "y", -spec.get("y", 0)) for p in face["points"]]
            uv = list(face["uv"])
            if len(points) == 3:
                points.append(points[-1])
                uv.append(uv[-1])
            result.append((points, uv, self.texture(face["texture"]), -1, False))
        return result


def interior(h, level=0):
    if h.role == "stable":
        return [[5.5, 1.62, 9.5], [13.5, 1.48, 5.5]]
    if h.key == "qianji":
        x, _ = h.front
        return [[x + 0.5, 1.62, 5.5], [x - 3.5, 1.1, 2.5]]
    y = h.floors[level] if hasattr(h, "floors") else level * h.storey
    if h.plan.get("roof"):
        floor = footprint(h, level)
        room = floor - boundary(floor)
    elif h.role == "courtyard":
        room = set()
        for lo, _, box in ROOMS[h.family].values():
            if lo == y:
                floor = set(rect(*box))
                room.update(floor - boundary(floor))
    else:
        room = {(x, z) for (x, k, z) in h.blocks if k == -1}

    def free(u, v):
        return (
            (u, v) in room
            and (u, y - 1, v) in h.blocks
            and all((u, k, v) not in b for k in (y, y + 1) for b in (h.blocks, h.original))
        )

    # 从门边看卧房，床铺、新柜和过道能同时入镜。
    if h.role == "courtyard" and level == 1:
        a, b, x, z = {
            "terrace": (31, 31, 26, 35),
            "terracotta_longhouse": (12, 25, 8, 29),
            "stone_terrace": (31, 29, 35, 34),
        }[h.family]
        if free(a, b):
            return [[a + 0.5, y + 1.62, b + 0.5], [x + 0.5, y + 0.84, z + 0.5]]
    options = sorted(p for p in room if free(*p))
    objects = {(x, z) for x, k, z in h.furnishings if k == y and (x, z) in room}
    # 住户的主要陈设优先入镜。暖亭要看得到炉火，雪楼则各拍自己的值守用具。
    focus = set()
    if h.role in ("house", "courtyard"):
        display = household(h).display if h.role == "house" else h.display
        samples = {h.ware(display, q) for q in range(4)}
        focus = {(x, z) for x, z in objects if h.blocks.get((x, y + 1, z)) in samples}
        if h.role == "courtyard" and not focus:
            focus = {(x, z) for x, z in objects if (x, y + 1, z) in h.furnishings}
    elif h.role == "qianji":
        focus = {(x, z) for x, z in objects if (x, y + 1, z) in h.furnishings}
    elif h.role == "waystone":
        focus = {(x, z) for x, z in objects if h.blocks[x, y, z].startswith("yuanxian:building_stove[")}
    elif h.role == "tower":
        focus = {(x, z) for x, z in objects if (x, y + 1, z) in h.furnishings}
    if not options or not objects:
        raise ValueError(("没有室内取景点", h.name, level))
    scored = []
    for a, b in options:
        margin = sum(free(a + i, b + j) for i in (-1, 0, 1) for j in (-1, 0, 1))
        for x, z in sorted(objects):
            distance = hypot(x - a, z - b)
            if not 2 <= distance <= 8.5:
                continue
            diagonal = min(abs(x - a), abs(z - b)) / distance
            score = margin * 0.65 + diagonal * 2 - abs(distance - 5.8) * 0.6
            if (x, z) in focus:
                score += 3
            # 避开近处侧边的高柜。斜看一组桌椅时，两侧也应留出视野。
            for sign in (-1, 1):
                px = round(a + ((x - a) * 1.35 + sign * (z - b)) / distance)
                pz = round(b + ((z - b) * 1.35 - sign * (x - a)) / distance)
                if (px, y + 1, pz) in h.blocks:
                    score -= 2
            scored.append((-score, a, b, x, z))
    for _, a, b, x, z in sorted(scored):
        blocked = False
        for i in range(1, 16):
            px = round(a + (x - a) * i / 16)
            pz = round(b + (z - b) * i / 16)
            if (px, pz) == (x, z):
                break
            if h.role == "courtyard" and i < 10 and (px, y, pz) in h.blocks:
                blocked = True
                break
            if (px, y + 1, pz) in h.blocks or (px, y + 1, pz) in h.original or (px, pz) not in room:
                blocked = True
                break
        if not blocked:
            return [[a + 0.5, y + 1.62, b + 0.5], [x + 0.5, y + 0.99, z + 0.5]]
    a, b = options[0]
    x, z = max(sorted(objects), key=lambda p: hypot(p[0] - a, p[1] - b))
    return [[a + 0.5, y + 1.62, b + 0.5], [x + 0.5, y + 0.82, z + 0.5]]


def display_name(h):
    # 北原西市有三处巷宅 1 和三处巷宅 2。保留原门牌，用屋内陈设区分同名住户。
    if h.region != "beiyuan" or h.name not in ("西市暖院坊·巷宅1", "西市暖院坊·巷宅2"):
        return h.name
    hints = {
        "tea": "茶座",
        "sweets": "饴糖",
        "cloth": "裁衣",
        "book": "书案",
        "winter": "炭炉",
        "tea_ware": "白瓷",
    }
    return f"{h.name}（{hints[NORTH[h.key]]}）"


def caption(h):
    if h.details:
        return "".join(h.details)
    if h.role == "house":
        family = {
            "shop_house": "前铺靠街，后屋留作起居。",
            "lane_house": "床边保留走道，小件家具尽量靠墙。",
            "row_pair": "两户共用一道屋脊，隔墙上的过门保持畅通。",
            "l_court": "两翼的屋脊在转角相接，内院的门廊朝向巷口。",
            "u_court": "长短两厢围着前院，中间留出进正屋的通道。",
            "stilt_longhouse": "沿长边出檐，楼下待客，卧房在上层。",
            "terrace_house": "两排屋面顺着高台错开，屋内从侧厅通往卧房。",
        }[h.family]
        return family + household(h).note
    text = {
        "inn": "客堂里摆下成组的桌椅。楼上保留客房隔墙，沿过道逐间布置床榻和矮柜。",
        "warehouse": "货柜之间留出搬运货物的过道，账桌靠边摆放。",
        "apothecary": "药柜沿墙排列，分药案和候诊席之间留出通向酿造台的路。",
        "guide": "书柜靠后，讲台前留出问路的位置，旁边设一张歇脚凳。",
        "market": "柱间留出敞口，长柜按当地货物分组陈列，柜与柜之间可以穿行。",
        "smith": "保留原来的炉台、水池和打铁位置，在另一侧增设试装案和成品柜。",
    }[h.role]
    if h.region == "ximo":
        return "砂岩平顶沿边收口，台上加了遮阳的瓦棚。" + text
    if h.role == "smith":
        return "正脊上加开两面通风的气楼。" + text
    return text


def original_roof(h, names):
    if h.role == "courtyard":
        return {
            "pine_gallery": "深板岩瓦",
            "terracotta_longhouse": "深色橡木屋面",
            "stone_terrace": "铜瓦和砂岩露台",
            "bamboo": "旧式坡瓦和深板岩台阶",
            "terrace": "深色橡木和深板岩台阶",
            "stream": "旧式坡瓦和深板岩台阶",
        }[h.family]
    kinds = Counter(h.original[p].partition("[")[0] for p in sorted(h.before_roof))
    stairs = [kind for kind, _ in kinds.most_common() if kind.endswith("_stairs")]
    materials = stairs or [kinds.most_common(1)[0][0]]
    return "、".join(names["block." + kind.replace(":", ".")] for kind in materials)


def check_stacks(models, h, counts):
    """实际模型可能没有占满一格，用上下两件陈设的顶点高度核查接缝。"""
    indices = {models.states[index][0]: index for index in counts}
    heights = {}
    for x, y, z in h.furnishings:
        below = (x, y - 1, z)
        if below not in h.furnishings:
            continue
        upper = h.blocks[x, y, z]
        lower = h.blocks[below]
        for state in (upper, lower):
            if state not in heights:
                faces = models.palette[indices[state]][0]
                values = [p[1] for points, *_ in faces for p in points]
                heights[state] = min(values), max(values)
        if 1 + heights[upper][0] - heights[lower][1] > 1e-6:
            raise ValueError(("柜面与摆件之间有空隙", h.region, h.key, (x, y, z), lower, upper))


def sheet(models, h):
    def scene(blocks, roof):
        # 关匾从街坊跨格页表读取，整城视图显示它；独立模型只取本栋的实体。
        blocks = {p: s for p, s in blocks.items() if not s.startswith("yuanxian:capital_street_")}
        return models.scene(blocks, roof)

    before, _ = scene(h.original, h.before_roof)
    after, counts = scene(h.blocks, h.roof)
    check_stacks(models, h, counts)
    heights = [max(p[1] for p in blocks) for blocks in (h.original, h.blocks)]
    entry = getattr(h, "front", (h.entry[0], h.entry[2]))
    levels = getattr(h, "floors", [n * h.storey for n in range(h.levels)])
    return {
        "id": h.key,
        "name": display_name(h),
        "region": h.region,
        "role": h.role,
        "category": ROLES[h.role],
        "size": [h.w, h.d],
        "position": h.plan["position"],
        "turn": h.turn,
        "entry": entry,
        "face": getattr(h, "face", 0),
        "heights": heights,
        "levels": h.levels,
        "floors": levels,
        "uses": getattr(h, "uses", []),
        "before": before,
        "after": after,
        "notes": caption(h),
        "material": STOCK[h.style.tile].name,
        "originalMaterial": original_roof(h, models.names),
        "rooms": [interior(h, i) for i in range(h.levels)],
        "furniture": len(h.furnishings),
        "changes": sum(1 for _ in h.changes()),
    }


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
        (use, USE[k][2])
        for (_, _, _, use), k in zip(levels(room), BRANCH_ROOMS[h.region][room["id"]], strict=True)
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
