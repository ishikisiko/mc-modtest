"""按整城格稿落下地形、桥面、街坊和交易点。图中的 y 是脚底，游戏高度场记承托格。"""
import json
from math import floor

import numpy as np

from .beiyuan import native_sites
from . import access, masonry, streets
from .street_details import install
from .terrain import FRAME, LAMP, PAVE, SOURCE, STONE, WATER, route, route_rows, wall_points
from province_capitals.vegetation import collect_trees, enclosed_columns

DIRECTIONS = ('south', 'east', 'north', 'west')
STEPS = ((0, 1), (1, 0), (0, -1), (-1, 0))


def inputs(region):
    return SOURCE.with_name(region+'.json'), SOURCE.with_name(region+'.npz')


def materials(region):
    local = f'yuanxian:manor_{region}_'
    states = {
        'air':'minecraft:air', 'wallBase':local+'stone_dark', 'stone':local+'stone',
        'cut':STONE, 'pave':PAVE if region == 'nanjiang' else local+'paving',
        'edge':local+'stone', 'floor':'minecraft:spruce_planks', 'rafter':FRAME,
        'iron':'yuanxian:manor_town_forged_iron', 'log':'minecraft:jungle_log[axis=y]',
        'pond':WATER, 'waterEdge':WATER, 'blaze':'minecraft:lava[level=0]',
        'cliff':local+'stone', 'strata':local+'earth',
        'grass':'minecraft:grass_block', 'grassDark':'minecraft:grass_block',
        'grassLight':'minecraft:grass_block', 'dirt':'minecraft:dirt', 'mud':'minecraft:mud',
        'sand':'minecraft:sand', 'sandy':'minecraft:sandstone', 'silt':'minecraft:cut_sandstone',
        'bluff':'minecraft:red_sandstone', 'low':'minecraft:brown_terracotta',
        'ridgeRock':'minecraft:orange_terracotta', 'upper':'minecraft:smooth_red_sandstone',
        'lightStone':'minecraft:smooth_sandstone', 'basalt':'minecraft:smooth_basalt',
        'obsidian':'minecraft:polished_blackstone', 'rock':'minecraft:tuff',
        'crimson':'minecraft:red_nether_bricks', 'amethyst':'minecraft:amethyst_block',
        'crystalTip':'minecraft:budding_amethyst',
    }
    for tree in ('oak','spruce','jungle'):
        for part in ('log','leaves'):
            key = f'minecraft:{tree}_{part}'
            states[key] = key + ('[axis=y]' if part == 'log' else '[persistent=true,distance=1,waterlogged=false]')
    states['leaves'] = states['leafSun'] = states['minecraft:jungle_leaves']
    return states


def layout(w, cfg, region):
    path, field = inputs(region)
    data = json.loads(path.read_text())
    city = w.city
    data['old'] = native_sites(city)
    city['status'].pop('street_readback', None)
    for key in ('checks','construction_audit'):
        city['blueprint'].pop(key, None)
    city['placement']['anchor_y'] = cfg['anchor_y']
    blocks = materials(region)
    with np.load(field, allow_pickle=False) as grid:
        w.ground = grid['ground']
        palette = grid['palette'].tolist()
        lookup = np.array([w.code(blocks[name]) for name in palette], np.uint16)
        scenery = grid['scenery']
        if scenery.shape != w.blocks.shape or w.ground.shape != w.blocks.shape[1:]:
            raise ValueError(('整城体素图尺寸不符', region))
        z, x = np.indices(w.ground.shape)
        w.blocks[w.ground,z,x] = lookup[grid['surface']]
        points = wall_points(cfg, data, region)
        inside = enclosed_columns(w.w, w.d, points)
        collect_trees(w, scenery, palette, w.ground, inside, lookup)
        y, z, x = np.nonzero(scenery)
        w.blocks[y,z,x] = lookup[scenery[y,z,x]]
        masonry.cladding(w, cfg, points, blocks['wallBase'])
        masonry.corbels(w, data, cfg['masonry'])
        for x,z in grid['grass'].tolist():
            if not inside[z,x]:
                continue
            y = int(w.ground[z,x])+1
            if not w.blocks[y,z,x]:
                w.set(x,y,z,'minecraft:short_grass')
        for x,z,height in grid['bamboo'].tolist():
            if not inside[z,x]:
                continue
            y = int(w.ground[z,x])+1
            if w.blocks[y:y+height,z,x].any():
                continue
            for i in range(height):
                leaves = 'large' if i >= height-2 else 'small' if i == height-3 else 'none'
                w.set(x,y+i,z,f'minecraft:bamboo[age=1,leaves={leaves},stage={int(i == height-1)}]')
    w.routes = data['routes']
    route_rows(w,cfg['scale'],cfg['lift'])
    return data


def add_house(w, index, row, reserved):
    """普通民居使用可进屋的原版门床和楼梯口。临水干栏的下层保留水道。"""
    cx,cz,y,q,width,depth,levels,kind,stilts,style = row
    dx,dz = STEPS[q]
    left,right = -(width//2),(width-1)//2
    back,front = -(depth//2),(depth-1)//2
    local = f"yuanxian:manor_{w.city['region_id']}_"

    def point(x,h,z):
        return cx+dz*x+dx*z, y+h, cz-dx*x+dz*z

    def put(x,h,z,state):
        w.set(*point(x,h,z),state)

    x,_,z = point(left,0,back)
    X,_,Z = point(right,0,front)
    a,b,A,B = min(x,X),min(z,Z),max(x,X)+1,max(z,Z)+1
    if reserved[b:B,a:A].any():
        raise ValueError(('民居占用保留地或主街',index,row))
    reserved[b:B,a:A] = True
    if not stilts:
        w.ground[b:B,a:A] = y-1
        w.blocks[:,b:B,a:A] = 0
        w.blocks[y-1,b:B,a:A] = w.code(local+'stone')
    else:
        np.minimum(w.ground[b:B,a:A], y-1, out=w.ground[b:B,a:A])
    for story in range(levels):
        h = story*4
        w.blocks[y+h:y+h+5,b:B,a:A] = 0
        w.blocks[y+h,b:B,a:A] = w.code(local+'wood_floor')
        for i in range(1,5):
            wall = local+'wall' if style or w.city['region_id'] in ('ximo','moyu') else 'minecraft:spruce_planks'
            for u in range(left,right+1):
                for v in (back,front):
                    put(u,h+i,v,wall)
            for v in range(back,front+1):
                for u in (left,right):
                    put(u,h+i,v,FRAME if v in (back,front) else wall)
        for u in (left+2,right-2):
            for v in (back,front):
                put(u,h+2,v,local+'window')
        put(left+1,h+3,back+1,LAMP)
        if story:
            put(0,h+1,front,'minecraft:air')
            put(0,h+2,front,'minecraft:air')
    w.blocks[y+4*levels,b:B,a:A] = w.code(local+'wood_floor')
    if levels > 1:
        for h in range(1,4*(levels-1)+2):
            put(right-1,h,back+1,f'minecraft:ladder[facing={DIRECTIONS[q]},waterlogged=false]')
    for u,hinge in ((-1,'left'),(0,'right')):
        for h,half in ((1,'lower'),(2,'upper')):
            put(u,h,front,f'minecraft:spruce_door[facing={DIRECTIONS[q]},half={half},hinge={hinge},open=false,powered=false]')
        # 两扇门外各留一条与屋内同宽的台阶，雨棚下的梁饰不能伸到玩家头部。
        for i in (1,2):
            px,_,pz = point(u,0,front+i)
            if reserved[pz,px]:
                continue
            w.walkways[px,pz] = y
            ground = int(w.ground[pz,px])
            if ground > y-1:
                w.ground[pz,px] = y-1
                w.blocks[y:y+3,pz,px] = 0
            elif ground < y-2 and (not stilts or i==2):
                w.blocks[ground+1:y-1,pz,px] = w.code(FRAME if stilts else STONE)
            w.set(px,y-1,pz,'minecraft:spruce_planks' if stilts else STONE)
            if i == 1:
                put(u,0,front+i,f'minecraft:stone_brick_stairs[facing={DIRECTIONS[(q+2)%4]},half=bottom,shape=straight,waterlogged=false]')
    for v,part in ((back+1,'head'),(back+2,'foot')):
        put(left+1,1,v,f'minecraft:white_bed[facing={DIRECTIONS[(q+2)%4]},part={part},occupied=false]')
    put(right-1,1,front-1,'minecraft:crafting_table' if style else 'minecraft:barrel')
    put(right-1,1,front-2,'minecraft:spruce_slab[type=top]')
    home = f'ward_{index:03}'
    bed = list(point(left+1,1,back+2))
    stand = list(point(left+2,1,back+2))
    w.city['life']['places'].append(dict(id=home+'_rest',kind='rest',building_id=home,
                                         pos=stand,block_pos=bed,block='minecraft:white_bed',capacity=1))
    name = {'store':'仓房','stilt':'吊脚楼','forge':'炉坊','inn':'客舍'}.get(kind,'坊屋')
    w.city['buildings'].append(dict(id=home,role='house',name=name,floors=levels,
        bounds={'min':[a,y,b],'max':[A-1,y+levels*4,B-1]},entrance=list(point(0,1,front)),facing=DIRECTIONS[q]))


def stalls(w, shops, counters, reserved):
    """全街铺面照原稿落位，只有货单列出的铺子才绑定柜身、陈列和摊主站位。"""
    city = w.city
    city.update(market=[], street_signs=[])
    missing = counters.keys() - {shop[0] for shop in shops}
    if missing:
        raise ValueError(('货单对应的铺面不存在', city['region_id'], missing))
    targets = {}
    number = 0
    for title, facade, cx, y, cz, q, width, model in shops:
        dx,dz = STEPS[q]

        def point(side,front):
            return floor(cx+side*dz+front*dx),floor(cz-side*dx+front*dz)

        x,z = point(0,.55)
        buyer = [x+dx,y,z+dz]
        deep = model not in ('shed','cloth')
        a,b = point(-width/2+.1,-7.9 if deep else -4.2)
        A,B = point(width/2-.1,.55)
        bounds = [min(a,A),min(b,B),max(a,A)+1,max(b,B)+1]
        for u in range(bounds[0],bounds[2]):
            for v in range(bounds[1],bounds[3]):
                if reserved[v,u]:
                    continue
                if y-1 < w.ground[v,u]:
                    w.ground[v,u] = y-1
                    w.blocks[y:y+4,v,u] = 0
                # 栈桥木桩托住铺面，伸上来的系缆桩头不能代替交易柜身。
                if w.states[w.blocks[y,v,u]] == 'minecraft:jungle_log[axis=y]':
                    w.blocks[y,v,u] = 0
                if not w.blocks[y-1,v,u] or w.states[w.blocks[y-1,v,u]] == WATER:
                    w.set(u,y-1,v,'minecraft:spruce_planks')
                if deep and y-1 > w.ground[v,u]+1 and (u in (a,A) and v in (b,B)):
                    w.blocks[w.ground[v,u]+1:y-1,v,u] = w.code(FRAME)
        for u,v in ((x,z),(x+dx,z+dz)):
            if not w.blocks[y-1,v,u] or w.states[w.blocks[y-1,v,u]] == WATER:
                w.set(u,y-1,v,'minecraft:spruce_planks')
            if w.blocks[y:y+2,v,u].any() or y <= w.ground[v,u]:
                raise ValueError(('街铺柜身或顾客站位受阻',title,u,y,v))
        u,v = point(0,1.6)
        city['street_signs'].append(dict(name=title,position=[u,y+(4 if deep else 3),v]))
        row = dict(id=counters.get(title, facade), name=title, position=buyer, facing=DIRECTIONS[q], bounds=bounds)
        city['market'].append(row)
        if title not in counters:
            continue
        number += 1
        row['counter'] = [x,y,z]
        for side in range(-width//2+2,width//2):
            for offset in (-.38,.08,.55):
                u,v = point(side,offset)
                for h in (y,y+1):
                    old = targets.setdefault((u,h,v), number)
                    if old != number:
                        raise ValueError(('柜面重叠',title,old))
        city['life']['places'].append(dict(id=f'street_{number:02}',kind='market',building_id=f'street_{number:02}',
            pos=buyer,block_pos=[x,y,z],block='yuanxian:capital_street_'+city['region_id'],capacity=1))
    return targets


def door_flight(w, points, stilts):
    access.join_step(w,points,timber=stilts)
    for i,(x,y,z) in enumerate(points[:-1]):
        state = 'minecraft:spruce_planks' if stilts else PAVE
        for u,h,v in points[max(i-1,0):i+2]:
            if h < y:
                state = access.stair((x-u,z-v),timber=stilts)
        # 双扇门外已有承托，首级只替换踏面，不拆掉门台下的桩柱。
        if i == 0:
            if points[1][1] < y:
                w.set(x,y-1,z,state)
        else:
            access.surface(w,x,y-1,z,state,bridge=stilts,pier=i%access.DESIGN['pier_interval']==1)
        w.walkways[x,z] = y
    gx,gy,gz = points[-1]
    w.walkways[gx,gz] = gy


def door_paths(w, data, reserved):
    """坡屋用短阶接巷，吊脚楼的步桥在水中单独立桩。首尾点分别是门前平台和既有道路。"""
    for home,path in data['door_paths'].items():
        cx,cz,y,q,width,depth,_,_,stilts,_ = data['houses'][int(home)]
        dx,dz = STEPS[q]
        a,h,b = path[0]
        if h!=y or (a-cx)*dx + (b-cz)*dz != (depth-1)//2+2 or (a-cx)*dz-(b-cz)*dx not in (-1,0):
            raise ValueError(('接巷未从门前平台出发', home))
        # 两端算进通道，尤其是走下最后一级时，低侧的第三格不能被雨棚占据。
        gy = path[-1][1]
        plan = [(u,v) for u,_,v in path]
        heights = access.grades(plan,w.ground,h-1,gy-1)
        points = [[u,level+1,v] for (u,v),level in zip(plan,heights)]
        if any(reserved[z,x] for x,_,z in points[1:-1]):
            raise ValueError(('接巷穿过已占地块',home))
        w.city['access_paths'].append(dict(building_id=f'ward_{int(home):03}',points=points,length=len(path)-1))
        door_flight(w,points,stilts)
        # 正对门的直梯沿另一扇门接第二列。转弯巷和侧接街口仍用原图中的窄路。
        if any((x,z)!=(a+i*dx,b+i*dz) for i,(x,z) in enumerate(plan)):
            continue
        side = 1 if (a-cx)*dz-(b-cz)*dx == -1 else -1
        other = [(x+side*dz,y,z-side*dx) for x,y,z in points]
        if any(not (0<=x<w.w and 0<=z<w.d) or reserved[z,x] or (x,z) in w.walkways
               or w.blocks[max(y,int(w.ground[z,x])+1):y+3,z,x].any() for x,y,z in other[1:-1]):
            continue
        x,y,z = other[-1]
        if 0<=x<w.w and 0<=z<w.d and w.ground[z,x]==y-1 and not w.blocks[y:y+2,z,x].any():
            door_flight(w,other,stilts)


def landmark_streets(w, cfg, reserved, region):
    """在现有整城路面与雕塑前台之间补街。市集陈设、原生房屋和高出地面的构件仍占原格。"""
    rows = [route(*spec) for spec in cfg.get('landmark_streets',())]
    if not rows:
        return
    z,x = np.indices(w.ground.shape)
    free = ~reserved & (w.blocks[w.ground+1,z,x]==0) & (w.blocks[w.ground+2,z,x]==0)
    free &= ~access.market_obstacles(w,w.ground,inputs(region)[1])
    for x,z in w.walkways:
        free[z,x] = False
    profile = streets.road_surfaces.settings()['profiles'][region]
    deck,_ = streets.pave_streets(w,rows,free,(),None,profile)
    streets.finish_streets(w,deck,profile)
    w.route_rows.extend(rows)


def build(w, data, out, cfg, models):
    city = w.city
    region = city['region_id']
    w.walkways = {}
    reserved = np.zeros((w.d,w.w),bool)
    for key,x,z,y,q in data['sites']:
        a,b,A,B = data['old'][key]['box']
        d,width = (A-a,B-b) if q%2 else (B-b,A-a)
        reserved[z:z+d,x:x+width] = True
    plot, = city['player_housing']
    a,b,A,B = plot['bounds']
    level = plot['floor_y']-1
    w.ground[b:B,a:A] = level
    w.blocks[:,b:B,a:A] = 0
    w.blocks[level,b:B,a:A] = w.code('minecraft:grass_block')
    for route in w.route_rows:
        for x,_,z in route['points']:
            reserved[z,x] = True
    stairways(w,reserved)
    for index,row in enumerate(data['houses']):
        add_house(w,index,row,reserved)
    door_paths(w,data,reserved)
    landmark_streets(w,cfg,reserved,region)
    city['coverage'].update(buildings=len(city['buildings']),houses=sum(b['role']=='house' for b in city['buildings']))
    targets = stalls(w,data['market'],data['counters'],reserved)
    with np.load(inputs(region)[1], allow_pickle=False) as source:
        field = {key:source[key] for key in ('details','pixels','flags','materials','actors')}
        if 'slants' in source:
            field['slants'] = source['slants']
    masonry.gate_bricks(field, data, cfg, models)
    install(w, field, targets, out)


def stairways(w, reserved):
    """高侧铺一级半格踏步。斜街按该段的主要行进方向铺满路幅，桥仍保留木踏板。"""
    stairs = {}
    for road in w.route_rows:
        points = road['points']
        for i,(a,b) in enumerate(zip(points,points[1:])):
            if a[1] == b[1]:
                continue
            (lx,_,lz),(x,y,z) = (a,b) if a[1]<b[1] else (b,a)
            dx,dz = x-lx,z-lz
            if dx and dz:
                start,end = points[max(0,i-3)],points[min(len(points)-1,i+4)]
                if abs(end[0]-start[0]) > abs(end[2]-start[2]):
                    dz = 0
                else:
                    dx = 0
            facing = DIRECTIONS[STEPS.index((dx,dz))]
            radius = road['width']//2
            for side in range(-radius,radius+1):
                u,v = x+dz*side,z-dx*side
                if not (0 <= u < w.w and 0 <= v < w.d and 0 <= u-dx < w.w and 0 <= v-dz < w.d):
                    continue
                if reserved[v,u] and side:
                    continue
                if not w.blocks[y,v,u] or w.blocks[y+1:y+3,v,u].any():
                    continue
                if w.blocks[y,v-dz,u-dx] or not w.blocks[y-1,v-dz,u-dx]:
                    continue
                material = w.states[w.blocks[y,v,u]]
                block = 'minecraft:spruce_stairs' if material=='minecraft:spruce_planks' else 'yuanxian:road_grey_flagstone_stairs'
                stairs[u,y,v] = f'{block}[facing={facing},half=bottom,shape=straight,waterlogged=false]'
    for pos,state in stairs.items():
        w.set(*pos,state)
