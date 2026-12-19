import json
from pathlib import Path
from shutil import copyfile
import tempfile
import unittest

from gen_road_ports import ROOT, OUTPUT, generate, assets
from tools.yxbuild.merge import road_layout


class RoadPortsTest(unittest.TestCase):
    def test_hub_models_match_collision_and_all_eight_sign_directions(self):
        generated = assets()
        stem = ROOT / 'src/main/resources'
        data = json.loads(generated[stem / 'data/yuanxian/roads/fittings.json'])
        def model(ref):
            return json.loads(generated[stem / ('assets/' + ref.replace(':', '/models/', 1) + '.json')])

        sign = json.loads(generated[stem / 'assets/yuanxian/blockstates/road_signpost.json'])['multipart']
        self.assertEqual(3, sum('arms' not in item['when'] for item in sign))
        for part in (1, 2):
            for mask in range(16):
                directions = []
                for item in sign:
                    when = item['when']
                    if when['part'] != str(part) or 'arms' not in when or str(mask) not in when['arms'].split('|'):
                        continue
                    applied = item['apply']
                    angles = {e.get('rotation', {}).get('angle', 0) for e in model(applied['model'])['elements']}
                    self.assertEqual(1, len(angles))
                    directions.append((applied['y'] - angles.pop()) % 360)
                self.assertCountEqual(directions, [(part-1)*90 + (bit//2)*180 + (bit%2)*45
                                                   for bit in range(4) if mask & (1 << bit)])
        carvings = json.loads(generated[stem / 'assets/yuanxian/blockstates/road_hub_stone.json'])['variants']
        for key, descriptor in carvings.items():
            boxes = []
            for e in model(descriptor['model'])['elements']:
                x, y, z = e['from']
                a, b, c = e['to']
                boxes.append([16-c, y, x, 16-z, b, a] if descriptor['y'] else [x, y, z, a, b, c])
            self.assertEqual(data['shapes'][key.split('=')[1]], boxes)
        loot = json.loads(generated[stem / 'data/yuanxian/loot_table/blocks/road_signpost.json'])
        self.assertIn({'condition': 'minecraft:block_state_property', 'block': 'yuanxian:road_signpost',
                       'properties': {'part': '0'}}, loot['pools'][0]['conditions'])

    def test_item_validator_recognizes_registered_road_blocks(self):
        from validate_mod_items import road_items
        profiles = json.loads((ROOT/'blueprints/province_capitals/blueprint_plan/road_surfaces.json').read_text())['profiles']
        surfaces = {p[key] for p in profiles.values() for key in ('main','shoulder','lane','civic')}
        style = json.loads((ROOT/'config/roads/prototype.json').read_text())['style']
        shapes = set()
        for family in ('slabs','stairs'):
            self.assertEqual(surfaces,{s['full'] for s in style[family]})
            for spec in style[family]:
                self.assertEqual('yuanxian:block/lord_manors/'+spec['full'].split(':')[1],spec['texture'])
                shapes.add(spec['id'])
        self.assertEqual(road_items(),shapes|{'road_stone_guardrail','road_diagonal_paving'})

    def test_diagonal_uses_baked_triangles_and_existing_stone_ingredients(self):
        generated = assets()
        stem = ROOT/'src/main/resources'
        config = json.loads((ROOT/'config/roads/prototype.json').read_text())
        spec = config['style']['diagonal']
        ident = spec['id']
        model = json.loads(generated[stem/f'assets/yuanxian/models/block/{ident}.json'])
        self.assertNotIn('elements', model)
        self.assertIn(model['textures']['particle'], [s['texture'] for s in config['style']['slabs']])
        recipe = json.loads(generated[stem/f'data/yuanxian/recipe/{ident}.json'])
        self.assertEqual([config['surface'],config['style']['edge_surface']], [s['item'] for s in recipe['ingredients']])
        self.assertEqual({'id':'yuanxian:'+ident,'count':spec['recipe_count']}, recipe['result'])
        loot = json.loads(generated[stem/f'data/yuanxian/loot_table/blocks/{ident}.json'])
        self.assertEqual(recipe['result']['id'], loot['pools'][0]['entries'][0]['name'])
        tag = json.loads(generated[stem/'data/minecraft/tags/block/mineable/pickaxe.json'])
        self.assertEqual(1, tag['values'].count(recipe['result']['id']))

    def test_guardrail_models_cover_half_support_and_full_step_couplers(self):
        generated=assets();stem=ROOT/'src/main/resources';ident='road_stone_guardrail'
        state=json.loads(generated[stem/f'assets/yuanxian/blockstates/{ident}.json'])
        self.assertEqual(len(state['variants']),512)
        for mask in range(256):
            for lowered in [False,True]:
                variant=state['variants'][f'lowered={str(lowered).lower()},mask={mask}']['model']
                model=json.loads(generated[stem/('assets/'+variant.replace(':','/models/',1)+'.json')])
                self.assertEqual(min(e['from'][1] for e in model['elements']),-8 if lowered else 0)
                self.assertTrue(all(0<=e['from'][0]<e['to'][0]<=16 and 0<=e['from'][2]<e['to'][2]<=16 for e in model['elements']))
        model=json.loads(generated[stem/f'assets/yuanxian/models/block/{ident}_17.json'])
        self.assertEqual(max(e['to'][1] for e in model['elements']),24)
        loot=json.loads(generated[stem/f'data/yuanxian/loot_table/blocks/{ident}.json'])
        self.assertEqual(loot['pools'][0]['entries'][0]['name'],'yuanxian:'+ident)

    def test_guardrail_authored_rules_are_embedded_in_runtime_configuration(self):
        self.assertEqual(json.loads(generate())['guardrail'],json.loads((ROOT/'config/roads/guardrail.json').read_text()))

    def test_shifted_guardrail_models_keep_uv_inside_the_stone_texture(self):
        for path,text in assets().items():
            if 'models/block/road_stone_guardrail_' not in path.as_posix():continue
            model=json.loads(text)
            for element in model['elements']:
                for face,properties in element['faces'].items():
                    # 原版侧面默认 UV 使用 16-Y，半砖下移后的石柱会超出纹理至 V=24。
                    uv=properties.get('uv')
                    if uv is None:
                        a,b=element['from'],element['to']
                        uv=[a[0],a[2],b[0],b[2]] if face in ['up','down'] else [0,16-b[1],1,16-a[1]]
                    self.assertTrue(all(0<=v<=16 for v in uv),(path.name,face,uv))

    def test_slab_resources_reuse_approved_textures_and_double_drops_two(self):
        generated=assets()
        config=json.loads((ROOT/'config/roads/prototype.json').read_text())
        for spec in config['style']['slabs']:
            stem=ROOT/'src/main/resources'
            model=json.loads(generated[stem/f"assets/yuanxian/models/block/{spec['id']}.json"])
            self.assertEqual(set(model['textures'].values()),{spec['texture']})
            state=json.loads(generated[stem/f"assets/yuanxian/blockstates/{spec['id']}.json"])
            self.assertEqual(set(state['variants']),{'type=bottom','type=top','type=double'})
            loot=json.loads(generated[stem/f"data/yuanxian/loot_table/blocks/{spec['id']}.json"])
            count=loot['pools'][0]['entries'][0]['functions'][0]
            self.assertEqual(count['count'],2)
            self.assertEqual(count['conditions'][0]['properties'],{'type':'double'})

    def test_generated_slab_files_and_names_are_current(self):
        for path,value in assets().items():self.assertEqual(path.read_text(),value,str(path))

    def test_generated_output_is_current_and_uses_public_doorway(self):
        current = generate()
        # 打包时必须逐字节核对实际生成的端口，工作区副本只允许变化施工来源。
        built = ROOT / 'build/generated/roads/resources' / OUTPUT.relative_to(ROOT / 'src/main/resources')
        self.assertEqual((built if built.is_file() else OUTPUT).read_text(), current)
        generated = json.loads(current)
        self.assertEqual(road_layout(json.loads(OUTPUT.read_text())), road_layout(generated))
        ports = {p['region']: p for p in generated['ports']}
        capitals = ROOT / 'build/generated/province_capitals_v11/resources/data/yuanxian/capitals/v4'
        for port in ports.values():
            city = json.loads((capitals / port['city'] / 'city.json').read_text())
            self.assertEqual(city['size'], port['dimensions'])
            if 'renovation_inputs' in city:
                main = next(p for p in city['blueprint']['public_passages'] if p['owner']=='gate')
                self.assertEqual((port['passage'], port['facing'], port['bounds']),
                                 (main['id'], main['facing'], main['bounds']))
            x0, z0, x1, z1 = port['bounds']
            if port['facing'] in ('south','north'):
                south = port['facing'] == 'south'
                self.assertEqual(((x0 + x1) // 2, z0 if south else z1-1), (port['x'], port['z']))
                edge = city['size'][2]-1 if south else 0
                row = {x for x, z, _ in port['gate_cells'] if z == edge}
                radius = port['port_width'] // 2
                self.assertTrue(set(range(port['x'] - radius, port['x'] + radius + 1)) <= row)
        self.assertEqual(ports['nanjiang']['port_width'], 3)
        self.assertEqual(ports['ximo']['port_width'], 5)

    def test_narrow_gate_cannot_be_widened_implicitly(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            config = json.loads((ROOT/'config/roads/prototype.json').read_text())
            config['ports'] = config['ports'][:1]
            config['ports'][0]['port_width'] = 5
            target = root/'config/roads/prototype.json'
            target.parent.mkdir(parents=True)
            target.write_text(json.dumps(config))
            binding = config['ports'][0]
            layout = root / binding['layout']
            layout.parent.mkdir(parents=True)
            copyfile(ROOT / binding['layout'], layout)
            resources = Path('build/generated/province_capitals_v11/resources')
            city_path = resources / f"data/yuanxian/capitals/v4/capital_{binding['region']}/city.json"
            city = json.loads((ROOT / city_path).read_text())
            passage = next(p for p in city['blueprint']['public_passages'] if p['id'] == binding['passage'])
            passage['bounds'][2] = passage['bounds'][0] + 3
            target = root / city_path
            target.parent.mkdir(parents=True)
            target.write_text(json.dumps(city))
            terrain = resources / ('data/' + city['terrain']['resource'].replace(':', '/', 1))
            (root / terrain).parent.mkdir(parents=True, exist_ok=True)
            copyfile(ROOT / terrain, root / terrain)
            with self.assertRaisesRegex(ValueError, '完整路幅'):
                generate(root)


if __name__ == '__main__':
    unittest.main()
