"""已提交的贴图要和画图脚本一致，并通过接缝、亮度、镂空和树形检查。"""
import importlib.util
from collections import Counter
import json
import unittest


@unittest.skipUnless(all(map(importlib.util.find_spec, ("numpy", "PIL"))), "需要 numpy 和 Pillow")
class TexturePackTest(unittest.TestCase):
    def test_committed_textures_match_the_scripts(self):
        from tools.texture_pack.__main__ import stale
        self.assertEqual([], stale())

    def test_ground_and_trees_pass_their_checks(self):
        from tools.texture_pack import check_ground, check_trees
        self.assertEqual([], check_ground.check())
        self.assertEqual([], check_trees.check())

    def test_builtin_pack_contains_only_the_approved_tree_images(self):
        from tools.texture_pack import pack, paths
        files = pack.tree_pack()
        expected = Counter(p.read_bytes() for p in (paths.ROOT / "trees").glob("*.png"))
        actual = Counter(data for name, data in files.items() if name.endswith(".png") and name != "pack.png")
        self.assertEqual(expected, actual)
        for name, data in files.items():
            if not name.endswith(".json"):
                continue
            self.assertNotIn(b'"tintindex"', data, name)
            if "/blockstates/" not in name or "_log." in name:
                continue
            variants = json.loads(data)["variants"][""]
            for entry in variants:
                space, model = entry["model"].split(":")
                self.assertIn(f"assets/{space}/models/{model}.json", files)

    def test_scaled_branches_remain_rooted_and_leaves_decay_naturally(self):
        from tools.texture_pack import planting
        for species, form in planting.FORMS.items():
            for index in range(len(form["heights"])):
                for scale in (1, *planting.CONFIG["courtyard_scale"]):
                    for pit in ((False, True) if species in ("jungle", "dark_oak") else (False,)):
                        with self.subTest(species=species, variant=index, scale=scale, planter=pit):
                            cells = planting.template(species, index, scale, pit)
                            logs = {p for p, state in cells.items() if "_log[" in state or "_wood[" in state}
                            roots = {p for p in logs if p[1] == 0 and "_log[" in cells[p]}
                            self.assertIn((0, 0, 0), roots)
                            self.assertEqual(logs, self.distances(roots, logs).keys())
                            distances = self.distances(logs, cells)
                            self.assertEqual(cells.keys(), distances.keys())
                            for pos in cells.keys() - logs:
                                self.assertLessEqual(distances[pos], 6)
                                self.assertIn(f"distance={distances[pos]},persistent=false", cells[pos])

    @staticmethod
    def distances(roots, cells):
        distances = dict.fromkeys(roots, 0)
        queue = list(roots)
        for pos in queue:
            for axis in range(3):
                for step in (-1, 1):
                    neighbor = list(pos)
                    neighbor[axis] += step
                    other = tuple(neighbor)
                    if other in cells and other not in distances:
                        distances[other] = distances[pos] + 1
                        queue.append(other)
        return distances


if __name__ == "__main__":
    unittest.main()
