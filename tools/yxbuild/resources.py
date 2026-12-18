"""按原始资源清单直接读取各生产者的输出，校验后发布独立运行时目录。"""
from __future__ import annotations

import argparse
from pathlib import Path

from tools.runtime_resources.pack import pack

from .catalog import JOBS, RES, ROOT
from .files import digest, encode, inventory, load, publishing, sha, write


def resource_layers(build, expected, owners):
    if owners.keys() != expected.keys():
        missing = sorted(expected.keys() ^ owners.keys())[:10]
        raise ValueError(f'原始资源与归属清单路径不一致：{missing}')
    roots = {name: build / 'generated' / name / 'resources' for name, job in JOBS.items() if job['package']}
    roots['static'] = ROOT / RES
    return {name: (roots[owner], expected[name]) for name, owner in owners.items()}


def assemble(build, reference, db, verify_all, budget):
    raw = build / 'yx/raw'
    expected = load(raw / 'inventory.json')
    layers = resource_layers(build, expected, load(raw / 'owners.json'))
    with publishing(build / 'yx/packed') as out:
        report = pack(raw, layers=layers, output=out / 'resources', cache_path=db,
                      reference_jar=reference, verify_all=verify_all, cache_bytes=budget)
        if report['decoded_now'] + report['verified_by_digest'] != report['logical_files']:
            raise ValueError('逻辑资源没有完整覆盖')
        result = inventory(out / 'resources')
        write(out / 'resource-result.json',
              dict(schema=1, raw=digest(encode(expected)), files=result, reference=sha(reference),
                   logical=report['logical_files'], chunks=report['physical_chunks']))
        write(build / 'reports/runtime-resources.json', report)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('build', type=Path)
    parser.add_argument('jzlib', type=Path)
    parser.add_argument('--cache', type=Path)
    parser.add_argument('--cache-mib', type=int, required=True)
    parser.add_argument('--verify-all', action='store_true')
    args = parser.parse_args()
    assemble(args.build, args.jzlib, args.cache, args.verify_all, args.cache_mib << 20)
