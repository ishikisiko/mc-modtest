"""有承檩的筒瓦双坡。坡谱由外向内，每一步写明比檐口高几格、使用哪一面瓦。"""
from .drawing import ALONG


PORCH = ((0, "high"),)
NARROW = (*PORCH, (1, "steep"))
HALL = (*PORCH, (1, "low"), (1, "high"))
GALLERY = (*HALL, (2, "steep"))
BROAD = (*HALL, (2, "low"), (2, "high"), (3, "steep"))
HIGH = (*GALLERY, (3, "steep"), (4, "steep"))


def pitched(frame, center, half, courses, turn, tile, *, top=None, ends=None):
    """center 位于正脊下方的枋层。重檐用穿柱脊瓦承接上一层，单檐在脊头安顶饰。"""
    x, y, z = center
    dx, dz = ALONG[turn]
    depth = len(courses) + 1
    crown = courses[-1][0] + 2
    trusses = (0, 1-half, half-1)

    def put(i, level, d, material, cut, angle=0):
        frame.put(x+i*dx-d*dz, y+level, z+i*dz+d*dx, material, cut, (turn+angle) % 4)

    for i in range(-half, half+1):
        end = abs(i) == half
        # 枋木接到原来的柱网；横梁在两端和屋脊正中托起脊檩。
        for d in range(1-depth, depth):
            if d == 0 or abs(d) == depth-1 or i in trusses:
                put(i, 0, d, "pine", "deck")
        if i in trusses:
            for level in range(1, crown-1):
                put(i, level, 0, "pine", "post")
        put(i, crown-1, 0, "pine", "deck")
        ridge = "end" if end else "ridge"
        if top and abs(i) <= top[0]:
            ridge = "mast"
        put(i, crown, 0, tile, ridge, 2 if i == -half else 0)
        if end and ends:
            put(i, crown+1, 0, "brass", ends, 1 if i < 0 else 3)
        for side, angle in ((-1, 2), (1, 0)):
            edge = "tip" if end else "rise" if abs(i) == half-1 else "drip"
            put(i, 1, side*depth, tile, edge, angle)
            previous = 0
            for n, (rise, slope) in enumerate(courses, 1):
                row = side * (depth-n)
                put(i, rise+1, row, tile, ("rib_" if end else "roll_") + slope, angle)
                if rise > previous:
                    put(i, rise, row, "pine", "purlin", angle)
                previous = rise
    if top:
        length, pitch, finish = top
        pitched(frame, (x, y+crown+1, z), length, pitch, turn, tile, ends=finish)
