"""星河天衣、九色琉光、青帝长生。"""
from .wear import *
from .low import RY,pleat,K
mk('he','#27468a',shadow='#060826',light='#cfe4ff'); mk('heD','#15224e',shadow='#05051c',light='#cfe4ff'); mk('star','#a9d8f4',shadow='#1c2a7a',light='#ffffff'); mk('neb','#7d6ad0',shadow='#14104a',light='#ffe6ff'); mk('sha','#d6e2ee',shadow='#2a3a70',light='#ffffff')
def river(seed=0,slope=.55,at=.5,width=.17,n=10,wave=2.2):
    """星河：斜贯的一道光带，中心青白，外缘紫，两侧撒星。"""
    def post(c,f):
        if f in('top','bottom'): return
        g=rng('rv',seed,f,c.w,c.h); d=-1 if f in('back','right') else 1
        for y in range(c.h):
            for x in range(c.w):
                if not c.a[y,x,3]: continue
                X=x if d>0 else c.w-1-x
                mid=c.h*at+(X-c.w/2)*slope*2+wave*math.sin(X*.55+seed*1.7); t=abs(y-mid)/(c.h*width+1.2); j=g.uniform(-.16,.16)
                if t+j<.30: c.px(x,y,'star',4.6+g.uniform(-.6,1.2))
                elif t+j<.62: c.px(x,y,'star' if (x+y)%2 else 'neb',3.4+g.uniform(-.4,.6))
                elif t+j<1.0 and (t+j<.82 or (x+y)%2): c.px(x,y,'neb',3.0+g.uniform(-.5,.7))
        stars(c,n if f in('front','back') else max(2,n//2),'star',('rs',seed,f))
    return post
def xinghe(slim=False):
    m=W('yuanying_xinghe',slim); B=[('silver',5.2),('star',4),('heD',2.4)]
    m.torso(cl('sha',3.9,'t',folds=1)); m.cross('sha',4.6,long=8.6,w=1.2,edge='star',z=-2.42)
    def coat(c,f):
        cl('he',3.5,'co',folds=2,fall=.8,post=river(1,.45,.62,.13,7) if f=='back' else river(2,.4,.75,.1,5))(c,f)
        if f=='front':
            for y in range(c.h):
                for x in range(c.w):
                    d=abs(x-(c.w-1)/2)-(5.2-3.4*y/c.h)
                    if d<0: c.a[y,x,3]=0
                    elif d<1: c.px(x,y,'silver',5.2)
                    elif d<3: c.px(x,y,'heD',3.4)
                    elif d<4: c.px(x,y,'star',3.8)
    m.torso(coat,.64)
    for sd in(1,-1):
        m.arm(sd,'chest',-2.4,8.9,.46,cl('he',3.6,('s',sd),gather=False,bend=.4,bot=B+[('heD',3),('star',3)]),flare=2.0,fz=1.4)
        b=m.boxes[-1]; q=b['paint']; rv=river(3+sd,.5,.55,.14,6); b['paint']=lambda c,f,q=q,rv=rv:(q(c,f),rv(c,f),f not in('top','bottom') and hem(c,B))
        m.arm(sd,'chest',7.5,9.35,.36,cl('sha',3.9,'cf',folds=1,bot=[('star',4)]))
        # 贴肩短披：两层，外层星锦、内层霜纱
        m.arm(sd,'chest',-1.6,2.0,.72,cl('sha',4,('p2',sd),folds=1,cut=scallop(2,2),bot=[('silver',5)]),out=.2,flare=.6,fz=.4,inn=-.25); m.arm(sd,'chest',-2.95,.7,.9,cl('heD',3.9,('p1',sd),folds=1,cut=scallop(2,2.4),bot=[('silver',5.2),('star',3.6)],post=lambda c,f:stars(c,4,'star',f)),out=.35,flare=.6,fz=.4,inn=-.3)
        ox=(2 if slim else 3)+1.35; m.side_art('chest','left_arm' if sd>0 else 'right_arm',sd*ox,-3.0,-1.7,["...3...","...4...","..343..","3444443","..343..","...4...","...3..."],{'3':('star',4),'4':('star',6)},th=.3,mat='glow',rot=(0,0,sd*8),pivot=(sd*ox,-2,0)); m.boxes[-1]['name']='shoulder_star'
    m.belt(cl('heD',3.6,'bt',folds=0,fall=.4,topr=[('silver',5.2),('star',3)],bot=[('silver',4.4)],post=lambda c,f:stars(c,4,'star',('b',f))),8.6,11.1,.94)
    STAR=["....3....","....4....","...343...","..33433..","344444443","..33433..","...343...","....4....","....3...."]
    m.art('chest','body',0,8.0,-3.4,["..333333..",".33....33.","33......33","3........3","3........3","33......33",".33....33.","..333333.."],{'3':('silver',4.6)},U=.45,th=.45); m.art('chest','body',0,7.75,-3.55,STAR,{'3':('star',4.2),'4':('star',6)},U=.45,th=.35,mat='glow',name='belt_star')
    # 里层霜纱长裳，外层星河大衣
    m.skirt('f',-1.9,1.9,10.4,cl('sha',4.1,'f',folds=2,mix=('star',.6,4.2),bot=[('silver',5),('heD',3)]),o=-.28,F=.8,fl=.5)
    g=dict(lining='heD');
    def rs(p,seed,at,n,**k):
        rv=river(seed,.5,at,.13,n); return lambda c,f:(p(c,f),(rv(c,f) if f in('front','back','left','right') else None),f not in('top','bottom') and hem(c,B))
    m.skirt('l',.75,4.65,11,rs(cl('he',3.6,'l',sl=[('silver',4.8)],**g),5,.62,8),fx=(.2,1.1),F=1); m.skirt('r',-4.65,-.75,11,rs(cl('he',3.6,'r',sr=[('silver',4.4)],**g),6,.62,8),fx=(1.1,.2),F=1)
    m.skirt('b',-4.65,4.65,11.5,rs(cl('he',3.6,'b',face='back',folds=3,**g),7,.55,18),F=1.2,fl=1.1); m.sides(11.3,rs(cl('he',3.5,'sd',**g),8,.58,7),fl=1.1,F=1.1)
    m.box('legs','skirt_front',-.45,.3,-1.0,.45,7.4,-.75,cl('star',3.8,'rb',folds=1,cut=vee(2),bot=[('silver',5.4)]))
    m.legs(cl('heD',3.6,'tr',gather=False),y1=9.8)
    m.shoes(cl('sha',3.8,'sk',folds=1),me('heD',3.6,post=lambda c,f:f=='top' and c.rect(0,0,c.w,1,'silver',5)),'sole',4.6,top=7.4,infl=.44,tip=me('he',4,rim='silver'))
    # 披帛：自两臂绕到肩后，凌空成弧，两尾飘垂
    def arch(i,j,w,h):
        x=(i-w/2+.5)/2; y=(j+.5)/2; r=math.hypot(x/9.6,(y-11.4)/11.0); t=math.atan2(x,11.4-y)
        if y<=12.5:
            wd=.105+.04*math.sin(t*3+.6); d=(r-.90)/wd
            if abs(d)<1: k=4.9-1.3*d+.5*math.sin(t*9); return ('star' if abs(t)<1.0 else 'sha',k) if abs(d)<.82 else ('silver',5)
        else:
            q=(y-12.5)/9.5; xc=8.65+1.1*math.sin(q*3.0)*(1 if x>0 else .8); hw=.95-.35*q
            if abs(abs(x)-xc)<hw and q<(1 if x>0 else .84): return ('star' if q>.5 and (i+j)%2 else 'sha',4.8-1.4*q)
    m.mask('chest','body',0,-9.2,3.9,44,44,arch,th=.35,name='ribbon')
    # 星冠：细银环，七颗亮星按北斗排开
    m.band(me('silver',3.6),-7.0,-6.4,.52);
    m.art('head','head',0,-10.0,-4.95,["......3......","......3......","..3...3...3..","..3..343..3..","3.3..343..3.3","3.33.343.33.3","33.33343333.3"[:13],".33443334433.","...3333333..."],{'3':('silver',4.6),'4':('he',4.4)},th=.4)
    for k,x,y,u in((3,0,-10.9,.5),(2,-2.1,-9.7,.4),(4,2.1,-9.7,.4),(1,-3.15,-8.7,.34),(5,3.15,-8.7,.34)): m.art('head','head',x,y,-5.1,["..3..",".343.","34443",".343.","..3.."],{'3':('star',4.4),'4':('star',6)},U=u,th=.35,mat='glow',name=f'crown_{k}')
    m.topknot(cl('he',4,'wr',folds=1),me('silver',4),y=-10.7,pin=flat('silver',4.8))
    for sd in(1,-1): m.art('head','head',3.75*sd,-10.35,1.3,["..3..",".343.","34443",".343.","..3.."],{'3':('star',4.4),'4':('star',6)},U=.4,th=.35,mat='glow',name=f'crown_{6 if sd>0 else 0}')
    rb=cl('sha',4.4,'rb',folds=1,mix=('star',.5,4.4),cut=slant(3),bot=[('silver',5)]); m.ribbons(rb,((-1,9,8),(1,10.5,-7)),y=-8.8,z=3.3,w=1.2,tilt=16)
    return m

NINE=[('n0','#e0567a'),('n1','#f0884a'),('n2','#f2c84e'),('n3','#9fd25a'),('n4','#4cc79a'),('n5','#46b6e0'),('n6','#5f86ee'),('n7','#9a6cea'),('n8','#dc74cc')]
for n,h in NINE: mk(n,h,shadow='#141450',light='#ffffff')
mk('jl','#5fa6b4',shadow='#0c1a48',light='#ffffff'); mk('jlD','#24485e',shadow='#080c2a',light='#e0ffff'); mk('zhuw','#e2e8ea',shadow='#4a5a90',light='#ffffff')
def nine(k): return NINE[int(k)%9][0]
def rain9(rows=3,v=4.2,up=0):
    """下缘横向流转的九色光带。"""
    def post(c,f):
        if f in('top','bottom'): return
        off={'front':0,'left':3,'back':5,'right':7}[f]
        for x in range(c.w):
            ys=np.nonzero(c.a[:,x,3])[0]
            if len(ys):
                for k in range(rows): c.a[ys.max()-up-k,x,3] and c.px(x,ys.max()-up-k,nine(x*.45+off),v+.7-.6*k)
    return post
def shard(m,slot,bone,x,y,z,ramp,h=9,w=4,rot=None,pivot=None,mat='glass',U=.5,th=.7,tail=2):
    rows=[]
    for j in range(h):
        k=min(w,1+j*1) if j<w else (w if j<h-tail else max(1,w-2*(j-(h-tail)+1))); p=(w-k)//2
        rows.append('.'*p+''.join('4' if i<k*.4 else ('3' if i<k*.75 else '2') for i in range(k))+'.'*(w-k-p))
    m.art(slot,bone,x,y,z,rows,{'4':(ramp,5.8),'3':(ramp,4.4),'2':(ramp,3.0)},U=U,th=th,rot=rot,pivot=pivot or (x,y+h*U,z+th/2),mat=mat)
def jiuse(slim=False):
    m=W('yuanying_jiuse',slim); B=[('silver',5.2)]
    m.torso(cl('jl',3.7,'t',folds=2)); m.cross('zhuw',4.6,long=8.8,w=1.2,edge='jlD')
    def cape(c,f):
        if f=='bottom': c.a[...]=0; return
        cl('zhuw',4.2,'cp',folds=1,fall=.8,cut=scallop(3 if f in('front','back') else 2,3))(c,f)
        if f!='top': rain9(2,4.4,1)(c,f); hem(c,[('silver',5.2)])
        if f in('front','top'):
            for y in range(c.h):
                for x in range(c.w):
                    if abs(x-(c.w-1)/2)<(4.8-2.4*y/c.h if f=='front' else (4.8 if y>c.h*.6 else 0)): c.a[y,x,3]=0
    m.box('chest','body',-4,-.45,-2,4,3.2,2,cape,.98,flare=(.3,.3,.35,.35))
    for sd in(1,-1):
        m.arm(sd,'chest',-2.4,7.2,.42,cl('jl',3.9,('s',sd),gather=False,bend=.6),flare=.35,fz=.25)
        # 琉璃外袖：半透明，外张，九色收边
        gl=cl('jl',4.8,('g',sd),folds=2,fall=.6); m.arm(sd,'chest',1.2,9.2,.72,lambda c,f,gl=gl:(c.a.__setitem__(...,0) if f in('top','bottom') else (gl(c,f),rain9(4,4.6)(c,f),hem(c,B))),flare=1.9,fz=1.3,mat='glass')
        m.arm(sd,'chest',7.0,9.3,.5,cl('zhuw',4.2,'cf',folds=1,topr=[('silver',5)],bot=[('jl',4)]))
        m.arm(sd,'chest',-2.9,.6,.82,cl('zhuw',4.4,('w',sd),folds=0,fall=.7,cut=scallop(2,2.4),post=lambda c,f:f not in('top','bottom') and (rain9(2,4.4,1)(c,f),hem(c,[('silver',5.2)]))),out=.3,flare=.45,fz=.3,inn=-.3)
        ox=(2 if slim else 3); b='left_arm' if sd>0 else 'right_arm'
        for k,(dx,z,h,a) in enumerate(((.2,-2.2,8,10),(1.0,-1.0,10,18),(1.4,.4,9,26),(.5,1.5,7,14))): shard(m,'chest',b,sd*(ox+dx-.4),-2.6-h*.5,z,nine(k*2+(0 if sd>0 else 1)),h,4,(0,0,sd*a),th=.8); m.boxes[-1]['name']=f'sh_{k}'
    m.belt(cl('jlD',3.7,'bt',folds=0,fall=.4,topr=[('silver',5)],bot=[('silver',4)]),8.7,11.1,.94)
    # 棱晶：九个切面
    P9=["....00....","...0011...","..80011..." ,".88003112.","8877433122","7777443222",".77644332.","..664533..","...6655...","....65...."]
    P9=[r[:10].ljust(10,'.') for r in P9]; key={str(i):(NINE[i][0],4.6) for i in range(9)}
    m.art('chest','body',0,7.4,-3.35,["..33333333..",".33......33.","33........33","3..........3","3..........3","3..........3","3..........3","33........33",".33......33.","..33333333.."],{'3':('silver',4.8)},U=.45,th=.4); m.art('chest','body',0,7.4,-3.6,P9,key,U=.45,th=.6,mat='glow',name='prism')
    m.skirt('l',.1,4.5,8.8,cl('jl',3.6,'l',folds=2,bot=B,lining='jlD'),o=-.3,fx=(.05,.7),F=.6); m.skirt('r',-4.5,-.1,8.8,cl('jl',3.6,'r',folds=2,bot=B,lining='jlD'),o=-.3,fx=(.7,.05),F=.6); m.skirt('b',-4.5,4.5,9.2,cl('jl',3.5,'b',face='back',bot=B,lining='jlD'),o=-.3,F=.6,fl=.7)
    # 两层琉璃裙：下缘九色
    for k,(L,o,cu,F) in enumerate(((10.9,.12,2,1.2),(6.2,.5,2.6,1.0))):
        def gp(seed,n,fc='front',L=L,cu=cu):
            q=cl('zhuw' if k else 'jl',4.8,seed,folds=2,fall=.5,cut=scallop(n,cu),face=fc); return lambda c,f:(c.a.__setitem__(...,0) if f not in(('front','back','left','right')) else (q(c,f),rain9(5 if L>8 else 3,4.6)(c,f),hem(c,B)))
        m.skirt('l',.35,4.7,L,gp(('g',k,'l'),2),o=o,fx=(-.05,1.1),F=F,mat='glass'); m.skirt('r',-4.7,-.35,L,gp(('g',k,'r'),2),o=o,fx=(1.1,-.05),F=F,mat='glass')
        m.skirt('b',-4.7,4.7,L+.4,gp(('g',k,'b'),4,'back'),o=o,F=F,fl=1.1,mat='glass'); m.sides(L+.2,gp(('g',k,'s'),2),o=4.5+.3*k,fl=1.1,F=F,mat='glass')
    # 中垂九色绦
    def strip(c,f):
        for y in range(c.h):
            for x in range(c.w): c.px(x,y,nine(y*9/c.h),4.8-1.2*x/max(1,c.w-1))
        hem(c,[('silver',5.4)]); c.rect(0,0,c.w,1,'silver',5)
    m.box('legs','skirt_front',-.75,.5,-1.15,.75,9.4,-.9,strip,flare=(.1,.1,.7,-.5),name='strip')
    m.legs(cl('jlD',3.7,'tr',gather=False),y1=9)
    m.shoes(cl('zhuw',4,'sk',folds=1,topr=[('silver',5)]),me('jl',3.6),'sole',4.8,top=6.8,infl=.46,tip=me('silver',4.2))
    m.band(me('silver',3.8),-7.1,-6.4,.52)
    # 九晶扇冠
    for i in range(9):
        a=(i-4)*15; h=12-abs(i-4); shard(m,'head','head',(i-4)*.62,-7.6-h*.45+abs(i-4)*.1,-4.95+.03*(i%2)*9,NINE[i][0],h,3,(0,0,a),(((i-4)*.62),-7.4,-4.8),mat='glow',U=.45,th=.5,tail=1); m.boxes[-1]['name']=f'fan_{i}'
    m.art('head','head',0,-7.9,-5.25,["...33...",".334433.","33444433",".334433.","...33..."],{'3':('silver',4.4),'4':('silver',5.8)},th=.35)
    m.topknot(cl('jl',4,'wr',folds=1),me('silver',4),y=-10.4,pin=flat('silver',4.8))
    rb=cl('zhuw',4.6,'rb',folds=1,cut=slant(3),post=lambda c,f:f in('front','back') and (rain9(5,4.6)(c,f),hem(c,B))); m.ribbons(rb,((-1,11,8),(1,12.5,-7)),y=-8.8,z=3.3,w=1.3,tilt=18)
    return m

mk('di','#3f8f63',shadow='#08203c',light='#f4ffd8'); mk('diD','#1f5240',shadow='#06122a',light='#e8ffd0'); mk('ye','#93c25c',shadow='#0c3a3a',light='#fbffd8'); mk('mu','#8a6a44',shadow='#1c0e18',light='#ffe9b8'); mk('hua','#f2c6cf',shadow='#7a2a5a',light='#ffffff'); mk('su','#e6e6c4',shadow='#3c5a50',light='#ffffff')
FLOW=["..aa..",".abba.","aabyba".replace('y','c'),"abccba",".abba.","..aa.."]
def leaf(ramp,seed,n=2,k=4,base=3.7,rim=None,vein='ye',vv=4.8):
    """叶片层：左半受光、右半背光，一道亮中脉，侧脉只压暗一阶。"""
    def paint(c,f):
        if f=='bottom': c.a[...]=0; return
        if f=='top': c.rect(0,0,c.w,c.h,ramp,base+.8); c.rect(0,c.h//2,c.w,1,ramp,base-.2); return
        n2=n if f in('front','back') or n<3 else max(1,round(n*.5)); w=c.w/n2
        for x in range(c.w):
            i=int(x/w); m=int((i+.5)*w); d=x-m
            for y in range(c.h):
                v=base+(.65 if d<0 else -.45)-1.0*y/c.h
                if d and (y+abs(d))%5==0: v-=1
                c.px(x,y,ramp,v)
        shape(c,lambda t:k*abs(2*((t*n2)%1)-1)**1.4)
        for i in range(n2):
            m=int((i+.5)*w)
            for y in range(c.h-1): c.a[y,m,3] and c.px(m,y,vein,vv-1.4*y/c.h)
            if i:
                x=int(i*w)
                for y in range(c.h): c.a[y,x,3] and c.px(x,y,ramp,base-2.2)
        hem(c,[(rim or ramp,base+1.5)])
    return paint
def vine(seed=0):
    def post(c,f):
        if f in('top','bottom'): return
        g=rng('vn',seed,f)
        for y in range(c.h):
            x=int(c.w/2+math.sin(y*.55+seed+len(f))*c.w*.32)
            if 0<=x<c.w and c.a[y,x,3]:
                c.px(x,y,'mu',3.6);
                if y%4==1:
                    for dx,dy,v in((1,0,5),(2,0,4.4),(1,1,3.6)) if (y//4)%2 else ((-1,0,5),(-2,0,4.4),(-1,1,3.6)): 0<=x+dx<c.w and y+dy<c.h and c.a[y+dy,x+dx,3] and c.px(x+dx,y+dy,'ye',v)
    return post
def qingdi(slim=False):
    m=W('yuanying_qingdi',slim); B=[('ye',5),('mu',3.4)]
    m.torso(cl('di',3.7,'t',folds=2)); m.cross('su',4.3,long=9.2,w=1.3,edge='mu')
    m.box('chest','body',-4,1.2,-2,4,5.4,2,lambda c,f:(leaf('diD','b2',3,5,3.8)(c,f),f=='front' and [c.a.__setitem__((y,x,3),0) for y in range(c.h) for x in range(c.w) if abs(x-(c.w-1)/2)<6.5]),.82,flare=(.3,.3,.4,.4))
    m.box('chest','body',-4,-.5,-2,4,3.2,2,lambda c,f:(leaf('di','b1',3,5,4.0)(c,f),f in('front','top') and [c.a.__setitem__((y,x,3),0) for y in range(c.h) for x in range(c.w) if (f=='front' or y>c.h*.55) and abs(x-(c.w-1)/2)<5.2]),1.02,flare=(.35,.35,.45,.45))
    for sd in(1,-1):
        m.arm(sd,'chest',-2.4,8.9,.46,cl('di',3.8,('s',sd),gather=False,bend=.42,bot=B+[('su',4.4),('su',4)],post=vine(sd)),flare=1.6,fz=1.15,name='sleeve'); m.arm(sd,'chest',7.4,9.35,.38,cl('mu',3.4,'cf',folds=2,bot=[('ye',4.4)]))
        for y0,y1,inf,out,ro,rp in((.6,4.6,.72,.2,-4,'diD'),(-1.2,2.8,.88,.5,-9,'di'),(-3.0,.8,1.0,.8,-15,'ye')): m.arm(sd,'chest',y0,y1,inf,leaf(rp,('l',y0),1 if y0<0 else 2,5,3.7,vein='ye' if rp!='ye' else 'su'),out=out,flare=.65,fz=.45,inn=-.25,rot=(0,0,ro*sd),pivot=(0,y0,0),name=f'leaf{"l" if sd>0 else "r"}_{y0}')
        ox=(2 if slim else 3)+1.2; m.side_art('chest','left_arm' if sd>0 else 'right_arm',sd*ox,-4.1,-1.4,FLOW,{'a':('hua',4),'b':('hua',5.4),'c':('gold',4.6)},th=.5,rot=(0,0,sd*12),pivot=(sd*ox,-3,0))
    m.belt(cl('mu',3.6,'bt',folds=0,fall=.4,post=lambda c,f:f not in('top','bottom') and [c.px(x,int(c.h/2+1.3*math.sin(x*.7+p)),'mu',v) for p,v in((0,5.2),(2.2,2),(4,4.6)) for x in range(c.w)]),8.8,11.1,.94)
    m.art('chest','body',0,7.9,-3.6,["..aa.aa..",".abbabba.","aabbcbbaa",".abcccba.","aabbcbbaa",".abbabba.","..aa.aa.."],{'a':('hua',3.8),'b':('hua',5.4),'c':('gold',4.8)},th=.5)
    for sd in(1,-1): m.art('chest','body',sd*2.9,8.7,-3.4,[r if sd>0 else r[::-1] for r in["333..","34433","34443",".3343","...33"]],{'3':('ye',3.6),'4':('ye',5.2)},th=.35)
    # 叶瓣裳：长叶在里，短萼在外
    m.skirt('f',-1.9,1.9,10.4,cl('su',4,'f',folds=1,bot=[('mu',4),('ye',4.4)],emb=[('front',["...3...","..343..",".33433.","..343..",".33433.","..343..","...4...","...4..."],{'3':('ye',3.4),'4':('mu',4)},'c',7)]),o=-.28,F=.7,fl=.4)
    for sd in(1,-1):
        q='l' if sd>0 else 'r'; f=lambda a,b:(a,b) if sd>0 else(-b,-a); m.skirt(q,*f(.7,4.65),11.2,leaf('di',('k1',sd),1,7,3.8),o=.05,fx=((.1,1) if sd>0 else(1,.1)),F=1); m.skirt(q,*f(1.0,4.65),6.4,leaf('ye',('k2',sd),1,6,3.6,vein='su'),o=.4,fx=((.1,.9) if sd>0 else(.9,.1)),F=1)
    m.skirt('b',-4.65,4.65,11.8,leaf('di','kb',2,8,3.8),F=1.2,fl=1.1); m.skirt('b',-4.65,4.65,7.6,leaf('diD','kb2',3,6,4.2),o=.4,F=1.0,fl=1); m.skirt('b',-4.4,4.4,4.2,leaf('ye','kb3',4,4,3.6,vein='su'),o=.75,F=.8,fl=.8); m.sides(11.3,leaf('di','ks',1,6,3.7),fl=1,F=1); m.sides(6,leaf('diD','ks2',1,6,4.1),o=4.7,fl=.9,F=.9)
    m.legs(cl('diD',3.6,'tr',gather=False),y1=9.6)
    m.shoes(cl('mu',3.4,'bs',folds=2,topr=[('ye',4.8)]),me('mu',3.3),'leather',2.6,top=7,infl=.48,tip=me('ye',3.7))
    # 青木冠：两枝自额侧上扬，枝上新叶与白花
    m.band(cl('mu',3.8,'bd',folds=0,post=lambda c,f:f not in('top','bottom') and [c.px(x,x//2%c.h,'mu',5.4) for x in range(c.w)]),-7.2,-6.3,.56)
    ANT=["..............33","......y......33.",".....yy..3..33..","......3..33.3y..","..y...33..333yy.","..yy...33.33....","...33...3333.y..","....333..333yy..","......333333....",".........333....","..........33...."]
    for sd in(1,-1): m.art('head','head',sd*3.9,-12.6,-3.9,[r[::-1] if sd<0 else r for r in [x[::-1] for x in ANT]] if False else [(r if sd<0 else r[::-1])[::-1] for r in ANT],{'3':('mu',4.4),'y':('ye',5)},th=.55,rot=(8,sd*18,0),pivot=(sd*3.5,-7,-3.9))
    for x,y,z,u in((-3.1,-8.6,-5.0,.4),(3.1,-8.6,-5.0,.4),(-6.1,-11.3,-3.4,.34),(5.6,-12.2,-3.4,.34)): m.art('head','head',x,y,z,FLOW,{'a':('hua',4),'b':('hua',5.6),'c':('gold',4.6)},U=u,th=.45)
    m.art('head','head',0,-9.6,-5.05,["...33...","..3443..",".334433.","33444433","34444443",".344443.","..3443..","...33..."],{'3':('ye',3.8),'4':('ye',5.4)},th=.4); m.art('head','head',0,-8.4,-5.25,[".33.","3443","3443",".33."],{'3':('di',4),'4':('di',6)},U=.4,th=.3,mat='glow',name='gem')
    m.topknot(cl('di',4,'wr',folds=1),me('mu',4),y=-10.4,pin=flat('mu',4.6))
    rb=cl('su',4.4,'rb',folds=1,mix=('ye',.5,4.2),cut=slant(3),bot=[('ye',5)]); m.ribbons(rb,((-1,9.5,8),(1,11,-7)),y=-8.8,z=3.3,w=1.2,tilt=17)
    return m
