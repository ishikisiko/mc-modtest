import hashlib
import json
from math import ceil, floor
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from tools.wilderness_landmarks import compile as landmarks


def blocks(form):
    return {(x, y, z): form["palette"][i] for x, y, z, i in form["blocks"]}


class WildernessLandmarkTemplatesTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with TemporaryDirectory() as directory:
            out = Path(directory)
            cls.digest = landmarks.generate(out)
            cls.pack = (out / landmarks.RESOURCE).read_bytes()
            cls.forms = {f["id"]: f for f in json.loads(cls.pack)["forms"]}

    def test_resource_carries_both_density_layers_and_all_forms(self):
        self.assertEqual(self.digest, hashlib.sha256(self.pack).hexdigest())
        self.assertEqual(len(self.forms), 18)
        self.assertEqual(sum(f["kind"] == "travel" for f in self.forms.values()), 7)
        self.assertEqual(len({f["region"] for f in self.forms.values()}), 7)
        for size, expected in [("small", (30, 8)), ("medium", (33, 10)), ("large", (36, 12))]:
            counts = json.loads(self.pack)["budgets"][size]
            self.assertEqual((sum(counts["base"].values()), sum(counts["wild"].values())), expected)
        self.assertTrue(all(max(f["size"]) <= 16 for f in self.forms.values()))
        self.assertEqual({block.split(":")[1].split("_treasure")[0]
                          for form in self.forms.values() for block in form["palette"] if "_treasure_chest" in block},
                         {"common", "rare", "legendary"})
        for form in self.forms.values():
            grid = blocks(form)
            boxes = [pos for pos, block in grid.items() if "_treasure_chest" in block]
            self.assertEqual(boxes, [tuple(form["markers"]["treasure"])], form["id"])

    def test_native_tower_steps_and_open_landings(self):
        air = "minecraft:air"
        for key, first_x, second_x, front, back, bottom, mid in [
            ("snow_watch_tower", 4, 8, 9, 4, 2, 5),
            ("red_wind_tower", 5, 8, 10, 4, 1, 5),
            ("pine_pagoda", 5, 8, 11, 5, 2, 6),
        ]:
            with self.subTest(form=key):
                grid = blocks(self.forms[key])
                for offset in range(mid - bottom):
                    y = bottom + offset
                    z = back + mid - y
                    self.assertTrue(grid[first_x, y, z].endswith("_stairs[facing=north]"))
                    self.assertEqual([grid[first_x, y + h, z] for h in (1, 2, 3)], [air] * 3)
                for y in range(mid, 9):
                    z = back + 1 + y - mid
                    self.assertTrue(grid[second_x, y, z].endswith("_stairs[facing=south]"))
                    self.assertEqual([grid[second_x, y + h, z] for h in (1, 2, 3)], [air] * 3)
                self.assertEqual(grid[second_x, 9, back + 10 - mid], air)
                self.assertEqual(grid[(first_x + second_x) // 2, bottom, front], air)

    def test_raft_berth_is_clear_and_corals_keep_a_solid_air_lock(self):
        landing = self.forms["reed_landing"]
        x, y, z = landing["markers"]["raft"]
        grid = blocks(landing)
        self.assertFalse(any((x, y + h, z) in grid for h in (-1, 0, 1)))
        reef = blocks(self.forms["coral_window"])
        for x in range(4, 12):
            for z in range(3, 8):
                self.assertEqual(reef[x, -3, z], "minecraft:polished_andesite")
                self.assertEqual(reef[x, 0, z], "minecraft:prismarine_bricks")
        for x in (2, 3):
            self.assertIn("half=lower", reef[x, -2, 5])
            self.assertIn("half=upper", reef[x, -1, 5])

    def test_lift_canopies_and_cables_clear_the_deck(self):
        lift = self.forms["root_cable"]
        grid = blocks(lift)
        lower = lift["markers"]["lift_low_center"]
        upper = lift["markers"]["lift_high_center"]
        for step in range(181):
            progress = step / 180
            x, y, z = [a + (b - a) * progress for a, b in zip(lower, upper)]
            for px in range(floor(x - .999), ceil(x + 1.999)):
                for py in range(floor(y - .25), ceil(y + 2.05)):
                    for pz in range(floor(z - .999), ceil(z + 1.999)):
                        self.assertIn(grid.get((px, py, pz)), (None, "minecraft:air"), (step, px, py, pz))

    def test_bridge_keeps_a_low_tread_at_each_bank(self):
        bridge = self.forms["river_note_bridge"]
        grid = blocks(bridge)
        for z in (0, bridge["size"][1] - 1):
            self.assertEqual(grid[6, -1, z], "minecraft:stone_brick_slab[type=top]")
            self.assertEqual(grid[6, 0, z], "minecraft:air")
        for z in range(1, bridge["size"][1] - 1):
            self.assertEqual(grid[6, 0, z], "minecraft:stone_brick_slab[type=bottom]")
            self.assertEqual(grid[6, 1, z], "minecraft:air")


if __name__ == "__main__":
    unittest.main()
