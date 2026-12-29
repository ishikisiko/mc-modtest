"""服饰层工具：布料、下摆、绣纹、挤出饰件、衣摆与冠饰。"""
from .kit import *
def _h(c): return np.array([int(c[i:i+2],16) for i in(1,3,5)],float)
def mk(name,mid,shadow='#1b1440',light='#fff4d8',s=.22,l=1.0):
    """由中间色推出七阶色：暗部偏向 shadow，亮部偏向 light。"""
    m=_h(mid); sh=_h(shadow); li=_h(light); out=[]
    for k,f in enumerate((.26,.42,.61,.82,1.0)):
        c=m*f; t=s*(1-k/4); out.append(c*(1-t)+sh*t*.7)
    out.append(m*(1-.30*l)+li*.30*l); out.append(m*(1-.62*l)+li*.62*l)
    R[name]=np.clip(np.array(out),0,255); return name
def drape(c,ramp,base=3.4,folds=None,seed=0,fall=1.0,gather=True,vol=.45,edge=.7,amp=1.0,bend=None):
    """大块面布料：少量成形的褶，暗褶一侧带亮棱，中间略鼓。"""
    w,h=c.w,c.h; g=rng(seed,w,h); n=max(1,round(w/6.5)) if folds is None else folds
    X=np.linspace(-1,1,w)[None,:]; Y=np.linspace(0,1,h)[:,None]
    f=base+.45-fall*Y+vol*(.5-X**2)*np.ones((h,1))
    for i in range(n):
        x=(i+.5)*w/n+g.uniform(-.8,.8); dr=g.uniform(-1.3,1.3); ln=g.uniform(.6,1)*h; y0=0 if gather else h-ln
        for yy in range(int(max(0,y0)),int(min(h,y0+ln))):
            t=(yy-y0)/max(1,ln); xx=int(round(x+dr*t)); wide=(t>.55) if not gather else (t<.35)
            if 0<=xx<w: f[yy,xx]-=amp
            if wide and 0<=xx-1<w: f[yy,xx-1]-=amp*.55
            if 0<=xx+1<w: f[yy,xx+1]+=amp*.75
    if bend is not None:                    # 肘弯处的横褶
        by=int(h*bend)
        for k,v in((0,-.9),(1,.6),(3,-.5)):
            if 0<=by+k<h: f[by+k,(k%2):w-1]+=v
    if edge and w>3: f[:,-1]-=edge; f[:,0]-=edge*.4
    return c.field(ramp,f)
def dither(c,ramp,start,lv=3.4,full=.55,fall=.6):
    """自 start 往下由主色过渡到 ramp：先网点后满色，明暗沿用原布料。"""
    H=c.h; lum=c.a[...,:3].astype(float).sum(2)
    for y in range(int(H*start),H):
        t=(y/H-start)/max(1e-3,(1-start)*full)
        for x in range(c.w):
            if not c.a[y,x,3]: continue
            if t<.35 and ((x%2)or(y%2)): continue
            if .35<=t<.75 and (x+y)%2: continue
            m=lum[max(0,y-0),x]; row=lum[y][c.a[y,:,3]>0]; k=0 if row.std()<1 else (m-row.mean())/max(20,row.std()*1.2)
            c.px(x,y,ramp,lv+k*.8-fall*(y/H-start))
    return c
def art(c,rows,key,x='c',y=0,flip=False):
    w=max(map(len,rows)); x=(c.w-w)//2 if x=='c' else (c.w+x-w if x<0 else x)
    for j,r in enumerate(rows):
        r=r.ljust(w,'.'); r=r[::-1] if flip else r
        for i,ch in enumerate(r):
            if ch in key and 0<=x+i<c.w and 0<=y+j<c.h and c.a[y+j,x+i,3]: c.px(x+i,y+j,*key[ch])
    return c
def shape(c,fn):
    """fn(t) 给出该列自底边往上裁掉的纹素数，t 为 0..1。"""
    for x in range(c.w):
        k=int(round(fn((x+.5)/c.w)))
        if k>0: c.a[c.h-k:,x,3]=0
    return c
def hem(c,rows):
    """自每列最低的实像素往上描边，适合斜裁、波浪和花瓣边。"""
    for x in range(c.w):
        ys=np.nonzero(c.a[:,x,3])[0]
        if not len(ys): continue
        b=ys.max()
        for k,(r,v) in enumerate(rows):
            if b-k>=0 and c.a[b-k,x,3]: c.px(x,b-k,r,v)
        if b-len(rows)>=0: c.tint(x,b-len(rows),1,1,.8)
    return c
def sidehem(c,side,rows):
    """沿左右边描边；遇到裁切时跟着轮廓走。"""
    for y in range(c.h):
        xs=np.nonzero(c.a[y,:,3])[0]
        if not len(xs): continue
        for k,(r,v) in enumerate(rows):
            x=xs.min()+k if side=='l' else xs.max()-k
            if 0<=x<c.w and c.a[y,x,3]: c.px(x,y,r,v)
        x=xs.min()+len(rows) if side=='l' else xs.max()-len(rows)
        if 0<=x<c.w: c.tint(x,y,1,1,.84)
    return c
slant=lambda k:(lambda t:k*t); slantr=lambda k:(lambda t:k*(1-t)); vee=lambda k:(lambda t:k*abs(2*t-1)); peak=lambda k:(lambda t:k*(1-abs(2*t-1)))
petal=lambda k:(lambda t:k*abs(2*t-1)**2.4); scallop=lambda n,k:(lambda t:k*abs(2*((t*n)%1)-1)**2)
def cl(ramp,base=3.4,seed=0,folds=None,fall=1.0,gather=True,cut=None,bot=None,topr=None,sl=None,sr=None,mix=None,emb=None,back=None,lining=None,vol=.45,bend=None,face='front',amp=1.0,post=None):
    """布面画法。sl/sr 以正面观看为准；emb=[(面,图,色表,x,y)]；lining 指定里子色。"""
    opp={'front':'back','back':'front'}[face]
    def paint(c,f):
        if f in('top','bottom'): c.rect(0,0,c.w,c.h,ramp,base+.6 if f=='top' else .8); return
        r=lining if (lining and f==opp) else ramp
        drape(c,r,base if r==ramp else 2.4,folds,(seed,f),fall,gather,vol,bend=bend,amp=amp)
        if mix and r==ramp: dither(c,*mix)
        flip=f=='back'
        if cut: shape(c,(lambda t:cut(1-t)) if flip else cut)
        if topr:
            for k,(q,v) in enumerate(topr): c.rect(0,k,c.w,1,q,v)
        if r==ramp or not lining:
            if f in('front','back'):
                if sl: sidehem(c,'r' if flip else 'l',sl)
                if sr: sidehem(c,'l' if flip else 'r',sr)
            for e in(emb or []):
                if e[0]==f: art(c,e[1],e[2],e[3],e[4])
        if bot: hem(c,bot)
        if post: post(c,f)
    return paint
def me(ramp,base=3,edge=None,shine=.45,post=None,rim=None):
    """金属面；rim 为上下包边色。"""
    def paint(c,f):
        c.metal(ramp,base+(.7 if f=='top' else -1.4 if f=='bottom' else 0),shine=shine)
        if rim and f not in('top','bottom') and c.h<9:      # 短甲片只包下缘，免得整片发白
            c.rect(0,0,c.w,1,ramp,5); c.rect(0,c.h-1,c.w,1,ramp,1.2); c.rect(0,c.h-2,c.w,1,rim,4.6)
        elif rim and f not in('top','bottom'):
            c.rect(0,0,c.w,1,rim,5); c.rect(0,1,c.w,1,rim,2.6); c.rect(0,c.h-1,c.w,1,rim,2.6); c.rect(0,c.h-2,c.w,1,rim,4.6)
        if post: post(c,f)
    return paint
def sc(ramp,lace=None,base=3.3,rim=None,cw=3,ch=4,sides=True):
    def paint(c,f):
        if f=='bottom': c.rect(0,0,c.w,c.h,ramp,.5); return
        if f=='top': c.metal(rim or ramp,3.8); return
        c.scales(ramp,lace,base=base,cw=cw,ch=ch)
        if rim:
            c.rect(0,c.h-2,c.w,1,rim,4.7); c.rect(0,c.h-1,c.w,1,rim,2.6)
            if sides: c.rect(0,0,1,c.h,rim,3.8); c.rect(c.w-1,0,1,c.h,rim,3)
    return paint
class W(Model):
    # —— 身体 ——
    def torso(s,paint,infl=.36,slot='chest',y0=-.1,y1=12,flare=(0,0,0,0)): s.box(slot,'body',-4,y0,-2,4,y1,2,paint,infl,flare=flare)
    def cross(s,ramp='linen',v=3.8,long=10.0,w=1.25,z=-2.42,edge=None,inner=None):
        """右衽交领：穿戴者左襟在上，长线自画面右上到左下。"""
        def lap(c,f):
            c.rect(0,0,c.w,c.h,ramp,v if f=='front' else v-1.4)
            if f=='front': c.rect(0,0,1,c.h,ramp,v+1.2); c.rect(c.w-1,0,1,c.h,edge or ramp,3 if edge else v-1.5)
        s.box('chest','body',-2.35-w/2,-.2,z-.24,-2.35+w/2,4.6,z+.06,(lambda c,f:lap(c,f)) if not inner else flat(inner,3.6),rot=(0,0,-33),pivot=(-2.35,-.2,z))
        s.box('chest','body',2.35-w/2,-.2,z-.5,2.35+w/2,-.2+long,z-.02,lap,rot=(0,0,33),pivot=(2.35,-.2,z-.2))
        s.box('chest','body',-2.9,-.45,1.5,2.9,.6,-z+.2,flat(ramp,v))
    def belt(s,paint,y0=8.8,y1=11.2,infl=.95): s.box('chest','body',-4,y0,-2,4,y1,2,paint,infl)
    def art(s,slot,bone,x,y,z,rows,key,U=.5,th=.4,rot=None,pivot=None,mat='atlas',name=None):
        """像素图直接挤出成饰件。x 为中心，y 为上沿，z 为前表面。"""
        w=max(map(len,rows)); rows=[r.ljust(w,'.') for r in rows]
        def paint(c,f):
            for j in range(c.h):
                for i in range(c.w):
                    ch=rows[min(len(rows)-1,int(j*len(rows)/c.h))][min(w-1,int((i if f=='front' else c.w-1-i)*w/c.w))]
                    if ch in key: c.px(i,j,*key[ch])
        s.box(slot,bone,x-w*U/2,y,z,x+w*U/2,y+len(rows)*U,z+th,paint,rot=rot,pivot=pivot,ext=True,mat=mat,name=name)
    def side_art(s,slot,bone,x,y,z,rows,key,U=.5,th=.35,rot=None,pivot=None,mat='atlas',mirror=False):
        """侧面朝外的饰件（翅、耳饰）：图的左边对应正面方向。z 为前沿。"""
        w=max(map(len,rows));
        # 先按正面建，再绕 Y 转 90°
        s.art(slot,bone,0,y,-th/2,rows,key,U,th,mat=mat); b=s.boxes[-1]
        def fix(pts,x=x,z=z,w=w): return pts
        b['yaw']=(x,z+w*U/2)
        b['rot2']=(rot,pivot)
    def skirt(s,side,x0,x1,L,paint,o=0,th=.3,fl=.35,F=.5,y=.1,slot='legs',ext=False,mat='atlas',name=None,fx=None):
        """side: f/l/r/b。o 为离腰面的层距，F 为底部外张，fl 为左右外张。"""
        bone={'f':'skirt_front','l':'skirt_front_l','r':'skirt_front_r','b':'skirt_back'}[side]; a,b=fx or (fl,fl)
        if side=='b': s.box(slot,bone,x0,y,o,x1,y+L,o+th,paint,flare=(a,b,-F,F),ext=ext,mat=mat,name=name)
        else: s.box(slot,bone,x0,y,-o-th,x1,y+L,-o,paint,flare=(a,b,F,-F),ext=ext,mat=mat,name=name)
    def sides(s,L,paint,o=4.35,fl=.7,F=.5,y=10.7,mat='atlas',d=2.6):
        for sd in(1,-1):
            x0,x1=(o,o+.32) if sd>0 else(-o-.32,-o)
            s.box('legs','body',x0,y,-d,x1,y+L,d,paint,flare=((-fl,fl,F,F) if sd>0 else(fl,-fl,F,F)),mat=mat)
    def legs(s,paint,y0=-.3,y1=9,infl=.36,slot='legs',flare=(0,0,0,0)):
        for sd in(1,-1): s.leg(sd,slot,y0,y1,infl,paint,flare=flare)
    def shoes(s,shaft,upper,sole='sole',sv=4,top=6,infl=.5,toe=-3.6,tip=None,h=9.7,ti=2.0):
        for sd in(1,-1):
            b='left_leg' if sd>0 else 'right_leg'
            if shaft: s.leg(sd,'feet',top,11.2,infl,shaft)
            s.box('feet',b,-2.58,h,toe,2.58,11.25,2.58,upper,flare=(0,0,.2,0))
            if tip: s.box('feet',b,-ti,h-.1,toe-.75,ti,11.2,toe+.1,tip,flare=(.2,.2,.15,0))
            s.box('feet',b,-2.7,11.2,toe-(.95 if tip else .35),2.7,12.1,2.7,flat(sole,sv))
    # —— 头 ——
    def band(s,paint,y0=-6.9,y1=-5.9,infl=.54): s.box('head','head',-4,y0,-4,4,y1,4,paint,infl)
    def ribbons(s,paint,xs=((-1.1,8,6),(1.1,9.5,-5)),y=-6.4,z=4.75,w=1.2,tilt=11):
        for x,L,rz in xs: s.box('head','head',x-w/2,y,z,x+w/2,y+L,z+.25,paint,rot=(tilt,0,rz),pivot=(x,y,z))
    def topknot(s,wrap,ring,y=-10.3,w=1.5,z=(-.1,2.9),pin=None,rh=1.0):
        s.box('head','head',-w,y,z[0],w,-8.2,z[1],wrap,flare=(.2,.2,.2,.2)); s.box('head','head',-w-.45,-8-rh,z[0]-.45,w+.45,-8.0,z[1]+.45,ring)
        if pin: s.box('head','head',-w-1.7,y+.7,1.2,w+1.7,y+1.15,1.65,pin)
    def mask(s,slot,bone,cx,y0,z,w,h,fn,U=.5,th=.4,rot=None,pivot=None,mat='atlas',name=None):
        """程序图形挤出：fn(i,j,w,h) 返回 (色,阶) 或 None。"""
        def paint(c,f):
            for j in range(c.h):
                for i in range(c.w):
                    q=fn((i if f=='front' else c.w-1-i)*w/c.w,j*h/c.h,w,h)
                    if q: c.px(i,j,*q)
        s.box(slot,bone,cx-w*U/2,y0,z,cx+w*U/2,y0+h*U,z+th,paint,rot=rot,pivot=pivot,ext=True,mat=mat,name=name)
    def helm(s,shell,brow,nape,top=None,infl=.86,ny=-.3,face=.30):
        s.box('head','head',-4,-8.95,-4,4,-6.4,4,shell,infl); s.box('head','head',-3.6,-10.0,-3.6,3.6,-8.9,3.6,shell,flare=(.85,.85,.85,.85))
        s.box('head','head',-4,-6.9,-4,4,-5.8,4,brow,infl+.13)
        def nap(c,f):
            if f in('top','bottom','front'): c.a[...]=0; return
            nape(c,f)
            if f in('left','right'):
                for y in range(c.h):
                    for x in range(c.w):
                        fx=x if f=='left' else c.w-1-x; lim=int(c.w*face)+max(0,y-c.h*.55)*.7
                        if fx<lim: c.a[y,x,3]=0
        s.box('head','head',-4,-5.9,-4,4,ny,4,nap,infl+.05,flare=(.35,.35,0,.55))
def pleat(ramp,base=3.4,step=3,seed=0,fall=.9,plain=None,**k):
    """马面褶：等距竖褶；plain=(起,止) 为正中光面的列范围比例。"""
    q=cl(ramp,base,seed,folds=0,fall=fall,**k)
    inner=k.get('post')
    def paint(c,f):
        old=k.get('post')
        q(c,f)
    def post(c,f):
        for x in range(c.w):
            t=x/c.w
            if plain and f in('front','back') and plain[0]<=t<=plain[1]: continue
            m=x%step
            for y in range(1,c.h):
                if c.a[y,x,3]:
                    if m==0: c.tint(x,y,1,1,.70)
                    elif m==1: c.tint(x,y,1,1,1.16)
        if inner: inner(c,f)
    k2=dict(k); b=k2.pop('bot',None); k2.pop('post',None)
    def full(c,f):
        cl(ramp,base,seed,folds=0,fall=fall,**k2)(c,f)
        if f not in('top','bottom'): post(c,f)
        if b and f not in('top','bottom'): hem(c,b)
    return full
def K(*rs):
    """按顺序给 1234 / abcd / ABCD 三组字符配四阶明暗。"""
    out={}
    for r,chs in zip(rs,('1234','abcd','ABCD')):
        for ch,v in zip(chs,(1.6,2.9,4.1,5.4)): out[ch]=(r,v)
    return out
def stars(c,n,ramp='star',seed=0,area=None):
    g=rng('st',seed,c.w,c.h)
    for _ in range(n):
        x,y=int(g.integers(0,c.w)),int(g.integers(0,c.h))
        if c.a[y,x,3]:
            v=g.uniform(3.6,6); c.px(x,y,ramp,v)
            if v>5.5:
                for dx,dy in((1,0),(-1,0),(0,1),(0,-1)):
                    if 0<=x+dx<c.w and 0<=y+dy<c.h and c.a[y+dy,x+dx,3]: c.px(x+dx,y+dy,ramp,2.6)
