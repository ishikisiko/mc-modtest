"""打包器内部的内容缓存。只存字节和解码证明，不保存上次装配的编号或清单。"""
from __future__ import annotations

from collections import Counter
from contextlib import contextmanager
import hashlib
import json
from pathlib import Path
import sqlite3
import sys
import time
import zlib


def fingerprint(data: bytes):
    return hashlib.sha256(data).digest()


def reader_sources():
    # ZIP 挂载与资源包的生命周期不改变编码。新增读取器默认仍进入字节回读凭据。
    folder = Path(__file__).resolve().parents[2] / 'src/main/java/com/example/yuanxian/resources'
    mounting = {'SharedResourcePack.java', 'BuiltinResources.java', 'ContentBundle.java', 'AppearanceResources.java'}
    return sorted(file for file in folder.glob('*.java') if file.name not in mounting)


def namespace(config, reference):
    here = Path(__file__).parent
    sources = [*here.glob('*.py'), *here.glob('*.java'), *reader_sources()]
    components = [(p.name, hashlib.sha256(p.read_bytes()).hexdigest()) for p in sorted(sources)
                  if not p.name.startswith('test_') and p.name != 'archive.py']
    if reference is not None:
        components.append(('jzlib', hashlib.sha256(Path(reference).read_bytes()).hexdigest()))
    return fingerprint(json.dumps([components, config, list(sys.version_info), zlib.ZLIB_RUNTIME_VERSION],
                                  sort_keys=True).encode())


class GroupStore:
    def __init__(self, db, scope):
        self.db = db
        self.scope = scope
        self.hits = Counter()
        self.misses = Counter()
        self.corrupt = 0
        self.used = set()

    def key(self, family, evidence):
        return fingerprint(self.scope + family.encode() + b'\0' + evidence)

    def lookup(self, family, evidence):
        if self.db is None:
            return None
        key = self.key(family, evidence)
        row = self.db.execute('SELECT checksum, value FROM objects WHERE id=?', (key,)).fetchone()
        if row is not None:
            checksum, value = row
            if checksum == fingerprint(key + value):
                self.hits[family] += 1
                self.used.add(key)
                return value
            self.corrupt += 1
            self.db.execute('DELETE FROM objects WHERE id=?', (key,))
        self.misses[family] += 1
        return None

    def put(self, family, evidence, value):
        if self.db is None:
            return
        key = self.key(family, evidence)
        checksum = fingerprint(key + value)
        self.db.execute('INSERT OR IGNORE INTO objects VALUES(?,?,?,?)', (key, checksum, value, int(time.time())))
        stored, = self.db.execute('SELECT checksum FROM objects WHERE id=?', (key,)).fetchone()
        if stored != checksum:
            raise ValueError(f'{family} 的同一输入生成了两种结果，不能复用：{key.hex()}')
        self.used.add(key)

    def reuse(self, family, evidence, make):
        value = self.lookup(family, evidence)
        if value is None:
            value = make()
            self.put(family, evidence, value)
        return value

    def finish(self, budget):
        if self.db is None:
            return
        # 数据页已含表头与索引，按页估算仍在预算内时，省去逐行改写命中时间和扫描大表。
        pages, = self.db.execute('PRAGMA page_count').fetchone()
        free, = self.db.execute('PRAGMA freelist_count').fetchone()
        size, = self.db.execute('PRAGMA page_size').fetchone()
        if (pages - free) * size <= budget:
            return
        now = int(time.time())
        self.db.executemany('UPDATE objects SET used=? WHERE id=?', ((now, k) for k in self.used))
        total, = self.db.execute('SELECT coalesce(sum(length(value)),0) FROM objects').fetchone()
        if total > budget:
            for key, size in self.db.execute('SELECT id,length(value) FROM objects ORDER BY used').fetchall():
                if total <= budget:
                    break
                if key not in self.used:
                    self.db.execute('DELETE FROM objects WHERE id=?', (key,))
                    total -= size

    def report(self):
        return dict(enabled=self.db is not None, hits=dict(self.hits), misses=dict(self.misses), corrupt=self.corrupt)


def open_db(path):
    path.parent.mkdir(parents=True, exist_ok=True)
    db = sqlite3.connect(path, timeout=1800)
    try:
        db.execute('CREATE TABLE IF NOT EXISTS objects('
                   'id BLOB PRIMARY KEY, checksum BLOB NOT NULL, value BLOB NOT NULL, used INTEGER NOT NULL)')
        # 覆盖整次编码和回读。另一构建等待写锁，并在取得锁后重新读取。
        db.execute('BEGIN IMMEDIATE')
        return db
    except BaseException:
        db.close()
        raise


@contextmanager
def store(path, config, reference, budget, *, scope=None):
    if path is None:
        yield GroupStore(None, b'')
        return
    try:
        db = open_db(path)
    except sqlite3.DatabaseError as exc:
        if getattr(exc, 'sqlite_errorname', '') not in ('SQLITE_NOTADB', 'SQLITE_CORRUPT'):
            raise
        quarantine = path.with_name(path.name + '.invalid-' + str(time.time_ns()))
        path.rename(quarantine)
        print('打包缓存损坏，已保留现场：', quarantine)
        db = open_db(path)
    try:
        cache = GroupStore(db, scope if scope is not None else namespace(config, reference))
        yield cache
        cache.finish(budget)
        db.commit()
    finally:
        db.close()
