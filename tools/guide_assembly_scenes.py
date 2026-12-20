"""从成型规则导出 GuideME 可旋转的实物阵图。"""
import json
from pathlib import Path

import json_to_nbt
from voxel_dump_to_structures import DEFAULT_DATA_VERSION, Structure, build_structure_nbt

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / 'src/main/resources/data/yuanxian'
OUT = ROOT / 'guidebook/getting_started/assemblies'


def load(name):
    return json.loads((DATA / (name + '.json')).read_text(encoding='utf-8'))


def write(name, cells):
    tag = build_structure_nbt(Structure(cells), DEFAULT_DATA_VERSION, 'yuanxian')
    json_to_nbt.write_gzipped_nbt(tag, str(OUT / (name + '.nbt')))


def furnaces():
    # South-facing core: positive blueprint Z runs behind the core.
    faces = {'front': 'south', 'back': 'north', 'right': 'east', 'left': 'west'}
    for tier, layout in load('alchemy/array')['layouts'].items():
        cells = {}
        for cell in layout['cells']:
            if cell['role'] != 'air':
                facing = faces[cell['face']]
                cells[-cell['x'], cell['y'], -cell['z']] = f"yuanxian:alchemy_array_{cell['role']}[facing={facing}]"
        write('alchemy_' + tier, cells)

    forging = load('forging/array')
    cells = {}
    levels = [('base', forging['cells'])]
    levels.extend((key, entry['parts']) for key, entry in forging['expansions'].items())
    for tier, parts in levels:
        for cell in parts:
            if cell['role'] != 'air':
                cells[-cell['x'], cell['y'], -cell['z']] = f"yuanxian:forging_array_{cell['role']}[facing=south]"
        write('forging_' + tier, cells)

    for tier, form in enumerate(load('talisman_array/layout')['tiers'], 1):
        cells = {}
        for x, y, z, part, *_ in form:
            state = 'yuanxian:talisman_array_' + part
            cells[x, y, z] = state + ('[facing=south]' if part == 'core' else '')
        write(f'talisman_{tier}', cells)


def gathering(tier, radius, parts):
    prefix = 'spirit_gathering' if tier == 'low' else tier + '_grade_gathering'
    cells = {(x, 0, z): 'minecraft:stone_bricks'
             for x in range(-radius, radius + 1) for z in range(-radius, radius + 1)}
    cells[0, 0, 0] = f'yuanxian:{prefix}_core[facing=south]'
    if not parts:
        for dx, dz, face in ((1, 0, 'west'), (-1, 0, 'east'), (0, -1, 'south'), (0, 1, 'north')):
            cells[dx * radius, 1, dz * radius] = f'yuanxian:{prefix}_node[facing={face}]'
    for part in parts:
        if part['block'] != 'minecraft:air':
            cells[tuple(part['offset'])] = f"{part['block']}[facing={part['facing']}]"
    return cells


def production():
    layouts = load('production/rules')['layouts']
    tiers = load('gathering/rules')['tiers']
    ornaments = load('gathering/construction')['tiers']
    for tier, parts in layouts.items():
        if tier == 'mine':
            cells = {(0, 0, 0): 'yuanxian:iron_mine_eye'}
        else:
            cells = gathering(tier, tiers[tier]['radius'], ornaments[tier])
            write('gathering_' + tier, cells)
        # Rotate the north-facing layout by 180 degrees, including the side outlet.
        for x, y, z, part, *orientation in parts:
            face = 'west' if orientation == ['east'] else 'south'
            cells[-x, y, -z] = f'yuanxian:{part}[facing={face}]'
            if y == 1:
                cells.setdefault((-x, 0, -z), 'minecraft:stone_bricks')
        for (x, y, z), state in cells.items():
            if state.startswith('yuanxian:crystal_channel['):
                links = []
                for direction, dx, dz in [('east', 1, 0), ('west', -1, 0), ('north', 0, -1), ('south', 0, 1)]:
                    neighbor = cells.get((x + dx, y, z + dz), '').split('[')[0]
                    if neighbor in {'yuanxian:crystal_channel', 'yuanxian:golden_crystal_intake', 'yuanxian:crystal_press_base'}:
                        links.append(direction + '=true')
                cells[x, y, z] = state[:-1] + ',' + ','.join(links) + ']'
        write('production_' + tier, cells)


def space():
    rules = load('space_array/pattern')
    blocks = {'foot': 'pillar_base', 'ring': 'stone', 'post': 'pillar', 'core': 'core', 'focus': 'focus'}
    cells = {}
    for layer in rules['layers']:
        for z, row in enumerate(layer['rows'], -1):
            for x, symbol in enumerate(row, -1):
                if symbol == '.':
                    continue
                pos = x, layer['y'], z
                choices = rules['legend'][symbol]
                if pos == (0, -1, 1) and 'port' in choices:
                    cells[pos] = 'yuanxian:space_array_cargo_interface[facing=south]'
                elif pos == (1, -1, 0) and 'fuel' in choices:
                    cells[pos] = 'yuanxian:spirit_stone_interface[facing=east]'
                else:
                    cells[pos] = 'yuanxian:space_array_' + blocks[choices[0]]
    write('space', cells)


def enchanting():
    layouts = load('enchanting/structures')
    seal = {(0, 0, 0): 'yuanxian:seal_table[facing=south]',
            (0, -1, 0): 'yuanxian:enchanting_socket[facing=south]'}
    for x, y, z, name in layouts['seal']:
        seal[x, y, z] = name if ':' in name else 'yuanxian:' + name
    write('seal', seal)
    library = {(x, y, z): 'yuanxian:library_' + part + ('[facing=south]' if part == 'port' else '')
               for x, y, z, part in layouts['library']}
    write('library', library)


if __name__ == '__main__':
    furnaces()
    production()
    space()
    enchanting()
