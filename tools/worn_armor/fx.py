"""动效作者层。坐标与穿戴模型相同：骨骼局部像素，Y 向下，Z 负为正面。
  phase  亮纹流动：贴图按 8 个相位分层，逐层点亮，看起来就是光沿花纹走
  glow   指定部件按周期提亮
  move   部件运动：sway 摆动、bob 漂浮、spin 转动、grow 伸缩
  emit   飘散物：由时间直接算出位置的像素小图，不生成世界粒子
炼气到金丹只留很淡的一层，元婴和化神才有明显动效。"""
import numpy as np, math, zlib
from .kit import R
def lum(c,ramps,lo=3,hi=6):
    m=np.zeros((c.h,c.w),bool)
    for r in ramps:
        for q in R[r][lo:hi+1]: m|=(np.abs(c.a[...,:3].astype(int)-np.clip(q,0,255).astype(np.uint8).astype(int)).sum(2)==0)
    return m&(c.a[...,3]>0)
def phase(b,ramps,fn,lo=3,hi=6,faces=('front','back','left','right')):
    """给一个盒子的指定色阶像素写相位；fn(x,y,c,f) 返回以圈为单位的相位。"""
    q=b['paint']
    def paint(c,f):
        q(c,f)
        if f in faces:
            m=lum(c,ramps,lo,hi)
            for y,x in zip(*np.nonzero(m)): c.p[y,x]=int(math.floor((fn(int(x),int(y),c,f)%1)*8))%8
    paint.thin=getattr(q,'thin',False); b['paint']=paint
def jit(x,y,k=1): return ((zlib.crc32(bytes((x&255,y&255,k)))&255)/255-.5)
SPR={ # 8×8 像素小图：(色阶, 图)
'star':('star',["...4....","...4....","..343...","4444444.","..343...","...4....","...4...."]),
'dot':('star',["........","........","...4....","..444...","...4...."]),
'bit':('wu',["........","........","..34....","..33...."]),
'leaf':('ye',["........",".....44.","...4434.","..44343.",".443432.",".34332..","..222...","........"]),
'petal':('hua',["........","..33....",".3443...",".34443..","..34443.","...343..","........"]),
'seal':('jinx',[".444444.",".4....4.",".4.44.4.",".4.4..4.",".4.44.4.",".4..4.4.",".4....4.",".444444."]),
'flame':('jr',["...4....","...44...","..444...","..4x43..",".44xx43.",".4xxx43.","..3xx3..","...33..."]),
'sui':('sui',["........","...44...","..4433..",".44333..","..3322..","...2...."]),
'qi':('qingl',["........","...4....","...43...","...4...."]),
'rain':('cel',["...4....","...4....","...3....","..343...","..333..."]),
'ember':('xia',["........","...4....","..443...","...3...."]),
'cloud':('qing',["........","...44...","..4443..",".44433..","........"]),
'dusk':('xing',["........","...4....","..433...","...3...."]),
'plume':('gold',[".....4..","....44..","...443..","..4433..","..433...",".33.....",".3......"]),
'frost':('ice',["...4....",".4.4.4..","..444...","4443444.","..444...",".4.4.4..","...4...."]),
'bolt':('bolt',["....44..","...44...","..444...","....44..","...44...","..44....","..4....."])}
def sprites():
    im=np.zeros((8,8*len(SPR),4),np.uint8)
    for n,(tone,rows) in enumerate(SPR.values()):
        for y,r in enumerate(rows):
            for x,c in enumerate(r):
                if c=='.': continue
                ramp,v=('xi',5) if c=='x' else (tone,{'4':5,'3':4,'2':2}[c]); im[y,n*8+x,:3]=np.clip(R[ramp][v],0,255); im[y,n*8+x,3]=255
    return im
IDX={k:i for i,k in enumerate(SPR)}
def emit(kind,n,area,vel,life,size=1,alpha=1,wob=(0,0),rot=0,walk=0,fade=.25,slot='chest',bone='body',every=None):
    """n 颗小图轮流出现；every 大于 life 时，两次之间留出空档。"""
    return dict(s=IDX[kind],n=n,a=area,v=vel,life=life,every=every or life,size=size,alpha=alpha,wob=wob,rot=rot,walk=walk,fade=fade,slot=slot,bone=bone)
def glow(ids,period,mx=.8,mn=0,ph=0,pw=2): return dict(t=ids if isinstance(ids,list) else [ids],p=period,max=mx,min=mn,ph=ph,pw=pw)
def move(kind,ids,period,pivot=(0,0,0),axis='z',ang=0,lift=(0,0,0),ph=0,walk=0): return dict(k=kind,t=ids if isinstance(ids,list) else [ids],p=period,o=pivot,ax=axis,ang=ang,lift=lift,ph=ph,walk=walk)

def attach(id,m):
    f=dict(phase=None,glow=[],move=[],emit=[]); B=m.boxes
    # —— 炼气：只有几点微光 ——
    if id=='qi_moqing': f['emit']=[emit('qi',3,(-5.4,7,-3.9,-4,10,-3.3),(0,-1.1,0),7,.55,.5,(.2,.15))]
    if id=='qi_tingyu':      # 斗笠檐下落雨
        for sd in(1,-1): f['emit'].append(emit('rain',3,(8.2*sd,-5.5,-4.5,8.8*sd,-4,3),(0,3.6,0),4.2,.55,.6,slot='head'))
    if id=='qi_chixia':
        f['glow']=[glow('brow',6,.3,0,0)]; f['emit']=[emit('ember',4,(-4.6,10,6.2,4.6,14,7.4),(0,-1.9,.1),6,.55,.6,(.5,.2))]
    # —— 筑基 ——
    if id=='zhuji_baiqing_lingyun':
        f['glow']=[glow('brow',6,.35,0,0)]
        for sd,n in((1,4),(-1,3)): f['emit'].append(emit('cloud',n,(8.4*sd,6,-2.6,9.4*sd,9,2.6),(-.05*sd,-1.3,.1),7,.6,.6,(.4,.2)))
    if id=='zhuji_yuheng_yizhuang': f['glow']=[glow('brow',7,.4,.03,0)]; f['emit']=[emit('seal',3,(-1.6,7,3.5,1.6,8.4,3.8),(0,-1.05,.05),7,.5,.5)]
    if id=='zhuji_wuyao_yeque':
        f['glow']=[glow('brow',8,.4,.03,0)]; f['emit']=[emit('dusk',5,(-6,9,4.6,6,14,6.2),(0,-1.4,.1),8,.6,.6,(.6,.14))]
    # —— 金丹 ——
    if id=='jindan_jinwu':
        f['glow']=[glow('mirror',5,.42,.02,0)]
        for sd in(1,-1): f['emit'].append(emit('plume',3,(5.2*sd,2,4.4,7.4*sd,4,5),(.75*sd,-1.7,.05),5,.6,.65,(.3,.2),18*sd))
    if id=='jindan_taiyin':
        f['glow']=[glow('crescent',9,.45,.03,0)]
        for sd in(1,-1): f['emit'].append(emit('frost',3,(8.6*sd,1,-2.4,9.8*sd,4,3),(.05*sd,1.15,.05),8,.55,.65,(.45,.13),25))
    if id=='jindan_zixiao':  # 棱晶先蓄亮，再跳两道短雷
        f['glow']=[glow('crystal',4.8,.7,.05,.22,3),glow('heart',4.8,.5,.0,.12,2)]
        f['emit']=[emit('bolt',2,(-7.6,-4.6,-3.6,-5.4,3.6,-2.9),(0,.6,0),.55,.85,.95,fade=.3,bone='right_arm',every=4.8)]
    # —— 元婴、化神 ——
    if id=='yuanying_xinghe':
        # 星河沿斜带往下流，散星各自明灭
        for b in B:
            if b['mat']=='atlas' and b['slot'] in('chest','legs') and b['name']!='ribbon': phase(b,('star','neb'),lambda x,y,c,f:((x if f in('front','left') else c.w-1-x)*.042+y*.034+.14*jit(x,y)),lo=2)
            if b['name']=='ribbon': phase(b,('star','sha'),lambda x,y,c,f:abs(x-c.w/2)*.02+y*.022+.08*jit(x,y),lo=3)
        f['phase']=dict(p=4.6,min=.10,max=.88,pw=3.2)
        f['glow']=[glow(f'crown_{i}',4.2,.9,.0,i/7,3) for i in range(7)]+[glow('belt_star',4.2,.7,.1,.0,2),glow('shoulder_star',4.2,.8,.0,.4,2)]
        f['move']=[move('sway','ribbon',6.5,(0,-8.6,4.1),'x',3.2,(0,.35,0),walk=2.5)]
        for sd in(1,-1): f['emit'].append(emit('star',4,(8.2*sd,11,3.4,9.4*sd,12.6,4.4),(.5*sd,2.4,.5),4.2,.55,.95,(.55,.5),20)); f['emit'].append(emit('dot',5,(7.8*sd,9.5,3.2,9.6*sd,12.8,4.6),(.3*sd,2.0,.7),3.4,.6,.9,(.5,.6)))
    if id=='yuanying_jiuse':
        nine=[f'n{i}' for i in range(9)]; off={'front':0,'left':3,'back':5,'right':7}
        for b in B:
            if b['slot'] in('chest','legs') and b['mat']!='glow' and not b['name'].startswith('sh_') and b['name']!='strip': phase(b,nine,lambda x,y,c,f:-((x*.45+off[f])/9),lo=2)
            if b['name']=='strip': phase(b,nine,lambda x,y,c,f:y/c.h,lo=2)
        f['phase']=dict(p=3.6,min=.12,max=1.0,pw=2.6)
        f['glow']=[glow(f'fan_{i}',3.6,.75,0,i/9,3.2) for i in range(9)]+[glow('prism',3.6,.55,.05,.95,2)]+[glow(f'sh_{k}',3.6,.55,.0,k/4,2.5) for k in range(4)]
    if id=='yuanying_qingdi':
        for b in B:
            if b['name'].startswith('sleeve'): phase(b,('ye','mu'),lambda x,y,c,f:-y/c.h*1.05+.05*jit(x,y),lo=3)
        f['phase']=dict(p=4.8,min=.0,max=1.0,pw=3.5); f['glow']=[glow('gem',4.8,.85,.1,.0,2)]
        for i,y0 in enumerate((.6,-1.2,-3.0)):
            for sd,n in((1,'l'),(-1,'r')): f['move'].append(move('sway',f'leaf{n}_{y0}',5.2+i*.4,(0,y0,0),'z',1.4+.5*i,ph=i*.18+(.5 if sd<0 else 0),walk=1.6))
        # 只在走动时落叶
        f['emit']=[emit('leaf',11,(-9.5,-3,-2.5,9.5,9,3.5),(0,4.2,0),2.6,.8,1,(1.3,.55),130,walk=1),emit('petal',7,(-8,-6,-1,8,6,3.5),(0,3.6,0),2.9,.6,1,(1.5,.5),-110,walk=1)]
    if id=='huashen_taixu':
        f['glow']=[glow('zi_back',4,.9,.05,0),glow('zi_brow',4,.7,.05,.3),glow('zi_belt',4,.7,.05,.6),glow(['bi']+[f'sui_{i}' for i in range(5)],6,.70,.28,.2)]
        for i,n in enumerate(('sui_0','sui_1','sui_2','sui_3','sui_4','zi_back')): f['move'].append(move('bob',n,5.4+i*.7,None,'z',9 if i%2 else -11,(.55 if i%2 else .25,-.65 if i%3 else .6,.35),i*.23))
        f['move'].append(move('bob','bi',9,None,'z',1.6,(0,.3,0)))
        for sd in(1,-1): f['emit'].append(emit('bit',11,(6.2*sd,5.5,-3,9.6*sd,10.5,3),(.35*sd,-2.6,.35),3.6,.75,.95,(.35,.45),0,fade=.18))
        f['emit']+=[emit('bit',12,(-5.6,17.5,-5.4,5.6,22.5,-4.2),(0,-2.4,-.3),3.8,.7,.95,(.4,.4),0,fade=.18,slot='legs'),emit('bit',12,(-5.8,17.5,4.4,5.8,22.5,5.8),(0,-2.4,.5),3.8,.7,.95,(.4,.4),0,fade=.18,slot='legs'),emit('sui',3,(5.2,-7,4.2,9.4,-3.5,5),(.5,-.7,.1),4,.5,.95,(.3,.3),40)]
    if id=='huashen_xuanji':
        for b in B:
            if b['slot']=='legs' and b['bone'] in('skirt_front','skirt_front_l','skirt_front_r','skirt_back','body'): phase(b,('jinx',),lambda x,y,c,f:y/c.h*.92,lo=2)
            if b['name']=='roundel': phase(b,('jinx','silver','xun'),lambda x,y,c,f:0,lo=2)
        f['phase']=dict(p=5.2,min=.0,max=1.0,pw=4.5); f['glow']=[glow('seal',5.2,.75,.05,.92,3)]
        for i in range(7):
            for z,e in(('f',-10.98),('b',-12.1)): f['move'].append(move('sway',f'liu_{z}_{i}',3.4,(0,e,-6.9 if z=='f' else 6.7),'x',2.4,ph=i*.045+(.25 if z=='b' else 0),walk=6.5))
        for sd in(1,-1): f['emit'].append(emit('seal',3,(12.2*sd,-1.5,-1,12.9*sd,-.5,.6),(0,2.35,0),6.3,.72,.95,(.12,.3),0,fade=.22))
    if id=='huashen_dari':
        C=(0,.1,4.5)
        f['glow']=[glow('core_chest',4.4,.8,.05,0),glow('core_crown',4.4,.8,.05,.35),glow('ring',4.4,.80,.35,.1),glow('ray_big',4.4,.85,.25,.2),glow('ray_small',4.4,.85,.25,.7)]
        f['move']=[move('spin','ring',60,C,'z',-360),move('spin',['ray_big','ray_small'],45,C,'z',360),move('grow','ray_big',4.4,C,ang=.10,ph=.2),move('grow','ray_small',4.4,C,ang=.13,ph=.7)]
        for sd in(1,-1): f['emit'].append(emit('flame',6,(4.8*sd,1.5,4.9,10.5*sd,6,6.2),(.35*sd,-3.6,.3),3.3,.85,.95,(.35,.5),8*sd,fade=.3))
    m.fx=f if any(f.values()) else None
    return m
