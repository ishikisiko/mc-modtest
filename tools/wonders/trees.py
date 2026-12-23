"""通天之阶独立草图使用的原始树形和随机序列。"""

from math import ceil, cos, hypot, sin

from tools.dungeons.geometry import LAND, octarea


def pine(g, x, y, z, h, lean=1):
    if g.bits & LAND:
        y = g.soil(x, z)
        if y < 2:
            return
    rng = g.rng
    with g.layer(LAND):
        last = x
        for dy in range(h):
            xx = x + round(lean * (dy / h) ** 0.85)
            g.fill("bark", min(xx, last), y + dy, z, max(xx, last), y + dy, z)
            last = xx
        for i in range(max(4, h // 2)):
            a = 2.38 * i + 0.6
            t = i / max(1, h // 2)
            yy = int(h * (0.34 + 0.63 * t))
            size = int(1 + (1 - t) * h * 0.18)
            tipx = x + round(lean * yy / h)
            tx = tipx + round(size * 1.07 * cos(a))
            tz = z + round(size * 1.07 * sin(a))
            g.beam("bark", (tipx, y + yy - 1, z), (tx, y + yy + 0.16, tz), 0.51)
            for dx in range(-size - 1, size + 2):
                for dz in range(-size, size + 1):
                    d = hypot(dx, dz)
                    if d > size + rng.uniform(-0.5, 0.7):
                        continue
                    for v in range(1 + int(d < size * 0.86) + int(d < 0.47 * size)):
                        if not g.get(tx + dx, y + yy + v, tz + dz):
                            g.set("needles" if v == 0 else "pine", tx + dx, y + yy + v, tz + dz)
        for dy, r in [(-1, 2), (0, 2), (1, 1), (2, 0)]:
            for dx, dz in octarea(r):
                if not g.get(last + dx, y + h + dy, z + dz):
                    g.set("pine" if dy < 1 else "sprig", last + dx, y + h + dy, z + dz)


def tree(g, x, y, z, h, kind="red"):
    if g.bits & LAND:
        y = g.soil(x, z)
        if y < 2:
            return
    rng = g.rng
    colors = {
        "red": ("russet", "redleaf", "vermilion"),
        "gold": ("russet", "ochreleaf", "autumn"),
        "green": ("needles", "pine", "sprig"),
        "olive": ("pine", "fern", "bush"),
    }[kind]
    with g.layer(LAND):
        g.fill("bark", x, y, z, x, y + h - 3, z)
        for i in range(9):
            a = 2.4 * i + 0.4
            dist = h * (1 - i / 10) * 0.47
            xx, zz = x + round(dist * cos(a)), z + round(dist * sin(a))
            yy = y + int(h * (0.46 + 0.061 * i))
            g.beam("bark", (x, y + h * 0.26 + i * 0.27, z), (xx, yy + 0.49, zz), max(0.36, h * 0.053))
            r = h * 0.31
            for dx in range(-ceil(r), ceil(r) + 1):
                for dz in range(-ceil(r), ceil(r) + 1):
                    d = hypot(dx, dz)
                    if d > r + rng.uniform(-0.68, 0.6):
                        continue
                    for j in range(-int(rng.random() > 0.8), 1 + int((r - d) * 0.7)):
                        if not g.get(xx + dx, yy + j, zz + dz):
                            g.set(colors[min(2, max(0, j + 1))], xx + dx, yy + j, zz + dz)
