"""东荒折街按 12-07 体素预览落成 1/64 细木作，柜面、买家站位和街面铺装随之确定。

盒子、人物和匾额由 market_preview.py 预先换到城坐标。这里只做与施工格相关的事：
按预览铺地，从预览柜面中心认出交易格与买家站位，再交给 street_details.install 打包。
"""
from collections import defaultdict
import math

import numpy as np

from .street_details import UNIT, exempt, install
from . import gate_fittings
from .terrain import market_field

FIELD = market_field('donghuang')
# 预览街面贴图着色后与原有暖色方石砖最接近（均色 152,142,127 对 157,149,131）。
PAVING = {1:'yuanxian:manor_town_warm_setts', 2:'minecraft:gravel', 3:'minecraft:coarse_dirt'}
# 溪畔散放的草药、果蔬和筐篓不算落地构件。
LOOSE = ('herb', 'berry', 'grain', 'basket', 'leaf', 'leaf2', 'grass')
# 游戏原有溪岸：灰石板砌墙，顶面暖色方石砖。
BANK = 'yuanxian:manor_town_grey_flagstone'
# 拱桥桥面石板沿用预览街面贴图。
DECK = 'street'
WATER = 'minecraft:water'
WATER_STATE = 'minecraft:water[level=0]'
PLANTS = ('minecraft:short_grass', 'minecraft:tall_grass', 'minecraft:fern', 'minecraft:dandelion', 'minecraft:poppy')
# 柜格只取预览柜面中心附近两层；超出这个水平距离的是货架或铺内陈设。
COUNTER_REACH = 1.45


def occupied(field):
    """预览盒子触及的施工格。"""
    cells = set()
    for x, y, z, width, height, depth, _ in field['details'].tolist():
        for a in range(x//UNIT, (x+width-1)//UNIT+1):
            for b in range(y//UNIT, (y+height-1)//UNIT+1):
                for c in range(z//UNIT, (z+depth-1)//UNIT+1):
                    cells.add((a, b, c))
    return cells


def pave(w, field, feet, skip):
    """预览街面、巷道与粗土只铺在与街市同高的地面格上，溪水与既有方块不动。拱桥两头由 bridge() 铺。"""
    stable = next(row['bounds'] for row in w.city['market'] if row['id'] == 'stable')
    a, b, A, B = stable
    count = 0
    for x, z, kind in field['paving'].tolist():
        if a <= x < A and b <= z < B or w.ground[z, x] != feet-1 or (x, z) in skip:
            continue
        if water(w, w.blocks[feet-1, z, x]):
            continue
        w.set(x, feet-1, z, PAVING[kind])
        above = w.blocks[feet, z, x]
        if above and w.states[above].split('[')[0] in PLANTS:
            w.blocks[feet, z, x] = 0
        count += 1
    return count


def water(w, code):
    # 只认水方块本身；台阶、门等状态名里的 waterlogged 不算。
    return bool(code) and w.states[code].split('[')[0] == WATER


def wet(w, x, z, feet):
    """脚下一格低于街面且没有桥板等实体时，这一列落在溪水或低地上。"""
    top = w.blocks[feet-1, z, x]
    return w.ground[z, x] < feet-1 and (not top or water(w, top))


def quay(w, x, z, feet):
    """照原溪岸砌一列灰石板驳岸，顶面与街面同铺暖色方石。"""
    w.blocks[int(w.ground[z, x])+1:feet-1, z, x] = w.code(BANK)
    w.blocks[feet-1, z, x] = w.code(PAVING[1])
    w.blocks[feet:feet+3, z, x] = 0
    w.ground[z, x] = feet-1


def bridge(w, field, feet):
    """预览拱桥落在三驿主街原来高起一格的过溪石堤上。桥面石板低于街面的引桥几排砌实；
    其余几排拆掉石堤、补回溪水，让桥身凌空。返回桥面各列顶高（1/64 格）、桥占的列、砌与拆的列数。"""
    details = field['details']
    names = field['materials'].tolist()
    decks, low = {}, set()
    for x, y, z, width, height, depth, m in details.tolist():
        if names[m] != DECK:
            continue
        for a in range(x//UNIT, (x+width-1)//UNIT+1):
            for c in range(z//UNIT, (z+depth-1)//UNIT+1):
                decks[a, c] = max(decks.get((a, c), 0), y+height)
                if y < feet*UNIT:
                    low.add(c)
    xs = [a for a, _ in decks]
    zs = [c for _, c in decks]
    # 两侧边石、砖缘、石栏和桥墩各占桥面外的一列。
    west, east = min(xs)-1, max(xs)+1
    span = {(x, z) for x in range(west, east+1) for z in range(min(zs), max(zs)+1)}
    filled = cleared = 0
    for x, z in sorted(span):
        if z in low:
            if wet(w, x, z, feet):
                quay(w, x, z, feet)
                filled += 1
            continue
        # 溪面取桥外两侧同一排的水位。
        level = max((y for a in (west-1, east+1) for y in range(feet) if water(w, w.blocks[y, z, a])), default=None)
        if level is None:
            raise ValueError(('拱桥下找不到溪水', x, z))
        bottom = int(w.ground[z, x])+1
        w.blocks[bottom:level+1, z, x] = w.code(WATER_STATE)
        w.blocks[level+1:feet+1, z, x] = 0
        cleared += 1
    return decks, span, filled, cleared


def shore(w, field, feet, skip):
    """预览把溪画成东西向的直流，游戏里的溪斜穿街西。落地构件压到水面的列，照原溪岸砌灰石板驳岸；
    整件都在水面、又贴着水面的溪石、草药与箱凳不落地。高处的檐口和灯串照旧悬空。"""
    details = field['details']
    names = field['materials'].tolist()
    contact = set()
    level = feet*UNIT+UNIT//4
    for x, y, z, width, height, depth, m in details.tolist():
        # 立柱、墙身与砖台基都从街面以下起：跨过街面、且高过近一格或铺满一格见方的才算落地构件。
        # 拱桥桥面另由 bridge() 处理。
        if names[m] in LOOSE or names[m] == DECK or not y <= level <= y+height:
            continue
        if height >= UNIT*9//10 or width*depth >= UNIT*UNIT:
            for a in range(x//UNIT, (x+width-1)//UNIT+1):
                for c in range(z//UNIT, (z+depth-1)//UNIT+1):
                    contact.add((a, c))
    filled = 0
    for x, z in sorted(contact-skip):
        if wet(w, x, z, feet):
            quay(w, x, z, feet)
            filled += 1
    keep = np.ones(len(details), bool)
    for i, (x, y, z, width, height, depth, _) in enumerate(details.tolist()):
        if y+height > (feet+1)*UNIT+UNIT//2:
            continue
        columns = [(a, c) for a in range(x//UNIT, (x+width-1)//UNIT+1) for c in range(z//UNIT, (z+depth-1)//UNIT+1)]
        # 拱桥凌空的桥面、桥墩本来就在水上。
        if all(wet(w, a, c, feet) and (a, c) not in skip for a, c in columns):
            keep[i] = False
    field['details'] = details[keep]
    return filled, int((~keep).sum())


def counters(w, field, floors, wanted=None):
    """每家铺子：离预览柜面中心最近的细木作格为柜台，相邻几格同属一铺；买家站在眼位一侧的空地上。

    floors 是全街同一脚底高度，或按铺名给出各铺脚底；wanted 只为这些铺子找柜台和买家，
    其余铺子仍参与就近归属，免得相邻柜身被别家占去。
    """
    cells = occupied(field)
    blocked = exempt(w)
    keys = field['shops'].tolist()
    feet_of = floors if isinstance(floors, dict) else dict.fromkeys(keys, floors)
    centres = {k: t for k, t in zip(keys, field['targets'].tolist())}
    eyes = {k: e for k, e in zip(keys, field['eyes'].tolist())}
    levels = {f+dy for f in feet_of.values() for dy in (0, 1)}
    owner = {}
    for p in cells:
        x, y, z = p
        if y not in levels or blocked[y, z, x]:
            continue
        best = min(centres, key=lambda k: math.hypot(x+.5-centres[k][0], z+.5-centres[k][2]))
        if y in (feet_of[best], feet_of[best]+1) and math.hypot(x+.5-centres[best][0], z+.5-centres[best][2]) <= COUNTER_REACH:
            owner[p] = best
    result = {}
    for key in (keys if wanted is None else wanted):
        own = [p for p, k in owner.items() if k == key]
        if not own:
            continue
        feet = feet_of[key]
        tx, ty, tz = centres[key]
        counter = min(own, key=lambda p: (p[0]+.5-tx)**2+(p[1]+.5-ty)**2+(p[2]+.5-tz)**2)
        ex, ez = eyes[key]
        look = math.atan2(ez-tz, ex-tx)
        best = None
        for x in range(math.floor(tx)-3, math.floor(tx)+4):
            for z in range(math.floor(tz)-3, math.floor(tz)+4):
                distance = math.hypot(x+.5-tx, z+.5-tz)
                if not .8 <= distance <= 2.8 or w.ground[z, x] != feet-1:
                    continue
                if w.blocks[feet:feet+2, z, x].any():
                    continue
                if any((x, y, z) in cells for y in (feet, feet+1)):
                    continue
                turn = abs((math.atan2(z+.5-tz, x+.5-tx)-look+math.pi) % (2*math.pi)-math.pi)
                score = distance+2*turn
                if best is None or score < best[0]:
                    best = (score, [x, feet, z])
        if best is None:
            raise ValueError(('预览柜前没有买家站位', key))
        result[key] = (counter, own, best[1])
    return result


def open_counters(w, shops):
    """shops 依次为 (铺子行, counters() 的结果)，编号从 1 起，与 install 的柜台标签同序。

    写入铺子行的柜台、买家站位和朝向，为每铺加一个摊主岗位，返回柜身格到编号的交易表。
    """
    block = 'yuanxian:capital_street_'+w.city['region_id']
    targets = {}
    for i, (row, (counter, own, buyer)) in enumerate(shops, 1):
        for p in own:
            targets[p] = i
        xs = [p[0] for p in own]
        zs = [p[2] for p in own]
        dx, dz = buyer[0]-counter[0], buyer[2]-counter[2]
        facing = ('east' if dx > 0 else 'west') if abs(dx) >= abs(dz) else ('south' if dz > 0 else 'north')
        row.update(counter=list(counter), position=buyer, facing=facing,
                   bounds=[min(xs), min(zs), max(xs)+1, max(zs)+1])
        w.city['life']['places'].append(dict(id=f'street_{i:02}', kind='market', building_id=f'street_{i:02}',
            pos=buyer, block_pos=list(counter), block=block, capacity=1))
    return targets


def dress(w, cfg, out):
    city = w.city
    feet = 7+cfg['lift']+1
    # 东荒没有街坊步道表；门前台阶由原生建筑自带。
    w.walkways = getattr(w, 'walkways', {})
    with np.load(FIELD, allow_pickle=False) as data:
        field = {k: data[k] for k in data.files}
    decks, span, abutment, opened = bridge(w, field, feet)
    # 主街从拱桥中线过溪：这几列的桥面就是路面，道路净空与步行检查都以桥面为准。
    w.decks = decks
    banked, dropped = shore(w, field, feet, span)
    paved = pave(w, field, feet, span)
    found = counters(w, field, feet)
    shops = [row for row in city['market'] if row['id'] != 'stable']
    missing = [row['id'] for row in shops if row['id'] not in found]
    if missing:
        raise ValueError(('预览里找不到这些铺子的柜面', missing))
    targets = open_counters(w, [(row, found[row['id']]) for row in shops])
    gate_fittings.hang(w, field)
    install(w, field, targets, out)
    city['coverage']['streetscape'].update(paved=paved, banked=banked, abutment=abutment,
                                           arch_opened=opened, deck=len(decks), dropped_on_water=dropped)
