"""台阶石材对照：同一机位、同一光照，每格只改一项。
用法：python3 stairs.py <quarters/donghuang 贴图目录> <原版 textures/block 目录> <输出.png>"""
import io, sys, copy
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont
R=Path(__file__).resolve().parents[3]; Q,V,OUT=map(Path,sys.argv[1:4])
sys.path.insert(0,str(R)); sys.dont_write_bytecode=True
from tools.lord_manors import town_materials as tm
T=R/'src/main/resources/assets/yuanxian/textures/block/lord_manors'
load=lambda p:np.asarray(Image.open(p).convert('RGB'),float)
MAT={m['id']:m for m in tm.load()}
ASH,SET='manor_town_grey_ashlar','manor_town_warm_setts'

def proc(ident,size=64,**rules):
    m=copy.deepcopy(MAT[ident]); m['texture_rules'].update(rules)
    return np.asarray(Image.open(io.BytesIO(tm.texture(m,size))).convert('RGB'),float)

def blobs(rng,n,cell):
    k=n//cell; return np.kron(rng.integers(-2,3,(k,k)),np.ones((cell,cell)))

def mottle(tex,seed,amp):
    """只加石面色差：两像素和四像素的色块，亮部偏暖、暗部偏冷。"""
    n=tex.shape[0]; rng=np.random.default_rng(seed); u=n//32
    d=(blobs(rng,n,u*2)*.6+blobs(rng,n,u*4)*.5)*amp
    return np.clip(tex+d[...,None]*np.where(d[...,None]>0,[1.1,1,.85],[1,.95,.85]),0,255)

def dressed(color,seed,courses=2,joint=30,edge=20,face=5.5,n=32):
    """32 像素；砌缝与凿边宽 2 像素，即原版的 1 像素。每皮高度等于半格踏步。"""
    rng=np.random.default_rng(seed); base=np.array(list(bytes.fromhex(color)),float)
    h=n//courses; d=np.zeros((n,n)); tone=rng.integers(-1,2,(courses,2))*5
    d+=blobs(rng,n,2)*.6*face+blobs(rng,n,4)*.45*face
    for y in range(n):
        for x in range(n):
            c=y//h; b=y%h; a=(x+(c%2)*n//2)%n
            d[y,x]+=tone[c,0]
            if b>=h-2 or a>=n-2: d[y,x]=-joint-(3 if (x//2+y//2)%3==0 else 0)
            elif b<2 or a<2: d[y,x]=edge+d[y,x]*.35
            elif b>=h-4 or a>=n-4: d[y,x]=-edge*.62+d[y,x]*.5
    # 磕角
    for c in range(courses):
        x=int((2+(c%2)*n//2)%n); d[c*h:c*h+2,x:x+2]=-joint*.5
    s=np.where(d[...,None]>0,[1.04,1,.93],[.97,.97,.93])
    return np.clip(base+d[...,None]*s,0,255)

def scene(foot,brick,ash,sett,pave,unified=False,cap=None):
    B=[]
    def box(x0,y0,z0,x1,y1,z1,t):B.append((np.array([x0,y0,z0],float),np.array([x1,y1,z1],float),t))
    for r in range(5):
        for x in range(-5,6):
            cheek=abs(x)==5 or (abs(x)==2 and not unified)
            if cheek:
                t=foot if abs(x)==5 else ash
                if unified:
                    box(x,r,r,x+1,r+.8125,r+1,t); box(x-.0625,r+.8125,r-.0625,x+1.0625,r+1,r+1,cap)
                else: box(x,r,r,x+1,r+1,r+1,t)
            else:
                t=sett if abs(x)<2 or unified else brick
                box(x,r,r,x+1,r+.5,r+1,t); box(x,r+.5,r+.5,x+1,r+1,r+1,t)
    box(-9,-1,-6,10,0,12,pave); box(-9,0,5,10,5,12,pave)
    return B

def render(B,W=760,H=470,ss=2):
    w,h=W*ss,H*ss; f=.5*h/np.tan(np.radians(35)); p=np.radians(-4); c,sn=np.cos(p),np.sin(p)
    o=np.array([-.75,1.75,-2.75],np.float32); X,Y=np.meshgrid((np.arange(w)+.5-w/2)/f,(h/2-np.arange(h)-.5)/f)
    d=np.stack([X,Y*c+sn,c-Y*sn],-1).astype(np.float32); d[np.abs(d)<1e-6]=1e-6; inv=1/d
    best=np.full((h,w),1e9,np.float32); img=np.tile(np.array([150,176,205.],np.float32),(h,w,1))
    for lo,hi,t in B:
        # 只算方块八个角投影后的外接矩形；有角落在镜头后方时算整幅。
        k=np.array([[x,y,z] for x in (lo[0],hi[0]) for y in (lo[1],hi[1]) for z in (lo[2],hi[2])])-o
        zc=k[:,1]*sn+k[:,2]*c; yc=k[:,1]*c-k[:,2]*sn
        if (zc<=0).all(): continue
        if (zc<=.05).any(): r=slice(0,h),slice(0,w)
        else:
            px,py=k[:,0]/zc*f+w/2,h/2-yc/zc*f
            r=slice(max(0,int(py.min())-1),max(0,min(h,int(py.max())+2))),slice(max(0,int(px.min())-1),max(0,min(w,int(px.max())+2)))
        v0=inv[r]
        if not v0.size: continue
        a,b=(lo.astype(np.float32)-o)*v0,(hi.astype(np.float32)-o)*v0; near=np.minimum(a,b)
        tn=near.max(-1); m=(tn<np.maximum(a,b).min(-1))&(tn>0)&(tn<best[r])
        if not m.any(): continue
        ax=near[m].argmax(-1); tm_=tn[m]; q=o+d[r][m]*tm_[:,None]; n=t.shape[0]
        u=np.where(ax==0,q[:,2],q[:,0]); v=np.where(ax==1,q[:,2],-q[:,1])
        uu=np.floor((u%1)*n).astype(int)%n; vv=np.floor((v%1)*n).astype(int)%n
        best[r][m]=tm_; img[r][m]=t[vv,uu]*np.array([.76,.98,.60])[ax][:,None]*np.array([1.02,1,.96])
    return Image.fromarray(np.uint8(np.clip(img,0,255))).resize((W,H),Image.BOX)

foot,brick,pave=load(Q/'block.png'),load(V/'stone_bricks.png'),load(Q/'pave0.png')
ash,sett=load(T/f'{ASH}.png'),load(T/f'{SET}.png')
assert np.array_equal(ash,proc(ASH)) and np.array_equal(sett,proc(SET)),'贴图与生成器不一致'
new_ash=dressed('929888',5); new_set=dressed('9e9684',8); new_foot=dressed('a4937f',3,courses=1,joint=26,edge=16)
cap=dressed('b7a68e',11,courses=1,joint=18,edge=12)
hi=dict(size=128,stone_span=64)
panels=[
 ('① 现状',scene(foot,brick,ash,sett,pave)),
 ('② 只把精细度翻倍（128 像素）',scene(foot,brick,proc(ASH,**hi),proc(SET,**hi),pave)),
 ('③ 只加深砌缝（明暗差 3 倍）',scene(foot,brick,proc(ASH,mortar_shade=51),proc(SET,mortar_shade=51),pave)),
 ('④ 只加石面色差',scene(foot,brick,mottle(ash,1,7),mottle(sett,2,7),pave)),
 ('⑤ 宽砌缝＋凿边明暗＋色差（摆法不变）',scene(new_foot,brick,new_ash,new_set,pave)),
 ('⑥ 在⑤上统一石料，整条踏步，垂带加压顶石',scene(dressed('9c8f7d',3,courses=1,joint=26,edge=16),brick,new_ash,dressed('b0a392',8),pave,True,dressed('c4b8a4',11,courses=1,joint=18,edge=12))),
]
font=None
for p in ['/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc','/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc']:
    if Path(p).exists(): font=ImageFont.truetype(p,24);break
assert font,'缺中文字体'
W,H=760,470; sheet=Image.new('RGB',(2*W+12,3*(H+44)+0),(24,25,27)); dr=ImageDraw.Draw(sheet)
def rel(t):
    k=np.asarray(Image.fromarray(np.uint8(t)).resize((16,16),Image.BOX),float)@[.299,.587,.114]; return 100*k.std()/k.mean()
from multiprocessing import Pool
with Pool(3) as pool: shots=pool.map(render,[B for _,B in panels])
for i,(name,B) in enumerate(panels):
    x,y=(i%2)*(W+12),(i//2)*(H+44); sheet.paste(shots[i],(x,y+44)); dr.text((x+12,y+6),name,font=font,fill=(236,232,222))
sheet.save(OUT)
for n,t in [('现状石基',ash),('现状街石',sett),('128石基',proc(ASH,**hi)),('深缝石基',proc(ASH,mortar_shade=51)),('色差石基',mottle(ash,1,7)),('新石基',new_ash),('新踏步',new_set),('原版石砖',brick)]:
    print(n,t.shape[0],'相对明暗差 %.1f%%'%rel(t))
