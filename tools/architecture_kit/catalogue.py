"""按实际物件选料。每个材质只登记图纸用到的接法，方向不参与编号。"""

from dataclasses import dataclass
from functools import cache

from .shapes import SHAPES


FACINGS = ("north", "east", "south", "west")
PRINTS = {"tea": "茶", "look": "望", "creek": "溪", "deer": "鹿", "boar": "野猪", "crane": "鹤",
          "post": "寄", "note": "笺"}
PRINT_ROLES = {"print_" + key for key in PRINTS}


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
WOOD = ("beam", "post", "foot", "joint")
STOCK = {
    "cedar": Stock("杉木", "cedar", "wood_trim", "dark_oak",
                   (*WOOD, "through", "purlin", "lintel", "rail", "lattice", "panel", "deck", "bench", "brace", "bollard"), ("foot", "post")),
    "pine": Stock("松木", "tower_pine", "wood_trim", "dark_oak", (*WOOD, "purlin", "lattice", "through", "lintel")),
    "lacquer": Stock("朱漆木", "lacquer", "lacquer_trim", "dark_oak", (*WOOD, "lattice", "lintel")),
    "oak": Stock("橡木", "oak", "dark_oak", "cedar", ("deck", "base", "stair", "half", "table", "bench", "rail", "lattice")),
    "dressed": Stock("凿石", "dressed", "pave_light", "pave_edge",
                     ("stair", "half", "coping", "springer", "soffit", "keystone", "finial", "parapet")),
    "slate": Stock("青板岩", "slate", "ash_sill", "dark_stone", ("coping", "rock", "cairn")),
    "chalk": Stock("白垩石", "chalk", "verdigris", "light_brick",
                   ("bevel", "bevel_band", "band", "arch", "porthole", "cornice", "lantern", "stair", "rock")),
    "blue_tile": Stock("青灰瓦", "dark_tile", "ink_tile_deep", "cedar", ROOF),
    "rain_tile": Stock("雨青瓦", "rain_tile", "rain_tile_deep", "cedar", (*ROOF, "foot", "crown", "hip", "mast")),
    "winter_tile": Stock("冬青瓦", "winter_tile", "ink_tile_deep", "tower_pine",
                         ("upper", "eave", "wing", "ridge", "end", "snow_lower", "snow_upper")),
    "board": Stock("画板", "linen", "indigo", "cedar", tuple(PRINTS)),
    "lantern": Stock("铜吊灯", "brass", "bronze_pat", "black_wood", ("lamp",)),
    "logs": Stock("松木柴捆", "tower_pine", "wood_trim", "dark_oak", ("logs",)),
    "stove": Stock("炭炉", "brass", "bronze_pat", "black_wood", ("stove",)),
    "rope": Stock("麻绳", "rope", "iron", "cedar", ("start", "west", "south", "finish", "tie")),
    "bronze": Stock("青铜", "bronze_pat", "iron", "cedar", ("pulley", "winch", "dial", "bird")),
    "linen": Stock("麻布", "linen", "rope", "cedar", ("flag", "tail", "canopy")),
    "net": Stock("渔网", "linen", "rope", "cedar", ("hanging_net", "lift_net")),
    "bamboo": Stock("竹", "wet_bamboo", "rope", "rain_wood", ("bow", "raft")),
    "thatch": Stock("茅草", "straw", "straw", "bamboo", ("upper", "eave", "sheaf", "deck")),
    "fish": Stock("晾鱼杆", "indigo", "ash_sill", "cedar", ("fish",)),
    "indigo": Stock("靛蓝布", "indigo", "rope", "cedar", ("flag", "tail")),
    "burgundy": Stock("绛布", "burgundy", "rope", "cedar", ("flag", "tail")),
}


def group_id(material, wet):
    return "building_" + ("wet_" if wet else "") + material


@cache
def pattern(material, cut):
    stock = STOCK[material]
    roles = dict(face=stock.face, edge=stock.edge, back=stock.back, plinth="pave_edge", rim="pave_light")
    if cut in ("snow_lower", "snow_upper"):
        roles.update(face="snow", edge="snow")
        shape = SHAPES[cut.removeprefix("snow_")]
        title = "覆雪" + shape.name
    elif material == "board":
        roles["print"] = "print_" + cut
        shape = SHAPES["board"]
        title = PRINTS[cut]
    else:
        shape = SHAPES[cut]
        title = shape.name
        if material == "rain_tile" and cut == "foot":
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

    def state(self, wet=False, flooded=False):
        stock = STOCK[self.material]
        variants = stock.wet if wet else stock.cuts
        if self.cut not in variants:
            raise ValueError(("建材不适用于此水位", self, wet))
        properties = ["facing=" + FACINGS[self.turn]]
        if len(variants) > 1:
            properties.append("shape=" + str(variants.index(self.cut)))
        if wet and flooded:
            properties.append("waterlogged=true")
        return f"yuanxian:{group_id(self.material, wet)}[{','.join(properties)}]"


def groups():
    for material, stock in STOCK.items():
        for wet, cuts in ((False, stock.cuts), (True, stock.wet)):
            if not cuts:
                continue
            profiles = []
            for cut in cuts:
                title, boxes = pattern(material, cut)
                name = stock.name if len(stock.cuts) == 1 else stock.name + "·" + title
                profiles.append((name, boxes))
            yield group_id(material, wet), stock.name, wet, profiles
