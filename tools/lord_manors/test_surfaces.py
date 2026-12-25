import unittest
from collections import defaultdict

from tools.lord_manors.check_models import audit_model,model_layers
from tools.lord_manors.generate import model
from tools.lord_manors.surfaces import FACES,cropped_uv
from tools.qianji.components import add_box


DEFS={role:{'id':'manor_test_'+role,'role':role,'opaque':role!='window'}
      for role in ('wall','wood','plaque_0','window')}


class SurfaceTest(unittest.TestCase):
    def build(self,profile):
        result=model(profile,DEFS,'test')
        check=audit_model(result,profile,{'wall','wood','plaque_0'},
                          {role:'minecraft:translucent' if role=='window' else 'minecraft:solid' for role in DEFS})
        self.assertEqual(0,check['overlap_units'])
        self.assertEqual(0,check['opaque_coverage_errors'])
        self.assertEqual(0,check['render_layer_errors'])
        self.assertEqual(0,check['translucent_cullface_errors'])
        return result

    def test_simple_cube_keeps_six_original_faces(self):
        result=self.build([(0,0,0,16,16,16,'wall')])
        self.assertEqual(1,len(result['elements']))
        self.assertEqual(6,len(result['elements'][0]['faces']))
        self.assertEqual([0,0,16,16],result['elements'][0]['faces']['up']['uv'])

    def test_real_wall_and_local_wood_strip_have_one_surface_per_pixel(self):
        result=self.build([(0,0,0,1,16,16,'wood'),(0,0,0,16,16,16,'wall')])
        areas={role:0 for role in ('#wall','#wood')}
        for e in result['elements']:
            if 'up' in e['faces']:
                areas[e['faces']['up']['texture']]+=(e['to'][0]-e['from'][0])*(e['to'][2]-e['from'][2])
        self.assertEqual({'#wall':240,'#wood':16},areas)

    def test_different_material_enclosed_box_has_no_rendered_faces(self):
        result=self.build([(0,0,0,16,16,16,'wall'),(4,4,4,12,12,12,'wood')])
        self.assertEqual({'#wall'},{f['texture'] for e in result['elements'] for f in e['faces'].values()})

    def test_touching_boxes_drop_the_shared_internal_plane(self):
        result=self.build([(0,0,0,8,16,16,'wall'),(8,0,0,16,16,16,'wood')])
        for e in result['elements']:
            self.assertFalse('east' in e['faces'] and e['to'][0]==8)
            self.assertFalse('west' in e['faces'] and e['from'][0]==8)

    def test_offset_floor_and_beam_keep_the_exact_opaque_union(self):
        self.build([(0,0,0,16,8,16,'wall'),(4,6,2,12,16,14,'wood')])

    def test_glass_keeps_opaque_surfaces_visible_inside_it(self):
        result=self.build([(0,0,0,16,16,16,'window'),(4,4,4,12,12,12,'wood')])
        self.assertEqual(6,sum(len(e['faces']) for _,e in model_layers(result) if any(f['texture']=='#wood' for f in e['faces'].values())))
        self.build([(0,0,0,16,16,16,'window'),(0,0,0,16,16,16,'wall')])

    def test_wood_and_window_are_submitted_to_separate_native_render_layers(self):
        result=self.build([(0,0,0,16,16,16,'window'),(4,4,4,12,12,12,'wood')])
        self.assertEqual('neoforge:composite',result['loader'])
        self.assertEqual(['solid','translucent'],result['item_render_order'])
        self.assertEqual({'#wood'},{f['texture'] for e in result['children']['solid']['elements'] for f in e['faces'].values()})
        self.assertEqual({'#window'},{f['texture'] for e in result['children']['translucent']['elements'] for f in e['faces'].values()})
        self.assertFalse(result['children']['translucent']['ambientocclusion'])

    def test_glass_boundary_does_not_use_the_wood_frames_occlusion_mask(self):
        profile=[(0,0,0,10,16,16,'window'),(0,0,0,11,16,1,'wood')]
        result=self.build(profile)
        glass=[f for layer,e in model_layers(result) if layer=='minecraft:translucent' for f in e['faces'].values()]
        self.assertTrue(glass)
        self.assertTrue(all('cullface' not in f for f in glass))

    def test_crop_respects_all_six_vanilla_face_uv_orientations(self):
        expected={'west':[0,8,8,16],'east':[8,8,16,16],'down':[0,8,8,16],
                  'up':[0,0,8,8],'north':[8,8,16,16],'south':[0,8,8,16]}
        for face in FACES:
            with self.subTest(face=face[0]):
                self.assertEqual(expected[face[0]],cropped_uv((0,0,0,16,16,16),face,(0,0,8,8),(0,0,16,16)))

    def test_engraved_uv_is_cropped_without_stretching_the_inscription(self):
        face=next(f for f in FACES if f[0]=='north')
        self.assertEqual([6,6,10,9],cropped_uv((0,0,0,16,16,16),face,(0,0,8,8),(2,3,10,9)))
        profile=[(0,0,0,16,16,16,'wall'),(0,0,0,8,16,2,'plaque_0',2,3,10,9)]
        result=self.build(profile)
        north=[f['uv'] for e in result['elements'] for name,f in e['faces'].items() if name=='north' and f['texture']=='#plaque_0']
        self.assertEqual([[2,3,10,9]],north)

    def test_fractional_artwork_stays_inside_one_sprite_and_meets_at_block_seams(self):
        for axis in ("z", "y"):
            cells = defaultdict(list)
            add_box(cells, [0.12, 0.23, 0.29, 1.87, 0.91, 0.87], "art", art_axis=axis)
            left, right = (cells[x, 1, 0][0][7:] for x in (0, 1))
            self.assertTrue(all(0 <= n <= 16 for n in left + right))
            self.assertEqual((0, 0, 8, 16), left[:4])
            self.assertEqual((8, 0, 16, 16), right[:4])
            if axis == "z":
                self.assertEqual(right[:4], left[16:20])
                self.assertEqual(left[:4], right[16:20])


if __name__=='__main__':unittest.main()
