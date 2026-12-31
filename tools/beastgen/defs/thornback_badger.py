"""thornback_badger owned model, material and animation adapter."""
from .. import roster
from .. import paint as pixels
from ..build import paths
from ...gen_qingfeng_sword_model import encode_png
ID = "yuanxian:thornback_badger"
NAME = "thornback_badger"
HITBOX = tuple(roster.entry(NAME)["dimensions"][k] for k in ("width","height"))
def build_model(): return roster.build_model(NAME)
def paint(t): return roster.painter(NAME)(t)
def glow(t): return (35,25,5,255) if t.cube=="talisman_paper" else roster.glow(NAME)(t)
def clips(model,server): return roster.clips(model,server)
def authored_texture(model,fallback): return roster.authored_texture(NAME,model,fallback)
SKIP_CREASE = tuple(c.name for _,c in build_model().cubes())


def elite(t):
    """守树獾的背甲沿着每片荆甲的外沿收边，白纹从鼻梁延到额顶。"""
    part = t.cube
    x, y, z = t.local
    coat = (55, 59, 65)
    if part.startswith("eye"):
        return (247, 167, 57)
    # 鼻尖压住吻部前沿的半格。两块顶面交叠的部分共用一排深色像素。
    if part in ("nose", "muzzle") and t.face == "DOWN" and z < -7 and abs(x) < 2:
        return (43, 45, 50)
    if part.startswith("bark_plate"):
        # 相邻甲片在侧面共面，侧沿统一用一条旧金色，亮边和暗面留在上下两面。
        if t.face in ("EAST", "WEST"):
            return (176, 124, 65)
        if y > -0.5:
            coat = (105, 73, 46)
        elif abs(x) > 2 or z > 2:
            coat = (229, 190, 115)
        else:
            coat = (175, 125, 66)
    elif part.startswith("claw") or part in ("throat", "muzzle"):
        coat = (223, 206, 172)
    elif part == "skull":
        if abs(x) < (2 if y < 0 else 1):
            coat = (237, 222, 187)
        elif y < -2 and abs(x) >= 3:
            coat = (188, 142, 77)
    elif part == "nose" or part.startswith("paw"):
        coat = (32, 33, 39)
    elif part == "chest" and y < -1:
        coat = (85, 87, 90)
    light = 10 * -t.n[1] + 27 * (pixels.value_noise(t.p, 1.8, 23) - .5)
    return tuple(max(0, min(255, round(c + light))) for c in coat)


def extra_outputs(built):
    skin = pixels.image(built.model, elite, built.texels)
    path = paths(NAME)["texture"].with_stem(NAME + "_elite")
    return {path: encode_png(skin)}
