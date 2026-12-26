"""Retarget the authored player sword, spear and fist poses to each NPC skeleton.

Timing and pose intent remain owned by combat_data/gen_sword_pal_anims. This adapter owns
NPC joint rest-pose removal, elbow bend, grounded feet and grip bones, not attack balance.
"""
from __future__ import annotations

import math
from .. import gen_sword_pal_anims as sword
from ..beastgen import anim, cuboid

ELBOW = {"right": -8.0, "left": -40.0}
OFF_HAND_SHOULDER_WEIGHT = 0.55


def add_grips(model):
    for side in ("right", "left"):
        bone, hand = model.cube(f"hand_{side}")
        center = tuple(hand.origin[i] + hand.size[i] / 2 for i in range(3))
        model.bones.append(cuboid.Bone(f"grip_{side}", bone.name, center))
    shoulder = model.bone("arm_right").pivot
    model.bones.append(cuboid.Bone("sword_stowed", "body", (shoulder[0] * .65, -4.0, 7.5), (180, 0, -18)))


def _euler(matrix):
    # ModelPart rotationZYX. Clamp roundoff at gimbal poles.
    y = math.asin(max(-1.0, min(1.0, -matrix[2][0])))
    if abs(math.cos(y)) > 1e-7:
        x, z = math.atan2(matrix[2][1], matrix[2][2]), math.atan2(matrix[1][0], matrix[0][0])
    else:
        x, z = math.atan2(-matrix[1][2], matrix[1][1]), 0
    return tuple(math.degrees(v) for v in (x, y, z))


def _rotation(values):
    return cuboid.mat_rot_zyx(*(math.radians(v) for v in values))


def _offset(model, name, rotation):
    return {"rotation": tuple(rotation[i] - model.bone(name).rotation[i] for i in range(3))}


def pose(model, player_pose, table=sword.BASIC_SWORD):
    p = player_pose
    hip = model.bone("body").pivot
    rotated_hip = cuboid.mat_apply_dir(_rotation(p["body"]), hip)
    # Rotate around the hip instead of the NPC root's feet pivot.
    delta = tuple(hip[i] - rotated_hip[i] for i in range(3))
    x, y, z = p["body_pos"]
    out = {
        "root": {"rotation": tuple(p["body"]),
                 "position": (delta[0] + x / model.scale, -delta[1] + y / model.scale, delta[2] + z / model.scale)},
        "body": _offset(model, "body", (0, 0, 0)),
        "head": _offset(model, "head", p["head"]),
    }
    correction = sword._r4("x", -ELBOW["right"])
    if table.two_handed:
        correction = _shaft_arm(model, out, "right", p["right_arm"])
        _shaft_arm(model, out, "left", p["left_arm"])
    for side in ("right", "left"):
        if not table.two_handed:
            shoulder = list(p[f"{side}_arm"])
            if not table.worn and side == "left" and not table.projected:
                shoulder[0] *= OFF_HAND_SHOULDER_WEIGHT
            bend = -14.0 if table.worn else ELBOW[side]
            out[f"arm_{side}"] = _offset(model, f"arm_{side}", shoulder)
            out[f"forearm_{side}"] = _offset(model, f"forearm_{side}", (bend, 0, 0))
        out[f"leg_{side}"] = _offset(model, f"leg_{side}", p[f"{side}_leg"])
    # 手持兵器按掌心定位。腕骨消去前臂的弯曲，保持玩家动作里原有的武器朝向。
    if not table.worn:
        ix, iy, iz = p["right_item"]
        rig = sword.weapon_rig(table)
        display_rotation = sword._chain(*rig.display)
        for i in range(3):
            for j in range(3):
                display_rotation[i][j] /= rig.display_scale
            display_rotation[i][3] = 0
        wrist = sword._chain(correction, sword._r4("x", -90), sword._r4("y", 180),
                             sword._r4("z", -iy), sword._r4("y", -iz), sword._r4("x", -ix), display_rotation)
        out["grip_right"] = {"rotation": _euler(wrist)}
    # Correct the longer NPC legs using their real cube corners, independently for each look.
    offsets = {}
    temp = anim.Clip("pose", 1, False, [anim.Key(0, out, "linear")])
    for name, target, frames in temp.channels():
        anim.clip_offsets([(name, target, frames)], 1, False, 0, into=offsets)
    matrices = anim.posed_matrices(model, offsets)
    lowest = max(cuboid.mat_apply(matrices[bone.name], (cube.origin[0] + dx * cube.size[0],
                       cube.origin[1] + dy * cube.size[1], cube.origin[2] + dz * cube.size[2]))[1]
                 for bone, cube in model.cubes() if bone.name.startswith("leg_")
                 for dx in (0, 1) for dy in (0, 1) for dz in (0, 1))
    px, py, pz = out["root"]["position"]
    out["root"]["position"] = (px, py + lowest - 24, pz)
    return out


def _aim(vector):
    """把局部向下的手臂转向给定向量，保留动作里的轴向扭转。"""
    x, y, z = vector
    return cuboid.mat_mul(sword._r4("x", math.degrees(math.atan2(z, y))),
                          sword._r4("z", -math.degrees(math.atan2(x, math.hypot(y, z)))))


def _shaft_arm(model, out, side, rotation):
    """玩家双手已在枪杆上。按每套修士实际肩宽和两节臂长反解，松手时也沿用原动作。"""
    arm, forearm = f"arm_{side}", f"forearm_{side}"
    hand = model.bone(f"grip_{side}").pivot
    joint = model.bone(forearm).pivot
    authored = _rotation(rotation)
    sign = 1 if side == "left" else -1
    target = list(cuboid.mat_apply_dir(authored, (sign / model.scale, 8 / model.scale, 0)))
    target[0] += sign * 5 / model.scale - model.bone(arm).pivot[0]
    # 肘部绕局部 X 轴弯曲，手掌向前的偏移也计入前臂长度。
    reach2 = sum(v * v for v in target) - hand[0] ** 2
    a, b = joint[1], math.hypot(hand[1], hand[2])
    cosine = (reach2 - a * a - b * b) / (2 * a * b)
    bend = math.degrees(-math.acos(max(-1.0, min(1.0, cosine))) - math.atan2(hand[2], hand[1]))
    bent = cuboid.mat_apply_dir(sword._r4("x", bend), hand)
    local = [u + v for u, v in zip(joint, bent)]
    aim = cuboid.mat_apply_dir(cuboid.mat_inverse_rigid(authored), target)
    shoulder = sword._chain(authored, _aim(aim), cuboid.mat_inverse_rigid(_aim(local)))
    out[arm] = _offset(model, arm, _euler(shoulder))
    out[forearm] = _offset(model, forearm, (bend, 0, 0))
    lower = cuboid.mat_mul(shoulder, sword._r4("x", bend))
    return cuboid.mat_mul(cuboid.mat_inverse_rigid(lower), authored)


def _clip(model, name, keys, ticks, loop=False, notes=None, table=sword.BASIC_SWORD):
    resolved = sword.resolve(keys, table)
    frames = []
    previous = None
    for half_tick in range(ticks * 2 + 1):
        tick = half_tick / 2
        current = pose(model, sword.sample(keys, resolved, tick), table)
        # Continuous Euler branches avoid an artificial 360-degree spin between samples.
        if previous:
            for bone, channels in current.items():
                if "rotation" in channels and bone in previous:
                    old = previous[bone].get("rotation", (0, 0, 0))
                    channels["rotation"] = tuple(v + 360 * round((old[i] - v) / 360)
                                                 for i, v in enumerate(channels["rotation"]))
        frames.append(anim.Key(tick / 20, current, "linear"))
        previous = current
    return anim.Clip(name, ticks / 20, loop, frames, notes or {})


def intercepts():
    """Offsets from the equipped weapon's ready pose. Actual attacks keep their own clips."""
    poses = {
        "brace": {"body": (12, -5, 0), "head": (-10, 0, 0), "leg_right": (13, 0, 0),
                  "leg_left": (-17, 0, 0), "arm_left": (-19, 7, 8)},
        "bound": {"body": (14, 0, 0), "head": (-9, 0, 0), "leg_right": (-38, 0, 0),
                  "leg_left": (29, 0, 0), "arm_left": (16, 0, 17)},
        "rise": {"body": (-8, 0, -6), "head": (7, 0, 4), "leg_right": (-23, 0, 0),
                 "leg_left": (17, 0, 0), "arm_left": (9, 0, 28)},
        "aim": {"body": (4, 11, 0), "head": (-4, -9, 0), "arm_right": (-70, 0, -20),
                "arm_left": (-42, 0, 0), "leg_right": (12, 0, 0), "leg_left": (-9, 0, 0)},
        "descend": {"body": (-3, 0, 0), "arm_left": (-8, 0, 21),
                    "leg_right": (14, 0, 0), "leg_left": (-12, 0, 0)},
    }
    for name, offsets in poses.items():
        pose = {bone: {"rotation": angles} for bone, angles in offsets.items()}
        yield anim.Clip("tactic_" + name, 1, False, [
            anim.Key(0, {}), anim.Key(.27, pose), anim.Key(.72, pose), anim.Key(1, {}),
        ])


def clips(model, table=sword.BASIC_SWORD):
    moves = sword.bind(table, sword.combat_styles()[table.style_id])
    result = []
    if not table.projected:
        ready = {sword.BASIC_SWORD.style_id: 'sword_ready', sword.BASIC_SPEAR.style_id: 'spear_ready',
                 sword.BASIC_FIST.style_id: 'fist_ready'}[table.style_id]
        result.append(_clip(model, ready, table.ready_idle, table.ready_idle_ticks, True, table=table))
    for move in moves:
        result.append(_clip(model, move.move_id.split(":", 1)[1], move.keys, move.total,
                            notes={"active": (move.active_start, move.active_end), "chain": move.chain_tick}, table=table))
    return result
