"""检查正式方块的站位、通路台阶和补光；原生碰撞与实际亮度由游戏另验。"""
from __future__ import annotations
from collections import deque
from itertools import chain
import gzip,hashlib,json,math
import numpy as np
from .game import Voxels, layouts
from .layouts import combinations
from .model import read
from .combat import SCENES


def reachable(vox, entry, empty):
    """在最终方块上从入口行走，跨一格台阶时上、下两侧都要有头部空间。"""
    free = np.array([empty(state) for state in vox.palette])[vox.grid()]
    floor = np.array([not empty(state) and not state.startswith('minecraft:water') for state in vox.palette])[vox.grid()]
    stands = np.zeros_like(free)
    stands[1:-1] = floor[:-2] & free[1:-1] & free[2:]
    reached = {tuple(entry)}
    queue = deque(reached)
    while queue:
        x, y, z = queue.popleft()
        for u, v in ((x-1, z), (x+1, z), (x, z-1), (x, z+1)):
            if not (0 <= u < vox.w and 0 <= v < vox.d):
                continue
            for h in (y, y+1, y-1):
                if (u, h, v) in reached or not stands[h, v, u]:
                    continue
                if h > y and not free[y+2, z, x] or h < y and not free[y+1, v, u]:
                    continue
                queue.append((u, h, v))
                reached.add((u, h, v))
    return reached


def unsupported_block(vox, empty):
    """从地底沿六个面检查连接。水、隐形光源和世界边界都不能托住实物。"""
    solid = np.array([
        not empty(state) and state != "minecraft:barrier" and not state.startswith("minecraft:water")
        for state in vox.palette
    ])
    padded = np.pad(solid[vox.grid()], 1)
    pending = bytearray(padded.tobytes())
    row = padded.shape[2]
    layer = row * padded.shape[1]
    offsets = (1, -1, row, -row, layer, -layer)
    queue = deque(layer + int(cell) for cell in np.flatnonzero(padded[1]))
    for cell in queue:
        pending[cell] = 0
    while queue:
        cell = queue.popleft()
        for offset in offsets:
            neighbor = cell + offset
            if pending[neighbor]:
                pending[neighbor] = 0
                queue.append(neighbor)
    cell = pending.find(1)
    if cell < 0:
        return None
    y, within = divmod(cell, layer)
    z, x = divmod(within, row)
    return [x - 1, y - 1, z - 1]


def audit(model):
    vox=Voxels(model['size'], model['palette'])
    grid=vox.grid()
    for x,y,z,height,material in chain(model['runs'], model.get('changes', [])):
        grid[y:y+height,z,x]=material
    empty=lambda state:state=='minecraft:air' or state.startswith('minecraft:light[')
    failures=[];checks=0
    if hashlib.sha256(grid.astype('>u2')).hexdigest() != model['grid_sha256']:
        failures.append({'kind':'布局还原结果与独立施工的方块网格不一致'})
    floating = unsupported_block(vox, empty)
    if floating is not None:
        failures.append({'kind': '实体构件悬空', 'at': floating, 'block': vox.get(*floating)})
    reached = reachable(vox, model['entry'], empty)
    x,y,z = model['exit']
    # 磁石侧面必须露出，且玩家能从入口走到同一侧直接点击。
    faces = 0
    reach = min(4, read('runtime')['exit_range'])
    for dx,dz in ((1,0),(-1,0),(0,1),(0,-1)):
        for distance in range(1, reach+1):
            u,v = x+distance*dx, z+distance*dz
            if not empty(vox.get(u,y,v)):
                break
            if (u,y-1,v) in reached or (u,y,v) in reached:
                faces += 1
                break
    if not faces or vox.get(x,y,z) != 'minecraft:lodestone':
        failures.append({'kind':'归程台磁石不可操作','at':model['exit']})
    def stand(p,tag):
        nonlocal checks
        x,y,z=map(round,p);checks+=1
        support = vox.get(x,y-1,z)
        if empty(support) or support.startswith('minecraft:water'):
            failures.append({'kind':'没有足下支撑','at':p,'tag':tag})
        for yy in (y,y+1):
            if not empty(vox.get(x,yy,z)):failures.append({'kind':'站立空间被占用','at':[x,yy,z],'tag':tag,'block':vox.get(x,yy,z)})
    def access(p, tag):
        stand(p, tag)
        if tuple(p) not in reached:
            failures.append({'kind':'从入口无法到达','at':p,'tag':tag})
    for key,p in model['anchors'].items():access(p,key)
    for group in model['encounters']:
        for actor in group['actors']:
            access(actor['pos'],group['id'])
            x,y,z = actor['pos']
            if any(not empty(vox.get(u,h,v)) for h in range(y,y+4)
                   for u in range(x-1,x+2) for v in range(z-1,z+2)):
                failures.append({'kind':'守敌落点净空不足','at':actor['pos'],'tag':group['id']})
    for x,y,z in model['lighting_probes']:
        checks+=1
        if not any(vox.get(x,yy,z).startswith('minecraft:light[') for yy in (y,y+1,y+2)):
            failures.append({'kind':'检查点缺少直接补光','at':[x,y,z]})
    specs=combinations(read(model['id']),read('layouts')[model['id']])
    spec=next(item for item in specs if item['layout']==model['layout'])
    scene=SCENES[spec['construction']](spec,read('catalog'))
    samples=0
    for edge in model['routes']:
        previous=None
        for a,b in zip(edge['points'],edge['points'][1:]):
            count=max(1,math.ceil(math.dist(a,b)*4))
            for i in range(count+1):
                x,z=[math.floor(a[k]+(b[k]-a[k])*i/count) for k in (0,2)]
                y=math.ceil(scene.walk_level(x+.5,z+.5)[1]);point=[x,y,z];stand(point,edge['a']+'→'+edge['b']);samples+=1
                if previous and abs(y-previous[1])>1:failures.append({'kind':'通路出现超过一格的落差','at':point,'from':previous})
                if previous and y>previous[1] and 'stairs[' not in vox.get(x,y-1,z):
                    failures.append({'kind':'上行位置缺少楼梯','at':point,'from':previous,'block':vox.get(x,y-1,z)})
                previous=point
    return {'id':model['id'],'layout':model['layout'],'checks':checks,'route_samples':samples,
            'reachable':len(reached),'exit_faces':faces,'failures':failures,'passed':not failures}


def main():
    import argparse
    from pathlib import Path
    p=argparse.ArgumentParser();p.add_argument('--resources',type=Path,required=True);p.add_argument('--out',type=Path,required=True);args=p.parse_args()
    reports=[]
    for name in read('runtime')['maps']:
        model=json.loads(gzip.decompress((args.resources/f'data/yuanxian/expedition/{name}.json.gz').read_bytes()))
        reports.extend(audit(layout) for layout in layouts(model))
    args.out.parent.mkdir(parents=True,exist_ok=True);args.out.write_text(json.dumps(reports,ensure_ascii=False,indent=2)+'\n')
    print(json.dumps([dict(id=r['id'],layout=r['layout'],passed=r['passed'],checks=r['checks'],failures=len(r['failures'])) for r in reports],ensure_ascii=False))
    if any(not r['passed'] for r in reports):raise SystemExit(1)

if __name__=='__main__':main()
