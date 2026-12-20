"""灵石袋的连续袋身、包边、盘扣和坠饰。面向正 Z，单位为模型像素。"""
from tools.equipment import mesh
from tools.gen_treasure_chests import section

ITEM = "yuanxian:item/spirit_stone_bag"
SURFACE = ITEM + "_surface"


def model(root):
    faces = []

    def panel(name, points, tile, uv=None):
        if uv is None:
            u = tile % 4 * 32 + 1
            v = tile // 4 * 20 + 49
            uv = [(u, v + 18), (u + 30, v + 18), (u + 30, v), (u, v)]
        indices = [(0, 1, 2, 3)] if len(points) == 4 else [
            (0, i, i + 1, i + 1) for i in range(1, len(points) - 1)
        ]
        for ids in indices:
            faces.append({
                "part": name,
                "points": [(8 + points[i][0], points[i][1], 8 + points[i][2]) for i in ids],
                "uv": [(uv[i][0] / 128, uv[i][1] / 128) for i in ids],
                "texture": SURFACE,
            })

    def cap(name, ring, tile):
        u = tile % 4 * 32 + 1
        v = tile // 4 * 20 + 49
        uv = [(u + 15 + x * 2, v + 9 + z * 1.8) for x, _, z in ring]
        panel(name, ring, tile, uv)

    def band(name, bottom, top, tile):
        for i, start in enumerate(bottom):
            j = (i + 1) % len(bottom)
            side = (start, bottom[j], top[j], top[i])
            if tile is None:
                # 八个面沿袋口收窄，刺绣与缝边按整片展开，跨越轮廓转折。
                left, right = ((0, 48) if i in (0, 4) else (52, 72) if i in (2, 6) else (76, 92))
                uv = [(u + (0.15 if u == left else -0.15), (11 - p[1]) * 4.5)
                      for p, u in zip(side, (left, right, right, left))]
                panel(name, side, tile, uv)
            else:
                panel(name, side, tile[i] if isinstance(tile, tuple) else tile)

    def body(name, rows, tiles, lower=None, upper=None):
        rings = [section(*row) for row in rows]
        for a, b, tile in zip(rings[:-1], rings[1:], tiles, strict=True):
            band(name, a, b, tile)
        if lower is not None:
            cap(name, rings[0][::-1], lower)
        if upper is not None:
            cap(name, rings[-1], upper)

    body("silk", [
        (3.8, 2.75, 1, 1), (5.1, 3.5, 1.35, 1.85), (5.8, 4, 1.55, 3.7),
        (5.8, 4, 1.55, 6.15), (5.1, 3.65, 1.4, 8.15), (3.7, 2.9, 1.1, 9.65),
        (2.7, 2.1, .8, 10.85),
    ], [None] * 6, lower=13)
    body("drawstring", [
        (2.92, 2.33, .85, 10.4), (3.14, 2.5, .88, 10.65),
        (2.84, 2.25, .78, 11.04), (3.12, 2.43, .9, 11.34), (2.73, 2.12, .7, 11.6),
    ], [2, 0, 1, 0], lower=2)
    body("collar", [
        (2.65, 2.05, .8, 11.42), (3.45, 2.68, 1.2, 12.5), (3.87, 2.96, 1.35, 13.1),
        (3.13, 2.23, 1.05, 13.1), (2.32, 1.75, .6, 12.05),
    ], [6, 12, 1, 13], upper=7)

    def box(name, x, y, z, X, Y, Z, tile):
        small = ((x, y, Z), (X, y, Z), (X, y, z), (x, y, z))
        large = [(u, Y, v) for u, _, v in small]
        band(name, small, large, tile)
        panel(name, small[::-1], tile)
        panel(name, large, tile)

    def jewel(name, x, y, z, width, height, depth, edge, light, face):
        def cut(at, scale):
            return [(x + width * scale * dx, y + height * scale * dy, at)
                    for dx, dy in ((0, -1), (1, 0), (0, 1), (-1, 0))]
        back, rim, crown = cut(z, .95), cut(z + depth * .55, 1), cut(z + depth, .72)
        panel(name, back[::-1], edge)
        band(name, back, rim, edge)
        for i, tile in enumerate(light):
            j = (i + 1) % 4
            panel(name, [rim[i], rim[j], crown[j], crown[i]], tile)
        panel(name, crown, face)

    # 一枚切面灵石扣在金托里，金线从束口绕过袋肩。
    box("tie", -.46, 8.75, 2.2, .46, 11.25, 3.21, 0)
    box("tie", -.42, 7.9, 3.0, .42, 9.55, 4.1, 1)
    jewel("knot", 0, 10.85, 2.44, 1.25, 1.15, .97, 2, [1, 8, 0, 2], 4)
    jewel("mount", 0, 6.24, 3.54, 2.87, 3.12, 1.02, 15, [2, 1, 8, 1], 2)
    jewel("jade", 0, 6.24, 4.47, 1.94, 2.25, .88, 11, [11, 5, 9, 10], 3)
    # 朱绳从右肩垂下，金箍收住穗头。
    box("loop", 2.58, 10.49, .35, 4.57, 11.22, 1.09, 14)
    box("loop", 3.94, 9.83, .28, 5.46, 10.68, 1.16, 14)
    box("loop", 4.91, 9.19, .32, 6.25, 9.98, 1.12, 14)
    box("loop", 5.77, 8.11, .37, 6.52, 9.47, 1.07, 14)
    box("pendant", 5.59, 7.77, .09, 6.81, 8.47, 1.39, 1)
    box("pendant", 5.55, 6.76, .05, 6.86, 7.77, 1.43, 5)
    box("tassel", 5.46, 6.1, -.04, 6.98, 6.76, 1.52, 0)
    for i, bottom in enumerate((2.46, 1.93, 2.23)):
        x = 5.49 + i * .57
        box("tassel", x, bottom, -.03 + i * .04, x + .51, 6.2, 1.57 - i * .12, 4)

    for x, z, peak, lean in [(-1.1, -.12, 15.2, -.94), (1.0, .1, 14.46, 1.02)]:
        lower = [(u + x, h, v + z) for u, h, v in section(1.2, 1.26, .6, 12.03)]
        mid = [(u + x + lean * .66, h, v + z) for u, h, v in section(1.23, 1.05, .49, peak - 1.17)]
        top = [(u + x + lean, h, v + z) for u, h, v in section(.27, .3, .18, peak)]
        band("stone", lower, mid, (10, 11, 10, 11, 5, 10, 11, 5))
        band("stone", mid, top, (5, 10, 5, 10, 9, 5, 10, 9))
        cap("stone", top, 9)

    display = mesh.item_display(faces, root=root, gui_rotation=[12, -14, -3])
    display["fixed"] = mesh.gui_transform(faces, [0, 0, 0], 13)
    for hand in ("righthand", "lefthand"):
        display["firstperson_" + hand] = {"rotation": [4, -21, -5], "translation": [1.1, 1.9, .1], "scale": [.59] * 3}
        display["thirdperson_" + hand] = {"rotation": [0, 90, 0], "translation": [0, -1.1, 1], "scale": [.57] * 3}
    assets, base = mesh.obj_assets(faces, ITEM, display, compact=True)
    return assets, mesh.gui_icon_model(base, ITEM)
