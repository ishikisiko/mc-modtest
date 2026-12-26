"""各房直接用建材起柜、支桌、立屏。同一排的脚点和隔间由房间图纸指定。"""
from tools.architecture_kit import Frame
from tools.architecture_kit.drawing import ALONG, eave_ring, skirt


def library(f, x, y, z, wood, bays):
    """以转轴为中心，四面各一间或三间。大柜的屋面在檐内再收一层瓦。"""
    if bays not in (1, 3):
        raise ValueError(("书柜开间数无效", bays))
    r = (bays+1)//2
    cap = y + bays + 2
    for side, (dx, dz) in enumerate(ALONG):
        a, b = x-r*dz, z+r*dx
        f.shelf(a-(r-1)*dx, y, b-(r-1)*dz, bays, cap-y, wood, side)
        f.column(a+r*dx, b+r*dz, y, cap-1, wood)
    f.put(x, y, z, wood, "foot")
    for j in range(y+1, cap-1):
        f.put(x, j, z, wood, "post")
    for i in range(x-r+1, x+r):
        for k in range(z-r+1, z+r):
            f.put(i, cap-1, k, wood, "deck")
    if bays == 3:
        skirt(f, x-r, x+r, z-r, z+r, cap, "rain_tile")
        f.put(x, cap, z, wood, "deck")
        cap += 1
    else:
        eave_ring(f, x-r, x+r, z-r, z+r, cap, "rain_tile")
    f.put(x, cap, z, "brass", "crown")


def light(f, x, y, z, metal, height):
    if height < 2:
        raise ValueError(("落地灯缺少灯座", x, y, z))
    f.put(x, y, z, "dressed", "foot")
    for level in range(1, height-1):
        f.put(x, y+level, z, metal, "post")
    f.put(x, y+height-1, z, metal, "shade")


def screen(f, x, y, z, wood, turn, width, height):
    dx, dz = ALONG[turn]
    for i in range(width):
        f.put(x+i*dx, y, z+i*dz, wood, "panel", turn)
        for j in range(1, height):
            f.put(x+i*dx, y+j, z+i*dz, wood, "lattice", turn)


def study(f, x, y, z, wood, turn):
    """以书卷为中心，两旁接普通矮几。"""
    dx, dz = ALONG[turn]
    f.put(x, y, z, wood, "reading", turn)
    f.put(x-dx, y, z-dz, wood, "low", turn)
    f.put(x+dx, y, z+dz, wood, "low", turn)


def run(f, x, y, z, material, cut, turn=0, width=1, height=1):
    """同一格只选一种接法，四个方向沿用通用建材的顺时针约定。"""
    if min(width, height) < 1 or turn not in range(4):
        raise ValueError(("木作长度或方向无效", x, y, z, cut))
    if cut == "desk":
        f.desk(x, y, z, width, material, turn)
    elif cut == "study":
        study(f, x, y, z, material, turn)
    elif cut == "bookcase":
        f.shelf(x, y, z, width, height, material, turn)
    elif cut == "screen":
        screen(f, x, y, z, material, turn, width, height)
    elif cut == "couch":
        f.couch(x, y, z, material, turn)
    elif cut == "library":
        library(f, x, y, z, material, width)
    elif cut == "light":
        light(f, x, y, z, material, height)
    else:
        dx, dz = ALONG[turn]
        for i in range(width):
            for j in range(height):
                f.put(x+i*dx, y+j, z+i*dz, material, cut, turn)


def place(room, layout):
    for material, cut, xs, y, zs, *sizes in room.get("joinery", ()):
        f = Frame()
        # 多张案、座垫可共用一组横列或纵列，过道由图纸留出。
        for x in xs if isinstance(xs, list) else (xs,):
            for z in zs if isinstance(zs, list) else (zs,):
                run(f, x, y, z, material, cut, *sizes)
        # 检查本件在基准层的落脚点。柱顶的铺板可以横跨柜心。
        for (x, j, z), piece in f.pieces.items():
            layout.put((x, j, z), piece.state())
            if j == y and min(b[1] for b in piece.boxes) == 0:
                layout.supports.add((x, j-1, z))
