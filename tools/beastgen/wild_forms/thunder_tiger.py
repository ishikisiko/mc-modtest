"""雷角山君。坐标为绑定姿势，单位为应用模型倍率之前的格。"""

import itertools

import numpy as np

_SIDES = ((-1, "right"), (1, "left"))


def sculpt(s):
    s.density = 30
    # 前胸下沉，肋弓向腰侧收起，后半截躯干随髋部转动。
    s.loft(
        "ribcage",
        "barrel",
        [
            (0, 1.09, -0.40, 0.81, 0.62),
            (0, 1.06, -0.19, 1.01, 0.86),
            (0, 1.03, 0.17, 1.17, 1.03),
            (0, 1.04, 0.51, 1.23, 1.14),
            (0, 1.06, 0.79, 1.07, 1.13),
            (0, 1.10, 1.035, 0.78, 0.87),
            (0, 1.17, 1.18, 0.59, 0.58),
        ],
        cut=0.36,
    )
    s.loft(
        "hip",
        "haunch",
        [
            (0, 1.11, -1.043, 0.54, 0.49),
            (0, 1.08, -0.884, 0.92, 0.83),
            (0, 1.075, -0.66, 1.03, 0.917),
            (0, 1.086, -0.414, 0.932, 0.809),
            (0, 1.066, -0.084, 0.909, 0.71),
        ],
        cut=0.36,
    )
    s.loft(
        "neck",
        "nape",
        [
            (0, 1.32, 0.40, 0.64, 0.54),
            (0, 1.25, 0.75, 1.02, 0.92),
            (0, 1.25, 1.016, 1.105, 1.014),
            (0, 1.297, 1.195, 0.982, 0.951),
            (0, 1.301, 1.343, 0.777, 0.729),
            (0, 1.227, 1.46, 0.491, 0.387),
            (0, 1.15, 1.501, 0.292, 0.166),
        ],
        cut=0.37,
    )
    s.loft(
        "neck",
        "bib",
        [
            (0, 0.596, 0.984, 0.16, 0.19),
            (0, 0.842, 1.053, 0.584, 0.335),
            (0, 1.12, 1.21, 0.798, 0.462),
            (0, 1.419, 1.22, 0.791, 0.448),
        ],
        axis=1,
        cut=0.33,
    )
    _head(s)
    _horn(s)
    for sign, side in _SIDES:
        _leg(s, sign, side, True)
        _leg(s, sign, side, False)
    _tail(s)


def _head(s):
    s.loft(
        "head",
        "mask",
        [
            (0, 1.469, 1.065, 0.652, 0.627),
            (0, 1.495, 1.292, 1.019, 0.882),
            (0, 1.507, 1.562, 1.068, 0.87),
            (0, 1.529, 1.679, 0.944, 0.781),
            (0, 1.53, 1.789, 0.717, 0.643),
        ],
        cut=0.29,
    )
    s.loft(
        "head",
        "bridge",
        [
            (0, 1.539, 1.656, 0.367, 0.44),
            (0, 1.511, 1.828, 0.247, 0.3),
            (0, 1.443, 1.969, 0.31, 0.176),
        ],
        cut=0.34,
    )
    s.loft(
        "head",
        "nose",
        [
            (0, 1.434, 1.907, 0.298, 0.152),
            (0, 1.421, 2.002, 0.344, 0.134),
            (0, 1.407, 2.057, 0.241, 0.103),
        ],
        cut=0.31,
    )
    # 上唇与上犬齿固定在颅骨，下唇、舌面和虎颌随原张嘴动作运动。
    s.loft(
        "head",
        "lip",
        [
            (0, 1.30, 1.558, 0.696, 0.237),
            (0, 1.28, 1.802, 0.705, 0.142),
            (0, 1.241, 1.991, 0.474, 0.093),
        ],
        cut=0.28,
    )
    s.loft(
        "jaw",
        "chin",
        [
            (0, 1.222, 1.39, 0.549, 0.288),
            (0, 1.172, 1.655, 0.638, 0.296),
            (0, 1.13, 1.872, 0.526, 0.199),
            (0, 1.137, 1.961, 0.383, 0.132),
        ],
        cut=0.33,
    )
    s.loft(
        "jaw",
        "gums",
        [
            (0, 1.286, 1.535, 0.54, 0.101),
            (0, 1.243, 1.791, 0.598, 0.099),
            (0, 1.199, 1.973, 0.421, 0.058),
        ],
        cut=0.24,
    )
    s.loft(
        "jaw",
        "tongue",
        [
            (0, 1.315, 1.569, 0.307, 0.116),
            (0, 1.281, 1.777, 0.371, 0.076),
            (0, 1.24, 1.91, 0.267, 0.059),
        ],
        cut=0.29,
        fine=True,
    )

    for a, side in _SIDES:
        s.loft(
            "head",
            "ruff",
            [
                (a * 0.244, 1.404, 1.77, 0.289, 0.195),
                (a * 0.372, 1.376, 1.668, 0.412, 0.416),
                (a * 0.406, 1.391, 1.438, 0.468, 0.58),
                (a * 0.464, 1.356, 1.224, 0.39, 0.521),
                (a * 0.581, 1.221, 1.025, 0.123, 0.175),
            ],
            cut=0.34,
        )
        s.loft(
            "head",
            "cheek",
            [
                (a * 0.297, 1.351, 1.797, 0.188, 0.229),
                (a * 0.399, 1.287, 1.633, 0.321, 0.352),
                (a * 0.443, 1.212, 1.419, 0.306, 0.319),
                (a * 0.545, 1.017, 1.208, 0.091, 0.093),
            ],
            cut=0.30,
        )
        s.loft(
            "head",
            "muzzle",
            [
                (a * 0.142, 1.39, 1.671, 0.423, 0.326),
                (a * 0.176, 1.378, 1.825, 0.397, 0.264),
                (a * 0.167, 1.353, 1.966, 0.35, 0.23),
                (a * 0.136, 1.326, 2.013, 0.254, 0.186),
            ],
            cut=0.35,
        )
        s.loft(
            "head",
            "fang",
            [
                (a * 0.262, 1.333, 1.909, 0.103, 0.129),
                (a * 0.271, 1.205, 1.944, 0.082, 0.084),
                (a * 0.249, 1.053, 1.919, 0.023, 0.032),
            ],
            axis=1,
            cut=0.23,
        )
        s.loft(
            "head",
            "nostril",
            [
                (a * 0.1, 1.421, 2.042, 0.058, 0.042),
                (a * 0.085, 1.413, 2.064, 0.054, 0.031),
            ],
            cut=0,
            fine=True,
        )
        _eyes(s, a)

        ear = "ear_" + side
        s.loft(
            ear,
            "ear",
            [
                (a * 0.385, 1.721, 1.383, 0.31, 0.253),
                (a * 0.437, 1.907, 1.363, 0.356, 0.222),
                (a * 0.481, 2.066, 1.347, 0.272, 0.177),
                (a * 0.482, 2.137, 1.317, 0.139, 0.129),
            ],
            axis=1,
            cut=0.35,
        )
        s.prism(
            ear,
            "ear_in",
            [
                (a * 0.321, 1.866, 1.524),
                (a * 0.567, 1.904, 1.508),
                (a * 0.549, 2.033, 1.476),
                (a * 0.394, 2.039, 1.48),
            ],
            (0, 0, -0.077),
        )


def _eyes(s, a):
    # 眼尾沿颅面折角回收。瞳孔与高光独立，远处仍可读出视线。
    def patch(mat, cols, offset, lit=False):
        edges = []
        for x, bottom, top in cols:
            z = 1.799 - max(0, x - 0.349) * 0.94 + offset
            edges.append(((a * x, bottom, z), (a * x, top, z)))
        for (p, q), (r, t) in itertools.pairwise(edges):
            s.panel("head", mat, [p, r, t, q], (a * 0.5, 0, 1), light=lit)

    patch(
        "socket", [(0.11, 1.506, 1.591), (0.208, 1.442, 1.628), (0.349, 1.503, 1.678), (0.458, 1.622, 1.701)], 0.001
    )
    patch(
        "eyes",
        [
            (0.139, 1.529, 1.575),
            (0.215, 1.471, 1.606),
            (0.32, 1.524, 1.645),
            (0.349, 1.547, 1.65),
            (0.395, 1.618, 1.655),
        ],
        0.005,
        True,
    )
    patch("pupil", [(0.196, 1.511, 1.605), (0.243, 1.478, 1.621), (0.274, 1.527, 1.633)], 0.009)
    patch("spark", [(0.241, 1.564, 1.602), (0.281, 1.565, 1.604)], 0.013, True)
    s.prism(
        "head",
        "brow",
        [
            (a * 0.071, 1.587, 1.865),
            (a * 0.342, 1.652, 1.838),
            (a * 0.467, 1.765, 1.695),
            (a * 0.118, 1.741, 1.812),
        ],
        (0, 0, -0.148),
    )


def _horn(s):
    # 锥身和角根分别封口。裂口留在角根上，角尖隐藏时不会露出空腔。
    stump = [
        (0, 1.798, 1.621, 0.352, 0.384),
        (0, 1.943, 1.659, 0.312, 0.327),
        (0, 2.068, 1.701, 0.232, 0.245),
    ]
    tip = [
        (0, 2.034, 1.692, 0.221, 0.226),
        (0, 2.294, 1.785, 0.181, 0.176),
        (0, 2.544, 1.891, 0.107, 0.118),
        (0, 2.783, 1.931, 0.021, 0.027),
    ]
    for bone, rows in (("horn_base", stump), ("horn_tip", tip)):
        s.loft(bone, "horn", rows, axis=1, cut=0.34)
        # 细窄的斜纹贴合角的正面，避开断角的切面。
        for lower, upper in itertools.pairwise(rows):

            def on_horn(u, t, lower=lower, upper=upper):
                _, y, z, w, d = np.array(lower) * (1 - t) + np.array(upper) * t
                return (u * w * 0.32, y, z + d * 0.5 + 0.002)

            if lower[1] > 2.5:
                continue
            for k in (-1, 1):
                s.panel(
                    bone,
                    "vein",
                    [
                        on_horn(k, 0.61),
                        on_horn(0, 0.28),
                        on_horn(0, 0.43),
                        on_horn(k, 0.76),
                    ],
                    (0, 0, 1),
                    light=True,
                )


def _leg(s, a, side, front):
    leg = ("front_" if front else "hind_") + side
    upper, lower, paw = (leg + suffix for suffix in ("_upper", "_lower", "_paw"))
    _, knee_y, knee_z = s.rig.bones[lower]["origin"]
    x, ankle_y, ankle_z = s.rig.bones[paw]["origin"]

    if front:
        rows = [
            (a * 0.398, 1.581, 0.569, 0.279, 0.42),
            (a * 0.475, 1.418, 0.628, 0.535, 0.697),
            (a * 0.518, 1.184, 0.663, 0.593, 0.784),
            (a * 0.521, 0.959, 0.621, 0.521, 0.649),
            (x, knee_y + 0.025, knee_z, 0.426, 0.496),
            (x, knee_y - 0.101, knee_z - 0.016, 0.351, 0.351),
        ]
        _shoulder_flash(s, upper, rows, a)
        shin = [
            (x, knee_y + 0.12, knee_z, 0.364, 0.413),
            (x, knee_y - 0.019, knee_z + 0.024, 0.423, 0.452),
            (x, 0.47, 0.69, 0.371, 0.404),
            (x, ankle_y - 0.035, ankle_z, 0.326, 0.342),
        ]
    else:
        rows = [
            (a * 0.353, 1.501, -0.723, 0.349, 0.447),
            (a * 0.478, 1.314, -0.667, 0.492, 0.729),
            (a * 0.499, 1.067, -0.58, 0.544, 0.765),
            (a * 0.494, 0.844, -0.479, 0.487, 0.625),
            (x, knee_y - 0.091, knee_z + 0.03, 0.336, 0.36),
        ]
        shin = [
            (x, knee_y + 0.136, knee_z - 0.011, 0.41, 0.47),
            (x, knee_y - 0.034, knee_z - 0.045, 0.387, 0.428),
            (x, 0.436, -0.755, 0.323, 0.342),
            (x, ankle_y - 0.049, ankle_z, 0.273, 0.296),
        ]
    s.loft(upper, "shoulder" if front else "thigh", rows, axis=1, cut=0.34)
    s.loft(lower, "shin", shin, axis=1, cut=0.29)

    size = 1 if front else 0.91
    z = ankle_z
    s.loft(
        paw,
        "paw",
        [
            (x, 0.004, z + 0.032, 0.438 * size, 0.491 * size),
            (x, 0.087, z + 0.057, 0.521 * size, 0.487 * size),
            (x, 0.19, z + 0.016, 0.446 * size, 0.442 * size),
            (x, ankle_y, z - 0.022, 0.356 * size, 0.371 * size),
            (x, ankle_y + 0.106, z - 0.032, 0.322 * size, 0.336 * size),
        ],
        axis=1,
        cut=0.31,
    )
    # 两枚中趾略向前，全掌着地；爪尖弯向脚底。
    for digit in (-1.5, -0.5, 0.5, 1.5):
        tx = x + digit * 0.129 * size
        tz = z + (0.377 - 0.043 * abs(digit)) * size
        s.loft(
            paw,
            "toe",
            [
                (tx, 0.116, tz - 0.2, 0.149 * size, 0.215),
                (tx, 0.095, tz - 0.049, 0.132 * size, 0.182),
                (tx, 0.065, tz, 0.104 * size, 0.113),
            ],
            cut=0.285,
            fine=True,
        )
        s.loft(
            paw,
            "claw",
            [
                (tx, 0.098, tz - 0.012, 0.076, 0.066),
                (tx, 0.065, tz + 0.037, 0.058, 0.052),
                (tx, 0.026, tz + 0.065, 0.026, 0.026),
            ],
            cut=0,
            fine=True,
            cap=(False, True),
        )


def _shoulder_flash(s, bone, rows, a):
    # 斜穿肩胛中央的折线，按相邻截面取外侧位置，随抬爪动作移动。
    for row, segments in (
        (1, ((0.12, 0.121, 0.91, -0.093), (0.91, -0.093, 0.74, 0.088), (0.74, 0.088, 1, 0.031))),
        (2, ((0, 0.031, 0.81, -0.147),)),
    ):

        def point(t, dz, row=row):
            x, y, z, w, _ = np.array(rows[row]) * (1 - t) + np.array(rows[row + 1]) * t
            return (x + a * (w / 2 + 0.003), y, z + dz)

        for t0, dz0, t1, dz1 in segments:
            s.panel(
                bone,
                "vein",
                [
                    point(t0, dz0 - 0.018),
                    point(t1, dz1 - 0.018),
                    point(t1, dz1 + 0.018),
                    point(t0, dz0 + 0.018),
                ],
                (a, 0, 0),
                light=True,
            )


def _tail(s):
    s.loft(
        "tail_0",
        "tail",
        [
            (0, 1.217, -0.81, 0.328, 0.356),
            (0.012, 1.232, -1.076, 0.255, 0.268),
            (0, 1.131, -1.502, 0.206, 0.219),
        ],
        cut=0.34,
    )
    s.loft(
        "tail_1",
        "tail",
        [
            (0, 1.178, -1.34, 0.207, 0.208),
            (-0.016, 1.095, -1.58, 0.194, 0.212),
            (0, 0.912, -1.949, 0.184, 0.225),
        ],
        cut=0.34,
    )
    s.loft(
        "tail_2",
        "tail",
        [
            (0, 0.994, -1.79, 0.183, 0.215),
            (0.016, 0.856, -2.003, 0.179, 0.226),
            (0, 0.582, -2.247, 0.178, 0.266),
        ],
        cut=0.34,
    )
    s.loft(
        "tail_3",
        "tail",
        [
            (0, 0.712, -2.135, 0.173, 0.236),
            (0, 0.503, -2.298, 0.19, 0.234),
            (-0.058, 0.324, -2.436, 0.212, 0.257),
            (-0.096, 0.243, -2.51, 0.151, 0.191),
        ],
        axis=1,
        cut=0.34,
    )


def _palette(*codes):
    return np.array([list(bytes.fromhex(c)) for c in codes], dtype=float)


_FUR = _palette("728392", "8799a8", "a3b2c0", "b9c6ce", "cdd7dc", "dfe5e7", "eef1ee", "fffdf4")
_INK = _palette("0c121d", "151f2c", "202d3c", "314354", "465b70")
_HORN = _palette("203445", "38566a", "547385", "7093a5", "90b1bb", "b8d5dc", "e4f3ee")


def _sample(ramp, values):
    return ramp[np.clip(np.floor(values).astype(int), 0, len(ramp) - 1)]


def _grain(u, v):
    # 沿着肌群的走向形成长短不一的像素簇。
    i, j = np.floor(u).astype(np.int64), np.floor(v).astype(np.int64)
    h = i * 374761393 + j * 668265263
    h = (h ^ (h >> 13)) * 1274126177
    return ((h ^ (h >> 16)) & 255) / 255.0 - 0.5


def _back_stripes(x, y, z):
    # 把背脊到体侧展开成一条连续坐标。每条斑纹在背上最宽，
    # 经过肋弓后向腰腹收尖，其中两条在肩后分岔。
    d = x * 0.60 + (1.54 - y)
    bands = np.zeros_like(d, dtype=bool)
    for root, bend, width, end in (
        (-0.99, 0.16, 0.074, 0.91),
        (-0.715, 0.12, 0.083, 0.82),
        (-0.41, -0.096, 0.094, 1.01),
        (-0.128, -0.146, 0.097, 1.154),
        (0.127, -0.114, 0.083, 0.901),
        (0.36, -0.144, 0.109, 1.20),
        (0.706, -0.181, 0.114, 0.91),
        (0.991, -0.223, 0.089, 0.778),
        (1.206, -0.156, 0.082, 0.672),
    ):
        t = np.clip(d / end, 0, 1)
        center = root + bend * t + 0.038 * np.sin(5 * t + root * 4)
        span = width * (1.02 - 0.77 * t * t)
        bands |= (np.abs(z - center) < span) & (d < end)
    fork = np.abs(z - (0.148 - 0.46 * (d - 0.45))) < 0.033
    bands |= fork & (d > 0.48) & (d < 0.90)
    return bands


def _leg_stripes(mat, y, z):
    # 前腿的斑纹从肘后包向内侧，后腿沿股肌向膝盖收拢。
    if mat == "shoulder":
        along = z - 0.62
        h = y + 0.35 * along - 0.56 * along**2
        return (
            (np.abs(h - 1.352) < 0.084 - 0.14 * along) & (along < 0.204)
            | (np.abs(h - 1.139) < 0.058 - 0.089 * along) & (along < 0.29)
            | (np.abs(h - 0.927) < 0.054 + 0.05 * along) & (along > -0.192)
            | (np.abs(h - 0.815) < 0.039) & (along > 0.063)
        )
    if mat == "thigh":
        along = z + 0.636
        h = y - 0.36 * along + 0.52 * along**2
        return (
            (np.abs(h - 1.332) < 0.087 - 0.072 * along) & (along < 0.286)
            | (np.abs(h - 1.119) < 0.055 - 0.044 * along) & (along < 0.365)
            | (np.abs(h - 0.925) < 0.064 - 0.066 * along) & (along < 0.206)
            | (np.abs(h - 0.776) < 0.051 - 0.059 * along) & (along < 0.325)
        )
    h = y + 0.3 * (np.abs(z) - 0.67)
    return ((np.abs(h - 0.659) < 0.056) | (np.abs(h - 0.485) < 0.041)) & (np.abs(z) < 0.842)


def paint(mat, points, normals):
    x, y, z = points.T
    x = np.abs(x)
    nx, ny, nz = normals.T
    vertical = mat in ("shoulder", "thigh", "shin", "paw", "bib", "horn")
    if vertical:
        u, v = y - 0.37 * z, z + 0.24 * y + 0.73 * x
    else:
        u, v = z + 0.21 * x, y + 0.56 * x - 0.27 * z
    broad = _grain(u * 7, v * 12)
    strand = _grain(u * 13 + broad, v * 24)
    dust = _grain(u * 25, v * 32)
    layer = 0.83 * broad + 0.59 * strand + 0.28 * dust
    fray = 0.028 * layer
    shade = 0.53 * ny + 0.22 * nz + layer
    ink = _sample(_INK, 1.59 + shade + 0.5 * broad)
    color = _sample(_FUR, 4.2 + shade)

    def fill(hex_code, where=slice(None)):
        color[where] = list(bytes.fromhex(hex_code))

    def fur(value, where=slice(None)):
        color[where] = _sample(_FUR, value + shade)[where]

    if mat in ("barrel", "haunch", "nape"):
        height = y - 0.31 * abs(z) + fray
        fur(3.18 + 0.97 * (y - 1.12))
        fur(4.36, height < 0.99)
        fur(5.67, height < 0.78)
        fur(6.44, height < 0.623)
        fur(2.69, (x < 0.203 + fray) & (ny > 0.4))
        stripes = _back_stripes(x, y, z + fray)
        if mat == "nape":
            # 露角动作把颅骨降到颈下，收束的颈毛也会从正面露出。
            stripe_y = y - 0.53 * x + fray
            stripes |= (z > 1.246) & (np.abs(stripe_y - 1.297) < 0.052)
        color[stripes] = ink[stripes]
    elif mat == "bib":
        fur(5.42)
        fur(6.66, y < 1.213 - 0.87 * x + fray)
        fur(4.22, y < 0.792 + 0.46 * x + fray)
        fur(3.37, y < 0.709 + 0.37 * x + fray)
    elif mat in ("shoulder", "thigh", "shin"):
        fur(3.65 + 1.1 * (1.18 - y))
        fur(5.58, (x < 0.371 + fray) | (np.abs(z) > 0.931 + fray))
        fur(6.49, y < 0.427 + fray)
        fur(2.46, (y < 0.74) & (np.abs(z) < 0.567 + fray))
        stripes = _leg_stripes(mat, y + fray, z)
        color[stripes] = ink[stripes]
    elif mat == "paw":
        fur(5.71)
        fur(4.18, y > 0.29 + fray - 0.4 * np.abs(x - 0.5))
        fur(2.81, y < 0.087 + fray)
        sole = ny < -0.75
        color[y < 0.045] = ink[y < 0.045]
        heel = z - np.where(z > 0, 0.721, -0.736)
        pad = (x - 0.5) ** 2 + (heel + 0.057) ** 2 < 0.021
        pads = (np.abs(x - 0.5) - 0.064) ** 2 + (heel - 0.154) ** 2 < 0.0039
        pads |= (np.abs(x - 0.5) - 0.166) ** 2 + (heel - 0.091) ** 2 < 0.0032
        fill("675564", sole & (pad | pads))
    elif mat == "toe":
        fur(6.48)
        fur(3.21, (np.abs(nx) > 0.68) | (y < 0.055))
    elif mat == "claw":
        color = _sample(_INK, 2.68 + shade)
        fill("9caebb", (ny > 0.64) & (y < 0.095))
    elif mat == "tail":
        # 用尾轴上的累计投影跨过四个骨节，越往尾梢环带越密。
        distance = (-z - 0.94) * 0.88 + (1.25 - y) * 0.6 + fray * 0.45
        fur(4.81)
        fur(5.88, ny < -0.32)
        bands = (np.cos(18 * distance + 1.6 * distance**2) > 0.14) | (distance > 1.802)
        color[bands] = ink[bands]
    elif mat == "mask":
        fur(3.77)
        fur(5.51, x < 0.14 + fray)
        fur(6.44, y < 1.57 + fray)
        # 额心纵纹连着三道折纹，太阳穴处延伸至耳后。
        h = y - 0.27 * x + 0.23 * np.maximum(1.77 - z, 0) + fray
        bands = (
            (x < 0.041 + fray) & (y > 1.639)
            | (np.abs(h - 1.66) < 0.03) & (x < 0.31)
            | (np.abs(h - 1.771) < 0.032) & (x < 0.414)
            | (np.abs(h - 1.864) < 0.044)
            | (z < 1.68) & (np.cos(26 * (z - 0.53 * y + fray)) > 0.3)
        )
        color[bands] = ink[bands]
    elif mat in ("ruff", "cheek"):
        line = y - 0.405 * (z - 1.42) + fray
        fur(4.41)
        fur(5.89, line < 1.502)
        fur(6.68, line < 1.341)
        fur(4.93, line < 1.139)
        bands = (
            (np.abs(line - 1.508) < 0.048) & (z < 1.698)
            | (np.abs(line - 1.308) < 0.05 - 0.109 * (z - 1.414)) & (z < 1.751)
            | (np.abs(line - 1.193) < 0.039) & (z < 1.496)
        )
        color[bands] = ink[bands]
    elif mat == "bridge":
        fur(4.18)
        fur(5.47, x < 0.094 + fray)
        fur(6.71, (x < 0.036 + fray) & (z > 1.804))
        fill("324054", (x < 0.035) & (y > 1.634))
    elif mat == "brow":
        fur(6.39)
        fur(4.33, x > 0.313 + fray)
        fur(3.27, y > 1.704 + x * 0.08 + fray)
        fill("142030", ny < -0.31)
    elif mat == "ear":
        color = _sample(_INK, 1.84 + shade)
        spot = (np.abs(x - 0.451) ** 2 + (y - 1.959) ** 2 < 0.0089) & (nz < -0.45)
        fur(6.41, spot)
        fur(4.56, (y < 1.863 + fray) & (nz > 0.26))
    elif mat == "ear_in":
        fill("574c5d")
        fill("997d84", y < 1.998 + fray)
        fur(5.32, y < 1.915 + fray)
    elif mat == "muzzle":
        fur(6.78)
        fur(5.61, y > 1.43 + fray)
        fill("202934", (x < 0.028) & (z > 1.991))
        pores = (np.abs(y - 1.342 - 0.192 * (x - 0.153)) < 0.019) & (np.abs(np.abs(x - 0.16) - 0.067) < 0.021)
        fill("525e68", pores & (z > 1.945) & (x < 0.286))
        fill("646f7c", (np.abs(y - 1.294) < 0.015) & (np.abs(x - 0.161) < 0.021) & (z > 1.971))
    elif mat == "chin":
        fur(6.72)
        fur(4.5, (z < 1.694 + fray) | (ny < -0.54))
    elif mat == "nose":
        color = _sample(_INK, 1.5 + shade * 0.7)
        fill("425062", ny > 0.57)
        fill("647380", (ny > 0.61) & (x < 0.09) & (z > 1.98))
    elif mat == "horn":
        front = (np.abs(nx) < 0.31) & (nz > 0.2)
        facet = np.where(front, 0.71, -0.33)
        color = _sample(_HORN, 1.87 + (y - 1.82) * 4.87 + facet + shade * 0.58)
        fill("d1ebec", (ny > 0.83) & (y < 2.1))
        fill("7bc5d7", (np.abs(y - 2.122 - 1.14 * x) < 0.038) & (nz < 0.6))
        fill("b9ecf0", (np.abs(y - 2.354 - 1.43 * x) < 0.034) & (nz < 0.6))
        fill("e6fcf8", y > 2.715)
    elif mat == "vein":
        fill("62d7eb")
        fill("b9fcff", layer > 0.12)
    elif mat == "eyes":
        fill("35adcf")
        fill("76e7f4", y < 1.53 + 0.204 * x)
        fill("c2fbff", y < 1.502 + 0.15 * x)
    elif mat == "spark":
        fill("f6ffff")
    elif mat in ("pupil", "socket", "nostril", "lip"):
        fill("080f19")
        if mat == "lip":
            fill("392532", ny < -0.56)
    elif mat == "gums":
        fill("201726")
        fill("503245", ny > 0.64)
    elif mat == "tongue":
        fill("86596b")
        fill("775267", (x < 0.029) | (z < 1.721))
    elif mat == "fang":
        fur(7.24)
        fur(4.81, y > 1.247)
    else:
        raise ValueError(mat)
    return np.clip(color + (layer * 9)[:, None], 0, 255).astype(np.uint8)


def phase2(mat, points, normals):
    """二阶段加亮的雷裂只落在肋弓与臀侧，头、角和肢体不参与。"""
    result = np.zeros((len(points), 4), dtype=np.uint8)
    if mat not in ("barrel", "haunch"):
        return result
    _, y, z = points.T
    side = np.abs(normals[:, 0]) > 0.58
    line = np.interp(
        z,
        [-0.96, -0.68, -0.556, -0.36, -0.217, 0.049, 0.184, 0.382],
        [1.271, 1.104, 1.17, 0.959, 1.111, 0.908, 1.054, 0.826],
    )
    arc = (np.abs(y - line) < 0.026) & (z > -0.968) & (z < 0.387)
    fork = (np.abs(y - (1.09 + 1.32 * (z + 0.217))) < 0.018) & (z > -0.218) & (z < -0.034)
    result[side & (arc | fork)] = (72, 149, 179, 255)
    return result
