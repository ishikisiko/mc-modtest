"""将已确认的宝箱体块及像素材质导出为 NeoForge 模型、碰撞和方块物品资源。

作者坐标以箱子底面中心为原点，正 Z 指向锁扣，一格为 16 单位。
檐口截面依次记录半宽、半深、切角和高度。碰撞取标记体块的阶梯包络。
"""

from __future__ import annotations

import argparse
import json
import io
import math
import re
from dataclasses import dataclass
from pathlib import Path

from PIL import Image, ImageOps

from tools.equipment.geometry import cross, normalize
from tools.equipment.mesh import gui_transform, obj_assets
from tools.language_assets import language_text, load_language


ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "blueprints/treasure_chests"
RESOURCES = ROOT / "src/main/resources"
NAMESPACE = json.loads((ROOT / "tools/branding.json").read_text())["namespace"]
ASSETS = RESOURCES / "assets" / NAMESPACE
MODEL_PATH = "block/treasure_chest"
TEXTURE_ID = f"{NAMESPACE}:block/treasure_chest/surfaces"
GEOMETRY = ROOT / "src/main/java/com/example/myvillage/block/TreasureChestGeometry.java"
Vector = tuple[float, float, float]


@dataclass(frozen=True)
class Panel:
    points: tuple[Vector, ...]
    material: str


def prism(lower, upper, material: str, top: str) -> list[Panel]:
    sides = []
    for i, bottom in enumerate(lower):
        next_index = (i + 1) % len(lower)
        sides.append(Panel((bottom, lower[next_index], upper[next_index], upper[i]), material))
    return sides + [Panel(upper, top), Panel(lower[::-1], material)]


def box(bounds, material: str, top: str) -> list[Panel]:
    x, y, z, X, Y, Z = bounds
    return prism(((x, y, Z), (X, y, Z), (X, y, z), (x, y, z)),
                 ((x, Y, Z), (X, Y, Z), (X, Y, z), (x, Y, z)), material, top)


def section(w, d, cut, y):
    return ((-w + cut, y, d), (w - cut, y, d), (w, y, d - cut), (w, y, -d + cut),
            (w - cut, y, -d), (-w + cut, y, -d), (-w, y, -d + cut), (-w, y, d - cut))


def inlay(part: dict, bitmap: list[str]) -> list[Panel]:
    cx, cy = part["center"]
    step = part["step"]
    at = part["at"]
    left = cx - len(bitmap[0]) * step / 2

    def position(u, v) -> Vector:
        match part["plane"]:
            case "front":
                return u, v, at
            case "top":
                return u, at, -v
            case "side":
                return at, v, -math.copysign(1, at) * u
            case plane:
                raise ValueError(f"未知纹样平面 {plane}")

    panels = []
    for row, pixels in enumerate(bitmap):
        y = cy + (len(bitmap) / 2 - 1 - row) * step
        for stroke in re.finditer(r"#+", pixels):
            x, right = left + stroke.start() * step, left + stroke.end() * step
            panels.append(Panel((position(x, y), position(right, y), position(right, y + step),
                                 position(x, y + step)), part["material"]))
    return panels


def mesh(part: dict, patterns: dict) -> list[Panel]:
    material = part["material"]
    top = part.get("top", material)
    match part["type"]:
        case "box":
            return box(part["bounds"], material, top)
        case "shell":
            w, d, bottom, rim = part["size"]
            inset = .76
            inner = bottom + .83
            bounds = [
                (-w, bottom, -d, w, bottom + .84, d),
                (-w, inner, d - inset, w, rim, d),
                (-w, inner, -d, w, rim, -d + inset),
                (-w, inner, -d + inset, -w + inset, rim, d - inset),
                (w - inset, inner, -d + inset, w, rim, d - inset),
            ]
            return [face for bounds in bounds for face in box(bounds, material, part["interior"])]
        case "cornice":
            return prism(section(*part["low"]), section(*part["high"]), material, top)
        case "plate" | "diamond":
            x, y = part["center"]
            w, h = part["size"]
            if part["type"] == "diamond":
                outline = ((0, -h), (w, 0), (0, h), (-w, 0))
            else:
                cut = part["cut"]
                outline = ((-w + cut, -h), (w - cut, -h), (w, -h + cut), (w, h - cut),
                           (w - cut, h), (-w + cut, h), (-w, h - cut), (-w, -h + cut))
            back, front = (tuple((x + u, y + v, z) for u, v in outline) for z in part["depth"])
            return prism(back, front, part["edge"], material)
        case "inlay":
            return inlay(part, patterns[part["pattern"]])
        case kind:
            raise ValueError(f"未知宝箱体块 {kind}")


def dot(a: Vector, b: Vector) -> float:
    return sum(x * y for x, y in zip(a, b))


def textured_faces(panels: list[Panel], materials: dict, tile: int, size: tuple[int, int]) -> list[dict]:
    faces = []
    for panel in panels:
        a, b, c, *_ = panel.points
        tangent = normalize(tuple(q - p for p, q in zip(a, b)))
        normal = normalize(cross(tangent, tuple(q - p for p, q in zip(a, c))))
        bitangent = cross(normal, tangent)
        texture_x, texture_y = materials[panel.material]
        points, uv = [], []
        for p in panel.points:
            x, y, z = p
            if not (-8 <= x <= 8 and 0 <= y <= 16 and -8 <= z <= 8):
                raise ValueError(f"宝箱顶点越出单格 {p}")
            # 作者视图的正面为正 Z。Minecraft 的默认正面朝北。
            points.append((8 - x, y, 8 - z))
            u, v = dot(p, tangent) * 4.4 + 59, dot(p, bitangent) * 4.4 + 47
            if not (0 <= u < tile and 0 <= v < tile):
                raise ValueError(f"纹理超出 {panel.material} 的像素范围：{u:.2f}, {v:.2f}")
            uv.append(((texture_x + u) / size[0], (texture_y + v) / size[1]))
        count = len(points)
        # 共享 OBJ 导出器写四点面。切角盖面和锁牌拆成三角形，末点按烘焙器规则重复。
        quads = [(0, 1, 2, 3)] if count == 4 else [(0, i, i + 1, i + 1) for i in range(1, count - 1)]
        for indices in quads:
            faces.append({
                "points": [points[i] for i in indices], "uv": [uv[i] for i in indices],
                "part": panel.material, "texture": TEXTURE_ID,
            })
    return faces


def collision_band(part: dict) -> tuple[float, float, float, float]:
    match part["type"]:
        case "shell":
            w, d, _, rim = part["size"]
            return w, d, 0, rim
        case "box":
            x, y, z, X, Y, Z = part["bounds"]
            if x != -X or z != -Z:
                raise ValueError("碰撞主体必须与箱体中心对齐")
            return X, Z, y, Y
        case "cornice":
            w, d, _, y = part["low"]
            W, D, _, Y = part["high"]
            return min(w, W), min(d, D), y, Y
        case kind:
            raise ValueError(f"碰撞主体不能使用 {kind}")


def collision_java(chests: list[dict]) -> str:
    cases = []
    for chest in chests:
        bands = [collision_band(part) for part in chest["body"] + chest["lid"] if part.get("collision")]
        # 箱盖缝按主体连续面处理，以免视线或弹射物从不足一像素的缝中穿过。
        bands.sort(key=lambda band: band[2])
        reach = 0.0
        joined = []
        for w, d, y, Y in bands:
            joined.append(f"                    new Band({w:g}, {d:g}, {min(y, reach):g}, {Y:g})")
            reach = max(Y, reach)
        cases.append(f"            case {chest['tier'].upper()} -> List.of(\n" + ",\n".join(joined) + ");")
    return (
        "package com.example.myvillage.block;\n\n"
        "import java.util.List;\n\n"
        "// 由 tools.gen_treasure_chests 从宝箱主体生成。\n"
        "final class TreasureChestGeometry {\n"
        "    record Band(double halfWidth, double halfDepth, double bottom, double top) {}\n\n"
        "    static List<Band> bands(TreasureChestBlock.Tier tier) {\n"
        "        return switch (tier) {\n"
        + "\n".join(cases)
        + "\n        };\n    }\n\n    private TreasureChestGeometry() {}\n}\n"
    )


def json_bytes(value: dict) -> bytes:
    return (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode()


def png(image: Image.Image) -> bytes:
    stream = io.BytesIO()
    image.save(stream, "PNG", optimize=True)
    return stream.getvalue()


def fragment_icon() -> bytes:
    colors = {".": (0, 0, 0, 0), "b": "#503628", "d": "#936b49", "p": "#d7ad76",
              "l": "#f1d69c", "i": "#504a43", "r": "#9b4334", "g": "#ccb46b"}
    rows = [
        "................", "......b..bb.....", "....bbpbbppbbb..", "...bdpppllplldb.",
        "...bplilpliplpb.", "..bdplilplidlpb.", "..bplllpllilpb..", "..bplilpllllpb..",
        ".bdplidlpiilpb..", ".bpllllplilpdb..", ".bppprrpplllb...", ".bdprgrplpdb....",
        ".bpdrrppdbb.....", "..bdppdbb.......", "...bbbb.........", "................",
    ]
    icon = Image.new("RGBA", (16, 16))
    from PIL import ImageColor
    for y, row in enumerate(rows):
        for x, key in enumerate(row):
            if key != ".":
                icon.putpixel((x, y), ImageColor.getcolor(colors[key], "RGBA"))
    return png(icon)


def outputs() -> dict[Path, bytes]:
    data = json.loads((SOURCE / "catalogue.json").read_text())
    atlas = SOURCE / "surfaces.png"
    with Image.open(atlas) as image:
        size = image.size
        palette = data["viewed_palette"]
        viewed = ImageOps.colorize(image.convert("L"), black=palette["shadow"], white=palette["highlight"])
        opened_texture = png(viewed)
    tile = data["tile_size"]
    materials = data["materials"]
    for name, (x, y) in materials.items():
        if x % tile or y % tile or not (0 <= x <= size[0] - tile and 0 <= y <= size[1] - tile):
            raise ValueError(f"{name} 的材质格越出图集")
    files = {
        ASSETS / "textures/block/treasure_chest/viewed.png": opened_texture,
        ASSETS / "textures/item/technique_fragment.png": fragment_icon(),
        ASSETS / "models/item/technique_fragment.json": json_bytes({
            "parent": "minecraft:item/generated", "textures": {"layer0": f"{NAMESPACE}:item/technique_fragment"}}),
        ASSETS / "models/block/treasure_chest/viewed.mtl":
            f"newmtl m0\nKd 1 1 1\nKa 0 0 0\nd 1\nmap_Kd {NAMESPACE}:block/treasure_chest/viewed\n".encode(),
        GEOMETRY: collision_java(data["chests"]).encode(),
        ASSETS / "textures/block/treasure_chest/surfaces.png": atlas.read_bytes(),
    }
    language = ASSETS / "lang/zh_cn.json"
    original = load_language(language.read_text(encoding="utf-8"))
    names = dict(original)
    names.update({
        "item.yuanxian.technique_fragment": "功法残卷",
        "item.yuanxian.technique_fragment.named": "《%s》残卷",
        "item.yuanxian.technique_fragment.use": "集齐 %s 张同名残卷，叠在手中右键合为秘籍。",
        "item.yuanxian.technique_fragment.missing": "手中还差 %s 张同名残卷。",
    })
    for chest in data["chests"]:
        tier = chest["tier"]
        block = f"{tier}_treasure_chest"
        panels = [
            panel for part in chest["body"] + chest["lid"]
            for panel in mesh(part, data["patterns"])
        ]
        faces = textured_faces(panels, materials, tile, size)
        meshes, model = obj_assets(faces, f"{NAMESPACE}:{MODEL_PATH}/{tier}")
        files.update({RESOURCES / path: content for path, content in meshes.items()})
        names[f"block.{NAMESPACE}.{block}"] = chest["name"]
        files[ASSETS / f"blockstates/{block}.json"] = json_bytes({
            "variants": {
                f"facing={facing}": {"model": f"{NAMESPACE}:block/{block}_personal", "y": rotation}
                for facing, rotation in zip(("north", "east", "south", "west"), (0, 90, 180, 270))
            }
        })
        model.update(parent="minecraft:block/block", ambientocclusion=False, textures={"particle": chest["particle"]})
        files[ASSETS / f"models/block/{block}.json"] = json_bytes(model)
        model_id = f"{NAMESPACE}:block/{block}"
        files[ASSETS / f"models/block/{block}_viewed.json"] = json_bytes({
            **model, "mtl_override": f"{NAMESPACE}:models/block/treasure_chest/viewed.mtl"})
        files[ASSETS / f"models/block/{block}_personal.json"] = json_bytes({
            "loader": "neoforge:composite", "textures": {"particle": chest["particle"]},
            "children": {"unopened": {"parent": model_id}, "viewed": {"parent": model_id + "_viewed"}},
            "item_render_order": ["unopened"],
        })
        files[ASSETS / f"models/item/{block}.json"] = json_bytes({
            "parent": f"{NAMESPACE}:block/{block}",
            "display": {"gui": gui_transform(faces, rotation=[27, 225, 0], extent=14.4)},
        })
        files[RESOURCES / f"data/{NAMESPACE}/loot_table/blocks/{block}.json"] = json_bytes({
            "type": "minecraft:block",
            "pools": [{
                "rolls": 1,
                "entries": [{"type": "minecraft:item", "name": f"{NAMESPACE}:{block}"}],
                "conditions": [{"condition": "minecraft:survives_explosion"}],
            }],
        })
    files[language] = language_text(original, names).encode()
    return files


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    mismatches = []
    for path, content in outputs().items():
        if path.is_file() and path.read_bytes() == content:
            continue
        if args.check:
            mismatches.append(path.relative_to(ROOT))
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(content)
    for path in mismatches:
        print(f"宝箱资源需要重新生成：{path}")
    if mismatches:
        return 1
    print("三档宝箱模型、碰撞、材质、物品和掉落资源已核对")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
