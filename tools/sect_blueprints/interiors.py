"""将各阁的设施、入口及灯具支撑合入宗门施工列，坐标与运行时清单共用。"""
from collections import defaultdict
from itertools import groupby
import struct

from sect_blueprints.columns import ROW
from sect_blueprints.canopies import Canopies
from sect_blueprints.lighting import ceiling_bays, room_lights, spaced_lamps

AIR = 'minecraft:air'
WATER = 'minecraft:water'
LAMP = 'minecraft:pearlescent_froglight'
CHAIN = 'minecraft:chain[axis=y,waterlogged=false]'
POST = 'minecraft:dark_oak_fence[east=false,north=false,south=false,waterlogged=false,west=false]'
FACES = {'north': (0, -1), 'south': (0, 1), 'east': (1, 0), 'west': (-1, 0)}


def fixture_blocks(spec):
    result = {}
    for site in [*spec['shelves'], spec['linlang']]:
        x, y, z = site['position']
        x0, z0, x1, z1 = site['room']
        facing = site['facing']
        dx, dz = FACES[facing]
        if not site['building'] or site['reader'] != [x + dx, y, z + dz]:
            raise ValueError(f"宗门设施朝向与操作位不符：{spec['id']} {site}")
        for u, _, v in (site['position'], site['reader']):
            if not (x0 < u < x1 and z0 < v < z1):
                raise ValueError(f"宗门设施或操作位不在指定房间内：{spec['id']} {site}")
        if site is spec['linlang']:
            result[x, y, z] = f'yuanxian:linlang_counter[facing={facing}]'
        else:
            for dy, half in enumerate(('lower', 'upper')):
                result[x, y + dy, z] = f'yuanxian:scripture_shelf[facing={facing},half={half}]'
    return result


def apply(spec, runs, heights, fixtures, assets, family):
    width, height, _ = spec['size']
    materials = spec['form']['materials']
    states = {m['state']: i for i, m in enumerate(materials)}

    def material(state):
        if state not in states:
            states[state] = len(materials)
            materials.append({'state': state, 'landform': False})
        return states[state]

    # The imported voxel studies contain placeholder fixtures near the gate. Only the
    # room coordinates in the form are authoritative for functional blocks.
    placeholders = {i for i, m in enumerate(materials)
                    if m['state'].startswith(('yuanxian:scripture_shelf[', 'yuanxian:linlang_counter['))}
    sites = [*spec['shelves'], spec['linlang']]
    entrances = [site['entrance'] for site in sites if 'entrance' in site]
    targets = {(z, x) for x, y, z in [*fixtures, *entrances]}
    layout = assets.furnishings.arrange(spec, family)
    roofs = Canopies(spec)
    targets.update(roofs.work)
    targets.update((z, x) for x, _, z in layout.blocks.keys() | layout.carpets.keys())
    lamps = []
    court_lamps = set()
    light_indices = {i for i, m in enumerate(materials) if m['state'] in assets.lanterns}
    for x, z, y, count, index in ROW.iter_unpack(runs):
        if index in placeholders:
            targets.add((z, x))
        if index in light_indices or index == states.get(LAMP) and count == 1:
            if index in light_indices:
                court_lamps.update((x, h, z) for h in range(y, y + count))
            else:
                lamps.append((x, y, z))
            targets.add((z, x))
            targets.update((z + dz, x + dx) for dx, dz in FACES.values())

    rules = assets.lighting
    retained = set(spaced_lamps(court_lamps, rules['floor_spacing']))
    bays = ceiling_bays(spec, runs, heights, rules)
    # 先给屏风、挂幡和高柜让位，吊灯与吊链都不能穿过稍后才写入的陈设。
    additions = [(x, y, z, roof) for x, y, z, roof in room_lights(spec, bays, retained.union(lamps), rules)
                 if not any((x, h, z) in layout.blocks for h in range(y, roof or y + 1))]
    targets.update((z, x) for x, _, z, _ in additions)

    columns = defaultdict(dict)
    for x, z, y, count, index in ROW.iter_unpack(runs):
        if (z, x) in targets:
            value = states[AIR] if index in placeholders else index
            columns[z, x].update(dict.fromkeys(range(y, y + count), value))

    def state(x, y, z):
        index = columns[z, x].get(y)
        if index is not None:
            return materials[index]['state']
        ground, = struct.unpack_from('<h', heights, (z * width + x) * 4)
        return 'minecraft:stone' if y <= ground else AIR

    for (x, y, z), block in fixtures.items():
        if state(x, y, z) != AIR:
            raise ValueError(f"宗门设施与原有构件相交：{spec['id']} {(x, y, z)}")
        columns[z, x][y] = material(block)
    for site in sites:
        x, y, z = site['position']
        if state(x, y - 1, z) in (AIR, WATER) or not any(
                state(x, h, z) not in (AIR, WATER) for h in range(y + 2, height)):
            raise ValueError(f"宗门设施缺地板或屋盖：{spec['id']} {site['building']}")
    for x, y, z in entrances:
        # 听泉谷中两处门洞原先由两格实木板封死。保留门框、门楣和台阶。
        for dy, half in enumerate(('lower', 'upper')):
            if state(x, y + dy, z) != 'minecraft:spruce_planks':
                raise ValueError(f"门洞原木板位置已变化：{spec['id']} {(x, y, z)}")
            columns[z, x][y + dy] = material(
                f'minecraft:spruce_door[facing=north,half={half},hinge=left,open=false,powered=false]')

    for x, y, z in court_lamps - retained:
        columns[z, x][y] = states[AIR]

    def hang(x, y, z, roof):
        for h in range(y + 1, roof):
            columns[z, x][h] = material(CHAIN)

    for x, y, z in sorted(retained):
        if state(x, y - 1, z) not in (AIR, WATER) or state(x, y + 1, z) not in (AIR, WATER):
            continue
        if any(state(x + dx, y, z + dz) not in (AIR, WATER) for dx, dz in FACES.values()):
            continue
        # 原挑灯可能以紧邻的另一盏灯作支点。分开后换成带上下接点的方灯。
        columns[z, x][y] = material(assets.pendants[family])
        roof = next((h for h in range(y + 2, height) if state(x, h, z) != AIR), None)
        if roof is not None and state(x, roof, z) != WATER and roof - y <= rules['maximum_drop'] + 1:
            hang(x, y, z, roof)
        else:
            base = next((h for h in range(y - 2, -1, -1) if state(x, h, z) != AIR), None)
            if base is None or state(x, base, z) == WATER:
                raise ValueError(f"宗门宫灯缺少支点：{spec['id']} {(x, y, z)}")
            for h in range(base + 1, y):
                columns[z, x][h] = material(POST)

    for x, y, z in lamps:
        # Do not alter lamps already built into a wall, beam, railing or a multi-block fitting.
        if any(state(x + dx, y, z + dz) != AIR for dx, dz in FACES.values()):
            continue
        if state(x, y - 1, z) != AIR or state(x, y + 1, z) != AIR:
            continue
        if state(x, y - 2, z) not in (AIR, WATER):
            columns[z, x][y - 1] = material(POST)
            continue
        roof = next((h for h in range(y + 2, height) if state(x, h, z) != AIR), None)
        if roof is None or state(x, roof, z) == WATER:
            raise ValueError(f"宗门灯具缺吊点：{spec['id']} {(x, y, z)}")
        hang(x, y, z, roof)

    for x, y, z, roof in additions:
        if roof is None:
            if state(x, y, z) not in rules['floors']:
                raise ValueError(f"宗门嵌灯缺少地坪：{spec['id']} {(x, y, z)}")
            columns[z, x][y] = material(rules['floor_inlay'])
            continue
        if any(state(x, h, z) != AIR for h in range(y, roof)):
            raise ValueError(f"宗门新增吊灯与原构件相交：{spec['id']} {(x, y, z)}")
        columns[z, x][y] = material(assets.pendants[family])
        hang(x, y, z, roof)

    roofs.install(columns, materials, material, AIR)
    assets.furnishings.place(spec['id'], layout, state, columns, material)

    # 只重排施工列实际引用的调色板。整段保留原有起点和长度，只有编辑过的列需要重新分段。
    packed = bytearray()
    palette = []
    indices = {}
    edits = iter(sorted(columns.items()))
    pending = next(edits, None)

    def write(x, z, bottom, count, index):
        if index not in indices:
            indices[index] = len(palette)
            palette.append(materials[index])
        packed.extend(ROW.pack(x, z, bottom, count, indices[index]))

    def emit(key, column):
        z, x = key
        start = last = None
        for y in sorted(column):
            if start is None:
                start = y
            elif y != last + 1 or column[y] != column[start]:
                write(x, z, start, last - start + 1, column[start])
                start = y
            last = y
        if start is not None:
            write(x, z, start, last - start + 1, column[start])

    for key, group in groupby(ROW.iter_unpack(runs), key=lambda row: (row[1], row[0])):
        while pending and pending[0] <= key:
            emit(*pending)
            pending = next(edits, None)
        if key not in columns:
            for row in group:
                write(*row)
    if pending:
        emit(*pending)
    for key, column in edits:
        emit(key, column)
    materials[:] = palette
    spec['form']['runs'] = len(packed) // ROW.size
    return bytes(packed)
