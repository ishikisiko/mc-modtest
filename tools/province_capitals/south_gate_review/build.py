"""只读发行包的谷口南关切片，导出原样、石砖与木廊三版离线对照。"""
import argparse
import gzip
import hashlib
import io
from itertools import product
import json
from pathlib import Path
import shutil
import sys
from zipfile import Path as ArchivePath, ZipFile

import numpy as np
from PIL import Image, ImageEnhance

HERE = Path(__file__).resolve().parent
TOOLS = HERE.parents[1]
sys.path[:0] = [str(TOOLS), str(TOOLS.parent)]
from buildgen.nbtread import read_gzipped_nbt, state_string
from province_capitals.gate_study.fittings import Fittings
from province_capitals.game.compile import canonical, identity
from province_capitals.south_gate_review import design
from province_capitals.web_review.export import checked, digest, save_atlas, texture, visible_runs
from runtime_resources.read import DirectoryResources

GATE_ID = 'donghuang-south'
TILE = 64
AIR = design.AIR
INVISIBLE = {AIR, 'minecraft:cave_air', 'minecraft:void_air', 'minecraft:light',
             'minecraft:structure_void', 'yuanxian:city_gate_passage'}


def data_path(reference):
    return 'data/' + reference.replace(':', '/', 1)


def split_state(state):
    name, _, properties = state.partition('[')
    return name, dict(p.split('=') for p in properties.rstrip(']').split(',') if p)


def load_gate(resources):
    frozen = json.loads(resources.read('data/yuanxian/worldplan/frozen_v11.json'))
    row = next(r for r in frozen['capitals']['bundles'] if r['region_id'] == 'donghuang')
    city = json.loads(resources.read(data_path(row['resource'])))
    if digest(canonical(identity(city))) != row['manifest_sha256']:
        raise ValueError('东荒官方城镇清单摘要不匹配')
    mechanism = next(g for g in city['city_gates'] if g['id'] == GATE_ID)
    entry = next(p for p in city['blueprint']['public_passages'] if p['owner'] == 'gate')
    cx, gate_y, door_z = mechanism['door']
    # 券洞前的公开通行区与移动平面相对于门台中心对称。东荒这座门正朝南。
    x_first, inside, x_last, outside = entry['bounds']
    cz = (inside + outside) // 2
    ground_y = gate_y - 1
    w, h, d = city['size']
    if (entry['facing'], mechanism['facing'], door_z - cz, cx, x_last - x_first + 1, entry['y']) != (
            'south', 'south', design.BACK - 1, (x_first + x_last) // 2, mechanism['span'], gate_y):
        raise ValueError('谷口南关的门址或方向已变动，请按新的切片核对试放范围')
    x0, x1 = max(0, cx - 66), min(w, cx + 67)
    z0, z1 = max(0, cz - 74), min(d, cz + design.FRONT + 1)
    # 机位在城市切片以外，沿实际出口标高与铺面增加三版共用的示意前景。
    z_end = z1 + 56
    origin = (x0, 0, z0)
    anchor = (cx, ground_y, cz)
    local = lambda pos: tuple(int(a - b) for a, b in zip(pos, origin))
    to_volume = lambda pos: local(tuple(a + b for a, b in zip(pos, anchor)))
    ids = {AIR: 0}

    def code(state):
        return ids.setdefault(state, len(ids))

    terrain = city['terrain']
    encoded = checked(resources, data_path(terrain['resource']), terrain['sha256'])
    crop = np.frombuffer(gzip.decompress(encoded), '<i2').reshape(d, w)[z0:z1, x0:x1].T
    heights = np.concatenate((crop, np.repeat(crop[:, -1:], z_end - z1, axis=1)), axis=1)
    px = cx - x0
    low, high = px - entry['width'] // 2, px + entry['width'] // 2 + 1
    heights[low:high, z1-z0:] = ground_y
    volume = np.zeros((x1 - x0, h, z_end - z0), np.uint16)
    near, entities, used_tiles = {}, {}, 0
    top, below, deep = [code(terrain[k]) for k in ('top_block', 'subsurface_block', 'fill_block')]
    for y in range(h):
        depth = heights - y
        volume[:, y, :] = np.select((depth == 0, (depth > 0) & (depth <= terrain['subsurface_depth']), depth > 0),
                                     (top, below, deep))
    for tile in city['tiles']:
        x, z = tile['x'], tile['z']
        if x+16 <= x0 or x >= x1 or z+16 <= z0 or z >= z1:
            continue
        namespace, key = tile['template'].split(':', 1)
        path = f'data/{namespace}/structure/{key}.nbt'
        _, nbt = read_gzipped_nbt(io.BytesIO(checked(resources, path, tile['sha256'])))
        states = [state_string(b) for b in nbt['palette']]
        encoded = [code(state) for state in states]
        used_tiles += 1
        for b in nbt['blocks']:
            dx, y, dz = b['pos']
            u, v = x+dx, z+dz
            if not (x0 <= u < x1 and z0 <= v < z1):
                continue
            volume[u-x0, y, v-z0] = encoded[b['state']]
            rel = (u-cx, y-ground_y, v-cz)
            if all(k in interval for k, interval in zip(rel, design.SCOPE)):
                state = states[b['state']]
                if state != AIR:
                    near[rel] = state
                if 'nbt' in b:
                    entities[rel] = b['nbt']
    if set(entities) != {design.SIGN} or not near.get(design.SIGN, '').startswith('minecraft:dark_oak_wall_sign['):
        raise ValueError('门匾和其他方块实体与试放范围不符')
    sign_text = json.loads(entities[design.SIGN]['front_text']['messages'][0])['text']
    for x in range(low, high):
        volume[x, ground_y, z1-z0:] = volume[x, ground_y, z1-z0-1]

    # 保住实际机械平面及门槽，逐格对照道路表面的方块和其上方已声明的可走空间。
    track = [local((x, y, door_z)) for x, y in product(range(x_first, x_last+1),
                                                          range(gate_y, gate_y+mechanism['height']))]
    if any(not next_state.startswith('yuanxian:city_gate_passage[')
           for next_state in state_at(volume, ids, track)):
        raise ValueError('正式门扇移动平面的占格不完整')
    controller = local(mechanism['controller'])
    if not state_at(volume, ids, [controller])[0].startswith('yuanxian:city_gate_winch['):
        raise ValueError('正式绞盘不在声明的位置')
    clearance = [local((x, y+dy, z)) for x, y, z in entry['surface_columns'] for dy in range(entry['height'])]
    for p, state in zip(clearance, state_at(volume, ids, clearance)):
        if split_state(state)[0] not in INVISIBLE:
            raise ValueError(f'正式门洞的道路净空缺了一格：{p}')
    road_surface = {local((x, y-1, z)) for x, y, z in entry['surface_columns']}
    slots = {local((x, y, z)) for x, y, z in product(range(cx-mechanism['span']-1, cx+mechanism['span']+2),
                                                       range(ground_y, gate_y+mechanism['height']+2),
                                                       range(door_z-1, door_z+1))}
    protected = set(clearance) | road_surface | slots | {controller, to_volume(design.SIGN), to_volume(design.SIGN_BACK)}
    x, y, z = local(anchor)
    shot = dict(door=[px+.5, gate_y, door_z-z0+.5], sign=list(to_volume(design.SIGN)), signText=sign_text,
                facing=mechanism['facing'], span=mechanism['span'], height=mechanism['height'],
                focus=[x+.5, y+8, z+.5], size=list(volume.shape),
                views={
                    'road': dict(eye=[x+.5, y+2.62, z+49.5], target=[x+.5, y+9.5, z+.5], fov=39),
                    'oblique': dict(eye=[x+34.5, y+11.5, z+35.5], target=[x+.5, y+8, z+.5], fov=42),
                    'near': dict(eye=[x-7.5, y+2.62, z+18.5], target=[x+.5, y+7.5, z+.5], fov=55),
                })
    return volume, ids, near, to_volume, protected, shot, used_tiles, row['bundle_sha256']


def state_at(volume, ids, positions):
    states = {i: state for state, i in ids.items()}
    return [states[volume[p]] for p in positions]


def sample_volume(base, ids, original, sample, transform, protected):
    output = base.copy()
    changed = 0
    for p in original.keys() | sample.keys():
        old, new = original.get(p, AIR), sample.get(p, AIR)
        if old == new:
            continue
        coord = transform(p)
        if coord in protected or base[coord] != ids[old]:
            raise ValueError(f'试放将覆盖正式机关、道路或范围外方块：{p} {old} → {new}')
        output[coord] = ids.setdefault(new, len(ids))
        changed += 1
    return output, changed


def shadows(solid):
    shadow = np.zeros_like(solid)
    for dy in range(1, 19):
        shift = (round(-.55*dy), dy, round(.8*dy))
        dest = tuple(slice(max(0, -n), size-max(0, n)) for n, size in zip(shift, solid.shape))
        source = tuple(slice(max(0, n), size-max(0, -n)) for n, size in zip(shift, solid.shape))
        shadow[dest] |= solid[source]
    return shadow


def write_sample(out, slug, volume, codes, shot, res, vanilla):
    fits = Fittings(vanilla, {}, res)
    # 保留台阶、栅栏、梯子和吊灯的真实几何，不把这些构件按整块画出来。
    unique = set(map(int, np.unique(volume)))
    palette = {}
    for state, code in codes.items():
        if code == 0 or code not in unique:
            continue
        name, props = split_state(state)
        mask = volume == code
        if name in INVISIBLE or name.endswith('_wall_sign'):
            volume[mask] = 0
            continue
        nbt = {'Name': name, 'Properties': props}
        detailed = fits.detailed_states([nbt])
        if name == 'minecraft:stripped_spruce_log':
            log = design.block('stripped_spruce_log', axis=props.get('axis', 'y'))
            if log not in fits.models:
                fits.models[log] = fits.bake(log)
            detailed[0] = log
        if detailed:
            fits.cells.update((tuple(p), detailed[0]) for p in np.argwhere(mask))
        else:
            palette[code] = name
    shade = shadows(volume != 0)
    parts = fits.export(volume, (0, 0, 0), out, slug)
    count = len(codes)
    volume[shade & (volume != 0)] += count
    with gzip.GzipFile(out / f'{slug}.faces.gz', 'wb', mtime=0) as result:
        for run in visible_runs(volume):
            result.write(run)
    cols = int(np.ceil(np.sqrt(2*count)))
    atlas = Image.new('RGB', (cols*TILE, cols*TILE))
    for code, name in palette.items():
        tile = texture(name, res, vanilla, TILE)
        atlas.paste(tile, (code % cols*TILE, code // cols*TILE))
        shade_id = code + count
        atlas.paste(ImageEnhance.Brightness(tile).enhance(.81), (shade_id % cols*TILE, shade_id // cols*TILE))
    save_atlas(atlas, out, slug, cols, TILE)
    return dict(**shot, parts=parts, cols=cols, tileSize=TILE)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for arg in ('jar', 'vanilla', 'out'):
        parser.add_argument(arg, type=Path)
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    with args.jar.open('rb') as handle:
        sha256 = hashlib.file_digest(handle, 'sha256').hexdigest()
    with ZipFile(args.jar) as archive, ZipFile(args.vanilla) as vanilla:
        res = DirectoryResources(ArchivePath(archive))
        base, ids, current, transform, protected, shot, tiles, bundle = load_gate(res)
        stone = design.stone_test(current)
        gallery = design.gallery_test(stone)
        design.check_samples(current, stone, gallery)
        meta = dict(jar=args.jar.name, sha256=sha256, bundle=bundle, tiles=tiles,
                    protected=len(protected), samples={})
        for slug, sample in [('current', current), ('stone', stone), ('gallery', gallery)]:
            volume, changed = sample_volume(base, ids, current, sample, transform, protected)
            meta['samples'][slug] = dict(**write_sample(args.out, slug, volume, ids, shot, res, vanilla), changed=changed)
        for material, name in [('manor_town_forged_iron', 'iron'), ('manor_town_chestnut_frame', 'plank')]:
            for prefix in ('current', 'study'):
                texture('yuanxian:'+material, res, vanilla).save(args.out / f'{prefix}-{name}.png')
        texture('minecraft:dark_oak_planks', res, vanilla).save(args.out / 'sign-wood.png')
    for root, files in [(HERE, ('index.html', 'review.js')),
                        (TOOLS / 'web', ('three.min.js', 'OrbitControls.js')),
                        (HERE.parent / 'web_review', ('viewer.js',)),
                        (HERE.parent / 'gate_study', ('doors.js',))]:
        for file in files:
            shutil.copyfile(root / file, args.out / file)
    (args.out / 'review.json').write_text(json.dumps(meta, ensure_ascii=False, indent=2)+'\n')
    print(f'{tiles} 个已校验切片；{len(protected)} 格道路、门槽、绞盘及匾额未变；'
          f'换材 {meta["samples"]["stone"]["changed"]} 格，木廊稿 {meta["samples"]["gallery"]["changed"]} 格。')


if __name__ == '__main__':
    main()
