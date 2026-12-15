import unittest

import numpy as np

from .wall_texture import PALETTES, tile, wall_cells


class WallTextureTest(unittest.TestCase):
    def test_only_adjacent_masonry_is_selected(self):
        volume = np.zeros((81, 6, 12), dtype=np.uint16)
        volume[:, 1, 4:7] = 1
        volume[:, 2, 4:7] = 2
        volume[:, 3, 4:7] = 3
        # 混入同材料的别处石墩、门台，以及一格没有墙身承托的铺面。
        volume[26, 1, 2] = 1
        volume[30, 1, 5] = 0
        targets = wall_cells(volume, (64, 435), 60, 20, [(64, 440), (144, 440)],
                             body=1, coping=2, parapet=3)
        for level, key in enumerate(('body', 'coping', 'parapet'), 1):
            _, mask, _ = targets[key]
            self.assertEqual(int(mask.sum()), 38*3-1)
            self.assertTrue(mask[40, level, 5])
            self.assertFalse(mask[41, level, 5])
            self.assertFalse(mask[30, level, 5])
            self.assertFalse(mask[26, level, 2])
            self.assertFalse(mask[3, level, 5])

    def test_courses_stagger_and_keep_pixel_edges(self):
        for name, colors in PALETTES.items():
            with self.subTest(name=name):
                src = np.array(tile(name, 32))
                dst = np.array(tile(name, 64))
                for dx in (0, 1):
                    for dy in (0, 1):
                        np.testing.assert_array_equal(dst[dy::2, dx::2], src)
                seam = np.array(colors[0])
                self.assertEqual(np.where(np.all(src[4] == seam, axis=1))[0].tolist(), [0])
                self.assertEqual(np.where(np.all(src[20] == seam, axis=1))[0].tolist(), [14])
                for row in (0, 16):
                    np.testing.assert_array_equal(src[row], np.tile(seam, (32, 1)))
