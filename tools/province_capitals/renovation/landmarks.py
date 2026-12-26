"""州城地标：同一份格表生成世界切片、识别索引、碰撞和雕面。"""
from collections import defaultdict
from dataclasses import dataclass
from functools import lru_cache
import gzip
import json
import struct
from zipfile import ZipFile

import numpy as np

from .terrain import ROOT, PAVE, SOURCE
from .landmark_design import Atlas

LIGHTS = SOURCE.with_name('landmark_lights.json')
SCULPTURES = SOURCE.with_name('landmarks.zip')
DISPLAY = 'yuanxian:capital_landmark_display'
SURFACE = 'yuanxian:capital_landmark_surface'
CORE = 15
RUBBING = 16
CORE_PAGE = 65535
REGIONS = ('donghuang', 'lingyue', 'beiyuan', 'donghai', 'ximo', 'nanjiang', 'moyu', 'zhongzhou')


@dataclass(frozen=True)
class Pattern:
    name: str
    origin: tuple
    bounds: list
    points: list
    roles: list
    pages: list
    voxels: np.ndarray

    def states(self, region):
        controller = f'{DISPLAY}[kind={REGIONS.index(region)}]'
        for (x,y,z),page in zip(self.points, self.pages):
            yield (x,y,z), controller if page == CORE_PAGE else f'{SURFACE}[page={page}]'


@lru_cache(maxsize=1)
def patterns():
    # 州城原点对齐区块。以页号和区块内列号寻址，让十万格共用几百种方块状态。
    columns = [0]*256
    result = {}
    with ZipFile(SCULPTURES) as archive:
        index = json.loads(archive.read('index.json'))
        if tuple(index['regions']) != REGIONS or len(index['raw']) != RUBBING:
            raise ValueError('州城地标的地区或构件索引无效')
        for key,spec in index['regions'].items():
            origin = tuple(spec['origin'])
            x0,_,z0 = origin
            a,b,c,d = spec['site']
            rows = np.frombuffer(archive.read(key+'.cells'), 'u1').reshape(spec['count'],68)
            points = list(map(tuple, rows[:,:3].view('i1').tolist()))
            roles = rows[:,3].tolist()
            voxels = rows[:,4:].reshape(-1,4,4,4)
            if (len(set(points)) != len(points) or roles.count(CORE) != 1
                    or not 1 <= min(roles) <= max(roles) <= RUBBING
                    or voxels.max() > len(index['palette']) or not voxels.any(axis=(1,2,3)).all()):
                raise ValueError(('地标蓝图存在重叠、空格或无效材质', key))
            pages = []
            for (x,y,z),role in zip(points,roles):
                if not (a <= x <= c and b <= z <= d and y >= 0):
                    raise ValueError(('地标越出原址',key,x,y,z))
                if role == CORE:
                    if (x,y,z) != (0,0,0):
                        raise ValueError(('核心错位',key))
                    pages.append(CORE_PAGE)
                else:
                    column = ((z0+z) & 15)*16 + ((x0+x) & 15)
                    pages.append(columns[column])
                    columns[column] += 1
            result[key] = Pattern(spec['name'], origin, [x0+a,z0+b,x0+c,z0+d], points, roles, pages, voxels)
    return index, result, max(columns)


def stamp(world, region, origin):
    pattern = patterns()[1][region]
    if pattern.origin != origin:
        raise ValueError(('地标原点与城镇规划不符',region,origin,pattern.origin))
    x0,y0,z0 = origin
    for (x,y,z),state in pattern.states(region):
        wx,wy,wz = x0+x,y0+y,z0+z
        if not (0 <= wx < world.w and 0 <= wy < world.h and 0 <= wz < world.d):
            raise ValueError(('地标越界',region,x,y,z))
        if y == 0:
            for yy in range(int(world.ground[wz,wx])+1,wy):
                if not world.blocks[yy,wz,wx]:
                    world.set(wx,yy,wz,PAVE)
        world.set(wx,wy,wz,state)
    return pattern.bounds


def verify_placed(world, region):
    pattern = patterns()[1][region]
    x0,y0,z0 = pattern.origin
    for (x,y,z),state in pattern.states(region):
        actual = world.states[world.blocks[y0+y,z0+z,x0+x]]
        if actual != state:
            raise ValueError(('街道或地块覆盖了地标',region,x,y,z,actual))


def stamp_armillary(out):
    """中州沿用原城和悬空桥墩，只更新天枢浑仪命中的切片。"""
    from buildgen.nbtread import read_gzipped_nbt, state_string
    from province_capitals.blueprint_plan.nbt_entities import block_entities, write_tile
    from province_capitals.environment_design.geometry import shape
    from province_capitals.game.compile import resource_file, sha, write

    path = out/'data/yuanxian/capitals/v4/capital_zhongzhou/city.json'
    city = json.loads(path.read_bytes())
    region = city['region_id']
    pattern = patterns()[1][region]
    digest = sha(SCULPTURES.read_bytes())
    if 'sculpture_sha256' in city:
        if digest != city['sculpture_sha256']:
            raise ValueError('浑仪蓝图已变，请从中州原始模板重建')
        return
    previous, = city['landmarks']
    if (previous['id'] != 'armillary' or previous['rotation_quarters'] != 0
            or tuple(previous['position']) != pattern.origin):
        raise ValueError('中州原址与浑仪蓝图不符')
    catalog = json.loads((ROOT/'blueprints/province_capitals/environment_design/catalog.json').read_bytes())
    old = set()
    for run in shape(catalog['recipes'][previous['id']]):
        x,y,z = (round(p-s/2) for p,s in zip(run['p'],run['s']))
        old.update((x+i,y,z) for i in range(run['s'][0]))
    states = dict(pattern.states(region))
    x0,y0,z0 = pattern.origin
    changes = defaultdict(dict)
    for x,y,z in old | states.keys():
        key = (x0+x)//16*16,(z0+z)//16*16
        changes[key][(x0+x)%16,y0+y,(z0+z)%16] = ((x,y,z) in old, states.get((x,y,z)))
    refs = {(ref['x'],ref['z']):ref for ref in city['tiles']}
    for key,updates in sorted(changes.items()):
        ref = refs[key]
        tile = resource_file(out,ref['template'],template=True)
        if ref['sha256'] != sha(tile.read_bytes()):
            raise ValueError(('中州源切片摘要不符', key))
        _,nbt = read_gzipped_nbt(tile)
        palette = [state_string(row) for row in nbt['palette']]
        cells = {tuple(row['pos']):(palette[row['state']],) for row in nbt['blocks']}
        entities = block_entities(tile)
        for point,(was_old,new) in updates.items():
            if point in entities or (not was_old and cells.get(point, ('minecraft:air',))[0] != 'minecraft:air'):
                raise ValueError(('中州浑仪与原有建筑冲突', key, point, cells.get(point)))
            if new is None:
                cells.pop(point,None)
            else:
                cells[point] = (new,)
        count,colors,_ = write_tile(tile,cells,city['size'][1],entities,size=nbt['size'],
                                    market_horses=nbt.get('market_horses',()))
        raw = tile.read_bytes()
        ref.update(block_count=count,palette_count=colors,bytes=len(raw),sha256=sha(raw))
    coords = np.array(pattern.points) + pattern.origin
    previous.update(bounds={'min':coords.min(0).tolist(),'max':coords.max(0).tolist()},
                    function_scope='同类资质之间转移培养点数')
    city.setdefault('blueprint',{})['landmark'] = dict(name=pattern.name,origin=pattern.origin,bounds=pattern.bounds)
    city['sculpture_sha256'] = digest
    city['palette_states'] = sorted(set(city['palette_states']) | set(states.values()))
    write(path,city)


def write_json(path, value):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(value,ensure_ascii=False,separators=(',',':'))+'\n',encoding='utf-8')


def save_png(path, image):
    path.parent.mkdir(parents=True,exist_ok=True)
    image.save(path)


def volume(pattern):
    points = np.asarray(pattern.points)
    start = points.min(axis=0)
    offsets = (points-start).T
    size = offsets.max(axis=1)+1
    blocks = np.zeros((*size,4,4,4),'u1')
    blocks[tuple(offsets)] = pattern.voxels
    return blocks.transpose(0,3,1,4,2,5).reshape(size*4), start


@lru_cache(maxsize=8192)
def rectangles(pixels):
    """把单一格内同平面、同材质的四分之一格面合并；不同材质之间不切出内部面。"""
    remaining = bytearray(pixels)
    result = []
    for i,material in enumerate(remaining):
        if not material:
            continue
        u,v = divmod(i,4)
        width = 1
        while v+width < 4 and remaining[i+width] == material:
            width += 1
        row = remaining[i:i+width]
        height = 1
        while u+height < 4 and remaining[i+height*4:i+height*4+width] == row:
            height += 1
        for j in range(i,i+height*4,4):
            remaining[j:j+width] = bytes(width)
        result.append((material,u,v,height,width))
    return result


def faces(pattern, world, start, atlas):
    table = [bytearray() for _ in pattern.points]
    indices = np.full(np.array(world.shape)//4,-1,'i4')
    indices[tuple((pattern.points-start).T)] = np.arange(len(table))
    for direction in range(6):
        axis,positive = divmod(direction,2)
        field = np.moveaxis(world,axis,0)
        visible = field.copy()
        if positive:
            visible[:-1][field[1:]!=0] = 0
        else:
            visible[1:][field[:-1]!=0] = 0
        m,n,k = visible.shape
        planes = visible.reshape(m,n//4,4,k//4,4).transpose(0,1,3,2,4)
        order = np.moveaxis(indices,axis,0)
        for i,j,l in zip(*np.nonzero(planes.any(axis=(3,4)))):
            cell = order[i//4,j,l]
            plane = int(i%4)+positive
            position = pattern.points[cell]
            for material,u,v,h,w in rectangles(planes[i,j,l].tobytes()):
                a,b = atlas.uv(material,axis,position)
                table[cell].extend(struct.pack('>BBHH',direction*5+plane, (u*4+h-1)*16+v*4+w-1,
                                               a+4*u,b+4*v))
    return table


def emit(out):
    assets = out/'assets/yuanxian'
    model = 'yuanxian:block/capital_landmark/'
    for block in (DISPLAY,SURFACE):
        write_json(assets/'blockstates'/(block.split(':')[1]+'.json'),
                   {'variants':{'':{'model':model+'surface'}}})
    write_json(assets/'models/block/capital_landmark/surface.json',
               {'ambientocclusion':False,'textures':{'particle':model+'atlas'}})
    index,table,pages = patterns()
    atlas = Atlas(index)
    config = json.loads(LIGHTS.read_text())
    assembly = bytearray(struct.pack('>4sHB',b'YXL2',pages,len(table)))
    geometry = bytearray(struct.pack('>4sHHI',b'YLM2',*atlas.size,sum(len(p.points) for p in table.values())))
    for u,v in atlas.raw:
        geometry.extend(struct.pack('>HH',u,v))
    for key,pattern in table.items():
        world,start = volume(pattern)
        with ZipFile(SCULPTURES) as archive:
            masks = atlas.decorate(key,world,start,archive)
        if masks:
            write_json(assets/'capital_landmark'/(key+'.json'),config[key])
            for i,mask in enumerate(masks):
                save_png(assets/'textures/effect/capital_landmark'/f'{key}_{i}.png',mask)
        meshes = faces(pattern,world,start,atlas)
        x0,_,z0 = pattern.origin
        assembly.extend(struct.pack('>H',len(key))+key.encode())
        assembly.extend(struct.pack('>BBI',x0&15,z0&15,len(pattern.points)))
        bits = np.packbits(pattern.voxels.reshape(-1,64)!=0,axis=1,bitorder='little').view('<u8').ravel()
        for i,((x,y,z),mesh) in enumerate(zip(pattern.points,meshes)):
            assembly.extend(struct.pack('>bbbBHQ',x,y,z,pattern.roles[i],pattern.pages[i],bits[i]))
            glow = atlas.glow(x,y) if masks and mesh else 0
            geometry.extend(struct.pack('>BB',glow,len(mesh)//6))
            geometry.extend(mesh)
        print(f'{key}: {len(pattern.points)} 格，{sum(map(len,meshes))//6} 个外露面',flush=True)
    save_png(assets/'textures/block/capital_landmark/atlas.png',atlas.image())
    path = out/'data/yuanxian/capital_landmark/assembly.bin.gz'
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_bytes(gzip.compress(assembly,mtime=0))
    (assets/'capital_landmark/mesh.bin.gz').write_bytes(gzip.compress(geometry,mtime=0))
