import copy
import json
import math
from pathlib import Path
import unittest
from tools.equipment import mesh,geometry
from tools.forging.models import Catalogue,ROOT

class SharedForgingModelsTest(unittest.TestCase):
 @classmethod
 def setUpClass(cls):cls.c=Catalogue();cls.outputs=cls.c.outputs()
 def test_obj_roundtrip_preserves_geometry_uv_and_material_for_every_stage(self):
  for rid in self.c.sources:
   for stage in range(6):
    faces=self.c.stage(rid,stage);files,_=mesh.obj_assets(faces,'yuanxian:probe')
    parsed=mesh.read_obj(files['assets/yuanxian/models/probe.obj'],files['assets/yuanxian/models/probe.mtl'])
    self.assertEqual(len(faces),len(parsed))
    for a,b in zip(faces,parsed):
     self.assertEqual(a['texture'],b['texture']);self.assertEqual(a['part'],b['part'])
     for va,vb in zip([*a['points'],*a['uv']],[*b['points'],*b['uv']]):
      for x,y in zip(va,vb):self.assertAlmostEqual(x,y,places=6)
 def test_gui_framing_keeps_every_vertex_inside_slot_in_every_stage(self):
  for rid in self.c.sources:
   for stage in range(6):
    faces=self.c.stage(rid,stage);d=mesh.gui_transform(faces,*mesh.gui_profile(self.c.armor(rid)))
    self.assertLessEqual(max(d['scale']),4)
    for f in faces:
     for p in f['points']:
      q=geometry.display_point(d,p)
      self.assertTrue(all(abs(q[i])<=7.000001 for i in (0,1)),(rid,stage,q))
 def test_nonstandard_materials_are_stitched_into_the_block_atlas(self):
  atlas=json.loads(self.outputs[ROOT/'src/main/resources/assets/minecraft/atlases/blocks.json'])
  refs={s['resource'] for s in atlas['sources']}
  for rid in self.c.sources:
   for stage in (0,1,2,5):
    for hot in (False,True):
     for face in self.c.stage(rid,stage,hot):
      if not face['texture'].split(':')[1].startswith(('item/','block/')):self.assertIn(face['texture'],refs)
 def test_native_warning_for_missing_atlas_sprite_is_a_failure(self):
  from tools.forging_models_evidence import model_load_errors
  warning='[Worker-Main-4/WARN] [net.minecraft.client.resources.model.ModelManager/]: Missing textures in model yuanxian:forged_hoe#inventory:\n    minecraft:textures/atlas/blocks.png:yuanxian:equipment/forging/wood'
  self.assertTrue(model_load_errors(warning))
  self.assertFalse(model_load_errors('[INFO]: EQUIPMENT_MODELS loaded 8 item/profile models'))
 def test_quenching_preserves_the_shaped_head_and_changes_its_surface(self):
  for rid in self.c.sources:
   stages=[self.c.stage(rid,s) for s in (1,2)]
   positions=lambda fs:[f['points'] for f in fs]
   self.assertTrue(all(positions(fs)==positions(self.c.heads[rid]) for fs in stages))
   self.assertEqual(2,len({tuple(f['texture'] for f in fs) for fs in stages}))
 def test_tools_have_actual_head_volume_and_assembly_adds_the_wooden_handle(self):
  shared=set()
  base=ROOT/'src/main/resources/assets/yuanxian'
  def resolved(path):
   model=json.loads(self.outputs[path])
   obj,mtl=(base/ref.split(':',1)[1] for ref in (model['model'],model['mtl_override']))
   shared.add(obj)
   faces=mesh.read_obj(self.outputs[obj],self.outputs[mtl])
   return obj,tuple(f['texture'] for f in faces)
  for rid,(spec,_,_,key) in self.c.tools.models.items():
   # 金丹起在鼎中直接成器，没有器坯和台上模型。
   if base/f'models/item/workpiece_{rid}_rough.json' not in self.outputs:continue
   head=self.c.stage(rid,2);finished=self.c.stage(rid,5)
   self.assertTrue(all(f['slot']=='metal' for f in head))
   self.assertTrue(any(f['part']=='贯通方柄' for f in finished[len(head):]))
   self.assertEqual([f['points'] for f in head],[f['points'] for f in finished[:len(head)]])
   blade={'pickaxe':'整锻镐翼','axe':'斧颊','shovel':'方肩铲叶','hoe':'翻土板'}[spec['kind']]
   working=[p for face in head if face['part']==blade for p in face['points']]
   self.assertTrue(working)
   # 锄板横向展开，按每个折点的上下间距检查；其余三类工具读刃身厚度，排除榫眼。
   if spec['kind']=='hoe':
    sections={}
    for x,y,z in working:sections.setdefault(z,[]).append(y)
    thickness=max(max(ys)-min(ys) for ys in sections.values())
   else:
    thickness=max(p[0] for p in working)-min(p[0] for p in working)
   self.assertGreater(thickness,0)
   self.assertLessEqual(thickness,spec['head_depth'])
   self.assertNotEqual(self.c.stage(rid,0)[0]['points'],head[0]['points'])
   self.assertGreater(len(finished),len(head))
   item=[resolved(base/f'models/item/workpiece_{rid}_{s}.json') for s in ('rough','shaped','quenched')]
   self.assertEqual(1,len({obj for obj,_ in item[1:]}))
   self.assertEqual(2,len({maps for _,maps in item[1:]}))
   resolved(base/f'models/item/{rid}.json')
   for stage in (0,1,2,5):
    cold=resolved(base/f'models/block/workshop/{key}_{stage}.json')
    if stage in (0,1,5):
     hot=resolved(base/f'models/block/workshop/{key}_{stage}_hot.json')
     self.assertEqual(cold[0],hot[0])
  self.assertEqual(24,len(shared))
 def test_working_edge_faces_away_from_the_player_in_either_hand(self):
  for rid,kind in self.c.kinds.items():
   if kind not in ('axe','hoe'):continue
   head=[p for face in self.c.heads[rid] for p in face['points']]
   edge=max(head,key=lambda p:abs(p[2]-8))
   for mode,pose in self.c.displays[rid].items():
    if not mode.endswith('hand'):continue
    # 同一高度的刃口应比柄轴更靠前。左右手对 X 的镜像不影响深度。
    shaft=geometry.display_point(pose,(8,edge[1],8))
    self.assertLess(geometry.display_point(pose,edge)[2],shaft[2],(rid,mode))
 def test_bench_and_trough_meshes_fit_the_same_authored_volume(self):
  for rid in self.c.sources:
   for stage in range(6):
    fs=self.c.bench(rid,self.c.stage(rid,stage),stage);lo,hi=mesh.bounds(fs)
    self.assertAlmostEqual(0,lo[1]);self.assertLessEqual(hi[1],4.000001)
    for i in (0,2):self.assertGreaterEqual(lo[i],1.999999);self.assertLessEqual(hi[i],14.000001)
 def test_hot_finished_gear_does_not_turn_wood_cloth_or_wraps_into_hot_metal(self):
  for rid in self.c.sources:
   cold=self.c.stage(rid,5);hot=self.c.stage(rid,5,True)
   for a,b in zip(cold,hot):
    self.assertEqual(a['points'],b['points'])
    if not a['metal']:self.assertEqual(a['texture'],b['texture'])
 def test_moxing_iron_is_forged_but_robe_and_jade_are_added_at_assembly(self):
  spec=json.loads((ROOT/'equipment/xuantie_armor/equipment.json').read_text())
  for item in spec['items']:
   rid=item['id'].split(':')[1]
   iron={b['name'] for b in item['boxes'] if b['material'] in ('moxing_iron','moxing_dark')}
   soft={b['name'] for b in item['boxes'] if b['material'] in ('moxing_ivory','moxing_blue','moxing_leather','moxing_jade')}
   self.assertTrue(iron);self.assertEqual(bool(soft),item['slot']!='head')
   head_parts={f['part'] for f in self.c.stage(rid,4)}
   self.assertTrue(head_parts);self.assertTrue(head_parts<=iron);self.assertFalse(head_parts&soft)
   hot=self.c.stage(rid,5,True)
   self.assertEqual({f['part'] for f in hot if f['texture'].endswith('/hot')},iron)
   self.assertTrue(soft<={f['part'] for f in hot if f['texture']=='yuanxian:equipment/xuantie_armor'})
 def test_weapon_mesh_is_shared_with_bench_and_keeps_its_grip_and_tip(self):
  from tools import gen_qingfeng_sword_model as q,gen_lingxiao_spear_model as s
  for rid,gen in (('qingfeng_sword',q),('lingxiao_spear',s)):
   model=gen.build_model_3d()
   self.assertEqual('neoforge:obj',model['loader'])
   expected=gen._json_display(gen.build_display())
   for mode,pose in expected.items():
    self.assertEqual(pose,model['display'][mode])
   files=gen.outputs()
   faces=mesh.read_obj(files[gen.MODEL_3D_PATH.with_suffix('.obj')],files[gen.MODEL_3D_PATH.with_suffix('.mtl')])
   self.assertEqual(len(faces),len(self.c.sources[rid]))
   for a,b in zip(faces,self.c.sources[rid]):
    self.assertEqual(a['texture'],b['texture'])
    for pa,pb in zip(a['points'],b['points']):
     self.assertLess(math.dist(pa,pb),1e-6)
   self.assertAlmostEqual(mesh.bounds(faces)[1][1],gen.geometry_contract()['head_tip'][1],places=6)
 def test_moxing_worn_armor_and_atlas_match_their_authored_input(self):
  from PIL import Image
  from tools.equipment.export import compile_armor
  spec,mats=(json.loads((ROOT/'equipment'/name).read_text()) for name in ('xuantie_armor/equipment.json','materials.json'))
  model,pixels=compile_armor(spec,mats['materials']);base=ROOT/'src/main/resources/assets/yuanxian'
  self.assertEqual(model,json.loads((base/'equipment/xuantie_armor.json').read_text()))
  with Image.open(base/'textures/equipment/xuantie_armor.png') as image:
   self.assertEqual([tuple(p) for row in pixels for p in row],list(image.convert('RGBA').getdata()))
 def test_armor_obj_matches_the_existing_worn_model_preview_vertex_for_vertex(self):
  from tools.equipment.export import compile_armor
  from tools.equipment.preview import scene
  root=ROOT;spec=json.loads((root/'equipment/xuantie_armor/equipment.json').read_text());mats=json.loads((root/'equipment/materials.json').read_text())['materials'];model,pixels=compile_armor(spec,mats)
  for item in spec['items']:
   faces=mesh.armor_mesh(model,item['id'],root);original=scene(model,pixels,body=False,selected={item['id']})
   self.assertEqual(len(faces),len(original))
   for f,q in zip(faces,original):
    for a,b in zip(f['points'],q.pos):
     for x,y in zip(a,b):self.assertAlmostEqual(x,y,places=8)
    for a,b in zip(f['uv'],q.uv):
     for x,y in zip(a,b):self.assertAlmostEqual(x,y/16,places=8)

if __name__=='__main__':unittest.main()
