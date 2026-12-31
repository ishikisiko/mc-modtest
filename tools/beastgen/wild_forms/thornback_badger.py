"""荆背獾：宽肩短足，背上的四对木质荆甲沿脊线向后翻起。"""

import itertools

import numpy as np

_SIDES = ((-1, "right"), (1, "left"))
# 甲片中心 Z、甲根高度、半背外宽、荆尖相对于根部的高度与后伸长度。
_PLATES = (
    (0.381, 0.924, 0.408, 0.203, 0.311),
    (0.132, 0.94, 0.375, 0.139, 0.263),
    (-0.119, 0.926, 0.361, 0.166, 0.29),
    (-0.368, 0.881, 0.355, 0.111, 0.225),
)


def sculpt(s):
    s.density = 48
    s.loft(
        "body",
        "mantle",
        [
            (0, 0.627, -0.658, 0.409, 0.366),
            (0, 0.623, -0.503, 0.721, 0.593),
            (0, 0.627, -0.288, 0.801, 0.639),
            (0, 0.638, -0.034, 0.766, 0.64),
            (0, 0.618, 0.253, 0.833, 0.708),
            (0, 0.644, 0.426, 0.857, 0.662),
            (0, 0.632, 0.582, 0.774, 0.557),
            (0, 0.633, 0.728, 0.503, 0.404),
        ],
        cut=0.36,
    )
    s.loft(
        "body",
        "bib",
        [
            (0, 0.318, 0.503, 0.185, 0.103),
            (0, 0.42, 0.569, 0.437, 0.2),
            (0, 0.571, 0.65, 0.573, 0.221),
            (0, 0.737, 0.589, 0.492, 0.149),
        ],
        axis=1,
        cut=0.34,
    )
    s.loft(
        "tail_0",
        "brush",
        [
            (0, 0.658, -0.511, 0.206, 0.227),
            (0, 0.649, -0.687, 0.275, 0.258),
            (0, 0.596, -0.81, 0.317, 0.25),
            (0, 0.509, -0.937, 0.217, 0.158),
            (0, 0.471, -0.991, 0.106, 0.08),
        ],
        cut=0.36,
    )

    _head(s)
    for sign, side in _SIDES:
        _ear_and_eye(s, sign, side)
        _limbs(s, sign, side)
        _thorns(s, sign)


def _head(s):
    # 两眼落在同一段颅骨的斜面上。鼻梁向下收窄，吻部两侧留出乳白色的腮毛。
    s.loft(
        "head",
        "mask",
        [
            (0, 0.671, 0.475, 0.457, 0.36),
            (0, 0.681, 0.648, 0.658, 0.498),
            (0, 0.664, 0.785, 0.594, 0.468),
            (0, 0.631, 0.941, 0.306, 0.316),
        ],
        cut=0.305,
    )
    s.loft(
        "head",
        "bridge",
        [
            (0, 0.762, 0.812, 0.259, 0.234),
            (0, 0.684, 0.949, 0.22, 0.215),
            (0, 0.599, 1.103, 0.161, 0.133),
        ],
        cut=0.32,
    )
    s.loft(
        "head",
        "muzzle",
        [
            (0, 0.574, 0.795, 0.438, 0.212),
            (0, 0.563, 0.965, 0.37, 0.156),
            (0, 0.552, 1.101, 0.295, 0.125),
            (0, 0.558, 1.138, 0.25, 0.088),
        ],
        cut=0.28,
    )
    s.loft(
        "head",
        "nose",
        [
            (0, 0.601, 1.058, 0.186, 0.129),
            (0, 0.593, 1.132, 0.223, 0.117),
            (0, 0.58, 1.176, 0.179, 0.081),
        ],
        cut=0.34,
    )
    s.loft(
        "head",
        "lip",
        [
            (0, 0.511, 0.815, 0.367, 0.11),
            (0, 0.482, 0.992, 0.347, 0.056),
            (0, 0.492, 1.122, 0.247, 0.045),
        ],
        cut=0.32,
    )
    s.loft(
        "head",
        "chin",
        [
            (0, 0.501, 0.665, 0.416, 0.181),
            (0, 0.452, 0.89, 0.385, 0.114),
            (0, 0.441, 1.024, 0.302, 0.081),
            (0, 0.468, 1.106, 0.214, 0.047),
        ],
        cut=0.28,
    )
    for sign, _ in _SIDES:
        s.loft(
            "head",
            "cheek",
            [
                (sign * 0.151, 0.581, 0.967, 0.073, 0.106),
                (sign * 0.213, 0.558, 0.841, 0.168, 0.158),
                (sign * 0.275, 0.548, 0.709, 0.18, 0.222),
                (sign * 0.343, 0.514, 0.589, 0.101, 0.127),
                (sign * 0.391, 0.474, 0.539, 0.035, 0.04),
            ],
            cut=0.28,
        )
        s.loft(
            "head",
            "nostril",
            [
                (sign * 0.063, 0.575, 1.166, 0.049, 0.036),
                (sign * 0.061, 0.576, 1.18, 0.039, 0.026),
            ],
            cut=0,
            fine=True,
        )


def _ear_and_eye(s, sign, side):
    ear = "ear_" + side
    s.loft(
        ear,
        "ear",
        [
            (sign * 0.204, 0.779, 0.668, 0.182, 0.137),
            (sign * 0.232, 0.894, 0.646, 0.207, 0.131),
            (sign * 0.249, 0.975, 0.62, 0.169, 0.109),
            (sign * 0.249, 1.006, 0.611, 0.105, 0.069),
        ],
        axis=1,
        cut=0.37,
    )
    s.prism(
        ear,
        "ear_in",
        [
            (sign * 0.167, 0.865, 0.73),
            (sign * 0.288, 0.883, 0.729),
            (sign * 0.306, 0.938, 0.702),
            (sign * 0.266, 0.975, 0.682),
            (sign * 0.205, 0.963, 0.688),
        ],
        (0, 0, -0.058),
    )

    # 眼角随脸侧斜切，眉骨和瞳孔分层，正面和俯视都能看到虹膜。
    def strip(mat, columns, depth=0.0, *, light=False, fine=False):
        edges = []
        for x, low, high in columns:
            z = 0.947 - max(0.0, x - 0.153) * (0.156 / 0.144) + depth
            edges.append(((sign * x, low, z), (sign * x, high, z)))
        for (a, b), (c, d) in itertools.pairwise(edges):
            s.panel("head", mat, [a, c, d, b], (sign, 0, 1), light=light, fine=fine)

    strip("socket", [(0.14, 0.663, 0.714), (0.188, 0.632, 0.747), (0.241, 0.665, 0.772), (0.281, 0.734, 0.759)])
    strip(
        "eyes",
        [(0.144, 0.675, 0.704), (0.184, 0.649, 0.726), (0.226, 0.678, 0.746), (0.247, 0.731, 0.746)],
        0.004,
        light=True,
    )
    strip("pupil", [(0.165, 0.658, 0.725), (0.192, 0.654, 0.734), (0.2, 0.68, 0.735)], 0.008)
    strip("spark", [(0.18, 0.696, 0.72), (0.197, 0.696, 0.72)], 0.011, light=True, fine=True)
    s.loft(
        "head",
        "brow",
        [
            (sign * 0.108, 0.731, 0.931, 0.035, 0.059),
            (sign * 0.195, 0.77, 0.875, 0.067, 0.097),
            (sign * 0.277, 0.797, 0.776, 0.073, 0.093),
            (sign * 0.301, 0.8, 0.689, 0.037, 0.077),
        ],
        axis=0,
        cut=0.25,
    )


def _limbs(s, sign, side):
    for row in ("front", "hind"):
        leg = row + "_" + side
        paw = leg + "_paw"
        x, _, z = s.rig.bones[leg]["origin"]
        _, ankle, toe = s.rig.bones[paw]["origin"]
        front = row == "front"
        if front:
            rings = [
                (x * 0.87, 0.882, z - 0.025, 0.203, 0.262),
                (x * 1.05, 0.722, z - 0.003, 0.316, 0.405),
                (x * 1.09, 0.516, z - 0.019, 0.327, 0.354),
                (x * 1.1, 0.357, z - 0.063, 0.253, 0.281),
                (x * 1.12, 0.232, toe - 0.025, 0.208, 0.215),
                (x * 1.13, ankle - 0.064, toe, 0.192, 0.184),
            ]
        else:
            rings = [
                (x * 0.78, 0.849, z + 0.047, 0.193, 0.278),
                (x * 0.98, 0.668, z + 0.047, 0.319, 0.434),
                (x * 1.04, 0.501, z + 0.073, 0.328, 0.443),
                (x * 1.048, 0.394, z + 0.071, 0.274, 0.321),
                (x * 1.046, 0.261, z - 0.038, 0.193, 0.211),
                (x * 1.047, ankle - 0.06, toe - 0.018, 0.177, 0.19),
            ]
        s.loft(leg, row, rings, axis=1, cut=0.335)
        x *= 1.13 if front else 1.047
        size = 1.0 if front else 0.89
        s.loft(
            paw,
            "paw",
            [
                (x, 0.164, toe - 0.006, size * 0.2, 0.2),
                (x, 0.108, toe + 0.029, size * 0.271, 0.302),
                (x, 0.041, toe + 0.031, size * 0.292, 0.307),
                (x, 0, toe + 0.03, size * 0.26, 0.249),
            ],
            axis=1,
            cut=0.32,
        )
        for digit in (-1, 0, 1):
            center = x + digit * size * 0.086
            reach = toe + (0.291 if front else 0.248) - abs(digit) * 0.022
            s.loft(
                paw,
                "toe",
                [
                    (center, 0.066, toe + 0.094, 0.085 * size, 0.108),
                    (center, 0.058, toe + 0.185 - abs(digit) * 0.016, 0.092 * size, 0.1),
                    (center, 0.047, toe + 0.209 - abs(digit) * 0.016, 0.067 * size, 0.062),
                ],
                cut=0.26,
                fine=True,
                cap=(False, True),
            )
            s.loft(
                paw,
                "claw",
                [
                    (center, 0.066, toe + 0.143, 0.061 * size, 0.061),
                    (center + digit * 0.006, 0.061, reach - 0.047, 0.057 * size, 0.047),
                    (center + digit * 0.013, 0.013, reach, 0.03 * size, 0.021),
                ],
                cut=0,
                cap=(False, True),
            )


def _thorns(s, sign):
    for i, (z, y, width, rise, sweep) in enumerate(_PLATES):
        bone = f"plate_{i}_{'n1' if sign < 0 else '1'}"
        s.loft(
            bone,
            f"bark{i}",
            [
                (sign * 0.005, y - 0.014, z + 0.081, 0.127, 0.179),
                (sign * width * 0.367, y + 0.013, z + 0.037, 0.159, 0.336),
                (sign * width * 0.876, y + 0.011, z - 0.042, 0.127, 0.26),
                (sign * width * 1.082, y - 0.055, z - 0.114, 0.078, 0.153),
            ],
            axis=0,
            cut=0.36,
        )
        spread = (0.822, 0.664, 0.895, 0.66)[i]
        s.loft(
            bone,
            f"thorn{i}",
            [
                (sign * width * 0.433, y + 0.042, z + 0.075, width * 0.397, 0.074),
                (sign * width * 0.554, y + 0.089, z - 0.072, width * 0.327, 0.12),
                (sign * width * (spread - 0.13), y + rise * 0.825, z - sweep * 0.657, width * 0.16, 0.07),
                (sign * width * spread, y + rise, z - sweep, width * 0.032, 0.014),
            ],
            cut=0.28,
        )


def _patches(u, v):
    """相邻毛束和苔藓共享色块，位置以静止姿势为准。"""
    mixed = u * 1973 + v * 9277
    mixed = (mixed ^ (mixed >> 7)) * 193631
    return ((mixed ^ (mixed >> 11)) & 255) / 255.0


def paint(mat, points, normals, *, elite=False):
    x, y, z = points.T
    x = np.abs(x)
    ny = normals[:, 1]
    rgb = np.empty_like(points, dtype=float)

    def fill(hex_color, where=slice(None)):
        rgb[where] = tuple(bytes.fromhex(hex_color))

    # 面纹跟随眼线向耳根抬起，四肢的毛束则沿关节向下收拢。
    u = np.floor((z + 0.49 * x - 0.42 * y) * 42).astype(int)
    v = np.floor((y - 0.36 * x - 0.27 * z) * 42).astype(int)
    tuft = _patches(u // 4, v // 2)
    grain = _patches(u, v)
    fringe = (tuft - 0.5) * 0.052 + (grain - 0.5) * 0.014
    shade = (np.floor(tuft * 4) - 1.5) * 5 + (grain > 0.85) * 6 + np.round(ny * 3) * 3

    dark, mid, base, guard, tip = (
        ("1c1e29", "303440", "474e5c", "656f7f", "9ba3af")
        if elite
        else ("241d20", "3e312d", "5f493a", "826953", "aa9273")
    )
    bone, cream, frost = ("c7ad84", "efdcbc", "fff2d7") if elite else ("ad9879", "e2d2ac", "fbefcd")
    if mat in ("mantle", "front", "hind"):
        fill(mid)
        if mat == "mantle":
            line = 0.537 + 0.115 * np.cos((z - 0.065) * 5) - 0.155 * x + fringe
            fill(base, y > line - 0.103)
            fill(guard, y > line + 0.051)
            fill(tip, (y > line + 0.129) & (tuft > 0.55))
            fill(mid, (y > 0.825 + fringe) | (z > 0.51 + fringe))
            fill(dark, y < 0.372 + fringe)
        else:
            offset = z - (0.375 if mat == "front" else -0.43)
            line = y - 0.386 * offset - fringe
            fill(dark, line < 0.314)
            fill(base, line > 0.53)
            fill(guard, line > 0.652)
            fill(tip, (line > 0.707) & (tuft > 0.46))
            fill(mid, (line > 0.804) | (x < 0.245))
            fill(base, (line > 0.422) & (line < 0.465) & (offset < 0.05))
    elif mat == "brush":
        fill(base)
        fill(guard, y > 0.591 + fringe - 0.49 * (z + 0.761))
        fill(tip, (ny > 0.42) & (tuft > 0.56))
        fill(mid, (z < -0.846 + fringe) | (ny < -0.25))
        fill(dark, z < -0.922 + fringe)
    elif mat == "bib":
        fill(mid)
        fill(bone, y > 0.466 + 0.55 * x + fringe)
        fill(cream, y > 0.523 + 0.55 * x + fringe)
        fill(dark, y < 0.414 + 0.55 * x + fringe)
    elif mat in ("mask", "bridge"):
        fill(dark)
        line = y + 0.47 * (z - 0.78) + fringe * 0.4
        fill(mid, line > 0.795)
        fill(base, (line > 0.819) & (x > 0.167))
        fill(bone, line < 0.616)
        fill(cream, line < 0.563)
        stripe = 0.071 + 0.205 * (0.942 - z) + fringe * 0.37
        if mat == "bridge":
            stripe = 0.098 - 0.081 * (z - 0.93) + fringe * 0.25
        fill(bone, x < stripe + 0.02)
        fill(cream, x < stripe)
        fill(frost, (x < stripe * 0.59) & (ny > 0.25))
        shade *= 0.64
    elif mat == "brow":
        fill("a9753d" if elite else base)
        fill("ebbb69" if elite else guard, ny > 0.16)
        fill("f8da94" if elite else tip, (ny > 0.75) & (x > 0.185))
        fill(mid, ny < -0.36)
    elif mat in ("cheek", "muzzle", "chin"):
        fill(cream)
        if mat == "cheek":
            line = y - 0.33 * (z - 0.667) + fringe
            fill(bone, line < 0.508)
            fill(guard, line < 0.457)
            fill(frost, (line > 0.551) & (z > 0.674))
        elif mat == "muzzle":
            fill(frost, ny > 0.31)
            fill(bone, y < 0.531 + fringe * 0.45)
            fill(guard, (grain > 0.84) & (y < 0.577) & (x > 0.14) & (z > 0.958))
        else:
            fill(bone, ny < -0.21)
            fill(guard, z < 0.797 + fringe)
        shade *= 0.62
    elif mat == "ear":
        fill(mid)
        fill(dark, (ny < 0.15) & (y < 0.94))
        fill("dcab59" if elite else bone, (y > 0.953 + fringe * 0.35) | (x > 0.308))
        fill("ffe0a0" if elite else cream, y > 0.983)
    elif mat == "ear_in":
        fill("50302b")
        fill("9f6051", y > 0.91 + 0.46 * (x - 0.213))
        fill("ce906d", (y > 0.936) & (x < 0.266))
    elif mat == "nose":
        fill("23212a")
        fill("403c43", ny > 0.5)
        fill("68636a", (ny > 0.65) & (z > 1.116) & (x < 0.064))
        fill("17151b", ny < -0.35)
        shade *= 0.35
    elif mat in ("lip", "nostril", "socket", "pupil"):
        fill("110e16")
        shade *= 0
    elif mat == "eyes":
        fill("d66218")
        fill("ffae28", y < 0.724)
        fill("ffe681", y < 0.69)
        shade *= 0
    elif mat == "spark":
        fill("fffce8")
        shade *= 0
    elif mat in ("paw", "toe"):
        fill(dark)
        fill(mid, ny > 0.25)
        fill(base, (ny > 0.7) & (mat == "toe"))
        fill("14121a", y < 0.036)
        shade *= 0.49
    elif mat == "claw":
        fill(bone)
        fill(cream, ny > 0.08)
        fill(frost, (ny > 0.45) & (y < 0.066))
        fill(guard, ny < -0.38)
        shade *= 0.35
    elif mat.startswith(("bark", "thorn")):
        center, _, width, _, sweep = _PLATES[int(mat[-1])]
        # 沿甲缘内缩的年轮，老木色从斜切面露出；守树獾沿同一纹路包金。
        depth = center - z
        across = x / width
        ring = np.maximum(abs(across - 0.5) * 1.9, abs(depth + 0.106 - 0.203 * across) * 6.8)
        wood = np.floor((x + 0.34 * z + 0.025 * np.cos(z * 17)) * 52).astype(int)
        fiber = _patches(wood, u // 6)
        if mat.startswith("bark"):
            fill("79452a" if elite else "52372a")
            fill("ac6d31" if elite else "895934", ny > -0.26)
            fill("df9e43" if elite else "b2874f", ny > 0.06)
            top = ny > 0.59
            fill("c08234" if elite else "535831", top)
            fill("dfa544" if elite else "81843d", top & (ring < 0.816 + fringe))
            fill("eab958" if elite else "a3a851", top & (ring < 0.674 + fringe))
            fill("ffd47a" if elite else "c7c571", top & (ring < 0.55 + fringe) & (tuft > 0.34))
            fill("ffde87" if elite else "b8b15a", (ring > 0.843) & (ny > 0.22))
            fill("ffedb3" if elite else "ddd681", (ring > 0.923) & (ny > 0.6))
            fill("884823" if elite else "604429", (fiber > 0.8) & (ny < 0.1))
            shade += (fiber - 0.5) * 17
        else:
            length = depth / sweep
            fill("844327" if elite else "614129")
            fill("b57630" if elite else "83522f", ny > -0.15)
            fill("eab454" if elite else "a07541", ny > 0.39)
            fill("d19444" if elite else "725632", (length < 0.32) & (fiber < 0.35))
            fill("ffdc86" if elite else "dfb471", (length > 0.47) & (ny > 0.08))
            fill("ffeeae" if elite else "efd19a", length > 0.76)
            fill("fffae1" if elite else "ffecb6", (length > 0.76) & (ny > 0.55))
            shade += (fiber - 0.5) * 14
    else:
        raise ValueError(f"Unknown badger material: {mat}")
    return np.clip(rgb + shade[:, None], 0, 255).astype(np.uint8)
