"""右手原型：腕口朝上，背甲朝 +Z。物品的 +Y 沿着出拳方向。"""
from __future__ import annotations

from tools.equipment.geometry import cross, normalize
from .forms import item_point, painted, read, tint
from .weapons import STYLES


def gauntlet(suite, ref, design=None):
    style = STYLES[design.guard if design else suite]
    name = style.glove
    source = read(name)

    def fit(piece, x, y, z):
        key = piece.part
        # 腕口按内壁定位，外壁单独向内收。内径至少 4.38，仍能套住带袖层的手臂。
        if key.endswith("横边"):
            z += .35
            if abs(z) > 2.4:
                z -= .13 if z > 0 else -.13
            x -= .13 * (1 if x > 0 else -1)
        elif key.endswith("侧边"):
            z += .35
            if abs(x) > 2.4:
                x -= .13 if x > 0 else -.13
        elif key == "护腕侧扣":
            z += .35
            x *= .945
        elif piece.group == "拳背纹章" or key in ("掌骨护板", "爪根"):
            # 手背装饰随底板一起落下，保持各层正面的高低次序。
            z = 2.06 + (z - 1.66) * .575
            if key in ("直上双阙", "门楣", "门额", "双阙脊", "玄铁侧翼", "环角", "抱环"):
                y += max(0, y - 1.8) * style.sweep * .33
        elif key == "雷爪":
            y += min(0, y + 1.8) * style.sweep * .4
            z = 2.60 + (z - 2.77) * .58
        elif key in ("斜护手", "包边"):
            z += .23
            center = 2.09 if x > 0 else -2.09
            x = center + (x - center) * .79
        else:
            z = .18 + z * .94
        # 单位换成原版 0.5 佩戴缩放所需的两倍，连同横轴一起翻转以保持绕向。
        return item_point(-2*x, 8 - 2*y, 2*z)

    faces = source.geometry(fit, ref)
    for face in faces:
        face["metal"] = face["group"] != "袖口" and face["part"] != "拳面底托"
    colors = () if suite == "zhuji_wuyao_yeque" else tint(suite)
    return faces, painted(name, colors)


def worn_meshes(item):
    """保留原拳套导出器的外侧、拳峰、手背三轴和独立热纹层。"""
    suite = item.removesuffix("_gauntlet")
    faces, texture = gauntlet(suite, "yuanxian:item/" + item + "_model")
    meshes = {}
    for face in faces:
        part = face["part"]
        material = "金属"
        if part.startswith("护指") or part.startswith("拳面铆块"):
            part = "宽拳面折边"
        if item == "jindan_jinwu_gauntlet" and part in ("灵玉", "玉心"):
            part, material = "内凹日斑护手", "日斑心"
        target = meshes.setdefault(part, dict(part=part, material=material, vertices=[], normals=[], uvs=[], indices=[]))
        pts = [(z-8, y-8, 8-x) for x, y, z in face["points"]]
        a, b, c = pts[:3]
        normal = normalize(cross([v-u for u, v in zip(a,b)], [v-u for u, v in zip(a,c)]))
        start = len(target["vertices"])
        count = 3 if pts[2] == pts[3] else 4
        target["vertices"].extend(pts[:count])
        target["uvs"].extend(face["uv"][:count])
        target["normals"].extend([normal] * count)
        target["indices"].extend((start, start+1, start+2))
        if count == 4:
            target["indices"].extend((start, start+2, start+3))
    return list(meshes.values()), texture
