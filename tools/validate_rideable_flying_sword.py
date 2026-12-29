#!/usr/bin/env python3
"""Validate the first rideable flying-sword runtime and resource contract."""

from __future__ import annotations

import json
import re
import struct
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
JAVA = ROOT / "src" / "main" / "java" / "com" / "example" / "yuanxian"
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "yuanxian"

REQUIRED_FILES = (
    ROOT / "genops" / "contracts" / "items" / "rideable_flying_sword.json",
    ROOT / "genops" / "contracts" / "entities" / "rideable_flying_sword.yaml",
    JAVA / "entity" / "RideableFlyingSwordEntity.java",
    JAVA / "item" / "RideableFlyingSwordItem.java",
    JAVA / "network" / "FlyingSwordInputPayload.java",
    JAVA / "network" / "FlyingSwordInputFlags.java",
    JAVA / "network" / "FlyingSwordRecallPayload.java",
    JAVA / "network" / "ModPayloads.java",
    JAVA / "client" / "FlyingSwordClientInput.java",
    JAVA / "client" / "entity" / "RideableFlyingSwordRenderer.java",
    ASSETS / "models" / "item" / "rideable_flying_sword.json",
    ASSETS / "textures" / "item" / "rideable_flying_sword.png",
    ASSETS / "models" / "item" / "azure_cloud_flying_sword.json",
    ASSETS / "textures" / "item" / "flying_sword_palette.png",
    ASSETS / "textures" / "item" / "flying_sword_high_palette.png",
    ROOT / "src/main/resources/data/yuanxian/flying_sword/rules.json",
    JAVA / "entity" / "flight" / "FlyingSwordEvents.java",
    JAVA / "entity" / "flight" / "FlyingSwordLaunch.java",
    JAVA / "entity" / "flight" / "FlyingSwordInventory.java",
)

COMMON_FILES = (
    JAVA / "YuanxianMod.java",
    JAVA / "entity" / "ModEntities.java",
    JAVA / "entity" / "RideableFlyingSwordEntity.java",
    JAVA / "item" / "ModItems.java",
    JAVA / "item" / "RideableFlyingSwordItem.java",
    JAVA / "network" / "FlyingSwordInputPayload.java",
    JAVA / "network" / "FlyingSwordInputFlags.java",
    JAVA / "network" / "FlyingSwordRecallPayload.java",
    JAVA / "network" / "ModPayloads.java",
)


def read(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def png_size(path: Path) -> tuple[int, int]:
    data = path.read_bytes()
    if not data.startswith(b"\x89PNG\r\n\x1a\n") or data[12:16] != b"IHDR":
        raise ValueError("not_png")
    return struct.unpack(">II", data[16:24])


def require(text: str, needle: str, label: str, errors: list[str]) -> None:
    if needle not in text:
        errors.append(f"missing:{label}:{needle}")


def validate() -> list[str]:
    errors: list[str] = []
    for path in REQUIRED_FILES:
        if not path.exists():
            errors.append(f"missing_file:{path.relative_to(ROOT)}")
    if errors:
        return errors

    entities = read(JAVA / "entity" / "ModEntities.java")
    items = read(JAVA / "item" / "ModItems.java")
    entity = read(JAVA / "entity" / "RideableFlyingSwordEntity.java")
    launch = read(JAVA / "entity" / "flight" / "FlyingSwordLaunch.java")
    payload = read(JAVA / "network" / "FlyingSwordInputPayload.java")
    handler = read(JAVA / "network" / "ModPayloads.java")
    client_input = read(JAVA / "client" / "FlyingSwordClientInput.java")
    renderer = read(JAVA / "client" / "entity" / "RideableFlyingSwordRenderer.java")

    require(entities, 'register("rideable_flying_sword"', "entity_registration", errors)
    require(entities, ".noSave()", "transient_entity", errors)
    require(items, 'ITEMS.registerItem("rideable_flying_sword"', "item_registration", errors)
    require(items, "output.accept(RIDEABLE_FLYING_SWORD.get())", "creative_tab", errors)
    require(entity, "move(MoverType.SELF", "collision_movement", errors)
    require(entity, "setNoGravity(true)", "no_gravity", errors)
    require(entity, "resetFallDistance()", "fall_distance", errors)
    require(entity, "FlyingSwordFlight.fresh", "input_timeout", errors)
    require(entity, "lerpPositionAndRotationStep(", "client_server_transform_interpolation", errors)
    require(entity, "clientLerpSteps = steps + 2", "bounded_client_lerp_window", errors)
    fall_override = re.search(
        r"public\s+boolean\s+causeFallDamage\s*\([^)]*\)\s*\{(?P<body>.*?)\n\s*\}",
        entity,
        re.DOTALL,
    )
    if fall_override is None:
        errors.append("missing:vehicle_fall_damage_override")
    else:
        fall_body = fall_override.group("body")
        require(fall_body, "getPassengers().forEach(Entity::resetFallDistance)", "passenger_fall_reset", errors)
        require(fall_body, "return false;", "vehicle_fall_damage_blocked", errors)
        if "super.causeFallDamage" in fall_body:
            errors.append("vehicle_fall_damage_must_not_propagate_to_passenger")
    require(launch, "noBlockCollision", "collision_free_spawn", errors)
    if "getControllingPassenger(" in entity:
        errors.append("client_vehicle_coordinate_path_enabled:getControllingPassenger")

    record_match = re.search(r"record\s+FlyingSwordInputPayload\s*\(([^)]*)\)", payload)
    if record_match is None or record_match.group(1).strip() != "byte flags":
        errors.append("payload_shape_must_be_single_byte_flags")
    require(payload, "ALL_FLAGS", "payload_known_mask", errors)
    require(handler, "player.getVehicle()", "server_derives_vehicle", errors)
    require(handler, "sword.isOwnedBy(player)", "server_validates_owner", errors)

    require(client_input, "MovementInputUpdateEvent", "movement_input_event", errors)
    require(client_input, "shiftKeyDown = false", "shift_dismount_suppression", errors)
    require(client_input, "PacketDistributor.sendToServer", "key_payload_send", errors)
    require(renderer, "ItemRenderer", "item_model_renderer", errors)
    require(renderer, "ItemDisplayContext.NONE", "unmodified_item_model_context", errors)
    require(renderer, "Axis.YP.rotationDegrees(-entityYaw)", "yaw_follows_entity", errors)
    require(renderer, "entity.visualStack()", "server_synced_tier_model", errors)
    require(entity, "shouldRiderSit() { return false; }", "standing_stance", errors)
    require(launch, "TribulationManager.isActive(p)", "tribulation_launch_block", errors)
    require(launch, "FlyingSwordInventory.take(p, stack, tier)", "single_source_escrow", errors)
    require(entity, "FlyingSwordAuthority.controls", "entity_revalidates_input", errors)
    for path in (JAVA / "entity" / "flight").glob("*.java"):
        if "import net.minecraft.client" in read(path): errors.append(f"client_import_in_common:{path}")
    if "ItemDisplayContext.FIXED" in renderer:
        errors.append("renderer_must_not_reapply_fixed_display_transform")

    for path in COMMON_FILES:
        text = read(path)
        if "import net.minecraft.client" in text or "import com.example.yuanxian.client" in text:
            errors.append(f"client_import_in_common:{path.relative_to(ROOT)}")

    from gen_flying_swords import RETIRED_RECIPES, SWORDS, XUANTIE_NAME, outputs
    for path in RETIRED_RECIPES:
        if path.exists():
            errors.append(f"retired_recipe:{path.relative_to(ROOT)}")
    for path, data in outputs().items():
        if not path.exists() or path.read_bytes() != data:
            errors.append(f"generated_asset_drift:{path.relative_to(ROOT)}")
    for name in SWORDS:
        geometry = read(ASSETS / "models" / "item" / f"{name}.obj").splitlines()
        if sum(line.startswith("f ") for line in geometry) < 60: errors.append(f"missing_solid_model:{name}")
        points = [[float(v) for v in line.split()[1:]] for line in geometry if line.startswith("v ")]
        if any(max(axis) - min(axis) < .05 for axis in zip(*points)): errors.append(f"invalid_model_volume:{name}")
    lang = json.loads(read(ASSETS / "lang" / "zh_cn.json"))
    if lang.get("item.yuanxian.rideable_flying_sword") != XUANTIE_NAME: errors.append("missing_xuantie_name")
    for name, title in (("azure_cloud", "青霄飞剑"), ("xinghe", "星河飞剑"), ("taixu", "太虚飞剑")):
        if lang.get(f"item.yuanxian.{name}_flying_sword") != title: errors.append(f"missing_name:{name}")

    for locale in ("en_us", "zh_cn"):
        lang = json.loads(read(ASSETS / "lang" / f"{locale}.json"))
        for key in (
            "item.yuanxian.rideable_flying_sword",
            "entity.yuanxian.rideable_flying_sword",
        ):
            if key not in lang:
                errors.append(f"missing_lang:{locale}:{key}")

    return errors


def main() -> int:
    errors = validate()
    if errors:
        print("\n".join(errors))
        return 1
    print("rideable flying sword validation passed")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
