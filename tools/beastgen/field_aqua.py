"""Fins, siphons, a shell carried by a flexible foot and the tide dragon."""

from itertools import pairwise

from .field_rig import SIDES


def snail(r):
    r.torso((0, 0.207, -0.06))
    r.grain = {0: "scale", 1: "shell", 2: "shell", 3: "shell"}
    r.take("body", [0, 2, 3, 4, 5, 7, 8, 9, 10])
    r.take("body", [6], "head")
    r.joint("shell", "body", (0, 0.315, -0.128))
    r.box("shell", 1, (0, 0.466, -0.109), (0.736, 0.365, 0.802), taper=1.08)
    r.box("shell", 2, (0, 0.72, -0.142), (0.779, 0.332, 0.771), taper=0.74)
    r.box("shell", 3, (0, 0.928, -0.147), (0.559, 0.172, 0.593), taper=0.82)
    r.box("shell", 1, (0, 1.005, -0.148), (0.364, 0.039, 0.406))
    for i in range(4):
        z = -0.425 + i * 0.298
        foot = r.joint("sole_" + str(i), "body", (0, 0.13, z))
        w = (0.412, 0.635, 0.669, 0.526)[i]
        r.box(foot, 0, (0, 0.109, z), (w, 0.218, 0.409), taper=1.13)
        r.box(foot, 2, (0, 0.077, z), (w * 1.065, 0.038, 0.348), fine=True)
    for s, side in SIDES:
        stalk = r.split("head", "eye_" + side, (s * 0.141, 0.329, 0.581), [0, 1] if s < 0 else [2, 3])
        r.box(stalk, 1, (s * 0.256, 0.631, 0.82), (0.034, 0.041, 0.018))
        r.beam("head", 0, (s * 0.121, 0.241, 0.684), (s * 0.187, 0.272, 0.918), 0.044, taper=0.63)
        # The broken rectangular spiral sits flush against the shell wall.
        spiral = [
            (0.315, 0.255),
            (0.57, 0.271),
            (0.87, 0.14),
            (0.86, -0.369),
            (0.47, -0.473),
            (0.397, 0.052),
            (0.69, 0.104),
            (0.695, -0.23),
            (0.555, -0.245),
        ]
        for i, ((ay, az), (by, bz)) in enumerate(pairwise(spiral)):
            r.beam("shell", 3, (s * 0.365, ay, az), (s * 0.365, by, bz), 0.072, 0.079, fine=i >= 5)


def seahorse(r):
    r.torso((0, 0.789, -0.036))
    r.grain = {0: "scale", 1: "scale", 2: "feather"}
    r.split("tail", "curl", (0, 0.35, -0.171), [1])
    r.joint("tailtip", "curl", (0, 0.174, -0.272))
    r.take("tail", [2, 3, 4], "tailtip")
    r.split("body", "dorsal", (0, 1.159, -0.084), range(6, 12))
    r.box("body", 1, (0, 0.745, 0.126), (0.229, 0.463, 0.14), taper=0.85)
    r.box("body", 0, (0, 1.053, -0.043), (0.231, 0.37, 0.254), (-13, 0, 0), taper=0.85)
    r.box("head", 2, (0, 1.457, 0.08), (0.163, 0.116, 0.266), (21, 0, 0), taper=0.55)
    for s, side in SIDES:
        r.beam("head", 2, (s * 0.074, 1.431, 0.129), (s * 0.142, 1.563, 0.034), 0.066, 0.098, taper=0.32)
        wing = "wing_" + side
        for i in range(3):
            r.beam(
                wing,
                1,
                (s * 0.145, 0.883, -0.049),
                (s * 0.389, 0.83 + i * 0.068, -0.124),
                0.029,
                0.036,
                taper=0.68,
                fine=True,
            )
        r.box("head", 1, (s * 0.115, 1.298, 0.262), (0.086, 0.073, 0.126), fine=True)
        for j in range(3):
            r.box("body", 3, (s * 0.136, 0.624 + j * 0.112, -0.03), (0.052, 0.064, 0.234), (-8, 0, 0), fine=True)


def eel(r):
    r.torso((0, 0.331, 0.182))
    r.grain = {0: "scale", 1: "scale", 2: "horn", 3: "horn"}
    r.split("tailtip", "fluke", (-0.221, 0.237, -1.354), [1, 2])
    r.box("body", 0, (0, 0.504, 0.122), (0.32, 0.124, 0.957), taper=0.64)
    r.box("head", 0, (0, 0.331, 1.013), (0.47, 0.206, 0.274), taper=1.09)
    r.box("fluke", 2, (-0.367, 0.186, -2.043), (0.09, 0.228, 0.346), (0, 11, 0), taper=0.68)
    for s, side in SIDES:
        fin = r.split("body", "fin_" + side, (s * 0.19, 0.257, 0.107), [2 if s < 0 else 3])
        r.box(fin, 0, (s * 0.329, 0.248, -0.026), (0.311, 0.046, 0.217), (0, s * 19, -s * 26), taper=0.9)
        r.box("head", 2, (s * 0.231, 0.521, 0.904), (0.117, 0.132, 0.326), (-7, 0, -s * 19), taper=0.66)
        r.beam("head", 1, (s * 0.161, 0.288, 1.082), (s * 0.341, 0.139, 1.426), 0.043, taper=0.32)
        for i in range(3):
            r.box("body", 1, (s * 0.238, 0.369, 0.448 - 0.266 * i), (0.038, 0.058, 0.203), (-5, 0, 0), fine=True)
        r.box("tail", 1, (s * 0.201 - 0.03, 0.32, -0.539), (0.044, 0.061, 0.437), (3, 0, 0), fine=True)


def reef_fish(r):
    r.torso((0, 0.49, 0.023))
    r.grain = {0: "scale", 1: "scale", 4: "feather", 6: "feather", 7: "horn"}
    r.split("tail", "fluke", (0, 0.345, -0.858), [1, 2])
    r.split("body", "jaw", (0, 0.254, 0.523), [3])
    r.bones["jaw"]["parent"] = "head"
    r.box("body", 0, (0, 0.458, -0.522), (0.731, 0.58, 0.506), taper=0.8)
    r.box("body", 1, (0, 0.687, -0.432), (0.697, 0.21, 0.509), taper=0.73)
    r.box("fluke", 6, (0, 0.099, -1.134), (0.14, 0.219, 0.249), (-22, 0, 0), taper=0.82)
    r.box("head", 0, (0, 0.675, 0.566), (0.699, 0.205, 0.473), (15, 0, 0), taper=0.79)
    for s, side in SIDES:
        r.box("head", 1, (s * 0.348, 0.697, 0.854), (0.237, 0.129, 0.324), (17, 0, s * 13), taper=0.83)
        r.box("head", 5, (s * 0.249, 0.4, 0.968), (0.301, 0.079, 0.089), (0, s * 8, s * 7), fine=True)
        r.box("body", 1, (s * 0.468, 0.519, 0.291), (0.163, 0.435, 0.44), (-12, 0, s * 11), taper=0.79)
        for i in range(3):
            r.beam(
                "body",
                6,
                (s * 0.366, 0.656, 0.112 - i * 0.184),
                (s * (0.523 - 0.051 * i), 0.927 - i * 0.056, -0.068 - i * 0.211),
                0.093,
                0.116,
                taper=0.23,
                fine=True,
            )
        r.beam("body", 4, (s * 0.238, 0.179, 0.195), (s * 0.343, 0.071, -0.23), 0.123, 0.092, taper=0.51)


def dragon(r):
    r.distance = 56
    r.steps(0.792, 0.521)
    r.grain = {0: "scale", 1: "scale", 2: "shell", 3: "horn", 4: "scale", 5: "scale", 10: "horn"}
    r.torso((0, 2.93, 3.471))
    # Independent overlapping vertebrae are also used by the server's breach
    # presentation. Their absolute offsets must not accumulate along the spine.
    r.split("body", "fluke", (-1.941, 1.336, -14.29), [*range(3, 9), 10, 11])
    r.bones["fluke"]["parent"] = "spine_7"
    r.take("body", [9, 12], "spine_1")
    for i in range(6):
        bone = f"spine_{i}"
        x, y, z = r.bones[bone]["origin"]
        for s, _ in SIDES:
            r.beam(
                bone,
                4,
                (x + s * (1.13 - i * 0.08), y + 0.59, z + 0.42),
                (x + s * (1.47 - i * 0.081), y + 0.955, z - 0.74),
                0.267,
                0.389,
                taper=0.41,
                fine=True,
            )
    for s, side in SIDES:
        base = 15 if s < 0 else 31
        r.split(
            "head",
            "whisker_" + side,
            (-1.36, 3.47, 9.31) if s < 0 else (0.58, 3.47, 9.57),
            range(base, base + 3),
        )
        r.beam(
            "head",
            10,
            (-0.121 + s * 1.358, 5.175, 6.148),
            (-0.09 + s * 1.763, 5.77, 5.85),
            0.228,
            0.261,
            taper=0.26,
        )
        r.beam(
            "head",
            3,
            (-0.24 + s * 1.227, 4.586, 7.49),
            (-0.22 + s * 1.732, 4.848, 6.765),
            0.239,
            0.392,
            taper=0.34,
        )
        for i in range(3):
            r.beam(
                "gill_" + side,
                4,
                (s * 1.676, 3.151 + i * 0.323, 5.881),
                (s * 2.443, 2.738 + i * 0.438, 4.292),
                0.221,
                0.305,
                taper=0.29,
                fine=i == 1,
            )
        for row, z in enumerate((4.34, -3.43)):
            name = "leg_" + side + ("_front" if row == 0 else "_back")
            hip, knee, ankle = (
                (s * 1.27, 2.81, z),
                (s * 2.142, 1.78, z - 0.773 if row == 0 else z + 0.83),
                (s * 2.276, 0.371, z + 0.179),
            )
            upper, lower, foot = r.leg(name, s, row, hip, knee, ankle)
            r.take(name, [1])
            r.take(name, range(2, 6), foot)
            r.beam(upper, 0, hip, knee, 1.04, 1.31, taper=0.86)
            r.beam(lower, 5, knee, ankle, 0.739, 0.866, taper=0.84)
            r.box(lower, 3, (knee[0], knee[1] - 0.171, knee[2]), (0.878, 0.29, 0.952), taper=0.93, fine=True)
            r.box(foot, 1, (ankle[0], 0.146, z + 0.595), (0.923, 0.292, 1.10), taper=1.08)
