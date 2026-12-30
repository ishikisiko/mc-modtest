"""每州、每种房间各一份原版箱战利品表。个人宝箱不读取这些表。"""

import argparse
import json
import math
from pathlib import Path

from tools.tianheng.components import DATA, ROOT, Output

from . import AUTHOR


def source(name):
    return json.loads((ROOT / "src/main/resources" / DATA / name).read_text(encoding="utf-8"))


def weighted_pool(items, chances):
    # 同类物品平分该类权重。增减一种灵膳不能影响同一轮抽到锭的概率。
    if sum(chances.values()) != 100 or any(n <= 0 for n in chances.values()):
        raise ValueError(f"古迹物资权重之和须为 100：{chances}")
    scale = math.lcm(*(len(items[key]) for key in chances))
    entries = []
    for key, chance in chances.items():
        weight = chance * scale // len(items[key])
        for item in items[key]:
            entry = {"name": item} if isinstance(item, str) else item
            entries.append({"type": "minecraft:item", **entry, "weight": weight})
    return {"rolls": 1, "entries": entries}


def progression_items(province, formulas, aptitudes):
    tier = province["aptitude_tier"]
    if not 1 <= tier <= aptitudes["growth"]["item_tiers"]:
        raise ValueError(f"古迹资质阶数无效：{tier}")

    def training(name, topic):
        payload = {"yuanxian_aptitude": {"aptitude": topic, "tier": tier}}
        return {"name": "yuanxian:" + name, "functions": [{
            "function": "minecraft:set_components", "components": {"minecraft:custom_data": payload},
        }]}

    return {
        "alchemy": [training("aptitude_treatise", "alchemy")],
        "alchemy_notes": [training("research_notes", "alchemy")],
        "forging": [training("aptitude_treatise", "forging")],
        "forging_notes": [training("research_notes", "forging")],
        "weapons": [training("aptitude_treatise", topic) for topic in aptitudes["weapons"]],
        "fruits": [training("aptitude_fruit", topic) for topic in aptitudes["elements"]],
        "formulas": [formulas[key] for key in province["formulas"]],
    }


def stone_pools(tiers, units, variation):
    # 先按面额拆开，再让各面额的数量浮动，保证高阶州不会把整箱塞满低阶灵石。
    for tier in tiers:
        count, units = divmod(units, int(tier["units"]))
        if not count:
            continue
        delta = (count * variation + 50) // 100
        amount = count if not delta else {
            "type": "minecraft:uniform", "min": max(1, count - delta), "max": count + delta
        }
        yield {
            "rolls": 1,
            "entries": [{
                "type": "minecraft:item", "name": tier["item"],
                "functions": [{"function": "minecraft:set_count", "count": amount}],
            }],
        }


def check_slots(config, roles):
    groups = config["placement"]["sets_per_region"]
    for form in config["forms"]:
        layouts = form["shared_chests"]
        protected = set(form["red"] + form["study"])
        if len(layouts) != groups:
            raise ValueError(f"{form['id']} 的原版箱布局数与生成套数不符")
        for layout in layouts:
            slots = {int(key) for key in layout}
            if not slots <= set(range(1, 15)) - protected or not set(layout.values()) <= roles.keys():
                raise ValueError(f"{form['id']} 的箱号或战利品表无效，寻卷匣与赤匣必须保留")
            if len(slots) != len(layout) or sum(n <= 8 for n in slots) >= 8:
                raise ValueError(f"{form['id']} 的箱号重复或没有保留铜箱")


def generate(config, out):
    rules = json.loads((AUTHOR / "loot.json").read_text(encoding="utf-8"))
    check_slots(config, rules["roles"])
    regions = source("wilderness/rules.json")["regions"]
    province_rewards = source("exploration/personal_treasure.json")["provinces"]
    denominations = sorted(source("spirit_stones/denominations.json")["tiers"],
                           key=lambda tier: int(tier["units"]), reverse=True)
    ingots = {t["realm"]: t["recipes"] for t in source("forging/ingots.json")["tiers"]}
    recipes = source("alchemy/rules.json")["recipes"]
    formulas = {recipe["id"]: recipe["formula"] for recipe in recipes}
    aptitudes = source("aptitudes/rules.json")
    materials = {item for tier in ingots.values() for recipe in tier.values() for item in recipe}
    materials.update(item for recipe in source("forging/industry.json")["recipes"] for item in recipe["inputs"])
    materials.update(item for recipe in recipes for item in recipe["ingredients"])
    allowed = {
        "meals": {"yuanxian:" + meal["id"] for meal in source("kitchen/rules.json")["meals"]},
        "pills": {recipe["output"] for recipe in recipes},
        "materials": materials,
    }
    if rules["provinces"].keys() != regions.keys() or province_rewards.keys() != regions.keys():
        raise ValueError("古迹物资、个人宝箱和野外境界的州清单不一致")
    for region, profile in rules["provinces"].items():
        realm = "yuanxian:" + profile["ingot_realm"]
        bounds = regions[region]
        if realm not in (bounds["beast"]["max"]["realm"], bounds["encounter_max"]["realm"]):
            raise ValueError(f"{region} 的锭不符合当地境界：{realm}")
        items = {"ingots": list(ingots[realm])}
        for key, valid in allowed.items():
            pool = ["yuanxian:" + item for item in profile[key]]
            if not pool or len(set(pool)) != len(pool) or not set(pool) <= valid:
                raise ValueError(f"{region} 的 {key} 物资缺失、重复或不在对应配方中：{pool}")
            items[key] = pool
        progression = progression_items(province_rewards[region], formulas, aptitudes)
        for name, role in rules["roles"].items():
            units = (role["stone_units"] * province_rewards[region]["stone_percent"] + 50) // 100
            pools = list(stone_pools(denominations, units, rules["stone_variation_percent"]))
            if not pools:
                raise ValueError(f"{region} 的 {name} 未包含灵石")
            pools.append(weighted_pool(items, {role["supply"]: 100}))
            pools.append(weighted_pool(items, role["bonus"]))
            extra = rules["progression"].get(name)
            if extra:
                if not 0 < extra["percent"] <= 100:
                    raise ValueError(f"{name} 的古迹追加奖励概率无效")
                pool = weighted_pool(progression, extra["weights"])
                pool["conditions"] = [{"condition": "minecraft:random_chance", "chance": extra["percent"] / 100}]
                pools.append(pool)
            out.json(DATA / "loot_table/chests/dungeons" / region / (name + ".json"),
                     {"type": "minecraft:chest", "pools": pools})


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    generate(json.loads((AUTHOR / "encounters.json").read_text(encoding="utf-8")), Output(args.out))
