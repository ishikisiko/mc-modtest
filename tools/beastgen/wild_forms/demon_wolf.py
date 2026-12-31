"""妖狼：炭黑短毛、叠刃脊鬃和反钩的青碧尾锋。"""

import itertools

import numpy as np


def sculpt(s):
    s.density = 54
    # 眼部以外，只有背鬃刃口和尾钩末端保持原有的弱青光。
    s.emission.update(edge=0.18, hook_tip=0.16)
    # The pelvis twists separately from the rib cage. Overlap at the tucked waist.
    s.loft(
        "hip",
        "coat",
        [
            (0, 1.054, -0.766, 0.298, 0.309),
            (0, 1.03, -0.583, 0.493, 0.482),
            (0, 1.04, -0.387, 0.48, 0.487),
            (0, 1.092, -0.172, 0.381, 0.393),
            (0, 1.07, 0.111, 0.426, 0.445),
        ],
        cut=0.36,
    )
    s.loft(
        "ribcage",
        "coat",
        [
            (0, 1.092, -0.129, 0.355, 0.355),
            (0, 1.056, 0.053, 0.455, 0.508),
            (0, 1.004, 0.349, 0.607, 0.693),
            (0, 0.992, 0.569, 0.594, 0.747),
            (0, 1.01, 0.737, 0.423, 0.519),
        ],
        cut=0.35,
    )
    s.loft(
        "neck",
        "throat",
        [
            (0, 1.097, 0.411, 0.496, 0.509),
            (0, 1.084, 0.643, 0.581, 0.626),
            (0, 1.118, 0.863, 0.493, 0.528),
            (0, 1.128, 1.034, 0.332, 0.386),
        ],
        cut=0.34,
    )
    _hackles(s)
    _tail(s)
    _jaws(s)
    for sign, side in ((-1, "right"), (1, "left")):
        _face(s, sign, side)
        _legs(s, sign, side)


def _hackles(s):
    # Eight independently hinged blades. The third and fourth pivots almost
    # coincide; use the third for the two guards flanking the tallest blade.
    for i, (rise, rake, depth) in enumerate(
        (
            (0.124, 0.128, 0.147),
            (0.251, 0.179, 0.198),
            (0.184, 0.21, 0.205),
            (0.375, 0.25, 0.243),
            (0.336, 0.265, 0.226),
            (0.266, 0.256, 0.198),
            (0.189, 0.223, 0.181),
            (0.129, 0.202, 0.173),
        )
    ):
        bone = f"mane_{i}"
        _, y, z = s.rig.bones[bone]["origin"]
        for offset in (-0.154, 0.154) if i == 2 else (0,):
            s.loft(
                bone,
                ["slate", "blade", "edge"],
                [
                    (offset * 0.75, y - 0.104, z, 0.135, depth),
                    (offset, y + rise * 0.26, z - rake * 0.12, 0.118, depth * 1.1),
                    (offset * 1.34, y + rise * 0.76, z - rake * 0.61, 0.069, depth * 0.65),
                    (offset * 1.47, y + rise, z - rake, 0.018, 0.026),
                ],
                axis=1,
                cut=0.32,
            )
    for a in (-1, 1):
        # An articulated, backward-facing scale on the shoulder leaves the elbow clear.
        s.loft(
            "neck",
            "guard",
            [
                (a * 0.153, 1.19, 0.873, 0.132, 0.188),
                (a * 0.242, 1.222, 0.682, 0.172, 0.261),
                (a * 0.296, 1.30, 0.463, 0.126, 0.192),
                (a * 0.33, 1.435, 0.254, 0.024, 0.036),
            ],
            cut=0.29,
        )
        s.loft(
            "chest",
            "slate",
            [
                (a * 0.22, 1.196, 0.562, 0.187, 0.205),
                (a * 0.296, 1.181, 0.379, 0.165, 0.244),
                (a * 0.358, 1.272, 0.098, 0.032, 0.057),
            ],
            cut=0.3,
        )


def _tail(s):
    s.loft(
        "tail_0",
        "tail",
        [
            (0, 1.12, -0.593, 0.212, 0.193),
            (0, 1.153, -0.738, 0.197, 0.211),
            (0, 1.058, -0.975, 0.192, 0.215),
        ],
        cut=0.31,
    )
    s.loft(
        "tail_1",
        "tail",
        [
            (0, 1.111, -0.848, 0.148, 0.151),
            (0, 1.061, -0.961, 0.207, 0.213),
            (0, 0.936, -1.151, 0.251, 0.299),
            (0, 0.902, -1.306, 0.226, 0.251),
        ],
        cut=0.34,
    )
    # Broaden the lower edge into a blade, then turn the point back up.
    s.loft(
        "tail_2",
        ["hook", "hook", "hook", "hook_tip"],
        [
            (0, 0.938, -1.157, 0.18, 0.238),
            (0, 0.887, -1.279, 0.248, 0.343),
            (0.024, 0.851, -1.443, 0.213, 0.337),
            (0.06, 0.931, -1.59, 0.145, 0.223),
            (0.086, 1.146, -1.713, 0.027, 0.05),
        ],
        cut=0.33,
    )
    for a in (-1, 1):
        s.loft(
            "tail_2",
            "slate",
            [
                (a * 0.065, 0.964, -1.224, 0.093, 0.108),
                (a * 0.095, 0.984, -1.32, 0.104, 0.154),
                (0.035 + a * 0.128, 1.066, -1.501, 0.022, 0.034),
            ],
            cut=0.25,
            fine=True,
        )


def _jaws(s):
    s.loft(
        "head",
        "skull",
        [
            (0, 1.139, 0.819, 0.346, 0.361),
            (0, 1.151, 0.963, 0.531, 0.489),
            (0, 1.158, 1.096, 0.533, 0.443),
            (0, 1.171, 1.241, 0.352, 0.352),
        ],
        cut=0.28,
    )
    s.loft(
        "head",
        "muzzle",
        [
            (0, 1.103, 1.126, 0.392, 0.215),
            (0, 1.104, 1.295, 0.332, 0.164),
            (0, 1.104, 1.461, 0.298, 0.145),
            (0, 1.112, 1.52, 0.242, 0.131),
        ],
        cut=0.24,
    )
    s.loft(
        "head",
        "bridge",
        [
            (0, 1.231, 1.157, 0.193, 0.21),
            (0, 1.202, 1.274, 0.139, 0.132),
            (0, 1.149, 1.436, 0.174, 0.092),
        ],
        cut=0.34,
    )
    s.loft(
        "head",
        "nose",
        [
            (0, 1.151, 1.432, 0.194, 0.115),
            (0, 1.148, 1.513, 0.224, 0.121),
            (0, 1.137, 1.556, 0.183, 0.087),
        ],
        cut=0.31,
    )
    s.loft(
        "head",
        "palate",
        [
            (0, 1.052, 1.122, 0.353, 0.112),
            (0, 1.038, 1.32, 0.337, 0.057),
            (0, 1.044, 1.513, 0.23, 0.042),
        ],
        cut=0.22,
    )
    s.loft(
        "jaw",
        "chin",
        [
            (0, 1.021, 0.976, 0.346, 0.166),
            (0, 0.988, 1.185, 0.334, 0.144),
            (0, 0.982, 1.361, 0.257, 0.108),
            (0, 0.992, 1.482, 0.192, 0.078),
        ],
        cut=0.3,
    )
    s.loft(
        "jaw",
        "tongue",
        [
            (0, 1.039, 1.111, 0.272, 0.073),
            (0, 1.018, 1.289, 0.256, 0.062),
            (0, 1.019, 1.46, 0.171, 0.041),
        ],
        cut=0.29,
        fine=True,
    )
    for a in (-1, 1):
        s.loft(
            "head",
            "fang",
            [
                (a * 0.144, 1.086, 1.389, 0.059, 0.088),
                (a * 0.151, 1.016, 1.394, 0.046, 0.062),
                (a * 0.138, 0.927, 1.361, 0.014, 0.017),
            ],
            axis=1,
            cut=0.22,
        )
        s.loft(
            "head",
            "fang",
            [
                (a * 0.159, 1.053, 1.269, 0.042, 0.058),
                (a * 0.163, 0.986, 1.251, 0.014, 0.016),
            ],
            axis=1,
            cut=0,
            fine=True,
        )
        s.loft(
            "jaw",
            "fang",
            [
                (a * 0.103, 1.004, 1.441, 0.04, 0.044),
                (a * 0.107, 1.066, 1.45, 0.019, 0.021),
            ],
            axis=1,
            cut=0,
            fine=True,
        )
        s.prism(
            "head",
            "ink",
            [
                (a * 0.038, 1.129, 1.557),
                (a * 0.083, 1.125, 1.557),
                (a * 0.085, 1.151, 1.557),
                (a * 0.05, 1.148, 1.557),
            ],
            (0, 0, -0.016),
            fine=True,
        )


def _face(s, a, side):
    # Pinned ears continue the line of the brow towards the mane.
    ear = "ear_" + side
    s.loft(
        ear,
        "ear",
        [
            (a * 0.159, 1.247, 1.018, 0.191, 0.173),
            (a * 0.194, 1.364, 0.993, 0.227, 0.169),
            (a * 0.26, 1.469, 0.907, 0.157, 0.106),
            (a * 0.325, 1.576, 0.79, 0.033, 0.046),
        ],
        axis=1,
        cut=0.24,
    )
    s.prism(
        ear,
        "ear_in",
        [
            (a * 0.125, 1.372, 1.086),
            (a * 0.266, 1.355, 1.093),
            (a * 0.315, 1.52, 0.91),
            (a * 0.261, 1.484, 0.956),
        ],
        (0, 0, -0.077),
    )
    s.loft(
        "head",
        "cheek",
        [
            (a * 0.142, 1.101, 1.21, 0.141, 0.149),
            (a * 0.215, 1.089, 1.063, 0.207, 0.271),
            (a * 0.259, 1.039, 0.907, 0.17, 0.224),
            (a * 0.311, 0.927, 0.763, 0.024, 0.057),
        ],
        cut=0.26,
    )
    s.loft(
        "head",
        "temple",
        [
            (a * 0.194, 1.203, 1.165, 0.108, 0.1),
            (a * 0.261, 1.193, 1.016, 0.153, 0.189),
            (a * 0.359, 1.239, 0.808, 0.029, 0.061),
        ],
        cut=0.26,
    )

    # The eye wraps onto the bevel at the outer corner.
    def patch(mat, columns, offset=0, light=False):
        edges = []
        for x, low, high in columns:
            z = 1.251 - max(0, x - 0.17) * 1.45 + offset
            edges.append(((a * x, low, z), (a * x, high, z)))
        for (p, q), (r, t) in itertools.pairwise(edges):
            s.panel("head", mat, [p, r, t, q], (a * 0.7, 0, 1), light=light)

    patch("socket", [(0.057, 1.194, 1.25), (0.138, 1.155, 1.299), (0.17, 1.165, 1.307), (0.257, 1.24, 1.327)])
    patch(
        "eyes",
        [(0.078, 1.208, 1.24), (0.134, 1.183, 1.266), (0.17, 1.189, 1.283), (0.24, 1.249, 1.305)],
        0.004,
        True,
    )
    patch("ink", [(0.131, 1.199, 1.273), (0.154, 1.18, 1.279), (0.17, 1.2, 1.287), (0.177, 1.24, 1.291)], 0.008)
    patch("glint", [(0.149, 1.234, 1.258), (0.17, 1.234, 1.258), (0.179, 1.235, 1.258)], 0.012, True)
    s.prism(
        "head",
        "brow",
        [
            (a * 0.044, 1.223, 1.282),
            (a * 0.176, 1.281, 1.265),
            (a * 0.271, 1.348, 1.147),
            (a * 0.081, 1.325, 1.246),
        ],
        (0, 0, -0.094),
    )


def _legs(s, a, side):
    for end in ("front", "hind"):
        leg = f"{end}_{side}"
        upper, lower, paw = (leg + part for part in ("_upper", "_lower", "_paw"))
        x, ankle, z = s.rig.bones[paw]["origin"]
        if end == "front":
            s.loft(
                upper,
                "foreleg",
                [
                    (a * 0.214, 1.264, 0.532, 0.18, 0.21),
                    (a * 0.254, 1.069, 0.531, 0.276, 0.388),
                    (a * 0.247, 0.882, 0.505, 0.256, 0.32),
                    (x, 0.641, 0.424, 0.172, 0.217),
                    (x, 0.514, 0.452, 0.134, 0.146),
                ],
                axis=1,
                cut=0.35,
            )
            s.loft(
                lower,
                "shank",
                [
                    (x, 0.635, 0.449, 0.152, 0.172),
                    (x, 0.504, 0.443, 0.163, 0.191),
                    (x, 0.251, 0.49, 0.123, 0.135),
                    (x, 0.107, 0.517, 0.148, 0.159),
                ],
                axis=1,
                cut=0.31,
            )
        else:
            s.loft(
                upper,
                "haunch",
                [
                    (a * 0.17, 1.212, -0.494, 0.194, 0.268),
                    (a * 0.224, 1.031, -0.461, 0.299, 0.438),
                    (a * 0.246, 0.843, -0.399, 0.286, 0.398),
                    (x, 0.652, -0.283, 0.206, 0.26),
                    (x, 0.529, -0.259, 0.151, 0.157),
                ],
                axis=1,
                cut=0.34,
            )
            s.loft(
                lower,
                "shank",
                [
                    (x, 0.671, -0.286, 0.157, 0.199),
                    (x, 0.54, -0.317, 0.181, 0.252),
                    (x, 0.347, -0.5, 0.136, 0.177),
                    (x, 0.243, -0.525, 0.128, 0.134),
                ],
                axis=1,
                cut=0.3,
            )
            s.loft(
                paw,
                "shank",
                [
                    (x, ankle + 0.058, z, 0.146, 0.147),
                    (x, 0.21, z, 0.114, 0.111),
                    (x, 0.095, z + 0.024, 0.132, 0.136),
                ],
                axis=1,
                cut=0.26,
            )
        s.loft(
            paw,
            "paw",
            [
                (x, 0.18, z + 0.008, 0.149, 0.161),
                (x, 0.104, z + 0.032, 0.197, 0.234),
                (x, 0.052, z + 0.054, 0.212, 0.254),
                (x, 0, z + 0.059, 0.2, 0.239),
            ],
            axis=1,
            cut=0.29,
        )
        for toe in (-1, 0, 1):
            tx = x + toe * 0.065
            tip = z + 0.218 - 0.016 * abs(toe)
            s.loft(
                paw,
                "claw",
                [
                    (tx, 0.061, z + 0.14, 0.057, 0.075),
                    (tx, 0.048, tip - 0.023, 0.05, 0.058),
                    (tx, 0.018, tip, 0.018, 0.021),
                ],
                cut=0,
                fine=True,
            )


# Cool shadows on the short coat, warm grey at the tips of the throat fur.
_COAT = ("0d121c", "151c28", "222b38", "303b48", "424e5c", "596570", "737f89", "919b9f", "b2b9b5", "d3d5c7")
_JADE = ("0f2a39", "154b54", "1b7278", "209999", "37bfba", "68e2cc", "b2ffdc")


def _ramp(codes, levels):
    palette = np.array([list(bytes.fromhex(code)) for code in codes], dtype=float)
    return palette[np.clip(levels, 0, len(codes) - 1).astype(int)]


def _grain(u, v):
    n = u * 31793 + v * 84211
    return ((n ^ (n >> 8)) * 73 & 255) / 255.0 - 0.5


def paint(mat, points, normals):
    x, y, z = points.T
    x = abs(x)
    _nx, ny, nz = normals.T
    # Run the short hairs down the legs, but sweep them back along the flanks.
    if mat in ("foreleg", "haunch", "shank", "paw"):
        u = np.floor((y + 0.3 * x) * 35).astype(int)
        v = np.floor((z - 0.35 * y + 0.64 * x) * 36).astype(int)
    else:
        u = np.floor((z + 0.44 * x) * 34).astype(int)
        v = np.floor((y - 0.31 * z + 0.29 * x) * 36).astype(int)
    tufts = _grain((u + v // 3) // 5, v // 3)
    hairs = _grain(u // 3, v)
    fringe = 0.061 * tufts + 0.027 * hairs
    grain = np.round(3 * tufts) * 5 + np.round(3 * hairs) * 3 + _grain(u, v) * 4
    shade = 6 * ny + 2 * nz
    palette = _COAT
    level = np.full(len(y), 3.0)
    if mat == "coat":
        belly = 0.88 + 0.138 * np.cos(4.6 * (z + 0.175)) + fringe
        saddle = 1.193 + 0.068 * np.cos(6 * z) - 0.26 * x + fringe
        level[y > saddle] = 2
        level[(x < 0.116 + fringe) & (y > 1.17)] = 1
        level[y < belly + 0.049] = 4
        level[y < belly] = 6
        level[y < belly - 0.103] = 7
    elif mat == "throat":
        bib = y - 0.48 * z + 0.58 * x - fringe
        level[bib < 0.838] = 5
        level[bib < 0.776] = 7
        level[bib < 0.637] = 8
    elif mat in ("foreleg", "haunch"):
        # Tapered ash bars follow the two different joint angles.
        fore = mat == "foreleg"
        seam = z - (0.255 * y + 0.219 if fore else 0.831 - 1.32 * y) + fringe
        level[y > 1.105 + fringe] = 2
        level[(seam > 0.012) & (y > 0.73)] = 4
        level[(seam > 0.109) & (y > 0.76)] = 5
        slash = y + (0.67 if fore else -0.62) * seam - fringe
        level[(slash > 0.841) & (slash < 0.906) & (x > 0.285)] = 5
        level[(slash > 0.8) & (slash <= 0.841) & (x > 0.285)] = 2
        level[(x < 0.179) & (y > 0.674)] = 5
        level[y < 0.71 + fringe] = 2
    elif mat in ("shank", "paw"):
        level[:] = 2
        level[(y > 0.33 + fringe) & (nz < 0.14)] = 3
        level[(y > 0.41 + fringe) & (nz < -0.45)] = 4
        level[y < 0.26 + fringe] = 1
        if mat == "paw":
            level[y > 0.058] = 2
            level[y < 0.033] = 0
            level[(np.abs(np.abs(x - 0.219) - 0.033) < 0.009) & (nz > 0.25)] = 0
    elif mat in ("slate", "guard", "blade", "edge"):
        if mat in ("slate", "guard"):
            level[:] = 3
            level[ny > -0.18] = 4
            level[ny > 0.22] = 6
            level[ny > 0.53] = 7
            grind = y + 0.39 * z - 0.34 * x + 0.35 * fringe
            level[(grind > 1.29) & (grind < 1.329) & (ny > 0.51)] = 6
            level[(grind > 1.35) & (ny > 0.51)] = 8
            level[ny < -0.42] = 1
            if mat == "guard":
                bevel = y + 0.56 * z + fringe * 0.42
                level[bevel < 1.52] = 2
                level[(bevel > 1.54) & (bevel < 1.575)] = 7
                level[(z < 0.409) & (ny > -0.1)] = 7
        else:
            palette = _JADE
            level[:] = 2 if mat == "blade" else 4
            level += (nz > 0.26) + (ny > 0.49).astype(int)
            level -= (nz < -0.32).astype(int)
            # Ground facets and broken glints run with the rake of each blade.
            facets = np.floor((z + y * 0.81 + x * 0.28) * 42).astype(int)
            level += ((facets % 6 == 1) & (ny > -0.1)).astype(int)
            level -= ((facets % 6 == 2) & (nz < 0.35)).astype(int)
        grain *= 0.55
    elif mat == "tail":
        band = y - 0.54 * z + 0.46 * x + fringe
        level[band > 1.68] = 2
        level[band < 1.55] = 5
        level[band < 1.503] = 6
    elif mat in ("hook", "hook_tip"):
        cut = -z + 0.19 * (0.897 - y) + fringe * 0.75
        level[:] = 2
        level[ny < -0.2] = 4
        level[cut > 1.336] = 1
        jade = 2 + (cut > 1.507).astype(int) + (cut > 1.616).astype(int)
        jade += (ny < -0.13).astype(int) + (ny < -0.53).astype(int)
        jade += (y > 0.972).astype(int) + (y > 1.06).astype(int)
        rgb = np.where((cut > 1.416)[:, None], _ramp(_JADE, jade), _ramp(palette, level))
        return np.clip(rgb + (shade + grain * 0.61)[:, None], 0, 255).astype(np.uint8)
    elif mat in ("cheek", "temple"):
        line = y - 0.32 * z + fringe * 0.6
        level[line < 0.803] = 5
        level[line < 0.738] = 7
        level[line < 0.691] = 6
        level[(line > 0.854) & (line < 0.902)] = 1
        level[(line > 0.915) & (z < 0.991)] = 5
    elif mat in ("skull", "bridge"):
        level[:] = 2
        level[y < 1.168 + fringe * 0.5] = 4
        level[y < 1.095 + fringe * 0.5] = 6
        level[(x < 0.081 + fringe * 0.45) & (y > 1.24)] = 1
        level[(x < 0.039 + fringe * 0.3) & (y > 1.305)] = 4
        level[(x < 0.018) & (y > 1.349)] = 6
        if mat == "bridge":
            level[:] = 3
            level[x < 0.033 + fringe * 0.4] = 2
    elif mat == "brow":
        level[:] = 2
        level[y > 1.242 + 0.49 * x + fringe * 0.24] = 4
        level[y > 1.277 + 0.37 * x + fringe * 0.24] = 6
        level[ny < -0.25] = 0
    elif mat == "ear":
        level[:] = 2
        level[y > 1.412 + fringe * 0.41] = 1
        level[y > 1.509 + fringe * 0.2] = 0
        level[(y < 1.382) & (nz > 0.3)] = 4
    elif mat == "ear_in":
        palette = ("312932", "69545a", "9e827b", "c4aca0")
        level[:] = 1
        level[y < 1.54 - 0.543 * x + fringe * 0.45] = 2
        level[y < 1.485 - 0.463 * x + fringe * 0.43] = 3
        level[y > 1.476 + fringe * 0.29] = 0
    elif mat == "muzzle":
        level[y < 1.146 + fringe * 0.4] = 5
        level[y < 1.104 + fringe * 0.45] = 7
        level[y < 1.068 + fringe * 0.35] = 1
        level[(x > 0.127) & (y > 1.076) & (y < 1.125) & (u % 3 == 0) & (v % 2 == 0)] = 3
    elif mat in ("chin", "palate", "tongue"):
        level[:] = 0
        if mat == "chin":
            level[y < 1.005 + fringe * 0.3] = 6
            level[y < 0.966 + fringe * 0.39] = 5
        else:
            palette = ("210f1c", "582436", "833446", "b95661")
            level[ny < -0.47] = 1
            if mat == "tongue":
                level[ny > 0.24] = 2
                level[(ny > 0.45) & (x > 0.021) & (x < 0.088)] = 3
    elif mat in ("fang", "nose", "claw"):
        grain *= 0.25
        if mat == "fang":
            palette = ("a29d8c", "d4cdb4", "fff7db")
            level[:] = 1
            level[(nz > 0.19) | (y < 0.99)] = 2
            level[nz < -0.46] = 0
        else:
            level[:] = 0
            level[ny > 0.18] = 1
            level[ny > 0.52] = 2
            level[(ny > 0.55) & (nz > 0.29)] = 4
    elif mat in ("eyes", "glint", "socket", "ink"):
        palette = ("050910", "0e1924", "21baa8", "53f9de", "acffed", "f5ffff")
        level[:] = 0
        if mat == "eyes":
            level[:] = 3
            level[y > 1.194 + 0.421 * x] = 2
            level[y < 1.151 + 0.404 * x] = 4
        elif mat == "glint":
            level[:] = 5
        elif mat == "socket":
            level[:] = 1
        grain *= 0
        shade *= 0
    else:
        raise ValueError(f"Unknown demon wolf material: {mat}")
    rgb = _ramp(palette, level)
    return np.clip(rgb + (grain + shade)[:, None], 0, 255).astype(np.uint8)
