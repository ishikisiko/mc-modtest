"""在正式东荒城防走线、地形和门台构件上检查南关改造。"""
from itertools import product
import json
import unittest
from unittest.mock import patch

import numpy as np

from province_capitals.renovation import defences, gate_gallery, terrain
from province_capitals.renovation.volume import Volume
from province_capitals.south_gate_review import west_end


def authored_defences(cfg, data):
    # 此夹具加载正式地表和双关，不需要先生成无关建筑及七城捐赠模板。
    w = Volume.__new__(Volume)
    w.w, w.h, w.d = cfg['size']
    w.blocks = np.zeros((w.h, w.d, w.w), np.uint16)
    w.states = [gate_gallery.AIR]
    w.ids = {gate_gallery.AIR: 0}
    w.entities = {}
    w.city = {'entries': [], 'blueprint': {}, 'life': {'places': []}}
    terrain.base(w, cfg, data, 'donghuang')
    defences.draw(w, cfg, data, 'donghuang', [])
    return w


def state(world, pos):
    x, y, z = pos
    return world.states[world.blocks[y, z, x]]


class DonghuangDefencesTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.cfg = json.loads(terrain.SOURCE.read_text())['donghuang']
        cls.data = terrain.load_inputs('donghuang')
        cls.world = authored_defences(cls.cfg, cls.data)

    def test_crown_uses_three_by_three_ground_and_derived_plain_grade(self):
        ground = np.full((20, 30), 7, np.int16)
        ground[:, :11] = 27
        center = [(x, 10) for x in range(2, 28)]
        profile = defences.crown_heights(ground, center, flat_grade=9)
        self.assertEqual(32, profile[10, 11])
        self.assertEqual(14, profile[10, 12])
        self.assertEqual(14, profile[10, 26])
        self.assertEqual(32, profile[11, 12])  # 墙的边列仍与较高的墙心搭接。
        self.assertGreater(defences.crown_heights(ground, center, None)[10, 15], 14)

    def test_both_culverts_keep_one_dry_bar_with_masonry_above(self):
        world = self.world
        body = world.city['town_wall']['material']
        wet = np.argwhere(world.blocks == world.ids[defences.culvert_bars(True)])
        dry = {(int(x), int(y), int(z)) for y,z,x in np.argwhere(
            world.blocks == world.ids[defences.culvert_bars(False)])}
        self.assertTrue(dry)
        by_shore = {z < world.d // 2 for _,_,z in dry}
        self.assertEqual({True, False}, by_shore)
        for x,y,z in dry:
            with self.subTest(pos=(x,y,z)):
                self.assertEqual(defences.culvert_bars(True), state(world, (x,y-1,z)))
                self.assertIn(state(world, (x,y+1,z)), {body, terrain.PAVE} | gate_gallery.STONE_FACES)
                self.assertTrue(all(state(world, (x,k,z)) == defences.culvert_bars(True)
                                    for k in range(int(world.ground[z,x])+1, y)))
        self.assertEqual({(x,z) for _,z,x in wet}, {(x,z) for x,_,z in dry})

    def test_west_tower_matches_preview_and_other_towers_share_its_shape(self):
        w = self.world
        tx,tz = west_end.TOWER
        radius = west_end.ROOF
        x0,z0 = tx-radius,tz-radius
        footprint = w.ground[z0:tz+radius+1, x0:tx+radius+1]
        reference = np.zeros((len(footprint), w.h, len(footprint)), np.uint16)
        preview = {gate_gallery.AIR: 0}
        west_end.build_tower(reference, lambda s:preview.setdefault(s,len(preview)), (x0,z0), footprint.T)
        names = list(preview)
        for u,y,v in np.argwhere(reference):
            self.assertEqual(names[reference[u,y,v]], state(w, (x0+u,y,z0+v)), (x0+u,y,z0+v))
        for x,_,z in self.data['wall']['towers_xyz']:
            with self.subTest(tower=(x,z)):
                deck = np.flatnonzero(w.blocks[:,z,x] == w.ids[gate_gallery.block('spruce_planks')])[-1]
                self.assertEqual(gate_gallery.STONE, state(w, (x+4,deck,z)))
                for dx,dz in product((-2,2), repeat=2):
                    self.assertEqual(gate_gallery.block('stripped_spruce_log',axis='y'), state(w,(x+dx,deck+1,z+dz)))
                self.assertTrue(state(w,(x,deck+8,z)).startswith('minecraft:deepslate_tile_slab['))

    def test_gate_gallery_changes_wings_without_touching_declared_mechanism(self):
        with patch.object(gate_gallery, 'apply'):
            before = authored_defences(self.cfg, self.data)
        after = self.world
        self.assertEqual(before.city, after.city)
        self.assertEqual(before.entities, after.entities)
        mechanism = after.city['city_gates'][0]
        x,y,door_z = mechanism['door']
        sign = next(p for p in after.entities if p[0] == x)
        passage = after.city['blueprint']['public_passages'][0]
        scope = lambda p: (x+p[0], y-1+p[1], sign[2]-gate_gallery.FRONT+p[2])
        protected = {sign, scope(gate_gallery.SIGN_BACK), tuple(mechanism['controller'])}
        protected.update((u,k,z) for u,k,z in product(range(x-mechanism['span']-1,x+mechanism['span']+2),
                         range(y-1,y+mechanism['height']+2), (door_z-1,door_z)))
        protected.update((u,k+dy,v) for u,k,v in passage['surface_columns'] for dy in range(-1,passage['height']))
        self.assertEqual([state(before,p) for p in sorted(protected)], [state(after,p) for p in sorted(protected)])
        self.assertEqual(gate_gallery.STONE, state(after,scope((8,12,0))))
        self.assertEqual(gate_gallery.block('spruce_planks'), state(after,scope((8,13,0))))
        self.assertEqual(gate_gallery.fence_state('x'), state(after,scope((1,14,3))))
        self.assertEqual(gate_gallery.AIR, state(after,scope((1,15,3))))
        self.assertEqual(gate_gallery.AIR, state(after,scope((15,9,0))))
        self.assertEqual([state(before,(u,k,v)) for u,k,v in product(range(130,170),range(15,45),range(4,23))],
                         [state(after,(u,k,v)) for u,k,v in product(range(130,170),range(15,45),range(4,23))])
