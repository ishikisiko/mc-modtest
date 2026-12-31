"""Pixel materials, modeled fruits and the complete Minecraft wood family.

vanilla_templates.json contains unmodified 1.21.1 blockstate/model templates.
Only generic Minecraft geometry is reused; all Ningyuan textures are authored here.
"""
from __future__ import annotations
import json
from pathlib import Path
from itertools import groupby
from tools.gen_alchemy_assets import Canvas, FRUITS, png
from tools.gen_spirit_crops import BLOCK_ITEM_DISPLAY
from tools.item_icons import rows as item_rows
from tools.namespace_migration import tag_values
from tools.ningyuan_tree.sanctuaries import layouts

ROOT=Path(__file__).resolve().parents[2]
RES=Path('src/main/resources')
ASSET=RES/'assets/yuanxian'
DATA=RES/'data'
NAMES={
 'ningyuan_log':'凝元原木','ningyuan_wood':'凝元木','stripped_ningyuan_log':'去皮凝元原木',
 'stripped_ningyuan_wood':'去皮凝元木','ningyuan_planks':'凝元木板','ningyuan_stairs':'凝元木楼梯',
 'ningyuan_slab':'凝元木台阶','ningyuan_fence':'凝元木栅栏','ningyuan_fence_gate':'凝元木栅栏门',
 'ningyuan_door':'凝元木花格门','ningyuan_trapdoor':'凝元木花格活板门','ningyuan_button':'凝元木按钮',
 'ningyuan_pressure_plate':'凝元木压力板','ningyuan_sapling':'一境凝元树苗','ningyuan_leaves':'凝元树叶',
 'ningyuan_root':'凝元树根','ningyuan_blossom':'凝元垂花',
 'ningyuan_white_leaves':'白花凝元树叶','ningyuan_gold_leaves':'金花凝元树叶','ningyuan_violet_leaves':'紫花凝元树叶',
 'ningyuan_sapling_2':'二境凝元树苗','ningyuan_sapling_3':'三境凝元树苗',
 'ningyuan_embryo':'一境凝元胚芽','ningyuan_embryo_2':'二境凝元胚芽','ningyuan_embryo_3':'三境凝元胚芽',
 'ningyuan_fruit_cluster':'凝元挂果枝','potted_ningyuan_sapling':'凝元树苗盆栽',
 'ningyuan_sign':'凝元木告示牌','ningyuan_wall_sign':'壁挂凝元木告示牌',
 'ningyuan_hanging_sign':'悬挂式凝元木告示牌','ningyuan_wall_hanging_sign':'壁挂悬挂式凝元木告示牌',
 'ningyuan_boat':'凝元木船','ningyuan_chest_boat':'凝元木运输船','ningyuan_fertilizer':'培元肥',
 'ningyuan_lattice':'凝元木嵌玉花格','jade_tree_pool_border':'青玉树池边石','ningyuan_fruit_lantern':'凝元果灯',
}
ART=Path(__file__).parent/'art'
CROWNS=('ningyuan_white_leaves','ningyuan_gold_leaves','ningyuan_violet_leaves')
SAPLINGS=('ningyuan_sapling','ningyuan_sapling_2','ningyuan_sapling_3')
EMBRYOS=('ningyuan_embryo','ningyuan_embryo_2','ningyuan_embryo_3')
NO_ITEM={'ningyuan_root','ningyuan_blossom','potted_ningyuan_sapling','ningyuan_wall_sign','ningyuan_wall_hanging_sign'}
NON_BLOCK={*EMBRYOS,'ningyuan_boat','ningyuan_chest_boat','ningyuan_fertilizer'}
LOGS=['ningyuan_log','ningyuan_wood','stripped_ningyuan_log','stripped_ningyuan_wood']
def encoded(value):return (json.dumps(value,ensure_ascii=False,indent=2)+'\n').encode()
def color(base,n=0,alpha=255):return tuple(max(0,min(255,c+n)) for c in base)+(alpha,)
def noise(x,y):return (x*17+y*31+x*y*7)%13-6

def material(kind,size=32):
    rows=[]
    for y in range(size):
        row=[]
        for x in range(size):
            u,v=x%32,y%32;n=noise(x,y);alpha=255
            if kind in ('end','stripped_end'):
                ring=max(abs(u-15.5),abs(v-15.5));base=(172,148,103)
                n+=-22 if int(ring)%4==0 else 5
                if kind=='end' and ring>12:base=(80,75,61);n-=5
            elif kind=='stripped':
                base=(172,150,108);n+=(u%6-3)*2
            elif kind=='planks':
                base=(161,143,106);n+=-28 if v%8==0 else 9 if v%8==1 else -8 if (u+(v//8%2)*16)%32==0 else 0
                if (u*3+v)%17==0:n-=8
            elif kind in ('leaf_blade','leaf_blade_2','leaf_blade_3'):
                base={'leaf_blade':(68,118,76),'leaf_blade_2':(45,118,84),'leaf_blade_3':(48,106,106)}[kind]
                if kind!='leaf_blade' and abs(u-v)<5:
                    base=(225,174,61) if kind=='leaf_blade_2' else (203,145,211)
                n+=10 if abs(u-v)<2 else -9 if u>v+10 else 0
            elif kind in ('door_top','door_bottom','trapdoor','lattice'):
                base=(145,124,84)
                border=u<3 or u>28 or v<3 or v>28
                if kind=='door_bottom':
                    base=(158,139,98);n+=-14 if u in (4,27) or v in (5,26) else 0
                    if 10<u<21 and 10<v<21 and abs(u-15.5)+abs(v-15.5)<6:base=(81,130,112)
                    if u>25 and v<5:base=(101,82,48);n=12
                elif not border:
                    alpha=255 if (u+v)%12 in (0,1) or (u-v)%12 in (0,1) else 0
                else:n-=14
                if kind=='lattice' and (u in (2,3,28,29) or v in (2,3,28,29)):base=(73,121,103)
            elif kind=='jade':
                base=(83,137,123);n+=12 if u in (1,2,29,30) or v in (1,2,29,30) else -12 if u in (0,31) or v in (0,31) else 0
                if (u+v*2)%37==0:n+=14
            elif kind=='jade_side':
                base=(68,112,101);n+=15 if v in (0,1,14,15,30,31) else -8 if v in (3,18) else 0
            elif kind=='bronze':
                base=(112,91,51);n+=20 if v in (2,3) else -15 if u%8==0 else 0
            elif kind=='bud':base=(166,190,135);n+=14 if v<12 else -10
            elif kind=='soil':base=(72,57,39)
            else:raise ValueError(kind)
            row.append(color(base,n,alpha))
        rows.append(row)
    return rows

def entity_texture(width,height,hanging=False,boat=False):
    rows=[]
    for y in range(height):
        row=[]
        for x in range(width):
            base=(160,141,101);n=noise(x,y)
            n+=-19 if y%8==0 else 5 if y%8==1 else (x%5-2)
            # Quiet celadon edging and bronze fasteners, also visible on oars and sign chains.
            if y in (0,1,14,15):base=(67,115,102)
            if x%24 in (1,2) and y%16 in (3,4):base=(121,99,54);n=10
            if hanging and x>=32 and y<16:base=(111,93,57)
            row.append(color(base,n))
        rows.append(row)
    return rows

def embryo_icon(tier):
    # A short grafting scion with one, two or three opening buds.
    dark, green, vein, bud, light = (
        ((44,84,55),(98,144,67),(186,213,112),(184,219,161),(248,250,209)),
        ((22,78,61),(43,132,87),(143,197,97),(230,145,34),(255,235,117)),
        ((22,65,71),(34,119,119),(124,190,166),(168,97,196),(248,199,255)),
    )[tier-1]
    c=Canvas()
    c.line(8,25,19,9,(88,47,31),3)
    c.line(8,25,19,9,(181,117,63))
    c.line(8,25,10,27,(238,193,113))
    c.poly([(15,17),(9,15),(5,11),(4,5),(11,7),(15,11)],dark)
    c.poly([(14,15),(9,12),(5,6),(11,8),(14,11)],green)
    c.line(6,7,14,15,vein)
    c.poly([(13,21),(18,16),(28,15),(25,21),(19,23)],dark)
    c.poly([(14,20),(20,16),(27,16),(22,20)],green)
    c.line(16,20,25,17,vein)
    for x,y in [(21,7),(24,12),(16,6)][:tier]:
        c.line(17,15,x,y,dark,2)
        c.ellipse(x,y+1,3,4,dark)
        c.ellipse(x,y,2,3,bud)
        c.line(x-1,y-1,x,y-3,light)
        c.put(x,y,light)
    c.outline((31,40,35))
    return c.rows

def box(a,b,texture,uv=None):
    return {'from':list(a),'to':list(b),'faces':{side:{'texture':'#'+texture,'uv':uv or [0,0,16,16]} for side in ('up','down','north','south','east','west')}}
def model(elements,textures=None):
    return {'parent':'minecraft:block/block','render_type':'minecraft:cutout','ambientocclusion':True,
            'textures':textures or {k:f'yuanxian:block/ningyuan_{k}' for k in ('bark','leaves','leaf_blade','fruit_low','fruit_high','bud','bronze','jade','soil')},
            'elements':elements}


# 每段从梗部往下排列，单位为模型像素，等宽的相邻段共用同一组方块。
FRUIT_PROFILES = {
    (1, False): (4, 6, 7, 7, 7, 6, 4),
    (1, True): (5, 7, 8, 8, 7, 6, 4.5, 3, 1.5),
    (2, False): (3, 4.5, 4.5, 3, 5, 6.5, 7.5, 7.5, 6.5, 4),
    (2, True): (5, 7, 8.5, 8.5, 8.5, 8.5, 7.5, 5),
    (3, False): (2.5, 3.5, 4.5, 5.5, 6.5, 6.5, 6.5, 5.5, 4.5, 3, 1.5),
    (3, True): (3, 5, 6.5, 7, 7, 6.5, 5, 4, 2),
}


def fruit_body(widths):
    span = max(widths)
    parts = []

    # 跨过棱角的面共用同一张展开的果皮，果纹不会在每层重新开始。
    def uv(pos):
        return round(8 + (pos-8)*16/span, 3)

    def strip(x0, z0, x1, z1):
        part = box((x0, 12-end, z0), (x1, 12-start, z1), 'skin')
        top = round(start*16/len(widths), 3)
        bottom = round(end*16/len(widths), 3)
        part['faces']['north']['uv'] = [uv(16-x1), top, uv(16-x0), bottom]
        part['faces']['south']['uv'] = [uv(x0), top, uv(x1), bottom]
        part['faces']['east']['uv'] = [uv(16-z1), top, uv(16-z0), bottom]
        part['faces']['west']['uv'] = [uv(z0), top, uv(z1), bottom]
        part['faces']['up']['uv'] = [uv(x0), top, uv(x1), top+.5]
        part['faces']['down']['uv'] = [uv(x0), bottom-.5, uv(x1), bottom]
        parts.append(part)

    start = 0
    for width, band in groupby(widths):
        end = start + len(list(band))
        lo, hi = 8-width/2, 8+width/2
        cut = 1 if width >= 4 else 0
        strip(lo, lo+cut, hi, hi-cut)
        if cut:
            strip(lo+cut, lo, hi-cut, lo+cut)
            strip(lo+cut, hi-cut, hi-cut, hi)
        start = end
    return parts


def ripe_fruit(tier, enriched):
    parts = fruit_body(FRUIT_PROFILES[tier, enriched])
    parts.append(box((7.6, 12.7 if enriched else 12, 7.6), (8.4, 16, 8.4), 'bark'))
    # 两片萼叶沿果梗错开高度。
    for side in (-1, 1):
        x = 8 + side * 1.75
        z = 8 - side * 1.1
        y = 12.25 if side == 1 else 13
        parts.append(box((x-2, y, z-1.2), (x+2, y+.7, z+1.2), 'trim', [0,0,15,4]))
        parts.append(box((x+side*2-.85, y+.7, z-.85), (x+side*2+.85, y+1.25, z+.85), 'trim', [5,0,16,3]))
    if enriched:
        parts.append(box((7, 12, 7), (9, 12.7, 9), 'trim', [1,4,15,8]))

    def petals(offset, width, depth, y0, y1, uv):
        for side in (-1, 1):
            mid = 8+side*offset
            parts.append(box((8-width/2, y0, mid-depth/2), (8+width/2, y1, mid+depth/2), 'trim', uv))
            parts.append(box((mid-depth/2, y0, 8-width/2), (mid+depth/2, y1, 8+width/2), 'trim', uv))

    if tier == 2 and enriched:
        petals(1.15, 1.25, 1, 3, 4, [2,4,10,8])
        petals(1.6, 1, .6, 2.45, 3, [1,6,8,8])
    elif tier == 3 and not enriched:
        petals(1.75, 1.75, 1.5, 10.75, 12.1, [1,8,15,10])
        petals(2.55, 1.25, 1, 9.5, 10.75, [3,9,13,12])
    elif tier == 3:
        petals(4.9, 1.5, 1.25, 7.25, 8.75, [2,12,14,13.5])
        petals(4, 2.8, 2.6, 5.95, 7.25, [0,13,16,14.5])
        petals(3.55, 3.5, 2.5, 4.5, 5.95, [0,14,16,15.5])
        petals(2.7, 3, 2, 3.5, 4.5, [1,15,15,16])
    return parts


def fruit_model(age, enriched, tier=1):
    if age == 2:
        skin = 'fruit_high' if enriched else 'fruit_low'
        if tier > 1:
            skin += f'_{tier}'
        return model(ripe_fruit(tier, enriched), {
            'particle': 'yuanxian:block/ningyuan_' + skin,
            'skin': 'yuanxian:block/ningyuan_' + skin,
            'bark': 'yuanxian:block/ningyuan_bark',
            'trim': 'yuanxian:block/ningyuan_fruit_trim',
        })
    elements=[box((7.6,11,7.6),(8.4,16,8.4),'bark'),
              box((5,12,7),(8,12.4,10),'leaves'),box((8,13,6),(11,13.4,9),'leaves')]
    if age==0:
        elements += [box((6.6,9,6.6),(9.4,11,9.4),'bud'),box((7.3,8.6,7.3),(8.7,9.2,8.7),'bronze' if enriched else 'bud')]
    else:
        elements += [box((6,8,6),(10,10,10),'fruit_low'),box((7,7,7),(9,11,9),'fruit_low'),
                     box((7,11,7),(9,11.3,9),'leaves')]
    result=model(elements);result['textures']['particle']='yuanxian:block/ningyuan_leaves'
    return result


def fruit_resources(put):
    variants = {}
    bounds = []
    for tier in range(1, 4):
        by_grade = []
        for enriched in (False, True):
            grade = 'high' if enriched else 'low'
            stages = []
            for age in range(3):
                name = f'ningyuan_fruit_{age}_{grade}'
                if age == 2 and tier > 1:
                    name += f'_tier_{tier}'
                fruit = fruit_model(age, enriched, tier)
                if tier == 1 or age == 2:
                    put(ASSET / f'models/block/{name}.json', fruit)
                    state = f'age={age},enriched={str(enriched).lower()}'
                    if age == 2:
                        state += f',tier={tier}'
                    variants[state] = {'model': 'yuanxian:block/' + name}
                parts = fruit['elements']
                stages.append([min(part['from'][i] for part in parts) for i in range(3)] +
                              [max(part['to'][i] for part in parts) for i in range(3)])
            by_grade.append(stages)
        bounds.append(by_grade)
    put(ASSET / 'blockstates/ningyuan_fruit_cluster.json', {'variants': variants})
    return bounds


def sapling_model():
    elements=[box((7.65,0,7.65),(8.35,10.5,8.35),'bark')]
    for y,length,axis in ((3.5,4.3,'x'),(6.7,3.5,'z'),(9.3,2.5,'x')):
        for sign in (-1,1):
            for i,width in enumerate((1.3,2.2,.8)):
                lo,hi=sorted((sign*length*i/3,sign*length*(i+1)/3))
                a=(8+lo,y,8-width/2) if axis=='x' else (8-width/2,y,8+lo)
                b=(8+hi,y+.35,8+width/2) if axis=='x' else (8+width/2,y+.35,8+hi)
                e=box(a,b,'leaf_blade');e['rotation']={'origin':[8,y,8],'axis':'z' if axis=='x' else 'x','angle':sign*(22.5 if axis=='x' else -22.5),'rescale':False};elements.append(e)
    result=model(elements);result['textures']['particle']='yuanxian:block/ningyuan_leaves';return result
def potted_model():
    pot=json.loads((Path(__file__).parent/'flower_pot_template.json').read_text());elements=pot['elements']
    for e in sapling_model()['elements']:
        e=dict(e);e['from']=[(v-8)*.65+8 if i!=1 else v*.65+6 for i,v in enumerate(e['from'])]
        e['to']=[(v-8)*.65+8 if i!=1 else v*.65+6 for i,v in enumerate(e['to'])]
        if 'rotation' in e:
            rot=dict(e['rotation']);rot['origin']=[(v-8)*.65+8 if i!=1 else v*.65+6 for i,v in enumerate(rot['origin'])];e['rotation']=rot
        elements.append(e)
    result=model(elements);result['textures'].update({k:'minecraft:'+v for k,v in pot['textures'].items()});return result
def lantern_model(hanging=False):
    elements=[box((5.5,0,5.5),(10.5,1,10.5),'bronze'),box((6,1,6),(10,2,10),'bronze'),
              box((5.5,2,5.5),(10.5,3.5,10.5),'jade'),box((4.5,3.5,4.5),(11.5,8.5,11.5),'jade'),
              box((5.5,8.5,5.5),(10.5,10,10.5),'jade'),box((5,10,5),(11,11,11),'bronze'),
              box((6,11,6),(10,12,10),'jade'),box((7,12,7),(9,12.5,9),'bronze')]
    for side in range(4):
        for y0,y1,edge in ((2,3.5,5),(3.5,8.5,4),(8.5,10,5)):
            a,b=((edge,y0,7.6),(edge+.6,y1,8.4)) if side==0 else ((15.4-edge,y0,7.6),(16-edge,y1,8.4)) if side==1 else ((7.6,y0,edge),(8.4,y1,edge+.6)) if side==2 else ((7.6,y0,15.4-edge),(8.4,y1,16-edge))
            elements.append(box(a,b,'bronze'))
    if hanging:elements.extend([box((7.4,12.5,7.4),(8.6,16,8.6),'bronze')])
    else:elements.extend([box((6.8,12.5,7.5),(7.5,15,8.5),'bronze'),box((8.5,12.5,7.5),(9.2,15,8.5),'bronze'),box((6.8,14.5,7.5),(9.2,15.2,8.5),'bronze')])
    result=model(elements);result['textures']['particle']='yuanxian:block/ningyuan_bronze';return result

def validate_growth(rules):
    tiers = rules['tiers']
    if rules['schema'] != 5 or len(tiers) != 3 or 'mature_fruit_chance' in rules['worldgen']:
        raise ValueError('野生凝元果成熟概率须分三境配置')
    growth = rules['growth']
    for chance in [growth['basic_herb_bonemeal_success'],
                   *(tier[key] for tier in tiers for key in ('bonemeal_success', 'mature_fruit_chance'))]:
        if type(chance) not in (int, float) or not 0 <= chance <= 1:
            raise ValueError('生长概率应在 0 到 1 之间')
    if any(tier['mature_fruit_chance'] for tier in tiers[1:]):
        raise ValueError('二、三境野树生成时只能挂花芽或未熟果')
    if any(not tier.get('guardian') for tier in tiers):
        raise ValueError('每一境野树都需要配置守兽')
    if ['elite_scale' in tier for tier in tiers] != [False, True, True]:
        raise ValueError('仅二境、三境野树配置精英守兽')
    # Two advances, three random positions per 16³ section each game tick.
    interval = growth['fruit_tick_chance']
    if type(interval) is not int or not 24000 <= 2 * interval * 4096 / 3 <= 48000:
        raise ValueError('默认随机刻速度下，挂果枝平均一至两个游戏日成熟')

def outputs(rename_namespace_from=None):
    rules=json.loads((ROOT/RES/'data/yuanxian/orchard/rules.json').read_text());out={}
    validate_growth(rules)
    def put(path,value):out[path]=encoded(value)
    def rename(s):
        return s.replace('minecraft:block/stripped_oak','yuanxian:block/stripped_ningyuan').replace('minecraft:block/potted_oak','yuanxian:block/potted_ningyuan').replace('minecraft:block/oak','yuanxian:block/ningyuan').replace('minecraft:block/iron_bars','yuanxian:block/ningyuan_lattice').replace('"block/iron_bars"','"yuanxian:block/ningyuan_lattice"')
    templates=json.loads((Path(__file__).parent/'vanilla_templates.json').read_text())
    for path,obj in templates.items():
        target=path.replace('assets/minecraft/','assets/yuanxian/').replace('oak','ningyuan').replace('iron_bars','ningyuan_lattice')
        obj=json.loads(rename(json.dumps(obj)))
        if '/models/' in path:
            obj['render_type']='minecraft:cutout' if any(k in path for k in ('door','sapling','leaves','iron_bars')) else 'minecraft:solid'
        put(RES/target,obj)
    textures={'ningyuan_log':'bark','ningyuan_log_top':'end','stripped_ningyuan_log':'stripped','stripped_ningyuan_log_top':'stripped_end',
              'ningyuan_planks':'planks','ningyuan_leaves':'leaves','ningyuan_door_top':'door_top','ningyuan_door_bottom':'door_bottom',
              'ningyuan_trapdoor':'trapdoor','ningyuan_lattice':'lattice','ningyuan_lattice_top':'lattice'}
    textures.update({f'ningyuan_{k}':k for k in ('bark','leaf_blade','bud','bronze','jade','jade_side','soil')})
    for name in (*FRUITS, 'ningyuan_fruit_trim'):
        out[ASSET / f'textures/block/{name}.png'] = (ART / (name.removeprefix('ningyuan_') + '.png')).read_bytes()
    for name,kind in textures.items():
        art=ART/f'{kind}.png'
        out[ASSET/f'textures/block/{name}.png']=art.read_bytes() if art.exists() else png(material(kind))
    for name in (*CROWNS,'ningyuan_blossom','ningyuan_blossom_tip'):
        out[ASSET/f'textures/block/{name}.png']=(ART/(name.removeprefix('ningyuan_')+'.png')).read_bytes()
        if name in CROWNS:
            put(ASSET/f'blockstates/{name}.json',{'variants':{'':{'model':'yuanxian:block/'+name}}})
            put(ASSET/f'models/block/{name}.json',{'parent':'minecraft:block/cube_all','render_type':'minecraft:cutout_mipped','textures':{'all':'yuanxian:block/'+name}})
        else:
            put(ASSET/f'models/block/{name}.json',{'parent':'minecraft:block/cross','render_type':'minecraft:cutout','textures':{'cross':'yuanxian:block/'+name}})
    put(ASSET/'blockstates/ningyuan_blossom.json',{'variants':{
        'tip=true':{'model':'yuanxian:block/ningyuan_blossom_tip'},'tip=false':{'model':'yuanxian:block/ningyuan_blossom'}}})
    # The root uses the same log/wood faces as the approved trunk, with no additional mesh.
    roots={f'tier={tier}':{'model':'yuanxian:block/ningyuan_log'} for tier in (1,3)}
    for form in range(8):
        roots[f'tier=2,form={form}']={'model':'yuanxian:block/ningyuan_wood','x':90,'y':90 if form%2==0 else 0}
    put(ASSET/'blockstates/ningyuan_root.json',{'variants':roots})
    for tier,name in enumerate(SAPLINGS[1:],2):
        tex=f'ningyuan_leaf_blade_{tier}'
        out[ASSET/f'textures/block/{tex}.png']=png(material(f'leaf_blade_{tier}'))
        put(ASSET/f'blockstates/{name}.json',{'variants':{'':{'model':'yuanxian:block/'+name}}})
        put(ASSET/f'models/block/{name}.json',{'parent':'yuanxian:block/ningyuan_sapling','textures':{'leaf_blade':'yuanxian:block/'+tex}})
    # Untinted, cutout leaves preserve the agreed palette in every biome.
    put(ASSET/'models/block/ningyuan_leaves.json',{'parent':'minecraft:block/cube_all','render_type':'minecraft:cutout_mipped','textures':{'all':'yuanxian:block/ningyuan_leaves'}})
    put(ASSET/'models/block/ningyuan_sapling.json',sapling_model());put(ASSET/'models/block/potted_ningyuan_sapling.json',potted_model())
    lattice_textures={'wood':'yuanxian:block/ningyuan_planks','jade':'yuanxian:block/ningyuan_jade','pattern':'yuanxian:block/ningyuan_lattice','particle':'yuanxian:block/ningyuan_planks'}
    put(ASSET/'models/block/ningyuan_lattice_post.json',model([box((7,0,7),(9,16,9),'wood'),box((6.9,0,6.9),(9.1,1,9.1),'jade'),box((6.9,15,6.9),(9.1,16,9.1),'jade')],lattice_textures))
    put(ASSET/'models/block/ningyuan_lattice_inventory.json',model([box((0,0,7),(16,16,9),'pattern')],lattice_textures))
    bounds = fruit_resources(put)
    for hanging in (False,True):
        put(ASSET/f'models/block/ningyuan_fruit_lantern{"_hanging" if hanging else ""}.json',lantern_model(hanging))
    put(ASSET/'blockstates/ningyuan_fruit_lantern.json',{'variants':{f'hanging={str(h).lower()}':{'model':'yuanxian:block/ningyuan_fruit_lantern'+('_hanging' if h else '')} for h in (False,True)}})
    for name,parent in [('jade_tree_pool_border','slab'),('jade_tree_pool_border_top','slab_top'),('jade_tree_pool_border_double','cube_bottom_top')]:
        put(ASSET/f'models/block/{name}.json',{'parent':'minecraft:block/'+parent,'textures':{'bottom':'yuanxian:block/ningyuan_jade_side','top':'yuanxian:block/ningyuan_jade','side':'yuanxian:block/ningyuan_jade_side'}})
    put(ASSET/'blockstates/jade_tree_pool_border.json',{'variants':{f'type={k}':{'model':'yuanxian:block/jade_tree_pool_border'+suffix} for k,suffix in [('bottom',''),('top','_top'),('double','_double')]}})
    # Item models use the same meshes as the world, plus standard block display transforms.
    special={'ningyuan_fence':'ningyuan_fence_inventory','ningyuan_button':'ningyuan_button_inventory','ningyuan_trapdoor':'ningyuan_trapdoor_bottom','ningyuan_door':None,
             'ningyuan_fruit_cluster':'ningyuan_fruit_2_low','ningyuan_lattice':'ningyuan_lattice_inventory',
             'ningyuan_sign':None,'ningyuan_hanging_sign':None,'ningyuan_boat':None,'ningyuan_chest_boat':None,'ningyuan_fertilizer':None}
    special.update(dict.fromkeys(EMBRYOS))
    for name in NAMES.keys()-NO_ITEM:
        if name in special and special[name] is None:
            texture=f'yuanxian:item/{name}'
            if name in EMBRYOS:rows=embryo_icon(EMBRYOS.index(name)+1)
            elif name=='ningyuan_door':
                # A single readable door sprite; the placed door remains a two-block lattice model.
                top=material('door_top');bottom=material('door_bottom');rows=[]
                for y in range(32):
                    rows.append([(0,0,0,0)]*8+[ (top if y<16 else bottom)[(y%16)*2][x*2] for x in range(16)]+[(0,0,0,0)]*8)
            else:rows=item_rows(name)
            out[ASSET/f'textures/item/{name}.png']=png(rows)
            put(ASSET/f'models/item/{name}.json',{'parent':'minecraft:item/generated','textures':{'layer0':texture}})
        else:
            put(ASSET/f'models/item/{name}.json',{'parent':'yuanxian:block/'+special.get(name,name),'display':BLOCK_ITEM_DISPLAY})
    for kind,w,h in [('signs',64,32),('signs/hanging',64,32),('boat',128,64),('chest_boat',128,128)]:
        out[ASSET/f'textures/entity/{kind}/ningyuan.png']=png(entity_texture(w,h,hanging='hanging' in kind,boat='boat' in kind))
    put(DATA/'yuanxian/orchard/geometry.json',{'fruit_bounds':bounds,'lantern_shapes':{str(h).lower():[e['from']+e['to'] for e in lantern_model(h)['elements']] for h in (False,True)}})
    put(DATA/'yuanxian/orchard/catalogue.json',{'blocks':sorted(NAMES.keys()-NON_BLOCK),'items':sorted(NAMES.keys()-NO_ITEM),'no_item_blocks':sorted(NO_ITEM),'owner':'tools/gen_ningyuan_tree.py'})
    loot_and_recipes(put,rules)
    tags(put,rename_namespace_from)
    for tier in range(len(SAPLINGS)+1):
        feature='ningyuan_tree' if tier==0 else f'ningyuan_tree_{tier}'
        put(DATA/f'yuanxian/worldgen/configured_feature/{feature}.json',{'type':'yuanxian:ningyuan_tree','config':{'planted_tier':tier}})
    put(DATA/'yuanxian/worldgen/placed_feature/ningyuan_tree.json',{'feature':'yuanxian:ningyuan_tree','placement':[
        {'type':'yuanxian:ningyuan_tree_sites','chance':rules['worldgen']['rarity'],
         'minimum_spacing':rules['worldgen']['minimum_spacing']},
        {'type':'minecraft:surface_water_depth_filter','max_water_depth':0},{'type':'minecraft:heightmap','heightmap':'OCEAN_FLOOR'},
        {'type':'minecraft:biome'}]})
    put(DATA/'yuanxian/neoforge/biome_modifier/ningyuan_tree.json',{'type':'neoforge:add_features','biomes':rules['worldgen']['biomes'],'features':'yuanxian:ningyuan_tree','step':'vegetal_decoration'})
    world = rules['worldgen']
    sanctuary = 'yuanxian:ningyuan_sanctuary'
    put(DATA/'yuanxian/worldgen/structure/ningyuan_sanctuary.json', {
        'type': sanctuary, 'biomes': world['biomes'], 'step': 'surface_structures',
        'terrain_adaptation': 'none', 'spawn_overrides': {},
    })
    # 交给同一套树根候选算法抽取稀有度；结构集本身不再抽第二次。
    put(DATA/'yuanxian/worldgen/structure_set/ningyuan_sanctuary.json', {
        'structures': [{'structure': sanctuary, 'weight': 1}],
        'placement': {'type': 'minecraft:random_spread', 'spacing': 1, 'separation': 0,
                      'salt': world['structure_salt'], 'exclusion_zone': {
                          'other_set': 'minecraft:villages', 'chunk_count': world['village_clearance_chunks']}},
    })
    sites = {'layouts': layouts(world['sanctuaries'])}
    out[DATA/'yuanxian/orchard/sanctuaries.json'] = (json.dumps(sites, ensure_ascii=False, separators=(',', ':')) + '\n').encode()
    zhpath=ASSET/'lang/zh_cn.json';zh=json.loads((ROOT/zhpath).read_text())
    zh['entity.yuanxian.orchard.elite']='精英·%s'
    zh['hud.yuanxian.orchard.elite_bar']='%1$s · %2$s'
    for name,label in NAMES.items():zh[('item' if name in NON_BLOCK else 'block')+'.yuanxian.'+name]=label
    for tier,sapling in enumerate(SAPLINGS,1):
        hint=f'在工作台培育成{NAMES[sapling]}。'
        if tier>1:
            hint+=f'也可右键{"一二"[tier-2]}境成年凝元树的树干下部嫁接。'
        zh[f'tooltip.yuanxian.ningyuan_embryo_{tier}']=hint
    zh.update({'tooltip.yuanxian.ningyuan_sapling':'泥土或灵土均可种植，灵土加快生长。树冠周围需留出空间。',
               'tooltip.yuanxian.ningyuan_fruit_cluster':'挂在连接原木的凝元树叶下，随树叶境界结果。成熟后右键采摘。',
               'tooltip.yuanxian.ningyuan_fertilizer':'右键未施肥的花芽，本轮结上品果；采完后恢复普通花芽。'})
    put(zhpath,zh)
    return out

def loot_and_recipes(put,rules):
    def item(name):return {'item':name if ':' in name else 'yuanxian:'+name}
    def entry(name,conditions=None,functions=None):
        row={'type':'minecraft:item','name':name if ':' in name else 'yuanxian:'+name}
        if conditions:row['conditions']=conditions
        if functions:row['functions']=functions
        return row
    def loot(name,pools):put(DATA/f'yuanxian/loot_table/blocks/{name}.json',{'type':'minecraft:block','pools':pools})
    def pool(entries,conditions=None):return {'rolls':1,'entries':entries,'conditions':conditions or [{'condition':'minecraft:survives_explosion'}]}
    def state(name,properties):return {'condition':'minecraft:block_state_property','block':'yuanxian:'+name,'properties':properties}
    def count(n,conditions=None):
        obj={'function':'minecraft:set_count','count':n}
        if conditions:obj['conditions']=conditions
        return obj
    for name in NAMES.keys()-NON_BLOCK-{*CROWNS,'ningyuan_leaves','ningyuan_fruit_cluster','potted_ningyuan_sapling','ningyuan_root','ningyuan_blossom'}:
        drop={'ningyuan_wall_sign':'ningyuan_sign','ningyuan_wall_hanging_sign':'ningyuan_hanging_sign'}.get(name,name)
        conditions=[state(name,{'half':'lower'})] if name=='ningyuan_door' else None
        functions=[count(2,[state(name,{'type':'double'})])] if name in ('ningyuan_slab','jade_tree_pool_border') else None
        loot(name,[pool([entry(drop,conditions,functions)])])
    loot('potted_ningyuan_sapling',[pool([entry('minecraft:flower_pot')]),pool([entry('ningyuan_sapling')])])
    silk={'condition':'minecraft:match_tool','predicate':{'predicates':{'minecraft:enchantments':[{'enchantments':'minecraft:silk_touch','levels':{'min':1}}]}}}
    shears={'condition':'minecraft:match_tool','predicate':{'items':'minecraft:shears'}}
    keep={'condition':'minecraft:any_of','terms':[silk,shears]}
    for name in ('ningyuan_leaves',*CROWNS):
        sticks=entry('minecraft:stick',[{'condition':'minecraft:inverted','term':keep},
            {'condition':'minecraft:table_bonus','enchantment':'minecraft:fortune','chances':[.02,.022222223,.025,.033333335,.1]}],
            [count({'type':'minecraft:uniform','min':1,'max':2})])
        loot(name,[pool([entry(name,[keep])]),pool([sticks])])
    loot('ningyuan_blossom',[])
    # There is only one root per tree. Neither Fortune nor Silk Touch affects this claim.
    player={'condition':'minecraft:entity_properties','entity':'this','predicate':{'type':'minecraft:player'}}
    buds=[]
    for tier,embryo in enumerate(EMBRYOS,1):
        for phase in ('guarded','wild'):
            buds.append(entry(embryo,[state('ningyuan_root',{'tier':str(tier),'phase':phase})]))
        if tier>1:
            buds.append(entry(embryo,[state('ningyuan_root',{'tier':str(tier-1),'phase':'grafting'})]))
    loot('ningyuan_root',[pool([entry('ningyuan_log')]),pool(buds,[player])])
    fruit_pools = []
    for tier, rule in enumerate(rules['tiers'], 1):
        for enriched, key in [('false', 'low_item'), ('true', 'high_item')]:
            ripe = state('ningyuan_fruit_cluster', {'tier': str(tier), 'age': '2', 'enriched': enriched, 'guarded': 'false'})
            fruit_pools.append(pool([entry(rule[key], [ripe], [count(rules['harvest']['count'])])]))
    loot('ningyuan_fruit_cluster', fruit_pools)
    def recipe(name,body,unlock='yuanxian:ningyuan_sapling'):
        put(DATA/f'yuanxian/recipe/{name}.json',body)
        put(DATA/f'yuanxian/advancement/recipes/ningyuan/{name}.json',{'parent':'minecraft:recipes/root',
            'criteria':{'has_ingredient':{'trigger':'minecraft:inventory_changed','conditions':{'items':[{'items':unlock}]}},'has_the_recipe':{'trigger':'minecraft:recipe_unlocked','conditions':{'recipe':'yuanxian:'+name}}},
            'requirements':[['has_ingredient','has_the_recipe']],'rewards':{'recipes':['yuanxian:'+name]}})
    def shaped(name,pattern,key,n=1,result=None):recipe(name,{'type':'minecraft:crafting_shaped','category':'building','pattern':pattern,'key':{k:(v if isinstance(v,dict) else item(v)) for k,v in key.items()},'result':{'id':'yuanxian:'+(result or name),'count':n}})
    def shapeless(name,ingredients,n=1,result=None,unlock='yuanxian:ningyuan_sapling'):recipe(name,{'type':'minecraft:crafting_shapeless','category':'misc','ingredients':[i if isinstance(i,dict) else item(i) for i in ingredients],'result':{'id':'yuanxian:'+(result or name),'count':n}},unlock)
    for tier,(embryo,sapling,rule) in enumerate(zip(EMBRYOS,SAPLINGS,rules['tiers'],strict=True),1):
        ingredients=[embryo,*rule['nursery']]
        if not 2<=len(ingredients)<=9:raise ValueError('凝元育苗配方用量超出工作台')
        shapeless(f'ningyuan_nursery_{tier}',ingredients,result=sapling,unlock='yuanxian:'+embryo)
    shapeless('ningyuan_planks',[{'tag':'yuanxian:ningyuan_logs'}],4)
    shaped('ningyuan_wood',['LL','LL'],{'L':'ningyuan_log'},3)
    shaped('stripped_ningyuan_wood',['LL','LL'],{'L':'stripped_ningyuan_log'},3)
    p='ningyuan_planks';s='minecraft:stick'
    shaped('ningyuan_stairs',['P  ','PP ','PPP'],{'P':p},4);shaped('ningyuan_slab',['PPP'],{'P':p},6)
    shaped('ningyuan_fence',['PSP','PSP'],{'P':p,'S':s},3);shaped('ningyuan_fence_gate',['SPS','SPS'],{'P':p,'S':s})
    shaped('ningyuan_door',['PP','PP','PP'],{'P':p},3);shaped('ningyuan_trapdoor',['PPP','PPP'],{'P':p},2)
    shaped('ningyuan_pressure_plate',['PP'],{'P':p});shapeless('ningyuan_button',[p])
    shaped('ningyuan_sign',['PPP','PPP',' S '],{'P':p,'S':s},3)
    shaped('ningyuan_hanging_sign',['C C','PPP','PPP'],{'P':'stripped_ningyuan_log','C':'minecraft:chain'},6)
    shaped('ningyuan_boat',['P P','PPP'],{'P':p});shapeless('ningyuan_chest_boat',['ningyuan_boat','minecraft:chest'])
    low_fruits = [tier['low_item'] for tier in rules['tiers']]
    put(DATA/'yuanxian/tags/item/ningyuan_fruits_low.json', {'replace': False, 'values': low_fruits})
    shaped('ningyuan_fruit_cluster',['SS',' F'],{'S':s,'F':{'tag':'yuanxian:ningyuan_fruits_low'}})
    shapeless('ningyuan_fertilizer',rules['fertilizer']['ingredients'],rules['fertilizer']['count'],unlock='#yuanxian:ningyuan_fruits_low')
    shaped('ningyuan_lattice',['SPS','PLP','SPS'],{'S':s,'P':p,'L':{'tag':'c:spirit_stones/low_grade'}},8)
    shaped('jade_tree_pool_border',['SSS','CLC'],{'S':'minecraft:stone_bricks','C':'minecraft:copper_ingot','L':{'tag':'c:spirit_stones/low_grade'}},6)
    shaped('ningyuan_fruit_lantern',[' C ','FLF',' C '],{'C':'minecraft:copper_ingot','F':p,'L':{'tag':'c:spirit_stones/low_grade'}})
    for log in LOGS:
        recipe(log+'_charcoal',{'type':'minecraft:smelting','category':'misc','ingredient':item(log),'result':{'id':'minecraft:charcoal'},'experience':.15,'cookingtime':200})

def tags(put,rename_namespace_from=None):
    values={
      'yuanxian:ningyuan_logs':LOGS,
      'minecraft:logs_that_burn':['#yuanxian:ningyuan_logs'], 'minecraft:logs':['#yuanxian:ningyuan_logs'],
      'minecraft:planks':['ningyuan_planks'],'minecraft:wooden_stairs':['ningyuan_stairs'],'minecraft:wooden_slabs':['ningyuan_slab'],
      'minecraft:wooden_fences':['ningyuan_fence'],'minecraft:fence_gates':['ningyuan_fence_gate'],
      'minecraft:wooden_doors':['ningyuan_door'],'minecraft:wooden_trapdoors':['ningyuan_trapdoor'],
      'minecraft:wooden_buttons':['ningyuan_button'],'minecraft:wooden_pressure_plates':['ningyuan_pressure_plate'],
      'minecraft:leaves':['ningyuan_leaves',*CROWNS],'minecraft:saplings':list(SAPLINGS),
      'minecraft:standing_signs':['ningyuan_sign'],'minecraft:wall_signs':['ningyuan_wall_sign'],
      'minecraft:ceiling_hanging_signs':['ningyuan_hanging_sign'],'minecraft:wall_hanging_signs':['ningyuan_wall_hanging_sign'],
      'minecraft:all_signs':['ningyuan_sign','ningyuan_wall_sign','ningyuan_hanging_sign','ningyuan_wall_hanging_sign'],
      'minecraft:mineable/axe':LOGS+['ningyuan_root','ningyuan_planks','ningyuan_stairs','ningyuan_slab','ningyuan_fence','ningyuan_fence_gate','ningyuan_door','ningyuan_trapdoor','ningyuan_button','ningyuan_pressure_plate','ningyuan_sign','ningyuan_wall_sign','ningyuan_hanging_sign','ningyuan_wall_hanging_sign','ningyuan_lattice'],
      'minecraft:mineable/pickaxe':['jade_tree_pool_border','ningyuan_fruit_lantern'],
      'minecraft:flower_pots':['potted_ningyuan_sapling'], 'minecraft:slabs':['jade_tree_pool_border'],
      'minecraft:bee_growables':[],
      'minecraft:replaceable_by_trees':[],
    }
    item_only={'minecraft:boats':['ningyuan_boat'],'minecraft:chest_boats':['ningyuan_chest_boat'],
               'minecraft:signs':['ningyuan_sign'],'minecraft:hanging_signs':['ningyuan_hanging_sign']}
    block_only={'minecraft:standing_signs','minecraft:wall_signs','minecraft:ceiling_hanging_signs','minecraft:wall_hanging_signs','minecraft:all_signs','minecraft:flower_pots','minecraft:bee_growables','minecraft:replaceable_by_trees','minecraft:mineable/axe','minecraft:mineable/pickaxe'}
    for kind,entries in [('block',values),('item',{**{k:v for k,v in values.items() if k not in block_only},**item_only})]:
        for key,ids in entries.items():
            namespace,path=key.split(':');target=DATA/f'{namespace}/tags/{kind}/{path}.json'
            previous=json.loads((ROOT/target).read_text()) if (ROOT/target).exists() else {'replace':False,'values':[]}
            additions=[s if ':' in s or s.startswith('#') else 'yuanxian:'+s for s in ids]
            if kind=='block' and key=='yuanxian:ningyuan_logs':
                additions.append('yuanxian:ningyuan_root')
            old=tag_values(previous['values'],rename_namespace_from)
            if key=='minecraft:replaceable_by_trees':
                old=[v for v in old if v not in ('yuanxian:ningyuan_sapling','yuanxian:ningyuan_leaves','yuanxian:ningyuan_fruit_cluster')]
            if key=='minecraft:bee_growables':
                old=[v for v in old if v!='yuanxian:ningyuan_fruit_cluster']
            previous['values']=list(dict.fromkeys(old+additions))
            put(target,previous)
