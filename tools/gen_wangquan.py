"""把泉驿城试种的枣红皮望泉枣导出为种植、野生和州城共用的树形与资源。"""

import argparse
from io import BytesIO
import json
from pathlib import Path

from PIL import Image, ImageDraw

from tools.language_assets import load_language, language_text
from tools.residence_study.sand_tree import RADIUS, WATER_HEIGHT, fruit_positions, grown_tree
from tools.residence_study.sand_tree_art import BARK, bunch, leaf_elements, leaf_tip, materials, pixel_art


ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "src/main/resources"
DATA = RES / "data/yuanxian"
ART = RES / "assets/yuanxian"
NAMES = {
    "wangquan_log": "望泉枣原木", "stripped_wangquan_log": "去皮望泉枣原木",
    "wangquan_planks": "望泉枣木板", "wangquan_stairs": "望泉枣木楼梯",
    "wangquan_slab": "望泉枣木台阶", "wangquan_door": "望泉枣木门",
    "wangquan_lattice": "望泉枣木格窗", "wangquan_fence": "望泉枣木栅栏",
    "wangquan_fence_gate": "望泉枣木栅栏门", "wangquan_sapling": "望泉枣树苗",
    "wangquan_leaves": "望泉枣树叶", "wangquan_cluster": "望泉枣串",
}
FACES = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}


def layout(turn):
    tree = grown_tree(turn)
    cells = []
    for (x, y, z), state in sorted(tree.items(), key=lambda pair: pair[0][1]):
        block = state.replace("study:", "yuanxian:")
        if "_leaves[" in state:
            tip = leaf_tip(x, y, z, tree.get((x, y-1, z), ""))
            block = block[:-1]+f",tip={tip//6}]"
        elif (x, y, z) == (0, 0, 0):
            block = block[:-1]+f",form={turn+1}]"
        cells.append((x, y, z, block))
    palette = sorted({state for *_, state in cells})
    positions = {name: list(fruit_positions(tree, tree, (0, 0), side)) for name, side in FACES.items()}
    if any(not 1 <= len(points) <= 3 for points in positions.values()):
        raise ValueError(("望泉枣缺少可用果枝", turn))
    return {"palette": palette, "cells": [[x,y,z,palette.index(state)] for x,y,z,state in cells],
            "fruit": positions}


def textures(bark):
    _, colors, rows = BARK[bark]
    yield "wangquan_log", pixel_art(colors, rows)
    end = Image.new("RGBA", (16, 16), "#713e2b")
    draw = ImageDraw.Draw(end)
    for d, ink in enumerate(("9e5833","e3a663","ce8749","ebb472","cf8e50","e5a667","bc6e3d")):
        draw.rounded_rectangle((d+1, d+1, 14-d, 14-d), radius=2, fill="#"+ink)
    yield "wangquan_log_top", end
    yield "stripped_wangquan_log_top", end.crop((1,1,15,15)).resize((16,16),Image.Resampling.NEAREST)
    planks = Image.new("RGBA", (16,16), "#d09655")
    boards = ImageDraw.Draw(planks)
    for row, cut in enumerate((4, 13, 8, 0)):
        y = 4*row
        boards.line((0,y,15,y), fill="#e2a963")
        boards.line((0,y+3,15,y+3), fill="#90532f")
        boards.line((cut,y,cut,y+2), fill="#995631")
        for dx, dy, length, ink in ((3,1,4,"bc783e"),(7,2,3,"dda15e"),(11,1,2,"e8ae66")):
            for i in range(length):
                boards.point(((cut+dx+i)%16,y+dy), fill="#"+ink)
    yield "wangquan_planks", planks
    yield "stripped_wangquan_log", pixel_art("ad683c bf7a46 d28d50 de9e5e edb378 f6c280", rows)
    lattice = Image.new("RGBA", (16,16))
    bars = ImageDraw.Draw(lattice)
    for n in (0,7,14):
        bars.rectangle((n,0,n+1,15), fill="#80422a")
        bars.line((n,0,n,15), fill="#cd8750")
    for n in (2,11):
        bars.rectangle((0,n,15,n+1), fill="#88472c")
        bars.line((0,n,15,n), fill="#df9e60")
    yield "wangquan_lattice", lattice
    for half in ("top","bottom"):
        door = lattice.copy() if half=="top" else planks.transpose(Image.Transpose.ROTATE_90)
        d = ImageDraw.Draw(door)
        d.rectangle((0,0,15,15), outline="#713825", width=2)
        d.rectangle((1,1,14,14), outline="#aa6039")
        d.line((2,3,2,12), fill="#e8ac68")
        if half=="bottom":
            d.rectangle((11,2,13,5), fill="#7b4029")
            d.rectangle((11,2,12,4), fill="#edc173")
        yield "wangquan_door_"+half, door
    for name, tile in materials():
        # 果柄和果面的小色块占满整张 UV。整数倍铺成 16 像素，避免压低图集的 mip 层数。
        if tile.width < 16:
            tile = tile.resize((16, 16), Image.Resampling.NEAREST)
        yield "wangquan_"+("sapling" if name == "shoot" else name), tile


def wood_models(put):
    # 沿用仓库的 1.21.1 标准木作几何；贴图、树叶和挂果模型由望泉枣自己提供。
    templates = json.loads((ROOT/"tools/ningyuan_tree/vanilla_templates.json").read_bytes())
    for path, entry in templates.items():
        stem = Path(path).stem
        if not (stem in ("oak_log","oak_log_horizontal","stripped_oak_log","stripped_oak_log_horizontal",
                         "oak_planks","oak_sapling") or stem.startswith(("oak_slab","oak_stairs","oak_door","oak_fence","iron_bars"))):
            continue
        target = path.replace("assets/minecraft/", "").replace("oak", "wangquan").replace("iron_bars","wangquan_lattice")
        raw = json.dumps(entry).replace("minecraft:block/stripped_oak","yuanxian:block/stripped_wangquan")
        raw = raw.replace("minecraft:block/oak","yuanxian:block/wangquan").replace("minecraft:block/iron_bars","yuanxian:block/wangquan_lattice")
        model = json.loads(raw.replace('"block/iron_bars"', '"yuanxian:block/wangquan_lattice"'))
        if target.startswith("models/") and any(kind in stem for kind in ("door","iron_bars","sapling")):
            model["render_type"] = "minecraft:cutout"
        put(ART/target, model)


def canopy_models(put):
    def model(name, elements, particle, replacements):
        keys = set()
        for e in elements:
            for face in e["faces"].values():
                key = face["texture"].removeprefix("study:").removeprefix("#")
                face["texture"] = "#"+key
                keys.add(key)
        ref = "yuanxian:block/wangquan_"+name
        textures = {k: "yuanxian:block/wangquan_"+replacements.get(k,k) for k in sorted(keys)}
        textures["particle"] = textures[particle]
        put(ART/f"models/block/wangquan_{name}.json", {"render_type":"minecraft:cutout", "textures":textures, "elements":elements})
        return ref

    leaves = {}
    for shade in range(3):
        for tip in range(3):
            key = "leaves"+str(shade)
            resource = model(f"leaves_{shade}_{tip}",list(leaf_elements(key,tip*6)),key,{})
            for distance in range(1,8):
                if min(2,distance-1) == shade:
                    leaves[f"distance={distance},tip={tip}"] = [{"model":resource,"y":turn*90} for turn in range(4)]
    put(ART/"blockstates/wangquan_leaves.json", {"variants":leaves})
    variants = {}
    for age in range(3):
        replacements = {"red":"leaves2","amber":"leaves1","red_end":"leaves1","amber_end":"leaves0"} if age==0 else (
            {"red":"amber","red_end":"amber_end"} if age==1 else {})
        resource = model(f"cluster_{age}",list(bunch()),"red",replacements)
        variants[f"age={age}"] = [{"model":resource,"y":turn*90} for turn in range(4)]
    put(ART/"blockstates/wangquan_cluster.json", {"variants":variants})


def drops_and_crafting(put, rules):
    silk = {"condition":"minecraft:any_of","terms":[{"condition":"minecraft:match_tool","predicate":{"items":"minecraft:shears"}},
            {"condition":"minecraft:match_tool","predicate":{"predicates":{"minecraft:enchantments":[
                {"enchantments":"minecraft:silk_touch","levels":{"min":1}}]}}}]}
    for name in NAMES:
        def state(**props):
            return {"condition":"minecraft:block_state_property","block":"yuanxian:"+name,"properties":props}
        item = {"type":"minecraft:item","name":"yuanxian:"+name}
        if name == "wangquan_leaves":
            item = {"type":"minecraft:alternatives","children":[dict(item, conditions=[silk]),
                {"type":"minecraft:item","name":"yuanxian:wangquan_sapling",
                 "conditions":[{"condition":"minecraft:random_chance","chance":rules["sapling_chance"]}]}]}
        elif name == "wangquan_cluster":
            item.update(name="yuanxian:wangquan_date",conditions=[state(age="2")],
                        functions=[{"function":"minecraft:set_count","count":rules["fruit"]["harvest"]}])
        elif name == "wangquan_slab":
            item["functions"] = [{"function":"minecraft:set_count","count":2,"conditions":[state(type="double")]}]
        elif name == "wangquan_door":
            item["conditions"] = [state(half="lower")]
        put(DATA/f"loot_table/blocks/{name}.json", {"type":"minecraft:block","pools":[{"rolls":1,"entries":[item],
            "conditions":[{"condition":"minecraft:survives_explosion"}]}]})
    put(DATA/"recipe/wangquan_planks.json", {"type":"minecraft:crafting_shapeless","category":"building",
        "ingredients":[{"tag":"yuanxian:wangquan_logs"}],"result":{"id":"yuanxian:wangquan_planks","count":4}})
    for product, count, pattern in (
        ("stairs",4,["P  ","PP ","PPP"]), ("slab",6,["PPP"]), ("door",3,["PP","PP","PP"]),
        ("fence",3,["PSP","PSP"]), ("fence_gate",1,["SPS","SPS"]), ("lattice",6,["PPP","SSS","PPP"])):
        keys = {"P":{"item":"yuanxian:wangquan_planks"}}
        if "S" in "".join(pattern):
            keys["S"] = {"item":"minecraft:stick"}
        put(DATA/f"recipe/wangquan_{product}.json", {"type":"minecraft:crafting_shaped","category":"building",
            "pattern":pattern,"key":keys,"result":{"id":"yuanxian:wangquan_"+product,"count":count}})


def tags(put):
    groups = {"logs":["#yuanxian:wangquan_logs"],"logs_that_burn":["#yuanxian:wangquan_logs"],
              "wooden_stairs":["stairs"],"wooden_slabs":["slab"],"wooden_doors":["door"],"wooden_fences":["fence"],
              "fence_gates":["fence_gate"],"planks":["planks"],"leaves":["leaves"],"saplings":["sapling"]}
    for kind in ("block","item"):
        put(DATA/f"tags/{kind}/wangquan_logs.json", {"replace":False,"values":["yuanxian:wangquan_log","yuanxian:stripped_wangquan_log"]})
        for key, ids in groups.items():
            path = RES/f"data/minecraft/tags/{kind}/{key}.json"
            data = json.loads(path.read_bytes())
            additions = [k if k.startswith("#") else "yuanxian:wangquan_"+k for k in ids]
            data["values"] = list(dict.fromkeys(data["values"] + additions))
            put(path,data)
    path = RES/"data/minecraft/tags/block/mineable/axe.json"
    data = json.loads(path.read_bytes())
    wood = ["yuanxian:"+k for k in NAMES if not k.endswith(("leaves","sapling","cluster"))]
    data["values"] = list(dict.fromkeys(data["values"] + wood))
    put(path,data)


def outputs():
    files = {}
    def put(path,data):
        files[path] = (json.dumps(data,ensure_ascii=False,indent=2)+"\n").encode()

    def picture(path,image):
        output = BytesIO()
        image.save(output,"PNG")
        files[path] = output.getvalue()

    rules = json.loads((ROOT/"blueprints/wangquan.json").read_bytes())
    tiles = dict(textures(rules["bark"]))
    for name, tile in tiles.items():
        picture(ART/f"textures/block/{name}.png",tile)
    wood_models(put)
    canopy_models(put)
    for name in NAMES.keys()-{"wangquan_cluster"}:
        parent = {"wangquan_fence":"wangquan_fence_inventory","wangquan_leaves":"wangquan_leaves_1_0"}.get(name,name)
        model = {"parent":"yuanxian:block/"+parent}
        if name in ("wangquan_sapling","wangquan_door","wangquan_lattice"):
            model = {"parent":"minecraft:item/generated","textures":{"layer0":"yuanxian:block/"+name}}
            if name == "wangquan_door":
                image = Image.new("RGBA",(16,16))
                for y, half in enumerate(("top","bottom")):
                    image.paste(tiles["wangquan_door_"+half].resize((8,8),Image.Resampling.NEAREST),(4,y*8))
                picture(ART/"textures/item/wangquan_door.png",image)
                model["textures"]["layer0"] = "yuanxian:item/wangquan_door"
        put(ART/f"models/item/{name}.json",model)
    picture(ART/"textures/item/wangquan_date.png",pixel_art("512024 822025 b82b20 e05320 f69939 ffdd85 795632 559358 9bb75f", """
................
..........68....
.........66888..
......7766..7...
....87760.......
...88.00000.....
....00233210....
....02344420....
...023553320....
...023432210....
...023322210....
...02222210.....
...01222110.....
....011110......
.....0000.......
................
"""))
    put(ART/"models/item/wangquan_date.json",{"parent":"minecraft:item/generated","textures":{"layer0":"yuanxian:item/wangquan_date"}})
    drops_and_crafting(put,rules)
    tags(put)
    world = rules["worldgen"]
    put(DATA/"worldgen/configured_feature/wangquan_tree.json", {"type":"yuanxian:wangquan_tree","config":{}})
    put(DATA/"worldgen/placed_feature/wangquan_tree.json",{"feature":"yuanxian:wangquan_tree","placement":[
        {"type":"minecraft:rarity_filter","chance":world["rarity"]},{"type":"minecraft:in_square"},
        {"type":"minecraft:heightmap","heightmap":"OCEAN_FLOOR"},{"type":"minecraft:biome"}]})
    put(DATA/"neoforge/biome_modifier/wangquan_tree.json", {"type":"neoforge:add_features","biomes":world["biomes"],
        "features":"yuanxian:wangquan_tree","step":"vegetal_decoration"})
    plans = {"radius":RADIUS,"water_height":WATER_HEIGHT,"fruit":rules["fruit"],"forms":[layout(i) for i in range(4)]}
    files[DATA/"orchard/wangquan.json"] = (json.dumps(plans,separators=(",",":"))+"\n").encode()
    path = ART/"lang/zh_cn.json"
    current = load_language(path.read_text())
    names = {"block.yuanxian."+k:v for k,v in NAMES.items()}
    names.update({"item.yuanxian.wangquan_date":"望泉枣", "tooltip.yuanxian.wangquan_sapling":"可种在沙子或红沙上，临水的一侧会挂枣。"})
    files[path] = language_text(current,current|names).encode()
    return files


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check",action="store_true")
    changed = []
    check = parser.parse_args().check
    for path, data in outputs().items():
        if path.is_file() and path.read_bytes() == data:
            continue
        changed.append(path.relative_to(ROOT))
        if not check:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    if check and changed:
        raise SystemExit(f"望泉枣资源未同步：{changed[:10]}")
    print("望泉枣资源变动",len(changed))
