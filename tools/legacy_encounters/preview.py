"""从当前模型和动作生成可旋转的 HTML 验收页，资源统一使用现有 HTTPS 服务。"""
from __future__ import annotations
import argparse,json,math,shutil,hashlib,base64
from pathlib import Path
from tools.gen_legacy_encounters import ROOT,RES,catalogue
from tools.beastgen.preview import Beast
from tools.beastgen.build import Built
from tools.combat_preview import item_model as items

URL='https://assets.ishiki333hhh.win/previews/four-legacies-visuals-20261106'
OUT=ROOT/'reports/legacy-visuals/html'

def pixel_data(path):
    from PIL import Image
    im=Image.open(path).convert('RGBA')
    return {'width':im.width,'height':im.height,'rgba':base64.b64encode(im.tobytes()).decode()}

def vertices(quads):
    positions=[];uv=[]
    for points,coords,*_ in quads:
        for i in (0,1,2,0,2,3):
            positions.extend(round(float(v),5) for v in points[i]);uv.extend([round(coords[i][0]/16,6),round(1-coords[i][1]/16,6)])
    return positions,uv

def build_assets():
    OUT.mkdir(parents=True,exist_ok=True);(OUT/'models').mkdir(exist_ok=True);(OUT/'images').mkdir(exist_ok=True)
    shutil.copy2(ROOT/'tools/web/three.min.js',OUT/'three.min.js')
    for mob in catalogue()['mobs']:
        name=mob['id'];beast=Beast(name);b=Built(name);pos,uv=vertices(beast.quads());clips={};heated_clips={}
        for clip in b.clips:
            count=max(2,int(math.ceil(clip.length*12)))
            frames=[];heated_frames=[]
            for i in range(count+1):
                # In-place posing keeps the viewer focused; the native capture shows actual movement.
                q=beast.mesh.world(beast.mats(clip.name,min(clip.length-.00001,i*clip.length/count)))
                frames.append(vertices(q)[0])
                if name=='ember_toad':
                    import numpy as np
                    at=min(clip.length-.00001,i*clip.length/count);mats=beast.mats(clip.name,at)
                    v=catalogue()['visual']['parameters'];scale=1+v['toad_breath_scale']+v['toad_breath_pulse']*(.5+.5*math.sin(at*20*v['toad_breath_frequency']))
                    mats['belly']=mats['belly']@np.diag([scale,scale,scale,1])
                    heated_frames.append(vertices(beast.mesh.world(mats))[0])
            clips[clip.name]={'duration':clip.length,'frames':frames}
            if heated_frames:heated_clips[clip.name]={'duration':clip.length,'frames':heated_frames}
        doc={'name':mob['name'],'positions':pos,'uv':uv,'clips':clips,'heated_clips':heated_clips,'texture':URL+'/models/'+name+'.png','glow':URL+'/models/'+name+'_eyes.png','height':mob['physical']['height'],
             'pixels':pixel_data(RES/f'assets/yuanxian/textures/entity/{name}/{name}.png'),'glow_pixels':pixel_data(RES/f'assets/yuanxian/textures/entity/{name}/{name}_eyes.png')}
        (OUT/'models'/f'{name}.json').write_text(json.dumps(doc,separators=(',',':'),ensure_ascii=False))
        for suffix in ('','_eyes'):shutil.copy2(RES/f'assets/yuanxian/textures/entity/{name}/{name}{suffix}.png',OUT/'models'/f'{name}{suffix}.png')
        for image in (ROOT/'reports/four-legacies/visuals').glob(name+'*.png'):shutil.copy2(image,OUT/'images'/image.name)
    assets=items.Assets([RES],None)
    for row in catalogue()['items']:
        name=row['id']
        obj=json.loads((RES/f'assets/yuanxian/models/item/{name}.json').read_bytes())
        material=RES/'assets/yuanxian'/obj['model'].split(':')[1]
        sprite=next(line.split()[1] for line in material.with_suffix('.mtl').read_text().splitlines() if line.startswith("map_Kd "))
        texture=RES/'assets/yuanxian/textures'/(sprite.split(':')[1]+'.png')
        resolved=items.resolve_model(assets,obj,'yuanxian:item/'+name);quads=[]
        for i,element in enumerate(resolved.elements):
            for q in items.element_quads(assets,resolved,element,i):
                points=q.pos.copy()/16;points[:,0]-=.5;points[:,2]-=.5;quads.append((points,q.uv))
        if resolved.errors:raise ValueError(resolved.errors)
        pos,uv=vertices(quads)
        doc={'name':row['name'],'positions':pos,'uv':uv,'clips':{},'texture':URL+'/models/'+name+'.png','height':max(pos[1::3]),'deployed_scale':catalogue()['visual']['parameters']['ruler_model_scale'] if name=='zhenyue_ruler' else 1,'pixels':pixel_data(texture)}
        (OUT/'models'/f'{name}.json').write_text(json.dumps(doc,separators=(',',':'),ensure_ascii=False))
        shutil.copy2(texture,OUT/'models'/f'{name}.png')
    # A classic same-domain asset script also works inside a sandboxed T3 frame without CORS.
    bundle={p.stem:json.loads(p.read_text()) for p in sorted((OUT/'models').glob('*.json'))}
    (OUT/'models.js').write_text('window.LEGACY_MODELS='+json.dumps(bundle,separators=(',',':'),ensure_ascii=False)+';\n')
    concept=ROOT/'work/entity-art/legacy_encounters/concept.png'
    if concept.exists():shutil.copy2(concept,OUT/'images/concept.png')

def html(summary):
    c=catalogue();data=[]
    acquisition=['在剑痕碑遗迹挑战游剑妖，完成后用纸拓印。古剑灵核用于制作归燕剑。回锋御剑诀可通过天衡殿的「暗市遗迹寻访」获得。',
                 '在沼泽或河岸寻找照影妖。得到水显绢卷后进入水中右键展开，获得分影步秘籍；绢卷也用于制作照水镜。',
                 '吞火蟾出现在恶地和热带草原。余焰丹砂用于制作赤玉葫芦，葫芦可收取吞火蟾喷吐留下的余焰。伏火诀可通过天衡殿的「暗市遗迹寻访」获得。',
                 '在镇岳碑遗迹触动石碑，击败守碑石灵后用纸拓印。碑灵石心用于制作镇岳尺。镇岳诀可通过天衡殿的「暗市遗迹寻访」获得。']
    for index,(mob,art,item) in enumerate(zip(c['mobs'],c['arts'],c['items'])):
        data.append({'mob':mob,'art':art,'item':item,'acquisition':acquisition[index]})
    template=(ROOT/'tools/legacy_encounters/preview.html').read_text()
    return template.replace('__BASE__',URL).replace('__DATA__',json.dumps(data,ensure_ascii=False)).replace('__SUMMARY__',json.dumps(summary,ensure_ascii=False))

def main():
    p=argparse.ArgumentParser();p.add_argument('--summary',type=Path);p.add_argument('--publish',action='store_true');p.add_argument('--assets',action='store_true');a=p.parse_args()
    if a.assets:build_assets()
    summary=json.loads(a.summary.read_text()) if a.summary else {'version':'0.116.1','status':'implementation','message':'模型和玩法已接入，正在完成云端验证。','checks':[],'native':[],'source':'待最终固定','jar':None}
    OUT.mkdir(parents=True,exist_ok=True);(OUT/'index.html').write_text(html(summary));(OUT/'summary.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2)+'\n')
    if a.publish:
        target=Path('/home/ubuntu/.local/share/yuanxian-assets/www/previews/four-legacies-visuals-20261106');shutil.copytree(OUT,target,dirs_exist_ok=True)
        print(URL+'/index.html')
    print(OUT/'index.html')

if __name__=='__main__':main()
