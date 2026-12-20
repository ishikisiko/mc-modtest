"""在铁匠原岗位所在的店内布置手工作坊，局部 +z 朝向店门。"""

from .furnish import ores
from .kit import DIRS, WATER, node, qdir, vec
from .streetlife import cabinet


def tool_rack(p):
    """木挂板上悬两把长短锤和一对火钳。"""
    k = p.k
    iron = k.mat("metal")
    boxes = [(k.frame + "x", 0, y, 0, 16, y + 3, 2) for y in (3, 11)]
    for x, head, length in ((3, 10, 9), (9, 9, 7)):
        boxes.extend([
            (k.woodlight, x, head - length, 3, x + 1, head + 2, 5),
            (iron, x - 2, head, 2, x + 3, head + 3, 6),
            (k.accent, x, head + 1, 6, x + 1, head + 2, 7),
        ])
    for x in (13, 15):
        boxes.append((iron, x, 1, 2, x + 1, 14, 4))
    boxes.append((k.accent, 13, 6, 4, 16, 8, 5))
    p.put(0, 0, 0, k.unit("smithTools", "锻锤与火钳", boxes, p.q))


def work_line(p):
    k = p.k
    face = DIRS[p.q]
    # 窑和水槽必须与锻器台同层、正交相邻，砧面上方留给实际工件和锻锤。
    for x, name in enumerate(("assembly_table", "forging_table", "heating_kiln", "forging_anvil", "quenching_trough")):
        state = "filled=true" if name == "quenching_trough" else "lit=false"
        p.put(x, 0, 0, f"yuanxian:{name}[facing={face},{state}]")
    p.fill(0, -1, 0, 6, -1, 2, "minecraft:polished_andesite")
    # 池面低于地坪一格。四格下方均为实心石底，任取一格仍有两个相邻源。
    p.fill(5, -2, 0, 6, -2, 1, "minecraft:stone_bricks")
    p.fill(5, -1, 0, 6, -1, 1, WATER)
    p.put(5, 1, 0, k.unit("smithSpout", "铜制出水口", [
        (k.stone, 3, 1, 0, 13, 14, 3),
        (k.accent, 5, 6, 3, 11, 11, 10),
        (k.accent, 5, 4, 8, 11, 6, 11),
        (k.mat("metal"), 6, 4, 9, 10, 5, 10),
    ], p.q))
    tool_rack(p.local(0, 1, 0))
    p.put(2, 2, 0, k.unit("smithHood", "窑口集烟罩", [
        (k.mat("metal"), 0, 0, 0, 16, 4, 15),
        (k.accent, 0, 1, 15, 16, 3, 16),
        (k.mat("metal"), 2, 4, 0, 14, 9, 13),
        (k.mat("metal"), 4, 9, 0, 12, 16, 9),
    ], p.q))
    p.light(4, 2, 0, "白")


def fitting_bench(p):
    """试装案上放待装柄的刀身和叠好的锭料。"""
    k = p.k
    p.fill(-1, 0, 0, 1, 0, 0, k.goods(p.q, "案"))
    p.put(-1, 1, 0, k.goods(p.q, "刀"))
    bars = [(node("iron_block"), x, 0, z, x + 6, 3, z + 4)
            for x in (1, 9) for z in (1, 6, 11)]
    bars.extend((node("copper_block"), x, 3, 4, x + 4, 6, 12) for x in (3, 9))
    p.put(1, 1, 0, k.unit("smithBillets", "备料锭", bars, p.q))


def stockroom(p, building):
    """两翼交接处留出通路，按侧室的实际内宽和进深安排货架与备料桌。"""
    width = building["size"][0]
    hall, wing = sorted((v["bounds_cells"] for v in building["volumes"]), key=lambda b: b[3])
    left, right = wing[0] + 1 - (width - 3), wing[2] - 1 - (width - 3)
    start, end = hall[3] - 1, wing[3] - 3
    mid = (start + end) // 2
    k = p.k
    cabinet(p.local(left, 0, mid, 1), min(2, (end - start - 2) // 2), "剑", tall=2)
    stores = p.local(right, 0, mid, 3)
    for u, ore in enumerate(("iron_ore", "copper_ore", "coal_ore"), -1):
        stores.put(u, 0, 0, f"minecraft:barrel[facing={DIRS[stores.q]},open=false]")
        ores(stores.local(u, 1, 0), ore)
    p.fill(left, 3, mid, right, 3, mid, k.beamx(p.q))
    p.light((left + right) // 2, 2, mid, "黄")
    if right - left >= 8:
        for x in range(left + 3, right - 2):
            p.put(x, 0, mid, k.goods(p.q, "案"))
        p.put(left + 3, 1, mid, k.goods(p.q, "刀"))
        p.put(right - 3, 1, mid, k.goods(p.q, "炭"))


def furnish(w):
    job = next(place for place in w.c["life"]["places"] if place["id"] == "smith_work")
    x, y, z = job["block_pos"]
    # 中州以锻造台和相邻站位定向，七座铁作院以搬迁、旋转后的建筑朝向定向。
    if w.r == "zhongzhou":
        dx, dz = job["pos"][0] - x, job["pos"][2] - z
        q = next(i for i in range(4) if vec(-1, 0, i) == (dx, dz))
        p = w.frame(x, y, z, q)
        work_line(p.local(-7, 0, -5))
        p.put(-7, 0, -3, "minecraft:crafting_table")
        p.put(0, 0, -3, f"minecraft:grindstone[face=floor,facing={DIRS[(q + 3) % 4]}]")
        p.put(0, 0, -2, p.k.counter(q, display=True))
        p.put(0, 1, -2, p.k.goods(q, "铁"))
        p.put(0, 1, -5, p.k.goods(q, "炭"))
        p.light(-3, 2, -1, "黄")
        return

    building = next(b for b in w.c["buildings"] if b["id"] == job["building_id"])
    p = w.frame(x, y, z, qdir(building["facing"]))
    k = p.k
    work_line(p.local(-11, 0, 0))
    p.put(-12, 0, 0, "minecraft:crafting_table")
    p.put(-13, 0, 0, f"minecraft:grindstone[face=floor,facing={DIRS[p.q]}]")
    p.put(-14, 0, 0, "minecraft:barrel[facing=up,open=false]")
    p.put(-14, 1, 0, k.goods(p.q, "炭"))
    p.fill(-14, 3, 0, 0, 3, 0, k.beamx(p.q))
    p.light(-12, 2, 0, "黄")
    p.light(-2, 2, 0, "黄")
    # 睡铺与炭箱之间立半透木屏，地面保留通向床侧的走道。
    screen = p.local(7 - building["size"][0], 0, 1, 1)
    for u in (-1, 0):
        screen.put(u, 0, 0, k.panel(screen.q))
        screen.put(u, 1, 0, k.grille(screen.q, "方", False))
    fitting_bench(p.local(-9, 0, 4))
    for u in (-2, -1, 0):
        p.put(u, 0, 2, k.counter(p.q, display=True))
    p.put(0, 1, 2, k.goods(p.q, "剑"))
    p.put(-2, 1, 2, k.goods(p.q, "书"))
    tool_rack(p.local(0, 1, 0))
    stockroom(p, building)
