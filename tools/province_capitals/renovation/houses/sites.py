"""州城旧屋选址。图纸的正面统一朝 +Z，y=0 是入口脚底，四角不超出原地界。"""

import json
from dataclasses import dataclass
from functools import cache

from tools.province_capitals.regional.v2.common import (
    CITY_INPUT,
    FACING,
    ROOT,
    point,
    rotate,
    rotated_state,
)
from tools.province_capitals.renovation.terrain import SOURCE, load_inputs

REGIONS = ("donghuang", "lingyue", "beiyuan", "donghai", "ximo", "nanjiang", "moyu")
ROLES = {
    "inn": "客栈",
    "apothecary": "药铺",
    "smith": "铁作院",
    "warehouse": "仓院",
    "market": "市厅",
    "guide": "向导亭",
    "house": "民居",
    "courtyard": "住户院宅",
    "stable": "马厩",
    "waystone": "传送亭",
    "gate": "门楼",
    "tower": "角楼",
    "qianji": "千机阁",
}
AIR = "minecraft:air"
WAYSTATION_PLAN = ROOT / "blueprints/capital_waystones/sites.json"


@cache
def city_rules(region):
    return json.loads((CITY_INPUT / (region + ".json")).read_bytes())["construction"]


@cache
def waystations():
    plans = json.loads(WAYSTATION_PLAN.read_bytes())
    return {s["id"]: s for plan in plans["cities"] for s in plan["sites"] if s["kind"] == "pavilion"}


def sentries(city, cfg):
    region = city["region_id"]
    if region == "donghuang":
        return [(x, z) for x, _, z in load_inputs(region)["wall"]["towers_xyz"]]
    if region == "lingyue":
        scale = cfg["scale"]
        return [(round(x * scale), round(z * scale)) for x, z in cfg["towers"]]
    return [city["town_wall"]["points"][i] for i in cfg["tower_vertices"]]


def annex(key, title, role, origin, size, facing="south", **extra):
    return dict(id=key, name=title, role=role, position=origin, size=size, facing=facing, **extra)


def outbuildings(city, read):
    region = city["region_id"]
    for location in city["waystones"]:
        plan = waystations().get(location["id"])
        if not plan:
            continue
        x, y, z = location["position"]
        # 有些整城稿搬迁时只截了 9×9。以四角柱实际所在的铺面为准，缺柱的候船亭在石台内重立。
        radius = plan["size"] // 2
        while radius > 4 and not all(
            read(x + dx, y + 1, z + dz) for dx in (1 - radius, radius - 1) for dz in (1 - radius, radius - 1)
        ):
            radius -= 1
        span = 2 * radius + 1
        yield annex(
            location["id"],
            location["name"].split("·")[-1],
            "waystone",
            (x, y, z),
            (span, span),
            location["facing"],
        )
    if region == "donghuang":
        (stable,) = (b for b in city["market"] if b["id"] == "stable")
        a, b, c, d = stable["bounds"]
        yield annex(
            "stable",
            stable["name"],
            "stable",
            ((a + c) // 2, stable["position"][1], (b + d) // 2),
            (d - b, c - a),
            "west",
        )
    if region not in ("donghuang", "lingyue", "beiyuan"):
        return
    cfg = json.loads(SOURCE.read_bytes())[region]
    # 台身、关匾、门槽、绞盘及巡道标高均取原图。这里只处理门台以上的木作。
    for key, x, z, face, grade in cfg["gates"]:
        label, deck, width, depth = {
            "donghuang-south": ("南关木廊", 13, 23, 13),
            "donghuang-north": ("北关双亭", 12, 29, 9),
            "lingyue": ("石阶南关双楼", 12, 35, 11),
            "beiyuan": ("南关朔仓楼", 12, 23, 11),
        }[key]
        origin = round(x * cfg["scale"]), grade + cfg["lift"] + deck + 1, round(z * cfg["scale"])
        yield annex("gate_" + key, label, "gate", origin, (width, depth), face, gate=key)
    for i, (x, z) in enumerate(sentries(city, cfg)):
        (deck,) = (h for h in range(city["size"][1]) if read(x, h, z) == "minecraft:spruce_planks")
        size = (13, 11) if region == "beiyuan" else (11, 11)
        name = "巡墙雪楼" if region == "beiyuan" else "巡墙角亭"
        yield annex(f"tower_{i + 1:02}", f"{name} · {i + 1}", "tower", (x, deck + 1, z), size)


def plans(city, read):
    for b in city["buildings"]:
        if not b.get("roof"):
            continue
        # 部分原图的屋顶字段还在，但折街早已重修。以成品瓦面为准，排除邻家伸进来的几片挑檐。
        x, y, z = b["bounds"]["min"]
        u, v, w = b["bounds"]["max"]
        tiles = 0
        stairs = 0
        for a in range(x, u + 1):
            for d in range(z, w + 1):
                for h in range(y + 5, v + 1):
                    state = read(a, h, d)
                    if not state:
                        continue
                    kind = state.partition("[")[0]
                    tiles += kind.startswith("yuanxian:building_") and kind.endswith("_tile")
                    stairs += kind.startswith("minecraft:") and kind.endswith("_stairs")
        if tiles > stairs:
            continue
        if not stairs and b["roof"] != "province_oasis_terrace":
            raise ValueError(("未认出的旧屋面", city["region_id"], b["id"]))
        yield b
    yield from outbuildings(city, read)


@dataclass(frozen=True)
class Style:
    tile: str
    wall: str
    joinery: str
    wood: str
    light: str


STYLES = {
    "donghuang": Style("blue_tile", "whitewash", "pine", "pine", "朱纱笼灯"),
    "lingyue": Style("ink_tile", "green_plaster", "pine", "greenwood", "纸灯"),
    "beiyuan": Style("winter_tile", "whitewash", "pine", "pine", "黄纱笼灯"),
    "donghai": Style("ink_tile", "whitewash", "cedar", "greenwood", "纸灯"),
    "ximo": Style("rain_tile", "whitewash", "cedar", "pine", "黄纱笼灯"),
    "nanjiang": Style("green_tile", "green_plaster", "cedar", "greenwood", "纸灯"),
    "moyu": Style("violet_tile", "whitewash", "pine", "lacquer", "朱纱笼灯"),
}


class Draft:
    """原格与图纸均用正面朝南的局部坐标。只把发生变化的格子转回城内。"""

    def __init__(self, city, building, read, wares, *, ceiling=None):
        self.region = city["region_id"]
        self.city_center = city["size"][0] // 2, city["size"][2] // 2
        self.style = STYLES[self.region]
        self.wares = wares
        self.plan = building
        self.key = building["id"]
        self.role = building["role"]
        self.family = building.get("family", self.role)
        self.turn = FACING[building["facing"]]
        self.w, self.d = building["size"]
        self.ctr = self.w // 2, self.d // 2
        self.name = building["name"]
        if "_terrace_" in self.key:
            self.name = self.name.split("号")[-1] + " · " + self.key.split("_")[-1] + "号台地"
        rule = city_rules(self.region)
        self.storey = rule["storey_height"]
        self.height = rule["wall_height"]
        self.levels = building.get("stories", 1)
        self.original = {}
        top = ceiling
        if top is None:
            top = building["bounds"]["max"][1] - building["position"][1] if "bounds" in building else 14
        for x in range(self.w):
            for z in range(self.d):
                a, y, b = self.world((x, 0, z))
                for h in range(-1, top + 3):
                    state = read(a, y + h, b)
                    if state and state != AIR:
                        self.original[x, h, z] = rotated_state(state, -self.turn)
        self.blocks = dict(self.original)
        self.stands = {self.local(p["pos"]) for p in city["life"]["places"] if p["building_id"] == self.key}
        self.fixtures = {
            self.local(p["block_pos"])
            for p in city["life"]["places"]
            if p["building_id"] == self.key and p["block"]
        }
        self.roof = set()
        self.before_roof = set()
        self.furnishings = set()
        self.details = []
        self.entry = (
            self.local(building["entrance"]) if "entrance" in building else (self.w // 2, 0, self.d - 1)
        )

    def local(self, pos):
        a, b, c = self.plan["position"]
        x, z = rotate(pos[0] - a, pos[2] - c, -self.turn)
        return x + self.w // 2, pos[1] - b, z + self.d // 2

    def world(self, pos):
        return point(self.plan, *pos)

    def changes(self):
        for loc in sorted(self.original.keys() | self.blocks.keys()):
            state = self.blocks.get(loc)
            if state == self.original.get(loc):
                continue
            if not (0 <= loc[0] < self.w and 0 <= loc[2] < self.d and loc[1] >= 0):
                raise ValueError((self.region, self.key, "改稿超出地界", loc))
            yield self.world(loc), rotated_state(state, self.turn) if state else AIR

    def ware(self, title, turn=0):
        return rotated_state(self.wares[title], turn % 4)

    def has_display(self, title):
        variants = {self.ware(title, q) for q in range(4)}
        return any(self.blocks[p] in variants for p in self.furnishings)

    def set(self, pos, state, *, cover=False, decor=False):
        if pos in self.blocks:
            raise ValueError((self.region, self.key, "重复占格", pos, self.blocks[pos], state))
        self.blocks[pos] = state
        if cover:
            self.roof.add(pos)
        if decor:
            self.furnishings.add(pos)

    def remove(self, pos, *, cover=False):
        if self.blocks.pop(pos, None) and cover:
            self.before_roof.add(pos)
