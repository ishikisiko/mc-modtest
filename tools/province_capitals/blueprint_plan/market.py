"""将折街的铺面与马栏落在东荒正式街路，产出逐格结构及出生记录。"""
from collections import deque
import gzip
import io
import json
import statistics
from pathlib import Path

import numpy as np
from buildgen.nbtread import read_gzipped_nbt, state_string
from province_capitals.game.compile import resource_file, sha, write
from .nbt_entities import block_entities, write_tile

import json_to_nbt as nbt
from .manor_relayout import ROOT, read, AIR

FRAME = 'yuanxian:manor_town_chestnut_frame'
PLASTER = 'yuanxian:manor_town_warm_plaster'
FLOOR = 'yuanxian:manor_town_warm_setts'
ROOF = 'yuanxian:manor_donghuang_roof'
STONE = 'yuanxian:manor_town_grey_ashlar'
CATALOG = 'src/main/resources/data/yuanxian/market/catalog.json'
STABLE = 'blueprints/province_capitals/market/stable.json'


LAYOUT = 'blueprints/province_capitals/market/donghuang.json'


def area(bounds):
    x,z,X,Z = bounds
    return {(a,b) for a in range(x,X) for b in range(z,Z)}


class FinalCity:
    def __init__(self, out, manifest):
        self.out = out
        self.data = manifest
        w,self.height,d = manifest['size']
        self.terrain = resource_file(out, manifest['terrain']['resource'])
        self.grade = np.frombuffer(gzip.decompress(self.terrain.read_bytes()), dtype='<i2').reshape(d,w).copy()
        self.tiles = {(row['x']//16,row['z']//16):row for row in manifest['tiles']}
        self.cache = {}
        self.touched = set()

    def ground(self, x, z):
        return int(self.grade[z,x])

    def tile(self, tx, tz):
        key = tx,tz
        if key not in self.cache:
            ref = self.tiles[key]
            path = resource_file(self.out, ref['template'], template=True)
            _,d = read_gzipped_nbt(path)
            palette = [state_string(state) for state in d['palette']]
            cells = {tuple(row['pos']):(palette[row['state']],'city','source') for row in d['blocks']}
            self.cache[key] = cells,block_entities(path)
        return self.cache[key]

    def get(self, pos):
        x,y,z = pos
        if not (0 <= z < self.grade.shape[0] and 0 <= x < self.grade.shape[1] and 0 <= y < self.height):
            return AIR
        if (x//16,z//16) in self.tiles:
            row = self.tile(x//16,z//16)[0].get((x%16,y,z%16))
            if row is not None:
                return row[0]
        return AIR if y > self.ground(x,z) else self.data['terrain']['top_block']

    def set(self, pos, state, tag):
        x,y,z = pos
        key = x//16,z//16
        if key not in self.tiles or not 0 <= y < self.height:
            raise ValueError(f'折街切片或高度越界 {tag} {pos}')
        self.tile(*key)[0][x%16,y,z%16] = state,tag,'market'
        self.touched.add(key)

    def clear(self, pos, height):
        x,y,z = pos
        return all(self.get((x,y+dy,z)) == AIR for dy in range(height))

    def walkable(self, pos):
        x,y,z = pos
        return self.clear(pos,2) and self.get((x,y-1,z)) not in (AIR,'minecraft:water[level=0]')

    def export(self, result):
        horses = {}
        for x,y,z,variant,saddle in result['horses']:
            tx,tz = int(x)//16,int(z)//16
            horses.setdefault((tx,tz),[]).append([round((x-tx*16)*1000),round(y*1000),
                round((z-tz*16)*1000),variant,int(saddle)])
        for (x,y,z),nbt_data in result['signs'].items():
            self.tile(x//16,z//16)[1][x%16,y,z%16] = nbt_data
        states = set(self.data['palette_states'])
        for key in self.touched:
            cells,entities = self.tile(*key)
            ref = self.tiles[key]
            path = resource_file(self.out,ref['template'],template=True)
            horse_rows = horses.get(key,[])
            count,colors,_ = write_tile(path,cells,self.height,entities,market_horses=horse_rows)
            _,decoded = read_gzipped_nbt(path)
            palette = [state_string(row) for row in decoded['palette']]
            if {tuple(r['pos']):palette[r['state']] for r in decoded['blocks']} != {p:s[0] for p,s in cells.items()}:
                raise ValueError('折街切片方块回读不同')
            if decoded.get('market_horses',[]) != horse_rows:
                raise ValueError('折街切片马匹回读不同')
            if block_entities(path) != entities:
                raise ValueError('折街切片方块实体回读不同')
            states.update(palette)
            ref.update(bytes=path.stat().st_size,sha256=sha(path.read_bytes()),block_count=count,palette_count=colors)
        self.terrain.write_bytes(gzip.compress(self.grade.astype('<i2').tobytes(),mtime=0))
        self.data['terrain']['sha256'] = sha(self.terrain.read_bytes())
        self.data['coverage']['recorded_blocks'] = sum(tile['block_count'] for tile in self.data['tiles'])
        self.data['palette_states'] = sorted(states)
        self.data['market'] = result['sites']


def integrate(out):
    path = out/'data/yuanxian/capitals/v4/capital_donghuang/city.json'
    city = json.loads(path.read_text())
    fingerprints = {key:sha((ROOT/key).read_bytes()) for key in (LAYOUT,STABLE,CATALOG,str(Path(__file__).relative_to(ROOT)))}
    if 'market_inputs' in city:
        if city['market_inputs'] != fingerprints:
            raise ValueError('折街输入已变，须重新导出东荒街坊')
        return
    p = FinalCity(out,city)
    p.export(add_market(p))
    city['market_inputs'] = fingerprints
    write(path,city)
    print('东荒折街：七家店、八个入口、三匹马，正式街坊切片回读通过',flush=True)


def add_market(p):
    layout = read(LAYOUT)
    catalogue = read(CATALOG)
    # 北原等地也使用这份目录。折街只负责自己的铺址。
    missing = layout['shops'].keys() - catalogue['shops'].keys()
    if missing:
        raise ValueError(f"东荒柜台缺少商品目录：{sorted(missing)}")
    protected = set()
    for b in p.data['buildings']:
        lo,hi = b['bounds']['min'], b['bounds']['max']
        protected.update(area((lo[0],lo[2],hi[0]+1,hi[2]+1)))
    for land in p.data['player_housing']:
        protected.update(area(land['bounds']))
    for g in p.data['blueprint']['gardens']:
        a,b,A,B = g['bounds']
        protected.update(area((a,b,A+1,B+1)))
    for station in p.data['waystones']:
        x,_,z = station['position']
        protected.update(area((x-4,z-4,x+5,z+5)))
    road = set().union(*(area(b) for b in layout['public_lanes']))
    touched, anchors, signs, horses = set(), [], {}, []

    def plot(key, origin, size):
        x,z = origin
        w,d = size
        cells = area((x,z,x+w,z+d))
        clash = sorted(cells & (protected | road | touched))
        if clash:
            raise ValueError(f'折街 {key} 侵入已占地格 {clash[:10]}')
        heights = [p.ground(i,j) for i,j in cells]
        y = statistics.median_low(heights)
        if max(abs(h-y) for h in heights) > 1:
            raise ValueError(f'折街 {key} 地面不满足铺址')
        for i,j in sorted(cells):
            ground = p.ground(i,j)
            if not p.clear((i,ground+1,j),12):
                raise ValueError(f'折街 {key} 会覆盖既有地物 {(i,ground+1,j)}')
            if ground > y:
                p.set((i,ground,j),AIR,key)
            p.grade[j,i] = y
            p.set((i,y,j),FLOOR,key)
        touched.update(cells)
        return y+1

    def sign(pos, facing, title, tag):
        state = f'minecraft:spruce_wall_sign[facing={facing},waterlogged=false]'
        p.set(pos,state,tag)
        lines = nbt.ListTag(nbt.TAG_STRING,[nbt.String(json.dumps({'text':line},ensure_ascii=False)) for line in ('',title,'','')])
        text = nbt.Compound({'messages':lines,'color':nbt.String('white'),'has_glowing_text':nbt.Byte(1)})
        entity = nbt.Compound({'id':nbt.String('minecraft:sign'),'front_text':text,'is_waxed':nbt.Byte(1)})
        with io.BytesIO() as buf:
            nbt._write_payload(buf,entity)
            signs[pos] = {'block':'minecraft:spruce_wall_sign','payload':buf.getvalue()}

    stable = read(STABLE)
    x,z = layout['stable']['origin']
    removed = layout['stable']['shorten_rows']
    w,_,depth = stable['size']
    depth -= len(removed)
    y = plot('stable',(x,z),(w,depth))
    # Keep the original 19-wide roof, pen dividers, gate and horse positions.
    def shortened(v):
        return v - sum(v > row for row in removed)
    stable_materials = {'spruce_planks':FRAME,'stone_bricks':STONE,'dark_oak_log':FRAME,
                        'stripped_dark_oak_log':FRAME,'lantern':'yuanxian:market_paper_lamp'}
    for a,h,b,state in stable['cells']:
        if b in removed and h>0:
            block = stable['palette'][state].split(':',1)[1].split('[',1)[0]
            if block == 'spruce_fence' and a in (0,w-1):
                continue
            raise ValueError('马栏压缩行含有结构')
        if b in removed:
            continue
        state = stable['palette'][state]
        state = stable_materials.get(state.split(':',1)[1].split('[',1)[0],state)
        p.set((x+a,y+h-1,z+shortened(b)),state,'stable')
    for i,(a,h,b,variant) in enumerate(stable['horses']):
        horses.append([x+a,y+h-1,z+shortened(b),variant,i==0])
    anchors.append({'id':'stable','name':'折街马厩','position':[x+w//2,y,z+depth],
                    'bounds':[x,z,x+w,z+depth]})
    # A street-facing plaque hangs on a pier beside the pen gate.
    p.set((x+7,y+1,z+depth-1), FRAME,'stable')
    sign((x+7,y+1,z+depth),'south','折街马厩','stable')

    for key, shop in layout['shops'].items():
        x,z = shop['origin']
        w,d = shop['size']
        y = plot(key,(x,z),(w,d))
        facing = shop['facing']
        floors = shop['floors']
        edge = 1 if facing=='north' else -1
        def xyz(a,h,b):
            return x+a,y+h,z+(b if edge==1 else d-1-b)
        def set_(a,h,b,state):
            p.set(xyz(a,h,b),state,key)
        def prop(a,h,b,id):
            set_(a,h,b,'yuanxian:market_'+id)
        # The smaller handcart has a cloth canopy and open sides. The teahouse
        # keeps an upper row of warm windows and a deeper tiled roof.
        columns = {0,w-1}
        for a in columns:
            for b in (1,d-1):
                for h in range(3+int(bool(floors))):
                    set_(a,h,b,FRAME)
        for a in range(w):
            prop(a,3 if floors else 2,0,'awning_'+shop['awning'])
            if floors:
                for h in range(3):
                    set_(a,h,d-1,FRAME if h==0 or a in columns else PLASTER)
                set_(a,3,1,FRAME)
        if floors==2:
            for a in range(w):
                for b in range(1,d):
                    set_(a,4,b,FRAME)
                for h in range(5,8):
                    for b in (1,d-1):
                        state = FRAME if a in columns or h==7 else PLASTER
                        if 0<a<w-1 and h==6 and a%3!=0: state='minecraft:orange_stained_glass'
                        set_(a,h,b,state)
        base=8 if floors==2 else 4
        for a in range(w):
            for b in range(1,d):
                if floors:
                    rise=min(b-1,d-1-b)
                    set_(a,base+rise,b,ROOF)
                    if rise>0:
                        set_(a,base+rise-1,b,ROOF)
                else:
                    prop(a,2,b,'awning_'+shop['awning'])
        mid=w//2
        for a in range(1,w-1):
            prop(a,0,1,'trade_'+key if a==mid else 'counter')
        for i,item in enumerate(shop['wares']):
            prop(1+i%(w-2),1,1,item)
        if floors and d>4:
            for a in range(1,w-1,2):
                prop(a,0,d-2,'shelf')
        prop(0,2,0,shop['light'])
        if not floors:
            set_(mid,2,1,FRAME)
        sign(xyz(mid,3 if floors else 2,0),facing,catalogue['shops'][key]['name'],key)
        anchors.append({'id':key,'name':catalogue['shops'][key]['name'],'position':list(xyz(mid,0,0)),
                        'counter':list(xyz(mid,0,1)),'bounds':[x,z,x+w,z+d]})

    # Check pavement-to-counter paths after the last shop has been built.
    for site in anchors:
        start=tuple(site['position'])
        queue=deque([(start,0)])
        visited={start}
        while queue:
            (x,y,z),distance=queue.popleft()
            if (x,z) in road and p.get((x,y-1,z)).startswith(('yuanxian:manor_town_','yuanxian:road_')):
                break
            if distance==12:
                continue
            for dx,dz in ((1,0),(-1,0),(0,1),(0,-1)):
                for dy in (0,-1,1):
                    pos=(x+dx,y+dy,z+dz)
                    if pos in visited or (pos[0],pos[2]) in protected or not p.walkable(pos):
                        continue
                    visited.add(pos)
                    queue.append((pos,distance+1))
        else:
            raise ValueError('折街铺面缺少可通行的沿街入口 '+site['id'])
    for x,y,z,_,_ in horses:
        pos=(int(x),int(y),int(z))
        if not p.walkable(pos) or not p.clear(pos,3):
            raise ValueError('马匹出生位置缺少支撑或净空 '+str(pos))
    return {'sites':anchors,'horses':horses,'signs':signs}
