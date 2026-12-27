"""可握法器：保留专用背包图，持握、展示框和落地使用实体。"""
from __future__ import annotations

from tools.equipment import mesh
from tools.equipment.geometry import encode_png
from tools.forging.mesh_profiles import quads
from tools.forging.tool_components import loft
from .forms import RAMP, item_point, read


def body(name, stations, bands, *, x=8, z=8, depth=.78):
    rings = [(y, x, z, radius*depth, radius, bevel) for y, radius, bevel in stations]
    return loft(name, "y", rings, bands.split())


def disc(name, y, radius, thickness, color, *, x=8, z=8):
    a, b = x - thickness/2, x + thickness/2
    r = radius
    return loft(name, "x", [(a,y,z,r,r,.55*r), (b,y,z,r,r,.55*r)], [color])


def mirror():
    handle = body("镜柄", [(0,.8,.16),(.6,.98,.19),(1,.67,.10),(7,.65,.12),(9,1.05,.19)],
                  "gold jade umber brass")
    return (handle + disc("青铜镜缘", 13, 5.45, .92, "brass")
            + disc("镜边金线", 13, 5.05, 1.03, "gold")
            + disc("水纹", 13, 4.66, 1.15, "jade")
            + disc("镜心", 13, 4.12, 1.24, "frost")
            + disc("背钮", 13, 1.28, .32, "brass", x=8.73)
            + disc("背钮嵌玉", 13, .89, .42, "jade", x=8.8))


def gourd():
    return body("赤玉葫芦", [
        (1,2,.6),(1.4,2.8,.78),(3,3.74,1.94),(6,3.69,1.94),(7.65,2.71,1.25),
        (8.28,1.54,.65),(8.76,1.55,.6),(10.05,2.5,1.12),(12.56,2.4,1.16),
        (13.48,1.64,.74),(14,.98,.44),(14.6,1.13,.48),(15.35,.73,.29)
    ], "brass red cinnabar red cinnabar gold red cinnabar red brass gold umber", depth=.75)


def bottle():
    return body("收火瓶", [
        (2,2.1,.52),(2.45,2.82,1.2),(3.1,3.2,1.53),(8.4,3.2,1.53),
        (10.2,1.31,.55),(12.46,1.31,.55),(12.5,1.65,.55),(13.4,1.65,.55),
        (13.63,1,.32),(14.9,1,.35),(15.5,.57,.23)
    ], "indigo gold frost tide steel brass gold indigo cobalt indigo")


def bell():
    base = body("铃身", [(2.9,3.55,1.42),(3.54,3.55,1.42),(4.2,2.92,1.19),
                          (9.6,2.41,.97),(10.2,2.47,1.02),(11.8,1.38,.58)],
                "gold brass dark brass steel")
    base += body("铃舌", [(1.55,.4,.16),(2.13,.97,.39),(3.21,.69,.24)], "gold brass")
    base += disc("镇符", 6.52, 1.51, .26, "brass", x=5.8)
    base += disc("朱砂", 6.52, .98, .32, "red", x=5.71)
    for side in (-1, 1):
        base += body("提梁", [(11.3,.39,.08),(14.55,.39,.08)], "gold", z=8+side*1.02)
    base += body("提梁上缘", [(14.3,1.37,.12),(15.03,1.37,.12)], "red", depth=.27)
    return base


def lamp():
    frame = body("烛灯", [(1.15,1,.25),(2.35,2.81,.8),(3.07,3.01,.82),(3.74,2.77,.77),
                          (11.23,2.77,.77),(11.9,3.02,.8),(12.61,2.95,.8),(14,1.15,.36),
                          (15,.54,.22)], "brass gold dark bone dark gold brass jade")
    for sign, hue in ((-1,"cinnabar"), (1,"cobalt")):
        frame += body("双色灯纱",[(3.68,1.25,.16),(11.38,1.25,.16)],hue,z=8+sign*1.28,depth=1.8)
        frame += disc("日月镶片",7.5,.84,.31,"gold" if sign<0 else "frost",x=5.7,z=8+sign*1.27)
    for z in (5.4,8,10.6):
        frame += body("铜棂",[(3.18,.16,.06),(11.83,.16,.06)],"brass",z=z,depth=14.6)
    return frame


def pearl():
    jewel = body("引魔珠",[(2.1,1.1,.4),(3.2,2.9,1.4),(5,4.46,2.1),(11,4.46,2.1),
                        (12.8,2.9,1.4),(13.9,1.1,.4)],"brass indigo dark indigo brass")
    jewel += body("封环",[(7.55,4.72,2.16),(8.46,4.72,2.16)],"brass")
    for side in (-1,1):
        jewel += disc("魔纹",8,2.7,.35,"indigo",x=8+3.68*side)
        jewel += disc("魔眼",8,1.66,.29,"cinnabar",x=8+3.95*side)
    return jewel


def wand():
    return (body("傀儡杖", [(-1,.62,.12),(0,.84,.16),(.46,.57,.1),(9,.57,.1),(9.68,.89,.18),
                         (12,.69,.14)],"gold brass umber brass steel")
            + disc("中枢外环",13.61,2.93,1.02,"brass")
            + disc("中枢",13.61,2.28,1.17,"dark")
            + disc("灵玉",13.61,1.24,1.42,"jade"))


def shade(faces, ref):
    # 一张小图按材料分区，各面沿自身的纹理方向采样，不把整件器物贴成平面。
    names = list(dict.fromkeys(f["texture"].split("/")[-1] for f in faces))
    pixels = [[(0,0,0,0)]*32 for _ in range(32)]
    for i, name in enumerate(names):
        for y in range(8):
            for x in range(8):
                level = (5,4,4,3,3,3,2,1)[x]
                if name == "frost":
                    level = 4 + int((x+y) in (3,4,8)) + int(x<2)
                elif name in ("red","jade","cinnabar","tide"):
                    level += int(y == 1 or x+y == 5)
                elif y == 0:
                    level += 1
                elif y == 7:
                    level -= 1
                pixels[(i//4)*8+y][(i%4)*8+x] = (*bytes.fromhex(RAMP[name][level]),255)
    for f in faces:
        i = names.index(f["texture"].split("/")[-1])
        f["texture"] = ref
        f["uv"] = [((8*(i%4)+.52+6.96*u)/32,(8*(i//4)+.52+6.96*v)/32) for u,v in f["uv"]]
    return encode_png(pixels)


SPECIALS = {
    "zhaoshui_mirror": (mirror, 4.2), "chiyu_gourd": (gourd, 8.5),
    "fire_capture_bottle": (bottle, 8.3), "daynight_lamp": (lamp, 7.5),
    "corpse_bell": (bell, 12.8), "demon_lure_pearl": (pearl, 8), "golem_wand": (wand, 3.5),
}


def accessory(item, icon=None):
    ref = "yuanxian:item/" + item + "_model"
    if item in ("soul_eye_fan", "array_terminal"):
        source = read("fan" if item == "soul_eye_fan" else "jade")
        grip = 5
        faces = source.geometry(lambda part, x,y,z: item_point(x, y+grip, z*.68), ref)
        image = source.texture
    else:
        shape, grip = SPECIALS[item]
        faces = list(quads(shape()))
        image = shade(faces, ref)
    display = mesh.item_display(faces, grip=(8,grip,8))
    files, model = mesh.obj_assets(faces, ref, display, compact=True)
    files[f"assets/yuanxian/textures/item/{item}_model.png"] = image
    if icon:
        model = mesh.gui_icon_model(model, icon)
    return files, model
