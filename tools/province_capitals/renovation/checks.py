"""从施工格检验门扇、设施和成圈的实体墙段。"""
from collections import deque
import json
import numpy as np
from PIL import Image,ImageDraw,ImageFilter
from worldplan.decoration import encode_columns
from province_capitals.game.compile import encode_streets
from .access import DIRECTIONS, FACING, DESIGN
from .terrain import PAVE, ROOT
from .street_details import UNIT

MARKET_CATALOG = ROOT / 'src/main/resources/data/yuanxian/market/catalog.json'


def check_trade_cells(w, shops):
    menus = json.loads(MARKET_CATALOG.read_text())['menus']
    if set(w.trade_cells.values()) != set(range(1, len(shops) + 1)):
        raise ValueError(('街铺交易编号不连续', w.city['region_id']))
    if len({shop['name'] for shop in shops}) != len(shops):
        raise ValueError(('街铺重复绑定', w.city['region_id']))
    stands = {place['id']: place for place in w.city['life']['places'] if place['id'].startswith('street_')}
    if len(stands) != len(shops):
        raise ValueError(('街铺与岗位数量不符', w.city['region_id']))
    for number, shop in enumerate(shops, 1):
        if shop['id'] not in menus:
            raise ValueError(('街铺缺少货单', shop['name'], shop['id']))
        stand = stands.get(f'street_{number:02}')
        if not stand or stand['block_pos'] != shop['counter'] or stand['pos'] != shop['position']:
            raise ValueError(('柜台与摊主岗位不符', shop['name']))


def prepare_stands(w):
    """先整平入口、确定生活点，保证摆放家具后不再清空房内方块或移动岗位。"""
    c = w.city
    state, floor, clear = w.block_name, w.has_floor, w.is_clear
    def landing(p):
        x,y,z=p
        w.ground[z,x]=min(w.ground[z,x],y-1)
        if (x,z) not in w.treads and (x,z) not in getattr(w,'frontage_paving',{}):
            w.set(x,y-1,z,PAVE)
        w.blocks[y:y+2,z,x]=0
    for row in c['player_housing']:
        landing(row['entry']);landing(row['steward'])
    for row in c['npc_housing']:landing(row['outside'])
    # 琳琅阁低矮柜脚占用原模型读者格；正式交互脚点留足两格。
    for key in ('store','auction'):landing(c['tianheng'][key]['reader'])
    for row in c['life']['places']:
        x,y,z=row['pos'];block=row.get('block')
        if block and state(*row['block_pos'])!=block:raise ValueError(('功能方块丢失',row))
        if not floor(x,y,z) or not clear(x,y,z):
            if row['id'].endswith('_social') and not block:landing(row['pos'])
            else:
                near=sorted(([u,k,v] for u in range(x-3,x+4) for v in range(z-3,z+4) for k in range(y-3,y+4)
                             if floor(u,k,v) and clear(u,k,v)),key=lambda p:sum(abs(a-b)for a,b in zip(p,(x,y,z))))
                if not near:raise ValueError(('生活岗位无站位',row))
                row['pos']=near[0]
                if not block:row['block_pos']=near[0]


def fixture_checks(w, blocked_steps):
    c = w.city
    state, floor, clear = w.block_name, w.has_floor, w.is_clear
    for row in c['life']['places']:
        if row.get('block') and state(*row['block_pos']) != row['block']:
            raise ValueError(('功能方块丢失', row))
    shops = [s for s in c.get('market', []) if 'counter' in s]
    if hasattr(w, 'trade_cells'):
        check_trade_cells(w, shops)
    for number,shop in enumerate(shops,1):
        if hasattr(w,'trade_cells'):
            if w.trade_cells.get(tuple(shop['counter']))!=number or state(*shop['counter'])!=w.quarter_states[tuple(shop['counter'])]:
                raise ValueError(('柜身与铺址不符',shop))
            if not floor(*shop['position']) or not clear(*shop['position']):
                raise ValueError(('铺面前没有买家站位',shop))
        elif state(*shop['counter'])!='yuanxian:market_trade_'+shop['id']:
            raise ValueError(('柜台丢失',shop))
    if w.city['region_id']=='donghuang' and len(w.horses)!=3:raise ValueError('马栏内需要三匹实体马')
    for g in c['city_gates']:
        x,y,z=g['door'];h=g['span']//2
        if state(*g['controller'])!='yuanxian:city_gate_winch':raise ValueError(('缺少绞盘',g))
        for px in range(x-h,x+h+1):
            if not floor(px,y,z):raise ValueError(('门槛悬空',g['id'],px))
            for yy in range(y,y+g['height']):
                if state(px,yy,z)!='yuanxian:city_gate_passage':raise ValueError(('门槽不连续',g['id'],px,yy))
    for p in w.horses:
        x,y,z=map(int,p[:3])
        if not floor(x,y,z) or not clear(x,y,z):raise ValueError(('马栏实体脚点受阻',p,state(x,y,z)))
    # 检查铺完的街面，不把第一格路肩的高度沿整条街复制。
    source_rise=np.ptp([p[1] for p in w.routes[0][2]])
    rise=np.ptp([p[1] for p in c['roads'][0]['points']])
    if rise+2<source_rise:raise ValueError(('主街丢失地形高差',source_rise,rise))
    def walk_air(block):
        return block in ('minecraft:air','minecraft:short_grass','yuanxian:city_gate_passage') or 'sign' in block
    for road in c['roads']:
        previous=None
        for x,y,z in road['points']:
            options=[v for v in (y,y+1,y-1,y+2,y-2) if not walk_air(state(x,v,z))
                     and state(x,v,z) not in ('minecraft:water','minecraft:lava')
                     and all(walk_air(state(x,v+dy,z)) for dy in (1,2))]
            if previous is not None:options=[v for v in options if abs(v-previous)<=1]
            if not options:raise ValueError(('街面缺少可步行台阶',road['id'],x,y,z))
            previous=min(options,key=lambda v:abs(v-(previous if previous is not None else y)))
    if hasattr(w,'frontage_paving'):
        crest=max(y for y,_ in w.frontage_paving.values())
        for (x,z),(y,expected) in w.frontage_paving.items():
            if w.states[w.blocks[y,z,x]]!=expected or not floor(x,y,z):
                raise ValueError(('府阶踏面或下方承托缺失',x,y,z))
            if any(state(x,k,z)!='minecraft:air' for k in range(y+1,max(crest+2,y+3))):
                raise ValueError(('府阶上方还有其他路层或遮挡',x,y,z))
    # 用实际门台、侧墙、门槽和水关作闭合检查。八向洪泛会暴露斜角的单格缺口。
    mask=Image.new('L',(w.w,w.d));ImageDraw.Draw(mask).line([tuple(p) for p in c['town_wall']['points']],fill=1,width=3)
    band=np.array(mask.filter(ImageFilter.MaxFilter(25)),bool)
    z,x=np.where(band);base=w.ground[z,x]
    tall=np.zeros_like(band)
    for off in (1,2,3):
        layer=w.blocks[base+off,z,x]
        if off==1:solid=layer!=0
        else:solid&=layer!=0
    tall[z,x]=solid
    for g in c['city_gates']:
        gx,gy,gz=g['door'];h=g['span']//2
        tall[gz,gx-h:gx+h+1]=True
    # 水门允许通船。先检查实际水面和船道，再只在墙线上封住设计的门洞做洪泛。
    for gate in c.get('water_gates',[]):
        x,y,z=gate['center'];half=gate['span']//2
        for i in range(-half,half+1):
            u,v=(x,z+i) if gate['axis']=='x' else (x+i,z)
            tall[v,u]=True
            if abs(i)>2:continue
            for j in range(-5,6):
                a,b=(u+j,v) if gate['axis']=='x' else (u,v+j)
                if state(a,y-1,b)!='minecraft:water' or not clear(a,y,b):
                    raise ValueError(('水门通船净空',gate['name'],a,y,b))
    # 多源 BFS 只需到达城中央样点即可判定漏围。
    visited=np.zeros_like(tall);queue=deque()
    for xx in range(w.w):
        for zz in (0,w.d-1):
            if not tall[zz,xx]:visited[zz,xx]=True;queue.append((xx,zz))
    for zz in range(w.d):
        for xx in (0,w.w-1):
            if not tall[zz,xx]:visited[zz,xx]=True;queue.append((xx,zz))
    while queue:
        x,z=queue.popleft()
        for u,v in ((x+1,z),(x-1,z),(x,z+1),(x,z-1),(x-1,z-1),(x+1,z+1),(x-1,z+1),(x+1,z-1)):
            if 0<=u<w.w and 0<=v<w.d and not visited[v,u] and not tall[v,u]:
                visited[v,u]=True;queue.append((u,v))
    for g in c['city_gates']:
        x,y,z=g['door'];s=1 if g['facing']=='south' else -1
        if visited[z-s*18,x]:raise ValueError(('陆门两翼未闭合',g['id']))
    if hasattr(w,'trade_cells'):
        for shop in c['market']:
            x,_,z=shop['position']
            if visited[z,x]:raise ValueError(('街市未被城墙围住',shop['name']))
            if 'counter' not in shop and shop['id'] != 'stable' and not clear(*shop['position']):
                raise ValueError(('陈设摊前的通道被占用', shop['name']))
        check_walkways(w, blocked_steps)
    c['status']['renovation_checks']={'closed_perimeter':True,'functional_stands':len(c['life']['places']),'gates':len(c['city_gates']),'horses':len(w.horses)}


def edge_height(state, direction):
    """以半格计量相邻两格的接触面，楼梯只有迎向低处的一侧能从下层迈入。"""
    if '_slab[' in state and 'type=bottom' in state:
        return 1
    if '_stairs[' in state and 'half=bottom' in state:
        dx,dz = direction
        if 'facing='+FACING[-dx,-dz] in state:
            return 1
    return 2


def can_walk(w, p, q):
    x,y,z = p
    u,h,v = q
    a = 2*y+edge_height(w.states[w.blocks[y,z,x]],(u-x,v-z))
    b = 2*h+edge_height(w.states[w.blocks[h,v,u]],(x-u,z-v))
    return abs(a-b)<=1


def walkable_edge(w,feet,p,q,*,walking=True):
    x,y,z = p
    u,h,v = q
    # 踏上半阶时，身体已经在低处抬高，雨棚和檐口须为此留出净空。
    if (h>y and not feet[h+2,z,x]) or (h<y and not feet[y+2,v,u]):
        return False
    return not walking or h==y or can_walk(w,p,q)


def check_road(w,road,feet,visited):
    """在随道路推进的窗口内连通相邻横断面。允许绕开一格路牌，不能绕整条街走别的路。"""
    radius = max(1,road['width']//2)
    previous = None
    for x,y,z in road['points']:
        left,north = max(0,x-radius),max(0,z-radius)
        area = visited[y-1:y+2,north:z+radius+1,left:x+radius+1]
        support = {(left+int(a),y-1+int(h),north+int(b)) for h,b,a in zip(*area.nonzero())}
        current = support if previous is None else previous & support
        queue = list(current)
        for p in queue:
            u,h,v = p
            for dx,dz in DIRECTIONS.values():
                for level in (h,h-1,h+1):
                    q = u+dx,level,v+dz
                    if q in support and q not in current and walkable_edge(w,feet,p,q):
                        current.add(q)
                        queue.append(q)
        if not current:
            raise ValueError(('街道路幅内无法连续步行',road['id'],(x,y,z)))
        previous = current


def check_flights(w):
    """用最后一轮市集和陈设落成后的方块核对楼梯，不从预计标高推断朝向。"""
    stairs = {}
    for (x,z),(y,expected) in w.treads.items():
        state = w.states[w.blocks[y,z,x]]
        if state!=expected:
            raise ValueError(('街道踏面被覆盖',x,y,z,expected,state))
        if '_stairs[' not in state:
            continue
        dx,dz = DIRECTIONS[state.split('facing=')[1].split(',')[0]]
        lower = [(u,v) for u,v in DIRECTIONS.values() if w.street[z+v,x+u]==y-1]
        if lower!=[(-dx,-dz)] or 'shape=straight' not in state or w.blocks[y+1:y+3,z,x].any():
            raise ValueError(('直梯方向、低邻或净空错误',x,y,z,state,lower))
        stairs[x,z] = y,dx,dz
    for (x,z),(y,dx,dz) in stairs.items():
        if not any(stairs.get((x+i*dx,z+i*dz))==(y+i,dx,dz) for i in (-1,1)):
            raise ValueError(('单级坡口应使用半砖',x,y,z))
        if stairs.get((x-dz,z+dx))==(y,dx,dz):
            continue
        n = 1
        while stairs.get((x+n*dz,z-n*dx))==(y,dx,dz):
            n+=1
        if n<DESIGN['minimum_flight_width']:
            raise ValueError(('直梯路幅不足',x,y,z,n))
        for side in (-1,n):
            u,v = x+side*dz,z-side*dx
            cap = w.states[w.blocks[y,v,u]]
            if w.street[v,u]!=y or (u,v) in stairs or '_slab[' in cap or not w.blocks[y,v,u]:
                raise ValueError(('直梯两端缺少整石封边',u,y,v,cap))
    for row in w.route_rows+w.city['access_paths']:
        path = row['points']
        for (a,_,b),(x,_,z),(u,_,v) in zip(path,path[1:],path[2:]):
            if (x,z) in stairs and (x-a,z-b)!=(u-x,v-z):
                raise ValueError(('梯段须在水平平台转向',row.get('id',row.get('building_id')),x,z))


def walking_space(w, blocked_steps=()):
    """从落地后的方块、地下挖空和桥面计算落脚格与身体净空。"""
    names = [s.split('[')[0] for s in w.states]
    passable = np.array([name in ('minecraft:air','minecraft:short_grass','minecraft:fern','minecraft:light',
                                  'minecraft:ladder','yuanxian:city_gate_passage')
                         or state=='minecraft:snow[layers=1]'
                         or name.endswith(('_sign','_door')) for name,state in zip(names,w.states)])
    firm = np.array([name not in ('minecraft:water','minecraft:lava')
                     and not name.endswith(('_fence','_leaves','_pane','_wall'))
                     and 'lamp' not in name and 'capital_street' not in name
                     and 'capital_landmark' not in name for name in names]) & ~passable
    feet = passable[w.blocks]
    floor = firm[w.blocks]
    for y,cells in enumerate(w.blocks):
        feet[y,w.ground>=y] = False
        floor[y,(w.ground>=y)&(cells==0)] = True
    for (cx,cz),cuts in w.cuts.items():
        for dx,y,dz in cuts:
            x,z = cx*16+dx,cz*16+dz
            if not w.blocks[y,z,x]:
                feet[y,z,x] = True
                floor[y,z,x] = False
    # 细木作拱桥：桥面顶所在的格就是落脚格，四分之一格的升高可以直接走上去。
    for (x,z),top in getattr(w,'decks',{}).items():
        y = (top-1)//UNIT
        floor[y,z,x] = True
        feet[y,z,x] = False
    # 起点和所有目标都使用脚底坐标；以实心地面、两格头部空间认定可站立。
    walk = floor[:-2] & feet[1:-1] & feet[2:]
    for x, y, z in blocked_steps:
        if 0 <= y < len(walk):
            walk[y, z, x] = False
    return walk,feet


def reachable(w, walk, feet, *, walking):
    visited = np.zeros_like(walk)
    city = w.city
    x,y,z = city['entries'][0]['position']
    queue = deque([(x,y-1,z)])
    if not walk[y-1,z,x]:
        raise ValueError(('陆门入口无净空',city['region_id']))
    visited[y-1,z,x] = True
    while queue:
        x,y,z = queue.popleft()
        for u,v in ((x-1,z),(x+1,z),(x,z-1),(x,z+1)):
            if not (0 < u < w.w-1 and 0 < v < w.d-1):
                continue
            for h in (y,y-1,y+1):
                if not (0 <= h < len(walk) and walk[h,v,u] and not visited[h,v,u]):
                    continue
                if not walkable_edge(w,feet,(x,y,z),(u,h,v),walking=walking):
                    continue
                visited[h,v,u] = True
                queue.append((u,h,v))
    return visited


def street_heights(w, visited):
    """取已铺设、可从城门走到的实际路幅。街道记承托层，接巷记录脚底。"""
    surface = w.street.copy()
    for (x, z), y in w.walkways.items():
        surface[z, x] = y - 1
    z, x = np.nonzero(surface >= 0)
    y = surface[z, x]
    usable = visited[y, z, x]
    half = np.array(['_slab[' in state and 'type=bottom' in state for state in w.states])
    feet2 = np.zeros_like(surface, dtype='<u2')
    feet2[z, x] = np.where(usable, 2 * (y + 1) - half[w.blocks[y, z, x]], 0)
    return encode_streets(feet2)


def check_walkways(w, blocked_steps):
    """街道和接巷要求双向步行；屋内床铺、柜台等仍按原来的可达性检查。"""
    check_flights(w)
    city = w.city
    walk,feet = walking_space(w, blocked_steps)
    visited = reachable(w,walk,feet,walking=True)
    for road in city['roads']+w.gate_approaches:
        check_road(w,road,feet,visited)
    targets = [(v['name'],v['position']) for v in city['market']]
    targets.extend(all_targets(city))
    for path in city['access_paths']:
        points = path['points']
        for x,y,z in points:
            if not visited[y-1,z,x]:
                raise ValueError(('接巷未接通街网',path['building_id'],(x,y,z)))
        for (x,y,z),(a,b,c) in zip(points,points[1:]):
            if abs(x-a)+abs(z-c)!=1 or abs(y-b)>1:
                raise ValueError(('门前巷道断阶',path['building_id'],(x,y,z),(a,b,c)))
            if not walkable_edge(w,feet,(x,y-1,z),(a,b-1,c)):
                raise ValueError(('接巷无法双向步行',path['building_id'],(x,y,z),(a,b,c)))
        targets.extend((path['building_id'],point) for point in points)
    city['terrain']['street_feet2'] = street_heights(w, visited)
    visited = reachable(w,walk,feet,walking=False)
    missing = [(key,(x,y,z)) for key,(x,y,z) in targets if not visited[y-1,z,x]]
    if missing:
        raise ValueError(('陆门至设施或柜台不通',city['region_id'],missing))
    city['coverage']['walk_targets'] = len({tuple(p) for _,p in targets})
    # 路灯在模板放置后才补。把已验过的接巷、整幅门台和设施站位一并交给区块施工器。
    reserved = np.zeros_like(w.ground, dtype=bool)
    if hasattr(w, 'bridge_landings'):
        # 桥头灯随栏柱落位，桥台及相接的路口不再另放街灯。
        reserved |= w.bridge_landings
    for x,z in w.walkways:
        reserved[z,x] = True
    for x,z in w.treads:
        reserved[z,x] = True
    for _, (x,_,z) in targets:
        reserved[z,x] = True
    for road in city['roads']:
        for x,_,z in road['points']:
            reserved[z,x] = True
    city['terrain']['lamp_clear_columns'] = encode_columns(reserved)


def all_targets(city):
    targets = [(v['id'],v['pos']) for v in city['life']['places']]
    targets.extend((v['id'],v['entrance']) for v in city['buildings'])
    targets.extend((v['id'],v['position']) for v in city['entries']+city['waystones'])
    targets.extend((v['id'],v['steward']) for v in city['player_housing'])
    targets.extend((v['id'],v['outside']) for v in city['npc_housing'])
    targets.extend((v['id'],v['position']) for v in city['qianji']['targets'])
    targets.extend((k,city['tianheng'][k]['reader']) for k in ('store','auction'))
    return targets
