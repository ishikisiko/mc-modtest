"""野外小结构的作者几何。构件以 1/16 格为最小单位，和游戏模型的像素一一对应。"""
from functools import cache

from tools.architecture_kit import Frame
from tools.architecture_kit.catalogue import PRINT_ROLES
from tools.lord_manors import native_trees

PALETTE = {
    # material name: base colour, 16px surface pattern
    "soil": ("#836148", "earth"), "red_soil": ("#9b5843", "earth"),
    "grass": ("#788850", "grass"), "meadow": ("#9c9a62", "grass"),
    "moss": ("#536c48", "grass"), "mud": ("#66554b", "earth"),
    "pale_sand": ("#c7ab7a", "grain"), "red_sand": ("#c5845c", "grain"),
    "gravel": ("#a88669", "rubble"), "salt": ("#e4d7bc", "grain"),
    "snow": ("#e2e7e3", "snow"), "frost": ("#b0cccd", "snow"),
    "ice": ("#9fc4ce", "ice"), "deep_ice": ("#598f9d", "ice"),
    "chalk": ("#d3c7aa", "stone"), "sandstone": ("#b18a60", "stone"),
    "red_rock": ("#9c5847", "strata"), "red_brick": ("#aa6952", "brick"),
    "slate": ("#676f76", "strata"), "cobble": ("#7a7870", "rubble"),
    "mossstone": ("#6a7858", "rubble"), "ash": ("#555756", "grain"),
    "basalt": ("#3e454b", "strata"), "black_brick": ("#504c54", "brick"),
    "dressed": ("#9c9b8c", "brick"), "light_brick": ("#bfb5a1", "brick"),
    "dark_stone": ("#536062", "brick"), "copper": ("#a96f49", "metal"),
    "bronze": ("#957a4b", "metal"), "verdigris": ("#72988a", "metal"),
    "iron": ("#626b6b", "metal"), "brass": ("#d5aa60", "metal"),
    "oak": ("#aa8155", "plank"), "dark_oak": ("#705039", "plank"),
    "spruce": ("#766451", "plank"), "light_wood": ("#c1a373", "plank"),
    "black_wood": ("#4d3e39", "plank"), "bark": ("#64513d", "bark"),
    "pine_bark": ("#595447", "bark"), "wood_end": ("#ad865d", "end"),
    "bamboo": ("#a2a36d", "plank"), "reed": ("#89965c", "bark"),
    "leaf": ("#65874d", "leaf"), "broadleaf": ("#466d50", "leaf"),
    "conifer": ("#4d6653", "leaf"), "yellow_leaf": ("#abb268", "leaf"),
    "flower": ("#d2b4b5", "grain"), "herb": ("#acc67a", "leaf"),
    "red_flower": ("#bf7061", "grain"), "fern": ("#7da870", "leaf"),
    "dark_tile": ("#50575e", "tile"), "teal_tile": ("#537b76", "tile"),
    "red_tile": ("#965a48", "tile"), "frost_tile": ("#788b93", "tile"),
    "linen": ("#d5c2a0", "cloth"), "indigo": ("#5d7788", "cloth"),
    "burgundy": ("#9b5446", "cloth"), "green_cloth": ("#67836d", "cloth"),
    "straw": ("#bb9d62", "cloth"), "rope": ("#9b764b", "bark"),
    "paper": ("#ecce95", "cloth"), "white": ("#eee4ca", "grain"),
    "warm": ("#ffcf83", "lamp"), "ember": ("#df6d43", "lamp"),
    "cool": ("#ade6d3", "lamp"), "coral": ("#d37e86", "rubble"),
    "sea_fan": ("#579e98", "leaf"), "violet": ("#9673ac", "crystal"),
    "amethyst": ("#674d80", "crystal"), "glass": ("#84bfbc", "glass"),
    "water": ("#599ea8", "water"), "marsh": ("#668985", "water"),
    "deepwater": ("#49818d", "water"), "lava": ("#e28a45", "lamp"),
    "rain_tile": ("#577979", "tile"), "rain_tile_deep": ("#425e60", "tile"),
    "rain_tile_cap": ("#779692", "tile"), "ink_tile": ("#424d61", "tile"),
    "ink_tile_deep": ("#353e4b", "tile"), "ink_tile_end": ("#59687d", "tile"),
    "cedar": ("#795540", "plank"), "wood_trim": ("#a37b55", "plank"),
    "lacquer": ("#884b3a", "plank"), "lacquer_trim": ("#a46349", "plank"),
    "bronze_pat": ("#b4975d", "metal"), "roof_back": ("#4c4141", "plank"),
    "pave_light": ("#a9a79a", "brick"), "pave_edge": ("#858c80", "stone"),
    "pine_tips": ("#697e58", "leaf"),
    "frost_stone": ("#676f76", "rubble"), "ash_sill": ("#a2acaa", "brick"),
    "tower_pine": ("#71534a", "plank"), "winter_plaster": ("#bab8a6", "stone"),
    "winter_tile": ("#4d6475", "tile"), "winter_tile_rim": ("#728a99", "tile"),
    "dune_stone": ("#b88a61", "strata"), "wind_sill": ("#d1b387", "brick"),
    "clay_course": ("#ad6a54", "brick"), "fired_clay": ("#85524a", "brick"),
    "blue_stone": ("#577978", "metal"),
    "pagoda_stone": ("#7a8382", "brick"), "pagoda_stone_cap": ("#a5ada4", "stone"),
    "pagoda_red": ("#82483c", "plank"), "pagoda_ochre": ("#ad6c4c", "plank"),
    "pagoda_wall": ("#b8b49e", "stone"), "pagoda_glaze": ("#456762", "tile"),
    "pagoda_glaze_shadow": ("#3e5557", "tile"), "pagoda_glaze_edge": ("#719183", "tile"),
    "lotus_stone": ("#bbb6a1", "brick"), "lotus_ash": ("#958d7d", "strata"),
    "lotus_carve": ("#d5caba", "stone"), "lotus_oxide": ("#927264", "brick"),
    "reef_lime": ("#9daaa1", "brick"), "reef_lip": ("#d9cfb0", "stone"),
    "reef_enamel": ("#56858b", "tile"), "reef_glass": ("#8fc0c1", "glass"),
    "reef_water": ("#8ebcc2", "water"),
    "canyon_stone": ("#b2735d", "strata"), "dune_fabric": ("#c5a781", "cloth"),
    "rain_wood": ("#6e4d38", "plank"), "forest_shingle": ("#416458", "tile"),
    "wet_bamboo": ("#aaa16c", "plank"),
    "shake": ("#80603f", "tile"), "shake_deep": ("#644a34", "tile"), "shake_rim": ("#9c7a50", "tile"),
    "lake_ice": ("#8db3f2", "ice"), "ice_edge": ("#c6dcf5", "ice"),
    "old_bone": ("#d0bd90", "stone"), "bone_shade": ("#a58f66", "stone"),
    "salt_crust": ("#e6dfd6", "grain"), "salt_crystal": ("#f4efe9", "crystal"), "salt_rose": ("#dfc3b8", "crystal"),
    "black_iron": ("#43464c", "metal"), "rust": ("#7f5342", "metal"),
    "crystal_dark": ("#54377c", "crystal"), "crystal_face": ("#8a5fbd", "crystal"), "crystal_lit": ("#cba9f2", "crystal"), "crystal_mid": ("#714ba3", "crystal"),
    "felt": ("#a79f90", "cloth"), "felt_edge": ("#7d6f60", "cloth"), "pelt": ("#ddd5c4", "cloth"),
    "hide": ("#77593f", "cloth"), "hide_dark": ("#573f2e", "cloth"), "moss_cloth": ("#8aa184", "cloth"),
    "adobe": ("#a98760", "brick"), "adobe_dark": ("#8d6c4c", "brick"), "rammed": ("#c19a6b", "strata"), "rammed_dark": ("#a67f55", "strata"),
    "old_plaster": ("#cdc4ad", "stone"), "plaster_stain": ("#b2a58b", "stone"), "desert_sand": ("#dbcfa3", "grain"),
    "grey_tile": ("#5b6066", "tile"), "grey_tile_deep": ("#474b51", "tile"), "grey_tile_rim": ("#7b8186", "tile"),
    "faded_red": ("#8c4a3c", "plank"), "faded_trim": ("#6d3a31", "plank"), "weathered": ("#7c6b58", "plank"), "weathered_dark": ("#5b4d40", "plank"),
    "void_tile": ("#4b4760", "tile"), "void_tile_deep": ("#3a374b", "tile"), "void_tile_rim": ("#6f6888", "tile"),
}

PALETTE.update(dict.fromkeys(PRINT_ROLES, PALETTE["linen"]))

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
