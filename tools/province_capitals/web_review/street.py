"""按街坊页表和 NBT 实际占格导出细木作，图集保持游戏像素。"""
import gzip
import io
import struct

import numpy as np
from PIL import Image


BOX = struct.Struct('>6BH')
LETTER = 1 << 9
# 每个构件保存所在格、原始面和材质位、局部包围盒及跨格招牌的四个 UV 端点。
INSTANCE = struct.Struct('<14H')


def export_street(resources, city, cells, out):
    region = city['region_id']
    expected = city.get('coverage', {}).get('streetscape', {}).get('blocks', 0)
    if len(cells) != expected:
        raise ValueError(f'{region} 街坊占格数量不符：{len(cells)} / {expected}')
    if not cells:
        return None
    if max(city['size']) * 64 > 65535:
        raise ValueError(f'{region} 街坊超出网页模型的坐标范围')

    # StreetBlock.address：地标和街坊均以 16 格对齐的城市原点定位。
    packed = resources.read(f'assets/yuanxian/capital_street/{region}.bin.gz')
    data = gzip.decompress(packed)
    magic, count = struct.unpack_from('>4sI', data)
    if magic != b'YXM1' or count != city['coverage']['streetscape']['pages'] * 256:
        raise ValueError(f'{region} 街坊模型与页表不符')
    lengths = np.frombuffer(data, '>u4', count, offset=8)
    pos = 8 + 4 * count
    if np.any(lengths > 65536) or pos + int(lengths.sum()) != len(data):
        raise ValueError(f'{region} 街坊模型长度不符')

    boxes = bytearray()
    for address in np.flatnonzero(lengths):
        if address not in cells:
            raise ValueError(f'{region} 街坊模型在城内没有对应方块：{address}')
        end = pos + int(lengths[address])
        while pos < end:
            if pos + BOX.size > end:
                raise ValueError(f'{region} 街坊构件跨过了格表边界')
            x, y, z, top_x, top_y, top_z, flags = BOX.unpack_from(data, pos)
            if not (x < top_x <= 64 and y < top_y <= 64 and z < top_z <= 64 and (flags & 511) < 256):
                raise ValueError(f'{region} 街坊构件或材质越界：{address}')
            pos += BOX.size
            uv = (0, 0, 0, 0)
            if flags & LETTER:
                if pos + 4 > end:
                    raise ValueError(f'{region} 招牌缺少字面坐标：{address}')
                uv = data[pos:pos + 4]
                pos += 4
            boxes.extend(INSTANCE.pack(*cells[address], flags, x, y, z, top_x, top_y, top_z, *uv))

    pixels = resources.read(f'assets/yuanxian/textures/block/capital_street/{region}.png')
    with Image.open(io.BytesIO(pixels)) as atlas:
        if atlas.size != (640, 640):
            raise ValueError(f'{region} 街坊图集尺寸不符')
        atlas.verify()
    (out / f'{region}.street.png').write_bytes(pixels)
    # 同一街区的构件放在相邻批次，近看一条街时浏览器可以跳过其他街区。
    rows = np.frombuffer(boxes, dtype='<u2').reshape(-1, 14)
    order = np.lexsort((rows[:, 2] // 16, rows[:, 0] // 16))
    (out / f'{region}.street.gz').write_bytes(gzip.compress(rows[order].tobytes(), compresslevel=6, mtime=0))
    return {'cells': len(cells), 'boxes': len(boxes) // INSTANCE.size}
