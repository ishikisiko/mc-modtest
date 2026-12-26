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

    # 抬高铺石完成面到箱底。临潭侧不再在半块地板上切柱脚。
    m.fill(3, 0, 2, 12, 1, 9, "mossstone", alternate="slate")
    m.fill(3, 1, 2, 12, 2, 9, "pave_light")
    m.fill(6, 0, 9, 9, 1, 11, "pave_light")
    frame = m.frame
    for x in range(6, 9):
        frame.put(x, 0, 11, "dressed", "half")
        frame.put(x, 1, 9, "dressed", "stair")
    for x in (5, 9):
        for z in (9, 10):
            m.cell(x, 0, z, "dressed")
            frame.put(x, 1, z, "dressed", "coping")
        frame.put(x, 2, 8, "cedar", "rail")

    # 正脊沿溪，长檐压在落水链上方，端头挑出两格。
    supports = ((4, 3), (4, 8), (10, 3), (10, 8))
    frame.gable(7, 1, 10, 6, 5, 5, "rain_tile", turn=1, supports=supports)
    for x, z in supports:
        frame.column(x, z, 2, 4)
    for z in (3, 8):
        for x in range(5, 10):
            frame.put(x, 4, z, "cedar", "lintel" if x in (5, 9) else "beam")
        for x in (5, 9):
            frame.put(x, 3, z, "lantern", "lamp")
    for x in range(4, 11):
        frame.put(x, 2, 2, "cedar", "rail")
    for x in range(5, 10):
        frame.put(x, 2, 3, "cedar", "bench")
    for x in (3, 11):
        for z in range(3, 9):
            frame.put(x, 2, z, "cedar", "rail", 1)
    m.fix("water_cauldron[level=3]", 2, 2, 5)
    m.fix("chain[axis=y,waterlogged=false]", 2, 3, 5)
    m.pin("瀑布一侧的长檐", 2.5, 4.5, 7.5)
    m.pin("沿岩纳凉的长凳", 6.5, 2.5, 3.5)
    m.pin("亭外的小落水", 1.87, 2.39, 3.4)
    m.approach(7.53, .5, 11.67)
    return m


def cloud_pavilion():
    m=Model(15,14,28)
    def surface(x,z):
        if x<=2 and z<7: return 1
        if z==0 and x<8: return 1
        if x>11 and z>10: return -1 if (x+z)>24 else 0
        return 0
    m.ground("pine",surface,bottom=-3)
    m.native_tree(2, 2, "donghai_4")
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
    rocks(m,[(0,0,7,"slate",.77),(3,0,8,"mossstone",.71),(11,0,13,"dressed",.70),
             (13,-1,12,"mossstone",.94),(14,0,7,"slate",1.09)])
    m.pin("重檐之间的木格",9.65,7.08,8.3)
    m.pin("松下石桌",3.35,2.45,5.76)
    m.pin("向谷面敞开的停望处",8.89,2.25,9.18)
    m.approach(8.53,.50,13.65)
    return m
