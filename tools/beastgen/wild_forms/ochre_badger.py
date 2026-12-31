"""The ochre badger: a rust-coloured mantle, broad digging hands and a striped wedge of a head."""

import itertools

import numpy as np

_SIDES = ((-1, "left"), (1, "right"))


def sculpt(s):
    s.density = 54
    # Full haunches, then a shallow waist, high shoulder and narrowing neck.
    s.loft(
        "body",
        "mantle",
        [
            (0, 0.462, -0.708, 0.425, 0.322),
            (0, 0.491, -0.612, 0.712, 0.572),
            (0, 0.508, -0.432, 0.804, 0.668),
            (0, 0.497, -0.205, 0.765, 0.627),
            (0, 0.493, 0.055, 0.706, 0.593),
            (0, 0.511, 0.307, 0.783, 0.692),
            (0, 0.536, 0.462, 0.754, 0.663),
            (0, 0.537, 0.625, 0.573, 0.536),
            (0, 0.532, 0.758, 0.407, 0.348),
        ],
        cut=0.385,
    )
    # A short brush with the same droop and slight lateral swing as the tail joint.
    s.loft(
        "tail",
        "brush",
        [
            (0, 0.485, -0.574, 0.235, 0.220),
            (0.018, 0.517, -0.745, 0.286, 0.272),
            (0.046, 0.503, -0.907, 0.334, 0.292),
            (0.078, 0.425, -1.074, 0.302, 0.264),
            (0.104, 0.347, -1.183, 0.186, 0.166),
            (0.118, 0.332, -1.222, 0.092, 0.091),
        ],
        cut=0.345,
    )
    _head(s)
    for sign, side in _SIDES:
        _ear(s, sign, "ear_" + side)
        _eye(s, sign)
        _limb(s, sign, "leg_" + side + "_front", front=True)
        _limb(s, sign, "leg_" + side + "_back", front=False)


def _head(s):
    s.loft(
        "head",
        "mask",
        [
            (0, 0.560, 0.462, 0.430, 0.340),
            (0, 0.573, 0.622, 0.640, 0.471),
            (0, 0.569, 0.748, 0.655, 0.459),
            (0, 0.559, 0.824, 0.572, 0.395),
            (0, 0.533, 0.958, 0.364, 0.271),
            (0, 0.501, 1.048, 0.267, 0.207),
        ],
        cut=0.33,
    )
    # The nose bridge is a raised part of the skull, continuing the white blaze.
    s.loft(
        "head",
        "bridge",
        [
            (0, 0.707, 0.703, 0.208, 0.204),
            (0, 0.675, 0.828, 0.177, 0.180),
            (0, 0.605, 0.950, 0.135, 0.147),
            (0, 0.523, 1.115, 0.153, 0.127),
        ],
        cut=0.32,
    )
    for sign, _ in _SIDES:
        s.loft(
            "head",
            "cheek",
            [
                (sign * 0.355, 0.482, 0.513, 0.059, 0.070),
                (sign * 0.280, 0.481, 0.658, 0.211, 0.234),
                (sign * 0.247, 0.462, 0.813, 0.183, 0.193),
                (sign * 0.161, 0.461, 0.973, 0.127, 0.132),
                (sign * 0.106, 0.466, 1.048, 0.089, 0.085),
            ],
            cut=0.34,
        )
    s.loft(
        "head",
        "muzzle",
        [
            (0, 0.490, 0.885, 0.350, 0.226),
            (0, 0.484, 1.025, 0.339, 0.165),
            (0, 0.469, 1.133, 0.276, 0.117),
            (0, 0.469, 1.174, 0.211, 0.098),
        ],
        cut=0.31,
    )
    s.loft(
        "head",
        "mouth",
        [
            (0, 0.418, 0.892, 0.326, 0.104),
            (0, 0.403, 1.042, 0.331, 0.051),
            (0, 0.409, 1.155, 0.222, 0.029),
        ],
        cut=0.28,
    )
    s.loft(
        "head",
        "chin",
        [
            (0, 0.397, 0.754, 0.343, 0.136),
            (0, 0.365, 0.945, 0.319, 0.104),
            (0, 0.367, 1.081, 0.267, 0.065),
            (0, 0.383, 1.143, 0.206, 0.039),
        ],
        cut=0.28,
    )
    s.loft(
        "head",
        "nose",
        [
            (0, 0.507, 1.084, 0.159, 0.121),
            (0, 0.498, 1.161, 0.221, 0.121),
            (0, 0.489, 1.207, 0.174, 0.087),
        ],
        cut=0.36,
    )
    for sign, _ in _SIDES:
        s.loft(
            "head",
            "nostril",
            [
                (sign * 0.058, 0.483, 1.197, 0.047, 0.038),
                (sign * 0.055, 0.479, 1.211, 0.041, 0.024),
            ],
            cut=0,
            fine=True,
        )


def _ear(s, sign, bone):
    # Blunt outer rim, tilted outwards. The inner cup follows the front of the rim.
    s.loft(
        bone,
        "ear",
        [
            (sign * 0.225, 0.653, 0.613, 0.146, 0.131),
            (sign * 0.253, 0.759, 0.622, 0.207, 0.145),
            (sign * 0.278, 0.842, 0.606, 0.183, 0.111),
            (sign * 0.287, 0.882, 0.594, 0.114, 0.073),
            (sign * 0.288, 0.891, 0.589, 0.068, 0.045),
        ],
        axis=1,
        cut=0.3,
    )
    outline = [(0.211, 0.755), (0.273, 0.727), (0.332, 0.796), (0.321, 0.837), (0.272, 0.846), (0.218, 0.811)]
    s.prism(bone, "ear_in", [(sign * x, y, 0.702 - 0.38 * (y - 0.755)) for x, y in outline], (0, 0, -0.048))


def _eye(s, sign):
    # Follow the two adjoining planes of the cranium. The amber iris remains
    # visible both from the front and along the flank.
    def band(material, depth, columns, *, lit=False, fine=False):
        edges = []
        for x, bottom, top in columns:
            slope = 0.090 / 0.0485 if x < 0.182 else 0.134 / 0.104
            z = 0.958 - (x - 0.182) * slope + depth
            edges.append(((sign * x, bottom, z), (sign * x, top, z)))
        for (lo, hi), (next_lo, next_hi) in itertools.pairwise(edges):
            s.panel("head", material, [lo, next_lo, next_hi, hi], (sign, 0, 1), light=lit, fine=fine)

    band(
        "socket",
        0.005,
        [(0.146, 0.552, 0.602), (0.182, 0.533, 0.623), (0.244, 0.558, 0.656), (0.269, 0.615, 0.648)],
    )
    band(
        "eyes",
        0.010,
        [(0.160, 0.566, 0.598), (0.182, 0.548, 0.610), (0.225, 0.560, 0.632), (0.245, 0.594, 0.633)],
        lit=True,
    )
    band("pupil", 0.014, [(0.173, 0.557, 0.606), (0.182, 0.545, 0.613), (0.209, 0.557, 0.629)])
    band("spark", 0.018, [(0.182, 0.592, 0.613), (0.199, 0.599, 0.619)], fine=True, lit=True)
    s.prism(
        "head",
        "brow",
        [
            (sign * x, y, z)
            for x, y, z in [
                (0.115, 0.581, 1.003),
                (0.188, 0.617, 0.974),
                (0.284, 0.668, 0.830),
                (0.197, 0.695, 0.841),
                (0.124, 0.636, 0.963),
            ]
        ],
        (-sign * 0.041, -0.017, -0.052),
    )


def _limb(s, sign, leg, *, front):
    shin, sole = "shin_" + leg, "sole_" + leg
    hip = np.asarray(s.rig.bones[leg]["origin"])
    knee = np.asarray(s.rig.bones[shin]["origin"])
    ankle = np.asarray(s.rig.bones[sole]["origin"])

    def ring(pivot, dx, dy, dz, width, length):
        return (*(pivot + (sign * dx, dy, dz)), width, length)

    if front:
        upper = [
            ring(hip, -0.061, 0.277, -0.066, 0.182, 0.249),
            ring(hip, 0.013, 0.152, -0.038, 0.289, 0.374),
            ring(hip, 0.047, 0.003, -0.014, 0.283, 0.342),
            ring(knee, 0.002, 0.067, 0.041, 0.217, 0.288),
            ring(knee, 0, -0.061, 0.027, 0.184, 0.200),
        ]
    else:
        upper = [
            ring(hip, -0.063, 0.245, -0.009, 0.216, 0.289),
            ring(hip, 0.004, 0.132, 0.044, 0.305, 0.399),
            ring(hip, 0.030, -0.017, 0.071, 0.322, 0.407),
            ring(knee, 0.001, 0.033, -0.026, 0.263, 0.327),
            ring(knee, 0, -0.061, 0, 0.177, 0.218),
        ]
    s.loft(leg, "shoulder" if front else "haunch", upper, axis=1, cut=0.36)
    s.loft(
        shin,
        "shank",
        [
            ring(knee, 0.000, 0.082, 0.019, 0.174, 0.198),
            ring(knee, 0.008, -0.015, 0.005, 0.224 if front else 0.206, 0.219),
            ring((knee + ankle) / 2, 0.007, 0, -0.010 if front else -0.052, 0.206 if front else 0.177, 0.199),
            ring(ankle, 0.001, 0.036, -0.018, 0.184 if front else 0.157, 0.169),
            ring(ankle, 0, -0.030, 0, 0.131, 0.146),
        ],
        axis=1,
        cut=0.31,
    )
    _paw(s, sole, ankle, front)


def _paw(s, bone, ankle, front):
    x, _, z = ankle
    size = 1.10 if front else 0.84
    s.loft(
        bone,
        "paw",
        [
            (x, 0.000, z + 0.041, 0.235 * size, 0.240),
            (x, 0.061, z + 0.043, 0.284 * size, 0.262),
            (x, 0.118, z + 0.025, 0.240 * size, 0.229),
            (x, 0.164, z - 0.002, 0.157 * size, 0.152),
        ],
        axis=1,
        cut=0.30,
    )
    for digit in (-1, 0, 1):
        center = x + digit * 0.084 * size
        root = z + 0.158 - abs(digit) * 0.018
        splay = digit * 0.014 * size
        s.loft(
            bone,
            "toe",
            [
                (center, 0.074, root - 0.085, 0.098 * size, 0.120),
                (center, 0.063, root - 0.014, 0.092 * size, 0.126),
                (center + splay * 0.5, 0.051, root + 0.030, 0.076 * size, 0.085),
            ],
            cut=0.28,
            fine=True,
        )
        # Flattened nail roots and curved tips. The three longer foreclaws
        # are part of the silhouette and remain on the distant mesh.
        reach = 0.129 if front else 0.073
        s.loft(
            bone,
            "claw" if front else "hind_claw",
            [
                (center, 0.056, root - 0.019, 0.069 * size, 0.054),
                (center + splay, 0.061, root + reach * 0.29, 0.071 * size, 0.067),
                (center + 1.3 * splay, 0.040, root + reach * 0.76, 0.055 * size, 0.052),
                (center + 1.4 * splay, 0.012, root + reach, 0.034 * size, 0.021),
            ],
            cut=0.27,
        )


def _grain(u, v):
    bits = (u * 73856093) ^ (v * 19349663)
    bits = (bits ^ (bits >> 13)) * 1274126177
    return ((bits ^ (bits >> 16)) & 255) / 255 - 0.5


def paint(mat, points, normals):
    """Sample the grain in rest space so long guard hairs cross UV boundaries."""
    x, y, z = points.T
    x = np.abs(x)
    nx, ny, nz = normals.T
    # Slant downward towards the rump, fanning over the top and steepening on the legs.
    along = z + 0.24 * y
    cross = y - 0.31 * z - 0.63 * x
    if mat in ("shoulder", "haunch", "shank"):
        along = y + 0.34 * z
        cross = z - (0.49 if mat == "shoulder" else -0.5) * y - 0.29 * x
    u = np.floor(along * 47).astype(np.int64)
    v = np.floor(cross * 47).astype(np.int64)
    lock = _grain((u + (v // 4) * 3) // 8, v // 4)
    strand = _grain((u + (v % 3) * 2) // 4, v)
    edge = lock * 0.057 + strand * 0.032
    grain = np.round(lock * 4) * 5 + np.round(strand * 4) * 5
    grain += np.where((strand > 0.39) & (lock > -0.15), 10, 0)
    rgb = np.empty(points.shape, dtype=float)

    def dye(code, where=slice(None)):
        rgb[where] = list(bytes.fromhex(code))

    if mat == "mantle":
        line = 0.638 + 0.038 * np.cos((z - 0.025) * 6) + 0.195 * x + edge
        dye("675955")
        dye("918078", y > 0.382 + edge)
        dye("b5a18d", y > line - 0.177)
        dye("d5c3a8", y > line - 0.098)
        dye("815044", y > line - 0.053)
        dye("a96340", y > line - 0.031)
        dye("ab5737", y > line)
        dye("c67342", (y > line + 0.078) | ((y > line) & (x < 0.174 + edge)))
        dye("df935b", (y > line + 0.064) & (x < 0.084 + edge))
        dye("423638", (y < 0.325 + edge) | (nz > 0.66))
        dye("8c7767", (y < 0.251 + edge) & (x < 0.175 + edge))
        grain += np.where((strand > 0.28) & (y > line - 0.08), 12, 0)
    elif mat in ("shoulder", "haunch"):
        sweep = y - (0.61 if mat == "shoulder" else -0.54) * (z - (0.428 if mat == "shoulder" else -0.440))
        dye("3d3436")
        dye("594a46", sweep > 0.295 + edge)
        dye("806d64", sweep > 0.413 + edge)
        dye("a89483", sweep > 0.476 + edge)
        dye("ccbaa1", sweep > 0.579 + edge)
        dye("7d5949", y > 0.605 + edge)
        dye("9d5337", y > 0.649 + edge)
    elif mat == "brush":
        dye("3e3335")
        dye("5e4d48", ny > -0.4)
        dye("927969", ny > 0.44)
        dye("b99471", (ny > 0.61) & (z > -0.97 + edge))
        dye("392f32", z < -1.015 + edge + 0.22 * (y - 0.31))
        dye("27242b", z < -1.126 + edge)
    elif mat in ("mask", "bridge"):
        stripe = 0.090 + 0.197 * (0.94 - z) + 0.16 * (y - 0.655) + edge * 0.39
        dye("29242a")
        dye("413637", y > 0.660 + edge - 0.39 * (z - 0.85))
        dye("171720", (x > stripe + 0.030) & (y < 0.630 + edge))
        dye("cec0aa", (x < stripe) | (y < 0.473 + edge * 0.34))
        dye("f5e9cf", (x < stripe - 0.023) & (y > 0.520))
        dye("fff6dc", (x < stripe - 0.058) & (y > 0.573))
        dye("9f8b79", (z < 0.647 + edge) & (x < stripe))
        dye("59463d", z < 0.560 + edge)
        dye("e2d3b9", (z > 1.002) & (x < 0.077))
        if mat == "bridge":
            dye("e2d3b9", x > 0.052 + edge * 0.5)
    elif mat in ("cheek", "muzzle", "chin"):
        dye("eadac0")
        dye("fff2d8", y > 0.450 + edge * 0.56)
        dye("bda992", y < 0.416 + edge)
        if mat == "cheek":
            dye("b49d84", (z < 0.717 + edge) & (y < 0.476 + edge))
            dye("8d735f", z < 0.575 + edge)
            dye("a38d7b", (y < 0.423 + edge * 0.5) & (z < 0.936))
        if mat == "muzzle":
            dye("6d574b", (np.abs(nx) > 0.52) & (z > 1.048) & (y < 0.500) & (strand > 0.34))
            dye("514039", (x < 0.014) & (z > 1.15))
        grain *= 0.55
    elif mat == "ear":
        dye("30272a")
        dye("5a4740", (ny > 0.43) | (nz < -0.54))
        dye("d6bfa4", y > 0.836 + edge * 0.4)
        dye("fff0cf", y > 0.863 + edge * 0.28)
    elif mat == "ear_in":
        dye("4a3130")
        dye("986353", y < 0.807 + edge * 0.38)
        dye("d5ad88", y < 0.766 + edge * 0.55)
    elif mat == "brow":
        dye("201e24")
        dye("49403d", ny > 0.18)
        dye("7e6755", (ny > 0.34) & (x > 0.182 + edge))
        grain *= 0.4
    elif mat == "nose":
        dye("242027")
        dye("3e3738", ny > 0.2)
        dye("5f5350", (ny > 0.71) & (x < 0.069))
        grain *= 0.13
    elif mat in ("mouth", "nostril", "socket", "pupil", "eyes", "spark"):
        dye("0e0d15")
        if mat == "eyes":
            dye("ffbb48")
            dye("d16c20", y > 0.585 + 0.29 * (x - 0.186))
        if mat == "spark":
            dye("fffce5")
        grain *= 0
    elif mat in ("shank", "paw", "toe"):
        dye("3b3031")
        dye("51403b", (y > 0.166 + edge) | (ny > 0.52))
        dye("71554a", (y > 0.223 + edge) & (nz > 0.15))
        dye("29242b", y < 0.042)
        if mat == "toe":
            dye("73534a", ny > 0.56)
            dye("30272a", nz > 0.55)
        grain *= 0.64
    elif mat in ("claw", "hind_claw"):
        front = mat == "claw"
        dye("76251d" if front else "61443b")
        dye("c94323" if front else "896855", ny > -0.16)
        dye("ed6829" if front else "b8906f", ny > 0.52)
        dye("ffad58" if front else "d5b68e", (ny > 0.58) & (nz > 0.44))
        if front:
            dye("993120", z < 0.660 - 0.15 * np.abs(x - 0.337))
            dye("ff9a4a", (ny > 0.83) & (z > 0.680))
        grain *= 0.23
    else:
        raise KeyError(mat)
    return np.clip(rgb + grain[:, None], 0, 255).astype(np.uint8)
