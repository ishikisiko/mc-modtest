"""玄铁甲、墨青巡霄、青铜听雨、赤霞护道。"""
from .wear import *
mk('steel','#8494a4'); mk('slate','#4b6078'); mk('slateD','#2c3a4c')
def xuantie(slim=False):
    m=W('xuantie',slim)
    m.torso(cl('slate',3.3,'t')); m.cross('linen',3.0,long=5.0,w=1.0)
    m.torso(sc('iron','leather',3.7,'steel'),.74,y0=1.9,y1=8.9,flare=(.1,.1,.1,.1))
    for x in(-3.3,1.9):
        m.box('chest','body',x,-.35,-2.95,x+1.4,3.0,-2.7,me('leather',3,post=lambda c,f:f=='front' and c.px(c.w//2,c.h-3,'steel',5.4)))
        m.box('chest','body',x,-.5,-2.95,x+1.4,.0,2.95,flat('leather',3.6)); m.box('chest','body',x,-.35,2.7,x+1.4,3.0,2.95,me('leather',2.6))
    m.box('chest','body',-2.3,.2,2.3,2.3,2.4,2.72,sc('iron','leather',3.6,'steel'))
    m.belt(me('leather',2.9,rim=None,post=lambda c,f:(f not in('top','bottom')) and [c.rect(0,0,c.w,1,'leather',4.6)]+[c.px(x,c.h//2,'steel',4.8) for x in range(2,c.w-1,4)]),8.9,11,.92)
    m.art('chest','body',0,8.6,-3.35,["..222..",".23332.","2311122","2311122",".22212.","..111.."],K('steel'),th=.5)
    for sd in(1,-1):
        m.arm(sd,'chest',-2.36,6.2,.4,cl('slate',3.4,('s',sd),gather=False,bend=.75),flare=.2,fz=.15)
        m.arm(sd,'chest',-1.2,1.6,.78,sc('iron','leather',3.7,'steel'),out=.2,flare=.35,fz=.2,inn=-.1)
        m.arm(sd,'chest',-2.9,-.7,.95,me('iron',3.6,rim='steel'),out=.35,flare=.5,fz=.25,inn=-.25)
        m.arm(sd,'chest',4.8,8.7,.64,me('iron',3.4,rim='steel',post=lambda c,f:f in('front','back','left','right') and [c.rect(0,c.h//2,c.w,1,'leather',3.4),c.rect(0,c.h//2+1,c.w,1,'iron',1)]))
        m.arm(sd,'chest',8.6,9.2,.42,flat('linen',2.6))
    # 布裙在内，铁叶裙在外
    sk=dict(bot=[('leather',4.2),('leather',2.6)])
    m.skirt('l',-.2,4.4,8,cl('slate',3.2,'fl',cut=None,lining='slateD',**sk)); m.skirt('r',-4.4,.2,8,cl('slate',3.2,'fr',lining='slateD',**sk)); m.skirt('b',-4.5,4.5,8.6,cl('slate',3.0,'bk',face='back',lining='slateD',**sk))
    for sd in(1,-1): m.skirt('l' if sd>0 else 'r',*((.75,4.55) if sd>0 else(-4.55,-.75)),5.6,sc('iron','leather',3.7,'steel'),o=.32,fl=.2,F=.35)
    m.skirt('b',-4.5,4.5,5.6,sc('iron','leather',3.5,'steel'),o=.32,F=.3)
    for sd in(1,-1):
        x=(1.9,2.85) if sd>0 else(-2.85,-1.9); m.box('legs','left_leg' if sd>0 else 'right_leg',x[0],-.7,-2.0,x[1],4.4,2.0,sc('iron','leather',3.5,'steel'),flare=((0,.3,.2,.2) if sd>0 else(.3,0,.2,.2)))
    m.legs(cl('slateD',3.3,'tr',gather=False),y1=8)
    m.shoes(me('leather',2.7,post=lambda c,f:f not in('top','bottom') and [c.rect(0,0,c.w,1,'steel',4)]+[c.rect(0,y,c.w,1,'leather',4.6) for y in(4,7)]),me('leather',2.8),'iron',1.6,top=6.2,tip=me('iron',3.6,post=lambda c,f:f=='top' and c.rect(0,0,c.w,1,'steel',4.6)))
    def shell(c,f):
        if f=='bottom': c.a[...]=0; return
        c.metal('iron',3.7 if f!='top' else 4.4,shine=.4)
        if f in('front','back'): c.rect(c.w//2-1,0,2,c.h,'steel',3.8); c.rect(c.w//2-1,0,1,c.h,'steel',5)
        elif f!='top':
            for x in(c.w//3,2*c.w//3): c.rect(x,0,1,c.h,'iron',1.2); c.rect(x+1,0,1,c.h,'steel',3.4)
    m.helm(shell,me('steel',3.2,post=lambda c,f:f not in('top','bottom') and [c.px(x,c.h//2,'iron',2) for x in range(1,c.w,4)]),sc('iron','leather',3.7,'steel',sides=False),ny=-.9)
    m.box('head','head',-.8,-10.9,-.8,.8,-9.9,.8,me('steel',3.4),flare=(.35,.35,.35,.35)); m.box('head','head',-.35,-12.4,-.35,.35,-10.8,.35,me('steel',4))
    m.art('head','head',0,-7.9,-5.45,[".2332.","223322","211112",".2..2."],K('steel'),th=.45)
    for sd in(1,-1): m.box('head','head',*sorted((4.45*sd,4.95*sd))[:1],-6.0,-4.6,sorted((4.45*sd,4.95*sd))[1],-1.6,-2.4,me('iron',3.6,rim='steel'))
    return m

mk('mo','#356e79',shadow='#0c1030'); mk('moD','#1f3d4a',shadow='#0c0a26'); mk('qingl','#8fd0c8')
# 如意云、海水江崖
YUN=["....1111....","...122221...","..12....21..","..12.11.21..",".112.12.211.","12.12..21.21","12..1..1..21","12.21..12.21",".122.33.221.","..1..33..1..",".....33.....","....3113....",".....11....."]
RY=["...2222...","..23..32..",".23.44.32.",".2.4..4.2.",".22.22.22.","2..2332..2","2.33..33.2",".22.22.22.","....22...."]
WAVE=["......1.........","...1.111...1....","..1111111.111...",".11122211112111.","1122ab2211221122","22ab11ab22ab22ab","ab11..11ab11ab11"]
def wave(c,f):
    if f in('top','bottom'): return
    H=c.h
    for j,r in enumerate(WAVE):
        for x in range(c.w):
            ch=r[(x+(0 if f=='front' else 5))%16]; y=H-10+j
            if ch in '12ab' and 0<=y<H and c.a[y,x,3]: c.px(x,y,*{'1':('qingl',2.6),'2':('silver',4.6),'a':('silver',5.6),'b':('qingl',3.8)}[ch])
def moqing(slim=False):
    m=W('qi_moqing',slim); S1=[('silver',5.0),('silver',2.8)]
    # 曳撒式长身劲装：窄身窄袖，过肩银云，下身马面褶
    m.torso(cl('mo',3.4,'t',folds=2,emb=[('back',YUN,{'1':('silver',5),'2':('silver',3),'3':('qingl',4)},'c',4)])); m.cross('linen',4.0,long=9.4,w=1.0,edge='silver')
    # 飞肩：两层布片向外挑起，银边
    for sd in(1,-1):
        m.arm(sd,'chest',-2.38,6.0,.38,cl('mo',3.5,('s',sd),gather=False,bend=.72,folds=1),flare=.1,fz=.08)
        for k,(y0,y1,inf,out,ro) in enumerate(((-1.55,.7,.62,.35,-6),(-2.75,-.75,.86,1.15,-13))):
            m.arm(sd,'chest',y0,y1,inf,cl('moD' if k==0 else 'mo',3.6,('w',k),folds=1,fall=.6,bot=S1),out=out,flare=.25,fz=.12,inn=-.2,rot=(0,0,ro*sd),pivot=(0,y0,0))
        def brace(c,f,sd=sd):
            if f in('top','bottom'): c.rect(0,0,c.w,c.h,'moD',3); return
            c.metal('moD',3.4,shine=.5); c.rect(0,0,c.w,1,'silver',5); c.rect(0,1,c.w,1,'silver',2.6); c.rect(0,c.h-1,c.w,1,'silver',4.6)
            if f==('left' if sd>0 else 'right'):
                k=c.w//2; c.rect(k-2,2,4,c.h-4,'silver',4.2); c.rect(k-2,2,1,c.h-4,'silver',5.6); c.rect(k-1,3,2,c.h-6,'mo',2.4); c.rect(k-1,c.h//2,2,1,'qingl',5)
            else:
                for y in range(3,c.h-2,2): c.rect(0,y,c.w,1,'moD',1.2)
        m.arm(sd,'chest',4.4,8.8,.58,brace); m.arm(sd,'chest',8.7,9.3,.4,flat('linen',4))
    # 高腰封加细银带
    m.belt(cl('moD',3.4,'bt',folds=1,fall=.5,topr=[('silver',4.8)]),7.4,11.1,.80)
    m.belt(me('silver',3.6,post=lambda c,f:f not in('top','bottom') and [c.px(x,1,'moD',1.5) for x in range(1,c.w,3)]),9.3,10.4,.98)
    m.art('chest','body',0,8.7,-3.4,["..2332..",".23aa32.","23abba32","23abba32",".23aa32.","..2222.."],{**K('silver'),'a':('jade',3),'b':('jade',5)},th=.5)
    # 马面裙：前片左右各随一腿，下缘海水江崖
    P_=dict(step=3,bot=[('silver',5),('silver',3)],lining='moD')
    m.skirt('l',-1.6,4.45,10.0,pleat('mo',3.5,seed='l',plain=(0,.5),post=wave,**P_),o=.06,fx=(0,.8),F=.7); m.skirt('r',-4.45,.6,10.0,pleat('mo',3.4,seed='r',plain=(.6,1),post=wave,**P_),o=-.28,fx=(.8,0),F=.7)
    m.skirt('b',-4.5,4.5,10.3,pleat('mo',3.2,face='back',seed='b',plain=(.36,.64),post=wave,**P_),F=.8,fl=.8); m.sides(10.2,pleat('mo',3.2,seed='sd',post=wave,**P_),fl=.75,F=.7)
    # 腰牌
    m.box('legs','skirt_front_l',2.75,.3,-1.0,3.05,2.2,-.8,flat('silver',4)); m.art('legs','skirt_front_l',2.9,2.0,-1.25,["2332","3aa3","3aa3","2332",".22."],{**K('silver'),'a':('moD',2)},th=.35)
    m.box('legs','skirt_front_l',2.55,4.4,-1.15,3.25,7.4,-.95,lambda c,f:[c.rect(x,0,1,c.h,'qingl',4.2-1.3*(x%2)) for x in range(c.w)])
    m.legs(cl('moD',3.2,'tr',gather=False),y1=8)
    m.shoes(cl('moD',3.4,'bs',folds=1,topr=[('silver',4.8),('silver',2.6)]),me('moD',3.2,post=lambda c,f:f=='front' and c.rect(0,0,c.w,1,'silver',4.4)),'sole',4.6,top=5.8,toe=-3.5)
    # 束发银冠：云翅冠身、长簪、两条长飘带；额前只有一道细墨带
    m.band(lambda c,f:c.rect(0,0,c.w,c.h,'moD',3.2) if f not in('front',) else [c.rect(0,0,c.w,c.h,'moD',3.4)],-7.2,-6.4,.53)
    m.art('head','head',0,-8.0,-4.85,["..33..",".3aa3.","33aa33",".2332."],{**K('silver'),'a':('jade',4.6)},th=.35)
    m.box('head','head',-1.45,-10.9,-.1,1.45,-8.2,2.7,cl('moD',3.6,'wr',folds=1),flare=(.2,.2,.2,.2)); m.box('head','head',-1.9,-9.0,-.55,1.9,-8.0,3.15,me('silver',3.6))
    m.art('head','head',0,-12.3,-.75,[".....33.....","....3443....","3...3443...3","33.234432.33","233223322332",".2322222232.","..23333332..","...222222..."],K('silver'),th=.5)
    m.box('head','head',-3.3,-10.1,1.1,3.3,-9.7,1.5,flat('silver',4.4))
    rb=cl('mo',4.0,'rb',folds=1,fall=1.2,cut=slant(3),bot=[('silver',5)],lining='moD'); m.ribbons(rb,((-.9,11,7),(.9,12.5,-6)),y=-8.6,z=3.2,w=1.3,tilt=16)
    return m

mk('cel','#86b8aa'); mk('celD','#41706c'); mk('bronze','#b08751',shadow='#201020'); mk('straw','#c2a765',shadow='#2a1a10'); mk('strawD','#8d7a45',shadow='#1c1410'); mk('plum','#75506a')
def rain(n):
    def post(c,f):
        if f in('top','bottom'): return
        g=rng('rain',n,c.w,c.h)
        for _ in range(int(c.w*c.h/42)):
            x,y=int(g.integers(1,max(2,c.w-1))),int(g.integers(0,max(1,c.h-8)))
            for k in range(3):
                if y+k<c.h and c.a[y+k,x,3]: c.px(x,y+k,'cel',5.6 if k==2 else 4.8)
        for x in range(c.w):      # 下摆涟漪
            for k,(p,v) in enumerate(((7,3.4),(5,2.6))):
                y=c.h-p-(1 if (x//3)%4==k*2 else 0)
                if 0<=y<c.h and (x//3)%4 in(k*2,k*2+1) and c.a[y,x,3]: c.px(x,y,'celD',v)
    return post
def thatch(ramp,seed,base=3.4,jag=3):
    def paint(c,f):
        if f=='bottom': c.a[...]=0; return
        g=rng('th',seed,f)
        for x in range(c.w):
            v=base+g.uniform(-1,1.1); e=c.h-int(g.integers(0,jag+1)) if f!='top' else c.h
            for y in range(e): c.px(x,y,ramp,v+(.9 if y<2 else 0)-1.2*y/c.h+(.5 if (y+x*3)%5==0 else 0))
        if f!='top': c.rect(0,1,c.w,1,'bronze',2.2)
    return paint
def tingyu(slim=False):
    m=W('qi_tingyu',slim)
    m.torso(cl('cel',3.5,'t',folds=2)); m.cross('linen',4.2,long=8.6,w=1.35,edge='plum')
    for sd in(1,-1):
        m.arm(sd,'chest',-2.4,8.5,.46,cl('cel',3.7,('s',sd),gather=False,bend=.5,bot=[('bronze',4.6),('plum',3.2),('plum',2.6),('linen',4.6)],post=None),flare=1.5,fz=1.1)
        m.arm(sd,'chest',7.4,9.3,.36,cl('linen',3.6,'cf',folds=1))
        m.arm(sd,'chest',-1.2,3.0,.82,thatch('strawD',('a2',sd),3.2),out=.2,flare=.8,fz=.55,inn=-.2); m.arm(sd,'chest',-2.95,.8,.98,thatch('straw',('a1',sd),3.6),out=.3,flare=.9,fz=.55,inn=-.3)
    # 蓑衣披肩，前襟敞开
    def open_(p,w0,w1):
        def paint(c,f):
            p(c,f)
            if f in('front','top'):
                for y in range(c.h):
                    for x in range(c.w):
                        g=w0+(w1-w0)*(y/c.h) if f=='front' else (w0 if y>c.h*.6 else 0)
                        if abs(x-(c.w-1)/2)<g: c.a[y,x,3]=0
        return paint
    m.box('chest','body',-4,1.6,-2,4,6.6,2,open_(thatch('strawD','b2',3.2),5.0,6.6),.98,flare=(.5,.5,.5,.7)); m.box('chest','body',-4,-.5,-2,4,3.8,2,open_(thatch('straw','b1',3.6),3.6,5.4),1.12,flare=(.5,.5,.5,.6))
    m.belt(cl('celD',3.4,'bt',folds=1,topr=[('bronze',4.6)],bot=[('bronze',3.4)]),8.9,11.1,.92)
    # 温铜雨窗：铜框内嵌青瓷
    m.art('chest','body',0,8.4,-3.4,["33333333","3a2aa2a3","32222223","3a2aa2a3","32222223","3a2aa2a3","22222222"],{'3':('bronze',4.8),'2':('bronze',2.8),'a':('cel',5)},U=.45,th=.5)
    g=dict(bot=[('bronze',4.6),('celD',2.8),('celD',3.4)],lining='celD')
    m.skirt('l',.7,4.6,10.6,cl('cel',3.6,'l',post=rain('l'),sl=[('bronze',4.4),('linen',4.6)],**g),fx=(.1,.9),F=.9,o=.05); m.skirt('r',-4.6,-.7,10.6,cl('cel',3.6,'r',post=rain('r'),sr=[('bronze',4.4),('linen',4.6)],**g),fx=(.9,.1),F=.9,o=.05)
    m.skirt('f',-1.5,1.5,10.2,cl('linen',3.8,'m',folds=1,bot=[('plum',3.4),('plum',2.4)]),o=-.28,F=.7,fl=.4)
    m.skirt('b',-4.6,4.6,11,cl('cel',3.3,'b',face='back',post=rain('b'),**g),F=1,fl=.9); m.sides(10.9,cl('cel',3.3,'sd',post=rain('s'),**g),fl=.85,F=.9)
    m.box('legs','skirt_front',-.4,.4,-.75,.4,6.0,-.55,cl('plum',3.6,'rb',folds=1,bot=[('bronze',5)]))
    m.legs(cl('celD',3,'tr',gather=False),y1=9.6)
    m.shoes(cl('linen',3.6,'sk',folds=1),me('celD',3.4,post=lambda c,f:f=='top' and c.rect(0,0,c.w,2,'bronze',4)),'leather',3.2,top=7.4,infl=.44,tip=me('bronze',3.6))
    # 斗笠：四层外张，竹篾环纹，铜顶铜沿，两侧垂珠
    def weave(k):
        def paint(c,f):
            if f=='bottom':
                for y in range(c.h):
                    for x in range(c.w): c.px(x,y,'strawD',1.6+.8*((x+y)%3==0))
                return
            for y in range(c.h):
                for x in range(c.w):
                    v=3.6-.9*y/max(1,c.h)+(.9 if (x+(y//2)*2)%4==0 else 0)-(.9 if (x+(y//2)*2)%4==2 else 0); c.px(x,y,'straw',v)
            if f=='top': return
            c.rect(0,c.h-1,c.w,1,'bronze' if k==3 else 'strawD',4.4 if k==3 else 1.8)
            if k==3: c.rect(0,c.h-2,c.w,1,'bronze',2.6)
        return paint
    for k,(a,y0,y1,fl) in enumerate(((.7,-13.0,-11.5,1.5),(2.2,-11.5,-10.0,1.9),(4.1,-10.0,-8.6,2.0),(6.1,-8.6,-7.4,2.0))): m.box('head','head',-a,y0,-a,a,y1,a,weave(k),flare=(fl,)*4)
    m.box('head','head',-.55,-13.9,-.55,.55,-12.9,.55,me('bronze',4),flare=(.3,.3,.3,.3))
    for sd in(1,-1):
        for z,L in((-5.6,3),(-2.6,2),(.6,2.6),(3.8,1.8)):
            x=7.7*sd; m.box('head','head',x-.1,-7.4,z-.1,x+.1,-7.4+L,z+.1,flat('bronze',3)); m.box('head','head',x-.35,-7.4+L,z-.35,x+.35,-6.7+L,z+.35,me('cel',4.4))
        x=4.6*sd; m.box('head','head',min(x,x+.25*sd),-7.6,-1.6,max(x,x+.25*sd),1.6,-.4,cl('celD',3.8,'tie',folds=1,edge=0) if False else cl('celD',3.8,'tie',folds=1,bot=[('bronze',5)]))
    return m

mk('cop','#c4603c',shadow='#28081c'); mk('wine','#7d2b48',shadow='#1a0626'); mk('ivo','#e6d5ae',shadow='#4a2030'); mk('xia','#f0994a',shadow='#7a1c28')
DAWN=["1.....1.....1","1..1..1..1..1",".1..1.2.1..1.","..1..222..1..","1..12333211..",".1.2344432.1.","..223444322..","2223344433222"]
def chixia(slim=False):
    m=W('qi_chixia',slim)
    m.torso(cl('ivo',3.5,'t'));
    def plate(c,f):
        c.metal('cop',3.4 if f!='top' else 4.4,shine=.55)
        if f in('top','bottom'): return
        if f in('front','back'):
            art(c,DAWN,K('gold'),'c',c.h-13); c.rect(c.w//2-(c.w%2==0),0,2 if c.w%2==0 else 1,3,'cop',5)
            for x in range(c.w): c.px(x,c.h-5,'gold',4.6); c.px(x,c.h-4,'cop',1.4)
        c.rect(0,0,c.w,1,'gold',5); c.rect(0,1,c.w,1,'gold',2.6); c.rect(0,c.h-1,c.w,1,'gold',2.6); c.rect(0,c.h-2,c.w,1,'gold',4.8)
    m.torso(plate,.74,y0=.9,y1=8.6,flare=(.12,.12,.2,.15))
    for sd in(1,-1):
        # 灯笼袖：肘部最宽，腕上收进铜护臂
        m.arm(sd,'chest',-2.38,2.6,.42,cl('ivo',3.7,('u',sd),gather=False),flare=.55,fz=.45); m.arm(sd,'chest',2.6,5.8,.9,cl('ivo',3.3,('v',sd),folds=2),out=.05,flare=-.4,fz=-.35,inn=.42)
        def dome(c,f):
            if f=='bottom': c.rect(0,0,c.w,c.h,'cop',.4); return
            c.metal('cop',3.7 if f!='top' else 4.7,shine=.4)
            if f!='top':
                c.rect(0,c.h-2,c.w,1,'gold',5); c.rect(0,c.h-1,c.w,1,'gold',2.6)
                k=c.w//2;
                for i in range(3): c.rect(k-1-i,c.h-4-i,1,1,'gold',4.6); c.rect(k+i,c.h-4-i,1,1,'gold',4.6)
        m.arm(sd,'chest',-3.3,-.1,1.0,dome,out=.45,flare=.55,fz=.35,inn=-.25); m.arm(sd,'chest',-3.75,-3.2,.35,me('gold',4),out=.1,inn=-.6)
        m.arm(sd,'chest',5.1,8.9,.64,me('cop',3.5,rim='gold',post=lambda c,f:f not in('top','bottom') and [c.rect(c.w//2-1,3,2,c.h-6,'gold',3.6),c.rect(c.w//2-1,3,1,c.h-6,'gold',5)]))
        m.arm(sd,'chest',8.8,9.3,.4,flat('wine',3.6))
    m.belt(cl('wine',3.4,'bt',folds=1,fall=.6,topr=[('gold',4.8)],bot=[('gold',3.6)]),8.5,11,.95)
    m.art('chest','body',0,8.3,-3.45,["..2332..",".23aa32.","23abba32","23abba32",".23aa32.","..2222.."],{**K('gold'),'a':('xia',3.4),'b':('xia',5.6)},th=.55)
    # 霞帔长巾：绕颈一圈，两尾拖在身后，由绛红渐变到橙霞
    m.box('chest','body',-3.9,-1.0,-3.3,3.9,1.5,3.6,lambda c,f:(cl('wine',4,'sc',folds=2,fall=1.2)(c,f),f=='top' and c.a.__setitem__((slice(3,c.h-3),slice(3,c.w-3),3),0)),flare=(.4,.4,.35,.3))
    tail=cl('wine',3.8,'tl',folds=1,fall=.8,mix=('xia',.45,3.8),cut=slant(4),bot=[('gold',5)])
    m.box('chest','body',-3.0,.9,3.7,-.6,17.5,4.0,tail,rot=(17,0,5),pivot=(-1.8,.9,3.7)); m.box('chest','body',.5,.9,3.8,2.9,14.6,4.1,tail,rot=(23,0,-7),pivot=(1.7,.9,3.7))
    # 前短后长：前面尖角护襜，后面燕尾长裾
    g=dict(lining='wine')
    m.skirt('f',-2.2,2.2,7.6,cl('wine',3.6,'f',folds=1,cut=vee(5),bot=[('gold',5),('gold',2.8)],emb=[('front',["..1..",".232.","23432",".232.","..1.."],K('gold'),'c',4)]),o=.12,F=.5,fl=.1)
    for sd in(1,-1): m.skirt('l' if sd>0 else 'r',*((1.4,4.55) if sd>0 else(-4.55,-1.4)),4.4,me('cop',3.4,rim='gold'),o=.02,fl=.25,F=.45)
    m.skirt('b',-4.55,0.02,11,cl('wine',3.5,'b1',face='back',mix=('xia',.55,3.6),cut=slantr(4),bot=[('gold',5),('gold',2.8)],**g),fx=(.9,0),F=.9); m.skirt('b',-.02,4.55,11,cl('wine',3.5,'b2',face='back',mix=('xia',.55,3.6),cut=slant(4),bot=[('gold',5),('gold',2.8)],**g),fx=(0,.9),F=.9)
    # 宽裤收进高靴
    m.legs(cl('ivo',3.4,'tr',folds=2),y0=-.3,y1=6.6,infl=.5,flare=(.12,.12,.12,.12))
    def bt(c,f):
        if f in('top','bottom'): c.rect(0,0,c.w,c.h,'gold',4 if f=='top' else 1); return
        c.metal('cop',3.1,shine=.5); c.rect(0,0,c.w,1,'gold',5); c.rect(0,1,c.w,1,'gold',2.6)
        if f=='front': c.rect(c.w//2-1,2,2,c.h-2,'gold',4); c.rect(c.w//2-1,2,1,c.h-2,'gold',5.4)
        else: c.rect(0,6,c.w,1,'wine',3.4)
    m.shoes(bt,me('cop',3.3),'iron',1.4,top=5.6,infl=.62,tip=me('gold',3.8))
    # 护额：铜带宽、金边窄，正中一道半圆霞日
    m.band(me('cop',3.5,post=lambda c,f:f not in('top','bottom') and [c.rect(0,0,c.w,1,'gold',5),c.rect(0,c.h-1,c.w,1,'gold',2.6)]+[c.px(x,c.h//2,'cop',5) for x in range(1,c.w,3)]),-7.4,-5.9,.6)
    m.art('head','head',0,-8.4,-5.1,["...3333...","..344443..",".34aaaa43.","34aabbaa43","33aabbaa33",".33333333."],{'3':('cop',4.2),'4':('gold',4.6),'a':('xia',3.6),'b':('xia',5.8)},th=.5,name='brow')
    m.topknot(cl('wine',4,'wr',folds=1),me('cop',4),y=-10.4,pin=flat('gold',4.4))
    rb=cl('wine',4,'rb',folds=1,mix=('xia',.5,4),cut=slant(3),bot=[('gold',5)]); m.ribbons(rb,((-1,9,9),(1,10.5,-8)),y=-8.8,z=3.3,w=1.4,tilt=20)
    return m
