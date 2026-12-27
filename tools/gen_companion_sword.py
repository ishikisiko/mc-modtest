#!/usr/bin/env python3
"""Build the five Minecraft item models from the approved slim sword meshes."""
from __future__ import annotations

import argparse
import io
import json
import sys
from pathlib import Path
from zipfile import ZipFile

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from tools.equipment import mesh
from tools.held_gear.weapons import weapon
SOURCE = ROOT / "equipment/weapons/companion_sword_meshes.zip"
RESOURCE = ROOT / "src/main/resources"
ITEM = "primordial_companion_sword"
GRIP = [8, 2.33, 8]
FORMS = ("qi_refining", "foundation", "golden_core", "nascent_soul", "spirit_transformation")


# 五次显形从短剑向展翼长剑过渡。取自原五种剑的钢、刃、暗槽、金工、玉、木和缠柄色。
PROFILES = (
    ("moon", .62, -.45, 1.02), ("tide", .74, -.18, 1.16),
    ("star", .80, -.38, 1.32), ("tide", 1.06, .43, 1.42), ("star", 1.12, .58, 1.53),
)
MATERIALS = ("damask", "edge", "channel", "gold", "jade", "guard", "grip")


def form_data(archive, form, index, name):
    original = mesh.read_obj(archive.read(f"{form}/{form}.obj"), archive.read(f"{form}/{form}.mtl"))
    original = mesh.map_points(original, lambda p: (p[0]+8, p[1], p[2]+8))
    contract = geometry(original, name)
    colors = []
    for material in MATERIALS:
        data = archive.read(f"{form}/textures/{material}_albedo.png")
        with Image.open(io.BytesIO(data)) as image:
            rgb = image.convert("RGB").resize((1, 1), Image.Resampling.BOX).getpixel((0, 0))
            colors.append(bytes(rgb).hex())
    profile, spread, sweep, width = PROFILES[index]
    peak = contract["head_tip"]
    faces, texture = weapon(profile, f"yuanxian:item/{ITEM}/{form}", bottom=0, grip=GRIP[1],
                            guard=contract["head_base"][1], tip=peak[1], point=peak[2]-8,
                            width=width, spread=spread, sweep=sweep, colors=tuple(colors))
    return faces, texture, contract


def geometry(faces: list[dict], model: str) -> dict:
    points = [point for face in faces for point in face["points"]]
    tip = max(points, key=lambda point: point[1])
    # Each of the approved shapes uses the same wrapped grip. The tip is read from the mesh.
    return {
        "format": 2, "units": "model_pixels", "generator": "tools/gen_companion_sword.py",
        "model": f"yuanxian:item/{model}",
        "axes": {"length": "+y", "flat_normal": "x", "edge": "z", "center_x": 8, "center_z": 8},
        "grip_center": GRIP,
        "handle": {"y": [.83, 3.87], "half_width": .73, "half_thickness": .58},
        "collar": {"y": [3.87, 4.66], "half_width": 2.2, "half_thickness": .61},
        "butt": {"y": [0, .83], "half_width": .88, "half_thickness": .67},
        "head": {"half_width": 1.5, "half_thickness": .57, "ridge_half_thickness": .65,
                 "taper_start_y": tip[1] - 2},
        "head_base": [8, 4.66, 8], "head_tip": tip,
        "edge_axis": [0, 0, 1], "flat_axis": [1, 0, 0], "overall_y": [0, tip[1]],
        "trail": {"base": [8, 4.66, 8], "tip": [8, tip[1], 8]},
    }


def outputs() -> dict[str, bytes]:
    def encoded(data: dict) -> bytes:
        return (json.dumps(data, ensure_ascii=False, indent=2) + "\n").encode()

    assets = "assets/yuanxian"
    result = {}
    with ZipFile(SOURCE) as archive:
        for index, form in enumerate(FORMS):
            name = ITEM if index == 0 else f"{ITEM}_{form}"
            faces, texture, contract = form_data(archive, form, index, name)
            display = mesh.item_display(faces, grip=GRIP, root=ROOT)
            obj, model = mesh.obj_assets(faces, f"yuanxian:item/{name}", display, compact=True)
            if index == 0:
                model["overrides"] = [
                    {"predicate": {"yuanxian:companion_form": stage / 4}, "model": f"yuanxian:item/{ITEM}_{other}"}
                    for stage, other in enumerate(FORMS[1:], 1)
                ]
            result.update(obj)
            result[f"{assets}/models/item/{name}.json"] = encoded(model)
            result[f"{assets}/combat/{name}_geometry.json"] = encoded(contract)
            result[f"{assets}/textures/item/{ITEM}/{form}.png"] = texture
    return result


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    changed = []
    for name, content in outputs().items():
        path = RESOURCE / name
        if path.is_file() and path.read_bytes() == content:
            continue
        changed.append(name)
        if not args.check:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(content)
    if args.check:
        for name in changed:
            print(f"Outdated companion sword asset {name}")
    else:
        print(f"Updated {len(changed)} companion sword assets")
    return int(args.check and bool(changed))


if __name__ == "__main__":
    raise SystemExit(main())
