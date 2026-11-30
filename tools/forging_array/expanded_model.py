"""Authored formed meshes for the 7×7 and 9×9 stages of the Xuan-shu ding."""

from __future__ import annotations

import itertools
import math
from random import Random

from tools.forging_array.formed_model import (
    ASH, BRONZE, COPPER, DARK, EDGE, EMBER, FIRE, GOLD, IRON, JADE, PATINA, RIVET, STONE_EDGE, Mesh,
)

# The first sixteen tiles are shared with the original ding atlas.
EXPANDED_MATERIALS = {
    "forge_stone": ((96, 98, 91), 13, 13),
    "oxide": ((74, 108, 94), 9, 18),
    "cast_copper": ((150, 87, 52), 17, 13),
    "meteor": ((67, 76, 87), 17, 12),
    "meteor_edge": ((104, 120, 131), 12, 19),
    "blue_stone": ((79, 103, 124), 12, 14),
    "silver": ((173, 177, 157), 14, 26),
    "pale_jade": ((137, 192, 166), 16, 27),
    "vent": ((83, 43, 35), 3, 17),
    "cast_black": ((56, 60, 57), 13, 16),
    "warm_brass": ((178, 128, 66), 20, 22),
    "warm_bevel": ((114, 105, 79), 17, 18),
    "deep_copper": ((117, 65, 43), 15, 20),
    "sky_iron": ((62, 73, 88), 15, 14),
    "sky_lip": ((112, 126, 142), 18, 24),
    "moon_metal": ((169, 173, 155), 16, 24),
    "old_gold": ((162, 124, 75), 17, 24),
    "ink_stone": ((39, 46, 60), 15, 12),
    "glaze": ((64, 105, 112), 17, 18),
    "mint_cut": ((139, 191, 161), 20, 20),
    "hot_copper": ((209, 79, 28), 10, 20),
    "dark_flue": ((53, 31, 25), 9, 14),
    "refractory": ((72, 58, 49), 12, 13),
}
(FORGE_STONE, OXIDE, CAST_COPPER, METEOR, METEOR_EDGE, BLUE_STONE, SILVER, PALE_JADE, VENT,
 CAST_BLACK, WARM_BRASS, WARM_BEVEL, DEEP_COPPER, SKY_IRON, SKY_LIP, MOON_METAL, OLD_GOLD,
 INK_STONE, GLAZE, MINT_CUT, HOT_COPPER, DARK_FLUE, REFRACTORY) = range(16, 39)

def snapped(point):
    return tuple(round(v * 64) / 64 for v in point)


def solid(mesh, lo, hi, material, glow=False, *, collision=False):
    mesh.box(snapped(lo), snapped(hi), material, glow=glow, collision=collision)


def square(mesh, x, z, radius, y, top, material, glow=False, *, collision=False):
    solid(mesh, (x - radius, y, z - radius), (x + radius, top, z + radius), material, glow, collision=collision)


def oriented_box(mesh, x, z, quarter, lo, hi, material, glow=False):
    """Local object faces local -Z; positive quarter rotates it towards -X."""
    def rotate(p):
        u, v, w = p
        for _ in range(quarter % 4):
            u, w = w, -u
        return u + x, v, w + z
    mesh.box(snapped(lo), snapped(hi), material, glow=glow, transform=rotate)


def deck(mesh, radius, deck_cells):
    late = radius == 4
    mesh.rim(radius + .5, radius - .5, 0, .1875, METEOR if late else DARK)
    stone = BLUE_STONE if late else FORGE_STONE
    for x, z in deck_cells:
        square(mesh, x, z, .484, .1875, .25, stone)
        # Broad square slabs with rails confined to their own block.
        if abs(x) == radius:
            q = 1 if x < 0 else 3
        else:
            q = 0 if z < 0 else 2
        def edge(lo, hi, tile):
            oriented_box(mesh, x, z, q, lo, hi, tile)
        edge((-.43,.061,-.500),(.43,.123,-.468), METEOR_EDGE if late else OXIDE)
        edge((-.45,.218,-.48),(.45,.28,-.395), METEOR_EDGE if late else STONE_EDGE)
        entrance = z == -radius and abs(x) <= 1
        if entrance:
            for shift in (-.24, .24):
                edge((shift-.029,.25,-.390),(shift+.029,.28,.44), SILVER if late else BRONZE)
            if x == 0:
                edge((-.125,.251,-.22),(.125,.28,.23), METEOR_EDGE if late else EDGE)
            continue
        edge((-.45,.25,.32),(.45,.281,.392), METEOR_EDGE if late else IRON)
        edge((-.40,.281,.333),(.40,.313,.365), PALE_JADE if late else PATINA)
        if (x + z) % 2 == 0:
            for shift in (-.30, .30):
                edge((shift-.035,.283,-.457),(shift+.035,.312,-.396), SILVER if late else RIVET)


def corner_seat(mesh, x, z):
    mesh.collision_boxes.append([[x-.32,.25,z-.32],[x+.32,1.34,z+.32]])
    for radius, y, top, material in (
        (.446,.25,.38,ASH),(.414,.38,.50,STONE_EDGE),(.363,.50,.60,OXIDE),
        (.295,.60,1.13,FORGE_STONE),(.36,.68,.78,BRONZE),
        (.40,1.04,1.15,OXIDE),(.446,1.15,1.27,BRONZE),(.394,1.27,1.34,IRON),
        (.28,1.335,1.401,COPPER),(.192,1.402,1.465,PATINA),
    ):
        square(mesh, x, z, radius, y, top, material)
    for dx in (-.209,.209):
        for dz in (-.209,.209):
            square(mesh,x+dx,z+dz,.055,.57,1.03,CAST_COPPER)
    for q in range(4):
        oriented_box(mesh,x,z,q,(-.14,.77,-.317),(.14,1.02,-.287),DARK)
        oriented_box(mesh,x,z,q,(-.063,.825,-.347),(.063,.955,-.318),OXIDE)
        oriented_box(mesh,x,z,q,(-.039,.870,-.371),(.039,.939,-.340),PATINA)
    solid(mesh,(x-.165,1.465,z-.045),(x+.165,1.496,z+.045),BRONZE)
    solid(mesh,(x-.046,1.465,z-.165),(x+.046,1.496,z+.165),BRONZE)


def bellows(mesh, x, z):
    mesh.collision_boxes.append([[x-.39,.25,z-.39],[x+.39,1.54,z+.39]])
    q = 1 if x < 0 else 3
    def box(lo, hi, tile):
        oriented_box(mesh, x, z, q, lo, hi, tile)

    # Thick casting on stone runners. The outward face has a recessed grate.
    box((-.444,.25,-.446),(.444,.42,.431), DARK)
    box((-.403,.42,-.414),(.403,.53,.39), BRONZE)
    box((-.404,.53,-.327),(.404,1.37,.34), IRON)
    box((-.404,1.32,-.451),(.404,1.45,.408), OXIDE)
    box((-.422,1.44,-.435),(.422,1.55,.411), BRONZE)
    box((-.327,1.55,-.326),(.327,1.62,.33), CAST_COPPER)
    box((-.232,1.62,-.233),(.232,1.69,.22), OXIDE)
    box((-.175,1.687,-.176),(.175,1.72,.17), PATINA)
    box((-.318,.61,-.359),(.318,1.23,-.327), VENT)
    for u in (-.312,.312):
        box((u-.054,.56,-.447),(u+.054,1.29,-.34), CAST_COPPER)
        box((u-.031,.62,-.474),(u+.031,1.23,-.445), BRONZE)
        for y in (.66,1.14):
            box((u-.033,y,-.496),(u+.033,y+.055,-.468), RIVET)
    for y in (.56,1.22):
        box((-.30,y,-.446),(.30,y+.076,-.366), OXIDE)
    for u in (-.225,-.113,0,.113,.225):
        box((u-.027,.64,-.415),(u+.027,1.222,-.36), CAST_COPPER)
        box((u-.018,.67,-.436),(u+.018,1.185,-.411), BRONZE)
    for sign in (-1,1):
        a,b=sorted((sign*.397,sign*.472))
        box((a,.57,-.213),(b,1.316,.18), CAST_COPPER)
        box((a,1.16,-.24),(b,1.25,.214), BRONZE)
        box((a,.60,-.14),(b,1.03,.08), OXIDE)
        box((a,.72,-.047),(b,.965,.029), PATINA)
    box((-.14,1.718,-.035),(.14,1.75,.035), BRONZE)
    box((-.035,1.718,-.14),(.035,1.75,.14), BRONZE)


def stepped_rim(mesh, outer, inner, cut, bottom, top, tile, *, collision=False):
    cut = min(cut, (outer-inner)*.75)
    for side in (-1, 1):
        a, b = sorted((side*inner, side*outer))
        solid(mesh, (-outer+cut,bottom,a),(outer-cut,top,b),tile,collision=collision)
        solid(mesh, (a,bottom,-inner),(b,top,inner),tile,collision=collision)
        left, right = sorted((side*(outer-cut), side*outer))
        for wing in (-1, 1):
            z, Z = sorted((wing*inner,wing*(outer-cut)))
            solid(mesh, (left,bottom,z),(right,top,Z),tile,collision=collision)


def floor_sockets(mesh, sky):
    metal = SKY_IRON if sky else CAST_BLACK
    edge = SKY_LIP if sky else WARM_BRASS
    slab = BLUE_STONE if sky else FORGE_STONE
    solid(mesh, (-2.5,0,-2.5),(2.5,.19,2.5),metal)
    for x in range(-2,3):
        for z in range(-2,3):
            square(mesh,x,z,.485,.19,.25,slab)
    for face in range(4):
        oriented_box(mesh,0,0,face,(-2.45,.252,-2.32),(2.45,.281,-2.23),metal)
        for x0,x1 in [(-2.34,-1.10),(1.10,2.34)]:
            oriented_box(mesh,0,0,face,(x0,.28,-2.285),(x1,.311,-2.25),edge)
    bands = (1.65,1.35) if sky else (1.41,1.25)
    stepped_rim(mesh, bands[0], bands[1], .21, .251,.305, SKY_LIP if sky else DEEP_COPPER)


def cast_foot(mesh, x, z, sky):
    primary = SKY_IRON if sky else CAST_BLACK
    edge = SKY_LIP if sky else WARM_BRASS
    brass = OLD_GOLD if sky else BRONZE
    q = 2 if z > 0 else 0
    magnify = 1.13 if sky else 1.0
    def leg(lo, hi, tile):
        a,b,c=lo; A,B,C=hi
        oriented_box(mesh,x,z,q,(a*magnify,b,c*magnify),(A*magnify,B,C*magnify),tile)
    for lo,hi,tile in (
        ((-.34,.25,-.36),(.34,.40,.31),primary),
        ((-.31,.40,-.34),(.31,.53,.29),edge),
        ((-.26,.51,-.26),(.26,.94,.25),primary),
        ((-.21,.92,-.21),(.21,1.40,.21),primary),
        ((-.28,1.16,-.27),(.28,1.40,.27),brass),
        ((-.312,.63,-.34),(.312,.83,-.22),brass),
        ((-.285,.80,-.39),(.285,.92,-.23),edge),
        ((-.148,.60,-.404),(.148,.744,-.332),primary),
        ((-.094,.622,-.427),(.094,.674,-.394),DARK),
    ):
        leg(lo,hi,tile)
    for xloc in (-.196,.196):
        leg((xloc-.048,.734,-.389),(xloc+.048,.796,-.342),MINT_CUT if sky else DEEP_COPPER)
    for xloc in (-.227,0,.227):
        leg((xloc-.064,.271,-.424),(xloc+.064,.405,-.31),brass)
    if sky:
        leg((-.171,1.39,-.165),(.171,1.62,.165),SKY_IRON)


def chamber_wall(mesh, outer, thickness, corner, bottom, top, arch, tile):
    """Solid sides around an open well, with a real opening in the front."""
    for side in (-1,1):
        a,b=sorted((side*(outer-thickness),side*outer))
        solid(mesh,(a,bottom,-outer+corner),(b,top,outer-corner),tile,collision=True)
    solid(mesh,(-outer+corner,bottom,outer-thickness),(outer-corner,top,outer),tile,collision=True)
    for a,b in ((-outer+corner,-arch),(arch,outer-corner)):
        solid(mesh,(a,bottom,-outer),(b,top,-outer+thickness),tile,collision=True)


def cheek_relief(mesh, side, radius, bottom, sky):
    iron = INK_STONE if sky else CAST_BLACK
    bronze = OLD_GOLD if sky else WARM_BRASS
    light = MOON_METAL if sky else GOLD
    def part(lo, hi, tile):
        a,b,c = lo; A,B,C = hi
        oriented_box(mesh,0,0,side,(a,b+bottom,c-radius),(A,B+bottom,C-radius),tile)
    width = .82 if sky else .70
    part((-width,0,-.043),(width,.79,.001),iron)
    part((-width-.086,.785,-.068),(width+.086,.86,-.001),bronze)
    part((-width-.086,-.062,-.068),(width+.086,.008,-.001),bronze)
    for s in (-1,1):
        def mirrored(x,y,X,Y,tile,z=-.092):
            a,b=sorted((s*x,s*X))
            part((a,y,z),(b,Y,-.045),tile)
        mirrored(.264,.13,.64,.201,bronze)
        mirrored(.577,.17,.654,.638,bronze)
        mirrored(.355,.556,.62,.635,bronze)
        mirrored(.325,.37,.406,.577,bronze)
        mirrored(.30,.326,.5,.411,bronze)
        mirrored(.608,.096,.72,.197,light,z=-.116)
        mirrored(.606,.598,.72,.708,light,z=-.116)
    part((-.19,.16,-.088),(.19,.61,-.040),INK_STONE if sky else DEEP_COPPER)
    part((-.117,.12,-.116),(.117,.66,-.083),bronze)
    part((-.23,.28,-.116),(.23,.49,-.088),bronze)
    part((-.079,.262,-.147),(.079,.523,-.112),MINT_CUT if sky else GLAZE)
    part((-.136,.328,-.147),(.136,.456,-.112),MINT_CUT if sky else GLAZE)


def fire_opening(mesh, radius, bottom, top, width, sky):
    outer = SKY_LIP if sky else WARM_BRASS
    inner = OLD_GOLD if sky else DEEP_COPPER
    width = float(width)
    zz = -radius
    # Two stepped cast jambs seat the door on the front wall.
    for side in (-1,1):
        a,b = sorted((side*(width-.02),side*(width+.25)))
        solid(mesh,(a,bottom,zz-.10),(b,top,zz+.025),outer)
        a,b = sorted((side*(width+.10),side*(width+.33)))
        solid(mesh,(a,bottom+.12,zz-.166),(b,bottom+.38,zz-.08),inner)
    for y in (bottom-.09,top):
        solid(mesh,(-width-.27,y,zz-.12),(width+.27,y+.14,zz+.045),outer)
    solid(mesh,(-width-.10,top+.11,zz-.18),(width+.10,top+.24,zz+.04),inner)
    solid(mesh,(-width+.025,bottom+.03,zz+.092),(width-.025,top-.025,zz+.13),DARK_FLUE)
    mesh.group = 'fire'
    solid(mesh,(-width+.085,bottom+.15,zz+.077),(width-.085,top-.108,zz+.103),HOT_COPPER,True)
    for x,h in ((-.78,.32),(-.42,.54),(-.11,.42),(.26,.59),(.62,.35)):
        x *= width
        solid(mesh,(x-.055,bottom+.17,zz+.060),(x+.055,bottom+min(h,top-bottom-.1),zz+.077),EMBER,True)
    mesh.group = 'body'
    bar = MOON_METAL if sky else CAST_BLACK
    for x in (-.35,.0,.35):
        x *= width
        solid(mesh,(x-.028,bottom+.13,zz+.015),(x+.028,top-.082,zz+.07),bar)
    if sky:
        # Relief across the lintel, with forked eyebrows and a bronze raised brow.
        solid(mesh,(-.31,top+.238,zz-.168),(.31,top+.40,zz+.026),SKY_IRON)
        solid(mesh,(-.22,top+.277,zz-.214),(.22,top+.385,zz-.159),OLD_GOLD)
        solid(mesh,(-.108,top+.347,zz-.217),(.108,top+.473,zz-.177),MOON_METAL)
        for side in (-1,1):
            a,b=sorted((side*.27,side*.43))
            solid(mesh,(a,top+.16,zz-.209),(b,top+.31,zz-.138),MOON_METAL)


def control_ledge(mesh, sky):
    mesh.collision_boxes.append([[-.45,.25,-2.42],[.45,1.18,-1.72]])
    # The real controller is still centered in its original front cell.
    body = SKY_IRON if sky else CAST_BLACK
    brass = OLD_GOLD if sky else WARM_BRASS
    panel = .58 if sky else .50
    for lo,hi,tile in (
        ((-.645,.25,-2.47),(.645,.45,-1.79),body),
        ((-.55,.45,-2.40),(.55,.61,-1.75),SKY_LIP if sky else FORGE_STONE),
        ((-.43,.61,-2.35),(.43,1.03,-1.66),body),
        ((-panel,.99,-2.44),(panel,1.14,-1.60),brass),
        ((-panel+.09,1.14,-2.37),(panel-.09,1.20,-1.69),INK_STONE if sky else ASH),
        ((-.19,1.20,-2.27),(.19,1.231,-2.09),GLAZE if sky else PATINA),
        ((-.116,1.231,-2.218),(.116,1.264,-2.141),MINT_CUT if sky else JADE),
    ):
        solid(mesh,lo,hi,tile)
    for x in (-.38,.38):
        solid(mesh,(x-.043,1.198,-2.28),(x+.043,1.245,-2.20),MOON_METAL if sky else RIVET)


def spirit_socket(mesh, x, z, sky):
    side = -1 if z < 0 else 1
    block = SKY_IRON if sky else CAST_BLACK
    bond = SKY_LIP if sky else WARM_BRASS
    height = 1.60 if sky else 1.25
    for extent,y,Y,tile in (
        (.31,.25,.43,block),(.25,.43,.52,bond),(.19,.52,height-.20,block),
        (.245,height-.20,height-.11,bond),(.24,height-.11,height+.032,block),
        (.135,height+.032,height+.22,MINT_CUT if sky else JADE)
    ):
        square(mesh,x,z,extent,y,Y,tile)
    for dx in (-.185,.185):
        for dz in (-.185,.185):
            square(mesh,x+dx,z+dz,.035,height-.06,height+.29,bond)
    a,b=sorted((z+side*.186,z+side*.21))
    solid(mesh,(x-.051,.61,a),(x+.051,height-.22,b),bond)


def draw_ear(mesh, side, sky):
    dark = SKY_IRON if sky else CAST_BLACK
    edge = MOON_METAL if sky else WARM_BRASS
    gilt = OLD_GOLD if sky else BRONZE
    def ear(x,y,X,Y,z,Z,tile):
        lo,hi=sorted((side*x,side*X))
        solid(mesh,(lo,y,z),(hi,Y,Z),tile)
    if sky:
        # Tall open ear carrying a projecting metal jaw over the furnace.
        for args in (
            (1.99,3.24,2.95,3.46,-.31,.31,dark),
            (2.16,3.46,2.99,3.66,-.35,.35,gilt),
            (2.66,3.66,2.95,5.16,-.28,.28,dark),
            (2.77,3.76,3.04,5.04,-.258,.258,SKY_LIP),
            (1.96,4.16,2.25,4.65,-.31,.31,dark),
            (1.99,4.54,2.30,5.20,-.24,.24,dark),
            (2.00,5.15,2.97,5.40,-.32,.32,dark),
            (2.10,5.39,3.02,5.58,-.35,.35,gilt),
            (2.56,5.56,2.95,5.79,-.31,.31,SKY_LIP),
            (2.62,5.78,2.91,5.91,-.24,.24,edge),
            (2.20,5.51,2.74,5.63,-.236,.24,INK_STONE),
            (1.64,5.28,2.24,5.48,-.223,.223,gilt),
            (1.38,5.20,1.76,5.36,-.175,.175,edge),
            (1.32,5.07,1.54,5.25,-.158,.158,SKY_LIP),
            (1.34,5.07,1.54,5.13,-.139,.139,MINT_CUT),
        ):
            ear(*args)
        for z,Z in ((-.337,-.300),(.300,.337)):
            ear(2.62,3.69,2.73,5.15,z,Z,gilt)
            ear(2.13,5.33,2.97,5.42,z,Z,edge)
            ear(2.05,4.55,2.15,5.22,z,Z,gilt)
        for y,Y in ((3.73,3.82),(4.84,4.94),(5.07,5.16)):
            ear(2.69,y,2.991,Y,-.335,.335,gilt)
        ear(2.77,4.14,3.062,4.60,-.163,.163,gilt)
        ear(3.055,4.25,3.098,4.51,-.097,.097,MINT_CUT)
        ear(2.54,5.465,2.85,5.65,-.371,-.313,SKY_LIP)
        ear(2.64,5.498,2.76,5.62,-.404,-.368,edge)
    else:
        for args in (
            (1.63,2.43,2.38,2.63,-.29,.29,dark),
            (1.68,2.60,2.59,2.83,-.325,.325,gilt),
            (2.34,2.81,2.57,3.76,-.232,.232,dark),
            (2.38,2.94,2.69,3.60,-.214,.215,WARM_BEVEL),
            (1.72,3.03,1.93,3.61,-.245,.245,dark),
            (1.72,3.54,2.59,3.82,-.26,.26,dark),
            (1.86,3.81,2.69,4.02,-.283,.283,gilt),
            (2.40,3.94,2.61,4.13,-.244,.244,edge),
            (1.77,3.66,2.12,3.80,-.286,.286,gilt),
        ):
            ear(*args)
        for z,Z in ((-.274,-.231),(.231,.274)):
            ear(2.345,2.83,2.43,3.78,z,Z,edge)
            ear(1.90,3.84,2.61,3.94,z,Z,edge)
        ear(2.51,3.14,2.704,3.47,-.162,.162,DEEP_COPPER)
        ear(2.683,3.22,2.726,3.39,-.084,.084,PATINA)
        ear(2.38,3.55,2.68,3.63,-.264,.264,gilt)


def rim_claw(mesh, x, z, sky):
    if sky:
        tile,edge,metal=SKY_IRON,SKY_LIP,OLD_GOLD
        low=4.10
    else:
        tile,edge,metal=CAST_BLACK,WARM_BEVEL,WARM_BRASS
        low=3.28
    # A broken-out section at each chamfer takes the loading from its brace.
    steps = ((.34,0,.16,tile),(.29,.16,.28,edge),(.245,.27,.44,metal),(.196,.41,.49,tile))
    for r,y,Y,t in steps:
        square(mesh,x,z,r,low+y,low+Y,t)
    sx=-1 if x < 0 else 1
    sz=-1 if z < 0 else 1
    square(mesh,x-sx*.112,z-sz*.112,.128,low+.44,low+.59,edge)
    square(mesh,x-sx*.18,z-sz*.18,.084,low+.575,low+.648,MINT_CUT if sky else PATINA)


def well_contents(mesh, sky):
    radius = 1.35 if sky else 1.26
    floor = 2.075 if sky else 1.665
    solid(mesh,(-radius,floor,-radius),(radius,floor+.09,radius),DARK_FLUE)
    for x,z,seed in ((-.94,-.72,0),(-.52,.38,1),(.8,.63,2),(.47,-.83,3),(.16,-.20,4)):
        r = .16 + .038 * (seed % 3)
        square(mesh,x,z,r,floor+.085,floor+.16,REFRACTORY)
        square(mesh,x+.06,z-.056,r*.55,floor+.15,floor+.224,HOT_COPPER)
    mesh.group='fire'
    solid(mesh,(-radius+.09,floor+.091,-radius+.09),(radius-.09,floor+.124,radius-.09),FIRE,True)
    for x,z,h,v in ((-.77,-.61,1.25,0),(.18,-.65,1.51,1),(.74,-.18,1.63,2),(-.41,.36,1.87,3),(.42,.65,1.46,4)):
        if sky:
            h *= 1.09
        form = ((0,.235,0),(.51,.24,.028),(.76,.127,-.023),(1,.032,.095))
        perim=((-1,-1),(1,-1),(1,1),(-1,1))
        rings=[]
        for factor,size,lean in form:
            y = floor+.15+h*factor
            rings.append([(x+dx*size+lean,y,z+dz*size) for dx,dz in perim])
        for j,(lower,upper) in enumerate(zip(rings,rings[1:])):
            for i in range(4):
                k=(i+1)%4
                tile=EMBER if (i+v)%4 == 1 and j == 0 else FIRE
                mesh.quad([lower[i],upper[i],upper[k],lower[k]],tile,True)
        mesh.quad(list(reversed(rings[-1])),EMBER,True)
    mesh.group='body'
    # Metal supports alternate with open gaps above the crucible.
    width = 1.60 if sky else 1.45
    mid = 4.21 if sky else 3.44
    for side in (-1,1):
        z,Z=sorted((side*.76,side*.94))
        for x in (-1,1):
            a,b=sorted((x*(width-.40),x*(width+.16)))
            solid(mesh,(a,mid,z),(b,mid+.095,Z),MOON_METAL if sky else DEEP_COPPER)
            solid(mesh,(a,mid+.091,z+.032),(b,mid+.147,Z-.032),OLD_GOLD if sky else WARM_BRASS)


def build_body(m, sky):
    primary=SKY_IRON if sky else CAST_BLACK
    rim=SKY_LIP if sky else WARM_BEVEL
    border=OLD_GOLD if sky else WARM_BRASS
    lower=1.89 if sky else 1.61
    middle=2.05 if sky else 1.76
    inner=1.48 if sky else 1.33
    mouth=2.47 if sky else 1.96
    gate=.67 if sky else .56

    for x in (-1.50,1.50) if sky else (-1.27,1.27):
        for z in (-1.50,1.50) if sky else (-1.27,1.27):
            cast_foot(m,x,z,sky)
            m.collision_boxes.append([[x-.205,.25,z-.205],[x+.205,1.40,z+.205]])
    square(m,0,0,lower-.16,1.08 if sky else .99,1.63 if sky else 1.29,primary,collision=True)
    stepped_rim(m,lower,inner,.205,1.48 if sky else 1.26,1.64 if sky else 1.41,border)
    main_y = 1.64 if sky else 1.41
    crossing = 2.60 if sky else 2.33
    chamber_wall(m,lower,.33,.19,main_y,crossing,gate,primary)
    chamber_wall(m,middle,.41,.22,crossing,3.56 if sky else 2.95,gate,primary)
    solid(m,(-gate,crossing+.13,-middle),(gate,3.56 if sky else 2.95,-middle+.43),primary,collision=True)
    for s in (-1,1):
        for zside in (-1,1):
            x,z = s*(middle-.198),zside*(middle-.198)
            square(m,x,z,.137,main_y,3.56 if sky else 2.95,primary)
            square(m,x,z,.173,crossing-.252,crossing+.065,border)
            square(m,x,z,.161,crossing+.46,3.67 if sky else 3.03,rim)

    inner_lip = (
        (2.17,1.42,3.35,3.52,INK_STONE),
        (2.23,1.51,3.52,3.74,OLD_GOLD),
        (2.37,1.56,3.73,3.96,SKY_IRON),
        (2.47,1.68,3.96,4.16,SKY_LIP),
        (2.47,1.72,4.16,4.26,OLD_GOLD),
        (2.37,1.75,4.26,4.35,MOON_METAL),
    ) if sky else (
        (1.82,1.28,2.74,2.90,DEEP_COPPER),
        (1.875,1.34,2.90,3.06,WARM_BRASS),
        (1.96,1.40,3.06,3.27,CAST_BLACK),
        (1.96,1.45,3.27,3.39,WARM_BEVEL),
        (1.91,1.48,3.39,3.49,WARM_BRASS),
    )
    for outer,r,lo,hi,tile in inner_lip:
        stepped_rim(m,outer,r,.235 if sky else .145,lo,hi,tile,collision=True)
    # Deep visible liner, with exposed shoulder slots along each side.
    stepped_rim(m,1.473 if sky else 1.355,1.36 if sky else 1.23,.091,
                2.164 if sky else 1.78,3.44 if sky else 2.83,REFRACTORY)
    for face in (1,2,3):
        cheek_relief(m,face,lower,1.74 if sky else 1.49,sky)
    for side in (-1,1):
        u,U=sorted((side*(gate+.45),side*(gate+.77)))
        solid(m,(u,main_y+.18,-lower-.038),(U,main_y+.71,-lower+.014),rim)
        solid(m,(u+.055,main_y+.305,-lower-.077),(U-.055,main_y+.60,-lower-.039),INK_STONE)
        solid(m,(u+.099,main_y+.36,-lower-.095),(U-.093,main_y+.55,-lower-.073),MINT_CUT if sky else PATINA)
    fire_opening(m,lower,main_y+.055,crossing-.056,gate,sky)
    control_ledge(m,sky)
    for side in (-1,1):
        draw_ear(m,side,sky)
        for z in (-1,1):
            inboard=1.97 if sky else 1.52
            rim_claw(m,side*inboard,z*inboard,sky)

    # Riveted cast trim runs through the thick mouth.
    level = 3.97 if sky else 3.15
    for q in range(4):
        u = mouth - .27
        for step in (-3,-2,-1,0,1,2,3):
            x=step*(u/3.6)
            oriented_box(m,0,0,q,(x-.099,level+.032,-mouth-.016),(x+.099,level+.127,-mouth+.027),
                         MOON_METAL if sky else WARM_BRASS)
            if abs(step) % 2 == 1:
                oriented_box(m,0,0,q,(x-.053,level+.063,-mouth-.044),(x+.053,level+.101,-mouth-.017),
                             MINT_CUT if sky else DEEP_COPPER)
    well_contents(m,sky)


def side_feed(mesh, side, z, sky):
    tile = SKY_IRON if sky else CAST_BLACK
    coat = SKY_LIP if sky else WARM_BRASS
    body = 1.84 if sky else 1.57
    def feed(a,y,b,Y,d,t):
        x,X=sorted((side*a,side*b))
        solid(mesh,(x,y,z-d),(X,Y,z+d),t)
    feed(body,.87,2.94,1.19,.207,tile)
    feed(body,.96,2.86,1.27,.236,DEEP_COPPER if not sky else GLAZE)
    for x in (2.13,2.48,2.70):
        feed(x-.055,.86,x+.056,1.31,.253,coat)
    feed(2.27,1.27,2.61,1.33,.115,OLD_GOLD if sky else BRONZE)


def build_frame(mesh, sky, placements):
    floor_sockets(mesh, sky)
    for x, z in ((x, z) for x in (-2.081, 2.081) for z in (-2.081, 2.081)):
        spirit_socket(mesh, x, z, sky)
    for radius in range(3, 5 if sky else 4):
        deck(mesh, radius, [(x, z) for x, y, z, role in placements
                            if y == -1 and max(abs(x), abs(z)) == radius])
    for x, y, z, role in placements:
        if role == "fire_seat":
            corner_seat(mesh, x, z)
        elif role == "fire_box":
            bellows(mesh, x, z)
            side_feed(mesh, -1 if x < 0 else 1, z, sky)
        elif role == "star_column" and y == 0:
            ancient_brace(mesh, x, z)
    if sky:
        for direction in (1, 2, 3):
            lower_beam(mesh, direction)


def ancient_brace(mesh, x, z):
    mesh.collision_boxes.append([[x-.32,.25,z-.32],[x+.32,3.11,z+.32]])
    sx, sz = math.copysign(1, x), math.copysign(1, z)
    for radius,y,Y,tile in (
        (.476,.25,.48,INK_STONE),(.43,.48,.62,SKY_LIP),
        (.376,.62,1.07,SKY_IRON),(.421,.98,1.13,OLD_GOLD),
        (.322,1.12,2.78,SKY_IRON),(.364,2.62,2.83,SKY_LIP),
        (.43,2.76,2.98,OLD_GOLD),(.45,2.98,3.12,SKY_IRON),
    ):
        square(mesh,x,z,radius,y,Y,tile)
    for q in range(4):
        def part(lo,hi,tile):
            oriented_box(mesh,x,z,q,lo,hi,tile)
        part((-.225,1.21,-.365),(.225,2.60,-.32),GLAZE)
        part((-.151,1.29,-.39),(.151,2.55,-.364),INK_STONE)
        part((-.044,1.45,-.405),(.044,2.43,-.39),MINT_CUT)
        for height in (1.31,2.50):
            part((-.205,height,-.414),(.205,height+.092,-.36),OLD_GOLD)
    # Five intersecting cast steps carry the outer columns into the rim.
    for i,(d,y) in enumerate(((3.96,2.92),(3.55,3.24),(3.13,3.53),(2.72,3.78),(2.29,3.99))):
        xx,zz=sx*d,sz*d
        width=.365 - i*.019
        square(mesh,xx,zz,width,y-.26,y+.331,SKY_IRON)
        square(mesh,xx,zz,width+.052,y+.126,y+.284,OLD_GOLD)
        square(mesh,xx,zz,width-.045,y+.282,y+.391,SKY_LIP)
        square(mesh,xx-sx*.071,zz-sz*.071,width*.50,y+.386,y+.448,MOON_METAL)
        if i % 2 == 0:
            square(mesh,xx,zz,width*.28,y+.446,y+.493,MINT_CUT)


def lower_beam(mesh, direction):
    theta = math.pi*.5*direction
    for i in range(-3,4):
        x,z=round(i*math.cos(theta)-4*math.sin(theta)),round(-i*math.sin(theta)-4*math.cos(theta))
        # Four corner seats connect at y=1; solid side spans appear below the arms.
        def piece(lo,hi,tile):
            oriented_box(mesh,x,z,direction,lo,hi,tile)
        piece((-.5,1.13,-.19),(.5,1.40,.19),SKY_IRON)
        piece((-.5,1.365,-.23),(.5,1.471,.23),OLD_GOLD)
        piece((-.361,1.184,-.235),(.361,1.35,-.187),GLAZE)
        piece((-.475,1.15,-.237),(-.411,1.467,.237),SKY_LIP)
        if i == 0:
            piece((-.063,1.22,-.270),(.063,1.372,-.234),MINT_CUT)

def material_tile(material, name):
    base, wear, seam = EXPANDED_MATERIALS[name]
    pixels = bytearray()
    rng = Random(7304 + 71 * material)
    for y in range(16):
        for x in range(16):
            offset = rng.choice((-5,-3,-1,0,0,1,3,5))
            if (x * 3 + y * 5 + material) % 31 == 0:
                offset += 10
            if x <= 1 or y <= 1:
                offset += wear
            if x >= 14 or y >= 14:
                offset -= seam
            if material in (FORGE_STONE, METEOR, BLUE_STONE, INK_STONE, REFRACTORY, CAST_BLACK, SKY_IRON):
                offset += 4 if (x // 5 + y // 4) % 2 else 0
                if 2 < x < 14 and (y + x // 5) in (5,12):
                    offset -= 5
            elif material in (CAST_COPPER, METEOR_EDGE, SILVER, WARM_BRASS, WARM_BEVEL, SKY_LIP, MOON_METAL, OLD_GOLD):
                offset += 4 if y % 6 == 3 else 0
            elif material in (VENT,HOT_COPPER):
                offset += max(0, 15 - abs(x-8)*2 - abs(y-9)*3)
            pixels.extend(max(0,min(255,v+offset)) for v in base)
            pixels.append(255)
    return pixels



def build_expanded(rules, tier):
    """Use the same authored structure as the server when partitioning coarse collision."""
    sky = tier == "stellar"
    extension = rules["expansions"][tier]
    added = list(rules["expansions"]["condensed"]["parts"])
    if sky:
        added += extension["parts"]
    cells = [*rules["cells"], *added]
    occupied = {(c["x"], c["y"], c["z"]) for c in cells if c["role"] != "air"}
    placements = [(c["x"], c["y"], c["z"] - 2, c["role"]) for c in added]
    mesh = Mesh()
    build_frame(mesh, sky, placements)
    build_body(mesh, sky)
    edge = extension["radius"] + .5
    mesh.collision_boxes.append([[-edge, 0, -edge], [edge, .25, edge]])
    bounds = [[min(point[i] for face in mesh.faces for point in face["p"]) for i in range(3)],
              [max(point[i] for face in mesh.faces for point in face["p"]) for i in range(3)]]
    if bounds[0] != [-edge, 0, -edge] or bounds[1][0] != edge or bounds[1][2] != edge:
        raise ValueError(f"Unexpected dimensions for {tier} forging array")
    if bounds[1][1] > extension["top"] + 2 or len(mesh.faces) > 10000:
        raise ValueError(f"Forging array {tier} exceeds the height or face budget")
    return {"version": 1, "texture": "yuanxian:textures/block/forging_array_expanded.png",
            "atlas_grid": 8, "display_y": 4.86 if sky else 3.85, "bounds": bounds,
            "collision_boxes": partition_collision(mesh.collision_boxes, occupied), "faces": mesh.faces}


def partition_collision(boxes, occupied):
    """Only actual components carry collision. Ornament overhangs and the open throat stay clear."""
    offset = (.5, -1, 2.5)
    slices = set()
    for lower, upper in boxes:
        lo = [round(value + shift, 5) for value, shift in zip(lower, offset)]
        hi = [round(value + shift, 5) for value, shift in zip(upper, offset)]
        ranges = [range(math.floor(a), math.ceil(b)) for a, b in zip(lo, hi)]
        for cell in itertools.product(*ranges):
            if cell not in occupied:
                continue
            start = tuple(round(max(a, position) - shift, 5)
                          for a, position, shift in zip(lo, cell, offset))
            end = tuple(round(min(b, position + 1) - shift, 5)
                        for b, position, shift in zip(hi, cell, offset))
            if all(a < b for a, b in zip(start, end)):
                slices.add((start, end))
    return sorted(slices)
