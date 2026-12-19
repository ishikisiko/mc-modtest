"""V11 分城施工和聚合。检查使用游戏的完整身份；计算和来源记录分别失效。"""
from __future__ import annotations

import json
from pathlib import Path
import shutil
import sys

from province_capitals.game import compile_v11 as v11
from province_capitals.game.compile import write

ROOT = v11.ROOT
GENERATED = ROOT / 'build/generated'
RULES = GENERATED / 'capital_rules'
SOURCE = ROOT / 'blueprints/province_capitals/renovation/cities.json'
CITIES = Path('data/yuanxian/capitals/v4')


def read(path):
    return json.loads(path.read_bytes())


def split_rules():
    spec = read(v11.RULES)
    renovation = read(SOURCE)
    roads = read(ROOT / 'config/roads/prototype.json')
    definitions = spec['assets']['cities']
    regions = {d['region_id'] for d in definitions}
    ports = {p['region']: p for p in roads['ports']}
    if (len(regions) != 8 or len(definitions) != 8 or len(roads['ports']) != 8
            or set(renovation) != regions - {'zhongzhou'} or set(ports) != regions):
        raise ValueError('八城设施、改造或门洞绑定缺失或重复')
    for definition in definitions:
        region = definition['region_id']
        target = RULES / region
        # 仅保留 finish_city 实际读取的本城字段。输入仍由正式配置唯一提供。
        local = {'definition': definition, 'renovation': renovation.get(region),
                 'spawn': {'street': {'region': None}},
                 'capital_perimeter_cliffs': [s for s in spec['capital_perimeter_cliffs']
                                              if s['city'] == definition['city_id']]}
        if region == 'lingyue':
            local['lingyue_lower_market_bounds'] = spec['lingyue_lower_market_bounds']
        if region == spec['spawn']['street']['region']:
            local['spawn'] = spec['spawn']
        write(target / 'rules.json', local)
        write(target / 'gate.json', dict(width=roads['width'], clearance=roads['clearance'], port=ports[region],
                                         network={k: roads['network'][k] for k in
                                                  ('gate_source_probe_radius', 'gate_side_search', 'gate_max_step2')}))


def city_dir(region):
    return GENERATED / ('city_' + region) / 'resources'


def merge_tree(source, destination):
    if not source.is_dir():
        raise FileNotFoundError(source)

    def copy(path, target):
        if Path(target).exists():
            raise ValueError(f'重复的城市输出：{target}')
        return shutil.copyfile(path, target)

    shutil.copytree(source, destination, dirs_exist_ok=True, copy_function=copy)


def build_city(region):
    from province_capitals.renovation import runtime
    spec = read(RULES / region / 'rules.json')
    if spec['definition']['region_id'] != region:
        raise ValueError('施工段与城市配置不一致')
    out = city_dir(region)
    merge_tree(GENERATED / 'capital_donors/resources', out)
    if region == 'zhongzhou':
        runtime.stamp_armillary(out)
        runtime.quarters.central(out)
    else:
        # 投影只在该生成器的私有工作区存在。旧导出器的重复改造检查仍然有效。
        if SOURCE.exists():
            raise ValueError('分城施工不得读取其他城的作者配置')
        write(SOURCE, {region: spec['renovation']})
        try:
            runtime.export(out, region, geometry_only=True)
        finally:
            SOURCE.unlink()
    v11.finish_city(out, spec, spec['definition'])
    base = read(v11.V10 / 'data/yuanxian/worldplan/frozen_v10.json')
    ref, summary = v11.old.inspect_city(out, spec['definition'], base['capitals']['life_places_limit'],
                                        accepted_versions=frozenset(('v4',)))
    write(out.parent / 'check.json', summary)
    # 地图像素不依赖来源文本、服务点或 bundle 哈希。
    city = read(out / CITIES / ref['city_id'] / 'city.json')
    write(out.parent / 'map.json', {key: city[key] for key in ('city_id', 'size', 'terrain', 'tiles')})


def world():
    target = GENERATED / 'capital_world'
    # 原版箱表由 yxDungeonLoot 独立生产，不参与建筑列和冻结预设的摘要。
    write(target / 'hashes.json', v11.world_assets(target / 'resources', include_loot=False))


def common():
    from province_capitals.renovation import runtime
    out = GENERATED / 'capital_common/resources'
    runtime.emit_index(out)
    runtime.emit_landmarks(out)


def finalize():
    from province_capitals.renovation import runtime
    config = read(SOURCE)
    out = v11.OUT
    for definition in read(v11.RULES)['assets']['cities']:
        region = definition['region_id']
        folder = city_dir(region)
        merge_tree(folder, out)
        city_file = out / CITIES / definition['city_id'] / 'city.json'
        if read(folder.parent / 'check.json')['raw_city_json_sha256'] != v11.sha(city_file.read_bytes()):
            raise ValueError(f'{region} 的施工检查与城市不匹配')
        if region != 'zhongzhou':
            city = read(city_file)
            recorded = city['renovation_inputs']
            inputs = runtime.identity(region, config[region])
            # 对照实际分发给该任务的片段，不能把不同几何的旧成品换一个来源摘要继续用。
            local = read(RULES / region / 'rules.json')
            expected = dict(inputs)
            # 分城只分配人物编号，共用的衣装和图集由 capital_common 生产。
            expected.pop(runtime.STREET_APPEARANCE)
            text = json.dumps({region: local['renovation']}, ensure_ascii=False, sort_keys=True, indent=2) + '\n'
            expected[str(SOURCE.relative_to(ROOT))] = v11.sha(text.encode())
            if (local['renovation'] != config[region] or recorded != expected
                    or city['source']['inputs'] != expected):
                raise ValueError(f'{region} 的施工依据已变化')
            city['renovation_inputs'] = city['source']['inputs'] = inputs
            write(city_file, city)
    merge_tree(GENERATED / 'capital_common/resources', out)
    merge_tree(GENERATED / 'capital_world/resources', out)
    report = v11.aggregate(out, v11.V10, prepared=True, world=read(GENERATED / 'capital_world/hashes.json'))
    print('V11 冻结：', len(report['cities']), '座城市，', report['total_tiles'], '个切片')


def draw(region):
    from gen_town_maps import draw_map
    folder = city_dir(region)
    draw_map(folder, GENERATED / ('map_' + region) / 'resources', read(folder.parent / 'map.json'))


def maps():
    from gen_town_maps import FROZEN, generate
    target = GENERATED / 'town_maps/resources'
    for ref in read(v11.OUT / FROZEN)['capitals']['bundles']:
        merge_tree(GENERATED / ('map_' + ref['region_id']) / 'resources', target)
    generate(v11.OUT, target, draw=False)


if __name__ == '__main__':
    commands = {'rules': split_rules, 'city': build_city, 'world': world, 'common': common,
                'finalize': finalize, 'draw': draw, 'maps': maps}
    commands[sys.argv[1]](*sys.argv[2:])
