"""输出共用建材目录、整格方块与材质，不再从每座建筑的相交面临时派生新方块。"""
from collections import Counter
import io

from PIL import Image

from tools import block_relief
from tools.architecture_kit import groups
from tools.architecture_kit.catalogue import PRINT_ROLES
from tools.language_assets import language_text, load_language
from tools.lord_manors.generate import model
from tools.lord_manors.surfaces import bind_materials
from tools.tianheng.components import ASSETS, DATA

from tools.architecture_kit.materials import PALETTE, TUBES, collision
from tools.architecture_kit.tile_finish import tile
from .prints import board_sheet

COMPONENTS = DATA / "wilderness/landmark/components/catalog.json"
NATURAL = {"leaf": "oak_leaves[persistent=true]", "gravel": "gravel"}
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


def footstep(profile, materials):
    """脚步声跟随一格里体积最大的材质。"""
    volume = Counter()
    for b in profile:
        volume[materials[b[6]]["sound"]] += (b[3]-b[0])*(b[4]-b[1])*(b[5]-b[2])
    return max(sorted(volume), key=volume.get)


def solid_state(role):
    return "minecraft:" + NATURAL[role] if role in NATURAL else "yuanxian:wayside_" + role


def native_model(profile, materials, name):
    value = model(profile, materials, name)

    def relocate(node):
        if "textures" in node:
            node["textures"] = {k: v.replace("/lord_manors/", "/wayside/") for k, v in node["textures"].items()}
        for child in node.get("children", {}).values():
            relocate(child)

    relocate(value)
    return value


def tube_texture(role, side=False):
    color = PALETTE[role][0][1:]
    field = tile(color, "side" if side else "field", 11)
    if not side:
        # 两条瓦垄与沟底共用同一张贴面，横向取样与格内两道凸起对齐。
        rolls = tile(color, "roll")
        for a in (4, 20):
            field[:, a:a+8] = rolls[:, a:a+8]
    stream = io.BytesIO()
    Image.fromarray(field).save(stream, "PNG")
    return stream.getvalue()


def texture(role, variant=0):
    color, style = PALETTE[role]
    if role in GLASS:
        return glass(color)
    if role in TUBES:
        return tube_texture(role)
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


def export(out, solids, language, names, write_language):
    """solids 为实际用到整格的材质；其余材质只输出贴图。"""
    stock = list(groups())
    names = names | TUBES
    roles = solids - NATURAL.keys()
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
    for role in sorted(roles & TUBES.keys()):
        out.put(ASSETS / f"textures/block/wayside/wayside_{role}_side.png", tube_texture(role, side=True))

    for ident, title, wet, variants in stock:
        profiles = [boxes for _, boxes in variants]
        texts["block.yuanxian." + ident] = title
        rows.append(dict(id=ident, name=title, waterlogged=wet, profiles=[dict(
            boxes=[b[:7] for b in p], collision=collision(p),
            occlusion=[b[:6] for b in p if b[6] not in GLASS] if any(b[6] in GLASS for b in p) else [],
            translucent={"wayside_" + role: [b[:6] for b in p if b[6] == role] for role in {b[6] for b in p} & GLASS},
            sound=footstep(p, materials), light_level=max(LIGHT.get(b[6], 0) for b in p)) for p in profiles]))
        bind_materials(rows[-1], materials, "wayside", [role for role, (_, style) in PALETTE.items() if style == "plank"])
        for role in rows[-1]["palette"].keys() & TUBES.keys():
            spec = rows[-1]["palette"][role]
            spec["sides"] = {face: spec["texture"]+"_side" for face in ("north", "west", "east", "south")}
        rows[-1]["cuts"] = [name for name, _ in variants]
    out.json(COMPONENTS, dict(schema=1, materials=[m for r, m in materials.items() if r in solids], banks=rows, lettering=board_sheet(out),
                              layout={}, strength=STRENGTH, explosion_resistance=RESISTANCE))
    original = load_language(language.read_text())
    prefixes = ("block.yuanxian.wayside_", "block.yuanxian.building_")
    wanted = {k: v for k, v in original.items() if not k.startswith(prefixes)} | texts
    if write_language:
        language.write_text(language_text(original, wanted))
    elif original != wanted:
        raise ValueError("野外小结构的构件名称有变化，请执行 python3 -m tools.wilderness_landmarks.compile --language")
    return len(roles - PRINT_ROLES) + 1, sum(len(v) for _, _, _, v in stock)
