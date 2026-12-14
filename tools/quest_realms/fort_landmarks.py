"""山寨的屋面、双峰旗廊和东仓水碾。"""

import math


def gable(scene, x, y, z, w, d, material):
    pitch = 0.42
    for i in range(math.ceil(w / 2)):
        width = w - i * 2
        if width <= 0:
            break
        scene.box(x + i, y + i * pitch, z, width, 0.7, d, material, "roof")
        for end in (z, z + d - 0.7):
            scene.box(
                x + i, y + i * pitch - 0.4, end, width, 0.5, 0.7, "darkwood", "roof"
            )
    scene.box(
        x + w / 2 - 0.5,
        y + math.ceil(w / 2) * pitch,
        z - 0.5,
        1,
        0.8,
        d + 1,
        "darkwood",
        "roof",
    )


def roof_course(scene, x, y, z, width, depth, material):
    # 每层的进深足以托住上一层，屋内仍能看到梁架与采光窗。
    scene.box(x, y, z, width, 1, 3, material, "roof")
    scene.box(x, y, z + depth - 3, width, 1, 3, material, "roof")
    for edge in (x, x + width - 2):
        scene.box(edge, y, z + 3, 2, 1, depth - 6, material, "roof")


def peak_hall(scene, s):
    """双峰东堂：重檐下的旗廊和两端上楼的踏步随同一条作者路线生成。"""
    cx, y, cz = s["pos"]
    w, h, d = s["size"]
    _, upper, rear = next(n["pos"] for n in scene.spec["nodes"] if n["id"] == s["loft"])
    eave = y + h
    # 下檐托住采光层。上檐逐级缩进，脊端和四隅单独起翘。
    for i in range(5):
        roof_course(
            scene,
            cx - w // 2 - 3 + i,
            eave - 3 + i,
            cz - d // 2 - 3 + i,
            w + 6 - i * 2,
            d + 6 - i * 2,
            "tile_dark",
        )
    for i in range(3):
        roof_course(
            scene,
            cx - w // 2 + 2,
            eave + 2 + i,
            cz - d // 2 + 2,
            w - 4,
            d - 4,
            "redwood",
        )
    for side in (-1, 1):
        z = cz + (d // 2 - 2) * side - (3 if side > 0 else 0)
        for offset in range(-15, 16, 5):
            scene.box(cx + offset - 1, eave + 3, z, 3, 1, 3, "lamp", "lamp")
    for i in range(d // 4):
        roof_course(
            scene,
            cx - w // 2 + i,
            eave + 5 + i,
            cz - d // 2 + i * 2,
            w - i * 2,
            d - i * 4,
            "tile_dark",
        )
    scene.box(cx - 13, eave + 14, cz - 1, 26, 1, 2, "darkwood", "roof")
    for side in (-1, 1):
        scene.box(cx + side * 12 - 1, eave + 14, cz - 1, 2, 3, 2, "bronze", "roof")
        for dz in (-1, 1):
            for i in range(3):
                scene.box(
                    cx + side * (w // 2 + 2 + i) - 1,
                    eave - 3 + i,
                    cz + dz * (d // 2 + 2 + i) - 1,
                    2,
                    2,
                    2,
                    "tile_dark",
                    "roof",
                )
    # 旗廊下留出跨堂通道，立柱和灯架只占侧边。
    scene.box(cx - 17, upper - 1, rear, 34, 1, 5, "floor", "floor")
    scene.box(cx - 9, upper, rear - 4, 18, 1, 1, "redwood", "rail")
    for side in (-1, 1):
        for dx in (8, 17):
            xx = cx + side * dx
            for zz in (cz - 11, rear - 4):
                scene.box(xx - 1, y, zz - 1, 2, 2, 2, "rock_dark", "support")
                scene.box(xx - 1, y + 2, zz - 1, 2, h - 2, 2, "darkwood", "beam")
                for dy in (3, h - 3):
                    scene.box(xx - 1, y + dy, zz - 1, 2, 1, 2, "bronze", "detail")
                scene.box(xx - 1, eave - 4, zz - 2, 2, 1, 4, "redwood", "beam")
                scene.box(xx - 1, eave - 7, zz - 2, 1, 3, 1, "lamp", "lamp")
        scene.box(cx + side * 17 - 1, upper - 2, cz - 9, 2, 2, 22, "bark", "beam")
    for dz in (cz - 11, rear - 4):
        scene.box(cx - 19, eave - 2, dz - 1, 38, 2, 2, "redwood", "beam")
    scene.box(cx - 5, y - 1, cz + 3, 11, 1, 13, "redwood", "detail")
    scene.box(cx - 6, y, rear + 1, 13, 1, 4, "bark", "detail")
    for side in (-1, 1):
        scene.box(cx + side * 6, y - 1, cz + 3, 1, 1, 13, "bronze", "detail")
        scene.box(cx + side * 5, y + 1, rear + 1, 1, 2, 1, "darkwood", "detail")
        scene.block(cx + side * 5, y + 3, rear + 1, "lamp", "lamp")
    # 双峰纹压在一整张暗红大纛上，沿横廊近看也能辨认。
    scene.box(cx - 8, upper, rear + 4, 17, eave - upper, 1, "redwood", "detail")
    for dx in range(-7, 8):
        dy = 7 - abs(abs(dx) - 3)
        scene.block(cx + dx, upper + dy, rear + 3, "bronze", "detail")
    scene.box(cx - 8, eave - 1, rear + 3, 17, 1, 1, "darkwood", "detail")


def watermill(scene, s):
    """水碾架在溪谷东岸。两道木轮之间的叶板贴着水面，轮轴伸到粮仓石台。"""
    cx, y, cz = s["pos"]
    width, height, diameter = s["size"]
    radius = diameter // 2
    hub = y + radius - 1
    left = cx - width // 2
    for edge in (left, left + width - 1):
        for dy in range(-radius, radius + 1):
            for dz in range(-radius, radius + 1):
                distance = math.hypot(dy, dz)
                if radius - 1.4 <= distance <= radius:
                    scene.block(edge, hub + dy, cz + dz, "bark", "detail")
                elif distance < radius and (
                    dy == 0 or dz == 0 or abs(dy) - abs(dz) in (0, 1)
                ):
                    scene.block(edge, hub + dy, cz + dz, "wood", "detail")
    for i in range(16):
        angle = i * math.tau / 16
        dy, dz = (round(radius * q) for q in (math.cos(angle), math.sin(angle)))
        scene.box(left, hub + dy, cz + dz, width, 1, 1, "spruce_planks", "detail")
    scene.box(left - 1, hub - 1, cz - 1, width + 10, 3, 3, "darkwood", "beam")
    scene.box(left - 2, hub - 1, cz - 1, 2, 3, 3, "bronze", "detail")
    for dz in (-4, 4):
        scene.box(cx + 5, y - 2, cz + dz - 1, 3, height - 4, 3, "rock_dark", "support")
    scene.box(cx + 5, hub - 2, cz - 5, 7, 2, 11, "bark", "beam")
    scene.box(cx + 5, y + height - 6, cz - 5, 5, 1, 11, "darkwood", "beam")
    gable(scene, cx + 3, y + height - 5, cz - 7, 9, 15, "tile_dark")
