"""从功法目录生成 FTB 任务书的「功法图鉴」和本章中文条目。"""
from __future__ import annotations

import argparse
from collections import defaultdict
import json
from pathlib import Path
import re

from tools.drop_workbench import techniques

ROOT = Path(__file__).resolve().parents[2]
QUESTS = ROOT / 'modpack/config/ftbquests/quests'
CHAPTER = QUESTS / 'chapters/technique_atlas.snbt'
LANG = QUESTS / 'lang/zh_cn.snbt'
PREFIX = '595804'
CHAPTER_ID = PREFIX + '0000000000'
GRADES = (1, 2)
COLUMNS = 8
COL_STEP = 2.2
ROW_STEP = 1.65


def snbt(value, indent=''):
    """沿用任务书的换行分隔、双精度坐标和带引号的组件名。"""
    tab = indent + '\t'
    if isinstance(value, dict):
        lines = [f'{tab}{snbt(k) if ":" in k else k}: {snbt(v, tab)}' for k, v in value.items()]
        return '{\n' + '\n'.join(lines) + '\n' + indent + '}'
    if isinstance(value, list):
        if not value:
            return '[ ]'
        return '[\n' + '\n'.join(tab + snbt(v, tab) for v in value) + '\n' + indent + ']'
    if isinstance(value, float):
        return f'{value:g}d'
    return json.dumps(value, ensure_ascii=False, separators=(',', ':'))


def merge_chinese(original, entries):
    # 前三章由作者直接编辑。只替换本章的字符串和字符串列表，保留其他条目的原文及顺序。
    key = rf'(?:chapter|quest|image)\.{PREFIX}[0-9A-F]{{10}}\.\w+'
    string = r'"(?:[^"\\]|\\.)*"'
    block = rf'^[ \t]*{key}:[ \t]*(?:{string}|\[(?:{string}|[\s,])*\])[ \t]*\n'
    rest = re.sub(block, '', original, flags=re.MULTILINE)
    if re.search(key, rest) or not rest.endswith('}\n'):
        raise ValueError(f'{LANG} 的格式有变化，无法单独替换功法图鉴。')
    return rest[:-2] + snbt(entries)[2:] + '\n'


def subtitle(row, grade):
    if heart := row.get('heart'):
        kind = f"心法 · {heart['slot']} · {heart['direction']}"
    elif row['group'] == 'active':
        kind = row['school'] + '类武技'
    elif row['group'] == 'elemental':
        kind = row['school']
    elif row['group'] == 'legacy':
        kind = '遗迹绝技'
    else:
        kind = '身法 · ' + row['effect']['name']
    return f"{row['realm']} · {grade} · {kind}"


def description(row, previous_id):
    effect = row['effect']
    lines = []
    if note := effect.get('note'):
        lines.append(note)
    for field in ('base', 'extra', 'stats', 'phases'):
        for label, value in effect.get(field, []):
            if label == '游戏内换取秘籍':
                label = '天衡殿秘籍基价'
            value = re.sub(r'（[0-9.]+ tick）', '', value).replace('格/tick', '格/刻')
            lines.append(f'{label}：{value}')
    if combo := row.get('combo'):
        lines.extend([f"普攻连招：{combo['description']}",
                      f"普攻射程：{combo['range']}。各段伤害倍率：{'、'.join(combo['steps'])}。"])
    lines.extend(f"{trait['label']}：{trait['description']}" for trait in row['traits'])
    lines.extend(['', f"&e研读要求&r：已觉醒灵根，至少达到{row['realm']}。"])
    for label, value in row['learning']:
        if label == '前置功法' and previous_id:
            # 正文链接可以直接翻到前一门，不给图鉴节点添加任务依赖。
            link = dict(text=value.removesuffix('已学'), color='green', underlined=True,
                        clickEvent=dict(action='change_page', value=previous_id))
            lines.append(json.dumps(['', '前置功法：', link], ensure_ascii=False, separators=(',', ':')))
        else:
            lines.append(f'{label}：{value}')
    return lines


def layout(catalogue, rows, definitions):
    groups = defaultdict(list)
    for row in rows:
        groups[row['realm_id'], row['grade'], row['category'] == 'core'].append(row)
    group_order = ('active', 'elemental', 'movement', 'legacy', 'core')
    routes = {group['id']: list(group['routes']) for group in catalogue['categories']}
    slots = list(techniques.HEART_SLOTS.values())

    def order(row):
        route = routes[row['group']]
        slot = slots.index(row['heart']['slot']) if 'heart' in row else 0
        definition = definitions[row['id']]
        return (group_order.index(row['group']), slot, route.index(row['route']) if route else 0,
                'guard' in definition['effects'], 'lineage' in definition, row['id'])

    # 炼气的两种品阶并排，下面左侧放筑基，右侧放金丹至化神。后面三境的八条路线逐列对齐。
    next_y = [0.0, 0.0]
    for realm_id, realm in catalogue['realms']:
        for grade in GRADES:
            if realm_id == 'yuanxian:qi_refining':
                side = grade - 1
            elif realm_id == 'yuanxian:foundation_establishment':
                side = 0
            else:
                side = 1
            for core in (False, True):
                members = groups.get((realm_id, grade, core))
                if not members:
                    continue
                center = (COLUMNS * COL_STEP + 1) * (side - 0.5)
                y = next_y[side]
                title = f"{realm} · {catalogue['grades'][grade]}"
                if core:
                    title += ' · 心法'
                elif (realm_id, grade, True) in groups:
                    types = {row['group'] for row in members}
                    title += ' · ' + '、'.join(g['name'] for g in catalogue['categories'] if g['id'] in types)
                yield center, y - 0.95, title, None
                for index, row in enumerate(sorted(members, key=order)):
                    line, column = divmod(index, COLUMNS)
                    x = center + (column - (COLUMNS - 1) / 2) * COL_STEP
                    yield x, y + line * ROW_STEP, row['name'], row
                next_y[side] = y + line * ROW_STEP + 2.6
        if realm_id == 'yuanxian:qi_refining':
            next_y = [max(next_y)] * 2


def generate():
    catalogue = techniques.build(ROOT)
    definitions = techniques.registry(ROOT / 'src/main/resources/data/yuanxian', 'technique')
    rows = [row for row in catalogue['techniques'] if row['grade'] in GRADES]
    ids = {key: f'{PREFIX}01{index:08X}' for index, key in enumerate(sorted(row['id'] for row in rows), 1)}
    expected = {key for key, definition in definitions.items() if definition['grade'] in GRADES}
    if expected != ids.keys() or len(ids) != len(rows):
        raise ValueError(f'图鉴与功法注册目录不符：{expected ^ ids.keys()}')
    images, quests = [], []
    text = {
        f'chapter.{CHAPTER_ID}.title': '功法图鉴',
        f'chapter.{CHAPTER_ID}.chapter_subtitle': ['圆形为黄阶，菱形为玄阶。悬停查看演示，点击查看功法详情。'],
    }
    for x, y, name, row in layout(catalogue, rows, definitions):
        image_id = f'{PREFIX}03{len(images) + 1:08X}'
        image = dict(height=0.375 if row else 0.5, id=image_id, image='#01000000', rotation=0.0,
                     text_h_align='middle', text_on_image=True, text_shadow=True, text_v_align='middle',
                     width=0.2 + len(name) * (0.375 if row else 0.5), x=x, y=y + 0.69 if row else y)
        images.append(image)
        text[f'image.{image_id}.title'] = name if row else '&e' + name
        if row is None:
            continue
        technique = row['id']
        quest_id = ids[technique]
        image['click_action'] = 'open_quest:' + quest_id
        grade = row['grade']
        item = f"yuanxian:manual_{row['category']}_{techniques.CORE_GRADES[grade]}"
        icon = dict(id=item, components={'yuanxian:technique': technique})
        quests.append(dict(disable_toast=True, icon=icon, id=quest_id, optional=True,
                           shape='circle' if grade == 1 else 'diamond', tasks=[], x=x, y=y))
        previous = definitions[technique].get('lineage', {}).get('previous')
        text[f'quest.{quest_id}.title'] = name
        text[f'quest.{quest_id}.quest_subtitle'] = subtitle(row, catalogue['grades'][grade])
        text[f'quest.{quest_id}.quest_desc'] = description(row, ids.get(previous))
    if len(quests) != len(rows):
        raise ValueError('有功法未排入对应境界。')
    # 打开章节时聚焦左上区域第二排的中间，让入门功法和组名同时可见。
    # 章名和节点共用 FTB 的悬停入口。章名用经架，避免悬停章名时误播某一门功法。
    chapter = dict(autofocus_id=quests[COLUMNS + COLUMNS // 2]['id'], default_quest_shape='circle',
                   filename=CHAPTER.stem, group='', icon={'id': 'yuanxian:scripture_shelf'}, id=CHAPTER_ID,
                   images=images, order_index=3, quest_links=[], quests=quests)
    return {CHAPTER: snbt(chapter) + '\n', LANG: merge_chinese(LANG.read_text(), text)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true', help='只检查成品与当前功法目录是否一致')
    args = parser.parse_args()
    stale = []
    for path, data in generate().items():
        if path.is_file() and path.read_bytes() == data.encode():
            continue
        stale.append(path.relative_to(ROOT))
        if not args.check:
            path.write_text(data, encoding='utf-8')
    if args.check and stale:
        parser.error('需要重新生成功法图鉴：' + '、'.join(map(str, stale)))
    print(f'功法图鉴已更新 {len(stale)} 个文件。' if stale else '功法图鉴与目录一致。')


if __name__ == '__main__':
    main()
