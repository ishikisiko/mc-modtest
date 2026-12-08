"""先铺连续主街与索桥，再把建筑门外的最后几格接回公共路网。"""
from collections import deque
import heapq
import math
import numpy as np
from .terrain import PAVE,FRAME,WARM
from . import frontage

def surface(w,x,y,z,material):
    if w.ground[z,x]>y:w.ground[z,x]=y
    w.blocks[y,z,x]=w.code(material)
    w.blocks[y+1:min(w.h,y+4),z,x]=0

def connect(w,cfg,moves,plots,region):
    private=np.zeros((w.d,w.w),bool)
    for a,b,A,B in plots:private[b:B,a:A]=True
    deck=np.full(private.shape,-1,np.int16)
    def available(x,z):return 0<=x<w.w and 0<=z<w.d and not private[z,x]
    def route(start,goal):
        q=[(0,0,start)];seen={start:0};via={}
        while q:
            _,cost,u=heapq.heappop(q)
            if seen[u]!=cost:continue
            if u==goal:
                path=[u]
                while path[-1]!=start:path.append(via[path[-1]])
                return path[::-1]
            for dx,dz in ((0,1),(1,0),(-1,0),(0,-1)):
                v=u[0]+dx,u[1]+dz
                if not available(*v):continue
                new=cost+1+.10*min(8,abs(int(w.ground[u[1],u[0]])-int(w.ground[v[1],v[0]])))
                if new>=seen.get(v,1e10):continue
                seen[v]=new;via[v]=u;heapq.heappush(q,(new+abs(v[0]-goal[0])+abs(v[1]-goal[1]),new,v))
        raise ValueError(('街巷无法绕过地块',region,start,goal))
    approach=cfg.get('manor_frontage')
    for r in w.route_rows:
        if approach and r['id']==approach['road']:continue
        kept=[(x,y,z) for x,y,z in r['points'] if available(x,z)]
        if not kept:continue
        joined=[kept[0]]
        for x,y,z in kept[1:]:
            px,py,pz=joined[-1]
            if max(abs(x-px),abs(z-pz))<=1:joined.append((x,y,z));continue
            path=route((px,pz),(x,z))
            joined.extend((u,round(py+(y-py)*i/max(1,len(path)-1)),v) for i,(u,v) in enumerate(path) if i)
        # 先约束前后坡度，再在共享路口沿用先铺设的高度。
        grades=[p[1] for p in joined]
        for i in range(1,len(grades)):grades[i]=min(grades[i],grades[i-1]+1)
        for i in range(len(grades)-2,-1,-1):grades[i]=min(grades[i],grades[i+1]+1)
        # 一条道路的所有标高先由轴线确定。自身的路肩不能变成下一格的高程源。
        # 跨越另一条路的桥面也保留独立高度，只有落在同层的交会处才共用地坪。
        prior=deck.copy();stripe={}
        for i,(x,_,z) in enumerate(joined):
            y=grades[i]
            if prior[z,x]>=0 and abs(int(prior[z,x])-y)<=1:y=int(prior[z,x])
            if i:y=max(joined[i-1][1]-1,min(joined[i-1][1]+1,y))
            joined[i]=(x,y,z)
            for dz in range(-r['width']//2+1,r['width']//2+1):
                for dx in range(-r['width']//2+1,r['width']//2+1):
                    u,v=x+dx,z+dz
                    if not available(u,v):continue
                    distance=dx*dx+dz*dz
                    if (u,v) not in stripe or distance<stripe[u,v][0]:stripe[u,v]=distance,y
        for (x,z),(_,y) in stripe.items():
            if prior[z,x]>=0 and abs(int(prior[z,x])-y)<=1:continue
            gap=y-int(w.ground[z,x]);material='minecraft:spruce_planks' if gap>4 else (WARM if region=='donghuang' else PAVE)
            surface(w,x,y,z,material);deck[z,x]=y
            if 1<gap<5:w.blocks[int(w.ground[z,x])+1:y,z,x]=w.code(PAVE)
            elif gap>=5 and x%8==0 and z%6==0:w.blocks[int(w.ground[z,x])+1:y,z,x]=w.code(FRAME)
        r['points']=[list(p)for p in joined]
    if approach:frontage.build(w,approach,deck,private)
    # 从每个建筑的原入口向外寻找公共地块边沿。宅田与商院也共用这个入口。
    buildings={b['id']:b for b in w.city['buildings']}
    candidates=[(b['entrance'],b.get('facing','south'),b['bounds']) for b in buildings.values() if b.get('entrance')]
    for v in [*w.city['npc_housing'],*w.city['player_housing'],w.city['qianji'],w.city['tianheng'],*w.city.get('market',[])]:
        point=v.get('outside',v.get('entry',v.get('position')))
        if point:candidates.append((point,v.get('facing','south'),v.get('bounds')))
    zs,xs=np.where(deck>=0)
    for point,face,box in candidates:
        x,y,z=point; dx,dz={'east':(1,0),'west':(-1,0),'south':(0,1),'north':(0,-1)}.get(face,(0,1))
        if not available(x,z) and box:
            if isinstance(box,dict):a,b,A,B=box['min'][0],box['min'][2],box['max'][0]+1,box['max'][2]+1
            else:a,b,A,B=box
            if dx:x=A if dx>0 else a-1;z=max(b,min(B-1,z))
            if dz:z=B if dz>0 else b-1;x=max(a,min(A-1,x))
        if not available(x,z):continue
        k=np.argmin((xs-x)**2+(zs-z)**2+2*(deck[zs,xs]-y+1)**2)
        gx,gz=int(xs[k]),int(zs[k]);path=route((x,z),(gx,gz));target=int(deck[gz,gx]);origin=y-1
        for i,(u,v) in enumerate(path):
            if deck[v,u]>=0:break
            h=round(origin+(target-origin)*i/max(1,len(path)-1))
            surface(w,u,h,v,PAVE);deck[v,u]=h
    w.street=deck
