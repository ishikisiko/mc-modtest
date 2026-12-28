"""在 V11 冻结前，以终态设施模板组装改造后的州城。"""
import argparse
from hashlib import sha256
import json
import os
from pathlib import Path
from .volume import Volume
from province_capitals.quarters import runtime as quarters
from . import beiyuan, donghuang_market, gate_fittings, lingyue_market, streetscape
from lord_manors import town_materials
from .terrain import base,load_inputs,market_field,place_cliff,DESIGN,SOURCE,ROOT,WORLD_RULES
from .lots import populate
from . import access, approaches, streets, wards
from .defences import draw
from .checks import MARKET_CATALOG, fixture_checks, prepare_stands
from .landmarks import LIGHTS, SCULPTURES, emit as emit_landmarks, stamp_armillary, verify_placed
from .street_details import emit_index
from province_capitals.game.compile import life_inputs,write
from tools.runtime_resources.read import DirectoryResources

STREET_APPEARANCE = 'tools/npcgen/street.py'


def identity(region, cfg, *, geometry_only=False):
    files=[SOURCE,MARKET_CATALOG,LIGHTS,beiyuan.PLAN,beiyuan.FIELD,DESIGN/'donghuang-enclosure.zip',DESIGN/'town-studies.zip',SCULPTURES,DESIGN/'gates/gates.json',ROOT/'tools/province_capitals/vegetation.py',*sorted(Path(__file__).parent.glob('*.py'))]
    from .houses import construction
    files.extend(quarters.sources())
    files.extend(construction.sources(region))
    files.extend(ROOT / 'tools/residence_study' / (name+'.py') for name in
                 ('craft','parcels','plots','reserves','streets','ward',region))
    if region == 'ximo':
        files.append(wards.TREE)
    files.extend((access.RULES, ROOT/'tools/worldplan/decoration.py'))
    files.append(ROOT/'tools/npcgen/street_roles.py')
    if not geometry_only:
        files.append(ROOT/STREET_APPEARANCE)
    files.extend((ROOT/streets.road_surfaces.SOURCE, ROOT/'config/roads/prototype.json'))
    if 'rock_relief' in cfg:
        files.append(WORLD_RULES)
    if region == 'donghuang':
        files.append(Path(__file__).parent/'region_rules/donghuang.py')
    if cfg.get('masonry'):
        files.extend((ROOT/town_materials.SOURCE, ROOT/'tools/lord_manors/town_materials.py'))
    if cfg.get('streetscape'):
        files.extend(streetscape.inputs(region))
    if cfg.get('street_details'):
        files.extend((market_field(region),gate_fittings.FONT))
    return {str(f.relative_to(ROOT)):sha256(f.read_bytes()).hexdigest() for f in files}

def export(out,region,destination=None,*,geometry_only=False,housing=None):
    from .houses import construction
    dst=destination or out
    rel=Path('data/yuanxian/capitals/v4/capital_'+region+'/city.json');c=json.loads((out/rel).read_text())
    cfg=json.loads(SOURCE.read_text())[region]
    inputs=identity(region,cfg,geometry_only=geometry_only)
    if 'renovation_inputs' in c:
        if inputs!=c['renovation_inputs']:raise ValueError('城镇输入已变，需要从完整施工链重新构建')
        return
    w=Volume(out,c,cfg['size'])
    if cfg.get('streetscape'):
        data=streetscape.layout(w,cfg,region)
    elif region=='beiyuan':
        data=beiyuan.layout(w,cfg)
    else:
        data=load_inputs(region)
        base(w,cfg,data,region)
    _,plots=populate(w,cfg,data,region)
    if not cfg.get('streetscape'):
        plan=streets.connect(w,cfg,plots,region)
    models=draw(w,cfg,data,region,plots)
    if cfg.get('streetscape'):
        streetscape.build(w,data,dst,cfg,models)
    else:
        streets.join_after_gates(w,plan)
    if region=='donghuang':
        donghuang_market.dress(w,cfg,dst)
        place_cliff(w,w.cliff,exposed_only=True)
    if region=='lingyue':lingyue_market.dress(w,cfg,dst)
    if region=='beiyuan':beiyuan.dress(w,cfg,data,dst)
    verify_placed(w, region)
    approaches.connect(w)
    items = wards.install(w, dst)
    prepare_stands(w)
    # 旧清单的 size 仍是搬迁前的城界。图纸与导出的切片都使用本城最终尺寸。
    c["size"] = [w.w, w.h, w.d]
    if housing is None:
        housing = DirectoryResources(os.environ.get("YUANXIAN_HOUSING_RESOURCES", ROOT / "build/generated/housing/resources"))
    blocked_steps = construction.install(w, items, housing)
    fixture_checks(w, blocked_steps)
    c['source']={'generator':str(Path(__file__).relative_to(ROOT)),'donor':c['source'],'inputs':inputs}
    c['renovation_inputs']=inputs;c['coverage']['life_places']=len(c['life']['places'])
    life_inputs(c,*cfg['size'],192)
    (dst/rel.parent).mkdir(parents=True,exist_ok=True);w.export(dst)
    write(dst/rel,c)
    print(region, '地块',len(plots),'岗位',len(c['life']['places']),'切片',len(c['tiles']),'城门',c['city_gates'],flush=True)

def integrate(out):
    for region in json.loads(SOURCE.read_text()):export(out,region)
    stamp_armillary(out)
    quarters.central(out)
    emit_index(out)
    emit_landmarks(out)

if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('source',type=Path);p.add_argument('out',type=Path);p.add_argument('region',choices=json.loads(SOURCE.read_text()))
    a=p.parse_args();export(a.source,a.region,a.out)
