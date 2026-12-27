"""从分包复原州城，在副本上检查改稿。切片的方块状态是旧稿和通路检查的共同来源。"""

import gzip
import io
import json
from collections import defaultdict

import numpy as np

from tools.buildgen.nbtread import read_gzipped_nbt, state_string
from tools.province_capitals.game.compile import canonical, identity, sha
from tools.province_capitals.renovation.checks import (
    all_targets,
    reachable,
    walking_space,
)
from tools.province_capitals.web_review.export import checked

from .branches import design_branch
from .briefs import household
from .courts import court
from .facades import exterior
from .homesteads import courtyards
from .interiors import ACCESS, furnish
from .oasis import sun_court
from .pavilions import EXTRAS
from .sites import AIR, Draft, plans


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
            if pos in writes:
                raise ValueError(("地块重叠", h.region, h.key, pos))
            writes[pos] = state
    return drawings, writes


class Survey:
    def __init__(self, resources, binding):
        self.binding = binding
        data = resources.read("data/" + binding["resource"].replace(":", "/", 1))
        self.city = city = json.loads(data)
        if sha(canonical(identity(city))) != binding["manifest_sha256"]:
            raise ValueError(("城市清单不符", binding["region_id"]))
        self.w, self.h, self.d = city["size"]
        surface = city["terrain"]
        raw = checked(resources, "data/" + surface["resource"].replace(":", "/", 1), surface["sha256"])
        self.ground = np.frombuffer(gzip.decompress(raw), "<i2").reshape(self.d, self.w)
        self.cuts = defaultdict(set)
        self.blocks = np.zeros((self.h, self.d, self.w), np.uint16)
        self.ids = {AIR: 0}
        self.entities = set()
        self.horses = []
        files = {surface["resource"]: surface["sha256"]}
        for row in city["tiles"]:
            resource = row["template"].replace(":", ":structure/", 1) + ".nbt"
            files[resource] = row["sha256"]
            path = "data/" + resource.replace(":", "/", 1)
            _, tile = read_gzipped_nbt(io.BytesIO(checked(resources, path, row["sha256"])))
            x, z = row["x"], row["z"]
            codes = [self.code(state_string(p)) for p in tile["palette"]]
            for record in tile["blocks"]:
                dx, y, dz = record["pos"]
                value = codes[record["state"]]
                self.blocks[y, z + dz, x + dx] = value
                if not value and y <= self.ground[z + dz, x + dx]:
                    self.cuts[x // 16, z // 16].add((dx, y, dz))
                if "nbt" in record:
                    self.entities.add((x + dx, y, z + dz))
            for dx, y, dz, *_ in tile.get("market_horses", ()):
                self.horses.append((x + dx // 1000, y // 1000, z + dz // 1000))
        digest = sha(canonical({"manifest_sha256": binding["manifest_sha256"], "files": files}))
        if digest != binding["bundle_sha256"]:
            raise ValueError(("整城冻结摘要不符", city["region_id"]))
        self.states = list(self.ids)

    def code(self, state):
        return self.ids.setdefault(state, len(self.ids))

    def read(self, x, y, z):
        value = self.blocks[y, z, x]
        if value:
            return self.states[value]

    def routes(self, writes, drafts):
        for (x, y, z), state in writes.items():
            if (x, y, z) in self.entities:
                raise ValueError(("占用方块实体", x, y, z))
            self.blocks[y, z, x] = self.code(state)
        self.states = list(self.ids)
        for x, y, z in self.horses:
            if self.read(x, y, z) or self.read(x, y + 1, z) or not self.read(x, y - 1, z):
                raise ValueError(("马匹站位被占用", x, y, z))
        for place in self.city["life"]["places"]:
            if place["block"] and (self.read(*place["block_pos"]) or "").partition("[")[0] != place["block"]:
                raise ValueError(("岗位方块变动", place["id"]))
        walk, feet = walking_space(self)
        # 新增的桌柜、坐凳与货物不能充当踏步。分阁原有的家具也沿用院内通达检查的规则。
        for h in drafts:
            for p, state in h.blocks.items():
                if p in h.furnishings or (h.role == "qianji" and state.startswith("yuanxian:building_")):
                    x, y, z = h.world(p)
                    walk[y, z, x] = False
        visited = reachable(self, walk, feet, walking=False)
        targets = all_targets(self.city)
        targets += [(p["id"], p["position"]) for p in self.city["qianji"]["targets"]]
        targets += [(s["name"], s["position"]) for s in self.city["market"]]
        targets += [(a["building_id"], p) for a in self.city["access_paths"] for p in a["points"]]
        missing = [(key, x, y, z) for key, (x, y, z) in targets if not visited[y - 1, z, x]]
        if missing:
            raise ValueError(("入口或岗位不可达", self.city["region_id"], missing[:10]))
        return len({tuple(p) for _, p in targets})
