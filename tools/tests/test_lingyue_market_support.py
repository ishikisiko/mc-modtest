import unittest
from tools.province_capitals.game.compile_v11 import ROOT  # Adds the owning tools directory to the search path.
from tools.province_capitals.game.market_support import unsupported


class LingyueMarketSupportTest(unittest.TestCase):
    def test_keeps_supported_canopy_and_does_not_attach_across_a_diagonal_gap(self):
        frame = 'yuanxian:manor_town_chestnut_frame'
        canopy = 'yuanxian:market_awning_red'
        lamp = 'yuanxian:market_paper_lamp'
        blocks = {
            (3, 2, 3): frame, (3, 3, 3): frame, (4, 3, 3): canopy, (4, 2, 3): lamp,
            (5, 3, 4): lamp, (5, 4, 4): canopy,
            (7, 4, 8): canopy, (8, 4, 8): frame,
            (6, 2, 2): lamp, (6, 1, 2): 'minecraft:water',
        }
        self.assertEqual({(5, 3, 4), (5, 4, 4), (6, 2, 2)},
                         unsupported(blocks, lambda x, z: 1, (0, 1, 0, 8, 7, 8)))
