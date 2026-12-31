"""叶颈麂。沿用林兽步态的肩、膝和蹄骨；叶领随胸口，耳朵随头部转动。"""

import itertools

import numpy as np

_SIDES = ((-1, "left"), (1, "right"))

# 叶柄、叶尖、叶面横向半径。前胸垂叶略偏向一侧，两对肩叶分别向前后舒展。
_LEAVES = {
    "bib": ((0.066, 0.885, 0.622), (-0.065, 0.607, 0.617), (0.080, -0.034, 0.008)),
    "lapel": ((0.153, 1.004, 0.477), (0.045, 0.748, 0.682), (0.065, -0.042, -0.033)),
    "mantle": ((0.146, 1.027, 0.492), (0.278, 0.854, 0.191), (0.013, -0.106, 0.117)),
}
_LEAF_PROFILE = ((0, 0.23, 0.002), (0.28, 0.92, 0.046), (0.53, 1, 0.067), (0.82, 0.51, 0.039), (1, 0.065, 0.004))


def _leaf(s, mat, side):
    root, tip, across = np.array(_LEAVES[mat])
    stem = tip - root
    out = np.cross(stem, across)
    if np.dot(out, (0.8, 0.2, 1)) < 0:
        out = -out
    out /= np.linalg.norm(out)
    mirror = (side, 1, 1)
    # 菱形横切面。脊线向外隆起，背面和两侧连成实体，尖端略向内收。
    rings = []
    for along, radius, bend in _LEAF_PROFILE:
        center = root + along * stem + bend * out * (0.63 if mat == "bib" else 1)
        if mat == "lapel":
            # 沿颈侧向外绕过肩头再向胸前收拢。
            center[0] += 0.044 * np.sin(np.pi * along)
        ridge = 0.022 * radius + 0.005
        rings.append(
            np.array(
                [center + radius * across, center + ridge * out, center - radius * across, center - 0.013 * out]
            )
            * mirror
        )
    for first, second in itertools.pairwise(rings):
        for i in range(4):
            face = [first[i - 1], first[i], second[i], second[i - 1]]
            normal = np.mean(face, axis=0) - (first.mean(axis=0) + second.mean(axis=0)) / 2
            s.panel("body", mat, face, normal)
    s.panel("body", mat, rings[0], -stem * mirror)
    s.panel("body", mat, rings[-1], stem * mirror)


def _torso(s):
    # 后臀略高，腰腹在后腿前方收紧，肩胛到前胸逐渐放宽。
    s.loft(
        "body",
        "coat",
        [
            (0, 0.818, -0.661, 0.262, 0.245),
            (0, 0.831, -0.604, 0.392, 0.368),
            (0, 0.826, -0.537, 0.464, 0.433),
            (0, 0.840, -0.411, 0.524, 0.489),
            (0, 0.833, -0.243, 0.468, 0.431),
            (0, 0.815, -0.079, 0.455, 0.435),
            (0, 0.794, 0.168, 0.472, 0.456),
            (0, 0.796, 0.359, 0.468, 0.494),
            (0, 0.801, 0.502, 0.379, 0.425),
            (0, 0.825, 0.592, 0.242, 0.291),
        ],
        cut=0.36,
    )
    s.loft(
        "body",
        "neck",
        [
            (0, 0.695, 0.424, 0.318, 0.285),
            (0, 0.873, 0.438, 0.377, 0.374),
            (0, 1.002, 0.453, 0.308, 0.369),
            (0, 1.126, 0.501, 0.246, 0.294),
            (0, 1.223, 0.536, 0.241, 0.250),
        ],
        axis=1,
        cut=0.36,
    )
    s.loft(
        "head",
        "neck",
        [
            (0, 1.073, 0.491, 0.209, 0.224),
            (0, 1.174, 0.521, 0.260, 0.276),
            (0, 1.263, 0.557, 0.298, 0.297),
        ],
        axis=1,
        cut=0.36,
    )
    _leaf(s, "bib", 1)
    for side, _ in _SIDES:
        _leaf(s, "lapel", side)
        _leaf(s, "mantle", side)
    s.loft(
        "tail",
        "tail",
        [
            (0, 0.840, -0.550, 0.158, 0.166),
            (0, 0.889, -0.662, 0.205, 0.188),
            (0, 0.938, -0.753, 0.174, 0.129),
            (0, 1.004, -0.832, 0.051, 0.059),
        ],
        cut=0.35,
    )


def _leg(s, side, name, front):
    thigh = f"leg_{name}_{'front' if front else 'back'}"
    shin, sole = "shin_" + thigh, "sole_" + thigh
    hip, knee, ankle = (np.array(s.rig.bones[bone]["origin"]) for bone in (thigh, shin, sole))

    def ring(pivot, dx, dy, dz, width, depth):
        return (*tuple(pivot + [side * dx, dy, dz]), width, depth)

    if front:
        rows = [
            ring(hip, -0.052, 0.182, -0.047, 0.126, 0.174),
            ring(hip, -0.010, 0.073, -0.016, 0.158, 0.219),
            ring(hip, 0.002, -0.044, 0.002, 0.160, 0.208),
            ring(hip, 0.009, -0.148, -0.010, 0.121, 0.138),
            ring(knee, -0.003, 0.059, 0.028, 0.090, 0.100),
            ring(knee, 0, -0.021, 0.025, 0.083, 0.092),
        ]
        lower = [
            ring(knee, -0.003, 0.046, 0.028, 0.079, 0.092),
            ring(knee, 0, 0.003, 0.025, 0.096, 0.104),
            ring(knee, 0.003, -0.053, 0.033, 0.079, 0.088),
            ring(ankle, 0.002, 0.102, -0.020, 0.061, 0.067),
            ring(ankle, 0, 0.059, -0.017, 0.076, 0.081),
            ring(ankle, 0, -0.012, 0.007, 0.065, 0.073),
        ]
    else:
        rows = [
            ring(hip, -0.034, 0.227, -0.029, 0.161, 0.203),
            ring(hip, 0.001, 0.139, -0.003, 0.205, 0.301),
            ring(hip, 0.009, 0.010, 0.018, 0.217, 0.326),
            ring(hip, 0.011, -0.122, 0.079, 0.172, 0.259),
            ring(knee, -0.007, 0.080, 0.031, 0.126, 0.177),
            ring(knee, -0.001, -0.033, -0.024, 0.096, 0.122),
        ]
        lower = [
            ring(knee, -0.004, 0.064, 0.029, 0.097, 0.133),
            ring(knee, 0, 0.002, -0.003, 0.105, 0.136),
            ring(knee, 0.002, -0.096, -0.104, 0.090, 0.107),
            ring(knee, 0.004, -0.133, -0.125, 0.082, 0.091),
            ring(ankle, 0.002, 0.112, -0.029, 0.059, 0.070),
            ring(ankle, 0, 0.064, -0.028, 0.074, 0.082),
            ring(ankle, 0, -0.012, 0.008, 0.064, 0.068),
        ]
    s.loft(thigh, "shoulder" if front else "haunch", rows, axis=1, cut=0.34)
    s.loft(shin, "shank", lower, axis=1, cut=0.30)
    # 两瓣蹄尖共用一块蹄踵，踵部包住跗关节。
    x, _, z = ankle
    s.loft(
        sole,
        "hoof",
        [
            (x, 0.002, z + 0.019, 0.120, 0.133),
            (x, 0.045, z + 0.014, 0.126, 0.147),
            (x, 0.088, z, 0.105, 0.103),
            (x, 0.103, z, 0.072, 0.078),
        ],
        axis=1,
        cut=0.25,
    )
    for sign in (-1, 1):
        s.loft(
            sole,
            "toe",
            [
                (x + sign * 0.029, 0.002, z + 0.080, 0.054, 0.094),
                (x + sign * 0.031, 0.039, z + 0.073, 0.055, 0.087),
                (x + sign * 0.025, 0.070, z + 0.046, 0.046, 0.064),
            ],
            axis=1,
            cut=0.24,
            fine=True,
        )


def _head(s):
    # 远近两档共用眼窝处的切角，以免远景简化后的脸埋住瞳孔。
    rings = []
    for y, half_width, front, back, bevel in [
        (1.147, 0.095, 0.728, 0.496, 0.042),
        (1.197, 0.149, 0.772, 0.435, 0.068),
        (1.263, 0.184, 0.787, 0.402, 0.096),
        (1.405, 0.193, 0.750, 0.416, 0.105),
        (1.462, 0.162, 0.730, 0.440, 0.076),
        (1.492, 0.118, 0.657, 0.488, 0.046),
    ]:
        w, b = half_width, bevel
        outline = [
            (-w + b, front),
            (w - b, front),
            (w, front - b),
            (w, back + b),
            (w - b, back),
            (-w + b, back),
            (-w, back + b),
            (-w, front - b),
        ]
        rings.append(np.array([(x, y, z) for x, z in outline]))
    for lower, upper in itertools.pairwise(rings):
        center = (lower.mean(axis=0) + upper.mean(axis=0)) / 2
        for i in range(8):
            face = [lower[i - 1], lower[i], upper[i], upper[i - 1]]
            s.panel("head", "mask", face, np.mean(face, axis=0) - center)
    for ring, up in ((rings[0], -1), (rings[-1], 1)):
        for corners in ([7, 0, 1, 2], [7, 2, 3, 6], [6, 3, 4, 5]):
            s.panel("head", "mask", ring[corners], (0, up, 0))

    # 鼻梁从眼眶内侧延续到鼻尖，口唇和下巴在同一曲面上着色。
    s.loft(
        "head",
        "muzzle",
        [
            (0, 1.262, 0.685, 0.249, 0.231),
            (0, 1.253, 0.762, 0.207, 0.215),
            (0, 1.215, 0.854, 0.168, 0.134),
            (0, 1.204, 0.926, 0.145, 0.115),
            (0, 1.203, 0.958, 0.121, 0.088),
            (0, 1.201, 0.971, 0.088, 0.065),
        ],
        cut=0.38,
    )
    s.loft(
        "head",
        "nose",
        [
            (0, 1.231, 0.917, 0.080, 0.046),
            (0, 1.225, 0.955, 0.120, 0.064),
            (0, 1.223, 0.979, 0.096, 0.047),
            (0, 1.221, 0.987, 0.067, 0.030),
        ],
        cut=0.38,
    )
    for side, name in _SIDES:
        _eye(s, side, rings[2][1], rings[3][1])
        _crown(s, side, name)


def _eye(s, side, lower, upper):
    # 在额头与脸颊之间的 45 度切面上，x + z 随高度线性变化。
    base = lower[0] + lower[2]
    slope = (upper[0] + upper[2] - base) / (upper[1] - lower[1])

    def band(mat, columns, offset, lit=False):
        edges = []
        for x, low, high in columns:
            edge = [(side * x, y, base + slope * (y - lower[1]) - x + offset) for y in (low, high)]
            edges.append(edge)
        for (lo, hi), (next_lo, next_hi) in itertools.pairwise(edges):
            s.panel("head", mat, [lo, next_lo, next_hi, hi], (side, 0, 1), light=lit)

    band(
        "eyes",
        [
            (0.103, 1.320, 1.333),
            (0.115, 1.305, 1.363),
            (0.132, 1.296, 1.379),
            (0.155, 1.298, 1.380),
            (0.175, 1.311, 1.367),
            (0.186, 1.339, 1.351),
        ],
        0.002,
    )
    band(
        "pupil",
        [
            (0.117, 1.329, 1.354),
            (0.129, 1.319, 1.373),
            (0.147, 1.315, 1.374),
            (0.163, 1.325, 1.369),
            (0.168, 1.341, 1.356),
        ],
        0.004,
    )
    band("spark", [(0.123, 1.350, 1.367), (0.135, 1.350, 1.367)], 0.006, lit=True)


def _crown(s, side, name):
    # 从耳根到耳尖，每圈的前缘向内折出耳窝。上下耳缘保留浅毛。
    ear = "ear_" + name
    rings = []
    section = [
        (1, 0.20),
        (0.78, 0.98),
        (0.59, 0.85),
        (-0.05, 0.45),
        (-0.69, 0.81),
        (-1, 0.18),
        (-0.58, -0.85),
        (0.59, -0.85),
    ]
    for x, y, z, radius in [
        (0.123, 1.381, 0.525, 0.055),
        (0.202, 1.424, 0.531, 0.080),
        (0.296, 1.491, 0.521, 0.104),
        (0.383, 1.549, 0.502, 0.074),
        (0.434, 1.595, 0.479, 0.038),
        (0.449, 1.614, 0.471, 0.014),
    ]:
        depth = 0.56 * radius
        rings.append(np.array([(side * x, y + dy * radius, z + dz * depth) for dy, dz in section]))
    for first, second in itertools.pairwise(rings):
        center = (first.mean(axis=0) + second.mean(axis=0)) / 2
        for i in range(len(first)):
            face = [first[i - 1], first[i], second[i], second[i - 1]]
            inner = i in (3, 4)
            normal = (0, 0, 1) if inner else np.mean(face, axis=0) - center
            s.panel(ear, "ear_in" if inner else "ear", face, normal)
    for ring, sign in ((rings[0], -side), (rings[-1], side)):
        for i in range(len(ring) // 2):
            s.panel(ear, "ear", [ring[2 * i - 1], ring[2 * i], ring[2 * i + 1], ring.mean(axis=0)], (sign, 0, 0))

    s.loft(
        "head",
        "antler",
        [
            (side * 0.105, 1.438, 0.601, 0.081, 0.097),
            (side * 0.108, 1.507, 0.570, 0.070, 0.084),
            (side * 0.124, 1.580, 0.532, 0.057, 0.066),
            (side * 0.164, 1.655, 0.476, 0.051, 0.056),
            (side * 0.175, 1.744, 0.442, 0.027, 0.032),
        ],
        axis=1,
        cut=0.30,
    )
    s.loft(
        "head",
        "tine",
        [
            (side * 0.118, 1.537, 0.546, 0.053, 0.058),
            (side * 0.096, 1.602, 0.599, 0.041, 0.047),
            (side * 0.064, 1.654, 0.628, 0.021, 0.024),
        ],
        axis=1,
        cut=0.30,
    )


def sculpt(s):
    s.density = 84
    _torso(s)
    _head(s)
    for side, name in _SIDES:
        _leg(s, side, name, True)
        _leg(s, side, name, False)


# 皮毛由肩部往腰臀过渡。大斑的排列承接原本从后往前降低的四块浅斑。
_SPOTS = (
    (-0.530, 0.938, 0.048, 0.038),
    (-0.398, 0.904, 0.068, 0.045),
    (-0.206, 0.838, 0.070, 0.044),
    (-0.005, 0.782, 0.063, 0.041),
    (0.189, 0.733, 0.053, 0.036),
    (-0.335, 0.986, 0.041, 0.022),
    (-0.138, 0.926, 0.050, 0.028),
    (0.045, 0.883, 0.042, 0.026),
    (0.208, 0.848, 0.052, 0.030),
    (-0.493, 0.814, 0.042, 0.027),
    (-0.321, 0.760, 0.040, 0.023),
    (-0.145, 0.711, 0.031, 0.021),
)
_FUR = {
    "ink": "211824",
    "bark": "482833",
    "chestnut": "713932",
    "russet": "a85835",
    "honey": "c87943",
    "gold": "e39b5d",
    "biscuit": "f5bd84",
    "cream": "ffe4bc",
    "ivory": "fff6db",
    "rose": "e79d87",
    "iris": "522c28",
    "pupil": "251a1e",
    "glint": "fffde8",
    "hoof": "372634",
    "horn": "8b543e",
    "horn_edge": "d89c62",
    "pine": "234f3c",
    "jade": "457851",
    "moss": "78a349",
    "lime": "a8c953",
    "vein": "e2dd92",
    "ear_shadow": "a95548",
    "ear_glow": "fac6a3",
    "nose_gloss": "a07168",
}


def _grain(u, v):
    code = (u * 73471) ^ (v * 91283)
    code = (code ^ (code >> 9)) * 1376312589
    return ((code ^ (code >> 17)) & 255) / 255.0 - 0.5


def _leaf_pattern(mat, points, fill, fringe):
    root, tip, across = np.array(_LEAVES[mat])
    stem = tip - root
    # 同一组叶轴用于建模和投影；折面上的侧脉跨越切面时保持连贯。
    local = points.copy()
    if mat != "bib":
        local[:, 0] = np.abs(local[:, 0])
    along, cross = np.linalg.pinv(np.column_stack((stem, across))) @ (local - root).T
    t, widths, _ = zip(*_LEAF_PROFILE)
    edge = np.interp(along, t, widths) - np.abs(cross)
    fill("pine" if mat == "bib" else "jade")
    fill("moss", (cross < 0) | (along > 0.42 + fringe))
    if mat != "bib":
        fill("lime", ((cross < 0) & (along > 0.32 + fringe)) | (along > 0.77 + fringe))
    fill("jade", edge < 0.15 + fringe)
    fill("pine", (edge < 0.065) | (along < 0.135))
    veins = along - 0.20 * np.abs(cross)
    for start in (0.185, 0.386, 0.593):
        fill("lime", (np.abs(veins - start) < 0.033) & (edge > 0.11))
        fill("vein", (np.abs(veins - start) < 0.018) & (edge > 0.28))
    fill("vein", (np.abs(cross) < 0.081) & (along < 0.93))


def paint(mat, points, normals):
    x, y, z = points.T
    x = np.abs(x)
    _, ny, nz = normals.T
    rgb = np.empty(points.shape, dtype=float)

    def fill(name, mask=None):
        color = tuple(bytes.fromhex(_FUR[name]))
        if mask is None:
            rgb[:] = color
        else:
            rgb[mask] = color

    # 交错的毛束顺腰线向后下方延伸，细纹比大块底色低一档对比。
    u = np.floor((z + x * 0.65 - y * 0.46) * 49).astype(np.int64)
    v = np.floor((y + z * 0.19 - x * 0.31) * 49).astype(np.int64)
    clump = _grain((u + v // 4) // 5, v // 4)
    hair = _grain(u // 2, (v + u // 4) // 2)
    fringe = 0.036 * clump + 0.019 * hair
    shade = np.rint(4 * clump) * 4 + np.rint(4 * hair) * 3 + _grain(u, v) * 6
    if mat in ("coat", "shoulder", "haunch"):
        back = 0.865 - 0.092 * z + 0.037 * np.cos(6 * z) - x * 0.18 + fringe
        belly = 0.650 - 0.083 * z + 0.022 * np.cos(7 * z) + fringe
        fill("gold")
        fill("honey", y > back - 0.085)
        fill("russet", y > back + 0.045)
        fill("chestnut", (y > back + 0.102) & (x < 0.145 + fringe))
        fill("bark", (y > 0.975) & (x < 0.042 + fringe))
        if mat == "coat":
            fill("biscuit", y < belly + 0.050)
            fill("cream", y < belly)
            fill("ivory", (y < belly - 0.036) | ((z < -0.57) & (y < 0.811 + fringe)))
        else:
            fill("honey", y < 0.639 + fringe)
            fill("russet", y < 0.555 + fringe)
            fill("chestnut", y < 0.487 + fringe)
            fill("biscuit", (x < 0.187 + fringe) & (y < 0.712) & (y > 0.568 + fringe))
        for cz, cy, width, height in _SPOTS:
            distance = np.abs(z - cz + 0.26 * (y - cy)) / width + np.abs(y - cy) / height
            dot = (distance < 1.17 + fringe * 6) & (x > 0.136)
            fill("biscuit", dot)
            fill("ivory", dot & (distance < 0.85))
    elif mat == "neck":
        throat = z - 0.22 * (y - 1) - fringe - 0.54 * x
        fill("honey")
        fill("russet", throat < 0.372)
        fill("gold", throat > 0.433)
        fill("biscuit", throat > 0.493)
        fill("cream", throat > 0.548)
        fill("ivory", throat > 0.598)
    elif mat in _LEAVES:
        _leaf_pattern(mat, points, fill, fringe)
        shade *= 0.6
    elif mat == "tail":
        fill("chestnut")
        fill("russet", y > 0.883 + fringe)
        fill("honey", (x < 0.048) & (ny > 0))
        fill("cream", (ny < -0.12) | (z < -0.768 + fringe))
        fill("ivory", z < -0.790 + fringe)
    elif mat == "mask":
        fill("honey")
        fill("gold", (z > 0.565) & (y < 1.425 + fringe))
        fill("russet", (z < 0.455 + fringe) | (y > 1.468 + fringe))
        cheek = 1.256 - 0.20 * (z - 0.661) + fringe * 0.6 - 0.23 * np.clip((0.60 - z) * 7, 0, 1)
        fill("biscuit", y < cheek + 0.023)
        fill("cream", y < cheek)
        fill("ivory", (y < cheek - 0.047) & (z > 0.62))
        # 眼眶的奶白毛在下眼睑稍厚，靠近鼻梁处融入浅色颊毛。
        orbital = ((x - z + 0.566) / 0.113) ** 2 + ((y - 1.317) / 0.061) ** 2
        fill("biscuit", orbital < 1.43 + fringe * 6)
        fill("cream", orbital < 1.07 + fringe * 4)
        fill("ivory", (orbital < 0.85) & (y < 1.310))
        blaze = np.abs(y - 1.414) + x * 1.32
        fill("biscuit", (blaze < 0.058) & (z > 0.694))
        fill("cream", (blaze < 0.035) & (z > 0.694))
        fill("honey", (z > 0.724) & (y < 1.36) & (x < 0.054 + fringe))
    elif mat == "muzzle":
        ridge = y + 0.35 * (z - 0.898) - fringe * 0.4
        fill("cream")
        fill("ivory", y < 1.175 + fringe * 0.25)
        fill("biscuit", ridge > 1.202)
        fill("gold", ridge > 1.228)
        fill("honey", (ridge > 1.237) & (x < 0.036 + 0.24 * (0.91 - z) + fringe * 0.6))
        lip = 1.175 + 1.24 * (z - 0.930) ** 2
        fill("horn", (np.abs(y - lip) < 0.0045) & (z > 0.874))
    elif mat == "nose":
        fill("pupil")
        fill("bark", (y > 1.225) & (ny > 0.06))
        fill("iris", ny > 0.6)
        fill("nose_gloss", (x < 0.026) & (y > 1.232) & (nz > 0.36))
        shade *= 0.20
    elif mat == "ear":
        fill("russet")
        fill("chestnut", (x > 0.349 + fringe) | (ny < -0.26))
        fill("gold", (nz > 0.32) & (x < 0.409))
        fill("cream", (nz > 0.65) & (x < 0.381 + fringe))
    elif mat == "ear_in":
        mid = y - 1.424 - 0.692 * (x - 0.202)
        fill("rose")
        fill("ear_shadow", (x < 0.254 + fringe) | (mid > 0.055 + fringe))
        glow = (x > 0.277 + fringe) & (mid > 0.005)
        fill("ear_glow", glow | (mid < -0.039 + fringe) | (x > 0.380 + fringe))
        fill("cream", (x < 0.252 + fringe) & (mid < -0.023 + fringe))
        shade *= 0.65
    elif mat in ("antler", "tine"):
        height = y - (0.020 if mat == "tine" else 0.098)
        fill("horn")
        fill("chestnut", (ny < -0.12) | (height < 1.403))
        fill("horn_edge", (nz > 0.28) | (height > 1.573 + fringe))
        fill("cream", height > 1.618 + fringe * 0.4)
        fill("chestnut", (height < 1.412) & (height > 1.388))
    elif mat in ("hoof", "toe"):
        fill("hoof")
        fill("ink", (y < 0.020) | (ny < -0.4))
        fill("bark", y > 0.064)
        fill("horn", (y > 0.025) & (nz > 0.56))
        fill("horn_edge", (y > 0.032) & (nz > 0.71) & (np.abs(x - 0.227) > 0.034))
    elif mat == "shank":
        fill("chestnut")
        fill("bark", y < 0.380 + fringe)
        fill("hoof", y < 0.190 + fringe)
        fill("horn", (nz > 0.39) & (y > 0.185 + fringe))
        fill("biscuit", (y < 0.155 + fringe * 0.4) & (y > 0.112) & (nz > -0.12))
    elif mat == "eyes":
        fill("iris")
        fill("chestnut", y < 1.327)
        fill("horn", (y < 1.313) & (x > 0.127))
        fill("pupil", y > 1.368)
        shade *= 0.18
    else:
        fill({"pupil": "pupil", "spark": "glint"}[mat])
        shade *= 0

    return np.clip(rgb + shade[:, None], 0, 255).astype(np.uint8)
