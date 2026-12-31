"""Focused giant tiger art invariants: geometry, native UV, server clock and planted paws."""
from __future__ import annotations

import json
import unittest

import numpy as np

from tools.beastgen import anim, build, cuboid, quadruped, wild_forms
from tools.beastgen.defs import thunder_tiger
from tools.gen_qingfeng_sword_model import decode_png_rgba


class ThunderTigerArtTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.built = build.Built('thunder_tiger')
        cls.model = cls.built.model
        cls.clips = {c.name: c for c in cls.built.clips}
        cls.boss = json.loads((build.RESOURCES / 'data/yuanxian/beast/thunder_tiger_boss.json').read_text())

    def test_owned_native_source_and_runtime_pixel_parity(self):
        p = thunder_tiger.ART / 'source_texture.png'
        source = decode_png_rgba(p.read_bytes())
        target = decode_png_rgba(self.built.outputs()[build.paths('thunder_tiger')['texture']])
        self.assertEqual(source, target)
        self.assertEqual((wild_forms.ATLAS_SIZE, wild_forms.ATLAS_SIZE), source[:2])
        self.assertEqual([], self.model.problems())
        self.assertEqual(2.0, self.model.scale)
        self.assertEqual(39, len(self.model.cubes()))

    def test_six_block_feline_body_and_three_block_shoulders(self):
        mats = self.model.rest_matrices()
        for level in ('parts', 'far_parts'):
            parts = self.built.surface[level]
            self.assertEqual({'horn_tip', 'horn_base'}, {p['bone'] for p in parts if p['bone'].startswith('horn')})
            points = []
            for part in parts:
                if part['bone'].startswith(('tail', 'horn', 'ear')):
                    continue
                vertices = np.asarray(part['quads']).reshape(-1, 5)
                points.extend(cuboid.mat_apply(mats[part['bone']], v[:3]) for v in vertices)
            length = np.ptp(np.asarray(points)[:, 2]) * self.model.scale / 16
            self.assertGreater(length, 5.8)
            self.assertLess(length, 6.4)
        _, chest = self.model.cube('barrel')
        self.assertEqual((22.0, 16.0, 20.0), chest.size)
        _, skull = self.model.cube('skull')
        _, muzzle = self.model.cube('muzzle')
        self.assertGreater(skull.size[0], skull.size[2])
        self.assertLess(muzzle.size[2], muzzle.size[0]/2)
        self.assertEqual('horn', self.model.bone('horn_tip').parent)
        self.assertEqual('horn', self.model.bone('horn_base').parent)

    def test_uv_truth_faces_alpha_and_no_warm_coat(self):
        from PIL import Image

        texture = self.built.texture
        truth = json.loads((thunder_tiger.ART / 'uv_truth.json').read_text())
        faces = json.loads((thunder_tiger.ART / 'texture_faces.json').read_text())
        self.assertEqual(truth['canvas'], self.built.model_doc['texture'])
        parts = {part['id']: part['bone'] for part in truth['parts']}
        with Image.open(thunder_tiger.ART / 'uv_islands_mask.png') as mask:
            np.testing.assert_array_equal(np.asarray(mask), texture[:, :, 3])
        used = np.zeros(texture.shape[:2], dtype=bool)
        for region, face in zip(self.built.surface_regions, faces['faces'], strict=True):
            self.assertEqual((region.bone, region.material), (parts[face['part']], face['semantic_region']))
            self.assertEqual([region.x, region.y, region.width, region.height], face['rect'])
            self.assertFalse(used[region.area].any(), region)
            used[region.area] = True
            tile = texture[region.area].astype(int)
            self.assertEqual((region.height, region.width, 4), tile.shape)
            if region.material != 'tongue':
                self.assertLessEqual((tile[:, :, 0] - tile[:, :, 1]).max(), 30, region.material)
        np.testing.assert_array_equal(used * 255, texture[:, :, 3])
        self.assertFalse(texture[~used].any())

    def test_all_attack_clips_follow_actual_server_ticks(self):
        self.assertEqual({'idle','walk','run','claw','pounce','thunder_stomp','roar','stagger','hurt','horn_exposed','horn_break','phase_change','death','tactic_bound'},set(self.clips))
        self.assertEqual('tiger_bound', next(m['maneuver']['kind'] for m in self.built.server['moves'] if m['animation']=='pounce'))
        self.assertEqual(1, self.clips['tactic_bound'].length)
        self.assertFalse(self.clips['tactic_bound'].loop)
        names={b.name for b in self.model.bones}
        for move in self.built.server['moves']:
            clip=self.clips[move['animation']]
            self.assertFalse(clip.loop)
            self.assertAlmostEqual(move['total_ticks']/20,clip.length)
        for clip in self.clips.values():
            for bone,target,frames in clip.channels():
                self.assertIn(bone,names)
                self.assertEqual(len(frames),len({f[0] for f in frames}))
                self.assertTrue(all(0<=f[0]<=clip.length for f in frames))
        for name in ('horn_break','phase_change','death'):
            self.assertAlmostEqual(self.boss['presentation'][name+'_ticks']/20,self.clips[name].length)

    def test_gait_reachable_and_paws_do_not_sink(self):
        pounce=next(m for m in self.built.server['moves'] if m['animation']=='pounce')
        flight=quadruped.move_flight(pounce)
        paws = {}
        for level in ('parts', 'far_parts'):
            for part in self.built.surface[level]:
                if part['bone'].endswith('_paw'):
                    paws[level, part['bone']] = np.asarray(part['quads']).reshape(-1, 5)[:, :3]
        self.assertEqual(8, len(paws))
        for name,clip in self.clips.items():
            if name in ('walk','run'):
                self.assertLess(clip.notes['ik_residual'],0.001,name)
            for i in range(61):
                t=clip.length*i/60
                mats=anim.posed_matrices(self.model,anim.clip_offsets(clip.channels(),clip.length,clip.loop,t))
                lift=flight.at(t*20)[1] if name=='pounce' else 0
                if name == 'tactic_bound':
                    # BeastRoutes.leap：战术动作以归一化进度采样，位移来自服务端的 CombatRoute.arc。
                    fraction = t / clip.length
                    lift = 4 * pounce['maneuver']['height'] * fraction * (1 - fraction)
                for (level, bone), vertices in paws.items():
                    matrix = np.asarray(mats[bone])
                    bottom = (vertices @ matrix[1, :3]).max() + matrix[1, 3]
                    height = (24 - bottom) * self.model.scale / 16 + lift
                    self.assertGreater(height, -0.01, (level, name, t, bone, height))
                for bone,cube in self.model.cubes():
                    if not cube.name.endswith('_paw_cube'):
                        continue
                    bottom=max(cuboid.mat_apply(mats[bone.name],tuple(cube.origin[k]+cube.size[k]*((j>>k)&1) for k in range(3)))[1] for j in range(8))
                    height=(24-bottom)/8+lift
                    # Small cuboid toe rotation between samples stays below one native half texel.
                    self.assertGreater(height,-0.055,(name,t,bone.name,height))

    def test_exposed_head_lowering_matches_real_hit_part(self):
        clip=self.clips['horn_exposed']
        frame=next(frames for bone,target,frames in clip.channels() if bone=='head' and target=='position')
        delta=-frame[0][1][1]*self.model.scale/16
        self.assertAlmostEqual(self.boss['horn']['head_center_y']-self.boss['horn']['exposed_head_center_y'],delta)

    def test_limited_phase_two_emission(self):
        lit = self.built.variants['phase2'][:, :, 3] != 0
        self.assertGreater(lit.sum(), 0)
        self.assertLess(lit.sum(), np.count_nonzero(self.built.texture[:, :, 3]) * 0.03)
        self.assertFalse(lit[self.built.texture[:, :, 3] == 0].any())
        self.assertEqual({'barrel', 'haunch'}, {r.material for r in self.built.surface_regions if lit[r.area].any()})

    def test_intersecting_joint_surfaces_are_not_coplanar(self):
        # Wider cuffs overlap the shin, avoiding identical X planes during pitch animation.
        for side in ('right','left'):
            shin=self.model.cube('front_'+side+'_shin')[1]
            wrist=self.model.cube('front_'+side+'_wrist')[1]
            self.assertGreater(wrist.size[0],shin.size[0])
        mats=self.model.rest_matrices()
        jaw_bone,jaw=self.model.cube('jaw_cube')
        muzzle_bone,muzzle=self.model.cube('muzzle')
        jaw_z=cuboid.mat_apply(mats[jaw_bone.name],jaw.origin)[2]
        muzzle_z=cuboid.mat_apply(mats[muzzle_bone.name],muzzle.origin)[2]
        self.assertGreater(jaw_z,muzzle_z+0.1)

    def test_shared_pipeline_preserves_wolf(self):
        wolf=build.Built('demon_wolf')
        paths = build.paths('demon_wolf')
        surface = paths['model'].with_name('demon_wolf_surface.json')
        outputs = wolf.outputs()
        self.assertEqual({*paths.values(), surface}, set(outputs))
        for path,data in outputs.items():
            self.assertTrue(build.same_file(path,data),str(path))


if __name__=='__main__':
    unittest.main()
