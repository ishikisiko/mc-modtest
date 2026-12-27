"""在泉驿城的汲水院和驼棚试种望泉枣，保留原街坊供同机位切换。"""

import argparse
import json
from pathlib import Path
import shutil

from tools.province_capitals.vegetation import natural_tree
from tools.wilderness_landmarks.preview import Resources

from . import ximo
from .build import HERE, check_pack
from .city import CityFittings
from .craft import DIRT, GRASS, WATER, mc, rect
from .parcels import proposals
from .plots import read_plot
from .review import Review
from .sand_tree_art import BARK, SandTreeModels


WELL = (39, 11)
STABLE = (25, 53)
SAND = (ximo.SAND, mc("red_sand"))
RADIUS = 10
WATER_HEIGHT = 4


def grown_tree(turn):
    """一根主干分出三个高低不同的枝头。按州城树木的 y,z,x 顺序计算叶距。"""
    cells = {}

    def place(x, y, z, block):
        for _ in range(turn):
            x, z = -z, x
        cells[y, z, x] = block

    def spray(y, z, rows):
        for i, (left, right) in enumerate(rows):
            for x in range(left, right+1):
                place(x, y, z+i, "study:wangquan_leaves")

    # 低枝舒展，留出一个能从枣树下看到井架的开口。
    spray(4, -2, [(3, 4), (2, 4), (2, 4), (2, 4), (3, 4)])
    spray(5, -2, [(2, 3), (1, 4), (1, 4), (1, 4), (2, 3)])
    spray(6, -1, [(2, 2), (2, 3), (2, 2)])
    # 西侧的短枝和背面稍高的枝头之间能看见天空。
    spray(5, 0, [(-4, -3), (-5, -3), (-4, -2), (-4, -4)])
    spray(6, -1, [(-4, -4), (-5, -3), (-5, -2), (-4, -1), (-3, -3)])
    spray(7, 1, [(-4, -3), (-3, -2)])
    spray(6, -5, [(1, 2), (0, 3), (-1, 2), (0, 1)])
    spray(7, -5, [(1, 1), (-1, 2), (0, 3), (1, 1)])
    spray(8, -4, [(1, 1), (1, 2)])
    # 顶冠向主干另一侧偏，分成两瓣，轮廓避开整齐的台阶。
    spray(7, -2, [(-3, -2), (-3, -1), (-2, 0), (-1, 0)])
    spray(8, -3, [(-3, -2), (-4, -1), (-4, 0), (-3, 1), (-2, 1), (-1, 0)])
    spray(9, -2, [(-3, -2), (-3, -1), (-2, 0), (-1, 0)])

    for y in range(5):
        place(0, y, 0, "study:wangquan_log[axis=y]")
    for x, y, z in ((2, 3, 0), (-1, 4, 0), (-1, 5, 0), (-2, 5, -1), (-2, 6, -1), (-2, 7, -1)):
        place(x, y, z, "study:wangquan_log[axis=y]")
    along_x, along_z = ("z", "x") if turn % 2 else ("x", "z")
    for x, y, z in ((1, 3, 0), (2, 4, 0), (3, 4, 0), (-2, 5, 0), (-3, 5, 0), (-1, 7, -1)):
        place(x, y, z, f"study:wangquan_log[axis={along_x}]")
    for x, y, z in ((-1, 5, -1), (0, 5, -1), (0, 5, -2), (0, 6, -2), (0, 6, -3), (1, 6, -3), (-1, 7, 0)):
        place(x, y, z, f"study:wangquan_log[axis={along_z}]")
    tree = natural_tree([(0, 0, 0)], cells)
    if cells.keys() != tree.keys() or any(tree[p] != s for p, s in cells.items() if "_log[" in s):
        raise ValueError("树冠或枝干与树根断开")
    return {(x, y, z): state for (y, z, x), state in tree.items()}


def growth(blocks, root, turn):
    """先确定整棵树能否长成。返回替换树苗的完整方案，空间不足时不改动任何格子。"""
    x, z = root
    if blocks.get((x, -1, z)) not in SAND or blocks.get((x, 0, z)) != "study:shoot":
        return {}
    tree = {(x+dx, y, z+dz): state for (dx, y, dz), state in grown_tree(turn).items()}
    if any(p in blocks and p != (x, 0, z) for p in tree):
        return {}
    return tree


def waterside(blocks, root):
    """只在这次预览的地块内找露天的两格见方水面，取离树根最近的水格。"""
    x, z = root
    tops = {}
    for a, y, b in blocks:
        tops[a, b] = max(tops.get((a, b), y), y)
    water = {(a, y, b) for (a, b), y in tops.items()
             if abs(y+1) <= WATER_HEIGHT and blocks[a, y, b] == WATER}
    candidates = set()
    for a, y, b in water:
        pool = {(i, y, j) for i, j in rect(a, b, a+1, b+1)}
        if pool <= water:
            for i, _, j in pool:
                dx, dz = i-x, j-z
                if dx*dx + dz*dz <= RADIUS**2:
                    candidates.add((dx*dx + dz*dz, dx, dz))
    if not candidates:
        return None
    _, dx, dz = min(candidates)
    if abs(dx) >= abs(dz):
        return (1 if dx > 0 else -1, 0)
    return (0, 1 if dz > 0 else -1)


def fruit(blocks, tree, root):
    side = waterside(blocks, root)
    if not side:
        return {}
    return fruit_positions(blocks, tree, root, side)


def fruit_positions(blocks, tree, root, side):
    dx, dz = side
    x, z = root
    # 沿临水的树冠外缘，在三处枝叶下挂果。摘完后可以换边，无须挪动原木。
    tips = []
    for (a, y, b), state in tree.items():
        reach = (a-x)*dx + (b-z)*dz
        across = (b-z)*dx - (a-x)*dz
        below = a, y-1, b
        if "_leaves[" in state and reach >= 2 and 4 <= y <= 6 and below not in blocks:
            tips.append((-reach, y, across, below))
    chosen = {}
    for target in (0, -2, 2):
        if not tips:
            break
        _, _, across, point = min(tips, key=lambda t: (abs(t[2]-target), t[0], t[1]))
        chosen[point] = f"study:bunch[turn={len(chosen)}]"
        tips = [t for t in tips if abs(t[2]-across) >= 2]
    return chosen


def trials(ward, plot):
    # 只换掉这两片草床和上面的金合欢、杂草，院里的石凳、井架和街灯都留在原位。
    for p in ward.trees:
        if not ward.blocks.pop(p).startswith("minecraft:acacia_"):
            raise ValueError(("树种已变", p))
    ward.trees.clear()
    for x, z, plant in ((38, 5, "flowering_azalea"), (39, 6, "fern"), (41, 16, "azalea"), (42, 17, "oxeye_daisy")):
        if ward.blocks.pop((x, 0, z)) != mc(plant):
            raise ValueError(("草床上的植物已变", x, z))
    for bounds in ((37, 4, 42, 18), (21, 49, 29, 57)):
        for x, z in rect(*bounds):
            if ward.blocks[x, -1, z] not in (GRASS, DIRT) or ward.blocks[x, -2, z] != ximo.SAND:
                raise ValueError(("原有沙基或树床已变", x, z))
            ward.blocks[x, -1, z] = ximo.SAND
    for x, z in (WELL, STABLE):
        ward.set(x, 0, z, "study:shoot")
        ward.trees.add((x, 0, z))
    yield "young"

    trees = {}
    for root, turn in ((WELL, 0), (STABLE, 1)):
        tree = growth(ward.blocks, root, turn)
        if not tree or any((x, z) in plot.reserved or (x, z) in plot.lane for x, y, z in tree):
            raise ValueError(("缺少净空或占用留地、街巷", root))
        ward.blocks.update(tree)
        ward.trees.update(tree)
        trees[root] = tree
    yield "picked"

    ripe = fruit(ward.blocks, trees[WELL], WELL)
    if len(ripe) != 3 or waterside(ward.blocks, WELL) != (1, 0) or waterside(ward.blocks, STABLE):
        raise ValueError(("汲水院和驼棚的水面或挂果点不符", ripe))
    ward.blocks.update(ripe)
    ward.trees.update(ripe)
    yield "ripe"


def export_skins(shapes, blocks, out, stage):
    # 三套树皮用相同面表。只替换图集，切换时不重载整座城。
    geometry = None
    for key, (_, colors, rows) in BARK.items():
        shapes.kit.bark(colors, rows)
        info = shapes.ward(blocks, out, stage)
        mesh = (out/(stage+".fittings.gz")).read_bytes()
        if geometry is not None and geometry != mesh:
            raise ValueError(("更换树皮改变了几何", key))
        geometry = mesh
        for suffix in (".fittings.png", ".fittings-colors.png"):
            (out/(stage+suffix)).replace(out/(stage+"-"+key+suffix))
    return info


def build(bundle, city, out):
    version = check_pack(bundle)
    resources = Resources(bundle, None)
    plan, = (p for p in proposals(resources) if p["id"] == "ximo")
    plot = read_plot(resources, plan)
    source = (city/"cities.js").read_text(encoding="utf-8")
    catalog = json.loads(source.partition("=")[2].strip().removesuffix(";"))
    town = catalog["cities"]["ximo"]
    if (catalog["version"] != version or town["bundle"] != plot.binding["bundle_sha256"]
            or town["lot"] != list(plan["size"]) or town["reserve"] != list(plan["reserve"])
            or town["origin"] != [plan["origin"][0], plot.parcel["floor_y"], plan["origin"][1]]):
        raise ValueError("街坊预览与分包不匹配")
    out.mkdir(exist_ok=True, parents=True)
    shapes = CityFittings(resources, plot)
    shapes.kit = SandTreeModels(resources)
    ward = ximo.build(plan, shapes.kit.wares("ximo"))
    plot.finish(ward)
    review = Review(shapes.kit)
    review.check(ward, plot=plot)
    stages = {"old": shapes.ward(ward.blocks, out, "old")}
    for stage in trials(ward, plot):
        blocks = ward.blocks
        stops = review.walk(ward, plot=plot)
        if stage == "young":
            stages[stage] = shapes.ward(blocks, out, stage)
        else:
            stages[stage] = export_skins(shapes, blocks, out, stage)
        print(stage, len(blocks), "格，走通", len(stops), "处，留地", len(plot.reserved), "格",
              [p for p, state in blocks.items() if state.startswith("study:bunch")])
    names = {key: name for key, (name, _, _) in BARK.items()}
    data = json.dumps({"town": town, "stages": stages, "skins": names, "radius": RADIUS}, ensure_ascii=False)
    (out/"trial.js").write_text("const TRIAL = "+data+";\n", encoding="utf-8")
    for suffix in (".faces.gz", ".png", "-colors.png", "-medium.png", ".parts.gz", ".parts.png",
                   ".fittings.gz", ".fittings.png", ".fittings-colors.png", ".street.gz", ".street.png"):
        shutil.copyfile(city/("ximo"+suffix), out/("ximo"+suffix))
    for name in ("current-iron.png", "current-plank.png", "viewer.js", "doors.js", "sun.js",
                 "three.min.js", "OrbitControls.js"):
        shutil.copyfile(city/name, out/name)
    shutil.copyfile(HERE/"sand_tree.html", out/"index.html")
    shutil.copyfile(HERE/"sand_tree.js", out/"sand_tree.js")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--bundle", type=Path, required=True)
    parser.add_argument("--city", type=Path, required=True, help="residence_study.build 生成的整城预览目录")
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    build(args.bundle, args.city, args.out)
