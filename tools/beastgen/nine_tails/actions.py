"""九尾妖狐的表演时间线。所有姿态角使用弧度，动作以秒为单位。"""

from math import cos, pi, sin

from .geometry import ease, fade, lerp, vec
from .rig import Control, grounded, portrait

TAU = 2 * pi
PAD = 0.157


def ribbon(t, *keys):
    """连续的标量关键帧。极值处停止，其余点按相邻的切线通过。"""
    if t <= keys[0][0]:
        return keys[0][1]
    if t >= keys[-1][0]:
        return keys[-1][1]

    def slope(i):
        x, a = keys[i]
        y, b = keys[i + 1]
        return (b - a) / (y - x)

    def joint(i):
        if i == 0 or i == len(keys) - 1:
            return 0.0
        a, b = slope(i - 1), slope(i)
        return 0.0 if a * b <= 0 else 2.0 * a * b / (a + b)

    for n, (r, y) in enumerate(keys[1:]):
        if r >= t:
            l, x = keys[n]
            f = (t - l) / (r - l)
            return lerp(x, y, ease(f)) + (r - l) * f * (1 - f) * ((1 - f) * joint(n) - f * joint(n + 1))


def beat(t, start, peak, end):
    return fade(t, start, peak) * (1 - fade(t, peak, end))


def blink(t, at, shut=0.098, open_=0.144, wait=0.025):
    return fade(t, at - shut, at) * (1 - fade(t, at + wait, at + wait + open_))


def idle(m, u):
    p = portrait(m)
    t = u * 8.0
    phase = u * TAU
    p.phase = phase
    # 从抬腕的姿势缓缓探爪，重心落到双前足后才向外张望。
    settle = ribbon(
        t,
        (0.0, 0.0),
        (0.61, 0.0),
        (1.183, 0.079),
        (2.324, 0.977),
        (2.54, 1.0),
        (5.539, 1.0),
        (6.032, 0.923),
        (6.71, 0.262),
        (7.211, 0.0),
        (8.0, 0.0),
    )
    support = ribbon(
        t, (0.0, 0.0), (1.77, 0.0), (2.605, 0.83), (3.16, 1.0), (4.927, 0.944), (5.872, 0.0), (8.0, 0.0)
    )
    watch = ribbon(
        t,
        (0.0, 0.0),
        (0.95, -0.106),
        (1.58, -0.07),
        (2.408, 0.08),
        (3.522, 0.814),
        (4.33, 1.0),
        (4.97, 0.964),
        (5.984, 0.41),
        (6.591, 0.029),
        (7.256, -0.061),
        (8.0, 0.0),
    )
    drop = beat(t, 1.4, 2.596, 3.562)
    curve = beat(t, 5.363, 6.124, 7.254)
    breath = sin(phase * 2)
    p.chest.xyz += vec(
        [
            0.071 * support - 0.057 * drop,
            0.024 * breath - 0.087 * drop + 0.014 * curve - 0.023 * support,
            -0.087 * support + 0.017 * curve,
        ]
    )
    p.waist.xyz += vec([0.07 * support, 0.027 * sin(2 * phase - 0.64) - 0.062 * drop, 0.056 * support])
    p.hip.xyz += vec([0.039 * support, 0.013 * sin(2 * phase - 0.82) - 0.039 * curve, 0.079 * support])
    p.hip.angles += vec([0.079 * support, 0.165 * support, -0.13 * curve])
    p.chest.angles += vec([-0.063 * support, -0.149 * support, 0.093 * drop])
    toe = p.feet["fore_far"]
    toe.xyz = lerp(toe.xyz, vec([-0.831, PAD, -0.34]), settle)
    toe.xyz += vec([-0.49 * sin(pi * settle), 0.029 * breath * (1 - settle), 0.108 * sin(pi * settle)])
    toe.angles = toe.angles * (1.0 - settle) + vec([0.0, 0.0, 0.43 * sin(pi * settle) ** 2])
    p.claws["fore_far"] = 0.18 * (1.0 - settle) + 0.294 * curve
    p.face.xyz += vec(
        [
            -0.66 * watch + 0.118 * support,
            -0.428 * watch - 0.208 * drop + 0.031 * breath,
            -0.32 * watch - 0.068 * support,
        ]
    )
    p.face.angles = vec(
        [
            0.222 - 0.131 * watch + 0.118 * drop + 0.047 * curve + 0.014 * breath,
            0.098 - 1.551 * watch + 0.028 * sin(phase * 2),
            -0.084 - 0.071 * curve + 0.11 * watch + 0.029 * sin(phase),
        ]
    )
    p.neck += vec([-0.107 * watch, -0.049 * watch + 0.015 * breath, 0.064 * curve])
    p.eyes = ribbon(
        t,
        (0.0, -0.4),
        (0.8, -0.144),
        (1.0, 0.428),
        (1.55, 0.093),
        (2.32, -0.723),
        (3.75, -0.4),
        (4.569, -0.29),
        (4.683, 0.876),
        (5.482, 0.677),
        (6.71, -0.165),
        (8.0, -0.4),
    )
    p.blink = max(
        0.109 + 0.075 * sin(phase) ** 2,
        0.261 * curve,
        blink(t, 1.352),
        blink(t, 4.164),
        blink(t, 5.587, 0.212, 0.312, 0.067),
    )
    p.squint = 0.057 * curve - 0.031 * support
    p.ears = (
        -0.092 + 0.324 * beat(t, 2.32, 2.647, 3.156) + 0.23 * watch,
        0.039 - 0.126 * watch + 0.202 * beat(t, 4.437, 4.747, 5.182),
    )
    p.spread = 1 + 0.042 * breath + 0.074 * curve
    p.twist = 0.205 * sin(phase - 0.12)
    p.energy = 0.876
    p.wave = 0.224 * sin(phase - 0.692) + 0.106 * watch
    p.burst = 0.086 * curve
    return p


WALK_LENGTH = 2.0
RUN_LENGTH = 5.0


def contact(leg, u, run):
    if run:
        offset = (0.102 if leg.sign > 0 else 0.0) + (0.455 if not leg.front else 0.0)
        return (u - offset) % 1.0, 0.244 if leg.front else 0.218
    offset = (0.0 if leg.sign > 0 else 0.5) - (0.203 if not leg.front else 0.0)
    return (u - offset) % 1.0, 0.603 if leg.front else 0.58


def step(leg, p, u, run):
    tag = leg.prefix
    t, duty = contact(leg, u, run)
    f = max(0.0, (t - duty) / (1.0 - duty))
    s = leg.sign
    foot = p.feet[tag]
    lift = sin(pi * f) ** 2
    sweep = sin(2 * pi * f)
    if not run:
        x = WALK_LENGTH * (t - 0.5 * duty - ease(f))
        y = lift * (0.261 if leg.front else 0.237)
        pitch = lift * (0.474 - 0.825 * f) + 0.232 * lift * sweep
        foot.xyz += vec([x, y, s * (0.054 * lift - 0.058)])
        p.shunts[tag] = vec([0.179 * x, -0.042 * x * x, 0.013 * lift * s])
        p.pasterns[tag] = lift * (0.314 if leg.front else 0.204) * (0.73 + sweep)
        foot.angles = vec([s * 0.071 * lift, -s * 0.095 * lift, pitch])
        return
    # 腾空时腕骨折起，先收脚再伸向下一处落点。后足在前足下方越过重心。
    x = RUN_LENGTH * (t - 0.5 * duty - ease(f))
    gather = beat(u, 0.107, 0.391, 0.661)
    if leg.front:
        extend = beat(f, 0.412, 0.774, 1.0)
        x += -0.177 - 0.159 * s + 0.223 * lift * sweep - 0.478 * extend
        y = lift * (0.836 + 0.23 * sin(f * TAU - 0.487)) + 0.279 * extend
        pitch = lift * (0.933 - 1.068 * f + 0.72 * sweep) - 0.21 * extend
        z = 0.026 + 0.106 * lift
        p.pasterns[tag] = lift * (0.438 + 0.229 * sweep) + 0.276 * extend
        p.shunts[tag] = vec([0.16 * x, -0.022 * x * x, 0.032 * s * lift + 0.103 * s * gather])
        p.pole_out[tag] = 0.362 * gather
    else:
        kick = fade(f, 0.0, 0.216) * (1.0 - fade(f, 0.271, 0.631))
        x += 0.096 - 0.137 * s + 0.398 * lift * sweep
        y = lift * (0.651 + 0.104 * sin(f * TAU - 0.13)) + 0.334 * kick
        pitch = lerp(lift * (0.796 - 0.822 * f + 0.423 * sweep), 2.311, kick**1.515)
        p.kicks[tag] = kick
        z = 0.022 - 0.078 * lift
        p.pasterns[tag] = lift * (0.337 - 0.198 * sweep)
        p.shunts[tag] = vec([0.111 * x, -0.027 * x * x, 0.021 * s * lift - 0.056 * s * gather])
        p.pole_out[tag] = -0.104 * gather
    foot.xyz += vec([x, y, s * z])
    foot.angles = vec([0.056 * lift * s, -0.122 * lift * s, pitch])


def walk(m, u):
    p = grounded(m)
    a = p.phase = u * TAU
    shoulder = sin(a - 0.334)
    hip = sin(a + 0.931)
    bob = -cos(2 * a - 1.415)
    p.chest = Control(
        vec([-0.041 + 0.019 * sin(2 * a - 0.51), -0.108 + 0.051 * bob, 0.081 * shoulder]),
        vec([-0.062 * shoulder, 0.137 * cos(a - 0.148), 0.049 * sin(2 * a - 0.274)]),
    )
    p.hip = Control(
        vec([0.016 + 0.021 * sin(2 * a + 0.97), -0.071 + 0.047 * sin(2 * a - 0.876), 0.091 * hip]),
        vec([-0.094 * hip, 0.158 * cos(a + 0.946), 0.06 * sin(2 * a + 0.872)]),
    )
    p.waist = Control(
        vec([0.008 * sin(2 * a), -0.031 + 0.044 * sin(2 * a - 1.79), 0.054 * sin(a - 0.017)]),
        vec([0.047 * cos(a - 0.46), -0.114 * cos(a + 0.421), -0.041 * bob]),
    )
    p.face = Control(
        vec(
            [
                -0.424 + 0.041 * sin(2 * a - 0.524),
                -0.482 + 0.036 * sin(2 * a + 1.473),
                -0.092 + 0.073 * sin(a - 0.465),
            ]
        ),
        vec([0.139 + 0.039 * cos(2 * a + 0.257), -1.237 + 0.099 * sin(a + 0.031), 0.042 * cos(a)]),
    )
    p.neck = vec([-0.04 - 0.021 * cos(2 * a), -0.042 + 0.024 * sin(a * 2 - 0.583), 0.012])
    p.ears = (0.037 + 0.066 * sin(a - 0.091), 0.025 - 0.083 * sin(a + 0.73))
    p.eyes = 0.287 - 0.32 * cos(a + 0.217)
    p.blink = 0.097 + 0.087 * sin(a - 0.239) ** 2
    for leg in m.legs:
        step(leg, p, u, False)
    p.stream = 0.055 + 0.035 * cos(2 * a - 0.211)
    p.spread = 0.935 + 0.044 * cos(a - 0.641)
    p.energy = 0.571
    p.twist = 0.19 * sin(a - 0.485)
    p.wave = -0.17 * sin(a - 0.085)
    return p


def gallop(m, u):
    p = grounded(m)
    a = p.phase = u * TAU
    load = cos(a - 0.18 * TAU)
    push = cos(a - 0.598 * TAU)
    gather = cos(a - 0.351 * TAU)
    leap = cos(a - 0.878 * TAU)
    p.chest = Control(
        vec([-0.036 + 0.193 * gather, -0.186 - 0.248 * load + 0.083 * leap, 0.061 * sin(a + 0.117)]),
        vec([-0.085 * sin(a + 0.317), 0.118 * sin(a - 0.91), 0.191 * load - 0.072 * gather]),
    )
    p.waist = Control(
        vec(
            [
                0.068 * sin(a - 0.617),
                -0.054 + 0.314 * gather + 0.134 * leap - 0.111 * cos(2 * a - 1.595),
                0.055 * sin(a + 0.141),
            ]
        ),
        vec([-0.047 * cos(a), -0.026, 0.116 * load - 0.093 * push]),
    )
    p.hip = Control(
        vec([-0.128 * gather, -0.132 - 0.229 * push + 0.074 * gather, 0.061 * sin(a + 0.38)]),
        vec([0.088 * sin(a - 0.53), -0.103 * cos(a - 0.527), -0.186 * push - 0.184 * gather]),
    )
    p.face = Control(
        vec(
            [
                -0.803 + 0.156 * gather,
                -0.768 - 0.236 * cos(a - 0.267 * TAU) + 0.151 * leap,
                -0.119 + 0.083 * sin(a - 0.567),
            ]
        ),
        vec([0.134 + 0.109 * sin(a - 1.07), -1.444 + 0.074 * sin(a), 0.026 * sin(2 * a)]),
    )
    p.neck = vec([-0.028 - 0.043 * sin(a - 0.628), -0.009 + 0.061 * push, 0.028])
    p.ears = (0.428 + 0.063 * sin(a), 0.394 + 0.094 * sin(a - 0.52))
    p.eyes = -0.002 + 0.204 * sin(a)
    p.blink = 0.126 + 0.117 * sin(a - 0.721) ** 2
    p.jaw = 0.073 + 0.024 * sin(a - 0.548)
    for leg in m.legs:
        step(leg, p, u, True)
    p.stream = 0.616 + 0.098 * cos(a + 0.187)
    p.spread = 0.893
    p.energy = 0.614
    p.wave = 0.113 * sin(a - 0.124)
    p.twist = 0.106 * cos(a - 0.117)
    return p


def strike(m, u):
    """俯身蓄力、蹬地跃出、探出右爪、横掠后压住落点。"""
    p = grounded(m)
    t = u * 2.84
    p.phase = u * TAU
    load = beat(t, 0.061, 0.676, 1.081)
    wind = beat(t, 0.203, 0.837, 1.206)
    jump = beat(t, 0.662, 1.182, 1.594)
    reach = beat(t, 0.94, 1.283, 1.601)
    slash = beat(t, 1.148, 1.437, 1.884)
    sink = beat(t, 1.299, 1.699, 2.258)
    recover = fade(t, 1.738, 2.76)
    focus = fade(t, 0.0, 0.362) * (1.0 - fade(t, 1.862, 2.577))
    # 身体在场景中确实向前移动。各足拥有各自的离地、触地时间。
    travel = ribbon(
        t,
        (0.0, 0.0),
        (0.593, 0.14),
        (0.808, -0.048),
        (1.227, -0.913),
        (1.577, -1.843),
        (1.866, -2.127),
        (2.36, -1.959),
        (2.84, -1.923),
    )
    p.travel = travel
    p.chest = Control(
        vec(
            [
                travel + 0.074 * load - 0.233 * jump - 0.143 * slash,
                -0.108 - 0.51 * load + 0.279 * jump - 0.431 * sink,
                0.054 - 0.204 * wind + 0.28 * slash + 0.042 * recover,
            ]
        ),
        vec(
            [
                0.176 * wind - 0.241 * slash,
                -0.081 - 0.127 * wind + 0.326 * slash,
                0.225 * load - 0.169 * jump + 0.19 * sink,
            ]
        ),
    )
    p.waist = Control(
        vec(
            [
                travel - 0.021 + 0.014 * wind,
                -0.087 - 0.245 * wind + 0.183 * jump - 0.179 * sink,
                -0.022 - 0.146 * wind + 0.156 * slash,
            ]
        ),
        vec(
            [
                -0.094 * wind + 0.132 * slash,
                -0.038 + 0.157 * wind - 0.19 * slash,
                0.142 * load - 0.209 * jump + 0.129 * sink,
            ]
        ),
    )
    p.hip = Control(
        vec(
            [
                travel + 0.066 * wind + 0.197 * jump,
                -0.059 - 0.398 * wind + 0.307 * jump - 0.359 * beat(t, 1.441, 1.771, 2.51),
                0.025 + 0.143 * wind - 0.134 * slash,
            ]
        ),
        vec([-0.124 * wind + 0.115 * slash, 0.13 * wind - 0.147 * slash, -0.158 * wind + 0.098 * sink]),
    )
    p.face = Control(
        vec(
            [
                travel - 0.445 - 0.204 * focus - 0.343 * jump,
                -0.418 - 0.78 * load + 0.208 * jump - 0.515 * sink + 0.12 * recover,
                -0.016 - 0.195 * wind + 0.275 * slash + 0.115 * recover,
            ]
        ),
        vec(
            [
                0.142 - 0.12 * load + 0.171 * slash + 0.047 * sink,
                -1.013 - 0.48 * focus + 0.34 * slash + 0.351 * recover,
                -0.036 - 0.197 * wind + 0.24 * slash - 0.071 * recover,
            ]
        ),
    )
    p.neck = vec([-0.105 * jump, 0.126 * load - 0.084 * reach, 0.065 * slash])
    p.blink = max(
        0.064 + 0.284 * load, 0.22 * slash, blink(t, 1.684, 0.082, 0.113), blink(t, 2.409, 0.103, 0.192)
    )
    p.jaw = ribbon(
        t,
        (0.0, 0.0),
        (0.434, 0.0),
        (0.859, 0.067),
        (1.063, 0.252),
        (1.238, 0.307),
        (1.408, 0.231),
        (1.573, 0.056),
        (1.736, 0.027),
        (2.036, 0.0),
    )
    p.squint = 0.094 * slash
    p.eyes = 0.327 - 0.752 * focus + 0.362 * wind + 0.729 * slash
    p.ears = (
        0.041 + 0.298 * load + 0.477 * jump + 0.214 * sink,
        0.038 + 0.391 * load + 0.416 * jump + 0.223 * slash,
    )
    p.feet["fore_near"] = Control(
        vec(
            [
                ribbon(
                    t,
                    (0.0, -1.23),
                    (0.706, -1.23),
                    (0.954, -1.544),
                    (1.134, -2.789),
                    (1.301, -3.921),
                    (1.434, -4.119),
                    (1.673, -3.443),
                    (1.817, -3.285),
                ),
                ribbon(
                    t,
                    (0.0, PAD),
                    (0.706, PAD),
                    (0.95, 0.865),
                    (1.137, 1.782),
                    (1.231, 1.934),
                    (1.417, 1.143),
                    (1.638, 0.336),
                    (1.817, PAD),
                ),
                ribbon(
                    t,
                    (0.0, 0.39),
                    (0.706, 0.39),
                    (0.96, 0.924),
                    (1.17, 1.456),
                    (1.383, 0.669),
                    (1.478, 0.28),
                    (1.73, 0.367),
                    (1.817, 0.422),
                ),
            ]
        ),
        vec(
            [
                0.363 * reach - 0.318 * slash,
                0.532 * wind + 0.347 * jump - 0.608 * slash,
                0.316 * wind - 0.812 * reach + 0.233 * slash,
            ]
        ),
    )
    p.feet["fore_near"].angles *= fade(t, 0.706, 0.925) * (1 - fade(t, 1.616, 1.817))
    p.claws["fore_near"] = fade(t, 0.909, 1.124) * (1 - fade(t, 1.404, 1.666))
    p.shunts["fore_near"] = vec([-0.143 * jump - 0.128 * reach, 0.023 * reach, 0.107 * jump])
    p.pasterns["fore_near"] = 0.546 * reach - 0.346 * slash
    p.pole_out["fore_near"] = 0.21 * jump
    # 左前足先落；后腿在两只前爪之间完成蹬伸和收腹。
    for name, initial, arrival, start, end, height, flex, drift in [
        ("fore_far", [-0.855, PAD, -0.387], [-2.896, PAD, -0.461], 0.854, 1.553, 1.027, 0.646, -0.203),
        ("hind_near", [1.191, PAD, 0.257], [-0.601, PAD, 0.241], 1.02, 1.957, 0.977, 1.005, 0.483),
        ("hind_far", [0.597, PAD, -0.466], [-1.454, PAD, -0.424], 0.958, 1.821, 0.901, 1.06, 0.579),
    ]:
        f = fade(t, start, end)
        foot = p.feet[name]
        foot.xyz = lerp(vec(initial), vec(arrival), f)
        foot.xyz += vec([drift, height, 0.076 if name == "hind_near" else -0.144]) * sin(pi * f) ** 2
        foot.angles[2] = flex * sin(pi * f) ** 2 * (1 + 0.528 * sin(TAU * f))
        if name.startswith("hind"):
            p.kicks[name] = 0.806 * beat(t, start, start + 0.22, end - 0.113)
            p.pasterns[name] = 0.214 * beat(t, start + 0.29, end - 0.179, end)
    p.stream = 0.08 + 0.375 * jump
    p.spread = 1.0 + 0.135 * load - 0.196 * jump + 0.123 * sink
    p.wave = 0.34 * wind - 0.453 * slash + 0.317 * beat(t, 1.417, 1.91, 2.785)
    p.twist = -0.284 * wind + 0.374 * slash - 0.211 * beat(t, 1.591, 1.983, 2.804)
    p.burst = 0.29 * load + 0.466 * beat(t, 1.263, 1.669, 2.424)
    p.energy = 0.657
    return p


def fan(m, u):
    # 前爪挑起时视线先越过肩头，九尾依次开向两侧；落腕后再收尾。
    p = grounded(m)
    t = 5.24 * u
    phase = p.phase = u * TAU
    open_tail = ribbon(
        t,
        (0.0, 0.0),
        (0.562, 0.035),
        (1.537, 0.857),
        (1.979, 1.0),
        (3.082, 1.0),
        (3.789, 0.804),
        (4.636, 0.097),
        (5.24, 0.0),
    )
    eye = fade(t, 0.334, 1.643) * (1 - fade(t, 3.543, 4.929))
    low = beat(t, 0.039, 0.637, 1.636)
    toss = beat(t, 0.796, 1.537, 2.61)
    dip = beat(t, 2.14, 3.021, 3.819)
    arm = fade(t, 0.437, 1.76) * (1 - fade(t, 2.609, 4.039))
    focus = beat(t, 1.621, 2.662, 3.742)
    p.chest = Control(
        vec(
            [
                0.05 * low - 0.121 * eye,
                -0.109 - 0.269 * low + 0.087 * toss - 0.257 * dip,
                0.071 * arm + 0.046 * sin(phase),
            ]
        ),
        vec([-0.085 * arm + 0.061 * dip, 0.098 * eye, 0.096 * low - 0.084 * toss + 0.134 * dip]),
    )
    p.waist = Control(
        vec([-0.023 * eye, -0.045 - 0.16 * low + 0.063 * toss - 0.129 * dip, 0.073 * sin(phase - 0.325)]),
        vec([0.034 * sin(phase), -0.184 * arm, 0.038 * low - 0.073 * toss + 0.084 * dip]),
    )
    p.hip = Control(
        vec([-0.043 * eye, -0.055 - 0.148 * low + 0.073 * toss - 0.066 * dip, 0.072 * cos(phase)]),
        vec([-0.058 * cos(phase), 0.105 * arm, -0.041 * low + 0.063 * toss]),
    )
    p.feet["fore_near"].xyz = vec([-1.323, PAD, 0.328])
    p.feet["fore_far"] = Control(
        vec(
            [
                -0.833 - 0.903 * arm - 0.164 * dip,
                PAD + 1.158 * arm + 0.157 * toss,
                -0.419 + 0.23 * arm - 0.34 * focus,
            ]
        ),
        vec([-0.246 * arm, -0.341 * arm, 0.879 * arm - 0.515 * focus]),
    )
    p.pasterns["fore_far"] = 0.262 * arm
    p.claws["fore_far"] = 0.27 * arm + 0.424 * focus
    p.feet["hind_near"].xyz = vec([1.186, PAD, 0.305])
    p.feet["hind_far"].xyz = vec([0.515, PAD, -0.428])
    p.face = Control(
        vec(
            [
                -0.287 - 0.282 * eye,
                -0.366 - 0.255 * low + 0.502 * toss - 0.281 * dip,
                0.073 - 0.181 * eye + 0.102 * arm,
            ]
        ),
        vec(
            [
                0.166 + 0.106 * low - 0.243 * toss + 0.158 * dip,
                -0.748 - 0.623 * eye + 0.124 * sin(phase),
                0.053 - 0.089 * eye - 0.085 * toss + 0.162 * dip,
            ]
        ),
    )
    p.eyes = ribbon(
        t,
        (0.0, -0.14),
        (0.324, -0.739),
        (1.512, 0.2),
        (2.19, 0.026),
        (2.517, -0.082),
        (3.308, 0.476),
        (4.331, -0.069),
        (5.24, -0.14),
    )
    p.squint = 0.089 * focus
    p.jaw = 0.051 * toss
    p.blink = max(
        0.083 + 0.144 * focus,
        blink(t, 0.655, 0.197, 0.275, 0.054),
        blink(t, 2.076, 0.126, 0.197, 0.063),
        0.243 * dip,
        blink(t, 4.205),
    )
    p.ears = (
        0.041 + 0.238 * low - 0.166 * toss + 0.258 * dip,
        0.078 + 0.26 * low - 0.104 * toss + 0.263 * dip,
    )
    p.energy = 0.612
    p.fan = open_tail
    p.crest = beat(t, 1.803, 2.942, 3.917)
    p.wave = -0.177 * sin(phase)
    p.twist = 0.171 * sin(phase - 0.29)
    p.burst = 0.226 * low + 0.097 * beat(t, 3.465, 4.051, 4.874)
    return p
