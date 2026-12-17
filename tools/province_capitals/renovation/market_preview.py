"""把 12-07 东荒折街体素预览换成游戏城坐标的细木作输入。

预览局部系绕街心转半圈落到城坐标：x=91-x-w，z=315-z-d。预览街面顶在 0.08~0.14，
游戏地面顶在 y=16，整体下移六个 1/64 后再加 16。输出供 street_details.install 打包：

- details/materials/pixels/flags：1/64 格盒子、材质名、32px 贴图和 (发光, 字形) 标记；
- actors/actors_parts：保留预览人物作为位置和职业来源；正式几何由 npcgen.street 生成；
- paving：街区地面格应铺的材料（街石、碎石巷、粗土）；
- shops/targets/eyes：预览各铺柜面中心与看铺的眼位，运行时据此认柜格和买家站位。

预览原件在 ~/.local/share/myvillage-assets/www/previews/seven-markets-20261207/voxel，
由 town-studies.zip 中 donghuang/voxel/build.py 与 integrate_market.py 生成。
"""
import argparse
from collections import Counter
from functools import lru_cache
import json
import math
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[3]
PREVIEW = Path.home()/'.local/share/myvillage-assets/www/previews/seven-markets-20261207/voxel'
OUT = ROOT/'blueprints/province_capitals/renovation/donghuang_market.npz'
FONT = '/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc'
UNIT = 64
LIFT = 16 - 6/UNIT
TERRAIN = {'rust','bluff','strata','ochre','grass','leaf','leaf2','water','ripple',
           'earth','street','lane','road1','road2','road3'}
PAVING = {'street':1, 'road1':1, 'road2':1, 'road3':1, 'lane':2, 'earth':3}
# 灯芯照亮整格；纸窗夜里透一点暖光。
EMISSION = {'lamp':255, 'lantern':230, 'vermilion':200, 'ember':200, 'paper':100}
# 游戏里已有按预览搭好的整格马厩，预览马厩不再叠一份。
STABLE = (97, 295, 110, 316)
# 溪上拱桥整座照预览落成细木作：桥面是街面贴图的半格石板，逐排抬高四分之一格；两侧边石、砖缘、
# 石栏和桥墩随桥走。预览桥位比游戏里三驿主街的过溪段（x 90–94、z 285–293）偏西、偏北各一格，
# 整座桥平移一格对上主街。其他地形盒（河床、岸土、街面薄砖）照旧交给游戏方块。
BRIDGE = (87.5, 280.5, 95.5, 295.5)
BRIDGE_PARTS = ('street', 'stone', 'brick', 'ridge')
BRIDGE_SHIFT = (1, 1)
MARKET = (69.5, 269.5, 112.5, 345.5)
# 预览在折街北端还有两幢临溪铺面，墙身和整幅屋面伸出铺街范围。
# 只延伸构件导入；铺装、人物和已有铺址仍以 MARKET 为准。
NORTH_FRONTAGE_DETAILS = ((72.5, 264.75, 80.5, 269.5), (97.5, 261.75, 106.5, 269.5))
ROLE = {'walker':0, 'stall':1}


def game_box(x, y, z, w, h, d):
    return 91-x-w, y+LIFT, 315-z-d, w, h, d


def inside(box, x, z):
    a, b, A, B = box
    return a <= x <= A and b <= z <= B


def bridge_part(row, name):
    """拱桥构件：桥位内的桥面石板（厚半格的街面盒）、边石、砖缘、石栏与望柱帽。"""
    x, y, z, w, h, d = game_box(*row[:6])
    if name not in BRIDGE_PARTS or not inside(BRIDGE, x+w/2, z+d/2):
        return False
    return name != 'street' or h >= .4


def footprint(row):
    """非直角构件按 1/16 格条带体素化，直角构件交换宽深。"""
    x, y, z, w, h, d, m = row[:7]
    a = (row[7] if len(row) > 7 else 0) % 360
    if a % 90 == 0:
        if a % 180 == 90:
            cx, cz = x+w/2, z+d/2
            w, d = d, w
            x, z = cx-w/2, cz-d/2
        return [(x, y, z, w, h, d, m)]
    cx, cz = x+w/2, z+d/2
    c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
    corners = [(cx+u*c+v*s, cz-u*s+v*c) for u, v in ((-w/2,-d/2),(w/2,-d/2),(w/2,d/2),(-w/2,d/2))]
    xs, zs = [p[0] for p in corners], [p[1] for p in corners]
    along_z = max(zs)-min(zs) >= max(xs)-min(xs)
    step = 1/16
    out = []
    lo_axis, hi_axis = (min(zs), max(zs)) if along_z else (min(xs), max(xs))
    t = math.floor(lo_axis/step)*step
    while t < hi_axis:
        mid = t+step/2
        hits = []
        for i in range(4):
            (x1, z1), (x2, z2) = corners[i], corners[(i+1) % 4]
            p1, p2 = (z1, z2) if along_z else (x1, x2)
            q1, q2 = (x1, x2) if along_z else (z1, z2)
            if p1 != p2 and (p1-mid)*(p2-mid) <= 0:
                hits.append(q1+(mid-p1)/(p2-p1)*(q2-q1))
        if hits and max(hits)-min(hits) > 1e-3:
            lo, hi = min(hits), max(hits)
            out.append((lo, y, t, hi-lo, h, step, m) if along_z else (t, y, lo, step, h, hi-lo, m))
        t += step
    return out


def units(box):
    x, y, z, w, h, d = box
    X, Y, Z = round(x*UNIT), round(y*UNIT), round(z*UNIT)
    return X, Y, Z, max(1, round((x+w)*UNIT)-X), max(1, round((y+h)*UNIT)-Y), max(1, round((z+d)*UNIT)-Z)


@lru_cache(None)
def glyph(ch, fg, bg):
    im = Image.new('RGB', (64, 64), bg)
    draw = ImageDraw.Draw(im)
    font = ImageFont.truetype(FONT, 54)
    a, b, c, e = draw.textbbox((0, 0), ch, font=font, stroke_width=1)
    draw.text((32-(a+c)/2, 31-(b+e)/2), ch, fg, font, stroke_width=1)
    return np.asarray(im.resize((32, 32), Image.Resampling.LANCZOS))


def solid(color):
    return np.broadcast_to(np.frombuffer(color, np.uint8), (32, 32, 3)).copy()


class Palette:
    def __init__(self, names, atlas):
        self.names, self.pixels, self.flags = [], [], []
        for name, index in sorted(names.items(), key=lambda kv: kv[1]):
            tile = atlas[(index//16)*32:(index//16)*32+32, (index % 16)*32:(index % 16)*32+32]
            self.add(name, tile, EMISSION.get(name, 0))

    def add(self, name, pixels, emission=0, letter=False):
        if name in self.names:
            return self.names.index(name)
        self.names.append(name)
        self.pixels.append(pixels)
        self.flags.append((emission, int(letter)))
        return len(self.names)-1

    def letter(self, ch, fg, bg):
        return self.add(f'牌{ch}{fg}{bg}', glyph(ch, '#'+fg, '#'+bg), 51, True)

    def plain(self, color):
        return self.add('色'+color, solid(bytes.fromhex(color)))


def split_people(boxes, names):
    """预览人物 = 带朝向的八元盒，每人从左右两只鞋开始。"""
    people, rest = [], []
    for row in boxes:
        if len(row) < 8:
            rest.append(row)
            continue
        shoe = names[row[6]] == 'charcoal' and abs(row[4]-.18) < 1e-6
        if shoe and (not people or sum(names[r[6]] == 'charcoal' and abs(r[4]-.18) < 1e-6 for r in people[-1]) >= 2):
            people.append([])
        people[-1].append(row)
    return people, rest


def retail_people(boxes, names):
    """铺内掌柜由十五块组成：两鞋两腿、衣身、腰带、头、发……按头部尺寸认出整组。"""
    people, rest, skip = [], [], set()
    for i, row in enumerate(boxes):
        if names[row[6]] == 'skin' and abs(row[3]-.42) < 1e-6 and abs(row[4]-.43) < 1e-6 and abs(row[5]-.40) < 1e-6:
            group = boxes[i-6:i+9]
            if len(group) == 15 and names[group[0][6]] == 'dark' and abs(group[0][4]-.22) < 1e-6:
                people.append(group)
                skip.update(range(i-6, i+9))
    rest = [row for i, row in enumerate(boxes) if i not in skip]
    return people, rest


# 预览 person() 的部件按局部坐标认关节：0 身 1 头 2/3 腿 4/5 臂。
def joint(xx, y, h, name):
    if y >= 1.38 or (name == 'hair' and y >= 1.3):
        return 1
    if y+h <= .75 and abs(xx) > .05:
        return 2 if xx < 0 else 3
    if abs(xx) > .27 and y < 1.4:
        return 4 if xx < 0 else 5
    return 0


def actor(rows, names, origin, yaw, base, size):
    """把预览人物的部件转回自身坐标系（前方 +z），朝向按四向取整。"""
    x0, z0 = origin
    c, s = math.cos(math.radians(yaw)), math.sin(math.radians(yaw))
    parts = []
    for x, y, z, w, h, d, m, _ in rows:
        dx, dz = x+w/2-x0, z+d/2-z0
        xx, zz = c*dx-s*dz, s*dx+c*dz
        parts.append([round((xx-w/2)*UNIT), round((y-base)*UNIT), round((zz-d/2)*UNIT),
                      max(1, round(w*UNIT)), max(1, round(h*UNIT)), max(1, round(d*UNIT)), m,
                      joint(xx, y-base, h, names[m])])
    # 预览局部到城坐标是半圈旋转，与 StreetCrowd 的 YP 旋转同向。
    turn = round(((yaw+180) % 360)/90) % 4
    head = [round((91-x0)*UNIT), round((base+LIFT)*UNIT), round((315-z0)*UNIT), turn, size]
    return head, parts


def market_actor(rows, names):
    yaw = rows[0][7]
    c, s = math.cos(math.radians(yaw)), math.sin(math.radians(yaw))
    x, y, z, w, h, d = rows[0][:6]
    # 左鞋在局部 (-0.135, 0, 0)。
    head, parts = actor(rows, names, (x+w/2+.135*c, z+d/2-.135*s), yaw, y, 70)
    # 右臂前伸或端碗的是摊前站客，其余沿街走动。
    busy = any(p[7] == 5 and p[2]+p[5]/2 > 6 for p in parts)
    return head, parts, ROLE['stall'] if busy else ROLE['walker']


def shop_actor(rows, names):
    """掌柜的左鞋在 person() 局部中心 (-0.125, 0.035)，据此解出原点。"""
    yaw = rows[0][7]
    c, s = math.cos(math.radians(yaw)), math.sin(math.radians(yaw))
    x, y, z, w, h, d = rows[0][:6]
    u, v = -.24+.23/2, -.12+.31/2
    head, parts = actor(rows, names, (x+w/2-(u*c+v*s), z+d/2-(-u*s+v*c)), yaw, y, 70)
    return head, parts, ROLE['stall']


def snap(v):
    return round(v*UNIT)/UNIT


def vertical_sign(pal, x, y, z, words):
    """竖招：0.58×1.19 金边板心，字逐个成方块；板两面各贴一层。"""
    bg, rim, fg = '653320', 'd09f57', 'ffe3a0'
    n, u = len(words), 1/UNIT
    size = min(57, 155/n)/192*1.19
    gx, gy = 91-x, y+LIFT
    # 预览字面在板的局部 -z 面外 0.007，板厚 0.19；落到城坐标后正面朝 +z。
    centre = 315-z-.102
    boxes = []
    for side in (1, -1):
        face = snap(centre+side*.095)

        def layer(k):
            return face+(k-1)*u if side > 0 else face-k*u
        boxes.append((gx-.29, gy-.595, layer(1), .58, 1.19, u, pal.plain(rim)))
        boxes.append((gx-.27, gy-.575, layer(2), .54, 1.15, u, pal.plain(bg)))
        for i, ch in enumerate(words):
            cy = gy+.595-(16+160*(i+.5)/n)/192*1.19
            boxes.append((gx-size/2, cy-size/2, layer(3), size, size, u, pal.letter(ch, fg, bg)))
    return boxes


def board_sign(pal, x, y, z, w, angle, title):
    """横匾按真实朝向逐列排开；斜向的匾额每列各自贴着原板面，字与底同深。"""
    bg, rim, fg = '462c1e', 'c4a36a', 'ffe7ad'
    a = math.radians(angle)
    text = (-math.cos(a), math.sin(a))
    normal = (-math.sin(a), -math.cos(a))
    gx, gy, gz = 91-x, y+LIFT, 315-z
    u, height, n = 1/UNIT, w/4, len(title)
    char = 50/384*w*min(1, 361/(50*n))
    margin = (w-n*char)/2
    k = max(1, math.ceil(margin/char))
    columns = [(-w/2+(j+.5)*margin/k, margin/k, None) for j in range(k)]
    columns += [((i+.5-n/2)*char, char, ch) for i, ch in enumerate(title)]
    columns += [(w/2-margin+(j+.5)*margin/k, margin/k, None) for j in range(k)]
    thin_z = abs(normal[1]) >= abs(normal[0])
    boxes = []

    def slab(cx, cz, width, y0, h, layer, mat):
        if thin_z:
            boxes.append((cx-width/2, y0, snap(cz)+(layer-.5)*u, width, h, u, mat))
        else:
            boxes.append((snap(cx)+(layer-.5)*u, y0, cz-width/2, u, h, width, mat))
    for t, width, ch in columns:
        cx, cz = gx+text[0]*t, gz+text[1]*t
        slab(cx, cz, width, gy-height/2, height, 0, pal.plain(rim))
        for side in (1, -1):
            slab(cx, cz, width, gy-height/2+1.5*u, height-3*u, side, pal.plain(bg))
            if ch:
                slab(cx, cz, char*.92, gy-char*.46, char*.92, 2*side, pal.letter(ch, fg, bg))
    return boxes


def paving(market, names):
    """每列取最上层的街面盒定铺装；只在街区范围内取值。"""
    top = {}
    for row in market['boxes']:
        x, y, z, w, h, d, m = row[:7]
        kind = PAVING.get(names[m])
        if not kind:
            continue
        gx, _, gz, *_ = game_box(x, y, z, w, h, d)
        for u in range(math.floor(gx), math.ceil(gx+w)):
            for v in range(math.floor(gz), math.ceil(gz+d)):
                if not (gx <= u+.5 <= gx+w and gz <= v+.5 <= gz+d) or not inside(MARKET, u+.5, v+.5):
                    continue
                if (u, v) not in top or y+h > top[u, v][0]:
                    top[u, v] = (y+h, kind)
    return np.array([(u, v, k) for (u, v), (_, k) in sorted(top.items())], np.uint16)


def build(source):
    market = json.loads((source/'market.json').read_text())
    retail = json.loads((source/'street-retail.json').read_text())
    atlas = np.asarray(Image.open(source/'atlas.png').convert('RGB'))
    names = {v: k for k, v in market['materials'].items()}
    pal = Palette(market['materials'], atlas)
    walkers, base_rows = split_people(market['boxes'], names)
    keepers, shop_rows = retail_people(retail['boxes'], names)
    dropped = Counter()
    boxes = []
    for row in base_rows+shop_rows:
        name = names[row[6]]
        part = bridge_part(row, name)
        if name in TERRAIN and not part:
            dropped['terrain'] += 1
            continue
        for x, y, z, w, h, d, m in footprint(row):
            box = game_box(x, y, z, w, h, d)
            if part:
                box = (box[0]+BRIDGE_SHIFT[0], box[1], box[2]+BRIDGE_SHIFT[1], w, h, d)
            cx, cz = box[0]+w/2, box[2]+d/2
            if not inside(MARKET, cx, cz) and not any(inside(bounds, cx, cz) for bounds in NORTH_FRONTAGE_DETAILS):
                dropped['outside'] += 1
                continue
            if inside(STABLE, cx, cz):
                dropped['stable'] += 1
                continue
            boxes.append((*box, m))
    for x, y, z, words in market['signs']:
        if inside(MARKET, 91-x, 315-z):
            boxes.extend(vertical_sign(pal, x, y, z, words))
    for key, x, y, z, w, angle in retail['signs']:
        if inside(MARKET, 91-x, 315-z) and not inside(STABLE, 91-x, 315-z):
            boxes.extend(board_sign(pal, x, y, z, w, angle, retail['shops'][key]['name']))
    details = np.array([(*units(b[:6]), b[6]) for b in boxes], np.int64)
    if details.min() < 0 or details.max() > 65535:
        raise ValueError('街坊盒子超出 u16 范围')
    cast, parts = [], []
    people = [market_actor(rows, names) for rows in walkers]+[shop_actor(rows, names) for rows in keepers]
    for head, body, role in people:
        x, z = head[0]/UNIT, head[2]/UNIT
        if not inside(MARKET, x, z) or inside(STABLE, x, z):
            continue
        cast.append([*head[:4], len(parts), len(body), role, head[4]])
        parts.extend(body)
    shops = sorted(k for k in retail['shops'] if k != 'stable')
    targets = [[91-retail['shops'][k]['target'][0], retail['shops'][k]['target'][1]+LIFT,
                315-retail['shops'][k]['target'][2]] for k in shops]
    # 预览镜头站在铺前看柜面，眼位已是城坐标。买家站位朝这一侧找。
    eyes = [[retail['shops'][k]['eye'][0], retail['shops'][k]['eye'][2]] for k in shops]
    pave = paving(market, names)
    print('details', len(details), 'materials', len(pal.names), 'actors', len(cast), 'parts', len(parts),
          'paving', len(pave), 'dropped', dict(dropped))
    return dict(details=details.astype(np.uint16), materials=np.array(pal.names),
                pixels=np.array(pal.pixels, np.uint8), flags=np.array(pal.flags, np.uint8),
                actors=np.array(cast, np.uint16),
                actors_parts=np.array(parts, np.int16), paving=pave,
                shops=np.array(shops), targets=np.array(targets, np.float32), eyes=np.array(eyes, np.float32))


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--source', type=Path, default=PREVIEW)
    p.add_argument('--out', type=Path, default=OUT)
    a = p.parse_args()
    np.savez_compressed(a.out, **build(a.source))
    print(a.out, a.out.stat().st_size)


if __name__ == '__main__':
    main()
