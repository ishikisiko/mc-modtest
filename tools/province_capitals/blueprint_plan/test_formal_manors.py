"""西漠与魔域正式府城的地域边界。"""
from .test_formal_support import FormalCityCase


class XimoFormalTests(FormalCityCase):
    region='ximo'

    def test_original_entry_and_oasis_courts_remain_public(self):
        p=self.planner
        sx, sz = p.layout['_housing']['city_shift']
        self.assertEqual(10, p.road_field[98+sx, 270+sz])
        self.assertTrue(p.walkable((98+sx, 10, 270+sz)))
        self.assertTrue(all(c['access']=='public' for c in p.courtyards))


class MoyuFormalTests(FormalCityCase):
    region='moyu'

    def test_full_high_manor_and_three_rift_bridges(self):
        p=self.planner
        self.assertEqual(128,p.height);self.assertEqual(104,p.manor_manifest['size'][1])
        self.assertEqual(3,sum(r['kind']=='bridge' for r in p.layout['roads']))
        self.assertEqual(2,len(p.manor_scene['edict_roots']))

    def test_archway_stair_edges_and_gallery_turns_have_clearance(self):
        from .manor_access import source_column, standing

        planner = self.planner

        def check(x, y, z, clearance=2):
            u, v = source_column(planner, x, z)
            feet = round(2 * (y + planner.manor_ground_delta))
            self.assertTrue(standing(planner.get, u, feet, v, clearance), (x, y, z))

        # 宽阶必须铺到两侧栏根。上殿的四跑折梯均有两列落脚面。
        for first, level, count, half in ((39, 27, 20, 7), (73, 37, 8, 9)):
            for i in range(count):
                for x in range(-half, half):
                    check(x, level+(i+1)/2, first+i)
        for lane in (0, 1):
            for x, y, z, length, step in ((-20, 49, 97, 8, -1), (-17, 57, 90, 7, 1),
                                           (14, 64, 97, 7, -1), (11, 71, 91, 7, 1)):
                for i in range(length):
                    check(x+lane, y+i+1, z+i*step)
            # 第二跑第一步与转台共用一段净空；只查各格正中会漏掉横梁碰头。
            check(-17+lane, 57, 89, 3)
            check(11+lane, 71, 90, 3)
            check(lane-1, 49, 106)
