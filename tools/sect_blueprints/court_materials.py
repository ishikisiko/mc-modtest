"""按各院原有底色重绘导入用图。运行 python3 -m tools.sect_blueprints.court_materials。"""
import argparse
import io
import json
from pathlib import Path

from PIL import Image

from tools.block_relief import png


def lantern_texture(palette, shade):
    base = bytes.fromhex(palette['lamp_glass' if shade else 'ridge_metal'][1:])
    image = Image.new('RGB', (32, 32))
    for y in range(32):
        for x in range(32):
            grain = (x * 29 + y * 7 + x * y * 3) % 9 - 4
            if shade:
                # 八格方罩的折角略深，中央留出一片连续灯纸。
                u = min(abs(x - 15.5) / 8, 1)
                v = min(abs(y - 16.5) / 9, 1)
                glow = 1 - (.52 * u ** 2 + .48 * v ** 2)
                if x in (9, 22) or y in (7, 24):
                    glow -= .48
                if x in (11, 20) and y in (9, 22):
                    glow -= .24
                rgb = [base[0] + 62 + 47 * glow, base[1] + 26 + 69 * glow, base[2] - 8 + 80 * glow]
            else:
                scale = .54 + .16 * (x % 4 == 2) + .08 * (y % 4 == 0)
                if y in (4, 26, 30):
                    scale, grain = 1.18, 7
                elif y in (7, 29):
                    scale = .38
                rgb = [v * scale for v in base]
            image.putpixel((x, y), tuple(max(0, min(255, round(v + grain))) for v in rgb))
    stream = io.BytesIO()
    image.save(stream, format="PNG")
    return stream.getvalue()


def generate(check):
    folder = Path(__file__).resolve().parents[2] / 'blueprints/sects/court_materials'
    spec = json.loads((folder / 'palette.json').read_bytes())
    for group, palette in spec['palettes'].items():
        if palette.keys() != spec['finishes'].keys():
            raise ValueError(f'{group} 的宗门材质不全')
        for role, base in {**palette, 'lamp_frame': palette['ridge_metal']}.items():
            ident = f'{group}_{role}'
            target = folder / f'{ident}.png'
            if role in ('lamp_frame', 'lamp_glass'):
                data = lantern_texture(palette, role == 'lamp_glass')
            else:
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
