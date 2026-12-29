"""鼎外炼灵表现：参数为 authored 输入，物品居中从各专用模型来源推导。"""
import json,math
from pathlib import Path
from tools.equipment import mesh
from tools.forging.models import Catalogue
from tools.forging import armor_sets
from tools.gen_alchemy_assets import Canvas,png
ROOT=Path(__file__).resolve().parents[2]

def obj_bounds(root, item):
 # 独立导出的成品模型使用方块单位。读取 NONE 视角的网格，忽略 GUI 图标。
 assets = root/'src/main/resources/assets/yuanxian'
 model = json.loads((assets/'models/item'/f'{item}.json').read_text())['base']
 if 'parent' in model:
  parent = model['parent'].removeprefix('yuanxian:')
  model = json.loads((assets/'models'/f'{parent}.json').read_text())
 if model.get('loader') != 'neoforge:obj':
  raise ValueError(f'{item} 缺少可读取的成品网格')
 path = assets/model['model'].removeprefix('yuanxian:')
 with path.open() as stream:
  points = [tuple(map(float, line.split()[1:4])) for line in stream if line.startswith('v ')]
 if not points:
  raise ValueError(f'{path} 没有顶点')
 return [[op(axis) * 16 for axis in zip(*points)] for op in (min, max)]

def outputs(root=ROOT, *, rules=None):
 config=json.loads((root/'tools/forging/infusion_visuals.json').read_text());catalogue=Catalogue(root)
 max_radius=config.pop('max_display_radius')
 presentation={}
 if rules is None:
  rules=json.loads((root/'src/main/resources/data/yuanxian/forging/rules.json').read_text())
 infusible={recipe['id'] for recipe in rules['recipes'] if recipe['traits']}
 armor_ids=armor_sets.pieces(root)
 ids=[rid for rid in catalogue.sources if rid in infusible]+sorted(infusible-catalogue.sources.keys())
 for rid in ids:
  armor=rid in armor_ids or rid in catalogue.sources and catalogue.armor(rid)
  if rid in catalogue.sources and not armor:  # 护甲坯件和成品外观不同，居中按成品计算
   lo,hi=mesh.bounds(catalogue.sources[rid])
   points=(p for face in catalogue.sources[rid] for p in face['points'])
  else:
   lo,hi=obj_bounds(root,rid)
   points=(lo,hi)  # 包围盒对角点给出保守的旋转半径
  center=[(a+b)/32 for a,b in zip(lo,hi)]
  extent=config['armor_extent'] if armor else config['item_extent']
  # 绕 Z 轴转过 90 度后，局部 Y 和 Z 决定绕竖轴旋转时的水平半径。
  axis=0 if armor else 1
  radius=max(math.hypot(p[axis]/16-center[axis],p[2]/16-center[2]) for p in points)
  scale=extent*16/max(b-a for a,b in zip(lo,hi))
  if radius*scale>max_radius:
   scale=math.nextafter(max_radius/radius,0)
  presentation[rid]={'center':center,'scale':scale,'rotate_z':0 if armor else 90}
 config['items']=presentation
 base=root/'src/main/resources'
 out={base/'data/yuanxian/forging/infusion_visuals.json':(json.dumps(config,ensure_ascii=False,indent=2)+'\n').encode()}
 # White transparent-edged strip; renderer supplies the authored jade/gold tint.
 rows=[]
 for y in range(16):
  a=round(255*max(0,1-abs((y+.5)/8-1))**.5)
  rows.append([(255,255,255,a)]*16)
 out[base/'assets/yuanxian/textures/effect/infusion_ribbon.png']=png(rows)
 # Eight original geometric seal marks in a horizontal atlas. No external font or raster dependency.
 c=Canvas(128)
 for i in range(8):
  ox=i*16
  def line(x0,y0,x1,y1):c.line(ox+x0,y0,ox+x1,y1,(255,255,255,255))
  line(7,2,7,13);line(3,4,11,4);line(4,7,10,7)
  if i&1:line(4,10,10,10)
  else:line(4,9,4,12);line(10,9,10,12)
  if i&2:line(3,2,5,3);line(9,3,11,2)
  else:line(4,1,10,1)
  if i&4:line(3,13,6,10);line(8,10,11,13)
  else:line(4,13,10,13)
 out[base/'assets/yuanxian/textures/effect/infusion_runes.png']=png(c.rows[:16])
 return out
