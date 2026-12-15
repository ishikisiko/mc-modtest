import unittest

import numpy as np
from PIL import Image

from .build import use_top_tiles
from .wall_texture import masonry_tiles, trial_slots, wall_cells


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
            _, mask = targets[key]
            self.assertEqual(int(mask.sum()), 38*3-1)
            self.assertTrue(mask[40, level, 5])
            self.assertFalse(mask[41, level, 5])
            self.assertFalse(mask[30, level, 5])
            self.assertFalse(mask[26, level, 2])
            self.assertFalse(mask[3, level, 5])
        _, joined, _, _ = list(trial_slots(targets))[1]
        _, straight, _, _ = list(trial_slots(targets))[2]
        self.assertFalse((joined & straight).any())
        np.testing.assert_array_equal(joined | straight, targets['coping'][1])
        self.assertNotEqual(joined[38, 2, 5], joined[39, 2, 5])

    def test_source_brick_detail_survives_warming_and_atlas_scaling(self):
        # 高低像素代表石面的颗粒和灰缝，两者在输出里都能保留。
        luma = np.arange(256, dtype=np.uint8).reshape(16, 16)//4 + 96
        bricks = Image.fromarray(luma)
        tiles = masonry_tiles(bricks, Image.new('L', (16, 16), 127), 64)
        body = np.array(tiles['body'])
        red = body[::4, ::4, 0].astype(int)
        np.testing.assert_array_equal(red-red[0, 0], luma-luma[0, 0])
        np.testing.assert_array_equal(body, body[::4, ::4].repeat(4, axis=0).repeat(4, axis=1))

    def test_coping_and_parapet_draw_narrow_edges_and_leave_corners_whole(self):
        flat = Image.new('L', (16, 16), 127)
        materials = masonry_tiles(flat, flat, 16)
        cap, joint, parapet, top = [np.asarray(materials[key], dtype=int)[..., 0]
                                    for key in ('coping', 'coping_joint', 'parapet', 'top')]
        self.assertEqual(np.flatnonzero(cap[:, 0] > cap[4:, 0].max()).tolist(), [0, 1, 2])
        self.assertLess(cap[3, 0], cap[4, 0])
        self.assertEqual(np.flatnonzero(np.any(joint != cap, axis=0)).tolist(), [5, 6, 7])
        for face in (cap, joint, parapet, top):
            np.testing.assert_array_equal(face[:, 0], face[:, -1])
        self.assertNotEqual(int(parapet[7, 0]), int(parapet[9, 0]))
        self.assertEqual(np.ptp(top), 0)

    def test_only_upward_faces_get_the_top_tile(self):
        source = np.array([[n, 2, 3, 4, 5, 6 + n % 2] for n in range(6)], dtype='<u2')
        ids = np.arange(12, dtype='<u2')
        ids[6:8] = [8, 9]
        actual = np.frombuffer(use_top_tiles(source.tobytes(), ids), dtype='<u2').reshape(6, 6)
        expected = source.copy()
        expected[3, -1] = 9
        np.testing.assert_array_equal(actual, expected)
