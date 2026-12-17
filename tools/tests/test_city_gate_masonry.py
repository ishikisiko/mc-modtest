"""从正式墙线和门台材料检查可走的门洞、门楼、墙身和街坊贴图。"""
from itertools import product
import json
from unittest import TestCase

import numpy as np
from PIL import Image

from buildgen.groups import get_group
from buildgen.town import TownSite, generate_town_plan, validate_town_plan
from housing import materialize
from province_capitals.central.game_models import Factory
from province_capitals.renovation import beiyuan, defences, gate_fittings, masonry, street_details, streetscape, terrain
from province_capitals.renovation.gate_gallery import AIR
from province_capitals.renovation.volume import Volume


def shell(cfg):
    w = Volume.__new__(Volume)
    w.w, w.h, w.d = cfg['size']
    w.blocks = np.zeros((w.h, w.d, w.w), np.uint16)
    w.states, w.ids = [AIR], {AIR: 0}
    w.entities, w.walkways = {}, {}
    empty = dict(bounds=(0, 0, 0, 0), entry=(0, 0, 0), steward=(0, 0, 0))
    w.city = dict(blueprint={}, status={}, life={'places': []}, entries=[], buildings=[], waystones=[],
                  npc_housing=[], player_housing=[empty], qianji=empty, tianheng=empty, placement={})
    return w


class GateMasonryTest(TestCase):
    def test_stone_terrace_wall_uses_the_vanilla_smooth_sandstone_face(self):
        # 东海陆门旁的院墙同时用到整块砂岩和细部压顶。
        self.assertEqual('minecraft:smooth_sandstone', materialize.state('平滑砂岩'))
        self.assertEqual('minecraft:block/sandstone_top', materialize.texture('平滑砂岩'))

    def test_wall_and_gate_faces_share_the_registered_brick(self):
        for region, cfg in json.loads(terrain.SOURCE.read_text()).items():
            if not cfg.get('streetscape'):
                continue
            with self.subTest(region=region):
                w = shell(cfg)
                data = streetscape.layout(w, cfg, region)
                material = cfg['masonry']['body']
                for x, z in data['towers']:
                    self.assertIn(w.ids[material], w.blocks[:, z, x])
                models = defences.draw(w, cfg, data, region, [])
                with np.load(streetscape.inputs(region)[1]) as src:
                    field = {key: src[key] for key in ('details', 'materials', 'pixels', 'flags')}
                original = field['details'].copy()
                masonry.gate_bricks(field, data, cfg, models)
                changed = field['details'][:, 6] != original[:, 6]
                np.testing.assert_array_equal(field['details'][:, :6], original[:, :6])
                u, _, v, width, _, depth, _ = original.astype(int).T
                cx = (u+width/2)/street_details.UNIT
                cz = (v+depth/2)/street_details.UNIT
                for gid, x, z, _, _ in cfg['gates']:
                    local = (abs(cx-x) <= models[gid]['width']/2+2) & (abs(cz-z) < 12)
                    self.assertTrue(np.any(changed & local), gid)
                for x, z, _, _, _, name in data['water_gates']:
                    near = (abs(cx-x) < 23) & (abs(cz-z) < 23)
                    self.assertTrue(np.any(changed & near), name)
                path = terrain.ROOT/'src/main/resources/assets/yuanxian/textures/block/lord_manors'
                with Image.open(path/(material.split(':')[1]+'.png')) as img:
                    tile = img.convert('RGB').resize((32, 32), Image.Resampling.NEAREST)
                np.testing.assert_array_equal(field['pixels'][-1], np.asarray(tile))
                del w

    def test_northern_towers_gates_and_clipped_fittings(self):
        cfgs = json.loads(terrain.SOURCE.read_text())
        for region in ('donghuang', 'beiyuan'):
            cfg = cfgs[region]
            w = shell(cfg)
            if region == 'beiyuan':
                data = beiyuan.layout(w, cfg)
                for i in cfg['tower_vertices']:
                    x, z = data['wall'][i]
                    roof = [w.states[n] for n in w.blocks[:, z+2, x] if n]
                    self.assertTrue(any(b.startswith('minecraft:polished_diorite_stairs') for b in roof))
                    self.assertNotIn(beiyuan.MATERIALS['青黑瓦'], roof)
            else:
                data = terrain.load_inputs(region)
                terrain.base(w, cfg, data, region)
            defences.draw(w, cfg, data, region, [])
            w.city['roads'] = w.route_rows
            with np.load(terrain.market_field(region)) as src:
                field = {key: src[key] for key in ('pixels', 'flags')}
                field['details'] = src['details'][:0]
            gate_fittings.hang(w, field)
            cells, _, lighting = street_details.split_boxes(w, field)
            self.assertFalse(w.entities)
            self.assertEqual(len(cfg['gates']), len(w.gate_panels))
            for panel in w.gate_panels:
                panel.check(cells, lighting)
            for gate, passage in zip(w.city['city_gates'], w.city['blueprint']['public_passages']):
                x, y, z = gate['door']
                half = gate['span']//2
                for u, v in product(range(x-half, x+half+1), range(y, y+gate['height'])):
                    self.assertTrue(w.states[w.blocks[v, z, u]].startswith('yuanxian:city_gate_passage['))
                for u, v, b in passage['surface_columns']:
                    if b != z:
                        self.assertFalse(w.blocks[v:v+passage['height'], b, u].any(), (gate['id'], u, v, b))


class CentralDefencesTest(TestCase):
    @classmethod
    def setUpClass(cls):
        spec = json.loads((terrain.ROOT/'blueprints/province_capitals/central/game-spec.json').read_text())
        cls.factory = Factory(terrain.ROOT, spec)

    def test_gate_arch_and_waterway_keep_the_original_opening(self):
        for kind, width, depth in [('citygate', 220, 100), ('palgate', 220, 80), ('watergate', 140, 60)]:
            water = kind == 'watergate'
            model = self.factory.gate(dict(kind=kind, w=width, d=depth), water=water)
            half = 8 if water else 3
            for x, z in product(range(-half, half+1), range(-depth//10, depth//10)):
                self.assertEqual(not water, (x, z) in model.floor_footprint)
                if water:
                    self.assertNotIn((x, 0, z), model.cells)
                for y in range(1, 6):
                    self.assertEqual(None if water else AIR, model.cells.get((x, y, z)))
                self.assertNotEqual(AIR, model.cells[x, 9, z])
            self.assertEqual(9, sum(s.startswith('minecraft:spruce_stairs') for s in model.cells.values()))

    def test_watchtower_has_entries_on_all_four_sides(self):
        model = self.factory.tower({'w': 50}, kind='watchtower')
        self.assertEqual(4, len(model.doors))
        for x, y, z in model.doors:
            self.assertIn('half=lower', model.cells[x, y, z])
            self.assertIn('half=upper', model.cells[x, y+1, z])
            self.assertNotEqual(AIR, model.cells[x, y-1, z])


class TownGateTest(TestCase):
    def test_short_ovals_keep_one_wall_and_a_clear_approach_to_the_precinct(self):
        brief = get_group('cultivation_town').scale_params['district_brief']
        for seed in (2, 7, 21):
            with self.subTest(seed=seed):
                plan = generate_town_plan(seed, TownSite(), brief)
                self.assertEqual('oval', plan.shape_family)
                self.assertEqual([], validate_town_plan(plan)['errors'])
                core = next(d for d in plan.districts if d.kind == 'civic_core')
                corridor = {(x, z) for x, _ in plan.gates[0].cells for z in range(core.bounds[1]+1)}
                self.assertLessEqual(corridor, plan.spine)
                self.assertFalse(corridor & plan.wall_cells)
                self.assertFalse(core.cells & plan.wall_cells)
                self.assertFalse(plan.parcel_cells & plan.wall_cells)
