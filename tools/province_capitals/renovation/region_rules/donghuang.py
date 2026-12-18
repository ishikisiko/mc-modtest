"""东荒谷地的水位、溪岸和工坊桥。"""
from itertools import groupby
from operator import itemgetter

import numpy as np
from PIL import Image, ImageFilter

from ..terrain import PAVE, STONE, route


def valley_waterline(ground, wet, level, runout):
    """东荒的溪水从北向南流。同一排水面不能高过两岸的最低处。"""
    shore = np.zeros_like(wet)
    shore[1:] |= wet[:-1]
    shore[:-1] |= wet[1:]
    shore[:,1:] |= wet[:,:-1]
    shore[:,:-1] |= wet[:,1:]
    above = np.iinfo(ground.dtype).max
    bank = np.where(shore & ~wet, ground, above).min(axis=1)
    design = np.where(wet, level, above).min(axis=1)
    # 高处的水还会沿下一级水面向前流。把落差提前到低岸上游，避免更新后漫入门巷。
    downstream = np.minimum(np.arange(len(bank)) + runout, len(bank)-1)
    ceiling = np.minimum.accumulate(bank)[downstream]
    return np.minimum.accumulate(np.minimum(design, ceiling))


def gravel_bank(field, river):
    """西岸按离水边的距离留砾滩，河道变窄时不再把整片高岸铺成砂砾。"""
    wet = field['water']
    bank = field['waterdist'] < river['bank_radius'] if 'waterdist' in field else wet.copy()
    spec = river['west_bank']
    start, end = spec['rows']
    diameter = 2 * spec['gravel_width'] + 1
    near = Image.fromarray(wet.astype('uint8')).filter(ImageFilter.MaxFilter(diameter))
    bank[start:end] = np.asarray(near)[start:end]
    return bank


def riverside_scenery(scene, wet, spec):
    """样稿按桥连续摆放同角度的桥板、立柱和栏杆。由水上的桥板识别整座斜桥。"""
    start, end = spec['rows']
    plank = scene['materials']['oak']
    for angle, boxes in groupby(scene['extra'], key=itemgetter(7)):
        if not angle:
            yield from boxes
            continue
        group = list(boxes)
        if any(material == plank and start <= z < end and wet[int(z+d/2), int(x+w/2)]
               for x, _, z, w, _, d, material, _ in group):
            continue
        yield from group


def plan_bridge(road, link, wet, clearance, margin):
    """按整幅路和两道栏杆下面的水面定跨度，两端都要能在干地上砌桥台。"""
    width = road['width']
    path = route(road['id'], width, link['points'])['points']
    levels = {(y,z) for x,y,z in path if wet[z,x]}
    if len(levels) != 1 or width % 2 == 0:
        raise ValueError(('溪桥必须沿同一排平接两岸', road['id'], levels))
    y, z = levels.pop()
    rim = width // 2 + 1
    xs = {x for x,h,v in path if h == y and v == z}
    # 限定在这段直路内，同一排的其他池塘不参与定跨。
    left, right = min(xs), max(xs)
    columns = left + np.flatnonzero(wet[z-rim:z+rim+1, left:right+1].any(axis=0))
    west, east = int(columns[0]), int(columns[-1])
    if len(columns) != east-west+1 or not xs.issuperset(range(west-1, east+2)):
        raise ValueError(('桥台不在平直街面上', road['id'], west, east))
    points = road['points']
    if link.get('splice'):
        start, end = points.index(path[0]), points.index(path[-1])
        if start >= end:
            raise ValueError(('溪岸接街方向不符', road['id']))
        points[start:end+1] = path
    else:
        points[:] = path
    clearance[max(0,z-margin):z+margin+1, max(0,west-margin):east+margin+1] = True
    # 接到市阶之前仍是三格窄街，整幅留给行人，不在两侧的边石上补灯。
    clearance[z-rim+1:z+rim, left:right+1] = True
    return west, east, y, z, rim


def build_bridges(w, spec, wet, available, deck, owners):
    """先占住连续的木桥和石桥台，普通街道只接到桥头，不再逐格推断桥材和桥墩。"""
    roads = {row['id']: row for row in w.route_rows}
    clearance = np.zeros_like(wet)
    margin = spec['landing_clearance']
    for link in spec['routes']:
        name = link['id']
        west, east, y, z, rim = plan_bridge(roads[name], link, wet, clearance, margin)
        for x in range(west-1, east+2):
            for v in range(z-rim, z+rim+1):
                ground = int(w.ground[v,x])
                if not available[v,x] or deck[v,x] >= 0 or ground > y or w.blocks[y:y+4,v,x].any():
                    raise ValueError(('溪桥范围被占用', name, x, y, v))
                edge = abs(v-z) == rim
                if x in (west-1, east+1):
                    w.blocks[min(ground,y-1):y,v,x] = w.code(STONE)
                    w.set(x,y,v,STONE if edge else PAVE)
                elif not edge:
                    w.set(x,y,v,'minecraft:spruce_planks')
                elif x in (west, east):
                    w.blocks[ground+1:y+2,v,x] = w.code('minecraft:stripped_spruce_log[axis=y]')
                    if x == west:
                        w.set(x,y+2,v,'minecraft:lantern[hanging=false,waterlogged=false]')
                else:
                    w.set(x,y,v,'minecraft:stripped_dark_oak_log[axis=x]')
                    w.set(x,y+1,v,'minecraft:dark_oak_fence[east=true,north=false,south=false,waterlogged=false,west=true]')
                if not edge:
                    deck[v,x] = y
                    owners[x,v] = name
    return clearance
