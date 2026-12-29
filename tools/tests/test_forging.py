import json
from pathlib import Path
import unittest
from tools import gen_forging_assets as assets
from tools.forging import armor_sets
from tools.forged_arms.assets import specs
from tools.immortal_implements import content
from tools.validate_mod_items import forged_weapon_registrations, registered_items
from tools.modal_runner.remote import commands_for

ROOT=Path(__file__).resolve().parents[2]
class ForgingResourcesTest(unittest.TestCase):
    def test_generator_outputs_match_and_pattern_sources_exist(self):
        generated=assets.outputs()
        for path,data in generated.items():self.assertEqual(data,path.read_bytes(),str(path))
        rules=json.loads((ROOT/'src/main/resources/data/yuanxian/forging/rules.json').read_text())
        registered=(ROOT/'src/main/java/com/example/yuanxian/item/ModItems.java').read_text()
        catalogue=json.loads((ROOT/'src/main/resources/data/yuanxian/equipment/catalogue.json').read_text())
        armor_ids={a['id'] for a in catalogue['items']}
        merchant_patterns=armor_ids|{'yuanxian:rideable_flying_sword'}
        set_pieces=armor_sets.pieces(ROOT)
        set_outputs={piece['id'] for piece,_ in set_pieces.values()}
        data=ROOT/'src/main/resources/data/yuanxian'
        crafts={c['recipe']:c for c in json.loads((data/'forging/workshop.json').read_text())['crafts']}
        self.assertEqual(set_pieces.keys(), {r['id'] for r in rules['recipes'] if r['output'] in set_outputs})
        self.assertEqual(60, len(set_pieces))
        offers=json.loads((ROOT/'src/main/resources/data/yuanxian/world_sim/commerce_rules.json').read_text())['offers']
        forged = {'yuanxian:'+spec['id'] for spec in specs()}
        new = {'yuanxian:'+ident for ident in forged_weapon_registrations(ROOT)}
        from tools.forging.tool_models import added_tools
        variants = {'yuanxian:'+rid for rid,_,_,_ in added_tools(ROOT)}
        implements = {'yuanxian:'+spec['id']: spec for spec in content.items(ROOT)}
        self.assertEqual(91, len(implements))
        self.assertEqual(set(implements), {r['output'] for r in rules['recipes'] if r['output'] in implements})
        item_ids = registered_items()
        for recipe in rules['recipes']:
            if recipe['output'] in implements:
                spec=implements[recipe['output']]
                self.assertIn(recipe['id'],item_ids)
                self.assertEqual(spec['kind'],crafts[recipe['id']]['kind'])
            elif recipe['output'] in forged:
                self.assertIn('WorkshopItems.registerAdditionalPatterns(ITEMS)',registered)
                self.assertTrue(recipe['output'] in new or recipe['output'].split(':')[1] in registered
                                or recipe['output']=='yuanxian:guiyan_sword')
                self.assertEqual('yuanxian:pattern_'+recipe['id'],recipe['pattern'])
            elif recipe['output'] in variants:
                self.assertIn(recipe['id'],item_ids)
                self.assertIn('WorkshopItems.registerAdditionalPatterns(ITEMS)',registered)
                self.assertEqual('yuanxian:pattern_'+recipe['id'],recipe['pattern'])
            elif recipe['output'] in armor_ids | set_outputs:
                self.assertIn('WorkshopItems.registerAdditionalPatterns(ITEMS)',registered)
                craft=crafts[recipe['id']]
                self.assertIn(craft['kind'],('helmet','chestplate','leggings','boots'))
                self.assertEqual('yuanxian:pattern_'+recipe['id'],recipe['pattern'])
            else:
                self.assertIn('"'+recipe['output'].split(':')[1]+'"',registered)
                if crafts[recipe['id']]['kind']=='gauntlet':
                    # 拳套器谱和其他兵器一样，由锻造规则批量注册。
                    self.assertIn('WorkshopItems.registerAdditionalPatterns(ITEMS)',registered)
                    self.assertEqual('yuanxian:pattern_'+recipe['id'],recipe['pattern'])
                else:self.assertIn('"'+recipe['pattern'].split(':')[1]+'"',registered)
            path=ROOT/'src/main/resources/data/yuanxian/recipe'/f"{recipe['pattern'].split(':')[1]}.json"
            if recipe['output'] in merchant_patterns:
                self.assertFalse(path.exists())
                matches=[o for o in offers if o['item']==recipe['pattern'] and o['kind']=='buy']
                self.assertEqual(1,len(matches))
                self.assertEqual('smith',matches[0]['role'])
                self.assertEqual('unlimited',matches[0]['pool'])
                self.assertEqual(0,matches[0]['initial_stock'])
                self.assertEqual(0,matches[0]['medicine_cost'])
            elif recipe['output'] in implements:
                spec=implements[recipe['output']]
                self.assertFalse(path.exists())
                self.assertTrue(crafts[recipe['id']]['requires_pattern'])
                self.assertEqual(spec['realm'],recipe['quality_tier'])
                self.assertEqual(spec['ingots'],recipe['costs'][spec['ingot']])
                self.assertEqual(spec['ingot'],recipe['infusion_material'])
            elif recipe['output'] in set_outputs:
                piece,ingot=set_pieces[recipe['id']]
                self.assertFalse(path.exists())
                self.assertTrue(crafts[recipe['id']]['requires_pattern'])
                self.assertEqual({'head':5,'chest':8,'legs':7,'feet':4}[piece['slot']], recipe['costs'][ingot])
                self.assertEqual(ingot,recipe['infusion_material'])
            elif crafts[recipe['id']]['kind']=='gauntlet':
                # 拳套器谱在铸锭炉制作，没有工作台配方。
                self.assertFalse(path.exists())
                self.assertTrue(crafts[recipe['id']]['requires_pattern'])
            else:
                self.assertEqual(recipe['pattern'],json.loads(path.read_text())['result']['id'])
            for trait in recipe['traits']:
                self.assertIn(recipe['infusion_material'], recipe['costs'])
                self.assertLessEqual(len(set(recipe['costs'])|set(rules['traits'][trait]['costs'])),4)
        self.assertNotIn('channeling',next(r for r in rules['recipes'] if r['id']=='lingxiao_spear')['traits'])
    def test_localized_keys_and_placeholders_match(self):
        for key,(en,zh) in assets.LANG.items():
            self.assertEqual(en.count('%s'),zh.count('%s'),key)
            for lang,text in [('en_us',en),('zh_cn',zh)]:
                data=json.loads((ROOT/f'src/main/resources/assets/yuanxian/lang/{lang}.json').read_text())
                self.assertEqual(text,data[key])
        chinese=json.loads((ROOT/'src/main/resources/assets/yuanxian/lang/zh_cn.json').read_text())
        for key,text in assets.ZH.items():
            self.assertEqual(text,chinese[key])
    def test_focused_runtime_builds_then_runs_only_forging(self):
        commands=commands_for('forging-runtime')
        self.assertEqual(['python3','tools/forging_evidence.py'],commands[-1])
        self.assertIn('com.example.yuanxian.forging.*',commands[-2])
        self.assertFalse(any('release_gate.py' in ' '.join(c) for c in commands))
        lifecycle=commands_for('forging-lifecycle')
        self.assertEqual(['python3','tools/forging_evidence.py','--lifecycle-only'],lifecycle[-1])
        self.assertNotIn('test',lifecycle[0])

class DingGeometryTest(unittest.TestCase):
    def test_open_hearth_and_three_feet_are_structural_and_lit_changes_no_geometry(self):
        from tools.forging import ding
        cold,shape=ding.geometry(False);hot,hot_shape=ding.geometry(True)
        self.assertEqual(shape,hot_shape)
        self.assertEqual([(e['name'],e['from'],e['to']) for e in cold],[(e['name'],e['from'],e['to']) for e in hot])
        self.assertEqual(3,len([e for e in cold if e['name'].endswith('_foot')]))
        self.assertEqual(2,len([e for e in cold if e['name'].endswith('_ear_top')]))
        self.assertFalse(any(e['from'][0]<8<e['to'][0] and e['from'][2]<8<e['to'][2] and e['to'][1]>10.1 for e in cold))
        for e in cold:
            self.assertTrue(all(a<b for a,b in zip(e['from'],e['to'])),e['name'])
            self.assertGreaterEqual(min(e['from']),0)
            self.assertLessEqual(e['to'][0],16);self.assertLessEqual(e['to'][2],16)
        self.assertLessEqual(len(cold),160)
    def test_generated_collision_and_states_have_one_geometry_owner(self):
        from tools.forging import ding
        base=ROOT/'src/main/resources';generated=ding.outputs()
        data=json.loads(generated[base/'data/yuanxian/forging/ding.json'])
        self.assertEqual(ding.geometry()[1],data['collision'])
        states=json.loads(generated[base/'assets/yuanxian/blockstates/forging_table.json'])['variants']
        self.assertEqual(8,len(states))
        for direction,angle in [('north',0),('east',90),('south',180),('west',270)]:
            for lit in ['false','true']:
                self.assertEqual(angle,states[f'facing={direction},lit={lit}']['y'])
        for e in ding.geometry(True)[0]:
            if e['name'].startswith(('ember_','fire_window_')):
                self.assertTrue(all(f['neoforge_data']['block_light']==15 for f in e['faces'].values()))

class MaterialResourcesTest(unittest.TestCase):
    def test_materials_keep_consumers_and_dark_iron_smelting(self):
        from tools.forging import materials
        rules=json.loads((ROOT/'src/main/resources/data/yuanxian/forging/rules.json').read_text())
        generated=materials.outputs()
        registry=(ROOT/'src/main/java/com/example/yuanxian/item/ModItems.java').read_text()
        for m in materials.load():
            rid='yuanxian:'+m['id']
            reference='#'+m['tag']
            if m['trait'] in ('tough','channeling'):
                self.assertEqual({},rules['traits'][m['trait']]['costs'])
                self.assertTrue(any(r['infusion_material'] in (reference,rid) for r in rules['recipes']))
            else:
                self.assertEqual({reference:1},rules['traits'][m['trait']]['costs'])
            namespace,tag=m['tag'].split(':')
            self.assertEqual({'replace':False,'values':[rid]},json.loads(generated[ROOT/f'src/main/resources/data/{namespace}/tags/item/{tag}.json']))
            self.assertIn('"'+m['id']+'"',registry)
            self.assertIn('output.accept('+m['id'].upper()+'.get())',registry)
        for path in materials.retired_paths():
            self.assertNotIn(path,generated)
            self.assertFalse(path.exists(),str(path))
        copper=ROOT/'src/main/resources/data/c/tags/item/ingots/copper.json'
        self.assertNotIn('yuanxian:chitong_ingot',json.loads(copper.read_text())['values'] if copper.exists() else [])
        ids={'yuanxian:'+m['id'] for m in materials.load()}
        # 玄铁砂是工坊精矿的高炉出锭方。
        allowed={'xuantie_ingot_from_smelting.json':'raw_xuantie','xuantie_ingot_from_blasting.json':'raw_xuantie',
                 'xuantie_ingot_sand.json':'xuantie_concentrate'}
        for path in (ROOT/'src/main/resources/data/yuanxian/recipe').glob('*.json'):
            recipe=json.loads(path.read_text());result=recipe.get('result',{})
            if isinstance(result,dict) and result.get('id') in ids:
                self.assertIn(path.name,allowed)
                self.assertEqual({'id':'yuanxian:xuantie_ingot','count':1},result)
                self.assertEqual({'item':'yuanxian:'+allowed[path.name]},recipe['ingredient'])

    def test_repair_uses_main_material_and_base_weapon_costs_are_unchanged(self):
        rules=json.loads((ROOT/'src/main/resources/data/yuanxian/forging/rules.json').read_text())
        self.assertEqual({'#c:spirit_stones/low_grade':1},rules['repair']['costs'])
        self.assertEqual(1, rules['repair']['material_count'])
        for recipe in rules['recipes']:
            self.assertIn(recipe['infusion_material'], recipe['costs'])
        for output, material in rules['repair']['other_materials'].items():
            path = ROOT / 'src/main/resources/data/yuanxian/recipe' / (output.split(':')[1] + '.json')
            recipe = json.loads(path.read_text())
            self.assertEqual(output, recipe['result']['id'])
            self.assertIn({'item': material}, recipe.get('ingredients', recipe.get('key', {}).values()))
        for recipe in rules['recipes'][:2]:
            self.assertEqual({'minecraft:diamond','minecraft:stick','#c:spirit_stones/low_grade'},set(recipe['costs']))
    def test_retired_recipes_fail_check_and_generation_cleans_only_owned_paths(self):
        import tempfile
        from unittest.mock import patch
        from tools.forging import materials
        from tools.forging.tool_models import retired_tool_meshes
        with tempfile.TemporaryDirectory() as temp:
            root=Path(temp)
            config=root/'src/main/resources/data/yuanxian/forging/workshop.json'
            config.parent.mkdir(parents=True,exist_ok=True)
            config.write_text((ROOT/'src/main/resources/data/yuanxian/forging/workshop.json').read_text())
            tool_sets=config.with_name('tool_sets.json')
            tool_sets.write_text((ROOT/tool_sets.relative_to(root)).read_text())
            rules=config.with_name('rules.json');rules.write_text((ROOT/rules.relative_to(root)).read_text())
            retired=list(materials.retired_paths(root))+assets.workshop.retired_paths(root)+list(retired_tool_meshes(root))
            for path in retired:path.parent.mkdir(parents=True,exist_ok=True);path.write_text('{}')
            other=retired[0].with_name('unrelated.json');other.write_text('{}')
            with patch.object(assets,'ROOT',root),patch.object(assets,'outputs',return_value={}):
                with patch('sys.argv',['generator','--check']):self.assertEqual(1,assets.main())
                self.assertTrue(all(p.exists() for p in retired))
                with patch('sys.argv',['generator']):self.assertEqual(0,assets.main())
                with patch('sys.argv',['generator','--check']):self.assertEqual(0,assets.main())
            self.assertTrue(other.exists())
            self.assertFalse(any(p.exists() for p in retired))

    def test_all_ingots_share_the_flat_base_silhouette(self):
        from tools.forging import materials
        from tools import gen_blood_spirit_ingot as blood
        from tools.ingot_shape import base_mask
        base = base_mask()
        for label, rows in (('xuantie_ingot', materials.icon('xuantie_ingot')),
                            ('chitong_ingot', materials.icon('chitong_ingot')),
                            ('blood_spirit_ingot', blood.icon())):
            mask = tuple(p[3] > 0 for row in rows for p in row)
            self.assertTrue(all((not b) or m for b, m in zip(base, mask)), label)
            # Rim lights may add a few pixels, but a different ingot shape (cake/bar/block) cannot.
            self.assertLessEqual(sum(mask) - sum(base), 24, label)

    def test_icons_are_distinct_transparent_sprites_with_visible_silhouettes(self):
        from tools.forging import materials
        from tools.gen_alchemy_assets import png
        seen=set()
        for m in materials.load():
            rows=materials.icon(m['id']);self.assertEqual((32,32),(len(rows),len(rows[0])))
            opaque=sum(p[3]>0 for row in rows for p in row)
            self.assertGreater(opaque,150);self.assertLess(opaque,650)
            self.assertEqual(0,rows[0][0][3]);seen.add(png(rows))
        self.assertEqual(3,len(seen))

class AcquisitionResourcesTest(unittest.TestCase):
    def test_natural_sources_have_tools_drops_biomes_and_bounded_generation(self):
        from tools.forging import acquisition
        config=acquisition.load();out=acquisition.outputs();base=ROOT/'src/main/resources'
        def obj(path):return json.loads(out[base/path])
        ore=obj('data/yuanxian/worldgen/configured_feature/xuantie_ore.json')
        self.assertEqual(config['xuantie']['vein_size'],ore['config']['size'])
        self.assertEqual(0,ore['config']['discard_chance_on_air_exposure'])
        self.assertIn('yuanxian:xuantie_ore',obj('data/minecraft/tags/block/needs_iron_tool.json')['values'])
        self.assertIn('yuanxian:edge_tempering_sand_deposit',obj('data/minecraft/tags/block/mineable/shovel.json')['values'])
        for block,item in [('xuantie_ore','raw_xuantie'),('edge_tempering_sand_deposit','edge_tempering_sand')]:
            loot=obj(f'data/yuanxian/loot_table/blocks/{block}.json')
            alternatives=loot['pools'][0]['entries'][0]['children']
            self.assertEqual('yuanxian:'+block,alternatives[0]['name'])
            self.assertEqual('yuanxian:'+item,alternatives[1]['name'])
            self.assertGreaterEqual(alternatives[1]['functions'][0]['count']['min'],1)
        raw=obj('assets/yuanxian/models/item/raw_xuantie.json')
        self.assertEqual('yuanxian:item/raw_xuantie',raw['textures']['layer0'])
        self.assertIn(base/'assets/yuanxian/textures/item/raw_xuantie.png',out)
        sand=obj('data/yuanxian/worldgen/configured_feature/edge_tempering_sand.json')
        self.assertEqual('yuanxian:edge_tempering_sand',sand['type'])
        self.assertEqual(1,sand['config']['max_water_depth'])
        placement=obj('data/yuanxian/worldgen/placed_feature/edge_tempering_sand.json')['placement']
        self.assertEqual({'type':'minecraft:heightmap','heightmap':'WORLD_SURFACE_WG'},placement[-2])
        self.assertEqual({'type':'minecraft:biome'},placement[-1])
        self.assertEqual(config['sand']['biomes'],obj('data/yuanxian/tags/worldgen/biome/has_edge_tempering_sand.json')['values'])
    def test_invalid_acquisition_bounds_are_rejected_before_export(self):
        import tempfile
        from tools.forging import acquisition
        source=acquisition.load()
        for group,key,value in [('infusion','qi_per_ingot',0),('infusion','max_batch',65),('infusion','qi_per_pulse',100),('xuantie','min_y',100),('sand','max_water_depth',3),('sand','drop_min',0)]:
            data=json.loads(json.dumps(source));data[group][key]=value
            with tempfile.TemporaryDirectory() as temp:
                root=Path(temp);p=root/'src/main/resources/data/yuanxian/forging/acquisition.json';p.parent.mkdir(parents=True);p.write_text(json.dumps(data))
                with self.assertRaises(ValueError):acquisition.load(root)
