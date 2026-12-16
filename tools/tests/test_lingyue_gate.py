"""从正式地形和城防重建石阶南关，核对门扇、石阶、横匾和灯具。"""
import json
import unittest

import numpy as np

from province_capitals.renovation import defences, lingyue_gate, terrain, street_details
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
        cls.gate, = world.city['city_gates']
        cls.x, cls.y, cls.z = cls.gate['door']

    def state(self, x, y, z):
        return self.world.states[self.world.blocks[y, z, x]]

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
        self.assertEqual('石阶南关', w.gate_title)
        self.assertFalse(w.entities)
        # 只导出城门构件，仍使用街市正式图集的已占用位置。
        with np.load(terrain.market_field('lingyue')) as market:
            field = {key: market[key] for key in ('pixels', 'flags')}
            field['details'] = market['details'][:0]
        lingyue_gate.fittings(w, field, w.gate_title)
        self.assertEqual((640, 640), street_details.texture(field).size)
        self.assertEqual(4, len({tile.tobytes() for tile in field['pixels'][-4:]}))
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
