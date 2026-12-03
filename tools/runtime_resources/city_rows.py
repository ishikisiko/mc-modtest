"""省城的 16 格横排共用切片本地调色板索引，原生 NBT 的其他标签按原字节保留。"""
import gzip
import io
import struct
import zlib

from tools.buildgen import nbtread

BLOCKS = b'\x09\x00\x06blocks\x0a'
POS = b'\x09\x00\x03pos\x03\x00\x00\x00\x03'
STATE = b'\x03\x00\x05state'
XYZ = struct.Struct('>iii')
INT = struct.Struct('>I')
STRIP = struct.Struct('>16H')
ROW = struct.Struct('>HH')
GZIP_TRAILER = struct.Struct('<II')


def gzip_tile(header, raw, encode_body=None):
    # The owner writes level 9 and an empty filename. Keep the actual header (including time/OS).
    if encode_body is None:
        compressor = zlib.compressobj(9, zlib.DEFLATED, -15)
        body = compressor.compress(raw) + compressor.flush()
    else:
        body = encode_body(raw)
    return header + body + GZIP_TRAILER.pack(zlib.crc32(raw), len(raw))


def framed(raw):
    return INT.pack(len(raw)) + raw


def take_frame(stream):
    size, = INT.unpack(stream.read(INT.size))
    value = stream.read(size)
    if len(value) != size:
        raise ValueError('省城切片字段截断')
    return value


def tile_rows(raw):
    where = raw.find(BLOCKS)
    if where < 0:
        raise ValueError('无标准方块列表')
    offset = where + len(BLOCKS)
    block_count, = INT.unpack_from(raw, offset)
    offset += INT.size
    prefix = raw[:offset]
    extras = io.BytesIO(raw)
    rows, attachments = [], []
    current, last_x, strip = -1, -1, [0] * 16
    for block in range(block_count):
        if not raw.startswith(POS, offset):
            raise ValueError('非标准方块位置')
        offset += len(POS)
        x, y, z = XYZ.unpack_from(raw, offset)
        offset += XYZ.size
        if not (0 <= x < 16 and 0 <= z < 16 and 0 <= y < 4096) or not raw.startswith(STATE, offset):
            raise ValueError('非标准切片坐标或状态')
        offset += len(STATE)
        state, = INT.unpack_from(raw, offset)
        offset += INT.size
        if state >= 65535:
            raise ValueError('切片调色板超出横排格式')
        row = y * 16 + z
        if row != current or x <= last_x:
            if current >= 0:
                rows.append((current, tuple(strip)))
            current, strip = row, [0] * 16
        strip[x] = state + 1  # Zero means that this block position is not written (distinct from explicit air).
        last_x = x
        if raw[offset]:
            extras.seek(offset)
            while kind := extras.read(1)[0]:
                nbtread._read_utf(extras)
                nbtread._read_payload(extras, kind)
            end = extras.tell() - 1
            attachments.append(INT.pack(block) + framed(raw[offset:end]))
            offset = end
        offset += 1
    if current >= 0:
        rows.append((current, tuple(strip)))
    return prefix, raw[offset:], rows, attachments


def encode_group(values, portable, max_file, max_group):
    shapes = {}
    records = []
    for value, reproducible in zip(values, portable, strict=True):
        literal = b'L' + value
        if not reproducible:
            records.append(literal)
            continue
        with gzip.GzipFile(fileobj=io.BytesIO(value)) as stream:
            raw = stream.read(max_group + 1)
        if len(raw) > max_group:
            records.append(literal)
            continue
        # Structurally different future templates (including vanilla tag orderings) retain the original file.
        try:
            prefix, suffix, rows, attachments = tile_rows(raw)
        except (ValueError, IndexError, EOFError, struct.error, RecursionError):
            records.append(literal)
            continue
        new_shapes = {pattern for _, pattern in rows if pattern not in shapes}
        if len(shapes) + len(new_shapes) > min(65536, max_file // STRIP.size):
            records.append(literal)
            continue
        indices = bytearray()
        for row, pattern in rows:
            indices.extend(ROW.pack(row, shapes.setdefault(pattern, len(shapes))))
        record = (b'R' + value[:10] + INT.pack(len(raw)) + framed(prefix) + framed(suffix) +
                  framed(indices) + INT.pack(len(attachments)) + b''.join(attachments))
        records.append(record if len(record) <= max_file else literal)
    return [b''.join(STRIP.pack(*pattern) for pattern in shapes), *records]


def restore(dictionary, record, max_group, encode_body=None):
    if record[:1] == b'L':
        return record[1:]
    if record[:1] != b'R' or len(dictionary) % STRIP.size:
        raise ValueError('省城横排或切片格式无效')
    stream = io.BytesIO(record[1:])
    header = stream.read(10)
    raw_size, = INT.unpack(stream.read(4))
    if raw_size > max_group:
        raise ValueError('省城 NBT 大小越界')
    prefix, suffix, rows = (take_frame(stream) for _ in range(3))
    extra_count, = INT.unpack(stream.read(4))
    extra = {}
    for _ in range(extra_count):
        block, = INT.unpack(stream.read(4))
        extra[block] = take_frame(stream)
    if stream.read(1) or len(extra) != extra_count:
        raise ValueError('省城方块附加数据无效')
    raw = bytearray(prefix)
    ordinal = 0
    for place, ref in ROW.iter_unpack(rows):
        y, z = divmod(place, 16)
        for x, state in enumerate(STRIP.unpack_from(dictionary, ref * STRIP.size)):
            if state:
                raw.extend(POS + XYZ.pack(x, y, z) + STATE + INT.pack(state - 1))
                raw.extend(extra.pop(ordinal, b''))
                raw.append(0)
                ordinal += 1
        if len(raw) > raw_size:
            raise ValueError('省城横排超出切片长度')
    raw.extend(suffix)
    if extra or ordinal != INT.unpack(prefix[-4:])[0] or len(raw) != raw_size:
        raise ValueError('省城切片方块数或长度无效')
    return gzip_tile(header, raw, encode_body)
