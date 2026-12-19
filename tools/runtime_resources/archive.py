"""规范化最终 JAR：按需 ZIP64、DEFLATE 9，保留每个解压后的条目。"""
import argparse
import copy
import hashlib
import json
from pathlib import Path
import tempfile
import zipfile
import zlib

from . import cache
from .pack import CONFIG
from tools.yxbuild.files import sha, write


def deflate(blob, level):
    compressor = zlib.compressobj(level, zlib.DEFLATED, -15)
    return compressor.compress(blob) + compressor.flush()


def deflate_store(path, level, budget=256 << 20):
    scope = f'raw-deflate-v1:{level}:{zlib.ZLIB_RUNTIME_VERSION}'.encode()
    return cache.store(path, None, None, budget, scope=scope)


class Archive(zipfile.ZipFile):
    """只写新的、可定位的 ZIP。复用裸 DEFLATE 流，文件头和中央目录一律按本次归档重建。"""

    def write_deflated(self, item, compressed):
        # 大小和 CRC 来自刚读过的原件；不能从缓存带入文件名、时间、偏移量或权限。
        item.compress_type = zipfile.ZIP_DEFLATED
        item.compress_size = len(compressed)
        item.header_offset = self.fp.tell()
        item.flag_bits = 0
        self.fp.write(item.FileHeader())
        self.fp.write(compressed)
        self.start_dir = self.fp.tell()
        self.filelist.append(item)
        self.NameToInfo[item.filename] = item


def rewrite(path, temporary, level, store, gradle):
    before = {}
    with zipfile.ZipFile(path) as source, Archive(temporary, 'w') as target:
        for info in source.infolist():
            name = info.filename
            if name in before:
                raise ValueError('JAR 存在重复路径：' + name)
            if name.startswith('META-INF/') and name.endswith(('.SF', '.RSA', '.DSA', '.EC')):
                raise ValueError('不能在签名后重写 JAR')
            blob = source.read(info)
            before[name] = hashlib.sha256(blob).digest()
            item = copy.copy(info)
            item.extra = b''
            group = name.startswith('yuanxian_packed/') and name.endswith('.gz')
            if not gradle and not group and info.compress_type != zipfile.ZIP_DEFLATED:
                target.writestr(item, blob, compresslevel=level)
                continue
            if gradle:
                # Gradle 先写 STORED，恢复与原 DEFLATE 归档相同的 ZIP 版本字段。
                item.extract_version = item.create_version = 20
            compressed = store.reuse('deflate', before[name], lambda: deflate(blob, level))
            if group and len(compressed) >= len(blob):
                target.writestr(item, blob, compress_type=zipfile.ZIP_STORED)
            else:
                target.write_deflated(item, compressed)
    with zipfile.ZipFile(temporary) as check:
        if check.namelist() != list(before):
            raise ValueError('JAR 中的条目或顺序改变')
        for name, checksum in before.items():
            # read() 同时校验 CRC，避免在 testzip() 中再解压一遍。
            if hashlib.sha256(check.read(name)).digest() != checksum:
                raise ValueError('JAR 归档后内容不一致：' + name)
    return before


def compact(path, *, cache_path=None, gradle=False, budget=256 << 20, receipt=None):
    level = json.loads(CONFIG.read_text())['compression_level']
    with tempfile.TemporaryDirectory(dir=path.parent) as folder:
        temporary = Path(folder) / path.name
        with deflate_store(cache_path, level, budget) as store:
            verified = rewrite(path, temporary, level, store, gradle)
        old_bytes = path.stat().st_size
        if receipt:
            # 回执绑定刚才逐条解压核对过的整份归档。装配检查还会重新计算成品 SHA-256。
            entries = {k: v.hex() for k, v in verified.items() if not k.endswith('/')}
            write(receipt, dict(sha256=sha(temporary), entries=entries))
        temporary.replace(path)
    print(f'JAR 归档规范化：{old_bytes} → {path.stat().st_size} 字节，{len(verified)} 个条目逐字节保持一致，'
          f'复用 {store.hits["deflate"]} 次压缩')
    return store.report()


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('jar', type=Path)
    parser.add_argument('--cache', type=Path)
    parser.add_argument('--receipt', type=Path)
    parser.add_argument('--gradle', action='store_true')
    args = parser.parse_args()
    compact(args.jar, cache_path=args.cache, gradle=args.gradle, receipt=args.receipt)
