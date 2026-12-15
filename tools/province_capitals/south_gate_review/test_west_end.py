import unittest

import numpy as np

from province_capitals.renovation.terrain import PAVE
from . import west_end
from .west_end import BRICK, DECK, WALL_TOP, WATER, bars, crown_heights, rebuild, wall_centers

WALL = 'yuanxian:manor_donghuang_stone_dark'
ORIGIN = (40, 410)
POINTS = [(41, 430), (79, 430), (79, 460), (41, 460), (41, 430)]


def cliff_heights():
    """x < 50（绝对坐标）为高崖，其余为 y=10 的河滩。"""
    heights = np.full((40, 60), 10, dtype=int)
    heights[:10] = 30
    return heights


class WestEndTest(unittest.TestCase):
    def test_crown_follows_nearby_ground_instead_of_ramping_off_the_cliff(self):
        tops, centers = crown_heights(cliff_heights(), wall_centers(POINTS[:2]), ORIGIN)
        row = 430 - ORIGIN[1]
        self.assertEqual(tops[8, row], 35)
        # 正式算法在崖下每格只降一格；新墙离崖两格后回到平地墙高。
        self.assertEqual(tops[12, row], WALL_TOP)
        self.assertEqual(tops[27, row], WALL_TOP)
        self.assertNotIn((28, row), centers)  # x=68 起归正式普通墙

    def test_culvert_keeps_bars_low_and_tower_replaces_the_old_block(self):
        ids = {'minecraft:air': 0}
        code = lambda state: ids.setdefault(state, len(ids))
        volume = np.zeros((40, 48, 60), dtype=np.uint16)
        heights = cliff_heights()
        row = 430 - ORIGIN[1]
        volume[:, :11, :] = code('minecraft:dirt')
        volume[10:40, 11:13, row-6:row-3] = code(WATER)  # 城内河段
        for x in range(12, 28):
            for z in range(row-1, row+2):
                volume[x, 11:17, z] = code(WALL)
                volume[x, 17, z] = code(PAVE)
        # 旧稿：水洞从河底一直铺到高处。
        volume[16:18, 11:26, row-1:row+2] = code(bars(True))
        out, changed = rebuild(volume, ids, ORIGIN, heights, POINTS, WALL)
        names = {i: s for s, i in ids.items()}
        culvert = [names[int(c)] for c in out[16, :, row]]
        self.assertEqual(culvert[11:14], [bars(True), bars(True), bars(False)])
        self.assertEqual(culvert[14:17], [WALL]*3)
        self.assertEqual(culvert[17], PAVE)
        self.assertFalse(any(s.startswith('minecraft:iron_bars') for s in culvert[18:]))
        tx, tz = west_end.TOWER[0] - ORIGIN[0], west_end.TOWER[1] - ORIGIN[1]
        self.assertEqual(names[int(out[tx + 3, DECK - 1, tz])], BRICK)
        self.assertEqual(names[int(out[tx + 4, DECK, tz])], BRICK)
        self.assertTrue(names[int(out[tx + 4, DECK - 1, tz])].startswith('minecraft:stone_brick_stairs[facing=west'))
        self.assertGreater(changed, 0)


if __name__ == '__main__':
    unittest.main()
