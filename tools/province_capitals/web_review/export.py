"""从发行 JAR 导出城镇体素表面。用法见同目录 README。"""
import argparse
import gzip
import hashlib
import io
import json
import shutil
import sys
from pathlib import Path
from zipfile import Path as ArchivePath, ZipFile

import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
TOOLS = HERE.parents[1]
sys.path.insert(0, str(TOOLS))
sys.path.insert(0, str(TOOLS.parent))
from buildgen.nbtread import read_gzipped_nbt
from gen_town_maps import ink
from province_capitals.game.compile import canonical, identity
from runtime_resources.read import DirectoryResources
from province_capitals.renovation.landmarks import DISPLAY, SURFACE
from province_capitals.web_review.landmark import add_landmark
from province_capitals.web_review.sights import sights
from province_capitals.web_review.street import export_street


def digest(data):
    return hashlib.sha256(data).hexdigest()


def checked(resources, path, expected):
    data = resources.read(path)
    if digest(data) != expected:
        raise ValueError(f'资源摘要不匹配 {path}')
    return data


def visible_runs(volume):
    # 数组按 X、Y、Z 排列。每个面只合并同材质连续的一行，仍保留方块格距。
    for axis in range(3):
        slabs = np.moveaxis(volume, axis, 0)
        for sign in (-1, 1):
            for depth, plane in enumerate(slabs):
                adjacent = depth + sign
                surface = np.where(slabs[adjacent] == 0, plane, 0) if 0 <= adjacent < len(slabs) else plane
                padded = np.pad(surface, ((0, 0), (1, 1)))
                change = padded[:, 1:] != padded[:, :-1]
                rows, starts = np.where(change & (padded[:, 1:] != 0))
                ends = np.where(change & (padded[:, :-1] != 0))[1]
                if len(rows):
                    yield np.stack((np.full_like(rows, axis * 2 + (sign > 0)),
                                    np.full_like(rows, depth + (sign > 0)), rows, starts,
                                    ends - starts, surface[rows, starts]), axis=1).astype('<u2').tobytes()


def texture(block, resources, vanilla, size=16):
    ns, name = block.split(':')
    def read(domain, path):
        key = f'assets/{domain}/{path}'
        return vanilla.read(key) if domain == 'minecraft' else resources.read(key)
    def split(ref):
        return ref.split(':', 1) if ':' in ref else ('minecraft', ref)
    textures = {}
    try:
        states = json.loads(read(ns, f'blockstates/{name}.json'))
        entry = next(iter(states['variants'].values())) if 'variants' in states else states['multipart'][0]['apply']
        ref = (entry[0] if isinstance(entry, list) else entry)['model']
        for _ in range(10):
            domain, model = split(ref)
            data = json.loads(read(domain, f'models/{model}.json'))
            textures = {**data.get('textures', {}), **textures}
            if 'parent' not in data:
                break
            ref = data['parent']
    except (KeyError, FileNotFoundError):
        pass
    preferred = {'minecraft:grass_block': ['minecraft:block/grass_block_top'],
                 'minecraft:water': ['minecraft:block/water_still']}.get(block, [])
    for ref in preferred + [textures.get(k, '') for k in ('all', 'side', 'top', 'particle')] + list(textures.values()) + [f'{ns}:block/{name}']:
        for _ in range(8):
            if not ref.startswith('#'):
                break
            ref = textures.get(ref[1:], '')
        if not ref or ref.startswith('#'):
            continue
        domain, tex = split(ref)
        try:
            img = Image.open(io.BytesIO(read(domain, f'textures/{tex}.png'))).convert('RGBA')
        except (KeyError, FileNotFoundError):
            continue
        frame = img.crop((0, 0, img.width, min(img.height,img.width)))
        tile = frame.resize((size,size),Image.Resampling.BOX if size>16 and size<frame.width else Image.Resampling.NEAREST)
        base = Image.new('RGB',(size,size),ink(block,True))
        base.paste(tile,mask=tile.getchannel('A'))
        if 'leaves' in name or name == 'grass_block' or name == 'water':
            tint = (106,150,82) if name != 'water' else (65,145,185)
            arr = np.array(base).astype(float)
            if np.mean(np.ptp(arr,axis=2)) < 18:
                base = Image.fromarray((arr*np.array(tint)/215).clip(0,255).astype('uint8'))
        return base
    return Image.new('RGB',(size,size),ink(block,True))


def save_atlas(atlas, out, name, cols, tile_size):
    atlas.save(out/f'{name}.png')
    atlas.resize((cols,cols),Image.Resampling.BOX).save(out/f'{name}-colors.png')
    if tile_size>16:
        atlas.resize((cols*16,cols*16),Image.Resampling.BOX).save(out/f'{name}-medium.png')


def export_city(res, vanilla, binding, out, *, materials=None, tile_size=16, vary_tiles=None, fittings=None):
    path = 'data/' + binding['resource'].replace(':','/',1)
    city = json.loads(res.read(path))
    if (city['region_id'] != binding['region_id'] or city['city_id'] != binding['city_id']
            or digest(canonical(identity(city))) != binding['manifest_sha256']):
        raise ValueError(path)
    region = city['region_id']
    street_block = 'yuanxian:capital_street_' + region
    w,h,d = city['size']
    ground = city['terrain']
    heights = np.frombuffer(gzip.decompress(checked(res,'data/'+ground['resource'].replace(':','/',1),ground['sha256'])), '<i2').reshape(d,w).T
    codes = {}
    def code(name):
        if name in ('minecraft:air','minecraft:cave_air','minecraft:void_air','minecraft:structure_void',
                     'minecraft:light','yuanxian:city_gate_passage',SURFACE,DISPLAY,street_block):
            return 0
        return codes.setdefault(name, len(codes)+1)
    volume = np.zeros((w,h,d), dtype=np.uint16)
    for y in range(h):
        depth = heights-y
        volume[:,y,:] = np.select([depth==0,(depth>0)&(depth<=ground['subsurface_depth']),depth>0],
                                  [code(ground[k]) for k in ('top_block','subsurface_block','fill_block')])
    files = {ground['resource']: ground['sha256']}
    landmark_cells = {}
    street_cells = {}
    for row in city['tiles']:
        resource = row['template'].replace(':', ':structure/', 1) + '.nbt'
        tile = 'data/' + resource.replace(':', '/', 1)
        _, nbt = read_gzipped_nbt(io.BytesIO(checked(res,tile,row['sha256'])))
        files[resource] = row['sha256']
        palette = [code(b['Name']) for b in nbt['palette']]
        detailed = fittings.detailed_states(nbt['palette']) if fittings else {}
        special = {i: state for i, state in enumerate(nbt['palette'])
                   if state['Name'] in (street_block, SURFACE, DISPLAY)}
        for b in nbt['blocks']:
            dx, y, dz = b['pos']
            x, z = row['x'] + dx, row['z'] + dz
            index = b['state']
            volume[x, y, z] = palette[index]
            if index in detailed:
                fittings.cells[x, y, z] = detailed[index]
            if index not in special:
                continue
            state = special[index]
            if state['Name'] == street_block:
                page = int(state['Properties']['page'])
                address = page * 256 + (z & 15) * 16 + (x & 15)
                if address in street_cells:
                    raise ValueError(f'{region} 街坊地址重复：{address}')
                street_cells[address] = (x, y, z)
            else:
                landmark_cells[x, y, z] = state
    bundle = digest(canonical({'manifest_sha256': binding['manifest_sha256'], 'files': files}))
    if bundle != binding['bundle_sha256']:
        raise ValueError(f'{region} 城镇资源与冻结清单不符')
    parts = fittings.export(volume,(0,0,0),out,region) if fittings else False
    if landmark_cells or city.get('blueprint', {}).get('landmark'):
        add_landmark(res, city, out, region, parts, landmark_cells)
        parts = True
    street = export_street(res, city, street_cells, out)
    extra = vary_tiles(volume,codes) if vary_tiles else {}
    with gzip.GzipFile(str(out/f'{region}.faces.gz'),'wb',mtime=0) as buf:
        for batch in visible_runs(volume):
            buf.write(batch)
    cols = int(np.ceil(np.sqrt(len(codes)+len(extra)+1)))
    atlas = Image.new('RGB',(cols*tile_size,cols*tile_size))
    for block,i in codes.items():
        tile=texture(block,materials if materials is not None else res,vanilla,tile_size)
        atlas.paste(tile,(i%cols*tile_size,i//cols*tile_size))
    for i,tile in extra.items():
        atlas.paste(tile,(i%cols*tile_size,i//cols*tile_size))
    save_atlas(atlas,out,region,cols,tile_size)
    return dict(name=city['display_name'], size=city['size'], cols=cols, sights=sights(city),
                gates=city.get('city_gates', []), landmarkCells=len(landmark_cells), street=street,
                tiles=len(city['tiles']), bundle=bundle, tileSize=tile_size, parts=parts)


def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('jar',type=Path)
    p.add_argument('vanilla',type=Path)
    p.add_argument('out',type=Path)
    p.add_argument('regions',nargs='+')
    a=p.parse_args()
    a.out.mkdir(parents=True,exist_ok=True)
    meta={'jar':a.jar.name,'sha256':digest(a.jar.read_bytes()),'cities':{}}
    with ZipFile(a.jar) as z, ZipFile(a.vanilla) as v:
        res=DirectoryResources(ArchivePath(z))
        refs=json.loads(res.read('data/yuanxian/worldplan/frozen_v11.json'))['capitals']['bundles']
        for region in a.regions:
            row=next(r for r in refs if r['region_id']==region)
            meta['cities'][region]=export_city(res,v,row,a.out)
            print(region,meta['cities'][region]['tiles'],flush=True)
    (a.out/'manifest.json').write_text(json.dumps(meta,ensure_ascii=False))
    for name in ('three.min.js','OrbitControls.js'):
        shutil.copyfile(TOOLS/'web'/name,a.out/name)
    for name in ('index.html','viewer.js'):
        shutil.copyfile(HERE/name,a.out/name)

if __name__=='__main__':
    main()
