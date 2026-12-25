#!/usr/bin/env python3
"""当前 V11 默认资源：七府正式重排与现有中州，统一聚合为 v4。"""
from __future__ import annotations
import argparse,base64,copy,gzip,json,shutil,subprocess,sys
from pathlib import Path
from tempfile import TemporaryDirectory
ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT/'tools'))
from province_capitals.game.compile import canonical,sha,write
from province_capitals.game import compile_v10 as old

OUT=ROOT/'build/generated/province_capitals_v11/resources'
V10=ROOT/'build/generated/province_capitals_v10/resources'
V9=ROOT/'build/generated/province_capitals_v9/resources'
LEGACY=ROOT/'build/generated/province_capitals/resources'
RULES=ROOT/'blueprints/worldplan/rules_v11.json'


def apply_spawn_policy(frozen, policy):
    if not isinstance(policy,dict) or set(policy)!={'excluded_regions','street'}:
        raise ValueError('初始城规则必须声明排除地区和出生街道')
    values=policy['excluded_regions']
    profiles={p['id']:p for p in frozen['profiles']}
    if (not isinstance(values,list) or any(not isinstance(v,str) or v not in profiles for v in values)
            or len(set(values))!=len(values)):
        raise ValueError('初始城排除名单包含未知或重复地区')
    if not any(p['role']!='walled' and key not in values for key,p in profiles.items()):
        raise ValueError('初始城排除名单不能移除全部开放地区')
    street=policy['street']
    if (not isinstance(street,dict) or set(street)!={'region','road','local'} or street['region'] not in profiles
            or street['region'] in values or profiles[street['region']]['role']=='walled'
            or not isinstance(street['road'],str) or not street['road'] or not isinstance(street['local'],list)
            or len(street['local'])!=2 or any(type(v) is not int or not 2<=v<=2045 for v in street['local'])):
        raise ValueError('初始城出生街道配置错误')
    frozen['spawn'].update(copy.deepcopy(policy))


def apply_region_progression(frozen, policy):
    if not isinstance(policy,dict) or set(policy)!={'levels'}:
        raise ValueError('州序必须显式声明 levels')
    levels=policy['levels'];profiles={p['id']:p for p in frozen['profiles']}
    if not isinstance(levels,list) or not levels or any(not isinstance(v,list) or not v for v in levels):
        raise ValueError('地区档位必须为非空分组')
    order=[v for level in levels for v in level]
    if (not isinstance(order,list) or any(not isinstance(v,str) for v in order)
            or len(order)!=len(profiles) or len(set(order))!=len(order) or set(order)!=set(profiles)):
        raise ValueError('州序必须完整且不重复地覆盖地区清单')
    if profiles[order[-1]]['role']!='anchor':
        raise ValueError('州序必须以中枢地区结束')
    if len(levels[-1])!=1:raise ValueError('中枢必须独占最终档位')
    tiers=[]
    for level in levels:
        values={frozen['tier_range'][1] if profiles[v]['role']=='anchor' else profiles[v]['tier'] for v in level}
        if len(values)!=1:raise ValueError('并列地区必须使用相同阶位')
        tiers.append(values.pop())
    if any(not 0<b-a<=frozen['tier_step'][1] for a,b in zip(tiers,tiers[1:])):
        raise ValueError('州序阶位必须递增且满足最大阶差')
    frozen['region_progression']=copy.deepcopy(policy)


def apply_surface_relief(frozen, spec):
    # A V11 rebuild may start from a previously generated rules file.
    frozen.pop('settled_ecotone', None)
    frozen['surface_relief'] = copy.deepcopy(spec['surface_relief'])


def write_presets(out, preset, frozen, spec):
    presets = {'cultivation': frozen}
    for size in ('medium', 'small'):
        overrides = copy.deepcopy(spec[f'{size}_map'])
        rules = copy.deepcopy(frozen)
        rules['capitals'].update(ring_min=overrides.pop('ring_min'), ring_max=overrides.pop('ring_max'))
        rules.update(overrides)
        presets[f'cultivation_{size}'] = rules

    generator = preset['dimensions']['minecraft:overworld']['generator']
    generator.pop('plan_hash', None)
    for name, rules in presets.items():
        raw = canonical(rules)
        transport = 'gzip:' + base64.b64encode(gzip.compress(raw, mtime=0)).decode()
        if len(raw) > 4 * 1024 * 1024 or len(transport) > 65000:
            raise ValueError(f'V11 世界预设 {name} 超出冻结规则容量')
        generator['rules'] = transport
        write(out/f'data/yuanxian/worldgen/world_preset/{name}.json', preset)


def sect_references(sect_root, progression):
    catalog=json.loads((sect_root/'data/yuanxian/sect_blueprints/catalog.json').read_text())
    layouts=[];policy=None
    for ref in catalog['layouts']:
        path=sect_root/('data/'+ref['resource'].replace(':','/',1))
        data=path.read_bytes()
        if sha(data)!=ref['sha256']:raise ValueError('宗门正式清单摘要不一致')
        sect=json.loads(data)
        if policy is not None and policy!=sect['worldgen']:raise ValueError('宗门选址规则必须共用一份配置')
        policy=sect['worldgen']
        for key in ('terrain','form'):
            packed=sect_root/('data/'+sect[key]['resource'].replace(':','/',1))
            if sha(packed.read_bytes())!=sect[key]['sha256']:raise ValueError(f'宗门资源摘要不一致 {sect["id"]} {key}')
        layouts.append({'id':sect['id'],'family':ref['family'],'resource':ref['resource'],'blueprint_sha256':ref['sha256']})
    return {**policy,'layouts':layouts,**{key:progression[key] for key in ('entry_states','regional_hubs')}}


def refresh_sect_reference(out, sect_root):
    """Rebind the approved current sect exports without re-exporting cities."""
    path=out/'data/yuanxian/worldplan/frozen_v11.json'
    frozen=json.loads(old.read_bounded(path,4*1024*1024))
    preset=json.loads((out/'data/yuanxian/worldgen/world_preset/cultivation.json').read_text())
    if frozen['algorithm']!='yuanxian:worldplan_v11' or (
        preset['dimensions']['minecraft:overworld']['generator']['type']!='yuanxian:planned_v11'):
        raise ValueError('宗门引用刷新需要当前 V11 预设')
    progression=json.loads((ROOT/'src/main/resources/data/yuanxian/world_sim/rules.json').read_text())['sect_progression']
    current=sect_references(sect_root,progression)
    if [v['id'] for v in current['layouts']] != [v['id'] for v in frozen['sects']['layouts']]:
        raise ValueError('宗门形制清单发生变化，需要完整冻结世界规则')
    frozen['sects']=current
    write_presets(out,preset,frozen,json.loads(RULES.read_text()))
    write(path,frozen)
    index_path=out/'data/yuanxian/capitals/v4/index.json'
    index=json.loads(index_path.read_text())
    index['frozen_rules_sha256']=sha(canonical(frozen))
    write(index_path,index)


def prepare_city_donors(out):
    """把八城都需要的设施放入施工底图，之后各城可以独立取用自己的副本。"""
    from player_economy_sites import place_capital_boards
    place_capital_boards(out)
    sys.path.insert(0,str(ROOT))
    from tools.tianheng.runtime import integrate as place_tianheng
    place_tianheng(out)
    from province_capitals.blueprint_plan.market import integrate as place_market
    place_market(out)


def world_assets(out, *, include_loot=True):
    """与城内施工无关的世界模板。返回值只含冻结规则实际引用的摘要。"""
    from tools.wilderness_landmarks.compile import generate as landmark_templates
    from tools.dungeons.compile import generate as dungeon_templates
    from tools.folded_ridge.compile import compile_assets as compile_folded_ridge
    landmarks = landmark_templates(out)
    dungeons = dungeon_templates(out, include_loot=include_loot)
    lotus = gzip.compress(subprocess.check_output(
        ['node', str(ROOT/'tools/lotus_mountain/compile.cjs')], cwd=ROOT), mtime=0)
    resource = out/'data/yuanxian/worldplan/lotus_mountain.bin.gz'
    resource.parent.mkdir(parents=True, exist_ok=True)
    resource.write_bytes(lotus)
    return {'wilderness_landmarks': landmarks, 'dungeons': dungeons, 'lotus_mountain': sha(lotus),
            'folded_ridge': compile_folded_ridge(out),
            'heaven_stair': sha((out/'data/yuanxian/worldplan/heaven_stair.json').read_bytes())}


def finish_city(out, spec, definition):
    from province_capitals.game.market_support import repair, verify_spawn_street
    from province_capitals.game.capital_perimeter import compile_cliff
    from province_capitals.game.capital_vegetation import compile_columns
    if definition['region_id'] == 'lingyue':
        print('灵岳下市清理失去支撑的装饰格', repair(out, spec['lingyue_lower_market_bounds']), flush=True)
    if definition['region_id'] == spec['spawn']['street']['region']:
        verify_spawn_street(out, spec['spawn']['street'])
    for seam in spec['capital_perimeter_cliffs']:
        if seam['city'] == definition['city_id']:
            print(seam['city'], '成品边缘岩层接续格', compile_cliff(out, seam), flush=True)
    print(definition['city_id'], '开放给群系装饰的列', compile_columns(out, definition), flush=True)


def aggregate(out: Path, source: Path, *, refresh_current=False, prepared=False, world=None):
    if not prepared:
        prepare_city_donors(out)
        from province_capitals.renovation.runtime import integrate as renovate_capitals
        renovate_capitals(out)
    if out.resolve()==source.resolve() and not refresh_current:raise ValueError('V11 不能覆盖 V10 资源')
    spec=json.loads(RULES.read_text());path=source/('data/yuanxian/worldplan/frozen_v11.json' if refresh_current else 'data/yuanxian/worldplan/frozen_v10.json');original=old.read_bounded(path,4*1024*1024);base=json.loads(original)
    if (spec.get('schema'),spec.get('algorithm'),spec.get('base'),base['algorithm'])!=(1,'yuanxian:worldplan_v11','frozen_v10.json','yuanxian:worldplan_v11' if refresh_current else 'yuanxian:worldplan_v10'):raise ValueError('V11 必须继承完整 V10')
    definitions=spec['assets']['cities'];regions={p['id'] for p in base['profiles']}
    if not {s['city'] for s in spec['capital_perimeter_cliffs']} <= {d['city_id'] for d in definitions}:
        raise ValueError('岩层接续规则引用了未知城市')
    if spec['assets']['accepted_versions']!=['v4'] or len(definitions)!=8 or {d['region_id'] for d in definitions}!=regions or len({d['city_id'] for d in definitions})!=8:raise ValueError('V11 必须八城齐全并只使用 v4')
    from province_capitals.quarters.components import combine
    if not refresh_current or not (out/'data/yuanxian/quarters/catalog.json').exists():
        combine(out, regions)
    refs=[];summaries=[]
    for definition in sorted(definitions,key=lambda d:d['city_id']):
        if not prepared:
            finish_city(out, spec, definition)
        ref,summary=old.inspect_city(out,definition,base['capitals']['life_places_limit'],accepted_versions=frozenset(('v4',)))
        refs.append(ref);summaries.append(summary)
    frozen=copy.deepcopy(base);frozen['algorithm']=spec['algorithm'];frozen['capitals']['assets']=spec['assets'];frozen['capitals']['bundles']=refs
    profiles={p.stem:json.loads(p.read_text()) for p in (ROOT/'src/main/resources/data/yuanxian/worldgen/region_profile').glob('*.json')}
    for profile in frozen['profiles']:
        for key in ('tier','qi','danger'):profile[key]=profiles[profile['id']][key]
    from wilderness_habitats.generate import generate as habitat_rules
    habitat=habitat_rules()
    resource=(json.dumps(habitat,ensure_ascii=False,indent=2)+'\n').encode('utf-8')
    frozen['habitats']={'resource_sha256':sha(resource)}
    from tools.regiongen.bay_assets import DEFAULT_OUT as bay_root, MANIFEST as bay_manifest, asset_reference
    frozen['settlements']['asset']=asset_reference(bay_root/bay_manifest)
    if world is None:
        world = world_assets(out)
    for name in ('wilderness_landmarks', 'dungeons'):
        frozen[name] = {'sha256': world[name]}
    for name in ('lotus_mountain', 'folded_ridge', 'heaven_stair'):
        frozen[name] = {**spec[name], 'sha256': world[name]}
    apply_surface_relief(frozen, spec)
    frozen['ecotone']['land_cells'] = spec['land_cells']
    frozen['field_biomes'] = spec['field_biomes']
    from tools.field_encounters.provincial import geography
    frozen['provincial_biomes'] = geography()
    policy=spec.get('topology',{})
    if set(policy)!={'walled_pass_chance'} or policy['walled_pass_chance']!=1.0:raise ValueError('当前八城路网必须开放州序规定的魔域关隘')
    frozen.update(policy)
    apply_region_progression(frozen,spec.get('region_progression'))
    apply_spawn_policy(frozen,spec.get('spawn'))
    sect_root=ROOT/'build/generated/sect_blueprints/resources'
    sim_rules=json.loads((ROOT/'src/main/resources/data/yuanxian/world_sim/rules.json').read_text())
    frozen['sects']=sect_references(sect_root,sim_rules['sect_progression'])
    frozen['sect_placement']=spec['sect_placement']
    frozen['sect_opening']={**spec['sect_opening'],
            **{key:sim_rules['genesis'][key] for key in ('region_qi_exponent','region_crowding')}}
    mine_root=ROOT/'build/generated/starter_mine/resources'
    mine_path=mine_root/'data/yuanxian/starter_mine/layout.json'
    mine_bytes=old.read_bounded(mine_path,2*1024*1024)
    frozen['starter_mine']={'resource':'yuanxian:starter_mine/layout.json','sha256':sha(mine_bytes)}
    preset=json.loads((source/'data/yuanxian/worldgen/world_preset/cultivation.json').read_text());generator=preset['dimensions']['minecraft:overworld']['generator']
    if generator['type']!=('yuanxian:planned_v11' if refresh_current else 'yuanxian:planned_v10'):raise ValueError('前置默认预设不是 V10')
    biomes = [spec['field_biomes'][kind]['biome'] for kind in ('tide', 'wind')]
    biomes.extend(group['biome'] for group in frozen['provincial_biomes']['biomes'])
    biomes.extend(('yuanxian:heaven_stair', 'yuanxian:heaven_stair_foothills'))
    generator.update(type='yuanxian:planned_v11',folded_ridge_biome='yuanxian:folded_ridge',
                     field_biomes={biome: biome for biome in biomes})
    write_presets(out, preset, frozen, spec)
    write(out/'data/yuanxian/worldplan/frozen_v11.json',frozen)
    report={'schema':1,'format':'capital_game_index','algorithm':spec['algorithm'],'cities':summaries,'total_tiles':sum(v['tiles'] for v in summaries),
            'total_bytes':sum(v['bytes'] for v in summaries),'frozen_rules_sha256':sha(canonical(frozen)),'source_rules_sha256':sha(original),
            'status':{'generation':'completed','native':'not_run','owner_appearance':'not_verified'}}
    write(out/'data/yuanxian/capitals/v4/index.json',report)
    return report


def refresh_habitat_reference(out:Path):
    """仅重生成冻结生态资源引用；供未改城市与宗门资源的局部构建复用。"""
    from wilderness_habitats.generate import generate
    path=out/'data/yuanxian/worldplan/frozen_v11.json'
    original=old.read_bounded(path,4*1024*1024);frozen=json.loads(original)
    if frozen['algorithm']!='yuanxian:worldplan_v11':raise ValueError('生态引用刷新需要当前V11冻结规则')
    resource=(json.dumps(generate(),ensure_ascii=False,indent=2)+'\n').encode()
    authored=ROOT/'src/main/resources/data/yuanxian/wilderness/habitats.json'
    if authored.read_bytes()!=resource:raise ValueError('生态资源未由当前作者输入生成')
    before=copy.deepcopy(frozen);frozen['habitats']={'resource_sha256':sha(resource)}
    raw=canonical(frozen)
    preset_path=out/'data/yuanxian/worldgen/world_preset/cultivation.json'
    preset=json.loads(preset_path.read_text());generator=preset['dimensions']['minecraft:overworld']['generator']
    if generator['type']!='yuanxian:planned_v11':raise ValueError('需要当前V11预设')
    write_presets(out, preset, frozen, json.loads(RULES.read_text()))
    write(path,frozen)
    index_path=out/'data/yuanxian/capitals/v4/index.json'
    if index_path.exists():
        index=json.loads(index_path.read_text());index['frozen_rules_sha256']=sha(raw);write(index_path,index)
    return {'operation':'refresh_habitat_reference','before':sha(original),'after':sha(raw),
            'old_habitats':before.get('habitats'),'habitats':frozen['habitats']}


def refresh_surface_policy(out: Path, spec):
    """Regenerate the rules family using an already verified current V11 export."""
    path = out/'data/yuanxian/worldplan/frozen_v11.json'
    preset_path = out/'data/yuanxian/worldgen/world_preset/cultivation.json'
    index_path = out/'data/yuanxian/capitals/v4/index.json'
    frozen = json.loads(old.read_bounded(path, 4*1024*1024))
    preset = json.loads(preset_path.read_bytes())
    index = json.loads(index_path.read_bytes())
    before = sha(canonical(frozen))
    generator = preset['dimensions']['minecraft:overworld']['generator']
    if (frozen['algorithm'] != spec['algorithm'] or generator['type'] != 'yuanxian:planned_v11'
            or index['frozen_rules_sha256'] != before):
        raise ValueError('地表规则刷新需要摘要匹配的 V11 预设和州城索引')
    apply_surface_relief(frozen, spec)
    write_presets(out, preset, frozen, spec)
    write(path, frozen)
    after = sha(canonical(frozen))
    index['frozen_rules_sha256'] = after
    write(index_path, index)
    return {'before': before, 'after': after}


def main():
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--out',type=Path,default=OUT);parser.add_argument('--v10-out',type=Path,default=V10);parser.add_argument('--v9-out',type=Path,default=V9);parser.add_argument('--legacy-out',type=Path,default=LEGACY);parser.add_argument('--skip-base-export',action='store_true');parser.add_argument('--aggregate-only',action='store_true')
    refresh=parser.add_mutually_exclusive_group()
    refresh.add_argument('--refresh-current',action='store_true',help='从当前 V11 导出资源重建冻结规则，不重导出未变城市')
    refresh.add_argument('--refresh-habitat-only',action='store_true',help='仅刷新当前冻结规则的生态资源引用')
    refresh.add_argument('--refresh-surface-only',action='store_true',help='仅重生成当前 V11 地表规则、三档预设和索引摘要')
    a=parser.parse_args()
    if a.refresh_surface_only:print(json.dumps(refresh_surface_policy(a.out,json.loads(RULES.read_text())),ensure_ascii=False));return
    if a.refresh_habitat_only:print(json.dumps(refresh_habitat_reference(a.out),ensure_ascii=False));return
    if not a.aggregate_only and not a.refresh_current:
        if not a.skip_base_export:subprocess.run([sys.executable,str(Path(__file__).with_name('compile_v10.py')),'--out',str(a.v10_out),'--v9-out',str(a.v9_out),'--legacy-out',str(a.legacy_out)],check=True)
        export_cities(a)
    result=aggregate(a.out,a.out if a.refresh_current else a.v10_out,refresh_current=a.refresh_current);print(json.dumps({'V11':'aggregated','cities':len(result['cities']),'tiles':result['total_tiles'],'bytes':result['total_bytes']},ensure_ascii=False))


def _export_layout(region, destination):
    from province_capitals.blueprint_plan.runtime import export
    export(region, destination)


def _export_district(region, donors, destination):
    from province_capitals.inner_neighborhoods.runtime import export_city
    with TemporaryDirectory(prefix=f"capital-{region}-", dir=destination.parent) as folder:
        export_city(donors, destination, region, Path(folder))


def _by_region(workers, operation, regions, *args):
    # 只调度各自拥有城市子目录的写入。八城共用的传送站、索引和校验等全部在汇合后执行。
    from concurrent.futures import ProcessPoolExecutor
    from multiprocessing import get_context
    with ProcessPoolExecutor(max_workers=workers, mp_context=get_context('spawn')) as pool:
        futures = [pool.submit(operation, region, *args) for region in regions]
        for task in futures:
            task.result()


def export_facilities(args, donors, *, workers=1):
    """八城共用设施。独立于最终街坊、门前铺地和分城改造。"""
    from capital_waystones.generate import generate as decorate_waystones
    from housing.town_expansion import integrate as build_pavilion_donors
    from player_estates.runtime_export import integrate as place_estates
    from qianji.runtime_export import integrate as place_qianji

    donors.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run([sys.executable, str(ROOT/'tools/province_capitals/environment_v4/export_game.py'),
                    '--out', str(donors), '--source', str(args.v10_out), '--v9-source', str(args.v9_out),
                    '--legacy-source', str(args.legacy_out), '--regions', 'zhongzhou'], check=True)
    if workers > 1:
        from province_capitals.blueprint_plan.runtime import REGIONS
        _by_region(workers, _export_layout, REGIONS, donors)
    else:
        subprocess.run([sys.executable, str(ROOT/'tools/province_capitals/blueprint_plan/runtime.py'),
                        '--out', str(donors)], check=True)
    place_estates(donors)
    place_qianji(donors)
    # 有些传送亭需要原扩建地形才能施工。最终布局只搬运原设施和亭台。
    geometry = getattr(args, 'housing_geometry', None)
    if geometry is None:
        build_pavilion_donors(donors)
    else:
        build_pavilion_donors(donors, geometry=geometry)
    decorate_waystones(donors)


def export_neighborhoods(donors, out, *, workers=1):
    from province_capitals.inner_neighborhoods import runtime as neighborhood
    # 中州保留环境 V4 和原有设施；其他七城只保留在新街坊坐标中重排后的楼体。
    for relative in ("capitals/v4", "structure/province_capitals/v4"):
        dest = out / "data/yuanxian" / relative
        if dest.exists():
            shutil.rmtree(dest)
        shutil.copytree(donors / "data/yuanxian" / relative / "capital_zhongzhou", dest / "capital_zhongzhou")
    if workers > 1:
        _by_region(workers, _export_district, neighborhood.read(neighborhood.DESIGNS), donors, out)
    else:
        neighborhood.integrate(donors, out)


def export_cities(args):
    args.out.parent.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(prefix="capital-donors-", dir=args.out.parent) as temp:
        donors = Path(temp) / "resources"
        export_facilities(args, donors)
        export_neighborhoods(donors, args.out)


if __name__=='__main__':main()
