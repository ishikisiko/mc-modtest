"""打包「州界 · 沉浸式自然拦阻」三维预览所需的 MC 1.21.1 方块、裂纹、道具与修士素材。

用法：python3 build.py <输出目录> [--client minecraft_1.21.1_client.jar]
"""
import argparse, base64, io, json, shutil, zipfile
from pathlib import Path
from PIL import Image

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
ASSETS = ROOT / 'src/main/resources/assets/yuanxian'
CLIENT = Path.home() / '.local/share/myvillage-drop-workbench/minecraft/artifacts/minecraft_1.21.1_client.jar'
PAGES = ('index.html', 'style.css', 'stage.js', 'kit.js', 'scene.js', 'app.js')

BLOCKS = (
    'grass_block_top grass_block_side dirt moss_block jungle_log jungle_log_top jungle_leaves '
    'deepslate deepslate_bricks deepslate_tiles tuff_bricks '
    'basalt_side basalt_top polished_basalt_side polished_basalt_top '
    'blackstone blackstone_top polished_blackstone polished_blackstone_bricks gilded_blackstone '
    'obsidian crying_obsidian magma bedrock '
    'netherrack crimson_nylium crimson_nylium_side shroomlight '
    'copper_block iron_block cobblestone oak_planks '
    'snow packed_ice prismarine_bricks dark_prismarine'
).split()

LEAVES = {'jungle_leaves': (62, 134, 54)}
TINTS = {'grass_block_top': (88, 152, 66)}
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
                r, g, b = (36, 62, 34)
            px[x, y] = (r * tint[0] // 255, g * tint[1] // 255, b * tint[2] // 255, 255)
    return image


def block_atlas(pack):
    side = 8
    assert len(BLOCKS) <= side * side, f'{len(BLOCKS)} > {side * side}'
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
            'lava': png(first_frame(pack.vanilla('block/lava_still'))),
            'water': png(tinted(first_frame(pack.vanilla('block/water_still')), (58, 146, 206))),
            'cobble': png(first_frame(pack.vanilla('block/cobblestone'))),
            'planks': png(first_frame(pack.vanilla('block/oak_planks'))),
            'crack1': png(pack.vanilla('block/destroy_stage_2')),
            'crack2': png(pack.vanilla('block/destroy_stage_5')),
            'crack3': png(pack.vanilla('block/destroy_stage_8')),
            'pearl': png(pack.vanilla('item/ender_pearl')),
            'bucket': png(pack.vanilla('item/water_bucket')),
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
    (a.out / 'data.js').write_text('window.INTERCEPT_DATA=' + json.dumps(game, ensure_ascii=False, separators=(',', ':')) + ';\n')
    for name in PAGES:
        if (HERE / name).exists():
            shutil.copy(HERE / name, a.out / name)
    shutil.copy(ROOT / 'tools/web/three.min.js', a.out / 'three.min.js')
    print('data.js KB:', round((a.out / 'data.js').stat().st_size / 1024, 1))


if __name__ == '__main__':
    main()
