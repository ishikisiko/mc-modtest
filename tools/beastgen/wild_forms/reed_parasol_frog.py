"""蒲伞沼蛙：苇绿色湿斑、横瞳与背上折起的蒲叶。"""

import numpy as np


def sculpt(s):
    s.density = 80
    s.loft(
        "body",
        "mantle",
        [
            (0, 0.288, -0.507, 0.264, 0.218),
            (0, 0.325, -0.429, 0.554, 0.378),
            (0, 0.351, -0.256, 0.765, 0.465),
            (0, 0.356, -0.040, 0.823, 0.513),
            (0, 0.342, 0.150, 0.810, 0.491),
            (0, 0.331, 0.318, 0.662, 0.371),
            (0, 0.349, 0.390, 0.456, 0.264),
        ],
        cut=0.39,
    )
    _leaf(s)
    _face(s)
    for side, name in ((-1, "left"), (1, "right")):
        _eye(s, side)
        _legs(s, side, name)


def _leaf(s):
    # The leaf folds around its stalk. The two back lobes leave a deep V.
    s.loft(
        "body",
        "stalk",
        [
            (0, 0.547, -0.116, 0.128, 0.158),
            (0, 0.651, -0.150, 0.077, 0.087),
            (0, 0.752, -0.180, 0.136, 0.115),
        ],
        axis=1,
        cut=0.31,
    )
    rim = [
        (0, 0.664, 0.151),
        (0.164, 0.648, 0.127),
        (0.294, 0.640, 0.032),
        (0.361, 0.623, -0.091),
        (0.382, 0.603, -0.187),
        (0.354, 0.626, -0.323),
        (0.264, 0.643, -0.451),
        (0.124, 0.673, -0.529),
        (0.064, 0.665, -0.519),
        (0, 0.699, -0.346),
    ]
    rim += [(-x, y, z) for x, y, z in rim[-2:0:-1]]
    hub = np.array((0, 0.771, -0.180))
    underside = np.array((0, -0.028, 0))
    ring = np.asarray(rim)
    knee = hub + 0.55 * (ring - hub)
    knee[:, 1] += 0.023
    for i, edge in enumerate(ring):
        prev = ring[i - 1]
        p, q = knee[i - 1], knee[i]
        s.panel("body", "leaf", [hub, p, (p + q) / 2, q], (0, 1, 0))
        s.panel("body", "leaf", [p, prev, edge, q], (0, 1, 0))
        lining = np.array([hub, prev, (prev + edge) / 2, edge]) + underside
        s.panel("body", "lining", lining, (0, -1, 0))
        s.panel("body", "rim", [prev, edge, edge + underside, prev + underside], (prev + edge) / 2 - hub)


def _face(s):
    # The thin dark seam wraps around the lip, above the moving throat.
    s.loft(
        "head",
        "mask",
        [
            (0, 0.352, 0.405, 0.766, 0.478),
            (0, 0.389, 0.415, 0.826, 0.491),
            (0, 0.452, 0.397, 0.814, 0.468),
            (0, 0.498, 0.354, 0.767, 0.430),
            (0, 0.541, 0.303, 0.623, 0.337),
            (0, 0.552, 0.281, 0.376, 0.207),
        ],
        axis=1,
        cut=0.39,
    )
    s.loft(
        "head",
        "mouth",
        [
            (0, 0.324, 0.406, 0.758, 0.465),
            (0, 0.351, 0.417, 0.793, 0.490),
            (0, 0.368, 0.408, 0.785, 0.480),
        ],
        axis=1,
        cut=0.38,
    )
    s.loft(
        "head",
        "chin",
        [
            (0, 0.223, 0.374, 0.568, 0.348),
            (0, 0.293, 0.403, 0.722, 0.448),
            (0, 0.333, 0.412, 0.772, 0.475),
            (0, 0.342, 0.400, 0.692, 0.442),
        ],
        axis=1,
        cut=0.41,
    )
    s.loft(
        "throat",
        "sac",
        [
            (0, 0.102, 0.434, 0.311, 0.180),
            (0, 0.134, 0.448, 0.457, 0.277),
            (0, 0.201, 0.456, 0.541, 0.319),
            (0, 0.267, 0.448, 0.539, 0.321),
            (0, 0.308, 0.421, 0.430, 0.295),
        ],
        axis=1,
        cut=0.41,
    )
    for side in (-1, 1):
        s.loft(
            "head",
            "cheek",
            [
                (0.278 * side, 0.331, 0.162, 0.136, 0.134),
                (0.310 * side, 0.342, 0.291, 0.242, 0.248),
                (0.329 * side, 0.327, 0.397, 0.221, 0.246),
                (0.324 * side, 0.305, 0.486, 0.160, 0.156),
                (0.296 * side, 0.315, 0.540, 0.090, 0.099),
            ],
            cut=0.38,
        )
        s.loft(
            "head",
            ["mask", "nose"],
            [
                (0.117 * side, 0.455, 0.591, 0.103, 0.066),
                (0.113 * side, 0.467, 0.626, 0.068, 0.043),
                (0.110 * side, 0.459, 0.642, 0.045, 0.024),
            ],
            cut=0.30,
            fine=True,
        )


def _eye(s, side):
    # The hood continues down into the cheek; the iris is tilted outwards.
    s.loft(
        "head",
        "hood",
        [
            (0.280 * side, 0.414, 0.363, 0.298, 0.295),
            (0.283 * side, 0.503, 0.360, 0.319, 0.319),
            (0.288 * side, 0.603, 0.361, 0.302, 0.306),
            (0.279 * side, 0.685, 0.370, 0.252, 0.270),
            (0.269 * side, 0.725, 0.377, 0.170, 0.194),
            (0.261 * side, 0.736, 0.350, 0.110, 0.082),
        ],
        axis=1,
        cut=0.39,
    )

    def point(u, v, depth):
        return (side * (0.292 + u), 0.586 + v, 0.585 - 0.45 * u + depth)

    outline = [
        (-0.111, -0.057),
        (-0.071, -0.099),
        (0.063, -0.099),
        (0.111, -0.054),
        (0.111, 0.053),
        (0.063, 0.104),
        (-0.063, 0.104),
        (-0.111, 0.059),
    ]
    # Continuous rings close the gap between the angled lens and the flat hood.
    ring = [(side * (0.278 + 1.24 * u), 0.573 + 1.25 * v, 0.390) for u, v in outline]
    for mat, scale, depth in (("hood", 1.24, -0.034), ("socket", 1.09, -0.008), ("eyes", 0.95, 0.004)):
        front = [point(u * scale, v * scale, depth) for u, v in outline]
        for i, (u, v) in enumerate(outline):
            s.panel("head", mat, [ring[i - 1], ring[i], front[i], front[i - 1]], (side * u, v, 0.035))
        ring = front
    for indices in ((7, 0, 1, 2), (7, 2, 3, 4), (7, 4, 5, 6)):
        s.panel("head", "eyes", [ring[i] for i in indices], (side * 0.45, 0, 1), light=True)
    s.panel(
        "head",
        "spark",
        [point(u, v, 0.006) for u, v in ((-0.059, 0.008), (-0.030, 0.008), (-0.030, 0.037), (-0.059, 0.037))],
        (side * 0.45, 0, 1),
        light=True,
    )


def _legs(s, side, name):
    front, rear = f"leg_{name}_0", f"leg_{name}_1"
    s.loft(
        front,
        "arm",
        [
            (0.312 * side, 0.383, 0.317, 0.156, 0.168),
            (0.361 * side, 0.302, 0.291, 0.175, 0.183),
            (0.434 * side, 0.212, 0.236, 0.144, 0.161),
            (0.443 * side, 0.152, 0.242, 0.116, 0.108),
            (0.447 * side, 0.131, 0.253, 0.082, 0.083),
        ],
        axis=1,
        cut=0.33,
    )
    s.loft(
        "shin_" + front,
        "forearm",
        [
            (0.446 * side, 0.167, 0.191, 0.084, 0.088),
            (0.447 * side, 0.164, 0.268, 0.130, 0.133),
            (0.428 * side, 0.119, 0.394, 0.131, 0.126),
            (0.395 * side, 0.057, 0.517, 0.083, 0.094),
            (0.395 * side, 0.048, 0.586, 0.093, 0.070),
        ],
        cut=0.32,
    )
    s.loft(
        rear,
        "haunch",
        [
            (0.311 * side, 0.341, -0.407, 0.108, 0.153),
            (0.363 * side, 0.362, -0.309, 0.263, 0.271),
            (0.445 * side, 0.347, -0.182, 0.342, 0.329),
            (0.509 * side, 0.301, -0.065, 0.317, 0.296),
            (0.539 * side, 0.259, 0.022, 0.265, 0.227),
            (0.554 * side, 0.224, 0.089, 0.166, 0.152),
            (0.557 * side, 0.211, 0.103, 0.103, 0.093),
        ],
        cut=0.37,
    )
    s.loft(
        "shin_" + rear,
        "calf",
        [
            (0.528 * side, 0.079, -0.428, 0.097, 0.108),
            (0.538 * side, 0.077, -0.360, 0.142, 0.142),
            (0.548 * side, 0.107, -0.257, 0.147, 0.165),
            (0.568 * side, 0.144, -0.131, 0.177, 0.171),
            (0.554 * side, 0.194, -0.021, 0.191, 0.174),
            (0.536 * side, 0.234, 0.051, 0.163, 0.146),
        ],
        cut=0.35,
    )
    _foot(s, "sole_" + front, side, False)
    _foot(s, "sole_" + rear, side, True)


def _foot(s, bone, side, rear):
    x, _, z = s.rig.bones[bone]["origin"]
    span = 1.16 if rear else 1

    # Fan out sideways while maintaining the original reach on landing.
    def row(u, y, v, w, h):
        return x + side * span * u, y, z + 0.96 * v, span * w, h

    s.loft(
        bone,
        "palm",
        [
            row(0, 0.060 if rear else 0.049, -0.036, 0.093, 0.078),
            row(0.008, 0.043, 0.039, 0.148, 0.086),
            row(0.021, 0.032, 0.110, 0.178, 0.064),
            row(0.025, 0.025, 0.144, 0.129, 0.047),
        ],
        cut=0.32,
    )
    for digit in (-1, 0, 1):
        tip = 0.034 + 0.121 * digit
        reach = 0.257 if digit == 0 else 0.215
        s.loft(
            bone,
            ["digit", "pad", "pad"],
            [
                row(0.014 + 0.049 * digit, 0.038, 0.072, 0.052, 0.046),
                row(tip - 0.010 * digit, 0.023, reach - 0.053, 0.038, 0.043),
                row(tip, 0.027, reach - 0.026, 0.065, 0.054),
                row(tip, 0.019, reach, 0.047, 0.038),
            ],
            cut=0.30,
        )
    for gap in (-1, 1):
        web = [
            row(u, 0.025, v, 0, 0)[:3]
            for u, v in ((0.022, 0.095), (0.020 + 0.063 * gap, 0.082), (0.034 + 0.112 * gap, 0.192), (0.033, 0.218))
        ]
        s.prism(bone, "web", web, (0, -0.015, 0))


def _leaf_tones(x, z):
    """Radial ribs and smaller veins following the folds on either side."""
    u, v = x / 0.38, (z + 0.180) / 0.35
    radius = np.hypot(u, v)
    angle = np.arctan2(u, v)
    sector = np.rint(angle * 6 / np.pi)
    delta = angle - sector * (np.pi / 6)
    across = radius * np.sin(delta)
    along = radius * np.cos(delta)
    branch = (along - 0.82 * np.abs(across) + 0.035 * sector) % 0.216
    tone = np.where(across > 0, 3, 2)
    tone += (radius < 0.57) | ((branch < 0.051) & (radius > 0.4))
    tone[branch < 0.023] = 5
    tone[(across > -0.057) & (across < -0.016)] = 1
    tone[np.abs(across) < 0.023] = 6
    tone[(radius < 0.16) | (radius > 0.96)] = 5
    tone[radius < 0.09] = 7
    return tone


def _spots(u, v, patches):
    """Signed distance to the closest patch, with its own width and height."""
    return np.minimum.reduce([((u - a) / w) ** 2 + ((v - b) / h) ** 2 for a, b, w, h in patches])


def paint(mat, points, normals):
    x, y, z = points.T
    x = np.abs(x)
    ny = normals[:, 1]
    # Use the same rest-space pixel grid across facets. A few wet scales catch
    # a much brighter reflection than the matte green of the adjoining skin.
    i = np.floor((x + 0.58 * z) * 47).astype(int)
    j = np.floor((y - 0.29 * z) * 52).astype(int)
    grain = (i * 73 + j * 113 + i * j * 17) % 37
    fleck = ((i // 2) * 61 + (j // 2) * 39 + (i // 2) * (j // 2) * 5) % 31
    noise = np.where(fleck < 6, -6, np.where(fleck > 24, 7, 0)) + (grain % 5 - 2) * 2
    offset = noise * 0.0011
    green = ("102e31", "194743", "286157", "388064", "599960", "88b769", "b6d77d", "e3f8b3")
    cream = ("403d2d", "78613b", "a4874e", "c2a866", "dcc47d", "ecdc9c", "fbecb6", "fffae0")
    leaf = ("103c37", "1b573b", "2b7546", "448c49", "68a947", "8dc455", "b0d969", "e7f599")
    palette = green
    tone = np.full(len(y), 3)
    if mat in ("leaf", "lining", "rim", "stalk"):
        palette = leaf
        tone = _leaf_tones(x, z)
        if mat == "lining":
            tone = np.maximum(0, tone - 3)
        elif mat == "rim":
            tone = np.where(ny < -0.15, 2, 5)
        elif mat == "stalk":
            tone = np.where(y > 0.641, 4, 2)
    elif mat == "eyes":
        palette = ("0c1922", "253336", "8e4e21", "d7801b", "f4ad25", "ffcf3e", "ffee79", "fff6bc")
        u, v = x - 0.292, y - 0.586
        ring = np.maximum(np.abs(u) / 0.102, np.abs(v) / 0.094)
        tone = np.where(v > 0.060, 5, 6)
        tone[v < -0.045] = 7
        tone[ring > 0.84] -= 1
        tone[normals[:, 2] < 0.8] = 4
        pupil = (np.abs(u) < 0.077) & (np.abs(v + 0.006) < 0.034) & (np.abs(u) + np.abs(v + 0.006) < 0.096)
        tone[pupil] = 0
        tone[pupil & (v > 0.011)] = 1
        tone[(u > 0.052) & (u < 0.070) & (v < -0.023) & (v > -0.041)] = 7
        noise = noise * 0.25
    elif mat in ("spark", "socket", "mouth", "nose"):
        palette = ("102328", "1d3633", "2b4337", "fffef1")
        tone[:] = 3 if mat == "spark" else 0
        if mat == "mouth":
            tone[ny < -0.35] = 1
        noise = noise * 0.25
    elif mat in ("sac", "chin", "pad", "web"):
        palette = cream
        if mat == "sac":
            fold = y + 0.33 * x + offset
            tone[:] = 5
            tone[(fold < 0.163) | (x > 0.201)] = 4
            tone[(fold < 0.129) | (y > 0.25 + offset)] = 3
            tone[(fold > 0.204) & (fold < 0.241) & (x < 0.17)] = 6
            tone[(fold > 0.217) & (fold < 0.239) & (x < 0.11)] = 7
        elif mat == "chin":
            tone = np.where(y > 0.295 + offset, 6, 4)
            tone[y > 0.318 + offset] = 5
        elif mat == "pad":
            tone = np.where(y > 0.036, 6, 4)
            tone[y < 0.012] = 2
        else:
            tone = np.where(ny > 0, 3, 2)
    else:
        patches = None
        if mat == "mask":
            ridge = y + 0.09 * x + offset
            tone[ridge > 0.438] = 4
            tone[ridge > 0.5] = 5
            tone[ridge > 0.549] = 4
            tone[y < 0.384 + offset] = 5
            tone[(x > 0.298) & (z < 0.527)] = 1
            tone[(x > 0.188) & (y > 0.407 + offset) & (y < 0.435 + offset)] = 6
            tone[(x < 0.017 + 0.11 * (0.585 - z) + offset) & (y > 0.452) & (z < 0.598)] = 6
        elif mat == "hood":
            line = y + 0.37 * (z - 0.33) + offset
            tone[:] = 2
            tone[line < 0.488] = 1
            tone[line > 0.595] = 3
            tone[line > 0.666] = 4
            tone[line > 0.709] = 5
            tone[(line > 0.724) & (z > 0.382)] = 6
            patches = _spots(
                z, y, [(0.345, 0.554, 0.059, 0.038), (0.292, 0.600, 0.022, 0.013), (0.409, 0.671, 0.027, 0.016)]
            )
        elif mat == "cheek":
            ridge = y - 0.17 * (z - 0.394) + offset
            tone[:] = 1
            tone[ridge < 0.377] = 4
            tone[ridge < 0.338] = 5
            tone[ridge < 0.265] = 3
            patches = _spots(z, y, [(0.371, 0.313, 0.028, 0.020), (0.306, 0.297, 0.016, 0.013)])
        elif mat == "mantle":
            ridge = y - 0.09 * np.cos(z * 5) + offset
            tone[ridge > 0.389] = 4
            tone[(ridge > 0.385) & (ridge < 0.43)] = 5
            tone[ridge < 0.302] = 1
            tone[y < 0.233 + offset] = 3
            tone[y < 0.177 + offset] = 5
            patches = _spots(
                z,
                y,
                [
                    (0.142, 0.409, 0.052, 0.032),
                    (0.062, 0.376, 0.024, 0.020),
                    (-0.129, 0.445, 0.066, 0.037),
                    (-0.313, 0.414, 0.058, 0.041),
                    (-0.441, 0.333, 0.040, 0.037),
                ],
            )
        elif mat in ("haunch", "calf", "forearm", "arm"):
            stripe = y + 0.45 * z if mat in ("haunch", "forearm") else y - 0.32 * z
            tone[ny > 0.35] = 4
            tone[ny < -0.35] = 2
            if mat == "haunch":
                tone[(stripe > 0.296 + offset) & (stripe < 0.349 + offset)] = 5
                tone[stripe < 0.183 + offset] = 2
                patches = _spots(
                    z,
                    y,
                    [
                        (-0.238, 0.402, 0.068, 0.043),
                        (-0.102, 0.347, 0.061, 0.044),
                        (-0.058, 0.282, 0.027, 0.019),
                        (0.018, 0.246, 0.030, 0.023),
                    ],
                )
            else:
                bars = (z + 0.69 * y + offset) % 0.148
                tone[bars < 0.036] = 2
                tone[(bars > 0.032) & (bars < 0.053) & (ny > 0.12)] = 5
        elif mat in ("palm", "digit"):
            tone = np.where(ny > 0.45, 5, 3)
            tone[y < 0.019] = 2
        if patches is not None:
            tone[patches < 1.32 + offset * 18] = 5
            tone[patches < 0.87 + offset * 15] = 1
            tone[(patches < 0.49) & (grain > 15)] = 2
        wet = (ny > 0.56) & (fleck >= 28) & (grain > 21)
        tone[wet] = np.minimum(tone[wet] + 2, 7)
    colors = np.array([list(bytes.fromhex(code)) for code in palette])
    return np.clip(colors[tone] + noise[:, None], 0, 255).astype(np.uint8)
