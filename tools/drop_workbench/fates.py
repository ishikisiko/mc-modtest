"""从实际注册的先天天命、效果数表和中文资源生成工作台目录。"""
from pathlib import Path
import re

from .techniques import blocks, element_name, fraction_percent, multiplier, read_json, registry


def duration(ticks):
    return f'{ticks / 20:g} 秒'


def effect_value(key, value):
    if key.endswith(('_ticks', '_cooldown')):
        return duration(value)
    if key.endswith('_range'):
        return blocks(value)
    if key.endswith('_initial_aptitude'):
        return f'{value:g} 点'
    if key.endswith('_aptitude_points'):
        return f'{value:+g} 点'
    if key in ('spear_line_multiplier', 'fist_parry_limit'):
        return multiplier(value)
    if key.endswith('_targets'):
        return f'{value:g} 个'
    if key == 'muster_volleys':
        return f'{value:g} 轮'
    if key == 'muster_target_hits':
        return f'{value:g} 次'
    if key == 'crafting_mean_shift':
        return f'{value:+g}'
    if key == 'crafting_variance_multiplier':
        return multiplier(value)
    if key == 'sword_max_stacks':
        return f'{value:g} 层'
    if key in ('air_dodge', 'fire_burst_hits'):
        return f'{value:g} 次'
    if key in ('bones_knockback_radius', 'bones_knockback_strength'):
        return f'{value:g}'
    if key.endswith('_resistance'):
        return f'{value * 100:+g} 个百分点'
    if key.endswith(('_threshold', '_fraction', '_chance', '_multiplier')) or key == 'hunter_recovery':
        return fraction_percent(value)
    return f'{value * 100:+g}%'


def mechanism_sections(data, labels, rework):
    martial = read_json(data / 'fates/martial.json')
    realms = registry(data, 'realm')
    names = {key: labels[v['translation_key']] for key, v in realms.items()}
    stages = rework['stages']
    gift = rework['opening']
    quality = labels[f"forging.yuanxian.quality.{gift['quality']}"]
    growth = read_json(data / 'fates/everlasting.json')
    bodies = read_json(data / 'fates/spirit_bodies.json')
    adaptation = bodies['adaptation']
    phoenix = bodies['phoenix']

    def item_names(items):
        return '、'.join(labels['item.' + item.replace(':', '.')] for item in items)

    return {
        'beast_forms': {
            'title': '拳形与领悟条件',
            'text': '在 H → 先天切换拳形。刚领悟的拳形会自动装备，换拳形不会重置冷却。',
            'columns': ['拳形', '领悟条件', '动作', '伤害', '目标上限'],
            'rows': [
                [title, condition, effect, multiplier(martial[key]['damage']) + (' × 2' if key == 'wolf' else ''),
                 martial[key]['targets']]
                for key, title, condition, effect in (
                    ('wolf', '狼形', '初始掌握', '侧扑后连挥两爪'),
                    ('tiger', '虎形', '雷角山君撞柱低头时击中雷角', '腾跃后落地雷震'),
                    ('ape', '猿形', '背碑石猿落碑后击中背部榫窝', f"砸地，额外削韧 {martial['ape']['poise']} 点"),
                    ('dragon', '螭形', '回潮螭退潮时击中外露的鳃', '将前方敌人拉到身前'),
                )
            ],
        },
        'companion_sword': {
            'title': '伴生灵剑的五个形态',
            'columns': ['形态', '本剑增伤', '追击距离', '剑灵灵力上限', '命中回灵', '出剑间隔', '可传剑法'],
            'rows': [
                [names[s['realm']], '+' + fraction_percent(s['sword_bonus']), blocks(s['reach']),
                 s['capacity'], s['charge'], duration(s['interval']), f"{s['lessons']} 门"]
                for s in stages
            ],
        },
        'sacred_heart': {
            'title': '厚土圣胎与厚土镇岳经',
            'technique': 'yuanxian:sacred_earth_heart',
            'columns': ['境界', '常驻土伤', '常驻土抗', '装备后生命', '装备后肉身防御'],
            'rows': [
                [names[s['realm']], '+' + fraction_percent(s['earth_bonus']),
                 f"{s['earth_resistance'] * 100:+g} 个百分点", f"{s['health']:+g}", f"{s['defense']:+g}"]
                for s in stages
            ],
        },
        'opening_gift': {'title': '开局物资', 'facts': [
            (quality + '武器（任选一件）', item_names(gift['weapons'])),
            (quality + '防具', item_names(gift['armor'])),
            ('丹药与灵石', f"下品养元丹 × {gift['pills']}、下品灵石 × {gift['stones']}"),
        ]},
        'everlasting': {
            'title': '寿元与属性成长',
            'facts': [('寿元上限', '+' + fraction_percent(growth['lifespan_bonus'])),
                      ('每次结算', f"{growth['credit_step']:g} 点")],
            'columns': ['境界', '每年生命上限', '每年肉身防御', '每年自身攻击'],
            # EverlastingRules.at 对尚未配置的大境界返回零增量。
            'rows': [[names[key], *growth['yearly'].get(key, (0, 0, 0))]
                     for key in sorted(realms, key=lambda k: realms[k]['sort_order'])],
        },
        'jingang_adaptation': {'title': '金刚适应', 'facts': [
            ('每获得 1 点适应所需的生命损失', '最大生命的 ' + fraction_percent(adaptation['health_fraction_per_point'])),
            ('单次攻击最多积累', f"{adaptation['maximum_points_per_action']} 点"),
            ('各类适应合计上限', f"{adaptation['capacity']} 点"),
            ('每点适应增加的同类防御', '肉身防御的 ' + fraction_percent(adaptation['defense_fraction_per_point'])),
            ('脱战后开始衰减', duration(adaptation['combat_timeout_ticks'])),
            ('满值衰减至零', duration(adaptation['decay_ticks'])),
        ]},
        'phoenix': {'title': '火种与涅槃', 'facts': [
            ('初始火种 / 上限', f"{phoenix['initial_reserve']} / {phoenix['capacity']} 点"),
            ('每秒恢复火种', f"平时 {phoenix['natural_per_second']} 点，{blocks(phoenix['warm_radius'])}内有热源时"
             f" {phoenix['warm_per_second']} 点"),
            ('涅槃所需火种', f"{phoenix['rebirth_cost']} 点"),
            ('余烬凝聚时间', duration(phoenix['ember_ticks'])),
            ('涅槃后的生命', '最大生命的 ' + fraction_percent(phoenix['rebirth_health_fraction'])),
        ]},
    }


def ability_section(ability, rework):
    section = {'title': '主动技能 · ' + ability['name'], 'text': ability['description']}
    if ability['id'] == 'yuanxian:sword_command':
        sword = rework['sword']
        section['facts'] = [
            ('灵剑出击', f"每次普通出剑消耗 {sword['strikeCost']} 点剑灵灵力。主人用剑造成实际伤害时回灵，"
             f"每 {duration(sword['chargeTicks'])}最多触发一次。"),
            ('传授剑法', '在 H → 功法 → 驭剑令中选择已学剑法。剑灵和主人各自计算耗灵与冷却。'),
            ('化神形态', f"潜行施放，消耗 {sword['volleyCost']} 点剑灵灵力，四柄旧剑形协战 "
             f"{duration(sword['volleyTicks'])}，冷却 {duration(sword['volleyCooldown'])}。"),
            ('试剑目标', '境界不低于灵剑下一形态的敌人'),
            ('进化条件', '主人与灵剑须各用剑击伤同一名敌人，合计打掉目标至少'
             f" {fraction_percent(rework['sword_trial_fraction'])} 的最大生命。目标死亡时结算，"
             f"连续 {duration(rework['sword_trial_idle_ticks'])}未命中会清空进度。"),
        ]
    else:
        distance = {'yuanxian:muster': '刺击距离', 'yuanxian:true_form': '最远扑击距离'}.get(ability['id'], '作用半径')
        section['facts'] = [
            ('耗灵', f"灵力上限的 {fraction_percent(ability['cost_fraction'])}，向上取整，最低 {ability['minimum_cost']} 点"),
            (distance, blocks(ability['radius'])), ('冷却', duration(ability['cooldown_ticks'])),
        ]
    return section


def sword_wave(data, skill_id):
    skill = skill_id.split(':')[1]
    wave = read_json(data / f'combat/skill/{skill}.json')
    return {'title': '追加剑气', 'facts': [
        ('射程', blocks(wave['range'])), ('最多命中', f"{wave['maximum_targets']} 个目标"),
        ('伤害倍率', multiplier(wave['damage_multiplier'])),
    ]}


def insight_schools(data, labels):
    # 与 SchoolInsightRuntime 一致，只列出至少有一门功法归属的注册流派。
    used = {definition.get('school') for definition in registry(data, 'technique').values()}
    schools = registry(data, 'school')
    return '、'.join(labels[school['translation_key']] for key, school in schools.items() if key in used)


def build(root: Path):
    resources = root / 'src/main/resources'
    data = resources / 'data/yuanxian'
    labels = read_json(resources / 'assets/yuanxian/lang/zh_cn.json')
    # 设计稿只提供展示分类和品阶样式。词条、花费、品阶和效果均以注册表为准。
    design = read_json(root / 'docs/innate-fates-design.json')
    tiers = [{'name': t['name'], 'color': t['hex']} for t in design['tiers']]
    kinds = {trait['runtime_id']: trait['kind'] for trait in design['traits']}
    rework = read_json(data / 'fates/rework.json')
    mechanisms = mechanism_sections(data, labels, rework)
    abilities = read_json(data / 'combat/fate_abilities.json')['abilities']
    config = root / 'src/main/java/com/example/yuanxian/cultivation/time/CultivationServerConfig.java'
    budget = re.search(r'defineInRange\(\s*"point_budget"\s*,\s*(\d+)', config.read_text(encoding='utf-8'))
    if not budget:
        raise ValueError('找不到玩家默认天命点数配置')

    entries = []
    for key, row in registry(data, 'innate_fate').items():
        if not row.get('enabled', True):
            continue
        sections = [ability_section(a, rework) for a in abilities if a['required_fate'] == key]
        facts = []
        keywords = []
        for effect, value in row['effects'].items():
            label = labels['fate.yuanxian.effect.' + effect]
            if effect in mechanisms:
                sections.append(mechanisms[effect])
            if effect in mechanisms or effect in ('sect_kinship', 'harm_immunity'):
                # 开关的效果已由说明或数表展示，名称仍可用来检索。
                keywords.append(label)
            else:
                facts.append((label, effect_value(effect, value)))
        if 'spear_line_multiplier' in row['effects']:
            facts.append(('对首领额外削韧', f"{read_json(data / 'fates/martial.json')['line_boss_poise']} 点"))
        if 'derived_skill' in row:
            sections.append(sword_wave(data, row['derived_skill']))
        if 'school_study' in row['effects']:
            facts.append(('可选流派', insight_schools(data, labels)))
        if row.get('element'):
            element = element_name(labels, row['element'])
            facts.append(('抽取条件', f"{element}灵根至少 {row.get('minimum_aptitude', 0)} 点，"
                          f"灵根不超过 {row.get('maximum_roots', 5)} 种"))
        entries.append({
            'id': key, 'name': labels[row['translation_key']], 'description': labels[row['description_key']],
            'tier': row['tier'], 'cost': row['cost'], 'kind': kinds.get(key, '其他'),
            'npc_eligible': row.get('npc_eligible', True),
            'facts': facts, 'sections': sections, 'keywords': keywords,
        })
    return {
        'tiers': tiers, 'player_budget': int(budget[1]),
        'npc_budget': read_json(data / 'fates/npc_rules.json')['point_budget'],
        'fates': sorted(entries, key=lambda entry: -entry['tier']),
    }
