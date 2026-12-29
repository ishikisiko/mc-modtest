"""按模型和贴图离线画出物品图标与结构立体图，供工作台任务书页面使用。不启动游戏。"""
from __future__ import annotations

import gzip
import io
import json
import math
from pathlib import Path
import zipfile

import numpy as np
from PIL import Image

from tools.buildgen.nbtread import read_gzipped_nbt

GRASS = (.498, .698, .220)
WATER = (.247, .463, .894)
GUI = {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [1, 1, 1]}
MISSING = np.array([[[255, 0, 255, 255]]], np.float32)

# 四个顶点依次对应贴图坐标 (u0,v0)、(u0,v1)、(u1,v1)、(u1,v0)。
FACES = {
    'down': lambda a, b: [(a[0], a[1], b[2]), (a[0], a[1], a[2]), (b[0], a[1], a[2]), (b[0], a[1], b[2])],
    'up': lambda a, b: [(a[0], b[1], a[2]), (a[0], b[1], b[2]), (b[0], b[1], b[2]), (b[0], b[1], a[2])],
    'north': lambda a, b: [(b[0], b[1], a[2]), (b[0], a[1], a[2]), (a[0], a[1], a[2]), (a[0], b[1], a[2])],
    'south': lambda a, b: [(a[0], b[1], b[2]), (a[0], a[1], b[2]), (b[0], a[1], b[2]), (b[0], b[1], b[2])],
    'west': lambda a, b: [(a[0], b[1], a[2]), (a[0], a[1], a[2]), (a[0], a[1], b[2]), (a[0], b[1], b[2])],
    'east': lambda a, b: [(b[0], b[1], b[2]), (b[0], a[1], b[2]), (b[0], a[1], a[2]), (b[0], b[1], a[2])],
}
NORMALS = {'up': (0, 1, 0), 'down': (0, -1, 0), 'north': (0, 0, -1), 'south': (0, 0, 1),
           'west': (-1, 0, 0), 'east': (1, 0, 0)}


def split(name):
    return tuple(name.split(':', 1)) if ':' in name else ('minecraft', name)


def rotation(axis, degrees):
    angle = math.radians(degrees)
    c, s = math.cos(angle), math.sin(angle)
    return np.array({'x': [[1, 0, 0], [0, c, -s], [0, s, c]],
                     'y': [[c, 0, s], [0, 1, 0], [-s, 0, c]],
                     'z': [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis])


def default_uv(face, a, b):
    return {'down': (a[0], 16-b[2], b[0], 16-a[2]), 'up': (a[0], a[2], b[0], b[2]),
            'north': (16-b[0], 16-b[1], 16-a[0], 16-a[1]), 'south': (a[0], 16-b[1], b[0], 16-a[1]),
            'west': (a[2], 16-b[1], b[2], 16-a[1]), 'east': (16-b[2], 16-b[1], 16-a[2], 16-a[1])}[face]


class Resources:
    """依次查找各资源目录，最后查原版客户端。"""

    def __init__(self, folders, client):
        self.folders = [Path(folder) for folder in folders]
        self.client = zipfile.ZipFile(client)
        self.vanilla = set(self.client.namelist())

    def read(self, name):
        for folder in self.folders:
            if (folder / name).is_file():
                return (folder / name).read_bytes()
        return self.client.read(name) if name in self.vanilla else None

    def json(self, name):
        raw = self.read(name)
        return json.loads(raw) if raw else None


def texture_ref(textures, ref):
    for _ in range(10):
        if ref is None or not ref.startswith('#'):
            return ref
        ref = textures.get(ref[1:])
    return None


def entity_box(origin, size, uv, *, upright=True):
    """原版箱子、盾牌没有物品模型，按实体贴图的展开方式拼方块。"""
    x, y, z = origin
    w, h, d = size
    u, v = uv
    rect = lambda *r: [value / 4 for value in r]
    faces = {'up': rect(u+d, v, u+d+w, v+d), 'down': rect(u+d+w, v, u+d+2*w, v+d),
             'west': rect(u, v+d, u+d, v+d+h), 'north': rect(u+d, v+d, u+d+w, v+d+h),
             'east': rect(u+d+w, v+d, u+2*d+w, v+d+h), 'south': rect(u+2*d+w, v+d, u+2*d+2*w, v+d+h)}
    if not upright:
        for side in ('north', 'south', 'east', 'west'):
            r = faces[side]
            faces[side] = [r[2], r[3], r[0], r[1]]
    return {'from': [x, y, z], 'to': [x+w, y+h, z+d],
            'faces': {side: {'texture': '#skin', 'uv': r} for side, r in faces.items()}}


def bed_boxes():
    """床头、床尾两块 16×16×6 的板横着放，板的正面朝上，长边的贴图要转 90 度。"""
    rect = lambda *r: [value / 4 for value in r]
    boxes = []
    for z, v, end, end_uv in ((8, 0, 'south', (6, 6, 22, 0)), (-8, 22, 'north', (22, 28, 38, 22))):
        faces = {'up': (6, v+22, 22, v+6), end: end_uv}
        faces = {side: {'texture': '#skin', 'uv': rect(*uv)} for side, uv in faces.items()}
        faces['west'] = {'texture': '#skin', 'uv': rect(0, v+6, 6, v+22), 'rotation': 270}
        faces['east'] = {'texture': '#skin', 'uv': rect(22, v+6, 28, v+22), 'rotation': 90}
        boxes.append({'from': [0, 3, z], 'to': [16, 9, z+16], 'faces': faces})
    legs = (((0, 0, -8), 0), ((13, 0, -8), 12), ((0, 0, 21), 6), ((13, 0, 21), 18))
    return boxes + [entity_box(origin, (3, 3, 3), (50, v)) for origin, v in legs]


ENTITY_ITEMS = {
    'minecraft:chest': ('minecraft:entity/chest/normal', [30, 225, 0], .625,
                        [entity_box((1, 0, 1), (14, 10, 14), (0, 19), upright=False),
                         entity_box((1, 9, 1), (14, 5, 14), (0, 0), upright=False),
                         entity_box((7, 7, 0), (2, 4, 1), (0, 0), upright=False)]),
    'minecraft:red_bed': ('minecraft:entity/bed/red', [30, 160, 0], .5325, bed_boxes()),
    'minecraft:shield': ('minecraft:entity/shield_base_nopattern', [15, 155, -5], .65,
                         [entity_box((2, -3, 7), (12, 22, 1), (0, 0))]),
}


class Renderer:
    def __init__(self, resources):
        self.resources = resources
        self.textures = {}
        self.meshes = {}

    def texture(self, ref):
        if ref not in self.textures:
            ns, path = split(ref)
            raw = self.resources.read(f'assets/{ns}/textures/{path}.png')
            if raw is None:
                self.textures[ref] = MISSING
            else:
                image = Image.open(io.BytesIO(raw)).convert('RGBA')
                if image.height > image.width:
                    image = image.crop((0, 0, image.width, image.width))  # 动画贴图取第一帧
                self.textures[ref] = np.asarray(image, np.float32)
        return self.textures[ref]

    def model(self, ref):
        """沿 parent 合并贴图、摆放和元素。"""
        merged = dict(textures={}, display={}, elements=None, loader=None, flat=False)
        for _ in range(12):
            ns, path = split(ref)
            if path in ('builtin/generated', 'item/generated'):
                merged['flat'] = True
            data = self.resources.json(f'assets/{ns}/models/{path}.json')
            if data is None:
                break
            for key, value in data.get('textures', {}).items():
                merged['textures'].setdefault(key, value['sprite'] if isinstance(value, dict) else value)
            for key, value in data.get('display', {}).items():
                merged['display'].setdefault(key, value)
            if merged['elements'] is None and merged['loader'] is None:
                merged['elements'] = data.get('elements')
                merged['loader'] = data if data.get('loader') else None
            if 'parent' not in data:
                break
            ref = data['parent']
        return merged

    def inline(self, child, parent):
        """组合模型的子项写在同一份 JSON 里，贴图沿用外层。"""
        if 'parent' in child and not child.get('loader') and not child.get('elements'):
            model = self.model(child['parent'])
            model['textures'].update(child.get('textures', {}))
            model['display'].update(child.get('display', {}))
            return model
        return dict(textures={**parent['textures'], **child.get('textures', {})},
                    display=child.get('display', parent['display']), elements=child.get('elements'),
                    loader=child if child.get('loader') else None, flat=False)

    def gui_model(self, model):
        data = model['loader']
        if data and data['loader'] == 'neoforge:separate_transforms':
            return self.inline(data.get('perspectives', {}).get('gui') or data['base'], model)
        return model

    def quads(self, model, tint=GRASS):
        """返回 (顶点, 贴图坐标, 贴图, 遮挡面, 染色, 是否按朝向变暗)。"""
        data = model['loader']
        if data:
            if data['loader'] == 'neoforge:obj':
                return self.obj_quads(data, model['textures'])
            if data['loader'] == 'neoforge:separate_transforms':
                return self.quads(self.gui_model(model), tint)
            if data['loader'] == 'neoforge:composite':
                return [q for child in data['children'].values() for q in self.quads(self.inline(child, model), tint)]
            raise ValueError('不支持的模型加载器：' + data['loader'])
        result = []
        for element in model['elements'] or []:
            a, b = np.array(element['from'], float), np.array(element['to'], float)
            for side, face in element.get('faces', {}).items():
                texture = texture_ref(model['textures'], face.get('texture'))
                if not texture:
                    continue
                vertices = np.array(FACES[side](a, b), float)
                u0, v0, u1, v1 = face.get('uv') or default_uv(side, a, b)
                uv = np.roll([(u0, v0), (u0, v1), (u1, v1), (u1, v0)], -(int(face.get('rotation', 0)) // 90), axis=0)
                turn = element.get('rotation')
                if turn and 'axis' in turn:
                    origin = np.array(turn['origin'], float)
                    vertices = vertices - origin
                    if turn.get('rescale'):
                        scale = np.full(3, 1 / math.cos(math.radians(abs(turn['angle']))))
                        scale['xyz'.index(turn['axis'])] = 1
                        vertices = vertices * scale
                    vertices = vertices @ rotation(turn['axis'], turn.get('angle', 0)).T + origin
                result.append((vertices / 16, np.array(uv, float) / 16, texture, face.get('cullface'),
                               tint if 'tintindex' in face else None, element.get('shade', True)))
        return result

    def obj_quads(self, data, textures):
        ns, path = split(data['model'])
        key = (ns, path, data.get('mtl_override'))
        if key not in self.meshes:
            self.meshes[key] = self.load_obj(*key)
        points, coords, faces, materials = self.meshes[key]
        result = []
        for name, face in faces:
            texture = texture_ref(textures, materials.get(name))
            if not texture:
                continue
            vertices = points[[p[0]-1 if p[0] > 0 else p[0] for p in face]]
            uv = np.array([coords[p[1]-1] if len(p) > 1 and p[1] else (0, 0) for p in face])
            if data.get('flip_v'):
                uv = np.stack([uv[:, 0], 1-uv[:, 1]], 1)
            for i in range(1, len(face)-1):
                fan = [0, i, i+1]
                result.append((vertices[fan], uv[fan], texture, None, None, data.get('shade_quads', True)))
        return result

    def load_obj(self, ns, path, override=None):
        raw = self.resources.read(f'assets/{ns}/{path}')
        if raw is None:
            raise FileNotFoundError(path)
        points, coords, faces, materials, current = [], [], [], {}, None
        for line in raw.decode().splitlines():
            word, *rest = line.split() or ['']
            if word == 'v':
                points.append([float(x) for x in rest[:3]])
            elif word == 'vt':
                coords.append([float(x) for x in rest[:2]])
            elif word == 'usemtl':
                current = rest[0]
            elif word == 'f':
                faces.append((current, [[int(x) if x else 0 for x in corner.split('/')] for corner in rest]))
            elif word == 'mtllib':
                ref = override or rest[0]
                library = 'assets/%s/%s' % split(ref) if ':' in ref else f'assets/{ns}/{Path(path).parent / ref}'
                name = None
                for row in (self.resources.read(library) or b'').decode().splitlines():
                    key, *values = row.split() or ['']
                    if key == 'newmtl':
                        name = values[0]
                    elif key == 'map_Kd':
                        materials[name] = values[-1]
        return np.array(points), np.array(coords or [[0, 0]]), faces, materials

    def raster(self, quads, project, size):
        """逐三角形写入深度缓冲，半透明像素最后按远近混合。"""
        width, height = size
        image = np.zeros((height, width, 4), np.float32)
        depth = np.full((height, width), -1e9, np.float32)
        translucent = []

        def triangle(points, uv, texture, color, blend):
            x, y, z = points.T
            x0, x1 = max(math.floor(x.min()), 0), min(math.ceil(x.max())+1, width)
            y0, y1 = max(math.floor(y.min()), 0), min(math.ceil(y.max())+1, height)
            area = (y[1]-y[2])*(x[0]-x[2]) + (x[2]-x[1])*(y[0]-y[2])
            if x0 >= x1 or y0 >= y1 or abs(area) < 1e-9:
                return
            gx, gy = np.meshgrid(np.arange(x0, x1)+.5, np.arange(y0, y1)+.5)
            a = ((y[1]-y[2])*(gx-x[2]) + (x[2]-x[1])*(gy-y[2])) / area
            b = ((y[2]-y[0])*(gx-x[2]) + (x[0]-x[2])*(gy-y[2])) / area
            c = 1-a-b
            near = a*z[0] + b*z[1] + c*z[2]
            hit = (a >= -1e-6) & (b >= -1e-6) & (c >= -1e-6) & (near > depth[y0:y1, x0:x1] + 1e-6)
            if not hit.any():
                return
            h, w = texture.shape[:2]
            weights = np.stack([a[hit], b[hit], c[hit]], 1) @ uv
            u, v = (np.clip(weights[:, i] % 1.0000001 * n, 0, n-1e-3).astype(int) for i, n in ((0, w), (1, h)))
            pixels = texture[v, u]
            alpha = pixels[:, 3] / 255
            iy, ix = np.nonzero(hit)
            iy, ix = iy+y0, ix+x0
            if not blend:
                keep = alpha > .1
                if (keep & (alpha < .9)).any():
                    translucent.append((points, uv, texture, color))
                    keep = alpha >= .9
                image[iy[keep], ix[keep], :3] = pixels[keep, :3] * color
                image[iy[keep], ix[keep], 3] = 255
                depth[iy[keep], ix[keep]] = near[hit][keep]
                return
            keep = (alpha > .02) & (alpha < .9)
            iy, ix, source = iy[keep], ix[keep], alpha[keep][:, None]
            below = image[iy, ix]
            under = below[:, 3:] / 255
            total = source + under*(1-source)
            image[iy, ix, :3] = (pixels[keep, :3]*color*source + below[:, :3]*under*(1-source)) / np.maximum(total, 1e-6)
            image[iy, ix, 3] = total[:, 0] * 255

        for vertices, uv, ref, _, tint, shade in quads:
            normal = np.cross(vertices[1]-vertices[0], vertices[2]-vertices[0])
            length = np.linalg.norm(normal)
            if length < 1e-12:
                continue
            nx, ny, nz = normal / length
            light = nx*nx*.62 + nz*nz*.82 + ny*ny*(1 if ny > 0 else .5) if shade else 1
            color = np.array(tint or (1, 1, 1)) * light
            points, texture = project(vertices), self.texture(ref)
            triangle(points[[0, 1, 2]], uv[[0, 1, 2]], texture, color, False)
            if len(vertices) == 4:
                triangle(points[[0, 2, 3]], uv[[0, 2, 3]], texture, color, False)
        for args in sorted(translucent, key=lambda t: t[0][:, 2].mean()):
            triangle(*args, True)
        return Image.fromarray(np.clip(image, 0, 255).astype(np.uint8))

    def draw_gui(self, quads, view, size, supersample=3):
        turn = rotation('x', view['rotation'][0]) @ rotation('y', view['rotation'][1]) @ rotation('z', view['rotation'][2])
        scale, move, pixels = np.array(view['scale'], float), np.array(view['translation'], float) / 16, size*supersample

        def project(vertices):
            p = ((vertices-.5)*scale) @ turn.T + move
            return np.stack([(p[:, 0]+.5)*pixels, (.5-p[:, 1])*pixels, p[:, 2]], 1)
        return self.raster(quads, project, (pixels, pixels)).resize((size, size), Image.LANCZOS)

    def icon(self, item, size=64):
        """物品栏里的样子。没有物品模型的方块改用方块状态的第一个模型。"""
        if item in ENTITY_ITEMS:
            skin, turn, scale, boxes = ENTITY_ITEMS[item]
            model = dict(textures={'skin': skin}, display={}, elements=boxes, loader=None, flat=False)
            return self.draw_gui(self.quads(model), dict(GUI, rotation=turn, scale=[scale]*3), size)
        ns, path = split(item)
        model = self.gui_model(self.model(f'{ns}:item/{path}'))
        if model['flat'] and model['elements'] is None and model['loader'] is None:
            image = Image.new('RGBA', (size, size))
            for layer in range(5):
                ref = model['textures'].get(f'layer{layer}')
                if not ref:
                    break
                tile = Image.fromarray(self.texture(ref).astype(np.uint8))
                image.alpha_composite(tile.resize((size, size), Image.NEAREST if tile.width <= size else Image.LANCZOS))
            return image
        quads = self.quads(model)
        if not quads:
            raise ValueError('没有可画的物品模型：' + item)
        return self.draw_gui(quads, {**GUI, **model['display'].get('gui', {})}, size)

    def block_quads(self, name, properties):
        ns, path = split(name)
        data = self.resources.json(f'assets/{ns}/blockstates/{path}.json')
        if data is None:
            raise FileNotFoundError(name)

        def meets(test):
            if 'OR' in test:
                return any(meets(part) for part in test['OR'])
            if 'AND' in test:
                return all(meets(part) for part in test['AND'])
            return all(properties.get(k) in str(v).lower().split('|') for k, v in test.items())
        if 'variants' in data:
            picks = [entry for key, entry in data['variants'].items()
                     if meets(dict(pair.split('=') for pair in key.split(',') if '=' in pair))][:1]
            picks = picks or [next(iter(data['variants'].values()))]
        else:
            picks = [part['apply'] for part in data['multipart'] if meets(part.get('when', {}))]
        result = []
        for pick in picks:
            pick = pick[0] if isinstance(pick, list) else pick
            turn = rotation('y', -pick.get('y', 0)) @ rotation('x', -pick.get('x', 0))
            for vertices, uv, texture, cull, tint, shade in self.quads(self.model(pick['model']),
                                                                       WATER if 'water' in name else GRASS):
                if cull:
                    cull = tuple(int(round(x)) for x in turn @ np.array(NORMALS[cull]))
                result.append(((vertices-.5) @ turn.T + .5, uv, texture, cull, tint, shade))
        return result

    def solid(self, name):
        ns, path = split(name)
        model = self.model(f'{ns}:block/{path}')
        if not model['elements'] or len(model['elements']) != 1:
            return False
        element = model['elements'][0]
        if element['from'] != [0, 0, 0] or element['to'] != [16, 16, 16]:
            return False
        refs = [texture_ref(model['textures'], face.get('texture')) for face in element['faces'].values()]
        return all(ref and self.texture(ref)[..., 3].min() > 250 for ref in refs)

    def structure(self, palette, blocks, width, supersample=2):
        """从东南上方看过去的整体图。palette 为方块状态，blocks 为 (位置, 序号)。"""
        cells = dict(blocks)
        full = [self.solid(entry['Name']) for entry in palette]
        cached, quads = {}, []
        for pos, index in cells.items():
            name = palette[index]['Name']
            if name.endswith((':air', 'structure_void')):
                continue
            if index not in cached:
                cached[index] = self.block_quads(name, palette[index].get('Properties', {}))
            for vertices, uv, texture, cull, tint, shade in cached[index]:
                if cull:
                    neighbour = cells.get(tuple(a+b for a, b in zip(pos, cull)))
                    if neighbour is not None and full[neighbour]:
                        continue
                quads.append((vertices + np.array(pos), uv, texture, cull, tint, shade))
        turn = rotation('x', 30) @ rotation('y', 225)
        points = np.concatenate([q[0] for q in quads]) @ turn.T
        low, high = points.min(0), points.max(0)
        margin = 10*supersample
        scale = min((width*supersample-2*margin) / (high[0]-low[0]), 760*supersample / (high[1]-low[1]), 90*supersample)
        size = tuple(int((high[i]-low[i])*scale) + 2*margin for i in (0, 1))

        def project(vertices):
            p = vertices @ turn.T
            return np.stack([(p[:, 0]-low[0])*scale+margin, (high[1]-p[:, 1])*scale+margin, p[:, 2]], 1)
        image = self.raster(quads, project, size)
        return image.resize((size[0]//supersample, size[1]//supersample), Image.LANCZOS)

    def structure_file(self, raw, width):
        _, nbt = read_gzipped_nbt(io.BytesIO(raw if raw[:2] == b'\x1f\x8b' else gzip.compress(raw)))
        return self.structure(nbt['palette'], [(tuple(b['pos']), b['state']) for b in nbt['blocks']], width)
