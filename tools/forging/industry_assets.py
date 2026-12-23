"""工坊物品、六种机体分段和可跨工位使用的原版配方。"""
import json
import math

from tools.forging import industry_models as models
from tools.forging.mineral_icons import AMBER, BLACK, FROST, GOLD, OCHRE, RUBY, SILVER, TIDE, VIOLET
from tools.forging.mineral_icons import edge, finish, ramp, sand, shard
from tools.gen_alchemy_assets import Canvas


def read(root):
    return json.loads((root/'src/main/resources/data/yuanxian/forging/industry.json').read_text())


def language(root):
    data = read(root)
    titles = {f'block.yuanxian.{s["id"]}': s['name'] for s in data['machines']}
    titles.update({f'item.yuanxian.{key}': name for key, name in data['items'].items()})
    return titles


def plate(c, p, motif):
    for h, shade in ((5, 1), (3, 3), (1, 2), (0, 5)):
        c.poly([(2, 14+h), (17, 5+h), (30, 11+h), (14, 22+h)], p[shade])
        edge(c, p[7 if h == 0 else 4], (2, 14+h), (14, 21+h), (29, 11+h))
    edge(c,p[8],(3,14),(17,6),(27,10))
    edge(c,p[3],(7,14),(17,8),(24,11),(14,18),(7,14))
    if motif == 'jade_circuit':
        edge(c,p[1],(8,15),(17,10),(21,12),(14,16),(12,15),(16,13))
        edge(c,p[8],(9,14),(17,9),(21,11),(14,15))
    elif motif == 'red_plate':
        for x,y in ((10,14),(14,12),(18,10)):
            c.line(x,y,x+4,y+2,p[2],2)
            c.line(x,y,x+4,y+2,p[7])
    elif motif == 'frost_plate':
        for a,b in [((6,13),(20,15)),((13,9),(15,18)),((8,17),(22,10))]:
            c.line(*a,*b,p[8])
    else:
        c.poly([(11,13),(16,10),(21,12),(15,16)],p[3])
        edge(c,p[8],(11,13),(16,10),(21,12))
    for x,y in ((5,14),(17,7),(26,11),(14,19)):
        c.rect(x,y,x+1,y+1,p[1])
        c.put(x,y,p[8])


def band(c,p,count):
    for k in range(count):
        y=17+5*k-(count-1)*2
        c.poly([(2,y),(23,y-11),(29,y-8),(29,y-4),(8,y+7),(2,y+4)],p[1])
        c.poly([(2,y),(23,y-11),(29,y-8),(8,y+3)],p[5])
        edge(c,p[8],(2,y),(23,y-11),(28,y-9))
        edge(c,p[4],(3,y+2),(8,y+5),(28,y-6))
        c.line(8,y+3,28,y-8,p[7])
        c.line(13,y-5,17,y-3,p[6],2)
        c.line(7,y+3,7,y+6,p[3])


def ring(c,p,gem,teeth):
    for y,rad,tint in ((18,12,1),(16,12,3),(15,11,6),(15,9,2),(16,8,4)):
        c.ellipse(16,y,rad,rad-2,p[tint])
    c.ellipse(16,16,6,5,(0,0,0,0))
    for i in range(teeth):
        a = i*math.tau/teeth
        x,y = round(16+10*math.cos(a)),round(15+8*math.sin(a))
        c.rect(x-1,y-1,x+1,y+2,gem[1])
        c.rect(x-1,y-1,x+1,y,gem[5])
        c.put(x-1,y-1,gem[8])
    edge(c,p[8],(6,12),(8,9),(11,8))


def flask(c,p,kind):
    glass = ramp(SILVER)
    radius = 8 if kind in ('star_distillate','herbal_dew','amber_oil') else 10
    if kind in ('quench_coolant','warm_coolant'):
        c.poly([(5,9),(27,9),(24,27),(8,27)],glass[2])
        c.rect(6,11,25,14,glass[4])
        for x in (8,13,18,23):
            c.line(x,13,x,24,glass[6])
        c.ellipse(16,9,12,5,glass[6])
        c.ellipse(16,9,10,4,glass[0])
        c.ellipse(16,10,9,3,p[5])
        c.rect(9,18,22,21,p[3])
        edge(c,p[7],(12,10),(16,8),(19,9))
    else:
        c.ellipse(16,19,radius,10,glass[2])
        c.ellipse(15,18,radius-1,9,glass[6])
        c.rect(12,5,20,13,glass[3])
        c.ellipse(16,20,radius-2,7,p[2])
        c.ellipse(15,19,radius-3,6,p[4])
        c.ellipse(16,15,radius-2,2,p[6])
        c.ellipse(13,16,2,3,p[8])
        c.line(12,21,15,24,p[6])
        c.put(20,20,p[7])
        c.rect(11,6,21,9,glass[1])
        c.rect(12,6,20,7,glass[7])
        c.rect(13,3,19,5,ramp(AMBER)[2])
        c.line(13,3,18,3,ramp(GOLD)[6])
        c.line(14,10,14,12,glass[8])


def package(c,p,mark):
    base=ramp(AMBER)
    c.poly([(3,10),(16,4),(29,10),(29,23),(15,29),(3,23)],base[1])
    c.poly([(3,10),(16,4),(29,10),(15,16)],base[6])
    c.poly([(3,11),(15,17),(15,28),(3,22)],base[4])
    for y in (13,17,21):
        edge(c,base[2],(4,y),(15,y+5),(28,y-1))
    for x in (5,21):
        c.line(x,12,x,23,p[4],3)
        c.line(x,12,x,23,p[7])
    edge(c,p[7],(5,11),(17,6),(23,9),(11,14))
    c.rect(12,14,19,23,p[1])
    c.rect(13,15,18,21,p[5])
    if mark%3==0:
        c.line(13,17,18,17,p[8],2)
        c.line(15,15,15,20,p[8],2)
    elif mark%3==1:
        edge(c,p[8],(14,20),(17,16),(17,19))
    else:
        for y in (16,18,20):
            c.line(14,y,17,y,p[8])


def icon(key):
    c = Canvas()
    gold, iron, jade = ramp(GOLD), ramp(BLACK), ramp(TIDE)
    plates = dict(red_plate=RUBY, white_alloy_plate=SILVER, jade_circuit=TIDE, frost_plate=FROST)
    bars = dict(bronze_strip=(AMBER,1), bonded_steel=(SILVER,2), magnetic_spine=(BLACK,3),
                carbon_bar=(BLACK,1), gravity_spine=(VIOLET,3), thunder_electrode=(VIOLET,2))
    fluids = dict(quench_coolant=FROST, warm_coolant=AMBER, star_distillate=VIOLET,
                  herbal_dew=TIDE, flotation_soap=SILVER, amber_oil=OCHRE, pick_oil=BLACK)
    grains = dict(jade_powder=TIDE, magnetic_powder=BLACK, ore_sludge=AMBER, herbal_residue=OCHRE,
                  gold_granule=GOLD, xuantie_concentrate=BLACK, silver_concentrate=SILVER,
                  tin_concentrate=OCHRE, cold_iron_concentrate=FROST, meteoric_concentrate=VIOLET)
    rings = dict(sun_disc=(GOLD,RUBY,8), nine_light_grid=(TIDE,GOLD,9), void_ring=(VIOLET,SILVER,5),
                 pipe_expander=(AMBER,TIDE,6), array_stabilizer=(BLACK,TIDE,8),
                 array_express=(FROST,GOLD,4), wardrobe_seal=(GOLD,VIOLET,4), repair_brace=(SILVER,AMBER,6))
    crates = dict(cold_parcel=FROST, local_medicine=TIDE, sealed_medicine=VIOLET,
                  defense_medicine=RUBY, defense_arms=SILVER, defense_stone=BLACK)
    if key in plates:
        plate(c, ramp(plates[key]), key)
    elif key in bars:
        palette, n = bars[key]
        band(c,ramp(palette),n)
        if key == 'magnetic_spine':
            c.line(9,10,20,20,gold[3],3)
            c.line(9,10,20,20,gold[7])
        elif key == 'thunder_electrode':
            edge(c,gold[7],(19,9),(13,15),(18,15),(12,22))
    elif key in fluids:
        flask(c,ramp(fluids[key]),key)
    elif key in grains:
        p = ramp(grains[key])
        sand('gengjin_sand' if key == 'gold_granule' else 'powder',c,p)
        if key.endswith('_concentrate'):
            for x,y in ((3,23),(7,25),(12,26),(17,26),(22,25),(26,23)):
                c.rect(x,y,x+3,y+2,iron[2]); c.line(x,y,x+3,y,iron[6])
            shard(c,p,15,5,4,13,2)
        if key in ('ore_sludge','herbal_residue'):
            for x,y in ((6,22),(13,18),(19,24)):
                c.ellipse(x,y,5,2,p[2])
                c.line(x-3,y-1,x+1,y-2,jade[4] if key=='herbal_residue' else p[5])
    elif key in rings:
        mat,gem,n = rings[key]
        ring(c,ramp(mat),ramp(gem),n)
        if key in ('sun_disc','array_express','wardrobe_seal','nine_light_grid'):
            shard(c,ramp(gem),16,8,5,14,1)
        if key == 'array_express':
            edge(c,gold[7],(4,23),(2,27),(10,27))
    elif key in crates:
        package(c,ramp(crates[key]),list(crates).index(key))
    elif key in ('solar_core','thunder_core'):
        p = ramp(GOLD if key=='solar_core' else VIOLET)
        shard(c,p,15,3,9,23,2)
        for y in (10,15,20):
            edge(c,gold[2],(6,y),(16,y+4),(24,y))
            edge(c,gold[6],(6,y-1),(16,y+3),(24,y-1))
        c.line(9,25,21,25,iron[6],2)
    elif key in ('wood_bundle','star_filament'):
        p = jade if key=='wood_bundle' else ramp(VIOLET)
        for y in range(8,18,2):
            edge(c,p[2],(4,y+8),(14,y),(23,y+1),(27,y-1))
            edge(c,p[7],(4,y+9),(14,y+1),(23,y+2),(27,y))
        c.line(12,10,17,20,gold[2],3); c.line(13,10,18,19,gold[7])
    elif key in ('blood_paste','amber_glue'):
        p = ramp(RUBY if key=='blood_paste' else AMBER)
        c.ellipse(16,20,11,8,iron[2]); c.ellipse(16,18,12,6,iron[6])
        c.ellipse(16,17,10,5,p[2]); c.ellipse(15,15,8,5,p[5]); c.ellipse(12,13,4,2,p[7])
        c.rect(6,21,25,22,gold[5]);c.line(17,14,25,4,gold[2],2);c.line(18,14,25,4,gold[7])
    elif key in ('workshop_blueprint','seal_alignment','priority_waybill'):
        p = ramp({'workshop_blueprint':FROST,'seal_alignment':SILVER,'priority_waybill':RUBY}[key])
        c.rect(6,4,26,26,p[2]);c.rect(7,5,24,24,p[4])
        for x in (4,24):
            c.rect(x,2,x+3,28,gold[2]);c.rect(x,4,x+2,26,gold[6]);c.line(x,5,x,25,gold[8])
        for x in (10,15,20):
            c.line(x,9,x,18,p[6])
        for y in (9,13,18):
            c.line(10,y,20,y,p[7])
        c.rect(16,17,21,22,ramp(RUBY)[3]);c.line(17,18,20,18,gold[6]);c.line(18,19,18,21,gold[6])
    else:
        raise ValueError('missing industrial item art: ' + key)
    return finish(c,iron,grain=1)


def block_model(machine, part=None):
    axis = 0 if machine['horizontal'] else 1
    elements = []
    for low, high, surfaces in models.geometry(machine):
        lo, hi = low[:], high[:]
        if part is not None:
            lo[axis] = max(part*16,lo[axis])
            hi[axis] = min((part+1)*16,hi[axis])
            if hi[axis] <= lo[axis]:
                continue
            lo[axis] -= part*16
            hi[axis] -= part*16
        elif machine['size'] > 1:
            center = [8,8,8]
            center[axis] *= machine['size']
            lo,hi = [[8+(value-center[i])/machine['size'] for i,value in enumerate(point)] for point in (lo,hi)]
        faces = {}
        lengths = [b-a for a,b in zip(low,high)]
        for i,(name, surface) in enumerate(zip(models.SIDES,surfaces)):
            normal = (2,2,0,0,1,1)[i]
            if part is not None and normal == axis:
                if name in ('up','east') and high[axis] > (part+1)*16:
                    continue
                if name in ('down','west') and low[axis] < part*16:
                    continue
            u,v = ((0,1),(0,1),(2,1),(2,1),(0,2),(0,2))[i]
            rect = models.uv(surface,lengths[u],lengths[v])
            if part is not None and axis in (u,v):
                j = 0 if axis == u else 1
                a = (lo[axis]+16*part-low[axis])/lengths[axis]
                b = (hi[axis]+16*part-low[axis])/lengths[axis]
                if axis == 1 or name == 'north' and axis == 0:
                    a,b = 1-b,1-a
                span = rect[j+2]-rect[j]
                rect[j],rect[j+2] = round(rect[j]+a*span,5),round(rect[j]+b*span,5)
            faces[name] = {'texture':'#atlas','uv':rect}
        elements.append({'from':[round(n,5) for n in lo], 'to':[round(n,5) for n in hi], 'faces':faces})
    return {'parent':'minecraft:block/block','textures':{'atlas':'yuanxian:block/industry','particle':'#atlas'},
            'elements':elements}


def export(root, out, put, block_tag):
    data = read(root)
    base = root / 'src/main/resources'
    assets = 'assets/yuanxian/'
    out[base / (assets+'textures/block/industry.png')] = models.texture()
    machines = ['yuanxian:'+spec['id'] for spec in data['machines']]
    block_tag('minecraft','mineable/pickaxe',machines)
    block_tag('minecraft','needs_stone_tool',machines)
    for spec in data['machines']:
        key = spec['id']
        for i in range(spec['size']):
            put(assets+f'models/block/{key}_{i}.json',block_model(spec,i))
        variants = {f'facing={side},part={part}':{'model':f'yuanxian:block/{key}_{min(spec["size"]-1,part)}','y':rotation}
                    for side,rotation in [('north',0),('east',90),('south',180),('west',270)] for part in range(3)}
        put(assets+'blockstates/'+key+'.json',{'variants':variants})
        put(assets+'models/item/'+key+'.json',block_model(spec))
        put('data/yuanxian/loot_table/blocks/'+key+'.json',{'type':'minecraft:block','pools':[{
            'rolls':1,'conditions':[{'condition':'minecraft:block_state_property','block':'yuanxian:'+key,
            'properties':{'part':'0'}}], 'entries':[{'type':'minecraft:item','name':'yuanxian:'+key}]}]})
    for key in data['items']:
        out[base / (assets+'textures/item/'+key+'.png')] = icon(key)
        put(assets+'models/item/'+key+'.json',{'parent':'minecraft:item/generated','textures':{'layer0':'yuanxian:item/'+key}})
    for rule in data['recipes']:
        result,count = next(iter(rule['outputs'].items()))
        if rule['station']=='blast' and rule['route']=='sand':
            put('data/yuanxian/recipe/'+rule['id']+'.json',{'type':'minecraft:blasting','category':'misc',
                'ingredient':{'item':next(iter(rule['inputs']))},'result':{'id':result,'count':count},
                'experience':0.7,'cookingtime':rule['seconds']*20})
        if rule['station']=='crafter' and any(key in rule['inputs'] for key in ['yuanxian:ore_sludge','yuanxian:herbal_residue']):
            ingredients = [{'item':key} for key,n in rule['inputs'].items() for _ in range(n)]
            assert len(ingredients) <= 9
            put('data/yuanxian/recipe/'+rule['id']+'.json',{'type':'minecraft:crafting_shapeless',
                'category':'misc','ingredients':ingredients,'result':{'id':result,'count':count}})
