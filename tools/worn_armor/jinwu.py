"""金乌曜阳（金丹·明光重甲）。"""
from .kit import *
CROW=[".......22.......","......2332......","2.....2332.....2","22...112211...22",".221.11..11.122.","..2211.33.1122..","...221.33.122...","....211111 12....".replace(' ',''),".....111111.....","......1111......",".....1.11.1.....","....1..11..1....","...1...11...1...",".......11......."]
BEAST=["....1331....","..11322311..",".1322222231.","132224422231","322245542223","222245542222","132224422221",".1222222221.","..11222211..","....1111...."]
WING=["..............1.","...........1112.",".........1122233","......1112233322","....11222333221.","..1122233322112.","112233322211223.","1223322112223...",".122211222......","..1112222.......","....11.........."]
def make(slim=False):
    m=Model('jindan_jinwu',slim)
    def under(c,f):
        if f in('top','bottom'): c.rect(0,0,c.w,c.h,'red',2); return
        c.cloth('red',base=3,seed=('u',f),fall=.8)
    m.box('chest','body',-4,-.1,-2,4,12,2,under,.36)
    # 胸甲：玄铁底、金边，左右两面圆护
    def cuir(c,f):
        if f in('top','bottom'): c.rect(0,0,c.w,c.h,'iron',3.4 if f=='top' else .5); return
        if f in('left','right'):
            c.scales('iron','red',base=3.2,cw=3,ch=4); c.rect(0,0,c.w,1,'gold',4); c.rect(0,c.h-2,c.w,1,'gold',4.4); c.rect(0,c.h-1,c.w,1,'gold',2.4); return
        c.metal('iron',2.9,shine=.7)
        W,H=c.w,c.h
        if f=='back':
            c.scales('iron','red',base=3.1,cw=3,ch=4)
            for j,r in enumerate(CROW):
                for i,ch in enumerate(r):
                    if ch!='.': c.px((W-16)//2+i,2+j,'gold',{'1':3.2,'2':4.4,'3':5.6}[ch])
        else:
            c.rect(0,H-7,W,5,'iron',2);
            for y in range(H-7,H-2):
                for x in range(W): c.px(x,y,'iron',2.4+(1.3 if (x+(y%2)*2)%4==0 else -.7 if (x+(y%2)*2)%4==2 else 0))
            c.rect(0,H-8,W,1,'gold',4.6);
            mid=W//2; c.rect(mid-1,0,2 if W%2==0 else 3,H-7,'gold',3.4); c.rect(mid-1,0,1,H-7,'gold',4.6)
        c.rect(0,0,W,1,'gold',5); c.rect(0,1,W,1,'gold',2.6); c.rect(0,0,1,H,'gold',4.2); c.rect(W-1,0,1,H,'gold',3); c.rect(0,H-2,W,1,'gold',4.6); c.rect(0,H-1,W,1,'gold',2.4)
    m.box('chest','body',-4,.1,-2,4,8.9,2,cuir,.72,flare=(.1,.1,.15,.1))
    DISC=["..ggG..",".gsWSd.","gsWSskd","gWSskad","GSskakd",".dskkd.","..ddd.."]
    KD={'G':('gold',5.6),'g':('gold',4.4),'d':('gold',3),'W':('silver',5.6),'S':('silver',4.4),'s':('silver',3.4),'a':('silver',2.2),'k':('silver',2.9)}
    def mirror(c,f):
        for j,r in enumerate(DISC):
            r=r if f=='front' else r[::-1]
            for i,ch in enumerate(r):
                if ch!='.': c.px(i,j,*KD[ch])
    for x in(-3.9,.5): m.box('chest','body',x-.05,1.2,-3.25,x+3.45,4.7,-2.75,mirror,ext=True,name='mirror')
    # 护颈
    def gor(c,f):
        if f=='bottom': c.a[...]=0; return
        c.metal('gold',3.2,shine=.5)
        if f=='front': c.cut(lambda x,y:y>c.h-1-abs(x-(c.w-1)/2)*0 and False)
    m.box('chest','body',-3.2,-.5,-2.75,3.2,.9,2.75,gor,flare=(.5,.5,.25,.25))
    # 袢带与兽首腰扣
    def belt(c,f):
        if f in('top','bottom'): c.rect(0,0,c.w,c.h,'red',4 if f=='top' else 1); return
        c.cloth('red',base=3.5,folds=1,seed=('b',f),fall=.9); c.rect(0,0,c.w,1,'gold',4.8); c.rect(0,c.h-1,c.w,1,'gold',3.2)
        if f!='front':
            for x in range(2,c.w-2,5): c.rect(x,1,2,c.h-2,'gold',3.6)
    m.box('chest','body',-4,8.7,-2,4,11.2,2,belt,1.0)
    def beast(c,f):
        if f not in('front','back'): c.rect(0,0,c.w,c.h,'gold',3 if f!='top' else 5); return
        c.a[...]=0
        for j,r in enumerate(BEAST):
            for i,ch in enumerate(r):
                if ch!='.': c.px(i,j,*{'1':('gold',2.2),'2':('gold',3.7),'3':('gold',5.4),'4':('red',2.6),'5':('red',4.6)}[ch])
        c.px(5,4,'red',6)
    m.box('chest','body',-3,7.5,-3.75,3,12.5,-3.05,beast,ext=True)
    # 披膊三层：自上而下叠压，外张
    for sd in(1,-1):
        def sl(c,f,sd=sd):
            if f in('top','bottom'): c.rect(0,0,c.w,c.h,'red',3.6 if f=='top' else .5); return
            c.cloth('red',base=3.4,seed=('s',sd,f),fall=1.3,gather=False)
        m.arm(sd,'chest',-2.36,6.2,.38,sl,flare=.3,fz=.25)
        outer='left' if sd>0 else 'right'
        def lame(c,f,sd=sd):
            if f=='bottom': c.rect(0,0,c.w,c.h,'iron',.4); return
            if f=='top': c.metal('gold',3.6,shine=.5); return
            c.scales('iron','red',base=3.4,cw=3,ch=4); c.rect(0,c.h-2,c.w,1,'gold',4.8); c.rect(0,c.h-1,c.w,1,'gold',2.6); c.rect(0,0,1,c.h,'gold',3.6); c.rect(c.w-1,0,1,c.h,'gold',3)
        def capl(c,f,sd=sd):
            if f=='bottom': c.rect(0,0,c.w,c.h,'iron',.4); return
            c.metal('gold',3.3 if f!='top' else 4.2,shine=.45)
            if f!='top':
                c.rect(1,c.h-2,c.w-2,1,'red',3.4)
                if f==outer:
                    k=(c.w-4)//2; c.rect(k,1,4,2,'red',4); c.px(k+1,1,'gold',6); c.px(k,0,'gold',6)
        m.arm(sd,'chest',.6,3.4,.70,lame,out=.15,flare=.45,fz=.25,inn=-.1)
        m.arm(sd,'chest',-1.5,1.3,.95,lame,out=.35,flare=.55,fz=.3,inn=-.2)
        m.arm(sd,'chest',-3.15,-.9,1.1,capl,out=.45,flare=.7,fz=.3,inn=-.3)
        def brace(c,f):
            if f in('top','bottom'): c.rect(0,0,c.w,c.h,'gold',4 if f=='top' else .6); return
            c.metal('iron',3.2,shine=.5); c.rect(0,0,c.w,1,'gold',5); c.rect(0,1,c.w,1,'gold',2.8); c.rect(0,c.h-1,c.w,1,'gold',2.8); c.rect(0,c.h-2,c.w,1,'gold',4.8)
            if f==outer:
                k=c.w//2;
                for y in range(3,c.h-3): w=1 if y in(3,c.h-4) else 2; c.rect(k-w,y,2*w,1,'gold',4.6-(y%2)*.8)
                c.rect(k-1,c.h//2,2,1,'red',4.6)
        m.arm(sd,'chest',4.9,8.9,.66,brace,flare=.1,fz=.08)
        m.arm(sd,'chest',8.8,9.3,.4,flat('red',2.6))
    # 披风：上段随背，下段随后摆
    def cloak(c,f,low=False):
        if f=='front': c.rect(0,0,c.w,c.h,'red',1.2); return
        if f!='back': c.rect(0,0,c.w,c.h,'red',2.6); return
        c.cloth('red',base=3.6 if not low else 2.9,folds=4,seed='ck',fall=.7 if not low else .9,edge=.4)
        c.rect(0,0,1,c.h,'gold',4); c.rect(c.w-1,0,1,c.h,'gold',3)
        if low:
            c.trim('bottom','gold',3,3.6);
            for x in range(1,c.w-1,4): c.rect(x,c.h-3,2,1,'red',3.6)
    m.box('chest','body',-3.4,.9,2.95,-1.4,2.3,3.5,mtl('gold',4)); m.box('chest','body',1.4,.9,2.95,3.4,2.3,3.5,mtl('gold',4))
    m.box('chest','body',-4.2,1.4,3.1,4.2,10.8,3.4,cloak,flare=(.35,.35,-.3,.35),name='披风上段')
    m.box('chest','skirt_back',-4.55,.1,.95,4.55,9.6,1.25,lambda c,f:cloak(c,f,True),flare=(.7,.7,-.5,.6),name='披风下段')
    # 战裙：中片鹘尾在前，左右膝裙挂腿
    def tail(c,f):
        if f not in('front','back'): c.rect(0,0,c.w,c.h,'gold',3); return
        c.cloth('red',base=3.4,folds=1,seed='tl',fall=.9); W,H=c.w,c.h
        for y in range(H):
            k=max(0,y-(H-4));
            for x in range(W):
                d=min(x,W-1-x)-k
                if d<0: c.a[y,x,3]=0
                elif d==0 or y==H-1: c.px(x,y,'gold',4.6)
                elif d==1: c.px(x,y,'gold',2.4)
        for y in range(3,H-6,5): c.rect(W//2-1,y,2,2,'gold',4.4); c.px(W//2-1,y,'gold',6)
    m.box('legs','skirt_front',-1.7,.3,-1.0,1.7,8.6,-.65,tail,flare=(.1,.1,.3,-.2),name='鹘尾',ext=True)
    for sd in(1,-1):
        b='left_leg' if sd>0 else 'right_leg'
        def tass(c,f):
            if f in('top','bottom'): c.rect(0,0,c.w,c.h,'iron',3 if f=='top' else .5); return
            c.scales('iron','red',base=3.3,cw=3,ch=4); c.rect(0,0,c.w,1,'gold',3); c.rect(0,c.h-2,c.w,1,'gold',4.8); c.rect(0,c.h-1,c.w,1,'gold',2.6); c.rect(0,0,1,c.h,'gold',4); c.rect(c.w-1,0,1,c.h,'gold',3)
        a,bx=((-1.9,2.75) if sd>0 else (-2.75,1.9))
        m.box('legs',b,a,-.9,-2.75,bx,3.2,2.75,tass,flare=((0,.35,.3,.25) if sd>0 else (.35,0,.3,.25)))
        m.box('legs',b,a+(0 if sd>0 else .25),2.9,-2.6,bx-(.25 if sd>0 else 0),6.0,2.6,tass,flare=((0,.35,.3,.25) if sd>0 else (.35,0,.3,.25)))
        def tr(c,f):
            if f in('top','bottom'): c.rect(0,0,c.w,c.h,'red',2); return
            c.cloth('red',base=2.6,seed=('tr',f),fall=.6,gather=False)
        m.leg(sd,'legs',-.3,8,.34,tr)
        def greave(c,f):
            if f in('top','bottom'): c.rect(0,0,c.w,c.h,'gold',4 if f=='top' else .6); return
            c.metal('iron',3,shine=.45); c.rect(0,0,c.w,1,'gold',5); c.rect(0,1,c.w,1,'gold',2.6)
            if f=='front':
                k=c.w//2; c.rect(k-1,0,2,c.h,'gold',4.2); c.rect(k-1,0,1,c.h,'gold',5.2); c.rect(k-3,1,6,3,'gold',3.8); c.rect(k-1,1,2,2,'red',4.6)
            if f=='back':
                for y in(3,7): c.rect(0,y,c.w,1,'leather',3.6)
        m.leg(sd,'feet',6.2,11.2,.58,greave)
        def foot(c,f):
            if f in('top',): c.scales('iron',base=4,cw=3,ch=3); c.rect(0,c.h-2,c.w,2,'gold',4.6); return
            c.metal('iron',3,shine=.5)
            if f=='front': c.rect(0,0,c.w,c.h,'gold',3.6); c.rect(0,0,c.w,1,'gold',5.4)
            else: c.rect(0,c.h-1,c.w,1,'gold',3)
        m.box('feet',b,-2.62,9.8,-3.9,2.62,11.3,2.62,foot,flare=(0,0,.2,0))
        m.box('feet',b,-2.72,11.25,-4.15,2.72,12.1,2.72,flat('iron',1.4))
    # —— 兜鍪 ——
    def dome(c,f):
        if f=='bottom': c.a[...]=0; return
        c.metal('iron',3.2 if f!='top' else 4,shine=.4)
        if f=='top': c.rect(c.w//2-1,0,2,c.h,'gold',4.4)
        elif f in('front','back'): k=c.w//2; c.rect(k-1,0,2,c.h,'gold',4.6); c.rect(k-1,0,1,c.h,'gold',5.4)
        else:
            for x in(c.w//4,c.w//2,3*c.w//4): c.rect(x,0,1,c.h,'iron',1); c.rect(x+1,0,1,c.h,'iron',5)
    m.box('head','head',-4,-8.95,-4,4,-6.4,4,dome,.86); m.box('head','head',-3.6,-10.1,-3.6,3.6,-8.9,3.6,dome,flare=(.9,.9,.9,.9))
    def brow(c,f):
        if f in('top','bottom'): c.rect(0,0,c.w,c.h,'gold',4 if f=='top' else 1); return
        c.metal('gold',3.4,edge=False); c.rect(0,0,c.w,1,'gold',5.4); c.rect(0,c.h-1,c.w,1,'gold',1.8)
        for x in range(2,c.w-1,4): c.px(x,c.h//2,'red',4)
    m.box('head','head',-4,-6.9,-4,4,-5.7,4,brow,1.0)
    def plate(c,f):
        if f not in('front','back'): c.rect(0,0,c.w,c.h,'gold',4); return
        W,H=c.w,c.h; c.metal('gold',3.8,edge=False)
        for y in range(H):
            for x in range(W):
                d=abs(x-(W-1)/2)
                if d>W/2-.4-max(0,(H*.35-y))*.8 or d>W/2-.4-max(0,(y-H*.55))*1.1: c.a[y,x,3]=0
        c.rect(W//2-1,H//2-1,2,2,'red',4.6); c.px(W//2-1,H//2-1,'red',6)
    m.box('head','head',-2.0,-9.0,-5.45,2.0,-5.0,-5.05,plate,ext=True)
    # 顿项：两侧与后颈的札甲帘，正脸敞开
    def nape(c,f):
        if f in('top','bottom','front'): c.a[...]=0; return
        c.scales('iron','red',base=3.4,cw=3,ch=4); c.rect(0,c.h-2,c.w,1,'gold',4.8); c.rect(0,c.h-1,c.w,1,'gold',2.6)
        if f in('left','right'):
            W,H=c.w,c.h
            for y in range(H):
                for x in range(W):
                    fx=x if f=='left' else W-1-x     # fx 自脸侧向后
                    lim=int(W*.30)+max(0,y-H*.55)*.7
                    if fx<lim: c.a[y,x,3]=0
                    elif fx<lim+1: c.px(x,y,'gold',4.4)
    m.box('head','head',-4,-5.8,-4,4,-.3,4,nape,.92,flare=(.35,.35,0,.6))
    # 凤翅：贴耳后扬起，单片带厚度
    for sd in(1,-1):
        def wing(c,f,sd=sd):
            if f not in('left','right'): c.a[...]=0; return
            c.a[...]=0
            for j,r in enumerate(WING):
                rr=r if f=='left' else r[::-1]
                for i,ch in enumerate(rr):
                    if ch!='.': c.px(i,j,'gold',{'1':2.4,'2':4.0,'3':5.4}[ch])
        x=5.05*sd
        for k in(0,.22):
            a=x+k*sd; m.box('head','head',a-.02,-11.2,-1.6,a+.02,-5.7,6.4,wing,rot=(0,sd*14,sd*8),pivot=(x,-6.5,-1.5),only=('left','right'))
    # 缨：金座红缨向后倒
    m.box('head','head',-.9,-11.2,-.9,.9,-10.0,.9,mtl('gold',4),flare=(.3,.3,.3,.3)); m.box('head','head',-.45,-12.6,-.45,.45,-11.1,.45,mtl('gold',4.4))
    def pl(c,f):
        for x in range(c.w):
            for y in range(c.h): c.px(x,y,'red',4.4-(x%2)*1.2-1.2*y/c.h+(1 if f=='top' else 0))
    for (y0,y1,z0,z1,w) in((-14.0,-12.4,-.7,1.6,.75),(-13.9,-11.4,1.4,3.2,.9),(-13.0,-9.6,3.0,4.5,.8),(-11.2,-7.4,4.3,5.5,.6)): m.box('head','head',-w,y0,z0,w,y1,z1,pl)
    return m
