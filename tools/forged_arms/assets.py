"""Build finished weapon models and their crafting and combat definitions."""
from __future__ import annotations

from functools import lru_cache
import json
from pathlib import Path

from tools.equipment import mesh
from tools.gen_qingfeng_sword_model import FIST_CENTER_ITEM, OLD_HANDLE_CENTER, derive, mirror
from tools.language_assets import load_language, language_text
from . import flow
from .geometry import PALETTES, TEXTURES, accepted_models
from tools.held_gear.weapons import classic
from .older_swords import existing_models

ROOT=Path(__file__).resolve().parents[2]
SOURCE=Path(__file__).with_name('catalogue.json')
ASSETS='assets/yuanxian/'
DATA='data/yuanxian/'

def retired_paths(root=ROOT):
    textures = root / 'src/main/resources/assets/yuanxian/textures' / TEXTURES
    for family, palette in PALETTES.items():
        for material in palette:
            yield textures / family / (material + ".png")
    base = root / 'src/main/resources/data/yuanxian'
    for ingot in ('zhuji_baiqing_lingyun_ingot', 'jindan_jinwu_ingot'):
        yield base / f'recipe/{ingot}_alloy.json'
        yield base / f'advancement/recipes/equipment/{ingot}_alloy.json'


def encoded(obj):
    return (json.dumps(obj,ensure_ascii=False,indent=2)+'\n').encode()


@lru_cache(maxsize=1)
def specs():
    values=json.loads(SOURCE.read_text(encoding='utf-8'))
    assert len({s['id'] for s in values})==len(values)==10
    return values


@lru_cache(maxsize=1)
def shapes():
    return accepted_models()|existing_models()


def spear_grip(guard, bottom):
    # 从枪尾量到枪箍，握在这段的后半部；枪头长短不影响握位。
    return (8, bottom + guard * .45, 8)


@lru_cache(maxsize=None)
def shaped(rid):
    spec = next(entry for entry in specs() if entry["id"] == rid)
    model = shapes()[spec["shape"]]
    family = spec["family"]
    offset = -16 if family == "spear" else 0
    grip = spear_grip(spec["guard"], offset) if family == "spear" else (8, model.grip_y, 8)
    # 原放样提供各把剑枪的长度和偏锋。实物和工件都用同一套新截面。
    original = mesh.map_points(model.faces, lambda p: (p[0]+8, p[1]+offset, p[2]+8))
    anchors = geometry(spec, original, grip, offset)
    faces, texture = classic(
        rid.removesuffix("_" + family), family, f"yuanxian:{TEXTURES}/{rid}",
        bottom=anchors["overall_y"][0], grip=grip[1], guard=anchors["head_base"][1],
        tip=anchors["head_tip"][1], point=anchors["head_tip"][2]-8,
        width=anchors["head"]["half_width"] * .91,
    )
    return faces, grip, offset, texture


def source(spec):
    return shaped(spec["id"])[:3]


def display(spec, faces, grip, root=ROOT):
    f=mesh.item_display(faces,grip=grip,root=root)
    if spec['family']=='spear':
        from tools import gen_lingxiao_spear_model as spear
        third=spear.derive('thirdperson_righthand',grip,spear.THIRD_PERSON_SCALE,anchor_target=FIST_CENTER_ITEM)
        first=spear.derive('firstperson_righthand',grip,spear.FIRST_PERSON_SCALE,
            anchor_old=OLD_HANDLE_CENTER,roll=True,tilt=spear.FIRST_PERSON_TILT)
        f.update(thirdperson_righthand=third,thirdperson_lefthand=spear.left_hand(third),
                 firstperson_righthand=first,firstperson_lefthand=spear.left_hand(first))
    else:
        from tools.gen_qingfeng_sword_model import THIRD_PERSON_SCALE
        third=derive('thirdperson_righthand',grip,anchor_target=FIST_CENTER_ITEM,scale=THIRD_PERSON_SCALE)
        first=derive('firstperson_righthand',grip,anchor_old=OLD_HANDLE_CENTER)
        f.update(thirdperson_righthand=third,thirdperson_lefthand=mirror(third),
                 firstperson_righthand=first,firstperson_lefthand=mirror(first))
    return f


def textures():
    return {ASSETS + f'textures/{TEXTURES}/{spec["id"]}.png': shaped(spec["id"])[3]
            for spec in specs()}


def geometry(spec, faces, grip, offset):
    section=[f for f in faces if f.get('blade') or f['part'] in {'刃身','一体刃身与浮雕截面','刃身封口'}]
    low,high=mesh.bounds([f for f in faces if f.get("group") != "结绳"])
    blade_low,blade_high=mesh.bounds(section)
    head_y=blade_low[1]
    peak = {tuple(p) for part in section for p in part['points'] if abs(p[1]-blade_high[1])<1.e-6}
    head_tip = [(min(p[i] for p in peak)+max(p[i] for p in peak))/2 for i in range(3)]
    guard_y=spec['guard']+offset
    butt_y=low[1]+(.85 if spec['family']=='sword' else 1.5)
    handle={'y':[butt_y,guard_y], 'half_width':.76,'half_thickness':.76}
    g={'format':2,'units':'model_pixels','generator':'tools/gen_forged_arms.py',
       'model':'yuanxian:item/'+spec['id'],
       'axes':{'length':'+y','flat_normal':'x','edge':'z','center_x':8,'center_z':8},
       'grip_center':grip,'handle':handle,
       'collar':{'y':[guard_y,head_y], 'half_width':(high[2]-low[2])/2,'half_thickness':(high[0]-low[0])/2},
       'butt':{'y':[low[1],butt_y],'half_width':.85,'half_thickness':.85},
       'head':{'half_width':(blade_high[2]-blade_low[2])/2,'half_thickness':(blade_high[0]-blade_low[0])/2,
               'ridge_half_thickness':(blade_high[0]-blade_low[0])/2,'taper_start_y':head_y+(high[1]-head_y)*.78},
       'head_base':[8,head_y,8],'head_tip':head_tip,
       'edge_axis':[0,0,1],'flat_axis':[1,0,0],'overall_y':[low[1],high[1]]}
    if spec['family']=='spear':
        # 与共用的凌霄枪双手动作保持相同手距，并给前手留出一整个拳宽。
        from tools import gen_lingxiao_spear_model as spear
        front = min(guard_y - spear.BARE_SHAFT_HALF, grip[1] + spear.HAND_SPAN)
        g.update(off_hand_grip_center=[8,front,8],
                 trail={'base':[8,guard_y,8],'tip':g['head_tip']})
    return g


def emit_models(root):
    result=textures()
    for spec in specs():
        rid=spec['id']
        faces,grip,shift=source(spec)
        geo=geometry(spec,faces,grip,shift)
        result[ASSETS+f'combat/{rid}_geometry.json']=encoded(geo)
        family=spec['family']
        rig='lingxiao_spear' if family=='spear' else 'qingfeng'
        result[DATA+f'combat/weapon/{rid}.json']=encoded({
            'schema':1,'item':'yuanxian:'+rid,'family':family,'style':'yuanxian:basic_'+family,
            'first_person_rig':f'yuanxian:combat/{rig}_first_person.json',
            'geometry':f'yuanxian:combat/{rid}_geometry.json'})
        draw=list(faces)
        if spec.get('glow'):
            ref=f'yuanxian:{TEXTURES}/jinwu/flow_{family}'
            draw+=flow.overlays(faces,family,ref,shift)
            png,meta=flow.texture(family)
            target=ASSETS+f'textures/{TEXTURES}/jinwu/flow_{family}.png'
            result[target]=png
            result[target+'.mcmeta']=encoded(meta)
        files,model=mesh.obj_assets(draw,'yuanxian:item/'+rid+'_forged',display(spec,faces,grip,root),compact=True)
        if spec.get('glow'):
            mtl=ASSETS+f'models/item/{rid}_forged.mtl'
            blocks=files[mtl].decode().split('\n\n')
            blocks=[b.replace('Ka 0 0 0','Ka 1 1 1') if f'map_Kd {ref}' in b else b for b in blocks]
            files[mtl]='\n\n'.join(blocks).encode()
            model.update(emissive_ambient=True,render_type='minecraft:cutout')
        result.update(files)
        result[ASSETS+f'models/item/{rid}.json']=encoded(model)
    return result


def ingredient(ref):
    return {'tag':ref[1:]} if ref.startswith('#') else {'item':ref}


def shapeless(refs,output):
    return {'type':'minecraft:crafting_shapeless','category':'equipment',
            'ingredients':[ingredient(v) for v in refs],'result':{'id':'yuanxian:'+output,'count':1}}


def replace_rows(rows,key,updates):
    result=[updates.get(row[key],row) for row in rows]
    present={row[key] for row in rows}
    return result+[row for name,row in updates.items() if name not in present]


def outputs(root=ROOT):
    from tools.immortal_implements import content
    base=root/'src/main/resources'
    result=emit_models(root)
    def read(rel):return json.loads((base/rel).read_text(encoding='utf-8'))
    recipes,workshop={},{}
    entries=[]
    extra_swords=[]
    for spec in specs():
        rid,material=spec['id'],spec['ingot']
        extra_swords.append('yuanxian:'+rid)
        costs={material:spec['amount'],'#c:spirit_stones/low_grade':2}
        if spec.get('extra'):costs[spec['extra']]=1
        recipes[rid]={'id':rid,'pattern':'yuanxian:pattern_'+rid,'output':'yuanxian:'+rid,'costs':costs,
                     'traits':['sharp','channeling','tough'],'quality_tier':'yuanxian:'+spec['tier'],
                     'infusion_material':material}
        workshop[rid]={'recipe':rid,'kind':spec['family'],'requires_pattern':True,'max_strikes':60,
                       'work_experience':0,'forming_points':spec['points'],'grade':spec['grade']}
        result[DATA+f'recipe/pattern_{rid}.json']=encoded(
            shapeless(('minecraft:book',material,'#c:spirit_stones/low_grade'),'pattern_'+rid))
        if spec.get('new'):
            entries.append({k:spec[k] for k in ('id','family','item_tier','attack')})
    approved=list(content.weapons(root))
    result[DATA+'combat/forged_arms.json']=encoded(entries+approved)
    extra_swords.extend('yuanxian:'+spec['id'] for spec in approved)
    for rel,field,key,changed in (
        (DATA+'forging/rules.json','recipes','id',recipes),
        (DATA+'forging/workshop.json','crafts','recipe',workshop),
    ):
        doc=read(rel)
        doc[field]=replace_rows(doc[field],key,changed)
        result[rel]=encoded(doc)
    index=DATA+'combat/index.json'
    doc=read(index)
    doc['weapons']=list(dict.fromkeys(doc['weapons']+extra_swords))
    result[index]=encoded(doc)
    tag='data/minecraft/tags/item/swords.json'
    doc=read(tag)
    doc['values']=list(dict.fromkeys(doc['values']+extra_swords))
    result[tag]=encoded(doc)
    melees=['yuanxian:qingfeng_sword',*[('yuanxian:'+s['id']) for s in (*specs(),*approved) if s['family']=='sword']]
    result[DATA+'tags/item/melee_swords.json']=encoded({'replace':False,'values':melees})
    from tools.forging.workshop import prune_language
    for locale in ('zh_cn','en_us'):
        rel=ASSETS+f'lang/{locale}.json'
        original=load_language((base/rel).read_text(encoding='utf8'));lang=dict(original)
        for spec in specs():
            rid,name=spec['id'],spec['name']
            key=f'item.yuanxian.{rid}'
            if locale=='zh_cn' or key not in lang:
                lang[key]=name
            lang[f'item.yuanxian.pattern_{rid}']=name+'器谱'
            for key,label in {'rough':'粗坯','shaped':'成形坯','quenched':'淬火坯'}.items():
                lang[f'item.yuanxian.workpiece_{rid}_{key}']=name+'·'+label
        prune_language(lang,root)
        result[rel]=language_text(original,lang).encode()
    return {base/rel:raw for rel,raw in result.items()}
