"""谷口南关两侧墙身的像素试样，仅供预览图集使用。"""
import numpy as np
from PIL import Image, ImageDraw

SIZE = 32
# 每层露出一格宽的长条石，第二层错缝。只用同一组明暗刻画凿边。
COURSES = ((0, -1), (14, 1))
PALETTES = {
    'body': ((84, 79, 70), (103, 97, 85), (129, 121, 106), (145, 136, 119)),
    'crown': ((96, 92, 82), (121, 115, 104), (150, 144, 130), (166, 159, 145)),
}


def tile(kind, size):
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
    return pixels.resize((size, size), Image.Resampling.NEAREST)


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
    return {'body': (body, wall, 'body'), 'coping': (coping, cap, 'crown'), 'parapet': (parapet, teeth, 'crown')}
