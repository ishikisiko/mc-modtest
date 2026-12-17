"""开发工具可读取生成器目录、当前构建的分组目录或实际发行 JAR。"""
from collections import OrderedDict
import gzip
import json
from pathlib import Path
from zipfile import Path as ArchivePath

from . import city_rows, mesh_parts, reference_deflate
from .model import digest, restore_model, valid_path
from .records import decode_records


class DirectoryResources:
    def __init__(self, root, *, packed_directory=None, reference_jar=None):
        self.reference_jar = reference_jar
        self.root = root if isinstance(root, ArchivePath) else Path(root)
        self.packed = packed_directory if packed_directory is not None else self.root / 'yuanxian_packed'
        path = self.packed / 'manifest.json'
        self.manifest = json.loads(path.read_bytes()) if path.exists() else None
        self.entries = {v[0]: v[1:] for v in self.manifest['entries']} if self.manifest else {}
        self.cache = OrderedDict()
        self.cached_bytes = 0

    def group(self, number):
        if number in self.cache:
            self.cache.move_to_end(number)
            return self.cache[number][1]
        name, codec, size, sha, count = self.manifest['chunks'][number]
        if not valid_path(name) or not name.startswith('yuanxian_packed/'):
            raise ValueError('分组资源路径无效：' + name)
        value = (self.packed / name.split('/', 1)[1]).read_bytes()
        if digest(value) != sha or size > self.manifest['limits']['max_group_bytes']:
            raise ValueError('资源分组摘要或长度错误：' + name)
        raw = gzip.decompress(value)
        if len(raw) != size:
            raise ValueError('资源分组解压长度错误：' + name)
        if codec in ('bytes', 'city_rows', 'mesh', 'mesh_parts'):
            decoded = decode_records(raw, self.manifest['limits']['max_file_bytes'])
        elif codec in ('models', 'templates'):
            decoded = json.loads(raw)
        else:
            raise ValueError('未知资源分组格式：' + codec)
        if len(decoded) != count:
            raise ValueError('资源分组数量错误：' + name)
        self.cache[number] = (size, decoded)
        self.cached_bytes += size
        while self.cached_bytes > self.manifest['limits']['cache_bytes'] or len(self.cache) > self.manifest['limits']['cache_groups']:
            _, (removed, _) = self.cache.popitem(last=False)
            self.cached_bytes -= removed
        return decoded

    def mesh_part(self, group, index):
        if self.manifest['chunks'][group][1] != 'mesh_parts':
            raise ValueError('OBJ 分量引用格式错误')
        return self.group(group)[index]

    def read_packed(self, name):
        if name not in self.entries:
            raise FileNotFoundError(name)
        group, index, sha, size = self.entries[name]
        rows = self.group(group)
        value = rows[index]
        codec = self.manifest['chunks'][group][1]
        if codec == 'models':
            template, parameters = value
            tg, ti = self.manifest['templates'][template]
            value = restore_model(self.group(tg)[ti], parameters)
        elif codec == 'city_rows' and index > 0:
            limit = self.manifest['limits']['max_group_bytes']
            record = value
            value = city_rows.restore(rows[0], record, limit)
            if record[:1] == b'R' and digest(value) != sha:
                value = city_rows.restore(rows[0], record, limit,
                                          lambda raw: reference_deflate.portable_body(raw, limit, self.reference_jar, self.root))
        elif codec == 'mesh':
            value = mesh_parts.restore(value, self.mesh_part, size)
        elif codec != 'bytes':
            raise ValueError('逻辑资源引用了无效分组')
        if len(value) != size or digest(value) != sha:
            raise ValueError('恢复资源摘要或长度错误：' + name)
        return value

    def read(self, name):
        if not valid_path(name):
            raise ValueError('非法逻辑资源路径：' + str(name))
        path = self.root / name
        return path.read_bytes() if path.exists() else self.read_packed(name)
