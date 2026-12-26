"""检查换瓦后的实际墙头、屋盖和市厅接巷，含非整块构件的格内高度。"""
import unittest

import numpy as np

from tools.architecture_kit import Piece
from tools.architecture_kit.catalogue import from_state
from province_capitals.quarters.banks import sail
from province_capitals.quarters.district import District
from province_capitals.quarters.kit import FLAG, HANGING_CHAIN
from province_capitals.quarters.market import residential
from province_capitals.quarters.neighbourhood import market_steps
from province_capitals.regional.v2.buildings import Building
from province_capitals.regional.v2.city import Capital, load_city
from province_capitals.regional.v2.common import AIR, point
from province_capitals.renovation.steps import tread


class StreetHouseTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.city = load_city("donghuang")
        cls.capital = Capital(cls.city)

    def district(self, cells, **details):
        return District({"region_id": "donghuang", **details}, np.full((64, 64), 6), 32, cells.get, set())

    def house(self, name, facing):
        row = next(b for b in self.city["buildings"] if b["id"] == name)
        source = dict(row, facing=facing, position=[32, 7, 32])
        plan = Building(source, self.capital.style, self.city["construction"], self.capital.library).build()
        cells = {point(source, *pos): state for pos, (state, _, _) in plan.cells.items() if state != AIR}
        w = self.district(cells, buildings=[plan.summary()])
        residential(w, name)
        w.seat_lintels()
        for pos, state in cells.items():
            if any(part in state for part in ("_door[", "_bed[", "stone_brick_stairs[")):
                self.assertEqual(state, w.get(pos), pos)
        for level, floor in plan.coverage.items():
            for u, v in floor - plan.interiors[level]:
                x, y, z = point(source, u, plan.storey * level + plan.wall_height, v)
                self.assertEqual(w.k.plank, w.get((x, y - 1, z)))
                state = w.get((x, y, z))
                self.assertTrue(state, (name, x, y, z))
                if state.startswith("@") or from_state(state):
                    self.assertEqual(0, self.bottom(w, state), (name, x, y, z))
        return w, plan

    @staticmethod
    def bottom(w, state):
        piece = from_state(state)
        if piece:
            return min(box[1] for box in piece.oriented)
        code = state[1:].rsplit("/", 1)[0]
        return min(box[2] for box in w.k.parts[code][1])

    def test_l_court_keeps_inner_yard_open_in_every_facing(self):
        for facing in ("north", "south", "east", "west"):
            w, plan = self.house("house_015", facing)
            for u in range(9, 14):
                for v in range(9, 14):
                    for h in range(plan.wall_height - 1, 12):
                        self.assertIsNone(w.get(point(plan.source, u, h, v)), (facing, u, h, v))

    def test_low_shop_has_no_upper_floor_beams_and_preserves_stairwell(self):
        for name, facing in (("house_001", "north"), ("house_031", "south"), ("house_003", "east")):
            w, plan = self.house(name, facing)
            for u, v in plan.coverage[0] - plan.coverage[1]:
                pos = point(plan.source, u, plan.storey + plan.wall_height - 1, v)
                # 03 号的二楼出檐伸到低屋上方，檐梁必须顶住上面的瓦。
                if w.get(pos) in w.k.lintels:
                    x, y, z = pos
                    roof = w.get((x, y + 1, z))
                    self.assertIsNotNone(roof, (name, pos))
                    self.assertEqual(0, self.bottom(w, roof), (name, pos))
            for flight in plan.stairs:
                for u, y, v in flight["steps"]:
                    for height in (1, 2):
                        self.assertIsNone(w.get(point(plan.source, u, y + height, v)))

    def test_lintels_touch_their_supports_and_hangers_but_leave_bays_open(self):
        w = self.district({})
        joints = (w.k.wall, w.k.grille(0), w.k.grille(1, light=False), w.k.post(),
                  w.k.bracket(1), w.k.haunch(3), w.k.light(), HANGING_CHAIN)
        for x, below in enumerate(joints):
            w.put(x, 7, 1, below)
            w.put(x, 8, 1, w.k.beamx(x % 4))
            w.put(x, 9, 1, w.k.beamx(x % 4, True))
        w.put(8, 8, 1, w.k.beamx(0))
        w.put(9, 7, 1, w.k.goods(0))
        w.put(9, 8, 1, w.k.beamx(0))
        w.seat_lintels()
        for x, below in enumerate(joints):
            self.assertEqual(below, w.get((x, 7, 1)))
            for y in (8, 9):
                self.assertEqual(0, self.bottom(w, w.get((x, y, 1))))
        for x in (8, 9):
            self.assertEqual(w.k.beamx(0), w.get((x, 8, 1)))

    def test_market_and_hall_canopies_turn_the_same_sloping_cloth_at_both_ends(self):
        for cloth, span in (("canvas", 7), ("indigo", 16)):
            p = self.district({}).frame(24, 7, 24, 1)
            sail(p, span, cloth)
            for x in range(-2, 3):
                self.assertEqual(Piece(cloth, "drape", 3), from_state(p.get(x, 6, 1)))
                self.assertEqual(Piece(cloth, "drape", 1), from_state(p.get(x, 6, span-1)))
                for v in range(2, span-1):
                    self.assertEqual(Piece(cloth, "canopy", 3), from_state(p.get(x, 6, v)))

    def test_hall_stairs_match_the_lane_across_each_row_and_support_all_lamps(self):
        path = [[10, 10 - i // 2, 10 + i] for i in range(8)]
        lane = {(x, feet - 1, z): tread(FLAG) if z % 2 else FLAG for x, feet, z in path}
        w = self.district(lane, access_paths=[{"building_id": "market", "points": path}])
        market_steps(w)
        for x, feet, z in path[:7]:
            for u in range(9, 16):
                self.assertEqual(lane[x, feet - 1, z], w.get((u, feet - 1, z)))
                for y in range(6, feet - 1):
                    self.assertEqual(w.k.foot, w.get((u, y, z)))
                if u in (9, 15) and z in (10, 16):
                    self.assertEqual(w.k.coping(0), w.get((u, feet, z)))
                    self.assertEqual((0, 13, 0, 16, 16, 16), w.k.parts["foundationCap"][1][-1][1:])
                    self.assertEqual(Piece("dressed", "foot").state(), w.get((u, feet + 1, z)))
                    self.assertEqual(Piece("dressed", "lantern").state(), w.get((u, feet + 2, z)))
                else:
                    self.assertIsNone(w.get((u, feet, z)))
        self.assertNotIn((15, 6, 17), w.changes)
