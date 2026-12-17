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
    costs = {start: 0}
    parents = []
    for i,(x,z) in enumerate(path[1:],1):
        choices = {}
        previous = {}
        turn = i < last and path[i-1][0] != path[i+1][0] and path[i-1][1] != path[i+1][1]
        for h, cost in costs.items():
            for y in (h,h+1,h-1):
                if abs(y-end) > last-i:
                    continue
                price = cost + COST['earthwork']*abs(y-int(ground[z,x]))
                if y < min(start,end) or y > max(start,end):
                    price += COST['grade']
                if y != h:
                    price += COST['stair']
                    if turn or i == last or i < DESIGN['landing_depth']:
                        price += COST['turn']
                if price < choices.get(y, float('inf')):
                    choices[y] = price
                    previous[y] = h
        parents.append(previous)
        costs = choices
    if end not in costs:
        raise ValueError(('接巷长度不足以放下台阶', path[0], start, path[-1], end))
    heights = [end]
    for row in reversed(parents):
        heights.append(row[heights[-1]])
    return heights[::-1]


def stair(direction, *, timber=False):
    block = DESIGN['timber_stairs' if timber else 'stone_stairs']
    return f'{block}[facing={FACING[direction]},half=bottom,shape=straight,waterlogged=false]'


def join_step(w, points, *, timber=False):
    """接巷的终点属于原街。上行进街时，最后一级也要从低侧走得上去。"""
    if len(points) < 2:
        return
    (u,h,v),(x,y,z) = points[-2:]
    if y > h:
        w.set(x,y-1,z,stair((x-u,z-v),timber=timber))


def surface(w, x, y, z, material, *, support=None, bridge=False, pier=False):
    """削坡要清掉原坡顶，垫高的石路砌到地面；高架与水面下保留原有净空。"""
    ground = int(w.ground[z,x] if support is None else support)
    if w.ground[z,x] > y:
        w.ground[z,x] = y
    if bridge:
        if pier:
            w.blocks[ground+1:y,z,x] = w.code(FRAME)
    elif ground+1 < y:
        w.blocks[ground+1:y,z,x] = w.code(STONE)
    w.blocks[y,z,x] = w.code(material)
    w.blocks[y+1:max(ground+1,y+4),z,x] = 0


def landing_grade(x, z, y, doors):
    """街面穿过门台时，按距门台的步数限制高差，让整幅接坡同步升降。"""
    for door in doors:
        distance = abs(x-door.x)+abs(z-door.z)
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
        heights = grades(path, ground, door.y, int(deck[gz,gx]))
        points = [[u,h+1,v] for (u,v),h in zip(path,heights)]
        owner = owners[gx,gz]
        join_step(w,points)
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
            ascent = None
            if i and heights[i-1] < h:
                ascent = u-path[i-1][0],v-path[i-1][1]
            elif heights[i+1] < h:
                ascent = -dx,-dz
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
                if ascent:
                    material = stair(ascent, timber=bridge)
                surface(w,a,h,b,material,support=ground[b,a],bridge=bridge,
                        pier=shift==0 and i%DESIGN['pier_interval']==0)
                deck[b,a] = h
                owners[a,b] = owner
                w.walkways[a,b] = h+1
