"""九条实心长尾。每一束都有自己的路线、粗细、绒毛分叉和尾梢方向。"""

from dataclasses import dataclass
from math import cos, pi, sin

import numpy as np

from .geometry import (
    BRUSH,
    SILVER,
    along,
    fade,
    normalized,
    spline,
    sweep_frames,
    tangent,
    tint,
    vec,
)

# 从向后卷的远侧高尾到近侧贴地尾。最后一个数是该处最大半径。
SHAPES = [
    [
        (1.018, 2.13, -0.39, 0.119),
        (0.904, 2.337, -0.875, 0.186),
        (0.57, 2.507, -1.27, 0.258),
        (0.40, 2.747, -1.48, 0.312),
        (0.485, 3.054, -1.579, 0.303),
        (0.375, 3.267, -1.503, 0.171),
        (0.202, 3.362, -1.382, 0.064),
        (0.003, 3.322, -1.264, 0.009),
    ],
    [
        (1.07, 2.198, -0.269, 0.146),
        (1.164, 2.48, -0.59, 0.259),
        (0.974, 2.917, -0.817, 0.369),
        (0.993, 3.411, -0.953, 0.398),
        (1.334, 3.774, -0.95, 0.424),
        (1.703, 3.86, -0.884, 0.337),
        (2.051, 3.823, -0.744, 0.221),
        (2.393, 3.738, -0.673, 0.073),
        (2.65, 3.86, -0.601, 0.009),
    ],
    [
        (1.138, 2.122, -0.073, 0.182),
        (1.44, 2.419, -0.136, 0.291),
        (1.656, 2.926, -0.135, 0.405),
        (2.085, 3.25, -0.07, 0.441),
        (2.598, 3.398, 0.024, 0.409),
        (2.91, 3.677, 0.145, 0.341),
        (2.968, 3.984, 0.18, 0.228),
        (2.828, 4.225, 0.151, 0.137),
        (2.58, 4.325, 0.07, 0.057),
        (2.376, 4.256, 0.015, 0.006),
    ],
    [
        (1.159, 2.031, -0.4, 0.14),
        (1.608, 2.274, -0.934, 0.218),
        (2.118, 2.343, -1.094, 0.332),
        (2.652, 2.253, -1.204, 0.389),
        (3.21, 2.501, -1.418, 0.411),
        (3.68, 2.915, -1.325, 0.44),
        (4.172, 3.124, -1.056, 0.399),
        (4.649, 3.007, -0.831, 0.279),
        (4.991, 2.72, -0.712, 0.111),
        (5.081, 2.488, -0.653, 0.008),
    ],
    [
        (1.035, 2.119, 0.16, 0.125),
        (1.421, 2.203, 0.49, 0.198),
        (1.718, 2.43, 0.641, 0.285),
        (2.046, 2.717, 0.78, 0.351),
        (2.435, 2.884, 0.943, 0.335),
        (2.826, 2.773, 1.127, 0.241),
        (3.103, 2.526, 1.153, 0.104),
        (3.144, 2.328, 1.07, 0.007),
    ],
    [
        (1.177, 1.964, -0.137, 0.17),
        (1.777, 1.828, 0.006, 0.333),
        (2.486, 1.653, 0.234, 0.403),
        (3.121, 1.573, 0.192, 0.48),
        (3.648, 1.754, 0.156, 0.502),
        (4.157, 2.003, 0.139, 0.481),
        (4.557, 2.079, 0.296, 0.393),
        (4.963, 1.935, 0.493, 0.237),
        (5.123, 1.69, 0.584, 0.109),
        (5.154, 1.466, 0.615, 0.007),
    ],
    [
        (1.109, 1.855, -0.288, 0.142),
        (1.367, 1.669, -0.584, 0.237),
        (1.905, 1.258, -0.891, 0.339),
        (2.469, 0.938, -1.191, 0.402),
        (3.11, 0.788, -1.51, 0.394),
        (3.813, 0.863, -1.686, 0.325),
        (4.328, 1.096, -1.621, 0.218),
        (4.77, 1.154, -1.452, 0.137),
        (5.059, 1.002, -1.256, 0.056),
        (5.156, 0.833, -1.164, 0.008),
    ],
    [
        (1.05, 1.861, 0.073, 0.144),
        (1.446, 1.575, 0.49, 0.244),
        (1.694, 1.177, 0.743, 0.334),
        (1.958, 0.737, 1.073, 0.398),
        (2.395, 0.484, 1.221, 0.407),
        (2.946, 0.437, 1.253, 0.394),
        (3.461, 0.577, 1.254, 0.382),
        (3.94, 0.568, 1.339, 0.294),
        (4.262, 0.35, 1.473, 0.146),
        (4.454, 0.183, 1.628, 0.069),
        (4.697, 0.154, 1.721, 0.008),
    ],
    [
        (1.131, 1.794, -0.277, 0.141),
        (1.346, 1.526, -0.778, 0.196),
        (1.41, 1.097, -1.091, 0.284),
        (1.305, 0.68, -1.137, 0.348),
        (0.994, 0.414, -1.18, 0.31),
        (0.577, 0.299, -1.192, 0.232),
        (0.155, 0.289, -1.035, 0.139),
        (-0.056, 0.351, -0.861, 0.079),
        (-0.165, 0.505, -0.735, 0.008),
    ],
]
STEPS = 16


@dataclass
class Tail:
    bones: list
    spine: np.ndarray
    axes: np.ndarray
    radius: np.ndarray
    angles: np.ndarray
    lengths: np.ndarray


def pose_axes(points):
    direction = tangent(np.gradient(points, axis=0))
    hint = np.eye(3)[np.argmin(np.abs(direction[0]))]
    left, up = sweep_frames(points, hint)
    return np.stack([left, up, direction], axis=2)


def sculpt(m):
    for idx, coords in enumerate(SHAPES):
        name = f"tail_{idx}"
        m.group(name)
        steps = np.linspace(0.0, 1.0, STEPS + 1)
        sampled = vec([spline(coords, t) for t in steps])
        spine = sampled[:, :3]
        radius = sampled[:, 3]
        r = pose_axes(spine)
        # 让卷云纹的正面落在弧线的外侧。
        ref = STEPS * 11 // 16
        view = normalized(np.array([-0.21, 0.25, 1.0]))
        phase = -np.arctan2(view @ r[ref, :, 1], view @ r[ref, :, 0]) / (2 * pi)
        bones = [f"{name}_{i}" for i in range(len(steps))]
        m.tails[idx] = Tail(
            bones, spine, r, radius, np.arange(9) * 2 * pi / 9, np.linalg.norm(np.diff(spine, axis=0), axis=1)
        )
        for k in bones:
            m.joint(k)
        colors = []
        rings = []
        for i, (p, size, f) in enumerate(zip(spine, radius, steps)):
            shade = tint("927e9d", "f5eaef", fade(f, 0.0, 0.57))
            shade = tint(shade, "fff8ed", fade(f, 0.45, 0.80))
            colors.append(shade)
            u, v = r[i, :, :2].T
            rings.append(
                [
                    p
                    + size
                    * (u * 0.975 * cos(a) + v * 0.912 * sin(a))
                    * (1 + 0.046 * sin(a * 3 + f * 5 + idx))
                    for a in np.arange(10) * 2 * pi / 10
                ]
            )
        # 远侧两道浅纹，主尾和近侧垂尾用朱砂卷云。
        mat = SILVER if idx in (1, 4) else BRUSH
        m.rings(rings, bones, colors, mat, phase=phase)
        for num in range(14):
            start = 0.043 + 0.0491 * num + 0.019 * sin(num + idx)
            distance = (0.192 + 0.034 * cos(num * 3 + idx)) * (1 - 0.217 * start)
            a = phase * 2 * pi
            # 在投影两侧分别打散毛束，避免每条尾巴出现同样的锯齿。
            angle = -a + pi * 0.5 * (1 if num % 2 else -1) + 0.47 * sin(num * 9.71 + idx)
            strand(m, idx, start, distance, angle, 1.0, 0.55 * sin(num + idx))
        for num in range(8):
            f = 0.066 + 0.075 * num + 0.038 * cos(idx * 3 + num * 0.8)
            a = -phase * 2 * pi + (0.693 if num % 2 else -0.758) + 0.41 * sin(num + idx)
            strand(m, idx, f, 0.227 - 0.051 * f, a, 0.723, 0.28)
        # 毛束有厚度，端部的朱色由主尾连贯延伸。
        for j, side in enumerate((-0.6, 0.51)):
            strand(m, idx, 0.717 + 0.025 * j, 0.187, pi * side - 2 * pi * phase, 0.623, side * 0.42)


def strand(m, idx, start, distance, angle, weight, bend):
    tail = m.tails[idx]
    centers = []
    outward = []
    start = float(start)
    peak = float(spline(tail.radius, start + distance * 0.42))
    for u in [0.0, 0.276, 0.546, 0.792, 1.0]:
        t = start + distance * u
        pt = spline(tail.spine, t)
        radius = spline(tail.radius, t)
        mat = spline(tail.axes, t)
        a = angle + bend * u
        n = normalized(mat[:, 0] * cos(a) + mat[:, 1] * sin(a))
        r = radius * (0.75 + 0.173 * u + 0.142 * sin(pi * u)) + 0.078 * peak
        r += weight * peak * 0.27 * (u**3)
        if idx in (7, 8) and n[1] < -0.2:
            r = min(r, (pt[1] - 0.072) / -n[1])
        centers.append(pt + n * r)
        outward.append(n)
    end = start + distance
    col = [
        tint("ad9cb6", "ebdce5", start),
        tint("d2bfd2", "fcf4e8", start),
        tint("efe3ec", "fff5ed", start),
        "fff7ea",
    ]
    if end > 0.702 and idx not in (1, 4):
        u = fade(end, 0.702, 0.946)
        red = ["963448", "b53246", "dd4e5b", "931b36"]
        col = [tint(t, red[i], u * (0.45 if i == 0 else 1)) for i, t in enumerate(col)]
    m.lock(
        centers,
        peak * 0.356 * weight,
        peak * 0.144 * weight,
        outward,
        lambda u: along(tail.bones, start + u * distance),
        col,
    )
