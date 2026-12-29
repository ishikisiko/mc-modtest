"""按游戏地形与稀疏模板重建方块；搬移时保留原方块状态和方块实体。"""
import gzip
import json
from dataclasses import dataclass
from pathlib import Path
from collections import defaultdict
import numpy as np
from buildgen.nbtread import read_gzipped_nbt, state_string
from province_capitals.blueprint_plan.nbt_entities import block_entities,write_tile
from province_capitals.game.compile import resource_file,sha
from province_capitals.central.game_models import rotate_state
from tools.architecture_kit.catalogue import openable

AIR='minecraft:air'
FACES=('north','east','south','west')

@dataclass
class Move:
    old: list
    x: int
    z: int
    dy: int
    turn: int = 0

    def point(self,p):
        a,b,A,B=self.old
        u,y,v=p;u-=a;v-=b
        xx,zz=((u,v),(B-b-1-v,u),(A-a-1-u,B-b-1-v),(v,A-a-1-u))[self.turn]
        return [self.x+xx,y+self.dy,self.z+zz]

    def bounds(self,box):
        a,b,A,B=box
        p=self.point([a,0,b]);q=self.point([A-1,0,B-1])
        return [min(p[0],q[0]),min(p[2],q[2]),max(p[0],q[0])+1,max(p[2],q[2])+1]

    def facing(self,face):
        return FACES[(FACES.index(face)+self.turn)%4] if face in FACES else face

class Volume:
    def __init__(self,resources,city,size):
        self.city=city
        self.w,self.h,self.d=size
        self.blocks=np.zeros((self.h,self.d,self.w),np.uint16)
        self.states=[AIR];self.ids={AIR:0}
        self.entities={};self.horses=[];self.tiles={}
        w,h,d=city['size']
        self.old=np.zeros((h,d,w),np.uint16)
        self.old_entities={};self.old_horses=[];self.old_cuts=defaultdict(list);self.cuts=defaultdict(set)
        self.original_ground=np.frombuffer(gzip.decompress(resource_file(resources,city['terrain']['resource']).read_bytes()),'<i2').reshape(d,w)
        for ref in city['tiles']:
            f=resource_file(resources,ref['template'],template=True)
            raw=f.read_bytes()
            if sha(raw)!=ref['sha256']:raise ValueError('原城切片摘要不符 '+str(f))
            x,z=ref['x'],ref['z']
            _,tile=read_gzipped_nbt(f)
            palette=np.array([self.code(state_string(row)) for row in tile['palette']],np.uint16)
            coords=np.array([r['pos'] for r in tile['blocks']],dtype=np.int32)
            if len(coords):
                u,y,v=coords.T
                codes=palette[[r['state'] for r in tile['blocks']]]
                self.old[y,v+z,u+x]=codes
                for i in np.flatnonzero((codes==0)&(y<=self.original_ground[v+z,u+x])):
                    self.old_cuts[x//16,z//16].append((int(u[i]+x),int(y[i]),int(v[i]+z)))
            if any('nbt' in r for r in tile['blocks']):
                for (u,y,v),tag in block_entities(f).items():self.old_entities[x+u,y,z+v]=tag
            for u,y,v,variant,saddle in tile.get('market_horses',[]):self.old_horses.append([x+u/1000,y/1000,z+v/1000,variant,saddle])

    def code(self,state):
        if state not in self.ids:self.ids[state]=len(self.states);self.states.append(state)
        return self.ids[state]

    def block_name(self, x, y, z):
        code = self.blocks[y, z, x]
        if code:
            return self.states[code].partition("[")[0]
        if y <= self.ground[z, x] and (x % 16, y, z % 16) not in self.cuts.get((x // 16, z // 16), ()):
            return "minecraft:stone"
        return AIR

    def has_floor(self, x, y, z):
        return self.block_name(x, y - 1, z) not in (AIR, "minecraft:water", "minecraft:lava")

    def is_clear(self, x, y, z):
        return self.block_name(x, y, z) == AIR and self.block_name(x, y + 1, z) == AIR

    def set(self,x,y,z,state):
        if 0<=x<self.w and 0<=y<self.h and 0<=z<self.d:
            self.blocks[y,z,x]=self.code(state)

    def box(self,x,y,z,w,h,d,state,angle=0):
        # 样件以格心采样；窄柱、栏杆和灯仍占一个游戏格。
        if min(w,h,d)<=0:return
        rad=np.deg2rad(angle);c,s=np.cos(rad),np.sin(rad)
        w=max(w,.96);d=max(d,.96)
        rx=(abs(c)*w+abs(s)*d)/2;rz=(abs(s)*w+abs(c)*d)/2
        a=max(0,int(np.floor(x-rx)));A=min(self.w,int(np.ceil(x+rx)))
        b=max(0,int(np.floor(z-rz)));B=min(self.d,int(np.ceil(z+rz)))
        lo=max(0,int(np.floor(y+.01)));hi=min(self.h,max(lo+1,int(np.ceil(y+h-.08))))
        if a>=A or b>=B or lo>=hi:return
        zz,xx=np.ogrid[b:B,a:A];dx=xx+.5-x;dz=zz+.5-z
        take=(abs(c*dx-s*dz)<=w/2+1e-6)&(abs(s*dx+c*dz)<=d/2+1e-6)
        if not take.any():take[np.unravel_index(np.argmin(dx*dx+dz*dz),take.shape)]=True
        self.blocks[lo:hi,b:B,a:A][:,take]=self.code(state)

    def stamp(self,m):
        a,b,A,B=m.old;x,z,X,Z=m.bounds(m.old)
        if not (0<=x<X<=self.w and 0<=z<Z<=self.d):raise ValueError(('建筑越界',m))
        floor=self.original_ground[b:B,a:A];ground=np.rot90(floor,-m.turn)+m.dy
        self.ground[z:Z,x:X]=ground
        self.blocks[:,z:Z,x:X]=0
        zz,xx=np.ogrid[z:Z,x:X];self.blocks[ground,zz,xx]=self.code(self.city['terrain']['top_block'])
        lo=max(0,-m.dy)
        hi=min(self.old.shape[0],self.h-m.dy)
        cells=self.old[lo:hi,b:B,a:A]
        y,v,u=np.nonzero(cells)
        lut=np.arange(len(self.states),dtype=np.uint16)
        if m.turn:
            for idx in np.unique(cells):lut[idx]=self.code(rotate_state(self.states[idx],m.turn))
        dx,dz=((u,v),(B-b-1-v,u),(A-a-1-u,B-b-1-v),(v,A-a-1-u))[m.turn]
        self.blocks[y+lo+m.dy,z+dz,x+dx]=lut[cells[y,v,u]]
        # 少数原生地基在地表以下显式挖空。用稀疏空气覆盖高度场，保留地下室与门阶。
        for tx in range(a//16,(A-1)//16+1):
            for tz in range(b//16,(B-1)//16+1):
                for pos in self.old_cuts[tx,tz]:
                    if a<=pos[0]<A and b<=pos[2]<B and lo<=pos[1]<hi:
                        u,y,v=m.point(pos);self.cuts[u//16,v//16].add((u%16,y,v%16))
        for pos,tag in self.old_entities.items():
            if a<=pos[0]<A and b<=pos[2]<B and lo<=pos[1]<hi:
                self.entities[tuple(m.point(pos))]=tag

    def open_cabinets(self):
        """建材矮柜统一换成同木料、同柜门方向的可打开矮柜。"""
        lut=np.arange(len(self.states),dtype=np.uint16);changed=False
        for i,state in enumerate(list(self.states)):
            new=openable(state)
            if new!=state:lut[i]=self.code(new);changed=True
        if changed:self.blocks=lut[self.blocks]

    def export(self,out):
        self.open_cabinets()
        city=self.city;rows=[];palette=set();total=0
        terrain=resource_file(out,city['terrain']['resource'])
        terrain.write_bytes(gzip.compress(self.ground.astype('<i2').tobytes(),mtime=0))
        city['terrain'].update(width=self.w,depth=self.d,sha256=sha(terrain.read_bytes()))
        tags=defaultdict(dict);horses=defaultdict(list)
        for (x,y,z),v in self.entities.items():
            if self.states[self.blocks[y,z,x]].split('[')[0]==v['block']:tags[x//16,z//16][x%16,y,z%16]=v
        for x,y,z,var,saddle in self.horses:
            u,v=int(x)//16,int(z)//16;horses[u,v].append([round((x-u*16)*1000),round(y*1000),round((z-v*16)*1000),var,saddle])
        folder=out/'data/yuanxian/structure/province_capitals/v4'/city['city_id']
        folder.mkdir(exist_ok=True,parents=True)
        for z in range(0,self.d,16):
            for x in range(0,self.w,16):
                tile=self.blocks[:,z:z+16,x:x+16];yy,zz,xx=np.nonzero(tile)
                if not len(yy):continue
                cells={(int(u),int(y),int(v)):(self.states[idx],'renovation','') for u,y,v,idx in zip(xx,yy,zz,tile[yy,zz,xx])}
                key=x//16,z//16
                for u,y,v in self.cuts[key]:
                    if not tile[y,v,u] and y<=self.ground[z+v,x+u]:cells[u,y,v]=(AIR,'renovation','basement')
                name=f'tile_{key[0]}_{key[1]}';path=folder/(name+'.nbt')
                n,k,_=write_tile(path,cells,self.h,tags[key],market_horses=horses[key]);total+=n
                rows.append(dict(x=x,z=z,template=f"yuanxian:province_capitals/v4/{city['city_id']}/{name}",sha256=sha(path.read_bytes()),bytes=path.stat().st_size,block_count=n,palette_count=k))
                palette.update(self.states[i] for i in np.unique(tile) if i)
                if self.cuts[key]:palette.add(AIR)
        names={r['template'].split('/')[-1]+'.nbt' for r in rows}
        for path in folder.glob('tile_*.nbt'):
            if path.name not in names:path.unlink()
        city.update(tiles=rows,size=[self.w,self.h,self.d],palette_states=sorted(palette))
        city['coverage'].update(templates=len(rows),recorded_blocks=total,explicit_air=sum(len(vals) for vals in self.cuts.values()))
