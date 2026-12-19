"""从门外平台接到可达的街面。路径用承托格的 Y，写入清单时换回脚底坐标。"""
from dataclasses import dataclass
from heapq import heappop, heappush
from itertools import count
import json
import numpy as np

from .terrain import FRAME, SOURCE, STONE, market_field

RULES = SOURCE.with_name('streets.json')
DESIGN = json.loads(RULES.read_text())
COST = DESIGN['costs']
DIRECTIONS = {'north': (0,-1), 'south': (0,1), 'east': (1,0), 'west': (-1,0)}
FACING = {v:k for k,v in DIRECTIONS.items()}


@dataclass(frozen=True)
class Door:
    owner: str
    x: int
    y: int
    z: int
    direction: tuple
    civic: bool = False


def entrances(city):
    """住宅以实际门槛所在的边为准。旋转或镜像过的模板可能仍保留原来的朝向字段。"""
    for row in city['buildings']:
        key = row['id']
        if key.startswith('npc_courtyard_') or (key == 'lord_manor' and city['region_id'] == 'donghuang'):
            continue
        x, y, z = row['entrance']
        a, _, b = row['bounds']['min']
        A, _, B = row['bounds']['max']
        distances = {'north':z-b, 'south':B-z, 'west':x-a, 'east':A-x}
        face = row['facing']
        if distances[face] and 0 in distances.values():
            face = min(distances, key=distances.get)
        dx, dz = DIRECTIONS[face]
        steps = distances[face]+1
        yield Door(key, x+dx*steps, y-1, z+dz*steps, (dx,dz), row['role'] != 'house')
    for row in city['npc_housing']:
        x, y, z = row['outside']
        yield Door(row['id'], x, y-1, z, DIRECTIONS[row['facing']])
    for row in city['entries']:
        if row['id'] not in ('qianji','player_land'):
            continue
        x, y, z = row['position']
        dx, dz = DIRECTIONS[row['facing']]
        if row['id'] == 'qianji':
            x += dx
            z += dz
        yield Door(row['id'], x, y-1, z, (dx,dz), True)
    place = next(p for p in city['life']['places'] if p['id'] == 'landmark_cultivation')
    x, y, z = place['pos']
    yield Door('main_landmark', x, y-1, z, DIRECTIONS['south'], True)


def find_route(start, direction, available, ground, goal, *, target=None, deck=None):
    """保留入射方向，减少折返。支巷搜索整张已铺路网，不预选隔着院墙或高坎的最近点。"""
    first = start, direction
    via = {first: None}
    dist = {first: 0}
    sequence = count()
    queue = [(0, 0, next(sequence), first, 0)]
    while queue:
        _, cost, _, node, distance = heappop(queue)
        if dist[node] != cost:
            continue
        (x,z), previous = node
        if goal(x,z,distance):
            path = []
            while node is not None:
                path.append(node[0])
                node = via[node]
            return path[::-1]
        if deck is not None and deck[z,x] >= 0:
            continue
        for dx,dz in DIRECTIONS.values():
            if previous == (-dx,-dz):
                continue
            u, v = x+dx, z+dz
            if not (0 <= u < ground.shape[1] and 0 <= v < ground.shape[0] and available[v,u]):
                continue
            grade = abs(int(ground[v,u])-int(ground[z,x]))
            price = cost+COST['step']+COST['grade']*grade
            if previous and previous != (dx,dz):
                price += COST['turn']
            if (0 < u < ground.shape[1]-1 and 0 < v < ground.shape[0]-1
                    and not (available[v-dx,u+dz] and available[v+dx,u-dz])):
                price += COST['narrow']
            key = (u,v),(dx,dz)
            if price >= dist.get(key, float('inf')):
                continue
            dist[key] = price
            via[key] = node
            estimate = 0 if target is None else (abs(u-target[0])+abs(v-target[1]))*COST['step']
            heappush(queue, (price+estimate, price, next(sequence), key, distance+1))
    raise ValueError(('找不到可接入的街巷', start, target))


def grades(path, ground, start, end):
    """逐行择高，锁定首尾。优先让转角和门台保持水平，陡坡必须有足够的踏步长度。"""
    last = len(path)-1
    gentle = last >= 2*abs(end-start)
    costs = {(start,False): 0}
    parents = []
    for i,(x,z) in enumerate(path[1:],1):
        choices = {}
        previous = {}
        turn = i < last and path[i-1][0] != path[i+1][0] and path[i-1][1] != path[i+1][1]
        for (h,stepped), cost in costs.items():
            toward = (end>h)-(end<h)
            for y in (h,h+toward) if toward and not (gentle and stepped) else (h,):
                if abs(y-end) > last-i:
                    continue
                price = cost + COST['earthwork']*abs(y-int(ground[z,x]))
                if y != h:
                    price += COST['stair']
                    if turn or i == last or i < DESIGN['landing_depth']:
                        price += COST['turn']
                key = y,y!=h
                if price < choices.get(key, float('inf')):
                    choices[key] = price
                    previous[key] = h,stepped
        parents.append(previous)
        costs = choices
    if not costs:
        raise ValueError(('接巷长度不足以放下台阶', path[0], start, path[-1], end))
    key = min(costs,key=costs.get)
    heights = [end]
    for row in reversed(parents):
        key = row[key]
        heights.append(key[0])
    return heights[::-1]


def flight_space(path, free, direction):
    """直段整幅都要容得下踏步和两道垂带。"""
    dx,dz = direction
    margin = DESIGN['minimum_flight_width']//2 + DESIGN['flight_border']
    for i,(x,z) in enumerate(path):
        if (x,z)!=(path[0][0]+i*dx,path[0][1]+i*dz):
            return False
        for side in range(-margin,margin+1):
            u,v = x+dz*side,z-dx*side
            if not (0<=u<free.shape[1] and 0<=v<free.shape[0] and free[v,u]):
                return False
    return True


def lengthen(path, rise, free):
    """窄巷不够放坡时，在空地内平移一段直线，给两处转角和缓坡留出长度。"""
    turns = sum(a[0]!=c[0] and a[1]!=c[1] for a,c in zip(path,path[2:]))
    # 把直段向外绕成一个矩形，新增四个转角。
    need = 2*abs(rise)+turns+4-(len(path)-1)
    if need<=0:
        return path
    depth = (need+1)//2
    taken = set(path)
    for i,(x,z) in enumerate(path[:-2]):
        dx,dz = path[i+1][0]-x,path[i+1][1]-z
        for j in range(min(len(path)-1,i+2*DESIGN['lane_width']),i+1,-1):
            if path[j]!=(x+dx*(j-i),z+dz*(j-i)):
                continue
            for sign in (1,-1):
                def offset(k,side):
                    a,b = path[k]
                    return a+side*sign*dz,b-side*sign*dx
                extra = [offset(i,d) for d in range(1,depth)]
                extra.extend(offset(k,depth) for k in range(i,j+1))
                extra.extend(offset(j,d) for d in range(depth-1,0,-1))
                if all((a,b) not in taken and 0<=a<free.shape[1] and 0<=b<free.shape[0] and free[b,a] for a,b in extra):
                    return path[:i+1]+extra+path[j:]
    return path


def surface(w, x, y, z, material, *, support=None, bridge=False, pier=False):
    """削坡要清掉原坡顶，垫高的石路砌到地面；高架与水面下保留原有净空。"""
    ground = int(w.ground[z,x] if support is None else support)
    if w.ground[z,x] > y:
        w.ground[z,x] = y
    if bridge:
        if pier:
            w.blocks[ground+1:y,z,x] = w.code(FRAME)
    elif ground < y:
        w.blocks[ground:y,z,x] = w.code(STONE)
    w.blocks[y,z,x] = w.code(material)
    w.blocks[y+1:max(ground+1,y+4),z,x] = 0


def landing_grade(x, z, y, doors):
    """门外先留矩形平台。坡面按正交轴的较远一侧收束，四角不切出斜齿。"""
    for door in doors:
        dx,dz = door.direction
        forward = (x-door.x)*dx+(z-door.z)*dz
        side = abs((x-door.x)*dz-(z-door.z)*dx)
        distance = max(0, -forward, forward-DESIGN['landing_depth']+1, side-DESIGN['lane_width']//2)
        if distance < abs(y-door.y):
            y = max(door.y-distance, min(door.y+distance, y))
    return y


def market_obstacles(world, surface_y, source=None):
    """街市细木作在铺路后才装入。先按相同的格界排除柜台、摊架、立柱和低檐。"""
    from .street_details import UNIT
    mask = np.zeros_like(surface_y, dtype=bool)
    with np.load(source or market_field(world.city['region_id'])) as field:
        for x,y,z,width,height,depth,_ in field['details'].tolist():
            for u in range(x//UNIT,(x+width-1)//UNIT+1):
                for v in range(z//UNIT,(z+depth-1)//UNIT+1):
                    floor = int(surface_y[v,u])+1
                    if y+height > floor*UNIT and y < (floor+3)*UNIT:
                        mask[v,u] = True
    return mask


def link_doors(w, doors, available, deck, owners, profile):
    ground = w.ground.copy()
    # 浮岛上表面也能承路。这里不把悬空屋顶算作街面。
    if w.city['region_id'] == 'lingyue':
        y,z,x = np.nonzero(w.blocks == w.code('minecraft:grass_block'))
        np.maximum.at(ground, (z,x), y)
    rows, columns = np.indices(ground.shape)
    # 不从门台下穿过，原来的坊墙、桥栏、水面也不能被支巷推平。
    free = (w.blocks[ground+1,rows,columns] == 0) & (w.blocks[ground+2,rows,columns] == 0)
    market = market_obstacles(w,np.maximum(ground,deck))
    open_ground = available & (free | (deck >= 0)) & ~market
    # 门台独立保留到本栋施工，避免临街的高宅把相邻低宅的出口抢成高架。
    for door in doors:
        open_ground[door.z,door.x] = False
    street = deck >= 0
    z,x = np.nonzero(street)
    def priority(door):
        distance = np.min(abs(x-door.x)+abs(z-door.z)+abs(deck[z,x]-door.y))
        return not door.civic, distance, door.owner

    w.walkways = {}
    for door in sorted(doors, key=priority):
        start = door.x,door.z
        if not available[door.z,door.x]:
            raise ValueError(('门外是其他地块', w.city['region_id'], door))
        open_ground[door.z,door.x] = True
        def goal(x,z,length):
            return deck[z,x] >= 0 and abs(int(deck[z,x])-door.y) <= length
        path = find_route(start, door.direction, open_ground, ground, goal, deck=deck)
        gx,gz = path[-1]
        rise = int(deck[gz,gx])-door.y
        if len(path)-1 < 2*abs(rise) and abs(rise)>=2:
            free = open_ground & (deck<0)
            if len(path)-1>abs(rise) or not flight_space(path,open_ground,door.direction):
                path = lengthen(path,rise,free)
        heights = grades(path, ground, door.y, int(deck[gz,gx]))
        points = [[u,h+1,v] for (u,v),h in zip(path,heights)]
        owner = owners[gx,gz]
        w.walkways[gx,gz] = heights[-1]+1
        w.city['access_paths'].append(dict(building_id=door.owner, road_id=owner, points=points, length=len(path)-1))
        for (u,v),h in zip(path[:-1],heights):
            if deck[v,u] >= 0:
                raise ValueError(('支巷与异层街面相交', door, (u,h,v), int(deck[v,u])))
            deck[v,u] = h
            owners[u,v] = owner
            w.walkways[u,v] = h+1
        for i,((u,v),h) in enumerate(zip(path[:-1],heights)):
            dx,dz = path[i+1][0]-u,path[i+1][1]-v
            radius = DESIGN['lane_width']//2
            for shift in range(-radius,radius+1):
                a,b = u+dz*shift,v-dx*shift
                if not (0 <= a < w.w and 0 <= b < w.d):
                    continue
                if shift and (not open_ground[b,a] or deck[b,a]>=0):
                    continue
                if shift and abs(int(ground[b,a])-int(ground[v,u])) > 1:
                    continue
                bridge = h-int(ground[b,a]) >= DESIGN['bridge_gap'] and w.city['region_id']=='lingyue'
                material = profile['civic' if door.civic else 'lane']
                if bridge:
                    material = profile['bridge']
                surface(w,a,h,b,material,support=ground[b,a],bridge=bridge,
                        pier=shift==0 and i%DESIGN['pier_interval']==0)
                deck[b,a] = h
                owners[a,b] = owner
                w.walkways[a,b] = h+1
