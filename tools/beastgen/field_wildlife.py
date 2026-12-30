"""Mammals, low-slung reptiles and amphibians of the provincial biomes."""

from .field_rig import SIDES


def leg_id(prefix, side, row):
    if prefix == "leg_":
        return prefix + ("left" if side < 0 else "right") + ("_front" if row == 0 else "_back")
    return prefix + ("_neg_1" if side < 0 else "1") + ("1" if row == 0 else "_neg_1")


def paws(r, prefix, hips, width, pad, palette, *, hoof=False):
    """Shoulder and hock bend in opposite directions; keep the named attack joints."""
    coat, cuff, sole, nail = palette
    for s, _ in SIDES:
        for i, (x, y, z) in enumerate(hips):
            name = leg_id(prefix, s, i)
            if name in r.bones:
                r.bones[name]["boxes"].clear()
            hip = (s * x, y, z)
            knee = (s * (x + width * 0.24), y * 0.53 + pad * 0.33, z + (1 if i else -1) * y * 0.247)
            ankle = (s * (x + width * 0.17), pad * 0.68, z + 0.025)
            upper, lower, foot = r.leg(name, s, i, hip, knee, ankle)
            r.beam(upper, coat, hip, knee, width, width * 1.27, taper=0.74)
            r.box(upper, coat, (hip[0], y - 0.019, z), (width * 1.11, width * 1.38, width * 1.51), taper=0.83)
            r.beam(lower, cuff, knee, ankle, width * 0.64, width * 0.77, taper=0.81)
            r.box(lower, cuff, knee, (width * 0.735, width * 0.69, width * 0.86), taper=1.12, fine=True)
            r.box(
                foot, sole, (ankle[0], pad / 2, z + width * 0.28), (width * 0.96, pad, width * 1.29), taper=0.79
            )
            if hoof:
                r.box(
                    foot,
                    nail,
                    (ankle[0], pad * 0.375, z + width * 0.921),
                    (width * 0.115, pad * 0.72, width * 0.075),
                    fine=True,
                )
            else:
                for j in (-1, 0, 1):
                    r.box(
                        foot,
                        nail,
                        (ankle[0] + j * width * 0.273, pad * 0.33, z + width * (0.96 - abs(j) * 0.083)),
                        (width * 0.195, pad * 0.48, width * 0.324),
                        taper=0.75,
                        fine=j != 0,
                    )


def badger(r):
    r.torso((0, 0.50, 0))
    r.grain = {0: "fur", 1: "fur", 2: "down"}
    r.steps(0.174, 0.103)
    paws(r, "leg_", [(0.296, 0.443, 0.448), (0.296, 0.456, -0.496)], 0.24, 0.107, (0, 3, 3, 1))
    r.take("body", [4], "head")
    r.joint("tail", "body", (0, 0.472, -0.63))
    r.box("body", 1, (0, 0.774, -0.251), (0.621, 0.108, 0.771), (-5, 0, 0), taper=0.78)
    r.box("head", 2, (0, 0.691, 0.957), (0.151, 0.166, 0.15), (-11, 0, 0), taper=1.17)
    r.box("head", 5, (0, 0.493, 1.158), (0.216, 0.086, 0.073), taper=1.22)
    for s, side in SIDES:
        ear = r.split("head", "ear_" + side, (s * 0.249, 0.709, 0.597), [7 if s < 0 else 9])
        r.box(ear, 2, (s * 0.284, 0.813, 0.656), (0.081, 0.089, 0.052), fine=True)
        r.box("head", 2, (s * 0.266, 0.459, 0.854), (0.168, 0.14, 0.317), (9, 0, s * 8), taper=1.22)
        r.beam("body", 3, (s * 0.294, 0.665, 0.524), (s * 0.342, 0.432, 0.25), 0.118, 0.169, taper=0.61)


def deer(r):
    goat = r.name == "moss_horn_antelope"
    r.torso((0, 0.803, 0))
    r.steps(0.247, 0.163)
    r.grain = {0: "fur", 1: "fur", 2: "down", 3: "horn" if goat else "leaf"}
    if not goat:
        r.grain[4] = "leaf"
    x = 0.229 if goat else 0.199
    paws(r, "leg_", [(x, 0.751, 0.417), (x, 0.763, -0.462)], 0.167, 0.105, (0, 1, 1, 2), hoof=True)
    r.split("body", "tail", (0, 0.837, -0.578), [3])
    # The antelope's horn tips were bound to the trunk in the exported model.
    if goat:
        r.take("body", [4, 5, 10, 11], "head")
        r.box("body", 2, (0, 0.919, 0.478), (0.488, 0.476, 0.38), (12, 0, 0), taper=0.88)
        r.beam("head", 2, (0, 1.088, 0.839), (0, 0.83, 0.749), 0.143, 0.128, taper=0.42)
    else:
        r.box("body", 3, (0, 0.886, 0.56), (0.503, 0.217, 0.274), (20, 0, 0), taper=1.11)
        r.beam("body", 4, (0, 0.865, 0.679), (0, 0.621, 0.645), 0.21, 0.123, taper=0.36)
    for s, side in SIDES:
        ear = r.split("head", "ear_" + side, (s * 0.159, 1.288, 0.555), [9 if s < 0 else (11 if goat else 12)])
        r.beam(ear, 2, (s * 0.197, 1.326, 0.616), (s * 0.269, 1.47, 0.571), 0.057, 0.048, taper=0.63, fine=True)
        if goat:
            for i in range(3):
                r.box(
                    "head",
                    1,
                    (s * 0.192, 1.618 + i * 0.122, 0.415 - i * 0.054),
                    (0.114, 0.056, 0.118),
                    (26, 0, 0),
                    fine=True,
                )
            r.beam("body", 0, (s * 0.189, 0.979, 0.462), (s * 0.237, 0.598, 0.612), 0.173, 0.149, taper=0.53)
        else:
            r.beam("head", 7, (s * 0.162, 1.484, 0.501), (s * 0.181, 1.622, 0.643), 0.058, taper=0.55)
            r.beam("body", 4, (s * 0.261, 0.896, 0.566), (s * 0.329, 0.671, 0.491), 0.101, 0.147, taper=0.54)
        r.box(
            "head",
            2,
            (s * 0.141, 1.248 + 0.043 * goat, 0.812 + 0.032 * goat),
            (0.074, 0.059, 0.117),
            (24, 0, 0),
            fine=True,
        )


def otter(r):
    r.torso((0, 0.364, 0.045))
    r.steps(0.159, 0.101)
    r.grain = {0: "fur", 1: "fur", 2: "down"}
    paws(r, "leg_", [(0.208, 0.344, 0.489), (0.201, 0.354, -0.532)], 0.154, 0.083, (0, 1, 1, 4))
    r.take("body", [4, 5], "head")
    r.box("body", 0, (0, 0.376, -0.539), (0.437, 0.331, 0.611), (-7, 0, 0), taper=0.79)
    r.box("body", 2, (0, 0.327, 0.679), (0.387, 0.22, 0.454), (-8, 0, 0), taper=1.15)
    r.bones["tail"]["boxes"].clear()
    r.beam("tail", 1, (0, 0.343, -0.639), (0.066, 0.226, -1.152), 0.315, 0.215, taper=0.72)
    r.joint("tailtip", "tail", (0.066, 0.226, -1.152))
    r.beam("tailtip", 1, (0.066, 0.226, -1.152), (0.209, 0.212, -1.701), 0.218, 0.135, taper=0.41)
    for s, side in SIDES:
        r.split("head", "ear_" + side, (s * 0.168, 0.564, 0.759), [7 if s < 0 else 10])
        r.box("head", 2, (s * 0.125, 0.428, 0.98), (0.146, 0.164, 0.189), (0, s * 9, 0), taper=0.77)
        r.box("head", 4, (s * 0.089, 0.457, 1.086), (0.052, 0.052, 0.086), fine=True)


def boar(r):
    r.torso((0, 1, -0.027))
    r.steps(0.228, 0.171)
    r.grain = {0: "fur", 1: "shell", 2: "fur", 3: "shell", 6: "horn"}
    paws(r, "hoof", [(0.367, 0.762, 0.524), (0.361, 0.74, -0.564)], 0.328, 0.196, (0, 0, 2, 4), hoof=True)
    r.split("body", "tail", (0, 1.181, -0.814), [13])
    r.box("body", 0, (0, 1.064, -0.755), (0.918, 0.743, 0.554), (-6, 0, 0), taper=0.85)
    r.box("head", 0, (0, 0.845, 1.326), (0.632, 0.237, 0.617), (-7, 0, 0), taper=1.18)
    for s, side in SIDES:
        r.split("head", "ear_" + side, (s * 0.34, 1.431, 0.984), [4 if s < 0 else 11])
        r.box("head", 3, (s * 0.399, 1.336, 1.16), (0.161, 0.093, 0.337), (14, 0, s * 14), taper=0.81)
        r.box("body", 4, (s * 0.571, 1.209, 0.466), (0.207, 0.49, 0.466), (11, 0, s * 12), taper=0.73)
        for i in range(3):
            r.beam(
                "body",
                2,
                (s * 0.156, 1.582 - i * 0.091, 0.626 - i * 0.348),
                (s * 0.181, 1.799 - i * 0.117, 0.468 - i * 0.348),
                0.124,
                0.15,
                taper=0.28,
                fine=True,
            )


def wolf(r):
    r.torso((0, 0.991, -0.028))
    r.steps(0.284, 0.193)
    r.grain = {0: "fur", 1: "fur", 2: "fur", 3: "down", 4: "horn"}
    paws(r, "paw", [(0.247, 0.813, 0.473), (0.257, 0.791, -0.571)], 0.255, 0.151, (0, 2, 5, 3))
    r.split("tail", "tailtip", (0.085, 0.923, -1.216), [1, 2])
    r.split("head", "jaw", (0, 1.141, 0.932), [2])
    r.box("body", 1, (0, 1.21, 0.582), (0.735, 0.628, 0.535), (18, 0, 0), taper=0.83)
    r.box("body", 3, (0, 0.925, 0.77), (0.472, 0.489, 0.221), (13, 0, 0), taper=1.37)
    for s, _ in SIDES:
        r.beam("head", 1, (s * 0.238, 1.373, 0.756), (s * 0.363, 1.092, 0.711), 0.189, 0.22, taper=0.44)
        r.beam("body", 0, (s * 0.263, 1.216, 0.557), (s * 0.424, 0.795, 0.447), 0.214, 0.318, taper=0.43)
        r.beam("body", 4, (s * 0.279, 1.363, 0.459), (s * 0.348, 1.48, 0.107), 0.112, 0.138, taper=0.39)
        r.box("head", 3, (s * 0.186, 1.122, 1.164), (0.047, 0.116, 0.071), taper=1.55, fine=True)


def fox(r):
    r.torso((0, 0.718, -0.04))
    r.steps(0.218, 0.149)
    r.grain = {0: "fur", 1: "fur", 2: "down", 4: "fur"}
    paws(r, "foot", [(0.216, 0.591, 0.394), (0.208, 0.57, -0.46)], 0.188, 0.11, (0, 3, 3, 4))
    r.box("body", 2, (0, 0.684, 0.627), (0.477, 0.521, 0.282), (-13, 0, 0), taper=1.19)
    for s, side in SIDES:
        tail = "tail_neg_1" if s < 0 else "tail1"
        r.split(tail, "brush_" + side, (s * 0.392, 0.758, -1.052), [1])
        r.joint("tip_" + side, "brush_" + side, (s * 0.606, 0.886, -1.483))
        r.take(tail, [2, 3, 4], "tip_" + side)
        r.beam(
            "brush_" + side, 1, (s * 0.375, 0.823, -1.056), (s * 0.617, 1.03, -1.418), 0.259, 0.313, taper=0.73
        )
        ear = r.split("head", "ear_" + side, (s * 0.224, 1.213, 0.671), [4, 5] if s < 0 else [8, 9])
        r.box(ear, 2, (s * 0.217, 1.331, 0.76), (0.083, 0.161, 0.045), (0, 0, -s * 9), taper=0.57, fine=True)
        r.beam("head", 2, (s * 0.221, 0.924, 0.859), (s * 0.386, 0.854, 0.727), 0.134, 0.13, taper=0.27)
        r.box("head", 3, (s * 0.25, 1.102, 0.86), (0.065, 0.044, 0.175), (14, 0, s * 7), fine=True)


def echo(r):
    r.torso((0, 0.691, -0.055))
    r.steps(0.194, 0.139)
    r.grain = {0: "stone", 1: "stone", 2: "stone", 4: "horn"}
    r.take("body", [*range(3, 9), *range(10, 16)])
    paws(r, "leg_", [(0.404, 0.572, 0.451), (0.402, 0.547, -0.473)], 0.314, 0.204, (2, 0, 0, 3))
    r.split("tail", "tailtip", (0.046, 0.537, -1.036), [1, 2, 3])
    r.box("body", 2, (0, 0.69, -0.528), (0.916, 0.57, 0.552), (-7, 0, 0), taper=0.79)
    for s, _ in SIDES:
        r.box("body", 1, (s * 0.514, 0.656, -0.249), (0.181, 0.283, 0.437), (-7, 0, s * 16), taper=0.74)
        r.beam("body", 6, (s * 0.484, 0.769, 0.351), (s * 0.612, 1.055, 0.121), 0.163, 0.201, taper=0.24)
        r.box("head", 3, (s * 0.207, 0.696, 1.059), (0.073, 0.127, 0.087), taper=1.32, fine=True)


def splayed(r, x, y, front, back, reach, width, palette):
    skin, hide, pad, nails = palette
    for s, side in SIDES:
        for i, z in enumerate((front, back)):
            name = leg_id("leg" if r.name == "salt_crust_lizard" else "leg_", s, i)
            if name in r.bones:
                r.bones[name]["boxes"].clear()
            hip = (s * x, y, z)
            knee = (s * (x + reach * 0.65), y * 0.76, z + (-1 if i == 0 else 1) * reach * 0.44)
            ankle = (s * (x + reach), width * 0.329, z + 0.04)
            upper, shin, foot = r.leg(name, s, i, hip, knee, ankle)
            r.beam(upper, skin, hip, knee, width, width * 1.17, taper=0.83)
            r.beam(shin, hide, knee, ankle, width * 0.792, width * 0.873, taper=0.78)
            r.box(
                foot,
                pad,
                (ankle[0], width * 0.298, z + width * 0.457),
                (width * 1.14, width * 0.596, width * 1.223),
                taper=0.81,
            )
            for j in (-1, 0, 1):
                toe_x = ankle[0] + width * j * 0.366
                r.beam(
                    foot,
                    nails,
                    (toe_x, 0.214 * width, z + width * 0.798),
                    (toe_x + j * width * 0.108, 0.17 * width, z + width * (1.436 - 0.118 * abs(j))),
                    width * 0.205,
                    width * 0.246,
                    taper=0.7,
                    fine=j != 0,
                )


def gecko(r):
    r.torso((0, 0.293, 0))
    r.grain = {0: "scale", 1: "scale", 3: "scale"}
    r.steps(0.156, 0.108)
    # The catalogue grouped the end of the tail with the left hind leg.
    r.take("body", range(9, 13))
    r.take("body", [1], "head")
    splayed(r, 0.219, 0.272, 0.361, -0.382, 0.451, 0.136, (3, 0, 1, 1))
    r.bones["tail"]["boxes"].clear()
    r.beam("tail", 3, (0, 0.281, -0.46), (-0.196, 0.218, -1.118), 0.271, 0.238, taper=0.71)
    r.joint("tailtip", "tail", (-0.196, 0.218, -1.118))
    r.beam("tailtip", 0, (-0.196, 0.218, -1.118), (-0.492, 0.157, -1.619), 0.19, 0.166, taper=0.24)
    r.box("body", 1, (0, 0.193, 0.029), (0.486, 0.157, 0.974), taper=1.17)
    for s, _ in SIDES:
        r.box("head", 0, (s * 0.176, 0.438, 0.846), (0.178, 0.107, 0.258), (12, 0, s * 9), taper=0.69)
        r.box("head", 3, (s * 0.106, 0.308, 1.135), (0.054, 0.036, 0.069), fine=True)
        for i in range(3):
            r.box(
                "body",
                1,
                (s * 0.272, 0.301, 0.191 - 0.298 * i),
                (0.046, 0.093, 0.158),
                (17, 0, s * 5),
                fine=True,
            )


def salamander(r):
    r.torso((0, 0.451, -0.056))
    r.grain = {0: "scale", 2: "stone", 3: "stone", 4: "scale", 6: "leaf"}
    r.steps(0.185, 0.126)
    r.take("body", range(6, 30))
    splayed(r, 0.38, 0.396, 0.412, -0.507, 0.341, 0.187, (4, 0, 0, 1))
    r.split("head", "jaw", (0, 0.291, 0.695), [2, 3])
    for s, _ in SIDES:
        r.box("head", 2, (s * 0.421, 0.624, 0.89), (0.224, 0.096, 0.317), (0, 0, -s * 9), taper=0.73)
        for i in range(3):
            r.box(
                "body",
                3,
                (s * 0.421, 0.531, 0.318 - i * 0.31),
                (0.161, 0.228, 0.26),
                (13, 0, -s * 17),
                taper=0.73,
                fine=i == 2,
            )
        gill = "gillsl" if s < 0 else "gillsr"
        for j in range(3):
            r.beam(
                gill,
                7,
                (s * 0.682, 0.639 - 0.074 * j, 0.36 - j * 0.052),
                (s * 0.742, 0.835 - 0.065 * j, 0.324 - j * 0.069),
                0.044,
                0.063,
                taper=0.45,
                fine=True,
            )


def salt_lizard(r):
    r.torso((0, 0.362, -0.05))
    r.grain = {0: "scale", 1: "scale", 2: "scale", 3: "stone", 5: "stone"}
    r.steps(0.166, 0.111)
    splayed(r, 0.352, 0.331, 0.44, -0.48, 0.337, 0.182, (1, 2, 5, 3))
    r.split("tail", "tailtip", (0.136, 0.263, -1.082), [1, 2])
    r.split("head", "jaw", (0, 0.232, 0.68), [3])
    r.box("body", 5, (0, 0.438, -0.576), (0.763, 0.174, 0.441), (-11, 0, 0), taper=0.78)
    for s, _ in SIDES:
        r.box("head", 3, (s * 0.331, 0.522, 0.822), (0.234, 0.119, 0.267), (10, 0, -s * 10), taper=0.78)
        r.box("head", 1, (s * 0.184, 0.366, 1.006), (0.116, 0.062, 0.067), fine=True)
        r.beam(
            "tail", 3, (s * 0.115, 0.379, -0.8), (s * 0.125, 0.471, -0.974), 0.083, 0.106, taper=0.48, fine=True
        )


def snapper(r):
    r.torso((0, 0.54, -0.16))
    r.grain = {0: "shell", 1: "shell", 2: "leaf", 3: "leaf", 4: "scale"}
    r.steps(0.172, 0.118)
    r.take("body", [*range(13, 23), *range(28, 38)])
    splayed(r, 0.495, 0.324, 0.37, -0.636, 0.363, 0.257, (4, 0, 4, 5))
    r.split("body", "tail", (0, 0.245, -0.773), [40])
    # The extending jaw needs a continuous throat even at maximum reach.
    r.box("head", 4, (0, 0.371, 0.392), (0.395, 0.218, 0.64), taper=0.89)
    r.box("body", 4, (0, 0.357, 0.471), (0.442, 0.277, 0.749), taper=1.07)
    r.box("head", 5, (0, 0.294, 1.363), (0.149, 0.115, 0.106), taper=1.21)
    for s, side in SIDES:
        r.split("body", "reed_" + side, (s * 0.316, 1.095, -0.483), [23, 24] if s < 0 else [38, 39])
        r.box("body", 3, (s * 0.491, 0.839, -0.183), (0.232, 0.137, 1.193), (0, 0, -s * 24), taper=0.79)
        for j in range(3):
            r.box(
                "body", 1, (s * 0.691, 0.573, 0.345 - j * 0.391), (0.115, 0.104, 0.273), (7, 0, s * 4), fine=True
            )
        r.box("head", 1, (s * 0.266, 0.386, 1.233), (0.094, 0.093, 0.176), fine=True)


def frog(r):
    r.torso((0, 0.351, -0.039))
    r.grain = {0: "scale", 3: "leaf", 4: "scale"}
    r.steps(0.139, 0.116)
    r.take("body", [1, 2], "head")
    r.joint("throat", "head", (0, 0.285, 0.399))
    r.box("throat", 1, (0, 0.224, 0.487), (0.518, 0.209, 0.259), taper=1.17)
    r.box("body", 3, (0, 0.584, -0.101), (0.633, 0.085, 0.582), (5, 0, 0), taper=0.69)
    for s, side in SIDES:
        del r.bones["leg_" + side]
        for i, (a, b, c) in enumerate(
            [
                ((0.31, 0.344, 0.313), (0.439, 0.168, 0.248), (0.394, 0.048, 0.556)),
                ((0.331, 0.361, -0.249), (0.535, 0.236, 0.01), (0.533, 0.073, -0.378)),
            ]
        ):
            hip, knee, ankle = ((s * x, y, z) for x, y, z in (a, b, c))
            upper, lower, foot = r.leg(f"leg_{side}_{i}", s, i, hip, knee, ankle)
            r.beam(upper, 3, hip, knee, 0.296 if i else 0.131, 0.336 if i else 0.129, taper=0.84)
            r.beam(lower, 4, knee, ankle, 0.157 if i else 0.101, taper=0.72)
            r.box(foot, 3, (ankle[0], 0.044, c[2] + 0.074), (0.189, 0.088, 0.217), taper=0.74)
            for j in (-1, 0, 1):
                r.box(
                    foot,
                    1,
                    (ankle[0] + j * 0.076, 0.03, c[2] + 0.183),
                    (0.052, 0.06, 0.129),
                    (0, j * 14, 0),
                    fine=j != 0,
                )
        r.box("head", 3, (s * 0.321, 0.72, 0.374), (0.241, 0.086, 0.281), (0, 0, -s * 9), taper=0.81)
        r.box("head", 2, (s * 0.126, 0.472, 0.572), (0.061, 0.04, 0.071), fine=True)


BUILDERS = {
    "ochre_badger": badger,
    "leafneck_muntjac": deer,
    "moss_horn_antelope": deer,
    "ice_burrow_otter": otter,
    "ochre_tusk_boar": boar,
    "windridge_frost_wolf": wolf,
    "pine_smoke_fox": fox,
    "amethyst_echo_beast": echo,
    "green_spotted_gecko": gecko,
    "cascade_armor_salamander": salamander,
    "salt_crust_lizard": salt_lizard,
    "reed_mat_snapper": snapper,
    "reed_parasol_frog": frog,
}
