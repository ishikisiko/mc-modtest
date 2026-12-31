import itertools

import numpy as np

from tools.beastgen.field_rig import SIDES
from tools.beastgen.field_wildlife import leg_id


def face(s, fox):
    # Face coordinates refer to the wolf. The fox has a shorter snout, taller ears and broader cheeks.
    def pos(x, y, z):
        if not fox:
            return (x, y, z)
        width = 0.901 if z < 1.175 else 0.901 - 0.29 * min(1, (z - 1.175) / 0.382)
        return (x * width, 0.991 + (y - 1.313) * 0.87, 0.803 + (z - 1.021) * 0.712 - 0.21 * max(z - 1.205, 0))

    def shape(bone, mat, rows, axis=2, cut=0.22, **kw):
        factors = [v for i, v in enumerate((0.868, 0.814, 0.681)) if i != axis] if fox else [1, 1]
        s.loft(
            bone,
            mat,
            [(*pos(*row[:3]), row[3] * factors[0], row[4] * factors[1], *row[5:]) for row in rows],
            axis,
            cut,
            **kw,
        )

    shape(
        "head",
        "skull",
        [
            (0, 1.359, 0.583, 0.385, 0.408),
            (0, 1.347, 0.774, 0.654, 0.588),
            (0, 1.336, 0.958, 0.713, 0.591),
            (0, 1.346, 1.083, 0.653, 0.486),
            (0, 1.34, 1.184, 0.502, 0.405),
        ],
        cut=0.28,
    )
    shape(
        "head",
        "bridge",
        [
            (0, 1.33, 1.04, 0.346, 0.313),
            (0, 1.276, 1.207, 0.282 if not fox else 0.208, 0.261),
            (0, 1.215, 1.351, 0.305 if not fox else 0.203, 0.171),
        ],
        cut=0.3,
    )
    shape(
        "head",
        "muzzle",
        [
            (0, 1.214, 1.076, 0.482, 0.275),
            (0, 1.202, 1.272, 0.459 if not fox else 0.403, 0.217 if not fox else 0.187),
            (0, 1.172, 1.486, 0.336 if not fox else 0.274, 0.166 if not fox else 0.149),
            (0, 1.178, 1.553, 0.292 if not fox else 0.178, 0.144),
        ],
        cut=0.24,
    )
    shape(
        "head",
        "nose",
        [
            (0, 1.222, 1.451, 0.249 if not fox else 0.149, 0.142 if not fox else 0.084),
            (0, 1.218, 1.536, 0.283 if not fox else 0.194, 0.129 if not fox else 0.105),
            (0, 1.209, 1.597, 0.223 if not fox else 0.147, 0.096 if not fox else 0.077),
        ],
        cut=0.30,
    )
    jaw = "head" if fox else "jaw"
    shape(
        jaw,
        "mouth",
        [
            (0, 1.134, 1.044, 0.394, 0.144),
            (0, 1.102, 1.279, 0.422 if not fox else 0.359, 0.075 if not fox else 0.055),
            (0, 1.083, 1.504, 0.291 if not fox else 0.216, 0.047 if not fox else 0.034),
        ],
        cut=0.32,
    )
    shape(
        jaw,
        "chin",
        [
            (0, 1.071, 0.918, 0.37, 0.186),
            (0, 1.053 if not fox else 1.092, 1.208, 0.396 if not fox else 0.365, 0.163 if not fox else 0.129),
            (0, 1.048 if not fox else 1.066, 1.411, 0.331 if not fox else 0.277, 0.104 if not fox else 0.091),
            (0, 1.054 if not fox else 1.058, 1.503, 0.269 if not fox else 0.213, 0.051 if not fox else 0.066),
        ],
        cut=0.26,
    )
    for a, side in SIDES:
        if not fox:
            shape(
                "head",
                "fang",
                [
                    (a * 0.193, 1.139, 1.358, 0.055, 0.071),
                    (a * 0.19, 1.059, 1.372, 0.047, 0.054),
                    (a * 0.177, 0.999, 1.353, 0.016, 0.021),
                ],
                1,
                0,
                fine=True,
            )
        # Solid cheek wedge and a broad, outward sweep at the temples.
        shape(
            "head",
            "cheek",
            [
                (a * 0.157, 1.22, 1.198, 0.14, 0.128),
                (a * 0.257, 1.22, 1.048, 0.205, 0.273),
                (a * 0.336, 1.22, 0.86, 0.189, 0.309),
                (a * (0.567 if fox else 0.46), 1.25 if fox else 1.136, 0.687, 0.043, 0.061),
            ],
            cut=0.24,
        )
        shape(
            "head",
            "whisk",
            [
                (a * 0.182, 1.224, 1.145, 0.182, 0.151),
                (a * 0.255, 1.154, 1.014, 0.214, 0.204),
                (a * (0.457 if fox else 0.403), 1.053 if fox else 0.957, 0.788, 0.038, 0.051),
            ],
            cut=0.27,
        )
        shape(
            "head",
            "temple",
            [
                (a * 0.242, 1.396, 1.108, 0.121, 0.173),
                (a * 0.309, 1.431, 0.897, 0.131, 0.183),
                (a * (0.455 if fox else 0.418), 1.458, 0.713, 0.037, 0.045),
            ],
            cut=0.22,
        )
        ear = ("ear_" + side) if fox else ("ear_neg_1" if a < 0 else "ear1")
        top = 1.949 if fox else 1.897
        tip = 0.405 if fox else 0.339
        shape(
            ear,
            "ear",
            [
                (a * 0.214, 1.435, 0.816, 0.218, 0.197),
                (a * 0.229, 1.584, 0.84, 0.282, 0.203),
                (a * (0.29 if fox else 0.271), 1.717, 0.818, 0.213, 0.142),
                (a * tip, top, 0.784, 0.056, 0.062),
            ],
            axis=1,
            cut=0.19,
        )
        pts = [
            (0.143, 1.579, 0.952),
            (0.318, 1.593, 0.95),
            (tip - 0.002, top - 0.058, 0.853),
            (tip - 0.052, top - 0.104, 0.874),
        ]
        s.prism(ear, "ear_in", [pos(a * x, y, z) for x, y, z in pts], (0, 0, -0.071))

        # A single continuous eye set into each beveled side of the skull. The outer
        # corner turns onto the side plane; it does not introduce a second eye.
        def patch(mat, columns, offset=0, fine=False, lit=False, a=a):
            edges = []
            coords = [c[0] for c in columns]
            if coords[0] < 0.244 < coords[-1] and 0.244 not in coords:
                columns = sorted(
                    [*columns, (0.244, *[np.interp(0.244, coords, values) for values in list(zip(*columns))[1:]])]
                )
            for x, low, high in columns:
                z = 1.194 - 0.054 * (x - 0.244) if x < 0.244 else 1.194 - 1.235 * (x - 0.244)
                edges.append((pos(a * x, low, z + offset), pos(a * x, high, z + offset)))
            for (l0, h0), (l1, h1) in itertools.pairwise(edges):
                s.panel("head", mat, [l0, l1, h1, h0], (a * 0.55, 0, 1), fine=fine, light=lit)

        if fox:
            patch(
                "socket",
                [(0.096, 1.342, 1.409), (0.176, 1.315, 1.459), (0.245, 1.344, 1.463), (0.296, 1.434, 1.463)],
            )
            patch(
                "eyes",
                [(0.115, 1.355, 1.403), (0.181, 1.331, 1.435), (0.232, 1.355, 1.44), (0.256, 1.422, 1.442)],
                0.003,
                lit=True,
            )
            patch("pupil", [(0.144, 1.344, 1.427), (0.184, 1.322, 1.445), (0.202, 1.369, 1.441)], 0.006)
            patch("spark", [(0.166, 1.394, 1.426), (0.205, 1.395, 1.429)], 0.01, fine=True, lit=True)
            patch("eyemark", [(0.126, 1.485, 1.501), (0.166, 1.478, 1.523), (0.215, 1.501, 1.519)], -0.004)
        else:
            patch(
                "socket", [(0.085, 1.366, 1.418), (0.182, 1.335, 1.455), (0.26, 1.377, 1.47), (0.307, 1.455, 1.476)]
            )
            patch(
                "eyes",
                [(0.111, 1.379, 1.413), (0.181, 1.352, 1.432), (0.244, 1.383, 1.447), (0.269, 1.424, 1.459)],
                0.003,
                lit=True,
            )
            patch("pupil", [(0.157, 1.355, 1.426), (0.193, 1.348, 1.437), (0.197, 1.384, 1.432)], 0.006)
            patch("spark", [(0.173, 1.396, 1.419), (0.201, 1.4, 1.424)], 0.01, fine=True, lit=True)
            brow = [(0.068, 1.405, 1.242), (0.264, 1.464, 1.198), (0.311, 1.53, 1.087), (0.105, 1.52, 1.209)]
            s.prism("head", "brow", [pos(a * x, y, z) for x, y, z in brow], (0, 0, -0.108))
        shape(
            "head",
            "nostril",
            [
                (a * (0.078 if not fox else 0.055), 1.197, 1.582, 0.04, 0.033),
                (a * (0.078 if not fox else 0.055), 1.195, 1.603, 0.034, 0.024),
            ],
            cut=0,
            fine=True,
        )


def legs(s, fox):
    r = s.rig
    for a, _ in SIDES:
        for row in (0, 1):
            name = leg_id("foot" if fox else "paw", a, row)
            shin = "shin_" + name
            sole = "sole_" + name
            hip = np.array(r.bones[name]["origin"])
            knee = np.array(r.bones[shin]["origin"])
            ankle = np.array(r.bones[sole]["origin"])
            m = 0.743 if fox else 1

            def ring(v, x, y, z, w, d, a=a, m=m):
                return (*list(v + np.array([a * x, y, z]) * m), w * m, d * m)

            def lerp(p, q, f):
                return (1 - f) * p + f * q

            # Forelimbs carry the heavy chest. Hind limbs have a stronger thigh and small rear hock.
            if row == 0:
                upper = [
                    ring(hip, 0.024, 0.381, 0.012, 0.22, 0.268),
                    ring(hip, 0.05, 0.191, 0.022, 0.323, 0.431),
                    ring(hip, 0.051, -0.023, 0.012, 0.322, 0.365),
                    ring(lerp(hip, knee, 0.59), 0.018, 0, 0.039, 0.257, 0.305),
                    ring(knee, 0.001, -0.062, 0.054, 0.203, 0.221),
                ]
            else:
                upper = [
                    ring(hip, 0.017, 0.382, -0.059, 0.245, 0.312),
                    ring(hip, 0.047, 0.212, -0.036, 0.351, 0.483),
                    ring(hip, 0.057, -0.003, 0.047, 0.362, 0.481),
                    ring(lerp(hip, knee, 0.6), 0.021, 0, 0.033, 0.292, 0.345),
                    ring(knee, 0, -0.064, 0, 0.219, 0.219),
                ]
            s.loft(name, "thigh" if row else "shoulder", upper, axis=1, cut=0.32)
            bend = lerp(knee, ankle, 0.61)
            s.loft(
                shin,
                "shank",
                [
                    ring(knee, 0.002, 0.098, 0 if row else 0.047, 0.196, 0.223),
                    ring(knee, 0.008, -0.012, 0 if row else 0.054, 0.217, 0.237),
                    ring(bend, 0, 0.015, -0.075 if row else 0.042, 0.168, 0.18 if not row else 0.196),
                    ring(ankle, 0, -0.019, 0.007, 0.15, 0.177),
                ],
                axis=1,
                cut=0.26,
            )
            ankle[1]
            x, _y, z = ankle
            s.loft(
                sole,
                "foot",
                [
                    (x, 0.006, z + 0.063 * m, 0.232 * m, 0.31 * m),
                    (x, 0.068 * m, z + 0.057 * m, 0.259 * m, 0.323 * m),
                    (x, 0.139 * m, z + 0.035 * m, 0.211 * m, 0.248 * m),
                    (x, 0.182 * m, z, 0.167 * m, 0.165 * m),
                ],
                axis=1,
                cut=0.27,
            )
            for j in (-1, 0, 1):
                x1 = x + m * j * 0.074
                z1 = z + (0.24 - 0.021 * abs(j)) * m
                s.loft(
                    sole,
                    "toe",
                    [
                        (x1, 0.051 * m, z1 - 0.108 * m, 0.082 * m, 0.091 * m),
                        (x1, 0.045 * m, z1, 0.069 * m, 0.077 * m),
                        (x1, 0.033 * m, z1 + 0.026 * m, 0.054 * m, 0.045 * m),
                    ],
                    cut=0,
                    fine=True,
                )
                if not fox:
                    s.loft(
                        sole,
                        "claw",
                        [(x1, 0.049, z1 + 0.006, 0.04, 0.038), (x1, 0.022, z1 + 0.055, 0.024, 0.019)],
                        cut=0,
                        fine=True,
                    )
