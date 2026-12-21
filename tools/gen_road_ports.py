"""从正式城镇蓝图的公共门洞生成首版驿道出口；不修改城市施工资源。"""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
sys.path[:0]=[str(ROOT),str(ROOT/'tools')]
from road_port_sources import CitySource
from tools.namespace_migration import tag_values
CONFIG = ROOT / 'config/roads/prototype.json'
OUTPUT = ROOT / 'src/main/resources/data/yuanxian/roads/prototype.json'


def gate(root, config, binding, city):
    width = config['width']
    path = root / binding['layout']
    layout = json.loads(path.read_text())
    formal=city.get('blueprint',{}).get('public_passages')
    if formal is not None and city['blueprint']['layout']!=binding['layout']:raise ValueError('城门与正式城市作者输入不一致')
    if formal is None and city.get('qianji',{}).get('source_dimensions',city['size'])!=layout['dimensions']:raise ValueError('门洞与当前城市尺寸不一致')
    matches = [p for p in layout['public_passages'] if p['id']==binding['passage']]
    if len(matches) != 1:
        raise ValueError('出口必须绑定唯一蓝图门洞')
    if formal is not None:
        # 街坊模板按蓝图门洞接路。整城改造后门楼可转向，按门楼归属找它的实际门洞。
        owner = matches[0]['owner']
        matches = [p for p in formal if p['owner']==owner]
        if len(matches) != 1:
            raise ValueError(f"{binding['region']} 的 {owner} 需要唯一的施工门洞")
    passage = matches[0]
    facing = passage.get('facing',binding['facing'])
    if facing not in ('south','north','east','west'):
        raise ValueError('门洞须标明四向朝向')
    gate_width = binding['port_width']
    if gate_width < 3 or gate_width > width or gate_width % 2 != 1:
        raise ValueError('门洞净宽必须显式声明，且不能超过城外路幅')
    x0, z0, x1, z1 = passage['bounds']
    dimensions = city['size']
    x=(x0+x1)//2;z=(z0+z1)//2
    if facing=='south':z=z0
    elif facing=='north':z=z1-1
    elif facing=='east':x=x0
    else:x=x1-1
    a0,a1,center=(x0,x1,x) if facing in ['north','south'] else (z0,z1,z)
    if center-gate_width//2<a0 or center+gate_width//2>=a1 or passage['height'] < config['clearance']:
        raise ValueError('公共门洞不能容纳完整路幅和净空')
    if layout['city_id'] != 'capital_' + binding['region'] or not(0<=x0<x1<=dimensions[0] and 0<=z0<z1<=dimensions[2]):
        raise ValueError('出口必须属于绑定城市的本地坐标')
    if city['city_id']!=layout['city_id']:raise ValueError('门洞与当前城市资源不一致')
    return path, layout, passage, facing, gate_width, dimensions, x, z


def sample(root, config, binding, resources):
    city = CitySource(resources, binding['region'])
    policy = config['network']
    path, layout, passage, facing, gate_width, dimensions, x, z = gate(root, config, binding, city.city)
    try:floors=city.corridor(x,z,facing,gate_width,policy['gate_source_probe_radius'],config['clearance'],policy['gate_side_search'],policy['gate_max_step2'])
    except ValueError as e:raise ValueError(binding['region']+'：'+str(e)) from e
    return {
        'region': binding['region'], 'city': layout['city_id'], 'passage': passage['id'],
        'x': x, 'z': z, 'feet_y': passage['y'], 'facing': facing,
        'bounds': passage['bounds'], 'dimensions': dimensions,
        'port_width': gate_width,
        'layout': binding['layout'], 'layout_sha256': hashlib.sha256(path.read_bytes()).hexdigest(),
        'gate_cells':floors,'city_sha256':hashlib.sha256(city.raw).hexdigest(), 'gate_source_templates':city.source_hashes,
    }


def generate(root: Path = ROOT, *, samples=None) -> str:
    source = root / 'config/roads/prototype.json'
    config = json.loads(source.read_text())
    width = config['width']
    if width < 3 or width > 9 or width % 2 != 1:
        raise ValueError('驿道路幅必须为 3–9 的奇数')
    resources = root / 'build/generated/province_capitals_v11/resources'
    ports = []
    for binding in config['ports']:
        region = binding['region']
        if samples is None:
            ports.append(sample(root, config, binding, resources))
        else:
            entry = dict(samples[region])
            if entry['region'] != region or entry['layout'] != binding['layout']:
                raise ValueError(f'{region} 的门洞采样与入口绑定不一致')
            manifest = resources / f'data/yuanxian/capitals/v4/capital_{region}/city.json'
            entry['city_sha256'] = hashlib.sha256(manifest.read_bytes()).hexdigest()
            ports.append(entry)
    if len({p['region'] for p in ports}) != len(ports):
        raise ValueError('出口绑定重复')
    config['ports'] = ports
    guard_source=root/'config/roads/guardrail.json'
    config['guardrail']=json.loads(guard_source.read_text())
    config['guardrail_sha256']=hashlib.sha256(guard_source.read_bytes()).hexdigest()
    config['source_sha256'] = hashlib.sha256(source.read_bytes()).hexdigest()
    return json.dumps(config, ensure_ascii=False, indent=2) + '\n'



def hub_fittings(root, put, names):
    """同一组构件盒生成路口模型和服务器碰撞。斜向木牌沿柱心转 45 度。"""
    source = json.loads((root / 'config/roads/fittings.json').read_text())
    textures = source['textures']
    geometry = {}

    def model(name, boxes, diagonal=False):
        elements = []
        for texture, *box in boxes:
            x, y, z = box[:3]
            w, h, d = (box[i + 3] - box[i] for i in range(3))
            if texture not in textures or min(w, h, d) <= 0 or min(box) < -16 or max(box) > 32:
                raise ValueError('路口构件盒或纹理无效：' + name)
            sizes = {'north': (w, h), 'south': (w, h), 'east': (d, h), 'west': (d, h),
                     'up': (w, d), 'down': (w, d)}
            faces = {face: {'texture': '#' + texture, 'uv': [0, 0, u, v]} for face, (u, v) in sizes.items()}
            element = {'from': [x, y, z], 'to': box[3:], 'faces': faces}
            if diagonal:
                element['rotation'] = {'origin': [8, 8, 8], 'axis': 'y', 'angle': -45}
            elements.append(element)
        used = {box[0] for box in boxes}
        materials = {key: value for key, value in textures.items() if key in used}
        put('assets/yuanxian/models/block/' + name + '.json', {
            'parent': 'minecraft:block/block', 'textures': {'particle': textures[boxes[0][0]], **materials},
            'elements': elements})
        return 'yuanxian:block/' + name

    stone, sign = source['stone'], source['sign']
    variants = {}
    for shape, boxes in stone['shapes'].items():
        ref = model(stone['id'] + '_' + shape, boxes)
        for axis in ([''] if shape == 'bollard' else ['_x', '_z']):
            name = shape + axis
            variants['carving=' + name] = {'model': ref, 'y': 90 if axis == '_z' else 0}
            geometry[name] = [[16-z1, y0, x0, 16-z0, y1, x1] if axis == '_z' else [x0, y0, z0, x1, y1, z1]
                              for _, x0, y0, z0, x1, y1, z1 in boxes]
    put('assets/yuanxian/blockstates/' + stone['id'] + '.json', {'variants': variants})

    multipart = []
    for index, boxes in enumerate(sign['parts']):
        part = 'post_' + str(index)
        geometry[part] = [box[1:] for box in boxes]
        ref = model(sign['id'] + '_' + str(index), boxes)
        multipart.append({'when': {'part': str(index)}, 'apply': {'model': ref}})
    blade = model(sign['id'] + '_blade', sign['blade'])
    raised = [[tex, x0, y0+7, z0, x1, y1+7, z1] for tex, x0, y0, z0, x1, y1, z1 in sign['blade']]
    slant = model(sign['id'] + '_slant', raised, diagonal=True)
    for part in (1, 2):
        for bit in range(4):
            masks = '|'.join(str(m) for m in range(16) if m & (1 << bit))
            angle = (part - 1) * 90 + (bit // 2) * 180
            multipart.append({'when': {'part': str(part), 'arms': masks},
                              'apply': {'model': slant if bit % 2 else blade, 'y': angle}})
    put('assets/yuanxian/blockstates/' + sign['id'] + '.json', {'multipart': multipart})
    put('data/yuanxian/roads/fittings.json', {
        'stone': stone['id'], 'sign': sign['id'], 'shapes': geometry})
    for block in (stone, sign):
        ident = block['id']
        names['block.yuanxian.' + ident] = block['name']
        conditions = [{'condition': 'minecraft:survives_explosion'}]
        if block is sign:
            conditions.append({'condition': 'minecraft:block_state_property', 'block': 'yuanxian:' + ident,
                               'properties': {'part': '0'}})
        put('data/yuanxian/loot_table/blocks/' + ident + '.json', {'type': 'minecraft:block', 'pools': [{
            'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': block['drop']}], 'conditions': conditions}]})
    return ['yuanxian:' + spec['id'] for spec in (stone, sign)]


def assets(root: Path = ROOT,rename_namespace_from=None):
    config=json.loads((root/'config/roads/prototype.json').read_text());out={}
    def put(path,value):out[root/'src/main/resources'/path]=json.dumps(value,ensure_ascii=False,indent=2)+'\n'
    names=json.loads((root/'src/main/resources/assets/yuanxian/lang/zh_cn.json').read_text())
    for spec in config['style']['slabs']:
        ident=spec['id'];base=f'yuanxian:block/{ident}';texture=spec['texture']
        if not (root/'src/main/resources/assets'/Path(texture.replace(':','/textures/',1)+'.png')).is_file():raise ValueError('半砖纹理缺失：'+texture)
        put(f'assets/yuanxian/blockstates/{ident}.json',{'variants':{'type=bottom':{'model':base},'type=top':{'model':base+'_top'},'type=double':{'model':'yuanxian:block/'+spec['full'].split(':')[1]}}})
        for suffix,parent in [('', 'minecraft:block/slab'),('_top','minecraft:block/slab_top')]:put(f'assets/yuanxian/models/block/{ident}{suffix}.json',{'parent':parent,'textures':dict.fromkeys(['top','bottom','side'],texture)})
        put(f'assets/yuanxian/models/item/{ident}.json',{'parent':base})
        put(f'data/yuanxian/loot_table/blocks/{ident}.json',{'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':'yuanxian:'+ident,'functions':[{'function':'minecraft:set_count','count':2,'conditions':[{'condition':'minecraft:block_state_property','block':'yuanxian:'+ident,'properties':{'type':'double'}}]},{'function':'minecraft:explosion_decay'}]}]}]})
        put(f'data/yuanxian/recipe/{ident}.json',{'type':'minecraft:crafting_shaped','category':'building','pattern':['###'],'key':{'#':{'item':spec['full']}},'result':{'id':'yuanxian:'+ident,'count':6}})
        names['block.yuanxian.'+ident]=spec['name']
    stairs = config['style']['stairs']
    stair_template = json.loads((root/'tools/ningyuan_tree/vanilla_templates.json').read_text())[
        'assets/minecraft/blockstates/oak_stairs.json']['variants']
    for spec in stairs:
        ident, texture = spec['id'], spec['texture'] + '_tread'
        base = 'yuanxian:block/'+ident
        if not (root/'src/main/resources/assets'/Path(texture.replace(':','/textures/',1)+'.png')).is_file():
            raise ValueError('楼梯纹理缺失：'+texture)
        put(f'assets/yuanxian/blockstates/{ident}.json', {'variants': {
            key: {**value, 'model': value['model'].replace('minecraft:block/oak_stairs', base)}
            for key, value in stair_template.items()
        }})
        for suffix, parent in (('', 'stairs'), ('_inner', 'inner_stairs'), ('_outer', 'outer_stairs')):
            put(f'assets/yuanxian/models/block/{ident}{suffix}.json',
                {'parent': 'minecraft:block/'+parent, 'textures': dict.fromkeys(['top','bottom','side'],texture)})
        put(f'assets/yuanxian/models/item/{ident}.json', {'parent': base})
        put(f'data/yuanxian/loot_table/blocks/{ident}.json', {'type': 'minecraft:block', 'pools': [{
            'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': 'yuanxian:'+ident}],
            'conditions': [{'condition': 'minecraft:survives_explosion'}]
        }]})
        put(f'data/yuanxian/recipe/{ident}.json', {'type':'minecraft:crafting_shaped','category':'building',
            'pattern':['#  ','## ','###'], 'key':{'#':{'item':spec['full']}},
            'result': {'id':'yuanxian:'+ident,'count':4}})
        names['block.yuanxian.'+ident] = spec['name']
    # 几何由 RoadCutModel 按断面烘焙。模型只提供显示变换和碎屑纹理。
    diagonal = config['style']['diagonal']
    ident = diagonal['id']
    base = 'yuanxian:block/'+ident
    textures = {s['full']:s['texture'] for s in config['style']['slabs']}
    if not 1 <= diagonal['edge_width_u'] < min(config['width'],config['network']['sect_spurs']['width'])-1:
        raise ValueError('斜向收边宽度必须保留中间石板')
    if not 1 <= diagonal['recipe_count'] <= 64:
        raise ValueError('斜拼青石配方数量越界')
    put(f'assets/yuanxian/blockstates/{ident}.json', {'variants':{'':{'model':base}}})
    put(f'assets/yuanxian/models/block/{ident}.json', {
        'parent':'minecraft:block/block', 'render_type':'minecraft:solid',
        'textures':{'particle':textures[config['surface']]}})
    put(f'assets/yuanxian/models/item/{ident}.json', {'parent':base})
    put(f'data/yuanxian/loot_table/blocks/{ident}.json', {'type':'minecraft:block','pools':[{
        'rolls':1, 'entries':[{'type':'minecraft:item','name':'yuanxian:'+ident}],
        'conditions':[{'condition':'minecraft:survives_explosion'}]
    }]})
    put(f'data/yuanxian/recipe/{ident}.json', {'type':'minecraft:crafting_shapeless','category':'building',
        'ingredients':[{'item':config['surface']},{'item':config['style']['edge_surface']}],
        'result':{'id':'yuanxian:'+ident,'count':diagonal['recipe_count']}})
    names['block.yuanxian.'+ident] = diagonal['name']
    for path in ('data/minecraft/tags/block/stairs.json', 'data/minecraft/tags/item/stairs.json'):
        file = root/'src/main/resources'/path
        tag = json.loads(file.read_text()) if file.exists() else {'replace':False,'values':[]}
        tag['values'] = list(dict.fromkeys(tag_values(tag['values'],rename_namespace_from)
                                          + ['yuanxian:'+spec['id'] for spec in stairs]))
        put(path, tag)
    put('assets/yuanxian/lang/zh_cn.json',names)
    for path in ['data/minecraft/tags/block/mineable/pickaxe.json','data/minecraft/tags/block/slabs.json','data/minecraft/tags/item/slabs.json']:
        f=root/'src/main/resources'/path;tag=json.loads(f.read_text()) if f.exists() else {'replace':False,'values':[]}
        shapes = config['style']['slabs'] + (stairs + [diagonal] if path.endswith('pickaxe.json') else [])
        tag['values']=list(dict.fromkeys(tag_values(tag['values'],rename_namespace_from)+['yuanxian:'+s['id'] for s in shapes]))
        put(path,tag)
    guard=json.loads((root/'config/roads/guardrail.json').read_text())
    ident=guard['id'];texture=guard['texture'];base=f'yuanxian:block/{ident}'
    if not (root/'src/main/resources/assets'/Path(texture.replace(':','/textures/',1)+'.png')).is_file():raise ValueError('护栏纹理缺失：'+texture)
    variants={};models=set()
    for mask in range(256):
        normalized=(mask&15)|(((mask>>4)&mask&15)<<4)
        for lowered in [False,True]:
            suffix=f'_{normalized}'+('_lowered' if lowered else '')
            variants[f'lowered={str(lowered).lower()},mask={mask}']={'model':base+suffix}
            if (normalized,lowered) in models:continue
            models.add((normalized,lowered));boxes=list(guard['post'])
            for i in range(4):
                if normalized&(1<<i):
                    boxes.append(guard['arms'][i])
                    if normalized&(16<<i):boxes.append(guard['risers'][i])
            elements=[]
            for box in boxes:
                a=list(box[:3]);b=list(box[3:]);offset=8 if lowered else 0;a[1]-=offset;b[1]-=offset
                width,height,depth=[box[i+3]-box[i] for i in range(3)]
                sizes={'down':(width,depth),'up':(width,depth),'north':(width,height),'south':(width,height),'west':(depth,height),'east':(depth,height)}
                faces={face:{'texture':'#stone','uv':[0,0,min(size[0],16),min(size[1],16)]} for face,size in sizes.items()}
                elements.append({'from':a,'to':b,'faces':faces})
            put(f'assets/yuanxian/models/block/{ident}{suffix}.json',{'parent':'minecraft:block/block','textures':{'particle':texture,'stone':texture},'elements':elements})
    put(f'assets/yuanxian/blockstates/{ident}.json',{'variants':variants})
    put(f'assets/yuanxian/models/item/{ident}.json',{'parent':base+'_10'})
    put(f'data/yuanxian/loot_table/blocks/{ident}.json',{'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':'yuanxian:'+ident}],'conditions':[{'condition':'minecraft:survives_explosion'}]}]})
    put(f'data/yuanxian/recipe/{ident}.json',{'type':'minecraft:crafting_shaped','category':'building','pattern':['###','###'],'key':{'#':{'item':guard['recipe_input']}},'result':{'id':'yuanxian:'+ident,'count':guard['recipe_count']}})
    names['block.yuanxian.'+ident]=guard['name']
    fittings = hub_fittings(root, put, names)
    put('assets/yuanxian/lang/zh_cn.json',names)
    for path in ['data/minecraft/tags/block/mineable/pickaxe.json','data/minecraft/tags/block/fences.json','data/minecraft/tags/item/fences.json']:
        f=root/'src/main/resources'/path;tag=json.loads(out[f]) if f in out else json.loads(f.read_text()) if f.exists() else {'replace':False,'values':[]}
        additions = ['yuanxian:' + ident] + (fittings if path.endswith('pickaxe.json') else [])
        tag['values']=list(dict.fromkeys(tag_values(tag['values'],rename_namespace_from)+additions));put(path,tag)
    return out

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    parser.add_argument('--rename-namespace-from')
    args = parser.parse_args()
    text = generate()
    if args.check:
        if not OUTPUT.is_file() or OUTPUT.read_text() != text:
            raise SystemExit('驿道出口资源已过期：运行 python3 tools/gen_road_ports.py')
    else:
        OUTPUT.parent.mkdir(parents=True, exist_ok=True)
        OUTPUT.write_text(text)
    for path,value in assets(rename_namespace_from=args.rename_namespace_from).items():
        if args.check:
            if not path.is_file() or path.read_text()!=value:raise SystemExit('官道资源已过期：'+str(path.relative_to(ROOT)))
        else:
            path.parent.mkdir(parents=True,exist_ok=True);path.write_text(value)
    data = json.loads(text)
    gates = '；'.join(f"{p['region']} 门洞 {p['port_width']} 格" for p in data['ports'])
    print(f"城外驿道 {data['width']} 格；{gates}，分别检查完整路幅")


if __name__ == '__main__':
    main()
