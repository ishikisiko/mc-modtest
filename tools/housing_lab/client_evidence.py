"""在住宅检查专用世界用两名玩家验证归府符、石坪选房、异岛权限和重启续建。"""
from pathlib import Path
from contextlib import ExitStack
import argparse
import json
import os
import secrets
import shutil
import subprocess
import sys
import time
import traceback

ROOT = Path(__file__).resolve().parents[2]
sys.path[:0] = [str(ROOT), str(ROOT / 'tools')]
from combat_capture.session import CLIENT_OPTIONS, merge_options
from combat_capture.xgame import Game
from housing.native_evidence import verify_candidate
from qianji.server import Server
from roadweaver_probe.run import terminate, write

OWNER = 'HouseReview'
FRIEND = 'HouseGuest'
VOID = 'yuanxian:dongtian'


def wait(predicate, timeout, label):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        result = predicate()
        if result:
            return result
        time.sleep(.5)
    raise TimeoutError(label)


def client(stack, server, probe, out, name, attempt):
    directory = ROOT / 'run-housing-client' / secrets.token_hex(5)
    (directory / 'mods').mkdir(parents=True)
    shutil.copy2(probe, directory / 'mods' / probe.name)
    display = next(':' + str(i) for i in range(91, 150) if not Path(f'/tmp/.X11-unix/X{i}').exists())
    log = stack.enter_context((out / f'{name}-{attempt}.log').open('w'))

    def launch(command, **kwargs):
        p = subprocess.Popen(command, cwd=ROOT, stdout=log, stderr=subprocess.STDOUT,
                             stdin=subprocess.DEVNULL, start_new_session=True, **kwargs)
        stack.callback(terminate, p)
        return p

    xvfb = launch(['Xvfb', display, '-screen', '0', '1280x720x24', '+extension', 'GLX', '+render', '-noreset'])
    merge_options(directory / 'options.txt', {**CLIENT_OPTIONS, 'lang': 'zh_cn', 'guiScale': '2',
                                              'renderDistance': '5', 'maxFps': '24'})
    proc = launch(['./gradlew', '-I', 'tools/qianji/client.init.gradle', 'runClient', '-x', 'compileJava',
                   '-x', 'processResources', '--no-daemon', '--max-workers=2', '-Dorg.gradle.jvmargs=-Xmx3g',
                   f'-Pcombat_smoke_game_dir={directory.relative_to(ROOT)}', f'-Pcombat_smoke_username={name}',
                   f'-Pcombat_smoke_server=127.0.0.1:{server.sport}'],
                  env=dict(os.environ, DISPLAY=display, LIBGL_ALWAYS_SOFTWARE='1', LP_NUM_THREADS='2'))

    def joined():
        if proc.poll() is not None or xvfb.poll() is not None:
            raise RuntimeError(f'{name} 客户端提前退出')
        return name in server.command('list')

    wait(joined, 720, name + ' 未能加入')
    game = Game(display, directory / 'logs/latest.log', size=(1280, 720))

    def save_failure(error_type, error, tb):
        if error is not None:
            try:
                game.save_png(game.grab_raw(), out / f'{name}-{attempt}-failed.png')
            except Exception as capture_error:
                print('客户端画面未能保存：', capture_error, flush=True)
        return False

    stack.push(save_failure)
    if not game.wait_ingame(120) and not game.recover_grab():
        raise RuntimeError(name + ' 未取得鼠标')
    window = game.xdo('getwindowfocus').strip()
    game.xdo('windowsize', window, '1280', '720')
    game.xdo('windowmove', window, '0', '0')
    time.sleep(2)
    return game


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument('--world', type=Path, required=True)
    ap.add_argument('--out', type=Path, required=True)
    ap.add_argument('--bundle', '--jar', dest='candidate', type=Path, required=True)
    ap.add_argument('--probe', type=Path, required=True)
    args = ap.parse_args()
    world = args.world.resolve()
    assert world.parent == ROOT / 'run-housing' and (world / 'world/level.dat').is_file(), '只复用本轮自有世界'
    out = args.out.resolve()
    out.mkdir(parents=True, exist_ok=False)
    config = world / 'world/serverconfig/yuanxian-housing-server.toml'
    original = config.read_bytes() if config.exists() else None
    server = Server(out, world)
    server.readiness_command = 'list'
    server.view_distance = 6
    report = {'completed': [], 'actions': [], 'status': 'running', 'owner_visual_acceptance': 'not_verified'}
    stage = 'candidate'
    screens = {}

    def complete():
        report['completed'].append(stage)
        print(stage, 'passed', flush=True)
        write(out / 'report.json', report)

    def snapshot(name, action='status'):
        path = world / f'housing-probe-{action}-0.json'
        path.unlink(missing_ok=True)
        reply = server.command(f'execute as {name} run housing_probe {action}')
        assert path.is_file(), reply
        row = json.loads(path.read_text())
        assert row['status'] == 'passed' and row['player'] == name, row
        return row

    def picture(name, file):
        time.sleep(1.5)
        screen = screens[name]
        screen.save_png(screen.grab_raw(), out / (file + '.png'))

    def click(name, purpose, x=None, y=None):
        screen = screens[name]
        if x is None:
            screen.require_ingame(purpose)
            screen.xdo('click', '3')
        else:
            assert screen.pointer_grabbed() is False, purpose
            screen.xdo('mousemove', str(x), str(y))
            screen.xdo('click', '1')
        report['actions'].append({'who': name, 'purpose': purpose, 'xy': [x, y]})
        time.sleep(.8)

    def menu(name):
        server.command(f'execute as {name} at @s run tp @s ~ ~ ~ 0 78')
        time.sleep(.6)
        click(name, '空手右键石坪')
        wait(lambda: screens[name].pointer_grabbed() is False, 12, '石坪没有打开选房页')

    def arrived(name, dimension):
        def check():
            row = snapshot(name)
            return row if row['dimension'] == dimension else None
        result = wait(check, 180, name + ' 未到达 ' + dimension)
        wait(lambda: screens[name].pointer_grabbed() is True, 60, '过场尚未结束')
        time.sleep(2)
        return result

    def back(name, departure):
        menu(name)
        click(name, '返回来处', 182, 662)
        state = arrived(name, 'minecraft:overworld')
        assert 'outside' not in state, state
        assert all(abs(state['position'][axis] - departure[axis]) < .01 for axis in 'xyz'), state
        report[name + '_returned'] = state

    try:
        report['candidate'] = verify_candidate(args.candidate.resolve())
        complete()
        stage = 'two_islands'
        config.parent.mkdir(parents=True, exist_ok=True)
        config.write_text('[housing]\nbuild_cost = 7\nblocks_per_tick = 128\ncurrency = "yuanxian:low_grade_spirit_stone"\n')
        server.start()
        server.command('gamerule randomTickSpeed 0')
        server.command('gamerule doDaylightCycle false')
        server.command('time set noon')
        server.command('weather clear')
        with ExitStack() as stack:
            for name, x in ((OWNER, 4), (FRIEND, 11)):
                screens[name] = client(stack, server, args.probe, out, name, 1)
                server.command(f'execute in minecraft:overworld run tp {name} {x}.5 286 4.5 0 -10')
                wait(lambda: server.test(f'if loaded {x} 285 4'), 90, '出发区块未加载')
                server.command(f'fill {x-2} 285 2 {x+2} 285 6 minecraft:stone')
                server.command(f'tp {name} {x}.5 286 4.5 0 -10')
                server.command(f'gamemode survival {name}')
                server.command(f'clear {name}')
                server.command(f'item replace entity {name} weapon.mainhand with yuanxian:talisman_dongtian 2')
                server.command(f'item replace entity {name} inventory.0 with yuanxian:low_grade_spirit_stone 9')
                time.sleep(1.5)
                before = snapshot(name)
                assert before['stack'] == 2 and before['fee'] == 7, before
                click(name, '使用归府符')
                state = arrived(name, VOID)
                assert state['stack'] == 1 and state['state'] == 'empty', state
                assert state['outside'] == before['position'], (state, before)
                report[name] = state
                screens[name].key('2')
                wait(lambda: snapshot(name)['stack'] == 0, 10, '没有切到空手')
            assert report[OWNER]['index'] != report[FRIEND]['index']
            first = report[OWNER]['position']
            second = report[FRIEND]['position']
            assert abs(first['x'] - second['x']) >= 1024 or abs(first['z'] - second['z']) >= 1024
            complete()

            stage = 'guest_and_independent_return'
            server.command(f"execute in {VOID} run tp {FRIEND} {first['x'] + 2} {first['y']} {first['z']} 0 78")
            time.sleep(2)
            click(FRIEND, '访客右键另一人的石坪')
            assert screens[FRIEND].pointer_grabbed() is True, '访客打开了他人的选房页'
            server.command(f"execute in {VOID} run tp {FRIEND} {second['x']} {second['y']} {second['z']} 0 78")
            time.sleep(2)
            back(FRIEND, report[FRIEND]['outside'])
            assert snapshot(OWNER)['outside'] == report[OWNER]['outside']
            complete()

            stage = 'mapped_placement_and_payment'
            menu(OWNER)
            picture(OWNER, 'housing-empty')
            click(OWNER, '选赤陶桥院楼', 230, 278)
            click(OWNER, '旋转九十度', 494, 576)
            click(OWNER, '向右平移一格', 498, 620)
            picture(OWNER, 'housing-placement')
            click(OWNER, '确认建造', 900, 620)
            wait(lambda: snapshot(OWNER).get('cursor', 0) > 0, 30, '尚未开始建造')
            server.command('tick freeze')
            saved = snapshot(OWNER)
            assert saved['house'] == 'chitao' and saved['turn'] == 1 and saved['state'] == 'building', saved
            assert saved['currency'] == 2, saved
            report['paused'] = saved
            complete()
            server.stop()
        screens.clear()

        stage = 'restore_and_readback'
        server.start()
        server.command('tick unfreeze')
        with ExitStack() as stack:
            screens[OWNER] = client(stack, server, args.probe, out, OWNER, 2)
            wait(lambda: snapshot(OWNER)['state'] == 'built', 120, '重启后住宅未完成')
            restored = snapshot(OWNER, 'readback')
            assert restored['outside'] == report[OWNER]['outside'] and restored['currency'] == 2, restored
            assert restored['index'] == report[OWNER]['index'] and restored['x'] == saved['x'], restored
            report['restored'] = restored
            complete()
            stage = 'blocked_return'
            server.command('forceload add 4 4')
            wait(lambda: server.test('if loaded 4 286 4'), 60, '没有加载回程位置')
            server.command('setblock 4 286 4 minecraft:gold_block')
            menu(OWNER)
            picture(OWNER, 'housing-built')
            click(OWNER, '回程点已封住时尝试返回', 182, 662)
            time.sleep(4)
            state = snapshot(OWNER)
            assert state['dimension'] == VOID and state['outside'] == report[OWNER]['outside'], state
            complete()
            stage = 'free_return'
            server.command('setblock 4 286 4 minecraft:air')
            back(OWNER, report[OWNER]['outside'])
            complete()
            stage = 'native_house_view'
            server.command(f'gamemode spectator {OWNER}')
            server.command(f"execute in {VOID} run tp {OWNER} {first['x']+60} {first['y']+54} {first['z']-27} 42 32")
            time.sleep(12)
            screens[OWNER].key('F1')
            screens[OWNER].shot(out / 'housing-native-overview.png', max_wait=12, settle=1)
            complete()
            server.stop()
        report['status'] = 'passed'
    except BaseException as error:
        report.update(status='failed', stage=stage, error=repr(error), traceback=traceback.format_exc())
        raise
    finally:
        try:
            if server.process is not None and server.process.poll() is None:
                server.stop()
        finally:
            if original is not None:
                config.write_bytes(original)
            else:
                config.unlink(missing_ok=True)
            write(out / 'report.json', report)


if __name__ == '__main__':
    main()
