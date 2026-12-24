#!/usr/bin/env python3
"""五行战技作者入口。生成秘籍、配方、战斗数据、伤害类型和中文指南；--check 不写入。"""
from __future__ import annotations
import argparse
import json
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = Path('tools/elemental_arts/arts.json')
DATA = Path('src/main/resources/data/yuanxian')
ELEMENTS = {'metal', 'wood', 'water', 'fire', 'earth'}
ROLES = {'basic', 'ward', 'burst', 'field', 'escape'}
META = {'name', 'description', 'grade', 'minimum_realm', 'study_points', 'previous'}


def dump(value):
    return json.dumps(value, ensure_ascii=False, indent=2) + '\n'


def validate_combos(doc):
    if set(doc['combos']) != ELEMENTS:
        raise ValueError('五系都需要有掐诀普攻')
    for element, combo in doc['combos'].items():
        if not 1 <= combo['range'] <= 48 or not 2 <= len(combo['steps']) <= 5:
            raise ValueError('掐诀的射程或段数无效')
        for index, step in enumerate(combo['steps']):
            for key, limit in [('windup_ticks', 100), ('recovery_ticks', 100),
                               ('maximum_targets', 12), ('rays', 3)]:
                value = step.get(key, 1) if key in ('maximum_targets', 'rays') else step[key]
                if type(value) != int or not 1 <= value <= limit:
                    raise ValueError(f'{element} 第 {index+1} 段：{key} 无效')
            if not 0 < step['damage_multiplier'] <= 4 or not .1 <= step.get('radius', 1) <= 12:
                raise ValueError('掐诀的伤害或范围无效')
            if step.get('shape', 'bolt') not in {'bolt', 'burst', 'return', 'impact'}:
                raise ValueError('未知的掐诀收尾方式')
            if step.get('harvest') and (index != len(combo['steps']) - 1 or step.get('dot', True)):
                raise ValueError('收尾结算持续伤害时不能再次寄种或叠加灼痕')
    for focus in doc['focus_items'].values():
        if any(not 1 <= focus[key] <= 2 for key in ('damage', 'reach', 'width')):
            raise ValueError('法器增幅超出范围')


def validate(doc):
    if doc['schema'] != 1 or {s['element'] for s in doc['schools']} != ELEMENTS:
        raise ValueError('五系定义必须齐全')
    arts = doc['arts']
    validate_combos(doc)
    if len({a['id'] for a in arts}) != len(arts):
        raise ValueError('五行战技 ID 重复')
    for element in ELEMENTS:
        expected = ROLES | ({'aura'} if element == 'fire' else set())
        if sorted(a['role'] for a in arts if a['element'] == element) != sorted(expected):
            raise ValueError('每系需要常用、护体、爆发、范围与遁法各一门，火系另有火环')
    for a in arts:
        if a['shape'] not in {'bolt', 'ray', 'self', 'cone', 'burst', 'field'}:
            raise ValueError('未知几何形状')
        if (a['role'] in ('ward','escape','aura')) != (a['shape'] == 'self'):
            raise ValueError('护体、遁法和火环须为自身施法')
        for key, low, high in [('qi_cost',1,1000),('cooldown_ticks',20,1200),('windup_ticks',1,100),
                              ('pulse_interval_ticks',1,100),('pulses',1,16 if a['role']=='escape' else 7),('recovery_ticks',1,100),
                              ('maximum_targets',1,12),('grade',1,4),('study_points',1,100000),
                              ('slow_ticks',0,100),('slow_amplifier',0,2),('armor_break_ticks',1,400),
                              ('ward_ticks',0,200),('ward_ticks_per_charge',0,100)]:
            if type(a[key]) is not int or not low <= a[key] <= high:
                raise ValueError(f'{a["id"]}: invalid {key}')
        for key, low, high in [('range',1,64),('radius',.1,12),('acquire_arc_degrees',1,90),
                              ('damage_multiplier',.01,4),('ward_fraction',0,.7),('push',0,.8),
                              ('heal_per_charge',0,1),('speed_bonus',0,.5),('armor_break_fraction',0,.3)]:
            v = a[key]
            if isinstance(v,bool) or not isinstance(v,(int,float)) or not math.isfinite(v) or not low <= v <= high:
                raise ValueError(f'{a["id"]}: invalid {key}')
        if a['previous'] is not None and not any(p['id']==a['previous'] and p['element']==a['element'] and p['grade']<=a['grade'] for p in arts):
            raise ValueError('非法前置功法')
        if a['role'] == 'ward' and not (0 < a['guard_speed'] <= 1 and 0 < a['ward_fraction'] < 1
                                      and a['ward_ticks'] > 0 and a['previous']):
            raise ValueError('护身需要减伤、移动速度、余势时限及本系常用技前置')
        if a['role'] not in ('field', 'escape') and a['pulses'] != 1:
            raise ValueError('只有范围技与遁法有多段时间轴')
        if a['role'] == 'escape' and (a['pulse_interval_ticks'] != 1 or a['minimum_realm'] != 'foundation_establishment'):
            raise ValueError('遁法须为筑基招式，位移必须逐刻检查')
    for key,value in doc['rules'].items():
        if isinstance(value,bool) or not isinstance(value,(int,float)) or not math.isfinite(value) or value <= 0:
            raise ValueError('非法规则 '+key)
    if not .05 <= doc['rules']['aim_width'] <= 2 or not .5 <= doc['rules']['visual_scale'] <= 3:
        raise ValueError('射线宽度或特效尺度超出有界范围')
    if not 1 <= doc['rules']['charge_maximum'] <= 6 or doc['rules']['maximum_dots_per_caster'] > 48:
        raise ValueError('暂态状态上限无效')


def plan(root=ROOT):
    doc=json.loads((root/SOURCE).read_text());validate(doc)
    rules = json.loads((root/'tools/technique_catalogue/rules.json').read_text())
    reserved = rules['hand_written_techniques']
    if not {a['id'] for a in doc['arts']} <= set(reserved):
        raise ValueError('先向功法生成器预留 ID')
    schools={s['element']:s for s in doc['schools']}
    out={};runtime=[];lang={
        'combat.yuanxian.art.escape_blocked':'没有可安全落脚的地方。',
        'combat.yuanxian.art.escape_soil':'入地遁需要踩在泥土或岩石上。',
        'combat.yuanxian.art.escape_vine':'靠近树木或藤蔓，瞄准另一处有落脚点的树木或藤蔓。',
        'combat.yuanxian.art.escape_rooted':'被定身时无法施展这门遁法。'
    }
    guide='''---
navigation:
  title: 五行法修
  parent: topics/combat.md
  position: 40
  icon: yuanxian:manual_active_huang
---
# 五行法修

五行各系都能单独修习。常用技和护体的黄阶秘籍可按下方配方制作。玄阶及以上的秘籍可到州城天衡殿寻书。地阶秘籍还可以收集同名残卷补全。研读后打开修仙面板 <KeyBind id="key.yuanxian.open_cultivation_profile" />，在「技能」页分配按键，按 <KeyBind id="key.yuanxian.toggle_combat_mode" /> 切入修炼战斗模式。空手或手持普通物品均可施法。

## 左键掐诀

研读任意一系的常用技后，在修炼战斗模式空手按住左键即可连招。掐诀不占技能键，不耗灵力，收尾命中积一层本系势。学习多系后，默认使用已学常用技中灵根点数最高的一系。点击「技能」页右上角的「左键」切换或关闭。手持兵器时仍用兵器连招。

主手拿照水镜可以打得更远，拿赤玉葫芦可以扩大命中范围。两件法器都能提高掐诀伤害，保留各自的右键用法。绑定在技能键上的常用技仍可独立施放，每次有效命中都能积势。

'''
    for school in doc['schools']:
        guide += f"**{school['name']}**　{doc['combos'][school['element']]['description']}\n\n"
    guide+='''## 成长与配装

炼气一层：常用攻击和护体；炼气四层：本系爆发；筑基初期：固定区域的多段范围技。先修本系常用攻击，再修护体或爆发；范围技需先学爆发。各境界还可以修习[炼气与筑基绝技](./early_realm_arts.md)和[金丹绝技](./golden_core_arts.md)。

学过本系常用技，筑基后就可以研读本系遁法。绕身火环需要达到金丹期，并先学会回焰障。研读时还要满足秘籍品阶对应的灵根要求。学成后在「技能」页分配按键。遁法需要安全落脚点，遇到实墙会提前停下。

常用技和掐诀收尾每次施放最多积一层势，超时消散。爆发技消耗积蓄。五行护体在「技能」页的护身栏中选用，按住护身键时每次挡伤按量耗灵，本系积蓄会提高单次防护上限。

五行法术的伤害取决于战技基础、境界、根基与对应灵根，不受手持兵器的近战攻击力或附魔加成。射线会被墙挡住。范围技需要持续引导，敌人可以走出施法区域，施法者可以在准备期间闪身一次，随后继续施法。木法催发和火法引爆只能结算自己留下的侵蚀与灼痕。

换槽或更换手持物中断正在施放的战技；重新选择任意物品仍可施法。退出战斗模式、死亡、离线、切维度清除积蓄、护体及自己留下的持续伤害，冷却不会因这些操作刷新；服务器重启清空暂态冷却。

'''
    for a in doc['arts']:
        ident=a['id'];rid='yuanxian:'+ident;e=schools[a['element']]
        ward = a['role'] == 'ward'
        category = 'movement' if ward else 'active'
        if not ward:
            spell={k:v for k,v in a.items() if k not in META|{'id','qi_cost','cooldown_ticks'}}
            runtime.append({'id':rid,'school':'yuanxian:'+a['element']+'_arts','family':'elemental','slot':-1,
                'qi_cost':a['qi_cost'],'cooldown_ticks':a['cooldown_ticks'],'guard_reduction':0,'guard_arc_degrees':180,
                'counter_multiplier':1,'requires_ground':a['role']=='escape' and a['element']!='wood',
                'interrupt_on_damage':False,'fx_lifetime_ticks':12,
                'cast_pitch':1.1,'color':e['color'],'particle_count':24,
                'elemental':spell,'phases':[{'move':'yuanxian:basic_fist_02_horizontal_palm','shape':'ring','reach':a['radius'],
                    'arc_degrees':360,'width':.5,'height':1,'half_height':1,'damage_multiplier':a['damage_multiplier'],
                    'maximum_targets':a['maximum_targets'],'step_distance':0,
                    'reaction':{'hitstun_ticks':0,'slide_distance':0,'lift':0,'lateral_bias':0},'fx':'ring'}]})
        technique={'translation_key':'cultivation.technique.yuanxian.'+ident,'category':category,'grade':a['grade'],
            'elements':['yuanxian:'+a['element']],'school':'yuanxian:'+a['element']+'_arts',
            'requirements':{'minimum_realm':'yuanxian:'+a['minimum_realm']},
            'effects':{'active':{'skill':rid,'qi_cost':a['qi_cost'],'slots':1}},
            'study':{'points':a['study_points'],'gates':0,'gate_stability_cost':0}}
        if ward:
            technique['effects'] = {'guard': {'reduction': a['ward_fraction'], 'ranged': a['ward_fraction'],
                                              'speed': a['guard_speed'], 'reserve_ticks': a['ward_ticks']}}
        if a['previous']:technique['lineage']={'previous':'yuanxian:'+a['previous']}
        out[DATA/f'yuanxian/technique/{ident}.json']=dump(technique)
        recipe_text = ''
        if a['grade'] == rules['grades']['huang']:
            role_item = {
                'basic': 'minecraft:paper', 'ward': 'minecraft:leather', 'burst': 'minecraft:redstone',
                'field': 'minecraft:amethyst_shard', 'escape': 'minecraft:feather', 'aura': 'minecraft:blaze_rod',
            }[a['role']]
            ingredients = doc['common_ingredients'] + [{'item': e['material']}, {'item': role_item}]
            for ingredient in ingredients:
                if 'tag' in ingredient:
                    namespace, tag = ingredient['tag'].split(':')
                    tag_path = root / f'src/main/resources/data/{namespace}/tags/item/{tag}.json'
                    if not tag_path.is_file():
                        raise ValueError('Missing ingredient tag ' + ingredient['tag'])
            recipe_id = 'yuanxian:manual_' + ident
            out[DATA / f'recipe/manual_{ident}.json'] = dump({
                'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'ingredients': ingredients,
                'result': {'id': f'yuanxian:manual_{category}_huang', 'count': 1,
                           'components': {'yuanxian:technique': rid}},
            })
            out[DATA / f'advancement/recipes/manual_{ident}.json'] = dump({
                'parent': 'minecraft:recipes/root',
                'criteria': {
                    'has_book': {'trigger': 'minecraft:inventory_changed',
                                 'conditions': {'items': [{'items': 'minecraft:book'}]}},
                    'has_the_recipe': {'trigger': 'minecraft:recipe_unlocked', 'conditions': {'recipe': recipe_id}},
                },
                'requirements': [['has_book', 'has_the_recipe']], 'rewards': {'recipes': [recipe_id]},
            })
            recipe_text = f'<Recipe id="{recipe_id}" />\n\n'
        lang[technique['translation_key']]=a['name'];lang['combat.yuanxian.art.'+ident+'.description']=a['description']
        if ward:
            guide += (f'## {e["name"]} · {a["name"]}\n\n正面减伤 {a["ward_fraction"]*100:g}%。'
                      f'{a["description"]}\n\n{recipe_text}')
            continue
        distance = (f'最远 {a["range"]:g} 格' if a['role']=='escape' else
                    f'半径 {a["radius"]:g} 格，持续 {doc["rules"]["fire_ring_ticks"]/20:g} 秒' if a['role']=='aura' else
                    f'自身前方 {a["radius"]*2:g} 格扇形' if a['shape']=='cone' else
                    f'落点距离 {a["range"]:g} 格；作用半径 {a["radius"]:g} 格' if a['shape'] in ('burst','field') else
                    f'射程 {a["range"]:g} 格' if a['shape'] in ('bolt','ray') else
                    f'自身护体；推退半径 {a["radius"]:g} 格' if a['push']>0 else '自身护体')
        guide+=f'## {e["name"]} · {a["name"]}\n\n{a["description"]}\n\n灵力 {a["qi_cost"]}；冷却 {a["cooldown_ticks"]/20:g} 秒。{distance}。\n\n{recipe_text}'
    for e in doc['schools']:
        ident=e['element'];out[DATA/f'damage_type/elemental_{ident}.json']=dump({'message_id':'yuanxian.elemental_'+ident,'exhaustion':.1,'scaling':'never'})
        lang['death.attack.yuanxian.elemental_'+ident]='%1$s 被%2$s的'+e['name']+'击败了'
        lang['combat.yuanxian.elemental.'+ident]=e['charge_name']+' %s / %s'
        lang['combat.yuanxian.elemental.'+ident+'.symbol']=e['symbol']
    combos={a['id']:{k:v for k,v in doc['combos'][a['elemental']['element']].items() if k!='description'}
            for a in runtime if a['elemental']['role']=='basic'}
    out[DATA/'combat/elemental_arts.json']=dump({'schema':1,'rules':doc['rules'],'arts':runtime,
                                                'combos':combos,'focus_items':doc['focus_items']})
    # Fire damage is also recognized by vanilla fire immunity/resistance; the other four use their own typed channels.
    firetag=Path('src/main/resources/data/minecraft/tags/damage_type/is_fire.json')
    tag=json.loads((root/firetag).read_text()) if (root/firetag).exists() else {'replace':False,'values':[]}
    if 'yuanxian:elemental_fire' not in tag['values']:tag['values'].append('yuanxian:elemental_fire')
    out[firetag]=dump(tag)
    for locale in ['zh_cn','en_us']:
        p=Path(f'src/main/resources/assets/yuanxian/lang/{locale}.json');existing=json.loads((root/p).read_text())
        for a in doc['arts']:existing.pop('cultivation.technique.yuanxian.'+a['id']+'.description',None)
        existing.update(lang);out[p]=dump(existing)
    out[Path('guidebook/getting_started/elemental_arts.md')]=guide
    out[DATA/'function/elemental_arts_books.mcfunction']='# 仅给予秘籍，不改变境界或学习记录\n'+'\n'.join('yuanxian cultivation manual @s yuanxian:'+a['id'] for a in doc['arts'])+'\n'
    return out


def generate(root=ROOT,check=False):
    changed=[]
    for path,text in plan(root).items():
        p=root/path
        if not p.exists() or p.read_text()!=text:
            changed.append(path)
            if not check:p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text)
    return changed

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__);p.add_argument('--check',action='store_true');args=p.parse_args()
    changed=generate(check=args.check)
    for path in changed:print(('STALE ' if args.check else 'WROTE ')+str(path))
    raise SystemExit(int(args.check and bool(changed)))
