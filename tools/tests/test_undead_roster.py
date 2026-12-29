import copy
import unittest
from tools.gen_undead_roster import catalogue,validate,beast_data
class UndeadRosterTest(unittest.TestCase):
    def test_whole_region_family_matrix(self):
        c=validate(catalogue());self.assertEqual(18,len(c['variants']))
        for v in c['variants']:
            d=beast_data(v,c);self.assertEqual(len(v['moves']),len(d['moves']))
            for original,move in zip(v['moves'],d['moves']):
                self.assertLess(move['turn_lock_tick'],original['strike_ticks'][0])
                self.assertEqual([original['strike_ticks'][0],original['strike_ticks'][-1]],move['active_ticks'])
                self.assertNotIn('projectile',move)
    def test_missing_region_and_duplicate_are_rejected(self):
        for mutate in [lambda c:c['variants'].pop(),lambda c:c['variants'].append(copy.deepcopy(c['variants'][0]))]:
            c=catalogue();mutate(c)
            with self.assertRaises(AssertionError):validate(c)
    def test_damage_during_windup_and_missing_recovery_are_rejected(self):
        c=catalogue();c['variants'][0]['moves'][0]['strike_ticks']=[1]
        with self.assertRaises(AssertionError):validate(c)
        c=catalogue();m=c['variants'][0]['moves'][0];m['total_ticks']=m['strike_ticks'][-1]+1
        with self.assertRaises(AssertionError):validate(c)

    def test_torso_stays_attached_to_hips_during_attacks(self):
        from tools.beastgen.build import Built
        from tools.beastgen.anim import clips_from_json,clip_offsets,posed_matrices
        from tools.beastgen.cuboid import mat_apply
        from math import dist
        for v in catalogue()['variants']:
            b=Built(v['id']);torso=b.model.cube('torso')[1]
            clips=clips_from_json(b.anim_doc)
            for action in v['moves']:
                length,loop,channels=clips[action['animation']]
                for tick in [action['turn_lock_tick'],*action['strike_ticks'],action['total_ticks']-1]:
                    m=posed_matrices(b.model,clip_offsets(channels,length,loop,tick/20))
                    waist=mat_apply(m['body'],(0,torso.origin[1]+torso.size[1],0))
                    hips=[mat_apply(m[n],(0,0,0)) for n in ['leg_left','leg_right']]
                    center=tuple((a+c)/2 for a,c in zip(*hips))
                    self.assertLess(dist(waist,center),.001,(v['id'],action['animation'],tick))

    def test_bow_stays_vertical_at_every_release(self):
        from tools.beastgen.build import Built
        from tools.beastgen.anim import clips_from_json,clip_offsets,posed_matrices
        from tools.beastgen.cuboid import mat_apply_dir
        for v in catalogue()['variants']:
            if v['family']!='archer':continue
            b=Built(v['id']);length,loop,channels=clips_from_json(b.anim_doc)['shot']
            for tick in v['moves'][0]['strike_ticks']:
                m=posed_matrices(b.model,clip_offsets(channels,length,loop,tick/20))
                self.assertGreater(mat_apply_dir(m['bow'],(0,1,0))[1],.99,(v['id'],tick))

    def test_grip_string_and_arrow_share_the_server_release_line(self):
        from math import dist
        from tools.beastgen import anim
        from tools.beastgen.cuboid import mat_apply, mat_apply_dir
        from tools.beastgen.undead import build_model, clips
        data = catalogue()
        limits = data["runtime"]
        for v in data["variants"]:
            if v["family"] != "archer":
                continue
            model = build_model(v["id"])
            units = 16/model.scale
            muzzle = (limits["muzzle_side"] * units,
                      24 - (v["physical"]["eye_height"] - limits["muzzle_drop"]) * units,
                      -limits["muzzle_forward"] * units)
            exported = anim.clips_json(model.id, clips(model, None))
            length, loop, channels = anim.clips_from_json(exported)["shot"]
            ticks = v["moves"][0]["strike_ticks"]
            pre_release = {10*t-1 for t in ticks}
            for tenth in range(10 * (ticks[-1]+3)):
                tick = tenth/10
                sample = (v["id"], tick)
                m = anim.posed_matrices(model, anim.clip_offsets(channels, length, loop, tick/20))
                grip = mat_apply(m["bow"], (0, 0, 0))
                self.assertLess(dist(grip, mat_apply(m["hand_left"], (0, 0, 0))), .001, sample)
                ends = [mat_apply(m[key], (0, -model.bone(key).pivot[1], 0))
                        for key in ("upper_string", "lower_string")]
                self.assertLess(dist(*ends), .15, sample)
                arrow = mat_apply_dir(m["nocked_arrow"], (1, 0, 0))
                scale = dist((0, 0, 0), arrow)
                hand = mat_apply(m["hand_right"], (0, 0, 0))
                if scale > 31.99:
                    self.assertLess(dist(hand, ends[0]), .1, sample)
                if tick in ticks:
                    self.assertAlmostEqual(1, scale, places=4)
                if tenth in pre_release:
                    self.assertLess(dist(hand, ends[0]), .02, sample)
                    self.assertLess(dist(grip[:2], muzzle[:2]), .01, sample)
                    self.assertLess(dist(hand[:2], muzzle[:2]), .01, sample)
                    self.assertLess(grip[2], muzzle[2], sample)
                    self.assertGreater(hand[2], muzzle[2], sample)
                    self.assertLess(arrow[2], -30, sample)

    def test_stationary_melee_can_reach_a_vanilla_player_at_its_start_limit(self):
        # Vanilla 1.21.1 player width is 0.6 blocks. Start range must fit the actual hit box.
        for v in catalogue()['variants']:
            for m in v['moves']:
                if m['mode'] in ('melee','cone') and m['lunge']['forward_max']==0 and not m.get('dash') and m.get('when')!='airborne':
                    self.assertLessEqual(m['use_range'][1],m['hit']['forward'][1]+.3,(v['id'],m['animation']))
        for v in catalogue()['variants']:
            if v['family']=='archer':self.assertLessEqual(v['moves'][0]['use_range'][0],v['moves'][1]['use_range'][1])
