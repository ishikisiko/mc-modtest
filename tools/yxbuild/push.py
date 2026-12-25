"""推送源仙客户端分包到配置好的 DevHost。只安装，不启停 Minecraft。"""
from __future__ import annotations

import argparse
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import time
import zipfile

from devbridge.devhost import devhostctl as ctl
from . import bundle, colab, worker
from .files import load, publishing, sha, write

ROOT = Path(__file__).resolve().parents[2]
REPORTS = ROOT / 'reports/yx-push'


def cached(root, key):
    """只复用和固定源、PAL、交付清单都匹配的目录。"""
    receipt = root / bundle.RECEIPT
    package = root / 'bundle'
    if not receipt.is_file():
        return None
    try:
        info = load(receipt)
        if info['key'] == key and info['manifest'] == sha(package / ctl.MANIFEST):
            ctl.bundle_files(package)
            return package
    except (OSError, KeyError, ValueError, zipfile.BadZipFile):
        print('已缓存的分包不完整，将从构建产物恢复。', flush=True)
    return None


def select_session(requested, previous, *, create):
    if requested:
        return requested
    sessions = subprocess.run(['colab', 'sessions'], text=True, capture_output=True, check=True, timeout=45)
    names = dict(re.findall(r'^\[([\w.-]+)\] .+?\| Hardware:.*?\| Shape: ([\w-]+)', sessions.stdout, re.M))
    if previous in names:
        return previous
    # 标准配置只有 2 核 12 GiB，新作业一律放高内存会话。
    large = [name for name, shape in names.items() if shape == 'High-RAM']
    for name in sorted(large, key=lambda n: n != 'yx-push'):
        if name.startswith('yx') or (colab.BUNDLE_JOBS.parent / name).is_dir():
            return name
    if large or not create:
        raise ValueError('请用 -s 指定源仙的 Colab 会话。')
    name = 'yx-push-highmem' if 'yx-push' in names else 'yx-push'
    print('没有可复用的高内存会话，准备源仙构建环境', name, flush=True)
    subprocess.run(['colab', 'new', '-s', name, '--high-mem'], check=True, timeout=180)
    return name


def wait_for_build(session, job, *, allow_missing=False):
    last = None
    while True:
        state = colab.status(session, job)
        phase = state['phase']
        if phase == 'missing' and allow_missing:
            return None
        if phase == 'succeeded' and state.get('exit') == 0:
            return state
        if 'exit' in state:
            raise RuntimeError(f"分包作业 {job} 未成功：{state.get('failure', phase)}\n"
                               + '\n'.join(state.get('tail', [])))
        if phase != last:
            print(f'分包作业 {job[:10]}：{phase}', flush=True)
            last = phase
        time.sleep(10)


def download(session, job, record, target, previous):
    def matches(path):
        return path.is_file() and path.stat().st_size == record['bytes'] and sha(path) == record['sha256']

    target.parent.mkdir(parents=True, exist_ok=True)
    if matches(previous):
        shutil.copyfile(previous, target)
    else:
        print('读取分包：', target.name, flush=True)
        remote = f"{colab.REMOTE}/jobs/{job}/{record['file']}"
        transfer = subprocess.run(['colab', 'download', '-s', session, remote, str(target)],
                                  text=True, capture_output=True, timeout=240)
        if transfer.returncode:
            raise RuntimeError(f"{target.name} 下载失败：{(transfer.stdout + transfer.stderr)[-500:]}")
    if not matches(target):
        raise ValueError(f'下载的文件与构建回执不一致：{target.name}')


def fetch(session, state, key):
    """按作业回执取客户端文件，全部核验后再替换上一次可用目录。"""
    if state['pal'] != sha(ROOT / worker.PAL) or bundle.source_key(state['source']) != key:
        raise ValueError('分包作业与指定源码或 PAL 不匹配。')
    properties = colab.git('show', state['source'] + ':gradle.properties').decode()
    match = re.search(r'^mod_version=([a-zA-Z0-9][a-zA-Z0-9.+_-]{0,95})$', properties, re.M)
    if not match:
        raise ValueError('构建源码中缺少有效的 mod_version。')
    version = match[1]
    prefix = state['attempt'] + '/delivery/'
    if state['goal'] == 'yxDist':
        paths = [f'yuanxian-{version}-client.zip']
    elif state['goal'] == 'yxBundle':
        paths = [bundle.relative(part, version).as_posix() for part in bundle.PARTS] + [ctl.MANIFEST]
    else:
        raise ValueError('只能推送 yxBundle 或 yxDist 的客户端分包。')
    records = {row['file']: row for row in state['artifacts']}
    if any(prefix + name not in records for name in paths):
        raise ValueError('构建回执中缺少客户端分包文件。')
    current = REPORTS / 'current'
    with publishing(current) as out:
        package = out / 'bundle'
        for path in paths:
            download(session, state['job'], records[prefix + path], package / path, current / 'bundle' / path)
        if state['goal'] == 'yxDist':
            client = package / paths[0]
            with ctl.update_source(client, 'bundle') as (raw, files, _):
                for name, source in files.items():
                    target = package / name
                    target.parent.mkdir(parents=True, exist_ok=True)
                    with source.open('rb') as src, target.open('wb') as dest:
                        shutil.copyfileobj(src, dest)
                (package / ctl.MANIFEST).write_bytes(raw)
            client.unlink()
        bundle.check_manifest(package, version)
        ctl.bundle_files(package)
        write(out / bundle.RECEIPT, dict(key=key, source=state['source'], job=state['job'],
                                         manifest=sha(package / ctl.MANIFEST)))
    return current / 'bundle'


def prepare(args):
    if args.bundle:
        if not ctl.is_bundle(args.bundle):
            raise ValueError('请提供客户端分包目录或客户端 ZIP，不接受单独的 JAR。')
        return args.bundle
    revision = colab.git('rev-parse', '--verify', (args.revision or 'HEAD') + '^{commit}').decode().strip()
    key = bundle.source_key(revision)
    print('源码提交：', revision[:10], flush=True)
    if not args.job:
        local = cached(ROOT / 'build', key) or cached(REPORTS / 'current', key)
        if local:
            return local
    pointer = colab.BUNDLE_JOBS / (key + '.json')
    prior = load(pointer) if pointer.is_file() else {}
    session = select_session(args.session, prior.get('session'), create=not (args.dry_run or args.job))
    job = args.job or (prior.get('job') if session == prior.get('session') else None)
    state = wait_for_build(session, job, allow_missing=not args.job) if job else None
    if state is None:
        request = colab.parse_args(['-s', session, 'submit', '--revision', revision])
        job = colab.submit(request)['job']
        state = wait_for_build(session, job)
    if state['job'] != job:
        raise ValueError('分包作业编号不匹配。')
    return fetch(session, state, key)


def device_status():
    return ctl.must(ctl.host('GET', '/status'), '读取 DevHost 状态')


def verify_install(before, after, result, plan):
    if (plan['changed'] or plan['obsolete'] or plan['conflicts'] or plan['changedBytes']
            or plan['sha256'] != result['sha256']):
        raise ValueError('安装后电脑上的文件仍有差异，请重新推送。')
    removed = {Path(name).name for name in result['obsolete']}
    expected = (set(before['mods']) - removed) | {result['installed']}
    if set(after['mods']) != expected:
        raise ValueError('安装后的模组列表与预期不符，请检查 DevHost 回执。')
    if any(before[field] != after[field] for field in ('gameDir', 'launch', 'launchExists', 'lastWorld')):
        raise ValueError('安装前后的游戏目录、启动配置或上次世界记录发生变化。')


def push(path, before, dry_run=False):
    if dry_run:
        return ctl.sync_update(path, 'bundle', dry_run=True)
    # sync_update 在同一次操作中核对设备清单、上传差量并校验已安装文件的摘要。
    result = ctl.sync_update(path, 'bundle')
    if result['via'] == 'unchanged':
        final = result
    else:
        write(REPORTS / 'install.json', result)
        final = ctl.sync_update(path, 'bundle', dry_run=True)
    after = device_status()
    verify_install(before, after, result, final)
    return dict(result, changedBytesAfter=final['changedBytes'], running=after['running'],
                bridge=after['bridge'], verified=len(final['sha256']))


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('bundle', type=Path, nargs='?', help='已有客户端分包目录或客户端 ZIP，省略时自动准备')
    parser.add_argument('-s', '--session', default=os.environ.get('YUANXIAN_COLAB_SESSION'), help='指定 Colab 会话')
    parser.add_argument('--revision', help='目标 Git 提交，默认 HEAD')
    parser.add_argument('--job', help='复用指定的固定源分包作业')
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument('--dry-run', action='store_true', help='只比对差异，不安装')
    mode.add_argument('--build-only', action='store_true', help='只准备分包，不连接电脑')
    args = parser.parse_args(argv)
    if args.bundle and (args.revision or args.job):
        parser.error('指定本地分包时不使用 --revision 或 --job')
    try:
        REPORTS.mkdir(parents=True, exist_ok=True)
        with worker.lock(REPORTS / 'push.lock'):
            if not args.build_only:
                ctl.load_env(ctl.DEFAULT_ENV)
                before = device_status()
                if before['running'] and not args.dry_run:
                    raise ValueError('Minecraft 正在运行，退出游戏后再推送。')
            path = prepare(args)
            if args.build_only:
                with ctl.update_source(path, 'bundle'):
                    print('已准备客户端分包：', path)
                return 0
            result = push(path, before, args.dry_run)
            if args.dry_run:
                print(json.dumps(result, ensure_ascii=False, indent=2))
                return 0
            write(REPORTS / 'verified.json', result)
            print(f"已核对 {result['installed']}，{result['verified']} 份文件一致，传输 {result['bytes']} 字节。")
            if result.get('backup'):
                print('备份：', result['backup'])
    except (ValueError, RuntimeError, OSError, subprocess.SubprocessError, zipfile.BadZipFile) as exc:
        print(f'推送失败：{exc}', file=sys.stderr)
        return 1
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
