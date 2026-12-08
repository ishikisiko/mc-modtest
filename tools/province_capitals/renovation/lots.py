"""在新城坐标中落下完整原生建筑，并同时搬移其设施、生活点与石碑。"""
from copy import deepcopy
import json
import numpy as np
from .terrain import DESIGN,FRAME,PAVE,STONE,WARM,LAMP,public_path
from .volume import Move,FACES
from zipfile import ZipFile

def grade(w,b):
    x,z,X,Z=b
    return int(np.median(w.original_ground[z:Z,x:X]))

def transform_fields(row,m):
    result=deepcopy(row)
    for key,val in list(result.items()):
        if key in ('position','reader','entry','entrance','outside','steward','store_pos','block_pos','pos','origin','board_pos') and isinstance(val,list) and len(val)==3:result[key]=m.point(val)
        elif key=='bounds' and isinstance(val,list) and len(val)==4:result[key]=m.bounds(val)
        elif key=='facing':result[key]=m.facing(val)
        elif key in ('seats','door_positions','street') and isinstance(val,list):result[key]=[m.point(v) for v in val]
        elif key in ('base_y','floor_y') and isinstance(val,int):result[key]=val+m.dy
        elif isinstance(val,dict):result[key]=transform_fields(val,m)
        elif isinstance(val,list) and val and isinstance(val[0],dict):result[key]=[transform_fields(v,m) for v in val]
    return result

def populate(w,cfg,data,region):
    c=w.city;sc,lift=cfg['scale'],cfg['lift']
    original={b['id']:b for b in c['buildings']}
    source={o['id']:o for o in data['plan']['sites']} if region=='donghuang' else data['old']
    moves={};placed=[];homes={h['template']:h for h in c['npc_housing']}
    def bounds(key):
        if key=='tianheng':return c['tianheng']['bounds']
        if key.startswith('market:'):return next(v['bounds'] for v in c['market'] if v['id']==key[7:])
        return source[key]['box']
    def put(key,cx,cz,y,q=0,repeat='',island=False):
        box=bounds(key);wid=box[2]-box[0];dep=box[3]-box[1]
        if q%2:wid,dep=dep,wid
        x,z=round(cx-wid/2),round(cz-dep/2)
        if region=='lingyue':
            # 保留整栋建筑及双格门床。旧预览缩放过的住宅在原台地上就近让出完整占地。
            def fits(dx,dz):
                return all(x+dx+wid+1<=a or A+1<=x+dx or z+dz+dep+1<=b or B+1<=z+dz for a,b,A,B in placed)
            if not fits(0,0):
                dx,dz=min(((i,j)for i in range(-64,65,2) for j in range(-64,65,2) if fits(i,j)),key=lambda v:v[0]**2+v[1]**2)
                x+=dx;z+=dz
        m=Move(box,x,z,round(y)-grade(w,box),q);a,b,A,B=m.bounds(box)
        if island:
            below=w.blocks[:round(y)-2,b:B,a:A].copy();under=w.ground[b:B,a:A].copy()
        w.stamp(m)
        if island:
            w.blocks[:round(y)-2,b:B,a:A]=below;w.ground[b:B,a:A]=under
        moves[repeat or key]=(key,m);placed.append([a,b,A,B])
        return m
    if region=='donghuang':
        for o in data['plan']['sites']:
            key=o['id']
            if key in ('gate','north_gate','landmark'):continue
            box=o['new'];put(key,(box[0]+box[2])/2,(box[1]+box[3])/2,o['y']+lift)
        markets=[]
        for row in c['market']:
            key=row['id'];x,z,q=cfg['market_centres'][key]
            if 'counter'in row:
                px,_,pz=row['position'];u,_,v=row['counter'];face=FACES[(0 if pz<v else 2) if pz!=v else (3 if px<u else 1)]
                q=(FACES.index('west' if x>91 else 'east')-FACES.index(face))%4
            m=put('market:'+key,x,z,7+lift,q)
            new=transform_fields(row,m)
            if 'counter' in row:new['counter']=m.point(row['counter'])
            else:
                for hx,hy,hz,variant,saddle in w.old_horses:
                    u,y,v=m.point([hx-.5,hy,hz-.5]);w.horses.append([u+.5,y,v+.5,variant,saddle])
            markets.append(new)
            pos=new['position'];px,y,pz=pos
            if key!='stable':public_path(w,[px,y-1,pz],[91,7+lift,pz],1)
        c['market']=markets
        # 灯串高过货车，跨街处照亮柜台与溪桥。
        for z in (275,316,331,342):
            for x in (87,96):w.box(x,7+lift,z,1,6,1,FRAME)
            w.box(91.5,12+lift,z,10,1,1,'minecraft:spruce_slab[type=top]')
            for x in (89,93):w.set(x,11+lift,z,LAMP)
        for x in range(88,96):
            for z in range(280,299):
                if data['field']['water'][z,x]:w.set(x,round(7+lift),z,'minecraft:spruce_planks')
    else:
        native=cfg['native_sites'];seen=set()
        for i,(_,x,y,z) in enumerate(data['plan']['sites']):
            if i==40:
                put('player_land',x*sc,z*sc,y+lift);continue
            key=native[i] if i<len(native) else cfg['repeat_houses'][(i-len(native))%len(cfg['repeat_houses'])]
            if key in ('gate','landmark'):continue
            q=cfg['turns'][i] if i<len(native) else (-(i-len(native)))%4
            new=key if key not in seen else key+'_terrace_'+str(i)
            seen.add(key);put(key,x*sc,z*sc,y+lift,q,new,i in (12,13))
        for key,x,z,y,q in cfg['extra_sites']:put(key,x*sc,z*sc,y+lift,q)
    # 各运行时入口从同一变换取得，榜单、石碑、床和柜台与其实际方块同位。
    q=moves['qianji'][1];c['qianji']=transform_fields(c['qianji'],q)
    c['player_economy']['board']=c['qianji']['board']
    c['tianheng']=transform_fields(c['tianheng'],moves['tianheng'][1])
    c['player_housing']=[transform_fields(v,moves['player_land'][1]) for v in c['player_housing']]
    c['waystones']=[transform_fields(v,moves[v['id']][1]) for v in c['waystones']]
    c['npc_housing']=[transform_fields(v,moves[k][1]) for k,v in homes.items()]
    buildings=[];places=[]
    for dest,(src,m) in moves.items():
        building={'manor':'lord_manor'}.get(src,src)
        target=dest if src!=dest else building
        if building in original:
            row=transform_fields(original[building],m);box=original[building]['bounds']
            pp=m.point(box['min']);qq=m.point(box['max'])
            row.update(id=target,bounds={'min':list(map(min,pp,qq)),'max':list(map(max,pp,qq))});buildings.append(row)
        for v in c['life']['places']:
            if v['building_id'] not in {building,'npc_courtyard_'+src}:continue
            row=transform_fields(v,m)
            if dest!=src:row.update(id=v['id']+'_'+dest,building_id=dest)
            places.append(row)
    manor=moves['manor'][1];b=manor.bounds(manor.old);md=c['blueprint']['manor']
    md.update(bounds=[b[0],b[1],b[2]-1,b[3]-1],origin=[b[0],md['origin'][1]+manor.dy,b[1]],rotation_quarters=(md['rotation_quarters']+manor.turn)%4)
    landmark=next(v for v in data['plan']['sites'] if (isinstance(v,dict) and v['id']=='landmark') or (isinstance(v,list) and v[0]=='镇岳玄璧'))
    if region=='donghuang':
        b=landmark['new'];mx,mz=(b[0]+b[2])//2,(b[1]+b[3])//2;y=round(landmark['y'])+lift
    else:_,mx,y,mz=landmark;mx,mz,y=round(mx*sc),round(mz*sc),round(y)+lift
    with ZipFile(DESIGN/'landmarks.zip') as arch:lm=json.loads(arch.read(region+'.plan.json'))
    choices={'bronze':'minecraft:cut_copper','brass':'minecraft:exposed_cut_copper','timber':FRAME,'leaf':'minecraft:azalea_leaves[persistent=true]','stone':STONE,'basalt':'minecraft:polished_basalt','metal':'minecraft:cut_copper','jade':'minecraft:prismarine',
             'glow':'minecraft:sea_lantern','wood':FRAME,'gold':'minecraft:cut_copper'}
    for x,yy,z,n,mid,_ in lm['runs']:
        mat=lm['materials'][mid-1];state=choices.get(mat['tile'],STONE)
        if any(s in mat['key'] for s in ('jade','teal')):state='minecraft:prismarine'
        state={'redrock':'minecraft:red_terracotta','ochre':'minecraft:terracotta','steel':'minecraft:iron_block','silver':'minecraft:iron_block','patina':'minecraft:oxidized_cut_copper','jade2':'minecraft:prismarine_bricks','jade4':'minecraft:dark_prismarine','gold':'minecraft:gold_block','incise':'minecraft:dark_prismarine'}.get(mat['key'],state)
        if any(s in mat['key'] for s in ('glow','light')):state='minecraft:sea_lantern'
        w.blocks[y+1+yy,mz+z,mx+x:mx+x+n]=w.code(state)
    bb=[mx+lm['minimum'][0],mz+lm['minimum'][2],mx+lm['maximum'][0],mz+lm['maximum'][2]]
    c['blueprint']['landmark'].update(bounds=bb,origin=[mx,y+1,mz]);spot=[mx,y+1,bb[3]+2]
    w.set(spot[0],y,spot[2],PAVE)
    places.append(dict(id='landmark_cultivation',kind='cultivate',building_id='main_landmark',pos=spot,block_pos=spot,block='',capacity=3))
    entries=[]
    for e in c['entries']:
        key={'lord_manor':'manor'}.get(e['id'],e['id'])
        if key in moves:entries.append(transform_fields(e,moves[key][1]))
    c.update(buildings=buildings,entries=entries,roads=w.route_rows,access_paths=[],paving=[],districts=[])
    c['life']['places']=places
    gardens=[]
    for dest,(src,m) in moves.items():
        if src in source and source[src].get('type')=='garden':
            a,b,A,B=m.bounds(m.old);gardens.append(dict(id=dest,name=source[src]['name'],access='public',bounds=[a,b,A-1,B-1],y=int(w.ground[b,a])+1))
    c['blueprint']['gardens']=gardens
    c['housing_landscape']['public_courts']=gardens
    c['coverage'].update(houses=sum(b['role']=='house' for b in buildings),buildings=len(buildings))
    return moves,placed
