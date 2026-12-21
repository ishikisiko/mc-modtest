"""在指定 Colab 会话提交一次固定源构建或恢复观察，不创建或关闭会话。

python3 -m tools.yxbuild.colab -s SESSION submit --goal test --tests '*RoadGeometryTest'
python3 -m tools.yxbuild.colab -s SESSION submit --goal yxCityDonghuang
python3 -m tools.yxbuild.colab -s SESSION submit --revision HEAD
python3 -m tools.yxbuild.colab -s SESSION status JOB
"""
from __future__ import annotations

import argparse
import base64
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys
import tempfile

from .worker import FOCUSED_TESTS, PAL, canonical, key, sha
from .files import write

ROOT = Path(__file__).resolve().parents[2]
WORKER = Path(__file__).with_name('worker.py')
CHUNKED = Path.home() / '.codex/skills/colab-operator/scripts/upload_chunked.py'
CATALOGUE = 'exmod/mod_block_catalog.json'
REMOTE = '/content/yuanxian-build'
INLINE_LIMIT = 128 << 10
BUNDLE_JOBS = Path.home() / '.cache/yuanxian-colab/bundles'


def git(*args):
    return subprocess.check_output(['git', *args], cwd=ROOT)


def object_ids(commit):
    # 只运送本次检出的对象，避免把仓库历史或其他工作区的未提交改动发到云端。
    tree = git('rev-parse', commit + '^{tree}').decode().strip()
    items = {commit, tree}
    for entry in git('ls-tree', '-r', '-t', '-z', commit).split(b'\0'):
        if entry:
            mode, kind, oid = entry.split(b'\t', 1)[0].split()
            if kind not in (b'blob', b'tree'):
                raise ValueError(f'未知 Git 条目：{mode!r} {kind!r}')
            items.add(oid.decode())
    return items


def write_pack(commit, base, file):
    ids = {commit} if base == commit else object_ids(commit)
    if base and base != commit:
        ids -= object_ids(base)
    with file.open('wb') as stream:
        subprocess.run(['git', 'pack-objects', '--quiet', '--stdout'], cwd=ROOT, stdout=stream,
                       input=('\n'.join(sorted(ids)) + '\n').encode(), check=True)


def q(session, code, *, replay_safe=True):
    program = ('from pathlib import Path\nimport os,json,subprocess as sp,sys,hashlib,shutil,runpy\n'
               f'root=Path({REMOTE!r})\n' + code + "\nprint('YX:'+json.dumps(result,ensure_ascii=False))")
    sent = 'exec(' + json.dumps(program) + ', {})\n'
    command = ['colab', 'exec', '-s', session, '--timeout', '45']
    for attempt in range(2):
        try:
            response = subprocess.run(command, input=sent, text=True, capture_output=True, timeout=55)
        except subprocess.TimeoutExpired as exc:
            reason = str(exc)
        else:
            for line in reversed(response.stdout.splitlines()):
                if line.startswith('YX:'):
                    return json.loads(line[3:])
            reason = re.sub(r'[A-Za-z0-9+/]{128,}={0,2}', '[已省略传输内容]', (response.stdout + response.stderr)[-800:])
            if 'WebSocketConnectionClosedException' not in reason and 'Connection was lost.' not in reason:
                break
        if not replay_safe or attempt:
            break
        print('Colab 连接中断，重新连接一次。', file=sys.stderr)
    raise RuntimeError('没有取得远端回执。已分配编号的作业可用 status 查询：' + reason)


def upload(session, path, destination, state):
    if path.stat().st_size <= 32 << 20:
        subprocess.run(['colab', 'upload', '-s', session, path, destination], check=True, timeout=90)
    else:
        if not CHUNKED.is_file():
            raise FileNotFoundError('大文件需要 colab-operator 分块上传脚本：' + str(CHUNKED))
        subprocess.run([sys.executable, CHUNKED, '-s', session, path, destination,
                        '--state-dir', state / sha(path)], check=True)


MATCHES = """
def matches(k):
 p=root/'objects'/k
 if not p.is_file():return False
 with p.open('rb') as f:return hashlib.file_digest(f,'sha256').hexdigest()==k
"""


def probe(args, spec):
    # 在同一次往返里确定工具版本、可用基底、重复作业和已有的固定对象。
    return q(args.session, f"""
(root/'objects').mkdir(exist_ok=True,parents=True)
{MATCHES}
jdk=Path({args.jdk!r})
def version(*args):
 return sp.check_output(args,stderr=sp.STDOUT,text=True).splitlines()[0]
java=version(jdk/'bin/java','-Xlog:os+container=off','-version')
if '"21.' not in java:raise ValueError('需要 JDK 21')
import PIL,numpy,yaml,zlib,scipy
from PIL import features
env=[java,version('node','--version'),sys.version,PIL.__version__,numpy.__version__,yaml.__version__,
     zlib.ZLIB_RUNTIME_VERSION,features.version_module('freetype2'),scipy.__version__]
prior=root/'latest.json'
base={args.seed!r} or (json.loads(prior.read_text())['base'] if prior.exists() else '')
rev=''
if base and (Path(base)/'.git').is_dir():
 rev=version('git','-C',base,'rev-parse','HEAD')
else:base=''
spec=json.loads({canonical(spec).decode()!r})
spec['tools']=env
ident=hashlib.sha256(json.dumps(spec,ensure_ascii=False,sort_keys=True,separators=(',',':')).encode()).hexdigest()
result=dict(environment=env,base=base,commit=rev,free=shutil.disk_usage(root).free,
            existing=(root/'jobs'/ident/'state.json').is_file(),ident=ident,
            known=[k for k in (spec['script'],spec['pal']) if matches(k)])
""")


def transfer(session, assets, prior, state):
    """小差量随启动请求发送。大对象仍按摘要查重，由现有上传入口分流。"""
    pending = {k: p for k, p in assets.items() if k not in prior['known']}
    if sum(p.stat().st_size for p in pending.values()) <= INLINE_LIMIT:
        return {k: base64.b64encode(p.read_bytes()).decode('ascii') for k, p in pending.items()}
    known = q(session, MATCHES + f"result=[k for k in {list(pending)!r} if matches(k)]")
    for checksum, path in pending.items():
        if checksum not in known:
            upload(session, path, REMOTE + '/objects/' + checksum, state)
    return {}


def install_objects(inline):
    if not inline:
        return ''
    return f"""
import base64,uuid
{MATCHES}
for checksum,content in {inline!r}.items():
 if matches(checksum):continue
 data=base64.b64decode(content,validate=True)
 if hashlib.sha256(data).hexdigest()!=checksum:raise ValueError('差量传输对象损坏：'+checksum)
 temp=root/'objects'/('.'+uuid.uuid4().hex)
 try:
  temp.write_bytes(data)
  temp.replace(root/'objects'/checksum)
 finally:temp.unlink(missing_ok=True)
"""


def submit(args):
    target = git('rev-parse', '--verify', args.revision + '^{commit}').decode().strip()
    tree = git('rev-parse', target + '^{tree}').decode().strip()
    reserve = args.reserve_gib << 30
    local_pal = ROOT / PAL
    script = sha(WORKER)
    spec = dict(commit=target, tree=tree, pal=sha(local_pal), catalog=hashlib.sha256(git('show', target + ':' + CATALOGUE)).hexdigest(),
                script=script, jdk=args.jdk, goal=args.goal, tests=sorted(set(args.tests)),
                workers=args.workers, jvmargs=args.jvmargs, reserve=reserve,
                required={path: hashlib.sha256(git('show', target + ':' + path)).hexdigest()
                          for path in ['src/main/resources/assets/yuanxian/font/brush.ttf', *args.require]})
    prior = probe(args, spec)
    spec['tools'] = prior['environment']
    ident = key(spec)
    if prior['ident'] != ident:
        raise RuntimeError('远端和本地的作业编号不一致')
    print('作业编号：' + ident, flush=True)
    if prior['existing'] and not args.retry:
        result = status(args.session, ident)
    else:
        result = launch(args, prior, spec)
    if args.goal in ('yxBundle', 'yxDist'):
        from .bundle import source_key
        write(BUNDLE_JOBS / (source_key(target) + '.json'),
              dict(session=args.session, job=ident, source=target))
    return result


def launch(args, prior, spec):
    target, reserve, script = spec['commit'], spec['reserve'], spec['script']
    if prior['free'] < reserve:
        raise RuntimeError('会话剩余空间不足')
    base = prior['commit']
    if args.full or (base and subprocess.run(['git', 'cat-file', '-e', base + '^{tree}'], cwd=ROOT,
                                            stderr=subprocess.DEVNULL).returncode):
        base = ''
    state = Path.home() / '.cache/yuanxian-colab' / args.session
    state.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=state) as temp:
        pack = Path(temp) / 'source.pack'
        write_pack(target, base, pack)
        pack_id = sha(pack)
        assets = {pack_id: pack, spec['pal']: ROOT / PAL, script: WORKER}
        envelope = dict(spec=spec, base=prior['base'] if base else '', base_commit=base, pack=pack_id)
        print('固定源：', target, '对象包字节：', pack.stat().st_size, '基底：', base or '空')
        inline = transfer(args.session, assets, prior, state)
        # 常规提交按作业编号去重。--retry 可能启动新的尝试，回执丢失时只能查询。
        return q(args.session, install_objects(inline) + f"""
script=root/'objects'/{script!r}
if hashlib.sha256(script.read_bytes()).hexdigest()!={script!r}:raise RuntimeError('作业脚本不完整')
result=runpy.run_path(str(script))['launch'](root,json.loads({canonical(envelope).decode()!r}),{args.retry!r})
""", replay_safe=not args.retry)


def status(session, ident):
    if not re.fullmatch('[0-9a-f]{64}', ident):
        raise ValueError('需要完整的作业编号')
    return q(session, f"""
job=root/'jobs'/{ident!r}
if not (job/'state.json').is_file():
    result=dict(phase='missing', job=job.name, exit=-1)
else:
    state=json.loads((job/'state.json').read_bytes())
    spec=json.loads((job/state['attempt']/'input.json').read_bytes())['spec']
    script=root/'objects'/spec['script']
    if hashlib.sha256(script.read_bytes()).hexdigest()!=spec['script']:raise RuntimeError('作业脚本不完整')
    result=runpy.run_path(str(script))['status'](job)
    result.update(goal=spec['goal'], pal=spec['pal'])
    log=Path(result['log'])
    with log.open('rb') as f:
        f.seek(max(0,log.stat().st_size-1400))
        result['tail']=f.read().decode(errors='replace').splitlines()[-9:]
""")


def parse_args(argv=None):
    from .catalog import JOBS, REGIONS

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('-s', '--session', required=True)
    command = parser.add_subparsers(dest='command', required=True)
    command.add_parser('status').add_argument('job')
    send = command.add_parser('submit')
    send.add_argument('--revision', default='HEAD')
    send.add_argument('--seed', default='', help='同一会话内已有、保持不变的 Git 检出目录')
    cities = [JOBS['city_' + region]['task'] for region in REGIONS]
    send.add_argument('--goal', choices=('jar', 'yxBundle', 'yxBundleTest', 'yxDist', 'yxVerifyBundle', 'yxCoreJar',
                                         'yxWorld', 'yxRules', 'yxBlocks', 'yxArt', 'yxCombat', 'yxGuide',
                                         'compileJava', *FOCUSED_TESTS, 'test', *cities,
                                         'generateRoadPorts', 'yxCapitalBase', 'yxDungeonLoot', 'yxCheckParity'), default='yxBundle',
                      help='默认 yxBundle 分包；完整包用 jar；定向测试用 test 或 ' + '、'.join(FOCUSED_TESTS))
    send.add_argument('--tests', action='append', default=[])
    send.add_argument('--require', action='append', default=[], help='额外的必要受管输入，例如采集用字体')
    send.add_argument('--jdk', default='/usr/lib/jvm/java-21-openjdk-amd64')
    send.add_argument('--workers', type=int, default=3, help='Gradle 与分城生成共用的并发上限，默认 3')
    send.add_argument('--jvmargs', default='-Xmx4g')
    send.add_argument('--reserve-gib', type=int, default=4)
    send.add_argument('--full', action='store_true', help='不依赖远端基底，发送完整当次源码对象')
    send.add_argument('--retry', action='store_true', help='重试已结束的失败请求，保留旧日志')
    args = parser.parse_args(argv)
    if not re.fullmatch('[A-Za-z0-9._-]+', args.session) or args.session in ('.', '..'):
        parser.error('会话名无效')
    if args.command == 'submit':
        if args.workers < 1:
            parser.error('--workers 必须大于零')
        if args.tests and args.goal not in ('yxBundle', 'yxDist', 'jar', 'test', *FOCUSED_TESTS):
            parser.error('只能在分包、jar、test 或定向测试入口指定测试')
        if args.goal == 'test' and not args.tests:
            parser.error('定向测试需要 --tests 指明用例')
    return args


def main():
    args = parse_args()
    if args.command == 'submit':
        print('构建目标：', args.goal, *args.tests, flush=True)
        result = submit(args)
    else:
        result = status(args.session, args.job)
    print(json.dumps(result, ensure_ascii=False, indent=2))
    return int(result.get('exit', 0) != 0)


if __name__ == '__main__':
    raise SystemExit(main())
