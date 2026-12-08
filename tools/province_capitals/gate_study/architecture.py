"""三处城门外形研究。坐标为整格，正 Z 朝城外。"""
from copy import deepcopy


class Masonry:
    def __init__(self, original):
        self.gate = deepcopy(original)
        self.parts = self.gate['boxes'] = []

    def fill(self, x0, x1, y0, y1, z0, z1, material):
        assert x0 <= x1 and y0 <= y1 and z0 <= z1
        self.parts.append([(x0+x1+1)/2, y0, (z0+z1+1)/2,
                           x1-x0+1, y1-y0+1, z1-z0+1, material])

    def arch(self, outer, half, depth, top):
        """券圈随每层开口退进；石墩正面在拱肩两边前出。"""
        f = self.fill
        for y in range(-3, top+1):
            opening = half if y < 6 else max(-1, half-(1,2,3,half+1)[min(y-6,3)])
            if opening < 0:
                f(-outer,outer,y,y,-depth,depth,'stone')
            else:
                f(-outer,-opening-1,y,y,-depth,depth,'stone')
                f(opening+1,outer,y,y,-depth,depth,'stone')
            if 0 <= y <= 9:
                for s in (-1,1):
                    radius = max(0,opening+1)
                    a,b=sorted((s*radius,s*(radius+1)))
                    f(a,b,y,y,depth+1,depth+1,'stone')
        f(-2,2,9,9,depth+1,depth+1,'stone')
        for s in (-1,1):
            def strip(a,b,lo,hi,z0,z1,mat):
                x0,x1=sorted((s*a,s*b))
                f(x0,x1,lo,hi,z0,z1,mat)
            strip(half+4,outer,-2,1,-depth,depth+1,'stone')
            strip(half+4,outer,2,2,depth,depth+1,'stone')
            strip(half+4,outer,top-1,top-1,depth,depth+1,'stone')
            # 石扶壁有真实厚度；台脚宽、台肩窄，给正面留下凹进去的墙段。
            for lo,hi,inset in ((-2,2,3),(3,5,2),(6,top-2,1)):
                strip(outer-4,outer-1,lo,hi,depth,depth+inset,'stone')
            strip(outer-4,outer-1,2,2,depth+1,depth+3,'stone')
            strip(outer-4,outer-1,top-2,top-2,depth,depth+2,'stone')
            # 翼台衔接墙头，留出廊下空隙。
            strip(outer+1,outer+3,-2,top-3,-2,2,'stone')
            strip(outer+1,outer+3,top-2,top-2,-2,2,'stone')
        f(-outer,outer,top,top,-depth-1,depth+1,'stone')

    def roof(self,cx,cz,y,width,depth,hip=3):
        """瓦面整格连续挑出，四角逐段抬起；脊端露出一格。"""
        f=self.fill
        for z in range(-depth,depth+1):
            k=depth-abs(z)
            radius=width-min(k,hip)
            height=y+max(0,k-1)
            f(cx-radius,cx+radius,height,height,cz+z,cz+z,'tile')
            if k<=hip:
                for side in (-1,1):
                    a,b=sorted((cx+side*(radius-1),cx+side*radius))
                    f(a,b,height+1,height+1,cz+z,cz+z,'tile')
            if k==0:
                f(cx-radius+2,cx+radius-2,y-1,y-1,cz+z,cz+z,'wood')
        ridge=width-hip
        f(cx-ridge-1,cx+ridge+1,y+depth,y+depth,cz,cz,'tile')
        for s in (-1,1):
            f(cx+s*(ridge+1),cx+s*(ridge+1),y+depth+1,y+depth+1,cz,cz,'tile')
        # 山花收在侧檐之内，正脊下保留真实的屋面厚度。
        for s in (-1,1):
            x=cx+s*(ridge-1)
            for k in range(2,depth):
                f(x,x,y,y+k-2,cz-depth+k,cz+depth-k,'wood')

    def hall(self,cx,cz,y,columns,depth,height,closed=False):
        f=self.fill
        x0,x1=cx+columns[0],cx+columns[-1]
        f(x0-1,x1+1,y,y,cz-depth,cz+depth,'wood')
        for z in (cz-depth,cz+depth):
            for dx in columns:
                x=cx+dx
                f(x,x,y+1,y+height,z,z,'wood')
                f(x-1,x+1,y+height,y+height,z-1,z+1,'wood')
            f(x0-1,x1+1,y+height+1,y+height+1,z,z,'wood')
            for left,right in zip(columns,columns[1:]):
                a,b=cx+left+1,cx+right-1
                if closed:
                    inset=z+(1 if z<cz else -1)
                    f(a,b,y+1,y+1,inset,inset,'wood')
                    # 板壁和柱梁同材，窗洞整跨敞开，从路上可直接读出开间。
                    if b-a>=5:
                        f((a+b)//2,(a+b)//2,y+2,y+height-1,inset,inset,'wood')
                else:
                    f(a,b,y+1,y+1,z,z,'wood')

    def parapet(self,a,b,y,z):
        self.fill(a,b,y,y,z,z,'stone')
        for x in range(a,b+1,4):
            self.fill(x,min(x+1,b),y+1,y+1,z,z,'stone')

    def finish(self,y,z):
        self.fill(-3,3,y,y+1,z,z,'wood')
        self.gate['plaque']=[0,y+.5,z]
        return self.gate


def redesign(original):
    m=Masonry(original)
    if original['id']=='donghuang-south':
        m.arch(18,4,4,11)
        # 上檐统领谷口，下檐在前脸和两山各挑出两格。
        m.hall(0,0,12,[-13,-8,-3,3,8,13],3,4,True)
        m.roof(0,0,18,17,6,4)
        m.hall(0,0,20,[-9,-4,0,4,9],2,4,True)
        m.roof(0,0,26,13,4,3)
        for a,b in ((-20,-15),(15,20)):m.parapet(a,b,10,3)
        return m.finish(11,5)
    if original['id']=='donghuang-north':
        m.arch(14,3,3,10)
        # 高楼压在靠崖的左墩，路上方的低廊通到另一侧巡墙口。
        m.hall(-9,-1,11,[-4,0,4],3,5,True)
        m.roof(-9,-1,18,7,5,3)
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
        m.hall(0,-1,11,[-7,-3,3,7],3,7)
        m.roof(0,-1,20,10,5,3)
        return m.finish(10,5)
    raise ValueError(original['id'])
