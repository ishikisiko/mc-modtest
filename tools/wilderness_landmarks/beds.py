"""野外歇脚的四种铺位：草铺、毡铺、织毯铺、竹榻。造型写在这里，睡觉规则在 WayBedBlock.java。

每张床长两格，枕头朝北。床面做到 9 像素高，和原版床齐平，人躺下去才贴得住。
"""
from math import floor

from tools.lord_manors.geometry import cells
from tools.tianheng.components import ASSETS, DATA

from . import carve
from .joinery import roll

SUPPORT = 9          # 躺卧面的像素高度
TURNS = {"north": 0, "east": 90, "south": 180, "west": 270}
DISPLAY = {
    "gui": {"rotation": [30, 160, 0], "translation": [1, 1, 0], "scale": [.5, .5, .5]},
    "ground": {"translation": [0, 1, 0], "scale": [.25, .25, .25]},
    "fixed": {"rotation": [270, 0, 0], "translation": [0, 0, -2], "scale": [.5, .5, .5]},
    "head": {"rotation": [0, 180, 0], "translation": [0, 10, 0]},
    "thirdperson_righthand": {"rotation": [30, 160, 0], "translation": [0, 3, -2], "scale": [.23, .23, .23]},
    "firstperson_righthand": {"rotation": [30, 160, 0], "translation": [0, 3, 0], "scale": [.375, .375, .375]},
}


def px(m, x0, y0, z0, x1, y1, z1, mat):
    """床是双格功能方块，用像素画完后只在床头、床脚间分一次。"""
    bounds = []
    for low, high in ((x0, x1), (y0, y1), (z0, z1)):
        if high <= low:
            raise ValueError(("铺位体积无效", low, high))
        start, stop = round(low), round(high)
        if start == stop:
            start, stop = floor(low), floor(low)+1
        bounds.append((start, stop))
    centre = tuple((a+b)/32 for a, b in bounds)
    size = tuple((b-a)/16 for a, b in bounds)
    m.append((*centre, *size, mat, ""))


def straw():
    """几块旧木板垫在砖上，上面摊一层干草，搭一条打过补丁的粗布。"""
    m = []
    for z in (3, 14, 25):
        for x in (1, 6, 11):
            px(m, x, 0, z, x+4, 2, z+3, "light_brick" if (x+z) % 3 else "dressed")
    for i, x in enumerate((1, 4, 8, 11)):
        px(m, x, 2, 1+i % 2, x+(4 if i == 1 else 3), 3, 31-(i*2) % 3, "oak" if i % 2 else "dark_oak")
    px(m, 1, 3, 1, 15, 6, 31, "straw")
    # 草边长短不齐，从木板两侧支出来。
    for z in range(1, 31):
        a, b = int(roll(z, 3)*3), int(roll(z, 8)*3)
        if a:
            px(m, 2-a, 3+int(roll(z, 5)*2), z, 2, 7, z+1, "straw" if a < 2 else "wood_trim")
        if b:
            px(m, 14, 3+int(roll(z, 9)*2), z, 14+b, 7, z+1, "straw" if b < 2 else "wood_trim")
    for x in range(1, 15):
        if roll(x, 21) < .5:
            px(m, x, 3, 0, x+1, 7, 1, "straw")
        if roll(x, 27) < .5:
            px(m, x, 3, 31, x+1, 7, 32, "straw")
    for x in range(2, 14, 2):
        for z in range(1, 31, 3):
            h = 8 if roll(x, z, 2) < .72 else 7
            px(m, x, 6, z, x+2, h, z+3, "straw" if roll(x, z, 6) < .82 else "wood_trim")
    px(m, 2, 6, 6, 14, 8, 30, "straw")
    # 草捆扎的枕头，两道草绳。
    px(m, 2, 8, 2, 14, 11, 7, "straw")
    px(m, 1, 9, 3, 15, 10, 6, "wood_trim")
    for x in (4, 11):
        px(m, x, 8, 1.4, x+1, 11.4, 7.6, "rope")
    # 粗布从胸口盖到脚，垂下一角，补了两块深色的。
    px(m, 2, 8, 13, 14, 9, 30, "linen")
    px(m, 1, 5, 14, 2, 9, 29, "linen")
    px(m, 14, 6, 13, 15, 9, 30, "linen")
    px(m, 2, 8, 11, 14, 10, 13, "white")
    px(m, 4, 8, 17, 8, 9, 21, "indigo")
    px(m, 9, 8, 23, 13, 9, 26, "hide")
    for x, z in ((3, 18), (3, 20), (5, 16), (7, 21), (8, 24), (10, 26), (12, 22)):
        px(m, x, 8, z, x+1, 9, z+1, "wood_trim")
    return m


def fur():
    """半边圆木垫底，铺毡子和皮子。"""
    m = []
    for z in (2, 10, 19, 27):
        px(m, 0, 0, z, 16, 3, z+3, "bark")
        px(m, 0, 1, z+.4, 16, 2, z+2.6, "bark")
        for x in (0, 15.4):
            px(m, x, .5, z+.5, x+.6, 2.5, z+2.5, "wood_end")
    for i, x in enumerate((1, 4, 7, 10, 13)):
        px(m, x, 3, 1, x+2, 4, 31, "spruce" if i % 2 else "tower_pine")
    px(m, 1, 4, 1, 15, 6, 31, "felt")
    px(m, 1, 5, 1, 15, 6, 2, "felt_edge")
    px(m, 1, 5, 30, 15, 6, 31, "felt_edge")
    # 浅色大皮子铺满，毛边参差。
    px(m, 1, 6, 1, 15, 8, 31, "pelt")
    for z in range(2, 30):
        for x, side in ((1, -1), (15, 1)):
            n = int(roll(x, z, 7)*2.4)
            if n:
                a, b = sorted((x, x+side*min(n, 1)))
                px(m, a, 5+(n < 2), z, b, 8, z+1, "pelt")
    for x in range(2, 14, 2):
        for z in range(9, 13):
            if roll(x, z, 4) < .45:
                px(m, x, 8, z, x+1, 8.5, z+1, "pelt")
    # 深色皮毯盖在下半截，翻出一道浅色毛里。
    px(m, 1, 8, 14, 15, 9, 30, "hide")
    px(m, 0, 4, 15, 1, 9, 29, "hide")
    px(m, 15, 5, 14, 16, 9, 30, "hide")
    px(m, 1, 8, 12, 15, 10, 14, "pelt")
    px(m, 0, 6, 12, 1, 9.5, 14, "pelt")
    px(m, 15, 6, 12, 16, 9.5, 14, "pelt")
    for z in range(16, 29, 3):
        for x in range(2, 14, 3):
            if roll(x, z, 11) < .55:
                px(m, x, 8, z, x+2, 9, z+1, "hide_dark")
    # 卷起来的毡枕，两头扎皮绳。
    px(m, 2, 8, 2, 14, 12, 7, "felt")
    px(m, 2, 9, 1, 14, 11, 8, "felt")
    for x in (3, 12):
        px(m, x, 8, 1.4, x+1, 12.4, 7.6, "hide_dark")
    for x in (1.4, 14):
        px(m, x, 9, 3, x+.6, 11, 6, "felt_edge")
    return m


def rug():
    """夯土矮台，铺一条织花厚毯，毯边垂着流苏。"""
    m = []
    px(m, 1, 0, 1, 15, 6, 31, "clay_course")
    px(m, 0, 0, 0, 16, 1, 32, "sandstone")
    px(m, 0, 5, 0, 16, 7, 32, "wind_sill")
    # 毯子的边框、菱纹和中心条。
    px(m, 1, 7, 1, 15, 8, 31, "burgundy")
    px(m, 0, 3, 3, 1, 8, 29, "burgundy")
    px(m, 15, 3, 3, 16, 8, 29, "burgundy")
    for z in range(3, 29, 2):
        for x in (0, 15):
            px(m, x, 2, z, x+1, 3, z+1, "linen")
        for x in (0, 15):
            px(m, x, 5, z, x+1, 6, z+1, "brass")
    for a, b, mat in ((1, 2, "indigo"), (14, 15, "indigo"), (3, 4, "brass"), (12, 13, "brass")):
        px(m, a, 7, 9, b, 9, 30, mat)
    for a, b in ((2, 3), (13, 14), (4, 12)):
        px(m, a, 7, 9, b, 9, 30, "burgundy")
    for z, mat in ((9, "indigo"), (11, "brass"), (28, "brass"), (30, "indigo")):
        px(m, 1, 7, z, 15, 9, z+1, mat)
    for c in (16, 23):
        for k, w in enumerate((1, 2, 3, 2, 1)):
            z = c-2+k
            px(m, 8-w, 8, z, 8+w, 9, z+1, "indigo" if k != 2 else "linen")
            if w > 1:
                px(m, 9-w, 8, z, 7+w, 9, z+1, "brass" if k != 2 else "burgundy")
    for z in (13, 20, 26):
        for x in (5, 10):
            px(m, x, 8, z, x+1, 9, z+1, "linen")
    # 长圆枕，条纹布，两头收口。
    px(m, 2, 8, 2, 14, 12, 7, "indigo")
    px(m, 2, 9, 1, 14, 11, 8, "indigo")
    for x in (4, 7, 10):
        px(m, x, 7.6, 1.6, x+2, 12.4, 7.4, "linen" if x == 7 else "burgundy")
        px(m, x, 8.6, .6, x+2, 11.4, 8.4, "linen" if x == 7 else "burgundy")
    for x in (1, 14):
        px(m, x, 9, 3, x+1, 11, 6, "brass")
    return m


def bamboo():
    """竹架竹面的凉榻，铺一张草席，脚头叠着薄被。"""
    m = []
    for x in (1, 13):
        for z in (1, 15, 29):
            px(m, x, 0, z, x+2, 6, z+2, "wet_bamboo")
            px(m, x-.4, 2, z-.4, x+2.4, 3, z+2.4, "bamboo")
    for x in (1.5, 13.5):
        px(m, x, 1, 3, x+1, 2, 29, "wet_bamboo")
        px(m, x, 5, 0, x+1.4, 6.4, 32, "bamboo")
    for z in (1, 15.5, 30):
        px(m, 2, 4, z, 14, 5.4, z+1, "wet_bamboo")
    for x in range(0, 16, 2):
        px(m, x, 6, 0 if x % 4 else .6, x+1.4, 7, 32 if x % 4 else 31.4, "wet_bamboo" if x % 4 else "bamboo")
    px(m, .4, 5.4, 1, 15.6, 6.4, 31, "rain_wood")
    # 席子收了深色布边，看得出一格格的编纹。
    px(m, 1, 7, 1, 15, 8.4, 31, "straw")
    px(m, 1, 7, 1, 2, 8.5, 31, "green_cloth")
    px(m, 14, 7, 1, 15, 8.5, 31, "green_cloth")
    for z in range(2, 30, 2):
        for x in range(2, 14, 4):
            px(m, x+(z % 4), 8, z, x+2+(z % 4), 9, z+1, "bamboo" if (x+z) % 8 else "straw")
    # 竹枕。
    px(m, 3, 8, 2, 13, 11, 6, "bamboo")
    px(m, 3, 9, 1.6, 13, 10.4, 6.4, "wet_bamboo")
    for x in (3, 7.5, 12):
        px(m, x, 8, 1.4, x+1, 11.4, 6.6, "rain_wood")
    # 薄被叠成三折，搭在脚头。
    px(m, 1, 8, 20, 15, 9.4, 30, "green_cloth")
    px(m, 1, 9, 21, 15, 10.4, 29, "moss_cloth")
    px(m, 1, 9, 20.4, 15, 11, 22, "linen")
    px(m, 0, 5, 21, 1, 9.4, 29, "green_cloth")
    px(m, 15, 6, 20, 16, 9.4, 30, "green_cloth")
    for x in (3, 6, 9, 12):
        px(m, x, 10, 23, x+1, 10.7, 24, "linen")
        px(m, x+1, 10, 26, x+2, 10.7, 27, "linen")
    return m


BEDS = {"straw_way_bed": straw, "fur_way_bed": fur, "rug_way_bed": rug, "bamboo_way_bed": bamboo}


def halves(build):
    """北半格是床头，南半格是床脚。"""
    pieces = {pos: tuple(v) for pos, v in cells({"boxes": build()}).items()}
    if set(pieces) != {(0, 0, 0), (0, 0, 1)}:
        raise ValueError(f"铺位越出两格 {build.__name__} {sorted(pieces)}")
    return {"head": pieces[0, 0, 0], "foot": pieces[0, 0, 1]}


def whole(parts):
    """物品图标用整张床，前后各伸出半格。"""
    elements = []
    for half, shift in (("head", -8), ("foot", 8)):
        for e in parts[half]["elements"]:
            faces = {k: {a: b for a, b in f.items() if a != "cullface"} for k, f in e["faces"].items()}
            low, high = list(e["from"]), list(e["to"])
            low[2] += shift
            high[2] += shift
            elements.append({"from": low, "to": high, "faces": faces})
    textures = {**parts["foot"]["textures"], **parts["head"]["textures"]}
    return {"parent": "minecraft:block/block", "textures": textures, "elements": elements, "display": DISPLAY}


def export(out):
    """四种铺位的模型、方块状态和掉落。贴图和野外构件共用一套。"""
    for ident, build in BEDS.items():
        shapes = halves(build)
        roles = {b[6] for boxes in shapes.values() for b in boxes}
        materials = {r: {"id": "wayside_"+r, "opaque": True} for r in roles}
        for role in roles:
            out.put(ASSETS / f"textures/block/wayside/wayside_{role}.png", carve.texture(role))
        parts = {half: carve.native_model(boxes, materials, ident) for half, boxes in shapes.items()}
        states = {}
        for half, value in parts.items():
            out.json(ASSETS / f"models/block/way_bed/{ident}_{half}.json", value)
            for facing, turn in TURNS.items():
                states[f"facing={facing},part={half}"] = {"model": f"yuanxian:block/way_bed/{ident}_{half}", "y": turn}
        out.json(ASSETS / f"blockstates/{ident}.json", {"variants": states})
        out.json(ASSETS / f"models/item/{ident}.json", whole(parts))
        out.json(DATA / f"loot_table/blocks/{ident}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
            {"type": "minecraft:item", "name": "yuanxian:"+ident}], "conditions": [
                {"condition": "minecraft:block_state_property", "block": "yuanxian:"+ident, "properties": {"part": "head"}},
                {"condition": "minecraft:survives_explosion"}]}]})
