"""将已有的基础功法山水图制成横卷右端的淡墨纹样。"""
import argparse
from io import BytesIO
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
GUI = ROOT / 'src/main/resources/assets/yuanxian/textures/gui'
SOURCE = GUI / 'cultivation/technique_scroll/basic.png'
TARGET = GUI / 'story/dialogue_landscape.png'


def artwork():
    with Image.open(SOURCE) as source:
        image = source.convert('RGB').crop((165, 112, 560, 364)).resize((256, 128), Image.Resampling.LANCZOS)
    top, bottom = (243, 232, 205), (229, 212, 173)
    for y in range(image.height):
        t = (1 + (y + .5) * 88 / image.height) / 90
        paper = tuple(a + (b - a) * t for a, b in zip(top, bottom))
        for x in range(image.width):
            fade = min(1, x / 152)
            ink = .56 * fade * fade * (3 - 2 * fade)
            painting = image.getpixel((x, y))
            image.putpixel((x, y), tuple(round(a + (b - a) * ink) for a, b in zip(paper, painting)))
    stream = BytesIO()
    image.save(stream, format='PNG')
    return stream.getvalue()


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    args = parser.parse_args()
    data = artwork()
    if args.check:
        if not TARGET.exists() or TARGET.read_bytes() != data:
            parser.exit(1, f'{TARGET} 需要重新生成\n')
    else:
        TARGET.parent.mkdir(parents=True, exist_ok=True)
        TARGET.write_bytes(data)
