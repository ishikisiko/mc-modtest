"""从本机 main 的固定提交发布工作台城镇预览。由用户级定时器调用。"""
import argparse
import fcntl
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory

DESIGN = 'docs/design/provincial-renovation/2026-12-08/'
SOURCE = 'tools/province_capitals/gate_study'
CITY_INPUTS = [
    *('src/main/resources/assets/yuanxian/' + directory for directory in ('blockstates', 'models/block', 'textures/block')),
    'src/main/resources/assets/yuanxian/font/brush.ttf',
    'blueprints/province_capitals/renovation',
    *(DESIGN + file for file in ('gates/gates.json', 'donghuang-enclosure.zip', 'town-studies.zip', 'landmarks.zip')),
]
PATHS = [
    SOURCE, 'tools/province_capitals/renovation', 'tools/province_capitals/web_review',
    'tools/province_capitals/vegetation.py', 'tools/lord_manors/town_materials.py',
    'tools/province_capitals/game', 'tools/province_capitals/blueprint_plan/nbt_entities.py',
    'tools/province_capitals/central/game_models.py', 'tools/buildgen', 'tools/runtime_resources',
    'tools/qianji', 'tools/gen_town_maps.py', 'tools/gen_meridian_figure.py', 'tools/road_port_sources.py',
    'tools/combat_preview/item_model.py','tools/combat_preview/env.py','tools/combat_preview/sheets.py','tools/combat_data.py',
    'tools/json_to_nbt.py', 'tools/release_resources.py', 'tools/web/three.min.js', 'tools/web/OrbitControls.js',
    *CITY_INPUTS,
]


def identify(commit, inputs):
    files = subprocess.check_output(['git', 'ls-tree', '-r', '-z', commit, '--', *PATHS])
    digest = hashlib.sha256(files)
    for kind, root in inputs.items():
        paths = sorted(p for p in root.rglob('*') if p.is_file()) if root.is_dir() else [root]
        for path in paths:
            name = path.relative_to(root) if root.is_dir() else path.name
            with path.open('rb') as handle:
                digest.update(f'{kind}/{name}\0'.encode())
                digest.update(hashlib.file_digest(handle, 'sha256').digest())
    return digest.hexdigest()


def prepare(commit, inputs, public):
    """从固定提交生成可单独验看的版本，尚不切换工作台入口。"""
    key = identify(commit, inputs)
    releases = public / 'town-builds'
    releases.mkdir(exist_ok=True)
    target = releases / key
    if not target.exists():
        with TemporaryDirectory() as source_dir, TemporaryDirectory(dir=releases) as staging:
            source = Path(source_dir)
            site = Path(staging) / 'site'
            archive = source / 'source.tar'
            subprocess.run(['git', 'archive', '--output', archive, commit, '--', 'tools', *CITY_INPUTS], check=True)
            subprocess.run(['tar', '-xf', archive, '-C', source], check=True)
            subprocess.run([sys.executable, source / SOURCE / 'build.py', inputs['donors'],
                            inputs['jar'], inputs['vanilla'], site], cwd=source, check=True)
            for page in ('index.html', 'whole.html'):
                path = site / page
                html = path.read_text().replace('<meta charset="utf-8">', f'<meta charset="utf-8"><base href="/previews/town-builds/{key}/">', 1)
                path.write_text(html)
            meta = json.loads((site / 'study.json').read_text())
            cities = json.loads((site / 'cities.json').read_text())
            release = dict(commit=commit, inputs=key, jar=meta['jar'], sha256=meta['sha256'], regions=list(cities))
            (site / 'release.json').write_text(json.dumps(release))
            if identify(commit, inputs) != key:
                raise RuntimeError("生成期间输入发生变动，下次重新生成")
            site.rename(target)
    if json.loads((target / 'release.json').read_text())['inputs'] != key:
        raise RuntimeError('预览版本与输入摘要不符')
    return target


def publish(inputs, public):
    commit = subprocess.check_output(['git', 'rev-parse', 'refs/heads/main'], text=True).strip()
    target = prepare(commit, inputs, public)
    current = public / 'towns'
    if current.resolve() == target:
        return
    if identify('refs/heads/main', inputs) != target.name:
        raise RuntimeError('发布前生成输入已改变，下次重新生成')
    with TemporaryDirectory(dir=public) as tmp:
        link = Path(tmp) / 'current'
        link.symlink_to(target.relative_to(public))
        os.replace(link, current)
    print('已发布城镇预览', commit, target.name, flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('config', type=Path)
    config = json.loads(parser.parse_args().config.read_text())
    inputs = {k: Path(config[k]).resolve(strict=True) for k in ('donors', 'jar', 'vanilla')}
    public = Path(config['public'])
    public.mkdir(parents=True, exist_ok=True)
    with (public.parent.parent / '.town-preview.lock').open('a') as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        publish(inputs, public)


if __name__ == '__main__':
    main()
