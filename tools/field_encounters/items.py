"""Icons and models for the field encounter materials and temporary terrain."""
import argparse
import json
from pathlib import Path

from tools.gen_qingfeng_sword_model import encode_png

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / 'src/main/resources/assets/yuanxian'
MATERIALS = ('lotus_guard_plate', 'tide_crab_calcium', 'tide_salt_sac', 'hook_jaw_shell', 'packed_sand_stinger',
             'tide_dragon_scale', 'tidal_gorge_seal', 'stele_ape_marrow', 'old_pass_seal')
EGGS = ('tide_mud_crab', 'hook_jaw_scorpion', 'tide_dragon', 'stele_ape')


def files():
    from tools.item_icons import png
    for item in MATERIALS:
        yield ASSETS / f'textures/item/{item}.png', png(item)
        model={'parent':'minecraft:item/generated','textures':{'layer0':f'yuanxian:item/{item}'}}
        yield ASSETS / f'models/item/{item}.json', (json.dumps(model,indent=2)+'\n').encode()
    for item in EGGS:
        yield ASSETS / f'models/item/{item}_spawn_egg.json', b'{\n  "parent": "minecraft:item/template_spawn_egg"\n}\n'


    for block in ('encounter_tide_sheet', 'encounter_stele'):
        state = {'variants': {'': {'model': f'yuanxian:block/{block}'}}}
        yield ASSETS / f'blockstates/{block}.json', formatted(state)
    stele = {'parent':'minecraft:block/cube_column',
             'textures':{'end':'minecraft:block/sandstone_top','side':'minecraft:block/cut_sandstone'}}
    yield ASSETS / 'models/block/encounter_stele.json', formatted(stele)
    sheet = {'render_type':'minecraft:translucent',
             'textures':{'surface':'yuanxian:block/encounter_tide_sheet','particle':'yuanxian:block/encounter_tide_sheet'},
             'elements':[{'from':[0,15,0], 'to':[16,15.5,16],
                          'faces':{face:{'texture':'#surface'} for face in ('up','down')}}]}
    yield ASSETS / 'models/block/encounter_tide_sheet.json', formatted(sheet)
    colors = [(64,119,115,173),(67,123,119,176),(73,129,123,178),(91,150,138,184)]
    rows = [[colors[(x * 3 + z * 11 + ((x + z) % 11)**2) % 4] for x in range(16)] for z in range(16)]
    yield ASSETS / 'textures/block/encounter_tide_sheet.png', encode_png(rows)


def formatted(value):
    return (json.dumps(value,indent=2)+'\n').encode()


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check',action='store_true')
    options=parser.parse_args()
    for path,data in files():
        if options.check:
            if not path.is_file() or path.read_bytes()!=data:
                raise SystemExit(f'需要重新生成 {path.relative_to(ROOT)}')
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)


if __name__=='__main__':
    main()
