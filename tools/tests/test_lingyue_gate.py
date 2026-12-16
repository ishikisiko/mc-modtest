"""从正式地形和城防重建石阶南关、随坡城墙和角楼。"""
from itertools import product
import json
import unittest

import numpy as np

from province_capitals.renovation import defences, gate_fittings, lingyue_gate, terrain, street_details
from province_capitals.renovation.volume import Volume


class LingyueGateTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cfg = json.loads(terrain.SOURCE.read_text())['lingyue']
        data = terrain.load_inputs('lingyue')
        world = Volume.__new__(Volume)
        world.w, world.h, world.d = cfg['size']
        world.blocks = np.zeros((world.h, world.d, world.w), np.uint16)
        world.states = ['minecraft:air']
        world.ids = {'minecraft:air': 0}
        world.entities = {}
        world.city = {'entries': [], 'blueprint': {}, 'life': {'places': []}}
        terrain.base(world, cfg, data, 'lingyue')
        defences.draw(world, cfg, data, 'lingyue', [])
        cls.world = world
        cls.towers = [(round(x*cfg['scale']), round(z*cfg['scale'])) for x, z in cfg['towers']]
        cls.gate, = world.city['city_gates']
        cls.x, cls.y, cls.z = cls.gate['door']

    def state(self, x, y, z):
        return self.world.states[self.world.blocks[y, z, x]]

    def at_gate(self, dx, dy, dz):
        return self.state(self.x+dx, self.y-1+dy, self.z+5+dz)

    def test_slate_roofs_windows_and_open_gallery(self):
        for center, beam, depth in ((-11, 18, 4), (0, 16, 3), (11, 18, 4)):
            for side, facing in ((-1, 'south'), (1, 'north')):
                for rise in range(1, depth):
                    tile = self.at_gate(center, beam+rise, side*(depth-rise))
                    self.assertEqual(lingyue_gate.stairs('deepslate_tile', facing), tile)
                if center:
                    self.assertEqual(lingyue_gate.POST, self.at_gate(center, 15, side*3))
                    self.assertEqual(lingyue_gate.PLASTER, self.at_gate(center+1, 15, side*2))
                    for x in (center-2, center+2):
                        for y in (14, 15):
                            self.assertEqual('minecraft:air', self.at_gate(x, y, side*2))
                        shutter = self.at_gate(x, 16, side*2)
                        self.assertTrue(shutter.startswith('minecraft:spruce_trapdoor['))
                        self.assertIn('facing='+facing, shutter)
                        self.assertIn('open=true', shutter)
            self.assertEqual(lingyue_gate.TILE, self.at_gate(center, beam+depth-1, 0))
            self.assertEqual(lingyue_gate.slab('stone_brick'), self.at_gate(center, beam+depth, 0))
        for x in range(-11, 12):
            self.assertNotEqual('minecraft:air', self.at_gate(x, 12, 0))
            for y in (13, 14):
                self.assertEqual('minecraft:air', self.at_gate(x, y, 0))

    def test_walls_meet_both_wings_at_the_belt_and_leave_the_front_clear(self):
        for side in (-1, 1):
            for x in range(19, 24):
                for z in (2, 3, 4):
                    self.assertEqual('minecraft:polished_tuff', self.at_gate(x*side, 6, z))
                    self.assertEqual('minecraft:tuff_bricks', self.at_gate(x*side, 5, z))
                    self.assertEqual('minecraft:deepslate_bricks', self.at_gate(x*side, 0, z))
            for x in range(8, 19):
                self.assertEqual('minecraft:polished_tuff', self.at_gate(x*side, 6, 6))
                for z in range(7, 13):
                    self.assertEqual('minecraft:air', self.at_gate(x*side, 4, z))

    def test_wall_courses_paired_merlons_and_all_ten_towers(self):
        w = self.world
        self.assertEqual('minecraft:tuff_bricks', w.city['town_wall']['material'])
        self.assertEqual(10, len(set(self.towers)))
        path = np.zeros_like(w.ground, bool)
        for x, z in defences.wall_centers(w.city['town_wall']['points']):
            path[z-1:z+2, x-1:x+2] = True
        path[self.z:self.z+11, self.x-18:self.x+19] = False
        for x, z in self.towers:
            path[z-4:z+5, x-4:x+5] = False
            floors = np.flatnonzero(w.blocks[:, z, x] == w.ids['minecraft:spruce_planks'])
            deck, = floors
            self.assertEqual('minecraft:tuff_bricks', self.state(x, deck-1, z))
            for dx, dz in product((-2, 2), repeat=2):
                self.assertEqual(lingyue_gate.POST, self.state(x+dx, deck+2, z+dz))
            self.assertEqual(lingyue_gate.slab('deepslate_tile'), self.state(x, deck+8, z))

        teeth = set()
        crest = np.zeros_like(w.ground)
        for z, x in zip(*np.nonzero(path)):
            top, = np.flatnonzero(w.blocks[:, z, x] == w.ids['minecraft:polished_tuff'])
            crest[z, x] = top
            self.assertEqual('minecraft:deepslate_bricks', self.state(x, w.ground[z, x]+1, z))
            self.assertEqual('minecraft:tuff_bricks', self.state(x, top-1, z))
            above = self.state(x, top+1, z)
            self.assertIn(above, ('minecraft:air', 'minecraft:stone_bricks'))
            self.assertEqual('minecraft:air', self.state(x, top+2, z))
            if above == 'minecraft:stone_bricks':
                teeth.add((x, top+1, z))
        for axis in (0, 1):
            adjacent = path & np.roll(path, 1, axis)
            delta = crest - np.roll(crest, 1, axis)
            self.assertLessEqual(abs(delta[adjacent]).max(), 1)
        self.assertTrue(teeth)
        for x, y, z in teeth:
            neighbors = {(x-1,y,z), (x+1,y,z), (x,y,z-1), (x,y,z+1)}
            self.assertEqual(1, len(neighbors & teeth), (x, y, z))

    def test_moving_door_and_passage_are_clear(self):
        self.assertTrue(self.state(*self.gate['controller']).startswith('yuanxian:city_gate_winch['))
        for x in range(self.x-4, self.x+5):
            for y in range(self.y, self.y+9):
                self.assertTrue(self.state(x, y, self.z).startswith('yuanxian:city_gate_passage['))
            for z in range(self.z+1, self.z+11):
                for y in range(self.y, self.y+5):
                    self.assertEqual('minecraft:air', self.state(x, y, z))

    def test_five_wide_approach_has_stairs_and_retaining_walls(self):
        w = self.world
        steps = 0
        for z in range(self.z+10, w.d-1):
            height = int(w.ground[z, self.x])
            drop = height-int(w.ground[z+1, self.x])
            self.assertIn(drop, (0, 1))
            steps += drop
            for x in range(self.x-2, self.x+3):
                self.assertEqual(lingyue_gate.STEP if drop else terrain.STONE, self.state(x, height, z))
                self.assertFalse(w.blocks[height+1:height+4, z, x].any(), (x, z))
            for x in (self.x-3, self.x+3):
                for y in range(height-1, int(w.ground[z, x])):
                    self.assertEqual(lingyue_gate.BASE, self.state(x, y, z))
        self.assertGreater(steps, 0)

    def test_wings_and_landing_cover_the_exposed_slope(self):
        for side in (-1, 1):
            for offset in range(3, 19):
                x = self.x+side*offset
                landing = offset <= 6
                for z in range(self.z+10, self.z+(17 if landing else 12)):
                    cap = terrain.STONE if landing else lingyue_gate.BASE
                    self.assertEqual(cap, self.state(x, self.y-1, z))
                    for y in range(int(self.world.ground[z, x])-1, self.y-1):
                        self.assertEqual(lingyue_gate.BASE, self.state(x, y, z))

    def test_plaque_and_paired_lamps_survive_mesh_clipping(self):
        w = self.world
        self.assertEqual('石阶南关', w.gate_panels[0].title)
        self.assertFalse(w.entities)
        # 只导出城门构件，仍使用街市正式图集的已占用位置。
        with np.load(terrain.market_field('lingyue')) as market:
            field = {key: market[key] for key in ('pixels', 'flags')}
            field['details'] = market['details'][:0]
        gate_fittings.hang(w, field)
        self.assertEqual((640, 640), street_details.texture(field).size)
        self.assertEqual(4, len({tile.tobytes() for tile in field['pixels'][-4:]}))
        # 从石阶仰看，字面退到下方石檐后面时，四个字的下半部会被遮住。
        eave_front = (self.z+12)*street_details.UNIT
        glyphs = [row for row in field['details'] if field['flags'][row[6], 1]]
        self.assertEqual(4, len(glyphs))
        for _, _, z, _, _, depth, _ in glyphs:
            self.assertEqual(eave_front, z+depth)
        empty = {'bounds': (0, 0, 0, 0), 'entry': (0, 0, 0), 'steward': (0, 0, 0)}
        w.city.update(player_housing=[empty], qianji=empty, tianheng=empty, buildings=[],
                      waystones=[], roads=w.route_rows, npc_housing=[])
        w.walkways = {}
        cells, _, light = street_details.split_boxes(w, field)
        for dx in range(-5, 6):
            for dy in range(11, 14):
                self.assertTrue(cells.get((self.x+dx, self.y+dy, self.z+11)))
        self.assertEqual({-7, 7}, {x-self.x for x, _, _ in light})
        for side in (-1, 1):
            self.assertEqual(15, light[self.x+side*7, self.y+6, self.z+12])
