from __future__ import annotations
import copy,json,tempfile,threading,unittest,urllib.error,urllib.request
from pathlib import Path
from tools.drop_workbench.rules import Invalid,decode,validate
from tools.drop_workbench.server import App,Conflict,SOURCE,Store,ORIGIN
ROOT=Path(__file__).resolve().parents[2]
class WorkbenchTest(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory();self.root=Path(self.tmp.name);self.file=self.root/SOURCE;self.file.parent.mkdir(parents=True);self.original=(ROOT/'src/test/resources/drops/rules_fixture.json').read_bytes();self.file.write_bytes(self.original);self.data=decode(self.original)
        self.catalogue={'items':[{'id':id} for id in ['minecraft:diamond','minecraft:emerald','yuanxian:low_grade_spirit_stone','yuanxian:beast_fire_seed']],'entities':[{'id':id} for id in self.data['entities']],'regions':[{'id':id} for id in ['donghuang','lingyue','beiyuan','donghai','ximo','nanjiang','moyu','zhongzhou']],'realms':json.loads((ROOT/'src/main/resources/data/yuanxian/stats/rules.json').read_text())['realms']}
        from tools.drop_workbench.catalogue import spirit_stone_curve
        from tools.drop_workbench.variants import attach
        self.catalogue['spirit_stone_curve'] = spirit_stone_curve(ROOT)
        self.catalogue['items'] += [{'id':id} for id in ['yuanxian:pill_huiling','yuanxian:pill_zhuji','yuanxian:qingfeng_sword','yuanxian:xuantie_helmet','yuanxian:forged_pickaxe','yuanxian:guiyan_sword','yuanxian:zhenyue_ruler','yuanxian:huashen_dari_helmet']]
        attach(ROOT,self.catalogue['items'],{})
        self.published=self.root/'catalogue.json';self.published.write_text(json.dumps(self.catalogue));self.store=Store(self.root,self.published,self.root/'state')
    def tearDown(self):self.tmp.cleanup()
    def change(self):
        data=copy.deepcopy(self.data);data['entities']['yuanxian:redplate_lizard']={'mode':'replace','drops':[{'item':'minecraft:diamond','min':2,'max':4,'chance':.5}]};return data
    def test_default_table_is_valid_and_noop_preserves_bytes(self):
        current=self.store.read();self.assertEqual(self.data,validate(self.data,self.catalogue));self.store.save(self.data,current['revision']);self.assertEqual(self.original,self.file.read_bytes());self.assertEqual([],list((self.root/'state/history').iterdir()))
    def test_real_save_changes_only_unified_file_and_backs_up_original(self):
        untouched=self.root/'other.json';untouched.write_text('keep');current=self.store.read();saved=self.store.save(self.change(),current['revision']);self.assertNotEqual(saved['revision'],current['revision']);self.assertEqual(self.change(),decode(self.file.read_bytes()));backups=list((self.root/'state/history').glob('*.json'));self.assertEqual(1,len(backups));self.assertEqual(self.original,backups[0].read_bytes());self.assertEqual('keep',untouched.read_text());self.assertFalse(list(self.file.parent.glob('.monster-drops-*.tmp')))
    def test_stale_revision_never_overwrites_external_edits(self):
        revision=self.store.read()['revision'];changed=self.original+b'\n';self.file.write_bytes(changed)
        with self.assertRaises(Conflict):self.store.save(self.change(),revision)
        self.assertEqual(changed,self.file.read_bytes())
    def test_invalid_items_probabilities_counts_and_fields_leave_source_untouched(self):
        invalid=[]
        for field,value in [('item','minecraft:missing'),('item',[]),('chance',1.01),('chance',True),('chance',float('nan')),('min',-1),('max',65),('min',3.5)]:
            d=self.change();d['entities']['yuanxian:redplate_lizard']['drops'][0][field]=value;invalid.append(d)
        d=self.change();d['unknown']=True;invalid.append(d)
        d=self.change();d['entities']['yuanxian:redplate_lizard']['mode']='inherit';invalid.append(d)
        for data in invalid:
            with self.assertRaises(Invalid):self.store.save(data,self.store.read()['revision'])
            self.assertEqual(self.original,self.file.read_bytes())
    def test_realm_stage_limits_and_order_match_stats_definitions(self):
        for realm,stage in [('yuanxian:foundation_establishment',3),('yuanxian:mortal',2),('yuanxian:qi_refining',9)]:
            data=self.change();data['overrides'][0]['when']['min_realm']={'realm':realm,'stage':stage}
            with self.assertRaises(Invalid):validate(data,self.catalogue)
        data=self.change();data['overrides'][0]['when'].update(min_realm={'realm':'yuanxian:golden_core','stage':0},max_realm={'realm':'yuanxian:qi_refining','stage':8})
        with self.assertRaises(Invalid):validate(data,self.catalogue)
    def test_independent_realm_policies_save_for_every_catalogue_slot(self):
        data = copy.deepcopy(self.data)
        # Include creatures with no explicit generic policy, as in the live catalogue.
        self.catalogue['entities'].extend({'id': f'yuanxian:test_{i}'} for i in range(46))
        self.published.write_text(json.dumps(self.catalogue))
        data['realm_entities'] = {
            entity['id']: {
                realm['id']: {'mode': 'append', 'drops': [
                    {'item': 'minecraft:diamond', 'min': 1, 'max': 1, 'chance': (ei + 1) * (ri + 1) / 1000}
                ]}
                for ri, realm in enumerate(self.catalogue['realms'])
            }
            for ei, entity in enumerate(self.catalogue['entities'])
        }
        saved = self.store.save(data, self.store.read()['revision'])
        self.assertEqual(702, sum(map(len, saved['config']['realm_entities'].values())))
        self.assertEqual(data, saved['config'])
        self.assertEqual(self.data['overrides'], saved['config']['overrides'])
        self.assertEqual(self.data['additions'], saved['config']['additions'])
        data['realm_entities']['yuanxian:test_0']['yuanxian:unknown'] = {'mode': 'disabled', 'drops': []}
        with self.assertRaises(Invalid):
            self.store.save(data, saved['revision'])
        self.assertEqual(saved, self.store.read())
    def test_duplicate_keys_invalid_utf8_and_nonfinite_values_rejected(self):
        for value in [b'{"schema":1,"schema":1}',b'\xff',b'{"chance":NaN}']:
            with self.assertRaises(Invalid):decode(value)
    def test_special_fire_requires_its_registered_item(self):
        data=self.change();data['entities']['yuanxian:redplate_lizard']['drops'][0]['factory']='beast_fire'
        with self.assertRaises(Invalid):validate(data,self.catalogue)
    def test_looting_quantity_limit_can_be_omitted_or_saved_explicitly(self):
        data = self.change()
        looting = {'min_per_level': 0, 'max_per_level': 1}
        data['entities']['yuanxian:redplate_lizard']['drops'][0]['looting'] = looting
        save = self.store.save(data, self.store.read()['revision'])
        self.assertEqual(data, save['config'])
        looting['limit'] = 4
        save = self.store.save(data, save['revision'])
        self.assertEqual(data, save['config'])
        looting['limit'] = 0
        with self.assertRaises(Invalid):
            self.store.save(data, save['revision'])
        self.assertEqual(save, self.store.read())
    def test_only_one_concurrent_writer_accepts_the_same_revision(self):
        revision=self.store.read()['revision'];results=[]
        def writer(n):
            data=self.change();data['entities']['yuanxian:redplate_lizard']['drops'][0]['min']=n
            try:self.store.save(data,revision);results.append('saved')
            except Conflict:results.append('conflict')
        threads=[threading.Thread(target=writer,args=(i,)) for i in [1,2]]
        for t in threads:t.start()
        for t in threads:t.join()
        self.assertCountEqual(['saved','conflict'],results)
    def test_quality_and_rarity_survive_save_read_and_restore(self):
        for item,value in [('yuanxian:pill_huiling',4),('yuanxian:pill_zhuji',4),('yuanxian:qingfeng_sword',2),('yuanxian:xuantie_helmet',3),('yuanxian:forged_pickaxe',0)]:
            data=self.change();d=data['entities']['yuanxian:redplate_lizard']['drops'][0];d.update(item=item,quality=value)
            saved=self.store.save(data,self.store.read()['revision']);self.assertEqual(value,saved['config']['entities']['yuanxian:redplate_lizard']['drops'][0]['quality']);self.assertEqual(data,decode(self.file.read_bytes()))
        data=self.change();data['entities']['yuanxian:redplate_lizard']['drops'][0]['rarity']='epic';saved=self.store.save(data,self.store.read()['revision']);self.assertEqual('epic',saved['config']['entities']['yuanxian:redplate_lizard']['drops'][0]['rarity'])
    def test_invalid_variants_never_replace_the_file(self):
        for item,field,value in [('yuanxian:pill_huiling','quality',0),('yuanxian:pill_huiling','quality',5),('yuanxian:pill_huiling','quality',1.5),('yuanxian:pill_huiling','quality',True),('yuanxian:pill_huiling','quality',None),('yuanxian:pill_huiling','quality','4'),('minecraft:diamond','quality',4),('yuanxian:qingfeng_sword','rarity','epic'),('minecraft:diamond','rarity','legendary'),('minecraft:diamond','rarity',None),('minecraft:diamond','rarity',4)]:
            data=self.change();d=data['entities']['yuanxian:redplate_lizard']['drops'][0];d.update(item=item);d[field]=value
            with self.assertRaises(Invalid):self.store.save(data,self.store.read()['revision'])
            self.assertEqual(self.original,self.file.read_bytes())
    def test_component_capabilities_use_actual_registered_families(self):
        by={v['id']:v for v in self.catalogue['items']}
        self.assertEqual([1,2,3,4],by['yuanxian:pill_huiling']['qualities'])
        for item in ('guiyan_sword', 'zhenyue_ruler', 'huashen_dari_helmet'):
            self.assertEqual([0,1,2,3,4], by['yuanxian:'+item]['qualities'])
            self.assertEqual([], by['yuanxian:'+item]['rarities'])
        self.assertEqual([],by['minecraft:diamond']['qualities'])

    def test_spirit_stone_scaling_and_large_fixed_quantities_save_independently(self):
        data = self.change()
        rule = data['entities']['yuanxian:redplate_lizard']
        drop = rule['drops'][0]
        drop.update(item='yuanxian:low_grade_spirit_stone', min=1, max=3, scale_by_realm=True)
        scaled = self.store.save(data, self.store.read()['revision'])
        self.assertEqual(data, scaled['config'])
        drop.update(max=20000)
        with self.assertRaises(Invalid):
            self.store.save(data, scaled['revision'])
        drop.pop('scale_by_realm')
        fixed = self.store.save(data, scaled['revision'])
        self.assertEqual(data, fixed['config'])
        for item, scale in [('minecraft:diamond', True), ('yuanxian:low_grade_spirit_stone', 1)]:
            drop.update(item=item, max=3, scale_by_realm=scale)
            with self.assertRaises(Invalid):
                self.store.save(data, fixed['revision'])
            self.assertEqual(fixed, self.store.read())

class HttpTest(WorkbenchTest):
    def setUp(self):
        super().setUp();self.http=App(('127.0.0.1',0),self.store,b'fixture-password');self.thread=threading.Thread(target=self.http.serve_forever,daemon=True);self.thread.start();self.base='http://127.0.0.1:'+str(self.http.server_port)
    def tearDown(self):self.http.shutdown();self.http.server_close();self.thread.join();super().tearDown()
    def call(self,path,data=None,headers=None):
        request=urllib.request.Request(self.base+path,data=None if data is None else json.dumps(data).encode(),headers={'Content-Type':'application/json',**(headers or {})})
        try:
            with urllib.request.urlopen(request) as r:return r.status,json.load(r)
        except urllib.error.HTTPError as e:return e.code,json.load(e)
    def test_login_save_conflict_and_history_restore(self):
        self.assertEqual(401,self.call('/api/save',self.change())[0]);self.assertEqual(401,self.call('/api/session',{'password':'bad'})[0]);status,session=self.call('/api/session',{'password':'fixture-password'});self.assertEqual(200,status);headers={'Authorization':'Bearer '+session['token'],'If-Match':self.store.read()['revision']}
        status,saved=self.call('/api/save',self.change(),headers);self.assertEqual(200,status);self.assertEqual(409,self.call('/api/save',self.data,headers)[0]);status,history=self.call('/api/history',headers=headers);self.assertEqual(200,status);headers['If-Match']=saved['revision'];status,restored=self.call('/api/restore',{'id':history['records'][0]['id']},headers);self.assertEqual(200,status);self.assertEqual(self.data,restored['config']);self.assertEqual(self.original,self.file.read_bytes())
    def test_untrusted_origin_and_traversal_rejected(self):
        self.assertEqual(403,self.call('/api/session',{'password':'fixture-password'},{'Origin':'https://example.invalid'})[0]);self.assertEqual(404,self.call('/etc/passwd')[0]);self.assertEqual(404,self.call('/api/../etc/passwd')[0])
    def test_no_password_or_token_in_public_state(self):
        status,data=self.call('/api/state');self.assertEqual(200,status);self.assertNotIn('fixture-password',json.dumps(data));self.assertEqual(SOURCE.as_posix(),data['path']);self.assertFalse(self.call('/api/health')[1]['authenticated'])

    def test_missing_drop_table_returns_readable_error_and_recovers(self):
        self.file.unlink()
        request = urllib.request.Request(self.base + '/api/state', headers={'Origin': ORIGIN})
        with self.assertLogs(level='ERROR') as logs, self.assertRaises(urllib.error.HTTPError) as caught:
            urllib.request.urlopen(request).close()
        with caught.exception as response:
            self.assertEqual(503, response.code)
            self.assertEqual(ORIGIN, response.headers['Access-Control-Allow-Origin'])
            self.assertIn('无法读取统一掉落表', json.load(response)['error'])
        self.assertIn('FileNotFoundError', logs.output[0])

        self.file.write_bytes(self.original)
        self.assertEqual(self.data, self.call('/api/state')[1]['config'])

class NativeLootAndCategoriesTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        from tools.drop_workbench.catalogue import Assets
        from tools.drop_workbench.loot import LootReader
        client=Path.home()/'.gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar'
        if not client.is_file():raise unittest.SkipTest('需要精确版本Minecraft客户端资源缓存')
        cls.assets=Assets(ROOT,client);cls.reader=LootReader(cls.assets,{'minecraft':{},'yuanxian':{}})
    @classmethod
    def tearDownClass(cls):cls.assets.client.close()
    def test_zombie_rare_pool_has_gate_weight_and_zero_quantity(self):
        rows=self.reader.table('minecraft:entities/zombie')['rows'];flesh=next(r for r in rows if r['item']=='minecraft:rotten_flesh');iron=next(r for r in rows if r['item']=='minecraft:iron_ingot')
        self.assertEqual('0–2',flesh['quantity']);self.assertAlmostEqual(2/3,flesh['chance']);self.assertAlmostEqual(.025/3,iron['chance']);self.assertIn('玩家击杀',iron['conditions']);self.assertTrue(any('3.5%/4.5%/5.5%' in v for v in iron['conditions']))
    def test_fire_smelt_and_multi_rolls_are_preserved(self):
        pig=self.reader.table('minecraft:entities/pig')['rows'][0];self.assertTrue(any('着火' in v and 'cooked_porkchop' in v for v in pig['notes']))
        witch=self.reader.table('minecraft:entities/witch')['rows'];self.assertTrue(any(r['rolls']=='1–3' for r in witch));self.assertTrue(any('抢夺每级' in v for r in witch for v in r['notes']))
    def test_magma_cube_conditional_selection_does_not_claim_fixed_chance(self):
        rows=self.reader.table('minecraft:entities/magma_cube')['rows'];self.assertEqual(4,len(rows));self.assertTrue(all(r['chance'] is None for r in rows));self.assertTrue(any('青蛙品种' in v for r in rows for v in r['conditions']))
    def test_creeper_music_disc_tag_expands_actual_choices(self):
        rows=self.reader.table('minecraft:entities/creeper')['rows'];discs=[r for r in rows if r['item'].startswith('minecraft:music_disc_')];self.assertEqual(12,len(discs));self.assertTrue(all(r['conditions'] for r in discs));self.assertAlmostEqual(1,sum(r['chance'] for r in discs))
    def test_sheep_color_table_references_meat_without_losing_count(self):
        rows=self.reader.table('minecraft:entities/sheep/white')['rows'];self.assertEqual({'minecraft:white_wool','minecraft:mutton'},{r['item'] for r in rows});mutton=next(r for r in rows if r['item']=='minecraft:mutton');self.assertEqual('1–2',mutton['quantity']);self.assertEqual(1,mutton['chance']);self.assertEqual('minecraft:entities/sheep',mutton['reference'])
    def test_mod_material_baseline_displays_looting_without_a_quantity_limit(self):
        row=self.reader.table('yuanxian:entities/redplate_lizard')['rows'][0]
        self.assertEqual('yuanxian:redplate_scale',row['item'])
        self.assertEqual('1–2',row['quantity'])
        self.assertEqual(1,row['chance'])
        self.assertEqual(['抢夺每级增加 0–1 个'],row['notes'])
    def test_evil_cultivator_lists_runtime_drops_alongside_its_loot_table(self):
        from tools.drop_workbench.loot import native_loot

        entity_id = 'yuanxian:evil_cultivator'
        entities = {entity_id: {'id': entity_id}}
        native_loot(self.assets, self.reader.langs, entities)
        loot = entities[entity_id]['native_loot']
        self.assertEqual([], loot['raw']['pools'])
        info = loot['evil_cultivator_drops']
        rules = json.loads(self.assets.read('data/yuanxian/wilderness/evil_cultivator.json'))
        self.assertEqual(rules['manual_preference'], info['manual_preference'])
        for name, tier in zip(('ordinary', 'prodigy'), info['tiers'], strict=True):
            for key in ('spirit_stones', 'manual_chance', 'grade_weights'):
                self.assertEqual(rules[name][key], tier[key])
    def test_purpose_category_wins_over_block_or_equipment_word(self):
        from tools.drop_workbench.categories import classify
        ids=['yuanxian:pill_huiling','yuanxian:medium_grade_spirit_stone','yuanxian:spirit_leaf','yuanxian:qingfeng_sword','yuanxian:xuantie_chestplate','yuanxian:workpiece_qingfeng_sword_rough','minecraft:acacia_planks','minecraft:acacia_sign','minecraft:iron_ingot']
        items=[{'id':id,'name':id,'namespace':id.split(':')[0],'is_block':id in {'minecraft:acacia_planks','minecraft:acacia_sign','yuanxian:spirit_leaf'}} for id in ids];categories=classify(ROOT,self.assets,items);by={v['id']:v['category'] for v in items}
        for id in ['yuanxian:medium_grade_spirit_stone','yuanxian:spirit_leaf','yuanxian:workpiece_qingfeng_sword_rough','minecraft:iron_ingot']:self.assertEqual('materials',by[id])
        self.assertEqual('pills',by['yuanxian:pill_huiling']);self.assertEqual('weapons',by['yuanxian:qingfeng_sword']);self.assertEqual('armor',by['yuanxian:xuantie_chestplate']);self.assertEqual('blocks',by['minecraft:acacia_planks']);self.assertEqual('decoration',by['minecraft:acacia_sign']);self.assertEqual(['materials','pills','weapons'],[v['id'] for v in categories[:3]])
    def test_all_native_entity_tables_have_no_silently_unsupported_operators(self):
        from tools.drop_workbench.loot import native_loot
        ids=[]
        for n in self.assets.client.namelist():
            if n.startswith('data/minecraft/loot_table/entities/') and n.endswith('.json'):ids.append('minecraft:'+n[len('data/minecraft/loot_table/'):-5])
        ids += ['yuanxian:entities/'+p.stem for p in (ROOT/'src/main/resources/data/yuanxian/loot_table/entities').glob('*.json')]
        for id in ids:self.reader.table(id)
        self.assertEqual(set(),self.reader.unsupported)

class FateDirectoryTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        from tools.drop_workbench.fates import build
        cls.directory = build(ROOT)
        cls.entries = {row['id']: row for row in cls.directory['fates']}

    def test_costs_tiers_and_candidate_pools_come_from_enabled_definitions(self):
        data = ROOT / 'src/main/resources/data/yuanxian'
        expected = {}
        for path in (data / 'yuanxian/innate_fate').glob('*.json'):
            definition = json.loads(path.read_text())
            if definition.get('enabled', True):
                expected['yuanxian:' + path.stem] = (
                    definition['tier'], definition['cost'], definition.get('npc_eligible', True))
        self.assertEqual(expected, {key: (row['tier'], row['cost'], row['npc_eligible'])
                                    for key, row in self.entries.items()})
        self.assertEqual(len(expected), len(self.directory['fates']))
        self.assertEqual(self.directory['npc_budget'], json.loads((data / 'fates/npc_rules.json').read_text())['point_budget'])
        self.assertTrue(all(row['name'] and row['description'] for row in self.entries.values()))

    def test_effect_units_and_special_tables(self):
        def stats(name):
            return dict(self.entries['yuanxian:' + name]['facts'])

        self.assertEqual('-20%', stats('burning_star')['最大生命'])
        self.assertEqual('0.2 秒', stats('innate_sword_heart')['精闪窗口'])
        self.assertEqual('60 点', stats('alchemy_prodigy')['开局炼丹资质'])
        self.assertEqual('×4', stats('clod')['炼丹／炼器正态方差倍率'])
        self.assertEqual('24 格', stats('treasure_sense')['感知奖励箱的范围'])
        sword = self.entries['yuanxian:primordial_sword_bone']
        self.assertIn('驭剑令', sword['sections'][0]['title'])
        self.assertIn('各用剑击伤', dict(sword['sections'][0]['facts'])['进化条件'])
        self.assertEqual(['化神', '+25%', '32 格', 200, 24, '0.9 秒', '3 门'], sword['sections'][1]['rows'][-1])
        self.assertEqual('yuanxian:sacred_earth_heart',
                         self.entries['yuanxian:sacred_earth_embryo']['sections'][0]['technique'])
        choices = stats('school_insight')['可选流派'].split('、')
        self.assertIn('剑', choices)
        self.assertNotIn('通用', choices)
        self.assertNotIn('御剑', choices)

    def test_martial_fates_use_real_costs_units_and_forms(self):
        line = dict(self.entries['yuanxian:hold_the_pass']['facts'])
        self.assertEqual('×1.4', line['迎击伤害倍率'])
        self.assertEqual('+20 点', line['枪术资质'])
        self.assertEqual('3 个', line['最多拦截'])
        self.assertEqual('+5 点', dict(self.entries['yuanxian:fire_affinity']['facts'])['火灵根'])
        self.assertEqual('+30 点', dict(self.entries['yuanxian:phoenix_body']['facts'])['火灵根'])
        muster = self.entries['yuanxian:general_star']
        self.assertEqual('30 秒', dict(muster['sections'][0]['facts'])['冷却'])
        self.assertIn('点将幡', muster['description'])
        beast = self.entries['yuanxian:beast_forms']
        self.assertEqual('20 秒', dict(beast['sections'][0]['facts'])['冷却'])
        self.assertEqual(['狼形', '虎形', '猿形', '螭形'], [r[0] for r in beast['sections'][1]['rows']])


class TechniqueDirectoryTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        from tools.drop_workbench.techniques import build

        cls.directory = build(ROOT)
        cls.entries = {entry['id']: entry for entry in cls.directory['techniques']}

    def technique(self, name):
        return self.entries['yuanxian:' + name]

    def test_registered_techniques_in_workbench_categories_are_browsable(self):
        source = ROOT / 'src/main/resources/data/yuanxian/yuanxian/technique'
        groups = {group['id']: group for group in self.directory['categories']}
        self.assertEqual(['core', 'active', 'elemental', 'movement', 'legacy'], list(groups))
        expected_ids = set()
        for path in source.glob('*.json'):
            definition = json.loads(path.read_text())
            if definition['category'] not in ('core', 'active', 'movement'):
                continue
            expected_ids.add('yuanxian:' + path.stem)
            entry = self.technique(path.stem)
            self.assertEqual(definition['category'], entry['category'])
            self.assertEqual(definition['grade'], entry['grade'])
            self.assertTrue(entry['realm'])
            routes = groups[entry['group']]['routes']
            if routes:
                self.assertIn(entry['route'], routes)
            self.assertNotIn('待配置', entry['effect']['name'])
        self.assertEqual(expected_ids, self.entries.keys())
        self.assertEqual(len(expected_ids), len(self.directory['techniques']))

    def test_five_elements_use_spell_schools_not_the_affinity_of_a_weapon_or_heart(self):
        from collections import Counter

        spells = [row for row in self.entries.values() if row['group'] == 'elemental']
        self.assertEqual({'metal': 20, 'wood': 21, 'water': 20, 'fire': 21, 'earth': 20},
                         Counter(row['route'] for row in spells))
        self.assertEqual({'basic': 5, 'burst': 5, 'field': 5, 'escape': 5, 'aura': 1, 'realm': 81},
                         Counter(row['kind'] for row in spells))
        self.assertTrue(all(row['category'] == 'active' and row['source'] for row in spells))
        self.assertEqual('active', self.technique('taibai_jianjing')['group'])
        self.assertEqual('sword', self.technique('taibai_jianjing')['route'])
        for name in ('yuqi_xingbing', 'yuqi_tongxuan'):
            self.assertEqual('general', self.technique(name)['route'])
            self.assertIsNone(self.technique(name)['school'])
        self.assertEqual('legacy', self.technique('fenying_bu')['group'])
        self.assertEqual('movement', self.technique('liuyun_bu')['group'])
        self.assertEqual('core', self.technique('sacred_earth_heart')['group'])
        for realm in ('nascent_soul', 'spirit_transformation'):
            self.assertEqual(20, sum(row['realm_id'] == 'yuanxian:' + realm for row in spells))

    def test_hand_combos_and_escape_actions_are_distinct_from_guards(self):
        for id, steps in [('jinmang_shu', 3), ('lingzhong_shu', 3), ('shuiren_shu', 4),
                          ('linghuo_shu', 3), ('yandan_shu', 2)]:
            basic = self.technique(id)
            self.assertEqual(steps, len(basic['combo']['steps']))
            self.assertIn('基础耗灵', dict(basic['effect']['stats']))
        self.assertEqual('32 格', self.technique('jinmang_shu')['combo']['range'])
        for entry in self.entries.values():
            if entry.get('kind') in ('escape', 'aura'):
                self.assertNotIn('护体减伤', dict(entry['effect']['stats']))
                self.assertTrue(entry['effect']['note'])
        self.assertEqual('15 格', dict(self.technique('jinguang_dun')['effect']['stats'])['最远位移'])
        self.assertEqual('3.5 格', dict(self.technique('raoshen_huohuan')['effect']['stats'])['火环半径'])
        self.assertIn('护体减伤', dict(self.technique('jingang_zhang')['effect']['stats']))

    def test_elemental_previews_use_the_authored_timelines_and_live_cast_steps(self):
        from tools.realm_arts_preview.build import catalogue

        runtime = json.loads((ROOT / 'src/main/resources/data/yuanxian/combat/elemental_arts.json').read_text())
        self.assertEqual(runtime['rules'], self.directory['preview_rules'])
        spells = {art['id']: art['elemental'] for art in runtime['arts']}
        timelines = {'yuanxian:' + art['id']: art for art in catalogue(ROOT, verbose=False)['arts']}
        for entry in self.entries.values():
            with self.subTest(id=entry['id']):
                if entry['group'] != 'elemental' and 'preview' not in entry:
                    continue
                preview = entry['preview']
                if entry['id'] in spells:
                    self.assertEqual(spells[entry['id']], preview['spell'])
                    self.assertEqual(runtime['combos'].get(entry['id']), preview['combo'])
                    self.assertEqual('combo' in entry, bool(preview['combo']))
                else:
                    art = timelines[entry['id']]
                    for key in ('motion', 'events', 'route', 'length', 'revised', 'realmIndex', 'action', 'visual'):
                        self.assertEqual(art[key], preview[key])
                    self.assertEqual([step['times'] for step in art['damage']['steps']],
                                     [step['times'] for step in preview['damage']['steps']])

    def test_gallery_references_each_playable_move_once_and_skips_empty_routes(self):
        from tools.drop_workbench.techniques import preview_groups

        groups = self.directory['preview_groups']
        elemental = next(g for g in groups if g['id'] == 'elemental')
        self.assertEqual('fire', elemental['default_route'])
        self.assertEqual(['metal', 'wood', 'water', 'fire', 'earth'], [s['id'] for s in elemental['routes']])
        listed = []
        for group in groups:
            self.assertIn(group['default_route'], [section['id'] for section in group['routes']])
            for section in group['routes']:
                self.assertIn(section['featured'], section['ids'])
                for key in section['ids']:
                    self.assertEqual(group['id'], self.entries[key]['group'])
                    self.assertEqual(section['id'], self.entries[key].get('route', ''))
                    listed.append(key)
        self.assertCountEqual(listed, (key for key, entry in self.entries.items() if entry.get('preview')))

        # 只给另一门流派接入一招时，无需先补齐其他流派，也不依赖原来的开场招式。
        routes = {c['id']: c['routes'] for c in self.directory['categories']}
        realms = [key for key, _ in self.directory['realms']]
        sword = dict(self.technique('taibai_jianjing'), preview={'motion': 'draw'})
        sample = [self.technique('shuiren_shu'), self.technique('liuyun_bu'), sword]
        partial = preview_groups(sample, routes, realms)
        self.assertEqual(['active', 'elemental'], [g['id'] for g in partial])
        self.assertEqual(['sword', 'water'], [g['default_route'] for g in partial])
        for section_group in partial:
            section, = section_group['routes']
            self.assertEqual([section['featured']], section['ids'])
        movement = dict(self.technique('liuyun_bu'), preview={'motion': 'retreat'})
        group, = preview_groups([movement], routes, realms)
        self.assertEqual('movement', group['id'])
        self.assertEqual([movement['id']], group['routes'][0]['ids'])
        self.assertEqual([], preview_groups([], routes, realms))

    def test_details_use_runtime_effects_and_merged_learning_thresholds(self):
        sword = self.technique('taibai_jianjing')
        self.assertEqual('筑基', sword['realm'])
        self.assertIn(('剑类资质', '至少 200 点'), sword['learning'])
        self.assertIn(('金系资质', '至少 200 点'), sword['learning'])
        self.assertIn(('前置功法', '《天罡剑典》已学'), sword['learning'])
        self.assertIn(('锁定距离', '48 格'), sword['effect']['stats'])
        cone = dict(self.technique('canglang_chong')['effect']['stats'])
        self.assertEqual('14 格', cone['作用距离'])
        self.assertNotIn('最远施法距离', cone)
        self.assertIn(('无敌时间', '0.25 秒（5 tick）'), self.technique('liuyun_bu')['effect']['stats'])
        self.assertIn(('前置功法', '《青木长春功》圆满并完成参悟'), self.technique('yimu_shenghua_jue')['learning'])

    def test_major_realms_and_heart_details(self):
        self.assertEqual(['凡人启蒙', '炼气', '筑基', '金丹', '元婴', '化神'],
                         [name for _, name in self.directory['realms']])
        self.assertEqual('凡人启蒙', self.technique('basic_breathing')['realm'])
        sword = self.technique('zhan_yun_jian_zhang')
        self.assertEqual('元婴', sword['realm'])
        self.assertEqual([('攻击', '+44 点')], sword['effect']['base'])
        self.assertEqual([('剑系绝技命中时的伤害基数', '+30 点')], sword['effect']['extra'])
        spear = self.technique('bei_chen_guan_yue_jing')['effect']
        self.assertEqual([('攻击', '+22 点'), ('固定破防', '+32 点')], spear['base'])
        self.assertEqual([('枪系绝技命中时的伤害基数', '+30 点')], spear['extra'])
        spirit = self.technique('ming_jin_yin_ling_lu')['effect']
        self.assertEqual([('灵力上限', '+360 点'), ('自然回灵', '+7 点/秒'),
                          ('每批修炼修为', '+70 点')], spirit['base'])
        guard = self.technique('xuan_qiong_shou_jian_jing')['effect']
        self.assertEqual([('生命上限', '+90 点'), ('肉身防御', '+18 点')], guard['base'])
        self.assertEqual([('持剑受到投射物或五行法术时的肉身防御', '+20 点')], guard['extra'])

    def test_defense_attributes_shield_and_minor_realm_requirement(self):
        for id in ('jingang_huti_gong', 'jinlin_cuiti_jue', 'shijia_xuangong'):
            with self.subTest(id=id):
                entry = self.technique(id)
                self.assertEqual('炼气五层', entry['realm'])
                self.assertEqual('yuanxian:qi_refining', entry['realm_id'])
        armor = dict(self.technique('shijia_xuangong')['effect']['base'])
        self.assertEqual('+3 点', armor['护甲'])
        self.assertEqual('+1 点', armor['护甲韧性'])
        self.assertIn(('物理抗性', '+15 个百分点'), self.technique('jingang_huti_gong')['effect']['base'])
        shield = self.technique('wanjie_jinshen_jue')['effect']
        self.assertIn(('击退抗性', '+20 个百分点'), shield['base'])
        self.assertEqual({
            '护盾触发': '敌方命中使生命从高于 30% 降至 30% 或以下且存活',
            '护盾容量': '10 点',
            '护盾持续时间': '6 秒（120 tick）',
            '护盾冷却': '60 秒（1200 tick）',
        }, dict(shield['extra']))

    def test_sacred_earth_heart_uses_fate_stage_bonuses(self):
        technique = self.technique('sacred_earth_heart')
        self.assertIn(('传授方式', '天命「厚土圣胎」传授'), technique['learning'])
        stats = dict(technique['effect']['stats'])
        self.assertEqual(['炼气', '筑基', '金丹', '元婴', '化神'], list(stats))
        self.assertEqual('生命上限 +20 点，肉身防御 +4.5 点', stats['炼气'])
        self.assertEqual('生命上限 +230 点，肉身防御 +64 点', stats['化神'])

    def test_movement_displays_ground_and_air_qi_costs(self):
        for id, cost in (('liuyun_bu', 6), ('taxue_wuhen', 10)):
            with self.subTest(id=id):
                stats = dict(self.technique(id)['effect']['stats'])
                self.assertEqual('0 点', stats['地面闪避耗灵'])
                self.assertEqual(f'{cost} 点（学会凌虚步后按飞行余量闪身）', stats['空中闪避耗灵'])
                self.assertIn('地面与空中共享冷却', stats)
                self.assertNotIn('基础耗灵', stats)

    def test_realm_arts_display_current_timeline_and_damage_values(self):
        from tools.realm_arts_preview.build import catalogue

        arts = catalogue(ROOT, verbose=False)['arts']
        self.assertEqual(132, len(arts))
        for art in arts:
            with self.subTest(id=art['id']):
                row = self.technique(art['id'])
                stats = dict(row['effect']['stats'])
                self.assertEqual(f"{art['qi']} 点", stats['基础耗灵'])
                self.assertEqual(f"{art['cooldown']} 秒（{art['cooldown'] * 20} tick）", stats['冷却'])
                self.assertEqual(f"{art['damage']['targets']} 个", stats['整招最多目标'])
                self.assertEqual([step['label'] for step in art['damage']['steps']],
                                 [name for name, _ in row['effect']['phases']])
                self.assertEqual(art['gameplay'], row['effect']['note'])

        twin = self.technique('liangyi_lijian')['effect']
        self.assertIn('×1.72', dict(twin['phases'])['折返剑'])
        frost = self.technique('suishuang_ci')['effect']
        self.assertEqual('38 点', dict(frost['stats'])['基础耗灵'])
        self.assertIn('0.85 秒', dict(frost['phases'])['冰矛'])
        self.assertIn('×2.62', dict(frost['phases'])['冰矛'])
        self.assertIn('接触时触发', dict(self.technique('jieshi_huan')['effect']['phases'])['截矢回击'])
        self.assertIn('化神绝技特订', self.technique('jiuyao_zhuitian')['source'])
        self.assertIn('南疆、魔域', self.technique('huoyi_tuoshen')['source'])

    def test_other_combat_art_details_include_runtime_numbers(self):
        lock = dict(self.technique('taibai_jianjing')['effect']['stats'])
        self.assertEqual('12 个（含主目标）', lock['最多命中目标'])
        self.assertEqual('0.6 秒（12 tick）', lock['收招时间'])
        self.assertEqual('主目标系数的 45%', lock['次级目标伤害系数'])
        spell = dict(self.technique('linghuo_shu')['effect']['stats'])
        self.assertEqual('1 秒（20 tick）', spell['持续伤害间隔'])
        self.assertEqual('4 秒（80 tick）', spell['持续伤害时长'])
        self.assertEqual('每跳 ×0.18 法术伤害基数', spell['持续伤害'])
        phase = dict(self.technique('qinglian_jiange')['effect']['phases'])['第 1 段']
        self.assertIn('扇形角度 150°', phase)
        self.assertIn('命中窗口 0.15 秒（3 tick）', phase)
        wave = dict(self.technique('jianqi_jue')['effect']['stats'])
        self.assertEqual('0.25 秒（5 tick）（满蓄力 0.1 秒（2 tick））', wave['松键到出剑气'])
        legacy = dict(self.technique('zhenyue_jue')['effect']['stats'])
        self.assertEqual('1.5 秒（30 tick）', legacy['震击间隔'])
        self.assertEqual('0 点', legacy['触发后续效果时耗灵'])

    def test_frontend_builder_exports_a_separate_directory_with_versioned_assets(self):
        import hashlib
        from tools.drop_workbench.catalogue import write_frontend

        with tempfile.TemporaryDirectory() as temporary:
            output = Path(temporary)
            base = 'https://assets.ishiki333hhh.win/previews/fixture/'
            write_frontend(ROOT, output, base)
            (output / 'quests').mkdir()
            (output / 'quests/index.html').write_text('任务书')
            write_frontend(ROOT, output, base)
            page = (output / 'index.html').read_text()
            stamp = hashlib.sha256('任务书'.encode()).hexdigest()[:12]
            self.assertIn(f'id="quest-source" href="{base}quests/index.html?v={stamp}"', page)
            for name in ('app.js', 'style.css', 'techniques.js', 'techniques.css', 'fates.js', 'fates.css', 'fates.json',
                         'elemental-viewer.js', 'elemental-player.css'):
                digest = hashlib.sha256((output / name).read_bytes()).hexdigest()[:12]
                self.assertIn(f'"{base}{name}?v={digest}"', page)
            bundle = (output / 'elemental-viewer.js').read_text()
            for source in ('stage.js', 'revised.js'):
                self.assertIn((ROOT / 'tools/realm_arts_preview' / source).read_text(), bundle)
            self.assertIn('export class ElementalPlayer', bundle)
            self.assertIn('export class PreviewGallery', bundle)
            self.assertIn('href="#previews"', page)
            self.assertIn('href="#fates"', page)
            self.assertEqual(self.directory['version'], json.loads((output / 'fates.json').read_text())['version'])
            directory = json.loads((output / 'techniques.json').read_text())
            self.assertEqual(self.entries.keys(), {entry['id'] for entry in directory['techniques']})

    def test_status_links_cross_categories_and_keep_heritage_chapter_order(self):
        self.assertIn({'id': 'sword_intent', 'label': '剑意', 'role': '获得', 'description':
                       '正面格挡且实际承伤时获得剑意。普通剑招有效命中也可以积剑意。'},
                      self.technique('huifeng_jianzhen')['traits'])
        for id in ('jianqi_jue', 'chuanyun_yijian'):
            self.assertIn(('sword_intent', '消耗'), [(t['id'], t['role']) for t in self.technique(id)['traits']])
        ward_members = {entry['category'] for entry in self.entries.values()
                        if any(trait['id'] == 'ward' for trait in entry['traits'])}
        self.assertEqual({'core', 'movement'}, ward_members)
        self.assertEqual([], self.technique('tiegu_gong')['traits'])
        for id, tag, chapters in (('taibai_jianjing', '追击', 4), ('qing_di_chang_sheng_lu', '侵蚀', 6),
                                  ('wanjie_jinshen_jue', '护盾', 4)):
            progression, = self.technique(id)['progressions']
            self.assertEqual(tag, progression['tag'])
            self.assertEqual(chapters, len(progression['chapters']))
            self.assertEqual('yuanxian:' + id, progression['chapters'][-1]['id'])

    def test_status_links_cover_early_and_later_learning_requirements(self):
        for id, realm, tag, role in (
            ('cuobu_zhan', 'qi_refining', 'pursuit', '消耗'),
            ('canglong_chushui', 'qi_refining', 'spear_force', '消耗'),
            ('hengsao_qianjun', 'qi_refining', 'spear_stance', '消耗'),
            ('fushan_gong', 'qi_refining', 'spear_stance', '转化'),
            ('bengshan_jin', 'qi_refining', 'unbalance', '消耗'),
            ('zhenyue_yin', 'qi_refining', 'unbalance', '消耗'),
            ('shouchao_shu', 'qi_refining', 'water_force', '获得'),
            ('fuyan_xian', 'qi_refining', 'scorch', '施加'),
            ('qingxi_jue', 'qi_refining', 'ward', '转化'),
            ('shijia_xuangong', 'qi_refining', 'ward', '转化'),
            ('houtu_zhenjing', 'foundation_establishment', 'fist_force', '转化'),
            ('liufeng_zhan', 'foundation_establishment', 'sword_intent', '消耗'),
            ('dimai_fanzhe', 'golden_core', 'earth_force', '消耗'),
            ('jingjin_zheguang', 'nascent_soul', 'metal_force', '消耗'),
            ('fengshan_jianguan', 'spirit_transformation', 'sword_intent', '消耗'),
            ('canghai_guixu', 'spirit_transformation', 'chill', '消耗'),
        ):
            with self.subTest(technique=id):
                entry = self.technique(id)
                self.assertEqual('yuanxian:' + realm, entry['realm_id'])
                self.assertIn((tag, role), [(t['id'], t['role']) for t in entry['traits']])

    def test_heart_tracks_offer_two_attack_choices_per_realm_and_show_actual_roles(self):
        document = json.loads((ROOT / 'src/main/resources/data/yuanxian/combat/technique_traits.json').read_text())
        links = document['heart_links']
        by_route_and_realm = {}
        for track in links['attack']:
            for path in track['hearts']:
                entry = self.technique(path)
                by_route_and_realm.setdefault((track['route'], entry['realm_id']), []).append(track['use'])
                self.assertEqual('core', entry['category'])
                self.assertTrue(entry['traits'])
        self.assertEqual(40, len(by_route_and_realm))
        for uses in by_route_and_realm.values():
            self.assertCountEqual(['grant', 'strike'], uses)
        for id, tag, role in (('mofeng_pian', 'sword_intent', '获得'), ('hanfeng_zhenjie', 'pursuit', '消耗'),
                              ('hanbing_xuangong', 'sword_intent', '转化'), ('runmu_jue', 'wood_force', '转化')):
            self.assertIn((tag, role), [(t['id'], t['role']) for t in self.technique(id)['traits']])

    def test_passive_heart_traits_show_the_state_and_coefficient(self):
        for path, tag, description in (
            ('dayan_jue', 'pursuit', '持续时间延长 25%'),
            ('zhou_tian_ning_feng_lu', 'sword_intent', '伤害增量提高 25%'),
            ('wan_fa_hu_yuan_jing', 'shield', '每点吸收的伤害提高 20%'),
        ):
            with self.subTest(heart=path):
                row = next(t for t in self.technique(path)['traits'] if t['id'] == tag)
                self.assertEqual('常驻', row['role'])
                self.assertIn(description, row['description'])
        spirit = self.technique('qingling_yangyuan_gong')['traits'][0]
        self.assertIn('按实际消耗计入回灵', spirit['description'])


if __name__=='__main__':unittest.main()
