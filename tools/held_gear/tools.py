"""四类工具保留贯通的木榫。锄头沿锄板法线收薄，留足横向的工作面。"""
from __future__ import annotations

from tools import gen_lingxiao_spear_model as spear
from tools.equipment import mesh
from tools.gen_qingfeng_sword_model import FIST_CENTER_ITEM, OLD_HANDLE_CENTER

from .forms import grip_section, item_point, painted, read, tint

FORMS = {"axe": "moonaxe", "pickaxe": "pick", "shovel": "spade", "hoe": "hoe"}
SOCKETS = {"贯柄方孔": 1.41, "斧眼": 1.46, "金箍": 1.44, "穿杆铜套": 1.44}
SOFT = {"握柄", "柄尾", "符纸与绳结"}


def tool_display(faces, kind, grip, root):
    display = mesh.item_display(faces, grip=grip, root=root)
    if kind in ("axe", "hoe"):
        # 斧刃和锄板在模型的 -Z 侧。只在手中绕柄轴转半圈，重新按原掌心定位。
        scales = mesh.display_config(root)["tool"]
        first = spear.derive("firstperson_righthand", grip, scales["first_scale"],
                             anchor_old=OLD_HANDLE_CENTER, roll=True)
        third = spear.derive("thirdperson_righthand", grip, scales["third_scale"],
                             anchor_target=FIST_CENTER_ITEM, roll=True)
        display.update(firstperson_righthand=first, firstperson_lefthand=spear.left_hand(first),
                       thirdperson_righthand=third, thirdperson_lefthand=spear.left_hand(third))
    return display


def socket(piece, x, z):
    # 套筒的内圈必须跟随方柄，而不能跟着斧颊压扁。
    inner = SOCKETS[piece.part]
    if abs(x) == inner / 2 and abs(z) == inner / 2:
        return (.51 if x > 0 else -.51), (.51 if z > 0 else -.51)
    return x * .86, z * .64


def tool(suite, kind, grip, ref, design=None):
    name = FORMS[kind]
    if suite == "huashen_xuanji" and kind == "axe":
        name = "yue"
    model = read(name)
    sample = suite == "jindan_taiyin"
    span, fall, beard, width, reach, length = (20.8, 5.4, 6.6, 4.6, 8.1, 17)
    if design is not None:
        span, fall, beard, width, reach, length = design.tools

    def adjust(piece, x, y, z):
        key, group = piece.part, piece.group
        if group in ("握柄", "柄尾"):
            x, z = grip_section(piece, x, z)
        elif key in SOCKETS and (key != "金箍" or name != "yue"):
            x, z = socket(piece, x, z)
        elif group in ("左镐尖", "右镐尖"):
            # 中央镐眼不动，调整外翼下垂量和折角位置。
            y += max(0, abs(x)-4.18) / 4.08 * (5.4-fall) * .78
            x *= span / 20.8
            z *= .40 if key != "冰蓝楔面" else .49
        elif group == "斧身":
            y += max(0, 9.8-y) * (6.6-beard) * .135
            x *= .7 + .3 * span / 20.8
            z *= .36
        elif group == "铲面":
            x *= width / 4.6
            z *= .39 if key in ("方肩铲叶", "开土刃") else .51
        elif group in ("锄背", "锄板"):
            if group == "锄板":
                # 每一截上下边关于板心成对；只缩小两边的距离。
                center = {-8.72: 9.07, -7.71: 9.84, -7.78: 9.79, -6.33: 10.91, -5.1: 11.81}[x]
                y = center + (y-center) * .68
            x *= reach / 8.1
            z *= .84 if key in ("翻土板", "薄口", "锄颈") else .59
        elif group == "钺刃":
            z *= .41
        else:
            z *= .61 if group in ("兽面与封钉", "钺首") else .68
        if name == "yue":
            y *= .67 if y >= 0 else .48
        return item_point(x, grip + y * length / 17, z)

    faces = model.geometry(adjust, ref)
    for face in faces:
        face["metal"] = face["group"] not in SOFT
        face["slot"] = "metal" if face["metal"] else "wood"
    # 精磨坯和成品的前一段面数据完全相同，装柄时只追加握持件。
    faces.sort(key=lambda face: not face["metal"])
    return faces, painted(name, () if sample else tint(suite))
