#!/usr/bin/env python3
"""Export the authored 64-pixel manual textures and their item model overrides."""
from __future__ import annotations

import argparse
import io
import json
from pathlib import Path
import sys

from PIL import Image

ROOT = Path(__file__).resolve().parents[1]
NAMESPACE = json.loads((ROOT / "tools/branding.json").read_text())["namespace"]
ASSETS = ROOT / "src/main/resources/assets" / NAMESPACE
ART = ROOT / "art/technique_manuals"
TEXTURE_DIR = ASSETS / "textures/item"
MODEL_DIR = ASSETS / "models/item"
CATEGORIES = ("core", "active", "movement", "body")
GRADES = ("huang", "xuan", "di", "tian")
SIZE = 64
FOLDER = "technique_manuals"
PREDICATE = f"{NAMESPACE}:manual_style"
# 1.21.1 clamps item properties to [0, 1]. Binary fractions avoid rounding at a threshold.
STYLE_STEPS = 32


def json_bytes(data) -> bytes:
    return (json.dumps(data, ensure_ascii=False, indent=2) + "\n").encode()


def png(image: Image.Image) -> bytes:
    stream = io.BytesIO()
    image.save(stream, "PNG")
    return stream.getvalue()


def load_png(path: Path) -> Image.Image:
    with Image.open(path) as image:
        if image.size != (SIZE, SIZE) or image.mode != "RGBA":
            raise ValueError(f"Expected {SIZE}×{SIZE} RGBA: {path}")
        if not set(image.getchannel("A").getdata()) <= {0, 255}:
            raise ValueError(f"Expected binary alpha: {path}")
        return image.copy()


def compose(base: Image.Image, tint: Image.Image, color: str) -> Image.Image:
    rgb = tuple(bytes.fromhex(color))
    layer = Image.new("RGBA", tint.size)
    layer.putdata([
        tuple(value * factor // 255 for value, factor in zip(pixel[:3], rgb)) + (pixel[3],)
        for pixel in tint.getdata()
    ])
    return Image.alpha_composite(base, layer)


def variant_styles() -> list[dict]:
    styles = json.loads((ART / "styles.json").read_text())
    if [style["name"] for style in styles[:len(CATEGORIES)]] != list(CATEGORIES):
        raise ValueError("Manual artwork needs the four category defaults")
    if len(set(style["name"] for style in styles)) != len(styles):
        raise ValueError("Duplicate manual artwork")
    variants = [s for s in styles if s["name"] not in CATEGORIES]
    if len(variants) >= STYLE_STEPS:
        raise ValueError("Manual style predicates exceed the supported range")
    return styles


def outputs(assets: Path = ASSETS, texture_dir: Path | None = None) -> dict[Path, bytes]:
    styles = variant_styles()
    colors = json.loads((ASSETS / "cultivation_panel.json").read_text())["grades"]
    textures = texture_dir if texture_dir is not None else assets / "textures/item"
    models = assets / "models/item"
    files = {}
    indexed = {art["name"]: i / STYLE_STEPS for i, art in enumerate(styles[len(CATEGORIES):], start=1)}

    for art in styles:
        name = art["name"]
        base, tint = (load_png(ART / f"{name}{suffix}.png") for suffix in ("", "_tint"))
        for rank, grade in enumerate(GRADES, start=1):
            path = f"{FOLDER}/{grade}/{name}"
            if rank <= 2:
                texture = png(compose(base, tint, colors[rank]["color"]))
            else:
                source = ART / f"{name}_{grade}.png"
                load_png(source)
                texture = source.read_bytes()
            files[textures / f"{path}.png"] = texture

            if texture_dir is not None:
                continue
            model = {"parent": "minecraft:item/generated", "textures": {"layer0": f"{NAMESPACE}:item/{path}"}}
            if name in CATEGORIES:
                overrides = [
                    {"predicate": {PREDICATE: indexed[variant["name"]]},
                     "model": f"{NAMESPACE}:item/{FOLDER}/{grade}/{variant['name']}"}
                    for variant in styles if variant["category"] == name and variant["name"] in indexed
                ]
                if overrides:
                    model["overrides"] = overrides
                files[models / f"manual_{name}_{grade}.json"] = json_bytes(model)
            else:
                files[models / f"{path}.json"] = json_bytes(model)

    basic = compose(load_png(ART / "core.png"), load_png(ART / "core_tint.png"), "FFFFFF")
    files[textures / "basic_breathing_manual.png"] = png(basic)
    if texture_dir is None:
        files[models / "basic_breathing_manual.json"] = json_bytes({
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"{NAMESPACE}:item/basic_breathing_manual"},
        })
        files[assets / "manual_art.json"] = json_bytes([
            {**style, "value": indexed[style["name"]]} for style in styles if style["name"] in indexed
        ])
    return files


def preview(files: dict[Path, bytes], target: Path) -> None:
    styles = variant_styles()
    gap = 4
    grid = SIZE + gap
    sheet = Image.new("RGBA", (grid * len(GRADES) + gap, grid * len(styles) + gap), "#8b8b8b")
    for y, style in enumerate(styles):
        for x, grade in enumerate(GRADES):
            path = TEXTURE_DIR / FOLDER / grade / (style["name"] + ".png")
            with Image.open(io.BytesIO(files[path])) as art:
                sheet.alpha_composite(art, (x * grid + gap, y * grid + gap))
    target.mkdir(parents=True, exist_ok=True)
    path = target / "manual_textures_preview.png"
    sheet.save(path)
    print(f"wrote {path}")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--preview", type=Path, nargs="?", const=ROOT / "out/preview/technique_manuals")
    parser.add_argument("--texture-dir", type=Path, help="export just the textures to a different directory")
    args = parser.parse_args(argv)
    files = outputs(texture_dir=args.texture_dir)
    if args.preview:
        preview(outputs() if args.texture_dir is not None else files, args.preview)
    stale = [path for path, data in files.items() if not path.is_file() or path.read_bytes() != data]
    if args.check:
        for path in stale:
            print(f"{path} is out of date; run tools/gen_manual_textures.py", file=sys.stderr)
        return int(bool(stale))
    for path in stale:
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(files[path])
    if stale:
        print(f"wrote {len(stale)} manual artwork files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
