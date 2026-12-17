"""相对路径清单。构建键、包内数据不包含主机和时间；运行信息另存。"""
from __future__ import annotations

from contextlib import contextmanager
import hashlib
import json
import os
from pathlib import Path
import shutil
import tempfile
import uuid


def digest(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha(path: Path) -> str:
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest() if hasattr(hashlib, 'file_digest') else digest(stream.read())


def encode(value) -> bytes:
    return (json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(',', ':')) + '\n').encode()


def save(path: Path, data: bytes):
    path.parent.mkdir(parents=True, exist_ok=True)
    temp = path.with_name('.' + path.name + '.' + uuid.uuid4().hex)
    try:
        temp.write_bytes(data)
        temp.replace(path)
    finally:
        temp.unlink(missing_ok=True)


def write(path: Path, value):
    save(path, encode(value))


def read(path):
    return Path(path).read_bytes()


def load(path):
    return json.loads(read(path))


def files(root: Path):
    for folder, folders, names in os.walk(root):
        for name in folders + names:
            if (Path(folder) / name).is_symlink():
                raise ValueError(f'产物中不能有符号链接：{folder}/{name}')
        for name in names:
            yield Path(folder) / name


def inventory(root: Path):
    return {path.relative_to(root).as_posix(): sha(path) for path in files(root)}


def difference(expected, actual, limit=10):
    return sorted(k for k in expected.keys() | actual.keys() if expected.get(k) != actual.get(k))[:limit]


def verify(root: Path, manifest='manifest.json'):
    expected = load(root / manifest)
    actual = inventory(root)
    actual.pop(manifest)
    if actual != expected['files']:
        raise ValueError(f'{root} 内容或路径异常：{difference(expected["files"], actual)}')
    return expected


@contextmanager
def publishing(target: Path):
    """Gradle 持有工作区写锁。只在成功时交换目录，原结果在交换失败时仍可恢复。"""
    target.parent.mkdir(parents=True, exist_ok=True)
    backup = target.with_name('.' + target.name + '.previous')
    if backup.exists():
        if target.exists():
            shutil.rmtree(backup)
        else:
            backup.rename(target)
    with tempfile.TemporaryDirectory(dir=target.parent, prefix='.' + target.name + '-') as tmp:
        out = Path(tmp) / 'out'
        out.mkdir()
        yield out
        if target.exists():
            target.rename(backup)
        try:
            out.rename(target)
        except BaseException:
            if backup.exists():
                backup.rename(target)
            raise
        if backup.exists():
            shutil.rmtree(backup)
