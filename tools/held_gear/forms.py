"""把定稿的 Blockbench 截面和独立面贴图映射到原有物品坐标。"""
from __future__ import annotations

from base64 import b64decode
from dataclasses import dataclass
from functools import cache
import json
from pathlib import Path

from tools.equipment.geometry import decode_png_rgba, encode_png

SOURCE = Path(__file__).resolve().parents[2] / "equipment/weapons/held"


@dataclass(frozen=True)
class Piece:
    group: str
    name: str
    vertices: dict
    faces: tuple

    @property
    def part(self):
        return self.name.split(" ")[0]


@dataclass(frozen=True)
class Form:
    pieces: tuple[Piece, ...]
    texture: bytes

    def geometry(self, transform, ref):
        """保留作者给每个面画的 UV。三角面只在写入游戏四边形时重复末点。"""
        faces = []
        for piece in self.pieces:
            points = {key: list(transform(piece, *p)) for key, p in piece.vertices.items()}
            for indices, uv in piece.faces:
                faces.append(dict(part=piece.name, group=piece.group, texture=ref,
                                  points=[points[k] for k in indices], uv=uv))
        return faces


@cache
def read(name):
    model = json.loads((SOURCE / (name + ".bbmodel")).read_bytes())
    resolution = model["resolution"]
    w, h = resolution["width"], resolution["height"]
    texture, = model["textures"]
    png = b64decode(texture["source"].split(",")[1], validate=True)
    pieces = []
    groups = {child: group["name"] for group in model["outliner"] for child in group["children"]}
    for element in model["elements"]:
        if element["type"] != "mesh" or any(element["rotation"]):
            raise ValueError(f"{name} 需要在作者坐标中烘焙部件旋转")
        polygons = []
        for face in element["faces"].values():
            ids = list(face["vertices"])
            if len(ids) == 3:
                ids.append(ids[-1])
            if len(ids) != 4 or face["texture"] != 0:
                raise ValueError(f"{name} 的部件必须使用同一贴图上的三角面或四边形")
            uv = tuple((face["uv"][v][0] / w, face["uv"][v][1] / h) for v in ids)
            polygons.append((tuple(ids), uv))
        pieces.append(Piece(groups[element["uuid"]], element["name"], element["vertices"], tuple(polygons)))
    return Form(tuple(pieces), png)


# 每套依次指定刃面、开锋、暗面、金工、镶玉、木和缠布。五境器物直接读原有套系的选色。
ALLOYS = {
    "beast_pattern": "86462f ffe7bb 231721 de9843 48edce 572623 273033",
    "xuantie": "455463 b3c4cc 17202a 968067 76adad 573725 353b46",
    "zhuji_baiqing_lingyun": "77a8a2 e4f9ee 1b424a cbab67 7aebc1 413637 375968",
    "jindan_jinwu": "484651 ffc765 251e30 ce863a ff742c 482b26 782f25",
    "qingfeng": "568483 d8f2e5 1f3942 d4b168 83e6ce 44353a 29484e",
    "lingxiao": "637994 e8f6ff 202e45 c7a463 70d8eb 42282c 6c2940",
    "xuanyue_zhenshan": "48505d aeb5b2 221d24 be894e f8ce73 51312a 7a4534",
    "chilian_lihuo": "a2392b fdb65c 381725 d99245 fff0a1 662c23 7e2726",
    "qingxiao_liuyun": "689ba9 f1f6e6 233d56 bfc2ae 86f5df 573c33 285476",
    "guiyan": "797887 f4ede8 2d293d c78558 fd7266 522e37 43294a",
    "zhenyue": "636c6b d2d2af 2b3539 b6904e f8cb74 3b3031 524039",
    "azure_cloud": "459792 c3f9e6 204c56 e3ae59 88ecd6 3e3a37 2b6570",
}
RAMP = {key: tuple(value.split()) for key, value in json.loads((SOURCE / "pigments.json").read_text()).items()}
# 主材以外，各部件保持独立色阶。枪缨和剑穗保留朱砂原色。
ROLES = {
    "umber": 5, "ash": 5, "black": 2, "blue": 6, "gold": 3, "sun": 4,
    "bone": 1, "cyan": 4, "jade": 4, "steel": 3, "indigo": 6,
}
OVERRIDES = {
    "tide": {"tide": 0}, "moon": {"steel": 3}, "star": {"cobalt": 0, "frost": 1},
    "night": {"blue": 5, "cobalt": 0, "frost": 1}, "soul": {"brass": 0, "black": 5},
    "surge": {"jade": 0, "tide": 0, "cyan": 4}, "ridge": {"red": 6, "umber": 2},
    "sky": {"steel": 0, "blue": 2}, "claw": {"steel": 0}, "fist": {"indigo": 4},
    "jade": {"celadon": 0, "jade": 2}, "yue": {"brass": 0},
}


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


@cache
def painted(name, colors):
    form = read(name)
    if not colors:
        return form.texture
    palette = [tuple(bytes.fromhex(s)) for s in colors]
    _, edge, dark, trim, gem, _, _ = palette
    lookup = {}
    for pigment, ramp in RAMP.items():
        if pigment in ("red", "cinnabar") and name != "ridge":
            continue
        role = OVERRIDES.get(name, {}).get(pigment, ROLES.get(pigment, 0))
        base = palette[role]
        shadow = mix(dark, (4, 8, 16), .52)
        light = edge if role == 0 else mix(base, (255, 252, 227), .83)
        if role == 3:
            light = mix(trim, (255, 245, 199), .85)
        if role == 4:
            light = mix(gem, (231, 255, 255), .8)
        stops = (shadow, mix(shadow, base, .36), mix(shadow, base, .69), base,
                 mix(base, light, .47), light, mix(light, (255, 255, 247), .83))
        for color, target in zip(ramp, stops, strict=True):
            lookup[bytes.fromhex(color + "ff")] = (*target, 255)
    width, height, pixels = decode_png_rgba(form.texture)
    result = []
    for i in range(0, len(pixels), width * 4):
        row = []
        for j in range(i, i + width * 4, 4):
            rgba = pixels[j:j+4]
            row.append(lookup.get(rgba, tuple(rgba)))
        result.append(row)
    return encode_png(result)


def tint(suite):
    if suite in ALLOYS:
        return tuple(ALLOYS[suite].split())
    from tools.immortal_implements.designs import DESIGNS
    return DESIGNS[suite].colors


def interpolate(value, stations):
    """分段配准尾端、虎口、吞口和尖端；薄片与握点各自独立。"""
    for (a, low), (b, high) in zip(stations, stations[1:]):
        if value <= b:
            return low + (high - low) * (value - a) / (b - a)
    a, low = stations[-1]
    return low + value - a


def item_point(x, y, z):
    return 8 - z, y, 8 + x


def grip_section(piece, x, z):
    # 榫眼、握柄和压环同心，各保留真实的间隙。
    width = {"贯通方柄": 1, "缠带": 1.125, "压环": 1.25, "底线": 1.375,
             "固定楔": 1.125, "木楔": 1.125}.get(piece.part)
    if width is not None:
        scale = width * .5 / max(abs(x), abs(z))
        return x * scale, z * scale
    return x * .75, z * .75
