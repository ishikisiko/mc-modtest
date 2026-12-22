import json
from pathlib import Path
import tempfile
import unittest
from tools.forging import materials,acquisition,minerals
from tools.modal_runner.remote import commands_for

ROOT=Path(__file__).resolve().parents[2]
class ForgingTagsTest(unittest.TestCase):
    def test_ore_classification_covers_both_blocks_and_items(self):
        generated=acquisition.outputs();base=ROOT/'src/main/resources/data/c/tags'
        families = ['xuantie','spirit_stone','tin','green_vein_jade','meteoric_iron','silver','cinnabar','magnetite',
                    'cold_iron','tide_crystal','thunder_sand','amber','gengjin']
        for kind in ('item','block'):
            expected = ['#c:ores/' + name for name in families]
            self.assertEqual({'replace':False,'values':expected},json.loads(generated[base/kind/'ores.json']))
            self.assertEqual({'replace':False,'values':['yuanxian:xuantie_ore']},json.loads(generated[base/kind/'ores/xuantie.json']))
            for name in families[2:]:
                members = json.loads(generated[base/kind/'ores'/(name+'.json')])['values']
                self.assertIn('yuanxian:'+name+'_ore', members)
                self.assertNotIn('yuanxian:gengjin_mother', members)
                self.assertNotIn('yuanxian:tide_crystal_bed', members)

    def test_mineral_guide_matches_exported_features_and_drops(self):
        generated = acquisition.outputs()
        base = ROOT/'src/main/resources/data/yuanxian'
        guide = json.loads(generated[base/'forging/ore_guide.json'])
        by_id = {row['id']: row for row in guide}
        self.assertEqual(14, len(by_id))
        self.assertEqual(3, len(by_id['spirit_stone_ore']['bands']))
        for key, spec in minerals.catalogue(ROOT).items():
            row = by_id[key]
            self.assertEqual('yuanxian:'+spec['raw'], row['drops'][0]['item'])
            self.assertEqual(spec['tool'], row['tool'])
            band = row['bands'][0]
            self.assertEqual(spec['size'], band['size'])
            self.assertEqual(spec.get('rarity',1), band['rarity'])
            self.assertEqual(spec.get('attempts',1), band['attempts'])
            if 'surface_depth' in spec:
                self.assertEqual('depth', row['mode'])
                self.assertEqual(spec['surface_depth'], [band['low'],band['high']])
        for key in ('gengjin_ore','tide_crystal_ore'):
            anchor = by_id[key]['drops'][1]
            self.assertFalse(anchor['silk'] or anchor['fortune'])
            self.assertNotEqual(anchor['block'],anchor['item'])
        self.assertEqual('yuanxian:thunder_crystal', by_id['thunder_sand_ore']['drops'][1]['item'])
        self.assertEqual('yuanxian:insect_amber', by_id['amber_ore']['drops'][1]['item'])
    def test_unsafe_or_duplicate_material_tag_paths_fail_before_writing(self):
        source=json.loads((ROOT/'tools/forging/materials.json').read_text())
        for tag in ['yuanxian:../../escape','yuanxian:/absolute','yuanxian:bad//segment',source['materials'][1]['tag']]:
            data=json.loads(json.dumps(source));data['materials'][0]['tag']=tag
            with tempfile.TemporaryDirectory() as temp:
                p=Path(temp)/'materials.json';p.write_text(json.dumps(data))
                with self.assertRaises(ValueError):materials.load(p)
    def test_tag_runtime_is_bounded_and_does_not_repeat_natural_worldgen(self):
        commands=commands_for('forging-tags')
        self.assertEqual(['python3','tools/forging_tags_evidence.py'],commands[-1])
        self.assertEqual(['python3','tools/gen_forging_assets.py','--check'],commands[0])
        self.assertIn('jar',commands[1]);self.assertNotIn('test',commands[1])
        self.assertNotIn('forging_acquisition_evidence.py',' '.join(' '.join(c) for c in commands))
