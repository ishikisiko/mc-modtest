#!/usr/bin/env python3
"""Validate Yuanxian item/block-item registration and client resources."""

from __future__ import annotations

import json
import re
import struct
import sys
import zlib
from pathlib import Path
from typing import Any


ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path: sys.path.insert(0,str(ROOT))
ASSET_ROOT = ROOT / "src" / "main" / "resources" / "assets" / "yuanxian"
MOD_ITEMS = ROOT / "src" / "main" / "java" / "com" / "example" / "yuanxian" / "item" / "ModItems.java"
MOD_BLOCKS = ROOT / "src" / "main" / "java" / "com" / "example" / "yuanxian" / "block" / "ModBlocks.java"
ROCKERY_BLOCK = ROOT / "src" / "main" / "java" / "com" / "example" / "yuanxian" / "block" / "RockeryBlock.java"
COMBAT_WEAPON_ITEM = ROOT / "src" / "main" / "java" / "com" / "example" / "yuanxian" / "item" / "CombatWeaponItem.java"
COMBAT_WEAPON_DATA = ROOT / "src" / "main" / "resources" / "data" / "yuanxian" / "combat" / "weapon"
LANG = ASSET_ROOT / "lang" / "en_us.json"
ZH_LANG = ASSET_ROOT / "lang" / "zh_cn.json"

# An item with a combat weapon entry (data/yuanxian/combat/weapon/*.json) must be registered as a
# CombatWeaponItem: a landed combat hit costs durability, and on a plain SwordItem that data-only change
# replays the vanilla equip animation, which drops the first-person weapon after every hit.
COMBAT_WEAPON_CLASS = "CombatWeaponItem"
# The re-equip rule CombatWeaponItem must keep: vanilla's behaviour minus the durability replay
# (same item, count and components with minecraft:damage ignored: no re-equip; slotChanged unused).
# Pinned: the override exists and the rule refers to the damage component; the method body is free.
COMBAT_WEAPON_RULE = ("boolean shouldCauseReequipAnimation(", "DataComponents.DAMAGE")
COMBAT_WEAPON_RULE_FORBIDDEN = ("slotChanged ||", "|| slotChanged")

# SwordItem.createAttributes(Tiers.DIAMOND, <attack bonus>, <attack speed>) per item.
SWORD_ATTRIBUTES = (3, "-2.4F")
SPEAR_ATTRIBUTES = (4, "-2.8F")
GAUNTLET_ATTRIBUTES = (1, "-1.8F")

# Entries with grade-driven attributes are validated against the typed factory and catalogue.
GRADE_ATTRIBUTES = None
# Diamond-tier SwordItem registrations (the Lingxiao spear is a SwordItem with spear attributes):
# (item id, holder, en_us name, zh_cn name, error key, binary-alpha icon, attributes).
SWORD_CONTRACTS = (
    (
        "qingfeng_sword",
        "QINGFENG_SWORD",
        "Qingfeng Sword",
        "青锋剑",
        "qingfeng",
        False,
        SWORD_ATTRIBUTES,
    ),
    (
        "xuanyue_zhenshan_sword",
        "XUANYUE_ZHENSHAN_SWORD",
        "Xuanyue Zhenshan Sword",
        "玄岳镇山剑",
        "xuanyue_zhenshan",
        True,
        SWORD_ATTRIBUTES,
    ),
    (
        "chilian_lihuo_sword",
        "CHILIAN_LIHUO_SWORD",
        "Chilian Lihuo Sword",
        "赤炼离火剑",
        "chilian_lihuo",
        True,
        SWORD_ATTRIBUTES,
    ),
    (
        "qingxiao_liuyun_sword",
        "QINGXIAO_LIUYUN_SWORD",
        "Qingxiao Liuyun Sword",
        "青霄流云剑",
        "qingxiao_liuyun",
        True,
        GRADE_ATTRIBUTES,
    ),
    (
        "lingxiao_spear",
        "LINGXIAO_SPEAR",
        "Lingxiao Spear",
        "凌霄枪",
        "lingxiao_spear",
        False,
        SPEAR_ATTRIBUTES,
    ),
    (
        "xuantie_gauntlet",
        "XUANTIE_GAUNTLET",
        "Xuantie Gauntlet",
        "玄铁拳套",
        "xuantie_gauntlet",
        True,
        GAUNTLET_ATTRIBUTES,
    ),
    (
        "zhuji_baiqing_lingyun_gauntlet",
        "ZHUJI_BAIQING_LINGYUN_GAUNTLET",
        None,
        "白青灵金拳套",
        "zhuji_baiqing_lingyun_gauntlet",
        True,
        GRADE_ATTRIBUTES,
    ),
    (
        "jindan_jinwu_gauntlet",
        "JINDAN_JINWU_GAUNTLET",
        None,
        "日魄乌金拳套",
        "jindan_jinwu_gauntlet",
        True,
        GRADE_ATTRIBUTES,
    ),
)
CREATIVE_SWORD_ORDER = (
    "RIDEABLE_FLYING_SWORD",
    "QINGFENG_SWORD",
    "XUANYUE_ZHENSHAN_SWORD",
    "CHILIAN_LIHUO_SWORD",
    "QINGXIAO_LIUYUN_SWORD",
    "LINGXIAO_SPEAR",
    "XUANTIE_GAUNTLET",
    "ZHUJI_BAIQING_LINGYUN_GAUNTLET",
    "JINDAN_JINWU_GAUNTLET",
    "LOW_GRADE_SPIRIT_STONE",
)


SEPARATE_TRANSFORMS_LOADER = "neoforge:separate_transforms"
DISPLAY_CONTEXTS = {"none", "thirdperson_lefthand", "thirdperson_righthand", "firstperson_lefthand",
                    "firstperson_righthand", "head", "gui", "ground", "fixed"}
GENERATED_PARENTS = {"minecraft:item/generated", "item/generated", "minecraft:item/handheld", "item/handheld"}
# Dedicated 3D item models with a separate GUI branch.
# The Lingxiao spear's model comes from tools/gen_lingxiao_spear_model.py and the Xuantie
# gauntlet's from tools/gen_xuantie_gauntlet_model.py.
SWORD_3D_MODELS = {
    "qingfeng_sword": "yuanxian:item/qingfeng_sword_3d",
    "lingxiao_spear": "yuanxian:item/lingxiao_spear_3d",
    "xuantie_gauntlet": "yuanxian:item/xuantie_gauntlet_3d",
    "zhuji_baiqing_lingyun_gauntlet": "yuanxian:item/zhuji_baiqing_lingyun_gauntlet_3d",
    "jindan_jinwu_gauntlet": "yuanxian:item/jindan_jinwu_gauntlet_3d",
}


def load_json(path: Path) -> Any:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        raise ValueError(f"{path}: invalid JSON: {exc}") from exc


def png_size(path: Path) -> tuple[int, int]:
    data = path.read_bytes()
    if not data.startswith(b"\x89PNG\r\n\x1a\n") or data[12:16] != b"IHDR":
        raise ValueError(f"{path}: not a PNG file")
    width, height = struct.unpack(">II", data[16:24])
    return width, height


def png_has_alpha(path: Path) -> bool:
    data = path.read_bytes()
    return (data.startswith(b"\x89PNG\r\n\x1a\n")
            and data[12:16] == b"IHDR"
            and data[25] in (4, 6))


def _paeth(a: int, b: int, c: int) -> int:
    estimate = a + b - c
    distance_a = abs(estimate - a)
    distance_b = abs(estimate - b)
    distance_c = abs(estimate - c)
    if distance_a <= distance_b and distance_a <= distance_c:
        return a
    return b if distance_b <= distance_c else c


def png_non_binary_alpha_count(path: Path) -> int:
    """Return the count of semi-transparent pixels in an 8-bit alpha PNG."""
    data = path.read_bytes()
    if not data.startswith(b"\x89PNG\r\n\x1a\n"):
        raise ValueError(f"{path}: not a PNG file")

    offset = 8
    width = height = channels = None
    idat = bytearray()
    while offset < len(data):
        if offset + 12 > len(data):
            raise ValueError(f"{path}: truncated PNG chunk")
        length = struct.unpack(">I", data[offset:offset + 4])[0]
        chunk_type = data[offset + 4:offset + 8]
        payload_end = offset + 8 + length
        if payload_end + 4 > len(data):
            raise ValueError(f"{path}: truncated PNG chunk")
        payload = data[offset + 8:payload_end]
        offset = payload_end + 4

        if chunk_type == b"IHDR":
            if len(payload) != 13:
                raise ValueError(f"{path}: invalid IHDR")
            width, height, bit_depth, color_type, compression, filtering, interlace = (
                struct.unpack(">IIBBBBB", payload)
            )
            channels = {4: 2, 6: 4}.get(color_type)
            if (bit_depth != 8 or channels is None or compression != 0
                    or filtering != 0 or interlace != 0):
                raise ValueError(
                    f"{path}: expected non-interlaced 8-bit grayscale-alpha or RGBA PNG")
        elif chunk_type == b"IDAT":
            idat.extend(payload)
        elif chunk_type == b"IEND":
            break

    if width is None or height is None or channels is None or not idat:
        raise ValueError(f"{path}: incomplete alpha PNG")

    raw = zlib.decompress(bytes(idat))
    stride = width * channels
    expected_length = height * (stride + 1)
    if len(raw) != expected_length:
        raise ValueError(
            f"{path}: unexpected decompressed byte count {len(raw)} != {expected_length}")

    previous = bytearray(stride)
    cursor = 0
    non_binary_alpha = 0
    for _ in range(height):
        filter_type = raw[cursor]
        cursor += 1
        scanline = bytearray(raw[cursor:cursor + stride])
        cursor += stride
        for index, value in enumerate(scanline):
            left = scanline[index - channels] if index >= channels else 0
            up = previous[index]
            up_left = previous[index - channels] if index >= channels else 0
            if filter_type == 1:
                scanline[index] = (value + left) & 0xFF
            elif filter_type == 2:
                scanline[index] = (value + up) & 0xFF
            elif filter_type == 3:
                scanline[index] = (value + ((left + up) // 2)) & 0xFF
            elif filter_type == 4:
                scanline[index] = (value + _paeth(left, up, up_left)) & 0xFF
            elif filter_type != 0:
                raise ValueError(f"{path}: unsupported PNG filter {filter_type}")

        non_binary_alpha += sum(
            alpha not in (0, 255)
            for alpha in scanline[channels - 1::channels]
        )
        previous = scanline

    return non_binary_alpha


def forged_weapon_registrations(root: Path) -> set[str]:
    """Read the item IDs used by the typed forged-weapon registry."""
    package=root / "src/main/java/com/example/yuanxian/item"
    registry=package / "ForgedArmsContent.java"
    catalogue=root / "src/main/resources/data/yuanxian/combat/forged_arms.json"
    if not registry.is_file() or not catalogue.is_file():
        return set()
    source=registry.read_text(encoding="utf-8")
    wiring=(package / "ModItems.java").read_text(encoding="utf-8")
    required=('BuiltinResources.open("data/yuanxian/combat/forged_arms.json")',
              'data.get("id").getAsString()', 'registry.registerItem(id,',
              'props -> new CombatWeaponItem(tier,')
    if not all(needle in source for needle in required) or "ForgedArmsContent.register(ITEMS)" not in wiring:
        return set()
    return {entry["id"] for entry in load_json(catalogue)}


def industry_registrations() -> tuple[set[str], set[str]]:
    data = ROOT / "src/main/resources/data/yuanxian/forging/industry.json"
    if not data.is_file():
        return set(), set()
    package = ROOT / "src/main/java/com/example/yuanxian"
    content = (package / "industry/IndustryContent.java").read_text(encoding="utf-8")
    wiring = (package / "YuanxianMod.java").read_text(encoding="utf-8")
    if ("IndustryContent.register(modEventBus)" not in wiring
            or "IndustryRules.config().machines()" not in content or "BLOCKS.registerBlock(spec.id()" not in content
            or "ITEMS.registerSimpleBlockItem(spec.id(), block" not in content
            or "IndustryRules.config().items().keySet()" not in content or "ITEMS.registerItem(key," not in content):
        raise ValueError("工坊的设备或物品目录未接入注册")
    config = load_json(data)
    blocks = {row["id"] for row in config["machines"]}
    return blocks, blocks | set(config["items"])


def registered_items() -> set[str]:
    from tools.forging.tool_models import added_tools
    from tools.immortal_implements import content
    text = MOD_ITEMS.read_text(encoding="utf-8")
    explicit = re.findall(r'ITEMS\.registerItem\(\s*"([a-z0-9_./-]+)"', text, re.MULTILINE)
    simple = re.findall(r'ITEMS\.registerSimpleItem\(\s*"([a-z0-9_./-]+)"', text, re.MULTILINE)
    tools = {rid for rid,_,_,_ in added_tools(ROOT)} if 'WorkshopToolSets.register(ITEMS)' in text else set()
    tool_catalogue = ROOT / "src/main/resources/data/yuanxian/forging/implement_tools.json"
    if "WorkshopToolSets.register(ITEMS)" in text and tool_catalogue.is_file():
        authored_tools = load_json(tool_catalogue)
        if authored_tools != list(content.tools(ROOT)):
            raise ValueError("五境器物工具目录与制作源不一致")
        tools.update(f"{entry['prefix']}_{kind}" for entry in authored_tools for kind in content.TOOLS)
    return industry_registrations()[1] | set(explicit) | set(simple) | tools | forged_weapon_registrations(ROOT) | courtyard_items() | equipment_items() | immortal_equipment_items() | sword_qi_decoration_items() | demon_pact_pillar_items() | manor_items() | road_items()


def road_items() -> set[str]:
    rules = load_json(ROOT / "src/main/resources/data/yuanxian/roads/prototype.json")
    content = (ROOT / "src/main/java/com/example/yuanxian/worldplan/roads/RoadContent.java").read_text()
    wiring = (ROOT / "src/main/java/com/example/yuanxian/YuanxianMod.java").read_text()
    creative = (ROOT / "src/main/java/com/example/yuanxian/manor/ManorContent.java").read_text()
    if ("RoadContent.register(modEventBus)" not in wiring
            or "ITEMS.registerSimpleBlockItem(block)" not in content
            or "RoadContent.SLABS.values().forEach" not in creative
            or "RoadContent.STAIRS.values().forEach" not in creative
            or "rules.stairs.values()" not in content
            or "ITEMS.registerSimpleBlockItem(DIAGONAL)" not in content
            or "RoadContent.DIAGONAL" not in creative
            or "ITEMS.registerSimpleBlockItem(GUARDRAIL)" not in content
            or "RoadContent.GUARDRAIL" not in creative):
        raise ValueError("官道半砖、楼梯、斜拼青石或护栏缺少方块物品或创造栏注册")
    items = {spec["id"] for family in ("slabs", "stairs") for spec in rules["style"][family]}
    return items | {rules["guardrail"]["id"], rules["style"]["diagonal"]["id"]}


def manor_items() -> set[str]:
    catalog = load_json(ROOT / "src/main/resources/data/yuanxian/lord_manors/catalog.json")
    content = (ROOT / "src/main/java/com/example/yuanxian/manor/ManorContent.java").read_text()
    wiring = (ROOT / "src/main/java/com/example/yuanxian/YuanxianMod.java").read_text()
    if ("ManorContent.register(modEventBus)" not in wiring
            or "ITEMS.registerSimpleBlockItem(block)" not in content
            or "ITEMS.registerItem(bank.id()" not in content
            or "MATERIALS.values().forEach" not in content
            or "TABS.register(bus)" not in content):
        raise ValueError("七府营造缺少方块、物品或创造栏注册")
    return {entry["id"] for section in ("materials", "banks") for entry in catalog[section]}


def demon_pact_pillar_items() -> set[str]:
    content = (ROOT / "src/main/java/com/example/yuanxian/decoration/DemonPactPillarContent.java").read_text()
    wiring = (ROOT / "src/main/java/com/example/yuanxian/YuanxianMod.java").read_text()
    if ("DemonPactPillarContent.register(modEventBus)" not in wiring
            or "DemonPactPillarContent.PILLAR.get()" not in MOD_ITEMS.read_text()
            or 'ITEMS.registerItem("demon_pact_pillar",props->new DemonPactPillarItem(PILLAR.get(),props))' not in content):
        raise ValueError("魔契柱缺少注册、方块物品或创造栏入口")
    return set(re.findall(r'BLOCKS\.register\(\s*"([a-z0-9_./-]+)"', content))


def sword_qi_decoration_items() -> set[str]:
    content = (ROOT / "src/main/java/com/example/yuanxian/decoration/SwordQiDecorationContent.java").read_text()
    wiring = (ROOT / "src/main/java/com/example/yuanxian/YuanxianMod.java").read_text()
    if ("SwordQiDecorationContent.register(modEventBus)" not in wiring
            or "SwordQiDecorationContent.PEDESTAL.get()" not in MOD_ITEMS.read_text()
            or "ITEMS.registerSimpleBlockItem(PEDESTAL)" not in content):
        raise ValueError("Sword-qi decoration is missing registration, block item or creative exposure")
    return set(re.findall(r'BLOCKS\.register\(\s*"([a-z0-9_./-]+)"', content))


def immortal_equipment_items() -> set[str]:
    """Fifteen sets register their armor and ingots from one generated catalogue."""
    path = ROOT / "src/main/resources/data/yuanxian/immortal_equipment/catalogue.json"
    if not path.exists():
        return set()
    wiring = (ROOT / "src/main/java/com/example/yuanxian/YuanxianMod.java").read_text()
    content = (ROOT / "src/main/java/com/example/yuanxian/equipment/immortal/ImmortalEquipmentContent.java").read_text()
    if ("ImmortalEquipmentContent.register(modEventBus)" not in wiring
            or "ImmortalEquipmentContent.creative(output)" not in MOD_ITEMS.read_text()
            or "ImmortalEquipmentCatalogue.sets()" not in content
            or "ITEMS.registerSimpleItem(set.ingot().id().getPath())" not in content
            or "ITEMS.registerItem(definition.id().getPath()" not in content):
        raise ValueError("Immortal equipment catalogue is not wired into registration/creative tab")
    ids = [item["id"] for entry in load_json(path)["sets"] for item in [entry["ingot"], *entry["armor"]]]
    if len(set(ids)) != len(ids) or any(not re.fullmatch(r"yuanxian:[a-z][a-z0-9_]*", value) for value in ids):
        raise ValueError("Invalid or duplicate immortal equipment item identity")
    return {value.split(":")[1] for value in ids}


def equipment_items() -> set[str]:
    """Armor item identities come from the generated catalogue, not a second hand-maintained list."""
    path = ROOT / "src/main/resources/data/yuanxian/equipment/catalogue.json"
    if not path.exists():
        return set()
    wiring = (ROOT / "src/main/java/com/example/yuanxian/YuanxianMod.java").read_text()
    content = (ROOT / "src/main/java/com/example/yuanxian/equipment/EquipmentContent.java").read_text()
    creative = MOD_ITEMS.read_text()
    if ("EquipmentContent.register(modEventBus)" not in wiring or "EquipmentCatalogue.bundled()" not in content
            or "ITEMS.registerItem(entry.id().getPath()" not in content or "EquipmentContent.creative(output)" not in creative):
        raise ValueError("Equipment catalogue is not wired into item registration/creative tab")
    entries = load_json(path)["items"]
    ids = [entry["id"] for entry in entries]
    if len(set(ids)) != len(ids) or any(not re.fullmatch(r"yuanxian:[a-z][a-z0-9_]*", value) for value in ids):
        raise ValueError("Invalid or duplicate equipment item identity")
    return {value.split(":")[1] for value in ids}


def courtyard_items() -> set[str]:
    """The courtyard registers the generated immutable catalogue as block items."""
    path = ROOT / "src/main/resources/data/yuanxian/courtyard/assemblies.json"
    if not path.exists():
        return set()
    wiring = (ROOT / "src/main/java/com/example/yuanxian/YuanxianMod.java").read_text()
    content = (ROOT / "src/main/java/com/example/yuanxian/courtyard/CourtyardContent.java").read_text()
    if ("CourtyardContent.register(modEventBus)" not in wiring
            or "CourtyardCatalog.all()" not in content or "ITEMS.registerItem(family.id()" not in content
            or "BLOCKS.register(family.id()" not in content):
        raise ValueError("Courtyard catalogue is not wired into block/item registration")
    return {p["id"] for p in load_json(path)["families"]}


def registered_block_items() -> set[str]:
    text = MOD_ITEMS.read_text(encoding="utf-8")
    pattern = re.compile(
        r'ITEMS\.registerItem\("([a-z0-9_./-]+)"\s*,\s*'
        r'props\s*->\s*new\s+(?:BlockItem|StreetFurnitureItem)\(',
        re.MULTILINE,
    )
    return industry_registrations()[0] | set(pattern.findall(text)) | courtyard_items() | sword_qi_decoration_items() | demon_pact_pillar_items() | manor_items()


def registered_blocks() -> set[str]:
    text = MOD_BLOCKS.read_text(encoding="utf-8")
    return industry_registrations()[0] | courtyard_items() | sword_qi_decoration_items() | demon_pact_pillar_items() | manor_items() | set(re.findall(
        r'BLOCKS\.registerBlock\(\s*"([a-z0-9_./-]+)"',
        text,
        re.MULTILINE,
    ))


def texture_path(ref: str) -> Path | None:
    if ref.startswith("#"):
        return None
    namespace, _, path = ref.partition(":")
    if not path:
        return None
    if namespace == "yuanxian":
        return ASSET_ROOT / "textures" / f"{path}.png"
    return None


def model_path(ref: str) -> Path | None:
    namespace, _, path = ref.partition(":")
    if not path:
        return None
    if namespace == "yuanxian":
        return ASSET_ROOT / "models" / f"{path}.json"
    return None


def validate_model(path: Path, errors: list[str], visited: set[Path] | None = None) -> None:
    visited = visited or set()
    if path in visited:
        return
    visited.add(path)
    if not path.exists():
        errors.append(f"missing_model:{path.relative_to(ROOT)}")
        return
    try:
        model = load_json(path)
    except ValueError as exc:
        errors.append(str(exc))
        return
    validate_model_data(model, path, errors, visited)


def validate_obj_model(model: dict, path: Path, errors: list[str]) -> None:
    from tools.equipment.mesh import read_obj
    import math
    def resource(ref, suffix):
        if not isinstance(ref,str) or not ref.startswith("yuanxian:") or not ref.endswith(suffix):
            raise ValueError("invalid resource " + str(ref))
        candidate=(ASSET_ROOT/ref.split(":",1)[1]).resolve()
        if not candidate.is_relative_to(ASSET_ROOT.resolve()):raise ValueError("resource traversal")
        if not candidate.is_file():raise ValueError("missing resource " + ref)
        return candidate
    try:
        obj=resource(model.get("model"),".obj");data=obj.read_bytes()
        libraries=[line.split()[1] for line in data.decode().splitlines() if line.startswith("mtllib ")]
        if len(libraries)!=1:raise ValueError("exactly one material library required")
        mtl=resource(model.get("mtl_override",libraries[0]),".mtl")
        faces=read_obj(data,mtl.read_bytes())
        if not faces:raise ValueError("empty mesh")
        atlas_path=ASSET_ROOT.parent/'minecraft/atlases/blocks.json'
        atlas=json.loads(atlas_path.read_text()) if atlas_path.exists() else {}
        stitched={s['resource'] for s in atlas.get('sources',[]) if s.get('type')=='minecraft:single'}
        # The approved atlas exporter emits actual triangles; the legacy box
        # generator retains its four-vertex contract. Do not relax that contract.
        face_size = 3 if model["model"].startswith("yuanxian:models/immortal_equipment/") else 4
        for face in faces:
            if len(face['points']) != face_size:
                raise ValueError(f"equipment mesh requires {face_size} vertices per face")
            if any(not math.isfinite(n) for point in face['points']+face['uv'] for n in point):raise ValueError("nonfinite mesh")
            texture=texture_path(face['texture'])
            if texture is not None and not texture.is_file():raise ValueError("missing texture " + face['texture'])
            if not face['texture'].split(':',1)[1].startswith(('item/','block/')) and face['texture'] not in stitched:
                raise ValueError("texture absent from block atlas " + face['texture'])
    except (ValueError,KeyError,IndexError,UnicodeError,OSError) as error:
        errors.append(f"invalid_obj:{path.relative_to(ROOT)}:{error}")


def validate_model_data(model: Any, path: Path, errors: list[str], visited: set[Path]) -> None:
    if not isinstance(model, dict):
        errors.append(f"invalid_model:{path.relative_to(ROOT)}")
        return
    if model.get("loader") == "neoforge:obj":
        validate_obj_model(model,path,errors)
    if model.get("loader") == SEPARATE_TRANSFORMS_LOADER:
        # neoforge:separate_transforms: inline "base" model plus one inline model per display context.
        base = model.get("base")
        perspectives = model.get("perspectives")
        if not isinstance(base, dict) or not isinstance(perspectives, dict):
            errors.append(f"invalid_separate_transforms:{path.relative_to(ROOT)}")
        else:
            validate_model_data(base, path, errors, visited)
            for context, sub_model in perspectives.items():
                if context not in DISPLAY_CONTEXTS:
                    errors.append(f"invalid_separate_transforms_context:{path.relative_to(ROOT)}:{context}")
                validate_model_data(sub_model, path, errors, visited)

    parent = model.get("parent")
    if isinstance(parent, str):
        parent_path = model_path(parent)
        if parent_path is not None:
            validate_model(parent_path, errors, visited)

    textures = model.get("textures", {})
    if isinstance(textures, dict):
        for key, ref in textures.items():
            if not isinstance(ref, str):
                errors.append(f"invalid_texture_ref:{path.relative_to(ROOT)}:{key}")
                continue
            tex = texture_path(ref)
            if tex is None:
                continue
            if not tex.exists():
                errors.append(f"missing_texture:{tex.relative_to(ROOT)}")
                continue
            try:
                width, height = png_size(tex)
            except ValueError as exc:
                errors.append(str(exc))
                continue
            if width <= 0 or height <= 0:
                errors.append(f"invalid_texture_size:{tex.relative_to(ROOT)}:{width}x{height}")


def _generated_chain(model: dict[str, Any], depth: int = 0) -> bool:
    """True when the parent chain ends in builtin/generated (elements would be ignored)."""
    parent = model.get("parent")
    if not isinstance(parent, str) or depth > 8:
        return False
    if parent in GENERATED_PARENTS or parent == "builtin/generated":
        return True
    path = model_path(parent)
    if path is None or not path.is_file():
        return False
    try:
        return _generated_chain(load_json(path), depth + 1)
    except ValueError:
        return False


def validate_element_model(model: Any, error_key: str, errors: list[str]) -> None:
    """Contract of a 3D element item model (vanilla BlockElement limits)."""
    if not isinstance(model, dict):
        errors.append(f"{error_key}_model_3d_contract:not_an_object")
        return
    if _generated_chain(model):
        errors.append(f"{error_key}_model_3d_contract:generated_parent_ignores_elements")
    elements = model.get("elements")
    if not isinstance(elements, list) or not elements:
        errors.append(f"{error_key}_model_3d_contract:no_elements")
        return
    textures = model.get("textures", {}) if isinstance(model.get("textures"), dict) else {}
    for index, element in enumerate(elements):
        label = f"{error_key}_model_3d_contract:element_{index}"
        if not isinstance(element, dict):
            errors.append(f"{label}:not_an_object")
            continue
        corners = element.get("from"), element.get("to")
        if not all(isinstance(c, list) and len(c) == 3 and all(isinstance(v, (int, float)) for v in c)
                   for c in corners):
            errors.append(f"{label}:bounds")
            continue
        if any(v < -16 or v > 32 for c in corners for v in c):
            errors.append(f"{label}:outside_-16_32")
        rotation = element.get("rotation")
        if rotation is not None:
            if (not isinstance(rotation, dict) or rotation.get("axis") not in ("x", "y", "z")
                    or rotation.get("angle") not in (-45, -22.5, 0, 22.5, 45)):
                errors.append(f"{label}:rotation")
        faces = element.get("faces")
        if not isinstance(faces, dict) or not faces:
            errors.append(f"{label}:no_faces")
            continue
        for face, data in faces.items():
            if face not in ("north", "south", "east", "west", "up", "down") or not isinstance(data, dict):
                errors.append(f"{label}:face_{face}")
                continue
            texture = data.get("texture")
            if not isinstance(texture, str) or not texture.startswith("#") or texture[1:] not in textures:
                errors.append(f"{label}:face_{face}_texture")
            uv = data.get("uv")
            if uv is not None and (not isinstance(uv, list) or len(uv) != 4
                                   or any(not isinstance(v, (int, float)) or v < 0 or v > 16 for v in uv)):
                errors.append(f"{label}:face_{face}_uv")
    display = model.get("display")
    for context in ("thirdperson_righthand", "thirdperson_lefthand", "firstperson_righthand",
                    "firstperson_lefthand"):
        if not isinstance(display, dict) or not isinstance(display.get(context), dict):
            errors.append(f"{error_key}_model_3d_contract:display_{context}")


def validate_sword_model(item_id: str, model: Any, error_key: str, errors: list[str]) -> None:
    icon = f"yuanxian:item/{item_id}"

    def is_icon(candidate: Any) -> bool:
        return (isinstance(candidate, dict) and candidate.get("parent") == "minecraft:item/handheld"
                and isinstance(candidate.get("textures"), dict)
                and candidate["textures"].get("layer0") == icon)

    if item_id in {"xuanyue_zhenshan_sword", "chilian_lihuo_sword", "qingxiao_liuyun_sword"}:
        display = model.get("display", {}) if isinstance(model, dict) else {}
        base = ASSET_ROOT / "models" / "item" / f"{item_id}_forged"
        if (not isinstance(model, dict) or model.get("loader") != "neoforge:obj"
                or model.get("model") != f"yuanxian:models/item/{item_id}_forged.obj"
                or any(not base.with_suffix(suffix).is_file() for suffix in (".obj", ".mtl"))
                or not {"gui", "firstperson_righthand", "thirdperson_righthand"} <= display.keys()):
            errors.append(f"{error_key}_model_contract")
        return

    model_3d_id = SWORD_3D_MODELS.get(item_id)
    if model_3d_id is None:
        if not is_icon(model):
            errors.append(f"{error_key}_model_contract")
        return
    # These two weapons share their real geometry in GUI; the gauntlet keeps its existing icon.
    full_gui=item_id in {"qingfeng_sword","lingxiao_spear"}
    perspectives = model.get("perspectives") if isinstance(model, dict) else None
    if (not isinstance(model, dict) or model.get("loader") != SEPARATE_TRANSFORMS_LOADER
            or model.get("base") != {"parent": model_3d_id}
            or not isinstance(perspectives, dict)
            or (perspectives.get("gui") != {"parent":model_3d_id} if full_gui else not is_icon(perspectives.get("gui")))):
        errors.append(f"{error_key}_model_contract")
        return
    if model.get("gui_light") != ("side" if full_gui else "front"):
        errors.append(f"{error_key}_model_contract:gui_light")
    path = model_path(model_3d_id)
    if path is None or not path.is_file():
        errors.append(f"{error_key}_model_3d_missing")
        return
    try:
        model_3d = load_json(path)
    except ValueError:
        errors.append(f"{error_key}_model_3d_json")
        return
    if isinstance(model_3d, dict) and model_3d.get("loader") == "neoforge:obj":
        obj = path.with_suffix(".obj")
        mtl = path.with_suffix(".mtl")
        if model_3d.get("model") != f"yuanxian:models/item/{item_id}_3d.obj" or not obj.is_file() or not mtl.is_file():
            errors.append(f"{error_key}_model_3d_contract:obj_resources")
        else:
            for line in mtl.read_text(encoding="utf-8").splitlines():
                if line.startswith("map_Kd "):
                    ref = line.split(maxsplit=1)[1]
                    tex = texture_path(ref)
                    if not ref.startswith(f"yuanxian:item/{item_id}_") or tex is None or not tex.is_file():
                        errors.append(f"{error_key}_model_3d_contract:obj_texture_{ref}")
        display = model_3d.get("display")
        for context in ("firstperson_righthand", "firstperson_lefthand", "thirdperson_righthand", "thirdperson_lefthand"):
            if not isinstance(display, dict) or not isinstance(display.get(context), dict):
                errors.append(f"{error_key}_model_3d_contract:display_{context}")
    else:
        validate_element_model(model_3d, error_key, errors)
    if isinstance(model_3d, dict) and isinstance(model_3d.get("display"), dict):
        if full_gui and "gui" not in model_3d["display"]:errors.append(f"{error_key}_model_3d_contract:missing_gui_transform")
        if not full_gui and "gui" in model_3d["display"]:errors.append(f"{error_key}_model_3d_contract:gui_must_use_2d_icon")
    textures = model_3d.get("textures", {}) if isinstance(model_3d, dict) else {}
    for key, ref in (textures.items() if isinstance(textures, dict) else ()):
        if key == "particle":
            continue
        if not isinstance(ref, str) or not ref.startswith(f"yuanxian:item/{item_id}_"):
            errors.append(f"{error_key}_model_3d_contract:texture_{key}")


def combat_weapon_items() -> set[str]:
    """Item ids (yuanxian namespace, path only) that have a combat weapon entry."""
    found: set[str] = set()
    if not COMBAT_WEAPON_DATA.is_dir():
        return found
    for path in sorted(COMBAT_WEAPON_DATA.glob("*.json")):
        try:
            item = load_json(path).get("item")
        except (ValueError, AttributeError):
            continue
        if isinstance(item, str) and item.startswith("yuanxian:"):
            found.add(item.split(":", 1)[1])
    return found


def registration_body(items_text: str, item_id: str) -> str | None:
    match = re.search(rf'ITEMS\.registerItem\(\s*"{re.escape(item_id)}"(?P<body>.*?\)\s*;)', items_text, re.DOTALL)
    return match.group("body") if match else None


def grade_weapon(body: str | None, item_id: str) -> bool:
    """Require the exact item id, diamond fallback, grade binding and CombatWeaponItem constructor."""
    if not re.fullmatch(rf',\s*props\s*->\s*(?:com\.example\.yuanxian\.forging\.)?MaterialGrades\.weapon\('
                        rf'"{re.escape(item_id)}",\s*Tiers\.DIAMOND,\s*props\)\)\s*;', body or ""):
        return False
    factory = ROOT / "src/main/java/com/example/yuanxian/forging/MaterialGrades.java"
    rules = ROOT / "src/main/resources/data/yuanxian/forging/material_grades.json"
    if not factory.is_file() or not rules.is_file():
        return False
    source = factory.read_text(encoding="utf-8")
    method = re.search(r"public static CombatWeaponItem weapon\([^)]*\)\s*\{([^}]+)\}", source)
    if not method:
        return False
    code = re.sub(r"\s+", "", method.group(1))
    expected = ("Objects.requireNonNull(piece(path),path)",
                "grade.sword+RULES.attack.get(spec.kind)-1-metal.getAttackDamageBonus()",
                "RULES.speed.get(spec.kind)-4",
                "returnnewCombatWeaponItem(metal,properties.attributes(SwordItem.createAttributes(metal,damage,rate)))")
    if not all(expr in code for expr in expected) or code.count("return") != 1:
        return False
    grades = load_json(rules)
    target = grades["aliases"].get(item_id, item_id)
    family, _, kind = target.rpartition("_")
    return (any(tier["set"] == family and tier["sword"] > 1 for tier in grades["tiers"])
            and kind in grades["cost"] and kind in grades["attack"] and grades["speed"].get(kind, 0) > 0)


def validate_combat_weapon_items(items_text: str, combat_items: set[str], errors: list[str]) -> None:
    """Every combat weapon is a CombatWeaponItem, and that class keeps its re-equip rule."""
    legacy_path = ROOT / "src/main/java/com/example/yuanxian/legacy/LegacyContent.java"
    legacy_text = legacy_path.read_text(encoding="utf-8") if legacy_path.is_file() else ""
    factory = re.search(r"private\s+static\s+CombatWeaponItem\s+weapon\(Item.Properties p,String id\)\s*\{(.*?)\n    \}", legacy_text, re.DOTALL)
    forged = forged_weapon_registrations(ROOT)
    for item_id in sorted(combat_items - forged):
        body = registration_body(items_text, item_id)
        constructor = re.search(r"->\s*new\s+(\w+)\(", body or "")
        direct = False
        if constructor:
            name = constructor.group(1)
            subclass = COMBAT_WEAPON_ITEM.with_name(name + ".java")
            direct = name == COMBAT_WEAPON_CLASS or (subclass.is_file() and bool(re.search(
                rf"\bclass\s+{re.escape(name)}\s+extends\s+{COMBAT_WEAPON_CLASS}\b",
                subclass.read_text(encoding="utf-8"))))
        # This owning registry delegates to a data-driven, typed factory. Verify both
        # the exact forwarded id and its constructor; a holder's generic type alone
        # is insufficient evidence of the actual registered item.
        legacy = registration_body(legacy_text, item_id)
        delegated = (legacy is not None and factory is not None
                     and re.fullmatch(rf',\s*p\s*->\s*weapon\(p,\s*"{re.escape(item_id)}"\)\)\s*;', legacy) is not None
                     and re.search(r"return\s+new\s+CombatWeaponItem\(", factory.group(1)) is not None
                     and re.search(r"return\s+new\s+(?!CombatWeaponItem\b)\w+\(", factory.group(1)) is None)
        if not direct and not delegated and not grade_weapon(body, item_id):
            errors.append(f"combat_weapon_not_{COMBAT_WEAPON_CLASS}:{item_id}")
    if not combat_items:
        return
    if not COMBAT_WEAPON_ITEM.is_file():
        errors.append(f"combat_weapon_item_missing:{COMBAT_WEAPON_ITEM.name}")
        return
    source = COMBAT_WEAPON_ITEM.read_text(encoding="utf-8")
    if (not re.search(rf"class\s+{COMBAT_WEAPON_CLASS}\s+extends\s+SwordItem\b", source)
            or any(needle not in source for needle in COMBAT_WEAPON_RULE)
            or any(needle in source for needle in COMBAT_WEAPON_RULE_FORBIDDEN)):
        errors.append("combat_weapon_item_contract:reequip_rule")


def validate_sword_registration(
        items_text: str,
        item_id: str,
        holder: str,
        error_key: str,
        attributes: tuple[int, str] | None,
        errors: list[str],
        item_class: str = "SwordItem") -> None:
    declaration = re.search(
        rf"public\s+static\s+final\s+DeferredItem<SwordItem>\s+{re.escape(holder)}\s*=\s*"
        rf"(?P<body>.*?\)\s*;)",
        items_text,
        re.DOTALL,
    )
    if declaration is None:
        errors.append(f"{error_key}_registration_drift:DeferredItem<SwordItem> {holder}")
        return

    body = declaration.group("body")
    if re.search(rf'ITEMS\.registerItem\(\s*"{re.escape(item_id)}"', body) is None:
        errors.append(f'{error_key}_registration_drift:ITEMS.registerItem("{item_id}"')

    if attributes is GRADE_ATTRIBUTES:
        if item_class != COMBAT_WEAPON_CLASS or not grade_weapon(registration_body(body, item_id), item_id):
            errors.append(f"{error_key}_registration_drift:MaterialGrades.weapon")
        return

    if re.search(rf"new\s+{item_class}\(", body) is None:
        errors.append(f"{error_key}_registration_drift:new {item_class}")

    bonus, speed = attributes
    exact_attributes = re.compile(
        rf"new\s+{item_class}\(\s*Tiers\.DIAMOND\s*,\s*"
        r"[A-Za-z_][A-Za-z0-9_]*\.attributes\(\s*"
        rf"SwordItem\.createAttributes\(\s*Tiers\.DIAMOND\s*,\s*{bonus}\s*,\s*{re.escape(speed)}\s*\)"
        r"\s*\)\s*\)",
        re.DOTALL,
    )
    if exact_attributes.search(body) is None:
        errors.append(
            f"{error_key}_registration_drift:SwordItem.createAttributes(Tiers.DIAMOND, {bonus}, {speed})")


def validate_swords(items_text: str, lang: dict[str, Any], zh_lang: dict[str, Any], errors: list[str]) -> None:
    combat_items = combat_weapon_items()
    validate_combat_weapon_items(items_text, combat_items, errors)
    for item_id, holder, en_name, zh_name, error_key, binary_alpha, attributes in SWORD_CONTRACTS:
        item_class = COMBAT_WEAPON_CLASS if item_id in combat_items else "SwordItem"
        validate_sword_registration(items_text, item_id, holder, error_key, attributes, errors, item_class)

        lang_key = f"item.yuanxian.{item_id}"
        if en_name is not None and lang.get(lang_key) != en_name:
            errors.append(f"{error_key}_en_us_name")
        if zh_lang.get(lang_key) != zh_name:
            errors.append(f"{error_key}_zh_cn_name")

        model_path = ASSET_ROOT / "models" / "item" / f"{item_id}.json"
        if not model_path.is_file():
            errors.append(f"{error_key}_model_missing")
        else:
            try:
                model = load_json(model_path)
            except ValueError:
                errors.append(f"{error_key}_model_json")
            else:
                validate_sword_model(item_id, model, error_key, errors)

        texture = ASSET_ROOT / "textures" / "item" / f"{item_id}.png"
        if not texture.is_file():
            errors.append(f"{error_key}_texture_missing")
        else:
            try:
                dimensions = png_size(texture)
            except ValueError:
                errors.append(f"{error_key}_texture_png")
            else:
                if dimensions != (64, 64):
                    errors.append(f"{error_key}_texture_dimensions:expected_64x64")
                if not png_has_alpha(texture):
                    errors.append(f"{error_key}_texture_alpha")
                elif binary_alpha:
                    try:
                        non_binary_alpha = png_non_binary_alpha_count(texture)
                    except (ValueError, struct.error, zlib.error):
                        errors.append(f"{error_key}_texture_alpha_decode")
                    else:
                        if non_binary_alpha:
                            errors.append(
                                f"{error_key}_texture_non_binary_alpha:{non_binary_alpha}")

    creative_positions = [
        items_text.find(f"output.accept({holder}.get())")
        for holder in CREATIVE_SWORD_ORDER
    ]
    if any(position < 0 for position in creative_positions) or creative_positions != sorted(creative_positions):
        errors.append(
            "sword_creative_order:rideable->qingfeng->xuanyue->chilian->qingxiao->lingxiao->xuantie->baiqing->jinwu->spirit_stone")

    tag_path = ROOT / "src/main/resources/data/minecraft/tags/item/swords.json"
    if not tag_path.is_file():
        errors.append("qingfeng_sword_tag_missing")
    else:
        try:
            tag = load_json(tag_path)
        except ValueError as exc:
            errors.append(str(exc))
        else:
            values = tag.get("values", [])
            if tag.get("replace") is not False or not isinstance(values, list):
                errors.append("qingfeng_sword_tag_contract")
                values = []
            for item_id, _, _, _, error_key, _, _ in SWORD_CONTRACTS:
                if f"yuanxian:{item_id}" not in values:
                    errors.append(f"{error_key}_sword_tag_contract")


def validate_qingfeng_recipe(errors: list[str]) -> None:
    recipe_path = ROOT / "src/main/resources/data/yuanxian/recipe/qingfeng_sword.json"
    if not recipe_path.is_file():
        errors.append("qingfeng_recipe_missing")
        return

    try:
        recipe = load_json(recipe_path)
    except ValueError as exc:
        errors.append(str(exc))
        return
    expected_pattern = ["D", "D", "S"]
    if (recipe.get("type") != "minecraft:crafting_shaped"
            or recipe.get("pattern") != expected_pattern
            or recipe.get("key", {}).get("D", {}).get("item") != "minecraft:diamond"
            or recipe.get("key", {}).get("S", {}).get("item") != "minecraft:stick"
            or recipe.get("result", {}).get("id") != "yuanxian:qingfeng_sword"):
        errors.append("qingfeng_recipe_contract")


def validate() -> list[str]:
    errors: list[str] = []
    items = registered_items()
    block_items = registered_block_items()
    blocks = registered_blocks()
    lang = load_json(LANG)
    zh_lang = load_json(ZH_LANG)
    items_text = MOD_ITEMS.read_text(encoding="utf-8")
    catalog = load_json(ROOT / "src/main/resources/data/yuanxian/lord_manors/catalog.json")
    components = {bank["id"]: bank for bank in catalog["banks"]}
    for ident, bank in components.items():
        palette = bank.get("palette", {})
        if len(bank["profiles"]) != 32 or not palette:
            errors.append(f"incomplete_component_bank:{ident}")
        for profile in bank["profiles"]:
            for box in profile["boxes"]:
                if box[6] not in palette:
                    errors.append(f"missing_component_surface:{ident}:{box[6]}")
        for spec in palette.values():
            texture = spec["texture"].removeprefix("yuanxian:")
            if not (ASSET_ROOT / "textures" / (texture + ".png")).is_file():
                errors.append(f"missing_component_texture:{ident}:{texture}")
    rockery_text = ROCKERY_BLOCK.read_text(encoding="utf-8") if ROCKERY_BLOCK.exists() else ""

    if not items:
        errors.append("no_registered_items")

    for item_id in sorted(items):
        item_model = ASSET_ROOT / "models" / "item" / f"{item_id}.json"
        if item_id in components:
            if item_model.exists():
                errors.append(f"duplicate_component_model:{item_id}")
        elif not item_model.exists():
            errors.append(f"missing_item_model:{item_model.relative_to(ROOT)}")
        else:
            validate_model(item_model, errors)

        item_key = f"item.yuanxian.{item_id}"
        block_key = f"block.yuanxian.{item_id}"
        # 新内容以中文为准；兼容少量历史英文调试物品，武器专属合同另行检查。
        if item_key not in zh_lang and block_key not in zh_lang and item_key not in lang and block_key not in lang:
            errors.append(f"missing_lang:{item_key}|{block_key}")

    for item_id in sorted(block_items):
        if item_id not in blocks:
            errors.append(f"missing_block_registration:{item_id}")
        blockstate = ASSET_ROOT / "blockstates" / f"{item_id}.json"
        if item_id in components:
            if blockstate.exists():
                errors.append(f"duplicate_component_state:{item_id}")
            continue
        if not blockstate.exists():
            errors.append(f"missing_blockstate:{blockstate.relative_to(ROOT)}")
        else:
            try:
                blockstate_data = load_json(blockstate)
            except ValueError as exc:
                errors.append(str(exc))
            else:
                variants = blockstate_data.get("variants", {})
                if not isinstance(variants, dict) or not variants:
                    errors.append(f"missing_blockstate_variants:{blockstate.relative_to(ROOT)}")

    if "rockery_block" in block_items:
        if "getCloneItemStack(" not in rockery_text or "ROCKERY_BLOCK_ITEM.get()" not in rockery_text:
            errors.append("missing_pick_block_clone:yuanxian:rockery_block")

    validate_swords(items_text, lang, zh_lang, errors)
    validate_qingfeng_recipe(errors)

    if (ROOT / "equipment/materials.json").is_file():
        try:
            from tools.equipment.validate import validate_resources
        except ModuleNotFoundError:
            from equipment.validate import validate_resources
        errors.extend(validate_resources(ROOT))

    return errors


def main() -> int:
    errors = validate()
    if errors:
        for error in errors:
            print(error)
        return 1
    print("mod item validation passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
