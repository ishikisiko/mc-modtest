"""青丘月泽：将湖底、近岸地貌和祠院合到同一套旋转施工列。"""

from math import hypot

from ... import components
from ...geometry import PALETTE
from . import basin
from .shore import BLOOM, LOTUS, SHIMMER, Courtyard, Y

# 原生石土填充湖岸，白梨树和迎客松只出现在作者指定的近岸林带。
SURFACES = {
    basin.CLIFF: "rock2",
    basin.SHALE: "shale",
    basin.CAP: "grass",
    basin.MOSS: "moss",
    basin.BARK: "log",
    basin.PINE: "needles",
    basin.LEAF: "pine",
    basin.SHADE: "pear_shade",
    basin.SNOW: "pear_bloom",
    basin.PETAL: "pear_bloom",
    basin.TRAIL: "pear_shade",
    basin.WATER: "water",
    basin.CREST: "water",
}


def landscape(model):
    # 只保存坡面的最上一层，下面的岩土由 ArenaPlacement 在本区块接回天然地层。
    blocks = model.blocks
    elevations = ((blocks >= basin.CLIFF) & (blocks <= basin.MOSS)).argmin(axis=1)
    grade = {}
    grid = {}
    for x in range(-model.extent, model.extent + 1):
        for z in range(-model.extent, model.extent + 1):
            distance = hypot(x, z)
            if distance > model.extent:
                continue
            ix, iz = x + basin.R, z + basin.R
            if distance <= model.radius:
                grade[x, z] = -1
                grid[x, -1, z] = "moon_water"
                continue
            height = int(elevations[iz, ix])
            grade[x, z] = height - 1
            if not height:
                grid[x, -1, z] = "moon_water"
            # 水帘、树冠和岸石有架空部分，保留它们之间真正的空格。
            column = blocks[iz, :, ix]
            base = max(0, height - 1)
            for offset in column[base:].nonzero()[0]:
                y = base + int(offset)
                grid[x, y, z] = SURFACES[column[y]]
            plant = model.plants.get((x, z))
            if not height and plant in (LOTUS, SHIMMER):
                grid.setdefault((x, 0, z), "pool_lily")
            elif plant and grid.get((x, height - 1, z)) == "grass":
                grid.setdefault(
                    (x, height, z), "pear_flower" if plant == BLOOM else "bank_grass"
                )
    return grade, grid


def architecture(model, grade, grid):
    scene = model.scene
    pieces = components.profiles(scene)
    for key in zip(*scene.cells.nonzero(), strict=True):
        y, z, x = map(int, key)
        pieces[x + scene.x0, y, z + scene.z0] = PALETTE[scene.cells[key] & 255][0]
    for (x, y, z), part in pieces.items():
        if (x, z) not in grade:
            raise ValueError(("青丘祠院构件越出山谷", x, y, z))
        if hypot(x, z) <= model.radius:
            raise ValueError(("青丘月泽湖心净空被占用", x, y, z))
        grid[x, y - Y, z] = part


def light_screen(grid, trigger):
    # 仅替换照壁上的奔狐石刻，底座和墙体的材质及碰撞保持不变。
    active = grid.copy()
    left, bottom, back, right, top, front = trigger
    for x in range(left, right + 1):
        for z in range(back, front + 1):
            for y in range(bottom, top + 1):
                pos = x, y, z
                part = grid.get(pos)
                if not isinstance(part, tuple):
                    continue
                profile, turn = part
                active[pos] = (
                    tuple(
                        (*box[:6], "blue", *box[7:])
                        if box[6] in {"marble", "pale"}
                        else box
                        for box in profile
                    ),
                    turn,
                )
    if active == grid:
        raise ValueError("九尾照壁缺少可点亮的刻纹")
    return active


def build(spec):
    model = Courtyard(spec["lake_radius"], spec["basin_radius"])
    grade, grid = landscape(model)
    architecture(model, grade, grid)
    return grade, grid, light_screen(grid, spec["trigger"])
