"""伞翼岩貂：短圆耳、浅色喉斑和带灰绿弧纹的双折滑翔膜。"""

import itertools

import numpy as np


def sculpt(s):
    s.density = 76
    s.loft(
        "body",
        "coat",
        [
            (0, 0.390, -0.756, 0.222, 0.211),
            (0, 0.409, -0.591, 0.454, 0.337),
            (0, 0.417, -0.415, 0.507, 0.375),
            (0, 0.415, -0.173, 0.417, 0.327),
            (0, 0.403, 0.087, 0.428, 0.321),
            (0, 0.404, 0.317, 0.480, 0.384),
            (0, 0.443, 0.471, 0.395, 0.330),
            (0, 0.477, 0.587, 0.313, 0.273),
        ],
        cut=0.36,
    )
    s.loft(
        "body",
        "ruff",
        [
            (0, 0.445, 0.274, 0.392, 0.314),
            (0, 0.438, 0.379, 0.486, 0.391),
            (0, 0.420, 0.505, 0.457, 0.385),
            (0, 0.425, 0.604, 0.364, 0.312),
            (0, 0.433, 0.657, 0.283, 0.234),
        ],
        cut=0.37,
    )
    s.loft(
        "body",
        "bib",
        [
            (0, 0.168, 0.450, 0.076, 0.055),
            (0, 0.251, 0.490, 0.288, 0.178),
            (0, 0.370, 0.521, 0.389, 0.244),
            (0, 0.469, 0.522, 0.302, 0.190),
        ],
        axis=1,
        cut=0.32,
    )
    _head(s)
    _brush(s)
    for sign, side in ((-1, "left"), (1, "right")):
        _ear(s, sign, side)
        _wing(s, sign, side)
        _leg(s, sign, side, 0)
        _leg(s, sign, side, 1)


def _head(s):
    s.loft(
        "head",
        "mask",
        [
            (0, 0.464, 0.483, 0.288, 0.238),
            (0, 0.467, 0.595, 0.435, 0.353),
            (0, 0.470, 0.702, 0.482, 0.365),
            (0, 0.475, 0.761, 0.446, 0.325),
            (0, 0.465, 0.849, 0.305, 0.259),
            (0, 0.441, 0.900, 0.170, 0.185),
        ],
        cut=0.32,
    )
    s.loft(
        "head",
        "chin",
        [
            (0, 0.357, 0.701, 0.299, 0.111),
            (0, 0.349, 0.838, 0.230, 0.084),
            (0, 0.356, 0.974, 0.148, 0.045),
        ],
        cut=0.29,
    )
    s.loft(
        "head",
        "mouth",
        [
            (0, 0.398, 0.792, 0.263, 0.042),
            (0, 0.382, 0.902, 0.227, 0.028),
            (0, 0.378, 0.985, 0.157, 0.017),
        ],
        cut=0.23,
    )
    s.loft(
        "head",
        "muzzle",
        [
            (0, 0.423, 0.794, 0.296, 0.155),
            (0, 0.418, 0.900, 0.254, 0.108),
            (0, 0.422, 0.980, 0.185, 0.084),
            (0, 0.424, 0.993, 0.134, 0.066),
        ],
        cut=0.34,
    )
    s.loft(
        "head",
        "nose",
        [
            (0, 0.454, 0.950, 0.117, 0.063),
            (0, 0.451, 0.989, 0.133, 0.071),
            (0, 0.446, 1.020, 0.094, 0.050),
        ],
        cut=0.35,
    )
    for sign in (-1, 1):
        s.loft(
            "head",
            "cheek",
            [
                (sign * 0.121, 0.411, 0.865, 0.074, 0.073),
                (sign * 0.166, 0.413, 0.783, 0.120, 0.148),
                (sign * 0.190, 0.415, 0.678, 0.139, 0.181),
                (sign * 0.204, 0.438, 0.559, 0.095, 0.126),
                (sign * 0.238, 0.412, 0.472, 0.029, 0.048),
            ],
            cut=0.33,
        )
        s.loft(
            "head",
            "chin",
            [
                (sign * 0.130, 0.392, 0.796, 0.124, 0.103),
                (sign * 0.178, 0.365, 0.688, 0.145, 0.108),
                (sign * 0.243, 0.346, 0.533, 0.036, 0.028),
            ],
            cut=0.26,
            fine=True,
        )
        s.loft(
            "body",
            "collar",
            [
                (sign * 0.145, 0.334, 0.597, 0.128, 0.165),
                (sign * 0.201, 0.356, 0.493, 0.171, 0.215),
                (sign * 0.224, 0.411, 0.398, 0.145, 0.193),
                (sign * 0.266, 0.466, 0.254, 0.036, 0.040),
            ],
            cut=0.28,
        )
        s.loft(
            "body",
            "ruff",
            [
                (sign * 0.142, 0.326, 0.569, 0.161, 0.165),
                (sign * 0.186, 0.287, 0.469, 0.151, 0.162),
                (sign * 0.237, 0.220, 0.359, 0.031, 0.028),
            ],
            cut=0.25,
            fine=True,
        )
        s.loft(
            "head",
            "nostril",
            [
                (sign * 0.031, 0.438, 1.015, 0.025, 0.019),
                (sign * 0.031, 0.439, 1.022, 0.020, 0.012),
            ],
            cut=0,
            fine=True,
        )
        _eye(s, sign)


def _eye(s, sign):
    # 眼角沿颅骨两侧转折；眼线、瞳仁与高光共用同一个折面。
    def strip(mat, columns, lift=0, light=False, fine=False):
        edges = []
        for x, low, high in columns:
            z = 0.855 - 0.67 * (x - 0.153) if x <= 0.153 else 0.855 - 1.24 * (x - 0.153)
            edges.append(((sign * x, low, z + lift), (sign * x, high, z + lift)))
        for (a, b), (c, d) in itertools.pairwise(edges):
            s.panel("head", mat, [a, c, d, b], (sign, 0, 1), light=light, fine=fine)
            if mat == "socket":
                depth = np.array((0, 0, 0.032))
                s.panel("head", mat, [b, d, d - depth, b - depth], (0, 1, 0), fine=True)
                s.panel("head", mat, [a, c, c - depth, a - depth], (0, -1, 0), fine=True)

    strip(
        "socket",
        [
            (0.087, 0.489, 0.525),
            (0.112, 0.469, 0.559),
            (0.153, 0.465, 0.567),
            (0.184, 0.483, 0.556),
            (0.218, 0.523, 0.535),
        ],
    )
    strip(
        "eyes",
        [
            (0.098, 0.494, 0.520),
            (0.119, 0.479, 0.545),
            (0.153, 0.477, 0.553),
            (0.180, 0.495, 0.542),
            (0.192, 0.522, 0.532),
        ],
        0.0025,
        light=True,
    )
    strip(
        "pupil", [(0.108, 0.496, 0.531), (0.123, 0.477, 0.552), (0.153, 0.485, 0.554), (0.164, 0.502, 0.541)], 0.005
    )
    strip("spark", [(0.115, 0.524, 0.545), (0.134, 0.524, 0.545)], 0.008, light=True)
    strip(
        "brow",
        [(0.093, 0.559, 0.570), (0.127, 0.572, 0.594), (0.153, 0.574, 0.588), (0.188, 0.560, 0.566)],
        -0.010,
        fine=True,
    )


def _ear(s, sign, side):
    ear = "ear_" + side
    s.loft(
        ear,
        "ear",
        [
            (sign * 0.156, 0.528, 0.630, 0.138, 0.128),
            (sign * 0.195, 0.606, 0.629, 0.173, 0.113),
            (sign * 0.219, 0.694, 0.611, 0.165, 0.085),
            (sign * 0.216, 0.734, 0.604, 0.110, 0.068),
            (sign * 0.209, 0.751, 0.598, 0.060, 0.046),
        ],
        axis=1,
        cut=0.34,
    )

    # 外耳前沿向两侧敞开，耳窝下端收进颊毛。
    def rim(mat, polygon, offset):
        points = [(sign * x, y, 0.691 - 0.27 * (y - 0.608) - 0.13 * (x - 0.191) + offset) for x, y in polygon]
        s.panel(ear, mat, [points[0], points[1], points[2], points[5]], (sign * 0.13, 0.27, 1))
        s.panel(ear, mat, points[2:], (sign * 0.13, 0.27, 1))
        if mat == "ear_rim":
            depth = np.array((0, 0.009, 0.042))
            for a, b in zip(points, points[1:] + points[:1]):
                outward = np.cross(np.subtract(b, a), depth) * sign
                s.panel(ear, mat, [a, b, b - depth, a - depth], outward, fine=True)

    rim(
        "ear_rim",
        [(0.130, 0.611), (0.228, 0.586), (0.284, 0.676), (0.255, 0.720), (0.193, 0.731), (0.154, 0.709)],
        0.006,
    )
    rim(
        "ear_in",
        [(0.154, 0.623), (0.227, 0.608), (0.263, 0.679), (0.239, 0.703), (0.197, 0.710), (0.172, 0.691)],
        0.010,
    )


def _leg(s, sign, side, row):
    thigh = f"leg_{side}_{row}"
    shin = "shin_" + thigh
    sole = "sole_" + thigh
    hip_z = s.rig.bones[thigh]["origin"][2]
    knee_z = s.rig.bones[shin]["origin"][2]
    foot_z = s.rig.bones[sole]["origin"][2]
    fore = row == 0
    s.loft(
        thigh,
        "leg",
        [
            (sign * 0.172, 0.466, hip_z, 0.108, 0.149 if fore else 0.201),
            (sign * 0.211, 0.351, hip_z, 0.177 if fore else 0.196, 0.223 if fore else 0.289),
            (sign * 0.250, 0.245, (hip_z + knee_z) / 2, 0.142, 0.167 if fore else 0.199),
            (sign * 0.272, 0.171, knee_z, 0.118, 0.128),
            (sign * 0.271, 0.137, knee_z, 0.083, 0.086),
        ],
        axis=1,
        cut=0.36,
    )
    direction = 1 if fore else -1
    s.loft(
        shin,
        "leg",
        [
            (sign * 0.269, 0.209, knee_z, 0.085, 0.106),
            (sign * 0.274, 0.169, knee_z, 0.113, 0.124),
            (sign * 0.259, 0.096, foot_z - 0.035 * direction, 0.081, 0.099),
            (sign * 0.248, 0.041, foot_z, 0.074, 0.080),
        ],
        axis=1,
        cut=0.29,
    )
    s.loft(
        sole,
        "paw",
        [
            (sign * 0.248, 0.048, foot_z - 0.049, 0.075, 0.068),
            (sign * 0.248, 0.053, foot_z + 0.008, 0.113, 0.106),
            (sign * 0.248, 0.041, foot_z + 0.077, 0.141, 0.082),
            (sign * 0.248, 0.028, foot_z + 0.127, 0.121, 0.056),
        ],
        cut=0.29,
    )
    for toe in (-1, 0, 1):
        x = sign * (0.248 + toe * 0.043)
        z = foot_z + 0.145 - abs(toe) * 0.009
        s.loft(
            sole,
            "toe",
            [
                (x, 0.033, z - 0.049, 0.042, 0.052),
                (x, 0.024, z - 0.010, 0.038, 0.046),
                (x, 0.016, z, 0.026, 0.024),
            ],
            cut=0,
            fine=True,
        )


def _brush(s):
    s.loft(
        "tail",
        "brush",
        [
            (0.000, 0.412, -0.597, 0.164, 0.152),
            (0.013, 0.396, -0.765, 0.199, 0.210),
            (0.055, 0.353, -0.925, 0.251, 0.274),
            (0.119, 0.314, -1.126, 0.308, 0.331),
            (0.163, 0.322, -1.278, 0.337, 0.348),
            (0.168, 0.368, -1.420, 0.287, 0.283),
            (0.180, 0.400, -1.493, 0.215, 0.192),
        ],
        cut=0.37,
    )
    s.loft(
        "tailtip",
        "brush",
        [
            (0.164, 0.344, -1.355, 0.237, 0.237),
            (0.171, 0.369, -1.445, 0.278, 0.271),
            (0.218, 0.422, -1.565, 0.225, 0.234),
            (0.299, 0.485, -1.668, 0.150, 0.151),
            (0.380, 0.515, -1.756, 0.042, 0.052),
        ],
        cut=0.36,
    )


# 从腋下到外指，每行给出横距、膜面高度、后缘、前缘、拱高和膜厚。
_INNER = (
    (0.153, 0.362, -0.543, 0.374, 0.036, 0.037),
    (0.318, 0.347, -0.474, 0.360, 0.045, 0.029),
    (0.488, 0.323, -0.349, 0.342, 0.029, 0.023),
    (0.612, 0.302, -0.328, 0.319, 0.016, 0.039),
    (0.706, 0.294, -0.288, 0.294, 0.011, 0.024),
)
_OUTER = (
    (0.568, 0.301, -0.283, 0.305, 0.012, 0.019),
    (0.648, 0.301, -0.325, 0.318, 0.016, 0.035),
    (0.802, 0.283, -0.257, 0.272, 0.037, 0.020),
    (0.935, 0.258, -0.271, 0.211, 0.036, 0.021),
    (1.076, 0.253, -0.201, 0.151, 0.027, 0.018),
    (1.174, 0.265, -0.191, 0.052, 0.018, 0.016),
    (1.221, 0.290, -0.153, -0.091, 0.005, 0.011),
)


def _wing(s, sign, side):
    # 两片在腕轴附近交叠。翼尖内收时，外片沿折痕滑到内片上方。
    for prefix, sections in (("wing_", _INNER), ("wingtip_", _OUTER)):
        bone = prefix + side
        rings = []
        edge = []
        for x, y, rear, front, rise, thickness in sections:
            arc = [
                (sign * x, y + rise * h, rear + (front - rear) * u) for u, h in ((0, -0.43), (0.67, 1), (1, 0.4))
            ]
            underside = [(a, b - thickness, c) for a, b, c in reversed(arc)]
            rings.append(arc + underside)
            radius = 0.019 + 0.053 * (1.22 - x)
            edge.append((sign * x, y + rise * 0.4, front, radius, radius * 1.12))
        for start, end in itertools.pairwise(rings):
            for j in range(6):
                out = (0, 1 if j <= 2 else -1, 0)
                if j in (0, 3):
                    out = (0, 0, -1 if j == 0 else 1)
                s.panel(bone, "sail", [start[j - 1], start[j], end[j], end[j - 1]], out)
        for ring, direction in ((rings[0], -sign), (rings[-1], sign)):
            for j in range(2):
                s.panel(bone, "sail", [ring[j], ring[j + 1], ring[4 - j], ring[5 - j]], (direction, 0, 0))
        s.loft(bone, "spar", edge, axis=0, cut=0.31)


_PALETTE = {
    "ink": "151b20",
    "coal": "262c31",
    "slate": "3b4546",
    "smoke": "58625f",
    "ash": "7a8274",
    "bark": "513a33",
    "umber": "714c39",
    "nut": "936746",
    "oak": "ae8057",
    "wheat": "c39865",
    "honey": "dd8d3f",
    "sand": "dbbd88",
    "butter": "f7d48b",
    "cream": "f1deb5",
    "milk": "fff1ce",
    "shell": "cf8264",
    "pine": "415553",
    "moss": "738978",
    "sage": "99ac91",
    "water": "b5d6b7",
    "mint": "d3f4d1",
    "white": "faffef",
}
_COLORS = {name: tuple(bytes.fromhex(code)) for name, code in _PALETTE.items()}


def _grain(u, v):
    key = (u * 2549) ^ (v * 3313)
    key = (key ^ (key >> 6)) * 19391
    return ((key ^ (key >> 11)) & 255) / 255


def paint(mat, points, normals):
    x, y, z = points.T
    x = np.abs(x)
    ny = normals[:, 1]
    # 按毛流划分像素簇。相邻面采样同一组坐标，保留跨倒角的花纹。
    u = np.floor(63 * (z + 0.41 * x - 0.33 * y)).astype(int)
    v = np.floor(63 * (y + 0.33 * x - 0.15 * z)).astype(int)
    clump = _grain((u + v // 3) // 6, v // 3) - 0.5
    strand = _grain(u // 3, v) - 0.5
    fringe = 0.037 * clump + 0.013 * strand
    tone = np.round(4 * clump) * 4 + np.round(3 * strand) * 3
    rgb = np.empty(points.shape, float)

    def fill(name, where=None):
        if where is None:
            rgb[:] = _COLORS[name]
        else:
            rgb[where] = _COLORS[name]

    if mat == "coat":
        ridge = 0.49 + 0.033 * np.cos((z + 0.49) * 6) - 0.14 * x + fringe
        fill("wheat")
        fill("oak", y > ridge - 0.109)
        fill("nut", y > ridge)
        fill("umber", (y > ridge + 0.062) & (x < 0.142 + fringe))
        fill("nut", (y > ridge + 0.088) & (x < 0.066 + fringe))
        fill("sand", y < 0.323 + fringe)
        fill("cream", y < 0.279 + fringe)
    elif mat in ("ruff", "collar", "bib"):
        fall = y - 0.22 * x + 0.46 * (z - 0.436) + fringe
        fill("honey")
        fill("butter", fall < 0.305)
        fill("cream", (fall < 0.205) | ((x < 0.105 + fringe) & (y < 0.422)))
        fill("wheat", fall > 0.437)
        fill("nut", fall > 0.490)
        fill("umber", fall > 0.539)
        if mat == "collar":
            fill("butter", y > 0.410 + fringe)
            fill("sand", (z < 0.349 + fringe) & (y > 0.434))
            fill("honey", z < 0.318 + fringe)
        if mat == "bib":
            fill("milk", y - 0.61 * x > 0.221 + fringe)
    elif mat == "mask":
        fill("oak")
        fill("nut", y > 0.553 + fringe)
        fill("wheat", x < 0.066 + fringe - 0.24 * (y - 0.513))
        fill("sand", (x < 0.038 + fringe * 0.5) & (z > 0.734))
        band = 0.503 + 0.055 * (0.795 - z) + fringe * 0.44
        fill("umber", (np.abs(y - band) < 0.087) & (x > 0.076 + fringe))
        fill("bark", (np.abs(y - band) < 0.053) & (x > 0.099 + fringe))
        fill("cream", y < 0.441 + fringe)
    elif mat == "cheek":
        sweep = y + 0.16 * z + fringe
        fill("cream")
        fill("sand", sweep > 0.548)
        fill("wheat", sweep > 0.568)
        fill("umber", sweep > 0.581)
        fill("bark", sweep > 0.601)
        fill("honey", z < 0.56 + fringe)
    elif mat in ("muzzle", "chin", "brow"):
        fill("milk")
        fill("cream", ny < 0.2)
        if mat == "muzzle":
            fill("sand", (y > 0.436 + fringe * 0.45) & (x < 0.082))
            fill("oak", (y > 0.447 + fringe * 0.5) & (x < 0.046))
            fill("wheat", (x > 0.095) & (strand > 0.34))
        tone *= 0.55
    elif mat == "ear":
        fill("coal")
        fill("slate", y > 0.645 + fringe)
        fill("smoke", (y > 0.699 + fringe) | (ny > 0.54))
        fill("sand", y > 0.736 + fringe * 0.6)
    elif mat == "ear_rim":
        fill("wheat")
        fill("cream", y > 0.654 + fringe)
    elif mat == "ear_in":
        fill("bark")
        fill("umber", y > 0.651 + fringe)
        fill("shell", y > 0.673 + fringe * 0.4)
        fill("sand", y < 0.634 + fringe)
    elif mat == "leg":
        line = y + fringe
        fill("nut")
        fill("oak", line > 0.327)
        fill("wheat", line > 0.416)
        fill("umber", line < 0.277)
        fill("slate", line < 0.214)
        fill("coal", line < 0.130)
    elif mat in ("paw", "toe"):
        fill("slate")
        fill("coal", y < 0.048 + fringe * 0.4)
        fill("ink", y < 0.021)
        if mat == "toe":
            fill("smoke", ny > 0.27)
    elif mat == "brush":
        curl = y + 0.11 * np.cos((z + 1.18) * 5) + 1.4 * fringe
        fill("slate")
        fill("smoke", curl > 0.468)
        fill("ash", curl > 0.555)
        fill("slate", (curl > 0.480) & (clump < -0.31))
        fill("coal", curl < 0.330)
        fill("umber", z > -0.874 + 0.29 * (y - 0.36) + fringe)
        fill("nut", z > -0.788 + fringe)
        tip = -z + 0.46 * (y - 0.37) + 1.9 * fringe
        fill("coal", tip > 1.385)
        fill("wheat", tip > 1.492)
        fill("cream", tip > 1.547)
        fill("milk", tip > 1.680)
    elif mat == "spar":
        fill("umber")
        fill("oak", ny > 0.12)
        fill("wheat", ny > 0.66)
        fill("bark", x > 1.074 + fringe)
        fill("sand", x > 1.178 + fringe)
    elif mat == "sail":
        # 弧形带沿腕骨延伸到指尖，后缘沿实际翼形加深。
        outline = np.array(_INNER[:3] + _OUTER[1:])
        rear = np.interp(x, outline[:, 0], outline[:, 2])
        front = np.interp(x, outline[:, 0], outline[:, 3])
        chord = (z - rear) / (front - rear)
        arc = x + 0.13 * (chord - 0.57) ** 2 + 0.074 * chord + fringe * 0.65
        fill("nut")
        fill("oak", chord > 0.28 + fringe)
        fill("wheat", chord > 0.69 + fringe)
        fill("umber", (chord > 0.905) | (chord < 0.15))
        for start, width in ((0.412, 0.238), (0.920, 0.193)):
            band = arc - start
            fill("pine", (band > -0.028) & (band < width + 0.030))
            fill("moss", (band > 0) & (band < width))
            fill("sage", (band > 0.033) & (band < width - 0.041) & (chord > 0.22))
            fill("sand", (band > 0.015) & (band < 0.044) & (chord > 0.35))
            fill("water", (np.abs(band - 0.115) + np.abs(chord - 0.56) * 0.27) < 0.045)
        fill("pine", (chord < 0.091) | (x > 1.139 + fringe))
        fill("slate", (chord < 0.043) | (x > 1.188 + fringe))
        tone *= 0.7
    elif mat == "eyes":
        fill("water")
        fill("mint", y < 0.513)
        fill("moss", y > 0.535)
        tone *= 0
    elif mat == "nose":
        fill("coal")
        fill("slate", ny > 0.34)
        fill("smoke", ny > 0.86)
        tone *= 0.45
    elif mat in ("pupil", "spark", "socket", "mouth", "nostril"):
        fill("white" if mat == "spark" else "ink")
        tone *= 0
    else:
        raise ValueError(mat)
    return np.clip(rgb + tone[:, None], 0, 255).astype(np.uint8)
