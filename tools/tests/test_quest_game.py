"""正式关卡方块导出必须能发现出生点占用、失去支撑和缺失光源。"""
from copy import deepcopy
import unittest

import numpy as np
from tools.quest_realms.game import compile_map, layouts
from tools.quest_realms.game_audit import audit
from tools.quest_realms.model import read
from tools.buildgen.modset import load_modset

class QuestGameTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):cls.maps={name:compile_map(name,read('runtime')) for name in read('runtime')['maps']}
    def test_both_exports_have_clear_routes_stands_and_light_sources(self):
        for name,base in self.maps.items():
            variants = list(layouts(base))
            self.assertEqual(4, len({item['grid_sha256'] for item in variants}))
            self.assertEqual(2, len({tuple(item['exit']) for item in variants}))
            self.assertEqual([],load_modset('vanilla').palette_block_errors(base['palette']))
            self.assertTrue(any('stairs[' in state for state in base['palette']))
            for model in variants:
                with self.subTest(map=name, layout=model['layout']):
                    result = audit(model)
                    self.assertGreater(result['checks'], 3000)
                    self.assertEqual([], result['failures'])
                    self.assertGreater(result['exit_faces'], 0)

    def test_buried_lodestone_and_missing_air_patch_are_detected(self):
        model = deepcopy(list(layouts(self.maps['beast_den']))[-1])
        x,y,z = model['exit']
        model['changes'].remove(next(r for r in model['changes'] if r[-1] == 0))
        for dx,dz in ((1,0),(-1,0),(0,1),(0,-1)):
            model['changes'].append([x+dx,y,z+dz,1,model['palette'].index('minecraft:stone')])
        kinds = {fail['kind'] for fail in audit(model)['failures']}
        self.assertIn('布局还原结果与独立施工的方块网格不一致', kinds)
        self.assertIn('归程台磁石不可操作', kinds)

    def test_tree_by_the_gate_has_support_after_the_forecourt_is_levelled(self):
        source = read('bandit_stronghold')
        x,z = 128,40
        ground = next(area['y'] for area in source['terrain']['platforms']
                      for u,v,w,d in [area['rect']] if u <= x < u+w and v <= z < v+d)
        for model in layouts(self.maps['bandit_stronghold']):
            w,h,d = model['size']
            grid = np.zeros((h,d,w), dtype=np.uint16)
            for runs in (model['runs'],model.get('changes',[])):
                for u,y,v,n,m in runs:
                    grid[y:y+n,v,u] = m
            # 旧寨门前的固定样本。新寨门挪到了西岸，改为检查每棵树的树根。
            wood = model['palette'].index('minecraft:dark_oak_wood')
            if model['layout'] == 'base':
                self.assertEqual('minecraft:coarse_dirt', model['palette'][grid[ground-1,z,x]])
                self.assertEqual(wood, grid[ground,z,x])
            trunk = grid == wood
            leaves = next(i for i,state in enumerate(model['palette']) if state.startswith('minecraft:oak_leaves'))
            # 松树主干在栅格中占 2×2，四格之后进入树冠；排除一格宽的侧根与门楼横梁。
            stems = trunk[1:-4] & trunk[2:-3] & trunk[3:-2] & trunk[4:-1] & (grid[5:] == leaves)
            roots = stems[:,:-1,:-1] & stems[:,1:,:-1] & stems[:,:-1,1:] & stems[:,1:,1:]
            self.assertTrue(roots.any())
            self.assertFalse((grid[:-5,:-1,:-1][roots] == 0).any(), model['layout'])

    def test_route_modules_move_the_entry_fights_and_exit(self):
        for name,base in self.maps.items():
            plans = list(layouts(base))
            self.assertEqual(2, len({tuple(m['entry']) for m in plans}))
            for group in base['encounters']:
                positions = {tuple(tuple(a['pos']) for a in g['actors']) for m in plans
                             for g in m['encounters'] if g['id']==group['id']}
                self.assertEqual(2,len(positions), (name,group['id']))
            self.assertEqual(4,len({(tuple(m['entry']),tuple(m['exit'])) for m in plans}))

    def test_solid_block_at_a_guard_spawn_is_detected(self):
        model=deepcopy(self.maps['bandit_stronghold']);x,y,z=model['encounters'][0]['actors'][0]['pos']
        model['runs'].append([x,y,z,2,model['palette'].index('minecraft:stone')])
        self.assertTrue(any(f['kind']=='站立空间被占用' for f in audit(model)['failures']))
    def test_removing_spawn_support_is_detected(self):
        model=deepcopy(self.maps['beast_den']);x,y,z=model['encounters'][0]['actors'][0]['pos'];model['runs'].append([x,y-1,z,1,0])
        self.assertTrue(any(f['kind']=='没有足下支撑' for f in audit(model)['failures']))
    def test_boundary_does_not_support_a_detached_beam(self):
        model = deepcopy(self.maps['bandit_stronghold'])
        pos = [2, model['size'][1] - 2, 2]
        model['runs'].append([*pos, 1, model['palette'].index('minecraft:dark_oak_wood')])
        failure = next(f for f in audit(model)['failures'] if f['kind'] == '实体构件悬空')
        self.assertEqual(pos, failure['at'])

    def test_missing_lighting_is_detected(self):
        model=deepcopy(self.maps['beast_den']);model['lighting_probes'].append([2,75,2])
        self.assertTrue(any(f['kind']=='检查点缺少直接补光' for f in audit(model)['failures']))

if __name__=='__main__':unittest.main()
