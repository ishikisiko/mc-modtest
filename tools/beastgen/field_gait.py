"""Bake foot placement into native channels. Runtime only samples the finished clips."""

from math import cos, hypot, pi, sin, tau

from . import anim, cuboid, two_link


def _leg_pose(model, leg, parent, target, roll):
    """Solve against the posed parent, keeping a planted sole level in world space."""
    hip = model.bone(leg.hip).pivot
    a, b = model.bone(leg.knee).pivot, model.bone(leg.foot).pivot
    inverse = cuboid.mat_inverse_rigid(parent)
    point = cuboid.mat_apply(inverse, target)
    ray = tuple(p - h for p, h in zip(point, hip))
    distance = hypot(*ray)
    # The pivot can slide slightly inside a shoulder socket. Never stretch a
    # segment or flip through a perfectly straight knee at the stride limits.
    length = max(abs(hypot(*a) - hypot(*b)) + 0.001, min(distance, (hypot(*a) + hypot(*b)) * 0.998))
    reach = tuple(v * length / distance for v in ray)
    rest = tuple(x + y for x, y in zip(a, b))
    projection = sum(x * y for x, y in zip(a, rest)) / sum(k * k for k in rest)
    pole = tuple(x - projection * y for x, y in zip(a, rest))
    upper, lower = two_link.solve(a, b, reach, pole)
    to_foot = cuboid.mat_mul(parent, cuboid.mat_mul(upper, lower))
    flat = cuboid.mat_mul(cuboid.mat_inverse_rigid(to_foot), cuboid.mat_rot_zyx(roll, 0, 0))
    pose = {
        leg.hip: {"rotation": two_link.degrees(upper)},
        leg.knee: {"rotation": two_link.degrees(lower)},
        leg.foot: {"rotation": two_link.degrees(flat)},
    }
    if abs(distance - length) > 0.0001:
        x, y, z = (v - w for v, w in zip(ray, reach))
        pose[leg.hip]["position"] = (x, -y, z)
    return pose


def plant(model, pose, phase=None, running=False):
    """Plant opposite diagonals; successive leg pairs pick up at staggered phases."""
    rig = model.rig
    parents = anim.posed_matrices(model, anim.pose_offsets(pose))
    planted = 0.5 if running else 7 / 12
    stride = rig.stride * (1.17 if running else 1)
    lift = rig.lift * (1.27 if running else 1)
    for leg in rig.legs:
        x, y, z = rig.bones[leg.foot]["origin"]
        roll = 0
        if phase is not None:
            offset = 0.5 if leg.side > 0 else 0
            if len(rig.legs) > 4:
                offset += leg.row * (0.467 if running else 0.43)
            elif running and rig.name in (
                "leafneck_muntjac",
                "moss_horn_antelope",
                "windridge_frost_wolf",
                "pine_smoke_fox",
            ):
                offset = 0.5 * leg.row + offset * 0.26
            else:
                offset += 0.5 * leg.row
            t = (phase + offset) % 1
            if t < planted:
                z -= stride * (2 * t / planted - 1)
            else:
                swing = (t - planted) / (1 - planted)
                arc = sin(pi * swing) ** 2
                z -= stride * cos(pi * swing)
                y += lift * arc
                x += leg.side * lift * arc * (0.49 if len(rig.legs) > 4 else 0.13)
                roll = -0.24 * sin(tau * swing) * arc
        parent = parents[model.bone(leg.hip).parent]
        pose.update(_leg_pose(model, leg, parent, (16 * x, 24 - 16 * y, -16 * z), roll))
    return pose
