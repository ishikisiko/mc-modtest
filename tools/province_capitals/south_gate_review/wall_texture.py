"""谷口南关两侧墙身的像素试样，仅供预览图集使用。"""
import numpy as np
from PIL import Image, ImageDraw

SIZE = 32
# 墙身每层露出一格宽的长条石，第二层错缝。旧稿也用它处理墙顶。
COURSES = ((0, -1), (14, 1))
PALETTES = {
    'body': ((84, 79, 70), (103, 97, 85), (129, 121, 106), (145, 136, 119)),
    'crown': ((96, 92, 82), (121, 115, 104), (150, 144, 130), (166, 159, 145)),
}


def coursed_tile(kind):
    joint, shadow, face, edge = PALETTES[kind]
    pixels = Image.new('RGB', (SIZE, SIZE))
    course_height = SIZE // 2
    for row, (offset, tone) in enumerate(COURSES):
        for y in range(course_height):
            for x in range(SIZE):
                inset = min(x - 1, SIZE - x - 1)
                if y == 0 or x == 0 or (y == 1 and inset == 0):
                    color, delta = joint, 0
                elif y == course_height - 1 or x == SIZE - 1:
                    color, delta = shadow, tone
                elif y == 1 or (y == 2 and inset >= 2):
                    color, delta = edge, tone
                else:
                    # 宽而浅的凿痕在近处可辨，远处读到的是连续的条石。
                    color, delta = face, tone
                    if 6 <= y <= 8 and 15 - 6*row + y % 2 <= x < 27 - 4*row - (y == 6):
                        delta -= 8
                    if 10 + row <= y <= 12 + row and 3 + 13*row + y % 2 <= x < 12 + 13*row:
                        delta += 6
                pixels.putpixel(((x + offset) % SIZE, row*course_height + y), tuple(c+delta for c in color))
    return pixels


def coping_side(join):
    """边缘连续出线，中间整面切平；只有每两格的接头带一道竖缝。"""
    face = (151, 145, 132)
    pixels = Image.new('RGB', (SIZE, SIZE), face)
    draw = ImageDraw.Draw(pixels)
    draw.rectangle((0, 0, 31, 1), fill=(171, 164, 150))
    draw.rectangle((0, 2, 31, 5), fill=(160, 153, 140))
    draw.rectangle((0, 25, 31, 27), fill=(132, 126, 114))
    draw.rectangle((0, 28, 31, 31), fill=(111, 106, 96))
    draw.rectangle((8, 13, 24, 14), fill=(147, 141, 129))
    draw.rectangle((10, 15, 21, 15), fill=(147, 141, 129))
    if join:
        draw.line((0, 1, 0, 31), fill=(105, 100, 91))
        draw.line((1, 6, 1, 24), fill=(139, 134, 122))
    return pixels


def dressed_stone(top):
    """垛口每格一块方石，保留完整石面；上面不沿用压顶石侧边的亮线。"""
    pixels = Image.new('RGB', (SIZE, SIZE), (153, 147, 135) if top else (149, 143, 131))
    draw = ImageDraw.Draw(pixels)
    draw.rectangle((2, 2, 29, 2), fill=(161, 155, 143))
    draw.line((31, 1, 31, 31), fill=(111, 106, 96))
    draw.line((30, 3, 30, 30), fill=(134, 128, 116))
    draw.line((1, 31, 31, 31), fill=(111, 106, 96))
    draw.line((3, 30, 30, 30), fill=(134, 128, 116))
    draw.polygon([(5, 5), (12, 5), (12, 6), (9, 6), (9, 8), (5, 8)], fill=(144, 138, 125))
    draw.polygon([(17, 22), (26, 22), (26, 24), (21, 24), (21, 25), (17, 25)], fill=(156, 150, 138))
    return pixels


def tile(kind, size):
    if kind in PALETTES:
        pixels = coursed_tile(kind)
    elif kind in ('coping', 'coping_joint'):
        pixels = coping_side(kind == 'coping_joint')
    elif kind in ('parapet', 'top'):
        pixels = dressed_stone(kind == 'top')
    else:
        raise ValueError(f'未定义的城墙贴图：{kind}')
    return pixels.resize((size, size), Image.Resampling.NEAREST)


def trial_slots(faces):
    """每项依次给出原方块、占格、上一稿材面、新侧面及可选的新顶面。"""
    code, body = faces['body']
    yield code, body, 'body', 'body', None
    code, cap = faces['coping']
    x, _, z = cap.shape
    join = (np.arange(x)[:, None, None] + np.arange(z)[None, None, :]) % 2 == 0
    yield code, cap & join, 'crown', 'coping_joint', 'top'
    yield code, cap & ~join, 'crown', 'coping', 'top'
    code, teeth = faces['parapet']
    yield code, teeth, 'crown', 'parapet', 'top'


def wall_cells(volume, bounds_origin, gate_x, gate_half_width, points, *, body, coping, parapet):
    """按正式墙线找墙身及其上方的墙帽、垛口。相同方块在其他位置照旧。"""
    x0, z0 = bounds_origin
    w, _, d = volume.shape
    line = Image.new('1', (w, d))
    ImageDraw.Draw(line).line([(x-x0, z-z0) for x, z in points], fill=1, width=3, joint='curve')
    columns = np.array(line, dtype=bool).T.copy()
    # 两端与门台搭接的列仍按实际墙身方块识别，避免留一条旧墙皮。
    columns[gate_x-gate_half_width+1:gate_x+gate_half_width] = False
    # 西侧 x=64 角台挑檐到 x=67；试样从角台旁的墙段开始。
    columns[:max(0, 68-x0)] = False
    wall = columns[:, None, :] & (volume == body)
    cap = np.zeros_like(wall)
    cap[:, 1:, :] = (volume[:, 1:, :] == coping) & wall[:, :-1, :]
    teeth = np.zeros_like(wall)
    teeth[:, 1:, :] = (volume[:, 1:, :] == parapet) & cap[:, :-1, :]
    if any(not mask.any() for mask in (wall, cap, teeth)):
        raise ValueError('试放范围内缺少实际城墙、墙帽或垛口')
    return {'body': (body, wall), 'coping': (coping, cap), 'parapet': (parapet, teeth)}
