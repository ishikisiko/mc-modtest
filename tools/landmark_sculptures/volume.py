"""整件雕塑只维护一张体素场；方块分界仅在统计与交付时使用。"""

from pathlib import Path
import json
import math

import numpy as np
from scipy import ndimage
from scipy.interpolate import PchipInterpolator, CubicSpline

SITES = json.loads(Path(__file__).with_name("sites.json").read_text(encoding="utf-8"))
Q = 4
pi = math.pi
tau = 2 * pi

# 纹理族和主色。着色使用整件雕塑的空间坐标；材料索引不携带块内 UV。
COLORS = {}


def family(kind, **items):
    for key, value in items.items():
        COLORS[key] = [value, kind]


family(
    1,
    rock="617179",
    basal="374756",
    floor="819394",
    facing="aebbb2",
    frost="c1d5da",
    sand="d3aa75",
    ochre="b37c4f",
    chalk="ebcf98",
    volcanic="3e3845",
    clinker="574245",
    shale="505665",
    darkrock="35343b",
    pathed="959788",
    mossrock="637761",
    earth="544539",
    slab="485a65",
    carving="3d525b",
    bluegrey="5f7988",
    cloudstone="95abb3",
    jadegrey="7f9b9a",
    marbled="d3d7bc",
    white="eee9ce",
    agate="b8c4b6",
    low="293d4c",
    horizon="475e76",
)
family(
    2,
    bronze="91633d",
    relief="bf8646",
    gold="dfab59",
    bright="f6d895",
    brown="644636",
    vieux="846148",
    brass="af895a",
    blackened="55413c",
    ochregold="cd9448",
    rust="854e34",
    coff="76523c",
    pewter="72807c",
    copper="a47550",
    burnish="d88c48",
    nickel="bccac0",
    blade="e1ddbd",
    dusk="856136",
    darkgold="957142",
)
family(
    3,
    salt="2e5e5f",
    sea="397c74",
    green="3b7469",
    tide="21525e",
    indigo="263b52",
    forge="403d42",
    cast="3a363d",
    firecast="684236",
    char="261f2a",
    scoria="382932",
    gunmetal="4d5058",
    shadow="263d44",
    verdigris="618676",
    petrol="346266",
    teal="26565b",
    metalblue="2a4961",
    blueiron="333d50",
    rim="70605b",
    strut="535454",
)
family(
    4,
    turquoise="2c9894",
    malachite="186a6d",
    porcelain="ede2c1",
    celadon="6bc4b1",
    cream="ecdab1",
    blue="327686",
    sky="67afad",
    deepglaze="215f68",
    glaze="489e98",
    bottle="87c4ae",
    pale="b6dcc1",
    reliefjade="448878",
    mint="8fd2c1",
    jade="3a9287",
    nephrite="559683",
    emerald="296e61",
    pearl="eae1bb",
    stonejade="78ab96",
    glacial="608a93",
)
family(
    5,
    lake="207384",
    water="35a2ae",
    shallows="6bc8c3",
    spring="4ba9a3",
    moat="336767",
    azure="204d69",
    still="275579",
    foam="98dfd8",
    current="378d9a",
    pool="4f9281",
)
family(6, snow="e5eff0", neve="cbdde4", ice="acc5d5", claw="ccd7ca", darksnow="93afbf")
family(
    7,
    bark="76513b",
    barkdark="493529",
    sap="a97644",
    ridge="896043",
    trail="5c402e",
    wood="664329",
    rope="9f7445",
    heartwood="845840",
    roots="5a4436",
    fork="684636",
)
family(
    8,
    olivine="90ab4c",
    chartreuse="c4ce60",
    pine="265748",
    shadowleaf="1d5142",
    spruce="246b52",
    leaf="3c8656",
    crown="659e50",
    goldleaf="dda43e",
    lime="d2c956",
    laurel="4c9052",
    vine="387341",
    young="91b756",
    moss="6b883a",
    olive="798c39",
    yellow="efbe53",
    clover="a8bd57",
    fern="6ca458",
    cypress="275740",
    deepfern="397049",
    blossom="f6d673",
)
family(
    9,
    coal="842f1c",
    ember="d95723",
    hot="fa8928",
    fire="ffbc4d",
    warm="ffdd89",
    cinnabar="ae4228",
    red="ce512e",
    wick="f6a837",
    sun="ffe2a0",
    honey="ffcd61",
    lumen="9febd3",
    aqua="55d7cd",
    sunset="ffb267",
    ruby="ba3d28",
)
family(
    10,
    heaven="22447a",
    space="152c55",
    moon="4269a2",
    orbit="446b98",
    stars="f2d899",
    night="151f3f",
    stardust="687ead",
)
family(
    12,
    loess="ad6240",
    redrock="ab5336",
    sandstone="c37c4f",
    jasper="d99059",
    strata="854831",
    ashrock="8b7d6b",
    redstone="97462f",
)
family(
    13,
    silver="b7cfce",
    steel="729697",
    coldsteel="537b80",
    bladecore="3b5964",
    iron="243d4c",
    steelside="8fb4b2",
    frostedge="e3ebd9",
    glint="b4cbc6",
)
family(
    14,
    palejade="b2d7b3",
    bigjade="70b698",
    lightjade="8fc8a4",
    cloudjade="73b292",
    ridgejade="437c67",
    peakjade="38785e",
    basejade="275a4c",
    oldjade="1d5148",
    milkjade="cbe6c4",
    dragonjade="447e65",
)
family(
    11,
    recess="1c2429",
    hollow="201f25",
    dark="26343e",
    throat="342429",
    ash="553531",
    silk="a23927",
    binding="d36030",
    seam="423532",
    redsilk="ba3829",
    mask="101e28",
)

NAMES = ["air", *COLORS]
MAT = {name: i for i, name in enumerate(NAMES)}
assert len(MAT) < 256


def profile(axis, points):
    """按剖线采样，保留控制点处的极值。"""
    xx, values = zip(*points)
    return PchipInterpolator(xx, values)(np.clip(axis, xx[0], xx[-1])).astype(np.float32)


def lerp(axis, points):
    xs, values = zip(*points)
    return np.interp(axis, xs, values).astype(np.float32)


def waves(x, y, z):
    return (
        0.46 * np.sin(x * 1.13 + y * 0.54 + z * 0.32)
        + 0.31 * np.sin(z * 1.32 - x * 0.34 + y * 0.97)
        + 0.19 * np.cos(x * 0.86 - y * 0.83 - z * 1.05)
        + 0.10 * np.sin(x * 3.11 - y * 0.25 + z * 1.99)
    )


def radial(x, z, power=2):
    if power == 2:
        return np.hypot(x, z)
    return (abs(x) ** power + abs(z) ** power) ** (1 / power)


def folded(theta, count):
    return (theta + pi / count) % (tau / count) - pi / count


def band(t, minimum, maximum):
    return (t >= minimum) & (t <= maximum)


class Field:
    def __init__(self, name, height, margin=2):
        self.name = name
        a, b, c, d = SITES[name]["xz"]
        self.lower = np.array([a - 0.5 - margin, 0.0, b - 0.5 - margin], np.float32)
        self.upper = np.array([c + 0.5 + margin, float(height), d + 0.5 + margin], np.float32)
        shape = ((self.upper - self.lower) * Q).astype(int)
        self.data = np.zeros(shape, dtype=np.uint8)
        self.axes = [(np.arange(n, dtype=np.float32) + 0.5) / Q + origin for n, origin in zip(shape, self.lower)]
        self.cutoff = None

    def block(self, x0, y0, z0, x1, y1, z1):
        result = []
        for axis, L, H in zip(self.axes, (x0, y0, z0), (x1, y1, z1)):
            result.append(slice(int(np.searchsorted(axis, L)), int(np.searchsorted(axis, H, side="right"))))
        x, y, z = [axis[part] for axis, part in zip(self.axes, result)]
        return self.data[tuple(result)], x[:, None, None], y[None, :, None], z[None, None, :]

    def disk(self, y0, y1, rx, rz, mat, style=2, cx=0, cz=0):
        a, x, y, z = self.block(cx - rx, y0, cz - rz, cx + rx, y1, cz + rz)
        r = radial((x - cx) / rx, (z - cz) / rz, style)
        paint(a, r <= 1, mat)
        return a, x, y, z, r

    def box(self, center, size, mat, chamfer=0):
        center = np.array(center)
        radii = np.array(size) * 0.5
        a, x, y, z = self.block(*(center - radii), *(center + radii))
        if not chamfer:
            a[:] = MAT[mat]
            return
        u = abs(x - center[0]) - radii[0]
        v = abs(y - center[1]) - radii[1]
        w = abs(z - center[2]) - radii[2]
        paint(a, (u + v < -chamfer) & (v + w < -chamfer) & (u + w < -chamfer), mat)

    def oval(self, center, size, mat, power=2, clip=None):
        center = np.asarray(center, dtype=np.float32)
        size = np.asarray(size, dtype=np.float32)
        a, x, y, z = self.block(*(center - size), *(center + size))
        mask = (
            abs((x - center[0]) / size[0]) ** power
            + abs((y - center[1]) / size[1]) ** power
            + abs((z - center[2]) / size[2]) ** power
            <= 1
        )
        if clip:
            mask &= clip(x, y, z)
        paint(a, mask, mat)

    def sweep(self, rows, mat, scale=(1, 1, 1), smooth=True, restrict=None):
        """沿空间曲线扫过连续变径的椭圆截面。各行给出 x,y,z 及半径。"""
        pts = np.asarray(rows, dtype=np.float32)
        if smooth and len(pts) > 2:
            length = np.cumsum([0.0, *np.maximum(0.01, np.linalg.norm(np.diff(pts[:, :3], axis=0), axis=1))])
            count = max(len(pts) * 2, math.ceil(length[-1] * 1.65))
            pts = CubicSpline(length, pts, axis=0, bc_type="natural")(np.linspace(0, length[-1], count + 1)).astype(
                np.float32
            )
            pts[:, 3] = np.clip(pts[:, 3], min(r[-1] for r in rows), max(r[-1] for r in rows))
        factor = np.array(scale, dtype=np.float32)
        for p, q in zip(pts, pts[1:]):
            pad = factor * max(p[3], q[3])
            a, x, y, z = self.block(*(np.minimum(p[:3], q[:3]) - pad), *(np.maximum(p[:3], q[:3]) + pad))
            if not a.size:
                continue
            u, v, w = (x - p[0]) / factor[0], (y - p[1]) / factor[1], (z - p[2]) / factor[2]
            dx, dy, dz = (q[:3] - p[:3]) / factor
            t = np.clip((u * dx + v * dy + w * dz) / max(dx * dx + dy * dy + dz * dz, 0.0001), 0, 1)
            mask = (u - t * dx) ** 2 + (v - t * dy) ** 2 + (w - t * dz) ** 2 <= (p[3] + t * (q[3] - p[3])) ** 2
            if restrict is not None:
                mask &= restrict(x, y, z, a)
            paint(a, mask, mat)

    def steps(self, center_x, front, top_y, width, material, n=None):
        n = n or round(top_y * 2)
        for i in range(n):
            h = top_y * (i + 1) / n
            self.box((center_x, h / 2, front - 0.42 - i * 0.68), (width - 0.16 * i, h, 0.9), material)

    def primary(self, cut_y):
        self.cutoff = cut_y


def paint(volume, mask, mat):
    np.copyto(volume, MAT[mat], where=mask)


def components(data, minimum=0):
    labels, n = ndimage.label(data)
    counts = np.bincount(labels.ravel(), minlength=n + 1)
    return labels, sorted([(int(counts[i]), i) for i in range(1, n + 1) if counts[i] > minimum], reverse=True)
