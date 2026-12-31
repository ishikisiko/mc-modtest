"""天狐法相：显化、神爪、九尾横扫和随头转动的离火。"""

from math import pi, sin

from .actions import ribbon
from .coat import HIP
from .geometry import apply, fade, rot_y, vec
from .rig import grounded, solve


def avatar_base(m, t):
    p = grounded(m)
    p.phase = t * 0.44
    p.energy = 0.25
    p.fan = 1.0
    p.spread = 1.12
    p.wave = 0.035 * sin(t * 0.8)
    p.face.xyz = vec([-0.08, 0.11, 0.03])
    p.face.angles = vec([0.10, -1.08, -0.025])
    p.chest.xyz[1] = 0.025 * sin(t * 1.2)
    p.eyes = -0.2
    p.ears = (-0.10, 0.03)
    return p


def descent(m, t):
    p = avatar_base(m, t)
    unfurl = fade(t, 1.25, 4.45)
    p.fan = 0.08 + 0.92 * unfurl
    p.fold = 0.8 * (1.0 - unfurl)
    p.spread = 0.68 + 0.5 * unfurl
    p.burst = 0.1 * sin(pi * unfurl)
    p.face.xyz += vec([0.12 * (1 - unfurl), -0.31 * (1 - unfurl), 0.0])
    p.face.angles[0] = 0.3 - 0.23 * unfurl
    p.face.angles[1] = -0.72 - 0.38 * unfurl
    p.jaw = 0.10 * fade(t, 3.3, 3.9) * (1 - fade(t, 4.4, 4.9))
    return p


def palm(m, t):
    p = avatar_base(m, t)
    lift = ribbon(t, (0, 0), (0.55, 0), (1.7, 1), (2.25, 1), (2.79, 0), (3.45, 0), (4.8, 0.03), (6.6, 0))
    slam = fade(t, 2.26, 2.81)
    recover = fade(t, 3.7, 5.7)
    p.chest.xyz += vec(
        [0.18 * lift - 0.18 * slam * (1 - recover), 0.18 * lift - 0.16 * slam * (1 - recover), -0.08 * lift]
    )
    p.chest.angles = vec([-0.055 * lift, -0.12 * lift, -0.06 * lift])
    p.waist.xyz += vec([0.07 * lift, 0.07 * lift, -0.045 * lift])
    p.face.xyz += vec([-0.14 * slam * (1 - recover), -0.14 * slam * (1 - recover), 0])
    p.face.angles[0] += 0.1 * slam * (1 - recover)
    foot = p.feet["fore_near"]
    foot.xyz = vec([-1.73 + 0.37 * lift, 0.19 + 2.00 * lift, 0.91 - 0.16 * lift])
    foot.xyz[0] += 0.2 * recover
    foot.xyz[2] -= 0.36 * recover
    foot.angles = vec([-0.08 * lift, -0.15 * lift, 0.62 * lift])
    p.claws["fore_near"] = 0.60 * fade(t, 1.2, 2.3) * (1 - fade(t, 3.35, 4.4))
    p.pasterns["fore_near"] = 0.34 * lift
    p.pole_out["fore_near"] = 0.18 * lift
    p.feet["fore_far"].xyz += vec([0.09 * lift, 0, -0.10 * lift])
    p.fan = 0.94
    p.wave = -0.11 * lift
    return p


def skyTails(m, t):
    p = avatar_base(m, t)
    coil = fade(t, 0.35, 1.75)
    strike = fade(t, 1.85, 3.15)
    restore = fade(t, 4.55, 6.95)
    drive = (-0.65 * coil + 1.95 * strike) * (1 - restore)
    p.hip.angles[1] = 0.25 * drive
    p.waist.angles[1] = 0.18 * drive
    p.chest.angles[1] = 0.10 * drive
    p.chest.xyz[1] -= 0.10 * coil * (1 - restore)
    p.hip.xyz += vec([0.06 * coil, -0.12 * coil * (1 - restore), -0.15 * drive])
    p.face.angles[1] -= 0.16 * drive
    p.feet["hind_near"].xyz += vec([0.15 * coil, 0, 0.22 * coil])
    p.feet["hind_far"].xyz += vec([-0.17 * coil, 0, -0.18 * coil])
    p.energy = 0.45
    p.crest = 0.1 * strike * (1 - restore)
    matrices = solve(m, p)
    # 九条完整尾巴依次传力，整尾绕尾根旋转，保持节长和真实外轮廓。
    for i, tail in m.tails.items():
        lag = 0.035 * i
        coil_i = fade(t - lag, 0.35, 1.75)
        stroke_i = fade(t - lag, 1.85, 3.15)
        settle_i = fade(t - lag, 4.55, 6.95)
        yaw = (-0.72 * coil_i + 2.25 * stroke_i) * (1 - settle_i)
        rotation = rot_y(yaw)
        origin = apply(p.hip.transform(HIP), tail.spine[0])
        for name in tail.bones:
            j = m.bones[name]
            matrices[j, :, :3] = rotation @ matrices[j, :, :3]
            matrices[j, :, 3] = origin + rotation @ (matrices[j, :, 3] - origin)
    return matrices


def ray(m, t):
    p = avatar_base(m, t)
    charge = fade(t, 0.4, 1.9)
    fire = fade(t, 2.1, 2.42) * (1 - fade(t, 5.7, 6.15))
    sweep = ribbon(t, (0, -1.18), (2.1, -1.18), (2.5, -1.18), (5.65, -1.92), (6.9, -1.35), (8.0, -1.08))
    p.face.angles = vec([0.11 + 0.22 * fire, sweep, -0.025])
    p.face.xyz += vec([0.12 * charge - 0.18 * fire, 0.19 * charge - 0.13 * fire, -0.035 * fire])
    p.jaw = 0.57 * charge * (1 - fade(t, 6.1, 6.85))
    p.neck += vec([0.045 * charge, 0.05 * charge, -0.05 * fire])
    p.chest.xyz += vec([0.12 * charge, -0.12 * fire, 0])
    p.chest.angles[2] = -0.045 * fire
    p.feet["fore_near"].xyz += vec([-0.20 * fire, 0, 0.09 * fire])
    p.feet["fore_far"].xyz += vec([-0.18 * fire, 0, -0.09 * fire])
    p.fan = 1
    p.wave = -0.05 * fire
    p.ears = (0.12 * charge, 0.12 * charge)
    p.eyes = -0.55
    return p


def avatarReal(m, t):
    """显化时真身独立施法，随后恢复四足支撑。"""
    p = grounded(m)
    cast = fade(t, 0.2, 1.45) * (1 - fade(t, 4.65, 5.9))
    p.face.xyz = vec([-0.10, 0.12 + 0.15 * cast, 0.09])
    p.face.angles = vec([0.12 - 0.18 * cast, -1.12 + 0.22 * cast, -0.03])
    p.chest.xyz[1] = -0.12 * cast
    p.feet["fore_far"].xyz += vec([-0.17 * cast, 0.88 * cast, 0.05 * cast])
    p.feet["fore_far"].angles[2] = 0.63 * cast
    p.pasterns["fore_far"] = 0.15 * cast
    p.fan = 0.4 + 0.35 * cast
    p.phase = t * 0.8
    p.energy = 0.4
    p.eyes = -0.2
    return p


def avatarFree(m, t):
    """法相自主攻击时，真身保持独立的落足与扑击节奏。"""
    p = grounded(m)
    cycle = (t * 1.1) % 1.0
    for leg in m.legs:
        phase = cycle + (0 if leg.prefix in ("fore_near", "hind_far") else 0.5)
        u = phase % 1
        foot = p.feet[leg.prefix]
        foot.xyz[0] += 0.30 * sin(2 * pi * u)
        foot.xyz[1] += 0.21 * max(0, sin(2 * pi * u))
    p.face.xyz = vec([-0.06, 0.08, 0.02])
    p.face.angles = vec([0.10, -1.16, -0.03])
    p.chest.xyz[1] = 0.028 * sin(4 * pi * cycle)
    p.hip.xyz[1] = -0.025 * sin(4 * pi * cycle)
    p.fan = 0.15
    p.stream = 0.22
    p.phase = t * 1.5
    p.energy = 0.45
    swipe = fade(t, 4.48, 4.83) * (1 - fade(t, 5.1, 5.47))
    p.feet["fore_near"].xyz += vec([-0.62 * swipe, 0.72 * swipe, -0.18 * swipe])
    p.feet["fore_near"].angles[2] = 0.37 * swipe
    p.claws["fore_near"] = 0.6 * swipe
    p.chest.xyz[0] -= 0.15 * swipe
    p.chest.angles[1] = 0.08 * swipe
    return p


CLIPS = {
    "descent": (7.5, descent),
    "palm": (6.6, palm),
    "skyTails": (7.8, skyTails),
    "ray": (8.0, ray),
    "avatarReal": (8.0, avatarReal),
    "avatarFree": (8.0, avatarFree),
}
