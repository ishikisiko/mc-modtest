"""Atlas detailing and near/far surfaces for the field skeletons."""

import math
from base64 import b64decode

from ..gen_qingfeng_sword_model import decode_png_rgba
from . import cuboid, paint
from .field_rig import center, xyz


def grain(kind, x, y, size, seed):
    """Native texels: stepped edge wear, locks of coat and feather barbs."""
    edge = min(x, y, size - 1 - x, size - 1 - y)
    u, v = x * 24 // size, y * 24 // size
    chip = paint._hash3(u // 2, v // 2, seed, 13)
    if kind in ("fur", "down"):
        row = v // (6 if kind == "fur" else 4)
        tuft = (u + row * 3 + v // 4) // 4
        stroke = paint._hash3(tuft, row, seed, 17)
        end = (v + int(stroke * 3) + abs((u + row * 3 + v // 4) % 4 - 2)) % 5
        return (stroke - 0.5) * 22 + (8 if end == 0 else -7 if end == 4 else 0) + 5 - v * 0.48
    if kind in ("leaf", "feather"):
        shaft = abs(2 * u - 23) // 2
        line = (v + shaft // 2) % (6 if kind == "leaf" else 4)
        if shaft == 0:
            return 13
        return (11 if line == 0 else -9 if line == 1 else 0) + (chip - 0.5) * 10 - shaft * 0.66
    if kind == "shell":
        if edge == 0:
            return -16
        if edge == 1:
            return 20 if y < size * 0.5 else 5
        return (chip - 0.5) * 13 + (10 if y < size // 4 else -9 if y > size * 3 // 4 else 0)
    if kind == "horn":
        return (9 if u in (4, 5, 14) else -5) + 9 - v * 0.72
    if kind == "stone":
        if edge == 0:
            return -18 if chip < 0.67 else 13
        return 16 if chip > 0.93 else -14 if chip < 0.08 else (chip - 0.5) * 12
    if kind == "scale":
        row = v // 5
        line = (v - abs((u + row * 3) % 6 - 3) // 2) % 5
        return (13 if line == 1 else -12 if line == 0 else 0) + (chip - 0.5) * 10
    return 0


def atlas(rig, palette=None):
    data = rig.data
    tile = data.get("tile_size", 32)
    width, height = 4 * tile, math.ceil(len(data["materials"]) / 4) * tile
    texture = [[(0, 0, 0, 0)] * width for _ in range(height)]
    glow = [[(0, 0, 0, 0)] * width for _ in range(height)]
    for i, material in enumerate(data["materials"]):
        if palette is not None and not material["light"]:
            pixels = bytes((*paint.hex_rgb(palette[i]), 255)) * (tile * tile)
            style = rig.grain.get(i, "fur")
        else:
            w, h, pixels = decode_png_rgba(b64decode(material["rgba"]))
            if (w, h) != (tile, tile):
                raise ValueError(f"图集格应为 {tile}×{tile}")
            style = rig.grain.get(i)
        for j, pixel in enumerate(zip(*[pixels[k::4] for k in range(4)])):
            x, y = j % tile, j // tile
            col, row = (i % 4) * tile + x, (i // 4) * tile + y
            if material["light"]:
                # The eyes layer is additive. Keep the coloured iris visible in daylight.
                glow[row][col] = tuple(round(c * 0.27) for c in pixel[:3]) + (pixel[3],)
            elif style:
                delta = grain(style, x, y, tile, i)
                pixel = tuple(max(0, min(255, round(c + delta))) for c in pixel[:3]) + (pixel[3],)
            texture[row][col] = pixel
    return texture, glow


def geometry(data, box):
    return data["meshes"][box["mesh"]] if "mesh" in box else data


def vertices(data, box):
    matrix = box["transform"]
    points = geometry(data, box)["vertices"]
    for k in range(0, len(points), 3):
        x, y, z = points[k : k + 3]
        if y > 0:
            x *= box.get("taper", 1)
            z *= box.get("taper", 1)
        yield tuple(matrix[i] * x + matrix[i + 4] * y + matrix[i + 8] * z + matrix[i + 12] for i in range(3))


def local_parts(rig):
    for bone in rig.ordered():
        local = []
        yield_part = {**bone, "boxes": local}
        children = []
        for i, box in enumerate(bone["boxes"]):
            if any(abs(a - b) > 16 for point in vertices(rig.data, box) for a, b in zip(point, bone["origin"])):
                # Very long boss decorations need a local pivot inside the mesh codec bounds.
                children.append(
                    {
                        "name": f"{bone['name']}_mesh_{i}",
                        "parent": bone["name"],
                        "origin": center(box),
                        "boxes": [box],
                    }
                )
            else:
                local.append(box)
        yield yield_part
        yield from children


def quads(data, box, origin, width, height):
    mesh = geometry(data, box)
    slot = box["material"]
    tile = data.get("tile_size", 32)
    points = []
    for j, point in enumerate(vertices(data, box)):
        pos = xyz(a - b for a, b in zip(point, origin))
        u, v = mesh["uv"][2 * j : 2 * j + 2]
        points.append(
            (
                *pos,
                (slot % 4 * tile + 0.5 + (tile - 1) * u) / width,
                (slot // 4 * tile + 0.5 + (tile - 1) * (1 - v)) / height,
            )
        )
    if "mesh" not in box:
        # Each catalogue cube has six independent UV islands, TL, TR, BL, BR.
        for start in range(0, len(points), 4):
            yield [points[start + i] for i in (0, 2, 3, 1)]
    else:
        # Retain the original boar tusks and crystals exactly. Split the side
        # opposite the tip so both triangles of the quad have positive area.
        indices = mesh["indices"]
        for i in range(0, len(indices), 3):
            a, b, c = (points[k] for k in indices[i : i + 3])
            yield a, b, tuple((u + v) / 2 for u, v in zip(b, c)), c


def finish(built, rig):
    built.texture, built.glow = atlas(rig)
    width, height = len(built.texture[0]), len(built.texture)
    near, far = [], []
    for bone in local_parts(rig):
        close, distant = ({"bone": bone["name"], "quads": [], "glow": []} for _ in range(2))
        for box in bone["boxes"]:
            lit = rig.data["materials"][box["material"]]["light"]
            for panel in quads(rig.data, box, bone["origin"], width, height):
                face = [round(v, 7) for point in panel for v in point]
                for part in (close,) if box.get("fine") else (close, distant):
                    if lit:
                        part["glow"].append(len(part["quads"]))
                    part["quads"].append(face)
        if close["quads"]:
            near.append(close)
        if distant["quads"]:
            far.append(distant)
    built.surface = {
        "schema": 1,
        "id": built.model.id,
        "parts": near,
        "far_distance": rig.distance,
        "far_parts": far,
    }
    built.model.texture_size = width, height
    built.model.surface = built.surface
    built.model_doc = cuboid.model_json(built.model)
    built.model_doc["surface_mesh"] = f"yuanxian:beast/{built.name}_surface.json"
