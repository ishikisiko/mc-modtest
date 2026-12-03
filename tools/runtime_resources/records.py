"""二进制记录共用长度和数量边界。"""
import struct

MAX_RECORDS = 4096
HEADER_SIZE = 9


def encode_records(values):
    out = bytearray(b'MVRB' + struct.pack('>BI', 1, len(values)))
    for value in values:
        out.extend(struct.pack('>I', len(value)))
        out.extend(value)
    return bytes(out)


def decode_records(blob, maximum):
    if len(blob) < HEADER_SIZE or blob[:5] != b'MVRB\x01':
        raise ValueError('分组资源格式错误')
    count, = struct.unpack_from('>I', blob, 5)
    if count > MAX_RECORDS:
        raise ValueError('分组记录数量越界')
    offset = HEADER_SIZE
    values = []
    for _ in range(count):
        if offset + 4 > len(blob):
            raise ValueError('分组记录截断')
        size, = struct.unpack_from('>I', blob, offset)
        offset += 4
        if size > maximum or offset + size > len(blob):
            raise ValueError('分组记录大小越界')
        values.append(blob[offset:offset + size])
        offset += size
    if offset != len(blob):
        raise ValueError('分组记录存在尾部数据')
    return values


def batches(items, size_of, target_bytes, max_count):
    batch, total = [], HEADER_SIZE
    for item in items:
        size = 4 + size_of(item)
        if batch and (total + size > target_bytes or len(batch) >= max_count):
            yield batch
            batch, total = [], HEADER_SIZE
        batch.append(item)
        total += size
    if batch:
        yield batch
