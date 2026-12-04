"""拓符阵操作面板和可动部件的 GUI 像素画。图中的槽位由容器实际绘制。"""
import random


def rgb(value):
    return tuple(bytes.fromhex(value))


def rectangle(im, x1, y1, x2, y2, color):
    im.rectangle((x1, y1, x2, y2), fill=rgb(color))


def bevel(im, x, y, right, bottom, face, top, shadow):
    rectangle(im, x, y, right, bottom, shadow)
    rectangle(im, x, y, right - 1, bottom - 1, top)
    rectangle(im, x + 1, y + 1, right - 1, bottom - 1, face)


def roller(im, x, y, w):
    for dy, color in enumerate(('44372f', '996f49', 'eed0a0', 'cba16d', '97704a', '553e30')):
        rectangle(im, x, y + dy, x + w - 1, y + dy, color)
    for end in (x, x + w - 3):
        bevel(im, end, y - 1, end + 2, y + 6, '68646a', 'c6bbb0', '33313a')


def chassis(raster, style):
    im = raster(310, 149)
    face, rim, dark, lip, trim = {
        'iron': ('b6b3ad', 'dcd8cf', '363a42', '75777b', '515760'),
        'paper': ('e8dfc9', 'f7eed6', '5c4b41', 'a8997c', '87715b'),
        'wood': ('5e483c', '9a775a', '322922', '4b392f', '443b35'),
    }[style]
    rectangle(im, 44, 5, 264, 144, dark)
    rectangle(im, 42, 7, 266, 142, dark)
    bevel(im, 44, 7, 264, 142, face, rim, lip)
    rectangle(im, 45, 8, 263, 21, face)
    rng = random.Random(733)
    grain = {'iron': 'b2afa9', 'paper': 'e1d7c0', 'wood': '694f3e'}[style]
    for _ in range(470 if style == 'wood' else 190):
        x, y = rng.randrange(47, 260), rng.randrange(9, 140)
        rectangle(im, x, y, min(x + rng.randrange(1, 10), 261), y, grain)
    # A folded rim follows the outside of the machine, clear of the inventory.
    rectangle(im, 44, 22, 264, 22, lip)
    rectangle(im, 45, 23, 263, 23, rim)
    for x, y in ((46, 9), (259, 9), (46, 136), (259, 136)):
        bevel(im, x, y, x + 2, y + 2, lip, rim, dark)
    # The two material lines terminate at the die. Their pockets hold real item stacks.
    for cy in (49, 74):
        rectangle(im, 96, cy - 1, 106, cy + 1, lip)
        im.polygon([(102,cy-4),(107,cy),(102,cy+4)],fill=rgb(lip))
    rectangle(im, 127, 49, 134, 49, trim)
    rectangle(im, 131, 49, 131, 74, trim)
    rectangle(im, 127, 74, 131, 74, trim)
    # The central steel bed carries the movable die, with two copper rollers.
    bevel(im, 135, 28, 178, 82, trim, dark, rim)
    bevel(im, 138, 32, 175, 79, '444348', 'a49c8e', '302f34')
    bevel(im, 141, 36, 172, 75, '737273', '36373c', 'aea69a')
    roller(im, 137, 31, 39)
    roller(im, 137, 74, 39)
    # Fixed axle for the lever, and the sheet metal discharge rail below.
    bevel(im, 239, 37, 256, 72, trim, dark, rim)
    bevel(im, 242, 41, 253, 69, '413b38', '28282b', '9b9281')
    rectangle(im, 155, 83, 157, 89, lip)
    rectangle(im, 58, 101, 249, 104, dark)
    rectangle(im, 59, 101, 248, 101, rim)
    rectangle(im, 60, 102, 247, 103, lip)
    rectangle(im, 52, 138, 257, 139, lip)
    return im


def lever(raster, running):
    im = raster(22, 34)
    ax, ay = 11, 18
    tx, ty = (15, 4) if running else (5, 27)
    im.ellipse((7,14,15,22), fill=rgb('b89772'), outline=rgb('332f30'))
    im.line((ax,ay,tx,ty), fill=rgb('302b2a'), width=4)
    im.line((ax,ay,tx,ty), fill=rgb('c5a27c'), width=2)
    bevel(im, tx-3, ty-2, tx+5, ty+2, 'ab573c', 'e69661', '4b302b')
    rectangle(im, tx-1, ty-1, tx+2, ty-1, 'e3a26c')
    return im


def gear(raster):
    im = raster(18,18)
    mask = ('......##......','..##..##..##..','..##########..','...##....##...',
            '..##..##..##..','###..####..###','###..####..###','..##..##..##..',
            '...##....##...','..##########..','..##..##..##..','......##......')
    for y,row in enumerate(mask):
        for x,c in enumerate(row):
            if c=='#':
                im.point((x+2,y+4),rgb('433d3c'))
    for y,row in enumerate(mask):
        for x,c in enumerate(row):
            if c=='#':
                im.point((x+2,y+3),rgb('e3c28f' if y<4 else 'bc936c' if y<8 else '967459'))
    return im


def outputs(directory, raster, png):
    result = {directory/f'console_{style}.png': png(chassis(raster, style))
              for style in ('iron', 'paper', 'wood')}
    for state, running in (('up', True), ('down', False)):
        result[directory/f'lever_{state}.png'] = png(lever(raster, running))
    result[directory/'feed_gear.png'] = png(gear(raster))
    return result
