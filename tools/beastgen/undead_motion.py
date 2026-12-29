"""Pose the selected rigs at the existing server events. All reach solves run at export time."""
from __future__ import annotations

import math

from tools.gen_undead_roster import catalogue, entry
from . import anim, cuboid

# Distance along the local X axis of the bow, in half-scale model units.
FULL_DRAW = 20.4


def _sub(a, b):
    return tuple(x-y for x, y in zip(a, b))


def _dot(a, b):
    return sum(x*y for x, y in zip(a, b))


def _unit(v):
    length = math.hypot(*v)
    return tuple(x / length for x in v)


def _align(a, b):
    """Shortest rotation between two limb vectors, in the same parent space."""
    x, y, z = _unit(a)
    u, v, w = _unit(b)
    axis = (y*w-z*v, z*u-x*w, x*v-y*u)
    cosine = x*u + y*v + z*w
    if cosine < -.99999:
        raise ValueError("arm pose reverses a bone")
    out = cuboid.mat_identity()
    for i in range(3):
        j, k = (i+1) % 3, (i+2) % 3
        out[i][i] = cosine
        out[i][j] = -axis[k]
        out[i][k] = axis[j]
        for h in range(3):
            out[i][h] += axis[i] * axis[h] / (1 + cosine)
    return out


def _degrees(m):
    return tuple(map(math.degrees, (math.atan2(m[2][1], m[2][2]),
                                    math.atan2(-m[2][0], math.hypot(m[0][0], m[1][0])),
                                    math.atan2(m[1][0], m[0][0]))))


def _arm(model, side, wrist, pole):
    """Find the elbow circle from the actual humerus and forearm; never stretch either bone."""
    arm, fore, hand = ("arm_" + side, "forearm_" + side, "hand_" + side)
    a, b = model.bone(fore).pivot, model.bone(hand).pivot
    ray = _sub(wrist, model.bone(arm).pivot)
    length = math.hypot(*ray)
    direction = _unit(ray)
    bend = _unit(_sub(pole, [v*_dot(pole, direction) for v in direction]))
    reach = (_dot(a, a) + length*length - _dot(b, b)) / (2*length)
    radius = math.sqrt(_dot(a, a) - reach*reach)
    elbow = [v*reach + p*radius for v, p in zip(direction, bend)]
    upper = _align(a, elbow)
    lower = _align(b, cuboid.mat_apply_dir(cuboid.mat_inverse_rigid(upper), _sub(ray, elbow)))
    palm = cuboid.mat_inverse_rigid(cuboid.mat_mul(upper, lower))
    return {arm: _degrees(upper), fore: _degrees(lower), hand: _degrees(palm)}


def _rotations(**angles):
    return {key: {"rotation": value} for key, value in angles.items()}


def _absolute(model, angles):
    return _rotations(**{k: _sub(v, model.bone(k).rotation) for k, v in angles.items()})


def _aim(model, variant, runtime, draw):
    # In model space, forward is -Z. The fully drawn shaft passes through the
    # server's projectile origin at the exact eye drop and side offset it uses.
    units = 16 / model.scale
    x = runtime["muzzle_side"]*units - 5*(1-draw)
    height = (variant["physical"]["eye_height"] - runtime["muzzle_drop"])*units
    grip = runtime["muzzle_forward"]*units + 10*draw
    rest = -model.bone("upper_string").pivot[0]
    span = rest + (FULL_DRAW-rest)*draw
    yaw = 46
    pivot = model.bone("body").pivot
    inverse = cuboid.mat_rot_zyx(0, -math.radians(yaw), 0)

    def local(p):
        return cuboid.mat_apply_dir(inverse, p)

    def hand(z):
        return local(_sub((x, -height, -z), pivot))

    angles = {"body": (0, yaw, 0), "head": (0, -yaw, -3), "bow": (0, 90-yaw, 0),
              "fingers": (72, 0, 0)}
    angles.update(_arm(model, "left", hand(grip), local((1, .74, 0))))
    angles.update(_arm(model, "right", hand(grip-span), local((-1, .22, -1.2))))
    pose = _absolute(model, angles)
    pose.update(_tension(model, span))
    # At unit scale the arrow fits inside the grip. On release only the
    # projectile spawned by the server remains visible.
    pose["nocked_arrow"] = {"position": (FULL_DRAW-span, 0, 0), "scale": (32, 1, 1)}
    return pose


def _tension(model, span):
    strings = {}
    for bone in ("upper_string", "lower_string"):
        tip, y, _ = model.bone(bone).pivot
        pull = span + tip
        strings[bone] = {"rotation": (0, 0, math.degrees(math.atan(pull / -y))),
                         "scale": (1, math.hypot(y, pull) / abs(y), 1)}
    return strings


def _shot(model, variant, move):
    runtime = catalogue()["runtime"]
    start = move["turn_lock_tick"]
    ticks = move["strike_ticks"]
    rest = -model.bone("upper_string").pivot[0]
    pulls = [_aim(model, variant, runtime, k / 8) for k in range(9)]
    lifted = {bone: target for bone, target in pulls[0].items() if bone != "nocked_arrow"}
    release = {bone: target for bone, target in pulls[-1].items() if bone != "nocked_arrow"}
    keys = {0: {}}
    draw = min(12, start-.4)
    for i, tick in enumerate(ticks):
        # On a repeat, leave time for the string to return and the hand to reach
        # the relaxed string. Stretch the draw over the rest of the reload window.
        ready = tick-1 if i else start
        load = (ticks[i-1]+1.2 + ready)/2 if i else start-draw
        keys[load-.1] = lifted
        for k, pose in enumerate(pulls):
            keys[load + (ready-load)*k/8] = pose
        keys[tick-.1] = pulls[-1]
        keys[tick] = release
        # Angle and length interpolate separately in vanilla. Short release
        # segments keep the ends of the string touching between keyframes.
        for k in range(1, 9):
            span = FULL_DRAW + (rest-FULL_DRAW)*k/8
            keys[tick+.15*k] = {**release, **_tension(model, span)}
    keys[ticks[-1]+5] = {**release, **_tension(model, rest)}
    if move["lunge"]["up"]:
        # 跃起时收腿，落地前放下。
        tucked = _rotations(leg_left=(-34, 0, 0), leg_right=(26, 0, 0))
        for tick, pose in list(keys.items()):
            if move["lunge"]["tick"]+2 <= tick <= ticks[-1]+5:
                keys[tick] = {**pose, **tucked}
    keys[move["total_ticks"]-3] = {}
    return _move_clip(move, keys)


def _move_clip(move, poses):
    end = move["total_ticks"]
    poses[end] = {}
    return anim.Clip(move["animation"], end / 20, False,
                     [anim.Key(tick / 20, pose, "linear") for tick, pose in sorted(poses.items())])


def _melee(model, move):
    name = move["animation"]
    first, *follow = move["strike_ticks"]
    lock = move["turn_lock_tick"]
    wind = _rotations(body=(-9, -20, 2), head=(4, 12, 0), arm_right=(-35, -8, 21), arm_left=(-20, 4, -14))
    hit = _absolute(model, model.strike)
    recover = _rotations(body=(9, 8, 0), arm_right=(-13, 0, 0), arm_left=(-14, 0, 0))
    if name == "bow_sweep":
        wind = _rotations(body=(-3, -34, 0), arm_left=(-22, 0, -17), bow=(20, -6, 19))
        hit = _rotations(body=(3, 38, 0), arm_left=(-45, 23, 20), bow=(43, -12, -18))
        recover = _rotations(body=(1, 21, 0), arm_left=(-18, 0, 11), bow=(17, 0, -10))
    elif name == "weapon_sweep":
        wind = _rotations(body=(-6, -36, 0), arm_right=(-63, 11, 25), weapon=(-41, 0, 6))
        hit.update(_rotations(body=(7, 24, -3), arm_right=(-41, -12, -23), weapon=(-6, 16, 20)))
    elif name in ("pounce", "ice_pounce"):
        wind = _rotations(body=(20, 0, 0), head=(-14, 0, 0), arm_right=(5, 0, 15), arm_left=(6, 0, -15))
        hit.update(_absolute(model, {"body": (36, 0, 0), "head": (-24, 0, 0),
                                     "arm_left": (-82, -8, -10), "arm_right": (-82, 8, 10),
                                     "forearm_left": (-39, 0, 0), "forearm_right": (-39, 0, 0)}))
        recover = _rotations(body=(37, 0, 0), head=(-19, 0, 0), arm_right=(-44, 0, 0), arm_left=(-39, 0, 0))
    elif name == "ankle_sweep":
        wind = _rotations(body=(38, -24, 0), head=(-30, 12, 0), arm_right=(-43, 0, 16))
        hit.update(_rotations(body=(60, 18, 0), head=(-50, -10, 0), arm_right=(-79, 0, -32)))
    elif name == "gu_breath":
        wind = _rotations(body=(-15, 0, 0), head=(-22, 0, 0))
        hit = _rotations(body=(16, 0, 0), head=(7, 0, 0), arm_left=(3, 0, -19), arm_right=(4, 0, 17))
    elif name in ("spring", "hop", "uplift"):
        wind = _rotations(body=(26, 0, 0), head=(-20, 0, 0), arm_right=(16, 0, 14), arm_left=(16, 0, -14))
        reach = -150 if name == "uplift" else -84
        hit.update(_absolute(model, {"body": (8 if name == "uplift" else 34, 0, 0),
                                     "head": (-32 if name == "uplift" else -22, 0, 0),
                                     "arm_left": (reach, -8, -10), "arm_right": (reach, 8, 10),
                                     "forearm_left": (-24, 0, 0), "forearm_right": (-24, 0, 0)}))
        hit.update(_rotations(leg_left=(30, 0, 0), leg_right=(-22, 0, 0)))
        recover = _rotations(body=(30, 0, 0), head=(-16, 0, 0), arm_right=(-40, 0, 0), arm_left=(-36, 0, 0))
    elif name == "rush":
        wind = _rotations(body=(22, -14, 0), head=(-18, 10, 0), arm_right=(38, 0, 18), arm_left=(30, 0, -18))
        hit.update(_absolute(model, {"body": (40, 0, 0), "head": (-30, 0, 0),
                                     "arm_left": (-70, -8, -14), "arm_right": (-88, 8, 8),
                                     "forearm_left": (-30, 0, 0), "forearm_right": (-20, 0, 0)}))
        hit.update(_rotations(leg_left=(-28, 0, 0), leg_right=(34, 0, 0)))
        recover = _rotations(body=(24, 14, 0), head=(-12, 0, 0), arm_right=(-30, 0, 0), arm_left=(-26, 0, 0))
    elif name == "chop":
        wind = _rotations(body=(-12, -8, 0), arm_right=(-150, 6, 10), weapon=(-30, 0, 0))
        hit.update(_rotations(body=(20, 4, 0), arm_right=(-34, -6, -6), weapon=(10, 0, 0)))
    elif name == "bell":
        # 一手扶住胸前的铜铃，一手反复摇动。
        ring = [_rotations(body=(-6, turn, 0), head=(-14, -turn, 0), arm_left=(-46, 18, 0),
                           forearm_left=(-62, 0, 0), arm_right=(-96, 0, 10+turn), forearm_right=(-30, 0, 0))
                for turn in (-9, 9)]
        poses = {0: {}, lock: ring[0]}
        for tick in range(lock+5, move["strike_ticks"][-1]+1, 5):
            poses[tick] = ring[(tick-lock)//5 % 2]
        return _move_clip(move, poses)
    elif name == "twin_blades":
        drawn = {"blade_left": {"scale": (32, 32, 32)}, "blade_right": {"scale": (32, 32, 32)}}
        wind = _rotations(body=(-8, -26, 0), head=(4, 18, 0), arm_right=(-122, 10, 26), arm_left=(-58, 0, -30))
        first_cut = _rotations(body=(12, 26, 0), head=(-6, -16, 0), arm_right=(-38, -22, -20), arm_left=(-40, 0, -26))
        second_cut = _rotations(body=(14, -28, 0), head=(-6, 16, 0), arm_left=(-38, 22, 20), arm_right=(-30, 0, 24))
        lifted = _rotations(body=(-6, 22, 0), arm_left=(-124, -10, -24), arm_right=(-44, 0, 22))
        rest = _rotations(body=(8, -8, 0), arm_right=(-20, 0, 8), arm_left=(-20, 0, -8))
        end = move["strike_ticks"][-1]
        poses = {3: {}, 4: drawn, lock: {**wind, **drawn}, first: {**first_cut, **drawn},
                 end-7: {**lifted, **drawn}, end: {**second_cut, **drawn}, end+6: {**rest, **drawn},
                 move["total_ticks"]-3: drawn, move["total_ticks"]-2: {}}
        poses[0] = {}
        return _move_clip(move, poses)
    elif name in ("sand_sweep", "blood_grasp", "blood_lunge"):
        hit.update(_rotations(body=(7, 23, -6), arm_right=(-63, -9, -16)))
    elif name in ("tide_palm", "qi_palm"):
        wind = _rotations(body=(-10, -11, 0), forearm_right=(-54, 0, 0), forearm_left=(-51, 0, 0))
        hit.update(_rotations(arm_right=(-42, -12, -14), arm_left=(-42, 12, 14)))
    poses = {0: {}, lock: wind, move["windup_ticks"]-3: wind, first: hit}
    if move.get("once"):
        poses[move["strike_ticks"][-1]] = hit
        follow = []
    for tick in follow:
        poses[tick-7] = _rotations(body=(-6, 19, 0), arm_left=(-41, 0, -20), arm_right=(-26, 0, 14))
        poses[tick] = {**hit, **_rotations(body=(10, -15, 0), arm_left=(-65, 0, 12))}
    poses[move["strike_ticks"][-1]+5] = recover
    return _move_clip(move, poses)


def grounded_leg(model, bone, angle, lift):
    """Offset the hip by the rotated sole's depth so the planted foot stays on the floor."""
    rotation = cuboid.mat_rot_zyx(math.radians(angle), 0, 0)
    ground = max(cuboid.mat_apply_dir(rotation, point)[1] for point in model.soles[bone])
    return {"rotation": (angle, 0, 0), "position": (0, ground + model.bone(bone).pivot[1] + lift, 0)}


def _stride(model, corpse, name, amplitude):
    keys = []
    for step in range(17):
        phase = math.pi * step / 8
        swing = amplitude * math.sin(phase)
        stride = {}
        for side, sign in (("left", 1), ("right", -1)):
            bone = "leg_" + side
            angle = swing * sign
            lift = 3 * max(0, -sign * math.cos(phase))
            stride[bone] = grounded_leg(model, bone, angle, lift)
            arm = "arm_" + side
            if corpse:
                stride[arm] = {"rotation": (-23 - angle*.51, 0, 0)}
                stride["coat_" + side] = {"rotation": (angle*.64, 0, 0)}
            else:
                stride[arm] = {"rotation": (-angle*(.19 if sign > 0 else .48), 0, 0)}
        keys.append(anim.Key(step / 16, stride, "linear"))
    return anim.Clip(name, 1, True, keys)


def clips(model, server):
    variant = entry(model.id.split(":")[1])
    corpse = variant["family"] == "corpse"
    idle = anim.Clip("idle", 2, True, [anim.Key(0, {}), anim.Key(1, _rotations(head=(2, 0, 0))), anim.Key(2, {})])
    flinch = _rotations(body=(-12, 0, 0), head=(12, 0, 0))
    stagger = anim.Clip("stagger", .5, False, [anim.Key(0, {}), anim.Key(.1, flinch), anim.Key(.5, {})])
    out = [idle, _stride(model, corpse, "walk", 25), _stride(model, corpse, "run", 34), stagger]
    for move in variant["moves"]:
        out.append(_shot(model, variant, move) if move["mode"] == "arrow" else _melee(model, move))
    return out
