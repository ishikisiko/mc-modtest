"""天河飞剑的作者脚本，改造型时手动运行，产物 sword.json 与 sword.png 随仓库提交。
斜面模型和一格 32 像素的手绘规则贴图。坐标单位为 1/16 格，剑尖在 y=0，剑首朝 +y。"""
import json, math
from pathlib import Path
import numpy as np
from PIL import Image
OUT=Path(__file__).parent
W,H=160,192
sheet=np.zeros((H,W,4),np.uint8); faces=[]; used={}
hx=lambda s:[tuple(int(c[i:i+2],16) for i in (0,2,4)) for c in s.split()]
GOLD=hx('33220f 5d3f1a 8a6126 b8883a dcb158 f5d888 fff3c4')
STEEL=hx('2c455e 4d7291 7ba3c1 a6c9df cde4f1 ebf6fc ffffff')
NIGHT=hx('0b1430 142349 1f3a72 2f5ba3 4f8ad2 8fc0f0 e2f3ff')
JADE=hx('0d3f43 17695f 2a9a86 58c9ae a0ecd4 dcfff2 ffffff')
CORD=hx('0d1d26 16323d 234d58 356c75 539298 86bcb9 c0e0d6')
RED=hx('3a0b12 651419 93211f bf3429 df5a3c f58d63 ffc9a0')

def region(name,x,y,w,h): used[name]=(x,y,w,h); return np.mgrid[0:h,0:w][::-1]+.5
def put(name,rgb,mask=None):
    x,y,w,h=used[name]; a=sheet[y:y+h,x:x+w]; m=np.ones((h,w),bool) if mask is None else mask
    a[m,:3]=rgb[m]; a[m,3]=255
def ramp(tone,colors): return np.array(colors,np.uint8)[np.clip(np.round(tone),0,len(colors)-1).astype(int)]
def relief(h,base=3.0,gain=2.6):
    """高度图转浮雕明暗，光从左上来。"""
    p=np.pad(h,1,'edge'); dx=(p[1:-1,2:]-p[1:-1,:-2])/2; dy=(p[2:,1:-1]-p[:-2,1:-1])/2
    return base+gain*(-dx*.62-dy*.9)
def near(px,py,pts):
    d=np.full(px.shape,1e9)
    for (ax,ay),(bx,by) in zip(pts,pts[1:]):
        vx,vy=bx-ax,by-ay; t=np.clip(((px-ax)*vx+(py-ay)*vy)/(vx*vx+vy*vy+1e-9),0,1)
        d=np.minimum(d,np.hypot(px-ax-t*vx,py-ay-t*vy))
    return d
spiral=lambda cx,cy,r,a0,turn,n=26,end=.25:[(cx+math.cos(a0+turn*i/n)*r*(1-(1-end)*i/n),cy+math.sin(a0+turn*i/n)*r*(1-(1-end)*i/n)) for i in range(n+1)]

# ---------------- 剑身
BLADE=92; OFF=18   # 剑柄各件按剑身 74 的位置书写，落盘时整体上移 OFF
STATIONS=[(0,0.0,.0),(2.4,1.25,.4),(6.5,2.45,.8),(12,3.4,1.1),(19,4.0,1.35),(30,4.2,1.5),(48,4.0,1.6),(68,4.15,1.75),(82,4.6,1.9),(BLADE,4.85,2.0)]
half=lambda y:np.interp(y,[s[0] for s in STATIONS],[s[1] for s in STATIONS])
px,py=region('blade',0,0,24,184); X=(px-12)/2; Y=py/2
w=half(Y); ax=abs(X); edge=w-ax
tone=np.where(X<0,3.35,1.95)                                   # 剑脊两侧一明一暗
tone=np.where(ax>w*.66,np.where(X<0,4.9,3.5),tone)              # 刃面
tone+=np.where((ax<.5),np.where(X<0,2.3,-.9),0)                # 剑脊
flow=np.sin(Y*.55+np.sin(Y*.19)*2.2+ax*2.1)                     # 锻纹顺剑身流下
tone+=np.where((ax<w*.64)&(ax>.5),np.where(flow>.66,1.0,np.where(flow<-.74,-.9,0)),0)
tone+=np.interp(Y,[0,10,34,92],[1.5,.55,0,-.35])
rgb=ramp(tone,STEEL)
# 剑身下半嵌一段星河：尖端如云头，外围金线
tipy=46+np.where(ax<2.6,(ax/2.6)**1.5*10,99)
inlay=(Y>tipy)&(ax<2.6); border=(Y>tipy-1.5)&(ax<3.1)&~inlay
river=near(X,Y,[(math.sin(t*.27)*1.4,t) for t in np.arange(48,93,1.)])
n=np.where(river<.45,6,np.where(river<.95,4.6,np.where(river<1.5,3.3,np.where(river<2.2,2.1,1.1))))
n+=np.where((np.sin(Y*1.7+X*3)>.86)&(river<1.6),1,0)
rng=np.random.default_rng(8); stars=(rng.random(X.shape)>.945)&(river>1.3)
n=np.where(stars,rng.choice([4,5,6],X.shape),n)
rgb=np.where(border[...,None],ramp(np.where(X<0,5.2,3.3)-np.where(ax>2.8,.8,0),GOLD),rgb)
rgb=np.where(inlay[...,None],ramp(n,NIGHT),rgb)
# 七星，缀在星河里
for sx,sy in [(-.75,53.75),(1.25,58.25),(-1.25,63.25),(.75,67.75),(-1.25,72.25),(1.25,76.75),(-1.0,80.75)]:
    d=abs(X-sx)+abs(Y-sy); rgb=np.where((d<1.05)[...,None],np.array(GOLD[5]),rgb); rgb=np.where((d<.55)[...,None],np.array(GOLD[6]),rgb)
rgb=np.where((edge<.55)[...,None],np.array((244,252,255)),rgb)
put('blade',rgb)

# ---------------- 剑格：云头两翼朝剑尖卷起
GX=[0,3.2,6,8.6,11,13,14.4]; LO=[70.8,70.7,70.3,69.3,67.9,67.1,68.3]; HI=[79.8,79.1,77.3,75.4,74.1,73.0,70.9]; GZ=[3.2,3.0,2.5,2.1,1.7,1.3,.6]
px,py=region('guard',24,0,70,38); X=(px-35)/2; Y=63+py/2; ax=abs(X)
lo=np.interp(ax,GX,LO); hi=np.interp(ax,GX,HI); rim=np.minimum(np.minimum(Y-lo,hi-Y),14.4-ax)
h=np.clip(rim/1.6,0,1)*1.3
lines=[spiral(11.5,70.5,2.2,2.5,-7.4),[(9.5,71.5),(7.8,73.3),(5.6,74.9),(4.4,76.9)],spiral(6.9,75.0,1.05,-.4,4.9),[(9.3,70.3),(7.0,71.8),(4.7,72.3)]]
g=np.min([near(ax,Y,l) for l in lines],0)
h-=np.clip(1-g/.62,0,1)*1.15
h-=np.where((rim>1.0)&(rim<1.55),.45,0)
tone=relief(h,3.75,3.0)-np.where(g<.42,1.5,0)+np.where((g>.6)&(g<1.1),.45,0)+np.where(Y<(lo+hi)/2,.35,-.25)
put('guard',ramp(tone,GOLD))
# ---------------- 吞口
px,py=region('collar',24,38,26,18); X=(px-13)/2; Y=py/2; ax=abs(X)
h=np.clip(np.minimum(6.2-ax,Y-ax*.42)/1.2,0,1)*1.2
g=np.minimum(near(ax,Y,spiral(2.5,5.4,1.5,-1.2,5.6)),near(ax,Y,[(0,2.3),(1.1,3.9),(0.2,5.6),(.9,7.4)]))
h-=np.clip(1-g/.6,0,1); tone=relief(h,3.85,2.6)-np.where(g<.4,1.3,0); put('collar',ramp(tone,GOLD))
# ---------------- 嵌玉
px,py=region('jade',50,38,18,18); X=(px-9)/9; Y=(py-9)/9; r=np.hypot(X,Y)
tone=3.1-X*1.0-Y*1.7-np.where(r>.78,1.0,0)+np.where(np.hypot(X+.34,Y+.38)<.24,2.6,0)+np.where((np.hypot(X-.30,Y-.42)<.25),1.0,0)
vein=abs(Y-.3*np.sin(X*4+1))<.1; put('jade',ramp(tone-np.where(vein,.6,0),JADE))
# ---------------- 剑柄：交叉缠绳，菱格里露出银钉
px,py=region('grip',94,0,40,52); u=px/5; v=py/5
a=(u+v)%2; b=(u-v)%2; over=((np.floor((u+v)/2)+np.floor((u-v)/2))%2==0)
ta=3.9-abs(a-1)*3.4; tb=3.5-abs(b-1)*3.4; tone=np.where(abs(a-1)<.62,ta,np.where(abs(b-1)<.62,tb,.5)); both=(abs(a-1)<.62)&(abs(b-1)<.62); tone=np.where(both&~over,tb,tone)
tone+=np.where((px%2<1)^(py%2<1),.35,-.2); rgb=ramp(tone,CORD)
gap=~((abs(a-1)<.62)|(abs(b-1)<.62)); rgb=np.where(gap[...,None],np.array(GOLD[4]),rgb); put('grip',rgb)
px,py=region('ring',94,52,40,6); put('ring',ramp(np.array([5.6,4.4,2.2,4.8,3.4,1.5])[py.astype(int)]+np.where(px%5<1,-1.2,0),GOLD))
# ---------------- 剑首
PY=[104.4,105.6,107.4,109.6,111.6,113.0]; PW=[2.5,4.1,5.2,5.0,3.5,1.3]; PZ=[2.1,2.3,2.5,2.3,1.9,1.0]
px,py=region('pommel',68,38,26,24); X=(px-13)/2; Y=104+py/2; ax=abs(X); pw=np.interp(Y,PY,PW); rim=np.minimum(pw-ax,np.minimum(Y-104.4,113.0-Y))
g=np.minimum(near(ax,Y,spiral(3.5,108.5,1.25,2.4,-5.6)),near(ax,Y,[(0,111.9),(1.6,111.4),(2.7,110.4)]))
h=np.clip(rim/1.3,0,1)*1.2-np.clip(1-g/.6,0,1); put('pommel',ramp(relief(h,3.8,2.8)-np.where(g<.4,1.3,0),GOLD))
# ---------------- 侧面、绳结、流苏
px,py=region('side',24,56,64,6); put('side',ramp(3.1-abs(py-3)*.7+np.where((px%8<1),-1,0),GOLD))
px,py=region('knot',134,0,14,14); X=abs(px-7)/2; Y=abs(py-7)/2; q=(px+py)%4; r=(px-py)%4
put('knot',ramp(3.3+np.where(q<1,-1.7,0)+np.where(r<1,-1.3,0)+np.where((q>1.5)&(q<2.6),.9,0),RED))
px,py=region('cord',148,0,4,40); put('cord',ramp(3.2+np.where((py+px)%4<1.5,-1.4,.7),RED))
px,py=region('strand',134,14,12,60); t=py/60; rng=np.random.default_rng(3); col=rng.random(12)*2.2-1.1
put('strand',ramp(3.9-t*1.5+col[px.astype(int)]+np.where((px%3<1),-1.1,0)+np.where(t<.06,1,0),RED))
px,py=region('bead',134,74,12,12); X=(px-6)/6;Y=(py-6)/6; put('bead',ramp(3.2-X*1.1-Y*1.7+np.where(np.hypot(X+.3,Y+.35)<.25,2.2,0),JADE))

# ================ 模型
def uv(name,x,y): a=used[name]; return ((a[0]+min(max(x,.02),a[2]-.02))/W,(a[1]+min(max(y,.02),a[3]-.02))/H)
def face(pts,uvs,glow=0,tint=None): faces.append(dict(p=[[round(float(c),4) for c in p] for p in pts],uv=[[round(c,6) for c in q] for q in uvs],glow=glow,part=part))
part='blade'
for z in (1,-1):
    flat=lambda x,y:uv('blade',12+x*2,y*2)
    for (y0,w0,t0),(y1,w1,t1) in zip(STATIONS,STATIONS[1:]):
        for a,b,ta,tb in ((-1,-.66,0,.62),(-.66,0,.62,1),(0,.66,1,.62),(.66,1,.62,0)):
            P=[(a*w0,y0,z*ta*t0),(b*w0,y0,z*tb*t0),(b*w1,y1,z*tb*t1),(a*w1,y1,z*ta*t1)]; face(P,[flat(p[0],p[1]) for p in P])
# 刃口的一线剑光，向外渐隐
for s in (-1,1):
    for (y0,w0,_),(y1,w1,_) in zip(STATIONS,STATIONS[1:]):
        face([(s*w0,y0,0),(s*(w0+1.1),y0-(.9 if y0<3 else 0),0),(s*(w1+1.1),y1,0),(s*w1,y1,0)],[(0,0)]*4,glow=1)
part='collar'
for z in (1,-1):
    for x0,x1 in ((-5.9,0),(0,5.9)):
        cy=lambda x:64.4+abs(x)*.42; cz=lambda x:z*(2.95-abs(x)*.14); t=lambda x,y:uv('collar',13+x*2,(y-64)*2)
        P=[(x0,cy(x0),cz(x0)),(x1,cy(x1),cz(x1)),(x1,72,cz(x1)),(x0,72,cz(x0))]; face(P,[t(p[0],p[1]) for p in P])
        P=[(x0,cy(x0),cz(x0)),(x1,cy(x1),cz(x1)),(x1*.96,cy(x1)+.2,z*1.0),(x0*.96,cy(x0)+.2,z*1.0)]; face(P,[uv('side',4,1),uv('side',16,1),uv('side',16,5),uv('side',4,5)])
for s in (-1,1): face([(s*5.9,66.9,2.1),(s*5.9,66.9,-2.1),(s*5.9,72,-2.1),(s*5.9,72,2.1)],[uv('side',0,0),uv('side',0,6),uv('side',12,6),uv('side',12,0)])
part='guard'
gt=lambda x,y:uv('guard',35+x*2,(y-63)*2)
for s in (-1,1):
    for i in range(6):
        x0,x1=GX[i]*s,GX[i+1]*s; l0,l1,h0,h1,z0,z1=LO[i],LO[i+1],HI[i],HI[i+1],GZ[i],GZ[i+1]
        m0,m1=(l0+h0)/2,(l1+h1)/2
        for z in (1,-1):
            for (a0,a1,e0),(b0,b1,e1) in (((l0,l1,.62),(m0,m1,1)),((m0,m1,1),(h0,h1,.62))):
                P=[(x0,a0,z*z0*e0),(x1,a1,z*z1*e0),(x1,b1,z*z1*e1),(x0,b0,z*z0*e1)]; face(P,[gt(p[0],p[1]) for p in P])
        for e0,e1 in ((l0,l1),(h0,h1)):
            P=[(x0,e0,z0*.62),(x1,e1,z1*.62),(x1,e1,-z1*.62),(x0,e0,-z0*.62)]; face(P,[uv('side',i*8,0),uv('side',i*8+8,0),uv('side',i*8+8,6),uv('side',i*8,6)])
def gem(cx,cy,r,z,lift,name,ring=True):
    n=8; px0,py0=used[name][2]/2,used[name][3]/2
    at=lambda k,q,d:(cx+math.cos((k+.5)*math.tau/n)*r*q,cy+math.sin((k+.5)*math.tau/n)*r*q,z*d)
    t=lambda k,q:uv(name,px0+math.cos((k+.5)*math.tau/n)*px0*q,py0-math.sin((k+.5)*math.tau/n)*py0*q*-1)
    for k in range(n):
        if ring: face([at(k,1.28,lift),at(k+1,1.28,lift),at(k+1,1.0,lift+1.0),at(k,1.0,lift+1.0)],[uv('ring',k*5,0),uv('ring',k*5+5,0),uv('ring',k*5+5,5),uv('ring',k*5,5)])
        face([at(k,1,lift+.6),at(k+1,1,lift+.6),at(k+1,.55,lift+1.5),at(k,.55,lift+1.5)],[t(k,1),t(k+1,1),t(k+1,.55),t(k,.55)])
        face([at(k,.55,lift+1.5),at(k+1,.55,lift+1.5),(cx,cy,z*(lift+1.75)),(cx,cy,z*(lift+1.75))],[t(k,.55),t(k+1,.55),uv(name,px0,py0),uv(name,px0,py0)])
part='jade'
for z in (1,-1): gem(0,75.2,2.8,z,2.6,'jade')
def tube(stations,name,height,y0,span):
    n=8
    for (ya,ra),(yb,rb) in zip(stations,stations[1:]):
        for k in range(n):
            c=lambda j,r,y:(math.cos((j+.5)*math.tau/n)*r,y,math.sin((j+.5)*math.tau/n)*r*.86)
            face([c(k,ra,ya),c(k+1,ra,ya),c(k+1,rb,yb),c(k,rb,yb)],[uv(name,k*5,(ya-y0)/span*height),uv(name,k*5+5,(ya-y0)/span*height),uv(name,k*5+5,(yb-y0)/span*height),uv(name,k*5,(yb-y0)/span*height)])
part='grip'
tube([(81,2.65),(86,2.95),(93,3.15),(99,2.95),(104,2.6)],'grip',52,80,26)
part='ring'
for y in (80.2,91.6,102.6):
    r=3.7 if y!=91.6 else 3.5; d=2.4 if y!=91.6 else 1.6; tube([(y,r-.5),(y+.5,r),(y+d-.5,r),(y+d,r-.5)],'ring',6,y,d)
part='pommel'
pt=lambda x,y:uv('pommel',13+x*2,(y-104)*2)
for i in range(5):
    y0,y1,w0,w1,z0,z1=PY[i],PY[i+1],PW[i],PW[i+1],PZ[i],PZ[i+1]
    for z in (1,-1):
        for a,b,ta,tb in ((-1,-.5,.5,1),(-.5,.5,1,1),(.5,1,1,.5)):
            P=[(a*w0,y0,z*z0*ta),(b*w0,y0,z*z0*tb),(b*w1,y1,z*z1*tb),(a*w1,y1,z*z1*ta)]; face(P,[pt(p[0],p[1]) for p in P])
    for s in (-1,1): face([(s*w0,y0,z0*.5),(s*w0,y0,-z0*.5),(s*w1,y1,-z1*.5),(s*w1,y1,z1*.5)],[uv('side',i*8,0),uv('side',i*8,6),uv('side',i*8+8,6),uv('side',i*8+8,0)])
part='jade'
for z in (1,-1): gem(0,108.2,1.5,z,2.1,'jade',False)

# 剑穗：rest 为插地后垂下，fall 为下落时被风扯起
V=np.array; unit=lambda v:v/np.linalg.norm(v)
def ribbon(path,width,name,wide,tall,normal,taper=1.0,u0=0):
    L=[0]; [L.append(L[-1]+np.linalg.norm(path[i+1]-path[i])) for i in range(len(path)-1)]
    sides=[unit(np.cross(unit(path[min(i+1,len(path)-1)]-path[max(i-1,0)]),normal)) for i in range(len(path))]
    for i in range(len(path)-1):
        a,b=L[i]/L[-1],L[i+1]/L[-1]; wa,wb=width*(1+(taper-1)*a),width*(1+(taper-1)*b)
        face([path[i]-sides[i]*wa,path[i]+sides[i]*wa,path[i+1]+sides[i+1]*wb,path[i+1]-sides[i+1]*wb],[uv(name,u0,a*tall),uv(name,u0+wide,a*tall),uv(name,u0+wide,b*tall),uv(name,u0,b*tall)])
def block(c,ax,s,name):
    w_,h_=used[name][2:]; q=[V([i,j,k]) for i in (-1,1) for j in (-1,1) for k in (-1,1)]; pt3=lambda v:c+ax[0]*v[0]*s[0]+ax[1]*v[1]*s[1]+ax[2]*v[2]*s[2]
    for a,b,n in ((0,1,2),(0,2,1),(1,2,0)):
        for d in (-1,1):
            pts=[]
            for i,j in ((-1,-1),(1,-1),(1,1),(-1,1)): v=[0,0,0]; v[a]=i; v[b]=j; v[n]=d; pts.append(pt3(v))
            k=1 if n==2 else .35; face(pts,[uv(name,0,0),uv(name,w_*k,0),uv(name,w_*k,h_),uv(name,0,h_)])
def tassel(tag,start,curve,normal):
    global part; part='tassel_'+tag
    n=V(normal,float); pts=[V(start,float)+V(curve(t),float) for t in np.linspace(0,1,15)]
    ribbon(pts[:6],.42,'cord',4,40,n); ribbon(pts[:6],.42,'cord',4,40,unit(np.cross(unit(pts[5]-pts[0]),n)))
    d=unit(pts[6]-pts[4]); s=unit(np.cross(d,n)); f=np.cross(s,d); r=(s+d)/math.sqrt(2); q=(d-s)/math.sqrt(2)
    block(pts[5]+d*1.9,(r,q,f),(1.9,1.9,.75),'knot'); block(pts[5]+d*5.3,(s,d,f),(1.15,1.15,1.05),'bead'); block(pts[5]+d*7.2,(s,d,f),(1.5,.9,1.3),'ring')
    root=pts[5]+d*8
    for k in range(9):
        ang=k*math.tau/9; off=(s*math.cos(ang)+f*math.sin(ang)); ln=.86+.14*math.sin(k*2.3)
        path=[]
        for j,t in enumerate(np.linspace(0,1,7)):
            base=V(start,float)+V(curve(.36+(1.0-.36)*t*ln),float)-(V(start,float)+V(curve(.36),float)); path.append(root+base+off*(.95+t*(1.15 if tag=='rest' else .75))+s*math.sin(t*5+k)*.28*t)
        ribbon(path,.72,'strand',3.2,60,unit(np.cross(d,off)) if k%2 else f,.55,(k%4)*3)
tassel('rest',(2.3,111.2,2.0),lambda t:(4.3*math.sin(t*1.9)+t*1.2,-39*t+2.4*math.sin(t*math.pi),2.2*math.sin(t*2.6)+.9*t),(0,0,1))
tassel('fall',(0,112.8,0),lambda t:(3.6*math.sin(t*5.2)*t**.6,40*t,2.0*math.sin(t*4+1)*t),(0,0,1))

for f in faces:
    if f['part']!='blade':
        for p in f['p']: p[1]=round(p[1]+OFF,4)
Image.fromarray(sheet,'RGBA').save(OUT/'sword.png',optimize=True)
# 每面一行：部位、是否光边、四个顶点、四个贴图位置（像素）
rows=[[f['part'],int(f['glow']),[round(float(v),3) for p in f['p'] for v in p],[round(float(t[i])*(W,H)[i],2) for t in f['uv'] for i in (0,1)]] for f in faces]
(OUT/'sword.json').write_text('[\n'+',\n'.join(json.dumps(r,separators=(',',':')) for r in rows)+'\n]\n')
tot={}
for f in faces: tot[f['part']]=tot.get(f['part'],0)+1
print(len(faces),tot,(OUT/'sword.png').stat().st_size)
