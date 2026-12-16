"""北原夜市预览换算：越格薄片收回、摊位朝向互逆、招牌字面贴在正面并按观者左右排开。"""
import unittest

from province_capitals.renovation.beiyuan_preview import local, sign_boxes, trim, turn
from province_capitals.renovation.market_preview import Palette


class BeiyuanPreviewTest(unittest.TestCase):
    def test_trim_pulls_one_unit_slivers_back_into_the_cell(self):
        self.assertEqual(trim(10, 0, 0, 55, 8, 8, 3), (10, 0, 0, 54, 8, 8, 3))
        self.assertEqual(trim(127, 0, 0, 20, 8, 8, 3), (128, 0, 0, 19, 8, 8, 3))
        self.assertEqual(trim(64, 0, 0, 1, 8, 8, 3), (64, 0, 0, 1, 8, 8, 3))
        self.assertEqual(trim(5, 6, 7, 30, 30, 30, 3), (5, 6, 7, 30, 30, 30, 3))

    def test_turn_and_local_are_inverse(self):
        for q in range(4):
            self.assertEqual(local(q, *turn(q, 1.5, -.25)), (1.5, -.25))
        self.assertEqual(turn(1, 0, 1), (1, 0))
        self.assertEqual(turn(3, 0, 1), (-1, 0))

    def test_sign_letters_sit_on_the_front_face_in_reading_order(self):
        for q in range(4):
            pal = Palette({}, None)
            box = (100.5, 20.5, 200.5, 1.33, .36, .02) if q % 2 == 0 else (100.5, 20.5, 200.5, .02, .36, 1.33)
            boxes = sign_boxes(pal, box, q, '羊湯')
            letters = [b for b in boxes if pal.names[b[6]].startswith('牌')]
            self.assertEqual([pal.names[b[6]][1] for b in letters], ['羊', '湯'])
            fx, fz = turn(q, 0, 1)
            rx, rz = turn(q, 1, 0)
            centres = [(b[0]+b[3]/2, b[2]+b[5]/2) for b in letters]
            # 第二个字在观者右手方向。
            self.assertGreater((centres[1][0]-centres[0][0])*rx+(centres[1][1]-centres[0][1])*rz, 0)
            # 字面整块在面板正面之外。
            for b in letters:
                if fx:
                    self.assertTrue(b[0] >= 100.5+.01-1e-9 if fx > 0 else b[0]+b[3] <= 100.5-.01+1e-9)
                else:
                    self.assertTrue(b[2] >= 200.5+.01-1e-9 if fz > 0 else b[2]+b[5] <= 200.5-.01+1e-9)


if __name__ == '__main__':
    unittest.main()
