"""从首领配置、古迹规则与遗迹数据生成 FTB 任务书「首领与探索图鉴」及本章中文条目。"""
from __future__ import annotations

import argparse
from decimal import Decimal, ROUND_HALF_UP
import json
from pathlib import Path

from tools.drop_workbench.quest_techniques import LANG, QUESTS, ROOT, merge_chinese, snbt

CHAPTER = QUESTS / 'chapters/exploration_atlas.snbt'
DATA = ROOT / 'src/main/resources/data/yuanxian'
BLUEPRINTS = ROOT / 'blueprints'
ZH_LANG = ROOT / 'src/main/resources/assets/yuanxian/lang/zh_cn.json'
PREFIX = '595806'
CHAPTER_ID = PREFIX + '0000000000'
ORDER_INDEX = 5
COL_STEP = 3.5

REGION_NAMES = {
    'donghuang': '东荒',
    'lingyue': '灵岳',
    'beiyuan': '北原',
    'donghai': '东海',
    'ximo': '西漠',
    'nanjiang': '南疆',
    'moyu': '魔域',
    'zhongzhou': '中州',
}

REALM_NAMES = {
    'yuanxian:qi_refining': '炼气',
    'yuanxian:foundation_establishment': '筑基',
    'yuanxian:golden_core': '金丹',
    'yuanxian:nascent_soul': '元婴',
    'yuanxian:spirit_transformation': '化神',
}

STAGE_NAMES = {
    'yuanxian:qi_refining': (
        '一层', '二层', '三层', '四层', '五层', '六层', '七层', '八层', '九层',
    ),
    'yuanxian:foundation_establishment': ('初期', '中期', '后期', '圆满'),
    'yuanxian:golden_core': ('初期', '中期', '后期', '圆满'),
    'yuanxian:nascent_soul': ('初期', '中期', '后期', '圆满'),
    'yuanxian:spirit_transformation': ('初期', '中期', '后期', '圆满'),
}


def fmt(value) -> str:
    text = format(Decimal(str(value)).quantize(Decimal('0.01'), rounding=ROUND_HALF_UP).normalize(), 'f')
    return text.rstrip('0').rstrip('.') if '.' in text else text


def sec(ticks) -> str:
    return fmt(Decimal(str(ticks)) / 20)


def realm_label(realm_id: str, stage: int) -> str:
    return REALM_NAMES[realm_id] + STAGE_NAMES[realm_id][stage]


def guide_button(page: str, tooltip: str) -> str:
    return json.dumps({
        'ftb:custom': 'image',
        'image_id': 'item:yuanxian:cultivation_handbook',
        'width': 20,
        'height': 20,
        'align': 'left',
        'click_action': f'run_command:guidemec yuanxian:cultivation open yuanxian:{page}',
        'tooltip': tooltip,
    }, ensure_ascii=False, separators=(',', ':'))


def link_line(*parts) -> str:
    """生成带任务跳转的 JSON 文本行，兼容游戏内与工作台网页。"""
    return json.dumps(list(parts), ensure_ascii=False, separators=(',', ':'))


def page_link(label: str, quest_id: str) -> dict:
    return {
        'text': label,
        'color': 'yellow',
        'underlined': True,
        'clickEvent': {'action': 'change_page', 'value': quest_id},
    }


def load_sources() -> dict:
    read = lambda path: json.loads(path.read_text(encoding='utf-8'))
    return {
        'boss_grounds': read(BLUEPRINTS / 'wilderness/dungeons/boss_grounds.json'),
        'nascent_bosses': read(BLUEPRINTS / 'beasts/nascent_bosses.json'),
        'human_bosses': read(DATA / 'beast/human_bosses.json'),
        'sky_battle': read(DATA / 'beast/sky_battle.json'),
        'field_encounters': read(DATA / 'beast/field_encounters.json'),
        'lotus_guard_boss': read(DATA / 'beast/lotus_guard_boss.json'),
        'thunder_tiger_boss': read(DATA / 'beast/thunder_tiger_boss.json'),
        'encounters': read(BLUEPRINTS / 'wilderness/dungeons/encounters.json'),
        'tomb_layouts': read(BLUEPRINTS / 'wilderness/dungeons/tomb_layouts.json'),
        'landmarks_forms': read(BLUEPRINTS / 'wilderness/landmarks/forms.json'),
        'danxia': read(DATA / 'ruins/danxia.json'),
        'duange': read(DATA / 'ruins/duange_ruin.json'),
        'fuyao': read(DATA / 'ruins/fuyao_ruin.json'),
        'zh': read(ZH_LANG),
    }


def item_name(zh: dict, item_id: str) -> str:
    ns, path = item_id.split(':', 1)
    for kind in ('item', 'block'):
        key = f'{kind}.{ns}.{path}'
        if key in zh:
            return zh[key]
    raise KeyError(f'缺少物品中文名：{item_id}')


def entity_name(zh: dict, entity_id: str) -> str:
    ns, path = entity_id.split(':', 1)
    key = f'entity.{ns}.{path}'
    if key not in zh:
        raise KeyError(f'缺少实体中文名：{entity_id}')
    return zh[key]


def biome_name(zh: dict, biome_id: str) -> str:
    ns, path = biome_id.split(':', 1)
    key = f'biome.{ns}.{path}'
    if key not in zh:
        raise KeyError(f'缺少群系中文名：{biome_id}')
    return zh[key]


def technique_name(zh: dict, tech_id: str) -> str:
    ns, path = tech_id.split(':', 1)
    key = f'cultivation.technique.{ns}.{path}'
    if key not in zh:
        raise KeyError(f'缺少功法中文名：{tech_id}')
    return zh[key]


def row_xs(count: int, step: float = COL_STEP) -> list[float]:
    return [round((i - (count - 1) / 2) * step, 4) for i in range(count)]


# 固定节点顺序，确保任务 ID 稳定不变，支持互相链接与增量维护。
NODE_ORDER = (
    # 排 1：地图首领（按境界从筑基后期至化神后期）
    'boss_han_fushan',
    'boss_wen_jiansu',
    'boss_lu_tingzhou',
    'boss_zhaopo_peacock',
    'boss_pei_shoudeng',
    'boss_yan_dengzhen',
    'boss_zhu_jiuyin',
    # 排 2：6 组野外与古迹首领
    'boss_legacy_guardians',
    'boss_lotus_guard',
    'boss_thunder_tiger',
    'boss_tide_dragon',
    'boss_stele_ape',
    'boss_tomb_corpse_king',
    # 排 3：7 座八州古迹与大陆奇观地貌
    'site_pagoda',
    'site_tomb',
    'site_fort',
    'site_heaven_stair',
    'site_lotus_mountain',
    'site_folded_ridge',
    'site_field_biomes',
    # 排 4：8 项主世界遗迹、远征与矿洞地标
    'site_danxia',
    'site_duange',
    'site_fuyao',
    'site_legacy_ruins',
    'site_expedition_bandit',
    'site_expedition_beast',
    'site_mines',
    'site_wilderness_landmarks',
    # 新节点在末尾分配编号，画到第一排。
    'boss_nine_tailed_fox',
)


def generate():
    src = load_sources()
    zh = src['zh']
    grounds = {g['id']: g for g in src['boss_grounds']['grounds']}
    human = src['human_bosses']['fighters']
    nascent = src['nascent_bosses']
    nascent_art = nascent['battle']['artifacts']
    nascent_fighters = nascent['battle']['fighters']
    sky = src['sky_battle']
    field = src['field_encounters']
    lotus_boss = src['lotus_guard_boss']
    tiger_boss = src['thunder_tiger_boss']
    dungeons = {f['id']: f for f in src['encounters']['forms']}
    sets_per_region = src['encounters']['placement']['sets_per_region']
    tomb_layout_names = ['照井环陵'] + [row['name'] for row in src['tomb_layouts']['layouts']]
    landmarks_count = len(src['landmarks_forms'].get('forms', src['landmarks_forms']))

    qids = {key: f'{PREFIX}01{index:08X}' for index, key in enumerate(NODE_ORDER, 1)}

    guide_exploration = guide_button('getting_started/exploration.md', '打开「探索、境界与城镇向导」')
    guide_ruins = guide_button('getting_started/ruins_and_bosses.md', '打开「遗迹与雷角山君」')
    guide_legacy = guide_button('getting_started/legacy_encounters.md', '打开「遗迹传承」')

    def ground_place(gid: str) -> str:
        g = grounds[gid]
        region = REGION_NAMES[g['region']]
        if g['biome']:
            return f'{region} · {biome_name(zh, g["biome"])} · {g["title"]}'
        return f'{region} · {g["title"]}'

    def human_moves(hid: str) -> str:
        return '、'.join(zh[f'move.yuanxian.{art}'] for art in human[hid]['arts'])

    def nascent_moves(nid: str) -> str:
        return '、'.join(row['name'] for row in nascent['bosses'][nid]['moves'].values())

    def sky_moves(prefix: str, keys: tuple[str, ...]) -> str:
        return '、'.join(zh[f'move.yuanxian.{prefix}_{k}'] for k in keys)

    # 校验全部地图首领均已收录。
    expected_grounds = {'han_fushan', 'wen_jiansu', 'lu_tingzhou', 'zhaopo_peacock', 'pei_shoudeng',
                        'yan_dengzhen', 'zhu_jiuyin', 'nine_tailed_fox'}
    if set(grounds) != expected_grounds:
        raise ValueError(f'首领场地清单与图鉴不符：{set(grounds) ^ expected_grounds}')

    notes_gain = nascent_art['notesGain']
    han_realm = realm_label(human['han_fushan']['realm'], human['han_fushan']['stage'])
    wen_realm = realm_label(human['wen_jiansu']['realm'], human['wen_jiansu']['stage'])
    lu_realm = realm_label(human['lu_tingzhou']['realm'], human['lu_tingzhou']['stage'])
    peacock_realm = realm_label(nascent['battle']['realm'], nascent_fighters['zhaopo_peacock']['stage'])
    pei_realm = realm_label(nascent['battle']['realm'], nascent_fighters['pei_shoudeng']['stage'])
    sky_realm = realm_label(sky['realm'], sky['stage'])
    lotus_realm = realm_label(lotus_boss['encounter']['realm'], lotus_boss['encounter']['stage'])
    tiger_realm = realm_label(tiger_boss['encounter_realm'], tiger_boss['encounter_stage'])
    tide_realm = realm_label(field['tide_dragon']['realm'], field['tide_dragon']['stage'])
    ape_realm = realm_label(field['stele_ape']['realm'], field['stele_ape']['stage'])

    danxia_manual = technique_name(zh, src['danxia']['manual'])
    duange_manual = technique_name(zh, src['duange']['manual'])
    fuyao_manual = technique_name(zh, src['fuyao']['manual'])

    entries: dict[str, dict] = {
        # -------------------- 排 1：8 位地图首领 --------------------
        'boss_han_fushan': {
            'title': entity_name(zh, 'yuanxian:han_fushan'),
            'canvas_sub': f'{han_realm} · 伏山拳场',
            'subtitle': f'{han_realm} · 地图首领 · 拳修',
            'icon': grounds['han_fushan']['reward'],
            'shape': 'hexagon',
            'tasks': [{'type': 'item', 'item': grounds['han_fushan']['reward']}],
            'desc': [
                f'&e地点&r：{ground_place("han_fushan")}（放大舆图勾选「首领」看星标）。',
                f'&e邀战&r：{grounds["han_fushan"]["hint"]}切磋点到为止，可反复再战。',
                f'&e招式与应对&r：{human_moves("han_fushan")}。铁山靠出招时侧移避开冲锋；三叠崩拳躲过第一记短拳后仍要防肘扫与二次沉肩转向。',
                f'&e首胜奖励&r：{item_name(zh, grounds["han_fushan"]["reward"])}（按个人保存，右击研读提升拳掌资质 {notes_gain} 点）。',
                '',
                guide_exploration,
            ],
        },
        'boss_wen_jiansu': {
            'title': entity_name(zh, 'yuanxian:wen_jiansu'),
            'canvas_sub': f'{wen_realm} · 丹砂别院',
            'subtitle': f'{wen_realm} · 地图首领 · 丹修',
            'icon': grounds['wen_jiansu']['reward'],
            'shape': 'hexagon',
            'tasks': [{'type': 'item', 'item': grounds['wen_jiansu']['reward']}],
            'desc': [
                f'&e地点&r：{ground_place("wen_jiansu")}（放大舆图勾选「首领」看星标）。',
                f'&e邀战&r：{grounds["wen_jiansu"]["hint"]}切磋点到为止。',
                f'&e招式与应对&r：{human_moves("wen_jiansu")}。火莲散从原莲心展开六瓣，需盯着莲心找间隙；她在气血降至 65% 与 30% 时会服丹回血。',
                f'&e首胜奖励&r：{item_name(zh, grounds["wen_jiansu"]["reward"])}（右击研读提升炼丹资质 {notes_gain} 点，拒绝分丹获胜多得一份）。',
                '',
                guide_exploration,
            ],
        },
        'boss_lu_tingzhou': {
            'title': entity_name(zh, 'yuanxian:lu_tingzhou'),
            'canvas_sub': f'{lu_realm} · 沉舟剑坞',
            'subtitle': f'{lu_realm} · 地图首领 · 剑修',
            'icon': grounds['lu_tingzhou']['reward'],
            'shape': 'hexagon',
            'tasks': [{'type': 'item', 'item': grounds['lu_tingzhou']['reward']}],
            'desc': [
                f'&e地点&r：{ground_place("lu_tingzhou")}（放大舆图勾选「首领」看星标）。',
                f'&e邀战&r：{grounds["lu_tingzhou"]["hint"]}切磋点到为止，可反复再战。',
                f'&e招式与应对&r：{human_moves("lu_tingzhou")}。留锋斩先突进后沿实际剑路回斩，避到剑路外等回斩掠过再贴近；悬星剑连飞三剑且逐剑重瞄，需留足连续闪避空间。',
                f'&e首胜奖励&r：{item_name(zh, grounds["lu_tingzhou"]["reward"])}（右击研读提升剑术资质 {notes_gain} 点）。',
                '',
                guide_exploration,
            ],
        },
        'boss_zhaopo_peacock': {
            'title': entity_name(zh, 'yuanxian:zhaopo_peacock'),
            'canvas_sub': f'{peacock_realm} · 落翎洲',
            'subtitle': f'{peacock_realm} · 地图首领 · 气血 {nascent_fighters["zhaopo_peacock"]["health"]}',
            'icon': grounds['zhaopo_peacock']['reward'],
            'shape': 'hexagon',
            'tasks': [{'type': 'item', 'item': grounds['zhaopo_peacock']['reward']}],
            'desc': [
                f'&e地点&r：{ground_place("zhaopo_peacock")}（放大舆图勾选「首领」看星标）。',
                f'&e邀战&r：{grounds["zhaopo_peacock"]["hint"]}每位参与攻击且结算时仍在场的玩家各自记录首胜。',
                f'&e招式与应对&r：{nascent_moves("zhaopo_peacock")}。会记下三次脚印并朝最后落脚处落下扇形羽雨；展翼时向侧面闪开，等它收翎时击伤本体即可击落并打入失衡。',
                f'&e首胜奖励&r：{item_name(zh, grounds["zhaopo_peacock"]["reward"])}，在工作台配竹子、玄铁锭合成{item_name(zh, "yuanxian:soul_eye_fan")}（右击立起拦截飞行攻击的羽屏 {sec(nascent_art["screenDuration"])} 秒）。',
                '',
                guide_exploration,
            ],
        },
        'boss_pei_shoudeng': {
            'title': entity_name(zh, 'yuanxian:pei_shoudeng'),
            'canvas_sub': f'{pei_realm} · 悬棺渡',
            'subtitle': f'{pei_realm} · 地图首领 · 气血 {nascent_fighters["pei_shoudeng"]["health"]}',
            'icon': grounds['pei_shoudeng']['reward'],
            'shape': 'hexagon',
            'tasks': [{'type': 'item', 'item': grounds['pei_shoudeng']['reward']}],
            'desc': [
                f'&e地点&r：{ground_place("pei_shoudeng")}（放大舆图勾选「首领」看星标）。',
                f'&e邀战&r：{grounds["pei_shoudeng"]["hint"]}每位参与攻击且结算时仍在场的玩家各自记录首胜。',
                f'&e招式与应对&r：{nascent_moves("pei_shoudeng")}。开战召出一具持钺尸王（气血 {nascent_fighters["tomb_corpse_king"]["health"]}）并借系命索分摊伤害；第二声铃响后尸王锁定冲阵，趁冲阵击伤裴守灯可断索令两者同时失衡。先破其肉身时须打散离体元婴，防止借尸还魂。',
                f'&e首胜奖励&r：{item_name(zh, grounds["pei_shoudeng"]["reward"])}，在工作台配赤铜锭、下品灵石修复为{item_name(zh, "yuanxian:corpse_bell")}（右击唤出持钺尸将助战 {sec(nascent_art["bellDuration"])} 秒）。',
                '',
                guide_exploration,
            ],
        },
        'boss_yan_dengzhen': {
            'title': entity_name(zh, 'yuanxian:yan_dengzhen'),
            'canvas_sub': f'{sky_realm} · 峰外双阙',
            'subtitle': f'{sky_realm} · 地图首领 · 御空交战',
            'icon': grounds['yan_dengzhen']['reward'],
            'shape': 'hexagon',
            'tasks': [{'type': 'item', 'item': grounds['yan_dengzhen']['reward']}],
            'desc': [
                f'&e地点&r：{ground_place("yan_dengzhen")}（放大舆图勾选「首领」或「奇观」）。',
                link_line('所属奇观：', page_link('通天之阶', qids['site_heaven_stair']), '。'),
                f'&e邀战&r：化神后学会《御空诀》。{grounds["yan_dengzhen"]["hint"]}腾空后再按住跳跃御空，落在悬空石阶上可恢复余量。',
                f'&e招式与应对&r：{sky_moves("yan_dengzhen", ("chase", "rain", "cleave", "level", "fall"))}。击破飞出的石阶可降低其肉身防御；顶部出现「破绽」提示时肉身防御减半。',
                f'&e首胜奖励&r：{item_name(zh, grounds["yan_dengzhen"]["reward"])}（右击踏空而起，获得 {sec(nascent_art["stepDuration"])} 秒缓降）。',
                '',
                guide_exploration,
            ],
        },
        'boss_zhu_jiuyin': {
            'title': entity_name(zh, 'yuanxian:zhu_jiuyin'),
            'canvas_sub': f'{sky_realm} · 昼夜冰渊',
            'subtitle': f'{sky_realm} · 地图首领 · 御空交战',
            'icon': grounds['zhu_jiuyin']['reward'],
            'shape': 'hexagon',
            'tasks': [{'type': 'item', 'item': grounds['zhu_jiuyin']['reward']}],
            'desc': [
                f'&e地点&r：{ground_place("zhu_jiuyin")}（放大舆图勾选「首领」看星标）。',
                f'&e邀战&r：先学会《御空诀》。{grounds["zhu_jiuyin"]["hint"]}御空诀大成后，接近龙背或冰峰时按跳跃可以借力。',
                f'&e招式与应对&r：{sky_moves("zhu_jiuyin", ("see", "shut", "winter", "summer", "coil"))}。打灭角上八盏灯可降低其攻击力；收招露出「破绽」时肉身防御减半。',
                f'&e首胜奖励&r：{item_name(zh, grounds["zhu_jiuyin"]["reward"])}（右击获得 {sec(nascent_art["lampDuration"])} 秒夜视，并高亮 {nascent_art["lampRadius"]} 格内敌人轮廓）。',
                '',
                guide_exploration,
            ],
        },

        'boss_nine_tailed_fox': {
            'title': entity_name(zh, 'yuanxian:nine_tailed_fox'),
            'canvas_sub': f'{sky_realm} · 青丘月泽',
            'subtitle': f'{sky_realm} · 地图首领 · 湖心迎战',
            'icon': grounds['nine_tailed_fox']['reward'],
            'shape': 'hexagon',
            'tasks': [{'type': 'item', 'item': grounds['nine_tailed_fox']['reward']}],
            'desc': [
                f'&e地点&r：{ground_place("nine_tailed_fox")}。舆图的首领星标指向月洞门。',
                f'&e邀战&r：{grounds["nine_tailed_fox"]["hint"]}同伴也要右击照壁加入。此战无需学会《御空诀》。',
                '&e招式与应对&r：看额间朱纹辨认真身。被擒龙尾缠住时，打中身边的狐尾就能脱身。天狐法相显化后，攻击法相的头和前爪也能伤到真身。',
                f'&e首胜奖励&r：{item_name(zh, grounds["nine_tailed_fox"]["reward"])}，右击研读可提升火灵根资质 {notes_gain} 点。',
                '',
                guide_exploration,
            ],
        },

        # -------------------- 排 2：6 组野外与古迹首领 --------------------
        'boss_legacy_guardians': {
            'title': '四灵传承守卫',
            'canvas_sub': '炼气四层 · 四组传承',
            'subtitle': '炼气四层起 · 遗迹传承守卫（四位）',
            'icon': 'yuanxian:guiyan_sword',
            'shape': 'diamond',
            'tasks': [
                {'type': 'kill', 'entity': 'yuanxian:wandering_sword', 'value': 1, 'title': '击败游剑妖'},
                {'type': 'kill', 'entity': 'yuanxian:mirror_wraith', 'value': 1, 'title': '击败照影妖'},
                {'type': 'kill', 'entity': 'yuanxian:ember_toad', 'value': 1, 'title': '击败吞火蟾'},
                {'type': 'kill', 'entity': 'yuanxian:stele_guardian', 'value': 1, 'title': '击败守碑石灵'},
            ],
            'desc': [
                '四组可学炼气四层传承绝技的守卫，分别掉落专属核心并产出配套器物。',
                f'&e游剑妖&r：森林/平原/草甸/针叶林剑痕碑旁苏醒，侧移突刺后露收招；掉{item_name(zh, "yuanxian:sword_spirit_core")}（起坯{item_name(zh, "yuanxian:guiyan_sword")}），试炼后拓印碑文可得《回锋御剑诀》。',
                f'&e照影妖&r：沼泽与河岸出现，延迟回击玩家攻击时的旧位置；掉{item_name(zh, "yuanxian:watermarked_silk")}（水中右击得《分影步》，亦可制{item_name(zh, "yuanxian:zhaoshui_mirror")}）。',
                f'&e吞火蟾&r：恶地与热带草原出现，吞火蓄势喷吐后长喘；掉{item_name(zh, "yuanxian:ember_cinnabar")}（制{item_name(zh, "yuanxian:chiyu_gourd")}），关联《伏火诀》。',
                f'&e守碑石灵&r：镇岳碑旁苏醒，重击放出外扩地面震纹；掉{item_name(zh, "yuanxian:stele_stone_heart")}（制{item_name(zh, "yuanxian:zhenyue_ruler")}），试炼后拓印碑文可得《镇岳诀》。',
                link_line('小遗址定位见：', page_link('剑痕与镇岳碑遗址', qids['site_legacy_ruins']), '。'),
                '',
                guide_legacy,
            ],
        },
        'boss_lotus_guard': {
            'title': entity_name(zh, 'yuanxian:lotus_guard'),
            'canvas_sub': f'{lotus_realm} · 石莲山',
            'subtitle': f'{lotus_realm} · 野外首领 · 东荒唯一战台',
            'icon': 'yuanxian:lotus_guard_plate',
            'shape': 'diamond',
            'tasks': [{'type': 'kill', 'entity': 'yuanxian:lotus_guard', 'value': 1, 'title': '击败伏莲兽'}],
            'desc': [
                '&e地点&r：新建修仙大陆的东荒野外·石莲山中央战台。',
                link_line('所在地形见：', page_link('石莲山', qids['site_lotus_mountain']), '。'),
                '&e触发与机制&r：生存或冒险玩家靠近战台后自动苏醒，击败后下个月初重新出现。平时岩甲护身，侧甲拍落后对应侧腹短时间暴露，承受 '
                f'{fmt(lotus_boss["armor"]["weak_multiplier"])} 倍伤害。',
                f'&e掉落&r：{item_name(zh, "yuanxian:lotus_guard_plate")}（1–2 份，受抢夺加成）、妖兽皮和妖兽骨各 3 份（受抢夺加成）。',
                '',
                guide_exploration,
            ],
        },
        'boss_thunder_tiger': {
            'title': entity_name(zh, 'yuanxian:thunder_tiger'),
            'canvas_sub': f'{tiger_realm} · 山地洞府',
            'subtitle': f'{tiger_realm} · 野外首领 · 石谷巢穴',
            'icon': 'yuanxian:thunder_tiger_spawn_egg',
            'shape': 'diamond',
            'tasks': [
                {'type': 'structure', 'structure': 'yuanxian:thunder_tiger_lair', 'title': '探访雷角山君巢穴'},
                {'type': 'kill', 'entity': 'yuanxian:thunder_tiger', 'value': 1, 'title': '击败雷角山君'},
            ],
            'desc': [
                '&e地点&r：主世界山地与草甸新生成区块中的石谷巢穴；普通玩家可输入 /exploration guide tiger 查阅线索。',
                f'&e招式与断角&r：裂山爪、撼岳扑、踏地惊雷、山君雷啸。气血低于 {fmt(tiger_boss["phase_health_fraction"] * 100)}% 进入二阶段，落雷压力提高且伤害乘 {fmt(tiger_boss["phase_two"]["damage_multiplier"])}。诱使扑击撞上洞府石柱会短暂低头露角，攻击头部或雷角可破角压制雷法。',
                '&e掉落&r：妖兽皮、妖兽骨各 3 份（受抢夺加成）和 1 颗筑基妖丹。每座巢穴同时只有一只，击败后下个月初重新出现；中途撤退会保留它的伤势和断角。',
                '',
                guide_ruins,
            ],
        },
        'boss_tide_dragon': {
            'title': entity_name(zh, 'yuanxian:tide_dragon'),
            'canvas_sub': f'{tide_realm} · 三汊潮滩',
            'subtitle': f'{tide_realm} · 野外首领 · 东海特色地貌',
            'icon': 'yuanxian:tidal_gorge_seal',
            'shape': 'diamond',
            'tasks': [{'type': 'kill', 'entity': 'yuanxian:tide_dragon', 'value': 1, 'title': '击败回潮螭'}],
            'desc': [
                f'&e地点&r：东海·{biome_name(zh, "yuanxian:three_tidal_flats")}三条潮沟汇向湾口处。',
                link_line('所在地形见：', page_link('三汊潮滩与赤砾风槽', qids['site_field_biomes']), '。'),
                f'&e机制与弱点&r：进入遭遇范围触发，击败后下个月初重新出现。以近身扫击和涨潮逼迫换位，满潮时可退上高岸；触动峡口旧水闸可提前回潮，回潮时鳃侧暴露，承受 {fmt(field["encounter"]["weak_point_multiplier"])} 倍伤害。',
                f'&e掉落&r：{item_name(zh, "yuanxian:tide_dragon_scale")}（1–2 份，受抢夺加成）与{item_name(zh, "yuanxian:tidal_gorge_seal")}。',
                '',
                guide_exploration,
            ],
        },
        'boss_stele_ape': {
            'title': entity_name(zh, 'yuanxian:stele_ape'),
            'canvas_sub': f'{ape_realm} · 赤砾风槽',
            'subtitle': f'{ape_realm} · 野外首领 · 西漠特色地貌',
            'icon': 'yuanxian:old_pass_seal',
            'shape': 'diamond',
            'tasks': [{'type': 'kill', 'entity': 'yuanxian:stele_ape', 'value': 1, 'title': '击败背碑石猿'}],
            'desc': [
                f'&e地点&r：西漠·{biome_name(zh, "yuanxian:red_gravel_windcuts")}宽谷与可绕行的裂沟处。',
                link_line('所在地形见：', page_link('三汊潮滩与赤砾风槽', qids['site_field_biomes']), '。'),
                f'&e机制与弱点&r：进入遭遇范围触发，击败后下个月初重新出现。抡臂横扫并投掷关碑，落下的关碑可临时充当过沟桥梁；落碑后石猿背部榫窝暴露，承受 {fmt(field["encounter"]["weak_point_multiplier"])} 倍伤害。',
                f'&e掉落&r：{item_name(zh, "yuanxian:stele_ape_marrow")}（1–2 份，受抢夺加成）与{item_name(zh, "yuanxian:old_pass_seal")}。',
                '',
                guide_exploration,
            ],
        },
        'boss_tomb_corpse_king': {
            'title': entity_name(zh, 'yuanxian:tomb_corpse_king'),
            'canvas_sub': '随州定境 · 古陵深墓',
            'subtitle': '境界随古陵所在州 · 沉渊古陵地宫首领',
            'icon': 'yuanxian:tomb_corpse_king_spawn_egg',
            'shape': 'diamond',
            'tasks': [{'type': 'kill', 'entity': 'yuanxian:tomb_corpse_king', 'value': 1, 'title': '击败镇陵尸王'}],
            'desc': [
                '&e地点&r：八州沉渊古陵地宫最深处的镇棺殿（需先熄灭两间守灯房再下三层深墓）。',
                link_line('古陵走法与赤匣见：', page_link('沉渊古陵地宫', qids['site_tomb']), '。'),
                '&e招式与应对&r：近身以左爪探抓、右手青铜钺下劈；俯身蓄力冲锋时可绕到殿柱背后让它撞停并露出破绽，未被挡住则在终点震地。',
                '&e奖励&r：亲自参战击败后可开启棺旁赤漆镇印匣，凑齐三张同名残卷合卷。镇棺殿地面印石可供未参战队友补战。',
                '',
                guide_exploration,
            ],
        },

        # -------------------- 排 3：7 座八州古迹与大陆奇观地貌 --------------------
        'site_pagoda': {
            'title': '镇妖浮屠塔院',
            'canvas_sub': f'八州古迹 · 每州 {sets_per_region} 座',
            'subtitle': f'八州古迹 · 镇塔剑灵 · {len(dungeons["pagoda"]["rooms"])} 处战区',
            'icon': 'yuanxian:legendary_treasure_chest',
            'shape': 'rsquare',
            'tasks': [{'type': 'checkmark', 'title': '已探访镇妖浮屠塔院'}],
            'desc': [
                '&e定位&r：在野外右击搜寻罗盘（桥头杂货铺 30 枚下品灵石有售，江湖榜「肃清野径」亦赠），将本州最近未上图的古迹标到「天下」舆图。入内输入 /yuanxian dungeon 可查战果。',
                f'&e路线与首领&r：首领为{dungeons["pagoda"]["boss"]}，可借用二、四、六层仍亮着的箭、剑、镜三道阵印；破印能减少其招式。',
                '&e三只赤漆镇印匣&r：清掉二/四/六层守卫开七层西匣；右击七层玉璧或印石击败镇塔剑灵开东匣；从后院进塔底石室右击悬盘清两批守卫开秘藏匣。',
                '&e战利品&r：原版共用箱产灵石、灵膳、丹药、材料与本州境界锭；个人铜箱、青玉匣与三只赤匣各自保存库存，三只赤匣各出一张同名功法残卷。',
                '',
                guide_exploration,
            ],
        },
        'site_tomb': {
            'title': '沉渊古陵地宫',
            'canvas_sub': f'八州古迹 · 四种布局',
            'subtitle': f'八州古迹 · {dungeons["tomb"]["boss"]} · 每州 {sets_per_region} 座',
            'icon': 'yuanxian:rare_treasure_chest',
            'shape': 'rsquare',
            'tasks': [{'type': 'checkmark', 'title': '已探访沉渊古陵地宫'}],
            'desc': [
                '&e定位与布局&r：用搜寻罗盘标图或直接进入后在舆图显示布局名。同州两座采用不同地下布局，共四种：'
                + '、'.join(tomb_layout_names) + '（各 20–48 间开放战区，落差 69–93 格）。',
                '&e三只赤漆镇印匣&r：按祭殿与分路灯纹找两间守灯房击败掌灯校尉，开前殿守灯匣；清前殿两侧殉器室开秘藏匣；两灯熄灭后经石棺旁阶道下三层深墓，击败镇陵尸王开棺旁首领匣。',
                link_line('深墓首领打法见：', page_link('镇陵尸王', qids['boss_tomb_corpse_king']), '。'),
                '&e同行与补战&r：靠近队友可用 /yuanxian dungeon invite 邀请同行；别人已清的房间可右击地面印石补战拿开箱资格。',
                '',
                guide_exploration,
            ],
        },
        'site_fort': {
            'title': '黑风悬崖大寨',
            'canvas_sub': f'八州古迹 · 每州 {sets_per_region} 座',
            'subtitle': f'八州古迹 · {dungeons["fort"]["boss"]} · {len(dungeons["fort"]["rooms"])} 处战区',
            'icon': 'yuanxian:ridge_reaver_spawn_egg',
            'shape': 'rsquare',
            'tasks': [{'type': 'checkmark', 'title': '已探访黑风悬崖大寨'}],
            'desc': [
                '&e定位&r：在野外使用搜寻罗盘标出本州古迹位置并追踪，入内可用 /yuanxian dungeon 查看战果与赤匣条件。',
                '&e哨楼与援兵&r：西哨、东哨、高哨分别指挥长屋、锻坊与校场的援兵。夺下哨楼会降旗；先清驻军也可减少援兵，但夺哨战果需占领哨楼。',
                f'&e三只赤漆镇印匣&r：占领三座哨楼中的任意两座去东崖库楼开前匣；清西厢与东崖库楼开后匣；登上聚义堂主座击败{dungeons["fort"]["boss"]}、两名亲卫及应召援兵开主座匣。',
                '&e战利品&r：含原版共用箱与个人三档箱，三只赤匣各出一张同本功法残卷，叠放右击合卷。',
                '',
                guide_exploration,
            ],
        },
        'site_heaven_stair': {
            'title': '通天之阶',
            'canvas_sub': '中州奇观 · 190 级石阶',
            'subtitle': '中州唯一奇观 · 九台五战台 · 峰外双阙',
            'icon': 'minecraft:chiseled_stone_bricks',
            'shape': 'rsquare',
            'tasks': [{'type': 'biome', 'biome': 'yuanxian:heaven_stair', 'title': '踏上通天峰'}],
            'desc': [
                '&e位置&r：新建修仙大陆的中州野外唯一生成，占地约 253×569 格、峰顶高出山脚 190 格，有官道接至镇口；在「天下」舆图开启「奇观」图层即可看到标记。',
                '&e结构&r：190 级石阶分九段，设九处平台（碑亭、歇脚廊、登云关、问心台、断桥、钟台、悬阁、雷松台、问天观），其中五座为圆圈战台。山体范围内不自然刷怪。',
                link_line('峰顶以外有悬空断阶与峰外双阙，化神后学会《御空诀》可邀战：', page_link('晏登真', qids['boss_yan_dengzhen']), '。'),
                '',
                guide_exploration,
            ],
        },
        'site_lotus_mountain': {
            'title': '石莲山',
            'canvas_sub': '东荒唯一地貌 · 莲池战台',
            'subtitle': '东荒特色地貌 · 伏莲兽栖息地',
            'icon': 'yuanxian:calm_lotus',
            'shape': 'rsquare',
            'tasks': [{'type': 'checkmark', 'title': '已探访东荒石莲山'}],
            'desc': [
                '&e位置&r：新建修仙大陆的东荒野外按种子唯一择址，避开城镇、宗门、官道与矿洞。',
                '&e结构与遭遇&r：整座山体环绕水池与中央战台，踏入中央战台即可触发炼气九层首领伏莲兽苏醒。',
                link_line('战台首领机制见：', page_link('伏莲兽', qids['boss_lotus_guard']), '。'),
                '',
                guide_exploration,
            ],
        },
        'site_folded_ridge': {
            'title': '折山岭',
            'canvas_sub': '灵岳唯一地貌 · 叠层岩壁',
            'subtitle': '灵岳特色地貌 · 灯妖与岩鳐栖息地',
            'icon': 'yuanxian:lantern_carrier_spawn_egg',
            'shape': 'rsquare',
            'tasks': [{'type': 'biome', 'biome': 'yuanxian:folded_ridge', 'title': '踏入折山岭'}],
            'desc': [
                f'&e位置&r：新建修仙大陆的灵岳野外按种子唯一生成，对应独立群系「{biome_name(zh, "yuanxian:folded_ridge")}」。',
                f'&e地貌与生态&r：由层叠折层岩体与天然夹层构成，岩隙生有灯苔和鳞蕨。夹层地面栖息{entity_name(zh, "yuanxian:lantern_carrier")}，高耸岩壁栖息{entity_name(zh, "yuanxian:cliff_ray")}。',
                '&e提示&r：夹层落差与峭壁视线受限，深入前备好照明与落脚方块。',
                '',
                guide_exploration,
            ],
        },
        'site_field_biomes': {
            'title': '潮滩与风槽',
            'canvas_sub': '东海 / 西漠 · 首领地貌',
            'subtitle': '三汊潮滩（东海）· 赤砾风槽（西漠）',
            'icon': 'yuanxian:tide_dragon_scale',
            'shape': 'rsquare',
            'tasks': [
                {'type': 'biome', 'biome': 'yuanxian:three_tidal_flats', 'title': '踏入三汊潮滩'},
                {'type': 'biome', 'biome': 'yuanxian:red_gravel_windcuts', 'title': '踏入赤砾风槽'},
            ],
            'desc': [
                f'&e东海·{biome_name(zh, "yuanxian:three_tidal_flats")}&r：三条潮沟汇向湾口，近水泥滩栖息{entity_name(zh, "yuanxian:tide_mud_crab")}（掉泥纹钳钙、潮蟹盐囊）；峡口设有可触发的旧水闸。',
                f'&e西漠·{biome_name(zh, "yuanxian:red_gravel_windcuts")}&r：宽谷与断沟地貌，砂砾坡肩栖息{entity_name(zh, "yuanxian:hook_jaw_scorpion")}（掉钩颚黑壳、凝砂尾节）。',
                link_line('两处地貌分别坐镇野外首领：', page_link('回潮螭', qids['boss_tide_dragon']), ' 与 ', page_link('背碑石猿', qids['boss_stele_ape']), '。'),
                '',
                guide_exploration,
            ],
        },

        # -------------------- 排 4：8 项主世界遗迹、远征与矿洞地标 --------------------
        'site_danxia': {
            'title': '丹霞旧观',
            'canvas_sub': '原生遗迹 · 药园/内库',
            'subtitle': '主世界林地与平原 · 共享残阵二选一',
            'icon': 'yuanxian:spirit_soil',
            'shape': 'rsquare',
            'tasks': [{'type': 'structure', 'structure': 'yuanxian:danxia_ruin', 'title': '探访丹霞旧观'}],
            'desc': [
                '&e位置&r：主世界新生成区块的森林、白桦林、草甸、平原与樱花林。地表为残门、荒芜药园和破损主殿，铜渠与后殿塌洞通向地下丹室。',
                '&e残阵抉择&r：找到残阵核心后，空手右击预览复苏药园，潜行右击预览修复内库，期限内重复同一操作确认。每处遗迹全服仅能选一次，不可反悔，破坏核心会失去机会。',
                f'&e收益&r：选药园可得成熟灵药与灵土；选内库可得《{danxia_manual}》秘籍、凝神丹方与下品灵石。',
                '',
                guide_ruins,
            ],
        },
        'site_duange': {
            'title': '断戈营垒',
            'canvas_sub': '原生遗迹 · 三段推进战',
            'subtitle': f'主世界平原与草甸 · {src["duange"]["recommended"]}',
            'icon': 'minecraft:iron_sword',
            'shape': 'rsquare',
            'tasks': [{'type': 'structure', 'structure': 'yuanxian:duange_ruin', 'title': '探访断戈营垒'}],
            'desc': [
                f'&e位置与建议&r：主世界新生成区块的平原、草甸与裸岩山峰，{src["duange"]["recommended"]}。',
                '&e机制&r：按营垒路线依次触发三段守卫战，跳过前方直接冲到宝匣旁不会解封。暂退会保留进度，切和平移除敌人不计作击败。',
                f'&e收益&r：清完全部绑定守卫后解封共享宝匣，产出《{duange_manual}》秘籍、下品灵石与回灵丹。',
                '',
                guide_ruins,
            ],
        },
        'site_fuyao': {
            'title': '伏妖残殿',
            'canvas_sub': '原生遗迹 · 三波试炼',
            'subtitle': f'主世界林地 · {src["fuyao"]["recommended"]}',
            'icon': 'yuanxian:demon_wolf_spawn_egg',
            'shape': 'rsquare',
            'tasks': [{'type': 'structure', 'structure': 'yuanxian:fuyao_ruin', 'title': '探访伏妖残殿'}],
            'desc': [
                f'&e位置与建议&r：主世界新生成区块的森林、针叶林与黑森林，{src["fuyao"]["recommended"]}。下沉古殿屋面与东墙留有塌口。',
                '&e机制&r：右击殿内封印宝匣开启三波妖狼试炼，无需入场钥匙也不封锁退路。清完全部波次后宝匣赤印转青并解封。',
                f'&e收益&r：共享宝匣产出《{fuyao_manual}》秘籍、下品灵石、养元丹与回灵丹。',
                '',
                guide_ruins,
            ],
        },
        'site_legacy_ruins': {
            'title': '剑痕与镇岳碑',
            'canvas_sub': '原生小遗址 · 拓印传承',
            'subtitle': '主世界林地与平原 · 剑痕碑与镇岳碑',
            'icon': 'yuanxian:sword_inscription',
            'shape': 'rsquare',
            'tasks': [
                {'type': 'structure', 'structure': 'yuanxian:legacy_sword_ruin', 'title': '探访剑痕碑遗址'},
                {'type': 'structure', 'structure': 'yuanxian:legacy_mountain_ruin', 'title': '探访镇岳碑遗址'},
            ],
            'desc': [
                '&e位置&r：主世界新生成的森林、平原、草甸与针叶林小遗迹内分别出现剑痕碑与镇岳碑。',
                '&e流程&r：触动石碑唤醒对应守卫并完成试炼，再用纸拓印碑文；手持拓本右击制符案，耗 3 张素符纸与 1 份朱砂灵墨誊写成《回锋御剑诀》或《镇岳诀》。',
                link_line('四组守卫机制与器物见：', page_link('四灵传承守卫', qids['boss_legacy_guardians']), '。'),
                '&e备用来源&r：四门传承秘籍亦可在东海、西漠、南疆、魔域或中州天衡殿「暗市遗迹寻访」订购。',
                '',
                guide_legacy,
            ],
        },
        'site_expedition_bandit': {
            'title': '远征·山寨清剿',
            'canvas_sub': '江湖榜秘境 · 四种布局',
            'subtitle': '千机阁江湖榜第二页 · 独立维度远征',
            'icon': 'yuanxian:qingfeng_sword',
            'shape': 'rsquare',
            'tasks': [{'type': 'checkmark', 'title': '已完成一次山寨清剿远征'}],
            'desc': [
                '&e入口&r：在千机阁江湖榜第二页接取「山寨清剿」，按 H 打开「行迹」进入独立维度（接单后开打前可用 /expedition invite 邀请队友）。敌人境界按签发州锁定。',
                '&e布局与路线&r：前后段组合共四张地图（中庭粮车 / 断涧粮道 × 后山双峰 / 东院），依次清理寨门、车场、校场与寨主，输入 /expedition status 可查方位。',
                '&e结算&r：清完必经守敌后在归程台右击磁石验核，回江湖榜领赏。中州签发的化神局完成验核后，可任选一本化神绝技秘籍。',
                '',
                guide_exploration,
            ],
        },
        'site_expedition_beast': {
            'title': '远征·兽巢讨伐',
            'canvas_sub': '江湖榜秘境 · 四种布局',
            'subtitle': '千机阁江湖榜第二页 · 独立维度远征',
            'icon': 'yuanxian:demon_lure_pearl',
            'shape': 'rsquare',
            'tasks': [{'type': 'checkmark', 'title': '已完成一次兽巢讨伐远征'}],
            'desc': [
                '&e入口&r：在千机阁江湖榜第二页接取「兽巢讨伐」，按 H 打开「行迹」进入独立维度，队伍与境界随签发地冻结，暂离后重进保留进度。',
                '&e布局与路线&r：前后段组合共四张地图（双岔岩厅 / 折牙岩道 × 暗河巢岛 / 普通巢厅），依次清理狼群、守兽与巢主，赤甲蜥支路可选。',
                '&e结算&r：清完必经守敌后在出口归程台右击磁石验核，回江湖榜领赏。中州化神局同样可任选一本化神绝技秘籍。',
                '',
                guide_exploration,
            ],
        },
        'site_mines': {
            'title': '大矿洞与矿口',
            'canvas_sub': '修仙大陆 · 竖井与洞厅',
            'subtitle': '东荒天然大矿洞 · 城郊矿场与各州矿口',
            'icon': 'yuanxian:talisman_mine',
            'shape': 'rsquare',
            'tasks': [{'type': 'checkmark', 'title': '已探访大矿洞或各州矿口'}],
            'desc': [
                '&e东荒大矿洞&r：新建修仙大陆首次加入可领一张入矿符，手持右击直达东荒天然洞厅（无消耗，去程一次性，装有 Waystones 时落点旁设「东荒矿场」石碑）。洞厅另连 72–184 格深的三层竖井矿道。',
                '&e城郊与各州矿口&r：初始城出城官道旁设城郊矿场，其余各州野外也有天然矿口，均配地面工棚、工作台熔炉与下行 45 格的三层煤/铁/铜竖井矿道，且直连天然洞窟。',
                '&e提示&r：人工通道带火把照明，深入天然洞体仍需自备火把与返程手段。',
                '',
                guide_exploration,
            ],
        },
        'site_wilderness_landmarks': {
            'title': '八州行旅地标',
            'canvas_sub': f'修仙大陆 · {landmarks_count} 种结构',
            'subtitle': f'修仙大陆八州 · {landmarks_count} 种行旅与观光小结构',
            'icon': 'yuanxian:common_treasure_chest',
            'shape': 'rsquare',
            'tasks': [{'type': 'checkmark', 'title': '已探访八州行旅地标'}],
            'desc': [
                f'&e分布&r：新建修仙大陆在八州官道与特色地貌旁生成共 {landmarks_count} 种小结构，包括 4 种可过夜破庙（土地庙、山神庙、沙中佛堂、树缠庙）、风雨廊桥、州界碑亭及 23 种州别地貌建筑（如悬根索台、珊瑚看潮窗、冰封旧渡、熔沟铁索桥等）。',
                '&e个人探索箱&r：每处地标均藏有 1 只个人宝箱（铜箍木箱、青玉嵌匣或赤漆镇印匣），按所在州倍率产出灵石、本州物资与功法残卷；可在 H「功法 → 寻卷」指定保底流派。',
                '&e提示&r：破庙与树屋内的铺位可安全过夜并回满生命，不覆盖原重生点。',
                '',
                guide_exploration,
            ],
        },
    }

    if set(entries) != set(NODE_ORDER):
        raise ValueError(f'节点表与固定顺序不符：{set(entries) ^ set(NODE_ORDER)}')

    rows = (
        (
            0.0,
            '&7地图首领 · 舆图勾选「首领」看星标，场内右击邀战（六边形）',
            -1.25,
            (*NODE_ORDER[0:7], 'boss_nine_tailed_fox'),
        ),
        (
            3.45,
            '&7野外与古迹首领 · 自然地貌或古迹遭遇（菱形）',
            2.2,
            NODE_ORDER[7:13],
        ),
        (
            8.6,
            '&7八州古迹与大陆奇观地貌（圆角方形）',
            7.35,
            NODE_ORDER[13:20],
        ),
        (
            12.05,
            '&7原生遗迹、江湖榜远征与矿洞地标（圆角方形）',
            10.8,
            NODE_ORDER[20:28],
        ),
    )

    images, quests = [], []
    text: dict[str, object] = {
        f'chapter.{CHAPTER_ID}.title': '首领与探索图鉴',
        f'chapter.{CHAPTER_ID}.chapter_subtitle': [
            '上半区为世界首领与古迹强敌（六边形地图邀战，菱形野外遭遇），下半区为八州古迹、奇观地貌与秘境遗迹（圆角方形）。'
        ],
    }

    def add_image(x: float, y: float, title: str, height: float, *, click_action: str | None = None):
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

    add_image(0.0, -2.4, '&e一、首领图鉴', 0.5)
    add_image(0.0, 6.2, '&e二、大探索结构图鉴', 0.5)

    task_offsets = {}
    task_count = 0
    for key in NODE_ORDER:
        task_offsets[key] = task_count
        task_count += len(entries[key]['tasks'])
    for y, heading, heading_y, keys in rows:
        add_image(0.0, heading_y, heading, 0.36)
        xs = row_xs(len(keys))
        for x, key in zip(xs, keys, strict=True):
            entry = entries[key]
            quest_id = qids[key]
            tasks = []
            for task_seq, spec in enumerate(entry['tasks'], task_offsets[key] + 1):
                tid = f'{PREFIX}02{task_seq:08X}'
                kind = spec['type']
                if kind == 'item':
                    tasks.append(dict(
                        id=tid,
                        item=dict(count=1, id=spec['item']),
                        type='item',
                    ))
                elif kind == 'kill':
                    tasks.append(dict(
                        entity=spec['entity'],
                        id=tid,
                        type='kill',
                        value=spec.get('value', 1),
                    ))
                elif kind == 'biome':
                    tasks.append(dict(
                        biome=spec['biome'],
                        id=tid,
                        type='biome',
                    ))
                elif kind == 'structure':
                    tasks.append(dict(
                        id=tid,
                        structure=spec['structure'],
                        type='structure',
                    ))
                elif kind == 'checkmark':
                    tasks.append(dict(
                        id=tid,
                        type='checkmark',
                    ))
                else:
                    raise ValueError(f'未知任务项类型：{kind}')
                if spec.get('title'):
                    text[f'task.{tid}.title'] = spec['title']

            quests.append(dict(
                disable_toast=True,
                icon=dict(id=entry['icon']),
                id=quest_id,
                optional=True,
                shape=entry['shape'],
                tasks=tasks,
                x=x,
                y=y,
            ))

            add_image(x, y + 0.7, entry['title'], 0.375, click_action='open_quest:' + quest_id)
            add_image(x, y + 1.12, f'&7{entry["canvas_sub"]}', 0.30)

            text[f'quest.{quest_id}.title'] = entry['title']
            text[f'quest.{quest_id}.quest_subtitle'] = entry['subtitle']
            text[f'quest.{quest_id}.quest_desc'] = entry['desc']

    chapter = dict(
        autofocus_id=qids['boss_zhaopo_peacock'],
        default_hide_dependency_lines=False,
        default_quest_shape='rsquare',
        filename=CHAPTER.stem,
        group='5958100000000003',
        icon=dict(id='yuanxian:ruin_compass'),
        id=CHAPTER_ID,
        images=images,
        order_index=ORDER_INDEX,
        quest_links=[],
        quests=quests,
    )
    return {
        CHAPTER: snbt(chapter) + '\n',
        LANG: merge_chinese(LANG.read_text(encoding='utf-8'), text, prefix=PREFIX, label='首领与探索图鉴'),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true', help='只检查成品与当前首领及探索数据是否一致')
    args = parser.parse_args()
    stale = []
    for path, data in generate().items():
        if path.is_file() and path.read_bytes() == data.encode():
            continue
        stale.append(path.relative_to(ROOT))
        if not args.check:
            path.write_text(data, encoding='utf-8')
    if args.check and stale:
        parser.error('需要重新生成首领与探索图鉴：' + '、'.join(map(str, stale)))
    print(f'首领与探索图鉴已更新 {len(stale)} 个文件。' if stale else '首领与探索图鉴与数据一致。')


if __name__ == '__main__':
    main()
