"""从 journey.txt 的任务表生成任务书主线五章，以及章节分组。

一章是一个境界能去的几个州：上面跑图和打架，中间修行，下面开工坊。境界只当关口，
地方出材料，材料进机器，机器造出去下一处要用的东西。
"""
from __future__ import annotations

import argparse
import json
import re

from tools.drop_workbench.quest_techniques import LANG, QUESTS, ROOT, merge_chinese, snbt

SOURCE = ROOT / 'tools/drop_workbench/journey.txt'
GROUPS = QUESTS / 'chapter_groups.snbt'
RES = ROOT / 'src/main/resources'
STEP_X, STEP_Y = 2.6, 2.3
# 形状表示这一步要干什么，五章统一。
SHAPES = {'修行': 'circle', '跑图': 'diamond', '打架': 'hexagon', '机器': 'gear', '材料': 'rsquare'}
SIZES = {'小': 1.0, '大': 1.5, '终': 2.0}
KEYS = {'面板': 'open_cultivation_profile', '打坐': 'start_normal_meditation', '灵石修炼': 'start_spirit_meditation',
        '收功': 'stop_meditation', '冲关': 'start_advancement', '战斗': 'toggle_combat_mode'}
GROUP_NAMES = {'5958100000000001': '主线', '5958100000000002': '功法与工坊', '5958100000000003': '图鉴', '5958100000000004': '杂项'}
MAIN_GROUP = '5958100000000001'
CHAPTER_BYTES = {'donghuang': '01', 'lingyue': '08', 'donghai': '09', 'nanjiang': '0A', 'zhongzhou': '0B'}


def full(ident):
    return ident if ':' in ident else ident.replace('mc.', 'minecraft:', 1) if ident.startswith('mc.') else 'yuanxian:' + ident


def quest_id(ref, chapter=None):
    """本章写两位编号，别的章写「章-编号」。"""
    byte, _, number = ref.rpartition('-')
    byte = byte.rjust(2, '0') if byte else chapter
    return f'5958{byte}01{int(number, 16):08X}'


def parse():
    chapters, quest, last = [], None, None
    for number, raw in enumerate(SOURCE.read_text(encoding='utf-8').splitlines(), 1):
        line = raw.strip()
        if not line or line.startswith('//'):
            continue
        if line.startswith('# '):
            key, file, title, icon = line[2:].split(' | ')
            chapters.append(dict(key=key, file=file, title=title, icon=icon, byte=CHAPTER_BYTES[key], quests=[], captions=[]))
        elif line.startswith('> '):
            chapters[-1]['subtitle'] = line[2:]
        elif line.startswith('@ '):
            x, y, text = line[2:].split(' ', 2)
            chapters[-1]['captions'].append((float(x), float(y), text))
        elif line.startswith('## '):
            ident, title, kind, at, icon, subtitle = line[3:].split(' | ')
            words = kind.split()
            quest = dict(id=ident, title=title, kind=words[0], size=next((SIZES[w] for w in words if w in SIZES), 1.0),
                         optional='选做' in words, at=[float(v) for v in at.split()], icon=icon, subtitle=subtitle,
                         deps=[], any=False, tasks=[], rewards=[], lines=[], guide=None, label=title)
            chapters[-1]['quests'].append(quest)
        elif match := re.match(r'(前置|前置任一|任务|奖励|指南|图名)：(.+)', line):
            field, value = match[1], match[2]
            if field == '指南':
                quest['guide'] = value
            elif field == '图名':
                quest['label'] = value
            else:
                quest['any'] |= field == '前置任一'
                quest[{'前置': 'deps', '前置任一': 'deps', '任务': 'tasks', '奖励': 'rewards'}[field]] += re.split(r'[，,]\s*', value)
        else:
            quest['lines'].append(line)
    return chapters


def stack(text):
    """物品写法：名字*数量，后面可接 #功法 或 !药水。"""
    match = re.fullmatch(r'([\w.:/]+)(?:\*(\d+))?(?:#(\w+))?(?:!(\w+))?', text)
    if not match:
        raise ValueError('物品写法不对：' + text)
    item = dict(count=1, id=full(match[1]))
    if match[3]:
        item['components'] = {'yuanxian:technique': 'yuanxian:' + match[3]}
    if match[4]:
        item['components'] = {'minecraft:potion_contents': dict(potion='minecraft:' + match[4])}
    return item, int(match[2] or 1)


class Checker:
    """任务里提到的东西都要真有，写错名字在这里就停。"""

    def __init__(self):
        self.names = json.loads((RES / 'assets/yuanxian/lang/zh_cn.json').read_text(encoding='utf-8'))
        self.guide = {}

    def named(self, kinds, ident):
        ns, path = ident.split(':')
        if ns == 'yuanxian' and not any(f'{kind}.yuanxian.{path}' in self.names for kind in kinds):
            raise ValueError('模组里没有：' + ident)

    def data(self, folder, ident, suffix='.json'):
        ns, path = ident.split(':')
        if ns == 'yuanxian' and not (RES / f'data/yuanxian/{folder}/{path}{suffix}').is_file():
            raise ValueError(f'{folder} 里没有：{ident}')

    def page(self, name):
        if name not in self.guide:
            front = (ROOT / f'guidebook/getting_started/{name}.md').read_text(encoding='utf-8')
            self.guide[name] = re.search(r'^\s+title: (.+)$', front, re.M)[1]
        return self.guide[name]


def task(text, ident, check):
    """任务写法：类型 目标 =标题。标题只在默认名字看不懂时写。"""
    body, _, title = text.partition('=')
    kind, _, target = body.strip().partition(' ')
    kind, optional = kind.rstrip('?'), kind.endswith('?')
    entry = dict(id=ident)
    if kind == '进度':
        check.data('advancement/journey', full(target))
        entry.update(advancement='yuanxian:journey/' + target, criterion='', disable_toast=True, type='advancement')
    elif kind == '物品':
        item, count = stack(target)
        check.named(('item', 'block'), item['id'])
        if count > 1:
            entry['count'] = count
        entry['item'] = item
        if 'components' in item:
            entry['match_components'] = 'fuzzy'
        entry['type'] = 'item'
    elif kind == '击败':
        check.named(('entity',), full(target))
        entry.update(entity=full(target), type='kill', value=1)
    elif kind == '群系':
        check.data('worldgen/biome', full(target))
        entry.update(biome=full(target), type='biome')
    elif kind == '结构':
        check.data('worldgen/structure', full(target))
        if not title:
            raise ValueError('结构要写标题：' + text)
        entry.update(structure=full(target), type='structure')
    elif kind == '维度':
        entry.update(dimension=full(target), type='dimension')
    else:
        raise ValueError('不认识的任务：' + text)
    if optional:
        entry['optional_task'] = True
    return entry, title.strip()


def rich(line, chapter):
    """{打坐} 换成玩家自己的键位，[[字|编号]] 点了打开那个任务。有这两样的行写成 JSON 文本，颜色也跟着换写法。"""
    if not re.search(r'\{|\[\[', line):
        return line
    parts, color = [''], None
    for piece in re.split(r'(\{[^}]+\}|\[\[[^\]]+\]\]|&[er])', line):
        if not piece:
            continue
        if piece in ('&e', '&r'):
            color = 'yellow' if piece == '&e' else None
        elif piece[0] == '{':
            parts.append(dict(keybind='key.yuanxian.' + KEYS[piece[1:-1]], color='gold'))
        elif piece.startswith('[['):
            text, target = piece[2:-2].split('|')
            parts.append(dict(text=text, color='green', underlined=True,
                              clickEvent=dict(action='change_page', value=quest_id(target, chapter))))
        else:
            parts.append(dict(text=piece, color=color) if color else piece)
    return json.dumps(parts, ensure_ascii=False, separators=(',', ':'))


def guide_line(page, check):
    return json.dumps({'ftb:custom': 'image', 'image_id': 'item:yuanxian:cultivation_handbook', 'width': 20, 'height': 20,
                       'align': 'left', 'click_action': f'run_command:guidemec yuanxian:cultivation open yuanxian:getting_started/{page}.md',
                       'tooltip': f'打开「{check.page(page)}」'}, ensure_ascii=False, separators=(',', ':'))


def point(at):
    return round(at[0] * STEP_X, 4), round(at[1] * STEP_Y, 4)


def build_chapter(chapter, order, check):
    byte = chapter['byte']
    prefix = '5958' + byte
    ident = prefix + '0000000000'
    texts = {f'chapter.{ident}.title': chapter['title'], f'chapter.{ident}.chapter_subtitle': [chapter['subtitle']]}
    images, quests, places = [], [], {q['id']: point(q['at']) for q in chapter['quests']}
    if len(places) != len(chapter['quests']) or len(set(places.values())) != len(places):
        raise ValueError(f'{chapter["title"]} 有重复的编号或位置')

    def image(x, y, text, height, action=None, number=None):
        entry_id = f'{prefix}03{number or 0x80 + len(images):08X}'
        width = sum(1 if ord(c) > 255 else .55 for c in re.sub('&.', '', text)) * height + .2
        entry = dict(height=height, id=entry_id, image='#01000000', rotation=0.0, text_h_align='middle', text_on_image=True,
                     text_shadow=True, text_v_align='middle', width=round(width, 4), x=round(x, 4), y=round(y, 4))
        images.append(dict(click_action=action, **entry) if action else entry)
        texts[f'image.{entry_id}.title'] = text

    for quest in chapter['quests']:
        number = int(quest['id'], 16)
        qid = f'{prefix}01{number:08X}'
        x, y = places[quest['id']]
        size = quest['size']
        tasks = []
        for i, text in enumerate(quest['tasks']):
            tid = f'{prefix}02{number + i * 0x100:08X}'
            entry, title = task(text, tid, check)
            tasks.append(entry)
            if title:
                texts[f'task.{tid}.title'] = title
        rewards = []
        for i, text in enumerate(quest['rewards']):
            item, count = stack(text)
            check.named(('item', 'block'), item['id'])
            reward = dict(count=count) if count > 1 else {}
            rewards.append(reward | dict(id=f'{prefix}04{number + i * 0x100:08X}', item=item, type='item'))
        icon, _ = stack(quest['icon'])
        check.named(('item', 'block'), icon['id'])
        # 高低差明显的前置用弯线，从左边横着出来，再横着接进去，不会压过名字。
        curves, near = {}, .42857 * size
        for dep in quest['deps']:
            if dep in places:
                a, b = places[dep], (x, y)
                if abs(a[1] - b[1]) > .5 and b[0] > a[0]:
                    middle = (a[0] + b[0]) / 2
                    curves[quest_id(dep, byte)] = [round(v + near, 4) for v in (middle, a[1], middle, b[1])]
        entry = dict(dep_control_pts=curves) if curves else {}
        if quest['deps']:
            entry['dependencies'] = [quest_id(dep, byte) for dep in quest['deps']]
        if quest['any']:
            entry['dependency_requirement'] = 'one_completed'
        entry |= dict(disable_toast=all(t['type'] == 'advancement' for t in tasks), icon=icon, id=qid)
        if quest['optional']:
            entry['optional'] = True
        if rewards:
            entry['rewards'] = rewards
        entry['shape'] = SHAPES[quest['kind']]
        if size != 1:
            entry['size'] = size
        quests.append(entry | dict(tasks=tasks, x=float(x), y=float(y)))
        label = ('&e' if size >= 1.5 else '&7' if quest['optional'] else '') + quest['label']
        image(x, y + .32 + .37 * size, label, .375, 'open_quest:' + qid, number)
        body = [rich(line, byte) for line in quest['lines']]
        if not 1 <= len(body) <= 5:
            raise ValueError(f'{quest["title"]} 的正文有 {len(body)} 行')
        if quest['guide']:
            body += ['', guide_line(quest['guide'], check)]
        texts[f'quest.{qid}.title'] = quest['title']
        texts[f'quest.{qid}.quest_subtitle'] = ('选做 · ' if quest['optional'] else '') + quest['subtitle']
        texts[f'quest.{qid}.quest_desc'] = body
    for x, y, text in chapter['captions']:
        image(*point((x, y)), '&7' + text, .36)
    data = dict(autofocus_id=quests[0]['id'], default_hide_dependency_lines=False, default_quest_shape='circle',
                filename=chapter['file'], group=MAIN_GROUP, icon=dict(id=full(chapter['icon'])), id=ident, images=images,
                order_index=order, quest_links=[], quests=quests)
    return data, texts


def generate():
    check, chapters, outputs = Checker(), parse(), {}
    lang = LANG.read_text(encoding='utf-8')
    known = set(re.findall(r'quest\.([0-9A-F]{16})\.title', lang))
    for order, chapter in enumerate(chapters):
        data, texts = build_chapter(chapter, order, check)
        known = {q for q in known if not q.startswith('5958' + chapter['byte'])} | {q['id'] for q in data['quests']}
        outputs[QUESTS / f'chapters/{chapter["file"]}.snbt'] = snbt(data) + '\n'
        lang = merge_chinese(lang, texts, prefix='5958' + chapter['byte'], label=chapter['title'])
    used = re.findall(r'"(5958..01[0-9A-F]{8})"', ''.join(outputs.values())) + re.findall(r'\\"value\\":\\"(\w{16})', lang)
    if lost := set(used) - known:
        raise ValueError('指向不存在的任务：' + '、'.join(sorted(lost)))
    groups = {f'chapter_group.{ident}.title': name for ident, name in GROUP_NAMES.items()}
    lang = re.sub(r'^\tchapter_group\.\w+\.title: .+\n', '', lang, flags=re.M)
    outputs[LANG] = lang.replace('{\n', '{\n' + snbt(groups)[2:-1], 1)
    outputs[GROUPS] = snbt(dict(chapter_groups=[dict(id=ident) for ident in GROUP_NAMES])) + '\n'
    return outputs


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true', help='只检查成品是否与任务表一致')
    args = parser.parse_args()
    outputs = generate()
    if args.check:
        stale = [path.name for path, text in outputs.items() if not path.is_file() or path.read_text(encoding='utf-8') != text]
        if stale:
            raise SystemExit('任务书主线没有同步：' + '、'.join(stale))
    else:
        for path, text in outputs.items():
            path.write_text(text, encoding='utf-8')
    chapters = parse()
    print('主线 ' + '，'.join(f'{c["title"]} {len(c["quests"])} 个' for c in chapters) + f'，一共 {sum(len(c["quests"]) for c in chapters)} 个任务')


if __name__ == '__main__':
    main()
