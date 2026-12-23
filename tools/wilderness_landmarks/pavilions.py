"""Two architectural maquettes for the wilderness review."""
from math import ceil, floor

from .geometry import Model


def rail(m, a, b, y, material, stone=False):
    """Straight rails or stepped diagonals between the octagonal posts."""
    x0,z0=a
    x1,z1=b
    count=max(1,ceil(max(abs(x1-x0),abs(z1-z0))/.52))
    for i in range(count):
        u,v=i/count,(i+1)/count
        x,x2=x0+(x1-x0)*u,x0+(x1-x0)*v
        z,z2=z0+(z1-z0)*u,z0+(z1-z0)*v
        inset=.13 if stone else .095
        for rise in (.31,.77):
            m.part(min(x,x2)-inset,y+rise,min(z,z2)-inset,max(x,x2)+inset,
                   y+rise+(.16 if stone else .13),max(z,z2)+inset,material)
    for i in range(ceil(count/2)+1):
        t=min(1,i*2/count)
        x,z=x0+(x1-x0)*t,z0+(z1-z0)*t
        m.part(x-.115,y,z-.115,x+.115,y+.93,z+.115,material)


def steps(m,x,z,width, count, start=0,material="pave_light"):
    """Two half-block rises per block, extending toward decreasing Z."""
    for i in range(count):
        top=start+(i+1)*.5
        near=z-i*.5
        m.part(x,start-.0625,near-.5,x+width,top,near,material)
        m.part(x+.10,top-.115,near-.065,x+width-.10,top-.04,near-.005,"pave_edge")


def bench(m, x0,z0,x1,z1,y,mat="cedar"):
    for x in (x0+.14,x1-.38):
        m.part(x,y,z0+.09,x+.26,y+.40,z1-.08,"pave_edge")
    m.part(x0,y+.37,z0,x1,y+.56,z1,mat)
    m.part(x0+.10,y+.55,z0+.03,x1-.10,y+.79,z0+.12,mat)


def timber(m,x,z,y,top,color,collar,cone=True):
    """Stone plinth, a solid pillar and paired bearing blocks."""
    m.part(x-.47,y,z-.47,x+.47,y+.18,z+.47,"pave_edge")
    m.part(x-.36,y+.18,z-.36,x+.36,y+.33,z+.36,"pave_light")
    m.part(x-.255,y+.33,z-.255,x+.255,top-.29,z+.255,color)
    m.part(x-.30,y+.34,z-.30,x+.30,y+.48,z+.30,collar)
    m.part(x-.31,top-.45,z-.31,x+.31,top-.25,z+.31,collar)
    m.part(x-.44,top-.28,z-.33,x+.44,top+.065,z+.33,color)
    m.part(x-.36,top-.11,z-.49,x+.36,top+.16,z+.49,color)
    if cone:
        m.part(x-.52,top+.09,z-.21,x+.52,top+.26,z+.21,collar)
        m.part(x-.19,top+.09,z-.53,x+.19,top+.26,z+.53,collar)


def beam(m, a,b,y,material,thick=.44):
    x0,z0=a
    x1,z1=b
    count=max(1,ceil(max(abs(x1-x0),abs(z1-z0))/.48)) if x0!=x1 and z0!=z1 else 1
    for i in range(count):
        t,u=i/count,(i+1)/count
        x,z=x0+(x1-x0)*t,z0+(z1-z0)*t
        X,Z=x0+(x1-x0)*u,z0+(z1-z0)*u
        edge=thick/2
        m.part(min(x,X)-edge,y,min(z,Z)-edge,max(x,X)+edge,y+.30,max(z,Z)+edge,material)
        m.part(min(x,X)-edge+.035,y-.095,min(z,Z)-edge+.035,
               max(x,X)+edge-.035,y-.014,max(z,Z)+edge-.035,"wood_trim")


def roof(m,origin,dimensions,height,palette,lapped_axis=None):
    """Join half-block roof courses into a thick, uninterrupted timber-and-tile surface."""
    x0,z0=origin
    nx,nz=dimensions
    rows={}
    for j in range(nz):
        for i in range(nx):
            x,z=x0+i*.5+.25,z0+j*.5+.25
            level=height(x,z)
            if level is not None:
                rows[i,j]=round(level*8)/8
    assert rows
    for (i,j),y in rows.items():
        x,z=x0+i*.5,z0+j*.5
        neighbors=[rows.get((i-1,j)),rows.get((i+1,j)),rows.get((i,j-1)),rows.get((i,j+1))]
        low=min([y-.30]+[other-.14 for other in neighbors if other is not None])
        edge=any(other is None for other in neighbors)
        sig=(43*i+31*j+i*j*7)%19
        tile=palette[2] if edge or sig==0 else (palette[1] if sig in (4,8,17) else palette[0])
        # Neighbouring sloped courses still share solid backing at their lower ends.
        m.part(x,low,z,x+.5,y-.17,z+.5,"cedar" if edge else "roof_back",cut=True)
        m.part(x,y-.17,z,x+.5,y,z+.5,tile,cut=True)
        along_x=lapped_axis=="z" or (lapped_axis is None and neighbors[0] is not None and
            neighbors[1] is not None and abs(neighbors[0]-neighbors[1])<.24)
        if along_x and i%2==1:
            m.part(x+.07,y,z,x+.19,y+.07,z+.5,palette[2],cut=True)
        elif not along_x and j%2==0:
            m.part(x,y,z+.28,x+.5,y+.055,z+.40,palette[2],cut=True)
    return rows


def bear_roof(m, anchors, base, material):
    roof_parts=[p for p in m.parts if p[7] and p[6] in ("roof_back","cedar") and p[1]>base-.45]
    for x,z in anchors:
        candidates=[p for p in roof_parts if p[0]<=x<p[3] and p[2]<=z<p[5]]
        assert candidates, (m.seed,x,z)
        ceiling=min(p[1] for p in candidates)
        m.part(x-.19,min(base-.10,ceiling-.06),z-.19,x+.19,max(base+.06,ceiling+.10),z+.19,material,cut=True)


def octagon(cx,cz,wx,wz,y,rise,flat=.0,tail=.34):
    def surface(x,z):
        nx,nz=abs(x-cx)/wx,abs(z-cz)/wz
        radius=max(nx,nz,(nx+nz)/1.56)
        if radius>1:
            return None
        inner=min(1,(1-radius)/(1-flat))
        nose=max(0,(radius-.66)/.34)
        corner=max(0,min(nx,nz)-.19)*nose*tail
        return y+rise*(.25*inner+.75*inner**1.55)+corner
    return surface


def rocks(m, locations):
    for x,y,z,mat,h in locations:
        m.rubble(x,y,z,mat,h,.87)


def thin_pine(m):
    """An example for the preview, modelled from log and leaf blocks."""
    m.fill(1,1,4,2,7,5,"pine_bark")
    m.fill(1,0,4,3,1,5,"pine_bark")
    m.fill(1,4,3,2,5,6,"pine_bark")
    m.fill(0,4,5,2,5,6,"pine_bark")
    m.fill(2,5,3,3,7,4,"pine_bark")
    m.fill(1,6,3,4,7,4,"pine_bark")
    m.fill(1,7,3,2,8,5,"pine_bark")
    # Flattened sprays offset along the two branches, with visible trunk between them.
    for cy,center_x,center_z,rw,rd in ((5,1,6,2,2),(7,3,3,2,2),(8,1,4,2,2)):
        for dy in (-1,0,1):
            limit=rw+rd-(1+abs(dy)*2)
            right=3 if cy==5 else 5
            for x in range(max(0,center_x-rw),min(right,center_x+rw+1)):
                for z in range(center_z-rd,center_z+rd+1):
                    if abs(x-center_x)+abs(z-center_z)>limit or (x,cy+dy,z) in m.cells:
                        continue
                    m.cell(x,cy+dy,z,"pine_tips" if (x+z+dy)%5==0 else "conifer")
    m.cell(1,10,4,"pine_tips")


def rain_pavilion():
    m=Model(13,12,7)
    def surface(x,z):
        if x<3:
            if z<2: return 4 if x==0 else 3
            if z<4: return 2
            if z<6: return 1
            if z<11: return -1
        if z<2 and x<6: return 1
        return 0
    m.ground("cliff",surface,bottom=-3)
    m.fill(0,3,0,2,4,2,"slate",alternate="mossstone")
    m.fill(0,1,2,1,3,5,"slate",alternate="mossstone")
    m.fill(2,0,4,3,2,6,"slate",alternate="mossstone")
    m.fill(0,-1,8,1,1,10,"mossstone",alternate="slate")
    # 泉眼藏在顶岩下，水沿一格宽的石槽跌两级落进潭里。水位写成游戏里流稳后的样子。
    m.clear(1,2,1,2,3,2)
    m.clear(1,1,2,2,2,4)
    m.clear(1,0,4,2,1,6)
    for y,z,level in ((2,1,0),(2,2,1),(1,2,8),(1,3,1),(1,4,2),(0,4,8),(0,5,1),(0,6,2)):
        m.stream(1,y,z,level)
    m.water(0,6,3,11,-1,0)

    m.fill(3,0,2,12,1,9,"mossstone",alternate="slate")
    m.part(3,1,2,12,1.50,9,"pave_light")
    m.part(3,1.13,2,3.11,1.29,9,"pave_edge")
    m.part(3,.93,8.94,12,1.20,9.05,"pave_edge")
    for x in range(4,12):
        m.part(x,1.225,8.98,x+.91,1.47,9.13,"pave_light")
    steps(m,6.0,12,3.0,3)
    m.part(6,0,9,9,1.50,10.5,"pave_light")
    for a in (5.3,9.05):
        m.part(a,0,10.0,a+.65,.60,12,"mossstone")
        m.part(a,.59,10.0,a+.65,.71,12,"pave_edge")
        m.part(a,.65,9,a+.65,1.43,10.0,"pave_light")

    xL,xR,zB,zF=4.0,11.15,3.05,8.20
    for x,z in ((xL,zB),(xR,zB),(xL,zF),(xR,zF)):
        timber(m,x,z,1.50,4.49,"cedar","wood_trim")
    for a,b in (((xL,zB),(xR,zB)),((xL,zF),(xR,zF)),((xL,zB),(xL,zF)),((xR,zB),(xR,zF))):
        beam(m,a,b,4.21,"cedar",.49)
    for x in (4.45,5.5,6.55,7.6,8.65,9.7,10.75):
        m.part(x,4.40,2.13,x+.16,4.58,9.28,"wood_trim",cut=True)
    # The back wall reaches sitting height. Timber spacing still shows the rock shoulder.
    m.part(4.36,1.5,2.68,10.80,2.24,3.18,"mossstone")
    m.part(4.31,2.21,2.63,10.88,2.35,3.22,"pave_edge")
    bench(m,5.0,3.37,9.96,4.02,1.5)
    for x in (5.23,7.32,9.43):
        m.part(x,2.37,2.79,x+.16,3.7,3.04,"cedar")
    m.part(4.38,3.23,2.77,10.78,3.36,3.04,"wood_trim")
    rail(m,(4,3.3),(4,8.05),1.5,"cedar")
    rail(m,(11.14,3.3),(11.14,7.95),1.5,"cedar")
    rail(m,(4.28,8.21),(5.58,8.21),1.5,"cedar")
    rail(m,(9.56,8.21),(10.86,8.21),1.5,"cedar")
    m.lamp(4.63,2.90,7.93,"warm","bronze",True)
    m.lamp(10.54,2.90,7.93,"warm","bronze",True)
    # A side beam carries the spout and chain over a stone catch basin.
    m.part(3.02,4.36,7.055,4.24,4.53,7.29,"cedar")
    m.part(2.97,4.45,7.073,3.18,4.58,7.27,"bronze_pat")
    for j in range(10):
        y=4.34-j*.29
        dx=(j%2)*.07
        m.part(3.00+dx,y,7.13,3.11+dx,y+.31,7.22,"bronze")
    m.part(2.94,1.075,6.93,3.24,1.42,7.46,"mossstone")
    m.part(2.92,1.38,6.90,3.37,1.62,7.49,"pave_edge")
    m.part(2.98,1.62,6.96,3.32,1.69,7.44,"water")

    def folded(x,z):
        from_ridge=abs(z-5.25)/(3.75 if z<5.25 else 5.25)
        xend=abs(x-7.5)/5
        if xend>.96 and from_ridge<.23:
            return None
        climb=max(0,1-from_ridge)
        corner=max(0,(xend-.64)/.36)*max(0,(from_ridge-.55)/.45)
        # Lower pitch at the eave and a lift at the actual ends.
        return 4.68+1.96*(.27*climb+.73*climb**1.68)+.54*corner
    roof(m,(2.5,1.5),(20,18),folded,("rain_tile","rain_tile_deep","rain_tile_cap"),lapped_axis="z")
    bear_roof(m,((xL,zB),(xR,zB),(xL,zF),(xR,zF)),4.68,"wood_trim")
    m.part(3.05,6.46,4.91,11.97,6.74,5.61,"rain_tile_deep",cut=True)
    m.part(3.09,6.71,5.05,11.95,6.88,5.43,"rain_tile_cap",cut=True)
    for a in (3.04,11.42):
        m.part(a,6.76,5.01,a+.55,7.01,5.49,"rain_tile_deep",cut=True)
        m.part(a+.13,6.94,5.065,a+.46,7.19,5.40,"bronze_pat",cut=True)
    m.part(5.45,3.92,8.27,9.43,4.15,8.42,"wood_trim")
    m.part(6.76,3.65,8.28,8.21,4.10,8.48,"cedar")
    for a in (6.98,7.28,7.65,7.98):
        m.part(a,3.79,8.467,a+.08,3.98,8.55,"bronze_pat")
    rocks(m,[(12,0,9,"mossstone",.72),(2,-1,10,"slate",1.42),(0,0,11,"mossstone",.72),
             (12,0,2,"slate",.88),(2,1,5,"mossstone",.6)])
    for x,y,z in ((12,0,11),(12,0,10),(0,0,10),(0,2,3),(2,3,0),(4,1,1)):
        m.plant(x,y,z,"fern",.68)
    m.pin("瀑布一侧的长檐",3.57,4.95,8.73)
    m.pin("沿岩纳凉的长凳",6.45,2.21,3.81)
    m.pin("亭外的小落水",1.87,2.39,3.4)
    m.approach(7.53,.5,11.67)
    return m


def cloud_pavilion():
    m=Model(15,14,28)
    def surface(x,z):
        if x<=2 and z<7: return 1
        if z==0 and x<8: return 1
        if x>11 and z>10: return -1 if (x+z)>24 else 0
        return 0
    m.ground("pine",surface,bottom=-3)
    thin_pine(m)
    cx,cz=8.75,6.55
    # A cut-corner stone terrace joins the open pine landing on the west.
    for z in range(2,12):
        for x in range(4,14):
            u,v=abs(x+.5-cx)/5.3,abs(z+.5-cz)/5.75
            if u+v>1.62 or u>1 or v>1:
                continue
            m.cell(x,0,z,"mossstone" if (x*3+z)%7==0 else "dressed")
            mat="pave_edge" if u>.76 or v>.78 else "pave_light"
            m.part(x,1,z,x+1,1.5,z+1,mat)
    m.fill(2,0,4,6,1,8,"dressed",alternate="mossstone")
    m.part(2,1,4,6,1.5,8,"pave_light")
    for x in (2,3):
        m.part(x,1.05,7.96,x+.94,1.24,8.10,"pave_edge")
    m.part(6.94,.5,11,10.17,1.50,12,"pave_light")
    steps(m,7,14,3,3,start=0)
    m.part(7,0,12,10,1.5,12.5,"pave_light")
    for x in (6.22,10.12):
        m.part(x,0,12,x+.59,.55,14,"pave_edge")
        m.part(x,.48,11.55,x+.59,1.13,13,"pave_light")

    corners=[(6.63,2.97),(10.87,2.97),(12.50,4.64),(12.5,8.37),
             (10.87,10.06),(6.63,10.06),(5.0,8.37),(5.0,4.64)]
    for x,z in corners:
        timber(m,x,z,1.5,4.66,"lacquer","lacquer_trim")
    for a,b in zip(corners,corners[1:]+corners[:1]):
        beam(m,a,b,4.35,"lacquer")
    for a,b in ((corners[0],corners[1]),(corners[1],corners[2]),(corners[2],corners[3]),
                (corners[3],corners[4]),(corners[5],corners[6]),(corners[7],corners[0])):
        rail(m,a,b,1.5,"pave_edge",stone=True)
    rail(m,(2.12,4.4),(2.12,7.54),1.5,"pave_edge",stone=True)
    rail(m,(2.25,7.75),(4.1,7.75),1.5,"pave_edge",stone=True)
    for x,z in ((6.65,9.93),(10.87,9.93)):
        for i in range(3):
            m.part(x-.15-i*.15,3.85+i*.16,z-.17,x+.15+i*.15,4.0+i*.16,z+.17,"lacquer_trim")
    m.part(5,4.35,8.01,5.58,4.52,8.21,"lacquer")
    m.part(5.47,4.01,8.06,5.58,4.39,8.17,"bronze_pat")
    m.part(11.92,4.35,8.35,12.51,4.52,8.53,"lacquer")
    m.part(11.89,4.01,8.42,12,4.39,8.53,"bronze_pat")
    m.lamp(5.52,2.83,8.11,"warm","bronze",True)
    m.lamp(11.94,2.83,8.47,"warm","bronze",True)
    # The view stays open across the centre. The table is against the pine side.
    m.part(3.03,1.5,5.46,3.63,2.06,6.14,"pave_edge")
    m.part(2.84,2.05,5.28,3.80,2.21,6.30,"pave_light")
    m.part(2.59,1.50,6.62,3.10,1.92,7.14,"pave_light")
    m.part(3.87,1.50,5.44,4.36,1.94,5.92,"pave_light")
    m.part(3.10,2.20,5.68,3.38,2.32,5.96,"bronze_pat")
    bench(m,7.13,3.32,10.24,3.82,1.5,"lacquer")
    m.part(8.27,3.92,10.07,9.28,4.29,10.27,"lacquer")
    for x in (8.41,8.67,8.94):
        m.part(x,4.02,10.265,x+.10,4.21,10.33,"bronze_pat")
    lower=octagon(cx,cz,5.48,4.99,4.78,1.51,.37,1.06)
    roof(m,(3.25,1.5),(22,20),lower,("ink_tile","ink_tile_deep","ink_tile_end"))
    bear_roof(m,corners,4.86,"lacquer_trim")
    # Pierced waist between the two roof courses. It sits on the flat centre.
    m.part(6.65,6.16,4.47,10.85,6.42,8.63,"lacquer",cut=True)
    for x,z in ((7.04,4.85),(10.47,4.85),(7.04,8.25),(10.47,8.25)):
        m.part(x-.18,6.38,z-.18,x+.18,7.42,z+.18,"lacquer_trim",cut=True)
        m.part(x-.33,7.14,z-.26,x+.33,7.43,z+.26,"lacquer",cut=True)
    for z in (4.9,8.19):
        for y in (6.5,6.93,7.19):
            m.part(7.04,y,z-.08,10.50,y+.12,z+.08,"lacquer",cut=True)
        for i in range(4):
            x=7.48+i*.79
            m.part(x-.073,6.44,z-.063,x+.073,7.29,z+.063,"lacquer_trim",cut=True)
    for x in (7.04,10.47):
        for y in (6.5,7.11):
            m.part(x-.08,y,4.86,x+.08,y+.13,8.23,"lacquer",cut=True)
        for i in range(6):
            z=5.15+i*.54
            m.part(x-.075,6.45,z-.072,x+.075,7.24,z+.072,"lacquer_trim",cut=True)
    upper=octagon(cx,cz,2.94,2.89,7.38,1.88,0,.97)
    roof(m,(5.75,3.5),(12,12),upper,("ink_tile","ink_tile_deep","ink_tile_end"))
    bear_roof(m,((7.04,4.85),(10.47,4.85),(7.04,8.25),(10.47,8.25)),7.34,"lacquer_trim")
    m.part(8.4,8.92,6.19,9.11,9.22,6.90,"ink_tile_deep",cut=True)
    m.part(8.47,9.22,6.26,9.05,9.42,6.84,"bronze_pat",cut=True)
    m.part(8.57,9.42,6.38,8.95,9.65,6.73,"pave_edge",cut=True)
    m.part(8.65,9.64,6.45,8.87,9.83,6.65,"bronze_pat",cut=True)
    for x,y,z in ((0,1,3),(1,1,6),(3,0,10),(2,0,11),(12,0,12),(14,-1,13),(14,0,9)):
        m.plant(x,y,z,"fern",.85)
    rocks(m,[(0,1,7,"slate",.77),(3,0,8,"mossstone",.71),(11,0,13,"dressed",.70),
             (13,-1,12,"mossstone",.94),(14,0,7,"slate",1.09)])
    m.pin("重檐之间的木格",9.65,7.08,8.3)
    m.pin("松下石桌",3.35,2.45,5.76)
    m.pin("向谷面敞开的停望处",8.89,2.25,9.18)
    m.approach(8.53,.50,13.65)
    return m
