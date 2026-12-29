"""太阴霜华（金丹·广袖法袍）。"""
from .kit import *
CRES=["1............1","11..........11","21..........12","121........121","1221......1221",".122111111221.","..1222222221..","....111111...."]
MOON=["......2222........","....2222..........","...222............","..222.........1...","..222........111..",".2222.........1...",".2222.............",".22222......2.....","..22222...222.....","..2222222222......","....222222........","..................","....111...1111....","..11...1.1....1...",".1...1..1..11..11.","1.111.1111...1...1"]
FLAKE=["..1..","1.1.1",".111.","1.1.1","..1.."]
def make(slim=False):
    m=Model('jindan_taiyin',slim)
    # 内层：夜色交领中衣
    def inner(c,f):
        if f in('top','bottom'): c.rect(0,0,c.w,c.h,'night',2); return
        c.cloth('night',base=3.2,folds=2,seed=('in',f),fall=.7)
    m.box('chest','body',-4,-.1,-2,4,12,2,inner,.36)
    def lap(c,f):
        c.rect(0,0,c.w,c.h,'frost',4.4 if f=='front' else 2.4)
        if f=='front': c.rect(0,0,1,c.h,'frost',5.6); c.rect(c.w-1,0,1,c.h,'ice',3)
    m.box('chest','body',-2.55,-.2,-2.62,-1.55,4.4,-2.34,lap,rot=(0,0,-34),pivot=(-2.05,-.2,-2.5))
    m.box('chest','body',1.5,-.2,-2.78,2.6,8.4,-2.44,lap,rot=(0,0,30),pivot=(2.05,-.2,-2.6))
    # 外层：对开霜白大氅，前襟敞开露出中衣
    def coat(c,f):
        if f in('top','bottom'): c.rect(0,0,c.w,c.h,'frost',4.4 if f=='top' else 1); return
        c.cloth('frost',base=4.1,seed=('co',f),fall=1.3,top=1)
        if f=='front':
            for y in range(c.h):
                g=4.6-2.0*y/c.h; mid=(c.w-1)/2
                for x in range(c.w):
                    d=abs(x-mid)-g
                    if d<0: c.a[y,x,3]=0
                    elif d<1: c.px(x,y,'silver',5.2)
                    elif d<3: c.px(x,y,'night',3.6 if d<2 else 2.8)
                    elif d<4: c.px(x,y,'silver',3)
        if f=='back':
            for j,r in enumerate(MOON):
                for i,ch in enumerate(r):
                    if ch!='.': c.px((c.w-18)//2+i,5+j,'ice' if ch=='1' else 'silver',3.0 if ch=='1' else (3.2 if i>3 and j<8 or j>8 else 2.4))
    m.box('chest','body',-4,-.15,-2,4,12,2,coat,.66)
    # 云肩：夜色底，银边波浪下缘
    def cape(c,f):
        if f=='bottom': c.a[...]=0; return
        if f=='top': c.rect(0,0,c.w,c.h,'night',3.6); c.trim('left','silver',1,4); c.trim('right','silver',1,4); return
        for x in range(c.w):
            k=[0,1,2,2,1,0][x%6]; e=c.h-3+k
            for y in range(e): c.px(x,y,'night',3.9-.9*y/c.h-(1.2 if x%6==5 else 0)+(.8 if x%6==1 else 0))
            c.px(x,e-1,'silver',5.2); c.px(x,e-2,'ice',3.6)
        for x in range(2,c.w-2,6): c.px(x,2,'silver',5); c.px(x+1,2,'silver',5); c.px(x,3,'ice',4); c.px(x+1,3,'ice',4)
        if f=='front':
            mid=c.w//2
            for y in range(c.h):
                for x in range(c.w):
                    if abs(x-(c.w-1)/2)<4.4-1.5*y/c.h: c.a[y,x,3]=0
    m.box('chest','body',-4,-.45,-2,4,2.9,2,cape,1.0)
    # 广袖：上窄下张，袖口露深色里与中衣窄袖
    for sd in(1,-1):
        def sl(c,f,sd=sd):
            if f=='top': c.rect(0,0,c.w,c.h,'frost',4.6); return
            if f=='bottom':
                c.rect(0,0,c.w,c.h,'night',.6); c.rect(0,0,c.w,1,'night',3); c.rect(0,c.h-1,c.w,1,'night',3); c.rect(0,0,1,c.h,'night',3); c.rect(c.w-1,0,1,c.h,'night',3); return
            c.cloth('frost',base=4.3,seed=('sl',sd,f),fall=1.2,gather=False)
            H=c.h
            c.rect(0,H-6,c.w,1,'ice',4.2)
            for y,v in((H-5,3.0),(H-4,3.4),(H-3,3.0),(H-2,2.6)): c.rect(0,y,c.w,1,'night',v)
            for x in range(1,c.w,4): c.px(x,H-4,'silver',5); c.px(x+1,H-3,'silver',4.4)
            c.rect(0,H-1,c.w,1,'silver',5)
        m.arm(sd,'chest',-2.4,8.7,.46,sl,flare=1.7,fz=1.35)
        def cuff(c,f):
            c.cloth('night',base=3.2,folds=1,seed='cf',fall=.6) if f not in('top','bottom') else c.rect(0,0,c.w,c.h,'night',1)
            if f not in('top','bottom'): c.rect(0,c.h-1,c.w,1,'ice',4.4)
        m.arm(sd,'chest',7.6,9.3,.34,cuff)
    for sd in(1,-1):
        def cap(c,f):
            if f=='bottom': c.a[...]=0; return
            if f=='top': c.rect(0,0,c.w,c.h,'night',4); c.trim('left' if sd<0 else 'right','silver',1,4.4); return
            for x in range(c.w):
                k=[0,1,2,2,1,0][(x+1)%6]; e=c.h-3+k
                for y in range(e): c.px(x,y,'night',4-.9*y/c.h-(1.1 if (x+1)%6==5 else 0)+(.8 if (x+1)%6==1 else 0))
                c.px(x,e-1,'silver',5.2); c.px(x,e-2,'ice',3.6)
            for x in range(1,c.w-1,6): c.rect(x,2,2,1,'silver',5); c.rect(x,3,2,1,'ice',4)
        m.arm(sd,'chest',-2.85,1.1,.74,cap,out=.15,flare=.2,fz=.12,inn=-.35)
    # 腰封：夜色宽带，冰青细绦，玉璧
    def sash(c,f):
        if f in('top','bottom'): c.rect(0,0,c.w,c.h,'night',4 if f=='top' else 1); return
        c.cloth('night',base=3.3,folds=1,seed=('sa',f),fall=.8); c.rect(0,0,c.w,1,'silver',4.8); c.rect(0,c.h-1,c.w,1,'silver',3.6); c.rect(0,c.h//2,c.w,1,'ice',3.8)
    m.box('chest','body',-4,8.5,-2,4,11.3,2,sash,.9)
    def bi(c,f):
        if f not in('front','back'): c.rect(0,0,c.w,c.h,'ice',2); return
        w,h=c.w,c.h
        for y in range(h):
            for x in range(w):
                r=max(abs(x-(w-1)/2),abs(y-(h-1)/2)); rr=math.hypot(x-(w-1)/2,y-(h-1)/2)
                if rr<w*.56: c.px(x,y,'ice',4.6-(y+x)*.22)
                if rr<1.0: c.px(x,y,'night',1)
    m.box('chest','body',-1.5,8.4,-3.5,1.5,11.4,-3.0,bi)
    # 裳：前后各两片加长，内裾随腿
    def panel(c,f,side=0):
        if f not in('front','back'): c.rect(0,0,c.w,c.h,'frost',3); return
        if f=='back' and side: c.rect(0,0,c.w,c.h,'night',2); return
        c.cloth('frost',base=4.3,seed=('pa',side,f),fall=1.1)
        H=c.h
        for y in range(H):   # 自下往上由冰青过渡回霜白
            if y>H*.72:
                for x in range(c.w):
                    if c.a[y,x,3] and (y>H*.86 or (x+y)%2==0): c.a[y,x,:3]=(c.a[y,x,:3]*.55+R['ice'][4]*.45).astype(np.uint8)
        c.trim('left' if side>0 else 'right','night',2,3.2,'silver',4.6)
        c.trim('bottom','night',3,3.4,'silver',4.8)
        for j,r in enumerate(FLAKE):
            for i,ch in enumerate(r):
                if ch=='1': c.px((2 if side<0 else c.w-7)+i,H-11+j,'silver',5.6)
    m.box('legs','skirt_front_r',-4.75,.2,-.75,-1.0,11.0,-.35,lambda c,f:panel(c,f,-1),flare=(.9,.2,.9,-.7),name='右前裾')
    m.box('legs','skirt_front_l',1.0,.2,-.75,4.75,11.0,-.35,lambda c,f:panel(c,f,1),flare=(.2,.9,.9,-.7),name='左前裾')
    def mid(c,f):
        if f not in('front','back'): c.rect(0,0,c.w,c.h,'night',2); return
        c.cloth('night',base=3.3,seed='mid',folds=2,fall=.8); c.trim('bottom','silver',2,4)
    m.box('legs','skirt_front',-1.7,.2,-.4,1.7,10.6,-.1,mid,flare=(.3,.3,.7,-.5),name='中裾')
    def ribbon(c,f):
        if f not in('front','back'): c.rect(0,0,c.w,c.h,'ice',3); return
        c.cloth('ice',base=4,folds=1,seed='rb',fall=1.4,edge=.6); c.trim('bottom','silver',1,5)
    m.box('legs','skirt_front',-.95,.4,-1.1,-.05,8.6,-.85,ribbon,flare=(.1,.1,.6,-.45)); m.box('legs','skirt_front',.15,.4,-1.1,1.05,7.0,-.85,ribbon,flare=(.1,.1,.5,-.4))
    def back(c,f):
        if f=='front': c.rect(0,0,c.w,c.h,'night',2); return
        if f!='back': c.rect(0,0,c.w,c.h,'frost',3); return
        c.cloth('frost',base=4.0,seed='bk',fall=1.0); H=c.h
        for y in range(int(H*.72),H):
            for x in range(c.w):
                if y>H*.86 or (x+y)%2==0: c.a[y,x,:3]=(c.a[y,x,:3]*.55+R['ice'][4]*.45).astype(np.uint8)
        c.trim('bottom','night',3,3.4,'silver',4.8)
        for k in(2,c.w//2-2,c.w-7):
            for j,r in enumerate(FLAKE):
                for i,ch in enumerate(r):
                    if ch=='1': c.px(k+i,H-11+j,'silver',5.6)
    m.box('legs','skirt_back',-4.75,.2,.35,4.75,11.5,.75,back,flare=(.9,.9,-.8,1.0),name='后裾')
    def side(c,f):
        if f not in('left','right'): c.rect(0,0,c.w,c.h,'frost',2.6); return
        c.cloth('frost',base=3.9,seed='sd',folds=1,fall=1.0); c.trim('bottom','night',3,3.2,'silver',4.6)
    for sd in(1,-1):
        x0,x1=(4.35,4.7) if sd>0 else (-4.7,-4.35)
        m.box('legs','body',x0,10.8,-2.7,x1,21.6,2.7,side,flare=((-.8,.85,.6,.6) if sd>0 else (.85,-.8,.6,.6)),name=f'侧裾{sd}')
        def inn(c,f):
            if f in('top','bottom'): c.rect(0,0,c.w,c.h,'night',1); return
            c.cloth('night',base=2.9,folds=2,seed=('il',f),fall=.6,gather=False)
        m.leg(sd,'legs',-.3,9.9,.36,inn)
        b='left_leg' if sd>0 else 'right_leg'
        def shoe(c,f):
            c.metal('night',3,shine=.5) if f!='top' else c.rect(0,0,c.w,c.h,'night',4)
            if f=='front': c.rect(1,0,c.w-2,1,'silver',5)
            if f in('left','right'): c.rect(0,0,c.w,1,'silver',4)
        m.box('feet',b,-2.5,9.5,-3.2,2.5,11.2,2.5,shoe)
        def tip(c,f):
            c.rect(0,0,c.w,c.h,'frost',5 if f=='top' else 4)
            if f=='front': c.rect(c.w//2-1,1,2,1,'ice',2.6)
        m.box('feet',b,-2.0,9.3,-4.0,2.0,11.2,-3.1,tip,flare=(.3,.3,.2,0))
        m.box('feet',b,-2.65,11.15,-4.2,2.65,12.1,2.65,lambda c,f:c.rect(0,0,c.w,c.h,'sole',5 if f!='bottom' else 2))
        def shaft(c,f):
            if f in('top','bottom'): c.rect(0,0,c.w,c.h,'night',2); return
            c.cloth('frost',base=3.6,folds=1,seed='sh',fall=.8); c.rect(0,0,c.w,1,'silver',4.6)
        m.leg(sd,'feet',7.6,10.2,.46,shaft)
    # —— 头：细银额饰与月冠 ——
    def band(c,f):
        if f in('top','bottom'): c.rect(0,0,c.w,c.h,'silver',3); return
        c.rect(0,0,c.w,1,'silver',5.2); c.rect(0,1,c.w,c.h-1,'silver',2.8)
        for x in range(2,c.w-1,4): c.px(x,0,'ice',4)
    m.box('head','head',-4,-6.9,-4,4,-5.9,4,band,.55)
    def drop(c,f):
        c.rect(0,0,c.w,c.h,'ice',4)
        if f=='front': c.rect(0,0,c.w,1,'silver',5.6); c.px(0,1,'ice',6); c.px(c.w-1,c.h-1,'ice',1.6)
    m.box('head','head',-.6,-7.3,-5.0,.6,-5.1,-4.55,drop)
    def ring(c,f):
        c.metal('silver',3.4,shine=.5)
        if f not in('top','bottom'):
            for x in range(1,c.w-1,3): c.px(x,c.h//2,'night',3)
    m.box('head','head',-2.3,-9.6,-.7,2.3,-8.0,3.3,ring); m.box('head','head',-1.6,-10.6,0,1.6,-9.5,2.6,mtl('night',3.6))
    # 月牙：逐行挤出，角向上
    U=.5
    for j,r in enumerate(CRES):
        i=0
        while i<len(r):
            if r[i]=='.': i+=1; continue
            k=i
            while k<len(r) and r[k]!='.': k+=1
            seg=r[i:k]
            def pc(c,f,seg=seg,j=j):
                for y in range(c.h):
                    for x in range(c.w):
                        o=seg[min(len(seg)-1,x if f!='back' else len(seg)-1-x)] if f in('front','back') else '1'
                        c.px(x,y,'moon' if o=='2' else 'silver',(4.6 if o=='2' else 4.4) if f!='bottom' else 2)
            x0=-3.5+i*U; m.box('head','head',x0,-14.4+j*U,.9,x0+(k-i)*U,-14.4+(j+1)*U,1.7,pc,name='crescent'); i=k
    m.box('head','head',-.5,-12.3,.8,.5,-11.2,1.8,mtl('ice',4.4))
    m.box('head','head',-3.6,-9.1,1.1,3.6,-8.6,1.5,flat('silver',4))
    for sd in(1,-1):
        x=4.75*sd; a,b=sorted((x,x+.45*sd))
        m.box('head','head',a-.1,-6.6,-.5,b+.1,-5.4,.7,mtl('silver',4))
        def tas(c,f):
            if f in('top','bottom'): c.rect(0,0,c.w,c.h,'ice',3); return
            for x in range(c.w): c.rect(x,0,1,c.h,'ice',4.2-(x%2)*1.2)
            c.rect(0,0,c.w,1,'silver',5); c.rect(0,c.h-1,c.w,1,'silver',5.6); c.rect(0,int(c.h*.45),c.w,1,'silver',5)
        m.box('head','head',a+.05,-5.4,-.3,b-.05,.6,.5,tas)
    def rib(c,f): c.cloth('frost',base=4.2,folds=1,seed='rib',fall=1.2,edge=0); c.trim('bottom','night',2,3.4)
    for x,l,rz in((-1.7,6.2,5),(.5,7.6,-5)): m.box('head','head',x,-7.8,4.75,x+1.2,-7.8+l+2,5.0,rib,rot=(10,0,rz),pivot=(x+.6,-7.8,4.8))
    return m
