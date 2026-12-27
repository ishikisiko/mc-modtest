import unittest

from tools.dungeons import components
from tools.dungeons.geometry import MATERIAL, SCENERY, World


class ArenaSceneryTest(unittest.TestCase):
    def test_deck_keeps_its_collision_under_a_mast(self):
        scene = World("deck", "甲板", (2, 2, 2, 5), 0)
        scene.box("wood", 0, 0, 0, 1, .25, 1)
        with scene.layer(SCENERY):
            scene.box("wood", 0, .25, 0, 1, 1.75, 1)
            scene.beam("pole", (0, 2, 0), (1, 3, 0), .5)
        scene.box("wood", -1, 0, 0, 1, 1, 1)

        parts = components.profiles(scene)
        deck = parts.pop((0, 0, 0))[0]
        self.assertEqual(2, len(deck))
        self.assertEqual([(0, 0, 0, 16, 4, 16)], components.collision(deck))
        self.assertIn((0, 1, 0), parts)
        self.assertTrue(all(not components.collision(profile) for profile, _ in parts.values()))
        self.assertEqual(MATERIAL["wood"], scene.get(-1, 0, 0))
