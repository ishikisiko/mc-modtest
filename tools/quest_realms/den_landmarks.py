"""兽巢的巨兽颅骨、盘根与菌林。所有构件同时进入体素预览和远征施工表。"""

import math


def disk(scene, x, y, z, rx, rz, material):
    """每层沿等高线铺成连续的椭圆，保留菌盖在方块网格里的阶差。"""
    for row in range(-rz, rz + 1):
        extent = round(rx * math.sqrt(1 - (row / (rz + 0.45)) ** 2))
        scene.box(x - extent, y, z + row, 2 * extent + 1, 1, 1, material, "cave_detail")


def cap(scene, x, y, z, radius, material):
    disk(scene, x, y, z, radius - 1, radius - 1, "lamp")
    disk(scene, x, y + 1, z, radius, radius, material)
    disk(scene, x, y + 2, z, radius - 1, radius - 1, material)
    if radius >= 4:
        disk(scene, x, y + 3, z, radius - 3, radius - 3, material)
        # 光只从菌褶之间透出，外侧的垂丝会从菌盖边缘垂下。
        for sign in (-1, 1):
            scene.box(
                x - radius + 1,
                y,
                z + sign * 2,
                radius * 2 - 1,
                1,
                1,
                "bark",
                "cave_detail",
            )
            scene.box(
                x + sign * 2,
                y,
                z - radius + 1,
                1,
                1,
                radius * 2 - 1,
                "bark",
                "cave_detail",
            )
            scene.box(x + sign * radius, y - 2, z - sign, 1, 3, 1, "leaf", "vegetation")


def fungus(scene, spec):
    x, y, z = spec["pos"]
    width, height, depth = spec["size"]
    radius = width // 2
    side = spec.get("lean", 1)
    color = spec["material"]
    disk(scene, x, y - 1, z, radius, depth // 2, "cave_moss")
    for h in range(height - 2):
        offset = side * min(2, h // 5)
        r = 2 if h < 3 else 1
        disk(scene, x + offset, y + h, z, r, r, "bark")
    cap(scene, x + offset, y + height - 3, z, radius, color)
    for sign, level in ((1, height // 2), (-1, height // 3)):
        arm = max(2, radius - 1)
        xx, zz = x - side, z + sign * arm
        scene.box(xx, y + level - 1, min(zz, z), 2, 2, arm + 1, "bark", "cave_detail")
        cap(scene, xx, y + level, zz, max(2, radius - 2), color)


def root_arch(scene, spec):
    """两条粗根从岸边相向长出。拱顶有起伏，给天井留出进光的位置。"""
    x, y, z = spec["pos"]
    depth, height, span = spec["size"]
    radius = span // 2
    for side in (-1, 1):
        disk(scene, x, y - 1, z + side * radius, depth, depth, "cave_moss")
        last = y
        for i in range(radius, -1, -1):
            distance = i / radius
            top = y + round(height * (1 - distance**2) ** 0.58)
            xx = x + round(depth * 0.48 * math.sin(distance * math.pi * 2))
            zz = z + i * side
            scene.box(
                xx - 1,
                last,
                zz - 1,
                depth,
                top - last + 3,
                3,
                "darkwood",
                "cave_detail",
            )
            scene.box(xx - 1, top + 3, zz - 1, depth, 1, 3, "cave_moss", "cave_detail")
            if i % 4 == 2 and top > y + 9:
                length = 2 + (i + side) % 5
                scene.box(
                    xx - 2, top - length + 1, zz, 1, length + 2, 1, "leaf", "vegetation"
                )
                scene.block(xx - 2, top - length, zz, "lamp", "lamp")
                scene.box(xx + depth - 1, top - 1, zz, 1, 4, 1, "leaf", "vegetation")
            last = top


def skull(scene, spec):
    """巨骨廊朝西的兽颅。眼眶向内凹两格，穿过上颌后才看得到后面的肋骨。"""
    x, y, z = spec["pos"]

    def block(dx, dy, dz, w, h, d, material="bone"):
        scene.box(x + dx, y + dy, z + dz, w, h, d, material, "cave_detail")

    for side in (-1, 1):
        # 下颌伏在苔坡里，犬齿离通路中心至少四格。
        block(-2, 0, side * 8 - 1, 10, 1, 4, "cave_moss")
        block(-1, 1, side * 8 - 1, 7, 1, 3)
        block(4, 2, side * 9 - 1, 3, 7, 3)
        block(1, 6, side * 8 - 1, 6, 4, 3)
        block(0, 7, side * 6 - 2, 5, 1, 5)
        block(-4, 5, side * 5 - 1, 5, 3, 3)
        block(-5, 3, side * 5 - 1, 2, 4, 2, "plaster")
        block(-6, 1 if side > 0 else 3, side * 5, 2, 4, 1, "plaster")
        # 眼窝与斜向后掠的双角。
        block(-1, 8, side * 6 - 2, 4, 5, 5, "cave_dark")
        block(-2, 9, side * 5, 1, 2, 2, "lamp")
        block(0, 9, side * 9, 2, 4, 1)
        block(-2, 12, side * 7 - 2, 6, 2, 5)
        block(-3, 11, side * 4 - 1, 4, 2, 3)
        block(-4, 10, side * 3, 3, 2, 1)
        for i in range(7):
            width = 3 - i // 3
            block(
                -1 + i // 2,
                13 + i,
                side * (7 + i // 2) - width // 2,
                3,
                2,
                width,
                "plaster",
            )
        block(2, 9 - side, side * 10, 1, 4 + side, 1, "leaf")
        block(2, 12, side * 9, 1, 2, 1, "leaf")
    block(1, 12, -6, 5, 3, 13)
    block(3, 13, -5, 5, 3, 11)
    block(-1, 9, -3, 5, 5, 7)
    block(-2, 8, -2, 4, 4, 5)
    block(-4, 7, -4, 4, 2, 9)
    block(-5, 7, -3, 2, 2, 7)
    block(-4, 9, -2, 3, 2, 5)
    block(-5, 9, -1, 1, 1, 3, "cave_dark")
    block(-5, 10, 0, 1, 1, 1, "cave_dark")
    block(1, 14, -2, 5, 3, 5, "cave_moss")
    block(-5, 6, -2, 1, 1, 5)
    for side in (-1, 1):
        block(-5, 5, side * 2, 1, 1, 1)


def ledges(scene, room):
    """顺洞壁铺起伏的岩台。苔藓从岩台向洞内延伸，洞口和斜坡留空。"""
    cx, y, cz = room["center"]
    rx, rz = room["radius"]
    peak = room["ledges"]
    for x in range(cx - rx - 2, cx + rx + 3):
        for z in range(cz - rz - 2, cz + rz + 3):
            if scene.floor_surface.get((x, z)) != y:
                continue
            dx, dz = (x + 0.5 - cx) / rx, (z + 0.5 - cz) / rz
            radius = math.hypot(dx, dz)
            if "moat" in room and radius < room["moat"][1]:
                continue
            if not 0.52 < radius < 1.10:
                continue
            angle = math.atan2(dz, dx)
            foot = 0.75 + 0.09 * math.cos(5 * angle + 1) + 0.07 * math.sin(9 * angle)
            if radius < foot - 0.14 or scene.close_to_route(x + 0.5, z + 0.5, 4.6):
                continue
            rise = 0.78 + 0.22 * math.sin(angle * 7)
            height = max(0, round((radius - foot) * peak * rise * 4))
            if height:
                scene.box(x, y, z, 1, height, 1, "cave_dark", "geology")
                scene.block(x, y + height - 1, z, "cave_tuff", "cave_detail")
            scene.block(x, y + height, z, "cave_moss", "cave_detail")
