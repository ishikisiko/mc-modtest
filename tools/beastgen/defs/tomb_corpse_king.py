"""镇陵尸王。原稿的姿势和构件统一按 +Y 向上、+Z 向前编写。"""
from __future__ import annotations

import json
import math
from functools import lru_cache
from pathlib import Path

from .. import anim, cuboid, undead
from ..undead_motion import grounded_leg

ROOT = Path(__file__).resolve().parents[3]
NAME = "tomb_corpse_king"
ART = ROOT / "art/entities" / NAME
ENCOUNTERS = ROOT / "blueprints/wilderness/dungeons/encounters.json"


@lru_cache(maxsize=1)
def source():
    data = json.loads((ART / "model.json").read_text(encoding="utf-8"))
    if data["id"] != NAME:
        raise ValueError("镇陵尸王模型身份不符")
    return data


def build_model():
    return undead.build_rig(NAME, source(), .98, .5, max_yaw=30, max_pitch=22)


def paint(_texel):
    # 真实 UV 和颜色属于表面模型，步态测量用的代理方块不需要着色。
    return None


glow = paint
extra_outputs = undead.extra_outputs


def finalize(built):
    data = source()
    undead.finish_surface(built, data, undead.read_atlas(ART / "atlas.png"), data["far_distance"])


def cycle(model, name, amplitude, *, stance=None, seconds=1):
    # 普通走跑叠加在持钺待机之上。冲锋独占全身，殿内的位移由服务器推动。
    keys = []
    for step in range(17):
        phase = math.pi * step / 8
        swing = math.sin(phase)
        pose = dict(stance or {})
        for side, sign in (("left", 1), ("right", -1)):
            angle = amplitude * swing * sign
            leg = "leg_" + side
            lift = 4 * max(0, -sign * math.cos(phase))
            pose[leg] = grounded_leg(model, leg, angle, lift)
            pose["coat_" + side] = {"rotation": (angle * .66, 0, 0)}
        pose["skirt_back"] = {"rotation": (abs(swing) * amplitude * .45, 0, 0)}
        if stance is None:
            pose["arm_left"] = {"rotation": (-swing * 7, 0, 0)}
            pose["chain"] = {"rotation": (swing * 11, 0, math.cos(phase) * 3)}
            pose["arm_right"] = {"rotation": (swing * 3, 0, 0)}
            pose["body"] = {"rotation": (0, swing * 3, 0)}
            pose["cape"] = {"rotation": (4 + abs(swing) * 4, 0, swing * 2)}
        keys.append(anim.Key(seconds * step / 16, pose, "linear"))
    return anim.Clip(name, seconds, True, keys)


def fall(model, poses):
    # 从脚跟向后倒，按披风、头发等实际表面的最低点校正落地高度。
    samples = [(box["bone"], undead.corners(box)) for box in source()["near"]]
    keys = []
    for tick, name, angle in ((0, "rest", 0), (3, "stagger", -4), (6, "fall", -18),
                              (9, "fall", -40), (12, "fall", -72), (14, "fall", -90),
                              (17, "fall", -87), (20, "fall", -90)):
        pose = dict(poses[name], root={"rotation": (angle, 0, 0)})
        matrices = anim.posed_matrices(model, anim.pose_offsets(pose))
        floor = max(cuboid.mat_apply(matrices[bone], v)[1] for bone, corners in samples for v in corners)
        pose["root"]["position"] = (0, floor - model.bone("root").pivot[1], 0)
        keys.append(anim.Key(tick / 20, pose, "linear"))
    return anim.Clip("death", 1, False, keys)


def clips(model, server):
    postures = json.loads((ART / "postures.json").read_text(encoding="utf-8"))
    poses = {key: {bone: {"rotation": undead.model_axes(angles)} for bone, angles in stance.items()}
             for key, stance in postures.items()}
    moves = {move["animation"]: move for move in server["moves"]}
    grab, cleave = moves["grab"], moves["cleave"]
    contact, release = grab["active_ticks"]
    hit, follow = cleave["active_ticks"]
    tomb = json.loads(ENCOUNTERS.read_text(encoding="utf-8"))["combat"]["tomb"]
    warning, stun = tomb["warning"], tomb["stun"]

    def timeline(name, beats, loop=False):
        keys = [anim.Key(tick / 20, poses[posture], "linear") for tick, posture in beats]
        if any(a.time >= b.time for a, b in zip(keys, keys[1:])):
            raise ValueError(f"镇陵尸王 {name} 的起手、命中与收招顺序冲突")
        return anim.Clip(name, keys[-1].time, loop, keys)

    return [
        timeline("idle", [(0, "rest"), (26, "breath"), (52, "rest")], loop=True),
        cycle(model, "walk", 17),
        cycle(model, "run", 26),
        timeline("grab", [(0, "rest"), (grab["turn_lock_tick"], "grab"),
                          (contact, "grab_hit"), (release, "grab_hit"),
                          (release + 5, "grab"), (grab["total_ticks"], "rest")]),
        timeline("cleave", [(0, "rest"), (cleave["turn_lock_tick"], "axe"),
                            (hit - 7, "axe"), (hit - 4, "cleave_turn"), (hit - 2, "cleave_swing"),
                            (hit, "cleave_hit"), (follow, "cleave_follow"), (follow + 5, "cleave_follow"),
                            (follow + 16, "cleave_return"), (cleave["total_ticks"], "rest")]),
        timeline("brace", [(0, "rest"), (warning * .45, "brace"), (warning, "rush")]),
        cycle(model, "rush", 32, stance=poses["rush"], seconds=tomb["charge"] / (3 * 20)),
        timeline("crash", [(0, "rush"), (4, "crash"), (stun - 10, "crash"), (stun, "rest")]),
        timeline("stagger", [(0, "rest"), (2, "stagger"), (10, "rest")]),
        timeline("hurt", [(0, "rest"), (2, "hurt"), (8, "rest")]),
        fall(model, poses),
    ]
