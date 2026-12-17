"""先从完整城门和地形找出所有可能搜索到的列，再对该窗口运行正式采样器。"""
from __future__ import annotations

import gzip
import json
from pathlib import Path
import shutil
import sys

import gen_road_ports as ports
from province_capitals.game.compile import resource_file, sha, write

ROOT = ports.ROOT
GENERATED = ROOT / 'build/generated'


def directory(region):
    return GENERATED / ('gate_window_' + region)


def json_file(path):
    return json.loads(path.read_bytes())


def footprint(region):
    config = json_file(GENERATED / 'capital_rules' / region / 'gate.json')
    source = GENERATED / ('city_' + region) / 'resources'
    manifest = Path(f'data/yuanxian/capitals/v4/capital_{region}/city.json')
    city = json_file(source / manifest)
    binding = config['port']
    _, _, _, facing, width, (w, _, d), x, z = ports.gate(ROOT, config, binding, city)
    radius = config['network']['gate_side_search'] + width // 2
    if facing in ('north', 'south'):
        left, right = max(0, x - radius), min(w, x + radius + 1)
        front, back = (0, z + 1) if facing == 'north' else (z, d)
    else:
        left, right = (0, x + 1) if facing == 'west' else (x, w)
        front, back = max(0, z - radius), min(d, z + radius + 1)
    target = directory(region)
    terrain = city['terrain']['resource']
    raw = resource_file(source, terrain).read_bytes()
    if sha(raw) != city['terrain']['sha256']:
        raise ValueError('城门地形摘要不匹配：' + region)
    heights = gzip.decompress(raw)
    if len(heights) != w * d * 2:
        raise ValueError('城门地形尺寸不匹配：' + region)
    selected = bytearray(len(heights))
    for row in range(front, back):
        a, b = 2 * (w * row + left), 2 * (w * row + right)
        selected[a:b] = heights[a:b]
    blob = gzip.compress(selected, mtime=0)
    dest = resource_file(target, terrain)
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_bytes(blob)
    entries = []
    for tile in city['tiles']:
        if (tile['x'] < right and tile['x'] + 16 > left and tile['z'] < back and tile['z'] + 16 > front):
            path = resource_file(source, tile['template'], template=True)
            output = target / path.relative_to(source)
            output.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(path, output)
            entries.append(tile)
    gate = dict(city_id=city['city_id'], size=city['size'], tiles=entries,
                terrain={'resource': terrain, 'sha256': sha(blob)})
    blueprint = city.get('blueprint', {})
    if 'public_passages' in blueprint:
        gate['blueprint'] = {key: blueprint[key] for key in ('public_passages', 'layout')}
    else:
        gate['qianji'] = {'source_dimensions': city.get('qianji', {}).get('source_dimensions', city['size'])}
    write(target / manifest, gate)
    write(target / 'request.json', config)


def sample(region):
    root = directory(region)
    config = json_file(root / 'request.json')
    entry = ports.sample(ROOT, config, config['port'], root)
    entry['city_sha256'] = None  # 在八城聚合后用最终文件补上，不能写入投影文件的摘要。
    target = GENERATED / ('gate_' + region) / 'port.json'
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(entry, ensure_ascii=False))


def merge():
    samples = {}
    for binding in json_file(ports.CONFIG)['ports']:
        region = binding['region']
        samples[region] = json_file(GENERATED / ('gate_' + region) / 'port.json')
    ports.OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    ports.OUTPUT.write_text(ports.generate(samples=samples))
    for path, contents in ports.assets().items():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(contents)


if __name__ == '__main__':
    {'window': footprint, 'sample': sample, 'merge': merge}[sys.argv[1]](*sys.argv[2:])
