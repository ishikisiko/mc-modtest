#!/usr/bin/env python3
"""Validate the Yuanxian custom entities and their pack resources.

Two routes: the vanilla-model `yuanxian:simple_fox`, checked against its pinned contract and UV
evidence, and every beast listed in `data/yuanxian/beast/index.json` (BeastEntity subclasses with
data-driven moves and generated model/animation/texture files), checked generically: server data
invariants, client asset files and their cross-file rules, the Entity Contract against the data
file and Java registration, resources, side safety, and the combat package staying beast-neutral.
Standard library only; tuned numbers are read from the data file, never pinned here.
"""

from __future__ import annotations

import argparse
from functools import cache
import math
import hashlib
import json
import re
import struct
import sys
import zlib
from pathlib import Path
from typing import Any


ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))
JAVA_ROOT = "src/main/java/com/example/yuanxian"
RESOURCE_ROOT = "src/main/resources"
BEAST_INDEX = "data/yuanxian/beast/index.json"
TICKS_PER_SECOND = 20
CLIP_LENGTH_TOLERANCE = 1.0e-4
RESERVED_CLIPS = ("idle", "walk", "run")
NPC_CLIPS = ("idle", "walk")
NPCGEN_BUILD = "tools/npcgen/build.py"
NPCGEN_DEFS = "tools/npcgen/defs"
NPC_LOOK_DEFAULT = "default"
# The humanoid body every look of an NPC keeps (NpcModel, animateWalk and the avatar cells rely on it);
# a look may add bones (a ponytail, a drape), never drop one of these.
NPC_BODY_BONES = frozenset({"root", "body", "head", "arm_right", "arm_left", "forearm_right", "forearm_left",
                            "leg_right", "leg_left", "hair_back"})
NAME_PATTERN = re.compile(r"^[a-z0-9_]+$")
ID_PATTERN = re.compile(r"^[a-z0-9_.-]+:[a-z0-9_./-]+$")
# Field sets of schema 1 (mirroring BeastDataLoader, BeastModelFile, BeastAnimationFile).
BEAST_FIELDS = {"schema", "entity", "attributes", "chase", "stagger", "moves"}
BEAST_ATTRIBUTE_RULES = {
    "max_health": "positive",
    "attack_damage": "non_negative",
    "movement_speed": "positive",
    "follow_range": "positive",
    "armor": "non_negative",
    "knockback_resistance": "fraction",
    "step_height": "non_negative",
}
BEAST_CHASE_FIELDS = {"speed_modifier", "move_gap_ticks", "cancelled_cooldown_ticks"}
BEAST_MOVE_FIELDS = {
    "id", "animation", "total_ticks", "windup_ticks", "turn_lock_tick", "active_ticks", "immune_ticks",
    "damage_multiplier", "maximum_targets", "use_range", "cooldown_ticks", "weight", "lunge", "hit", "knockback",
}
BEAST_LUNGE_FIELDS = {"tick", "forward_min", "forward_max", "up"}
BEAST_HIT_FIELDS = {"forward", "half_width", "height"}
BEAST_KNOCKBACK_FIELDS = {"strength", "lift"}
MODEL_FIELDS = {"schema", "id", "texture", "look", "shadow_radius", "bones"}
MODEL_OPTIONAL_FIELDS = {"scale", "surface_mesh"}
BONE_FIELDS = {"name", "parent", "pivot", "rotation", "cubes"}
CUBE_FIELDS = {"origin", "size", "uv", "inflate", "mirror"}
ANIMATION_FIELDS = {"schema", "id", "clips"}
CLIP_FIELDS = {"length", "loop", "channels"}
CHANNEL_FIELDS = {"bone", "target", "keyframes"}
KEYFRAME_FIELDS = {"time", "value", "interp"}
CHANNEL_TARGETS = {"rotation", "position", "scale"}
INTERPOLATIONS = {"linear", "catmullrom"}


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def load_json(path: Path) -> Any:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        raise ValueError(f"{path}: invalid JSON: {exc}") from exc


def _paeth(a: int, b: int, c: int) -> int:
    estimate = a + b - c
    distance_a = abs(estimate - a)
    distance_b = abs(estimate - b)
    distance_c = abs(estimate - c)
    if distance_a <= distance_b and distance_a <= distance_c:
        return a
    return b if distance_b <= distance_c else c


def read_png_rgba(path: Path) -> tuple[int, int, bytes]:
    data = path.read_bytes()
    if not data.startswith(b"\x89PNG\r\n\x1a\n"):
        raise ValueError(f"{path}: not a PNG")

    offset = 8
    width = height = None
    color_type = None
    channels = None
    idat = bytearray()
    while offset < len(data):
        length = struct.unpack(">I", data[offset:offset + 4])[0]
        chunk_type = data[offset + 4:offset + 8]
        payload = data[offset + 8:offset + 8 + length]
        offset += 12 + length
        if chunk_type == b"IHDR":
            width, height, bit_depth, color_type, _compression, _filter, interlace = struct.unpack(
                ">IIBBBBB", payload
            )
            channels = {0: 1, 2: 3, 4: 2, 6: 4}.get(color_type)
            if bit_depth != 8 or channels is None or interlace != 0:
                raise ValueError(f"{path}: expected non-interlaced 8-bit grayscale/RGB/RGBA PNG")
        elif chunk_type == b"IDAT":
            idat.extend(payload)
        elif chunk_type == b"IEND":
            break

    if width is None or height is None or color_type is None or channels is None:
        raise ValueError(f"{path}: missing IHDR")

    raw = zlib.decompress(bytes(idat))
    stride = width * channels
    expected = height * (stride + 1)
    if len(raw) != expected:
        raise ValueError(f"{path}: unexpected decompressed byte count {len(raw)} != {expected}")

    decoded = bytearray()
    previous = bytearray(stride)
    cursor = 0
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
        decoded.extend(scanline)
        previous = scanline

    rgba = bytearray()
    for index in range(0, len(decoded), channels):
        pixel = decoded[index:index + channels]
        if color_type == 0:
            rgba.extend((pixel[0], pixel[0], pixel[0], 255))
        elif color_type == 2:
            rgba.extend((pixel[0], pixel[1], pixel[2], 255))
        elif color_type == 4:
            rgba.extend((pixel[0], pixel[0], pixel[0], pixel[1]))
        else:
            rgba.extend(pixel)
    return width, height, bytes(rgba)


def require_text(path: Path, needles: list[str], errors: list[str]) -> str:
    if not path.is_file():
        errors.append(f"missing_file:{path}")
        return ""
    text = path.read_text(encoding="utf-8")
    for needle in needles:
        if needle not in text:
            errors.append(f"missing_text:{path}:{needle}")
    return text


def require_json(path: Path, errors: list[str]) -> Any:
    if not path.is_file():
        errors.append(f"missing_file:{path}")
        return {}
    try:
        return load_json(path)
    except ValueError as exc:
        errors.append(str(exc))
        return {}


def validate_texture(root: Path, errors: list[str]) -> dict[str, Any]:
    texture_path = root / "src/main/resources/assets/yuanxian/textures/entity/simple_fox/simple_fox.png"
    mask_path = root / "art/entities/simple_fox/uv_islands_mask.png"
    result: dict[str, Any] = {"texture": str(texture_path.relative_to(root))}
    if not texture_path.is_file() or not mask_path.is_file():
        if not texture_path.is_file():
            errors.append(f"missing_file:{texture_path}")
        if not mask_path.is_file():
            errors.append(f"missing_file:{mask_path}")
        return result

    try:
        width, height, texture = read_png_rgba(texture_path)
        mask_width, mask_height, mask = read_png_rgba(mask_path)
    except ValueError as exc:
        errors.append(str(exc))
        return result

    if (width, height) != (48, 32):
        errors.append(f"invalid_texture_dimensions:{width}x{height}")
    if (mask_width, mask_height) != (width, height):
        errors.append(f"mask_dimension_mismatch:{mask_width}x{mask_height}:{width}x{height}")
        return result

    texture_used: set[int] = set()
    mask_used: set[int] = set()
    colors: set[tuple[int, int, int]] = set()
    non_binary_alpha = 0
    uncleared_transparent = 0
    for pixel in range(width * height):
        base = pixel * 4
        red, green, blue, alpha = texture[base:base + 4]
        mask_red, mask_green, mask_blue, mask_alpha = mask[base:base + 4]
        if alpha:
            texture_used.add(pixel)
            colors.add((red, green, blue))
        elif red or green or blue:
            uncleared_transparent += 1
        if alpha not in (0, 255):
            non_binary_alpha += 1
        if mask_alpha and (mask_red or mask_green or mask_blue):
            mask_used.add(pixel)

    if texture_used != mask_used:
        errors.append(
            f"texture_mask_coverage_mismatch:texture={len(texture_used)}:mask={len(mask_used)}"
        )
    if len(mask_used) != 998:
        errors.append(f"unexpected_fox_uv_coverage:{len(mask_used)}")
    if non_binary_alpha:
        errors.append(f"non_binary_texture_alpha:{non_binary_alpha}")
    if uncleared_transparent:
        errors.append(f"uncleared_transparent_texels:{uncleared_transparent}")
    if len(colors) > 32:
        errors.append(f"texture_palette_too_large:{len(colors)}")

    result.update(
        {
            "dimensions": [width, height],
            "used_texels": len(texture_used),
            "mask_texels": len(mask_used),
            "opaque_colors": len(colors),
            "binary_alpha": non_binary_alpha == 0,
            "transparent_rgb_cleared": uncleared_transparent == 0,
        }
    )
    return result


def validate_simple_fox(root: Path, errors: list[str]) -> dict[str, Any]:
    """The vanilla-route fox: pinned contract, registration, resources, spawning, UV evidence."""
    java_root = root / "src/main/java/com/example/yuanxian"
    resource_root = root / "src/main/resources"
    asset_root = resource_root / "assets/yuanxian"
    data_root = resource_root / "data/yuanxian"

    contract = require_text(
        root / "genops/contracts/entities/simple_fox.yaml",
        [
            "resource_location: yuanxian:simple_fox",
            "route: vanilla",
            "base_texture: yuanxian:textures/entity/simple_fox/simple_fox.png",
            "final_texture_size:",
            "width: 48",
            "height: 32",
            "working_texture_size:",
            "uv_face_map: art/entities/simple_fox/texture_faces.json",
            "native_texture_patches: art/entities/simple_fox/texture_patches.json",
            "natural: true",
            "placement: no_restrictions",
            "human_verdict_status: accepted",
        ],
        errors,
    )
    if "custom_state:" not in contract or "statement: SimpleFox adds no custom" not in contract:
        errors.append("contract_missing_explicit_custom_state_boundary")

    require_text(
        java_root / "entity/ModEntities.java",
        ["ENTITY_TYPES.register(\"simple_fox\"", ".sized(0.6F, 0.7F)", ".clientTrackingRange(8)"],
        errors,
    )
    require_text(
        java_root / "entity/ModEntityEvents.java",
        [
            "EntityAttributeCreationEvent",
            "RegisterSpawnPlacementsEvent",
            "SpawnPlacementTypes.NO_RESTRICTIONS",
            "Heightmap.Types.MOTION_BLOCKING_NO_LEAVES",
            "Operation.REPLACE",
        ],
        errors,
    )
    require_text(
        java_root / "entity/SimpleFoxEntity.java",
        ["extends Fox", "getBreedOffspring", "ModEntities.SIMPLE_FOX.get().create"],
        errors,
    )
    require_text(java_root / "YuanxianMod.java", ["ModEntities.register(modEventBus)"], errors)
    require_text(
        java_root / "client/entity/SimpleFoxRenderer.java",
        ["extends FoxRenderer", "textures/entity/simple_fox/simple_fox.png"],
        errors,
    )
    require_text(
        java_root / "client/YuanxianClient.java",
        ["EntityRenderersEvent.RegisterRenderers", "SimpleFoxRenderer::new"],
        errors,
    )

    common_sources = [java_root / "YuanxianMod.java", *sorted((java_root / "entity").glob("*.java"))]
    for path in common_sources:
        if path.is_file() and "net.minecraft.client" in path.read_text(encoding="utf-8"):
            errors.append(f"client_import_in_common_source:{path.relative_to(root)}")

    require_text(
        java_root / "item/ModItems.java",
        ["DeferredSpawnEggItem", "SIMPLE_FOX_SPAWN_EGG", "output.accept(SIMPLE_FOX_SPAWN_EGG.get())"],
        errors,
    )

    item_model = require_json(asset_root / "models/item/simple_fox_spawn_egg.json", errors)
    if item_model.get("parent") != "minecraft:item/template_spawn_egg":
        errors.append("invalid_spawn_egg_model_parent")

    for locale, expected in (
        ("en_us", ("Simple Fox", "Simple Fox Spawn Egg")),
        ("zh_cn", ("简易狐狸", "简易狐狸生成蛋")),
    ):
        lang = require_json(asset_root / f"lang/{locale}.json", errors)
        if lang.get("entity.yuanxian.simple_fox") != expected[0]:
            errors.append(f"invalid_entity_translation:{locale}")
        if lang.get("item.yuanxian.simple_fox_spawn_egg") != expected[1]:
            errors.append(f"invalid_spawn_egg_translation:{locale}")

    loot = require_json(data_root / "loot_table/entities/simple_fox.json", errors)
    if loot.get("type") != "minecraft:entity" or loot.get("pools") != []:
        errors.append("invalid_simple_fox_loot_table")

    biome_tag = require_json(data_root / "tags/worldgen/biome/has_simple_fox.json", errors)
    if biome_tag.get("replace") is not False or biome_tag.get("values") != ["#minecraft:is_taiga"]:
        errors.append("invalid_simple_fox_biome_tag")

    modifier = require_json(data_root / "neoforge/biome_modifier/add_simple_fox_spawns.json", errors)
    spawner = modifier.get("spawners", {}) if isinstance(modifier, dict) else {}
    if modifier.get("type") != "neoforge:add_spawns":
        errors.append("invalid_simple_fox_biome_modifier_type")
    if modifier.get("biomes") != "#yuanxian:has_simple_fox":
        errors.append("invalid_simple_fox_biome_modifier_tag")
    if not isinstance(spawner, dict) or spawner != {
        "type": "yuanxian:simple_fox",
        "weight": 8,
        "minCount": 1,
        "maxCount": 2,
    }:
        errors.append("invalid_simple_fox_spawner")

    uv_truth = require_json(root / "art/entities/simple_fox/uv_truth.json", errors)
    if uv_truth and uv_truth.get("canvas") != {"width": 48, "height": 32}:
        errors.append("invalid_simple_fox_uv_truth_canvas")
    face_map = require_json(root / "art/entities/simple_fox/texture_faces.json", errors)
    faces = face_map.get("faces", []) if isinstance(face_map, dict) else []
    if face_map and (
        face_map.get("canvas") != {"width": 48, "height": 32}
        or len(faces) != 48
        or len({face.get("id") for face in faces if isinstance(face, dict)}) != 48
    ):
        errors.append("invalid_simple_fox_face_map")
    patches = require_json(root / "art/entities/simple_fox/texture_patches.json", errors)
    if patches and (
        patches.get("canvas") != {"width": 48, "height": 32}
        or {patch.get("face") for patch in patches.get("patches", []) if isinstance(patch, dict)}
        != {"head.north", "muzzle.north"}
    ):
        errors.append("invalid_simple_fox_native_texture_patches")
    provenance = require_json(root / "art/entities/simple_fox/art_provenance.json", errors)
    imagegen = provenance.get("imagegen", {}) if isinstance(provenance, dict) else {}
    if provenance and (
        "gpt_image" in provenance
        or imagegen.get("generator") != "codex_builtin_imagegen"
        or imagegen.get("direct_api") is not False
        or imagegen.get("concept_generation", {}).get("status") != "executed"
        or imagegen.get("atlas_edit", {}).get("status") not in {"adopted", "rejected"}
        or imagegen.get("deterministic_composite", {}).get("protected_pixels_changed") != 0
    ):
        errors.append("invalid_simple_fox_imagegen_provenance")
    concept_path = root / "art/entities/simple_fox/references/concept_builtin.png"
    concept_record = imagegen.get("concept_generation", {}) if isinstance(imagegen, dict) else {}
    if not concept_path.is_file():
        errors.append(f"missing_file:{concept_path}")
    elif concept_record.get("output_sha256") != sha256_file(concept_path):
        errors.append("simple_fox_concept_hash_mismatch")

    return validate_texture(root, errors)


# ---------------------------------------------------------------------------------------------
# Beasts: pure checks over parsed files (unit tested on mutated copies), then the file-system pass.
# ---------------------------------------------------------------------------------------------

def is_number(value: Any) -> bool:
    return isinstance(value, (int, float)) and not isinstance(value, bool)


def is_int(value: Any) -> bool:
    return isinstance(value, int) and not isinstance(value, bool)


def number_pair(value: Any) -> bool:
    return isinstance(value, list) and len(value) == 2 and all(is_number(v) for v in value)


def int_pair(value: Any) -> bool:
    return isinstance(value, list) and len(value) == 2 and all(is_int(v) for v in value)


def vec3(value: Any) -> bool:
    return isinstance(value, list) and len(value) == 3 and all(is_number(v) for v in value)


def split_id(entity_id: str) -> tuple[str, str]:
    namespace, _, path = entity_id.partition(":")
    return namespace, path


def constant_name(name: str) -> str:
    return name.upper()


def class_name(name: str) -> str:
    return "".join(part.capitalize() for part in name.split("_")) + "Entity"


def _fields(obj: Any, path: str, allowed: set[str], errors: list[str]) -> bool:
    """Exactly ``allowed`` keys (BeastDataLoader rejects unknown and missing fields alike)."""
    if not isinstance(obj, dict):
        errors.append(f"not_an_object:{path}")
        return False
    for key in sorted(set(obj) - allowed):
        errors.append(f"unknown_field:{path}.{key}" if path else f"unknown_field:{key}")
    for key in sorted(allowed - set(obj)):
        errors.append(f"missing_field:{path}.{key}" if path else f"missing_field:{key}")
    return allowed <= set(obj)


def _rule(value: Any, rule: str) -> bool:
    if not is_number(value):
        return False
    if rule == "positive":
        return value > 0
    if rule == "non_negative":
        return value >= 0
    return 0 <= value <= 1  # fraction


def check_beast_index(index: Any) -> tuple[list[str], list[str]]:
    """(errors, listed beast ids) for ``data/yuanxian/beast/index.json``."""
    errors: list[str] = []
    if not _fields(index, "", {"schema", "beasts"}, errors):
        return errors, []
    if index["schema"] != 1:
        errors.append(f"unsupported_schema:{index['schema']}")
    beasts = index["beasts"]
    if not isinstance(beasts, list) or not all(isinstance(b, str) and ID_PATTERN.match(b) for b in beasts):
        errors.append("beasts_not_a_list_of_ids")
        return errors, []
    if len(set(beasts)) != len(beasts):
        errors.append("duplicate_beast_id")
    return errors, list(dict.fromkeys(beasts))


def check_beast_data(data: Any, entity_id: str) -> list[str]:
    """Schema-1 invariants of one beast data file (the rules BeastDataLoader enforces)."""
    errors: list[str] = []
    if not _fields(data, "", BEAST_FIELDS, errors):
        return errors
    if data["schema"] != 1:
        errors.append(f"unsupported_schema:{data['schema']}")
    if data["entity"] != entity_id:
        errors.append(f"entity_mismatch:{data['entity']}")

    attributes = data["attributes"]
    if _fields(attributes, "attributes", set(BEAST_ATTRIBUTE_RULES), errors):
        for name, rule in BEAST_ATTRIBUTE_RULES.items():
            if not _rule(attributes[name], rule):
                errors.append(f"invalid_attribute:{name}:{rule}")
    chase = data["chase"]
    if _fields(chase, "chase", BEAST_CHASE_FIELDS, errors):
        if not _rule(chase["speed_modifier"], "positive"):
            errors.append("invalid_chase:speed_modifier")
        for key in ("move_gap_ticks", "cancelled_cooldown_ticks"):
            if not is_int(chase[key]) or chase[key] < 0:
                errors.append(f"invalid_chase:{key}")
    stagger_clip = None
    if _fields(data["stagger"], "stagger", {"animation"}, errors):
        stagger_clip = data["stagger"]["animation"]
        if not isinstance(stagger_clip, str) or not NAME_PATTERN.match(stagger_clip):
            errors.append("invalid_clip_name:stagger.animation")
        elif stagger_clip in RESERVED_CLIPS:
            errors.append(f"reserved_clip:stagger.animation:{stagger_clip}")

    moves = data["moves"]
    if not isinstance(moves, list) or not moves:
        errors.append("moves_empty")
        return errors
    clips = set(RESERVED_CLIPS) | ({stagger_clip} if isinstance(stagger_clip, str) else set())
    move_ids: set[str] = set()
    for position, move in enumerate(moves):
        errors.extend(check_beast_move(move, f"moves[{position}]", move_ids, clips))
    return errors


@cache
def maneuver_kinds() -> frozenset[str]:
    # The runtime enum owns the vocabulary, including which phase each maneuver belongs to.
    source = (ROOT / JAVA_ROOT / "entity/beast/BeastManeuver.java").read_text(encoding="utf-8")
    constants = source.split("enum Kind {", 1)[1].split(";", 1)[0]
    return frozenset(item.strip().split("(", 1)[0].lower() for item in constants.split(","))


def check_maneuver(variant: Any, path: str) -> list[str]:
    if not isinstance(variant, dict) or not {"kind", "ticks", "distance"} <= variant.keys():
        return [f"invalid_maneuver:{path}"]
    timing = {"ticks", "prepare_ticks", "finish_ticks", "gap"}
    distances = {"distance", "height", "width", "near", "far", "angle"}
    kind = variant["kind"]
    if variant.keys() - timing - distances - {"kind"} or not isinstance(kind, str) or kind not in maneuver_kinds():
        return [f"invalid_maneuver_type:{path}"]
    if any(not is_int(variant[k]) or not 0 < variant[k] <= (1200 if k == "gap" else 100)
           for k in variant.keys() & timing):
        return [f"invalid_maneuver_timing:{path}"]
    if (any(not _rule(variant[k], "non_negative") or not math.isfinite(variant[k])
            for k in variant.keys() & distances)
            or variant.get("far", math.inf) < variant.get("near", 0) or variant.get("far") == 0
            or variant["distance"] > 32 or variant.get("angle", 0) > 180
            or max(variant.get("height", 0), variant.get("width", 0)) > 16):
        return [f"invalid_maneuver_distance:{path}"]
    if (kind in {"star_rise", "mist_rise", "ape_step", "uppercut", "vulture_arc"} and not variant.get("prepare_ticks")
            or kind in {"ice_dive", "root_drop", "vulture_arc", "star_rise", "mist_rise", "ape_step"}
            and not variant.get("finish_ticks")
            or kind in {"ice_dive", "fox_feint"} and variant["ticks"] < 2
            or kind == "cliff_climb" and variant["ticks"] < 4):
        return [f"incomplete_maneuver_phases:{path}"]
    return []


def check_beast_move(move: Any, path: str, move_ids: set[str], clips: set[str]) -> list[str]:
    errors: list[str] = []
    allowed = BEAST_MOVE_FIELDS
    if isinstance(move, dict) and "maneuver" in move:
        allowed = allowed | {"maneuver"}
        errors.extend(check_maneuver(move["maneuver"], path))
    if not _fields(move, path, allowed, errors):
        return errors
    move_id, clip = move["id"], move["animation"]
    if not isinstance(move_id, str) or not ID_PATTERN.match(move_id):
        errors.append(f"invalid_move_id:{path}")
    elif move_id in move_ids:
        errors.append(f"duplicate_move_id:{move_id}")
    else:
        move_ids.add(move_id)
    where = move_id if isinstance(move_id, str) else path
    if not isinstance(clip, str) or not NAME_PATTERN.match(clip):
        errors.append(f"invalid_clip_name:{where}")
    elif clip in clips:
        errors.append(f"clip_reserved_or_reused:{where}:{clip}")
    else:
        clips.add(clip)

    total = move["total_ticks"]
    if not is_int(total) or total <= 0:
        errors.append(f"invalid_total_ticks:{where}")
        return errors
    active, immune = move["active_ticks"], move["immune_ticks"]
    windup, lock = move["windup_ticks"], move["turn_lock_tick"]
    if not int_pair(active) or not 0 <= active[0] <= active[1] < total:
        errors.append(f"active_ticks_outside_move:{where}")
        return errors
    if not int_pair(immune) or not 0 <= immune[0] <= immune[1] < total:
        errors.append(f"immune_ticks_outside_move:{where}")
    if not is_int(windup) or not 0 <= windup <= active[0]:
        errors.append(f"windup_after_first_active_tick:{where}")
    elif not is_int(lock) or not 0 <= lock <= windup:
        errors.append(f"turn_lock_after_windup:{where}")
    if not _rule(move["damage_multiplier"], "positive"):
        errors.append(f"invalid_damage_multiplier:{where}")
    for key in ("maximum_targets", "weight"):
        if not is_int(move[key]) or move[key] <= 0:
            errors.append(f"invalid_{key}:{where}")
    if not is_int(move["cooldown_ticks"]) or move["cooldown_ticks"] < 0:
        errors.append(f"invalid_cooldown_ticks:{where}")
    use_range = move["use_range"]
    if not number_pair(use_range) or not 0 <= use_range[0] <= use_range[1]:
        errors.append(f"invalid_use_range:{where}")

    lunge = move["lunge"]
    if _fields(lunge, f"{path}.lunge", BEAST_LUNGE_FIELDS, errors):
        if not is_int(lunge["tick"]) or not (is_int(lock) and lock <= lunge["tick"] <= active[1]):
            errors.append(f"lunge_tick_outside_lock_to_last_active:{where}")
        if not all(_rule(lunge[k], "non_negative") for k in ("forward_min", "forward_max", "up")):
            errors.append(f"invalid_lunge_speed:{where}")
        elif lunge["forward_max"] < lunge["forward_min"]:
            errors.append(f"lunge_forward_max_below_min:{where}")
        elif lunge["forward_max"] > 4.0 or lunge["up"] > 1.5:  # BeastMoveDefinition.Lunge bounds
            errors.append(f"lunge_speed_above_bound:{where}")
    hit = move["hit"]
    if _fields(hit, f"{path}.hit", BEAST_HIT_FIELDS, errors):
        if not number_pair(hit["forward"]) or not hit["forward"][0] < hit["forward"][1]:
            errors.append(f"invalid_hit_forward:{where}")
        if not number_pair(hit["height"]) or not hit["height"][0] < hit["height"][1]:
            errors.append(f"invalid_hit_height:{where}")
        if not _rule(hit["half_width"], "positive"):
            errors.append(f"invalid_hit_half_width:{where}")
    knockback = move["knockback"]
    if _fields(knockback, f"{path}.knockback", BEAST_KNOCKBACK_FIELDS, errors):
        if not all(_rule(knockback[k], "non_negative") for k in ("strength", "lift")):
            errors.append(f"invalid_knockback:{where}")
    return errors


def check_beast_model(model: Any, entity_id: str) -> tuple[list[str], set[str]]:
    """(errors, bone names) of a schema-1 model file."""
    errors: list[str] = []
    present = MODEL_OPTIONAL_FIELDS & set(model) if isinstance(model, dict) else set()
    if not _fields(model, "", MODEL_FIELDS | present, errors):
        return errors, set()
    if "scale" in model and not _rule(model["scale"], "positive"):
        errors.append("invalid_scale")
    if model["schema"] != 1:
        errors.append(f"unsupported_schema:{model['schema']}")
    if model["id"] != entity_id:
        errors.append(f"id_mismatch:{model['id']}")
    texture = model["texture"]
    width = height = 0
    if _fields(texture, "texture", {"width", "height"}, errors):
        width, height = texture["width"], texture["height"]
        if not (is_int(width) and is_int(height) and width > 0 and height > 0):
            errors.append("invalid_texture_size")
            width = height = 0
    if not _rule(model["shadow_radius"], "non_negative"):
        errors.append("invalid_shadow_radius")
    names: list[str] = []
    bones = model["bones"]
    if not isinstance(bones, list) or not bones:
        errors.append("bones_empty")
        bones = []
    for position, bone in enumerate(bones):
        path = f"bones[{position}]"
        if not _fields(bone, path, BONE_FIELDS, errors):
            continue
        name, parent = bone["name"], bone["parent"]
        if not isinstance(name, str) or not NAME_PATTERN.match(name):
            errors.append(f"invalid_bone_name:{path}")
            continue
        if name in names:
            errors.append(f"duplicate_bone:{name}")
        if parent is not None and parent not in names:
            errors.append(f"parent_not_listed_before:{name}:{parent}")
        if not vec3(bone["pivot"]) or not vec3(bone["rotation"]):
            errors.append(f"invalid_bone_pose:{name}")
        for cube_index, cube in enumerate(bone["cubes"] if isinstance(bone["cubes"], list) else []):
            cube_path = f"{name}.cubes[{cube_index}]"
            if not _fields(cube, cube_path, CUBE_FIELDS, errors):
                continue
            uv = cube["uv"]
            if not (vec3(cube["origin"]) and vec3(cube["size"]) and is_number(cube["inflate"])
                    and isinstance(cube["mirror"], bool) and number_pair(uv)):
                errors.append(f"invalid_cube:{cube_path}")
            elif width and not (0 <= uv[0] < width and 0 <= uv[1] < height):
                errors.append(f"uv_outside_texture:{cube_path}")
        if not isinstance(bone["cubes"], list):
            errors.append(f"invalid_cubes:{name}")
        names.append(name)
    look = model["look"]
    if _fields(look, "look", {"bone", "max_yaw", "max_pitch"}, errors):
        if look["bone"] not in names:
            errors.append(f"look_bone_missing:{look['bone']}")
        if not (_rule(look["max_yaw"], "non_negative") and _rule(look["max_pitch"], "non_negative")):
            errors.append("invalid_look_limits")
    return errors, set(names)


def check_beast_surface(root: Path, entity_id: str, mesh_id: Any, bones: set[str]) -> list[str]:
    errors: list[str] = []
    namespace, _ = split_id(entity_id)
    if not isinstance(mesh_id, str) or not ID_PATTERN.fullmatch(mesh_id) or ".." in mesh_id:
        return ["invalid_surface_mesh_id"]
    ns, path = split_id(mesh_id)
    if ns != namespace or not path.startswith("beast/") or not path.endswith(".json"):
        return ["invalid_surface_mesh_path"]
    mesh = require_json(root / RESOURCE_ROOT / f"assets/{ns}/{path}", errors)
    lod = isinstance(mesh, dict) and ("far_parts" in mesh or "far_distance" in mesh)
    fields = {"schema", "id", "parts"}
    if lod:
        fields.update({"far_distance", "far_parts"})
    if not _fields(mesh, "surface_mesh", fields, errors):
        return errors
    if mesh["id"] != entity_id or mesh["schema"] != 1:
        return errors + ["invalid_surface_mesh_header"]
    if lod and not (is_number(mesh["far_distance"]) and 0 < mesh["far_distance"] <= 256):
        errors.append("invalid_surface_far_distance")
    total = _check_surface_parts(mesh["parts"], bones, lod, errors)
    if lod:
        total += _check_surface_parts(mesh["far_parts"], bones, True, errors)
    if total > 8192:
        errors.append(f"surface_face_count_over_limit:{total}")
    return errors


def _check_surface_parts(parts: Any, bones: set[str], quads: bool, errors: list[str]) -> int:
    if not isinstance(parts, list) or not parts:
        errors.append("invalid_surface_mesh_header")
        return 0
    kind = "quads" if quads else "triangles"
    fields = {"bone", "quads", "glow"} if quads else {"bone", "triangles"}
    total = 0
    visited = set()
    for part in parts:
        if not _fields(part, "surface_part", fields, errors):
            continue
        name, faces = part["bone"], part[kind]
        if not isinstance(name, str) or name not in bones or name in visited:
            errors.append("invalid_surface_bone")
            continue
        visited.add(name)
        if not isinstance(faces, list) or not faces:
            errors.append(f"empty_surface_bone:{name}")
            continue
        total += len(faces) * (2 if quads else 1)
        if quads:
            glow = part["glow"]
            if not (isinstance(glow, list) and all(is_int(i) and 0 <= i < len(faces) for i in glow)
                    and glow == sorted(set(glow))):
                errors.append(f"invalid_surface_glow:{name}")
        for face in faces:
            if not isinstance(face, list) or len(face) != (20 if quads else 15) or not all(is_number(v) for v in face):
                errors.append(f"invalid_surface_face:{name}")
                break
            if any(not (0 <= v <= 1 if i % 5 >= 3 else -256 <= v <= 256) for i, v in enumerate(face)):
                errors.append(f"surface_face_outside_bounds:{name}")
                break
            first = _face_normal(face, 5, 10)
            second = _face_normal(face, 10, 15) if quads else first
            if not first or not second:
                errors.append(f"degenerate_surface_face:{name}")
                break
            if quads and sum(a*b for a, b in zip(first, second)) < .9999:
                errors.append(f"invalid_surface_quad:{name}")
                break
    return total


def _face_normal(face, b, c):
    ax, ay, az = (face[i+b] - face[i] for i in range(3))
    bx, by, bz = (face[i+c] - face[i] for i in range(3))
    normal = (ay*bz-az*by, az*bx-ax*bz, ax*by-ay*bx)
    length = sum(v*v for v in normal)**.5
    return tuple(v/length for v in normal) if length >= 1e-7 else None


def check_beast_animations(animations: Any, entity_id: str, bones: set[str], data: Any,
                           looping: tuple[str, ...] = RESERVED_CLIPS) -> list[str]:
    """Schema-1 clips plus the cross-file rules ``BeastAnimationFile.check`` enforces: the
    ``looping`` clips exist and loop, and ``data`` (a beast's server data, or None) names the rest."""
    errors: list[str] = []
    if not _fields(animations, "", ANIMATION_FIELDS, errors):
        return errors
    if animations["schema"] != 1:
        errors.append(f"unsupported_schema:{animations['schema']}")
    if animations["id"] != entity_id:
        errors.append(f"id_mismatch:{animations['id']}")
    clips = animations["clips"]
    if not isinstance(clips, dict):
        return errors + ["clips_not_an_object"]
    for name, clip in clips.items():
        if not NAME_PATTERN.match(name):
            errors.append(f"invalid_clip_name:{name}")
        if not _fields(clip, f"clips.{name}", CLIP_FIELDS, errors):
            continue
        length = clip["length"]
        if not _rule(length, "positive") or not isinstance(clip["loop"], bool):
            errors.append(f"invalid_clip_header:{name}")
            continue
        for channel_index, channel in enumerate(clip["channels"] if isinstance(clip["channels"], list) else []):
            path = f"clips.{name}.channels[{channel_index}]"
            if not _fields(channel, path, CHANNEL_FIELDS, errors):
                continue
            if channel["bone"] not in bones:
                errors.append(f"channel_bone_missing:{name}:{channel['bone']}")
            if channel["target"] not in CHANNEL_TARGETS:
                errors.append(f"invalid_channel_target:{name}:{channel['target']}")
            keyframes = channel["keyframes"]
            if not isinstance(keyframes, list) or not keyframes:
                errors.append(f"channel_without_keyframes:{path}")
                continue
            for keyframe in keyframes:
                if not _fields(keyframe, f"{path}.keyframe", KEYFRAME_FIELDS, errors):
                    break
                if (not is_number(keyframe["time"]) or not 0 <= keyframe["time"] <= length + CLIP_LENGTH_TOLERANCE
                        or not vec3(keyframe["value"]) or keyframe["interp"] not in INTERPOLATIONS):
                    errors.append(f"invalid_keyframe:{path}")
                    break

    def require(name: str, loop: bool) -> dict | None:
        clip = clips.get(name)
        if not isinstance(clip, dict):
            errors.append(f"missing_clip:{name}")
            return None
        if clip.get("loop") is not loop:
            errors.append(f"clip_loop_must_be_{str(loop).lower()}:{name}")
        return clip

    for name in looping:
        require(name, True)
    if isinstance(data, dict):
        stagger = data.get("stagger", {}).get("animation") if isinstance(data.get("stagger"), dict) else None
        if isinstance(stagger, str):
            require(stagger, False)
        for move in data.get("moves", []) if isinstance(data.get("moves"), list) else []:
            if not isinstance(move, dict) or not isinstance(move.get("animation"), str):
                continue
            clip = require(move["animation"], False)
            total = move.get("total_ticks")
            if clip is not None and is_int(total) and is_number(clip.get("length")):
                expected = total / TICKS_PER_SECOND
                if abs(clip["length"] - expected) > CLIP_LENGTH_TOLERANCE:
                    errors.append(f"move_clip_length:{move['animation']}:{clip['length']}!={expected}")
    return errors


def yaml_block(text: str, key: str) -> str:
    """The indented lines under a top-level ``key:`` of a block-style YAML file ('' when absent)."""
    lines = text.splitlines()
    for start, line in enumerate(lines):
        if line.rstrip() == f"{key}:":
            block = []
            for following in lines[start + 1:]:
                if following and not following[0].isspace() and not following.startswith("#"):
                    break
                block.append(following)
            return "\n".join(block)
    return ""


def yaml_scalar(block: str, key: str) -> str | None:
    """The first ``key: value`` scalar in ``block`` (quotes stripped)."""
    match = re.search(rf"^\s*{re.escape(key)}:[ \t]*(\S[^\n]*?)\s*$", block, re.MULTILINE)
    return match.group(1).strip("\"'") if match else None


def check_beast_contract(contract: str, entity_id: str, data: Any, lang: dict[str, dict]) -> list[str]:
    """The contract names what the data file and language files hold, without repeating numbers."""
    errors: list[str] = []
    namespace, name = split_id(entity_id)
    entity = yaml_block(contract, "entity")
    if yaml_scalar(entity, "resource_location") != entity_id:
        errors.append("contract_resource_location")
    if yaml_scalar(entity, "temperament") not in {"hostile", "neutral", "passive", "boss"}:
        errors.append("contract_temperament")
    if yaml_scalar(yaml_block(contract, "data_sources"), "server_data") != f"data/{namespace}/beast/{name}.json":
        errors.append("contract_server_data_path")
    for locale in ("en_us", "zh_cn"):
        expected = lang.get(locale, {}).get(f"entity.{namespace}.{name}")
        if yaml_scalar(entity, locale) != expected:
            errors.append(f"contract_display_name_differs_from_lang:{locale}")
    attributes = yaml_block(contract, "attributes")
    if not isinstance(data, dict):
        return errors
    if isinstance(data.get("attributes"), dict):
        listed = set(re.findall(r"^\s*-\s+([a-z_]+)\s*$", attributes, re.MULTILINE))
        if listed != set(data["attributes"]):
            errors.append(f"contract_attribute_names:{sorted(listed ^ set(data['attributes']))}")
        if re.search(r"^\s*(max_health|movement_speed|follow_range|attack_damage):\s*[-\d.]", attributes, re.MULTILINE):
            errors.append("contract_repeats_tuned_attribute_values")
    behavior = yaml_block(contract, "behavior")
    moves = [m for m in data.get("moves", []) if isinstance(m, dict)] if isinstance(data.get("moves"), list) else []
    listed_moves = set(re.findall(r"^\s*-\s+id:\s*([a-z0-9_.-]+:[a-z0-9_./-]+)\s*$", behavior, re.MULTILINE))
    if listed_moves != {m.get("id") for m in moves}:
        errors.append("contract_move_ids_differ_from_data")
    behavior_clips = set(re.findall(r"^\s*animation:\s*([a-z0-9_]+)\s*$", behavior, re.MULTILINE))
    stagger = data.get("stagger", {}).get("animation") if isinstance(data.get("stagger"), dict) else None
    if behavior_clips != {m.get("animation") for m in moves} | {stagger}:
        errors.append("contract_move_clips_differ_from_data")
    rendering_clips = set(re.findall(r"^\s*-\s+id:\s*([a-z0-9_]+)\s*$", yaml_block(contract, "rendering"), re.MULTILINE))
    needed = set(RESERVED_CLIPS) | {m.get("animation") for m in moves} | {stagger}
    if not needed <= rendering_clips:
        errors.append(f"contract_rendering_clips_missing:{sorted(needed - rendering_clips)}")
    if yaml_scalar(yaml_block(contract, "acceptance"), "human_verdict_status") is None:
        errors.append("contract_missing_human_verdict_status")
    return errors


def scan_sources(paths: list[Path], needles: list[str], root: Path, code: str) -> list[str]:
    """``code:<file>:<needle>`` for every needle found in a source file."""
    errors = []
    for path in paths:
        if not path.is_file():
            continue
        text = path.read_text(encoding="utf-8")
        for needle in needles:
            if needle in text:
                errors.append(f"{code}:{path.relative_to(root)}:{needle}")
    return errors


def float_literal(text: str, pattern: str) -> float | None:
    match = re.search(pattern, text)
    return float(match.group(1)) if match else None


def registration_block(text: str, name: str) -> str:
    """The ``ENTITY_TYPES.register("<name>", ...)`` call up to its ``.build(``."""
    start = text.find(f'ENTITY_TYPES.register("{name}"')
    if start < 0:
        return ""
    end = text.find(".build(", start)
    return text[start:end if end > 0 else len(text)]


def check_entity_registration(root: Path, entity_id: str, contract: str) -> list[str]:
    """``ModEntities`` against the contract's pinned size, eye height, tracking range and category."""
    _, name = split_id(entity_id)
    const = constant_name(name)
    found: list[str] = []
    entities_text = require_text(root / JAVA_ROOT / "entity/ModEntities.java",
                                 [f"EntityType<{class_name(name)}>> {const} ="], found)
    block = registration_block(entities_text, name)
    physical = yaml_block(contract, "physical")
    if not block:
        found.append(f"entity_type_not_registered:{name}")
        return found
    source = yaml_scalar(physical, "collider_source")
    fields = [("client_tracking_range", r"\.clientTrackingRange\((\d+)\)")]
    if source:
        ns, _ = split_id(entity_id)
        expected = f"data/{ns}/beast/{name}_boss.json"
        if source != expected + "#body":
            found.append("physical_collider_source_invalid")
        else:
            data = require_json(root / RESOURCE_ROOT / expected, found)
            body = data.get("body", {}) if isinstance(data, dict) else {}
            if not isinstance(body, dict) or not all(_rule(body.get(key), "positive")
                                                     for key in ("width", "height", "eye_height")):
                found.append("physical_collider_values_missing")
        for token in (f"{class_name(name)}.rules().body()", ".sized(body.width(), body.height())", ".eyeHeight(body.eyeHeight())"):
            if token not in block:
                found.append(f"registration_missing_collider_source:{token}")
    else:
        fields[0:0] = [("width", r"\.sized\(([\d.]+)F,"), ("height", r"\.sized\([\d.]+F,\s*([\d.]+)F\)"),
                       ("eye_height", r"\.eyeHeight\(([\d.]+)F\)")]
    for field, pattern in fields:
        declared, registered = yaml_scalar(physical, field), float_literal(block, pattern)
        if declared is None or registered is None or float(declared) != registered:
            found.append(f"registration_differs_from_contract:{field}:{registered}!={declared}")
    category = yaml_scalar(yaml_block(contract, "entity"), "mob_category")
    if f"MobCategory.{(category or '').upper()}" not in block:
        found.append(f"registration_mob_category_differs_from_contract:{category}")
    return found


def check_spawn_egg(root: Path, entity_id: str, contract: str) -> list[str]:
    """The spawn egg item, its creative-tab entry and its colours against the contract."""
    _, name = split_id(entity_id)
    const = constant_name(name)
    found: list[str] = []
    items_text = require_text(root / JAVA_ROOT / "item/ModItems.java",
                              [f"{const}_SPAWN_EGG", f"ModEntities.{const},", f"output.accept({const}_SPAWN_EGG.get())"],
                              found)
    egg_block = items_text[items_text.find(f"{const}_SPAWN_EGG ="):][:400] if items_text else ""
    for field in ("primary_color", "secondary_color"):
        color = yaml_scalar(yaml_block(contract, "items"), field)
        if not color or f"0x{color.lstrip('#').upper()}" not in egg_block:
            found.append(f"spawn_egg_{field}_differs_from_contract:{color}")
    return found


def check_structure_encounter(root: Path, entity_id: str, contract: str, kind: str) -> list[str]:
    """A boss structure route is separate from ambient spawning, with a complete native chain.

    This verifies pack/wiring facts, not runtime single-boss persistence or player acceptance.
    Ambient placement/modifier prohibitions still run in ``check_no_natural_spawning``.
    """
    found: list[str] = []
    spawn = yaml_block(contract, "spawn")
    if kind != "beast" or yaml_scalar(yaml_block(contract, "entity"), "temperament") != "boss":
        found.append(f"{kind}_structure_encounter_requires_boss")
    if yaml_scalar(spawn, "natural") != "false" or yaml_scalar(spawn, "structure_encounter") != "true":
        found.append(f"{kind}_structure_encounter_policy_invalid")

    def resource(key: str, directory: str, suffix: str = ".json") -> Any:
        value = yaml_scalar(spawn, key)
        if not value or not ID_PATTERN.fullmatch(value):
            found.append(f"{kind}_structure_encounter_reference_invalid:{key}")
            return {}
        namespace, name = split_id(value)
        return require_json(root / RESOURCE_ROOT / f"data/{namespace}/{directory}/{name}{suffix}", found)

    structure = resource("structure", "worldgen/structure")
    structure_set = resource("structure_set", "worldgen/structure_set")
    pool = resource("template_pool", "worldgen/template_pool")
    tag = resource("structure_biome_tag", "tags/worldgen/biome")
    if not isinstance(structure, dict) or structure.get("type") != "minecraft:jigsaw" or \
            structure.get("start_pool") != yaml_scalar(spawn, "template_pool") or \
            structure.get("biomes") != "#" + (yaml_scalar(spawn, "structure_biome_tag") or ""):
        found.append(f"{kind}_structure_encounter_structure_mismatch")
    entries = structure_set.get("structures") if isinstance(structure_set, dict) else None
    placement = structure_set.get("placement") if isinstance(structure_set, dict) else None
    if not isinstance(entries, list) or len(entries) != 1 or not isinstance(entries[0], dict) or \
            entries[0].get("structure") != yaml_scalar(spawn, "structure") or \
            not is_int(entries[0].get("weight")) or entries[0]["weight"] <= 0:
        found.append(f"{kind}_structure_encounter_set_mismatch")
    if not isinstance(placement, dict) or placement.get("type") != "minecraft:random_spread" or \
            not all(is_int(placement.get(k)) for k in ("spacing", "separation", "salt")) or \
            not 0 <= placement["separation"] < placement["spacing"]:
        found.append(f"{kind}_structure_encounter_placement_invalid")
    values = tag.get("values") if isinstance(tag, dict) else None
    if not isinstance(values, list) or not values or any(
            not isinstance(v, str) or not ID_PATTERN.fullmatch(v.removeprefix("#")) for v in values):
        found.append(f"{kind}_structure_encounter_biomes_invalid")
    elements = pool.get("elements") if isinstance(pool, dict) else None
    if not isinstance(elements, list) or len(elements) != 1 or not isinstance(elements[0], dict):
        found.append(f"{kind}_structure_encounter_pool_invalid")
    else:
        element = elements[0].get("element")
        template = yaml_scalar(spawn, "template") or ""
        if not is_int(elements[0].get("weight")) or elements[0]["weight"] <= 0 or \
                not isinstance(element, dict) or element.get("element_type") != "minecraft:single_pool_element" or \
                element.get("location") != template or not ID_PATTERN.fullmatch(template):
            found.append(f"{kind}_structure_encounter_template_mismatch")
        else:
            namespace, name = split_id(template)
            path = root / RESOURCE_ROOT / f"data/{namespace}/structure/{name}.nbt"
            if not path.is_file():
                found.append(f"missing_file:{path}")
    anchor = yaml_scalar(spawn, "anchor") or ""
    if not ID_PATTERN.fullmatch(anchor):
        found.append(f"{kind}_structure_encounter_anchor_invalid")
    else:
        _, name = split_id(anchor)
        require_text(root / JAVA_ROOT / "block/ModBlocks.java", [f'registerBlock("{name}"'], found)
        require_text(root / JAVA_ROOT / "block/ModBlockEntities.java", [f'register("{name}"'], found)
    rules_path = yaml_scalar(spawn, "encounter_rules") or ""
    if not re.fullmatch(r"data/[a-z0-9_.-]+/boss/[a-z0-9_/-]+\.json", rules_path):
        found.append(f"{kind}_structure_encounter_rules_path_invalid")
    else:
        rules = require_json(root / RESOURCE_ROOT / rules_path, found)
        if not isinstance(rules, dict) or rules.get("entity") != entity_id:
            found.append(f"{kind}_structure_encounter_rules_entity_mismatch")
    return found


def check_no_natural_spawning(root: Path, entity_id: str, contract: str, kind: str) -> list[str]:
    """Validate the declared spawn policy, including every natural route when enabled.

    NPCs remain manager projections: declaring natural spawning never authorizes a second source.
    The historical function name is retained for callers outside this file.
    """
    namespace, name = split_id(entity_id)
    const = constant_name(name)
    resources = root / RESOURCE_ROOT
    found: list[str] = []
    spawn = yaml_block(contract, "spawn")
    natural = yaml_scalar(spawn, "natural")
    strategy = yaml_scalar(spawn, "strategy")
    if strategy == "structure_anchor":
        found.extend(check_structure_encounter(root, entity_id, contract, kind))
    elif strategy == "planned_arena":
        runtime = root / JAVA_ROOT / "worldplan"
        require_text(runtime / "runtime/WorldPlanRuntime.java", ["LotusArenaEncounter::tick"], found)
        require_text(runtime / "wonder/LotusArenaEncounter.java",
                     ["lotusMountain()", f"ModEntities.{const}.get().create(level)", "level.areEntitiesLoaded(",
                      "level.noCollision(", "LairProgress", "BattleReceipts"], found)
    elif strategy is not None:
        found.append(f"{kind}_spawn_strategy_unknown:{strategy}")
    elif yaml_scalar(spawn, "structure_encounter") == "true":
        found.append(f"{kind}_structure_encounter_strategy_missing")
    events = root / JAVA_ROOT / "entity/ModEntityEvents.java"
    events_text = events.read_text(encoding="utf-8") if events.is_file() else ""
    placements = events_text[events_text.find("RegisterSpawnPlacementsEvent event"):]
    registrations = re.findall(r"event\.register\s*\((.*?)RegisterSpawnPlacementsEvent\.Operation\.\w+\s*\);",
                               placements, re.DOTALL)
    registered = [block for block in registrations if f"ModEntities.{const}.get()" in block]
    modifiers = [path for path in sorted((resources / "data").glob("*/neoforge/biome_modifier/**/*.json"))
                 if entity_id in path.read_text(encoding="utf-8")]
    default_tag = resources / f"data/{namespace}/tags/worldgen/biome/has_{name}.json"
    if natural not in {"true", "false"}:
        found.append(f"{kind}_spawn_policy_missing_or_invalid")
    if natural != "true":
        if f"ModEntities.{const}" in placements:
            found.append(f"{kind}_has_spawn_placement")
        found.extend(f"{kind}_has_biome_modifier:{path.relative_to(root)}" for path in modifiers)
        if default_tag.is_file():
            found.append(f"{kind}_has_spawn_biome_tag")
        for key in ("biome_modifier", "spawn_placement"):
            if yaml_scalar(spawn, key) != "null":
                found.append(f"{kind}_spawn_contract_inconsistent:{key}")
        return found
    if kind != "beast" and not (kind == "npc" and yaml_scalar(spawn,"authority") == "ordinary_entity"
            and yaml_scalar(yaml_block(contract,"entity"),"temperament") == "hostile"):
        found.append(f"{kind}_natural_spawning_forbidden")
        return found

    def declared_id(key: str) -> tuple[str, str] | None:
        value = yaml_scalar(spawn, key)
        if not value or not ID_PATTERN.fullmatch(value):
            found.append(f"{kind}_natural_contract_invalid:{key}")
            return None
        return split_id(value)

    modifier_id = declared_id("biome_modifier")
    tag_id = declared_id("spawn_biome_tag")
    placement = yaml_scalar(spawn, "spawn_placement")
    heightmap = yaml_scalar(spawn, "heightmap")
    predicate = yaml_scalar(spawn, "spawn_predicate")
    if not placement or not heightmap or not predicate:
        found.append(f"{kind}_natural_contract_invalid:placement/heightmap/predicate")
    elif len(registered) != 1 or any(token not in registered[0] for token in
                                   (f"SpawnPlacementTypes.{placement}", f"Heightmap.Types.{heightmap}", predicate)):
        found.append(f"{kind}_natural_spawn_placement_mismatch")
    if modifier_id is not None:
        mod_namespace, mod_name = modifier_id
        expected = resources / f"data/{mod_namespace}/neoforge/biome_modifier/{mod_name}.json"
        if modifiers != [expected]:
            found.append(f"{kind}_natural_biome_modifier_mismatch")
        modifier = require_json(expected, found)
        if not isinstance(modifier, dict) or modifier.get("type") != "neoforge:add_spawns":
            found.append(f"{kind}_natural_biome_modifier_invalid")
        else:
            expected_tag = "#" + ":".join(tag_id) if tag_id else None
            if modifier.get("biomes") != expected_tag:
                found.append(f"{kind}_natural_biome_tag_mismatch")
            spawners = modifier.get("spawners")
            spawners = [spawners] if isinstance(spawners, dict) else spawners
            if not isinstance(spawners, list) or not spawners:
                found.append(f"{kind}_natural_spawner_invalid")
            else:
                for spawner in spawners:
                    if not isinstance(spawner, dict) or spawner.get("type") != entity_id:
                        found.append(f"{kind}_natural_spawner_entity_mismatch")
                        continue
                    weight, low, high = (spawner.get(key) for key in ("weight", "minCount", "maxCount"))
                    if any(type(v) is not int for v in (weight, low, high)) or not (1 <= weight <= 2147483647 and 1 <= low <= high <= 2147483647):
                        found.append(f"{kind}_natural_spawner_bounds_invalid")
    if tag_id is not None:
        tag_namespace, tag_name = tag_id
        tag = require_json(resources / f"data/{tag_namespace}/tags/worldgen/biome/{tag_name}.json", found)
        values = tag.get("values") if isinstance(tag, dict) else None
        if not isinstance(tag, dict) or type(tag.get("replace", False)) is not bool or not isinstance(values, list) or not values:
            found.append(f"{kind}_natural_biome_tag_invalid")
        else:
            for value in values:
                if isinstance(value, dict):
                    if set(value) - {"id", "required"} or type(value.get("required", True)) is not bool:
                        found.append(f"{kind}_natural_biome_tag_invalid")
                    value = value.get("id")
                if not isinstance(value, str) or not ID_PATTERN.fullmatch(value.removeprefix("#")):
                    found.append(f"{kind}_natural_biome_tag_invalid")
    return found


def check_entity_resources(root: Path, entity_id: str, found: list[str],
                           locales: tuple[str, ...] = ("en_us", "zh_cn")) -> tuple[dict[str, dict], Any]:
    """Check translated names, the spawn egg model and the loot table."""
    namespace, name = split_id(entity_id)
    resources = root / RESOURCE_ROOT
    assets = resources / f"assets/{namespace}"
    lang = {locale: require_json(assets / f"lang/{locale}.json", found) for locale in locales}
    for locale, table in lang.items():
        for key in (f"entity.{namespace}.{name}", f"item.{namespace}.{name}_spawn_egg"):
            value = table.get(key) if isinstance(table, dict) else None
            if not isinstance(value, str) or not value.strip():
                found.append(f"missing_translation:{locale}:{key}")
    egg_model = require_json(assets / f"models/item/{name}_spawn_egg.json", found)
    if egg_model and egg_model.get("parent") != "minecraft:item/template_spawn_egg":
        found.append("invalid_spawn_egg_model_parent")
    loot = require_json(resources / f"data/{namespace}/loot_table/entities/{name}.json", found)
    if loot and (loot.get("type") != "minecraft:entity" or not isinstance(loot.get("pools"), list)):
        found.append("invalid_loot_table")
    return lang, loot


def validate_beast_framework(root: Path, errors: list[str]) -> list[str]:
    """Beast-wide wiring; returns the beast ids the data index lists."""
    java_root = root / JAVA_ROOT
    index = require_json(root / RESOURCE_ROOT / BEAST_INDEX, errors)
    if not index:
        return []
    index_errors, beasts = check_beast_index(index)
    errors.extend(f"beast_index:{e}" for e in index_errors)
    if not beasts:
        return beasts

    require_text(java_root / "YuanxianMod.java", [".then(BeastCommands.command())"], errors)
    require_text(
        java_root / "entity/beast/BeastCommands.java",
        ['Commands.literal("move")', 'Commands.literal("status")', 'Commands.literal("debug")', "hasPermission(2)"],
        errors,
    )
    require_text(java_root / "entity/beast/BeastEntity.java", ["implements StaggerResistant"], errors)
    require_text(java_root / "combat/runtime/StaggerResistant.java", ["boolean resistsStagger()"], errors)
    require_text(java_root / "combat/runtime/CombatReactionService.java", ["StaggerResistant.resists("], errors)

    # Common beast code never loads client classes.
    common = sorted((java_root / "entity").rglob("*.java"))
    errors.extend(scan_sources(common, ["import net.minecraft.client", "import com.example.yuanxian.client"],
                               root, "client_import_in_common_source"))
    # The combat package resolves stagger resistance through StaggerResistant and names no beast.
    combat = sorted((java_root / "combat").rglob("*.java")) + sorted((java_root / "client/combat").rglob("*.java"))
    needles = ["entity.beast", "BeastEntity"]
    for entity_id in beasts:
        _, name = split_id(entity_id)
        needles += [name, class_name(name)]
    errors.extend(scan_sources(combat, needles, root, "beast_name_in_combat_source"))
    return beasts


def check_provincial_enemy(root: Path, entity_id: str, row: dict, data: dict, loot: dict,
                          found: list[str]) -> None:
    namespace, name = split_id(entity_id)
    resources = root / RESOURCE_ROOT
    java_root = root / JAVA_ROOT
    model = require_json(root / f"blueprints/beasts/provincial_enemies/models/{name}.json", found)
    if model and (model.get("id") != entity_id or model.get("source_model") != row["source_model"]):
        found.append(f"provincial_enemy_model_source:{name}")
    require_text(root / "tools/beastgen/field.py", ["*HOSTILES"], found)
    require_text(java_root / "entity/ModEntities.java", ["ProvincialHostiles.register(ENTITY_TYPES)"], found)
    require_text(java_root / "entity/ModEntityEvents.java", ["ModEntities.PROVINCIAL_ENEMIES", "ProvincialEnemy::canSpawn"], found)
    require_text(java_root / "entity/beast/ProvincialHostiles.java",
                 ["EntityType.Builder.of(ProvincialEnemy::new, MobCategory.MONSTER)"], found)
    require_text(java_root / "item/ModItems.java", ["ModEntities.PROVINCIAL_ENEMIES.get(rule.id())"], found)
    require_text(java_root / "client/YuanxianClient.java",
                 ["ModEntities.PROVINCIAL_ENEMIES.values()) BeastRenderer.register(event, type)",
                  "ModEntities.PROVINCIAL_ENEMIES.values()) BeastRenderer.registerLayer(event, type.getId())"], found)
    modifier = require_json(resources / f"data/{namespace}/neoforge/biome_modifier/{name}.json", found)
    low, high = row["group"]
    if modifier != {"type": "neoforge:add_spawns", "biomes": f"{namespace}:{row['biome']}",
                    "spawners": {"type": entity_id, "weight": row["weight"], "minCount": low, "maxCount": high}}:
        found.append(f"provincial_enemy_biome_modifier:{name}")
    materials = [f"{namespace}:{material['id']}" for material in row["drops"]]
    actual = [entry.get("name") for pool in (loot or {}).get("pools", []) for entry in pool.get("entries", [])]
    if actual != materials:
        found.append(f"provincial_enemy_loot:{name}")
    expected_moves = [f"{entity_id}_{move['key']}" for move in row["moves"]]
    if [move.get("id") for move in (data or {}).get("moves", [])] != expected_moves:
        found.append(f"provincial_enemy_moves:{name}")


def check_nine_tails(root: Path, entity_id: str, data: dict, found: list[str]) -> dict[str, Any]:
    """双权重骨架直接读取三角面和关节矩阵，发光由面材质及柔光图集给出。"""
    from tools.beastgen.nine_tails.validation import read_motion, read_skin

    _, name = split_id(entity_id)
    assets = root / RESOURCE_ROOT / "assets/yuanxian"
    server = root / RESOURCE_ROOT / "data/yuanxian/beast" / name
    java = root / JAVA_ROOT
    lang, loot = check_entity_resources(root, entity_id, found, ("zh_cn",))
    contract = require_text(root / f"genops/contracts/entities/{name}.yaml", ["route: skinned_surface"], found)
    found.extend(check_beast_contract(contract, entity_id, data, lang))
    found.extend(check_entity_registration(root, entity_id, contract))
    found.extend(check_spawn_egg(root, entity_id, contract))
    found.extend(check_no_natural_spawning(root, entity_id, contract, "beast"))
    if loot and loot.get("pools") != []:
        found.append("nine_tails_unexpected_loot")
    require_text(java / "entity/beast/NineTailedFoxEntity.java", ["extends MultipartBossEntity", f'"{name}"'], found)
    require_text(java / "entity/beast/MultipartBossEntity.java", ["extends BeastEntity"], found)
    require_text(java / "entity/ModEntityEvents.java", ["event.put(ModEntities.NINE_TAILED_FOX.get()"], found)
    require_text(java / "client/YuanxianClient.java", [
        "value = Dist.CLIENT", "event.registerEntityRenderer(ModEntities.NINE_TAILED_FOX.get(), NineTailedFoxRenderer::new)"
    ], found)
    require_text(java / "client/entity/beast/NineTailedFoxRenderer.java",
                 [f"Fox{group}Effects.draw(" for group in ("Body", "Fire", "Mind", "Avatar")], found)
    require_text(root / "tools/beastgen/nine_tails/__main__.py", ["motion.bin", "skin.bin"], found)
    require_json(server / "arts.json", found)
    report = {"moves": [m.get("id") for m in data.get("moves", []) if isinstance(m, dict)]}
    try:
        vertices, triangles, bones = read_skin(assets / "beast" / name / "skin.bin")
        clips = read_motion(server / "motion.bin", bones)
        required = set(re.findall(r"^\s*-\s+id:\s*(\w+)\s*$", yaml_block(contract, "rendering"), re.MULTILINE))
        if required != set(clips):
            found.append(f"nine_tails_clip_mismatch:{sorted(required ^ set(clips))}")
        for move in data.get("moves", []):
            duration = clips.get(move["animation"], 0)
            if abs(duration * TICKS_PER_SECOND - move["total_ticks"]) > CLIP_LENGTH_TOLERANCE:
                found.append("nine_tails_clip_duration:" + move["animation"])
        textures = {}
        for file, expected in ((name, (1568, 432)), ("mirage", (1568, 432)), ("light", (64, 64))):
            width, height, rgba = read_png_rgba(assets / f"textures/entity/{name}/{file}.png")
            textures[file] = [width, height]
            if (width, height) != expected or not any(rgba[3::4]) or file == "light" and all(rgba[3::4]):
                found.append("nine_tails_invalid_atlas:" + file)
        report.update(vertices=vertices, triangles=triangles, bones=bones, clips=sorted(clips), textures=textures)
    except (OSError, ValueError, TypeError, KeyError, EOFError, struct.error, zlib.error) as error:
        found.append(f"nine_tails_assets:{error}")
    report["errors"] = len(found)
    return report


def validate_beast(root: Path, entity_id: str, errors: list[str], provincial_enemy: dict | None = None) -> dict[str, Any]:
    """One beast: data, client files, contract, registration, resources, spawning."""
    namespace, name = split_id(entity_id)
    java_root = root / JAVA_ROOT
    resources = root / RESOURCE_ROOT
    assets = resources / f"assets/{namespace}"
    found: list[str] = []

    def add(prefix: str, problems: list[str]) -> None:
        found.extend(f"{prefix}:{problem}" for problem in problems)

    data_path = resources / f"data/{namespace}/beast/{name}.json"
    data = require_json(data_path, found)
    if data:
        add("beast_data", check_beast_data(data, entity_id))
    if entity_id == "yuanxian:nine_tailed_fox":
        report = check_nine_tails(root, entity_id, data if isinstance(data, dict) else {}, found)
        errors.extend(found)
        return report
    model = require_json(assets / f"beast/{name}_model.json", found)
    bones: set[str] = set()
    if model:
        model_errors, bones = check_beast_model(model, entity_id)
        add("beast_model", model_errors)
        if isinstance(model, dict) and "surface_mesh" in model:
            add("beast_surface", check_beast_surface(root, entity_id, model["surface_mesh"], bones))
    animations = require_json(assets / f"beast/{name}_animations.json", found)
    if animations:
        add("beast_animations", check_beast_animations(animations, entity_id, bones, data))

    texture_size = None
    if isinstance(model, dict) and isinstance(model.get("texture"), dict):
        texture_size = (model["texture"].get("width"), model["texture"].get("height"))
    texture_report: dict[str, Any] = {}
    for kind, path in (("texture", assets / f"textures/entity/{name}/{name}.png"),
                       ("glow", assets / f"textures/entity/{name}/{name}_eyes.png")):
        if not path.is_file():
            found.append(f"missing_file:{path}")
            continue
        try:
            width, height, rgba = read_png_rgba(path)
        except ValueError as exc:
            found.append(str(exc))
            continue
        texture_report[kind] = [width, height]
        if texture_size and (width, height) != texture_size:
            found.append(f"beast_{kind}_size_differs_from_model:{width}x{height}")
        if kind == "glow":
            alphas = rgba[3::4]
            if not any(alphas) or all(alphas):
                found.append("beast_glow_must_be_partly_transparent")

    if provincial_enemy is not None:
        _, loot = check_entity_resources(root, entity_id, found, ("zh_cn",))
        check_provincial_enemy(root, entity_id, provincial_enemy, data, loot, found)
    else:
        check_individual_beast(root, entity_id, data, found)
    errors.extend(found)
    moves = data.get("moves", []) if isinstance(data, dict) and isinstance(data.get("moves"), list) else []
    return {
        "moves": [m.get("id") for m in moves if isinstance(m, dict)],
        "clips": sorted(animations.get("clips", {})) if isinstance(animations, dict) and isinstance(animations.get("clips"), dict) else [],
        "bones": len(bones),
        "textures": texture_report,
        "errors": len(found),
    }


def check_individual_beast(root: Path, entity_id: str, data: dict, found: list[str]) -> None:
    from tools.beastgen.human import NAMES as HUMAN_BOSSES
    _, name = split_id(entity_id)
    if name in HUMAN_BOSSES:
        check_human_boss(root, entity_id, data, found)
        return
    const = constant_name(name)
    java_root = root / JAVA_ROOT
    beastgen = root / "tools/beastgen"
    if not (beastgen / f"defs/{name}.py").is_file():
        found.append(f"missing_file:{beastgen / f'defs/{name}.py'}")
    build_text = (beastgen / "build.py").read_text(encoding="utf-8") if (beastgen / "build.py").is_file() else ""
    if not re.search(rf"DEFINITIONS\s*=\s*\([^)]*\"{re.escape(name)}\"", build_text):
        found.append(f"beastgen_definition_not_registered:{name}")

    lang, loot = check_entity_resources(root, entity_id, found)

    contract_path = root / f"genops/contracts/entities/{name}.yaml"
    contract = require_text(contract_path, [], found)
    if contract:
        found.extend(f"beast_contract:{problem}" for problem in check_beast_contract(contract, entity_id, data, lang))
        if "pools: []" in yaml_block(contract, "loot") and loot and loot.get("pools") != []:
            found.append("loot_table_not_empty_as_contracted")

    # Java registration, compared with the contract where the contract pins a value.
    found.extend(check_entity_registration(root, entity_id, contract))
    java_class = yaml_scalar(yaml_block(contract, "entity"), "java_class") or ""
    class_path = root / "src/main/java" / (java_class.replace(".", "/") + ".java")
    class_source = require_text(class_path, [f'"{name}"'], found)
    if "extends RosterBeastEntity" in class_source:
        require_text(java_root / "entity/beast/RosterBeastEntity.java", ["extends BeastEntity"], found)
    elif "extends FinalBossEntity" in class_source:
        require_text(java_root / "entity/beast/FinalBossEntity.java", ["extends BeastEntity"], found)
        require_text(java_root / "client/entity/beast/FinalBossRenderer.java",
                     ["extends BeastRenderer", "event.registerEntityRenderer("], found)
    elif "extends BeastEntity" not in class_source:
        found.append(f"beast_class_not_in_framework:{name}")
    require_text(java_root / "entity/ModEntityEvents.java",
                 [f"event.put(ModEntities.{const}.get()", "BeastEntity.createAttributes("], found)
    found.extend(check_spawn_egg(root, entity_id, contract))
    renderer = "FinalBossRenderer.registerBoss" if "extends FinalBossEntity" in class_source else "BeastRenderer.register"
    require_text(java_root / "client/YuanxianClient.java",
                 ["value = Dist.CLIENT", f"{renderer}(event, ModEntities.{const})",
                  f"BeastRenderer.registerLayer(event, ModEntities.{const}.getId())"], found)

    # Spawn declarations must match the registered placement, biome modifier and biome tag.
    found.extend(check_no_natural_spawning(root, entity_id, contract, "beast"))


def check_human_boss(root: Path, entity_id: str, data: dict, found: list[str]) -> None:
    """The human roster shares a single registered class and renderer, with individual assets."""
    _, name = split_id(entity_id)
    resources = root / RESOURCE_ROOT
    java = root / JAVA_ROOT
    lang, loot = check_entity_resources(root, entity_id, found, ("zh_cn",))
    contract = require_text(root / f"genops/contracts/entities/{name}.yaml",
                            ["java_class: com.example.yuanxian.entity.beast.HumanBossEntity",
                             "collider_source: data/yuanxian/beast/human_bosses.json#body"], found)
    found.extend(check_beast_contract(contract, entity_id, data, lang))
    found.extend(check_no_natural_spawning(root, entity_id, contract, "beast"))
    if loot and loot.get("pools") != []:
        found.append(f"unexpected_human_boss_loot:{entity_id}")
    rules = require_json(resources / "data/yuanxian/beast/human_bosses.json", found)
    fighter = (rules or {}).get("fighters", {}).get(name, {})
    arts = fighter.get("arts", {})
    if set(arts) != {move["animation"] for move in data.get("moves", [])}:
        found.append(f"human_boss_move_directory:{entity_id}")
    for move in data.get("moves", []):
        key = move["animation"]
        if not lang["zh_cn"].get("move.yuanxian." + key):
            found.append(f"missing_human_boss_move_name:{key}")
        if arts.get(key, {}).get("kind") != key.upper():
            found.append(f"human_boss_trajectory:{key}")
    colors = [yaml_scalar(yaml_block(contract, "items"), key) for key in ("primary_color", "secondary_color")]
    if [f"{value:06X}" for value in fighter.get("egg", [])] != colors:
        found.append(f"human_boss_egg_colors:{name}")
    require_text(root / "tools/beastgen/build.py", ["return human.definition(name)"], found)
    require_text(java / "entity/ModEntities.java", ["HumanBossEntity.register(ENTITY_TYPES)"], found)
    require_text(java / "entity/beast/HumanBossEntity.java",
                 ["extends BeastEntity", "HumanBossRules.get().fighters().keySet()", "MobCategory.MONSTER",
                  ".sized(body.width(), body.height())", ".eyeHeight(body.eyeHeight())", ".updateInterval(1)"], found)
    require_text(java / "entity/ModEntityEvents.java", ["ModEntities.HUMAN_BOSSES.values()",
                 "HumanBossRules.get().check(definition)", "BeastEntity.createAttributes(definition)"], found)
    require_text(java / "item/ModItems.java", ["ModEntities.HUMAN_BOSSES.forEach", "new DeferredSpawnEggItem(type,",
                 "HUMAN_BOSS_EGGS.forEach(egg -> output.accept(egg.get()))"], found)
    require_text(java / "client/YuanxianClient.java", ["value = Dist.CLIENT", "ModEntities.HUMAN_BOSSES.values()",
                 "new HumanBossRenderer(context, type.getId())", "BeastRenderer.registerLayer(event, type.getId())"], found)


def npc_definition_names(root: Path) -> list[str]:
    """The names in ``tools/npcgen``'s ``DEFINITIONS`` (one per look, not per entity)."""
    build = root / NPCGEN_BUILD
    if not build.is_file():
        return []
    match = re.search(r"^DEFINITIONS\s*=\s*\(([^)]*)\)", build.read_text(encoding="utf-8"), re.MULTILINE)
    names = re.findall(r"\"([a-z0-9_]+)\"", match.group(1)) if match else []
    return names + ["cultivator_" + item["look"] for item in npc_catalog(root).get("variants", [])]


def npc_catalog(root: Path) -> dict:
    """读取显式登记的组合目录；不按外观字符串前缀猜测定义。"""
    build = root / NPCGEN_BUILD
    if not build.is_file() or "+ catalog.definitions()" not in build.read_text(encoding="utf-8"):
        return {}
    from tools.npcgen import catalog
    return catalog.runtime_document(root)


def npc_variant_factory(item: dict) -> str:
    from tools.npcgen import catalog, male_catalog
    return {'female_novice': catalog.FACTORY, 'male': male_catalog.FACTORY}[item['family']]


def npc_definitions(root: Path) -> tuple[dict[str, dict[str, str]], list[str]]:
    """``({entity id: {look: definition name}}, errors)``: every ``DEFINITIONS`` module grouped by its
    ``ENTITY``, keyed by its ``LOOK``. A module not written yet is a ``missing_file`` error and is skipped."""
    groups: dict[str, dict[str, str]] = {}
    errors: list[str] = []
    variants = {"cultivator_" + item["look"]: item for item in npc_catalog(root).get("variants", [])}
    for name in npc_definition_names(root):
        if name in variants:
            factory = root / npc_variant_factory(variants[name])
            if not factory.is_file():
                errors.append(f"missing_file:{factory}")
            else:
                groups.setdefault("yuanxian:cultivator", {})[variants[name]["look"]] = name
            continue
        path = root / NPCGEN_DEFS / f"{name}.py"
        if not path.is_file():
            errors.append(f"missing_file:{path}")
            continue
        text = path.read_text(encoding="utf-8")
        entity = re.search(r'^ENTITY\s*=\s*"([a-z0-9_]+)"', text, re.MULTILINE)
        look = re.search(r'^LOOK\s*=\s*"([a-z0-9_]+)"', text, re.MULTILINE)
        if not entity or not look:
            errors.append(f"npc_definition_without_entity_or_look:{name}")
            continue
        looks = groups.setdefault(f"yuanxian:{entity.group(1)}", {})
        if look.group(1) in looks:
            errors.append(f"npc_definition_duplicate_look:{entity.group(1)}:{look.group(1)}:{looks[look.group(1)]},{name}")
            continue
        looks[look.group(1)] = name
    return groups, errors


def npc_ids(root: Path) -> list[str]:
    """Entity ids of the NPCs ``tools/npcgen`` builds (the ``ENTITY`` of its definitions), in the mod's namespace."""
    return list(npc_definitions(root)[0])


def npc_look_files(entity_id: str, look: str) -> dict[str, str]:
    """A look's three generated files, relative to the resources root: ``<name>`` for the default look,
    ``<name>_<look>`` otherwise, every texture in the entity's directory (as ``NpcRenderer`` reads them)."""
    namespace, name = split_id(entity_id)
    stem = name if look == NPC_LOOK_DEFAULT else f"{name}_{look}"
    return {"model": f"assets/{namespace}/npc/{stem}_model.json",
            "animations": f"assets/{namespace}/npc/{stem}_animations.json",
            "texture": f"assets/{namespace}/textures/entity/{name}/{stem}.png"}


def check_npc_contract(contract: str, entity_id: str, lang: dict[str, dict]) -> list[str]:
    """The contract names the NPC, its generated files and its clips, and leaves the verdict open."""
    errors: list[str] = []
    namespace, name = split_id(entity_id)
    entity = yaml_block(contract, "entity")
    if yaml_scalar(entity, "resource_location") != entity_id:
        errors.append("contract_resource_location")
    if yaml_scalar(entity, "kind") != "npc":
        errors.append("contract_kind_must_be_npc")
    if yaml_scalar(entity, "temperament") not in {"undecided", "friendly", "neutral", "hostile"}:
        errors.append("contract_temperament")
    for locale in ("en_us", "zh_cn"):
        expected = lang.get(locale, {}).get(f"entity.{namespace}.{name}") if isinstance(lang.get(locale), dict) else None
        if yaml_scalar(entity, locale) != expected:
            errors.append(f"contract_display_name_differs_from_lang:{locale}")
    sources = yaml_block(contract, "data_sources")
    for key, expected in (("model", f"assets/{namespace}/npc/{name}_model.json"),
                          ("animations", f"assets/{namespace}/npc/{name}_animations.json"),
                          ("texture", f"assets/{namespace}/textures/entity/{name}/{name}.png"),
                          ("art_generator", f"tools/npcgen/defs/{name}.py")):
        if yaml_scalar(sources, key) != expected:
            errors.append(f"contract_data_source:{key}")
    rendering_clips = set(re.findall(r"^\s*-\s+id:\s*([a-z0-9_]+)\s*$", yaml_block(contract, "rendering"), re.MULTILINE))
    if not set(NPC_CLIPS) <= rendering_clips:
        errors.append(f"contract_rendering_clips_missing:{sorted(set(NPC_CLIPS) - rendering_clips)}")
    if yaml_scalar(yaml_block(contract, "acceptance"), "human_verdict_status") is None:
        errors.append("contract_missing_human_verdict_status")
    return errors


def yaml_list_entries(block: str, key: str) -> list[dict[str, str]]:
    """The entries of the block list under ``key:`` in ``block`` as {field: scalar}; [] for ``key: []`` or absent."""
    lines = block.splitlines()
    for start, line in enumerate(lines):
        match = re.match(rf"^(\s*){re.escape(key)}:\s*(\[\])?\s*$", line)
        if not match:
            continue
        if match.group(2):
            return []
        indent = len(match.group(1))
        entries: list[dict[str, str]] = []
        for following in lines[start + 1:]:
            if following.strip() and len(following) - len(following.lstrip()) <= indent:
                break
            item = re.match(r"^\s*-\s+(.*)$", following)
            if item:
                entries.append({})
                following = item.group(1)
            field = re.match(r"^\s*([A-Za-z_]+):[ \t]*(\S[^\n]*?)\s*$", following)
            if field and entries:
                entries[-1][field.group(1)] = field.group(2).strip("\"'")
        return entries
    return []


SYNCED_FIELD = re.compile(r"EntityDataAccessor<[^;=]*?>\s+(\w+)\s*=\s*SynchedEntityData\.defineId\(")


def check_npc_state(contract: str, sources: dict[str, str]) -> list[str]:
    """``state.synced`` lists exactly the synced fields the NPC's classes define (by ``source: Class#FIELD``),
    and every ``state.persisted`` tag is the value of the constant its ``source`` names."""
    errors: list[str] = []
    state = yaml_block(contract, "state")
    defined = {(cls, field) for cls, text in sources.items() for field in SYNCED_FIELD.findall(text)}
    listed = set()
    for entry in yaml_list_entries(state, "synced"):
        cls, _, field = entry.get("source", "").partition("#")
        listed.add((cls, field))
        if (cls, field) not in defined:
            errors.append(f"contract_synced_without_java_field:{entry.get('source', entry.get('id'))}")
    errors.extend(f"java_synced_data_not_in_contract:{cls}#{field}" for cls, field in sorted(defined - listed))
    for entry in yaml_list_entries(state, "persisted"):
        cls, _, const = entry.get("source", "").partition("#")
        tag = entry.get("id", "")
        if not const or not re.search(rf'\b{re.escape(const)}\s*=\s*"{re.escape(tag)}"', sources.get(cls, "")):
            errors.append(f"contract_persisted_tag_not_in_java:{tag}")
    return errors


def check_npc_look(root: Path, entity_id: str, look: str, look_bone: str | None,
                   default: dict[str, Any] | None) -> tuple[list[str], dict[str, Any]]:
    """One look's generated files: the model (schema, ``look_bone``, the humanoid body bones, and the
    ``default`` look's scale), clips on its bones with ``idle`` and ``walk`` looping, and a texture the
    atlas size with binary alpha. Returns (errors, report)."""
    resources = root / RESOURCE_ROOT
    files = npc_look_files(entity_id, look)
    found: list[str] = []
    model = require_json(resources / files["model"], found)
    bones: set[str] = set()
    if model:
        skeleton = {key: value for key, value in model.items() if key != "surface_mesh"}
        model_errors, bones = check_beast_model(skeleton, entity_id)
        found.extend(f"npc_model:{look}:{problem}" for problem in model_errors)
        if "surface_mesh" in model:
            namespace, _ = split_id(entity_id)
            surface = model["surface_mesh"]
            if (not isinstance(surface, str) or not ID_PATTERN.fullmatch(surface)
                    or not surface.startswith(f"{namespace}:npc/") or not surface.endswith(".json")
                    or ".." in surface):
                found.append(f"npc_surface_invalid:{look}")
            else:
                data = require_json(resources / f"assets/{namespace}/{surface.split(':', 1)[1]}", found)
                if (not isinstance(data, dict) or data.get("schema") != 1 or data.get("id") != entity_id
                        or not isinstance(data.get("parts"), list) or not data["parts"]):
                    found.append(f"npc_surface_missing_parts:{look}")
                elif any(not isinstance(part, dict) or part.get("bone") not in bones
                         or not isinstance(part.get("triangles"), list) or not part["triangles"]
                         for part in data["parts"]):
                    found.append(f"npc_surface_invalid_part:{look}")
        bone = model.get("look", {}).get("bone") if isinstance(model.get("look"), dict) else None
        if look_bone is not None and bone != look_bone:
            found.append(f"npc_look_bone_differs_from_contract:{look}:{bone}!={look_bone}")
        if bones and not NPC_BODY_BONES <= bones:
            found.append(f"npc_body_bones_missing:{look}:{sorted(NPC_BODY_BONES - bones)}")
        if default is not None and model.get("scale", 1.0) != default.get("scale"):
            found.append(f"npc_scale_differs_from_default:{look}:{model.get('scale', 1.0)}!={default.get('scale')}")
    animations = require_json(resources / files["animations"], found)
    if animations:
        found.extend(f"npc_animations:{look}:{problem}"
                     for problem in check_beast_animations(animations, entity_id, bones, None, looping=NPC_CLIPS))

    texture_report: list[int] = []
    cutout_texels = 0
    texture_path = resources / files["texture"]
    if not texture_path.is_file():
        found.append(f"missing_file:{texture_path}")
    else:
        try:
            width, height, rgba = read_png_rgba(texture_path)
            texture_report = [width, height]
            atlas = model.get("texture") if isinstance(model, dict) else None
            if isinstance(atlas, dict) and (width, height) != (atlas.get("width"), atlas.get("height")):
                found.append(f"npc_texture_size_differs_from_model:{look}:{width}x{height}")
            alphas = rgba[3::4]
            if any(alpha not in (0, 255) for alpha in alphas):
                found.append(f"npc_texture_alpha_must_be_binary:{look}")  # the cut-out render type has no blending
            cutout_texels = sum(1 for alpha in alphas if alpha == 0)
        except ValueError as exc:
            found.append(str(exc))
    return found, {
        "clips": sorted(animations.get("clips", {})) if isinstance(animations, dict) and isinstance(animations.get("clips"), dict) else [],
        "bones": len(bones),
        "scale": model.get("scale", 1.0) if model and isinstance(model, dict) else None,
        "texture": texture_report,
        "transparent_texels": cutout_texels,
        "errors": len(found),
    }


JAVA_LOOKS = re.compile(r"\bLOOKS\s*=\s*List\.of\(([^)]*)\)")


def java_looks(source: str, root: Path = ROOT) -> list[str] | None:
    """The string literals of a class's ``LOOKS = List.of(...)``; None when it declares none."""
    match = JAVA_LOOKS.search(source)
    if "LOOKS = CultivatorVariants.looks();" in source:
        data = npc_catalog(root)
        return data.get("legacy_looks", []) + [v["look"] for v in data.get("variants", [])]
    return re.findall(r'"([a-z0-9_]+)"', match.group(1)) if match else None


def check_npc_looks(root: Path, contract: str, entity_id: str, looks: dict[str, str],
                    java: list[str] | None) -> tuple[list[str], list[str]]:
    """The contract's ``looks`` list against the npcgen definitions of the entity (``looks``: look ->
    definition name) and the Java class's ``LOOKS``. A contract look whose definition module is not
    written yet (but is in ``DEFINITIONS``) is pending: it counts as defined, and its files are
    still checked. Returns (errors, every look to check, default first)."""
    errors: list[str] = []
    entries = yaml_list_entries("looks:\n" + yaml_block(contract, "looks"), "looks")
    variants = {}
    declared_catalog = yaml_scalar(contract, "variant_catalog")
    if declared_catalog:
        from tools.npcgen import catalog, male_catalog
        if declared_catalog != catalog.SOURCE or yaml_scalar(contract, "variant_factory") != catalog.FACTORY:
            errors.append("contract_variant_catalog_or_factory")
        if yaml_scalar(contract, "variant_runtime") != catalog.RUNTIME.removeprefix(RESOURCE_ROOT + "/"):
            errors.append("contract_variant_runtime")
        if yaml_scalar(contract, 'male_variant_catalog') != male_catalog.SOURCE or yaml_scalar(contract, 'male_variant_factory') != male_catalog.FACTORY:
            errors.append('contract_male_variant_catalog_or_factory')
        data = npc_catalog(root)
        variants = {v["look"]: v for v in data.get("variants", [])}
        runtime = root / catalog.RUNTIME
        if not variants or not runtime.is_file() or json.loads(runtime.read_text(encoding="utf-8")) != data:
            errors.append("npc_variant_catalog_missing_or_stale")
        for look in variants:
            entries.append({"id": look, **npc_look_files(entity_id, look), "definition": npc_variant_factory(variants[look]),
                            "model_layer": f"{entity_id}#{look}"})
    names = npc_definition_names(root)
    pending: list[str] = []
    for entry in entries:
        look = entry.get("id", "")
        if not NAME_PATTERN.match(look):
            errors.append(f"contract_look_id:{look}")
            continue
        definition = looks.get(look)
        declared = entry.get("definition", "")
        if definition is None:
            stem = Path(declared).stem
            if declared != f"{NPCGEN_DEFS}/{stem}.py" or stem not in names:
                errors.append(f"contract_look_definition_not_in_npcgen:{look}:{declared}")
            elif not (root / declared).is_file():
                pending.append(look)
            definition = stem
        expected = {**npc_look_files(entity_id, look), "definition": npc_variant_factory(variants[look]) if look in variants else f"{NPCGEN_DEFS}/{definition}.py",
                    "model_layer": f"{entity_id}#{'main' if look == NPC_LOOK_DEFAULT else look}"}
        for field, value in expected.items():
            if entry.get(field) != value:
                errors.append(f"contract_look_{field}:{look}:{entry.get(field)}!={value}")
    contracted = [entry.get("id", "") for entry in entries]
    defined = set(looks) | set(pending)
    if NPC_LOOK_DEFAULT not in defined:
        errors.append(f"npc_without_default_look:{entity_id}")
    if len(set(contracted)) != len(contracted):
        errors.append(f"contract_looks_repeat:{contracted}")
    if set(contracted) != defined:
        errors.append(f"contract_looks_differ_from_definitions:{sorted(contracted)}!={sorted(defined)}")
    java_list = java if java is not None else [NPC_LOOK_DEFAULT]
    if set(java_list) != set(contracted) or len(java_list) != len(set(java_list)):
        errors.append(f"java_looks_differ_from_contract:{java_list}!={contracted}")
    if java_list[:1] != [NPC_LOOK_DEFAULT]:
        errors.append(f"java_looks_must_start_with_default:{java_list}")
    ordered = [NPC_LOOK_DEFAULT] + sorted((defined | set(contracted)) - {NPC_LOOK_DEFAULT, ""},
                                          key=lambda look: (contracted + [look]).index(look))
    return errors, [look for look in ordered if NAME_PATTERN.match(look)]


def validate_npc(root: Path, entity_id: str, errors: list[str],
                 looks: dict[str, str] | None = None) -> dict[str, Any]:
    """One humanoid NPC entity and every look of it: generated client files per look, contract (with
    its ``looks``), registration, resources, spawning. ``looks`` maps look -> npcgen definition name."""
    namespace, name = split_id(entity_id)
    const = constant_name(name)
    java_root = root / JAVA_ROOT
    looks = looks if looks is not None else {NPC_LOOK_DEFAULT: name}
    found: list[str] = []

    lang, loot = check_entity_resources(root, entity_id, found)
    contract = require_text(root / f"genops/contracts/entities/{name}.yaml", [], found)
    sources: dict[str, str] = {}
    java_class = yaml_scalar(yaml_block(contract, "entity"), "java_class") or ""
    for key in ("base_class", "java_class"):
        cls = yaml_scalar(yaml_block(contract, "entity"), key) or ""
        path = root / "src/main/java" / (cls.replace(".", "/") + ".java")
        if cls and path.is_file():
            sources[cls] = path.read_text(encoding="utf-8")
    declared_looks = java_looks(sources.get(java_class, ""), root)
    if "LOOKS = CultivatorVariants.looks();" in sources.get(java_class, ""):
        require_text(java_root / "entity/npc/CultivatorVariants.java",
                     ['"/assets/yuanxian/npc/cultivator_variants.json"', "getResourceAsStream(RESOURCE)"], found)
    to_check = sorted(looks, key=lambda look: look != NPC_LOOK_DEFAULT)
    if contract:
        found.extend(f"npc_contract:{problem}" for problem in check_npc_contract(contract, entity_id, lang))
        if "pools: []" in yaml_block(contract, "loot") and loot and loot.get("pools") != []:
            found.append("loot_table_not_empty_as_contracted")
        found.extend(f"npc_contract:{problem}" for problem in check_npc_state(contract, sources))
        look_errors, to_check = check_npc_looks(root, contract, entity_id, looks, declared_looks)
        found.extend(f"npc_looks:{problem}" for problem in look_errors)

    look_bone = yaml_scalar(yaml_block(contract, "rendering"), "look_bone")
    look_reports: dict[str, dict[str, Any]] = {}
    for look in to_check:
        look_errors, report = check_npc_look(root, entity_id, look, look_bone, look_reports.get(NPC_LOOK_DEFAULT))
        found.extend(look_errors)
        look_reports[look] = report

    found.extend(check_entity_registration(root, entity_id, contract))
    class_path = root / "src/main/java" / (java_class.replace(".", "/") + ".java")
    require_text(class_path, ["extends NpcEntity", f'"{name}"'], found)
    require_text(java_root / "entity/ModEntityEvents.java", [f"event.put(ModEntities.{const}.get()"], found)
    found.extend(check_spawn_egg(root, entity_id, contract))
    # One renderer and one layer per look: a type with LOOKS hands that list to both registrations.
    simple = java_class.rpartition(".")[2]
    looks_arg = f", {simple}.LOOKS" if declared_looks is not None else ""
    require_text(java_root / "client/YuanxianClient.java",
                 ["value = Dist.CLIENT", f"NpcRenderer.register(event, ModEntities.{const}{looks_arg})",
                  f"NpcRenderer.registerLayer(event, ModEntities.{const}.getId(){looks_arg})"], found)
    found.extend(check_no_natural_spawning(root, entity_id, contract, "npc"))

    errors.extend(found)
    default = look_reports.get(NPC_LOOK_DEFAULT, {})
    return {
        "clips": default.get("clips", []),
        "bones": default.get("bones", 0),
        "scale": default.get("scale"),
        "texture": default.get("texture", []),
        "transparent_texels": default.get("transparent_texels", 0),
        "looks": look_reports,
        "errors": len(found),
    }


def validate(root: Path = ROOT) -> dict[str, Any]:
    errors: list[str] = []
    texture = validate_simple_fox(root, errors)
    beasts = validate_beast_framework(root, errors)
    catalogue = root / "blueprints/beasts/provincial_enemies/catalogue.json"
    enemies = {}
    if catalogue.is_file():
        document = require_json(catalogue, errors)
        enemies = {f"yuanxian:{row['id']}": row for row in (document or {}).get("enemies", [])}
        errors.extend(f"missing_provincial_enemy_from_beast_index:{entity_id}" for entity_id in enemies if entity_id not in beasts)
    beast_reports = {entity_id: validate_beast(root, entity_id, errors, enemies.get(entity_id)) for entity_id in beasts}
    npc_groups, npc_errors = npc_definitions(root)
    errors.extend(npc_errors)
    npcs = list(npc_groups)
    if npcs and not beasts:
        # validate_beast_framework scans entity/** for client imports; without beasts, do it here.
        common = sorted((root / JAVA_ROOT / "entity").rglob("*.java"))
        errors.extend(scan_sources(common, ["import net.minecraft.client", "import com.example.yuanxian.client"],
                                   root, "client_import_in_common_source"))
    npc_reports = {entity_id: validate_npc(root, entity_id, errors, looks) for entity_id, looks in npc_groups.items()}
    return {
        "schema_version": 1,
        "entities": ["yuanxian:simple_fox", *beasts, *npcs],
        "texture": texture,
        "beasts": beast_reports,
        "npcs": npc_reports,
        "errors": errors,
        "status": "pass" if not errors else "fail",
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=ROOT)
    parser.add_argument("--report", type=Path, default=ROOT / "reports/custom_entity_validation.json")
    args = parser.parse_args()

    root = args.root.resolve()
    report = validate(root)
    report_path = args.report if args.report.is_absolute() else root / args.report
    report_path.parent.mkdir(parents=True, exist_ok=True)
    report_path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=2))
    return 0 if report["status"] == "pass" else 1


if __name__ == "__main__":
    raise SystemExit(main())
