"""每件的坐标都在 16 像素方格内。面材由库存决定，图纸只指定朝向。"""

from dataclasses import dataclass


@dataclass(frozen=True)
class Shape:
    name: str
    boxes: tuple

    def __post_init__(self):
        if not self.boxes or any(not 0 <= b[i] < b[i+3] <= 16 for b in self.boxes for i in range(3)):
            raise ValueError(("建材体积越界", self.name))


def box(x, y, z, right, top, back, surface="face"):
    return x, y, z, right, top, back, surface


def upright(boxes):
    """横材绕 Z 轴立起；游戏里的其余转向都由方块的 facing 承担。"""
    return tuple((16-top, x, z, 16-y, right, back, surface)
                 for x, y, z, right, top, back, surface in boxes)


def slope(levels, eave=False):
    """瓦垄沿 Z 跑，檐口朝 +Z。两排瓦咬合，共升一格。"""
    pieces = []
    for row, top in enumerate(levels):
        z = row * 8
        pieces.extend((
            box(0, max(0, top-6), z, 16, top-3, z+8, "edge"),
            box(0, top-3, z, 16, top, z+8),
        ))
        if top < 16:
            pieces.append(box(7, top, z, 10, top+1, z+8))
    if eave:
        pieces.extend((box(0, 0, 4, 16, 4, 12, "back"),
                       box(0, min(levels)-6, 12, 16, min(levels)-4, 16, "back")))
    return tuple(pieces)


def firewood():
    parts = []
    for x, y in ((2, 0), (8, 0), (5, 5)):
        parts.extend((
            box(x, y, 1, x+5, y+5, 15),
            box(x, y, 0, x+5, y+5, 1, "wood_end"),
            box(x, y, 15, x+5, y+5, 16, "wood_end"),
        ))
    return tuple(parts)


BEAM = (box(0, 5, 5, 16, 11, 11),)
RIDGE = (
    box(0, 0, 5, 16, 5, 11, "back"), box(0, 4, 0, 16, 7, 16, "back"),
    box(0, 7, 0, 16, 9, 16), box(0, 9, 3, 16, 11, 13, "edge"),
    box(0, 11, 5, 16, 14, 11),
)
SHAPES = {
    "beam": Shape("横梁", BEAM),
    "post": Shape("立柱", upright(BEAM)),
    "through": Shape("穿枋柱", (
        box(5, 0, 5, 11, 16, 11), box(0, 5, 5, 5, 11, 11), box(11, 5, 5, 16, 11, 11),
        box(4, 3, 4, 12, 5, 12, "edge"),
    )),
    "foot": Shape("柱脚", (
        box(1, 0, 1, 15, 3, 15, "plinth"), box(2, 3, 2, 14, 5, 14, "rim"),
        box(4, 5, 4, 12, 7, 12, "edge"), box(5, 7, 5, 11, 16, 11),
    )),
    "joint": Shape("柱头", (
        box(5, 0, 5, 11, 6, 11), box(3, 3, 3, 13, 6, 13, "edge"),
        box(0, 5, 5, 16, 11, 11), box(5, 5, 0, 11, 11, 5), box(5, 5, 11, 11, 11, 16),
        box(2, 11, 3, 14, 14, 13, "edge"), box(4, 14, 0, 12, 16, 16),
    )),
    "purlin": Shape("承檩", (box(0, 11, 10, 16, 16, 16), box(0, 13, 9, 16, 15, 10, "edge"))),
    "lintel": Shape("吊枋", (
        *BEAM, box(5, 1, 5, 11, 5, 11, "edge"), box(4, 0, 4, 12, 2, 12),
    )),
    "rail": Shape("栏片", (
        box(0, 0, 6, 2, 14, 10), box(14, 0, 6, 16, 14, 10),
        box(2, 3, 7, 14, 5, 9), box(2, 10, 7, 14, 12, 9), box(0, 12, 6, 16, 14, 10, "edge"),
    )),
    "lattice": Shape("直棂窗", (
        box(0, 0, 6, 16, 2, 10), box(0, 14, 6, 16, 16, 10),
        *(box(x, 2, 7, x+2, 14, 9, "edge") for x in (1, 7, 13)),
    )),
    "panel": Shape("护墙板", (
        box(0, 0, 6, 16, 2, 10), box(0, 14, 6, 16, 16, 10), box(0, 2, 7, 16, 14, 9, "back"),
        *(box(x, 2, 6, x+7, 14, 10) for x in (0, 8)),
    )),
    "deck": Shape("承重铺板", (
        box(0, 0, 5, 16, 6, 11, "back"), box(5, 6, 0, 11, 12, 16, "back"),
        box(0, 11, 0, 16, 13, 16, "edge"), box(0, 13, 0, 16, 16, 16),
    )),
    "base": Shape("石座地板", (
        box(0, 0, 0, 16, 9, 16, "dressed"), box(0, 9, 0, 16, 13, 16, "pave_edge"),
        box(0, 13, 0, 16, 16, 16),
    )),
    "half": Shape("半板", (box(0, 0, 0, 16, 8, 16),)),
    "stair": Shape("台阶", (box(0, 0, 0, 16, 8, 16), box(0, 8, 0, 16, 16, 8))),
    "coping": Shape("压顶", (box(1, 0, 1, 15, 5, 15), box(0, 5, 0, 16, 8, 16, "edge"))),
    "upper": Shape("上坡瓦", (*slope((16, 12)), box(0, 0, 8, 16, 6, 12, "back"))),
    "lower": Shape("下坡瓦", slope((9, 5))),
    "eave": Shape("滴水檐", slope((8, 7), True)),
    "wing": Shape("翘檐", (*slope((9, 12), True), box(0, 12, 13, 16, 14, 16), box(6, 14, 13, 10, 15, 16))),
    # 两片正交檐口在东南角交接；戗脊只抬高最外角，不把整块瓦抬离邻边。
    "hip": Shape("戗脊角瓦", (
        box(0, 0, 0, 12, 5, 12, "back"), box(0, 4, 0, 16, 7, 16),
        box(0, 7, 0, 8, 8, 8), box(8, 7, 8, 16, 10, 16),
        box(1, 8, 1, 7, 10, 7, "edge"), box(5, 7, 5, 11, 12, 11, "edge"),
        box(9, 10, 9, 14, 14, 14), box(12, 13, 12, 16, 16, 16, "bronze_pat"),
    )),
    "ridge": Shape("正脊", (*RIDGE, box(0, 14, 6, 16, 15, 10))),
    "end": Shape("脊头", (
        *RIDGE, box(0, 14, 6, 9, 15, 10), box(8, 11, 4, 16, 15, 12, "edge"),
        box(11, 15, 6, 15, 16, 10, "bronze_pat"),
    )),
    "crown": Shape("攒尖顶饰", (
        box(2, 0, 2, 14, 2, 14, "edge"), box(4, 2, 4, 12, 4, 12), box(5, 4, 5, 11, 8, 11),
        box(6, 8, 6, 10, 10, 10, "edge"), box(5, 10, 5, 11, 11, 11), box(7, 11, 7, 9, 16, 9, "bronze_pat"),
    )),
    "bench": Shape("条凳", (
        box(1, 0, 6, 4, 5, 10, "back"), box(12, 0, 6, 15, 5, 10, "back"), box(0, 5, 4, 16, 8, 12),
    )),
    "table": Shape("小案", (
        *(box(x, 0, z, x+2, 10, z+2, "back") for x in (2, 12) for z in (2, 12)),
        box(1, 9, 1, 15, 11, 15, "edge"), box(0, 11, 0, 16, 13, 16),
    )),
    "lamp": Shape("吊灯", (
        box(7, 11, 7, 9, 16, 9, "back"), box(4, 10, 4, 12, 12, 12, "back"), box(5, 4, 5, 11, 10, 11, "warm"),
        *(box(x, 4, z, x+1, 10, z+1, "edge") for x in (4, 11) for z in (4, 11)),
        box(4, 2, 4, 12, 4, 12, "back"), box(7, 0, 7, 9, 2, 9),
    )),
    "board": Shape("画板", (
        box(0, 0, 6, 16, 2, 10, "back"), box(0, 14, 6, 16, 16, 10, "back"),
        box(0, 2, 7, 16, 14, 9, "print"),
    )),
    "logs": Shape("柴捆", firewood()),
    "stove": Shape("炭炉", (
        box(0, 0, 0, 16, 2, 16, "slate"), box(1, 2, 2, 15, 4, 14, "black_brick"),
        box(3, 4, 3, 13, 6, 13, "ember"), box(1, 2, 7, 2, 16, 9, "iron"), box(14, 2, 7, 15, 16, 9, "iron"),
        box(1, 15, 7, 15, 16, 9, "iron"), box(7, 12, 7, 9, 16, 9, "iron"), box(4, 7, 4, 12, 11, 12, "back"),
        box(3, 10, 3, 13, 11, 13, "iron"), box(5, 11, 5, 11, 12, 11, "back"), box(7, 12, 7, 9, 13, 9, "edge"),
    )),
}
