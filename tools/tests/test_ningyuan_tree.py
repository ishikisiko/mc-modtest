import json
import unittest
from itertools import combinations
from tools.ningyuan_tree import assets as a

class NingyuanResourcesTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):cls.files=a.outputs()
    def read(self,path):return json.loads(self.files[a.RES/path])
    def test_whole_family_has_items_states_models_loot_and_names(self):
        catalogue=self.read('data/yuanxian/orchard/catalogue.json')
        for name in catalogue['blocks']:
            state=self.read(f'assets/yuanxian/blockstates/{name}.json')
            self.assertTrue(state.get('variants') or state.get('multipart'),name)
            self.read(f'data/yuanxian/loot_table/blocks/{name}.json')
        for name in catalogue['items']:self.read(f'assets/yuanxian/models/item/{name}.json')
        for name in ('ningyuan_boat','ningyuan_chest_boat','ningyuan_sign','ningyuan_hanging_sign','ningyuan_fruit_cluster','ningyuan_fertilizer'):
            self.read(f'data/yuanxian/recipe/{name}.json')
        for path in ('data/yuanxian/recipe/ningyuan_sapling.json','data/yuanxian/advancement/recipes/ningyuan/ningyuan_sapling.json'):
            self.assertNotIn(a.RES/path,self.files)
            self.assertFalse((a.ROOT/a.RES/path).exists())
    def test_model_references_and_all_faces_have_real_textures(self):
        def references(obj):
            if isinstance(obj,dict):
                for k,v in obj.items():
                    if k in ('model','parent') and isinstance(v,str) and v.startswith('yuanxian:'):
                        yield ('models/'+v.split(':')[1]+'.json')
                    elif k=='textures':
                        for t in v.values():
                            if t.startswith('yuanxian:'):yield ('textures/'+t.split(':')[1]+'.png')
                    else:yield from references(v)
            elif isinstance(obj,list):
                for v in obj:yield from references(v)
        for path,data in self.files.items():
            if 'assets/yuanxian' not in str(path) or path.suffix!='.json' or '/lang/' in str(path):continue
            if '/models/' in str(path):
                for texture in json.loads(data).get('textures',{}).values():
                    self.assertNotIn('iron_bars',texture,str(path))
                    self.assertNotIn('oak_',texture,str(path))
            for ref in references(json.loads(data)):
                p=a.ASSET/ref;self.assertTrue(p in self.files or (a.ROOT/p).is_file(),f'{path}: missing {ref}')
    def test_no_recipe_has_identical_ingredients_to_another_orchard_recipe(self):
        signatures={}
        for path,data in self.files.items():
            if '/recipe/' not in str(path):continue
            r=json.loads(data)
            if r['type']=='minecraft:crafting_shapeless':signature=('shapeless',tuple(sorted(json.dumps(v,sort_keys=True) for v in r['ingredients'])))
            elif r['type']=='minecraft:crafting_shaped':signature=('shaped',tuple(r['pattern']),json.dumps(r['key'],sort_keys=True))
            else:continue
            self.assertNotIn(signature,signatures,(path,signatures.get(signature)));signatures[signature]=path
    def test_growth_pacing_and_wild_fruit(self):
        rules = json.loads((a.ROOT/a.RES/'data/yuanxian/orchard/rules.json').read_text())
        self.assertEqual([0.45, 0.30, 0.20], [tier['bonemeal_success'] for tier in rules['tiers']])
        self.assertEqual([0.3, 0, 0], [tier['mature_fruit_chance'] for tier in rules['tiers']])
        self.assertEqual(0.25, rules['growth']['basic_herb_bonemeal_success'])
        self.assertNotIn('yuanxian:ningyuan_fruit_cluster', self.read('data/minecraft/tags/block/bee_growables.json')['values'])
        for key, value in [('fruit_tick_chance', 8), ('fruit_tick_chance', 18), ('basic_herb_bonemeal_success', 1.1)]:
            with self.subTest(key=key, value=value), self.assertRaises(ValueError):
                a.validate_growth({**rules, 'growth': {**rules['growth'], key: value}})
        rules['tiers'][1]['mature_fruit_chance'] = 0.1
        with self.assertRaises(ValueError):
            a.validate_growth(rules)

    def test_wild_site_selection_precedes_terrain_checks_and_has_one_rarity_roll(self):
        config = self.read('data/yuanxian/worldgen/placed_feature/ningyuan_tree.json')
        criteria = json.loads((a.ROOT/a.RES/'data/yuanxian/orchard/rules.json').read_text())['worldgen']
        first, *checks = config['placement']
        self.assertEqual({'type': 'yuanxian:ningyuan_tree_sites', 'chance': criteria['rarity'],
                          'minimum_spacing': criteria['minimum_spacing']}, first)
        self.assertEqual(['minecraft:surface_water_depth_filter', 'minecraft:heightmap', 'minecraft:biome'],
                         [check['type'] for check in checks])
        structure = self.read('data/yuanxian/worldgen/structure/ningyuan_sanctuary.json')
        group = self.read('data/yuanxian/worldgen/structure_set/ningyuan_sanctuary.json')
        self.assertEqual(criteria['biomes'], structure['biomes'])
        self.assertEqual([{'structure': structure['type'], 'weight': 1}], group['structures'])
        placement = group['placement']
        self.assertEqual((1, 0), (placement['spacing'], placement['separation']))
        self.assertNotIn('frequency', placement)
        self.assertEqual(criteria['village_clearance_chunks'], placement['exclusion_zone']['chunk_count'])

    def test_fruit_break_loot_requires_maturity_and_matches_one_harvest(self):
        r=json.loads((a.ROOT/a.RES/'data/yuanxian/orchard/rules.json').read_text())
        pools=self.read('data/yuanxian/loot_table/blocks/ningyuan_fruit_cluster.json')['pools']
        expected = {(str(i), enriched): tier[key] for i, tier in enumerate(r['tiers'], 1)
                    for enriched, key in [('false', 'low_item'), ('true', 'high_item')]}
        self.assertEqual(6, len(set(expected.values())))
        self.assertEqual(6, len(pools))
        for pool in pools:
            entry, = pool['entries']
            condition, = entry['conditions']
            properties = condition['properties']
            self.assertEqual('2', properties['age'])
            self.assertEqual('false', properties['guarded'])
            self.assertEqual(r['harvest']['count'], entry['functions'][0]['count'])
            self.assertEqual(expected.pop((properties['tier'], properties['enriched'])), entry['name'])
        self.assertFalse(expected)
    def test_selection_and_lantern_collision_come_from_rendered_elements(self):
        geo=self.read('data/yuanxian/orchard/geometry.json')
        variants = self.read('assets/yuanxian/blockstates/ningyuan_fruit_cluster.json')['variants']
        skins = set()
        shapes = set()
        for tier in (1, 2, 3):
            for enriched in (False, True):
                for age in range(3):
                    state = f'age={age},enriched={str(enriched).lower()}'
                    if age == 2:
                        state += f',tier={tier}'
                    name = variants[state]['model'].split(':')[1]
                    model = self.read(f'assets/yuanxian/models/{name}.json')
                    parts = model['elements']
                    bounds = geo['fruit_bounds'][tier - 1][int(enriched)][age]
                    self.assertEqual(bounds, [min(b['from'][i] for b in parts) for i in range(3)] +
                                             [max(b['to'][i] for b in parts) for i in range(3)])
                    for b in parts:
                        for lo, hi in zip(b['from'], b['to']):
                            self.assertTrue(0 <= lo < hi <= 16)
                    if age == 2:
                        skin = model['textures']['skin'].split(':')[1]
                        skins.add(self.files[a.ASSET / f'textures/{skin}.png'])
                        shapes.add(tuple(tuple(b['from'] + b['to']) for b in parts))
        self.assertEqual(6, len(skins))
        self.assertEqual(6, len(shapes))
        for h in (False,True):
            e=a.lantern_model(h)['elements'];self.assertEqual(geo['lantern_shapes'][str(h).lower()],[b['from']+b['to'] for b in e])
            for b in e:
                for lo,hi in zip(b['from'],b['to']):self.assertTrue(0<=lo<hi<=16)
    def test_ripe_sepals_and_skin_do_not_draw_over_the_same_face(self):
        for tier, enriched in a.FRUIT_PROFILES:
            parts = a.fruit_model(2, enriched, tier)['elements']
            for left, right in combinations(parts, 2):
                overlap = [min(left['to'][k], right['to'][k]) - max(left['from'][k], right['from'][k])
                           for k in range(3)]
                for axis in range(3):
                    if all(overlap[k] > 0 for k in range(3) if k != axis):
                        for side in ('from', 'to'):
                            self.assertNotAlmostEqual(left[side][axis], right[side][axis],
                                                      msg=(tier, enriched, left['from'], right['from']))
    def test_direct_nurseries_and_single_wild_claim(self):
        rules=json.loads((a.ROOT/a.RES/'data/yuanxian/orchard/rules.json').read_text())
        for name in ('ningyuan_leaves',*a.CROWNS,'ningyuan_log','ningyuan_wood'):
            drops=self.files[a.RES/f'data/yuanxian/loot_table/blocks/{name}.json']
            self.assertNotIn(b'ningyuan_sapling',drops)
            self.assertNotIn(b'ningyuan_embryo',drops)
        root=self.read('data/yuanxian/loot_table/blocks/ningyuan_root.json')
        buds=root['pools'][1]
        self.assertEqual(1,buds['rolls'])
        for tier,(embryo,sapling) in enumerate(zip(a.EMBRYOS,a.SAPLINGS),1):
            r=self.read(f'data/yuanxian/recipe/ningyuan_nursery_{tier}.json')
            self.assertEqual({'id':'yuanxian:'+sapling,'count':1},r['result'])
            self.assertEqual(['yuanxian:'+embryo,*rules['tiers'][tier-1]['nursery']],[i['item'] for i in r['ingredients']])
            f=self.read(f'data/yuanxian/worldgen/configured_feature/ningyuan_tree_{tier}.json')
            self.assertEqual(tier,f['config']['planted_tier'])
            for phase in ('wild','grown','guarded','grafting'):
                grants=[e['name'] for e in buds['entries'] if e['conditions'][0]['properties']=={'tier':str(tier),'phase':phase}]
                if phase in ('wild', 'guarded'):
                    self.assertEqual(['yuanxian:'+embryo],grants)
                elif phase=='grafting' and tier<3:
                    self.assertEqual(['yuanxian:'+a.EMBRYOS[tier]],grants)
                else:self.assertEqual([],grants)
    def test_generated_files_are_current(self):
        for path,data in self.files.items():self.assertEqual(data,(a.ROOT/path).read_bytes(),str(path))

if __name__=='__main__':unittest.main()
