"""九尾妖狐肉身神通。擒龙尾改变原有实心尾巴的骨架，不另画假尾。"""

from math import cos, pi, sin

import numpy as np

from .actions import ribbon
from .follow import between
from .geometry import anchor, apply, cross, normalized, rot_y, tangent, vec
from .rig import grounded, solve


def smooth(t, a, b):
    u = float(np.clip((t - a) / (b - a), 0, 1))
    return u * u * (3 - 2 * u)


def pulse(t, a, b, c):
    return smooth(t, a, b) * (1 - smooth(t, b, c))


def tail_frames(points, hint):
    """绕稳定的朝向恢复截面，抓握尾圈绕人转动时不累积扭转。"""
    dirs = tangent(np.gradient(points, axis=0))
    frames = []
    for d in dirs:
        left = normalized(cross(hint, d))
        across = normalized(cross(d, left))
        left = normalized(cross(across, d))
        frames.append(np.column_stack((left, across, d)))
    return frames


def base(m, t):
    p = grounded(m)
    p.phase = t * 1.7
    p.energy = 0.32
    p.face.angles = vec([0.18, 0.07, -0.035])
    p.face.xyz = vec([-0.04, 0.04 + 0.015 * sin(t * 3), 0.04])
    p.eyes = -0.28
    p.ears = (-0.06, 0.02)
    p.spread = 1.03
    return p


def claw(m, t):
    p = base(m, t)
    load = pulse(t, 0.12, 0.68, 1.15)
    cut = smooth(t, 0.82, 1.16)
    recovery = smooth(t, 1.4, 2.7)
    hold = 1 - recovery
    p.chest.xyz += vec([0.16 * load - 0.32 * cut * hold, -0.27 * load + 0.12 * cut * hold, -0.12 * load])
    p.hip.xyz += vec([0.10 * load, -0.13 * load, 0.10 * load])
    p.waist.xyz += vec([0.09 * load - 0.12 * cut * hold, -0.18 * load, -0.04 * load])
    p.chest.angles = vec([-0.14 * load + 0.24 * cut * hold, 0.29 * load - 0.31 * cut * hold, -0.10 * load])
    p.hip.angles = vec([0.08 * load, -0.18 * load + 0.15 * cut * hold, 0.04 * load])
    lift = pulse(t, 0.24, 0.8, 1.95)
    # 肩膀带动右前爪，从脸侧向前下方撕开；另一只前爪始终撑地。
    p.feet["fore_near"].xyz = vec(
        [
            ribbon(
                t,
                (0, -1.46),
                (0.62, -0.88),
                (0.84, -1.0),
                (1.14, -2.25),
                (1.55, -2.2),
                (2.5, -1.46),
                (4.5, -1.46),
            ),
            0.157 + 1.65 * lift - 0.50 * pulse(t, 0.97, 1.18, 1.7),
            0.43 + 0.55 * pulse(t, 0.3, 0.83, 1.19) - 0.33 * pulse(t, 0.95, 1.2, 1.9),
        ]
    )
    p.feet["fore_near"].angles = vec([0.10 * lift, -0.24 * cut * hold, -0.8 * load + 0.72 * cut * hold])
    p.feet["fore_far"].xyz += vec([-0.08 * load, 0, -0.10 * load])
    p.feet["hind_near"].xyz += vec([0.13 * load, 0, 0.10 * load])
    p.claws["fore_near"] = 0.85 * pulse(t, 0.38, 0.89, 2.05)
    p.face.xyz += vec([-0.12 * cut * hold, -0.16 * load, -0.1 * load])
    p.face.angles += vec([-0.07 * load, -0.16 * load, -0.05 * cut * hold])
    p.eyes = -0.65
    p.jaw = 0.12 * pulse(t, 0.72, 1.06, 1.65)
    p.stream = 0.33 * pulse(t, 0.5, 1.3, 2.5)
    p.wave = -0.35 * pulse(t, 0.65, 1.26, 2.45)
    p.burst = 0.16 * load
    return p


def chase(m, t):
    p = base(m, t)
    load = pulse(t, 0.08, 0.57, 0.97)
    air = smooth(t, 0.68, 1.0) * (1 - smooth(t, 2.44, 2.9))
    thrust = pulse(t, 0.58, 0.9, 1.48)
    land = pulse(t, 2.55, 2.84, 3.34)
    p.chest.xyz = vec([-0.18 * thrust, -0.46 * load - 0.32 * land, 0])
    p.hip.xyz = vec([0.13 * thrust, -0.32 * load - 0.22 * land, 0])
    p.waist.xyz = vec([0, -0.40 * load - 0.26 * land, 0])
    p.face.xyz += vec([-0.24 * air, -0.18 * load - 0.20 * land, 0])
    p.face.angles += vec([-0.10 * air, -0.04, -0.06 * load])
    p.chest.angles = vec([0, 0, -0.10 * thrust + 0.08 * land])
    p.hip.angles = vec([0, 0, 0.12 * thrust])
    p.stream = 0.99 * smooth(t, 0.10, 1.32) * (1 - smooth(t, 2.65, 3.8))
    p.spread = 1 - 0.20 * air
    p.energy = 0.13
    p.fore_fold = 0.88 * air
    p.hind_fold = 0.78 * air
    for leg in m.legs:
        side = leg.sign
        toe = p.feet[leg.prefix]
        if leg.front:
            toe.xyz += vec([0.55 * air, 0.85 * air, side * 0.06 * air])
            toe.angles[2] = 0.65 * air
        else:
            toe.xyz += vec([-0.36 * air + 0.50 * thrust, 0.86 * air, side * 0.04 * air])
            toe.angles[2] = -0.54 * air
        toe.xyz[0] += 0.12 * land * (-1 if leg.front else 1)
    p.jaw = 0.035 * air
    p.ears = (0.18 * air, 0.18 * air)
    mats = solve(m, p)
    for index, tail in m.tails.items():
        ids = [m.bones[name] for name in tail.bones]
        root = apply(mats[m.bones["hip"]], tail.spine[0])
        bind = tangent(np.diff(tail.spine, axis=0))
        sign = 1 if index in (2, 4, 5, 7) else -1
        goal = normalized(vec([1.0, (3 - index) * 0.07, sign * (0.13 + 0.07 * (index % 4))]))
        direction = between(bind, np.tile(goal, (len(bind), 1)), p.stream)
        points = np.zeros_like(tail.spine)
        points[0] = root
        for j, length in enumerate(tail.lengths):
            points[j + 1] = points[j] + direction[j] * length
            points[j + 1, 1] = max(points[j + 1, 1], tail.radius[j + 1] * 1.1 + 0.07)
        dirs = tangent(np.gradient(points, axis=0))
        for j, d in enumerate(dirs):
            old = tail.axes[j, :, 2]
            dx, dy, dz = cross(old, d)
            skew = vec([[0, -dz, dy], [dz, 0, -dx], [-dy, dx, 0]])
            rotation = np.eye(3) + skew + skew @ skew / max(1e-6, 1 + old @ d)
            mats[ids[j]] = anchor(rotation, tail.spine[j], points[j])
    return mats


def snare_target(t):
    """以锁定脚点为基准的缠绕位移，骨架与实际牵引共用。"""
    return vec(
        [
            ribbon(
                t,
                (0, -8.5),
                (1.1, -8.5),
                (1.55, -8.1),
                (2.35, -8.5),
                (3.10, -8.5),
                (3.8, -6.5),
                (4.18, -4.4),
                (4.63, -3.6),
                (5.05, -5.2),
                (7.2, -5.2),
            ),
            ribbon(
                t, (0, 0), (2.45, 0), (3.15, 1.2), (3.8, 4.7), (4.12, 5.3), (4.63, 0.10), (4.9, 0), (7.2, 0)
            ),
            ribbon(
                t,
                (0, 2),
                (1.15, 2),
                (1.62, 2.65),
                (2.35, 2),
                (3.1, 2),
                (3.8, 1.3),
                (4.18, 2.2),
                (4.63, 3.4),
                (5.05, 3.9),
                (7.2, 3.9),
            ),
        ]
    )


def snare(m, t):
    p = base(m, t)
    wind = pulse(t, 0.1, 0.68, 1.5)
    brace = pulse(t, 1.7, 2.55, 4.8)
    heave = pulse(t, 2.9, 3.93, 4.62)
    slam = pulse(t, 4.1, 4.59, 5.3)
    p.hip.xyz += vec(
        [0.20 * wind - 0.21 * heave, -0.20 * brace + 0.32 * heave - 0.24 * slam, 0.16 * wind - 0.19 * heave]
    )
    p.waist.xyz += vec([0.08 * wind - 0.18 * slam, -0.12 * brace + 0.13 * heave - 0.20 * slam, -0.06 * wind])
    p.chest.xyz += vec(
        [
            -0.10 * brace + 0.20 * heave - 0.30 * slam,
            -0.23 * brace + 0.12 * heave - 0.33 * slam,
            -0.08 * heave,
        ]
    )
    p.hip.angles = vec([0.07 * brace, -0.29 * wind + 0.43 * heave - 0.32 * slam, -0.20 * heave + 0.21 * slam])
    p.waist.angles = vec([-0.05 * brace, -0.14 * wind + 0.17 * heave - 0.12 * slam, 0.08 * slam])
    p.chest.angles = vec(
        [-0.08 * brace, 0.15 * wind - 0.22 * heave + 0.22 * slam, -0.09 * heave + 0.18 * slam]
    )
    p.face.xyz += vec([-0.10 * brace, -0.13 * brace + 0.16 * heave - 0.18 * slam, 0.02])
    p.face.angles += vec([-0.08 * heave + 0.1 * slam, -0.11 * brace, 0.07 * slam])
    p.feet["hind_near"].xyz += vec([0.30 * brace, 0, 0.22 * brace])
    p.feet["hind_far"].xyz += vec([0.13 * brace, 0, -0.17 * brace])
    p.feet["fore_near"].xyz += vec([-0.18 * brace - 0.13 * slam, 0, 0.12 * brace])
    p.feet["fore_far"].xyz += vec([-0.10 * brace, 0, -0.08 * brace])
    p.claws["fore_near"] = 0.5 * brace
    p.claws["fore_far"] = 0.45 * brace
    p.jaw = 0.12 * heave
    p.eyes = -0.67
    p.energy = 0.20
    p.spread = 1.0 + 0.06 * heave
    p.wave = 0.18 * sin(t * 1.7) * brace
    mats = solve(m, p)
    tail = m.tails[5]
    ids = [m.bones[name] for name in tail.bones]
    rest = np.array([apply(mats[idx], pt) for idx, pt in zip(ids, tail.spine)])
    # 换算到狐尾原点的模型空间。外圈半径覆盖玩家躯干。
    target = (snare_target(min(t, 4.56)) - vec([6.5, 0, 0])) / 1.2
    target += vec([0, 0.94, 0])
    close = smooth(t, 1.54, 2.38)
    target[1] += 0.12 * close
    uvals = np.linspace(0, 1, len(tail.spine))
    desired = np.zeros_like(tail.spine)
    root = rest[0]
    entry = target + vec([0.74, -0.30, 0.02])
    for j, u in enumerate(uvals):
        if u <= 0.56:
            q = u / 0.56
            # 尾根先从近侧越过腰背，再向左伸出，避免穿过胸腹。
            a = root
            b = root + vec([1.4, 1.05 + 0.6 * heave, 3.1])
            c = entry + vec([4.3, 1.9 + 0.4 * heave, 1.4])
            d = entry
            desired[j] = (1 - q) ** 3 * a + 3 * (1 - q) ** 2 * q * b + 3 * (1 - q) * q * q * c + q**3 * d
        else:
            q = (u - 0.56) / 0.44
            angle = q * (1.0 + 1.10 * close) * pi
            radius = 0.74 + 0.44 * (1 - close)
            desired[j] = target + vec([radius * cos(angle), -0.30 + 0.60 * q, radius * sin(angle)])
    reach = smooth(t, 0.65, 1.72) * (1 - smooth(t, 4.66, 6.6))
    # 先从近侧甩到身前，再伸长；尾干不会先缩成一个尖角后突然反转。
    turned = root + (rest - root) @ rot_y(-pi * smooth(reach, 0, 0.62)).T
    extension = smooth(reach, 0.24, 1)
    points = turned + (desired - turned) * extension
    lengths = np.linalg.norm(np.diff(points, axis=0), axis=1)
    stretches = np.r_[
        lengths[0] / tail.lengths[0],
        (lengths[:-1] + lengths[1:]) / (tail.lengths[:-1] + tail.lengths[1:]),
        lengths[-1] / tail.lengths[-1],
    ]
    for j, axes in enumerate(tail_frames(points, vec([0, 1, 0]))):
        idx = ids[j]
        # 毛束沿尾干生长，截面保留真实厚度和朱砂纹理。
        thickness = 1 + 0.13 * reach - 0.42 * reach * smooth(j / (len(ids) - 1), 0.42, 0.66)
        scale = np.diag([thickness, thickness, stretches[j]])
        mats[idx] = anchor(axes @ scale @ tail.axes[j].T, tail.spine[j], points[j])
    return mats


CLIPS = {"claw": (4.5, claw), "chase": (4.4, chase), "snare": (7.2, snare)}
