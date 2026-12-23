"""将拥有者导出的当前资源转为可逐字节恢复的共享几何和分组资源。"""
from __future__ import annotations

import argparse
from collections import Counter, defaultdict
import gzip
import json
import re
import struct
from pathlib import Path
import shutil
import time
import zlib

from . import cache, city_rows, mesh_parts, reference_deflate
from .model import digest, restore_model, valid_path
from .records import MAX_RECORDS, batches, decode_records, encode_records

CONFIG = Path(__file__).with_name('packing.json')
VARIABLE_FIELDS = frozenset(('textures', 'texture', 'uv', 'book_regions'))


def encoded(value):
    return json.dumps(value, ensure_ascii=False, separators=(',', ':')).encode('utf-8')


def factor_model(blob):
    """模板保存精确几何文本；每个实例提供材质绑定和 UV 字面量。"""
    model = json.loads(blob)
    constants = ['']
    parameters = []

    def text(value):
        constants[-1] += value

    def emit(value):
        if isinstance(value, dict):
            text('{')
            for i, (key, item) in enumerate(value.items()):
                if i:
                    text(',')
                text(encoded(key).decode() + ':')
                if key in VARIABLE_FIELDS:
                    parameters.append(encoded(item).decode())
                    constants.append('')
                else:
                    emit(item)
            text('}')
        elif isinstance(value, list):
            text('[')
            for i, item in enumerate(value):
                if i:
                    text(',')
                emit(item)
            text(']')
        else:
            text(encoded(value).decode())

    emit(model)
    constants[-1] += '\n'
    assert restore_model(constants, parameters) == blob, '构件模型必须逐字节恢复'
    return constants, parameters


def png_recompress(blob, level=9):
    """保留所有非 IDAT chunk 和过滤后的像素流，只调整无损压缩。"""
    if not blob.startswith(b'\x89PNG\r\n\x1a\n'):
        raise ValueError('PNG 文件头错误')
    chunks = []
    offset = 8
    while offset < len(blob):
        if offset + 12 > len(blob):
            raise ValueError('PNG chunk 截断')
        size, = struct.unpack_from('>I', blob, offset)
        end = offset + 12 + size
        if end > len(blob):
            raise ValueError('PNG chunk 长度越界')
        kind = blob[offset + 4:offset + 8]
        data = blob[offset + 8:end - 4]
        crc, = struct.unpack_from('>I', blob, end - 4)
        if zlib.crc32(kind + data) & 0xffffffff != crc:
            raise ValueError('PNG CRC 错误')
        chunks.append((kind, data, blob[offset:end]))
        offset = end
    if any(kind in (b'acTL', b'fcTL', b'fdAT') for kind, _, _ in chunks):
        return blob
    filtered = zlib.decompress(b''.join(data for kind, data, _ in chunks if kind == b'IDAT'))
    packed = zlib.compress(filtered, level)
    assert zlib.decompress(packed) == filtered
    fresh = bytearray(blob[:8])
    inserted = False
    for kind, _, original in chunks:
        if kind == b'IDAT':
            if not inserted:
                fresh += struct.pack('>I', len(packed)) + kind + packed
                fresh += struct.pack('>I', zlib.crc32(kind + packed) & 0xffffffff)
                inserted = True
        else:
            fresh += original
    return bytes(fresh) if len(fresh) < len(blob) else blob


class ResourceFiles:
    """以逻辑路径访问各作者的只读目录。分组和直存文件均需核对原始字节。"""
    def __init__(self, layers):
        self.layers = layers

    def __truediv__(self, name):
        return self.layers[name][0] / name

    def size(self, name):
        return (self / name).stat().st_size

    def checksum(self, name, value):
        actual = digest(value)
        expected = self.layers[name][1]
        if expected is not None and actual != expected:
            raise ValueError('打包输入与收集时的字节不一致：' + name)
        return actual


def bank_sizes(inputs, cfg):
    sizes = {}
    for name in cfg['catalogs']:
        value = (inputs / name).read_bytes()
        inputs.checksum(name, value)
        for bank in json.loads(value)['banks']:
            ident = bank['id']
            if ident in sizes:
                raise ValueError('构件组重复：' + ident)
            sizes[ident] = len(bank['profiles'])
    return sizes


def pack(directory, report=None, config_path=CONFIG, reference_jar=None, *, output=None,
         cache_path=None, cache_bytes=1 << 30, verify_all=False, layers=None, split_banks=None):
    cfg = json.loads(config_path.read_text())
    if layers is None:
        layers = {file.relative_to(directory).as_posix(): (directory, None)
                  for file in directory.rglob('*') if file.is_file()}
    elif output is None:
        raise ValueError('多来源资源不能就地打包')
    else:
        for name in layers:
            if '\\' in name or ':' in name or any(part in ('', '.', '..') for part in name.split('/')):
                raise ValueError('原始资源路径无效：' + name)
    if output is not None:
        if output.resolve().is_relative_to(directory.resolve()) or any(output.glob('*')):
            raise ValueError('打包结果必须使用原始树以外的空目录')
        output.mkdir(parents=True, exist_ok=True)
    with cache.store(cache_path, cfg, reference_jar, cache_bytes) as store:
        return _pack(directory, output or directory, report, cfg, reference_jar, store, verify_all, layers, split_banks)


def _pack(directory, output, report, cfg, reference_jar, store, verify_all, layers, split_banks):
    started = time.monotonic()
    if cfg['schema'] != 2 or not valid_path(cfg['root']):
        raise ValueError('资源打包配置错误')
    if (not 1 <= cfg['files_per_group'] < MAX_RECORDS or
            not 13 + cfg['max_file_bytes'] <= cfg['max_group_bytes'] or
            not 0 < cfg['mesh_parts_group_bytes'] <= cfg['max_group_bytes']):
        raise ValueError('资源分组预算无效')
    for key in ('shared_mesh_roots', 'city_structure_roots'):
        if not all(valid_path(path) for path in cfg[key]):
            raise ValueError(f'资源范围路径无效：{key}')
    mesh_roots = tuple(path + '/' for path in cfg['shared_mesh_roots'])
    city_roots = tuple(path + '/' for path in cfg['city_structure_roots'])
    root = cfg['root']
    namespace = cfg['namespace']
    temporary = output / (root + '.tmp')
    if temporary.exists():
        shutil.rmtree(temporary)
    temporary.mkdir(parents=True)
    chunks = []
    entries = []
    templates = []
    template_ids = {}
    template_uses = Counter()
    template_buildings = defaultdict(set)
    recipes = []
    sources = set()
    inputs = ResourceFiles(layers)
    banks = bank_sizes(inputs, cfg) if split_banks is None else split_banks

    def chunk(codec, payload, count):
        if len(payload) > cfg['max_group_bytes']:
            raise ValueError('分组资源超过大小限制')
        number = len(chunks)
        name = f'{number:05d}.{codec}.gz'
        value = store.reuse('gzip:' + codec, cache.fingerprint(payload),
                            lambda: gzip.compress(payload, compresslevel=cfg['compression_level'], mtime=0))
        (temporary / name).write_bytes(value)
        chunks.append([root + '/' + name, codec, len(payload), digest(value), count])
        return number

    def record(name, group, index, value):
        if not valid_path(name) or len(value) > cfg['max_file_bytes'] or name in sources:
            raise ValueError('资源路径、重复或大小错误：' + name)
        sources.add(name)
        entries.append([name, group, index, inputs.checksum(name, value), len(value)])

    def raw_group(names):
        for batch in batches(names, inputs.size, cfg['max_group_bytes'], cfg['files_per_group']):
            values = [(inputs / name).read_bytes() for name in batch]
            group = chunk('bytes', encode_records(values), len(values))
            for i, (name, value) in enumerate(zip(batch, values)):
                record(name, group, i, value)

    def city_group(names):
        values = [(inputs / name).read_bytes() for name in names]
        portable = [name in reproducible_tiles for name in names]
        key = encoded([(name, digest(value), flag) for name, value, flag in zip(names, values, portable)])
        saved = store.lookup('city_rows', key)
        if saved is None:
            rows = city_rows.encode_group(values, portable, cfg['max_file_bytes'], cfg['max_group_bytes'])
        else:
            rows = decode_records(zlib.decompress(saved), cfg['max_file_bytes'])
        if not rows[0]:
            raw_group(names)
            return 0
        if max(map(len, rows)) > cfg['max_file_bytes'] or 9 + sum(4 + len(row) for row in rows) > cfg['max_group_bytes']:
            if len(names) == 1:
                raw_group(names)
                return 0
            half = len(names) // 2
            return city_group(names[:half]) + city_group(names[half:])
        payload = encode_records(rows)
        if saved is None and store.db is not None:
            store.put('city_rows', key, zlib.compress(payload, 1))
        group = chunk('city_rows', payload, len(rows))
        for i, (name, value) in enumerate(zip(names, values), 1):
            record(name, group, i, value)
        return sum(row[:1] == b'R' for row in rows[1:])

    linked_models = []
    for ident, count in sorted(banks.items()):
        names = [f'assets/{namespace}/models/block/{ident}/shape_{i}.json' for i in range(count)]
        for off in range(0, len(names), cfg['models_per_group']):
            batch = names[off:off + cfg['models_per_group']]
            instances = []
            values = [(inputs / name).read_bytes() for name in batch]
            basis = encoded([(name, digest(value)) for name, value in zip(batch, values)])
            factored = store.lookup('model_factors', basis)
            if factored is None:
                models = [factor_model(value) for value in values]
                if store.db is not None:
                    store.put('model_factors', basis, zlib.compress(encoded(models), 1))
            else:
                models = json.loads(zlib.decompress(factored))
            # 模板编号属于本轮完整有序遍历，不能从局部缓存恢复旧编号。
            for constants, parameters in models:
                key = digest(encoded(constants))
                if key not in template_ids:
                    template_ids[key] = len(templates)
                    templates.append(constants)
                template = template_ids[key]
                assert templates[template] == constants, '共享模板摘要冲突'
                instances.append([template, parameters])
                template_uses[template] += 1
                building = 'qianji' if ident.startswith('qianji_') else re.split('_(?:carved|wet)_', ident)[0]
                template_buildings[template].add(building)
            number = chunk('models', encoded(instances), len(instances))
            for i, name in enumerate(batch):
                record(name, number, i, values[i])
        linked = [f'assets/{namespace}/blockstates/{ident}.json', f'assets/{namespace}/models/item/{ident}.json']
        if split_banks is None:
            linked.append(f'data/{namespace}/loot_table/blocks/{ident}.json')
            raw_group(linked)
        else:
            linked_models.extend(linked)

    if split_banks is not None:
        # 专服只加载方块掉落。拆分时不允许它与客户端几何共用压缩组。
        raw_group(linked_models)
        raw_group(sorted(name for name in layers if name.startswith(f'data/{namespace}/loot_table/blocks/')))

    other_models = defaultdict(list)
    nbt_groups = defaultdict(list)
    models = f'assets/{namespace}/models/'
    structures = f'data/{namespace}/structure/'
    extensions = tuple(cfg['client_model_extensions'])
    for name in sorted(layers):
        if name.startswith(models) and name.endswith(extensions) and name not in sources:
            other_models[name.rsplit('/', 1)[0]].append(name)
        if name.startswith(structures) and name.endswith('.nbt'):
            nbt_groups[name.rsplit('/', 1)[0]].append(name)
    meshes = []
    for _, names in sorted(other_models.items()):
        raw = []
        for name in names:
            if name.startswith(mesh_roots) and name.endswith('.obj'):
                meshes.append(name)
            else:
                raw.append(name)
        raw_group(raw)
    def split_mesh(value):
        if store.db is None:
            return mesh_parts.split_mesh(value)
        parts = store.reuse('obj', cache.fingerprint(value),
                            lambda: zlib.compress(encode_records(mesh_parts.split_mesh(value)), 1))
        return decode_records(zlib.decompress(parts), cfg['max_group_bytes'])

    shared_meshes = mesh_parts.pack_meshes(meshes, inputs, cfg, chunk, record, raw_group, split_mesh)

    for off in range(0, len(templates), cfg['templates_per_group']):
        batch = templates[off:off + cfg['templates_per_group']]
        number = chunk('templates', encoded(batch), len(batch))
        recipes.extend([number, i] for i in range(len(batch)))

    eligible = [name for folder, names in sorted(nbt_groups.items()) if (folder + '/').startswith(city_roots) for name in names]
    reproducible_tiles = set()
    unchecked = {}
    by_origin = defaultdict(list)
    for name in eligible:
        key = cache.fingerprint((inputs / name).read_bytes())
        flag = store.lookup('jzlib', key)
        if flag is None:
            unchecked[name] = key
            by_origin[layers[name][0]].append(name)
        elif flag == b'1':
            reproducible_tiles.add(name)
    for origin, names in by_origin.items():
        reproducible_tiles.update(reference_deflate.reproducible(origin, names, cfg['max_group_bytes'], reference_jar))
    for name, key in unchecked.items():
        store.put('jzlib', key, b'1' if name in reproducible_tiles else b'0')
    city_tiles = 0
    for folder, names in sorted(nbt_groups.items()):
        if (folder + '/').startswith(city_roots):
            for batch in batches(names, inputs.size, cfg['max_group_bytes'], cfg['files_per_group']):
                city_tiles += city_group(batch)
        else:
            raw_group(names)

    if len(entries) > cfg['max_entries']:
        raise ValueError('资源清单条目越界')
    limits = {k: cfg[k] for k in ('max_entries', 'max_file_bytes', 'max_group_bytes', 'max_manifest_bytes', 'cache_bytes', 'cache_groups')}
    manifest = dict(schema=cfg['schema'], namespace=namespace, limits=limits, chunks=chunks, templates=recipes, entries=entries)
    blob = encoded(manifest) + b'\n'
    if len(blob) > cfg['max_manifest_bytes']:
        raise ValueError('资源清单体积越界')
    (temporary / 'manifest.json').write_bytes(blob)
    (temporary / 'rules.json').write_bytes(encoded(cfg) + b'\n')
    # 回读落盘的实际分组；与游戏相同，每次只取当前逻辑资源。
    from .read import DirectoryResources
    reader = DirectoryResources(directory, packed_directory=temporary, reference_jar=reference_jar)
    encoded_at = time.monotonic()
    by_group = defaultdict(list)
    for name, group, index, checksum, size in entries:
        by_group[group].append([name, index, checksum, size])
    # 实例证明还绑定了本次模板表或 OBJ 分量表。变化时重验所有相关引用。
    dependencies = {
        'models': digest(encoded([recipes, [(i, c[3]) for i, c in enumerate(chunks) if c[1] == 'templates']])),
        'mesh': digest(encoded([(i, c[3]) for i, c in enumerate(chunks) if c[1] == 'mesh_parts'])),
    }
    restored = 0
    for group, info in enumerate(chunks):
        path, codec, size, checksum, count = info
        if digest((temporary / path.split('/', 1)[1]).read_bytes()) != checksum:
            raise ValueError('写入的分组内容不一致：' + path)
        if group not in by_group:
            continue
        proof = encoded([codec, size, checksum, count, by_group[group], dependencies.get(codec)])
        if not verify_all and store.lookup('verified', proof) == b'1':
            continue
        for name, *_ in by_group[group]:
            if reader.read_packed(name) != (inputs / name).read_bytes():
                raise ValueError('分组资源回读与生成来源不符：' + name)
            restored += 1
        store.put('verified', proof, b'1')
    verified_at = time.monotonic()
    target = output / root
    if target.exists():
        shutil.rmtree(target)
    temporary.rename(target)
    if output == directory:
        # 保留原有独立 CLI 的就地整理语义。Gradle 始终提供另一棵空的输出树。
        for name in sources:
            (directory / name).unlink()
    else:
        for name in layers.keys() - sources:
            dest = output / name
            dest.parent.mkdir(parents=True, exist_ok=True)
            value = (inputs / name).read_bytes()
            inputs.checksum(name, value)
            dest.write_bytes(value)
    pngs = changed_pngs = png_saved = 0
    if cfg['png_recompress']:
        for path in (output / 'assets').rglob('*.png'):
            before = path.read_bytes()
            after = store.reuse('png', cache.fingerprint(before), lambda: png_recompress(before, cfg['compression_level']))
            pngs += 1
            if after != before:
                path.write_bytes(after)
                changed_pngs += 1
                png_saved += len(before) - len(after)
    result = dict(logical_files=len(entries), physical_chunks=len(chunks), model_instances=sum(template_uses.values()),
                  shared_geometry_templates=len(templates), repeated_template_references=sum(v - 1 for v in template_uses.values()),
                  cross_building_templates=sum(len(v) > 1 for v in template_buildings.values()),
                  cross_building_model_instances=sum(template_uses[k] for k, v in template_buildings.items() if len(v) > 1),
                  other_model_resources=sum(len(v) for v in other_models.values()),
                  structures=sum(len(v) for v in nbt_groups.values()), pngs_checked=pngs, pngs_recompressed=changed_pngs,
                  png_raw_bytes_saved=png_saved, manifest_bytes=len(blob), shared_meshes=shared_meshes, literal_meshes=len(meshes) - shared_meshes,
                  city_row_tiles=city_tiles, literal_city_tiles=len(eligible) - city_tiles,
                  verified_bytes=sum(entry[4] for entry in entries),
                  seconds=round(time.monotonic() - started, 3), all_logical_bytes_restored=restored == len(entries),
                  decoded_now=restored, verified_by_digest=len(entries) - restored, reuse=store.report(),
                  encoding_seconds=round(encoded_at - started, 3), readback_seconds=round(verified_at - encoded_at, 3))
    if report:
        report.parent.mkdir(parents=True, exist_ok=True)
        report.write_text(json.dumps(result, ensure_ascii=False, indent=2) + '\n')
    print(json.dumps(result, ensure_ascii=False), flush=True)
    return result


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--input', type=Path, required=True)
    parser.add_argument('--report', type=Path)
    parser.add_argument('--reference-deflater', type=Path)
    parser.add_argument('--output', type=Path)
    parser.add_argument('--cache', type=Path)
    parser.add_argument('--verify-all', action='store_true')
    args = parser.parse_args()
    pack(args.input, args.report, reference_jar=args.reference_deflater, output=args.output,
         cache_path=args.cache, verify_all=args.verify_all)
