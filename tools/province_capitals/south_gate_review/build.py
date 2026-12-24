"""只读发行包的谷口南关切片，导出城门与相邻城墙纹理的离线对照。"""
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
from province_capitals.renovation.terrain import PAVE, STONE
from province_capitals.south_gate_review import design, wall_texture, west_end
from province_capitals.web_review.export import checked, digest, save_atlas, texture, visible_runs
from runtime_resources.read import DirectoryResources

GATE_ID = 'donghuang-south'
TILE = 64
WALL_VARIANTS = ('-wall', '-wall-vanilla', '-wall-masonry')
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
    # 西边包进谷口崖壁和登崖墙，好看清角台、水洞与崖脚的关系。
    x0, x1 = max(0, cx - 108), min(w, cx + 67)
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
    # 游戏在 perimeter_cliff 标出的城缘把裸露岩层往城外接。示意前景在这些列沿用最后一排的地层，
    # 避免崖面在切边处断成草土。
    if z1 != d:
        raise ValueError('切片没有到达城南边缘，无法按城缘岩层接续前景')
    south = terrain['perimeter_cliff']['edges'][1][x0:x1]
    edge = z1 - z0 - 1
    for x in (i for i, flag in enumerate(south) if flag == '1'):
        top = int(heights[x, edge + 1]) + 1
        volume[x, :top, edge+1:] = volume[x, :top, edge, None]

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
                    'wall': dict(eye=[x+40.5, y+4.62, z+15.5], target=[x+30.5, y+3.4, z-1.5], fov=40),
                    'wall-top': dict(eye=[x+39.5, y+17, z+14.5], target=[x+30.5, y+4.4, z-1.5], fov=42),
                    'corner': dict(eye=[x-21.5, y+8, z+32.5], target=[x-31.5, y+5, z-9.5], fov=62),
                    'corner-near': dict(eye=[x-37.5, y+5, z+12.5], target=[x-61.5, y+8, z-13.5], fov=55),
                    'corner-top': dict(eye=[x-30.5, y+42, z+34.5], target=[x-66.5, y+12, z-21.5], fov=48),
                    'corner-inside': dict(eye=[x-40.5, y+14, z-30.5], target=[x-60.5, y+8, z-10.5], fov=50),
                })
    wall = city['town_wall']
    wall_faces = wall_texture.wall_cells(volume, (x0, z0), x, design.GATE_WIDTH, wall['points'],
                                         body=ids[wall['material']], coping=ids[PAVE], parapet=ids[STONE])
    west = dict(origin=(x0, z0), heights=heights, points=wall['points'], wall=wall['material'])
    return volume, ids, near, to_volume, protected, shot, used_tiles, row['bundle_sha256'], wall_faces, west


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


def use_top_tiles(run, ids):
    faces = np.frombuffer(run, dtype='<u2').reshape(-1, 6).copy()
    upwards = faces[:, 0] == 3  # visible_runs 的 +Y 面
    faces[upwards, 5] = ids[faces[upwards, 5]]
    return faces.tobytes()


def write_sample(out, slug, volume, codes, shot, res, vanilla, *, wall_faces=None, wall_style=None):
    """wall_style 为空时另存三种墙面图集；给定时墙面直接用该样式画进本版图集。"""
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
    slots, top_slots = {}, {}

    def wall_slot(source, material):
        key = (source, material)
        code = slots.setdefault(key, len(codes) + len(slots))
        palette[code] = palette[source]
        return code

    if wall_faces:
        # 各版共用同一套面和阴影。上表面可与侧面分开绘制。
        for source, mask, material, top in wall_texture.trial_slots(wall_faces):
            if not mask.any():
                continue
            if not np.all(volume[mask] == source):
                raise ValueError('木廊改稿与城墙纹理试放重叠')
            code = wall_slot(source, material)
            volume[mask] = code
            if top:
                top_slots[code] = wall_slot(source, top)
    shade = shadows(volume != 0)
    details = fits.export(volume, (0, 0, 0), out, slug)
    count = len(codes) + len(slots)
    volume[shade & (volume != 0)] += count
    top_ids = np.arange(2*count, dtype='<u2')
    for side, top in top_slots.items():
        top_ids[side] = top
        top_ids[side+count] = top+count
    with gzip.GzipFile(out / f'{slug}.faces.gz', 'wb', mtime=0) as result:
        for run in visible_runs(volume):
            result.write(use_top_tiles(run, top_ids) if top_slots else run)
    cols = int(np.ceil(np.sqrt(2*count)))
    atlas = Image.new('RGB', (cols*TILE, cols*TILE))

    def paint(code, tile):
        atlas.paste(tile, (code % cols*TILE, code // cols*TILE))
        shade_id = code + count
        atlas.paste(ImageEnhance.Brightness(tile).enhance(.81), (shade_id % cols*TILE, shade_id // cols*TILE))

    for code, name in palette.items():
        paint(code, texture(name, res, vanilla, TILE))
    if slots:
        bricks = texture('minecraft:stone_bricks', res, vanilla, 16)
        stone = texture('minecraft:stone', res, vanilla, 16)
        masonry = wall_texture.masonry_tiles(bricks, stone, TILE)
        vanilla_bricks = bricks.resize((TILE, TILE), Image.Resampling.NEAREST)
        wall_tiles = {
            '-wall': lambda name: wall_texture.previous_tile(name, TILE),
            '-wall-vanilla': lambda _: vanilla_bricks,
            '-wall-masonry': masonry.__getitem__,
        }
        if wall_style:
            for (_, name), code in slots.items():
                paint(code, wall_tiles[wall_style](name))
    save_atlas(atlas, out, slug, cols, TILE)
    if slots and not wall_style:
        geometry = ('.faces.gz', '.fittings.gz', '.fittings.png', '.fittings-colors.png') if details else ('.faces.gz',)
        for suffix in WALL_VARIANTS:
            alternate = slug + suffix
            for (_, name), code in slots.items():
                paint(code, wall_tiles[suffix](name))
            save_atlas(atlas, out, alternate, cols, TILE)
            for suffix in geometry:
                shutil.copyfile(out / (slug+suffix), out / (alternate+suffix))
    return dict(**shot, fittings=details, cols=cols, tileSize=TILE)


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
        base, ids, current, transform, protected, shot, tiles, bundle, wall_faces, west = load_gate(res)
        stone = design.stone_test(current)
        gallery = design.gallery_test(stone)
        design.check_samples(current, stone, gallery)
        meta = dict(jar=args.jar.name, sha256=sha256, bundle=bundle, tiles=tiles,
                    protected=len(protected), samples={},
                    wallTextureCells={key: int(mask.sum()) for key, (_, mask) in wall_faces.items()})
        for slug, sample in [('current', current), ('stone', stone), ('gallery', gallery)]:
            volume, changed = sample_volume(base, ids, current, sample, transform, protected)
            trial = wall_faces if slug == 'gallery' else None
            if trial:
                corner, corner_changed = west_end.rebuild(volume, ids, west['origin'], west['heights'],
                                                          west['points'], west['wall'])
                if any(corner[p] != volume[p] for p in protected):
                    raise ValueError('西端试放改到了门洞、门槽或绞盘')
            assets = write_sample(args.out, slug, volume, ids, shot, res, vanilla, wall_faces=trial)
            meta['samples'][slug] = dict(**assets, changed=changed)
            if trial:
                for suffix in WALL_VARIANTS:
                    meta['samples'][slug+suffix] = meta['samples'][slug]
        # 西端版在木廊和薄压顶墙面之上重砌角台以西的墙，墙面识别不再避让旧角台。
        x0, z0 = west['origin']
        corner_faces = wall_texture.wall_cells(
            corner, (x0, z0), int(transform((0, 0, 0))[0]), design.GATE_WIDTH, west['points'],
            body=ids[west['wall']], coping=ids[PAVE], parapet=ids[STONE], west_end=None)
        assets = write_sample(args.out, 'corner', corner, ids, shot, res, vanilla,
                              wall_faces=corner_faces, wall_style='-wall-masonry')
        meta['samples']['corner'] = dict(**assets, changed=corner_changed + meta['samples']['gallery']['changed'])
        meta['westEnd'] = dict(tower=west_end.TOWER, wallTop=west_end.WALL_TOP, deck=west_end.DECK,
                               wallTextureCells={k: int(m.sum()) for k, (_, m) in corner_faces.items()})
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
    print(f'相邻墙体试纹理 {sum(meta["wallTextureCells"].values())} 格，共用木廊版几何。')
    print(f'西端角台版在木廊版之外改动 {corner_changed} 格。')


if __name__ == '__main__':
    main()
