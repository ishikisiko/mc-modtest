"""Generate logistics block models, plugin icons, and recipes."""
from __future__ import annotations

import argparse
import json
from pathlib import Path

from tools.gen_alchemy_assets import png
from tools.language_assets import language_text, load_language

ROOT = Path(__file__).resolve().parents[2]
ART = Path(__file__).with_name("geometry.json")
ARRAY_ART = Path(__file__).with_name("space_array_shapes.json")
RESOURCES = Path("src/main/resources")
ASSETS = Path("assets/yuanxian")
DATA = Path("data/yuanxian")
NAMES = {
    "block.yuanxian.transport_pipe": "传输管",
    "block.yuanxian.logistics_interface": "物流接口",
    "item.yuanxian.logistics_filter": "过滤插件",
    "item.yuanxian.logistics_speed": "一阶速度插件",
    "item.yuanxian.logistics_speed_2": "二阶速度插件",
    "item.yuanxian.logistics_speed_3": "三阶速度插件",
    "item.yuanxian.logistics_capacity": "扩容插件",
    "message.yuanxian.logistics.extract": "物流接口已设为抽取",
    "message.yuanxian.logistics.store": "物流接口已设为存放",
    "message.yuanxian.logistics.empty": "接口内没有暂存物品",
    "message.yuanxian.logistics.claimed": "已取回 %s 件暂存物品",
    "message.yuanxian.logistics.inventory_full": "背包没有空位，物品仍留在接口中",
    "gui.yuanxian.logistics.extract": "抽取",
    "gui.yuanxian.logistics.store": "存放",
    "gui.yuanxian.logistics.allow": "白名单",
    "gui.yuanxian.logistics.deny": "黑名单",
    "gui.yuanxian.logistics.tag": "标签",
    "gui.yuanxian.logistics.add": "添加",
    "gui.yuanxian.logistics.filter_slot": "过滤插件",
    "gui.yuanxian.logistics.upgrade_slot": "运输插件",
    "gui.yuanxian.logistics.to_network": "设备 → 管网",
    "gui.yuanxian.logistics.to_device": "设备 ← 管网",
    "gui.yuanxian.logistics.enabled": "过滤已启用",
    "gui.yuanxian.logistics.empty_allow": "白名单为空",
    "gui.yuanxian.logistics.pass": "默认放行",
    "gui.yuanxian.logistics.filter_title": "过滤规则",
    "gui.yuanxian.logistics.extract_only": "抽取时生效",
    "gui.yuanxian.logistics.rate": "%s刻/%s件",
    "gui.yuanxian.logistics.rule_hint": "左键记录 · 右键清除",
    "gui.yuanxian.logistics.tag_invalid": "没有找到这个物品标签",
    "gui.yuanxian.logistics.tag_full": "过滤槽已满",
    "gui.yuanxian.logistics.tag_duplicate": "已存在这条标签规则",
    "message.yuanxian.spirit_stone_interface.stored": "灵石接口暂存 %s 颗",
    "message.yuanxian.space_array.cargo": "空间阵枢货仓",
    "message.yuanxian.space_array.fuel": "阵枢内有 %s 颗灵石",
    "message.yuanxian.space_array.formed": "阵台已成型，阵枢内有 %s 颗灵石",
    "message.yuanxian.space_array.unformed": "阵台尚未成型",
    "message.yuanxian.space_array.missing": "阵台尚未成型，请检查 (%s, %s, %s)",
}
BLOCKS = ("transport_pipe", "logistics_interface")


def plugin_recipe(material):
    return [" C ", "CMC", " R "], {"C": "minecraft:copper_ingot", "M": material, "R": "minecraft:redstone"}


def speed_recipe(stone):
    return ["S S", " P ", "S S"], {"S": stone, "P": "yuanxian:talisman_paper"}


PLUGINS = {
    "logistics_filter": (plugin_recipe("minecraft:paper"), ("386452", "7eb499", "dbedd2"), (
        "...44...", "..4234..", ".423234.", "42323234", "43232324", ".432234.", "..4334..", "...44...",
    )),
    "logistics_speed": (speed_recipe("yuanxian:low_grade_spirit_stone"), ("514b2d", "ae9c55", "f5e399"), (
        "4......4", "2..44..2", "...43...", "...43...", "...43...", "...43...", "2.4334.2", "4......4",
    )),
    "logistics_speed_2": (speed_recipe("yuanxian:medium_grade_spirit_stone"), ("2c5856", "5fa7a0", "d2f0df"), (
        "4......4", "2.444..2", ".....4..", "...44...", "..43....", "..4444..", "2......2", "4......4",
    )),
    "logistics_speed_3": (speed_recipe("yuanxian:high_grade_spirit_stone"), ("523767", "9569b8", "f2d5fc"), (
        "4......4", "2.4444.2", ".....4..", "...444..", ".....4..", "..4444..", "2......2", "4......4",
    )),
    "logistics_capacity": (plugin_recipe("minecraft:hopper"), ("3c5464", "7796a6", "c4edf0"), (
        "...44...", "..4334..", ".422224.", "43333334", "42222224", ".433334.", "..4224..", "...44...",
    )),
}
DIRECTIONS = {"E": (1, 0, 0), "W": (-1, 0, 0), "S": (0, 0, 1), "N": (0, 0, -1),
              "U": (0, 1, 0), "D": (0, -1, 0)}
FACES = dict(E="east", W="west", S="south", N="north", U="up", D="down")


def direction(vector):
    return next(key for key, direction in DIRECTIONS.items() if direction == vector)


def rotate(x, y, z, facing):
    """Rotate the west-side wide flange and all attached parts as one assembly."""
    return {
        "W": (x, y, z), "E": (-x, y, -z), "N": (-z, y, x),
        "S": (z, y, -x), "U": (y, -x, z), "D": (-y, x, z),
    }[facing]


def transform(rows, facing):
    for x, y, z, w, h, d, material in rows:
        a = rotate(x, y, z, facing)
        b = rotate(x + w, y + h, z + d, facing)
        yield [*(min(lo, hi) for lo, hi in zip(a, b)), *(abs(hi-lo) for lo, hi in zip(a, b)), material]


def model(rows, particle):
    elements = []
    for x, y, z, w, h, d, material in rows:
        lo = [round(v + 8, 3) for v in (x, y, z)]
        hi = [round(v + 8, 3) for v in (x+w, y+h, z+d)]
        assert all(0 <= a < b <= 16 for a, b in zip(lo, hi)), (lo, hi)
        u, v, t = lo
        a, b, c = hi
        coords = {
            "up": [u, t, a, c], "down": [u, 16-c, a, 16-t],
            "north": [16-a, 16-b, 16-u, 16-v], "south": [u, 16-b, a, 16-v],
            "west": [t, 16-b, c, 16-v], "east": [16-c, 16-b, 16-t, 16-v],
        }
        elements.append({"from": lo, "to": hi, "faces": {
            face: {"uv": uv, "texture": "#" + material} for face, uv in coords.items()
        }})
    textures = {name: "yuanxian:block/logistics/" + name.lower() for name in
                sorted({particle} | {element["faces"]["up"]["texture"][1:] for element in elements})}
    textures["particle"] = "#" + particle
    return {"parent": "minecraft:block/block", "textures": textures, "elements": elements}


def noise(x, y, seed):
    mask = 2**32 - 1
    n = (((x + 16) * 374761393) ^ ((y + 16) * 668265263) ^ ((seed + 5) * 1274126177)) & mask
    return (((n ^ (n >> 13)) * 1274126177) & mask) % 1000 / 1000


def texture(name, palette, seed):
    rows = []
    for y in range(16):
        row = []
        for x in range(16):
            n = noise(x, y, seed)
            cluster = noise(x//4, y//4, seed)
            tone = 2 if cluster > .83 else 1 if cluster > .46 else 0
            if y == 12 and n > .38 and name in ("copper", "trim", "darkCu", "patina", "bronze"):
                tone = 3
            if (y == 4 and n > .45) or n > .989:
                tone = 2
            oxide = name == "copper" and cluster < .16 and ((y == 1 and x % 4 < 2) or (y == 2 and x % 4 == 0))
            rgb = "667e69" if oxide else palette[tone][1:]
            row.append((*bytes.fromhex(rgb), 255))
        rows.append(row)
    return png(rows)


def encode(obj):
    return (json.dumps(obj, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def plugin_texture(colors, motif):
    palette = {
        "0": (0, 0, 0, 0),
        "1": (56, 43, 34, 255),
        "2": (*bytes.fromhex(colors[0]), 255),
        "3": (*bytes.fromhex(colors[1]), 255),
        "4": (*bytes.fromhex(colors[2]), 255),
        "5": (139, 102, 61, 255),
        "6": (216, 172, 103, 255),
        ".": (46, 56, 47, 255),
    }
    shell = [
        "0000000000000000", "0011111111111100", "0156666666666510",
        "0165........5610", "0165" + motif[0] + "5610", "0165" + motif[1] + "5610",
        "0155" + motif[2] + "5510", "0155" + motif[3] + "5510",
        "0155" + motif[4] + "5510", "0155" + motif[5] + "5510",
        "0155" + motif[6] + "5510", "0165" + motif[7] + "5610",
        "0165........5610", "0155555555555510", "0011111111111100", "0000000000000000",
    ]
    return png([[palette[pixel] for pixel in line] for line in shell])


def array_orientation(rows, facing):
    def rotate(x, y, z):
        return {
            "south": (x, y, z), "west": (-z, y, x), "north": (-x, y, -z), "east": (z, y, -x),
            "up": (x, z, -y), "down": (x, -z, y),
        }[facing]

    for x, y, z, w, h, d, material in rows:
        a = rotate(x, y - 8, z)
        b = rotate(x + w, y + h - 8, z + d)
        yield [*(min(lo, hi) for lo, hi in zip(a, b, strict=True)),
               *(abs(hi - lo) for lo, hi in zip(a, b, strict=True)), material]


ARRAY_RECIPES = {
    "ring": (["minecraft:smooth_stone", "minecraft:copper_ingot"], 2),
    "foot": (["yuanxian:space_array_stone", "minecraft:stone_bricks"], 1),
    "post": (["yuanxian:space_array_pillar_base", "yuanxian:low_grade_spirit_stone"], 1),
    "focus": (["minecraft:amethyst_shard", "yuanxian:medium_grade_spirit_stone"], 1),
    "port": (["yuanxian:space_array_stone", "minecraft:hopper"], 1),
    "fuel": (["minecraft:smooth_stone", "minecraft:hopper", "yuanxian:low_grade_spirit_stone"], 1),
}


def recipe_ids(array_art):
    return set(BLOCKS) | PLUGINS.keys() | {
        part["id"] for role, part in array_art["parts"].items() if role in ARRAY_RECIPES
    }


def array_files(art, handled_materials):
    output = {}
    for i, (name, palette) in enumerate(art["material"].items()):
        if name not in handled_materials:
            output[ASSETS / f"textures/block/logistics/{name.lower()}.png"] = texture(name, palette, i)
    directions = ("south", "west", "north", "east", "up", "down")
    for role, part in art["parts"].items():
        block = part["id"]
        model_id = f"yuanxian:block/logistics/{block}"
        directional = role in ("port", "fuel")
        variants = {}
        for facing in directions if directional else ("south",):
            suffix = "" if facing == "south" else "_" + facing
            path = ASSETS / "models/block/logistics" / f"{block}{suffix}.json"
            output[path] = encode(model(array_orientation(part["boxes"], facing), "stone"))
            variants[f"facing={facing}" if directional else ""] = {"model": model_id + suffix}
        if role == "core":
            variants = {f"formed={value}": {"model": model_id} for value in ("false", "true")}
        output[ASSETS / f"blockstates/{block}.json"] = encode({"variants": variants})
        output[ASSETS / f"models/item/{block}.json"] = encode({"parent": model_id})
        result = "yuanxian:" + block
        output[DATA / f"loot_table/blocks/{block}.json"] = encode({
            "type": "minecraft:block", "pools": [{"rolls": 1,
                "entries": [{"type": "minecraft:item", "name": result}],
                "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        })
        if role not in ARRAY_RECIPES:
            continue
        ingredients, count = ARRAY_RECIPES[role]
        output[DATA / f"recipe/{block}.json"] = encode({
            "type": "minecraft:crafting_shapeless", "category": "redstone",
            "ingredients": [{"item": item} for item in ingredients], "result": {"id": result, "count": count},
        })
        output[DATA / f"advancement/recipes/redstone/{block}.json"] = encode({
            "parent": "minecraft:recipes/root",
            "criteria": {
                "has_material": {"trigger": "minecraft:inventory_changed",
                                 "conditions": {"items": [{"items": ingredients[0]}]}},
                "has_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipe": result}},
            },
            "requirements": [["has_material", "has_recipe"]],
            "rewards": {"recipes": [result]},
        })
    return output


def files(array_art):
    art = json.loads(ART.read_text(encoding="utf-8"))
    output = {}
    assets = ASSETS / "models/block/logistics"
    for i, (name, palette) in enumerate(art["material"].items()):
        output[ASSETS / f"textures/block/logistics/{name.lower()}.png"] = texture(name, palette, i)

    def add_model(name, rows, particle="copper", facing="W"):
        output[assets / (name + ".json")] = encode(model(transform(rows, facing), particle))
        return {"model": "yuanxian:block/logistics/" + name}

    def assemble(parts, openings):
        return parts["body"] + [row for d in parts["caps"] for row in
                                (parts["arms"] if d in openings else parts["caps"])[d]]

    pipe = art["pipe"]
    parts = [{"apply": add_model("pipe_body", pipe["body"])}]
    for d, face in FACES.items():
        for state, key in (("true", "arms"), ("false", "caps")):
            parts.append({"when": {face: state}, "apply": add_model(f"pipe_{key}_{face}", pipe[key][d])})
    output[ASSETS / "blockstates/transport_pipe.json"] = encode({"multipart": parts})
    pipe_item = add_model("pipe_item", assemble(pipe, {"E", "W"}))

    parts = []
    for facing, device_face in FACES.items():
        for mode, data in art["interface"].items():
            paired = {"facing": device_face, "extracting": str(mode == "extract").lower()}
            name = f"interface_{mode}_{device_face}"
            parts.append({"when": paired, "apply": add_model(name, data["body"], "patina", facing)})
            for local, arm in data["arms"].items():
                world = FACES[direction(rotate(*DIRECTIONS[local], facing))]
                # The open arm geometry does not depend on the selected transfer mode.
                if mode == "store":
                    parts.append({"when": {"facing": device_face, world: "true"},
                                  "apply": add_model(f"interface_arm_{device_face}_{world}", arm, "patina", facing)})
                parts.append({"when": {**paired, world: "false"},
                              "apply": add_model(f"{name}_cap_{world}", data["caps"][local], "patina", facing)})
    output[ASSETS / "blockstates/logistics_interface.json"] = encode({"multipart": parts})
    interface_item = add_model("interface_item", assemble(art["interface"]["store"], {"E"}), "patina")

    recipes = {
        "transport_pipe": (["CCC", "   ", "CCC"], {"C": "minecraft:copper_ingot"}, 16),
        "logistics_interface": ([" C ", "PHP", " R "], {"C": "minecraft:copper_ingot",
                                "P": "yuanxian:transport_pipe", "H": "minecraft:hopper", "R": "minecraft:redstone"}, 1),
    }
    for block, item in zip(BLOCKS, (pipe_item, interface_item), strict=True):
        output[ASSETS / f"models/item/{block}.json"] = encode({"parent": item["model"]})
        pattern, key, count = recipes[block]
        output[DATA / f"recipe/{block}.json"] = encode({
            "type": "minecraft:crafting_shaped", "category": "redstone", "pattern": pattern,
            "key": {symbol: {"item": stack} for symbol, stack in key.items()},
            "result": {"id": "yuanxian:" + block, "count": count},
        })
        output[DATA / f"loot_table/blocks/{block}.json"] = encode({
            "type": "minecraft:block", "pools": [{"rolls": 1,
                "entries": [{"type": "minecraft:item", "name": "yuanxian:" + block}],
                "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        })
        result = "yuanxian:" + block
        material = "minecraft:copper_ingot" if block == "transport_pipe" else "yuanxian:transport_pipe"
        output[DATA / f"advancement/recipes/redstone/{block}.json"] = encode({
            "parent": "minecraft:recipes/root",
            "criteria": {
                "has_material": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": material}]}},
                "has_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipe": result}},
            },
            "requirements": [["has_material", "has_recipe"]],
            "rewards": {"recipes": [result]},
        })
    for name, ((pattern, ingredients), colors, motif) in PLUGINS.items():
        output[ASSETS / f"textures/item/{name}.png"] = plugin_texture(colors, motif)
        output[ASSETS / f"models/item/{name}.json"] = encode({
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"yuanxian:item/{name}"},
        })
        result = "yuanxian:" + name
        output[DATA / f"recipe/{name}.json"] = encode({
            "type": "minecraft:crafting_shaped", "category": "redstone",
            "pattern": pattern,
            "key": {symbol: {"item": item} for symbol, item in ingredients.items()},
            "result": {"id": result, "count": 1},
        })
        output[DATA / f"advancement/recipes/redstone/{name}.json"] = encode({
            "parent": "minecraft:recipes/root",
            "criteria": {
                "has_interface": {"trigger": "minecraft:inventory_changed",
                                  "conditions": {"items": [{"items": "yuanxian:logistics_interface"}]}},
                "has_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipe": result}},
            },
            "requirements": [["has_interface", "has_recipe"]],
            "rewards": {"recipes": [result]},
        })
    return output | array_files(array_art, art["material"])


def check_shared_files(sync, array_art):
    language = ROOT / RESOURCES / ASSETS / "lang/zh_cn.json"
    contents = load_language(language.read_text(encoding="utf-8"))
    names = NAMES | {f"block.yuanxian.{part['id']}": part["name"] for part in array_art["parts"].values()}
    translated = language_text(contents, contents | names)
    pickaxe = ROOT / RESOURCES / "data/minecraft/tags/block/mineable/pickaxe.json"
    tag = json.loads(pickaxe.read_text(encoding="utf-8"))
    blocks = [*BLOCKS, *(part["id"] for part in array_art["parts"].values())]
    items = list(dict.fromkeys([*tag["values"], *("yuanxian:" + name for name in blocks)]))
    if sync:
        language.write_text(translated, encoding="utf-8")
        tag["values"] = items
        pickaxe.write_bytes(encode(tag))
    elif any(contents.get(k) != v for k, v in names.items()) or tag["values"] != items:
        raise SystemExit("Run python3 -m tools.logistics.generate --sync")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=ROOT / "build/generated/logistics/resources")
    parser.add_argument("--sync", action="store_true", help="Update shared Chinese names and the pickaxe tag")
    parser.add_argument("--check", action="store_true", help="Compare all generated bytes with the target directory")
    args = parser.parse_args()
    array_art = json.loads(ARRAY_ART.read_text(encoding="utf-8"))
    check_shared_files(args.sync, array_art)
    output = files(array_art)
    for relative, data in output.items():
        path = args.out / relative
        if args.check:
            if not path.is_file() or path.read_bytes() != data:
                raise SystemExit(f"Logistics asset differs: {path}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    print(f"Logistics resources: {len(output)} files")


if __name__ == "__main__":
    main()
