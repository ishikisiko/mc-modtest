"""核对竖井构件的导出：可重复、三层齐全、没有铁轨和矿眼。通行与封水由 Java 检查。"""

import gzip
import json
from pathlib import Path
import tempfile
import unittest

from tools.starter_mine import generate


class MineShaftExportTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.raw = []
        for _ in range(2):
            with tempfile.TemporaryDirectory() as temp:
                generate.export(temp)
                root = Path(temp) / "data/yuanxian/starter_mine"
                cls.layout = json.loads((root / "layout.json").read_bytes())
                cls.raw.append((root / "shafts.json.gz").read_bytes())
        cls.data = json.loads(gzip.decompress(cls.raw[0]))

    def test_export_is_repeatable_and_bound_to_the_mine(self):
        self.assertEqual(*self.raw)
        self.assertEqual(self.layout["shafts_sha256"], generate.digest(self.raw[0]))

    def test_no_rails_carts_or_mine_eyes(self):
        for state in self.data["palette"]:
            self.assertNotRegex(state, "rail|minecart|mine_eye")

    def test_both_mines_have_three_levels_with_ore_and_supports_on_each(self):
        palette = self.data["palette"]
        for name in ("great", "surface"):
            levels = [level["cells"] for level in self.data[name]["levels"]]
            self.assertEqual(3, len(levels))
            for cells in levels:
                self.assertEqual(len(cells), len({tuple(cell[:3]) for cell in cells}))
            if name == "great":
                # 第三层西巷按天然洞的位置截取，单独存放。
                levels[self.data[name]["window"]["level"]] = levels[2] + self.data[name]["window"]["cells"]
            for cells in levels:
                used = {palette[cell[4]] for cell in cells if cell[4] >= 0}
                self.assertTrue(any(state.endswith("_ore") for state in used))
                self.assertTrue(any("spruce_log" in state for state in used))
                self.assertTrue({"east", "west"} <= {"east" if cell[0] > 0 else "west" for cell in cells})
