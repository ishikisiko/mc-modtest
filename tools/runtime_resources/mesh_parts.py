"""在同一构建中按 OBJ 属性共享原始文本，顺序表保留注释、面顺序及换行。"""
import io
from itertools import groupby
import struct

from .records import MAX_RECORDS, batches, encode_records

KINDS = {word: i for i, word in enumerate((b'v', b'vt', b'vn', b'f', b'usemtl', b'mtllib', b'#'))}
OTHER = len(KINDS)
ORDER = OTHER + 1
REFERENCE = struct.Struct('>IH')
RUN = struct.Struct('>BI')


def split_mesh(value):
    parts = [bytearray() for _ in range(ORDER + 1)]

    def kind(line):
        return KINDS.get(line.partition(b' ')[0], OTHER)

    for slot, lines in groupby(io.BytesIO(value), kind):
        count = 0
        for line in lines:
            parts[slot].extend(line)
            count += 1
        parts[ORDER].extend(RUN.pack(slot, count))
    return [bytes(part) for part in parts]


def restore(recipe, read_part, expected_size):
    if len(recipe) != (ORDER + 1) * REFERENCE.size:
        raise ValueError('OBJ 分量引用数量错误')
    parts = [read_part(group, index) for group, index in REFERENCE.iter_unpack(recipe)]
    if sum(map(len, parts[:ORDER])) != expected_size:
        raise ValueError('OBJ 分量大小与模型不符')
    streams = [io.BytesIO(value) for value in parts[:ORDER]]
    output = bytearray()
    for slot, count in RUN.iter_unpack(parts[ORDER]):
        if slot >= ORDER or not 0 < count <= expected_size:
            raise ValueError('OBJ 行顺序无效')
        for _ in range(count):
            line = streams[slot].readline()
            if not line:
                raise ValueError('OBJ 行记录截断')
            output.extend(line)
    if len(output) != expected_size:
        raise ValueError('OBJ 行记录不完整')
    return bytes(output)


def pack_meshes(names, directory, cfg, chunk, record, raw_group, split=split_mesh):
    pools = [dict() for _ in range(ORDER + 1)]
    recipes = {}
    literals = []
    for name in names:
        parts = split((directory / name).read_bytes())
        if any(len(part) > cfg['max_file_bytes'] for part in parts):
            literals.append(name)
            continue
        recipes[name] = [pool.setdefault(part, len(pool)) for pool, part in zip(pools, parts)]
    locations = []
    for pool in pools:
        refs = []
        for values in batches(pool, len, cfg['mesh_parts_group_bytes'], MAX_RECORDS):
            group = chunk('mesh_parts', encode_records(values), len(values))
            refs.extend((group, i) for i in range(len(values)))
        locations.append(refs)
    for batch in batches(recipes, lambda _: REFERENCE.size * len(pools), cfg['max_group_bytes'], cfg['files_per_group']):
        records = [b''.join(REFERENCE.pack(*refs[index]) for refs, index in zip(locations, recipes[name]))
                   for name in batch]
        group = chunk('mesh', encode_records(records), len(records))
        for i, name in enumerate(batch):
            record(name, group, i, (directory / name).read_bytes())
    raw_group(literals)
    return len(recipes)
