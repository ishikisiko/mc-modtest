"""把 12-12 北原整城体素预览里的夜市换成游戏城坐标的细木作输入。

预览是一张 three.js 页面，源码存于 docs/design/provincial-renovation/2026-12-12/beiyuan-warmstreet.zip。
night-market.js 的 buildNightMarket() 借 joinery.js 的构件函数，把八处摊位、灯串、炉火广场、桌凳和行人
逐块推进 marketFine，坐标取盒心。beiyuan_preview.cjs 用 node 在沙盒里重跑整城 buildCity()，并记下
person() 画出的盒子段。北原地表与预览逐格相同（beiyuan.npz 的 ground 就是预览的 ground），游戏只把整城抬高
lift 格，所以细木作水平不缩放，y 加 lift。

- 贴图取自 fine-textures.js 的 marketAtlas 原样像素，再乘构件颜色，与预览着色一致；
- 招牌面板原是 sign: 画布贴图，这里改成每字一块字面，上下两道铜线照画；
- 越过格线不足 1/64 的构件收回格内，免得邻格被薄片占满；
- 行人转成近景人物，按北原人物的颈高换算尺寸和关节；
- 每铺柜面中心、前方眼位和脚底高度交给 beiyuan.dress 认柜格和买家站位。
预览改稿后手动重跑：PYTHONPATH=.:tools python3 -m province_capitals.renovation.beiyuan_preview
"""
import argparse
import json
import subprocess
import tempfile
import zipfile
from pathlib import Path

import numpy as np

from .market_preview import Palette, joint, snap, units

ROOT = Path(__file__).resolve().parents[3]
STUDY = ROOT/'docs/design/provincial-renovation/2026-12-12/beiyuan-warmstreet.zip'
SCRIPT = Path(__file__).with_suffix('.cjs')
CITIES = ROOT/'blueprints/province_capitals/renovation/cities.json'
PLAN = ROOT/'blueprints/province_capitals/renovation/beiyuan.json'
OUT = ROOT/'blueprints/province_capitals/renovation/beiyuan_market.npz'
UNIT = 64
CAPACITY = 256
# 灯笼纸面照灵岳灯笼的亮度，炭火略暗。
EMISSION = {'paper': 230, 'ember': 200}
# 招牌画布：底 #433125、字 #e5be77、上下铜线 #816244，再乘预览给招牌的整体色 #fff1d7。
TINT = (0xff, 0xf1, 0xd7)
SIGN_BG, SIGN_FG, SIGN_RULE = '433125', 'e5be77', '816244'
# 预览字号 43px、横向压到 0.265，铺在 64px 的画布上；铜线在第 4、58 行，各 2px 高，左右留 3px。
GLYPH, SQUEEZE, RULES = 43/64, .265, (4/64, 58/64)
# 北原行人颈高 1.237 格（头盒底），近景人物的头部转轴在 81/64 格；关节判据按灵岳人物 1.50 格颈高写成。
NECK = 1.444-.414/2
FIGURE = round(NECK/(81/64)*64)
STALL = 1


def tinted(color, tint=TINT):
    rgb = bytes.fromhex(color)
    return ''.join(f'{round(a*b/255):02x}' for a, b in zip(rgb, tint))


def turn(q, x, z):
    """marketLocal 的局部 (x,z) 转到城坐标的偏移；前方为局部 +z。"""
    return ((x, z), (z, -x), (-x, -z), (-z, x))[q]


def local(q, u, v):
    """turn 的逆变换。"""
    return ((u, v), (-v, u), (-u, -v), (v, -u))[q]


def trim(x, y, z, w, h, d, m):
    """预览构件常越过格线零点几厘，取整后在邻格留下 1/64 薄片，把整排格子都占成实心；收回格线内。"""
    box = [x, y, z, w, h, d]
    for a in range(3):
        lo, size = box[a], box[a+3]
        if size > 1 and (lo+size) % UNIT == 1:
            size -= 1
        if size > 1 and lo % UNIT == UNIT-1:
            lo, size = lo+1, size-1
        box[a], box[a+3] = lo, size
    return (*box, m)


def run_preview():
    with tempfile.TemporaryDirectory() as tmp:
        with zipfile.ZipFile(STUDY) as z:
            z.extractall(tmp)
        raw = subprocess.run(['node', str(SCRIPT), tmp], check=True, capture_output=True).stdout
    return json.loads(raw)


def sign_boxes(pal, box, q, title):
    """sign: 面板换成底板、逐字字面和上下铜线；字面贴在面板朝外的一侧，从左到右按观者右手方向排。"""
    x, y, z, w, h, d = box
    fx, fz = turn(q, 0, 1)
    along = turn(q, 1, 0)
    long = w if abs(along[0]) else d
    bg = pal.plain(tinted(SIGN_BG))
    rule = pal.plain(tinted(SIGN_RULE))
    boxes = [(x-w/2, y-h/2, z-d/2, w, h, d, bg)]
    u = 1/UNIT
    front = snap((x if fx else z)+(fx or fz)*(w if fx else d)/2)
    layer = front if (fx or fz) > 0 else front-u

    def slab(t, size, cy, height, mat):
        cx, cz = x+along[0]*t, z+along[1]*t
        if fx:
            boxes.append((layer, cy-height/2, cz-size/2, u, height, size, mat))
        else:
            boxes.append((cx-size/2, cy-height/2, layer, size, height, u, mat))
    n = len(title)
    char = long*GLYPH*SQUEEZE
    for i, ch in enumerate(title):
        slab((i+.5-n/2)*char, char, y, h*GLYPH, pal.letter(ch, tinted(SIGN_FG), tinted(SIGN_BG)))
    for r in RULES:
        slab(0, long*58/64, y+h/2-(r+1/64)*h, max(u, h*2/64), rule)
    return boxes


def build():
    cfg = json.loads(CITIES.read_text())['beiyuan']
    lift = cfg['lift']
    rows = json.loads(PLAN.read_text())['market']
    r = run_preview()
    if [(s['x'], s['z'], s['q']) for s in r['plan']] != [(x, z, q) for _, x, z, _, _, q, *_ in rows]:
        raise ValueError('北原预览摊位与 beiyuan.json 的 market 不一致')
    # 保留夜市原来的双字匾和棚架。转行的摊位沿用原柜面，匾额随蓝图的店名更换。
    titles = {s['name']: row[0] for row, s in zip(rows, r['plan'])}
    for stall in r['plan']:
        title = titles[stall['name']]
        if title != stall['name']:
            r['names'][stall['goods']] = title[:2]
    textures = {k: np.array(v, np.uint8).reshape(32, 32, 3) for k, v in r['textures'].items()}
    pal = Palette({}, None)
    materials = {}

    def material(color, finish, emit):
        key = (color, finish, emit)
        if key not in materials:
            rgb = np.frombuffer(bytes.fromhex(color[1:]), np.uint8).astype(float)
            pixels = np.clip(textures[finish].astype(float)*rgb/255, 0, 255).astype(np.uint8)
            materials[key] = pal.add(f'{color[1:]}:{finish}{":lamp" if emit else ""}', pixels,
                                     EMISSION.get(finish, 230) if emit else 0)
        return materials[key]

    fine = r['fine']
    person_of = {}
    for k, p in enumerate(r['people']):
        for i in range(p['start'], p['end']):
            person_of[i] = k
    stall_of = {s['goods']: s['q'] for s in r['plan']}
    details = []
    for i, b in enumerate(fine):
        if i in person_of:
            continue
        box = (b['x'], b['y']+lift, b['z'], b['w'], b['h'], b['d'])
        if b['finish'].startswith('sign:'):
            goods = b['finish'][5:]
            details.extend(sign_boxes(pal, box, stall_of[goods], r['names'][goods]))
            continue
        x, y, z, w, h, d = box
        details.append((x-w/2, y-h/2, z-d/2, w, h, d, material(b['color'], b['finish'], bool(b['emit']))))
    # 行人：部件转回自身坐标（前方 +z），关节判据按颈高缩放到灵岳人物的尺度。
    k = NECK/1.5
    people, parts = [], []
    for p in r['people']:
        ax, ay, az = p['x']+.5, p['y'], p['z']+.5
        rows_ = []
        for b in fine[p['start']:p['end']]:
            lx, lz = local(p['q'], b['x']-ax, b['z']-az)
            lw, ld = (b['d'], b['w']) if p['q'] % 2 else (b['w'], b['d'])
            base = b['y']-b['h']/2-ay
            m = material(b['color'], b['finish'], bool(b['emit']))
            rows_.append([round((lx-lw/2)*UNIT), round(base*UNIT), round((lz-ld/2)*UNIT),
                          max(1, round(lw*UNIT)), max(1, round(b['h']*UNIT)), max(1, round(ld*UNIT)), m,
                          joint(lx/k, base/k, b['h']/k, 'hair' if b['color'] == p['hair'] else '')])
        people.append([round(ax*UNIT), round((ay+lift)*UNIT), round(az*UNIT), p['q'], len(parts), len(rows_), STALL, FIGURE])
        parts.extend(rows_)
    # 柜台：paneledCounter(add,hx,hz-.59,1.0,split) 的台面中心，前方 3 格为眼位，脚底是摊位地面上一格。
    names, targets, eyes, floors = [], [], [], []
    for (name, *_), s in zip(rows, r['plan']):
        hx, hz = s['w']*.5-.45, s['d']*.5-.41
        split = .82 if s['goods'] == 'soup' else .44 if s['goods'] == 'sugar' else 0
        cx = (-hx+.28+hx-.58-split)/2
        u, v = turn(s['q'], cx, hz-.59)
        fx, fz = turn(s['q'], 0, 1)
        tx, tz = s['x']+.5+u, s['z']+.5+v
        names.append(name)
        targets.append((tx, s['y']+lift+1.25, tz))
        eyes.append((tx+fx*3, tz+fz*3))
        floors.append(s['y']+lift)
    out = np.array([trim(*units(b[:6]), b[6]) for b in details], np.int64)
    if out.min() < 0 or out.max() > 65535:
        raise ValueError('北原夜市盒子超出 u16 范围')
    if len(pal.names) > CAPACITY:
        raise ValueError(('北原夜市材质数超过图集容量', len(pal.names)))
    labels = [(titles[s['name']], s['x'], s['y']+lift, s['z']) for s in r['signs']]
    print('details', len(out), 'materials', len(pal.names), 'figures', len(people), 'parts', len(parts), 'shops', len(names))
    return dict(details=out.astype(np.uint16), materials=np.array(pal.names), pixels=np.array(pal.pixels, np.uint8),
                flags=np.array(pal.flags, np.uint8), actors=np.array(people, np.uint16).reshape(-1, 8),
                actors_parts=np.array(parts, np.int16).reshape(-1, 8), shops=np.array(names),
                targets=np.array(targets, np.float32), eyes=np.array(eyes, np.float32), floors=np.array(floors, np.int16),
                signs=np.array([t for t, *_ in labels]), sign_positions=np.array([p for _, *p in labels], np.float32))


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--out', type=Path, default=OUT)
    a = p.parse_args()
    np.savez_compressed(a.out, **build())
    print(a.out, a.out.stat().st_size)


if __name__ == '__main__':
    main()
