"""从固定构件组合战斗路线。节点与守敌的身份保留，远征进度按原 ID 结算。"""
from copy import deepcopy
from itertools import product


def _one(items, key, value):
    hits = [item for item in items if item[key] == value]
    if len(hits) != 1:
        raise ValueError(f'布局选择器必须唯一：{key}={value}，实际匹配 {len(hits)} 处')
    return hits[0]


def _apply(spec, module):
    nodes = spec['nodes']
    if 'swap' in module:
        first, second = module['swap']
        a, b = (_one(nodes, 'id', key) for key in (first, second))
        a['pos'], b['pos'] = b['pos'], a['pos']
        rename = {first: second, second: first}
        for edge in spec['edges']:
            for key in ('a', 'b'):
                edge[key] = rename.get(edge[key], edge[key])

    for section, field in (('nodes', 'id'), ('structures', 'name'), ('rooms', 'id')):
        if section not in module and 'add_' + section not in module:
            continue
        items = spec['terrain']['rooms'] if section == 'rooms' else spec[section]
        for name, changes in module.get(section, {}).items():
            _one(items, field, name).update(changes)
        items.extend(module.get('add_' + section, []))

    for key, values in module.get('edges', {}).items():
        a, b = key.split('/')
        _one([edge for edge in spec['edges'] if edge['a'] == a], 'b', b).update(values)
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
