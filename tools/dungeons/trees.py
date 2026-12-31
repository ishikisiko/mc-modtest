"""古迹的原木分枝、分层树冠和整株避让。"""

from random import Random

from tools.texture_pack import planting

from .geometry import LAND, MATERIAL, octarea


FOLIAGE = {
    "red": ("russet", "redleaf", "vermilion"),
    "gold": ("russet", "ochreleaf", "autumn"),
    "green": ("needles", "pine", "sprig"),
    "olive": ("pine", "fern", "bush"),
    "pine": ("needles", "pine", "sprig"),
}


def limb(wood, start, end):
    """按每次跨过的格面排原木。转角也要共面相接，不能只碰到两个尖角。"""
    at = list(start)
    steps = []
    for axis, (lo, hi) in enumerate(zip(start, end)):
        distance = abs(hi - lo)
        for i in range(distance):
            steps.append(((i + .5) / distance, axis, 1 if hi > lo else -1))
    for _, axis, step in sorted(steps):
        at[axis] += step
        wood.setdefault(tuple(at), ("bark_x", "bark", "bark_z")[axis])


def silhouette(kind, height, lean, seed):
    """古迹保留原有的叶色分区、树高和横枝朝向，整株缩放与其他庭树共用一份树形。"""
    species = {"gold": "maple", "red": "maple", "pine": "spruce"}.get(kind, "oak")
    heights = planting.FORMS[species]["heights"]
    index = Random(seed).randrange(len(heights))
    shape = planting.sample(species, index)
    logs, leaves = planting.shaped(shape, min(1, height / heights[index]))
    turn = 2 if lean < 0 else 0
    blocks = {}
    for x, y, z in logs:
        u, v = planting.rotate(x, z, turn)
        if (x, y-1, z) in logs or (x, y+1, z) in logs:
            role = "bark"
        elif (x-1, y, z) in logs or (x+1, y, z) in logs:
            role = "bark_x"
        else:
            role = "bark_z"
        blocks[u, y, v] = role
    gold = {"redleaf": "ochreleaf", "vermilion": "autumn", "russet": "russet", "autumn": "autumn"}
    for (x, y, z), color in leaves.items():
        u, v = planting.rotate(x, z, turn)
        if kind == "gold":
            role = gold[color]
        elif kind == "red":
            role = color
        else:
            role = FOLIAGE[kind][(y + (x + z) // 4) % 3]
        blocks.setdefault((u, y, v), role)
    return blocks


def natural_states(kind, shape):
    """树木落位后再导出实际的树皮和叶距。其他园林植被仍沿用古迹材质。"""
    species = {"red": "dark_oak", "gold": "dark_oak", "pine": "spruce"}[kind]
    logs, leaves = {}, {}
    for (x, y, z), role in shape.items():
        if role in ("bark", "bark_x", "bark_z"):
            capped = y > 0 and (shape.get((x, y-1, z)) != "bark" or shape.get((x, y+1, z)) != "bark")
            block = "wood" if capped else "log"
            logs[x, y, z] = f"minecraft:{species}_{block}[axis=y]"
        else:
            leaves[x, y, z] = "spruce_leaves" if kind == "pine" else role
    return logs | planting.leaf_states(logs, leaves)


def plant(scene, occupied):
    # 用最终施工格检查整棵树。高低错落的山地允许树根换台阶，不挪到桥下、檐下或水中。
    offsets = list(octarea(12))
    shrubs = {MATERIAL[name] for name in ("bush", "fern", "sprig")}

    def fits(x, y, z, blocks):
        for dx, dy, dz in blocks:
            u, h, v = x + dx, y + dy, z + dz
            if not (scene.x0 <= u <= scene.x1 and scene.z0 <= v <= scene.z1 and 0 <= h < scene.h):
                return False
            if (u, h, v) in occupied:
                return False
            at = scene.get(u, h, v)
            if at and not (dy < 2 and at in shrubs):
                return False
        return True

    scene.tree_states = {}
    for x, y, z, height, kind, lean in scene.plantings:
        roots = []
        for dx, dz in offsets:
            u, v = x + dx, z + dz
            if not (scene.x0 <= u <= scene.x1 and scene.z0 <= v <= scene.z1):
                continue
            ground = scene.soil(u, v)
            if ground > 0 and abs(ground - y) <= 6:
                distance = (dx ** 2 + dz ** 2 + (ground - y) ** 2) ** .5
                roots.append((distance, (u, ground, v)))
        roots.sort()
        # 同等距离下优先保留原树高。两侧狭窄的花池可以镜像分枝，不必搬到院外。
        best, chosen = float("inf"), None
        for size in range(height, 3, -1):
            reduction = height - size
            if reduction >= best:
                break
            blocks = silhouette(kind, size, lean, f"{scene.key}:{x}:{z}")
            mirror = {(-dx, dy, -dz): role for (dx, dy, dz), role in blocks.items()}
            for distance, root in roots:
                if distance + reduction >= best:
                    break
                shape = next((s for s in (blocks, mirror) if fits(*root, s)), None)
                if shape is not None:
                    best, chosen = distance + reduction, (root, shape)
                    break
        if chosen is None:
            raise ValueError((scene.key, kind, (x, y, z), "古迹树木没有可用的完整空间"))
        (u, ground, v), shape = chosen
        if kind in ("red", "gold", "pine"):
            for (dx, dy, dz), state in natural_states(kind, shape).items():
                scene.tree_states[u + dx, ground + dy, v + dz] = state
        with scene.layer(LAND):
            for (dx, dy, dz), role in shape.items():
                scene.set(role, u + dx, ground + dy, v + dz)
    scene.plantings = []
