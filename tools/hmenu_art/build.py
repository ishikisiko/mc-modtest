#!/usr/bin/env python3
"""把 icons.json 里的矢量图标整理成游戏直接读取的绝对坐标路径，并给每门功法配图样。

python3 tools/hmenu_art/build.py          写入 assets/yuanxian/hmenu/
python3 tools/hmenu_art/build.py --sheet 文件.html   另存一张对照页
"""
import argparse, json, math, re
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).resolve().parent
OUT = ROOT / 'src/main/resources/assets/yuanxian/hmenu'
WIDTH = {'s': 5, 's n2': 3.5, 's w': 7.5, 'ks': 3, 'ks n': 2}
NUMBER = re.compile(r'[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?')


def multiply(a, b):
    return (a[0]*b[0]+a[2]*b[1], a[1]*b[0]+a[3]*b[1], a[0]*b[2]+a[2]*b[3], a[1]*b[2]+a[3]*b[3],
            a[0]*b[4]+a[2]*b[5]+a[4], a[1]*b[4]+a[3]*b[5]+a[5])


def matrix(text):
    m = (1, 0, 0, 1, 0, 0)
    for name, args in re.findall(r'(\w+)\(([^)]*)\)', text or ''):
        v = [float(x) for x in NUMBER.findall(args)]
        if name == 'translate':
            m = multiply(m, (1, 0, 0, 1, v[0], v[1] if len(v) > 1 else 0))
        elif name == 'scale':
            m = multiply(m, (v[0], 0, 0, v[-1], 0, 0))
        elif name == 'rotate':
            a = math.radians(v[0]); c, s = math.cos(a), math.sin(a)
            x, y = v[1:] if len(v) == 3 else (0, 0)
            m = multiply(multiply(multiply(m, (1, 0, 0, 1, x, y)), (c, s, -s, c, 0, 0)), (1, 0, 0, 1, -x, -y))
    return m


def arc(x0, y0, rx, ry, turn, large, sweep, x, y):
    if rx == 0 or ry == 0 or (x0, y0) == (x, y):
        return [('L', x, y)]
    phi = math.radians(turn); c, s = math.cos(phi), math.sin(phi)
    dx, dy = (x0-x)/2, (y0-y)/2
    px, py = c*dx+s*dy, -s*dx+c*dy
    rx, ry = abs(rx), abs(ry)
    grow = px*px/rx/rx+py*py/ry/ry
    if grow > 1:
        rx *= math.sqrt(grow); ry *= math.sqrt(grow)
    top = max(0, rx*rx*ry*ry-rx*rx*py*py-ry*ry*px*px)
    k = math.sqrt(top/(rx*rx*py*py+ry*ry*px*px))*(-1 if large == sweep else 1)
    cx, cy = k*rx*py/ry, -k*ry*px/rx
    ox, oy = c*cx-s*cy+(x0+x)/2, s*cx+c*cy+(y0+y)/2
    a0 = math.atan2((py-cy)/ry, (px-cx)/rx); a1 = math.atan2((-py-cy)/ry, (-px-cx)/rx)
    d = a1-a0
    if sweep and d < 0: d += 2*math.pi
    if not sweep and d > 0: d -= 2*math.pi
    n = max(1, math.ceil(abs(d)/(math.pi/2)-1e-6)); out = []
    for i in range(n):
        p, q = a0+d*i/n, a0+d*(i+1)/n; t = 4/3*math.tan((q-p)/4)
        at = lambda u, v: (ox+c*rx*u-s*ry*v, oy+s*rx*u+c*ry*v)
        out.append(('C', *at(math.cos(p)-t*math.sin(p), math.sin(p)+t*math.cos(p)),
                    *at(math.cos(q)+t*math.sin(q), math.sin(q)-t*math.cos(q)), *at(math.cos(q), math.sin(q))))
    return out


def segments(d):
    out, i = [], 0
    tokens = re.findall(r'[a-zA-Z]|' + NUMBER.pattern, d)
    # 圆弧的两个标志位常与后面的数字连写
    x = y = sx = sy = 0; last = None; command = None
    body = re.findall(r'([a-zA-Z])([^a-zA-Z]*)', d)
    for command, rest in body:
        low = command.lower(); relative = command.islower()
        if low == 'z':
            out.append(('Z',)); x, y = sx, sy; last = None; continue
        if low == 'a':
            v = []; s = rest
            while s.strip(' ,'):
                for flag in (0, 0, 0, 1, 1, 0, 0):
                    s = s.lstrip(' ,\n')
                    m = re.match(r'[01]' if flag else NUMBER.pattern, s); v.append(float(m[0])); s = s[m.end():]
        else:
            v = [float(n) for n in NUMBER.findall(rest)]
        size = {'m': 2, 'l': 2, 'h': 1, 'v': 1, 'c': 6, 's': 4, 'q': 4, 't': 2, 'a': 7}[low]
        for i in range(0, len(v), size):
            p = v[i:i+size]; ox, oy = (x, y) if relative else (0, 0)
            if low == 'm':
                x, y = ox+p[0], oy+p[1]
                if i == 0: out.append(('M', x, y)); sx, sy = x, y
                else: out.append(('L', x, y))
                last = None
            elif low in 'lhv':
                x = ox+p[0] if low != 'v' else x
                y = oy+p[-1] if low != 'h' else y
                out.append(('L', x, y)); last = None
            elif low in 'cs':
                if low == 's':
                    a, b = (2*x-last[1], 2*y-last[2]) if last and last[0] == 'c' else (x, y); q = p
                else:
                    a, b = ox+p[0], oy+p[1]; q = p[2:]
                c, e = ox+q[0], oy+q[1]; x, y = ox+q[2], oy+q[3]
                out.append(('C', a, b, c, e, x, y)); last = ('c', c, e)
            elif low in 'qt':
                if low == 't': a, b = (2*x-last[1], 2*y-last[2]) if last and last[0] == 'q' else (x, y); q = p
                else: a, b = ox+p[0], oy+p[1]; q = p[2:]
                x, y = ox+q[0], oy+q[1]; out.append(('Q', a, b, x, y)); last = ('q', a, b)
            else:
                nx, ny = ox+p[5], oy+p[6]
                out += arc(x, y, p[0], p[1], p[2], int(p[3]), int(p[4]), nx, ny); x, y = nx, ny; last = None
    return out


def ellipse(cx, cy, rx, ry):
    return [('M', cx+rx, cy)] + arc(cx+rx, cy, rx, ry, 0, 0, 1, cx-rx, cy) + arc(cx-rx, cy, rx, ry, 0, 0, 1, cx+rx, cy) + [('Z',)]


def shapes(name, entry):
    root = ET.fromstring(f'<svg>{entry["svg"]}</svg>'); tone = entry['tone']; out = []

    def walk(node, m):
        m = multiply(m, matrix(node.get('transform')))
        if node.tag in ('svg', 'g'):
            for child in node: walk(child, m)
            return
        g = lambda k: float(node.get(k, 0))
        path = segments(node.get('d')) if node.tag == 'path' else ellipse(g('cx'), g('cy'), g('r') or g('rx'), g('r') or g('ry'))
        kind = node.get('class') or ''
        scale = math.sqrt(abs(m[0]*m[3]-m[1]*m[2])); text = ''
        for op, *v in path:
            pts = [(m[0]*a+m[2]*b+m[4], m[1]*a+m[3]*b+m[5]) for a, b in zip(v[::2], v[1::2])]
            text += op + ' '.join(f'{round(n, 2):g}' for p in pts for n in p)
        i = len(out); code = tone[i] if i < len(tone) else 'W'
        width = round(WIDTH[kind]*scale, 2) if kind in WIDTH else 0
        out.append([('cut' if kind[:1] == 'k' else 'draw'), width, code, text])
    walk(root, (1, 0, 0, 1, 0, 0))
    return out


# 先看名字里的器物和景象，前面的优先
MOTIF = """
基础吐纳诀=breath 养气篇=gourd 凝神诀=timind 小周天功=xw 周天=s6 元神|炼神|养神|护神|神游=timind 魂|冥=soul 真火|三昧=palmfire
枪阵|架枪=pillar 回马枪|截矢=slash 断江|一枪|破城|霸枪|贯虹|贯星=thrust 枪|缨|贯岳=spear 剑匣=chest 剑幕|剑雨|剑瀑|归宗|归锋|万剑|剑典=swordrain 剑莲|剑歌=swordlotus
剑阵|剑轮|护剑|观剑|剑关=swordring 剑气|离剑|御剑|剑诀|剑经|斩|剑=slash 炮拳|寸劲|崩|锻体|拳|靠|指|撼|透劲=fist 掌|印|锁|摔=palm
钟=bell 镜=mirror 钉|针|棘=needle 锁脉|金锁|截锋=lock 城|壁|堤|墙|界山|石屏=wall 旋|涡|云壁=vortex 潮|浪|瀚=tide 瀑|天河|银河|倾=falls 太阴|寒魄=moon 冰|天霜=icicle 霜|寒|雪=snow
凤|凰|朱雀|鸾|鹤=phoenix 乌|鸦|惊鸿|燕|羽|鸢|木鸦=feather 龙|蛟=dragon 虎|猿|兽|象=beast 龟|鳌|鳞|归墟=turtle 斗|星桥|北辰|星海|河图|星图=s0 星=star 月|太阴=moon
日轮|焰轮|火轮|赤轮|日蚀=firewheel 大日|日|曜|太阳|烈阳|炎阳|赤阳=s4 金轮|轮=wheel 飞梭|飞镰|飞星|碎甲=shuttle 舟|翻舟=boat 蝉=cicada 沙|砂=dune 裂|震|地脉翻|碎岳|断岳|开碑=quake
台|柱|定军|承|擎=pillar 箭|穿云|天钎|穿甲=arrow 分影|照影|双|两岳=twin 陨|坠|天倾=meteor 灯|烛|炷=life 竹|连根=bamboo 莲=lotus 松|柏|木朝=pine 藤|蔓|索=vinering 枯荣|逢春=halftree
扶桑|建木|古木|神木|梧桐|苍木|百木|万木|垂阴=tree 花=graft 青木衣|回春枝|生枝|青木|乙木|润木|长青|灵根=stump 草木|灵种|灵养=herb 青帝|青华|长生|甲乙=lingzhi 根|盘=roots 火衣|护身|金身|不坏|甲|罡|铸=armor
岳门|四门|拦门=torii 镇岳|镇世|镇脉=seal 遁|踏|步|身法|跃|渡|横渡|凌虚|御空=airstep 炉|鼎|燧=tidan 焚|燎|燎原|焰线|火鸦|炽=wildfire 引火|灵火|火典|祝融=palmfire 离|炎|焰|火|赤=fire 泉|溪|川|河|江=water 水|沧|渊|溟|海|潭|癸=vortex 雾|云|霄=cloud
风=breath 庚|金芒|金光|断金|锐|铁|锋|杀|刃=atk 金石|金精|金=metal 磐|岩|石=rock 戊|坤|息壤|归藏=s5 土|厚|岳|山|黄=earth 图|九鼎|乾坤|五行|归藏|阵|衍|天机|归壁=s5 太极|两仪|混元|玄元|太素|太初|太虚|抱元|先天|三元=s6
盾|守|护=def 汇|纳|藏|搬运|吐纳|归元|归息|养元=xw 玄=qi 紫府|紫|太上|神=s0 天书|道藏|经|录|章|篇=scroll 元=xw
"""
FALLBACK = {('active', 'sword'): 'atk', ('active', 'spear'): 'thrust', ('active', 'fist'): 'fist', 'movement': 'airstep'}
ELEMENT = {'wood': 'wood', 'fire': 'fire', 'water': 'water', 'earth': 'earth', 'metal': 'metal'}


def motifs(known):
    rules = []
    for part in MOTIF.split():
        words, icon = part.rsplit('=', 1)
        assert icon in known, icon
        rules.append((words.split('|'), icon))
    names = json.loads((ROOT/'src/main/resources/assets/yuanxian/lang/zh_cn.json').read_text('utf-8'))
    override = json.loads((HERE/'technique_overrides.json').read_text('utf-8'))
    out = {}
    for file in sorted((ROOT/'src/main/resources/data/yuanxian/yuanxian/technique').glob('*.json')):
        d = json.loads(file.read_text('utf-8')); name = names.get(d['translation_key'], '')
        icon = override.get(name) or next((i for words, i in rules if any(w in name for w in words)), None)
        if not icon:
            icon = FALLBACK.get((d['category'], (d.get('school') or '').split(':')[-1])) or FALLBACK.get(d['category']) \
                or next((ELEMENT[e.split(':')[1]] for e in d.get('elements', [])), 'scroll')
        assert icon in known, (name, icon)
        out[file.stem] = icon
    return out, names


def main():
    parser = argparse.ArgumentParser(); parser.add_argument('--sheet'); args = parser.parse_args()
    source = json.loads((HERE/'icons.json').read_text('utf-8'))
    icons = {name: shapes(name, entry) for name, entry in source.items()}
    assigned, names = motifs(icons)
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT/'icons.json').write_text(json.dumps(icons, separators=(',', ':')) + '\n', 'utf-8')
    (OUT/'technique_icons.json').write_text(json.dumps(assigned, separators=(',', ':')) + '\n', 'utf-8')
    from collections import Counter
    count = Counter(assigned.values()); print(len(icons), 'icons;', len(assigned), 'techniques;', count.most_common(12))
    if args.sheet:
        tone = json.loads((HERE/'tones.json').read_text('utf-8')); cells = []
        lang = {f.stem: names[json.loads(f.read_text('utf-8'))['translation_key']] for f in (ROOT/'src/main/resources/data/yuanxian/yuanxian/technique').glob('*.json')}
        for name, rows in icons.items():
            body = ''
            for kind, width, code, d in rows:
                color = {'x': '#1a1216', 'o': '#140c10'}.get(code, tone.get(code, '#fff'))
                body += f'<path d="{d}" ' + (f'fill="none" stroke="{color}" stroke-width="{width}" stroke-linecap="round" stroke-linejoin="round"/>' if width else f'fill="{color}"/>')
            cells.append(f'<div><svg viewBox="-1 -1 50 50">{body}</svg>{name} {count.get(name, "")}</div>')
        table = ''.join(f'<p><b>{icon}</b> ' + ' '.join(lang[t] for t, i in assigned.items() if i == icon) + '</p>' for icon, _ in count.most_common())
        Path(args.sheet).write_text('<meta charset=utf-8><style>body{background:#140c10;color:#ccc;font:13px sans-serif;margin:8px}main{display:grid;grid-template-columns:repeat(16,1fr);gap:8px}div{text-align:center}svg{width:84px;display:block;margin:auto}p{margin:3px}</style><main>' + ''.join(cells) + '</main>' + table, 'utf-8')


if __name__ == '__main__':
    main()
