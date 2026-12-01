"""Continuous hard-edged meshes. Dimensions use 16 model units per block."""
from __future__ import annotations

from math import sqrt
from .designs import Design, PROFILES, WINGS

UV_QUAD = ((0,1),(1,1),(1,0),(0,0))
KINDS = (
    ("sword", "剑"), ("spear", "枪"), ("gauntlet", "拳套"),
    ("pickaxe", "镐"), ("axe", "斧"), ("shovel", "铲"), ("hoe", "锄"),
)
SHINE = {"metal":.45,"edge":.62,"dark":.31,"trim":.53,"gem":.57,"wood":.04,"wrap":.04,"stamp":.33}

class Mesh:
    def __init__(self, family: str):
        self.family = family
        self.faces = []

    def face(self, points, slot, uv=UV_QUAD, *, shine=None):
        self.faces.append((
            tuple(points), tuple(uv), f"{self.family}/{slot}",
            SHINE[slot] if shine is None else shine,
        ))

    def relief(self, points, slot):
        """Points are written clockwise in the front view, from lower left."""
        for side in (1,-1):
            positions = [(x,y,z*side) for x,y,z in points]
            if side < 0:
                self.face(positions[::-1],slot,UV_QUAD[::-1])
            else:
                self.face(positions,slot)

    def loft(self, rows, slot="metal", flank=None, *, end=None, transform=None):
        """Join subdivided flat-sided cross sections, with a closed blade or handle."""
        if transform is None:
            def transform(p):
                return p

        rings = []
        for y,cx,cz,left,right,thick in rows:
            rings.append([transform((cx+x,y,cz+z)) for x,z in (
                (-.64*left,thick),(.64*right,thick),(right,.36*thick),
                (right,-.36*thick),(.64*right,-thick),(-.64*left,-thick),
                (-left,-.36*thick),(-left,.36*thick),
            )])

        span = rows[-1][0] - rows[0][0]
        for j,(a,b) in enumerate(zip(rings,rings[1:])):
            v0 = .98 - .96*(rows[j][0]-rows[0][0])/span
            v1 = .98 - .96*(rows[j+1][0]-rows[0][0])/span
            for i in range(len(a)):
                k = (i+1)%len(a)
                material = flank if flank and i not in (0,4) else slot
                self.face((a[i],a[k],b[k],b[i]), material, ((.02,v0),(.98,v0),(.98,v1),(.02,v1)))
        for points in (rings[0][::-1],rings[-1]):
            self.face(points, end or flank or slot, ((.2,.15),(.8,.15),(.95,.35),(.95,.65),
                                                    (.8,.85),(.2,.85),(.05,.65),(.05,.35)))

    def bar(self, xyz, size, slot, flank=None):
        x,y,z=xyz
        w,h,d=(s/2 for s in size)
        self.loft(((y-h,x,z,w,w,d),(y+h,x,z,w,w,d)),slot,flank)

    def head_x(self, rows, y0, slot="metal", flank="edge"):
        self.loft([(x,-rise,z,hi,lo,width) for x,rise,lo,hi,width,z in rows],
                  slot,flank,transform=lambda p:(p[1],y0-p[0],p[2]))


def symmetric(y,r,d=None,x=0,z=0):
    return y,x,z,r,r,r if d is None else d


def band(m, y, width, depth, height, slot="trim", x=0):
    m.loft((
        symmetric(y-height*.50,width*.87,depth*.86,x),
        symmetric(y-height*.27,width,depth,x),
        symmetric(y+height*.32,width,depth,x),
        symmetric(y+height*.50,width*.89,depth*.88,x),
    ),slot,"edge" if slot=="metal" else None)


def shaft(m, h, r, *, long=False, tool=False):
    # Little flex in the silhouette, while the tang remains centered on the head.
    m.loft([symmetric(t*h,r*w,r*.83*w,x*r) for t,w,x in (
        (0,.88,-.06),(.04,1.12,-.05),(.13,1.04,-.10),(.34,1.0,-.11),
        (.57,.86,.06),(.82,.78,.07),(1,.72,0),
    )],"wood")
    m.loft([symmetric(t*h,r*w,r*.89*w,x*r) for t,w,x in (
        (.125,1.03,-.10),(.146,1.13,-.09),(.36,1.08,-.10),
        (.385,.98,-.09),
    )],"wrap")
    band(m,.036*h,r*1.15,r*.95,.48 if tool else .65,"dark")
    band(m,.130*h,r*1.13,r*.94,.19 if tool else .26)
    band(m,.384*h,r*1.0,r*.91,.18 if tool else .25)
    if long:
        m.loft([symmetric(h*t,r*w,r*.86*w) for t,w in (
            (.715,.83),(.734,.92),(.899,.88),(.916,.81),
        )],"wrap")
        for t in (.735,.905):
            band(m,h*t,r*.94,r*.85,.40)


def y_at(rows, y, col):
    for a,b in zip(rows,rows[1:]):
        if a[0] <= y <= b[0]:
            p = (y-a[0])/(b[0]-a[0])
            return a[col]*(1-p)+b[col]*p
    return rows[-1][col]


def seal(m, x, y, half, depth, stretch=1):
    """An etched pixel mark laid directly on both sloped faces."""
    m.relief(((x-half,y-half*stretch,depth),(x+half,y-half*stretch,depth),
              (x+half,y+half*stretch,depth),(x-half,y+half*stretch,depth)), "stamp")


def gemstone(m, y, width, thickness, x=0, taller=1):
    for side in (-1,1):
        z = thickness*side
        m.loft((symmetric(y-width*.63*taller,width*.5,width*.19,x,z),
                symmetric(y,width,width*.31,x,z),
                symmetric(y+width*.63*taller,width*.50,width*.19,x,z)), "trim","dark")
        m.loft((symmetric(y-width*.39*taller,width*.19,width*.13,x,z+side*width*.20),
                symmetric(y,width*.55,width*.23,x,z+side*width*.23),
                symmetric(y+width*.39*taller,width*.19,width*.13,x,z+side*width*.20)), "gem","trim")


def blade(m, base, height, width, profile, zthick, accent, *, head=False):
    shape = PROFILES[profile]
    rows = [
        (base+t*height,0,0,width*l,width*r,zthick*(1-.55*t)*(.72 if t==0 else 1))
        for t,l,r in shape
    ]
    m.loft(rows,"metal","edge")

    # Fullers and bevels taper along the existing blade faces.
    t0, t1 = (.09,.82) if head else (.055,.90)
    y0,y1=base+t0*height,base+t1*height
    sections=[y0,*[row[0] for row in rows if y0 < row[0] < y1],y1]
    for a,b in zip(sections,sections[1:]):
        sides=[]
        for y in (a,b):
            t=(y-base)/height
            width_at=min(y_at(rows,y,3),y_at(rows,y,4))
            w=min(width_at*.57,width*.41)
            fade = .53 if y in (y0,y1) else 1
            edge_z=y_at(rows,y,5)+.014
            center=width*.11*(t-.45) if profile in ("crescent","sunrise","dawn","sprout") else 0
            sides.append((y,center,w*fade,edge_z,t))
        a,b=sides
        def quad(a0,a1,b1,b0,slot):
            m.relief(((a[1]+a[2]*a0,a[0],a[3]),(a[1]+a[2]*a1,a[0],a[3]),
                      (b[1]+b[2]*b1,b[0],b[3]),(b[1]+b[2]*b0,b[0],b[3])),slot)
        quad(-1,1,1,-1,"dark")
        rail=.34 if accent in ("void","citadel","dawn","stars") else .22
        for side in (-1,1):
            ar = side*.75
            # The line becomes a second material along a stepped profile.
            m.relief(((a[1]+a[2]*(ar-rail*.5),a[0],a[3]+.012),
                      (a[1]+a[2]*(ar+rail*.5),a[0],a[3]+.012),
                      (b[1]+b[2]*(ar+rail*.5),b[0],b[3]+.012),
                      (b[1]+b[2]*(ar-rail*.5),b[0],b[3]+.012)),"trim")
        if accent in ("dawn","stars","prism","thunder","sprout"):
            a_frac=.18 if accent=="dawn" else .34
            b_frac=.71 if accent=="dawn" else .69
            if a[4]<b_frac and b[4]>a_frac:
                ys=max(a[0],base+height*a_frac),min(b[0],base+height*b_frac)
                coords=[]
                for y in ys:
                    k=(y-a[0])/(b[0]-a[0])
                    c=a[1]+(b[1]-a[1])*k
                    r=(a[2]+(b[2]-a[2])*k)*(.36 if accent=="dawn" else .2)
                    z=a[3]+(b[3]-a[3])*k+.029
                    coords.append((c-r,c+r,y,z))
                lo,hi=coords
                m.relief(((lo[0],lo[2],lo[3]),(lo[1],lo[2],lo[3]),(hi[1],hi[2],hi[3]),
                          (hi[0],hi[2],hi[3])),"gem")
    # There is a distinct maker's mark on the broad base of the blade.
    cy=base+height*(.21 if head else .29)
    hh=min(height*.049,width*.39)
    zz0=y_at(rows,cy-hh,5)+.066
    zz1=y_at(rows,cy+hh,5)+.066
    m.relief(((-hh,cy-hh,zz0),(hh,cy-hh,zz0),(hh,cy+hh,zz1),(-hh,cy+hh,zz1)),"stamp")


def guard(m, y, width, style, *, small=False):
    wings=WINGS[style]
    spans=tuple((-x,r,d) for x,r,d in reversed(wings[1:]))+wings
    drop=.57 if small else 1
    depth=.69 if small else .88
    m.head_x([(x*width,r*drop,h*drop,h*drop,(h+.19)*depth,0)
              for x,r,h in spans], y, "metal","edge")
    band(m,y,width*.29,depth*.92,1.34*drop,"dark")
    gemstone(m,y,width*.26,depth*.86,taller=.82)


def sword(m, d):
    length,width,profile=d.sword
    base=length*.311
    shaft(m,base,.77+width*.065)
    band(m,.63,width*.51,.65,.71)
    band(m,base-.77,width*.49,.72,.61,"dark")
    blade(m,base-.12,length-base+.12,width,profile,.64 if width<2.4 else .8,d.guard)
    guard(m,base+.04,width*(1.52 if d.guard in ("crescent","gate","stars") else 1.43),d.guard)


def spear(m, d):
    total,span,width,profile=d.spear
    head=total-span
    shaft(m,head+.47,.81+width*.040,long=True)
    band(m,.82,.97,.77,1.03,"metal")
    collar=width*.52
    m.loft((symmetric(head-2.44,collar*.71,.60),
            symmetric(head-1.84,collar*.79,.73),
            symmetric(head+1.51,collar,.84),
            symmetric(head+1.91,collar*.78,.68)),"dark","trim")
    blade(m,head+.63,span-.63,width,profile,.74 if width<2.55 else .93,d.guard,head=True)
    guard(m,head+.38,width*(.99 if d.guard in ("gate","void","citadel","sunrise") else 1.12),d.guard,small=True)
    band(m,head-1.61,collar*.93,.82,.46)
    band(m,head-2.26,collar*.76,.71,.27)


def tool_finish(m, y, w, depth, theme):
    if theme in ("cloud","balance","gate","citadel","void"):
        m.relief(((-w*.68,y-.28,depth),(w*.68,y-.28,depth),
                  (w*.68,y+.17,depth),(-w*.68,y+.17,depth)),"dark")
    seal(m,0,y,min(.58,w*.53),depth+.019,.87)


def pickaxe(m, d):
    span,drop,_,_,_,h=d.tools
    width=span/2
    shaft(m,h+.38,.78,tool=True)
    top=h+.50
    shape=(
        (-1,-drop,.11,.18,.18),(-.81,-drop*.53,.48,.37,.33),
        (-.58,-drop*.22,.61,.57,.48),(-.33,-drop*.06,.68,.68,.58),
        (-.12,0,.82,.75,.63),(.12,0,.82,.75,.63),
        (.34,-drop*.065,.70,.66,.57),(.58,-drop*.28,.57,.53,.44),
        (.82,-drop*.64,.45,.34,.31),(1,-drop*1.05,.11,.16,.13),
    )
    if d.guard in ("thunder","void","gate"):
        delta=(0,-.03,.05,-.23,0,0,-.27,.13,-.14,0)
        shape=[(x,y+drop*v,bd,hd,z) for (x,y,bd,hd,z),v in zip(shape,delta)]
    m.head_x([(x*width,y,lo,hi,dd,0) for x,y,lo,hi,dd in shape],top)
    tool_finish(m,top,.97,.641,d.guard)
    for side in (-1,1):
        # A small temper line fits the flat central face of each wing.
        x0,x1=(.12*width,.321*width) if side>0 else (-.321*width,-.12*width)
        z0,z1=(.642,.585) if side>0 else (.594,.642)
        for back in (-1,1):
            m.face(tuple((x,y,back*z) for x,y,z in (
                (x0,top-.105,z0),
                (x1,top-.105,z1),
                (x1,top+.09,z1),(x0,top+.09,z0),
            ))[::back],"trim")


def axe(m, d):
    _,_,length,_,_,h=d.tools
    shaft(m,h+.18,.81,tool=True)
    y=h-.04
    # The poll, eye and bearded blade are one volume.
    reach=length*.91
    series=[
        (-3.6,.07,1.14,1.09,.68),(-2.85,.12,1.33,1.37,.76),
        (-1.53,.08,1.40,1.50,.76),(.1,.09,1.58,1.42,.73),
        (1.62,.12,2.11,1.60,.66),(reach*.53,.30,length*.65,2.05,.51),
        (reach*.78,.27,length*.79,2.45,.36),(reach,.14,length*.72,2.22,.13),
    ]
    if d.guard in ("crescent","sprout","dawn"):
        series[-3:]=[(reach*.51,.36,length*.62,2.37,.54),
                     (reach*.82,.03,length*.89,2.48,.35),
                     (reach,-.3,length*.61,2.64,.12)]
    if d.guard in ("citadel","balance","window"):
        series[-2:]=[(reach*.84,.08,length*.79,2.23,.34),
                     (reach,.07,length*.74,2.21,.14)]
    m.head_x([(x,up,lo,hi,th,0) for x,up,lo,hi,th in series],y)
    r1=(1.86,y-1.01,.664)
    r2=(reach*.55,y-2.51,.519)
    m.relief(((r1[0],r1[1]-.3,r1[2]),(r2[0],r2[1]-.23,r2[2]),
              (r2[0],r2[1]+.05,r2[2]),(r1[0],r1[1]+.08,r1[2])),"trim")
    tool_finish(m,y+.15,1.08,.744,d.guard)


def shovel(m, d):
    _,_,_,r,_,h=d.tools
    shaft(m,h+.42,.76,tool=True)
    y=h-1.15
    tip=6.27+r*.24
    if d.guard in ("balance","citadel","gate","void"):
        top=((.66,.99,.99),(.89,.96,.96),(.95,.85,.85),(1,.61,.61))
    elif d.guard in ("sprout","crescent","sunrise","dawn"):
        top=((.62,1,.98),(.78,.92,.87),(.91,.71,.68),(1,.33,.25))
    else:
        top=((.64,1,1),(.82,.86,.86),(.95,.55,.55),(1,.26,.26))
    profile=((0,.24,.24),(.14,.26,.26),(.31,.76,.76),(.43,.94,.94),*top)
    rows=[(y+q*tip,0,0,r*l,r*k,.67-.47*q) for q,l,k in profile]
    m.loft(rows,"metal","edge")
    for side in (1,-1):
        m.loft((symmetric(y+.44,.63,.19,0,.53*side),
                symmetric(y+2.3,.59,.29,0,.40*side),
                symmetric(y+4.7,.22,.19,0,.30*side)),"trim","dark")
    z0=y_at(rows,y+3.04,5)+.025
    z1=y_at(rows,y+4.13,5)+.025
    for x in (-1.34,1.34):
        m.relief(((x-.46,y+3.04,z0),(x+.46,y+3.04,z0),
                  (x+.46,y+4.13,z1),(x-.46,y+4.13,z1)),"stamp")


def hoe(m, d):
    _,drop,_,_,reach,h=d.tools
    shaft(m,h+.34,.74,tool=True)
    y=h+.37
    drop*=.35
    if d.guard in ("balance","citadel","gate"):
        drop*=.62
    sections=(
        (-1.14,-.13,.64,.65,.54),(-.58,0,.75,.71,.65),(.61,0,.72,.69,.65),
        (1.58,-.10,.70,.56,.58),(reach*.52,-drop*.43,.69,.49,.48),
        (reach*.78,-drop*.72,.70,.38,.49),(reach*.93,-drop,.51,.32,.46),
        (reach,-drop-.28,.29,.18,.27),
    )
    m.head_x([(x,rise,lo,hi,z,0) for x,rise,lo,hi,z in sections],y)
    tool_finish(m,y,.89,.657,d.guard)
    m.relief(((reach*.55,y-drop*.46-.08,.502),(reach*.79,y-drop*.79-.11,.503),
              (reach*.79,y-drop*.79+.12,.503),(reach*.55,y-drop*.46+.10,.502)),"dark")


BUILDERS = {
    "sword":sword, "spear":spear,
    "pickaxe":pickaxe, "axe":axe, "shovel":shovel, "hoe":hoe,
}


def make(family: str, kind: str, design: Design):
    mesh = Mesh(family)
    BUILDERS[kind](mesh,design)
    return mesh


def face_normal(p,q,r):
    u=[q[i]-p[i] for i in range(3)]
    v=[r[i]-p[i] for i in range(3)]
    n=(u[1]*v[2]-u[2]*v[1],u[2]*v[0]-u[0]*v[2],u[0]*v[1]-u[1]*v[0])
    length=sqrt(sum(x*x for x in n))
    return tuple(x/length for x in n) if length>1e-9 else None
