"""从正式导出逐格核对装卸场、双路过桥和通往天然洞底的楼梯。"""

from collections import deque
import gzip
import json
from pathlib import Path
import tempfile
import unittest

from tools.starter_mine import generate


class CavernMineTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with tempfile.TemporaryDirectory() as temp:
            generate.export(temp)
            root = Path(temp) / "data/yuanxian/starter_mine"
            layout = json.loads((root / "layout.json").read_bytes())
            raw = (root / "cavern.json.gz").read_bytes()
            cls.digest = generate.digest(raw)
            cls.expected = layout["cavern_sha256"]
            cls.mine = json.loads(gzip.decompress(raw))
            cls.shelves = json.loads((root / "cavern_shelves.json").read_bytes())
        cls.cells = {(x, y, z): cls.mine["palette"][index] for x, y, z, index in cls.mine["cells"]}

    def test_station_and_rail_layout(self):
        self.assertEqual(self.digest, self.expected)
        self.assertEqual(len(self.cells), len(self.mine["cells"]))
        self.assertEqual(4, len(self.mine["minecarts"]))
        for x, y, z, _ in self.mine["minecarts"]:
            self.assertTrue(self.cells[x, y, z].startswith("minecraft:rail["))
        for key in ("arrival", "waystone"):
            x, y, z = self.mine[key]
            self.assertNotEqual("minecraft:air", self.cells[x, y - 1, z])
            for dy in range(3):
                self.assertEqual("minecraft:air", self.cells[x, y + dy, z])
        self.assertNotIn("minecraft:cobweb", self.mine["palette"])
        self.assertFalse(any("_ore" in block for block in self.mine["palette"]))
        self.assertIn("minecraft:furnace", self.mine["palette"])
        self.assertIn("minecraft:crafting_table", self.mine["palette"])
        for x, y, z, direction in self.mine["anchors"]:
            self.assertNotEqual(self.cells.get((x, y, z)), "minecraft:air", (x, y, z, direction))
        for z in range(-31, -6):
            for x in range(-2, 3):
                self.assertTrue(self.cells[x, 0, z].startswith(("minecraft:air", "minecraft:rail[")))
                self.assertEqual(self.cells[x, 1, z], "minecraft:air")

    def test_walk_without_jumping_even_when_carts_occupy_the_track(self):
        self.assertEqual(self.shelves["cavern_sha256"], self.digest)
        self.check_routes(self.cells, self.mine["bottom_exit"][1])
        for shelf in self.shelves["shelves"]:
            with self.subTest(depth=shelf["depth"]):
                cells = self.cells.copy()
                for x, y, z, index in shelf["edits"]:
                    if index == -1:
                        del cells[x, y, z]
                    else:
                        cells[x, y, z] = self.mine["palette"][index]
                for x, y, z, step in shelf["anchors"]:
                    self.assertNotIn(cells.get((x, y - step, z)), (None, "minecraft:air"))
                self.check_routes(cells, -shelf["depth"])

    def check_routes(self, cells, exit_y):
        # 未声明的岩层不算可通行。踏步按朝向展开成半格，只允许半格升降。
        self.assertEqual(cells[0, exit_y, -23], "minecraft:air")
        self.assertEqual(cells[0, exit_y + 1, -23], "minecraft:air")
        carts = {(x, y, z) for x, y, z, _ in self.mine["minecarts"]}
        ground = set()
        for (x, y, z), state in cells.items():
            step = state.startswith("minecraft:oak_stairs[")
            if not step and state.split("[")[0] not in {
                "minecraft:oak_planks",
                "minecraft:spruce_planks",
                "minecraft:deepslate_bricks",
                "minecraft:polished_deepslate",
                "minecraft:cobbled_deepslate",
            }:
                continue
            if (x, y + 1, z) in carts or any(
                not cells.get((x, y + dy, z), "").startswith(("minecraft:air", "minecraft:rail["))
                for dy in (1, 2)
            ):
                continue
            for i in (0, 1):
                for j in (0, 1):
                    height = 2 * (y + 1)
                    if step:
                        facing = state.split("facing=")[1].split(",")[0]
                        high = {"east": i, "west": 1 - i, "south": j, "north": 1 - j}[facing]
                        height -= 1 - high
                    ground.add((2 * x + i, height, 2 * z + j))

        def walk(blocked):
            start = tuple(2 * i for i in self.mine["arrival"])
            queue = deque([start])
            seen = {start}
            while queue:
                x, y, z = queue.popleft()
                for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    for dy in (-1, 0, 1):
                        p = (x + dx, y + dy, z + dz)
                        if p in ground and p not in seen and not blocked(*p):
                            seen.add(p)
                            queue.append(p)
            return {(x // 2, y // 2, z // 2) for x, y, z in seen}

        lower = walk(lambda x, y, z: y > 0)
        upper = walk(lambda x, y, z: z == -36 and abs(x) < 9)
        for p in ((-2, 0, 2), (-8, 0, 6), (0, 0, -37), (33, 0, -37), (-45, -17, -22), (-1, exit_y, -23)):
            self.assertIn(p, lower)
        for p in ((19, 6, -12), (10, 6, -11), (33, 0, -37)):
            self.assertIn(p, upper)
