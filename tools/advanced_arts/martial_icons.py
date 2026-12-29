"""点将幡和真形拳。图标沿用战斗栏的 64 像素底稿，手臂与旗面按像素直接采样。"""
from io import BytesIO
from PIL import Image, ImageDraw

MARTIAL_ICONS = {"muster", "true_form_wolf", "true_form_tiger", "true_form_ape", "true_form_dragon"}


def draw_martial(d, kind):
    gold, cream, blue = "#ffc562", "#fff4c9", "#87dce9"

    def line(points, color, width=3):
        d.line(points, fill=color, width=width, joint="curve")

    if kind == "muster":
        for x, reach in ((10, 9), (40, 18), (53, 25)):
            line([(x, 55), (x + 3, reach)], "#3d8990", 3)
            d.polygon([(x, reach + 6), (x + 4, reach - 5), (x + 7, reach + 5)], fill=blue)
        line([(17, 61), (25, 8)], "#a76839", 6)
        line([(19, 58), (26, 8)], gold, 2)
        d.polygon([(19, 15), (27, 2), (31, 14), (24, 18)], fill=cream)
        d.polygon([(24, 15), (46, 19), (61, 30), (40, 32), (22, 42)], fill="#ee5034", outline=gold, width=3)
        d.polygon([(24, 36), (42, 28), (52, 29), (38, 31), (22, 41)], fill="#94263a")
        line([(29, 27), (36, 22), (41, 27), (35, 32), (29, 27)], cream)
    elif kind == "true_form_wolf":
        d.polygon([(8, 14), (23, 23), (33, 6), (36, 23), (51, 34), (56, 33),
                   (52, 45), (34, 48), (20, 58), (21, 46), (8, 49), (16, 33)], fill="#3b879e")
        line([(8, 14), (23, 23), (33, 6), (36, 23), (51, 34), (56, 33), (52, 45), (34, 48)], "#b6ffec", 4)
        d.polygon([(25, 26), (44, 35), (33, 36)], fill=gold)
        line([(32, 43), (40, 41), (52, 42)], cream, 2)
        for i in range(3):
            line([(4 + 5*i, 52 + i*3), (18 + 5*i, 37 + i*3)], "#dbfff4", 2)
    elif kind == "true_form_tiger":
        d.polygon([(7, 9), (19, 15), (32, 11), (45, 15), (57, 9), (54, 36),
                   (44, 50), (32, 57), (20, 50), (10, 36)], fill="#d36b32", outline=gold, width=3)
        for sign in (-1, 1):
            d.polygon([(32 + sign*18, 25), (32 + sign*4, 34), (32 + sign*12, 34)], fill=cream)
            d.polygon([(32 + sign*20, 37), (32 + sign*5, 42), (32 + sign*13, 50)], fill="#ffdf93")
            line([(32 + sign*17, 18), (32 + sign*8, 24)], "#492536", 4)
        for y in (15, 22):
            line([(26, y), (38, y)], "#4e2630", 3)
        line([(32, 13), (32, 28)], "#4e2630", 4)
        d.polygon([(24, 38), (40, 38), (32, 47)], fill="#391f30")
        line([(54, 32), (45, 45), (54, 44), (39, 60)], "#c6feff", 4)
    elif kind == "true_form_ape":
        for i in range(4):
            x = 9 + i * 11
            y = (19, 11, 8, 14)[i]
            d.rounded_rectangle((x, y, x+11, 33), radius=3, fill="#aa8962", outline=cream, width=3)
        d.polygon([(9, 28), (23, 23), (38, 31), (32, 38), (22, 36), (25, 48), (14, 43)],
                  fill="#d9ab66", outline=cream, width=3)
        d.polygon([(32, 38), (52, 32), (49, 45), (28, 46)], fill="#c89048")
        for sign in (-1, 1):
            line([(33, 51), (32 + sign*10, 51), (32 + sign*16, 57), (32 + sign*27, 55)], gold, 3)
            line([(32 + sign*23, 44), (32 + sign*28, 38)], "#fef9df", 3)
    elif kind == "true_form_dragon":
        d.arc((4, 11, 58, 59), 285, 555, fill="#3e90be", width=9)
        d.arc((7, 15, 56, 58), 320, 540, fill="#a2f1ff", width=3)
        d.arc((15, 21, 46, 48), 151, 430, fill="#48bcb6", width=6)
        d.polygon([(5, 25), (13, 8), (18, 17), (37, 5), (32, 17), (46, 22),
                   (38, 32), (28, 26), (18, 29), (14, 40)], fill="#3596aa", outline=blue, width=3)
        line([(17, 20), (29, 21), (33, 25)], gold, 4)
        line([(33, 31), (26, 37), (46, 39), (55, 29)], cream, 2)
    else:
        raise ValueError(kind)


def textures():
    def png(image):
        out = BytesIO()
        image.save(out, format="PNG")
        return out.getvalue()

    cloth = Image.new("RGBA", (32, 16))
    d = ImageDraw.Draw(cloth)
    d.polygon([(0, 0), (31, 7), (0, 15)], fill="#b52032", outline="#ffcb64")
    d.polygon([(1, 2), (28, 7), (14, 7), (3, 5)], fill="#ec4c2d")
    d.polygon([(1, 14), (23, 9), (12, 9), (7, 12)], fill="#711b36")
    d.line([(2, 0), (2, 14)], fill="#ffda81")
    d.polygon([(6, 7), (10, 3), (15, 7), (10, 12)], fill="#ffc253")
    d.polygon([(8, 7), (10, 5), (12, 7), (10, 9)], fill="#8c2533")
    d.point((10, 7), fill="#fff9cb")
    d.line([(17, 7), (22, 7)], fill="#ffe590")
    yield "muster_banner", png(cloth)

    marks = Image.new("RGBA", (8, 16))
    d = ImageDraw.Draw(marks)
    for i in (0, 3, 6):
        d.line([(i, 0), (i, 2), (i + 1, 3), (i + 1, 5)], fill="#51202c", width=2)
        d.line([(i, 1), (i + 1, 4)], fill="#ffbc58")
    d.polygon([(0, 7), (3, 4), (7, 7), (6, 10), (4, 13), (1, 10)], fill="#51202c")
    d.line([(1, 8), (3, 6), (5, 7), (4, 11), (2, 9)], fill="#ff983b")
    d.point((3, 8), fill="#ffed98")
    d.line([(0, 11), (4, 15), (7, 12)], fill="#8b2828")
    yield "beast_mark", png(marks)
