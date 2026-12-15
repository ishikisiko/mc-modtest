"""重用已核验施工资源时，三档预设也必须去掉施工外围的旧群系覆盖。"""
import base64
import copy
import gzip
import json
from pathlib import Path
import tempfile
import unittest

from tools.province_capitals.game.compile import canonical, sha, write
from tools.province_capitals.game.compile_v11 import refresh_surface_policy

ROOT = Path(__file__).resolve().parents[2]


class WorldPlanSurfacePolicyTest(unittest.TestCase):
    def test_refresh_keeps_asset_references_and_removes_the_fixed_biome_band(self):
        spec = json.loads((ROOT / 'blueprints/worldplan/rules_v11.json').read_text())
        self.assertNotIn('settled_ecotone', spec)
        assets = {'algorithm': spec['algorithm'], 'capitals': {'bundles': ['capital_donghuang']}, 'sects': {'layouts': ['sect_main']}}
        frozen = {**copy.deepcopy(assets), 'settled_ecotone': {'outer_width': 48}, 'surface_relief': {}}
        preset = {'dimensions': {'minecraft:overworld': {'generator': {'type': 'yuanxian:planned_v11'}}}}
        with tempfile.TemporaryDirectory() as directory:
            out = Path(directory)
            path = out/'data/yuanxian/worldplan/frozen_v11.json'
            index = out/'data/yuanxian/capitals/v4/index.json'
            write(path, frozen)
            write(out/'data/yuanxian/worldgen/world_preset/cultivation.json', preset)
            write(index, {'frozen_rules_sha256': 'mismatch', 'tiles': 1024})
            with self.assertRaises(ValueError):
                refresh_surface_policy(out, spec)
            self.assertEqual(frozen, json.loads(path.read_bytes()))
            write(index, {'frozen_rules_sha256': sha(canonical(frozen)), 'tiles': 1024})
            refreshed = refresh_surface_policy(out, spec)
            result = json.loads(path.read_bytes())
            self.assertEqual({**assets, 'surface_relief': spec['surface_relief']}, result)
            self.assertEqual({'frozen_rules_sha256': sha(canonical(result)), 'tiles': 1024}, json.loads(index.read_bytes()))
            self.assertEqual({'before': sha(canonical(frozen)), 'after': sha(canonical(result))}, refreshed)
            for name in ('cultivation', 'cultivation_medium', 'cultivation_small'):
                path = out / f'data/yuanxian/worldgen/world_preset/{name}.json'
                packed = json.loads(path.read_bytes())['dimensions']['minecraft:overworld']['generator']['rules']
                rules = json.loads(gzip.decompress(base64.b64decode(packed.removeprefix('gzip:'))))
                self.assertNotIn('settled_ecotone', rules)
                self.assertEqual(assets['capitals']['bundles'], rules['capitals']['bundles'])
                self.assertEqual(assets['sects'], rules['sects'])
                self.assertEqual(spec['surface_relief'], rules['surface_relief'])
