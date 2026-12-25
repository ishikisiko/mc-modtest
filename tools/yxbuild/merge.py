"""合并独占层。正常构建只写 build；只有 sync 才会改写指定作者的受管副本。"""
from __future__ import annotations

import argparse
import json
from collections import defaultdict
from fnmatch import fnmatchcase
from pathlib import Path

from tools.language_assets import language_difference
from tools.validate_language_assets import validate

from .catalog import FRAGMENTS, JOBS, RES, ROOT, architecture
from .files import digest, encode, inventory, load, publishing, save, sha, verify, write
from .ownership import REGISTRY, combine, entries, paths, registry_bytes
from .resources import assembly_inputs, indexed_sources, layer_path
from .stage import tracked_name

EXCLUDES = (*('data/yuanxian/' + path for _, path in architecture.SOURCES.values()),
            'data/yuanxian/structure/cultivation_sect_*.nbt',
            'data/yuanxian/settlement_meta/cultivation_sect_*.json',
            'data/yuanxian/function/place/cultivation_sect_*.mcfunction')
NPC_SOURCES = ('assets/yuanxian/npc/*_model.json', 'assets/yuanxian/npc/*_animations.json')
METADATA = 'META-INF/neoforge.mods.toml'


def producer(build, owner, checked=None):
    dest = layer_path(build, owner)
    if checked is None:
        data = verify(dest)
    else:
        manifest = (dest / 'manifest.json').read_bytes()
        if digest(manifest) != checked.get(owner):
            raise ValueError(f'{owner} 在生成层校验后发生变化')
        data = json.loads(manifest)
    if data['owner'] != owner or data['schema'] != 1:
        raise ValueError(f'{owner} 的产物清单无效')
    return dest, data


def check_layers(build, receipt, selected=None):
    """Gradle 对每个生产者的整棵树做输入快照。静态配方改动无需再次回读全部生成文件。"""
    checked = {}
    jobs = JOBS if selected is None else {selected: JOBS[selected]}
    for owner, job in jobs.items():
        if job['package']:
            _, manifest = producer(build, owner)
            checked[owner] = digest(encode(manifest))
    write(receipt, checked)


def assignment(table, name, owner):
    other = table.setdefault(name, owner)
    if other != owner:
        raise ValueError(f'重复资源：{name}，分别来自 {other} 和 {owner}')


def retired_fragments(owner, registry, current):
    for path in registry.get(owner, {}).get('shared', {}):
        if path not in current:
            yield path, {} if '/lang/' in path else {'replace': False, 'values': []}


def check_shared(parts, registry):
    for owner in FRAGMENTS:
        present = {name for name, delta in parts.items() if owner in delta}
        for path, empty in retired_fragments(owner, registry, present):
            parts[path][owner] = empty
    for path, contributions in parts.items():
        original = (ROOT / path).read_text()
        merged = combine(path, original, contributions, registry)
        if original != merged:
            diff = language_difference(original, merged) if '/lang/' in path else '标签成员改变'
            raise ValueError(f'{path} 与 {list(contributions)} 不一致：{diff}')


def claim_files(owner, folder, info, shared):
    for item in info['tracked']:
        path = tracked_name(item)
        if item.startswith('fragments/'):
            if owner in FRAGMENTS:
                shared[path][owner] = load(folder / item)
            elif (ROOT / path).read_bytes() != (folder / item).read_bytes():
                raise ValueError(f'{owner} 与共享文件不一致：{path}')
        elif item.startswith('tracked/') or owner == 'brand':
            if not (ROOT / path).is_file() or (ROOT / path).read_bytes() != (folder / item).read_bytes():
                raise ValueError(f'{path} 需要同步：./gradlew yxSyncGenerated -PyxOwner={owner}')


def port_layout(port):
    """城镇来源摘要随本次施工更新。路面、净宽、出口位置和作者配置仍须逐项相符。"""
    layout = port.copy()
    del layout['city_sha256'], layout['gate_source_templates']
    return layout


def road_layout(table):
    return {**table, 'ports': [port_layout(port) for port in table['ports']]}


def merge(build, checked=None, static=None):
    registry = load(REGISTRY)
    shared = defaultdict(dict)
    claimed, authors, checksums, inputs = {}, {}, {}, {}
    if static is None:
        static = inventory(ROOT / RES)
    indexed = [RES + name for name in static]
    errors = validate(baseline=build / 'language-assets/before-generation.json')
    if errors:
        raise ValueError('\n'.join(errors))
    for owner, job in JOBS.items():
        if not job['package']:
            continue
        folder, info = producer(build, owner, checked)
        inputs[owner] = info['key']
        if job['tracked']:
            claim_files(owner, folder, info, shared)
            for path in paths(owner, registry, ROOT, indexed=indexed):
                if path.startswith(RES):
                    assignment(claimed, path[len(RES):], owner)
        for path in info['files']:
            if not path.startswith('resources/'):
                continue
            name = path[len('resources/'):]
            if any(fnmatchcase(name, pat) for pat in EXCLUDES):
                continue
            assignment(authors, name, owner)
            checksums[name] = info['files'][path]
    check_shared(shared, registry)
    for name, checksum in static.items():
        if name == METADATA or any(fnmatchcase(name, pat) for pat in NPC_SOURCES):
            continue
        if name in claimed:
            if name in authors and authors[name] != claimed[name]:
                raise ValueError(f'{name} 属于 {claimed[name]}，不能由 {authors[name]} 覆盖')
            continue
        assignment(authors, name, 'static')
        checksums[name] = checksum
    # 端口由最终城市生成。保留显式同步入口，区分跨平台 NBT 字节引用变化和实际门洞变化。
    port = 'data/yuanxian/roads/prototype.json'
    owner = authors[port]
    origin = ROOT / RES if owner == 'static' else layer_path(build, owner) / 'resources'
    actual = load(origin / port)
    tracked = load(ROOT / RES / port)
    if actual != tracked:
        if road_layout(actual) != road_layout(tracked):
            raise ValueError('官道源或门洞已改变，请运行 ./gradlew yxSyncGenerated -PyxOwner=roads')
        print('官道端口的城市或模板来源已更新，已采用本次施工结果。')
    # 作者目录在这个构建中只读。记录逻辑路径、来源和原始字节摘要，
    # 换工作区后重新定位来源，不为改一张图重写并缓存整棵原始资源树。
    with publishing(build / 'yx/raw') as out:
        encoded = assembly_inputs(build, out, authors, checksums)
        write(out / 'inventory.json', checksums)
        write(out / 'owners.json', authors)
        write(out / 'resource-inputs.json', dict(schema=1, owners=inputs, raw=digest(encode(checksums)), encoded=encoded))
        print(f'原始资源清单：{len(checksums)} 项，{len(inputs)} 个生产任务')


def sync(build, owner):
    if owner not in JOBS or not JOBS[owner]['tracked']:
        raise ValueError('请选择会写入受管副本的所有者：' + ', '.join(o for o, j in JOBS.items() if j['tracked']))
    folder, info = producer(build, owner)
    registry = load(REGISTRY)
    original = set(paths(owner, registry, ROOT))
    new = {}
    for item in info['tracked']:
        path = tracked_name(item)
        output = folder / item
        if item.startswith('fragments/') and owner in FRAGMENTS:
            previous = (ROOT / path).read_text() if (ROOT / path).exists() else '{"replace":false,"values":[]}'
            new[path] = combine(path, previous, {owner: load(output)}, registry).encode()
        elif not (ROOT / path).is_file() or sha(ROOT / path) != info['files'][item]:
            if not item.startswith('fragments/') and path not in original and (ROOT / path).exists():
                raise ValueError(f'{owner} 无权覆盖未登记文件：{path}')
            new[path] = output.read_bytes()
    current = {tracked_name(p) for p in info['tracked']}
    for path, empty in retired_fragments(owner, registry, current):
        new[path] = combine(path, (ROOT / path).read_text(), {owner: empty}, registry).encode()
    for path in original - current:
        if (ROOT / path).is_file():
            new[path] = None
    registry[owner] = entries(owner, folder, info)
    new[REGISTRY.relative_to(ROOT).as_posix()] = registry_bytes(registry)
    changes = {}
    for name, data in new.items():
        path = ROOT / name
        if not path.resolve().is_relative_to(ROOT) or path.is_symlink():
            raise ValueError(f'不能同步外部文件：{name}')
        old = path.read_bytes() if path.is_file() else None
        if old != data:
            changes[path] = old, data
    applied = []
    try:
        for path, (old, data) in changes.items():
            if (path.read_bytes() if path.is_file() else None) != old:
                raise RuntimeError(f'同步期间文件变化：{path}')
            applied.append(path)
            if data is None:
                path.unlink()
            else:
                save(path, data)
            action = 'D' if data is None else 'A' if old is None else 'M'
            print(action, path.relative_to(ROOT))
    except BaseException:
        for path in reversed(applied):
            old = changes[path][0]
            if old is None:
                path.unlink(missing_ok=True)
            else:
                save(path, old)
        raise
    print(f'{owner} 同步完成：{len(changes)} 项')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('build', type=Path)
    parser.add_argument('--sync')
    parser.add_argument('--verify')
    parser.add_argument('--check-layers', type=Path)
    parser.add_argument('--owner', choices=JOBS)
    parser.add_argument('--checked-layers', type=Path)
    parser.add_argument('--indexed', action='store_true')
    args = parser.parse_args()
    if args.check_layers:
        check_layers(args.build, args.check_layers, args.owner)
    elif args.sync:
        sync(args.build, args.sync)
    elif args.verify:
        folder, data = producer(args.build, args.verify)
        if args.verify in ('brand', 'guide'):
            claim_files(args.verify, folder, data, {})
    else:
        merge(args.build, load(args.checked_layers) if args.checked_layers else None,
              indexed_sources(args.build) if args.indexed else None)
