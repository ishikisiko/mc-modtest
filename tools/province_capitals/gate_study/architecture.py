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

    def arch(self, outer, half, depth, top):
        """券圈向门洞内逐层收进。两侧石室的窄窗贯穿墙身。"""
        f = self.fill
        for y in range(-3, top+1):
            opening = half if y <= 5 else {6: half-1, 7: half-2, 8: 1}.get(y, -1)
            if opening < 0:
                f(0,0,y,y,-depth,depth,'stone')
            start = max(1,opening+1)
            slit = (half+outer)//2 + 1
            for side in (-1,1):
                def course(a,b,near,far):
                    x0,x1=sorted((side*a,side*b))
                    f(x0,x1,y,y,near,far,'stone')
                if 4 <= y <= 6:
                    course(start,slit-1,-depth,depth)
                    course(slit+1,outer,-depth,depth)
                else:
                    course(start,outer,-depth,depth)
                if 0 <= y <= 8:
                    for z in (-depth-1,depth+1):
                        course(opening+1,opening+2,z,z)
                if y in (9,10):
                    for z in (-depth-1,depth+1):
                        course(0,2 if y==9 else 1,z,z)
                # 门台两端以窄角柱收边，中间的石面留作窗膛。
                projection = 2 if y <= 1 else 1
                course(outer-1,outer,-depth-projection,depth+projection)
                if y in (0,2,top):
                    course(half+3,outer,-depth-1,depth+1)
                if y <= top-3:
                    course(outer+1,outer+3,-2,2)
        f(-outer,outer,top,top,-depth-1,depth+1,'stone')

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

    def parapet(self,a,b,y,z):
        self.fill(a,b,y,y,z,z,'stone')
        for x in range(a,b+1,4):
            self.fill(x,min(x+1,b),y+1,y+1,z,z,'stone')

    def finish(self,y,z):
        self.fill(-2,2,y,y,z,z,'wood')
        self.gate['plaque']=[0,y,z]
        return self.gate


def redesign(original):
    m=Masonry(original)
    if original['id']=='donghuang-south':
        m.arch(18,4,4,11)
        # 上檐统领谷口，下檐在前脸和两山各挑出两格。
        m.hall(0,0,12,[-13,-8,-3,3,8,13],3,5,True)
        m.roof(0,0,19,17,6,4)
        m.hall(0,0,22,[-9,-4,4,9],2,5,True)
        m.roof(0,0,29,13,5,3)
        for a,b in ((-20,-15),(15,20)):m.parapet(a,b,10,3)
        return m.finish(11,5)
    if original['id']=='donghuang-north':
        m.arch(14,3,3,10)
        # 高楼压在靠崖的左墩，路上方的低廊通到另一侧巡墙口。
        m.hall(-9,-1,11,[-4,0,4],3,7,True)
        m.roof(-9,-1,20,7,5,3)
        m.hall(4,0,11,[-6,-2,2,6],2,3)
        m.roof(4,0,16,8,3,2)
        m.parapet(11,17,9,3)
        return m.finish(10,4)
    if original['id']=='lingyue':
        m.arch(18,4,4,10)
        # 中跨抬高一层；两侧连廊顺着门台落低。
        for x in (-13,13):
            m.hall(x,-1,11,[-4,0,4],2,4)
            m.roof(x,-1,17,6,3,2)
        m.hall(0,-1,11,[-7,-3,3,7],3,8)
        m.roof(0,-1,21,10,5,3)
        return m.finish(10,5)
    raise ValueError(original['id'])
