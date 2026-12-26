import hashlib
import json
from multiprocessing import get_context
from os import cpu_count
from pathlib import Path
import re
from tempfile import TemporaryDirectory
import unittest

import numpy as np

from tools.wilderness_landmarks import carve, compile as landmarks, support, walk
from tools.wilderness_landmarks.geometry import tree_samples

CARVED = re.compile(r"yuanxian:(wayside_(?:carved|wet)_\d+|building_\w+)\[facing=(\w+)(?:,shape=(\d+))?(,waterlogged=true)?\]")
AIR = "minecraft:air"
LIFT = "yuanxian:sect_lift"


def blocks(form):
    return {(x, y, z): form["palette"][i] for x, y, z, i in form["blocks"]}


def turned(boxes, facing):
    """与 ManorCatalog.Profile 相同：北向为原形，东、南、西依次顺时针转九十度。"""
    for _ in range(carve.FACINGS.index(facing)):
        boxes = [(16-b[5], b[1], b[0], 16-b[2], b[4], b[3], *b[6:]) for b in boxes]
    return boxes


def rasters(site, volumes):
    """作者几何与切片结果在同一个 1/16 格网里的占用。"""
    low = min(y for _, y, _ in volumes)
    shape = ((max(y for _, y, _ in volumes) + 1 - low)*16, site.size[1]*16, site.size[0]*16)
    drawn, placed = np.zeros(shape, bool), np.zeros(shape, bool)
    for x, y, z, w, h, d, *_ in carve.boxes(site.model):
        first = [round((c-s/2)*16) for c, s in ((x, w), (y-low, h), (z, d))]
        last = [max(a+1, round((c+s/2)*16)) for a, (c, s) in zip(first, ((x, w), (y-low, h), (z, d)))]
        drawn[max(0, first[1]):last[1], first[2]:last[2], first[0]:last[0]] = True
    for (x, y, z), boxes in volumes.items():
        view = placed[(y-low)*16:(y-low+1)*16, z*16:(z+1)*16, x*16:(x+1)*16]
        for a, b, c, e, f, g, *_ in boxes:
            view[b:f, c:g, a:e] = True
    return drawn, placed, low


def survey(key):
    """单座结构的步行检查。入口之外的独立地段在 starts 里给出。"""
    site = landmarks.Site(*landmarks.catalogue()[key])
    volume = walk.Volume(site)
    starts = {"coral_window": [[4.6, -3, 5.9]], "root_cable": [site.model.entry, [15.5, 0, 4.5]],
              "river_note_bridge": [site.model.entry]}.get(key, [site.model.entry])
    seen = walk.reach(volume, starts[0])
    for start in starts[1:]:
        seen = seen | walk.reach(volume, start)
    x, y, z = site.marks["treasure"]
    dx, dz = landmarks.SIDES[json.loads((landmarks.AUTHOR / "treasure.json").read_text())[key]["facing"]]
    front, column = volume.cell(x+dx, y, z+dz), volume.cell(x, y, z)
    edge = seen[:, (site.size[1]-1+walk.MARGIN)*16:]
    return key, {
        "front": bool(seen[front[0].start-9:front[0].start+10, front[1], front[2]].any()),
        "support": float(volume.solid[column[0].start-1, column[1], column[2]].mean()),
        "marks": {name for name, (a, b, c) in site.marks.items() if walk.reachable(seen, a+.5, b, c+.5)},
        "top": walk.levels(seen)[-1], "far": bool(edge.any())}


class WildernessLandmarkTemplatesTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        with TemporaryDirectory() as directory:
            out = Path(directory)
            cls.digest = landmarks.generate(out)
            cls.pack = (out / landmarks.RESOURCE).read_bytes()
            cls.catalog = json.loads((out / carve.COMPONENTS).read_bytes())
            cls.resources = {p.relative_to(out).as_posix() for p in out.rglob("*") if p.is_file()}
        cls.forms = {f["id"]: f for f in json.loads(cls.pack)["forms"]}
        cls.sites = {s.form["id"]: s for s in landmarks.sites()}
        cls.banks = {b["id"]: b for b in cls.catalog["banks"]}

    def shape(self, state, part="boxes"):
        if match := CARVED.fullmatch(state):
            ident, facing, shape, _ = match.groups()
            return turned(self.banks[ident]["profiles"][int(shape or 0)][part], facing)
        return [] if state == AIR or state.startswith("minecraft:water") else [(0, 0, 0, 16, 16, 16)]

    def test_resource_carries_both_density_layers_and_all_forms(self):
        self.assertEqual(self.digest, hashlib.sha256(self.pack).hexdigest())
        self.assertLess(len(self.pack), 2 << 20)
        self.assertEqual(len(self.forms), 29)
        self.assertEqual(sum(f["kind"] == "travel" for f in self.forms.values()), 14)
        self.assertEqual(len({f["region"] for f in self.forms.values()}), 8)
        for size, expected in [("small", (35, 8)), ("medium", (38, 10)), ("large", (41, 12))]:
            counts = json.loads(self.pack)["budgets"][size]
            self.assertEqual((sum(counts["base"].values()), sum(counts["wild"].values())), expected)
        self.assertTrue(all(max(f["size"]) <= 16 for f in self.forms.values()))
        self.assertEqual({block.split(":")[1].split("_treasure")[0]
                          for form in self.forms.values() for block in form["palette"] if "_treasure_chest" in block},
                         {"common", "rare", "legendary"})
        for form in self.forms.values():
            boxes = [pos for pos, block in blocks(form).items() if "_treasure_chest" in block]
            self.assertEqual(boxes, [tuple(form["markers"]["treasure"])], form["id"])

    def test_scenic_trees_keep_the_full_native_crown_and_soil(self):
        species = {"creek_lookout": "oak", "lotus_pagoda": "oak", "rain_root_house": "jungle",
                   "cloud_pavilion": "spruce", "pine_pagoda": "spruce", "icebound_ferry": "spruce"}
        for key, kind in species.items():
            with self.subTest(form=key):
                grid = blocks(self.forms[key])
                logs = {p: s for p, s in grid.items() if "_log[" in s}
                leaves = {p: s for p, s in grid.items() if "_leaves[" in s}
                self.assertTrue(logs and leaves)
                self.assertTrue(all(s.startswith(f"minecraft:{kind}_log[") for s in logs.values()))
                self.assertTrue(all(s.startswith(f"minecraft:{kind}_leaves[") and "persistent=false" in s
                                    for s in leaves.values()))
                x, y, z = min(logs, key=lambda p: p[1])
                self.assertEqual(y, self.forms[key]["surface"][z][x])
                tree = {(a-x, b-y, c-z): state for (a, b, c), state in (logs | leaves).items()}
                tree[0, -1, 0] = grid[x, y-1, z]
                self.assertIn(tree, tree_samples().values())

        for key in (*species, "root_cable"):
            roles = {b[6] for profile, _ in self.sites[key].carved.values() for b in profile}
            self.assertFalse(roles & {"bark", "pine_bark", "leaf", "yellow_leaf", "broadleaf", "conifer", "pine_tips"}, key)

    def test_frontier_sites_keep_their_biomes_ice_shell_and_natural_lava(self):
        data = json.loads(self.pack)
        locations = {"oak_treehouse": "oak_hollows", "icebound_ferry": "mirror_ice_hollows",
                     "salt_caravan": "salt_mirror_basin", "lava_chain_bridge": "ash_lava_channels",
                     "crystal_shrine": "amethyst_sink_rift"}
        for key, biome in locations.items():
            self.assertEqual(self.forms[key]["biome"], biome)
            self.assertNotIn(key, data["roadside_forms"])
            self.assertFalse(support.floating(self.sites[key]), key)
            for slots in data["budgets"].values():
                self.assertEqual(slots["base"][key], 1)
        ship = blocks(self.forms["icebound_ferry"])
        # 冰面以下的船舱四壁和舱底不能有直接进水的缺口。
        for (x, y, z), state in ship.items():
            if y >= 0 or state.startswith(("minecraft:packed_ice", "minecraft:snow_block")):
                continue
            for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0)):
                self.assertIn((x+dx, y+dy, z+dz), ship)
        self.assertEqual(ship[5, -1, 9], "minecraft:packed_ice")
        bridge = self.forms["lava_chain_bridge"]
        deck = blocks(bridge)
        lava = tuple(bridge["markers"]["lava"])
        self.assertEqual(self.sites["lava_chain_bridge"].model.pools[lava], "lava")
        self.assertNotIn(lava, deck)
        self.assertFalse(any(s.startswith(("minecraft:water", "minecraft:lava", "yuanxian:wayside_wet_", "yuanxian:building_wet_"))
                             for s in bridge["palette"]))
        self.assertEqual(bridge["markers"]["far_end"][0], bridge["size"][0]-1)
        for x in (0, 1, 14, 15):
            for z in (4, 5):
                self.assertIn(deck[x, -1, z], {"minecraft:basalt", "minecraft:smooth_basalt",
                                               "minecraft:blackstone", "minecraft:tuff"})

    def test_regional_sites_keep_their_beds_bridge_and_inscriptions(self):
        data = json.loads(self.pack)
        hosts = data["regional_sites"]
        self.assertEqual(sum(len(row["regions"]) for row in hosts.values()), 9)
        beds = {"earth_temple": "straw", "mountain_shrine": "fur", "desert_grotto": "rug", "rooted_hall": "bamboo"}
        self.assertEqual({r for key in beds for r in hosts[key]["regions"]},
                         {"donghuang", "lingyue", "zhongzhou", "beiyuan", "ximo", "nanjiang", "donghai"})
        for key, kind in (beds | {"oak_treehouse": "straw"}).items():
            form = self.forms[key]
            x, y, z = form["markers"]["bed"]
            grid = blocks(form)
            for part, offset in (("foot", 0), ("head", -1)):
                self.assertEqual(grid[x, y, z+offset], f"yuanxian:{kind}_way_bed[facing=north,part={part}]")
                self.assertNotIn((x, y+1, z+offset), grid)
        for key in [*hosts, "border_stele"]:
            self.assertFalse(support.floating(self.sites[key]), key)
        bridge = self.forms["covered_bridge"]
        self.assertEqual(bridge["markers"]["far_end"][0], bridge["size"][0]-1)
        self.assertEqual(set(hosts["covered_bridge"]["regions"]), {"nanjiang", "lingyue"})
        self.assertEqual(len(data["border_routes"]), 5)
        stele = self.forms["border_stele"]
        self.assertEqual(stele["size"], [16, 10])
        self.assertFalse(any("road_" in state for state in stele["palette"]))
        inscriptions = data["inscriptions"]
        self.assertEqual(len(inscriptions), 10)
        full = blocks(stele)
        for key, site in landmarks.steles(data["border_routes"]).items():
            edited = full | {(x, y, z): state for x, y, z, state in inscriptions[key]}
            for pos, (profile, turn) in site.carved.items():
                self.assertEqual(self.shape(edited[pos]), turned([list(b[:7]) for b in profile], carve.FACINGS[turn]), (key, pos))

    def test_every_state_has_a_block_a_model_and_a_drop(self):
        solids = {m["id"] for m in self.catalog["materials"]}
        used = {state for form in self.forms.values() for state in form["palette"]
                if state.startswith(("yuanxian:wayside_", "yuanxian:building_"))}
        used.update(s for changes in json.loads(self.pack)["inscriptions"].values() for *_, s in changes)
        for state in used:
            if match := CARVED.fullmatch(state):
                ident, _, shape, flooded = match.groups()
                bank = self.banks[ident]
                self.assertFalse(flooded and not bank["waterlogged"])
                self.assertEqual(bank["waterlogged"], "_wet_" in ident)
                self.assertEqual(shape is None, len(bank["profiles"]) == 1)
                self.assertLess(int(shape or 0), len(bank["profiles"]))
                for box in bank["profiles"][int(shape or 0)]["boxes"]:
                    ref = bank["palette"][box[6]]["texture"]
                    texture = self.catalog["lettering"].get(ref, {}).get("texture", ref).split(":")[1]
                    self.assertIn(f"assets/yuanxian/textures/{texture}.png", self.resources)
            else:
                ident = state.split(":")[1]
                self.assertIn(ident, solids)
            for path in (f"assets/yuanxian/blockstates/{ident}.json", f"assets/yuanxian/models/item/{ident}.json",
                         f"data/yuanxian/loot_table/blocks/{ident}.json"):
                self.assertEqual(path in self.resources, ident in solids, path)
        for bank in self.banks.values():
            count = len(bank["profiles"])
            self.assertTrue(1 <= count <= 32)
            self.assertEqual(count, len(bank["cuts"]) if "cuts" in bank else 32)

    def test_carving_keeps_every_drawn_sixteenth(self):
        for key, form in self.forms.items():
            with self.subTest(form=key):
                site, fixed = self.sites[key], self.sites[key].fixed
                grid = {p: self.shape(s) for p, s in blocks(form).items() if p not in fixed}
                drawn, placed, low = rasters(site, grid)
                self.assertFalse((placed & ~drawn).any())
                missing = np.argwhere(drawn & ~placed) // 16
                buried = {(x, y+low, z) for y, z, x in map(tuple, np.unique(missing, axis=0).tolist())}
                # 只有整格埋在土里的细构件不放。
                self.assertTrue(all(form["terrain"] in ("land", "frozen_shore", "chasm")
                                    and y < form["surface"][z][x] for x, y, z in buried))

    def test_named_pieces_keep_their_turn_and_never_enter_an_anonymous_bank(self):
        for key, form in self.forms.items():
            with self.subTest(form=key):
                site = self.sites[key]
                grid = blocks(form)
                self.assertEqual({p for p, s in grid.items() if CARVED.fullmatch(s)}, set(site.carved))
                for pos, piece in site.model.frame.pieces.items():
                    state = grid[pos]
                    self.assertTrue(state.startswith("yuanxian:building_"), (key, pos))
                    self.assertEqual(self.shape(state), turned([list(b) for b in piece.boxes], carve.FACINGS[piece.turn]))
                    self.assertEqual(self.shape(state, "collision"),
                                     turned([list(b) for b in carve.collision(piece.boxes)], carve.FACINGS[piece.turn]))
                if not site.model.frame.pieces:
                    carved = [s for s in grid.values() if CARVED.fullmatch(s)]
                    self.assertGreaterEqual(len(carved), 60)
                    self.assertGreaterEqual(len({CARVED.fullmatch(s).group(1, 3) for s in carved}), 40)

    def test_player_reaches_every_chest_and_use_point(self):
        beyond = {"shell_beacon": {"light_left", "light_center", "light_right"}, "reed_landing": {"raft"},
                  "lava_chain_bridge": {"lava"}}
        tops = {"snow_watch_tower": 9, "red_wind_tower": 9, "pine_pagoda": 9, "root_cable": 18}
        with get_context("fork").Pool(min(4, cpu_count() or 1)) as pool:
            for key, found in pool.imap_unordered(survey, self.forms):
                with self.subTest(form=key):
                    self.assertTrue(found["front"])
                    self.assertGreaterEqual(found["support"], .8)
                    self.assertEqual(set(self.forms[key]["markers"]) - found["marks"], beyond.get(key, set()))
                    self.assertGreaterEqual(found["top"], tops.get(key, 0))
                    if key == "river_note_bridge":
                        self.assertTrue(found["far"])

    def test_waterside_parts_hold_water_and_the_reef_room_stays_dry(self):
        for key, form in self.forms.items():
            wet = [p for p, s in blocks(form).items() if (match := CARVED.fullmatch(s)) and self.banks[match[1]]["waterlogged"]]
            if form["terrain"] in landmarks.WATERSIDE:
                line = 1 if form["terrain"] == "submerged" else 0
                self.assertTrue(all(y < line for _, y, _ in wet), key)
            else:
                self.assertTrue(set(wet) <= set(self.sites[key].model.pools), key)
        reef = blocks(self.forms["coral_window"])
        w, d = self.forms["coral_window"]["size"]
        low = min(y for _, y, _ in reef)

        def soaks(pos):
            state = reef.get(pos)
            return state is None or state == AIR or "_wet_" in state

        queue = [(x, y, z) for x in range(-1, w+1) for y in range(low, 2) for z in range(-1, d+1)
                 if (x, y, z) not in reef]
        seen = set(queue)
        while queue:
            x, y, z = queue.pop()
            for near in ((x+1, y, z), (x-1, y, z), (x, y, z+1), (x, y, z-1), (x, y-1, z)):
                if near[0] in range(-1, w+1) and near[2] in range(-1, d+1) and near[1] >= low and near not in seen and soaks(near):
                    seen.add(near)
                    queue.append(near)
        room = {p for p, s in reef.items() if s == AIR}
        self.assertGreaterEqual(len(room), 50)
        self.assertEqual(room & seen, set())
        doors = {p: s for p, s in reef.items() if "_door[" in s}
        self.assertEqual({(y, s.split("half=")[1].split(",")[0]) for (_, y, _), s in doors.items()},
                         {(-3, "lower"), (-2, "upper")})

    def test_authored_creeks_and_the_waterfall_are_real_and_hold_still(self):
        wet = {"creek_rest", "creek_lookout", "cascade_pavilion", "shell_beacon", "rain_root_house",
               "oak_treehouse", "salt_caravan"}
        for key, form in self.forms.items():
            grid = blocks(form)
            water = {p: s for p, s in grid.items() if s.startswith("minecraft:water")}
            self.assertEqual(bool(water), key in wet, key)
            w, d = form["size"]

            def open_to(pos, grid=grid, form=form, w=w, d=d):
                x, y, z = pos
                if not (0 <= x < w and 0 <= z < d):
                    return False    # 占地边缘的水岸由 LandmarkGround 留出
                return pos not in grid and y >= form["surface"][z][x] or grid.get(pos) == AIR

            for (x, y, z), state in water.items():
                self.assertFalse(open_to((x, y-1, z)), (key, x, y, z))
                falls = water.get((x, y-1, z)) is not None
                sides = [p for p in ((x+1, y, z), (x-1, y, z), (x, y, z+1), (x, y, z-1)) if open_to(p)]
                # 能往下流的水不向两侧铺开，其余水面四周必须有岸。
                self.assertTrue(not sides or falls and "level=" in state, (key, x, y, z, sides))

    def test_piles_and_piers_continue_to_the_bed(self):
        for key, form in self.forms.items():
            grid = blocks(form)
            self.assertEqual(bool(form["footings"]), form["terrain"] in ("shore", "bridge"), key)
            for x, y, z, state in form["footings"]:
                self.assertEqual(grid[x, y, z], form["palette"][state])
                self.assertTrue(y < 0 and not any((x, low, z) in grid for low in range(-9, y)))
                bottom = [b for b in self.shape(grid[x, y, z]) if b[1] == 0]
                self.assertTrue(bottom and all(b[4] == 16 for b in bottom), (key, x, y, z))

    def test_functional_blocks_have_the_support_they_need(self):
        def covered(boxes):
            face = np.zeros((16, 16), bool)
            for a, _, c, e, f, g, *_ in boxes:
                if f == 16:
                    face[a:e, c:g] = True
            return face.all()

        for key, form in self.forms.items():
            grid = blocks(form)
            for (x, y, z), state in grid.items():
                if "lever[" in state or "half=lower" in state:
                    below = grid.get((x, y-1, z))
                    self.assertTrue(covered(self.shape(below, "collision")) if below else y == form["surface"][z][x], (key, state))
                elif "_sign[" in state:
                    self.assertTrue((x, y-1, z) in grid or y == form["surface"][z][x], (key, state))

    def test_lift_deck_rides_the_whole_shaft_without_touching_anything(self):
        lift = self.forms["root_cable"]
        grid = {p: self.shape(s, "collision") for p, s in blocks(lift).items() if LIFT not in s}
        low, high = lift["markers"]["lift_low_center"], lift["markers"]["lift_high_center"]
        solid = np.array([(x+a/16, y+b/16, z+c/16, x+e/16, y+f/16, z+g/16)
                          for (x, y, z), boxes in grid.items() for a, b, c, e, f, g in boxes])
        radius, steps = 1.491, (high[1]-low[1])*4
        for step in range(steps+1):
            x, y, z = [a + (b-a)*step/steps for a, b in zip(low, high)]
            first = np.array([x+.5-radius, y-.25, z+.5-radius])
            last = np.array([x+.5+radius, y+2.05, z+.5+radius])
            hit = solid[(solid[:, :3] < last-1e-6).all(axis=1) & (solid[:, 3:] > first+1e-6).all(axis=1)]
            self.assertEqual(hit.tolist(), [], step)

    def test_only_the_lift_names_landings_and_they_cover_both_stations(self):
        for key, form in self.forms.items():
            self.assertEqual(bool(form["landings"]), key == "root_cable", key)
        lift = self.forms["root_cable"]
        for name, (x0, z0, x1, z1, y) in zip(("lower_entry", "upper_entry"), lift["landings"]):
            x, h, z = lift["markers"][name]
            self.assertTrue(x0 <= x <= x1 and z0 <= z <= z1 and h == y, name)
            # 站台石脚都在整平的范围里。
            feet = {(a, c) for (a, b, c) in blocks(lift) if b in (y-1, y-2) and (a < 2 if y else a > 12)}
            self.assertTrue(feet and all(x0 <= a <= x1 and z0 <= c <= z1 for a, c in feet), name)

    def test_raft_berth_stays_open_water(self):
        landing = self.forms["reed_landing"]
        x, y, z = landing["markers"]["raft"]
        grid = blocks(landing)
        self.assertFalse(any((x+a, y+h, z+b) in grid for a in (-1, 0, 1) for b in (-1, 0, 1) for h in (-1, 0, 1)))


if __name__ == "__main__":
    unittest.main()
