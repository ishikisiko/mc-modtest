"""将折街的铺面与马栏落在东荒正式街路，产出逐格结构及出生记录。"""
from collections import deque
import io
import json
import statistics

import json_to_nbt as nbt
from .manor_relayout import ROOT, read, AIR

FRAME = 'yuanxian:manor_town_chestnut_frame'
PLASTER = 'yuanxian:manor_town_warm_plaster'
FLOOR = 'yuanxian:manor_town_warm_setts'
ROOF = 'yuanxian:manor_donghuang_roof'
STONE = 'yuanxian:manor_town_grey_ashlar'
CATALOG = 'src/main/resources/data/yuanxian/market/catalog.json'
STABLE = 'blueprints/province_capitals/market/stable.json'


def add_market(planner):
    p = planner
    layout = read(p.spec['sources']['market'])
    catalogue = read(CATALOG)
    if set(catalogue['shops']) != set(layout['shops']):
        raise ValueError("每家街市柜台都须有且只有一个铺址")
    protected = p.core | set(p.building_columns) | set(p.private_owner) | p.housing_waystones
    road = {(x,z) for (x,z), owners in p.road_owners.items() if layout['street'] in owners}
    touched, anchors, signs, horses = set(), [], {}, []
    square_id = layout['stable']['public_square']
    square_plot = next(g for g in p.layout['gardens'] if g['id'] == square_id)
    square = square_plot['box']

    def plot(key, origin, size, permit_plaza=False):
        x,z = origin
        w,d = size
        cells = {(i,j) for i in range(x,x+w) for j in range(z,z+d)}
        if cells & (protected | set(p.road_field) | touched):
            clash = sorted(cells & (protected | set(p.road_field) | touched))
            raise ValueError(f'折街 {key} 侵入已占地格 {clash[:10]}')
        if cells & p.public_garden_columns and (not permit_plaza or
                any(not (square[0] <= i < square[2] and square[1] <= j < square[3])
                    for i,j in cells & p.public_garden_columns)):
            raise ValueError(f'折街 {key} 侵占公共庭院')
        heights = [p.ground(i,j) for i,j in cells]
        y = square_plot['y']-1 if permit_plaza else statistics.median_low(heights)
        if max(abs(h-y) for h in heights) > 1 or any(p.is_wet(i,j) for i,j in cells):
            raise ValueError(f'折街 {key} 地面或水位不满足铺址')
        for i,j in sorted(cells):
            ground = p.ground(i,j)
            if ground > y:
                p.set((i,ground,j),AIR,key,'clearance')
            for yy in range(y+1,y+4):
                if not p.clear((i,yy,j),1):
                    record = p.model.construction.record_at((i,yy,j))
                    if permit_plaza and record and record[1:] == (square_id,'garden_wall'):
                        p.set((i,yy,j),AIR,key,'clearance')
                        continue
                    raise ValueError(f'折街 {key} 会覆盖既有地物 {(i,yy,j)}')
            p.set_ground(i,j,y)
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
    y = plot('stable',(x,z),(w,depth),True)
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
    anchors.append({'id':'stable','name':'折街马厩','position':[x+w//2,y,z+depth]})
    # A street-facing plaque hangs on a pier beside the pen gate.
    p.set((x+7,y+1,z+depth-1), FRAME,'stable')
    sign((x+7,y+1,z+depth),'south','折街马厩','stable')

    for key, shop in layout['shops'].items():
        x,z = shop['origin']
        w,d = shop['size']
        y = plot(key,(x,z),(w,d),shop.get('public_square',False))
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
        anchors.append({'id':key,'name':catalogue['shops'][key]['name'],'position':list(xyz(mid,0,0))})

    # Check pavement-to-counter paths after the last shop has been built.
    for site in anchors:
        start=tuple(site['position'])
        queue=deque([(start,0)])
        visited={start}
        while queue:
            (x,y,z),distance=queue.popleft()
            if (x,z) in road:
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
