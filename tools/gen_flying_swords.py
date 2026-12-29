#!/usr/bin/env python3
"""飞剑专属模型/材质/配方生成器；--check 不写资源，--preview 输出离线自查图。"""
from pathlib import Path
import argparse, json, struct, sys, zlib
ROOT=Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:
    sys.path.insert(0,str(ROOT))
RES=ROOT/'src/main/resources'
XUANTIE_NAME='玄铁飞剑'
# 飞剑只在炼器台和鼎里成器、升档，两把旧合成配方都撤掉。
RETIRED_RECIPES=[RES/f'data/yuanxian/recipe/{name}.json' for name in ('rideable_flying_sword','azure_cloud_flying_sword')]
COLORS={'jade':'#5aada4','edge':'#b1e4d9','iron':'#293d4a','gold':'#bfa36a','wrap':'#344f60'}

def box(a,b,color):
    return {'from':a,'to':b,'faces':{d:{'texture':'#palette','uv':[i*2+.25,1,i*2+1.75,7]} for d in ('up','down','north','south','west','east') for i in [list(COLORS).index(color)]}}

def model(azure, *, blade_only=False):
    blade=[box([5.8,0,7],[10.2,21,9],'jade' if azure else 'iron'),
           box([5.1,1,7.4],[5.8,21,8.6],'edge'),box([10.2,1,7.4],[10.9,21,8.6],'edge'),
           box([7.7,0,6.6],[8.3,26,9.4],'gold' if azure else 'iron')]
    fittings=[box([4,-.8,7],[12,.8,9],'iron'),
           box([2.8,-.55,7.2],[4,.55,8.8],'jade'),box([12,-.55,7.2],[13.2,.55,8.8],'jade'),
           box([2,-.3,7.5],[2.8,.3,8.5],'gold'),box([13.2,-.3,7.5],[14,.3,8.5],'gold'),
           box([7,-7,7],[9,-.8,9],'wrap'),box([6.6,-9,6.6],[9.4,-7,9.4],'jade'),
           box([7.6,-12,7.6],[8.4,-9,8.4],'gold')]
    parts=blade if blade_only else blade+fittings
    # Finer, monotonic taper avoids the three broad stair blocks of the first draft.
    for step in range(9):
        inset=6.0+step*.225
        parts.append(box([inset,21+step,7.4],[16-inset,22+step,8.6],'edge'))
    if azure:
        # Thin jade cloud feet: short curved steps, kept close to the long main blade.
        for a,b in [([4.8,8,7.2],[5.8,12,8.2]),([4.3,9.5,7.3],[4.8,11.5,8.1]),
                    ([5.2,12,7.4],[6.2,13.4,8]),([4.6,7.5,7.5],[5.3,8,7.9])]:
            parts.append(box(a,b,'jade'))
            parts.append(box([16-b[0],a[1],a[2]],[16-a[0],b[1],b[2]],'jade'))
        parts += [box([6.2,3,6.7],[6.5,19,7.1],'gold'),box([9.5,3,6.7],[9.8,19,7.1],'gold')]
    return {'textures':{'palette':'yuanxian:item/flying_sword_palette','particle':'yuanxian:item/flying_sword_palette'},'elements':parts,
            'display':{'gui':{'rotation':[20,0,-35],'translation':[0,0,0],'scale':[.48,.48,.48]},
                       'ground':{'rotation':[0,0,0],'translation':[0,3,0],'scale':[.32,.32,.32]},
                       'thirdperson_righthand':{'rotation':[0,-90,15],'translation':[0,0,0],'scale':[.55,.55,.55]},
                       'firstperson_righthand':{'rotation':[0,-90,25],'translation':[0,0,0],'scale':[.55,.55,.55]}}}

def flying_mesh(azure):
    from tools.equipment import mesh
    from tools.held_gear.forms import tint
    from tools.held_gear.weapons import weapon

    # 保持骑乘坐标：剑尖朝 +Y，踏面法线沿 Z。玉翼仍在脚下原来的位置。
    name = 'azure_cloud_flying_sword' if azure else 'rideable_flying_sword'
    reference = model(azure)
    bare = model(azure, blade_only=True)['elements']
    tip = max(piece['to'][1] for piece in bare)
    faces, texture = weapon('star' if azure else 'moon', 'yuanxian:item/'+name+'_model',
                            bottom=-12, grip=-5, guard=0, tip=tip, width=2.84,
                            spread=1.41, flat=.76, colors=tint('azure_cloud' if azure else 'xuantie'))
    faces = mesh.map_points(faces, lambda p: (p[2], p[1], 16-p[0]))
    if azure:
        wings = [e for e in reference['elements'] if 7 <= e['from'][1] <= 14]
        faces.extend(mesh.elements_mesh(dict(reference, elements=wings)))
    assets, doc = mesh.obj_assets(faces, 'yuanxian:item/'+name, reference['display'], compact=True)
    assets['assets/yuanxian/textures/item/'+name+'_model.png'] = texture
    return faces, assets, doc


# 星河和太虚另配的侧鳍、离体小剑：颜色按下标取色板的一格。
HIGH_COLORS=('#4a5fb0','#8fa6ea','#e2c27a','#f4f1ff','#eef3f6','#a9bccb','#d9b667','#e3eaf0','#93a7b8')
HIGH_PALETTE='yuanxian:item/flying_sword_high_palette'

def chip(a,b,color):
    band=HIGH_COLORS.index(color)
    return {'from':list(a),'to':list(b),'faces':{d:{'texture':'#palette','uv':[band+.25,2,band+.75,14]}
            for d in ('up','down','north','south','west','east')}}

def star_fins():
    """星河：两侧三级展开的侧鳍，外缘镶金，剑脊上四颗星钉。"""
    parts=[]
    for side in (-1,1):
        for x0,x1,y0,y1,color in ((2.9,3.7,3,13,'#4a5fb0'),(3.7,4.5,5,15.5,'#8fa6ea'),(4.5,5.1,8,17.5,'#8fa6ea')):
            a,b=sorted((side*x0,side*x1));parts.append(chip((8+a,y0,7.62),(8+b,y1,8.38),color))
        a,b=sorted((side*5.1,side*5.45));parts.append(chip((8+a,10,7.5),(8+b,19,8.5),'#e2c27a'))
    return parts+[chip((7.72,y,6.95),(8.28,y+.56,9.05),'#f4f1ff') for y in (4,8.2,12.4,16.6)]

def loose_blade(cx,y0,y1,half,edge,core):
    """一片离体的小剑：七段收尖，中间一道金脊。"""
    parts=[];length=y1-y0
    for i in range(7):
        t=i/7;w=half*(1 if t<.55 else 1-(t-.55)/.45*.86);foot=half*.55 if i==0 else w
        low,high=y0+length*i/7,y0+length*(i+1)/7
        parts+=[chip((cx-foot,low,7.72),(cx+foot,high,8.28),edge),
                chip((cx-foot*.55,low,7.58),(cx+foot*.55,high,8.42),core)]
    return parts+[chip((cx-.12,y0-.6,7.45),(cx+.12,y1-length*.2,8.55),'#d9b667')]

def loose_blades():
    """太虚：左右各两片悬空的小剑。"""
    parts=[]
    for side in (-1,1):
        parts+=loose_blade(8+side*5.6,2,21,1.0,'#eef3f6','#a9bccb')+loose_blade(8+side*8.6,-3,12.5,.8,'#e3eaf0','#93a7b8')
    return parts

def high_mesh(name):
    from tools.equipment import mesh
    from tools.held_gear.forms import tint
    from tools.held_gear.weapons import weapon
    form,colors,shape,parts=({'xinghe_flying_sword':('tide','yuanying_xinghe',dict(tip=31,width=3.3,spread=1.75,sweep=.35),star_fins()),
        'taixu_flying_sword':('star','huashen_taixu',dict(tip=33,width=3.7,spread=1.55,sweep=-.45),loose_blades())})[name]
    faces,texture=weapon(form,'yuanxian:item/'+name+'_model',bottom=-12,grip=-5,guard=0,flat=.8,colors=tint(colors),**shape)
    faces=mesh.map_points(faces,lambda p:(p[2],p[1],16-p[0]))
    faces.extend(mesh.elements_mesh({'textures':{'palette':HIGH_PALETTE},'elements':parts}))
    display=dict(model(False)['display'],gui=mesh.gui_transform(faces,[20,0,-35],16.5))
    assets,doc=mesh.obj_assets(faces,'yuanxian:item/'+name,display,compact=True)
    assets['assets/yuanxian/textures/item/'+name+'_model.png']=texture
    return faces,assets,doc

SWORDS={'rideable_flying_sword':lambda:flying_mesh(False),'azure_cloud_flying_sword':lambda:flying_mesh(True),
        'xinghe_flying_sword':lambda:high_mesh('xinghe_flying_sword'),'taixu_flying_sword':lambda:high_mesh('taixu_flying_sword')}

def outputs():
    result={RES/'assets/yuanxian/flying_sword/visuals.json':(ROOT/'tools/flying_sword/visuals.json').read_bytes()}
    for name,build in SWORDS.items():
        _, assets, doc = build()
        result.update({RES/path: data for path, data in assets.items()})
        result[RES/f'assets/yuanxian/models/item/{name}.json']=(json.dumps(doc,indent=2)+'\n').encode()
    def chunk(kind,data):
        return struct.pack('>I',len(data))+kind+data+struct.pack('>I',zlib.crc32(kind+data)&0xffffffff)
    pixels=b''.join(bytes.fromhex(c[1:])*4 for c in COLORS.values())+bytes(12*3)
    png=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',32,8,8,2,0,0,0))+chunk(b'IDAT',zlib.compress((b'\0'+pixels)*8))+chunk(b'IEND',b'')
    result[RES/'assets/yuanxian/textures/item/flying_sword_palette.png']=png
    row=b''.join(bytes.fromhex(c[1:])*4 for c in HIGH_COLORS)+bytes(3)*4*(16-len(HIGH_COLORS))
    result[RES/'assets/yuanxian/textures/item/flying_sword_high_palette.png']=(b'\x89PNG\r\n\x1a\n'
        +chunk(b'IHDR',struct.pack('>IIBBBBB',64,16,8,2,0,0,0))+chunk(b'IDAT',zlib.compress((b'\0'+row)*16))+chunk(b'IEND',b''))
    return result

def preview(out):
    """四把剑按飞行时的朝向各画一张，拼成一页离线自查图。"""
    from PIL import Image, ImageDraw
    from tools.combat_preview.item_model import Assets, ItemModel, Camera, render, transform_quads, affine, rot_xyz
    out.mkdir(parents=True,exist_ok=True)
    sheet=Image.new('RGB',(520*len(SWORDS),560),'#edf0e9');draw=ImageDraw.Draw(sheet)
    assets=Assets([RES],None)
    for i,name in enumerate(SWORDS):
        m=ItemModel(assets,'yuanxian:item/'+name)
        if m.messages():raise ValueError(m.messages())
        quads=transform_quads(m.base.quads,affine(rot_xyz(90,0,0)))
        image,_,_=render(quads,Camera((.7,.9,.75)),520,bg=(237,240,233))
        sheet.paste(image,(i*520,40));draw.text((i*520+15,12),name,fill='#253c41')
    sheet.save(out/'comparison.png')

def main():
    p=argparse.ArgumentParser();p.add_argument('--check',action='store_true');p.add_argument('--preview',type=Path);a=p.parse_args()
    errors=[]
    for path,data in outputs().items():
        if a.check:
            if not path.exists() or path.read_bytes()!=data:errors.append(str(path.relative_to(ROOT)))
        else:path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes(data)
    if a.check:
        errors+=[str(path.relative_to(ROOT)) for path in RETIRED_RECIPES if path.exists()]
    else:
        for path in RETIRED_RECIPES:path.unlink(missing_ok=True)
    if a.preview:preview(a.preview)
    if errors:raise SystemExit('飞剑生成资源漂移：'+', '.join(errors))
    print('飞剑资源一致')
if __name__=='__main__':main()
