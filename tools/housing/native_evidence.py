"""隔离世界检查六套洞天住宅、望泉枣与七城 NPC 通行。玩家操作由 housing_lab.client_evidence 验证。"""
from __future__ import annotations
import argparse,json,shutil,sys,time,traceback
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2];sys.path[:0]=[str(ROOT),str(ROOT/'tools')]
from qianji.server import Server
from roads_smoke.run import verify_candidate as verify_jar
from tools.yxbuild.bundle import check_manifest, relative


def verify_candidate(path):
    if path.is_file():
        return verify_jar(path)
    import zipfile
    version = json.loads((path/'config/yuanxian/content/bundle.json').read_text())['version']
    manifest = check_manifest(path, version)
    with zipfile.ZipFile(path/relative('core', version)) as core:
        classes = ROOT/'build/classes/java/main'
        paths = {p.relative_to(classes).as_posix() for p in classes.rglob('*.class')}
        if not paths or paths != {p for p in core.namelist() if p.endswith('.class')}:
            raise ValueError('分包和运行目录的类清单不同')
        for name in paths:
            if core.read(name) != (classes/name).read_bytes():
                raise ValueError('运行类和分包不同：'+name)
    return {'bundle': manifest, 'classes': len(paths), 'runtime_classes_equal': True}



def main():
    ap=argparse.ArgumentParser(description=__doc__)
    for key in ('out','probe'):ap.add_argument('--'+key,type=Path,required=True)
    ap.add_argument('--bundle','--jar',dest='candidate',type=Path,required=True)
    ap.add_argument('--seeds',nargs='+',type=int,default=[2026111701360,2026111701361])
    ap.add_argument('--checks',choices=['all','player','npc'],default='all')
    ap.add_argument('--reuse-world',type=Path,help='复用本工具创建的隔离世界；仅用于输入未变的局部复验')
    ap.add_argument('--require-staffed-homes',action='store_true',help='在已准备本地适任散修的隔离世界中，要求各城抽检院宅均有住户')
    a=ap.parse_args()
    if a.reuse_world and len(a.seeds)!=1:ap.error('复用世界须明确指定一个种子')
    if a.require_staffed_homes and (not a.reuse_world or a.checks!='npc'):ap.error('指定院宅必有住户须复用准备好的隔离世界及 npc 检查')
    out=a.out.resolve();out.mkdir(parents=True,exist_ok=False)
    case_prefix='new_world'if a.checks=='all'else a.checks
    selected=['candidate_identity']+[f'{case_prefix}_{s}'for s in a.seeds]
    report={'status':'running','selected':selected,'completed':[],'failed':[],'unrun':selected.copy(),
        'evidence':'server_command_fixture','mapped_player_input':'not_verified','owner_appearance':'not_verified','multiplayer':'not_verified',
        'checks':a.checks,'world_origin':'reused_isolated'if a.reuse_world else'fresh_isolated',
        'require_staffed_homes':a.require_staffed_homes}
    def save():(out/'report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n')
    def complete(stage):report['completed'].append(stage);report['unrun'].remove(stage);save()
    save();stage=selected[0]
    try:
        report['candidate']=verify_candidate(a.candidate.resolve());complete(stage)
        for number,seed in enumerate(a.seeds):
            stage=f'{case_prefix}_{seed}';case=out/str(seed);case.mkdir();game=a.reuse_world.resolve()if a.reuse_world else ROOT/'run-housing'/f'{out.name}-{seed}'
            if a.reuse_world:
                assert game.parent==(ROOT/'run-housing').resolve()and(game/'world/level.dat').is_file(),'只能复用本工具的隔离世界'
                from buildgen.nbtread import read_gzipped_nbt
                _,data=read_gzipped_nbt(str(game/'world/level.dat'));assert data['Data']['WorldGenSettings']['seed']==seed,'复用世界种子不符'
            else:assert not game.exists(),'需要独立新世界'
            (game/'mods').mkdir(parents=True,exist_ok=bool(a.reuse_world));shutil.copy2(a.probe,game/'mods'/a.probe.name)
            server=Server(case,game,seed);server.startup_timeout=1200;server.readiness_command='list'
            def command(action,index=0,npc=False,allow_running=False):
                prefix = 'npc_housing_probe' if npc else 'housing_probe'
                suffix = f' {index}' if npc or action == 'template' else ''
                reply = server.command(f'{prefix} {action}{suffix}')
                path=game/f'{"npc-housing-probe"if npc else"housing-probe"}-{action}-{index}.json'
                if not path.exists():raise AssertionError(reply)
                result=json.loads(path.read_text());(case/path.name).write_text(json.dumps(result,ensure_ascii=False,indent=2))
                assert result['status']=='passed'or allow_running and result['status']=='running',result
                assert all(c['passed']for c in result.get('checks',[])),result
                return result
            def loaded(box,y):
                x,z,e,f=box;server.command(f'forceload add {x} {z} {e-1} {f-1}')
                deadline=time.monotonic()+180
                while not all(server.test(f'if loaded {xx} {y} {zz}')for xx,zz in ((x,z),(e-1,f-1))):
                    if time.monotonic()>deadline:raise TimeoutError('目标区块未加载')
                    time.sleep(1)
                # FULL 与实体 tick 是两个阶段，执事还需要一次服务器事件周期。
                server.command('tick sprint 40t');time.sleep(1)
            try:
                server.start()
                info = command('info')
                if number == 0 and a.checks != 'npc':
                    for i in info['choices']:
                        command('template', i)
                    command('orchard')
                for i in range(7)if a.checks!='player'else():
                    server.command('forceload remove all');description=command('info',i,npc=True);outside=description['outside'];inside=description['inside'];ox,oy,oz=outside;ix,iy,iz=inside
                    # 包含整套住宅及其路口，不能用传送把 NPC 直接放到终点。
                    box=description['housing']['bounds'];base_x,_,base_z=description['origin']
                    loaded([base_x+box[0]-8,base_z+box[1]-8,base_x+box[2]+8,base_z+box[3]+8],oy)
                    server.command('tick sprint 200t');time.sleep(2);command('staffed_audit'if a.require_staffed_homes else'audit',i,npc=True)
                    if number==0:
                        command('walk',i,npc=True,allow_running=True);path=game/f'npc-housing-probe-walk-{i}.json';deadline=time.monotonic()+180
                        while True:
                            value=json.loads(path.read_text())
                            if value['status']!='running':break
                            if time.monotonic()>deadline:raise TimeoutError(value)
                            server.command('tick sprint 100t');time.sleep(.5)
                        (case/path.name).write_text(json.dumps(value,ensure_ascii=False,indent=2));assert value['status']=='passed',value
                    server.command('forceload remove all')
                    west,north,east,south=description['enclosure']
                    loaded([base_x+west,base_z+north,base_x+east,base_z+south],oy)
                    command('enclosure',i,npc=True)
                complete(stage)
            finally:
                server.stop()
        report['status']='passed'
    except BaseException as e:
        report['status']='failed';report['failed'].append({'case':stage,'error':repr(e),'traceback':traceback.format_exc()})
        if stage in report['unrun']:report['unrun'].remove(stage)
        raise
    finally:save()


if __name__=='__main__':main()
