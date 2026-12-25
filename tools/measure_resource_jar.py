"""从最终 JAR 的资源索引和 ZIP 条目统计结构共享后的实际包内体积。"""
import argparse
from collections import Counter, defaultdict
import hashlib
import json
from pathlib import Path
from zipfile import ZipFile


def measure(jar):
    with ZipFile(jar) as archive:
        prefix = 'yuanxian_packed/'
        rules = json.loads(archive.read(prefix + 'rules.json'))
        manifest = json.loads(archive.read(prefix + 'manifest.json'))
        city = tuple(root + '/' for root in rules['city_structure_roots'])
        mesh = tuple(root + '/' for root in rules['shared_mesh_roots'])
        references = defaultdict(set)
        for name, group, *_ in manifest['entries']:
            category = 'capital_tiles' if name.startswith(city) else 'equipment_meshes' if name.startswith(mesh) else 'other'
            references[group].add(category)
        physical = {'data/yuanxian/architecture/catalog.json': 'architecture_catalog'}
        for i, (name, codec, *_) in enumerate(manifest['chunks']):
            scopes = references[i]
            if codec == 'mesh_parts':
                physical[name] = 'equipment_meshes'
            elif len(scopes) == 1:
                physical[name] = next(iter(scopes))
            else:
                physical[name] = 'mixed_or_internal_groups'
        catalog = json.loads(archive.read('data/yuanxian/sect_blueprints/catalog.json'))
        for layout in catalog['layouts']:
            name = 'data/' + layout['resource'].replace(':', '/', 1)
            form = json.loads(archive.read(name)).get('form')
            if form:
                physical['data/' + form['resource'].replace(':', '/', 1)] = 'sect_forms'
        physical[prefix + 'manifest.json'] = physical[prefix + 'rules.json'] = 'pack_index_and_rules'

        sizes = Counter()
        for file in archive.infolist():
            if not file.is_dir():
                sizes[physical.get(file.filename, 'other')] += file.compress_size
    total = jar.stat().st_size
    sizes['zip_headers_and_directories'] = total - sum(sizes.values())
    with jar.open('rb') as stream:
        digest = hashlib.sha256()
        for chunk in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(chunk)
    return {'jar': jar.name, 'sha256': digest.hexdigest(), 'jar_bytes': total,
            'logical_resources': len(manifest['entries']), 'physical_bytes_by_category': dict(sorted(sizes.items()))}


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('jar', type=Path)
    parser.add_argument('--out', type=Path)
    args = parser.parse_args()
    result = measure(args.jar)
    text = json.dumps(result, ensure_ascii=False, indent=2)
    if args.out:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(text + '\n', encoding='utf-8')
    print(text)
