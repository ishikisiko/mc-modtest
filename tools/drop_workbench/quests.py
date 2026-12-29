"""把 FTB 任务书和 GuideME 指南排成工作台的任务书页面。内容直接取自源码，图标和立体图离线绘制。"""
from __future__ import annotations

import argparse
import hashlib
import html
import json
from multiprocessing import get_context
from pathlib import Path
import posixpath
import re
import shutil
import subprocess
import sys
from tempfile import TemporaryDirectory
from urllib.parse import unquote

from markdown_it import MarkdownIt
from PIL import Image, ImageDraw, ImageFont

from tools.drop_workbench.item_render import Renderer, Resources, split
from tools.drop_workbench.quest_figures import render_scene, scene_source

ROOT = Path(__file__).resolve().parents[2]
CACHE = Path.home() / '.gradle/caches/neoformruntime'
QUESTS = 'modpack/config/ftbquests/quests'
ICON = 64
COLUMNS = 16
# 指南和任务里的按键跟随玩家键位，网页显示默认键。
KEYS = {'key.advancements': 'L', 'open_cultivation_profile': 'H', 'start_normal_meditation': ';',
        'start_spirit_meditation': "'", 'stop_meditation': '.', 'start_advancement': ',',
        'toggle_combat_mode': 'R', 'art_primary': 'Z', 'art_secondary': 'C', 'quick_wheel': 'B',
        'dodge': '左 Alt', 'guard': 'F', 'target_lock': 'G', 'beast_tide': 'F7', 'story_journal': 'O'}
COLORS = {'7': 'soft', 'e': 'warm'}
# FTB 的连线控制点按任务图标的左上角算，网页按中心画。单位是任务图的一格。
HALF_ICON = 1.5 / 2 / 1.75
TOKEN = re.compile(r'"(?:[^"\\]|\\.)*"|[{}\[\]:,]|[^\s{}\[\]:,"]+')


def snbt(text):
    """FTB 任务书使用的 SNBT。键值可用换行分隔，数字可带类型后缀。"""
    tokens = iter(TOKEN.findall(text))

    def scalar(token):
        if token[0] == '"':
            return json.loads(token)
        if token in ('true', 'false'):
            return token == 'true'
        try:
            return float(token.rstrip('dfbsL'))
        except ValueError:
            return token

    def value(token):
        if token == '{':
            result = {}
            while (key := next(tokens)) != '}':
                if key == ',':
                    continue
                if next(tokens) != ':':
                    raise ValueError('任务书缺少冒号：' + key)
                result[key.strip('"')] = value(next(tokens))
            return result
        if token == '[':
            result = []
            while (item := next(tokens)) != ']':
                if item != ',':
                    result.append(value(item))
            return result
        return scalar(token)
    return value(next(tokens))


def vanilla_names(cache):
    entry = json.loads((cache / 'assets/indexes/17.json').read_text())['objects']['minecraft/lang/zh_cn.json']['hash']
    return json.loads((cache / 'assets/objects' / entry[:2] / entry).read_text())


def anchor(title):
    """与 GuideME 的标题锚点一致：去掉标点，空格换成连字符。"""
    return re.sub(r'[^\w-]', '', re.sub(r'\s+', '-', re.sub(r'<[^>]+>', '', title).strip().lower()))


def short(quest):
    """网页地址里的任务编号。第一章沿用两位，后面的章节带上章号。"""
    chapter = int(quest[4:6], 16)
    return quest[-2:] if chapter == 1 else f'{chapter}-{quest[-2:]}'


class Pages:
    def __init__(self, root, resources, names):
        self.root = root
        self.resources = resources
        self.names = names
        self.icons = []
        self.scenes = {}
        self.images = set()
        self.links = []
        self.markdown = MarkdownIt('commonmark').enable('table')

    # 文字与图标

    def name(self, item):
        ns, path = split(item)
        for kind in ('item', 'block'):
            if f'{kind}.{ns}.{path}' in self.names:
                return self.names[f'{kind}.{ns}.{path}']
        raise KeyError('物品没有中文名：' + item)

    def icon(self, item, size=32, label=True, name=None):
        item = ':'.join(split(item))
        if item not in self.icons:
            self.icons.append(item)
        row, column = divmod(self.icons.index(item), COLUMNS)
        name = html.escape(name or self.name(item))
        text = f'role="img" aria-label="{name}" title="{name}"' if label else 'aria-hidden="true"'
        return f'<i class="ic" style="--s:{size}px;--c:{column};--r:{row}" {text}></i>'

    def key(self, name):
        default = KEYS.get(name) or KEYS[name.split('.')[-1]]
        return f'<kbd title="{html.escape(self.names.get(name, name))}，默认键位">{html.escape(default)}</kbd>'

    # 任务书

    def book(self):
        folder = self.root / QUESTS
        texts = snbt((folder / 'lang/zh_cn.snbt').read_text())
        groups = [group['id'] for group in snbt((folder / 'chapter_groups.snbt').read_text())['chapter_groups']]
        chapters = []
        for file in sorted((folder / 'chapters').glob('*.snbt')):
            data = snbt(file.read_text())
            chapters.append((groups.index(data['group']), data['order_index'], file.name, data))
        chapters = [chapter for *_, chapter in sorted(chapters, key=lambda entry: entry[:3])]
        self.quests = {quest['id'] for chapter in chapters for quest in chapter['quests']}
        return dict(title=texts['file.0000000000000001.title'],
                    groups=[texts[f'chapter_group.{group}.title'] for group in groups],
                    chapters=[self.chapter(chapter, texts) | dict(group=groups.index(chapter['group'])) for chapter in chapters])

    def chapter(self, chapter, texts):
        """图上写字用的是 FTB 的章节图片：点了能打开任务的是节点名，其余是说明。"""
        key = 'chapter.' + chapter['id']
        labels, captions = {}, []
        for image in chapter.get('images', []):
            text = texts[f'image.{image["id"]}.title']
            # FTB Library 把全透明颜色当成贴图路径去读，客户端报错后整本任务书都打不开。
            if re.fullmatch(r'transparent|#00[0-9a-f]{6}', image['image'], re.I):
                raise ValueError(f'「{text}」的底图不能全透明，改用 #01000000')
            action, _, quest = image.get('click_action', '').partition(':')
            if action == 'open_quest':
                if quest not in self.quests:
                    raise ValueError(f'「{text}」点了找不到任务：{quest}')
                labels[quest] = self.colored(text)
            else:
                captions.append(dict(x=image['x'], y=image['y'], text=self.colored(text)))
        return dict(name=texts[key + '.title'], subtitle=texts[key + '.chapter_subtitle'][0], tree=bool(labels),
                    readOnly=all('yuanxian_tip' in q.get('tags', []) for q in chapter['quests']),
                    captions=captions, quests=[self.quest(q, texts, labels) for q in chapter['quests']])

    def quest(self, quest, texts, labels):
        key = 'quest.' + quest['id']
        half = HALF_ICON * quest.get('size', 1)
        curves = {short(dep): [v - half for v in points] for dep, points in quest.get('dep_control_pts', {}).items()}
        return dict(
            id=short(quest['id']), x=quest['x'], y=quest['y'], shape=quest.get('shape', 'circle'),
            size=quest.get('size', 1), opt=bool(quest.get('optional')),
            deps=[short(dep) for dep in quest.get('dependencies', [])], curves=curves,
            any=quest.get('dependency_requirement') == 'one_completed',
            title=texts[key + '.title'], sub=texts[key + '.quest_subtitle'], label=labels.get(quest['id'], texts[key + '.title']),
            body=''.join(self.quest_line(line) for line in texts[key + '.quest_desc'] if line),
            icon=self.icon(quest['icon']['id'], label=False), big=self.icon(quest['icon']['id'], 56, False),
            goals=[self.goal(task, texts, quest['icon']['id']) for task in quest['tasks']],
            gifts=[self.gift(reward) for reward in quest.get('rewards', [])])

    def gift(self, reward):
        """任务奖励，只有物品一种。药水按药效写名字。"""
        if reward['type'] != 'item':
            raise ValueError('网页还不认识这种奖励：' + reward['type'])
        item, count = reward['item'], int(reward.get('count', 1))
        name = self.name(item['id'])
        if potion := item.get('components', {}).get('minecraft:potion_contents'):
            name = self.names['item.minecraft.potion.effect.' + potion['potion'].split(':')[1].removeprefix('long_')]
        return self.icon(item['id'], 24, False) + html.escape(name) + (f' ×{count}' if count > 1 else '')

    def goal(self, task, texts, icon):
        """任务项。隐藏进度没有名字，用任务书里写的标题。"""
        title = texts.get(f'task.{task["id"]}.title')
        if task['type'] == 'checkmark':
            return dict(icon=self.icon(icon, label=False), title=title, desc='看完在任务书里自己点一下')
        if task['type'] == 'item':
            item_id = task['item']['id'] if isinstance(task['item'], dict) else task['item']
            count = int(task.get('count', 1))
            item_name = self.name(item_id)
            label = title or (f'{item_name} ×{count}' if count > 1 else item_name)
            desc = '可选，拿到背包后自动点亮' if task.get('optional_task') else '做出或拿到背包后自动点亮'
            return dict(icon=self.icon(item_id, label=False), title=label, desc=desc)
        if task['type'] == 'kill':
            ns, path = split(task['entity'])
            entity_name = self.names.get(f'entity.{ns}.{path}', task['entity'])
            count = int(task.get('value', 1))
            label = title or (f'击败{entity_name} ×{count}' if count > 1 else f'击败{entity_name}')
            return dict(icon=self.icon(icon, label=False), title=label, desc='击杀目标后自动点亮')
        if task['type'] == 'biome':
            ns, path = split(task['biome'])
            biome_name = self.names.get(f'biome.{ns}.{path}', task['biome'])
            label = title or f'踏入{biome_name}'
            return dict(icon=self.icon(icon, label=False), title=label, desc='踏入对应区域后自动点亮')
        if task['type'] == 'structure':
            label = title or task['structure']
            return dict(icon=self.icon(icon, label=False), title=label, desc='进入对应结构后自动点亮')
        if task['type'] == 'dimension':
            return dict(icon=self.icon(icon, label=False), title=title or task['dimension'], desc='进入这处空间后自动点亮')
        if task['type'] != 'advancement':
            raise ValueError('网页还不认识这种任务项：' + task['type'])
        path = task['advancement'].split(':')[-1]
        data = json.loads((self.root / f'src/main/resources/data/yuanxian/advancement/{path}.json').read_text())
        if task['criterion'] and task['criterion'] not in data['criteria']:
            raise ValueError(f'进度 {path} 里没有条件 {task["criterion"]}')
        if 'display' not in data:
            if not title:
                raise ValueError('指向隐藏进度的任务项要写标题：' + task['id'])
            return dict(icon=self.icon(icon, label=False), title=title, desc='达成后自动点亮')
        display = data['display']
        return dict(icon=self.icon(display['icon']['id'], label=False), title=self.names[display['title']['translate']],
                    desc=('可选，' if task.get('optional_task') else '') + self.names[display['description']['translate']])

    def quest_line(self, line):
        if line.startswith('{') and 'image_id' in line:
            image = json.loads(line)
            if click := image.get('click_action'):
                page = click.split('yuanxian:')[-1]
                self.links.append(('任务书', page, ''))
                return (f'<a class="bookbtn" href="#g/{page}">{self.icon(image["image_id"].split("item:")[1], 40, False)}'
                        f'<span>{html.escape(image["tooltip"])}</span></a>')
            key = Path(image['image_id']).stem
            if key not in self.scenes:
                self.scenes[key] = scene_source(self.root, key)
            caption = image.get('tooltip', '')
            cap = f'<figcaption>{html.escape(caption)}</figcaption>' if caption else ''
            return f'<figure class="scene qfig"><img src="scene/{key}.webp" alt="{html.escape(caption or key)}" loading="lazy">{cap}</figure>'
        if line.startswith('['):
            return '<p>' + ''.join(self.component(part) for part in json.loads(line)) + '</p>'
        return '<p>' + self.colored(line) + '</p>'

    def component(self, part):
        if isinstance(part, str):
            return html.escape(part)
        if 'keybind' in part:
            return self.key(part['keybind'])
        text = html.escape(part.get('text', ''))
        if click := part.get('clickEvent'):
            if click['action'] != 'change_page' or click['value'] not in self.quests:
                raise ValueError(f'「{text}」点了找不到任务：{click}')
            return f'<a href="#q/{short(click["value"])}">{text}</a>'
        return f'<span class="warm">{text}</span>' if part.get('color') == 'yellow' else text

    def colored(self, line):
        result, current = '', None
        for part in re.split(r'(&[0-9a-fr])', line):
            if not re.fullmatch(r'&[0-9a-fr]', part):
                result += html.escape(part)
                continue
            result += '</span>' if current else ''
            current = COLORS.get(part[1])
            result += f'<span class="{current}">' if current else ''
        return result + ('</span>' if current else '')

    # 指南

    def guide(self):
        folder = self.root / 'guidebook'
        self.pages = {}
        for file in sorted(folder.rglob('*.md')):
            path = file.relative_to(folder).as_posix()
            if path.startswith('_'):
                continue
            _, front, body = file.read_text().split('---\n', 2)
            field = lambda name: (re.search(rf'^\s+{name}: *(.+)$', front, re.M) or ('', ''))[1].strip()
            self.pages[path] = dict(title=field('title'), parent=field('parent'),
                                    position=float(field('position') or 0), icon=field('icon'), body=body)
        order = []

        def walk(path):
            order.append(path)
            for child in self.children(path):
                walk(child)
        walk('index.md')
        if lost := self.pages.keys() - set(order):
            raise ValueError('指南目录里找不到这些页面：' + '、'.join(sorted(lost)))
        nav = [dict(p=path, t=self.pages[path]['title'], up=self.pages[path]['parent'],
                    i=self.icon(self.pages[path]['icon'], 22, False), h=self.page(path)) for path in order]
        contents = {entry['p']: entry['h'] for entry in nav}
        for source, path, at in self.links:
            if path not in contents or at and f'id="{html.escape(at)}"' not in contents[path]:
                raise ValueError(f'{source} 的链接没有落点：{path}#{at}')
        return nav

    def children(self, path):
        return sorted((p for p, page in self.pages.items() if page['parent'] == path),
                      key=lambda p: (self.pages[p]['position'], self.pages[p]['title']))

    def page(self, current):
        folder = posixpath.dirname(current)
        resolve = lambda href: posixpath.normpath(posixpath.join(folder, href))
        blocks = []

        def put(markup):
            blocks.append(markup)
            return f'QQ{len(blocks)-1}QQ'

        def scene(match):
            if source := re.search(r'src="([^"]+)"', match[1]):
                file = resolve(source[1])
                key = Path(file).stem
                self.scenes[key] = self.root / 'guidebook' / file
            else:
                key = f'blocks_{len(self.scenes)}'
                self.scenes[key] = re.findall(r'<Block id="([^"]+)" pos="([^"]+)"', match[1])
            title = html.escape(self.pages[current]['title'])
            return put(f'<figure class="scene"><img src="scene/{key}.webp" alt="{title}摆放示意" loading="lazy"></figure>')

        def subpages(_):
            rows = ''.join(f'<li><a href="#g/{p}">{self.icon(self.pages[p]["icon"], 24, False)}'
                           f'{html.escape(self.pages[p]["title"])}</a></li>' for p in self.children(current))
            return put(f'<ul class="subs">{rows}</ul>')

        def block(match):
            return put(f'<span class="show">{self.icon(match[1], 72)}<small>{html.escape(self.name(match[1]))}</small></span>')

        def link(match):
            href = html.unescape(match[1])
            if re.match(r'https?:', href):
                return f'href="{match[1]}" target="_blank" rel="noopener"'
            path, _, at = unquote(href).partition('#')
            path = resolve(path) if path else current
            self.links.append((current, path, at))
            return f'href="#g/{path}{"~" + html.escape(at) if at else ""}"'

        def image(match):
            file = resolve(match[1])
            self.images.add(file)
            return f'src="img/{file.replace("/", "_")}" loading="lazy"'

        text = re.sub(r'<GameScene[^>]*>(.*?)</GameScene>', scene, self.pages[current]['body'], flags=re.S)
        text = re.sub(r'<Recipe id="([^"]+)"\s*/>', lambda m: put(self.recipe(m[1])), text)
        text = re.sub(r'<(?:BlockImage|ItemImage) id="([^"]+)"[^>]*/>', block, text)
        text = re.sub(r'</?Row>', '', text)
        text = re.sub(r'<ItemLink id="([^"]+)"\s*/>',
                      lambda m: put(f'<span class="item">{html.escape(self.name(m[1]))}</span>'), text)
        text = re.sub(r'<KeyBind id="([^"]+)"\s*/>', lambda m: put(self.key(m[1])), text)
        text = re.sub(r'<SubPages[^>]*/>', subpages, text)
        if unknown := re.search(r'<[A-Z][^>]*>', text):
            raise ValueError(f'{current} 用了网页还不认识的标签：{unknown[0]}')
        text = self.markdown.render(text)
        text = re.sub(r'href="([^"]+)"', link, text)
        text = re.sub(r'src="([^"]+)"', image, text)
        text = re.sub(r'<h([1-6])>(.*?)</h\1>',
                      lambda m: f'<h{m[1]} id="{html.escape(anchor(m[2]))}">{m[2]}</h{m[1]}>', text)
        text = text.replace('<table>', '<div class="tw"><table>').replace('</table>', '</table></div>')
        text = re.sub(r'<p>((?:\s*QQ\d+QQ\s*)+)</p>', r'<div class="flow">\1</div>', text)
        return re.sub(r'QQ(\d+)QQ', lambda m: blocks[int(m[1])], text)

    def ingredient(self, entry):
        entry = entry[0] if isinstance(entry, list) else entry
        if 'item' in entry:
            return entry['item']
        # 标签材料画标签里的第一种物品。
        ns, path = split(entry['tag'])
        first = self.resources.json(f'data/{ns}/tags/item/{path}.json')['values'][0]
        first = first['id'] if isinstance(first, dict) else first
        return self.ingredient({'tag': first[1:]}) if first.startswith('#') else first

    def recipe(self, name):
        ns, path = split(name)
        data = self.resources.json(f'data/{ns}/recipe/{path}.json')
        if data is None:
            raise FileNotFoundError('缺少配方：' + name)
        cells = [''] * 9
        if 'pattern' in data:
            for y, row in enumerate(data['pattern']):
                for x, letter in enumerate(row):
                    if letter != ' ':
                        cells[y*3+x] = self.icon(self.ingredient(data['key'][letter]))
        else:
            for i, entry in enumerate(data['ingredients']):
                cells[i] = self.icon(self.ingredient(entry))
        result = data['result']
        title = self.name(result['id'])
        if technique := result.get('components', {}).get('yuanxian:technique'):
            ns, path = split(technique)
            technique = self.resources.json(f'data/{ns}/{ns}/technique/{path}.json')
            title = self.names['item.yuanxian.manual.named'].replace('%1$s', self.names[technique['translation_key']])
        count = result.get('count', 1)
        return (f'<figure class="recipe"><figcaption>{html.escape(title)}<small>工作台{"" if "pattern" in data else "，随意摆放"}</small></figcaption>'
                f'<div class="grid">{"".join(f"<b>{cell}</b>" for cell in cells)}</div><span class="arrow" aria-hidden="true"></span>'
                f'<b class="out">{self.icon(result["id"], 40, name=title)}{f"<em>{count}</em>" if count > 1 else ""}</b></figure>')


# 绘图分给三个进程，每个进程各自打开一次资源。
RENDERER = None


def start_worker(folders, client):
    global RENDERER
    RENDERER = Renderer(Resources(folders, client))


def draw_icon(item):
    return RENDERER.icon(item, ICON)


def draw_scene(job):
    path, source = job
    width = 900 if isinstance(source, Path) else 520 if isinstance(source, tuple) else 260
    image = render_scene(RENDERER, source, width)
    image.save(path, quality=88, method=4)


def lettering(root, text, path):
    """章节名使用游戏里的毛笔字体。整套字体近 6 MB，网页只放写好的字。"""
    font = ImageFont.truetype(root / 'src/main/resources/assets/yuanxian/font/brush.ttf', 132)
    text = text.replace(' · ', ' ')  # 毛笔字体里没有间隔号
    left, top, right, bottom = font.getbbox(text)
    image = Image.new('RGBA', (right-left+8, bottom-top+8))
    ImageDraw.Draw(image).text((4-left, 4-top), text, font=font, fill='#ece5d3')
    image.save(path, optimize=True)


def build(root, out, cache):
    client = cache / 'artifacts/minecraft_1.21.1_client.jar'
    with TemporaryDirectory(dir=out.parent, prefix='.quests-') as temp:
        temp = Path(temp)
        site, generated = temp / 'site', temp / 'generated'
        for folder in ('scene', 'img'):
            (site / folder).mkdir(parents=True)
        # 物流和厨具的资源在构建时才生成，源码目录里没有。
        for tool in ('logistics', 'kitchen'):
            subprocess.run([sys.executable, '-m', f'tools.{tool}.generate', '--out', generated], cwd=root, check=True)
        folders = [root / 'src/main/resources', generated]
        resources = Resources(folders, client)
        names = {**vanilla_names(cache), **resources.json('assets/yuanxian/lang/zh_cn.json')}
        pages = Pages(root, resources, names)
        book, nav = pages.book(), pages.guide()
        with get_context('spawn').Pool(3, start_worker, (folders, client)) as pool:
            scenes = pool.map_async(draw_scene, [(site / f'scene/{key}.webp', source) for key, source in pages.scenes.items()], 1)
            rows = -(-len(pages.icons) // COLUMNS)
            sheet = Image.new('RGBA', (COLUMNS*ICON, rows*ICON))
            for i, image in enumerate(pool.imap(draw_icon, pages.icons, 4)):
                sheet.paste(image, (i % COLUMNS*ICON, i // COLUMNS*ICON))
            sheet.save(site / 'icons.png', optimize=True)
            scenes.get()
        for name in pages.images:
            shutil.copyfile(root / 'guidebook' / name, site / 'img' / name.replace('/', '_'))
        lettering(root, book['title'], site / 'book.png')
        for i, chapter in enumerate(book['chapters']):
            lettering(root, chapter['name'], site / f'chapter{i}.png')
        version = re.search(r'^mod_version=(\S+)$', (root / 'gradle.properties').read_text(), re.M)[1]
        data = json.dumps(dict(chapters=book['chapters'], nav=nav), ensure_ascii=False).replace('</', '<\\/')
        page = (root / 'web/drop-workbench/quests.html').read_text()
        for mark, text in {'DATA': data, 'ROWS': str(rows), 'BOOK': html.escape(book['title']),
                           'CHAPTERS': ''.join(f'<div><span>{html.escape(name)}</span>' + ''.join(
                               f'<h2><a href="#"><img src="chapter{i}.png" alt="{html.escape(c["name"])}"></a></h2>'
                               for i, c in enumerate(book['chapters']) if c['group'] == g) + '</div>' for g, name in enumerate(book['groups'])),
                           'VERSION': html.escape(version)}.items():
            page = page.replace(f'/*{mark}*/', text)
        # 图片地址带内容摘要，更新后浏览器不会继续显示旧图。
        for path in sorted(site.rglob('*')):
            if path.is_file():
                name = path.relative_to(site).as_posix()
                stamp = hashlib.sha256(path.read_bytes()).hexdigest()[:12]
                page = re.sub(rf'(?<=[("\'\\])({re.escape(name)})(?=[)"\'\\])', rf'\1?v={stamp}', page)
        (site / 'index.html').write_text(page)
        shutil.rmtree(out, ignore_errors=True)
        site.rename(out)
    print(f'{len(book["chapters"])} 章，{sum(len(c["quests"]) for c in book["chapters"])} 个任务，{len(nav)} 页指南，{len(pages.icons)} 个图标，{len(pages.scenes)} 张立体图，内容对应 {version}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=ROOT)
    parser.add_argument('--out', type=Path, default=ROOT / 'reports/drop-workbench/site/quests')
    parser.add_argument('--cache', type=Path, default=CACHE, help='NeoForm 缓存，提供原版客户端和中文名')
    args = parser.parse_args()
    args.out.parent.mkdir(parents=True, exist_ok=True)
    build(args.root.resolve(), args.out.resolve(), args.cache)


if __name__ == '__main__':
    main()
