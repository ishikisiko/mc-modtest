"""Small pagoda maquettes for the wilderness review."""
from math import ceil

from .geometry import Model
from .pavilions import rail, steps
from .towers import flight, opening_wall, stair_posts


WOOD_LEVELS = (
    # Deck level, wall radius, clipped corner.
    (1.50, 4.60, 1.30),
    (5.50, 3.88, 1.16),
    (9.00, 3.39, .93),
    (12.63, 2.72, .80),
    (15.94, 2.13, .66),
)
STONE_EAVES = (
    # Cornice level, body radius, projection.
    (5.15, 3.48, .96),
    (6.93, 3.20, .74),
    (8.51, 2.96, .67),
    (9.98, 2.69, .62),
    (11.36, 2.45, .58),
    (12.66, 2.20, .53),
    (13.88, 1.94, .48),
)


def octagonal_slices(cx, cz, radius, corner):
    """Horizontal pairs of steps preserve the block-built chamfers."""
    yield cx-radius, cx+radius, cz-radius+corner, cz+radius-corner
    for i in range(3):
        a, b = i*corner/3, (i+1)*corner/3
        lo, hi = cx-radius+corner-a, cx+radius-corner+a
        yield lo, hi, cz-radius+a, cz-radius+b
        yield lo, hi, cz+radius-b, cz+radius-a


def subtract_rectangle(bounds, hole):
    x0, x1, z0, z1 = bounds
    if not hole:
        yield bounds
        return
    xa, xb = max(x0, hole[0]), min(x1, hole[1])
    za, zb = max(z0, hole[2]), min(z1, hole[3])
    if xa >= xb or za >= zb:
        yield bounds
        return
    for a, b, c, d in ((x0, x1, z0, za), (x0, x1, zb, z1),
                       (x0, xa, za, zb), (xb, x1, za, zb)):
        if b-a > .04 and d-c > .04:
            yield a, b, c, d


def platform(m, cx, cz, radius, corner, bottom, top, material, hole=None, cut=False):
    for bounds in octagonal_slices(cx, cz, radius, corner):
        for x0, x1, z0, z1 in subtract_rectangle(bounds, hole):
            m.part(x0, bottom, z0, x1, top, z1, material, cut)


def square_box(m, cx, cz, half, lo, hi, mat, cut=False):
    m.part(cx-half, lo, cz-half, cx+half, hi, cz+half, mat, cut)


def finial(m, x, z, y, pedestal, rings, bead):
    """A lotus support, tapered rings, and a cap bead tied to a continuous spine."""
    platform(m, x, z, .70, .22, y, y+.25, pedestal)
    platform(m, x, z, .48, .18, y+.21, y+.45, rings)
    for dx, dz in ((-.41,0),(.41,0),(0,-.41),(0,.41)):
        square_box(m, x+dx, z+dz, .17, y+.22, y+.48, pedestal)
    square_box(m, x, z, .155, y+.37, y+2.22, rings)
    for rise, radius in ((.48,.43),(.83,.38),(1.14,.33),(1.42,.27),(1.67,.22)):
        platform(m, x, z, radius, radius*.29, y+rise, y+rise+.16, rings)
    platform(m, x, z, .19, .09, y+1.87, y+2.35, bead)
    platform(m, x, z, .29, .10, y+2.00, y+2.20, bead)
    square_box(m, x, z, .095, y+2.33, y+2.49, rings)


def eave_tiles(m, cx, cz, radius, inner, base, rise, cut_half=False):
    """Build connected half-block roof courses, lifting the tips along eight ridges."""
    count = ceil(radius*2)
    heights = {}
    for i in range(-count, count):
        for j in range(-count, count):
            x, z = abs(i+.5)*.5, abs(j+.5)*.5
            distance = max(x, z, (x+z)/1.62)
            if not inner <= distance <= radius:
                continue
            t = (radius-distance)/(radius-inner)
            shoulder = min(x,z) / max(x,z)
            ridge = max(0, 1-abs(shoulder-.62)*3.7)
            lift = .39*ridge*max(0, 1-t*3.1)
            heights[i,j] = round((base+rise*(.39*t+.61*t**1.6)+lift)*8)/8
    for (i,j), height in heights.items():
        x, z = cx+i*.5, cz+j*.5
        around = [heights.get((i-1,j)),heights.get((i+1,j)),heights.get((i,j-1)),heights.get((i,j+1))]
        intersects_outer = max(abs(i+.5),abs(j+.5),(abs(i+.5)+abs(j+.5))/1.62)*.5 > radius-.57
        shadow = min([height-.30]+[h-.16 for h in around if h is not None])
        cut = cut_half and (i>=0 or j>=0)
        m.part(x, shadow, z, x+.5, height-.12, z+.5,
               "pagoda_ochre" if intersects_outer else "roof_back", cut)
        pattern = (i*7+j*13+i*j)%19
        tile = ("pagoda_glaze_edge" if intersects_outer else
                "pagoda_glaze_shadow" if pattern in (0,3,12) else "pagoda_glaze")
        m.part(x, height-.12, z, x+.5, height, z+.5, tile, cut)
        if abs(i+.5)>abs(j+.5) and j%2==0:
            m.part(x+.02, height-.014, z+.15, x+.49, height+.047, z+.25, "pagoda_glaze_edge", cut)
        if abs(i+.5)<=abs(j+.5) and i%2==0:
            m.part(x+.17, height-.014, z+.02, x+.27, height+.047, z+.49, "pagoda_glaze_edge", cut)
    return heights


def arch_shutters(m, x, floor, z, half, height, cut):
    """Set a lattice back from the facade trim."""
    m.part(x-half, floor, z-.16, x+half, floor+height, z-.04, "black_wood", cut)
    m.part(x-half+.09, floor+.14, z-.05, x+half-.09, floor+height-.16, z+.008, "paper", cut)
    for dx in (-half, -half*.44, 0, half*.44, half-.07):
        m.part(x+dx, floor, z, x+dx+.07, floor+height, z+.095, "pagoda_red", cut)
    for h in (0, height*.47, height-.10):
        m.part(x-half, floor+h, z, x+half, floor+h+.10, z+.119, "pagoda_ochre", cut)


def tier_walls(m, cx, cz, r, corner, lo, hi, level):
    """Wood columns and infill enclosing the floor below one roof skirt."""
    bevel = corner/3
    xa, xb = cx-r+corner, cx+r-corner
    z0, z1 = cz-r, cz+r
    removable = level<=2
    for sx in (-1,1):
        for sz in (-1,1):
            cut = removable and (sx>0 or sz>0)
            for i in range(3):
                a, b = r-(i+1)*bevel, r-i*bevel
                v = r-corner+(i+1)*bevel
                x0,x1 = sorted((cx+sx*(a-.28),cx+sx*b))
                c,d = sorted((cz+sz*(v-bevel-.28),cz+sz*v))
                m.part(x0, lo, c, x1, hi, d, "pagoda_red", cut)
    for side in (-1,1):
        x0,x1 = sorted((cx+side*r,cx+side*(r-.35)))
        near, far = z0+corner-.07, z1-corner+.09
        cut = removable and side>0
        m.part(x0, lo, near, x1, lo+.75, far, "pagoda_red", cut)
        m.part(x0, hi-.50, near, x1, hi, far, "pagoda_red", cut)
        for a,b in ((near,cz-.70),(cz+.70,far)):
            m.part(x0, lo+.75, a, x1, hi-.50, b, "pagoda_wall", cut)
        for offset in (-.65,-.36,-.07,.22,.51):
            m.part(x0-.022, lo+.75, cz+offset, x1+.022, hi-.53, cz+offset+.075, "pagoda_ochre", cut)
    back = z0+.38
    m.part(xa-.04, lo, z0, xb+.04, hi, back, "pagoda_wall")
    for x in (xa, cx, xb):
        m.part(x-.14, lo, z0-.07, x+.14, hi, back+.04, "pagoda_red")

    if level==0:
        widths=[1.32,1.32,1.32,1.32,1.19,.84,.49]
        opening_wall(m, xa-.09, xb+.09, z1-.46, z1, lo, hi, cx, widths,
                     "pagoda_red", "pagoda_ochre", True)
    else:
        slit = 1.28 if level in (1,2) else .60
        for a,b in ((xa-.06,cx-slit),(cx+slit,xb+.06)):
            m.part(a, lo, z1-.34, b, hi, z1, "pagoda_wall", removable)
        body_lo = lo+.80 if level!=2 else lo+.16
        m.part(cx-slit, lo, z1-.35, cx+slit, body_lo, z1, "pagoda_red", removable)
        m.part(cx-slit, hi-.38, z1-.35, cx+slit, hi, z1, "pagoda_red", removable)
        for x in (cx-slit, cx+slit):
            m.part(x-.14, lo, z1-.40, x+.14, hi, z1+.09, "pagoda_ochre", removable)
        if level==2:
            m.part(cx-slit, lo+.14, z1-.20, cx+slit, lo+.93, z1+.04, "pagoda_red", removable)
            for x in (cx-.72,cx,cx+.72):
                m.part(x-.056, lo+.38, z1-.26, x+.056, lo+.89, z1-.18, "pagoda_ochre", removable)
        else:
            arch_shutters(m,cx,body_lo+.04,z1-.025,slit-.09,hi-body_lo-.46,removable)
    for x in (xa,xb):
        m.part(x-.145, lo, z1-.36, x+.145, hi, z1+.07, "pagoda_red", removable)
        m.part(x-.22, lo+.05, z1-.34, x+.22, lo+.22, z1+.115, "pagoda_stone_cap", removable)
    m.part(xa-.12, hi-.27, z1-.40, xb+.12, hi+.03, z1+.15, "pagoda_ochre", removable)


def wooden_brackets(m, cx, cz, r, corner, y, cut_half):
    for sx, sz in ((-1,-1),(-1,1),(1,-1),(1,1)):
        for dx,dz in ((r-corner+.18,r-.05),(r-.05,r-corner+.18)):
            x, z = cx+sx*dx, cz+sz*dz
            cut = cut_half and (sx>0 or sz>0)
            for d,h in ((.17,0),(.23,.17),(.33,.34)):
                square_box(m,x,z,d,y+h,y+h+.23,"pagoda_ochre" if h==.17 else "pagoda_red",cut)


def wood_pagoda():
    m = Model(16, 15, 33)
    cx, cz = 7.75, 7.0
    def land(x,z):
        if x<=1 and z<=3: return 2
        if z<=1 or x<=1 and z<=7 or x>=14 and z<=3: return 1
        return 0
    m.ground("cliff", land, bottom=-3)
    for x,z,h in ((0,1,.75),(1,2,.94),(1,6,.88),(0,8,1.20),(14,1,.89),(14,9,.64),(15,10,.75)):
        m.rubble(x,land(x,z),z,"slate",h)
    m.tree(1,2,2,5,"conifer","pine_bark",2,0)
    m.cell(1,9,2,"pine_tips",True)
    for x,z in ((0,9),(2,13),(12,13),(14,6),(15,12)):
        m.plant(x,land(x,z),z,"fern",.66)
    platform(m,cx,cz,6.16,1.63,0,.80,"pagoda_stone")
    platform(m,cx,cz,6.06,1.60,.75,1.17,"pagoda_stone")
    platform(m,cx,cz,6.17,1.66,1.16,1.50,"pagoda_stone_cap")
    m.part(6.08,0,12.97,9.42,1.50,13.5,"pagoda_stone_cap")
    steps(m,6.08,15,3.34,3,material="pagoda_stone_cap")
    for x in (5.30,9.62):
        m.part(x,0,12.75,x+.55,.59,14.85,"pagoda_stone")
        m.part(x-.04,.56,12.75,x+.59,.71,14.65,"pagoda_stone_cap")
        m.part(x,.57,12.72,x+.55,1.44,13.61,"pagoda_stone")
        m.part(x-.06,1.39,12.68,x+.61,1.59,13.65,"pagoda_stone_cap")
    for x in (3.36,12.14):
        m.lamp(x,1.50,11.75,"warm","bronze")

    for level, ((deck, radius, corner), ceiling) in enumerate(zip(WOOD_LEVELS,(4.44,7.99,11.63,14.93,18.30))):
        tier_walls(m,cx,cz,radius,corner,deck,ceiling,level)
        wooden_brackets(m,cx,cz,radius,corner,ceiling-.39,level<=2)
        if level>0:
            opening = ((4.81,6.74,5.875,9.875) if level==1 else
                       (8.06,9.94,5.875,9.375) if level==2 else None)
            platform(m,cx,cz,radius+.15,corner+.08,deck-.27,deck,"oak",opening)
    for radius, inner, bottom, rise, cut in (
        (5.90,3.48,4.61,.88,True),
        (5.03,2.70,8.13,.83,True),
        (4.32,2.32,11.78,.79,False),
        (3.62,1.77,15.07,.80,False),
        (2.94,0,18.43,2.09,False),
    ):
        eave_tiles(m,cx,cz,radius,inner,bottom,rise,cut)
    square_box(m,cx,cz,.58,19.85,20.57,"pagoda_glaze_shadow")
    finial(m,cx,cz,20.39,"verdigris","bronze_pat","brass")
    for x,z in ((cx-4.64,cz+3.08),(cx+4.64,cz+3.08),(cx+3.08,cz-4.64)):
        m.part(x-.057,4.26,z-.057,x+.057,4.64,z+.057,"bronze",cut=True)
        square_box(m,x,z,.133,4.10,4.32,"bronze_pat",True)
        square_box(m,x,z,.18,4.07,4.17,"bronze",True)

    assert flight(m,4.98,6.55,9.875,1.50,8,-1,"oak","pagoda_red")==5.50
    assert flight(m,8.16,9.79,5.875,5.50,7,1,"oak","pagoda_red")==9.00
    stair_posts(m,6.43,9.875,1.50,8,-1,"pagoda_red")
    stair_posts(m,8.30,5.875,5.50,7,1,"pagoda_red")
    for a,b,y in (((4.80,6.16),(4.80,9.72),5.5),((6.71,6.17),(6.71,9.72),5.5),
                  ((8.02,5.98),(8.02,9.12),9),((9.98,5.95),(9.98,9.12),9),
                  ((8.08,5.85),(9.95,5.85),9)):
        rail(m,a,b,y,"pagoda_red")
    m.lamp(cx,5.50,3.87,"warm","bronze")
    m.lamp(cx,9.00,4.31,"warm","bronze")
    m.part(7.02,4.01,11.60,8.48,4.34,11.79,"pagoda_red",True)
    m.part(7.20,4.08,11.78,8.30,4.27,11.85,"paper",True)
    m.pin("上塔的石阶",7.75,1.62,13.73)
    m.pin("二层折返处",6.92,6.27,5.0)
    m.pin("三层望瀑口",7.63,10.0,10.15)
    m.marks["waterfall_view"] = [7, 10, 10]
    m.approach(7.75,.50,14.64)
    return m


def stone_cornice(m,cx,cz,y,r,extra):
    """Brick corbelling, a thin shadow line, and a bevelled weathering course."""
    for inset, y0, y1, mat in (
        (.54,-.18,.02,"lotus_oxide"),
        (.37,-.02,.15,"lotus_ash"),
        (.17,.10,.25,"lotus_stone"),
        (.00,.22,.39,"lotus_carve"),
        (.09,.36,.49,"lotus_ash"),
        (.23,.46,.59,"lotus_stone"),
        (.42,.56,.69,"lotus_stone"),
    ):
        extent=r+extra-inset*min(1,extra/.70)
        platform(m,cx,cz,extent,.64, y+y0,y+y1,mat)
    count=max(2,int((r-.45)*1.6))
    for side in (-1,1):
        f=cz+side*(r+extra-.23)
        for i in range(-count,count+1):
            x=cx+i*.48
            m.part(x-.085,y+.10,f-.09,x+.087,y+.24,f+.09,"lotus_oxide")
            g=cx+side*(r+extra-.23)
            z=cz+i*.48
            m.part(g-.09,y+.10,z-.085,g+.09,y+.24,z+.087,"lotus_oxide")


def stone_pagoda():
    m = Model(13,13,34)
    cx, cz = 6.5, 6.0
    def land(x,z):
        if x<=1 and z<=1: return 2
        if z<=1 or x>=11 and z<=3 or x<=1 and z<=5: return 1
        return 0
    m.ground("ochre", land, bottom=-3)
    for x,z,h in ((0,1,1.16),(1,0,.81),(12,1,.74),(12,5,.78),(1,6,.61),(0,9,.62),(11,10,.64)):
        m.rubble(x,land(x,z),z,"red_rock",h)
    m.tree(11,1,1,5,"yellow_leaf","bark",1,-1)
    for position, (material, cut) in m.cells.items():
        if cut:
            m.cells[position] = (material, False)
    for x,z in ((0,6),(1,11),(12,8),(10,12),(3,12)):
        m.plant(x,land(x,z),z,"herb",.63)
    platform(m,cx,cz,5.42,1.09,0,.48,"lotus_ash")
    platform(m,cx,cz,5.27,1.07,.42,.74,"lotus_stone")
    platform(m,cx,cz,5.45,1.13,.70,1.0,"lotus_carve")
    m.part(5.13,0,11.13,7.87,1,12.0,"lotus_carve")
    steps(m,5.13,13,2.74,2,material="lotus_carve")
    for x in (4.47,8.04):
        m.part(x,0,11.11,x+.44,.61,12.73,"lotus_ash")
        m.part(x-.055,.58,11.06,x+.50,.76,12.64,"lotus_stone")

    # The pedestal surrounds the solid tower core. The east and front faces
    # carry separate panels so that the recess has visible depth.
    platform(m,cx,cz,3.72,.72,1.0,1.33,"lotus_ash")
    lower_hole=(4.95,8.05,8.60,9.62)
    platform(m,cx,cz,3.48,.62,1.30,5.22,"lotus_stone",lower_hole)
    opening_wall(m,4.90,8.10,9.08,9.47,1.34,5.18,cx,[1.35,1.35,1.35,1.30,1.05,.73,.38,.25],
                 "lotus_ash","lotus_carve")
    m.part(5.19,1.31,8.68,7.81,1.65,9.10,"lotus_oxide")
    m.part(5.28,1.61,8.66,7.72,1.84,9.12,"lotus_carve")
    platform(m,cx,8.86,.62,.18,1.84,2.03,"lotus_carve")
    for dx in (-.49,-.29,0,.29,.49):
        m.part(cx+dx-.08,2.0,8.66,cx+dx+.08,2.23+(.13 if dx==0 else 0),9.16,"lotus_carve")
    m.part(6.32,2.17,8.58,6.68,2.80,8.94,"lotus_oxide")
    m.part(6.36,2.75,8.60,6.64,3.02,8.90,"lotus_carve")
    for x in (3.92,8.88):
        m.part(x-.15,1.34,9.35,x+.15,4.84,9.59,"lotus_ash")
        m.part(x-.25,1.33,9.32,x+.25,1.55,9.67,"lotus_carve")
        m.part(x-.24,4.57,9.31,x+.24,4.83,9.64,"lotus_carve")
    for side in (-1,1):
        x=cx+side*3.49
        m.part(x-.072,1.55,5.09,x+.072,4.25,6.91,"lotus_ash")
        for z in (5.11,6.69):
            m.part(x-.12,1.56,z,x+.12,4.10,z+.20,"lotus_carve")
        for y,w in ((3.8,.74),(4.0,.55),(4.19,.36),(4.35,.19)):
            m.part(x-.14,y,cz-w,x+.14,y+.20,cz+w,"lotus_carve")
        for z in (5.47,5.76,6.04,6.33):
            m.part(x-.12,2.45,z,x+.12,3.39,z+.136,"lotus_oxide")

    past=5.12
    for y,r,projection in STONE_EAVES:
        if y-past>.20:
            platform(m,cx,cz,r,.55,past,y+.11,"lotus_stone")
            f=cz+r
            m.part(cx-.36,past+.11,f-.045,cx+.36,y-.11,f+.035,"lotus_ash")
            m.part(cx-.24,past+.16,f+.016,cx+.24,y-.25,f+.089,"lotus_oxide")
        stone_cornice(m,cx,cz,y,r,projection)
        past=y+.54
    for radius, bottom, top in ((1.71,14.40,14.74),(1.38,14.72,15.02),(1.03,15.00,15.32),(.77,15.30,15.56)):
        platform(m,cx,cz,radius,.29,bottom,top,"lotus_ash" if radius>1.4 else "lotus_stone")
    finial(m,cx,cz,15.55,"lotus_carve","lotus_ash","bronze_pat")

    # Set lights beyond the front approach and leave a clear circuit around the base.
    for x,z in ((3.64,10.96),(9.36,10.96)):
        square_box(m,x,z,.30,1,1.17,"lotus_ash")
        m.lamp(x,1.16,z,"warm","bronze")
    m.pin("莲座龛",6.5,2.83,9.60)
    m.pin("绕塔的石台",10.90,1.2,6.45)
    m.pin("莲形塔刹",6.5,17.8,6.0)
    m.approach(6.5,.50,12.67)
    return m
