"""从固定构件组合战斗路线。节点与守敌的身份保留，远征进度按原 ID 结算。"""

from copy import deepcopy
from itertools import product


def _one(items, key, value):
    hits = [item for item in items if item[key] == value]
    if len(hits) != 1:
        raise ValueError(f'布局选择器必须唯一：{key}={value}，实际匹配 {len(hits)} 处')
    return hits[0]


def _apply(spec, module):
    for section, field in (
        ('nodes', 'id'),
        ('structures', 'name'),
        ('cameras', 'name'),
        ('rooms', 'id'),
        ('platforms', 'id'),
        ('pools', 'id'),
        ('valleys', 'id'),
    ):
        if section not in module and 'add_' + section not in module:
            continue
        source = (
            spec if section in ('nodes', 'structures', 'cameras') else spec['terrain']
        )
        items = source[section]
        for name, changes in module.get(section, {}).items():
            _one(items, field, name).update(changes)
        items.extend(module.get('add_' + section, []))

    # 先按原接缝查找，允许在同一模块内更换多条边的终点。
    edges = {(item['a'], item['b']): item for item in spec['edges']}
    if len(edges) != len(spec['edges']):
        raise ValueError('重复的路线起止点')
    for key, values in module.get('edges', {}).items():
        a, b = key.split('/')
        edges[a, b].update(values)
    spec['edges'].extend(module.get('add_edges', []))

    for group, changes in module.get('encounters', {}).items():
        encounter = _one(spec['encounters'], 'id', group)
        encounter['name'] = changes.get('name', encounter['name'])
        for actor, point in zip(encounter['actors'], changes['positions'], strict=True):
            actor['pos'] = point


def combinations(source, slots):
    used = set()
    for flags in product((False, True), repeat=len(slots)):
        spec = deepcopy(source)
        labels, keys = [], []
        for enabled, module in zip(flags, slots):
            labels.append(module['label' if enabled else 'default'])
            if enabled:
                _apply(spec, deepcopy(module))
                keys.append(module['id'])
        layout = '+'.join(keys) or 'base'
        if layout in used:
            raise ValueError(f'重复布局：{layout}')
        used.add(layout)
        spec['layout'] = layout
        spec['layout_name'] = '，'.join(labels)
        spec['exit_name'] = labels[-1]
        yield spec
