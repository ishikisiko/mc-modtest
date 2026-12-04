"""工位器具的像素图。统一视角的金属、木、瓷与晶石可直接由模型重绘。"""
from math import ceil, cos, floor, pi, sin, sqrt
from typing import NamedTuple


class Material(NamedTuple):
    rgb: tuple[int, int, int]
    shine: float = .1
    grain: float = .04
    glow: float = 0


def material(color, shine=.1, grain=.04, glow=0):
    return Material(tuple(bytes.fromhex(color)), shine, grain, glow)


IRON = material('565c64', .28)
STEEL = material('819097', .38)
SILVER = material('b5c5c4', .37)
BLACK = material('34333a', .18, .05)
COPPER = material('b66b45', .32, .08)
BRONZE = material('927047', .31, .09)
BRASS = material('d3a164', .36, .06)
WOOD = material('885e41', .05, .1)
WALNUT = material('5e403a', .12, .08)
LEATHER = material('97563b', .08, .12)
JADE = material('4b877f', .42, .08)
PALE_JADE = material('82bdb0', .32)
PORCELAIN = material('bac4af', .31, .07)
IVORY = material('ead9ac', .03, .04)
PAPER = material('d7bd88', .03, .06)
FIRE = material('e98d43', .12, .03, .46)
EMBER = material('b64632', .07, .1, .25)
HOT = material('f6bd60', .1, .02, .6)
INK = material('987a56', .02)
LACQUER = material('963e35', .19, .09)


def dot(a, b):
    return sum(x * y for x, y in zip(a, b))


def subtract(a, b):
    return tuple(x - y for x, y in zip(a, b))


def cross(a, b):
    x, y, z = a
    X, Y, Z = b
    return y*Z-z*Y, z*X-x*Z, x*Y-y*X


def unit(v):
    length = sqrt(dot(v, v))
    return tuple(x / length for x in v)


def mix(a, b, amount):
    return tuple(x + (y - x) * amount for x, y in zip(a, b))


class Mesh:
    def __init__(self):
        self.faces = []

    def face(self, vertices, surface):
        for i in range(1, len(vertices) - 1):
            triangle = vertices[0], vertices[i], vertices[i+1]
            normal = cross(subtract(triangle[1], triangle[0]), subtract(triangle[2], triangle[0]))
            if dot(normal, normal) > 1e-8:
                self.faces.append((triangle, unit(normal), surface))

    def skin(self, rings, surface, cap=True):
        for a, b in zip(rings, rings[1:]):
            for i in range(len(a)):
                j = (i+1) % len(a)
                self.face((a[i], a[j], b[j], b[i]), surface)
        if cap:
            self.face(rings[0][::-1], surface)
            self.face(rings[-1], surface)

    def turn(self, origin, profile, surface, sides=16, axis=(0, 0, 1), cap=True, teeth=False):
        direction = unit(axis)
        side = unit(cross((0, 1, 0) if abs(direction[1]) < .95 else (1, 0, 0), direction))
        up = cross(direction, side)
        rings = []
        for z, radius in profile:
            ring = []
            for i in range(sides):
                angle = 2*pi*i/sides
                r = radius * (.81 if teeth and radius > .6 and i % 4 in (0, 3) else 1)
                ring.append(tuple(o + z*v + r*(cos(angle)*u + sin(angle)*w)
                                  for o, v, u, w in zip(origin, direction, side, up)))
            rings.append(ring)
        self.skin(rings, surface, cap)

    def box(self, x, y, z, w, d, h, surface, bevel=.045, rotate=0):
        edge = min(bevel, w/3, d/3, h/3)
        rings = []
        for height, inset in ((0, edge), (edge, 0), (h-edge, 0), (h, edge)):
            left, right, front, back = -w/2+inset, w/2-inset, -d/2+inset, d/2-inset
            pts = ((left+edge, front), (right-edge, front), (right, front+edge),
                   (right, back-edge), (right-edge, back), (left+edge, back),
                   (left, back-edge), (left, front+edge))
            rings.append([(x+cos(rotate)*u-sin(rotate)*v, y+sin(rotate)*u+cos(rotate)*v, z+height)
                          for u, v in pts])
        self.skin(rings, surface)

    def rod(self, start, end, radius, surface, sides=10, end_radius=None):
        axis = subtract(end, start)
        length = sqrt(dot(axis, axis))
        r2 = radius if end_radius is None else end_radius
        rim = min(radius, r2, length)*.22
        self.turn(start, [(0, radius*.84), (rim, radius), (length-rim, r2), (length, r2*.84)],
                  surface, sides, axis)

    def gem(self, x, y, z, width, height, surface):
        self.turn((x,y,z), [(0,0), (height*.37,width*.44), (height*.63,width*.47),
                           (height*.87,width*.26), (height,0)], surface, sides=6, cap=False)


LIGHT = unit((-.6, -.55, 1))


def pixel_render(raster, mesh, size=64, occupancy=.89, view=(4.8, -8, 5.5)):
    """正交投影按像素采样。轮廓和材质高光共用同一深度缓冲。"""
    camera = unit(view)
    right = unit((-camera[1], camera[0], 0))
    up = cross(camera, right)
    half = unit(tuple(a+b for a,b in zip(LIGHT, camera)))

    def project(v):
        return dot(v, right), -dot(v, up), dot(v, camera)

    projected = [([project(v) for v in vertices], normal, surface)
                 for vertices, normal, surface in mesh.faces if dot(normal, camera) > .0001]
    points = [p for vertices, _, _ in projected for p in vertices]
    left, right = min(p[0] for p in points), max(p[0] for p in points)
    top, bottom = min(p[1] for p in points), max(p[1] for p in points)
    scale = size*occupancy/max(right-left, bottom-top)
    cx, cy = (left+right)/2, (top+bottom)/2
    colors = [[None]*size for _ in range(size)]
    depth = [[float('-inf')]*size for _ in range(size)]
    for vertices, normal, surface in projected:
        (x0,y0,z0), (x1,y1,z1), (x2,y2,z2) = [
            ((x-cx)*scale+size/2, (y-cy)*scale+size/2, z) for x,y,z in vertices]
        divisor = (y1-y2)*(x0-x2)+(x2-x1)*(y0-y2)
        if abs(divisor) < 1e-7:
            continue
        diffuse = max(0, dot(normal, LIGHT))
        specular = surface.shine * max(0, dot(normal, half))**9
        lit = .57 + .49*diffuse + surface.glow
        for y in range(max(0, floor(min(y0,y1,y2))), min(size, ceil(max(y0,y1,y2)))):
            for x in range(max(0, floor(min(x0,x1,x2))), min(size, ceil(max(x0,x1,x2)))):
                u = ((y1-y2)*(x+.5-x2)+(x2-x1)*(y+.5-y2))/divisor
                v = ((y2-y0)*(x+.5-x2)+(x0-x2)*(y+.5-y2))/divisor
                w = 1-u-v
                if min(u,v,w) < -1e-7:
                    continue
                distance = u*z0+v*z1+w*z2
                if depth[y][x] >= distance:
                    continue
                depth[y][x] = distance
                seed = ((x//2*2891336453) ^ (y//2*1181783497) ^ (x*2246822519+y*3266489917)) & 255
                shade = lit + surface.grain*(seed/127.5-1) - .10*max(0, (y-size*.45)/size)
                col = [max(0,min(255,int(round((c*shade + specular*188)/3)*3))) for c in surface.rgb]
                colors[y][x] = tuple(col)
    image = raster(size,size)
    for y, row in enumerate(colors):
        for x, color in enumerate(row):
            if color is not None:
                image.point((x,y),color)
            elif any(0 <= a < size and 0 <= b < size and colors[b][a] is not None
                     for a,b in ((x-1,y),(x+1,y),(x,y-1),(x,y+1))):
                image.point((x,y),(42,34,33,235))
    return image


def ember_bed(m, z=.0):
    m.box(0,0,z,1.62,1.20,.21,IRON)
    m.box(0,-.597,z+.053,.86,.12,.11,BLACK)
    for i in range(4):
        m.box((i-1.5)*.17,-.666,z+.074,.15,.04,.061,FIRE if i%2 else EMBER,bevel=.01)


def feet(m, height, radius, surface, ends=3):
    for i in range(ends):
        a = 2*pi*i/ends+pi/6
        x,y=cos(a),sin(a)
        m.rod((x*radius,y*radius,height),(x*(radius+.14),y*(radius+.14),height-.21),
              .127,surface,8,.1)
        m.box(x*(radius+.14),y*(radius+.14),height-.26,.24,.22,.09,surface)


def furnace(m):
    ember_bed(m)
    feet(m,.48,.53,BRONZE)
    m.turn((0,0,0),[(.44,.35),(.5,.49),(.64,.66),(.88,.73),(1.03,.60),
                    (1.10,.54),(1.14,.63),(1.20,.64)],BRONZE)
    m.turn((0,0,0),[(.68,.677),(.724,.718),(.80,.736),(.84,.733)],COPPER,cap=False)
    m.turn((0,0,0),[(1.2,.64),(1.24,.61),(1.29,.51),(1.37,.36),(1.41,.18)],JADE)
    m.turn((0,0,0),[(1.39,.19),(1.42,.19),(1.44,.11),(1.51,.13),(1.55,.08)],BRASS)
    for sign in (-1,1):
        m.rod((sign*.58,0,.86),(sign*.86,0,.83),.084,BRASS)
        m.rod((sign*.86,0,.83),(sign*.79,0,1.06),.095,BRONZE)
        m.rod((sign*.79,0,1.06),(sign*.52,0,1.04),.083,BRASS)
    for i in range(8):
        a = 2*pi*i/8
        m.rod((cos(a)*.72,sin(a)*.72,.85),(cos(a)*.74,sin(a)*.74,.85),.041,BRASS)


def pot(m):
    shell = [(.08,.47),(.13,.54),(.28,.66),(.46,.75),(.58,.79),
             (.625,.78),(.625,.69),(.57,.68),(.3,.53),(.18,.4)]
    m.turn((0,0,0),shell,IRON,sides=20)
    m.turn((0,0,0),[(.49,.648),(.52,.670)],material('b47949',.12,.19),sides=20)
    m.turn((0,0,0),[(.548,.748),(.58,.791),(.627,.781)],SILVER,sides=20,cap=False)
    for sign in (-1,1):
        m.box(sign*.77,0,.41,.38,.27,.145,BLACK)
        m.box(sign*.90,0,.48,.20,.295,.10,WALNUT)
    for x,y,w in ((-.31,-.10,.07),(.19,-.27,.07),(.33,.2,.06),(.07,-.28,.07),(-.30,.23,.055)):
        m.box(x,y,.52,w,w,.015,HOT if x>0 else JADE,bevel=.005)
    m.rod((-.27,-.19,.55),(.80,.37,1.12),.066,WOOD,9)
    m.turn((-.26,-.19,.48),[(0,.11),(.043,.16),(.07,.18)],WOOD,12)
    m.rod((.54,.24,1.0),(.82,.38,1.13),.09,WALNUT,8)


def retort(m):
    ember_bed(m)
    m.turn((-.12,0,0),[(.215,.56),(.235,.6),(.28,.58)],COPPER)
    m.turn((-.12,0,0),[(.28,.40),(.34,.52),(.53,.57),(.74,.45),(.87,.24),
                      (1.02,.157),(1.34,.15),(1.44,.19)],PORCELAIN,sides=20)
    m.turn((-.12,0,0),[(.48,.553),(.51,.571),(.56,.564),(.59,.55)],JADE,sides=20,cap=False)
    m.turn((-.12,0,0),[(1.30,.17),(1.32,.20),(1.45,.20),(1.49,.16)],BRASS)
    m.rod((.04,0,1.19),(.42,0,1.21),.095,COPPER)
    m.rod((.42,0,1.21),(.58,.01,1.09),.096,BRONZE)
    m.rod((.58,.01,1.09),(.84,.035,1.09),.086,COPPER)
    m.rod((.75,.027,1.09),(.87,.033,1.09),.108,BRASS)


def crucible(m):
    m.turn((0,0,0),[(.03,.51),(.08,.55),(.16,.53),(.20,.449)],IRON)
    m.turn((0,0,0),[(.13,.38),(.25,.42),(.71,.60),(.78,.64),(.84,.63),
                    (.84,.51),(.77,.48),(.54,.393),(.22,.32)],BLACK,sides=18)
    m.turn((0,0,0),[(.63,.553),(.69,.616),(.75,.636),(.80,.63)],COPPER,sides=18,cap=False)
    m.turn((0,0,0),[(.708,.474),(.724,.486)],EMBER,sides=18)
    m.turn((-.04,-.04,0),[(.725,.39),(.73,.39)],FIRE,sides=13)
    m.turn((.05,-.03,0),[(.734,.25),(.74,.25)],HOT,sides=9)
    for sign in (-1,1):
        m.box(sign*.59,0,.63,.27,.20,.11,IRON)
        m.box(sign*.685,0,.65,.13,.19,.1,BRONZE)


def drill(m):
    m.box(0,0,1.34,1.16,.89,.21,IRON)
    m.box(0,0,1.38,.89,.73,.19,STEEL)
    m.turn((0,0,0),[(1.11,.29),(1.14,.38),(1.3,.39),(1.34,.35)],BRASS,sides=10)
    m.turn((0,0,0),[(0,0),(.20,.14),(.57,.235),(.93,.322),(1.17,.35)],STEEL,sides=12)
    for turn in range(2):
        for i in range(16):
            t = i/16
            a = 2*pi*t+turn*1.7
            z = .2+.42*turn+t*.43
            radius = .095+z*.23
            # 单条连续的钻刃从钻尖上卷到套筒。
            points=[]
            for angle, length, height in ((a,radius,z),(a+.44,radius+.036,z+.029),
                                          (a+.44,radius+.118,z+.074),(a,radius+.122,z+.048)):
                points.append((cos(angle)*length,sin(angle)*length,height))
            m.face(tuple(points),SILVER)
            m.face(tuple(points[::-1]),SILVER)
    for x in (-.39,.39):
        m.rod((x,-.28,1.54),(x,-.28,1.60),.073,BRONZE,8)


def condenser(m):
    m.box(0,0,.015,1.27,.83,.17,IRON)
    m.box(0,0,.18,1.06,.68,.09,COPPER)
    m.turn((0,0,.26),[(0,.29),(.08,.31),(.12,.19)],BRONZE,sides=8)
    for x in (-.48,.48):
        m.box(x,0,.23,.12,.21,.98,BRONZE)
        m.box(x,-.005,.29,.083,.147,.88,COPPER)
        for z in (.27,1.08):
            m.box(x,0,z,.18,.24,.072,BRASS)
    m.gem(0,0,.31,.73,.83,material('4f939b',.55,.09,.095))
    m.box(0,0,1.18,1.23,.68,.135,STEEL)
    m.box(0,0,1.30,1.03,.52,.08,IRON)
    m.turn((0,0,1.38),[(0,.14),(.10,.10)],BRASS,sides=8)
    m.gem(0,0,1.49,.14,.114,PALE_JADE)


def hammer(m):
    start, neck, top = (-.59,-.12,.06), (.40,.08,1.03), (.46,.095,1.09)
    m.rod(start,neck,.103,WOOD,8,.082)
    m.rod(start,mix(start,neck,.31),.118,WALNUT,9,.108)
    for i in range(5):
        m.rod(mix(start,neck,.056*i),mix(start,neck,.056*i+.015),.12,LEATHER,9)
    m.rod(mix(start,neck,.84),top,.124,BRASS,9,.11)
    axis=unit((1,.23,-.45))
    origin=tuple(x-.55*u for x,u in zip(top,axis))
    m.turn(origin,[(0,.20),(.06,.24),(.18,.24),(.23,.215),(.67,.218),(.83,.192),
                   (.98,.15),(1.11,.119)],STEEL,8,axis)
    m.turn(origin,[(.028,.221),(.046,.244),(.126,.244)],SILVER,8,axis,cap=False)
    m.turn(origin,[(.56,.224),(.59,.246),(.70,.242),(.73,.215)],IRON,8,axis,cap=False)


def anvil(m):
    m.box(0,0,.02,1.35,.82,.19,IRON,bevel=.083)
    m.box(0,0,.19,.93,.62,.11,STEEL)
    m.box(0,0,.27,.65,.50,.34,IRON,bevel=.08)
    m.box(.14,0,.54,1.07,.68,.22,IRON)
    m.box(.22,0,.725,.96,.69,.058,SILVER,bevel=.018)
    m.turn((-.31,0,.69),[(0,.32),(.23,.269),(.43,.158),(.64,.027)],
           STEEL,8,(-1,0,-.05))
    m.box(.36,0,.78,.17,.17,.007,BLACK,bevel=.002)
    m.box(-.08,-.34,.63,.17,.027,.044,BRONZE,bevel=.008)


def bellows(m):
    angle = .20
    for z, width in ((.03,1.46),(.51,1.38)):
        m.box(-.08,0,z,width,.88,.09,WALNUT,bevel=.035,rotate=angle)
        m.box(-.68,-.12,z,.43,.29,.10,WOOD,rotate=angle)
    for i in range(6):
        w=.79+.10*(i%2)
        m.box(-.02,0,.11+i*.071,1.19,w,.066,LEATHER if i%2 else WALNUT,
              bevel=.024,rotate=angle)
    m.turn((.48,.12,.32),[(0,.23),(.19,.218),(.57,.073),(.67,.057)],STEEL,9,(1,.20,-.24))
    m.rod((.63,.15,.29),(.76,.175,.257),.163,BRASS,9,.125)
    m.box(-.36,-.12,.60,.45,.46,.026,LEATHER,rotate=angle)


def clamp(m):
    m.box(0,0,.04,1.58,.82,.16,WALNUT)
    m.box(0,0,.19,1.37,.62,.14,IRON)
    for x in (-.39,.38):
        m.box(x,0,.32,.31,.46,.37,STEEL)
        m.box(x,0,.68,.26,.49,.064,SILVER,bevel=.016)
        for y in (-.16,-.055,.055,.16):
            m.box((-.22 if x<0 else .22),y,.65,.053,.055,.067,IRON,bevel=.008)
    m.rod((-.66,-.05,.412),(1.02,-.05,.412),.066,BRONZE)
    for k in range(6):
        x=.39+k*.074
        m.rod((x,-.05,.412),(x+.033,-.05,.412),.083,BRASS,8)
    m.rod((.90,-.35,.30),(1.02,.20,.54),.052,STEEL,8)
    for x,y,z in ((.90,-.35,.30),(1.02,.20,.54)):
        m.turn((x,y,z-.043),[(0,.041),(.046,.069),(.085,.044)],BRASS,8)


def coil(m):
    m.box(0,0,.025,.91,.87,.18,IRON)
    m.turn((0,0,0),[(.20,.27),(.24,.31),(.29,.3)],BRASS,sides=12)
    m.turn((0,0,0),[(.22,.168),(.31,.21),(1.07,.21),(1.29,.15)],JADE,sides=12)
    last = None
    for i in range(73):
        a=2*pi*i/18
        position=cos(a)*.38,sin(a)*.38,.29+1.04*i/72
        if last:
            m.rod(last,position,.076,COPPER if i%18 < 13 else BRASS,6)
        last=position
    m.rod((.38,0,.29),(.60,-.15,.14),.082,COPPER,8)
    m.rod((.38,0,1.33),(.56,.03,1.32),.078,COPPER,8)
    m.turn((0,0,0),[(1.26,.15),(1.32,.215),(1.41,.176)],BRONZE,sides=12)
    m.gem(0,0,1.40,.25,.18,PALE_JADE)


def spool(m):
    origin=(.05,0,0)
    m.turn(origin,[(0,.43),(.066,.45),(.123,.40),(.155,.29),(.833,.29),
                   (.878,.40),(.955,.443),(1.02,.403)],WALNUT,sides=16)
    for i in range(15):
        z=.146+i*.045
        m.turn(origin,[(z,.29),(z+.015,.365),(z+.046,.348)],IVORY if i%6 in (0,1) else PAPER,
               sides=16,cap=False)
    m.turn(origin,[(.968,.40),(1.00,.427),(1.02,.38),(1.03,.105),(1.03,.077),
                   (.966,.08)],WOOD,sides=16,cap=False)
    m.turn(origin,[(.906,.12),(.95,.119)],BLACK,sides=16)
    points=((.405,-.068,.28),(.57,-.28,.19),(.63,-.51,.07),(.80,-.54,.025),(.88,-.27,.028))
    for a,b in zip(points, points[1:]):
        m.rod(a,b,.025,PAPER,7)


def shuttle(m):
    # 两条木轨保留可穿线的开口。
    for y in (-.185,.185):
        m.box(0,y,.11,1.53,.145,.142,WOOD,bevel=.045,rotate=.06)
        m.rod((-.74,y,.17),(-.99,-.025,.19),.09,WALNUT,8,.043)
        m.rod((.74,y,.17),(.99,.035,.19),.09,WALNUT,8,.043)
    m.rod((-.55,0,.18),(.56,0,.18),.058,BRASS)
    m.turn((-.38,0,.18),[(0,.097),(.048,.144),(.56,.143),(.61,.10)],IVORY,12,(1,0,0))
    for i in range(9):
        t=.055+i*.058
        m.turn((-.38,0,.18),[(t,.124),(t+.025,.157),(t+.047,.14)],PAPER,12,(1,0,0),cap=False)
    for a,b in zip(((.10,-.084,.27),(.47,-.21,.21),(.58,-.44,.085),(.81,-.45,.021)),
                   ((.47,-.21,.21),(.58,-.44,.085),(.81,-.45,.021),(.99,-.30,.018))):
        m.rod(a,b,.028,LEATHER,7)


def seal(m):
    m.box(0,0,.04,.91,.79,.18,LACQUER)
    m.box(0,0,.18,.93,.81,.066,BRASS,bevel=.018)
    m.box(0,0,.245,.83,.73,.12,WALNUT)
    m.turn((0,0,0),[(.34,.27),(.42,.26),(.54,.17),(.69,.16),(.76,.29),(.86,.25),
                     (.95,.15),(1.005,.063)],JADE,sides=10)
    m.turn((0,0,0),[(.46,.226),(.48,.241),(.52,.214)],BRONZE,sides=10,cap=False)
    m.box(0,-.399,.093,.31,.013,.04,FIRE,bevel=.004)


def book(m):
    m.box(-.42,0,.034,.87,1.18,.12,WALNUT,rotate=-.04)
    m.box(.42,0,.034,.87,1.18,.12,WALNUT,rotate=.04)
    for side in (-1,1):
        outer = side*.83
        inner = side*.04
        x0,x1=sorted((outer,inner))
        za = .30 if side<0 else .17
        zb = .17 if side<0 else .30
        top=((x0,-.514,za),(x1,-.514,zb),(x1,.514,zb),(x0,.514,za))
        bottom=tuple((x,y,.146) for x,y,_ in top)
        m.skin((bottom,top), PAPER, cap=False)
        m.face(top,IVORY)
        for i, y in enumerate((-.34,-.206,-.075,.056,.187,.318)):
            lo,hi=sorted((side*.185,side*(.59 if i%3==0 else .70)))
            z0=za+(zb-za)*(lo-x0)/(x1-x0)+.004
            z1=za+(zb-za)*(hi-x0)/(x1-x0)+.004
            m.face(((lo,y,z0),(hi,y,z1),(hi,y+.025,z1),(lo,y+.025,z0)),INK)
        m.box(side*.79,-.51,.15,.11,.099,.039,BRASS)
    m.rod((0,-.587,.146),(0,.585,.146),.082,LEATHER,8)
    m.rod((.125,-.47,.205),(.183,-.689,.069),.038,LACQUER,7)


def gear(m):
    m.turn((0,0,0),[(.045,.84),(.095,.92),(.255,.92),(.29,.83),(.30,.39),(.275,.317),
                    (.097,.317),(.045,.38),(.045,.84)],BRONZE,sides=40,cap=False,teeth=True)
    m.turn((0,0,0),[(.274,.48),(.296,.51),(.357,.46),(.362,.35),(.317,.316),
                    (.274,.317),(.274,.48)],BRASS,sides=16,cap=False)
    for i in range(5):
        a=i*2*pi/5
        x,y=cos(a)*.626,sin(a)*.626
        m.turn((x,y,0),[(.295,.064),(.327,.067),(.334,.05)],STEEL,sides=6)


PARTS = {
    'fire': furnace, 'pot': pot, 'retort': retort, 'crucible': crucible,
    'drill': drill, 'condenser': condenser, 'hammer': hammer, 'anvil': anvil,
    'bellows': bellows, 'clamp': clamp, 'coil': coil, 'spool': spool,
    'shuttle': shuttle, 'seal': seal, 'book': book, 'gear': gear,
}


def equipment(raster, name):
    model = Mesh()
    PARTS[name](model)
    if name in ('book', 'gear'):
        return pixel_render(raster, model, occupancy=.88, view=(3.7, -6.5, 9))
    return pixel_render(raster, model)
