"""把 1/16 格几何逐格切成复用的细构件，与古迹、城主府共用模型和碰撞规则。"""
from collections import Counter
import io
from math import ceil, floor

from PIL import Image

from tools import block_relief
from tools.architecture_kit import groups
from tools.architecture_kit.catalogue import FACINGS, PRINT_ROLES
from tools.language_assets import language_text, load_language
from tools.lord_manors.generate import model
from tools.lord_manors.surfaces import bind_materials
from tools.lord_manors.geometry import FULL, canonical, cells, clockwise
from tools.tianheng.components import ASSETS, DATA

from .geometry import PALETTE
from .prints import board_sheet

COMPONENTS = DATA / "wilderness/landmark/components/catalog.json"
# 整格的树冠、树干和天然地物直接用原版方块，和四周群系接得上。
NATURAL = {
    "bark": "oak_log", "pine_bark": "spruce_log",
    "leaf": "oak_leaves[persistent=true]", "yellow_leaf": "birch_leaves[persistent=true]",
    "broadleaf": "jungle_leaves[persistent=true]", "conifer": "spruce_leaves[persistent=true]",
    "pine_tips": "spruce_leaves[persistent=true]",
    "gravel": "gravel", "moss": "moss_block", "snow": "snow_block",
}
# 水面和草丛由所在群系提供。
OMIT = {"reef_water", "marsh", "fern", "herb", "flower", "reed", "red_flower"}
GLASS = {"reef_glass", "water"}
FINISH = {
    "earth": "earth", "grass": "earth", "grain": "plaster", "stone": "plaster", "rubble": "rock", "strata": "rock",
    "brick": "stone", "snow": "snow", "ice": "jade", "plank": "wood", "bark": "wood", "end": "end", "tile": "tile",
    "cloth": "cloth", "metal": "metal", "lamp": "lamp", "leaf": "worn", "glass": "paper", "crystal": "jade",
}
ROLE_FINISH = {"straw": "wood", **dict.fromkeys(
    ("lake_ice", "ice_edge", "salt_crystal", "salt_rose", "crystal_dark", "crystal_mid", "crystal_face", "crystal_lit"), "plaster")}
LIGHT = {"warm": 14, "ember": 12, "cool": 10, "crystal_lit": 9}
SOUND = {"plank": "wood", "bark": "wood", "end": "wood", "cloth": "wool", "leaf": "grass", "metal": "metal", "glass": "glass"}
STRENGTH, RESISTANCE = 2.0, 5.0


def boxes(model_, *, include_frame=True):
    if include_frame:
        for (x, y, z), piece in model_.frame.pieces.items():
            profile = piece.boxes
            for _ in range(piece.turn):
                profile = clockwise(profile)
            for a, b, c, d, e, f, role in profile:
                yield x+(a+d)/32, y+(b+e)/32, z+(c+f)/32, (d-a)/16, (e-b)/16, (f-c)/16, role, ""
    # 树枝穿过的叶格只留树枝，周围仍是整格原版树叶。
    pierced = {(x, y, z) for p in model_.parts if p[6] not in OMIT
               for x in range(floor(p[0]), ceil(p[3])) for y in range(floor(p[1]), ceil(p[4])) for z in range(floor(p[2]), ceil(p[5]))}
    for (x, y, z), (role, _) in model_.cells.items():
        if role in OMIT or (x, y, z) in pierced and "leaves" in NATURAL.get(role, ""):
            continue
        yield x + .5, y + .5, z + .5, 1, 1, 1, role, ""
    for x0, y0, z0, x1, y1, z1, role, _ in model_.parts:
        if role not in OMIT:
            yield (x0+x1)/2, (y0+y1)/2, (z0+z1)/2, x1-x0, y1-y0, z1-z0, role, ""


def split(model_, reserved=()):
    """分成整格材质和带朝向的细构件。reserved 留给宝箱、灶台等真实方块。"""
    solid, carved = {}, {}
    for pos, pieces in cells({"boxes": boxes(model_, include_frame=False)}).items():
        if pos in reserved:
            continue
        profile, turn = canonical(tuple(pieces))
        if len(profile) == 1 and profile[0][:6] == FULL:
            solid[pos] = profile[0][6]
        else:
            if len(profile) > 128:
                raise ValueError(("单格构件过密", model_.seed, pos, len(profile)))
            carved[pos] = profile, turn
    for pos, piece in model_.frame.pieces.items():
        if pos in reserved or pos in solid or pos in carved:
            raise ValueError(("通用件必须独占一格", model_.seed, pos, piece))
        carved[pos] = piece.boxes, piece.turn
    return solid, carved


def collision(profile):
    """细绳、挂饰和一像素压线不挡路，踏步、栏杆、梁柱和檐瓦按原形碰撞。"""
    return [b[:6] for b in profile if min(b[i+3]-b[i] for i in range(3)) >= 2 and PALETTE[b[6]][1] != "leaf"]


def footstep(profile, materials):
    """脚步声跟随一格里体积最大的材质。"""
    volume = Counter()
    for b in profile:
        volume[materials[b[6]]["sound"]] += (b[3]-b[0])*(b[4]-b[1])*(b[5]-b[2])
    return max(sorted(volume), key=volume.get)


def solid_state(role):
    return "minecraft:" + NATURAL[role] if role in NATURAL else "yuanxian:wayside_" + role


class Bank:
    """旱地与水下构件分开编号。水下构件可含水，礁室外墙用旱地构件挡水。"""

    def __init__(self):
        self.shapes = {False: set(), True: set()}
        self.index = None

    def add(self, profile, wet):
        self.shapes[wet].add(profile)

    def collect(self, site):
        for pos, (profile, _) in site.carved.items():
            if pos not in site.model.frame.pieces:
                self.add(profile, site.wet(pos))

    def freeze(self):
        self.index = {wet: {p: i for i, p in enumerate(sorted(shapes))} for wet, shapes in self.shapes.items()}

    def state(self, profile, turn, wet, flooded=False):
        """flooded 表示水由结构自带，方块状态直接写明含水。"""
        n = self.index[wet][profile]
        return f"yuanxian:wayside_{'wet' if wet else 'carved'}_{n // 32}[facing={FACINGS[turn]},shape={n % 32}{',waterlogged=true' if wet and flooded else ''}]"

    def groups(self):
        for wet, profiles in self.index.items():
            ordered = list(profiles)
            for offset in range(0, len(ordered), 32):
                part = ordered[offset:offset+32]
                part += part[:1] * (32-len(part))
                yield f"wayside_{'wet' if wet else 'carved'}_{offset // 32}", wet, part


def native_model(profile, materials, name):
    value = model(profile, materials, name)

    def relocate(node):
        if "textures" in node:
            node["textures"] = {k: v.replace("/lord_manors/", "/wayside/") for k, v in node["textures"].items()}
        for child in node.get("children", {}).values():
            relocate(child)

    relocate(value)
    return value


def texture(role, variant=0):
    color, style = PALETTE[role]
    if role in GLASS:
        return glass(color)
    kind = ROLE_FINISH.get(role, FINISH[style])
    if kind == "worn":
        return block_relief.png("earth", color, "wayside_" + role, variant)
    return block_relief.png(kind, color, "wayside_" + role, variant)


def glass(color):
    rgb = tuple(bytes.fromhex(color.lstrip("#")))
    image = Image.new("RGBA", (32, 32))
    for y in range(32):
        for x in range(32):
            gleam = (x//2 + y//2) % 13 in (0, 1)
            shade = 26 if gleam else 0
            image.putpixel((x, y), tuple(min(255, c+shade) for c in rgb) + (150 if gleam else 96,))
    stream = io.BytesIO()
    image.save(stream, "PNG")
    return stream.getvalue()


def export(out, bank, solids, language, names, write_language):
    """solids 为实际用到整格的材质；其余材质只输出贴图。"""
    stock = list(groups())
    roles = {b[6] for _, _, profiles in bank.groups() for p in profiles for b in p} | {r for r in solids if r not in NATURAL}
    roles.update(b[6] for _, _, _, variants in stock for _, boxes in variants for b in boxes)
    materials, texts = {}, {}
    for role in sorted(roles):
        style = PALETTE[role][1]
        materials[role] = dict(
            id="wayside_" + role, name="画板" if role in PRINT_ROLES else names[role], role=role, collides=True, opaque=role not in GLASS,
            sound="glass" if role in GLASS else SOUND.get(style, "stone"),
            light_level=LIGHT.get(role, 0))
        ref = "yuanxian:block/wayside/wayside_" + role
        if role in solids:
            ident = "wayside_" + role
            texts["block.yuanxian." + ident] = names[role]
            block_relief.cube(out, ASSETS, ident, {"parent": "minecraft:block/cube_all", "textures": {"all": ref}},
                              lambda i, role=role: texture(role, i))
            out.json(ASSETS / f"models/item/{ident}.json", {"parent": "yuanxian:block/" + ident})
            out.json(DATA / f"loot_table/blocks/{ident}.json", {"type": "minecraft:block", "pools": [
                {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "yuanxian:" + ident}]}]})
        elif role not in PRINT_ROLES:
            out.put(ASSETS / f"textures/block/wayside/wayside_{role}.png", texture(role))
    rows = []

    def write_group(ident, title, wet, profiles):
        texts["block.yuanxian." + ident] = title
        rows.append(dict(id=ident, name=title, waterlogged=wet, profiles=[dict(
            boxes=[b[:7] for b in p], collision=collision(p),
            occlusion=[b[:6] for b in p if b[6] not in GLASS] if any(b[6] in GLASS for b in p) else [],
            translucent={"wayside_" + role: [b[:6] for b in p if b[6] == role] for role in {b[6] for b in p} & GLASS},
            sound=footstep(p, materials), light_level=max(LIGHT.get(b[6], 0) for b in p)) for p in profiles]))
        bind_materials(rows[-1], materials, "wayside")
        return rows[-1]

    for ident, wet, profiles in bank.groups():
        write_group(ident, "野外营造构件", wet, profiles)
    for ident, title, wet, variants in stock:
        group = write_group(ident, title, wet, [boxes for _, boxes in variants])
        group["cuts"] = [name for name, _ in variants]
    out.json(COMPONENTS, dict(schema=1, materials=[m for r, m in materials.items() if r in solids], banks=rows, lettering=board_sheet(out),
                              layout={}, strength=STRENGTH, explosion_resistance=RESISTANCE))
    original = load_language(language.read_text())
    prefixes = ("block.yuanxian.wayside_", "block.yuanxian.building_")
    wanted = {k: v for k, v in original.items() if not k.startswith(prefixes)} | texts
    if write_language:
        language.write_text(language_text(original, wanted))
    elif original != wanted:
        raise ValueError("野外小结构的构件名称有变化，请执行 python3 -m tools.wilderness_landmarks.compile --language")
    return len(roles - PRINT_ROLES) + 1, sum(map(len, bank.index.values())) + sum(len(v) for _, _, _, v in stock)
