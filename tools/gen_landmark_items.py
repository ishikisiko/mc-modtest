"""地标产物的像素图、物品模型及中文名称。运行 python3 -m tools.gen_landmark_items [--check]。"""

import argparse
from io import BytesIO
import json
from pathlib import Path
from zipfile import ZipFile
from PIL import Image, ImageDraw
from tools.language_assets import language_text, load_language

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/yuanxian"


def vessel(tide):
    icon = Image.new("RGBA", (32, 32))
    pen = ImageDraw.Draw(icon)
    outline = "#182835"
    shadow, medium, light = ("#174376", "#247fa3", "#68e3ee") if tide else ("#17685d", "#31a77e", "#9af3bd")
    pen.rectangle((12, 1, 19, 7), outline)
    pen.rectangle((13, 2, 18, 6), "#925333")
    pen.rectangle((13, 2, 17, 3), "#df9953")
    pen.point((14, 4), "#ffc47b")
    pen.rectangle((11, 5, 20, 13), outline)
    pen.rectangle((12, 6, 19, 13), "#62898e")
    pen.rectangle((13, 6, 14, 12), "#ccffef")
    pen.rectangle((10, 5, 21, 8), outline)
    pen.rectangle((11, 6, 20, 7), "#b66837")
    pen.line((12, 6, 18, 6), "#ffde8d")
    # 巨盘口沿与天瓶长颈分别缩成扁壶、梨形瓶。
    widths = (
        [5, 8, 10, 11, 12, 13, 13, 13, 13, 13, 13, 12, 11, 10, 8, 6, 6]
        if tide
        else [5, 5, 5, 6, 7, 8, 9, 10, 11, 11, 11, 11, 11, 10, 10, 9, 8, 7, 6, 6]
    )
    for i, r in enumerate(widths):
        y = 30 - len(widths) + i
        pen.line((16 - r, y, 15 + r, y), outline)
        if i == len(widths) - 1:
            continue
        color = "#5b899b" if i < 4 else shadow
        pen.line((17 - r, y, 14 + r, y), color)
        if i < 4:
            pen.line((18 - r, y, 12 + r, y), "#93c4cb")
        elif i < len(widths) - 2:
            pen.line((18 - r, y, 11 + r, y), light if i == 4 else medium)
        if 1 <= i < 11:
            pen.line((18 - r, y, 19 - r, y), "#d5fff2")
        if 5 < i < len(widths) - 2:
            pen.point((13 + r, y), light)
    if tide:
        for x in (2, 25):
            pen.rectangle((x, 12, x + 4, 19), outline)
            pen.rectangle((x + 1, 13, x + 3, 18), "#b46838")
            pen.line((x + 1, 13, x + 3, 13), "#ffd881")
            pen.line((x + 2, 15, x + 2, 17), outline)
        for dy in (0, 4):
            pen.line(
                [(6, 20 + dy), (10, 20 + dy), (15, 17 + dy), (19, 17 + dy), (23, 19 + dy), (25, 19 + dy)], light, 2
            )
            pen.line([(8, 20 + dy), (12, 19 + dy), (15, 17 + dy), (18, 17 + dy)], "#e9fff9")
        pen.line([(17, 18), (17, 16), (20, 16), (20, 17)], "#c2fffd")
    else:
        pen.polygon([(16, 14), (21, 21), (21, 24), (18, 27), (14, 27), (11, 24), (11, 21)], shadow)
        pen.polygon([(16, 16), (20, 22), (20, 24), (17, 26), (14, 26), (12, 23)], light)
        pen.line([(16, 19), (14, 22), (14, 24)], "#f4ffda", 2)
    pen.rectangle((10, 9, 21, 11), "#613f31")
    pen.line((11, 10, 20, 10), "#e4a343")
    pen.line((12, 10, 15, 10), "#fff2a4")
    pen.polygon([(19, 10), (22, 12), (19, 15), (17, 12)], "#9b5129")
    pen.rectangle((18, 11, 20, 13), "#ffcf67")
    pen.point((19, 11), "#fffee2")
    for x, y in ((5, 7), (26, 4 if not tide else 7)):
        pen.line((x - 1, y, x + 1, y), "#ffe49a")
        pen.line((x, y - 2, x, y + 2), "#faf5d4")
    return icon


def stew():
    icon = Image.new("RGBA", (32, 32))
    pen = ImageDraw.Draw(icon)
    for x, y in ((8, 5), (15, 2), (22, 4)):
        pen.line([(x, y + 6), (x + 2, y + 4), (x, y + 2), (x + 1, y)], "#ece3c8", 2)
        pen.line((x, y + 6, x + 1, y + 5), "#b3a588")
    pen.rectangle((9, 25, 22, 29), "#2e2e33")
    pen.rectangle((10, 26, 21, 28), "#996040")
    pen.line((11, 28, 17, 28), "#eab462")
    for y, r in enumerate((15, 15, 14, 14, 13, 13, 12, 11, 10, 9, 7), 16):
        pen.line((16 - r, y, 15 + r, y), "#242e35")
        if r > 7:
            pen.line((17 - r, y, 14 + r, y), "#29515b")
            pen.line((18 - r, y, 16 + r // 3, y), "#458489")
            pen.line((20 - r, y, 21 - r, y), "#72aca1")
    for box, color in [((1, 10, 30, 21), "#372a29"), ((2, 11, 29, 20), "#e6a852"), ((4, 12, 27, 19), "#9b4026")]:
        pen.ellipse(box, color)
    pen.pieslice((4, 12, 27, 19), 90, 270, "#e99639")
    for x, y, color in [
        (6, 14, "#ffe29a"),
        (10, 16, "#d15a2c"),
        (11, 12, "#8d4832"),
        (16, 14, "#ffc470"),
        (21, 13, "#cf592d"),
        (18, 17, "#ee8143"),
        (23, 16, "#ffce6e"),
    ]:
        pen.rectangle((x, y, x + 3, y + 1), color)
        pen.line((x, y, x + 1, y), "#fff2bc")
    pen.line([(16, 12), (14, 14), (17, 17), (15, 19)], "#f6db84", 2)
    for x, y in ((8, 13), (13, 17), (20, 15), (23, 13)):
        pen.rectangle((x, y, x + 1, y + 1), "#4e7839")
        pen.point((x, y), "#b4dd52")
    pen.line([(5, 21), (11, 23), (20, 23), (26, 21)], "#e1a448")
    pen.line((7, 22, 10, 23), "#ffe38b")
    return icon


def assets():
    names = {"heavenly_dew": "天露", "tide_spirit_water": "定潮灵水", "double_warm_meal": "双味暖膳"}
    words = {"item.yuanxian." + key: value for key, value in names.items()}
    words.update(
        {"block.yuanxian.capital_landmark_surface": "地标构件", "block.yuanxian.capital_landmark_display": "地标核心"}
    )
    with ZipFile(ROOT / "blueprints/province_capitals/renovation/landmarks.zip") as archive:
        for key, landmark in json.loads(archive.read("index.json"))["regions"].items():
            words["landmark.yuanxian." + key] = landmark["name"]
    for key, image in zip(names, (vessel(False), vessel(True), stew())):
        buf = BytesIO()
        image.save(buf, "PNG")
        yield ASSETS / "textures/item" / (key + ".png"), buf.getvalue()
        model = {"parent": "minecraft:item/generated", "textures": {"layer0": "yuanxian:item/" + key}}
        yield ASSETS / "models/item" / (key + ".json"), (json.dumps(model, indent=2) + "\n").encode()
    lang = ASSETS / "lang/zh_cn.json"
    original = load_language(lang.read_text(encoding="utf-8"))
    yield lang, language_text(original, original | words).encode()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    for path, payload in assets():
        if args.check:
            if not path.exists() or path.read_bytes() != payload:
                raise SystemExit("地标资源与生成器不符：" + str(path))
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(payload)
