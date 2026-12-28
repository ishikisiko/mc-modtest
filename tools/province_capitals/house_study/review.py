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

from ..renovation.houses.construction import blocked_steps
from ..renovation.houses.sites import AIR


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
        walk, feet = walking_space(self, blocked_steps(drafts))
        visited = reachable(self, walk, feet, walking=False)
        targets = all_targets(self.city)
        targets += [(s["name"], s["position"]) for s in self.city["market"]]
        targets += [(a["building_id"], p) for a in self.city["access_paths"] for p in a["points"]]
        missing = [(key, x, y, z) for key, (x, y, z) in targets if not visited[y - 1, z, x]]
        if missing:
            raise ValueError(("入口或岗位不可达", self.city["region_id"], missing[:10]))
        return len({tuple(p) for _, p in targets})
