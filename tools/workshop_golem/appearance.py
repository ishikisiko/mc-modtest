"""将三套机关傀儡的原始像素画和骨骼局部表面装入游戏资源。"""
import base64
import json
from pathlib import Path
import subprocess

from tools.beastgen import cuboid
from tools.equipment.geometry import encode_png


WIDTH, HEIGHT = 256, 128
JOINTS = {"body", "head", "left_arm", "right_arm", "left_leg", "right_leg"}


def atlas(bones):
    # 完全相同的面共用纹理。四周各复制一个边缘像素，斜看时不会采到相邻的图块。
    tiles = {tuple(face["tile"]) for bone in bones.values() for face in bone["faces"]}
    rectangles = [(tile, tile[0] + 2, tile[1] + 2) for tile in tiles]
    rectangles.sort(key=lambda r: (-r[2], -r[1], r[0]))
    packed = cuboid._skyline_pack(rectangles, WIDTH)
    if not packed or packed[1] > HEIGHT:
        raise ValueError("机关傀儡图集空间不足")
    offsets, _ = packed
    pixels = [[(0, 0, 0, 0)] * WIDTH for _ in range(HEIGHT)]
    for (w, h, data), (x, y) in offsets.items():
        raw = base64.b64decode(data, validate=True)
        if len(raw) != w * h * 3:
            raise ValueError("傀儡表面的像素数量与尺寸不符")
        for j in range(h):
            start = j * w * 3
            row = [(*raw[i:i+3], 255) for i in range(start, start + w * 3, 3)]
            pixels[y + j + 1][x:x+w+2] = [row[0], *row, row[-1]]
        pixels[y][x:x+w+2] = pixels[y + 1][x:x+w+2]
        pixels[y + h + 1][x:x+w+2] = pixels[y + h][x:x+w+2]
    return offsets, encode_png(pixels)


def model_point(point):
    x, y, z = point
    return [round(x, 5), round(-y, 5), round(-z, 5)]


def quad(face, offsets):
    tile = tuple(face["tile"])
    w, h, _ = tile
    x, y = offsets[tile]
    u, v = x + 1, y + 1
    uv = [(u, v), (u + w, v), (u + w, v + h), (u, v + h)]
    # 原稿按屏幕顺时针列出顶点。反转面序，保留每个角的 UV，确保外法线朝外。
    vertices = []
    for i in (0, 3, 2, 1):
        vertices.extend(model_point(face["corners"][i]))
        vertices.extend((uv[i][0] / WIDTH, uv[i][1] / HEIGHT))
    return vertices


def surface(bones):
    if bones.keys() - {"extra"} != JOINTS:
        raise ValueError(f"傀儡骨骼不完整：{list(bones)}")
    offsets, texture = atlas(bones)
    # 三款短靴的腿轴高度不同，按实际鞋底将模型对齐到原版的 y=24。
    legs = (bones["left_leg"], bones["right_leg"])
    ground = min(leg["pivot"][1] + point[1] for leg in legs
                 for face in leg["faces"] for point in face["corners"])
    geometry = []
    for name, bone in bones.items():
        pivot = model_point(bone["pivot"])
        if name == "body":
            pivot[1] = round(24 + ground, 5)
        faces = bone["faces"]
        geometry.append(dict(name=name, pivot=pivot,
                             quads=[quad(face, offsets) for face in faces],
                             glow=[i for i, face in enumerate(faces) if face["emissive"]]))
    return geometry, texture


def appearances():
    authored = json.loads(subprocess.check_output(["node", Path(__file__).with_name("model.cjs")]))
    styles = {f"{style}_{grade}" for style in ("suanni", "bronze", "owl") for grade in range(1, 5)}
    if authored.keys() != styles:
        raise ValueError("需要吞火狻猊、青铜灵童、青花瓷鸮各四阶")
    return {key: surface(bones) for key, bones in authored.items()}


def animations(models):
    return subprocess.check_output(
        ["node", Path(__file__).with_name("motion.cjs")],
        input=json.dumps(models, separators=(",", ":")).encode(),
    ) + b"\n"
