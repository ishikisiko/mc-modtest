"""吞火蟾：宽吻、成对的储火颊囊和蹲伏的折腿。"""

import itertools

import numpy as np


def sculpt(s):
    s.density = 34
    s.loft(
        "body",
        "hide",
        [
            (0, 0.66, -1.19, 0.71, 0.50),
            (0, 0.76, -0.99, 1.22, 0.91),
            (0, 0.81, -0.67, 1.61, 1.16),
            (0, 0.82, -0.30, 1.84, 1.27),
            (0, 0.79, 0.10, 1.88, 1.28),
            (0, 0.80, 0.40, 1.72, 1.13),
            (0, 0.84, 0.71, 1.39, 0.80),
        ],
        cut=0.38,
    )
    _throat(s)
    for side, suffix in ((1, "left"), (-1, "right")):
        _face(s, side)
        _eye(s, side)
        _back(s, side)
        _foreleg(s, side, "leg_front_" + suffix)
        _hindleg(s, side, "leg_back_" + suffix)


def _throat(s):
    # 留出腹骨蓄力时向前膨胀的余量，发光面只覆盖喉下的腹皮。
    s.loft(
        "belly",
        "throat",
        [
            (0, 0.58, -0.33, 1.12, 0.73),
            (0, 0.57, 0.22, 1.63, 0.91),
            (0, 0.55, 0.74, 1.59, 0.80),
            (0, 0.53, 1.02, 1.39, 0.67),
            (0, 0.52, 1.18, 1.06, 0.48),
        ],
        cut=0.34,
        cap=(False, True),
    )
    s.panel(
        "belly",
        "fire",
        [
            (-0.48, 0.63, 1.184),
            (0.48, 0.63, 1.184),
            (0.37, 0.312, 1.184),
            (-0.37, 0.312, 1.184),
        ],
        (0, 0, 1),
        light=True,
    )

    for a in (-1, 1):
        s.loft(
            "belly",
            "sac",
            [
                (a * 0.76, 0.47, 0.55, 0.35, 0.39),
                (a * 0.85, 0.60, 0.56, 0.54, 0.66),
                (a * 0.89, 0.84, 0.53, 0.66, 0.84),
                (a * 0.84, 1.02, 0.49, 0.62, 0.82),
                (a * 0.75, 1.22, 0.44, 0.43, 0.49),
            ],
            axis=1,
            cut=0.39,
        )


def _face(s, a):
    # 同一截面从枕部绕到鼻端、上下唇和下颌。嘴角向后收进颊囊。
    sections = [
        # 横向距离、吻端、口缝高度、额顶、颅后
        (0, 1.369, 0.897, 1.34, -0.03),
        (0.29, 1.353, 0.893, 1.38, -0.01),
        (0.57, 1.289, 0.858, 1.395, 0.02),
        (0.79, 1.122, 0.797, 1.357, 0.10),
        (0.987, 0.728, 0.762, 1.17, 0.29),
    ]
    rings = []
    for x, nose, line, high, back in sections:
        length = nose - back
        profile = [
            (high - 0.20, back),
            (high, back + length * 0.37),
            (high - 0.04, back + length * 0.66),
            (line + 0.264, nose - 0.108),
            (line + 0.119, nose - 0.024),
            (line + 0.038, nose),
            (line + 0.015, nose - 0.043),
            (line - 0.052, nose - 0.049),
            (line - 0.069, nose - 0.02),
            (line - 0.136, nose - 0.053),
            (line - 0.209, nose - 0.17),
            (line - 0.192, back + length * 0.35),
            (line - 0.06, back),
        ]
        rings.append([(a * x, y, z) for y, z in profile])

    materials = (
        "crown",
        "crown",
        "snout",
        "snout",
        "lip",
        "seam",
        "maw",
        "seam",
        "lower",
        "lower",
        "chin",
        "chin",
        "crown",
    )
    for inner, outer in itertools.pairwise(rings):
        for i, mat in enumerate(materials):
            j = (i + 1) % len(inner)
            _, y, z = inner[i]
            _, y2, z2 = inner[j]
            s.panel("head", mat, [inner[i], inner[j], outer[j], outer[i]], (0, z2 - z, y - y2))
    # 侧面收口，口缝的凹槽保留到底。
    edge = rings[-1]
    center = (edge[0][0], 0.82, 0.45)
    for i in (0, 3, 7, 9, 11):
        s.panel("head", materials[i], [center, edge[i], edge[i + 1], edge[(i + 2) % len(edge)]], (a, 0, 0))
    for i in (2, 5, 6):
        p, q = edge[i], edge[i + 1]
        mid = tuple(0.5 * (u + v) for u, v in zip(p, q))
        s.panel("head", materials[i], [center, p, mid, q], (a, 0, 0))

    # 鼻孔周围有矮的硬皮边。
    s.loft(
        "head",
        "nose",
        [
            (a * 0.206, 1.182, 1.156, 0.186, 0.116),
            (a * 0.193, 1.181, 1.275, 0.156, 0.112),
            (a * 0.183, 1.159, 1.307, 0.117, 0.085),
        ],
        cut=0.33,
        cap=(False, True),
    )
    s.panel(
        "head",
        "seam",
        [
            (a * 0.145, 1.135, 1.309),
            (a * 0.190, 1.185, 1.309),
            (a * 0.227, 1.178, 1.309),
            (a * 0.209, 1.134, 1.309),
        ],
        (0, 0, 1),
    )


def _eye(s, a):
    # 高起的眼窝延伸到耳后，眉棱向外抬高。
    s.loft(
        "head",
        "ridge",
        [
            (a * 0.718, 1.242, 0.118, 0.228, 0.193),
            (a * 0.695, 1.377, 0.442, 0.474, 0.425),
            (a * 0.642, 1.433, 0.706, 0.583, 0.503),
            (a * 0.622, 1.393, 0.883, 0.514, 0.435),
            (a * 0.464, 1.321, 1.024, 0.227, 0.198),
        ],
        cut=0.34,
    )

    def facet(mat, outline, depth, thickness=0, *, fine=False):
        front = [(a * x, y, depth - 0.52 * (x - 0.606)) for x, y in outline]
        if thickness:
            s.prism("head", mat, front, (-a * 0.43 * thickness, 0, -thickness), fine=fine)
        else:
            s.panel("head", mat, front, (a * 0.52, 0, 1), fine=fine)

    facet(
        "socket",
        [
            (0.343, 1.446),
            (0.782, 1.608),
            (0.868, 1.497),
            (0.81, 1.306),
            (0.574, 1.237),
            (0.407, 1.285),
        ],
        1.139,
        0.201,
    )
    facet(
        "eyes",
        [
            (0.398, 1.429),
            (0.754, 1.562),
            (0.82, 1.469),
            (0.77, 1.334),
            (0.582, 1.28),
            (0.466, 1.317),
        ],
        1.15,
        0.038,
    )
    facet("pupil", [(0.538, 1.509), (0.642, 1.552), (0.654, 1.399), (0.531, 1.381)], 1.154)
    facet("pupil", [(0.531, 1.381), (0.654, 1.399), (0.615, 1.287), (0.561, 1.30)], 1.154)
    facet("spark", [(0.511, 1.465), (0.569, 1.465), (0.569, 1.415), (0.511, 1.415)], 1.158)
    facet(
        "brow",
        [
            (0.306, 1.418),
            (0.392, 1.512),
            (0.69, 1.696),
            (0.826, 1.692),
            (0.875, 1.595),
        ],
        1.183,
        0.285,
    )
    facet(
        "lower",
        [
            (0.42, 1.3),
            (0.593, 1.242),
            (0.607, 1.178),
            (0.486, 1.212),
        ],
        1.146,
        0.14,
        fine=True,
    )
    facet(
        "lower",
        [
            (0.593, 1.242),
            (0.839, 1.321),
            (0.774, 1.22),
            (0.607, 1.178),
        ],
        1.146,
        0.14,
        fine=True,
    )


def _back(s, a):
    # 两条由粗到细的耳后腺，压入宽背上方。
    s.loft(
        "body",
        "ridge",
        [
            (a * 0.377, 1.123, -1.006, 0.13, 0.117),
            (a * 0.50, 1.293, -0.668, 0.211, 0.189),
            (a * 0.599, 1.37, -0.282, 0.333, 0.229),
            (a * 0.65, 1.343, 0.062, 0.383, 0.271),
            (a * 0.706, 1.281, 0.34, 0.231, 0.155),
        ],
        cut=0.32,
    )
    for x, y, z, size in (
        (0.23, 1.424, 0.097, 0.119),
        (0.346, 1.449, -0.189, 0.165),
        (0.17, 1.444, -0.39, 0.115),
        (0.268, 1.39, -0.626, 0.14),
        (0.168, 1.301, -0.834, 0.097),
        (0.64, 1.405, -0.423, 0.142),
        (0.672, 1.433, -0.128, 0.196),
        (0.812, 1.276, 0.062, 0.166),
    ):
        _wart(s, "body", a * x, y, z, size)


def _wart(s, bone, x, y, z, size):
    s.loft(
        bone,
        "wart",
        [
            (x, y - size * 0.47, z, size * 1.21, size * 1.32),
            (x, y + size * 0.29, z, size, size * 1.13),
            (x, y + size * 0.55, z, size * 0.66, size * 0.79),
        ],
        axis=1,
        cut=0.32,
        fine=True,
        cap=(False, True),
    )


def _foreleg(s, a, bone):
    s.loft(
        bone,
        "arm",
        [
            (a * 0.751, 0.926, 0.358, 0.333, 0.35),
            (a * 0.907, 0.703, 0.364, 0.50, 0.541),
            (a * 1.065, 0.493, 0.392, 0.411, 0.437),
            (a * 1.081, 0.369, 0.566, 0.372, 0.447),
            (a * 0.997, 0.192, 0.859, 0.251, 0.285),
            (a * 0.983, 0.11, 0.925, 0.237, 0.223),
        ],
        axis=1,
        cut=0.35,
    )
    _paw(s, a, bone, 0.977, 0.96, 0.41)


def _hindleg(s, a, bone):
    # 膝盖朝前，粗大腿的下缘留出折返至脚跟的胫部。
    s.loft(
        bone,
        "thigh",
        [
            (a * 0.679, 0.731, -1.052, 0.441, 0.421),
            (a * 0.817, 0.787, -0.866, 0.724, 0.694),
            (a * 0.96, 0.736, -0.566, 0.763, 0.844),
            (a * 1.028, 0.622, -0.265, 0.653, 0.709),
            (a * 1.056, 0.531, -0.027, 0.512, 0.477),
            (a * 1.033, 0.469, 0.095, 0.336, 0.259),
        ],
        cut=0.39,
    )
    s.loft(
        bone,
        "shin",
        [
            (a * 0.928, 0.214, -1.212, 0.263, 0.214),
            (a * 1.011, 0.251, -0.994, 0.42, 0.328),
            (a * 1.112, 0.309, -0.687, 0.458, 0.412),
            (a * 1.155, 0.349, -0.373, 0.374, 0.337),
            (a * 1.12, 0.417, -0.054, 0.373, 0.236),
        ],
        cut=0.35,
    )
    s.loft(
        bone,
        "ankle",
        [
            (a * 0.948, 0.147, -1.21, 0.237, 0.175),
            (a * 1.01, 0.135, -0.935, 0.354, 0.27),
            (a * 1.133, 0.114, -0.647, 0.303, 0.221),
            (a * 1.154, 0.087, -0.474, 0.265, 0.162),
        ],
        cut=0.27,
    )
    _paw(s, a, bone, 1.028, -0.495, 0.435)
    for x, y, z, size in (
        (0.962, 1.129, -0.69, 0.19),
        (1.124, 1.125, -0.494, 0.145),
        (1.03, 1.008, -0.339, 0.136),
    ):
        _wart(s, bone, a * x, y, z, size)


def _paw(s, a, bone, x, z, length):
    s.loft(
        bone,
        "palm",
        [
            (a * x, 0.117, z - 0.154, 0.23, 0.177),
            (a * x, 0.095, z + 0.021, 0.378, 0.19),
            (a * x, 0.064, z + 0.143, 0.389, 0.115),
        ],
        cut=0.27,
    )
    for dx, reach in ((-0.297, 0.72), (-0.105, 1), (0.119, 0.97), (0.291, 0.68)):
        tip = z + length * reach
        s.loft(
            bone,
            ["digit", "pad"],
            [
                (a * (x + dx * 0.419), 0.078, z + 0.046, 0.098, 0.11),
                (a * (x + dx * 0.918), 0.047, tip - 0.072, 0.099, 0.094),
                (a * (x + dx), 0.036, tip, 0.10, 0.072),
            ],
            cut=0,
            cap=(False, True),
        )


# 皮肤由冷黑、熟褐过渡到红铜色，琥珀黄留给眼、喉囊和裂纹。
_HIDE = ("24191c", "382325", "52302a", "6d402d", "8c512e", "aa642f", "c67c3a", "dd9b52", "f0bc72", "ffde94")


def _grain(u, v):
    bits = (u * 19349663) ^ (v * 73856093)
    bits = (bits ^ (bits >> 13)) * 1274126177
    return ((bits ^ (bits >> 16)) & 255) / 255.0


def _pebbles(u, v):
    # 错行的疣点，粗糙的外圈下缘比中央暗，上缘留出铜色高光。
    row = v // 6
    column = (u + row * 4) // 8
    seed = _grain(column, row)
    dx = (u + row * 4) % 8 - 3 - (seed > 0.45)
    dy = v % 6 - 2 - (seed > 0.7)
    d = np.maximum(abs(dx), abs(dy)) + 0.4 * np.minimum(abs(dx), abs(dy))
    active = seed > 0.34
    core = d < 1.3 + seed
    rim = active & ~core & (d < 2.1 + seed)
    return np.select([rim & (dy <= 0), active & core & (dy >= 1), active & core], [-1.6, 1.8, 0.65], default=0.0)


def paint(mat, points, normals):
    palette = np.array([list(bytes.fromhex(c)) for c in _HIDE])
    x, y, z = points.T
    x = abs(x)
    ny = normals[:, 1]
    # 以静止姿态的坐标衔接相邻切面，斑纹沿背和后腿延伸。
    u = np.floor(28 * (x + 0.37 * z - 0.44 * y)).astype(int)
    v = np.floor(28 * (0.84 * y + 0.78 * z + 0.14 * x)).astype(int)
    patch = _grain(u // 6, v // 5) - 0.5
    speck = _grain(u // 2, v // 2) - 0.5
    grit = _grain(u, v) - 0.5
    uneven = 0.045 * patch + 0.025 * speck
    tone = 3.7 + 0.66 * ny + 0.94 * patch + 0.67 * speck
    rgb = np.empty(points.shape, dtype=float)

    def tint(code, mask):
        rgb[mask] = list(bytes.fromhex(code))

    if mat in ("socket", "pupil", "spark", "seam", "maw", "eyes"):
        if mat == "eyes":
            rgb[:] = (255, 192, 30)
            tint("ff8721", y < 1.367)
            tint("ffeb72", (y > 1.39) & (y < 1.482))
            tint("cd5b17", y > 1.476 + 0.29 * (x - 0.58))
        elif mat == "spark":
            rgb[:] = (255, 255, 234)
        elif mat == "maw":
            rgb[:] = (38, 13, 15)
            tint("95341d", x < 0.41 + uneven)
            tint("ff842b", (x < 0.22 + uneven) & (y < 0.882))
        else:
            rgb[:] = (22, 13, 17)
        return rgb.astype(np.uint8)

    if mat == "hide":
        stripe = x - 0.35 - 0.104 * np.cos(4.5 * (z + 0.3)) + uneven
        tone += _pebbles(u, v)
        tone -= 1.6 * (abs(stripe) < 0.108)
        tone += 1.5 * (abs(stripe + 0.132) < 0.039)
        tone += 1.3 * (x < 0.04 + uneven)
        tone -= 1.3 * (y < 0.76 + uneven)
    elif mat in ("ridge", "wart"):
        tone += _pebbles(u, v) * 0.58
        tone -= 1.2 * (ny < 0.22)
        tone += 1.1 * (ny > 0.57)
        if mat == "wart":
            tone += 1.1 * (ny > 0.93)
        else:
            tone += 1.7 * (abs(y - 1.259 - 0.257 * z + uneven) < 0.038)
    elif mat in ("crown", "snout", "nose"):
        line = 0.99 - 0.13 * x + uneven
        tone += 1.4 * (y < line + 0.094)
        tone -= 1.8 * ((x > 0.42 + uneven) & (y > line + 0.09))
        tone += 0.9 * (x < 0.115 + 0.32 * (y - 1.22) + uneven)
        tone += _pebbles(u, v) * 0.75
        if mat == "nose":
            tone += 1.1
    elif mat == "brow":
        tone += 1.5
        tone -= 1.7 * (y < 1.461 + 0.34 * (x - 0.33) + uneven)
        tone -= 1.1 * (z + 0.52 * (x - 0.606) < 0.939 + uneven)
    elif mat in ("lip", "lower", "chin"):
        tone += 2.5 if mat == "lower" else 1.2
        tone -= 1.65 * (x > 0.673 + uneven)
        tone -= 1.5 * (np.cos(31 * x + 3 * y) + patch > 0.89)
    elif mat in ("arm", "thigh", "shin", "palm", "ankle", "digit", "pad"):
        tone += _pebbles(u, v) * 0.8
        if mat == "thigh":
            band = y + 0.58 * z + uneven
            tone -= 1.7 * ((band < 0.474) | (abs(band - 0.697) < 0.069))
            tone += 1.8 * (abs(band - 0.557) < 0.046)
        elif mat in ("arm", "shin"):
            tone -= 1.17 * (y < 0.506 + uneven)
            tone += 1.48 * (abs(y + 0.24 * z - 0.596) < 0.05 + uneven)
        elif mat == "pad":
            tone += 2.1
        else:
            tone -= 1.55
    elif mat in ("sac", "throat", "fire"):
        if mat == "sac":
            across = z - 0.59
            d = np.hypot(across * 1.91, (y - 0.808) * 2.37) + uneven
            d += np.maximum(0, 1.084 - x) * 1.46
        else:
            across = x
            d = np.hypot(across * 1.28, (y - 0.528) * 2.96) + uneven
            d += np.maximum(0, 1.14 - z) * 2.1
        d += 0.073 * np.sin(across * 32 - 9 * y) + 0.054 * np.sin(across * 16 + 4 * y)
        tone += 1.45 - 3 * d
        tone += 1.65 * (abs(d - 0.85) < 0.056)
        tone -= 1.3 * (d > 0.947)
    else:
        raise ValueError(f"Unknown ember toad material: {mat}")

    rgb[:] = palette[np.clip(np.rint(tone).astype(int), 0, len(palette) - 1)]
    if mat in ("throat", "fire", "sac"):
        tint("8c311d", d < 0.806)
        tint("c7471c", d < 0.704)
        tint("e9681d", d < 0.582)
        tint("ff9b27", d < 0.436)
        tint("ffd564", d < 0.249)
        # 焦皮顺着囊壁的弧度开裂。
        fault = np.abs(np.sin(d * 17 + 5 * x + 2 * z + uneven * 12))
        tint("ffb335", (fault < 0.32) & (d < 0.81) & (d > 0.47))
    elif mat in ("hide", "ridge", "thigh"):
        crack = np.abs(np.cos(8 * z + 3 * y) + np.sin(12 * x - y * 8) + uneven * 5)
        ember = (patch > 0.08) & (crack < 0.22) & (y > 0.712)
        tint("ac3a1d", ember)
        tint("ff8125", ember & (crack < 0.097))
    rgb += (grit * 9 + speck * 6)[:, None]
    return np.clip(rgb, 0, 255).astype(np.uint8)
