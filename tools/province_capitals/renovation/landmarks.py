"""同一雕面输出实际方块、碰撞、烘焙模型和客户端发光遮罩。"""
from functools import lru_cache
import gzip
import json
import struct
from zipfile import ZipFile

import numpy as np
from PIL import Image

from .landmark_design import (
    MATERIALS, SIZE, jade_details, jade_field, material_tile, sword_cloud_distance, sword_field,
)
from .terrain import DESIGN, ROOT

LIGHTS = ROOT / 'blueprints/province_capitals/renovation/landmark_lights.json'
DISPLAY = 'yuanxian:capital_landmark_display'
FINISH = 'yuanxian:capital_landmark_finish'
SURFACE = 'yuanxian:capital_landmark_surface'
ART = {
    'donghuang': (sword_field, (-13, 3, -4, 17, 57, 5), (960, 1728), (2, 3, 4, 5), 'redrock'),
    'lingyue': (jade_field, (-17, 7, -3, 18, 40, 4), (1120, 1056), (4, 5), 'slate2'),
}
DIRECT_BLOCKS = {
    'snow': 'minecraft:snow_block',
    'ices': 'minecraft:packed_ice',
    'basalt': 'minecraft:polished_basalt',
    'coal': 'minecraft:polished_blackstone',
    'ember': 'minecraft:shroomlight',
    'palegold': 'minecraft:cut_sandstone',
    'scale': 'minecraft:oxidized_cut_copper',
    'scale2': 'minecraft:dark_prismarine',
    'bark2': 'minecraft:spruce_log[axis=y]',
    'leaf2': 'minecraft:spruce_leaves[persistent=true,distance=1,waterlogged=false]',
    'leaf3': 'minecraft:spruce_leaves[persistent=true,distance=1,waterlogged=false]',
    'aqua': 'minecraft:sea_lantern',
    'deep': 'minecraft:dark_prismarine',
    'ceram': 'minecraft:smooth_sandstone',
    'water': 'minecraft:cyan_stained_glass',
    'glaze': 'minecraft:prismarine_bricks',
    'glazedk': 'minecraft:dark_prismarine',
    'glazelt': 'minecraft:oxidized_copper',
    'sand': 'minecraft:cut_sandstone',
    'bark': 'minecraft:jungle_log[axis=y]',
    'heart': 'minecraft:stripped_jungle_log[axis=y]',
    'dirt': 'minecraft:rooted_dirt',
    'bud': 'minecraft:shroomlight',
    'leaf': 'minecraft:jungle_leaves[persistent=true,distance=1,waterlogged=false]',
    'leaf4': 'minecraft:azalea_leaves[persistent=true,distance=1,waterlogged=false]',
    'basalt2': 'minecraft:polished_basalt',
    'cind': 'minecraft:red_nether_bricks',
    'fire': 'minecraft:shroomlight',
}
FINISH_KEYS = tuple(key for key in MATERIALS if key not in DIRECT_BLOCKS)
QUARTERS = 4


def finish(key, x, y, z):
    if key in DIRECT_BLOCKS:
        return DIRECT_BLOCKS[key]
    variant = ((x // 3) * 17 + (y // 3) * 11 + (z // 3) * 7) % 4
    return f'{FINISH}[finish={FINISH_KEYS.index(key)*4+variant}]'


@lru_cache(maxsize=2)
def voxel_data(region):
    field, bounds, _, removed_parts, _ = ART[region]
    start, end = bounds[:3], bounds[3:]
    axes = [((np.arange(a*4, b*4)+.5)/4).reshape(
        [1 if i != dim else -1 for i in range(3)]) for dim, (a,b) in enumerate(zip(start,end))]
    body = field(*axes)
    draft, base = foundation(region, removed_parts)
    return draft, start, body, base


def foundation(region, removed_parts=()):
    with ZipFile(DESIGN / 'landmarks.zip') as archive:
        draft = json.loads(archive.read(region+'.plan.json'))
    base = {}
    for x,y,z,length,material,part in draft['runs']:
        if part not in removed_parts:
            for i in range(x,x+length):
                base[i,y,z] = draft['materials'][material-1]['key']
    return draft, base


def rectangles(mask):
    """合并一张 4×4 软边切面，坐标均以四分之一格为单位。"""
    mask = mask.copy()
    for u,v in np.argwhere(mask):
        if not mask[u,v]:
            continue
        width = 1
        while v+width < 4 and mask[u,v+width]:
            width += 1
        height = 1
        while u+height < 4 and mask[u+height,v:v+width].all():
            height += 1
        mask[u:u+height,v:v+width] = False
        yield u,u+height,v,v+width


def parts(region):
    _, start, body, base = voxel_data(region)
    offset = np.array(start)*QUARTERS
    world = np.pad(body,QUARTERS)
    for x,y,z in base:
        p = np.array([x,y,z])*QUARTERS-offset+QUARTERS
        if np.all(p>=0) and np.all(p+QUARTERS<=world.shape):
            xx,yy,zz = p
            world[xx:xx+4,yy:yy+4,zz:zz+4] = True
    for idx in np.argwhere(body.reshape(body.shape[0]//4,4,body.shape[1]//4,4,body.shape[2]//4,4).any(axis=(1,3,5))):
        x,y,z = idx*QUARTERS
        here = (slice(x,x+4),slice(y,y+4),slice(z,z+4))
        cells = body[here]
        pos = tuple((idx+start).tolist())
        if pos in base:
            continue
        shape = int.from_bytes(np.packbits(cells.ravel(),bitorder='little').tobytes(),'little')
        faces = []
        for direction in range(6):
            axis, positive = divmod(direction,2)
            step = 1 if positive else -1
            neighbor = tuple(slice(s.start+4+(step if axis==i else 0),
                                   s.stop+4+(step if axis==i else 0)) for i,s in enumerate(here))
            exposed = np.moveaxis(cells & ~world[neighbor],axis,0)
            for plane, mask in enumerate(exposed):
                faces.extend((direction, plane+positive, a,b,c,d)
                             for a,b,c,d in rectangles(mask))
        if len(faces)>255:
            raise ValueError(('地标单格外露面过多',region,pos,len(faces)))
        yield pos,shape,faces


@lru_cache(maxsize=1)
def design_parts():
    # 方块状态索引和碰撞/渲染序号从同一顺序生成。
    return {region:tuple(parts(region)) for region in ART}


def carved_body(region):
    table = design_parts()
    indices = sum(len(values) for key,values in table.items() if key < region)
    body = {(x,y,z):f'{SURFACE}[part={indices+i}]'
            for i,((x,y,z),_,_) in enumerate(table[region])}
    body[0,0,0] = f'{DISPLAY}[kind={list(ART).index(region)}]'
    return body


def stamp(world, region, origin):
    if region in ART:
        draft, _, _, base = voxel_data(region)
    else:
        draft, base = foundation(region)
    x0,y0,z0 = origin
    data = {pos:finish(key,*pos) for pos,key in base.items()}
    if region in ART:
        data.update(carved_body(region))
    for (x,y,z),state in data.items():
        wx,wy,wz = x0+x,y0+y,z0+z
        if not (0<=wx<world.w and 0<=wy<world.h and 0<=wz<world.d):
            raise ValueError(('地标越界',region,x,y,z))
        if y==0:
            # 接实原址台基，仅补正式地表之上的空格。
            for yy in range(int(world.ground[wz,wx])+1,wy):
                if not world.blocks[yy,wz,wx]:
                    world.set(wx,yy,wz,finish(base[x,y,z],x,y,z))
        world.set(wx,wy,wz,state)
    bb = [x0+draft['minimum'][0],z0+draft['minimum'][2],
          x0+draft['maximum'][0],z0+draft['maximum'][2]]
    return bb


def write_json(path, value):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(value,ensure_ascii=False,separators=(',',':'))+'\n',encoding='utf-8')


def save_png(path, image):
    path.parent.mkdir(parents=True,exist_ok=True)
    image.save(path)


def field_images(region, bounds, size):
    x0,y0,_,x1,y1,_=bounds
    w,h=size
    x=(np.arange(w)[None,:]+.5)/w*(x1-x0)+x0
    y=(np.arange(h)[:,None]+.5)/h*(y1-y0)+y0
    def band(distance, width):
        return np.exp(-np.square(distance/width))

    if region=='donghuang':
        dist,width=sword_cloud_distance(x,y)
        main=np.clip((width+.029-dist)/.049,0,1)
        soft=band(dist,.23)*np.clip((y-21.7)/1.6,0,1)
        gem=np.clip(1-np.hypot((x-2.47)/1.65,(y-41.15)/1.78),0,1)**.55
        return (np.maximum(main,soft*.25),gem)
    _,_,r,_,_,clouds,_=jade_details(x,y)
    return (np.maximum(band(r-6.88,.185),.27*band(r-6.90,.52)),
            band(clouds,.16),np.maximum(band(r-15.14,.15),.17*band(r-15.14,.46)))


def emit(out):
    assets=out/'assets/yuanxian'
    config=json.loads(LIGHTS.read_text())
    table=design_parts()
    models=assets/'models/block'
    textures=assets/'textures/block/capital_landmark'
    model='yuanxian:block/capital_landmark/'
    for idx,key in enumerate(FINISH_KEYS):
        for variant in range(4):
            name=f'finish_{idx*4+variant}'
            save_png(textures/(name+'.png'),material_tile(key,variant))
            write_json(models/'capital_landmark'/(name+'.json'),
                       {'parent':'minecraft:block/cube_all','textures':{'all':model+name}})
    write_json(assets/'blockstates/capital_landmark_finish.json',{'variants':{
        f'finish={i}':{'model':model+f'finish_{i}'} for i in range(len(FINISH_KEYS)*4)}})
    write_json(assets/'blockstates/capital_landmark_display.json',{'variants':{
        f'kind={idx}':{'model':model+f'finish_{FINISH_KEYS.index(info[-1])*4}'}
        for idx,info in enumerate(ART.values())}})
    write_json(assets/'blockstates/capital_landmark_surface.json',
               {'variants':{'':{'model':model+'surface'}}})
    write_json(models/'capital_landmark/surface.json',
               {'ambientocclusion':False,'textures':{'particle':model+'donghuang'}})

    collision=bytearray()
    geometry=bytearray(struct.pack('>IB',0x594c4d31,len(table)))
    for region, entries in table.items():
        field,bounds,resolution,_,_ = ART[region]
        x0,y0,_,x1,y1,_ = bounds
        w,h=resolution
        x=(np.arange(w)[None,:]+.5)/w*(x1-x0)+x0
        y=(np.arange(h)[:,None]+.5)/h*(y1-y0)+y0
        rgb=np.uint8(np.clip(field(x,y),0,255))
        save_png(textures/(region+'.png'),Image.fromarray(rgb))
        masks=field_images(region,bounds,(w,h))
        occupied=[]
        for layer,field_mask in enumerate(masks):
            alpha=np.uint8(np.round(np.clip(field_mask,0,1)*255))
            picture=np.full((h,w,4),255,np.uint8)
            picture[:,:,3]=alpha
            save_png(assets/'textures/effect/capital_landmark'/f'{region}_{layer}.png',Image.fromarray(picture))
            occupied.append(alpha)
        write_json(assets/'capital_landmark'/f'{region}.json',config[region])
        geometry.extend(struct.pack('>bbbbH',x0,y0,x1,y1,len(entries)))
        for (x,y,z),shape,faces in entries:
            collision.extend(struct.pack('>Q',shape))
            geometry.extend(struct.pack('>bbbB',x,y,z,len(faces)))
            # 预筛光效所在方块，普通块面只进入区块的固体渲染层。
            u0=(x-x0)*w//(x1-x0);u1=(x+1-x0)*w//(x1-x0)+1
            v0=(y-y0)*h//(y1-y0);v1=(y+1-y0)*h//(y1-y0)+1
            active=sum(1<<i for i,mask in enumerate(occupied)
                       if np.any(mask[v0:v1,u0:u1]>7))
            geometry.append(active)
            for face in faces:
                geometry.extend(bytes(face))
    path=out/'data/yuanxian/capital_landmark/shapes.bin'
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_bytes(collision)
    (assets/'capital_landmark/mesh.bin.gz').write_bytes(gzip.compress(geometry,mtime=0))
