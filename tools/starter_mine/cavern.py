"""东荒天然洞厅的矿场构件。局部 -Z 朝向运矿桥，装卸场的脚面为 Y=0。

只导出设施及其通行净空。木柱和吊链的另一端由世界生成器根据实际岩层确定。
"""

from __future__ import annotations

AIR = "air"
PLANK = "oak_planks"
DARK = "spruce_planks"
POST = "spruce_log"
BEAM = "spruce_log_x"
TIE = "spruce_log_z"
FENCE = "spruce_fence"
LAMP = "lantern"
HUNG = "hanging_lantern"
TRACK = "rail"
CHAIN = "chain"
BRICK = "deepslate_bricks"
ROCK = "cobbled_deepslate"


def rr(lo, hi):
    return range(lo, hi + 1)


class MineWorks:
    def __init__(self):
        self.blocks = {}
        self.anchors = []
        self.carts = []

    def get(self, x, y, z):
        return self.blocks.get((x, y, z), AIR)

    def put(self, x, y, z, b):
        self.blocks[x, y, z] = b

    def headroom(self, x, y, z, height):
        for j in range(y, y + height):
            self.blocks.setdefault((x, j, z), AIR)

    def box(self, x0, x1, y0, y1, z0, z1, b):
        for x in rr(x0, x1):
            for z in rr(z0, z1):
                for y in rr(y0, y1):
                    self.put(x, y, z, b)

    def deck(self, x0, x1, z0, z1, h=0, material=PLANK):
        self.box(x0, x1, h - 1, h - 1, z0, z1, material)
        if material != "spruce_slab":
            for x in rr(x0, x1):
                for z in rr(z0, z1):
                    self.headroom(x, h, z, 6)

    def post(self, x, z, y0, y1, b=POST):
        self.box(x, x, y0, y1, z, z, b)

    def column(self, x, z, top):
        self.anchors.append((x, top, z, -1))

    def rail_x(self, x0, x1, y, z, gaps=()):
        for x in rr(x0, x1):
            if x not in gaps and self.get(x, y, z) == AIR:
                self.put(x, y, z, FENCE)

    def rail_z(self, x, y, z0, z1, gaps=()):
        for z in rr(z0, z1):
            if z not in gaps and self.get(x, y, z) == AIR:
                self.put(x, y, z, FENCE)

    def lamp(self, x, y, z, beam):
        assert self.get(x, beam, z) != AIR, ("悬灯没有支点", x, beam, z)
        self.post(x, z, y + 1, beam - 1, CHAIN)
        self.put(x, y, z, HUNG)

    def bollard(self, x, y, z, light=True):
        self.put(x, y, z, POST)
        if light:
            self.put(x, y + 1, z, LAMP)

    def frame(self, z, radius, height, base=0, lights=(), cx=0):
        # 矿用木排架。梁下一层的反楼梯做斜撑，中央不挂低灯。
        for sign in (-1, 1):
            x = cx + sign * radius
            self.post(x, z, base, height - 1)
            self.put(x - sign, height - 1, z, "bracket_" + ("east" if sign > 0 else "west"))
            self.put(x, height + 1, z, "spruce_slab")
        self.box(cx - radius - 1, cx + radius + 1, height, height, z, z, BEAM)
        for off in lights:
            self.lamp(cx + off, height - 2, z, height)

    def stairs(self, x, z, y, dx, dz, count, width=3, side=True):
        # 参数为上平台的最后一格，所有踏步以升高方向命名。
        up = {(-1, 0): "east", (1, 0): "west", (0, 1): "north", (0, -1): "south"}[dx, dz]
        half = width // 2
        for i in rr(1, count):
            xx, zz = x + i * dx, z + i * dz
            for offset in rr(-half, half):
                a, b = xx + dz * offset, zz + dx * offset
                self.put(a, y - i, b, "step_" + up)
                self.put(a, y - i - 1, b, DARK)
                self.headroom(a, y - i + 1, b, 4)
            if side:
                for sign in (-1, 1):
                    a, b = xx + dz * (half + 1) * sign, zz + dx * (half + 1) * sign
                    self.put(a, y - i, b, POST)
                    self.put(a, y - i + 1, b, FENCE)
                    self.headroom(a, y - i + 2, b, 3)

    def store(self, x, y, z, bars):
        for i, row in enumerate(bars):
            for j in range(row):
                self.put(x + i, y + j, z, "barrel")

    def span(self, x0, x1, y, z):
        self.box(x0 - 1, x1 + 1, y - 2, y - 2, z, z, BEAM)
        for x in (x0, x1):
            self.column(x, z, y - 3)

    def landing(self):
        self.deck(-10, 10, -6, 8)
        for z in (-6, 0, 8):
            self.box(-10, 10, -2, -2, z, z, BEAM)
            for x in (-10, -5, 5, 10):
                self.column(x, z, -3)
        for x in (-10, 10, -5, 5):
            self.box(x, x, -3, -3, -6, 8, TIE)
        # 石碑及到达面整片铺石。向前看，石碑在矿轨左边。
        self.deck(-5, 0, -1, 4, 0, "polished_deepslate")
        self.deck(-4, -1, 0, 3, 0, BRICK)
        self.frame(-6, 5, 7, lights=(-3, 3))
        for x in (-10, 10):
            self.post(x, -6, 0, 4)
            self.put(x, 6, -6, "spruce_slab")
        for a, b in ((-10, -6), (6, 10)):
            self.box(a, b, 5, 5, -6, -6, BEAM)
        # 进洞支护、修理间：顶板只覆盖备料和工具的一侧。
        for x in (-10, -6):
            for z in (4, 8):
                self.post(x, z, 0, 4)
            self.box(x, x, 5, 5, 2, 8, TIE)
        for z in (3, 8):
            self.box(-11, -5, 6, 6, z, z, BEAM)
        self.deck(-10, -6, 3, 8, 8, "spruce_slab")
        self.box(-9, -7, 0, 2, 8, 8, DARK)
        self.box(-10, -10, 0, 1, 5, 7, DARK)
        self.put(-9, 0, 7, "furnace")
        self.put(-8, 0, 7, "crafting_table")
        self.store(-9, 0, 5, [2, 1])
        self.put(-7, 0, 7, "barrel")
        self.lamp(-7, 3, 3, 6)
        # 装卸区的轨料、停着的矿车和货架。
        for i in range(3):
            self.box(5, 9 - i, 0, 0, 6 + i, 6 + i, "oak_log_x")
        self.box(6, 8, 1, 1, 7, 7, "oak_log_x")
        self.put(5, 1, 6, LAMP)
        self.store(6, 0, -5, [1, 2, 2, 1])
        self.store(7, 0, -4, [1, 1])
        self.lamp(-8, 3, -6, 5)
        self.lamp(8, 3, -6, 5)
        self.put(-9, 0, -5, "barrel")
        self.put(-8, 0, -5, "barrel")
        self.put(-9, 1, -5, "barrel")
        # 几根短井木和用于挂灯的短伸臂，石碑顶上没有挑出的横板。
        self.post(-5, 1, 0, 3)
        self.box(-5, -3, 4, 4, 1, 1, BEAM)
        self.put(-5, 5, 1, "spruce_slab")
        self.lamp(-3, 3, 1, 4)
        self.put(-4, 3, 1, "bracket_west")
        self.post(5, -1, 0, 3)
        self.box(4, 6, 4, 4, -1, -1, BEAM)
        self.lamp(4, 2, -1, 4)
        self.put(5, 0, -2, "barrel")
        self.put(5, 0, -3, "barrel")
        self.put(5, 1, -3, "barrel")
        self.rail_x(-10, 10, 0, -6, rr(-3, 3))
        self.rail_x(-10, 10, 0, 8, rr(-2, 2))
        self.rail_z(-10, 0, -6, 8, rr(-2, 2))
        self.rail_z(10, 0, -6, 8, rr(0, 4))
        self.stairs(0, 8, 0, 0, 1, 5)
        # 天然岩台较远时，楼梯末端仍有带护栏的落脚面。
        self.deck(-2, 2, 14, 16, -5)
        for x in (-2, 2):
            self.rail_z(x, -5, 14, 16)
            self.column(x, 15, -7)
        self.rail_x(-2, 2, -5, 16)
        for x in (-2, 2):
            self.column(x, 11, -4)
        self.bollard(-3, 0, 8)
        self.bollard(3, 0, 8)
        # 从主轨和岔道各留一段轨枕，轨道与石碑避让。
        self.box(1, 1, 0, 0, -6, 6, TRACK)
        self.box(3, 3, 0, 0, 0, 5, TRACK)
        self.put(1, 0, 6, "curve_ne")
        self.put(2, 0, 6, "rail_x")
        self.put(3, 0, 6, "curve_wn")
        self.carts.append([3, 0, 1, False])
        # 侧线停放空车。主轨从石碑旁穿过，装卸点留出人行道。
        self.box(3, 3, -1, -1, -3, 6, DARK)
        self.box(3, 3, 0, 0, -3, -1, TRACK)
        self.put(3, 0, -4, "spruce_slab")
        self.box(1, 1, -1, -1, -6, 6, DARK)
        self.put(2, -1, 6, DARK)
        self.box(-9, -6, 0, 0, -4, -4, "oak_log_x")
        self.box(-8, -7, 1, 1, -4, -4, "oak_log_x")
        self.box(-5, -5, 4, 4, -5, 0, TIE)
        self.box(-5, -4, 4, 4, -2, -2, BEAM)
        self.box(5, 5, 4, 4, -5, -2, TIE)
        self.put(5, 3, -5, "bracket_north")
        self.put(-5, 3, -5, "bracket_north")
        self.put(5, 3, -2, "bracket_south")
        self.put(-5, 3, 0, "bracket_south")

    def trestle(self):
        self.deck(-3, 3, -31, -7)
        for x in (-3, 3):
            self.box(x, x, -1, -1, -31, -7, TIE)
            self.rail_z(x, 0, -31, -7)
        for z in (-8, -15, -20, -30):
            self.span(-3, 3, 0, z)
            for x in (-3, 3):
                for sign in (1, -1):
                    self.put(x, -3, z + sign, "bracket_" + ("north" if sign == 1 else "south"))
                    self.put(x, -2, z + sign, TIE)
            self.box(-3, 3, -6, -6, z, z, BEAM)
            if z != -8:
                self.box(-3, 3, -12, -12, z, z, BEAM)
                for sign in (-1, 1):
                    self.put(sign * 2, -7, z, "bracket_" + ("east" if sign == 1 else "west"))
                    self.put(sign * 2, -13, z, "bracket_" + ("east" if sign == 1 else "west"))
        self.box(1, 1, -1, -1, -31, -7, DARK)
        for x in (-3, 3):
            self.box(x, x, -7, -7, -30, -8, TIE)
            for start, end in ((-30, -20), (-20, -15), (-15, -8)):
                for z in range(start + 1, end):
                    depth = min(z - start, end - z)
                    self.put(x, -7 - depth, z, TIE)
                    if depth > 1:
                        self.put(x, -6 - depth, z, TIE)
        for z in (-15, -30):
            self.put(-4, -6, z, BEAM)
            self.lamp(-4, -8, z, -6)
        self.lamp(-1, -15, -15, -12)
        for z in (-11, -26):
            self.box(-4, 4, -2, -2, z, z, BEAM)
            for x in (-4, 4):
                self.post(x, z, -1, 1)
                self.anchors.append((x, 2, z, 1))
        self.frame(-15, 3, 6, lights=(-1,))
        self.frame(-30, 3, 6, lights=(1,))
        for x, z in [(-3, -10), (3, -22)]:
            self.bollard(x, 0, z)
        self.box(1, 1, 0, 0, -31, -7, TRACK)
        self.carts.append([1, 0, -19, True])
        for x, z in ((-1, -20), (1, -15), (-1, -30)):
            self.lamp(x, -9, z, -6)

    def lower(self, exit_y):
        self.stairs(-10, 0, 0, -1, 0, 4)
        self.deck(-20, -15, -4, 2, -4)
        for z in (-4, 2):
            self.span(-20, -15, -4, z)
        self.rail_z(-20, -4, -4, 2)
        self.rail_z(-15, -4, -4, -2)
        self.rail_x(-20, -15, -4, 2)
        self.rail_x(-20, -15, -4, -4, rr(-19, -17))
        self.bollard(-20, -4, 0)
        self.bollard(-15, -4, -2)
        self.stairs(-18, -4, -4, 0, -1, 8)
        self.deck(-20, -16, -25, -13, -12)
        for z in (-14, -20, -25):
            self.span(-20, -16, -12, z)
        self.rail_z(-20, -12, -25, -13, rr(-23, -21))
        self.rail_z(-16, -12, -25, -13, rr(-24, -22))
        self.rail_x(-20, -16, -12, -25)
        self.frame(-15, 2, -7, base=-12, lights=(0,), cx=-18)
        self.bollard(-16, -12, -21)
        self.bollard(-20, -12, -25)
        self.put(-20, -7, -9, LAMP)
        # 支巷的分岔平台保持在 -12。岩台较高时缩短末段木梯，用平栈道补足跨度。
        drop = -12 - exit_y
        if not 0 <= drop <= 10:
            raise ValueError("洞底出口超出分岔平台下方木梯的可达范围")
        last = min(2, drop)
        run = drop - last
        landing = -12 - run
        self.stairs(-16, -23, -12, 1, 0, run)
        self.deck(-15 + run, -3, -25, -21, landing)
        for x in (-7, -3):
            self.column(x, -25, landing - 2)
            self.column(x, -21, landing - 2)
        self.rail_x(-15 + run, -3, landing, -25)
        self.rail_x(-15 + run, -3, landing, -21)
        self.bollard(-7, landing, -21)
        self.stairs(-3, -23, landing, 1, 0, last)
        if last < 2:
            self.deck(-2 + last, -1, -25, -21, exit_y)
            for z in (-25, -21):
                self.rail_x(-2 + last, -1, exit_y, z)
        # 侧向开口直达下层开采面，也能继续向巨洞深处走。
        self.stairs(-20, -22, -12, -1, 0, 5)
        self.put(-25, -15, -20, LAMP)
        self.store(-19, -12, -24, [1, 2])
        self.put(-19, -12, -20, "barrel")
        for x, z in ((-18, -7), (-18, -11)):
            for s in (-1, 1):
                self.column(x + 2 * s, z, z - 1)
        for x in (-13, -9):
            self.column(x, -23, -14 - min(x + 16, run))

    def upper(self):
        self.deck(17, 23, -26, 5, 6)
        self.stairs(17, 2, 6, -1, 0, 6)
        self.stairs(20, -26, 6, 0, -1, 6)
        for z in (4, -4, -11, -19, -25):
            self.span(17, 23, 6, z)
        for x in (17, 23):
            self.box(x, x, 4, 4, -26, 5, TIE)
        self.rail_x(17, 23, 6, 5)
        self.rail_x(17, 23, 6, -26, rr(19, 21))
        self.rail_z(23, 6, -26, 5)
        self.rail_z(17, 6, -26, 5, (*rr(1, 3), *rr(-14, -10)))
        self.frame(4, 3, 11, 6, (-1, 1), 20)
        self.frame(-19, 3, 11, 6, (1,), 20)
        # 向主桥上方伸出一座装矿台。
        self.deck(8, 16, -14, -10, 6)
        self.box(8, 16, 4, 4, -14, -14, BEAM)
        self.box(8, 16, 4, 4, -10, -10, BEAM)
        for x in (9, 15):
            for z in (-14, -10):
                self.post(x, z, 6, 8)
                self.box(x, x, 9, 9, -15, -9, TIE)
                if x == 9:
                    self.anchors.append((x, 11, z, 1))
        for z in (-10, -14):
            self.box(8, 16, 10, 10, z, z, BEAM)
            self.rail_x(8, 16, 6, z)
        self.lamp(11, 8, -10, 10)
        self.lamp(14, 7, -14, 10)
        self.rail_z(8, 6, -14, -10)
        self.put(20, 6, -24, "spruce_slab")
        self.box(9, 19, 6, 6, -12, -12, "rail_x")
        self.put(20, 6, -12, "curve_wn")
        self.box(20, 20, 6, 6, -23, -13, TRACK)
        self.carts.append([12, 6, -12, True])
        self.store(21, 6, -3, [2, 1])
        self.store(21, 6, -24, [1, 2])
        self.box(18, 18, 6, 6, -6, -4, "oak_log_z")
        self.bollard(17, 6, -3)
        self.bollard(23, 6, -12)
        self.bollard(17, 6, -25)
        self.lamp(20, 1, -11, 4)
        self.lamp(18, 2, -4, 4)
        self.lamp(18, 2, -19, 4)

    def hoist(self):
        self.deck(-7, 7, -43, -32)
        for z in (-42, -37, -32):
            self.span(-6, 6, 0, z)
        for x in (-6, 0, 6):
            self.box(x, x, -3, -3, -43, -32, TIE)
        self.rail_x(-7, 7, 0, -32, rr(-3, 3))
        self.rail_x(-7, 7, 0, -43)
        self.rail_z(-7, 0, -43, -32)
        self.rail_z(7, 0, -43, -32, rr(-40, -34))
        for x in (-6, -2):
            for z in (-41, -35):
                self.post(x, z, 0, 10)
                self.put(x, 11, z, "spruce_slab")

            self.box(x, x, 7, 7, -41, -35, TIE)
            self.box(x, x, 10, 10, -42, -34, TIE)
        for z in (-41, -35):
            self.box(-7, -1, 6, 6, z, z, BEAM)
            self.box(-7, -1, 9, 9, z, z, BEAM)
            self.lamp(-4, 4, z, 6)
        self.box(-7, -1, 11, 11, -38, -38, BEAM)
        for x in (-5, -3):
            self.box(x, x, 8, 8, -39, -37, "oak_log_z")
        self.box(-6, -2, 8, 8, -38, -38, "oak_log_x")
        self.post(-4, -38, 3, 7, CHAIN)
        self.put(-4, 2, -38, "cauldron")

        self.box(-5, -3, -1, -1, -39, -37, AIR)
        self.box(-5, -3, -2, -2, -37, -37, AIR)
        for z in (-40, -36):
            self.rail_x(-6, -2, 0, z)
        for x in (-6, -2):
            self.rail_z(x, 0, -39, -37)
        self.put(-6, 1, -39, LAMP)
        self.put(-2, 1, -37, LAMP)
        self.box(1, 1, -1, -1, -37, -32, DARK)
        self.box(2, 7, -1, -1, -37, -37, DARK)
        self.box(1, 1, 0, 0, -36, -32, TRACK)
        self.put(1, 0, -37, "curve_se")
        self.box(2, 7, 0, 0, -37, -37, "rail_x")
        self.store(3, 0, -41, [1, 2, 1])
        self.put(3, 0, -40, "barrel")
        self.put(1, 0, -42, "barrel")
        self.bollard(3, 0, -43)
        self.bollard(6, 0, -32)

    def drift(self):
        # 从井架转向石壁。最后一排支护外直接露出开采面。
        self.box(8, 34, 0, 5, -40, -34, AIR)
        self.deck(8, 20, -40, -34)
        self.deck(21, 34, -40, -34, 0, ROCK)
        self.box(8, 20, -1, -1, -37, -37, DARK)
        for x in (10, 15, 21):
            self.box(x, x, -2, -2, -41, -33, TIE)
            for z in (-40, -34):
                self.column(x, z, -3)
        self.deck(17, 23, -33, -32)
        self.rail_x(8, 34, 0, -34, rr(17, 23))
        self.rail_z(17, 0, -33, -32)
        self.rail_z(23, 0, -33, -32)
        self.rail_x(8, 34, 0, -40)
        self.rail_z(34, 0, -39, -35)
        for x in (26, 32):
            for z in (-40, -34):
                self.column(x, z, -2)
        for x in (10, 17, 24, 31):
            for z in (-40, -34):
                self.post(x, z, 0, 4)
                self.put(x, 4, -35 if z == -34 else -39, "bracket_" + ("south" if z == -34 else "north"))
            self.box(x, x, 5, 5, -40, -34, TIE)
            self.lamp(x, 3, -38, 5)
        self.box(8, 33, 0, 0, -37, -37, "rail_x")
        self.store(25, 0, -39, [1, 2])
        self.put(30, 0, -35, "barrel")
        self.put(30, 1, -35, LAMP)
        self.put(34, 0, -37, POST)
        for z in (-40, -34):
            self.box(21, 32, 4, 4, z, z, BEAM)

    def lower_drift(self):
        self.box(-47, -26, -17, -13, -24, -20, AIR)
        self.deck(-47, -26, -24, -20, -17, ROCK)
        for x in (-45, -39, -33, -27):
            for z in (-24, -20):
                self.post(x, z, -17, -14)
            self.box(x, x, -13, -13, -25, -19, TIE)
        for x in (-45, -39, -33, -27):
            for z in (-24, -20):
                self.column(x, z, -19)
        for z in (-24, -20):
            self.rail_x(-47, -26, -17, z)
        self.rail_z(-47, -17, -23, -21)
        self.box(-43, -29, -17, -17, -22, -22, "rail_x")
        self.put(-44, -17, -22, "spruce_slab")
        self.put(-28, -17, -22, "spruce_slab")
        self.lamp(-33, -15, -23, -13)
        self.lamp(-45, -15, -21, -13)
        self.store(-30, -17, -24, [1, 2, 1])
        self.carts.append([-32, -17, -22, False])

    def finish(self, exit_y):
        self.landing()
        self.trestle()
        self.lower(exit_y)
        self.upper()
        self.hoist()
        self.drift()
        self.lower_drift()
        return self


RAILS = {
    TRACK: "north_south",
    "rail_x": "east_west",
    "curve_ne": "north_east",
    "curve_wn": "north_west",
    "curve_se": "south_east",
}


def block_state(model, pos, block):
    if block in RAILS:
        return f"minecraft:rail[shape={RAILS[block]}]"
    if block.endswith(("_log_x", "_log_z")):
        return f"minecraft:{block[:-2]}[axis={block[-1]}]"
    if block.startswith("step_"):
        return f"minecraft:oak_stairs[facing={block[5:]},half=bottom]"
    if block.startswith("bracket_"):
        return f"minecraft:spruce_stairs[facing={block[8:]},half=top]"
    if block == HUNG:
        return "minecraft:lantern[hanging=true]"
    if block == FENCE:
        x, y, z = pos
        edges = []
        for name, dx, dz in (("north", 0, -1), ("east", 1, 0), ("south", 0, 1), ("west", -1, 0)):
            other = model.get(x + dx, y, z + dz)
            if other in (FENCE, POST, TIE, BEAM, PLANK, DARK, "barrel", "oak_log_x", "oak_log_z"):
                edges.append(name + "=true")
        if edges:
            return "minecraft:spruce_fence[" + ",".join(edges) + "]"
    return "minecraft:" + block


def export_cavern(rules, modset):
    model = MineWorks().finish(rules["bottom_exit"][1])
    # 梯子落在天然岩面上，出口正对着可站立的洞底。
    x, y, z = rules["bottom_exit"]
    for dz in (-1, 0, 1):
        model.headroom(x, y, z + dz, 3)
    for key in ("arrival", "waystone"):
        x, y, z = rules[key]
        if model.get(x, y - 1, z) not in (BRICK, PLANK, "polished_deepslate") or any(
            model.get(x, j, z) != AIR for j in (y, y + 1)
        ):
            raise ValueError(f"东荒矿场缺少落脚面或净空：{key}")
    for x, y, z, loaded in model.carts:
        if model.get(x, y, z) not in RAILS:
            raise ValueError("矿车未停靠在铁轨上")
    for x, start, z, step in model.anchors:
        # 柱和吊链按真实岩层延伸，固定模板不可用脚面净空截断它们。
        if model.blocks.get((x, start, z)) == AIR:
            del model.blocks[x, start, z]
    cells = {p: block_state(model, p, b) for p, b in model.blocks.items()}
    palette = sorted(set(cells.values()))
    errors = modset.palette_block_errors(palette)
    if errors:
        raise ValueError(errors)
    index = {s: i for i, s in enumerate(palette)}
    return {
        **rules,
        "palette": palette,
        "cells": [[*p, index[state]] for p, state in sorted(cells.items())],
        "anchors": sorted(model.anchors),
        "minecarts": model.carts,
    }


def export_shelves(base, depths, modset):
    """另一条木梯只导出差异方块和柱脚；共用桥、巷道、矿车及调色板。"""
    x, y, z = base["bottom_exit"]
    original = {(a, b, c): i for a, b, c, i in base["cells"]}
    shelves = []
    for depth in depths:
        if not 0 < depth < -y or depths.count(depth) != 1:
            raise ValueError("洞底岩台高度重复或越界")
        variant = export_cavern({**base, "bottom_exit": [x, -depth, z]}, modset)
        if set(variant["palette"]) - set(base["palette"]) or variant["minecarts"] != base["minecarts"]:
            raise ValueError("木梯分段改变了矿车或材料表")
        indices = [base["palette"].index(state) for state in variant["palette"]]
        changed = {(a, b, c): indices[i] for a, b, c, i in variant["cells"]}
        edits = [[*p, changed.get(p, -1)] for p in sorted(original.keys() | changed.keys())
                 if original.get(p) != changed.get(p)]
        shelves.append({"depth": depth, "edits": edits, "anchors": variant["anchors"]})
    return shelves
