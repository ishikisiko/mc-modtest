"""Closed, thin tool profiles shared by the item, workpiece and workshop views."""
from __future__ import annotations

import io
import json
import math
from pathlib import Path

from PIL import Image
from tools.equipment import mesh
from tools.held_gear.tools import tool

from .mesh_profiles import cross

PREFIX = 'yuanxian:equipment/forging/'
KINDS = {'pickaxe': '镐', 'axe': '斧', 'shovel': '铲', 'hoe': '锄'}
STAGE_MIX = {'formed': .44, 'quenched': .52, 'tempered': .46}


def added_tools(root):
    """The roster used by registration, workshop recipe assets and model generation."""
    root = Path(root)
    sets = json.loads((root / 'src/main/resources/data/yuanxian/forging/tool_sets.json').read_text())
    for material in sets:
        for kind, label in KINDS.items():
            yield f"{material['prefix']}_{kind}", kind, material['name'] + label, material


def turn(a, b, c):
    return (b[0]-a[0])*(c[1]-a[1]) - (b[1]-a[1])*(c[0]-a[0])


def triangulate(polygon):
    """Ear clipping keeps concave silhouettes and their front-face UV projection intact."""
    indices = list(range(len(polygon)))
    while len(indices) > 3:
        for n, j in enumerate(indices):
            i, k = indices[n-1], indices[(n+1) % len(indices)]
            a, b, c = (polygon[q] for q in (i, j, k))
            if turn(a, b, c) <= 1.e-9:
                continue
            if any(min(turn(a, b, polygon[q]), turn(b, c, polygon[q]), turn(c, a, polygon[q])) >= -1.e-9
                   for q in indices if q not in (i, j, k)):
                continue
            yield i, j, k
            indices.pop(n)
            break
        else:
            raise ValueError('无法封闭炼器工具轮廓')
    yield tuple(indices)


def profile_faces(polygon, x, depth, part, texture, side, uv, edge_uv, metal):
    polygon = [tuple(p) for p in polygon]
    area2 = sum(a[0]*b[1]-a[1]*b[0] for a,b in zip(polygon,polygon[1:]+polygon[:1]))
    if area2 < 0:
        polygon.reverse()
    triangles = list(triangulate(polygon))
    rings = [[(x+sign*depth/2,y,z) for z,y in polygon] for sign in (-1,1)]
    slot = 'metal' if metal else 'wood'

    # NeoForge's OBJ loader bakes quadrilaterals. Duplicating the fourth vertex preserves each cap triangle.
    for ring, sign in zip(rings, (-1, 1)):
        for a,b,c in triangles:
            ids = (a,b,c,c) if sign < 0 else (a,c,b,b)
            points = [ring[j] for j in ids]
            if math.hypot(*cross(*points[:3])) <= 1.e-8:
                raise ValueError(f'炼器工具轮廓含退化面：{part}')
            yield dict(part=part, points=points, uv=[uv(*polygon[j]) for j in ids],
                       texture=texture, slot=slot+'_face', metal=metal)
    low, high = rings
    for i in range(len(polygon)):
        j = (i+1) % len(polygon)
        points = [low[i],high[i],high[j],low[j]]
        yield dict(part=part, points=points, uv=edge_uv(points), texture=side, slot=slot+'_edge', metal=metal)


def encode(image):
    out = io.BytesIO()
    image.save(out, 'PNG')
    return out.getvalue()


def asset_path(ref):
    namespace, name = ref.split(':', 1)
    return f'assets/{namespace}/textures/{name}.png'


def retired_tool_meshes(root):
    """清除该生成器改为分面图集之前拥有的逐面材质和旧器坯。"""
    from tools.immortal_implements.designs import DESIGNS
    textures = Path(root)/"src/main/resources/assets/yuanxian/textures"
    for suite in DESIGNS:
        old = textures / "item/immortal_implements"
        for slot in ("dark", "edge", "gem", "metal", "stamp", "trim", "wood", "wrap"):
            yield old / suite / (slot + ".png")
        for face in (old / "fist" / suite).glob("*.png"):
            if face.stem.isdecimal():
                yield face
    for key in ("iron", "baiqing", "jinwu"):
        directory = textures / "equipment/forging/tools" / key
        for part in ("metal_edge", "wood_edge", *("metal_edge_" + k for k in STAGE_MIX)):
            yield directory / (part + ".png")
        for kind in KINDS:
            yield directory / (kind + "_head.png")
            yield directory / (kind + "_wood.png")
    variants = [(f'forged_{kind}',kind) for kind in KINDS]
    variants.extend((rid,rid) for rid,_,_,_ in added_tools(root))
    directory = Path(root)/'src/main/resources/assets/yuanxian/models/equipment/forging'
    for rid, key in variants:
        names = [rid, *(f'workpiece_{rid}_{state}' for state in ('rough','shaped','quenched','tempered','ground'))]
        names.extend(f'bench_{key}_{n}' for n in range(6))
        names.extend(f'bench_{key}_{n}_hot' for n in (0,1,5))
        yield from (directory/f'{name}.{extension}' for name in names for extension in ('obj','mtl'))


class ToolModels:
    def __init__(self, root, profiles, stages, palette_texture):
        self.settings = profiles
        self.stages = stages
        self.textures = {}
        self.finished = {}
        self.models = {}
        shapes = {row['kind']: row for row in profiles['tools']}
        for shape in shapes.values():
            self.models[shape['id']] = (shape, 'iron', shape['name'], shape['kind'])
        for rid, kind, name, material in added_tools(root):
            self.models[rid] = (shapes[kind], material['key'], name, rid)

        surfaces = {
            state: Image.open(io.BytesIO(palette_texture(state, profiles['palette'][state]))).convert('RGB')
            for state in ('rough', *STAGE_MIX)
        }
        suites = {"iron": "xuantie", "baiqing": "zhuji_baiqing_lingyun", "jinwu": "jindan_jinwu"}
        for material in suites:
            edge_path = root / "equipment/workshop/tool_textures" / material / "metal_edge.png"
            with Image.open(edge_path) as edge:
                base = edge.convert("RGB").resize(surfaces["rough"].size)
            rough = Image.blend(surfaces["rough"], base, .58)
            self.textures[asset_path(self.ref(material, "rough"))] = encode(rough)
        for rid, (shape, material, _, _) in self.models.items():
            kind = shape["kind"]
            ref = self.ref(material, kind + "_head_wood")
            self.finished[rid], raw = tool(suites[material], kind, shape["grip"][1], ref)
            self.textures[asset_path(ref)] = raw
            with Image.open(io.BytesIO(raw)) as source:
                for state, alpha in STAGE_MIX.items():
                    tint = surfaces[state].resize(source.size, Image.Resampling.NEAREST).convert("RGBA")
                    tint.putalpha(source.getchannel("A"))
                    image = Image.blend(source, tint, alpha)
                    self.textures[asset_path(self.ref(material, kind+"_"+state))] = encode(image)

    @staticmethod
    def ref(material, name):
        return f'{PREFIX}tools/{material}/{name}'

    def faces(self, rid, stage, hot=False):
        shape, material, _, _ = self.models[rid]
        if stage == 0:
            outline = shape["rough"]
            depth = shape["head_depth"] + self.settings["rough_extra_depth"]
            texture = PREFIX+"hot" if hot else self.ref(material,"rough")
            z0, z1 = min(z for z,y in outline), max(z for z,y in outline)
            y0, y1 = min(y for z,y in outline), max(y for z,y in outline)
            def projection(z, y):
                return (z-z0)/(z1-z0), (y1-y)/(y1-y0)
            def square(points):
                return [(0,0),(0,1),(1,1),(1,0)]
            return [dict(face, slot="metal") for face in profile_faces(
                outline, shape["grip"][0], depth, "粗坯", texture, texture, projection, square, True)]
        surface = self.stages[stage]["surface"] if stage < 5 else None
        result = []
        for face in self.finished[rid]:
            if not face["metal"] and stage < 5:
                continue
            if hot and face["metal"]:
                face = dict(face, texture=PREFIX+"hot")
            elif surface:
                face = dict(face, texture=self.ref(material, shape["kind"]+"_"+surface))
            result.append(face)
        return result

    def export(self, faces, rid, stage, bench=False, hot=False, display=None):
        shape, material, _, _ = self.models[rid]
        kind = shape['kind']
        form = 'rough' if stage == 0 else 'finished' if stage == 5 else 'head'
        geometry = f'equipment/forging/tool_geometry/{kind}_{form}'+('_bench' if bench else '')
        mtls = 'equipment/forging/tool_materials/'
        default = mtls + ('iron_rough' if stage == 0 else f"forged_{kind}_{'finished' if stage == 5 else 'ground'}")
        if hot and stage < 5:
            material_key = mtls+'hot'
        elif stage == 0:
            material_key = mtls+material+'_rough'
        else:
            state = 'finished' if stage == 5 else self.stages[stage]['id']
            material_key = mtls+f'{rid}_{state}'+('_hot' if hot else '')
        slots = {}
        for face in faces:
            previous = slots.setdefault(face['slot'], face['texture'])
            if previous != face['texture']:
                raise ValueError(f'同一工具面槽出现多张贴图：{rid}')
        assets, model = mesh.obj_assets([dict(face,texture=face['slot']) for face in faces], 'yuanxian:'+geometry, display, compact=True)
        name = f'assets/yuanxian/models/{geometry}.obj'
        obj = assets[name].replace(f'mtllib yuanxian:models/{geometry}.mtl'.encode(),
                                   f'mtllib yuanxian:models/{default}.mtl'.encode(), 1)
        mtl = '\n'.join(f'newmtl m{i}\nKd 1 1 1\nKa 0 0 0\nd 1\nmap_Kd {texture}\n'
                        for i,texture in enumerate(slots.values())).encode()
        model.update(mtl_override=f'yuanxian:models/{material_key}.mtl',textures={'particle':faces[0]['texture']})
        return {name:obj, f'assets/yuanxian/models/{material_key}.mtl':mtl}, model
