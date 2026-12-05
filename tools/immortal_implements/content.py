"""Approved implement families share the set catalogue and forge tier mapping."""
from functools import lru_cache
from pathlib import Path
import json
from .designs import DESIGNS
from .meshes import KINDS

WEAPONS = ("sword", "spear", "gauntlet")
TOOLS = ("pickaxe", "axe", "shovel", "hoe")
TOOL_TRAITS = dict(zip(TOOLS, ("seek_vein", "replant_tree", "grade_ground", "harvest_herbs")))
ROOT = Path(__file__).resolve().parents[2]
DATA = Path("src/main/resources/data/yuanxian")

def read(path):
    return json.loads(path.read_text(encoding="utf-8"))

@lru_cache(maxsize=2)
def materials(root=ROOT):
    root = Path(root)
    source = read(root / "equipment/immortal/implements.json")
    sets = read(root / DATA / "immortal_equipment/catalogue.json")["sets"]
    tiers = read(root / DATA / "forging/ingots.json")["tiers"]
    realms = {ingot: tier["realm"] for tier in tiers for ingot in tier["recipes"]}
    return tuple({
        "id": suite["id"], "name": suite["name"], "level": suite["level"],
        "ingot": suite["ingot"]["id"], "realm": realms[suite["ingot"]["id"]],
        **source["ranks"][suite["level"] - 1],
    } for suite in sets if suite["id"] in DESIGNS)

@lru_cache(maxsize=2)
def items(root=ROOT):
    root = Path(root)
    forms = read(root / "equipment/immortal/implements.json")["forms"]
    return tuple({
        **material, "set": material["id"], "id": material["id"] + "_" + kind,
        "name": material["name"] + label, "kind": kind,
        "ingots": forms[kind]["ingots"], "points": material["forming"] + forms[kind]["forming_offset"],
    } for material in materials(root) for kind, label in KINDS)

def configs(root, forging, workshop):
    specs = items(root)
    ids = {item["id"] for item in specs}
    recipes = [row for row in forging["recipes"] if row["id"] not in ids]
    crafts = [row for row in workshop["crafts"] if row["recipe"] not in ids]
    spirit = workshop["spirit_ingredient"]
    for spec in specs:
        rid, ingot, kind = spec["id"], spec["ingot"], spec["kind"]
        costs = {ingot: spec["ingots"], spirit: spec["spirit"]}
        if kind in TOOLS:
            costs["minecraft:stick"] = 2
        recipes.append({
            "id": rid, "pattern": "yuanxian:pattern_" + rid, "output": "yuanxian:" + rid,
            "costs": costs,
            "traits": ["tough", TOOL_TRAITS[kind]] if kind in TOOLS else ["sharp", "channeling", "tough"],
            "quality_tier": spec["realm"], "infusion_material": ingot,
        })
        crafts.append({
            "recipe": rid, "kind": kind, "requires_pattern": True, "max_strikes": 60,
            "work_experience": 0, "forming_points": spec["points"], "grade": spec["level"] + 1,
        })
    # This gauntlet has its own registered mesh and item; its existing four-ingot
    # crafting-table recipe moves into the same ding workflow as the other gold implements.
    catalogue = read(root / DATA / "immortal_equipment/catalogue.json")["sets"]
    sun = next(suite for suite in catalogue if suite["id"] == "jindan_jinwu")
    rank = read(root / "equipment/immortal/implements.json")["ranks"][sun["level"] - 1]
    ingot = sun["ingot"]["id"]
    realm = next(tier["realm"] for tier in read(root / DATA / "forging/ingots.json")["tiers"] if ingot in tier["recipes"])
    sun_fist = "jindan_jinwu_gauntlet"
    recipe = {
        "id": sun_fist, "pattern": "yuanxian:pattern_" + sun_fist, "output": "yuanxian:" + sun_fist,
        "costs": {ingot: 4, spirit: rank["spirit"]},
        "traits": ["sharp", "channeling", "tough"], "quality_tier": realm, "infusion_material": ingot,
    }
    recipes = [entry for entry in recipes if entry["id"] != sun_fist] + [recipe]
    crafts = [entry for entry in crafts if entry["recipe"] != sun_fist] + [{
        "recipe": sun_fist, "kind": "gauntlet", "requires_pattern": True, "max_strikes": 60,
        "work_experience": 0, "forming_points": rank["forming"], "grade": sun["level"] + 1,
    }]
    return {**forging, "recipes": recipes}, {**workshop, "crafts": crafts}

def weapons(root=ROOT):
    for spec in items(Path(root)):
        if spec["kind"] in WEAPONS:
            yield {
                "id": spec["id"], "family": "fist" if spec["kind"] == "gauntlet" else spec["kind"],
                "item_tier": spec["tier"], "attack": spec["attack"] - (spec["kind"] == "gauntlet"),
                "ingot": spec["ingot"], "durability": spec["durability"],
            }

def tools(root=ROOT):
    for spec in materials(Path(root)):
        yield {
            "prefix": spec["id"], "name": spec["name"], "ingot": spec["ingot"],
            "item_tier": spec["tier"], "base_speed": spec["tool_speed"], "durability": spec["durability"],
        }

def lang(root, stages, stage_names):
    result = {}
    for spec in items(root):
        rid,name= spec["id"],spec["name"]
        result["item.yuanxian." + rid] = name
        result["item.yuanxian.pattern_" + rid] = name + "器谱"
        for stage, (_, label) in zip(stages, stage_names):
            result[f"item.yuanxian.workpiece_{rid}_{stage}"] = name + "·" + label
    result["item.yuanxian.pattern_jindan_jinwu_gauntlet"] = "日魄乌金拳套器谱"
    return result
