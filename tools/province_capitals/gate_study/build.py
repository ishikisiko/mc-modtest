"""导出发行包的七座改造州城，另为东荒、灵岳生成城门改稿对照。"""
import argparse
from concurrent.futures import ProcessPoolExecutor
import gzip
import io
import json
from multiprocessing import get_context
from pathlib import Path
import shutil
import sys
from tempfile import TemporaryDirectory
from unittest.mock import patch
from zipfile import ZipFile

import numpy as np
from PIL import Image, ImageEnhance
from architecture import redesign
from surface_pack import TILE_SIZE, make_pack, vary_masonry

HERE=Path(__file__).resolve().parent
TOOLS=HERE.parents[1]
sys.path[:0]=[str(TOOLS.parent),str(TOOLS)]
from buildgen.nbtread import read_gzipped_nbt
from province_capitals.renovation import runtime, defences
from province_capitals.renovation.houses import construction, sites
from province_capitals.renovation.landmarks import REGIONS, emit as emit_landmarks
from province_capitals.renovation.terrain import FRAME, STONE
from province_capitals.web_review.export import visible_runs, texture, checked, export_city, save_atlas
from province_capitals.web_review.street import export_street, record_cell
from province_capitals.game.compile_v10 import inspect_city
from runtime_resources.read import DirectoryResources
from tools.release_resources import ReleaseResources
from fittings import Fittings, install, placements, read_fittings


class StudyMaterials:
    def __init__(self, release, surface_files):
        self.release=release
        self.surface_files=surface_files

    def read(self, key):
        if key in self.surface_files:
            return self.surface_files[key]
        path=TOOLS.parent/'src/main/resources'/key
        return path.read_bytes() if path.is_file() else self.release.read(key)


def draw_study(world, cfg, data, region, plots, designs):
    """改稿共用城墙、门槽、绞盘和道路，门楼本身只施工一次。"""
    materials = {'stone': f'yuanxian:manor_{region}_stone',
                 'accent': f'yuanxian:manor_{region}_stone_dark',
                 'tile': f'yuanxian:manor_{region}_roof', 'wood': FRAME, 'cut': STONE}

    def shell(w, point, gate, *_):
        # 北关和灵岳的专用建造器在门槽之后调用，券石不能压住活动门扇。
        model = designs[gate['id']]
        cx, _, z = point(0, 1, -(model['depth']//2)-1)
        half = model['span']//2
        slot = w.blocks[:, z, cx-half:cx+half+1]
        movable = np.isin(slot, [i for state, i in w.ids.items() if state.startswith('yuanxian:city_gate_passage[')])
        passage = slot[movable]
        for x, dy, dz, width, height, depth, material in model['boxes']:
            w.box(*point(x, dy+1, dz), width, height, depth, materials[material])
        slot[movable] = passage

    def south(w, point, label, *_):
        # 谷口南关已在共用工序里按改稿砌好。撤下定位木牌，留给随后挂上的大字横匾。
        del w.entities[label]
        w.set(*label, 'minecraft:air')

    with (patch.object(defences.gate_gallery, 'apply', south),
          patch.object(defences.northern_gate, 'build', shell),
          patch.object(defences.lingyue_gate, 'build', shell)):
        defences.draw(world, cfg, data, region, plots)


def crop(city,res,materials,van,mechanism,filename,out,variants,fittings):
    tile_size = TILE_SIZE
    cx,grade,cz=mechanism['door']
    facing=mechanism['facing']
    bounds=city['size']
    x0,x1=max(0,cx-57),min(bounds[0],cx+58)
    z0,z1=max(0,cz-87),min(bounds[2],cz+88)
    terrain=city['terrain']
    heights=np.frombuffer(gzip.decompress(checked(res,'data/'+terrain['resource'].replace(':','/',1),terrain['sha256'])),'<i2').reshape(bounds[2],bounds[0])[z0:z1,x0:x1].T
    volume=np.zeros((x1-x0,bounds[1],z1-z0),np.uint16)
    palette={}
    street_block = 'yuanxian:capital_street_' + city['region_id']
    street_cells = {}
    def code(name):
        if name in ('minecraft:air','minecraft:light','minecraft:structure_void','yuanxian:city_gate_passage',street_block):return 0
        return palette.setdefault(name,len(palette)+1)
    for y in range(bounds[1]):
        d=heights-y
        volume[:,y,:]=np.select([d==0,(d>0)&(d<=terrain['subsurface_depth']),d>0],
                                [code(terrain[k]) for k in ('top_block','subsurface_block','fill_block')])
    for row in city['tiles']:
        x,z=row['x'],row['z']
        if x+16<=x0 or x>=x1 or z+16<=z0 or z>=z1:continue
        path='data/'+row['template'].replace(':','/structure/',1)+'.nbt'
        _,nbt=read_gzipped_nbt(io.BytesIO(checked(res,path,row['sha256'])))
        ids=[code(s['Name']) for s in nbt['palette']]
        for b in nbt['blocks']:
            dx,y,dz=b['pos']
            if x0<=x+dx<x1 and z0<=z+dz<z1:
                state = nbt['palette'][b['state']]
                if state['Name'] == street_block:
                    record_cell(street_cells, state, x+dx, y, z+dz, x0=x0, z0=z0)
                volume[x+dx-x0,y,z+dz-z0]=ids[b['state']]
    street = export_street(res, city, street_cells, out, crop_name=filename)
    details=fittings.export(volume,(x0,0,z0),out,filename) if fittings else False
    extra=vary_masonry(volume,palette,variants,(x0,0,z0))
    # 以邻近实体方块估算投影，门廊与深檐下的阴影在两版使用同一算法。
    shade=np.zeros_like(volume,dtype=bool)
    solid=volume!=0
    sign=1 if facing=='south' else -1
    for dy in range(2,19):
        dx=round(-.55*dy)*sign
        dz=round(.80*dy)*sign
        shifted=np.roll(solid,(-dx,-dy,-dz),(0,1,2))
        shifted[:,-dy:,:]=False
        if dx>0:shifted[-dx:,:,:]=False
        elif dx<0:shifted[:-dx,:,:]=False
        if dz>0:shifted[:,:,-dz:]=False
        elif dz<0:shifted[:,:,:-dz]=False
        shade|=shifted
    count=len(palette)+len(extra)
    volume[shade&solid]+=count
    with gzip.GzipFile(str(out/(filename+'.faces.gz')),'wb',mtime=0) as f:
        for data in visible_runs(volume):f.write(data)
    cols=int(np.ceil(np.sqrt(2*count+1)))
    atlas=Image.new('RGB',(cols*tile_size,cols*tile_size))
    tiles={i:texture(name,materials,van,tile_size) for name,i in palette.items()}
    for i,tile in (tiles|extra).items():
        atlas.paste(tile,(i%cols*tile_size,i//cols*tile_size))
        shadow=i+count
        atlas.paste(ImageEnhance.Brightness(tile).enhance(.84),(shadow%cols*tile_size,shadow//cols*tile_size))
    save_atlas(atlas,out,filename,cols,tile_size)
    x,y,z=mechanism['door']
    return dict(cols=cols,tileSize=tile_size,fittings=details,street=street,point=[cx-x0,grade+12,cz-z0],facing=facing,
                door=[x-x0+.5,y,z-z0+.5],span=mechanism['span'],height=mechanism['height'])


def released_city(jar, vanilla, out, region, binding):
    """导出一座正式城及其城门近景。各城互不依赖，可以分进程执行。"""
    with ReleaseResources(jar) as release, ZipFile(vanilla) as van:
        shapes = Fittings(van, {}, release)
        city = export_city(release, van, binding, out/'current', tile_size=TILE_SIZE, fittings=shapes)
        if not city['landmarkCells']:
            raise ValueError(f'{region} 缺少完整地标，请检查发行包')
        data = json.loads(release.read('data/'+binding['resource'].replace(':', '/', 1)))
        shots = {gate['id']: crop(data, release, release, van, gate, gate['id']+'-current', out, {}, shapes)
                 for gate in data['city_gates']}
    return city, shots


def main():
    p=argparse.ArgumentParser(description=__doc__)
    for arg in ('donors','jar','vanilla','out'):p.add_argument(arg,type=Path)
    args=p.parse_args();args.out.mkdir(parents=True,exist_ok=True)
    old=json.loads((defences.DESIGN/'gates/gates.json').read_text())
    gates={g['id']:g for g in old}
    # 工作台只列入七城改造目录。地标的游戏注册顺序用于排序，不扩大预览范围。
    cities_config=json.loads(runtime.SOURCE.read_text())
    regions=[region for region in REGIONS if region in cities_config]
    studies={region:cities_config[region] for region in ('donghuang','lingyue')}
    models=[redesign(gates[row[0]]) for region in studies.values() for row in region['gates']]
    cities={}
    for version in ('study','current'):(args.out/version).mkdir(exist_ok=True)
    with TemporaryDirectory() as temp, ReleaseResources(args.jar) as release, ZipFile(args.vanilla) as van:
        meta={'jar':release.name,'sha256':release.sha256,'gates':{}}
        tmp=Path(temp);(tmp/'gates').mkdir();(tmp/'gates/gates.json').write_text(json.dumps(models))
        candidate=DirectoryResources(tmp/'candidate')
        emit_landmarks(tmp/'candidate')
        files,study_variants=make_pack(args.out)
        materials={'current':release,'study':StudyMaterials(release,files)}
        for label,src in materials.items():
            for material,name in [('manor_town_forged_iron','iron'),('manor_town_chestnut_frame','plank')]:
                texture('yuanxian:'+material,src,van,TILE_SIZE).save(args.out/(label+'-'+name+'.png'))
        frozen=json.loads(release.read('data/yuanxian/worldplan/frozen_v11.json'))['capitals']
        bindings={entry['region_id']:entry for entry in frozen['bundles']}
        designs={m['id']:m for m in models}
        if set(cities_config) != set(regions) or not set(regions) <= bindings.keys():
            raise ValueError('改造目录中的州城缺少地标或正式切片')
        with ProcessPoolExecutor(3, mp_context=get_context('spawn')) as pool:
            jobs={region:pool.submit(released_city,args.jar,args.vanilla,args.out,region,bindings[region]) for region in regions}
            for region,job in jobs.items():
                current,shots=job.result()
                cities[region]={'current':current}
                print(region, '正式切片', current['tiles'], '地标占格', current['landmarkCells'], flush=True)
                for gid,shot in shots.items():
                    meta['gates'][gid] = {'region': current['name'].partition('·')[0],
                                          'name': gates[gid]['name'], 'current': shot}
        for region in studies:
            path='data/'+bindings[region]['resource'].replace(':','/',1)
            before=json.loads(release.read(path))
            cfg=studies[region]
            cells=placements(cfg,designs)
            def draw_candidate(world,*args):
                draw_study(world,*args,designs)

            def remaining_plans(city, read):
                # 改稿已经建好这几座门楼，住宅翻修只处理其余地块。
                for plan in sites.plans(city, read):
                    if plan.get('gate') not in designs:
                        yield plan

            build_houses = construction.install
            def finish_candidate(world, wares, housing):
                blocked = build_houses(world, wares, housing)
                # 灵岳铺设街坊时会清空檐角上方。最后挂瓦，仍在通行和切片检查之前。
                install(world, cells)
                return blocked

            with (patch.object(defences, 'DESIGN', tmp), patch.object(runtime, 'draw', draw_candidate),
                  patch.object(construction, 'plans', remaining_plans),
                  patch.object(construction, 'install', finish_candidate)):
                runtime.export(args.donors,region,tmp/'candidate',housing=release)
            after=json.loads(candidate.read(path))
            definition=dict(city_id=after['city_id'],region_id=region,resource_version='v4')
            new_binding,_=inspect_city(tmp/'candidate',definition,frozen['life_places_limit'],accepted_versions={'v4'})
            shapes=Fittings(van,read_fittings(candidate,after,cells),materials['study'])
            cities[region]['study']=export_city(
                candidate,van,new_binding,args.out/'study',materials=materials['study'],tile_size=TILE_SIZE,
                vary_tiles=lambda vol,codes: vary_masonry(vol,codes,study_variants,(0,0,0)),fittings=shapes)
            if approach:=cfg.get('manor_frontage'):
                for label,city in [('current',before),('study',after)]:
                    road=next(r for r in city['roads'] if r['id']==approach['road'])
                    x,y,z=road['points'][len(road['points'])//2]
                    cities[region][label]['sights'].append(
                        dict(key='manor-steps',name=road['id'],point=[x,y+3,z],offset=[5,5,33]))
            for gate in after['city_gates']:
                gid = gate['id']
                meta['gates'][gid]['study'] = crop(after, candidate, materials['study'], van, gate,
                                                  gid+'-study', args.out, study_variants, shapes)
    (args.out/'cities.json').write_text(json.dumps(cities,ensure_ascii=False))
    (args.out/'study.json').write_text(json.dumps(meta,ensure_ascii=False))
    (args.out/'gate-designs.json').write_text(json.dumps(models,ensure_ascii=False))
    for name in ('three.min.js','OrbitControls.js'):shutil.copyfile(TOOLS/'web'/name,args.out/name)
    for name in ('index.html','study.js','doors.js','whole.html','whole.js'):shutil.copyfile(HERE/name,args.out/name)
    shutil.copyfile(HERE.parent/'web_review/viewer.js',args.out/'viewer.js')

if __name__=='__main__':main()
