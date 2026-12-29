"""按实际物件选料。每个材质只登记图纸用到的接法，方向不参与编号。"""

from dataclasses import dataclass
from functools import cache

from tools.lord_manors.geometry import clockwise

from .shapes import SHAPES, snow_cover


FACINGS = ("north", "east", "south", "west")
PRINTS = {"tea": "茶", "look": "望", "creek": "溪", "deer": "鹿", "boar": "野猪", "crane": "鹤",
          "post": "寄", "note": "笺", "ferry": "渡", "hill": "山", "spirit": "神",
          "temple": "庙", "earth": "土", "land": "地", "halo": "莲华"}
LETTERS = {"dong": "东", "huang": "荒", "ling": "灵", "yue": "岳", "bei": "北", "yuan": "原",
           "hai": "海", "xi": "西", "mo": "漠", "nan": "南", "jiang": "疆", "jie": "界"}
PRINT_ROLES = {"print_" + key for key in PRINTS | LETTERS}


@dataclass(frozen=True)
class Stock:
    name: str
    face: str
    edge: str
    back: str
    cuts: tuple[str, ...]
    wet: tuple[str, ...] = ()

    def __post_init__(self):
        for variants in (self.cuts, self.wet):
            if len(variants) > 32 or len(set(variants)) != len(variants):
                raise ValueError(("建材款式越界或重复", self.name, variants))


ROOF = ("lower", "upper", "eave", "wing", "ridge", "end")
CHANNELS = ("drip", "rise", "tip", "roll_high", "roll_low", "roll_steep",
            "rib_high", "rib_low", "rib_steep", "hip_left", "hip_right")
WOOD = ("beam", "post", "foot", "joint")
RAFTERS = ("rafter_upper", "rafter_lower")
FURNITURE = ("trestle", "counter", "chair", "cabinet", "shelf")
# 家具按平常叫法连着木料写，例如「松木矮柜」；其余构件仍写成「松木·梁」。
PLAIN_NAMES = {*FURNITURE, "bench", "table", "low", "reading"}
SASH = ("sash_foot", "sash", "sash_top")
INFILL = ("infill", "stud", "header", "corner", "shutter")
STOCK = {
    "cedar": Stock("杉木", "cedar", "wood_trim", "dark_oak",
                   (*WOOD, *RAFTERS, "through", "purlin", "lintel", "rail", "lattice", "panel", "deck",
                    "bench", "brace", "bollard"), ("foot", "post")),
    "pine": Stock("松木", "tower_pine", "wood_trim", "dark_oak",
                  (*WOOD, *RAFTERS, "purlin", "lattice", "through", "lintel", "panel", "rail", "deck", "idol", "head",
                   *FURNITURE, *SASH, "frieze", "crosslight", "glazed", "pier", "plinth", "corbel", "low", "reading")),
    "felt": Stock("毡面", "felt", "felt_edge", "tower_pine", ("bolster", "blanket", "pad")),
    "lacquer": Stock("朱漆木", "lacquer", "lacquer_trim", "dark_oak",
                     (*WOOD, "lattice", "lintel", "panel", "rail", "plinth", "pier", "corbel", "glazed", "crosslight",
                      *FURNITURE, "deck", "low", "reading")),
    "plaster": Stock("灰泥夹壁", "pagoda_wall", "lacquer", "lacquer_trim", ("framed",)),
    "whitewash": Stock("松木灰墙", "winter_plaster", "tower_pine", "wood_trim", (*INFILL, "casement")),
    "green_plaster": Stock("青木灰墙", "pagoda_wall", "greenwood", "greenwood", (*INFILL, "casement")),
    "greenwood": Stock("墨绿漆木", "greenwood", "verdigris", "black_wood",
                       (*FURNITURE, "rail", "foot", "joint", "deck", "post", "panel", "lattice", "low", "reading")),
    "lotus": Stock("白石", "lotus_stone", "lotus_ash", "lotus_carve",
                   ("ledge", "high_ledge", "mitre", "high_mitre", "spindle", "lotus", "slit", "niche",
                    "arch", "bevel", "soffit", "band", "crown")),
    "oak": Stock("橡木", "oak", "dark_oak", "cedar",
                 ("deck", "base", "stair", "inverted", "half", "table", "bench", "rail", "lattice",
                  "stair_rail", "left_stair_rail")),
    "spruce": Stock("云杉木", "spruce", "dark_oak", "black_wood", ("deck", "panel", "stair", "bevel", "rail", "gunwale")),
    "charred": Stock("熏木", "black_wood", "black_iron", "iron", ("plank", "half", "deck")),
    "basalt": Stock("玄岩", "black_brick", "void_tile_rim", "black_iron",
                    ("ember_post", "joint", "band", "keystone", "post_light", "rock")),
    "inkstone": Stock("墨玉石", "inkstone", "old_copper", "black_iron",
                      ("rake", "under_rake", "inlay", "band", "balustrade", "end_post", "springer", "soffit",
                       "rake_high", "rake_low", "under_high", "under_low", "under_inlay")),
    "iron": Stock("玄铁", "black_iron", "iron", "rust",
                  ("stay", "chain_low", "chain_high", "tie", "through", "rail")),
    "amethyst": Stock("紫晶", "crystal_mid", "crystal_face", "crystal_dark",
                      ("cluster", "facet", "shoulder", "point")),
    "clay": Stock("彩塑", "faded_red", "black_wood", "brass", ("idol", "head")),
    "carving": Stock("青石雕", "pagoda_stone", "pagoda_stone_cap", "verdigris", ("idol", "mask", "shell", "beast", "paw")),
    "earth": Stock("夯土", "rammed", "rammed_dark", "cedar", ("deck", "slit", "arch", "band", "coping", "rock")),
    "lake_ice": Stock("湖冰", "lake_ice", "ice_edge", "deep_ice", ("rock", "cairn")),
    "black_mat": Stock("乌篷席", "black_wood", "bamboo", "cedar", ("awning", "vault")),
    "rim": Stock("包铁木轮", "oak", "black_iron", "dark_oak", ("rim_top", "rim_bottom", "rim_flat")),
    "bone": Stock("枯骨", "old_bone", "bone_shade", "dark_oak", ("rib", "skull", "beam")),
    "salt": Stock("盐晶", "salt_crystal", "salt_rose", "salt_crust", ("cluster", "rock")),
    "dressed": Stock("凿石", "dressed", "pave_light", "pave_edge",
                     ("stair", "half", "coping", "springer", "soffit", "keystone", "finial", "parapet", "table", "bench",
                      "censer", "foot", "post", "lantern", "plinth", "pier", "balustrade", "end_post", "pedestal")),
    "slate": Stock("青板岩", "slate", "ash_sill", "dark_stone",
                   ("coping", "rock", "cairn", "arch", "band", "slit", "springer", "soffit", "inverted")),
    "chalk": Stock("白垩石", "chalk", "verdigris", "light_brick",
                   ("bevel", "bevel_band", "band", "arch", "porthole", "cornice", "lantern", "stair", "rock", "jade_lancet")),
    "limestone": Stock("礁灰石", "reef_lime", "reef_lip", "verdigris",
                       ("sill", "pane", "fanlight", "bench", "band", "post_light", "balustrade", "end_post"),
                       ("stair", "half", "post", "post_light", "rock")),
    "enamel": Stock("礁青釉", "reef_enamel", "reef_lip", "reef_lime", ("flute", "canopy")),
    "canyon": Stock("红峡岩", "canyon_stone", "wind_sill", "fired_clay",
                    ("bevel", "slit", "rock", "rail", "beam", "through")),
    "sandstone": Stock("砂岩", "wind_sill", "sandstone", "dune_stone",
                       ("coping", "bench", "stair", "inverted", "soffit", "band", "cornice", "base", "slit", "finial")),
    "canvas": Stock("沙色篷布", "dune_fabric", "indigo", "bronze", ("canopy", "valance", "awning", "vault", "torn", "drape")),
    "blue_tile": Stock("青灰瓦", "dark_tile", "ink_tile_deep", "cedar", (*ROOF, *CHANNELS, "mast")),
    "violet_tile": Stock("紫黑瓦", "void_tile", "void_tile_deep", "black_wood", (*ROOF, *CHANNELS)),
    "shake": Stock("木瓦", "shake", "shake_deep", "cedar", ROOF),
    "rain_tile": Stock("雨青瓦", "rain_tile", "rain_tile_deep", "cedar",
                       (*ROOF, "foot", "crown", "hip", "mast", *CHANNELS)),
    "green_tile": Stock("松青瓦", "forest_shingle", "rain_tile_deep", "cedar",
                        (*CHANNELS, "ridge", "end", "mast")),
    "ink_tile": Stock("墨瓦", "ink_tile", "ink_tile_deep", "lacquer",
                      ("eave", "hip", "upper", "lower", "deck", "foot", "crown", *CHANNELS, "ridge", "end", "mast")),
    "red_tile": Stock("红陶瓦", "red_tile", "fired_clay", "dark_oak",
                      ("drip", "rise", "tip", "roll_high", "roll_low", "roll_steep",
                       "rib_high", "rib_low", "rib_steep", "ridge", "end", "mast")),
    "winter_tile": Stock("冬青瓦", "winter_tile", "ink_tile_deep", "tower_pine",
                         (*ROOF, "snow_lower", "snow_upper", "snow_cap", *CHANNELS)),
    "board": Stock("画板", "linen", "indigo", "cedar", tuple(PRINTS)),
    "tablet": Stock("青石刻字", "dark_stone", "pagoda_stone_cap", "slate", tuple(LETTERS)),
    "lantern": Stock("铜吊灯", "brass", "bronze_pat", "black_wood", ("lamp",)),
    "logs": Stock("松木柴捆", "tower_pine", "wood_trim", "dark_oak", ("logs",)),
    "stove": Stock("炭炉", "brass", "bronze_pat", "black_wood", ("stove",)),
    "rope": Stock("麻绳", "rope", "iron", "cedar", ("start", "west", "south", "finish", "tie", "stay")),
    "bronze": Stock("青铜", "bronze_pat", "iron", "cedar", ("pulley", "winch", "dial", "bird", "bell")),
    "brass": Stock("黄铜", "brass", "bronze_pat", "dark_oak",
                   ("crown", "spindle", "horn", "rake", "under_rake", "beam", "post", "through", "tie",
                    "lug", "fork", "pan", "lip", "basin", "shade")),
    "linen": Stock("麻布", "linen", "rope", "cedar", ("flag", "tail", "canopy", "sail", "torn")),
    "net": Stock("渔网", "linen", "rope", "cedar", ("hanging_net", "lift_net")),
    "bamboo": Stock("竹", "wet_bamboo", "rope", "rain_wood", ("bow", "raft", "stair", "deck", "rail", "lattice", "panel")),
    "thatch": Stock("茅草", "straw", "straw", "bamboo", ("upper", "eave", "sheaf", "deck")),
    "fish": Stock("晾鱼杆", "indigo", "ash_sill", "cedar", ("fish",)),
    "indigo": Stock("靛蓝布", "indigo", "rope", "cedar", ("flag", "tail", "canopy", "drape", "pad")),
    "burgundy": Stock("绛布", "burgundy", "rope", "cedar", ("flag", "tail", "pad")),
}


def group_id(material, wet):
    return "building_" + ("wet_" if wet else "") + material


def variant_state(ident, facing, index, count, *, flooded=False):
    """与游戏里的 ShapeGroup 一致：只写实际存在的属性，单款只按朝向摆放。"""
    if not 0 <= index < count <= 32 or facing not in FACINGS:
        raise ValueError(("建筑造型或朝向无效", ident, facing, index, count))
    properties = ["facing=" + facing]
    if count > 1:
        properties.append("shape=" + str(index))
    if flooded:
        properties.append("waterlogged=true")
    return f"yuanxian:{ident}[{','.join(properties)}]"


VARIANTS = {
    "yuanxian:" + group_id(material, wet): (material, cuts)
    for material, stock in STOCK.items()
    for wet, cuts in ((False, stock.cuts), (True, stock.wet))
    if cuts
}


def placed(block, properties):
    """从已放入模板的方块读出原形和朝向。单款建材没有 shape 属性。"""
    entry = VARIANTS.get(block)
    if not entry:
        return None
    material, cuts = entry
    index = int(properties.get("shape", 0))
    if not 0 <= index < len(cuts):
        raise ValueError(("建材款式越界", block, index))
    return Piece(material, cuts[index], FACINGS.index(properties.get("facing", "north")))


def from_state(state):
    block, _, props = state.rstrip("]").partition("[")
    if block not in VARIANTS:
        return None
    return placed(block, dict(item.split("=", 1) for item in props.split(",") if item))


# 三种木料的矮柜在游戏里另有可打开的独立方块。建材里的矮柜造型保留编号，旧存档里仍是装饰。
OPENABLE_CABINETS = {"pine": "pine_cabinet", "greenwood": "greenwood_cabinet", "lacquer": "lacquer_cabinet"}
OPPOSITE = {"north": "south", "south": "north", "east": "west", "west": "east"}


def cabinet_state(material, front):
    """front 是柜门朝向，与原版箱子的 facing 相同。"""
    return f"yuanxian:{OPENABLE_CABINETS[material]}[facing={front}]"


def openable(state):
    """建材矮柜换成同木料的可打开矮柜。建材造型的柜门朝 facing 的反方向，换后柜门方向不变。"""
    if not state or not state.startswith("yuanxian:building_"):
        return state
    piece = from_state(state)
    if piece is None or piece.cut != "cabinet" or piece.material not in OPENABLE_CABINETS:
        return state
    return cabinet_state(piece.material, OPPOSITE[FACINGS[piece.turn]])


@cache
def pattern(material, cut):
    stock = STOCK[material]
    roles = dict(face=stock.face, edge=stock.edge, back=stock.back,
                 plinth="pave_edge", rim="pave_light")
    if cut in CHANNELS:
        shape = SHAPES[cut]
        if material == "winter_tile":
            shape = snow_cover(shape)
        else:
            tube = stock.face + "_tube"
            roles.update(roll=tube, channel=tube, ridge_bed=stock.edge, ridge_cap=tube)
        title = shape.name
    elif cut in ("snow_lower", "snow_upper"):
        roles.update(face="snow", edge="snow")
        shape = SHAPES[cut.removeprefix("snow_")]
        title = "覆雪" + shape.name
    elif material in ("board", "tablet"):
        roles["print"] = "print_" + cut
        shape = SHAPES[material]
        title = (PRINTS if material == "board" else LETTERS)[cut]
    else:
        shape = SHAPES[cut]
        title = shape.name
        if cut in ("ridge", "mast", "end"):
            roles["back"] = stock.edge
        if material in ("rain_tile", "ink_tile") and cut == "foot":
            roles.update(plinth=stock.edge, rim=stock.face)
            title = "顶座"
    boxes = tuple((*b[:6], roles.get(b[6], b[6])) for b in shape.boxes)
    return title, boxes


@dataclass(frozen=True)
class Piece:
    material: str
    cut: str
    turn: int = 0

    def __post_init__(self):
        stock = STOCK[self.material]
        if self.turn not in range(4) or self.cut not in stock.cuts + stock.wet:
            raise ValueError(("没有这种接法", self))

    @property
    def boxes(self):
        return pattern(self.material, self.cut)[1]

    @property
    @cache
    def oriented(self):
        boxes = self.boxes
        for _ in range(self.turn):
            boxes = clockwise(boxes)
        return boxes

    def state(self, wet=False, flooded=False):
        stock = STOCK[self.material]
        variants = stock.wet if wet else stock.cuts
        if self.cut not in variants:
            raise ValueError(("建材不适用于此水位", self, wet))
        return variant_state(group_id(self.material, wet), FACINGS[self.turn],
                             variants.index(self.cut), len(variants), flooded=wet and flooded)


def groups():
    for material, stock in STOCK.items():
        for wet, cuts in ((False, stock.cuts), (True, stock.wet)):
            if not cuts:
                continue
            material_name = "可含水" + stock.name if wet else stock.name
            profiles = []
            for cut in cuts:
                title, boxes = pattern(material, cut)
                joint = "" if cut in PLAIN_NAMES else "·"
                name = material_name if len(cuts) == 1 else material_name + joint + title
                profiles.append((name, boxes))
            yield group_id(material, wet), material_name, wet, profiles
