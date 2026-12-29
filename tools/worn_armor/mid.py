"""白青凌云、玉衡仪装、乌曜夜阙、紫霄雷宸。"""
from .wear import *
from .low import RY,pleat,K
mk('bai','#dfe8e4',shadow='#2a3a66',light='#ffffff'); mk('qing','#5aa9b4',shadow='#10204c'); mk('qingD','#2c5566',shadow='#0c1030')
CLOUD=["....333.....","..3344433...",".334433443..",".34333.3443.","3343.33.3443","334333.33443",".33443333443","..3333343333","....333333.."]
def cloudcape(base,rim,line,w=6,open_=(4.6,2.4)):
    """云肩：如意头下缘，前襟开口。"""
    def paint(c,f):
        if f=='bottom': c.a[...]=0; return
        if f=='top': c.rect(0,0,c.w,c.h,base,4.6)
        else:
            c.rect(0,0,c.w,c.h,base,4); [c.rect(0,y,c.w,1,base,4.3-1.2*y/c.h) for y in range(c.h)]
            n=max(1,round(c.w/w)); shape(c,scallop(n,3.2)); hem(c,[(rim,5.2),(rim,3.2)])
            for i in range(n):
                x=int((i+.5)*c.w/n);
                for dx,dy in((0,3),(-1,4),(1,4),(-1,5),(1,5),(0,6)): c.h-dy-1>=0 and c.px(x+dx,c.h-dy-1,line,3.6)
        if open_ and f in('front','top'):
            for y in range(c.h):
                g=open_[0]+(open_[1]-open_[0])*(y/c.h) if f=='front' else (open_[0] if y>c.h*.6 else 0)
                for x in range(c.w):
                    d=abs(x-(c.w-1)/2)-g
                    if d<0: c.a[y,x,3]=0
                    elif d<1 and g and c.a[y,x,3]: c.px(x,y,rim,5)
    return paint
def baiqing(slim=False):
    m=W('zhuji_baiqing_lingyun',slim); B=[('silver',5.2),('qing',3.2)]
    m.torso(cl('bai',4.0,'t',folds=2)); m.torso(cl('qingD',3.4,'tl',folds=1),.4,y0=6.8,y1=11)
    m.cross('qing',3.8,long=9.2,w=1.15,edge='silver')
    m.box('chest','body',-4,-.5,-2,4,3.3,2,cloudcape('qing','silver','bai'),1.0,flare=(.25,.25,.3,.3))
    for sd in(1,-1):
        m.arm(sd,'chest',-2.4,6.6,.42,cl('bai',4.1,('s',sd),gather=False,bend=.6,mix=('qing',.72,4.0)),flare=.55,fz=.35)
        m.arm(sd,'chest',5.0,8.8,.56,cl('qingD',3.5,('b',sd),folds=1,topr=[('silver',5),('silver',3)],bot=[('silver',5)],post=lambda c,f:f not in('top','bottom') and [c.rect(0,y,c.w,1,'bai',4.4) for y in(4,)])); m.arm(sd,'chest',8.7,9.3,.38,flat('bai',4))
        m.arm(sd,'chest',-2.95,1.2,.8,cloudcape('qing','silver','bai',open_=None),out=.35,flare=.45,fz=.25,inn=-.3)
        b='left_arm' if sd>0 else 'right_arm'; ox=(2 if slim else 3)
        m.side_art('chest',b,sd*(ox+1.5),-4.2,-2.75,["....333....","...34443...","..3422243..",".34244424 3.".replace(' ',''),".342422243.","3424344443.","34244334443","34422243243","34444432243",".3333344443","....333333."],{'3':('silver',3.6),'4':('bai',5.2),'2':('qing',3.8)},th=.6,rot=(0,0,sd*14),pivot=(sd*(ox+1.2),0,0))
    m.belt(cl('qingD',3.5,'bt',folds=1,topr=[('silver',5)],bot=[('silver',3.6)]),8.7,11.1,.94)
    m.art('chest','body',0,8.3,-3.45,["..333333..",".33444433.","334.33.433","34.3aa3.43","33433334.3",".33344333.","...3333..."],{**K('silver'),'a':('qing',5)},th=.5)
    # 前短：两片短裾斜裁；后长：云尾左右分开
    m.skirt('l',.15,4.6,5.6,cl('bai',4.0,'l',cut=slantr(4),bot=B,lining='qingD'),fx=(.05,.7),F=.6); m.skirt('r',-4.6,-.15,5.6,cl('bai',4.0,'r',cut=slant(4),bot=B,lining='qingD'),fx=(.7,.05),F=.6)
    m.skirt('l',.3,4.4,7.6,cl('qing',3.4,'l2',cut=slantr(4),bot=[('silver',5)],lining='qingD'),o=-.35,fx=(.05,.7),F=.6); m.skirt('r',-4.4,-.3,7.6,cl('qing',3.4,'r2',cut=slant(4),bot=[('silver',5)],lining='qingD'),o=-.35,fx=(.7,.05),F=.6)
    m.box('legs','skirt_front',-.55,.3,-1.0,.55,8.2,-.75,cl('bai',4.3,'rb',folds=1,mix=('qing',.6,3.8),cut=vee(2),bot=[('silver',5)]))
    tail=dict(mix=('qing',.45,3.9),bot=[('silver',5.2),('qingD',3.2)],lining='qing')
    e=[('back',CLOUD,{'3':('silver',3.4),'4':('qing',4.2)},'c',4)]
    m.skirt('b',-4.6,-.1,11.2,cl('bai',4.0,'b1',face='back',cut=slantr(5),emb=e,**tail),fx=(1.2,-.1),F=1.2); m.skirt('b',.1,4.6,11.2,cl('bai',4.0,'b2',face='back',cut=slant(5),emb=e,**tail),fx=(-.1,1.2),F=1.2)
    m.skirt('b',-3.4,3.4,8.6,cl('qing',3.4,'b3',face='back',cut=peak(5),bot=[('silver',5)],lining='qingD'),o=-.3,F=.6)
    m.legs(cl('qingD',3.4,'tr',gather=False),y1=8)
    m.shoes(cl('bai',4,'bs',folds=1,topr=[('silver',5),('qing',3.4)]),me('bai',4,post=lambda c,f:f in('left','right','front') and c.rect(0,0,c.w,1,'qing',3.8)),'qingD',2.6,top=5.0,tip=me('silver',4.2))
    m.band(me('silver',3.6),-7.1,-6.5,.5); m.art('head','head',0,-7.9,-4.85,["..33..",".3aa3.","3a44a3",".3aa3.","..33.."],{**K('silver'),'a':('qing',4.6)},th=.35,name='brow')
    m.topknot(cl('bai',4,'wr',folds=1),me('silver',4),y=-10.6,pin=flat('silver',4.8))
    m.art('head','head',0,-12.4,-.95,["......33......","....334433....",".33.343343.33.","34433.33.33443","343.333333.343","33433343343334",".333433334333.","..3333333333.."],{'3':('bai',4.6),'4':('qing',4.6)},th=.55)
    rb=cl('bai',4.5,'rb',folds=1,fall=.8,mix=('qing',.6,4.2),cut=slant(3),bot=[('silver',5)]); m.ribbons(rb,((-1.2,12.5,11),(1.2,14,-9)),y=-8.8,z=3.4,w=1.25,tilt=20)
    return m

mk('heng','#4a8068',shadow='#0c1c3c'); mk('hengD','#24483c',shadow='#0a1026'); mk('ya','#ebe4c8',shadow='#4a4a50',light='#ffffff'); mk('yu','#a5cdb4',shadow='#1c4a50',light='#ffffff'); mk('zhu','#b04a34',shadow='#28081c'); mk('jin','#c4a45c',shadow='#30160c')
DIP=["2..........","1.1........","...2.......","....1......","....2....2.",".....1..1.1",".....2.1..2","......2..1.",".......12.."]
KUI=["1111.","1..1.","1.11.","1....","11111"]
def fret(ramp,v,y0):
    def post(c,f):
        if f in('top','bottom'): return
        for x in range(c.w):
            for j,r in enumerate(KUI):
                y=c.h-y0+j
                if r[x%5]=='1' and 0<=y<c.h and c.a[y,x,3]: c.px(x,y,ramp,v)
    return post
def yuheng(slim=False):
    m=W('zhuji_yuheng_yizhuang',slim); B=[('jin',5),('jin',2.8),('ya',4.4),('jin',4)]
    m.torso(cl('ya',3.8,'t',folds=1))
    def coat(c,f):
        cl('heng',3.5,'co',folds=2,fall=.9)(c,f)
        if f=='front':
            for y in range(c.h):
                for x in range(c.w):
                    d=abs(x-(c.w-1)/2)-2.2
                    if d<0: c.a[y,x,3]=0
                    elif d<3: c.px(x,y,'ya',4.8-.8*d*.5-.5*y/c.h)
                    elif d<4: c.px(x,y,'jin',3.6)
        if f=='back': art(c,DIP,{'1':('jin',3),'2':('jin',5.4)},'c',7)
    m.torso(coat,.62)
    def board(c,f):
        if f=='bottom': c.rect(0,0,c.w,c.h,'hengD',1); return
        cl('hengD',3.6,'bd',folds=0,fall=.6)(c,f)
        if f!='top': c.rect(0,c.h-1,c.w,1,'jin',2.8); c.rect(0,c.h-2,c.w,1,'jin',5); [c.rect(x,1,2,max(1,c.h-4),'yu',4.4) for x in range(2,c.w-2,5)]
        else: c.trim('left','jin',1,4); c.trim('right','jin',1,4)
    for sd in(1,-1):
        m.arm(sd,'chest',-2.4,8.9,.46,cl('heng',3.7,('s',sd),gather=False,bend=.42,bot=[('jin',5),('jin',2.8),('ya',4.6),('ya',4.2),('ya',3.8),('jin',4),('hengD',3)]),flare=2.1,fz=1.45)
        m.arm(sd,'chest',7.2,9.35,.36,cl('ya',3.8,'cf',folds=1,bot=[('zhu',3.6)]))
        m.arm(sd,'chest',-2.85,-.2,.78,board,out=.55,flare=.3,fz=.2,inn=-.25)
    m.belt(cl('hengD',3.5,'bt',folds=0,fall=.4,topr=[('jin',5),('jin',2.8)],bot=[('jin',2.8),('jin',4.8)]),8.4,11.2,.94)
    for x in(-3.3,3.3): m.box('chest','body',x-.75,8.9,-3.3,x+.75,10.7,-2.9,me('yu',4))
    m.art('chest','body',0,7.9,-3.5,["..3333..",".344333.","344..333","34....33","33....32","333..322",".333322.","..3222.."],{'4':('yu',5.6),'3':('yu',4.2),'2':('yu',2.8)},th=.5)
    # 中轴象牙长裳压住前中；青衡大裳在两侧与背后
    g=dict(bot=B,lining='hengD')
    m.skirt('l',.6,4.6,10.9,cl('heng',3.5,'l',**g),fx=(.1,1),F=.9); m.skirt('r',-4.6,-.6,10.9,cl('heng',3.5,'r',**g),fx=(1,.1),F=.9)
    m.skirt('f',-1.9,1.9,10.6,cl('ya',4.2,'m',folds=0,fall=.6,sl=[('jin',4.6)],sr=[('jin',3.6)],bot=[('jin',5),('jin',2.8),('zhu',3.4),('zhu',3),('jin',4)],emb=[('front',["...2...","..212..",".21312.","2133312",".21312.","..212..","...2..."],{'1':('yu',2.6),'2':('jin',3.6),'3':('yu',4)},'c',6)]),o=.12,F=.9,fl=.35)
    m.skirt('b',-4.6,4.6,11.3,cl('heng',3.4,'b',face='back',folds=3,post=fret('jin',3.8,10),**g),F=1.1,fl=1); m.sides(11.2,cl('heng',3.4,'sd',**g),fl=.95,F=1)
    # 组佩：玉珩、珠、璜，下缀朱穗
    for sd in(1,-1):
        b='skirt_front_l' if sd>0 else 'skirt_front_r'; x=3.05*sd
        m.art('legs',b,x,.7,-1.05,["33333","3...3",".323.","..2..","..3..",".343.","34443",".343.","..2..","3...3","33433",".333.","..a..",".aba.",".aba.",".a.a."],{'4':('yu',5.6),'3':('yu',4.3),'2':('jin',4.4),'a':('zhu',3.2),'b':('zhu',4.6)},th=.35)
    m.legs(cl('ya',3.4,'tr',gather=False),y1=9.8)
    m.shoes(cl('ya',3.8,'sk',folds=1),me('hengD',3.2,post=lambda c,f:f=='top' and c.rect(0,0,c.w,1,'jin',4)),'sole',4.6,top=7.4,infl=.44,tip=me('hengD',3.8,rim='jin'))
    # 玉梁冠：前低后高，三道金梁，长簪贯发，两侧垂玉瑱
    m.band(me('hengD',3.4,post=lambda c,f:f not in('top','bottom') and [c.rect(0,0,c.w,1,'jin',5),c.rect(0,c.h-1,c.w,1,'jin',3)]),-7.6,-6.4,.55)
    def liang(c,f):
        c.metal('yu',3.8,shine=.5)
        if f in('front','back','top'):
            for x in(c.w//6,c.w//2-1,c.w-c.w//6-2): c.rect(x,0,2,c.h,'jin',3.4); c.rect(x,0,1,c.h,'jin',5)
        if f!='top': c.rect(0,c.h-1,c.w,1,'jin',3)
    m.box('head','head',-2.8,-10.2,-3.3,2.8,-8.0,.2,liang,flare=(.3,.3,.5,0)); m.box('head','head',-2.8,-12.0,-.6,2.8,-8.0,3.2,liang,flare=(.3,.3,.2,.3))
    m.box('head','head',-5.4,-9.7,.6,5.4,-9.2,1.1,flat('jin',4.4))
    for sd in(1,-1):
        x=5.4*sd; m.box('head','head',x-.45,-9.95,.4,x+.45,-8.95,1.3,me('yu',4.4)); m.box('head','head',x-.12,-9,.73,x+.12,-3.4,.97,flat('zhu',3.6))
        for y in(-6.6,-3.4): m.box('head','head',x-.38,y,.47,x+.38,y+.8,1.23,me('yu',4.6))
        m.box('head','head',x-.3,-2.6,.55,x+.3,-.6,1.15,cl('zhu',4,'ts',folds=1))
    m.art('head','head',0,-7.9,-4.9,["..33..",".3443.","344443","34aa43",".3443.","..33.."],{'3':('jin',4.4),'4':('yu',4.8),'a':('zhu',3.8)},th=.35,name='brow')
    return m

mk('yao','#3a465c',shadow='#0a0820',light='#dfe6ff'); mk('yaoD','#1e2433',shadow='#0a0618'); mk('zi','#5d4684',shadow='#100626',light='#e6d6ff'); mk('xing','#b9a2e2',shadow='#241458',light='#ffffff')
QUE=["...3......3...","..343....343..",".33333..33333.","..323....323..","..32333333 23..".replace(' ',''),"..323.33.323..","..32.3aa3.23..","..32.3bb3.23..",".3333333333333"[:14]]
def night(n):
    def post(c,f):
        if f in('top','bottom'): return
        stars(c,n if f in('front','back') else n//2,'xing',('nt',f))
    return post
def hood(m,ramp,rim,infl=.78,lin='yaoD',seed='hd'):
    def p(c,f):
        if f=='bottom': c.a[...]=0; return
        cl(ramp,3.4,(seed,f),folds=2 if f!='top' else 1,fall=.9)(c,f)
        if f=='front':
            for y in range(c.h):
                for x in range(c.w):
                    d=min(x,c.w-1-x); lim=(c.w-1)/2-(7.4 if y>7 else 6.4)
                    if d>=lim+1 and y>=5: c.a[y,x,3]=0
                    elif (d>=lim and y>=4): c.px(x,y,rim,4.8)
    m.box('head','head',-4,-8.95,-4,4,.35,4,p,infl)
    def brow(c,f):
        if f=='bottom': c.rect(0,0,c.w,c.h,lin,1.2); return
        cl(ramp,3.8,(seed,'br'),folds=1,fall=.8)(c,f)
        if f=='front': shape(c,peak(-0.0)); shape(c,lambda t:3*abs(2*t-1)**1.2 if False else 0); hem(c,[(rim,5),(rim,2.8)])
        if f in('left','right'): hem(c,[(rim,5),(rim,2.8)])
    m.box('head','head',-4.9,-9.2,-5.7,4.9,-6.9,-3.4,brow,flare=(.12,.12,.25,0))
    m.box('head','head',-3.2,-9.9,-4.6,3.2,-8.9,5.0,cl(ramp,3.9,(seed,'tp'),folds=1),flare=(1.2,1.2,.5,.3))
    # 兜帽后尖
    m.box('head','head',-2.7,-7.6,4.75,2.7,2.2,5.1,cl(ramp,3.6,(seed,'bk'),face='back',folds=0,fall=.5,cut=vee(6),sl=[(rim,4.6)],sr=[(rim,4.6)],bot=[(rim,4.8),('zi',3.4)],emb=[('back',["...333...","..33.....",".33...4..",".33..444.",".33...4..","..33.....","...333..."],{'3':('silver',4.6),'4':('xing',5.4)},'c',4)]),flare=(-.3,-.3,-.2,.2))
def wuyao(slim=False):
    m=W('zhuji_wuyao_yeque',slim); B=[('silver',4.8),('zi',3.2)]
    m.torso(cl('yaoD',3.6,'t',folds=2))
    m.torso(me('yao',3.4,shine=.6,post=lambda c,f:f=='front' and [[c.a.__setitem__((y,x,3),0) for x in range(c.w) if x<c.w*.24+(y/c.h)*c.w*.62] for y in range(c.h)]),.62,y0=.4,y1=9)
    # 斜襟压黛紫
    m.box('chest','body',-.9,-.6,-3.0,.9,11.6,-2.66,cl('zi',3.9,'lp',folds=0,sl=[('silver',5)],sr=[('silver',3.6)]),rot=(0,0,-37),pivot=(-3.4,-.6,-2.8)) if False else m.box('chest','body',2.0,-.6,-3.05,4.0,11.0,-2.68,cl('zi',3.9,'lp',folds=0,sl=[('silver',5)],sr=[('silver',3.4)]),rot=(0,0,36),pivot=(3.0,-.6,-2.8))
    def cowl(c,f):
        if f=='bottom': c.a[...]=0; return
        cl('zi',3.8,'cw',folds=2,fall=1.1,cut=scallop(2,2) if f in('front','back') else None,bot=[('silver',4.8)])(c,f)
        if f=='top':
            c.a[4:c.h-3,4:c.w-4,3]=0
    m.box('chest','body',-4,-1.3,-2,4,2.0,2,cowl,1.15,flare=(.45,.45,.5,.5))
    # 左肩：黑曜叠甲，三层外挑
    ob=lambda k:me('yao',3.6-.2*k,shine=.35+.15*k,rim='silver')
    for k,(y0,y1,inf,out,ro) in enumerate(((1.2,3.4,.72,.2,-4),(-.7,1.7,.9,.6,-9),(-2.9,-.2,1.06,1.1,-15))): m.arm(1,'chest',y0,y1,inf,ob(2-k),out=out,flare=.35,fz=.2,inn=-.25,rot=(0,0,ro),pivot=(0,y0,0))
    m.art('chest','left_arm',(3.4 if slim else 4.4),-6.0,-1.5,["....3","...33","..343",".3433","34433","33333"],K('yao','silver')|{'3':('yao',4.2),'4':('silver',5)},th=3.0,rot=(0,0,8),pivot=(3,-3,0))
    m.arm(1,'chest',-2.3,6.4,.4,cl('yaoD',3.8,'sl',gather=False,bend=.8)); m.arm(1,'chest',4.9,8.9,.62,me('yao',3.4,rim='silver',post=lambda c,f:f=='left' and [c.rect(c.w//2-1,2,2,c.h-4,'xing',3.4),c.rect(c.w//2-1,2,1,c.h-4,'xing',5)]))
    # 右肩：斜披夜幕，盖到肘下，背后延成长披
    m.arm(-1,'chest',-2.3,8.8,.42,cl('yaoD',3.8,'sr',gather=False,bend=.6,bot=[('silver',4.4)]),flare=.6,fz=.5)
    m.arm(-1,'chest',-2.95,6.6,.84,cl('zi',3.6,'cp',folds=2,cut=lambda t:0,bot=B,post=night(9)),out=.25,flare=.95,fz=.7,inn=-.3)
    m.box('chest','body',-5.2,-.3,3.0,4.4,17.0,3.35,cl('zi',3.6,'bc',face='back',folds=3,cut=slant(17),bot=B,post=night(26),lining='yaoD'),rot=(8,0,0),pivot=(0,-.3,3),flare=(1.2,-.4,0,0))
    m.belt(me('yao',3.2,rim='silver'),8.8,11.1,.92); m.art('chest','body',-1.2,7.8,-3.5,QUE,{'3':('silver',4.6),'4':('silver',5.8),'2':('silver',2.8),'a':('xing',5.6),'b':('xing',4)},U=.42,th=.5)
    g=dict(lining='zi',bot=B)
    m.skirt('l',.2,4.55,10.4,cl('yaoD',3.8,'l',cut=slantr(6),post=night(5),sl=[('silver',4.4)],**g),fx=(.1,.8),F=.8); m.skirt('r',-4.55,.7,7.0,cl('yaoD',3.8,'r',cut=slantr(5),**g),o=.06,fx=(.7,.1),F=.7)
    m.skirt('r',-4.4,-.2,9.0,cl('zi',3.3,'r2',cut=slant(4),bot=[('silver',4)],lining='yaoD'),o=-.35,fx=(.7,.1),F=.7)
    m.skirt('b',-4.55,4.55,11,cl('yaoD',3.8,'b',face='back',cut=slantr(6),post=night(12),**g),F=.9,fl=.8); m.sides(8.4,cl('yaoD',3.7,'sd',**g),fl=.7,F=.7)
    m.legs(cl('yaoD',3.5,'tr',gather=False),y1=7.5)
    m.shoes(me('yao',3.1,post=lambda c,f:f not in('top','bottom') and [c.rect(0,0,c.w,1,'silver',5),c.rect(0,1,c.w,1,'silver',2.6),c.rect(0,6,c.w,1,'zi',4)]),me('yao',3.2),'yaoD',1.2,top=5.2,tip=me('yao',4.2,rim='silver'))
    hood(m,'yaoD','silver')
    m.art('head','head',0,-9.0,-6.3,["...3...","..343..",".34a43.","34aba43",".34a43.","..343..","...3..."],{'3':('silver',4),'4':('silver',5.4),'a':('xing',3.8),'b':('xing',6)},U=.4,th=.4,name='brow')
    return m

mk('zx','#6a4c96',shadow='#0c0630',light='#eadcff'); mk('zxD','#352a50',shadow='#0a0420'); mk('lei','#525a72',shadow='#0c0a28',light='#eef2ff'); mk('bolt','#b98cff',shadow='#4a1ab0',light='#ffffff'); mk('mist','#cfc4e2',shadow='#3a2a60',light='#ffffff')
ZAP=["....33","...33.","..33..",".3333.","...33.","..33..",".33...","333333"[:0]+"...33.","..33..",".33...","33....","3....."]
def zap(ramp='bolt',v=5): return {'3':(ramp,v),'2':(ramp,v-1.6)}
BOLT_B=["......33......","......33......",".....33.......","..3..33....3..","..33.3333..33.","...3...33.33..","..33..33.33...",".33..33...33..","33..3333...33.",".3....33....3.","......33..3...","..3..33..33...","..33.3333.33..","...3..33...3..",".....33.......","....33........","....3........."]
def crys(m,slot,bone,x,y,z,h=6,w=4,rot=None,th=.9,ramp='bolt',U=.5,mat='glow',name=None):
    """棱晶：上尖下宽，左亮右暗。"""
    rows=[]
    for j in range(h):
        k=min(w,1+2*(j*w//(h+1)//2)+ (0 if w%2 else 1)); pad=(w-k)//2; r='.'*pad+'3'*k+'.'*(w-pad-k); r=list(r)
        for i in range(pad,pad+k): r[i]='4' if i<pad+k/3 else ('2' if i>=pad+k*2/3 else '3')
        rows.append(''.join(r))
    m.art(slot,bone,x,y,z,rows,{'4':(ramp,6),'3':(ramp,4.6),'2':(ramp,3.2)},U=U,th=th,rot=rot,pivot=(x,y+h*U,z+th/2),mat=mat,name=name)
def zixiao(slim=False):
    m=W('jindan_zixiao',slim); B=[('lei',5.4),('bolt',4.2),('zxD',2.6)]
    m.torso(cl('zxD',3.8,'t',folds=2)); m.cross('mist',4,long=8,w=1.1,edge='bolt')
    # 半身雷甲：右半胸覆钢，左半露法衣
    def half(c,f):
        c.metal('lei',3.4,shine=.55)
        if f in('top','bottom'): return
        if f in('front','back'):
            for y in range(c.h):
                for x in range(c.w):
                    q=(x if f=='front' else c.w-1-x); lim=c.w*.60-(y/c.h)*c.w*.22
                    if q>lim: c.a[y,x,3]=0
                    elif q>lim-1: c.px(x,y,'silver',5)
                    elif q>lim-2: c.px(x,y,'lei',1.6)
        elif f=='left': c.a[...]=0; return
        c.rect(0,c.h-1,c.w,1,'lei',1.4)
        for x in range(c.w):
            if c.a[c.h-2,x,3]: c.px(x,c.h-2,'silver',4.8)
            if c.a[c.h//2,x,3]: c.px(x,c.h//2,'lei',1.2); c.px(x,c.h//2+1,'silver',4.2)
    m.torso(half,.74,y0=.2,y1=8.9)
    m.art('chest','body',-1.3,1.5,-3.25,["..33..",".3443.","344443","34aa43","3abba3","34aa43","344443",".3443.","..33.."],{'3':('lei',3),'4':('silver',4.8),'a':('bolt',4),'b':('bolt',6)},th=.55)
    m.art('chest','body',-1.3,2.5,-3.32,["..33..",".3443.","344443",".3443.","..33.."],{'3':('bolt',3.8),'4':('bolt',5.8)},U=.4,th=.3,mat='glow',name='heart')
    # 右臂：雷钢臂甲与晶刺
    m.arm(-1,'chest',-2.3,6.4,.4,cl('zxD',3.7,'sr',gather=False))
    for y0,y1,inf in((2.0,4.0,.62),(3.6,5.6,.66)): m.arm(-1,'chest',y0,y1,inf,me('lei',3.4,rim='silver'),out=.1,flare=.15)
    chan=lambda c,f:f=='right' and [c.px(c.w//2+[0,1,1,0,-1,-1,0,1,0][y%9],y,'bolt',5.6) for y in range(1,c.h-1)]
    m.arm(-1,'chest',5.0,9.0,.74,me('lei',3.5,rim='silver',post=chan),out=.15,flare=.15,fz=.1)
    for k,(y0,y1,inf,out,ro) in enumerate(((-.9,1.9,.86,.5,8),(-2.95,.1,1.08,1.0,14))): m.arm(-1,'chest',y0,y1,inf,me('lei',3.5+.2*k,rim='silver',shine=.4),out=out,flare=.5,fz=.25,inn=-.3,rot=(0,0,ro),pivot=(0,y0,0))
    X=-(2 if slim else 3)
    crys(m,'chest','right_arm',X-.2,-6.9,-1.9,8,5,(0,0,-14),1.0,name='crystal'); crys(m,'chest','right_arm',X-1.4,-5.6,-.4,7,4,(0,0,-28),1.0,name='crystal'); crys(m,'chest','right_arm',X+.4,-5.6,1.0,6,4,(0,0,-8),.9,name='crystal')
    # 左臂：烟紫广袖，银线雷纹
    m.arm(1,'chest',-2.4,8.9,.46,cl('zx',3.6,'sl',gather=False,bend=.4,bot=B+[('mist',4)],emb=[('left',ZAP,zap(),'c',5),('front',ZAP,zap(v=4.4),'c',7)]),flare=1.9,fz=1.3); m.arm(1,'chest',7.6,9.35,.36,cl('mist',3.8,'cf',folds=1))
    m.arm(1,'chest',-2.9,.4,.8,me('lei',3.5,rim='silver'),out=.4,flare=.5,fz=.3,inn=-.3)
    m.belt(me('zxD',3.4,post=lambda c,f:f not in('top','bottom') and [c.rect(0,0,c.w,1,'silver',5),c.rect(0,1,c.w,1,'lei',2),c.rect(0,c.h-1,c.w,1,'silver',3.6)]),8.8,11.1,.94)
    m.art('chest','body',0,8.4,-3.5,["33333333","3aa22aa3","3a2bb2a3","32bbbb23","3a2bb2a3","3aa22aa3","33333333"],{'3':('silver',4.8),'2':('lei',2),'a':('lei',3.6),'b':('bolt',5.6)},U=.45,th=.5)
    g=dict(lining='zxD')
    m.skirt('l',.3,4.6,10.8,cl('zx',3.5,'l',cut=slantr(3),bot=B,emb=[('front',ZAP,zap(),'c',6)],**g),fx=(.1,.95),F=.9); m.skirt('r',-4.6,-.3,10.8,cl('zx',3.5,'r',cut=slant(3),bot=B,emb=[('front',ZAP,zap(),'c',6,)],**g),fx=(.95,.1),F=.9)
    m.skirt('f',-1.5,1.5,9.0,cl('mist',3.9,'f',folds=1,cut=vee(3),bot=[('silver',5),('bolt',3.6)]),o=-.3,F=.7)
    m.skirt('r',-4.6,-1.6,5.4,me('lei',3.4,rim='silver'),o=.12,fl=.3,F=.6)
    m.sides(10.6,cl('zx',3.3,'sd',bot=B,**g),fl=.9,F=.9); m.skirt('b',-4.6,4.6,11,cl('zxD',3.6,'b',face='back',bot=B),o=-.1,F=.8,fl=.8)
    # 分叉长披：雷光自肩劈到下缘
    for x0,x1,cu,ro in((-4.6,-.1,slantr(9),3),(.1,4.6,slant(9),-3)):
        m.box('chest','body',x0,.2,3.1,x1,18.4,3.4,cl('zx',3.7,('cp',x0),face='back',folds=2,cut=cu,bot=B,lining='zxD',emb=[('back',BOLT_B,zap(v=5.2),'c',10)]),rot=(9,0,ro),pivot=((x0+x1)/2,.2,3.1),flare=(.5,.5,0,0))
    m.legs(cl('zxD',3.4,'tr',gather=False),y1=8)
    m.shoes(me('lei',3.2,post=lambda c,f:f not in('top','bottom') and [c.rect(0,0,c.w,1,'silver',5),c.rect(0,1,c.w,1,'lei',1.6),c.rect(0,5,c.w,1,'bolt',4)]),me('lei',3.3),'zxD',1.4,top=5.2,tip=me('lei',4.4,rim='silver'))
    # 雷冠：额甲、两侧雷翅、正中棱晶
    m.band(me('lei',3.5,post=lambda c,f:f not in('top','bottom') and [c.rect(0,0,c.w,1,'silver',5),c.rect(0,c.h-1,c.w,1,'silver',3)]),-7.4,-6.1,.58)
    m.art('head','head',0,-9.6,-5.15,["3..........3","33...44...33","343..44..343",".343.44.343.",".33433334 33.".replace(' ',''),"..334aa433..","...34aa43...","....3443....",".....33....."],{'3':('lei',4),'4':('silver',5.2),'a':('bolt',4)},th=.5)
    crys(m,'head','head',0,-10.4,-5.45,8,3,None,.4)
    WING=["............33","..........3343",".......334433.","....33443333..","......3344....","...33443333...",".3344333......","34433.........","333..........."]
    for sd in(1,-1): m.side_art('head','head',4.75*sd,-11.0,-3.6,WING,{'3':('lei',4),'4':('silver',5.4)},th=.45,rot=(0,(-14*sd),0),pivot=(4.75*sd,-7,-3)); m.side_art('head','head',5.05*sd,-9.6,-1.4,["......33","....33..","..3333..","....33..","..33....","33......"],zap(v=5.6),th=.3,rot=(0,(-14*sd),0),pivot=(4.75*sd,-7,-3),mat='glow')
    m.topknot(cl('zx',3.8,'wr',folds=1),me('lei',3.8),y=-10.6,pin=flat('silver',4.6))
    rb=cl('zx',4,'rb',folds=1,mix=('bolt',.6,4.4),cut=slant(3),bot=[('silver',5)]); m.ribbons(rb,((-.9,9.5,8),(.9,11,-7)),y=-8.8,z=3.3,w=1.25,tilt=20)
    return m
