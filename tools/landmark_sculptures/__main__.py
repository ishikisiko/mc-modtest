"""美术输入：python3 -m tools.landmark_sculptures [--check]。常规构建只读取导出的蓝图。"""

import argparse
from importlib import import_module
from io import BytesIO
import json
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED

import numpy as np

from . import donghuang
from .ornament import pattern
from .volume import COLORS, Q, SITES, components

OUTPUT = Path(__file__).resolve().parents[2] / "blueprints/province_capitals/renovation/landmarks.zip"
RAW = [
    "8b9090",
    "9d7754",
    "506762",
    "75a599",
    "4c8894",
    "d4dede",
    "805941",
    "507c48",
    "ab6542",
    "345680",
    "51413b",
    "ae7049",
    "849a9f",
    "74a990",
    "d5b765",
    "547577",
]


def cells(field):
    """去掉斜切边缘的孤立微粒，并验证去除基座后主体仍连在一起。"""
    labels, groups = components(field.data)
    if not groups or (len(groups) > 1 and groups[1][0] > 48):
        raise ValueError(("地标有悬空构件", field.name, groups[:5]))
    field.data[labels != groups[0][1]] = 0
    if len(components(field.data[:, round(Q * field.cutoff) :, :])[1]) != 1:
        raise ValueError(("地标主体不连通", field.name))
    nx, ny, nz = (n // Q for n in field.data.shape)
    blocks = field.data.reshape(nx, Q, ny, Q, nz, Q).transpose(0, 2, 4, 1, 3, 5).reshape(nx, ny, nz, Q**3)
    positions = np.argwhere(blocks.any(axis=3))
    coords = positions + np.rint(field.lower + [0.5, 0, 0.5]).astype(int)
    x, y, z = coords.T
    a, b, c, d = SITES[field.name]["xz"]
    if (
        x.min() < a
        or x.max() > c
        or z.min() < b
        or z.max() > d
        or y.min() != 0
        or y.max() >= SITES[field.name]["height"]
        or np.max(abs(coords)) > 127
        or field.data[:, -1, :].any()
    ):
        raise ValueError(("地标越出原址", field.name))
    materials = blocks[tuple(positions.T)]
    families = np.array([0] + [kind for _, kind in COLORS.values()])[materials]
    counts = np.column_stack([(families == k).sum(axis=1) for k in range(1, 15)])
    roles = (counts.argmax(axis=1) + 1).astype("u1")
    addresses = {tuple(point): i for i, point in enumerate(coords)}
    roles[addresses[0, 0, 0]] = 15
    if field.name == "donghuang":
        for center in donghuang.STATIONS:
            for coord in donghuang.rubbing_stones(*center):
                roles[addresses[coord]] = 16
    return np.column_stack((coords.astype("i1").view("u1"), roles, materials))


def export():
    index = {"regions": {}, "raw": RAW, "palette": COLORS}
    out = BytesIO()
    with ZipFile(out, "w") as archive:

        def write(name, data):
            entry = ZipInfo(name, (2026, 12, 12, 0, 0, 0))
            archive.writestr(entry, data, compress_type=ZIP_DEFLATED, compresslevel=9)

        for key, site in SITES.items():
            field = import_module("." + key, __package__).make()
            rows = cells(field)
            write(key + ".cells", rows.tobytes())
            engraving = pattern(key)
            if engraving:
                write(key + ".engraving", engraving)
            index["regions"][key] = dict(name=site["name"], origin=site["origin"], site=site["xz"], count=len(rows))
            print(site["name"], len(rows), "格", flush=True)
        write("index.json", json.dumps(index, ensure_ascii=False, indent=1))
    return out.getvalue()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    result = export()
    if args.check:
        with ZipFile(OUTPUT) as expected, ZipFile(BytesIO(result)) as actual:
            if expected.namelist() != actual.namelist():
                raise SystemExit("地标蓝图目录有变化")
            for name in expected.namelist():
                if expected.read(name) != actual.read(name):
                    raise SystemExit("地标蓝图有变化：" + name)
    else:
        OUTPUT.write_bytes(result)
