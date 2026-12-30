"""下行竖井的横向矿道与井楼。

竖井随实际井深拼装，由 Java `MineShaft` 施工；这里导出各层矿道、可截短的长巷和井楼。
坐标以井心为原点，y 为该层脚面。矿道以整块岩石为底凿出，遇到天然洞和流体的处理留给世界生成器。
"""

from __future__ import annotations

import json
import random

from .adit import FLOOR, SKIN, Workings, grain
from .cavern import AIR, BEAM, DARK, FENCE, LAMP, PLANK, POST, TIE, MineWorks, block_state, rr

# 与 MineShaft.Mode 的序号一致。
MODES = {"air": 0, None: 1, SKIN: 2, FLOOR: 3}

# 竖井构件，方向后缀由 Java 按所在边选取。
PARTS = {
    "air": AIR, "plank": PLANK, "sill": DARK, "post": POST, "beam_x": BEAM, "beam_z": TIE, "fence": FENCE,
    "lantern": LAMP, "chain": "chain", "bucket": "cauldron", "water": "water",
    "masonry": "cobblestone", "brick": "stone_bricks",
    **{f"step_{d}": f"step_{d}" for d in ("north", "east", "south", "west")},
    "bracket_north": "bracket_north", "bracket_south": "bracket_south",
}

# 低于分界高度时换成同类深层材料。
DEEP = {
    "cobblestone": "cobbled_deepslate", "stone_bricks": "deepslate_bricks", "andesite": "tuff",
    "cobblestone_slab[type=bottom,waterlogged=false]": "cobbled_deepslate_slab[type=bottom,waterlogged=false]",
    **{f"{ore}_ore": f"deepslate_{ore}_ore" for ore in ("coal", "iron", "copper", "gold", "lapis")},
}


def gallery(works, spec, reach, y):
    """按配置开一条巷道。reach 为马头门外第一格到井心的距离。"""
    sign = {"east": 1, "west": -1}[spec["face"]]
    length = spec["length"]
    line = works.adit(sign * reach, 0, sign, 0, length, y, wander=spec.get("wander", 1.7), seed=spec["seed"],
                      straight=spec.get("straight", ()), tail=not spec.get("open_end", False))
    if "stope" in spec:
        room = spec["stope"]
        works.stope(line, room["at"], room["length"], room["side"], room["ores"], room["high"], room["seed"])
    for i, kind, *lamp in spec["sets"]:
        works.set(line, i, kind, lamp=lamp[0] if lamp else None)
    if "lagging" in spec:
        for first, last in spec["lagging"]["spans"]:
            works.lagging(line, first, last, spec["lagging"]["seed"])
    for cut in spec.get("side_cuts", ()):
        works.side_cut(line, cut["at"], cut["side"], cut["length"], cut["ores"], cut["seed"])
    if "coal_room" in spec:
        works.coal_room(line, length, **spec["coal_room"])
    if "work_face" in spec:
        works.face(line, length, **spec["work_face"])
    if "ditch" in spec:
        works.ditch(line, *spec["ditch"])
    for kind, first, last, *side in spec["paths"]:
        works.path(line, first, last, kind, side=side[0] if side else 0)
    if "drip" in spec:
        works.drip(line, *spec["drip"])
    if "rubble" in spec:
        works.rubble(line, *spec["rubble"])
    if "collapse" in spec:
        works.collapse(line, length, spec["collapse"])
    for i, side in spec.get("niches", ()):
        works.niche(line, i, side)
    for v in spec.get("veins", ()):
        works.vein(line, v["from"], v["to"], v["ores"], plane(v))
    return line


def plane(v):
    """seam 为水平煤层，其余是一片起伏的斜矿脉。"""
    if "seam" in v:
        return lambda i, a, dy, q: dy == v["seam"] and q > .5
    pivot = v.get("pivot", v["from"])
    return lambda i, a, dy, q: (
        abs(dy - v["height"] - (i - pivot) * v["slope"] - (q - .5) * v["swell"]) < v["thickness"])


def headworks(works, half, roof, axis):
    """井楼：井架立在井口四根角柱上，外圈一层披檐。"""
    wall, p, r, up = half + 4, half + 6, half + 1, 9
    for x in rr(-p - 1, p + 1):
        for z in rr(-p - 1, p + 1):
            out = max(abs(x), abs(z))
            if out >= wall:
                works.box(x, x, -2, -1, z, z, "stone_bricks" if out <= p else "cobblestone")
                works.box(x, x, 0, 4, z, z, AIR)
    # 下行梯一侧的护栏，与三边走廊隔开。
    works.box(-half - 2, wall, 0, 0, -wall, -wall, FENCE)
    posts = [(a, b) for a in (-p, -3, 3, p) for b in (-p, p)] + [(a, b) for a in (-p, p) for b in (-3, 3)]
    for a in rr(-p, p):
        for b in (-p, p):
            works.put(a, 4, b, BEAM)
            works.put(b, 4, a, TIE)
    for a, b in posts:
        works.post(a, b, 0, 4)
    for x in (-r, r):
        for z in (-r, r):
            works.post(x, z, 0, up)
            for a in rr(r + 1, p - 1):
                works.put(a if x > 0 else -a, 4, z, BEAM)
    for h in (4, 8, up):
        for a in rr(1 - r, r - 1):
            for b in (-r, r):
                works.put(a, h, b, BEAM)
                works.put(b, h, a, TIE)
    # 披檐半格一阶，由外向内抬高。
    for k, q in enumerate(range(p + 1, r, -1)):
        kind = "top" if k % 2 else "bottom"
        for a in rr(-q, q):
            for x, z in ((a, -q), (a, q), (-q, a), (q, a)):
                corner = abs(x) == abs(z) and kind == "top"
                works.put(x, 5 + k // 2, z,
                          "deepslate_tiles" if corner else f"deepslate_tile_slab[type={kind},waterlogged=false]")
    for pos, state in roof((-r - 1, 0, -r - 1), (2 * r + 3, 10, 2 * r + 3), axis).items():
        works.put(*pos, state.removeprefix("minecraft:"))
    # 天轮架与檐下灯。
    works.box(-r, r, 7, 7, 0, 0, BEAM)
    works.box(0, 0, 6, 6, -1, 1, "stripped_oak_log[axis=z]")
    for a in (1 - p, p - 1):
        for b in (-p, p):
            works.lamp(a, 2, b, 4)


def yard(works, half):
    """大矿洞井口的料场：东侧矿堆，西侧木料。"""
    p = half + 6
    for x in rr(half + 5, p + 7):
        for z in (-1, 0, 1):
            if grain(x, 0, z, 5) < .85:
                works.put(x, -1, z, "coarse_dirt" if grain(x, 1, z, 5) < .6 else "gravel")
    stones = random.Random(20261222)
    for x in rr(p + 2, p + 6):
        for z in rr(-5, -2):
            for y in range(int(max(1, 3 - max(abs(x - p - 4), abs(z + 3.5) // 1)))):
                works.put(x, y, z, stones.choice(["cobblestone", "gravel", "tuff"]))
    for i in range(3):
        works.box(-p - 6, -p - 3, i, i, 3 + i, 7 - i, "oak_log_x")
    for x, z in ((p + 7, 2), (-p - 3, -3)):
        works.post(x, z, 0, 2, FENCE)
        works.put(x, 3, z, LAMP)


class Packer:
    def __init__(self):
        self.palette = {}

    def index(self, state):
        return self.palette.setdefault(state, len(self.palette))

    def state(self, block):
        return self.index(block_state(MineWorks(), (0, 0, 0), block))

    def rows(self, works, keep=lambda x, y, z: True, y0=0):
        rows = []
        for (x, y, z), block in sorted(works.blocks.items()):
            if keep(x, y, z):
                mode = MODES["air"] if block == AIR else MODES[works.modes.get((x, y, z))]
                rows.append([x, y - y0, z, mode, self.index(block_state(works, (x, y, z), block))])
        return rows


def lane(pack, spec, reach, theme, density):
    works = Workings(density)
    works.themes[0] = theme
    line = gallery(works, spec["gallery"], reach, 0)
    works.dress()
    return {"length": spec["gallery"]["length"], "shift": line.off, "cells": pack.rows(works)}


def design(pack, spec, roof, axis):
    half, density = spec["half_core"], spec["ore_density"]
    reach = half + 5
    out = {"half_core": half, "bucket": [spec["bucket"]["level"], spec["bucket"]["above"]]}
    levels = []
    for n, level in enumerate(spec["levels"]):
        works = Workings(density)
        # 每层取不同的噪声高度，岩性花纹不重复。
        y0 = -32 * (n + 1)
        works.themes[y0] = level["theme"]
        for row in level["galleries"]:
            gallery(works, row, reach, y0)
        works.dress()
        for x, y, z in level.get("tin_outcrop", ()):
            pos = x, y0 + y, z
            if pos in works.blocks and (works.modes.get(pos) != SKIN or works.blocks[pos].endswith("_ore")):
                raise ValueError(f"锡石露头与矿道或已有矿脉重叠：{pos}")
            works.put(*pos, "yuanxian:tin_ore", SKIN)
        item = {"cells": pack.rows(works, y0=y0)}
        if "bench" in works.spots:
            x, y, z = works.spots["bench"]
            item["bench"] = [x, y - y0, z]
        levels.append(item)
    out["levels"] = levels
    works = Workings()
    headworks(works, half, roof, axis)
    if "pad" in spec:
        yard(works, half)
    out["head"] = pack.rows(works)
    return out


def great(pack, spec, roof):
    out = design(pack, spec, roof, "z")
    reach, density = spec["half_core"] + 5, spec["ore_density"]
    window = spec["window"]
    theme = spec["levels"][window["level"]]["theme"]
    out["window"] = {**lane(pack, window, reach, theme, density),
                     **{k: window[k] for k in ("level", "shortest", "closed_at")}}
    # 溶洞平台与开采面都从巷道截断处向西接出。
    works = Workings()
    works.deck(-3, 0, -2, 2)
    works.rail_z(-3, 0, -2, 2)
    works.rail_x(-3, 0, 0, -2)
    works.rail_x(-3, 0, 0, 2)
    works.bollard(-3, 0, -2)
    works.bollard(-3, 0, 2)
    out["window"]["platform"] = pack.rows(works)
    works = Workings(density)
    works.themes[0] = theme
    works.face(works.adit(0, 0, -1, 0, 1, 0, seed=window["work_face"]["seed"]), 0, **window["work_face"])
    works.dress()
    out["window"]["face"] = pack.rows(works)
    out["link"] = lane(pack, spec["link"], reach, "deep", 0)
    sign = spec["sign"]
    text = {"messages": [json.dumps({"text": line}, ensure_ascii=False) for line in sign["lines"]],
            "color": "black", "has_glowing_text": False}
    out["sign"] = {"pos": sign["pos"], "state": pack.index("minecraft:oak_sign[rotation=0,waterlogged=false]"),
                   "nbt": {"id": "minecraft:sign", "front_text": text, "is_waxed": True}}
    out.update({k: spec[k] for k in ("pad", "siting")})
    return out


def export_shafts(rules, roof, modset):
    pack = Packer()
    parts = {name: pack.state(block) for name, block in PARTS.items()}
    result = {
        "deep_below_y": rules["deep_below_y"], "parts": parts,
        "great": great(pack, rules["great"], roof),
        "surface": {**design(pack, rules["surface"], roof, "x"),
                    **{k: rules["surface"][k] for k in ("centre", "depths")}},
    }
    result["deep"] = [[pack.state(a), pack.state(b)] for a, b in DEEP.items()]
    result["palette"] = list(pack.palette)
    errors = modset.palette_block_errors(result["palette"])
    if errors:
        raise ValueError(errors)
    return result


def load(path):
    return json.loads(path.read_text())
