"""按树位选择完整枝冠。施工时先留出原树，再逐棵核对树池、整株枝叶和檐廊。"""

import json
import sys
from collections import defaultdict
from functools import lru_cache
from hashlib import sha256
from pathlib import Path

from tools.lord_manors import native_trees
from tools.texture_pack import planting

from .kit import GRASS, WATER, slab

ROOT = Path(__file__).resolve().parents[3]
PLANTING = Path("blueprints/province_capitals/quarters/trees.json")
SHAPES = Path("tools/province_capitals/quarters/generated/native_trees.json")
SOFT = {"minecraft:short_grass", "minecraft:snow", "minecraft:fern", "minecraft:dead_bush"}
SOIL = {
    "minecraft:grass_block",
    "minecraft:dirt",
    "minecraft:coarse_dirt",
    "minecraft:podzol",
    "minecraft:rooted_dirt",
    "minecraft:snow_block",
    "minecraft:moss_block",
    "minecraft:sand",
    "minecraft:red_sand",
    "minecraft:gravel",
    "minecraft:mud",
}


def hashes():
    return {
        p.as_posix(): sha256((ROOT / p).read_bytes()).hexdigest()
        for p in (PLANTING, native_trees.CONFIG, native_trees.JAVA)
    }


def prepare(path):
    """用城主府的树苗、树种和原版 Feature 采集器，按街区选定的树位和种子生成。"""
    settings = json.loads((ROOT / native_trees.CONFIG).read_text())
    species = settings["species"]
    species["fancy_oak"] = {**species["oak"], "feature": "minecraft:fancy_oak"}
    cities = {}
    for region, sites in json.loads((ROOT / PLANTING).read_text())["sites"].items():
        trees = []
        for index, site in enumerate(sites):
            x, y, z = site["root"]
            width = species[site["kind"]]["soil_size"]
            soil = [[x + i, y - 1, z + j] for i in range(width) for j in range(width)]
            trees.append(
                dict(
                    id=f"{region}_{index}",
                    species=site["kind"],
                    seeds=[site["seed"]],
                    candidates=[dict(root=site["root"], soil=soil)],
                )
            )
        # 在空地上生成；建筑没有权限让生成器缩短树干或跳过一侧的叶片。
        cities[region] = dict(bounds=[[0, 0, 0], [2048, 256, 2048]], trees=trees, obstacles=[])
    data = dict(
        schema=1,
        minecraft_version=settings["minecraft_version"],
        engine_versions=native_trees.engine_versions(),
        source_hashes=hashes(),
        species=species,
        capture=settings["capture"],
        cities=cities,
    )
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, ensure_ascii=False))


@lru_cache(None)
def read_shapes():
    cfg = json.loads((ROOT / PLANTING).read_text())
    data = json.loads((ROOT / SHAPES).read_text())
    contents = json.dumps(data["cities"], ensure_ascii=False, separators=(",", ":")).encode()
    if (
        data["engine_versions"] != native_trees.engine_versions()
        or data["source_hashes"] != hashes()
        or sha256(contents).hexdigest() != data["content_sha256"]
        or set(data["cities"]) != set(cfg["sites"])
    ):
        raise ValueError("街区树位或原版树种已变，需执行 generateQuarterNativeTrees")
    return cfg, data["cities"]


def base(state):
    return (state or "").partition("[")[0]


def reserve(w):
    """树池避开入口、摊主和买家；原树的树脚也不铺砖。"""
    keep = set(w.original_roots)
    for road in w.c["roads"]:
        keep.update((x, z) for x, _, z in road["points"])
    for path in w.c.get("access_paths", ()):
        keep.update((x, z) for x, _, z in path["points"])
    hall = w.c["tianheng"]
    spots = [hall["entry"], hall["store"]["reader"], hall["auction"]["reader"], *hall["seats"]]
    spots.extend(v["position"] for v in w.c.get("market", []))
    spots.extend(v["entrance"] for v in w.c["buildings"] if v.get("entrance"))
    for x, _, z in spots:
        keep.update((a, b) for a in range(x - 1, x + 2) for b in range(z - 1, z + 2))
    return keep


def border(w, center, size, protected, tree):
    x, y, z = center
    rx, rz = size
    options = sorted(
        ((i, j) for i in range(1, rx + 1) for j in range(1, rz + 1)),
        key=lambda t: -(2 * t[0] + 1) * (2 * t[1] + 1),
    )
    for i, j in options:
        if not tree and min(i, j) < 2:
            continue
        patch = [(a, b) for a in range(x - i, x + i + 1) for b in range(z - j, z + j + 1)]
        if any(
            (a, b) in protected
            or not w.is_floor((a, y - 1, b))
            or w.top(a, b, SOFT) != y - 1
            or ((a, b) != (x, z) and (a, b) in w.tree_roots)
            for a, b in patch
        ):
            continue
        for a, b in patch:
            if abs(a - x) == i or abs(b - z) == j:
                w.put(a, y, b, slab("spruce" if w.r == "nanjiang" else "stone_brick"))
            elif not tree or (a, b) != (x, z):
                w.put(a, y - 1, b, GRASS)
                if (a + 2 * b) % 5 == 0:
                    w.put(a, y, b, "minecraft:azalea")
        protected.update(patch)
        return


def fits(w, shape, root):
    x, y, z = root
    if shape.keys() & w.ornaments:
        return False
    # 树池上只留一处种植穴。带板根的榕树要长在有连续地面的地方。
    tops = {}
    for (a, h, b), state in shape.items():
        if h < y:
            continue
        if not (0 <= a < w.ground.shape[1] and 0 <= b < w.ground.shape[0] and h < w.height):
            return False
        if (a, b) not in tops:
            tops[a, b] = w.top(a, b, SOFT)
        if tops[a, b] >= h:
            return False
        if h == y and (a, b) != (x, z) and (root in w.beds or base(w.get((a, y - 1, b))) not in SOIL):
            return False
        if any(w.tags.get((a + i, h, b + j)) == 2 for i, j in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            return False
    return True


def plant(w):
    cfg, records = read_shapes()
    group = records.get(w.r, {"trees": [], "blocks": []})
    roots = [tuple(t["root"]) for t in group["trees"]]
    if roots != [tuple(row["root"]) for row in cfg["sites"].get(w.r, ())]:
        raise ValueError(("原版生成结果缺少树位", w.r))
    forms = defaultdict(dict)
    for p, state in group["blocks"]:
        x, y, z = p
        root = min(roots, key=lambda pt: (pt[0] - x) ** 2 + (pt[2] - z) ** 2)
        forms[root][tuple(p)] = state
    protected = reserve(w)
    planted = 0
    for root, record in zip(roots, group["trees"], strict=True):
        x, y, z = root
        shape = forms[root]
        if root not in shape or (x, y - 1, z) not in shape:
            raise ValueError(("缺少完整树干和种植土", root))
        if (
            (x, z) in protected
            or not w.is_floor((x, y - 1, z))
            or any((x - a) ** 2 + (z - b) ** 2 < cfg["minimum_spacing"] ** 2 for a, b in w.tree_roots)
        ):
            continue
        # 若连小号树形都不合适，仍可使用在同一树位采集的原版树。
        choices = planting.candidates(record["species"], root, record["seed"], planter=True)
        selected = next((tree for tree in choices if fits(w, tree, root)), None)
        if selected:
            selected[x, y - 1, z] = shape[x, y - 1, z]
            shape = selected
        elif not fits(w, shape, root):
            continue
        size = w.beds.pop(root, None)
        if not size and base(w.get((x, y - 1, z))) not in SOIL:
            size = (1, 1)
        if size:
            border(w, root, size, protected, True)
        for j in range(y - 2, 0, -1):
            if w.get((x, j, z)) not in (None, WATER):
                break
            w.put(x, j, z, w.k.foot)
        for pos, state in shape.items():
            w.put(*pos, state)
        w.tree_roots.add((x, z))
        planted += 1
    for center, size in w.beds.items():
        if min(size) >= 2:
            border(w, center, size, protected, False)
    return planted


if __name__ == "__main__":
    prepare(Path(sys.argv[1]))
