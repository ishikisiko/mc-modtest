"""按原始资源清单直接读取各生产者的输出，校验后发布独立运行时目录。"""
from __future__ import annotations

import argparse
import json
import os
from pathlib import Path

from tools.runtime_resources.pack import CONFIG, pack

from .catalog import JOBS, RES, ROOT
from .files import digest, encode, inventory, load, publishing, save, sha, write


def indexed_sources(build):
    folder = build / 'yx/indices'
    models = load(folder / 'Models.json')
    other = load(folder / 'Static.json')
    if not models.keys().isdisjoint(other):
        raise ValueError('静态资源索引中出现重复路径')
    return models | other


def assembly_inputs(folder, owners, hashes):
    """把按原字节交付的资源与需要分组、重压缩或决定分组的文件分开。"""
    config = load(CONFIG)
    assets = 'assets/' + config['namespace'] + '/'
    data = 'data/' + config['namespace'] + '/'
    groups = (assets + 'models/', assets + 'blockstates/', data + 'structure/', data + 'loot_table/blocks/')
    catalogs = set(config['catalogs'])
    encoded, plain = {}, {}
    for path, checksum in hashes.items():
        needs_pack = path.startswith(groups) or path in catalogs or path.endswith('.png')
        target = encoded if needs_pack else plain
        target[path] = [owners[path], checksum]
    payload = encode(encoded)
    save(folder / 'encoded.json', payload)
    write(folder / 'plain.json', plain)
    return digest(payload)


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


def assemble(build, reference, db, verify_all, budget):
    raw = build / 'yx/raw'
    plan = raw / 'encoded.json'
    layers = planned_layers(build, load(plan))
    with publishing(build / 'yx/packed') as out:
        report = pack(raw, layers=layers, output=out / 'resources', cache_path=db,
                      reference_jar=reference, verify_all=verify_all, cache_bytes=budget)
        if report['decoded_now'] + report['verified_by_digest'] != report['logical_files']:
            raise ValueError('逻辑资源没有完整覆盖')
        result = inventory(out / 'resources')
        write(out / 'resource-result.json',
              dict(schema=1, encoded=sha(plan), files=result, reference=sha(reference),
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
    parser.add_argument('--cache', type=Path)
    parser.add_argument('--cache-mib', type=int, default=1024)
    parser.add_argument('--verify-all', action='store_true')
    args = parser.parse_args()
    if args.plain:
        copy_plain(args.build)
    elif args.jzlib:
        assemble(args.build, args.jzlib, args.cache, args.verify_all, args.cache_mib << 20)
    else:
        parser.error('编码共享资源需要指定 jzlib')
