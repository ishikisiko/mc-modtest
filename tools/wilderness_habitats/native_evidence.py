"""观察新建修仙大陆的原生群落。固定 JAR，远离据点等待自然出生，用映射攻击验证刷新。"""
from pathlib import Path
from contextlib import ExitStack
import argparse,json,hashlib,re,time,sys
ROOT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(ROOT));sys.path.insert(0,str(ROOT/'tools'))
from tools.qianji.server import Server as BaseServer
from tools.qianzhen.realm_evidence import Client,wait,one
from tools.alchemy_quality_evidence import read_data
from tools.yunshan.game_evidence import aim
from tools.roads_smoke.run import verify_candidate
from tools.roadweaver_probe.run import write

CASES=['candidate_identity','site_layout','natural_spawning','natural_repopulation']

class Server(BaseServer):
    def cmd(self,text):return self.command(text)

class Evidence:
    def __init__(self,out,world_ref,jar):
        self.out=out;out.mkdir(parents=True,exist_ok=False);self.jar=jar
        origin=json.loads(world_ref.read_text());self.game=Path(origin['directory']).resolve()
        assert self.game.parent==ROOT/'run-fixed-progression' and self.game.name.startswith('native-')
        self.server=Server(out,self.game,origin['seed']);self.server.startup_timeout=1200
        self.report=dict(kind='east_wilderness_native',status='running',selected=CASES,completed=[],failed=[],unrun=CASES.copy(),checks=[],actions=[],commands=[],screenshots=[],cleanup=[],states=[],world=str(self.game),seed=origin['seed'],owner_visual='not_verified',owner_feel='not_verified',owner_fps='not_verified',continuous_walk='not_verified')
        self.stage='candidate_identity';self.report['source']=json.loads((ROOT/'candidate.json').read_text())['commit'];self.report['collector_sha256']=hashlib.sha256(Path(__file__).read_bytes()).hexdigest();self.save()
    def save(self):write(self.out/'report.json',self.report)
    def action(self,kind,**detail):
        self.report['actions'].append(dict(time=time.monotonic(),kind=kind,**detail));self.save()
    def rc(self,command):
        if command.startswith(('kill ','damage ','summon ')):raise AssertionError('刷新需要原生出生和真实攻击')
        reply=self.server.command(command);self.report['commands'].append(dict(command=command,reply=reply));self.save();return reply
    def state(self):
        value=one(self.rc('yuanxian habitat'),'HABITAT ');self.report['states'].append(value);self.save();return value
    def check(self,name,passed,detail):
        self.report['checks'].append(dict(name=name,passed=bool(passed),detail=detail));self.save()
        if not passed:raise AssertionError(name+': '+repr(detail))
    def done(self,name):
        self.report['completed'].append(name)
        self.report['unrun']=[x for x in self.report['selected'] if x not in self.report['completed']];self.save()
    def begin(self,name):self.stage=name;self.report['current']=name;self.save()
    def fixture(self,client,position,target):
        client.close_screen();yaw,pitch=aim(position,target)
        self.rc(f'tp {client.name} '+' '.join(f'{x:.6f}'for x in [*position,yaw,pitch]));self.action('fixture_position',player=client.name,position=position,target=target)
    def visit(self,client,site,distance=44):
        x,y,z=site['x'],site['y'],site['z'];self.rc(f'forceload add {x-32} {z-32} {x+64} {z+32}')
        reply=self.rc(f'execute positioned {x+distance} 0 {z} positioned over world_surface run tp {client.name} ~ ~ ~')
        self.check('玩家准备位置',client.name in reply,reply)
        wait(lambda:self.server.command(f'execute if loaded {x} {y} {z}'),lambda text:'Test passed' in text,120,'区块加载')
    def selector(self,site,limit=True):
        x,y,z=site['x'],site['y'],site['z']
        order=',sort=nearest,limit=1' if limit else ''
        return f'@e[x={x},y={y},z={z},distance=..80{order},nbt={{NeoForgeData:{{yuanxian_habitat:{{site:"{site["id"]}"}}}}}}]'
    def member(self,site):
        response=self.server.command(f'data get entity {self.selector(site)} UUID')
        m=re.search(r'\[I;\s*(-?\d+),\s*(-?\d+),\s*(-?\d+),\s*(-?\d+)\]',response)
        if not m:return None
        return '[I;'+','.join(m.groups())+']'
    def populate(self,site):
        return wait(lambda:self.member(site),bool,180,'等待自然生成：'+site['id'])
    def start_client(self,stack,label):
        self.server.start()
        for cmd in ('gamerule doMobSpawning true','difficulty normal','gamerule mobGriefing false','weather clear','time set noon'):
            self.rc(cmd)
        client=stack.enter_context(Client(self,self.server,'EastWitnessA',label,prebuilt_resources=True,heap='4g'))
        for cmd in (f'op {client.name}', f'gamemode creative {client.name}',
                    f'effect give {client.name} minecraft:resistance infinite 4 true',
                    f'item replace entity {client.name} hotbar.0 with yuanxian:xuantie_sword',
                    f'attribute {client.name} minecraft:generic.attack_damage base set 1000'):
            self.rc(cmd)
        client.guard();client.game.xdo('key','1');self.action('mapped_hotbar',player=client.name,slot=1)
        return client
    def run(self):
        try:
            self.report['identity']=verify_candidate(self.jar);self.done('candidate_identity')
            with ExitStack() as stack:
                self.begin('site_layout');client=self.start_client(stack,'natural')
                sites=self.state()['sites']
                samples={kind:next(s for s in sites if s['kind']==kind) for kind in ('wolf_den','lizard_shelf','spore_grove','bandit_camp')}
                self.done('site_layout')
                self.begin('natural_spawning')
                for site in samples.values():
                    self.visit(client,site);receipt=self.populate(site)
                    self.check('原生生成 '+site['id'],bool(receipt),receipt)
                    self.rc('forceload remove all')
                self.done('natural_spawning')
                self.begin('natural_repopulation')
                site=samples['spore_grove'];self.visit(client,site);self.populate(site)
                self.rc('gamerule doMobSpawning false')
                self.rc(f'gamemode survival {client.name}')
                dead=[];deadline=time.monotonic()+60
                while uid:=self.member(site):
                    if time.monotonic()>deadline:raise TimeoutError('无法用映射攻击清理已出生的灯孢')
                    position=read_data(self.rc(f'data get entity {self.selector(site)} Pos'))
                    self.fixture(client,[position[0]+2,position[1],position[2]], [position[0],position[1]+.65,position[2]])
                    client.guard();self.action('mapped_attack_hold',player=client.name,seconds=1.4,uuid=uid)
                    client.game.xdo('mousedown','1')
                    try:time.sleep(1.4)
                    finally:client.game.xdo('mouseup','1')
                    if uid!=self.member(site):dead.append(uid)
                self.check('实际清理后无存活成员',bool(dead),dead)
                self.rc(f'gamemode creative {client.name}');self.visit(client,site)
                self.rc('gamerule doMobSpawning true');new=self.populate(site)
                self.check('同一天自然刷新新成员',new not in dead,new);self.done('natural_repopulation')
            self.report['status']='passed'
        except BaseException as error:
            self.report['status']='failed';self.report['failed'].append({'case':self.stage,'error':repr(error)});raise
        finally:
            try:self.server.command('forceload remove all')
            except Exception:pass
            self.server.stop();self.save()


def main():
    p=argparse.ArgumentParser();p.add_argument('--out',type=Path,required=True);p.add_argument('--world-ref',type=Path,required=True)
    p.add_argument('--jar',type=Path,required=True);a=p.parse_args()
    Evidence(a.out.resolve(),a.world_ref.resolve(),a.jar.resolve()).run()

if __name__=='__main__':main()
