import gzip
import json
from pathlib import Path
import struct
import unittest

from sect_blueprints import court_assets, lighting
from sect_blueprints.columns import ROW


SOURCE = Path(__file__).resolve().parents[2] / 'blueprints/sects'
RULES = json.loads((SOURCE / 'lighting.json').read_bytes())


class CourtLightingTest(unittest.TestCase):
    def test_all_six_lanterns_have_a_matte_frame_and_only_the_shade_glows(self):
        with gzip.open(SOURCE / 'court_components.json.gz') as stream:
            authored = json.load(stream)
        mats = authored['materials']
        groups = court_assets.component_groups(mats, authored['profiles'], RULES)
        self.assertEqual(sum(len(groups[name]) for name in RULES['lanterns']), 100)
        for family in RULES['lanterns']:
            for original, boxes in groups[family]:
                model = court_assets.surface_model(boxes, mats)
                self.assertNotIn('/ingot_blocks/', json.dumps(model), original)
                self.assertEqual(court_assets.physics(boxes, mats)['light'], RULES['block_light'])
                textures = model['textures']
                self.assertIn(court_assets.TEXTURE + family + '_lamp_frame', textures.values())
                lit = 0
                for element in model['elements']:
                    for face in element['faces'].values():
                        if textures[face['texture'][1:]].endswith('_lamp_glass'):
                            self.assertEqual(face['neoforge_data']['block_light'], RULES['shade_light'])
                            self.assertFalse(element['shade'])
                            lit += 1
                        else:
                            self.assertNotIn('neoforge_data', face)
                self.assertGreater(lit, 0)

    def test_lake_study_rows_keep_a_middle_lantern_and_a_pair(self):
        lamps = {(x, 43, 164) for x in (101, 102, 103, 124, 125, 126, 127)}
        lamps.add((102, 44, 164))
        kept = set(lighting.spaced_lamps(lamps, RULES['floor_spacing']))
        self.assertEqual(kept, {(102, 43, 164), (124, 43, 164), (127, 43, 164)})

    def test_buried_rooms_require_explicit_clearing(self):
        spec = {'size': [1, 30, 1], 'arena': {'lifts': []}, 'form': {'materials': [
            {'state': 'minecraft:spruce_planks', 'landform': False},
            {'state': 'minecraft:air', 'landform': True},
            {'state': 'minecraft:smooth_quartz', 'landform': False},
        ]}}
        terrain = struct.pack('<hBB', 20, 255, 128)
        floor = ROW.pack(0, 0, 3, 1, 0)
        air = ROW.pack(0, 0, 4, 8, 1)
        roof = ROW.pack(0, 0, 12, 1, 2)
        self.assertFalse(lighting.ceiling_bays(spec, floor + roof, terrain, RULES))
        self.assertEqual(lighting.ceiling_bays(spec, floor + air + roof, terrain, RULES),
                         {4: {(0, 0): 12}})
