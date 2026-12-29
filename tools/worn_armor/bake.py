"""把作者模型编成游戏读取的穿戴网格、贴图、图标和立体物品面。

游戏只认四边形：每个 quad 为 [nx,ny,nz, x,y,z,u,v ×4]，坐标是骨骼局部像素。
宽臂和细臂相同的面只存一份；同骨骼、同动作的面并成一块，减少绘制时的矩阵切换。
"""
from __future__ import annotations

import json

import numpy as np

from tools.equipment.geometry import encode_png
from . import fx, icons
from .sets import SETS

SUFFIX = {"head": "helmet", "chest": "chestplate", "legs": "leggings", "feet": "boots"}
MATERIAL = {"atlas": "cloth", "glow": "glow", "glass": "glass"}
GLASS_ALPHA = 153
# 立体物品按静止站姿摆放，单位为模型像素。
ORIGIN = {"head": (0, 0, 0), "body": (0, 0, 0), "right_arm": (-5, 2, 0), "left_arm": (5, 2, 0),
          "right_leg": (-1.9, 12, 0), "left_leg": (1.9, 12, 0), "skirt_back": (0, 10.6, 2.55),
          **{f"skirt_front{side}": (0, 10.6, -2.55) for side in ("", "_l", "_r")}}
SPRITES = "assets/yuanxian/textures/immortal_equipment/effects.png"


class Atlas:
    """按内容去重的货架式图集。"""

    def __init__(self, width):
        self.width, self.images, self.at = width, {}, {}

    def add(self, image):
        key = image.shape[:2] + (image.tobytes(),)
        self.images.setdefault(key, image)
        return key

    def pack(self):
        x = y = row = 0
        for key in sorted(self.images, key=lambda k: (-k[0], -k[1], k[2])):
            h, w = key[:2]
            if w >= self.width:
                raise ValueError(f"贴图面宽 {w}，超过图集宽度")
            if x + w + 1 > self.width:
                x, y, row = 0, y + row + 1, 0
            self.at[key] = (x, y)
            x, row = x + w + 1, max(row, h)
        self.height = (y + row + 15) // 16 * 16       # 方块图集的多级贴图要求边长为 16 的倍数
        out = np.zeros((self.height, self.width, 4), np.uint8)
        for key, (x, y) in self.at.items():
            out[y:y + key[0], x:x + key[1]] = self.images[key]
        return out


def png(image):
    return encode_png([[tuple(int(v) for v in p) for p in row] for row in image])


def bright(image):
    out = image.copy()
    out[..., :3] = np.clip(image[..., :3] * 1.15 + .07 * 255, 0, 255)
    return out


def number(value, digits=4):
    value = round(float(value), digits)
    return int(value) if value == int(value) else value


def table(rows, row):
    """登记一行并返回序号，相同内容共用。"""
    if row not in rows:
        rows.append(row)
    return rows.index(row)


class Compiled:
    def __init__(self, identity):
        self.id = identity
        self.atlas, self.light_atlas = Atlas(256), Atlas(256)
        self.moves, self.lights, self.groups = [], [], {}
        self.model = {slim: fx.attach(identity, SETS[identity](slim)) for slim in (False, True)}
        self.fx = self.model[False].fx or dict(phase=None, glow=[], move=[], emit=[])
        known = {b["name"] for b in self.model[False].boxes}
        for effect in [*self.fx["glow"], *self.fx["move"]]:
            if not set(effect["t"]) <= known:
                raise ValueError(f"{identity}: 动效指向不存在的部件 {effect['t']}")
        standard, slim = (self.faces(self.model[s]) for s in (False, True))
        if len(standard) != len(slim):
            raise ValueError(f"{identity}: 宽臂与细臂的部件数量不同")
        for a, b in zip(standard, slim):
            if a == b:
                self.collect(a, "both")
            else:
                self.collect(a, "standard")
                self.collect(b, "slim")
        self.texture, self.light = self.atlas.pack(), self.light_atlas.pack() if self.light_atlas.images else None

    def faces(self, model):
        """每个盒子一项，内容可直接比较。"""
        by_box = {}
        for box, canvas, points, normal, uv in model.quads():
            by_box.setdefault(id(box), (box, []))[1].append((canvas, points, normal, uv))
        result = []
        for box in model.boxes:
            quads = by_box.get(id(box), (box, []))[1]
            if not quads:
                raise ValueError(f"{self.id}/{box['name']}: 部件没有可见面")
            points = np.concatenate([q[1] for q in quads])
            center = (points.min(0) + points.max(0)) / 2
            moves = tuple(self.move(m, center) for m in self.fx["move"] if box["name"] in m["t"])
            glows = tuple(self.light_row(g["p"], g["ph"], g["min"], g["max"], g["pw"])
                          for g in self.fx["glow"] if box["name"] in g["t"])
            rows = []
            for canvas, p, n, uv in quads:
                image = canvas.a.copy()
                if box["mat"] == "glass":
                    image[..., 3] = np.where(image[..., 3] > 0, GLASS_ALPHA, 0)
                image[image[..., 3] == 0] = 0
                if np.dot(np.cross(p[1] - p[0], p[2] - p[0]), n) < 0:       # 统一为从外侧看逆时针
                    p, uv = p[[0, 3, 2, 1]], [uv[k] for k in (0, 3, 2, 1)]
                quad = tuple(number(v) for v in n), tuple(tuple(number(v) for v in row) for row in p), tuple(map(tuple, uv))
                us, vs = [u for u, _ in uv], [v for _, v in uv]
                seen = canvas.p[int(min(vs)):int(max(vs)) + 1, int(min(us)):int(max(us)) + 1]
                alpha = image[int(min(vs)):int(max(vs)) + 1, int(min(us)):int(max(us)) + 1, 3]
                layers = []
                if self.fx["phase"]:
                    f = self.fx["phase"]
                    for k in sorted(set(seen[(seen >= 0) & (alpha > 0)].tolist())):
                        layer = bright(image)
                        layer[canvas.p != k] = 0
                        layers.append((self.light_row(f["p"], k / 8, f["min"], f["max"], f["pw"]), self.light_atlas.add(layer)))
                layers += [(light, self.light_atlas.add(bright(image))) for light in glows]
                rows.append((quad, self.atlas.add(image), tuple(layers)))
            result.append(((box["slot"], box["bone"], MATERIAL[box["mat"]], moves), tuple(rows)))
        return result

    def move(self, m, center):
        pivot = center if m["o"] is None else m["o"]
        return table(self.moves, {"kind": m["k"], "axis": m["ax"], "pivot": [number(v) for v in pivot],
                                  "angle": m["ang"], "lift": list(m["lift"]), "period": m["p"], "offset": m["ph"], "walk": m["walk"]})

    def light_row(self, period, offset, low, high, power):
        return table(self.lights, {"period": period, "offset": number(offset), "min": low, "max": high, "power": power})

    def collect(self, item, profile):
        (slot, bone, material, moves), rows = item
        for quad, key, layers in rows:
            self.groups.setdefault((slot, bone, profile, material, moves, -1), []).append((quad, key))
            for light, layer in layers:
                self.groups.setdefault((slot, bone, profile, material, moves, light), []).append((quad, layer))

    def surfaces(self):
        for (slot, bone, profile, material, moves, light), quads in self.groups.items():
            atlas = self.atlas if light < 0 else self.light_atlas
            rows = []
            for (normal, points, uv), key in quads:
                ox, oy = atlas.at[key]
                row = [*normal]
                for p, (u, v) in zip(points, uv):
                    row += [*p, number((ox + u) / atlas.width, 6), number((oy + v) / atlas.height, 6)]
                rows.append(row)
            surface = {"slot": slot, "bone": bone, "profile": profile, "material": material, "moves": list(moves), "quads": rows}
            if light >= 0:
                surface["light"] = light
            yield surface

    def mesh(self, level):
        base = f"yuanxian:textures/immortal_equipment/{self.id}"
        emits = [{"slot": e["slot"], "bone": e["bone"], "sprite": e["s"], "count": e["n"], "from": list(e["a"][:3]), "to": list(e["a"][3:]),
                  "velocity": list(e["v"]), "life": e["life"], "every": e["every"], "size": e["size"], "opacity": e["alpha"],
                  "wobble": list(e["wob"]), "spin": e["rot"], "walk": bool(e["walk"]), "fade": e["fade"]} for e in self.fx["emit"]]
        data = {"version": 2, "set_id": self.id, "level": level, "texture": base + ".png"}
        if self.light is not None:
            data["light_texture"] = base + "_light.png"
        return {**data, "sprites": len(fx.SPR), "moves": self.moves, "lights": self.lights, "emits": emits, "surfaces": list(self.surfaces())}

    def item_faces(self, slot):
        """手持、地面和展示框使用的立体面：站姿摆放，正面朝南。"""
        faces = []
        for s in self.surfaces():
            if s["slot"] != slot or "light" in s or s["profile"] == "slim":
                continue
            ox, oy, oz = ORIGIN[s["bone"]]
            for q in s["quads"]:
                corners = [q[k:k + 5] for k in range(3, 23, 5)]
                faces.append({"part": s["bone"], "texture": f"yuanxian:immortal_equipment/{self.id}", "metal": False,
                              "points": [[x + ox, 24 - y - oy, -z - oz] for x, y, z, _, _ in corners],
                              "uv": [[u, v] for *_, u, v in corners]})
        return faces, any(s["material"] == "glass" and s["slot"] == slot for s in self.surfaces())


def texture_files(path, image):
    return {path: png(image), path + ".mcmeta": b'{\n  "texture": {\n    "blur": false,\n    "clamp": true\n  }\n}\n'}


def assets(identity, level, items, root):
    """一套的全部外观资源。items 为 槽位 -> 物品 ID 路径。返回 资源相对路径 -> 字节。"""
    from tools.equipment import mesh as shared
    compiled = Compiled(identity)
    folder = "assets/yuanxian/"
    out = {folder + f"immortal_equipment/{identity}.json":
           (json.dumps(compiled.mesh(level), ensure_ascii=False, allow_nan=False, separators=(",", ":")) + "\n").encode()}
    out.update(texture_files(folder + f"textures/immortal_equipment/{identity}.png", compiled.texture))
    if compiled.light is not None:
        out.update(texture_files(folder + f"textures/immortal_equipment/{identity}_light.png", compiled.light))
    for slot, item in items.items():
        faces, glass = compiled.item_faces(slot)
        files, model = shared.obj_assets(faces, f"yuanxian:immortal_equipment/{item}",
                                         shared.item_display(faces, armor=True, root=root, slot=slot), compact=True)
        out.update(files)
        model.update(shade_quads=False, render_type="minecraft:translucent" if glass else "minecraft:cutout")
        out[folder + f"models/item/{item}.json"] = (json.dumps(
            shared.gui_icon_model(model, f"yuanxian:item/{item}"), ensure_ascii=False, indent=2) + "\n").encode()
        out[folder + f"textures/item/{item}.png"] = png(np.array(icons.make(identity, SUFFIX[slot]).convert("RGBA")))
    return out


def shared_assets():
    return texture_files(SPRITES, fx.sprites())
