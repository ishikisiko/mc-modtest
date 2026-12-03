"""Export the confirmed three forms of the automated talisman array."""
from __future__ import annotations

import base64
from collections import defaultdict
import json
import math
import struct
import zlib

PARTS = {
    "talisman_array_core": "拓符阵枢",
    "talisman_array_base": "拓符基石",
    "talisman_array_frame": "拓符阵架",
    "talisman_array_port": "拓符物料口",
}
RECIPES = {
    "talisman_array_core": ([" R ", "CTC", " S "], {
        "R": "minecraft:redstone", "C": "minecraft:copper_ingot",
        "T": "yuanxian:talisman_desk", "S": "#c:spirit_stones/low_grade"}, 1),
    "talisman_array_base": (["DDD", "DCD", "DDD"], {
        "D": "minecraft:polished_deepslate", "C": "minecraft:copper_ingot"}, 24),
    "talisman_array_frame": (["ICI", "RRR", "ICI"], {
        "I": "minecraft:iron_ingot", "C": "minecraft:copper_ingot", "R": "minecraft:redstone"}, 16),
    "talisman_array_port": (["C C", " B ", " H "], {
        "C": "minecraft:copper_ingot", "B": "yuanxian:talisman_array_base", "H": "minecraft:hopper"}, 1),
}
AXES = ("up", "down", "north", "south", "east", "west")
TILE_SCALE = 1024
CORE = (0, 2, -4)


def packed(value):
    return (json.dumps(value, ensure_ascii=False, separators=(",", ":")) + "\n").encode()


def active(entries, tier):
    return (entry for entry in entries if (entry[0] <= tier if entry[1] < 0 else entry[1] == tier))


def compile_layout(design, tier):
    sockets = {(x, 1, z): (dx, dz) for x, z, dx, dz in design["ports"][tier]}
    hull = defaultdict(list)
    for _, _, x, y, z, w, h, d in active(design["boxes"], tier):
        for a in range(math.floor(x + .5), math.ceil(x + w + .5)):
            for b in range(math.floor(y), math.ceil(y + h)):
                for c in range(math.floor(z + .5), math.ceil(z + d + .5)):
                    local = (a - .5, b, c - .5)
                    lo = [max(0, v - p) for v, p in zip((x, y, z), local)]
                    hi = [min(1, v - p) for v, p in zip((x + w, y + h, z + d), local)]
                    dx, dy, dz = (end - start for start, end in zip(lo, hi))
                    # Thin ornaments are rendered without adding a separate component.
                    if min(dx, dz) < .14 or dy < .077 or dx * dy * dz < .016:
                        continue
                    hull[(a, b, c)].append(lo + hi)
    assert CORE in hull and sockets.keys() <= hull.keys()
    cells = []
    for pos, bounds in sorted(hull.items(), key=lambda entry: (entry[0][1], entry[0][2], entry[0][0])):
        x, y, z = pos
        role = "core" if pos == CORE else "base" if y <= 1 else "frame"
        dx, dz = sockets.get(pos, (0, 0))
        box = [min(b[i] for b in bounds) if i < 3 else max(b[i] for b in bounds) for i in range(6)]
        if role == "core" or pos in sockets:
            box = [0, 0, 0, 1, 1, 1]
        cells.append([x, y, z, role, dx, dz, *[round(v * TILE_SCALE) for v in box]])
    return cells


def mesh(design, tier, index):
    tiles = set(tuple(v[:2]) for v in design["ports"][tier])
    records = []
    for _, _, socket, material, vertices, uv in active(design["faces"], tier):
        points = [round(v * TILE_SCALE) for v in vertices]
        mins = [min(uv[s::2]) for s in (0, 1)]
        spans = [max(uv[s::2]) - mins[s] for s in (0, 1)]
        coords = [round((v - mins[i % 2]) * 250 / spans[i % 2] + 2) if spans[i % 2] > 0 else 128
                  for i, v in enumerate(uv)]
        x = math.floor(sum(vertices[::3]) / 3 + .5)
        z = math.floor(sum(vertices[2::3]) / 3 + .5)
        if socket and (x, z) not in tiles:
            raise ValueError(f"Texture over missing socket {(x, z)}")
        records.append(struct.pack(">Bbb9h6B", index[material], x if socket else 127, z if socket else 0,
                                   *points, *coords))
    return struct.pack(">II", 0x59585441, len(records)) + b"".join(records)


def atlas(design):
    pixels = bytearray(64 * 64 * 3)
    for i, data in enumerate(design["tiles"].values()):
        tile = base64.b64decode(data, validate=True)
        assert len(tile) == 16 * 16 * 3
        for row in range(16):
            at = ((i // 4 * 16 + row) * 64 + i % 4 * 16) * 3
            pixels[at:at + 48] = tile[row * 48:row * 48 + 48]

    def chunk(kind, value):
        return struct.pack(">I", len(value)) + kind + value + struct.pack(">I", zlib.crc32(kind + value))

    scanlines = b"".join(b"\0" + pixels[y * 192:(y + 1) * 192] for y in range(64))
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 64, 64, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(scanlines, 9)) + chunk(b"IEND", b""))


def element(lo, hi, tile):
    u, v = (tile % 4) * 4, (tile // 4) * 4
    return {"from": lo, "to": hi, "faces": {f: {"texture": "#atlas", "uv": [u, v, u + 4, v + 4]}
                                           for f in AXES}}


def outputs(source, assets, data, encode):
    design = json.loads((source / "array_design.json").read_text())
    index = {name: i for i, name in enumerate(design["tiles"])}
    layouts = [compile_layout(design, t) for t in range(3)]
    assert [len(ports) for ports in design["ports"]] == [22, 30, 38]
    maps = [{tuple(v[:3]) for v in row} for row in layouts]
    assert maps[0] <= maps[1] <= maps[2]
    base_recipes = json.loads((source / "recipes.json").read_text())
    params = dict(design["parameters"])
    params["paper_yield"] = base_recipes["talisman_paper"]["result"]["count"]
    params["ink_yield"] = base_recipes["spiritual_ink"]["result"]["count"]
    result = {
        data / "talisman_array/layout.json": packed({"schema": 1, "sizes": design["sizes"],
                                                    "tiers": layouts, "parameters": params}),
        assets / "textures/block/talisman_array.png": atlas(design),
    }
    for t in range(3):
        result[assets / f"talisman_array/form_{t + 1}.bin"] = mesh(design, t, index)
    for part, (pattern, ingredients, count) in RECIPES.items():
        kind = part.removeprefix("talisman_array_")
        main = {"core": "teal", "frame": "ink", "base": "iron", "port": "iron"}[kind]
        model = f"yuanxian:block/{part}"
        base_elements = [element([0, 0, 0], [16, 16, 16], index[main])]
        for is_output in range(2 if kind == "port" else 1):
            elements = base_elements.copy()
            if kind == "port":
                # Both variants face north before block-state rotation.
                rail = "brass" if is_output else "oldGold"
                lamp = "pale" if is_output else "ice"
                for lo, hi, tile in [
                    ([2, 5, -.22], [14, 11, 0], "ink"), ([2, 4, -.51], [14, 5.2, 0], rail),
                    ([2, 10.8, -.51], [14, 12, 0], rail), ([2, 5, -.51], [3, 11, 0], "bronze"),
                    ([13, 5, -.51], [14, 11, 0], "bronze"), ([6.5, 12.8, -.41], [9.5, 13.8, 0], lamp),
                ]:
                    elements.append(element(lo, hi, index[tile]))
            model_path = part + ("_output" if is_output else "")
            result[assets / f"models/block/{model_path}.json"] = encode({
                "parent": "minecraft:block/block",
                "textures": {"atlas": "yuanxian:block/talisman_array", "particle": "yuanxian:block/talisman_array"},
                "elements": elements,
            })
        result[assets / f"models/item/{part}.json"] = encode({"parent": model})
        facing = {}
        for side, yaw in zip(("north", "east", "south", "west"), (0, 90, 180, 270)):
            rotation = {"y": yaw} if yaw else {}
            if kind == "port":
                facing[f"facing={side},output=false"] = {"model": model, **rotation}
                facing[f"facing={side},output=true"] = {"model": model + "_output", **rotation}
            elif kind == "core":
                facing[f"facing={side}"] = {"model": model, **rotation}
        result[assets / f"blockstates/{part}.json"] = encode({
            "variants": facing if kind in ("core", "port") else {"": {"model": model}},
        })
        result[data / f"recipe/{part}.json"] = encode({
            "type": "minecraft:crafting_shaped", "pattern": pattern,
            "key": {k: {"tag": v[1:]} if v.startswith("#") else {"item": v} for k, v in ingredients.items()},
            "result": {"id": f"yuanxian:{part}", "count": count},
        })
        result[data / f"loot_table/blocks/{part}.json"] = encode({
            "type": "minecraft:block",
            "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"yuanxian:{part}"}],
                       "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        })
    return result
