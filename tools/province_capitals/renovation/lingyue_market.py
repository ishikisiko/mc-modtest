"""灵岳下市按 12-08 体素预览落成 1/64 细木作，柜面和买家站位随预览铺面确定。

盒子、人物、灯笼和双面匾额由 lingyue_preview.py 预先换到城坐标，terrain.scenery 不再把这些盒子铺成整格。
这里从预览柜面中心认出有货铺子的交易格与买家站位，再交给 street_details.install 打包。
未在州城蓝图中指定货单的铺摊只作陈设。
"""
import math

import numpy as np

from .donghuang_market import counters, open_counters
from .street_details import UNIT, install
from . import access, gate_fittings
from .terrain import PAVE, market_field

FIELD = market_field('lingyue')


def pave(w, aprons, lanes):
    """铺面和街道之间若只隔一道浅沟，把店前石台铺到同高的街边。保留水渠和已有台阶。"""
    stone = w.code(PAVE)
    paved = set()
    frontage = {}
    street = set()

    def lay(x, z, floor=None):
        top = int(w.ground[z, x])
        if floor is not None and top != floor-1:
            return
        if not w.blocks[top:top+3, z, x].any():
            w.blocks[top, z, x] = stone
            paved.add((x, z))

    for cx, cz, width, depth, angle, floor in aprons.tolist():
        c, s = math.cos(math.radians(angle)), math.sin(math.radians(angle))
        rx, rz = (abs(c)*width+abs(s)*depth)/2, (abs(s)*width+abs(c)*depth)/2
        for x in range(max(0, math.floor(cx-rx)), min(w.w, math.ceil(cx+rx))):
            for z in range(max(0, math.floor(cz-rz)), min(w.d, math.ceil(cz+rz))):
                dx, dz = x+.5-cx, z+.5-cz
                if abs(c*dx-s*dz) <= width/2 and abs(s*dx+c*dz) <= depth/2:
                    frontage[x,z] = int(floor)-1
    for x0, z0, x1, z1, radius in lanes.tolist():
        dx, dz = x1-x0, z1-z0
        length = dx*dx+dz*dz
        for x in range(max(0, math.floor(min(x0, x1)-radius)), min(w.w, math.ceil(max(x0, x1)+radius))):
            for z in range(max(0, math.floor(min(z0, z1)-radius)), min(w.d, math.ceil(max(z0, z1)+radius))):
                t = min(1, max(0, ((x+.5-x0)*dx+(z+.5-z0)*dz)/length))
                if math.hypot(x+.5-x0-t*dx, z+.5-z0-t*dz) <= radius:
                    street.add((x,z))
    for x,z in street:
        lay(x,z)
    for (x,z),y in frontage.items():
        lay(x,z,y+1)
        for dx,dz in access.DIRECTIONS.values():
            if (x+dx,z+dz) in frontage:
                continue
            for i in range(1,access.DESIGN['lane_width']+1):
                end = x+i*dx,z+i*dz
                if end not in street:
                    continue
                if end in paved and w.ground[end[1],end[0]]==y:
                    join_apron(w,x,z,y,dx,dz,i,stone,paved)
                break
    return len(paved)


def join_apron(w,x,z,y,dx,dz,length,stone,paved):
    gap = []
    for i in range(length):
        u,v = x+i*dx,z+i*dz
        h = int(w.ground[v,u])
        if h==y and (u,v) in paved:
            continue
        if h not in (y-1,y) or w.blocks[h:y+3,v,u].any():
            return
        gap.append((u,v))
    for u,v in gap:
        w.ground[v,u] = y
        w.blocks[y,v,u] = stone
        paved.add((u,v))


def dress(w, cfg, out):
    city = w.city
    w.walkways = getattr(w, 'walkways', {})
    with np.load(FIELD, allow_pickle=False) as data:
        field = {k: data[k] for k in data.files}
    names = field['shops'].tolist()
    stock = cfg['counters']
    wanted = [name for name in names if name in stock]
    found = counters(w, field, dict(zip(names, field['floors'].tolist())), wanted)
    missing = stock.keys() - found.keys()
    if missing:
        raise ValueError(('预览里找不到这些铺子的柜面', missing))
    shops = [dict(id=stock[name], name=name) for name in wanted]
    targets = open_counters(w, [(row, found[row['name']]) for row in shops])
    city['market'] = shops
    city['street_signs'] = [dict(name=title, position=[round(v) for v in position])
                            for title, position in zip(field['signs'].tolist(), field['sign_positions'].tolist())]
    paved = pave(w, field['aprons'], field['lanes'])
    # 斜放的铺台在一格高差处可能换边。只校准落在空石板上的站客，保留楼廊、矮凳和木台的细分高度。
    for actor in field['actors']:
        x,y,z = map(int, actor[:3])
        u,v = x//UNIT,z//UNIT
        h = int(w.ground[v,u])
        if (y%UNIT==0 and abs(y//UNIT-h-1)==1 and w.states[w.blocks[h,v,u]]==PAVE
                and not w.blocks[h+1:h+3,v,u].any()):
            actor[1] = (h+1)*UNIT
    gate_fittings.hang(w, field)
    install(w, field, targets, out)
    city['coverage']['streetscape'].update(paved=paved)
