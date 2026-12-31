"""实际树形与场地组合后，检查干路、桥上下层和水槽。"""
from collections import deque
import json
from pathlib import Path
import unittest

from tools.ningyuan_tree import sanctuaries as s


SIDES = ((0, -1), (1, 0), (0, 1), (-1, 0))
WATER_BANKS = [(0, -1, 0)] + [(dx, 0, dz) for dx, dz in SIDES]
ORCHARD = Path(__file__).resolve().parents[2] / "src/main/resources/data/yuanxian/orchard"


def tree_cells(court, shape):
    rx, ry, rz = court.root
    for y, layer in enumerate(shape["layers"]):
        for z, row in enumerate(layer):
            for x, part in enumerate(row):
                if part == ".":
                    continue
                i, j = x + shape["x0"], z + shape["z0"]
                if court.form >= 4:
                    i = -i
                for _ in range(court.form % 4):
                    i, j = -j, i
                yield rx + i, ry + y, rz + j


def walkable(court, tree):
    # 平地按脚下方块的顶面通行，台阶只在顺着朝向的一端比另一端高一格。
    solids = {(x, y, z): state for (x, z), (y, state) in court.ground.items()}
    solids.update(court.blocks)
    pieces = court.frame.pieces
    occupied = set(solids) | set(pieces) | set(tree)
    paths = {}
    for (x, y, z), block in solids.items():
        if block not in (s.GRASS, s.PAVE, s.ROCK, s.WALL):
            continue
        p = x, y + 1, z
        if p not in occupied and (x, y + 2, z) not in occupied:
            paths[p] = None
        elif p in pieces and pieces[p].cut == "stair" and all((x, y + h, z) not in occupied for h in (2, 3)):
            paths[p] = pieces[p].turn

    def edge(p, direction):
        turn = paths[p]
        if turn is None:
            return p[1]
        if direction == turn:
            return p[1] + 1
        if direction == (turn + 2) % 4:
            return p[1]
        return None

    seen = {court.entry}
    queue = deque(seen)
    while queue:
        p = queue.popleft()
        x, y, z = p
        for direction, (dx, dz) in enumerate(SIDES):
            level = edge(p, direction)
            if level is None:
                continue
            for dy in (-1, 0, 1):
                q = x + dx, y + dy, z + dz
                if q in paths and q not in seen and edge(q, (direction + 2) % 4) == level:
                    seen.add(q)
                    queue.append(q)
    return seen


class OrchardSanctuariesTest(unittest.TestCase):
    def test_dry_route_to_each_guard_and_tree(self):
        forms = json.loads((ORCHARD / "forms.json").read_text())
        guard = json.loads((ORCHARD / "rules.json").read_text())["guard"]
        for make in (s.stone_cleft, s.well_court, s.hanging_court):
            for other in (False, True):
                m = make(other)
                with self.subTest(court=m.name, other=other):
                    tree = set(tree_cells(m, forms[str(m.tier)]))
                    seen = walkable(m, tree)
                    rx, ry, rz = m.root
                    # 大树的正中根格藏在树干里。按 NingyuanRootBlock.rootAt 可点击的外层木块检查。
                    trunks = [(x, z) for x, y, z in tree
                              if y == ry and abs(x - rx) <= 2 and abs(z - rz) <= 2]
                    self.assertTrue(any((x + dx, ry, z + dz) in seen for x, z in trunks for dx, dz in SIDES))
                    inner, outer = guard["spawn_inner"], guard["spawn_outer"]
                    self.assertTrue(any(y == ry and inner**2 <= (x - rx)**2 + (z - rz)**2 <= outer**2
                                        for x, y, z in seen))
                    if m.tier > 1:
                        # 两种精英在方块中心落地时，碰撞箱会跨过四边和四角。
                        self.assertTrue(any(
                            y == ry and inner <= max(abs(x - rx), abs(z - rz))
                            and (x - rx)**2 + (z - rz)**2 <= outer**2
                            and all((x + dx, y, z + dz) in seen for dx in (-1, 0, 1) for dz in (-1, 0, 1))
                            for x, y, z in seen), "树旁没有足够宽的精英落脚点")
                    if m.tier == 2:
                        self.assertIn((0, 1, 1), seen)
                    if m.tier == 3:
                        self.assertIn((-7, 1, 6), seen)
                        self.assertIn((-7, 11, 6), seen)
                        self.assertIn((11, 11, -3), seen)
                        self.assertIn((-6, 1, -5), seen)

    def test_columns_bear_on_the_terrace_even_at_the_edge_of_a_court(self):
        for make in (s.stone_cleft, s.well_court, s.hanging_court):
            for other in (False, True):
                m = make(other)
                for (x, y, z), piece in m.frame.pieces.items():
                    if piece.cut in ("foot", "plinth"):
                        self.assertEqual(y - 1, m.ground[x, z][0], (m.name, other, x, y, z))

    def test_water_sources_have_a_bed_and_closed_banks(self):
        for make in (s.stone_cleft, s.well_court, s.hanging_court):
            for other in (False, True):
                m = make(other)
                for (x, y, z), state in m.blocks.items():
                    if state != s.WATER:
                        continue
                    for dx, dy, dz in WATER_BANKS:
                        a, b, c = x + dx, y + dy, z + dz
                        self.assertTrue((a, b, c) in m.blocks or m.ground[a, c][0] >= b,
                                        (m.name, other, "水槽缺口", a, b, c))
