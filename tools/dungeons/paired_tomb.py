"""在同州乙陵交换两间八角室；按两座陵的实际通路选择守灯房。"""

from collections import deque
from copy import copy, deepcopy
from itertools import product

from .navigation import step_clear


def exchange(scene, form, parts, spec):
    other = copy(scene)
    other.cells = scene.cells.copy()
    other.treasure = deepcopy(scene.treasure)
    alt = deepcopy(form)
    rooms = {r["id"]: r for r in alt["rooms"]}
    a, b = sorted(spec["rooms"], key=lambda name: rooms[name]["bounds"][0])
    left, right = rooms[a], rooms[b]
    x0, y, z0, x1, top, z1 = left["bounds"]
    if right["bounds"] != [-x1, y, z0, -x0, top, z1] or (x0 + x1) % 2 or (z0 + z1) % 2:
        raise ValueError("八角室须左右对称，门洞中心必须对齐方块")
    cx, cz = (x0 + x1) // 2, (z0 + z1) // 2
    r = spec["half_span"]
    if not 0 < r < -cx or cx - r < x0 or cz - r < z0 or spec["height"] <= 0:
        raise ValueError("八角室模块超出接缝")
    low, high = y - 1, y - 1 + spec["height"]
    if low < 0 or high > scene.h:
        raise ValueError("八角室模块高度超出古陵")
    zs = slice(cz - r - scene.z0, cz + r + 1 - scene.z0)
    for x in (cx, -cx):
        dest = slice(x - r - scene.x0, x + r + 1 - scene.x0)
        src = slice(-x - r - scene.x0, -x + r + 1 - scene.x0)
        other.cells[low:high, zs, dest] = scene.cells[low:high, zs, src][:, ::-1, ::-1]

    def inside(x, h, z):
        return low <= h < high and abs(abs(x) - abs(cx)) <= r and abs(z - cz) <= r

    # 同时旋转细构件和箱子，箱号、守卫、开箱条件仍随原房间 ID 走。
    rotated = {}
    for (x, h, z), (profile, turn) in parts.items():
        if inside(x, h, z):
            x, z, turn = -x, 2 * cz - z, (turn + 2) % 4
        rotated[x, h, z] = profile, turn
    for chest in other.treasure:
        x, h, z = chest["pos"]
        if inside(x, h, z):
            chest.update(pos=[-x, h, 2 * cz - z], face=(chest["face"] + 2) % 4)
    left["bounds"], right["bounds"] = right["bounds"], left["bounds"]
    left["name"], right["name"] = spec["rooms"][a], spec["rooms"][b]
    signals = alt["signals"]
    signals[a], signals[b] = signals[b], signals[a]
    alt["objectives"] = [{a: b, b: a}.get(key, key) for key in form["objectives"]]
    alt["layout"] = spec["layout"]
    return other, alt, rotated


def paths(scene, form, walk, spec):
    """以浮桥为起点，统计到各守灯印石的最短行走路线，限定在同一层。"""
    visited, occupied = walk
    markers = {room["id"]: room["marker"] for room in form["rooms"]}
    x, y, z = markers[spec["start"]]
    origin = x, y + 1, z
    parent = {origin: None}
    queue = deque([origin])
    bottom, top = spec["floor_range"]
    while queue:
        x, y, z = at = queue.popleft()
        for u, v in ((x, z+1), (x, z-1), (x+1, z), (x-1, z)):
            for h in (y, y-1, y+1):
                p = (u, h, v)
                if bottom <= h <= top and p in visited and p not in parent and step_clear(scene, occupied, at, p):
                    queue.append(p)
                    parent[p] = at

    result = {}
    for key in form["objectives"]:
        x, y, z = markers[key]
        at = x, y+1, z
        if at not in parent:
            raise ValueError(f"从浮桥到不了守灯房：{key}")
        route = set()
        while at is not None:
            route.add((at[0], at[2]))
            at = parent[at]
        result[key] = route
    return result


def pairings(form, alt, first, second):
    """甲陵沿用原抽取结果。乙陵避开相同房名和房址，再尽量保留原抽取与路线长度。"""
    def routes(rooms, traces):
        split = len(rooms) // 2
        return {(a, b): traces[a] | traces[b] for a, b in product(rooms[:split], rooms[split:])}

    original = routes(form["objectives"], first)
    swapped = routes(alt["objectives"], second)
    output = {}
    for pair, trace in original.items():
        excluded = set(pair) | {alt["objectives"][form["objectives"].index(room)] for room in pair}
        choices = [p for p in swapped if excluded.isdisjoint(p)]
        if not choices:
            raise ValueError(f"乙陵没有可选的守灯房：{pair}")
        for wanted, path in original.items():
            output["/".join(pair + wanted)] = min(choices, key=lambda p: (
                len(set(p).difference(wanted)), len(trace & swapped[p]), abs(len(path) - len(swapped[p]))
            ))
    return output
