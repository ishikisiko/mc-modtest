"""伏瀑甲鲵：扁吻、珊瑚红外鳃与层瀑石海的水磨背甲。"""

import itertools

import numpy as np


def sculpt(s):
    s.density = 45
    s.loft(
        "body",
        "skin",
        [
            (0, 0.367, -0.831, 0.462, 0.335),
            (0, 0.385, -0.645, 0.761, 0.452),
            (0, 0.406, -0.456, 0.874, 0.509),
            (0, 0.401, -0.206, 0.836, 0.540),
            (0, 0.402, 0.106, 0.917, 0.568),
            (0, 0.416, 0.357, 0.971, 0.541),
            (0, 0.406, 0.553, 0.842, 0.488),
            (0, 0.399, 0.715, 0.689, 0.394),
        ],
        cut=0.38,
    )
    # Each shield arches across the ribs and curls down over the flanks.
    for z, height, span, depth in (
        (0.409, 0.813, 0.482, 0.389),
        (0.126, 0.803, 0.489, 0.411),
        (-0.165, 0.773, 0.452, 0.406),
        (-0.443, 0.722, 0.448, 0.383),
        (-0.681, 0.643, 0.341, 0.306),
    ):
        _shield(s, "body", z, height, span, depth)
    _tail(s)
    _head(s)
    for sign, side in ((-1, "left"), (1, "right")):
        _eye(s, sign)
        _gills(s, sign, "gillsl" if sign < 0 else "gillsr")
        for row in ("front", "back"):
            _leg(s, sign, f"leg_{side}_{row}")


def _shield(s, bone, z, height, span, depth):
    # The centre projects further caudally than the scalloped side edges.
    profile = (
        (0, 0.00, -0.11, 0.158, 1.0),
        (0.56, 0.038, 0.016, 0.166, 0.97),
        (0.85, 0.116, 0.070, 0.155, 0.88),
        (1, 0.218, -0.022, 0.086, 0.54),
    )
    rows = [
        (u * span, height - drop - thick * 0.5, z + shift * depth, thick, length * depth)
        for u, drop, shift, thick, length in profile
    ]
    left = [(-x, *section) for x, *section in reversed(rows[1:])]
    s.loft(bone, "shield", left + rows, axis=0, cut=0.32)


def _tail(s):
    # Both muscle and membrane overlap at the hinge; only the distal half
    # flares into a thin edged paddle, so it can swing clear of the hind feet.
    s.loft(
        "tail",
        "tail",
        [
            (0, 0.375, -0.564, 0.535, 0.342),
            (0.016, 0.369, -0.778, 0.626, 0.425),
            (0.037, 0.361, -0.962, 0.479, 0.353),
            (0.065, 0.359, -1.116, 0.357, 0.296),
            (0.083, 0.356, -1.226, 0.227, 0.217),
        ],
        cut=0.39,
    )
    s.loft(
        "tailtip",
        "tail",
        [
            (0.047, 0.365, -0.998, 0.265, 0.239),
            (0.063, 0.354, -1.120, 0.361, 0.283),
            (0.093, 0.340, -1.313, 0.294, 0.245),
            (0.162, 0.315, -1.524, 0.190, 0.194),
            (0.223, 0.307, -1.702, 0.110, 0.119),
            (0.246, 0.348, -1.906, 0.040, 0.056),
        ],
        cut=0.35,
    )
    s.loft(
        "tail",
        "fin",
        [
            (0.005, 0.411, -0.722, 0.145, 0.387),
            (0.035, 0.398, -0.927, 0.131, 0.505),
            (0.061, 0.382, -1.101, 0.107, 0.507),
            (0.074, 0.371, -1.161, 0.076, 0.433),
        ],
        cut=0.33,
    )
    s.loft(
        "tailtip",
        "fin",
        [
            (0.054, 0.386, -1.049, 0.078, 0.437),
            (0.065, 0.381, -1.111, 0.109, 0.506),
            (0.106, 0.378, -1.353, 0.093, 0.581),
            (0.171, 0.351, -1.558, 0.077, 0.548),
            (0.223, 0.339, -1.742, 0.066, 0.414),
            (0.248, 0.365, -1.908, 0.050, 0.234),
            (0.238, 0.414, -2.044, 0.021, 0.046),
        ],
        cut=0.34,
    )


def _head(s):
    s.loft(
        "head",
        "skull",
        [
            (0, 0.425, 0.398, 0.649, 0.387),
            (0, 0.436, 0.562, 0.998, 0.478),
            (0, 0.452, 0.746, 1.122, 0.416),
            (0, 0.470, 0.909, 1.079, 0.322),
            (0, 0.463, 1.017, 0.976, 0.304),
            (0, 0.437, 1.128, 0.742, 0.251),
            (0, 0.409, 1.186, 0.502, 0.194),
        ],
        cut=0.37,
    )
    _shield(s, "head", 0.766, 0.755, 0.503, 0.418)
    # The mouth lining follows the lower jaw, stopping short of the chin rim.
    s.loft(
        "jaw",
        "chin",
        [
            (0, 0.280, 0.532, 0.751, 0.187),
            (0, 0.255, 0.736, 1.014, 0.193),
            (0, 0.231, 0.923, 1.019, 0.172),
            (0, 0.219, 1.018, 0.929, 0.153),
            (0, 0.222, 1.122, 0.699, 0.128),
            (0, 0.232, 1.177, 0.489, 0.103),
        ],
        cut=0.39,
    )
    s.loft(
        "jaw",
        "mouth",
        [
            (0, 0.303, 0.680, 0.952, 0.090),
            (0, 0.306, 0.913, 1.027, 0.077),
            (0, 0.301, 1.016, 0.940, 0.066),
            (0, 0.296, 1.124, 0.715, 0.061),
            (0, 0.297, 1.182, 0.482, 0.052),
        ],
        cut=0.24,
    )
    s.loft(
        "jaw",
        "tongue",
        [
            (0, 0.319, 0.736, 0.594, 0.065),
            (0, 0.319, 0.981, 0.611, 0.062),
            (0, 0.312, 1.124, 0.341, 0.043),
        ],
        cut=0.36,
        fine=True,
    )
    for sign in (-1, 1):
        s.loft(
            "head",
            "nose",
            [
                (sign * 0.167, 0.510, 1.143, 0.093, 0.066),
                (sign * 0.175, 0.497, 1.178, 0.079, 0.044),
                (sign * 0.179, 0.494, 1.196, 0.050, 0.026),
            ],
            cut=0.31,
            fine=True,
        )
        for x, z in ((0.240, 1.147), (0.311, 1.107), (0.388, 1.052)):
            s.loft(
                "head",
                "ivory",
                [
                    (sign * x, 0.329, z, 0.046, 0.043),
                    (sign * x, 0.272, z - 0.009, 0.019, 0.017),
                ],
                axis=1,
                cut=0,
                fine=True,
            )


def _eye(s, sign):
    # Wrap the amber iris around the slanted corner of the snout.
    def plane(x):
        return 1.165 - 0.72 * (x - 0.338) - 0.71 * max(x - 0.444, 0)

    # Keep the skin under the iris on the same two planes as the eyelids.
    s.loft(
        "head",
        "temple",
        [
            (sign * x, 0.513, plane(x) - 0.089, height, 0.168)
            for x, height in ((0.319, 0.108), (0.374, 0.196), (0.444, 0.203), (0.552, 0.131))
        ],
        axis=0,
        cut=0,
    )

    def patch(mat, columns, lift, light=False):
        edges = []
        for x, low, high in columns:
            z = plane(x) + lift
            edges.append(((sign * x, low, z), (sign * x, high, z)))
        for (a, b), (c, d) in itertools.pairwise(edges):
            s.panel("head", mat, [a, c, d, b], (sign, 0, 1), light=light)

    patch(
        "socket",
        [
            (0.320, 0.487, 0.540),
            (0.365, 0.429, 0.582),
            (0.444, 0.423, 0.601),
            (0.500, 0.448, 0.599),
            (0.551, 0.485, 0.564),
        ],
        0,
    )
    patch(
        "eyes",
        [
            (0.340, 0.481, 0.533),
            (0.380, 0.454, 0.563),
            (0.444, 0.448, 0.582),
            (0.484, 0.465, 0.577),
            (0.523, 0.494, 0.558),
        ],
        0.004,
        light=True,
    )
    patch(
        "pupil", [(0.384, 0.488, 0.539), (0.403, 0.471, 0.573), (0.444, 0.471, 0.577), (0.462, 0.488, 0.551)], 0.009
    )
    patch("spark", [(0.391, 0.526, 0.557), (0.418, 0.526, 0.557)], 0.014, light=True)
    s.loft(
        "head",
        "brow",
        [
            (sign * 0.402, 0.594, 0.738, 0.234, 0.180),
            (sign * 0.466, 0.634, 0.913, 0.220, 0.145),
            (sign * 0.433, 0.624, 1.035, 0.201, 0.108),
            (sign * 0.358, 0.577, 1.156, 0.101, 0.067),
        ],
        cut=0.31,
    )


def _gills(s, sign, bone):
    # Separate the three branches both vertically and in plan. Each pair of
    # barbules is swept towards its branch tip, like a fern seen in current.
    for index, tip in enumerate(((0.859, 0.982, 0.294), (1.011, 0.782, 0.145), (0.965, 0.524, -0.046))):
        root = np.array([0.421, 0.556 - index * 0.069, 0.608 - index * 0.036])
        delta = np.array(tip) - root
        bend = np.array([0.040, -0.018, 0.018])

        def spine(t, root=root, delta=delta, bend=bend):
            return root + t * delta + 4 * t * (1 - t) * bend

        def row(point, height, depth):
            x, y, z = point
            return sign * x, y, z, height, depth

        s.loft(
            bone,
            ["artery", "artery", "gill", "coral"],
            [
                row(spine(0), 0.150, 0.144),
                row(spine(0.38), 0.112, 0.104),
                row(spine(0.67), 0.085, 0.081),
                row(spine(0.86), 0.068, 0.055),
                row(spine(1), 0.023, 0.024),
            ],
            axis=0,
            cut=0.29,
        )
        for side in (-1, 1):
            spread = np.array([-0.43 + index * 0.20, 0.78, 0.47]) * side
            for i, t in enumerate((0.244, 0.404, 0.563, 0.720)):
                length = (0.103, 0.137, 0.124, 0.094)[i]
                end = spine(t + 0.198) + length * spread
                start = spine(t)
                # Slice a barb across its broadest projected direction. Thin
                # sections parallel to a steep branch vanish in a frontal view.
                axis = int(np.argmax(np.abs(end - start)))
                s.loft(
                    bone,
                    "barb",
                    [
                        row(start, 0.068, 0.067),
                        row(end, 0.018, 0.024),
                    ],
                    axis=axis,
                    cut=0,
                    fine=i != 1,
                    cap=(False, True),
                )


def _leg(s, sign, name):
    shin = "shin_" + name
    sole = "sole_" + name
    hip, knee, ankle = (np.array(s.rig.bones[b]["origin"]) for b in (name, shin, sole))
    shoulder = hip + (knee - hip) * 0.48
    shoulder[1] += 0.024
    s.loft(
        name,
        "limb",
        [
            (*hip, 0.241, 0.274),
            (*shoulder, 0.244, 0.255),
            (*knee, 0.183, 0.209),
            (knee[0] + sign * 0.068, knee[1] - 0.026, knee[2], 0.119, 0.129),
        ],
        axis=0,
        cut=0.35,
    )
    elbow = knee + (ankle - knee) * 0.49
    elbow[0] += sign * 0.027
    s.loft(
        shin,
        "limb",
        [
            (knee[0], knee[1] + 0.047, knee[2], 0.143, 0.145),
            (*knee, 0.199, 0.181),
            (*elbow, 0.174, 0.169),
            (*ankle, 0.126, 0.133),
        ],
        axis=1,
        cut=0.35,
    )
    x, _, z = ankle
    s.loft(
        sole,
        "foot",
        [
            (x - sign * 0.031, 0.066, z - 0.095, 0.124, 0.092),
            (x, 0.064, z, 0.203, 0.128),
            (x + sign * 0.032, 0.043, z + 0.092, 0.242, 0.085),
            (x + sign * 0.052, 0.032, z + 0.135, 0.167, 0.060),
        ],
        cut=0.39,
    )
    for i, length in enumerate((0.093, 0.150, 0.145, 0.079)):
        offset = i - 1.5
        base = x + sign * (0.032 + offset * 0.058)
        end = x + sign * (0.068 + offset * 0.103)
        s.loft(
            sole,
            ["foot", "pad"],
            [
                (base, 0.042, z + 0.070, 0.061, 0.064),
                (end, 0.026, z + 0.063 + length, 0.050, 0.051),
                (end + sign * 0.009, 0.020, z + 0.111 + length, 0.042, 0.039),
            ],
            cut=0,
            fine=i == 0,
            cap=(False, True),
        )


# Consecutive steps of wet slate, water-worn calcite, red gill and oral tissue.
_COLORS = (
    "0a1421",
    "102632",
    "193b49",
    "25515c",
    "346b70",
    "488c8a",
    "72b5aa",
    "a5dacc",
    "364955",
    "556c74",
    "748c8b",
    "95a99e",
    "b5c5b2",
    "d7dcc2",
    "f4f1d4",
    "faffed",
    "511f34",
    "83273b",
    "b73746",
    "da4645",
    "f46551",
    "ff9064",
    "ffb684",
    "ffe6ab",
    "130f1d",
    "351b2d",
    "733042",
    "ae4f58",
    "d48871",
    "df772c",
    "ffb330",
    "ffdf74",
)


def _grain(u, v):
    a = (u * 19349663) ^ (v * 73856093)
    a = (a ^ (a >> 13)) * 1274126177
    return ((a ^ (a >> 16)) & 255) / 255.0


def paint(mat, points, normals):
    codes = _COLORS
    palette = np.array([tuple(bytes.fromhex(c)) for c in codes], float)
    x, y, z = points.T
    x = np.abs(x)
    _, ny, nz = normals.T
    # Stagger the crescents of adjacent scale rows. Shared coordinates keep
    # the low, broken lateral stripe continuous through the tail hinge.
    u = np.floor(42 * (z + 0.55 * x)).astype(int)
    v = np.floor(42 * (y - 0.33 * x - 0.081 * z)).astype(int)
    row = v // 4
    cell = (u + 3 * row) // 6
    edge = np.abs((u + 3 * row) % 6 - 2.5)
    crescent = (v + (edge > 1) + (edge > 2)) % 4
    scales = _grain(cell, row)
    patch = _grain(u // 3, v // 2)
    fleck = _grain(u, v)
    jitter = 0.028 * (patch - 0.5) + 0.019 * (scales - 0.5)
    relief = np.where(crescent == 0, -9, np.where(crescent == 1, 9, 0))
    grain = (patch - 0.5) * 12 + (scales - 0.5) * 16 + (fleck - 0.5) * 7
    shade = grain + relief
    color = np.full(len(points), 3, dtype=int)

    if mat in ("skin", "tail", "limb", "foot"):
        line = y - 0.044 * np.cos(7 * z) - 0.41 * jitter
        if mat == "tail":
            line = y - 0.039 * np.sin(5 * z) + 0.042 - jitter
        if mat in ("limb", "foot"):
            line = y + 0.218 - 0.06 * np.sin(14 * x) - jitter
        color[line > 0.36] = 4
        color[line > 0.458] = 3
        color[line > 0.505] = 2
        color[line < 0.30] = 5
        if mat in ("skin", "tail"):
            color[line < 0.262] = 11
            color[line < 0.222] = 12
            color[(line > 0.378) & (line < 0.422) & (scales > 0.36)] = 6
        else:
            color[line < 0.29] = 2
            color[ny > 0.42] = 5
        color[(scales > 0.84) & (line > 0.326) & (crescent == 1)] = 7
    elif mat in ("skull", "temple"):
        # A pale, stepped jawline and the dark stripe running back from the eye.
        lip = 0.341 + 0.046 * np.clip((0.934 - z) * 4, 0, 1) + 0.38 * jitter
        color[:] = 4
        color[y < lip + 0.059] = 5
        color[y < lip + 0.018] = 7
        color[y < lip - 0.009] = 2
        mask = y - 0.068 * (z - 0.84) - jitter
        color[(mask > 0.416) & (x > 0.302) & (mask < 0.549)] = 2
        color[(mask > 0.457) & (x > 0.337) & (mask < 0.504)] = 1
        color[(ny > 0.57) & (y > 0.487)] = 5
        color[(ny > 0.57) & (x < 0.156 + jitter) & (y > 0.487)] = 4
        color[(ny > 0.53) & (x < 0.046 + jitter) & (z < 1.121)] = 6
        freckles = ((x - 0.292) ** 2 + (z - 1.143) ** 2 < 0.0026) | (x > 0.436)
        color[freckles & (y < 0.444) & (scales > 0.62) & (crescent < 2)] = 7
        color[ny < -0.65] = 25
    elif mat in ("shield", "brow"):
        # Mineral bands bend around each shield's keel. Dark undersides leave
        # a clear step between the polished lips even in diffuse light.
        seams = z + np.abs(x - 0.30) * 0.28 + 0.12 * y + 0.65 * jitter
        vein = np.mod(seams * 12 + 0.32 * np.sin(21 * x), 1)
        color[:] = 8
        color[ny > -0.1] = 9
        color[ny > 0.32] = 10
        color[ny > 0.68] = 11
        color[ny > 0.90] = 12
        color[(ny > 0.28) & (vein < 0.21)] -= 1
        color[(ny > 0.36) & (vein > 0.87)] += 1
        color[(ny > 0.26) & (nz < -0.36)] = 13
        color[(ny > 0.33) & (nz < -0.44) & (patch > 0.65)] = 14
        color[(ny > 0.62) & (x < 0.047 + jitter)] = 13
        color[(ny > 0.5) & (x < 0.023 + jitter) & (patch > 0.49)] = 14
        if mat == "brow":
            color[(ny > 0.03) & (z > 1.001)] = 12
            color[(nz > 0.48) & (ny > 0.36)] = 14
        shade = grain * 0.87
    elif mat == "fin":
        height = np.interp(
            -z,
            [0.722, 0.927, 1.111, 1.353, 1.558, 1.742, 1.908, 2.044],
            [0.604, 0.651, 0.634, 0.668, 0.625, 0.546, 0.482, 0.437],
        )
        depth = height - y
        ray = np.mod(8 * (z + 0.54 * y + 0.11 * np.sin(9 * y)), 1)
        color[:] = 3
        color[(y > 0.461) | (y < 0.219)] = 5
        color[(ray > 0.70) & (y > 0.40)] = 6
        color[(ray < 0.15) & (y > 0.43)] = 4
        color[depth < 0.088 + jitter] = 6
        color[(depth < 0.041 + jitter * 0.48) | (y < 0.122)] = 7
        color[(depth < 0.016 + jitter * 0.42) | (z < -1.976)] = 13
        shade = grain
    elif mat in ("artery", "gill", "coral", "barb"):
        length = x + 0.24 * (y - 0.45) - 0.35 * (z - 0.40)
        color[:] = {"artery": 18, "gill": 19, "coral": 20, "barb": 19}[mat]
        color[length < 0.595] = 16
        color[length > 0.965] += 1
        color[ny > 0.33] += 1
        color[ny < -0.42] -= 1
        color[(ny > 0.17) & (length > 1.11)] = 22
        shade = grain * 0.9
    elif mat == "chin":
        color[:] = 13
        color[y < 0.184 + jitter] = 11
        color[y > 0.251 + jitter] = 12
        color[ny > 0.55] = 26
        color[ny < -0.63] = 10
        shade = grain * 0.7
    elif mat in ("mouth", "tongue"):
        color[:] = 24 if mat == "mouth" else 27
        if mat == "mouth":
            color[ny > 0.64] = 26
        else:
            color[(ny > 0.6) & (x < 0.02)] = 26
        shade = grain * 0.4
    elif mat == "eyes":
        color[:] = 30
        color[y > 0.541] = 29
        color[y < 0.494] = 31
        shade = 0
    else:
        color[:] = {"spark": 15, "socket": 0, "pupil": 24, "pad": 12, "ivory": 14, "nose": 0}[mat]
        shade = 0
    return np.clip(palette[color] + np.asarray(shade).reshape(-1, 1), 0, 255).astype(np.uint8)
