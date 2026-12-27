"""将 1/64 格木作按实际区块拆分。每页的 256 列直接对应区块内的 (z,x)。

仅保留城门匾灯和市面之外的细部，页号和列号在服务端索引碰撞，在客户端索引
静态网格；无需随区块发送模型或创建方块实体。颜色图每格留四像素边，防止串色。

斜放构件（field 里的 slants）只画六个真实斜面，按格裁成凸多边形；它们在 details
里的 1/16 条带带 SLANT 标记，只算碰撞和光照，不出面。
"""
from collections import defaultdict
from functools import lru_cache
import gzip
from itertools import combinations
import json
import math
import struct

import numpy as np
from PIL import Image
from province_capitals.vegetation import plant_trees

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
    # 值房的墙、檐、屋脊要到街区施工时才落位，种树时先留出这间屋的空间。
    for x, y, z, _ in w.guardhouses:
        mask[y:y+7,z-3:z+4,x-4:x+5] = True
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
    for (x,z),(y,_) in w.treads.items():
        mask[y+1:y+4,z,x] = True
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


def face_plane(poly):
    """以格内整数顶点求有向平面，同面异向的两片不能互相裁掉。"""
    normal = tuple(map(int,newell(poly)))
    divisor = math.gcd(*normal)
    normal = tuple(v//divisor for v in normal)
    return normal, sum(v*p for v,p in zip(normal,poly[0]))


def visible_slants(plane, parts):
    """斜摊的檐板和篷布也会共面。沿顶点与边的交点分段，每段只保留最上层材质。

    同一条分界的两边共用交点，最后一起量化。逐片扣多边形再取整会重新留下窄重叠。
    """
    if len(parts) < 2:
        return parts
    normal, distance = plane
    axis = max(range(3), key=lambda i: abs(normal[i]))
    u,v = (axis+1)%3, (axis+2)%3
    edges = []
    events = set()
    for index,(ring,_) in enumerate(parts):
        for a,b in zip(ring,ring[1:]+ring[:1]):
            events.add(a[u])
            if a[u] == b[u]:
                continue
            if a[u] > b[u]:
                a,b = b,a
            edges.append((a[u],a[v],b[u],b[v],index))

    def at(edge, x):
        a,b,c,d,_ = edge
        return b+(d-b)*(x-a)/(c-a)

    for a,b in combinations(edges,2):
        left,right = max(a[0],b[0]),min(a[2],b[2])
        if left >= right or a[4] == b[4]:
            continue
        dl = at(a,left)-at(b,left)
        dr = at(a,right)-at(b,right)
        if dl*dr < 0:
            events.add(left+(right-left)*dl/(dl-dr))

    def point(x,edge):
        p = [0,0,0]
        p[u],p[v] = round(x),round(at(edge,x))
        depth = (distance-p[u]*normal[u]-p[v]*normal[v])/normal[axis]
        p[axis] = max(0,min(VERTEX,round(depth)))
        return tuple(p)

    cuts = sorted(events)
    strips = []
    overlap = False
    for left,right in zip(cuts,cuts[1:]):
        mid = (left+right)/2
        active = sorted((at(e,mid),e) for e in edges if e[0]<mid<e[2])
        inside = set()
        for i,(y,edge) in enumerate(active):
            if inside and y > active[i-1][0]:
                overlap |= len(inside)>1
                if round(left) != round(right):
                    strips.append((left,right,active[i-1][1],edge,max(inside)))
            inside.symmetric_difference_update((edge[4],))
    if not overlap:
        return parts
    visible = []
    for left,right,low,high,index in strips:
        ring = list(dict.fromkeys((point(left,low),point(right,low),point(right,high),point(left,high))))
        if len(ring)>=3 and newell(ring)[axis]:
            visible.append((ring if normal[axis]>0 else ring[::-1],parts[index][1]))
    return visible


def subtract_face(rect, cover):
    """从矩形扣掉遮挡部分。边界仍在原来的 1/64 格上，不靠偏移面来掩盖闪纹。"""
    x, y, X, Y = rect
    a, b, A, B = cover
    a, b, A, B = max(a, x), max(b, y), min(A, X), min(B, Y)
    if a >= A or b >= B:
        yield rect
        return
    if x < a:
        yield x, y, a, Y
    if A < X:
        yield A, y, X, Y
    if y < b:
        yield a, y, A, b
    if B < Y:
        yield a, B, A, Y


def visible_boxes(index, cell, bounds, faces, solid, boxes, blocked):
    """外露面只归一个构件。墙、梁、压条按作者顺序叠放，最后放的细部盖住底面。"""
    for side in range(6):
        if not faces & (1 << side):
            continue
        axis, upper = divmod(side, 2)
        plane = bounds[axis + 3*upper]
        u, v = ((1, 2), (0, 2), (0, 1))[axis]
        rect = bounds[u], bounds[v], bounds[u+3], bounds[v+3]
        pieces = [rect]
        neighbours = solid[cell]
        if plane == (cell[axis] + upper)*UNIT:
            beyond = list(cell)
            beyond[axis] += 1 if upper else -1
            x, y, z = beyond
            if (0 <= x < blocked.shape[2] and 0 <= y < blocked.shape[0] and 0 <= z < blocked.shape[1]
                    and not blocked[y, z, x]):
                neighbours = neighbours + solid.get(tuple(beyond), [])
        for j in neighbours:
            if j == index:
                continue
            other = boxes[j]
            lo, hi = other[axis], other[axis+3]
            outside = lo <= plane < hi if upper else lo < plane <= hi
            coincident = j > index and other[axis + 3*upper] == plane
            cover = other[u], other[v], other[u+3], other[v+3]
            # 不同深度的穿插由深度缓冲处理，只剔除完全藏在另一构件里的面。
            # 把柜架、窗格的每个交叉点都切开会无谓地放大区块网格。
            if outside and cover[0] <= rect[0] and cover[1] <= rect[1] and cover[2] >= rect[2] and cover[3] >= rect[3]:
                pieces = []
                break
            if not coincident:
                continue
            if cover[0] >= rect[2] or cover[1] >= rect[3] or cover[2] <= rect[0] or cover[3] <= rect[1]:
                continue
            pieces = [part for piece in pieces for part in subtract_face(piece, cover)]
            if not pieces:
                break
        if pieces == [rect]:
            continue
        faces &= ~(1 << side)
        for a, b, A, B in pieces:
            part = list(bounds)
            part[u], part[v], part[u+3], part[v+3] = a, b, A, B
            yield part, 1 << side
    # 没有被裁小的面仍然共用一个盒记录。
    if faces:
        yield bounds, faces


def split_boxes(w,field,blocked=None):
    """只保留原构件露在外面的表面，跨格匾额按原字形切 UV。"""
    if blocked is None:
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
    # 碰撞仍由原始盒决定，绘制单独按可见面拆分。
    boxes = [(x,y,z,x+w,y+h,z+d) for x,y,z,w,h,d,_ in rows]
    solid = defaultdict(list)
    for i,(x,y,z,width,height,depth,raw) in enumerate(rows):
        if raw & SLANT:
            continue
        for a in range(x//UNIT,(x+width-1)//UNIT+1):
            for b in range(y//UNIT,(y+height-1)//UNIT+1):
                for c in range(z//UNIT,(z+depth-1)//UNIT+1):
                    solid[a,b,c].append(i)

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
                    bounds = (a*UNIT+u,b*UNIT+v,c*UNIT+t,a*UNIT+U,b*UNIT+V,c*UNIT+T)
                    for coords, mask in visible_boxes(i,key,bounds,faces,solid,boxes,blocked):
                        p,q,r,P,Q,R = coords
                        part.extend(struct.pack('>6BH',p-a*UNIT,q-b*UNIT,r-c*UNIT,P-a*UNIT,Q-b*UNIT,R-c*UNIT,
                                                (mask<<10) | (bool(glyph)<<9) | mat))
                        if glyph:
                            # 局部露出的字面仍从整块匾的原点取 UV，不能把整个字缩进残片。
                            left,right,span = (p-x,P-x,width) if width>depth else (r-z,R-z,depth)
                            part.extend(bytes(round(255*numer/denom) for numer,denom in (
                                (left,span),(right,span),(q-y,height),(Q-y,height))))
    slants = field['slants'].tolist() if 'slants' in field else []
    panels = defaultdict(list)
    for *row,mat in slants:
        mat = int(mat)
        for key,ring in slant_pieces(row):
            a,b,c = key
            if blocked[b,c,a]:
                continue
            glow(key,flags[mat][0])
            panels[key,face_plane(ring)].append((ring,mat))
    for (key,plane),parts in panels.items():
        for ring,mat in visible_slants(plane,parts):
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
    """只沿用预览人物的落点、朝向和职业。相邻同业轮换外观，整城共享骨架图集。"""
    from tools.npcgen.street_roles import distribute
    cast = field['actors'].tolist()
    data = bytearray(struct.pack('>4sH',b'YXP2',len(cast)))
    for (x,y,z,q,_,_,role,size),look in zip(cast,distribute(cast),strict=True):
        span = walk_span(w,x,round(y/UNIT),z,q) if role == 0 else 0
        data.extend(struct.pack('>3H4B',x,y,z,q,look,min(UNIT,size),span))
    return data


def detach_market(w, field, layers):
    """按原稿图层的半开区间拆下旧铺面，保留相邻住宅的挑檐和城门等细部。"""
    if layers is None:
        # 东荒、灵岳、北原单列整份市集。城门匾灯在分离市集之后追加。
        from . import gate_fittings
        retired = field['details']
        field['details'] = retired[:0]
        field.pop('slants', None)
        gate_fittings.hang(w, field)
        return retired
    details = field['details']
    selected = np.zeros(len(details), dtype=bool)
    for name, (start, end) in layers.items():
        if not 0 <= start < end <= len(details) or selected[start:end].any():
            raise ValueError(('街市图层范围错误', w.city['region_id'], name))
        selected[start:end] = True
    field['details'] = details[~selected]
    return details[selected]


def install(w,field,out,layers=None):
    from province_capitals.quarters import runtime as quarters
    city = w.city
    region = city['region_id']
    retired = detach_market(w, field, layers)
    blocked = exempt(w)
    cells,shapes,lighting = split_boxes(w,field,blocked)
    # 原有树木按原街廓的生长净空落位。新建筑在这些树和原有设施之间施工。
    for x,y,z in cells:
        blocked[y,z,x] = True
    for x, y, z, dx, dy, dz, _ in retired.tolist():
        blocked[y//UNIT:(y+dy-1)//UNIT+1, z//UNIT:(z+dz-1)//UNIT+1, x//UNIT:(x+dx-1)//UNIT+1] = True
    original = plant_trees(w, blocked)
    quarters.install(w, field, out, cells, original)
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
    parts = [b'']*n
    block = 'capital_street_'+region
    for pos,(level,index,col) in pages.items():
        page = index+offsets[level]
        addr = page*COLUMNS+col
        w.set(*pos,f'yuanxian:{block}[page={page}]')
        collision[addr] = shapes[pos]
        parts[addr] = cells[pos]
    info = bytearray(struct.pack('>IH',0x59585332,len(lights)))
    info.extend(lights)
    info.extend(collision.tobytes())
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
    city['coverage']['streetscape'] = dict(blocks=len(cells),lit=sum(bool(lighting.get(p)) for p in cells),pages=len(lights),
        trade_cells=len(w.trade_cells),shops=len(set(w.trade_cells.values())),figures=len(field['actors']))


def emit_index(out):
    from tools.npcgen.street import emit
    emit(out)
    cities = json.loads(SOURCE.read_text())
    regions = [name for name,cfg in cities.items() if cfg.get('streetscape') or cfg.get('street_details')]
    write_json(out/'data/yuanxian/capital_street/index.json',regions)
