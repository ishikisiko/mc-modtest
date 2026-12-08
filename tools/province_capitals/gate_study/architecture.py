"""三处城门外形研究。坐标为整格，正 Z 朝城外。"""
from copy import deepcopy


class Masonry:
    def __init__(self, original):
        self.gate = deepcopy(original)
        self.parts = self.gate['boxes'] = []
        self.blocks = {}

    def fill(self, x0, x1, y0, y1, z0, z1, material):
        assert x0 <= x1 and y0 <= y1 and z0 <= z1
        self.parts.append([(x0+x1+1)/2, y0, (z0+z1+1)/2,
                           x1-x0+1, y1-y0+1, z1-z0+1, material])

    def arch(self, outer, half, depth, top, bays, ring='stone'):
        """整层砌起主券与侧墙。侧壁凹龛留有石背，城内只透出窄窗。"""
        f=self.fill
        for y in range(-3,top+1):
            opening=half if y<=5 else {6:half-1,7:half-2,8:1}.get(y,-1)
            stone='accent' if y<=1 else 'stone'
            if opening<0:
                f(0,0,y,y,-depth,depth,stone)
            for side,(bay,radii) in zip((-1,1),bays):
                def course(a,b,back,front,material=stone):
                    if a>b:return
                    x0,x1=sorted((side*a,side*b))
                    f(x0,x1,y,y,back,front,material)
                start=max(1,opening+1)
                radius=radii[y-3] if 3<=y<3+len(radii) else None
                if radius is None:
                    course(start,outer,-depth,depth)
                else:
                    left,right=bay-radius,bay+radius
                    course(start,left-1,-depth,depth)
                    course(right+1,outer,-depth,depth)
                    if 4<=y<=6:
                        course(left,bay-1,-depth,depth-2)
                        course(bay+1,right,-depth,depth-2)
                    else:
                        course(left,right,-depth,depth-2)
                # 门脚沿街面转进侧墙。底座挑出一格，窗台只在凹龛下出挑。
                toe=2 if y<=1 else 1
                course(outer-1,outer,-depth-toe,depth+toe)
                if y<=1:
                    course(half+1,outer,-depth-1,depth+1)
                if y==2:
                    course(bay-radii[0]-1,bay+radii[0]+1,depth,depth+1)
                if y<=top-3:
                    course(outer+1,outer+3,-2,2)
                if 0<=y<=8:
                    for z in (-depth-1,depth+1):
                        course(opening+1,opening+2,z,z,ring)
                if y in (9,10):
                    for z in (-depth-1,depth+1):
                        course(0,2 if y==9 else 1,z,z,ring)
        f(-outer,outer,top,top,-depth-1,depth+1,'stone')

    def watchtower(self,cx,cz,radius,depth,height):
        """削角墩台下宽上收，正面与两山各有内窄外宽的瞭望口。"""
        f=self.fill
        for y in range(-8,height+1):
            foot=int(y<=2)
            r=radius+foot
            d=depth+foot
            material='accent' if y<=1 else 'stone'
            for dz in range(-d,d+1):
                cut=max(0,abs(dz)-d+2)
                left,right=cx-r+cut,cx+r-cut
                z=cz+dz
                if height-7<=y<=height-3 and dz>=d-1:
                    slit=1 if dz==d else 0
                    f(left,cx-slit-1,y,y,z,z,material)
                    f(cx+slit+1,right,y,y,z,z,material)
                elif height-7<=y<=height-3 and dz==0:
                    f(left+2,right-2,y,y,z,z,material)
                else:
                    f(left,right,y,y,z,z,material)
        for dz in range(-depth-1,depth+2):
            cut=max(0,abs(dz)-depth+1)
            f(cx-radius-1+cut,cx+radius+1-cut,height+1,height+1,cz+dz,cz+dz,'stone')

    def put(self,x,y,z,block,**props):
        state=block if ':' in block else 'minecraft:'+block
        if props:state+='['+','.join(f'{k}={v}' for k,v in sorted(props.items()))+']'
        self.blocks[x,y,z]=state

    def slab(self,x,y,z,material='deepslate_tile',half='bottom'):
        self.put(x,y,z,material+'_slab',type=half,waterlogged='false')

    def stair(self,x,y,z,material,face,half='bottom'):
        self.put(x,y,z,material+'_stairs',facing=face,half=half,shape='straight',waterlogged='false')

    def shutter(self,x,y,z,face):
        self.put(x,y,z,'dark_oak_trapdoor',facing=face,half='bottom',open='true',powered='false',waterlogged='false')

    def roof(self,cx,cz,y,width,depth,turn=False):
        """瓦坡在正脊附近升陡，四角起翘。檐边半砖逐格随翼角抬起。"""
        def point(x,z):return (cx+z,cz-x) if turn else (cx+x,cz+z)
        half_levels=(0,0,1,2,4,6,8,10,12,14)
        for z in range(-depth,depth+1):
            for x in range(-width,width+1):
                side=width-abs(x)
                edge=depth-abs(z)
                k=edge if turn else min(side,edge)
                corner=max(0,3-max(side,edge))
                h=half_levels[min(k,len(half_levels)-1)]+corner
                xx,zz=point(x,z)
                if edge==0 or side==0:
                    self.slab(xx,y+h//2,zz,half='top' if h%2 else 'bottom')
                else:
                    self.fill(xx,xx,y+(h-1)//2,y+h//2,zz,zz,'tile')
        ridge=width-1 if turn else width-depth
        for x in range(-ridge-1,ridge+2):
            xx,zz=point(x,0)
            self.slab(xx,y+half_levels[depth]//2+1,zz)
        # 山花封到脊下，端部有厚度。两山的檐角通过瓦坡相接。
        for side in (-1,1):
            for z in range(-depth+2,depth-1):
                h=half_levels[depth-abs(z)]//2
                xx,zz=point(side*(width-3 if turn else ridge),z)
                if turn:
                    for level in range(y-1,y+h):
                        if z==0 or level==y-1 or level==y+h-1:
                            self.fill(xx,xx,level,level,zz,zz,'wood')
                        else:
                            self.put(xx,level,zz,'yuanxian:manor_town_warm_plaster')
                elif h:
                    self.fill(xx,xx,y-1,y+h-1,zz,zz,'wood')

    def chamber(self,cx,cz,y,width,depth,height,bays):
        """白灰板壁退到柱线内一格；采光窗有木窗扇，柱头支承前后挑檐。"""
        f=self.fill
        f(cx-width-1,cx+width+1,y,y,cz-depth-1,cz+depth+1,'wood')
        for end in (-1,1):
            x=cx+end*width
            for z in range(cz-depth+1,cz+depth):
                for h in range(1,height):
                    if z!=cz or h not in (3,4):
                        self.put(x,y+h,z,'yuanxian:manor_town_warm_plaster')
        for side,face in ((-1,'south'),(1,'north')):
            z=cz+side*depth
            for left,right in zip(bays,bays[1:]):
                center=(left+right)//2
                for x in range(left+1,right):
                    for h in range(1,height):
                        if h in (2,3,4) and abs(x-center)<=1:
                            if h<=3 and abs(x-center)==1:self.shutter(cx+x,y+h,z-side,face)
                        else:self.put(cx+x,y+h,z-side,'yuanxian:manor_town_warm_plaster')
                f(cx+left+1,cx+right-1,y+1,y+1,z,z,'wood')
            f(cx-width-1,cx+width+1,y+height,y+height,z,z,'wood')
            for x in bays:
                f(cx+x,cx+x,y+1,y+height-1,z,z,'wood')
                self.stair(cx+x,y+height-1,z+side,'dark_oak',face,'top')
            for x in ((bays[0]+bays[1])//2,(bays[-2]+bays[-1])//2):
                self.put(cx+x,y+height-1,z,'lantern',hanging='true',waterlogged='false')

    def battlement(self,left,right,y,z):
        self.fill(left,right,y,y,z,z,'stone')
        for x in range(left,right+1,4):
            self.fill(x,min(x+1,right),y+1,y+1,z,z,'stone')
            for u in range(x,min(x+2,right+1)):self.slab(u,y+2,z,'stone_brick')

    def court_wall(self,side,start,end,front):
        """前院两壁逐段退低，白墙随深度分台并连续覆瓦。"""
        for z in range(start,end+1):
            tier=min(2,(z-start)//5)
            x=side*(front+tier)
            top=11-tier*2
            inner=side*(front-1)
            left,right=sorted((inner,x))
            self.fill(left,right,-6,1,z,z,'accent')
            self.fill(left,right,2,4,z,z,'stone')
            for u in range(left,right+1):
                for h in range(5,top):
                    self.put(u,h,z,'yuanxian:manor_town_warm_plaster')
            self.fill(left-1,right+1,top,top,z,z,'tile')
            for u in range(left-1,right+2):self.slab(u,top+1,z)

    def finish(self,y,z):
        self.fill(-2,2,y,y,z,z,'wood')
        self.gate['plaque']=[0,y,z]
        self.gate['fittings']=[[*p,state] for p,state in sorted(self.blocks.items())]
        return self.gate


def redesign(original):
    m=Masonry(original)
    if original['id']=='donghuang-south':
        # 主楼正压券心。低翼斜向回接城墙，左右不再各起亭子。
        m.arch(13,4,4,10,((10,(2,)*4),(10,(2,)*4)))
        for side in (-1,1):
            for i in range(12):
                x=side*(14+i)
                height=9-i//4
                z=2-i//3
                m.fill(x,x,-6,height,z-5,z+2,'stone')
                m.fill(x,x,-6,1,z-6,z+3,'accent')
                m.fill(x,x,height+1,height+1,z+2,z+2,'stone')
                if i%4<2:
                    m.fill(x,x,height+2,height+2,z+2,z+2,'stone')
                    m.slab(x,height+3,z+2,'stone_brick')
        m.chamber(0,-1,11,12,4,6,[-12,-6,0,6,12])
        m.roof(0,-1,18,16,7)
        m.chamber(0,-2,21,8,3,5,[-8,-3,3,8])
        m.roof(0,-2,27,12,6)
        return m.finish(10,5)
    if original['id']=='donghuang-north':
        # 崖侧角台留作露天巡守，木闸楼横跨道路，河岸一边留低。
        m.arch(9,3,3,10,((7,(1,)*4),(7,(1,)*4)))
        m.watchtower(-13,0,5,4,15)
        m.battlement(-18,-8,17,4)
        m.battlement(-18,-8,17,-4)
        for x in (-18,-8):
            for z in range(-3,4):
                m.fill(x,x,17,17,z,z,'stone')
                if z%4<2:m.slab(x,18,z,'stone_brick')
        m.chamber(-1,-2,11,9,4,7,[-9,-4,1,5,9])
        m.roof(-1,-2,19,13,7)
        # 楼梯沿岸线在城内落地，步面朝门楼升高。
        for i in range(15):
            z=-18+i
            m.fill(8,11,-7,i-5,z,z,'stone')
            for x in range(8,11):m.stair(x,i-4,z,'stone_brick','south')
            m.fill(11,11,i-4,i-3,z,z,'stone')
        m.fill(7,11,-6,10,-3,2,'stone')
        m.battlement(8,11,11,2)
        m.battlement(12,13,7,2)
        return m.finish(10,4)
    if original['id']=='lingyue':
        # 临路的影壁向山门折入，形成纵深十余格的门院。后殿山面朝来路。
        m.arch(11,4,4,11,((9,(1,)*5),(9,(1,)*5)),ring='cut')
        for side in (-1,1):
            m.court_wall(side,3,18,11)
            a,b=sorted((side*13,side*22))
            m.fill(a,b,-6,5,-3,1,'stone')
            m.battlement(a,b,6,1)
        m.chamber(0,-1,12,7,5,6,[-7,-3,3,7])
        m.roof(0,-2,19,11,8,turn=True)
        # 灯从院墙端头向内挑出，保持从来路望向山面和券洞的完整视线。
        for side in (-1,1):
            x=side*10
            m.fill(min(x,side*12),max(x,side*12),7,7,17,17,'wood')
            m.put(x,6,17,'lantern',hanging='true',waterlogged='false')
        return m.finish(10,5)
    raise ValueError(original['id'])
