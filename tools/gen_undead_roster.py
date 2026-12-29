"""行尸与骸弓的单一配置导出；所有资源只能从 catalogue 与 beastgen 生成。"""
from __future__ import annotations
import argparse
import copy
import json
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
CATALOGUE=ROOT/'tools/undead_roster/catalogue.json'
TOMB_KING = "tomb_corpse_king"
def catalogue():
    """每款的招式依次为本身两招、境界变化和同类共用身手。"""
    c=json.loads(CATALOGUE.read_text())
    for v in c['variants']:
        v['moves']+=copy.deepcopy(v.pop('growth_moves',[]))
        skipped=v.pop('skip_arts',[]);turn=v.pop('rush_then',None)
        for art in copy.deepcopy(c['arts'][v['family']]):
            if art['animation'] in skipped:continue
            if art['animation']=='rush' and turn:art['then']['move']=turn
            v['moves'].append(art)
        shot=v['moves'][0]
        for m in v['moves']:
            source=m.pop('copy',None)
            if source:
                for key in ('projectile','effect'):
                    if key in shot:m[key]=shot[key]
    return c
def variants(): return catalogue()['variants']
def names(): return tuple(v['id'] for v in variants())
def entry(name): return next(v for v in variants() if v['id']==name)
def beast_data(v,c):
    moves=[]
    for a in v['moves']:
        m={k:copy.deepcopy(a[k]) for k in ('animation','total_ticks','windup_ticks','turn_lock_tick','damage_multiplier','maximum_targets','use_range','cooldown_ticks','weight','lunge','hit','knockback')}
        m.update(id='yuanxian:'+v['id']+'_'+a['animation'],active_ticks=[min(a['strike_ticks']),max(a['strike_ticks'])],immune_ticks=[0,0])
        if 'maneuver' in a:
            m['maneuver'] = copy.deepcopy(a['maneuver'])
        moves.append(m)
    return dict(schema=1,entity='yuanxian:'+v['id'],attributes=v['attributes'],chase=c['chase'][v['family']],stagger={'animation':'stagger'},moves=moves)
def validate(c):
    ids=[v['id'] for v in c['variants']]
    assert len(ids)==18 and len(set(ids))==18,'必须有两种通用款与八洲各两种'
    regions={'common','ximo','donghai','nanjiang','beiyuan','donghuang','lingyue','moyu','zhongzhou'}
    assert {(v['region'],v['family']) for v in c['variants']}=={(r,f) for r in regions for f in ('corpse','archer')}
    for v in c['variants']:
        names=[m['animation'] for m in v['moves']]
        assert len(names)>=2 and len(names)==len(set(names))
        assert all(m.get('then',{}).get('move',names[0]) in names for m in v['moves']),'接招必须指向本款的招式'
        for m in v['moves']:
            ticks=m['strike_ticks'];assert ticks==sorted(set(ticks)) and m['windup_ticks']<=ticks[0]<=ticks[-1]<m['total_ticks']
            assert 0<=m['turn_lock_tick']<ticks[0] and ticks[-1]+c['runtime']['minimum_recovery_ticks']<m['total_ticks'],'必须有锁向与收招窗口'
        assert v['spawn']['weight']>0 and v['spawn']['biomes']
    return c

def outputs(root=ROOT):
    c=validate(catalogue());res=root/'src/main/resources';out={}
    def add(p,d):out[res/p]=(json.dumps(d,ensure_ascii=False,indent=2)+'\n').encode()
    add('data/yuanxian/wilderness/undead.json',{k:v for k,v in c.items() if k not in ('arts','arts_text')})
    lang=json.loads((res/'assets/yuanxian/lang/zh_cn.json').read_text())
    index=json.loads((res/'data/yuanxian/beast/index.json').read_text())
    # Other families share this index. Replace our block in place instead of moving it to the end.
    # 尸王也使用亡灵标签，但不加入按州替换的自然生成池。
    owned = ['yuanxian:' + v['id'] for v in c['variants']] + ['yuanxian:' + TOMB_KING]
    entries = index['beasts']
    start = next((i for i, key in enumerate(entries) if key in owned), len(entries))
    index['beasts'] = entries[:start] + owned + [key for key in entries[start:] if key not in owned]
    add('data/yuanxian/beast/index.json',index)
    for tag in ('undead','sensitive_to_smite','inverted_healing_and_harm'):
        add('data/minecraft/tags/entity_type/'+tag+'.json',{'replace':False,'values':owned})
    guide=['---','navigation:','  title: 行尸与骸弓','  parent: topics/wilds.md','  position: 30','  icon: minecraft:bone','---','','# 行尸与骸弓','','行尸一路紧追，近身时突然加速。骸弓边走边找位置，被贴近就后撤。观察起手，锁定方向后变向或跳开，在收招时反击。','','通用款与八洲特色款按夜间怪物规则出现。特色款只在所属洲域出现；自然出生境界只决定一次，搬迁与重载不重抽。原版僵尸和骷髅仍会出现，数量比变体少。','','掉落沿用腐肉和骨头，不额外增加材料或配方。','']
    for family,title in (('corpse','行尸'),('archer','骸弓')):
        guide.extend(['## '+title+'的境界变化','','高境界保留低境界的全部招式。','','| 境界 | 变化 |','|---|---|',*('| '+a+' | '+b+' |' for a,b in c['arts_text'][family]),''])
    for v in c['variants']:
        n=v['id'];add(f'data/yuanxian/beast/{n}.json',beast_data(v,c))
        lang['entity.yuanxian.'+n]=v['name'];lang['item.yuanxian.'+n+'_spawn_egg']=v['name']+'刷怪蛋'
        add(f'assets/yuanxian/models/item/{n}_spawn_egg.json',{'parent':'minecraft:item/template_spawn_egg'})
        add(f'data/yuanxian/tags/worldgen/biome/has_{n}.json',{'replace':False,'values':v['spawn']['biomes']})
        add(f'data/yuanxian/neoforge/biome_modifier/add_{n}_spawns.json',{'type':'neoforge:add_spawns','biomes':'#yuanxian:has_'+n,'spawners':[{'type':'yuanxian:'+n,'weight':v['spawn']['weight'],'minCount':v['spawn']['min_count'],'maxCount':v['spawn']['max_count']}]})
        add(f'data/yuanxian/loot_table/entities/{n}.json',{'type':'minecraft:entity','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':v['loot'],'functions':[{'function':'minecraft:set_count','count':{'type':'minecraft:uniform','min':c['runtime']['loot_min'],'max':c['runtime']['loot_max']}},{'function':'minecraft:enchanted_count_increase','enchantment':'minecraft:looting','count':{'type':'minecraft:uniform','min':0,'max':1}}]}]}]})
        guide.extend(['## '+v['name']+'（'+v['region_name']+'）','',v['habitat']+'。',''])
        for move in v['moves'][:2]:guide.extend(['- '+move['name']+'：'+move['counter']])
        for realm,text in zip(('筑基','金丹','元婴'),v.get('growth',[])):guide.append('- '+realm+'起：'+text)
        guide.append('')
    encounters = json.loads((root / 'blueprints/wilderness/dungeons/encounters.json').read_text())
    title = next(form['boss'] for form in encounters['forms'] if form['id'] == 'tomb')
    labels = {
        f'entity.yuanxian.{TOMB_KING}': title,
        f'item.yuanxian.{TOMB_KING}_spawn_egg': title + '刷怪蛋',
        f'entity.yuanxian.{TOMB_KING}.bossbar': '%1$s · %2$s · %3$s',
        f'entity.yuanxian.{TOMB_KING}.brace': '蓄力冲撞',
        f'entity.yuanxian.{TOMB_KING}.rush': '冲锋',
        f'entity.yuanxian.{TOMB_KING}.crash': '撞停',
        f'move.yuanxian.{TOMB_KING}_grab': '探爪',
        f'move.yuanxian.{TOMB_KING}_cleave': '劈钺',
    }
    fallback = json.loads((res / 'assets/yuanxian/lang/en_us.json').read_text())
    add('assets/yuanxian/lang/en_us.json', fallback | labels)
    add('assets/yuanxian/lang/zh_cn.json', lang | labels)
    add(f'assets/yuanxian/models/item/{TOMB_KING}_spawn_egg.json', {'parent': 'minecraft:item/template_spawn_egg'})
    add(f'data/yuanxian/loot_table/entities/{TOMB_KING}.json', {'type': 'minecraft:entity', 'pools': []})
    out[root/'guidebook/getting_started/undead_roster.md']=('\n'.join(guide).rstrip()+'\n').encode()
    return out

def main():
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--check',action='store_true');a=p.parse_args();bad=[]
    for path,data in outputs().items():
        if path.exists() and path.read_bytes()==data:continue
        if a.check:bad.append(str(path.relative_to(ROOT)))
        else:path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes(data)
    if bad:print('\n'.join('STALE '+n for n in bad));return 1
    print('undead roster: '+('up to date' if a.check else 'generated'));return 0
if __name__=='__main__':raise SystemExit(main())
