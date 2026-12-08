"""生成本轮城门体素样件。X 横跨门面，正 Z 朝城外，Y=0 为门洞路面。"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent
# 净宽、台体宽、台体深、起拱高、屋顶式样、石/券/木/瓦/点色。
GATES = [
    ('donghuang-south','东荒','谷口南关',9,39,10,6,'楼阁','986b53 c49a72 6d4030 394d50 bd874e'),
    ('donghuang-north','东荒','长谷北关',7,31,8,6,'双楼','89634e b69a79 604336 414e50 b87948'),
    ('lingyue','灵岳','石阶南关',9,37,9,6,'双廊','75887a b4bda0 655241 3e6261 89a78e'),
    ('beiyuan','北原','朔仓南关',9,35,12,6,'厚楼','657680 a2afae 564637 3c4c53 b19465'),
    ('donghai','东海','潮港陆门',11,43,9,6,'海楼','738786 b8bca3 67483c 376765 bd8251'),
    ('ximo','西漠','背风驿门',11,41,12,6,'垛台','b78252 deb77c 754e34 665345 44948d'),
    ('nanjiang','南疆','南埠木关',9,37,10,6,'架廊','776d54 a69b74 65422f 62664e b19352'),
    ('moyu-south','魔域','低岸岩关',9,37,11,7,'铁台','554c50 87766f 483c3b 423d44 b16e49'),
    ('moyu-north','魔域','北关',7,31,9,6,'双碉','514d56 827c82 504044 48414c a87759'),
]

def build(row):
    key,province,name,span,width,depth,spring,style,colors=row
    boxes=[]
    # 每件记录中心 X、底 Y、中心 Z、宽、高、深与材料。
    def block(x,y,z,w,h,d,material):
        assert min(w,h,d)>0
        boxes.append([round(v,3) for v in (x,y,z,w,h,d)]+[material])
    def beam(x,y,z,w,h,d): block(x,y,z,w,h,d,'wood')
    def roof(x,y,z,w,d,mat='tile'):
        # 收山、出檐和逐层起翘。屋面各坡连成整面，脊兽和筒瓦随坡布置。
        layers=max(3,int(d/2))
        for j in range(layers):
            ww=w-1.25*j; dd=d-1.55*j
            block(x,y+j*.64,z,ww,.66,dd,mat)
            for side in (-1,1):
                for end in (-1,1):
                    block(x+side*(ww/2-.80),y+j*.64+.30,z+end*(dd/2-.65),1.65,.61,1.4,mat)
            for a in range(-int(ww/2)+1,int(ww/2),2):
                for end in (-1,1): block(x+a,y+j*.64+.59,z+end*(dd/2-.29),.23,.15,.57,mat)
        ww=w-1.25*(layers-1)
        block(x,y+layers*.64,z,ww+.7,.48,1.0,'trim')
        for s in (-1,1):
            block(x+s*ww/2,y+layers*.64+.38,z,.70,.85,.72,'trim')
    def gallery(x,y,z,w,d,height=3):
        block(x,y,z,w+.5,.45,d+.6,'cut')
        for X in (-w/2+.5,0,w/2-.5):
            for Z in (-d/2+.5,d/2-.5):
                beam(x+X,y+.45,z+Z,.68,height,.68)
                beam(x+X,y+height-.45,z+Z,1.4,.5,1)
                block(x+X,y+height,z+Z,2.0,.40,1.45,'trim')
        for Z in (-d/2+.35,d/2-.35):
            beam(x,y+height+.4,z+Z,w+.7,.56,.65)
            if w>7:
                for s in (-1,1):
                    block(x+s*w*.29,y+.55,z+Z,w*.32,1,.35,'wood')
                    for j in (-1,0,1):block(x+s*w*.29+j*.85,y+1.5,z+Z,.22,1.2,.22,'wood')
        roof(x,y+height+.92,z,w+3,d+3)
    half=span/2; side=(width-span)/2; face=depth/2
    # 左右墩台托住拱腹。门洞最矮处仍留足净高。
    rises=(.85,.75,.7)
    crown=spring+len(rises)+2.3
    for sign in (-1,1):
        block(sign*(half+side/2),-4,0,side,crown+4,depth,'stone')
        for j,inset in enumerate((1.6,1,.5)):
            block(sign*(half+side-2.3),-2+j*2,0,4.6+inset,2,depth+inset,'stone')
        for j in range(spring):
            for end in (-1,1):
                block(sign*(half+.62),j,end*(face+.16),1.24,.96,.72,'cut')
        for j in range(3):
            reach=sum(rises[:j+1])
            x=sign*(half-reach/2)
            block(x,spring+j,0,reach,1,depth,'stone')
            for end in (-1,1):
                block(sign*(half-reach+.58),spring+j,end*(face+.18),1.48,1,.81,'cut')
        # 两扇城门贴在门洞内壁。木扇边带与门钉压在门厚之内。
        block(sign*(half-.19),0,-.5,.38,spring+.2,min(depth-1,half),'wood')
        for j in (1,spring-1):
            block(sign*(half-.38),j,-.5,.12,.27,min(depth-1,half),'metal')
        # 敌台从主墙向城外凸出，宽基向上收分，垛口绕转角。
        bx = sign * (width/2-3.4)
        for j,(ww,dd) in enumerate([(8,3.9),(7.4,3.2),(6.8,2.6)]):
            bottom = -2 if j==0 else 2.6+(j-1)*3.0
            top = 2.6+j*3 if j<2 else crown+1.1
            block(bx,bottom,face+.32,ww,top-bottom,dd,'stone')
            block(bx,top-.32,face+.32,ww+.35,.4,dd+.35,'cut')
        for dx in (-2.6,0,2.6):
            block(bx+dx,crown+1.1,face+1.55,1.5,1.35,.9,'cut')
        for dx in (-1.5,1.5):
            block(bx+dx,6.3,face+1.65,.55,1.65,.2,'metal')
            block(bx+dx,7.94,face+1.68,1,.28,.35,'cut')
        # 旗挂在两侧石台上。城心方向仍留出完整车道。
        if style in ('楼阁','海楼','双楼','铁台','架廊','厚楼'):
            fx=sign*(half+side*.49)
            beam(fx,crown-.6,face+.5,2.0,.3,1.05)
            block(fx,crown-3.9,face+1.01,1.5,3.4,.13,'flag')
            block(fx-.41,crown-4.52,face+1.01,.64,.67,.13,'flag')
            block(fx+.41,crown-4.24,face+1.01,.64,.4,.13,'flag')
            block(fx,crown-3.48,face+1.1,.42,2.15,.12,'trim')
        # 翼台压脚、腰线与墙顶女墙
        for end in (-1,1):
            ledge=side-2
            block(sign*(half+side/2+.8),2.1,end*face,ledge,.38,.64,'cut')
            for delta in range(2,int(side)-1,3):
                block(sign*(half+delta),crown+.6,end*(face-.42),1.65,1.35,.86,'cut')
        block(sign*(half+side/2),crown,0,side+.36,.6,depth+.7,'cut')
    block(0,spring+3,0,span,crown-spring-3,depth,'stone')
    for end in (-1,1):
        block(0,spring+3,end*(face+.18),span-2*sum(rises)+1,.9,.8,'cut')
        block(0,spring+3.95,end*(face+.27),1.35,1.05,.87,'cut')
        block(0,crown,end*face,width,.55,.74,'cut')
    block(0,crown,0,span,.55,depth,'cut')
    deck=crown+.57
    if style in ('楼阁','厚楼','海楼'):
        gw=17 if style!='海楼' else 19
        if style=='厚楼':
            block(0,deck+.02,-.3,14,2.1,6,'stone')
            gallery(0,deck+2.10,-.3,gw,6,3.1)
        elif style=='海楼':
            gallery(0,deck,0,gw,6,3)
            gallery(0,deck+6.9,0,9,4,2.5)
        else: gallery(0,deck,-.5,gw,6,3.4)
    elif style in ('双楼','双廊','架廊'):
        for s in (-1,1):
            x=s*(half+side*.47)
            gallery(x,deck,-.2,7 if style!='架廊' else 6,5,3 if style!='双廊' else 4)
        if style in ('双廊','架廊'):
            gallery(0,deck-.04,-.8,span+1,3,2 if style=='双廊' else 2.8)
    else:
        for s in (-1,1):
            x=s*(width/2-4.6); bh=5 if style=='双碉' else 3
            block(x,deck,0,7,bh,depth-1,'stone')
            block(x,deck+bh,0,7.65,.6,depth-.4,'cut')
            for a in (-2.6,0,2.6):
                for b in (-1,1): block(x+a,deck+bh+.6,b*(depth/2-.9),1.35,1.4,1.05,'cut')
            for a in (-1,1):block(x+a*1.6,deck+1.4,face-.45,.42,1.3,.14,'metal')
        if style=='铁台':
            for s in (-1,1):
                for j in range(3):block(s*(half+2+j*.7),spring+2+j,.2,1.25,2.1,depth+.8,'metal')
        elif style=='垛台':
            for s in (-1,1):
                for j in range(3):block(s*(half+1.6),2+j*2,face+.12,.75,.75,.58,'accent')
    if style=='架廊':
        # 埠口潮水以上架木廊，长挑梁由墩台外成对的木柱承托。
        for sign in (-1,1):
            x=sign*(half+side*.46)
            beam(x,spring+.2,face+1.22,side-1,.55,2.55)
            for dx in (-side*.28,side*.28):
                beam(x+dx,.1,face+2,.78,spring+3.2,.80)
                for yy in (1.05,spring+1.1):
                    block(x+dx,yy,face+2,.88,.26,.9,'metal')
            beam(x,spring+1.9,face+2.05,side-1,.34,.34)
            roof(x,spring+3.6,face+1.15,side-.5,4.1)
    # 横匾置于券顶。足够退让让字从官道正面读到。
    plaque_y=crown+.96
    for x in (-3.3,3.3):beam(x,crown-.2,face+.24,.55,2.35,.54)
    block(0,plaque_y-.9,face+.45,7.7,1.95,.41,'trim')
    block(0,plaque_y-.73,face+.69,7.35,1.62,.18,'wood')
    # 侧门灯悬在墩台檐下，入口两侧各一盏。
    for s in (-1,1):
        x=s*(half+2.5);beam(x,spring+.25,face+.6,.34,.4,2.2)
        block(x,spring-.12,face+1.44,.14,.46,.14,'metal')
        block(x,spring-1.26,face+1.44,.84,1.18,.82,'lamp')
        for y in (spring-1.41,spring-.17):block(x,y,face+1.44,1.02,.18,1,'trim')
    return dict(id=key,city=province,name=name,span=span,width=width,depth=depth,spring=spring,
                style=style,palette=colors.split(),plaque=[0,plaque_y+.05,face+.8],
                boxes=boxes)

if __name__=='__main__':
    target=ROOT/'gates.json'
    target.write_text(json.dumps([build(r) for r in GATES],ensure_ascii=False,separators=(',',':')))
