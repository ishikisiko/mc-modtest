"""从五境套装目录、材阶表与器物特性生成 FTB 任务书的「套装图鉴」和本章中文条目。"""
from __future__ import annotations

import argparse
from decimal import Decimal, ROUND_HALF_UP
import json
from pathlib import Path

from tools.drop_workbench.quest_techniques import LANG, QUESTS, ROOT, merge_chinese, snbt

CHAPTER = QUESTS / 'chapters/set_atlas.snbt'
DATA = ROOT / 'src/main/resources/data/yuanxian'
ZH_LANG = ROOT / 'src/main/resources/assets/yuanxian/lang/zh_cn.json'
PREFIX = '595805'
CHAPTER_ID = PREFIX + '0000000000'
ORDER_INDEX = 4
COL_STEP = 4.2
ROW_STEP = 2.8

REALMS = (
    ('yuanxian:qi_refining', '炼气', '普通鼎'),
    ('yuanxian:foundation_establishment', '筑基', '普通鼎'),
    ('yuanxian:golden_core', '金丹', '凝火鼎'),
    ('yuanxian:nascent_soul', '元婴', '镇星鼎'),
    ('yuanxian:spirit_transformation', '化神', '镇星鼎'),
)
RANK_LABELS = {1: 'Ⅰ', 2: 'Ⅱ', 3: 'Ⅲ'}
WEAPONS = (('sword', '剑'), ('spear', '枪'), ('gauntlet', '拳套'))
PICK_NAMES = {'iron': '铁', 'diamond': '钻石', 'netherite': '下界合金', 'poyue': '破岳'}
FURNACE_NAMES = {'none': '普通鼎或玄枢鼎', 'condensed': '凝火鼎', 'stellar': '镇星鼎'}

# 每套在所属境界中的定位标签（画布副标签与副标题）及一句话说明，依据实际防具属性与套装/兵器规则撰写。
ROLES = {
    'qi_tingyu': ('涉水防箭', '炼气起步档，本境护甲最高，适合涉水、雨战和潜行抵挡箭矢。'),
    'qi_moqing': ('机动拉扯', '炼气进阶档，本境护甲韧性最高，侧重疾跑、闪避提速和游走拉扯。'),
    'qi_chixia': ('血盾护友', '炼气高档，本境肉身防御最高，兼顾生命上限和受击给队友套盾。'),
    'zhuji_baiqing_lingyun': ('轻灵身法', '筑基起步档，本境护甲韧性最高，围绕高低差接身法位移与兵器省灵护体。'),
    'zhuji_yuheng_yizhuang': ('绝技回灵', '筑基进阶档，侧重提高灵力上限、双绝技连招返灵和压制敌方护盾。'),
    'zhuji_wuyao_yeque': ('重甲守阵', '筑基高档，本境护甲与肉身防御最高，适合背墙扛近战并压制敌方回复。'),
    'jindan_jinwu': ('火法近战', '金丹起步档，本境护甲最高，以火法铺垫接贴身近战火浪与灼蚀破盾。'),
    'jindan_taiyin': ('水法控场', '金丹进阶档，以水法命中接后撤闪避留霜，持续减速、降攻速并削弱治疗。'),
    'jindan_zixiao': ('抗压反打', '金丹高档，本境护甲韧性与肉身防御最高。两件提高韧性上限，穿齐后挨重击可强化绝技反击。'),
    'yuanying_qingdi': ('治疗续航', '元婴起步档，强化受疗效果，穿齐后可主动种下灵芽持续治疗友方。'),
    'yuanying_xinghe': ('回灵星门', '元婴进阶档，本境护甲最高，兼顾自然回灵与主动立星门调度全队走位。'),
    'yuanying_jiuse': ('五行法盾', '元婴高档，本境护甲韧性与肉身防御最高，双系法术出盾并按受击元素叠抗反制。'),
    'huashen_xuanji': ('架守援护', '化神起步档，护甲全境最高，两件减最终伤害，四件主动架守替身后友方承伤。'),
    'huashen_dari': ('蓄热反击', '化神进阶档，主动蓄热储存失血后再放高倍率火浪，兵器同步压盾减疗。'),
    'huashen_taixu': ('延伤闪避', '化神高档，护甲韧性与肉身防御全境最高，借暂缓失血和闪避消伤应对高爆发。'),
}

GUIDE_BUTTON = json.dumps({
    'ftb:custom': 'image',
    'image_id': 'item:yuanxian:cultivation_handbook',
    'width': 20,
    'height': 20,
    'align': 'left',
    'click_action': 'run_command:guidemec yuanxian:cultivation open yuanxian:getting_started/forging.md',
    'tooltip': '打开「炼器、修补与炼灵」',
}, ensure_ascii=False, separators=(',', ':'))


def fmt(value):
    text = format(Decimal(str(value)).quantize(Decimal('0.01'), rounding=ROUND_HALF_UP).normalize(), 'f')
    return text.rstrip('0').rstrip('.') if '.' in text else text


def pct(fraction):
    return fmt(Decimal(str(fraction)) * 100) + '%'


def sec(ticks):
    return fmt(Decimal(str(ticks)) / 20)


def two_description(set_id, two):
    p = pct(two)
    v = fmt(two)
    return {
        'qi_tingyu': f'游泳速度 +{p}',
        'qi_moqing': f'地面疾跑速度 +{p}',
        'qi_chixia': f'生命上限 +{v}',
        'zhuji_wuyao_yeque': f'爆炸伤害减少 {p}',
        'zhuji_baiqing_lingyun': f'安全落差 +{v} 格',
        'zhuji_yuheng_yizhuang': f'灵力上限 +{v}',
        'jindan_jinwu': f'火属性抗性 +{p}',
        'jindan_zixiao': f'韧性上限 +{p}',
        'jindan_taiyin': f'水属性抗性 +{p}',
        'yuanying_xinghe': f'每次自然回灵 +{v}',
        'yuanying_jiuse': f'五行抗性各 +{p}',
        'yuanying_qingdi': f'丹药和主动治疗的受疗量 +{p}',
        'huashen_xuanji': f'最终伤害减少 {p}',
        'huashen_taixu': f'敌方迟滞的减速幅度降低 {p}',
        'huashen_dari': f'着火和灼痕伤害减少 {p}',
    }[set_id]


def four_description(set_id, four):
    # 与 ArmorSetRules.fourDescription() 保持同源口径。
    p = lambda k: pct(four[k])
    v = lambda k: fmt(four[k])
    s = lambda k: sec(four[k])
    builders = {
        'qi_tingyu': lambda: f'潜行接箭时减免 {p("reduction")}，最多抵最大生命的 {p("health_cap")}',
        'qi_moqing': lambda: f'身法实际避开攻击后，地面移速 +{p("speed")}，持续 {s("duration")} 秒',
        'qi_chixia': lambda: f'被敌方直接攻击打掉生命后，给自己和 {v("range")} 格内伤势最重的队友加自身最大生命 {p("shield")} 的护盾，持续 {s("duration")} 秒',
        'zhuji_wuyao_yeque': lambda: f'背靠实墙接正面近战时减免 {p("reduction")}，最多抵最大生命的 {p("health_cap")}',
        'zhuji_baiqing_lingyun': lambda: f'从 {v("fall_distance")} 格落差着地后 {s("duration")} 秒内，下次地面身法距离 +{p("distance_bonus")}，最多多移 {v("extra_distance_cap")} 格',
        'zhuji_yuheng_yizhuang': lambda: f'{s("duration")} 秒内两门不同的付费绝技先后命中，返第二门耗灵的 {p("refund")}，最多返最大灵力的 {p("qi_cap")}',
        'jindan_jinwu': lambda: f'{s("record_window")} 秒内两次火法命中后，下次近战放出火浪，造成基础攻击 {p("attack_fraction")} 的火伤',
        'jindan_zixiao': lambda: f'一击失去至少 {p("loss_threshold")} 最大生命后，{s("duration")} 秒内用绝技反击该敌人，首击倍率 +{p("skill_bonus")}',
        'jindan_taiyin': lambda: f'水法命中后 {s("record_window")} 秒内向后闪避，在起点留下霜地，首个踏入的敌人受到 {s("slow_duration")} 秒水系迟滞',
        'yuanying_xinghe': lambda: f'在两处相距 {v("minimum_range")} 至 {v("range")} 格的落脚点按技能键立星门，维持 {s("duration")} 秒，自己和队友潜行空手右击各可通行一次',
        'yuanying_jiuse': lambda: f'{s("record_window")} 秒内用两种不同五行法术命中，获得最大生命 {p("shield")} 的五行护盾，持续 {s("duration")} 秒',
        'yuanying_qingdi': lambda: f'种下灵芽，每 {s("pulse")} 秒治疗 {v("range")} 格内伤势最重的友方自身最大生命的 {p("heal")}，持续 {s("duration")} 秒',
        'huashen_xuanji': lambda: f'架守 {s("duration")} 秒，抵挡下一次正面攻击的 {p("reduction")} 伤害，也可替身后 {v("range")} 格内的友方承担这部分伤害，上限为自身最大生命的 {p("health_cap")}。架守成功时，受击者这一击不损失韧性',
        'huashen_taixu': lambda: f'开启后 {s("duration")} 秒内，首击的 {p("fraction")} 失血延后 {s("delay")} 秒，上限为自身最大生命的 {p("health_cap")}，实际闪避可消去暂缓部分的一半',
        'huashen_dari': lambda: f'蓄热 {s("duration")} 秒储存 {p("heat_fraction")} 的失血（最多为最大生命的 {p("health_cap")}），再次按键释放火浪，倍率随蓄热取基础攻击的 {p("attack_fraction")} 至 {p("max_attack_fraction")}',
    }
    text = builders[set_id]()
    terms = [f'冷却 {s("cooldown")} 秒']
    if 'rain_cooldown' in four:
        terms.append(f'露天淋雨时 {s("rain_cooldown")} 秒')
    if 'qi_cost' in four:
        terms.append(f'耗灵 {p("qi_cost")}')
        terms.append('穿齐后在 H 功法页绑键')
    return f'{text}（{"，".join(terms)}）'


def load_sources():
    read = lambda path: json.loads(path.read_text(encoding='utf-8'))
    return (
        read(DATA / 'immortal_equipment/catalogue.json'),
        read(DATA / 'forging/material_grades.json'),
        read(DATA / 'forging/ingots.json'),
        read(DATA / 'forging/industry.json'),
        read(DATA / 'forging/innate_gear.json'),
        read(DATA / 'forging/weapon_upgrades.json'),
        read(ZH_LANG),
    )


def generate():
    catalogue, grades, ingots, industry, innate, upgrades, names = load_sources()
    forging = json.loads((DATA / 'forging/rules.json').read_text(encoding='utf-8'))
    forged = {recipe['output'] for recipe in forging['recipes']}
    sets_by_id = {row['id']: row for row in catalogue['sets']}
    if set(sets_by_id) != set(ROLES):
        raise ValueError(f'套装定位表与套装目录不符：{set(sets_by_id) ^ set(ROLES)}')
    tiers = grades['tiers']
    if len(tiers) != len(sets_by_id):
        raise ValueError(f'材阶表条数与套装数不符：{len(tiers)} != {len(sets_by_id)}')

    ingot_furnace = {
        ingot_id: tier['array_tier']
        for tier in ingots['tiers']
        for ingot_id in tier['recipes']
    }
    realm_tiers = {r: [t for t in tiers if t['realm'] == r] for r in range(len(REALMS))}
    attack_offset = grades['attack']
    armor_cost = grades['cost']
    total_ingots = sum(armor_cost[k] for k in ('helmet', 'chestplate', 'leggings', 'boots'))

    images, quests = [], []
    text = {
        f'chapter.{CHAPTER_ID}.title': '套装图鉴',
        f'chapter.{CHAPTER_ID}.chapter_subtitle': [
            '按境界从左到右、每境按材阶与定位从上到下排列。圆形为四件被动，六边形为四件主动技能。集齐四件防具即完成，兵器选做。'
        ],
    }

    def add_image(x, y, title, height, *, click_action=None):
        image_id = f'{PREFIX}03{len(images) + 1:08X}'
        plain = title.replace('&e', '').replace('&7', '').replace('&r', '')
        image = dict(
            height=height,
            id=image_id,
            image='#01000000',
            rotation=0.0,
            text_h_align='middle',
            text_on_image=True,
            text_shadow=True,
            text_v_align='middle',
            width=round(0.2 + len(plain) * height, 4),
            x=round(x, 4),
            y=round(y, 4),
        )
        if click_action:
            image['click_action'] = click_action
        images.append(image)
        text[f'image.{image_id}.title'] = title
        return image_id

    for realm_index, (_, realm_name, station_short) in enumerate(REALMS):
        x = (realm_index - 2) * COL_STEP
        add_image(x, -1.25, f'&e{realm_name} · {station_short}', 0.45)

    armor_tasks = sum(len(entry['armor']) for entry in sets_by_id.values())
    task_seq = 0
    quest_ids = {}
    for index, tier in enumerate(tiers, 1):
        set_id = tier['set']
        entry = sets_by_id[set_id]
        realm_index = tier['realm']
        rank = tier['rank']
        realm_name = REALMS[realm_index][1]
        rank_label = RANK_LABELS[rank]
        role_tag, role_summary = ROLES[set_id]

        x = (realm_index - 2) * COL_STEP
        y = (rank - 1) * ROW_STEP
        quest_id = f'{PREFIX}01{index:08X}'
        quest_ids[set_id] = quest_id

        four = entry['bonuses']['four']
        active = 'qi_cost' in four
        armor_total = sum(part['stats']['armor'] for part in entry['armor'])
        tough_total = sum(part['stats']['toughness'] for part in entry['armor'])
        steps = forging['quality_steps'][industry['classes'][realm_index]]
        body_total = sum(part['stats']['body_defense'] for part in entry['armor'])
        best_body = body_total + 3 * len(entry['armor']) * steps['body_defense']

        tasks = []
        for part in entry['armor']:
            task_seq += 1
            tasks.append(dict(
                id=f'{PREFIX}02{task_seq:08X}',
                item=dict(count=1, id=part['id']),
                type='item',
            ))
        # 兵器编号排在全部防具之后，防具任务项的编号不变，玩家已有的进度不会错位。
        for offset, (kind, _) in enumerate(WEAPONS, 1):
            weapon = f'yuanxian:{set_id}_{kind}'
            if weapon not in innate or 'item.' + weapon.replace(':', '.') not in names:
                raise ValueError(f'套装缺少对应兵器：{weapon}')
            tasks.append(dict(
                id=f'{PREFIX}02{armor_tasks + (index - 1) * len(WEAPONS) + offset:08X}',
                item=dict(count=1, id=weapon),
                optional_task=True,
                type='item',
            ))

        quests.append(dict(
            disable_toast=True,
            icon=dict(id=f'yuanxian:{set_id}_chestplate'),
            id=quest_id,
            optional=True,
            shape='hexagon' if active else 'circle',
            tasks=tasks,
            x=round(x, 4),
            y=round(y, 4),
        ))

        add_image(x, y + 0.7, entry['name'], 0.375, click_action='open_quest:' + quest_id)
        add_image(x, y + 1.12, f'&7{rank_label} · {role_tag}', 0.32)

        ingot_id = entry['ingot']['id']
        ingot_name = names['item.yuanxian.' + ingot_id.split(':', 1)[1]]
        part_name = industry['items'][tier['part']]
        furnace = FURNACE_NAMES[ingot_furnace[ingot_id]]
        higher = [industry['items'][t['part']] for t in realm_tiers[realm_index] if t['rank'] > rank]
        if len(higher) > 1:
            upgrade_note = f'同境可用{"、".join(higher)}依次覆锻升档。'
        elif higher:
            upgrade_note = f'同境可用{higher[0]}覆锻升档。'
        else:
            upgrade_note = '已是本境最高材阶。'

        gain = 3 * steps['attack_and_mining']
        attacks = []
        for kind, label in WEAPONS:
            base = tier['sword'] + attack_offset[kind]
            value = fmt(base)
            if f'yuanxian:{set_id}_{kind}' in forged:
                value += '～' + fmt(base + gain)
            attacks.append(f'{label} {value}')
        mine_speed = f"{fmt(tier['mine'])}～{fmt(tier['mine'] + gain)}"
        pick_name = PICK_NAMES[tier['pick']]

        weapon_traits = []
        for kind, label in WEAPONS:
            trait_names = '、'.join(row['name'] for row in innate[f'yuanxian:{set_id}_{kind}'])
            weapon_traits.append(f'{label}（{trait_names}）')

        recast_ingots = sorted({
            names['item.yuanxian.' + upgrades['weapons'][f'yuanxian:{set_id}_{k}'.split(':', 1)[1]]['ingot'].split(':', 1)[1]]
            for k, _ in WEAPONS
            if 'ingot' in upgrades['weapons'].get(f'{set_id}_{k}', {})
        })
        recast_note = (
            f'兵器历练满 {upgrades["required_experience"]} 点可用 {upgrades["recast_ingots"]} 枚{recast_ingots[0]}补铸。'
            if recast_ingots else ''
        )

        text[f'quest.{quest_id}.title'] = entry['name']
        text[f'quest.{quest_id}.quest_subtitle'] = (
            f'{realm_name} · 材阶 {rank_label} · {role_tag} · {"主动" if active else "被动"}'
        )
        text[f'quest.{quest_id}.quest_desc'] = [
            role_summary,
            f'&e四件防具&r：护甲 {armor_total}、护甲韧性 {tough_total}、肉身防御 {fmt(body_total)}～{fmt(best_body)}（下品至极品）。',
            f'&e两件效果&r：{two_description(set_id, entry["bonuses"]["two"])}。',
            f'&e四件效果&r：{four_description(set_id, four)}。',
            f'&e主锭与炼制&r：{furnace}炼{ingot_name}（定阶件：{part_name}），四件共需 {total_ingots} 锭'
            f'（头 {armor_cost["helmet"]}、胸 {armor_cost["chestplate"]}、腿 {armor_cost["leggings"]}、靴 {armor_cost["boots"]}），'
            f'每张器谱用 1 书 + 1 锭。{upgrade_note}',
            f'&e同套器物&r：{" / ".join(attacks)} 攻，工具挖速 {mine_speed}（{pick_name}级）。'
            f'兵器特性：{"，".join(weapon_traits)}。{recast_note}',
            '',
            GUIDE_BUTTON,
        ]

    # 默认聚焦正中央的金丹 Ⅱ 档，让五境三档的完整格局一次落在视野内。
    chapter = dict(
        autofocus_id=quest_ids['jindan_taiyin'],
        default_hide_dependency_lines=False,
        default_quest_shape='circle',
        filename=CHAPTER.stem,
        group='5958100000000003',
        icon=dict(id='yuanxian:jindan_jinwu_chestplate'),
        id=CHAPTER_ID,
        images=images,
        order_index=ORDER_INDEX,
        quest_links=[],
        quests=quests,
    )
    return {
        CHAPTER: snbt(chapter) + '\n',
        LANG: merge_chinese(LANG.read_text(encoding='utf-8'), text, prefix=PREFIX, label='套装图鉴'),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true', help='只检查成品与当前套装目录是否一致')
    args = parser.parse_args()
    stale = []
    for path, data in generate().items():
        if path.is_file() and path.read_bytes() == data.encode():
            continue
        stale.append(path.relative_to(ROOT))
        if not args.check:
            path.write_text(data, encoding='utf-8')
    if args.check and stale:
        parser.error('需要重新生成套装图鉴：' + '、'.join(map(str, stale)))
    print(f'套装图鉴已更新 {len(stale)} 个文件。' if stale else '套装图鉴与目录一致。')


if __name__ == '__main__':
    main()
