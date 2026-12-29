"""把正式套装目录接到既有的器谱、护甲坯和工序。"""

import json

SLOT_KIND = {"head": "helmet", "chest": "chestplate", "legs": "leggings", "feet": "boots"}


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def pieces(root):
    catalogue = read(root / "src/main/resources/data/yuanxian/immortal_equipment/catalogue.json")
    return {armor["id"].split(":", 1)[1]: (armor, group["ingot"]["id"])
            for group in catalogue["sets"] for armor in group["armor"]}


def configs(root, equipment):
    data = root / "src/main/resources/data/yuanxian/forging"
    forging = read(data / "rules.json")
    workshop = read(data / "workshop.json")
    ingot_realms = {output: tier["realm"] for tier in read(data / "ingots.json")["tiers"]
                   for output in tier["recipes"]}
    base_recipes = {r["id"]: r for r in forging["recipes"] if r["id"] not in equipment}
    base_crafts = {r["recipe"]: r for r in workshop["crafts"] if r["recipe"] not in equipment}
    additions, crafts = [], []
    spirit = workshop["spirit_ingredient"]
    for recipe_id, (piece, ingot) in equipment.items():
        template_id = "xuantie_" + SLOT_KIND[piece["slot"]]
        template = base_recipes[template_id]
        additions.append({
            **template,
            "id": recipe_id,
            "pattern": "yuanxian:pattern_" + recipe_id,
            "output": piece["id"],
            "costs": {ingot: template["costs"][template["infusion_material"]], spirit: template["costs"][spirit]},
            "quality_tier": ingot_realms[ingot],
            "infusion_material": ingot,
        })
        crafts.append({**base_crafts[template_id], "recipe": recipe_id})
    forging["recipes"] = list(base_recipes.values()) + additions
    workshop["crafts"] = list(base_crafts.values()) + crafts
    return forging, workshop


def language(equipment, stages, stage_names):
    entries = {}
    for recipe, (piece, _) in equipment.items():
        entries[f"item.yuanxian.pattern_{recipe}"] = piece["name"] + "器谱"
        for stage, (_, label) in zip(stages, stage_names, strict=True):
            entries[f"item.yuanxian.workpiece_{recipe}_{stage}"] = piece["name"] + "·" + label
    return entries


def workpiece_models(base, equipment, workpieces, models):
    folder = base / "assets/yuanxian/models/item"
    return {
        folder / f"workpiece_{recipe}_{stage}.json": models[folder / f"workpiece_xuantie_{SLOT_KIND[piece['slot']]}_{stage}.json"]
        for recipe, (piece, _) in equipment.items() for stage in ("rough", "shaped")
        if f"workpiece_{recipe}_{stage}" in workpieces
    }
