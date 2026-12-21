"""Colab 内的固定源作业。文件可单独上传；只有检出并核对生成树之后才执行项目代码。"""
from __future__ import annotations

from contextlib import contextmanager
import fcntl
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time
import traceback
import uuid

PAL = 'PlayerAnimationLibNeoforge-1.1.4+mc.1.21.1.jar'
MODELS = 'src/main/resources/assets/yuanxian/models/'
FOCUSED_TESTS = ('yxLogicTest', 'yxRulesTest', 'yxReloadTest', 'yxTuningTest')
NO_MODEL_GOALS = {'compileJava', *FOCUSED_TESTS, 'yxDungeonLoot', 'yxGuide'}


def sha(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def canonical(value):
    return json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(',', ':')).encode()


def key(value):
    return hashlib.sha256(canonical(value)).hexdigest()


def publish(path, data):
    temp = path.with_name('.' + uuid.uuid4().hex)
    temp.write_bytes(canonical(data))
    temp.replace(path)


def read(path):
    return json.loads(path.read_bytes())


def output(*cmd, cwd=None):
    return subprocess.check_output(cmd, text=True, cwd=cwd).strip()


@contextmanager
def lock(path):
    with path.open('a') as stream:
        fcntl.flock(stream, fcntl.LOCK_EX)
        yield


def started(pid):
    try:
        fields = Path(f'/proc/{pid}/stat').read_text().rsplit(') ', 1)[1].split()
        return fields[19] if fields[0] != 'Z' else None
    except (FileNotFoundError, ProcessLookupError):
        return None


def status(job):
    state = read(job / 'state.json')
    if 'exit' not in state and started(state['pid']) != state['start_ticks']:
        state.update(phase='interrupted', exit=-1)
    records = state.get('artifacts', []) if not state.get('artifact') else [state['artifact']]
    for record in records:
        file = job / record['file']
        if not file.is_file() or sha(file) != record['sha256']:
            state.update(phase='invalid-artifact', exit=-1)
            break
    return state


def save_bundle(build, run, goal):
    source = build / ('distributions/yuanxian' if goal == 'yxDist' else 'bundle')
    manifest = read(build / 'bundle/config/yuanxian/content/bundle.json')
    files = sorted(path for path in source.rglob('*') if path.is_file())
    if len(files) != (2 if goal == 'yxDist' else len(manifest['parts']) + 1):
        raise RuntimeError('分包目录不完整或混入了额外文件')
    records = []
    for file in files:
        target = run / 'delivery' / file.relative_to(source)
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(file, target)
        target.chmod(0o444)
        checksum = sha(target)
        if checksum != sha(file):
            raise RuntimeError('分包候选副本不完整：' + str(file))
        records.append(dict(file=target.relative_to(run.parent).as_posix(), bytes=target.stat().st_size, sha256=checksum))
    publish(run / 'bundle.json', manifest)
    return records


def launch(root, envelope, retry=False):
    spec = envelope['spec']
    run_id = key(spec)
    job = root / 'jobs' / run_id
    job.mkdir(parents=True, exist_ok=True)
    with lock(job / 'submit.lock'):
        if (job / 'state.json').exists():
            prior = status(job)
            if not retry or prior.get('exit', 0) == 0:
                return prior
        attempt = uuid.uuid4().hex
        run = job / attempt
        run.mkdir()
        publish(run / 'input.json', envelope)
        with (run / 'console.log').open('wb') as log:
            child = subprocess.Popen([sys.executable, '-u', __file__, str(run)], cwd=root, stdin=subprocess.DEVNULL,
                                     stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
        state = dict(job=run_id, attempt=attempt, pid=child.pid, start_ticks=started(child.pid), phase='queued',
                     submitted=time.time(), source=spec['commit'], log=str(run / 'console.log'))
        publish(job / 'state.json', state)
        return state


def verified_object(root, name):
    path = root / 'objects' / name
    if sha(path) != name:
        raise ValueError(f'传输对象损坏：{name}')
    return path


def object_stores(base, sources):
    """先列出最早的对象库，Git 读取后续基底时就无需递归打开整条增量链。"""
    stores = []
    seen = set()

    def add(path):
        if path in seen:
            return
        seen.add(path)
        parents = path / 'info/alternates'
        # 只展开本工具维护的检出。外部 --seed 仍由 Git 解释其自身的共享方式。
        if path.is_relative_to(sources) and parents.is_file():
            for line in parents.read_text().splitlines():
                add(path / line)
        stores.append(str(path))

    add(Path(output('git', 'rev-parse', '--path-format=absolute', '--git-path', 'objects', cwd=base)))
    return stores


def checkout(root, envelope):
    spec = envelope['spec']
    commit = spec['commit']
    workspace = root / 'sources' / key([commit, spec['pal']])
    # 对象库仍包含完整 Git 树。只有明确不读模型的任务才省去四万多份文件的落盘。
    light = spec.get('goal') in NO_MODEL_GOALS and not any(
        os.path.normpath(name).startswith(MODELS) for name in spec.get('required', {}))
    if not workspace.exists():
        folder = workspace.with_name('.partial-' + uuid.uuid4().hex)
        subprocess.run(['git', 'init', '-q', folder], check=True)
        git = folder / '.git'
        if envelope['base']:
            base = Path(envelope['base'])
            if output('git', 'rev-parse', 'HEAD', cwd=base) != envelope['base_commit']:
                raise ValueError('增量源基底发生变化，请重新提交完整源')
            stores = object_stores(base, workspace.parent.resolve())
            (git / 'objects/info/alternates').write_text('\n'.join(stores) + '\n')
        with verified_object(root, envelope['pack']).open('rb') as stream:
            subprocess.run(['git', 'index-pack', '--stdin'], cwd=folder, stdin=stream, check=True)
        (git / 'shallow').write_text(commit + '\n')
        if light:
            subprocess.run(['git', 'sparse-checkout', 'set', '--no-cone', '/*', '!/' + MODELS],
                           cwd=folder, check=True)
            print('定向检出：保留完整源码对象，暂不展开客户端模型。')
        subprocess.run(['git', 'checkout', '-q', '--detach', commit], cwd=folder, check=True)
        shutil.copyfile(verified_object(root, spec['pal']), folder / PAL)
        folder.rename(workspace)
    elif not light and output('git', 'config', '--bool', '--default=false', 'core.sparseCheckout',
                              cwd=workspace) == 'true':
        subprocess.run(['git', 'sparse-checkout', 'disable'], cwd=workspace, check=True)
        print('恢复模型目录，继续使用同一固定源和已有编译结果。')
    if (output('git', 'rev-parse', 'HEAD', cwd=workspace) != commit
            or output('git', 'rev-parse', 'HEAD^{tree}', cwd=workspace) != spec['tree']
            or output('git', 'status', '--porcelain', '-uno', cwd=workspace)
            or sha(workspace / PAL) != spec['pal']
            or sha(workspace / 'exmod/mod_block_catalog.json') != spec['catalog']):
        raise ValueError('固定源、源码树、PAL 或方块目录不匹配')
    publish(root / 'latest.json', dict(base=str(workspace), commit=commit))
    return workspace


def failed_layer(report, previous):
    """只恢复本次实际校验失败的借用目录，编译或测试失败照常返回。"""
    if not report.is_file():
        return None
    checks = read(report)
    if checks.get('run') == previous or checks.get('status') != 'FAILED':
        return None
    failures = [t for t in checks['tasks'] if t['status'] == 'FAILED']
    if len(failures) == 1:
        owner = failures[0].get('borrowed')
        if owner and failures[0]['task'] == ':yxCheckLayer_' + owner:
            return owner
    return None


def execute(run):
    job, root = run.parent, run.parents[2]
    envelope = read(run / 'input.json')
    spec = envelope['spec']
    with lock(job / 'submit.lock'):
        state = status(job)
        if state['attempt'] != run.name or state['pid'] != os.getpid():
            raise RuntimeError('作业启动标识不符')

    def update(phase, **values):
        state.update(phase=phase, **values)
        state.setdefault('timeline', {})[phase] = time.time()
        publish(job / 'state.json', state)

    def gradle(phase, args):
        update(phase)
        report = build / 'reports/yx/checks.json'
        previous = read(report)['run'] if report.is_file() else None
        invocation = [*command, *args]
        if phase == 'tests' and spec['goal'] == 'jar':
            # 只用于同一把生产锁内、刚核对过完整 JAR 与运行目录的后续测试。
            # 单独提交 test 仍走正常依赖，测试本身的类路径和原始资源清单照常检查。
            if state.get('artifact') is None:
                raise RuntimeError('缺少本次已验证的安装包')
            invocation.extend(('-x', 'processResources'))
        elif spec['goal'] in ('jar', 'test', 'yxBundle', 'yxBundleTest', 'yxDist', 'yxVerifyBundle',
                             'yxCoreJar', 'yxWorld', 'yxRules', 'yxBlocks', 'yxArt', 'yxCombat'):
            invocation.append('-PyxLayerStore=' + str(root / 'layers'))
        attempt = subprocess.run(invocation, env=env, cwd=workspace)
        if attempt.returncode:
            owner = failed_layer(report, previous)
            if not owner:
                attempt.check_returncode()
            shutil.copyfile(report, run / (phase + '-invalid-layer.json'))
            print(f'借用目录 {owner} 未通过校验，在本次固定源恢复后重新核对。', flush=True)
            subprocess.run([*invocation, '-PyxRebuildLayer=' + owner], env=env, cwd=workspace, check=True)
        shutil.copyfile(report, run / (phase + '.json'))

    try:
        # 同一运行环境同时只生产一份资源，避免相同工作区和依赖缓存争写。
        with lock(root / 'production.lock'):
            update('checkout')
            workspace = checkout(root, envelope)
            build = workspace / 'build'
            state['workspace'] = str(workspace)
            env = dict(os.environ, JAVA_HOME=spec['jdk'], PYTHON=sys.executable, PYTHONDONTWRITEBYTECODE='1',
                       OPENBLAS_NUM_THREADS='1', OMP_NUM_THREADS='1')
            env['PATH'] = str(Path(spec['jdk']) / 'bin') + os.pathsep + env['PATH']
            workers = str(spec['workers'])
            command = ['./gradlew', '--console=plain', '--watch-fs', '--max-workers=' + workers,
                       '-PyxCityWorkers=' + workers, '-Dorg.gradle.jvmargs=' + spec['jvmargs']]
            update('preflight')
            if shutil.disk_usage(root).free < spec['reserve']:
                raise RuntimeError('作业剩余空间低于提交时设置的预留量')
            for path, expected in spec['required'].items():
                if sha(workspace / path) != expected:
                    raise RuntimeError('输入文件缺失或不匹配：' + path)
            subprocess.run([sys.executable, '-B', '-c',
                            'from PIL import ImageFont; import numpy,yaml; '
                            'ImageFont.truetype("src/main/resources/assets/yuanxian/font/brush.ttf", 20)'],
                           env=env, cwd=workspace, check=True)
            if spec['goal'] == 'jar':
                gradle('assembly', ['jar'])
                record = read(build / 'reports/yx/artifact.json')
                file = record['file']
                temp = run / (file + '.part')
                shutil.copyfile(build / 'libs' / file, temp)
                if sha(temp) != record['sha256']:
                    raise RuntimeError('候选副本不完整')
                temp.chmod(0o444)
                temp.replace(job / file)
                publish(run / 'artifact.json', record)
                update('artifact-ready', artifact={k: record[k] for k in ('file', 'sha256', 'bytes')})
            elif spec['goal'] in ('yxBundle', 'yxDist'):
                gradle('assembly', [spec['goal']])
                update('artifact-ready', artifacts=save_bundle(build, run, spec['goal']))
            else:
                gradle('checks', [spec['goal'], *[arg for test in spec['tests'] for arg in ('--tests', test)]])
                if spec['goal'] == 'yxVerifyBundle':
                    shutil.copyfile(build / 'reports/yx/bundle-parity.json', run / 'bundle-parity.json')
            if spec['tests'] and spec['goal'] in ('yxBundle', 'yxDist', 'jar'):
                gradle('tests', ['test', *[arg for test in spec['tests'] for arg in ('--tests', test)]])
            if output('git', 'status', '--porcelain', '-uno', cwd=workspace):
                raise RuntimeError('构建改动了已跟踪源码')
            update('succeeded', exit=0)
    except BaseException as exc:
        traceback.print_exc()
        update('failed', exit=getattr(exc, 'returncode', 1), failure=str(exc))
        raise


if __name__ == '__main__':
    execute(Path(sys.argv[1]))
