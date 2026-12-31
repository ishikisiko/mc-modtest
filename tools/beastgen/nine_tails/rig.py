"""固定三段肢骨与足底的求解器。所有动作使用同一骨长和足底基准。"""

from dataclasses import dataclass, field
from math import cos, sin, sqrt

import numpy as np

from .coat import CHEST, HEAD, HIP, NECK, THROAT, WAIST
from .crown import EAR_ORIGIN, JAW_HINGE
from .expression import LEVEL as LID_Y
from .expression import SLOPE as LID_SLOPE
from .geometry import (
    ZERO,
    X,
    Y,
    Z,
    anchor,
    apply,
    basis,
    cross,
    fade,
    lerp,
    normalized,
    rot_x,
    rot_y,
    rot_z,
    transform,
    vec,
)


@dataclass
class Control:
    xyz: np.ndarray = field(default_factory=lambda: np.zeros(3))
    angles: np.ndarray = field(default_factory=lambda: np.zeros(3))

    def transform(self, home):
        x, y, z = self.angles
        return anchor(rot_y(y) @ rot_z(z) @ rot_x(x), home, home + self.xyz)


@dataclass
class Pose:
    chest: Control = field(default_factory=Control)
    hip: Control = field(default_factory=Control)
    waist: Control = field(default_factory=Control)
    face: Control = field(default_factory=Control)
    neck: np.ndarray = field(default_factory=lambda: np.zeros(3))
    eyes: float = 0
    blink: float = 0
    squint: float = 0
    jaw: float = 0
    ears: tuple = (0.0, 0.0)
    spread: float = 1.0
    stream: float = 0.0
    burst: float = 0.0
    fold: float = 0.0
    curl: float = 0.0
    fan: float = 0.0
    crest: float = 0.0
    wave: float = 0.0
    twist: float = 0.0
    phase: float = 0.0
    energy: float = 1.0
    fore_fold: float = 0.0
    hind_fold: float = 0.0
    pasterns: dict = field(default_factory=dict)
    pole_out: dict = field(default_factory=dict)
    kicks: dict = field(default_factory=dict)
    claws: dict = field(default_factory=dict)
    travel: float = 0.0
    feet: dict = field(default_factory=dict)
    shunts: dict = field(default_factory=dict)


def grounded(m):
    p = Pose()
    for leg in m.legs:
        p.feet[leg.prefix] = Control(leg.pivots[-1].copy())
    return p


def portrait(m):
    p = grounded(m)
    p.chest = Control(vec([-0.008, -0.069, 0.091]), vec([0.035, 0.086, 0.046]))
    p.waist = Control(vec([-0.019, -0.022, -0.028]), vec([-0.031, 0.011, -0.007]))
    p.hip = Control(vec([-0.003, 0.025, -0.038]), vec([-0.064, -0.169, 0.048]))
    p.face = Control(vec([-0.046, 0.19, 0.291]), vec([0.265, 0.113, -0.053]))
    p.neck = vec([-0.037, -0.04, -0.023])
    p.ears = (-0.092, 0.042)
    p.eyes = -0.365
    # 抬起远侧前爪，另三足在重心下错开。
    p.feet["fore_near"].xyz = vec([-1.462, 0.157, 0.415])
    p.feet["fore_far"] = Control(vec([-1.889, 1.057, -0.062]), vec([0.125, 0.447, 0.606]))
    p.feet["hind_near"].xyz = vec([1.372, 0.157, 0.201])
    p.feet["hind_far"].xyz = vec([0.174, 0.157, -0.441])
    return p


def head(p, frames):
    chest = frames["chest"]
    target = HEAD + p.face.xyz
    # 颈弓接到后脑；颅骨旋转围绕耳根下的枕骨，而非鼻尖。
    pitch, yaw, roll = p.face.angles
    rotation = rot_y(yaw) @ rot_x(pitch) @ rot_z(roll)
    pivot = vec([0, -0.086, -0.104])
    mat = transform(rotation, target - rotation @ pivot + pivot)
    frames["head"] = mat
    frames["jaw"] = anchor(rotation @ rot_x(p.jaw), JAW_HINGE, apply(mat, JAW_HINGE))
    frames["fang"] = transform(rotation, apply(mat, 0.081 * (1.0 - fade(p.jaw, 0.022, 0.197)) * Y))
    throat = target + rotation @ vec([0, -0.125, -0.205]) + 0.036 * X - 0.236 * Y
    origin = apply(chest, CHEST)
    # 弧线中段随肩、头共同偏移，颈部不会整块直立转动。
    lean = fade(origin[0] - throat[0], 0.45, 1.06)
    mid = lerp(origin, throat, 0.575) + vec([0.004, -0.024 + 0.164 * lean, -0.007]) + p.neck
    # 低头时颈根转动幅度小于颈部中线，肩上的长毛顺着背线垂下。
    r1 = basis(0.653 * (mid - origin) + 0.347 * (NECK - CHEST), Z) @ basis(NECK - CHEST, Z).T
    r2 = basis(0.68 * (THROAT - NECK) + 0.32 * (throat - mid), Z) @ basis(THROAT - NECK, Z).T
    frames["neck"] = anchor(r1, NECK, mid)
    frames["throat"] = anchor(r2, THROAT, throat)
    mantle = lerp(mid, apply(chest, NECK), 0.155)
    frames["mantle"] = anchor(chest[:, :3] @ rot_z(-0.076 * p.stream - 0.059 * p.fore_fold), NECK, mantle)
    # 颈部外毛有自己的惯性；内部体积沿颈椎截面而转，俯冲时不会露出缝隙。
    for bone, home, center, ray in (
        ("column", NECK, mid, throat - origin),
        ("nape", THROAT, throat, throat - mid),
    ):
        column = basis(ray - 0.061 * X, Z) @ basis(THROAT - CHEST - 0.061 * X, Z).T
        frames[bone] = anchor(column, home, center)
    for side, key, ear in ((1, "r", p.ears[0]), (-1, "l", p.ears[1])):
        o = EAR_ORIGIN * vec([side, 1, 1])
        tilt = rot_z(-side * ear) @ rot_x(-0.6 * ear) @ rot_y(side * 0.41 * ear)
        frames["ear_" + key] = anchor(rotation @ tilt, o, apply(mat, o))
        closing = float(np.clip(p.blink + side * p.squint * (1 - p.blink), 0, 1))
        eyelid = np.eye(3)
        eyelid[1, 1] = 1 - closing * 0.965
        eyelid[1, 2] = LID_SLOPE * (1 - eyelid[1, 1])
        delta = vec([0, LID_Y * (1 - eyelid[1, 1]) - 0.009 * closing, 0])
        frames["lid_" + key] = transform(rotation @ eyelid, apply(mat, delta))
        brow = np.eye(3)
        brow[1, 1] = 1.0 - 0.738 * closing
        brow[1, 2] = LID_SLOPE * (1.0 - brow[1, 1])
        shift = vec([0, (1.0 - brow[1, 1]) * LID_Y - 0.021 * closing, 0])
        frames["brow_" + key] = transform(rotation @ brow, apply(mat, shift))
        # 视线沿眼表走。合眼末段令瞳仁退入颧骨。
        gaze = 0.024 * p.eyes * side
        pupil = vec(
            [
                side * (0.76 * gaze - 0.051 * fade(closing, 0.72, 0.96)),
                -gaze * LID_SLOPE - 0.009 * closing,
                -gaze,
            ]
        )
        frames["iris_" + key] = transform(rotation @ eyelid, apply(mat, delta + pupil))


def paw(leg, p, frames, metrics=None):
    toe = p.feet[leg.prefix]
    _root, _shin, _lower, foot = leg.names
    parent = frames["chest" if leg.front else "hip"]
    a = apply(parent, leg.pivots[0]) + p.shunts.get(leg.prefix, ZERO)
    x, y, z = toe.angles
    roll = rot_y(y) @ rot_z(z) @ rot_x(x)
    d = toe.xyz.copy()
    L1, L2, L3 = leg.lengths
    s = leg.sign
    # 飞节有独立伸展，腕骨在摆动相随足掌屈曲。
    bent = 0.283 if leg.front else 0.237
    incline = bent - (0.123 if leg.front else 0.476) * (d[0] - p.travel - leg.pivots[-1, 0])
    if leg.front:
        incline = lerp(incline + 0.13 * z, 1.579, p.fore_fold)
    else:
        incline = lerp(incline + 0.22 * z, 1.504, p.hind_fold)
    incline += p.pasterns.get(leg.prefix, 0.0)
    if leg.prefix in p.kicks:
        # 后腿离地后从大腿传力到足尖，飞节与脚掌依次展开。
        power = p.kicks[leg.prefix]
        angle = 0.933 - 0.102 * s
        travel = L1 * vec([sin(0.701), -cos(0.701), 0.0]) + L2 * vec([sin(1.28), -cos(1.28), 0.0])
        travel += L3 * vec([sin(angle), -cos(angle), 0.0])
        d = lerp(d, a + travel, power)
        incline = lerp(incline, -angle, power)
    c = d + L3 * normalized(vec([sin(incline), cos(incline), s * 0.031]))
    ray = c - a
    length = np.linalg.norm(ray)
    n = ray / length
    reach = np.clip(length, abs(L1 - L2) + 0.012, L1 + L2 - 0.004)
    a = c - n * reach
    # 两段定长。只允许肩胛在胸腔内滑动，不拉长小腿。
    bias = vec([1.0 if leg.front else -1.0, 0.0, (0.055 + p.pole_out.get(leg.prefix, 0.0)) * s])
    pole = normalized(bias - n * (n @ bias))
    distance = (reach * reach + L1 * L1 - L2 * L2) / (2 * reach)
    b = a + n * distance + pole * sqrt(max(0, L1 * L1 - distance * distance))
    joints = vec([a, b, c, d])
    if metrics is not None:
        metrics[leg.prefix] = (joints, abs(length - reach))
    for i, bone in enumerate(leg.names[:3]):
        start, end = leg.pivots[i : i + 2]
        # 前肢横扫时会与局部 Z 轴平行，采用相对绑定方向的最小旋转。
        rest = normalized(end - start)
        live = normalized(joints[i + 1] - joints[i])
        dx, dy, dz = cross(rest, live)
        skew = vec([[0, -dz, dy], [dz, 0, -dx], [-dy, dx, 0]])
        r = np.eye(3) + skew + (skew @ skew) / max(1.0e-8, 1 + rest @ live)
        frames[bone] = anchor(r, start, joints[i])
    frames[foot] = anchor(roll, leg.pivots[-1], d)
    for j in (-1, 0, 1):
        flex = p.claws.get(leg.prefix, 0.0)
        start = leg.pivots[-1] + vec([-0.138, -0.052, 0.084 * j])
        fan = rot_y(j * 0.224 * flex) @ rot_z((0.361 - 0.086 * abs(j)) * flex)
        frames[leg.prefix + "_digit_" + str(j)] = anchor(roll @ fan, start, apply(frames[foot], start))


def solve(m, p, metrics=None):
    frames = {
        "chest": p.chest.transform(CHEST),
        "hip": p.hip.transform(HIP),
        "waist": p.waist.transform(WAIST),
    }
    head(p, frames)
    for leg in m.legs:
        paw(leg, p, frames, metrics)
    from .follow import solve as tails

    tails(m, p, frames)
    return np.array([frames[name] for name in m.bones])
