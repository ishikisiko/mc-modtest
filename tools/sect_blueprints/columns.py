"""从已验证的宗门竖向分段生成共享柱剖面与按位置索引的基准高度。"""
from io import BytesIO
from itertools import groupby
import struct

ROW = struct.Struct('<5H')
LAYER = struct.Struct('<3H')
HEADER = struct.Struct('<4sHHI')
SHORT = struct.Struct('<H')
MAGIC = b'SEC1'


def encode(rows, width, depth):
    profiles = {(): 0}
    cells = [(0, 0)] * (width * depth)
    for (z, x), column in groupby(ROW.iter_unpack(rows), lambda row: (row[1], row[0])):
        layers = [(bottom, count, material) for _, _, bottom, count, material in column]
        base = layers[0][0]
        profile = tuple((bottom - base, count, material) for bottom, count, material in layers)
        cells[z * width + x] = (profiles.setdefault(profile, len(profiles)), base)

    output = bytearray(HEADER.pack(MAGIC, width, depth, len(profiles)))
    for profile in profiles:
        output.extend(SHORT.pack(len(profile)))
        for layer in profile:
            output.extend(LAYER.pack(*layer))
    index_type = 'H' if len(profiles) <= 65536 else 'I'
    output.extend(struct.pack(f'<{len(cells)}{index_type}', *(ref for ref, _ in cells)))
    output.extend(struct.pack(f'<{len(cells)}H', *(base for _, base in cells)))
    return bytes(output)


def restore(payload):
    stream = BytesIO(payload)
    magic, width, depth, count = HEADER.unpack(stream.read(HEADER.size))
    if magic != MAGIC or not 1 <= count <= width * depth + 1:
        raise ValueError('宗门柱剖面头部无效')
    profiles = []
    for _ in range(count):
        size, = SHORT.unpack(stream.read(SHORT.size))
        profiles.append(tuple(LAYER.iter_unpack(stream.read(size * LAYER.size))))
    cells = width * depth
    index_type = 'H' if count <= 65536 else 'I'
    refs = struct.unpack(f'<{cells}{index_type}', stream.read(cells * struct.calcsize(index_type)))
    bases = struct.unpack(f'<{cells}H', stream.read(cells * SHORT.size))
    if stream.read(1):
        raise ValueError('宗门柱剖面存在尾部数据')
    output = bytearray()
    for cell, (ref, base) in enumerate(zip(refs, bases)):
        z, x = divmod(cell, width)
        for offset, length, material in profiles[ref]:
            output.extend(ROW.pack(x, z, base + offset, length, material))
    return bytes(output)
