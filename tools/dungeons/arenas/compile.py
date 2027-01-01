"""编译场地的实占列、接坡权重和可以原样收回的局部战斗变化。"""

from __future__ import annotations

import copy
import gzip
import hashlib
import json
import math
from collections import defaultdict
from dataclasses import dataclass

from tools.tianheng.components import DATA, encode

from .. import AUTHOR, components
from ..geometry import PALETTE, noise, octdist
from . import boxing, ferry, garden, ice, island, wharf
from .common import ACTIVE, REST

PLACES = {
    "ridge": (boxing, boxing.Y),
    "salt": (garden, garden.Y),
    "shore": (wharf, wharf.SEA),
    "lake": (ice, ice.Y),
    "rift": (ferry, ferry.Y),
    "fen": (island, island.Y),
}
WHOLE = {
    "bank_grass": "short_grass",
    "bank_fern": "fern",
    "rush_bottom": "tall_grass[half=lower]",
    "rush_top": "tall_grass[half=upper]",
    "oasis": "water",
    "tidal": "water",
    "ice": "packed_ice",
    "glacier": "blue_ice",
    "snow": "snow_block",
    "drift": "snow_block",
    "gneiss": "andesite",
    "charrock": "tuff",
    "basanite": "smooth_basalt",
    "reef": "andesite",
    "ironstone": "terracotta",
    "clay": "orange_terracotta",
    "peach": "white_terracotta",
    "moon_water": "prismarine_slab[type=bottom,waterlogged=true]",
    "pool_lily": "lily_pad",
    "pear_flower": "oxeye_daisy",
}


@dataclass
class Drawing:
    site: dict
    surface: dict
    original: dict
    changed: dict

    def catalogue(self, bank, roles):
        for grid in (self.original, self.changed):
            for value in grid.values():
                if isinstance(value, str):
                    if value not in WHOLE and value not in components.NATURAL:
                        roles.add(value)
                else:
                    bank.add(value[0])


def emboss(g):
    """地面嵌铜和莲纹厚一像素。沿线离散的铜条必须能走过，不参与碰撞。"""
    for part in g.parts:
        if len(part) != 9 or part[2] != part[5] or part[7] > 0.075:
            yield part
            continue
        flags, x, y, z, u, _, v, _, width = part
        n = max(1, math.ceil(max(abs(u - x), abs(v - z)) * 4))
        for i in range(n):
            t = (i + 0.5) / n
            yield (
                flags,
                x + (u - x) * t,
                math.floor(y) + 0.002,
                z + (v - z) * t,
                abs(u - x) / n + width,
                0.056,
                abs(v - z) / n + width,
            )


def cells(g, y0, hidden):
    layer = copy.copy(g)
    layer.cells = g.cells.copy()
    layer.parts = [p for p in emboss(g) if not p[0] & hidden]
    models = components.profiles(layer)
    result = {(x, y - y0, z): value for (x, y, z), value in models.items()}
    for y, z, x in zip(*layer.cells.nonzero(), strict=True):
        key = (int(x + g.x0), int(y - y0), int(z + g.z0))
        result[key] = PALETTE[layer.cells[y, z, x] & 255][0]
    return result


def floor(kind, x, z):
    """返回施工基面（脚底坐标）。地表以外的列不参与施工，水岸和桥面各有独立的边界。"""
    if kind == "ridge":
        if octdist(x, z + 3) <= 11.5 or -21 <= x <= -9 and -1 <= z <= 10:
            return -2
        if abs(x) <= 4 and -37 <= z <= -15:
            return -3
        if -9 <= x <= 9 and 13 < z <= 23:
            return round(-2 + max(0, z - 15) * 0.86)
    if kind == "salt":
        if -30 <= x <= 30 and -27 <= z <= 20:
            return 0
        if 0 <= x <= 7 and -39 <= z < -27:
            return 0
    if kind == "shore":
        if octdist(0.79 * x, z + 23) <= 9.3:
            return 2
        if -36 <= x <= 23 and -17 <= z <= 26 and octdist(0.74 * (x + 6), z - 4) < 27:
            return max(-5, min(0, round((-z - 16) * 0.68 + noise(x, z, 5, 42))))
    if kind == "lake" and (math.hypot(0.85 * x, z) < 28 + noise(x, z, 7) * 2 or abs(x) <= 7 and -41 <= z <= -19):
        return 0
    if kind == "rift":
        if -23 <= x <= 22 and -20 <= z <= 28:
            return 0
        if abs(x) <= 11 and -54 <= z <= -50:
            return 0
        if -35 <= x <= 34 and -23 <= z <= 30:
            return ferry.bank(x, z)
        if abs(x) <= 9 + round(2 * noise(x, z, 5)) and -50 < z < -20:
            return -min(ferry.CHANNEL_DEPTH + round(2 * noise(x, z, 4)), 2 * min(-20 - z, 50 + z))
    if kind == "fen":
        if island.on_bank(x, z):
            return 0
        if abs(x) <= 3 and -42 <= z <= -24:
            return -3 if -40 < z < -26 else 0
    return None


def core(g, spec, y0, points):
    kind = spec["landform"]
    grade = {}
    for z in range(g.z0, g.z1 + 1):
        for x in range(g.x0, g.x1 + 1):
            height = floor(kind, x, z)
            if height is not None:
                grade[x, z] = height
    if "flat" in spec:
        x0, x1, z0, z1 = spec["flat"]
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                grade[x, z] = 0
    for x, y, z in points:
        # 杆件底下沿用甲板、渡桥或洲岸所处的实际地面。
        base = {"ridge": -2, "salt": 0, "lake": 0, "fen": -1, "shore": -4, "rift": 0}[kind]
        grade.setdefault((x, z), base)
    if kind == "lake":
        for z, x in zip(*g.terrain.nonzero(), strict=True):
            grade[int(x + g.x0), int(z + g.z0)] = int(g.terrain[z, x]) - y0
    return grade


def skirt(grade, rim):
    """让岸线顺着建筑外轮廓接回当地地面，入口小路不把两侧大片土地一起削平。"""
    result = {p: (y, 0) for p, y in grade.items()}
    edge = set(result)
    for distance in range(1, rim + 1):
        new = defaultdict(list)
        for x, z in sorted(edge):
            for u in range(x - 1, x + 2):
                for v in range(z - 1, z + 2):
                    if (u, v) not in result:
                        new[u, v].append(result[x, z][0])
        edge = set(new)
        for p, levels in new.items():
            result[p] = round(sum(levels) / len(levels)), distance
    return result


def shape(spec, original, changed):
    """编译时查碰撞，与游戏内同用构件的碰撞箱，不能只查整格方块。"""
    flat = spec.get("flat")
    if flat:
        x0, x1, z0, z1 = flat
        for grid in (original, changed):
            for (x, y, z), value in grid.items():
                if (
                    y >= 0
                    and x0 <= x <= x1
                    and z0 <= z <= z1
                    and (isinstance(value, str) or components.collision(value[0]))
                ):
                    raise ValueError((spec["id"], "固定构件侵入战斗区", x, y, z, value))
    a, b, c, u, v, w = spec["trigger"]
    if not any(a <= x <= u and b <= y <= v and c <= z <= w for x, y, z in original):
        raise ValueError(("场地互动点没有实体方块", spec["id"]))


def compile_sites(bank, roles):
    cfg = json.loads((AUTHOR / "boss_grounds.json").read_text())
    sites = []
    for spec in cfg["grounds"]:
        kind = spec["landform"]
        if kind == "peak":
            sites.append(Drawing(spec, {}, {}, {}))
            continue
        if kind == "moon_pool":
            from . import qingqiu

            grade, original, changed = qingqiu.build(spec)
            shape(spec, original, changed)
            drawing = Drawing(spec, skirt(grade, cfg["survey"]["rim"]), original, changed)
            drawing.catalogue(bank, roles)
            sites.append(drawing)
            continue
        module, y0 = PLACES[kind]
        g = module.build()
        if g.plantings:
            raise ValueError(f"{kind} 的树位必须交给群系树生成器")
        original = cells(g, y0, ACTIVE)
        changed = cells(g, y0, REST)
        if kind == "fen":
            island.fringe(original, changed, spec["flat"])
        # 冰盖下已经留出了深沟。破冰只揭开沟心，给祭坛留一道完整的退路。
        if kind == "lake":
            for pos, m in original.items():
                if m == "glassice" and pos[1] == -1 and math.hypot(pos[0] * 0.71, pos[2]) < 10.2:
                    changed.pop(pos, None)
        shape(spec, original, changed)
        ground = core(g, spec, y0, original.keys() | changed.keys())
        surface = skirt(ground, cfg["survey"]["rim"])
        drawing = Drawing(spec, surface, original, changed)
        drawing.catalogue(bank, roles)
        sites.append(drawing)
    return cfg, sites


def write(out, compiled, indices):
    cfg, drawings = compiled
    for drawing in drawings:
        spec = drawing.site
        palette = {"minecraft:air": 0}

        def state(value, palette=palette):
            if not value:
                return 0
            if isinstance(value, str):
                name = "minecraft:" + WHOLE[value] if value in WHOLE else components.solid_state(value)
            else:
                profile, rotation = value
                name = components.carved_state(indices[profile], rotation, len(indices))
            return palette.setdefault(name, len(palette))

        layers = defaultdict(list)
        swaps = []
        for key in sorted(drawing.original.keys() | drawing.changed.keys()):
            x, y, z = key
            before = state(drawing.original.get(key))
            after = state(drawing.changed.get(key))
            if before:
                layers[x, z].append((y, before))
            if before != after:
                swaps.append([x, y, z, before, after])
        if spec["landform"] == "peak":
            # 双阙与断阶已由通天之阶施工。这里只编译悬空段，石块替换前还要比对现场。
            for step in range(11):
                for z in range(148, 153):
                    swaps.append([44 + step, 218 + round(step * .7), z, 0, state("limestone")])
            # 峰下战圈留出可站稳的石阶，随邀战升起，结束后由原有场地账簿撤回。
            x, y, z = spec["air_entry"]
            bx, by, bz = spec["start"]
            for cx, top, cz in ((x, y - 1, z), (bx - 16, by - 3, bz), (bx + 16, by - 4, bz),
                                (bx + 2, by - 7, bz + 17), (bx, by - 16, bz)):
                for dx in range(-3, 4):
                    for dz in range(-2, 3):
                        if abs(dx) + abs(dz) < 5:
                            swaps.append([cx + dx, top, cz + dz, 0, state("limestone")])
                        if abs(dx) + abs(dz) <= 2:
                            swaps.append([cx + dx, top - 1, cz + dz, 0, state("limestone")])
        columns = []
        for (x, z), (height, distance) in sorted(drawing.surface.items()):
            # 连续同材质高度段：[底面, 终点（不含）, 方块索引]。没有区段的列只做接坡。
            runs = []
            for y, material in layers.get((x, z), ()):
                if runs and runs[-1] == material and runs[-2] == y:
                    runs[-2] += 1
                else:
                    runs.extend([y, y + 1, material])
            columns.append([x, z, height, distance, *runs])
        spec.update(columns=columns, palette=list(palette), changes=swaps)
    raw = encode(cfg)
    out.put(DATA / "dungeon/boss_grounds.json.gz", gzip.compress(raw, compresslevel=6, mtime=0))
    return hashlib.sha256(raw).hexdigest()
