"""钻冰獭。短绒的色带沿脊背过渡到水尾，腹毛延伸到两侧须垫。"""

import itertools

import numpy as np

_SIDES = ((-1, "left"), (1, "right"))


def sculpt(s):
    s.density = 92
    s.loft(
        "body",
        "coat",
        [
            (0, 0.353, -0.793, 0.294, 0.253),
            (0, 0.359, -0.710, 0.418, 0.353),
            (0, 0.369, -0.633, 0.493, 0.417),
            (0, 0.383, -0.481, 0.553, 0.463),
            (0, 0.380, -0.285, 0.542, 0.476),
            (0, 0.378, -0.042, 0.499, 0.447),
            (0, 0.375, 0.192, 0.493, 0.427),
            (0, 0.383, 0.389, 0.504, 0.433),
            (0, 0.404, 0.548, 0.455, 0.434),
            (0, 0.432, 0.685, 0.379, 0.372),
            (0, 0.450, 0.748, 0.311, 0.285),
        ],
        cut=0.38,
    )
    # The nape rides inside the shoulder; the bib turns with the head.
    s.loft(
        "head",
        "bib",
        [
            (0, 0.350, 0.394, 0.319, 0.295),
            (0, 0.357, 0.565, 0.398, 0.342),
            (0, 0.395, 0.712, 0.421, 0.290),
            (0, 0.427, 0.862, 0.405, 0.232),
            (0, 0.425, 0.974, 0.309, 0.159),
        ],
        cut=0.36,
    )
    s.loft(
        "head",
        "crown",
        [
            (0, 0.483, 0.468, 0.333, 0.247),
            (0, 0.484, 0.581, 0.430, 0.361),
            (0, 0.499, 0.711, 0.521, 0.435),
            (0, 0.502, 0.801, 0.560, 0.447),
            (0, 0.504, 0.860, 0.546, 0.427),
            (0, 0.502, 0.994, 0.278, 0.350),
            (0, 0.494, 1.038, 0.191, 0.203),
        ],
        cut=0.36,
    )
    _muzzle(s)
    for side, name in _SIDES:
        _face(s, side, "ear_" + name)
        _leg(s, side, "leg_" + name + "_front", hind=False)
        _leg(s, side, "leg_" + name + "_back", hind=True)

    # Each end of the joint surrounds the moving centre at (.066, .226, -1.152).
    # Short bevels keep the top of the tail continuous through both paddle arcs.
    s.loft(
        "tail",
        "tail",
        [
            (0.000, 0.364, -0.568, 0.337, 0.270),
            (0.003, 0.350, -0.727, 0.400, 0.311),
            (0.016, 0.314, -0.863, 0.371, 0.235),
            (0.039, 0.258, -1.019, 0.333, 0.178),
            (0.064, 0.229, -1.148, 0.305, 0.146),
            (0.074, 0.227, -1.196, 0.266, 0.112),
        ],
        cut=0.36,
    )
    s.loft(
        "tailtip",
        "tail",
        [
            (0.057, 0.231, -1.104, 0.252, 0.111),
            (0.068, 0.226, -1.159, 0.300, 0.143),
            (0.101, 0.205, -1.315, 0.286, 0.128),
            (0.152, 0.196, -1.479, 0.232, 0.110),
            (0.196, 0.205, -1.622, 0.150, 0.085),
            (0.209, 0.217, -1.689, 0.083, 0.062),
            (0.212, 0.222, -1.710, 0.039, 0.035),
        ],
        cut=0.34,
    )


def _muzzle(s):
    s.loft(
        "head",
        "chin",
        [
            (0, 0.374, 0.830, 0.319, 0.143),
            (0, 0.359, 0.983, 0.286, 0.113),
            (0, 0.366, 1.070, 0.224, 0.090),
            (0, 0.381, 1.095, 0.160, 0.059),
        ],
        cut=0.36,
    )
    s.loft(
        "head",
        "lip",
        [
            (0, 0.407, 0.988, 0.300, 0.066),
            (0, 0.399, 1.061, 0.268, 0.038),
            (0, 0.396, 1.109, 0.187, 0.022),
        ],
        cut=0.31,
    )
    for a, _ in _SIDES:
        s.loft(
            "head",
            "cheek",
            [
                (a * 0.179, 0.433, 0.739, 0.145, 0.158),
                (a * 0.198, 0.419, 0.843, 0.179, 0.172),
                (a * 0.173, 0.426, 0.926, 0.174, 0.147),
                (a * 0.125, 0.445, 1.026, 0.171, 0.157),
            ],
            cut=0.38,
        )
        s.loft(
            "head",
            "pad",
            [
                (a * 0.105, 0.458, 0.956, 0.189, 0.129),
                (a * 0.098, 0.454, 1.031, 0.213, 0.162),
                (a * 0.082, 0.454, 1.094, 0.171, 0.135),
                (a * 0.067, 0.457, 1.116, 0.132, 0.110),
            ],
            cut=0.38,
        )
        for lift in (-1, 0, 1):
            reach = 0.406 - abs(lift) * 0.026
            s.loft(
                "head",
                "whisker",
                [
                    (a * 0.123, 0.450 + 0.022 * lift, 1.103, 0.016, 0.018),
                    (a * 0.221, 0.445 + 0.036 * lift, 1.113, 0.012, 0.013),
                    (a * 0.318, 0.442 + 0.055 * lift, 1.080, 0.009, 0.010),
                    (a * reach, 0.434 + 0.077 * lift, 1.031 - 0.007 * lift, 0.005, 0.006),
                ],
                axis=0,
                cut=0,
            )
    s.loft(
        "head",
        "nose",
        [
            (0, 0.518, 1.031, 0.136, 0.088),
            (0, 0.518, 1.100, 0.162, 0.089),
            (0, 0.513, 1.135, 0.142, 0.072),
            (0, 0.508, 1.144, 0.106, 0.052),
        ],
        cut=0.37,
    )
    for a, _ in _SIDES:
        s.loft(
            "head",
            "lip",
            [
                (a * 0.047, 0.513, 1.129, 0.040, 0.031),
                (a * 0.046, 0.510, 1.146, 0.031, 0.020),
            ],
            cut=0.3,
            fine=True,
        )


def _face(s, a, ear):
    s.loft(
        ear,
        "ear",
        [
            (a * 0.214, 0.643, 0.673, 0.108, 0.116),
            (a * 0.237, 0.678, 0.711, 0.157, 0.168),
            (a * 0.248, 0.687, 0.755, 0.155, 0.156),
            (a * 0.231, 0.682, 0.778, 0.127, 0.131),
        ],
        cut=0.49,
    )
    rim = [
        (0.206, 0.659),
        (0.203, 0.705),
        (0.228, 0.734),
        (0.265, 0.734),
        (0.293, 0.707),
        (0.293, 0.673),
        (0.268, 0.645),
        (0.231, 0.642),
    ]
    s.prism(ear, "ear_in", [(a * x, y, 0.794 - 0.28 * (x - 0.25)) for x, y in rim], (-a * 0.012, 0, -0.032))

    # The two tapered skull rings form a plane |x| + z = 1.133.
    # Fold the eye into this plane so both frontal and profile views read.
    def patch(mat, columns, depth, *, light=False, fine=False):
        edges = []
        for x, bottom, top in columns:
            z = 1.133 - x + depth
            edges.append(((a * x, bottom, z), (a * x, top, z)))
        for (p, q), (r, t) in itertools.pairwise(edges):
            s.panel("head", mat, [p, r, t, q], (a, 0, 1), light=light, fine=fine)

    patch(
        "socket",
        [(0.139, 0.536, 0.577), (0.161, 0.506, 0.610), (0.212, 0.512, 0.618), (0.237, 0.548, 0.581)],
        0.003,
    )
    patch(
        "eyes",
        [(0.146, 0.542, 0.576), (0.166, 0.514, 0.600), (0.207, 0.519, 0.603), (0.226, 0.545, 0.582)],
        0.006,
        light=True,
    )
    patch(
        "pupil", [(0.151, 0.540, 0.579), (0.166, 0.523, 0.602), (0.196, 0.525, 0.601), (0.207, 0.542, 0.581)], 0.009
    )
    patch("spark", [(0.160, 0.564, 0.590), (0.179, 0.564, 0.590)], 0.012, light=True)
    patch("spark", [(0.194, 0.541, 0.552), (0.201, 0.541, 0.552)], 0.012, fine=True)
    patch(
        "brow", [(0.148, 0.611, 0.619), (0.174, 0.617, 0.629), (0.201, 0.620, 0.631), (0.221, 0.616, 0.621)], 0.011
    )


def _leg(s, a, leg, *, hind):
    shin = "shin_" + leg
    foot = "sole_" + leg
    hip, knee, ankle = (s.rig.bones[b]["origin"] for b in (leg, shin, foot))

    def ring(p, dx, dy, dz, width, depth):
        return (p[0] + a * dx, p[1] + dy, p[2] + dz, width, depth)

    if hind:
        upper = [
            ring(hip, -0.052, 0.185, -0.014, 0.136, 0.210),
            ring(hip, 0.002, 0.100, 0.001, 0.198, 0.293),
            ring(hip, 0.023, 0.002, 0.021, 0.209, 0.301),
            ring(knee, 0.003, 0.047, -0.025, 0.172, 0.231),
            ring(knee, 0.000, -0.044, 0.000, 0.131, 0.149),
        ]
    else:
        upper = [
            ring(hip, -0.053, 0.162, -0.061, 0.120, 0.159),
            ring(hip, 0.001, 0.085, -0.031, 0.154, 0.229),
            ring(hip, 0.017, 0.003, -0.014, 0.172, 0.224),
            ring(knee, 0.001, 0.051, 0.029, 0.154, 0.183),
            ring(knee, 0.000, -0.039, 0.000, 0.130, 0.139),
        ]
    s.loft(leg, "limb", upper, axis=1, cut=0.35)
    s.loft(
        shin,
        "cuff",
        [
            ring(knee, -0.004, 0.050, 0.000, 0.115, 0.125),
            ring(knee, 0.006, -0.008, 0.000, 0.136, 0.146),
            ring(ankle, 0.009, 0.062, -0.024 if not hind else 0.008, 0.107, 0.118),
            ring(ankle, 0.000, -0.017, 0.000, 0.092, 0.090),
        ],
        axis=1,
        cut=0.32,
    )
    x, _, z = ankle
    spread = 1.12 if hind else 1.0
    s.loft(
        foot,
        "foot",
        [
            (x, 0.044, z - 0.061, 0.091, 0.071),
            (x, 0.054, z - 0.008, 0.136, 0.106),
            (x, 0.043, z + 0.061, 0.168 * spread, 0.084),
            (x, 0.027, z + 0.125 * spread, 0.180 * spread, 0.050),
            (x, 0.022, z + 0.143 * spread, 0.132 * spread, 0.038),
        ],
        cut=0.33,
    )
    # Each web lies below the toe ridges and stays attached to the same sole.
    last = None
    for i in range(-2, 3):
        toe = 0.021 * i * spread
        reach = (0.180 - 0.010 * abs(i) - 0.004 * i * i) * spread
        s.loft(
            foot,
            ["toe", "nail"],
            [
                (x + toe, 0.044, z + 0.067, 0.036, 0.046),
                (x + 1.85 * toe, 0.026, z + reach - 0.024, 0.033, 0.046),
                (x + 2 * toe, 0.017, z + reach, 0.021, 0.029),
            ],
            cut=0.27,
            fine=True,
        )
        start = (x + 1.3 * toe, 0.034, z + 0.090)
        end = (x + 1.87 * toe, 0.034, z + reach - 0.016)
        if last is not None:
            s.prism(foot, "web", [*last, end, start], (0, -0.022, 0), fine=True)
        last = start, end


_LAKE = ("1b2938", "2d465a", "3b596e", "527184", "6d8f9c", "88a9b2", "b1c9c9", "d4e2da")
_CREAM = ("a9a69a", "c8c2ae", "e1dbc7", "f6efd8", "fff8e7")


def _palette(codes):
    return np.array([list(bytes.fromhex(code)) for code in codes], dtype=float)


def _grain(u, v):
    n = (u * 19349663) ^ (v * 73856093)
    n = (n ^ (n >> 13)) * 1274126177
    return ((n ^ (n >> 16)) & 255) / 255.0


def paint(mat, points, normals):
    blues = _palette(_LAKE)
    cream = _palette(_CREAM)
    x, y, z = points.T
    x = np.abs(x)
    ny = normals[:, 1]
    # Offset short, overlapping locks in the direction of the pelt. Texture
    # bands follow the animal across loft segments, including the movable tail.
    u = np.floor((z + 0.41 * x) * 65).astype(int)
    v = np.floor((y - 0.46 * x - 0.10 * z) * 78).astype(int)
    lock = _grain((u + v // 3 * 3) // 6, v // 3)
    barb = _grain((u + v // 2) // 3, v // 2)
    edge = (lock - 0.5) * 0.041 + (barb - 0.5) * 0.020
    value = np.floor((lock - 0.5) * 4) * 4 + np.floor((barb - 0.5) * 3) * 3
    value += np.where(_grain(u // 2, v) > 0.85, 6, 0)
    rgb = np.empty(points.shape, dtype=float)

    if mat in ("coat", "limb"):
        high = 0.435 + 0.033 * np.cos(7 * z + 2.6) - 0.19 * x + edge
        rgb[:] = blues[4]
        rgb[y > high] = blues[3]
        rgb[y > high + 0.087] = blues[2]
        rgb[y > high + 0.146] = blues[1]
        # Narrow guard-hair highlights split over the hips and shoulders.
        line = 0.111 + 0.047 * np.cos(6.7 * z + 2.5) + edge
        stripe = (ny > 0.43) & (np.abs(x - line) < 0.027) & (lock > 0.16)
        rgb[stripe] = blues[2]
        rgb[stripe & (np.abs(x - line) < 0.013) & (barb > 0.40)] = blues[3]
        if mat == "coat":
            # Broken ice-blue crescents along the flanks, swept towards the hip.
            for start, width, bottom in ((0.361, 0.293, 0.394), (0.198, 0.282, 0.353), (0.022, 0.202, 0.329)):
                t = (start - z) / width
                inside = (0 < t) & (t < 1) & (x > 0.198)
                arc = bottom + 0.074 * t * t + 0.47 * edge
                ribbon = inside & (np.abs(y - arc) < 0.022 - 0.052 * (t - 0.5) ** 2)
                rgb[ribbon] = blues[5]
                rgb[ribbon & (y > arc) & (lock > 0.38)] = blues[6]
            belly = 0.260 + 0.031 * np.cos(5.6 * z - 2.6) + 0.08 * z + edge
            rgb[y < belly + 0.052] = blues[5]
            rgb[y < belly + 0.022] = blues[6]
            rgb[y < belly] = cream[1]
            rgb[(y < belly) & (z > 0.27)] = cream[2]
            turn = -0.58 + 0.45 * (y - 0.23) + edge
            rgb[(z < turn + 0.022) & (y < 0.313)] = blues[3]
            rgb[(z < turn - 0.022) & (y < 0.309)] = blues[2]
        else:
            rgb[y < 0.316 + edge] = blues[3]
            rgb[y < 0.249 + edge] = blues[2]
            rgb[y < 0.195 + edge] = blues[1]
    elif mat == "tail":
        offset = np.interp(
            z, [-1.71, -1.62, -1.48, -1.31, -1.15, -0.86, -0.57], [0.212, 0.196, 0.152, 0.101, 0.065, 0.016, 0]
        )
        d = np.abs(points[:, 0] - offset)
        rgb[:] = blues[2]
        rgb[(ny > 0.45) & (d < 0.063 + 0.5 * edge)] = blues[1]
        rgb[(ny > 0.4) & (d > 0.096 + edge)] = blues[3]
        rgb[(ny < -0.45) | (z < -1.55 + edge)] = blues[1]
        rgb[z < -1.65 + 0.4 * edge] = blues[0]
    elif mat in ("crown", "ear"):
        line = 0.508 - 0.31 * (0.88 - z) + edge * 0.6
        rgb[:] = blues[3]
        rgb[y > 0.634 + edge] = blues[2]
        rgb[y > 0.690 + edge] = blues[1]
        rgb[x < 0.096 + edge - 0.17 * (0.851 - z)] = blues[3]
        rgb[(x < 0.051 + edge * 0.6) & (z > 0.803)] = blues[4]
        rgb[y < line + 0.014] = blues[5]
        rgb[y < line - 0.036] = cream[2]
        if mat == "ear":
            rgb[:] = blues[1]
            rgb[(y > 0.729 + 0.3 * edge) | (x > 0.298)] = blues[4]
    elif mat in ("cheek", "pad", "chin", "bib"):
        rgb[:] = cream[2]
        rgb[y < 0.307 + edge] = cream[1]
        rgb[(x < 0.151 + edge) & (ny > -0.8)] = cream[3]
        if mat == "cheek":
            rgb[z < 0.844 + edge] = cream[1]
            rgb[y > 0.451 + 0.36 * (z - 0.821) + 0.5 * edge] = blues[6]
        if mat == "pad":
            rgb[y > 0.445 + 0.6 * edge] = cream[4]
            for px, py in ((0.085, 0.455), (0.112, 0.470), (0.106, 0.430), (0.147, 0.446)):
                rgb[(np.abs(x - px) < 0.008) & (np.abs(y - py) < 0.008)] = cream[0]
        value *= 0.67
    elif mat in ("cuff", "toe", "foot", "nail", "web"):
        rgb[:] = blues[1]
        rgb[y > 0.152 + edge] = blues[2]
        rgb[(y < 0.084 + edge) & (ny < 0.45)] = blues[0]
        if mat == "toe":
            rgb[ny > 0.46] = blues[3]
        if mat == "nail":
            rgb[:] = blues[5]
            rgb[ny < 0.1] = blues[2]
        if mat == "web":
            rgb[:] = blues[2]
            rgb[ny > 0.5] = blues[4]
    else:
        fixed = {
            "lip": (15, 23, 31),
            "nose": (30, 43, 55),
            "whisker": (246, 238, 207),
            "ear_in": (118, 93, 94),
            "brow": blues[6],
            "socket": (20, 32, 42),
            "eyes": (237, 150, 49),
            "pupil": (13, 21, 28),
            "spark": (255, 255, 242),
        }
        rgb[:] = fixed[mat]
        value *= 0.12
        if mat == "eyes":
            rgb[y < 0.553] = (255, 206, 97)
        elif mat == "nose":
            rgb[ny > 0.4] = (69, 89, 104)
            rgb[(ny > 0.8) & (z > 1.085)] = (99, 123, 138)
        elif mat == "ear_in":
            rgb[y < 0.695] = (187, 146, 130)
        elif mat == "whisker":
            rgb[x < 0.183] = cream[0]
    return np.clip(rgb + value[:, None], 0, 255).astype(np.uint8)
