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


def rafters(top):
    return tuple(box(x, max(0, top-2*i-4), 4*i, x+2, top-2*i, 4*i+4)
                 for x in (3, 11) for i in range(4))


def rolled(levels, *, drip=False, rib=False, hip=0):
    """筒瓦每格两垄。檐下的垫板和脊头另铺，坡片始终在本格内。"""
    step = 16 // len(levels)
    parts = []
    for i, height in enumerate(levels):
        z = step*i
        parts.append(box(0, 0, z, 16, height, z+step, "channel"))
        for x in (2, 10):
            parts.append(box(x, height, z, x+4, height+2, z+step, "roll"))
        if rib or hip:
            center = 8 if rib else 8 + hip * (8*i-4)
            parts.append(box(center-4, height, z, center+4, height+2, z+step, "ridge_bed"))
            parts.append(box(center-3, height+2, z, center+3, height+4, z+step, "ridge_cap"))
    if drip:
        lip = levels[-1]
        parts.append(box(0, lip-5, 12, 16, lip-2, 16, "back"))
        for x in (2, 10):
            parts.append(box(x-1, lip-3, 14, x+5, lip+1, 16, "edge"))
            parts.append(box(x, lip-2, 15, x+4, lip+2, 16))
    return tuple(parts)


def snow_cover(shape):
    """薄雪盖过筒瓦，露出瓦当和高于雪面的脊线。"""
    parts = []
    for x, y, z, X, top, Z, role in shape.boxes:
        if role == "channel":
            parts.append(box(x, y, z, X, top, Z))
            parts.append(box(x, top, z, X, top+2, Z, "snow"))
        elif role == "ridge_cap":
            parts.append(box(x, y, z, X, top, Z, "snow"))
        elif role not in ("roll", "ridge_bed"):
            parts.append(box(x, y, z, X, top, Z, role))
    return Shape("覆雪" + shape.name, tuple(parts))


def firewood():
    parts = []
    for x, y in ((2, 0), (8, 0), (5, 5)):
        parts.extend((
            box(x, y, 1, x+5, y+5, 15),
            box(x, y, 0, x+5, y+5, 1, "wood_end"),
            box(x, y, 15, x+5, y+5, 16, "wood_end"),
        ))
    return tuple(parts)


def inlaid_slope(bottom):
    """斜肩旁的整砖，缺角处续上同宽的铜线。两面均能接上斜石。"""
    parts = []
    for x in (0, 4, 8, 12):
        y = x if bottom else 16-x
        if x:
            parts.append(box(x, 0 if bottom else y, 0, x+4, y if bottom else 16, 16, "edge"))
        parts.append(box(x, y if bottom else 0, 0, x+4, 16 if bottom else y, 16))
    return tuple(parts)


def rope_quarter(x, y, z):
    """斜拉索错开穿越 X、Z 格面的高度，每两格高度重复一节。"""
    return tuple(box(max(0, x-i-2), y+i*2, max(0, z+i-1),
                     min(16, x-i+1), y+i*2+2, min(16, z+i+2))
                 for i in range(4))


BEAM = (box(0, 5, 5, 16, 11, 11),)
LOW_DESK = (
    *(box(x, 0, z, x+2, 5, z+2, "back") for x in (1, 13) for z in (3, 11)),
    box(1, 4, 3, 15, 5, 13, "edge"), box(0, 5, 3, 16, 6, 13, "old_copper"),
    box(0, 6, 2, 16, 8, 14),
)
PAPER_LIGHT = (
    box(0, 0, 5, 2, 16, 12), box(14, 0, 5, 16, 16, 12),
    box(2, 0, 7, 14, 16, 9, "paper"), box(7, 0, 6, 9, 16, 11, "back"),
)
BEVEL = ((16, 0, 6), (13, 6, 10), (10, 10, 13), (6, 13, 16))
NET = (
    *(box(x, 0, 7, x+1, 16, 8) for x in (1, 6, 11, 15)),
    *(box(0, y, 7, 16, y+1, 8) for y in (0, 5, 10, 15)),
)
LEDGE = (
    box(0, 0, 0, 16, 3, 16, "edge"), box(0, 3, 0, 16, 5, 16),
    box(0, 5, 0, 16, 7, 16, "back"), box(1, 7, 1, 15, 8, 15),
)
MITRE = tuple(box(0, b, z, x, e, end, role) for x, z, end in BEVEL
              for b, e, role in ((0, 3, "edge"), (3, 5, "face"), (5, 7, "back")))
# 轮毂在左下角。立放时对面由朝向翻转，平放只需要这一扇。
WHEEL = (
    box(0, 0, 0, 3, 3, 13, "back"), box(0, 0, 7, 13, 1, 9), box(0, 0, 7, 1, 13, 9),
    *(box(i, i, 7, i+2, i+2, 9) for i in range(2, 11)),
    *(box(a, b, 6, c, d, 10, "edge") for a, b, c, d in
      ((0, 13, 6, 16), (6, 11, 9, 15), (9, 9, 12, 13), (11, 6, 15, 10), (13, 0, 16, 6))),
)
RIDGE = (
    box(0, 0, 5, 16, 5, 11, "back"), box(0, 4, 0, 16, 7, 16, "back"),
    box(0, 7, 0, 16, 9, 16), box(0, 9, 3, 16, 11, 13, "edge"),
    box(0, 11, 5, 16, 14, 11),
)
SHAPES = {
    "beam": Shape("横梁", BEAM),
    "frieze": Shape("贴铜枋", (
        box(0, 0, 0, 16, 5, 16, "back"), box(0, 5, 0, 16, 10, 16, "old_copper"),
        box(0, 10, 0, 16, 16, 16, "back"),
    )),
    "post": Shape("立柱", upright(BEAM)),
    "pier": Shape("大柱", (box(3, 0, 3, 13, 16, 13),)),
    "plinth": Shape("大柱础", (
        box(0, 0, 0, 16, 5, 16, "plinth"), box(1, 5, 1, 15, 9, 15, "rim"),
        box(2, 9, 2, 14, 11, 14, "back"), box(3, 11, 3, 13, 16, 13),
    )),
    "corbel": Shape("栌斗", (
        box(3, 0, 3, 13, 6, 13), box(2, 5, 2, 14, 8, 14, "back"),
        box(0, 8, 3, 16, 12, 13), box(3, 12, 0, 13, 16, 16, "back"),
        box(1, 10, 1, 4, 15, 4, "edge"), box(12, 10, 1, 15, 15, 4, "edge"),
        box(1, 10, 12, 4, 15, 15, "edge"), box(12, 10, 12, 15, 15, 15, "edge"),
    )),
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
    "rafter_upper": Shape("上坡椽", rafters(16)),
    "rafter_lower": Shape("下坡椽", rafters(8)),
    "brace": Shape("斜撑", tuple(box(2*i, 5+2*i, 6, 2*i+2, min(16, 10+2*i), 10) for i in range(6))),
    "lintel": Shape("吊枋", (
        *BEAM, box(5, 1, 5, 11, 5, 11, "edge"), box(4, 0, 4, 12, 2, 12),
    )),
    "rail": Shape("栏片", (
        box(0, 0, 6, 2, 14, 10), box(14, 0, 6, 16, 14, 10),
        box(2, 3, 7, 14, 5, 9), box(2, 10, 7, 14, 12, 9), box(0, 12, 6, 16, 14, 10, "edge"),
    )),
    "stair_rail": Shape("梯栏", (
        box(14, 0, 2, 16, 14, 4),
        *(box(14, max(0, 12-2*i), 2*i, 16, 16-2*i, 2*i+2, "edge") for i in range(8)),
    )),
    "lattice": Shape("直棂窗", (
        box(0, 0, 6, 16, 2, 10), box(0, 14, 6, 16, 16, 10),
        *(box(x, 2, 7, x+2, 14, 9, "edge") for x in (1, 7, 13)),
    )),
    "panel": Shape("护墙板", (
        box(0, 0, 6, 16, 2, 10), box(0, 14, 6, 16, 16, 10), box(0, 2, 7, 16, 14, 9, "back"),
        *(box(x, 2, 6, x+7, 14, 10) for x in (0, 8)),
    )),
    "framed": Shape("夹壁", (
        box(0, 0, 5, 16, 3, 11, "edge"), box(0, 13, 5, 16, 16, 11, "edge"),
        box(0, 3, 6, 16, 13, 10), box(0, 3, 5, 1, 13, 11, "back"),
    )),
    "stud": Shape("立枋墙", (
        box(0, 0, 3, 16, 16, 13), box(5, 0, 2, 11, 16, 14, "edge"),
    )),
    "infill": Shape("墙心", (box(0, 0, 3, 16, 16, 13),)),
    "header": Shape("额枋墙", (
        box(0, 0, 3, 16, 10, 13), box(0, 10, 2, 16, 16, 14, "edge"),
    )),
    "corner": Shape("抱角柱", (
        box(3, 0, 0, 13, 16, 4), box(0, 0, 3, 4, 16, 13),
        box(3, 0, 3, 13, 16, 13, "edge"), box(5, 0, 5, 14, 16, 14, "back"),
    )),
    "shutter": Shape("隔扇窗", (
        box(0, 0, 5, 16, 2, 11, "edge"), box(0, 14, 5, 16, 16, 11, "edge"),
        box(0, 2, 7, 16, 14, 9, "paper"),
        *(box(x, 2, 6, x+1, 14, 10, "edge") for x in (0, 5, 10, 15)),
    )),
    "casement": Shape("横披窗", (
        box(0, 0, 5, 16, 2, 11, "edge"), box(0, 14, 5, 16, 16, 11, "edge"),
        box(0, 2, 7, 16, 14, 9, "paper"), box(0, 2, 6, 1, 14, 10, "edge"),
    )),
    "sash_foot": Shape("下槛窗", (
        *PAPER_LIGHT, box(0, 0, 1, 16, 3, 15, "plinth"), box(0, 3, 3, 16, 5, 13, "edge"),
    )),
    "sash": Shape("竖棂窗", (*PAPER_LIGHT, box(2, 7, 6, 14, 9, 11))),
    "sash_top": Shape("上槛窗", (
        *PAPER_LIGHT, box(0, 12, 4, 16, 16, 13), box(2, 10, 5, 14, 12, 12, "edge"),
    )),
    "crosslight": Shape("横棂琉璃窗", (
        box(0, 0, 7, 16, 16, 9, "reef_glass"), box(0, 0, 5, 16, 2, 11, "back"),
        box(0, 14, 5, 16, 16, 11, "back"), box(0, 2, 6, 2, 14, 10),
        box(2, 7, 6, 16, 9, 10),
    )),
    "glazed": Shape("长扇琉璃窗", (
        box(0, 0, 7, 16, 16, 9, "reef_glass"),
        box(0, 0, 5, 2, 16, 11), box(14, 0, 5, 16, 16, 11),
        box(2, 0, 6, 14, 1, 10, "back"), box(2, 15, 6, 14, 16, 10, "back"),
    )),
    "jade_lancet": Shape("玉窗", (
        box(0, 0, 0, 3, 16, 16), box(13, 0, 0, 16, 16, 16),
        box(3, 0, 6, 13, 16, 8, "reef_glass"),
        box(3, 0, 8, 4, 16, 12, "teal_tile"), box(12, 0, 8, 13, 16, 12, "teal_tile"),
        box(3, 0, 8, 13, 2, 14, "back"), box(7, 2, 8, 9, 16, 10, "teal_tile"),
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
    "rake": Shape("斜肩", tuple(box(x, 0, 0, x+4, 16-x, 16) for x in (0, 4, 8, 12))),
    "under_rake": Shape("倒斜肩", tuple(box(x, x, 0, x+4, 16, 16) for x in (0, 4, 8, 12))),
    "rake_high": Shape("缓坡上沿", tuple(box(x, 0, 0, x+4, 16-x//2, 16) for x in (0, 4, 8, 12))),
    "rake_low": Shape("缓坡下沿", tuple(box(x, 0, 0, x+4, 8-x//2, 16) for x in (0, 4, 8, 12))),
    "under_high": Shape("倒坡上沿", tuple(box(x, 8+x//2, 0, x+4, 16, 16) for x in (0, 4, 8, 12))),
    "under_low": Shape("倒坡下沿", tuple(box(x, x//2, 0, x+4, 16, 16) for x in (0, 4, 8, 12))),
    "rake_inlay": Shape("上嵌铜线", inlaid_slope(False)),
    "under_inlay": Shape("下嵌铜线", inlaid_slope(True)),
    "inlay": Shape("嵌铜竖带", (
        box(0, 0, 0, 16, 16, 14), box(0, 0, 14, 3, 16, 16), box(13, 0, 14, 16, 16, 16),
        box(3, 0, 14, 13, 16, 16, "edge"),
    )),
    "stair": Shape("台阶", (box(0, 0, 0, 16, 8, 16), box(0, 8, 0, 16, 16, 8))),
    "inverted": Shape("倒台阶", (box(0, 8, 0, 16, 16, 16), box(0, 0, 8, 16, 8, 16))),
    "coping": Shape("压顶", (box(1, 0, 1, 15, 5, 15), box(0, 5, 0, 16, 8, 16, "edge"))),
    "ledge": Shape("下叠涩", LEDGE),
    "high_ledge": Shape("上叠涩", tuple((a, b+8, c, d, e+8, g, role) for a, b, c, d, e, g, role in LEDGE)),
    "mitre": Shape("削角下叠涩", MITRE),
    "high_mitre": Shape("削角上叠涩", tuple((a, b+8, c, d, e+8, g, role) for a, b, c, d, e, g, role in MITRE)),
    "niche": Shape("小龛", (
        box(0, 0, 0, 16, 16, 10), box(0, 0, 10, 4, 16, 16), box(12, 0, 10, 16, 16, 16),
        box(4, 12, 10, 12, 16, 16), box(4, 0, 10, 12, 12, 12, "edge"),
        box(5, 0, 12, 11, 11, 14, "lotus_oxide"),
    )),
    "spindle": Shape("相轮", (
        box(6, 0, 6, 10, 16, 10), box(2, 0, 2, 14, 3, 14, "edge"),
        box(2, 5, 2, 14, 7, 14), box(3, 10, 3, 13, 12, 13), box(4, 14, 4, 12, 16, 12),
    )),
    "pedestal": Shape("束腰台座", (
        box(0, 0, 0, 16, 4, 16, "back"), box(0, 4, 2, 16, 11, 14),
        box(0, 11, 0, 16, 14, 16, "back"), box(0, 14, 2, 16, 16, 14, "brass"),
    )),
    "lotus": Shape("莲座", (
        box(2, 0, 2, 14, 2, 14, "edge"), box(4, 2, 4, 12, 5, 12),
        box(6, 5, 6, 10, 10, 10, "lotus_oxide"),
        box(5, 10, 5, 11, 14, 11, "back"), box(6, 14, 6, 10, 16, 10),
        *(box(x, 4, z, x+3, 8, z+3, "back") for x in (2, 6, 11) for z in (2, 11)),
        box(2, 4, 5, 5, 8, 11, "back"), box(11, 4, 5, 14, 8, 11, "back"),
    )),
    "springer": Shape("起拱石", (
        box(0, 0, 0, 16, 16, 5), box(0, 4, 5, 16, 16, 10),
        box(0, 9, 10, 16, 16, 16), box(0, 0, 5, 16, 4, 7, "edge"),
        box(0, 4, 10, 16, 9, 12, "edge"),
    )),
    "soffit": Shape("拱腹石", (
        box(0, 0, 0, 16, 16, 4), box(0, 4, 4, 16, 16, 9), box(0, 7, 9, 16, 16, 16),
        box(0, 1, 4, 16, 4, 6, "edge"), box(0, 4, 9, 16, 7, 12, "edge"),
    )),
    "keystone": Shape("兽面券石", (
        box(0, 8, 0, 16, 16, 13), box(0, 8, 13, 16, 16, 15, "edge"),
        box(3, 3, 12, 13, 13, 15, "back"), box(5, 3, 14, 11, 9, 16),
        *(box(a, 11, 13, a+3, 15, 16) for a in (2, 11)),
        *(box(a, 9, 15, a+2, 11, 16, "dark_stone") for a in (4, 10)),
        box(7, 5, 15, 9, 7, 16, "dark_stone"),
    )),
    "finial": Shape("莲花望柱", (
        box(0, 0, 6, 16, 7, 10), box(0, 7, 5, 16, 9, 11, "edge"),
        box(5, 0, 5, 11, 11, 11), box(4, 10, 4, 12, 12, 12, "back"),
        box(5, 12, 5, 11, 14, 11, "lotus_carve"), box(6, 14, 6, 10, 16, 10, "lotus_carve"),
    )),
    "parapet": Shape("矮栏", (
        box(0, 0, 6, 16, 7, 10), box(0, 7, 5, 16, 9, 11, "edge"),
        box(3, 2, 5, 13, 6, 6, "back"), box(3, 2, 10, 13, 6, 11, "back"),
    )),
    "balustrade": Shape("平栏", (
        box(0, 0, 5, 16, 3, 11), box(0, 3, 6, 16, 13, 10),
        box(0, 13, 5, 16, 14, 11, "back"), box(0, 14, 4, 16, 16, 12, "edge"),
    )),
    "end_post": Shape("折角望柱", (
        box(2, 0, 2, 14, 3, 14), box(3, 3, 3, 13, 12, 13),
        box(2, 12, 2, 14, 14, 14, "back"), box(1, 14, 1, 15, 16, 15, "edge"),
        box(0, 0, 6, 3, 14, 10), box(6, 0, 0, 10, 14, 3),
        box(0, 14, 4, 1, 16, 12, "edge"), box(4, 14, 0, 12, 16, 1, "edge"),
    )),
    "bevel": Shape("削角石", tuple(box(0, 0, z, x, 16, end) for x, z, end in BEVEL)),
    "bevel_band": Shape("转角腰线", tuple(box(0, bottom, z, x, top, end, surface)
                                       for x, z, end in BEVEL
                                       for bottom, top, surface in ((0, 12, "face"), (12, 15, "edge"), (15, 16, "face")))),
    "cornice": Shape("挑台", (
        box(0, 0, 0, 16, 6, 16, "back"), box(0, 6, 0, 16, 9, 16, "edge"),
        box(0, 9, 0, 16, 16, 16),
    )),
    "band": Shape("腰线石", (
        box(0, 0, 0, 16, 12, 16), box(0, 12, 0, 16, 15, 16, "edge"),
        box(0, 15, 0, 16, 16, 16),
    )),
    "arch": Shape("拱眉", (
        box(0, 6, 0, 16, 16, 16), box(0, 0, 0, 2, 6, 16), box(14, 0, 0, 16, 6, 16),
        box(2, 3, 0, 5, 6, 16), box(11, 3, 0, 14, 6, 16),
        box(6, 6, 15, 10, 11, 16, "edge"), box(0, 12, 15, 16, 15, 16, "edge"),
    )),
    "porthole": Shape("圆灯窗", (
        box(0, 0, 0, 16, 16, 14), box(0, 0, 14, 16, 16, 15),
        box(2, 4, 15, 14, 12, 16, "edge"), box(4, 2, 15, 12, 14, 16, "edge"),
        box(4, 5, 15, 12, 11, 16, "cool"), box(5, 4, 15, 11, 12, 16, "cool"),
        box(7, 4, 15, 8, 12, 16, "edge"), box(4, 7, 15, 12, 8, 16, "edge"),
    )),
    "sill": Shape("窗槛", (
        box(0, 0, 0, 16, 6, 16), box(0, 6, 0, 16, 8, 16, "edge"),
        box(0, 8, 9, 16, 16, 11, "reef_glass"),
    )),
    "pane": Shape("通窗", (
        box(0, 0, 9, 16, 16, 11, "reef_glass"),
        box(0, 0, 8, 2, 16, 12, "back"),
    )),
    "fanlight": Shape("拱窗", (
        box(0, 0, 9, 16, 12, 11, "reef_glass"),
        box(0, 12, 0, 16, 16, 16, "edge"),
        box(0, 0, 8, 2, 12, 13), box(14, 0, 8, 16, 12, 13),
        box(2, 6, 7, 4, 12, 14, "edge"), box(12, 6, 7, 14, 12, 14, "edge"),
        box(4, 9, 7, 12, 12, 14, "edge"),
    )),
    "flute": Shape("脊肋板", (
        box(0, 0, 0, 16, 3, 16, "back"), box(0, 3, 0, 16, 6, 16),
        box(6, 6, 0, 10, 9, 16, "edge"),
    )),
    "post_light": Shape("柱头灯", (
        box(2, 0, 2, 14, 3, 14, "back"), box(4, 3, 4, 12, 12, 12, "cool"),
        *(box(x, 3, z, x+2, 12, z+2) for x in (3, 11) for z in (3, 11)),
        box(2, 12, 2, 14, 14, 14, "edge"), box(5, 14, 5, 11, 16, 11),
    )),
    "upper": Shape("上坡瓦", (*slope((16, 12)), box(0, 0, 8, 16, 6, 12, "back"))),
    "lower": Shape("下坡瓦", slope((9, 5))),
    "eave": Shape("滴水檐", slope((8, 7), True)),
    "drip": Shape("瓦当", rolled((7, 5), drip=True)),
    "rise": Shape("起翘瓦", rolled((10, 11), drip=True)),
    "tip": Shape("檐角瓦", rolled((12, 14), drip=True)),
    "roll_high": Shape("上坡筒瓦", rolled((14, 10))),
    "roll_low": Shape("下坡筒瓦", rolled((6, 2))),
    "roll_steep": Shape("陡坡筒瓦", rolled((14, 10, 6, 2))),
    "rib_high": Shape("上坡垂脊", rolled((12, 9), rib=True)),
    "rib_low": Shape("下坡垂脊", rolled((6, 2), rib=True)),
    "rib_steep": Shape("陡坡垂脊", rolled((12, 9, 6, 2), rib=True)),
    "hip_left": Shape("左戗脊", rolled((12, 10), hip=-1)),
    "hip_right": Shape("右戗脊", rolled((12, 10), hip=1)),
    "wing": Shape("翘檐", (*slope((9, 12), True), box(0, 12, 13, 16, 14, 16), box(6, 14, 13, 10, 15, 16))),
    # 两片正交檐口在东南角交接；戗脊只抬高最外角，不把整块瓦抬离邻边。
    "hip": Shape("戗脊角瓦", (
        box(0, 0, 0, 12, 5, 12, "back"), box(0, 4, 0, 16, 7, 16),
        box(0, 7, 0, 8, 8, 8), box(8, 7, 8, 16, 10, 16),
        box(1, 8, 1, 7, 10, 7, "edge"), box(5, 7, 5, 11, 12, 11, "edge"),
        box(9, 10, 9, 14, 14, 14), box(12, 13, 12, 16, 16, 16, "bronze_pat"),
    )),
    "ridge": Shape("正脊", (*RIDGE, box(0, 14, 6, 16, 15, 10))),
    "mast": Shape("穿柱脊瓦", (*RIDGE, box(5, 7, 5, 11, 16, 11, "back"))),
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
    "low": Shape("矮几", LOW_DESK),
    "reading": Shape("摊卷矮案", (
        *LOW_DESK, box(2, 8, 4, 14, 9, 12, "indigo"),
        box(2, 9, 4, 7, 10, 12, "white"), box(7, 9, 4, 9, 10, 12, "paper"),
        box(9, 9, 4, 14, 10, 12, "white"), box(10, 9, 12, 11, 10, 14, "burgundy"),
        box(5, 10, 6, 6, 11, 10, "inkstone"), box(11, 10, 6, 12, 11, 9, "inkstone"),
    )),
    "pad": Shape("方垫", (
        box(1, 0, 1, 15, 1, 15, "edge"), box(0, 1, 1, 16, 3, 15),
        box(1, 1, 0, 15, 3, 1), box(1, 1, 15, 15, 3, 16), box(1, 3, 1, 15, 4, 15, "paper"),
        box(2, 4, 2, 14, 5, 14),
    )),
    "trestle": Shape("案脚", (
        *(box(x, 0, z, x+3, 12, z+3) for x in (2, 11) for z in (2, 11)),
        box(1, 2, 2, 15, 4, 5, "back"), box(1, 2, 11, 15, 4, 14, "back"),
        box(0, 9, 2, 16, 12, 14, "edge"), box(0, 12, 0, 16, 15, 16),
    )),
    "counter": Shape("案面", (
        box(0, 9, 2, 16, 12, 14, "edge"), box(0, 12, 0, 16, 15, 16),
    )),
    "cabinet": Shape("矮柜", (
        box(0, 0, 1, 16, 2, 15, "back"), box(0, 2, 1, 16, 12, 14),
        box(0, 12, 1, 16, 14, 15, "edge"), box(0, 14, 0, 16, 16, 16),
        *(box(x, 3, 14, x+6, 11, 15) for x in (1, 9)),
        box(6, 7, 15, 10, 9, 16, "brass"),
    )),
    "shelf": Shape("卷柜", (
        box(0, 0, 2, 16, 16, 4, "back"),
        *(box(a, 0, 4, a+2, 16, 15) for a in (0, 14)),
        box(2, 0, 4, 14, 2, 15), box(2, 14, 4, 14, 16, 15),
        box(2, 2, 5, 9, 5, 13, "indigo"), box(2, 5, 5, 9, 7, 13, "paper"),
        box(3, 7, 5, 9, 9, 13, "linen"), box(9, 2, 5, 12, 12, 14, "paper"),
        box(12, 2, 5, 14, 13, 13, "burgundy"), box(9, 9, 14, 12, 10, 15, "edge"),
    )),
    "chair": Shape("靠椅", (
        *(box(a, 0, c, a+2, 7, c+2) for a in (2, 12) for c in (2, 11)),
        box(1, 7, 1, 15, 9, 14), box(2, 9, 1, 14, 14, 3),
        box(1, 14, 1, 15, 16, 4, "edge"),
    )),
    "bolster": Shape("榻头", (
        box(1, 0, 2, 15, 5, 16, "back"), box(1, 0, 0, 15, 10, 2, "edge"),
        box(1, 5, 2, 15, 8, 16), box(3, 8, 3, 13, 11, 8, "linen"),
    )),
    "blanket": Shape("榻尾", (
        box(1, 0, 0, 15, 5, 15, "back"), box(1, 5, 0, 15, 8, 15),
        box(1, 8, 2, 15, 10, 13), box(1, 8, 1, 15, 10, 3, "edge"),
    )),
    "snow_cap": Shape("覆雪墙瓦", (
        box(0, 0, 0, 16, 5, 16, "back"), box(0, 5, 0, 16, 8, 16, "edge"),
        box(0, 8, 0, 16, 11, 9), box(0, 11, 0, 16, 14, 4, "edge"),
        box(0, 11, 4, 16, 13, 10, "snow"), box(0, 8, 10, 16, 10, 14, "snow"),
    )),
    "lamp": Shape("吊灯", (
        box(7, 11, 7, 9, 16, 9, "back"), box(4, 10, 4, 12, 12, 12, "back"), box(5, 4, 5, 11, 10, 11, "warm"),
        *(box(x, 4, z, x+1, 10, z+1, "edge") for x in (4, 11) for z in (4, 11)),
        box(4, 2, 4, 12, 4, 12, "back"), box(7, 0, 7, 9, 2, 9),
    )),
    "lantern": Shape("座灯", (
        box(1, 0, 1, 15, 3, 15, "rim"), box(4, 3, 4, 12, 6, 12, "edge"),
        box(5, 6, 5, 11, 12, 11, "warm"), box(3, 12, 3, 13, 14, 13, "edge"),
        box(5, 14, 5, 11, 16, 11),
    )),
    "shade": Shape("宫灯", (
        box(3, 0, 3, 13, 2, 13, "back"), box(4, 2, 4, 12, 3, 12),
        box(4, 4, 4, 12, 11, 12, "warm"),
        *(box(x, 4, z, x+1, 11, z+1, "lacquer") for x in (3, 12) for z in (3, 12)),
        box(3, 3, 3, 13, 4, 13, "lacquer"), box(3, 11, 3, 13, 12, 13, "lacquer"),
        box(2, 12, 2, 14, 13, 14), box(2, 13, 2, 14, 14, 14, "black_wood"),
        box(4, 14, 4, 12, 15, 12, "edge"), box(6, 15, 6, 10, 16, 10),
    )),
    "board": Shape("画板", (
        box(0, 0, 6, 16, 2, 10, "back"), box(0, 14, 6, 16, 16, 10, "back"),
        box(0, 2, 7, 16, 14, 9, "print"),
    )),
    "tablet": Shape("阴刻字板", (
        box(0, 0, 0, 16, 16, 5), box(0, 0, 5, 16, 16, 7, "print"),
    )),
    "shell": Shape("龟甲", (
        box(0, 0, 0, 16, 5, 16, "edge"), box(0, 5, 0, 16, 10, 16),
        box(0, 10, 1, 16, 12, 15, "back"), box(2, 12, 2, 16, 16, 14),
    )),
    "beast": Shape("螭首", (
        box(3, 4, 0, 13, 12, 6), box(2, 3, 5, 14, 13, 12),
        box(3, 4, 12, 13, 9, 16, "edge"), box(4, 2, 10, 12, 4, 15, "back"),
        box(1, 10, 8, 15, 12, 14, "back"),
        *(box(x, 8, 12, x+2, 10, 13, "black_wood") for x in (3, 11)),
        *(box(x, 12, 4, x+3, 16, 8, "back") for x in (2, 11)),
    )),
    "paw": Shape("兽爪", (
        box(2, 1, 0, 14, 8, 7), box(4, 0, 0, 12, 9, 4, "back"),
        *(box(x, 0, 5, x+3, 5, 11, "edge") for x in (2, 6, 10)),
    )),
    "logs": Shape("柴捆", firewood()),
    "rock": Shape("卧石", (
        box(0, 0, 2, 15, 5, 14), box(2, 5, 3, 12, 9, 13), box(3, 9, 5, 10, 11, 11),
    )),
    "cairn": Shape("垒石", (
        box(0, 0, 0, 16, 4, 16), box(2, 4, 1, 14, 8, 14, "edge"),
        box(3, 8, 4, 13, 11, 13), box(5, 11, 5, 11, 14, 11, "edge"),
    )),
    "dial": Shape("八方座", (
        box(0, 0, 0, 16, 5, 16, "frost_stone"), box(1, 5, 1, 15, 8, 15, "ash_sill"),
        *(box(x, 8, z, x+2, 9, z+2) for x, z in ((2, 2), (7, 1), (12, 2), (13, 7), (12, 12), (7, 13), (2, 12), (1, 7))),
        box(4, 8, 4, 12, 11, 12, "edge"), box(5, 11, 5, 11, 16, 11, "tower_pine"),
    )),
    "bird": Shape("相风乌", (
        box(4, 0, 4, 12, 2, 12), box(7, 2, 7, 9, 9, 9, "edge"), box(4, 8, 6, 12, 12, 10),
        box(10, 11, 6, 14, 15, 10), box(14, 12, 7, 16, 13, 9), box(3, 10, 4, 9, 13, 12),
        box(0, 11, 5, 5, 14, 11),
    )),
    "flag": Shape("挂幡", (
        box(6, 1, 7, 8, 16, 9, "iron"), box(7, 3, 8, 12, 14, 9), box(11, 3, 7, 16, 14, 8),
    )),
    "tail": Shape("幡尾", (
        box(0, 3, 7, 6, 14, 8), box(5, 2, 8, 11, 13, 9), box(10, 1, 7, 16, 12, 8),
    )),
    "canopy": Shape("篷面", (
        box(0, 0, 0, 16, 3, 16), box(0, 3, 0, 1, 4, 16, "edge"),
    )),
    "drape": Shape("斜篷", (
        box(0, 7, 0, 16, 10, 5), box(0, 5, 5, 16, 8, 10),
        box(0, 3, 10, 16, 6, 14), box(0, 1, 14, 16, 4, 16),
        box(0, 10, 0, 1, 11, 5, "edge"), box(0, 8, 5, 1, 9, 10, "edge"),
        box(0, 6, 10, 1, 7, 14, "edge"), box(0, 4, 14, 1, 5, 16, "edge"),
    )),
    "valance": Shape("垂边篷布", (
        box(0, 0, 0, 16, 3, 13), box(0, 0, 13, 16, 3, 16, "edge"),
        box(5, 2, 13, 11, 4, 15, "back"),
    )),
    "vault": Shape("篷顶", (
        box(0, 12, 0, 16, 16, 16), box(1, 9, 0, 3, 12, 16, "edge"),
    )),
    "awning": Shape("弧篷", (
        box(0, 12, 0, 16, 16, 6), box(0, 9, 6, 16, 14, 10), box(0, 5, 10, 16, 11, 13),
        box(0, 0, 12, 16, 6, 15), box(0, 0, 6, 16, 3, 13, "back"),
        box(1, 9, 0, 3, 12, 6, "edge"), box(1, 6, 6, 3, 9, 10, "edge"), box(1, 3, 9, 3, 6, 12, "edge"),
    )),
    "sail": Shape("横帆", (
        box(0, 14, 6, 16, 16, 10, "back"), box(0, 8, 8, 16, 14, 10),
        box(0, 3, 9, 16, 8, 11), box(0, 0, 8, 16, 3, 10),
        box(1, 0, 10, 2, 15, 11, "edge"),
    )),
    "torn": Shape("破帆", (
        box(0, 14, 6, 16, 16, 10, "back"), box(0, 9, 8, 13, 14, 10),
        box(0, 4, 9, 6, 9, 11), box(9, 1, 9, 12, 9, 11), box(14, 7, 8, 16, 14, 10),
    )),
    "slit": Shape("窄窗", (
        box(0, 0, 0, 3, 16, 16), box(13, 0, 0, 16, 16, 16),
        box(3, 13, 0, 13, 16, 16), box(0, 0, 0, 16, 2, 16, "edge"),
        box(3, 2, 13, 4, 13, 16, "back"), box(12, 2, 13, 13, 13, 16, "back"),
    )),
    "raft": Shape("浮排", (
        box(0, 0, 6, 16, 3, 10, "back"),
        *(box(0, 3, z, 16, 7, z+3) for z in (0, 4, 8, 12)),
        box(3, 2, 0, 5, 8, 16, "edge"), box(11, 2, 0, 13, 8, 16, "edge"),
    )),
    "sheaf": Shape("压脊束", (
        box(0, 0, 3, 16, 9, 13), box(0, 2, 1, 16, 7, 15),
        box(6, 0, 2, 8, 10, 14, "rope"),
    )),
    "bollard": Shape("系缆桩", (
        box(4, 0, 4, 12, 11, 12), box(3, 4, 3, 13, 7, 13, "rope"),
        box(4, 11, 4, 12, 12, 12, "wood_end"),
    )),
    "gunwale": Shape("矮挡板", (
        box(0, 0, 10, 16, 6, 13), box(0, 6, 9, 16, 8, 14, "edge"),
    )),
    "hanging_net": Shape("竖网", NET),
    "lift_net": Shape("平网", tuple((x, z+8, y, right, back+8, top, role)
                               for x, y, z, right, top, back, role in NET)),
    "bow": Shape("弯撑", tuple(box(2*i, i, 7, 2*i+2, i+3, 9) for i in range(8))),
    "tie": Shape("吊绳", (box(7, 0, 7, 9, 16, 9),)),
    "lug": Shape("横担吊耳", (
        box(0, 5, 5, 10, 11, 11), box(3, 3, 3, 13, 13, 13, "edge"), box(6, 0, 6, 10, 16, 10),
    )),
    "fork": Shape("双股吊索", (
        box(6, 10, 6, 10, 16, 10), box(4, 6, 6, 6, 11, 10), box(10, 6, 6, 12, 11, 10),
        box(2, 0, 7, 4, 7, 9), box(12, 0, 7, 14, 7, 9),
    )),
    "pan": Shape("托盘", (
        box(0, 11, 0, 16, 16, 16), box(1, 9, 1, 15, 11, 15, "edge"), box(3, 7, 3, 13, 10, 13),
    )),
    "lip": Shape("翻边", (box(0, 13, 1, 6, 16, 15),)),
    "stay": Shape("斜索", tuple(box(2*i, max(0, 2*i-1), 7, 2*i+2, min(16, 2*i+3), 9)
                              for i in range(8))),
    "chain_low": Shape("下坡链", (
        *(box(2*i, max(0, i-1), 6, 2*i+2, i+2, 10) for i in range(8)),
        box(6, 0, 7, 10, 5, 9, "edge"),
    )),
    "chain_high": Shape("上坡链", tuple(box(2*i, i+7, 6, 2*i+2, min(16, i+10), 10) for i in range(8))),
    "plank": Shape("吊桥板", (
        box(4, 0, 0, 12, 2, 16, "edge"), box(0, 2, 0, 7, 5, 16), box(8, 2, 0, 16, 5, 16),
    )),
    "ember_post": Shape("火纹柱", (
        box(3, 0, 3, 13, 16, 13), box(2, 0, 2, 14, 3, 14, "edge"),
        *(box(x, 4, 6, x+2, 13, 10, "ember") for x in (1, 13)),
        box(2, 13, 2, 14, 16, 14, "back"),
    )),
    "horn": Shape("兽角", (
        box(3, 0, 3, 13, 3, 13, "edge"), box(5, 2, 5, 11, 6, 11),
        box(6, 4, 9, 10, 9, 14), box(6, 8, 12, 10, 13, 15), box(7, 12, 11, 9, 16, 14),
    )),
    "rim_top": Shape("上轮辐", WHEEL),
    "rim_bottom": Shape("下轮辐", tuple((a, 16-e, c, d, 16-b, g, role) for a, b, c, d, e, g, role in WHEEL)),
    "rim_flat": Shape("平轮辐", tuple((a, c//2, b, d, g//2+1, e, role) for a, b, c, d, e, g, role in WHEEL)),
    "rib": Shape("肋骨", (
        box(0, 10, 6, 16, 13, 10, "edge"),
        *(box(x, 12, 7, x+2, 15, 9) for x in (3, 11)),
        *(box(x, 9, 3, x+2, 11, 13) for x in (3, 11)),
        *(box(x, 3, z, x+2, 10, z+2) for x in (3, 11) for z in (2, 12)),
        *(box(x, 0, z, x+2, 4, z+2, "edge") for x in (3, 11) for z in (3, 11)),
    )),
    "skull": Shape("兽骨", (
        box(4, 2, 1, 12, 9, 8), box(5, 0, 2, 11, 2, 13, "edge"), box(5, 2, 8, 11, 6, 15),
        box(3, 4, 4, 4, 7, 7, "black_wood"), box(12, 4, 4, 13, 7, 7, "black_wood"),
        box(7, 2, 14, 9, 5, 16, "edge"),
    )),
    "cluster": Shape("晶簇", (
        box(1, 0, 2, 14, 3, 15, "back"), box(3, 2, 4, 9, 10, 9), box(4, 10, 5, 8, 12, 8, "edge"),
        box(8, 1, 7, 13, 6, 13), box(9, 6, 8, 12, 8, 12, "edge"),
    )),
    "facet": Shape("晶柱", (
        box(0, 0, 4, 16, 16, 12), box(3, 0, 1, 13, 16, 4, "back"),
        box(3, 0, 12, 13, 16, 15, "edge"), box(11, 0, 15, 13, 16, 16, "crystal_lit"),
    )),
    "shoulder": Shape("晶肩", (
        box(0, 0, 4, 16, 6, 12), box(3, 0, 1, 13, 6, 4, "back"), box(3, 0, 12, 13, 6, 15, "edge"),
        box(1, 6, 4, 15, 12, 12), box(4, 6, 2, 12, 12, 4, "back"), box(4, 6, 12, 12, 12, 14, "edge"),
        box(2, 12, 4, 14, 16, 12), box(4, 12, 12, 12, 16, 13, "edge"),
    )),
    "point": Shape("晶尖", (
        box(3, 0, 4, 13, 5, 12), box(4, 0, 12, 11, 5, 13, "edge"),
        box(4, 5, 5, 12, 9, 11), box(5, 5, 11, 10, 9, 12, "edge"),
        box(5, 9, 6, 11, 13, 10, "edge"), box(7, 13, 7, 9, 16, 9, "crystal_lit"),
    )),
    "idol": Shape("坐像", (
        box(1, 0, 2, 15, 4, 15), box(2, 4, 3, 14, 6, 14, "edge"),
        box(3, 6, 3, 13, 14, 11), box(4, 14, 4, 12, 16, 10),
        box(6, 6, 11, 10, 14, 12, "back"), box(6, 6, 12, 10, 8, 14, "old_bone"),
        *(box(x, 6, 5, x+4, 12, 13) for x in (1, 11)),
        *(box(x, 1, 10, x+4, 6, 16) for x in (1, 11)),
    )),
    "head": Shape("头像", (
        box(4, 0, 4, 12, 9, 12, "old_bone"), box(3, 7, 3, 13, 11, 12, "edge"),
        box(5, 11, 5, 11, 14, 10), box(7, 2, 12, 9, 5, 13, "old_bone"),
        *(box(x, 5, 12, x+2, 6, 13, "black_wood") for x in (5, 9)),
        box(6, 1, 12, 10, 2, 13, "bone_shade"),
    )),
    "mask": Shape("角面", (
        box(2, 0, 4, 14, 12, 12), box(3, 2, 12, 13, 5, 13, "black_wood"),
        box(6, 4, 12, 10, 9, 15, "edge"), box(2, 9, 12, 14, 11, 14, "edge"),
        *(box(x, 6, 12, x+3, 8, 13, "brass") for x in (3, 10)),
        *(box(x, 10, 6, x+3, 16, 10, "old_bone") for x in (1, 12)),
        *(box(x, 3, 13, x+1, 5, 14, "old_bone") for x in (4, 11)),
    )),
    "fish": Shape("晾鱼杆", (
        box(0, 13, 7, 16, 15, 9, "cedar"),
        *(box(x, 9, 7, x+1, 13, 8, "rope") for x in (3, 11)),
        *(box(x, 3, 6, x+3, 10, 9) for x in (2, 10)),
        *(box(x, 1, 7, x+5, 3, 8, "edge") for x in (1, 9)),
    )),
    "start": Shape("斜索下接", rope_quarter(4, 0, 4)),
    "west": Shape("斜索西折", rope_quarter(16, 8, 8)),
    "south": Shape("斜索南折", rope_quarter(12, 0, 12)),
    "finish": Shape("斜索上接", rope_quarter(8, 8, 0)),
    "pulley": Shape("索轮", (
        box(0, 6, 6, 16, 10, 10, "edge"), box(3, 2, 2, 9, 14, 14),
        box(4, 0, 5, 8, 16, 11), box(4, 5, 0, 8, 11, 16),
        box(2, 0, 2, 5, 16, 6, "rope"), box(1, 5, 5, 3, 11, 11, "edge"),
    )),
    "winch": Shape("绞盘", (
        box(2, 0, 2, 14, 2, 14, "cedar"), box(3, 2, 3, 5, 12, 13, "cedar"),
        box(11, 2, 3, 13, 12, 13, "cedar"), box(5, 4, 4, 11, 12, 12, "rope"),
        box(1, 7, 7, 15, 9, 9), box(13, 8, 7, 15, 14, 9, "edge"),
        box(7, 12, 7, 9, 16, 9, "rope"),
    )),
    "bell": Shape("吊钟", (
        box(6, 12, 6, 10, 16, 10, "edge"), box(4, 6, 4, 12, 12, 12),
        box(2, 2, 2, 14, 6, 14), box(1, 1, 1, 15, 3, 15, "brass"),
        box(3, 8, 3, 13, 10, 13, "brass"),
    )),
    "basin": Shape("火盆", (
        box(3, 0, 3, 13, 3, 13, "iron"), box(1, 3, 1, 15, 6, 15, "iron"),
        box(0, 6, 0, 16, 8, 16), box(1, 8, 1, 15, 10, 15, "ember"),
        box(4, 10, 5, 10, 13, 12, "warm"), box(10, 10, 2, 13, 15, 6, "ember"),
    )),
    "stove": Shape("炭炉", (
        box(0, 0, 0, 16, 2, 16, "slate"), box(1, 2, 2, 15, 4, 14, "black_brick"),
        box(3, 4, 3, 13, 6, 13, "ember"), box(1, 2, 7, 2, 16, 9, "iron"), box(14, 2, 7, 15, 16, 9, "iron"),
        box(1, 15, 7, 15, 16, 9, "iron"), box(7, 12, 7, 9, 16, 9, "iron"), box(4, 7, 4, 12, 11, 12, "back"),
        box(3, 10, 3, 13, 11, 13, "iron"), box(5, 11, 5, 11, 12, 11, "back"), box(7, 12, 7, 9, 13, 9, "edge"),
    )),
    "censer": Shape("香炉", (
        box(2, 0, 2, 14, 2, 14, "back"), box(4, 2, 4, 12, 6, 12),
        box(2, 6, 3, 14, 10, 13), box(1, 10, 2, 15, 12, 14, "edge"),
        box(3, 12, 4, 13, 13, 12, "ash"),
        *(box(x, 13, 7, x+1, 16, 8, "faded_red") for x in (5, 8, 10)),
    )),
}
