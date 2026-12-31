"""运行 python3 tools/workshop_golem/generate.py [--check] 生成或校验傀儡、接口和魔杖。"""
import argparse
from io import BytesIO
import json
from pathlib import Path
import sys
from PIL import Image, ImageDraw

root = Path(__file__).resolve().parents[2]
assets = root / "src/main/resources/assets/yuanxian"
if str(root) not in sys.path:
    sys.path.insert(0, str(root))

from tools.held_gear.relics import accessory
from tools.item_icons import png
from tools.workshop_golem.appearance import animations, appearances

outputs = {}


def write(relative, value):
    outputs[assets / relative] = (json.dumps(value, ensure_ascii=False, separators=(",", ":")) + "\n").encode()


def texture(relative, size, painter):
    image = Image.new("RGBA", size)
    painter(ImageDraw.Draw(image))
    buffer = BytesIO()
    image.save(buffer, format="PNG")
    outputs[assets / "textures" / relative] = buffer.getvalue()


def socket(draw):
    draw.rectangle((0, 0, 15, 15), fill="#292c2b")
    draw.rectangle((1, 1, 14, 14), fill="#755849")
    draw.rectangle((2, 2, 13, 13), fill="#b59462")
    draw.rectangle((3, 3, 12, 12), fill="#46433b")
    draw.rectangle((6, 4, 9, 11), fill="#28584e")
    draw.rectangle((7, 5, 8, 10), fill="#9ad6ae")
    for x,y in ((4,4),(11,4),(4,11),(11,11)):
        draw.point((x,y), fill="#ddb877")


parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--check", action="store_true", help="只比对，不写入资源")
args = parser.parse_args()
models = {}
for name, (geometry, atlas) in appearances().items():
    models[name] = geometry
    outputs[assets / f"textures/entity/workshop_golem/{name}.png"] = atlas
write("workshop_golem/body.json", models)
outputs[assets / "workshop_golem/motion.json"] = animations(models)
texture(Path("block/golem_socket.png"), (16, 16), socket)
for icon in ("golem_wand", "dormant_golem"):
    outputs[assets / f"textures/item/{icon}.png"] = png(icon)
files, tool = accessory("golem_wand", "yuanxian:item/golem_wand")
for name, data in files.items():
    outputs[root / "src/main/resources" / name] = data
write("models/item/golem_wand.json", tool)
write("models/item/dormant_golem.json", {"parent":"minecraft:item/generated", "textures":{"layer0":"yuanxian:item/dormant_golem"}})
write("models/item/golem_socket.json", {"parent": "yuanxian:block/golem_socket"})
rotations = {"north": 0, "east": 90, "south": 180, "west": 270}
write("blockstates/golem_socket.json", {"variants": {
    f"facing={face}": {"model": "yuanxian:block/golem_socket", "y": angle} for face, angle in rotations.items()
}})
faces = {k: {"texture": "#stone"} for k in ("down", "up", "north", "south", "west", "east")}
write("models/block/golem_socket.json", {
    "parent": "minecraft:block/block",
    "textures": {"stone": "minecraft:block/polished_deepslate", "front": "yuanxian:block/golem_socket", "particle": "#stone"},
    "elements": [
        {"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces},
        {"from": [2, 2, -1.5], "to": [14, 14, 0], "faces": {**faces, "north": {"texture": "#front"}}},
        {"from": [3, 16, -3], "to": [13, 17.5, 0],
         "faces": {**faces, "up": {"texture": "#front"}, "north": {"texture": "#front"}}},
    ]
})

changed = [path for path, data in outputs.items() if not path.is_file() or path.read_bytes() != data]
if args.check and changed:
    raise SystemExit("傀儡资源与生成器不一致：\n" + "\n".join(str(path.relative_to(root)) for path in changed))
for path in changed:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(outputs[path])
print(f"机关傀儡：{len(models)} 套模型，{len(outputs)} 份资源，更新 {len(changed)} 份。")
