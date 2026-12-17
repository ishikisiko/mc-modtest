"""Gradle 的只读原始树 → 独立运行时目录；完整检查后才发布结果和清单。"""
from __future__ import annotations

import argparse
from pathlib import Path

from tools.runtime_resources.pack import pack

from .files import difference, digest, encode, inventory, load, publishing, sha, write


def verify_inventory(root, expected):
    actual = inventory(root)
    if expected != actual:
        raise ValueError(f'{root} 清单不匹配：{difference(expected, actual)}')


def assemble(build, reference, db, verify_all, budget):
    raw = build / 'yx/raw'
    expected = load(raw / 'inventory.json')
    verify_inventory(raw / 'resources', expected)
    with publishing(build / 'yx/packed') as out:
        report = pack(raw / 'resources', output=out / 'resources', cache_path=db,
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
