"""通用建材与野外整块的像素面。图纸只选择用料，不另定义同名材质的颜色。"""
from .catalogue import PRINT_ROLES, STOCK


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
    "inkstone": ("#383442", "brick"), "old_copper": ("#ae8759", "metal"),
    "dressed": ("#9c9b8c", "brick"), "light_brick": ("#bfb5a1", "brick"),
    "dark_stone": ("#536062", "brick"), "copper": ("#a96f49", "metal"),
    "bronze": ("#957a4b", "metal"), "verdigris": ("#72988a", "metal"),
    "iron": ("#626b6b", "metal"), "brass": ("#d5aa60", "metal"),
    "oak": ("#aa8155", "plank"), "dark_oak": ("#705039", "plank"),
    "spruce": ("#766451", "plank"), "light_wood": ("#c1a373", "plank"),
    "black_wood": ("#4d3e39", "plank"), "bark": ("#64513d", "bark"),
    "greenwood": ("#394f42", "plank"),
    "pine_bark": ("#595447", "bark"), "wood_end": ("#ad865d", "end"),
    "bamboo": ("#a2a36d", "plank"), "reed": ("#89965c", "bark"),
    "leaf": ("#65874d", "leaf"), "broadleaf": ("#466d50", "leaf"),
    "conifer": ("#4d6653", "leaf"), "yellow_leaf": ("#abb268", "leaf"),
    "flower": ("#d2b4b5", "grain"), "herb": ("#acc67a", "leaf"),
    "red_flower": ("#bf7061", "grain"), "fern": ("#7da870", "leaf"),
    "dark_tile": ("#50575e", "tile"), "teal_tile": ("#537b76", "tile"),
    "red_tile": ("#764e41", "tile"), "frost_tile": ("#788b93", "tile"),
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
    "rain_wood": ("#6e4d38", "plank"), "forest_shingle": ("#405c52", "tile"),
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
TUBES = {}
for key, stock in STOCK.items():
    if "drip" in stock.cuts and key != "winter_tile":
        TUBES[stock.face + "_tube"] = stock.name
        PALETTE[stock.face + "_tube"] = PALETTE[stock.face]


def collision(profile):
    """一像素宽的压线和挂绳不挡路，踏步、栏杆、梁柱与檐瓦保持原形。"""
    return [b[:6] for b in profile if min(b[i+3]-b[i] for i in range(3)) >= 2 and PALETTE[b[6]][1] != "leaf"]
