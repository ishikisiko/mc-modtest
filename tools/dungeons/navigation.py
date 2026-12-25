"""在最终施工栅格上核对通路，并从战区内部挑选站位。"""

from __future__ import annotations

from collections import deque

import numpy as np

from tools.lord_manors.geometry import clockwise

from .components import WATER, collision
from .geometry import MATERIAL, TIERS

DIRECTIONS = ((0, -1), (1, 0), (0, 1), (-1, 0))


def step_clear(scene, blocked, here, there):
    x, y, z = here
    u, h, v = there
    if h > y:
        return not blocked[y + 2, z - scene.z0, x - scene.x0]
    if h < y:
        return not blocked[y + 1, v - scene.z0, u - scene.x0]
    return True


def walkable(scene, parts):
    values = scene.cells & 255
    floor = (values != 0) & ~np.isin(values, [MATERIAL[key] for key in WATER])
    blocked = values != 0
    occupied = blocked.copy()
    for (x, y, z), (profile, turn) in parts.items():
        for _ in range(turn):
            profile = clockwise(profile)
        boxes = collision(profile)
        if not boxes:
            continue
        occupied[y, z - scene.z0, x - scene.x0] = True
        if any(x0 < 13 and x1 > 3 and z0 < 13 and z1 > 3 and y1 > 8 for x0, _, z0, x1, y1, z1 in boxes):
            blocked[y, z - scene.z0, x - scene.x0] = True
    for chest in scene.treasure:
        x, y, z = chest["pos"]
        if (
            not floor[y - 1, z - scene.z0, x - scene.x0]
            or blocked[y : y + 2, z - scene.z0, x - scene.x0].any()
        ):
            raise ValueError((scene.key, chest["name"], "箱位有遮挡或缺少支撑"))
        blocked[y, z - scene.z0, x - scene.x0] = occupied[y, z - scene.z0, x - scene.x0] = True
    safe = np.zeros_like(blocked)
    safe[1:-2] = floor[:-3] & ~blocked[1:-2] & ~blocked[2:-1]

    def can_stand(x, y, z):
        return (
            scene.x0 <= x <= scene.x1
            and scene.z0 <= z <= scene.z1
            and 0 < y < scene.h - 2
            and safe[y, z - scene.z0, x - scene.x0]
        )

    if not can_stand(*scene.entry):
        raise ValueError((scene.key, scene.entry, "入口不通"))
    visited = {scene.entry}
    queue = deque(visited)
    while queue:
        x, y, z = queue.popleft()
        for dx, dz in DIRECTIONS:
            u, v = x + dx, z + dz
            for dy in (0, 1, -1):
                point = u, y + dy, v
                if point in visited or not can_stand(*point):
                    continue
                if not step_clear(scene, blocked, (x, y, z), point):
                    continue
                visited.add(point)
                queue.append(point)
    for i, chest in enumerate(scene.treasure, 1):
        x, y, z = chest["pos"]
        valid = [
            face
            for face, (dx, dz) in enumerate(DIRECTIONS)
            if any((x + dx, y + dy, z + dz) in visited for dy in (0, -1, 1))
        ]
        if not valid:
            raise ValueError((scene.key, i, chest["name"], "无法从入口走到箱前"))
        if chest["face"] not in valid:
            chest["face"] = valid[0]
    return visited, occupied


def choose_stands(scene, room, visited, occupied):
    x0, y, z0, x1, _, z1 = room["bounds"]
    center = ((x0 + x1) // 2, (z0 + z1) // 2)

    def clearance(point):
        x, h, z = point
        x -= scene.x0
        z -= scene.z0
        # 守碑石灵宽 2.8、高 4 格，人的窄位则只需一格宽。
        return not occupied[h : h + 4, z - 1 : z + 2, x - 1 : x + 2].any()

    points = [
        (x, y, z)
        for z in range(z0, z1 + 1)
        for x in range(x0, x1 + 1)
        if (x, y, z) in visited and not occupied[y : y + 3, z - scene.z0, x - scene.x0].any()
    ]
    if "loft" in room:
        loft = tuple(room.pop("loft"))
        if loft not in visited:
            raise ValueError(("夹层不可达", loft))
        points.insert(0, loft)
    if not points:
        raise ValueError((scene.key, room["id"], "没有可用的房间站位"))

    def dist(a, b):
        return sum((u - v) ** 2 for u, v in zip(a, b))

    # 战后可以在地面印石主动补战，不能把它安在水下或上下楼梯上。
    target = tuple(room.pop("altar", [center[0], y, center[1]]))
    marker = min(points, key=lambda p: dist(p, target))
    room["marker"] = [marker[0], marker[1] - 1, marker[2]]
    candidates = [p for p in points if p != marker]
    wide = set(filter(clearance, candidates))
    roster = [item.lstrip("+@") for wave in room["waves"] for item in wave]
    if not wide and set(roster) & {"stele_guardian", "wandering_sword", "mirror_wraith", "ember_toad", "tomb_corpse_king"}:
        raise ValueError((scene.key, room["id"], "大型守卫缺少净空"))
    selected = []
    # 从宽位开始，将备选点分散在不同侧。实际出场还要重新检查玩家距离、碰撞与脚下支撑。
    if points[0][1] != y:
        selected.append(points[0])
        candidates.remove(points[0])
    while candidates and len(selected) < 16:

        def preference(p):
            return (p in wide, min(dist(p, q) for q in [marker, *selected]))

        best = max(candidates, key=preference)
        candidates.remove(best)
        selected.append(best)
        candidates = [p for p in candidates if dist(p, best) >= 4]
    if len(selected) < max(map(len, room["waves"])):
        raise ValueError((scene.key, room["id"], "波次人数超过出生点容量"))
    room["stands"] = selected


def bind(scene, form, parts):
    scene.treasure.sort(key=lambda c: TIERS.index(c["tier"]))
    if [c["tier"] for c in scene.treasure] != [TIERS[0]] * 8 + [TIERS[1]] * 6 + [TIERS[2]] * 3:
        raise ValueError("三档箱数不符")
    visited, occupied = walkable(scene, parts)
    ids = {room["id"] for room in form["rooms"]}
    assigned = [n for r in form["rooms"] for n in r.get("boxes", []) if n > 8] + form["red"]
    if sorted(assigned) != list(range(9, 18)) or not set(form["objectives"] + form["secret"]) <= ids:
        raise ValueError("开箱条件缺失或重复")
    for room in form["rooms"]:
        choose_stands(scene, room, visited, occupied)
    print(f"{scene.title}：入口可达 {len(visited)} 处，17 只箱，{len(form['rooms'])} 个战区")
    form.update(title=scene.title, entry=scene.entry, chests=scene.treasure)
    return visited, occupied
