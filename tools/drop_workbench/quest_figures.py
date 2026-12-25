"""为任务书的多方块与设备任务离线生成立体示意图。

复用指南里的 .nbt 蓝图，并为管线、乾坤阵、工坊设备和傀儡接口拼出小型方块组合。
输出的 PNG 供游戏内 FTB Quests 直接引用，工作台网页共用同一份场景定义渲染高清图。
"""
from __future__ import annotations

import argparse
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory

from tools.drop_workbench.item_render import Renderer, Resources

ROOT = Path(__file__).resolve().parents[2]
CACHE = Path.home() / '.gradle/caches/neoformruntime'
ASSEMBLIES = 'guidebook/getting_started/assemblies'
QUEST_TEXTURES = 'src/main/resources/assets/yuanxian/textures/gui/quest'

# 已有指南 NBT 蓝图的多方块
NBT_FIGURES = (
    'alchemy_bronze',
    'alchemy_return_flame',
    'alchemy_condensing',
    'forging_base',
    'forging_condensed',
    'forging_stellar',
    'talisman_1',
    'gathering_low',
    'production_low',
    'production_high',
    'production_mine',
    'space',
)


def _scene(entries):
    """把 [(x, y, z, block_id, props_dict), ...] 转成 (palette, blocks)。"""
    palette, index, blocks = [], {}, []
    for x, y, z, name, props in entries:
        key = (name, tuple(sorted(props.items())))
        if key not in index:
            index[key] = len(palette)
            item = {'Name': name}
            if props:
                item['Properties'] = dict(props)
            palette.append(item)
        blocks.append(((x, y, z), index[key]))
    return palette, blocks


def _pipe(x, y, z, *openings):
    props = {d: 'true' if d in openings else 'false'
             for d in ('north', 'south', 'east', 'west', 'up', 'down')}
    return (x, y, z, 'yuanxian:transport_pipe', props)


def _interface(x, y, z, facing, extracting, *openings):
    props = {d: 'true' if d in openings else 'false'
             for d in ('north', 'south', 'east', 'west', 'up', 'down')}
    props['facing'] = facing
    props['extracting'] = 'true' if extracting else 'false'
    return (x, y, z, 'yuanxian:logistics_interface', props)


def _custom_scenes():
    # 1. 本地管线：左木桶(出) -> 抽取接口 -> 传输管×3 -> 存放接口 -> 右木桶(入)
    logistics_line = _scene([
        (0, 0, 0, 'minecraft:barrel', {'facing': 'up', 'open': 'false'}),
        _interface(1, 0, 0, 'west', True, 'east'),
        _pipe(2, 0, 0, 'west', 'east'),
        _pipe(3, 0, 0, 'west', 'east'),
        _pipe(4, 0, 0, 'west', 'east'),
        _interface(5, 0, 0, 'east', False, 'west'),
        (6, 0, 0, 'minecraft:barrel', {'facing': 'up', 'open': 'false'}),
    ])

    # 2. 乾坤阵：1 段小型示意（3×3 地基 + 核心 + 四角廊柱与顶梁 + 预留架）
    qk = []
    for x in range(3):
        for z in range(3):
            qk.append((x, 0, z, 'yuanxian:qiankun_floor', {'form': '1'}))
    qk.append((1, 1, 1, 'yuanxian:qiankun_core', {'facing': 'north', 'formed': 'true'}))
    for x in (0, 2):
        for z in (0, 2):
            qk.append((x, 1, z, 'yuanxian:qiankun_column', {'form': '1'}))
            qk.append((x, 2, z, 'yuanxian:qiankun_column', {'form': '2'}))
            qk.append((x, 3, z, 'yuanxian:qiankun_beam', {'form': '3'}))
    qk.append((1, 3, 0, 'yuanxian:qiankun_beam', {'form': '1'}))
    qk.append((1, 3, 2, 'yuanxian:qiankun_beam', {'form': '1'}))
    qk.append((0, 3, 1, 'yuanxian:qiankun_beam', {'form': '2'}))
    qk.append((2, 3, 1, 'yuanxian:qiankun_beam', {'form': '2'}))
    qk.append((1, 1, 2, 'yuanxian:qiankun_socket', {'form': '1'}))
    qiankun_sample = _scene(qk)

    # 3. 工坊基础四机：锻轧机 + 筛磨机 + 萃炼釜(高2) + 浸镀槽(宽2)，正面朝前，背后接传输管
    workshop_four = _scene([
        (0, 0, 0, 'yuanxian:rolling_mill', {'facing': 'north', 'part': '0'}),
        (1, 0, 0, 'yuanxian:ore_grinder', {'facing': 'north', 'part': '0'}),
        (2, 0, 0, 'yuanxian:extraction_kettle', {'facing': 'north', 'part': '0'}),
        (2, 1, 0, 'yuanxian:extraction_kettle', {'facing': 'north', 'part': '1'}),
        (3, 0, 0, 'yuanxian:plating_bath', {'facing': 'north', 'part': '0'}),
        (4, 0, 0, 'yuanxian:plating_bath', {'facing': 'north', 'part': '1'}),
        _pipe(0, 0, 1, 'north', 'east'),
        _pipe(1, 0, 1, 'north', 'west', 'east'),
        _pipe(2, 0, 1, 'north', 'west', 'east'),
        _pipe(3, 0, 1, 'north', 'west'),
    ])

    # 4. 刻阵台（筑基工坊主机）
    workshop_etching = _scene([
        (0, 0, 0, 'minecraft:polished_deepslate', {}),
        (1, 0, 0, 'minecraft:polished_deepslate', {}),
        (2, 0, 0, 'minecraft:polished_deepslate', {}),
        (0, 1, 0, 'yuanxian:rolling_mill', {'facing': 'north', 'part': '0'}),
        (1, 1, 0, 'yuanxian:etching_table', {'facing': 'north', 'part': '0'}),
        (2, 1, 0, 'yuanxian:ore_grinder', {'facing': 'north', 'part': '0'}),
    ])

    # 5. 凝晶塔（金丹，高 3 格）
    workshop_crystal = _scene([
        (0, 0, 0, 'yuanxian:crystal_tower', {'facing': 'north', 'part': '0'}),
        (0, 1, 0, 'yuanxian:crystal_tower', {'facing': 'north', 'part': '1'}),
        (0, 2, 0, 'yuanxian:crystal_tower', {'facing': 'north', 'part': '2'}),
    ])

    # 6. 机关傀儡接口摆位：面对炉心(朝北)时，左手边(东侧)底座换成傀儡交互接口，旁放木桶
    golem_setup = _scene([
        (0, 0, 1, 'yuanxian:alchemy_array_casing', {}),
        (1, 0, 1, 'yuanxian:alchemy_array_casing', {}),
        (2, 0, 1, 'yuanxian:golem_socket', {'facing': 'north'}),
        (3, 0, 1, 'yuanxian:alchemy_array_casing', {}),
        (0, 1, 1, 'yuanxian:alchemy_array_casing', {}),
        (1, 1, 1, 'yuanxian:alchemy_array_controller', {'facing': 'north', 'formed': 'true'}),
        (2, 1, 1, 'yuanxian:alchemy_array_casing', {}),
        (3, 1, 1, 'yuanxian:alchemy_array_casing', {}),
        (0, 0, 0, 'minecraft:barrel', {'facing': 'up', 'open': 'false'}),
    ])

    return {
        'logistics_line': logistics_line,
        'qiankun_sample': qiankun_sample,
        'workshop_four': workshop_four,
        'workshop_etching': workshop_etching,
        'workshop_crystal': workshop_crystal,
        'golem_setup': golem_setup,
    }


CUSTOM_SCENES = _custom_scenes()
ALL_FIGURES = (*NBT_FIGURES, *CUSTOM_SCENES.keys())


def scene_source(root: Path, key: str):
    """供 quests.py 调用的场景输入：Path(.nbt) 或 ('palette', palette, blocks)。"""
    if key in CUSTOM_SCENES:
        palette, blocks = CUSTOM_SCENES[key]
        return ('palette', palette, blocks)
    path = root / ASSEMBLIES / f'{key}.nbt'
    if path.is_file():
        return path
    raise FileNotFoundError(f'找不到任务书立体示意图源：{key}')


def render_scene(renderer: Renderer, source, width: int):
    if isinstance(source, Path):
        return renderer.structure_file(source.read_bytes(), width)
    if isinstance(source, tuple) and source and source[0] == 'palette':
        _, palette, blocks = source
        return renderer.structure(palette, blocks, width)
    palette = [{'Name': name} for name, _ in source]
    blocks = [(tuple(int(float(x)) for x in pos.split()), i) for i, (_, pos) in enumerate(source)]
    return renderer.structure(palette, blocks, width)


def generate_pngs(root: Path, cache: Path, width: int = 384):
    """生成游戏内 FTB Quests 使用的 PNG 贴图，并返回每张图的像素尺寸。"""
    out = root / QUEST_TEXTURES
    out.mkdir(parents=True, exist_ok=True)
    client = cache / 'artifacts/minecraft_1.21.1_client.jar'
    sizes = {}
    with TemporaryDirectory(prefix='.quest-figures-') as temp:
        generated = Path(temp) / 'generated'
        for tool in ('logistics', 'kitchen'):
            subprocess.run([sys.executable, '-m', f'tools.{tool}.generate', '--out', generated], cwd=root, check=True)
        renderer = Renderer(Resources([root / 'src/main/resources', generated], client))
        for key in ALL_FIGURES:
            image = render_scene(renderer, scene_source(root, key), width)
            image.save(out / f'{key}.png', optimize=True)
            sizes[key] = image.size
    return sizes


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=ROOT)
    parser.add_argument('--cache', type=Path, default=CACHE)
    parser.add_argument('--width', type=int, default=384)
    args = parser.parse_args()
    sizes = generate_pngs(args.root.resolve(), args.cache, args.width)
    for key, (w, h) in sizes.items():
        # 按 FTB 任务面板常见宽度 180 缩放后的推荐高宽
        ftb_w = min(180, max(120, round(180 * min(1.0, w / max(h, 1)))))
        ftb_h = max(60, round(ftb_w * h / w))
        if ftb_h > 130:
            ftb_h = 130
            ftb_w = round(ftb_h * w / h)
        print(f'{key:22s} png={w:3d}x{h:<3d}  ftb={ftb_w:3d}x{ftb_h:<3d}')


if __name__ == '__main__':
    main()
