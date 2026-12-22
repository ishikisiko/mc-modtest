"""Test the visible tapered solids, never the three non-rendering gait proxies."""
import math
import unittest
from functools import lru_cache

from tools.beastgen import cuboid
from tools.beastgen.undead import FACES, appearance, build_model, clips, corners, source
from tools.gen_undead_roster import variants


def delta(a, b):
    return tuple(x-y for x, y in zip(a, b))


def dot(a, b):
    return a[0]*b[0] + a[1]*b[1] + a[2]*b[2]


def cross(a, b):
    return a[1]*b[2]-a[2]*b[1], a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0]


def unit(v):
    length = math.hypot(*v)
    return tuple(x/length for x in v)


class Solid:
    def __init__(self, box, matrix):
        self.bone, self.material = box["bone"], box["material"]
        self.points = [cuboid.mat_apply(matrix, v) for v in corners(box)]
        self.low = tuple(map(min, zip(*self.points)))
        self.high = tuple(map(max, zip(*self.points)))
        self.planes = []
        self.samples = []
        for face, uv in zip(FACES, box["uv"]):
            a, b, c, d = [self.points[k] for k in face]
            axis = unit(cross(delta(b, a), delta(d, a)))
            if dot(axis, delta(self.points[7-face[0]], a)) > 0:
                axis = tuple(-v for v in axis)
            self.planes.append((axis, dot(axis, a)))
            if uv:
                self.samples.append(tuple((w+x+y+z)/4 + n*.01 for w, x, y, z, n in zip(a, b, c, d, axis)))
        self.edges = []
        for i in range(8):
            for j in (1, 2, 4):
                if i & j:
                    continue
                edge = unit(delta(self.points[i+j], self.points[i]))
                if not any(abs(dot(edge, prior)) > .9999999 for prior in self.edges):
                    self.edges.append(edge)

    def contains(self, point):
        return all(dot(axis, point) <= limit + .00001 for axis, limit in self.planes)

    def crosses(self, start, end):
        """Clip the entire test segment against the six face planes."""
        lo, hi = 0, 1
        for normal, limit in self.planes:
            a, b = dot(normal, start)-limit, dot(normal, end)-limit
            if min(a, b) > 0:
                return False
            if a > 0:
                lo = max(lo, a/(a-b))
            elif b > 0:
                hi = min(hi, a/(a-b))
        return lo <= hi

    def touches(self, other):
        """Separating axes: AABB filter, face normals and crossed edge directions."""
        if any(x < b-.0001 or y < a-.0001 for a, x, b, y in zip(self.low, self.high, other.low, other.high)):
            return False
        axes = [axis for axis, _ in self.planes + other.planes]
        axes.extend(cross(a, b) for a in self.edges for b in other.edges)
        for axis in axes:
            left = [dot(axis, p) for p in self.points]
            right = [dot(axis, p) for p in other.points]
            if min(max(left)-min(right), max(right)-min(left)) < -.0001:
                return False
        return True


@lru_cache(maxsize=None)
def parts(name, tier="near", local=False):
    matrices = build_model(name).rest_matrices()
    return [Solid(box, cuboid.mat_identity() if local else matrices[box["bone"]])
            for box in source(name)[tier]]


def occupied(name, bone, point):
    return any(part.bone == bone and part.contains(point) for part in parts(name, local=True))


class UndeadGeometryTest(unittest.TestCase):
    def test_every_rendered_part_connects_to_the_body(self):
        for variant in variants():
            name = variant["id"]
            for tier in ("near", "far"):
                remaining = set(parts(name, tier))
                pending = [next(p for p in remaining if p.bone == "body")]
                remaining.remove(pending[0])
                while pending and remaining:
                    anchor = pending.pop()
                    joined = {p for p in remaining if anchor.touches(p)}
                    pending.extend(joined)
                    remaining.difference_update(joined)
                self.assertEqual([], [(p.bone, p.material) for p in remaining], (name, tier))

    def test_regional_relief_is_exposed_rather_than_buried_in_the_base(self):
        marks = {
            "引魂香客": "sealPaper", "笠下游猎": "strawMat",
            "裹沙客": "sandBlue", "流沙卫": "gold",
            "鲛绡怨魂": "coral", "鲨齿猎手": "tooth",
            "虫甲蛊奴": "beetleLite", "菌巢枯骨": "fungusCap",
            "雪关斥候": "furTrim", "霜玉骸弓": "glacier",
            "镇符道人": "sealPaper", "鹿角林卫": "antler",
            "听岚剑侍": "heliotrope", "镇山石卫": "stoneCloud",
            "赤莲煞姬": "petals", "夜枭猎手": "ravenTip",
            "镇陵剑俑": "clayFace", "陵门守骨": "tombRune",
        }
        for name, spec in appearance()["variants"].items():
            mark = marks[spec["design"]]
            solids = parts(name)
            visible = any(not any(other.contains(q) for other in solids if p is not other)
                          for p in solids if p.bone == "head" and p.material == mark for q in p.samples)
            self.assertTrue(visible, (name, mark))

    def test_shoulders_connect_the_ribcage_to_both_arms(self):
        for v in variants():
            boxes = parts(v["id"])
            for side in ("left", "right"):
                self.assertTrue(any(a.touches(b) for a in boxes if a.bone == "body"
                                    for b in boxes if b.bone == "arm_" + side), (v["id"], side))

    def test_cranium_connects_directly_to_the_neck(self):
        for v in variants():
            boxes = parts(v["id"])
            neck = [p for p in boxes if p.bone == "body" and p.low[1] < -22 and p.low[0] < 0 < p.high[0]]
            self.assertTrue(any(a.touches(b) for a in neck for b in boxes if b.bone == "head"), v["id"])

    def test_every_variant_has_individually_authored_geometry(self):
        data = appearance()["variants"]
        self.assertEqual({v["id"] for v in variants()}, set(data))
        for family in ("corpse", "archer"):
            shapes = []
            for v in variants():
                if v["family"] == family:
                    name = v["id"]
                    model = build_model(name)
                    self.assertFalse(model.problems(), name)
                    self.assertEqual(.5, model.scale)
                    shapes.append(tuple(tuple(b.points) for b in parts(name, local=True)
                                        if b.bone in ("head", "body")))
            self.assertEqual(9, len(set(shapes)), family)

    def test_every_skull_has_recessed_eye_sockets_and_nasal_cavity(self):
        for v in variants():
            if v["family"] != "archer":
                continue
            name = v["id"]
            for x in (-3.5, 3.5):
                self.assertFalse(occupied(name, "head", (x, -7.75, -6.8)), name)
                self.assertTrue(occupied(name, "head", (x, -7.75, -5.9)), name)
                self.assertTrue(occupied(name, "head", (x, -10.3, -7.31)), name)
            self.assertFalse(occupied(name, "head", (0, -5.3, -7.03)), name)
            self.assertTrue(occupied(name, "head", (0, -5.3, -6.5)), name)
            for x in (-1.65, 1.65):
                self.assertTrue(occupied(name, "head", (x, -5.3, -7.03)), name)

    def test_every_ribcage_has_a_passage_from_front_to_back(self):
        for v in variants():
            if v["family"] == "archer":
                name = v["id"]
                torso = [p for p in parts(name, local=True) if p.bone == "body"]
                for y in (-14.6, -10.7):
                    # Some carry a diagonal strap in front of the quiver. Look straight
                    # through both intercostal spaces and from either side of that strap.
                    openings = [(x, slant) for x in range(-4, 5) for slant in (0, 1, -1, 2, -2)
                                if not any(p.crosses((x-slant, y, -5.5), (x+slant, y, 5.5))
                                           for p in torso)]
                    self.assertTrue(openings, (name, y))

    def test_forearm_bones_are_separated_and_join_a_solid_palm(self):
        for v in variants():
            if v["family"] != "archer":
                continue
            name = v["id"]
            model = build_model(name)
            for side in ("left", "right"):
                bone = "forearm_" + side
                target = model.bone("hand_" + side).pivot
                axis = unit(target)
                across = unit(cross(axis, (0, 1, 0) if abs(axis[2]) > .87 else (0, 0, 1)))
                self.assertFalse(occupied(name, bone, tuple(v/3 for v in target)), (name, side))
                for sign in (-1, 1):
                    probe = tuple(q/3 + sign*n for q, n in zip(target, across))
                    self.assertTrue(occupied(name, bone, probe), (name, side))
                self.assertTrue(occupied(name, "hand_" + side, (0, 0, 0)), name)

    def test_all_soles_stay_on_the_existing_ground_plane(self):
        for v in variants():
            for tier in ("near", "far"):
                for side in ("left", "right"):
                    feet = [p for p in parts(v["id"], tier) if p.bone == "leg_" + side]
                    self.assertAlmostEqual(24, max(p.high[1] for p in feet), places=4, msg=v["id"])

    def test_idle_never_changes_attack_arm_aim(self):
        for v in variants():
            idle = next(c for c in clips(build_model(v["id"]), None) if c.name == "idle")
            for key in idle.keys:
                self.assertFalse(set(key.pose) - {"head"}, v["id"])
