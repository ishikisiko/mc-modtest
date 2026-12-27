#!/usr/bin/env python3
"""生成搭建终端的像素图标、界面外框和中文名称。"""

import argparse
from io import BytesIO
import json
from pathlib import Path

from PIL import Image, ImageDraw

from tools.language_assets import language_text, load_language

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/yuanxian"

ICON = (
    "................",
    ".......DDD......",
    ".....DgggbD.....",
    "....DggbbgbD....",
    "...DgbtttbgbD...",
    "..DgbtjjktbgbD..",
    "..DbtjjklktbbD..",
    ".DgbtjllkttgbD..",
    ".DbbtkktttgbbD..",
    ".DgbbtttgbbbbD..",
    "..DgbgbbbgddD...",
    "..DbgbgddddD....",
    "...DbddddbD.....",
    "....DDDbdD......",
    ".......DD.......",
    "................",
)
PIXELS = {
    "D": "#192423", "g": "#bf9460", "b": "#836047", "d": "#4a4035",
    "t": "#294740", "j": "#5c9d81", "k": "#38755f", "l": "#b7e4a8",
}
LANG = {
    "item.yuanxian.array_terminal": "多方块搭建终端",
    "tooltip.yuanxian.array_terminal": "对准丹炉炉心、炼器鼎阵枢或乾坤核心右键。潜行右键可标记乾坤核心。",
    "screen.yuanxian.array_terminal.alchemy.1": "青铜丹炉阵",
    "screen.yuanxian.array_terminal.alchemy.2": "回焰丹炉",
    "screen.yuanxian.array_terminal.alchemy.3": "凝露丹炉",
    "screen.yuanxian.array_terminal.unformed": "未成型",
    "screen.yuanxian.array_terminal.current": "当前 %s",
    "screen.yuanxian.array_terminal.list": "用料清单",
    "screen.yuanxian.array_terminal.build": "搭建",
    "screen.yuanxian.array_terminal.built": "已搭建",
    "screen.yuanxian.array_terminal.formed_view": "看成形外观",
    "screen.yuanxian.array_terminal.layout_view": "看组件摆位",
    "screen.yuanxian.array_terminal.turn": "拖动转动视角",
    "screen.yuanxian.array_terminal.pending": "本次待放",
    "screen.yuanxian.array_terminal.whole": "整座用量",
    "screen.yuanxian.array_terminal.stock_counts": "背包 %s / 需 %s",
    "screen.yuanxian.array_terminal.installed_counts": "已装 %s / 共 %s",
    "screen.yuanxian.array_terminal.material_details": "%s　%s",
    "screen.yuanxian.array_terminal.installed": "这一级的构件已装齐",
    "screen.yuanxian.array_terminal.site_total": "已装 / 需用",
    "screen.yuanxian.array_terminal.stock_total": "背包 / 需放",
    "screen.yuanxian.array_terminal.status.loading": "正在核对",
    "screen.yuanxian.array_terminal.status.ready": "材料齐全",
    "screen.yuanxian.array_terminal.status.complete": "炉体已成型",
    "screen.yuanxian.array_terminal.status.short": "背包缺少构件",
    "screen.yuanxian.array_terminal.status.blocked": "标记格有方块",
    "screen.yuanxian.array_terminal.status.occupied": "有生物占阵位",
    "screen.yuanxian.array_terminal.status.unloaded": "阵位区块未加载",
    "screen.yuanxian.array_terminal.status.forbidden": "阵位无法放置",
    "screen.yuanxian.array_terminal.status.shared": "阵位与其他炉阵重叠",
    "screen.yuanxian.array_terminal.status.rejected": "搭建已取消",
}


def png(image):
    result = BytesIO()
    image.save(result, format="PNG", optimize=True)
    return result.getvalue()


def icon():
    image = Image.new("RGBA", (16, 16))
    for y, line in enumerate(ICON):
        if len(line) != image.width:
            raise ValueError("终端图标每行须为 16 像素")
        for x, pixel in enumerate(line):
            if pixel != ".":
                ImageDraw.Draw(image).point((x, y), PIXELS[pixel])
    return image


def case():
    image = Image.new("RGBA", (32, 32))
    draw = ImageDraw.Draw(image)
    outline = [(4, 0), (27, 0), (29, 2), (31, 4), (31, 27), (29, 29), (27, 31), (4, 31),
               (2, 29), (0, 27), (0, 4), (2, 2)]
    draw.polygon(outline, fill="#111b1d")
    draw.rectangle((3, 3, 28, 28), fill="#2d3637")
    draw.rectangle((5, 2, 26, 3), fill="#bdad86")
    draw.rectangle((4, 4, 27, 5), fill="#4d5e5b")
    draw.rectangle((2, 5, 3, 26), fill="#788379")
    draw.rectangle((28, 5, 29, 26), fill="#414744")
    draw.rectangle((4, 27, 27, 28), fill="#1c2526")
    draw.rectangle((5, 29, 26, 29), fill="#736b57")
    clips = [
        ((4, 2), (8, 2), "#8e7451"), ((3, 3), (9, 3), "#c5a06b"), ((2, 4), (6, 4), "#d1ab72"),
        ((2, 5), (2, 8), "#a68659"), ((3, 5), (3, 7), "#a8875b"), ((4, 5), (5, 5), "#4a4034"),
    ]
    for mirror_x in (False, True):
        for mirror_y in (False, True):
            for a, b, color in clips:
                draw.line(tuple((31 - x if mirror_x else x, 31 - y if mirror_y else y)
                                for x, y in (a, b)), fill=color)
    return image


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    check = parser.parse_args().check
    language = ASSETS / "lang/zh_cn.json"
    current = load_language(language.read_text(encoding="utf-8"))
    from tools.held_gear.relics import accessory
    held, model = accessory("array_terminal", "yuanxian:item/array_terminal")
    meta = {"gui": {"scaling": {"type": "nine_slice", "width": 32, "height": 32, "border": 10}}}
    outputs = {
        **{name.removeprefix("assets/yuanxian/"): data for name, data in held.items()},
        "lang/zh_cn.json": language_text(current, current | LANG).encode("utf-8"),
        "models/item/array_terminal.json": (json.dumps(model, indent=2) + "\n").encode(),
        "textures/item/array_terminal.png": png(icon()),
        "textures/gui/sprites/array_terminal/case.png": png(case()),
        "textures/gui/sprites/array_terminal/case.png.mcmeta": (json.dumps(meta, indent=2) + "\n").encode(),
    }
    for name, expected in outputs.items():
        path = ASSETS / name
        if check:
            if not path.is_file() or path.read_bytes() != expected:
                raise SystemExit(f"生成结果不同：{path}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            if not path.exists() or path.read_bytes() != expected:
                path.write_bytes(expected)


if __name__ == "__main__":
    main()
