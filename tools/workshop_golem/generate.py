"""Export the workshop preview cuboids and pixel textures for the vanilla renderer."""
from pathlib import Path
import json
import sys
from PIL import Image, ImageDraw

root = Path(__file__).resolve().parents[2]
assets = root / "src/main/resources/assets/yuanxian"


def write(relative, value):
    target = assets / relative
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(value, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")


def texture(relative, size, painter):
    dest = assets / "textures" / relative
    dest.parent.mkdir(parents=True, exist_ok=True)
    image = Image.new("RGBA", size)
    painter(ImageDraw.Draw(image))
    image.save(dest)


def grain(draw):
    shades = ["#ffffff", "#f5f2ec", "#e5e4e0", "#eeede7", "#f9f9f5"]
    for y in range(64):
        for x in range(64):
            draw.point((x, y), fill=shades[((x // 2) * 13 + (y // 4) * 17 + x * y % 3) % len(shades)])


def socket(draw):
    draw.rectangle((0, 0, 15, 15), fill="#292c2b")
    draw.rectangle((1, 1, 14, 14), fill="#755849")
    draw.rectangle((2, 2, 13, 13), fill="#b59462")
    draw.rectangle((3, 3, 12, 12), fill="#46433b")
    draw.rectangle((6, 4, 9, 11), fill="#28584e")
    draw.rectangle((7, 5, 8, 10), fill="#9ad6ae")
    for x,y in ((4,4),(11,4),(4,11),(11,11)):
        draw.point((x,y), fill="#ddb877")


parts = json.loads(Path(__file__).with_name("model.json").read_text())
assert {p["bone"] for p in parts} == {"head", "body", "left_arm", "right_arm", "left_leg", "right_leg"}
assert all(len(p["box"]) == 6 and min(p["box"][3:]) > 0 and len(p["color"]) == 6 for p in parts)
write("workshop_golem/body.json", parts)
texture(Path("entity/workshop_golem.png"), (64, 64), grain)
texture(Path("block/golem_socket.png"), (16, 16), socket)
if str(root) not in sys.path:
    sys.path.insert(0, str(root))
from tools.held_gear.relics import accessory
from tools.item_icons import png
for icon in ("golem_wand", "dormant_golem"):
    (assets / f"textures/item/{icon}.png").write_bytes(png(icon))
files, tool = accessory("golem_wand", "yuanxian:item/golem_wand")
for name, data in files.items():
    path = root/"src/main/resources"/name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)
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
