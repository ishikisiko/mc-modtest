"""Field model authoring in the catalogue's rest space (+Y up, +Z forward, blocks)."""

from __future__ import annotations

import math
from dataclasses import dataclass

from . import cuboid

SIDES = ((-1, "left"), (1, "right"))


@dataclass(frozen=True)
class Leg:
    hip: str
    knee: str
    foot: str
    side: int
    row: int


def center(box):
    return box["transform"][12:15]


def xyz(values):
    x, y, z = values
    return 16 * x, -16 * y, -16 * z


class Rig:
    """Rebind existing solids and add anatomical parts before the surface is built.

    Source indices always address the unmodified catalogue. Reparenting a bone or
    moving its joint never moves its bind-pose vertices.
    """

    def __init__(self, name, data):
        self.name = name
        self.data = data
        self.bones = {b["name"]: b for b in data["bones"]}
        self.original = {k: list(b["boxes"]) for k, b in self.bones.items()}
        self.legs = []
        self.stride = 0
        self.lift = 0
        self.grain = {}
        self.distance = 26

    def joint(self, name, parent, origin):
        if name not in self.bones:
            self.bones[name] = {"name": name, "boxes": []}
        self.bones[name].update(parent=parent, origin=origin)
        return name

    def torso(self, origin):
        if "body" not in self.bones:
            self.joint("body", "root", origin)
            self.bones["body"]["boxes"] = self.bones["root"]["boxes"]
            self.bones["root"]["boxes"] = []
            self.original["body"] = self.original["root"]
            for bone in self.bones.values():
                if bone["parent"] == "root" and bone["name"] != "body":
                    bone["parent"] = "body"
        else:
            self.bones["body"]["origin"] = origin

    def ordered(self):
        # Reparented catalogue bones may now have an author-defined parent.
        ordered = {}
        while len(ordered) != len(self.bones):
            before = len(ordered)
            for name, bone in self.bones.items():
                if bone["parent"] is None or bone["parent"] in ordered:
                    ordered[name] = bone
            if len(ordered) == before:
                raise ValueError(f"{self.name} 骨骼缺少父级或存在循环：{self.bones.keys() - ordered.keys()}")
        return list(ordered.values())

    def take(self, parent, indices, target=None):
        """Detach original model elements; optionally assign them to a new joint."""
        for i in indices:
            box = self.original[parent][i]
            self.bones[parent]["boxes"].remove(box)
            if target:
                self.bones[target]["boxes"].append(box)

    def split(self, parent, name, origin, indices):
        self.joint(name, parent, origin)
        self.take(parent, indices, name)
        return name

    def box(self, bone, material, pos, size, rot=(0, 0, 0), *, fine=False, taper=1):
        """A solid with optional local +Y taper. Only small relief is near-only."""
        m = cuboid.bone_matrix(pos, tuple(map(math.radians, rot)), size)
        matrix = [m[row][col] for col in range(4) for row in range(4)]
        box = {"transform": matrix, "material": material, "fine": fine, "taper": taper}
        self.bones[bone]["boxes"].append(box)
        return box

    def beam(self, bone, material, start, end, width, depth=None, *, taper=1, fine=False):
        """Orient a hard-edged spar along the joint vector; overlap at both ends."""
        x, y, z = (b - a for a, b in zip(start, end))
        length = math.hypot(x, y, z)
        middle = tuple((a + b) / 2 for a, b in zip(start, end))
        pitch = math.degrees(math.atan2(z, math.hypot(x, y)))
        roll = math.degrees(math.atan2(-x, y))
        return self.box(
            bone,
            material,
            middle,
            (width, length + width * 0.28, depth or width),
            (pitch, 0, roll),
            fine=fine,
            taper=taper,
        )

    def leg(self, name, side, row, hip, knee, ankle, *, parent="body"):
        """Return a proximal, distal and independent foot joint for the gait solver."""
        upper = self.joint(name, parent, hip)
        lower = self.joint("shin_" + name, upper, knee)
        foot = self.joint("sole_" + name, lower, ankle)
        self.legs.append(Leg(upper, lower, foot, side, row))
        return upper, lower, foot

    def steps(self, stride, lift):
        # Half of the planted sweep and vertical swing clearance, both in blocks.
        self.stride = stride
        self.lift = lift


def rotations(angles):
    return {bone: {"rotation": v} for bone, v in angles.items()}


def translate(pose, bone, x=0, y=0, z=0):
    pose.setdefault(bone, {})["position"] = (x, y, z)
