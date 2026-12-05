#!/usr/bin/env python3
"""Render the generated alchemy casting and its fitted modules without Minecraft."""
import argparse
import base64
import json
from pathlib import Path
import struct
import sys

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from tools.alchemy_array.castings import TIERS


def main():
    import numpy as np
    from PIL import Image
    from tools.beastgen.preview import Frame, render

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=ROOT / "out/preview/alchemy_array/castings")
    parser.add_argument("--tier", choices=TIERS, default="bronze")
    parser.add_argument("--working", action="store_true", help="Show the window flame at rest pose.")
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    assets = ROOT / "src/main/resources/assets/yuanxian"
    mesh = json.loads((assets / f"alchemy_array/casting_{args.tier}.json").read_text())
    image = Image.open(assets / f"textures/block/alchemy_casting_{args.tier}.png").convert("RGBA")
    texture = np.asarray(image, dtype=np.float32) / 255
    quads = []
    sections = [mesh["body"], *(bay[1] for bay in mesh["bays"])]
    if args.working:
        sections.append(mesh["fire"])
    for section in sections:
        for face in struct.iter_unpack("<12h3bBB", base64.b64decode(section)):
            points = np.array(face[:12], dtype=float).reshape((4, 3)) / 1024
            material = face[15]
            x, y = (material % 8) * 2, (material // 8) * 2
            uv = [(x, y), (x + 2, y), (x + 2, y + 2), (x, y + 2)]
            quads.append((points, uv, texture, None))
    height = mesh["height"]
    cameras = {"front": (0, .12, 1), "quarter": (1, .44, 1.52), "rear": (.9, .42, -1.5)}
    for name, camera in cameras.items():
        frame = Frame(camera, 900, 800, 640 / height, (0, height / 2, 0), ss=1)
        render(quads, frame, bg=(193, 189, 176), ground=False, body_rot=180, cull=False).save(args.out / f"{args.tier}-{name}.png")
    print(args.out)


if __name__ == "__main__":
    main()
