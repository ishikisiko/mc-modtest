"""兵器沿原剑格或枪箍配准。刃面、握柄和佩玉各用自己的截面。"""
from __future__ import annotations

from dataclasses import dataclass

from .forms import grip_section, interpolate, item_point, painted, read, tint

# 原图的柄底、刃根、锋尖、偏锋和主刃半宽。手心位于纵轴 0。
STATIONS = {
    "moon": (-4.10468, 3.52, 20.35, -.76, 1.37),
    "tide": (-4.10468, 3.46, 20.35, 0, 1.39),
    "star": (-4.10468, 3.65, 24, 0, 1.54),
    "night": (-15.46, 19.05, 27.83, 0, 1.555),
    "soul": (-15.46, 19.04, 28.34, 0, 1.63),
    "surge": (-11.94, 17.01, 25.3, 0, 1.415),
}
MAIN = {"开锋剑身", "银汉束刃", "鎏铜透脊枪", "分潮直锋"}
EDGE = {"燕尾分锋", "分魂副锋", "回卷的侧刃", "尾刺"}
CORD = {"星带", "枪缨", "水纹系带", "结绳"}


@dataclass(frozen=True)
class Style:
    sword: str
    spear: str
    glove: str
    sweep: float
    spread: float


# 护手两端的起伏和侧锋的开合由器型决定，不能把所有兵器等比放大。
STYLES = {
    "cloud": Style("tide", "night", "fist", -.35, .78),
    "window": Style("tide", "surge", "ridge", -.86, .75),
    "steps": Style("star", "soul", "ridge", -.38, .82),
    "balance": Style("moon", "night", "sky", -.48, 1.22),
    "gate": Style("star", "soul", "fist", .48, .86),
    "crescent": Style("moon", "surge", "sky", 0, 1),
    "thunder": Style("tide", "soul", "claw", .6, 1.06),
    "stars": Style("star", "night", "fist", 0, 1),
    "prism": Style("moon", "night", "sky", .82, 1.34),
    "sprout": Style("tide", "surge", "fist", .42, 1.11),
    "void": Style("star", "surge", "claw", -.55, .98),
    "citadel": Style("moon", "soul", "ridge", .28, 1.15),
    "dawn": Style("star", "soul", "sky", .45, 1.26),
    "xuantie": Style("moon", "night", "ridge", -.35, .78),
    "beast_pattern": Style("tide", "night", "claw", .92, 1),
    "zhuji_baiqing_lingyun": Style("tide", "surge", "sky", .21, 1.02),
    "jindan_jinwu": Style("star", "soul", "sky", .16, 1.06),
}
EARLY = {
    "qingfeng": ("moon", .68, -.28),
    "lingxiao": ("night", 1.05, .16),
    "xuanyue_zhenshan": ("moon", 1.17, -.56),
    "chilian_lihuo": ("star", .91, -.27),
    "qingxiao_liuyun": ("tide", 1.08, .53),
    "guiyan": ("tide", .84, -.28),
}


def weapon(form, ref, *, bottom, grip, guard, tip, width, point=0, sweep=0, spread=1,
           colors=(), flat=.5):
    tail, shoulder, end, bias, breadth = STATIONS[form]
    stations = ((tail, bottom), (0, grip), (shoulder, guard), (end, tip))
    model = read(form)
    base = next(p for p in model.pieces if p.part in MAIN)
    depth = max(abs(z) for x, y, z in base.vertices.values())

    def adjust(piece, x, y, z):
        height = interpolate(y, stations)
        if piece.group == "握柄" or piece.part in ("底线", "尾镦"):
            x, z = grip_section(piece, x, z)
        elif piece.part in MAIN:
            taper = max(0, (y - shoulder) / (end - shoulder))
            shift = max(0, (taper - .62) / .38)
            x = x * width / breadth + (point - bias * width / breadth) * shift
            z *= flat / (2 * depth)
        elif piece.group == "剑格":
            lift = min(1, max(0, (abs(x) - 1.05) / 2.45))
            height += lift * sweep
            x *= spread
            z *= .595
        elif piece.group in CORD:
            x *= .8 if piece.group == "结绳" else spread
            z *= .66
        elif piece.part in EDGE or piece.part == "副锋咬金":
            if piece.part != "尾刺":
                height += max(0, abs(x) - .8) * sweep
                x *= spread
            z *= .48
        else:
            z *= .64
        return item_point(x, height, z)

    faces = model.geometry(adjust, ref)
    for face in faces:
        group = face["group"]
        face["metal"] = group not in CORD and group not in ("握柄", "柄尾")
        face["blade"] = face["part"] in MAIN
    return faces, painted(form, colors)


def suite_weapon(suite, kind, design, grip, guard, ref):
    from tools.immortal_implements.designs import PROFILES
    style = STYLES[design.guard]
    if kind == "spear":
        length, _, width, profile = design.spear
        bottom = -16
    else:
        length, width, profile = design.sword
        bottom = 0
    _, left, right = PROFILES[profile][-1]
    exact = (suite, kind) in {("jindan_taiyin", "sword"), ("yuanying_xinghe", "spear")}
    form = getattr(style, kind)
    return weapon(form, ref, bottom=bottom, grip=grip, guard=guard, tip=length + bottom,
                  width=STATIONS[form][-1] if exact else width * .685,
                  point=width * (right - left) / 2, sweep=style.sweep,
                  spread=style.spread, colors=() if exact else design.colors)


def classic(suite, kind, ref, *, bottom, grip, guard, tip, width, point=0):
    if suite in EARLY:
        form, spread, sweep = EARLY[suite]
    else:
        style = STYLES[suite]
        form, spread, sweep = getattr(style, kind), style.spread, style.sweep
    return weapon(form, ref, bottom=bottom, grip=grip, guard=guard, tip=tip,
                  width=width, point=point, spread=spread, sweep=sweep,
                  flat=.4 if suite == "qingfeng" else .5, colors=tint(suite))


def dedicated(suite, kind, contract, ref, display, particle):
    from tools.equipment import mesh
    faces, texture = classic(
        suite, kind, ref, bottom=contract["overall_y"][0], grip=contract["grip_center"][1],
        guard=contract["head_base"][1], tip=contract["head_tip"][1], width=contract["head"]["half_width"])
    files, model = mesh.obj_assets(faces, contract["model"], display, compact=True)
    model["textures"].update({kind: ref, "particle": particle})
    model["display"]["gui"] = mesh.gui_transform(faces)
    return faces, files, model, texture
