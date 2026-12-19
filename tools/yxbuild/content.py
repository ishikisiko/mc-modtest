"""按游戏读取端划分逻辑文件。每个压缩任务只接收自己那份稳定的作者与字节清单。"""
from __future__ import annotations

import argparse
from pathlib import Path
import shutil
import tempfile
import zipfile
import zlib

from tools.runtime_resources.archive import Archive, deflate, deflate_store
from tools.runtime_resources.pack import CONFIG, ResourceFiles, bank_sizes, pack
from .catalog import RES, ROOT
from .files import digest, files, load, publishing, write
from .guidebook import entries as guide_entries
from .resources import resource_layers

SHARED = ('world', 'rules')
CLIENT = ('blocks', 'art', 'combat', 'guide')
PARTS = ('core', *SHARED, *CLIENT)
MARKER = 'META-INF/yuanxian-split.json'
GUIDE = 'assets/yuanxian/guides/yuanxian/cultivation/'
ASSETS = 'assets/yuanxian/'
DATA = 'data/yuanxian/'
# 注册、碰撞和启动时用到的定义仍随核心提供。方块掉落不得依赖客户端模型。
CORE_DATA = {
    'sect_blueprints/court_components.json.gz', 'housing/details.json', 'lord_manors/catalog.json',
    'dungeon/components/catalog.json', 'story/first_crafts.json', 'expedition/rules.json',
    'regiongen/settlement_board.json', 'worldplan/atlas_city_travel.json',
}
WORLD = ('capitals/', 'dungeon/', 'expedition/', 'housing/', 'lord_manors/', 'regiongen/',
         'sect_blueprints/', 'structure/', 'town_maps/', 'worldplan/', 'worldgen/', 'dimension/',
         'dimension_type/', 'capital_landmark/')
RULES = ('recipe/', 'advancement/', 'tags/', 'loot_table/', 'function/', 'yuanxian/', 'story/',
         'world_sim/', 'qi/', 'tribulation/', 'flying_sword/', 'enchantment/', 'loot_modifiers/', 'neoforge/')
CRAFTING = {'alchemy/rules.json', 'forging/rules.json', 'forging/workshop.json', 'kitchen/rules.json'}
COMBAT = ('realm_art_fx/', 'implement_fx/', 'player_animations/', 'combat/', 'flying_sword/',
          'particles/', 'textures/particle/')
BLOCKS = ('models/block/', 'blockstates/', 'textures/block/', 'textures/effect/capital_landmark/',
          'textures/effect/qianji/', 'capital_street/', 'capital_landmark/')


def part_for(path, block_ids):
    if path.startswith(DATA):
        key = path[len(DATA):]
        if key in CORE_DATA or key.startswith('loot_table/blocks/'):
            return 'core'
        if key.startswith(WORLD) or key == 'roads/prototype.json':
            return 'world'
        if key.startswith(RULES) or key in CRAFTING:
            return 'rules'
        return 'core'
    if path.startswith(('data/c/', 'data/minecraft/', 'data/neoforge/')):
        return 'rules'
    if path.startswith('assets/minecraft/atlases/'):
        return 'blocks'
    if not path.startswith(ASSETS):
        return 'core'
    key = path[len(ASSETS):]
    if key.startswith(('lang/', 'forging_array/', 'sword_qi/')) or key == 'npc/cultivator_variants.json':
        return 'core'
    if key.startswith(('guides/', 'guideme_guides/')):
        return 'guide'
    if key.startswith('textures/gui/town_map/'):
        return 'world'
    if key.startswith(COMBAT) or key == 'realm_art_poses.json':
        return 'combat'
    if key.startswith(BLOCKS) or (key.startswith('models/item/') and key[len('models/item/'):] in block_ids):
        return 'blocks'
    return 'art'


def partition(build):
    raw = build / 'yx/raw'
    inventory, authors = load(raw / 'inventory.json'), load(raw / 'owners.json')
    layers = resource_layers(build, inventory, authors)
    sizes = bank_sizes(ResourceFiles(layers), load(CONFIG))
    states = ASSETS + 'blockstates/'
    block_ids = {key[len(states):] for key in inventory if key.startswith(states)}
    parts = {name: dict(files={}, banks={}) for name in PARTS}
    for path, sha in inventory.items():
        part = part_for(path, block_ids)
        if part == 'guide' and authors[path] != 'static':
            raise ValueError('指南须经 guidebook 或静态指南目录发布：' + path)
        parts[part]['files'][path] = [authors[path], sha]
    for ident in sizes:
        if (states + ident + '.json' not in parts['blocks']['files']
                or ASSETS + 'models/item/' + ident + '.json' not in parts['blocks']['files']
                or DATA + 'loot_table/blocks/' + ident + '.json' not in parts['core']['files']):
            raise ValueError('构件组的状态、物品模型或掉落表缺失：' + ident)
    parts['blocks']['banks'] = sizes
    with publishing(build / 'yx/content/inputs') as out:
        for name, part in parts.items():
            write(out / (name + '.json'), part)


def archive(target, entries, method=zipfile.ZIP_DEFLATED, *, cache_path=None):
    """固定顺序和时间戳。先逐项回读，完成后才替换上次可用的文件。"""
    level = load(CONFIG)['compression_level']
    target.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=target.parent) as temp:
        path = Path(temp) / target.name
        hashes = {}
        with deflate_store(cache_path, level) as store, Archive(path, 'w') as dest:
            for name, file in sorted(entries, key=lambda entry: entry[0]):
                if name in hashes:
                    raise ValueError('重复归档路径：' + name)
                data = file if isinstance(file, bytes) else file.read_bytes()
                hashes[name] = digest(data)
                entry = zipfile.ZipInfo(name)
                if not cache_path or method != zipfile.ZIP_DEFLATED:
                    dest.writestr(entry, data, compress_type=method, compresslevel=level)
                    continue
                entry.file_size = len(data)
                entry.CRC = zlib.crc32(data)
                entry.external_attr = 0o600 << 16  # 与 ZipFile.writestr 的文件默认权限一致
                compressed = store.reuse('deflate', bytes.fromhex(hashes[name]), lambda: deflate(data, level))
                dest.write_deflated(entry, compressed)
        with zipfile.ZipFile(path) as check:
            if {info.filename: digest(check.read(info)) for info in check.infolist()} != hashes:
                raise ValueError('归档回读不一致：' + str(target))
        path.replace(target)
        if cache_path:
            print(f'{target.name}：核对 {len(hashes)} 个条目，复用 {store.hits["deflate"]} 次压缩')


def build_guide(build):
    # 指南入口由源码提供，文字和插图来自 yxGuidebook。冷构建也不需要任何城市或模型。
    guide = build / 'yx/guidebook'
    entries = [(GUIDE + path.relative_to(guide).as_posix(), path) for path in files(guide)]
    with publishing(build / 'yx/content/guide') as out:
        for prefix in (ASSETS + 'guideme_guides/', ASSETS + 'guides/'):
            for name, data in guide_entries(ROOT / RES / prefix):
                entries.append((prefix + name, data))
        archive(out / 'guide.zip', entries)


def build_part(build, name, reference, cache, budget, verify_all):
    if name == 'guide':
        return build_guide(build)
    root = build / 'yx/content'
    spec = load(root / 'inputs' / (name + '.json'))
    expected = {path: value[1] for path, value in spec['files'].items()}
    owners = {path: value[0] for path, value in spec['files'].items()}
    layers = resource_layers(build, expected, owners)
    with publishing(root / name) as out:
        resources = out / 'resources'
        report = pack(build / 'yx/raw', layers=layers, output=resources, cache_path=cache,
                      reference_jar=reference, verify_all=verify_all, cache_bytes=budget, split_banks=spec['banks'])
        if name == 'core':
            write(resources / MARKER, dict(schema=1))
        else:
            paths = [(path.relative_to(resources).as_posix(), path) for path in files(resources)
                     if report['logical_files'] or path.parent != resources / 'yuanxian_packed']
            archive(out / (name + '.zip'), paths, cache_path=cache.with_name('deflate.sqlite') if cache else None)
            # 中间树不进入输出和 Gradle 缓存。
            shutil.rmtree(resources)
        write(out / 'packing.json', report)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('build', type=Path)
    parser.add_argument('action', choices=('plan', *PARTS))
    parser.add_argument('--jzlib', type=Path)
    parser.add_argument('--cache', type=Path)
    parser.add_argument('--cache-mib', type=int, default=1024)
    parser.add_argument('--verify-all', action='store_true')
    args = parser.parse_args()
    if args.action == 'plan':
        partition(args.build)
    else:
        build_part(args.build, args.action, args.jzlib, args.cache, args.cache_mib << 20, args.verify_all)
