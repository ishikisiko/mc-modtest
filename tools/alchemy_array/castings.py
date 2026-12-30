"""Compile the approved furnace castings and their matching block blueprints.

Mesh records hold four XYZ points as little-endian int16 at 1024 units per
block, three signed-byte normals, a material index and the original face flags.
Authored points and bay cells share a front-positive, centered casting frame.
"""

import base64
import json

from tools.gen_alchemy_assets import Canvas, png

TIERS = ("bronze", "return_flame", "condensing")
FACES = {"south": "front", "north": "back", "west": "left", "east": "right"}
STEPS = {"south": (0, 1), "north": (0, -1), "west": (-1, 0), "east": (1, 0)}


def compile_faces(parts, material_count):
    result = bytearray()
    for part in parts:
        raw = base64.b64decode(part, validate=True)
        if not raw or len(raw) % 29 or max(raw[27::29]) >= material_count:
            raise ValueError("炼丹炉网格的坐标或材质格式错误")
        result.extend(raw)
    return base64.b64encode(result).decode("ascii")


def layout(casting):
    radius = casting["radius"]
    cells = {}

    def put(x, y, z, role="casing", face="front", bay=-1):
        cells[x, y, z] = dict(x=-x, y=y, z=radius-z, role=role, face=face, bay=bay)

    for x in range(-radius, radius + 1):
        for z in range(-radius, radius + 1):
            if abs(x) + abs(z) <= casting["chamfer"]:
                put(x, 0, z)
    put(0, 0, radius, "controller")
    put(0, -1, radius)
    put(-1, -1, radius)  # 接驳现有的机关傀儡接口。

    for y, (width, depth, cut) in enumerate(casting["profiles"], 1):
        for x in range(-width, width + 1):
            for z in range(-depth, depth + 1):
                if abs(x) + abs(z) <= width + depth - cut:
                    put(x, y, z)
    put(0, 1, 0, "air")
    for x, y, z, role in casting["anchors"]:
        if cells.get((x, y, z), {}).get("role") != "casing":
            raise ValueError("铸造承重件应安装在固定炉壁的位置")
        put(x, y, z, role)

    for index, bay in enumerate(casting["bays"]):
        x, y, z = bay["cell"]
        dx, dz = STEPS[bay["face"]]
        if y > 0:
            # Back the face with orthogonal casing all the way to the frame.
            bx, bz = x - dx, z - dz
            while (bx, y, bz) not in cells:
                if abs(bx) > radius or abs(bz) > radius:
                    raise ValueError("炼丹炉舱位缺少支撑")
                put(bx, y, bz)
                bx, bz = bx - dx, bz - dz
        put(x, y, z, bay["role"], FACES[bay["face"]], index)
    for bay in casting["bays"]:
        x, y, z = bay["cell"]
        dx, dz = STEPS[bay["face"]]
        if (x + dx, y, z + dz) in cells:
            raise ValueError("炼丹炉舱位正面被蓝图挡住")
    return dict(radius=radius, height=casting["height"], quality_bonus=casting["quality_bonus"],
                cells=sorted(cells.values(), key=lambda c: (c["y"], c["z"], c["x"])))


def atlas(materials):
    canvas = Canvas(128)
    for index, (color, style) in enumerate(materials):
        rgb = tuple(bytes.fromhex(color[1:]))
        for v in range(16):
            for u in range(16):
                # Deliberate tile shading gives glaze and dressed stone texture.
                shade = 0
                if style == "cutstone":
                    shade = (3 if u % 8 < 4 else -2) + (2 if v % 6 < 3 else -1)
                elif style in ("glaze", "metal"):
                    shade = (2 if v < 5 else -2) + (1 if (u // 4 + v // 5) % 2 else 0)
                elif style in ("fire", "ember", "heat", "core"):
                    shade = 7 - v
                color = tuple(max(0, min(255, c + shade)) for c in rgb)
                canvas.put((index % 8) * 16 + u, (index // 8) * 16 + v, color)
    for v in range(112, 128):
        for u in range(112, 128):
            canvas.put(u, v, (255, 255, 255))
    return png(canvas.rows)


def outputs(root, assets, data, encode):
    result = {}
    source = json.loads((root / "tools/alchemy_array/flight.json").read_text())
    flight = {name: compile_faces([faces], 3) for name, faces in source.items()}
    result[assets / "alchemy_array/casting_flight.json"] = encode(flight)
    layouts = {}
    for name in TIERS:
        source = root / "tools/alchemy_array" / f"{name}.json"
        casting = json.loads(source.read_text())
        materials = casting["materials"]
        amount = len(materials)
        layouts[name] = layout(casting)
        geometry = dict(
            version=2, height=casting["render_height"], fire_floor=casting["fire_floor"],
            orbits=casting["orbits"],
            body=compile_faces(casting["static"].values(), amount),
            fire=compile_faces([casting["fire"]], amount),
            bays=[[compile_faces([section], amount) for section in (b["cover"], b["fitted"])]
                  for b in casting["bays"]],
        )
        result[assets / f"alchemy_array/casting_{name}.json"] = encode(geometry)
        result[assets / f"textures/block/alchemy_casting_{name}.png"] = atlas(materials)
    result[data / "yuanxian/alchemy/array.json"] = encode(
        dict(version=3, light_level=11, assembly_ticks=40, layouts=layouts))
    return result
