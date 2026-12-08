"""灵岳铺面的匾额、临街柜台和可站立的买货位置。"""
import numpy as np
from qianji.runtime_export import sign_payload
from .terrain import FRAME,PAVE

def dress(w,cfg,plan,plots):
    height=w.street;zs,xs=np.where(height>=0)
    blocked=np.zeros(height.shape,bool)
    for a,b,A,B in plots:blocked[b:B,a:A]=True
    stalls=[];signs=[]
    stock={'南关面馆':'noodles','山茶铺':'tea','桂蜜糖画':'candy','锦灯坊':'lamps','松烟纸墨':'paper',
           '驿路粮行':'grain','竹篾杂货':'general','客栈汤面':'noodles','泉边茶楼':'tea','桥脚茶棚':'tea',
           '芝麻酥糖':'candy','本草书铺':'paper','东埠粮仓':'grain','南坊米市':'grain','行旅杂货':'general','竹纸灯摊':'lamps'}
    occupied=set()
    for i,(name,x,y,z,angle) in enumerate(plan['signs']):
        x,z=round(x*cfg['scale']),round(z*cfg['scale'])
        # 取与原招牌最近的临街格；柜内与买家脚点分别占格。
        idx=np.argsort((xs-x)**2+(zs-z)**2,kind='stable')
        found=None
        for j in idx[:400]:
            u,v=int(xs[j]),int(zs[j])
            for dx,dz,face in ((1,0,'west'),(-1,0,'east'),(0,1,'north'),(0,-1,'south')):
                a,b=u+dx,v+dz
                if height[b,a]>=0 or blocked[b,a] or (a,b) in occupied or (u,v) in occupied:continue
                found=(u,v,a,b,face);break
            if found:break
        if not found:raise ValueError(('招牌没有临街位置',name))
        u,v,a,b,face=found;floor=int(height[v,u]);occupied.update(((a,b),(u,v)))
        w.ground[b,a]=min(w.ground[b,a],floor);w.set(a,floor,b,PAVE)
        w.set(a,floor+1,b,('yuanxian:market_trade_'+stock[name]) if name in stock else 'yuanxian:market_counter')
        w.set(a,floor+2,b,FRAME)
        # 挂牌朝顾客一面，下方两格是完整的顾客站位。
        w.set(a,floor+3,b,FRAME)
        w.set(u,floor+3,v,'minecraft:dark_oak_wall_sign[facing='+face+',waterlogged=false]')
        w.entities[u,floor+3,v]={'block':'minecraft:dark_oak_wall_sign','payload':sign_payload(name)}
        signs.append(dict(name=name,position=[u,floor+3,v]))
        if name in stock:stalls.append(dict(id=stock[name],name=name,counter=[a,floor+1,b],position=[u,floor+1,v],bounds=[a,b,a+1,b+1]))
    w.city['market']=stalls;w.city['street_signs']=signs
