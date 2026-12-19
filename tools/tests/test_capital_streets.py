"""街坊外表面、地形和入户路的局部回归。整城另由建设末尾的步行检查覆盖。"""
import json
import unittest

import numpy as np

from province_capitals.renovation import access, checks, lingyue_market, steps, streets, streetscape, terrain
from province_capitals.renovation.region_rules.donghuang import valley_waterline
from province_capitals.renovation.street_details import visible_boxes
from province_capitals.renovation.volume import Volume
from province_capitals.vegetation import Tree, boxed_tree, natural_tree, plant_trees
from tools.npcgen.street import CAST, LOOKS
from tools.npcgen.street_roles import ROLES, distribute


class CapitalStreetsTest(unittest.TestCase):
    def test_role_bindings_cover_unique_models_in_atlas_order(self):
        names = [name for group in ROLES for name in group]
        self.assertEqual(len(names), len(set(names)))
        self.assertEqual(set(names), set(LOOKS))
        self.assertEqual([LOOKS[key] for key in names], [look for group in CAST for look in group])
        with self.assertRaises(ValueError):
            list(distribute([(0, 0, 0, 0, 0, 0, -1, 64)]))

    def test_vendors_avoid_repeating_the_look_of_the_next_stall(self):
        slots = len(CAST[1])
        stalls = [(i*64,0,0,0,0,0,1,64) for i in range(slots)]
        stalls.append((1,0,0,0,0,0,1,64))
        looks = list(distribute(stalls))
        self.assertEqual(slots,len(set(looks[:slots])))
        self.assertEqual(looks[slots-1],looks[-1])

    def test_wall_and_post_share_one_visible_layer_not_two(self):
        boxes = [(0,0,0,64,64,8), (11,5,0,25,53,16), (0,35,0,64,40,9)]
        cell = 0,0,0
        solid = {cell:list(range(len(boxes)))}
        blocked = np.zeros((1,1,1),bool)
        paint = np.zeros((64,64),int)
        for i,box in enumerate(boxes):
            for (x,y,_,X,Y,_),faces in visible_boxes(i,cell,box,1<<4,solid,boxes,blocked):
                self.assertEqual(1<<4,faces)
                self.assertFalse(paint[y:Y,x:X].any())
                paint[y:Y,x:X] = i+1
        self.assertTrue(paint.all())
        self.assertEqual(1,paint[0,0])
        self.assertEqual(2,paint[15,12])
        self.assertTrue((paint[35:40,:]==3).all())

    def test_exempt_neighbour_does_not_hide_exposed_edge(self):
        boxes = [(0,0,0,64,64,64), (64,0,0,80,64,64)]
        solid = {(0,0,0):[0], (1,0,0):[1]}
        blocked = np.zeros((1,1,2),bool)
        def east():
            return list(visible_boxes(0,(0,0,0),boxes[0],2,solid,boxes,blocked))
        self.assertEqual([],east())
        blocked[0,0,1] = True
        self.assertEqual([(boxes[0],2)],east())

    def test_cliff_reaches_below_the_old_height_cutoff_but_leaves_flat_ground(self):
        h = np.array([[30,19,12,9,8,8,6,4,4,4,4]],float)
        field = dict(h=h, bed=np.full_like(h,4), water=np.zeros_like(h,bool))
        cliff = terrain.mountain_slopes(field,7)
        self.assertEqual([True]*7+[False]*4,cliff[0].tolist())
        w = Volume.__new__(Volume)
        w.ids,w.states = {'minecraft:air':0},['minecraft:air']
        w.ground = h.astype('i2')
        w.blocks = np.zeros((32,1,h.shape[1]),np.uint16)
        terrain.place_cliff(w,cliff)
        self.assertTrue(w.blocks[20:31,0,0].all())
        self.assertTrue(w.blocks[5:7,0,6].all())
        self.assertFalse(w.blocks[:,0,7:].any())

    def test_valley_water_drops_before_low_banks_and_stays_below_door_lanes(self):
        ground = np.full((10,7),18,np.int16)
        wet = np.zeros_like(ground,bool)
        wet[:,2:5] = True
        ground[:,0] = 5  # 隔着岸边的低地不决定水位。
        ground[5,5] = 12
        ground[8,1] = 11
        grade = np.full_like(ground,15)
        grade[1:] = 14
        surface = valley_waterline(ground,wet,grade,runout=2)
        self.assertEqual([15,14,14,12,12,12,11,11,11,11],surface.tolist())

    def test_workshop_bridge_and_bank_share_a_flat_three_wide_junction(self):
        cfg = json.loads(terrain.SOURCE.read_text())['donghuang']
        bank = cfg['river']['west_bank']
        w = Volume.__new__(Volume)
        w.city = {'region_id':'donghuang','access_paths':[]}
        w.w,w.h,w.d = cfg['size']
        w.ids,w.states = {'minecraft:air':0}, ['minecraft:air']
        w.blocks = np.zeros((w.h,w.d,w.w), np.uint16)
        terrain.base(w, cfg, terrain.load_inputs('donghuang'), 'donghuang')
        # 旧斜桥的栏杆在路幅之外也有残片，普通铺路流程清不掉。
        for x,z,X,Z in ((51,349,66,358), (58,387,73,400)):
            high = np.arange(w.h)[:,None,None] > w.ground[z:Z,x:X]
            states = {w.states[i] for i in np.unique(w.blocks[:,z:Z,x:X][high])}
            self.assertLessEqual(states, {'minecraft:air', terrain.WATER})
        profile = streets.road_surfaces.settings()['profiles']['donghuang']
        market_steps = next(spec for spec in cfg['landmark_streets'] if spec[0] == '工坊市阶')
        w.route_rows.append(terrain.route(*market_steps))
        w.walkways = {}
        deck,_ = streets.pave_streets(w, w.route_rows, np.ones_like(w.ground,bool), (), None, profile, bank)
        streets.finish_streets(w, deck, profile)
        self.assertTrue((deck[346:349,43:83] == 13).all())
        self.assertFalse(w.blocks[14:17,346:349,43:83].any())
        self.assertTrue(w.bridge_landings[346:349,43:83].all())
        for z, y in ((345,14), (344,15)):
            self.assertTrue((deck[z,74:79] == y).all())
            self.assertTrue((w.blocks[y,z,75:78] == w.code(steps.tread(profile['main'],(0,-1)))).all())
            self.assertTrue((w.blocks[y,z,[74,78]] == w.code(profile['shoulder'])).all())
            self.assertFalse(w.blocks[y+1:y+3,z,74:79].any())
        for z, west, east in ((347,53,61),(392,60,72)):
            with self.subTest(bridge=z):
                surface = w.blocks[13,z-1:z+2,west-1:east+2]
                self.assertTrue((surface[:,1:-1] == w.code('minecraft:spruce_planks')).all())
                self.assertTrue((surface[:,[0,-1]] == w.code(terrain.PAVE)).all())
                self.assertFalse(w.blocks[14:17,z-1:z+2,west-1:east+2].any())
                for side in (z-2,z+2):
                    for x in range(west+1,east):
                        fence = w.states[w.blocks[14,side,x]]
                        self.assertIn('dark_oak_fence[east=true', fence)
                        self.assertIn('west=true', fence)
                self.assertEqual(w.code(terrain.WATER),w.blocks[11,z,(west+east)//2])

    def test_new_cut_at_courtyard_keeps_basement_and_paving(self):
        w = Volume.__new__(Volume)
        w.ids,w.states = {'minecraft:air':0}, ['minecraft:air']
        w.ground = np.array([[25,25,25]],np.int16)
        w.blocks = np.zeros((28,1,3), np.uint16)
        cliff = np.array([[True,True,False]])
        terrain.place_cliff(w,cliff)
        w.ground[0,2] = 8
        w.cuts = {(0,0):{(1,10,0)}}
        w.blocks[25,0,1] = w.code('minecraft:stone_bricks')
        terrain.place_cliff(w,cliff,exposed_only=True)
        self.assertEqual('minecraft:stone_bricks',w.states[w.blocks[25,0,1]])
        self.assertEqual(0,w.blocks[10,0,1])
        self.assertTrue(w.blocks[11:25,0,1].all())
        self.assertEqual(0,w.blocks[8,0,1])

    def test_short_riverside_tree_keeps_its_single_block_tip(self):
        w = Volume.__new__(Volume)
        w.ids,w.states,w.trees = {'minecraft:air':0},['minecraft:air'],[]
        boxes = [(72.5,4.5,418.5,1,3,1), (71.5,6.5,417.5,3,1.6,3),
                 (71,5.5,419,2,1.6,2), (73,7.5,417,2,1.6,2), (72.5,8.5,418.5,1,1.6,1)]
        boxed_tree(w,boxes,1,8,'oak')
        tree, = w.trees
        self.assertEqual([(13,419,73)],tree.roots)
        for y in (13,14,15):
            self.assertIn('oak_log',w.states[tree.cells[y,419,73]])
        for y in (16,17,18):
            self.assertIn('oak_leaves',w.states[tree.cells[y,419,73]])
        self.assertEqual(1,sum(y==18 for y,_,_ in tree.cells))

    def test_whole_canopy_reserved_across_a_chunk_edge(self):
        blocks = np.zeros((12,8,32),np.uint16)
        tree = Tree([(2,4,15)],{(2,4,15):1,(3,4,15):1,(4,4,15):2,(4,4,16):2})
        w = Volume.__new__(Volume)
        w.states = ['minecraft:air','minecraft:oak_log[axis=y]','minecraft:oak_leaves']
        w.ids = {state:i for i,state in enumerate(w.states)}
        w.trees,w.blocks,w.h,w.d,w.w = [tree],blocks,12,8,32
        w.ground,w.city = np.ones((8,32),int),{'coverage':{}}
        blocked = np.zeros_like(blocks,bool)
        blocked[4,4,16] = True
        plant_trees(w,blocked)
        self.assertFalse(blocks.any())
        blocked[4,4,16] = False
        plant_trees(w,blocked)
        self.assertEqual(len(tree.cells)+1,np.count_nonzero(blocks))
        self.assertEqual('minecraft:dirt',w.states[blocks[1,4,15]])
        self.assertIn('distance=2,persistent=false',w.states[blocks[4,4,16]])

    def test_diagonal_crown_and_long_branches_have_real_leaf_support(self):
        root=(1,0,0)
        cells={root:'minecraft:jungle_log[axis=y]'}
        cells.update({(2,0,x):'minecraft:jungle_leaves' for x in range(10)})
        cells[3,1,10]='minecraft:jungle_leaves'
        result=natural_tree([root],cells)
        self.assertTrue(cells.keys() <= result.keys())
        for (y,z,x),state in result.items():
            if '_leaves' in state:
                self.assertRegex(state,r'distance=[1-6],persistent=false')
                distance=int(state.split('distance=')[1][0])
                near=[result.get(p,'') for p in ((y+1,z,x),(y-1,z,x),(y,z+1,x),(y,z-1,x),(y,z,x+1),(y,z,x-1))]
                self.assertTrue(any(('_log[' if distance==1 else f'distance={distance-1},') in s for s in near))

    def test_level_shopfront_bridges_dry_gutter_but_not_water(self):
        w = Volume.__new__(Volume)
        w.ids,w.states = {'minecraft:air':0},['minecraft:air']
        w.w,w.d = 7,5
        w.blocks = np.zeros((9,w.d,w.w),np.uint16)
        w.ground = np.full((w.d,w.w),4,np.int16)
        w.ground[:,2:5] = 3
        water = w.code(terrain.WATER)
        w.blocks[4,1,3] = water
        lingyue_market.pave(w, np.array([[2,2.5,2,5,0,5]]), np.array([[5.5,.5,5.5,4.5,.5]]))
        self.assertTrue((w.blocks[4,2,1:6]==w.code(terrain.PAVE)).all())
        self.assertEqual(water,w.blocks[4,1,3])
        self.assertEqual(3,w.ground[1,2])

    def test_landmark_terraces_cover_the_exposed_wall_and_keep_garden_soil(self):
        w = Volume.__new__(Volume)
        w.ids,w.states = {'minecraft:air':0},['minecraft:air']
        w.blocks = np.zeros((10,10,8),np.uint16)
        w.ground = np.full((10,8),3,np.int16)
        terrain.landmark_terraces(w,[(1,1,7,5,8,'paved'),(1,5,7,8,5,'garden')])
        self.assertEqual(w.code(terrain.PAVE),w.blocks[8,2,2])
        self.assertTrue((w.blocks[6:9,4,3]==w.code(terrain.STONE)).all())
        self.assertEqual(w.code('minecraft:grass_block'),w.blocks[5,6,3])
        self.assertFalse(w.blocks[:,8,:].any())

    def test_alley_uses_reachable_street_not_nearest_high_deck(self):
        ground = np.full((9,11),10)
        deck = np.full_like(ground,-1)
        deck[4,3] = 19
        deck[4,9] = 11
        open_ground = np.ones_like(ground,bool)
        open_ground[3:6,5] = False
        def goal(x,z,n):
            return deck[z,x]>=0 and abs(deck[z,x]-10)<=n
        path = access.find_route((2,4),(1,0),open_ground,ground,goal,deck=deck)
        self.assertEqual((9,4),path[-1])
        self.assertNotIn((3,4),path)
        self.assertTrue(all(open_ground[z,x] for x,z in path))
        grades = access.grades(path,ground,10,11)
        self.assertEqual((10,11),(grades[0],grades[-1]))
        self.assertTrue(all(abs(a-b)<=1 for a,b in zip(grades,grades[1:])))

    def test_grade_keeps_flat_street_and_lands_at_a_raised_door(self):
        path = [(x,0) for x in range(12)]
        ground = np.full((1,len(path)),18)
        self.assertEqual([18]*12,access.grades(path,ground,18,18))
        levels = access.grades(path,ground,23,20)
        self.assertEqual([23,23],levels[:2])
        self.assertEqual(20,levels[-1])
        self.assertTrue(all(a-b in (0,1) for a,b in zip(levels,levels[1:])))

    def test_straight_stilt_stairs_have_caps_or_extend_the_approach(self):
        for blocked in (False, True):
            w = Volume.__new__(Volume)
            w.ids,w.states = {'minecraft:air':0},['minecraft:air']
            w.w,w.h,w.d = 9,10,16
            w.city = {'region_id':'nanjiang','access_paths':[]}
            w.route_rows = []
            w.walkways = {}
            w.ground = np.full((w.d,w.w),2,np.int16)
            w.blocks = np.zeros((w.h,w.d,w.w),np.uint16)
            w.blocks[5,6,3:5] = w.code('minecraft:spruce_planks')
            data = dict(houses=[[4,2,6,0,5,5,1,'stilt',True,0]],
                        door_paths={'0':[[3,6,6],[3,5,7],[3,4,8],[3,3,9]]})
            reserved = np.zeros((w.d,w.w),bool)
            reserved[8,4] = blocked
            streetscape.door_paths(w,data,reserved)
            w.street = np.full_like(w.ground,-1)
            for (x,z),h in w.walkways.items():
                w.street[z,x] = h-1
            steps.finish(w,w.street,streets.road_surfaces.settings()['profiles']['nanjiang'],reserved)
            checks.check_flights(w)
            if blocked:
                self.assertGreaterEqual(w.city['access_paths'][0]['length'],6)
                self.assertFalse(any('_stairs[' in v for _,v in w.treads.values()))
                self.assertFalse(w.blocks[:,8,4].any())
            else:
                for i in range(3):
                    stair = w.code(steps.tread('minecraft:spruce_planks',(0,-1)))
                    self.assertTrue((w.blocks[5-i,6+i,2:5]==stair).all())

    def test_single_step_uses_the_same_stone_only_on_the_crossing(self):
        profile = streets.road_surfaces.settings()['profiles']['donghuang']
        w = Volume.__new__(Volume)
        w.w,w.h,w.d = 11,9,9
        w.ids,w.states = {'minecraft:air':0},['minecraft:air']
        w.city = {'region_id':'donghuang','access_paths':[]}
        w.walkways = {}
        w.ground = np.full((w.d,w.w),2,np.int16)
        w.street = w.ground.copy()
        w.street[4:,:] = 3
        w.blocks = np.zeros((w.h,w.d,w.w),np.uint16)
        w.blocks[3,4:,:] = w.code(profile['main'])
        w.route_rows = [dict(points=[[5,int(w.street[z,5]),z] for z in range(1,8)],width=5)]
        steps.finish(w,w.street,profile,np.zeros_like(w.ground,bool))
        self.assertEqual({(x,4) for x in range(3,8)},set(w.treads))
        self.assertTrue(all(state==steps.tread(profile['main']) for _,state in w.treads.values()))
        self.assertTrue(checks.can_walk(w,(5,2,3),(5,3,4)))
        self.assertFalse(checks.can_walk(w,(2,2,3),(2,3,4)))
