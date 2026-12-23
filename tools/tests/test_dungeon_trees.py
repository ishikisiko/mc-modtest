import io
import unittest

from PIL import Image

from tools.dungeons import components, fort, pagoda, tomb, trees
from tools.dungeons.geometry import MATERIAL, PALETTE, World
from tools.foliage import foliage


class DungeonTreesTest(unittest.TestCase):
    def test_canopies_have_real_holes_in_every_colour(self):
        samples = [("dungeon_" + role, rgb) for role, rgb, kind, _ in PALETTE[1:] if kind == "leaves"]
        self.assertEqual(len(samples), 10)
        for ident, rgb in samples + [("tianheng_leaf", "537144")]:
            image = Image.open(io.BytesIO(foliage(rgb, ident)))
            alpha = image.getchannel("A").histogram()
            self.assertGreater(alpha[0], image.width * image.height // 6, ident)
            self.assertGreater(alpha[255], image.width * image.height // 2, ident)
            self.assertEqual(sum(alpha[1:255]), 0, ident)

    def test_trunk_and_branches_keep_clear_of_architecture_and_chests(self):
        scene = World("courtyard", "", (16, 16, 16, 22), 0)
        scene.floor("grass", -15, 2, -15, 15, 15)
        scene.fill("wall", -1, 2, 1, 1, 16, 1)
        scene.chest(0, 0, 2, 0, "院内箱")
        scene.box("log", 2, 4, 0, .25, 6, .25)
        scene.plantings.append((0, 2, 0, 12, "red", 0))
        parts = components.profiles(scene)
        self.assertEqual(scene.get(0, 2, 0), 0)
        self.assertEqual(scene.get(0, 3, 0), 0)
        self.assertIn((2, 5, 0), parts)
        self.assertTrue(all(scene.get(0, y, 1) == MATERIAL["wall"] for y in range(2, 17)))
        for axis in ("x", "z"):
            role = "bark_" + axis
            self.assertTrue(((scene.cells & 255) == MATERIAL[role]).any())
            self.assertEqual(components.solid_state(role), "minecraft:spruce_log[axis=" + axis + "]")

    def test_no_tree_is_a_carved_architectural_part(self):
        for module in (pagoda, tomb, fort):
            scene = module.build()
            self.assertTrue(scene.plantings)
            self.assertFalse(any((part[0] & 255) == MATERIAL["bark"] for part in scene.parts))
        for kind in trees.FOLIAGE:
            blocks = trees.silhouette(kind, 12, 1, 12)
            self.assertIn("bark", blocks.values())
            self.assertTrue(set(blocks.values()).intersection(trees.FOLIAGE[kind]))
