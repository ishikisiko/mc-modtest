"""按州城的真实地界截取宅田。原图、改稿和步行检查共用同一组临街脚下方块。"""

from dataclasses import dataclass
import gzip
import io
import json

import numpy as np

from tools.buildgen.nbtread import read_gzipped_nbt, state_string
from tools.province_capitals.blueprint_plan.road_surfaces import settings
from tools.province_capitals.game.compile import canonical, identity, sha

from .craft import DIRT, GRASS
from .parcels import cells, lane_cells


@dataclass
class Plot:
    original: dict
    approach: dict
    entry: tuple
    reserved: set
    lane: set
    paving: str
    parcel: dict
    binding: dict

    def finish(self, ward):
        for x, z in self.lane:
            ward.blocks[x, -1, z] = self.paving
        # 只在可重铺的地面上施工。保留城边伸进来的石砌、枝叶和灵岳原来的果菜摊。
        for point, state in self.original.items():
            x, y, z = point
            if y < 0 and state.partition("[")[0] in SOILS:
                if y == -2 and ward.blocks[point] == DIRT:
                    ward.blocks[point] = state
                continue
            if y >= 0:
                ward.set(x, y, z, state)
                # 现有果菜摊的瓦面、屋脊与上槛分层，切走屋面时留下廊柱和摊位。
                if y >= 5 and state.startswith("yuanxian:"):
                    ward.roof.add(point)
            elif ward.blocks[point] != GRASS and y == -1:
                raise ValueError(("改稿占用原有铺面", point, state))
            else:
                ward.blocks[point] = state
        # 一格不漏地核对地表。留地和主巷可以用同一种街石，按坐标检查归属。
        if self.reserved & self.lane:
            raise ValueError("主巷穿过留地")
        for x, z in self.reserved:
            if ward.blocks.get((x, -1, z)) != ward.reserve_floor[x, -1, z]:
                raise ValueError(("留地铺面被改写", x, z))
        for (x, y, z), state in ward.blocks.items():
            if (x, z) in self.reserved and y >= 0:
                raise ValueError(("建筑、道路或树冠进入留地", x, y, z, state))
            if (x, z) in self.lane and y in (0, 1) and not state.partition("[")[0].endswith("_stairs"):
                raise ValueError(("主巷缺少净空", x, y, z, state))
        # 入口外的铺面只用来对齐和检查标高，不算进新规划的面积。
        if set(self.approach).intersection(ward.blocks):
            raise ValueError("新铺面越过原宅地街口")


SOILS = {"minecraft:"+name for name in ("dirt", "grass_block", "coarse_dirt", "rooted_dirt", "sand", "tuff")}


def read_plot(resources, plan):
    def checked(path, digest):
        data = resources.read(path)
        if sha(data) != digest:
            raise ValueError(("州城数据摘要不符", path))
        return data

    refs = json.loads(resources.read("data/yuanxian/worldplan/frozen_v11.json"))["capitals"]["bundles"]
    binding, = (b for b in refs if b["region_id"] == plan["id"])
    city = json.loads(resources.read("data/"+binding["resource"].replace(":", "/", 1)))
    if sha(canonical(identity(city))) != binding["manifest_sha256"]:
        raise ValueError(("宅田与州城清单不符", plan["id"]))
    plot, = city["player_housing"]
    left, top, _, _ = plot["bounds"]
    floor = plot["floor_y"]
    ground = city["terrain"]
    raw = checked("data/"+ground["resource"].replace(":", "/", 1), ground["sha256"])
    heights = np.frombuffer(gzip.decompress(raw), "<i2").reshape(ground["depth"], ground["width"])
    width, depth = plan["size"]
    lot = cells((0, 0, width, depth))
    x, z = plan["path"][0]
    # 有的城在边界外留了一格路肩。沿正交方向从登记入口走到第一格宅地。
    dx = int(x < 0) - int(x >= width)
    dz = int(z < 0) - int(z >= depth)
    if abs(dx) + abs(dz) != 1:
        raise ValueError(("入口不在某一侧街面", plan["id"]))
    entry = (x, plan["step"], z)
    approach = set()
    while (x, z) not in lot:
        approach.update((x+i*abs(dz), z+i*abs(dx)) for i in (-1, 0, 1))
        x, z = x+dx, z+dz

    # 单独查看街坊时只带上入口垫脚处。其余建筑及地形由整城导出器一次读全。
    area = lot | approach
    blocks = {}
    for x, z in area:
        h = int(heights[z+top, x+left])-floor
        for y in range(-2, h+1):
            material = "subsurface_block" if h-y <= ground["subsurface_depth"] else "fill_block"
            if y == h:
                material = "top_block"
            blocks[x, y, z] = ground[material]
    needed = {((x+left)//16*16, (z+top)//16*16) for x, z in area}
    for row in city["tiles"]:
        if (row["x"], row["z"]) not in needed:
            continue
        path = "data/" + row["template"].replace(":", "/structure/", 1) + ".nbt"
        _, tile = read_gzipped_nbt(io.BytesIO(checked(path, row["sha256"])))
        palette = [state_string(item) for item in tile["palette"]]
        for block in tile["blocks"]:
            u, v, w = block["pos"]
            x, y, z = row["x"]+u-left, v-floor, row["z"]+w-top
            if (x, z) not in area or y < -2:
                continue
            state = palette[block["state"]]
            if state == "minecraft:air":
                blocks.pop((x, y, z), None)
            else:
                blocks[x, y, z] = state
    ex, ey, ez = entry
    if (ex, ey-1, ez) not in blocks or any((ex, ey+j, ez) in blocks for j in (0, 1)):
        raise ValueError(("原街口无法落脚", plan["id"], entry))
    original = {p: s for p, s in blocks.items() if (p[0], p[2]) in lot and p[1] >= -2}
    apron = {p: s for p, s in blocks.items() if (p[0], p[2]) in approach and -2 <= p[1] < ey}
    paving = settings()["profiles"][plan["id"]]["main"]
    return Plot(original, apron, entry, cells(plan["reserve"]), lane_cells(plan["path"]) & lot,
                paving, plot, binding)
