"""东荒府门坡道，两段石阶在粮道上共用一处水平路口。"""
import math

import numpy as np

STAIRS='yuanxian:road_grey_flagstone_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]'


def scene_flight(plan,route_id):
    manor=next(s['new'] for s in plan['sites'] if s['id']=='manor')
    field=next(s['new'] for s in plan['sites'] if s['id']=='player_land')
    width=next(r['width'] for r in plan['routes'] if r['name']==route_id)
    return (manor[0]+manor[2])//2,manor[3],field[1],width


def flight(low_z,low_y,high_z,high_y):
    """向北上坡，最后一层踏步与北端平台等高。"""
    run=low_z-high_z
    rise=high_y-low_y
    if not 0<=rise<run:
        raise ValueError(('府前坡道缺少踏步或平台长度',low_z,high_z,rise))
    previous=low_y
    for i in range(run+1):
        y=low_y+math.ceil(rise*min(i,run-1)/(run-1)) if rise else low_y
        yield low_z-i,y,y>previous
        previous=y


def build(w,spec,deck,private):
    from .terrain import PAVE,STONE,WARM
    road=next(r for r in w.route_rows if r['id']==spec['road'])
    crossing=next(r for r in w.route_rows if r['id']==spec['crossing'])
    manor=next(b for b in w.city['buildings'] if b['id']=='lord_manor')
    center=manor['entrance'][0]
    parcel=next(p for p in w.city['player_housing'] if p['id']==spec['parcel'])
    side,side_feet,foot=parcel['entry']
    head=manor['bounds']['max'][2]
    half=road['width']//2
    side_half=spec['parcel_path_width']//2
    nearby=[p for p in crossing['points'] if head<p[2]<foot]
    junction=min(nearby,key=lambda p:abs(p[0]-center))[1]
    left=min(side-side_half,center-half)
    right=max(side+side_half,center+half)
    widths=range(-((crossing['width']-1)//2),crossing['width']//2+1)
    # 取粮道实际铺装的格子，包括斜行时伸出的路肩。
    junction_cells={(x+dx,z+dz) for x,_,z in nearby for dx in widths for dz in widths
                    if left<=x+dx<=right}
    high=max(int(w.ground[head,center]),max(np.flatnonzero(w.blocks[:,head,center]),default=-1))
    low=int(w.ground[foot+1,center])
    paving={}
    def strip(x,radius,rows):
        for z,y,step in rows:
            for u in range(x-radius,x+radius+1):
                paving[u,z]=(y,STAIRS if step else PAVE)

    def landing_limits(x,radius):
        zs=[z for u,z in junction_cells if abs(u-x)<=radius]
        return min(zs),max(zs)

    north,south=landing_limits(center,half)
    # 府邸预留地内的第一排铺石与宅田内的地面是接缝标高，不重铺私人地块。
    strip(center,half,flight(foot,low,south,junction))
    strip(center,half,(r for r in flight(north,junction,head,high) if r[0]>head))
    _,side_south=landing_limits(side,side_half)
    strip(side,side_half,flight(foot,side_feet-1,side_south,junction))
    for z in range(north,south+1):
        for x in range(center-half,center+half+1):paving[x,z]=(junction,WARM)
    for x,z in junction_cells:paving[x,z]=(junction,WARM)
    for p in nearby:
        if left<=p[0]<=right:p[1]=junction
    road['points']=[[center,paving[center,z][0],z] for z in range(foot,head,-1)]
    # 旧坡沿斜线整过地；在直阶两侧接回原生红岩或草坡，消掉旧的凸棱。
    shoulder=spec['shoulder_width']
    rocks={w.code('minecraft:terracotta'),w.code('minecraft:orange_terracotta')}
    for x,y,z in road['points']:
        for sign in (-1,1):
            edge=x+sign*(half+shoulder+1)
            edge_y=int(w.ground[z,edge])
            layers=w.blocks[edge_y-3:edge_y+1,z,edge].copy()
            for i in range(1,shoulder+1):
                u=x+sign*(half+i)
                if (u,z) in paving or private[z,u] or deck[z,u]>=0:continue
                target=round(y+(edge_y-y)*i/(shoulder+1))
                old=int(w.ground[z,u])
                w.blocks[min(target,old)-3:max(high+3,old+2),z,u]=0
                w.ground[z,u]=target
                for j,block in enumerate(layers):
                    if block in rocks:w.blocks[target-3+j,z,u]=block
    for (x,z),(y,state) in paving.items():
        if private[z,x]:raise ValueError(('府阶侵入地块',x,z))
        ground=int(w.ground[z,x])
        # 连同早期地表涂层一起清到坡顶，避免在低处重铺后留下高处的薄片。
        w.blocks[y+1:max(high+3,ground+2,y+4),z,x]=0
        w.blocks[min(ground+1,y-1):y,z,x]=w.code(STONE)
        w.ground[z,x]=min(ground,y-1)
        w.set(x,y,z,state)
        deck[z,x]=y
    w.frontage_paving=paving
