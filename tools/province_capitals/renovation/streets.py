"""先定街道的路幅与标高，再从真实门槛向已铺好的路网接巷。"""
import numpy as np

from province_capitals.blueprint_plan import road_surfaces
from province_capitals.vegetation import enclosed_columns
from . import access, frontage, steps
from .landmarks import patterns
from .terrain import STONE, WATER, route


def centerline(row, available, ground):
    """只为原轴线被完整建筑截开的路段绕行，保留其他街段和原有坡向。"""
    points = [(x,y,z) for x,y,z in row['points'] if available[z,x]]
    if not points:
        raise ValueError(('整条道路被地块覆盖', row['id']))
    joined = [points[0]]
    for x,y,z in points[1:]:
        px,py,pz = joined[-1]
        if max(abs(x-px),abs(z-pz)) <= 1:
            if (x,z) != (px,pz):
                joined.append((x,y,z))
            continue
        path = access.find_route((px,pz), None, available, ground,
                                 lambda u,v,_: (u,v)==(x,z), target=(x,z))
        joined.extend((u, round(py+(y-py)*i/(len(path)-1)), v)
                      for i,(u,v) in enumerate(path) if i)
    return joined


def street_strip(row, deck, available, doors, ground):
    points = centerline(row, available, ground)
    grades = [access.landing_grade(x,z,y,doors) for x,y,z in points]
    for i in range(1,len(grades)):
        grades[i] = min(grades[i],grades[i-1]+1)
    for i in range(len(grades)-2,-1,-1):
        grades[i] = min(grades[i],grades[i+1]+1)
    # 轴线决定横断面。同层路口共用旧坪，越过低街的高桥保留独立高度。
    for i,(x,_,z) in enumerate(points):
        y = grades[i]
        if deck[z,x]>=0 and abs(int(deck[z,x])-y)<=1:
            y = int(deck[z,x])
        if i:
            previous = points[i-1][1]
            y = max(previous-1,min(previous+1,y))
        points[i] = [x,y,z]
    row['points'] = points
    return {p:section for p,section in steps.sections(points,row['width']).items()
            if 0<=p[0]<available.shape[1] and 0<=p[1]<available.shape[0] and available[p[1],p[0]]}


def pave_streets(w, roads, available, doors, approach, profile, west_bank=None):
    deck = np.full(available.shape,-1,np.int16)
    owners = {}
    water = (w.blocks == w.code(WATER)).any(axis=0)
    if west_bank:
        from .region_rules.donghuang import build_bridges
        w.bridge_landings = build_bridges(w, west_bank, water, available, deck, owners)
    for row in roads:
        if approach and row['id']==approach['road']:
            continue
        strip = street_strip(row,deck,available,doors,w.ground)
        for (x,z),(rank,y,i) in strip.items():
            y = access.landing_grade(x,z,y,doors)
            if deck[z,x]>=0 and abs(int(deck[z,x])-y)<=1:
                continue
            gap = y-int(w.ground[z,x])
            bridge = gap >= access.DESIGN['bridge_gap'] or (water[z,x] and gap>1)
            material = profile['bridge' if bridge else 'main']
            access.surface(w,x,y,z,material,bridge=bridge,
                           pier=rank==(0,0) and i%access.DESIGN['pier_interval']==0)
            if west_bank and w.bridge_landings[z,x] and not water[z,x] and not bridge:
                # 近水的石街侧面也用连续的条石收底。
                w.set(x,y-1,z,STONE)
            deck[z,x] = y
            owners[x,z] = row['id']
    if approach:
        frontage.build(w,approach,deck,~available)
        for pos in w.frontage_paving:
            owners[pos] = approach['road']
    return deck,owners


def finish_streets(w, deck, profile, blocked=None):
    if blocked is None:
        blocked = np.zeros_like(deck,bool)
    steps.finish(w,deck,profile,blocked)


def connect(w,cfg,plots,region):
    # 成品总图中的同名旧路随地标一起改线，避免新旧两条路在台阶处交叠。
    routes = {row['id']:row for row in w.route_rows}
    for spec in cfg.get('landmark_streets',()):
        routes[spec[0]] = route(*spec)
    w.route_rows[:] = routes.values()
    available = np.ones((w.d,w.w),bool)
    for a,b,A,B in plots:
        available[b:B,a:A] = False
    pattern = patterns()[1][region]
    mx,_,mz = pattern.origin
    for x,y,z in pattern.points:
        if y == 0:
            available[mz+z,mx+x] = False
    doors = list(access.entrances(w.city))
    profile = road_surfaces.settings()['profiles'][region]
    west_bank = cfg.get('river', {}).get('west_bank')
    deck,owners = pave_streets(w,w.route_rows,available,doors,cfg.get('manor_frontage'),profile,west_bank)
    w.street = deck
    return doors,available,owners,profile


def join_after_gates(w,plan):
    """门楼会重新放坡，墙脚也有进退。接巷只使用最终留在城内、没有被占用的路面。"""
    doors,available,owners,profile = plan
    available &= enclosed_columns(w.w,w.d,w.city['town_wall']['points'])
    deck = w.street
    for x,z in owners:
        y = int(deck[z,x])
        if w.blocks[y+1:y+3,z,x].any() or y < w.ground[z,x] or not w.blocks[y,z,x]:
            available[z,x] = False
    access.link_doors(w,doors,available,deck,owners,profile)
    finish_streets(w,deck,profile,~available)
