"""八类材料重画样子：上为当前贴图，下为重画。32 像素，最小笔触 2 像素。
用法：python3 classes.py <yuanxian/textures/block 目录> <输出.png>"""
import sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont
A=Path(sys.argv[1]); OUT=Path(sys.argv[2]); N=32
load=lambda p:np.asarray(Image.open(A/(p+'.png')).convert('RGB'),float)
def col(a): return a.reshape(-1,3).mean(0)
def shade(base,d): return np.uint8(np.clip(base+d[...,None]*np.where(d[...,None]>0,[1.04,1,.93],[.97,.97,.95]),0,255))
def up(a,k): return np.kron(a,np.ones((k,k)))
def field(rng,k,lo=-2,hi=3): return up(rng.integers(lo,hi,(N//k,N//k)).astype(float),k)
def smooth(rng,k):
    """可无缝平铺的低频起伏，量化到 2 像素格。"""
    g=rng.normal(size=(k,k)); y,x=np.mgrid[:16,:16]/16*k; i,j=y.astype(int),x.astype(int); a,b=y-i,x-j; a,b=a*a*(3-2*a),b*b*(3-2*b)
    f=lambda p,q:g[(i+p)%k,(j+q)%k]; return up((f(0,0)*(1-a)*(1-b)+f(1,0)*a*(1-b)+f(0,1)*(1-a)*b+f(1,1)*a*b),2)
def stone(base,seed,rows=2,cols=1,shift=True,joint=30,edge=20,face=5):
    rng=np.random.default_rng(seed); d=field(rng,2)*.6*face+field(rng,4)*.45*face; h,w=N//rows,N//cols
    for y in range(N):
        for x in range(N):
            c=y//h; b=y%h; X=(x+(w//2 if shift and c%2 else 0))%N; a=X%w; d[y,x]+=((c*5+X//w*3+seed)%3-1)*4
            if b>=h-2 or a>=w-2: d[y,x]=-joint-(3 if (x//2+y//2)%3==0 else 0)
            elif b<2 or a<2: d[y,x]=edge+d[y,x]*.35
            elif b>=h-4 or a>=w-4: d[y,x]=-edge*.62+d[y,x]*.5
    return shade(base,d)
def put(d,y,x,h,w,v):
    d[np.ix_([(y+i)%N for i in range(h)],[(x+i)%N for i in range(w)])]=v
def inner(rng,h,w):
    """笔触整块落在格内，随机换图时不会在方块边界切断。"""
    return int(rng.integers(1,(N-h)//2))*2,int(rng.integers(1,(N-w)//2))*2
def earth(base,seed):
    rng=np.random.default_rng(seed); d=field(rng,2)*2.6+field(rng,4,-1,2)*2.2
    for _ in range(4):
        w=int(rng.integers(3,7))*2; y,x=inner(rng,6,w); put(d,y,x,2,w,-15); put(d,y+2,x+2,2,w-4,9)
    for _ in range(3):
        y,x=inner(rng,6,6); put(d,y,x,2,4,17); put(d,y+2,x,2,4,6); put(d,y+4,x,2,4,-17)
    return shade(base,d)
def snow(base,seed):
    rng=np.random.default_rng(seed); d=field(rng,2,-1,2)*2+field(rng,4,-1,1)*2.4
    for _ in range(3):
        w=int(rng.integers(4,9))*2; y,x=inner(rng,6,w); put(d,y,x,2,w,8); put(d,y+2,x+2,2,w-2,-9); put(d,y+4,x+6,2,max(2,w-10),-5)
    return np.uint8(np.clip(base-5+d[...,None]*np.where(d[...,None]>0,[1,1,1],[1.25,1,.55]),0,255))
def plaster(base,seed):
    rng=np.random.default_rng(seed); d=field(rng,2,-1,2)*1.5+field(rng,4,-1,2)*1.2
    for _ in range(2):
        w=int(rng.integers(2,5))*2; y,x=inner(rng,4,w); put(d,y,x,2,w,-6); put(d,y+2,x,2,w,4)
    return shade(base,d)
def paving(base,seed,joint=24,edge=11,face=4):
    """长短两种石板错缝，凿边比墙石浅，踩上去是平地。"""
    rng=np.random.default_rng(seed); d=field(rng,2)*.6*face+field(rng,4)*.45*face
    for y,x,w in ((0,0,20),(0,20,12),(16,12,20),(16,32,12)):
        X=np.arange(x,x+w)%N; Y=np.arange(y,y+16); t=(int(rng.integers(-1,2)))*5; d[np.ix_(Y,X)]+=t
        d[np.ix_(Y[:2],X)]=edge+t; d[np.ix_(Y,X[:2])]=edge+t; d[np.ix_(Y[-4:-2],X)]-=edge*.5
        d[np.ix_(Y[-2:],X)]=-joint; d[np.ix_(Y,X[-2:])]=-joint
    return shade(base,d)
def planks(base,seed,n=4,seam=26,edge=10):
    rng=np.random.default_rng(seed); w=N//n; d=np.zeros((N,N))
    for p in range(n):
        s=p*w; d[:,s:s+w]=np.repeat(np.array([6,-3,2,-5])[rng.permutation(4)],2)*.9+(p*7)%3*5-5
        for _ in range(3): L=int(rng.integers(3,7))*2; y=int(rng.integers(0,(N-L)//2+1))*2; x=s+2+int(rng.integers(0,2))*2; d[y:y+L,x:x+2]-=8
        d[:,s:s+2]+=edge; d[:,s+w-2:s+w]=-seam
    s=(seed%n)*w; e=8+int(rng.integers(0,8))*2; d[e:e+2,s:s+w-2]=-seam*.8; d[e+2:e+4,s:s+w-2]+=9
    return shade(base,d)
def tiles(base,seed):
    """筒瓦鼓起、板瓦凹下，两种瓦口错开半层。"""
    rng=np.random.default_rng(seed); d=field(rng,2,-1,2)*2.4
    for s in (0,16):
        d[:,s:s+16]+=np.repeat([-3,13,21,11,-6,-24,-19,-24],2)
        for y in (0,16): d[y:y+2,s:s+10]+=9; d[y+14:y+16,s:s+10]-=19; d[y+6:y+8,s+10:s+16]-=9; d[y+8:y+10,s+10:s+16]+=10
    return shade(base,d)
rows=[
 ('土坡、砂地','lord_manors/manor_ximo_earth',earth,{}),('雪地','lord_manors/manor_beiyuan_snow',snow,{}),
 ('街面长板','lord_manors/manor_town_grey_flagstone',paving,{}),('街面小方石','lord_manors/manor_town_wet_setts',stone,dict(rows=4,cols=2,joint=21,edge=10,face=4)),
 ('石基、台基','lord_manors/manor_ximo_stone',stone,{}),('抹灰墙','lord_manors/manor_town_warm_plaster',plaster,{}),
 ('木楼板','lord_manors/manor_moyu_wood_floor',planks,{}),('瓦面','lord_manors/manor_ximo_roof',tiles,{}),
]
if __name__=='__main__':
    F=ImageFont.truetype('/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc',22); px=64; nx,ny=6,4; W,H=nx*px,ny*px; pad=12
    sheet=Image.new('RGB',(4*(W+pad)+pad,2*(2*H+64)+0),(24,25,27)); dr=ImageDraw.Draw(sheet); rnd=np.random.default_rng(4)
    def wall(ts):
        im=Image.new('RGB',(W,H))
        for j in range(ny):
            for i in range(nx): im.paste(Image.fromarray(np.uint8(ts[rnd.integers(len(ts))])).resize((px,px),Image.BOX if len(ts[0])>px else Image.NEAREST),(i*px,j*px))
        return im
    for k,(name,ref,fn,kw) in enumerate(rows):
        old=load(ref); old=old[:old.shape[1]]; new=[fn(col(old),s,**kw) for s in ((7,8,9,10) if fn in(earth,snow,plaster) else (7,8,9))]
        x=pad+(k%4)*(W+pad); y=(k//4)*(2*H+64); dr.text((x,y+8),name+'：上现状，下重画',font=F,fill=(236,232,222))
        sheet.paste(wall([old]),(x,y+40)); sheet.paste(wall(new),(x,y+44+H))
        L=np.asarray(Image.fromarray(new[0]).resize((16,16),Image.BOX),float)@[.299,.587,.114]; print(name,'重画明暗差 %.1f%%'%(100*L.std()/L.mean()))
    sheet.save(OUT); print(sheet.size)
