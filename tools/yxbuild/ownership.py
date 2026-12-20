"""已跟踪产物的归属。大批次按生成器独占的目录或前缀登记，其余为同步时的精确路径。"""
from __future__ import annotations

from collections import defaultdict
import json
from pathlib import Path

from tools.language_assets import language_text, load_language

from .catalog import ASSET, DATA, FRAGMENTS
from .files import load
from .stage import tracked_name

REGISTRY = Path(__file__).with_name('managed.json')
BANKS = (ASSET + 'models/block/', ASSET + 'models/item/', ASSET + 'blockstates/', DATA + 'loot_table/blocks/')
FAMILIES = {
    'lord_manors': [DATA + 'lord_manors/', DATA + 'structure/lord_manors/', DATA + 'recipe/manor_materials/',
                    DATA + 'advancement/recipes/manor_materials/', ASSET + 'textures/block/lord_manors/',
                    *[folder + 'manor_' for folder in BANKS]],
    'qianji': [DATA + 'qianji/components/', ASSET + 'textures/block/qianji/',
               *[folder + 'qianji_' for folder in BANKS]],
    'qianji_atmosphere': [ASSET + 'textures/effect/qianji/'],
    'street_furniture': [ASSET + 'models/block/street_furniture/', ASSET + 'textures/block/street_furniture/'],
    'workstation': [ASSET + 'textures/gui/sprites/workstation/'],
    'encounters': [ASSET + 'models/block/courtyard/', ASSET + 'textures/block/courtyard/',
                   *[folder + 'courtyard_' for folder in BANKS]],
    'structures': [DATA + 'function/gallery/', DATA + 'function/place/', DATA + 'settlement_meta/'],
}
LANG_KEYS = {
    'encounters': ('block.yuanxian.courtyard_', 'variant.yuanxian.courtyard_',
                   'tooltip.yuanxian.courtyard.', 'screen.yuanxian.courtyard.'),
    'lord_manors': ('block.yuanxian.manor_', 'manor_part.yuanxian.', 'manor_material.yuanxian.',
                    'tooltip.yuanxian.manor_', 'config.jade.plugin_yuanxian.manor_'),
    'qianji': ('block.yuanxian.qianji_',),
    'housing': ('block.yuanxian.housing_details_',),
}


def entries(owner, result, manifest):
    """保留旧文件的清理依据，不保存原字节、机器路径或生成时间。"""
    files = defaultdict(list)
    shared = {}
    families = tuple(FAMILIES.get(owner, ()))
    for relative in manifest['tracked']:
        path = tracked_name(relative)
        if relative.startswith('fragments/'):
            if owner in FRAGMENTS:
                value = load(result / relative)
                if '/lang/' in path:
                    shared[path] = sorted(key for key in value if not key.startswith(LANG_KEYS.get(owner, ())))
                else:
                    shared[path] = value['values']
        elif not path.startswith(families):
            parent, _, filename = path.rpartition('/')
            files[parent].append(filename)
    return {'files': dict(files), 'shared': shared}


def registry_bytes(registry):
    # 每个目录一行，便于审核新增、删除与重命名。
    lines = ['{']
    for owner, data in sorted(registry.items()):
        lines.append(f'  "{owner}": {{')
        for kind in ('files', 'shared'):
            lines.append(f'    "{kind}": {{')
            fields = []
            for folder, values in sorted(data[kind].items()):
                fields.append('      ' + json.dumps(folder) + ': ' + json.dumps(values, ensure_ascii=False))
            if fields:
                lines.append(',\n'.join(fields))
            lines.append('    }' + (',' if kind == 'files' else ''))
        lines.append('  },')
    if len(lines) > 1:
        lines[-1] = '  }'
    return ('\n'.join([*lines, '}']) + '\n').encode()


def paths(owner, registry, source, *, indexed=None):
    data = registry.get(owner, {})
    for folder, names in data.get('files', {}).items():
        for name in names:
            yield (Path(folder) / name).as_posix()
    families = FAMILIES.get(owner, ())
    if indexed is not None:
        if families:
            yield from (name for name in indexed if name.startswith(tuple(families)))
        return
    for prefix in families:
        folder = source / prefix
        if prefix.endswith('/'):
            yield from (p.relative_to(source).as_posix() for p in folder.rglob('*') if p.is_file())
        else:
            for path in folder.parent.glob(folder.name + '*'):
                if path.is_file():
                    yield path.relative_to(source).as_posix()
                elif path.is_dir():
                    yield from (p.relative_to(source).as_posix() for p in path.rglob('*') if p.is_file())


def combine(path, original, contributions, registry):
    """检测重复归属；只移除对应作者已停止输出的键，不重排其他作者的条目。"""
    language = '/lang/' in path
    base = load_language(original) if language else json.loads(original)
    values = dict(base) if language else list(base['values'])
    claims = {}
    for owner, data in registry.items():
        for key in data['shared'].get(path, []):
            identity = json.dumps(key, sort_keys=True, ensure_ascii=False)
            other = claims.setdefault(identity, owner)
            if other != owner:
                raise ValueError(f'{path} 的 {identity} 同时归属 {other} 和 {owner}')
    for owner, delta in contributions.items():
        if not language and base.get('replace', False) != delta.get('replace', False):
            raise ValueError(f'{owner} 与 {path} 的 replace 不一致')
        previous = registry.get(owner, {}).get('shared', {}).get(path, [])
        if language:
            prefix = LANG_KEYS.get(owner, ())
            previous = [*previous, *(key for key in base if key.startswith(prefix))]
        added = list(delta) if language else delta['values']
        for key in [*previous, *added]:
            identity = json.dumps(key, sort_keys=True, ensure_ascii=False)
            other = claims.setdefault(identity, owner)
            if language:
                other = next((name for name, prefixes in LANG_KEYS.items() if key.startswith(prefixes)), other)
            if other != owner:
                raise ValueError(f'{path} 的 {identity} 同时归属 {other} 和 {owner}')
        if language:
            for key in previous:
                if key not in delta:
                    values.pop(key, None)
            values.update(delta)
        else:
            values = [v for v in values if v not in previous or v in added]
            for value in added:
                if value not in values:
                    values.append(value)
    if language:
        return language_text(base, values)
    if values == base['values']:
        return original
    return json.dumps({**base, 'values': values}, ensure_ascii=False, indent=2) + '\n'
