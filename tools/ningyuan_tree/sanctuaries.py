"""凝元果树的三处野外秘境。坐标为 x、y、z，入口在南边；地面标高指脚下那一格。

山体和院坪按列接回原地面。瓦、梁、柱和石栏沿用行旅建筑的注册构件。
树本身由运行时按原树形落地，图纸只保存树根和朝向。
"""
from collections import defaultdict
from itertools import groupby
from math import cos, hypot, sin

from tools.architecture_kit import Frame
from tools.wilderness_landmarks.carve import solid_state

ROCK = "minecraft:stone"
GRASS = "minecraft:grass_block"
LEAVES = "minecraft:spruce_leaves[persistent=true]"
WATER = "minecraft:water"
FALL = "minecraft:water[level=8]"
LIP = "minecraft:water[level=1]"
WALL = solid_state("dressed")
PAVE = solid_state("pave_light")
TILE = "blue_tile"


class Court:
    def __init__(self, name, tier, root, form, entry):
        self.name, self.tier = name, tier
        self.root, self.form, self.entry = root, form, entry
        self.ground = {}
        self.blocks = {}
        self.frame = Frame()

    def floor(self, x, z, y, material=GRASS):
        self.ground[x, z] = (y, material)

    def terrace(self, x1, x2, z1, z2, y, material=PAVE):
        for x in range(x1, x2 + 1):
            for z in range(z1, z2 + 1):
                self.floor(x, z, y, material)

    def fill(self, x1, x2, z1, z2, bottom, top, material=WALL):
        for x in range(x1, x2 + 1):
            for z in range(z1, z2 + 1):
                for y in range(bottom, top + 1):
                    pos = x, y, z
                    if pos in self.blocks and self.blocks[pos] != material:
                        raise ValueError((self.name, "图纸方块重合", pos, self.blocks[pos], material))
                    self.blocks[pos] = material

    def pond(self, x, z, surface, depth):
        self.floor(x, z, surface - depth, ROCK)
        self.fill(x, x, z, z, surface - depth + 1, surface, WATER)

    def crag(self, cx, cz, rx, rz, peak, base=0):
        """相交的岩丘保留较高的一侧，岩脚和山脊沿同一块石材成形。"""
        for x, z in self.ground:
            u = (x - cx + .48 * sin(z * .51 + cx)) / rx
            v = (z - cz + .39 * cos(x * .73 + cz)) / rz
            radius = u * u + v * v
            if radius > 1:
                continue
            y = base + round((peak - base) * (1 - radius) ** .62)
            if y > self.ground[x, z][0]:
                self.floor(x, z, y, ROCK)

    def shrubs(self, cx, cz, rx, rz):
        """一丛矮松顺着岩台生长。最高的部分靠近中心，边缘露出石面。"""
        for x in range(cx - rx, cx + rx + 1):
            for z in range(cz - rz, cz + rz + 1):
                r = ((x - cx) / rx) ** 2 + ((z - cz) / rz) ** 2
                if r >= 1 or (x, z) not in self.ground:
                    continue
                y = self.ground[x, z][0]
                self.fill(x, x, z, z, y + 1, y + (2 if r < .3 else 1), LEAVES)

    def stone(self, x, y, z, cut, turn=0):
        self.frame.put(x, y, z, "dressed", cut, turn)

    def gate(self, x, z, base, half_width):
        """敞开的杉木门架。两边挂灯，梁下保留完整的通道。"""
        f = self.frame
        for side in (-1, 1):
            post = x + side * half_width
            f.column(post, z, base + 1, base + 4)
            f.put(post, base + 3, z + 1, "lantern", "lamp")
            f.put(post, base + 4, z + 1, "cedar", "beam", 1)
        for i in range(1 - half_width, half_width):
            f.put(x + i, base + 4, z, "cedar", "lintel")
        f.gable(x - half_width - 1, z, half_width * 2 + 3, base + 5, 1, 1, TILE)

    def gallery(self, x, z, base, spans, *, along_z=False):
        """一进敞廊，柱网、檩条和屋脊共用开间。"""
        f = self.frame
        turn = int(along_z)
        def at(i, side):
            return (x - side, z + i) if along_z else (x + i, z + side)

        posts = {at(i, side) for i in range(0, spans * 4 + 1, 4) for side in (-1, 1)}
        for px, pz in sorted(posts):
            f.column(px, pz, base + 1, base + 4)
        for i in range(spans * 4 + 1):
            px, pz = at(i, 0)
            if not i % 4:
                f.put(px, base + 4, pz, "cedar", "beam", 1 - turn)
            for side in (-1, 0, 1):
                px, pz = at(i, side)
                self.floor(px, pz, base, PAVE)
            if not i % 4:
                continue
            px, pz = at(i, -1)
            f.put(px, base + 1, pz, "cedar", "rail", turn)
            if i % 4 == 2:
                f.put(px, base + 3, pz, "lantern", "lamp", turn)
        f.gable(*at(-1, 0), spans * 4 + 3, base + 5, 3, 3, TILE, turn, supports=posts)

    def package(self, settings):
        """每列保存实际地坪和非空气的闭区间，空处留给视线、树冠和玩家。"""
        by_column = defaultdict(dict)
        for (x, z), (y, top) in self.ground.items():
            # 下沉院落的外露断面一直砌到相邻地坪，避免原地层在廊下露出一条泥土。
            foot = min(self.ground.get((x + dx, z + dz), (y,))[0]
                       for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            wall = WALL if top in (WALL, PAVE) else ROCK
            for h in range(foot + 1, y):
                by_column[x, z][h] = wall
            by_column[x, z][y] = top
        blocks = dict(self.blocks)
        for pos, piece in self.frame.pieces.items():
            if pos in self.blocks:
                raise ValueError((self.name, "构件和整格重合", pos, piece, self.blocks[pos]))
            blocks[pos] = piece.state()
        for (x, y, z), value in blocks.items():
            if (x, z) not in self.ground or y <= self.ground[x, z][0]:
                raise ValueError((self.name, "构件落在地坪外或埋入地面", x, y, z, value))
            by_column[x, z][y] = value
        palette = sorted({v for col in by_column.values() for v in col.values()})
        ids = {state: i for i, state in enumerate(palette)}
        columns = []
        for (x, z), column in sorted(by_column.items()):
            row = [x, z, self.ground[x, z][0], 0]
            for (_, state), run in groupby(enumerate(sorted(column)), lambda p: (p[1] - p[0], column[p[1]])):
                ys = [y for _, y in run]
                row.extend((ys[0], ys[-1], ids[state]))
            columns.append(row)
        # 接坡只向场地外侧延展，不用平整整块矩形。入口地坪保持原高。
        rim = settings["apron"]
        boundary = {}
        for (x, z), (height, _) in sorted(self.ground.items()):
            if all((x + a, z + b) in self.ground for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                continue
            for dx in range(1 - rim, rim):
                for dz in range(1 - rim, rim):
                    p = x + dx, z + dz
                    distance = dx * dx + dz * dz
                    if p not in self.ground and distance < boundary.get(p, (rim * rim,))[0]:
                        boundary[p] = distance, height
        columns.extend([x, z, y, distance] for (x, z), (distance, y) in sorted(boundary.items()))
        return dict(name=self.name, tier=self.tier, root=self.root, form=self.form, entry=self.entry,
                    palette=palette, columns=columns, **settings)


def stone_cleft(other):
    """石隙圃。两道岩肩错开，石渠从入口旁穿出。另一处的泉眼藏在右壁。"""
    m = Court("石隙圃", 1, (1, 1, -1), 6 if other else 0, (-3, 1, 7))
    for x in range(-9, 10):
        for z in range(-8, 9):
            edge = hypot(x / 9, z / 8)
            if edge > 1.04 + .06 * sin(x * 1.2 + z):
                continue
            m.floor(x, z, 0)
    m.crag(-6, 2, 3.6, 5.4, 5)
    m.crag(-5, -4, 3.8, 3.5, 4)
    m.crag(3 if other else 0, -6, 5, 2.6, 5)
    m.crag(7, -1, 3.6, 4.6, 4)
    m.crag(2, 5, 4.1, 2.5, 4)
    m.terrace(-3, 4, -3, 2, 0, GRASS)
    m.terrace(-4, -2, 3, 7, 0, GRASS)
    m.terrace(-3, -2, 3, 7, 0, PAVE)
    m.terrace(-3, -1, 2, 2, 0, PAVE)
    # 岩缝的两侧连着山体，左边石檐压低，右边给石渠留出水口。
    m.terrace(-5, -5, 3, 5, 5, ROCK)
    m.terrace(0, 1, 4, 5, 4, ROCK)
    m.fill(-1, -1, 4, 4, 1, 2, ROCK)
    for x, lo, hi in ((-4, 3, 6), (-3, 4, 5), (-2, 4, 5), (-1, 3, 4)):
        m.fill(x, x, 4, 5, lo, hi, ROCK)
    m.fill(-4, -4, 3, 3, 4, 6, ROCK)
    m.fill(-5, -5, 4, 5, 6, 6, LEAVES)
    m.fill(-4, -4, 3, 5, 7, 7, LEAVES)
    m.fill(-3, -2, 4, 5, 6, 6, LEAVES)
    m.shrubs(-7, 1, 2, 3)
    m.shrubs(3, 5, 3, 2)
    m.shrubs(0 if other else 3, -6, 3, 2)
    m.stone(0, 1, 6, "lantern")
    # 一条连续的浅水槽。通往药圃的两格石路不涉水。
    if other:
        channel = [(5, z) for z in range(-3, 4)] + [(x, 3) for x in range(-1, 5)]
        m.terrace(4, 5, -4, 3, 0, GRASS)
    else:
        channel = [(-5, z) for z in range(-4, 1)] + [(-4, z) for z in range(4)]
        channel.extend((x, 3) for x in range(-3, 0))
        m.terrace(-5, -4, -4, 2, 0, GRASS)
    # 渠水在门内折入暗沟，出口低于石路。
    for x, z in channel:
        if z == 3 and x in (-3, -2):
            continue
        m.pond(x, z, 0, 2)
    if not other:
        for x in (-3, -2):
            m.pond(x, 3, -1, 1)
            m.blocks[x, 0, 3] = PAVE
    m.pond(-1, 4, -1, 1)
    m.blocks[-1, 0, 4] = ROCK
    for z in range(5, 8):
        m.floor(0, z, 0, WALL)
        m.pond(-1, z, 0, 2)
    m.floor(-1, 8, 0, WALL)
    m.terrace(-2, 3, -4, -4, 0, WALL)
    for x in range(-2, 4):
        m.stone(x, 1, -4, "coping")
    return m


def well_court(other):
    """井下药院。井台比后院高五格，左侧长阶靠壁下降，石门挡住直望后院的视线。"""
    m = Court("井下药院", 2, (4, 1, -4), 2, (-9, 6, 14))
    for x in range(-17, 18):
        for z in range(-15, 16):
            if abs(x) + abs(z) > 27 + round(cos(x * .8 + z)):
                continue
            # 井沿与门坪齐平。内侧用整片凿石护坡，外侧交给原地表。
            wall = max(abs(x) - 11, -z - 10, z - 9)
            m.floor(x, z, 5 if wall > 0 else 0, WALL if wall == 1 else GRASS)

    m.terrace(-11, 11, -11, 2, 0)
    m.terrace(-13, -4, 8, 14, 5, GRASS)
    m.terrace(-12, -6, 8, 14, 5)
    m.terrace(-10, -8, 15, 15, 5)
    m.gate(-9, 10, 5, 2)
    m.terrace(-6, -6, -2, 8, 0, WALL)
    for i in range(5):
        z = 2 * i - 1
        m.terrace(-11, -7, z, z, i, WALL)
        m.terrace(-11, -7, z + 1, z + 1, i + 1)
        m.fill(-6, -6, z, z + 1, 1, i + 1)
        for x in range(-11, -6):
            m.stone(x, i + 1, z, "stair", 2)
        m.stone(-6, i + 2, z, "end_post")
        m.stone(-6, i + 2, z + 1, "balustrade", 1)
    m.terrace(-16, -12, -10, 7, 5, WALL)
    m.gallery(-14, -8, 5, 3, along_z=True)
    m.terrace(-11, 11, -12, -11, 5, WALL)
    m.terrace(-8, 9, -15, -12, 5, WALL)
    m.gallery(-6, -12, 5, 3)
    # 上廊的落柱一直落在井壁扶垛上。凹进的一开间留作石砌花池。
    for x in range(-10, 11):
        if (x + 6) % 4 == 0:
            m.floor(x, -10, 5, WALL)
        else:
            m.floor(x, -10, 1, WALL)
            m.stone(x, 5, -10, "soffit")
            m.fill(x, x, -10, -10, 2, 2 + int(x % 4 == 0), LEAVES)
    for z in (-7, -3, 1, 5):
        m.stone(-12, 6, z, "finial", 1)
    for z in range(-7, 6):
        if (z + 7) % 4:
            m.stone(-12, 6, z, "parapet", 1)
    m.terrace(-5, 10, -9, -1, 0, GRASS)
    m.terrace(-5, -5, -4, 8, 0)

    # 抱水的石墙只在门洞处中断，入口和靠水的一侧都能绕回下院。
    for x in range(-4, 13):
        if abs(x) <= 2:
            continue
        m.floor(x, 1, 0, WALL)
        m.fill(x, x, 1, 1, 1, 2)
        m.stone(x, 3, 1, "coping")
    m.gate(0, 1, 0, 2)
    m.terrace(-5, 11, 2, 10, 0)
    for x in range(-3, 11):
        for z in range(4, 10):
            if other and (-1 <= x <= 1 or abs(x) == 2 and z == 4):
                continue
            m.pond(x, z, 0, 2)
    for x in range(-4, 12):
        m.floor(x, 11, 5, WALL)
        if not (other and abs(x) <= 1):
            m.stone(x, 1, 10, "finial" if x in (-4, 3, 11) else "parapet")
    m.terrace(12, 14, 2, 10, 5, WALL)
    for z in (2, 9):
        m.floor(11, z, 4, WALL)
        m.stone(11, 5, z, "lantern")
    m.shrubs(10, -7, 2, 3)
    m.shrubs(7, 13, 4, 2)
    m.shrubs(-15, 10, 2, 2)
    m.shrubs(-4, 13, 2, 2)
    # 泉水从井壁伸出的石嘴落入水池，石嘴下方不设实心柱。
    m.fill(10, 12, 6, 6, 4, 4)
    m.fill(10, 12, 5, 5, 4, 5)
    m.fill(10, 12, 7, 7, 4, 5)
    m.floor(12, 6, 3, WALL)
    m.floor(12, 5, 3, WALL)
    m.floor(12, 7, 3, WALL)
    m.fill(10, 12, 6, 6, 5, 5, WATER)
    m.blocks[9, 5, 6] = LIP
    m.fill(9, 9, 6, 6, 1, 4, FALL)
    if other:
        m.terrace(-1, 1, 11, 13, 0)
        m.terrace(-2, 2, 14, 14, 5, WALL)
        for x in (-2, 2):
            m.terrace(x, x, 11, 13, 5, WALL)
        for x in range(-1, 2):
            m.stone(x, 1, 13, "bench")
            m.fill(x, x, 11, 13, 5, 5)
        m.frame.put(0, 4, 12, "lantern", "lamp")
        for x in (-2, 2):
            m.stone(x, 1, 4, "lantern")
        m.terrace(-2, -2, 4, 4, 0, WALL)
        m.terrace(2, 2, 4, 4, 0, WALL)
    else:
        m.stone(9, 1, 3, "lantern")
    return m


def aqueduct(m, spill):
    """券拱的内壁与桥面用整块凿石。桥心的水槽和两格通道全长相通。"""
    piers = (-19, -12, -2, 10, 13)
    for x in range(-17, 13):
        dist = min(abs(x - pier) for pier in piers)
        bottom = 1 if dist <= 1 else min(8, 2 * dist)
        m.fill(x, x, 5, 9, bottom, 9)
        m.fill(x, x, 5, 7, 10, 10)
        m.blocks[x, 10, 8] = WATER
        m.blocks[x, 10, 9] = WATER if abs(x - spill) <= 1 else WALL
        if dist == 0:
            m.fill(x, x, 4, 4, 1, 9)
            m.fill(x, x, 10, 10, 1, 9)
            for z in (4, 10):
                m.stone(x, 10, z, "coping")
        for z in (5, 9):
            if dist == 0:
                m.stone(x, 11, z, "finial")
            elif z == 5 or abs(x - spill) > 1:
                m.stone(x, 11, z, "balustrade")
            if dist in (2, 3, 4):
                cut = "springer" if dist == 2 else "soffit"
                m.stone(x, bottom - 1, z, cut, 3 if x - dist in piers else 1)
        if dist and abs(x - spill) > 1:
            m.stone(x, 9, 10, "soffit")
            m.stone(x, 10, 10, "coping")
    for x in (-7, 4):
        m.stone(x, 7, 9, "keystone")
        m.frame.put(x, 7, 6, "lantern", "lamp")
    # 水帘只从南缘的缺口下落，直接落入回程深潭。
    for x in range(spill - 1, spill + 2):
        m.blocks[x, 10, 10] = LIP
        m.fill(x, x, 10, 10, 0, 9, FALL)


def spring_cave(m, spill):
    """台地下留出暗泉。穿桥时正对干燥的石室，右手的水从岩洞流过旁边的桥孔。"""
    for x in range(-9, 9):
        length = 4 if -7 <= x <= 6 else 2
        for i in range(length):
            z = -4 - i
            h, surface = m.ground[x, z]
            if 0 <= x <= 6:
                m.pond(x, z, -1, 2)
            else:
                m.floor(x, z, 0, ROCK if x > -3 or x == -9 else PAVE)
            arch = min(abs(x + 10), abs(x + 1), abs(x - 8))
            ceiling = min(8, 3 + 2 * arch) - int(i >= 2)
            m.fill(x, x, z, z, ceiling, h - 1, ROCK)
            m.blocks[x, h, z] = surface
    for x in (-1, 0):
        m.fill(x, x, -5, -4, 1 if x < 0 else 0, 3, ROCK)
    for x in (-7, -4):
        m.stone(x, 1, -6, "lantern")
    m.stone(-6, 1, -7, "table")
    m.stone(-5, 1, -7, "table")
    # 水流穿过另一孔，桥墩两侧仍有突出的石脚。
    for z in range(-3, 11):
        center = 3 + round((spill - 3) * (z + 3) / 13)
        width = 2 if z < 4 else 1
        for x in range(center - width, center + width + 1):
            m.pond(x, z, -1, 2)
        for x in (center - width - 1, center + width + 1):
            m.floor(x, z, 0, ROCK)
    for x in (-9, -4, -3):
        m.floor(x, -3, 0, PAVE)
    m.terrace(-8, -5, -3, -2, 0)
    m.shrubs(-2, 1, 2, 3)
    m.shrubs(10, 0, 3, 3)


def hanging_court(other):
    """悬渠洞府。先从谷底穿拱，再登西崖，沿原先头顶的渡槽进入天井。"""
    m = Court("悬渠洞府", 3, (5, 11, -12), 2, (-8, 1, 23))
    for x in range(-28, 29):
        for z in range(-24, 25):
            if abs(x) + abs(z) > 43 + round(1.5 * sin(x * .4 + z * .29)):
                continue
            plateau = z <= -4 or z < 10 and (x <= -18 or x >= 13)
            m.floor(x, z, 10 if plateau else 0)
    m.terrace(-9, 20, -20, -4, 10, GRASS)
    # 两翼山体向内合拢，树冠后留鞍部。大块裸岩之间只有几处成片的矮松。
    m.crag(-23, -11, 7, 11, 21, 8)
    m.crag(-15, -17, 9, 8, 24 if other else 21, 9)
    m.crag(-6, -22, 10, 5, 16, 9)
    m.crag(8, -23, 10, 6, 15, 9)
    m.crag(19, -20, 8, 5.5, 21 if other else 24, 8)
    m.crag(24, -10, 6, 10, 20, 8)
    m.crag(-26, 3, 6, 11, 17, 4)
    m.crag(25, 4, 7, 9, 17, 4)
    m.crag(-21, 13, 9, 10, 12)
    m.crag(19, 14, 9, 9, 13)
    m.crag(-14, 19, 7, 6, 9)
    m.crag(-1, 22, 7, 4, 7)
    m.terrace(13, 22, -3, 9, 10, WALL)
    m.terrace(13, 17, -3, 8, 10)
    m.terrace(-22, -18, -1, 9, 10)
    m.terrace(-24, -14, -8, -2, 10)
    m.terrace(-17, 12, -1, 9, 0, GRASS)
    m.terrace(-17, 12, 10, 10, 0, ROCK)
    m.terrace(-17, -11, -3, -2, 0, ROCK)
    m.shrubs(-24, 6, 2, 4)
    m.shrubs(-16, -15, 5, 3)
    m.shrubs(-10, -20, 4, 3)
    m.shrubs(17, -20, 4, 3)
    m.shrubs(23, -10, 3, 4)
    m.shrubs(23, 8, 2, 2)
    m.shrubs(16, 16, 4, 3)
    m.shrubs(-19, 14, 4, 3)
    # 下层入口收在两片石壁之间，过门后先见水潭，再见拱券。
    for z in range(10, 24):
        mid = -9 if 11 <= z <= 15 else -8
        m.terrace(mid - 1, mid + 1, z, z, 0)
    m.terrace(-8, -6, 0, 10, 0)
    m.terrace(-10, -6, -1, 1, 0)
    for x in (-11, -5):
        m.floor(x, 19, 0, WALL)
        m.stone(x, 1, 19, "lantern")
    m.terrace(-11, -11, 20, 22, 7, ROCK)
    m.terrace(-5, -5, 20, 22, 6, ROCK)
    for x in range(-10, -5):
        for z in range(20, 23):
            floor = 6 - abs(x + 8) - int(z == 22)
            top = 7 if x <= -8 or z == 21 else 6
            m.floor(x, z, 0, PAVE if abs(x + 8) <= 1 else ROCK)
            m.fill(x, x, z, z, floor, top, ROCK)
    m.fill(-10, -8, 21, 22, 8, 8, LEAVES)
    m.shrubs(-14, 20, 3, 3)
    m.shrubs(-3, 22, 3, 2)

    spill = 6 if other else 4
    for x in range(-6, 13):
        for z in range(11, 20):
            distance = hypot((x - 3) / 9, (z - 14) / 5)
            if distance < 1:
                m.pond(x, z, -1, 3 if distance < .75 else 1)
            elif distance < 1.1:
                m.floor(x, z, 0, ROCK)
    # 西侧回折石阶。最上面一级与廊下平台齐平。
    for n in range(10):
        x = -10 - n
        m.terrace(x, x, -1, 2, n, WALL)
        for z in range(-1, 2):
            m.stone(x, n + 1, z, "stair", 3)
        m.stone(x, n + 1, 2, "end_post" if n in (0, 3, 6, 9) else "balustrade")
    m.gallery(-23, -5, 10, 2)
    m.gallery(19, -1, 10, 2, along_z=True)
    # 临水的矮栏能从桥面望见树根和守兽。
    m.terrace(-8, 17, -5, -4, 10)
    m.terrace(10, 13, -8, -2, 10)
    m.terrace(8, 15, -3, -3, 10)
    m.terrace(11, 15, -3, -2, 10)
    m.terrace(12, 15, -2, 0, 10)
    m.terrace(-8, -7, -16, -6, 10)
    for x in range(-8, 8):
        m.stone(x, 11, -4, "finial" if (x + 8) % 5 == 0 else "parapet")
    m.gate(11, -3, 10, 3)
    spring_cave(m, spill)
    aqueduct(m, spill)
    for x in range(-6, 0):
        for z in range(-17, -8):
            if hypot((x + 3.4) / 3, (z + 13) / 4.5) < 1:
                m.pond(x, z, 10, 2)
    m.shrubs(-4, -19, 3, 2)
    m.shrubs(16, -8, 3, 3)
    m.stone(-6, 11, -9, "lantern")
    if other:
        for z in range(-14, -8):
            m.stone(-8, 11, z, "bench", 1)
    return m


def layouts(settings):
    return [make(other).package(config)
            for make, config in zip((stone_cleft, well_court, hanging_court), settings, strict=True)
            for other in (False, True)]
