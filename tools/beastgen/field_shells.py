"""Articulated shore and desert predators, ember beetle and buttress mantis."""

from itertools import pairwise

from .field_rig import SIDES


def walking_fan(rig, roots, widths, palette):
    """Each ray is one independently planted leg, ordered from front to back."""
    upper_mat, joint_mat, tip_mat = palette
    for sign, side in SIDES:
        for row, (ax, ay, az, bx, by, bz, cx, cz) in enumerate(roots):
            w = widths[row]
            hip, knee, toe = (sign * ax, ay, az), (sign * bx, by, bz), (sign * cx, w * 0.32, cz)
            upper, lower, foot = rig.leg(f"leg_{side}_{row}", sign, row, hip, knee, toe)
            rig.beam(upper, upper_mat, hip, knee, w, w * 1.18, taper=0.78)
            rig.box(upper, joint_mat, knee, (w * 1.04, w, w * 1.14), fine=True)
            rig.beam(lower, joint_mat, knee, toe, w * 0.81, w * 0.89, taper=0.48)
            rig.box(
                foot,
                tip_mat,
                (toe[0] + sign * w * 0.13, w * 0.27, cz),
                (w * 0.85, w * 0.54, w * 0.67),
                (0, 0, 0),
                taper=0.61,
            )


def pincers(rig, crab):
    for sign, side in SIDES:
        shoulder = (sign * (0.76 if crab else 0.46), 0.84, 0.49)
        elbow = (sign * 1.28, 0.68, 1.07) if crab else (sign * 1.01, 0.58, 1.13)
        wrist = (sign * 1.43, 0.83, 1.45) if crab else (sign * 1.17, 0.65, 1.49)
        arm = rig.joint("claw_" + side, "body", shoulder)
        palm = rig.joint("palm_" + side, arm, elbow)
        rig.beam(arm, 0, shoulder, elbow, 0.31, 0.35, taper=0.87)
        rig.box(arm, 2, elbow, (0.29, 0.29, 0.32))
        rig.beam(palm, 1, elbow, wrist, 0.33, 0.38, taper=1.24)
        x, y, z = wrist
        if crab:
            # The lower jaw continues the palm. The narrower upper jaw closes on it.
            rig.box(palm, 4, (x, y, z + 0.23), (0.65, 0.58, 0.72), (-7, -sign * 11, 0), taper=0.80)
            rig.box(
                palm,
                1,
                (x + sign * 0.017, y + 0.284, z + 0.139),
                (0.472, 0.145, 0.469),
                (-7, -sign * 11, 0),
                taper=0.66,
            )
            rig.box(
                palm,
                4,
                (x + sign * 0.258, y + 0.024, z + 0.27),
                (0.145, 0.27, 0.432),
                (-24, -sign * 11, sign * 10),
                taper=0.69,
            )
            rig.beam(
                palm, 4, (x, y - 0.14, z + 0.43), (x - sign * 0.20, y - 0.12, z + 0.944), 0.302, 0.27, taper=0.60
            )
            rig.beam(
                palm,
                2,
                (x - sign * 0.202, y - 0.118, z + 0.963),
                (x - sign * 0.25, y, z + 1.14),
                0.145,
                taper=0.44,
            )
            jaw = rig.joint("pincer_" + side, palm, (x, y + 0.11, z + 0.4))
            rig.beam(
                jaw, 4, (x, y + 0.12, z + 0.38), (x - sign * 0.13, y + 0.31, z + 0.84), 0.27, 0.24, taper=0.70
            )
            rig.beam(
                jaw,
                2,
                (x - sign * 0.13, y + 0.31, z + 0.82),
                (x - sign * 0.23, y + 0.25, z + 1.07),
                0.17,
                taper=0.41,
            )
            for i in range(2):
                rig.box(
                    palm,
                    1,
                    (x - sign * (0.074 + 0.06 * i), y - 0.009, z + 0.624 + 0.163 * i),
                    (0.114, 0.121, 0.112),
                    (-17, -sign * 14, 0),
                    taper=0.58,
                    fine=True,
                )
        else:
            rig.box(palm, 0, (x, y, z + 0.18), (0.47, 0.37, 0.58), (0, -sign * 12, 0), taper=0.90)
            rig.box(palm, 1, (x, y + 0.16, z + 0.16), (0.38, 0.13, 0.5), (0, -sign * 12, 0), taper=0.69)
            rig.beam(
                palm, 2, (x + sign * 0.1, y, z + 0.3), (x - sign * 0.03, y, z + 0.89), 0.20, 0.18, taper=0.71
            )
            rig.beam(palm, 4, (x - sign * 0.02, y, z + 0.87), (x - sign * 0.21, y, z + 1.03), 0.14, taper=0.36)
            jaw = rig.joint("pincer_" + side, palm, (x - sign * 0.16, y, z + 0.25))
            rig.beam(
                jaw,
                4,
                (x - sign * 0.16, y, z + 0.25),
                (x - sign * 0.41, y + 0.04, z + 0.67),
                0.18,
                0.16,
                taper=0.77,
            )
            rig.beam(
                jaw, 2, (x - sign * 0.41, y + 0.04, z + 0.67), (x - sign * 0.37, y, z + 0.91), 0.13, taper=0.39
            )


def crab(r):
    r.bones.clear()
    r.joint("root", None, (0, 0, 0))
    r.joint("body", "root", (0, 0.86, 0))
    r.grain = {0: "shell", 1: "shell", 4: "shell"}
    r.steps(0.29, 0.20)
    r.box("body", 2, (0, 0.67, 0.01), (1.91, 0.39, 1.46), taper=1.12)
    r.box("body", 0, (0, 0.97, -0.03), (2.27, 0.55, 1.69), taper=0.92)
    r.box("body", 1, (0, 1.245, -0.07), (2.24, 0.25, 1.67), taper=0.80)
    r.box("body", 0, (0, 1.382, -0.12), (1.43, 0.12, 1.17), taper=0.84)
    r.box("body", 2, (0, 0.87, 0.83), (0.73, 0.34, 0.18), taper=1.08)
    for s, side in SIDES:
        r.box("body", 1, (s * 0.23, 0.92, 0.94), (0.31, 0.23, 0.17), (0, s * 9, s * 12), taper=0.71)
        r.box("body", 2, (s * 0.66, 1.175, 0.735), (0.57, 0.12, 0.25), (0, s * 10, s * 5))
        r.box("body", 1, (s * 0.69, 1.31, 0.61), (0.61, 0.15, 0.28), (0, s * 14, s * 9), taper=0.7)
        for i in range(3):
            r.beam(
                "body",
                1,
                (s * 1.02, 1.16, 0.39 - 0.43 * i),
                (s * (1.34 - i * 0.065), 1.29, 0.27 - 0.46 * i),
                0.22,
                0.31,
                taper=0.27,
                fine=i == 2,
            )
        eye = r.joint("eye_" + side, "body", (s * 0.46, 1.10, 0.74))
        r.beam(eye, 2, (s * 0.46, 1.10, 0.74), (s * 0.49, 1.48, 0.95), 0.14)
        r.box(eye, 2, (s * 0.49, 1.50, 0.97), (0.29, 0.24, 0.26), taper=0.91)
        r.box(eye, 3, (s * 0.49, 1.51, 1.095), (0.20, 0.13, 0.045))
        r.box(eye, 2, (s * 0.47, 1.51, 1.12), (0.077, 0.093, 0.02))
        r.box("body", 1, (s * 0.53, 1.431, -0.24), (0.22, 0.063, 0.47), (0, -s * 24, 0), fine=True)
    walking_fan(
        r,
        [
            (0.89, 0.75, 0.49, 1.62, 0.86, 0.73, 2.04, 0.95),
            (0.94, 0.76, 0.16, 1.76, 0.91, 0.24, 2.22, 0.30),
            (0.94, 0.74, -0.19, 1.71, 0.86, -0.29, 2.14, -0.47),
            (0.85, 0.72, -0.52, 1.48, 0.80, -0.85, 1.85, -1.26),
        ],
        (0.21, 0.22, 0.20, 0.18),
        (1, 0, 2),
    )
    pincers(r, True)


def scorpion(r):
    r.bones.clear()
    r.joint("root", None, (0, 0, 0))
    r.joint("body", "root", (0, 0.69, 0))
    r.grain = {0: "shell", 1: "shell", 2: "horn"}
    r.steps(0.25, 0.18)
    r.box("body", 2, (0, 0.58, -0.12), (1.12, 0.45, 2.04), taper=0.93)
    r.box("body", 0, (0, 0.84, 0.53), (1.37, 0.58, 1.02), taper=0.87)
    r.box("body", 1, (0, 1.14, 0.45), (1.16, 0.19, 0.79), taper=0.76)
    for j in range(5):
        width = 1.29 - j * 0.111
        z = -0.09 - 0.247 * j
        r.box("body", 0, (0, 0.805 - j * 0.014, z), (width, 0.53, 0.264), (5, 0, 0), taper=0.89)
        r.box("body", 1, (0, 1.054 - j * 0.014, z), (width * 0.9, 0.12, 0.214), (6, 0, 0), taper=0.82)
        r.box("body", 2, (0, 1.11 - j * 0.014, z), (0.18, 0.044, 0.17), (6, 0, 0), fine=True)
    for s, side in SIDES:
        r.box("body", 2, (s * 0.31, 1.042, 1.006), (0.42, 0.23, 0.16), (0, s * 9, s * 9))
        r.box("body", 3, (s * 0.31, 1.04, 1.091), (0.23, 0.092, 0.047), (0, s * 9, s * 9))
        r.box("body", 1, (s * 0.35, 1.171, 0.953), (0.5, 0.13, 0.31), (0, s * 9, s * 9), taper=0.61)
        jaw = r.joint("fang_" + side, "body", (s * 0.21, 0.79, 0.96))
        r.beam(jaw, 2, (s * 0.21, 0.79, 0.96), (s * 0.22, 0.65, 1.29), 0.18, taper=0.8)
        r.beam(jaw, 4, (s * 0.22, 0.65, 1.29), (s * 0.11, 0.52, 1.40), 0.12, taper=0.34)
    walking_fan(
        r,
        [
            (0.53, 0.64, 0.52, 1.12, 0.78, 0.79, 1.56, 1.01),
            (0.54, 0.61, 0.19, 1.22, 0.78, 0.29, 1.62, 0.36),
            (0.51, 0.60, -0.19, 1.18, 0.75, -0.31, 1.58, -0.52),
            (0.44, 0.59, -0.62, 1.00, 0.76, -0.87, 1.34, -1.30),
        ],
        (0.17, 0.18, 0.17, 0.16),
        (0, 1, 2),
    )
    pincers(r, False)
    arc = [
        (0, 0.71, -0.97),
        (0.02, 0.91, -1.59),
        (0.055, 1.48, -1.92),
        (0.09, 2.12, -1.84),
        (0.11, 2.63, -1.43),
        (0.11, 2.82, -0.87),
        (0.09, 2.66, -0.34),
    ]
    parent = "body"
    for i, (a, b) in enumerate(pairwise(arc)):
        bone = r.joint("stinger" if i == 0 else f"tail_{i}", parent, a)
        w = 0.456 - i * 0.039
        r.box(bone, 2, a, (w * 0.81, w * 0.81, w * 0.81))
        r.beam(bone, 0, a, b, w, w * 1.05, taper=0.7)
        ring = tuple(0.69 * x + 0.31 * y for x, y in zip(a, b))
        r.beam(bone, 1, a, ring, w * 1.06, w * 1.12, taper=0.95, fine=True)
        parent = bone
    barb = r.joint("barb", parent, arc[-1])
    r.box(barb, 0, (0.09, 2.57, -0.23), (0.37, 0.35, 0.39), (27, 0, 0), taper=0.9)
    r.beam(barb, 2, (0.09, 2.49, -0.13), (0.08, 2.24, 0.08), 0.21, taper=0.62)
    r.beam(barb, 4, (0.08, 2.24, 0.08), (0.055, 1.97, 0.12), 0.139, taper=0.18)


def shrimp(r):
    r.torso((0, 0.52, 0.16))
    r.grain = {0: "shell", 2: "shell", 3: "shell", 5: "horn"}
    r.steps(0.165, 0.106)
    r.take("body", [0, 1, 2, *range(6, 14), *range(17, 25)])
    r.box("body", 1, (0, 0.306, 0.185), (0.454, 0.162, 0.769), (-4, 0, 0), taper=1.26)
    r.box("body", 0, (0, 0.518, 0.216), (0.58, 0.374, 0.795), (6, 0, 0), taper=1.21)
    r.box("body", 2, (0, 0.724, 0.215), (0.783, 0.256, 0.78), (-8, 0, 0), taper=0.69)
    r.box("body", 0, (0, 0.846, 0.253), (0.253, 0.097, 0.521), (-9, 0, 0), taper=0.55)
    r.box("body", 2, (0, 0.703, 0.60), (0.57, 0.25, 0.24), taper=0.7)
    r.box("body", 4, (0, 0.505, 0.666), (0.39, 0.122, 0.11))
    r.beam("body", 2, (0, 0.79, 0.48), (0, 0.81, 0.96), 0.116, taper=0.25)
    for s, side in SIDES:
        eye = r.split("body", "eye_" + side, (s * 0.18, 0.79, 0.49), range(3, 6) if s < 0 else range(14, 17))
        r.box(eye, 2, (s * 0.253, 1.063, 0.645), (0.17, 0.044, 0.16), taper=0.85)
        antenna = r.joint("feel_" + side, "body", (s * 0.11, 0.65, 0.63))
        mid = (s * 0.36, 0.865, 1.11)
        r.beam(antenna, 5, (s * 0.11, 0.65, 0.63), mid, 0.047, taper=0.77)
        tip = r.joint("feel_tip_" + side, antenna, mid)
        r.beam(tip, 1, mid, (s * 0.62, 0.886, 1.52), 0.034, taper=0.43)
        r.beam(antenna, 1, (s * 0.135, 0.63, 0.64), (s * 0.206, 0.72, 1.12), 0.031, taper=0.54, fine=True)
        r.box("body", 4, (0.36 * s, 0.616, 0.35), (0.073, 0.28, 0.48), (0, 0, -s * 7), taper=0.7)
        r.box("body", 2, (0.378 * s, 0.692, 0.29), (0.079, 0.206, 0.42), (0, 0, -s * 7), taper=0.82)
        club = "clubl" if s < 0 else "clubr"
        # The cutting edge curls down from the enlarged striking knuckle.
        r.take(club, [2, 3])
        mallet = r.joint("hammer_" + side, club, (s * 0.56, 0.418, 0.57))
        r.box(mallet, 3, (s * 0.624, 0.567, 0.752), (0.281, 0.369, 0.407), (-21, s * 4, 0), taper=1.16)
        r.box(mallet, 2, (s * 0.62, 0.711, 0.70), (0.31, 0.207, 0.363), (-24, s * 4, 0), taper=0.59)
        r.box(mallet, 3, (s * 0.638, 0.652, 0.926), (0.398, 0.266, 0.295), (17, 0, 0), taper=0.68)
        r.box(mallet, 5, (s * 0.638, 0.471, 0.988), (0.228, 0.228, 0.172), (-14, 0, 0), taper=1.323)
        r.beam(mallet, 1, (s * 0.638, 0.4, 0.982), (s * 0.62, 0.315, 0.887), 0.141, 0.165, taper=0.41)
        r.box(
            mallet, 5, (s * 0.787, 0.648, 0.794), (0.067, 0.089, 0.186), (-22, s * 4, 0), taper=0.77, fine=True
        )
    walking_fan(
        r,
        [
            (0.28, 0.418, 0.335, 0.54, 0.415, 0.44, 0.69, 0.54),
            (0.29, 0.415, 0.109, 0.57, 0.391, 0.166, 0.75, 0.205),
            (0.28, 0.41, -0.104, 0.56, 0.365, -0.122, 0.724, -0.17),
            (0.25, 0.381, -0.275, 0.478, 0.338, -0.351, 0.608, -0.478),
        ],
        (0.102, 0.105, 0.097, 0.09),
        (2, 0, 1),
    )
    r.take("tail", [1, 3, 5, 7])
    joint = "tail"
    for i, z in enumerate([-0.33, -0.57, -0.81, -1.05]):
        if i:
            joint = r.joint(f"abdomen_{i}", joint, (0, 0.479 - 0.06 * i, z + 0.12))
            r.take("tail", [2 * i], joint)
        r.box(joint, 2, (0, 0.628 - i * 0.084, z), (0.61 - i * 0.10, 0.097, 0.238), (-9, 0, 0), taper=0.88)
        r.box(
            joint, 5, (0, 0.634 - i * 0.084, z - 0.108), (0.529 - i * 0.093, 0.045, 0.058), (-9, 0, 0), fine=True
        )
    r.joint("fan", joint, (0, 0.237, -1.142))
    r.take("tail", [8, 9, 10], "fan")
    for s, _ in SIDES:
        r.box("fan", 1, (s * 0.335, 0.262, -1.428), (0.095, 0.06, 0.269), (6, -s * 29, 0), fine=True)


def beetle(r):
    r.torso((0, 0.37, 0))
    r.grain = {0: "shell", 1: "shell"}
    r.steps(0.146, 0.095)
    for s, side in SIDES:
        del r.bones["leg_" + side]
        r.take("body", range(1, 7) if s < 0 else range(7, 13))
        shell = r.joint("cover_" + side, "body", (s * 0.047, 0.554, 0.286))
        r.box(shell, 1, (s * 0.224, 0.52, -0.115), (0.409, 0.274, 0.906), (0, 0, -s * 9), taper=0.82)
        r.box(shell, 0, (s * 0.199, 0.653, -0.115), (0.306, 0.082, 0.726), (0, 0, -s * 10), taper=0.75)
        r.box("body", 3, (s * 0.016, 0.636, -0.14), (0.031, 0.059, 0.701))
        for i in range(3):
            r.box(
                shell, 3, (s * 0.357, 0.613, 0.073 - i * 0.181), (0.076, 0.035, 0.08), (0, 0, -s * 12), fine=True
            )
        r.split("head", "feel_" + side, (s * 0.19, 0.418, 0.754), [3 if s < 0 else 5])
        r.beam("head", 2, (s * 0.111, 0.314, 0.859), (s * 0.139, 0.348, 1.042), 0.077, taper=0.41)
    r.box("head", 0, (0, 0.493, 0.491), (0.519, 0.102, 0.318), (6, 0, 0), taper=0.81)
    walking_fan(
        r,
        [
            (0.31, 0.31, 0.29, 0.569, 0.36, 0.407, 0.727, 0.54),
            (0.33, 0.29, 0.04, 0.596, 0.341, 0.026, 0.791, 0.025),
            (0.32, 0.3, -0.25, 0.553, 0.346, -0.364, 0.696, -0.557),
        ],
        (0.09, 0.095, 0.096),
        (2, 1, 0),
    )


def mantis(r):
    r.torso((0, 1.16, 0))
    r.grain = {0: "leaf", 1: "leaf", 3: "horn"}
    r.steps(0.267, 0.187)
    r.take("body", [*range(7, 13), *range(17, 23)])
    r.split("body", "abdomen", (0, 0.99, -0.06), [2, 3, 4, 5, 6, 13, 14, 15, 16])
    r.beam("abdomen", 0, (0, 0.92, -0.64), (0, 0.726, -1.11), 0.328, 0.212, taper=0.49)
    walking_fan(
        r,
        [
            (0.18, 1.05, -0.043, 0.58, 0.743, 0.311, 0.69, 0.184),
            (0.21, 0.979, -0.536, 0.604, 0.772, -0.827, 0.748, -0.622),
        ],
        (0.134, 0.139),
        (2, 0, 4),
    )
    for s, side in SIDES:
        blade = "blade_neg_1" if s < 0 else "blade1"
        edge = r.split(blade, "sickle_" + side, (s * 0.531, 1.309, 0.578), range(2, 7))
        r.beam(edge, 5, (s * 0.55, 1.935, 0.887), (s * 0.542, 1.962, 1.067), 0.093, 0.106, taper=0.20)
        r.beam(blade, 1, (s * 0.236, 1.58, 0.169), (s * 0.455, 1.369, 0.526), 0.133, 0.11, taper=0.68, fine=True)
        r.split("head", "feel_" + side, (s * 0.153, 1.957, 0.30), [3, 4] if s < 0 else [6, 7])
        r.box("head", 2, (s * 0.245, 1.879, 0.523), (0.055, 0.097, 0.036), (0, s * 19, 0))
        r.box("head", 1, (s * 0.181, 1.969, 0.372), (0.223, 0.083, 0.139), (0, 0, s * 14), taper=0.81)
        r.beam("head", 5, (s * 0.104, 1.756, 0.539), (s * 0.052, 1.688, 0.611), 0.064, taper=0.4, fine=True)
