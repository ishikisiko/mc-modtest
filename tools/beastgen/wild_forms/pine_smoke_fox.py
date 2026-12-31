"""松烟双尾狐。普通与精英共用骨架、体型和双尾轮廓。"""

from tools.beastgen.field_rig import SIDES

from .canine import face, legs
from .canine_coat import paint as paint_coat


def sculpt(s):
    s.density = 40
    s.loft(
        "body",
        "saddle",
        [
            (0, 0.725, -0.711, 0.265, 0.245),
            (0, 0.71, -0.54, 0.564, 0.539),
            (0, 0.70, -0.323, 0.508, 0.467),
            (0, 0.71, -0.064, 0.484, 0.433),
            (0, 0.703, 0.196, 0.525, 0.512),
            (0, 0.756, 0.399, 0.595, 0.621),
            (0, 0.777, 0.562, 0.434, 0.473),
        ],
        cut=0.32,
    )
    s.loft(
        "body",
        "ruff",
        [
            (0, 0.813, 0.151, 0.403, 0.329),
            (0, 0.848, 0.373, 0.612, 0.578),
            (0, 0.875, 0.57, 0.653, 0.602),
            (0, 0.88, 0.691, 0.399, 0.475),
        ],
        cut=0.33,
    )
    s.loft(
        "body",
        "bib",
        [
            (0, 0.393, 0.479, 0.075, 0.084),
            (0, 0.56, 0.579, 0.37, 0.199),
            (0, 0.731, 0.612, 0.526, 0.234),
            (0, 0.912, 0.569, 0.479, 0.324),
        ],
        axis=1,
        cut=0.31,
    )
    for sign, side in SIDES:
        s.loft(
            "body",
            "whisk",
            [
                (sign * 0.159, 0.939, 0.577, 0.239, 0.286),
                (sign * 0.257, 0.802, 0.552, 0.207, 0.291),
                (sign * 0.311, 0.645, 0.39, 0.049, 0.073),
            ],
            axis=1,
            cut=0.26,
        )
        s.loft(
            "body",
            "bib",
            [
                (sign * 0.14, 0.768, 0.653, 0.16, 0.192),
                (sign * 0.198, 0.632, 0.623, 0.135, 0.178),
                (sign * 0.225, 0.515, 0.534, 0.043, 0.054),
            ],
            axis=1,
            cut=0.18,
        )
        _tail(s, sign, side)

    face(s, True)
    legs(s, True)


def _tail(s, sign, side):
    # 右尾上扬，左尾向后伸得更远，静止时从侧面也能看清两只尾尖。
    high = sign > 0
    root = "tail1" if high else "tail_neg_1"
    brush = "brush_" + side
    tip = "tip_" + side
    s.loft(
        root,
        "tail",
        [
            (sign * 0.151, 0.721, -0.468, 0.207, 0.215),
            (sign * 0.218, 0.624, -0.7, 0.259, 0.305),
            (sign * 0.316, 0.689 if high else 0.548, -0.887, 0.329, 0.375),
            (sign * 0.414, 0.928 if high else 0.571, -1.101, 0.298, 0.32),
        ],
        cut=0.32,
    )
    s.loft(
        brush,
        "tail",
        [
            (sign * 0.288, 0.657 if high else 0.553, -0.845, 0.274, 0.282),
            (sign * 0.357, 0.851 if high else 0.569, -1.007, 0.38, 0.481),
            (sign * 0.454, 1.141 if high else 0.645, -1.20, 0.466, 0.557),
            (sign * 0.527, 1.338 if high else 0.726, -1.368, 0.496, 0.538),
            (sign * 0.588, 1.404 if high else 0.771, -1.535, 0.35, 0.377),
        ],
        cut=0.36,
    )
    s.loft(
        tip,
        "tail",
        [
            (sign * 0.523, 1.279 if high else 0.7, -1.305, 0.32, 0.341),
            (sign * 0.57, 1.392 if high else 0.77, -1.448, 0.451, 0.522),
            (sign * 0.602, 1.458 if high else 0.793, -1.608, 0.41, 0.47),
            (sign * 0.625, 1.507 if high else 0.807, -1.745, 0.316, 0.335),
            (sign * 0.596, 1.577 if high else 0.874, -1.845 if high else -1.915, 0.213, 0.231),
            (sign * 0.482, 1.773 if high else 1.037, -1.923 if high else -2.049, 0.038, 0.077),
        ],
        cut=0.34,
    )
    s.loft(
        brush,
        "tail",
        [
            (sign * 0.427, 1.113 if high else 0.652, -1.136, 0.273, 0.287),
            (sign * 0.616, 1.287 if high else 0.747, -1.267, 0.202, 0.218),
            (sign * 0.799, 1.456 if high else 0.856, -1.478, 0.04, 0.057),
        ],
        cut=0.29,
    )
    s.loft(
        tip,
        "tail",
        [
            (sign * 0.61, 1.355 if high else 0.709, -1.485, 0.264, 0.257),
            (sign * 0.739, 1.397 if high else 0.734, -1.676, 0.163, 0.21),
            (sign * 0.77, 1.526 if high else 0.788, -1.87 if high else -1.93, 0.034, 0.042),
        ],
        cut=0.33,
        fine=True,
    )


def paint(mat, points, normals, *, elite=False):
    return paint_coat(True, elite, mat, points, normals)
