"""Assets for the unformed machine chamber. Formed doors use each host's own atlas."""

import argparse
import json
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[1] / "src" / "main" / "resources"
ID = "machine_chamber"

def material(base, shine, shade):
    tile = Image.new("RGB", (16, 16))
    pixels = tile.load()
    for y in range(16):
        for x in range(16):
            if x in (0, 1) or y == 0:
                color = shine
            elif x == 15 or y >= 14:
                color = shade
            else:
                delta = ((x // 3 + y // 2) % 3 - 1) * 3 + (3 if y in (3, 9) else 0)
                color = tuple(channel + delta for channel in base)
            pixels[x, y] = color
    return tile

def element(start, end, texture):
    return dict(zip(("from", "to", "faces"), (start, end, {
        side: {"texture": "#" + texture, "uv": [0, 0, 16, 16]}
        for side in ("north", "south", "east", "west", "up", "down")
    })))

def outputs():
    prefix = "assets/yuanxian/"
    model = "yuanxian:block/" + ID
    names = ("case", "slate", "bronze", "recess", "jade")
    colors = [
        ((56, 66, 63), (83, 92, 87), (34, 42, 39)),
        ((79, 95, 91), (103, 118, 110), (51, 66, 60)),
        ((157, 136, 96), (179, 158, 114), (105, 87, 59)),
        ((28, 43, 40), (47, 60, 55), (16, 27, 25)),
        ((129, 148, 137), (148, 169, 154), (78, 96, 87)),
    ]
    tiles = {
        ROOT / f"{prefix}textures/block/{ID}_{name}.png": material(*palette)
        for name, palette in zip(names, colors, strict=True)
    }
    shape = [
        element([0, 0, 0], [16, 2, 16], "case"),
        element([1, 2, 1], [15, 3, 15], "bronze"),
        element([1, 3, 2], [15, 12, 15], "case"),
        element([1, 12, 1], [15, 14, 15], "slate"),
        element([1, 3, 0], [3, 12, 2], "slate"),
        element([13, 3, 0], [15, 12, 2], "slate"),
        element([3, 3, 1], [13, 12, 2], "recess"),
        element([3, 4, 0.5], [13, 5, 1.5], "bronze"),
        element([3, 10, 0.5], [13, 11, 1.5], "bronze"),
        element([5, 6, 1], [11, 9, 1.5], "case"),
        element([6, 7, 0.75], [10, 8, 1.5], "jade"),
        element([1.3, 4, 0], [2, 10, .4], "bronze"),
        element([14, 4, 0], [14.7, 10, .4], "bronze"),
    ]
    states = {
        "facing=" + face: {"model": model, **({"y": degrees} if degrees else {})}
        for face, degrees in zip(("north", "east", "south", "west"), range(0, 360, 90), strict=True)
    }
    files = {
        f"{prefix}blockstates/{ID}.json": {"variants": states},
        f"{prefix}models/block/{ID}.json": {
            "parent": "minecraft:block/block",
            "textures": {**{name: model + "_" + name for name in names}, "particle": model + "_case"},
            "elements": shape,
        },
        f"{prefix}models/item/{ID}.json": {"parent": model},
        f"data/yuanxian/loot_table/blocks/{ID}.json": {
            "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "yuanxian:" + ID}],
                "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        },
        f"data/yuanxian/recipe/{ID}.json": {
            "type": "minecraft:crafting_shaped", "category": "redstone", "pattern": ["SCS", "CRC", "SCS"],
            "key": {"S": {"item": "minecraft:stone_bricks"}, "C": {"item": "minecraft:copper_ingot"},
                    "R": {"item": "minecraft:redstone"}}, "result": {"id": "yuanxian:" + ID},
        },
    }
    return tiles, {ROOT / path: value for path, value in files.items()}

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true")
    options = parser.parse_args()
    images, models = outputs()
    for path, value in models.items():
        content = json.dumps(value, indent=2) + "\n"
        if options.check:
            if path.read_text() != content:
                raise SystemExit(f"Outdated asset: {path}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content)
    for path, value in images.items():
        if options.check:
            with Image.open(path) as actual:
                if list(actual.getdata()) != list(value.getdata()):
                    raise SystemExit(f"Outdated asset: {path}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            value.save(path)

if __name__ == "__main__":
    main()
