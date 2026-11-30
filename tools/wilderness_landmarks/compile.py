"""Convert the reviewed maquettes to small native block templates."""
from collections import defaultdict
import hashlib
import json
from math import ceil, floor
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
AUTHOR = ROOT / "blueprints/wilderness/landmarks"
RESOURCE = "data/yuanxian/wilderness/landmarks.json"

# Primary block and optional lower/upper half forms for authored courses.
GROUPS = {
    "oak_planks": "oak light_wood wood_end",
    "spruce_planks": "spruce cedar rain_wood tower_pine wood_trim",
    "dark_oak_planks": "dark_oak black_wood roof_back",
    "bamboo_mosaic": "bamboo wet_bamboo",
    "oak_log": "bark",
    "spruce_log": "pine_bark",
    "bricks": "red_brick pagoda_red clay_course",
    "red_nether_bricks": "fired_clay red_rock",
    "cut_red_sandstone": "canyon_stone",
    "smooth_red_sandstone": "dune_stone",
    "smooth_sandstone": "wind_sill reef_lip lotus_carve sandstone",
    "sandstone": "chalk lotus_stone",
    "chiseled_sandstone": "lotus_ash",
    "terracotta": "lotus_oxide",
    "stone_bricks": "dressed pave_light frost_stone",
    "chiseled_stone_bricks": "pave_edge",
    "mossy_cobblestone": "mossstone",
    "cobblestone": "cobble",
    "polished_andesite": "pagoda_wall pagoda_stone_cap ash_sill reef_lime light_brick",
    "andesite": "pagoda_stone",
    "polished_deepslate": "dark_stone slate",
    "deepslate_tiles": "ink_tile ink_tile_deep ink_tile_end dark_tile",
    "deepslate_bricks": "winter_tile winter_tile_rim",
    "polished_blackstone": "basalt ash",
    "dark_prismarine": "forest_shingle rain_tile rain_tile_deep pagoda_glaze_shadow",
    "prismarine_bricks": "teal_tile rain_tile_cap reef_enamel pagoda_glaze",
    "prismarine": "pagoda_glaze_edge",
    "weathered_cut_copper": "verdigris blue_stone",
    "cut_copper": "copper bronze bronze_pat brass",
    "iron_block": "iron",
    "packed_ice": "deep_ice frost",
    "snow_block": "snow",
    "jungle_leaves[persistent=true]": "broadleaf leaf",
    "spruce_leaves[persistent=true]": "conifer pine_tips",
    "oak_leaves[persistent=true]": "yellow_leaf",
    "moss_block": "moss",
    "gravel": "gravel",
    "cyan_stained_glass": "reef_glass",
    "red_terracotta": "lacquer",
    "orange_terracotta": "lacquer_trim pagoda_ochre",
    "mud_bricks": "winter_plaster",
    "white_wool": "white linen paper",
    "light_gray_wool": "dune_fabric",
    "blue_wool": "indigo",
    "green_wool": "green_cloth",
    "yellow_wool": "straw",
    "chain[axis=y]": "rope",
    "sea_lantern": "cool",
    "ochre_froglight": "warm",
    "dead_fire_coral_block": "coral",
    "dead_tube_coral_block": "sea_fan",
}
# Water and vegetation come from the surrounding biome.
OMIT = {"water", "reef_water", "fern", "herb", "flower", "reed", "red_flower"}
PALETTE = {key: block for block, keys in GROUPS.items() for key in keys.split()}
SLABS = set("""oak spruce dark_oak bamboo_mosaic brick red_nether_brick cut_red_sandstone smooth_red_sandstone
smooth_sandstone sandstone stone_brick mossy_cobblestone cobblestone polished_andesite andesite
polished_deepslate deepslate_tile deepslate_brick polished_blackstone dark_prismarine prismarine_brick
prismarine weathered_cut_copper cut_copper mud_brick""".split())
STEMS = {
    "bricks": "brick", "red_nether_bricks": "red_nether_brick", "stone_bricks":"stone_brick",
    "deepslate_tiles":"deepslate_tile", "deepslate_bricks":"deepslate_brick",
    "prismarine_bricks":"prismarine_brick", "mud_bricks":"mud_brick",
}
TILES = {"dark_tile","teal_tile","rain_tile","rain_tile_deep","rain_tile_cap","ink_tile",
         "ink_tile_deep","ink_tile_end","forest_shingle","reef_enamel","winter_tile","winter_tile_rim",
         "pagoda_glaze","pagoda_glaze_edge","pagoda_glaze_shadow"}
FURNITURE = {
    "creek_rest": {"exchange": ("barrel[facing=south]",8,0,4), "guide": ("oak_sign[rotation=0]",5,0,7)},
    "wind_hearth": {"stove": ("yuanxian:kitchen_stove[facing=south]",4,0,4),
                    "board": ("yuanxian:kitchen_board[facing=south]",8,0,4)},
    "shell_beacon": {"beacon": ("lever[face=floor,facing=south]",7,0,7),
                     "guide": ("oak_sign[rotation=0]",4,0,8),
                     "light_left": ("copper_bulb",5,7,4),
                     "light_center": ("copper_bulb",6,7,4),
                     "light_right": ("copper_bulb",7,7,4)},
    "river_note_bridge": {"note_a": ("oak_sign[rotation=0]",5,0,9),
                          "note_b": ("oak_sign[rotation=8]",7,0,1)},
    "snow_watch_tower": {"guide": ("spruce_sign[rotation=0]",10,0,10)},
}


def build_form(form, treasure):
    key = form["id"]
    if key == "root_cable":
        return lift(form, treasure)
    width, depth = form["size"]
    weights = defaultdict(lambda: defaultdict(float))
    heights = defaultdict(list)
    for x0,y0,z0,x1,y1,z1,material in form["parts"]:
        if material in OMIT:
            continue
        assert material in PALETTE, material
        for z in range(floor(z0),ceil(z1)):
            for x in range(floor(x0),ceil(x1)):
                area = (min(x1,x+1)-max(x0,x))*(min(z1,z+1)-max(z0,z))
                for y in range(floor(y0),ceil(y1)):
                    low, high = max(y,y0)-y, min(y+1,y1)-y
                    volume = area*(high-low)
                    if volume < .008:
                        continue
                    pos = x,y,z
                    weights[pos][material] += volume * (2.4 if material in TILES else 1)
                    if area >= .20:
                        heights[pos,material].append((low,high))
    blocks = {}
    for x,y,z,material in form["cells"]:
        if material not in OMIT:
            blocks[x,y,z] = block_id(PALETTE[material])
    for pos, candidates in weights.items():
        name = max(candidates, key=candidates.get)
        if candidates[name] < (.033 if name in TILES else .084):
            continue
        name_id = PALETTE[name]
        pieces = heights[pos,name]
        if pieces:
            lo,hi = min(a for a,b in pieces),max(b for a,b in pieces)
            stem = STEMS.get(name_id, name_id.removesuffix("_planks"))
            if stem in SLABS and hi-lo <= .58:
                name_id = f"{stem}_slab[type={'bottom' if (lo+hi)*.5<=.55 else 'top'}]"
        blocks[pos] = block_id(name_id)
    markers = {}
    for label,(name,x,y,z) in FURNITURE.get(key,{}).items():
        blocks[x,y-1,z] = "minecraft:cobblestone"
        blocks[x,y,z] = block_id(name)
        markers[label] = [x,y,z]

    if key in ("snow_watch_tower","red_wind_tower","pine_pagoda"):
        tower_route(blocks,key)
    elif key == "coral_window":
        coral_room(blocks)
    elif key == "shell_beacon":
        for x in range(5,8):
            blocks[x,7,5]="minecraft:white_stained_glass"
            blocks[x,7,6]="minecraft:air"
    elif key == "reed_landing":
        for x in range(8):
            blocks[x,0,6]="minecraft:oak_slab[type=bottom]" if x<5 else "minecraft:bamboo_mosaic_slab[type=bottom]"
            clear_head(blocks,x,1,6)
        markers["raft"] = [9,0,6]
    elif key == "river_note_bridge":
        for z in range(depth):
            end=z in (0,depth-1)
            blocks[6,-1 if end else 0,z] = f"minecraft:stone_brick_slab[type={'top' if end else 'bottom'}]"
            clear_head(blocks,6,0 if end else 1,z)
    if key not in ("coral_window","reed_landing"):
        add_entry(blocks, form["entry"], width, depth)
    return packed(form, blocks, markers, treasure)


def block_id(name):
    return name if ":" in name else "minecraft:"+name


def clear_head(blocks,x,y,z,height=2):
    for h in range(y,y+height):
        blocks[x,h,z] = "minecraft:air"


def add_entry(blocks,entry,w,d):
    x,y,z = map(floor,entry)
    if y < 0:
        return
    clear_head(blocks,x,y+1,z)
    if (x,y-1,z) not in blocks and (x,y,z) not in blocks:
        blocks[x,y-1,z] = "minecraft:gravel"


def tower_route(blocks, key):
    # The preview has half-voxel steps. The native stair blocks keep both landings
    # at whole-block levels and retain the visible deck opening.
    if key == "snow_watch_tower":
        near,mid,top,x1,x2,front,rear = 2,5,9,4,8,9,4
        wood="oak"
    elif key == "red_wind_tower":
        near,mid,top,x1,x2,front,rear = 1,5,9,5,8,10,4
        wood="smooth_sandstone"
    else:
        near,mid,top,x1,x2,front,rear = 2,6,9,5,8,11,5
        wood="oak"
    floor_id=block_id(wood if wood!="oak" else "oak_planks")
    center = (x1+x2)//2
    for x in range(x1,x2+1):
        for z in (front-1,front):
            blocks[x,near-1,z] = floor_id
            clear_head(blocks,x,near,z,3)
        for z in (rear-1,rear):
            blocks[x,mid-1,z] = floor_id
            clear_head(blocks,x,mid,z,3)
    for z in range(front,front+2):
        blocks[center,near-1,z]=floor_id
        clear_head(blocks,center,near,z,3)
    for n in range(mid-near):
        z = rear+mid-near-n
        blocks[x1,near+n,z]=block_id(f"{wood}_stairs[facing=north]")
        clear_head(blocks,x1,near+n+1,z,3)
    for n in range(top-mid):
        z = rear+1+n
        blocks[x2,mid+n,z]=block_id(f"{wood}_stairs[facing=south]")
        clear_head(blocks,x2,mid+n+1,z,3)
    z = rear+1+top-mid
    for x in range(center,x2+1):
        blocks[x,top-1,z]=floor_id
        clear_head(blocks,x,top,z)
    if key=="snow_watch_tower":
        blocks[center,1,front+1]="minecraft:polished_andesite_stairs[facing=north]"
    if key=="red_wind_tower":
        clear_head(blocks,center,near,front+1,3)


def coral_room(blocks):
    for x in range(4,12):
        for z in range(3,8):
            blocks[x,-3,z]="minecraft:polished_andesite"
            for y in (-2,-1):
                if 4<=z<=6 and x<=10:
                    blocks[x,y,z]="minecraft:air"
                else:
                    blocks[x,y,z]="minecraft:cyan_stained_glass" if z==7 or x==11 else "minecraft:stone_bricks"
            blocks[x,0,z]="minecraft:prismarine_bricks"
    for x in (2,3):
        for y,half in ((-2,"lower"),(-1,"upper")):
            blocks[x,y,5]=f"minecraft:oak_door[facing=east,half={half},hinge=left,open=false,powered=false]"
        for z in (4,6):
            for y in (-2,-1):
                blocks[x,y,z]="minecraft:stone_bricks"
        blocks[x,-3,5]="minecraft:stone_bricks"
        blocks[x,0,5]="minecraft:prismarine_bricks"


def lift(form, treasure):
    # Each terminal faces out from its own landing into the three-wide cable path.
    form = {**form, "size":[16,16], "entry":[1,18,12], "surface":[[0]*16 for _ in range(16)]}
    blocks = {}
    markers = {"lift_low":[14,0,6],"lift_high":[0,18,10],"lower_entry":[15,0,4],"upper_entry":[1,18,12],
               "lift_low_center":[11,0,4],"lift_high_center":[3,18,12]}
    for upper,x0,y0,z0,facing,xa,xb,za,zb in (
        (False,14,0,6,"west",13,16,2,8),(True,0,18,10,"east",0,2,9,15),
    ):
        side=-1 if facing=="west" else 1
        for x in range(xa,xb):
            for z in range(za,zb):
                blocks[x,y0-1,z]="minecraft:spruce_planks"
                clear_head(blocks,x,y0,z)
        blocks[x0,y0,z0]=f"yuanxian:sect_lift_terminal[facing={facing},upper={str(upper).lower()},wide=true]"
        for dz in (1,2,3):
            blocks[x0+side,y0,z0+side*dz]=f"yuanxian:sect_lift_gate[facing={facing},open=false]"
        for x,z in ((xa,za),(xa,zb-1),(xb-1,za),(xb-1,zb-1)):
            for y in range(y0-2,y0+4):
                blocks[x,y,z]="minecraft:spruce_log"
            blocks[x,y0+3,z]="minecraft:lantern"
        for x in range(xa,xb):
            for z in range(za,zb):
                blocks[x,y0+4,z]="minecraft:dark_prismarine_slab[type=bottom]"
    # The paired stays attach to posts above both roofs, clear of the moving deck.
    for low_z in (2,6):
        high_z=low_z+8
        for y in range(4,9):
            blocks[13,y,low_z]="minecraft:spruce_fence"
        blocks[12,8,low_z]="minecraft:chain[axis=x]"
        for y in range(22,25):
            blocks[1,y,high_z]="minecraft:spruce_fence"
        blocks[2,24,high_z]="minecraft:chain[axis=x]"
        for n in range(9):
            x,y,z=11-n,8+n*2,low_z+n
            blocks[x,y,z]="minecraft:polished_blackstone_wall"
            if n<8:
                blocks[x,y+1,z]="minecraft:chain[axis=y]"
                blocks[x,y+2,z]="minecraft:polished_blackstone_wall"
                blocks[x-1,y+2,z]="minecraft:polished_blackstone_wall"
    return packed(form, blocks, markers, treasure)


def packed(form, blocks, markers, treasure):
    x, y, z = treasure["pos"]
    facing, tier = treasure["facing"], treasure["tier"]
    if tier not in ("common", "rare", "legendary"):
        raise ValueError(f"宝箱档次无效 {form['id']}")
    dx, dz = {"north": (0,-1), "south": (0,1), "west": (-1,0), "east": (1,0)}[facing]
    if "support" in treasure:
        blocks[x,y-1,z] = treasure["support"]
    for px, pz in ((x,z), (x+dx,z+dz)):
        if blocks.get((px,y-1,pz), "minecraft:air") == "minecraft:air" or any(
                blocks.get((px,y+h,pz), "minecraft:air") != "minecraft:air" for h in (0,1)):
            raise ValueError(f"宝箱或箱前位置无法使用 {form['id']} {(px,y,pz)}")
    blocks[x,y,z] = f"yuanxian:{tier}_treasure_chest[facing={facing}]"
    markers["treasure"] = [x,y,z]
    w,d = form["size"]
    assert all(0<=x<w and 0<=z<d and -9<=y<=40 for x,y,z in blocks),form["id"]
    assert all(tuple(pos) in blocks for key,pos in markers.items()
               if key not in ("raft","lower_entry","upper_entry","lift_low_center","lift_high_center"))
    palette = sorted(set(blocks.values()))
    ids = {block:i for i,block in enumerate(palette)}
    return {**{k:form[k] for k in ("id","review_id","name","region","biome","kind","terrain","size","entry","surface")},
            "palette":palette, "blocks":[[x,y,z,ids[blocks[x,y,z]]] for x,y,z in sorted(blocks)],
            "markers":markers}


def generate(out):
    shapes=json.loads((AUTHOR/"forms.json").read_text())
    rules=json.loads((AUTHOR/"placement.json").read_text())
    assert shapes["schema"] == rules["schema"] == 1
    treasure = json.loads((AUTHOR/"treasure.json").read_text())
    if set(treasure) != {f["id"] for f in shapes["forms"]}:
        raise ValueError("野外地标箱位表不完整")
    forms=[build_form(form, treasure[form["id"]]) for form in shapes["forms"]]
    ids={form["id"] for form in forms}
    assert len(forms)==len(ids)==18
    for name,(base,extra) in {"small":(30,8),"medium":(33,10),"large":(36,12)}.items():
        budget=rules["budgets"][name]
        assert set(budget["base"])==ids and set(budget["wild"])<=ids
        assert sum(budget["base"].values())==base and sum(budget["wild"].values())==extra
    data=json.dumps({**rules,"forms":forms},ensure_ascii=False,separators=(",",":")).encode()
    target=out/RESOURCE
    target.parent.mkdir(parents=True,exist_ok=True)
    target.write_bytes(data)
    return hashlib.sha256(data).hexdigest()


if __name__=="__main__":
    import argparse
    parser=argparse.ArgumentParser()
    parser.add_argument("--out", type=Path, required=True)
    print(generate(parser.parse_args().out))
