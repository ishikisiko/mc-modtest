"""预览树形到实际方块的唯一转换。坐标统一为 x,y,z，原点是紧挨种植土的第一格原木。"""
from functools import lru_cache
import json
from pathlib import Path
from random import Random

from . import tree_shapes

CONFIG = json.loads(Path(__file__).with_name("trees.json").read_text())
FORMS = CONFIG["forms"]
MAPLE = ("redleaf", "vermilion", "russet", "autumn", "ochreleaf")
SOURCES = ("tools/texture_pack/planting.py", "tools/texture_pack/trees.json", "tools/texture_pack/tree_shapes.py")
FACES = ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))


def rotate(x, z, turns, pivot=0):
    """粗干绕四格中心旋转，始终占原来那四格种植土。"""
    for _ in range(turns % 4):
        x, z = pivot - z, x
    return x, z


@lru_cache(None)
def sample(kind, index, planter=False):
    profile = FORMS[kind]
    shape = getattr(tree_shapes, profile["shape"])
    args = [profile["seed"] + index, profile["heights"][index]]
    if "bloom" in profile:
        args.append(profile["bloom"][index])
    if planter and kind in ("dark_oak", "jungle"):
        return shape(*args, planter=True)
    return shape(*args)


def shaped(cells, scale=1, pivot=0):
    """窄院和树池整株等比缩放。相邻的两格最多相差一格，重合处保留木料。"""
    logs, leaves = {}, {}
    for (x, y, z), name in cells.items():
        if y < 0:  # 预览的板根埋在地表下的一格不替换实际种植土
            continue
        px = round((x - pivot / 2) * scale + pivot / 2)
        pz = round((z - pivot / 2) * scale + pivot / 2)
        pos = px, round(y * scale), pz
        if name in MAPLE or name.endswith("_leaves"):
            leaves.setdefault(pos, name)
        else:
            logs.setdefault(pos, name)
    return logs, leaves


def leaf_steps(logs, leaves):
    """按原版六面邻接计算叶距；不让断开的叶团进蓝图。"""
    queue = list(logs)
    distance = dict.fromkeys(queue, 0)
    for x, y, z in queue:
        steps = distance[x, y, z] + 1
        if steps > 6:
            continue
        for dx, dy, dz in FACES:
            pos = x + dx, y + dy, z + dz
            if pos in distance or pos not in leaves:
                continue
            distance[pos] = steps
            queue.append(pos)
            yield pos, steps


def leaf_states(logs, leaves):
    states = {}
    for pos, steps in leaf_steps(logs, leaves):
        name = leaves[pos]
        if name in MAPLE:
            block = "yuanxian:dungeon_" + name
        else:
            block = "minecraft:" + ("dark_oak_leaves" if name == "elder_leaves" else name)
        states[pos] = f"{block}[distance={steps},persistent=false,waterlogged=false]"
    return states


def settle_canopies(planted):
    """成片种植时，接壤的两株可以共用更近的枝干。保留各叶块原有颜色。"""
    logs = [p for p, state in planted.items() if "_log[" in state or "_wood[" in state]
    leaves = {p for p, state in planted.items() if "[distance=" in state and "persistent=false" in state}
    for pos, steps in leaf_steps(logs, leaves):
        name = planted[pos].partition("[")[0]
        planted[pos] = f"{name}[distance={steps},persistent=false,waterlogged=false]"
        leaves.remove(pos)
    if leaves:
        raise ValueError(("有树叶未连回枝干", min(leaves)))


@lru_cache(None)
def template(kind, index, scale=1, planter=False):
    """保留预览的六面树皮。板根和气根的末端用木块，主干根位用原木，便于整树采伐区分。"""
    thick = kind == "dark_oak" or (kind == "jungle" and not planter)
    logs, leaves = shaped(sample(kind, index, planter), scale, int(thick))
    states = {}
    for (x, y, z), name in logs.items():
        wood, axis = name.rsplit("_", 1)
        if y == 0 and thick and (x not in (0, 1) or z not in (0, 1)):
            axis = "w"
        block = f"{wood}_wood[axis=y]" if axis == "w" else f"{wood}_log[axis={axis}]"
        states[x, y, z] = "minecraft:" + block
    states.update(leaf_states(logs, leaves))
    if not states[0, 0, 0].endswith("_log[axis=y]") or len(states) == len(logs):
        raise ValueError(("树形缺少树根或树冠", kind, index, scale))
    return states


def bamboo(height, seed):
    """原版成熟竹竿。顶端两节大叶，中段隔节疏生小叶。"""
    rng = Random(seed)
    config = CONFIG["bamboo"]
    for y in range(height):
        gap = height - y
        leaves = "none"
        if gap <= 2:
            leaves = "large"
        elif gap == 3 or (y > height * config["first_leaf"] and gap % 2 and rng.random() < config["leaf_chance"]):
            leaves = "small"
        yield f"minecraft:bamboo[age=1,leaves={leaves},stage={int(gap == 1)}]"


def candidates(kind, root, seed, *, turns=None, max_height=None, scales=None, planter=False):
    """按原树位试放，先转向再缩尺，调用方对整株执行场地检查。"""
    x, y, z = root
    rng = Random(str(seed))
    if kind == "bamboo":
        height = min(max_height or 17, rng.randint(8, 17))
        yield {(x, y + i, z): state for i, state in enumerate(bamboo(height, str(seed)))}
        return
    kind = {"pine": "spruce", "fancy_oak": "oak"}.get(kind, kind)
    count = len(FORMS[kind]["heights"])
    start = rng.randrange(count)
    if turns is None:
        turns = rng.randrange(4)
    pivot = int(kind == "dark_oak" or (kind == "jungle" and not planter))
    for scale in scales or (1, *CONFIG["courtyard_scale"]):
        # 独立树池的位置固定，可以多试几种分枝，尽量保持树高。
        for offset in range(count if planter else 1):
            cells = template(kind, (start + offset) % count, scale, planter)
            if max_height is not None and any(dy >= max_height for _, dy, _ in cells):
                continue
            for turn in range(turns, turns + 4):
                result = {}
                for (dx, dy, dz), state in cells.items():
                    u, v = rotate(dx, dz, turn, pivot)
                    result[x + u, y + dy, z + v] = state
                yield result
