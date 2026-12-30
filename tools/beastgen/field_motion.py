"""Ground, air and water motion for native field creatures. Angles are ModelPart degrees."""

from math import cos, sin, tau

from . import anim
from .field_gait import plant
from .field_rig import SIDES, rotations, translate
from .field_strikes import actions
from .field_wings import RAPTORS, WADERS, raptor_wings

FISH = {"combspine_seahorse", "coral_crown_scorpionfish", "icecrack_blind_eel"}
CRAWLERS = {"tide_mud_crab", "hook_jaw_scorpion", "tidal_hammer_shrimp", "emberback_beetle"}
CLIMBERS = {"green_spotted_gecko", "hanging_root_fiend", "buttress_root_mantis"}
SWIMMERS = {
    "ice_burrow_otter",
    "cascade_armor_salamander",
    "reed_parasol_frog",
    "tidal_hammer_shrimp",
    "reed_mat_snapper",
    "tide_dragon",
}


def cycle(key, ticks, sample, count=12):
    keys = [anim.Key(ticks * i / (20 * count), sample(i / count)) for i in range(count)]
    keys.append(anim.Key(ticks / 20, keys[0].pose))
    return anim.Clip(key, ticks / 20, True, keys)


def air(model, phase):
    """The wrist reverses after the shoulder; primaries trail it a second time."""
    rig = model.rig
    name = rig.name
    a = tau * phase
    beat = -cos(a) + 0.13 * sin(2 * a)
    angles = {"body": (-6 + 3 * sin(a - 0.6), 0, 1.5 * sin(a)), "head": (4 - 2 * sin(a - 0.3), 2 * sin(a), 0)}
    bob = 0.066
    if name in RAPTORS:
        owl = name == "oak_canopy_owl"
        raptor_wings(angles, 0, -11 + (46 if owl else 42) * beat, -24 * cos(a - 0.81), -12 * cos(a - 1.46))
        angles["body"] = (22 + 4 * sin(a) if owl else 9 + 5 * sin(a), 0, 1.6 * sin(a))
        angles["head"] = (-16 - 3 * sin(a) if owl else -6 - 3 * sin(a), 2 * sin(a - 0.2), 0)
        angles["tail"] = (-14 + 8 * sin(a - 1.2), 4 * cos(a), 0)
        for leg in rig.legs:
            angles[leg.hip] = (38 + 6 * sin(a - 0.22), 0, leg.side * 6)
            angles[leg.knee] = (27, 0, 0)
            angles[leg.foot] = (24 + 5 * sin(a - 0.8), 0, 0)
        bob = 0.106
    elif name == "rift_eared_bat":
        for s, side in SIDES:
            angles["wing_" + side] = (8 * sin(a), s * 14 * sin(a + 0.2), s * (-8 + 47 * beat))
            angles["wingtip_" + side] = (12 * sin(a - 0.25), s * 18 * sin(a - 0.67), -s * 35 * cos(a - 0.98))
            angles["ear_" + side] = (6 * sin(a - 0.6), 0, s * 7 * sin(a - 0.3))
    elif name == "parawing_marten":
        angles.update(
            body=(-8 + 2 * sin(a), 0, 6 * sin(a)),
            tail=(6 * sin(a), 9 * cos(a), 0),
            tailtip=(6 * sin(a - 0.8), 11 * cos(a - 0.86), 0),
        )
        for s, side in SIDES:
            angles["wing_" + side] = (-3, s * 5 * cos(a), s * (-12 + 7 * beat))
            angles["wingtip_" + side] = (4, s * 4 * sin(a), s * (6 - 8 * cos(a - 0.8)))
        for leg in rig.legs:
            angles[leg.hip] = ((1 if leg.row else -1) * 36, 0, -leg.side * 51)
        bob = 0.021
    pose = rotations(angles)
    translate(pose, "body", y=-16 * bob * cos(a - 0.91))
    return pose


def swim(model, phase, strength):
    a = tau * phase
    rig = model.rig
    n = rig.name
    wave = strength * sin(a)
    angles = {"body": (3 * sin(a + 0.72), 7 * wave, 3 * cos(a))}
    if "head" in rig.bones:
        angles["head"] = (-2 * cos(a), -6 * wave, -2 * cos(a))
    if "tail" in rig.bones:
        angles["tail"] = (2 * cos(a), strength * 21 * sin(a - 1.25), 0)
    if "tailtip" in rig.bones:
        angles["tailtip"] = (0, strength * 26 * sin(a - 2.16), 0)
    if n == "combspine_seahorse":
        angles.update(
            body=(-4 + 7 * wave, 4 * cos(a), 0),
            tail=(14 * sin(a - 0.84), 4 * wave, 0),
            curl=(17 * sin(a - 1.58), 0, 0),
            tailtip=(23 * sin(a - 2.27), 0, 0),
            dorsal=(3 * sin(2 * a), 17 * cos(2 * a - 0.5), 0),
        )
        for s, side in SIDES:
            angles["wing_" + side] = (7 * sin(2 * a), s * 32 * cos(2 * a), s * 16 * sin(2 * a - 0.4))
    elif n == "coral_crown_scorpionfish":
        angles.update(
            crest=(8 * sin(a - 0.3), 0, 4 * wave),
            fluke=(0, 26 * strength * sin(a - 2.32), 0),
            jaw=(5 + 5 * cos(a), 0, 0),
        )
        for s, side in SIDES:
            suffix = "_neg_1" if s < 0 else "1"
            angles["fin" + suffix] = (9 * sin(a), s * (14 * sin(a - 0.45) - 14), s * 23 * cos(a))
            angles["gill_" + side] = (0, s * (7 + 7 * cos(a - 1.07)), 0)
    elif n == "icecrack_blind_eel":
        angles.update(fluke=(3 * cos(a), 24 * strength * sin(a - 3.24), 0), jaw=(4 + 4 * sin(a), 0, 0))
        for s, side in SIDES:
            angles["fin_" + side] = (5 * sin(a), s * 19 * sin(a - 0.21), s * 18 * cos(a))
    elif n == "tide_dragon":
        angles.update(
            body=(1.2 * sin(a), 0.8 * wave, 0), head=(-3 * cos(a), 3 * wave, 0), jaw=(4 + 3 * cos(a), 0, 0)
        )
    elif n == "tidal_hammer_shrimp":
        shell_motion(angles, n, a, strength)
        angles.update(tail=(9 + 10 * wave, 4 * sin(a), 0), fan=(-7 + 18 * sin(a - 2.1), 9 * wave, 0))
        for i in range(1, 4):
            angles[f"abdomen_{i}"] = (6 * sin(a - 0.5 * i), 0, 0)
    elif n == "cascade_armor_salamander":
        angles.update(gillsl=(0, -15 * wave, 11 * cos(a)), gillsr=(0, 15 * wave, -11 * cos(a)))
    elif n == "ice_burrow_otter":
        angles.update(
            body=(5 * wave, 2 * cos(a), 0),
            tail=(17 * sin(a - 0.86), 6 * wave, 0),
            tailtip=(22 * sin(a - 1.86), 3 * wave, 0),
        )
    for leg in rig.legs:
        stroke = a - leg.row * 1.38
        if n not in ("reed_parasol_frog", "tidal_hammer_shrimp"):
            stroke += leg.side * tau / 4
        angles[leg.hip] = (22 + 29 * cos(stroke), leg.side * 20 * sin(stroke), -leg.side * 15)
        angles[leg.knee] = (18 * sin(stroke - 0.66), 0, 0)
        angles[leg.foot] = (13 * sin(stroke - 1.04), 0, 0)
    pose = rotations(angles)
    translate(pose, "body", y=0.78 * sin(a - 0.51))
    if n == "tide_dragon":
        spine(pose, a, 1.1)
    return pose


def spine(pose, a, strength):
    for i in range(8):
        angle = a - i * 0.68
        name = "spine_" + str(i)
        pose[name] = {"rotation": (1.8 * cos(angle), (2.3 + i * 0.81) * strength * cos(angle - 0.34), 0)}
        translate(pose, name, x=(1.26 + i * 0.76) * strength * sin(angle), y=(0.54 + i * 0.11) * cos(angle))
    pose["fluke"] = {"rotation": (4 * sin(a - 5.1), 17 * strength * sin(a - 5.4), 0)}


def shell_motion(angles, name, a, strength):
    for s, side in SIDES:
        t = a + s * 0.63
        if name in ("tide_mud_crab", "hook_jaw_scorpion"):
            angles["claw_" + side] = (-3 + strength * 6 * sin(t), s * 5 * cos(t), s * 4 * sin(t - 0.6))
            angles["palm_" + side] = (3 * sin(t - 0.85), s * 6 * sin(t - 1.21), 0)
            if name == "tide_mud_crab":
                angles["pincer_" + side] = (7 + 9 * cos(t - 0.92), 0, 0)
                angles["eye_" + side] = (3 * sin(t), s * 7 * cos(t), -s * 4 * sin(t))
            else:
                angles["pincer_" + side] = (0, -s * (6 + 9 * cos(t - 0.83)), 0)
                angles["fang_" + side] = (5 * sin(2 * t), s * 7 * cos(2 * t), 0)
        elif name == "tidal_hammer_shrimp":
            angles["clubl" if s < 0 else "clubr"] = (-3 + 7 * sin(t), s * 4 * cos(t), s * 4 * sin(t - 0.68))
            angles["hammer_" + side] = (-6 + 9 * cos(t - 0.65), s * 3 * sin(t), 0)
            angles["eye_" + side] = (4 * sin(t), s * 11 * cos(t), 0)
            angles["feel_" + side] = (8 * sin(t), s * 9 * cos(t), 0)
            angles["feel_tip_" + side] = (13 * sin(t - 0.76), s * 14 * cos(t - 0.71), 0)
        else:
            angles["feel_" + side] = (8 * sin(t), s * 16 * cos(t), -s * 6 * cos(t))
            angles["cover_" + side] = (-2 + 2 * sin(a), 0, s * (-5 + 5 * cos(a)))
    if name == "hook_jaw_scorpion":
        angles["stinger"] = (4 * sin(a), 4 * cos(a), 2 * sin(a - 0.5))
        for i in range(1, 6):
            angles[f"tail_{i}"] = (2.6 * sin(a - i * 0.59), 1.8 * cos(a - i * 0.64), 0)
        angles["barb"] = (9 * sin(a - 3.9), 6 * cos(a - 3.42), 0)
    if name == "tidal_hammer_shrimp":
        for i in range(1, 4):
            angles[f"abdomen_{i}"] = (1.8 * cos(a - i * 0.51), 3 * sin(a - i * 0.65), 0)
        angles["fan"] = (4 + 6 * cos(a - 2.1), 9 * sin(a - 2.31), 0)


def snail(a, strength):
    angles = {"shell": (2.4 * sin(a - 0.8), 0, 2 * cos(a)), "head": (-5 * sin(a), 7 * cos(a), 0)}
    for s, side in SIDES:
        angles["eye_" + side] = (8 * sin(a - s), s * 19 * sin(a + 0.7 * s), s * 9 * cos(a))
    pose = rotations(angles)
    for j in range(4):
        angle = a - j * tau / 4
        translate(pose, "sole_" + str(j), y=0.14 * strength * (1 + sin(angle)), z=0.516 * strength * cos(angle))
    translate(pose, "head", y=0.33 * sin(a), z=-0.73 * strength * cos(a))
    return pose


def secondary(rig, a, moving, running):
    n = rig.name
    force = 1.35 if running else 1 if moving else 0.45
    angles = {}
    if "head" in rig.bones:
        angles["head"] = (force * 3 * cos(2 * a - 0.63), (2 if moving else 6) * sin(a), 1.5 * cos(a - 0.39))
    if "tail" in rig.bones:
        angles["tail"] = (-2 + 3 * force * sin(a - 0.27), 9 * force * sin(a - 0.93), 0)
    if n in ("green_spotted_gecko", "salt_crust_lizard", "tidal_hammer_shrimp", "reed_mat_snapper"):
        angles["tail"] = (8 + 2 * force * sin(a - 0.27), 11 * force * sin(a - 0.93), 0)
    if "tailtip" in rig.bones:
        angles["tailtip"] = (3 * force * cos(a - 0.89), 15 * force * sin(a - 1.92), 0)
    for s, side in SIDES:
        if "ear_" + side in rig.bones:
            twitch = max(0, cos(a + s)) ** 4
            angles["ear_" + side] = (5 * sin(a) - 11 * twitch, s * 8 * twitch, s * 8 * sin(a + s))
    if n in CRAWLERS:
        shell_motion(angles, n, a, force)
    elif n in RAPTORS:
        # Fold the elbow and roll the vanes against the flanks when perched.
        stretch = max(0, cos(a)) ** 3
        fold = 0.48 if running else 0.84 if moving else 0.99 - 0.72 * stretch
        shoulder = -23 - 19 * cos(a) if running else -16 - 7 * sin(a) if moving else -48 * stretch
        raptor_wings(angles, fold, shoulder, -8 * cos(a - 0.84), -7 * cos(a - 1.52))
    elif n in WADERS:
        angles["head"] = (4 * cos(2 * a - 0.6), 3 * sin(a) if moving else 9 * sin(a), 2 * sin(a))
        for s, side in SIDES:
            flare = (19 if running else 9 if moving else 4) * (1 + sin(a))
            angles["wing_" + side] = (-0.2 * flare, -s * flare, -s * (flare * 0.36 + 3))
            angles["wingtip_" + side] = (5 * cos(a - 0.9), -s * (3 + flare * 0.54), s * 5 * cos(a - 0.6))
    elif n == "parawing_marten":
        for s, side in SIDES:
            angles["wing_" + side] = (-5, -s * 8, s * (15 + 6 * cos(a)))
            angles["wingtip_" + side] = (0, -s * 16, -s * 34)
    elif n == "buttress_root_mantis":
        for s, side in SIDES:
            lean = 8 * force * sin(a + s * 1.24)
            angles["blade_neg_1" if s < 0 else "blade1"] = (lean, s * 4 * cos(a), s * 5 * sin(a))
            angles["sickle_" + side] = (8 * cos(a + s), s * 7 * sin(a - 0.6), 0)
            angles["feel_" + side] = (8 * sin(a + s), s * 13 * cos(a), s * 7 * sin(a - 0.6))
        angles["abdomen"] = (4 * sin(a - 0.35), 7 * force * cos(a), 0)
    elif n == "pine_smoke_fox":
        for s, side in SIDES:
            angles["tail_neg_1" if s < 0 else "tail1"] = (5 * cos(a + s), 11 * force * sin(a + s * 0.42), 0)
            angles["brush_" + side] = (8 * sin(a - 0.5 + s), 10 * force * sin(a - 0.74 + s * 0.42), 0)
            angles["tip_" + side] = (11 * sin(a - 1.1 + s), 15 * force * sin(a - 1.46 + s * 0.42), 0)
    elif n == "windridge_frost_wolf":
        angles.update(
            jaw=(3 + 3 * cos(2 * a), 0, 0),
            ear_neg_1=(5 * sin(a), 9 * cos(a), 0),
            ear1=(4 * cos(a), -7 * sin(a), 0),
        )
    elif n == "cascade_armor_salamander":
        angles.update(
            gillsl=(3 * sin(a), -8 * cos(a), 7 * sin(a)),
            gillsr=(3 * sin(a), 8 * cos(a), -7 * sin(a)),
            jaw=(2 + 2 * cos(a), 0, 0),
        )
    elif n == "reed_mat_snapper":
        angles.update(
            jaw=(4 + 4 * sin(a), 0, 0),
            reed_left=(7 * cos(a), 0, 4 * sin(a)),
            reed_right=(6 * cos(a - 0.8), 0, 3 * sin(a - 0.4)),
        )
    elif n == "amethyst_echo_beast":
        angles.update(crest=(4 * sin(a - 0.53), 0, 3 * cos(a)), jaw=(3 + 3 * sin(a), 0, 0))
    elif n == "tide_dragon":
        angles.update(head=(1.7 * sin(a), 2 * cos(a), 0), jaw=(4 + 4 * cos(a), 0, 0))
        for s, side in SIDES:
            angles["gill_" + side] = (0, s * 9 * cos(a), s * 5 * sin(a))
            angles["whisker_" + side] = (6 * cos(a - 0.7), s * 9 * sin(a - 0.4), 0)
    elif n in ("lava_channel_golem", "old_ford_guard", "hanging_root_fiend", "stele_ape"):
        for s, side in SIDES:
            arm = "arm_neg_1" if s < 0 else "arm1"
            if n == "hanging_root_fiend":
                arm = "arml" if s < 0 else "armr"
            if n == "stele_ape":
                arm = "arm_" + side
            amount = 15 * force if moving else 2.7
            if n == "old_ford_guard" and s > 0:
                amount *= 0.31
            angles[arm] = (-s * amount * cos(a - 0.42), 0, s * 2 * sin(a))
            angles["elbow_" + side] = (-4 + s * amount * 0.47 * cos(a - 0.97), 0, 0)
        if n == "old_ford_guard":
            angles.update(staff=(5 * cos(a), 0, 2 * sin(a)), sash=(7 * force * cos(a), 0, 0))
        if n == "stele_ape":
            angles.update(stele=(1.2 * force * sin(a), 0, 1.3 * force * cos(a - 0.67)))
    return angles


def ground(model, phase, mode):
    rig = model.rig
    a = phase * tau
    moving, running = mode != "idle", mode == "run"
    if rig.name == "springcup_snail":
        return snail(a, 1.3 if running else 1 if moving else 0.21)
    angles = secondary(rig, a, moving, running)
    if moving:
        sway = 1.27 if running else 1
        if rig.name == "tide_dragon":
            sway = 0.27
        angles["body"] = (sway * 1.8 * sin(2 * a), sway * 2.7 * cos(a), sway * 1.7 * sin(a))
    pose = rotations(angles)
    if rig.name == "tide_dragon":
        spine(pose, a, 0.71 if moving else 0.39)
    if rig.name in RAPTORS:
        # The vanes overlap as the wrist folds. Keeping the full span here
        # would drag the outside primaries across the ground on every step.
        spread = max(0, cos(a)) ** 3
        gather = 0.28 if running else 0.78 if moving else 1 - 0.83 * spread
        for suffix in ("_neg_1", "1"):
            pose["wingtip" + suffix]["scale"] = (1 - 0.48 * gather, 1, 1 - 0.26 * gather)
            pose["wing" + suffix]["scale"] = (1 - 0.18 * gather, 1, 1 - 0.15 * gather)
    if rig.name == "parawing_marten":
        for _, side in SIDES:
            pose["wing_" + side]["scale"] = (0.258 + 0.019 * cos(a), 1, 1)
    if rig.name == "reed_parasol_frog":
        pose["throat"] = {"scale": (1 + 0.081 * sin(a), 1 + 0.19 * sin(a), 1 + 0.129 * sin(a))}
    if rig.name in WADERS and moving:
        translate(pose, "head", y=0.311 * sin(2 * a), z=0.664 * cos(2 * a - 0.4))
    if not moving:
        # Breathing changes the rib cage only slightly. Idle poses never drive
        # the gait phase, so a stopped animal puts all its feet back down.
        pose["body"] = {"scale": (1 + 0.009 * sin(a), 1 + 0.019 * sin(a), 1 + 0.006 * sin(a))}
        return pose
    bob = rig.lift * 16 * (-0.17 * cos(2 * a) - 0.068)
    translate(pose, "body", y=bob)
    if rig.name == "stele_ape":
        translate(pose, "hips", y=bob)
        translate(pose, "stele", y=bob)
    return plant(model, pose, phase, running)


def climb(model, phase):
    pose = ground(model, phase, "walk")
    a = phase * tau
    for s, side in SIDES:
        if model.rig.name == "hanging_root_fiend":
            pose["arml" if s < 0 else "armr"] = {
                "rotation": (-19 + s * 34 * sin(a), s * 22 * cos(a), s * 7 * sin(a))
            }
            pose["elbow_" + side] = {"rotation": (-15 + s * 23 * sin(a - 0.76), 0, 0)}
        elif model.rig.name == "buttress_root_mantis":
            pose["blade_neg_1" if s < 0 else "blade1"] = {
                "rotation": (-17 + s * 39 * cos(a), 0, s * 14 * sin(a))
            }
    return pose


def jump(model, phase):
    pose = rotations({"body": (-17 + 33 * phase, 0, 0), "head": (7 - 12 * phase, 0, 0)})
    for leg in model.rig.legs:
        pose[leg.hip] = {"rotation": ((68 - 47 * phase) if leg.row else (-33 + 9 * phase), 0, 0)}
        pose[leg.knee] = {"rotation": (-31 if leg.row else 15, 0, 0)}
        pose[leg.foot] = {"rotation": (24 if leg.row else -7, 0, 0)}
    return pose


def clips(model, server):
    n = model.rig.name
    for key, ticks in (("idle", 52), ("walk", 22), ("run", 14)):
        if n in FISH:
            yield cycle(
                key, ticks, lambda t, mode=key: swim(model, t, {"idle": 0.39, "walk": 0.9, "run": 1.21}[mode])
            )
        elif n == "rift_eared_bat":
            yield cycle(key, 8 if key == "idle" else 6, lambda t: air(model, t))
        else:
            yield cycle(key, ticks, lambda t, mode=key: ground(model, t, mode))
    if n in RAPTORS or n in ("rift_eared_bat", "parawing_marten"):
        period = {"windcut_vulture": 17, "oak_canopy_owl": 13, "rift_eared_bat": 7, "parawing_marten": 34}[n]
        yield cycle("flight", period, lambda t: air(model, t))
    if n in SWIMMERS or n in FISH:
        yield cycle("paddle", 25 if n == "tide_dragon" else 16, lambda t: swim(model, t, 1))
    if n in CLIMBERS:
        yield cycle("clamber", 18, lambda t: climb(model, t))
    if n == "reed_parasol_frog":
        yield anim.Clip("leap", 1, False, [anim.Key(t, jump(model, t)) for t in (0, 0.45, 1)])
    yield from actions(model, server)
