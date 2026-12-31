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
                    self.blocks[x, y, z] = material

    def pond(self, x, z, surface, depth):
        self.floor(x, z, surface - depth, ROCK)
        self.fill(x, x, z, z, surface - depth + 1, surface, WATER)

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
            row = [x, z, min(column), 0]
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
            rise = max(0, edge - .61)
            h = round(rise * (9 + 3 * cos(x + z * .45) - 4 * z / 8))
            if -4 <= x <= 5 and -4 <= z <= 3 or z >= 4 and -5 <= x <= 0:
                h = 0
            if other and z < -5 and -2 <= x <= 1:
                h = 1
            m.floor(x, z, h)
    m.terrace(-4, -2, 3, 7, 0)
    m.terrace(-3, -2, 3, 7, 0, PAVE)
    m.terrace(-3, -1, 2, 2, 0, PAVE)
    m.terrace(-5, -5, 3, 5, 2)
    m.terrace(0, 3, 4, 5, 2)
    m.fill(-5, -5, 4, 4, 3, 4, ROCK)
    m.fill(-1, -1, 4, 4, 1, 4, ROCK)
    m.fill(-4, -2, 4, 4, 4, 4, ROCK)
    m.fill(-5, -3, 4, 4, 5, 5, GRASS)
    m.stone(-4, 3, 4, "soffit")
    m.stone(-2, 3, 4, "soffit", 2)
    m.floor(0, 6, 0, WALL)
    m.stone(0, 1, 6, "lantern")
    # 一条连续的浅水槽。通往药圃的两格石路不涉水。
    if other:
        channel = [(5, z) for z in range(-3, 4)] + [(x, 3) for x in range(5)]
        m.terrace(4, 5, -4, 3, 0)
    else:
        channel = [(-5, z) for z in range(-4, 1)] + [(-4, z) for z in range(4)]
        channel.extend((x, 3) for x in range(-3, 0))
        m.terrace(-5, -4, -4, 2, 0)
    # 渠水在门内折入暗沟，出口低于石路。
    for x, z in channel:
        if z == 3 and x in (-3, -2):
            continue
        m.pond(x, z, 0, 2)
    for x, z, roof in ((-3, 3, PAVE), (-2, 3, PAVE), (-1, 4, ROCK)):
        m.pond(x, z, -1, 1)
        m.blocks[x, 0, z] = roof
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
            # 井壁旁的山地接回井台。院内不铺杂色碎石。
            wall = max(abs(x) - 11, -z - 10, z - 9)
            h = 0 if wall <= 0 else min(6, 2 + wall)
            if wall > 2:
                h += round(.9 * sin(x * .8) + .7 * cos(z * .8))
            m.floor(x, z, h)

    m.terrace(-11, 11, -11, 2, 0)
    m.terrace(-13, -4, 8, 14, 5, GRASS)
    m.terrace(-12, -6, 8, 14, 5)
    m.terrace(-10, -8, 15, 15, 5)
    m.gate(-9, 10, 5, 2)
    m.terrace(-12, -12, -4, 7, 5, WALL)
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
    m.terrace(-8, 9, -15, -12, 5, WALL)
    m.gallery(-6, -12, 5, 3)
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
    for x in range(-4, 11):
        m.stone(x, 1, 10, "end_post" if x in (-4, 3, 10) else "balustrade")
    for z in range(2, 11):
        m.floor(12, z, 5, WALL)
    # 泉水从井壁伸出的石嘴落入水池，石嘴下方不设实心柱。
    m.fill(10, 12, 6, 6, 4, 4)
    m.fill(10, 12, 5, 5, 4, 5)
    m.fill(10, 12, 7, 7, 4, 5)
    m.floor(12, 6, 3, WALL)
    m.floor(12, 5, 3, WALL)
    m.floor(12, 7, 3, WALL)
    m.terrace(13, 14, 5, 7, 5, WALL)
    m.fill(10, 12, 6, 6, 5, 5, WATER)
    m.blocks[9, 5, 6] = LIP
    m.fill(9, 9, 6, 6, 1, 4, FALL)
    if other:
        m.terrace(-1, 1, 11, 13, 0)
        for x in (-2, 2):
            m.stone(x, 1, 4, "lantern")
        m.terrace(-2, -2, 4, 4, 0, WALL)
        m.terrace(2, 2, 4, 4, 0, WALL)
    else:
        m.stone(9, 1, 3, "lantern")
    return m


def aqueduct(m, spill):
    """券拱的内壁与桥面用整块凿石。桥心的水槽和两格通道全长相通。"""
    piers = (-13, -2, 10)
    for x in range(-17, 13):
        dist = min(abs(x - pier) for pier in piers)
        bottom = 1 if dist <= 1 else min(8, 2 * dist + 1)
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
            if dist == 2:
                m.stone(x, bottom - 1, z, "springer", 0 if x - 2 in piers else 2)
            if dist == 3:
                m.stone(x, bottom - 1, z, "soffit", 0 if x - 3 in piers else 2)
    for x in (-8, 4):
        m.stone(x, 7, 9, "keystone")
    # 水帘只从南缘的缺口下落，直接落入回程深潭。
    for x in range(spill - 1, spill + 2):
        m.blocks[x, 10, 10] = LIP
        m.fill(x, x, 10, 10, 0, 9, FALL)


def hanging_court(other):
    """悬渠洞府。先从谷底穿拱，再登西崖，沿原先头顶的渡槽进入天井。"""
    m = Court("悬渠洞府", 3, (5, 11, -12), 2, (-8, 1, 23))
    for x in range(-28, 29):
        for z in range(-24, 25):
            if abs(x) + abs(z) > 43 + round(1.5 * sin(x * .4 + z * .29)):
                continue
            edge = max(-z - 16, abs(x) - 19)
            phase = (2 if other else 0) + x * .33 + z * .19
            h = 0
            if z <= -4 and x >= -10 or x <= -18 and z <= 10 or x >= 13 and z <= 10:
                h = 10
            if edge > 0:
                ridge = round(8 + edge * 1.35 + 2 * cos(phase) + 1.6 * sin(z * .81) + cos(x))
                h = max(h, ridge)
            if z >= 10:
                h = round(max(0, -x - 10, x - 9) * (.75 + .22 * cos(phase)))
            if z >= 11 and (x < -12 or x > 10):
                h += round(1.5 + 1.5 * sin(z * .43 + x * .31))
            m.floor(x, z, h)
    m.terrace(-9, 20, -20, -4, 10, GRASS)
    m.terrace(13, 21, -3, 9, 10, WALL)
    m.terrace(13, 17, -3, 8, 10)
    m.terrace(-22, -18, -1, 9, 10)
    m.terrace(-24, -14, -8, -2, 10)
    m.terrace(-17, 12, -1, 9, 0, GRASS)
    m.terrace(-14, -12, 10, 10, 0, ROCK)
    m.terrace(9, 11, 10, 10, 0, ROCK)
    m.terrace(-17, -11, -3, -2, 0, ROCK)
    # 后壁依岩层进退，石檐仅悬在天井的边缘；树冠上方贯通天空。
    for x in range(-19, 21):
        cap = round(24 + 2 * cos(x * .39) + 1.5 * sin(x * .73))
        for z in range(-23, -20):
            base = m.ground.get((x, z), (10, ROCK))[0]
            m.floor(x, z, max(base, cap + z + 21))
        if x < -9 or x > 19:
            for z in range(-20, -17):
                m.fill(x, x, z, z, max(m.ground[x, z][0] + 1, cap - 3), cap, ROCK)
    # 下层入口收在两片石壁之间，过门后先见水潭，再见拱券。
    for z in range(10, 24):
        mid = -9 if 11 <= z <= 15 else -8
        m.terrace(mid - 1, mid + 1, z, z, 0)
    m.terrace(-8, -6, 0, 10, 0)
    m.terrace(-10, -6, -1, 1, 0)
    for x in (-11, -5):
        m.floor(x, 19, 0, WALL)
        m.stone(x, 1, 19, "lantern")
    for x in range(-13, -2):
        wall = x < -10 or x > -6
        if wall:
            m.terrace(x, x, 20, 22, 5 + abs(x + 8) // 4)
        else:
            m.fill(x, x, 20, 22, 5, 5, ROCK)
            m.fill(x, x, 20, 22, 6, 6, GRASS)
            if abs(x + 8) == 2:
                m.fill(x, x, 20, 22, 4, 4, ROCK)

    spill = 6 if other else 4
    for x in range(-6, 13):
        for z in range(10, 20):
            distance = hypot((x - 3) / 9, (z - 14) / 5)
            if distance < 1 or abs(x - spill) <= 1 and z == 10:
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
    aqueduct(m, spill)
    # 内院照壁和山门，水渠一侧留出可以下跳的缺口。
    m.terrace(-8, 17, -5, -4, 10)
    m.terrace(10, 13, -8, -2, 10)
    m.terrace(11, 15, -3, -2, 10)
    m.terrace(12, 15, -2, 0, 10)
    m.terrace(-8, -7, -18, -6, 10)
    m.terrace(-8, 18, -19, -18, 10)
    for x in range(-7, 8):
        height = 12 if x < 2 else 13
        m.fill(x, x, -4, -4, 11, height)
        m.stone(x, height + 1, -4, "coping")
    m.gate(11, -3, 10, 3)
    if other:
        m.terrace(-8, -6, -14, -9, 10)
        for z in range(-14, -8):
            m.stone(-8, 11, z, "bench", 1)
    return m


def layouts(settings):
    return [make(other).package(config)
            for make, config in zip((stone_cleft, well_court, hanging_court), settings, strict=True)
            for other in (False, True)]
