"""从发行包读取资源。客户端资源分装在多个 ZIP 中，单个 JAR 和整包目录使用同一个接口。"""
import hashlib
from pathlib import Path
from zipfile import Path as ArchivePath, ZipFile

from tools.runtime_resources.read import DirectoryResources

PACKED = 'yuanxian_packed/manifest.json'


class ReleaseResources:
    def __init__(self, path):
        path = Path(path)
        files = [path] if path.is_file() else sorted(path.glob('mods/*.jar')) + sorted(path.glob('config/yuanxian/content/*.zip'))
        if not files:
            raise FileNotFoundError(f'{path} 里没有源仙发行包')
        self.name = files[0].name
        total = hashlib.sha256()
        self.owners = {}
        self.packs = []
        self.archives = []
        for file in files:
            with file.open('rb') as handle:
                total.update(hashlib.file_digest(handle, 'sha256').digest())
            archive = ZipFile(file)
            self.archives.append(archive)
            for name in archive.namelist():
                self.owners.setdefault(name, archive)
            if PACKED in archive.namelist():
                self.packs.append(DirectoryResources(ArchivePath(archive)))
        # 单个 JAR 仍记录文件自身的摘要，便于和发布记录核对。
        self.sha256 = hashlib.sha256(path.read_bytes()).hexdigest() if path.is_file() else total.hexdigest()

    def __enter__(self):
        return self

    def __exit__(self, *_):
        for archive in self.archives:
            archive.close()

    def names(self):
        return self.owners.keys() | {name for pack in self.packs for name in pack.entries}

    def read(self, name):
        if name in self.owners:
            return self.owners[name].read(name)
        for pack in self.packs:
            if name in pack.entries:
                return pack.read_packed(name)
        raise FileNotFoundError(name)
