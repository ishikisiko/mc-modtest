from math import ceil, cos, hypot, pi, sin

from .geometry import LAND, MATERIAL, ROOF, octarea, octdist


def line(g, m, x1, z1, x2, z2, y, h=0.18, w=0.18):
    g.box(m, (x1 + x2) / 2, y, (z1 + z2) / 2, abs(x2 - x1) + w, h, abs(z2 - z1) + w)


def rail(g, x1, z1, x2, z2, y, style="red", spacing=3):
    if style == "white":
        post, beam, rim = "limestone", "sandstone", "ivory"
    elif style == "tomb":
        post, beam, rim = "granite", "flag", "jade"
    elif style == "log":
        post, beam, rim = "log", "pole", "wood"
    else:
        post, beam, rim = "red", "wine", "lacquer"
    length = max(abs(x2 - x1), abs(z2 - z1))
    wide = style in ("white", "tomb")
    step = max(1, round(length / spacing))
    dx, dz = (x2 - x1) / step, (z2 - z1) / step
    line(g, beam, x1, z1, x2, z2, y + 0.18, 0.36 if wide else 0.15, 0.27 if wide else 0.17)
    line(g, rim, x1, z1, x2, z2, y + 0.86, 0.19, 0.24)
    for i in range(step + 1):
        x, z = x1 + dx * i, z1 + dz * i
        g.box(post, x, y, z, 0.37, 1.26, 0.37)
        g.box(rim, x, y + 1.24, z, 0.47, 0.16, 0.47)
        if wide:
            g.box(post, x, y + 1.4, z, 0.27, 0.21, 0.27)
        if i < step and style != "log":
            g.box(post, x + dx * 0.5, y + 0.22, z + dz * 0.5, 0.16, 0.72, 0.16)


def lamp(g, x, y, z, scale=1, cool=False, stem=0.45, drop=True, frame="bronze"):
    # y 为灯笼顶部；垂穗不参与照明。
    s = scale
    if stem:
        g.box(frame, x, y, z, 0.095 * s, stem, 0.095 * s)
    for yy, w, h in [(0, 0.58, 0.1), (-0.14, 0.86, 0.15), (-1.04, 0.86, 0.16), (-1.14, 0.52, 0.1)]:
        g.box(frame, x, y + yy * s, z, w * s, h * s, w * s)
    g.box("blue" if cool else "lamp", x, y - 0.9 * s, z, 0.67 * s, 0.78 * s, 0.67 * s)
    if s >= 1:
        for dx in (-0.32, 0.32):
            for dz in (-0.32, 0.32):
                g.box(frame, x + dx * s, y - 0.9 * s, z + dz * s, 0.072 * s, 0.8 * s, 0.072 * s)
        g.box("patina" if cool else "brass", x, y - 0.56 * s, z, 0.705 * s, 0.06 * s, 0.705 * s)
    if drop:
        g.box("brass", x, y - 1.28 * s, z, 0.15 * s, 0.19 * s, 0.15 * s)
        g.box("sage" if cool else "silk", x, y - 1.75 * s, z, 0.1 * s, 0.52 * s, 0.1 * s)


def stone_lamp(g, x, y, z, cool=False, scale=1):
    a, b = ("granite", "flag") if cool else ("sandstone", "limestone")
    for m, w, h in [
        (a, 1.28, 0.26),
        (b, 0.94, 0.2),
        (a, 0.47, 0.83),
        (b, 0.8, 0.21),
        (a, 1.22, 0.2),
        ("blue" if cool else "lamp", 0.73, 0.81),
        (a, 1.58, 0.17),
        (b, 1.17, 0.17),
        (a, 0.77, 0.19),
        (b, 0.32, 0.32),
    ]:
        g.box(m, x, y, z, w * scale, h * scale, w * scale)
        y += h * scale
    for s in (-1, 1):
        for t in (-1, 1):
            g.box(
                a,
                x + s * 0.37 * scale,
                y - 1.7 * scale,
                z + t * 0.37 * scale,
                0.13 * scale,
                0.87 * scale,
                0.13 * scale,
            )


def post(g, x, y, z, height, m="red", size=1, brackets=True):
    foot, lip, bracket = (
        ("limestone", "brass", "jade2") if m in ("red", "lacquer", "wine") else ("fort", "iron", "cedar")
    )
    g.box(m, x, y + 0.04, z, size, height - 0.04, size)
    for mat, dy, w, h in [
        (foot, 0, 1.47, 0.34),
        (foot, 0.34, 1.23, 0.21),
        (lip, 0.55, 1.055, 0.12),
        (lip, height - 1.14, 1.065, 0.16),
        ("heart", height - 0.78, 1.26, 0.34),
    ]:
        g.box(mat, x, y + dy, z, size * w, h, size * w)
    if brackets:
        for i, (mat, w, d, h) in enumerate(
            [(bracket, 1.64, 1.64, 0.34), ("heart", 2.68, 0.73, 0.29), (m, 0.78, 2.68, 0.25)]
        ):
            g.box(mat, x, y + height - 0.66 + i * 0.23, z, size * w, h, size * d)


def bracket(g, x, y, z, dx, dz, temple=True):
    # 檐下两挑。外端承檩，内侧与柱头相接。
    colors = (
        ("red", "jade", "lacquer", "jade2", "brass") if temple else ("log", "wood", "cedar", "heart", "oak")
    )
    for i, (a, b, w, l, h) in enumerate(
        [
            (0.26, -1, 0.81, 1.22, 0.34),
            (0.52, -0.71, 1.5, 0.65, 0.31),
            (0.84, -0.48, 0.6, 1.97, 0.34),
            (1.47, -0.2, 2.05, 0.53, 0.38),
            (1.62, 0.14, 0.45, 0.56, 0.18),
        ]
    ):
        g.box(colors[i], x + dx * a, y + b, z + dz * a, l if dx else w, h, w if dx else l)


def panel(g, x, y, z, width, height, side=False, m="lattice", frame="heart", sgn=-1):
    def plank(mat, u, v, t, w, h, d):
        if side:
            g.box(mat, x + sgn * t, y + v, z + u, d, h, w)
        else:
            g.box(mat, x + u, y + v, z + sgn * t, w, h, d)

    plank(m, 0, 0, 0.04, width, height, 0.2)
    for h in (0, height - 0.17):
        plank(frame, 0, h, 0.08, width + 0.3, 0.17, 0.33)
    for u in (-width * 0.5, width * 0.5):
        plank(frame, u, 0, 0.075, 0.19, height, 0.31)
    n = max(1, round(width / 1.5))
    for i in range(1, n):
        plank(frame, width * (i / n - 0.5), 0, 0.1, 0.105, height, 0.27)
    plank(frame, 0, height * 0.74, 0.08, width, 0.1, 0.275)


def facade(g, c, y, plane, length, h, door=0, side=False, sign=-1, temple=True, openwork=False):
    # 立面分成两侧的窗间墙，中间保留门洞。
    wood, paint, wall, win = (
        ("heart", "wine", "wall", "lattice") if temple else ("log", "pole", "cedar", "blind")
    )

    def course(m, u, v, t, w, r, d):
        if side:
            g.box(m, plane + sign * t, y + v, c + u, d, r, w)
        else:
            g.box(m, c + u, y + v, plane + sign * t, w, r, d)

    start = door * 0.5
    for s in (-1, 1):
        space = length * 0.5 - start
        if space < 0.4:
            continue
        n = max(1, round(space / 4.7))
        bay = space / n
        for j in range(n):
            center = (start + (j + 0.5) * bay) * s
            course(wall if temple else paint, center, 0, 0, bay, 1.28, 0.74)
            course(wood, center, 1.26, 0, bay, 0.2, 0.9)
            course(wall, center, h - 1.34, 0, bay, 1.34, 0.74)
            if not openwork:
                x, z = (plane, c + center) if side else (c + center, plane)
                panel(
                    g,
                    x,
                    y + 1.42,
                    z,
                    bay - 0.36,
                    h - 2.71,
                    side,
                    win if j % 2 or temple else "amber",
                    wood,
                    sign,
                )
            course(paint, (start + j * bay) * s, 0, 0, 0.44, h, 0.95)
            course(wood, center, 0.08, 0.01, bay, 0.27, 0.87)
            course(wood, center, h - 1.39, 0.05, bay, 0.22, 0.84)
    course(wood, 0, h - 0.67, 0, length + 0.5, 0.67, 1.03)
    if door:
        course(paint, 0, h - 1.21, 0, door + 0.48, 0.64, 0.92)
        for s in (-1, 1):
            course(wood, (start + 0.13) * s, 0, 0.1, 0.55, h, 1.2)
            course("brass" if temple else "iron", (start + 0.13) * s, 0.53, 0.1, 0.61, 0.19, 1.26)


def hip_roof(g, cx, base, cz, rx, rz, rise, overhang=2, style="temple", axis="x", belt=None):
    """半格起坡，收山处留山花。封廊和重檐下层用 belt 指定上口。"""
    tile, rim, edge, trim, beam = {
        "temple": ("tile", "jade", "jade3", "brass", "wine"),
        "hall": ("glaze", "edge", "jade", "brass", "heart"),
        "tomb": ("granite", "jade2", "jade", "patina", "dark"),
        "fort": ("roof", "cap", "pole", "iron", "log"),
        "shed": ("shingle", "pole", "wood", "iron", "log"),
        "awning": ("awning", "cloth", "cloth", "bronze", "pole"),
    }[style]
    temple = style in ("temple", "hall")
    fort = style in ("fort", "shed", "awning")
    a, b = (rx, rz) if axis == "x" else (rz, rx)
    a += overhang
    b += overhang
    hip = min(b - 1, max(2, overhang + 1)) if not fort else (1 if style == "fort" else 0)
    if style == "tomb":
        hip = b - 1
    if belt:
        hip = belt

    def part(mat, u, v, y, w, d, h):
        if axis == "x":
            g.box(mat, cx + u, base + y, cz + v, w, h, d)
        else:
            g.box(mat, cx + v, base + y, cz + u, d, h, w)

    def course(i):
        if belt:
            return round(2 * rise * (i / belt) ** 1.34) / 2
        return round(2 * rise * (i / b) ** (1.5 if temple else 1.22)) / 2

    def tip(i, j):
        if not temple:
            return 0
        return round(2.8 * max(0, 1 - max(i, j) / 5) ** 1.85) / 2

    with g.layer(ROOF):
        for j in range(b + 1 if not belt else belt + 1):
            t = course(j)
            prev = course(max(0, j - 1))
            breadth = a - min(j, hip)
            extra = min(breadth, 4) if temple and j < 5 else 0
            for sign in (-1, 1) if j != b else (1,):
                v = (b - j) * sign
                thickness = max(0.63, t - prev + 0.16)
                part(tile, 0, v, t + 0.52 - thickness, 2 * (breadth - extra) + 1, 1.008, thickness)
                if extra:
                    for s in (-1, 1):
                        for k in range(extra):
                            u = (breadth - k) * s
                            up = tip(k + j, j)
                            drop = max(0.36, t - prev + 0.16)
                            part(tile, u, v, t + up - drop, 1, 1.01, drop + 0.55)
                if j == 0:
                    part(beam, 0, v, -0.35, 2 * (a - extra) + 1, 0.82, 0.42)
                    part(rim, 0, v + 0.46 * sign, 0.2, 2 * (a - extra) + 1, 0.14, 0.28)
                    if temple:
                        for s in (-1, 1):
                            for i in range(extra):
                                up = tip(i, 0)
                                part(beam, s * (a - i), v, up - 0.43, 1, 0.88, 0.46)
                                part(rim, s * (a - i), v + 0.46 * sign, up + 0.2, 1, 0.14, 0.28)
                for s in (-1, 1):
                    if j <= hip:
                        part(rim, breadth * s, v, t + 0.46 + tip(j, j), 0.78, 1.15, 0.29)
                        if j >= 1 and j <= hip:
                            part(
                                rim,
                                (breadth + 0.5) * s,
                                v + 0.51 * sign,
                                t + 0.22 + tip(j, j),
                                0.82,
                                0.76,
                                0.45,
                            )
                    elif not belt:
                        part(rim, breadth * s, v, t + 0.49, 0.38, 1.06, 0.23)
                        part(beam, (breadth - 0.15) * s, v, t - 0.56, 0.59, 1.06, 0.68)
                        if t > 0.51:
                            part(
                                "wall" if temple else "pole", s * (breadth - 0.74), v, 0.02, 0.4, 1, t - 0.04
                            )
                            if temple and j % 2 == 0:
                                part("wine", s * (breadth - 0.46), v, 0, 0.19, 0.2, t - 0.05)
            if belt and j == belt:
                break
        # 侧坡接前后檐，垂脊升至正脊。
        for s in (-1, 1):
            for i in range(hip):
                t = course(i)
                thick = max(0.65, t - course(max(0, i - 1)) + 0.15)
                span = b - i - 1
                extra = min(span, 3) if temple and i < 4 else 0
                part(tile, s * (a - i), 0, t + 0.51 - thick, 1, 2 * (span - extra) + 1, thick)
                for k in range(extra):
                    for sign in (-1, 1):
                        up = tip(i, k + i + 1)
                        drop = max(0.39, t - course(max(0, i - 1)) + 0.18)
                        part(tile, s * (a - i), sign * (span - k), t + up - drop, 1, 1, drop + 0.54)
                if i == 0:
                    part(beam, s * a, 0, -0.31, 0.9, 2 * (span - extra) + 1, 0.37)
                    part(rim, s * (a + 0.455), 0, 0.17, 0.14, 2 * (span - extra) + 1, 0.3)
            if temple:
                for dz in (-1, 1):
                    for i in (0, 1):
                        part(
                            rim,
                            s * (a + 0.27 + i * 0.38),
                            dz * (b + 0.27 + i * 0.38),
                            1.56 + i * 0.38,
                            0.71 - i * 0.22,
                            0.71 - i * 0.22,
                            0.78,
                        )
                    part(trim, s * (a + 0.67), dz * (b + 0.67), 2.61, 0.32, 0.32, 0.26)
                    part(beam, s * (a - 0.8), dz * (b - 0.8), 0.12, 1.36, 1.36, 0.86)
        if belt:
            return
        end = a - hip
        part(rim, 0, 0, rise + 0.39, 2 * end + 1.45, 0.81, 0.48)
        part(edge, 0, 0, rise + 0.83, 2 * end + 1.72, 0.51, 0.17)
        for s in (-1, 1):
            if temple or style == "tomb":
                for j in (0, 1):
                    part(rim, s * (end - 0.35 + j * 0.58), 0, rise + 0.82 + j * 0.36, 0.8, 0.82, 0.64)
                part(trim, s * (end + 0.32), 0, rise + 1.77, 0.48, 0.49, 0.43)
                if temple:
                    part(rim, s * (end + 0.6), 0, rise + 1.85, 0.26, 0.55, 0.85)
                    part(edge, s * (end + 0.34), 0, rise + 2.5, 0.7, 0.36, 0.27)
                    part(rim, s * (end - 0.06), 0, rise + 2.64, 0.37, 0.32, 0.23)
                    for j in range(3):
                        part(beam, s * (end - 1.41 - j * 0.74), 0, rise + 0.96, 0.32, 0.39, 0.37 - j * 0.05)
            elif style == "fort":
                part(beam, (end + 0.3) * s, 0, rise + 0.34, 1.65, 1.12, 0.86)
                part("iron", (end + 0.72) * s, 0, rise + 0.29, 0.19, 1.23, 0.99)


def octroof(g, cx, base, cz, outer, inner, rise, style="temple"):
    tile, rim, edge, wood = (
        ("tile", "jade", "jade3", "wine") if style == "temple" else ("glaze", "edge", "jade", "heart")
    )
    with g.layer(ROOF):
        for z in range(-outer, outer + 1):
            row = []

            def finish():
                if row:
                    xfirst, top, depth, mat = row[0]
                    width = 1 + row[-1][0] - xfirst
                    g.box(mat, cx + xfirst + (width - 1) / 2, base + top - depth, cz + z, width, depth, 1)
                    row.clear()

            for x in range(-outer, outer + 1):
                r = octdist(x, z)
                if not inner - 0.18 <= r <= outer + 0.34:
                    finish()
                    continue
                d = max(0, outer - r)
                t = min(1, d / (outer - inner))
                q = abs(min(abs(x), abs(z)) - 0.435 * max(abs(x), abs(z)))
                lift = 1.8 * max(0, 1 - d / 4.8) ** 1.45 * max(0, 1 - q / 5.2) ** 1.72
                top = round(2 * (0.55 + rise * t**1.48 + lift)) * 0.5
                if inner and d >= 3.25:
                    top = min(2.03, top)
                thick = max(0.65, round(2 * (rise / (outer - inner) * 1.44 * t**0.5 + 0.28)) * 0.5)
                if lift > 0.25:
                    thick = max(thick, 0.9)
                mat = tile
                if row and row[-1][1:] != (top, thick, mat):
                    finish()
                row.append((x, top, thick, mat))
                if q < 0.56 and r > 1.6:
                    g.box(rim, cx + x, base + top - 0.09, cz + z, 0.67, 0.43, 0.67)
                    if top > 0.7:
                        g.box(rim, cx + x * 0.98, base + top - 0.34, cz + z * 0.98, 0.68, 0.42, 0.68)
                if r > outer - 0.53:
                    g.box(rim, cx + x, base + top - 0.25, cz + z, 1.055, 0.22, 1.055)
                    g.box(wood, cx + x, base + top - thick - 0.26, cz + z, 0.91, 0.31, 0.91)
            finish()
        for k in range(8):
            a = pi * (k + 0.5) / 4
            ux, uz = cos(a), sin(a)
            x = cx + round(outer * 1.082 * ux)
            z = cz + round(outer * 1.082 * uz)
            for i in range(3):
                w = 0.8 - 0.17 * i
                g.box(
                    rim if i < 2 else edge,
                    x + ux * (0.24 + 0.39 * i),
                    base + 1.89 + i * 0.36,
                    z + uz * (0.24 + 0.39 * i),
                    w,
                    0.71,
                    w,
                )
            g.box("brass", x + ux * 1.05, base + 3.27, z + uz * 1.05, 0.32, 0.27, 0.32)
            g.box("bronze", x, base + 0.36, z, 0.12, 0.93, 0.12)
            g.box("brass", x, base + 0.19, z, 0.43, 0.33, 0.43)
            g.box("bronze", x, base - 0.03, z, 0.57, 0.24, 0.57)
            g.box("brass", x, base - 0.31, z, 0.1, 0.3, 0.1)
            g.box("red", x, base - 0.75, z, 0.18, 0.44, 0.18)


def arch(g, cx, y, z, r, h, mat="granite", width=2, along="x", thick=1):
    # y 是拱脚。以逐级缩窄的拱券连柱。
    for u in range(-r, r + 1):
        top = h * (1 - (abs(u) / (r + 0.2)) ** 2) ** 0.5
        dy = round(top * 2) / 2
        if along == "x":
            g.box(mat, cx + u, y + dy, z, 1, width, thick)
        else:
            g.box(mat, cx, y + dy, z + u, thick, width, 1)


def seal_disk(g, cx, y, z, r, style="temple", side=False, reverse=False):
    # 双环玉璧，四向方榫与内缘金箍。
    body, rim, inner = ("patina", "brass", "jade3") if style == "temple" else ("bronze", "copper", "gilt")

    def cube(mat, x, v, d, w, h, t):
        if side:
            g.box(mat, cx + d, y + v, z + x, t, h, w)
        else:
            g.box(mat, cx + x, y + v, z + d if reverse else z - d, w, h, t)

    scale = r / 8
    for x in range(-8, 9):
        for v in range(-8, 9):
            dist = hypot(x, v)
            if dist > 8.45 or max(abs(x), abs(v)) < 2:
                continue
            band = dist > 7.53 or (4.3 < dist < 5.08)
            lit = 3.18 < dist < 3.95
            cube(
                rim if band else inner if lit else body,
                x * scale,
                v * scale,
                0.0,
                scale,
                scale,
                (1.36 if band else 1) * scale,
            )
            if max(abs(x), abs(v)) == 2:
                cube(rim, x * scale, v * scale, 0.6 * scale, scale, scale, 0.56 * scale)
    for i in range(8):
        a = pi * i / 4
        x, v = 6.42 * cos(a), 6.42 * sin(a)
        cube("bronze", x * scale, v * scale, 0.6 * scale, 1.64 * scale, 1.64 * scale, 0.54 * scale)
        cube("gilt", x * scale, (v + 0.27) * scale, 0.89 * scale, 0.78 * scale, 0.78 * scale, 0.43 * scale)


def casket(g, x, y, z, size=1, jar=False):
    if jar:
        for m, dy, w, h in [
            ("dark", 0, 0.7, 0.2),
            ("jade2", 0.18, 1.1, 0.89),
            ("jade", 1.05, 0.84, 0.22),
            ("brass", 1.26, 0.6, 0.1),
        ]:
            g.box(m, x, y + dy * size, z, w * size, h * size, w * size)
        return
    g.box("wood", x, y, z, 1.48 * size, 1.19 * size, 1.34 * size)
    for s in (-1, 1):
        g.box("log", x + s * 0.53 * size, y - 0.01, z, 0.16 * size, 1.24 * size, 1.42 * size)
    for h in (0.08, 1.03):
        g.box("pole", x, y + h * size, z, 1.55 * size, 0.13 * size, 1.46 * size)


def shelf(g, x, y, z, n, side=False, books=True, h=4):
    def el(m, u, v, t, w, height, d):
        if side:
            g.box(m, x + t, y + v, z + u, d, height, w)
        else:
            g.box(m, x + u, y + v, z + t, w, height, d)

    el("heart", 0, 0, 0.47, n, h, 0.16)
    for i in range(h + 1):
        el("cedar", 0, i, 0, n + 0.14, 0.14, 1.13)
    for i in (-1, 1):
        el("wood", n * 0.5 * i, 0, 0, 0.14, h + 0.18, 1.09)
    for i in range(n):
        for j in range(h):
            if books:
                el("book", i - (n - 1) / 2, j + 0.14, 0, 1, 0.82, 0.8)
            else:
                m = ["brass", "patina", "iron", "paper", "wood"][(i * 17 + j * 11) % 5]
                el(m, i - (n - 1) / 2, j + 0.14, 0, 0.67, 0.55, 0.73)


def flag(g, x, y, z, w=2.5, h=6, side=False, black=False):
    def part(m, u, v, t, a, b, c):
        if side:
            g.box(m, x + t, y + v, z + u, c, b, a)
        else:
            g.box(m, x + u, y + v, z - t, a, b, c)

    part("pole", 0, 0, 0, w + 0.8, 0.19, 0.19)
    cloth = "ink" if black else "drape"
    ink = "silk" if black else "ink"
    part(cloth, 0, -h, 0, w, h, 0.08)
    for s in (-1, 1):
        part("brass", s * w * 0.425, -h, 0.005, w * 0.045, h, 0.089)
        part(cloth, s * w * 0.33, -h - 0.48, 0.0, w * 0.34, 0.51, 0.082)
        part(cloth, s * w * 0.38, -h - 0.81, 0.0, w * 0.24, 0.35, 0.081)
    if black and w >= 3.2:
        # 主旗的兽纹与哨旗共用外缘，近看能分清寨门与侧楼。
        crest = [
            "r           r",
            "rr    g    rr",
            " rrr grg rrr ",
            "  rggrrrggr  ",
            "   rrgrgrr   ",
            " rgg rrr ggr ",
            "  rrggrggrr  ",
            "   r rrr r   ",
            "   rg g gr   ",
            "   rrg ggr   ",
            "    rrrrr    ",
            "     grg     ",
        ]
        pixel = w / 17
        for j, row in enumerate(crest):
            for i, c in enumerate(row):
                if c == " ":
                    continue
                part(
                    "brass" if c == "g" else "silk",
                    (i - 6) * pixel,
                    -h * 0.49 + (5.5 - j) * pixel,
                    0.071,
                    pixel,
                    pixel,
                    0.097,
                )
    elif black:
        for t in (-1, 1):
            for i in range(5):
                part(
                    "silk",
                    t * (4 - i) * w * 0.068,
                    -h * 0.54 + (i - 2) * 0.071 * w,
                    0.05,
                    0.107 * w,
                    0.129 * w,
                    0.084,
                )
        part("brass", 0, -h * 0.52, 0.061, 0.115 * w, w * 0.46, 0.111)
    else:
        for j in range(-4, 5):
            v = -h * 0.48 + j * w * 0.081
            a = w * (0.68 - 0.132 * abs(j))
            part(ink, 0, v, 0.015, a, w * 0.085, 0.102)
            if abs(j) <= 2:
                part("brass", 0, v + 0.006, 0.029, 0.06 * w * (3 - abs(j)), w * 0.085, 0.13)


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


def brush(g, x, y, z, r=2):
    if not y:
        return
    with g.layer(LAND):
        for dx, dz in octarea(r):
            if g.rng.random() < 0.17:
                continue
            yy = g.surface(x + dx, z + dz)
            if abs(yy - y) > 1 or yy < 1:
                continue
            if g.get(x + dx, yy - 1, z + dz) not in [
                MATERIAL[m] for m in ("grass", "lichen", "moss", "goldgrass", "rock", "grit", "silt")
            ]:
                continue
            g.set("fern" if abs(dx) + abs(dz) < r else "sprig", x + dx, yy, z + dz)
            if (abs(dx) + abs(dz)) < r and g.rng.random() > 0.4:
                g.set("bush", x + dx, yy + 1, z + dz)


def ground(g, x, z, h, cap="grass", stone="rock", bottom=0):
    if h <= bottom:
        return
    g.terrain[z - g.z0, x - g.x0] = h
    g.fill(stone, x, bottom, z, x, h - 1, z)
    if h > bottom + 5:
        y0 = bottom + int((h - bottom) * 0.31 + sin(x * 0.25 + z * 0.17) * 1.27)
        g.fill("rock2" if stone != "shale" else "slate", x, bottom, z, x, y0, z)
        if h > bottom + 12:
            y1 = bottom + int((h - bottom) * 0.64 + sin(x * 0.17 - z * 0.26) * 1.6)
            g.fill("crag" if stone == "rock" else "rock2", x, y1 - 1, z, x, y1, z)
    if cap in ("grass", "moss", "lichen", "goldgrass", "grit"):
        g.set("silt", x, max(bottom, h - 2), z)
    g.set(cap, x, h - 1, z)


def water_fall(g, x, top, z, bottom, width=3):
    with g.layer(LAND):
        for dx in range(-width // 2 + 1, width // 2 + 1):
            g.fill("stream", x + dx, bottom, z, x + dx, top, z)
            g.fill("water", x + dx, top, z + 1, x + dx, top, z + 3)
            g.set("foam", x + dx, bottom - 1, z - 1)
            for i in range(3):
                g.box(
                    "foam",
                    x + dx + g.rng.uniform(-0.32, 0.32),
                    g.rng.uniform(bottom + 0.45, top - 1.4),
                    z - 0.509,
                    g.rng.uniform(0.055, 0.15),
                    g.rng.uniform(0.72, 2.2),
                    0.022,
                )
            g.box("foam", x + dx, bottom - 0.04, z - 1.25, 0.78, 0.15, 0.75)


def nameplate(g, x, y, z, text, height):
    h = height * 0.86
    width = (len(text) + 0.43) * h
    g.box("iron", x, y, z, width, height, 0.27)
    for t in (-1, 1):
        g.box("brass", x, y + height * (0.47 + 0.445 * t), z - 0.18, width + 0.22, 0.083, 0.18)
        g.box("bronze", x + t * width * 0.5, y - 0.07, z - 0.16, 0.14, height + 0.14, 0.18)
        g.box("brass", x + t * (width * 0.5 - 0.16), y + height * 0.43, z - 0.16, 0.15, 0.17, 0.22)
    for idx, glyph in enumerate(text):
        offset = (idx + 0.5 - len(text) / 2) * h
        g.box("glyph_" + glyph, x + offset, y + height * 0.065, z - 0.17, h, h, 0.1)


def suspended(g, a, b, drop, material="iron", size=0.16, count=15):
    def interp(t):
        return (
            a[0] + (b[0] - a[0]) * t,
            a[1] + (b[1] - a[1]) * t - drop * 4 * t * (1 - t),
            a[2] + (b[2] - a[2]) * t,
        )

    for i in range(count):
        g.beam(material, interp(i / count), interp((i + 1) / count), size)
        if i % 3 == 1:
            x, y, z = interp((i + 0.5) / count)
            g.box("bronze", x, y - size * 0.89, z, size * 1.67, size * 1.78, size * 1.62)


def vine(g, x, y, z, length, side=False):
    dx, dz = (0, 1) if side else (1, 0)
    rng = g.rng
    with g.layer(LAND):
        for j in range(length):
            a, b = dx * (0.2 if j % 3 == 0 else -0.1), dz * (0.2 if j % 3 == 0 else -0.1)
            g.box("pine", x + a, y - j, z + b, 0.28 + 0.45 * dx, 1.08, 0.28 + 0.45 * dz)
            for s in (-1, 1):
                if rng.random() < 0.38 or j == 0:
                    g.box(
                        "fern" if j % 2 else "sprig",
                        x + a + 0.44 * s * dx,
                        y - j + 0.27,
                        z + b + 0.44 * s * dz,
                        0.47,
                        0.54,
                        0.48,
                    )
