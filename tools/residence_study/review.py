"""样稿局部回读：占地、地面、池岸，以及从门口到标注站位的半格通路。"""

from collections import defaultdict, deque
from functools import cache
import json

from tools.architecture_kit.catalogue import FACINGS, from_state
from tools.architecture_kit.shapes import SHAPES
from tools.lord_manors.geometry import clockwise

CUBE = (0, 0, 0, 16, 16, 16)
SOFT = {"short_grass", "tall_grass", "fern", "azalea", "flowering_azalea", "oxeye_daisy",
        "dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "cornflower", "lily_of_the_valley",
        "pink_petals", "peony", "lilac", "lily_pad", "wheat", "sugar_cane", "chain"}


def rotate(boxes, facing):
    for _ in range(FACINGS.index(facing)):
        boxes = clockwise(boxes)
    return boxes


class Review:
    def __init__(self, models):
        self.models = models
        data = json.loads(models.res.read("data/yuanxian/courtyard/assemblies.json"))
        self.assemblies = {"yuanxian:"+f["id"]: f["variants"] for f in data["families"]}

    @cache
    def boxes(self, state):
        kind, _, fields = state.rstrip("]").partition("[")
        props = dict(v.split("=") for v in fields.split(",") if v)
        face = props.get("facing", "north")
        if kind in self.models.banks:
            profile = self.models.banks[kind]["profiles"][int(props.get("shape", 0))]
            catalog = self.models.catalog
            indices = catalog["volumes"][profile["collision"]]
            return rotate([catalog["bounds"][i] for i in indices], face)
        if kind in self.assemblies:
            variant = self.assemblies[kind][int(props.get("variant", 0))]
            row = variant.get("open_parts", variant["parts"])[int(props.get("part", 0))]
            return rotate(row["boxes"], face)
        name = kind.removeprefix("minecraft:")
        if name in SOFT or name.endswith(("_tulip", "_door")):
            return []
        if name.endswith("_slab") and props.get("type") != "double":
            low = 8 if props.get("type") == "top" else 0
            return [(0, low, 0, 16, low+8, 16)]
        if name.endswith("_stairs"):
            shape = "inverted" if props.get("half") == "top" else "stair"
            return rotate([box[:6] for box in SHAPES[shape].boxes], face)
        if name.endswith("_carpet"):
            return [(0, 0, 0, 16, 1, 16)]
        if name.endswith("_bed"):
            return [(0, 0, 0, 16, 9, 16)]
        if name == "farmland":
            return [(0, 0, 0, 16, 15, 16)]
        return [CUBE]

    def walk(self, home, entry_y=0, *, plot=None):
        # 每格取四个落脚点，高度按 1/16 格。水面不当作通路，门按开启检查。
        spans = defaultdict(list)
        water = set()
        blocks = home.blocks if plot is None else home.blocks | plot.approach
        for (x, y, z), state in blocks.items():
            # 即使预留区以后全部建满，街坊的房间和公共设施也得各自能到达。
            if plot is not None and (x, z) in plot.reserved:
                continue
            if state.startswith("minecraft:water[") or state == "minecraft:water":
                water.add((x, y, z))
                continue
            for a, b, c, right, top, back in self.boxes(state):
                for dx in (0, 1):
                    for dz in (0, 1):
                        if a < dx*8+8 and right > dx*8 and c < dz*8+8 and back > dz*8:
                            spans[2*x+dx, 2*z+dz].append((16*y+b, 16*y+top))
        gaps = defaultdict(dict)
        for (x, z), intervals in spans.items():
            roof = 1024
            for low, high in sorted(intervals, reverse=True):
                if roof-high >= 29 and (x//2, high//16, z//2) not in water:
                    gaps[x,z][high] = roof
                roof = min(low, roof)
        ex, ey, ez = (home.entry, entry_y, 0) if plot is None else plot.entry
        start = (ex*2, ey*16, ez*2)
        if start[1] not in gaps[start[0], start[2]]:
            raise ValueError(("前缘入口不通", start))
        seen = {start}
        queue = deque(seen)
        while queue:
            x, y, z = queue.popleft()
            for a, b in ((x+1,z), (x-1,z), (x,z+1), (x,z-1)):
                for h, top in gaps.get((a,b), {}).items():
                    step = (a, h, b)
                    if step in seen or abs(y-h) > 8:
                        continue
                    if min(top, gaps[x,z][y]) - max(y,h) >= 29:
                        seen.add(step)
                        queue.append(step)
        reached = {(x//2, y, z//2) for x, y, z in seen}
        missing = {}
        for label, (x, y, z) in home.stops.items():
            if (x, y*16, z) not in reached:
                missing[label] = (x,y,z)
        if missing:
            raise ValueError(("未接通的站位", missing))
        return list(home.stops)

    def check(self, home, entry_y=0, *, plot=None):
        if plot is None and (home.width > 64 or home.depth > 72):
            raise ValueError("超出岛上平地")
        for (x, y, z), state in home.blocks.items():
            if not (0 <= x < home.width and 0 <= z < home.depth and -2 <= y < 64):
                raise ValueError(("越界", (x,y,z), state))
            street = plot is not None and (
                state == plot.paving or state == home.reserve_floor.get((x, y, z))
                or state.partition("[")[0] in self.models.banks
            )
            if not street and not state.startswith(("minecraft:", "yuanxian:courtyard_")) and not from_state(state):
                raise ValueError(("未采用通用建材", state))
            # 西漠在 -2 层已经是原城的沙土地基，地基以下由整城地形提供。
            if state in ("minecraft:gravel", "minecraft:sand") and y > -2:
                below = home.blocks.get((x, y-1, z))
                if not below or CUBE not in self.boxes(below):
                    raise ValueError(("沙或沙砾没有完整支撑", x,y,z))
            if state.partition("[")[0] == "minecraft:water":
                below = (x, y-1, z)
                if below not in home.blocks:
                    raise ValueError(("水流下方悬空", below))
                # 落水侧面可临空，但水柱必须接下一格水或落进有池沿的接水槽。
                if state not in ("minecraft:water", "minecraft:water[level=0]") and (
                        home.blocks[below].partition("[")[0] == "minecraft:water"):
                    continue
                for p in ((x-1,y,z), (x+1,y,z), (x,y,z-1), (x,y,z+1)):
                    if p not in home.blocks:
                        raise ValueError(("池岸缺口", p))
        if not any("_bed[" in block for block in home.blocks.values()):
            raise ValueError("缺少床")
        return self.walk(home, entry_y, plot=plot)
