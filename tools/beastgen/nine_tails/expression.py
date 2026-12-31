"""弯曲眼眶上直接绘制虹膜、眼睑、眼线；上睑和瞳孔沿不同轨迹运动。"""

from math import pi, sin, sqrt

import numpy as np

from .crown import flank, lip, lip_width
from .geometry import LIGHT, SOLID, fade, lerp, tint, vec

LEVEL = 0.027
SLOPE = -0.263


def eyelids(m, s, key):
    lid = "lid_" + key
    gaze = "iris_" + key

    def pt(z, h, d=0.0):
        # 每个色层沿同一眼眶的切面过渡，鼻侧与眉尾的眼球厚度都收拢。
        w, _top, _mid, _base = flank(z)
        line = LEVEL + z * SLOPE
        x = w + 0.003 + (0.006 * max(0, 1 - ((z - 0.178) / 0.155) ** 2)) - 0.005 * abs(h) / 0.055
        return vec([s * (x + d), line + h, z])

    def mesh_rect(cols, color, points, joint, mat):
        previous = None
        for j, t in enumerate(cols):
            column = []
            for i, v in enumerate(points(t)):
                column.append(m.vertex(v, joint, color(t, i), t, 0.5))
            if previous:
                for a in range(len(column) - 1):
                    m.quad(previous[a], previous[a + 1], column[a + 1], column[a], mat)
            previous = column

    def liner(rows, col, offset=0, joint="head", mode=SOLID):
        pairs = [(pt(z, lo, offset), pt(z, hi, offset)) for z, lo, hi in rows]
        m.ribbon(pairs, joint, col, mode)

    # 眼窝的粉褐底色从内眼角顺着眉尾渗进白毛。
    liner(
        [
            (0.354, -0.013, 0.004),
            (0.286, -0.026, 0.042),
            (0.241, -0.024, 0.065),
            (0.18, -0.024, 0.069),
            (0.114, -0.005, 0.063),
            (0.053, 0.023, 0.068),
            (0.024, 0.04, 0.061),
        ],
        lambda f: tint("cd9387", "d08e84", f),
        -0.0045,
        "brow_" + key,
    )

    def shape(t):
        # 下眼睑是一段浅弧，上睑在眼尾微微抬起。
        z = 0.352 - 0.337 * t
        arc = max(0.0, sin(pi * t))
        h = -0.011 + 0.045 * t * t * t
        lower = h - 0.026 * arc**0.91
        upper = h + 0.052 * arc * (1.07 - 0.40 * t)
        return z, lower, upper

    def surface(t):
        z, b, h = shape(t)
        return [
            pt(z, b - 0.009, 0.0048),
            pt(z, b, 0.008),
            pt(z, lerp(b, h, 0.214), 0.01),
            pt(z, lerp(b, h, 0.535), 0.011),
            pt(z, lerp(b, h, 0.79), 0.01),
            pt(z, h, 0.008),
            pt(z, h + 0.006, 0.005),
        ]

    colors = ["611a2e", "a84f28", "ffd259", "eca539", "8d351c", "5a1c20", "501726"]

    def iris(t, i):
        shade = 0.14 + 0.86 * fade(t, 0.015, 0.272) * (1 - fade(t, 0.635, 0.992))
        return tint("511829", colors[i], shade)

    mesh_rect(np.linspace(0.002, 0.998, 27), iris, surface, lid, LIGHT)

    # 半透明感来自内圈的明暗层级。黑色竖瞳从上睑下方收成一点。
    def almond(mid, width, height, offset, d, color, mat=LIGHT, joint=gaze):
        pairs = []
        for a in np.linspace(-0.998, 0.998, 13):
            semi = height * sqrt(max(0.0, 1 - a * a))
            z = mid + a * width
            pairs.append((pt(z, offset - semi, d), pt(z, offset + semi, d)))
        m.ribbon(pairs, joint, color, mat)

    almond(0.217, 0.044, 0.031, 0.001, 0.014, lambda t: tint("642b21", "97481c", t))
    almond(0.217, 0.038, 0.028, 0.001, 0.016, lambda t: tint("ed9522", "b54d11", t))
    almond(0.217, 0.031, 0.023, -0.001, 0.017, lambda t: tint("ffbc39", "ed8627", t))
    # 瞳仁底部收尖，暗色瞳缘比高光的面积稍大。
    rows = []
    for y, w in (
        (-0.028, 0.0005),
        (-0.014, 0.01),
        (0.003, 0.0155),
        (0.021, 0.0145),
        (0.031, 0.009),
        (0.035, 0.001),
    ):
        rows.append((pt(0.217 - w, y, 0.023), pt(0.217 + w, y, 0.023)))
    m.ribbon(rows, gaze, lambda t: tint("3e1821", "190e21", t), LIGHT)
    almond(0.217 + 0.009 * s, 0.0076, 0.0079, 0.014, 0.025, "fff6d4")
    almond(0.217 - 0.012 * s, 0.004, 0.0038, -0.011, 0.026, "ffce56")
    liner(
        [
            (0.254, -0.017, -0.016),
            (0.239, -0.023, -0.019),
            (0.221, -0.026, -0.022),
            (0.184, -0.026, -0.023),
            (0.152, -0.021, -0.02),
            (0.133, -0.017, -0.016),
        ],
        lambda t: tint("e79d35", "ffd876", t),
        0.018,
        lid,
        LIGHT,
    )
    # 上眼线从睫根连续收尖；最外一小段连着眉尾，闭眼仍有厚度。
    lash, paint, under = [], [], []
    brow = "brow_" + key
    for t in np.linspace(0.0, 1.0, 23):
        z, b, h = shape(t)
        width = 0.0035 + 0.014 * sin(pi * t * 0.98) + 0.02 * t
        lash.append((pt(z, h - 0.004, 0.023), pt(z, h + width, 0.021)))
        paint.append((pt(z, h + width - 0.001, 0.019), pt(z, h + width + 0.016 * sin(pi * t * 0.832), 0.014)))
        under.append((pt(z, b - 0.01, 0.014), pt(z, b - 0.005, 0.016)))
    for x, y, z, w in (
        (0.383, 0.069, -0.014, 0.019),
        (0.412, 0.094, -0.042, 0.012),
        (0.444, 0.124, -0.074, 0.006),
        (0.465, 0.162, -0.113, 0.0005),
    ):
        lash.append(((s * x, y, z), (s * (x - 0.004), y + w, z)))
        paint.append(((s * (x - 0.005), y + w * 0.91, z), (s * (x - 0.007), y + w * 1.63, z)))
    m.ribbon(lash, brow, lambda t: tint("371020", "62142a", t))
    m.ribbon(paint, brow, lambda t: tint("922a3e", "d83647", t))
    m.ribbon(under, lid, lambda t: tint("852a40", "4a1629", t))
    # 下睑的朱色略晚于外眼角挑起，内侧的胭脂顺着鼻梁收笔。
    liner(
        [
            (0.384, -0.042, -0.041),
            (0.351, -0.022, -0.008),
            (0.307, -0.03, -0.023),
            (0.253, -0.042, -0.036),
            (0.199, -0.046, -0.044),
        ],
        lambda t: tint("af3442", "d78175", t),
        0.011,
        lid,
    )
    m.ribbon(
        [
            (pt(0.149, -0.035, 0.005), pt(0.149, -0.029, 0.008)),
            (pt(0.105, -0.025, 0.011), pt(0.105, -0.012, 0.012)),
            (pt(0.053, -0.006, 0.016), pt(0.053, 0.007, 0.017)),
            ((s * 0.366, 0.036, 0.002), (s * 0.368, 0.041, 0.002)),
            ((s * 0.392, 0.068, -0.035), (s * 0.392, 0.069, -0.035)),
        ],
        lid,
        lambda t: tint("a02c38", "d03545", t),
    )
    m.lock(
        [
            (s * 0.118, 0.043, 0.314),
            (s * 0.184, 0.084, 0.253),
            (s * 0.245, 0.125, 0.187),
            (s * 0.319, 0.153, 0.064),
            (s * 0.372, 0.218, -0.049),
        ],
        0.045,
        0.022,
        (s * 0.85, 0.69, 0.81),
        "head",
        ["e2abad", "fff2df", "fff8eb", "fff9ed", "e5cad6"],
    )
    liner(
        [(0.235, 0.083, 0.084), (0.19, 0.105, 0.111), (0.152, 0.112, 0.118), (0.13, 0.118, 0.12)],
        "e9ba99",
        -0.0098,
    )


def muzzle(m):
    # 鼻镜由两侧鼻翼向下收成小尖。短的高光沿鼻梁转折，不穿过鼻孔。
    profile = [
        (0, 0.831),
        (0.36, 0.993),
        (0.8, 0.815),
        (1, 0.44),
        (0.94, 0.062),
        (0.71, -0.385),
        (0.423, -0.706),
        (0, -1),
        (-0.423, -0.706),
        (-0.71, -0.385),
        (-0.94, 0.062),
        (-1, 0.44),
        (-0.8, 0.815),
        (-0.36, 0.993),
    ]
    rings = [
        (0.661, -0.146, 0.046, 0.035),
        (0.701, -0.147, 0.069, 0.046),
        (0.73, -0.151, 0.065, 0.044),
        (0.75, -0.152, 0.051, 0.035),
        (0.76, -0.148, 0.028, 0.022),
        (0.763, -0.146, 0.012, 0.011),
    ]
    m.rings(
        [[(w * x, mid + h * y, z) for x, y in profile] for z, mid, w, h in rings],
        ["head"] * len(rings),
        ["543040", "472f44", "3c2435", "352034", "2f1b31", "281729"],
        SOLID,
        value=lambda c, i, k, u, v: c * (1.2 if k in (13, 0, 1) else 0.86 if 4 < k < 10 else 1),
    )
    m.ribbon(
        [
            ((-0.039, -0.119, 0.733), (-0.031, -0.113, 0.732)),
            ((-0.013, -0.115, 0.744), (-0.004, -0.111, 0.738)),
            ((0.023, -0.122, 0.749), (0.019, -0.119, 0.745)),
        ],
        "head",
        lambda t: tint("684559", "c39a9f", 1 - abs(2 * t - 1)),
    )
    for s in (-1, 1):
        m.ribbon(
            [
                ((s * x, b, z), (s * x, u, z + 0.0002))
                for x, b, u, z in [
                    (0.022, -0.152, -0.151, 0.763),
                    (0.028, -0.161, -0.143, 0.76),
                    (0.042, -0.164, -0.138, 0.756),
                    (0.055, -0.151, -0.135, 0.745),
                    (0.064, -0.144, -0.134, 0.732),
                    (0.068, -0.127, -0.126, 0.713),
                ]
            ],
            "head",
            "170f1e",
        )
        m.ribbon(
            [
                ((s * x, b, z), (s * x, u, z))
                for x, b, u, z in [
                    (0.021, -0.151, -0.15, 0.762),
                    (0.028, -0.144, -0.141, 0.76),
                    (0.041, -0.139, -0.134, 0.756),
                    (0.057, -0.137, -0.134, 0.745),
                    (0.065, -0.132, -0.131, 0.73),
                ]
            ],
            "head",
            lambda t: tint("523248", "9f7581", t),
        )
        # 人中和两边唇线共用一条曲线。越靠近嘴角，唇线越细，略微上翘。
        path = [
            ((0, -0.182, 0.742), (s * 0.003, -0.182, 0.742)),
            ((0, -0.209, 0.731), (s * 0.0035, -0.209, 0.732)),
            ((0, -0.222, 0.731), (s * 0.003, -0.215, 0.731)),
            ((s * 0.016, -0.23, 0.731), (s * 0.016, -0.223, 0.732)),
            ((s * 0.028, -0.235, 0.73), (s * 0.028, -0.227, 0.731)),
            ((s * 0.038, -0.236, 0.726), (s * 0.039, -0.228, 0.727)),
        ]
        for z in [0.719, 0.701, 0.638, 0.536, 0.443, 0.396, 0.375, 0.35, 0.32, 0.285, 0.254]:
            h = lip(z)
            half = np.interp(z, [0.254, 0.32, 0.441, 0.638, 0.719], [0.0007, 0.0029, 0.0042, 0.0052, 0.0045])

            def at(y, s=s, z=z):
                x = lip_width(z, y)
                return (s * (x + 0.003), y, z)

            path.append((at(h - half), at(h + half)))
        m.ribbon(path, "head", lambda t: tint("3b1c2d", "7c4148", t * t))
        # 胡须根与毛孔，沿弧面定位。
        for zz, drop, size in (
            (0.488, 0.041, 0.0041),
            (0.526, 0.031, 0.0047),
            (0.561, 0.016, 0.0038),
            (0.498, 0.014, 0.0038),
        ):
            width, _top, height, bottom = flank(zz)
            y = height - drop
            x = width * (1 - 0.103 * drop / (height - bottom)) + 0.002
            m.patch(
                [
                    (s * x, y + size, zz),
                    (s * (x + 0.004), y, zz - size),
                    (s * x, y - size, zz),
                    (s * (x - 0.0008), y, zz + size),
                ],
                "head",
                "ac7a76",
            )
        # 浅色胡须，沿脸侧向后挑起，末端收至一个像素。
        for y, z, dy, length in ((-0.164, 0.452, 0.018, 0.231), (-0.194, 0.438, -0.032, 0.191)):
            m.ribbon(
                [
                    ((s * 0.099, y, z), (s * 0.099, y + 0.0027, z)),
                    ((s * 0.173, y + 0.002, z - 0.044), (s * 0.173, y + 0.005, z - 0.045)),
                    ((s * 0.233, y + dy * 0.27, z - 0.111), (s * 0.233, y + dy * 0.27 + 0.0034, z - 0.111)),
                    ((s * 0.301, y + dy, z - length), (s * 0.301, y + dy + 0.0008, z - length)),
                ],
                "head",
                "fff0d9",
            )
