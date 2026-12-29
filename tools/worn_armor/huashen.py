"""太虚无相、玄极天尊、大日归墟。"""
from .wear import *
from .low import RY,pleat,K
from .mid import crys
mk('xu','#e3ebe8',shadow='#3a5a80',light='#ffffff'); mk('xuD','#3b6670',shadow='#0c1838',light='#e0ffff'); mk('wu','#a5d6d8',shadow='#1c4a78',light='#ffffff'); mk('bi','#7cc0b4',shadow='#103c5a',light='#ffffff'); mk('sui','#a48be0',shadow='#24145a',light='#ffffff')
def dissolve(c,start=.6,seed=0,rim=('wu',5.6),pw=1.5,flip=False):
    """下缘化散：越往下缺口越多，断口处发亮。"""
    g=rng('ds',seed,c.w,c.h); H=c.h; N=g.uniform(0,1,(H//2+1,c.w//2+1)); M=g.uniform(0,1,(H,c.w))
    if flip: N=np.repeat(np.repeat(N,2,0),2,1)[:H,:c.w][:,::-1]; M=M[:,::-1]
    else: N=np.repeat(np.repeat(N,2,0),2,1)[:H,:c.w]
    for y in range(int(H*start),H):
        t=(y/H-start)/(1-start)
        for x in range(c.w):
            if c.a[y,x,3] and N[y,x]*.8+M[y,x]*.2<t**pw*1.02: c.a[y,x,3]=0
    for y in range(int(H*start),H):
        for x in range(c.w):
            if c.a[y,x,3] and any(0<=y+b<H and 0<=x+a<c.w and not c.a[y+b,x+a,3] for a,b in((0,1),(1,0),(-1,0))): c.px(x,y,*rim)
def ds(p,start=.6,seed=0,**k):
    def paint(c,f):
        p(c,f)
        if f not in('top','bottom'): dissolve(c,start,(seed,'fb' if f in('front','back') else f),flip=f=='back',**k)
    paint.thin=True; return paint
def taixu(slim=False):
    m=W('huashen_taixu',slim); B=[('silver',5)]
    m.torso(cl('xu',4.2,'t',folds=1,fall=.8)); m.cross('xuD',3.8,long=9.4,w=1.15,edge='silver')
    m.torso(cl('xu',4.3,'v',folds=1,fall=.7,post=lambda c,f:f=='front' and [c.a.__setitem__((y,x,3),0) for y in range(c.h) for x in range(c.w) if abs(x-(c.w-1)/2)<5.4-2.6*y/c.h] or f=='front' and None),.62)
    for sd in(1,-1):
        m.arm(sd,'chest',-2.4,7.6,.44,cl('xu',4.3,('s',sd),gather=False,bend=.5,mix=('wu',.7,4.2)),flare=.8,fz=.6)
        m.arm(sd,'chest',7.0,9.35,.42,cl('xuD',3.7,'cf',folds=1,topr=[('silver',5)],bot=[('silver',5)]))
        q=ds(cl('wu',5.0,('g',sd),folds=2,fall=.7),.5,('sl',sd)); m.arm(sd,'chest',-.2,10.4,.78,lambda c,f,q=q:c.a.__setitem__(...,0) if f in('top','bottom') else q(c,f),flare=2.4,fz=1.7,mat='glass')
        # 低伏云领：两层折
        m.arm(sd,'chest',-2.9,1.2,.8,cl('xu',4.6,('w',sd),folds=1,fall=.8,cut=scallop(2,2.2),bot=[('silver',5.2),('wu',3.8)]),out=.4,flare=.7,fz=.45,inn=-.3); m.arm(sd,'chest',-3.3,-.8,.62,cl('xuD',3.9,('w2',sd),folds=0,fall=.5,bot=[('silver',5)]),out=.2,flare=.5,fz=.35,inn=-.35)
    m.belt(cl('xuD',3.7,'bt',folds=1,topr=[('silver',5.2)],bot=[('silver',4.4)]),8.4,11.1,.92)
    m.art('chest','body',0,7.7,-3.4,["...3333...",".33444433.",".344..443.","344....443","34......43","34.......3","344....2..",".344..43..",".33444433.","...3333..."],{'3':('bi',4),'4':('bi',5.6),'2':('sui',5)},U=.45,th=.5)
    m.art('chest','body',1.3,10.0,-3.55,[".3.","343",".3."],{'3':('sui',4.4),'4':('sui',6)},U=.45,th=.35,mat='glow',name='zi_belt')
    # 四层裳：里白外纱，外纱下缘化散
    m.skirt('f',-1.9,1.9,11,ds(cl('xu',4.5,'f',folds=1,fall=.7,mix=('wu',.55,4.4)),.72,'f'),o=-.28,F=.8,fl=.4)
    m.skirt('l',.5,4.6,11,ds(cl('xu',4.3,'l',mix=('wu',.5,4.2),sl=[('silver',5)],lining='xuD'),.7,'l'),fx=(.1,1),F=1); m.skirt('r',-4.6,-.5,11,ds(cl('xu',4.3,'r',mix=('wu',.5,4.2),sr=[('silver',4.6)],lining='xuD'),.7,'r'),fx=(1,.1),F=1)
    m.skirt('b',-4.6,4.6,11.6,ds(cl('xu',4.2,'b',face='back',mix=('wu',.5,4.2),lining='xuD'),.7,'b'),F=1.1,fl=1.1); m.sides(11.4,ds(cl('xu',4.1,'sd',mix=('wu',.5,4.1),lining='xuD'),.7,'s'),fl=1.05,F=1)
    def v(s_,st=.35):
        q=ds(cl('wu',5.0,s_,folds=2,fall=.4),st,s_); p=lambda c,f:c.a.__setitem__(...,0) if f in('top','bottom') else q(c,f); p.thin=True; return p
    m.skirt('l',.9,4.75,9.6,v('vl'),o=.5,fx=(.2,1.7),F=1.5,mat='glass'); m.skirt('r',-4.75,-.9,9.6,v('vr'),o=.5,fx=(1.7,.2),F=1.5,mat='glass'); m.skirt('b',-4.75,4.75,11,v('vb',.4),o=.5,F=1.8,fl=1.7,mat='glass'); m.sides(10.4,v('vs'),o=4.7,fl=1.7,F=1.5,mat='glass')
    m.legs(cl('xuD',3.7,'tr',gather=False),y1=9.8)
    m.shoes(cl('xu',4.1,'sk',folds=1),me('xu',4.1),'xuD',3,top=7.4,infl=.44,tip=me('bi',4.2))
    # 缺角玉璧：悬在背后，缺口处碎玉漂散
    def bi(i,j,w,h):
        x=i-w/2+.5; y=j-h/2+.5; r=math.hypot(x,y); a=math.degrees(math.atan2(x,-y))
        if not 10.4<=r<=17.6: return
        if 28<a<74: return
        if (24<a<=28 or 74<=a<78) and int(r)%3==0: return
        if r>16.7: return ('silver',5.2)
        if r<11.3: return ('silver',4.4)
        k=4.3+1.1*(-x-y)/24
        if 12.6<r<13.5 or 14.9<r<15.6: k-=1.3
        if int((a+360)/15)%2==0 and 13.5<=r<=14.9: k+=.9
        return ('bi',k)
    m.mask('chest','body',0,-8.4,4.2,38,38,bi,th=.7,name='bi')
    for n,(x,y,u,h) in enumerate(((4.9,-6.9,.5,5),(7.2,-5.0,.5,6),(8.6,-7.9,.42,5),(6.4,-9.6,.4,4),(9.8,-4.9,.36,4))): m.art('chest','body',x,y,4.25,[["..33.",".3443","34443","3443.",".33.."],["...33",".3344","34443","3443.",".343.","..3.."]][h%2][:h],{'3':('bi',4),'4':('bi',5.8)},U=u,th=.55,name=f'sui_{n}')
    m.art('chest','body',4.2,-5.9,4.1,["..3..",".343.","34443",".343.","..3.."],{'3':('sui',4.2),'4':('sui',6)},U=.4,th=.4,mat='glow',name='zi_back')
    # 冠：一枚立起的开口玉环，额前一点紫髓
    m.band(me('silver',4),-7.0,-6.5,.5); m.art('head','head',0,-7.6,-4.8,["..3..",".343.","34443",".343.","..3.."],{'3':('sui',4.2),'4':('sui',6)},U=.42,th=.35,mat='glow',name='zi_brow')
    def cr(i,j,w,h):
        x=i-w/2+.5; y=j-h/2+.5; r=math.hypot(x,y); a=math.degrees(math.atan2(x,-y))
        if 4.6<=r<=7.6 and not 14<a<58: return ('silver',5) if r>6.9 or r<5.3 else ('bi',4.7-(x+y)/14)
    m.mask('head','head',0,-14.6,.9,16,16,cr,th=.7); m.art('head','head',2.4,-15.0,.95,["..33",".343","343.","33.."],{'3':('bi',4),'4':('bi',5.8)},U=.45,th=.55)
    m.topknot(cl('xu',4.4,'wr',folds=1),me('silver',4.2),y=-9.9,pin=flat('bi',4.8))
    rb=ds(cl('xu',4.7,'rb',folds=1,mix=('wu',.4,4.6)),.62,'rb'); m.ribbons(rb,((-1.3,14,12),(1.3,16,-10)),y=-8.6,z=3.3,w=1.4,tilt=16)
    return m

mk('xuan','#2b3a48',shadow='#060818',light='#d8ecff'); mk('xuanD','#182030',shadow='#040410',light='#d8ecff'); mk('xun','#8e2f30',shadow='#1c0420',light='#ffd8a8'); mk('jinx','#d2a544',shadow='#401408',light='#fff6c8'); mk('cang','#4f9c92',shadow='#0c2a44',light='#ffffff')
SUN=["..3333..",".344443.","34455443","34555543","34555543","34455443",".344443.","..3333.."]; YUE=["..2222..",".233332.","233..332","23....32","23.....2","233..2.2",".2333332"[:8],"..2222.."]
LONG=["....33.33....","...3443443...","..34.444.43..","..3.45554.3..","....34543....","..33.343.33..",".34.33333.43.",".3.33.4.33.3.","..33.343.33..",".33..444..33.",".3..34443..3.","...33.4.33...","..33..4..33..","......3......"]
def lattice(ramp,v,pw=6,ph=6):
    def post(c,f):
        if f in('top','bottom'): return
        for y in range(3,c.h-7):
            for x in range(c.w):
                a=(x%pw,(y+(3 if (x//pw)%2 else 0))%ph)
                if a in((2,1),(1,2),(3,2),(2,3)) and c.a[y,x,3]: c.px(x,y,ramp,v)
                elif a==(2,2) and c.a[y,x,3]: c.px(x,y,ramp,v+1.4)
    return post
def xuanji(slim=False):
    m=W('huashen_xuanji',slim); G=[('jinx',5.2),('jinx',3)]
    m.torso(cl('xuan',3.6,'t',folds=2,fall=.8,emb=[('back',LONG,{'3':('jinx',3.4),'4':('jinx',4.8),'5':('cang',5)},'c',4)])); m.cross('su' if 'su' in R else 'linen',4.4,long=8.6,w=1.35,edge='jinx')
    for sd in(1,-1):
        em=[('left' if sd>0 else 'right',SUN if sd>0 else YUE,{'2':('silver',3.4),'3':('jinx',3.6) if sd>0 else('silver',5),'4':('xun',4.6),'5':('xun',5.8)},'c',6)]
        m.arm(sd,'chest',-2.4,9.1,.46,cl('xuan',3.7,('s',sd),gather=False,bend=.62,emb=em,bot=G+[('xun',4),('xun',3.4),('xun',3),('jinx',4.4),('xuanD',2)]),flare=2.3,fz=1.6)
        m.arm(sd,'chest',7.4,9.4,.36,cl('ya' if 'ya' in R else 'linen',3.9,'cf',folds=1,bot=[('jinx',4.4)]))
        # 平展礼肩：黑青板、金缘、两端微翘
        def bd(c,f):
            if f=='bottom': c.rect(0,0,c.w,c.h,'xuanD',.6); return
            c.metal('xuan',3.8 if f!='top' else 4.2,shine=.5)
            if f=='top': c.trim('left','jinx',1,4.4); c.trim('right','jinx',1,4.4); c.trim('top','jinx',1,4.4); c.trim('bottom','jinx',1,4.4); return
            c.rect(0,0,c.w,1,'jinx',5.2); c.rect(0,c.h-1,c.w,1,'jinx',2.8); c.rect(0,c.h-2,c.w,1,'jinx',4.8)
            for x in range(1,c.w-1,4): c.h>5 and (c.px(x,2,'cang',4.8),c.px(x+1,2,'cang',3.6))
        m.arm(sd,'chest',-1.3,.9,.74,bd,out=.4,flare=.4,fz=.25,inn=-.25); m.arm(sd,'chest',-3.0,-.9,.95,bd,out=1.2,flare=.1,fz=.1,inn=-.3,rot=(0,0,-8*sd),pivot=(0,-1,0))
        ox=(2 if slim else 3); b='left_arm' if sd>0 else 'right_arm'; m.art('chest',b,sd*(ox+2.0),-6.0,-.5,[r if sd>0 else r[::-1] for r in["....34","...344","..3443",".34443","344433","333333"]],{'3':('jinx',3.4),'4':('jinx',4.8)},th=1.0,rot=(0,0,-8*sd),pivot=(0,-1,0))
    # 方心曲领：白圆领下垂一方
    m.art('chest','body',0,.1,-3.1,["33........33",".33......33.","..33....33..","...333333...",".....33.....","....3333....","....3..3....","....3..3....","....3333...."],{'3':('sole',5.4)},U=.5,th=.35)
    m.belt(me('xuanD',3.6,post=lambda c,f:f not in('top','bottom') and [c.rect(0,0,c.w,1,'jinx',5.2),c.rect(0,1,c.w,1,'jinx',2.8),c.rect(0,c.h-1,c.w,1,'jinx',4)]+[(c.rect(x,2,2,2,'cang',4.4),c.px(x,2,'cang',6)) for x in range(1,c.w-2,4)]),8.5,11.2,.96)
    m.art('chest','body',0,8.0,-3.55,["3333333333","3444444443","34aaaaaa43","34a4444a43","34a4bb4a43","34a4444a43","34aaaaaa43","3444444443","3333333333"],{'3':('jinx',3.2),'4':('jinx',5),'a':('cang',3.8),'b':('cang',6)},U=.4,th=.55,name='seal')
    # 纁裳：前三后四的整幅，金章列缀
    g=dict(bot=G+[('xuanD',3),('jinx',4)],lining='xuanD')
    m.skirt('l',.3,4.65,10.9,pleat('xun',3.7,4,'l',post=lattice('jinx',3.6),**g),fx=(.1,1.05),F=1); m.skirt('r',-4.65,-.3,10.9,pleat('xun',3.7,4,'r',post=lattice('jinx',3.6),**g),fx=(1.05,.1),F=1)
    m.skirt('b',-4.65,4.65,11.3,pleat('xun',3.6,4,'b',face='back',post=lattice('jinx',3.6),**g),F=1.2,fl=1.1); m.sides(11.2,pleat('xun',3.5,4,'sd',post=lattice('jinx',3.4),**g),fl=1.05,F=1.1)
    m.skirt('f',-2.15,2.15,9.6,cl('xuan',3.8,'f',folds=0,fall=.5,sl=[('jinx',5),('jinx',3)],sr=[('jinx',4.6),('jinx',2.8)],bot=G+[('xun',4),('jinx',4)],emb=[('front',LONG[:14],{'3':('jinx',3.6),'4':('jinx',5),'5':('cang',5)},'c',2)]),o=.14,F=1,fl=.35)
    for sd in(1,-1):
        b='skirt_front_l' if sd>0 else 'skirt_front_r'; m.art('legs',b,3.4*sd,.6,-1.0,["33333","34443",".343.","..3..","..a..",".aba.","abbba",".aba.","..a..","..3..",".aba.",".a.a.",".c.c.",".c.c.",".c.c."],{'3':('jinx',3.8),'4':('jinx',5.2),'a':('cang',4),'b':('cang',5.8),'c':('xun',4.6)},U=.45,th=.35)
    m.legs(cl('xuanD',3.7,'tr',gather=False),y1=9.8)
    m.shoes(cl('ya' if 'ya' in R else 'linen',3.9,'sk',folds=1),me('xun',3.5,post=lambda c,f:f=='top' and c.rect(0,0,c.w,2,'jinx',4.4)),'sole',4.6,top=7.4,infl=.44,tip=me('xun',4,rim='jinx'))
    # 背后十二章大绶
    m.box('chest','body',-2.6,-.3,3.0,2.6,17.6,3.35,cl('xuan',3.7,'sh',face='back',folds=0,fall=.6,sl=[('jinx',5)],sr=[('jinx',4)],bot=G+[('xun',4),('xun',3),('jinx',4)],post=lattice('jinx',3.4,5,7)),rot=(7,0,0),pivot=(0,-.3,3),flare=(.5,.5,0,0)) if False else None
    # 冕旒：玄冠武、平板前低后高、前后各九旒，朱缨系颌
    m.band(me('xuanD',3.7,post=lambda c,f:f not in('top','bottom') and [c.rect(0,0,c.w,1,'jinx',5.2),c.rect(0,c.h-1,c.w,1,'jinx',3.4)]),-8.3,-6.9,.6)
    m.box('head','head',-3.7,-11.6,-3.7,3.7,-8.2,3.7,cl('xuanD',3.9,'cap',folds=0,fall=.6,post=lambda c,f:f not in('top','bottom') and [c.rect(c.w//2-1,0,2,c.h,'jinx',4)]),flare=(.5,.5,.5,.5)); m.box('head','head',-5.6,-9.9,-.3,5.6,-9.4,.3,flat('jinx',4.6))
    T=(5,0,0); pv=(0,-11.6,0)
    def board(c,f):
        if f=='top': cl('xuanD',4,'bt',folds=0)(c,'front'); c.rect(0,0,c.w,1,'jinx',4.8); c.rect(0,c.h-1,c.w,1,'jinx',4.8); c.rect(0,0,1,c.h,'jinx',4.8); c.rect(c.w-1,0,1,c.h,'jinx',4.8); return
        if f=='bottom': c.rect(0,0,c.w,c.h,'xun',2.8); return
        c.rect(0,0,c.w,c.h,'jinx',4.6); c.rect(0,c.h-1,c.w,1,'jinx',3)
    m.box('head','head',-4.4,-12.3,-7.2,4.4,-11.6,7.2,board,rot=T,pivot=pv)
    bead=['cang','sole','xun','jinx','cang','sole']
    def strand(c,f):
        for y in range(c.h): c.rect(0,y,c.w,1,'jinx',2.6) if y%2 else c.rect(0,y,c.w,1,bead[(y//2)%6],5)
    for i in range(7):
        x=-3.9+i*1.3
        for z,L,y in((-6.9,4.1,-10.98),(6.7,4.6,-12.1)): m.box('head','head',x-.27,y,z-.2,x+.27,y+L,z+.2,strand,name=f'liu_{"f" if z<0 else "b"}_{i}')
    for sd in(1,-1):
        x=4.95*sd; m.box('head','head',x-.15,-8.0,-.15,x+.15,-1.4,.15,flat('xun',4.4)); m.box('head','head',x-.5,-4.4,-.5,x+.5,-3.4,.5,me('cang',4.8)); m.box('head','head',x-.35,-1.4,-.35,x+.35,.8,.35,cl('xun',4.6,'ts',folds=1))
    return m

mk('ri','#f0e6cc',shadow='#7a3a30',light='#ffffff'); mk('riD','#c9503a',shadow='#300824',light='#ffe08a'); mk('jr','#e2aa3c',shadow='#5a1a0a',light='#fffad0'); mk('xi','#f58a3c',shadow='#8a1824',light='#fff2a0')
LOTUS=[".......4.......","......343......","..3...343...3..","..33.34443.33..","3.343.444.343.3","33.344444443.33","343.3444443.343","3443344444334 3".replace(' ','4'),".34443444344 3.".replace(' ','4'),"..33444444433..","....3333333...."]
def lotus(seed,n=2,k=4,base=4.5,tip='xi',rim='jr'):
    """莲瓣层：象牙白瓣面，瓣尖一段霞色，细金边，瓣间压暗。"""
    def paint(c,f):
        if f=='bottom': c.a[...]=0; return
        if f=='top': c.rect(0,0,c.w,c.h,'ri',base+.4); return
        n2=n if f in('front','back') or n<3 else max(1,round(n*.5)); w=c.w/n2
        for x in range(c.w):
            t=((x+.5)/w)%1
            for y in range(c.h): c.px(x,y,'ri',base+.5-1.0*y/c.h+(.5 if .18<t<.45 else -.4 if t>.78 else 0))
        shape(c,lambda t:k*abs(2*((t*n2)%1)-1)**1.7)
        for x in range(c.w):
            ys=np.nonzero(c.a[:,x,3])[0]
            if len(ys):
                b=ys.max()
                for q,(r,v) in enumerate(((rim,5.2),(tip,3.4),(tip,4.4),('ri',3.4))): b-q>=0 and c.px(x,b-q,r,v)
        for i in range(1,n2):
            x=int(i*w)
            for y in range(c.h-1): c.a[y,x,3] and c.px(x,y,'ri',2.2)
    return paint
def dari(slim=False):
    m=W('huashen_dari',slim); G=[('jr',5.4),('jr',3)]
    m.torso(cl('ri',4.2,'t',folds=2,fall=.8)); m.cross('riD',4,long=9.0,w=1.3,edge='jr')
    # 日珀金襟：阶角护心
    def plate(c,f):
        c.metal('jr',3.7,shine=.5)
        if f in('front','back'):
            for y in range(c.h):
                g=3.0+7.0*max(0,1-y/(c.h*.62));
                for x in range(c.w):
                    d=abs(x-(c.w-1)/2)-round(g/2)*2
                    if d>0 or (f=='front' and y<4 and abs(x-(c.w-1)/2)<4-y): c.a[y,x,3]=0
                    elif d>-1: c.px(x,y,'jr',5.4)
                    elif d>-2: c.px(x,y,'riD',3)
        else: c.a[...]=0
    m.torso(plate,.72,y0=.6,y1=9)
    SUNB=["....3.3.3....","..3..333..3..","...3344433...",".3.344b443.3.","..34bbbbb43..","3334bcccb4333","..4bbcccbb4..","3334bcccb4333","..34bbbbb43..",".3.344b443.3.","...3344433...","..3..333..3..","....3.3.3...."]
    m.art('chest','body',0,1.4,-3.35,SUNB,{'3':('jr',4.4),'4':('jr',5.6),'b':('xi',4.4),'c':('xi',6)},U=.45,th=.55); m.art('chest','body',0,3.1,-3.5,[".333.","34443","34443","34443",".333."],{'3':('xi',4.8),'4':('xi',6)},U=.42,th=.4,mat='glow',name='core_chest')
    for sd in(1,-1):
        m.arm(sd,'chest',-2.4,9.0,.46,cl('ri',4.3,('s',sd),gather=False,bend=.45,mix=('xi',.72,4.2),bot=G+[('riD',3.6),('riD',3),('jr',4.6)]),flare=2.0,fz=1.4); m.arm(sd,'chest',7.4,9.4,.38,me('jr',3.8))
        for y0,y1,inf,out,ro in((.4,4.4,.70,.2,-3),(-1.3,2.8,.88,.6,-10),(-3.1,.9,1.02,1.1,-18)): m.arm(sd,'chest',y0,y1,inf,lotus(('l',y0),1 if y0<0 else 2,4),out=out,flare=.8,fz=.5,inn=-.25,rot=(0,0,ro*sd),pivot=(0,y0,0))
        ox=(2 if slim else 3); b='left_arm' if sd>0 else 'right_arm'; m.arm(sd,'chest',-3.6,-2.9,.5,me('jr',4.4),out=.4,inn=-.6)
    m.belt(cl('riD',3.8,'bt',folds=1,topr=G,bot=[('jr',3),('jr',5)]),8.5,11.2,.96)
    m.art('chest','body',0,8.3,-3.55,LOTUS,{'3':('jr',4),'4':('jr',5.6)},U=.42,th=.5)
    m.skirt('f',-1.7,1.7,10.8,cl('riD',3.9,'f',folds=1,mix=('xi',.5,4.4),cut=vee(3),bot=G,emb=[('front',["..3..",".343.","34543",".343.","..3..",".....","..3..",".343.","34543",".343.","..3.."],{'3':('jr',4),'4':('jr',5),'5':('xi',6)},'c',3)]),o=.55,F=1,fl=.35)
    fire=dict(mix=('xi',.6,4.3),bot=G,lining='riD')
    m.skirt('l',.4,4.65,11,cl('ri',4.3,'l',**fire),fx=(.1,1.05),F=1); m.skirt('r',-4.65,-.4,11,cl('ri',4.3,'r',**fire),fx=(1.05,.1),F=1); m.skirt('b',-4.65,4.65,11.6,cl('ri',4.2,'b',face='back',folds=3,**fire),F=1.2,fl=1.1); m.sides(11.4,cl('ri',4.1,'sd',**fire),fl=1.05,F=1.1)
    for sd in(1,-1): m.skirt('l' if sd>0 else 'r',*((1.0,4.7) if sd>0 else(-4.7,-1.0)),6.2,lotus(('p',sd),1,6),o=.4,fx=((.1,1) if sd>0 else(1,.1)),F=1.1)
    m.skirt('b',-4.7,4.7,7.2,lotus('pb',2,7),o=.4,F=1.1,fl=1); m.skirt('b',-4.5,4.5,4.0,lotus('pb2',3,5),o=.75,F=.9,fl=.8); m.sides(6.2,lotus('ps',1,6),o=4.7,fl=1,F=1)
    m.legs(cl('riD',3.6,'tr',gather=False),y1=9.8); m.shoes(me('jr',3.6,rim='jr'),me('ri',4.2),'riD',3,top=7.0,infl=.48,tip=me('jr',4.4))
    # 日轮：悬在背后，外圈长短光芒
    def disc(kind):
        def fn(i,j,w,h):
            x=i-w/2+.5; y=j-h/2+.5; r=math.hypot(x,y); a=(math.degrees(math.atan2(x,-y))+360)%360
            if kind=='ring': return (('jr',5.4) if r<10.5 or r>12.5 else ('xi',4.6 if int(a/7.5)%2 else 5.6)) if 9.6<=r<=13.4 else None
            if r<12.6: return
            q=(a%30)-15; q2=((a+15)%30)-15
            if kind=='big' and abs(q)<=5.2*(1-(r-13.4)/7.4) and r<20.4: return ('jr',5.6 if q<0 else 3.8)
            if kind=='small' and abs(q2)<=3.6*(1-(r-13.4)/4.4) and r<17.4: return ('xi',5 if q2<0 else 3.8)
        return fn
    m.mask('chest','body',0,-10.4,4.2,42,42,disc('ring'),th=.6,name='ring'); m.mask('chest','body',0,-10.4,4.3,42,42,disc('big'),th=.4,name='ray_big'); m.mask('chest','body',0,-10.4,4.35,42,42,disc('small'),th=.3,name='ray_small')
    # 莲日冠
    m.band(me('jr',4),-7.2,-6.3,.56); m.art('head','head',0,-11.9,-5.1,LOTUS,{'3':('jr',4),'4':('jr',5.6)},U=.55,th=.55); m.art('head','head',0,-9.2,-5.35,[".333.","34443","34443","34443",".333."],{'3':('xi',4.6),'4':('xi',6)},U=.42,th=.4,mat='glow',name='core_crown')
    PET=["...3...","..343..",".34443.",".34443.","3444443","3444443",".34443.","..333.."]
    for sd in(1,-1): m.side_art('head','head',4.75*sd,-10.2,-3.2,PET,{'3':('jr',4.2),'4':('jr',5.6)},th=.45,rot=(0,0,sd*12),pivot=(4.7*sd,-6.6,0))
    m.topknot(cl('ri',4.4,'wr',folds=1),me('jr',4.2),y=-10.8,pin=flat('jr',5))
    rb=cl('riD',4.2,'rb',folds=1,mix=('xi',.5,4.6),cut=slant(3),bot=G); m.ribbons(rb,((-1.1,11,8),(1.1,13,-7)),y=-8.8,z=3.3,w=1.35,tilt=16)
    return m
