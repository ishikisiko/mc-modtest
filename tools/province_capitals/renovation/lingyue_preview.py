"""把 12-08 灵岳下市体素预览换成游戏城坐标的细木作输入。

预览由 town-studies.zip 里 lingyue/bazaar.py（连同 market_district.py、large_fronts.py）的 furnish()
逐个调用 box() 搭成，build.py 把这些盒子原样存进 lingyue/plan.json 的 boxes。游戏里的灵岳按
cities.json 的 scale 水平放大、高度不变，terrain.scenery 原先把这些盒子按最近色换成整格方块。
灵岳地形把预览地表 L 取整后放在第 rint(L)+lift 格，格顶才是路面，所以细木作整体抬 lift+1 格。

这里重跑 furnish()，从调用栈认出 person() 与 lantern()：
- 铺面、货品、灯串等构件随城一起水平放大，成为 1/64 格细木作；
- 人物落成近景人物，灯笼按锚点搬到放大后的位置，两者都保持原尺寸；
- 斜放构件另记一份 slants，游戏里画真实斜面，details 里的条带只管碰撞；
- 铺前贴地的石台记成 aprons，下市四段街按预览铺石宽度记成 lanes，由 lingyue_market 把地表顶格换成石板；
- 招牌按预览画布的样式做成双面横匾，背面字序反过来，从哪一面看都顺读；
- 预览着色器给屋瓦、木作和布幌加的条纹烘进 32px 贴图，相近颜色合并到图集容量以内。

输出的 skip 是 plan.json boxes 中整段街市盒子的下标，scenery 跳过它们。
"""
import argparse
import importlib
import json
import math
import random
import sys
import tempfile
import zipfile
from pathlib import Path

import numpy as np

from .market_preview import Palette, footprint, glyph, joint, snap, units
from .street_details import SLANT

ROOT = Path(__file__).resolve().parents[3]
STUDIES = ROOT/'docs/design/provincial-renovation/2026-12-08/town-studies.zip'
CITIES = ROOT/'blueprints/province_capitals/renovation/cities.json'
OUT = ROOT/'blueprints/province_capitals/renovation/lingyue_market.npz'
SCRIPTS = ('large_fronts', 'market_district', 'bazaar')
UNIT = 64
# 预览着色器的四类表面：屋瓦竖垄、木作横纹、布幌条纹，其余为素色带细颗粒。
ROOF = {'425457','576765','465256','536063','455456','555c59','4b5056','576367','374649'}
WOOD = {'704630','664433','795035','b18a60','9e7752'}
CLOTH = {'ad4437','28757c','cb9443','a54030','657850','3f767a','b85439','c3a255','536e93','aa6842','577f63','976548','3e727b'}
# 石灯笼和鱼灯的灯腹不走 lantern()，按颜色点亮。
GLOW = {'e4a34c': 230, 'df9346': 200}
LAMP = 230
# 招牌画布：深褐底、金边、米黄字，2.35×0.85 格，双面各离中面 0.036。
SIGN = dict(bg='553626', rim='c69d5c', fg='f3d79c', width=2.35, height=.85)
# 与东荒同一套人物关节；颈高 1.50 格对应 size 76。
FIGURE = 76
# build.py 的 route()：主路前八段宽 7.6，栈前食街、南坊巷宽 6，药廊东街宽 6.5，石面铺到中线外 width/2+1.3。
LANES = {'主路': (7.6, 8), '栈前食街': (6, None), '药廊东街': (6.5, None), '南坊巷': (6, None)}
STALL = 1
CAPACITY = 256


def kind(color):
    return 'roof' if color in ROOF else 'wood' if color in WOOD else 'cloth' if color in CLOTH else 'plain'


def texture(color, surface, across=False):
    """按预览着色器的明暗公式烘一格 32px 贴图；across 表示条纹沿贴图 v 方向变化。"""
    base = np.frombuffer(bytes.fromhex(color), np.uint8).astype(float)
    rng = random.Random(color+surface)
    j, i = np.mgrid[0:32, 0:32]
    t = (j if across else i)/32
    if surface == 'roof':
        line = (t*2) % 1
        shade = .88+.16*np.sin(line*math.pi)+.07*(line > .93)
    elif surface == 'cloth':
        shade = .95+.07*(((t*2)+.11*(i if across else j)/32) % 1 > .6)
    elif surface == 'wood':
        shade = .96+.065*np.sin(np.floor(j*13/32)+np.floor(i/8)*.42)
    else:
        shade = np.ones((32, 32))
    grain = np.array([[rng.uniform(-1, 1) for _ in range(32)] for _ in range(32)])
    shade = shade*(1+.045*grain)
    return np.clip(base[None, None, :]*shade[..., None], 0, 255).astype(np.uint8)


def merge(colors, budget):
    """同类表面里把相近颜色并到出现最多的代表色，直到材质数不超过 budget。"""
    rgb = {c: np.frombuffer(bytes.fromhex(c), np.uint8).astype(float) for c in colors}
    order = sorted(colors, key=lambda c: -colors[c])
    for limit in range(0, 120, 2):
        reps, mapping = [], {}
        for c in order:
            near = [r for r in reps if kind(r) == kind(c) and np.linalg.norm(rgb[r]-rgb[c]) <= limit]
            if near:
                mapping[c] = min(near, key=lambda r: np.linalg.norm(rgb[r]-rgb[c]))
            else:
                reps.append(c)
                mapping[c] = c
        # 屋瓦与布幌按朝向各需两张贴图。
        cost = sum(2 if kind(r) in ('roof', 'cloth') else 1 for r in reps)
        if cost <= budget:
            return mapping
    raise ValueError('颜色合并后仍超出图集容量')


def run_preview():
    """在临时目录重跑预览脚本，记录每个盒子来自哪个 b() 帧、是否属于某次 person()/lantern() 调用。"""
    with zipfile.ZipFile(STUDIES) as z, tempfile.TemporaryDirectory() as tmp:
        for name in SCRIPTS:
            (Path(tmp)/f'{name}.py').write_bytes(z.read(f'lingyue/{name}.py'))
        plan = json.loads(z.read('lingyue/plan.json'))
        sys.path.insert(0, tmp)
        for name in SCRIPTS:
            sys.modules.pop(name, None)
        try:
            bazaar = importlib.import_module('bazaar')
            calls, groups = [], []

            def box(x, y, z, w, h, d, color, ang=0):
                local = sys._getframe(1).f_locals
                owner = sys._getframe(2)
                group = None
                if owner.f_code.co_name in ('person', 'lantern'):
                    if not groups or groups[-1][0] is not owner:
                        args = dict(owner.f_locals)
                        groups.append((owner, owner.f_code.co_name, args, dict(local)))
                    group = len(groups)-1
                calls.append(dict(row=(round(x, 2), round(y, 2), round(z, 2), round(w, 2), round(h, 2), round(d, 2),
                                       color, round(ang, 3)),
                                  local=(local['x'], local['y'], local['z'], local['w'], local['h'], local['d']),
                                  group=group))
            signs = bazaar.furnish(box)
            shops = list(bazaar.shops)
            depths = dict(sys.modules['large_fronts'].depths)
            bays = list(sys.modules['market_district'].bays)
        finally:
            sys.path.remove(tmp)
            for name in SCRIPTS:
                sys.modules.pop(name, None)
    groups = [(name, args, frame) for _, name, args, frame in groups]
    return plan, calls, groups, signs, shops, depths, bays


def locate(plan, calls):
    """furnish() 的盒子在 plan.json 里是连续的一段，顺序一致。"""
    rows = [tuple(r) for r in plan['boxes']]
    first = calls[0]['row']
    for start in range(len(rows)-len(calls)+1):
        if rows[start] == first and all(rows[start+k] == c['row'] for k, c in enumerate(calls)):
            return start
    raise ValueError('plan.json 里找不到预览街市盒子')


def world(frame, x, y, z):
    """b() 帧的局部坐标换到预览城坐标（未放大）。"""
    a = frame['a']
    return (frame['cx']+math.cos(a)*x+math.sin(a)*z, frame['base']+y, frame['cz']-math.sin(a)*x+math.cos(a)*z)


def board(pal, gx, gy, gz, angle, title):
    """预览招牌是两张背靠背的画布：按真实朝向逐列排字，背面字序反过来。"""
    a = math.radians(angle)
    along = (math.cos(a), -math.sin(a))
    normal = (math.sin(a), math.cos(a))
    width, height, n = SIGN['width'], SIGN['height'], len(title)
    char = min(.47, 2.09/n)
    margin = (width-n*char)/2
    k = max(1, math.ceil(margin/char))
    edge = [(-width/2+(j+.5)*margin/k, margin/k) for j in range(k)]+[(width/2-margin+(j+.5)*margin/k, margin/k) for j in range(k)]
    thin_z = abs(normal[1]) >= abs(normal[0])
    u = 1/UNIT
    boxes = []

    def slab(t, size, y0, h, layer, mat):
        cx, cz = gx+along[0]*t, gz+along[1]*t
        if thin_z:
            boxes.append((cx-size/2, y0, snap(cz)+(layer-.5)*u, size, h, u, mat))
        else:
            boxes.append((snap(cx)+(layer-.5)*u, y0, cz-size/2, u, h, size, mat))
    rim, bg = pal.plain(SIGN['rim']), pal.plain(SIGN['bg'])
    # 画布朝 normal 的一面字从 -along 读向 +along；背面朝 -normal，读向相反。
    facing = 1 if (normal[1] if thin_z else normal[0]) >= 0 else -1
    for t, size in edge+[((i+.5-n/2)*char, char) for i in range(n)]:
        slab(t, size, gy-height/2, height, 0, rim)
        for side in (1, -1):
            slab(t, size, gy-height/2+1.5*u, height-3*u, side, bg)
    for side in (1, -1):
        sign = side*facing
        for i, ch in enumerate(title):
            t = (i+.5-n/2)*char*sign
            slab(t, char*.92, gy-char*.46, char*.92, 2*side, pal.letter(ch, SIGN['fg'], SIGN['bg']))
    return boxes


def build():
    cfg = json.loads(CITIES.read_text())['lingyue']
    scale, lift = cfg['scale'], cfg['lift']+1
    plan, calls, groups, signs, shops, depths, bays = run_preview()
    start = locate(plan, calls)
    # 铺前石台顶面不超过地面 0.1 格，游戏里换成地表石板，不做细木作。
    paving = [c['group'] is None and c['local'][1]+c['local'][4] <= .1 for c in calls]
    aprons = []
    for c, flat in zip(calls, paving):
        if flat:
            x, y, z, w, h, d, _, ang = c['row']
            aprons.append(((x+w/2)*scale, (z+d/2)*scale, w*scale, d*scale, ang, round(y+h+lift)))
    lanes = []
    for key, (width, count) in LANES.items():
        points = plan['routes'][key]
        for a, b in list(zip(points, points[1:]))[:count]:
            lanes.append((a[0]*scale, a[2]*scale, b[0]*scale, b[2]*scale, (width/2+1.3)*scale))
    colors = {}
    for c, flat in zip(calls, paving):
        if not flat:
            colors[c['row'][6]] = colors.get(c['row'][6], 0)+1
    letters = {ch for name, *_ in signs for ch in name}
    mapping = merge(colors, CAPACITY-len(letters)-2-12)
    pal = Palette({}, None)
    materials = {}

    def material(color, across=False, emission=0):
        color = mapping.get(color, color)
        surface = kind(color)
        across = across and surface in ('roof', 'cloth')
        key = (color, across, emission)
        if key not in materials:
            name = f'{color}:{surface}{":v" if across else ""}{":lamp" if emission else ""}'
            materials[key] = pal.add(name, texture(color, surface, across), emission)
        return materials[key]

    details, slants, people, parts = [], [], [], []
    for c, flat in zip(calls, paving):
        if flat or c['group'] is not None:
            continue
        x, y, z, w, h, d, color, ang = c['row']
        across = round(ang/90) % 2 == 1
        m = material(color, across, GLOW.get(color, 0))
        tilted = ang % 90 != 0
        if tilted:
            slants.append(((x+w/2)*scale, (z+d/2)*scale, y+lift, w*scale, h, d*scale, ang, m))
        for bx, by, bz, bw, bh, bd, bm in footprint((x*scale, y+lift, z*scale, w*scale, h, d*scale, m, ang)):
            details.append((bx, by, bz, bw, bh, bd, bm | SLANT if tilted else bm))
    for index, (name, args, frame) in enumerate(groups):
        own = [c for c in calls if c['group'] == index]
        ax, ay, az = args['x'], args['y'], args['z']
        wx, wy, wz = world(frame, ax, ay, az)
        gx, gy, gz = wx*scale, wy+lift, wz*scale
        if name == 'lantern':
            for c in own:
                lx, ly, lz, w, h, d = c['local']
                color = c['row'][6]
                m = material(color, emission=LAMP if color == args['tint'] else 0)
                details.append((gx+lx-ax-w/2, gy+ly-ay, gz+lz-az-d/2, w, h, d, m))
            continue
        deg = math.degrees(frame['a'])
        rows = []
        for c in own:
            lx, ly, lz, w, h, d = c['local']
            xx, zz = lx-ax, lz-az
            m = material(c['row'][6])
            rows.append([round((xx-w/2)*UNIT), round((ly-ay)*UNIT), round((zz-d/2)*UNIT),
                         max(1, round(w*UNIT)), max(1, round(h*UNIT)), max(1, round(d*UNIT)), m,
                         joint(xx, ly-ay, h, 'hair' if c['row'][6] == '39322e' else '')])
        people.append([round(gx*UNIT), round(gy*UNIT), round(gz*UNIT), round(deg/90) % 4, len(parts), len(rows), STALL, FIGURE])
        parts.extend(rows)
    labels = []
    for title, x, y, z, angle in signs:
        gx, gy, gz = x*scale, y+lift, z*scale
        details.extend(board(pal, gx, gy, gz, angle, title))
        labels.append((title, gx, gy, gz))
    # 各铺柜面中心：铺子 b(-door/2,1.04,2.48,...) 的柜面顶；药市五个柜在药市框架 (219,27,309,180) 里。
    names, targets, eyes, floors = [], [], [], []

    def counter(cx, base, cz, deg, x, top, z):
        a = math.radians(deg)
        frame = dict(cx=cx, base=base, cz=cz, a=a)
        wx, wy, wz = world(frame, x, top, z)
        ox, oz = math.sin(a), math.cos(a)
        targets.append((wx*scale, wy+lift, wz*scale))
        eyes.append((wx*scale+ox*3, wz*scale+oz*3))
        floors.append(round(base+lift))
    for x, z, y, deg, w, level, cloth, name, goods in shops:
        door = 1.65 if name in depths else 0
        names.append(name)
        counter(x, y, z, deg, -door/2, 1.22, 2.48)
    for j, (name, _) in enumerate(bays):
        names.append(name)
        counter(219, 27, 309, 180, (j-2)*7.6, 1.85, 2.40)
    out = np.array([(*units(b[:6]), b[6]) for b in details], np.int64)
    if out.min() < 0 or out.max() > 65535:
        raise ValueError('灵岳街坊盒子超出 u16 范围')
    if len(pal.names) > CAPACITY:
        raise ValueError(('灵岳街坊材质数超过图集容量', len(pal.names)))
    skip = list(range(start, start+len(calls)))
    print('details', len(out), 'materials', len(pal.names), 'colours', len(colors), '->', len(set(mapping.values())),
          'slants', len(slants), 'figures', len(people), 'parts', len(parts), 'signs', len(labels), 'aprons', len(aprons), 'lanes', len(lanes), 'skip', len(skip))
    return dict(details=out.astype(np.uint16), materials=np.array(pal.names), pixels=np.array(pal.pixels, np.uint8),
                flags=np.array(pal.flags, np.uint8), actors=np.array(people, np.uint16).reshape(-1, 8),
                actors_parts=np.array(parts, np.int16).reshape(-1, 8), shops=np.array(names),
                targets=np.array(targets, np.float32), eyes=np.array(eyes, np.float32), floors=np.array(floors, np.int16),
                signs=np.array([t for t, *_ in labels]), sign_positions=np.array([p for _, *p in labels], np.float32),
                slants=np.array(slants, np.float32).reshape(-1, 8), aprons=np.array(aprons, np.float32), lanes=np.array(lanes, np.float32), skip=np.array(skip, np.int32))


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--out', type=Path, default=OUT)
    a = p.parse_args()
    np.savez_compressed(a.out, **build())
    print(a.out, a.out.stat().st_size)


if __name__ == '__main__':
    main()
