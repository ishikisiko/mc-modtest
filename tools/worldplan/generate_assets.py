#!/usr/bin/env python3
"""Compile frozen worldplan rules and tracked Yunshan sources into chunk-sized generated resources."""
from __future__ import annotations
import argparse
import copy
import hashlib
import json
from pathlib import Path
import sys
import subprocess
import tempfile

ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT/'tools'))
import json_to_nbt as nbt
import voxel_dump_to_structures as export
from buildgen.nbtread import read_gzipped_nbt,state_string
from yunshan.build_inn import attach_signs,check_walks,canonical
from yunshan.build_functional import rotated_pos,rotated_state,validate_site,validate_services
AUTHORED=ROOT/'blueprints/worldplan/rules_v1.json'
DEFAULT_OUT=ROOT/'build/generated/worldplan/resources'

def digest(data:bytes)->str:return hashlib.sha256(data).hexdigest()
def write_json(path:Path,data)->None:
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(data,ensure_ascii=False,indent=2,sort_keys=True)+'\n',encoding='utf-8')

def city_blocks(layout:dict)->tuple[dict,list,dict]:
    width,height,depth=layout['size']
    assert width%16==depth%16==0 and width<=128 and depth<=128
    palette=layout['palette']
    def terrace(z):return next(t['height'] for t in layout['terraces'] if z<=t['last_z'])
    blocks={(x,y,z):'minecraft:air' for y in range(height) for z in range(depth) for x in range(width)}
    for z in range(depth):
        floor=terrace(z)
        for x in range(width):
            for y in range(floor):blocks[x,y,z]=palette['foundation']
            blocks[x,floor,z]=palette['ground']
    inset=layout['wall_inset'];gate=layout['gate'];gate_min=gate['center_x']-gate['width']//2
    for z in range(inset,depth-inset):
        for x in range(inset,width-inset):
            wall=x in (inset,width-inset-1) or z in (inset,depth-inset-1)
            opening=z in (inset,depth-inset-1) and gate_min<=x<gate_min+gate['width']
            if wall and not opening:
                floor=terrace(z)
                for y in range(floor+1,floor+layout['wall_height']+1):blocks[x,y,z]=palette['wall']
                blocks[x,floor+layout['wall_height']+1,z]=palette['wall_cap']
    road_cells=set()
    for road in layout['roads']:
        x0,z0=road['from'];x1,z1=road['to'];assert x0==x1 or z0==z1,'authored road must be axis aligned'
        half=road['width']//2
        for z in range(min(z0,z1)-(half if z0==z1 else 0),max(z0,z1)+(half if z0==z1 else 0)+1):
            for x in range(min(x0,x1)-(half if x0==x1 else 0),max(x0,x1)+(half if x0==x1 else 0)+1):
                assert 0<=x<width and 0<=z<depth
                floor=terrace(z);blocks[x,floor,z]=palette['road']
                if z+1<depth and terrace(z+1)<floor:blocks[x,floor,z]=palette['stairs']
                road_cells.add((x,z))
    manifest_path=ROOT/layout['source_manifest'];manifest=json.loads(manifest_path.read_text())
    reference_path=manifest_path.parent/manifest['site_reference'];reference=json.loads(reference_path.read_text())
    origin=layout['source_origin'];signs,buildings=[],[];targets={'entry':[gate['center_x'],1,depth-4]};occupied=set()
    sources={str(manifest_path.relative_to(ROOT)):digest(manifest_path.read_bytes()),str(reference_path.relative_to(ROOT)):digest(reference_path.read_bytes())}
    for filename in manifest['buildings']:
        source=manifest_path.parent/filename;data=json.loads(source.read_text());size,_,cells,_=nbt.expand_structure(data)
        validate_site(data,reference);check_walks(cells,data['walk_targets'],size);validate_services(data,cells)
        q=data['site']['rotation_quarters'];offset=[a-b for a,b in zip(data['site']['world_min'],origin)]
        def position(p):return tuple(a+b for a,b in zip(rotated_pos(p,size,q),offset))
        changed={}
        for p,state in cells.items():
            at=position(p);assert all(0<=at[i]<layout['size'][i] for i in range(3)),(filename,at)
            assert at not in occupied,f'building volume overlap at {at}'
            occupied.add(at);changed[at]=canonical(rotated_state(state,q))
        blocks.update(changed)
        for sign in data['signs']:
            s=copy.deepcopy(sign);s['pos']=list(position(s['pos']));signs.append(s)
        for name,p in data['walk_targets'].items():targets[f'{source.stem}/{name}']=list(position(p))
        services=[{**s,'pos':list(position(s['pos'])),'state':canonical(rotated_state(s['state'],q))} for s in data.get('service_blocks',[])]
        buildings.append({'id':data['id'],'source':str(source.relative_to(ROOT)),'offset':offset,'rotation_quarters':q,
                          'source_sha256':digest(source.read_bytes()),'services':services,'entry':targets[f'{source.stem}/entry']})
        sources[str(source.relative_to(ROOT))]=digest(source.read_bytes())
    walk=check_walks(blocks,targets,layout['size'])
    return blocks,signs,{'buildings':buildings,'source_hashes':sources,'walk_targets':targets,'walk_check':walk,'road_cells':len(road_cells),'signs':signs}

def terrain_rules():
    rules = json.loads(AUTHORED.read_text())
    catalog = ROOT / rules.pop('catalog_directory')
    profiles = []
    for name, terrain in sorted(rules.pop('terrain_profiles').items()):
        profile = json.loads((catalog / (name + '.json')).read_text())
        profile.pop('admitted_subjects', None)
        profiles.append({**profile, **terrain})
    rules['profiles'] = profiles
    return rules


def cultivation_preset():
    source = {'type': 'minecraft:multi_noise', 'preset': 'minecraft:overworld'}
    return {'dimensions': {
        'minecraft:overworld': {'type': 'minecraft:overworld', 'generator': {
            'biome_source': source, 'settings': 'minecraft:overworld'}},
        'minecraft:the_nether': {'type': 'minecraft:the_nether', 'generator': {
            'type': 'minecraft:noise', 'settings': 'minecraft:nether',
            'biome_source': {'type': 'minecraft:multi_noise', 'preset': 'minecraft:nether'}}},
        'minecraft:the_end': {'type': 'minecraft:the_end', 'generator': {
            'type': 'minecraft:noise', 'settings': 'minecraft:end', 'biome_source': {'type': 'minecraft:the_end'}}}
    }}


def inherited_rules(version, parent):
    rules = json.loads((AUTHORED.parent / f'rules_v{version}.json').read_text())
    if rules['base'] != f'rules_v{parent}.json' or rules['algorithm'] != f'yuanxian:worldplan_v{version}':
        raise ValueError(f'世界规则 V{version} 的来源或算法不匹配')
    if version == 7 and rules['chapter_1'] != 'private_realm':
        raise ValueError('第一章的独立秘境配置不匹配')
    return rules


def settlement_rules(v5, *, generate_missing=False):
    from regiongen.bay_assets import DEFAULT_OUT, MANIFEST, asset_reference
    bay = DEFAULT_OUT / MANIFEST
    if generate_missing and not bay.is_file():
        subprocess.run([sys.executable, '-m', 'tools.regiongen.bay_assets'], cwd=ROOT, check=True)
    return {**v5['settlements'], 'asset': asset_reference(bay)}


def capital_base(path):
    """八州主城替换旧城；聚合只继承地形、生态过渡带、聚落和三个维度的设置。"""
    rules = terrain_rules()
    del rules['city']
    rules['ecotone'] = inherited_rules(3, 1)['ecotone']
    rules['settlements'] = settlement_rules(inherited_rules(5, 4))
    rules['algorithm'] = inherited_rules(7, 5)['algorithm']
    write_json(path, {'format': 'capital_world_base', 'rules': rules, 'preset': cultivation_preset()})


def generate(out:Path)->dict:
    authored=terrain_rules();city=authored['city'];layout_path=ROOT/city['layout'];layout=json.loads(layout_path.read_text())
    blocks,signs,report=city_blocks(layout);tiles=[];width,height,depth=layout['size']
    for tz in range(0,depth,16):
        for tx in range(0,width,16):
            cells={(x,y,z):blocks[x+tx,y,z+tz] for y in range(height) for z in range(16) for x in range(16)}
            root=export.build_structure_nbt(export.Structure(cells),export.DEFAULT_DATA_VERSION,'MyVillage seeded Yunshan V1 tile')
            tile_signs=[{**s,'pos':[s['pos'][0]-tx,s['pos'][1],s['pos'][2]-tz]} for s in signs if tx<=s['pos'][0]<tx+16 and tz<=s['pos'][2]<tz+16]
            attach_signs(root,nbt.Compound({}),tile_signs)
            name=f'tile_{tx//16}_{tz//16}';path=out/f'data/yuanxian/structure/worldplan/yunshan_v1/{name}.nbt'
            path.parent.mkdir(parents=True,exist_ok=True);nbt.write_gzipped_nbt(root,str(path))
            _,decoded=read_gzipped_nbt(str(path))
            restored={tuple(b['pos']):canonical(state_string(decoded['palette'][b['state']])) for b in decoded['blocks']}
            assert restored=={p:canonical(s) for p,s in cells.items()},f'NBT tile roundtrip {name}'
            for s in tile_signs:
                sign=next(b['nbt'] for b in decoded['blocks'] if b['pos']==s['pos'])
                assert [json.loads(x)['text'] for x in sign['front_text']['messages']]==s['messages']
            tiles.append({'template':'yuanxian:worldplan/yunshan_v1/'+name,'x':tx,'z':tz,'sha256':digest(path.read_bytes())})
    assert len(tiles)==width*depth//256
    report['layout_source_sha256']=digest(layout_path.read_bytes())
    layout_hash=digest(json.dumps({'layout':layout,'sources':report['source_hashes']},sort_keys=True,ensure_ascii=False).encode())
    compiled_layout={'id':layout['id'],'name':layout['name'],'size':layout['size'],'terraces':layout['terraces'],'layout_hash':layout_hash,'tiles':tiles}
    authored['city']['layout']=compiled_layout
    write_json(out/'data/yuanxian/worldplan/frozen_v1.json',authored)
    write_json(out/'data/yuanxian/worldplan/yunshan_v1.json',{'schema':1,**compiled_layout,**report,'scope':'four original source buildings; new placement streets/walls; not the unavailable complete D1 city'})
    preset = cultivation_preset()
    generator = preset['dimensions']['minecraft:overworld']['generator']
    # Intermediate compilation steps feed the current development worldplan.
    v2=json.loads((AUTHORED.parent/'rules_v2.json').read_text())
    assert v2['base']==AUTHORED.name and v2['algorithm']=='yuanxian:worldplan_v2'
    current=copy.deepcopy(authored)
    current['algorithm']=v2['algorithm'];current['ecology']=v2['ecology']
    write_json(out/'data/yuanxian/worldplan/frozen_v2.json',current)
    v3=inherited_rules(3, 1)
    current=copy.deepcopy(authored)
    current['algorithm']=v3['algorithm'];current['ecotone']=v3['ecotone']
    write_json(out/'data/yuanxian/worldplan/frozen_v3.json',current)
    # Earlier stage outputs are build inputs, not packaged compatibility resources.
    from worldplan.district import compile_district, encode_rules
    v4, district, district_report = compile_district(out)
    current=copy.deepcopy(current)
    current['algorithm']=v4['algorithm']
    current['city']={**v4['city'],'layout':district}
    write_json(out/'data/yuanxian/worldplan/frozen_v4.json',current)
    write_json(out/'data/yuanxian/worldplan/yunshan_v4.json',district_report)
    v5=inherited_rules(5, 4)
    current=copy.deepcopy(current)
    current['algorithm']=v5['algorithm']
    current['settlements']=settlement_rules(v5, generate_missing=True)
    write_json(out/'data/yuanxian/worldplan/frozen_v5.json',current)
    v6=json.loads((AUTHORED.parent/'rules_v6.json').read_text())
    assert v6['base']=='rules_v5.json' and v6['algorithm']=='yuanxian:worldplan_v6'
    chapter_path=ROOT/'build/generated/qianzhen_region/resources/data/yuanxian/regiongen/qianzhen_region_v1.json'
    if not chapter_path.is_file():
        subprocess.run([sys.executable,'-m','tools.regiongen.qianzhen_assets'],cwd=ROOT,check=True)
    chapter=json.loads(chapter_path.read_text())
    assert chapter['id']==v6['qianzhen_region']
    current=copy.deepcopy(current)
    current['algorithm']=v6['algorithm']
    current['qianzhen_region']={key:chapter[key] for key in ('id','layout_hash','scene_version','size','height','entry','siting','sites')}
    current['qianzhen_region'].update(resource_sha256=digest(chapter_path.read_bytes()),margin=chapter['terrain']['margin'])
    write_json(out/'data/yuanxian/worldplan/frozen_v6.json',current)
    v7=inherited_rules(7, 5)
    current=copy.deepcopy(current)
    current['algorithm']=v7['algorithm']
    del current['qianzhen_region']
    write_json(out/'data/yuanxian/worldplan/frozen_v7.json',current)
    generator['type']='yuanxian:planned_v7'
    generator['rules']=encode_rules(current)
    write_json(out/'data/yuanxian/worldgen/world_preset/cultivation.json',preset)
    write_json(out/'data/minecraft/tags/worldgen/world_preset/normal.json',{'replace':False,'values':['yuanxian:cultivation']})
    # Language entries aggregate across asset namespaces without replacing the existing mod file.
    write_json(out/'assets/yuanxian_worldplan/lang/zh_cn.json',{'generator.yuanxian.cultivation':'修仙大陆（种子蓝图）'})
    write_json(out/'assets/yuanxian_worldplan/lang/en_us.json',{'generator.yuanxian.cultivation':'Cultivation Continents (Seeded)'})
    report.update({'tiles':len(tiles),'size':layout['size'],'layout_hash':layout_hash,'nbt_roundtrip':True,'actual_game_generation':'not_verified_by_this_offline_generator'})
    report['v4']=district_report
    return report

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', type=Path, default=DEFAULT_OUT)
    modes = parser.add_mutually_exclusive_group()
    modes.add_argument('--check', action='store_true')
    modes.add_argument('--capital-base', type=Path)
    args = parser.parse_args()
    if args.capital_base:
        capital_base(args.capital_base)
        return
    if args.check:
        with tempfile.TemporaryDirectory() as tmp:
            temp=Path(tmp);report=generate(temp)
            expected={p.relative_to(temp):p.read_bytes() for p in temp.rglob('*') if p.is_file()}
            actual={p.relative_to(args.out):p.read_bytes() for p in args.out.rglob('*') if p.is_file()}
            assert expected==actual,'generated worldplan resources are stale or missing; regenerate'
    else:report=generate(args.out)
    write_json(ROOT/'build/worldplan/asset-report.json',report)
    print(json.dumps({k:report[k] for k in ('tiles','size','layout_hash','nbt_roundtrip')},ensure_ascii=False))
if __name__=='__main__':main()
