#!/usr/bin/env python3
"""Author and generate the dry and formed block models for the Qiankun array."""

import argparse
from io import BytesIO
import json
from pathlib import Path
from random import Random

from PIL import Image

from tools.language_assets import language_text, load_language

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources"
ASSETS = "assets/yuanxian/"
DATA = "data/yuanxian/"
FACES = ("north", "south", "east", "west", "up", "down")
PARTS = {
    "core": "乾坤核心",
    "floor": "乾坤阵砖",
    "column": "乾坤廊柱",
    "beam": "乾坤阵梁",
    "socket": "乾坤预留架",
}
LANG = {
    "itemGroup.yuanxian.qiankun": "乾坤阵",
    **{f"block.yuanxian.qiankun_{part}": label for part, label in PARTS.items()},
    **{f"screen.yuanxian.qiankun_terminal.{key}": value for key, value in {
        "title": "乾坤阵搭建",
        "marked": "已标记乾坤核心。再次右键打开扩建。",
        "mark_location": "已标记乾坤核心（%s，%s，%s）",
        "mark_to_extend": "潜行右键标记核心后扩建",
        "complete": "所选阵段已搭好",
        "overlap": "阵位与其他乾坤阵重叠",
        "installed": "已搭 %s × %s　扩展 %s 段",
        "plan": "阵段布局",
        "materials": "背包 / 本次用料",
        "material_line": "%s　背包 %s / 需 %s",
        "build": "搭建",
        "build_stage": "搭建本段",
        "repair": "修补",
        "fill": "填满",
        "size_x": "调整东西跨度",
        "size_z": "调整南北跨度",
        "parcel_installed": "已搭阵段（%s，%s）",
        "parcel_selected": "待搭阵段（%s，%s）",
        "parcel_open": "空阵段（%s，%s）",
    }.items()},
}
PALETTE = {
    "slate": ((49, 70, 76), (68, 88, 91), 8),
    "edge": ((87, 106, 99), (127, 144, 129), 6),
    "ink": ((29, 44, 46), (46, 68, 66), 6),
    "jade": ((46, 104, 86), (89, 160, 126), 8),
    "bright": ((89, 145, 117), (149, 193, 152), 5),
    "bronze": ((116, 80, 56), (168, 124, 76), 7),
    "gold": ((154, 109, 70), (201, 156, 91), 6),
}
INGREDIENTS = {
    "S": "minecraft:polished_deepslate",
    "B": "minecraft:copper_ingot",
    "J": "minecraft:prismarine_shard",
    "C": "minecraft:compass",
    "A": "minecraft:amethyst_shard",
}
RECIPES = {
    "core": (["JAJ", "BCB", "SSS"], 1),
    "floor": (["SSS", " B "], 12),
    "column": (["JSJ", " S ", " B "], 4),
    "beam": (["SSS", "JBJ"], 6),
    "socket": (["JBJ", "SAS"], 3),
}


def json_bytes(data):
    return (json.dumps(data, ensure_ascii=False, indent=2) + "\n").encode()


def pixels(key, spec):
    low, high, noise = spec
    rng = Random(key)
    image = Image.new("RGB", (32, 32))
    for y in range(32):
        for x in range(32):
            seam = y in (0, 16, 31) or x in (0, 31)
            tile = ((x // 8 * 13 + y // 8 * 7) % 9) / 12
            vein = 1 if (x * 3 + y) % 21 in (0, 1) else tile
            factor = 0 if seam else vein
            variation = rng.randrange(-noise, noise + 1)
            image.putpixel((x, y), tuple(max(0, min(255, round(a + (b - a) * factor + variation)))
                                         for a, b in zip(low, high)))
    blob = BytesIO()
    image.save(blob, format="PNG", optimize=True)
    return blob.getvalue()


def box(lo, hi, material, top=None):
    faces = {f: {"texture": "#" + (top if f == "up" and top else material)} for f in FACES}
    return {"from": list(lo), "to": list(hi), "faces": faces}


def foot(lo, hi, y, depth, material):
    return box((lo, y, lo), (hi, y + depth, hi), material)


def core(formed):
    model = [foot(0, 16, 0, 11, "slate"), foot(1, 15, 11, 2, "bronze"),
             foot(2, 14, 13, 1, "ink"), foot(3, 13, 14, 1, "jade"),
             foot(6, 10, 15, 1, "bright")]
    if formed:
        model += [box((1, 15, 7), (3, 16, 9), "gold"), box((13, 15, 7), (15, 16, 9), "gold"),
                  box((7, 15, 1), (9, 16, 3), "gold"), box((7, 15, 13), (9, 16, 15), "gold")]
    else:
        model += [box((5, 4, 15), (11, 10, 16), "bronze"), box((6, 5, 15.8), (10, 9, 16), "jade")]
    return model


def floor(form):
    model = [box((0, 0, 0), (16, 14, 16), "ink"),
             box((0, 14, 0), (16, 16, 16), "edge" if form in (0, 5) else "slate")]
    if form in (2, 4):
        model += [box((0, 16, 7), (16, 16.015, 9), "jade"),
                  box((0, 16, 6), (16, 16.015, 7), "bronze")]
    if form in (3, 4):
        model += [box((7, 16, 0), (9, 16.030, 16), "jade"), box((6, 16, 0), (7, 16.030, 16), "bronze")]
    if form == 4:
        model += [box((6, 16, 6), (10, 16.045, 10), "bright")]
    return model


def column(form):
    if form == 1:
        return [foot(1, 15, 0, 4, "ink"), foot(1, 15, 4, 2, "bronze"), foot(2, 14, 6, 6, "slate"),
                foot(3, 13, 12, 2, "jade"), foot(4, 12, 14, 2, "ink")]
    if form == 2:
        return [foot(4, 12, 0, 16, "slate"), foot(3, 13, 0, 1, "bronze"),
                foot(3, 13, 15, 1, "ink"), box((7, 2, 3), (9, 14, 4), "jade"),
                box((7, 2, 12), (9, 14, 13), "jade"), box((3, 2, 7), (4, 14, 9), "jade"),
                box((12, 2, 7), (13, 14, 9), "jade")]
    if form == 3:
        return [foot(4, 12, 0, 2, "ink"), foot(2, 14, 2, 3, "slate"), foot(1, 15, 5, 2, "bronze"),
                foot(2, 14, 7, 3, "jade"), foot(4, 12, 10, 2, "ink"), foot(5, 11, 12, 4, "bright")]
    return [foot(0, 16, 0, 1, "ink"), foot(0, 16, 1, 2, "bronze"),
            foot(0, 16, 3, 10, "slate"), foot(0, 16, 13, 2, "ink"), foot(0, 16, 15, 1, "edge")]


def beam(form):
    if form == 1:
        return [box((0, 5, 4), (16, 8, 12), "ink"), box((0, 8, 4), (16, 9, 12), "bronze"),
                box((0, 9, 5), (16, 12, 11), "jade"), box((0, 12, 6), (16, 13, 10), "bright")]
    if form == 3:
        wings = []
        layers = [(5, 8, 4, "ink"), (8, 9, 4, "bronze"), (9, 12, 5, "jade"), (12, 13, 6, "bright")]
        for bottom, top, inset, material in layers:
            wings += [box((inset, bottom, 0), (16 - inset, top, inset), material),
                      box((inset, bottom, 16 - inset), (16 - inset, top, 16), material)]
        return beam(1) + wings
    return [foot(0, 16, 0, 6, "ink"), foot(0, 16, 6, 4, "jade"),
            foot(0, 16, 10, 1, "bronze"), foot(0, 16, 11, 5, "slate")]


def socket(formed):
    if not formed:
        return [foot(0, 16, 0, 13, "slate"), foot(1, 15, 13, 3, "bronze"), foot(3, 13, 14, 2, "ink")]
    return [foot(0, 16, 0, 4, "ink"), foot(1, 15, 4, 1, "bronze"), foot(1, 15, 5, 5, "slate"),
            foot(0, 16, 10, 2, "jade"), box((2, 5, 15), (14, 10, 16), "bronze"),
            box((3, 6, 15.8), (13, 9, 16.02), "ink"), box((5, 6, 15.9), (11, 8, 16.04), "bright")]


def block_model(elements):
    return {"parent": "minecraft:block/block", "textures": {"particle": "#slate", **{
        k: "yuanxian:block/qiankun/" + k for k in PALETTE
    }}, "elements": elements}


def outputs():
    for key, spec in PALETTE.items():
        yield ASSETS + f"textures/block/qiankun/{key}.png", pixels(key, spec)
    for part in PARTS:
        name = "qiankun_" + part
        ref = f"yuanxian:block/{name}"
        if part == "core":
            models = [core(False), core(True)]
            variants = {f"facing={facing},formed={str(bool(form)).lower()}": {"model": ref + f"_{form}", "y": y}
                        for facing, y in (("south", 0), ("west", 90), ("north", 180), ("east", 270)) for form in range(2)}
        else:
            models = {"floor": lambda: [floor(i) for i in range(6)],
                      "column": lambda: [column(i) for i in range(4)],
                      "beam": lambda: [beam(0), beam(1), beam(3)],
                      "socket": lambda: [socket(False), socket(True)]}[part]()
            variants = {}
            for form in range(6):
                if part == "socket":
                    model, rotation = (1, 90 * (form - 1)) if 1 <= form <= 4 else (0, 0)
                elif part == "beam":
                    model, rotation = {1: (1, 0), 2: (1, 90), 3: (2, 0)}.get(form, (0, 0))
                else:
                    model, rotation = (form if form < len(models) else 0), 0
                variants[f"form={form}"] = {"model": ref + f"_{model}", "y": rotation}
        for index, model in enumerate(models):
            yield ASSETS + f"models/block/{name}_{index}.json", json_bytes(block_model(model))
        yield ASSETS + f"blockstates/{name}.json", json_bytes({"variants": variants})
        yield ASSETS + f"models/item/{name}.json", json_bytes({"parent": ref + "_0"})
        pattern, count = RECIPES[part]
        used = set("".join(pattern).replace(" ", ""))
        yield DATA + f"recipe/{name}.json", json_bytes({
            "type": "minecraft:crafting_shaped", "category": "building", "pattern": pattern,
            "key": {key: {"item": INGREDIENTS[key]} for key in sorted(used)},
            "result": {"id": "yuanxian:" + name, "count": count},
        })
        yield DATA + f"loot_table/blocks/{name}.json", json_bytes({
            "type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
                {"type": "minecraft:item", "name": "yuanxian:" + name}
            ], "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        })
    language = ASSETS + "lang/zh_cn.json"
    current = load_language((ROOT / language).read_text(encoding="utf-8"))
    yield language, language_text(current, current | LANG).encode("utf-8")


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--check", action="store_true")
    check = p.parse_args().check
    for name, data in outputs():
        path = ROOT / name
        if check:
            if not path.is_file() or path.read_bytes() != data:
                raise SystemExit(f"生成结果不同：{path}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            if not path.exists() or path.read_bytes() != data:
                path.write_bytes(data)


if __name__ == "__main__":
    main()
