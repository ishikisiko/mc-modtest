"""把野外小结构的作者几何切成细构件模板。"""
import argparse
from functools import partial
import hashlib
import json
from pathlib import Path
from tempfile import TemporaryDirectory

from tools.tianheng.components import Output

from . import beds, carve, crossings, frontier, pagodas, pavilions, ruins, scenery, towers, wayside

ROOT = Path(__file__).resolve().parents[2]
AUTHOR = ROOT / "blueprints/wilderness/landmarks"
LANGUAGE = ROOT / "src/main/resources/assets/yuanxian/lang/zh_cn.json"
RESOURCE = "data/yuanxian/wilderness/landmarks.json"
AIR = "minecraft:air"
WATERSIDE = {"shore", "submerged", "bridge"}
SIDES = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}

BUILDERS = {
    "creek_rest": wayside.creek_rest,
    "creek_lookout": wayside.creek_lookout,
    "root_cable": wayside.root_cable,
    "cascade_pavilion": pavilions.rain_pavilion,
    "wind_hearth": wayside.wind_hearth,
    "snow_windsock": wayside.snow_windsock,
    "tidal_nets": wayside.tidal_nets,
    "coral_window": scenery.reef_window,
    "shell_beacon": wayside.shell_beacon,
    "red_windbreak": scenery.red_windbreak,
    "rain_root_house": scenery.root_porcher,
    "reed_landing": wayside.reed_landing,
    "cloud_pavilion": pavilions.cloud_pavilion,
    "river_note_bridge": wayside.river_note_bridge,
    "snow_watch_tower": towers.snow_watch_tower,
    "red_wind_tower": towers.red_wind_tower,
    "pine_pagoda": pagodas.wood_pagoda,
    "lotus_pagoda": pagodas.stone_pagoda,
    "oak_treehouse": frontier.oak_treehouse,
    "icebound_ferry": frontier.icebound_ferry,
    "salt_caravan": frontier.salt_caravan,
    "lava_chain_bridge": frontier.lava_chain_bridge,
    "crystal_shrine": frontier.crystal_shrine,
    "earth_temple": ruins.earth_temple,
    "mountain_shrine": ruins.mountain_shrine,
    "desert_grotto": ruins.desert_grotto,
    "rooted_hall": ruins.rooted_hall,
    "covered_bridge": crossings.covered_bridge,
    "border_stele": crossings.border_stele,
}


class Site:
    """一座结构切好的格子。solid、carved、fixed、air 互不重叠。"""

    def __init__(self, form, treasure, builder=None):
        self.form, self.model = form, (builder or BUILDERS[form["id"]])()
        m = self.model
        self.size = [m.w, m.d]
        tops = {}
        for x, y, z in m.earth:
            tops[x, z] = max(tops.get((x, z), y+1), y+1)
        floor = min(tops.values(), default=0)
        self.surface = [[tops.get((x, z), floor) for x in range(m.w)] for z in range(m.d)]
        self.fixed = dict(m.fixed)
        self.marks = dict(m.marks)
        if treasure:
            self.place_chest(treasure)
        self.solid, self.carved = carve.split(m)
        clash = sorted(p for p in self.fixed if p in self.solid or p in self.carved)
        if clash:
            raise ValueError(f"功能方块位置还有构件 {form['id']} {clash}")
        if form["terrain"] in ("land", "frozen_shore", "chasm"):
            # 埋在地面以下的板角、绳索不能替换整格冰壳或桥头踏面。舱内已挖空的格子保留。
            self.carved = {p: v for p, v in self.carved.items() if p[1] >= self.surface[p[2]][p[0]]}
        self.air = set()
        for x0, y0, z0, x1, y1, z1 in m.rooms:
            self.air |= {(x, y, z) for x in range(x0, x1) for y in range(y0, y1) for z in range(z0, z1)}
        self.dry = set(self.air)
        taken = set(self.solid) | set(self.carved) | set(self.fixed)
        self.air -= taken
        # 冰壳包住船舱，玄武岩桥台立在熔沟两侧。保留原版地块，给船壳、舱内空气和桥柱让位。
        if form["terrain"] in ("frozen_shore", "chasm"):
            for pos, material in m.earth.items():
                if pos in taken or pos in self.air:
                    continue
                if form["terrain"] == "frozen_shore":
                    if material not in ("packed_ice", "snow_block"):
                        continue
                elif pos[1] < self.marks["lava"][1]:
                    continue
                self.fixed[pos] = "minecraft:" + material
        # 陆上结构自带的溪湾和水洼直接放水。水岸结构用当地水面。
        self.water = {p: "minecraft:water" if isinstance(v, str) else f"minecraft:water[level={v}]"
                      for p, v in m.pools.items() if form["terrain"] == "land" and p not in taken and p not in self.air}
        # 正下方就是房间空气的屋面也要挡水。
        self.dry |= {(x, y+1, z) for x, y, z in self.air}

    def place_chest(self, treasure):
        chest, key = tuple(treasure["pos"]), self.form["id"]
        if "stand" in treasure:
            # 半格高的地面上垫一块木台或石台，箱子落在整格高度。
            x, y, z = chest
            self.model.part(x, y-.5, z, x+1, y, z+1, treasure["stand"])
        if treasure["tier"] not in ("common", "rare", "legendary") or treasure["facing"] not in SIDES:
            raise ValueError(f"宝箱设置无效 {key}")
        if chest in self.fixed:
            raise ValueError(f"宝箱与功能方块重叠 {key}")
        self.fixed[chest] = f"yuanxian:{treasure['tier']}_treasure_chest[facing={treasure['facing']}]"
        self.marks["treasure"] = list(chest)

    def wet(self, pos):
        """泡在水里的细构件用可含水的版本。"""
        if self.form["terrain"] == "land":
            return pos in self.model.pools
        return self.form["terrain"] in WATERSIDE and pos[1] < (1 if self.form["terrain"] == "submerged" else 0) and pos not in self.dry

    def footings(self):
        """码头桩和桥墩的最低一格。放进世界时沿用同一截面一直接到水底。"""
        if self.form["terrain"] not in ("shore", "bridge"):
            return []
        lowest = {}
        for x, y, z in {**self.solid, **self.carved}:
            lowest[x, z] = min(lowest.get((x, z), y), y)
        feet = []
        for (x, z), y in sorted(lowest.items()):
            profile = self.carved.get((x, y, z), ((),))[0]
            standing = [b for b in profile if b[1] == 0]
            if y < 0 and ((x, y, z) in self.solid or standing and all(b[4] == 16 for b in standing)):
                feet.append((x, y, z))
        return feet

    def states(self, bank):
        out = {p: AIR for p in self.air}
        out |= {p: carve.solid_state(role) for p, role in self.solid.items()}
        out |= self.water
        flooded = self.form["terrain"] == "land"
        for pos, (profile, turn) in self.carved.items():
            part = self.model.frame.pieces.get(pos)
            wet = self.wet(pos)
            out[pos] = part.state(wet, flooded) if part else bank.state(profile, turn, wet, flooded)
        return out | self.fixed

    def pack(self, bank):
        blocks = self.states(bank)
        w, d = self.size
        key = self.form["id"]
        if not all(0 <= x < w and 0 <= z < d and -9 <= y <= 40 for x, y, z in blocks) or max(w, d) > 16:
            raise ValueError(f"结构越出占地 {key}")
        palette = sorted(set(blocks.values()))
        ids = {block: i for i, block in enumerate(palette)}
        return {**{k: self.form[k] for k in ("id", "review_id", "name", "region", "biome", "kind", "terrain") if k in self.form},
                "size": self.size, "entry": self.model.entry, "surface": self.surface, "palette": palette,
                "blocks": [[x, y, z, ids[blocks[x, y, z]]] for x, y, z in sorted(blocks)],
                "footings": [[x, y, z, ids[blocks[x, y, z]]] for x, y, z in self.footings()],
                "landings": self.model.landings, "markers": self.marks}


def catalogue():
    shapes = json.loads((AUTHOR / "forms.json").read_text())
    treasure = json.loads((AUTHOR / "treasure.json").read_text())
    ids = [f["id"] for f in shapes["forms"]]
    if shapes["schema"] != 2 or len(set(ids)) != len(ids) or set(ids) != set(treasure) or set(ids) != set(BUILDERS):
        raise ValueError("野外小结构的名录、箱位和建筑函数不一致")
    return {form["id"]: (form, treasure[form["id"]]) for form in shapes["forms"]}


def sites():
    return [Site(form, treasure) for form, treasure in catalogue().values()]


def steles(routes):
    """道路两侧都可以建亭，交换碑文时只换刻字的格子。"""
    form, treasure = catalogue()["border_stele"]
    return {f"{west}:{east}": Site(form, treasure, partial(crossings.border_stele, west, east))
            for a, b in routes for west, east in ((a, b), (b, a))}


def generate(out, write_language=False):
    rules = json.loads((AUTHOR / "placement.json").read_text())
    loaded = sites()
    variants = steles(rules["border_routes"])
    bank = carve.Bank()
    for site in [*loaded, *variants.values()]:
        bank.collect(site)
    bank.freeze()
    forms = [site.pack(bank) for site in loaded]
    base = next(s for s in loaded if s.form["id"] == "border_stele").states(bank)
    inscriptions = {}
    for route, site in variants.items():
        states = site.states(bank)
        if states.keys() != base.keys():
            raise ValueError(f"碑文改变了州界碑亭的占地 {route}")
        inscriptions[route] = [[*pos, states[pos]] for pos in sorted(states) if states[pos] != base[pos]]
    rules["inscriptions"] = inscriptions
    regional = set(rules["regional_sites"]) | {"border_stele"}
    if regional != {f["id"] for f in forms if "biome" not in f}:
        raise ValueError("普通野外和官道的选址表与名录不一致")
    ids = {form["id"] for form in forms} - regional
    for name in ("small", "medium", "large"):
        budget = rules["budgets"][name]
        counts = [*budget["base"].values(), *budget["wild"].values()]
        if set(budget["base"]) != ids or not set(budget["wild"]) <= ids or not all(
                type(n) is int and 1 <= n <= 8 for n in counts):
            raise ValueError(f"野外小结构的数量表无效 {name}")
    out = Output(out)
    names = json.loads((AUTHOR / "materials.json").read_text())
    solids = {role for site in loaded for role in site.solid.values()}
    surfaces, profiles = carve.export(out, bank, solids, LANGUAGE, names, write_language)
    beds.export(out)
    data = json.dumps({**rules, "forms": forms}, ensure_ascii=False, separators=(",", ":")).encode()
    out.put(RESOURCE, data)
    print(f"{len(forms)} 种野外小结构共用 {profiles} 种细构件，{surfaces} 种表面，{sum(len(f['blocks']) for f in forms)} 格")
    return hashlib.sha256(data).hexdigest()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path)
    parser.add_argument("--language", action="store_true", help="同步中文构件名称")
    args = parser.parse_args()
    with TemporaryDirectory() as scratch:
        print(generate(args.out or Path(scratch), args.language))
