"""六种住户院宅。门、窗、卧具和楼梯按城内实物保留，只在原来的檐下和室内落笔。"""

import json

from tools.architecture_kit import Piece
from tools.province_capitals.regional.v2.common import DIRECTIONS, FACING, rotate

from .briefs import HOMES, LOCAL
from .facades import wall_lines
from .interiors import Floor
from .roofs import Course, boundary, cover, pitch, rect
from .sites import Draft, annex


def courtyards(city, read, wares, resources):
    for site in city["npc_housing"]:
        source = json.loads(resources.read("data/yuanxian/housing/houses/" + site["template"] + ".json"))
        h = homestead(city, site, source, read, wares)
        improve(h)
        yield h


def homestead(city, site, source, read, wares):
    """住户宅门面朝 -Z。以门槛定位，避免偶数边长地块旋转后偏一格。"""
    w, height, d = source["size"]
    u, v, t = source["entry"]
    x, y, z = site["entry"]
    turn = (FACING[site["facing"]] + 2) % 4
    dx, dz = rotate(w // 2 - u, d // 2 - t, turn)
    origin = (x + dx, y - v, z + dz)
    plan = annex(
        site["id"],
        site["name"],
        "courtyard",
        origin,
        (w, d),
        DIRECTIONS[turn],
        family=site["template"],
        entrance=site["entry"],
    )
    h = Draft(city, plan, read, wares, ceiling=height + 3)
    original_bay = {(x, z) for x, y, z, _ in source["blocks"] if y == 5}
    h.porch = {
        (x, z)
        for (x, y, z), state in h.original.items()
        if y == 5 and "_slab[" in state and (x, z) not in original_bay
    }
    h.face = 2
    h.front = (u, t)
    h.floors = sorted({lo for lo, _, _ in ROOMS[h.family].values()})
    h.levels = len(h.floors)
    # 门前交谈点可能在院墙外一格，仍由整城步行检查覆盖。
    h.stands = {p for p in h.stands if 0 <= p[0] < w and 0 <= p[2] < d}
    corners = [h.world(point) for point in ((0, 0, 0), (w - 1, 0, d - 1))]
    xx, _, zz = zip(*corners)
    if site["bounds"] != [min(xx), min(zz), max(xx) + 1, max(zz) + 1]:
        raise ValueError(("院宅地界不符", h.region, h.key, corners, site["bounds"]))
    for assembly in source["assemblies"]:
        for p in assembly["parts"]:
            pos = tuple(p)
            if h.original.get(pos, "").partition("[")[0] != "yuanxian:" + assembly["family"]:
                raise ValueError(("门窗不完整", h.region, h.key, p))
            h.fixtures.add(pos)
    for bed in source["beds"]:
        if "_bed[" not in h.original.get(tuple(bed), ""):
            raise ValueError(("床位不符", h.region, h.key, bed))
    return h


# 图纸用两端都包含的局部坐标。房间记录墙的外边线和层高，瓦面另计出檐；
# 石阶露台居的平顶上有整套桌椅、种植槽和上屋顶的梯口，只处理前房和后面较高的卧房。
ROOMS = {
    "bamboo": {
        "堂屋": (1, 7, (13, 33, 38, 43)),
        "卧房": (1, 7, (4, 16, 12, 29)),
        "厨房": (1, 7, (35, 16, 43, 29)),
    },
    "terrace": {
        "下厅": (1, 7, (14, 22, 34, 39)),
        "厨房": (1, 7, (5, 26, 13, 38)),
        "卧房": (7, 13, (17, 29, 33, 39)),
    },
    "stream": {
        "工坊": (1, 8, (5, 18, 17, 35)),
        "堂屋": (1, 7, (21, 24, 34, 36)),
        "卧房": (1, 7, (38, 23, 47, 35)),
    },
    "pine_gallery": {
        "主屋": (1, 7, (10, 30, 37, 43)),
        "灶房": (1, 7, (3, 12, 12, 27)),
        "书房": (1, 7, (35, 12, 44, 27)),
    },
    "terracotta_longhouse": {
        "下厅": (1, 6, (4, 12, 31, 33)),
        "上厅": (7, 12, (4, 12, 31, 33)),
    },
    "stone_terrace": {
        "厨房": (1, 6, (4, 8, 17, 23)),
        "起居厅": (1, 7, (4, 24, 28, 37)),
        "卧房": (3, 9, (28, 24, 41, 37)),
    },
}

# 檐高、脊向、收山格数、屋檐。挑廊另用单坡，避免截断楼上挑台的通道。
PITCHED = {
    "bamboo": [
        (7, "x", 1, (11, 31, 40, 47)),
        (7, "z", 3, (2, 14, 14, 31)),
        (7, "z", 3, (33, 14, 45, 31)),
        (6, "x", 1, (19, 8, 35, 12)),
    ],
    "terrace": [(7, "z", 2, (3, 24, 15, 40)), (13, "x", 1, (14, 27, 35, 43))],
    "stream": [(8, "z", 3, (3, 16, 19, 38)), (7, "x", 1, (19, 22, 36, 38)), (7, "z", 2, (36, 21, 50, 38))],
    "pine_gallery": [
        (7, "x", 1, (9, 29, 38, 44)),
        (7, "z", 1, (2, 11, 13, 28)),
        (7, "z", 1, (34, 11, 45, 28)),
        (4, "x", 1, (20, 0, 27, 4)),
    ],
    "terracotta_longhouse": [(12, "x", 2, (3, 11, 32, 34))],
    "stone_terrace": [(6, "z", 3, (3, 7, 18, 22)), (9, "z", 1, (27, 23, 42, 38))],
}
SHEDS = {
    "bamboo": [(6, 2, (13, 28, 34, 31)), (6, 3, (13, 15, 16, 28)), (6, 1, (31, 15, 34, 28))],
    "terrace": [(6, 2, (13, 17, 35, 20)), (7, 2, (13, 20, 35, 24)), (12, 2, (14, 24, 34, 27))],
    "stream": [(6, 2, (18, 18, 49, 23)), (6, 1, (18, 23, 20, 33)), (6, 3, (35, 23, 37, 33))],
    "pine_gallery": [(5, 3, (12, 11, 16, 30)), (5, 1, (31, 11, 35, 30)), (5, 2, (13, 27, 34, 30))],
    "terracotta_longhouse": [(5, 2, (7, 7, 28, 11))],
    "stone_terrace": [(5, 2, (18, 20, 27, 22))],
}
FLUES = {
    "pine_gallery": {(4, 19)},
    "terracotta_longhouse": set(rect(5, 25, 6, 26)),
    "stone_terrace": {(5, 20)},
}


def strip(h):
    """仅在原坡面、山墙和披檐的高度拆瓦。露台宅前房的旧铜盖延伸到了平台的下方。"""
    flues = FLUES.get(h.family, set())
    old = {}
    for height, _, _, box in PITCHED[h.family]:
        for p in rect(*box):
            old[p] = min(height, old.get(p, height))

    porches = {p for _, _, box in SHEDS[h.family] for p in rect(*box)}

    # 坡台石木宅的旧前坡横穿二层观景廊。单独识别廊中的旧半砖，保留栏杆、立柱和楼板。
    def was_roof(x, y, z, kind):
        if (x, z) in old and y >= old[x, z]:
            return True
        if (
            y >= 5
            and kind.endswith("_slab")
            and not (h.family == "terrace" and x >= 35 and 22 <= z <= 33 and y <= 6)
        ):
            return True
        if h.family == "pine_gallery":
            section = kind.startswith("yuanxian:housing_details_") or kind.endswith("bricks")
            return (x, z) in porches and y in (5, 6) and section
        if h.family == "terracotta_longhouse":
            return (x, z) in porches and y >= 5
        if h.family == "stone_terrace":
            return kind.startswith("yuanxian:housing_details_") and (
                3 <= x <= 18 and 7 <= z <= 24 and y == 6 or 18 <= x <= 27 and 20 <= z <= 24 and y == 5
            )
        return False

    for pos, state in h.original.items():
        x, y, z = pos
        if (x, z) in flues or pos in h.fixtures:
            continue
        if was_roof(x, y, z, state.partition("[")[0]):
            h.remove(pos, cover=True)


def lean(tiles, box, eave, face):
    points = list(rect(*box))
    edge = max(rotate(x, z, -face)[1] for x, z in points)
    for x, z in points:
        depth = edge - rotate(x, z, -face)[1]
        cut = "drip" if not depth else "roll_high" if depth % 2 else "roll_low"
        tile = Course(eave + depth // 2, cut, face)
        if (x, z) not in tiles or tile.priority > tiles[x, z].priority:
            tiles[x, z] = tile


def tile_roofs(h):
    strip(h)
    flues = FLUES.get(h.family, set())
    # 先接合正房和两厢，再把低廊的一侧收进高檐。廊中每一列只保留最高的一坡。
    main = {}
    walls = {}
    for _, eave, box in ROOMS[h.family].values():
        walls.setdefault(eave, set()).update(boundary(set(rect(*box))))
    for eave, axis, hip, box in PITCHED[h.family]:
        pitch(main.setdefault(eave, {}), box, eave, axis, hip=hip, steep=h.region == "beiyuan")
    covered = set()
    for eave, tiles in sorted(main.items(), reverse=True):
        for p in covered | flues:
            tiles.pop(p, None)
        cover(h, tiles, eave, walls.get(eave, set()))
        covered.update(tiles)
    # 院门旁的地方廊架不挪位置，依照实物确定伸出的格数。
    lower = {}
    for eave, face, box in SHEDS[h.family]:
        lean(lower.setdefault(eave, {}), box, eave, face)
    if h.porch:
        xx, zz = zip(*h.porch)
        lean(lower.setdefault(5, {}), (min(xx), min(zz), max(xx), max(zz)), 5, 2)
    for eave, tiles in sorted(lower.items(), reverse=True):
        for p in covered:
            tiles.pop(p, None)
        cover(h, tiles, eave, open_sides=True)
        covered.update(tiles)
    for x, z in sorted(flues):
        y = max(k for u, k, v in h.original if (u, v) == (x, z))
        if h.family == "pine_gallery":
            # 原图最上面半格是砖烟道的收口。
            h.remove((x, y, z), cover=True)
            y -= 1
        cap = (
            h.ware("出烟帽") if "出烟帽" in h.wares and len(flues) == 1 else Piece("dressed", "coping").state()
        )
        h.set((x, y + 1, z), cap, cover=True)


# 旧院里有两面临庭的实墙没有进光口。补窗只动墙芯，不截原本跨格开合的门窗。
WINDOWS = {
    "bamboo": set(rect(7, 16, 9, 16)) | set(rect(38, 16, 40, 16)),
    "stream": set(rect(6, 18, 7, 18)) | set(rect(45, 23, 46, 23)),
    "terrace": set(rect(17, 22, 19, 22)) | set(rect(30, 22, 32, 22)),
}


def wall_section(h, pos, turn, level, eave, index, length, window):
    x, y, z = pos
    if y == eave - 1:
        return h.ware("栗木梁", turn)
    if window:
        if y in (level + 2, level + 3):
            return Piece("pine", "glazed" if y == level + 2 else "crosslight", turn).state()
        if y in (level + 1, level + 4):
            return h.ware("栗木梁", turn)
    if y == level:
        if h.family == "terracotta_longhouse" and level == 1:
            return "minecraft:red_terracotta"
        return h.ware("青砖墙脚", turn)
    if (x, z) in WINDOWS.get(h.family, ()) and y in (level + 1, level + 2):
        return Piece(h.style.wall, "shutter" if y == level + 1 else "casement", turn).state()
    if index in (0, length - 1):
        return h.ware("栗木方柱")
    if h.region == "ximo":
        return "minecraft:smooth_sandstone"
    if h.region == "moyu":
        return h.ware("漆木板壁", turn)
    return Piece(h.style.wall, "stud" if index % 6 == 0 else "infill", turn).state()


def joinery(h):
    for pos, state in h.original.items():
        if pos in h.before_roof or pos in h.fixtures or pos[1] < 1:
            continue
        if state.startswith("minecraft:stripped_") and "_log[" in state:
            h.blocks[pos] = (
                h.ware("栗木方柱") if "axis=y" in state else h.ware("栗木梁", int("axis=z" in state))
            )

    for lo, hi, room in ROOMS[h.family].values():
        for turn, line in wall_lines(set(rect(*room))):
            for i, (x, z) in enumerate(line):
                # 松廊等三宅的琉璃窗、上下窗槛和墙芯原本烘在同一格模型中。
                # 连同披檐一起拆开的半幅墙头也在此接回，避免上沿漏光。
                window = all(
                    h.original.get((x, k, z), "").startswith("yuanxian:housing_details_")
                    for k in (lo + 2, lo + 3)
                )
                for y in range(lo, hi):
                    pos = x, y, z
                    state = h.original.get(pos, "")
                    if not state or pos in h.fixtures or pos in h.roof:
                        continue
                    if state.startswith("minecraft:stripped_") and pos not in h.before_roof:
                        continue
                    if h.family == "terrace" and "spruce_planks" in state:
                        continue
                    if y == lo and state.startswith("yuanxian:housing_details_"):
                        continue
                    h.blocks[pos] = wall_section(h, pos, turn, lo, hi, i, len(line), window)
                if h.family == "terracotta_longhouse" and lo == 1:
                    h.blocks[x, hi, z] = h.ware("栗木梁", turn)
                for y in range(lo, hi):
                    if (x, y, z) in h.original and (x, y, z) not in h.blocks:
                        raise ValueError(("檐下墙面缺口", h.region, h.key, x, y, z))
    if h.family == "stone_terrace":
        # 露台下的明柱原来偏在格子的一侧。柱脚、柱身与梁头逐根对齐，避开门扇。
        for x in (11, 17, 23, 27):
            for z in (25, 31, 36):
                if (x, 1, z) in h.fixtures or (x, 1, z) not in h.original:
                    continue
                for y in range(1, 7):
                    h.blocks[x, y, z] = h.ware("栗木方柱")


RESIDENTS = {
    "donghuang": {
        "pine_gallery": "caravan",
        "bamboo": "basket",
        "terrace": "letter",
        "terracotta_longhouse": "cloth",
    },
    "lingyue": {"pine_gallery": "book", "bamboo": "fruit", "terrace": "herbs", "stone_terrace": "tea"},
    "beiyuan": {
        "pine_gallery": "winter",
        "terrace": "cooking",
        "stream": "grain",
        "terracotta_longhouse": "cloth",
    },
    "donghai": {
        "pine_gallery": "tea_ware",
        "bamboo": "cloth",
        "stream": "basket",
        "terracotta_longhouse": "wine",
        "stone_terrace": "letter",
    },
    "ximo": {"terrace": "fruit", "terracotta_longhouse": "caravan", "stone_terrace": "potter"},
    "nanjiang": {
        "pine_gallery": "basket",
        "bamboo": "tea",
        "terrace": "cloth",
        "stream": "vegetables",
        "stone_terrace": "fruit",
    },
    "moyu": {"terrace": "sword", "terracotta_longhouse": "iron", "stream": "potter", "stone_terrace": "wine"},
}

NOTES = {
    "bamboo": "廊檐围着竹庭转过两道弯。两厢朝前院各开一扇格窗，卧房和厨房仍从廊下进入。",
    "terrace": "前坡收在二层栏杆外。挑廊可以俯看前院，侧梯仍通往卧房。",
    "stream": "工坊在桥头单独起脊，低廊从桥边一直通到卧房。备料柜贴着工坊侧墙。",
    "pine_gallery": "院门、两厢和主屋用同色瓦。书房临回廊，灶房的砖烟道从瓦面穿出。",
    "terracotta_longhouse": "底层墙脚保留赤陶，主屋和门廊改铺同色瓦。楼梯旁留出过厅，书桌和卧床分设在楼上两间。",
    "stone_terrace": "厨房和卧房各自起坡，中间的露台保留花槽、茶座和屋外石阶。卧房比起居厅高两格。",
}


def arrange(h):
    goods = LOCAL[h.region]
    resident = HOMES[RESIDENTS[h.region][h.family]]
    h.details = [NOTES[h.family], resident.note]
    h.display = resident.display
    floors = {}
    for key, (lo, hi, box) in ROOMS[h.family].items():
        floors[key] = Floor(h, set(rect(*box)), lo, min(5, hi - lo))

    def table(room, x, z):
        f = floors[room]
        if resident.furnish == "stove" or h.region == "beiyuan":
            f.heat((x - 2, z))
        serving = "茶 · 陈列" if resident.display == "白瓷" else "白瓷"
        if not f.desk((x, z), [resident.display, None, serving], narrow=resident.furnish != "tea"):
            raise ValueError(("住户案几缺位", h.region, h.key))

    def store(room, x, z, *items, tall=False):
        f = floors[room]
        if not f.cabinet((x, z), items, shelving=tall):
            raise ValueError(("住户柜架缺位", h.region, h.key, room))

    if h.family == "bamboo":
        table("堂屋", 31, 38)
        store("堂屋", 21, 42, "书 · 陈列", "矮陶盆花", None, tall=True)
        store("堂屋", 30, 42, None, "茶 · 陈列", "白瓷")
        store("卧房", 8, 17, None, "白瓷")
        store("厨房", 39, 17, goods.pantry, None, "青菜竹篓")
    elif h.family == "terrace":
        table("下厅", 30, 29)
        store("下厅", 19, 38, "白瓷", None, goods.cargo, tall=True)
        store("下厅", 33, 33, "茶 · 陈列", None, "矮陶盆花")
        store("厨房", 8, 27, goods.pantry, "青菜竹篓")
        store("卧房", 31, 38, None, "矮陶盆花")
        floors["卧房"].desk((28, 34), ["书 · 陈列", None], narrow=True)
    elif h.family == "stream":
        table("工坊", 12, 21)
        store("工坊", 6, 29, None, goods.cargo, goods.pantry, tall=True)
        store("工坊", 16, 20, goods.counter, None)
        store("堂屋", 30, 35, "茶 · 陈列", "白瓷", None)
        store("卧房", 39, 27, "书 · 陈列", None)
    elif h.family == "pine_gallery":
        table("主屋", 22, 40)
        store("主屋", 22, 42, None, "书 · 陈列", "茶 · 陈列", tall=True)
        store("主屋", 36, 36, None, "矮陶盆花", "白瓷")
        store("灶房", 5, 13, goods.pantry, "青菜竹篓")
        store("书房", 36, 24, "书 · 陈列", None, "白瓷")
        floors["书房"].niche((41, 13), book=True)
    elif h.family == "terracotta_longhouse":
        table("下厅", 21, 20)
        store("下厅", 5, 20, goods.pantry, "青菜竹篓", None)
        store("下厅", 15, 18, "矮陶盆花", None, "书 · 陈列", tall=True)
        store("上厅", 5, 29, "书 · 陈列", "矮陶盆花", None)
        store("上厅", 22, 32, "茶 · 陈列", None, "白瓷")
        floors["上厅"].niche((22, 13), book=True)
    else:
        table("起居厅", 17, 27)
        store("起居厅", 24, 36, None, "白瓷", "茶 · 陈列")
        store("起居厅", 8, 25, goods.cargo, None, "矮陶盆花", tall=True)
        store("厨房", 5, 11, goods.pantry, None, "青菜竹篓")
        store("卧房", 33, 36, "矮陶盆花", None)
        floors["卧房"].niche((40, 35), book=True)
    for f in floors.values():
        has_lamp = any(
            h.original.get((x, y, z), "").startswith("minecraft:lantern[")
            for x, z in f.inner
            for y in range(f.y + 2, f.y + f.height)
        )
        if not has_lamp:
            f.light(f.inner - f.stairs)
    if not h.has_display(h.display):
        raise ValueError(("院宅缺住户陈设", h.region, h.key))


def improve(h):
    tile_roofs(h)
    joinery(h)
    arrange(h)
