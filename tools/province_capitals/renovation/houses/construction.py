"""在已确定门槛、站位和地坪的州城中排布屋盖、墙身和陈设。"""

from pathlib import Path

from tools.province_capitals.regional.v2.common import CITY_INPUT, ROOT
from tools.qianji import branch_facades, enclosure

from .branches import design_branch
from .briefs import household
from .courts import court
from .facades import exterior
from .homesteads import courtyards
from .interiors import ACCESS, furnish
from .oasis import sun_court
from .pavilions import EXTRAS
from .sites import WAYSTATION_PLAN, Draft, plans


def sources(region):
    qianji = ROOT / "blueprints/qianji"
    return [
        *sorted(Path(__file__).parent.glob("*.py")),
        WAYSTATION_PLAN,
        CITY_INPUT / f"{region}.json",
        ROOT / "tools/province_capitals/regional/v2/common.py",
        ROOT / "tools/province_capitals/regional/v2/buildings.py",
        ROOT / "tools/qianji/enclosure.py",
        ROOT / "tools/qianji/branch_facades.py",
        branch_facades.DESIGN,
        enclosure.RULES,
        qianji / "materials.json",
        qianji / "placement.json",
        qianji / f"{enclosure.variants()[region]}.json",
    ]


def inspect(h):
    if not (h.before_roof and h.roof and h.furnishings):
        raise ValueError(("屋盖或家具缺失", h.region, h.key))
    if not h.roof <= h.blocks.keys() or not h.furnishings <= h.blocks.keys():
        raise ValueError(("图层和实际构件不符", h.region, h.key))
    if any("_stairs[" in h.blocks.get(p, "") for p in h.before_roof | h.roof):
        raise ValueError(("屋面仍有楼梯", h.region, h.key))
    if h.role == "house" and not h.has_display(household(h).display):
        raise ValueError(("住户缺少指定陈设", h.region, h.key))
    if h.role == "waystone":
        x, z = h.ctr
        for i in range(x - 2, x + 3):
            for j in range(z - 2, z + 3):
                if (i, -1, j) not in h.blocks or any((i, k, j) in h.blocks for k in range(4)):
                    raise ValueError(("石碑落点受阻", h.key, i, j))
    for point in h.stands:
        x, y, z = point
        if (x, y - 1, z) not in h.blocks or any((x, y + i, z) in h.blocks for i in (0, 1)):
            raise ValueError(("站位失效", h.key, point))
    for pos, state in h.original.items():
        kind = state.partition("[")[0]
        fixed = (
            pos in h.fixtures
            or kind.endswith((*ACCESS, "_door", "_fence_gate", "_sign"))
            or kind.startswith(("yuanxian:building_", "yuanxian:quarter_", "yuanxian:capital_street_"))
            or h.role not in EXTRAS
            and kind.endswith("_stairs")
            and pos not in h.before_roof
        )
        if fixed and h.blocks.get(pos) != state:
            raise ValueError(("固定设施变动", h.key, pos, state))
    for (x, y, z), state in h.blocks.items():
        if "_stairs[" in state and any((x, y + i, z) in h.blocks for i in (1, 2)):
            raise ValueError(("楼梯上方净空不足", h.key, x, y, z))
        if "_door[" in state and "half=lower" in state:
            pair = state.replace("half=lower", "half=upper")
            if h.blocks.get((x, y + 1, z)) != pair:
                raise ValueError(("上下门扇不匹配", h.key, x, y, z))
    lamps = {h.ware("纸灯", q) for q in range(4)}
    for p in h.furnishings:
        x, y, z = p
        hanging = h.blocks[p].startswith("yuanxian:building_lantern[") or h.blocks[p] in lamps
        support = (x, y + 1 if hanging else y - 1, z)
        if support not in h.blocks:
            raise ValueError(("陈设缺少支承", h.region, h.key, p, h.blocks[p]))


def design(city, read, wares, resources):
    drawings = []
    writes = {}
    for b in plans(city, read):
        h = Draft(city, b, read, wares)
        if h.role in EXTRAS:
            EXTRAS[h.role](h)
        else:
            floors = exterior(h)
            furnish(h, floors)
            court(h)
            if h.region == "ximo":
                sun_court(h)
        drawings.append(h)
    drawings.append(design_branch(city, read, wares))
    drawings.extend(courtyards(city, read, wares, resources))
    for h in drawings:
        inspect(h)
        for pos, state in h.changes():
            if not all(0 <= value < limit for value, limit in zip(pos, city["size"], strict=True)):
                raise ValueError(("改造超出城界", h.region, h.key, pos))
            if pos in writes:
                raise ValueError(("地块重叠", h.region, h.key, pos))
            writes[pos] = state
    return drawings, writes


def blocked_steps(drawings):
    """步行检查不能把桌柜、坐凳、货物和分阁原有陈设当作台阶。"""
    for h in drawings:
        yield from map(h.world, h.furnishings)
        if h.role == "qianji":
            for pos, state in h.blocks.items():
                if state.startswith("yuanxian:building_"):
                    yield h.world(pos)


def install(world, wares, housing):
    """所有院落先从同一张底图出稿，检查完重叠和方块实体，再一次写入本城。"""

    def read(x, y, z):
        code = world.blocks[y, z, x]
        if code:
            return world.states[code]

    city = world.city
    drawings, writes = design(city, read, wares, housing)
    for pos in world.entities.keys() & writes.keys():
        if (read(*pos) or "").partition("[")[0] == world.entities[pos]["block"]:
            raise ValueError(("改造占用方块实体", city["region_id"], pos))
    for pos, state in writes.items():
        world.set(*pos, state)
    city["coverage"]["house_renovation"] = {
        "sites": len(drawings),
        "changed_cells": len(writes),
        "furnishing_cells": sum(len(h.furnishings) for h in drawings),
        "terraces": sum(h.plan.get("roof") == "province_oasis_terrace" for h in drawings),
    }
    return set(blocked_steps(drawings))
