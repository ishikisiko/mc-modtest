"""已提交的贴图要和画图脚本一致，并通过接缝、亮度、镂空和树形检查。"""
import importlib.util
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


if __name__ == "__main__":
    unittest.main()
