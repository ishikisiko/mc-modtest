"""将 1/64 格木作按实际区块拆分。每页的 256 列直接对应区块内的 (z,x)。

城市原点按 16 格对齐。相同页号和列号在服务端索引碰撞与柜台，在客户端索引
静态网格；无需随区块发送模型或创建方块实体。颜色图每格留四像素边，防止串色。

斜放构件（field 里的 slants）只画六个真实斜面，按格裁成凸多边形；它们在 details
里的 1/16 条带带 SLANT 标记，只算碰撞和光照，不出面。
"""
from collections import defaultdict
from functools import lru_cache
import gzip
import json
import math
import struct

import numpy as np
from PIL import Image

from .landmarks import save_png, write_json
from .terrain import SOURCE

UNIT = 64
TILE = 40
COLUMNS = 256
# 多边形顶点以 1/192 格存成单字节，1/64 网格上的点都能精确落下。
VERTEX = 192
SLANT = 0x8000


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


def newell(poly):
    """多边形按右手定则的面积向量，模长为面积的两倍。"""
    n = [0.0,0.0,0.0]
    for (x,y,z),(X,Y,Z) in zip(poly,poly[1:]+poly[:1]):
        n[0] += (y-Y)*(z+Z)
        n[1] += (z-Z)*(x+X)
        n[2] += (x-X)*(y+Y)
    return n


def slant_faces(cx,cz,y,width,height,depth,angle):
    """斜放长方体的六个面，顶点逆时针朝外，与 StreetModel 的直角面同一约定。"""
    c,s = math.cos(math.radians(angle)),math.sin(math.radians(angle))
    ring = [(cx+u*c+v*s,cz-u*s+v*c) for u,v in
            ((-width/2,-depth/2),(width/2,-depth/2),(width/2,depth/2),(-width/2,depth/2))]
    top,bottom = y+height,y
    faces = [[(px,top,pz) for px,pz in ring],[(px,bottom,pz) for px,pz in ring]]
    for (x1,z1),(x2,z2) in zip(ring,ring[1:]+ring[:1]):
        faces.append([(x1,bottom,z1),(x2,bottom,z2),(x2,top,z2),(x1,top,z1)])
    centre = (cx,y+height/2,cz)
    out = []
    for poly in faces:
        n = newell(poly)
        mid = [sum(p[i] for p in poly)/len(poly)-centre[i] for i in range(3)]
        out.append(poly if sum(a*b for a,b in zip(n,mid)) >= 0 else poly[::-1])
    return out


def clip(poly,axis,bound,upper):
    """Sutherland–Hodgman：保留 axis 坐标不超过（upper）或不低于 bound 的部分，顶点次序不变。"""
    out = []
    for q,p in zip(poly[-1:]+poly[:-1],poly):
        p_in = p[axis] <= bound if upper else p[axis] >= bound
        q_in = q[axis] <= bound if upper else q[axis] >= bound
        if p_in != q_in:
            t = (bound-q[axis])/(p[axis]-q[axis])
            out.append(tuple(q[i]+(p[i]-q[i])*t for i in range(3)))
        if p_in:
            out.append(p)
    return out


def slant_pieces(row):
    """把一块斜放构件的六个面按格裁开，给出 (格, 1/192 格整数顶点)；贴着整数高度的顶底面归构件所在的格。"""
    for poly in slant_faces(*row):
        lo = [min(p[i] for p in poly) for i in range(3)]
        hi = [max(p[i] for p in poly) for i in range(3)]
        spans = [range(math.floor(lo[i]),max(math.floor(lo[i]),math.ceil(hi[i])-1)+1) for i in range(3)]
        if hi[1]-lo[1] < 1e-9:
            up = newell(poly)[1] > 0
            spans[1] = [math.ceil(lo[1])-1 if up else math.floor(lo[1])]
        for a in spans[0]:
            column = clip(clip(poly,0,a,False),0,a+1,True)
            for c in spans[2] if column else ():
                strip = clip(clip(column,2,c,False),2,c+1,True)
                for b in spans[1] if strip else ():
                    piece = clip(clip(strip,1,b,False),1,b+1,True)
                    ring = []
                    for p in piece:
                        q = tuple(min(VERTEX,max(0,round((p[i]-o)*VERTEX))) for i,o in enumerate((a,b,c)))
                        if not ring or ring[-1] != q:
                            ring.append(q)
                    while len(ring) > 1 and ring[0] == ring[-1]:
                        ring.pop()
                    if len(ring) >= 3 and any(newell(ring)):
                        yield (a,b,c),ring


def split_boxes(w,field):
    """只保留原构件露在外面的表面，跨格匾额按原字形切 UV。"""
    blocked = exempt(w)
    # 摊位即使不再分配交易岗位，柜前原有的两格净空也要保留。
    for shop in w.city.get('market', []):
        if 'counter' not in shop and shop['id'] != 'stable':
            x, y, z = shop['position']
            blocked[y:y+2, z, x] = True
    cells = defaultdict(bytearray)
    shapes = defaultdict(int)
    light = defaultdict(int)
    flags = field['flags'].tolist()

    def glow(key,emission):
        if emission >= 88:
            light[key] = max(light[key],15 if emission>=240 else 11 if emission>=185 else 6)
    rows = field['details'].tolist()
    # 画出来的直角构件按格登记，用来剔掉被另一块整面压住的面。
    solid = defaultdict(list)
    for i,(x,y,z,width,height,depth,raw) in enumerate(rows):
        if raw & SLANT:
            continue
        for a in range(x//UNIT,(x+width-1)//UNIT+1):
            for b in range(y//UNIT,(y+height-1)//UNIT+1):
                for c in range(z//UNIT,(z+depth-1)//UNIT+1):
                    solid[a,b,c].append(i)

    def covered(i,cell,axis,upper,low,high):
        """格内这片面紧贴着另一块构件且被它整片盖住；盖它的那块所在格被让空时不算。"""
        plane = (high if upper else low)[axis]
        beyond = list(cell)
        if plane == (cell[axis]+upper)*UNIT:
            beyond[axis] += 1 if upper else -1
            b,c,a = beyond[1],beyond[2],beyond[0]
            if not (0 <= a < blocked.shape[2] and 0 <= b < blocked.shape[0] and 0 <= c < blocked.shape[1]) or blocked[b,c,a]:
                return False
        for j in solid[tuple(beyond)]:
            if j == i:
                continue
            x,y,z,width,height,depth,_ = rows[j]
            other = ((x,x+width),(y,y+height),(z,z+depth))
            lo,hi = other[axis]
            if not (lo <= plane < hi if upper else lo < plane <= hi):
                continue
            if all(other[o][0] <= low[o] and high[o] <= other[o][1] for o in range(3) if o != axis):
                return True
        return False
    for i,(x,y,z,width,height,depth,raw) in enumerate(rows):
        X,Y,Z = x+width,y+height,z+depth
        mat = raw & ~SLANT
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
                    glow(key,emission)
                    part = cells[key]
                    if raw & SLANT:
                        continue
                    low,high = (a*UNIT+u,b*UNIT+v,c*UNIT+t),(a*UNIT+U,b*UNIT+V,c*UNIT+T)
                    for bit in range(6):
                        if faces >> bit & 1 and covered(i,key,bit//2,bit%2,low,high):
                            faces &= ~(1 << bit)
                    if not faces:
                        continue
                    # 高六位为面，低九位为材质，第十位标记自定义字面 UV。
                    part.extend(struct.pack('>6BH',u,v,t,U,V,T,(faces<<10) | (bool(glyph)<<9) | mat))
                    if glyph:
                        l,r,s,n = (u,U,a*UNIT-x,width) if width>depth else (t,T,c*UNIT-z,depth)
                        part.extend(bytes(round(255*numer/denom) for numer,denom in (
                            (l+s,n),(r+s,n),(v+b*UNIT-y,height),(V+b*UNIT-y,height))))
    slants = field['slants'].tolist() if 'slants' in field else []
    for *row,mat in slants:
        mat = int(mat)
        for key,ring in slant_pieces(row):
            a,b,c = key
            if blocked[b,c,a]:
                continue
            glow(key,flags[mat][0])
            # 面位为零的记录是多边形：首字节为顶点数，其后每点三字节。
            cells[key].extend(struct.pack('>6BH',len(ring),0,0,0,0,0,mat))
            cells[key].extend(bytes(v for p in ring for v in p))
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
    for panel in w.gate_panels:
        panel.check(cells, lighting)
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
