"""把总图的地表、浮岛上下表面和市街构件转换成游戏格。"""
import gzip
import io
import json
import math
from zipfile import ZipFile
import numpy as np
from PIL import Image, ImageFilter
from province_capitals.vegetation import boxed_tree, enclosed_columns, scenery_boxes
from .frontage import scene_flight
from pathlib import Path

ROOT=Path(__file__).resolve().parents[3]
DESIGN=ROOT/'docs/design/provincial-renovation/2026-12-08'
SOURCE=ROOT/'blueprints/province_capitals/renovation/cities.json'
WORLD_RULES=ROOT/'blueprints/worldplan/rules_v11.json'
FRAME='yuanxian:manor_town_chestnut_frame'
STONE='yuanxian:manor_town_grey_ashlar'
PAVE='yuanxian:manor_town_grey_flagstone'
WARM='yuanxian:manor_town_warm_setts'
LAMP='yuanxian:market_paper_lamp'
WATER='minecraft:water[level=0]'

def market_field(region):
    """按体素预览换算好的街坊细木作；cities.json 标了 street_details 的城才有。"""
    return SOURCE.with_name(region+'_market.npz')

def load_inputs(region):
    if region=='donghuang':
        with ZipFile(DESIGN/'donghuang-enclosure.zip') as z:
            g=np.load(io.BytesIO(z.read('data/ground.npz')))
            return dict(plan=json.loads(z.read('data/plan.json')),scene=json.loads(z.read('data/scene.json')),
                        wall=json.loads(z.read('routes.json'))['A'],field={k:g[k] for k in g.files})
    with ZipFile(DESIGN/'town-studies.zip') as z:
        with ZipFile(io.BytesIO(z.read('reference/seven-city-layouts.zip'))) as ref:
            old=json.loads(ref.read('lingyue/plan.json'))['objects']
        return dict(plan=json.loads(z.read('lingyue/plan.json')),old={o['id']:o for o in old},
                    land=gzip.decompress(z.read('lingyue/land.gz')))

def wall_points(cfg, data, region):
    if region=='beiyuan' or cfg.get('streetscape'):
        points=[tuple(p) for p in data['wall']]
    elif region=='donghuang':
        points=[tuple(p) for p in data['wall']['xy_points']]
    else:
        points=[(round(x*cfg['scale']),round(z*cfg['scale'])) for x,z in cfg['wall']]
    return points if points[-1]==points[0] else points+[points[0]]


def mountain_slopes(field, relief):
    """从红岩高地沿下坡走到最后一级，保留谷底平地和河床。"""
    height = np.rint(field['h']).astype('i2')
    bed = field['bed']
    low = np.asarray(Image.fromarray(height.astype('int32')).filter(ImageFilter.MinFilter(5)))
    slope = (height > low) & (height > bed) & ~field['water']
    rock = (field['h'] - bed > relief) & ~field['water']
    while True:
        # 相邻两列取整后有时等高。允许越过一列短台阶，但不沿等高线蔓延到谷底草地。
        sources = np.where(rock, height, -1).astype('int32')
        uphill = np.asarray(Image.fromarray(sources).filter(ImageFilter.MaxFilter(5)))
        extend = slope & ~rock & (uphill > height)
        if not extend.any():
            return rock
        rock |= extend


def place_cliff(world, cliff, *, exposed_only=False):
    """沿用城郊岩层。铺完院落与巷道，按整地后的高差补齐新露出的崖壁。"""
    neighbours = np.asarray(Image.fromarray(world.ground.astype('int32')).filter(ImageFilter.MinFilter(3)))
    if exposed_only:
        cliff = cliff & (world.ground > neighbours)
    if not cliff.any():
        return
    spec = next(s for s in json.loads(WORLD_RULES.read_text())['capital_perimeter_cliffs']
                if s['city']=='capital_donghuang')
    strata = np.array([world.code(state) for state in spec['strata']], np.uint16)
    z, x = np.where(cliff)
    top = world.ground[z,x]
    bottom = neighbours[z,x]+1
    if not exposed_only:
        bottom = np.minimum(top+1-spec['depth'], bottom)
    bottom = np.maximum(0, bottom)
    for offset in range(int((top-bottom).max())+1):
        levels = top-offset
        keep = levels >= bottom
        y = levels[keep]
        zz,xx = z[keep],x[keep]
        if exposed_only:
            # 房间、地下室和门洞有显式挖空记录。只替换原本会由地形填成泥土的格子。
            missing, = np.nonzero(world.blocks[y,zz,xx] == 0)
            fill = [i for i in missing if (xx[i]%16,y[i],zz[i]%16)
                    not in world.cuts.get((xx[i]//16,zz[i]//16),())]
            y,zz,xx = y[fill],zz[fill],xx[fill]
        world.blocks[y,zz,xx] = strata[(y//spec['band_height'])%len(strata)]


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


def base(world,cfg,data,region):
    scale,lift=cfg['scale'],cfg['lift'];zz,xx=np.indices((world.d,world.w))
    world.trees=[]
    if region=='donghuang':
        f=data['field'];h=np.rint(f['h']).astype('i2')+lift;wet=f['water']
        river = cfg['river']
        level = np.floor(f['bed']).astype('i2') + lift
        surface = valley_waterline(h, wet, level, river['runout'])
        wz,wx = np.where(wet)
        h[wz,wx] = surface[wz] - river['depth']
        world.ground=h
        world.cliff = mountain_slopes(f, cfg['rock_relief'])
        place_cliff(world, world.cliff)
        bank=(f['waterdist']<10) if 'waterdist' in f else wet
        axis,start,end,stair_width=scene_flight(data['plan'],cfg['manor_frontage']['road'])
        # 样稿还带有旧路的平面涂色。只让正式路网铺路，避免新阶下和改线处残留第二条路。
        z,x=np.where(bank&~wet&~world.cliff)
        world.blocks[h[z,x],z,x]=world.code('minecraft:gravel')
        for layer in range(river['depth']):
            world.blocks[surface[wz]-layer,wz,wx] = world.code(WATER)
        # 商院由正式模板提供。景观只导入城内树，溪桥和护栏按原稿施工。
        mat={v:k for k,v in data['scene']['materials'].items()}
        inside=enclosed_columns(world.w,world.d,wall_points(cfg,data,region))
        trees=[]
        boxes=scenery_boxes(data['scene']['extra'],inside,
                            lambda b: mat.get(b[6])=='beam' and b[3]==b[5]==1 and b[4]>=3,
                            lambda b: mat.get(b[6]) in ('leaf','leaf2'),trees=trees)
        for x,y,z,w,hh,d,m,t in boxes:
            name=mat.get(m)
            # 整城样件保存了这段阶梯的逐排石条，正式路网按府门和粮道的标高铺设。
            if name=='stone' and start<=z<end and x+w/2==axis and w==stair_width and d==1 and t==0:continue
            if name in ('beam','oak','trim','stone') and y>=0:
                if (z<25 or z>425) and name!='beam':continue
                state={'beam':'minecraft:stripped_spruce_log','oak':'minecraft:spruce_planks',
                       'trim':'minecraft:spruce_fence','stone':STONE}[name]
                world.box(x+w/2,y+lift,z+d/2,w,hh,d,state,t)
        for tree in trees:
            boxed_tree(world,tree,scale,lift,'oak')
        world.routes=[(r['name'],r['width'],r['points']) for r in data['plan']['routes']]
    else:
        dt=np.dtype([('p','<i2',(3,)),('s','<i2',(2,)),('k','u1'),('c','u1',(3,))])
        rows=np.frombuffer(data['land'],dt); rows=rows[rows['k']==0]
        shape=(204,195);levels=np.zeros((3,*shape),np.float32);count=np.zeros(shape,np.uint8);water=np.zeros(shape,bool)
        for (px,py,pz),_,_,col in rows:
            i,j=int(pz)//32,int(px)//32;layer=int(count[i,j]);levels[layer,i,j]=py/16;count[i,j]+=1
            if layer==0:water[i,j]=int(col[2])-int(col[0])>26 and abs(int(col[1])-int(col[2]))<15
        # 预览在山体轮廓处裁边。游戏中把断面接成山脚与低谷，防止裁掉的部分变成矩形平场。
        missing=count==0
        known=~missing;lower=levels[0].copy()
        vz,vx=np.indices(shape)
        toe=6+3*np.sin(vx*.12+vz*.04)+2*np.cos(vz*.095-vx*.06)+1.6*np.sin(vx*.17-vz*.13)
        step=0
        while not known.all():
            step+=1
            padded=np.pad(np.where(known,lower,-1000),1,constant_values=-1000)
            neighbours=np.maximum.reduce([padded[0:-2,1:-1],padded[2:,1:-1],padded[1:-1,0:-2],padded[1:-1,2:]])
            front=~known&(neighbours>-999)
            diff=toe[front]-neighbours[front]
            lower[front]=neighbours[front]+np.clip(diff,-2.5,min(1,step*.22))
            known[front]=True
        levels[0,missing]=lower[missing]
        iz=np.minimum((zz/(2*scale)).astype(int),203);ix=np.minimum((xx/(2*scale)).astype(int),194)
        h=np.rint(levels[0,iz,ix]).astype('i2')+lift
        world.ground=h;wet=water[iz,ix];z,x=np.where(wet);h[z,x]-=1;world.blocks[h[z,x]+1,z,x]=world.code(WATER)
        isle=count[iz,ix]==3;z,x=np.where(isle)
        bottom=np.floor(levels[2,iz[z,x],ix[z,x]]).astype(int)+lift
        top=np.rint(levels[1,iz[z,x],ix[z,x]]).astype(int)+lift
        for y in range(int(bottom.min()),int(top.max())+1):
            k=(bottom<=y)&(y<=top);world.blocks[y,z[k],x[k]]=world.code('minecraft:andesite')
        world.blocks[top,z,x]=world.code('minecraft:grass_block')
        world.routes=[(k,6 if k=='主路' else 4,v) for k,v in data['plan']['routes'].items() if k!='逛下市']
        skip=()
        if cfg.get('street_details'):
            with np.load(market_field(region)) as f:skip=set(f['skip'].tolist())
        scenery(world,cfg,data['plan'],wall_points(cfg,data,region),skip)
    landmark_terraces(world,cfg.get('landmark_terraces',()))
    route_rows(world,scale,lift)


def landmark_terraces(world, terraces):
    """先给地标、前街和门阶共用的台地整平。压边和挡墙随各层的实际高差收口。"""
    if not terraces:
        return
    surfaces = {'paved': PAVE, 'garden': 'minecraft:grass_block'}
    stone = world.code(STONE)
    for a,b,A,B,y,_ in terraces:
        patch = world.ground[b:B,a:A]
        for v,u in zip(*np.nonzero(patch>y)):
            world.blocks[y+1:patch[v,u]+1,b+v,a+u] = 0
        patch[:] = y
    low = np.asarray(Image.fromarray(world.ground.astype('int32')).filter(ImageFilter.MinFilter(3)))
    for a,b,A,B,y,finish in terraces:
        slab = world.blocks[y,b:B,a:A]
        slab[:] = world.code(surfaces[finish])
        slab[[0,-1],:] = stone
        slab[:,[0,-1]] = stone
        for v,u in zip(*np.nonzero(low[b:B,a:A]<y-1)):
            x,z = a+u,b+v
            world.blocks[low[z,x]+1:y,z,x] = stone

def route(name, width, points, scale=1, lift=0):
    row=[]
    for a,b in zip(points,points[1:]):
        count=max(1,int(math.ceil(max(abs(a[0]-b[0]),abs(a[2]-b[2]))*scale)))
        for t in np.arange(count)/count:
            x,y,z=np.rint((np.array(a)*(1-t)+np.array(b)*t)*[scale,1,scale]).astype(int);y=int(y)+lift
            if not row or row[-1]!=[x,y,z]:row.append([int(x),int(y),int(z)])
    x,y,z=points[-1];row.append([round(x*scale),round(y)+lift,round(z*scale)])
    return dict(id=name,width=width,points=row)


def route_rows(world,scale,lift):
    world.route_rows=[route(*spec,scale,lift) for spec in world.routes]

def scenery(world,cfg,plan,boundary,skip=()):
    """skip 是 plan['boxes'] 中已改由街坊细木作落成的下标。"""
    s,lift=cfg['scale'],cfg['lift']
    # 从样件的像素色板选取有实际游戏模型的同材质方块。
    colors={'526064':'minecraft:deepslate_tiles','424952':'minecraft:polished_deepslate','6a4934':FRAME,
            '4e6d4b':'minecraft:spruce_leaves[persistent=true]','a09b87':PAVE,'d6ba8c':'yuanxian:manor_town_warm_plaster',
            '9e7650':'minecraft:spruce_planks','ad4437':'yuanxian:market_awning_red','28757c':'yuanxian:market_awning_teal',
            '69833b':'minecraft:oak_leaves[persistent=true]','ecb251':LAMP,'94816e':STONE,'343336':'minecraft:polished_blackstone',
            '5a9ca8':'minecraft:cyan_stained_glass','ded19c':'minecraft:smooth_sandstone','996c95':'minecraft:purple_wool'}
    rgb=lambda c:np.array(tuple(bytes.fromhex(c)))
    known=list(colors);palette={c:colors[min(known,key=lambda k:np.sum((rgb(k)-rgb(c))**2))] for *_,c,a in plan['boxes']}
    for c in ('a79e85','a49d87','aca38d'):palette[c]=PAVE
    for c in ('a67c4d',):palette[c]='minecraft:spruce_planks'
    # 这些色号专属于整城稿 build.py 里的树干和树冠；浮岛根须、廊柱及盆栽另用材质。
    foliage={'365c49','456948','4c7053','466a53','507656','5a7c59',
             'be9ca2','ccafb3','aa8f9b','68905b','769065','8a9e6a'}
    # 灵岳城墙向墙心两侧各扩一格。树根再向城内让出树干和枝叶的位置，整棵树随树根取舍。
    inside = enclosed_columns(world.w,world.d,boundary)
    tree_sites = np.asarray(Image.fromarray(inside.astype('uint8')).filter(ImageFilter.MinFilter(7)), bool)
    trees=[]
    boxes=scenery_boxes([b for i,b in enumerate(plan['boxes']) if i not in skip],tree_sites,
                        lambda b: b[6]=='645741',lambda b: b[6] in foliage,scale=s,trees=trees)
    for x,y,z,w,h,d,col,angle in boxes:
        state=palette[col]
        if min(w,h,d)<.2 and max(w,h,d)<.85:continue
        world.box((x+w/2)*s,y+lift,(z+d/2)*s,w*s,h,d*s,state,angle)
    for tree in trees:
        if len(tree)>1:
            color=tree[1][6]
            wood='cherry' if color in ('be9ca2','ccafb3','aa8f9b') else 'oak' if color in ('68905b','769065','8a9e6a') else 'spruce'
            boxed_tree(world,tree,s,lift,wood)

def public_path(world,start,end,width=3):
    """铺设连续的逐格台阶，沿用开敞地段现有的表面高程。"""
    x0,y0,z0=start;x1,y1,z1=end
    n=max(abs(x1-x0),abs(z1-z0),1)
    for i in range(n+1):
        t=i/n;x=round(x0+(x1-x0)*t);y=round(y0+(y1-y0)*t);z=round(z0+(z1-z0)*t)
        for u in range(x-width//2,x+width//2+1):
            for v in range(z-width//2,z+width//2+1):
                if 0<=u<world.w and 0<=v<world.d:
                    world.blocks[max(0,y-1):y+1,v,u]=world.code(PAVE)
                    world.blocks[y+1:y+4,v,u]=0
                    if world.ground[v,u]>y:world.ground[v,u]=y
