"""泉驿城的露台从院边上去。上层客楼、香市和药堂各有独立的上人位置。"""

from tools.architecture_kit import Frame, Piece
from tools.province_capitals.regional.v2.common import props

from .roofs import rect


def flight(h, x, y, z, *, west=False):
    steps = h.storey
    for side in (0, 1):
        for i in range(steps):
            u, v = (x - i, z + side) if west else (x + side, z - i)
            for k in range(i):
                h.set((u, y + k, v), "minecraft:cut_sandstone")
            h.set(
                (u, y + i, v),
                props(
                    "minecraft:sandstone_stairs",
                    facing="west" if west else "north",
                    half="bottom",
                    shape="straight",
                    waterlogged=False,
                ),
            )
        landing = (x - steps, y + steps, z + side) if west else (x + side, y + steps, z - steps)
        if h.blocks[landing] != Piece("sandstone", "coping").state():
            raise ValueError(("楼梯没有落在露台边沿", h.key, landing))
        del h.blocks[landing]
        h.roof.remove(landing)
        h.stands.add(landing)


def shade(h, x, y, z, radius, depth):
    frame = Frame()
    for u in (x - radius, x + radius):
        for v in (z - depth, z + depth):
            frame.column(u, v, y, y + 3)
    for v in (z - depth, z + depth):
        for u in range(x - radius + 1, x + radius):
            frame.put(u, y + 3, v, "cedar", "lintel" if u == x else "beam")
        frame.put(x, y + 2, v, "lantern", "lamp")
    for i, j in rect(x - radius - 1, z - depth - 1, x + radius + 1, z + depth + 1):
        edge = abs(j - z) == depth + 1
        frame.put(
            i, y + 4, j, "canvas" if edge else "indigo", "valance" if edge else "canopy", 2 if j < z else 0
        )
    for p, piece in frame.pieces.items():
        h.set(p, piece.state(), cover=True)


def tea(h, x, y, z, turn=0):
    h.set((x, y, z), Piece("oak", "table", turn).state(), decor=True)
    for side in (-1, 1):
        h.set((x + side * turn, y, z + side * (1 - turn)), Piece("cedar", "bench", turn).state(), decor=True)


def sun_court(h):
    # 平顶高出砂岩壁一圈腰线，外角加望柱。原下层门和室内楼梯在原位。
    for p in sorted(h.roof):
        x, y, z = p
        if h.blocks[p] != Piece("sandstone", "coping").state():
            continue
        h.blocks[x, y - 1, z] = Piece("sandstone", "band").state()
        if any((x + i, y - 1, z) not in h.blocks for i in (-1, 1)) and any(
            (x, y - 1, z + i) not in h.blocks for i in (-1, 1)
        ):
            h.blocks[p] = Piece("sandstone", "cornice").state()
            h.set((x, y + 1, z), Piece("sandstone", "coping").state(), cover=True)
    if h.role == "inn":
        flight(h, 16, 0, 20)
        flight(h, 19, 5, 4, west=True)
        shade(h, 25, 5, 10, 4, 3)
        tea(h, 23, 5, 10)
        tea(h, 27, 5, 10)
        tea(h, 7, 10, 14, 1)
        tea(h, 7, 10, 20, 1)
        for x, z in ((18, 11), (29, 17), (4, 25), (11, 9)):
            h.set((x, 10 if x <= 14 else 5, z), h.ware("矮陶盆花"), decor=True)
    elif h.role == "market":
        flight(h, 25, 0, 10, west=True)
        tea(h, 8, 5, 9)
        tea(h, 12, 5, 9)
        shade(h, 24, 5, 4, 3, 2)
        for x in range(22, 27):
            h.set((x, 5, 4), h.ware("卷毯"), decor=True)
    elif h.role == "apothecary":
        flight(h, 11, 0, 13)
        tea(h, 10, 5, 4)
        for z in (10, 14):
            for x in range(15, 22):
                h.set((x, 5, z), Piece("pine", "cabinet").state(), decor=True)
                h.set((x, 6, z), h.ware("彩釉小瓶" if x % 3 == 0 else "香 · 陈列"), decor=True)
    elif h.role == "smith":
        flight(h, 23, 0, 16)
        tea(h, 8, 5, 8, 1)
        for x, z in ((6, 13), (9, 13), (5, 14), (10, 14)):
            h.set((x, 5, z), Piece("logs", "logs").state(), decor=True)
        # 透气的方形风塔和封檐，四边留竖缝。
        for x, z in rect(17, 4, 20, 7):
            if x not in (17, 20) and z not in (4, 7):
                continue
            for k in range(5, 9):
                turn = int(x in (17, 20))
                corner = x in (17, 20) and z in (4, 7)
                block = "minecraft:cut_sandstone" if corner else Piece("sandstone", "slit", turn).state()
                h.set((x, k, z), block, cover=True)
        for x, z in rect(16, 3, 21, 8):
            h.set((x, 9, z), Piece("sandstone", "cornice").state(), cover=True)
    elif h.role == "warehouse":
        # 货栈卸货口保持整幅通行，梯子固定在东厢实体墙上。
        for y in range(5):
            h.blocks[18, y, 16] = "minecraft:cut_sandstone"
            h.set((17, y, 16), "minecraft:ladder[facing=west,waterlogged=false]")
        del h.blocks[18, 5, 16]
        h.roof.remove((18, 5, 16))
        h.stands.add((18, 5, 16))
        shade(h, 5, 5, 15, 2, 3)
        for x, z in rect(4, 14, 6, 16):
            h.set((x, 5, z), h.ware("卷毯"), decor=True)
        tea(h, 17, 5, 5)
