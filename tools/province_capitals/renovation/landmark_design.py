"""镇谷古剑与镇岳玄璧的雕面、造型和材质。几何与纹理共用局部坐标。"""
import math

import numpy as np
from PIL import Image

SIZE = 64
MATERIALS = {
    'redrock': ('a66c4b', 'strata'), 'ochre': ('ad8058', 'strata'),
    'slate': ('4f6061', 'stone'), 'slate2': ('677471', 'stone'),
    'edge': ('86938b', 'stone'), 'limestone': ('b8baaa', 'stone'),
    'rock': ('77857b', 'strata'), 'moss': ('788660', 'strata'),
    'iron': ('3e5056', 'metal'), 'bronze': ('786747', 'cast'),
    'metal': ('535e52', 'cast'), 'patina': ('4c6c60', 'cast'),
    'gold': ('b09b69', 'metal'), 'cord': ('70453a', 'cord'),
    'jade': ('739d83', 'jade'), 'jade4': ('427566', 'jade'),
    'bark2': ('6d5840', 'strata'), 'leaf2': ('5f7d58', 'stone'),
    'leaf3': ('3d5d48', 'stone'),
}


def material_tile(name, variant):
    color, family = MATERIALS[name]
    base = np.array(list(bytes.fromhex(color)), float)
    rng = np.random.default_rng(2103 + variant)
    v, u = np.mgrid[:SIZE, :SIZE] / SIZE
    grain = rng.normal(0, .032, u.shape)
    grain += np.sin(u * 20 + v * 12 + variant) * .023 + np.sin(v * 27 - u * 14) * .013
    if family == 'strata':
        grain += .038 * np.sin(v * 26 + np.sin(u * 9 + variant)) + .032 * np.cos(v * 10 + u * 2)
    elif family == 'cast':
        stain = np.sin(u*9+variant) + np.cos(v*11-u*8) + np.sin((u+v)*22)*.28
        grain += .055 * stain
        base = base + np.maximum(stain - .35, 0)[..., None] * np.array([-6, 3, 6])
    elif family == 'metal':
        grain += .065 * np.sin(v*3.8 + .3*np.cos(u*3)) + .028*np.sin(u*61+v*.7)
    elif family == 'cord':
        grain += .082 * np.sin((v+u*.4)*99) + .026*np.cos(u*118)
    elif family == 'jade':
        grain += .12 * np.sin(u * 5 - v * 8 + np.sin(v * 9))
    if family == 'stone':
        edge = np.minimum(np.minimum(v, 1-v), np.minimum(u, 1-u))
        grain -= .12 * (edge < .023)
    return Image.fromarray(np.uint8(np.clip(base * (1+grain[..., None]), 0, 255)))


def nearest_stroke(x, y, points):
    result = np.full(np.broadcast_shapes(x.shape, y.shape), 1e8)
    for a, b in zip(points, points[1:]):
        dx, dy = b[0]-a[0], b[1]-a[1]
        along = np.clip(((x-a[0])*dx+(y-a[1])*dy)/(dx*dx+dy*dy), 0, 1)
        result = np.minimum(result, (x-a[0]-along*dx)**2+(y-a[1]-along*dy)**2)
    return np.sqrt(result)


def sword_hilt(x,y,z=None):
    # 剑格上缘翻起，铜脊沿整件铸件延伸，正面包住剑根。
    q=np.abs(x-2.47)
    arc=np.interp(q,[0,4,8,11,13.9],[41.55,41.20,41.65,43.37,45.39])
    height=np.interp(q,[0,3,6,9,11.3,13.9],[3.25,2.76,2.21,1.64,1.29,.74])
    rel=(y-arc)/height
    guard=(q<=13.9)&(np.abs(rel)<=1)
    pivot=np.sqrt(((x-2.47)/2.90)**2+((y-41.33)/3.22)**2)
    grip_x = 2.50+(y-42)*.20
    grip_w = np.interp(y,[42,45,49,52],[1.68,1.58,1.34,1.52])
    grip = (y>=42)&(y<52.3)&(np.abs(x-grip_x)<grip_w)
    rr=np.sqrt(((x-4.57)/2.67)**2+((y-53.81)/2.69)**2)
    outer=(rr<=1.03)&(rr>=.48)
    if z is not None:
        across=(z-.52)
        guard_depth=np.interp(q,[0,3,7,11,13.9],[2.21,2.43,1.9,1.25,.60])
        guard = guard & (np.abs(across)<guard_depth*np.sqrt(np.clip(1-.80*rel**2,0,1)))
        ring_depth=1.38*np.sqrt(np.clip(1-((rr-.76)/.30)**2,.16,1))
        gem = (pivot<.64)&(np.abs(across)<=3.66-.87*pivot)
        return gem|guard|((pivot<1)&(np.abs(across)<=3.15*np.sqrt(np.clip(1-.75*pivot,0,1))))|            (grip&(np.hypot((x-grip_x)/grip_w,across/1.66)<=1))|(outer&(np.abs(across)<ring_depth))
    shape = np.broadcast_shapes(x.shape,y.shape)
    patina=np.sin(x*.58+y*.82)+.45*np.cos(x*2.7-y*1.5)+.41*np.sin(x*5.8+y*3.1)
    copper=np.array([126.,105.,70.])+patina[...,None]*np.array([7,8,6])
    old=np.clip((patina-.37)*.53,0,.61)*(np.clip(rel+.26,0,1))
    rgb=copper*(1-old[...,None])+old[...,None]*np.array([61,91,78])
    trim = np.exp(-((rel+.61)/.095)**2)+.42*np.exp(-((rel-.62)/.09)**2)
    rgb+=trim[...,None]*np.array([31,27,17])
    cut=np.abs(y-(arc-.15+.44*np.sin(q*1.02)))
    rgb-=((q>3.35)&(q<12.35)&(cut<.075))[...,None]*np.array([31,27,16])
    medallion=(pivot<.59)
    jade=np.array([75,122,101])+np.sin(x*6.1+y*9.13)[...,None]*np.array([8,11,8])
    rgb=np.where(((pivot<1)&(rel>-.94))[...,None],np.array([79,91,73])+trim[...,None]*6,rgb)
    rgb=np.where(medallion[...,None],jade,rgb)
    wrapping=np.sin((y-.23*(x-grip_x))*21)+.30*np.cos(x*12+y*7)
    fabric=np.array([94,57,47])+wrapping[...,None]*np.array([11,7,5])
    band=np.zeros(shape,bool)
    for h in (44.6,47.4,50.8):
        band |= abs(y-h-.18*(x-grip_x))<.31
    rgb=np.where(grip[...,None],np.where(band[...,None],copper+19,fabric),rgb)
    ring_band=np.exp(-((rr-.60)/.05)**2)+.56*np.exp(-((rr-.91)/.045)**2)
    return np.where(outer[...,None],copper+ring_band[...,None]*np.array([30,26,17]),rgb)


def bezier_chain(curves):
    t = np.linspace(0, 1, 18, endpoint=False)[:, None]
    segments = []
    for curve in curves:
        a,b,c,d = np.asarray(curve)
        segments.extend((1-t)**3*a + 3*t*(1-t)**2*b + 3*t**2*(1-t)*c + t**3*d)
    return [*segments, curves[-1][-1]]


def sword_cloud_distance(x,y):
    spine = -3.5+(y-5.5)*.155
    # 山间卷云从剑格向下舒展，线条顺着剑脊一并收细。
    wind = [
        ((-.15, 38.9), (-1.22, 37.8), (-1.43, 35.5), (-.39, 34.3)),
        ((-.39, 34.3), (.29, 33.5), (1.15, 33.8), (1.16, 35.0)),
        ((1.16, 35.0), (1.16, 35.85), (.29, 36.33), (.02, 35.54)),
        ((.02, 35.54), (-.17, 35.06), (.09, 34.58), (.49, 34.76)),
    ]
    stream = [
        ((-.98, 36.96), (-.96, 34.33), (.90, 32.87), (.86, 30.20)),
        ((.86, 30.20), (.83, 28.22), (-1.56, 27.44), (-1.33, 29.46)),
        ((-1.33, 29.46), (-1.21, 30.51), (-.33, 30.95), (-.25, 30.01)),
        ((-.25, 30.01), (-.24, 29.61), (-.53, 29.31), (-.79, 29.57)),
    ]
    taper = [
        ((.73, 32.54), (1.58, 30.60), (1.55, 27.59), (.24, 25.92)),
        ((.24, 25.92), (-.57, 24.91), (-.85, 23.71), (-.40, 22.02)),
    ]
    distance = np.minimum.reduce([nearest_stroke(x-spine, y, bezier_chain(curve))
                                  for curve in (wind, stream, taper)])
    stroke_width = np.interp(y, [22, 25.7, 30, 39], [.027, .065, .11, .105])
    return distance, stroke_width


def sword_field(x, y, z=None):
    spine = -3.5+(y-5.5)*.155
    width = np.interp(y, [3, 10, 29, 38, 41.25], [1.85, 4.4, 4.9, 5.25, 4.6])
    across = np.abs(x-spine)/width
    thickness = np.interp(across,[0,.10,.19,.70,.86,1],[3.05,3.05,2.68,2.12,1.40,.40])
    if z is not None:
        return ((across<=1)&(y<41.25)&(np.abs(z-.5)<=thickness)) | sword_hilt(x,y,z)
    dark = np.array([60, 84, 89]); steel = np.array([106, 132, 138]); edge = np.array([184, 194, 181])
    rgb = np.broadcast_to(steel, np.broadcast_shapes(x.shape, y.shape)+(3,)).astype(float).copy()
    rgb += np.clip((.20-across)/.14,0,1)[...,None]*(dark-steel)
    rgb += np.clip((across-.71)/.27,0,1)[...,None]*(edge-steel)
    rgb *= (1 + .055*np.sin(y*.53) + .041*np.sin(y*.138) + np.where(x>spine,-.09,.059))[...,None]
    distance, stroke_width = sword_cloud_distance(x,y)
    etch = np.clip((stroke_width+.028-distance)/.060, 0, 1)
    lip = np.clip((stroke_width+.055-distance)/.054, 0, 1)
    rgb -= lip[..., None]*np.array([13,16,13])
    rgb = rgb*(1-.82*etch[..., None]) + .82*etch[..., None]*np.array([140,135,104])
    hairline = np.abs(np.sin(y*38+x*.64)) ** 12
    rgb += (hairline*5 + 2*np.sin(x*23+y*6))[...,None]
    # 剑根在铜件内侧。画面色带沿剑格到剑首取同一张局部纹理。
    crown = y > 41.2
    hub = (((x-2.47)/2.90)**2+((y-41.33)/3.22)**2)<.64**2
    guard = np.abs(x-2.47) > np.interp(y,[34,39,41.1],[5.9,5.0,3.1])
    return np.where((hub|crown|((y>=38.25)&guard))[...,None],sword_hilt(x,y),rgb)


CLOUD = [(-4.0,-.64),(-2.8,-.30),(-2.30,.28),(-2.15,.84),(-1.57,1.04),(-1.13,.76),
         (-1.15,.39),(-1.56,.36),(-1.66,.61)]
CLOUD_TAIL = [(-2.75,-.32),(-1.60,-.55),(-.48,-.35),(.43,.23),(1.58,.78),
              (2.14,.64),(2.38,.29),(2.13,-.02),(1.78,.10),(1.79,.34)]


def jade_details(x,y):
    dx, dy = x-.5, y-23.5
    r = np.hypot(dx, dy)
    ridge = np.interp(dx,[-16,-13,-11,-9,-7,-5.8,-3.2,-.4,2.4,4.5,6.3,8.9,10.8,13,16],
                      [-2,-3.5,-.7,-3,-.9,-3.8,-5.7,-3.5,-5.8,-2.5,-4.2,-.65,-2.7,-1.4,-3.1])
    foothill = np.interp(dx,[-16,-12,-8,-3,1.8,4.5,8,11.8,16],[-7,-5.5,-8.2,-7,-10.4,-6.7,-5.6,-8.7,-4.7])
    clouds = np.full(r.shape, 100.)
    for angle, width in [(38,.83),(89,1.16),(142,.88)]:
        for stroke in (CLOUD, CLOUD_TAIL):
            points = []
            for u,v in stroke:
                a = math.radians(angle) - u*width/11.15
                points.append(((11.15+v*width)*math.cos(a),(11.15+v*width)*math.sin(a)))
            clouds = np.minimum(clouds, nearest_stroke(dx,dy,points))
    relief = (dy<ridge)&(r<14.4)&(r>7.4)
    return dx,dy,r,ridge,foothill,clouds,relief


def jade_field(x,y,z=None):
    dx,dy,r,ridge,foothill,clouds,relief=jade_details(x,y)
    margin=np.minimum(16.28-r,r-6.05)
    if z is not None:
        thick = .62 + 1.53*np.sqrt(np.clip(margin/1.8,0,1))
        thick += .27*np.exp(-((r-14.9)/.40)**2) + .23*np.exp(-((r-7.1)/.42)**2)
        thick += .27*relief+.20*(relief&(dy<foothill))-.21*(clouds<.15)
        return (margin>=0) & (np.abs(z-.5)<=thick)
    mist = (np.sin(dx*.18+dy*.21+.55*np.cos(dy*.33)) + np.cos(dx*.31-dy*.16) + .38*np.sin(dx*.75+dy*.49))/2.4
    ribbon = np.sin(.31*dy+.2*dx+.71*np.sin(dx*.29+dy*.19)+.13*np.sin(dy*1.2))
    vein = np.exp(-(ribbon/.09)**2) * (.30+.7*np.clip(mist+.55,0,1))
    cool=np.array([42, 105, 88]); milk=np.array([163, 197, 160])
    cloud=np.clip(.55+.31*mist+.12*dy/16+.18*vein,0,1)
    rgb=cool+cloud[...,None]*(milk-cool)
    rgb*=np.where(relief,.69,1.)[...,None]
    rgb*=np.where(relief&(dy<foothill),.82,1.)[...,None]
    rgb+=((np.abs(dy-ridge)<.19)&relief)[...,None]*np.array([19,24,20])
    rings=(np.abs(r-14.55)<.105)|(np.abs(r-7.36)<.095)
    rgb*=np.where((clouds<.14)|rings,.69,1)[...,None]
    rgb+=((np.abs(r-15.39)<.18)|(np.abs(r-6.69)<.16))[...,None]*np.array([18,21,14])
    rgb+=np.sin(dx*32+dy*27)[...,None]*1.55
    return rgb
