"""城门匾板与挑灯共用街市页表。北门相对南门旋转半周，字序随门转向。"""
from dataclasses import dataclass
from itertools import product

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from .street_details import UNIT
from .terrain import ROOT

FONT = ROOT / 'src/main/resources/assets/yuanxian/font/brush.ttf'


@dataclass
class Panel:
    position: list
    facing: str
    title: str
    lamp_offset: int
    # 东荒南关紧靠城界，挑灯挂在内退一格的翼墙上。
    recess: int = 0

    def check(self, cells, lighting):
        x, y, z = self.position
        if any(not cells.get((x+dx, y+dy, z)) for dx in range(-5, 6) for dy in range(3)):
            raise ValueError(('关匾被其他构件截断', self.title))
        front = z + (1-self.recess) * (1 if self.facing == 'south' else -1)
        if any(lighting.get((x+side*self.lamp_offset, y-5, front)) != 15 for side in (-1, 1)):
            raise ValueError(('门灯被其他构件遮挡', self.title))


def hang(world, field):
    for panel in world.gate_panels:
        x, y, z = panel.position
        # 谷口南关木廊以原木牌和匾背定位，最后用大匾替换木牌。
        if (x, y+1, z) in world.entities:
            if world.entities[x, y+1, z]['block'] != 'minecraft:dark_oak_wall_sign':
                raise ValueError(('城门匾位被其他方块实体占用', panel.title))
            del world.entities[x, y+1, z]
            world.set(x, y+1, z, 'minecraft:air')
        add_panel(field, panel)


def add_panel(field, panel):
    x, y, z = panel.position
    north = panel.facing == 'north'
    origin = np.array([x*UNIT+UNIT//2, y*UNIT, (z+int(north))*UNIT])
    pixels, flags, boxes = [], [], []

    def material(rgb, glyph=None, light=0):
        tile = Image.new('RGB', (32, 32), rgb)
        if glyph:
            draw = ImageDraw.Draw(tile)
            font = ImageFont.truetype(str(FONT), 29)
            a, b, c, d = draw.textbbox((0, 0), glyph, font=font)
            draw.text((16-(a+c)//2, 16-(b+d)//2), glyph, '#ffe6a4', font=font)
        pixels.append(np.asarray(tile))
        flags.append((light, int(bool(glyph))))
        return len(field['pixels'])+len(pixels)-1

    def box(left, bottom, back, width, height, depth, mat):
        if north:
            left, back = -left-width, -back-depth
        boxes.append([*(origin + [left, bottom, back]), width, height, depth, mat])

    wood = material('#492721')
    brass = material('#cfac6d')
    iron = material('#382a25')
    silk = material('#ffbf56', light=245)
    # 用内收的木座托住匾板，让铜边和字面与下方一格深的石檐齐平。
    relief, board = 4, 8
    face = UNIT-relief
    box(-336, 16, 0, 672, 160, face-board, wood)
    box(-352, 0, face-board, 704, 192, board, wood)
    for v in (7, 180):
        box(-344, v, face, 688, 5, relief, brass)
    for u in (-344, 339):
        box(u, 12, face, 5, 168, relief, brass)
    if len(panel.title) != 4:
        raise ValueError('城门横匾需要四字关名')
    for i, ch in enumerate(panel.title):
        box(-286+i*148, 32, face, 128, 128, relief, material('#492721', ch))

    # 灯罩比灯杆多探出八个单位；靠城界时把灯杆相应缩短。
    anchor = -panel.recess*UNIT
    mount = anchor-8 if panel.recess else anchor
    for side in (-1, 1):
        u = side*panel.lamp_offset*UNIT
        box(u-12, -203, anchor, 24, 22, 126+mount-anchor, wood)
        box(u-5, -249, mount+92, 10, 46, 10, iron)
        box(u-39, -260, mount+58, 78, 11, 78, iron)
        box(u-32, -354, mount+65, 64, 94, 64, silk)
        box(u-36, -364, mount+61, 72, 10, 72, iron)
        box(u-6, -390, mount+91, 12, 26, 12, brass)
        for dx, dz in product((-32, 28), (65, 125)):
            box(u+dx, -354, mount+dz, 4, 94, 4, wood)
    for name, extra in [('pixels', pixels), ('flags', flags), ('details', boxes)]:
        field[name] = np.concatenate((field[name], np.asarray(extra, dtype=field[name].dtype)))
