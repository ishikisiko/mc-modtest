"""青斑树蜥。背斑沿背脊成对错开，前后掌的趾扇朝向随攀援姿势变化。"""

import itertools
from math import cos, radians, sin

import numpy as np

from tools.beastgen.field_rig import SIDES


def sculpt(s):
    s.density = 66
    s.loft(
        "body",
        "mantle",
        [
            (0, 0.284, -0.665, 0.256, 0.211),
            (0, 0.279, -0.515, 0.446, 0.295),
            (0, 0.271, -0.376, 0.519, 0.332),
            (0, 0.262, -0.155, 0.562, 0.347),
            (0, 0.264, 0.085, 0.575, 0.360),
            (0, 0.287, 0.302, 0.497, 0.340),
            (0, 0.306, 0.404, 0.455, 0.311),
            (0, 0.307, 0.526, 0.362, 0.255),
            (0, 0.318, 0.635, 0.312, 0.221),
        ],
        cut=0.38,
    )
    # Both tail pieces wrap past the hinge, including the inside of the bend.
    s.loft(
        "tail",
        "tail",
        [
            (0.006, 0.280, -0.492, 0.296, 0.244),
            (0.012, 0.282, -0.626, 0.305, 0.253),
            (0.008, 0.283, -0.755, 0.268, 0.231),
            (-0.041, 0.264, -0.901, 0.248, 0.210),
            (-0.137, 0.234, -1.041, 0.219, 0.186),
            (-0.207, 0.216, -1.142, 0.188, 0.158),
            (-0.228, 0.213, -1.184, 0.115, 0.110),
        ],
        cut=0.39,
    )
    s.loft(
        "tailtip",
        "tail",
        [
            (-0.148, 0.231, -1.052, 0.126, 0.130),
            (-0.194, 0.219, -1.112, 0.201, 0.169),
            (-0.316, 0.184, -1.247, 0.185, 0.140),
            (-0.401, 0.152, -1.368, 0.141, 0.112),
            (-0.438, 0.139, -1.473, 0.099, 0.082),
            (-0.421, 0.153, -1.553, 0.067, 0.061),
            (-0.359, 0.201, -1.621, 0.036, 0.038),
            (-0.311, 0.236, -1.649, 0.015, 0.016),
        ],
        cut=0.39,
    )

    _head(s)
    for side, name in SIDES:
        _eye(s, side)
        for row in ("front", "back"):
            _leg(s, side, f"leg_{name}_{row}", row == "front")


def _head(s):
    # A flat throat, wide cheeks and a raised, short nasal bridge.
    s.loft(
        "head",
        "skull",
        [
            (0, 0.319, 0.425, 0.262, 0.199),
            (0, 0.322, 0.567, 0.390, 0.286),
            (0, 0.334, 0.690, 0.514, 0.310),
            (0, 0.343, 0.786, 0.543, 0.306),
            (0, 0.346, 0.884, 0.477, 0.269),
            (0, 0.343, 0.969, 0.400, 0.193),
            (0, 0.332, 1.076, 0.361, 0.141),
            (0, 0.324, 1.139, 0.292, 0.110),
            (0, 0.317, 1.167, 0.207, 0.092),
        ],
        cut=0.39,
    )
    s.loft(
        "head",
        "chin",
        [
            (0, 0.230, 0.504, 0.266, 0.128),
            (0, 0.211, 0.673, 0.385, 0.147),
            (0, 0.224, 0.795, 0.479, 0.139),
            (0, 0.231, 0.927, 0.418, 0.112),
            (0, 0.237, 1.065, 0.338, 0.089),
            (0, 0.240, 1.136, 0.260, 0.069),
            (0, 0.241, 1.159, 0.185, 0.061),
        ],
        cut=0.34,
    )
    for side, _ in SIDES:
        s.loft(
            "head",
            "brow",
            [
                (side * 0.142, 0.418, 0.602, 0.071, 0.047),
                (side * 0.191, 0.444, 0.720, 0.150, 0.115),
                (side * 0.204, 0.455, 0.806, 0.169, 0.136),
                (side * 0.184, 0.454, 0.877, 0.159, 0.117),
                (side * 0.151, 0.422, 0.954, 0.102, 0.063),
            ],
            cut=0.37,
            fine=True,
        )
        s.loft(
            "head",
            "nose",
            [
                (side * 0.097, 0.380, 1.095, 0.054, 0.022),
                (side * 0.105, 0.382, 1.118, 0.044, 0.035),
                (side * 0.102, 0.372, 1.143, 0.033, 0.020),
            ],
            cut=0.32,
            fine=True,
        )


def _eye(s, side):
    # The axis points slightly forwards so the vertical pupil reads from both views.
    centre = np.array((side * 0.220, 0.393, 0.856))
    axis = np.array((side * 0.8, 0, 0.6))
    tangent = np.array((-side * 0.6, 0, 0.8))

    def point(depth, u, v):
        return centre + axis * depth + tangent * u + (0, v, 0)

    outline = ((-0.42, 1), (0.42, 1), (1, 0.42), (1, -0.42), (0.42, -1), (-0.42, -1), (-1, -0.42), (-1, 0.42))
    previous = None
    for depth, radius, material in (
        (-0.076, 0.090, None),
        (0.022, 0.124, "lid"),
        (0.065, 0.111, "lid"),
        (0.087, 0.099, "socket"),
        (0.103, 0.077, "eyes"),
    ):
        ring = [point(depth, u * radius, v * radius) for u, v in outline]
        if previous is not None:
            for i in range(len(ring)):
                corners = [previous[i - 1], previous[i], ring[i], ring[i - 1]]
                outward = np.mean(corners, axis=0) - centre
                s.panel("head", material, corners, outward, light=material == "eyes")
        previous = ring
    for indices in ((7, 0, 1, 2), (7, 2, 3, 6), (6, 3, 4, 5)):
        s.panel("head", "eyes", [ring[i] for i in indices], axis, light=True)

    # Split the pupil into three planes to keep its pointed ends at far LOD.
    pupil = ((-0.076, 0.010), (-0.040, 0.032), (0.040, 0.032), (0.076, 0.010))
    for (low, a), (high, b) in itertools.pairwise(pupil):
        s.panel(
            "head",
            "pupil",
            [
                point(0.105, 0.008 - a, low),
                point(0.105, 0.008 + a, low),
                point(0.105, 0.008 + b, high),
                point(0.105, 0.008 - b, high),
            ],
            axis,
        )
    s.panel(
        "head",
        "spark",
        [
            point(0.107, 0.013, 0.020),
            point(0.107, 0.046, 0.020),
            point(0.107, 0.046, 0.052),
            point(0.107, 0.013, 0.052),
        ],
        axis,
        light=True,
    )


def _leg(s, side, bone, front):
    shin = "shin_" + bone
    sole = "sole_" + bone
    hip_x, hip_y, hip_z = s.rig.bones[bone]["origin"]
    knee_x, knee_y, knee_z = s.rig.bones[shin]["origin"]
    x, y, z = s.rig.bones[sole]["origin"]
    bend = 1 if front else -1
    bulk = 1 if front else 1.19
    s.loft(
        bone,
        "thigh",
        [
            (hip_x - side * 0.060, hip_y, hip_z, 0.157, 0.188),
            (hip_x + side * 0.066, hip_y + 0.012, hip_z - bend * 0.045, 0.182 * bulk, 0.211 * bulk),
            (side * 0.396, 0.263, hip_z - bend * 0.112, 0.152 * bulk, 0.195 * bulk),
            (knee_x, knee_y, knee_z, 0.138, 0.160),
            (knee_x + side * 0.044, knee_y, knee_z, 0.088, 0.097),
        ],
        axis=0,
        cut=0.38,
    )
    s.loft(
        shin,
        "shank",
        [
            (knee_x - side * 0.016, knee_y, knee_z - bend * 0.048, 0.081, 0.080),
            (knee_x, knee_y, knee_z, 0.137, 0.137),
            (knee_x + side * 0.067, 0.140, knee_z + (z - knee_z) * 0.40, 0.141, 0.130),
            (x - side * 0.045, 0.082, z - bend * 0.054, 0.093, 0.085),
            (x, y + 0.010, z + bend * 0.018, 0.083, 0.071),
        ],
        cut=0.39,
    )
    s.loft(
        sole,
        "palm",
        [
            (x - side * 0.040, 0.054, z - 0.046, 0.072, 0.066),
            (x, 0.044, z + 0.006, 0.147, 0.084),
            (x + side * 0.027, 0.036, z + 0.063, 0.155, 0.064),
            (x + side * 0.039, 0.029, z + 0.097, 0.085, 0.043),
        ],
        cut=0.36,
    )
    for i, (angle, length) in enumerate(((-56, 0.144), (-23, 0.188), (8, 0.212), (43, 0.205), (82, 0.160))):
        _toe(s, sole, side, x, z, radians(angle + (8 if front else 35)), length, i in (0, 4))


def _toe(s, bone, side, x, z, angle, length, fine):
    # The constriction before the adhesive disc leaves clear negative space between toes.
    dx, dz = sin(angle), cos(angle)
    previous = None
    for distance, width, top, base, material in (
        (0.031, 0.023, 0.051, 0.011, None),
        (length * 0.60, 0.016, 0.041, 0.009, "digit"),
        (length - 0.048, 0.031, 0.037, 0.001, "pad"),
        (length - 0.016, 0.032, 0.030, 0.001, "pad"),
        (length, 0.016, 0.022, 0.004, "pad"),
    ):
        ring = [
            (x + side * (0.016 + distance * dx + u * dz), height, z + 0.040 + distance * dz - u * dx)
            for u, height in ((-width, top), (width, top), (width, base), (-width, base))
        ]
        if previous is not None:
            for i, normal in enumerate(((-side * dz, 0, dx), (0, 1, 0), (side * dz, 0, -dx), (0, -1, 0))):
                corners = [previous[i - 1], previous[i], ring[i], ring[i - 1]]
                s.panel(bone, material, corners, normal, fine=fine)
        previous = ring
    s.panel(bone, "pad", ring, (side * dx, 0, dz), fine=fine)


def paint(mat, points, normals):
    x, y, z = points.T
    x = np.abs(x)
    ny = normals[:, 1]
    rgb = np.empty(points.shape, float)

    def fill(hex_color, mask=slice(None)):
        rgb[mask] = list(bytes.fromhex(hex_color))

    # Stagger small lozenges in the skin, leaving the gold and pupil edges sharp.
    row = np.floor((x * 0.71 + y * 0.83) * 23)
    scale = (z * 19 + row * 0.5) % 1
    ridge = ((x * 0.71 + y * 0.83) * 23) % 1 + np.abs(scale - 0.5) * 0.6
    cell = np.sin(np.floor(z * 19 + row * 0.5) * 14.3 + row * 41.8)
    fleck = np.where(ridge < 0.40, -8, np.where(ridge > 1.02, 8, 0))
    texture = fleck + np.round(cell * 6) + np.floor(ny * 2) * 3
    edge = cell * 0.007 + fleck * 0.0006

    if mat == "mantle":
        # Paired chartreuse marks follow a leaf-like vein between the shoulder and hips.
        fill("42855a")
        stripe = 0.288 + 0.020 * np.cos(z * 6) + edge
        fill("235c4d", y < stripe + 0.037)
        fill("639457", y < stripe - 0.043)
        fill("b9ca7b", y < stripe - 0.073)
        fill("e1db98", y < stripe - 0.109)
        fill("70aa49", y > stripe + 0.076)
        fill("93bd4b", (x < 0.085 + edge) & (y > 0.337))
        fill("c3db65", (x < 0.019 + edge) & (y > 0.337))
        for i, (cz, cx, size) in enumerate(
            (
                (0.446, 0.101, 0.061),
                (0.235, 0.143, 0.081),
                (-0.015, 0.158, 0.095),
                (-0.272, 0.148, 0.081),
                (-0.485, 0.103, 0.057),
            )
        ):
            v = z - cz - 0.023 * np.sign(points[:, 0]) * (-1) ** i
            u = x - cx + 0.22 * v
            dist = np.hypot(u, v * 0.79) + edge
            upper = y > 0.340
            fill("275d46", upper & (dist < size))
            fill("188370", upper & (dist < size * 0.81))
            fill("bcdb57", upper & (dist < size * 0.59))
            fill("f0e87b", upper & (dist < size * 0.36) & (v > -0.020))
        for cz, size in ((0.450, 0.029), (0.227, 0.044), (0.032, 0.060), (-0.178, 0.050), (-0.411, 0.039)):
            dist = np.hypot((z - cz - 0.65 * (y - stripe)) * 0.69, y - stripe) + edge
            fill("163f38", dist < size * 1.09)
            fill("40b693", dist < size * 0.81)
            fill("94e2a7", dist < size * 0.46)
    elif mat == "tail":
        height = np.interp(-z, [0.56, 0.76, 1.12, 1.45, 1.55, 1.65], [0.28, 0.283, 0.219, 0.14, 0.153, 0.236])
        band = (
            np.maximum(0.0, -z - 0.59) * 3.0
            + np.maximum(0.0, -z - 0.59) ** 2 * 3.5
            + (y - height) * 1.34
            + edge * 3
        ) % 1
        fill("488d56")
        fill("83b445", (band < 0.50) & (y > height))
        fill("285c49", band > 0.62)
        fill("193f39", band > 0.85)
        fill("87cf86", (band < 0.12) & (y > height - 0.015))
        fill("aabe69", y < height - 0.048 + edge)
        fill("d3dc78", z < -1.565)
    elif mat == "skull":
        lip = 0.280 + 0.105 * np.maximum(0, 0.900 - z)
        fill("3e925f")
        fill("28654f", y < 0.404 - 0.11 * (0.82 - z) + edge)
        fill("183f39", (y < 0.375 + edge) & (y > 0.318 + edge) & (z < 0.859))
        fill("78b14d", y > 0.437 - 0.40 * (z - 0.85) + edge)
        fill("b1d558", (y > 0.441 - 0.46 * (z - 0.85)) & (x < 0.042 + edge + 0.28 * np.abs(z - 0.91)))
        fill("2d7256", (x < 0.024 + edge) & (y > 0.441) & (z < 0.81))
        fill("7eb455", (z > 0.929) & (y > 0.308))
        fill("bbd961", (z > 0.938) & (y > 0.354 + edge) & (x < 0.092 + edge))
        fill(
            "91d495",
            (np.hypot(z - 0.680, y - 0.357) < 0.028 + edge) | (np.hypot(z - 0.616, y - 0.354) < 0.016 + edge),
        )
        fill("e4df91", y < lip + 0.035 + edge)
        fill("1d3b31", (z > 0.757) & (y < lip + 0.012))
    elif mat == "chin":
        fill("f2e6ad")
        fill("c3d18a", (y < 0.187 + edge) | (z < 0.738))
        fill("1d3b31", (y > 0.263 + 0.105 * np.maximum(0, 0.9 - z)) & (z > 0.755))
    elif mat in ("brow", "lid"):
        fill("29624a")
        fill("66a63e", y > 0.425 + edge)
        fill("accf50", y > 0.477 + edge)
        fill("d7de6a", y > 0.498 + edge)
        fill("a1c86e", y < 0.330 + edge)
    elif mat == "nose":
        fill("203c30")
        fill("79a343", y < 0.373)
    elif mat in ("socket", "eyes", "pupil", "spark"):
        fill("102727")
        if mat == "eyes":
            fill("ffba39")
            fill("ffde66", y < 0.395)
            fill("fff7ad", y < 0.347)
            fill("c87724", y > 0.428)
            fill("97431c", y > 0.457)
        elif mat == "pupil":
            fill("0d171b")
        elif mat == "spark":
            fill("ffffef")
        return rgb.astype(np.uint8)
    elif mat in ("thigh", "shank"):
        fill("387555")
        fill("244f44", ny < -0.08)
        fill("acc278", ny < -0.64)
        fill("6eab48", ny > 0.36)
        fill("8cbf4f", ny > 0.74)
        joint = np.hypot(x - 0.512, y - 0.207)
        fill("235546", (joint < 0.091 + edge) & (ny > -0.54))
        fill("60c493", (joint < 0.048 + edge) & (ny > 0.19))
        for centre in (0.325, 0.425, 0.607):
            spot = np.hypot(x - centre, (z - np.sign(z) * (0.55 - centre * 0.66)) * 0.73)
            fill("1f614d", (spot < 0.042 + edge) & (ny > 0.10))
            fill("d4da62", (spot < 0.025 + edge) & (ny > 0.10))
    elif mat in ("palm", "digit", "pad"):
        fill("669752" if mat == "palm" else "87b454")
        fill("b4d16e", ny > 0.52)
        if mat == "pad":
            fill("d2c075")
            fill("f6dc89", ny > 0.54)
            fill("ffe9a4", y < 0.016)
        fill("b59356", ny < -0.6)
    else:
        raise ValueError(f"Unknown gecko material: {mat}")

    return np.clip(rgb + texture[:, None], 0, 255).astype(np.uint8)
