"""选房页、洞天施工和三维图纸共用的作者几何。"""

from . import chitao, library_bridge, shanlang, water_courts, workshop_courts, yantai
from .island import WIDTH, DEPTH, island

PLANS = {
    "water_courts": water_courts.build,
    "library_bridge": library_bridge.build,
    "workshop_courts": workshop_courts.build,
    "shanlang": shanlang.build,
    "chitao": chitao.build,
    "yantai": yantai.build,
}


def residence(info):
    width, depth = info["footprint"]
    home = PLANS[info["id"]]({"size": [width, 0, depth]})
    home.finish_soil()
    beds = [list(p) for p, s in home.blocks.items() if "_bed[" in s and "part=head" in s]
    height = max(y for x,y,z in home.blocks)+1
    if not beds or width > WIDTH or depth > DEPTH:
        raise ValueError(("住宅缺少床或超出岛上平地", info["id"]))
    return {"size": [width, height, depth], "entry": [home.entry, 0, 0], "blocks": home.blocks,
            "beds": beds, "assemblies": home.assemblies}


def island_plan(config):
    # 按区块、列、标高排列。落岛时可分批施工，深层岩石无需逐格存档。
    blocks = island(solid=True)
    palette = sorted(set(blocks.values()))
    ids = {state: i for i, state in enumerate(palette)}
    runs = []
    for x,y,z in sorted(blocks, key=lambda p: (p[0]//16, p[2]//16, p[0], p[2], p[1])):
        state = ids[blocks[x,y,z]]
        if runs and runs[-1][:2] == [x,z] and runs[-1][3] == y and runs[-1][4] == state:
            runs[-1][3] += 1
        else:
            runs.append([x, z, y, y+1, state])
    return {**config, "width": WIDTH, "depth": DEPTH, "palette": palette, "runs": runs}
