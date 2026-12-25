"""Build the two reviewed, bone-local surfaces for each regional undead."""
from __future__ import annotations

import json
import math
from functools import lru_cache
from pathlib import Path
from types import SimpleNamespace

from tools.gen_qingfeng_sword_model import decode_png_rgba, encode_png
from tools.gen_undead_roster import entry, names
from . import cuboid
from .builder import Builder
from .undead_motion import clips

ROOT = Path(__file__).resolve().parents[2]
ART = ROOT / "art/entities/undead_roster"
APPEARANCE = ROOT / "tools/undead_roster/appearance.json"
# Local corner bits: right, top, front. Preserve the authored (0, 2) diagonal
# for each tapered face; reverse the winding and the UVs together when needed.
FACES = ((0, 4, 6, 2), (1, 5, 7, 3), (0, 1, 5, 4),
         (2, 3, 7, 6), (0, 1, 3, 2), (4, 5, 7, 6))
REVERSE = {1, 3, 4}


@lru_cache(maxsize=1)
def appearance():
    data = json.loads(APPEARANCE.read_text(encoding="utf-8"))
    if data["schema"] != 1 or set(data["variants"]) != set(names()):
        raise ValueError("外观配置必须逐个声明全部亡灵")
    if data["model_scale"] != .5 or not 0 < data["far_distance"] <= 256:
        raise ValueError("亡灵模型的比例或切换距离无效")
    for name, spec in data["variants"].items():
        if spec["slot"] not in ("A", "B", "C") or not spec["design"] or not spec["description"]:
            raise ValueError("缺少选款或造型说明：" + name)
    return data


@lru_cache(maxsize=18)
def source(name):
    spec = appearance()["variants"][name]
    data = json.loads((ART / "looks" / (name + ".json")).read_text(encoding="utf-8"))
    if data["id"] != name or data["design"] != spec["design"]:
        raise ValueError("模型与选款不符：" + name)
    return data


def model_axes(v):
    # A half-turn around X converts the artist's +Y up/+Z forward convention
    # to ModelPart coordinates, for both local vectors and ZYX Euler angles.
    x, y, z = v
    return x, -y, -z


def build_model(name):
    variant = entry(name)
    return build_rig(name, source(name), variant["physical"]["shadow_radius"], appearance()["model_scale"])


def build_rig(name, data, shadow_radius, scale, *, max_yaw=35, max_pitch=25):
    builder = Builder("yuanxian:" + name, look={"bone": "head", "max_yaw": max_yaw, "max_pitch": max_pitch},
                      shadow_radius=shadow_radius)
    model = builder.model
    model.scale = scale
    for joint in data["bones"]:
        builder.bone(joint["name"], joint["parent"], at_local=model_axes(joint["pivot"]),
                     rot=model_axes(joint["rotation"]))
    # Only gait measurement uses these boxes. The surface renderer never draws them.
    builder.box_local("body", "torso", (-6, -19, -4), (12, 19, 8))
    model.strike = {k: model_axes(v) for k, v in data.get("strike", {}).items()}
    model.soles = {}
    for side in ("left", "right"):
        bone = "leg_" + side
        height = -model.bone(bone).pivot[1]
        # Derive both the gait proxy and the ground correction from the actual
        # toe and heel extents. Animated poses are shared between the two meshes.
        foot = [v for tier in ("near", "far") for box in data[tier] if box["bone"] == bone
                for v in corners(box) if v[1] > height - 5]
        if not foot or abs(max(v[1] for v in foot) - height) > .001:
            raise ValueError(name + " 缺少着地的脚底：" + bone)
        model.soles[bone] = foot
        heel = max(v[2] for v in foot)
        toe = min(v[2] for v in foot)
        width = math.ceil(max(v[0] for v in foot) - min(v[0] for v in foot))
        builder.box_local(bone, "sole_" + side, (min(v[0] for v in foot), height-2, toe),
                          (width, 2, math.ceil(heel-toe)))
    return model


def corners(box):
    """The eight actual corners of an oriented, optionally tapered solid in bone space."""
    width, height, depth = box["size"]
    top_width, top_depth, shift_x, shift_z = box.get("top", (width, depth, 0, 0))
    if min(width, height, depth, top_width, top_depth) <= 0:
        raise ValueError("无效的实体构件：" + box["material"])
    transform = cuboid.bone_matrix(box["center"], tuple(map(math.radians, box["rotation"])))
    result = []
    for index in range(8):
        top = index & 2
        sign = 1 if top else -1
        x = (1 if index & 1 else -1) * (top_width if top else width) + sign * shift_x
        z = (1 if index & 4 else -1) * (top_depth if top else depth) + sign * shift_z
        point = cuboid.mat_apply(transform, (x / 2, sign * height / 2, z / 2))
        result.append(model_axes(point))
    return result


def atlas(name):
    return read_atlas(ART / "looks" / (name + ".png"))


def read_atlas(path):
    width, height, pixels = decode_png_rgba(path.read_bytes())
    # Source alpha: 0 outside an island, 255 diffuse, otherwise additive intensity.
    blank = (0, 0, 0, 0)
    diffuse = [[blank] * width for _ in range(height)]
    eyes = [[blank] * width for _ in range(height)]
    for i, alpha in enumerate(pixels[3::4]):
        if not alpha:
            continue
        y, x = divmod(i, width)
        color = pixels[4*i:4*i+3]
        diffuse[y][x] = (*color, 255)
        if alpha != 255:
            eyes[y][x] = (*[round(v * alpha / 255) for v in color], 255)
    return diffuse, eyes


def surface_parts(model, boxes, eyes):
    width, height = model.texture_size
    groups = {}
    for box in boxes:
        bone = box["bone"]
        if bone not in groups:
            model.bone(bone)  # reject unbound geometry
            groups[bone] = {"bone": bone, "quads": [], "glow": []}
        part = groups[bone]
        vertices = corners(box)
        for side, (face, tile) in enumerate(zip(FACES, box["uv"], strict=True)):
            if tile is None:
                continue
            x, y, w, h = tile
            if min(x, y) < 0 or min(w, h) < 1 or x+w > width or y+h > height:
                raise ValueError(f"{model.id} {bone} UV 超出贴图：{tile}")
            if any(eyes[j][i][3] for j in range(y, y+h) for i in range(x, x+w)):
                part["glow"].append(len(part["quads"]))
            # Keep the endpoints just inside the nearest-sampled texels.
            u0, u1 = (x + .002) / width, (x + w - .002) / width
            v0, v1 = (y + .002) / height, (y + h - .002) / height
            uv = ((u0, v0), (u1, v0), (u1, v1), (u0, v1))
            order = (0, 3, 2, 1) if side in REVERSE else (0, 1, 2, 3)
            part["quads"].append([cuboid._num(n, 7) for k in order for n in (*vertices[face[k]], *uv[k])])
    return list(groups.values())


def finalize(built):
    finish_surface(built, source(built.name), atlas(built.name), appearance()["far_distance"])


def finish_surface(built, data, textures, far_distance):
    built.texture, built.glow = textures
    model = built.model
    model.texture_size = (len(built.texture[0]), len(built.texture))
    built.surface = {
        "schema": 1, "id": model.id,
        "parts": surface_parts(model, data["near"], built.glow),
        "far_distance": far_distance,
        "far_parts": surface_parts(model, data["far"], built.glow),
    }
    model.surface = built.surface
    built.model_doc = cuboid.model_json(model)
    built.model_doc["surface_mesh"] = f"yuanxian:beast/{built.name}_surface.json"


def extra_outputs(built):
    filename = ROOT / f"src/main/resources/assets/yuanxian/beast/{built.name}_surface.json"
    encoded = json.dumps(built.surface, separators=(",", ":"), allow_nan=False)
    outputs = {filename: (encoded + "\n").encode()}
    if built.name in ("wandering_corpse", "bone_archer"):
        folder = ART / entry(built.name)["family"]
        truth = {key: built.model_doc[key] for key in ("schema", "id", "texture", "surface_mesh")}
        for tier in ("near", "far"):
            truth[tier] = [box["uv"] for box in source(built.name)[tier]]
        mask = [[(a, a, a, 255) for _, _, _, a in row] for row in built.texture]
        outputs[folder / "uv_truth.json"] = (json.dumps(truth, separators=(",", ":")) + "\n").encode()
        outputs[folder / "model_uv_islands_mask.png"] = encode_png(mask)
    return outputs


def definition(name):
    return SimpleNamespace(build_model=lambda: build_model(name), paint=lambda _: None,
                           glow=lambda _: None, clips=clips, finalize=finalize, extra_outputs=extra_outputs)
