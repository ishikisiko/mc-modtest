"""把门楼构件写入结构切片，并按原版方块模型烘焙非整块的网页表面。"""
import gzip
import io
import json
import math
from functools import cached_property

import numpy as np
from PIL import Image
from buildgen.nbtread import read_gzipped_nbt, state_string
from province_capitals.central.game_models import rotate_state
from province_capitals.renovation.landmarks import DISPLAY, REGIONS, SURFACE
from province_capitals.web_review.export import checked
from tools.architecture_kit.catalogue import FACINGS
from tools.combat_preview.item_model import Assets, axis_rot, element_quads, resolve_model
from tools.residence_study.components import SIGN_SHEET, component_elements, sign_region


def placements(cfg, designs):
    result={}
    for gid,px,pz,facing,grade in cfg['gates']:
        cx,cz=round(px*cfg['scale']),round(pz*cfg['scale'])
        sign=1 if facing=='south' else -1
        for x,y,z,state in designs[gid]['fittings']:
            pos=(math.floor(cx+sign*(x+.5)),grade+cfg['lift']+1+y,math.floor(cz+sign*(z+.5)))
            result[pos]=rotate_state(state,0 if sign==1 else 2)
    return result


def install(world, cells):
    for (x,y,z),state in cells.items():
        if not (0<=x<world.w and 0<=y<world.h and 0<=z<world.d):
            raise ValueError(('门楼构件超出州城范围',x,y,z,state))
        if (x,y,z) in world.entities:
            raise ValueError(('门楼构件与方块实体重合',x,y,z,state))
        world.set(x,y,z,state)


def read_fittings(source, city, cells):
    tiles={(x//16*16,z//16*16) for x,_,z in cells}
    found={}
    for row in city['tiles']:
        x,z=row['x'],row['z']
        if (x,z) not in tiles:continue
        path='data/'+row['template'].replace(':','/structure/',1)+'.nbt'
        _,nbt=read_gzipped_nbt(io.BytesIO(checked(source,path,row['sha256'])))
        names=[state_string(p) for p in nbt['palette']]
        for b in nbt['blocks']:
            u,y,v=b['pos']
            pos=(x+u,y,z+v)
            if pos in cells:found[pos]=names[b['state']]
    if found!=cells:
        raise ValueError(('门楼构件与结构切片不一致',next(p for p,v in cells.items() if found.get(p)!=v)))
    return {p:v for p,v in found.items() if v.startswith('minecraft:')}


class ModelAssets(Assets):
    def __init__(self, jar, resources):
        super().__init__([],None)
        self.jar=jar
        self.resources=resources
        self.textures={}

    def read(self,path):
        if path.startswith('assets/minecraft/'):return super().read(path)
        try:return self.resources.read(path)
        except (KeyError,FileNotFoundError):return None

    @cached_property
    def catalog(self):
        return json.loads(self.resources.read('data/yuanxian/architecture/catalog.json'))

    @cached_property
    def profiles(self):
        return {'yuanxian:' + bank['id']: bank['profiles']
                for family in self.catalog['families'].values()
                for bank in family['banks'] if not bank.get('mesh')}

    def texture(self, ref):
        if ref not in self.textures:
            pixels=super().texture(ref)
            if pixels is None:raise ValueError(ref)
            self.textures[ref]=Image.fromarray(np.rint(pixels*255).astype('uint8'))
        return ref


TILE = 64
# 空气、门洞、街铺和地标另有绘制方式。
WHOLE = {'minecraft:air', 'minecraft:cave_air', 'minecraft:void_air', 'minecraft:structure_void', 'minecraft:light',
         'minecraft:water', 'minecraft:lava', 'yuanxian:city_gate_passage', SURFACE, DISPLAY,
         *('yuanxian:capital_street_' + region for region in REGIONS)}


def when(test, props):
    if 'OR' in test:
        return any(when(part, props) for part in test['OR'])
    if 'AND' in test:
        return all(when(part, props) for part in test['AND'])
    return all(props.get(k) in str(v).lower().split('|') for k, v in test.items())


# 面朝向的顺序与网页一致：西、东、下、上、北、南。
SIDES = ('west', 'east', 'down', 'up', 'north', 'south')
NORMALS = np.array([[-1, 0, 0], [1, 0, 0], [0, -1, 0], [0, 1, 0], [0, 0, -1], [0, 0, 1]])
LEAF = np.array([106, 150, 82]) / 215


def side_of(normal):
    return int(np.argmax(NORMALS @ normal))


class Fittings:
    """城里所有非整块方块的真实模型。同一模型只写一份，网页按格摆放。"""

    def __init__(self, jar, cells, resources):
        self.assets = ModelAssets(jar, resources)
        self.cells = cells
        self.blockstates = {}
        self.baked = {}
        self.models = {state: self.bake(state) for state in sorted(set(cells.values()))}

    def references(self, state):
        name, _, properties = state.partition('[')
        props = dict(kv.split('=') for kv in properties.rstrip(']').split(',') if kv)
        if name not in self.blockstates:
            ns, block = name.split(':')
            path = f'assets/{ns}/blockstates/{block}.json'
            raw = self.assets.read(path)
            if raw is None and name in self.assets.profiles:
                self.blockstates[name] = None
            elif raw is None:
                raise FileNotFoundError(f'方块 {state} 未在建筑构件目录中登记，也找不到 {path}')
            else:
                data = json.loads(raw)
                if 'variants' in data:
                    rows = [(dict(kv.split('=') for kv in key.split(',') if kv), entry) for key, entry in data['variants'].items()]
                else:
                    rows = [(part.get('when', {}), part['apply']) for part in data['multipart']]
                self.blockstates[name] = ('variants' in data, rows)
        if self.blockstates[name] is None:
            profile = self.assets.profiles[name][int(props.get('shape', 0))]
            turn = 90 * FACINGS.index(props.get('facing', 'north'))
            return [{'model': profile['model'], 'y': turn}]
        single, rows = self.blockstates[name]
        picks = [entry for test, entry in rows if when(test, props)]
        if single and not picks:
            # 切片可以省略取默认值的属性，如草方块的积雪和栅栏门的开合，此时开关类属性按关闭处理。
            near = [(test, entry) for test, entry in rows if all(props.get(k, v) == v for k, v in test.items())]
            near.sort(key=lambda row: sum(v == 'true' for k, v in row[0].items() if k not in props))
            picks = [entry for _, entry in near[:1]]
        if single and len(picks) != 1:
            raise ValueError(state)
        return [pick[0] if isinstance(pick, list) else pick for pick in picks]

    def resolve(self, ref):
        """返回模型的各个部分。组合模型的子项各有自己的贴图。"""
        if isinstance(ref, int):
            elements = [part for part, _ in component_elements(self.assets.catalog, ref)]
            return [resolve_model(self.assets, {'elements': elements}, str(ref))]
        data = self.assets.model_json(ref)
        if data and data.get('loader') == 'neoforge:composite':
            return [resolve_model(self.assets, child, ref) for child in data['children'].values()]
        return [resolve_model(self.assets, data, ref)] if data else []

    def full(self, state):
        """整块方块留给体素表面绘制。箱子、告示牌等没有元素的方块也沿用整块画法。"""
        picks = self.references(state)
        # 同一构件不同款式的材质和转向可以不同，整格也按实际造型绘制。
        if any(isinstance(pick['model'], int) for pick in picks):
            return False
        parts = [part for pick in picks for part in self.resolve(pick['model'])]
        elements = [element for part in parts for element in part.elements or []]
        return all('__obj_face' not in e and e['from'] == [0, 0, 0] and e['to'] == [16, 16, 16] for e in elements)

    def detailed_states(self, palette):
        """从正式切片读取台阶、门窗、雕件、铺面和植物的实际模型与朝向。"""
        result = {}
        for index, entry in enumerate(palette):
            if entry['Name'] in WHOLE:
                continue
            state = state_string(entry)
            if state not in self.models:
                self.models[state] = None if self.full(state) else self.bake(state)
            if self.models[state]:
                result[index] = state
        return result

    def bake(self, state):
        """每个面记录顶点、贴图坐标、明暗、贴图，以及能被邻格挡住的方向。"""
        faces = []
        for ref in self.references(state):
            key = (ref['model'], ref.get('x', 0), ref.get('y', 0), bool(ref.get('uvlock')))
            if key not in self.baked:
                self.baked[key] = self.bake_model(*key)
            faces.extend(self.baked[key])
        if not faces:
            raise ValueError(state)
        return faces

    def bake_model(self, ref, x, y, uvlock):
        faces = []
        rot = axis_rot('y', -y) @ axis_rot('x', -x)
        for model in self.resolve(ref):
            for i, element in enumerate(model.elements or []):
                sides = element.get('faces', {None: None})
                for name, face in sides.items():
                    piece = element if name is None else {**element, 'faces': {name: face}}
                    for quad in element_quads(self.assets, model, piece, i):
                        pos = (quad.pos-8) @ rot.T/16+.5
                        normal = np.cross(pos[1]-pos[0], pos[2]-pos[0])
                        norm = np.linalg.norm(normal)
                        if norm < 1e-8:
                            continue
                        nx, ny, nz = normal/norm
                        light = .79+.20*ny+.08*nx+.06*nz
                        uv = np.array(quad.uv)/16
                        if uvlock:
                            # 选用的阶梯、栏杆均为直角面。将图案锁在旋转后的世界面上。
                            if abs(ny) > .9:
                                u, v = pos[:, 0], pos[:, 2]*(1 if ny > 0 else -1)
                            elif abs(nx) > .9:
                                u, v = pos[:, 2]*(-1 if nx > 0 else 1), 1-pos[:, 1]
                            else:
                                u, v = pos[:, 0]*(1 if nz > 0 else -1), 1-pos[:, 1]
                            uv = np.stack((u, v), axis=1)
                            uv -= np.floor(uv.min(axis=0)+1e-6)
                        cull = face.get('cullface') if face else None
                        cull = side_of(rot @ NORMALS[SIDES.index(cull)]) if cull else len(SIDES)
                        tex = quad.tex
                        if tex == SIGN_SHEET:
                            sheet = self.assets.textures[tex]
                            tex, bounds, uv = sign_region(sheet, uv)
                            if tex not in self.assets.textures:
                                self.assets.textures[tex] = sheet.crop(bounds)
                        texture = (tex, bool(face) and 'tintindex' in face)
                        faces.append((pos, uv, light, texture, cull))
            if model.errors or model.warnings:
                raise ValueError((ref, model.errors, model.warnings))
        return faces

    def closed(self, faces):
        """六个方向上，外侧面是否铺满一整格。铺满时能挡住邻格贴过来的面。"""
        area = np.zeros(len(SIDES)+1)
        for pos, _, _, _, cull in faces:
            area[cull] += np.linalg.norm(np.cross(pos[1]-pos[0], pos[3]-pos[0]))
        return area[:len(SIDES)] > .999

    def export(self, volume, origin, out, slug):
        """写出模型表和摆放表。网页按每格的遮挡标记省去看不见的面。"""
        inside = {pos: state for pos, state in ((tuple(a-b for a, b in zip(pos, origin)), state)
                                               for pos, state in self.cells.items())
                  if all(0 <= p < size for p, size in zip(pos, volume.shape))}
        if not inside:
            return False
        states = sorted(set(inside.values()))
        number = {state: i for i, state in enumerate(states)}
        used = sorted({face[3] for state in states for face in self.models[state]})
        cols = math.ceil(math.sqrt(len(used)))
        atlas = Image.new('RGBA', (cols*TILE, cols*TILE))
        colors = Image.new('RGBA', (cols, cols))
        offset = {}
        for i, texture in enumerate(used):
            tile, average = self.tile(*texture)
            offset[texture] = np.array((i % cols, i//cols))
            atlas.paste(tile, (i % cols*TILE, i//cols*TILE))
            colors.putpixel((i % cols, i//cols), average)
        quads, sides, first = [], [], [0]
        for state in states:
            for pos, uv, light, texture, cull in self.models[state]:
                coords = (offset[texture]+np.clip(uv, .002, .998))/cols
                quads.append(np.column_stack((pos, coords, np.full(4, light))))
                sides.append(cull)
            first.append(len(quads))
        cells = np.array(list(inside), dtype=int)
        kinds = np.array([number[state] for state in inside.values()])
        volume[tuple(cells.T)] = 0
        # 邻格是整块，或邻格朝这一侧的面铺满一格时，贴合面不可见。
        placed = np.zeros(np.add(volume.shape, 2), np.int32)
        placed[1:-1, 1:-1, 1:-1] = np.where(volume, -1, 0)
        placed[tuple(cells.T+1)] = kinds+1
        closed = np.vstack([np.zeros(len(SIDES), bool), *(self.closed(self.models[state]) for state in states),
                            np.ones(len(SIDES), bool)])
        mask = np.zeros(len(cells), int)
        for side, normal in enumerate(NORMALS):
            mask |= closed[placed[tuple((cells+1+normal).T)], side ^ 1].astype(int) << side
        atlas.save(out/(slug+'.fittings.png'))
        colors.save(out/(slug+'.fittings-colors.png'))
        raw = b''.join((np.array([len(quads), len(states), len(cells)], '<u4').tobytes(),
                        np.asarray(quads, '<f4').tobytes(), np.array(first, '<u4').tobytes(),
                        np.column_stack((cells, kinds, mask)).astype('<u2').tobytes(), bytes(sides)))
        (out/(slug+'.fittings.gz')).write_bytes(gzip.compress(raw, compresslevel=6, mtime=0))
        return dict(cols=cols)

    def tile(self, ref, tinted):
        """统一成 64 像素的方格，另取不透明像素的平均色供远景使用。"""
        image = self.assets.textures[ref].convert('RGBA')
        pixels = np.array(image).astype(float)
        if tinted:
            pixels[..., :3] = (pixels[..., :3]*LEAF).clip(0, 255)
        solid = pixels[pixels[..., 3] > 115]
        average = tuple(int(c) for c in solid[:, :3].mean(axis=0)) + (255,) if len(solid) else (0, 0, 0, 0)
        image = Image.fromarray(np.rint(pixels).astype('uint8'))
        resample = Image.Resampling.BOX if image.width > TILE else Image.Resampling.NEAREST
        return image.resize((TILE, TILE), resample), average
