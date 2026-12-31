"""摄魂与幻身的独立动作；世界移动由本组 cast.js 控制。"""

from dataclasses import fields
from math import sin

from .actions import beat, fan, gallop, ribbon, strike
from .geometry import fade, lerp, vec
from .rig import Control, grounded, portrait


def blend_pose(first, second, amount):
    """过渡控制量后再解算骨长，避免直接混合蒙皮矩阵造成剪切。"""
    for field in fields(first):
        a, b = getattr(first, field.name), getattr(second, field.name)
        if isinstance(a, Control):
            value = Control(lerp(a.xyz, b.xyz, amount), lerp(a.angles, b.angles, amount))
        elif isinstance(a, dict):
            value = {}
            for key in a.keys() | b.keys():
                x, y = a.get(key, 0), b.get(key, 0)
                if isinstance(x, Control):
                    value[key] = Control(lerp(x.xyz, y.xyz, amount), lerp(x.angles, y.angles, amount))
                else:
                    value[key] = lerp(x, y, amount)
        elif isinstance(a, tuple):
            value = tuple(lerp(x, y, amount) for x, y in zip(a, b))
        else:
            value = lerp(a, b, amount)
        setattr(first, field.name, value)
    return first


def gaze(m, t):
    """偏头半眯，朱纹开光，维持视线后从容收起。"""
    p = portrait(m)
    focus = fade(t, 0.25, 1.45) * (1 - fade(t, 5.3, 6.9))
    tilt = beat(t, 0.08, 1.25, 4.1)
    release = fade(t, 2.0, 2.75)
    p.phase = t * 0.8
    p.face.angles = vec([0.20 + 0.12 * tilt, 0.10 - 1.42 * release, -0.06 - 0.19 * tilt])
    p.face.xyz += vec([-0.34 * release, -0.12 * tilt - 0.22 * release, 0.12 * tilt - 0.14 * release])
    p.neck += vec([-0.04 * release, -0.02 * tilt, 0.025 * sin(t)])
    p.blink = 0.10 + 0.32 * focus + 0.04 * sin(t * 1.3) ** 2
    p.squint = 0.045 * focus
    p.eyes = ribbon(t, (0, -0.55), (0.55, 0.40), (1.2, -0.30), (2.5, -0.42), (5.2, -0.42), (7.4, -0.30))
    p.ears = (-0.10 + 0.07 * focus, 0.04 + 0.16 * tilt)
    p.chest.xyz += vec([-0.06 * release, 0.018 * sin(t * 2), -0.06 * tilt])
    p.waist.angles += vec([0, 0.06 * tilt, -0.025 * focus])
    p.hip.angles += vec([0, -0.06 * tilt, 0])
    p.feet["fore_far"].xyz += vec([-0.04 * focus, 0.06 * focus, 0.015 * tilt])
    p.feet["fore_far"].angles[2] += 0.12 * focus
    p.spread = 1.0 + 0.055 * focus
    p.wave = 0.12 * sin(t * 0.85)
    p.twist = 0.13 * sin(t * 0.8 - 0.4)
    p.energy = 0.38
    return p


def copies_body(m, t):
    """真身展开幻身，再疾奔跃爪；不借用其他组的动作。"""
    if t < 2.65:
        p = fan(m, min(t / 3.1, 1.0))
        p.face.angles[1] = lerp(p.face.angles[1], -1.36, fade(t, 1.4, 2.4))
        return blend_pose(p, gallop(m, (t - 2.4) / 1.05), fade(t, 2.1, 2.65))
    if t < 5.15:
        run = gallop(m, (t - 2.4) / 1.05)
        attack = strike(m, max(0, (t - 4.9) / 2.84))
        return blend_pose(run, attack, fade(t, 4.70, 5.15))
    if t < 7.55:
        return strike(m, (t - 4.9) / 2.84)
    p = copies_rest(m, t)
    if t < 8.05:
        return blend_pose(strike(m, min(1, (t - 4.9) / 2.84)), p, fade(t, 7.55, 8.05))
    return p


def copies_rest(m, t):
    """跃爪落地后，真身继续注视目标。"""
    p = grounded(m)
    rest = fade(t, 7.74, 9.5)
    p.face = Control(vec([-0.52, -0.49 + 0.24 * rest, 0.10]), vec([0.17, -1.35 + 0.15 * rest, -0.04]))
    p.blink = 0.17
    p.ears = (0.12, 0.16)
    p.phase = t
    p.stream = 0.20 * (1 - rest)
    p.wave = 0.12 * sin(t)
    p.energy = 0.5
    # 末段以近身探爪接修士出剑，不再施放第二轮法术。
    jab = beat(t, 8.75, 9.65, 10.55)
    load = beat(t, 8.65, 9.12, 9.6)
    p.chest.xyz += vec([-0.17 * jab, -0.18 * load, 0.08 * jab])
    p.waist.xyz += vec([-0.06 * jab, -0.08 * load, -0.04 * jab])
    p.hip.xyz += vec([0.04 * load, -0.10 * load, 0])
    p.face.xyz += vec([-0.20 * jab, -0.14 * load, 0.08 * jab])
    p.face.angles[2] += 0.06 * jab
    p.feet["fore_near"].xyz += vec([-1.10 * jab, 0.85 * jab, 0.32 * jab])
    p.feet["fore_near"].angles[2] = -0.40 * jab
    p.claws["fore_near"] = 0.6 * jab
    return p


def copies(m, t):
    p = copies_body(m, t)
    chase = fade(t, 2.0, 3.0) * (1 - fade(t, 7.0, 8.4))
    running = fade(t, 2.1, 2.65) * (1 - fade(t, 4.7, 5.15))
    for leg in m.legs:
        if not leg.front:
            p.feet[leg.prefix].angles[2] *= 1 - 0.50 * running
            p.kicks[leg.prefix] = p.kicks.get(leg.prefix, 0) * (1 - 0.25 * running)
    p.phase = t * 1.65
    p.fan = 0.34 * beat(t, 0.15, 1.1, 2.7)
    p.stream = 0.16 + 0.31 * chase
    p.burst = 0.10 * beat(t, 0.2, 1.2, 2.8)
    p.spread = 1.04 - 0.10 * chase
    p.wave = 0.14 * sin(t * 1.1)
    p.twist = 0.11 * sin(t * 0.9)
    p.energy = 0.55
    return p


def mindAir(m, t):
    """腾空幻身始终收腿，昂颈后持续张口吐息。"""
    p = grounded(m)
    cast = fade(t, 2.65, 3.1) * (1 - fade(t, 5.9, 6.25))
    p.phase = t * 1.3 + 1.7
    p.chest.xyz = vec([-0.12, 0.03 * sin(t * 2.1), 0.03])
    p.chest.angles = vec([0.02, -0.03, -0.10 * cast])
    p.hip.xyz = vec([0.08, -0.08, 0.01])
    p.hip.angles = vec([0.03, 0.06, -0.11])
    p.waist.xyz = vec([0.02, -0.05, 0])
    p.face = Control(vec([-0.66, -0.36, -0.11]), vec([0.12, -1.43, -0.18 * cast]))
    p.jaw = 0.36 * cast
    p.blink = 0.17 + 0.07 * cast
    p.eyes = -0.2
    p.ears = (0.29, 0.34)
    for leg in m.legs:
        foot = p.feet[leg.prefix]
        foot.xyz += vec([0.45 if leg.front else -0.52, 0.82 if leg.front else 0.65, leg.sign * 0.07])
        foot.angles[2] = 0.70 if leg.front else 0.86
        p.pasterns[leg.prefix] = 0.35
    p.fore_fold = 0.48
    p.hind_fold = 0.60
    p.stream = 0.46
    p.spread = 0.94
    p.wave = 0.17 * sin(t * 1.4)
    p.twist = 0.12 * sin(t)
    p.energy = 0.55
    return p


def mindSide(m, t):
    """侧翼幻身保持走动，抬爪引出共享的三枚狐火。"""
    p = portrait(m)
    cast = fade(t, 2.7, 3.8) * (1 - fade(t, 6.6, 7.8))
    p.phase = t * 1.6 + 3.0
    p.face = Control(vec([-0.40, -0.32, 0.09]), vec([0.19, -1.24, -0.07]))
    p.face.angles[2] += 0.05 * sin(t * 1.5)
    p.blink = 0.22
    p.eyes = -0.28
    p.feet["fore_far"].xyz = vec([-1.8, 1.00 + 0.18 * cast, -0.22])
    p.feet["fore_far"].angles = vec([0.08, 0.20, 0.52])
    p.claws["fore_far"] = 0.45 * cast
    stride = sin(t * 3.8)
    p.feet["fore_near"].xyz += vec([0.15 * stride, 0.12 * max(0, stride), 0])
    p.feet["hind_far"].xyz += vec([-0.15 * stride, 0.10 * max(0, -stride), 0])
    p.chest.xyz += vec([0.02 * stride, -0.05 * cast, 0.05 * sin(t)])
    p.hip.angles[1] += 0.10 * sin(t)
    p.spread = 1.12
    p.wave = 0.20 * sin(t * 1.1 + 2)
    p.twist = 0.19 * sin(t * 0.8)
    p.energy = 0.62
    return p


CLIPS = {
    "gaze": (7.4, gaze),
    "copies": (12.0, copies),
    "mindAir": (12.0, mindAir),
    "mindSide": (12.0, mindSide),
}
