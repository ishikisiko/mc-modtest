"""装配可直接放入游戏目录的文件；发布核对会分别解码完整 JAR 和每个分包。"""
from __future__ import annotations

import argparse
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path
import re
import shutil
import struct
import subprocess
import zipfile

from tools.runtime_resources.read import DirectoryResources
from .content import CLIENT, MARKER, PARTS, archive
from .files import difference, digest, encode, load, publishing, sha, write

CONTENT = Path('config/yuanxian/content')
ROOT = Path(__file__).resolve().parents[2]
RECEIPT = Path('reports/yx/bundle-source.json')
BUILTIN = re.compile(r'/?((?:assets|data)/yuanxian/[^\x01]*)')
# 常量池各类条目在标签之后的字节数，UTF-8 文本另按长度读取。
CONSTANTS = {3: 4, 4: 4, 5: 8, 6: 8, 7: 2, 8: 2, 9: 4, 10: 4, 11: 4, 12: 4, 15: 3, 16: 2, 17: 4, 18: 4, 19: 2, 20: 2}
# 这个类用 SimResources 列出外置词条，类路径目录只供离线计算使用。
EXTERNAL = {('com/example/yuanxian/sim/fate/NpcFatePool.class', 'data/yuanxian/yuanxian/innate_fate')}


def source_key(revision, *, require_clean=False):
    """用构建输入的 Git 对象和仓库外 PAL 标识来源，网页或普通说明更新可复用分包。"""
    layout = load(ROOT / 'tools/yxbuild/inputs.json')
    inputs = [*layout['trees'], *layout['files']]
    pal, = [name for name in layout['files'] if name.endswith('.jar')]
    if require_clean and subprocess.check_output(
            ['git', 'status', '--porcelain', '--', *inputs], cwd=ROOT):
        return None
    tree = subprocess.check_output(['git', 'ls-tree', '-z', revision, '--', *inputs], cwd=ROOT)
    return digest(tree + sha(ROOT / pal).encode())


def relative(name, version):
    return Path('mods') / f'yuanxian-{version}.jar' if name == 'core' else CONTENT / (name + '.zip')


def details(name, file):
    return dict(side='client' if name in CLIENT else 'both', bytes=file.stat().st_size, sha256=sha(file))


def strings(data):
    """类文件常量池中的文本。字符串拼接的可变部分在其中记为 \\x01。"""
    count, at, index = struct.unpack_from('>H', data, 8)[0], 10, 1
    while index < count:
        tag = data[at]
        if tag == 1:
            size = struct.unpack_from('>H', data, at + 1)[0]
            yield data[at + 3:at + 3 + size].decode('utf-8', 'replace')
            at += 3 + size
        else:
            at += 1 + CONSTANTS[tag]
        index += 2 if tag in (5, 6) else 1


def check_direct_reads(core):
    """getResourceAsStream 只能读到核心 JAR，外置文件须改用 BuiltinResources。"""
    missing = set()
    with zipfile.ZipFile(core) as source:
        names = set(source.namelist())
        for name in sorted(names):
            if not name.endswith('.class'):
                continue
            data = source.read(name)
            if b'getResourceAsStream' not in data:
                continue
            for match in filter(None, map(BUILTIN.match, strings(data))):
                path = match[1]
                whole = match.end() == len(match.string) and '.' in path.rsplit('/', 1)[1]
                found = path in names if whole else any(entry.startswith(path) for entry in names)
                if not found and (name, path.rstrip('/')) not in EXTERNAL:
                    missing.add(f'{name} → {path}')
    if missing:
        raise ValueError('这些类直接从核心 JAR 读取已外置的文件，请改用 BuiltinResources.open：\n' + '\n'.join(sorted(missing)))


def assemble(build, version, core):
    check_direct_reads(core)
    with publishing(build / 'bundle') as out:
        parts = {}
        for name in PARTS:
            source = core if name == 'core' else build / 'yx/content' / name / (name + '.zip')
            dest = out / relative(name, version)
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(source, dest)
            parts[name] = details(name, dest)
            if parts[name]['sha256'] != sha(source):
                raise ValueError('装配期间文件改变：' + name)
        write(out / CONTENT / 'bundle.json', dict(schema=1, mod='yuanxian', version=version, parts=parts))
    if (ROOT / '.git').exists() and build.resolve() == ROOT / 'build':
        write(build / RECEIPT, dict(key=source_key('HEAD', require_clean=True),
                                    manifest=sha(build / 'bundle' / CONTENT / 'bundle.json')))
    print('已装配：', build / 'bundle')


def check_manifest(root, version):
    manifest = load(root / CONTENT / 'bundle.json')
    expected = {name: details(name, root / relative(name, version)) for name in PARTS}
    if manifest != dict(schema=1, mod='yuanxian', version=version, parts=expected):
        raise ValueError('安装清单和配套文件不一致')
    return manifest


def distribute(build, version):
    root = build / 'bundle'
    check_manifest(root, version)
    with publishing(build / 'distributions/yuanxian') as out:
        for side in ('server', 'client'):
            paths = [relative(name, version) for name in PARTS if side == 'client' or name not in CLIENT]
            paths.append(CONTENT / 'bundle.json')
            archive(out / f'yuanxian-{version}-{side}.zip',
                    [(path.as_posix(), root / path) for path in paths], zipfile.ZIP_STORED)


def logical(path, reference, part=None):
    result = {}
    with zipfile.ZipFile(path) as source:
        entries = [item.filename for item in source.infolist() if not item.is_dir()]
        if len(set(entries)) != len(entries):
            raise ValueError('重复的归档条目：' + str(path))
        reader = DirectoryResources(zipfile.Path(source), reference_jar=reference)
        physical = set()
        if reader.manifest:
            physical.update(('yuanxian_packed/manifest.json', 'yuanxian_packed/rules.json'))
            physical.update(row[0] for row in reader.manifest['chunks'])
            if len(reader.manifest['entries']) != len(reader.entries):
                raise ValueError('重复的逻辑路径：' + str(path))
            for name in reader.entries:
                result[name] = digest(reader.read_packed(name))
        if physical != {name for name in entries if name.startswith('yuanxian_packed/')}:
            raise ValueError('分组文件缺失或多余：' + str(path))
        if part == 'core':
            if source.read(MARKER) != encode(dict(schema=1)):
                raise ValueError('核心缺少分包标记')
            physical.add(MARKER)
        for name in entries:
            if name in physical:
                continue
            if name in result:
                raise ValueError('分组和普通文件路径重复：' + name)
            result[name] = digest(source.read(name))
    if part in CLIENT and any(not name.startswith('assets/') for name in result):
        raise ValueError('客户端包中含有非客户端资源：' + part)
    return result


def logical_parts(root, version, reference):
    combined, counts = {}, {}
    for part in PARTS:
        actual = logical(root / relative(part, version), reference, part)
        duplicates = combined.keys() & actual.keys()
        if duplicates:
            raise ValueError('跨包重复资源：' + str(sorted(duplicates)[:10]))
        counts[part] = len(actual)
        combined.update(actual)
    return combined, counts


def verify(build, version, full, reference, *, parallel=False):
    root = build / 'bundle'
    manifest = check_manifest(root, version)
    # 两条路径各自打开归档、解码并计算摘要，不能用一边的回读结果代替另一边。
    if parallel:
        with ProcessPoolExecutor(max_workers=1) as pool:
            baseline = pool.submit(logical, full, reference)
            combined, counts = logical_parts(root, version, reference)
            expected = baseline.result()
    else:
        expected = logical(full, reference)
        combined, counts = logical_parts(root, version, reference)
    if combined != expected:
        raise ValueError(f'拆分结果与完整 JAR 不符：{difference(expected, combined)}')
    write(build / 'reports/yx/bundle-parity.json', dict(
        **manifest, full=dict(bytes=full.stat().st_size, sha256=sha(full)), counts=counts,
        paths=len(expected), entries=digest(encode(expected))))
    print(f'完整 JAR 与七份分包逐项还原一致：{len(expected)} 条，{counts}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('build', type=Path)
    parser.add_argument('version')
    tasks = parser.add_subparsers(dest='action', required=True)
    tasks.add_parser('assemble').add_argument('core', type=Path)
    tasks.add_parser('dist')
    check = tasks.add_parser('verify')
    check.add_argument('full', type=Path)
    check.add_argument('jzlib', type=Path)
    check.add_argument('--parallel', action='store_true')
    args = parser.parse_args()
    if args.action == 'assemble':
        assemble(args.build, args.version, args.core)
    elif args.action == 'dist':
        distribute(args.build, args.version)
    else:
        verify(args.build, args.version, args.full, args.jzlib, parallel=args.parallel)
