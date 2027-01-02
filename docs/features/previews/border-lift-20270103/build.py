"""打包电梯整体美化方案预览所需的 MC 1.21.1 井道方块贴图与修士模型。

用法：python3 build.py <输出目录> [--client minecraft_1.21.1_client.jar]
"""
import argparse, base64, io, json, shutil, zipfile
from pathlib import Path
from PIL import Image

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
ASSETS = ROOT / 'src/main/resources/assets/yuanxian'
CLIENT = Path.home() / '.local/share/myvillage-drop-workbench/minecraft/artifacts/minecraft_1.21.1_client.jar'
PAGES = ('index.html', 'style.css', 'stage.js', 'kit.js', 'lifts.js', 'app.js')

BLOCKS = (
    'stone stone_bricks mossy_stone_bricks chiseled_stone_bricks polished_andesite '
    'tuff tuff_bricks chiseled_tuff_bricks chiseled_tuff_bricks_top '
    'deepslate deepslate_bricks deepslate_tiles polished_deepslate '
    'prismarine_bricks dark_prismarine sea_lantern '
    'blackstone polished_blackstone_bricks '
    'dark_oak_log dark_oak_log_top dark_oak_planks '
    'ochre_froglight_top ochre_froglight_side'
).split()

FIGURE = 'cultivator_m_03_01_a'
FIGURE_CLIPS = {'idle', 'walk'}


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

def block_atlas(pack):
    side = 8
    sheet, index = Image.new('RGBA', (side * 16, side * 16)), {}
    for i, name in enumerate(BLOCKS):
        tile = first_frame(pack.vanilla('block/' + name))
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
        'beasts': {
            'figure': creature(
                ASSETS / f'npc/{FIGURE}_model.json',
                ASSETS / f'npc/{FIGURE}_animations.json',
                FIGURE_CLIPS,
                Image.open(skins / 'cultivator' / f'{FIGURE}.png').convert('RGBA'),
            ),
        },
    }
    (a.out / 'data.js').write_text('window.LIFT_DATA=' + json.dumps(game, ensure_ascii=False, separators=(',', ':')) + ';\n')
    for name in PAGES:
        if (HERE / name).exists():
            shutil.copy(HERE / name, a.out / name)
    shutil.copy(ROOT / 'tools/web/three.min.js', a.out / 'three.min.js')
    print('data.js KB:', round((a.out / 'data.js').stat().st_size / 1024, 1))


if __name__ == '__main__':
    main()
