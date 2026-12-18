"""只施工指定州城，直接查看改稿，或从已有发行包核对上次改稿。"""
from __future__ import annotations

import argparse
from base64 import b64encode
import json
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
import time
from zipfile import Path as ArchivePath, ZipFile

HERE = Path(__file__).resolve().parent
TOOLS = HERE.parents[1]
ROOT = TOOLS.parent
sys.path[:0] = [str(ROOT), str(TOOLS)]

import gen_road_ports as ports
from province_capitals.game import compile_v11 as v11
from province_capitals.game.compile import canonical, identity
from province_capitals.gate_study.fittings import Fittings
from province_capitals.renovation import runtime
from province_capitals.web_review.export import checked, export_city
from runtime_resources.read import DirectoryResources
from tools.yxbuild.files import digest, load, save, sha, write
from tools.yxbuild.merge import port_layout

CONFIG = Path.home() / '.config/yuanxian-town-preview.json'
DONORS = ROOT / 'build/generated/capital_donors/resources'
REPORTS = ROOT / 'reports/city-review'
FROZEN = 'data/yuanxian/worldplan/frozen_v11.json'


def entry(rows, key, name):
    matches = [row for row in rows if row[key] == name]
    if len(matches) != 1:
        raise ValueError(f'{name} 应有一条记录，实际找到 {len(matches)} 条')
    return matches[0]


def road_views(road):
    """同一路径看两头及中段，避免只检查截图框里的局部。"""
    points = road['points']
    if not points:
        raise ValueError('道路缺少中线')
    indices = dict.fromkeys([0, len(points) // 2, len(points) - 1])
    views = []
    for i in indices:
        x, y, z = points[i]
        a, _, b = points[max(0, i-1)]
        u, _, v = points[min(len(points)-1, i+1)]
        name = '中段'
        if i == 0:
            name = '起点'
        elif i == len(points) - 1:
            name = '终点'
        offset = [4, 16, 14] if abs(u-a) >= abs(v-b) else [14, 16, 4]
        views.append(dict(key=f'road-{i}', name=name, point=[x+.5, y+1, z+.5], offset=offset, fov=60))
    steps = [(u-x, h-y, v-z) for (x, y, z), (u, h, v) in zip(points, points[1:])]
    directions = [(dx, dz) for dx, _, dz in steps]
    return views, dict(points=len(points), grade_changes=sum(dy != 0 for _, dy, _ in steps),
                       turns=sum(a != b for a,b in zip(directions, directions[1:])))


def city_path(region):
    return f'data/yuanxian/capitals/v4/capital_{region}/city.json'


def inputs(args):
    config = load(CONFIG) if CONFIG.is_file() else {}
    donors = args.donors
    if donors is None:
        donors = DONORS if (DONORS / city_path(args.region)).is_file() else config.get('donors')
    if not donors or not (Path(donors) / city_path(args.region)).is_file():
        raise ValueError(f'缺少 {args.region} 的改造前底图。用 --donors 指定 yxCapitalDonors 的 resources 目录。')
    source = Path(donors) / city_path(args.region)
    if 'renovation_inputs' in load(source):
        raise ValueError('不能用已改造的成品城代替底图')
    if args.check_only:
        return Path(donors), None, None
    jar = args.jar or config.get('jar')
    vanilla = args.vanilla or config.get('vanilla')
    if not jar or not vanilla or not Path(jar).is_file() or not Path(vanilla).is_file():
        raise ValueError('请用 --jar 和 --vanilla 指定已有的源仙材质参考包和原版客户端包')
    return Path(donors), Path(jar), Path(vanilla)


def inline_view(folder, manifest):
    """复用工作台的查看器，内嵌本城数据，离线打开时不必另起服务。"""
    files = {}
    write(folder / 'manifest.json', manifest)
    for path in folder.iterdir():
        mime = 'image/png' if path.suffix == '.png' else 'application/octet-stream'
        files[path.name] = f'data:{mime};base64,' + b64encode(path.read_bytes()).decode()
    scripts = [f'<script type="application/json" id="local-files">{json.dumps(files)}</script>']
    for path in (TOOLS / 'web/three.min.js', TOOLS / 'web/OrbitControls.js', HERE / 'viewer.js'):
        scripts.append('<script>' + path.read_text().replace('</script', r'<\/script') + '</script>')
    header = (HERE / 'index.html').read_text().split('<script src=', 1)[0]
    return (header + '\n'.join(scripts) + '</html>').encode()


def street_digest(city):
    return digest(canonical([city['roads'], city['access_paths']]))


def render(source, web, ref, jar, vanilla, title, views, targets):
    region = ref['region_id']
    web.mkdir()
    runtime.emit_landmarks(source)
    with ZipFile(jar) as archive, ZipFile(vanilla) as blocks:
        materials = DirectoryResources(ArchivePath(archive))
        info = export_city(DirectoryResources(source), blocks, ref, web, materials=materials,
                           fittings=Fittings(blocks, {}, materials))
    if views:
        info['initialSite'] = views[0]['key']
        info['sights'] = views
    info['review'] = f'本地改稿 · {targets} 个步行目标'
    scope = f'按当前源码施工，方块材质参考 {jar.name}。游戏运行时放置的街灯和实体需在游戏中查看。'
    return inline_view(web, dict(cities={region: info}, title=title, scope=scope))


def review(args, output):
    start = time.monotonic()
    region = args.region
    donors, jar, vanilla = inputs(args)
    spec = load(v11.RULES)
    definition = entry(spec['assets']['cities'], 'region_id', region)
    limit = load(ROOT / 'blueprints/worldplan/rules_v8.json')['planning']['life_places_limit']
    with TemporaryDirectory() as tmp:
        source = Path(tmp) / 'city'
        runtime.export(donors, region, source)
        v11.finish_city(source, spec, definition)
        ref, _ = v11.old.inspect_city(source, definition, limit, accepted_versions={'v4'})
        city = load(source / city_path(region))
        name = city['display_name']
        stats = None
        views = []
        if args.road:
            views, stats = road_views(entry(city['roads'], 'id', args.road))
            name += ' · ' + args.road
        if args.camera:
            eye, point = args.camera[:3], args.camera[3:]
            views.insert(0, dict(key='camera', name='指定机位', point=point,
                                 offset=[a-b for a, b in zip(eye, point)], fov=60))
        config = load(ports.CONFIG)
        gate = ports.sample(ROOT, config, entry(config['ports'], 'region', region), source)
        tracked = entry(load(ports.OUTPUT)['ports'], 'region', region)
        changed = port_layout(gate) != port_layout(tracked)
        targets = city['coverage']['walk_targets']
        print(f'{name}：{targets} 个步行目标，' + ('门洞或出口数据已变，需同步官道' if changed else '本城官道出口未变'),
              flush=True)
        if stats:
            print(f"道路中线：{stats['points']} 个点，{stats['turns']} 次转向，{stats['grade_changes']} 次升降", flush=True)
        built = time.monotonic()
        if args.check_only:
            print(f'单城施工和检查 {built-start:.2f} 秒，未生成预览')
            return
        page = render(source, Path(tmp) / 'view', ref, jar, vanilla, name, views, targets)
        report = dict(region=region, city=ref, walk_targets=targets, road=args.road, stats=stats,
                      streets=street_digest(city), port=port_layout(gate), port_changed=changed,
                      inputs=city['renovation_inputs'], page=digest(page), materials=jar.name,
                      construction_s=round(built-start, 2), total_s=round(time.monotonic()-start, 2))
    save(output / 'index.html', page)
    write(output / 'review.json', report)
    print(f"单城施工和检查 {report['construction_s']} 秒，含预览 {report['total_s']} 秒：{output / 'index.html'}")


def verify(region, output, jar):
    """核对真正打入包内的地形、模板和接路记录，不再执行施工、打包或启动世界。"""
    report = load(output / 'review.json')
    if report['region'] != region or report['page'] != sha(output / 'index.html'):
        raise ValueError('页面与单城检查记录不匹配')
    if report['inputs'] != runtime.identity(region, load(runtime.SOURCE)[region]):
        raise ValueError('改造输入有变化，请重新查看本城改稿')
    with ZipFile(jar) as archive:
        source = DirectoryResources(ArchivePath(archive))
        refs = json.loads(source.read(FROZEN))['capitals']['bundles']
        ref = entry(refs, 'region_id', region)
        if ref != report['city']:
            raise ValueError('包内城市身份与改稿不匹配')
        raw = source.read(city_path(region))
        city = json.loads(raw)
        if digest(canonical(identity(city))) != ref['manifest_sha256'] or street_digest(city) != report['streets']:
            raise ValueError('包内城市或接路与改稿不匹配')
        ground = city['terrain']
        checked(source, 'data/' + ground['resource'].replace(':', '/', 1), ground['sha256'])
        for tile in city['tiles']:
            checked(source, 'data/' + tile['template'].replace(':', '/structure/', 1) + '.nbt', tile['sha256'])
        road = json.loads(source.read('data/yuanxian/roads/prototype.json'))
        gate = entry(road['ports'], 'region', region)
        if port_layout(gate) != report['port'] or gate['city_sha256'] != digest(raw):
            raise ValueError('包内官道出口与本次城市不匹配')
        templates = {tile['template']: tile['sha256'] for tile in city['tiles']}
        if any(templates.get(key) != value for key, value in gate['gate_source_templates'].items()):
            raise ValueError('官道出口引用的城门切片已过期')
    print(f"{region}：{len(city['tiles'])} 个切片、地形、接路和出口与改稿一致。JAR SHA-256：{sha(jar)}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('region', choices=sorted(load(runtime.SOURCE)))
    parser.add_argument('--road', help='按道路名称查看起点、中段和终点')
    parser.add_argument('--camera', nargs=6, type=float, help='城内坐标：相机 x y z，目标 x y z')
    parser.add_argument('--donors', type=Path, help='改造前的设施底图目录')
    parser.add_argument('--jar', type=Path, help='已有的源仙材质参考包')
    parser.add_argument('--vanilla', type=Path, help='原版客户端包')
    parser.add_argument('--check-only', action='store_true', help='只检查施工、步行连通和门洞，不读材质包或生成网页')
    parser.add_argument('--verify-jar', type=Path, help='仅从成品包回读上一次预览的城市')
    args = parser.parse_args()
    output = REPORTS / args.region
    if args.verify_jar and any((args.road, args.camera, args.donors, args.jar, args.vanilla, args.check_only)):
        parser.error('--verify-jar 不重新生成预览，只需指定州域和成品包')
    if args.check_only and any((args.camera, args.jar, args.vanilla)):
        parser.error('--check-only 不需要机位或材质')
    try:
        if args.verify_jar:
            verify(args.region, output, args.verify_jar)
        else:
            review(args, output)
    except (OSError, ValueError) as exc:
        parser.exit(1, f'{exc}\n')


if __name__ == '__main__':
    main()
