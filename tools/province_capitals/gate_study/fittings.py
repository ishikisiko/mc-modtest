"""把门楼构件写入结构切片，并按原版方块模型烘焙非整块的网页表面。"""
import gzip
import io
import json
import math

import numpy as np
from PIL import Image
from buildgen.nbtread import read_gzipped_nbt, state_string
from province_capitals.central.game_models import rotate_state
from province_capitals.web_review.export import checked
from tools.combat_preview.item_model import Assets, axis_rot, element_quads, resolve_model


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


def read_fittings(source, city, cells, stair_cells):
    cells=cells|stair_cells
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
    return {p:v for p,v in found.items() if v.startswith('minecraft:') or p in stair_cells}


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

    def texture(self, ref):
        if ref not in self.textures:
            pixels=super().texture(ref)
            if pixels is None:raise ValueError(ref)
            self.textures[ref]=Image.fromarray(np.rint(pixels*255).astype('uint8'))
        return ref


def matches(test, props):
    return all(props.get(k) in v.split('|') for k,v in test.items())


class Fittings:
    def __init__(self, jar, cells, resources):
        self.assets=ModelAssets(jar,resources)
        self.cells=cells
        self.blockstates={}
        self.models={state:self.bake(state) for state in sorted(set(cells.values()))}

    def detailed_states(self, palette):
        """从正式切片读取铺面、灯串、门窗和台阶的实际模型与朝向。"""
        result = {}
        for index, entry in enumerate(palette):
            name = entry['Name']
            vanilla = name.startswith('minecraft:') and (
                name.endswith(('_slab', '_stairs', '_door', '_trapdoor', '_fence', '_pane'))
                or name in ('minecraft:chain', 'minecraft:iron_bars', 'minecraft:lantern',
                            'minecraft:ladder', 'minecraft:lightning_rod'))
            road = name.startswith('yuanxian:road_') and name.endswith(('_slab', '_stairs'))
            if (vanilla or road or name == 'yuanxian:city_gate_winch'
                    or name.startswith(('yuanxian:market_', 'yuanxian:housing_details_'))):
                state = state_string(entry)
                if state not in self.models:
                    self.models[state] = self.bake(state)
                result[index] = state
        return result

    def bake(self,state):
        name,_,properties=state.partition('[')
        props=dict(kv.split('=') for kv in properties.rstrip(']').split(',') if kv)
        ns,block=name.split(':')
        if name not in self.blockstates:
            self.blockstates[name]=json.loads(self.assets.read(f'assets/{ns}/blockstates/{block}.json'))
        data=self.blockstates[name]
        if 'variants' in data:
            refs=[ref for key,ref in data['variants'].items() if matches(dict(kv.split('=') for kv in key.split(',') if kv),props)]
            if len(refs)!=1:raise ValueError(state)
        else:
            refs=[part['apply'] for part in data['multipart'] if matches(part.get('when',{}),props)]
        faces=[]
        for ref in refs:
            model=resolve_model(self.assets,self.assets.model_json(ref['model']),ref['model'])
            rot=axis_rot('y',-ref.get('y',0)) @ axis_rot('x',-ref.get('x',0))
            for i,el in enumerate(model.elements):
                for quad in element_quads(self.assets,model,el,i):
                    pos=(quad.pos-8) @ rot.T/16+.5
                    normal=np.cross(pos[1]-pos[0],pos[2]-pos[0])
                    norm=np.linalg.norm(normal)
                    if norm<1e-8:continue
                    nx,ny,nz=normal/norm
                    light=.79+.20*ny+.08*nx+.06*nz
                    uv=np.array(quad.uv)/16
                    if ref.get('uvlock'):
                        # 选用的阶梯、栏杆均为直角面。将图案锁在旋转后的世界面上。
                        if abs(ny)>.9:u,v=pos[:,0],pos[:,2]*(1 if ny>0 else -1)
                        elif abs(nx)>.9:u,v=pos[:,2]*(-1 if nx>0 else 1),1-pos[:,1]
                        else:u,v=pos[:,0]*(1 if nz>0 else -1),1-pos[:,1]
                        uv=np.stack((u,v),axis=1)
                        uv-=np.floor(uv.min(axis=0)+1e-6)
                    faces.append((pos,uv,light,quad.tex))
            if model.errors or model.warnings:raise ValueError((state,model.errors,model.warnings))
        if not faces:raise ValueError(state)
        return faces

    def export(self,volume,origin,out,slug):
        textures=self.assets.textures
        cols=math.ceil(math.sqrt(len(textures)))
        size=max((tile.width for tile in textures.values()),default=16)
        atlas=Image.new('RGBA',(cols*size,cols*size))
        offsets={}
        for i,(ref,tile) in enumerate(sorted(textures.items())):
            offsets[ref]=np.array((i%cols,i//cols))
            atlas.paste(tile.resize((size,size),Image.Resampling.NEAREST),(i%cols*size,i//cols*size))
        # 同一状态的几何和 UV 只转换一次，再按城内坐标平移。
        local = {}
        faces=[]
        for pos,state in self.cells.items():
            x,y,z=(a-b for a,b in zip(pos,origin))
            if not (0<=x<volume.shape[0] and 0<=y<volume.shape[1] and 0<=z<volume.shape[2]):continue
            volume[x,y,z]=0
            if state not in local:
                quads=[]
                for vertices,uv,shade,tex in self.models[state]:
                    coords=(offsets[tex]+np.clip(uv,.002,.998))/cols
                    quads.append(np.column_stack((vertices,coords,np.full(4,shade))))
                local[state]=np.asarray(quads,dtype='<f4')
            placed=local[state].copy()
            placed[:,:,:3]+=(x,y,z)
            faces.append(placed)
        if not faces:return False
        atlas.save(out/(slug+'.parts.png'))
        raw=np.concatenate(faces).tobytes()
        (out/(slug+'.parts.gz')).write_bytes(gzip.compress(raw,compresslevel=6,mtime=0))
        return True
