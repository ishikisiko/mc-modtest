import json
import tempfile
import unittest
from pathlib import Path
from PIL import Image

from sect_blueprints import court_assets, lift_assets


class LiftAssetsTest(unittest.TestCase):
    def test_generates_deterministic_atlas_models_and_blockstates(self):
        with tempfile.TemporaryDirectory() as first, tempfile.TemporaryDirectory() as second:
            a, b = Path(first), Path(second)
            lift_assets.write_lift_assets(a, court_assets.surface_model)
            lift_assets.write_lift_assets(b, court_assets.surface_model)

            atlas_path = a / 'textures/block/sect_lift/atlas.png'
            self.assertTrue(atlas_path.exists())
            with Image.open(atlas_path) as img:
                self.assertEqual(img.size, (128, 128))
            self.assertEqual(atlas_path.read_bytes(), (b / 'textures/block/sect_lift/atlas.png').read_bytes())

            term_bs = json.loads((a / 'blockstates/sect_lift_terminal.json').read_text(encoding='utf-8'))
            gate_bs = json.loads((a / 'blockstates/sect_lift_gate.json').read_text(encoding='utf-8'))
            self.assertEqual(len(term_bs['variants']), 12)
            self.assertEqual(len(gate_bs['variants']), 13)
            for theme in lift_assets.THEMES:
                self.assertIn(f'facing=north,theme={theme}', term_bs['variants'])
                self.assertIn(f'facing=north,open=false,theme={theme}', gate_bs['variants'])
                self.assertTrue((a / f'models/block/sect_lift_terminal_{theme}.json').exists())
                self.assertTrue((a / f'models/block/sect_lift_gate_{theme}.json').exists())
            self.assertIn('open=true', gate_bs['variants'])


if __name__ == '__main__':
    unittest.main()
