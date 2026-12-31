"""九尾妖狐妖火三式。动作与发射部位都沿用白狐原稿骨架。"""

from math import atan, pi, sin

from .geometry import vec
from .rig import Control, grounded


def smooth(t, a, b):
    u = max(0.0, min(1.0, (t - a) / (b - a)))
    return u * u * (3 - 2 * u)


def window(t, a, b, c, d):
    return smooth(t, a, b) * (1 - smooth(t, c, d))


def base(m, t):
    p = grounded(m)
    p.phase = t * 0.82
    p.face = Control(vec([-0.12, 0.04, 0.03]), vec([0.09, -1.47, 0]))
    p.chest.xyz = vec([0, 0.015 * sin(t * 2), 0])
    p.waist.xyz = vec([0, 0.012 * sin(t * 2 - 0.4), 0])
    p.hip.xyz = vec([0, 0.008 * sin(t * 2 - 0.7), 0])
    p.energy = 0.52
    p.eyes = -0.2
    p.ears = (0.03, 0.06)
    p.feet["fore_near"].xyz = vec([-1.42, 0.157, 0.39])
    p.feet["fore_far"].xyz = vec([-1.2, 0.157, -0.41])
    p.feet["hind_near"].xyz = vec([1.12, 0.157, 0.32])
    p.feet["hind_far"].xyz = vec([0.63, 0.157, -0.42])
    return p


def sparks(m, t):
    p = base(m, t)
    gather = window(t, 0.12, 1.12, 3.05, 4.45)
    cast = window(t, 1.37, 1.92, 2.9, 3.55)
    p.fan = 0.1 + 0.9 * gather
    p.crest = 0.25 * gather
    p.spread = 1 + 0.06 * gather
    p.burst = 0.12 * gather
    p.chest.xyz += vec([0.08 * gather, -0.17 * gather, 0])
    p.hip.xyz += vec([0.04 * gather, -0.08 * gather, 0])
    p.waist.xyz += vec([0.04 * gather, -0.1 * gather, 0])
    p.face.xyz += vec([-0.2 * cast, 0.13 * cast, 0.02 * sin(t * 2)])
    p.face.angles += vec([-0.1 * cast, 0.12 * sin(t * 0.9) * gather, -0.05 * cast])
    p.feet["fore_far"].xyz += vec([-0.35 * cast, 0.45 * cast, 0.05 * cast])
    p.feet["fore_far"].angles = vec([0, -0.15 * cast, 0.65 * cast])
    p.claws["fore_far"] = 0.45 * cast
    p.eyes = -0.3 + 0.5 * cast
    p.blink = 0.06 + 0.13 * cast
    p.wave = 0.11 * sin(t * 1.5) * gather
    p.twist = 0.08 * sin(t * 1.4)
    return p


def breath(m, t):
    p = base(m, t)
    lift = window(t, 0.45, 1.18, 4.62, 5.55)
    fire = window(t, 1.18, 1.43, 4.12, 4.4)
    load = window(t, 0.08, 0.57, 0.75, 1.23)
    p.chest.xyz += vec([0.12 * load + 0.05 * fire, -0.28 * load + 0.1 * lift, 0])
    p.waist.xyz += vec([0.08 * load, -0.22 * load + 0.06 * lift, 0])
    p.hip.xyz += vec([0.02 * load, -0.2 * load, 0])
    p.chest.angles = vec([0, -0.04 * lift, -0.1 * fire])
    p.hip.angles = vec([0, 0.05 * lift, 0.07 * lift])
    p.face.xyz += vec([-0.25 * fire, 0.2 * lift - 0.08 * fire, 0.09 * sin((t - 1.3) * 1.5) * fire])
    sweep = sin((t - 1.35) / 3 * 1.55 - 0.75)
    p.face.angles = vec(
        [-atan((1.5 + 1.4 * sweep) / 28) * fire, -pi / 2 + 0.147 * sweep * fire, -0.025 * fire]
    )
    p.jaw = 0.02 + 0.37 * fire
    p.squint = 0.17 * fire
    p.blink = 0.02 + 0.08 * fire
    p.ears = (-0.1 * fire, -0.08 * fire)
    p.fore_fold = 0.65 * lift
    p.hind_fold = 0.72 * lift
    for leg in m.legs:
        toe = p.feet[leg.prefix]
        toe.xyz += vec(
            [(0.33 if leg.front else -0.16) * lift, 0.51 * lift, (0.04 if leg.sign > 0 else -0.04) * lift]
        )
        toe.angles[2] = (0.56 if leg.front else -0.3) * lift
    p.stream = 0.29 * lift
    p.spread = 1 + 0.06 * fire
    p.wave = 0.1 * sin(t * 2)
    p.burst = 0.12 * load
    return p


def lotus(m, t):
    p = base(m, t)
    gather = window(t, 0.1, 0.87, 1.15, 1.75)
    cast = window(t, 0.6, 1.27, 1.55, 2.18)
    watch = window(t, 1.4, 2.2, 7.65, 8.75)
    p.chest.xyz += vec([0.1 * gather, -0.19 * gather + 0.05 * cast, 0])
    p.hip.xyz += vec([0.06 * gather, -0.13 * gather, 0])
    p.waist.xyz += vec([0.08 * gather, -0.16 * gather, 0])
    p.chest.angles = vec([-0.06 * cast, -0.1 * cast, -0.08 * cast])
    p.face.xyz += vec([-0.12 * watch, 0.28 * cast + 0.12 * watch, 0])
    p.face.angles += vec([-0.05 * cast, 0.10 * watch, -0.07 * watch])
    p.feet["fore_near"].xyz += vec([-0.5 * cast, 1.17 * cast, -0.12 * cast])
    p.feet["fore_near"].angles = vec([-0.16 * cast, -0.3 * cast, 0.8 * cast])
    p.claws["fore_near"] = 0.7 * cast
    p.feet["fore_far"].xyz += vec([-0.18 * cast, 0, 0])
    p.fan = 0.16 + 0.7 * window(t, 0.2, 1.1, 2.2, 3.55)
    p.crest = 0.25 * cast
    p.burst = 0.13 * cast
    p.wave = 0.07 * sin(t * 1.3)
    p.twist = 0.07 * sin(t * 0.9)
    p.eyes = 0.25 * watch
    p.blink = 0.08 + 0.07 * watch
    return p


CLIPS = {"sparks": (5.8, sparks), "breath": (6.5, breath), "lotus": (9.4, lotus)}
