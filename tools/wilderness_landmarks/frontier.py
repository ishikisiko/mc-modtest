"""栎冠树屋、冰封旧渡、盐壳商车、熔沟铁索桥和晶噬小庙。"""
from math import atan2, ceil, cos, degrees, floor, hypot, pi, radians, sin

from .geometry import Model
from .joinery import (PX, boards, brace, glyph, jar, lantern, line, lobes, pole, ribbon, roll, seat, stroke, table)


def bough(m, a, b, log="oak_log"):
    """从 a 到 b 用原版原木接一根枝，木纹朝向与原版大橡树的取法一致。"""
    n = max(abs(q-p) for p, q in zip(a, b))
    spots = [a]
    for i in range(1, n+1):
        goal = [round(p+(q-p)*i/n) for p, q in zip(a, b)]
        # 一次只挪一个方向，相邻两块总是面贴面。
        for k in (0, 2, 1):
            if spots[-1][k] != goal[k]:
                spots.append((*spots[-1][:k], goal[k], *spots[-1][k+1:]))
    for x, y, z in spots:
        dx, dz = abs(x-a[0]), abs(z-a[2])
        axis = "y" if not max(dx, dz) else "x" if dx >= dz else "z"
        if (x, y, z) not in m.fixed:
            m.fix(f"{log}[axis={axis}]", x, y, z)


def give_way(m, spare=()):
    """细构件伸进真实方块的部分裁掉。spare 是留给宝箱的格子。"""
    kept, held = [], {*m.fixed, *spare}
    for p in m.parts:
        spans = [range(floor(p[i]), ceil(p[i+3])) for i in range(3)]
        cells = [(x, y, z) for x in spans[0] for y in spans[1] for z in spans[2]]
        if not any(c in held for c in cells):
            kept.append(p)
            continue
        for c in cells:
            if c not in held:
                kept.append((*(max(p[i], c[i]) for i in range(3)), *(min(p[i+3], c[i]+1) for i in range(3)), *p[6:]))
    m.parts = kept


def grow(m, state, spots):
    """真实花草。被构件占住的格子跳过。"""
    for x, y, z in spots:
        if (x, y, z) in m.cells or (x, y, z) in m.fixed or (x, y, z) in m.frame.pieces or any(
                p[0] < x+1 and p[3] > x and p[1] < y+1 and p[4] > y and p[2] < z+1 and p[5] > z for p in m.parts):
            continue
        m.fix(state, x, y, z)


def oak_treehouse():
    m = Model(16, 15, 35)

    def land(x, z):
        d = hypot((x-1.5)/6.3, (z-9.5)/6.0)
        if d < .78:
            return -2
        if d < 1:
            return -1
        return 1 if x >= 14 and z <= 3 or x == 15 and z <= 5 else 0
    m.ground("oak_hollow", land, bottom=-4)
    m.water(0, 0, 9, 15, -2, 0)

    # 老栎全用原版橡木和树叶：树身三格见方，往上收成十字。
    for y in range(9):
        for x in (9, 10, 11):
            for z in (7, 8, 9):
                if x == 10 or z == 8 or y < 2 or y < 4 and (x, z) in ((11, 7), (9, 7)):
                    m.fix("oak_log[axis=y]", x, y, z)
    for x, y, z, axis in ((12, 0, 8, "x"), (13, 0, 8, "x"), (12, 0, 7, "x"), (12, 1, 8, "x"), (10, 0, 6, "z"), (10, 0, 5, "z"), (11, 0, 6, "z"),
                          (10, 1, 6, "z"), (8, 0, 8, "x"), (8, 0, 7, "x"), (7, -1, 8, "x"), (7, 0, 8, "x"), (12, 0, 5, "z")):
        m.fix(f"oak_wood[axis={axis}]", x, y, z)
    for x, z in ((10, 8), (10, 7), (11, 8)):
        m.fix("oak_log[axis=y]", x, 9, z)
    for a, b in (((10, 10, 8), (10, 13, 8)), ((11, 8, 7), (14, 11, 4)), ((9, 8, 9), (4, 11, 11)), ((9, 9, 7), (6, 12, 3)),
                 ((11, 8, 9), (13, 10, 12)), ((10, 9, 9), (9, 12, 12))):
        bough(m, a, b)

    f = m.frame
    # 绕树上两格、三格和一格。每次换向都先站上整块歇脚板。
    f.flight(10, 0, 10, 2, 1, "oak", 1)
    f.put(12, 1, 10, "oak", "deck")
    f.flight(12, 2, 9, 3, 1, "oak")
    f.put(12, 4, 6, "oak", "deck")
    for z in (7, 8, 9):
        f.put(12, 12-z, z, "oak", "stair_rail")
    f.put(11, 5, 6, "oak", "stair", 3)
    f.put(8, 5, 7, "oak", "deck")
    for x in (8, 9, 10):
        f.put(x, 5, 6, "oak", "deck", 1)
        f.put(x, 5, 5, "oak", "deck", 1)
        f.put(x, 6, 5, "cedar", "rail")
    for x in (1, 7):
        for z in (2, 11):
            f.column(x, z, land(x, z), 4)
    f.column(1, 6, land(1, 6), 4)
    for x in range(1, 8):
        for z in range(1, 13):
            f.put(x, 5, z, "oak", "deck")
        if x in (1, 7):
            continue
        for z in (2, 11):
            f.put(x, 4, z, "cedar", "beam")
    for x in (1, 7):
        for z in (1, 6):
            f.column(x, z, 6, 8)
        for z in range(2, 6):
            f.put(x, 6, z, "cedar", "panel", 1)
            f.put(x, 7, z, "cedar", "lattice" if z in (3, 4) else "panel", 1)
            f.put(x, 8, z, "cedar", "beam", 1)
    for x in range(2, 7):
        for z in (1, 6):
            f.put(x, 8, z, "cedar", "beam")
            if z == 6 and x in (4, 5):
                continue
            f.put(x, 6, z, "cedar", "panel")
            f.put(x, 7, z, "cedar", "lattice" if x in (3, 4, 5) else "panel")
    f.gable(4, 0, 8, 10, 3, 3, "shake", 1)
    m.bed("straw", 6, 6, 3)
    f.put(2, 6, 5, "oak", "bench")
    f.put(1, 8, 7, "lantern", "lamp")
    # 水边廊台保留两处开口：一处进屋，一处接上树梯。
    for z in range(7, 12):
        f.put(1, 6, z, "cedar", "rail", 1)
        if z >= 8:
            f.put(7, 6, z, "cedar", "rail", 1)
    for x in (1, 2, 3, 4, 6, 7):
        f.put(x, 6, 12, "cedar", "rail")
    f.put(3, 6, 9, "oak", "table")
    for z in (8, 10):
        f.put(3, 6, z, "oak", "bench")
    f.column(5, 12, 6, 8)
    f.put(5, 8, 13, "bronze", "pulley", 1)
    for y in range(3, 8):
        f.put(5, y, 13, "rope", "tie")
    m.fix("barrel[facing=up]", 5, 2, 13)
    f.put(6, 8, 10, "lantern", "lamp")
    f.put(4, 9, 11, "lantern", "lamp")
    lobes(m, ((9.9, 14.3, 7.4, 4.3, 1.9, 4.0), (13.3, 12.2, 5.0, 2.8, 1.7, 3.2), (4.0, 12.6, 11.9, 3.1, 1.25, 2.4),
              (6.0, 13.8, 3.4, 3.6, 1.4, 2.9), (13.2, 11.6, 11.9, 2.5, 1.35, 2.3), (8.8, 13.3, 11.4, 2.9, 1.3, 2.5), (1.9, 12.9, 6.4, 1.7, .9, 1.9)),
          (0, 0, 16, 15), ("leaf", "leaf"), 10)
    m.path([(9, 0, 13), (9, 0, 14), (10, 0, 14), (9, 0, 12), (8, 0, 13)], "gravel")
    grow(m, "mossy_cobblestone", [(14, 0, 10), (15, 1, 1)])
    grow(m, "mossy_cobblestone_slab", [(12, 0, 13), (13, 0, 10), (8, 0, 1)])
    grow(m, "short_grass", [(x, 0, z) for x, z in ((12, 2), (13, 7), (14, 11), (11, 13), (9, 1), (13, 14), (15, 8), (11, 2))])
    grow(m, "fern", [(14, 0, 6), (15, 0, 11), (10, 0, 2)])
    grow(m, "lily_pad", [(3, 0, 13), (1, 0, 9), (4, 0, 8), (6, 0, 10), (2, 0, 5)])
    m.approach(9.6, 0, 14.4)
    return m


def icebound_ferry():
    m = Model(16, 13, 36)
    lake = lambda x, z: 1 if z <= 1 or z == 2 and x in (0, 1, 2, 11, 12, 13, 14, 15) else 0
    m.ground("mirror_ice", lake, bottom=-4)
    for z in range(13):
        for x in range(16):
            if lake(x, z) == 0 and z > 2:
                drift = z == 3 and roll(x, z) < .5 or x+z > 25 or x == 0 and z > 10
                for y in range(-3, 0):
                    m.earth[x, y, z] = "snow_block" if y == -1 and drift else "packed_ice"
    # 雪岸包住树脚的种植土。
    for x in (12, 13, 14):
        m.earth[x, 0, 3] = "snow_block"
    f = m.frame
    # 在三层冰壳里挖出舱和船底。两边的缺口相对，从冰面各下两级。
    for x in range(3, 11):
        for z in range(5, 9):
            for y in (-2, -1):
                m.earth.pop((x, y, z))
            m.cell(x, -2, z, "spruce")
    m.room(3, -2, 5, 11, 1, 9)
    for x in range(3, 11):
        for z, turn in ((5, 2), (8, 0)):
            if x in (8, 9):
                f.put(x, -1, z, "spruce", "stair", (turn+2) % 4)
            else:
                m.cell(x, -1, z, "spruce")
                f.put(x, 0, z, "spruce", "panel", turn)
    for z in (6, 7):
        m.cell(3, -1, z, "spruce")
        m.cell(10, -1, z, "spruce")
        f.put(2, 0, z, "spruce", "bevel", 2 if z == 6 else 1)
        f.put(3, 0, z, "spruce", "panel", 1)
        f.put(10, 0, z, "spruce", "stair", 1)
    # 舱篷的前后端各缺一块，雪只落在有完整承面的篷顶上。
    for x in range(3, 8):
        if x != 3:
            f.put(x, 1, 5, "black_mat", "awning", 2)
        if x != 7:
            f.put(x, 1, 8, "black_mat", "awning")
        for z in (6, 7):
            f.put(x, 1, z, "black_mat", "vault")
            if x < 6 or x == 6 and z == 7:
                m.fix("snow[layers=2]", x, 2, z)
    m.fix("lantern[hanging=false,waterlogged=false]", 4, -1, 7)

    for x in (11, 12, 13):
        for z in range(5, 9):
            f.put(x, 0, z, "spruce", "deck")
        for z in (5, 8):
            f.put(x, 1, z, "spruce", "rail")
    for z in (6, 7):
        f.put(14, 0, z, "spruce", "bevel", 3 if z == 6 else 0)
        f.put(14, 1, z, "spruce", "stair", 1)
    f.column(14, 7, 2, 4)
    f.put(15, 4, 7, "cedar", "lintel")
    f.put(15, 3, 7, "lantern", "lamp")
    f.put(13, 1, 7, "bronze", "winch")
    # 横帆分为整幅和撕裂两种，分别用在中段和破边。斜索从篷顶引向桅杆。
    for y in (1, 2, 3):
        f.put(11, y, 6, "cedar", "post")
    for y, left, right in ((4, 5, 8), (5, 5, 8), (6, 5, 7), (7, 5, 7)):
        for z in range(left, right+1):
            torn = (y, z) in ((4, 5), (4, 8), (5, 8), (7, 7))
            f.put(11, y, z, "linen", "torn" if torn else "sail", 1)
    f.put(11, 8, 6, "cedar", "bollard")
    for i in range(5):
        f.put(6+i, 2+i, 6, "rope", "stay")

    # 北岸木栈和渡字牌与船身分开，仍能从搁浅的船直接上岸。
    for x in (4, 5, 6):
        f.put(x, 0, 2, "spruce", "deck", 1)
        f.put(x, 0, 3, "spruce", "stair")
    f.put(2, 1, 1, "cedar", "foot")
    f.put(2, 2, 1, "board", "ferry")
    f.put(2, 3, 1, "dressed", "half")
    for x, z in ((1, 7), (2, 5), (2, 8), (3, 9), (6, 9), (11, 9), (13, 4), (14, 8)):
        f.put(x, 0, z, "lake_ice", "cairn" if x in (1, 3, 13) else "rock", z % 4)
    # 背坡的云杉只在每列最高的树叶上积雪。
    m.native_tree(13, 2, "beiyuan_6")
    crown = {}
    for (x, y, z), state in m.fixed.items():
        if state.startswith("minecraft:spruce_leaves["):
            crown[x, z] = max(y, crown.get((x, z), y))
    grow(m, "snow[layers=2]", [(x, y+1, z) for (x, z), y in crown.items()])
    grow(m, "stone", [(0, 1, 0), (9, 1, 0)])
    grow(m, "stone_slab", [(1, 1, 0), (15, 0, 12), (0, 0, 12)])
    grow(m, "snow[layers=2]", [(0, 2, 0), (9, 2, 0), (10, 1, 0)])
    m.approach(9.4, 0, 11.9)
    m.marks["bank"] = [5, 1, 0]
    return m


def disc(m, plane, u, v, r0, r1, w0, w1, mat, gap=None):
    """逐像素的圆环，r0 为 0 时是圆饼。plane 为 xy 时竖着，xz 时平放。gap(角度) 为真的地方缺一块。"""
    runs = []
    n = ceil(r1*16)
    for k in range(-n, n):
        h = (k+.5)/16
        if abs(h) >= r1:
            continue
        far, near = (r1*r1-h*h)**.5, max(0, r0*r0-h*h)**.5
        for a, b in ((-far, -near), (near, far)) if near else ((-far, far),):
            a, b = round((u+a)*16)/16, round((u+b)*16)/16
            if b <= a or gap and gap(degrees(atan2(h, (a+b)/2-u))):
                continue
            last = next((r for r in runs if r[0] == a and r[1] == b and r[3] == k), None)
            if last:
                last[3] = k+1
            else:
                runs.append([a, b, k, k+1])
    for a, b, k0, k1 in runs:
        c, d = v+k0/16, v+k1/16
        m.part(*((a, c, w0, b, d, w1) if plane == "xy" else (a, w0, c, b, w1, d)), mat)


def mound(m, cx, cz, rx, rz, h, mats, y=0, keep=None):
    """贴地结起来的一片壳，边缘薄、中间高，高低不匀。"""
    for i in range(floor((cx-rx)*4), ceil((cx+rx)*4)):
        for k in range(floor((cz-rz)*4), ceil((cz+rz)*4)):
            x, z = i/4, k/4
            d = ((x+.125-cx)/rx)**2+((z+.125-cz)/rz)**2
            if d >= 1 or x < 0 or z < 0 or x+.25 > m.w or z+.25 > m.d or keep and not keep(x, z):
                continue
            top = h*(1-d)**.7*(.55+.45*roll(i, k, 3))
            m.part(x, y, z, x+.25, y+max(.0625, top), z+.25, mats[0] if roll(i, k, 8) < .72 else mats[-1])


def salt_caravan():
    m = Model(15, 13, 37)
    m.ground("salt_mirror", lambda x, z: -1 if x+z*1.1 > 23.4 else 0)
    m.water(0, 0, 15, 13, -1, 0)
    f = m.frame
    # 篷车的里轮已散架，里侧由盐壳托住。破口向着洒在地上的货物。
    for x in range(2, 8):
        for z in (4, 5, 6):
            f.put(x, 1, z, "oak", "deck", 1)
        if x not in (2, 7):
            f.put(x, 0, 4, "salt", "cluster")
        f.put(x, 3, 4, "canvas", "awning", 2)
        f.put(x, 3, 5, "canvas", "vault")
        if x in (2, 3, 6, 7):
            f.put(x, 3, 6, "canvas", "awning")
        elif x == 4:
            f.put(x, 3, 6, "canvas", "torn")
        for z in (4, 6):
            if x in (2, 7):
                f.put(x, 2, z, "cedar", "post")
            elif z == 4 or x in (3, 6):
                f.put(x, 2, z, "oak", "rail")
    for x in (2, 7):
        f.put(x, 0, 4, "cedar", "joint")
        f.put(x, 0, 6, "cedar", "joint")
    for x, turn in ((4, 2), (5, 0)):
        f.put(x, 0, 7, "rim", "rim_bottom", turn)
        f.put(x, 1, 7, "rim", "rim_top", turn)
    for x, z, turn in ((2, 10, 0), (1, 10, 1), (1, 9, 2), (2, 9, 3)):
        f.put(x, 0, z, "rim", "rim_flat", turn)
    for x, y, z in ((2, 2, 5), (3, 2, 5), (9, 0, 9)):
        m.fix("barrel[facing=up]", x, y, z)
    f.put(7, 0, 9, "thatch", "sheaf")
    f.put(6, 0, 10, "thatch", "sheaf", 1)

    # 车辕之间留一列肋骨，头颅歪向南面。短辕断在肋骨前。
    for x in range(8, 13):
        f.put(x, 0, 4, "cedar", "beam")
    for x in (8, 9):
        f.put(x, 0, 6, "cedar", "beam")
    for x in (10, 11, 12):
        f.put(x, 0, 5, "bone", "rib")
    f.put(13, 0, 5, "bone", "beam")
    f.put(13, 0, 6, "bone", "skull")
    f.column(1, 2, 0, 5)
    f.put(2, 5, 2, "cedar", "lintel")
    f.put(2, 4, 2, "burgundy", "flag")
    f.put(3, 4, 2, "burgundy", "tail")
    f.put(4, 4, 2, "burgundy", "tail")
    for x, z in ((1, 3), (1, 5), (3, 7), (4, 8), (5, 8), (6, 7), (8, 5), (9, 3),
                 (10, 3), (11, 6), (12, 6), (2, 11)):
        f.put(x, 0, z, "salt", "rock" if x in (3, 5, 6, 9, 12) else "cluster", z % 4)
    grow(m, "dead_bush", [(0, 0, 7), (10, 0, 2), (14, 0, 2)])
    m.approach(6.5, 0, 12.4)
    return m


def lava_chain_bridge():
    m = Model(16, 10, 38)

    def land(x, z):
        if 3 <= z <= 6 and x in (2, 13):
            return 0
        side = min(x, 15-x)
        if side <= 1 or side == 2 and roll(x, z, 3) < .75:
            return 0
        n = roll(x, z, 7)
        return -1-int(n*2.5) if side == 2 else -2-int(n*4) if side == 3 else -5-int(n*2.4) if side == 4 and n > .45 else -7
    m.ground("ash_ridge", land, bottom=-9)
    for (x, y, z), role in list(m.earth.items()):
        if 2 <= min(x, 15-x) <= 4 and y > -8:
            m.earth[x, y, z] = "basalt" if roll(x, z, 5) < .7 else "smooth_basalt"
        elif y <= -7:
            m.earth[x, y, z] = "magma_block" if roll(x, y, z) < .3 else "blackstone"
    # 熔岩面上结了几块壳，都是原版方块。
    for x, z, role in ((6, 1, "magma_block"), (7, 1, "blackstone"), (9, 3, "magma_block"), (6, 6, "blackstone"), (6, 7, "magma_block"), (9, 8, "blackstone"), (10, 8, "magma_block"), (8, 5, "magma_block")):
        m.earth[x, -7, z] = "blackstone"
        m.earth[x, -6, z] = role
    m.water(0, 0, 16, 10, -7, -5, "lava")
    # 施工时用这一格对齐天然熔岩的最上层，桥外的熔沟保持原貌。
    m.marks["lava"] = [7, max(y for _, y, _ in m.pools), 5]
    m.marks["far_end"] = [15, 0, 5]

    f = m.frame
    # 桥头落在两岸现有的玄武岩上，踏面正中两格保持通行。
    for x, outer, turn in ((2, 0, 0), (13, 15, 2)):
        for z in range(2, 8):
            m.fill(x, land(x, z), z, x+1, 0, z+1, "black_brick")
        for z in (2, 7):
            f.put(x, 0, z, "basalt", "band")
            for y in (1, 2, 3, 4, 5):
                f.put(x, y, z, "basalt", "ember_post" if y in (1, 3) else "joint")
            f.put(outer, 0, z, "basalt", "band")
            f.put(outer, 1, z, "iron", "stay", turn)
            f.put((outer+x)//2, 2, z, "iron", "chain_low", turn)
        for z in (3, 6):
            f.put(x, 5, z, "cedar", "lintel", 1)
            f.put(x, 4, z, "lantern", "lamp")
            f.put((outer+x)//2, 0, z, "stove", "stove")
        for z in (4, 5):
            f.put(x, 5, z, "basalt", "keystone", 1 if x == 2 else 3)
        f.gable(x, 1, 8, 6, 1, 1, "violet_tile", 1)
        f.put(x, 7, 1, "brass", "horn", 2)
        f.put(x, 7, 8, "brass", "horn")

    # 从两侧桥柱往中间放索。下半节自带吊环，吊索落在横穿桥板的铁枋上。
    for z in (2, 7):
        for start, step, turn in ((3, 1, 2), (12, -1, 0)):
            f.put(start, 4, z, "iron", "chain_low", turn)
            f.put(start+step, 3, z, "iron", "stay", turn)
            f.put(start+2*step, 2, z, "iron", "chain_high", turn)
            f.put(start+3*step, 2, z, "iron", "chain_low", turn)
            f.put(start+4*step, 1, z, "iron", "chain_high", turn)
            for x, top in ((start, 4), (start+3*step, 2)):
                for y in range(1, top):
                    f.put(x, y, z, "iron", "tie")
                f.put(x, 0, z, "iron", "through", 1)
    for x in range(2, 14):
        for z in (4, 5):
            f.put(x, 0, z, "charred", "plank" if 5 <= x <= 10 else "half")
        for z in (3, 6):
            f.put(x, 0, z, "charred", "deck")
            f.put(x, 1, z, "iron", "rail")
    m.approach(.7, 0, 5)
    return m


def crystal_shrine():
    m = Model(14, 14, 39)
    m.ground("crystal_rift", lambda x, z: 1 if z == 0 and x >= 6 or z == 1 and x >= 9 or x == 13 and z <= 4 else 0)
    f = m.frame
    m.fill(2, 0, 3, 12, 1, 11, "black_brick")
    for x in (5, 6, 7, 8):
        f.put(x, 0, 11, "dressed", "stair")
    # 成簇的晶柱共用一个截面，后墙两组向外拔高，另两组从山墙和前坡穿出。
    for x, z, cap in ((8, 3, 8), (9, 3, 10), (10, 3, 12), (9, 2, 8),
                      (5, 3, 10), (6, 3, 8), (11, 5, 6), (12, 5, 8), (8, 7, 10), (9, 7, 7)):
        for y in range(1, cap-1):
            f.put(x, y, z, "amethyst", "facet")
        f.put(x, cap-1, z, "amethyst", "shoulder")
        f.put(x, cap, z, "amethyst", "point")
    for x, z in ((9, 2), (8, 2), (6, 2), (5, 2), (12, 5), (12, 4)):
        m.fix("amethyst_block", x, 0, z)
    for x, z in ((8, 4), (10, 7), (5, 4), (12, 4)):
        f.put(x, 1, z, "amethyst", "cluster")
    for x in (2, 3, 4, 7, 11):
        m.fill(x, 1, 3, x+1, 4, 4, "old_plaster")
    for x in (2, 11):
        for z in range(4, 9):
            if x == 11 and z == 5:
                continue
            m.cell(x, 1, z, "black_brick")
            m.fill(x, 2, z, x+1, 4, z+1, "old_plaster")

    posts = {(3, 3), (11, 3), (3, 9), (10, 9)}
    for x, z in sorted(posts):
        if z == 9:
            f.column(x, z, 1, 4)
        else:
            f.put(x, 4, z, "cedar", "joint")
    for x in range(4, 10):
        f.put(x, 4, 9, "cedar", "lintel" if x in (6, 7) else "beam")
    for x in (4, 5, 9):
        f.put(x, 1, 9, "cedar", "panel")
        f.put(x, 2, 9, "cedar", "lattice")
        f.put(x, 3, 9, "cedar", "lattice")
    f.put(6, 3, 9, "board", "hill")
    f.put(7, 3, 9, "board", "spirit")
    # 破口延伸到正脊和东山面，檩条在裂口两边收头。
    f.gable(1, 6, 12, 6, 5, 5, "violet_tile", supports=posts | {(x, 9) for x in range(4, 10)},
            openings={(5, 2), (5, 3), (6, 3), (8, 2), (8, 3), (9, 2), (9, 3), (10, 2), (10, 3),
                      (11, 5), (12, 5), (8, 6), (8, 7), (9, 7)})
    for x in (3, 10):
        f.put(x, 3, 11, "lantern", "lamp")
    m.cell(7, 1, 4, "dark_stone")
    f.put(7, 2, 4, "clay", "idol")
    f.put(7, 3, 4, "amethyst", "cluster")
    f.put(7, 1, 6, "oak", "table")
    f.put(3, 0, 12, "basalt", "band")
    f.put(3, 1, 12, "basalt", "post_light")
    f.put(10, 0, 12, "basalt", "rock", 2)
    grow(m, "amethyst_cluster[facing=up]", [(x, 0, z) for x, z in ((7, 2), (11, 2), (4, 2), (12, 7), (1, 4), (12, 10), (12, 12), (2, 12))])
    grow(m, "large_amethyst_bud[facing=up]", [(x, 0, z) for x, z in ((12, 6), (3, 2), (1, 7), (11, 11), (13, 9), (8, 12))])
    grow(m, "medium_amethyst_bud[facing=up]", [(1, 0, 2), (13, 0, 6), (1, 0, 10), (13, 0, 12), (5, 0, 13)])
    m.approach(7, 0, 13.3)
    return m
