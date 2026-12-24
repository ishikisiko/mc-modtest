"""安装独立工作台服务；前端沿用现有静态域名，不修改8765服务或原隧道。

服务代码、访问密码和启动参数没有变化时只换网页，正在编辑掉落表的页面不会断线。
"""
from __future__ import annotations
import argparse
import json
import os
from pathlib import Path
import shlex
import shutil
import subprocess
import time

from .server import SOURCE

HERE = Path(__file__).parent
# serve.py 运行时加载的文件，改动后要重启服务。
SERVICE = ('serve.py', 'server.py', 'rules.py')
# 当前接口地址和自动更新的记录。它们属于正在运行的站点，换网页时保留。
LIVE = ('connection.json', 'status.json')


def check(site):
    if any(not (site / name).is_file() for name in ('index.html', 'catalogue.json', 'quests/index.html')):
        raise SystemExit('请先生成完整网页与目录')
    catalogue = json.loads((site / 'catalogue.json').read_text())
    if not catalogue.get('categories') or any(not v.get('portrait') for v in catalogue.get('entities', [])):
        raise SystemExit('目录缺少分类或生物三视图，请先运行 portraits 并重新生成 catalogue')


def publish(site, releases, public, label):
    """复制成一份新版本，再把网站链接一次换过去。"""
    if public.exists() and not public.is_symlink():
        raise SystemExit('部署目标已存在且不是工作台发布链接，停止覆盖')
    release = releases / f'{time.strftime("%Y%m%dT%H%M%S", time.gmtime())}-{label}'
    shutil.copytree(site, release)
    public.parent.mkdir(parents=True, exist_ok=True)
    link = public.with_name(f'.{public.name}-next')
    link.unlink(missing_ok=True)
    link.symlink_to(release)
    for name in LIVE:
        if (public / name).is_file():
            shutil.copy2(public / name, release / name)
    os.replace(link, public)


def write_changed(path, content):
    if path.is_file() and path.read_bytes() == content:
        return False
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(content)
    return True


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--repo', type=Path, required=True)
    p.add_argument('--site', type=Path, required=True)
    p.add_argument('--password-file', type=Path, required=True)
    p.add_argument('--name', default='myvillage-drop-workbench')
    p.add_argument('--port', type=int, default=8791)
    p.add_argument('--public', type=Path, default=Path.home() / '.local/share/myvillage-assets/www/drop-workbench')
    p.add_argument('--label', default=str(time.time_ns() % 1000000000), help='写进版本目录名')
    a = p.parse_args()
    repo = a.repo.resolve()
    if not (repo / SOURCE).is_file():
        raise SystemExit(f'源码仓库缺少统一掉落表：{repo / SOURCE}')
    if not a.password_file.is_file() or not a.password_file.stat().st_size:
        raise SystemExit('需要私密密码文件')
    check(a.site)
    base, state = (Path.home() / folder / a.name for folder in ('.local/share', '.local/state'))
    app, password = base / 'app', state / 'access-password'
    state.mkdir(parents=True, exist_ok=True)
    state.chmod(0o700)
    code = app / 'tools/drop_workbench'
    restart = any([write_changed(code / name, (HERE / name).read_bytes()) for name in SERVICE])
    shutil.copytree(HERE, code, dirs_exist_ok=True, ignore=shutil.ignore_patterns('__pycache__', '*.pyc'))
    (app / 'tools/__init__.py').touch()
    restart |= write_changed(password, a.password_file.read_bytes())
    password.chmod(0o600)
    publish(a.site, base / 'releases', a.public, a.label)
    command = ['/usr/bin/python3', '-m', 'tools.drop_workbench.serve', '--repo', repo, '--site', a.public,
               '--state', state, '--password-file', password, '--port', a.port]
    unit = '\n'.join(['[Unit]', 'Description=Yuanxian monster drop workbench', 'After=network-online.target', '',
                      '[Service]', 'Type=simple', f'WorkingDirectory={app}',
                      'ExecStart=' + ' '.join(shlex.quote(str(x)) for x in command), 'Restart=on-failure', 'RestartSec=3',
                      'KillMode=control-group', 'NoNewPrivileges=true', 'UMask=0077', '',
                      '[Install]', 'WantedBy=default.target', ''])
    restart |= write_changed(Path.home() / f'.config/systemd/user/{a.name}.service', unit.encode())
    if restart:
        subprocess.run(['systemctl', '--user', 'daemon-reload'], check=True)
        subprocess.run(['systemctl', '--user', 'enable', a.name + '.service'], check=True)
    # start 对已在运行的服务没有影响。
    subprocess.run(['systemctl', '--user', 'restart' if restart else 'start', a.name + '.service'], check=True)
    print(json.dumps({'service': a.name + '.service', 'restarted': restart, 'site': str(a.public), 'repo': str(repo),
                      'port': a.port, 'access_password': 'private file; value not logged'}, ensure_ascii=False))


if __name__ == '__main__':
    main()
