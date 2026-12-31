"""将街市和八座天衡殿交给正式 V11 施工器。在城市收尾、步行检查和切片之前落下原生方块。"""

import gzip
import json
from collections import defaultdict
from pathlib import Path

import numpy as np
from province_capitals.game.compile import decode_streets, encode_streets, resource_file, write
from province_capitals.vegetation import plant_trees

from tools.architecture_kit.catalogue import openable
from tools.tianheng.runtime import Tiles

from . import components, counters, smithy, trees
from .architecture import guardhouse
from .district import AIR, District
from .extras import decorate
from .hall import build_hall
from .market import east_market
from .regions import AREAS, market_patch, verify_markets


def sources():
    return [*sorted(Path(__file__).parent.glob("*.py")),
            *sorted((trees.ROOT / "tools/architecture_kit").glob("*.py")),
            trees.ROOT / trees.PLANTING, trees.ROOT / trees.SHAPES,
            *(trees.ROOT / name for name in trees.planting.SOURCES)]


def build_quarter(w, street_floors=None):
    build_hall(w)
    smithy.furnish(w)
    rooms = set(w.changes)
    if w.r == "donghuang":
        east_market(w)
        decorate(w, "east")
        verify_markets(w, range(len(w.c["market"])))
    elif w.r != "zhongzhou":
        for area, _, _, selection in AREAS[w.r]:
            market_patch(w, area, selection)
    # 街道定坡时尚无殿前宽阶。保留原台阶标高；门前整排踏步覆盖旧窄梯的两条内封边。
    if street_floors:
        for (x,z),(y,state) in street_floors.items():
            if (x, z) in w.entrance:
                h, finish = w.entrance[x, z]
                if h != y or "_stairs[" in state and state != finish:
                    raise ValueError((w.r, "门阶与街道标高或朝向不符", x, z, y, state, h, finish))
                continue
            if (x,y,z) in w.changes:
                w.put(x,y,z,state)
    return rooms


def finish(w, out, rooms):
    count = trees.plant(w)
    w.seat_lintels()
    trades = w.trades()
    counters.dress(w, trades, rooms)
    w.check()
    for (x, z), (y, expected) in w.entrance.items():
        if w.get((x, y, z)) != expected:
            raise ValueError((w.r, "门前铺装被覆盖", x, y, z, expected, w.get((x, y, z))))
    states, banks, variants = components.emit(w, out)
    components.save_catalog(w, out, banks, trades, variants)
    w.c["coverage"]["quarters"] = dict(parts=len(w.tags), banks=len(banks), native_trees=count)
    print(w.r, "街区与天衡殿", w.c["coverage"]["quarters"], flush=True)
    return {p: states.get(s, s) for p, s in w.changes.items()}, trades


def adjust_figures(w, field, cells):
    """柜台、挑檐和桥面改成整格后，把原来站在细木作上的街坊移到近旁的可站立处。"""
    from province_capitals.renovation.street_details import UNIT

    occupied = {tuple(row["position"]) for row in w.c["market"]}
    occupied.update(tuple(row["pos"]) for row in w.c["life"]["places"])
    offsets = sorted(
        (dx * dx + dz * dz + dy * dy * 2, dx, dy, dz)
        for dx in range(-3, 4)
        for dz in range(-3, 4)
        for dy in range(-2, 3)
    )
    figures = []
    for row in field["actors"].tolist():
        x, y, z = row[0] // UNIT, round(row[1] / UNIT), row[2] // UNIT
        if "shops" not in field and not any(a <= x < A and b <= z < B for _, _, (a, b, A, B), _ in AREAS[w.r]):
            figures.append(row)
            continue
        for _, dx, dy, dz in offsets:
            u, v, t = x + dx, y + dy, z + dz
            if (u, v, t) in occupied or not w.is_floor((u, v - 1, t)):
                continue
            if any(w.get((u, h, t)) or (u, h, t) in cells for h in (v, v + 1)):
                continue
            row[:3] = [u * UNIT + UNIT // 2, v * UNIT, t * UNIT + UNIT // 2]
            occupied.add((u, v, t))
            figures.append(row)
            break
    field["actors"] = np.asarray(figures, dtype=field["actors"].dtype).reshape(-1, 8)


def install(world, field, out, cells, blocked):
    def lookup(pos):
        x, y, z = pos
        code = world.blocks[y, z, x]
        if code:
            return world.states[code]
        if (x % 16, y, z % 16) in world.cuts.get((x // 16, z // 16), ()):
            return AIR

    w = District(world.city, world.ground, world.h, lookup, set(), field, cells.keys())
    for site in world.guardhouses:
        guardhouse(w.frame(*site))
    # 过溪石拱桥有独立的拱顶和两道半砖引坡，不在它的桥面上叠铺木踏板。
    for pos in getattr(world,"decks",{}):
        world.treads.pop(pos,None)
    rooms = build_quarter(w, world.treads)
    # 街市新檐口会伸出旧摊位的范围。先按实际构件及通道净空选整株，再安排新增树池。
    for x, y, z in w.changes:
        blocked[y, z, x] = True
        if y == world.ground[z, x] and y + 1 < world.h:
            blocked[y + 1, z, x] = True
    w.protect_trees(plant_trees(world, blocked))
    changes, trades = finish(w, out, rooms)
    for (x, z), (y, state) in w.entrance.items():
        world.street[z, x] = y
        if (x, z) in world.walkways:
            world.walkways[x, z] = y + 1
        if (x, z) in world.treads or "_stairs[" in state or "_slab[" in state:
            world.treads[x, z] = y, changes[x, y, z]
    for pos, state in changes.items():
        x, y, z = pos
        if pos in world.entities and world.entities[pos]["block"] != trees.base(state):
            raise ValueError(("街区覆盖方块实体", w.r, pos, world.entities[pos]["block"], state))
        if state:
            cells.pop(pos, None)
        world.set(x, y, z, state or AIR)
        if not state and y <= world.ground[z, x]:
            world.cuts[x // 16, z // 16].add((x % 16, y, z % 16))
    # 石拱桥已有实际的整砖、台阶和半砖，行走不再使用原细木作高度。
    if w.r == "donghuang":
        world.decks = {}
    world.trade_cells = trades
    for place in world.city["life"]["places"]:
        if place["id"].startswith("street_"):
            place["block"] = trees.base(changes[tuple(place["block_pos"])])
    world.quarter_states = {p: trees.base(changes[p]) for p in trades}
    adjust_figures(w, field, cells)
    return w


def central_streets(city, tiles, entrance):
    """原路与后建屋檐、桥栏有交叠。逐切片按成品核对支撑、半砖高度和两格净空。"""
    streets = decode_streets(city)
    for (x, z), (y, state) in entrance.items():
        streets[z, x] = 0 if state.startswith("@foundationCap/") else 2 * (y + 1)
    groups = defaultdict(list)
    for z, x in zip(*np.nonzero(streets)):
        groups[int(x) // 16, int(z) // 16].append((int(x), int(z)))
    for key, columns in groups.items():
        for x, z in columns:
            y = (int(streets[z, x]) - 1) // 2
            block = tiles.get((x, y, z))
            if not block or block == AIR:
                streets[z, x] = 0
                continue
            half = "_slab[" in block and "type=bottom" in block
            # 中州街道和拱桥用石砖楼梯；不同颜色的屋瓦也有楼梯形状。
            roof = "_stairs[" in block and not block.startswith("minecraft:stone_brick_stairs[") and (x, z) not in entrance
            if (roof or half != bool(streets[z, x] % 2)
                    or any(tiles.get((x, y + dy, z)) not in (None, AIR) for dy in (1, 2))):
                streets[z, x] = 0
        tiles.opened.pop(key, None)
    city["terrain"]["street_feet2"] = encode_streets(streets)


def central_homes(city, tiles):
    """御街西侧的六处民居。每对坐标分别是床头和临街门外的落脚点。"""
    houses = [
        ((545, 86, 1124), (550, 86, 1122)),
        ((541, 90, 1073), (546, 90, 1071)),
        ((530, 90, 1172), (535, 90, 1171)),
        ((532, 90, 1120), (538, 90, 1118)),
        ((533, 90, 1131), (538, 90, 1130)),
        ((538, 90, 1186), (543, 86, 1184)),
    ]
    places = city['life']['places']
    city['npc_households'] = []
    for i, (bed, street) in enumerate(houses):
        x, y, z = bed
        rest = (x + 1, y, z - 1)
        if not (tiles.get(bed) or '').startswith('minecraft:white_bed['):
            raise ValueError(('中州民居缺床', bed))
        building = f'west_lane_{i}'
        for name, kind, pos, fixture in [('rest', 'rest', rest, bed), ('social', 'social', street, street)]:
            u, h, v = pos
            air = {None, 'minecraft:air'}
            if (tiles.get((u, h - 1, v)) in air or tiles.get(pos) not in air
                    or tiles.get((u, h + 1, v)) not in air):
                raise ValueError(('中州民居落脚点不可用', pos))
            places.append(dict(id=f'{building}_{name}', kind=kind, pos=list(pos), capacity=1,
                               block='minecraft:white_bed' if kind == 'rest' else '',
                               block_pos=list(fixture), building_id=building))
        city['npc_households'].append(dict(home=building + '_rest', work=building + '_social'))
    city['coverage']['life_places'] = len(places)


def central(out):
    """中州只改天衡殿与铁匠铺所用的切片。"""
    path = out / "data/yuanxian/capitals/v4/capital_zhongzhou/city.json"
    city = json.loads(path.read_bytes())
    if "quarters" in city.setdefault("coverage", {}):
        return
    width, height, depth = city["size"]
    ground = np.frombuffer(
        gzip.decompress(resource_file(out, city["terrain"]["resource"]).read_bytes()), "<i2"
    ).reshape(depth, width)
    tiles = Tiles(out, city)
    a, b, A, B = city["tianheng"]["bounds"]
    area = {(x, z) for x in range(a - 12, A + 12) for z in range(b - 12, B + 12)}
    original = {
        p for p, s, _ in tiles.subset(area)
        if trees.base(s).endswith(("_leaves", "_log", "_wood", ":bamboo")) and "stripped_" not in s
    }
    w = District(city, ground, height, tiles.get, original)
    rooms = build_quarter(w)
    changes, _ = finish(w, out, rooms)
    for pos, state in sorted(changes.items()):
        x, y, z = pos
        if not state and not tiles.get(pos) and y > ground[z, x]:
            continue
        tiles.put(pos, openable(state) or AIR)
    tiles.finish()
    central_streets(city, tiles, w.entrance)
    central_homes(city, tiles)
    city["coverage"]["recorded_blocks"] = sum(row["block_count"] for row in city["tiles"])
    write(path, city)
