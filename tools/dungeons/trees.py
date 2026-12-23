"""古迹的原木分枝、分层树冠和整株避让。"""

from math import cos, pi, sin
from random import Random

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


def crown(leaves, tip, radius, angle, colors, rng, conifer):
    # 枝端的叶簇顺枝条伸出，向一侧略偏。底部只垂一两撮叶子。
    x, y, z = tip
    reach = round(radius + 1)
    for dz in range(-reach, reach + 1):
        for dx in range(-reach, reach + 1):
            u = dx * cos(angle) + dz * sin(angle)
            v = dz * cos(angle) - dx * sin(angle)
            d = ((u - .25) ** 2 + (v * 1.23) ** 2) ** .5
            edge = radius + .34 * sin(2.2 * u + v) + rng.uniform(-.52, .48)
            if d > edge:
                continue
            high = 1 if d < edge * .72 else 0
            if d < edge * .32 and not conifer:
                high += 1
            low = -1 if d > .72 * radius and rng.random() < .36 else 0
            for i in range(low, high + 1):
                shade = min(2, max(0, i + rng.choice((0, 1, 1))))
                leaves[x + dx, y + i, z + dz] = colors[shade]


def silhouette(kind, height, lean, seed):
    """先做完整的树形，缩小或挪动时连枝带叶一起试放。"""
    rng = Random(seed)
    conifer = kind == "pine"
    colors = FOLIAGE[kind]
    wood, leaves = {(0, 0, 0): "bark"}, {}
    leader = (0, 0, 0)
    count = max(5, height // 2) if conifer else 4
    turn = rng.random() * 2 * pi
    for i in range(count + 1):
        t = i / count
        level = round(height * (.38 + .55 * t))
        joint = (round(lean * t), level, 0)
        limb(wood, leader, joint)
        leader = joint
        angle = turn + 2.4 * i + rng.uniform(-.28, .28)
        if i == count:
            tip = leader
            radius = 1.55 if conifer else height * .23
        else:
            length = height * ((.2 - .13 * t) if conifer else (.39 - .16 * t))
            rise = 1 if conifer else max(1, round(length * rng.uniform(.22, .44)))
            tip = (joint[0] + round(length * cos(angle)), level + rise, round(length * sin(angle)))
            radius = max(1.3, length * .92) if conifer else height * rng.uniform(.22, .27)
            limb(wood, joint, tip)
        crown(leaves, tip, radius, angle, colors, rng, conifer)
        if not conifer and i < count:
            inner = tuple(round(.5 * (a + b)) for a, b in zip(joint, tip))
            crown(leaves, inner, radius * .61, angle, colors, rng, False)
    # 镂空边缘可能留下只斜对角接触的叶片。只保留从原木能沿格面走到的部分。
    blocks = dict(wood)
    queue = list(wood)
    while queue:
        x, y, z = queue.pop()
        for pos in ((x-1, y, z), (x+1, y, z), (x, y, z-1), (x, y, z+1), (x, y-1, z), (x, y+1, z)):
            if pos in leaves and pos not in blocks:
                blocks[pos] = leaves[pos]
                queue.append(pos)
    return blocks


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
        with scene.layer(LAND):
            for (dx, dy, dz), role in shape.items():
                scene.set(role, u + dx, ground + dy, v + dz)
    scene.plantings = []
