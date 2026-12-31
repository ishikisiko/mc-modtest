"""晶棘啸兽：低伏的玄武岩兽，背部长有两列向外分叉的紫晶。"""

import itertools

import numpy as np

# 晶体以根、尖和截面半径定义。两侧共用右半身的生长轴，尾锤独立偏向一侧。
# 材质采样也使用该轴，让柱面色带与棱边跨过图集边界。
_PAIRED = {
    "temple": ("head", (0.311, 0.986, 0.697), (0.561, 1.249, 0.560), 0.112),
    "ear": ("head", (0.364, 0.917, 0.742), (0.553, 1.034, 0.574), 0.062),
    "spire": ("crest", (0.184, 0.954, 0.187), (0.409, 1.544, 0.024), 0.141),
    "branch": ("crest", (0.255, 0.968, 0.198), (0.561, 1.313, 0.197), 0.091),
    "ridge": ("crest", (0.226, 0.938, -0.103), (0.435, 1.365, -0.337), 0.117),
    "rump": ("crest", (0.201, 0.862, -0.402), (0.347, 1.150, -0.688), 0.092),
    "pauldron": ("body", (0.477, 0.759, 0.361), (0.656, 1.037, 0.091), 0.093),
    "heel": ("shin_leg_{side}_front", (0.549, 0.265, 0.362), (0.631, 0.396, 0.233), 0.058),
    "hock": ("shin_leg_{side}_back", (0.547, 0.202, -0.462), (0.601, 0.313, -0.589), 0.049),
}
_TAIL = {
    "club": ("tailtip", (0.123, 0.491, -1.174), (0.233, 0.786, -1.586), 0.115),
    "spur": ("tailtip", (0.091, 0.512, -1.173), (0.040, 0.740, -1.409), 0.065),
    "bud": ("tailtip", (0.166, 0.521, -1.192), (0.311, 0.606, -1.385), 0.058),
}
_SMALL = {"ear", "heel", "hock", "bud"}


def _frame(spec):
    _, root, apex, radius = spec
    stem = np.subtract(apex, root)
    length = np.linalg.norm(stem)
    axis = stem / length
    tangent = np.cross(axis, (0, 0, 1))
    tangent /= np.linalg.norm(tangent)
    return np.array(root), axis, tangent, np.cross(axis, tangent), length, radius


def _crystal(s, name, spec, side=1):
    bone = spec[0].format(side="left" if side < 0 else "right")
    root, axis, u, v, _, radius = _frame(spec)
    mirror = np.array((side, 1, 1))
    apex = np.array(spec[2])
    fine = name in _SMALL
    # The six sides meet the termination at staggered heights, like a quartz prism.
    base = []
    rim = []
    for i in range(6):
        angle = np.pi * (i + 0.18) / 3
        spoke = radius * (u * np.cos(angle) + v * np.sin(angle))
        base.append(root - 0.35 * radius * axis + spoke)
        depth = (1.09 if i % 2 else 1.38) * radius
        rim.append(apex - depth * axis + spoke)
    for indices in ((0, 1, 2, 3), (3, 4, 5, 0)):
        s.panel(bone, name, np.array([base[i] for i in indices]) * mirror, -axis * mirror, fine=fine)
    for i in range(6):
        a, b = rim[i - 1], rim[i]
        normal = (base[i - 1] + base[i]) / 2 - root
        s.panel(bone, name, np.array([base[i - 1], base[i], b, a]) * mirror, normal * mirror, fine=fine)
        s.panel(
            bone, name, np.array([apex, a, (a + b) / 2, b]) * mirror, (normal + radius * axis) * mirror, fine=fine
        )


def _trunk(s):
    s.loft(
        "body",
        "basalt",
        [
            (0, 0.648, -0.796, 0.518, 0.431),
            (0, 0.660, -0.565, 0.922, 0.683),
            (0, 0.652, -0.293, 0.911, 0.668),
            (0, 0.664, -0.084, 0.920, 0.740),
            (0, 0.655, 0.231, 1.018, 0.855),
            (0, 0.670, 0.465, 0.920, 0.829),
            (0, 0.688, 0.638, 0.618, 0.588),
        ],
        cut=0.38,
    )
    # A continuous keel carries the mobile crystal bed down to the tail root.
    s.loft(
        "crest",
        "matrix",
        [
            (0, 0.724, -0.669, 0.308, 0.242),
            (0, 0.878, -0.415, 0.659, 0.376),
            (0, 0.935, -0.094, 0.755, 0.417),
            (0, 0.936, 0.177, 0.721, 0.469),
            (0, 0.836, 0.398, 0.442, 0.312),
            (0, 0.765, 0.459, 0.240, 0.176),
        ],
        cut=0.34,
    )
    for side in (-1, 1):
        s.loft(
            "body",
            "shield",
            [
                (side * 0.347, 1.064, 0.281, 0.219, 0.345),
                (side * 0.445, 0.930, 0.288, 0.349, 0.551),
                (side * 0.508, 0.756, 0.346, 0.333, 0.555),
                (side * 0.518, 0.598, 0.408, 0.224, 0.361),
                (side * 0.510, 0.539, 0.482, 0.107, 0.175),
            ],
            axis=1,
            cut=0.33,
        )
        s.loft(
            "body",
            "flank",
            [
                (side * 0.367, 0.902, 0.129, 0.247, 0.229),
                (side * 0.425, 0.805, -0.088, 0.229, 0.362),
                (side * 0.420, 0.762, -0.369, 0.240, 0.378),
                (side * 0.367, 0.766, -0.608, 0.191, 0.246),
                (side * 0.302, 0.797, -0.716, 0.126, 0.100),
            ],
            cut=0.33,
        )
    s.loft(
        "body",
        "throat",
        [
            (0, 0.299, 0.506, 0.256, 0.124),
            (0, 0.415, 0.544, 0.544, 0.254),
            (0, 0.642, 0.512, 0.660, 0.285),
            (0, 0.886, 0.448, 0.481, 0.231),
        ],
        axis=1,
        cut=0.32,
    )
    s.loft(
        "tail",
        "tailstone",
        [
            (0, 0.609, -0.565, 0.412, 0.390),
            (0.012, 0.579, -0.771, 0.434, 0.389),
            (0.035, 0.523, -0.945, 0.327, 0.299),
            (0.050, 0.512, -1.124, 0.243, 0.237),
        ],
        cut=0.33,
    )
    s.loft(
        "tailtip",
        "tailstone",
        [
            (0.038, 0.525, -0.970, 0.214, 0.199),
            (0.067, 0.501, -1.095, 0.298, 0.265),
            (0.134, 0.515, -1.244, 0.317, 0.274),
            (0.168, 0.568, -1.373, 0.210, 0.171),
        ],
        cut=0.34,
    )


def _eyes(s, side):
    # Continue the amber iris around the skull's front corner so that it also
    # reads in profile. The upper edge hides under a projecting brow ridge.
    def patch(mat, columns, offset=0, light=False):
        edges = []
        for x, low, high in columns:
            z = 1.011 - 0.10 * x - 1.15 * max(0, x - 0.281) + offset
            edges.append(((side * x, low, z), (side * x, high, z)))
        for (a, b), (c, d) in itertools.pairwise(edges):
            s.panel("head", mat, [a, c, d, b], (side * 0.5, 0, 1), light=light)

    patch(
        "socket",
        [
            (0.110, 0.900, 0.935),
            (0.212, 0.831, 0.965),
            (0.281, 0.841, 0.988),
            (0.374, 0.926, 1.021),
            (0.403, 0.990, 1.030),
        ],
    )
    patch(
        "eyes",
        [
            (0.144, 0.903, 0.930),
            (0.219, 0.855, 0.951),
            (0.281, 0.864, 0.969),
            (0.347, 0.935, 0.993),
            (0.366, 0.978, 0.997),
        ],
        0.005,
        True,
    )
    patch("pupil", [(0.214, 0.884, 0.951), (0.246, 0.852, 0.961), (0.279, 0.889, 0.969)], 0.009)
    patch("spark", [(0.245, 0.908, 0.942), (0.280, 0.912, 0.948)], 0.014, True)
    s.prism(
        "head",
        "brow",
        [
            (side * 0.101, 0.928, 1.052),
            (side * 0.284, 0.994, 1.020),
            (side * 0.399, 1.034, 0.900),
            (side * 0.323, 1.128, 0.921),
            (side * 0.137, 1.069, 1.026),
        ],
        (0, 0.012, -0.150),
    )


def _head(s):
    s.loft(
        "head",
        "skull",
        [
            (0, 0.846, 0.412, 0.578, 0.424),
            (0, 0.864, 0.627, 0.844, 0.559),
            (0, 0.868, 0.822, 0.809, 0.497),
            (0, 0.870, 0.963, 0.565, 0.359),
        ],
        cut=0.29,
    )
    s.loft(
        "head",
        "crown",
        [
            (0, 1.056, 0.471, 0.383, 0.144),
            (0, 1.083, 0.661, 0.646, 0.239),
            (0, 1.069, 0.879, 0.528, 0.191),
            (0, 0.999, 1.028, 0.252, 0.177),
            (0, 0.898, 1.088, 0.163, 0.130),
        ],
        cut=0.27,
    )
    s.loft(
        "head",
        "muzzle",
        [
            (0, 0.735, 0.746, 0.539, 0.229),
            (0, 0.760, 0.930, 0.658, 0.216),
            (0, 0.756, 1.105, 0.546, 0.194),
            (0, 0.739, 1.175, 0.433, 0.148),
        ],
        cut=0.29,
    )
    s.loft(
        "head",
        "nose",
        [
            (0, 0.815, 0.997, 0.282, 0.184),
            (0, 0.819, 1.136, 0.399, 0.143),
            (0, 0.798, 1.207, 0.322, 0.105),
        ],
        cut=0.32,
    )
    # Recessed palate, lower gum and tongue separate with the existing jaw clip.
    s.loft(
        "head",
        "palate",
        [
            (0, 0.645, 0.720, 0.490, 0.193),
            (0, 0.660, 0.972, 0.534, 0.090),
            (0, 0.663, 1.164, 0.415, 0.042),
        ],
        cut=0.22,
    )
    s.loft(
        "jaw",
        "chin",
        [
            (0, 0.617, 0.588, 0.424, 0.152),
            (0, 0.565, 0.814, 0.611, 0.204),
            (0, 0.548, 1.024, 0.481, 0.154),
            (0, 0.569, 1.168, 0.423, 0.127),
        ],
        cut=0.29,
    )
    s.loft(
        "jaw",
        "gum",
        [
            (0, 0.633, 0.648, 0.491, 0.152),
            (0, 0.621, 0.849, 0.584, 0.112),
            (0, 0.609, 1.024, 0.497, 0.089),
            (0, 0.622, 1.154, 0.409, 0.059),
        ],
        cut=0.22,
    )
    s.loft(
        "jaw",
        "tongue",
        [
            (0, 0.660, 0.700, 0.326, 0.091),
            (0, 0.646, 0.958, 0.401, 0.048),
            (0, 0.645, 1.112, 0.284, 0.032),
        ],
        cut=0.28,
        fine=True,
    )
    for side in (-1, 1):
        _eyes(s, side)
        s.loft(
            "head",
            "cheek",
            [
                (side * 0.313, 0.772, 0.952, 0.116, 0.128),
                (side * 0.365, 0.743, 0.825, 0.200, 0.281),
                (side * 0.411, 0.788, 0.701, 0.183, 0.328),
                (side * 0.423, 0.882, 0.517, 0.097, 0.164),
            ],
            cut=0.31,
        )
        s.loft(
            "head",
            "nostril",
            [
                (side * 0.112, 0.806, 1.197, 0.080, 0.053),
                (side * 0.116, 0.797, 1.215, 0.062, 0.037),
            ],
            cut=0,
        )
        s.loft(
            "head",
            "fang",
            [
                (side * 0.269, 0.747, 1.065, 0.098, 0.120),
                (side * 0.285, 0.639, 1.074, 0.088, 0.089),
                (side * 0.278, 0.534, 1.049, 0.033, 0.028),
            ],
            axis=1,
            cut=0.25,
        )
        for i in range(2):
            x = side * (0.054 + i * 0.102)
            s.loft(
                "head",
                "incisor",
                [
                    (x, 0.680, 1.134, 0.095, 0.059),
                    (x, 0.614 - i * 0.016, 1.138, 0.073, 0.040),
                ],
                axis=1,
                cut=0,
                fine=True,
            )
            z = 0.865 + i * 0.108
            s.loft(
                "jaw",
                "incisor",
                [
                    (side * 0.250, 0.613, z, 0.065, 0.084),
                    (side * 0.247, 0.704, z + 0.011, 0.026, 0.036),
                ],
                axis=1,
                cut=0,
                fine=True,
            )


def _legs(s):
    for side, label in ((-1, "left"), (1, "right")):
        for front in (True, False):
            leg = f"leg_{label}_{'front' if front else 'back'}"
            shin, sole = "shin_" + leg, "sole_" + leg
            hip, knee, ankle = (np.array(s.rig.bones[b]["origin"]) for b in (leg, shin, sole))

            def row(p, dx, dy, dz, width, depth, sign=side):
                return (*list(p + (sign * dx, dy, dz)), width, depth)

            if front:
                rows = [
                    row(hip, 0.015, 0.246, 0.012, 0.248, 0.331),
                    row(hip, 0.055, 0.044, 0.011, 0.363, 0.417),
                    row(knee, 0.002, 0.097, 0.049, 0.326, 0.373),
                    row(knee, -0.008, -0.076, 0.004, 0.239, 0.251),
                ]
            else:
                rows = [
                    row(hip, -0.014, 0.338, -0.062, 0.240, 0.332),
                    row(hip, 0.045, 0.223, -0.058, 0.333, 0.452),
                    row(hip, 0.061, 0.042, 0.008, 0.360, 0.472),
                    row(knee, -0.008, 0.057, 0.007, 0.319, 0.325),
                    row(knee, -0.012, -0.077, 0.013, 0.211, 0.249),
                ]
            s.loft(leg, "forearm" if front else "haunch", rows, axis=1, cut=0.34)
            s.loft(
                shin,
                "shin",
                [
                    row(knee, -0.007, 0.096, 0.018, 0.200, 0.223),
                    row(knee, 0.004, -0.015, 0.018, 0.282, 0.293),
                    row(ankle, 0.007, 0.075, -0.042, 0.232, 0.251),
                    row(ankle, -0.004, -0.038, 0.004, 0.220, 0.201),
                ],
                axis=1,
                cut=0.29,
            )
            x, _, z = ankle
            s.loft(
                sole,
                "foot",
                [
                    (x, 0.004, z + 0.047, 0.290, 0.336),
                    (x, 0.070, z + 0.051, 0.326, 0.372),
                    (x, 0.161, z + 0.025, 0.276, 0.289),
                    (x, 0.204, z - 0.010, 0.215, 0.205),
                ],
                axis=1,
                cut=0.28,
            )
            for toe in (-1, 0, 1):
                tx, tz = x + toe * 0.098, z + 0.243 - abs(toe) * 0.029
                s.loft(
                    sole,
                    "claw",
                    [
                        (tx, 0.073, tz - 0.092, 0.099, 0.118),
                        (tx, 0.058, tz + 0.016, 0.085, 0.093),
                        (tx + 0.007 * toe, 0.029, tz + 0.073, 0.056, 0.039),
                    ],
                    cut=0,
                    fine=True,
                )


def sculpt(s):
    s.density = 46
    _trunk(s)
    _head(s)
    _legs(s)
    for name, spec in _PAIRED.items():
        for side in (-1, 1):
            _crystal(s, name, spec, side)
    for name, spec in _TAIL.items():
        _crystal(s, name, spec)


def _ramp(hexes):
    return np.frombuffer(bytes.fromhex(hexes), dtype=np.uint8).reshape(-1, 3)


_ROCK = _ramp("131423 202139 30334b 42465d 5a5f78 777b93 9697ac b8b6c7 dad2dc fbeddb")
_GEM = _ramp("36204e 522d75 6a3e9b 8550bd a46ae1 c38aff e2adff f7d1ff fff3ff")


def _gem(mat, points, normals):
    root, axis, u, v, length, radius = _frame(_PAIRED[mat] if mat in _PAIRED else _TAIL[mat])
    if mat in _PAIRED:
        mirror = np.where(points[:, :1] < 0, -1, 1)
        points = points.copy()
        normals = normals.copy()
        points[:, :1] *= mirror
        normals[:, :1] *= mirror
    local = points - root
    height = (local @ axis) / length
    a, b = local @ u / radius, local @ v / radius
    face = np.arctan2(normals @ v, normals @ u)
    across = b * np.cos(face) - a * np.sin(face)
    facet = np.floor(face * 3 / np.pi + 1).astype(int) % 6
    shade = np.array([0, 2, 1, -1, 1, 0])[facet]
    # A dark inclusion near the bed, a V-shaped growth band, and narrow edge reflections.
    band = height - 0.22 * np.abs(across) - 0.04 * facet
    level = 1 + shade + (height > 0.36) + (height > 0.64)
    level += ((band > 0.26) & (band < 0.34)).astype(int)
    level += np.where(across > 0.32, 2, np.where(across < -0.34, -1, 0))
    cap = normals @ axis > 0.24
    level = np.where(cap, 5 + shade + (height > 0.87), level)
    level += np.where(cap & (across > 0.18), 1, 0)
    return _GEM[level.clip(0, 8)]


def _stone(mat, x, y, z, up, rough):
    """石皮的层理顺着肩胛、下颌和腿骨改变方向。"""
    if mat == "basalt":
        line = 0.59 + 0.18 * abs(z - 0.22) + rough
        return np.select([y < 0.398 + rough, y < line, y < line + 0.07], [3, 2, 3], 4)
    if mat == "matrix":
        vein = y - 0.18 * z - 0.42 * x + rough
        return np.select([vein < 0.868, vein < 0.920, vein < 0.971, vein < 1.066], [2, 4, 6, 3], 4)
    if mat in ("shield", "flank", "haunch"):
        if mat == "shield":
            line = y - 0.56 * abs(z - 0.495) - 0.12 * z + rough
        elif mat == "flank":
            line = y + 0.20 * z - 0.30 * abs(z + 0.21) + rough
        else:
            line = y - 0.31 * (z + 0.43) - 0.33 * abs(z + 0.39) + rough
        return np.select(
            [
                line < 0.391,
                line < 0.459,
                line < 0.548,
                line < 0.575,
                line < 0.613,
                line < 0.712,
                line < 0.746,
                line < 0.835,
            ],
            [2, 3, 4, 2, 6, 5, 4, 6],
            5,
        )
    if mat == "throat":
        line = y - 0.54 * x + rough
        return np.select([line < 0.31, line < 0.38, line < 0.412, line < 0.53], [3, 6, 4, 5], 3)
    if mat == "tailstone":
        line = y + 0.17 * z + rough
        return np.select([line < 0.277, line < 0.378, line < 0.429, line < 0.477], [2, 4, 5, 3], 5)
    if mat == "skull":
        return np.where(y > 0.857 + 0.48 * (z - 0.720) + rough, 3, 2)
    if mat == "crown":
        line = x + 0.44 * abs(z - 0.802) + rough * 0.56
        return np.select([line < 0.078, line < 0.13, line < 0.202, line < 0.222], [7, 6, 5, 3], 5)
    if mat == "brow":
        line = y - 0.343 * x + rough * 0.35
        return np.select([line < 0.903, line < 0.933, line < 0.986], [3, 6, 5], 6)
    if mat == "cheek":
        line = y + 0.60 * z - 0.32 * x + rough * 0.6
        return np.select([line < 0.935, line < 1.003, line < 1.063, line < 1.093], [2, 4, 5, 6], 3)
    if mat == "muzzle":
        return np.select([y < 0.706 + rough * 0.45, z < 0.91, y > 0.797 + rough], [2, 3, 4], 5)
    if mat == "chin":
        line = y - 0.167 * x + rough * 0.5
        return np.select([line < 0.473, line < 0.525, line < 0.594, line < 0.624], [4, 6, 7, 6], 3)
    if mat == "nose":
        return np.where(up > 0.58, 3, np.where(y < 0.795, 1, 2))
    if mat in ("incisor", "fang", "claw"):
        if mat == "incisor":
            return np.where(abs(y - 0.657) > 0.029, 9, 7)
        line = (0.740 - y) * 5 if mat == "fang" else (0.145 - y) * 7
        return np.select([line < 0.22, line < 0.43, line < 0.73], [6, 7, 8], 9)
    if mat in ("forearm", "shin"):
        line = y - 0.29 * abs(abs(z) - 0.38) + rough
        return np.select([line < 0.15, line < 0.25, line < 0.31, line < 0.39, line < 0.48], [2, 3, 5, 4, 3], 2)
    if mat == "foot":
        toe = (z > np.where(z > 0, 0.659, -0.267)) & (y < 0.108) & (abs(x - 0.456) < 0.127)
        return np.select([toe, y < 0.052, y < 0.118 + rough, y < 0.169 + rough], [7, 1, 3, 4], 3)
    raise ValueError(f"Unknown echo beast material: {mat}")


def paint(mat, points, normals):
    if mat in _PAIRED or mat in _TAIL:
        return _gem(mat, points, normals)
    x, y, z = points.T
    x = abs(x)
    up = normals[:, 1]
    solids = {
        "socket": "171328",
        "pupil": "1a1022",
        "spark": "ffffeb",
        "nostril": "0e0f1d",
        "palate": "2c1325",
        "gum": "411d33",
    }
    if mat in solids:
        return np.broadcast_to(_ramp(solids[mat]), points.shape).copy()
    if mat == "eyes":
        return _ramp("ff962c ffd049 fff089")[np.where(y < 0.905, 2, np.where(y < 0.945, 1, 0))]
    if mat == "tongue":
        line = z - 0.56 * x
        return _ramp("602244 913451 b95068 d9707e")[
            np.select([line < 0.841, line < 0.933, (x < 0.016) & (z < 1.035), line > 1.043], [0, 1, 1, 3], 2)
        ]

    # Low-frequency blocks and stepped chips are shared across the bevels. The
    # lighter streak immediately above a fracture marks a chipped calcite edge.
    u = np.floor((z + 0.67 * x - 0.27 * y) * 36).astype(int)
    v = np.floor((y - 0.18 * z + 0.26 * x) * 36).astype(int)
    row = v // 4
    tile = (u + row * 3) // 7
    grain = ((tile * 31 + row * 19) ^ (row * 11 - tile * 17)) % 13
    chip = ((u // 2 * 31) ^ (v // 2 * 17)) % 11
    rough = (grain - 6) * 0.003 + (chip - 5) * 0.0015
    level = _stone(mat, x, y, z, up, rough)
    level += np.where(up < -0.55, -1, np.where(up > 0.68, 1, 0))
    rock = _ROCK[level.clip(0, 9)]
    shade = (grain - 6) * 1.3 + (chip - 5) * 1.1
    fracture = (v + (u % 7) // 3 + tile) % 8
    shade += np.where(fracture == 0, -9, np.where(fracture == 1, 7, 0))
    if mat in ("shield", "cheek", "matrix"):
        if mat == "shield":
            edge = y + 0.54 * z - 0.63 * abs(z - 0.314) - 0.895
            vein = (abs(edge + rough) < 0.019) & (x > 0.606) & (z > 0.245)
        elif mat == "cheek":
            edge = y + 0.69 * z - 1.320
            vein = (abs(edge + rough * 0.5) < 0.025) & (x > 0.420)
        else:
            edge = x + 0.55 * abs((z + 0.255) % 0.30 - 0.15) - 0.198
            vein = (abs(edge + rough) < 0.030) & (up > 0.55)
        ore = _GEM
        rock[vein] = ore[np.where(edge[vein] > 0, 4, 2)]
    return np.clip(rock + shade[:, None], 0, 255).astype(np.uint8)
