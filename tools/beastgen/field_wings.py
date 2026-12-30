"""Wing spars, vanes, contour feathers and perching feet in authored model space."""

from math import cos, radians, sin

from .field_rig import SIDES

RAPTORS = {"windcut_vulture", "oak_canopy_owl"}
WADERS = {"stonebank_heron", "pine_crested_pheasant", "saltbill_runner"}


def raptor_wings(angles, fold, shoulder, wrist, tip):
    for s, side in SIDES:
        suffix = "_neg_1" if s < 0 else "1"
        angles["wing" + suffix] = (-136 * fold, -s * 76 * fold, s * (shoulder + 52 * fold))
        angles["wingtip" + suffix] = (15 * fold, s * 10 * fold, s * (wrist - 11 * fold))
        angles["primary_" + side] = (tip * 0.24, -s * (7 * fold + tip * 0.24), s * (tip - 7 * fold))


def raptor(r, owl):
    # Both profiles have spread wings at bind. The shoulder, wrist and primary
    # fan are separate so that the tip can trail the power stroke and fold back.
    if owl:
        r.torso((0, 0.81, 0))
        r.grain = {0: "feather", 1: "down", 2: "feather", 3: "feather"}
        r.steps(0.137, 0.095)
        for s, side in SIDES:
            r.box("head", 6, (s * 0.249, 1.212, 0.338), (0.183, 0.055, 0.049), (0, 0, s * 28), fine=True)
            r.beam("head", 3, (s * 0.107, 1.444, 0.317), (s * 0.369, 1.53, 0.284), 0.063, taper=0.66)
            r.box("body", 3, (s * 0.288, 0.55, 0.101), (0.143, 0.355, 0.277), (7, 0, s * 17), taper=1.26)
            r.box("body", 6, (s * 0.205, 1.028, 0.302), (0.243, 0.113, 0.183), (-12, 0, s * 18), taper=0.77)
        r.box("body", 2, (0, 0.932, -0.312), (0.6, 0.399, 0.184), (12, 0, 0), taper=0.73)
    else:
        r.torso((0, 0.78, 0))
        r.grain = {0: "feather", 1: "feather", 2: "feather", 3: "down", 5: "horn"}
        r.steps(0.168, 0.107)
        r.take("body", range(21))
        r.take("head", [2, 4, 5, 6, 7])
        r.box("body", 0, (0, 0.624, 0.027), (0.511, 0.522, 0.823), (8, 0, 0), taper=1.38)
        r.box("body", 1, (0, 1.012, -0.006), (0.769, 0.413, 0.872), (-9, 0, 0), taper=0.71)
        r.box("body", 3, (0, 0.921, 0.434), (0.493, 0.379, 0.405), (11, 0, 0), taper=1.23)
        r.box("body", 2, (0, 0.506, 0.295), (0.479, 0.412, 0.538), (14, 0, 0), taper=1.28)
        r.box("body", 0, (0, 0.418, 0.073), (0.483, 0.19, 0.579), (8, 0, 0), taper=1.21)
        r.joint("tail", "body", (0, 0.625, -0.389))
        for i in range(-2, 3):
            r.box(
                "tail",
                0 if abs(i) < 2 else 2,
                (i * 0.131, 0.55 - abs(i) * 0.026, -0.748),
                (0.171, 0.092, 0.898 - abs(i) * 0.095),
                (-12, -i * 6, 0),
            )
            r.box(
                "tail",
                6,
                (i * 0.164, 0.467 - abs(i) * 0.014, -1.137 + abs(i) * 0.049),
                (0.151, 0.095, 0.215),
                (-12, -i * 6, 0),
                fine=True,
            )
        r.box("head", 4, (0, 1.283, 0.643), (0.386, 0.242, 0.393), (8, 0, 0), taper=0.78)
        r.box("head", 5, (0, 1.059, 1.114), (0.19, 0.209, 0.174), (-18, 0, 0), taper=1.21)
        r.beam("head", 6, (0, 0.99, 1.105), (0, 0.901, 1.037), 0.133, 0.123, taper=0.48)
        r.box("body", 3, (0, 1.092, 0.473), (0.752, 0.161, 0.532), (13, 0, 0), taper=0.86)
        for s, _ in SIDES:
            r.box("head", 2, (s * 0.191, 1.286, 0.74), (0.067, 0.07, 0.242), (16, 0, 0), taper=0.86)
            r.box("head", 7, (s * 0.174, 1.212, 0.779), (0.06, 0.079, 0.114), (0, -s * 11, 0))
            r.box("head", 6, (s * 0.204, 1.209, 0.794), (0.018, 0.051, 0.043), (0, -s * 11, 0))
            r.beam(
                "body",
                3,
                (s * 0.126, 1.008, 0.603),
                (s * 0.101, 0.816, 0.748),
                0.147,
                0.134,
                taper=0.42,
                fine=True,
            )
            r.box("head", 6, (s * 0.144, 1.161, 0.962), (0.022, 0.043, 0.085), fine=True)
            r.beam("body", 3, (s * 0.284, 1.079, 0.531), (s * 0.227, 0.74, 0.719), 0.192, 0.147, taper=0.3)
            r.beam("body", 1, (s * 0.266, 0.925, 0.361), (s * 0.344, 0.597, 0.476), 0.159, 0.212, taper=0.56)
            r.box("body", 2, (s * 0.271, 0.653, -0.243), (0.224, 0.349, 0.761), (-9, 0, s * 6), taper=0.68)
            r.beam("body", 0, (s * 0.228, 0.795, 0.096), (s * 0.296, 0.418, -0.25), 0.173, 0.231, taper=0.51)
    for s, side in SIDES:
        raptor_side(r, owl, s, side)


def raptor_side(r, owl, s, side):
    suffix = "_neg_1" if s < 0 else "1"
    shoulder = (s * 0.328, 1.086 if owl else 1.041, 0.056)
    scale = 0.728 if owl else 1

    def at(x, y, z):
        return (shoulder[0] + s * x * scale, shoulder[1] + y * scale, shoulder[2] + z * scale)

    def feather(bone, mat, pos, size, pitch, yaw, bank=0, *, fine=False):
        r.box(bone, mat, at(*pos), tuple(scale * k for k in size), (pitch, s * yaw, s * bank), fine=fine)

    inner = r.joint("wing" + suffix, "body", shoulder)
    wrist = r.joint("wingtip" + suffix, inner, at(0.918, 0.131, 0.074))
    primary = r.joint("primary_" + side, wrist, at(1.386, 0.12, 0.023))
    r.bones[inner]["boxes"].clear()
    r.bones[wrist]["boxes"].clear()
    mid, light, dark, edge = (2, 3, 0, 1) if owl else (2, 1, 6, 0)
    r.beam(inner, mid, at(-0.052, 0, 0.012), at(0.98, 0.138, 0.083), 0.242 * scale, 0.494 * scale, taper=0.78)
    feather(inner, mid, (0.462, 0.069, -0.16), (1.021, 0.149, 0.744), 5, -5, 7)
    feather(inner, light, (0.412, 0.154, 0.088), (0.935, 0.121, 0.353), 4, -4, 7)
    for i in range(5):
        x = 0.115 + i * 0.187
        feather(
            inner,
            edge if i < 3 else mid,
            (x, 0.018 + 0.025 * i, -0.345),
            (0.236, 0.102, 0.704 - 0.036 * i),
            -10,
            -8 + i * 3,
            7,
        )
        feather(
            inner,
            light,
            (x, 0.104 + 0.025 * i, -0.148 - 0.028 * (i % 2)),
            (0.166, 0.063, 0.406),
            -11,
            -5,
            7,
            fine=True,
        )
    feather(wrist, mid, (1.172, 0.12, -0.031), (0.681, 0.153, 0.58), 0, 15, -2)
    feather(wrist, light, (1.141, 0.195, 0.107), (0.559, 0.081, 0.258), 0, 15, -2)
    for i in range(6):
        bone = wrist if i < 2 else primary
        # The owl's broad tips overlap. The vulture's outer primaries spread
        # apart and taper at the free end while staying joined at the wrist.
        yaw = -5 - i * (6 if owl else 10)
        length = 0.719 + (0.022 if owl else 0.036) * i
        dx, dz = -sin(radians(yaw)) * length, -cos(radians(yaw)) * length
        x, y, z = 0.991 + 0.114 * i, 0.076 - 0.011 * i, 0.069 + 0.016 * i
        r.box(
            bone,
            edge if i < 2 else dark,
            at(x + dx * 0.5, y, z + dz * 0.5),
            (scale * 0.241, scale * length, scale * 0.094),
            (-95 + i, s * yaw, -s * 4),
            taper=0.92 if owl else 0.61,
        )
        feather(
            bone,
            mid,
            (x + dx * 0.245, y + 0.052, z + dz * 0.245),
            (0.211, 0.083, length * 0.548),
            -5 + i,
            yaw,
            -4,
            fine=True,
        )
        if owl:
            feather(
                bone,
                edge if i % 2 == 0 else 3,
                (x + dx * 0.762, y + 0.037, z + dz * 0.762),
                (0.174, 0.06, 0.12),
                -6 + i * 2,
                yaw,
                -4,
                fine=True,
            )
    # Scaled feet with an independently folding ankle and three hooked claws.
    if owl:
        r.bones["foot" + suffix]["boxes"].clear()
    x = s * 0.196
    hip, knee, ankle = (x, 0.446, 0.156), (x, 0.247, 0.012), (x, 0.098, 0.226)
    upper, shin, foot = r.leg("foot" + suffix, s, 0, hip, knee, ankle)
    r.beam(upper, 2, hip, knee, 0.155, 0.19, taper=0.72)
    r.beam(shin, 8 if owl else 5, knee, ankle, 0.094, 0.106, taper=0.89)
    r.box(foot, 4 if owl else 5, (x, 0.09, 0.255), (0.198, 0.113, 0.185), taper=0.83)
    for i in (-1, 0, 1):
        z = 0.465 - 0.032 * abs(i)
        r.beam(foot, 8 if owl else 5, (x + 0.047 * i, 0.103, 0.29), (x + 0.092 * i, 0.075, z), 0.055, taper=0.83)
        r.box(foot, 5 if owl else 6, (x + 0.093 * i, 0.04, z + 0.026), (0.048, 0.075, 0.083), taper=0.82)


def bat(r):
    r.torso((0, 0.391, -0.012))
    r.grain = {0: "down", 1: "leaf", 3: "leaf"}
    r.joint("head", "body", (0, 0.516, 0.142))
    r.beam("body", 1, (0, 0.39, -0.18), (0, 0.181, -0.54), 0.225, 0.112, taper=0.29)
    for s, side in SIDES:
        inner = "wing_" + side
        tip = r.split(inner, "wingtip_" + side, (s * 0.603, 0.604, 0.123), [1, 4, 5, 6])
        r.beam(inner, 1, (s * 0.15, 0.559, 0.115), (s * 0.612, 0.63, 0.18), 0.07, 0.077, taper=0.87)
        r.beam(tip, 2, (s * 0.592, 0.631, 0.165), (s * 0.659, 0.731, 0.228), 0.064, taper=0.29)
        for i in range(4):
            x = 0.732 + i * 0.17
            r.beam(
                tip,
                2,
                (s * 0.623, 0.631, 0.13),
                (s * x, 0.616, -0.395 + i * 0.072),
                0.029,
                taper=0.55,
                fine=True,
            )
        r.beam("body", 1, (s * 0.142, 0.245, -0.22), (s * 0.216, 0.133, -0.411), 0.074, taper=0.58)
        r.split("head", "ear_" + side, (s * 0.136, 0.701, 0.178), [6, 7] if s < 0 else [8, 9])
        r.box("head", 1, (s * 0.202, 0.824, 0.246), (0.092, 0.167, 0.052), (0, 0, -s * 17), taper=0.58)
        r.box("head", 4, (s * 0.077, 0.41, 0.461), (0.045, 0.076, 0.047), taper=1.3, fine=True)


def marten(r):
    r.torso((0, 0.414, -0.11))
    r.grain = {0: "fur", 1: "fur", 2: "leaf", 3: "down"}
    r.steps(0.162, 0.106)
    r.box("body", 3, (0, 0.313, 0.052), (0.431, 0.211, 0.949), taper=1.15)
    r.box("body", 0, (0, 0.475, 0.395), (0.505, 0.298, 0.387), (-11, 0, 0), taper=0.87)
    r.box("head", 0, (0, 0.553, 0.708), (0.39, 0.115, 0.331), (9, 0, 0), taper=0.81)
    r.split("tail", "tailtip", (0.163, 0.362, -1.438), [1])
    for s, side in SIDES:
        r.split("head", "ear_" + side, (s * 0.175, 0.552, 0.635), [6 if s < 0 else 7])
        w = "wing_" + side
        tip = r.split(w, "wingtip_" + side, (s * 0.641, 0.302, 0.07), [4, 5])
        r.take(w, [0, 1])
        r.beam(w, 0, (s * 0.207, 0.367, 0.347), (s * 0.661, 0.327, 0.302), 0.094, 0.098, taper=0.76)
        r.beam(tip, 0, (s * 0.642, 0.32, 0.302), (s * 1.174, 0.275, 0.241), 0.071, 0.083, taper=0.54)
        r.beam(tip, 1, (s * 0.664, 0.29, -0.408), (s * 1.147, 0.248, -0.331), 0.061, taper=0.60)
        for i, z in enumerate((0.341, -0.472)):
            hip, knee, ankle = (
                (s * 0.214, 0.333, z),
                (s * 0.274, 0.17, z + (-0.116 if i == 0 else 0.132)),
                (s * 0.248, 0.049, z + 0.038),
            )
            upper, lower, foot = r.leg(f"leg_{side}_{i}", s, i, hip, knee, ankle)
            r.beam(upper, 0, hip, knee, 0.114, 0.16, taper=0.81)
            r.beam(lower, 1, knee, ankle, 0.085, taper=0.75)
            r.box(foot, 1, (s * 0.248, 0.044, z + 0.082), (0.098, 0.088, 0.161), taper=0.75)


def wader(r):
    heron = r.name == "stonebank_heron"
    pheasant = r.name == "pine_crested_pheasant"
    if heron:
        y, bright, dark, foot_mat, bill = 1.172, 0, 1, 3, 4
        r.steps(0.276, 0.196)
    elif pheasant:
        y, bright, dark, foot_mat, bill = 0.433, 3, 4, 1, 2
        r.steps(0.166, 0.119)
    else:
        y, bright, dark, foot_mat, bill = 0.719, 1, 2, 3, 4
        r.steps(0.218, 0.139)
    r.torso((0, y, -0.035))
    r.grain = {0: "down", dark: "feather", bright: "feather"}
    if pheasant:
        r.joint("tail", "body", (0, 0.426, -0.345))
        r.box("tail", 0, (0, 0.506, -0.436), (0.302, 0.147, 0.368), (9, 0, 0), taper=0.77)
        r.box("head", 3, (0, 1.061, 0.338), (0.09, 0.093, 0.316), (21, 0, 0), taper=0.76)
        r.box("body", 2, (0, 0.593, 0.381), (0.294, 0.07, 0.243), (18, 0, 0), taper=0.9)
        r.box("body", 1, (0, 0.431, 0.168), (0.457, 0.326, 0.495), (-11, 0, 0), taper=0.73)
    else:
        r.split("body", "tail", (0, y, -0.374), range(3, 8) if heron else range(2, 7))
    r.box("body", bright, (0, y - 0.077, 0.183), (0.381, 0.272, 0.421), (-11, 0, 0), taper=1.14)
    if heron:
        r.box("head", 1, (0, 2.208, 0.474), (0.267, 0.089, 0.307), (-7, 0, 0), taper=0.68)
        r.box("head", 3, (0, 2.017, 1.016), (0.136, 0.021, 0.62), fine=True)
        r.beam("head", 4, (0, 2.044, 1.247), (0, 2.045, 1.506), 0.118, 0.092, taper=0.16)
        r.box("body", 0, (0, 1.358, 0.29), (0.304, 0.342, 0.312), (13, 0, 0), taper=0.7)
    else:
        r.box("head", dark, (0, y + (0.354 if pheasant else 0.497), 0.751), (0.13, 0.041, 0.207), fine=True)
    for s, side in SIDES:
        if heron:
            r.beam("head", 1, (s * 0.119, 2.155, 0.501), (s * 0.066, 2.08, 0.044), 0.053, taper=0.34)
            r.beam("body", 0, (s * 0.097, 1.324, 0.442), (s * 0.123, 1.039, 0.524), 0.102, taper=0.35)
        elif pheasant:
            r.box("head", 1, (s * 0.131, 0.839, 0.595), (0.066, 0.085, 0.214), (12, 0, 0), taper=0.85)
            r.box("tail", 2, (s * 0.128, 0.384, -1.338), (0.104, 0.069, 0.109), (-14, -s * 7, 0), fine=True)
        else:
            r.beam("head", dark, (s * 0.048, 1.402, 0.527), (s * 0.075, 1.49, 0.253), 0.074, taper=0.32)
            r.box("body", 1, (s * 0.097, 0.913, 0.368), (0.07, 0.257, 0.204), (18, 0, s * 8), taper=0.56)
        wing = "wing_" + side
        r.joint(wing, "body", (s * 0.184, y + 0.092, 0.138))
        tip = r.split(wing, "wingtip_" + side, (s * 0.258, y, -0.152), [1, 2, 3])
        for i in range(4):
            r.box(
                tip,
                dark if i < 2 else bright,
                (s * (0.276 + i * 0.014), y - 0.083 + i * 0.053, -0.374 + i * 0.028),
                (0.097, 0.071, 0.58 - i * 0.035),
                (-10 + i * 4, s * 6, s * 13),
                fine=i == 2,
            )
        r.box(wing, bright, (s * 0.269, y + 0.047, 0.079), (0.152, 0.195, 0.363), (13, 0, s * 7), taper=0.73)
        name = "leg_" + side
        r.bones[name]["boxes"].clear()
        x = s * (0.127 if heron else 0.12)
        hip = (x, y - 0.068, 0)
        knee = (x, y * 0.498, -(0.154 if heron else 0.127))
        ankle = (x, 0.049, 0.089)
        upper, shin, foot = r.leg(name, s, 0, hip, knee, ankle)
        r.beam(upper, foot_mat, hip, knee, 0.077, taper=0.78)
        r.beam(upper, dark, hip, (x, y * 0.701, -0.074), 0.149, 0.169, taper=0.67)
        r.box(shin, foot_mat, knee, (0.085, 0.098, 0.103), fine=True)
        r.beam(shin, foot_mat, knee, ankle, 0.062, taper=0.73)
        for i in (-1, 0, 1):
            r.beam(foot, bill, ankle, (x + i * 0.083, 0.022, 0.311 - 0.043 * abs(i)), 0.043, taper=0.61)
        r.box(foot, foot_mat, (x, 0.027, 0.079), (0.075, 0.054, 0.123), taper=0.87)
