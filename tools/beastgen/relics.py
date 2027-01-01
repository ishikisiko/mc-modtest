"""地图首领的首胜信物及成品法器。材质用现有矿材、丹药的 32 像素画布。"""
import math

from tools.forging.mineral_icons import FROST, GOLD, RUBY, TIDE, edge, finish, ramp
from tools.gen_alchemy_assets import Canvas

G, B, R, J = [ramp(p) for p in (GOLD, FROST, RUBY, TIDE)]


def notes(kind, color):
    c = Canvas()
    c.rect(6, 6, 25, 28, color[1])
    c.rect(6, 5, 24, 26, G[7])
    c.rect(8, 23, 24, 23, G[3])
    c.line(7, 25, 23, 25, G[5])
    c.rect(5, 3, 25, 23, color[2])
    c.rect(9, 4, 24, 22, color[4])
    c.rect(10, 5, 23, 21, color[2])
    c.rect(11, 6, 22, 20, color[3])
    c.line(6, 4, 24, 4, color[6])
    c.line(7, 4, 7, 22, color[5])
    for y in (6, 11, 16, 21):
        c.line(4, y, 8, y, G[7])
        c.line(5, y+1, 8, y+1, G[3])
    if kind == "fist":
        for i in range(4):
            x, y = 13+i*2, 9+(i-1)**2//3
            c.rect(x, y, x+1, 16, G[5])
            c.line(x, y, x, 13, G[8])
        c.rect(14, 16, 19, 18, G[3])
        edge(c, G[7], (12, 14), (15, 14), (17, 12))
        c.line(14, 17, 19, 17, G[7])
    elif kind == "alchemy":
        c.ellipse(17, 14, 5, 4, G[3])
        c.ellipse(17, 14, 4, 3, G[7])
        c.line(12, 11, 22, 11, G[4])
        c.line(14, 10, 20, 10, G[8])
        c.ellipse(17, 8, 1, 1, G[6])
        c.ellipse(17, 14, 2, 2, R[4])
        c.put(16, 13, R[8])
    elif kind == "fire":
        c.poly([(12, 8), (16, 11), (18, 11), (22, 8), (21, 15), (17, 19), (13, 15)], B[8])
        for side in (-1, 1):
            x = 17 + side * 3
            c.line(x, 11, x, 12, R[5])
            c.line(x, 14, x - side, 15, R[1])
        edge(c, G[7], (16, 9), (17, 6), (18, 9))
        c.line(17, 11, 17, 13, R[6])
        c.put(17, 17, R[1])
    else:
        c.line(13, 18, 21, 8, G[4], 2)
        c.line(15, 15, 21, 7, B[8], 2)
        c.line(15, 15, 21, 7, J[6])
        c.line(13, 13, 18, 17, G[7])
    return finish(c, color, 1)


def bell(cracked):
    c = Canvas()
    c.ellipse(16, 6, 4, 4, G[4])
    c.ellipse(16, 6, 2, 2, R[1])
    c.line(14, 3, 17, 3, G[8])
    c.rect(14, 22, 17, 26, R[4])
    for x in (13, 16, 19):
        c.line(16, 24, x, 29, R[6])
    c.poly([(4, 22), (8, 15), (9, 10), (13, 7), (20, 7), (23, 10), (25, 17), (28, 22)], G[2])
    c.poly([(5, 21), (9, 15), (10, 10), (14, 8), (18, 8), (21, 18), (24, 21)], G[5])
    c.poly([(8, 21), (12, 11), (14, 9), (14, 17), (13, 21)], G[7])
    c.ellipse(16, 22, 12, 3, G[4])
    c.ellipse(16, 23, 11, 2, G[1])
    c.ellipse(16, 24, 3, 2, G[6])
    c.line(6, 21, 25, 21, G[8])
    c.rect(9, 10, 23, 11, R[3])
    c.line(10, 10, 21, 10, R[6])
    c.poly([(16, 11), (20, 15), (16, 19), (12, 15)], R[1])
    c.poly([(16, 12), (19, 15), (16, 18), (13, 15)], G[8])
    c.ellipse(16, 15, 1, 2, R[6] if cracked else J[5])
    if cracked:
        edge(c, G[0], (19, 8), (21, 13), (19, 17), (22, 19), (21, 23))
        c.poly([(21, 18), (24, 22), (19, 23)], (0, 0, 0, 0))
    else:
        c.line(4, 12, 4, 16, J[6])
        c.line(27, 9, 27, 14, J[6])
        c.line(25, 11, 29, 11, J[8])
    return finish(c, G, 1)


def peacock(fan):
    c = Canvas()
    if fan:
        c.line(16, 21, 16, 29, G[3], 3)
        c.line(15, 22, 15, 28, G[7])
        for a in (-62, 62, -31, 31, 0):
            x, y = round(16 + 12*math.sin(math.radians(a))), round(20 - 14*math.cos(math.radians(a)))
            c.poly([(16, 24), (x-3, y+1), (x, y-4), (x+3, y+1)], J[3])
            c.line(16, 23, x, y, J[6])
            c.ellipse(x, y, 3, 4, J[4])
            c.ellipse(x, y, 2, 3, G[6])
            c.ellipse(x, y, 1, 2, B[2])
            c.put(x-1, y-1, B[8])
        edge(c, G[7], (9, 20), (15, 24), (17, 24), (23, 20))
        c.ellipse(16, 23, 2, 2, G[5])
        c.put(16, 22, G[8])
    else:
        c.poly([(6, 26), (10, 13), (18, 5), (28, 2), (26, 15), (19, 21)], J[2])
        for i in range(7):
            x, y = 8+2*i, 24-2*i
            c.line(x, y, x+1, y-7, J[6-i%3], 2)
            c.line(x, y, x+8, y-2, J[5-i%3], 2)
        c.line(3, 29, 25, 6, G[3], 2)
        c.line(3, 28, 24, 6, G[7])
        for radius, color in ((7, J[4]), (6, G[6]), (5, J[6]), (4, B[4]), (3, B[1])):
            c.ellipse(21, 10, radius, radius, color)
        c.rect(19, 8, 20, 9, G[8])
        c.put(23, 11, B[7])
    return finish(c, J, 1)


def stair():
    c = Canvas()
    for x, y in ((18, 14), (11, 19), (4, 24)):
        c.poly([(x-2, y), (x+6, y-5), (x+12, y-2), (x+12, y+2), (x+4, y+6), (x-2, y+4)], B[2])
        c.poly([(x-2, y), (x+6, y-5), (x+12, y-2), (x+4, y+2)], B[6])
        c.line(x-2, y, x+4, y+2, B[8])
        c.line(x+4, y+2, x+11, y-2, G[6])
        c.line(x+4, y+3, x+4, y+5, B[5])
    c.ellipse(10, 9, 5, 5, B[4])
    c.ellipse(10, 9, 4, 4, B[2])
    c.line(10, 3, 10, 15, G[6])
    c.line(4, 9, 16, 9, G[7])
    c.rect(9, 8, 11, 10, G[8])
    return finish(c, B, 1)


def lamp():
    c = Canvas()
    c.ellipse(16, 6, 5, 4, G[5])
    c.ellipse(16, 6, 3, 3, (0, 0, 0, 0))
    c.line(16, 18, 16, 29, R[5], 2)
    c.rect(7, 8, 25, 22, G[2])
    c.rect(9, 9, 15, 21, R[4])
    c.rect(17, 9, 23, 21, B[3])
    c.ellipse(13, 15, 4, 5, G[6])
    c.ellipse(13, 14, 2, 3, G[8])
    c.ellipse(20, 15, 3, 4, B[7])
    c.ellipse(21, 14, 2, 3, B[3])
    for y in (7, 21):
        c.rect(5, y, 26, y+2, G[3])
        c.line(6, y, 24, y, G[7])
    c.line(16, 10, 16, 20, G[3])
    c.line(8, 10, 8, 20, G[5])
    c.line(24, 10, 24, 20, G[5])
    c.ellipse(16, 25, 2, 1, G[6])
    return finish(c, G, 1)


def outputs(resources, labels):
    icons = {
        "fushan_fist_notes": ("伏山拳谱", notes("fist", B)),
        "cinnabar_notes": ("丹砂炼丹心得", notes("alchemy", R)),
        "tide_sword_notes": ("听潮剑札", notes("sword", J)),
        "qingqiu_fire_notes": ("青丘离火录", notes("fire", R)),
        "heaven_stair_core": ("天阶石髓", stair()),
        "daynight_lamp": ("昼夜烛灯", lamp()),
        "cracked_corpse_bell": ("裂口役尸铃", bell(True)),
        "soul_eye_plume": ("照魄尾翎", peacock(False)),
        "corpse_bell": ("役尸铃", bell(False)),
        "soul_eye_fan": ("照魄翎扇", peacock(True)),
    }
    textures, docs = {}, {}
    for key, (title, pixels) in icons.items():
        labels["item.yuanxian." + key] = title
        textures[resources / f"assets/yuanxian/textures/item/{key}.png"] = pixels
        icon = "yuanxian:item/" + key
        if key in ("soul_eye_fan", "corpse_bell", "daynight_lamp"):
            from tools.held_gear.relics import accessory
            files, model = accessory(key, icon)
            textures.update({resources / path: data for path, data in files.items()})
        else:
            model = {"parent": "minecraft:item/generated", "textures": {"layer0": icon}}
        docs[f"assets/yuanxian/models/item/{key}.json"] = model
    recipes = {
        "corpse_bell": ("yuanxian:cracked_corpse_bell", "yuanxian:chitong_ingot", "yuanxian:low_grade_spirit_stone"),
        "soul_eye_fan": ("yuanxian:soul_eye_plume", "minecraft:bamboo", "yuanxian:xuantie_ingot")
    }
    for key, items in recipes.items():
        docs[f"data/yuanxian/recipe/{key}.json"] = {
            "type": "minecraft:crafting_shapeless", "category": "equipment",
            "ingredients": [{"item": item} for item in items], "result": {"id": "yuanxian:" + key, "count": 1}}
    return textures, docs
