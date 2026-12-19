"""只并发导出各自独占目录的主城，所有导出成功后才交给原聚合器核验。"""
from concurrent.futures import ThreadPoolExecutor
import json
import os
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[2]


def commands(version):
    if version == 'v8':
        exports = [['central/export_game.py'], ['regional/export_game.py']]
        aggregate = ['game/compile.py', '--base-rules', 'build/generated/capital_base/base.json']
        return exports, aggregate

    catalog = json.loads((ROOT / 'blueprints/province_capitals/catalog.json').read_bytes())
    regions = [city['region_id'] for city in catalog['capitals']]
    if len(set(regions)) != len(regions) or regions.count('zhongzhou') != 1:
        raise ValueError('主城目录重复或缺少中州')
    if version == 'v9':
        # 中州沿用 V8。七个导出器各自写自己的预览索引，预览不进入资源目录。
        exports = [['regional/v2/export_game.py', '--regions', region,
                    '--preview-out', 'out/preview/v9/' + region] for region in regions if region != 'zhongzhou']
        return exports, ['game/compile_v9.py']
    if version == 'v10':
        return [['environment_v3/export_game.py', '--regions', region] for region in regions], ['game/compile_v10.py']
    raise ValueError(f'未知主城加工阶段：{version}')


def invoke(command):
    script, *options = command
    subprocess.run([sys.executable, ROOT / 'tools/province_capitals' / script, *options], cwd=ROOT, check=True)


def main(version):
    exports, aggregate = commands(version)
    limit = int(os.environ.get('YX_CITY_WORKERS', '1'))
    with ThreadPoolExecutor(max_workers=min(limit, len(exports))) as workers:
        pending = [workers.submit(invoke, command) for command in exports]
        for export in pending:
            export.result()
    invoke([*aggregate, '--aggregate-only'])


if __name__ == '__main__':
    main(sys.argv[1])
