"""Two small traversable tower maquettes for the terrain review."""
from .geometry import Model
from .pavilions import bear_roof, beam, bench, rail, roof, steps, timber


def flight(m, x0, x1, start, rise_from, count, direction, mat, stringer):
    """Half-block stairs and two connected side beams."""
    for i in range(count):
        level=rise_from+(i+1)*.5
        a,b=start+direction*i*.5,start+direction*(i+1)*.5
        z0,z1=min(a,b),max(a,b)
        m.part(x0,level-.27,z0,x1,level,z1,mat)
        for xa,xb in ((x0,x0+.20),(x1-.20,x1)):
            m.part(xa,level-.66,z0,xb,level-.25,z1,stringer)
        nosing=z1-.07 if direction<0 else z0+.015
        m.part(x0+.18,level-.12,nosing,x1-.18,level-.045,nosing+.055,stringer)
    return rise_from+count*.5


def stair_posts(m, x, z1, start, n, toward, mat):
    first=None
    for i in range(0,n,2):
        y=start+(i+1)*.5
        z=z1+toward*(i*.5+.26)
        m.part(x-.084,y,z-.086,x+.084,y+.83,z+.086,mat)
        if first:
            last_y,last_z=first
            # Step the handrail along the stair pitch.
            m.part(x-.065,last_y+.67,min(last_z,z),x+.065,last_y+.81,max(last_z,z),mat)
            m.part(x-.065,last_y+.69,z-.072,x+.065,y+.78,z+.072,mat)
        first=(y,z)


def deck_sections(m, bounds, opening, y, mat, edge):
    xa,xb,za,zb=bounds
    a,b,c,d=opening
    for x0,x1,z0,z1 in ((xa,a,za,zb),(b,xb,za,zb),(a,b,za,c),(a,b,d,zb)):
        m.part(x0,y-.34,z0,x1,y,z1,mat)
    m.part(a-.11,y-.39,c,a+.03,y-.16,d,edge)
    m.part(b-.03,y-.39,c,b+.11,y-.16,d,edge)
    m.part(a,y-.38,c-.10,b,y-.15,c+.08,edge)


def opening_wall(m,x0,x1,z0,z1,base,top,center,widths,mat,trim,cut=False):
    """Form an arched opening by construction courses, with stone voussoirs."""
    for i, half in enumerate(widths):
        y0=base+i*.5
        y1=min(y0+.5,top)
        if y1<=y0:
            break
        left,right=center-half,center+half
        m.part(x0,y0,z0,left,y1,z1,mat,cut)
        m.part(right,y0,z0,x1,y1,z1,mat,cut)
        for a,b in ((left-.33,left),(right,right+.33)):
            m.part(a,y0+.02,z1-.04,b,y1-.015,z1+.10,trim,cut)
    lintel=base+len(widths)*.5
    if lintel<top:
        m.part(x0,lintel,z0,x1,top,z1,mat,cut)


def fascia(m,x0,z0,x1,z1,y,mat,cap,front_cut=True):
    m.part(x0,y,z0,x1,y+.21,z0+.27,mat)
    m.part(x0,y,z1-.27,x1,y+.21,z1,mat,front_cut)
    for a,b,remove in ((x0,x0+.27,False),(x1-.27,x1,front_cut)):
        m.part(a,y,z0+.26,b,y+.21,z1-.26,mat,remove)
    for a,b in ((z0,z0+.24),(z1-.24,z1)):
        m.part(x0+.07,y+.17,a+.045,x1-.07,y+.26,b-.035,cap,front_cut and a==z1-.24)


def snow_watch_tower():
    m=Model(13,12,31)
    def land(x,z):
        if z<=1 and x<=2: return 2
        if x==0 and z<8 or z==0 or x==12 and z<5: return 1
        return 0
    m.ground("snow",land,bottom=-3)
    for x,z in ((0,0),(0,1),(1,0)):
        m.cell(x,1,z,"frost_stone")
    m.fill(2,0,2,11,1,10,"frost_stone",alternate="mossstone")
    m.part(2.50,1,2.12,10.50,1.50,9.50,"ash_sill")
    m.part(5.0,0,9.5,8.1,1.5,10.5,"ash_sill")
    steps(m,5.0,12,3.10,3,material="ash_sill")
    for x in (4.23,8.24):
        m.part(x,0,9.47,x+.61,1.27,10.45,"frost_stone")
        m.part(x+.04,.48,10.41,x+.54,.71,11.44,"ash_sill")
        m.part(x+.04,1.27,9.5,x+.54,1.38,10.44,"snow")
    a,b,near,far=3.12,9.88,2.64,9.18
    m.part(a,1.5,near,b,5.0,3.06,"frost_stone")
    # Three sides hold the switchback bay. The facade and east wall lift away in section.
    for x0,x1,remove in ((a,4.015,False),(9.0,b,True)):
        for z0,z1 in ((3.04,4.91),(5.60,8.92)):
            m.part(x0,1.50,z0,x1,5.0,z1,"frost_stone",remove)
        m.part(x0,1.5,4.91,x1,3.25,5.60,"frost_stone",remove)
        m.part(x0,4.13,4.91,x1,5.0,5.60,"frost_stone",remove)
    opening_wall(m,a,b,8.89,far,1.5,5.0,6.56,[1.43,1.43,1.43,1.43,1.23,.91,.60],
                 "frost_stone","ash_sill",True)
    fascia(m,2.96,2.50,10.04,9.36,4.74,"ash_sill","roof_back")
    for x,z in ((3.66,3.13),(9.34,3.13),(3.66,8.30),(9.34,8.30)):
        m.part(x-.33,5.0,z-.32,x+.33,8.42,z+.32,"tower_pine",z>6 or x>6)
        m.part(x-.39,4.94,z-.38,x+.39,5.23,z+.38,"ash_sill",z>6 or x>6)
    # The enclosure above the stone base has timber infill and lit shutters.
    for x0,x1,z0,z1,remove in ((3.29,3.69,3.1,8.62,False),(9.29,9.72,3.1,8.62,True),
                                (3.64,9.32,2.88,3.2,False),(3.64,9.32,8.25,8.60,True)):
        m.part(x0,5.12,z0,x1,5.82,z1,"tower_pine",remove)
        m.part(x0,7.75,z0,x1,8.33,z1,"tower_pine",remove)
        m.part(x0,5.82,z0,min(x0+.39,x1),7.75,min(z0+.55,z1),"tower_pine",remove)
    for x in (4.15,5.12,6.11,7.10,8.09,8.91):
        m.part(x,5.85,8.44,x+.11,7.74,8.63,"wood_trim",True)
    m.part(4.09,6.48,8.43,9.14,6.60,8.66,"tower_pine",True)
    m.part(4.09,7.04,8.43,9.14,7.15,8.66,"tower_pine",True)
    for z in (3.5,4.6,5.7,6.8,7.9):
        for x0,x1,remove in ((3.39,3.58,False),(9.42,9.61,True)):
            m.part(x0,5.83,z,x1,7.79,z+.17,"wood_trim",remove)
    m.part(3.36,6.35,3.15,3.59,6.49,8.63,"tower_pine")
    m.part(9.44,6.35,3.15,9.67,6.49,8.63,"tower_pine",True)
    m.part(4.17,5.70,3.04,8.99,7.88,3.15,"winter_plaster")
    for a in (5.02,6.43,7.83):
        m.part(a,5.73,3.12,a+.15,7.66,3.26,"tower_pine")

    # Interior stair bay. Both turns land on a full platform.
    assert flight(m,4.09,5.69,7.875,1.5,7,-1,"oak","tower_pine")==5.0
    m.part(4.0,4.59,3.06,9.0,5.0,4.50,"oak")
    m.part(4.0,4.52,3.09,9.0,4.72,3.32,"tower_pine")
    assert flight(m,7.23,8.88,4.50,5.0,7,1,"oak","tower_pine")==8.5
    stair_posts(m,5.56,7.875,1.5,7,-1,"tower_pine")
    stair_posts(m,7.33,4.50,5.0,7,1,"tower_pine")
    rail(m,(5.72,4.48),(7.18,4.48),5.0,"tower_pine")
    m.lamp(6.48,5.0,3.44,"warm","bronze")
    for (x,y,z) in ((4.17,1.51,4.51),(8.7,5.0,4.50)):
        m.part(x-.11,y,z-.11,x+.12,y+.88,z+.12,"tower_pine")

    deck_sections(m,(2.73,10.28,2.24,9.61),(7.13,9.01,4.47,8.0),8.5,"oak","tower_pine")
    fascia(m,2.66,2.20,10.35,9.69,8.05,"tower_pine","ash_sill")
    for x0,z0,x1,z1 in ((2.76,2.26,10.15,2.26),(2.78,2.39,2.78,9.39),
                          (2.85,9.47,10.16,9.47),(10.19,2.36,10.19,9.39)):
        rail(m,(x0,z0),(x1,z1),8.5,"tower_pine")
    rail(m,(7.12,4.59),(7.12,7.93),8.5,"tower_pine")
    rail(m,(9.0,4.60),(9.0,7.94),8.5,"tower_pine")
    rail(m,(7.22,4.46),(8.93,4.46),8.5,"tower_pine")
    bench(m,3.37,5.45,5.04,6.12,8.5,"cedar")
    bench(m,3.30,3.01,5.85,3.62,8.5,"cedar")
    m.part(3.49,8.50,2.57,5.96,9.74,2.86,"tower_pine")
    m.part(3.48,10.03,2.57,6.02,10.40,2.86,"tower_pine")
    for x in (3.52,4.16,4.78,5.45,5.88):
        m.part(x,9.69,2.56,x+.12,10.12,2.88,"wood_trim")
    m.part(3.43,10.35,2.50,6.08,10.53,2.93,"wood_trim")
    posts=((3.23,2.74),(9.78,2.74),(3.23,9.14),(9.78,9.14))
    for x,z in posts:
        timber(m,x,z,8.50,11.48,"tower_pine","wood_trim")
    for i,j in ((0,1),(0,2),(1,3),(2,3)):
        beam(m,posts[i],posts[j],11.29,"tower_pine")
    for x in (4.02,5.19,6.55,7.61,8.84):
        m.part(x,11.36,2.25,x+.12,11.62,9.64,"wood_trim",cut=True)
    m.lamp(3.85,9.97,9.18,"warm","bronze",True)
    m.lamp(9.2,9.97,9.18,"warm","bronze",True)
    for x in (3.85,9.2):
        m.part(x-.06,11.1,9.13,x+.06,11.36,9.23,"bronze")
    m.part(5.04,10.62,9.104,7.94,11.04,9.34,"tower_pine")
    m.part(6.11,10.63,9.31,6.98,10.96,9.39,"paper")
    for x in (5.38,7.50):
        m.part(x,11.0,9.17,x+.125,11.25,9.29,"bronze")
    for z in (2.72,9.19):
        for x in (3.42,9.59):
            m.part(x-.125,11.34,z-.125,x+.125,11.66,z+.125,"wood_trim")
    def cap(x,z):
        ridge=5.83
        t=abs(z-ridge)/(4.33 if z<ridge else 4.42)
        edge=max(0,(abs(x-6.50)-2.8)/1.83)
        point=max(0,1-t)
        return 11.65+2.35*(.35*point+.65*point**1.4)+.52*edge*max(0,(t-.56)/.44)
    tiles=roof(m,(1.99,1.50),(18,18),cap,("winter_tile","ink_tile_deep","winter_tile_rim"),lapped_axis="z")
    bear_roof(m,posts,11.68,"tower_pine")
    m.part(2.46,13.89,5.59,10.53,14.21,6.08,"winter_tile_rim",cut=True)
    for x in (2.43,9.99):
        m.part(x,14.19,5.66,x+.58,14.52,6.01,"winter_tile",cut=True)
        m.part(x+.13,14.49,5.73,x+.46,14.64,5.98,"bronze_pat",cut=True)
    for (i,j),y in tiles.items():
        snowdrift = ((i<=3 and 4<=j<=8 and (i+2*j)%4<2)
                     or (j<=2 and 13<=i<=15 and (i+j)%3<2)
                     or (14<=i<=17 and 13<=j<=16 and (i>=16 or j==14) and (i+j)%5!=0))
        if snowdrift:
            X,Z=1.99+i*.5,1.5+j*.5
            m.part(X+.04,y+.025,Z+.08,X+.46,y+.102,Z+.46,"snow",cut=True)
    # Wind marks and a near-road sign remain readable from below.
    m.part(10.99,0,8.27,11.13,1.92,8.43,"tower_pine")
    m.part(10.58,1.37,8.22,11.53,1.81,8.49,"tower_pine")
    m.part(10.69,1.50,8.47,11.40,1.68,8.53,"paper")
    for x,z,h in ((1,4,.93),(1,8,.68),(11,5,.78),(11,9,.83),(0,10,.72)):
        m.rubble(x,land(x,z),z,"frost_stone",h)
    for x,z in ((0,3),(12,6),(1,11),(11,11)):
        m.plant(x,land(x,z),z,"reed",.63)
    m.pin("拱门进塔",6.55,3.56,9.34)
    m.pin("楼梯转台",6.72,5.91,3.62)
    m.pin("楼顶回望官道",5.78,9.83,9.19)
    m.fix("spruce_sign[rotation=0]",10,0,10,"guide")
    m.approach(6.55,.50,11.64)
    return m


def cut_footing(m,a,b,c,d,y0,y1,mat,chamfer):
    """Fill a platform with block cuts at all four corners."""
    m.part(a,y0,c+chamfer,b,y1,d-chamfer,mat)
    for i in range(3):
        inset=(3-i)*chamfer/3
        start=i*chamfer/3
        end=(i+1)*chamfer/3
        m.part(a+inset,y0,c+start,b-inset,y1,c+end,mat)
        m.part(a+inset,y0,d-end,b-inset,y1,d-start,mat)


def wind_band(m,a,b,c,d,y,height,depth,mat):
    """A pilaster band leaves the interior stair void open."""
    inset=.46
    m.part(a+inset,y,c,b-inset,y+height,c+depth,mat)
    m.part(a+inset,y,d-depth,b-inset,y+height,d,mat,cut=True)
    for x,step in ((a,1),(b,-1)):
        x0,x1=sorted((x,x+depth*step))
        m.part(x0,y,c+inset,x1,y+height,d-inset,mat,cut=step<0)
        x0,x1=sorted((x+step*.22,x+step*(inset+.06)))
        for z0,z1,front in ((c+.22,c+.52,False),(d-.52,d-.22,True)):
            m.part(x0,y,z0,x1,y+height,z1,mat,cut=step<0 or front)


def red_wind_tower():
    m=Model(14,13,32)
    def land(x,z):
        if x<=1 and z<=1: return 2
        if (x<3 and z<2) or (x<2 and z<5) or (x>11 and z<4): return 1
        return 0
    m.ground("red_dune",land,bottom=-3)
    cut_footing(m,1.93,12.07,1.32,10.90,0,.59,"red_rock",.86)
    cut_footing(m,2.31,11.69,1.71,10.63,.58,1.0,"wind_sill",.79)
    m.part(5.51,0,10.45,8.49,1,12.00,"wind_sill")
    steps(m,5.51,13,2.98,2,material="wind_sill")
    for x in (4.82,8.63):
        m.part(x,0,10.43,x+.54,.62,12.71,"dune_stone")
        m.part(x-.05,.61,10.43,x+.59,.73,12.52,"wind_sill")
        m.part(x,.61,10.47,x+.54,1.16,11.65,"dune_stone")
        m.part(x-.05,1.15,10.42,x+.59,1.30,11.61,"clay_course")
    for x,z,h in ((1,4,.76),(0,5,.60),(2,9,.52),(11,10,.52),(12,6,.71),(13,2,.66),(12,1,.74)):
        m.rubble(x,land(x,z),z,"red_rock",h)
    for x,z in ((1,10),(2,7),(13,8),(11,12)):
        m.plant(x,land(x,z),z,"reed",.57)

    # The lower courses step in at the corners. The east face is removable in section.
    m.part(3.40,1,2.02,10.60,5.0,3.22,"dune_stone")
    for left in (True,False):
        a,b=(2.87,3.75) if left else (10.25,11.13)
        for z0,z1 in ((2.80,4.97),(5.60,9.74)):
            m.part(a,1,z0,b,5.0,z1,"dune_stone",cut=not left)
        m.part(a,1,4.97,b,3.05,5.60,"dune_stone",cut=not left)
        m.part(a,4.27,4.97,b,5.0,5.60,"dune_stone",cut=not left)
        a,b=(3.09,3.94) if left else (10.06,10.91)
        for z0,z1 in ((2.27,2.85),(9.45,10.07)):
            m.part(a,1,z0,b,5.0,z1,"dune_stone",cut=not left or z0>5)
    opening_wall(m,3.36,10.64,9.78,10.29,1.0,5.0,7.0,
                 [1.34,1.34,1.34,1.34,1.25,1.0,.73,.35],"dune_stone","wind_sill",True)
    for x in (3.98,9.75):
        m.part(x,1.07,10.19,x+.28,3.8,10.40,"fired_clay",cut=True)
        m.part(x-.14,3.80,10.17,x+.42,4.06,10.45,"wind_sill",cut=True)
    wind_band(m,2.76,11.24,1.94,10.39,4.45,.25,.27,"clay_course")
    wind_band(m,2.69,11.31,1.87,10.46,4.69,.19,.34,"wind_sill")
    wind_band(m,2.90,11.10,2.08,10.25,4.87,.14,.28,"fired_clay")

    # Upper shaft is narrower; three recessed slots let light onto the stair.
    m.part(3.88,5.0,2.52,10.12,8.79,3.16,"dune_stone")
    for west in (True,False):
        a,b=(3.34,3.97) if west else (10.03,10.66)
        for z0,z1 in ((3.11,4.13),(4.63,5.85),(6.44,7.54),(8.04,8.91)):
            m.part(a,5.0,z0,b,8.79,z1,"dune_stone",cut=not west)
        for z0,z1 in ((4.13,4.63),(5.85,6.44),(7.54,8.04)):
            m.part(a,5.0,z0,b,6.51,z1,"dune_stone",cut=not west)
            m.part(a,7.86,z0,b,8.79,z1,"dune_stone",cut=not west)
            x0,x1=(a-.13,a+.27) if west else (b-.27,b+.13)
            m.part(x0,6.40,z0-.084,x1,6.57,z1+.084,"wind_sill",cut=not west)
            m.part(x0,7.81,z0-.084,x1,7.98,z1+.084,"wind_sill",cut=not west)
        a,b=(3.60,4.03) if west else (9.97,10.40)
        for z0,z1,front in ((2.77,3.40,False),(8.73,9.31,True)):
            m.part(a,5.0,z0,b,8.79,z1,"dune_stone",cut=not west or front)
    m.part(3.92,5.0,9.07,10.08,6.39,9.55,"dune_stone",cut=True)
    m.part(3.92,7.79,9.07,10.08,8.79,9.55,"dune_stone",cut=True)
    for a,b in ((3.92,4.55),(5.31,5.91),(6.31,6.79),(7.21,7.69),(8.09,8.69),(9.45,10.08)):
        m.part(a,6.39,9.07,b,7.79,9.55,"dune_stone",cut=True)
    for x in (4.48,5.86,6.73,7.64,8.63,9.40):
        m.part(x,6.40,9.49,x+.13,7.84,9.63,"clay_course",cut=True)
    for y in (6.24,7.88):
        m.part(3.95,y,9.52,10.05,y+.17,9.69,"wind_sill",cut=True)
    m.part(3.95,5.44,9.49,10.05,5.85,9.62,"fired_clay",cut=True)
    for i in range(12):
        x=4.09+i*.49
        y=5.56+(.11 if i%2 else 0)
        m.part(x,y,9.58,x+.27,y+.16,9.68,"wind_sill" if i%4 else "blue_stone",cut=True)

    assert flight(m,4.30,5.98,8.75,1.0,8,-1,"wind_sill","fired_clay")==5.0
    m.part(4.03,4.62,3.22,9.94,5.0,4.875,"wind_sill")
    m.part(4.03,4.56,3.24,9.94,4.69,3.54,"clay_course")
    assert flight(m,8.01,9.65,4.875,5.0,8,1,"wind_sill","fired_clay")==9.0
    stair_posts(m,5.87,8.75,1.0,8,-1,"fired_clay")
    stair_posts(m,8.12,4.875,5.0,8,1,"fired_clay")
    rail(m,(6.0,4.84),(7.92,4.84),5.0,"fired_clay")
    m.lamp(6.89,5.0,3.56,"warm","bronze")

    for x in (4.18,5.45,6.87,8.28,9.56):
        m.part(x,8.15,9.39,x+.23,8.75,9.70,"clay_course",cut=True)
        m.part(x-.04,8.43,9.59,x+.27,8.79,10.04,"dune_stone",cut=True)
    wind_band(m,3.24,10.76,2.40,10.06,8.52,.22,.53,"clay_course")
    wind_band(m,3.02,10.98,2.23,10.26,8.73,.17,.75,"wind_sill")
    deck_sections(m,(3.13,10.87,2.36,10.14),(7.94,9.74,4.85,8.875),9.0,"wind_sill","fired_clay")
    for a,b in (((7.91,4.94),(7.91,8.57)),((9.77,4.94),(9.77,8.57)),((8.02,4.85),(9.66,4.85))):
        rail(m,a,b,9.0,"fired_clay",stone=True)

    # A low scalloped parapet leaves the gulley visible from the open deck.
    for x,z in ((3.42,9.20),(4.68,9.88),(6.22,9.88),(7.74,9.88),(9.24,9.88),(10.58,9.20),
                (3.42,7.48),(10.58,7.48),(3.42,5.95),(10.58,5.95),(3.42,4.57),(10.58,4.57)):
        m.part(x-.23,9.0,z-.22,x+.23,10.12,z+.22,"dune_stone")
        m.part(x-.27,10.03,z-.26,x+.27,10.23,z+.26,"wind_sill")
    for x1,x2 in ((4.60,6.30),(6.13,7.83),(7.66,9.31)):
        m.part(x1,9.0,9.79,x2,9.36,10.0,"clay_course")
        m.part(x1,9.64,9.79,x2,9.83,10.0,"fired_clay")
    for x in (3.42,10.58):
        m.part(x-.105,9.01,4.54,x+.105,9.36,9.35,"clay_course")
        m.part(x-.105,9.64,4.54,x+.105,9.82,9.35,"fired_clay")
    rail(m,(3.42,9.20),(4.68,9.88),9.0,"fired_clay",stone=True)
    rail(m,(9.24,9.88),(10.58,9.20),9.0,"fired_clay",stone=True)

    # The sandstone crown screens the wind across the sitting recess.
    m.part(3.38,9.0,2.64,10.62,10.15,3.25,"dune_stone")
    for x,side in ((3.43,1),(10.57,-1)):
        a,b=sorted((x-.30*side,x+.51*side))
        m.part(a,9.0,2.82,b,10.27,5.03,"dune_stone")
        m.part(a,10.24,2.82,b,11.02,4.49,"dune_stone")
        m.part(a,11.0,2.82,b,11.83,3.93,"dune_stone")
        m.part(a-.08,11.82,2.71,b+.08,12.04,3.99,"wind_sill")
        m.part(a-.07,11.01,3.92,b+.07,11.16,4.58,"clay_course")
        m.part(a-.07,10.24,4.46,b+.07,10.39,5.11,"wind_sill")
    opening_wall(m,3.86,10.14,2.63,3.12,10.15,12.45,7.0,
                 [1.68,1.68,1.41,.98,.56],"dune_stone","clay_course")
    m.part(3.40,12.34,2.60,10.60,12.56,3.19,"clay_course")
    m.part(3.28,12.55,2.53,10.72,12.76,3.24,"wind_sill")
    for x in (3.53,6.74,9.97):
        m.part(x,12.72,2.63,x+.54,13.12,3.14,"fired_clay")
        m.part(x-.04,13.08,2.58,x+.58,13.21,3.18,"wind_sill")
    m.part(5.13,9,3.11,8.87,9.43,3.71,"dune_stone")
    m.part(5.02,9.41,3.02,8.98,9.56,3.79,"wind_sill")
    for i in range(6):
        x=5.47+i*.55
        m.part(x,9.17,3.66,x+.25,9.32,3.77,"blue_stone")

    m.pin("砂岩拱门",7.0,3.39,10.46)
    m.pin("楼梯转台",7.15,5.89,3.81)
    m.pin("俯看风槽的顶台",6.23,10.25,9.65)
    m.approach(7.0,.50,12.67)
    return m
