"""东海正式重排：海侧容量、公共双埠及不填海的海床。"""
from .test_formal_support import FormalCityCase
from .manor_relayout import half_cells


class DonghaiPlanTests(FormalCityCase):
    region='donghai'

    def test_both_covered_turns_meet_their_doorways(self):
        for z in range(39, 55):
            self.assert_manor_standing(-38, 20, z)
        for z in (52, 53):
            for x in range(-38, -16):
                self.assert_manor_standing(x, 20, z)
        for y in (13, 20):
            for x in range(23, 42):
                self.assert_manor_standing(x, y, 65)
            for z in range(65, 70):
                self.assert_manor_standing(41, y, z)

    def test_seabed_is_kept_outside_the_explicit_new_tidal_channel(self):
        p=self.planner;canal=set().union(*(half_cells(b) for b in p.layout['water_channels']))
        changed=[]
        water=p.city['terrain']['sea_y']
        for z in range(p.depth):
            for x in range(p.width):
                old=p.original_terrain[z*p.width+x]
                if old<water and (x,z) not in canal and p.ground(x,z)!=old:changed.append([x,z,old,p.ground(x,z)])
        self.assertEqual([],changed)
        # 宅地扩建在城西增加了用地，双埠和海床随原城区向东平移。
        housing = p.layout['_housing']
        self.assertEqual(housing['dimensions'][0], p.width)
        self.assertEqual(256, p.width-housing['city_shift'][0])
        piers=[r for r in p.layout['roads'] if r['name'] in ('北埠','南埠')]
        self.assertEqual([56,51],[abs(r['points'][-1][0]-r['points'][0][0]) for r in piers])
