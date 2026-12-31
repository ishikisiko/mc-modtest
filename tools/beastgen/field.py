"""Build the two surface levels and native motion set for the provincial creatures."""

import json
from functools import lru_cache
from types import SimpleNamespace

from ..field_encounters.hostiles import SOURCE as HOSTILE_SOURCE
from ..field_encounters.hostiles import catalogue as hostile_catalogue
from ..field_encounters.provincial import catalogue
from ..gen_qingfeng_sword_model import encode_png
from . import (
    cuboid,
    field_aqua,
    field_shells,
    field_surface,
    field_upright,
    field_wildlife,
    field_wings,
)
from .build import REPO, RESOURCES, paths
from .field_motion import clips
from .field_rig import Rig, xyz

SOURCE = REPO / "blueprints/beasts/field_encounters"
FAUNA = {group["fauna"]["id"]: group["fauna"] for group in catalogue()["biomes"]}
HOSTILES = {row["id"]: row for row in hostile_catalogue()}
NAMES = ("tide_mud_crab", "hook_jaw_scorpion", "tide_dragon", "stele_ape", *FAUNA, *HOSTILES)
SHADOW = {"tide_mud_crab": 0.85, "hook_jaw_scorpion": 0.85, "tide_dragon": 3.6, "stele_ape": 4.0}

SCULPTS = {
    **field_wildlife.BUILDERS,
    "tide_mud_crab": field_shells.crab,
    "hook_jaw_scorpion": field_shells.scorpion,
    "tidal_hammer_shrimp": field_shells.shrimp,
    "emberback_beetle": field_shells.beetle,
    "buttress_root_mantis": field_shells.mantis,
    "windcut_vulture": lambda r: field_wings.raptor(r, False),
    "oak_canopy_owl": lambda r: field_wings.raptor(r, True),
    "rift_eared_bat": field_wings.bat,
    "parawing_marten": field_wings.marten,
    "stonebank_heron": field_wings.wader,
    "saltbill_runner": field_wings.wader,
    "pine_crested_pheasant": field_wings.wader,
    "springcup_snail": field_aqua.snail,
    "combspine_seahorse": field_aqua.seahorse,
    "icecrack_blind_eel": field_aqua.eel,
    "coral_crown_scorpionfish": field_aqua.reef_fish,
    "tide_dragon": field_aqua.dragon,
    "stele_ape": field_upright.ape,
    "hanging_root_fiend": field_upright.tree_spirit,
    "lava_channel_golem": field_upright.sentinel,
    "old_ford_guard": field_upright.sentinel,
}


def definition(name):
    return SimpleNamespace(
        build_model=lambda: model(name),
        clips=clips,
        paint=transparent,
        glow=transparent,
        finalize=lambda built: field_surface.finish(built, rig(name)),
        extra_outputs=extra_outputs,
    )


def transparent(_):
    return None


@lru_cache(maxsize=len(NAMES))
def rig(name):
    directory = HOSTILE_SOURCE / "models" if name in HOSTILES else SOURCE
    data = json.loads((directory / f"{name}.json").read_text())
    if data["schema"] != 1 or data["id"] != f"yuanxian:{name}":
        raise ValueError(f"原稿身份错误 {name}")
    rule = FAUNA.get(name) or HOSTILES.get(name)
    if rule and data["source_model"] != rule["source_model"]:
        raise ValueError(f"模型与预览目录不一致 {name}")
    if name in FAUNA:
        scale = rule["model_scale"]
        for bone in data["bones"]:
            bone["origin"] = [value * scale for value in bone["origin"]]
            for box in bone["boxes"]:
                for i in range(15):
                    box["transform"][i] *= scale
    result = Rig(name, data)
    SCULPTS[name](result)
    return result


def model(name):
    creature = rig(name)
    origins = {}
    bones = []
    feet = {leg.foot for leg in creature.legs}
    for part in field_surface.local_parts(creature):
        key, parent = part["name"], part["parent"]
        base = origins[parent] if parent else (0, 0, 0)
        origins[key] = part["origin"]
        x, y, z = xyz(a - b for a, b in zip(part["origin"], base))
        bone = cuboid.Bone(key, parent, (x, y if parent else y + 24, z))
        if key in feet:
            # Gait sampling reads these sole contacts, but only the mesh is drawn.
            bottom = 16 * part["origin"][1]
            bone.cubes.append(cuboid.Cube(key, (-0.5, bottom - 1, -0.5), (1, 1, 1)))
        bones.append(bone)
    look = "head" if "head" in origins else "root"
    shadow = (
        SHADOW[name] if name in SHADOW else (HOSTILES if name in HOSTILES else FAUNA)[name]["size"][0] * 0.42
    )
    result = cuboid.Model(
        creature.data["id"],
        bones,
        {"bone": look, "max_yaw": 12 if look == "head" else 0, "max_pitch": 9 if look == "head" else 0},
        shadow,
    )
    result.rig = creature
    return result


def extra_outputs(built):
    path = RESOURCES / f"assets/yuanxian/beast/{built.name}_surface.json"
    outputs = {path: (json.dumps(built.surface, separators=(",", ":"), allow_nan=False) + "\n").encode()}
    if built.name == "pine_smoke_fox":
        # 背毛、双尾、颈毛、爪鼻、尾环、尾梢。两级网格共用这套材质，眼睛沿用原发光层。
        palette = ("8c9da9", "cedddf", "f4efe4", "363942", "576575", "354353")
        skin, _ = field_surface.atlas(built.model.rig, palette)
        texture = paths(built.name)["texture"].with_stem(built.name + "_elite")
        outputs[texture] = encode_png(skin)
    return outputs
