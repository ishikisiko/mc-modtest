"""把一个 Gradle 任务声明的文件投影到空工作区，只发布本次生成的文件。"""
from __future__ import annotations

import os
from pathlib import Path
import shutil
import subprocess
import sys

from .catalog import ASSET, RES
from .files import digest, encode, files, inventory, load, publishing, sha, write

# 旧导出器在 src 下读取这些上游。保留其相对文件名和源摘要语义。
LEGACY_INPUTS = {'structures', 'lord_manors', 'qianji', 'street_furniture', 'beast_materials'}
LANG_DIR = ASSET + 'lang/'
TAG_DIR = RES + 'data/minecraft/tags/'


def projection(name):
    parts = name.split('/', 4)
    if (len(parts) == 5 and parts[:2] == ['build', 'generated']
            and parts[2] in LEGACY_INPUTS and parts[3] == 'resources'):
        return RES + parts[4]
    return name


def copy_inputs(work, inputs):
    originals = {}
    for name, source in inputs.items():
        relative = projection(name)
        target = work / relative
        if target.exists():
            raise ValueError(f'输入路径重复：{name} → {relative}')
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source, target)
        originals[relative] = target.stat().st_mtime_ns
    return originals


def collect(work, out, job, originals):
    """build/generated 是私有输出；只从旧工作区提取这个任务真正写出的文件。"""
    owner = job['owner']
    generated = work / 'build/generated' / owner
    if generated.exists():
        for item in generated.iterdir():
            item.rename(out / item.name)
    changes = []
    for path in files(work):
        name = path.relative_to(work).as_posix()
        if path.stat().st_mtime_ns == originals.get(name):
            continue
        if name.startswith(('reports/', 'out/', 'build/reports/', f'build/{owner}/')):
            continue
        if not job['tracked']:
            raise ValueError(f'{owner} 在输出目录之外写入 {name}')
        if name.startswith((LANG_DIR, TAG_DIR)):
            relative = 'fragments/' + name[len(RES):]
        elif name.startswith(RES):
            relative = 'resources/' + name[len(RES):]
        elif name.startswith(('guidebook/', 'src/main/java/', 'genops/contracts/entities/')):
            relative = 'tracked/' + name
        elif owner == 'brand' and name in ('gradle.properties', 'settings.gradle'):
            relative = 'tracked/' + name
        else:
            raise ValueError(f'{owner} 未登记的写入：{name}')
        target = out / relative
        if target.exists():
            raise ValueError(f'{owner} 重复输出：{relative}')
        target.parent.mkdir(parents=True, exist_ok=True)
        path.rename(target)
        changes.append(relative)
    rewritten = {tracked_name(v) for v in changes}
    for name in originals:
        if not (work / name).exists() and name not in rewritten:
            raise ValueError(f'{owner} 删除了输入 {name}')
    return sorted(changes)


def tracked_name(name):
    branch, relative = name.split('/', 1)
    if branch == 'tracked':
        return relative
    if branch not in ('resources', 'fragments'):
        raise ValueError(f'不能同步未登记的产物 {name}')
    return RES + relative


def run(job, inputs, destination, runtime):
    inputs = {key: Path(value) for key, value in inputs.items()}
    hashes = {name: sha(path) for name, path in inputs.items()}
    with publishing(destination) as out:
        work = out.parent / 'work'
        work.mkdir()
        # 即使放在同一文件系统也不硬链接可写文件。子进程拿不到项目的真实源码目录。
        originals = copy_inputs(work, inputs)
        if job.get('fragment'):
            folder = work / LANG_DIR
            folder.mkdir(parents=True)
            for locale in ('zh_cn', 'en_us'):
                (folder / f'{locale}.json').write_text('{}\n')
        language = job.get('language')
        if job.get('scopedLanguage') and language is None:
            raise ValueError(f'{job["owner"]} 缺少结构用语')
        if language is not None:
            zh = work / LANG_DIR / 'zh_cn.json'
            write(zh, language)
            if not job.get('fragment'):
                originals[LANG_DIR + 'zh_cn.json'] = zh.stat().st_mtime_ns
        if 'engine' in job:
            props = work / 'gradle.properties'
            props.write_text('\n'.join(job['engine']) + '\n')
            originals[props.name] = props.stat().st_mtime_ns
        env = {**os.environ, 'PYTHONDONTWRITEBYTECODE': '1', 'PYTHONUNBUFFERED': '1',
               'PYTHONPATH': os.pathsep.join((str(work), str(work / 'tools'))), 'PYTHONHASHSEED': '0',
               'PYTHON': sys.executable, 'OPENBLAS_NUM_THREADS': '1', 'OMP_NUM_THREADS': '1'}
        # 两个开关只给离线预览用，不能让它们把 Gradle 输入重定向到工作区之外。
        for name in ('YUANXIAN_HOUSING_RESOURCES', 'YUANXIAN_CENTRAL_BASE'):
            env.pop(name, None)
        subprocess.run([sys.executable, *job['args']], cwd=work, env=env, check=True)
        if job.get('fragment'):
            if language is not None:
                # 告示牌借用的功法名仍由原作者维护，不把它登记为遗迹生成器的输出。
                from tools.language_assets import language_text
                translations = load(zh)
                for key, value in language.items():
                    if translations.pop(key, None) != value:
                        raise ValueError(f'{job["owner"]} 修改了其他作者的语言键：{key}')
                zh.write_text(language_text({}, translations), encoding='utf-8')
            for path in (work / LANG_DIR).glob('*.json'):
                if path.read_bytes() == b'{}\n':
                    path.unlink()
        tracked = collect(work, out, job, originals)
        produced = inventory(out)
        if not job['check'] and not produced:
            raise RuntimeError(f'{job["task"]} 没有产物')
        for name, source in inputs.items():
            if hashes[name] != sha(source):
                raise RuntimeError(f'{job["task"]} 执行期间输入已改变：{name}')
        key = digest(encode([job, hashes, runtime]))
        write(out / 'manifest.json', dict(schema=1, owner=job['owner'], key=key, inputs=hashes,
                                          files=produced, tracked=tracked, tools=runtime))
        print(f'{job["task"]}：{len(produced)} 个输出，输入键 {key[:16]}')


if __name__ == '__main__':
    request = load(sys.argv[1])
    run(request['job'], request['files'], Path(request['destination']), request['runtime'])
