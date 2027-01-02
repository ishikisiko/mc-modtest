"""把游戏里的方块、剑、妖兽和洞天岛形打包成预览页。

用法：python build.py <输出目录> [--client minecraft_1.21.1_client.jar] [--font ZhuqueFangsong-Regular.ttf]
需要 Pillow、numpy、fonttools。传输管模型取自 build/generated/logistics，没有的话先跑一次 tools/logistics 的生成。
"""
import argparse, base64, io, json, shutil, struct, sys, zipfile
from pathlib import Path
from PIL import Image

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
ASSETS = ROOT / 'src/main/resources/assets/yuanxian'
PIPES = ROOT / 'build/generated/logistics/resources/assets/yuanxian'
CLIENT = Path.home() / '.local/share/myvillage-drop-workbench/minecraft/artifacts/minecraft_1.21.1_client.jar'
PAGES = ('index.html', 'style.css', 'stage.js', 'kit.js', 'devices.js', 'places.js', 'scenes.js', 'rules.js', 'app.js')

BLOCKS = ('grass_block_top grass_block_side dirt stone andesite tuff smooth_stone stone_bricks mossy_stone_bricks polished_andesite '
          'cherry_log cherry_log_top cherry_leaves oak_log oak_log_top oak_leaves spruce_log spruce_log_top spruce_leaves '
          'polished_tuff tuff_bricks chiseled_tuff chiseled_tuff_bricks chiseled_tuff_bricks_top barrel_side barrel_top '
          'red_sandstone red_sandstone_top red_sand terracotta orange_terracotta '
          'deepslate magma smooth_basalt snow packed_ice blue_ice sand mud gravel prismarine dark_prismarine '
          'moss_block rooted_dirt jungle_log jungle_log_top jungle_leaves mossy_cobblestone calcite amethyst_block budding_amethyst '
          'hay_block_side hay_block_top iron_ore raw_iron_block').split()
LEAVES = {'oak_leaves': (92, 142, 58), 'spruce_leaves': (84, 128, 84), 'jungle_leaves': (72, 140, 48), 'cherry_leaves': (255, 255, 255)}
TINTS = {'grass_block_top': (124, 176, 84)}
SWORDS = ('qi_chixia qi_tingyu jindan_zixiao jindan_taiyin yuanying_qingdi zhuji_yuheng_yizhuang yuanying_jiuse').split()
BEASTS = {'windcut_vulture': {'flight', 'strike', 'stagger', 'idle', 'tactic_rise'}}
FIGURE = 'cultivator_m_03_01_a'
FIGURE_CLIPS = {'idle', 'walk', 'sword_ready', 'basic_sword_02_horizontal_cut', 'basic_sword_03_rising_cut', 'basic_sword_04_diagonal_cut'}
SIDES = {'up': (0, 1, 0), 'down': (0, -1, 0), 'south': (0, 0, 1), 'north': (0, 0, -1), 'east': (1, 0, 0), 'west': (-1, 0, 0)}


def png(image):
    out = io.BytesIO()
    image.save(out, 'PNG', optimize=True)
    return 'data:image/png;base64,' + base64.b64encode(out.getvalue()).decode()


def b64(raw):
    return base64.b64encode(raw).decode()


def load(path):
    return json.loads(Path(path).read_text())


def first_frame(image):
    return image.crop((0, 0, image.width, min(image.width, image.height)))


class Pack:
    def __init__(self, client):
        self.jar = zipfile.ZipFile(client)

    def vanilla(self, path):
        return Image.open(io.BytesIO(self.jar.read('assets/minecraft/textures/' + path + '.png'))).convert('RGBA')

    def project(self, path):
        return Image.open(ASSETS / 'textures' / (path + '.png')).convert('RGBA')


def tinted(image, tint, solid=False):
    image, px = image.copy(), None
    px = image.load()
    for y in range(image.height):
        for x in range(image.width):
            r, g, b, a = px[x, y]
            if solid and a < 128:  # 树叶的空隙填成暗叶色，叶团从外面看是实的
                r, g, b = (150, 92, 120) if tint == (255, 255, 255) else (62, 62, 62)
            px[x, y] = (r * tint[0] // 255, g * tint[1] // 255, b * tint[2] // 255, 255)
    return image


def block_atlas(pack):
    side = 8
    assert len(BLOCKS) <= side * side
    sheet, index = Image.new('RGBA', (side * 16, side * 16)), {}
    for i, name in enumerate(BLOCKS):
        tile = first_frame(pack.vanilla('block/' + name))
        if name in LEAVES:
            tile = tinted(tile, LEAVES[name], True)
        elif name in TINTS:
            tile = tinted(tile, TINTS[name])
        sheet.paste(tile, (i % side * 16, i // side * 16))
        index[name] = i
    return {'image': png(sheet), 'side': side, 'index': index}


# ---------------------------------------------------------------- 模型
def elements(path):
    raw = load(path)
    textures = raw['textures']

    def resolve(key):
        while key.startswith('#'):
            key = textures[key[1:]]
        return key.split(':')[-1].split('/')[-1]

    return [{'a': e['from'], 'b': e['to'], 'r': e.get('rotation'),
             'f': {side: [resolve(f['texture']), f.get('uv'), f.get('rotation', 0)] for side, f in e['faces'].items()}} for e in raw['elements']]


def pipe_models():
    folder = PIPES / 'models/block/logistics'
    names = ['pipe_body'] + [f'pipe_{k}_{s}' for k in ('arms', 'caps') for s in SIDES]
    names += ['interface_extract_west', 'interface_store_east', 'interface_arm_west_east', 'interface_arm_east_west']
    return {n: elements(folder / (n + '.json')) for n in names}


def quantised(quads):
    head = b''.join(struct.pack('<h', max(-32768, min(32767, round(q[k * 5 + i] * 256)))) for q in quads for k in range(4) for i in range(3))
    tail = b''.join(struct.pack('<H', min(65535, round(q[k * 5 + 3 + i] * 65535))) for q in quads for k in range(4) for i in range(2))
    return b64(head), b64(tail)


def obj(path):
    v, t, quads = [], [], []
    for line in path.read_text().splitlines():
        part = line.split()
        if not part:
            continue
        if part[0] == 'v':
            v.append([float(x) * 16 for x in part[1:4]])
        elif part[0] == 'vt':
            t.append([float(x) for x in part[1:3]])
        elif part[0] == 'f':
            at = [[int(x or 0) for x in p.split('/')[:2]] for p in part[1:]]
            if len(at) == 3:
                at.append(at[2])
            quads.append([x for a, b in at for x in (*v[a - 1], *t[b - 1])])
    return quantised(quads)


def blades():
    folder = ASSETS / 'models/equipment/forging'
    main = 'jindan_zixiao_sword'
    out = {'rough': [*obj(folder / f'bench_{main}_0.obj'), 'rough'], 'rough_hot': [*obj(folder / f'bench_{main}_0_hot.obj'), 'hot'],
           'formed_hot': [*obj(folder / f'bench_{main}_1_hot.obj'), 'hot'], 'quenched': [*obj(folder / f'bench_{main}_2.obj'), 'quenched'],
           'flying': [*obj(folder / 'bench_flying_sword_5.obj'), 'rideable_flying_sword_model']}
    for s in SWORDS:
        out[s] = [*obj(folder / f'bench_{s}_sword_5.obj'), s + '_sword']
    return out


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


# ---------------------------------------------------------------- 洞天岛
FACES = [  # 和 stage.js 的 FACES 同序：法向、四角、遮蔽要看的两个轴
    ((0, 1, 0), ((0, 1, 0), (0, 1, 1), (1, 1, 1), (1, 1, 0)), (0, 2)),
    ((0, -1, 0), ((0, 0, 1), (0, 0, 0), (1, 0, 0), (1, 0, 1)), (0, 2)),
    ((0, 0, 1), ((0, 1, 1), (0, 0, 1), (1, 0, 1), (1, 1, 1)), (0, 1)),
    ((0, 0, -1), ((1, 1, 0), (1, 0, 0), (0, 0, 0), (0, 1, 0)), (0, 1)),
    ((1, 0, 0), ((1, 1, 1), (1, 0, 1), (1, 0, 0), (1, 1, 0)), (1, 2)),
    ((-1, 0, 0), ((0, 1, 0), (0, 0, 0), (0, 0, 1), (0, 1, 1)), (1, 2)),
]


def island():
    """游戏里同一份岛形，算好露在外面的面和环境遮蔽。"""
    sys.path.insert(0, str(ROOT))
    from tools.residence_study.homes import island_plan
    plan = island_plan(load(ROOT / 'blueprints/housing/island.json'))
    names = []
    for state in plan['palette']:
        name = state.split('[')[0].split(':')[1]
        names.append({'building_dressed': None, 'grass_block': 'grass'}.get(name, name.replace('_log', '_log_')))
    kinds = sorted({n for n in names if n})
    cells = {(x, y, z): kinds.index(names[m]) for x, z, low, high, m in plan['runs'] if names[m] for y in range(low, high)}

    def faces(part, keep):
        out = bytearray()
        for (x, y, z), kind in part.items():
            for f, (n, corners, axes) in enumerate(FACES):
                front = (x + n[0], y + n[1], z + n[2])
                if front in cells:
                    continue
                ao = 0
                for k, c in enumerate(corners):
                    d = [1 if c[a] else -1 for a in axes]
                    p, q, r = list(front), list(front), list(front)
                    p[axes[0]] += d[0]; q[axes[1]] += d[1]; r[axes[0]] += d[0]; r[axes[1]] += d[1]
                    s = [tuple(v) in cells for v in (p, q, r)]
                    ao |= (3 if s[0] and s[1] else sum(s)) << (k * 2)
                if keep(x, y, z):
                    out += struct.pack('<bbbBB', x - 32, y, z - 30, f | kind << 3, ao)
        return b64(bytes(out))

    # 东南角那棵樱花树单独存一份，院子里再种两棵
    tree = {p: k for p, k in cells.items() if 'cherry' in kinds[k]}
    low = [min(p[i] for p in tree if 'log' in kinds[tree[p]]) for i in range(3)]
    return {'kinds': kinds, 'faces': faces(cells, lambda *p: True), 'tree': faces(tree, lambda *p: True), 'foot': [low[0] - 32, low[1], low[2] - 30],
            'flat': [-32, -30, plan['width'] - 32, plan['depth'] - 30]}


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
    face.flavor = 'woff'
    face.save(target / 'drafting.woff')


def main():
    p = argparse.ArgumentParser()
    p.add_argument('out', type=Path)
    p.add_argument('--client', type=Path, default=CLIENT)
    p.add_argument('--font', type=Path)
    a = p.parse_args()
    a.out.mkdir(parents=True, exist_ok=True)
    pack = Pack(a.client)
    skins = ASSETS / 'textures/entity'
    game = {'blocks': block_atlas(pack), 'pipes': pipe_models(), 'blades': blades(), 'island': island()}
    textures = {'industry': pack.project('block/industry'), 'water': tinted(first_frame(pack.vanilla('block/water_still')), (92, 158, 214)),
                'lava': first_frame(pack.vanilla('block/lava_still'))}
    for name in {f[0] for m in game['pipes'].values() for e in m for f in e['f'].values()}:
        textures[name] = Image.open(PIPES / f'textures/block/logistics/{name}.png').convert('RGBA')
    for *_, name in game['blades'].values():
        for folder in ('equipment/forging/', 'item/immortal_implements/', 'item/'):
            if (ASSETS / f'textures/{folder}{name}.png').exists():
                textures[name] = pack.project(folder + name)
                break
    game['textures'] = {n: png(first_frame(t)) for n, t in textures.items()}
    game['icons'] = {'home': png(pack.project('item/talisman_dongtian'))}
    game['beasts'] = {n: creature(ASSETS / f'beast/{n}_model.json', ASSETS / f'beast/{n}_animations.json', clips,
                                  Image.open(skins / n / f'{n}.png').convert('RGBA'), ASSETS / f'beast/{n}_surface.json') for n, clips in BEASTS.items()}
    game['beasts']['figure'] = creature(ASSETS / f'npc/{FIGURE}_model.json', ASSETS / f'npc/{FIGURE}_animations.json', FIGURE_CLIPS,
                                        Image.open(skins / 'cultivator' / f'{FIGURE}.png').convert('RGBA'))
    (a.out / 'data.js').write_text('window.GAME=' + json.dumps(game, ensure_ascii=False, separators=(',', ':')) + ';\n')
    for name in PAGES:
        if (HERE / name).exists():
            shutil.copy(HERE / name, a.out / name)
    shutil.copy(ROOT / 'tools/web/three.min.js', a.out / 'three.min.js')
    if a.font:
        text = ''.join((HERE / n).read_text() for n in PAGES if (HERE / n).exists())
        font(a.font, a.out, ''.join(sorted(set(text) | set('0123456789×%+-.,/（）《》「」：。，、 '))))
    print({k: len(json.dumps(v)) // 1024 for k, v in game.items()}, 'KB')


if __name__ == '__main__':
    main()
