"""苇沼咬鳖：软甲外缘、浮苇和随咬击伸缩的斑颈。"""

import itertools
from math import cos, pi, sin

import numpy as np

from tools.beastgen.field_rig import SIDES
from tools.beastgen.field_wildlife import leg_id


def sculpt(s):
    _shell(s)
    _head(s)
    s.loft(
        "tail",
        "skin",
        [
            (0, 0.29, -0.665, 0.34, 0.29),
            (0, 0.235, -0.88, 0.24, 0.212),
            (0.028, 0.168, -1.051, 0.139, 0.132),
            (0.073, 0.133, -1.186, 0.074, 0.071),
            (0.147, 0.137, -1.269, 0.018, 0.024),
        ],
        cut=0.36,
        cap=(False, True),
    )
    for sign, side in SIDES:
        _rushes(s, sign, "reed_" + side)
        for row in (0, 1):
            _limb(s, sign, row)


def _shell(s):
    # The same rim and dome are visible at both distances. Lift the leading lip
    # over the nape; the wider aft half droops towards the root of the tail.
    rings = []
    sectors = 16
    # Homothetic loops keep the faces planar even across the angled lip.
    for y, depth in [
        (0.179, 0.49),
        (0.236, 0.631),
        (0.367, 0.733),
        (0.483, 0.794),
        (0.506, 0.872),
        (0.553, 0.909),
        (0.619, 0.886),
        (0.673, 0.826),
        (0.829, 0.737),
        (0.97, 0.531),
        (1.034, 0.309),
        (1.054, 0.155),
    ]:
        ring = []
        for i in range(sectors):
            angle = (i + 0.5) * 2 * pi / sectors
            front = cos(angle)
            x = 0.854 * depth * sin(angle) * (1 - 0.087 * front)
            z = depth * front - 0.178
            ring.append((x, y + 0.087 * depth * front, z))
        rings.append(ring)
    styles = [
        "belly",
        "belly",
        "fold",
        "edge",
        "edge",
        "rim",
        "rim",
        "carapace",
        "carapace",
        "carapace",
        "carapace",
    ]
    for lo, hi, mat in zip(rings, rings[1:], styles):
        for i, (a, b) in enumerate(zip(lo, hi)):
            s.panel("body", mat, [lo[i - 1], a, b, hi[i - 1]], (a[0], 0, a[2] + 0.178))
    for ring, dy, mat in [(rings[0], -1, "belly"), (rings[-1], 1, "carapace")]:
        for i in range(1, sectors // 2):
            s.panel("body", mat, [ring[i - 1], ring[i], ring[-i - 1], ring[-i]], (0, dy, 0))


def _head(s):
    # The head translates .72 blocks on the strike. Its narrow root runs back
    # into the body sleeve so the exposed throat stays continuous in mid-stroke.
    s.loft(
        "body",
        "collar",
        [
            (0, 0.38, 0.155, 0.747, 0.446),
            (0, 0.392, 0.44, 0.65, 0.458),
            (0, 0.414, 0.575, 0.539, 0.392),
            (0, 0.449, 0.669, 0.44, 0.3),
            (0, 0.489, 0.732, 0.326, 0.185),
            (0, 0.517, 0.769, 0.22, 0.094),
        ],
        cut=0.39,
        cap=(False, True),
    )
    s.loft(
        "head",
        "neck",
        [
            (0, 0.245, -0.183, 0.269, 0.162),
            (0, 0.272, 0.033, 0.348, 0.262),
            (0, 0.347, 0.267, 0.385, 0.303),
            (0, 0.387, 0.486, 0.352, 0.29),
            (0, 0.395, 0.703, 0.374, 0.321),
            (0, 0.407, 0.882, 0.44, 0.348),
            (0, 0.4, 0.98, 0.451, 0.29),
        ],
        cut=0.42,
        cap=(True, False),
    )
    s.loft(
        "head",
        "skull",
        [
            (0, 0.415, 0.764, 0.33, 0.289),
            (0, 0.423, 0.908, 0.566, 0.407),
            (0, 0.46, 1.045, 0.623, 0.36),
            (0, 0.443, 1.131, 0.524, 0.284),
            (0, 0.427, 1.236, 0.315, 0.202),
            (0, 0.426, 1.337, 0.211, 0.154),
        ],
        cut=0.37,
    )
    # Hooked upper bill and a nested lower blade with a separate oral surface.
    s.loft(
        "head",
        "bill",
        [
            (0, 0.372, 0.985, 0.51, 0.139),
            (0, 0.366, 1.143, 0.519, 0.124),
            (0, 0.373, 1.269, 0.348, 0.123),
            (0, 0.387, 1.354, 0.225, 0.179),
            (0, 0.338, 1.415, 0.112, 0.148),
            (0, 0.294, 1.419, 0.067, 0.063),
        ],
        cut=0.28,
    )
    s.loft(
        "head",
        "nose",
        [
            (0, 0.463, 1.21, 0.237, 0.117),
            (0, 0.465, 1.315, 0.19, 0.113),
            (0, 0.483, 1.392, 0.155, 0.105),
        ],
        cut=0.34,
    )
    s.loft(
        "head",
        "mouth",
        [
            (0, 0.312, 0.911, 0.426, 0.069),
            (0, 0.305, 1.118, 0.478, 0.053),
            (0, 0.312, 1.284, 0.285, 0.05),
            (0, 0.324, 1.37, 0.139, 0.041),
        ],
        cut=0.26,
    )
    s.loft(
        "jaw",
        "chin",
        [
            (0, 0.274, 0.817, 0.342, 0.151),
            (0, 0.265, 0.97, 0.507, 0.181),
            (0, 0.244, 1.121, 0.492, 0.111),
            (0, 0.256, 1.248, 0.346, 0.106),
            (0, 0.278, 1.34, 0.167, 0.086),
        ],
        cut=0.37,
    )
    s.loft(
        "jaw",
        "tongue",
        [
            (0, 0.312, 0.927, 0.433, 0.082),
            (0, 0.303, 1.075, 0.448, 0.058),
            (0, 0.307, 1.236, 0.317, 0.046),
            (0, 0.313, 1.318, 0.16, 0.032),
        ],
        cut=0.33,
    )
    for sign, _ in SIDES:
        _eye(s, sign)
        s.panel(
            "head",
            "socket",
            [(sign * x, y, 1.395) for x, y in [(0.018, 0.457), (0.056, 0.465), (0.061, 0.503), (0.022, 0.498)]],
            (0, 0, 1),
        )
        s.loft(
            "head",
            "cheek",
            [
                (0.204 * sign, 0.409, 0.821, 0.063, 0.104),
                (0.253 * sign, 0.419, 0.958, 0.142, 0.207),
                (0.269 * sign, 0.407, 1.056, 0.125, 0.163),
                (0.231 * sign, 0.381, 1.147, 0.061, 0.086),
            ],
            cut=0.39,
        )


def _eye(s, sign):
    # Sloping orbital plane faces both forwards and outwards.
    def plane(x, y, offset=0):
        return (x * sign, y, 1.365 - 0.827 * x + offset)

    def patch(mat, outline, offset, lit=False):
        s.panel("head", mat, [plane(x, y, offset) for x, y in outline], (sign, 0, 1), light=lit)

    orbit = [(0.111, 0.518), (0.189, 0.429), (0.292, 0.455), (0.326, 0.611)]
    s.prism("head", "mask", [plane(x, y) for x, y in orbit], (-sign * 0.064, 0, -0.11))
    patch("socket", orbit, 0.003)
    patch("eyes", [(0.138, 0.516), (0.19, 0.451), (0.272, 0.47), (0.286, 0.568)], 0.007, True)
    patch("pupil", [(0.18, 0.539), (0.193, 0.449), (0.221, 0.456), (0.228, 0.55)], 0.011)
    patch("spark", [(0.176, 0.527), (0.176, 0.502), (0.201, 0.502), (0.201, 0.527)], 0.015, True)
    s.prism(
        "head",
        "brow",
        [
            plane(0.089, 0.508, 0.013),
            plane(0.32, 0.582, 0.013),
            plane(0.291, 0.653, 0.013),
            plane(0.126, 0.596, 0.013),
        ],
        (-sign * 0.037, 0, -0.167),
    )


def _limb(s, sign, row):
    arm = leg_id("leg_", sign, row)
    shin = "shin_" + arm
    sole = "sole_" + arm
    hip, knee, ankle = (np.array(s.rig.bones[b]["origin"]) for b in (arm, shin, sole))
    bend = 1 if row else -1

    def ring(origin, dx, dy, dz, width, depth):
        return (*tuple(origin + (sign * dx, dy, dz)), width, depth)

    s.loft(
        arm,
        "skin",
        [
            ring(hip, -0.131, 0.057, -bend * 0.035, 0.311, 0.347),
            ring(hip, 0.036, 0.013, 0, 0.294, 0.308),
            ring(knee, -0.052, 0.021, -bend * 0.038, 0.245, 0.284),
            ring(knee, 0.065, 0.006, 0.002, 0.166, 0.182),
        ],
        axis=0,
        cut=0.36,
        cap=(False, True),
    )
    s.loft(
        shin,
        "shank",
        [
            ring(knee, -0.009, 0.082, 0, 0.135, 0.182),
            ring(knee, 0.037, -0.008, 0, 0.231, 0.236),
            ring(ankle, -0.045, 0.061, bend * 0.073, 0.209, 0.232),
            ring(ankle, 0.003, -0.033, 0, 0.176, 0.171),
        ],
        axis=1,
        cut=0.35,
    )
    s.loft(
        sole,
        "foot",
        [
            ring(ankle, -0.043, -0.022, -0.116, 0.167, 0.107),
            ring(ankle, 0.008, -0.005, 0.006, 0.228, 0.161),
            ring(ankle, 0.044, -0.029, 0.114, 0.322, 0.11),
            ring(ankle, 0.06, -0.05, 0.225, 0.33, 0.064),
        ],
        cut=0.31,
    )
    for digit in (-1, 0, 1):
        dx = 0.062 + 0.109 * digit
        tip = 0.287 - abs(digit) * 0.035
        s.loft(
            sole,
            "digit",
            [
                ring(ankle, dx * 0.52, -0.007, 0.064, 0.089, 0.074),
                ring(ankle, dx, -0.037, 0.167, 0.098, 0.092),
                ring(ankle, dx * 1.15, -0.039, tip - 0.045, 0.078, 0.084),
            ],
            cut=0.28,
            fine=True,
            cap=(False, True),
        )
        s.loft(
            sole,
            "claw",
            [
                ring(ankle, dx * 1.09, -0.025, tip - 0.089, 0.076, 0.068),
                ring(ankle, dx * 1.19, -0.035, tip - 0.018, 0.058, 0.056),
                ring(ankle, dx * 1.22, -0.068, tip + 0.022, 0.027, 0.026),
            ],
            cut=0,
            cap=(False, True),
        )


def _rushes(s, sign, bone):
    # Each folded blade has a keel and two differently lit vanes.
    def blade(bind, root, mid, tip, width, fine=False):
        dx, _, dz = np.subtract(tip, root)
        side = np.array([dz, 0, -dx]) * width / np.hypot(dx, dz)
        ridge = np.add(mid, (0, width * 0.32, 0))
        for k in (-1, 1):
            sections = [(root, root + side * 0.24 * k), (ridge, mid + side * k), (tip, tip + side * 0.054 * k)]
            for (a, b), (c, d) in itertools.pairwise(sections):
                s.panel(bind, "blade" if k == 1 else "leaf", [a, b, d, c], (0, 1, 0), fine=fine)

    x, y, z = s.rig.bones[bone]["origin"]
    stem = np.array((x, y, z))
    lean = np.array((0.108 * sign, 0.318 if sign < 0 else 0.246, -0.111))

    def at(t):
        return stem + t * lean

    s.loft(
        bone, "reed", [(*at(-0.73), 0.069, 0.071), (*at(0.5), 0.044, 0.045), (*at(1), 0.027, 0.028)], axis=1, cut=0
    )
    s.loft(
        bone,
        "seed",
        [
            (*at(0.78), 0.043, 0.046),
            (*at(0.88), 0.077, 0.069),
            (*at(1.19), 0.064, 0.061),
            (*at(1.29), 0.027, 0.024),
        ],
        axis=1,
        cut=0.32,
    )
    blade(bone, at(0.19), at(0.38) + (0.137 * sign, 0.035, 0.063), at(0.41) + (0.311 * sign, -0.047, 0.052), 0.061)
    blade(
        bone, at(-0.21), at(0.23) + (-0.116 * sign, 0.022, 0.037), at(0.61) + (-0.213 * sign, 0.033, 0.084), 0.058
    )
    blade(
        bone, at(-0.31), at(0.009) + (0.056 * sign, 0.093, -0.136), at(0.07) + (0.14 * sign, 0.036, -0.345), 0.063
    )
    blade("body", (0.2 * sign, 0.964, -0.434), (0.41 * sign, 1.016, -0.203), (0.594 * sign, 0.823, 0.094), 0.101)
    blade("body", (0.238 * sign, 0.967, -0.378), (0.174 * sign, 1.085, -0.131), (0.112 * sign, 1.009, 0.219), 0.096)
    blade("body", (0.285 * sign, 0.946, -0.413), (0.45 * sign, 0.98, -0.543), (0.557 * sign, 0.742, -0.768), 0.094)


# Deep peat, river stone, old horn and fresh reed tips, from dark to light.
_COLORS = {
    "ink": "162020",
    "peat": "2f382f",
    "soil": "4f4936",
    "umber": "745738",
    "bark": "8b724b",
    "ochre": "b19356",
    "flax": "debc76",
    "ivory": "f2dba4",
    "pine": "253f38",
    "slate": "405849",
    "hide": "647257",
    "sage": "959969",
    "olive": "69733d",
    "moss": "475628",
    "rush": "93a847",
    "lime": "c4ce66",
    "red": "582e28",
    "rose": "a45b4b",
    "gold": "ffb528",
    "sun": "ffdf59",
    "white": "fffad0",
}


def _grain(a, b):
    key = (a * 10993) ^ (b * 55487)
    key = ((key >> 8) ^ key) * 83492791
    return ((key >> 11) ^ key) & 255


def _scutes(x, z):
    # Staggered costal and vertebral centres. The gap between the closest
    # two distances gives an inset contour following each polygon's border.
    centres = [
        (0, -0.89),
        (0, -0.532),
        (0, -0.168),
        (0, 0.211),
        (0, 0.526),
        (0.288, -0.745),
        (0.37, -0.371),
        (0.38, 0.033),
        (0.28, 0.385),
        (0.555, -0.571),
        (0.637, -0.168),
        (0.531, 0.24),
    ]
    distance = np.array([(x - u) ** 2 + ((z - v) * 0.94) ** 2 for u, v in centres])
    owner = distance.argmin(axis=0)
    first, second = np.partition(distance, 1, axis=0)[:2]
    return owner, np.sqrt(second) - np.sqrt(first)


def paint(mat, points, normals):
    palette = _COLORS
    x, y, z = points.T
    x = np.abs(x)
    up = normals[:, 1]
    u = np.floor(37 * (z + 0.61 * x)).astype(int)
    v = np.floor(37 * (y + 0.37 * x - 0.19 * z)).astype(int)
    grain = _grain(u, v)
    patch = _grain(u // 3, v // 3)
    speck = grain > 210
    texture = (patch // 42 - 3) * 3 + (grain // 55 - 2) * 2
    rgb = np.empty_like(points, dtype=float)

    def fill(color, where=slice(None)):
        rgb[where] = list(bytes.fromhex(palette[color]))

    if mat == "carapace":
        owner, inset = _scutes(x, z)
        fill("peat")
        fill("soil", inset > 0.022)
        fill("bark", inset > 0.051)
        fill("umber", (inset > 0.084) & (owner % 3 != 0))
        fill("ochre", (inset > 0.117) & (inset < 0.158))
        fill("soil", inset > 0.21)
        # Moss takes root in the furrows, with only small islands on the lip.
        moss = y + 0.00048 * patch + 0.026 * np.cos(15 * z + 3 * x) - 0.32 * inset
        fill("moss", moss > 0.901)
        fill("olive", moss > 0.957)
        fill("rush", (moss > 1.027) & (patch > 86))
        fill("lime", (moss > 1.046) & speck)
        fill("pine", (inset < 0.017) & (moss < 1.02))
    elif mat in ("rim", "edge"):
        along = np.arctan2(x, (z + 0.178) * 0.836) * 10 / pi
        tooth = np.abs(along - np.round(along))
        level = y - 0.10 * (z + 0.178) + tooth * 0.036
        fill("soil")
        if mat == "rim":
            fill("bark", tooth > 0.065)
            fill("ochre", (tooth > 0.17) & (level < 0.635))
            fill("flax", (tooth > 0.097) & (level < 0.586))
            fill("olive", (level > 0.624) & (patch > 145))
            fill("moss", level > 0.666)
        else:
            fill("umber", level > 0.505)
            fill("ochre", (level > 0.54) & (tooth > 0.08))
        fill("peat", tooth < 0.043)
    elif mat in ("belly", "fold"):
        fill("pine")
        fill("slate", y < 0.345)
        fill("bark", y < 0.267)
        fill("ochre", y < 0.219)
        fill("flax", (y < 0.197) & (patch > 55))
    elif mat in ("collar", "neck", "skin", "shank", "foot", "digit"):
        fill("slate")
        fill("hide", up > 0.12)
        fill("pine", up < -0.3)
        band = np.abs(((u + (v // 4) * 2) % 6) - 3)
        arc = (v + (band >= 2)) % 4
        fill("pine", (arc == 0) & (patch < 95))
        fill("sage", (arc == 1) & (patch > 112) & (up > -0.24))
        if mat in ("neck", "collar"):
            line = y - 0.24 * np.minimum(z - 0.37, 0) + 0.021 * np.cos(z * 23)
            fill("pine", (line > 0.343) & (line < 0.429))
            fill("ochre", (line > 0.37) & (line < 0.408))
            fill("flax", (line > 0.373) & (line < 0.4) & (patch > 64))
            fill("sage", line < 0.326)
            fill("flax", line < 0.283)
        elif mat == "shank":
            fill("olive", (up > 0.3) & (patch > 145))
        elif mat == "foot":
            fill("umber", y < 0.061)
            fill("bark", (y < 0.061) & (up > 0.14))
        elif mat == "digit":
            fill("sage", (up > 0.48) & (grain > 124))
    elif mat == "claw":
        fill("ochre")
        fill("ivory", up > 0.24)
        fill("flax", up > 0.75)
    elif mat in ("skull", "cheek", "brow", "mask", "nose"):
        fill("slate")
        fill("hide", up > 0.21)
        fill("pine", up < -0.3)
        if mat == "skull":
            fill("olive", (x < 0.145) & (up > 0.58))
            fill("sage", (x < 0.048) & (up > 0.58))
            fill("hide", (patch > 173) & (x < 0.142))
        elif mat == "cheek":
            streak = y - 0.185 * (z - 0.93)
            fill("pine", streak > 0.394)
            fill("ochre", (streak > 0.423) & (streak < 0.468))
            fill("flax", (streak > 0.438) & (streak < 0.46))
            fill("sage", streak < 0.366)
        elif mat == "brow":
            fill("sage", up > 0.29)
            fill("olive", (up > 0.29) & (patch < 118))
            fill("ochre", (y > 0.535 + 0.32 * (x - 0.11)) & (up > -0.1) & (up < 0.29))
            fill("pine", (y < 0.537 + 0.32 * (x - 0.11)) & (up < 0.29))
        elif mat == "nose":
            fill("sage", up > 0.59)
            fill("hide", z > 1.385)
    elif mat in ("bill", "chin"):
        fill("bark")
        fill("ochre", y > 0.228)
        fill("flax", y > 0.305)
        fill("ivory", (y > 0.342) & (z > 1.283))
        if mat == "bill":
            fill("umber", up < -0.42)
            fill("ivory", (x < 0.055) & (z > 1.37))
            fill("bark", (x > 0.228) & (z < 1.14))
        else:
            fill("flax", y > 0.25)
            fill("ivory", (y > 0.266) & (z > 1.062))
            fill("umber", (x > 0.202) & (z < 1.052))
    elif mat in ("mouth", "tongue"):
        fill("red")
        fill("ink", (x > 0.15) | (z > 1.256))
        if mat == "tongue":
            fill("rose", (up > 0.56) & (x < 0.124) & (z < 1.236))
    elif mat in ("socket", "pupil", "eyes", "spark"):
        texture = 0
        fill("ink")
        if mat == "eyes":
            fill("gold")
            fill("sun", y < 0.498)
        elif mat == "spark":
            fill("white")
    elif mat in ("leaf", "blade"):
        fill("olive" if mat == "leaf" else "rush")
        fill("moss", y < 0.949)
        fill("lime", (mat == "blade") & (patch > 188) & (y > 1.012))
        fill("rush", (mat == "leaf") & (patch > 178))
    elif mat == "reed":
        fill("olive")
        fill("ochre", y > 1.123)
        fill("flax", (y > 1.208) & (up > -0.2))
        fill("moss", (y > 1.139) & (y < 1.166))
    elif mat == "seed":
        fill("umber")
        fill("bark", patch > 127)
        fill("ochre", speck)
        fill("flax", up > 0.36)
    else:
        raise ValueError(mat)
    return np.clip(rgb + np.expand_dims(texture, -1), 0, 255).astype(np.uint8)
