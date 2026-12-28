"""整城铺装与原有街摊确定后，在原宅田范围内接入七处街坊。"""

import json
from pathlib import Path

import numpy as np

from province_capitals.quarters.components import DIRECTORY
from tools.province_capitals.blueprint_plan.road_surfaces import settings
from tools.residence_study.parcels import cells, lane_cells, local_plan
from tools.residence_study.plots import Plot
from tools.residence_study.streets import WARDS, wares


ROOT = Path(__file__).resolve().parents[3]
TREE = ROOT / "src/main/resources/data/yuanxian/orchard/wangquan.json"
# 按各地从北到南、从西到东的床头次序，取图纸上已验证的公共站位。
MEETINGS = {
    "donghuang": ("集场", "茶棚"), "lingyue": ("北台廊下", "廊下茶席"),
    "beiyuan": ("横街", "避风廊"), "donghai": ("网架", "船架", "池东晾架"),
    "ximo": ("井旁凉棚", "备鞍处"), "nanjiang": ("收篓处", "楼间晒台"),
    "moyu": ("台间小巷", "石坪路口"),
}


def plot_at(world, parcel, plan):
    left, top, right, back = parcel["bounds"]
    floor = parcel["floor_y"]
    surface = world.city["terrain"]
    lot = cells((0, 0, *plan["size"]))
    original = {}
    for x, z in lot:
        u, v = left+x, top+z
        ground = int(world.ground[v,u])
        for height in range(floor-2, ground+1):
            if (u%16, height, v%16) in world.cuts.get((u//16,v//16), ()):
                continue
            key = "subsurface_block" if ground-height <= surface["subsurface_depth"] else "fill_block"
            original[x, height-floor, z] = surface["top_block" if height==ground else key]
    above = world.blocks[floor-2:, top:back, left:right]
    for y, z, x in np.argwhere(above).tolist():
        original[x, y-2, z] = world.states[above[y,z,x]]
    x, z = plan["path"][0]
    return Plot(original, {}, (x, plan["step"], z), cells(plan["reserve"]), lane_cells(plan["path"]) & lot,
                settings()["profiles"][plan["id"]]["main"], parcel, {})


def households(city, ward, plot):
    region = city["region_id"]
    left, top, _, _ = plot.parcel["bounds"]
    floor = plot.parcel["floor_y"]

    def world(pos):
        x, y, z = pos
        return [x+left, y+floor, z+top]

    def standing(pos):
        x, y, z = pos
        if ((x, z) in plot.reserved or pos in ward.blocks or (x,y+1,z) in ward.blocks
                or (x,y-1,z) not in ward.blocks or "water[" in ward.blocks[x,y-1,z]):
            raise ValueError((region, "新增街坊住户没有落脚点", pos))
        return world(pos)

    beds = sorted((p for p, s in ward.blocks.items() if "_bed[" in s and "part=head" in s),
                  key=lambda p: (p[2], p[0]))
    for i, (bed, meeting) in enumerate(zip(beds, MEETINGS[region], strict=True)):
        x, y, z = bed
        home = standing((x, y, z+1))
        social = standing(ward.stops[meeting])
        key = f"ward_{region}_{i}"
        city["life"]["places"].extend([
            dict(id=key+"_rest", kind="rest", pos=home, capacity=1, building_id=key,
                 block=ward.blocks[bed].partition("[")[0], block_pos=world(bed)),
            dict(id=key+"_social", kind="social", pos=social, capacity=1, building_id=key,
                 block="", block_pos=social),
        ])
        city["npc_households"].append(dict(home=key+"_rest", work=key+"_social"))
    return len(beds)


def install(world, out):
    city = world.city
    region = city["region_id"]
    parcel, = city["player_housing"]
    plan = local_plan(region, parcel)
    plot = plot_at(world, parcel, plan)
    banks = json.loads((out/DIRECTORY/f"{region}.json").read_bytes())["banks"]
    options = {"dates": json.loads(TREE.read_bytes())["forms"]} if region == "ximo" else {}
    items = wares(banks)
    ward = WARDS[region](plan, items, **options)
    plot.finish(ward)
    ward.finish_soil()
    count = households(city, ward, plot)
    left, top = plan["origin"]
    floor = parcel["floor_y"]
    for (x,y,z), state in ward.blocks.items():
        if not (0 <= x < ward.width and 0 <= z < ward.depth and -2 <= y < world.h-floor):
            raise ValueError((region, "街坊越界", x,y,z))
        pos = x+left, y+floor, z+top
        if pos in world.entities and world.entities[pos]["block"] != state.partition("[")[0]:
            raise ValueError((region, "覆盖原有方块实体", pos))
        world.set(*pos, state)

    # 已有街口不动。新巷可以带路，玩家用地即使整片盖满也不影响公共通行。
    street = world.street
    for x,z in plot.lane:
        street[z+top, x+left] = floor-1
    a, b, width, depth = plan["reserve"]
    x, z = a+left, b+top
    street[z:z+depth, x:x+width] = -1
    parcel.update(name="街坊留地", ward_bounds=parcel["bounds"], bounds=[x,z,x+width,z+depth])
    city["housing_landscape"]["ward"] = dict(households=count, uses=plan["uses"], reserve=ward.reserve_note)
    return items
