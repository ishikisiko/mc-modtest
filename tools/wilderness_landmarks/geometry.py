"""野外小结构的作者几何。构件以 1/16 格为最小单位，和游戏模型的像素一一对应。"""
from functools import cache

from tools.architecture_kit import Frame
from tools.architecture_kit.materials import PALETTE
from tools.lord_manors import native_trees


GROUND = {
    "ochre": ("red_rock", "red_soil", "meadow", ("red_soil", "grass", "gravel")),
    "oakbank": ("cobble", "soil", "grass", ("moss", "meadow", "mud")),
    "cliff": ("slate", "cobble", "moss", ("slate", "mossstone", "meadow")),
    "snow": ("slate", "soil", "snow", ("frost", "snow", "snow")),
    "ice": ("slate", "deep_ice", "ice", ("frost", "ice", "snow")),
    "tidal": ("slate", "mud", "mud", ("gravel", "pale_sand", "mud")),
    "reef": ("slate", "chalk", "pale_sand", ("chalk", "gravel", "pale_sand")),
    "red_dune": ("red_rock", "red_sand", "red_sand", ("gravel", "red_sand", "red_rock")),
    "salt": ("sandstone", "pale_sand", "salt", ("chalk", "salt", "pale_sand")),
    "jungle": ("slate", "soil", "moss", ("grass", "moss", "mud")),
    "fen": ("cobble", "mud", "mud", ("moss", "grass", "mud")),
    "volcanic": ("basalt", "black_brick", "ash", ("black_brick", "ash", "basalt")),
    "crystal": ("basalt", "slate", "ash", ("black_brick", "slate", "basalt")),
    "pine": ("slate", "soil", "grass", ("moss", "meadow", "mossstone")),
    "river": ("slate", "mud", "gravel", ("grass", "gravel", "mossstone")),
    # 以下直接写原版方块名，与 provincial_biomes.json 里各群系的地表一致。
    "oak_hollow": ("dirt", "dirt", "grass_block", ("grass_block", "mud", "grass_block")),
    "mirror_ice": ("stone", "dirt", "snow_block", ("snow_block", "packed_ice", "snow_block")),
    "salt_mirror": ("sandstone", "smooth_sandstone", "white_terracotta", ("calcite", "calcite", "smooth_sandstone")),
    "ash_ridge": ("basalt", "blackstone", "smooth_basalt", ("tuff", "blackstone", "basalt")),
    "desert": ("sandstone", "sandstone", "sand", ("sand", "sand", "sand")),
    "roadside": ("stone", "dirt", "grass_block", ("grass_block", "grass_block", "coarse_dirt")),
    "rainforest": ("stone", "dirt", "grass_block", ("moss_block", "grass_block", "podzol")),
    "crystal_rift": ("tuff", "smooth_basalt", "tuff", ("smooth_basalt", "calcite", "smooth_basalt")),
}


@cache
def tree_samples():
    """复用原版 Feature 的实采结果。每座庭院的树按树根分开，保留种植土和原始叶距。"""
    shapes = {}
    for garden in native_trees.load()["cities"].values():
        roots = {tuple(tree["root"]): tree["id"] for tree in garden["trees"]}
        for (x, y, z), state in garden["blocks"]:
            root = min(roots, key=lambda p: (p[0]-x)**2 + (p[2]-z)**2)
            rx, ry, rz = root
            shapes.setdefault(roots[root], {})[x-rx, y-ry, z-rz] = state
    return shapes


class Model:
    def __init__(self, width, depth, seed):
        self.w, self.d, self.seed = width, depth, seed
        self.cells = {}
        self.frame = Frame()
        # 地形提供选址高程和预览。按地貌保留水洼、冰壳与熔沟桥台。
        self.earth = {}
        self.pools = {}
        self.pins = []
        self.entry = None
        # 用真实方块摆放的功能物件、用途点和必须保持干燥的房间。
        self.fixed = {}
        self.marks = {}
        self.rooms = []
        self.landings = []      # 索道站台 [x0, z0, x1, z1, 地面高度]，两端都含

    def cell(self, x, y, z, material):
        assert 0 <= x < self.w and 0 <= z < self.d, (self.seed, x, y, z, material)
        assert material in PALETTE, material
        self.cells[x, y, z] = material

    def fill(self, x0, y0, z0, x1, y1, z1, material, *, alternate=None):
        for y in range(y0, y1):
            for z in range(z0, z1):
                for x in range(x0, x1):
                    tint = alternate if alternate and (x * 23 + z * 31 + y * 17) % 11 < 3 else material
                    self.cell(x, y, z, tint)

    def clear(self, x0, y0, z0, x1, y1, z1):
        for y in range(y0, y1):
            for z in range(z0, z1):
                for x in range(x0, x1):
                    self.cells.pop((x, y, z), None)
                    self.earth.pop((x, y, z), None)

    def ground(self, kind, height=None, bottom=-3):
        foot, mid, top, spots = GROUND[kind]
        for z in range(self.d):
            for x in range(self.w):
                h = height(x, z) if height else 0
                v = (x * 83 + z * 127 + x * z * 23 + self.seed * 191) % 71
                for y in range(bottom, h):
                    mat = (top if v > 22 else spots[v % 3]) if y == h - 1 else (mid if y == h - 2 else foot)
                    self.earth[x, y, z] = mat

    def water(self, x0, z0, x1, z1, y0, y1, material="water"):
        for z in range(z0, z1):
            for x in range(x0, x1):
                for y in range(y0, y1):
                    if (x, y, z) not in self.cells and (x, y, z) not in self.earth:
                        self.pools[x, y, z] = material

    def stream(self, x, y, z, level):
        """流动的水。level 与游戏一致：0 为水源，1 到 7 逐格变浅，8 为下落。"""
        assert (x, y, z) not in self.cells and (x, y, z) not in self.earth, (self.seed, x, y, z)
        self.pools[x, y, z] = "water" if level == 0 else level

    def pin(self, label, x, y, z):
        assert 0 <= x <= self.w and 0 <= z <= self.d, (self.seed, label, x, z)
        self.pins.append([label, x, y, z])

    def approach(self, x, y, z):
        assert .3125 <= x <= self.w - .3125 and .3125 <= z <= self.d - .3125
        self.entry = [x, y, z]

    def fix(self, state, x, y, z, mark=None):
        """告示牌、铜灯、灶台这类要能使用的方块。"""
        assert (x, y, z) not in self.fixed, (self.seed, x, y, z)
        self.fixed[x, y, z] = state if ":" in state else "minecraft:" + state
        if mark:
            self.marks[mark] = [x, y, z]

    def bed(self, kind, x, y, z):
        """床脚为互动位置，床头占北侧一格。"""
        self.fix(f"yuanxian:{kind}_way_bed[facing=north,part=head]", x, y, z-1)
        self.fix(f"yuanxian:{kind}_way_bed[facing=north,part=foot]", x, y, z, "bed")

    def room(self, x0, y0, z0, x1, y1, z1):
        """水下的干燥房间，墙体不含水，空处写成空气。"""
        self.rooms.append((x0, y0, z0, x1, y1, z1))

    def path(self, points, material="gravel"):
        for x, y, z in points:
            self.cell(x, y - 1, z, material)

    def native_tree(self, x, z, sample):
        """根部落在地表，整株作为原版方块参与占位检查。"""
        ground = max((b for a, b, c in self.earth if a == x and c == z), default=None)
        if ground is None:
            raise ValueError(("树根下没有地面", sample, x, z))
        for (dx, dy, dz), state in tree_samples()[sample].items():
            pos = x+dx, ground+1+dy, z+dz
            if pos in self.pools or dy >= 0 and pos in self.earth:
                raise ValueError(("树木与水面或坡地重叠", sample, pos))
            self.fix(state, *pos)
