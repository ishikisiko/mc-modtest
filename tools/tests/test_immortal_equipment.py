"""独立验证器故障注入；真实资源检查由validate_immortal_equipment执行。"""
from __future__ import annotations

import copy
import json
import tempfile
from pathlib import Path
import unittest
import zipfile

from tools import validate_immortal_equipment as check


TEXTURE = 'yuanxian:textures/immortal_equipment/test_set.png'
LIGHT = 'yuanxian:textures/immortal_equipment/test_set_light.png'
TEXTURES = {TEXTURE: [bytes([255] * 16)] * 8 + [bytes(16)] * 8, LIGHT: [bytes([255] * 16)] * 16}


def quad(top=0.0):
    """4×4 像素、朝前（-Z）的一面。"""
    return [0, 0, -1, 0, 0, 0, 0, top, 0, 4, 0, 0, top + .25, 4, 4, 0, .25, top + .25, 4, 0, 0, .25, top]


def fixture():
    def surface(slot, bone, profile='both', **extra):
        return {'slot': slot, 'bone': bone, 'profile': profile, 'material': 'cloth', 'moves': [], 'quads': [quad()], **extra}
    return {'version': 2, 'set_id': 'test_set', 'level': 1, 'texture': TEXTURE, 'light_texture': LIGHT, 'sprites': 4,
            'moves': [{'kind': 'sway', 'axis': 'x', 'pivot': [0, 0, 0], 'angle': 5, 'lift': [0, 0, 0], 'period': 2, 'offset': 0, 'walk': 0}],
            'lights': [{'period': 2, 'offset': 0, 'min': .1, 'max': .8, 'power': 1}],
            'emits': [{'slot': 'chest', 'bone': 'body', 'sprite': 1, 'count': 2, 'life': 1, 'every': 2}],
            'surfaces': [surface('head', 'head'), surface('head', 'head', light=0), surface('chest', 'body', moves=[0]),
                         surface('chest', 'right_arm', 'standard'), surface('chest', 'right_arm', 'slim'),
                         surface('legs', 'skirt_front'), surface('feet', 'left_leg')]}


class ImmortalMeshValidationTest(unittest.TestCase):
    def test_gui_icons_require_their_own_texture_and_preserve_other_contexts(self):
        from tools.equipment.geometry import encode_png
        with tempfile.TemporaryDirectory() as temporary:
            root=Path(temporary);identity='test_helmet'
            model_path=check.resource(root,f'yuanxian:models/item/{identity}.json')
            texture_path=check.resource(root,f'yuanxian:textures/item/{identity}.png')
            model_path.parent.mkdir(parents=True);texture_path.parent.mkdir(parents=True)
            model={'loader':'neoforge:separate_transforms','gui_light':'front',
                   'base':{'loader':'neoforge:obj'},'perspectives':{'gui':{
                       'parent':'minecraft:item/generated','gui_light':'front',
                       'textures':{'layer0':f'yuanxian:item/{identity}'}}}}
            pixels=[[(0,0,0,0)]*16 for _ in range(16)];pixels[8][8]=(20,40,60,255)
            texture_path.write_bytes(encode_png(pixels))
            model_path.write_text(json.dumps(model));check.validate_gui_icon(root,identity)
            bad=copy.deepcopy(model);bad['perspectives']['gui']['textures']['layer0']='yuanxian:item/other'
            model_path.write_text(json.dumps(bad))
            with self.assertRaisesRegex(ValueError,'引用与物品身份不符'):check.validate_gui_icon(root,identity)
            bad=copy.deepcopy(model);bad['perspectives']['ground']=copy.deepcopy(bad['perspectives']['gui'])
            model_path.write_text(json.dumps(bad))
            with self.assertRaisesRegex(ValueError,'覆盖了其他物品视角'):check.validate_gui_icon(root,identity)

    def test_gui_icons_reject_wrong_size_empty_or_soft_alpha_pixels(self):
        from tools.equipment.geometry import encode_png
        with tempfile.TemporaryDirectory() as temporary:
            root=Path(temporary);identity='test_helmet'
            model_path=check.resource(root,f'yuanxian:models/item/{identity}.json')
            texture_path=check.resource(root,f'yuanxian:textures/item/{identity}.png')
            model_path.parent.mkdir(parents=True);texture_path.parent.mkdir(parents=True)
            model_path.write_text(json.dumps({'loader':'neoforge:separate_transforms','gui_light':'front',
                'base':{'loader':'neoforge:obj'},'perspectives':{'gui':{'parent':'minecraft:item/generated',
                    'gui_light':'front','textures':{'layer0':f'yuanxian:item/{identity}'}}}}))
            for size,alpha,message in [(32,255,'尺寸/格式'),(16,0,'实体像素'),(16,128,'实体像素')]:
                with self.subTest(size=size,alpha=alpha):
                    pixels=[[(0,0,0,0)]*size for _ in range(size)];pixels[8][8]=(20,40,60,alpha)
                    texture_path.write_bytes(encode_png(pixels))
                    with self.assertRaisesRegex(ValueError,message):check.validate_gui_icon(root,identity)

    def test_minimal_mesh_is_accepted_and_counts_solid_quads(self):
        self.assertEqual(check.validate_mesh(fixture(), 'test_set', 1, TEXTURES), {'head': 1, 'chest': 2, 'legs': 1, 'feet': 1})

    def rejected(self, mutate, message):
        data = fixture();mutate(data)
        with self.assertRaisesRegex(ValueError, message):
            check.validate_mesh(data, 'test_set', 1, TEXTURES)

    def test_identity_and_missing_slot_or_profile_fail(self):
        self.rejected(lambda d: d.update(set_id='other'), '身份')
        self.rejected(lambda d: d.update(texture=LIGHT), '贴图引用')
        self.rejected(lambda d: d['surfaces'].pop(), '不完整')
        self.rejected(lambda d: d['surfaces'][0].update(light=0), '不完整')

    def test_bad_quads_fail(self):
        def put(index, value): return lambda d: d['surfaces'][0]['quads'][0].__setitem__(index, value)
        for index, value, message in ((3, float('nan'), '有限'), (4, True, '有限'), (2, 0, '单位化'), (6, 1.01, 'UV'),
                                      (2, 1, '朝向'), (20, 3, '共面')):
            with self.subTest(index=index, value=value):
                self.rejected(put(index, value), message)
        self.rejected(lambda d: d['surfaces'][0].update(quads=[[0, 0, -1] + [0, 0, 0, 0, 0] * 4]), '退化')
        self.rejected(lambda d: d['surfaces'][0].update(quads=[quad(.5)]), '透明')
        self.rejected(lambda d: d['surfaces'][0].update(quads=[]), '空部件')

    def test_wrong_bone_material_and_unknown_references_fail(self):
        self.rejected(lambda d: d['surfaces'][0].update(bone='body'), '骨骼')
        self.rejected(lambda d: d['surfaces'][0].update(material='missing'), '材质')
        self.rejected(lambda d: d['surfaces'][2].update(moves=[1]), '未知动作')
        self.rejected(lambda d: d['surfaces'][1].update(light=1), '未知明灭')
        self.rejected(lambda d: d.pop('light_texture'), '缺少贴图')
        self.rejected(lambda d: d['emits'][0].update(sprite=4), '飘散物')

    def test_slim_only_changes_arm_geometry(self):
        self.rejected(lambda d: d['surfaces'][2].update(profile='slim'), '非手臂')

    def test_resource_reference_cannot_escape_namespace(self):
        for identity in ('other:models/test.json', 'yuanxian:../private', 'yuanxian:/../private', 'bad', 'yuanxian:C:\\private'):
            with self.subTest(identity=identity), self.assertRaisesRegex(ValueError, '非法资源'):
                check.resource(check.ROOT, identity)

    def test_authored_source_is_fifteen_sets_and_exactly_seventy_five_ids(self):
        specs = check.source_designs(check.ROOT)
        self.assertEqual(len(specs), 15)
        self.assertEqual({level: sum(s['level'] == level for s in specs.values()) for level in range(1, 6)}, dict.fromkeys(range(1, 6), 3))
        ids = {f'{identity}_{suffix}' for identity in specs for suffix in (*check.SLOTS.values(), 'ingot')}
        self.assertEqual(len(ids), 75)

    def test_offline_native_plan_cannot_claim_completion(self):
        from tools.immortal_equipment_evidence import plan
        report = plan(['qi_moqing'])
        self.assertEqual(report['completed'], [])
        self.assertEqual(report['selected'], report['unrun'])
        self.assertEqual(report['runtime'], 'not_verified')
        self.assertIn('two_observers', report['unrun'])

    def test_hand_readback_uses_selected_hotbar_and_signed_offhand_slot(self):
        from tools.immortal_equipment_evidence import hand_snapshot
        rows={4:{'id':'yuanxian:qingfeng_sword'},-106:{'id':'minecraft:torch'},40:{'id':'wrong_slot'}}
        self.assertEqual({'main':'yuanxian:qingfeng_sword','off':'minecraft:torch'},hand_snapshot(rows,4))
        self.assertEqual({'main':None,'off':None},hand_snapshot({},0))
        with self.assertRaises(RuntimeError):hand_snapshot(rows,9)

    def test_swap_requires_mapped_key_and_confirmed_server_readback(self):
        from tools.immortal_equipment_evidence import mapped_swap_hands
        class Driver:
            def __init__(self,accept):self.state={'main':'yuanxian:qingfeng_sword','off':None};self.accept=accept;self.keys=[];self.checks=[]
            def hands(self):return self.state.copy()
            def key(self,key):
                self.keys.append(key)
                if self.accept:self.state={'main':self.state['off'],'off':self.state['main']}
            def poll(self,getter,accept,**kwargs):
                value=getter()
                if not accept(value):raise TimeoutError('unchanged hands')
                return value
            def check(self,name,passed,detail):self.checks.append(passed)
        good=Driver(True);mapped_swap_hands(good,'first');mapped_swap_hands(good,'return')
        self.assertEqual(['f','f'],good.keys);self.assertEqual([True,True],good.checks)
        self.assertEqual({'main':'yuanxian:qingfeng_sword','off':None},good.hands())
        bad=Driver(False)
        with self.assertRaises(TimeoutError):mapped_swap_hands(bad,'missing input')
        self.assertEqual([],bad.checks)

    def test_native_launch_classes_must_match_recorded_jar(self):
        from tools.immortal_equipment_evidence import verify_launch_artifacts
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary);(root / 'build/libs').mkdir(parents=True)
            name = 'com/example/yuanxian/Example.class'
            actual = root / 'build/classes/java/main' / name
            actual.parent.mkdir(parents=True);actual.write_bytes(b'fixed-class')
            with zipfile.ZipFile(root / 'build/libs/example.jar', 'w') as jar:
                jar.writestr(name, b'fixed-class')
            self.assertEqual(verify_launch_artifacts(root), 1)
            actual.write_bytes(b'changed-class')
            with self.assertRaisesRegex(RuntimeError, '不一致'):
                verify_launch_artifacts(root)


if __name__ == '__main__':
    unittest.main()
