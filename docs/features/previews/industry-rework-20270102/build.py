"""把游戏素材和工序数据打包成预览页。

用法：python3 build.py <输出目录> [--client minecraft_1.21.1_client.jar] [--font ZhuqueFangsong-Regular.ttf]
"""
import argparse, base64, io, json, shutil, struct, zipfile
from pathlib import Path
from PIL import Image

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
ASSETS = ROOT / 'src/main/resources/assets/yuanxian'
DATA = ROOT / 'src/main/resources/data/yuanxian'
CLIENT = Path.home() / '.local/share/myvillage-drop-workbench/minecraft/artifacts/minecraft_1.21.1_client.jar'

BLOCKS = {
    'mc': 'coarse_dirt gravel terracotta stone dirt snow mud sand clay red_sand red_sandstone red_sandstone_top '
          'grass_block_top grass_block_side rooted_dirt moss_block jungle_log jungle_log_top jungle_leaves tuff smooth_basalt '
          'amethyst_block calcite deepslate deepslate_tiles polished_deepslate deepslate_bricks end_stone end_stone_bricks '
          'purpur_block andesite water_still spruce_planks dark_oak_planks orange_terracotta farmland_moist '
          'polished_tuff tuff_bricks stone_bricks magma grass_block_snow iron_ore'.split(),
    'yx': 'magnetite_ore thunder_sand_ore thunder_crystal_ore meteoric_iron_ore xuantie_ore'.split(),
}
MODELS = ('rolling_mill_0 etching_table_0 extraction_kettle_0 extraction_kettle_1 ore_grinder_0 plating_bath_0 plating_bath_1 '
          'crystal_tower_0 crystal_tower_1 crystal_tower_2 forging_array_pylon forging_array_hearth_lit forging_array_foundation '
          'forging_array_star_column forging_array_controller tide_crystal_ore spirit_gathering_core').split()
BEASTS = 'ochre_tusk_boar windridge_frost_wolf tidal_hammer_shrimp buttress_root_mantis amethyst_echo_beast'.split()
CLIPS = {'idle', 'walk', 'run', 'strike', 'stagger'}
FIGURE = 'cultivator_m_03_01_a'
FIGURE_CLIPS = {'idle', 'walk', 'basic_sword_02_horizontal_cut', 'basic_sword_04_diagonal_cut'}

VANILLA = {
    'amethyst_shard': '紫水晶碎片', 'blaze_powder': '烈焰粉', 'bowl': '碗', 'brown_mushroom': '棕色蘑菇', 'bucket': '铁桶',
    'carrot': '胡萝卜', 'charcoal': '木炭', 'copper_ingot': '铜锭', 'dirt': '泥土', 'ghast_tear': '恶魂之泪', 'glass': '玻璃',
    'glowstone_dust': '荧石粉', 'gold_ingot': '金锭', 'ink_sac': '墨囊', 'iron_ingot': '铁锭', 'lapis_lazuli': '青金石',
    'magma_block': '岩浆块', 'mud_bricks': '泥砖', 'netherite_scrap': '下界合金碎片', 'obsidian': '黑曜石', 'paper': '纸',
    'prismarine_shard': '海晶碎片', 'sand': '沙子', 'shulker_shell': '潜影壳', 'stone_bricks': '石砖', 'sugar_cane': '甘蔗',
    'water_bucket': '水桶', 'iron_pickaxe': '铁镐',
}
TAGS = {
    '#yuanxian:forging_materials/bone_qi_refining': ('炼气兽骨', 'beast_bone_qi_refining_common'),
    '#yuanxian:forging_materials/bone_foundation_establishment': ('筑基兽骨', 'beast_bone_foundation_establishment_common'),
    '#yuanxian:forging_materials/core_nascent_soul': ('元婴妖丹', 'beast_core_fire_nascent_soul_common'),
    '#yuanxian:forging_materials/sun_amber_heat': ('凝火芯', 'cooled_ember_core'),
}


def png(image):
    out = io.BytesIO()
    image.save(out, 'PNG', optimize=True)
    return 'data:image/png;base64,' + base64.b64encode(out.getvalue()).decode()


def load(path):
    return json.loads(Path(path).read_text())


class Pack:
    def __init__(self, client):
        self.jar = zipfile.ZipFile(client)

    def vanilla(self, path):
        return Image.open(io.BytesIO(self.jar.read('assets/minecraft/textures/' + path + '.png'))).convert('RGBA')

    def project(self, path):
        return Image.open(ASSETS / 'textures' / (path + '.png')).convert('RGBA')


def first_frame(image):
    return image.crop((0, 0, image.width, min(image.width, image.height)))


def block_atlas(pack):
    names = [('mc', n) for n in BLOCKS['mc']] + [('yx', n) for n in BLOCKS['yx']]
    side = 8
    sheet = Image.new('RGBA', (side * 16, side * 16))
    index = {}
    for i, (ns, name) in enumerate(names):
        tile = first_frame(pack.vanilla('block/' + name) if ns == 'mc' else pack.project('block/' + name))
        if name in ('grass_block_top', 'jungle_leaves', 'water_still'):
            tint = {'grass_block_top': (112, 168, 72), 'jungle_leaves': (72, 140, 48), 'water_still': (70, 130, 200)}[name]
            px = tile.load()
            for y in range(16):
                for x in range(16):
                    r, g, b, a = px[x, y]
                    px[x, y] = (r * tint[0] // 255, g * tint[1] // 255, b * tint[2] // 255, a if name != 'water_still' else 255)
        sheet.paste(tile.resize((16, 16), Image.NEAREST), (i % side * 16, i // side * 16))
        index[name] = i
    return {'image': png(sheet), 'side': side, 'index': index}


def model(name):
    raw = load(ASSETS / 'models/block' / (name + '.json'))
    textures = raw['textures']

    def resolve(key):
        while key.startswith('#'):
            key = textures[key[1:]]
        return key.split(':')[-1].split('/')[-1]

    out = []
    for e in raw['elements']:
        faces = {}
        for side, face in e['faces'].items():
            faces[side] = [resolve(face['texture']), face.get('uv'), face.get('rotation', 0)]
        out.append({'a': e['from'], 'b': e['to'], 'r': e.get('rotation'), 'f': faces})
    return out


def quantised(quads):
    head = b''.join(struct.pack('<h', max(-32768, min(32767, round(q[k * 5 + i] * 256)))) for q in quads for k in range(4) for i in range(3))
    tail = b''.join(struct.pack('<H', min(65535, round(q[k * 5 + 3 + i] * 65535))) for q in quads for k in range(4) for i in range(2))
    return base64.b64encode(head).decode(), base64.b64encode(tail).decode()


def creature(model_path, animation_path, clips, texture, surface=None):
    doc = load(model_path)
    bones = [{'n': b['name'], 'p': b['parent'], 'o': b['pivot'], 'r': b['rotation'], 'c': [] if surface else b['cubes']} for b in doc['bones']]
    motion = {}
    for name, clip in load(animation_path)['clips'].items():
        if name in clips:
            motion[name] = {'n': clip['length'], 'l': clip['loop'], 'c': [
                [c['bone'], c['target'][0], [[k['time'], *k['value'], 1 if k['interp'] == 'catmullrom' else 0] for k in c['keyframes']]]
                for c in clip['channels']]}
    out = {'scale': doc.get('scale', 1), 'size': [doc['texture']['width'], doc['texture']['height']],
           'bones': bones, 'clips': motion, 'skin': png(texture)}
    if surface:
        out['parts'] = [[p['bone'], *quantised(p['quads']), p['glow']] for p in load(surface)['parts']]
    return out


def items(pack, recipes, ingots):
    lang = load(ASSETS / 'lang/zh_cn.json')
    names = load(DATA / 'forging/industry.json')['items']
    wanted = {i for r in recipes for i in (*r['inputs'], *r['outputs'])}
    for tier in ingots['tiers']:
        for key, costs in tier['recipes'].items():
            wanted |= {key, *costs}
    wanted |= {'minecraft:iron_pickaxe'}
    sheet_side, cell = 14, 32
    cells, out = [], {}
    for key in sorted(wanted):
        if key in TAGS:
            name, icon = TAGS[key]
            path = ASSETS / f'textures/item/{icon}.png' if icon else None
            image = Image.open(path).convert('RGBA') if path and path.exists() else pack.vanilla('item/magma_cream')
        else:
            space, short = key.split(':')
            if space == 'minecraft':
                name = VANILLA[short]
                image = None
                for folder in ('item', 'block'):
                    try:
                        image = pack.vanilla(f'{folder}/{short}' if short != 'magma_block' else 'block/magma')
                        break
                    except KeyError:
                        continue
            else:
                name = lang.get('item.yuanxian.' + short) or lang.get('block.yuanxian.' + short) or names.get(short)
                path = ASSETS / f'textures/item/{short}.png'
                if not path.exists():
                    path = ASSETS / f'textures/block/{short}.png'
                if not path.exists():
                    if name:
                        print('没有图标，略过：', key, name)
                    continue
                image = Image.open(path).convert('RGBA')
        image = first_frame(image)
        image = image.resize((cell, cell), Image.NEAREST if image.width <= cell else Image.LANCZOS)
        out[key] = [name, len(cells)]
        cells.append(image)
    rows = (len(cells) + sheet_side - 1) // sheet_side
    sheet = Image.new('RGBA', (sheet_side * cell, rows * cell))
    for i, image in enumerate(cells):
        sheet.paste(image, (i % sheet_side * cell, i // sheet_side * cell))
    return out, {'image': png(sheet), 'side': sheet_side, 'rows': rows}


def font(source, target, chars, width=.86):
    """仿宋字形横向收窄，接近制图用的长仿宋。"""
    from fontTools import subset
    from fontTools.pens.recordingPen import DecomposingRecordingPen
    from fontTools.pens.transformPen import TransformPen
    from fontTools.pens.ttGlyphPen import TTGlyphPen
    from fontTools.ttLib import TTFont
    face = TTFont(source)
    options = subset.Options(hinting=False, layout_features=[], name_IDs=[1, 2, 4, 6])
    cut = subset.Subsetter(options)
    cut.populate(text=chars)
    cut.subset(face)
    glyphs = face.getGlyphSet()
    drawn = {}
    for name in face.getGlyphOrder():
        plain, pen = DecomposingRecordingPen(glyphs), TTGlyphPen(None)
        glyphs[name].draw(plain)
        plain.replay(TransformPen(pen, (width, 0, 0, 1, 0, 0)))
        drawn[name] = pen.glyph()
    for name, glyph in drawn.items():
        face['glyf'][name] = glyph
        advance, _ = face['hmtx'][name]
        glyph.recalcBounds(face['glyf'])
        face['hmtx'][name] = (round(advance * width), getattr(glyph, 'xMin', 0) or 0)
    for record in face['name'].names:
        record.string = 'YuanxianDrafting'
    face.flavor = 'woff2' if has_brotli() else 'woff'
    face.save(target / 'drafting.woff')


def has_brotli():
    try:
        import brotli  # noqa: F401
        return True
    except ImportError:
        return False


def main():
    p = argparse.ArgumentParser()
    p.add_argument('out', type=Path)
    p.add_argument('--client', type=Path, default=CLIENT)
    p.add_argument('--font', type=Path)
    a = p.parse_args()
    a.out.mkdir(parents=True, exist_ok=True)
    pack = Pack(a.client)
    industry = load(DATA / 'forging/industry.json')
    ingots = load(DATA / 'forging/ingots.json')
    grades = load(DATA / 'forging/material_grades.json')
    trade = load(DATA / 'forging/industry_trade.json')
    named, sheet = items(pack, industry['recipes'], ingots)
    skins = ASSETS / 'textures/entity'
    game = {
        'items': named, 'sheet': sheet, 'blocks': block_atlas(pack),
        'textures': {n: png(first_frame(pack.project('block/' + n))) for n in
                     ('industry', 'forging_array_formed', 'forging_array_expanded', 'tide_crystal_ore')},
        'models': {n: model(n) for n in MODELS},
        'beasts': {n: creature(ASSETS / f'beast/{n}_model.json', ASSETS / f'beast/{n}_animations.json', CLIPS,
                               Image.open(skins / n / f'{n}.png').convert('RGBA'), ASSETS / f'beast/{n}_surface.json') for n in BEASTS},
        'shulker': png(pack.vanilla('entity/shulker/shulker')), 'spark': png(pack.vanilla('entity/shulker/spark')),
        'recipes': [{k: r[k] for k in ('id', 'station', 'realm', 'seconds', 'watts', 'route', 'inputs', 'outputs')} for r in industry['recipes']],
        'ingots': [t['recipes'] for t in ingots['tiers']], 'batch': ingots['batch_size'],
        'tiers': [{k: t[k] for k in ('set', 'part', 'rank', 'realm')} for t in grades['tiers']],
        'power': {'base': industry['baseWatts'], 'upgrades': industry['upgrades'], 'count': industry['overhead'], 'stone': industry['energyPerStone']},
        'prices': trade['rawPrices'], 'specialties': trade['specialties'],
    }
    game['beasts']['figure'] = creature(ASSETS / f'npc/{FIGURE}_model.json', ASSETS / f'npc/{FIGURE}_animations.json', FIGURE_CLIPS,
                                        Image.open(skins / 'cultivator' / f'{FIGURE}.png').convert('RGBA'))
    missing = set()
    for name, elements in game['models'].items():
        missing |= {f[0] for e in elements for f in e['f'].values()} - set(game['textures'])
    for name in missing:
        game['textures'][name] = png(first_frame(pack.project('block/' + name)))
    (a.out / 'data.js').write_text('window.GAME=' + json.dumps(game, ensure_ascii=False, separators=(',', ':')) + ';\n')
    for name in ('index.html', 'style.css', 'stage.js', 'scenes.js', 'app.js'):
        if (HERE / name).exists():
            shutil.copy(HERE / name, a.out / name)
    shutil.copy(ROOT / 'tools/web/three.min.js', a.out / 'three.min.js')
    if a.font:
        text = ''.join((HERE / n).read_text() for n in ('index.html', 'scenes.js', 'app.js') if (HERE / n).exists())
        text += ''.join(v[0] for v in named.values()) + '0123456789WwS×%+-.,/（）《》：。，、 '
        font(a.font, a.out, ''.join(sorted(set(text))))
    print('data.js', (a.out / 'data.js').stat().st_size // 1024, 'KB', len(named), '种材料')


if __name__ == '__main__':
    main()
