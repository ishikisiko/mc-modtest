"""闭合墙线、随地势分台的山楼和与真实绞盘共用的门洞。"""
from itertools import product
import json
import numpy as np
from PIL import Image,ImageDraw
from qianji.runtime_export import sign_payload
from . import corner_tower, gate_gallery, lingyue_gate
from .terrain import DESIGN,STONE,FRAME,PAVE,LAMP,WATER,public_path,wall_points
from province_capitals.vegetation import enclosed_columns

WALL_HEIGHT = 5


def culvert_bars(waterlogged):
    return gate_gallery.block('iron_bars', east='true', north='true', south='true', west='true',
                              waterlogged='true' if waterlogged else 'false')

def draw(world,cfg,data,region,plots):
    sc,lift=cfg['scale'],cfg['lift']
    models={r['id']:r for r in json.loads((DESIGN/'gates/gates.json').read_text())}
    detailed=cfg.get('streetscape',False)
    points=wall_points(cfg,data,region)
    if region=='donghuang':
        towers=[(x,z) for x,_,z in data['wall']['towers_xyz']]
    elif not detailed and region!='beiyuan':
        towers=[(round(x*sc),round(z*sc)) for x,z in cfg['towers']]
    enclosed=enclosed_columns(world.w,world.d,points)
    image=Image.new('L',(world.w,world.d))
    for a,b,A,B in plots:
        if not enclosed[b:B,a:A].all():raise ValueError(('城防线须包住地块',region,[a,b,A,B]))
    ImageDraw.Draw(image).line(points,fill=1,width=3,joint='curve')
    mask=np.array(image,bool);wall='yuanxian:manor_'+region+'_stone_dark'
    # 北原的巡墙道、角楼和湖闸已包含在整城体素图里；南关仍使用共用门机。
    culverts={}
    if region!='beiyuan' and not detailed:
        # 东荒以较低陆门的铺地标高作为平地墙的起算面。
        flat_grade = min(row[-1] for row in cfg['gates']) + lift if region=='donghuang' else None
        culverts=build_wall(world,data,points,towers,mask,wall,enclosed,flat_grade=flat_grade)
    entries=[];passages=[];cores=[]
    for gid,px,pz,facing,grade in cfg['gates']:
        g=models[gid];cx,cz=round(px*sc),round(pz*sc);floor=grade+lift
        sign=1 if facing=='south' else -1
        def point(x,y,z):return [cx+sign*x,floor+y,cz+sign*z]
        # 原围墙在门心的格由门台负责。内外短墙覆盖通过门洞两侧的旧走线。
        for z,x in zip(*np.where(mask)):
            if abs(x-cx)<=g['span']//2 and abs(z-cz)<12:
                world.blocks[world.ground[z,x]+1:,z,x]=0
        materials={'wood':FRAME,'flag':'yuanxian:manor_'+region+'_cloth','metal':'yuanxian:manor_town_forged_iron',
                   'cut':STONE,'trim':'yuanxian:manor_town_forged_iron','tile':'yuanxian:manor_'+region+'_roof',
                   'stone':'yuanxian:manor_'+region+'_stone','accent':wall,'lamp':LAMP}
        if not detailed:
            for x,y,z,w,h,d,mat in g['boxes']:
                world.box(*point(x,y+1,z),w,h,d,materials[mat])
        if not detailed and gid != 'lingyue':
            py=round(g['plaque'][1])+1;pz=min(round(g['plaque'][2]), world.d-cz-2 if sign==1 else cz-1)
            backing=point(0,py,pz);label=tuple(point(0,py,pz+1))
            world.set(*backing,FRAME);world.set(*label,'minecraft:dark_oak_wall_sign[facing='+facing+',waterlogged=false]')
            world.entities[label]={'block':'minecraft:dark_oak_wall_sign','payload':sign_payload(g['name'])}
        half=g['span']//2;depth=g['depth']//2
        # 绞盘每列移动九格，魔域南关较高的拱顶另用固定门楣封口。
        plane=-depth-1;high=9
        # 机关收进内墙的两个槽。门扇碰撞格从门槛至券顶连续铺满。
        # 门内外沿同一标高通过；在门身范围以外才接回原坡度。
        for zz in range(-depth-2,depth+2):
            for x in range(-half,half+1):
                u,v,b=point(x,0,zz);world.ground[b,u]=v;world.set(u,v,b,PAVE)
                if zz!=plane:world.blocks[v+1:v+g['spring']+1,b,u]=0
        offset=round(g['span']*.75+1.34)
        core=point(-offset,3,plane-2);width=g['span']
        world.set(*core,f'yuanxian:city_gate_winch[facing={facing},span={width}]')
        # 门扇退入两座石槽，背板在移动平面之后，手轮位于城内可触及的一面。
        for side in (-1,1):
            for dx in range(half+1,width+2):
                u,_,b=point(side*dx,0,plane-1)
                low=min(int(world.ground[b,u])+1,floor+1)
                world.blocks[low:floor+high+1,b,u]=world.code(materials['stone'])
                world.set(u,floor+high+1,b,STONE)
            u,_,b=point(side*(width+1),0,plane)
            world.blocks[min(int(world.ground[b,u])+1,floor+1):floor+high+1,b,u]=world.code(STONE)
        # 内侧值房及可操作的绞盘前地坪。
        if not detailed:
            hut={'donghuang-south':(4,-18),'donghuang-north':(-6,-27),'lingyue':(10,-13),'beiyuan':(-11,-15)}[gid]
            u,_,b=point(hut[0],0,hut[1]);v=int(world.ground[b,u])
            world.box(u,v,b,7,1,5,STONE)
            for end in (-1,1):world.box(u+end*3,v+1,b,1,3,5,FRAME)
            world.box(u,v+1,b-2,7,3,1,'yuanxian:manor_town_warm_plaster')
            for j in range(3):world.box(u,v+4+j,b,9-j*2,1,7-j*2,materials['tile'])
        u,v,b=core
        for i in range(3):
            world.set(u,v-3,b-sign*i,PAVE);world.ground[b-sign*i,u]=v-3
            if i:world.blocks[v-2:v+1,b-sign*i,u]=0
        gate_id='north_gate' if gid.endswith('north') else 'gate';entry=point(0,1,depth+1)
        # 用官道端点的实际高度修整靠城一段。出城后沿缓坡过渡到地图边。
        inner=point(0,0,-depth-2); outer=point(0,0,depth+1)
        endz=world.d-1 if sign==1 else 0
        distance=abs(endz-outer[2]);outside=[cx,max(floor-distance,min(floor+distance,int(world.ground[endz,cx]))),endz]
        public_path(world,outer,outside,5)
        for zz in range(min(outer[2],endz),max(outer[2],endz)+1):
            t=abs(zz-outer[2])/max(1,abs(endz-outer[2]));height=round(floor+(outside[1]-floor)*t)
            for xx in range(cx-2,cx+3):
                world.ground[zz,xx]=height;world.set(xx,height,zz,PAVE)
                world.blocks[height+1:height+5,zz,xx]=0
        # 跨江桥可能排在路线表最前；双关也各有一条自己的门街。
        primary=world.route_rows[0]['points']
        if detailed:
            primary=min((r['points'] for r in world.route_rows),key=lambda path:min(
                (x-cx)**2+(z-cz)**2 for x,_,z in path))
        goal=min((p for p in primary if (p[2]-cz)*sign <= -depth-5-abs(p[1]-floor)),key=lambda p:(p[0]-inner[0])**2+(p[2]-inner[2])**2)
        public_path(world,inner,goal,5)
        for p in primary:
            if abs(p[0]-cx)>2 or (p[2]-goal[2])*sign<0:continue
            if (p[2]-outer[2])*sign>=0:
                t=abs(p[2]-outer[2])/max(1,distance);p[1]=round(floor+(outside[1]-floor)*t)
            elif (p[2]-inner[2])*sign<0:
                t=(p[2]-inner[2])/(goal[2]-inner[2]);p[1]=round(floor+(goal[1]-floor)*t)
            else:p[1]=floor
            for u in range(cx-2,cx+3):
                world.ground[p[2],u]=p[1];world.set(u,p[1],p[2],PAVE)
                world.blocks[p[1]+1:p[1]+4,p[2],u]=0
        # 门前坡和连路完成后写入门槛与整幅碰撞面，防止铺路挖掉下排门槽。
        for x in range(-half,half+1):
            u,v,b=point(x,0,plane);world.ground[b,u]=v;world.set(u,v,b,PAVE)
        ex,ey,ez=entry;world.ground[ez,ex]=ey-1;world.set(ex,ey-1,ez,PAVE);world.blocks[ey:ey+3,ez,ex]=0
        for x in range(-half-1,half+2):
            edge=abs(x)>half
            for y in range(1,high+2):
                u,v,b=point(x,y,plane)
                if not edge and y<=high:
                    world.set(u,v,b,'yuanxian:city_gate_passage[facing='+('west' if x*sign<0 else 'east')+',fill=0]')
                else:world.set(u,v,b,STONE)
        # 两侧承重墙从实际山脚砌至门台，一端搭到沿山围墙、一端包住活动门扇。
        # 厚度两格以封住斜向的单格绕行，门槛两侧保留原定的开口尺寸。
        for side in (-1,1):
            for dx in (half+1,half+2):
                for dz in range(plane-1,depth+3):
                    u,_,b=point(side*dx,0,dz)
                    if not 0<=b<world.d:continue
                    ground=int(world.ground[b,u])
                    world.blocks[min(ground+1,floor+1):max(ground+5,floor+high+1),b,u]=world.code(materials['stone'])
        surface=[point(x,1,z) for z in range(-depth-2,depth+2) for x in range(-2,3)]
        entries.append(dict(id=gate_id,position=entry,facing=facing))
        passage_id=gate_id+('_relay_passage' if region=='donghuang' else '_entry_passage')
        passages.append(dict(id=passage_id,owner=gate_id,facing=facing,entry=entry,width=5,height=5,y=floor+1,
                             bounds=[cx-half,cz-depth-2,cx+half,cz+depth+2],surface_columns=surface))
        cores.append(dict(id=gid,controller=core,door=point(0,1,plane),span=width,height=high,facing=facing))
        if gid=='lingyue':
            lingyue_gate.build(world,point,cores[-1])
            world.gate_title=g['name']
        if gid=='donghuang-south':
            gate_gallery.apply(world,point,label,backing,cores[-1],passages[-1],plane)
        world.city['life']['places'].append(dict(id=gate_id+'_entry',kind='entry',pos=entry,block_pos=entry,building_id=gate_id,block='',capacity=1))
    if culverts:
        # 长谷北关的翼墙搭到邻近的水洞。门台完工后再开孔，保留水面上的最后一格铁栏。
        install_culverts(world,culverts,wall)
    world.city['entries'][:0]=entries
    world.city['blueprint']['public_passages']=passages
    world.city['town_wall']=dict(points=[list(p)for p in points],material=wall,height=WALL_HEIGHT)
    world.city['city_gates']=cores
    if detailed:
        world.city['water_gates']=[dict(name=name,center=[x,y,z],axis='x' if q%2 else 'z',span=span)
                                   for x,z,y,q,span,name in data['water_gates']]

def wall_centers(points):
    center=[]
    for (x,z),(X,Z) in zip(points,points[1:]):
        n=max(abs(X-x),abs(Z-z))
        for j in range(n):
            k=(round(x+(X-x)*j/n),round(z+(Z-z)*j/n))
            if not center or k!=center[-1]:center.append(k)
    return center


def crown_heights(ground, center, flat_grade):
    # 东荒只取墙心 3×3 里的最高地面，避免崖顶标高延伸到谷底。其他城保留巡道的逐格收坡。
    radius=1 if flat_grade is not None else 3
    heights=np.array([int(ground[max(0,z-radius):z+radius+1,max(0,x-radius):x+radius+1].max())+WALL_HEIGHT
                      for x,z in center])
    if flat_grade is not None:
        heights=np.maximum(heights,flat_grade+WALL_HEIGHT)
    else:
        while True:
            prev=heights;heights=np.maximum.reduce([prev,np.roll(prev,1)-1,np.roll(prev,-1)-1])
            if np.array_equal(prev,heights):break
    crown=np.zeros_like(ground)
    for (x,z),y in zip(center,heights):
        patch=crown[max(0,z-2):z+3,max(0,x-2):x+3];np.maximum(patch,y,out=patch)
    for (x,z),y in zip(center,heights):crown[z,x]=y
    return crown


def culvert_surfaces(world, wet_wall):
    """每处连片水洞取其四格范围内的最高静水格，分别确定南北河口的水位。"""
    pending=set(zip(*np.nonzero(wet_wall)))
    surfaces={}
    water=world.code(WATER)
    neighbors=tuple(product((-1,0,1),repeat=2))
    while pending:
        cells=[pending.pop()]
        for z,x in cells:
            for dz,dx in neighbors:
                pos=(z+dz,x+dx)
                if pos in pending:
                    pending.remove(pos);cells.append(pos)
        zs,xs=zip(*cells)
        area=world.blocks[:,max(0,min(zs)-4):max(zs)+5,max(0,min(xs)-4):max(xs)+5]
        levels=np.flatnonzero((area==water).any(axis=(1,2)))
        if not levels.size:
            raise ValueError(f'东荒水洞附近没有静水：{min(xs)}, {min(zs)}')
        surfaces.update(dict.fromkeys(cells,int(levels[-1])))
    return surfaces


def build_wall(world,data,points,towers,mask,wall,enclosed,*,flat_grade=None):
    center=wall_centers(points)
    crown=crown_heights(world.ground,center,flat_grade)
    centers=set(center)
    donghuang=flat_grade is not None
    surfaces=culvert_surfaces(world,mask & data['field']['water']) if donghuang else {}
    body=world.code(wall)
    for z,x in zip(*np.where(mask)):
        y=int(world.ground[z,x]);top=int(crown[z,x])
        if donghuang:
            if not top:raise ValueError(f'东荒墙列离墙心过远：{x}, {z}')
            top=max(top,y+2)
        if (z,x) in surfaces and not y < surfaces[z,x] <= top-2:
            raise ValueError(f'东荒水洞没有留出水孔和上部砌体：{x}, {z}')
        world.blocks[y+1:top,z,x]=body
        world.set(x,top,z,PAVE)
        if (x,z) not in centers and not enclosed[z,x] and (x+z)%4<2:world.set(x,top+1,z,STONE)
    for x,z in towers:
        if donghuang:
            corner_tower.build(world,x,z,crown,enclosed)
            continue
        y=int(crown[max(0,z-3):z+4,max(0,x-3):x+4].max())
        bottom=int(world.ground[max(0,z-3):z+4,max(0,x-3):x+4].min())
        world.box(x,bottom,z,5,y-bottom+1,5,wall)
        for sx in (-2,2):
            for sz in (-2,2):world.box(x+sx,y+1,z+sz,1,3,1,FRAME)
        world.box(x,y+4,z,7,1,7,STONE);world.box(x,y+5,z,5,1,5,wall)
    return surfaces


def install_culverts(world, surfaces, wall):
    body=world.ids[wall]
    dry,wet=(world.code(culvert_bars(value)) for value in (False,True))
    masonry={wall} | gate_gallery.STONE_FACES
    for (z,x),surface in surfaces.items():
        low=int(world.ground[z,x])+1
        # 只在已砌成的墙身上开孔。洞顶紧贴墙帽时，完整的墙帽方块就是洞顶。
        if (low>surface or not np.all(world.blocks[low:surface+1,z,x]==body)
                or world.states[world.blocks[surface+1,z,x]] not in masonry
                or world.states[world.blocks[surface+2,z,x]] not in masonry | {PAVE}):
            raise ValueError(f'东荒水洞与非墙身方块重合或缺少洞顶：{x}, {z}')
        world.blocks[low:surface+1,z,x]=wet
        world.blocks[surface+1,z,x]=dry
