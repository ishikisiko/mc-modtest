"""打包「东荒—灵岳 · 风鸣隧」三维纵切剖面预览所需的 MC 1.21.1 方块贴图与修士模型。

用法：python3 build.py <输出目录> [--client minecraft_1.21.1_client.jar]
"""
import argparse, base64, io, json, shutil, zipfile
from pathlib import Path
from PIL import Image

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
ASSETS = ROOT / 'src/main/resources/assets/yuanxian'
CLIENT = Path.home() / '.local/share/myvillage-drop-workbench/minecraft/artifacts/minecraft_1.21.1_client.jar'
PAGES = ('index.html', 'style.css', 'stage.js', 'tunnel.js', 'app.js')

BLOCKS = (
    'grass_block_top grass_block_side dirt stone andesite cobblestone mossy_cobblestone '
    'stone_bricks mossy_stone_bricks cracked_stone_bricks chiseled_stone_bricks smooth_stone polished_andesite '
    'tuff tuff_bricks polished_tuff chiseled_tuff_bricks chiseled_tuff_bricks_top '
    'deepslate deepslate_bricks deepslate_tiles polished_deepslate '
    'blackstone polished_blackstone polished_blackstone_bricks gilded_blackstone crying_obsidian bedrock '
    'dark_oak_log dark_oak_log_top dark_oak_leaves dark_oak_planks stripped_dark_oak_log stripped_dark_oak_log_top '
    'spruce_log spruce_log_top spruce_leaves spruce_planks '
    'ochre_froglight_top ochre_froglight_side lantern iron_bars snow'
).split()

LEAVES = {
    'dark_oak_leaves': (66, 110, 44),
    'spruce_leaves': (74, 120, 82),
}
TINTS = {'grass_block_top': (110, 162, 76)}

FIGURE = 'cultivator_m_03_01_a'
FIGURE_CLIPS = {'idle', 'walk', 'sword_ready'}


def png(image):
    out = io.BytesIO()
    image.save(out, 'PNG', optimize=True)
    return 'data:image/png;base64,' + base64.b64encode(out.getvalue()).decode()

def load(path):
    return json.loads(Path(path).read_text())

def first_frame(image):
    return image.crop((0, 0, image.width, min(image.width, image.height)))

class Pack:
    def __init__(self, client):
        self.jar = zipfile.ZipFile(client)
    def vanilla(self, path):
        return Image.open(io.BytesIO(self.jar.read('assets/minecraft/textures/' + path + '.png'))).convert('RGBA')

def tinted(image, tint, solid=False):
    image = image.copy()
    px = image.load()
    for y in range(image.height):
        for x in range(image.width):
            r, g, b, a = px[x, y]
            if solid and a < 128:
                r, g, b = (48, 60, 44)
            px[x, y] = (r * tint[0] // 255, g * tint[1] // 255, b * tint[2] // 255, 255)
    return image

def block_atlas(pack):
    side = 8
    assert len(BLOCKS) <= side * side, f'{len(BLOCKS)} > {side*side}'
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

def creature(model_path, animation_path, clips, texture):
    doc = load(model_path)
    bones = [{'n': b['name'], 'p': b['parent'], 'o': b['pivot'], 'r': b['rotation'], 'c': b['cubes']} for b in doc['bones']]
    motion = {}
    for name, clip in load(animation_path)['clips'].items():
        if name in clips:
            motion[name] = {'n': clip['length'], 'l': clip['loop'], 'c': [
                [c['bone'], c['target'][0], [[k['time'], *k['value'], 1 if k['interp'] == 'catmullrom' else 0] for k in c['keyframes']]]
                for c in clip['channels']]}
    return {'scale': doc.get('scale', 1), 'size': [doc['texture']['width'], doc['texture']['height']],
            'bones': bones, 'clips': motion, 'skin': png(texture)}


def main():
    p = argparse.ArgumentParser()
    p.add_argument('out', type=Path)
    p.add_argument('--client', type=Path, default=CLIENT)
    a = p.parse_args()
    a.out.mkdir(parents=True, exist_ok=True)
    pack = Pack(a.client)
    skins = ASSETS / 'textures/entity'

    game = {
        'blocks': block_atlas(pack),
        'textures': {
            'water': png(tinted(first_frame(pack.vanilla('block/water_still')), (74, 152, 210))),
        },
        'beasts': {
            'figure': creature(
                ASSETS / f'npc/{FIGURE}_model.json',
                ASSETS / f'npc/{FIGURE}_animations.json',
                FIGURE_CLIPS,
                Image.open(skins / 'cultivator' / f'{FIGURE}.png').convert('RGBA'),
            ),
        },
    }
    (a.out / 'data.js').write_text('window.TUNNEL_DATA=' + json.dumps(game, ensure_ascii=False, separators=(',', ':')) + ';\n')
    for name in PAGES:
        if (HERE / name).exists():
            shutil.copy(HERE / name, a.out / name)
    shutil.copy(ROOT / 'tools/web/three.min.js', a.out / 'three.min.js')
    print('data.js KB:', round((a.out / 'data.js').stat().st_size / 1024, 1))


if __name__ == '__main__':
    main()
