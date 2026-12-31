"""赭背獠猪：肩背连甲、黑鬃和向外翻起的獠牙。"""

import itertools

import numpy as np

from tools.beastgen.field_rig import SIDES
from tools.beastgen.field_wildlife import leg_id


def sculpt(s):
    s.density = 40
    # The barrel narrows behind the last rib, then widens again at the hip.
    s.loft(
        "body",
        "hide",
        [
            (0, 1.035, -1.026, 0.513, 0.493),
            (0, 1.010, -0.891, 0.903, 0.813),
            (0, 1.002, -0.632, 1.045, 0.974),
            (0, 0.981, -0.340, 1.004, 0.914),
            (0, 0.979, 0.012, 1.136, 1.072),
            (0, 1.022, 0.383, 1.224, 1.179),
            (0, 1.073, 0.612, 1.128, 1.140),
            (0, 1.094, 0.825, 0.931, 0.918),
            (0, 1.094, 0.974, 0.713, 0.729),
        ],
        cut=0.38,
    )
    s.loft(
        "body",
        "mantle",
        [
            (0, 1.291, -0.457, 0.518, 0.362),
            (0, 1.289, -0.166, 0.968, 0.534),
            (0, 1.293, 0.123, 1.172, 0.669),
            (0, 1.314, 0.409, 1.271, 0.747),
            (0, 1.329, 0.623, 1.186, 0.681),
            (0, 1.331, 0.807, 0.936, 0.523),
            (0, 1.331, 0.887, 0.658, 0.39),
        ],
        cut=0.36,
    )
    for side, _ in SIDES:
        s.loft(
            "body",
            "scute",
            [
                (side * 0.368, 1.607, 0.479, 0.197, 0.306),
                (side * 0.511, 1.487, 0.432, 0.311, 0.588),
                (side * 0.596, 1.271, 0.376, 0.266, 0.702),
                (side * 0.602, 1.080, 0.339, 0.242, 0.566),
                (side * 0.552, 0.907, 0.270, 0.151, 0.297),
                (side * 0.505, 0.871, 0.244, 0.122, 0.221),
            ],
            axis=1,
            cut=0.36,
        )
        s.loft(
            "body",
            "bib",
            [
                (side * 0.296, 1.203, 0.696, 0.384, 0.465),
                (side * 0.306, 0.911, 0.778, 0.316, 0.366),
                (side * 0.283, 0.690, 0.722, 0.231, 0.242),
                (side * 0.237, 0.548, 0.614, 0.088, 0.107),
            ],
            axis=1,
            cut=0.33,
        )
    # A comb of swept bristles with a lower row on either side of the spine.
    for index, (z, height, width) in enumerate(
        (
            (0.775, 1.784, 0.203),
            (0.596, 1.862, 0.257),
            (0.388, 1.842, 0.238),
            (0.185, 1.781, 0.209),
            (-0.029, 1.710, 0.174),
            (-0.227, 1.619, 0.132),
        )
    ):
        s.loft(
            "body",
            "mane",
            [
                (0, height - 0.301, z, width * 1.13, 0.297),
                (0, height - 0.108, z - 0.086, width, 0.228),
                (0, height, z - 0.244, width * 0.59, 0.071),
            ],
            axis=1,
            cut=0,
            cap=(False, True),
        )
        if index in (1, 2, 3, 4):
            for side, _ in SIDES:
                s.loft(
                    "body",
                    "mane",
                    [
                        (side * 0.121, height - 0.268, z + 0.021, 0.193, 0.252),
                        (side * 0.163, height - 0.141, z - 0.053, 0.159, 0.216),
                        (side * 0.211, height - 0.062, z - 0.190, 0.053, 0.05),
                    ],
                    axis=1,
                    cut=0.23,
                    fine=True,
                    cap=(False, True),
                )
    s.loft(
        "tail",
        "tail",
        [
            (0, 1.189, -0.832, 0.196, 0.191),
            (0.021, 1.230, -1.009, 0.153, 0.145),
            (0.060, 1.274, -1.129, 0.1, 0.105),
            (0.119, 1.244, -1.214, 0.082, 0.102),
        ],
        cut=0.29,
    )
    s.loft(
        "tail",
        ["tail", "mane", "mane"],
        [
            (0.108, 1.284, -1.184, 0.086, 0.095),
            (0.122, 1.168, -1.217, 0.087, 0.104),
            (0.118, 1.051, -1.217, 0.135, 0.149),
            (0.057, 0.926, -1.169, 0.055, 0.063),
        ],
        axis=1,
        cut=0.29,
    )
    _head(s)
    for side, label in SIDES:
        _face(s, side, label)
        _tusk(s, side)
        for row in (0, 1):
            _leg(s, side, row)


def _head(s):
    s.loft(
        "head",
        "skull",
        [
            (0, 1.144, 0.676, 0.650, 0.697),
            (0, 1.127, 0.936, 0.941, 0.878),
            (0, 1.121, 1.074, 0.854, 0.791),
            (0, 1.074, 1.345, 0.520, 0.508),
            (0, 0.985, 1.477, 0.432, 0.291),
        ],
        cut=0.29,
    )
    s.loft(
        "head",
        "bridge",
        [
            (0, 1.337, 0.954, 0.401, 0.477),
            (0, 1.351, 1.076, 0.501, 0.493),
            (0, 1.251, 1.248, 0.416, 0.414),
            (0, 1.072, 1.473, 0.362, 0.262),
            (0, 1.010, 1.664, 0.406, 0.205),
        ],
        cut=0.32,
        cap=(False, True),
    )
    s.loft(
        "head",
        "muzzle",
        [
            (0, 0.998, 1.173, 0.719, 0.385),
            (0, 0.936, 1.362, 0.665, 0.279),
            (0, 0.916, 1.538, 0.541, 0.264),
            (0, 0.929, 1.697, 0.484, 0.266),
        ],
        cut=0.31,
        cap=(False, True),
    )
    s.loft(
        "head",
        "mouth",
        [
            (0, 0.828, 1.172, 0.625, 0.141),
            (0, 0.799, 1.422, 0.603, 0.109),
            (0, 0.779, 1.632, 0.461, 0.076),
        ],
        cut=0.24,
        cap=(False, True),
    )
    s.loft(
        "head",
        "chin",
        [
            (0, 0.823, 0.942, 0.649, 0.352),
            (0, 0.775, 1.243, 0.711, 0.243),
            (0, 0.728, 1.471, 0.537, 0.149),
            (0, 0.729, 1.637, 0.415, 0.088),
        ],
        cut=0.35,
        cap=(False, True),
    )
    # The end of the snout is a tilted, flared disc. Keep the nostrils on
    # the same plane as its front lip even when the head pitches down.
    s.loft(
        "head",
        "nose",
        [
            (0, 0.777, 1.697, 0.401, 0.12),
            (0, 0.842, 1.704, 0.538, 0.189),
            (0, 1.040, 1.651, 0.557, 0.189),
            (0, 1.097, 1.622, 0.429, 0.169),
        ],
        axis=1,
        cut=0.32,
    )


def _face(s, side, label):
    ear = "ear_" + label
    s.loft(
        ear,
        "ear",
        [
            (side * 0.287, 1.327, 0.943, 0.278, 0.234),
            (side * 0.382, 1.475, 1.005, 0.331, 0.197),
            (side * 0.486, 1.609, 0.968, 0.226, 0.151),
            (side * 0.579, 1.714, 0.866, 0.052, 0.062),
        ],
        axis=1,
        cut=0.25,
    )
    s.prism(
        ear,
        "ear_in",
        [
            (side * 0.272, 1.473, 1.116),
            (side * 0.497, 1.466, 1.119),
            (side * 0.558, 1.632, 1.051),
            (side * 0.449, 1.602, 1.064),
        ],
        (0, 0, -0.080),
    )
    s.loft(
        "head",
        "jowl",
        [
            (side * 0.301, 1.019, 0.821, 0.236, 0.423),
            (side * 0.365, 0.997, 1.047, 0.269, 0.472),
            (side * 0.343, 0.973, 1.176, 0.233, 0.365),
            (side * 0.277, 0.940, 1.351, 0.14, 0.195),
        ],
        cut=0.32,
    )
    s.loft(
        "head",
        "brow",
        [
            (side * 0.373, 1.343, 0.968, 0.165, 0.181),
            (side * 0.404, 1.349, 1.102, 0.166, 0.143),
            (side * 0.279, 1.280, 1.317, 0.169, 0.092),
            (side * 0.179, 1.233, 1.391, 0.109, 0.058),
        ],
        cut=0.27,
    )

    def eye_band(mat, columns, depth, *, light=False, fine=False):
        # The eye lies on the oblique plane between the temple and nose.
        edges = []
        for x, low, high in columns:
            z = 1.074 + (0.427 - x) * (0.271 / 0.167) + depth
            edges.append(((side * x, low, z), (side * x, high, z)))
        for (bottom, top), (outer, upper) in itertools.pairwise(edges):
            s.panel("head", mat, [bottom, outer, upper, top], (side, 0, 0.62), fine=fine, light=light)

    eye_band("socket", [(0.274, 1.162, 1.262), (0.348, 1.125, 1.289), (0.422, 1.238, 1.327)], 0.014)
    eye_band("eyes", [(0.289, 1.181, 1.220), (0.348, 1.148, 1.257), (0.403, 1.224, 1.280)], 0.022, light=True)
    eye_band("pupil", [(0.322, 1.164, 1.249), (0.355, 1.157, 1.266)], 0.029)
    eye_band("glint", [(0.335, 1.204, 1.240), (0.354, 1.215, 1.251)], 0.039, light=True, fine=True)

    # The dark pit sits below a narrow, raised flesh-coloured rim.
    for mat, scale, lift in (("lip", 1.24, 0.004), ("pit", 1.0, 0.011)):
        contour = []
        for dx, dy in (
            (-0.058, -0.032),
            (-0.035, -0.057),
            (0.033, -0.051),
            (0.064, 0.017),
            (0.042, 0.057),
            (-0.023, 0.061),
        ):
            y = 0.937 + dy * scale
            z = 1.7985 - (y - 0.842) * (0.053 / 0.198) + lift
            contour.append((side * (0.125 + dx * scale), y, z))
        for indices in ((0, 1, 2, 3), (0, 3, 4, 5)):
            s.panel("head", mat, [contour[i] for i in indices], (0, 0.27, 1), fine=mat == "lip")


def _tusk(s, side):
    # Each section rotates with the bend. The root comes out of the jaw
    # horizontally and the cutting edge curls back towards the muzzle.
    profile = [
        (0.225, 0.831, 1.369, 0.111, 0.111, 0),
        (0.354, 0.805, 1.454, 0.115, 0.115, 14),
        (0.474, 0.855, 1.540, 0.102, 0.102, 44),
        (0.545, 0.977, 1.593, 0.084, 0.089, 78),
        (0.531, 1.095, 1.621, 0.063, 0.069, 107),
        (0.466, 1.188, 1.604, 0.038, 0.042, 131),
        (0.397, 1.234, 1.552, 0.007, 0.01, 149),
    ]
    cross_section = ((-1, 0), (-0.56, 0.9), (0.56, 0.9), (1, 0), (0.56, -0.9), (-0.56, -0.9))
    rings = []
    for x, y, z, width, depth, angle in profile:
        dx, dy = -np.sin(np.radians(angle)), np.cos(np.radians(angle))
        rings.append(
            np.array([(side * (x + u * width * dx), y + u * width * dy, z + v * depth) for u, v in cross_section])
        )
    for a, b in itertools.pairwise(rings):
        center = (a.mean(axis=0) + b.mean(axis=0)) * 0.5
        for i in range(len(a)):
            panel = [a[i - 1], a[i], b[i], b[i - 1]]
            s.panel("head", "ivory", panel, np.mean(panel, axis=0) - center)
    tip = rings[-1]
    for indices in ([0, 1, 2, 3], [0, 3, 4, 5]):
        s.panel("head", "ivory", tip[indices], (-side, 1, 0))


def _leg(s, side, row):
    upper = leg_id("hoof", side, row)
    shin, sole = "shin_" + upper, "sole_" + upper
    hip, knee, ankle = [np.array(s.rig.bones[bone]["origin"]) for bone in (upper, shin, sole)]

    def ring(origin, dx, dy, dz, width, depth):
        return (*tuple(origin + (side * dx, dy, dz)), width, depth)

    if row == 0:
        thigh = [
            ring(hip, 0.012, 0.410, 0.014, 0.287, 0.371),
            ring(hip, 0.051, 0.175, 0.002, 0.413, 0.559),
            ring(hip, 0.061, -0.023, -0.016, 0.399, 0.489),
            ring(knee, 0.014, 0.093, 0.055, 0.319, 0.382),
            ring(knee, 0, -0.065, 0.023, 0.248, 0.258),
        ]
    else:
        thigh = [
            ring(hip, -0.018, 0.506, -0.039, 0.273, 0.369),
            ring(hip, 0.027, 0.316, -0.084, 0.398, 0.577),
            ring(hip, 0.053, 0.086, -0.043, 0.424, 0.612),
            ring(hip, 0.072, -0.081, 0.025, 0.382, 0.499),
            ring(knee, 0.013, 0.047, -0.036, 0.311, 0.371),
            ring(knee, 0, -0.073, -0.009, 0.228, 0.237),
        ]
    s.loft(upper, "leg", thigh, axis=1, cut=0.37, cap=(False, True))
    s.loft(
        shin,
        "leg",
        [
            ring(knee, 0, 0.102, 0.014, 0.240, 0.276),
            ring(knee, 0.005, -0.012, 0.008, 0.258, 0.256),
            ring((knee + ankle) * 0.5, 0.005, -0.015, 0.033 if not row else -0.077, 0.199, 0.220),
            ring(ankle, 0, -0.023, 0.002, 0.189, 0.192),
        ],
        axis=1,
        cut=0.30,
        cap=(False, True),
    )
    s.loft(
        sole,
        "heel",
        [
            ring(ankle, 0, 0.071, 0, 0.194, 0.187),
            ring(ankle, 0, -0.005, 0.024, 0.269, 0.286),
            ring(ankle, 0, -0.126, 0.021, 0.291, 0.31),
        ],
        axis=1,
        cut=0.29,
    )
    x, _, z = ankle
    for toe in (-1, 1):
        s.loft(
            sole,
            "hoof",
            [
                (x + toe * 0.087, 0.002, z + 0.134, 0.142, 0.295),
                (x + toe * 0.084, 0.055, z + 0.138, 0.144, 0.293),
                (x + toe * 0.070, 0.141, z + 0.091, 0.128, 0.211),
                (x + toe * 0.052, 0.174, z + 0.045, 0.114, 0.123),
            ],
            axis=1,
            cut=0.28,
        )


# Colour ramps run from the shaded underside to sunlit edges. Copper and
# bristle markings are sampled in the rest pose to continue across UV islands.
_COAT = ("211b23", "30242a", "423035", "593d38", "734e41", "90634a", "b17f59", "dbab76")
_PLATE = ("432328", "642e28", "853b28", "a44a2c", "be5d31", "d77b40", "eb9b53", "ffcf80")
_HORN = ("6d4533", "90623e", "b98958", "ccab71", "e6c88d", "f0deac", "fff1ce", "fff9e2")
_SKIN = ("1c1821", "37222a", "573039", "774343", "95524b", "ac6857", "c17f66", "dd9673")
_HOOF = ("14141c", "211d25", "302831", "42353a", "564348", "755858")
_EYE = {"socket": "18151e", "pupil": "140f17", "glint": "fff9dd", "mouth": "1c141c", "pit": "1b131b"}


def _grain(u, v):
    bits = (u * 73993) ^ (v * 19349663)
    bits = (bits ^ (bits >> 11)) * 83492791
    return ((bits ^ (bits >> 16)) & 255) / 255.0


def paint(mat, points, normals):
    x, y, z = points.T
    x = np.abs(x)
    _, ny, nz = normals.T
    if mat in _EYE:
        return np.tile(np.frombuffer(bytes.fromhex(_EYE[mat]), dtype=np.uint8), (len(x), 1))
    if mat == "eyes":
        return np.where((y > 1.185 + 0.51 * (x - 0.32))[:, None], [255, 164, 32], [255, 224, 107]).astype(np.uint8)

    # Offset groups of pixels along the direction of the hair. Wider, flatter
    # chips run along the plates; their rims and abrasions use the same field.
    u = np.floor((z + 0.69 * x - 0.42 * y) * 34).astype(int)
    v = np.floor((y - 0.29 * z + 0.27 * x) * 34).astype(int)
    patch = _grain((u + v // 5) // 5, v // 4)
    tuft = _grain((u + v // 3) // 3, v // 2)
    grain = _grain(u, v)
    edge = (patch - 0.5) * 0.068 + (tuft - 0.5) * 0.046 + (grain - 0.5) * 0.019
    detail = np.floor((patch - 0.42) * 3) * 5 + np.floor((tuft - 0.38) * 3) * 4
    detail += np.where(grain > 0.85, 4, np.where(grain < 0.11, -5, 0))
    ramp = _COAT
    if mat == "hide":
        line = y - 0.096 * np.cos((z + 0.6) * 5.7) + edge
        tone = np.select([line < 0.674, line < 0.801, line < 1.08, line < 1.263], [2, 3, 4, 3], 2)
        flank = y + 0.35 * z - 0.17 * x + edge
        tone += (z < -0.45) & (line < 0.978) & (line > 0.803)
        tone += (flank > 0.784) & (flank < 0.871) & (z < 0.286)
        tone += (flank > 0.945) & (flank < 1.039) & (z < -0.105)
        tone += (x < 0.171 + edge) & (y > 1.267) & (z < -0.323)
        tone -= ny < -0.45
    elif mat in ("mantle", "scute"):
        ramp = _PLATE
        if mat == "mantle":
            height = y - 0.211 * z - 0.098 * np.cos((z - 0.258) * 5) + edge * 0.45
            tone = np.select([height < 0.999, height < 1.083, height < 1.203, height < 1.368], [1, 2, 3, 4], 5)
            tone -= x < 0.232 + edge
            # Narrow bands follow the overlapping ridges down the back.
            ridge = np.mod(z - 0.18 * x + 0.06 * y + edge * 0.32, 0.307)
            tone += np.select([ridge < 0.03, ridge < 0.068], [-2, 1], 0)
        else:
            # The shield is stepped around an ochre boss, with a dark groove
            # and a second worn edge below the boss.
            length = y - 1.266
            breadth = z - 0.389 - 0.234 * length
            offset = np.abs(length) * 0.91 + np.abs(breadth) * 0.87 + edge * 0.42
            tone = np.select(
                [
                    offset < 0.07,
                    offset < 0.118,
                    offset < 0.18,
                    offset < 0.219,
                    offset < 0.264,
                    offset < 0.324,
                    offset < 0.360,
                ],
                [6, 4, 3, 1, 4, 5, 3],
                2,
            )
            tone += ny > 0.39
            tone -= (ny < -0.38) | (y < 0.96)
        detail += np.where((tuft > 0.77) & (grain > 0.47), 9, 0)
    elif mat == "mane":
        line = y - 0.185 * z + edge
        tone = np.select([line < 1.55, line < 1.635, line < 1.696], [1, 2, 1], 3)
        tone += ((u + v) // 2 % 4 == 0) & (ny > -0.17)
        tone += (x > 0.105) & (y > 1.627 + edge)
    elif mat == "tail":
        tone = np.where(ny > 0.45, 4, 3)
    elif mat == "leg":
        h = y + edge + 0.26 * (z - np.where(z < 0, -0.558, 0.506))
        tone = np.select([h < 0.322, h < 0.5, h < 0.59, h < 0.829, h < 1.036], [1, 2, 3, 4, 5], 4)
        streak = h + 0.55 * np.abs(z - np.where(z < 0, -0.742, 0.488))
        tone += (streak > 0.802) & (streak < 0.911) & (x > 0.468)
        tone -= (streak > 0.92) & (streak < 0.968)
        tone -= (nz < -0.43) | (ny < -0.36)
        tone -= (y > 0.82) & (z > 0)
    elif mat in ("hoof", "heel"):
        ramp = _HOOF
        tone = np.select([y < 0.035, y < 0.078, y < 0.137], [0, 2, 3], 2)
        tone += (ny > 0.538) & (mat == "hoof")
        tone -= mat == "heel"
        detail *= 0.65
    elif mat in ("skull", "bridge"):
        tone = np.where(x < 0.166 + edge * 0.5, 4, 3)
        tone -= (y < 1.261 + edge) & (x > 0.204) & (z > 1.054)
        if mat == "bridge":
            line = x - np.maximum(0.0, z - 1.39) * 0.32 + edge * 0.46
            tone = np.select([line < 0.039, line < 0.092, line < 0.16], [4, 3, 2], 1)
            crown = z + 0.76 * x + edge * 0.44
            copper = np.select(
                [crown < 1.102, crown < 1.201, crown < 1.255, crown < 1.289, crown < 1.329], [3, 4, 5, 6, 3], 2
            )
            ramp = _PLATE
            tone = np.where(crown < 1.354, copper, tone)
        else:
            tone += (y > 1.372 + edge) & (ny > 0.25)
            tone -= z < 1.018 + edge
    elif mat == "brow":
        ramp = _PLATE
        tone = np.select([ny < -0.24, ny < 0.27, ny < 0.59], [0, 3, 4], 5)
        tone += (z > 1.275 + edge * 0.34) & (ny > -0.25)
    elif mat in ("ear", "ear_in"):
        if mat == "ear":
            tone = np.where(y < 1.514 + edge, 3, 1)
            tone += (ny > 0.25) & (y < 1.653)
        else:
            ramp = _SKIN
            tone = np.select([y < 1.484 + edge, y < 1.566 + edge], [4, 6], 5)
    elif mat in ("jowl", "bib"):
        line = y - 0.35 * (z - 1.086) + edge
        tone = np.select([line < 0.81, line < 0.943, line < 1.036, line < 1.104], [2, 3, 5, 4], 3)
        if mat == "bib":
            tone -= 1
        else:
            tone += (z > 1.11 + edge) & (line > 0.913)
            tone += (line > 0.976 + edge) & (line < 1.042 + edge)
    elif mat in ("muzzle", "chin"):
        tone = np.select([y < 0.705 + edge * 0.51, y < 0.813, y < 0.956 + edge], [3, 5, 6], 5)
        tone -= z < 1.344 + edge
    elif mat in ("nose", "lip"):
        ramp = _SKIN
        tone = np.select([y < 0.853, y < 0.928, y < 1.031], [2, 3, 4], 5)
        tone -= nz < 0.24
        tone -= (x < 0.018) & (y < 0.957)
        if mat == "lip":
            tone += np.where(y > 0.94, 2, -1)
        detail *= 0.55
    elif mat == "ivory":
        ramp = _HORN
        reach = y + 0.8 * x + 0.18 * z + edge * 0.26
        tone = np.select(
            [reach < 1.323, reach < 1.405, reach < 1.502, reach < 1.607, reach < 1.732], [1, 2, 3, 4, 5], 6
        )
        tone += (ny > 0.46) | (nz > 0.8)
        tone -= nz < -0.53
        detail *= 0.46
    else:
        raise KeyError(mat)

    palette = np.array([list(bytes.fromhex(code)) for code in ramp])
    rgb = palette[np.clip(tone, 0, len(ramp) - 1)] + detail[:, None]
    return np.clip(rgb, 0, 255).astype(np.uint8)
