"""Retain the server's authored timing and add follow-through on the new joints."""

from . import anim
from .field_gait import plant
from .field_rig import SIDES, rotations, translate
from .field_wings import RAPTORS, WADERS, raptor_wings


def pincers(rig, key, load, hit, release):
    crab = rig.name == "tide_mud_crab"
    sting = key == "sting"
    a = {}
    for s, side in SIDES:
        a["claw_" + side] = (-17 * load + 8 * hit, s * (-23 * load + 14 * hit), s * 8 * load)
        a["palm_" + side] = (-11 * load - 7 * hit, s * (-8 * load + 12 * hit), s * 7 * release)
        if crab:
            a["pincer_" + side] = (-22 * load + 21 * hit - 6 * release, 0, 0)
            a["eye_" + side] = (-8 * load + 7 * hit, -s * 8 * load, 0)
        else:
            a["pincer_" + side] = (0, s * (23 * load - 25 * hit), 0)
            a["fang_" + side] = (-9 * hit, s * (18 * hit - 14 * load), 0)
    if not crab:
        # Local joint turns: the base sweeps forward, then each successive
        # joint uncurls. A single rigid rotation would strike behind the head.
        joints = ("stinger", "tail_1", "tail_2", "tail_3", "tail_4", "tail_5", "barb")
        wind = (-18, 3, 8, 7, 5, -5, -19)
        lash = (110, -14, -24, -21, -33, -27, -21) if sting else (7, -2, 3, -5, 4, 6, 12)
        for i, bone in enumerate(joints):
            a[bone] = (wind[i] * load + lash[i] * hit + release * (i - 2), 3 * load - 2 * release, 0)
    if sting:
        for s, side in SIDES:
            a["claw_" + side] = (7 * hit, -s * (11 * load + 17 * hit), s * 5 * hit)
    pose = rotations(a)
    translate(pose, "body", y=-0.89 * load + 0.46 * hit, z=1.44 * load - 3.15 * hit)
    return pose


def boss(rig, key, load, hit, release):
    swing = hit - load
    if rig.name == "tide_dragon":
        a = {
            "head": (-11 * load + 4 * hit, 25 * swing if key == "sweep" else -15 * load + 8 * hit, 4 * load),
            "jaw": (11 * load + 24 * hit - 3 * release, 0, 0),
        }
        for s, side in SIDES:
            a["gill_" + side] = (0, -s * (22 * load + 35 * hit), s * (7 * load + 14 * hit))
            a["whisker_" + side] = (7 * load - 11 * hit, -s * 11 * hit, 5 * release)
        if key == "surge":
            a["head"] = (-18 * load - 6 * hit, -16 * load, 0)
        if key == "reflux":
            a["head"] = (8 * load + 6 * hit, 18 * load + 22 * hit, 0)
        pose = rotations(a)
        for i in range(8):
            translate(pose, f"spine_{i}", x=(load - hit) * i * 0.64, y=-load * 0.67 + hit * i * 0.29)
        pose["fluke"] = {"rotation": (8 * load, -17 * swing, 0)}
        return pose
    if key == "stele":
        a = {
            "stele": (-34 * load + 66 * hit, -12 * hit, 12 * load - 29 * hit),
            "body": (-18 * load + 23 * hit, 12 * load, -6 * hit),
            "arm_left": (-126 * load - 67 * hit, -4 * load + 18 * hit, 6 * load - hit),
            "arm_right": (-132 * load - 81 * hit, 4 * load - 18 * hit, -9 * load + 2 * hit),
        }
    else:
        a = {
            "body": (6 * hit, -14 * load + 16 * hit, 0),
            "arm_right": (-30 * load - 75 * hit, -37 * load + 27 * hit, 28 * load + 15 * hit),
            "arm_left": (-13 * load + 18 * hit, 24 * load - 18 * hit, 0),
            "stele": (3 * hit, 6 * swing, 4 * release),
        }
    a.update(
        head=(-10 * load + 5 * hit, 17 * swing, 4 * load),
        elbow_right=(-21 * load - 7 * hit, 9 * swing, 0),
        elbow_left=(-15 * load - 8 * hit, 0, 0),
        hips=(2 * hit, 5 * swing, 0),
    )
    return rotations(a)


def counter(rig, load, hit, release):
    a = {"body": (-8 * load + 7 * hit, 0, -3 * release), "head": (15 * hit - 6 * load, 0, 0)}
    if rig.name == "springcup_snail":
        a = {"shell": (-9 * load + 6 * hit, 0, 4 * release), "head": (-7 * load + 5 * hit, 0, 0)}
    if rig.name in ("green_spotted_gecko", "ice_burrow_otter"):
        a.update(
            body=(-3 * load + 2 * hit, 0, -2 * release),
            head=(5 * hit - 6 * load, 0, 0),
            tail=(9 * load + 5 * hit, -24 * load + 22 * hit, 0),
            tailtip=(4 * load, 26 * release, 0),
        )
    for s, side in SIDES:
        if rig.name == "springcup_snail":
            a["eye_" + side] = (33 * load - 9 * release, s * 12 * hit, 0)
        elif rig.name == "emberback_beetle":
            a["cover_" + side] = (-7 * load, 0, -s * (36 * load + 7 * hit))
            a["feel_" + side] = (24 * load - 13 * hit, s * 18 * hit, 0)
        elif rig.name in WADERS:
            a["wing_" + side] = (0, -s * (25 * load + 14 * hit), -s * 14 * hit)
            a["wingtip_" + side] = (7 * release, -s * 23 * hit, 0)
    return rotations(a)


def enemy(rig, key, original, load, hit, release):
    n = rig.name
    swing = hit - load
    a = {}
    if n in RAPTORS:
        raptor_wings(
            a, 0, -47 * load + 21 * hit - 29 * release, 17 * load - 29 * hit + 13 * release, 15 * load - 11 * hit
        )
        for leg in rig.legs:
            a[leg.hip] = (27 * load - 47 * hit + 22 * release, 0, leg.side * 7 * hit)
            a[leg.knee] = (-14 * hit, 0, 0)
            a[leg.foot] = (27 * hit, 0, 0)
        a["tail"] = (-12 * load + 19 * hit, 0, 0)
    elif n == "tidal_hammer_shrimp":
        a.update(
            hammer_right=(-39 * load + 7 * hit - 7 * release, 6 * hit, 0),
            hammer_left=(8 * load - 6 * hit, 0, 0),
            tail=(19 * load + 3 * hit, 0, 0),
            fan=(16 * load + 8 * hit, 0, 0),
        )
        for i in range(1, 4):
            a[f"abdomen_{i}"] = (4 * load - 3 * hit, 0, 0)
        for s, side in SIDES:
            a["feel_" + side] = (11 * load - 12 * hit, s * 16 * swing, 0)
            a["feel_tip_" + side] = (19 * release, s * 11 * hit, 0)
    elif n == "buttress_root_mantis":
        for s, side in SIDES:
            a["sickle_" + side] = (35 * hit - 26 * load, 0, s * 8 * release)
            a["feel_" + side] = (-17 * load + 11 * hit, 0, 0)
        a["abdomen"] = (-9 * swing, 0, 0)
    elif n == "lava_channel_golem":
        a.update(elbow_left=(-31 * load + 6 * hit, 0, 0), elbow_right=(-41 * load + 7 * hit, 0, 0))
        if key == "close_strike":
            a["arm1"] = (-33 * load - 91 * hit, -18 * load + 31 * hit, 0)
    elif n == "amethyst_echo_beast":
        a["tailtip"] = (-14 * load, 24 * swing, 0)
        if key == "close_strike":
            a.update(head=(11 * hit - 18 * load, 13 * swing, 0), jaw=(23 * load - 3 * hit, 0, 0))
    elif n == "hanging_root_fiend":
        a.update(elbow_left=(-36 * load + 17 * hit, 0, 0), elbow_right=(-41 * load - 26 * hit, 18 * swing, 0))
    elif n == "old_ford_guard":
        a.update(elbow_right=(-19 * load + 13 * hit, 21 * swing, 0), sash=(-22 * hit, 0, 7 * release))
    elif n == "pine_smoke_fox":
        for s, side in SIDES:
            a["brush_" + side] = (-15 * load, -s * 13 * swing, 0)
            a["tip_" + side] = (13 * release, -s * 17 * swing, 0)
    elif n == "windridge_frost_wolf":
        a.update(jaw=(24 * load + 4 * hit, 0, 0), tailtip=(16 * load, 18 * swing, 0))
    elif n == "cascade_armor_salamander":
        a["jaw"] = (17 * load + 6 * hit, 0, 0)
    elif n == "salt_crust_lizard":
        a.update(tailtip=(0, 31 * swing, 0), jaw=(12 * load, 0, 0))
    elif n == "ochre_tusk_boar":
        a.update(
            tail=(22 * load, 19 * hit, 0), ear_left=(19 * load, 0, -12 * hit), ear_right=(19 * load, 0, 12 * hit)
        )
    elif n in ("coral_crown_scorpionfish", "icecrack_blind_eel"):
        a["fluke"] = (8 * release, 29 * swing, 0)
    elif n == "reed_mat_snapper":
        a.update(reed_left=(17 * release - 14 * load, 0, 0), reed_right=(20 * release - 17 * load, 0, 0))
    pose = original | rotations(a)
    if n == "tidal_hammer_shrimp":
        pose["body"] = dict(original.get("body", {}))
        pose["clubr"] = dict(original.get("clubr", {}))
        translate(pose, "clubr", y=0.39 * hit, z=-2.31 * hit)
        translate(pose, "body", z=0.76 * load - 1.52 * hit)
    if n == "reed_mat_snapper" and "head" in original:
        pose["head"] = dict(original["head"])
        x, y, z = pose["head"].get("position", (0, 0, 0))
        translate(pose, "head", x, y + 3.73 * hit, z)
    return pose


def attack(model, move):
    rig = model.rig
    key = move["animation"]
    first, last = move["active_ticks"]
    ticks = move["total_ticks"]
    wind = move["windup_ticks"]
    if "poses" in rig.data:
        times = [0, wind * 0.43, wind * 0.83, wind, first, last, (last + ticks) / 2, ticks]
        originals = rig.data["poses"]
    else:
        times = [
            0,
            first * 0.37,
            first * 0.71,
            first - 2,
            first,
            first + 2,
            first + (ticks - first) * 0.47,
            ticks,
        ]
        originals = [{}] * 8
    # Contact and recovery use separate samples even for single-tick attacks.
    envelope = [
        (0, 0, 0),
        (0.43, 0, 0),
        (1, 0, 0),
        (0.71, 0.13, 0),
        (0, 1, 0),
        (0, 0.91, 0.21),
        (0.08, 0.09, 1),
        (0, 0, 0),
    ]
    frames = []
    for t, original, weights in zip(times, originals, envelope, strict=True):
        if key in ("claw", "sting"):
            pose = pincers(rig, key, *weights)
        elif key == "ward":
            pose = counter(rig, *weights)
        elif "poses" in rig.data:
            pose = enemy(rig, key, original, *weights)
        else:
            pose = boss(rig, key, *weights)
        # Brace planted limbs when the body torques. Leaping predators retain
        # their airborne leg keys; on a boar only the driving forehoof lifts.
        if rig.name == "ochre_tusk_boar":
            hoof = pose.get("hoof_neg_11")
            plant(model, pose)
            if hoof and weights[1] > 0.5:
                pose["hoof_neg_11"] = hoof
                pose["shin_hoof_neg_11"] = {"rotation": (-12 * weights[1], 0, 0)}
                pose["sole_hoof_neg_11"] = {"rotation": (21 * weights[1], 0, 0)}
        elif key in ("claw", "sting", "ward") or rig.name in (
            "stele_ape",
            "tidal_hammer_shrimp",
            "reed_mat_snapper",
            "lava_channel_golem",
        ):
            plant(model, pose)
        frames.append(anim.Key(t / 20, pose, "linear" if t == first else "catmullrom"))
    return anim.Clip(key, ticks / 20, False, frames)


def actions(model, server):
    rig = model.rig
    for move in server["moves"]:
        yield attack(model, move)
    a = {"body": (-2, 0, 2)}
    if "head" in rig.bones:
        a["head"] = (-11, 6, -3)
    collapse = {"body": (7, 0, 4)}
    if "stinger" in rig.bones:
        a["stinger"] = (-18, 0, 6)
        collapse["stinger"] = (48, 19, 0)
    if rig.name in RAPTORS:
        raptor_wings(collapse, 0.81, 9, 8, 15)
    for leg in rig.legs:
        collapse[leg.hip] = (17, 0, leg.side * 24)
        collapse[leg.knee] = (-32, 0, leg.side * 13)
    if rig.name in ("stele_ape", "tide_dragon"):
        collapse["root"] = (0, 0, 72)
    hurt = rotations(a)
    translate(hurt, "body", z=0.54)
    if rig.legs:
        plant(model, hurt)
    yield anim.Clip("hurt", 0.5, False, [anim.Key(0, {}), anim.Key(0.105, hurt), anim.Key(0.5, {})])
    if rig.name in RAPTORS:
        raptor_wings(a, 0.19, -31, 7, 13)
    stagger = rotations(a)
    translate(stagger, "body", y=-0.39 * rig.lift * 16, z=0.94)
    if rig.legs:
        plant(model, stagger)
    yield anim.Clip(
        "stagger",
        0.7,
        False,
        [anim.Key(0, {}), anim.Key(0.21, stagger), anim.Key(0.43, hurt), anim.Key(0.7, {})],
    )
    yield anim.Clip(
        "death",
        1,
        False,
        [
            anim.Key(0, {}),
            anim.Key(0.18, hurt),
            anim.Key(0.82, rotations(collapse)),
            anim.Key(1, rotations(collapse)),
        ],
    )
