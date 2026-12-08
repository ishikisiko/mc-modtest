"""三处城门外形研究。坐标为整格，正 Z 朝城外。"""
from copy import deepcopy
from itertools import groupby


class Masonry:
    def __init__(self, original):
        self.gate = deepcopy(original)
        self.parts = self.gate['boxes'] = []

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

    def stair_wing(self,side,start,count,y,z,depth):
        """沿墙的石阶朝门楼逐级升高，靠外的一边同材做矮护墙。"""
        for i in range(count):
            x=side*(start-i)
            top=y+i
            self.fill(x,x,-5,top,z,z+depth-1,'stone')
            self.fill(x,x,top+1,top+1,z+depth-1,z+depth-1,'stone')

    def bridge_pier(self,side):
        """侧跨的拱洞从高台上起券，三个券洞共承一条完整的廊面。"""
        f=self.fill
        for y in range(-5,14):
            gap=0 if y<4 or y>11 else {9:3,10:2,11:1}.get(y,4)
            material='accent' if y<=1 else 'stone'
            for x in range(8,23):
                if gap and abs(x-15)<gap:continue
                u=side*x
                projection=2 if x>=20 or x<=10 else 0
                f(u,u,y,y,-3-projection,3+projection,material)
                if gap and abs(x-15)==gap:
                    f(u,u,y,y,4,4,'cut')
        a,b=sorted((side*8,side*22))
        f(a,b,13,13,-6,6,'cut')

    def roof(self,cx,cz,y,width,depth,hip=3):
        """四面落水。前后坡延伸至翼角，山面的坡从侧檐一直收至正脊。"""
        f=self.fill
        ridge=width-hip-1
        for z in range(-depth,depth+1):
            course=depth-abs(z)
            def tile_level(x):
                end=width-abs(x)
                slope=min(course,(end*depth)//(hip+1))
                lift=int(end<=1 and abs(z)>=depth-1)
                return y+(max(0,slope-1)*3+1)//4+lift
            for level,run in groupby(range(-width,width+1),tile_level):
                xs=list(run)
                f(cx+xs[0],cx+xs[-1],level,level,cz+z,cz+z,'tile')
        peak=y+(max(0,depth-1)*3+1)//4
        f(cx-ridge-1,cx+ridge+1,peak+1,peak+1,cz,cz,'tile')
        # 外露的椽头搭在柱线上，间距沿正面和背面一致。
        for x in range(cx-width+2,cx+width-1,3):
            for side in (-1,1):
                a,b=sorted((cz+side*(depth-2),cz+side*(depth-1)))
                f(x,x,y-1,y-1,a,b,'wood')
        for side in (-1,1):
            x=cx+side*ridge
            for z in range(-depth+1,depth):
                h=(max(0,depth-abs(z)-1)*3+1)//4
                if h:f(x,x,y,y+h-1,cz+z,cz+z,'wood')

    def hall(self,cx,cz,y,columns,depth,height,closed=False):
        f=self.fill
        x0,x1=cx+columns[0],cx+columns[-1]
        f(x0-1,x1+1,y,y,cz-depth-1,cz+depth+1,'wood')
        for side in (-1,1):
            z=cz+side*depth
            inset=z-side
            f(x0-1,x1+1,y+height+1,y+height+1,z,z,'wood')
            for dx in columns:
                x=cx+dx
                f(x,x,y+1,y+height,z,z,'wood')
                a,b=sorted((z,z+side))
                f(x,x,y+height,y+height,a,b,'wood')
                f(x-1,x+1,y+height+1,y+height+1,z+side,z+side,'wood')
            for left,right in zip(columns,columns[1:]):
                a,b=cx+left+1,cx+right-1
                # 窗槛退到柱后；宽开间的边窗加竖梃，中间仍可望进楼内。
                if closed:
                    f(a,b,y+1,y+1,inset,inset,'wood')
                    if right-left>=5 and (left==columns[0] or right==columns[-1]):
                        x=(a+b)//2
                        f(x,x,y+2,y+height-1,inset,inset,'wood')
                elif right-left>=4:
                    f(a,b,y+2,y+2,inset,inset,'wood')

        if closed:
            # 山面板壁夹在两排檐柱之间，两端各留一扇窄窗。高望楼的腰梁从窗下穿过。
            for x in (x0+1,x1-1):
                f(x,x,y+1,y+1,cz-depth+1,cz+depth-1,'wood')
                f(x,x,y+height-1,y+height,cz-depth+1,cz+depth-1,'wood')
                f(x,x,y+2,y+height-2,cz,cz,'wood')
            for side in (-1,1):
                screen=cz+side*(depth-1)
                for a,b in ((columns[0],columns[1]),(columns[-2],columns[-1])):
                    # 边间的窗楣下凹一格。两片矮裙板和靠柱窗梃围住真正的窗洞。
                    f(cx+a+1,cx+b-1,y+height-1,y+height-1,screen,screen,'wood')
                    if height>=5:
                        f(cx+a+1,cx+b-1,y+2,y+2,screen,screen,'wood')
            if height>=6:
                f(x0,x1,y+2,y+2,cz+depth,cz+depth,'wood')

    def finish(self,y,z):
        self.fill(-2,2,y,y,z,z,'wood')
        self.gate['plaque']=[0,y,z]
        return self.gate


def redesign(original):
    m=Masonry(original)
    if original['id']=='donghuang-south':
        # 两座削角门阙前出到路口，中间的正楼退在两阙之间。
        bay=(8,(1,)*4)
        m.arch(10,4,2,12,(bay,bay))
        for x in (-15,15):
            m.watchtower(x,0,5,4,16)
            m.hall(x,0,18,[-4,0,4],3,4)
            m.roof(x,0,24,7,5,3)
        m.hall(0,-2,13,[-9,-4,4,9],3,4,True)
        m.roof(0,-2,19,12,6,4)
        return m.finish(11,3)
    if original['id']=='donghuang-north':
        # 高墩上的望楼独占靠崖一翼，另一翼为可辨认的露天登墙梯。
        m.arch(9,3,3,10,((7,(1,)*4),(7,(1,)*4)))
        m.watchtower(-13,1,5,5,19)
        m.hall(-13,1,21,[-4,0,4],3,5,True)
        m.roof(-13,1,28,7,5,3)
        m.hall(0,-1,11,[-6,0,6],2,4)
        m.roof(0,-1,17,8,4,3)
        # 梯脚落在城内岸线上。楼梯沿墙折回平台，前端止于石驳岸。
        for i in range(15):
            z=-18+i
            m.fill(8,11,-7,i-4,z,z,'stone')
            m.fill(11,11,i-3,i-3,z,z,'stone')
        m.fill(7,11,-6,10,-3,2,'stone')
        m.fill(12,13,-6,6,-2,2,'accent')
        return m.finish(10,4)
    if original['id']=='lingyue':
        # 两侧的高位券洞与中央通行门洞连成桥台，上覆一条贯通的长廊。
        bay=(7,(1,)*4)
        m.arch(9,4,4,13,(bay,bay),ring='cut')
        for side in (-1,1):
            m.bridge_pier(side)
            m.stair_wing(side,28,7,0,1,4)
        m.hall(0,0,14,[-21,-15,-9,-4,4,9,15,21],3,5)
        m.roof(0,0,21,24,6,4)
        return m.finish(11,5)
    raise ValueError(original['id'])
