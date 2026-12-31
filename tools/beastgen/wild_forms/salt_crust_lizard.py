"""盐壳盲蜥：风蚀的盐脊、湿润的侧鳞和带感知孔的宽吻。"""

import numpy as np

from tools.beastgen.field_wildlife import leg_id


def sculpt(s):
    s.density = 60
    s.loft(
        "body",
        "flank",
        [
            (0, 0.336, -0.802, 0.415, 0.293),
            (0, 0.344, -0.643, 0.719, 0.393),
            (0, 0.351, -0.448, 0.848, 0.449),
            (0, 0.356, -0.161, 0.916, 0.477),
            (0, 0.379, 0.161, 0.940, 0.514),
            (0, 0.389, 0.407, 0.836, 0.485),
            (0, 0.382, 0.608, 0.602, 0.352),
        ],
        cut=0.38,
    )
    # The crust rides up over the shoulders. Its lower rim cuts across the softer flank.
    s.loft(
        "body",
        "crust",
        [
            (0.012, 0.434, -0.756, 0.454, 0.162),
            (0.025, 0.466, -0.549, 0.736, 0.237),
            (0.014, 0.509, -0.263, 0.846, 0.268),
            (-0.018, 0.536, -0.035, 0.914, 0.302),
            (0.004, 0.568, 0.253, 0.947, 0.350),
            (0.008, 0.580, 0.434, 0.885, 0.342),
            (0.004, 0.539, 0.598, 0.692, 0.253),
        ],
        cut=0.38,
    )
    for side in (-1, 1):
        # Long ridges with a sheared shoulder and a worn, pointed trailing edge.
        s.loft(
            "body",
            "crust",
            [
                (side * 0.304, 0.503, -0.644, 0.056, 0.058),
                (side * 0.339, 0.541, -0.369, 0.178, 0.155),
                (side * 0.368, 0.571, -0.207, 0.189, 0.174),
                (side * 0.355, 0.556, 0.104, 0.171, 0.123),
            ],
            cut=0.30,
        )
        s.loft(
            "body",
            "crust",
            [
                (side * 0.406, 0.571, -0.091, 0.153, 0.104),
                (side * 0.370, 0.632, 0.134, 0.250, 0.194),
                (side * 0.323, 0.685, 0.355, 0.266, 0.211),
                (side * 0.306, 0.612, 0.564, 0.151, 0.186),
            ],
            cut=0.31,
        )
        _legs(s, side)
    # Blue mineral inclusions break through the pale saddle on its centre line.
    for x, y, z, width in ((-0.033, 0.738, 0.402, 0.20), (0.034, 0.703, 0.123, 0.17), (0.015, 0.641, -0.171, 0.14)):
        s.loft(
            "body",
            "brine",
            [
                (x, y - 0.094, z, width, 0.255),
                (x, y + 0.018, z - 0.039, width * 0.94, 0.236),
                (x + 0.025, y + 0.109, z - 0.121, width * 0.57, 0.112),
            ],
            axis=1,
            cut=0.24,
        )
    _tail(s)
    _head(s)


def _tail(s):
    # Both segments overlap the pivot so the broad base stays closed during the dash.
    s.loft(
        "tail",
        "tail",
        [
            (-0.024, 0.357, -0.541, 0.552, 0.323),
            (0.009, 0.340, -0.725, 0.634, 0.390),
            (0.073, 0.300, -0.909, 0.513, 0.319),
            (0.130, 0.269, -1.068, 0.409, 0.249),
            (0.166, 0.251, -1.162, 0.322, 0.196),
        ],
        cut=0.35,
    )
    s.loft(
        "tailtip",
        "tail",
        [
            (0.106, 0.280, -0.991, 0.349, 0.210),
            (0.146, 0.261, -1.093, 0.409, 0.243),
            (0.231, 0.216, -1.313, 0.330, 0.196),
            (0.355, 0.160, -1.533, 0.240, 0.154),
            (0.472, 0.151, -1.718, 0.137, 0.097),
            (0.504, 0.174, -1.819, 0.050, 0.045),
        ],
        cut=0.34,
    )
    for side in (-1, 1):
        s.loft(
            "tail",
            "crust",
            [
                (0.051 + side * 0.132, 0.428, -0.748, 0.183, 0.146),
                (0.097 + side * 0.123, 0.464, -0.875, 0.156, 0.130),
                (0.124 + side * 0.115, 0.464, -1.017, 0.052, 0.052),
            ],
            cut=0.28,
            fine=True,
        )


def _legs(s, side):
    for row in (0, 1):
        leg = leg_id("leg", side, row)
        shin, sole = "shin_" + leg, "sole_" + leg
        _, _, hip_z = s.rig.bones[leg]["origin"]
        _, _, knee_z = s.rig.bones[shin]["origin"]
        _, _, ankle_z = s.rig.bones[sole]["origin"]
        reach = knee_z - hip_z
        breadth = 1.15 if row else 1
        s.loft(
            leg,
            "limb",
            [
                (side * 0.277, 0.344, hip_z, 0.182, 0.230),
                (side * 0.421, 0.347, hip_z + reach * 0.25, 0.243, 0.279 * breadth),
                (side * 0.515, 0.309, hip_z + reach * 0.68, 0.213, 0.252 * breadth),
                (side * 0.603, 0.256, knee_z, 0.174, 0.202),
                (side * 0.641, 0.240, knee_z, 0.107, 0.125),
            ],
            axis=0,
            cut=0.36,
        )
        s.loft(
            shin,
            "limb",
            [
                (side * 0.562, 0.318, knee_z, 0.111, 0.114),
                (side * 0.600, 0.254, knee_z, 0.175, 0.203),
                (side * 0.659, 0.174, knee_z + (ankle_z - knee_z) * 0.44, 0.175, 0.188),
                (side * 0.685, 0.081, ankle_z, 0.121, 0.136),
                (side * 0.691, 0.044, ankle_z + 0.026, 0.091, 0.094),
            ],
            axis=1,
            cut=0.32,
        )
        s.loft(
            sole,
            "palm",
            [
                (side * 0.682, 0.058, ankle_z - 0.074, 0.114, 0.075),
                (side * 0.699, 0.065, ankle_z + 0.006, 0.176, 0.124),
                (side * 0.726, 0.050, ankle_z + 0.104, 0.223, 0.095),
                (side * 0.736, 0.038, ankle_z + 0.145, 0.182, 0.066),
            ],
            cut=0.28,
        )
        for digit in (-1, 0, 1):
            tip = ankle_z + 0.256 - 0.043 * abs(digit)
            toe_x = side * (0.769 + 0.108 * digit)
            s.loft(
                sole,
                ["palm", "digit", "nail"],
                [
                    (side * (0.719 + 0.068 * digit), 0.047, ankle_z + 0.086, 0.075, 0.078),
                    (toe_x - 0.019 * side, 0.039, tip - 0.072, 0.061, 0.070),
                    (toe_x, 0.034, tip - 0.048, 0.056, 0.055),
                    (toe_x + side * (0.013 + 0.022 * digit), 0.015, tip, 0.024, 0.024),
                ],
                cut=0,
            )


def _head(s):
    s.loft(
        "head",
        "skull",
        [
            (0, 0.396, 0.354, 0.517, 0.316),
            (0, 0.412, 0.548, 0.783, 0.429),
            (0, 0.404, 0.701, 0.794, 0.380),
            (0, 0.372, 0.915, 0.547, 0.259),
            (0, 0.333, 1.050, 0.460, 0.196),
            (0, 0.304, 1.125, 0.381, 0.128),
        ],
        cut=0.31,
    )
    s.loft(
        "head",
        "nose",
        [
            (0, 0.305, 0.842, 0.567, 0.115),
            (0, 0.303, 1.014, 0.558, 0.142),
            (0, 0.299, 1.126, 0.476, 0.123),
            (0, 0.292, 1.168, 0.401, 0.094),
        ],
        cut=0.31,
    )
    s.loft(
        "head",
        "mouth",
        [
            (0, 0.254, 0.661, 0.635, 0.061),
            (0, 0.236, 0.889, 0.602, 0.051),
            (0, 0.235, 1.088, 0.495, 0.041),
            (0, 0.240, 1.153, 0.398, 0.025),
        ],
        cut=0.25,
    )
    s.loft(
        "jaw",
        "chin",
        [
            (0, 0.239, 0.569, 0.449, 0.139),
            (0, 0.193, 0.743, 0.675, 0.144),
            (0, 0.166, 0.929, 0.591, 0.118),
            (0, 0.184, 1.077, 0.494, 0.084),
            (0, 0.202, 1.141, 0.376, 0.056),
        ],
        cut=0.33,
    )
    # The inside of the jaw is exposed for a few frames during windup.
    s.loft(
        "jaw",
        "palate",
        [
            (0, 0.261, 0.740, 0.475, 0.029),
            (0, 0.223, 0.928, 0.457, 0.031),
            (0, 0.224, 1.096, 0.333, 0.024),
        ],
        cut=0.24,
        fine=True,
    )
    for side in (-1, 1):
        s.loft(
            "head",
            "cheek",
            [
                (side * 0.291, 0.414, 0.468, 0.223, 0.243),
                (side * 0.343, 0.368, 0.622, 0.205, 0.272),
                (side * 0.329, 0.338, 0.750, 0.170, 0.190),
                (side * 0.254, 0.322, 0.933, 0.101, 0.104),
            ],
            cut=0.33,
        )
        s.loft(
            "head",
            "brow",
            [
                (side * 0.328, 0.565, 0.482, 0.188, 0.143),
                (side * 0.334, 0.551, 0.682, 0.209, 0.166),
                (side * 0.275, 0.498, 0.838, 0.160, 0.115),
                (side * 0.199, 0.459, 0.945, 0.112, 0.060),
            ],
            cut=0.27,
        )
        _eye(s, side)
        # Recessed nostril and the pair of forward-facing sensory pits below it.
        s.loft(
            "head",
            "nares",
            [
                (side * 0.182, 0.394, 0.974, 0.117, 0.067),
                (side * 0.177, 0.389, 1.042, 0.125, 0.066),
                (side * 0.152, 0.366, 1.101, 0.078, 0.036),
            ],
            cut=0.30,
        )
        for offset in (0.071, 0.148):
            s.panel(
                "head",
                "pore",
                [
                    (side * (offset - 0.021), 0.281, 1.169),
                    (side * (offset + 0.019), 0.281, 1.169),
                    (side * (offset + 0.021), 0.311, 1.169),
                    (side * (offset - 0.017), 0.311, 1.169),
                ],
                (0, 0, 1),
                fine=True,
            )


def _eye(s, side):
    # The eyelid, cloudy membrane and faint amber slit lie on the same sloping orbit.
    def plane(outline, depth):
        return [(side * (0.430 - 0.59 * (z - 0.741) + depth), y, z) for z, y in outline]

    s.prism(
        "head",
        "socket",
        plane(
            [
                (0.697, 0.467),
                (0.881, 0.391),
                (0.932, 0.426),
                (0.881, 0.475),
                (0.716, 0.515),
            ],
            0,
        ),
        (-side * 0.060, 0, 0),
    )
    for material, depth, outline in [
        ("eyes", 0.003, [(0.730, 0.471), (0.814, 0.417), (0.896, 0.426), (0.865, 0.470)]),
        ("iris", 0.006, [(0.797, 0.430), (0.845, 0.425), (0.867, 0.458), (0.796, 0.464)]),
        ("pupil", 0.009, [(0.826, 0.429), (0.841, 0.438), (0.837, 0.461), (0.820, 0.463)]),
        ("film", 0.012, [(0.730, 0.471), (0.781, 0.455), (0.871, 0.451), (0.862, 0.472)]),
    ]:
        s.panel("head", material, plane(outline, depth), (side, 0, 0.59), light=material == "iris")


def _grain(u, v):
    bits = (u * 19349663) ^ (v * 73856093)
    bits = (bits ^ (bits >> 13)) * 1274126177
    return ((bits ^ (bits >> 16)) & 255) / 255.0


def paint(mat, points, normals):
    x, y, z = points.T
    nx, ny, _ = normals.T
    x = abs(x)
    # Rest-space bedding continues over the bevels and from each crest onto its root.
    u = np.floor((z + 0.41 * x - 0.14 * y) * 48).astype(int)
    v = np.floor((y + 0.42 * x - 0.17 * z) * 48).astype(int)
    chip = _grain(u // 3, v // 2)
    grit = _grain(u, v)
    fleck = (chip - 0.5) * 13 + (grit - 0.5) * 8
    edge = (chip - 0.5) * 0.038
    rgb = np.empty(points.shape, float)

    def fill(code, where=None):
        color = list(bytes.fromhex(code))
        if where is None:
            rgb[:] = color
        else:
            rgb[where] = color

    if mat in ("crust", "brow", "skull", "cheek", "tail"):
        wave = 0.030 * np.sin(13 * z + 3 * x) + 0.014 * np.sin(24 * x - 6 * z)
        level = y + 0.30 * x - 0.142 * z + wave + edge * 0.55
        layer = np.floor(level * 52).astype(int) % 9
        fill("ccb996")
        fill("e9d9b6", (layer >= 3) | (ny > 0.66))
        fill("f8eed2", (layer >= 6) & (ny > 0.18))
        fill("b19878", (layer == 0) & (ny < 0.60))
        fill("fff8e1", (layer == 8) & (ny > 0.46))
        if mat == "crust":
            # Thin branching seams in the exposed top of the salt.
            seam = np.abs((z + 0.29 * x + 0.043 * np.sin(21 * x + 9 * z) + edge + 0.173) % 0.328 - 0.164)
            fill("b9a98e", (ny > 0.40) & (seam < 0.012) & (chip < 0.73))
            pool = np.hypot((x - 0.22) * 1.25, ((z + 0.08) % 0.42 - 0.21) * 0.96) + wave * 0.64 + edge
            fill("dfcda9", (pool < 0.121) & (ny > 0.53))
            fill("fdf2d6", (pool < 0.096) & (ny > 0.53))
            fill("cab797", (pool < 0.066) & (ny > 0.53))
            fill("b79e7f", (pool < 0.042) & (ny > 0.53))
            fill("a48060", (chip < 0.06) & (grit > 0.72))
            fill("998574", (ny < -0.1) | (y < 0.436 + 0.139 * z + edge))
        elif mat == "brow":
            fill("907c64", ny < -0.2)
            fill("fff6d7", (ny > 0.62) & (chip > 0.47))
        elif mat == "tail":
            depth = y - (0.484 + 0.207 * z) + edge
            fill("587779", depth < 0.038)
            fill("354d55", depth < -0.012)
            fill("aca389", depth < -0.061)
            fill("eddfbb", z < -1.616 + edge)
        else:
            lip = y - 0.106 * np.cos(6 * (z - 0.599)) + edge
            fill("8e8c76", lip < 0.353)
            fill("425b5d", lip < 0.286)
            fill("d3c3a0", (y < 0.291 + edge) & (z < 0.87))
            if mat == "cheek":
                fill("344f54", y < 0.402 + 0.31 * (z - 0.74) + edge)
                fill("709294", y < 0.350 + 0.28 * (z - 0.74) + edge)
                fill("c3c3aa", y < 0.307 + 0.22 * (z - 0.74) + edge)
    elif mat in ("flank", "limb", "palm"):
        # Staggered scale rows catch light on the upper lip of each scale.
        row = np.floor((y - 0.11 * z) * 18).astype(int)
        scale_u = (z + 0.59 * x) * 11 + 0.5 * (row % 2)
        scale = _grain(np.floor(scale_u).astype(int), row)
        ridge = (y - 0.11 * z) * 18 - row - 0.54 * abs((scale_u % 1) - 0.5)
        fill("52787b")
        fill("729895", scale > 0.63)
        fill("35565f", (ridge < 0.045) | (scale < 0.21))
        fill("a5c7bd", (ridge > 0.62) & (scale > 0.55))
        if mat == "flank":
            band = y - 0.053 * np.sin(z * 10) + edge
            fill("2e464b", band > 0.441)
            fill("beb399", band < 0.251)
            fill("e3d6b9", y < 0.194 + edge)
        elif mat == "limb":
            fill("354c51", (y < 0.274 + edge) & (y > 0.202 + edge))
            fill("b8b398", (ny > 0.47) & (y > 0.336 + edge))
            fill("e6d9b6", (ny > 0.62) & (y > 0.377 + edge))
            fill("829389", y < 0.143 + edge)
        else:
            fill("455856", y < 0.052)
            fill("abac91", (ny > 0.35) & (chip > 0.39))
    elif mat == "brine":
        fill("3e656f")
        fill("699596", abs(nx) > 0.48)
        fill("91bcba", ny > 0.28)
        fill("c5e1d3", ny > 0.66)
        fill("ecf5e4", (ny > 0.82) & (chip > 0.55))
    elif mat == "chin":
        fill("e6d7b9")
        fill("a29278", (ny < -0.3) | (y < 0.143))
        fill("726a5c", ny > 0.38)
    elif mat == "palate":
        fill("402832")
        fill("83504d", x < 0.092 + edge)
        fill("ad6c5f", (x < 0.071 + edge) & (z > 0.897))
    elif mat == "nose":
        fill("435e61")
        fill("263e45", y < 0.294)
        fill("6f9390", ny > 0.48)
        fill("90aba0", (y > 0.333) & (grit > 0.64))
    elif mat == "nares":
        fill("7e9185")
        fill("34454a", (x > 0.146) & (z > 1.013))
        fill("101d24", (x > 0.157) & (z > 1.033) & (y < 0.404))
    else:
        fill(
            {
                "nail": "fff0c8",
                "mouth": "251f26",
                "pore": "0e1923",
                "socket": "1c282b",
                "eyes": "dbd8b6",
                "iris": "ffd481",
                "pupil": "755336",
                "film": "c7d7cd",
                "digit": "6a8682",
            }[mat]
        )
        fleck *= 0.25
    return np.clip(rgb + fleck[:, None], 0, 255).astype(np.uint8)
