"""Export the authored partial-block shapes and shades used in the sect courts."""
from __future__ import annotations

from collections import defaultdict
from dataclasses import dataclass, field
import gzip
import json
from pathlib import Path

from lord_manors.generate import model
from lord_manors.surfaces import layer
from province_capitals.regional.v2.common import write_json
from language_assets import language_text, load_language
from sect_blueprints.furnishings import BANK_SIZE, Furnishings, state_name


ROOT = Path(__file__).resolve().parents[2]
TEXTURE = 'yuanxian:block/sect_courts/'
LABELS = {'tile': '宗门檐瓦', 'frame': '宗门格扇', 'stone': '宗门石构', 'wood': '宗门木构',
          'carving': '宗门雕构', 'lacquer': '照月漆木'}


@dataclass
class CourtAssets:
    materials: dict
    lighting: dict
    furnishings: Furnishings
    drawings: dict = field(default_factory=dict)
    lanterns: set[str] = field(default_factory=set)
    pendants: dict[str, str] = field(default_factory=dict)
    banks: list = field(default_factory=list)
    names: dict = field(default_factory=dict)
    _active: dict = field(default_factory=dict)
    _states: dict = field(default_factory=dict)

    def register(self, original):
        """只给落在成品施工列里的形制安排位置。木、石、灯仍各自成组。"""
        if original in self._states:
            return self._states[original]
        kind, boxes = self.drawings[original]
        bank = self._active.get(kind)
        if bank is None or len(bank['profiles']) == BANK_SIZE:
            number = len(self.banks)
            name = f'sect_detail_{number:03d}'
            self.names['block.yuanxian.' + name] = (LABELS | self.lighting['lanterns'])[kind]
            bank = dict(id=name, profiles=[], full_cube=kind == 'lacquer',
                        palette={}, model_root=f'block/sect_courts/{number:03d}')
            self.banks.append(bank)
            self._active[kind] = bank
        for box in boxes:
            key = box[6]
            if key not in bank['palette']:
                spec = self.materials[key]
                sides = dict(up=spec['end'], down=spec['end']) if 'end' in spec else {}
                bank['palette'][key] = dict(texture=spec['side'], sides=sides,
                                            layer=layer(dict(spec, role=key)), light=spec.get('face_light', 0))
                if spec['side'].endswith(('_dark_timber', '_lattice_wood', '_lacquer')):
                    bank['palette'][key]['grain'] = True
        slot = len(bank['profiles'])
        state = state_name(bank['id'], slot)
        bank['profiles'].append(physics(boxes, self.materials))
        self._states[original] = state
        return state

    def finish(self, assets):
        self.furnishings.export(assets, self.banks, self.names)


def block_state(index):
    return f'yuanxian:sect_detail_{index // BANK_SIZE:03d}[shape={index % BANK_SIZE}]'


def surface_model(boxes, materials):
    definitions = {key: {'id': key, 'role': key, 'opaque': row['opaque']}
                   for key, row in materials.items()}
    result = model(boxes, definitions, 'sect')
    for component in (result, *result.get('children', {}).values()):
        textures = component['textures'] = dict(component['textures'])
        for key in textures.keys() - {'particle'}:
            textures[key] = materials[key]['side']
        textures['particle'] = next(value for key, value in textures.items() if key != 'particle')
        for element in component.get('elements', ()):
            for data in element['faces'].values():
                light = materials[data['texture'][1:]].get('face_light')
                if light:
                    data['neoforge_data'] = {'block_light': light, 'sky_light': light,
                                             'ambient_occlusion': False}
                    element['shade'] = False
            for face in ('up', 'down'):
                data = element['faces'].get(face)
                if data is None:
                    continue
                key = data['texture'][1:]
                if 'end' in materials[key]:
                    textures[key + '_end'] = materials[key]['end']
                    data['texture'] = '#' + key + '_end'
    return result


def physics(boxes, materials):
    return {
        'boxes': boxes,
        'collision': [box[:6] for box in boxes if materials[box[6]]['collides']],
        'occlusion': [box[:6] for box in boxes if materials[box[6]]['opaque']],
        'translucent': {},
        'light': max(materials[box[6]].get('light', 0) for box in boxes),
    }


def component_groups(materials, profiles, rules):
    # 同一注册方块的 32 个 shape 共用一个中文名。按用途分组后建立作者索引到运行时的映射。
    palette = {TEXTURE + family + '_' + role: (family, role)
               for family in rules['lanterns'] for role in ('field_tile', 'rolled_tile', 'cut_stone',
               'dark_timber', 'lattice_wood', 'lacquer', 'lamp_glass')}
    info = {key: palette.get(row['side'], (None, None)) for key, row in materials.items()}
    groups = defaultdict(list)
    for index, boxes in enumerate(profiles):
        if not 1 <= len(boxes) <= 128:
            raise ValueError(f'宗门雕构复杂度无效 {index}')
        keys = {box[6] for box in boxes}
        roles = {info[k][1] for k in keys}
        bulb = next((k for k in keys if materials[k].get('light')), None)
        if bulb is not None:
            family, role = info[bulb]
            if role != 'lamp_glass':
                raise ValueError(f'宗门灯罩材质无效 {index}')
            materials[bulb].update(light=rules['block_light'], face_light=rules['shade_light'])
            frame = family + '_lamp_frame'
            materials[frame] = {'side': TEXTURE + frame, 'collides': True, 'opaque': True}
            boxes = [box[:6] + [frame] if '/ingot_blocks/' in materials[box[6]]['side'] else box
                     for box in boxes]
            name = family
        elif roles & {'field_tile', 'rolled_tile'}:
            name = 'tile'
        elif 'lattice_wood' in roles:
            name = 'frame'
        elif 'cut_stone' in roles:
            name = 'stone'
        elif roles & {'dark_timber', 'lacquer'}:
            name = 'wood'
        else:
            name = 'carving'
        groups[name].append((block_state(index), boxes))
    # 导入稿在两套照月梁顶直接用材质名指代整格漆木。
    for key, (family, role) in info.items():
        if role == 'lacquer' and family in ('lake_isles', 'lake_retreat'):
            groups['lacquer'].append((family, [[0, 0, 0, 16, 16, 16, key]]))
    return groups


def sync_names(names, update):
    path = ROOT/'src/main/resources/assets/yuanxian/lang/zh_cn.json'
    original = load_language(path.read_text(encoding='utf-8'))
    wanted = {k: v for k, v in original.items() if not k.startswith('block.yuanxian.sect_detail_')}
    wanted.update(names)
    if update:
        path.write_text(language_text(original, wanted), encoding='utf-8')
    elif original != wanted:
        raise ValueError('宗门构件名称有变化，请运行 python3 tools/sect_blueprints/runtime.py --language')


def export_court_assets(source: Path, out: Path):
    with gzip.open(source/'court_components.json.gz', 'rt', encoding='utf-8') as stream:
        authored = json.load(stream)
    materials, profiles = authored['materials'], authored['profiles']
    if not profiles or len(profiles) > 16384:
        raise ValueError('宗门雕构目录超出范围')
    assets = out/'assets/yuanxian'
    for path in sorted((source/'court_materials').glob('*.png')):
        target = assets/'textures/block/sect_courts'/path.name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(path.read_bytes())
    lighting = json.loads((source/'lighting.json').read_bytes())
    stones = json.loads((source/'roads/palettes.json').read_bytes())
    lighting['floors'].extend(palette[role] for palette in stones.values() for role in ('pave', 'band'))
    catalog = CourtAssets(materials, lighting, Furnishings(source/'furnishings', lighting))
    for kind, members in component_groups(materials, profiles, lighting).items():
        for original, boxes in members:
            catalog.drawings[original] = kind, boxes
            if kind in lighting['lanterns']:
                catalog.lanterns.add(original)
                # 四角包边的独立方灯，有上下接点，没有横向挑臂。
                if len(boxes) == 9 and min(b[1] for b in boxes) == 0:
                    catalog.pendants[kind] = original
    if catalog.pendants.keys() != lighting['lanterns'].keys():
        raise ValueError('宗门吊灯缺少独立方灯形制')
    lift_models(assets)
    return catalog


def finish_assets(catalog, out, write_language=False):
    # 家具只编译正式布局真正用到的朝向与尺寸；织毯需要读取实际地板后再定材质。
    catalog.finish(out/'assets/yuanxian')
    sync_names(catalog.names, write_language)
    raw = json.dumps(dict(schema=1, banks=catalog.banks), ensure_ascii=False, separators=(',', ':')).encode()
    target = out/'data/yuanxian/sect_blueprints/court_components.json.gz'
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(gzip.compress(raw, mtime=0))


def lift_models(assets):
    materials = {
        'body': {'side': 'yuanxian:block/ingot_blocks/qi_moqing_side', 'opaque': True},
        'cap': {'side': 'yuanxian:block/ingot_blocks/zhuji_baiqing_lingyun_side', 'opaque': True},
        'gold': {'side': 'yuanxian:block/ingot_blocks/huashen_dari_side', 'opaque': True},
    }
    shapes = {
        'sect_lift_terminal': [(0,0,0,16,13,16,'body'),(2,12,2,14,16,14,'cap'), (5,15,5,11,16,11,'gold')],
        'sect_lift_gate': [(0,3,6,16,6,10,'body'),(0,12,6,16,15,10,'body'),
                           (1,0,7,4,15,9,'cap'),(12,0,7,15,15,9,'cap')],
    }
    for name, boxes in shapes.items():
        write_json(assets/f'models/block/{name}.json', surface_model(boxes, materials))
    write_json(assets/'models/block/sect_lift_gate_open.json',
               {'parent':'minecraft:block/block','textures':{'particle':materials['body']['side']}})
    rotations = {'north':0,'east':90,'south':180,'west':270}
    write_json(assets/'blockstates/sect_lift_terminal.json',
               {'variants':{'':{'model':'yuanxian:block/sect_lift_terminal'}}})
    write_json(assets/'blockstates/sect_lift_gate.json',{'variants':{
        f'facing={face},open=false':{'model':'yuanxian:block/sect_lift_gate','y':turn}
        for face,turn in rotations.items()
    } | {'open=true':{'model':'yuanxian:block/sect_lift_gate_open'}}})
