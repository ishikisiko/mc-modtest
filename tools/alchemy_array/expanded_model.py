"""Authored return-flame and condensing shelters, in block units above the base.

Functional positions come from the server's layout; the dev preview and the
renderer use the mesh the resource generator writes from this source.
"""
from __future__ import annotations

import math
from random import Random

from .formed_model import Mesh, SOOT, CERAMIC

MATERIALS = (
    "charcoal", "flue", "red_copper", "blush", "warm_gilt", "verdigris", "moss_jade", "terracotta",
    "pale_slate", "dark_slate", "ice_jade", "turquoise", "ivory", "porcelain", "moon_gilt", "shale", "lilac",
)
(
    CHARCOAL, FLUE, RED_COPPER, BLUSH, WARM_GILT, VERDIGRIS, MOSS_JADE, TERRACOTTA,
    PALE_SLATE, DARK_SLATE, ICE_JADE, TURQUOISE, IVORY, PORCELAIN, MOON_GILT, SHALE, LILAC,
) = range(16, 33)


def facets(count=16):
    return [(math.cos((i+.5)*math.tau/count), math.sin((i+.5)*math.tau/count)) for i in range(count)]


def box(m, x,y,z,X,Y,Z, tile, glow=False):
    if not (x<X and y<Y and z<Z):
        raise ValueError((x,y,z,X,Y,Z))
    m.box((x,y,z),(X,Y,Z),tile,glow)


def pad(m,x,z,r,y,Y,tile):
    box(m,x-r,y,z-r,x+r,Y,z+r,tile)


def round_profile(m, rows, tile, *, x=0,z=0, sides=16, cap=False):
    outline=facets(sides)
    for (y,r),(Y,R) in zip(rows,rows[1:]):
        for i,(a,b) in enumerate(outline):
            A,B=outline[(i+1)%len(outline)]
            m.quad([(x+a*r,y,z+b*r),(x+a*R,Y,z+b*R),(x+A*R,Y,z+B*R),(x+A*r,y,z+B*r)],tile)
    if cap:
        y,r=rows[-1]
        for i in range(0,sides,2):
            a,b,c=(outline[(i+j)%sides] for j in range(3))
            m.quad([(x,y,z),(x+c[0]*r,y,z+c[1]*r),(x+b[0]*r,y,z+b[1]*r),(x+a[0]*r,y,z+a[1]*r)],tile)


def rim(m, y, altitude, outer, inner, tile, *, x=0,z=0,sides=16):
    outline=facets(sides)
    for i,(a,b) in enumerate(outline):
        A,B=outline[(i+1)%len(outline)]
        m.quad([(x+a*outer,y+altitude,z+b*outer),(x+a*inner,y+altitude,z+b*inner),
                (x+A*inner,y+altitude,z+B*inner),(x+A*outer,y+altitude,z+B*outer)],tile)
    round_profile(m,[(y,outer),(y+altitude,outer)],tile,x=x,z=z,sides=sides)


def collar(m, y, r, depth, tile, *, x=0,z=0):
    round_profile(m,[(y,r-.07),(y+.035,r),(y+depth-.03,r),(y+depth,r-.045)],tile,x=x,z=z)


def aligned(m,x,z,q,lo,hi,tile):
    def transform(point):
        u,y,v=point
        for _ in range(q%4):
            u,v=v,-u
        return (x+u,y,z+v)
    m.box(lo,hi,tile,transform=transform)


def foot(m,x,z,cool):
    body=DARK_SLATE if cool else CHARCOAL
    trim=MOON_GILT if cool else WARM_GILT
    side=0 if z<0 else 2
    for lo,hi,tile in (
        ((-.31,.22,-.35),(.31,.39,.34),body),((-.29,.39,-.34),(.29,.54,.29),trim),
        ((-.21,.51,-.23),(.21,1.12,.23),body),((-.31,.83,-.29),(.31,1.26,.28),body),
        ((-.32,.76,-.363),(.32,.99,-.273),trim),((-.245,.74,-.397),(.245,.864,-.354),body),
        ((-.125,.71,-.452),(.125,.837,-.391),trim),
    ):
        aligned(m,x,z,side,lo,hi,tile)
    for u in (-.195,.195):
        aligned(m,x,z,side,(u-.05,.895,-.399),(u+.05,.949,-.355),ICE_JADE if cool else MOSS_JADE)
    for u in (-.205,0,.205):
        aligned(m,x,z,side,(u-.061,.30,-.425),(u+.061,.43,-.345),trim)


def fire_gate(m,r,y,cool):
    z=-r
    shade=PALE_SLATE if cool else TERRACOTTA
    trim=MOON_GILT if cool else WARM_GILT
    radius=.61 if cool else .565
    box(m,-.483,y-.488,z+.045,.483,y+.49,z+.125,SOOT)
    box(m,-.39,y-.36,z+.026,.39,y+.337,z+.048,FLUE)
    m.ring_front(y,z-.074,radius+.10,radius-.01,.116,shade)
    m.ring_front(y,z-.099,radius+.04,radius-.035,.092,trim)
    m.ring_front(y,z-.132,radius-.05,radius-.115,.084,DARK_SLATE if cool else CHARCOAL)
    for x in (-.24,.0,.24):
        box(m,x-.025,y-.31,z-.056,x+.026,y+.35,z-.012,trim)
    for s in (-1,1):
        x=s*(radius+.18)
        box(m,x-.079,y-.171,z-.082,x+.079,y+.17,z+.054,trim)
        box(m,x-.041,y-.058,z-.105,x+.041,y+.06,z-.081,ICE_JADE if cool else MOSS_JADE)
    # Stepped token plate below the fire mouth.
    for w,h,Y,tile in ((.50,y-.68,y-.525,shade),(.43,y-.525,y-.47,trim),(.16,y-.566,y-.46,VERDIGRIS)):
        box(m,-w,h,z-.167,w,Y,z-.043,tile)


def belt_badges(m,r,y,cool):
    trim=MOON_GILT if cool else WARM_GILT
    badge=ICE_JADE if cool else VERDIGRIS
    # Four recessed badges between the broad facets, each with a stepped curling leaf.
    for n in (1,3,5,7):
        angle=n*math.pi/4
        def at(p):
            h,v,d=p
            c,s=math.cos(angle),math.sin(angle)
            return (c*(r+d)-s*h,v,s*(r+d)+c*h)
        m.box((-.262,y-.231,-.025),(.262,y+.231,.031),
              DARK_SLATE if cool else CHARCOAL,transform=at)
        for x in (-.196,.196):
            m.box((x-.025,y-.174,.035),(x+.025,y+.175,.065),trim,transform=at)
        for y0 in (-.149,.13):
            m.box((-.222,y+y0,.034),(.222,y+y0+.031,.062),trim,transform=at)
        m.stroke([(-.09,y-.098),(-.09,y),(.095,y),(.095,y+.112),(-.015,y+.112)],
                 .046,.034,badge,lambda p:at((p[0],p[1],p[2]+.055)))


def handles(m,cool):
    dark=PALE_SLATE if cool else TERRACOTTA
    trim=MOON_GILT if cool else WARM_GILT
    for side in (-1,1):
        def ear(x,y,X,Y,z,Z,tile):
            a,b=sorted((side*x,side*X))
            box(m,a,y,z,b,Y,Z,tile)
        if cool:
            series=((1.55,3.63,2.2,3.87,-.29,.29,trim),(2.05,3.84,2.36,4.71,-.23,.23,dark),
                    (1.76,4.64,2.36,4.92,-.245,.245,dark),(1.76,4.42,1.994,4.67,-.21,.21,trim),
                    (1.68,4.86,2.36,4.99,-.269,.269,trim),(2.14,4.16,2.39,4.50,-.122,.122,ICE_JADE))
        else:
            series=((1.53,2.85,1.98,3.08,-.25,.25,trim),(1.83,3.05,2.14,3.92,-.22,.22,dark),
                    (1.47,3.82,2.14,4.08,-.245,.245,trim),(1.47,3.60,1.69,3.85,-.21,.21,dark),
                    (1.88,3.30,2.18,3.64,-.13,.13,VERDIGRIS))
        for args in series: ear(*args)
        y0,y1,x0,x1=(3.89,4.67,2.25,2.31) if cool else (3.10,3.84,2.07,2.13)
        for z,Z in ((-.254,-.224),(.224,.254)):
            ear(x0,y0,x1,y1,z,Z,trim)


def burner(m,cool):
    xz=1.28 if cool else 1.13
    for x,z in ((-xz,-xz*.77),(xz,-xz*.77),(0,xz*1.10)):
        foot(m,x,z,cool)
    low=((.89,.86),(1.13,1.31),(1.48,1.62),(1.99,1.84),(2.22,1.72)) if cool else (
          (.91,.89),(1.18,1.26),(1.45,1.49),(1.86,1.64),(2.05,1.57))
    round_profile(m,low,DARK_SLATE if cool else CHARCOAL,cap=True)
    collar(m,1.30,1.486 if cool else 1.385,.15,MOON_GILT if cool else RED_COPPER)
    collar(m,2.045 if cool else 1.923,1.785 if cool else 1.658,.159,MOON_GILT if cool else WARM_GILT)
    fire_gate(m,1.746 if cool else 1.607,1.758 if cool else 1.597,cool)
    # The low output and the jade intake stay attached to the lower chamber.
    trim=MOON_GILT if cool else WARM_GILT
    for q in (1,2,3):
        r=1.722 if cool else 1.55
        low_y=1.34 if q!=3 else .82
        aligned(m,0,0,q,(-.316,low_y,-r-.185),(.316,low_y+.44,-r+.025),trim)
        aligned(m,0,0,q,(-.259,low_y+.061,-r-.247),(.259,low_y+.376,-r-.175),DARK_SLATE if cool else CHARCOAL)
        aligned(m,0,0,q,(-.15,low_y+.128,-r-.27),(.15,low_y+.29,-r-.23),
                ICE_JADE if cool and q!=3 else MOSS_JADE if q!=3 else CERAMIC)


def vessel(cool):
    m=Mesh()
    burner(m,cool)
    # Separate shoulders and smaller necks give both designs a distinct, closed silhouette.
    if cool:
        round_profile(m,[(2.13,1.32),(2.47,1.71),(2.94,2.00),(3.42,2.055),(3.70,1.91),
                         (4.11,1.56),(4.25,1.35)],PORCELAIN,cap=True)
        round_profile(m,[(2.11,1.25),(2.38,1.51),(2.64,1.79)],VERDIGRIS)
        for y,r,depth,tile in ((2.40,1.68,.143,MOON_GILT),(2.74,1.921,.117,ICE_JADE),
                               (3.53,2.045,.094,MOON_GILT),(3.66,1.986,.134,PALE_SLATE),
                               (3.87,1.805,.107,MOON_GILT),(4.12,1.48,.145,ICE_JADE)):
            collar(m,y,r,depth,tile)
        belt_badges(m,2.03,3.185,True)
        handles(m,True)
        collar(m,4.195,1.52,.19,MOON_GILT)
        m.group = 'lid'
        round_profile(m,[(4.36,1.51),(4.47,1.63),(4.61,1.58),(4.72,1.42),(4.92,1.29),
                         (5.10,.99),(5.25,.72),(5.28,.35)],PALE_SLATE,cap=True)
        for y,r,d,tile in ((4.45,1.69,.117,MOON_GILT),(4.70,1.472,.108,PORCELAIN),
                           (5.09,1.021,.082,ICE_JADE),(5.235,.739,.067,MOON_GILT)):
            collar(m,y,r,d,tile)
        # Eight solid lotus petals sit into the lid casting.
        for n in range(8):
            a=n*math.pi/4
            def on_lid(p):
                u,y,v=p; c,s=math.cos(a),math.sin(a)
                return (c*v-s*u,y,s*v+c*u)
            m.box((-.12,4.74,1.24),(.12,4.86,1.405),IVORY,transform=on_lid)
            m.box((-.144,4.87,1.042),(.144,5.01,1.263),PORCELAIN,transform=on_lid)
            m.box((-.103,5.003,.99),(.103,5.082,1.119),MOON_GILT,transform=on_lid)
        round_profile(m,[(5.26,.44),(5.39,.37),(5.50,.25)],MOON_GILT,cap=True)
        round_profile(m,[(5.47,.22),(5.66,.30),(5.86,.23),(5.98,.126)],ICE_JADE,cap=True,sides=8)
        pad(m,0,0,.076,5.95,6.055,LILAC)
    else:
        round_profile(m,[(1.96,1.25),(2.18,1.48),(2.52,1.768),(2.94,1.795),(3.22,1.682),
                         (3.48,1.33),(3.56,1.18)],BLUSH,cap=True)
        round_profile(m,[(2.87,1.797),(3.20,1.696),(3.51,1.328)],VERDIGRIS)
        for y,r,depth,tile in ((2.138,1.51,.215,RED_COPPER),(2.76,1.839,.111,WARM_GILT),
                               (3.13,1.761,.153,WARM_GILT),(3.37,1.515,.096,TERRACOTTA)):
            collar(m,y,r,depth,tile)
        belt_badges(m,1.785,2.568,False)
        handles(m,False)
        collar(m,3.54,1.39,.16,WARM_GILT)
        m.group = 'lid'
        round_profile(m,[(3.625,1.45),(3.796,1.51),(3.88,1.38),(4.03,1.14),(4.22,.90),
                         (4.29,.56),(4.43,.32)],CHARCOAL,cap=True)
        for y,r,d,tile in ((3.773,1.50,.113,WARM_GILT),(4.001,1.203,.07,RED_COPPER),
                           (4.239,.878,.104,VERDIGRIS),(4.377,.448,.099,WARM_GILT)):
            collar(m,y,r,d,tile)
        round_profile(m,[(4.42,.31),(4.52,.24),(4.72,.196),(4.89,.12)],MOSS_JADE,cap=True,sides=8)
        broad=Mesh()
        for face in m.faces:
            broad.group = face['g']
            broad.quad([(x*1.065,y,z*1.065) for x,y,z in face['p']],face['m'],face['glow'])
        return broad.faces
    return m.faces


def retort(m,x,z,cool=False):
    # Auxiliary facing cap is removable. Its stem enters a side socket in the assembled design.
    trim=MOON_GILT if cool else WARM_GILT
    body=PALE_SLATE if cool else TERRACOTTA
    for r,y,h,tile in ((.43,.20,.38,CHARCOAL),(.36,.378,.475,trim),(.32,.47,1.41,body),
                       (.39,1.37,1.57,trim),(.31,1.555,1.65,VERDIGRIS),
                       (.216,1.639,1.74,body),(.105,1.723,1.79,MOSS_JADE)):
        pad(m,x,z,r,y,h,tile)
    box(m,x-.215,.635,z-.34,x+.215,1.18,z-.31,CHARCOAL)
    box(m,x-.141,.755,z-.368,x+.141,1.09,z-.337,MOSS_JADE)
    for u in (-.215,.215):
        box(m,x+u-.035,.615,z-.373,x+u+.035,1.26,z-.33,trim)


def oil_pipe(m,x,z,cool=False):
    # Single-cell construction sample of a cast elbow.
    trim=MOON_GILT if cool else WARM_GILT
    body=PALE_SLATE if cool else RED_COPPER
    box(m,x-.215,.26,z-.205,x+.215,1.06,z+.205,body)
    box(m,x-.217,.827,z-.451,x+.217,1.08,z+.205,body)
    pad(m,x,z,.27,.257,.395,trim)
    pad(m,x,z,.258,.785,.90,trim)
    box(m,x-.27,.79,z-.475,x+.27,1.107,z-.36,trim)
    box(m,x-.185,.85,z-.499,x+.185,1.04,z-.47,CHARCOAL)


def tray(m,x,z):
    pad(m,x,z,.43,.045,.193,DARK_SLATE)
    round_profile(m,[(.15,.252),(.37,.332),(.49,.457),(.545,.462)],MOON_GILT,x=x,z=z,sides=8)
    rim(m,.5,.051,.472,.329,IVORY,x=x,z=z,sides=8)
    round_profile(m,[(.32,.23),(.39,.322)],LILAC,x=x,z=z,sides=8,cap=True)
    for side in (-1,1):
        box(m,x+side*.40-.053,.41,z-.16,x+side*.40+.053,.58,z+.16,ICE_JADE)


def condenser(m,x,z):
    for r,y,Y,tile in ((.448,.23,.40,DARK_SLATE),(.377,.39,.54,MOON_GILT),
                       (.275,.53,1.24,PALE_SLATE),(.34,1.2,1.40,MOON_GILT)):
        pad(m,x,z,r,y,Y,tile)
    round_profile(m,[(1.37,.22),(1.49,.35),(1.82,.35),(1.95,.28),(2.03,.23)],
                  PORCELAIN,x=x,z=z,sides=8,cap=True)
    for y,r,d,tile in ((1.43,.33,.102,MOON_GILT),(1.73,.36,.09,ICE_JADE),(1.94,.29,.105,IVORY)):
        collar(m,y,r,d,tile,x=x,z=z)
    round_profile(m,[(2.00,.16),(2.18,.12),(2.23,.067)],ICE_JADE,x=x,z=z,sides=8,cap=True)
    box(m,x-.11,.69,z-.318,x+.11,1.10,z-.271,VERDIGRIS)
    box(m,x-.036,.775,z-.343,x+.036,1.019,z-.313,ICE_JADE)


def square_deck(m, memberships, cool):
    ground=SHALE if cool else CHARCOAL
    tile=DARK_SLATE if cool else TERRACOTTA
    lining=ICE_JADE if cool else RED_COPPER
    for x,y,z,role in memberships:
        if y!=-1 or role!='casing': continue
        pad(m,x,z,.498,0,.14,ground)
        pad(m,x,z,.481,.14,.231,tile)
        if max(abs(x),abs(z))==3:
            pad(m,x,z,.461,.232,.260,PALE_SLATE)
        for q in (0,1,2,3):
            if q==0 and z>=0 or q==1 and x>=0 or q==2 and z<=0 or q==3 and x<=0:
                continue
            aligned(m,x,z,q,(-.40,.199,-.492),(.40,.248,-.455),lining)


def rails(m,x,z,length,y,q, cool):
    dark=VERDIGRIS if cool else RED_COPPER
    trim=MOON_GILT if cool else WARM_GILT
    aligned(m,x,z,q,(-length/2,y,-.137),(length/2,y+.206,.137),dark)
    aligned(m,x,z,q,(-length/2,y+.193,-.158),(length/2,y+.255,.158),ICE_JADE if cool else trim)
    for offset in (-length*.335,length*.335):
        aligned(m,x,z,q,(offset-.073,y-.042,-.181),(offset+.073,y+.271,.181),trim)


def surround(base, first, second, cool):
    m=Mesh()
    old_floor = [(x,y,z,'casing') for x,y,z,_ in base if y == -1]
    square_deck(m,old_floor+first,cool)
    for x,y,z,r in first:
        if r=='retort':
            retort(m,x,z,cool)
            sign=1 if x>0 else -1
            # Refractory stems run up the inner sides; the existing side axes remain open.
            a,b=sorted((sign*1.46,sign*1.96))
            box(m,a,1.13,z-.139,b,1.43,z+.139,MOON_GILT if cool else RED_COPPER)
        if r=='return_pipe':
            # Put the upper elbow on the installed block and connect it to the lower inlet.
            elbow = Mesh()
            oil_pipe(elbow,x,z,cool)
            for face in elbow.faces:
                m.quad([(u,v+1.57,w) for u,v,w in face['p']],face['m'],face['glow'])
            pad(m,x,z,.17,1.05,1.92,VERDIGRIS if cool else RED_COPPER)
            rails(m,x,1.68,.80,1.13,1,cool)
    if cool:
        square_deck(m,second,True)
        for x,y,z,r in second:
            if r=='condenser': condenser(m,x,z)
            if r=='sorting_tray': tray(m,x,z)
        for s in (-1,1):
            # Upper cold lines run to the sides of the vessel and then return along its back.
            # The forward arms stop before the original ports' vertical clearance.
            a,b=sorted((s*2.52,s*3.02))
            for z in (-3,3):
                k=1 if z>0 else -1
                box(m,a,1.49,z-.151,b,1.68,z+.151,MOON_GILT)
                rails(m,s*2.50,k*2.23,1.59,1.50,1,True)
                pad(m,s*2.50,k*1.52,.175,1.66,2.02,VERDIGRIS)
                a2,b2=sorted((s*1.57,s*2.52))
                box(m,a2,1.99,k*1.52-.142,b2,2.166,k*1.52+.142,PALE_SLATE)
                box(m,a2,2.17,k*1.52-.091,b2,2.232,k*1.52+.091,ICE_JADE)
            # Product trays receive from the lower bronze chute.
            a3,b3=sorted((s*1.58,s*3.0))
            box(m,a3,.603,-1.18,b3,.72,-.85,MOON_GILT)
            box(m,a3,.726,-1.107,b3,.783,-.917,LILAC)
    return m.faces


def build(spec, tier):
    def placements(cells):
        return [(c["x"], c["y"], c["z"] - 1, c["role"]) for c in cells]

    cool = tier == "condensing"
    base = placements(spec["cells"])
    first = placements(spec["expansions"]["return_flame"]["cells"])
    second = placements(spec["expansions"]["condensing"]["cells"])
    faces = vessel(cool) + surround(base, first, second, cool)
    for face in faces:
        face["p"] = [[x, round(y - 1.5, 5), z] for x, y, z in face["p"]]
    return {"version": 1, "faces": faces}


def material_tile(index, base):
    rng = Random(8109 + index * 221)
    rows = []
    for y in range(16):
        row = []
        for x in range(16):
            value = rng.choice((-4, -3, -1, 0, 0, 1, 3, 5))
            if (x * 7 + y * 9 + index) % 27 == 0:
                value += 11
            if x <= 1 or y <= 1:
                value += 12
            if x >= 14 or y >= 14:
                value -= 15
            if index in (CHARCOAL, TERRACOTTA, DARK_SLATE, SHALE):
                if (x // 5 + y // 4) % 2:
                    value += 6
                if x in (4, 9, 11) and y > 3:
                    value -= 4
            if index in (PALE_SLATE, PORCELAIN, LILAC) and (x + y // 2 + 6) % 19 < 3:
                value += 7
            if index in (RED_COPPER, WARM_GILT, MOON_GILT) and y % 6 == 2:
                value += 4
            row.append(tuple(min(255, max(0, channel + value)) for channel in base))
        rows.append(row)
    return rows


def component_elements(kind):
    # Bounds in model pixels, with the connection facing north before rotation.
    if kind == "retort":
        boxes = [
            ((1, 0, 1), (15, 2, 15), CHARCOAL), ((2, 2, 2), (14, 4, 14), WARM_GILT),
            ((3, 4, 3), (13, 12, 13), TERRACOTTA), ((2, 12, 2), (14, 14, 14), WARM_GILT),
            ((4, 14, 4), (12, 15, 12), VERDIGRIS), ((6, 15, 6), (10, 16, 10), MOSS_JADE),
            ((4, 5, 2), (12, 11, 3), CHARCOAL), ((6, 6, 1.5), (10, 10, 2), MOSS_JADE),
        ]
    elif kind == "return_pipe":
        boxes = [
            ((3, 0, 3), (13, 2, 13), WARM_GILT), ((4.5, 2, 4.5), (11.5, 12, 11.5), RED_COPPER),
            ((4, 10, 1), (12, 14, 11.5), RED_COPPER), ((3.5, 9, 0), (12.5, 15, 2), WARM_GILT),
            ((5, 10.5, -.1), (11, 13.5, .1), CHARCOAL),
        ]
    elif kind == "condenser":
        boxes = [
            ((1, 0, 1), (15, 2, 15), DARK_SLATE), ((2, 2, 2), (14, 4, 14), MOON_GILT),
            ((4, 4, 4), (12, 10, 12), PALE_SLATE), ((3, 10, 3), (13, 12, 13), MOON_GILT),
            ((3, 12, 3), (13, 15, 13), PORCELAIN), ((4, 13, 2.5), (12, 14, 3), ICE_JADE),
            ((6, 15, 6), (10, 16, 10), ICE_JADE), ((7, 5, 3.5), (9, 9, 4), VERDIGRIS),
        ]
    elif kind == "sorting_tray":
        boxes = [
            ((1, 0, 1), (15, 2, 15), DARK_SLATE), ((4, 2, 4), (12, 4, 12), MOON_GILT),
            ((2, 4, 2), (14, 5, 14), LILAC), ((1, 5, 1), (3, 8, 15), IVORY),
            ((13, 5, 1), (15, 8, 15), IVORY), ((3, 5, 1), (13, 7, 3), IVORY),
            ((3, 5, 13), (13, 8, 15), IVORY), ((1, 6, 6), (2, 8, 10), ICE_JADE),
            ((14, 6, 6), (15, 8, 10), ICE_JADE),
        ]
    else:
        raise ValueError(kind)
    result = []
    for lo, hi, tile in boxes:
        u, v = (tile % 8) * 2, (tile // 8) * 2
        uv = [u, v, u + 2, v + 2]
        faces = {side: {"texture": "#atlas", "uv": uv} for side in ("north", "south", "east", "west", "up", "down")}
        result.append({"from": lo, "to": hi, "faces": faces})
    return result
