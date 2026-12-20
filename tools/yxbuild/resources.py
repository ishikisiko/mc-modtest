"""按原始资源清单直接读取各生产者的输出，校验后发布独立运行时目录。"""
from __future__ import annotations

import argparse
from collections import Counter
import json
import os
from pathlib import Path
import shutil

from tools.runtime_resources.pack import CONFIG, ResourceFiles, bank_sizes, pack

from .catalog import JOBS, RES, ROOT
from .files import digest, encode, inventory, load, publishing, sha, write


def indexed_sources(build):
    folder = build / 'yx/indices'
    models = load(folder / 'Models.json')
    other = load(folder / 'Static.json')
    if not models.keys().isdisjoint(other):
        raise ValueError('静态资源索引中出现重复路径')
    return models | other


def assembly_key(groups, textures):
    return digest(encode(dict(groups=groups, textures=textures)))


def assembly_inputs(build, folder, owners, hashes):
    """分组、无损重压缩、直存各有独立的增量输入。"""
    config = load(CONFIG)
    assets = 'assets/' + config['namespace'] + '/'
    data = 'data/' + config['namespace'] + '/'
    banks = bank_sizes(ResourceFiles(resource_layers(build, hashes, owners)), config)
    write(folder / 'banks.json', banks)
    # 只有构件目录登记的方块状态和掉落与模型共组。普通方块的这两份 JSON 保持直存。
    linked = set(config['catalogs'])
    for ident in banks:
        linked.add(assets + 'blockstates/' + ident + '.json')
        linked.add(data + 'loot_table/blocks/' + ident + '.json')
    models = assets + 'models/'
    extensions = tuple(config['client_model_extensions'])
    structures = data + 'structure/'
    encoded, textures, plain = {}, {}, {}
    for path, checksum in hashes.items():
        if (path in linked or (path.startswith(models) and path.endswith(extensions))
                or (path.startswith(structures) and path.endswith('.nbt'))):
            target = encoded
        elif path.startswith('assets/') and path.endswith('.png'):
            target = textures
        else:
            target = plain
        target[path] = [owners[path], checksum]
    write(folder / 'encoded.json', encoded)
    write(folder / 'textures.json', textures)
    write(folder / 'plain.json', plain)
    return assembly_key(sha(folder / 'encoded.json'), sha(folder / 'textures.json'))


def planned_layers(build, plan):
    return resource_layers(build, {path: row[1] for path, row in plan.items()},
                           {path: row[0] for path, row in plan.items()})


def layer_path(build, owner):
    borrowed = json.loads(os.environ.get('YX_PACKAGED_LAYERS', '{}'))
    return Path(borrowed[owner]) if owner in borrowed else build / 'generated' / owner


def resource_layers(build, expected, owners):
    if owners.keys() != expected.keys():
        missing = sorted(expected.keys() ^ owners.keys())[:10]
        raise ValueError(f'原始资源与归属清单路径不一致：{missing}')
    roots = {name: layer_path(build, name) / 'resources' for name, job in JOBS.items() if job['package']}
    roots['static'] = ROOT / RES
    return {name: (roots[owner], expected[name]) for name, owner in owners.items()}


def assemble(build, reference, db, verify_all, budget, *, textures=False):
    raw = build / 'yx/raw'
    plan = raw / ('textures.json' if textures else 'encoded.json')
    layers = planned_layers(build, load(plan))
    with publishing(build / 'yx/packed' / ('textures' if textures else 'groups')) as out:
        resources = out / 'resources'
        report = pack(raw, layers=layers, output=resources, cache_path=db,
                      reference_jar=reference, verify_all=verify_all, cache_bytes=budget,
                      split_banks={} if textures else None)
        if report['decoded_now'] + report['verified_by_digest'] != report['logical_files']:
            raise ValueError('逻辑资源没有完整覆盖')
        if textures:
            # 与分包版共用无损压缩器。贴图不持有分组，运行时只加载模型和结构的清单。
            if report['physical_chunks'] or report['logical_files']:
                raise ValueError('贴图层中出现了分组资源')
            shutil.rmtree(resources / load(CONFIG)['root'])
        write(out / 'packing.json', dict(plan=sha(plan), files=inventory(resources),
                                         reference=sha(reference), report=report))


def combine(build):
    packed = build / 'yx/packed'
    groups = load(packed / 'groups/packing.json')
    textures = load(packed / 'textures/packing.json')
    if groups['reference'] != textures['reference'] or groups['files'].keys() & textures['files'].keys():
        raise ValueError('分组与贴图使用的压缩库不同或存在重复路径')
    report, images = groups['report'], textures['report']
    for field in ('pngs_checked', 'pngs_recompressed', 'png_raw_bytes_saved'):
        report[field] += images[field]
    report['seconds'] = round(report['seconds'] + images['seconds'], 3)
    for key in ('hits', 'misses'):
        report['reuse'][key] = dict(Counter(report['reuse'][key]) + Counter(images['reuse'][key]))
    report['reuse']['corrupt'] += images['reuse']['corrupt']
    write(packed / 'resource-result.json',
          dict(schema=1, encoded=assembly_key(groups['plan'], textures['plan']),
               files=groups['files'] | textures['files'], reference=groups['reference'],
               logical=report['logical_files'], chunks=report['physical_chunks']))
    write(build / 'reports/runtime-resources.json', report)


def copy_plain(build):
    layers = planned_layers(build, load(build / 'yx/raw/plain.json'))
    with publishing(build / 'yx/plain') as out:
        for name, (source, checksum) in layers.items():
            if '\\' in name or ':' in name or any(part in ('', '.', '..') for part in name.split('/')):
                raise ValueError('原始资源路径无效：' + name)
            value = (source / name).read_bytes()
            if digest(value) != checksum:
                raise ValueError('直存资源与收集时的字节不一致：' + name)
            target = out / name
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(value)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('build', type=Path)
    parser.add_argument('jzlib', type=Path, nargs='?')
    parser.add_argument('--plain', action='store_true')
    parser.add_argument('--textures', action='store_true')
    parser.add_argument('--combine', action='store_true')
    parser.add_argument('--cache', type=Path)
    parser.add_argument('--cache-mib', type=int, default=1024)
    parser.add_argument('--verify-all', action='store_true')
    args = parser.parse_args()
    if args.plain:
        copy_plain(args.build)
    elif args.combine:
        combine(args.build)
    elif args.jzlib:
        assemble(args.build, args.jzlib, args.cache, args.verify_all, args.cache_mib << 20, textures=args.textures)
    else:
        parser.error('编码共享资源需要指定 jzlib')
