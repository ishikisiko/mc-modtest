"""穿戴模型的画布与盒子：逐面绘制，每模型像素 2 纹素。
坐标为 MC 骨骼局部像素，Y 向下，Z 负为正面，+X 为穿戴者左侧。"""
import math, zlib
import numpy as np
D=2
def hexs(s): return np.array([[int(c[i:i+2],16) for i in (1,3,5)] for c in s.split()],float)
R=dict(
 ink=hexs('#101d2a #17303f #1f4253 #2a5666 #386d7a #51888e #7fb0ae'),
 deep=hexs('#0d141d #141f2b #1b2b39 #253948 #314a5a #42606e #5f818c'),
 linen=hexs('#6d7683 #929a9c #b5b9b1 #d2d2c4 #e4e1d1 #f1ecdc #fdf9ee'),
 leather=hexs('#1c1213 #2d1d1a #432c23 #5c402f #77563d #95724f #b89468'),
 silver=hexs('#364454 #566878 #7b8d9a #a3b3bb #c6d2d4 #e2eae8 #ffffff'),
 jade=hexs('#10433e #1b6358 #2d8a77 #4bb399 #7fd3b7 #b9edd6 #f1fff6'),
 frost=hexs('#5a6a88 #8294b0 #a8b7ca #c6d1dd #dde5eb #eef3f5 #ffffff'),
 night=hexs('#0b1126 #131c39 #1c2a4e #283b66 #395183 #5673a5 #86a2c9'),
 ice=hexs('#235870 #387d94 #58a5b5 #84cad1 #b0e4e3 #daf6f2 #ffffff'),
 moon=hexs('#86703e #b09757 #d5bd7a #ecd99c #f7ebbe #fdf7dc #ffffff'),
 gold=hexs('#3d1d10 #683313 #98571a #c78426 #e8b03e #f9d873 #fff4bc'),
 red=hexs('#280911 #470e18 #6d181e #942722 #b83c2b #d65f3c #ef9059'),
 iron=hexs('#0c0c13 #15161f #20222d #2e313e #424656 #5f6476 #8f95a6'),
 sole=hexs('#5b5650 #86807a #aea79c #cdc6b8 #e2dccd #f1ecdf #fffbf0'),
)
def rng(*k): return np.random.default_rng(zlib.crc32(repr(k).encode()))
class C:
    """一张面的画布。s 为明暗场(0..6)，绘制后量化为色阶。"""
    def __init__(s,w,h): s.w,s.h=w,h; s.a=np.zeros((h,w,4),np.uint8); s.p=np.full((h,w),-1,np.int8)
    def field(s,ramp,f,mask=None):
        q=np.clip(np.floor(f+.5),0,6).astype(int); rgb=R[ramp][q]
        m=np.ones((s.h,s.w),bool) if mask is None else mask
        s.a[m,:3]=rgb[m]; s.a[m,3]=255
        return s
    def cloth(s,ramp,base=3.1,folds=None,seed=0,fall=.9,edge=.8,top=0,gather=True,mask=None):
        w,h=s.w,s.h; y=np.linspace(0,1,h)[:,None]; f=np.full((h,w),float(base))+(.45-fall*y)
        g=rng(seed,w,h); n=max(1,round(w/6)) if folds is None else folds
        for i in range(n):
            x=(i+.5)*w/n+g.uniform(-.9,.9); ln=g.uniform(.72,1.0)*h; y0=0 if gather else h-ln; dr=g.uniform(-1.4,1.4)
            for yy in range(int(y0),int(min(h,y0+ln))):
                t=(yy-y0)/max(1,ln); xx=int(round(x+dr*t)); a=(1.0-.25*t) if gather else (.55+.5*t)
                if 0<=xx<w: f[yy,xx]-=a
                if 0<=xx+1<w: f[yy,xx+1]+=.7*a
                if 0<=xx-1<w: f[yy,xx-1]-=.3*a
        if edge: f[:,0]-=edge*.5; f[:,-1]-=edge
        for i in range(top):
            if i<h: f[i]-=(top-i)*.7
        return s.field(ramp,f,mask)
    def metal(s,ramp,base=3,seed=0,edge=True,shine=.32):
        w,h=s.w,s.h; X,Y=np.meshgrid(np.linspace(0,1,w),np.linspace(0,1,h)); f=base+.7-1.7*Y
        b=np.abs((X*.8+Y*.55)-shine*1.3); f=f+np.where(b<.09,1.5,np.where(b<.17,.6,0))
        if edge and w>2 and h>2: f[0]=base+2.2; f[-1]=base-1.8; f[:,0]=np.maximum(f[:,0],base+.8); f[:,-1]-=1
        return s.field(ramp,f)
    def scales(s,ramp,lace=None,base=3,cw=3,ch=4,y0=0,fall=1.0):
        """札甲：每排甲片上缘压暗、下缘提亮，隔排错位；绳眼用编绳色。"""
        for y in range(y0,s.h):
            r=(y-y0)//ch; k=(y-y0)%ch
            for x in range(s.w):
                j=(x+(r%2)*(cw//2+0))%cw; v=base+.5-fall*y/s.h
                if k==0: v-=1.9
                elif k==ch-1: v+=1.3
                if j==0: v-=1.1
                elif j==1 and k not in (0,): v+=.55
                s.px(x,y,ramp,v)
                if lace and k==1 and j==cw-1 : s.px(x,y,lace,3.4)
        return s
    def px(s,x,y,ramp,v):
        if 0<=x<s.w and 0<=y<s.h: s.a[y,x,:3]=R[ramp][int(np.clip(math.floor(v+.5),0,6))]; s.a[y,x,3]=255
    def rect(s,x,y,w,h,ramp,v):
        for j in range(y,y+h):
            for i in range(x,x+w): s.px(i,j,ramp,v)
        return s
    def tint(s,x,y,w,h,k):
        x0,y0=max(0,x),max(0,y); s.a[y0:max(0,y+h),x0:max(0,x+w),:3]=np.clip(s.a[y0:max(0,y+h),x0:max(0,x+w),:3]*k,0,255); return s
    def trim(s,side,ramp,n=2,v=3.4,line=None,lv=5):
        """沿一边镶边：外沿亮、内侧压一道暗线。"""
        W,H=s.w,s.h
        for i in range(n):
            vv=v+(.9 if i==0 else -.5*i)
            if side=='bottom': s.rect(0,H-1-i,W,1,ramp,vv)
            if side=='top': s.rect(0,i,W,1,ramp,vv)
            if side=='left': s.rect(i,0,1,H,ramp,vv)
            if side=='right': s.rect(W-1-i,0,1,H,ramp,vv)
        if line:
            if side=='bottom': s.rect(0,H-n,W,1,line,lv)
            if side=='top': s.rect(0,n-1,W,1,line,lv)
            if side=='left': s.rect(n-1,0,1,H,line,lv)
            if side=='right': s.rect(W-n,0,1,H,line,lv)
        if side=='bottom': s.tint(0,H-1-n,W,1,.78)
        if side=='left': s.tint(n,0,1,H,.82)
        if side=='right': s.tint(W-1-n,0,1,H,.82)
        return s
    def art(s,x,y,rows,key,flip=False):
        for j,r in enumerate(rows):
            r=r[::-1] if flip else r
            for i,ch in enumerate(r):
                if ch in key and key[ch]: s.px(x+i,y+j,*key[ch])
                elif ch=='x' and 0<=x+i<s.w and 0<=y+j<s.h: s.a[y+j,x+i,3]=0
        return s
    def cut(s,fn):
        for y in range(s.h):
            for x in range(s.w):
                if fn(x,y): s.a[y,x,3]=0
        return s
class Model:
    def __init__(s,id,slim=False): s.id=id; s.slim=slim; s.boxes=[]
    def box(s,slot,bone,x0,y0,z0,x1,y1,z1,paint,infl=0,rot=None,pivot=None,flare=(0,0,0,0),only=None,name=None,ext=False,mat='atlas'):
        """ext=True 时按正面的镂空轮廓挤出厚度。flare=(左,右,前,后) 为底边相对顶边向外扩的像素。"""
        s.boxes.append(dict(slot=slot,bone=bone,a=(x0-infl,y0-infl if infl and False else y0,z0-infl),b=(x1+infl,y1,z1+infl),paint=paint,rot=rot,pivot=pivot,flare=flare,only=only,ext=ext,mat=mat,name=name or f'{bone}_{len(s.boxes)}'))
    def arm(s,side,slot,y0,y1,infl,paint,out=0,flare=0,fz=0,only=None,inn=None,**k):
        """手臂盒：side=+1 为穿戴者左臂；out 额外外扩，flare 底部外张。内侧边保持。"""
        w=3 if s.slim else 4; x0,x1=(-1,w-1) if side>0 else (1-w,1); i=infl if inn is None else inn
        a,b=((x0-i,x1+infl+out) if side>0 else (x0-infl-out,x1+i))
        s.box(slot,'left_arm' if side>0 else 'right_arm',a,y0,-2-infl,b,y1,2+infl,paint,flare=((0,flare,fz,fz) if side>0 else (flare,0,fz,fz)),only=only,**k)
    def leg(s,side,slot,y0,y1,infl,paint,**k):
        s.box(slot,'left_leg' if side>0 else 'right_leg',-2-infl,y0,-2-infl,2+infl,y1,2+infl,paint,**k)
    def quads(s):
        """逐盒给出四边形：(盒, 画布, 四点, 单位外法线, 四点纹素坐标)。镂空件的轮廓侧边也在内。"""
        out=[]
        for b in s.boxes:
            (x0,y0,z0),(x1,y1,z1)=b['a'],b['b']; fl,fr,ff,fb=b['flare']; front=None
            T=[(x0,y0,z0),(x1,y0,z0),(x1,y0,z1),(x0,y0,z1)]; B=[(x0-fl,y1,z0-ff),(x1+fr,y1,z0-ff),(x1+fr,y1,z1+fb),(x0-fl,y1,z1+fb)]
            F=dict(front=(T[0],T[1],B[1],B[0]),back=(T[2],T[3],B[3],B[2]),left=(T[1],T[2],B[2],B[1]),right=(T[3],T[0],B[0],B[3]),top=(T[3],T[2],T[1],T[0]),bottom=(B[0],B[1],B[2],B[3]))
            ctr=(np.array(b['a'])+np.array(b['b']))/2; ext=b['ext']; skip=()
            def canvas(fn):
                q=np.array(F[fn],float); w=max(np.linalg.norm(q[1]-q[0]),np.linalg.norm(q[2]-q[3])); h=np.linalg.norm((q[3]+q[2]-q[0]-q[1])/2)
                if w<1e-3 or h<1e-3: return q,None
                c=C(max(1,round(w*D)),max(1,round(h*D))); b['paint'](c,fn); return q,c
            def holed(fn):
                a=canvas(fn)[1].a[...,3]; return a.any() and not a.all()
            if getattr(b['paint'],'thin',False): skip=('top','bottom','left','right') if z1-z0<x1-x0 else ('top','bottom','front','back')
            elif not ext and not b['only']:
                # 薄片带裁切时按轮廓挤出，否则侧面和底面会留下悬空细线
                if z1-z0<=.45 and x1-x0>.6 and holed('front'): ext=True
                elif x1-x0<=.45 and z1-z0>1 and holed('left'): skip=('top','bottom','front','back')
            def place(q,nn):
                if b['rot']: q,nn=turn(q,nn,b['rot'],b['pivot'] or ctr)
                if b.get('yaw'):
                    # 图左侧朝正面(-Z)：局部 (x,z) -> 世界 (z+px, x+pz)
                    px,pz=b['yaw']; sg=1 if px>=0 else -1
                    q=np.stack([px+sg*(-q[:,2]),q[:,1],pz+q[:,0]],1); nn=np.array([sg*-nn[2],nn[1],nn[0]])
                    if b['rot2'][0]: q,nn=turn(q,nn,*b['rot2'])
                return q,nn
            sides={}
            for fn in F:
                if (ext and fn not in('front','back')) or (b['only'] and fn not in b['only']) or fn in skip: continue
                q,c=canvas(fn)
                if c is None or not c.a[...,3].any(): continue
                nn=np.cross(q[1]-q[0],q[3]-q[0]); nn/=np.linalg.norm(nn)
                if np.dot(nn,q.mean(0)-ctr)<0: nn=-nn
                q,nn=place(q,nn); e=.03; sides[fn]=(q,c)
                out.append((b,c,q,nn,[(e,e),(c.w-e,e),(c.w-e,c.h-e),(e,c.h-e)]))
            if ext and 'front' in sides:
                fq,c=sides['front']; bq=place(np.array(F['back'],float),np.zeros(3))[0][[1,0,3,2]]; a=c.a[...,3]>0; W,H=c.w,c.h
                at=lambda Q,u,v:(Q[0]*(1-u)+Q[1]*u)*(1-v)+(Q[3]*(1-u)+Q[2]*u)*v
                def edge(x0,y0,x1,y1,uv,inside):
                    P=np.array([at(fq,x0/W,y0/H),at(fq,x1/W,y1/H),at(bq,x1/W,y1/H),at(bq,x0/W,y0/H)]); nn=np.cross(P[1]-P[0],P[3]-P[0]); L=np.linalg.norm(nn)
                    if L<1e-9: return
                    nn/=L
                    if np.dot(nn,P[0]-at(fq,inside[0]/W,inside[1]/H))<0: nn=-nn
                    out.append((b,c,P,nn,uv))
                def runs(flags):
                    k=0
                    while k<len(flags):
                        if not flags[k]: k+=1; continue
                        j=k
                        while j<len(flags) and flags[j]: j+=1
                        yield k,j; k=j
                r=.3; full=lambda y,x:0<=y<H and 0<=x<W and a[y,x]
                for y in range(H):
                    for d,line in((-1,y),(1,y+1)):
                        for i,j in runs([a[y,x] and not full(y+d,x) for x in range(W)]): m=y+.5; edge(i,line,j,line,[(i+.03,m-r),(j-.03,m-r),(j-.03,m+r),(i+.03,m+r)],(i+.5,m))
                for x in range(W):
                    for d,line in((-1,x),(1,x+1)):
                        for i,j in runs([a[y,x] and not full(y,x+d) for y in range(H)]): m=x+.5; edge(line,i,line,j,[(m-r,i+.03),(m-r,j-.03),(m+r,j-.03),(m+r,i+.03)],(m,i+.5))
        return out
def turn(q,n,rot,pivot):
    rx,ry,rz=[math.radians(v) for v in rot]; p=np.array(pivot,float)
    X=np.array([[1,0,0],[0,math.cos(rx),-math.sin(rx)],[0,math.sin(rx),math.cos(rx)]]);Y=np.array([[math.cos(ry),0,math.sin(ry)],[0,1,0],[-math.sin(ry),0,math.cos(ry)]]);Z=np.array([[math.cos(rz),-math.sin(rz),0],[math.sin(rz),math.cos(rz),0],[0,0,1]]);M=Z@Y@X
    return (q-p)@M.T+p,M@n
def flat(ramp,v=3): return lambda c,f:c.rect(0,0,c.w,c.h,ramp,v+(1 if f=='top' else -1 if f=='bottom' else 0))
def mtl(ramp,base=3,**k): return lambda c,f:c.metal(ramp,base+(.6 if f=='top' else -1.2 if f=='bottom' else 0),**k)
