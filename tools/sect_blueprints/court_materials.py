"""按各院原有底色重绘导入用图。运行 python3 -m tools.sect_blueprints.court_materials。"""
import argparse
import json
from pathlib import Path

from tools.block_relief import png


def generate(check):
    folder = Path(__file__).resolve().parents[2] / 'blueprints/sects/court_materials'
    spec = json.loads((folder / 'palette.json').read_bytes())
    for group, palette in spec['palettes'].items():
        if palette.keys() != spec['finishes'].keys():
            raise ValueError(f'{group} 的宗门材质不全')
        for role, base in palette.items():
            ident = f'{group}_{role}'
            target = folder / f'{ident}.png'
            data = png(spec['finishes'][role], base, ident)
            if check:
                if not target.is_file() or target.read_bytes() != data:
                    raise ValueError(f'{target} 与配色或画法不一致')
            else:
                target.write_bytes(data)


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--check', action='store_true')
    generate(parser.parse_args().check)
