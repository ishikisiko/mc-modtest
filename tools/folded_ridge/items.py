"""生成折山岭妖兽的两枚材料图标和物品模型。"""
import argparse
from pathlib import Path

from ..item_icons import png

ASSETS = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/yuanxian'


def outputs():
    for name in ('moss_lantern_wick', 'layered_rock_fin'):
        yield ASSETS/f'textures/item/{name}.png', png(name)
        yield ASSETS/f'models/item/{name}.json', (
            '{\n  "parent": "minecraft:item/generated",\n'
            f'  "textures": {{ "layer0": "yuanxian:item/{name}" }}\n'
            '}\n'
        ).encode()
    for name in ('lantern_carrier', 'cliff_ray'):
        yield ASSETS/f'models/item/{name}_spawn_egg.json', b'{\n  "parent": "minecraft:item/template_spawn_egg"\n}\n'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--check', action='store_true')
    options = parser.parse_args()
    for path, payload in outputs():
        if options.check:
            if not path.is_file() or path.read_bytes() != payload:
                raise SystemExit(f'折山岭物品资源需要重新生成 {path.name}')
        else:
            path.write_bytes(payload)


if __name__ == '__main__':
    main()
