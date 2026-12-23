"""Architectural elements for three revised scenery maquettes."""
from .geometry import Model
from .pavilions import bear_roof, beam, bench, rail, roof, steps, timber


def reef_arch(m, x, half_width, left, right, z, *, broad=False):
    """Place a continuous stepped limestone surround and matching glass courses."""
    base = -2.54
    cap = -.20
    widths = (1, 1, 1, .94, .76, .49) if broad else (1, 1, .98, .83, .62, .34)
    for i, ratio in enumerate(widths):
        lo = base+i*.375
        hi = lo+.375
        half = half_width*ratio
        a, b = x-half, x+half
        m.part(left,lo,z-.14,a,hi,z+.29,"reef_lime",True)
        m.part(b,lo,z-.14,right,hi,z+.29,"reef_lime",True)
        m.part(a,lo,z+.027,b,hi,z+.15,"reef_glass",True)
        for u,v in ((a-.15,a+.046),(b-.046,b+.15)):
            m.part(u,lo,z+.25,v,hi,z+.40,"reef_lip",True)
    m.part(left,base+len(widths)*.375,z-.16,right,cap,z+.29,"reef_lime",True)
    if broad:
        for p in (x-.73,x+.73):
            m.part(p-.055,base,z+.04,p+.055,-.55,z+.21,"verdigris",True)


def coral_fan(m,x,y,z,size,base,tip):
    """A low pad and three connected branches with lit ends."""
    m.part(x-.39,y,z-.32,x+.39,y+.22,z+.34,base)
    for i,(dx,dz,h) in enumerate(((-.25,.08,.81),(.02,.0,1.0),(.29,-.12,.64))):
        high=y+size*h
        m.part(x+dx-.11,y+.15,z+dz-.11,x+dx+.11,high,z+dz+.11,base)
        spread=(-.32 if i==0 else .33)
        lo,hi=sorted((x+dx,x+dx+spread))
        m.part(lo-.09,high-.30,z+dz-.10,hi+.09,high-.16,z+dz+.10,base)
        bend=x+dx+spread
        m.part(bend-.101,high-.29,z+dz-.103,bend+.101,high+.03,z+dz+.103,base)
        m.part(bend-.125,high-.068,z+dz-.115,bend+.125,high+.14,z+dz+.115,tip)
        m.part(x+dx-.141,high-.07,z+dz-.145,x+dx+.14,high+.15,z+dz+.145,tip)


def reef_window():
    m=Model(15,12,14)
    def land(x,z):
        if x<=1 and z<=4 or x==14 and z<=4: return -2
        if x<=2 and z<=5 or x>=12 and z<=6 or z<=1 or z>=10 and x>=10: return -3
        return -4
    m.ground("reef",land,bottom=-6)
    # Broad arched window looks onto a submerged court of coral fans.
    m.part(2.97,-4,2.93,12.17,-3.30,8.21,"reef_lime")
    m.part(3,-3.31,3,12,-3.0,8.0,"reef_lip")
    m.part(3.12,-3.0,3.00,11.93,.07,3.44,"reef_lime")
    m.part(3.03,-3.0,3.14,3.57,.03,5.0,"reef_lime")
    m.part(3.03,-3.0,7.0,3.57,.03,7.87,"reef_lime")
    m.part(3.01,-.30,4.65,3.60,.03,6.98,"reef_lip")
    m.part(11.43,-3,3.36,12,-.11,4.45,"reef_lime")
    m.part(11.43,-3,6.87,12,-.11,7.78,"reef_lime")
    m.part(11.43,-3,4.45,12,-2.42,6.9,"reef_lime")
    m.part(11.43,-.64,4.45,12,.05,6.9,"reef_lime")
    m.part(11.70,-2.42,4.45,11.83,-.64,6.9,"reef_glass")
    for z in (4.46,5.60,6.88):
        m.part(11.76,-2.46,z-.085,12.05,-.62,z+.085,"verdigris")
    for y in (-2.56,-.71):
        m.part(11.66,y,4.29,12.14,y+.16,7.06,"reef_lip")

    z=7.62
    m.part(3.04,-3,7.46,11.96,-2.54,7.96,"reef_lime",True)
    for x,a,b,width in ((4.71,3.08,5.89,.81),(7.53,5.87,9.18,1.44),(10.38,9.16,11.94,.89)):
        reef_arch(m,x,width,a,b,z,broad=width>1)
    m.part(3.01,-.24,7.44,11.97,.12,7.95,"reef_lip",True)
    m.part(2.99,-2.68,7.76,12.02,-2.44,8.06,"reef_lip",True)
    for x in (3.50,5.91,9.14,11.57):
        m.part(x-.10,-2.72,7.88,x+.10,-.17,8.13,"reef_lime",True)
        for h in (-2.64,-.78):
            m.part(x-.165,h,7.88,x+.165,h+.15,8.20,"reef_lip",True)
    m.part(2.94,-.33,7.78,12.07,-.17,8.14,"reef_enamel",True)

    def cap(x,z):
        if abs(x-7.54)>4.09 and (z<3.08 or z>8.06): return None
        cross=max(0,1-abs(x-7.54)/4.83)
        return .04+.93*cross**.85+.14*max(0,(z-7.1)/1.24)*min(1,abs(x-7.54)/4.3)
    rows=roof(m,(2.77,2.58),(19,12),cap,("reef_enamel","teal_tile","reef_lip"),"z")
    for i in range(19):
        x0=max(3.01,2.77+i*.5)
        x1=min(11.99,2.77+(i+1)*.5)
        for j,z0,z1,cut in ((1,3.00,3.44,False),(10,7.48,7.82,True)):
            m.part(x0,-.18,z0,x1,max(.025,rows[i,j]-.076),z1,"reef_lime",cut)
    # Raised stone ribs and a small central crest follow the curved shell.
    for (i,j),y in rows.items():
        if i not in (1,5,9,13,17):
            continue
        x,z=2.77+i*.5,2.58+j*.5
        m.part(x+.13,y-.051,z,x+.35,y+.102,z+.5,"reef_lip",True)
    m.part(7.24,.52,3.03,7.84,.83,8.02,"reef_enamel",True)
    for z0 in (3.04,4.69,6.27,7.70):
        m.part(7.26,.80,z0,7.83,.95,z0+.28,"reef_lip",True)

    # The side landing turns through the wet vestibule into the dry room.
    m.part(1.10,-3.64,4.76,3.43,-3.0,7.91,"reef_lip")
    for i in range(7):
        z0=7.91+i*.5
        y=-2.5+i*.5
        m.part(1.10,y-.59,z0,2.94,y,z0+.5,"reef_lime")
        for xa,xb in ((1.12,1.43),(2.65,2.92)):
            m.part(xa,max(-3.60,y-1.11),z0,xb,y-.49,z0+.5,"reef_lime")
        m.part(1.11,y-.14,z0+.008,2.92,y-.045,z0+.083,"reef_lip")
    m.part(1.08,.21,11.40,2.97,.54,12,"reef_lip")
    for xa,xb in ((1.12,1.44),(2.61,2.93)):
        m.part(xa,-3.56,11.46,xb,.26,11.94,"reef_lime")
    m.part(.67,-2.35,9.75,1.03,.64,10.18,"reef_lime")
    m.lamp(.87,.62,9.97,"cool","verdigris")
    m.part(3.14,-2.8,10.88,3.56,.52,11.32,"reef_lip")
    m.lamp(3.34,.49,11.09,"cool","verdigris")
    # 双扇水门挡住海水，门上一条玻璃亮子。
    for z0,hinge in ((5,"left"),(6,"right")):
        for y,half in ((-3,"lower"),(-2,"upper")):
            m.fix(f"warped_door[facing=east,half={half},hinge={hinge},open=false,powered=false]",3,y,z0)
    m.part(3.0625,-1,4.65,3.5,-.875,6.98,"reef_lip")
    m.part(3.25,-.875,4.65,3.3125,-.28,6.98,"reef_glass")
    for z0 in (5.375,5.9375,6.5):
        m.part(3.1875,-.875,z0,3.375,-.28,z0+.125,"verdigris")
    m.room(3,-4,3,12,0,8)
    for i in range(4):
        m.part(3.58,-2.92+i*.57,4.45,3.74,-2.80+i*.57,4.71,"verdigris")
    bench(m,5.97,3.65,9.13,4.25,-3.0,"reef_lip")
    for x,z0 in ((4.12,3.92),(10.58,3.93),(10.58,7.04)):
        m.lamp(x,-3,z0,"cool","verdigris")
    for x0,z0,h,base,tip in (
        (4.42,9.20,1.65,"coral","red_flower"), (5.52,10.36,1.17,"sea_fan","cool"),
        (4.07,10.98,.91,"sea_fan","frost"), (10.63,9.13,1.58,"coral","flower"),
        (12.68,8.81,1.50,"sea_fan","cool"), (13.33,6.61,1.20,"coral","flower"),
        (13.81,9.49,1.19,"coral","reef_lip"), (13.03,2.05,.88,"sea_fan","cool")
    ):
        coral_fan(m,x0,land(int(x0),int(z0)),z0,h,base,tip)
    for x,z0,h in ((0,0,.84),(0,4,.78),(4,11,.74),(6,10,.50),(12,10,.78),(14,6,.84)):
        m.rubble(x,land(x,z0),z0,"chalk",h)
    for x,z0 in ((0,7),(3,10),(5,8),(6,11),(11,11),(13,4),(14,8)):
        m.plant(x,land(x,z0),z0,"sea_fan",.77)
    for x in range(15):
        for z0 in range(12):
            if not (3<=x<12 and 3<=z0<8):
                m.water(x,z0,x+1,z0+1,-4,1,"reef_water")
            else:
                m.water(x,z0,x+1,z0+1,0,1,"reef_water")
    m.pin("灯桩旁下潜",1.94,.98,10.81)
    m.pin("室内观潮位",7.29,-1.24,6.11)
    m.pin("窗前珊瑚鱼道",7.98,-1.94,9.74)
    m.approach(2.04,.5625,11.66)
    return m


def curved_screen(m, profiles, z0, z1, cut=False):
    """Stagger the stone shoulders and bind them with pale coping."""
    for x0,x1,offset,height in profiles:
        back,front=z0+offset,z1+offset
        m.part(x0,0,back,x1,height-.28,front,"canyon_stone",cut)
        m.part(x0,.12,back-.16,x1,.39,front+.14,"red_rock",cut)
        for y in (.61,1.35):
            if y>.42+height*.62: continue
            m.part(x0,y,back-.064,x1,y+.117,front+.060,"clay_course",cut)
        m.part(x0,height-.37,back-.07,x1,height-.20,front+.073,"fired_clay",cut)
        m.part(x0,height-.23,back-.13,x1,height,front+.13,"wind_sill",cut)


def red_windbreak():
    m=Model(12,9,17)
    def land(x,z):
        if x<6 and z<=1: return 2
        if z<=1 or x==0 and z<6 or x==1 and z<=3: return 1
        return 0
    m.ground("red_dune",land,bottom=-3)
    curved_screen(m,((1.09,2.44,.85,2.55),(2.43,3.66,.36,2.93),
                     (3.64,6.09,.05,3.23),(6.07,8.14,.06,3.12),
                     (8.12,9.46,.35,2.84),(9.45,10.54,.90,2.48)),1.67,2.58)
    for xa,xb,top in ((1.34,2.23,2.38),(9.64,10.53,2.37)):
        m.part(xa,0,3.0,xb,top,4.25,"canyon_stone")
        m.part(xa-.09,top-.15,3,xb+.09,top+.073,4.33,"wind_sill")
    curved_screen(m,((1.46,2.15,0,2.27),(2.13,2.85,.35,1.85),(2.84,3.35,.68,1.64)),4.87,5.89,True)
    # A shorter front screen shields the seating recess and frames the distant cut.
    m.part(7.48,0,6.52,8.42,1.63,7.48,"canyon_stone",True)
    m.part(7.36,1.51,6.42,8.54,1.72,7.57,"wind_sill",True)
    m.part(8.40,0,6.55,11.62,1.02,7.48,"canyon_stone",True)
    m.part(8.4,1.0,6.55,9.33,2.32,7.48,"canyon_stone",True)
    m.part(10.35,1.0,6.55,11.62,2.32,7.48,"canyon_stone",True)
    m.part(9.30,1.75,6.55,10.38,2.34,7.48,"canyon_stone",True)
    m.part(8.35,2.21,6.43,11.66,2.47,7.58,"wind_sill",True)
    m.part(8.31,.88,6.48,11.66,1.07,7.58,"wind_sill",True)
    for x in (9.23,10.30):
        m.part(x,1.02,7.45,x+.15,1.80,7.625,"fired_clay",True)
    m.part(9.19,1.72,7.43,10.51,1.90,7.57,"fired_clay",True)
    for x,z,h in ((3.23,4.78,2.64),(7.82,4.78,2.64)):
        m.part(x-.119,0,z-.11,x+.119,h,z+.11,"cedar",True)
        m.part(x-.22,0,z-.22,x+.22,.24,z+.22,"sandstone",True)
        m.part(x-.18,h-.21,z-.16,x+.18,h-.04,z+.16,"roof_back",True)
    m.part(2.94,2.62,4.65,8.09,2.78,4.93,"cedar",True)
    m.part(3.00,2.70,2.72,8.08,2.85,2.96,"cedar",True)
    # Short courses sag towards the middle between the two timber beams.
    for i in range(10):
        x=3.02+i*.5
        sag=.26*(1-((i-4.5)/5)**2)
        m.part(x,2.77-sag,2.82,x+.5,2.87-sag,4.90,"dune_fabric",True)
        m.part(x,2.76-sag,4.82,x+.5,2.90-sag,4.99,"indigo",True)
        if i%3==0:
            m.part(x+.12,2.73-sag,4.87,x+.19,2.84-sag,5.00,"bronze",True)
    bench(m,3.61,3.12,7.34,3.71,0,"wind_sill")
    for x,z in ((4,7),(5,7),(5,6),(5,5),(6,5),(7,5),(8,5),(9,5),(10,5),(11,5)):
        m.cell(x,-1,z,"sandstone" if (x+z)%3 else "gravel")
    for x,z,h in ((0,3,.86),(1,5,.81),(1,8,.57),(10,1,1.17),(11,1,.76),(11,8,.49),(0,7,.59)):
        m.rubble(x,land(x,z),z,"red_rock",h)
    for x,z in ((0,4),(0,8),(2,7),(7,8),(10,0),(11,3)):
        m.plant(x,land(x,z),z,"reed",.64)
    m.pin("从墙端折入",5.41,.77,7.61)
    m.pin("背风坐凹",5.40,1.21,3.86)
    m.pin("砂岩观景缝",9.87,1.44,7.39)
    m.approach(5.45,0,8.53)
    return m


def rain_tree(m):
    """A leaning trunk and two broad roots carry the left edge of the deck."""
    for x0,y0,z0,x1,y1,z1 in (
        (1.36,0,1.39,3.79,2.43,3.91),
        (1.55,2.36,1.69,3.65,4.91,3.75),
        (1.78,4.82,1.82,3.58,6.54,3.50),
        (2.11,6.43,1.72,3.64,8.34,3.14),
        (.62,6.65,2.18,2.48,7.58,3.02),
        (.28,7.29,2.31,1.41,8.11,2.98),
        (3.04,6.64,2.33,5.17,7.52,3.26),
        (4.51,7.15,2.43,6.09,7.91,3.25),
        (5.41,7.54,2.66,6.70,8.16,3.39),
        (2.34,7.32,2.60,3.11,8.32,4.57),
        (2.48,7.96,3.96,3.25,8.81,5.15),
    ):
        m.part(x0,y0,z0,x1,y1,z1,"bark")
    for x,z0,z1,y0,y1 in ((1.56,1.71,3.54,.63,6.39),(3.56,1.82,3.24,.73,4.78)):
        m.part(x-.16,y0,z0,x+.15,y1,z1,"pine_bark")
    # The root toward the creek lowers and widens where it reaches the bank.
    for x0,x1,z0,z1,top in (
        (1.63,3.10,3.40,4.75,3.46),(1.49,2.68,4.37,5.98,2.64),
        (1.19,2.55,5.66,7.16,1.85),(1.00,2.43,6.93,8.18,1.18),(.81,2.24,7.94,9.11,.43),
        (3.00,4.12,2.21,4.50,2.75),(3.57,4.77,3.13,4.95,1.66),(4.43,5.56,3.62,5.36,1.00),
        (3.12,4.43,1.41,2.61,1.73),(4.03,5.49,1.26,2.28,.99),
    ):
        m.part(x0,-.97,z0,x1,top,z1,"bark")
        m.part(x0+.12,top-.39,z0+.10,min(x1-.06,x0+.42),top-.025,z1-.10,"pine_bark")
    for x,z,y in ((1.67,7.13,1.18),(2.03,5.81,2.64),(4.82,4.04,1.0),(4.73,1.58,.99)):
        m.part(x-.19,y-.07,z-.21,x+.30,y+.055,z+.46,"moss")
    # Offset foliage lobes, each attached to a visible branch.
    for a,b,c,rx,ry,rz in ((1.1,8.45,2.30,2.5,1.64,2.20),(3.63,9.25,1.9,2.7,1.55,2.15),
                           (6.12,8.75,2.65,2.35,1.35,2.2),(2.35,9.38,4.86,2.51,1.54,1.90)):
        for x in range(0,9):
            for z in range(0,8):
                for y in range(7,12):
                    d=((x+.5-a)/rx)**2+((y+.5-b)/ry)**2+((z+.5-c)/rz)**2
                    if d>1.24 or d>.79 and (x*17+y*11+z*7)%7==0:
                        continue
                    if any(p[0]<x+.5<p[3] and p[1]<y+.5<p[4] and p[2]<z+.5<p[5] and p[6]=="bark"
                           for p in m.parts):
                        continue
                    tint=(x*5+y*7+z*9)%17
                    m.cell(x,y,z,"leaf" if tint<4 else "pine_tips" if tint in (4,5) else "broadleaf",True)
    for x,z,top,low in ((.66,4.25,8.15,5.36),(2.07,5.39,8.94,6.44),(6.63,4.54,8.07,6.71)):
        m.part(x-.045,low,z-.045,x+.045,top,z+.045,"leaf",True)
        for j in range(4):
            y=low+j*(top-low)/4
            dx=.18 if j%2 else -.18
            m.part(x+dx-.14,y,z-.10,x+dx+.14,y+.24,z+.13,"leaf",True)


def rain_bowl(m,x,z,deck,header):
    m.part(x-.31,deck,z-.31,x+.31,deck+.11,z+.31,"mossstone")
    m.part(x-.25,deck+.10,z-.25,x+.25,deck+.37,z+.25,"red_brick")
    m.part(x-.235,deck+.36,z-.23,x+.235,deck+.43,z+.23,"water")
    for a,b in ((-.34,-.235),(.235,.34)):
        m.part(x+a,deck+.32,z-.34,x+b,deck+.51,z+.34,"copper")
        m.part(x-.235,deck+.32,z+a,x+.235,deck+.51,z+b,"copper")
    for y in (.76,1.13,1.50,1.87,2.24,2.61):
        if deck+y+.14>=header: break
        m.part(x-.08,deck+y,z-.055,x+.08,deck+y+.14,z+.055,"bronze")
        m.part(x-.035,deck+y+.12,z-.035,x+.035,deck+y+.37,z+.035,"rope")
    m.part(x-.075,header-.21,z-.065,x+.075,header+.03,z+.065,"bronze",True)


def root_porcher():
    m=Model(13,12,21)
    def land(x,z):
        if x<4 and z>=4 or x<=4 and z>=9: return -1
        if x<6 and z<=2: return 1
        return 0
    m.ground("jungle",land,bottom=-3)
    m.water(0,4,5,12,-1,0,"marsh")
    rain_tree(m)
    for x,z,height in ((0,3,.76),(0,8,.44),(0,10,.83),(3,10,.75),(12,0,.90),(12,3,.57),(10,11,.66)):
        m.rubble(x,land(x,z),z,"mossstone",height)
    for x,z in ((0,1),(0,5),(0,7),(1,10),(3,10),(4,11),(6,2),(6,10),(10,1),(12,1),(12,10)):
        m.plant(x,land(x,z),z,"fern",1.18)
        if (x+z)%4==1:
            m.plant(x,land(x,z),z,"herb",.61,"flower")

    m.part(4.13,.69,4.08,11.15,1,9.54,"wet_bamboo")
    m.part(4.20,.57,4.14,11.08,.73,4.49,"rain_wood")
    m.part(4.20,.56,9.08,11.08,.72,9.52,"rain_wood")
    m.part(4.06,.65,4.07,4.19,.97,9.53,"rain_wood")
    m.part(10.98,.65,4.13,11.17,.97,9.53,"rain_wood")
    m.part(7.32,.32,9.48,10.39,1.0,11.04,"wet_bamboo")
    steps(m,7.32,12,3.07,2,material="wet_bamboo")
    m.part(11.04,.48,5.62,11.62,1,7.41,"wet_bamboo")
    m.part(11.60,-.07,5.65,12.26,.50,7.37,"wet_bamboo")
    for x,z in ((10.66,4.59),(10.66,9.03),(5.11,8.92)):
        m.part(x-.23,land(int(x),int(z)),z-.20,x+.23,1.0,z+.20,"rain_wood")
        m.part(x-.35,land(int(x),int(z)),z-.33,x+.35,.26,z+.33,"mossstone")
    for x,z in ((5.11,8.92),(10.66,9.03)):
        m.part(x-.34,.30,z-.19,x+.34,.62,z+.19,"rain_wood")
        m.part(x-.50,.56,z-.18,x+.50,.72,z+.18,"rain_wood")
    for x in (5.09,6.35,7.36,8.58,9.81):
        m.part(x,.72,4.4,x+.055,.87,9.21,"rain_wood")
    posts=((4.49,4.57),(10.74,4.57),(4.49,8.98),(10.74,8.98))
    for x,z in posts:
        timber(m,x,z,1,4.04,"rain_wood","wood_trim")
    for a,b in ((0,1),(0,2),(1,3),(2,3)):
        beam(m,posts[a],posts[b],3.78,"rain_wood",.37)
    for a,b in (
        ((4.16,4.57),(4.16,9.35)), ((4.26,9.39),(7.22,9.39)),
        ((10.47,9.47),(11.04,9.47)), ((11.01,7.63),(11.01,9.37)),
        ((11.00,4.24),(11.00,5.49)),
    ):
        rail(m,a,b,1,"rain_wood")
    m.part(4.30,1.02,4.08,10.96,1.58,4.31,"rain_wood")
    for x in (4.55,5.06,5.57,6.08,6.59,7.10,7.61,8.12,8.63,9.14,9.65,10.16,10.67):
        m.part(x,1.58,4.15,x+.089,2.82,4.27,"wet_bamboo")
    for y in (1.83,2.72):
        m.part(4.47,y,4.12,10.79,y+.11,4.32,"rain_wood")
    bench(m,5.72,4.41,9.39,5.02,1,"rain_wood")
    for z in (5.37,6.76,8.19):
        rain_bowl(m,4.77,z,1,4.25)
    m.lamp(10.08,2.84,8.85,"warm","bronze",True)
    m.part(10.035,4.01,8.80,10.130,4.17,8.90,"bronze")

    def canopy(x,z):
        if x<4.30 and z<4.19: return None
        ridge=7.71
        ratio=abs(x-ridge)/(4.6 if x<ridge else 4.55)
        corner=max(0,abs(z-6.62)-1.9)
        edge=max(0,ratio-.54)
        return 4.12+1.64*max(0,1-ratio)**1.58+.18*corner*edge
    tiles=roof(m,(3.11,3.00),(18,14),canopy,
               ("forest_shingle","rain_tile_deep","rain_tile_cap"),"x")
    bear_roof(m,posts,4.09,"rain_wood")
    m.part(7.48,5.55,3.20,7.97,5.91,9.77,"forest_shingle",True)
    for z in (3.22,9.27):
        m.part(7.46,5.85,z,7.97,6.02,z+.40,"rain_tile_cap",True)
    for (i,j),y in tiles.items():
        if i in (1,2,3) and j in (4,7,10):
            x,z=3.11+i*.5,3.0+j*.5
            m.part(x+.06,y+.016,z+.04,x+.41,y+.06,z+.29,"moss",True)
    m.pin("板根托住竹台",4.06,1.68,4.69)
    m.pin("沿檐口看落雨",4.77,1.93,6.69)
    m.pin("临水回廊",5.65,1.40,8.95)
    m.approach(8.85,.5,11.65)
    return m
