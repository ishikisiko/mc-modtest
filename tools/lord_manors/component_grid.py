"""七府切格前统一大件尺寸。只移动安全的面，保留细线脚和原构件之间的承托关系。"""
from collections import defaultdict
from itertools import product
import json
from pathlib import Path

from .construction import bounds, box_at, overlap, prepare

RULES = Path("blueprints/lord_manors/component_grid.json")


def contacts(source):
    """列出存在面接触或体积重叠的构件对。一个构件跨多个桶时只比较一次。"""
    buckets = defaultdict(list)
    width = 32
    for i, box in enumerate(source):
        spans = [range(box[k] // width, box[k+3] // width + 1) for k in range(3)]
        seen = set()
        for cell in product(*spans):
            for j in buckets[cell]:
                if j not in seen:
                    seen.add(j)
                    gaps = overlap(box, source[j])
                    if min(gaps) >= 0 and sum(v > 0 for v in gaps) >= 2:
                        yield i, j, gaps
            buckets[cell].append(i)


def align(box, grid):
    result = list(box)
    step = grid['step']
    for k in range(3):
        low, high = box[k], box[k+3]
        start = (low + step//2) // step * step
        end = (high + step//2) // step * step
        if high-low <= grid['thin']:
            # 窗棂、收边等薄件与最近的齐平面一起移动，不拉宽或压扁。
            offset = min((start-low, end-high), key=abs)
            start, end = low+offset, high+offset
        if start//16 < low//16 or (end-1)//16 > (high-1)//16:
            continue
        if abs((end-start)-(high-low)) <= (high-low)*grid['max_resize_fraction']:
            result[k], result[k+3] = start, end
    return result


def windows(boxes, source, target, pairs, config):
    """窗玻璃、棂条、窗台整组平移。墙上开口上下的砌块跟随同一条缝。"""
    adjacent = defaultdict(list)
    for i, j, _ in pairs:
        adjacent[i].append(j)
        adjacent[j].append(i)
    groups, edges = {}, {}
    step = config['step']
    for i, box in enumerate(boxes):
        if box[6] != 'window':
            continue
        b = source[i]
        axis = 2 if b[3]-b[0] < b[5]-b[2] else 0
        center = (b[axis] + b[axis+3]) // 2
        shift = (center + step//2) // step * step - center
        members = [i] + [j for j in adjacent[i] if boxes[j][7] == config['frame']
                         or (boxes[j][6] == config['sill'] and boxes[j][8] == 'detail')]
        for j in members:
            groups[j] = members
            target[j][axis] += shift
            target[j][axis+3] += shift
        for edge in (b[axis], b[axis+3]):
            edges[box[7], axis, edge] = shift
    for i, box in enumerate(boxes):
        if box[6] in config['walls'] and box[8] == 'body':
            for k in (0, 2, 3, 5):
                target[i][k] += edges.get((box[7], k % 3, source[i][k]), 0)
    return groups


def constrain(source, target, pairs, groups):
    """任何承点将要脱开时，仅让该轴退回原位置。每轮至少恢复一个坐标，直至全部接实。"""
    changed = True
    while changed:
        changed = False
        for i, j, before in pairs:
            after = overlap(target[i], target[j])
            if min(after) >= 0 and sum(v > 0 for v in after) >= 2:
                continue
            for k, (a, b) in enumerate(zip(before, after)):
                if b > 0 or a == b:
                    continue
                for index in (i, j):
                    for member in groups.get(index, (index,)):
                        target[member][k] = source[member][k]
                        target[member][k+3] = source[member][k+3]
                changed = True


def standardize(scene, city_rules, rules, config, root):
    grid = json.loads((root / RULES).read_bytes())
    city = grid['cities'].get(scene['identity']['city'], {})
    fixed_layers = set(grid['fixed_layers']) | set(city.get('fixed_layers', []))
    boxes = scene['boxes']
    source = [bounds(b) for b in boxes]
    _, construction = prepare(scene, city_rules, rules)
    fixed = {row['mount'] for row in construction['title_boards']}
    fixed.update(row['anchor'] for row in construction['hanging_panels'])
    target = []
    for index, box in enumerate(boxes):
        role, owner, layer = box[6:9]
        if (index in fixed or role in config['engraved_roles'] or owner in grid['fixed_owners']
                or layer in fixed_layers or (layer == 'detail' and owner in city.get('keep_details', []))):
            target.append(list(source[index]))
            continue
        target.append(align(source[index], grid))
    pairs = list(contacts(source))
    groups = windows(boxes, source, target, pairs, city['windows']) if 'windows' in city else {}
    constrain(source, target, pairs, groups)
    if any(b[k] >= b[k+3] for b in target for k in range(3)):
        raise ValueError('构件对齐后出现零厚度或反向体积')
    result = dict(scene, boxes=[box_at(q, *b[6:9]) for b, q in zip(boxes, target)])
    # 屋面收口和匾额承托依照调整后的真实端点重算并校验。
    return prepare(result, city_rules, rules)
