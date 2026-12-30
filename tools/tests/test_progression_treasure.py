import json
import tempfile
import unittest
from pathlib import Path

from tools import gen_danxia_ruin as danxia
from tools.dungeons import loot


class ProgressionTreasureTest(unittest.TestCase):
    def training(self, entry):
        function, = entry["functions"]
        self.assertEqual(function["function"], "minecraft:set_components")
        return function["components"]["minecraft:custom_data"]["yuanxian_aptitude"]

    def test_danxia_keeps_outer_supplies_and_separates_training_tiers(self):
        rules = json.loads(danxia.RULES.read_text())
        actual = json.loads((danxia.DATA / "loot_table/chests/danxia_outer.json").read_text())
        self.assertEqual(actual, danxia.outer_loot(rules))
        supplies, book, notes = actual["pools"]
        self.assertEqual(supplies["rolls"], rules["outer_loot_rolls"])
        for pool, name in [(book, "aptitude_treatise"), (notes, "research_notes")]:
            entry, = pool["entries"]
            self.assertEqual(entry["name"], "yuanxian:" + name)
            self.assertEqual(self.training(entry), {"aptitude": "alchemy", "tier": 1})
        self.assertEqual(rules["vault_alchemy_tier"], 2)
        self.assertIn("yuanxian:formula_zhuji_low", {item["id"] for item in rules["vault_items"]})

    def test_planned_tomb_rooms_and_landmark_tiers_have_reachable_pools(self):
        rules = loot.source("exploration/personal_treasure.json")
        pools = rules["progression"]
        landmarks = json.loads((loot.AUTHOR.parent / "landmarks/treasure.json").read_text())
        self.assertEqual(len(landmarks), 29)
        for chest in landmarks.values():
            pool = pools["landmark/" + chest["tier"]]
            self.assertEqual(pool["max_tier"], 2)
            self.assertNotIn("research", pool["training"])
            self.assertNotIn("formula_percent", pool)
        encounters = json.loads((loot.AUTHOR / "encounters.json").read_text())
        tomb = next(f for f in encounters["forms"] if f["id"] == "tomb")
        boxes = {room["id"]: room.get("boxes", []) for room in tomb["rooms"]}
        for layout in tomb["shared_chests"]:
            for room in ("alchemy", "library"):
                self.assertTrue(set(boxes[room]) <= set(tomb["study"]))
                self.assertTrue(set(boxes[room]).isdisjoint(map(int, layout)))
                self.assertEqual(pools["tomb/" + room]["training_percent"], 100)
            self.assertEqual(layout[str(boxes["kiln"][0])], "foundry")
        self.assertEqual(rules["provinces"]["donghuang"]["formulas"][0], "zhuji_low")
        self.assertEqual(pools["tomb/alchemy"]["formula_percent"], 100)

    def test_dungeon_tables_match_slots_tiers_and_non_workbench_formulas(self):
        encounters = json.loads((loot.AUTHOR / "encounters.json").read_text())
        profiles = loot.source("exploration/personal_treasure.json")["provinces"]
        tiers = {"donghuang": 1, "lingyue": 2, "beiyuan": 2, "donghai": 3, "ximo": 3,
                 "nanjiang": 4, "moyu": 4, "zhongzhou": 4}
        formulas = {r["id"]: r["formula"] for r in loot.source("alchemy/rules.json")["recipes"]}
        self.assertEqual({key for p in profiles.values() for key in p["formulas"]},
                         formulas.keys() - {"stage_qi", "huiling", "yangyuan", "ningshen"})
        aptitudes = loot.source("aptitudes/rules.json")
        with tempfile.TemporaryDirectory() as tmp:
            loot.generate(encounters, loot.Output(tmp))
            root = Path(tmp) / loot.DATA / "loot_table/chests/dungeons"
            for region, tier in tiers.items():
                self.assertEqual(profiles[region]["aptitude_tier"], tier)
                for role in ("pantry", "stores", "medicine", "foundry", "vault"):
                    pools = json.loads((root / region / (role + ".json")).read_text())["pools"]
                    extras = [pool for pool in pools if "conditions" in pool]
                    if role in ("pantry", "stores"):
                        self.assertFalse(extras)
                        continue
                    extra, = extras
                    topics, recipes = set(), set()
                    for entry in extra["entries"]:
                        if entry["name"] in formulas.values():
                            recipes.add(entry["name"])
                            continue
                        payload = self.training(entry)
                        self.assertEqual(payload["tier"], tier)
                        topics.add((entry["name"].split(":")[1], payload["aptitude"]))
                    if role == "vault":
                        self.assertEqual(topics, {("aptitude_fruit", a) for a in aptitudes["elements"]}
                                         | {("aptitude_treatise", a) for a in aptitudes["weapons"]})
                    else:
                        craft = "alchemy" if role == "medicine" else "forging"
                        self.assertEqual(topics, {("aptitude_treatise", craft), ("research_notes", craft)})
                    expected = set() if role == "foundry" else {formulas[k] for k in profiles[region]["formulas"]}
                    self.assertEqual(recipes, expected)
