"""从游戏资源导出源仙工作台的功法目录。"""
from __future__ import annotations

import json
from collections import defaultdict
from math import ceil, floor
from pathlib import Path

from tools.realm_arts_preview.build import catalogue as realm_arts


CATEGORIES = {
    'core': ('心法', '攻、防守、灵力与修炼三个栏位各可装备一门心法。'),
    'active': ('武技', '带有五行属性的剑诀仍归入剑类，施放时需要持剑。'),
    'elemental': ('五行', '学会本系常用技后，在修炼战斗模式下空手或手持照水镜、赤玉葫芦，按住左键掐诀。按 H 打开「技能」切换系别。'),
    'movement': ('身法', '在 H → 技能里各选一门闪身和护身。空中身法学成后自动生效。'),
    'legacy': ('遗迹绝技', '四处遗迹各有一门传承绝技，施展条件见招式详情。'),
}
ELEMENTAL_KINDS = {
    'basic': '常用技与普攻', 'burst': '爆发', 'field': '范围技',
    'escape': '遁法', 'aura': '火环', 'realm': '境界绝技',
}
# 沿用五行演示里的开场招式。可播放清单由实际带有 preview 的功法决定。
ELEMENTAL_OPENERS = {
    'metal': 'yuanxian:taixuan_mingzhong', 'wood': 'yuanxian:qinglian_tuori',
    'water': 'yuanxian:tianjing_daochao', 'fire': 'yuanxian:jiuyao_zhuitian',
    'earth': 'yuanxian:daoyue_zhenjiuzhou',
}
CORE_GRADES = ('mortal', 'huang', 'xuan', 'di', 'tian')
SHAPES = {
    'line': '直线', 'fan': '扇形', 'ring': '环形', 'bolt': '单体', 'ray': '射线',
    'self': '自身护体', 'burst': '落点爆发', 'cone': '前方扇形', 'field': '落点领域',
}
GROWTH_EFFECTS = {'cultivation': '修为', 'recovery': '回灵', 'damage': '伤害', 'qi_cost': '耗灵',
                  'flat_normal': '每批普通修为', 'flat_stone': '每批灵石修为', 'recovery_quarters': '自然回灵'}
HEART_SLOTS = {'attack': '攻', 'defense': '防守', 'spirit': '灵力与修炼'}
HEART_DIRECTIONS = {'sword': '剑', 'spear': '枪', 'fist': '拳掌', 'spell': '法术', 'general': '通用'}


def read_json(path):
    return json.loads(path.read_text(encoding='utf-8'))


def registry(data, name):
    return {
        f'yuanxian:{path.stem}': read_json(path)
        for path in sorted((data / 'yuanxian' / name).glob('*.json'))
    }


def seconds(ticks):
    return f'{ticks / 20:g} 秒（{ticks} tick）'


def blocks(value):
    return f'{value:g} 格'


def multiplier(value):
    return f'×{value:g}'


def percent(value):
    return f'{value:.4g}%'


def fraction_percent(value):
    return percent(value * 100)


def degrees(value):
    return f'{value:g}°'


def element_name(labels, id):
    return labels['cultivation.element.' + id.replace(':', '.')]


def heart_effect(heart, price, elements):
    base, extra, stats = [], [], []
    direction = heart['direction']
    school = HEART_DIRECTIONS[direction]
    element = '、'.join(elements) or '五行'
    weapon = direction in ('sword', 'spear', 'fist')
    trigger = heart.get('extra')

    def add(rows, label, value, unit='点'):
        if value:
            rows.append((label, f'{value:+g} {unit}'))

    if heart['slot'] == 'attack':
        add(base, '攻击', heart['attack'])
        add(base, '固定破防', heart['flat_penetration'])
        if trigger:
            if direction == 'spell':
                action = element + '法术'
            elif trigger.get('paid_only'):
                action = (school + '系' if weapon else '') + '耗灵绝技'
            elif trigger.get('art_only'):
                action = (school + '系' if weapon else '') + '绝技'
            else:
                action = (school + '系' if weapon else '') + '攻击'
            add(extra, action + '命中时的伤害基数', trigger['amount'])
    elif heart['slot'] == 'defense':
        add(base, '生命上限', heart['max_health'])
        add(base, '肉身防御', heart['defense'])
        attributes = heart.get('attributes', {})
        add(base, '护甲', attributes.get('armor', 0))
        add(base, '护甲韧性', attributes.get('armor_toughness', 0))
        add(base, '物理抗性', attributes.get('physical_resistance', 0) * 100, '个百分点')
        add(base, '击退抗性', attributes.get('knockback_resistance', 0) * 100, '个百分点')
        if trigger:
            incoming = element + '伤害' if direction == 'spell' else {
                'melee': '近战攻击', 'ranged': '投射物或五行法术', 'none': '攻击',
            }[trigger.get('guard', 'none')]
            hold = '持' + school if weapon else ''
            add(extra, hold + '受到' + incoming + '时的肉身防御', trigger['amount'])
        if shield := heart.get('shield'):
            threshold = fraction_percent(shield['health_threshold'])
            extra.extend([
                ('护盾触发', f'敌方命中使生命从高于 {threshold} 降至 {threshold} 或以下且存活'),
                ('护盾容量', f"{shield['amount']:g} 点"),
                ('护盾持续时间', seconds(shield['duration_ticks'])),
                ('护盾冷却', seconds(shield['cooldown_ticks'])),
            ])
    else:
        add(base, '灵力上限', heart['capacity'])
        add(base, '自然回灵', heart['recovery_quarters'] / 4, '点/秒')
        add(base, '每批修炼修为', heart['cultivation'])
        add(extra, '每批灵石修炼额外修为', heart.get('stone_extra', 0))
    if price:
        stats.append(('游戏内换取秘籍', f'{price:,} 颗下品灵石'))
    return {'name': '秘籍', 'stats': stats, 'base': base, 'extra': extra}


def sacred_heart_effect(stages, realm_names):
    return {
        'name': '分境界加值',
        'note': '装备这门心法时，按当前大境界增加生命上限和肉身防御。',
        'stats': [
            (realm_names[stage['realm']], f"生命上限 +{stage['health']:g} 点，肉身防御 +{stage['defense']:g} 点")
            for stage in stages
        ],
    }


def legacy_core_stats(definition, effects, world_rules, element_names):
    grade = definition['grade']
    rules = world_rules['techniques']
    base = rules['grades'][CORE_GRADES[grade]]['cultivation'] if grade else 1
    stats = [
        ('打坐修为基础倍率', multiplier(base)),
        ('自然回灵基础倍率', multiplier(base)),
    ]
    if grade and element_names:
        threshold = world_rules['roots']['element_threshold']
        names = '、'.join(element_names)
        matched = multiplier(base + rules['element_match_bonus'])
        stats.append(('五行匹配后的倍率', f'{matched}（{names}中任一对应资质达到 {threshold} 点）'))
    route = effects.get('meditation_route', 'xiaozhoutian')
    return [('行气路线', {'xiaozhoutian': '小周天'}.get(route, route)), *stats]


def movement_stats(effects, rules):
    if not effects:
        return []
    return [
        ('最大闪避距离', blocks(effects['dash_distance'])),
        ('出招途中闪身距离', blocks(rules['combatDistance'])),
        ('无敌时间', seconds(effects['invulnerable_ticks'])),
        ('完美闪避时限', seconds(rules['perfectTicks'])),
        ('地面闪避耗灵', '0 点'),
        ('空中闪避耗灵', f"{effects['qi_cost']} 点（学会凌虚步后按飞行余量闪身）"),
        ('地面与空中共享冷却', seconds(effects['cooldown_ticks'])),
    ]


def air_stats(name, rules):
    step = rules['step']
    if name == 'takong_bu':
        return [
            ('踏空次数', ' / '.join(map(str, step['count']))),
            ('每次踏空基础耗灵', f"{step['qi']} 点"),
            ('大成后普攻可悬停', seconds(step['suspendTicks'])),
        ]
    wing = rules['skyFlight' if name == 'yukong_jue' else 'floatFlight']
    rows = [('飞行余量', 'seconds', '秒'), ('平飞速度', 'speed', '格/秒'),
            ('疾飞速度', 'sprint', '格/秒'), ('空中闪身', 'dash', '格')]
    if any(wing['pursuit']):
        rows.append(('追击距离', 'pursuit', '格'))
    return [(label, ' / '.join(f'{v:g}' if v else '—' for v in wing[key]) + ' ' + unit)
            for label, key, unit in rows]


def guard_stats(guard, rules, name):
    stats = [
        ('需要手持', {'sword': '剑', 'spear': '枪', 'fist': '拳套'}.get(guard.get('weapon'), '不限')),
        ('防护方向', '全身' if guard.get('all_around') else '正面'),
        ('护体减伤', fraction_percent(guard['reduction'])),
        ('远程减伤', fraction_percent(guard['ranged'])),
        ('移动速度', fraction_percent(guard['speed'])),
        ('护身时能否出招', '能' if guard.get('casting') else '不能'),
    ]
    if name == 'buhuai_shen':
        stats.extend([('每击最多承伤', '最大生命的' + fraction_percent(rules['bodyDamageLimit'])),
                      ('最长持续时间', seconds(rules['bodyTicks']))])
    else:
        absorbed = rules['absorbedPerQi'] / guard.get('cost_scale', 1)
        stats.extend([('单次防护上限', f"{rules['guardCap']} 点来伤"),
                      ('挡伤耗灵', f'每挡下 {absorbed:g} 点消耗 1 灵力，向上取整')])
    if guard.get('reserve_ticks'):
        stats.append(('每层本系势提高上限', f"{rules['capPerCharge']} 点"))
    return stats


def wave_stats(wave, cost):
    scale = wave['charge_scale']
    release = wave['release_ticks']
    full_release = release - wave.get('charge_pose_ticks', 0)
    width, height = wave['half_width'] * 2, wave['half_height'] * 2
    return [
        ('基础耗灵', f'{cost} 点（满蓄力 {ceil(cost * scale)} 点）'),
        ('满蓄力时间', seconds(wave['charge_ticks'])),
        ('松键到出剑气', f'{seconds(release)}（满蓄力 {seconds(full_release)}）'),
        ('剑气射程', f"{blocks(wave['range'])}（满蓄力 {blocks(wave['range'] * scale)}）"),
        ('伤害倍率', f"{multiplier(wave['damage_multiplier'])}（满蓄力 {multiplier(wave['damage_multiplier'] * scale)}）"),
        ('剑气速度', f"{wave['speed']:g} 格/tick"),
        ('命中宽度', f'{blocks(width)}（满蓄力 {blocks(width * scale)}）'),
        ('命中高度', f'{blocks(height)}（满蓄力 {blocks(height * scale)}）'),
        ('剑气飞完后的恢复', seconds(wave['recovery_ticks'])),
        ('最多命中目标', str(wave['maximum_targets'])),
    ]


def weapon_stats(art, cost):
    stats = [('基础耗灵', f'{cost} 点'), ('冷却', seconds(art['cooldown_ticks']))]
    if art['requires_ground']:
        stance = '站在地面' if art['id'] == 'yuanxian:rudi_dun' else '站在地面，或学会踏空步后在空中施放'
        stats.append(('施放姿态', stance))
    if art['guard_reduction']:
        stats.extend([
            ('格挡减伤', percent(art['guard_reduction'] * 100)),
            ('格挡角度', f"{art['guard_arc_degrees']:g}°"),
            ('反击倍率', multiplier(art['counter_multiplier'])),
        ])
    return stats


def locked_sword_stats(art):
    lock = art['lock']
    phase = art['phases'][0]
    stats = [
        ('锁定距离', blocks(lock['range'])),
        ('锁定角度', degrees(lock['acquire_arc_degrees'])),
        ('首击等待', seconds(lock['first_strike_ticks'])),
        ('打击次数', str(lock['strikes'])),
        ('每段伤害倍率', multiplier(phase['damage_multiplier'])),
        ('收招时间', seconds(lock['recovery_ticks'])),
    ]
    if lock['strikes'] > 1:
        stats.extend([
            ('打击间隔', seconds(lock['strike_interval_ticks'])),
            ('末次伤害附加倍率', multiplier(lock['final_multiplier'])),
        ])
    if lock['mode'] == 'array' or lock['splash_multiplier'] > 0:
        stats.append(('范围半径', blocks(lock['radius'])))
    if lock['splash_multiplier'] > 0:
        stats.extend([
            ('最多命中目标', f"{phase['maximum_targets']} 个（含主目标）"),
            ('次级目标伤害系数', f"主目标系数的 {fraction_percent(lock['splash_multiplier'])}"),
        ])
    elif lock['mode'] == 'array':
        stats.append(('单段最多命中目标', f"{phase['maximum_targets']} 个"))
    if lock['armor_break_fraction'] > 0:
        stats.append(('护甲削弱', f"{percent(lock['armor_break_fraction'] * 100)}，持续 {seconds(lock['armor_break_ticks'])}"))
    if lock['slow_ticks'] > 0:
        stats.append(('阵内迟缓', f"{lock['slow_amplifier'] + 1} 级，每次持续 {seconds(lock['slow_ticks'])}"))
    return stats


def elemental_stats(art, rules):
    spell = art['elemental']
    shape = spell['shape']
    role = spell['role']
    stats = [
        ('起手时间', seconds(spell['windup_ticks'])),
        ('收招时间', seconds(spell['recovery_ticks'])),
    ]
    if role == 'escape':
        stats.append(('最远位移', blocks(spell['range'])))
        element = spell['element']
        if element == 'wood':
            stats.extend([('入木范围', blocks(rules['wood_entry_radius'])),
                          ('现身回复', '最大生命的 ' + fraction_percent(rules['wood_recovery_fraction']))])
        elif element == 'water':
            stats.extend([('水洼半径', blocks(spell['radius'])),
                          ('水洼持续时间', seconds(rules['water_pool_ticks'])),
                          ('水洼减速', fraction_percent(rules['water_pool_slow']))])
        elif element == 'fire':
            stats.extend([('火圈半径', blocks(spell['radius'])),
                          ('火圈持续时间', seconds(rules['fire_trail_ticks']))])
        elif element == 'earth':
            stats.append(('破土震退半径', blocks(spell['radius'])))
        if element in ('metal', 'fire'):
            stats.append(('伤害倍率', multiplier(spell['damage_multiplier'])))
    elif role == 'aura':
        stats.extend([('火环半径', blocks(spell['radius'])),
                      ('持续时间', seconds(rules['fire_ring_ticks'])),
                      ('灼伤倍率', multiplier(spell['damage_multiplier']))])
    else:
        stats.extend([
            ('效果形状', SHAPES[shape]),
            ('作用距离' if shape == 'cone' else '最远施法距离',
             blocks(spell['radius'] * 2 if shape == 'cone' else spell['range'])),
            ('单段伤害倍率', multiplier(spell['damage_multiplier'])),
            ('单段最多目标', str(spell['maximum_targets'])),
        ])
        if shape in ('burst', 'field'):
            stats.append(('范围半径', blocks(spell['radius'])))
        if spell['pulses'] > 1:
            stats.append(('段数与间隔', f"{spell['pulses']} 段，每段间隔 {seconds(spell['pulse_interval_ticks'])}"))
    if spell['slow_ticks'] > 0:
        stats.append(('迟滞时间', seconds(spell['slow_ticks'])))
    if spell['armor_break_fraction'] > 0:
        stats.append(('护甲削弱', f"{percent(spell['armor_break_fraction'] * 100)}，持续 {seconds(spell['armor_break_ticks'])}"))
    if spell['push'] > 0:
        stats.append(('击退强度', f"{spell['push']:g}"))
    if spell['dot']:
        stats.extend([
            ('持续伤害', f"每跳 {multiplier(rules['dot_multiplier'])} 法术伤害基数"),
            ('持续伤害间隔', seconds(rules['dot_interval_ticks'])),
            ('持续伤害时长', seconds(rules['dot_lifetime_ticks'])),
        ])
    if spell['harvest']:
        stats.append(('持续效果', '结算自身施加的本系持续伤害'))
    return stats


def realm_art_effect(art, weapon_name, realm):
    """境界绝技与游戏共用逐招伤害表；效果触发的招式没有固定命中时刻。"""
    damage = art['damage']
    stats = [
        ('施放武器', weapon_name), ('基础耗灵', f"{art['qi']} 点"),
        ('冷却', seconds(art['cooldown'] * 20)),
        ('动作时长', seconds(floor(art['length'] * 20 + .5))),
        ('整招最多目标', f"{damage['targets']} 个"),
        ('每个目标最多受击', f"{damage['perEnemy']} 次"),
    ]
    phases = []
    for step in damage['steps']:
        rates = multiplier(step['base'] / 100)
        if 'peak' in step:
            rates += f"（满足条件时最多 {step['peakTargets']} 个目标 {multiplier(step['peak'] / 100)}）"
        if step['times']:
            times = [floor(t * 20 + .5) / 20 for t in step['times']]
            timing = f'{times[0]:g} 秒' if len(times) == 1 else f'{times[0]:g}–{times[-1]:g} 秒，共 {len(times)} 段'
        else:
            timing = '接触时触发'
        text = f"{timing}，每段最多 {step['targets']} 个目标，伤害 {rates}。"
        phases.append((step['label'], text + step['note']))
    if dot := damage.get('dot'):
        stats.append((dot['name'], f"每 {dot['interval']:g} 秒 {multiplier(dot['multiplier'] / 100)}，共 {dot['ticks']} 次。{dot['note']}"))
    return {'name': realm + '绝技', 'note': art['gameplay'], 'stats': stats, 'phases': phases}


def preview_data(id, timelines, arts, combo):
    """保留演武场的原始时序和范围。展示文字中的取整、译名不参与动画计算。"""
    if id in timelines:
        art = timelines[id]
        data = {key: art[key] for key in ('id', 'route', 'motion', 'realmIndex', 'length',
                                         'events', 'revised', 'action', 'visual')}
        damage = art['damage']
        data['damage'] = {'targets': damage['targets'], 'steps': [
            {'label': step['label'], 'times': step['times']} for step in damage['steps']
        ]}
        return data
    return {'spell': arts[id]['elemental'], 'combo': combo}


def preview_groups(entries, routes, realm_order):
    """只引用目录里的功法 ID，按流派列出已有演示，不显示空分类。"""
    available = defaultdict(list)
    for entry in entries:
        if entry.get('preview'):
            available[entry['group'], entry.get('route', '')].append(entry)
    realms = {name: i for i, name in enumerate(realm_order)}
    kinds = {name: i for i, name in enumerate(ELEMENTAL_KINDS)}
    groups = []
    for group, (title, _) in CATEGORIES.items():
        sections = []
        group_routes = routes.get(group) or {'': title}
        for route, label in group_routes.items():
            rows = available.pop((group, route), [])
            if not rows:
                continue
            rows.sort(key=lambda row: (realms.get(row['realm_id'], -1), kinds.get(row.get('kind'), -1),
                                       row['grade'], row['id']))
            ids = [row['id'] for row in rows]
            opener = ELEMENTAL_OPENERS.get(route) if group == 'elemental' else None
            name = rows[0]['school'] if group == 'elemental' else label
            sections.append({'id': route, 'name': name or label, 'ids': ids,
                             'featured': opener if opener in ids else ids[0]})
        if sections:
            default = sections[0]['id']
            if group == 'elemental' and any(section['id'] == 'fire' for section in sections):
                default = 'fire'
            groups.append({'id': group, 'name': title, 'routes': sections, 'default_route': default})
    if available:
        raise ValueError(f'招式预览缺少对应的流派入口：{list(available)}')
    return groups


def manual_sources(data):
    trade = read_json(data / 'world_sim/tianheng_trade.json')
    regions = defaultdict(list)
    for region, realm in trade['regions'].items():
        profile = read_json(data / f'worldgen/region_profile/{region}.json')
        regions[realm].append(profile['display_name'])
    sources = {}
    for realm, band in trade['realms'].items():
        cities = '、'.join(regions[realm])
        for grade in range(1, 5):
            if realm == 'spirit_transformation':
                source = f'{cities}远征报酬自选，或在{cities}天衡殿办理化神绝技特订'
            elif grade <= max(band['shop_grade'], band.get('open_stock_grade', 0)):
                source = f'{cities}天衡殿 · 琳琅阁'
            else:
                source = f'{cities}天衡殿 · 拍卖厅'
            sources[('yuanxian:' + realm, grade)] = source
    return sources


def legacy_stats(art, rules):
    mode = art['mode']
    stats = [
        ('闪身距离' if mode == 'shadow' else '最远作用距离', blocks(art['range'])),
        ('最长持续时间', seconds(art['duration_ticks'])),
        ('触发后续效果时耗灵', '0 点'),
    ]
    if mode != 'shadow':
        stats.extend([
            ('剑身判定半径' if mode == 'sword' else '作用半径', blocks(art['radius'])),
            ('单次伤害倍率', multiplier(art['damage'])),
        ])
    if mode == 'sword':
        stats.extend([
            ('出剑速度', f"{art['speed']:g} 格/tick"),
            ('召回速度', f"{art['return_speed']:g} 格/tick"),
            ('单程最多命中目标', str(rules['projection_targets'])),
        ])
    elif mode == 'ruler':
        stats.extend([
            ('震击间隔', seconds(rules['ruler_interval_ticks'])),
            ('迟缓', f"{rules['ruler_slow_amplifier'] + 1} 级，持续 {seconds(rules['ruler_slow_ticks'])}"),
            ('每次震击最多命中目标', str(rules['max_targets'])),
        ])
    elif mode == 'fire':
        stats.extend([
            ('同时存在的火种上限', str(rules['max_fire_seeds'])),
            ('单个火种最多命中目标', str(rules['max_targets'])),
        ])
    return stats


def weapon_phase_summary(phase, move):
    shape = phase['shape']
    details = [
        SHAPES[shape], blocks(phase['reach']),
        f"伤害 {multiplier(phase['damage_multiplier'])}",
        f"最多 {phase['maximum_targets']} 个目标",
    ]
    if shape == 'line':
        details.append(f"命中宽度 {blocks(phase['width'])}")
    elif shape == 'fan':
        details.append(f"扇形角度 {degrees(phase['arc_degrees'])}")
    step = phase['step_distance'] or move.get('step', {}).get('maximum_distance')
    if step:
        details.append(f'最大位移 {blocks(step)}')
    if hitstun := phase['reaction']['hitstun_ticks']:
        details.append(f'命中硬直 {seconds(hitstun)}')
    start, end = move['active_ticks']
    details.extend([
        f'起手 {seconds(start)}',
        f'命中窗口 {seconds(end - start + 1)}',
        f"收招 {seconds(move['total_ticks'] - end - 1)}",
    ])
    return ' · '.join(details)


def active_effect(id, effects, arts, waves, legacy, combat_rules, moves, labels, weapon_name):
    if id in ('yuanxian:yuqi_xingbing', 'yuanxian:yuqi_tongxuan'):
        return {'name': '普攻功法', 'note': labels[f"combat.yuanxian.art.{id.split(':')[1]}.description"],
                'stats': [('生效条件', '学成后自动生效')]}
    active = effects.get('active')
    if not active:
        return {'name': '效果待配置', 'stats': []}
    art = arts.get(id)
    if art is None:
        wave = waves.get(active['skill'])
        if wave is None:
            return {'name': '效果待配置', 'stats': []}
        return {'name': '蓄力剑气', 'stats': [('施放武器', weapon_name), *wave_stats(wave, active['qi_cost'])]}
    cost = active['qi_cost'] if 'lock' in art else art['qi_cost']
    if 'elemental' in art:
        return {
            'name': ELEMENTAL_KINDS[art['elemental']['role']],
            'note': labels[f"combat.yuanxian.art.{id.split(':', 1)[1]}.description"],
            'stats': [('施放武器', '不限'), *weapon_stats(art, cost), *elemental_stats(art, combat_rules['elemental'])],
        }
    if art['family'] == 'legacy':
        special = legacy[id]
        item = special.get('item')
        weapon = '已接入剑式的近战剑' if special['mode'] == 'sword' else (
            labels.get(f'item.yuanxian.{item}', item) if item else '不限'
        )
        return {
            'name': '遗迹绝技', 'note': special['description'],
            'stats': [('施放武器', weapon), *weapon_stats(art, cost), *legacy_stats(special, combat_rules['legacy'])],
        }
    stats = [('施放武器', weapon_name), *weapon_stats(art, cost)]
    if 'lock' in art:
        return {'name': '锁定剑诀', 'stats': [*stats, *locked_sword_stats(art)]}
    phases = [
        (f'第 {number} 段', weapon_phase_summary(phase, moves[phase['move']]))
        for number, phase in enumerate(art['phases'], start=1)
    ]
    return {'name': '多段武技', 'stats': stats, 'phases': phases}


def learning_stats(definition, labels, schools, aptitudes, names, growth):
    if definition['grade'] == 0:
        return [('学习方式', '觉醒灵根后，通过传承碑习得')]
    req = definition['requirements']
    minimum = aptitudes['learning_requirements'][str(definition['grade'])]
    thresholds = dict(req.get('minimum_element_aptitude', {}))
    for element in definition['elements']:
        thresholds[element] = max(minimum, thresholds.get(element, 0))
    stats = [
        (f'{element_name(labels, element)}系资质', f'至少 {points} 点')
        for element, points in thresholds.items() if points
    ]
    school = schools.get(definition.get('school'), {})
    if minimum and school.get('weapon_family') in aptitudes['weapons']:
        stats.append((f"{labels[school['translation_key']]}类资质", f'至少 {minimum} 点'))
    previous = definition.get('lineage', {}).get('previous')
    if previous:
        prior_gate = '已学'
        if growth.get('require_previous_mastery'):
            prior_gate = '圆满并完成参悟' if growth.get('require_previous_insight') else '圆满'
        stats.append(('前置功法', f'《{names[previous]}》{prior_gate}'))
    study = definition.get('study')
    if study:
        stats.append(('研读所需点数', f"{study['points']:,} 点"))
        if study['gates']:
            stats.append(('研读关卡', f"{study['gates']} 道，每道消耗 {study['gate_stability_cost']} 点稳定度"))
    return stats


def growth_details(growth, stage_names):
    stages = []
    for i, name in enumerate(stage_names):
        bonuses = []
        for key, values in growth['bonuses'].items():
            value = values[i]
            if value == 0:
                continue
            if key == 'recovery_quarters':
                amount = f'{value / 4:+g} 点/秒'
            elif key in ('flat_normal', 'flat_stone'):
                amount = f'{value:+g} 点'
            else:
                amount = f'{value / 100:+.4g}%'
            bonuses.append(f'{GROWTH_EFFECTS[key]} {amount}')
        threshold = f"{growth['thresholds'][i]} 点修习"
        stages.append((name, ' · '.join([threshold, *bonuses])))
    return {
        'stages': stages,
        'choices': [(row['name'], row['description']) for row in growth['insights']],
    }


def add_heart_link_traits(document, definitions, traits):
    links = document['heart_links']
    tags = document['labels']
    weapons = {'sword', 'spear', 'fist'}
    realms = ('qi_refining', 'foundation_establishment', 'golden_core', 'nascent_soul', 'spirit_transformation')

    def tag(state):
        return 'unbalance' if state in {'fist_unbalance', 'earth_unbalance'} else state

    def trait(state, role, description):
        key = tag(state)
        return {'id': key, 'label': tags[key], 'role': role, 'description': description}

    def interval(ticks):
        return f'同栏触发间隔 {ticks} 刻。'

    def add(path, slot, route, rows, realm=None):
        id = 'yuanxian:' + path
        definition = definitions[id]
        method = definition.get('effects', {}).get('core', {}).get('heart', {})
        route_matches = (route is None or (method.get('direction') == route if route in weapons
                                          else 'yuanxian:' + route in definition.get('elements', [])))
        if definition['category'] != 'core' or method.get('slot') != slot or not route_matches or id in traits:
            raise ValueError(f'心法联动栏位、路线或特性重复 {id}')
        if realm and definition['requirements']['minimum_realm'] != 'yuanxian:' + realm:
            raise ValueError(f'攻心法联动的境界顺序不符 {id}')
        traits[id] = rows

    bands = links['attack_bands']
    for track in links['attack']:
        for path, band, realm in zip(track['hearts'], bands, realms, strict=True):
            state = track['state']
            description = track['description']
            if track['use'] == 'strike':
                role = '消耗'
                description += f"本击伤害提高 {band['percent']}%。"
            else:
                role = '施加' if state in {'armor_break', 'chill', 'fist_unbalance', 'earth_unbalance'} else '获得'
                if state == 'armor_break':
                    description += f"护甲降低 {band['percent']}%，持续 {links['armor_ticks']} 刻。"
            rows = [trait(state, role, description + interval(band['cooldown']))]
            if required := track.get('requires'):
                rows.append(trait(required, '读取', '攻心法在目标带有对应状态时可以结算。'))
            add(path, 'attack', track['route'], rows, realm)

    for path, rule in links['defense'].items():
        role = '施加' if rule['use'] == 'retaliate' else '转化'
        rows = [trait(rule['state'], role, rule['description'] + interval(links['defense_cooldown']))]
        if rule['use'] == 'shield':
            rows.append(trait('shield', '获得',
                              f"转换后获得短时护盾，基础盾值最高为自身最大生命的 {rule['health_percent']}%。"))
        add(path, 'defense', rule['route'], rows)

    for path, rule in links['spirit'].items():
        description = (rule['description'] + f"回复至多 {rule['qi']} 点灵力。"
                       + '同一击若攻心法已经消耗同种状态，按实际消耗计入回灵。' + interval(links['spirit_cooldown']))
        add(path, 'spirit', rule['route'], [trait(rule['state'], '转化', description)])

    for path, rule in links['passive'].items():
        percent = rule['percent']
        description = {
            'duration': f'装备时，由你获得或施加的此状态持续时间延长 {percent}%。',
            'stack_damage': f'装备时，每层此状态给招式带来的伤害增量提高 {percent}%。',
            'absorption': f'装备时，自身共享护盾每点吸收的伤害提高 {percent}%。',
        }[rule['use']]
        add(path, rule['slot'], None, [trait(state, '常驻', description) for state in rule['states']])


def trait_catalogue(data, definitions, heritages, names, labels):
    document = read_json(data / 'combat/technique_traits.json')
    if document['schema'] != 1:
        raise ValueError('功法特性格式不符')
    tags = document['labels']
    if {'yuanxian:' + path for path in document['heritage_tags']} != set(heritages):
        raise ValueError('正式传承需要一条同标签进阶线')
    traits = {}
    for path, rows in document['traits'].items():
        id = 'yuanxian:' + path
        if id not in definitions:
            raise ValueError(f'功法特性引用未知功法 {id}')
        traits[id] = [
            {'id': key, 'label': tags[key], 'role': role, 'description': description}
            for key, role, description in rows
        ]
    add_heart_link_traits(document, definitions, traits)
    progressions = defaultdict(list)
    for path, tag in document['heritage_tags'].items():
        heritage = heritages['yuanxian:' + path]
        chain = heritage['techniques']
        chapters = [{'id': id, 'name': names[id]} for id in chain]
        name = labels[heritage['translation_key']]
        for index, id in enumerate(chain):
            if index:
                previous = definitions[id].get('lineage', {}).get('previous')
                if previous != chain[index - 1] or not any(row['id'] == tag for row in traits.get(id, [])):
                    raise ValueError(f'{name}的{id}缺少同标签进阶或研读前置')
            progressions[id].append({'name': name, 'tag': tags[tag], 'chapters': chapters})
    return tags, traits, progressions


def build(root: Path):
    resources = root / 'src/main/resources'
    data = resources / 'data/yuanxian'
    labels = read_json(resources / 'assets/yuanxian/lang/zh_cn.json')
    definitions = registry(data, 'technique')
    names = {id: labels[row['translation_key']] for id, row in definitions.items()}
    schools = registry(data, 'school')
    realms = registry(data, 'realm')
    realm_names = {id: labels[realm['translation_key']] for id, realm in realms.items()}
    realm_names['yuanxian:mortal'] = '凡人启蒙'
    realm_order = sorted(realms, key=lambda key: realms[key]['sort_order'])
    stage_names = {
        (id, stage['id']): labels[stage['translation_key']]
        for id, realm in realms.items() for stage in realm['stages']
    }

    heritages = registry(data, 'heritage')
    tags, traits, progressions = trait_catalogue(data, definitions, heritages, names, labels)
    heritage_names = defaultdict(list)
    for heritage in heritages.values():
        chain = heritage['techniques']
        for index, id in enumerate(chain, start=1):
            heritage_names[id].append(f"{labels[heritage['translation_key']]}（第 {index} / {len(chain)} 篇）")

    world_rules = read_json(data / 'world_sim/rules.json')
    aptitudes = read_json(data / 'aptitudes/rules.json')
    growth = read_json(data / 'cultivation/technique_growth.json')
    combat = data / 'combat'
    defense = read_json(combat / 'defense.json')
    air = read_json(combat / 'air_movement.json')
    # 与 ArtDefinition 的注册顺序一致。五境招式由时间轴提供，旧的三份表只覆盖其中一半。
    timelines = {'yuanxian:' + art['id']: art for art in realm_arts(root, verbose=False)['arts']}
    elemental = read_json(root / 'tools/elemental_arts/arts.json')
    elements_by_id = {s['element']: s['symbol'] for s in elemental['schools']}
    routes = {
        'core': HEART_DIRECTIONS,
        'active': {key: HEART_DIRECTIONS[key] for key in ('sword', 'spear', 'fist', 'general')},
        'elemental': elements_by_id,
    }
    sources = manual_sources(data)
    entry_manuals = set(read_json(data / 'world_sim/tianheng_trade.json')['entry_manuals'])
    art_files = ('elemental', 'advanced', 'locked_sword', 'legacy')
    art_docs = {family: read_json(combat / f'{family}_arts.json') for family in art_files}
    arts = {art['id']: art for document in art_docs.values() for art in document['arts']}
    waves = {row['id']: row for row in map(read_json, (combat / 'skill').glob('*.json'))}
    legacy_document = read_json(data / 'legacy/encounters.json')
    legacy = {f"yuanxian:{row['id']}": row for row in legacy_document['arts']}
    combat_rules = {
        'elemental': art_docs['elemental']['rules'],
        'legacy': legacy_document['runtime'],
    }
    moves = {
        move['id']: move
        for style in read_json(combat / 'index.json')['styles']
        for move in read_json(combat / 'style' / f"{style.split(':', 1)[1]}.json")['moves']
    }
    entries = []
    for id, definition in definitions.items():
        category = definition['category']
        if category not in ('core', 'active', 'movement'):
            continue
        grade = definition['grade']
        elements = [element_name(labels, element) for element in definition['elements']]
        school = schools.get(definition.get('school'))
        school_name = labels[school['translation_key']] if school else None
        effects = definition.get('effects', {})
        specialized = growth['techniques'].get(id, {})
        minimum = definition['requirements']
        realm = minimum.get('minimum_realm')
        stage = minimum.get('minimum_stage')
        minimum_name = stage_names[(realm, stage)] if stage else realm_names.get(realm, '不限')
        entry = {
            'id': id, 'name': names[id], 'grade': grade, 'category': category, 'group': category,
            'elements': elements,
            'realm': minimum_name, 'realm_id': realm, 'school': school_name,
            'heritages': heritage_names[id],
            'traits': traits.get(id, []),
            'progressions': progressions[id],
            'learning': learning_stats(definition, labels, schools, aptitudes, names, specialized),
        }
        if category == 'core':
            core = effects.get('core', {})
            if (heart := core.get('heart')) is not None:
                entry['route'] = heart['direction']
                entry['heart'] = {'slot': HEART_SLOTS[heart['slot']], 'direction': HEART_DIRECTIONS[heart['direction']]}
                if id == 'yuanxian:sacred_earth_heart':
                    stages = read_json(data / 'fates/rework.json')['stages']
                    effect = sacred_heart_effect(stages, realm_names)
                    entry['learning'].insert(0, ('传授方式', f"天命「{labels['fate.yuanxian.sacred_earth_embryo']}」传授"))
                else:
                    effect = heart_effect(heart, core.get('manual_price'), elements)
            else:
                effect = {'name': '心法效果', 'stats': legacy_core_stats(definition, core, world_rules, elements)}
        elif category == 'movement':
            name = id.split(':')[1]
            if name in ('takong_bu', 'lingxu_bu', 'yukong_jue'):
                stats = air_stats(name, air)
                title = '空中身法'
                entry['source'] = '中州天衡殿 · 拍卖厅' if name == 'yukong_jue' else sources[(realm, grade)]
            elif 'guard' in effects:
                stats = guard_stats(effects['guard'], defense, name)
                title = '护身'
            else:
                stats = movement_stats(effects.get('movement'), defense)
                title = '闪身'
            if special := defense['specials'].get(name):
                if special['cost']:
                    stats.append(('特殊效果耗灵', f"{special['cost']} 点"))
                stats.append(('特殊效果间隔', seconds(special['cooldown'])))
            effect = {'name': title, 'stats': stats, 'note': labels[f'combat.yuanxian.art.{name}.description']}
            if (data / 'recipe' / f'manual_{name}.json').is_file():
                entry['source'] = '工作台合成'
        else:
            weapon_name = f'{school_name}类' if school and school.get('weapon_family') else '不限'
            if id in timelines:
                effect = realm_art_effect(timelines[id], weapon_name, minimum_name)
            else:
                effect = active_effect(id, effects, arts, waves, legacy, combat_rules, moves, labels, weapon_name)
            # 带五行属性的剑诀、遗迹绝技仍属于各自的流派。
            if id in legacy:
                entry['group'] = 'legacy'
            elif school and school.get('runtime') == 'spell' and school.get('element_lean'):
                affinity, = school['element_lean']
                route = affinity.split(':')[1]
                entry['group'] = 'elemental'
                entry['route'] = route
                entry['kind'] = 'realm' if id in timelines else arts[id]['elemental']['role']
                combo = art_docs['elemental']['combos'].get(id)
                entry['preview'] = preview_data(id, timelines, arts, combo)
                if combo:
                    entry['combo'] = {
                        'description': elemental['combos'][route]['description'],
                        'range': blocks(combo['range']),
                        'steps': [multiplier(step['damage_multiplier']) for step in combo['steps']],
                    }
            elif school and school.get('weapon_family'):
                entry['route'] = school['weapon_family']
            elif 'school' not in definition:
                # 通用普攻功法没有所属流派，不参与流派悟性的加成。
                entry['route'] = 'general'
            if id in timelines or entry['group'] == 'elemental':
                # 炼气绝技除了入门的几本都不上货架，玄阶也走拍卖厅。
                listed = max(grade, 3) if id in timelines and realm == 'yuanxian:qi_refining' else grade
                entry['source'] = '东荒天衡殿 · 琳琅阁，常年有货' if id in entry_manuals else sources[(realm, listed)]
        entry['effect'] = effect
        if specialized:
            entry['growth'] = growth_details(specialized, growth['stage_names'])
        entries.append(entry)
    version = next(line.partition('=')[2].strip() for line in
                   (root / 'gradle.properties').read_text().splitlines() if line.startswith('mod_version='))
    return {
        'version': version,
        'trait_tags': tags,
        'categories': [
            {'id': key, 'name': name, 'description': text, 'routes': routes.get(key, {})}
            for key, (name, text) in CATEGORIES.items()
        ],
        'elemental_kinds': ELEMENTAL_KINDS,
        'preview_groups': preview_groups(entries, routes, realm_order),
        'preview_rules': art_docs['elemental']['rules'],
        'grades': [labels[f'screen.yuanxian.cultivation.grade_name.{i}'] for i in range(len(CORE_GRADES))],
        'realms': [[id, realm_names[id]] for id in realm_order],
        'techniques': sorted(entries, key=lambda row: (row['grade'], row['id'])),
    }
