"""main 有改动时自动更新工作台网页。由用户级定时器调用，只依赖标准库。

生成在 main 固定提交的干净导出里进行，工作区未提交的改动不会进入网页。
失败时保留当前网页，并在页头显示哪个版本没有更新成功。
"""
import fcntl
import filecmp
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory
import time

SHARE = Path.home() / '.local/share'
BASE = SHARE / 'myvillage-drop-workbench'
SITE = SHARE / 'myvillage-assets/www/drop-workbench'
PASSWORD = Path.home() / '.local/state/myvillage-drop-workbench/access-password'
# 原版客户端和中文名单独存一份，Gradle 清理缓存后仍能生成。
MINECRAFT = BASE / 'minecraft'
# 和城镇预览共用一把锁，推送后两边依次生成，不同时占满处理器。
LOCK = SHARE / 'myvillage-assets/.town-preview.lock'
LABEL = 'auto'
KEEP = 5

ASSETS = 'src/main/resources/assets/yuanxian/'
INPUTS = [
    'tools', 'web/drop-workbench', 'docs/innate-fates-design.json', 'guidebook', 'modpack/config/ftbquests', 'gradle.properties',
    'blueprints/quest_realms', 'blueprints/wilderness/habitats.json', 'equipment/poses.json',
    'src/main/java/com/example/yuanxian', 'src/main/resources/data',
    *(ASSETS + name for name in ('beast', 'blockstates', 'font/brush.ttf', 'lang', 'models', 'npc', 'textures',
                                 'immortal_equipment')),
]


def git(*args):
    return subprocess.check_output(['git', *args], text=True).strip()


def write_status(value):
    temp = SITE.resolve() / '.status.json'
    temp.write_text(json.dumps(value, ensure_ascii=False) + '\n')
    os.replace(temp, SITE / 'status.json')


def files(site):
    # ZIP 带打包时间，内容就是 entities 里的图片，不必另外比较。
    skipped = {'connection.json', 'status.json', 'creature-views.zip'}
    return {name for path in site.rglob('*') if path.is_file() and (name := path.relative_to(site).as_posix()) not in skipped}


def same(site, live):
    names = files(site)
    return names == files(live) and all(filecmp.cmp(site / name, live / name, shallow=False) for name in names)


def build(commit, source):
    """在 source 里导出固定提交并生成整个网站。"""
    archive = source / 'source.tar'
    subprocess.run(['git', 'archive', '--output', archive, commit, '--', *INPUTS], check=True)
    subprocess.run(['tar', '-xf', archive, '-C', source], check=True)
    archive.unlink()
    drafts = source / 'reports/drop-workbench'
    site = drafts / 'site'
    # 以线上的生物图为底，portraits 只重画模型或贴图有变化的生物。
    shutil.copytree(SITE / 'entities', drafts / 'portraits/entities')
    portraits = {v['id']: v['portrait'] for v in json.loads((SITE / 'catalogue.json').read_text())['entities']}
    (drafts / 'portraits/manifest.json').write_text(json.dumps(portraits))
    client = MINECRAFT / 'artifacts/minecraft_1.21.1_client.jar'

    def run(tool, *args):
        subprocess.run([sys.executable, '-m', f'tools.drop_workbench.{tool}', *args], cwd=source, check=True)

    catalogue = ('catalogue', '--client', client, '--assets-cache', MINECRAFT / 'assets', '--out', site)
    # 先生成生物清单，画完图和任务书后再汇总。
    run(*catalogue)
    run('portraits', '--client', client)
    run('quests', '--cache', MINECRAFT)
    run('equipment', '--client', client)
    run(*catalogue)
    return site


def update(commit):
    # 上次被中途关机打断时会留下导出的源码。
    for old in BASE.glob('.build-*'):
        shutil.rmtree(old)
    with TemporaryDirectory(dir=BASE, prefix='.build-') as temp:
        source = Path(temp)
        site = build(commit, source)
        if same(site, SITE):
            return False
        subprocess.run([sys.executable, '-m', 'tools.drop_workbench.install', '--repo', Path.cwd(), '--site', site,
                        '--password-file', PASSWORD, '--label', LABEL], cwd=source, check=True)
    # 只清理自动更新留下的旧版本，手工安装的不动。
    for old in sorted((BASE / 'releases').glob('*-' + LABEL))[:-KEEP]:
        if old != SITE.resolve():
            shutil.rmtree(old)
    return True


def main():
    with LOCK.open('a') as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        commit = git('rev-parse', 'refs/heads/main')
        inputs = hashlib.sha256(git('ls-tree', '-r', '-z', commit, '--', *INPUTS).encode()).hexdigest()
        path = SITE / 'status.json'
        status = json.loads(path.read_text()) if path.is_file() else {}
        failed = status.pop('failed', None)
        if status.get('inputs') == inputs:
            if failed:
                write_status(status)
            return
        # 同一份输入失败后，一小时内不再重试。
        if failed and failed['inputs'] == inputs and time.time() - failed['at'] < 3600:
            return
        version = re.search(r'^mod_version=(\S+)$', git('show', f'{commit}:gradle.properties'), re.M)[1]
        attempt = dict(inputs=inputs, commit=commit, version=version, at=time.time())
        try:
            changed = update(commit)
        except Exception:
            write_status({**status, 'failed': attempt})
            raise
        write_status(attempt)
        print('已更新工作台' if changed else '网页内容没有变化', version, commit, flush=True)


if __name__ == '__main__':
    main()
