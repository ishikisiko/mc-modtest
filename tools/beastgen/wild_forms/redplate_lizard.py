"""赤甲蜥：成对的赤铁色护甲、石青色鳞片和浅砂色喉腹。"""

import itertools

import numpy as np

# Longitudinal position, half span and crown height of each pair of scutes.
_SCUTES = (
    (0.375, 0.407, 0.835),
    (0.125, 0.426, 0.861),
    (-0.125, 0.408, 0.839),
    (-0.375, 0.377, 0.790),
    (-0.625, 0.289, 0.719),
)


def sculpt(s):
    s.density = 56
    s.loft(
        "body",
        "flank",
        [
            (0, 0.478, -0.753, 0.321, 0.307),
            (0, 0.483, -0.561, 0.561, 0.415),
            (0, 0.481, -0.392, 0.680, 0.498),
            (0, 0.461, -0.185, 0.744, 0.575),
            (0, 0.458, 0.080, 0.777, 0.614),
            (0, 0.477, 0.324, 0.735, 0.568),
            (0, 0.494, 0.475, 0.655, 0.508),
            (0, 0.512, 0.635, 0.478, 0.391),
            (0, 0.527, 0.744, 0.349, 0.308),
        ],
        cut=0.38,
    )
    s.loft(
        "body",
        "throat",
        [
            (0, 0.338, 0.294, 0.401, 0.256),
            (0, 0.386, 0.502, 0.503, 0.315),
            (0, 0.415, 0.646, 0.429, 0.255),
            (0, 0.465, 0.783, 0.301, 0.213),
        ],
        cut=0.36,
    )
    _armor(s)
    _head(s)
    _tail(s)
    for side, sign in (("right", -1), ("left", 1)):
        _face(s, side, sign)
        _leg(s, sign, "front_" + side, front=True)
        _leg(s, sign, "hind_" + side, front=False)


def _armor(s):
    # The lower rim sweeps back over the next pair; the central keel hides the
    # meeting edges without duplicating faces on the mirror plane.
    for index, (z, span, crown) in enumerate(_SCUTES):
        for sign, suffix in ((-1, "n1"), (1, "1")):
            bone = f"plate_{index}_{suffix}"
            s.loft(
                bone,
                f"plate{index}",
                [
                    (sign * (0.004 + index * 0.003), crown - 0.048, z + 0.038, 0.142, 0.321),
                    (sign * span * 0.48, crown - 0.061, z + 0.017, 0.148, 0.329),
                    (sign * span * 0.85, crown - 0.115, z - 0.029, 0.143, 0.316),
                    (sign * span, crown - 0.178, z - 0.093, 0.108, 0.247),
                    (sign * span * 1.034, crown - 0.213, z - 0.184, 0.038, 0.083),
                ],
                axis=0,
                cut=0.24,
            )
        rise = (0.121, 0.150, 0.136, 0.118, 0.094)[index]
        s.loft(
            "body",
            "keel",
            [
                (0, crown - 0.042, z + 0.194, 0.161, 0.079),
                (0, crown + 0.020, z + 0.077, 0.180, 0.115),
                (0, crown + 0.046, z - 0.060, 0.137, 0.142),
                (0, crown + rise, z - 0.178, 0.053, 0.048),
            ],
            cut=0.23,
        )


def _head(s):
    # The original bite clip pitches the whole skull. Both jaws share its pivot.
    s.loft(
        "head",
        "skull",
        [
            (0, 0.565, 0.521, 0.371, 0.287),
            (0, 0.570, 0.656, 0.598, 0.348),
            (0, 0.579, 0.750, 0.610, 0.322),
            (0, 0.570, 0.960, 0.358, 0.215),
            (0, 0.550, 1.105, 0.306, 0.165),
            (0, 0.544, 1.230, 0.265, 0.154),
            (0, 0.543, 1.263, 0.224, 0.117),
        ],
        cut=0.27,
    )
    s.loft(
        "head",
        "mouth",
        [
            (0, 0.462, 0.722, 0.493, 0.107),
            (0, 0.448, 0.955, 0.334, 0.090),
            (0, 0.451, 1.128, 0.270, 0.078),
            (0, 0.457, 1.248, 0.214, 0.069),
        ],
        cut=0.23,
    )
    s.loft(
        "head",
        "chin",
        [
            (0, 0.434, 0.607, 0.345, 0.185),
            (0, 0.410, 0.765, 0.539, 0.169),
            (0, 0.381, 0.964, 0.343, 0.110),
            (0, 0.396, 1.144, 0.274, 0.093),
            (0, 0.413, 1.240, 0.214, 0.061),
        ],
        cut=0.31,
    )
    s.loft(
        "head",
        "forehead",
        [
            (0, 0.707, 0.544, 0.287, 0.108),
            (0, 0.737, 0.720, 0.362, 0.111),
            (0, 0.701, 0.861, 0.261, 0.097),
            (0, 0.657, 0.972, 0.113, 0.062),
            (0, 0.636, 1.062, 0.045, 0.031),
        ],
        cut=0.26,
    )


def _face(s, side, sign):
    # Cranial shields are carried by the two former ear pivots.
    s.loft(
        "ear_" + side,
        "brow",
        [
            (sign * 0.296, 0.773, 0.504, 0.041, 0.049),
            (sign * 0.239, 0.733, 0.682, 0.163, 0.145),
            (sign * 0.230, 0.716, 0.786, 0.164, 0.120),
            (sign * 0.187, 0.676, 0.894, 0.123, 0.084),
            (sign * 0.143, 0.642, 0.963, 0.068, 0.046),
        ],
        cut=0.24,
    )
    s.loft(
        "head",
        "cheek",
        [
            (sign * 0.344, 0.538, 0.488, 0.036, 0.052),
            (sign * 0.273, 0.538, 0.649, 0.156, 0.215),
            (sign * 0.266, 0.528, 0.757, 0.128, 0.148),
            (sign * 0.205, 0.519, 0.898, 0.047, 0.065),
        ],
        cut=0.27,
    )

    # Lay the eye on the sloping plane of the temple. Each strip is a single
    # continuous marking visible from the front as well as in profile.
    def mark(mat, columns, lift, *, light=False, fine=False):
        edges = []
        for z, low, high in columns:
            x = sign * (0.305 - 0.60 * (z - 0.75) + lift)
            edges.append(((x, low, z), (x, high, z)))
        for (lo, hi), (lo2, hi2) in itertools.pairwise(edges):
            s.panel("head", mat, [lo, hi, hi2, lo2], (sign, 0, 0.60), light=light, fine=fine)

    mark(
        "socket",
        [(0.749, 0.611, 0.689), (0.802, 0.559, 0.688), (0.868, 0.551, 0.666), (0.941, 0.589, 0.627)],
        0.005,
    )
    mark(
        "eyes",
        [(0.774, 0.620, 0.661), (0.812, 0.578, 0.664), (0.864, 0.571, 0.648), (0.908, 0.596, 0.625)],
        0.009,
        light=True,
    )
    mark(
        "pupil", [(0.823, 0.625, 0.648), (0.840, 0.569, 0.662), (0.855, 0.595, 0.658), (0.861, 0.637, 0.641)], 0.014
    )
    mark("spark", [(0.840, 0.631, 0.650), (0.862, 0.625, 0.644)], 0.019, fine=True)
    s.loft(
        "head",
        "nose",
        [
            (sign * 0.101, 0.595, 1.132, 0.056, 0.044),
            (sign * 0.106, 0.611, 1.193, 0.058, 0.046),
            (sign * 0.095, 0.595, 1.234, 0.037, 0.034),
        ],
        cut=0,
        fine=True,
    )
    for x, z, length in (
        (0.177, 0.961, 0.083),
        (0.154, 1.060, 0.058),
        (0.144, 1.111, 0.051),
        (0.128, 1.200, 0.065),
        (0.088, 1.246, 0.052),
    ):
        s.loft(
            "head",
            "tooth",
            [
                (sign * x, 0.488, z, 0.032, 0.043),
                (sign * (x - 0.004), 0.488 - length, z - 0.009, 0.009, 0.013),
            ],
            axis=1,
            cut=0,
            fine=True,
        )


def _leg(s, sign, bone, *, front):
    # The two pairs fold in opposite directions at the elbow and knee.
    _, _, z = s.rig.bones[bone]["origin"]
    direction = -1 if front else 1
    breadth = 1 if front else 1.14
    s.loft(
        bone,
        "limb",
        [
            (sign * 0.298, 0.571, z, 0.204, 0.206),
            (sign * 0.411, 0.461, z + direction * 0.037, 0.266, 0.302 * breadth),
            (sign * 0.512, 0.350, z + direction * 0.128, 0.238, 0.259 * breadth),
            (sign * 0.543, 0.286, z + direction * 0.143, 0.202, 0.209),
            (sign * 0.542, 0.212, z + direction * 0.076, 0.168, 0.185),
            (sign * 0.515, 0.116, z - direction * 0.030, 0.133, 0.120),
        ],
        axis=1,
        cut=0.34,
    )
    s.loft(
        bone,
        "bracer",
        [
            (sign * 0.418, 0.527, z - direction * 0.085, 0.167, 0.076),
            (sign * 0.471, 0.485, z + direction * 0.032, 0.203, 0.121),
            (sign * 0.556, 0.402, z + direction * 0.161, 0.126, 0.110),
            (sign * 0.615, 0.385, z + direction * 0.229, 0.036, 0.032),
        ],
        cut=0.23,
        fine=True,
    )

    paw = bone + "_paw"
    heel = z - direction * 0.038
    s.loft(
        paw,
        "foot",
        [
            (sign * 0.521, 0.168, heel, 0.119, 0.129),
            (sign * 0.531, 0.093, heel + 0.013, 0.188, 0.184),
            (sign * 0.556, 0.035, heel + 0.049, 0.231, 0.195),
            (sign * 0.556, 0.009, heel + 0.049, 0.204, 0.174),
        ],
        axis=1,
        cut=0.28,
    )
    # Separate the outer toes at the knuckle and extend the middle claw.
    for digit in (-1, 0, 1):
        reach = 0.246 - 0.048 * abs(digit) - 0.026 * digit
        base = 0.564 + digit * 0.072
        tip = 0.617 + digit * 0.142
        s.loft(
            paw,
            "digit",
            [
                (sign * base, 0.051, heel + 0.068, 0.071, 0.083),
                (sign * tip, 0.029, heel + reach, 0.049, 0.048),
            ],
            cut=0,
        )
        s.loft(
            paw,
            "claw",
            [
                (sign * tip, 0.035, heel + reach - 0.018, 0.052, 0.050),
                (sign * (tip + 0.022 + digit * 0.033), 0.007, heel + reach + 0.063 - digit * 0.012, 0.010, 0.012),
            ],
            cut=0,
        )


def _tail(s):
    # Nested collars cover both hinge lines at full sweep. The terminal section
    # carries a slight lateral bend so the whip also reads in a frontal view.
    s.loft(
        "tail_0",
        "tail",
        [
            (0, 0.474, -0.463, 0.406, 0.345),
            (0, 0.481, -0.621, 0.466, 0.386),
            (0, 0.527, -0.780, 0.394, 0.336),
            (0, 0.569, -0.932, 0.312, 0.297),
            (0, 0.596, -1.005, 0.245, 0.219),
        ],
        cut=0.35,
    )
    s.loft(
        "tail_1",
        "tail",
        [
            (0, 0.548, -0.850, 0.287, 0.250),
            (0, 0.578, -0.933, 0.318, 0.293),
            (0, 0.679, -1.090, 0.259, 0.257),
            (0, 0.761, -1.255, 0.192, 0.188),
            (0, 0.781, -1.306, 0.149, 0.142),
        ],
        cut=0.32,
    )
    s.loft(
        "tail_2",
        "tail",
        [
            (0, 0.742, -1.201, 0.178, 0.163),
            (0, 0.773, -1.271, 0.202, 0.195),
            (0.018, 0.847, -1.414, 0.155, 0.148),
            (0.077, 0.903, -1.561, 0.107, 0.111),
            (0.164, 0.909, -1.703, 0.070, 0.080),
            (0.253, 0.879, -1.802, 0.023, 0.032),
        ],
        cut=0.24,
    )
    for bone, z, y, width in (
        ("tail_0", -0.794, 0.682, 0.201),
        ("tail_1", -0.991, 0.744, 0.167),
        ("tail_1", -1.154, 0.830, 0.134),
        ("tail_2", -1.323, 0.901, 0.091),
    ):
        s.loft(
            bone,
            "keel",
            [
                (0, y - 0.071, z + 0.105, width, 0.099),
                (0, y + 0.012, z, width * 0.87, 0.114),
                (0.010, y + 0.092, z - 0.133, width * 0.26, 0.032),
            ],
            cut=0.22,
            fine=True,
        )


_SCALES = ("161b27", "24303f", "304556", "425f6c", "55767d", "729295", "99b1ac")
_IRON = ("3b1c26", "602332", "882b2c", "ad3b2c", "ce4b2f", "e9673a", "f99250", "ffd08a")
_SAND = ("62545a", "8b7771", "ac927a", "c6ae8d", "dfc69d", "f4e1bb")


def _tones(palette, steps):
    colors = np.array([tuple(bytes.fromhex(c)) for c in palette], float)
    return colors[np.clip(steps, 0, len(colors) - 1)]


def paint(mat, points, normals):
    x, y, z = points.T
    x = np.abs(x)
    ny = normals[:, 1]
    # Staggered scales: the shadow and the lip share a stepped chevron edge.
    u = np.floor((z + 0.38 * x) * 54).astype(int)
    v = np.floor((y - 0.54 * x - 0.11 * z) * 54).astype(int)
    row = v // 4
    col = (u + 3 * row) // 6
    edge = np.abs((u + 3 * row) % 6 - 2)
    lip = (v + edge // 2) % 4
    fleck = (col * 37 + row * 29 + col * row * 7) % 17
    variation = np.where(fleck < 4, -7, np.where(fleck > 13, 8, 0))
    relief = variation + np.where(lip == 0, -11, np.where(lip == 1, 8, 0))
    line = (edge - 1) * 0.007 + variation * 0.001
    if mat.startswith("plate"):
        center, span, height = _SCUTES[int(mat[-1])]
        radius = x / span
        # Dividing lines form nested arrowheads across the back.
        course = z - center + 0.135 * radius**2
        steps = np.select(
            [course < -0.124, course < -0.088, course < 0.040, course < 0.101], [2, 5, 4, 3], default=2
        )
        steps += (y > height - 0.035).astype(int)
        steps -= (radius > 0.83).astype(int)
        steps = np.where(ny < -0.05, 1, steps)
        steps = np.where((y < height - 0.157) & (ny > 0.03) & (radius > 0.89), 5, steps)
        steps = np.where((np.abs(course + 0.056) < 0.017) & (radius < 0.74) & (ny > 0.33), 6, steps)
        rgb = _tones(_IRON, steps)
        relief = variation + np.where((u + v // 3) % 6 == 0, 6, 0)
    elif mat in ("keel", "brow", "bracer", "forehead"):
        steps = np.select([ny < -0.32, ny < 0.07, ny < 0.51], [1, 3, 4], default=5)
        if mat == "keel":
            steps += ((ny > 0.42) & (x < 0.052)).astype(int)
            steps += ((ny > 0.42) & (x < 0.023)).astype(int)
        elif mat == "brow":
            steps += (z < 0.665).astype(int)
        elif mat == "forehead":
            steps -= (x > 0.079).astype(int)
            steps += ((x < 0.041) & (z > 0.696)).astype(int)
        rgb = _tones(_IRON, steps)
        relief = variation + relief * 0.35
    elif mat == "tail":
        center = np.interp(
            -z,
            [0.46, 0.62, 0.78, 0.93, 1.09, 1.25, 1.41, 1.56, 1.70, 1.80],
            [0.474, 0.481, 0.527, 0.569, 0.679, 0.761, 0.847, 0.903, 0.909, 0.879],
        )
        band = (-z + 0.31 * (y - center)) % 0.182
        steps = np.select([band < 0.026, band < 0.061, band < 0.141], [1, 3, 4], default=5)
        rgb = _tones(_IRON, steps + (ny > 0.51).astype(int))
        underside = (y < center - 0.029 + line) & (z > -1.55)
        rgb[underside] = _tones(_SCALES, steps[underside] - 1)
        rgb[z < -1.678] = (255, 190, 104)
    elif mat == "flank":
        wave = np.cos(24 * z + 4 * y)
        steps = np.select(
            [y < 0.241 + line, y < 0.321 + line, y < 0.481 + line, y < 0.554 + line], [5, 4, 3, 2], default=1
        )
        steps -= ((wave < -0.41) & (y > 0.366 + line)).astype(int)
        steps += ((wave > 0.71) & (y > 0.336 + line)).astype(int)
        rgb = _tones(_SCALES, steps)
        drift = (z - 0.41 * (y - 0.417) + 0.01) % 0.25 - 0.125
        spot = ((y - 0.417) / 0.074) ** 2 + (drift / 0.053) ** 2
        rgb[spot < 1.1] = (30, 43, 54)
        rgb[spot < 0.55] = (227, 153, 91)
        rgb[spot < 0.16] = (255, 209, 137)
    elif mat in ("limb", "foot", "digit"):
        steps = np.select([y < 0.046, y < 0.126, y < 0.226, y < 0.287], [1, 2, 3, 2], default=3)
        steps += ((ny > 0.44) | ((x > 0.563 + line) & (y > 0.18))).astype(int)
        steps -= (x < 0.338).astype(int)
        rgb = _tones(_SCALES, steps)
        if mat == "limb":
            rgb[(np.abs(y - 0.273 + line) < 0.017) & (x > 0.548)] = (162, 111, 75)
    elif mat in ("throat", "chin", "tooth", "claw"):
        steps = np.select([ny < -0.56, ny < -0.07, ny < 0.40], [2, 3, 4], default=5)
        if mat in ("tooth", "claw"):
            steps = np.where(ny > -0.32, 5, 3)
            relief = relief * 0.17
        else:
            steps -= ((u % 6 == 0) & (x > 0.078)).astype(int)
        rgb = _tones(_SAND, steps)
    elif mat in ("skull", "cheek"):
        steps = np.select([y < 0.515, y < 0.574, y < 0.615], [4, 3, 2], default=3)
        steps += (ny > 0.26).astype(int)
        rgb = _tones(_SCALES, steps)
        if mat == "skull":
            rgb[(y < 0.501 + line) & (z > 0.887)] = (210, 176, 128)
            ridge = (y > 0.605 + line) & (x < 0.10 + line) & (z < 1.174)
            rgb[ridge] = _tones(_IRON, steps[ridge])
        else:
            rgb[y > 0.534 + line] = (35, 41, 55)
            rgb[y > 0.582 + line] = (155, 55, 38)
            rgb[y < 0.481 + 0.26 * (z - 0.677) + line] = (206, 164, 116)
    elif mat == "eyes":
        rgb = _tones(("de771b", "ffbd25", "ffe985"), np.where(y > 0.633, 0, np.where(y < 0.599, 2, 1)))
        relief = 0
    else:
        flat = {
            "mouth": (44, 17, 27),
            "socket": (19, 20, 31),
            "pupil": (16, 12, 19),
            "spark": (255, 255, 222),
            "nose": (20, 27, 36),
        }
        return np.broadcast_to(np.array(flat[mat], np.uint8), points.shape).copy()
    return np.clip(rgb + np.asarray(relief)[..., None], 0, 255).astype(np.uint8)
