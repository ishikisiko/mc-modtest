"""开发类路径与安装包使用相同的资源结果；回执不进入 JAR。"""
from __future__ import annotations

import argparse
from collections import Counter
import json
import os
from pathlib import Path
import subprocess
import sys
from zipfile import ZipFile

from .catalog import JOBS, ROOT, language_inputs, tool_versions
from .files import difference, digest, encode, inventory, load, sha, write
from .guidebook import entries as guide_entries
from .resources import indexed_sources

# 除 Gradle 的逐任务输入之外，预建采集还要识别上次构建后新增、删掉和改名的作者文件。
SOURCE_LAYOUT = load(Path(__file__).with_name('inputs.json'))


def source_files(root, indexed=None):
    # Gradle 的文件树默认跳过 .gitignore 等条目。仍按回执原有范围枚举，对缺项单独读盘。
    known = indexed or {}
    result = {}
    for tree in SOURCE_LAYOUT['trees']:
        for directory, folders, names in os.walk(root / tree):
            folders[:] = [f for f in folders if f not in ('__pycache__', '.pytest_cache', 'node_modules')]
            for name in names:
                if name.endswith(('.pyc', '.pyo', '.DS_Store')):
                    continue
                path = Path(directory) / name
                key = path.relative_to(root).as_posix()
                result[key] = known.get(key) or sha(path)
    for name in SOURCE_LAYOUT['files']:
        path = root / name
        if path.is_file():
            result[name] = known.get(name) or sha(path)
    return result


def dependencies(paths):
    values = []
    for name in paths:
        path = Path(name)
        if not path.is_file():
            raise ValueError(f'缺少依赖：{name}')
        values.append([path.name, sha(path)])
    return sorted(values)


def manifest_files(build):
    return dict(classes=inventory(build / 'classes/java/main'), resources=inventory(build / 'resources/main'),
                generated=inventory(build / 'generated/housing_java/java'))


def checked_entries(jar):
    with ZipFile(jar) as archive:
        result = {}
        for item in archive.infolist():
            if item.is_dir():
                continue
            if item.filename in result:
                raise ValueError(f'{jar} 重复条目：{item.filename}')
            result[item.filename] = digest(archive.read(item))
    return result


def source_id():
    def git(*args):
        return subprocess.run(['git', *args], capture_output=True, cwd=ROOT).stdout.strip()
    return dict(commit=git('rev-parse', 'HEAD').decode(), diff=digest(git('diff', 'HEAD', '--binary')))


def create(build, jar, libs, runtime):
    # 只有本次 Gradle 任务图产出的索引可以用来开回执；启动预建采集时仍独立重读磁盘。
    indices = build / 'yx/indices'
    data = dict(classes=load(indices / 'Classes.json'), resources=load(indices / 'Runtime.json'),
                generated=inventory(build / 'generated/housing_java/java'))
    archive = load(build / 'yx/archive/entries.json')
    if sha(jar) != archive['sha256']:
        raise ValueError('安装包在归档回读后发生变化')
    entries = archive['entries']
    actual_classes = {k: v for k, v in entries.items() if k.endswith('.class')}
    if actual_classes != data['classes'] or 'com/example/yuanxian/YuanxianMod.class' not in actual_classes:
        raise ValueError(f'安装包与本次编译不一致：{difference(data["classes"], actual_classes)}')
    result = load(build / 'yx/packed/resource-result.json')
    raw = load(build / 'yx/raw/resource-inputs.json')
    if result['encoded'] != raw['encoded']:
        raise ValueError('原始资源树与打包结果不匹配')
    expected = dict(result['files'])
    for name, (_, checksum) in load(build / 'yx/raw/plain.json').items():
        if name in expected:
            raise ValueError('分组资源与直存路径重复：' + name)
        expected[name] = checksum
    metadata = 'META-INF/neoforge.mods.toml'
    expected[metadata] = sha(ROOT / 'src/main/resources' / metadata)
    expected.update({'assets/yuanxian/guides/yuanxian/cultivation/' + path: digest(data)
                     for path, data in guide_entries(ROOT / 'guidebook')})
    if data['resources'] != expected:
        raise ValueError(f'运行时目录未匹配收集清单：{difference(expected, data["resources"])}')
    for name, checksum in data['resources'].items():
        if entries.get(name) != checksum:
            raise ValueError(f'安装包资源不一致：{name}')
    jzlib = 'META-INF/jarjar/jzlib-1.1.3.jar'
    if entries.get(jzlib) != result['reference'] or 'META-INF/jarjar/metadata.json' not in entries:
        raise ValueError('打包参考压缩库与安装包内依赖不匹配')
    report = build / 'reports/yx'
    authored = load(indices / 'Authors.json')
    authored.update({'src/main/resources/' + path: checksum
                    for path, checksum in indexed_sources(build).items()})
    authored['src/main/resources/' + metadata] = expected[metadata]
    sources = source_files(ROOT, authored)
    write(report / 'sources.json', sources)
    write(report / 'artifact.json', dict(
        schema=1, source=source_id(), source_digest=digest(encode(sources)), tools=tool_versions(),
        dependencies=dependencies(libs), runtime=runtime, raw=raw['raw'], logical=result['logical'],
        entries=digest(encode(entries)), file=jar.name, bytes=jar.stat().st_size, sha256=archive['sha256'],
        **{key: digest(encode(value)) for key, value in data.items()}))
    print(f'已核对 {jar.name}：{len(actual_classes)} 个类，{result["logical"]} 项分组资源。')


def verify_prebuilt(root, build=None, libs=None, runtime=None):
    build = build or root / 'build'
    report = build / 'reports/yx/artifact.json'
    if not report.is_file():
        raise RuntimeError('缺少安装包构建回执，请先用相同源码执行 ./gradlew jar')
    record = load(report)
    if record.get('schema') != 1:
        raise RuntimeError('预建结果的回执格式不匹配')
    jar = build / 'libs' / record['file']
    if not jar.is_file() or sha(jar) != record['sha256']:
        raise RuntimeError('预建安装包与回执不一致')
    if runtime is not None and (record['runtime'] != runtime or record['dependencies'] != dependencies(libs)):
        raise RuntimeError('预建运行依赖、JDK 或启动配置已变化')
    actual = source_files(root)
    if record['source_digest'] != digest(encode(actual)) or record['tools'] != tool_versions():
        raise RuntimeError(f'预建输入或工具链已变化：{difference(load(report.parent / "sources.json"), actual)}')
    for name, values in manifest_files(build).items():
        if not values or digest(encode(values)) != record[name]:
            raise RuntimeError(f'预建目录与安装包不匹配：{name}')
    return record


def compare(current, reference):
    left, right = checked_entries(reference), checked_entries(current)
    different = [name for name in sorted(left.keys() | right.keys()) if left.get(name) != right.get(name)]
    counts = Counter('classes' if name.endswith('.class') else
                     'packed' if name.startswith('yuanxian_packed/') else 'direct' for name in different)
    result = dict(current=sha(current), reference=sha(reference), same_archive=sha(current) == sha(reference),
                  count=len(right), differences=dict(counts), first=different[:15])
    # 已核验的物理组相同且清单相同，等价于全部逻辑资源相同；
    # 集成测试用独立原始树检查遗漏，打包器在产生组时逐字节回读。
    if different:
        raise ValueError('对照失败：' + json.dumps(result, ensure_ascii=False))
    return result


def explain(build, selections):
    report = build / 'reports/yx'
    previous = load(report / 'sources.json') if (report / 'sources.json').exists() else {}
    current = source_files(ROOT)
    changes = {n for n in previous.keys() | current.keys() if previous.get(n) != current.get(n)}
    if not previous:
        print('没有完整构建回执；以下逐项核对已有产物。')
    else:
        print(f'相对上次装配改变了 {len(changes)} 个输入：', *sorted(changes)[:16])
    # 完整云山旧城仅供专项导出。八州聚合使用 capital_base，日常构建不缺这份输出。
    jobs = JOBS.copy()
    if not (build / 'generated/worldplan/manifest.json').is_file():
        jobs.pop('worldplan', None)
    possible = set()
    for owner, job in jobs.items():
        folder = build / 'generated' / owner
        manifest = folder / 'manifest.json'
        reason = ''
        if not manifest.exists():
            reason = '缺少结果'
        else:
            info = load(manifest)
            if job.get('scopedLanguage'):
                job = dict(job, language=language_inputs(ROOT)[owner])
            source = {k: v for k, v in info['inputs'].items() if not k.startswith('build/generated/')}
            actual = {k: current.get(k) for k in selections[owner]}
            diff = difference(source, actual, 3)
            if diff:
                reason = '输入改变：' + ', '.join(diff)
            elif 'language' in job and digest(encode([job, info['inputs'], info['tools']])) != info['key']:
                reason = '结构用语或任务声明改变'
            elif any(not (folder / name).is_file() for name in info['files']):
                reason = '目录不完整'
            elif previous and any(n in changes for n in ('tools/yxbuild/stage.py', 'tools/yxbuild/files.py',
                                                         'tools/yxbuild/catalog.py', 'gradle/yx-generator.gradle')):
                reason = '任务定义改变，待 Gradle 核对'
        if reason:
            possible.add(owner)
            print(f'{job["task"]}：{reason}')
    affected = set(possible)
    while True:
        more = {owner for owner, job in jobs.items() if affected.intersection(job['upstream'])} - affected
        if not more:
            break
        affected.update(more)
    if affected - possible:
        print('等待上游实际输出：', '、'.join(sorted(JOBS[k]['task'] for k in affected - possible)))
    if changes and all(p.startswith('src/main/java/') for p in changes) and not affected:
        print('Java 编译和装配；资源读取器本身的修改另需重验打包。')
    if not affected:
        print('生成器未发现直接变化。装配仍由 Gradle 核对配置、依赖和输出内容。')
    if (report / 'checks.json').exists():
        last = load(report / 'checks.json')
        print('上次调用：', last['status'], Counter(row['status'] for row in last['tasks']))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=('create', 'verify', 'explain', 'compare'))
    parser.add_argument('build', type=Path)
    parser.add_argument('--jar', type=Path)
    parser.add_argument('--baseline', type=Path)
    args = parser.parse_args()
    if args.action == 'compare':
        result = compare(args.jar, args.baseline)
        write(args.build / 'reports/yx/parity.json', result)
        print(json.dumps(result))
    else:
        payload = json.load(sys.stdin)
        if args.action == 'create':
            create(args.build, args.jar, **payload)
        elif args.action == 'verify':
            verify_prebuilt(ROOT, args.build, **payload)
        else:
            explain(args.build, payload)
