"""将 1/64 格木作按实际区块拆分。每页的 256 列直接对应区块内的 (z,x)。

城市原点按 16 格对齐。相同页号和列号在服务端索引碰撞与柜台，在客户端索引
静态网格；无需随区块发送模型或创建方块实体。颜色图每格留四像素边，防止串色。
"""
from collections import defaultdict
from functools import lru_cache
import gzip
import json
import struct

import numpy as np
from PIL import Image

from .landmarks import save_png, write_json
from .terrain import SOURCE

UNIT = 64
TILE = 40
COLUMNS = 256


def exempt(w):
    # 整套原生设施使用自己的门窗和照明。门外两格、买家及道路中心上方留出净空。
    mask = np.zeros_like(w.blocks, dtype=bool)
    mask[w.blocks != 0] = True
    for y,plane in enumerate(mask):
        plane[w.ground >= y] = True
    c = w.city
    for target in (c['player_housing'][0],c['qianji'],c['tianheng']):
        x,z,X,Z = target['bounds']
        mask[:,z:Z,x:X] = True
    for row in c['buildings']:
        x,y,z = row['bounds']['min']
        X,_,Z = row['bounds']['max']
        if row['id'].startswith('ward_'):
            # 只让立面的梁檐占外墙格，细木作不应在门内形成一条挡路的矮槛。
            mask[y+1:y+3,z+1:Z,x+1:X] = True
            continue
        mask[:,z:Z+1,x:X+1] = True
    for row in c['waystones']:
        x,y,z = row['position']
        mask[y:y+3,z-2:z+3,x-2:x+3] = True
    # 拱桥桥面本身就是路面，过桥的道路不再给桥面留净空。
    decks = getattr(w,'decks',{})
    for route in c['roads']:
        for x,y,z in route['points']:
            if (x,z) not in decks:
                mask[y+1:y+3,z,x] = True
    for (x,z),y in w.walkways.items():
        mask[y:y+3,z,x] = True
    for x,y,z in [p['pos'] for p in c['life']['places']] + [p['outside'] for p in c['npc_housing']]:
        mask[y:y+2,z,x] = True
    for house in c['player_housing']:
        for x,y,z in (house['entry'],house['steward']):
            mask[y:y+3,z,x] = True
    for gate in c['city_gates']:
        x,y,z = gate['door']
        direction = 1 if gate['facing']=='south' else -1
        end = w.d if direction == 1 else 0
        mask[y:y+5,min(z-3,end):max(z+4,end),x-2:x+3] = True
        u,v,b = gate['controller']
        for dz in (1,2):
            mask[v-2:v+1,b-dz*direction,u] = True
    return mask


@lru_cache(maxsize=4096)
def quarters(x,y,z,X,Y,Z):
    return sum(1 << (u*16+v*4+t) for u in range(x,X) for v in range(y,Y) for t in range(z,Z))


def split_boxes(w,field):
    """只保留原构件的外表面，跨格匾额按原字形切 UV。"""
    blocked = exempt(w)
    cells = defaultdict(bytearray)
    shapes = defaultdict(int)
    light = defaultdict(int)
    flags = field['flags'].tolist()
    for x,y,z,width,height,depth,mat in field['details'].tolist():
        X,Y,Z = x+width,y+height,z+depth
        emission,glyph = flags[mat]
        for a in range(x//UNIT,(X-1)//UNIT+1):
            for b in range(y//UNIT,(Y-1)//UNIT+1):
                for c in range(z//UNIT,(Z-1)//UNIT+1):
                    if blocked[b,c,a]:
                        continue
                    u,v,t = max(0,x-a*UNIT),max(0,y-b*UNIT),max(0,z-c*UNIT)
                    U,V,T = min(UNIT,X-a*UNIT),min(UNIT,Y-b*UNIT),min(UNIT,Z-c*UNIT)
                    faces = ((a*UNIT+u==x) | (a*UNIT+U==X)<<1 |
                             (b*UNIT+v==y)<<2 | (b*UNIT+V==Y)<<3 |
                             (c*UNIT+t==z)<<4 | (c*UNIT+T==Z)<<5)
                    key = (a,b,c)
                    # 格心极细的金线、绳结仍能显示。碰撞按四分之一格合并，保留镂空。
                    shapes[key] |= quarters(u//16,v//16,t//16,(U+15)//16,(V+15)//16,(T+15)//16)
                    if emission >= 88:
                        light[key] = max(light[key],15 if emission>=240 else 11 if emission>=185 else 6)
                    part = cells[key]
                    if not faces:
                        continue
                    # 高六位为面，低九位为材质，第十位标记自定义字面 UV。
                    part.extend(struct.pack('>6BH',u,v,t,U,V,T,(faces<<10) | (bool(glyph)<<9) | mat))
                    if glyph:
                        l,r,s,n = (u,U,a*UNIT-x,width) if width>depth else (t,T,c*UNIT-z,depth)
                        part.extend(bytes(round(255*numer/denom) for numer,denom in (
                            (l+s,n),(r+s,n),(v+b*UNIT-y,height),(V+b*UNIT-y,height))))
    return cells,shapes,light


def texture(field):
    pixels = field['pixels']
    if len(pixels)>256:
        raise ValueError('街坊材质数超过图集容量')
    image = Image.new('RGB',(16*TILE,16*TILE))
    for i,p in enumerate(pixels):
        tile = np.pad(p,((4,4),(4,4),(0,0)),mode='edge')
        image.paste(Image.fromarray(tile),(TILE*(i%16),TILE*(i//16)))
    return image


def walk_span(w, x, y, z, turn):
    """沿行人面朝的街巷取一小段平路，不让他们穿过摊棚、桥栏或台阶。"""
    dx,dz = ((0,1),(1,0),(0,-1),(-1,0))[turn]
    u,v = x//64,z//64
    def open_at(step):
        a,b = u+dx*step,v+dz*step
        return (0 <= a < w.w and 0 <= b < w.d and w.blocks[y-1,b,a] and
                not w.blocks[y:y+2,b,a].any() and
                w.states[w.blocks[y-1,b,a]].split('[')[0] not in ('minecraft:water','minecraft:lava'))
    if not open_at(0):
        return 0
    for step in range(1,5):
        if not open_at(step) or not open_at(-step):
            return step-1
    return 4


def actors(w,field):
    """预览里的摊主、脚夫和行客单独保存为可活动布景，不生成命簿居民或占据街面。"""
    cast = field['actors'].tolist()
    parts = field['actors_parts'].tolist()
    data = bytearray(struct.pack('>H',len(cast)))
    for x,y,z,q,start,count,role,size in cast:
        span = walk_span(w,x,round(y/64),z,q) if role == 0 else 0
        data.extend(struct.pack('>3H5B',x,y,z,q,role,size,span,count))
        for a,b,c,width,height,depth,material,joint in sorted(parts[start:start+count],key=lambda p:p[-1]):
            data.extend(struct.pack('>3h5B',a,b,c,width,height,depth,material,joint))
    return data


def install(w,field,targets,out):
    city = w.city
    region = city['region_id']
    cells,shapes,lighting = split_boxes(w,field)
    # 同一页的亮度相同，原版光照引擎从方块状态直接取值。
    groups = defaultdict(lambda:[0]*COLUMNS)
    pages = {}
    for (x,y,z) in cells:
        col = (z%16)*16+x%16
        level = lighting.get((x,y,z),0)
        counts = groups[level]
        pages[x,y,z] = (level,counts[col],col)
        counts[col] += 1
    offsets = {}
    lights = bytearray()
    for level,counts in sorted(groups.items()):
        offsets[level] = len(lights)
        lights.extend(bytes([level])*max(counts))
    n = len(lights)*COLUMNS
    collision = np.zeros(n,dtype='>u8')
    trades = bytearray(n)
    parts = [b'']*n
    block = 'capital_street_'+region
    # 马厩等没有柜面的铺位不进入街铺编号。
    labels = [shop for shop in city['market'] if 'counter' in shop]
    used = {}
    for pos,(level,index,col) in pages.items():
        page = index+offsets[level]
        addr = page*COLUMNS+col
        w.set(*pos,f'yuanxian:{block}[page={page}]')
        collision[addr] = shapes[pos]
        parts[addr] = cells[pos]
        if pos in targets:
            trades[addr] = used[pos] = targets[pos]
    for i,shop in enumerate(labels,1):
        pos = tuple(shop['counter'])
        if used.get(pos) != i:
            raise ValueError(('柜台未落在柜身',shop['name'],pos))
    w.trade_cells = used
    info = bytearray(struct.pack('>IHB',0x59585331,len(lights),len(labels)))
    info.extend(lights)
    for label in labels:
        for value in (label['name'], label['id']):
            raw = value.encode('utf-8')
            info.extend(bytes([len(raw)]))
            info.extend(raw)
    info.extend(collision.tobytes())
    info.extend(trades)
    geometry = bytearray(struct.pack('>II',0x59584d31,n))
    geometry.extend(np.asarray([len(piece) for piece in parts],dtype='>u4').tobytes())
    geometry.extend(b''.join(parts))
    assets = out/'assets/yuanxian'
    model = 'yuanxian:block/capital_street/'+region
    write_json(assets/'blockstates'/f'{block}.json',{'variants':{'':{'model':model}}})
    write_json(assets/'models/block/capital_street'/f'{region}.json',
               {'ambientocclusion':False,'textures':{'particle':model}})
    save_png(assets/'textures/block/capital_street'/f'{region}.png',texture(field))
    for path,blob in ((out/'data/yuanxian/capital_street'/f'{region}.bin.gz',info),
                      (assets/'capital_street'/f'{region}.bin.gz',geometry),
                      (assets/'capital_street'/f'{region}_people.bin.gz',actors(w,field))):
        path.parent.mkdir(parents=True,exist_ok=True)
        path.write_bytes(gzip.compress(blob,mtime=0))
    city['coverage']['streetscape'] = dict(blocks=len(cells),lit=len(lighting),pages=len(lights),
        trade_cells=len(used),shops=len(labels),figures=len(field['actors']))


def emit_index(out):
    cities = json.loads(SOURCE.read_text())
    regions = [name for name,cfg in cities.items() if cfg.get('streetscape') or cfg.get('street_details')]
    write_json(out/'data/yuanxian/capital_street/index.json',regions)
