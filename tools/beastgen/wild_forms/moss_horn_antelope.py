"""苔角雪羚：弓形苔角、雪白颈鬃与斜列的冬毛斑。坐标为原野兽骨架的静止姿势。"""

import itertools

import numpy as np


def sculpt(s):
    s.density = 58
    # The hollow behind the last ribs separates the deep brisket from the haunches.
    s.loft(
        "body",
        "coat",
        [
            (0, 0.826, -0.685, 0.288, 0.272),
            (0, 0.820, -0.552, 0.514, 0.469),
            (0, 0.846, -0.394, 0.521, 0.480),
            (0, 0.843, -0.203, 0.443, 0.421),
            (0, 0.805, 0.038, 0.482, 0.484),
            (0, 0.793, 0.249, 0.535, 0.564),
            (0, 0.810, 0.420, 0.542, 0.617),
            (0, 0.843, 0.552, 0.403, 0.489),
            (0, 0.858, 0.635, 0.257, 0.305),
        ],
        cut=0.37,
    )
    s.loft(
        "body",
        "neck",
        [
            (0, 0.733, 0.435, 0.405, 0.368),
            (0, 0.931, 0.450, 0.472, 0.458),
            (0, 1.064, 0.477, 0.384, 0.392),
            (0, 1.184, 0.536, 0.311, 0.333),
            (0, 1.301, 0.601, 0.274, 0.281),
            (0, 1.410, 0.658, 0.241, 0.247),
        ],
        axis=1,
        cut=0.36,
    )
    s.loft(
        "body",
        "bib",
        [
            (0, 0.569, 0.538, 0.058, 0.059),
            (0, 0.721, 0.597, 0.224, 0.142),
            (0, 0.892, 0.615, 0.277, 0.173),
            (0, 1.035, 0.624, 0.233, 0.154),
            (0, 1.167, 0.655, 0.202, 0.124),
            (0, 1.300, 0.697, 0.173, 0.107),
        ],
        axis=1,
        cut=0.32,
    )
    s.loft(
        "tail",
        "tail",
        [
            (0, 0.901, -0.549, 0.113, 0.130),
            (0, 0.897, -0.675, 0.152, 0.161),
            (0, 0.848, -0.775, 0.184, 0.160),
            (0, 0.782, -0.837, 0.097, 0.111),
            (0, 0.738, -0.861, 0.033, 0.036),
        ],
        cut=0.33,
    )

    _head(s)
    for sign, side in ((-1, "left"), (1, "right")):
        s.loft(
            "body",
            "frill",
            [
                (sign * 0.096, 1.212, 0.611, 0.086, 0.136),
                (sign * 0.140, 1.063, 0.581, 0.099, 0.181),
                (sign * 0.181, 0.938, 0.566, 0.114, 0.190),
                (sign * 0.211, 0.828, 0.529, 0.075, 0.127),
                (sign * 0.219, 0.737, 0.511, 0.025, 0.041),
            ],
            axis=1,
            cut=0.28,
            fine=True,
        )
        _ear(s, sign, "ear_" + side)
        _horn(s, sign)
        _eye(s, sign)
        _leg(s, sign, "leg_" + side + "_front", front=True)
        _leg(s, sign, "leg_" + side + "_back", front=False)


def _head(s):
    s.loft(
        "head",
        "mask",
        [
            (0, 1.388, 0.545, 0.194, 0.212),
            (0, 1.402, 0.640, 0.305, 0.324),
            (0, 1.396, 0.733, 0.352, 0.344),
            (0, 1.374, 0.870, 0.252, 0.298),
            (0, 1.329, 0.967, 0.193, 0.210),
            (0, 1.288, 1.054, 0.160, 0.139),
            (0, 1.264, 1.102, 0.148, 0.099),
        ],
        cut=0.36,
    )
    s.loft(
        "head",
        "nose",
        [
            (0, 1.283, 1.068, 0.143, 0.089),
            (0, 1.266, 1.114, 0.154, 0.085),
            (0, 1.258, 1.135, 0.124, 0.063),
        ],
        cut=0.32,
    )
    s.loft(
        "head",
        "lip",
        [
            (0, 1.232, 0.975, 0.145, 0.030),
            (0, 1.215, 1.059, 0.151, 0.023),
            (0, 1.213, 1.113, 0.123, 0.018),
        ],
        cut=0.24,
    )
    s.loft(
        "head",
        "chin",
        [
            (0, 1.269, 0.765, 0.209, 0.108),
            (0, 1.237, 0.929, 0.170, 0.086),
            (0, 1.195, 1.047, 0.140, 0.053),
            (0, 1.197, 1.107, 0.105, 0.029),
        ],
        cut=0.36,
    )
    # A single swept chin tuft leaves daylight between the jaw and the breast.
    s.loft(
        "head",
        "beard",
        [
            (0, 1.242, 0.942, 0.105, 0.134),
            (0, 1.180, 0.960, 0.085, 0.110),
            (0, 1.125, 0.920, 0.046, 0.053),
            (0, 1.093, 0.883, 0.015, 0.014),
        ],
        axis=1,
        cut=0.36,
    )
    for sign in (-1, 1):
        s.panel(
            "head",
            "nostril",
            [
                (sign * 0.021, 1.255, 1.137),
                (sign * 0.051, 1.258, 1.137),
                (sign * 0.056, 1.272, 1.137),
                (sign * 0.027, 1.270, 1.137),
            ],
            (0, 0, 1),
            fine=True,
        )


def _eye(s, sign):
    # Wrap the lids around the sloped cheek plane.  The pupil stays horizontal.
    def inset(mat, spans, offset, light=False):
        columns = []
        for z, low, high in spans:
            x = sign * (0.176 - (z - 0.733) * 0.050 / 0.137 + offset)
            columns.append(((x, low, z), (x, high, z)))
        for (a, b), (c, d) in itertools.pairwise(columns):
            s.panel("head", mat, [a, c, d, b], (sign, 0, 0.5), light=light)

    inset(
        "socket",
        [
            (0.735, 1.398, 1.411),
            (0.765, 1.372, 1.436),
            (0.803, 1.364, 1.442),
            (0.836, 1.371, 1.434),
            (0.865, 1.387, 1.400),
        ],
        0.004,
    )
    inset(
        "eyes",
        [
            (0.750, 1.396, 1.409),
            (0.772, 1.378, 1.425),
            (0.803, 1.373, 1.430),
            (0.832, 1.380, 1.423),
            (0.852, 1.390, 1.401),
        ],
        0.007,
    )
    inset(
        "pupil", [(0.764, 1.394, 1.410), (0.783, 1.385, 1.421), (0.817, 1.386, 1.418), (0.833, 1.395, 1.407)], 0.010
    )
    inset("spark", [(0.809, 1.403, 1.422), (0.828, 1.403, 1.422)], 0.013, light=True)


def _ear(s, sign, bone):
    s.loft(
        bone,
        "ear",
        [
            (sign * 0.110, 1.425, 0.642, 0.094, 0.096),
            (sign * 0.227, 1.483, 0.577, 0.140, 0.103),
            (sign * 0.312, 1.546, 0.490, 0.119, 0.086),
            (sign * 0.399, 1.635, 0.399, 0.026, 0.036),
        ],
        axis=0,
        cut=0.27,
    )
    s.prism(
        bone,
        "ear_in",
        [
            (sign * 0.178, 1.463, 0.668),
            (sign * 0.241, 1.442, 0.624),
            (sign * 0.311, 1.520, 0.541),
            (sign * 0.369, 1.607, 0.466),
            (sign * 0.273, 1.547, 0.593),
        ],
        (0, 0, -0.042),
    )


def _horn(s, sign):
    # Raised growth lips are part of the horn wall, so no gap can open on a head turn.
    rows = [(sign * 0.098, 1.498, 0.705, 0.132, 0.157)]
    styles = []
    for x, y, z, width in (
        (0.136, 1.608, 0.655, 0.109),
        (0.185, 1.705, 0.587, 0.094),
        (0.226, 1.807, 0.505, 0.081),
        (0.257, 1.904, 0.435, 0.068),
        (0.270, 1.993, 0.387, 0.056),
    ):
        rows.extend(
            [
                (sign * x, y, z, width * 1.20, width * 1.48),
                (sign * x, y + 0.012, z - 0.002, width * 1.19, width * 1.45),
                (sign * x, y + 0.025, z - 0.012, width * 0.91, width * 1.12),
            ]
        )
        styles.extend(["horn", "ring", "rim"])
    rows.extend(
        [
            (sign * 0.258, 2.096, 0.356, 0.046, 0.064),
            (sign * 0.231, 2.163, 0.373, 0.035, 0.045),
            (sign * 0.195, 2.218, 0.420, 0.012, 0.014),
        ]
    )
    s.loft("head", styles + ["horn", "ivory", "ivory"], rows, axis=1, cut=0.37)


def _leg(s, sign, bone, *, front):
    # Keep the forearm almost vertical under the brisket. The hind shank
    # sweeps back to a high hock, leaving a long, slender cannon above the hoof.
    if front:
        upper = [
            (0.175, 0.986, 0.361, 0.130, 0.168),
            (0.207, 0.850, 0.389, 0.186, 0.275),
            (0.226, 0.702, 0.407, 0.177, 0.226),
            (0.239, 0.564, 0.389, 0.132, 0.158),
            (0.249, 0.448, 0.385, 0.106, 0.122),
            (0.250, 0.397, 0.391, 0.076, 0.085),
        ]
        lower = [
            (0.248, 0.476, 0.384, 0.090, 0.099),
            (0.250, 0.435, 0.386, 0.105, 0.120),
            (0.252, 0.372, 0.394, 0.087, 0.097),
            (0.254, 0.298, 0.401, 0.074, 0.082),
            (0.257, 0.166, 0.409, 0.068, 0.080),
            (0.257, 0.125, 0.413, 0.084, 0.093),
            (0.257, 0.072, 0.441, 0.087, 0.096),
        ]
    else:
        upper = [
            (0.168, 1.010, -0.474, 0.154, 0.170),
            (0.204, 0.893, -0.475, 0.208, 0.300),
            (0.224, 0.758, -0.468, 0.214, 0.350),
            (0.232, 0.645, -0.436, 0.189, 0.295),
            (0.242, 0.542, -0.395, 0.148, 0.211),
            (0.249, 0.470, -0.377, 0.125, 0.162),
            (0.250, 0.404, -0.390, 0.093, 0.111),
        ]
        lower = [
            (0.247, 0.495, -0.372, 0.105, 0.128),
            (0.249, 0.444, -0.380, 0.116, 0.150),
            (0.251, 0.392, -0.421, 0.103, 0.139),
            (0.252, 0.346, -0.463, 0.090, 0.112),
            (0.253, 0.308, -0.471, 0.079, 0.090),
            (0.256, 0.184, -0.462, 0.068, 0.077),
            (0.257, 0.133, -0.461, 0.083, 0.094),
            (0.257, 0.072, -0.437, 0.086, 0.096),
        ]
    for joint, rows in ((bone, upper), ("shin_" + bone, lower)):
        s.loft(joint, "leg", [(sign * x, y, z, w, d) for x, y, z, w, d in rows], axis=1, cut=0.34)

    foot = "sole_" + bone
    x, _, z = s.rig.bones[foot]["origin"]
    s.loft(
        foot,
        "hoof",
        [
            (x, 0.099, z - 0.007, 0.085, 0.088),
            (x, 0.054, z + 0.003, 0.125, 0.120),
            (x, 0.003, z + 0.006, 0.129, 0.130),
        ],
        axis=1,
        cut=0.23,
    )
    for toe in (-1, 1):
        s.loft(
            foot,
            "toe",
            [
                (x + toe * 0.025, 0.071, z + 0.033, 0.053, 0.069),
                (x + toe * 0.034, 0.035, z + 0.068, 0.062, 0.099),
                (x + toe * 0.037, 0.000, z + 0.076, 0.059, 0.112),
            ],
            axis=1,
            cut=0.22,
        )


_PALETTE = {
    "snow": "fffdf0",
    "milk": "f0f0e1",
    "fleece": "dce3dc",
    "silver": "c6d1cf",
    "grey": "aabdbd",
    "ash": "829798",
    "slate": "5b7377",
    "pine": "384e50",
    "ink": "1c2a2c",
    "black": "101921",
    "umber": "645750",
    "rose": "c09279",
    "peat": "253931",
    "moss": "456241",
    "lichen": "749447",
    "fern": "a5bb63",
    "lime": "d5db8d",
    "bone": "f0dfad",
    "light": "fffbe5",
    "hazel": "99653d",
    "iris": "633f2b",
    "coffee": "39251e",
    "pupil": "180f0f",
}


def _grain(u, v):
    h = (u * 19349663) ^ (v * 73856093)
    h = (h ^ (h >> 13)) * 1274126177
    return ((h ^ (h >> 16)) & 255) / 255.0


def paint(mat, points, normals):
    """Sample the same winter coat in rest space for both levels of detail."""
    x, y, z = points.T
    x = np.abs(x)
    _, ny, nz = normals.T
    # Short, staggered tufts lean back across the ribs. Quantised edges line
    # up on neighbouring charts, including the flanks and moving shoulders.
    u = np.floor((z + 0.61 * x - 0.67 * y) * 48).astype(int)
    v = np.floor((y - 0.19 * x + 0.21 * z) * 48).astype(int)
    patch = _grain((u + 2 * (v // 5)) // 5, v // 5)
    lock = _grain(u // 2, (v + u // 3) // 3)
    edge = 0.036 * (patch - 0.5) + 0.026 * (lock - 0.5)
    stroke = (v + (patch * 5).astype(int) + abs(u % 6 - 3)) % 7
    grain = np.floor(3 * patch) * 6 + np.floor(4 * lock) * 5 - 13 + np.where(stroke == 0, 7, 0)
    rgb = np.empty(points.shape, dtype=float)

    def fill(tone, region=slice(None)):
        rgb[region] = tuple(bytes.fromhex(_PALETTE[tone]))

    if mat == "coat":
        line = 0.934 + 0.036 * np.cos(5 * z + 1.35) - 0.12 * x + edge
        fill("fleece")
        fill("silver", y > line - 0.069)
        fill("grey", y > line + 0.027)
        fill("ash", y > line + 0.081)
        fill("slate", (x < 0.093 + edge) & (y > 0.987))
        flank = y + 0.275 * z - edge
        fill("grey", (flank > 0.733) & (flank < 0.816))
        fill("milk", flank < 0.719)
        fill("snow", flank < 0.663)
        # Four tapering snowy marks rise towards the rump, as on the old hide.
        for i in range(4):
            dz = z - (0.212 - 0.144 * i)
            dy = y - (0.735 + 0.041 * i) + 0.16 * dz
            spot = abs(dz) / (0.063 - 0.003 * i) + abs(dy) / 0.054
            fill("ash", (spot < 1.3) & (dy < 0))
            fill("snow", spot < 1.04)
    elif mat in ("neck", "frill", "bib"):
        sweep = z - 0.46 * (y - 0.925) - edge
        fill("silver")
        fill("grey", sweep < 0.43)
        fill("ash", sweep < 0.344)
        fill("slate", (sweep < 0.281) & (x < 0.095))
        fill("fleece", sweep > 0.476)
        fill("milk", sweep > 0.542)
        if mat == "bib":
            fill("snow", x < 0.083 + edge)
            fill("silver", x > 0.123 + edge)
            fill("fleece", abs(y - 0.767 - 1.2 * x) < 0.029 + edge)
        if mat == "frill":
            fill("milk", sweep > 0.43)
            fill("snow", y < 0.929 + edge)
    elif mat == "tail":
        fill("grey")
        fill("slate", y > 0.889 + edge + 0.42 * (z + 0.715))
        fill("milk", (ny < -0.16) | (z < -0.766 + edge))
        fill("snow", z < -0.820 + edge)
    elif mat == "leg":
        slope = y - edge + 0.068 * nz
        fill("silver")
        fill("grey", slope > 0.865)
        fill("ash", slope > 0.962)
        fill("fleece", slope < 0.748)
        fill("milk", slope < 0.627)
        fill("ash", slope < 0.504)
        fill("slate", slope < 0.436)
        fill("pine", slope < 0.341)
        fill("ink", (slope < 0.248) & (nz < -0.18))
        cuff = y - edge * 0.5 + 0.021 * nz
        fill("grey", (cuff < 0.195) & (cuff > 0.148))
        fill("fleece", (cuff < 0.187) & (cuff > 0.158) & (nz > -0.22))
    elif mat in ("hoof", "toe"):
        fill("ink")
        fill("pine", ny > 0.18)
        fill("slate", (nz > 0.25) & (ny > 0.22))
        fill("black", y < 0.021)
        grain *= 0.5
    elif mat == "mask":
        fill("fleece")
        fill("silver", y > 1.355 + edge)
        fill("grey", y > 1.435 + edge)
        fill("ash", (y > 1.502 + edge) & (x > 0.067))
        fill("milk", (x < 0.062 + edge * 0.4) | (y < 1.293 + edge))
        fill("snow", (x < 0.035 + edge * 0.25) & (z > 0.786))
        tear = y - (1.373 - 0.70 * (z - 0.850))
        fill("ash", (abs(tear) < 0.035 + edge * 0.4) & (x > 0.072) & (z > 0.822))
        fill("slate", (abs(tear) < 0.016) & (x > 0.075) & (z > 0.832))
        orbit = ((y - 1.401) / 0.059) ** 2 + ((z - 0.797) / 0.101) ** 2
        fill("milk", (orbit < 1.42 + edge * 8) & (y > 1.400) & (x > 0.111))
        fill("snow", (orbit < 1.11 + edge * 5) & (y < 1.404) & (x > 0.117))
        fill("ash", orbit < 0.62)
        fill("silver", (y < 1.269) & (z > 1.043))
    elif mat in ("chin", "beard"):
        fill("milk")
        fill("snow", ny > -0.22)
        fill("silver", ny < -0.51)
        if mat == "beard":
            fill("fleece", (x > 0.030 + edge * 0.5) | (nz < -0.36))
    elif mat == "ear":
        fill("slate")
        fill("fleece", (y < 1.546 + edge) & (nz > -0.06))
        fill("pine", x > 0.333 + edge)
        fill("snow", x > 0.378)
    elif mat == "ear_in":
        fill("umber")
        fill("rose", x < 0.295 + edge)
        fill("milk", x < 0.229 + edge)
    elif mat in ("horn", "ring", "rim"):
        # A pale leading keel and darker trailing edge follow the ridges.
        fill("peat")
        fill("moss", nz > -0.52)
        fill("lichen", (nz > 0.42) | ((lock > 0.66) & (nz > -0.4)))
        fill("fern", (nz > 0.83) & (patch > 0.33))
        fill("pine", (y < 1.575 + edge) & (nz < 0.44))
        if mat == "ring":
            fill("moss")
            fill("lichen", nz > -0.35)
            fill("fern", nz > 0.60)
        elif mat == "rim":
            fill("lichen")
            fill("fern", nz > -0.38)
            fill("lime", nz > 0.50)
        grain *= 1.4
    elif mat == "ivory":
        fill("bone")
        fill("light", (ny > 0.22) | (y > 2.178))
    elif mat == "nose":
        fill("pine")
        fill("slate", ny > 0.49)
        fill("ink", ny < -0.18)
    elif mat == "eyes":
        fill("iris")
        fill("hazel", y < 1.387)
        fill("coffee", y > 1.413)
        grain *= 0
    elif mat == "socket":
        fill("pupil")
        fill("umber", y < 1.378)
        grain *= 0
    else:
        fill({"spark": "light", "pupil": "pupil", "lip": "ink", "nostril": "black"}[mat])
        grain *= 0

    return np.clip(rgb + grain[:, None], 0, 255).astype(np.uint8)
