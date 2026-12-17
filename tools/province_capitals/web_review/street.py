"""按街坊页表和 NBT 实际占格导出细木作，图集保持游戏像素。"""
import gzip
import io
import struct

import numpy as np
from PIL import Image

from province_capitals.renovation.street_details import UNIT, VERTEX, newell


BOX = struct.Struct('>6BH')
LETTER = 1 << 9
# 每个构件保存所在格、原始面和材质位、局部包围盒及跨格招牌的四个 UV 端点。
INSTANCE = struct.Struct('<14H')
# 斜面直接使用 viewer.js 的 position、tileFace、localUV 顶点布局。
CORNER = struct.Struct('<6f')


def record_cell(cells, state, x, y, z, *, x0=0, z0=0):
    """页号按整城坐标索引，近景只平移绘制位置。"""
    page = int(state['Properties']['page'])
    address = page * 256 + (z & 15) * 16 + (x & 15)
    if address in cells:
        raise ValueError(f"{state['Name']} 街坊地址重复：{address}")
    cells[address] = (x-x0, y, z-z0)


def polygon_quads(cell, material, ring):
    """按游戏 StreetModel 的主法向投影贴图，沿扇形拆面，末尾三角形重复最后一点。"""
    normal = newell(ring)
    axis = max(range(3), key=lambda i: abs(normal[i]))
    if not normal[axis]:
        raise ValueError(f'街坊斜面没有面积：{cell}')
    side = axis * 2 + int(normal[axis] > 0)
    scale = UNIT / VERTEX
    vertices = []
    for x, y, z in ring:
        coords = [base*UNIT + value*scale for base, value in zip(cell, (x, y, z))]
        u = z if axis == 0 else x
        v = z if side == 2 else VERTEX-z if side == 3 else y
        # 着色器会统一翻转东面和北面的横坐标。与盒体共用 64 × 255 的 UV 分母。
        vertices.append(CORNER.pack(*coords, material*8+side, u*scale*255, v*scale*255))
    for first in range(1, len(vertices)-1, 2):
        last = min(first+2, len(vertices)-1)
        yield vertices[0] + vertices[first] + vertices[first+1] + vertices[last]


def export_street(resources, city, cells, out, *, crop_name=None):
    region = city['region_id']
    expected = city.get('coverage', {}).get('streetscape', {}).get('blocks', 0)
    if crop_name is None and len(cells) != expected:
        raise ValueError(f'{region} 街坊占格数量不符：{len(cells)} / {expected}')
    if not cells:
        return None
    if max(city['size']) * UNIT > 65535:
        raise ValueError(f'{region} 街坊超出网页模型的坐标范围')

    # StreetBlock.address：地标和街坊均以 16 格对齐的城市原点定位。
    packed = resources.read(f'assets/yuanxian/capital_street/{region}.bin.gz')
    data = gzip.decompress(packed)
    magic, count = struct.unpack_from('>4sI', data)
    if (magic != b'YXM1' or count != city['coverage']['streetscape']['pages'] * 256
            or min(cells) < 0 or max(cells) >= count):
        raise ValueError(f'{region} 街坊模型与页表不符')
    lengths = np.frombuffer(data, '>u4', count, offset=8)
    pos = 8 + 4 * count
    if np.any(lengths > 65536) or pos + int(lengths.sum()) != len(data):
        raise ValueError(f'{region} 街坊模型长度不符')

    boxes, quads = bytearray(), bytearray()
    for address in np.flatnonzero(lengths):
        end = pos + int(lengths[address])
        if address not in cells:
            if crop_name is None:
                raise ValueError(f'{region} 街坊模型在城内没有对应方块：{address}')
            pos = end
            continue
        while pos < end:
            if pos + BOX.size > end:
                raise ValueError(f'{region} 街坊构件跨过了格表边界')
            x, y, z, top_x, top_y, top_z, flags = BOX.unpack_from(data, pos)
            pos += BOX.size
            material = flags & 511
            if material >= 256:
                raise ValueError(f'{region} 街坊材质越界：{address}')
            if flags >> 10 == 0:
                # 面掩码为零时，首字节是顶点数，后跟每点三个 1/192 格的坐标。
                limit = pos + x * 3
                if x < 3 or limit > end or any((y, z, top_x, top_y, top_z, flags & LETTER)):
                    raise ValueError(f'{region} 街坊斜面记录无效：{address}')
                if max(data[pos:limit]) > VERTEX:
                    raise ValueError(f'{region} 街坊斜面超出方块范围：{address}')
                ring = list(struct.iter_unpack('3B', data[pos:limit]))
                for quad in polygon_quads(cells[address], material, ring):
                    quads.extend(quad)
                pos = limit
                continue
            if not (x < top_x <= UNIT and y < top_y <= UNIT and z < top_z <= UNIT):
                raise ValueError(f'{region} 街坊构件越界：{address}')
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
    name = crop_name or region
    (out / f'{name}.street.png').write_bytes(pixels)
    # 同一街区的构件放在相邻批次，近看一条街时浏览器可以跳过其他街区。
    rows = np.frombuffer(boxes, dtype='<u2').reshape(-1, 14)
    order = np.lexsort((rows[:, 2] // 16, rows[:, 0] // 16))
    with gzip.GzipFile(str(out / f'{name}.street.gz'), 'wb', compresslevel=6, mtime=0) as stream:
        stream.write(rows[order].tobytes())
        stream.write(quads)
    return {'cells': len(cells), 'boxes': len(boxes) // INSTANCE.size, 'slantedQuads': len(quads) // (4*CORNER.size)}
