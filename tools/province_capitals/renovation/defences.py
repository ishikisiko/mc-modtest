"""闭合墙线、随地势分台的山楼和与真实绞盘共用的门洞。"""
from itertools import product
import json
import numpy as np
from PIL import Image,ImageDraw
from qianji.runtime_export import sign_payload
from . import corner_tower, gate_gallery, lingyue_gate, lingyue_wall, northern_gate
from .gate_fittings import Panel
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
    enclosed=enclosed_columns(world.w,world.d,points)
    for a,b,A,B in plots:
        if not enclosed[b:B,a:A].all():raise ValueError(('城防线须包住地块',region,[a,b,A,B]))
    # 北原与四城的巡道和角台由整城稿给出；东荒、灵岳从墙线起砌。
    culverts={}
    if region=='lingyue':
        towers=[(round(x*sc),round(z*sc)) for x,z in cfg['towers']]
        (_,px,pz,_,grade),=cfg['gates']
        gate=(round(px*sc),grade+lift,round(pz*sc))
        wall=lingyue_gate.BASE
        crown=crown_heights(world.ground,wall_centers(points),None,gate=gate)
        mask=crown>0
        lingyue_wall.build(world,crown,enclosed,gate,towers,corner_tower.RING)
        for x,z in towers:
            corner_tower.build(world,x,z,crown,enclosed,lingyue=True)
    else:
        image=Image.new('L',(world.w,world.d))
        ImageDraw.Draw(image).line(points,fill=1,width=3,joint='curve')
        mask=np.array(image,bool)
        wall=gate_gallery.STONE if region=='donghuang' else cfg['masonry']['body']
    if region=='donghuang':
        # 东荒以较低陆门的铺地标高作为平地墙的起算面。
        towers=[(x,z) for x,_,z in data['wall']['towers_xyz']]
        flat_grade = min(row[-1] for row in cfg['gates']) + lift
        culverts=build_donghuang_wall(world,data,points,towers,mask,wall,enclosed,flat_grade)
    entries=[];passages=[];cores=[]
    world.gate_panels=[]
    world.gate_approaches=[]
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
        if gid=='lingyue':
            materials.update(stone=lingyue_gate.BRICK,cut=lingyue_gate.TRIM)
        elif gid=='donghuang-south':
            for x,y,z,w,h,d,mat in g['boxes']:
                world.box(*point(x,y+1,z),w,h,d,materials[mat])
            py=round(g['plaque'][1])+1;pz=min(round(g['plaque'][2]), world.d-cz-2 if sign==1 else cz-1)
            backing=point(0,py,pz);label=tuple(point(0,py,pz+1))
            world.set(*backing,FRAME);world.set(*label,'minecraft:dark_oak_wall_sign[facing='+facing+',waterlogged=false]')
            world.entities[label]={'block':'minecraft:dark_oak_wall_sign','payload':sign_payload(g['name'])}
        elif region=='donghuang':
            materials.update(stone=wall,cut=gate_gallery.block('polished_andesite'))
        else:
            materials.update(stone=wall,cut=cfg['masonry']['cap'])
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
                world.set(u,floor+high+1,b,materials['cut'])
            u,_,b=point(side*(width+1),0,plane)
            world.blocks[min(int(world.ground[b,u])+1,floor+1):floor+high+1,b,u]=world.code(materials['cut'])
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
                else:world.set(u,v,b,materials['cut'])
        # 四城门脸已有细木作券石和灯架，实心门槽退进石券里，不遮住两侧的收边。
        if detailed or gid=='donghuang-south':
            front = depth if detailed else depth+3
            for side in (-1,1):
                for dx in (half+1,half+2):
                    for dz in range(plane-1,front):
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
            panel=point(0,lingyue_gate.DECK,lingyue_gate.FRONT+1)
            world.gate_panels.append(Panel(panel,facing,g['name'],7))
        elif gid=='donghuang-south':
            gate_gallery.apply(world,point,label,backing,cores[-1],passages[-1],plane)
            for dx,dy in product(range(-5,6),range(12,15)):
                world.set(*point(dx,dy,gate_gallery.FRONT-1),FRAME)
            world.gate_panels.append(Panel(point(0,12,gate_gallery.FRONT),facing,g['name'],8,recess=1))
        elif not detailed:
            northern_gate.build(world,point,g,materials,plane,facing)
            world.gate_panels.append(Panel(point(0,northern_gate.DECK,depth+1),facing,g['name'],half+3))
        # 门外有高差时，把城门至城域边缘的横排交给街道定坡，保留门楼的两侧挡墙。
        if floor!=outside[1]:
            approach = [[cx,int(world.ground[z,cx]),z] for z in range(outer[2],endz+sign,sign)]
            world.gate_approaches.append(dict(id=gid,width=passages[-1]['width'],points=approach))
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
    return models

def wall_centers(points):
    center=[]
    for (x,z),(X,Z) in zip(points,points[1:]):
        n=max(abs(X-x),abs(Z-z))
        for j in range(n):
            k=(round(x+(X-x)*j/n),round(z+(Z-z)*j/n))
            if not center or k!=center[-1]:center.append(k)
    return center


def crown_heights(ground, center, flat_grade, *, gate=None):
    # 东荒只取墙心 3×3 里的最高地面，避免崖顶标高延伸到谷底。其他城保留巡道的逐格收坡。
    radius=1 if flat_grade is not None else 3
    heights=np.array([int(ground[max(0,z-radius):z+radius+1,max(0,x-radius):x+radius+1].max())+WALL_HEIGHT
                      for x,z in center])
    if flat_grade is None:
        return lingyue_wall.terraces(ground,center,heights,gate)
    heights=np.maximum(heights,flat_grade+WALL_HEIGHT)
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


def build_donghuang_wall(world,data,points,towers,mask,wall,enclosed,flat_grade):
    center=wall_centers(points)
    crown=crown_heights(world.ground,center,flat_grade)
    centers=set(center)
    surfaces=culvert_surfaces(world,mask & data['field']['water'])
    body=world.code(wall)
    for z,x in zip(*np.where(mask)):
        y=int(world.ground[z,x]);top=int(crown[z,x])
        if not top:raise ValueError(f'东荒墙列离墙心过远：{x}, {z}')
        top=max(top,y+2)
        if (z,x) in surfaces and not y < surfaces[z,x] <= top-2:
            raise ValueError(f'东荒水洞没有留出水孔和上部砌体：{x}, {z}')
        world.blocks[y+1:top,z,x]=body
        if (z,x) not in surfaces:
            world.set(x,y+1,z,gate_gallery.block('deepslate_bricks'))
        world.set(x,top,z,PAVE if (z,x) in surfaces else gate_gallery.block('polished_andesite'))
        if (x,z) not in centers and not enclosed[z,x] and (x+z)%4<2:world.set(x,top+1,z,wall)
    for x,z in towers:
        corner_tower.build(world,x,z,crown,enclosed)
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
