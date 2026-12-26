"""招幌和认兽板共用一张图集，字画不增加盒子或碰撞。"""
from io import BytesIO
from math import ceil, sqrt

from PIL import Image, ImageDraw

from tools.architecture_kit.catalogue import LETTERS, PRINTS
from tools.tianheng.components import ASSETS

from .joinery import BIG, GLYPHS


PICTURES = {
    "halo": """
.....###.....
...##.#.##...
..#...#...#..
.#..#...#..#.
.#.#..#..#.#.
#..#..#..#..#
###.#####.###
#..#..#..#..#
.#.#..#..#.#.
.#..#...#..#.
..#...#...#..
...##.#.##...
.....###.....""",
    "deer": """
..#.#.........
#.##..........
.##...........
.###..........
#####.........
..############
...##########.
...##########.
...#.#....#.#.
...#.#....#.#.
...#.#....#.#.""",
    "boar": """
.....####.....
...########...
..###########.
.############.
##############
#.###########.
...#.#...#.#..
...#.#...#.#..""",
    "crane": """
.##.......
#.#.......
..#.......
..#.......
..######..
...#######
....####..
.....#....
.....#....
....##....""",
}


def board_sheet(out):
    size, margin = 32, 4
    stride = size + 2 * margin
    cards = PRINTS | LETTERS
    columns = ceil(sqrt(len(cards)))
    rows = ceil(len(cards)/columns)
    paper = (225, 203, 156)
    sheet = Image.new("RGB", (stride*columns, stride*rows), paper)
    draw = ImageDraw.Draw(sheet)
    name = "block/wayside/notice_sheet"
    lettering = {}
    for i, (key, title) in enumerate(cards.items()):
        font = BIG if key in LETTERS else GLYPHS
        pattern = PICTURES[key].strip().splitlines() if key in PICTURES else font[title].split("/")
        x, y = i % columns * stride + margin, i // columns * stride + margin
        left = x + size//2 - max(map(len, pattern))
        top = y + size//2 - len(pattern)
        ink = (129, 48, 33) if key in ("tea", "halo") else (71, 48, 31)
        if key in LETTERS:
            draw.rectangle((x-margin, y-margin, x+size+margin-1, y+size+margin-1), fill=(67, 72, 72))
            ink = (213, 212, 192)
        for j, row in enumerate(pattern):
            for k, symbol in enumerate(row):
                if symbol == "#":
                    a, b = left+2*k, top+2*j
                    draw.rectangle((a, b, a+1, b+1), fill=ink)
        lettering["yuanxian:block/wayside/wayside_print_" + key] = dict(
            texture="yuanxian:" + name, rect=[x, y, size, size, sheet.width, sheet.height])
    data = BytesIO()
    sheet.save(data, "PNG", optimize=True)
    out.put(ASSETS / "textures" / (name + ".png"), data.getvalue())
    return lettering
