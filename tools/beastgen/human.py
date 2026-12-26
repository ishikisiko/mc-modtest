"""Convert the approved human-sized bosses to native beast data, cuboids and clips."""

from __future__ import annotations

import argparse
import base64
from functools import lru_cache
import json
import math
import subprocess
from types import SimpleNamespace

from tools.language_assets import language_text, load_language
from tools.gen_qingfeng_sword_model import encode_png
from . import anim, cuboid
from .build import REPO, RESOURCES

ROSTER = REPO / 'blueprints/beasts/human_bosses/roster.json'
RIG = REPO / 'art/entities/human_bosses/poses.cjs'
NAMES = ('lu_tingzhou', 'han_fushan', 'wen_jiansu')
TICKS = 20
AXES = (1, -1, -1)  # ModelPart uses down and backward for positive Y and Z.


def combat_move(row, maximum):
    radius = row['radius']
    height = row['height']
    lock = row['beats'][0]
    return {
        'id': 'yuanxian:' + row['id'], 'animation': row['id'],
        'total_ticks': row['ticks'], 'windup_ticks': row['active'][0], 'turn_lock_tick': lock,
        'active_ticks': row['active'], 'immune_ticks': row['poise'], 'damage_multiplier': row['damage'][0],
        'maximum_targets': maximum, 'use_range': row['use'], 'cooldown_ticks': row['cooldown'], 'weight': row['weight'],
        # HumanBossEntity executes the authored steps with collision rather than a one-frame impulse.
        'lunge': {'tick': lock, 'forward_min': 0, 'forward_max': 0, 'up': 0},
        'hit': {'forward': [0, row['reach']], 'half_width': radius,
                'height': [round(height - radius, 5), round(height + radius, 5)]},
        'knockback': dict(zip(('strength', 'lift'), row['push'], strict=True)),
        **({'maneuver': row['maneuver']} if 'maneuver' in row else {}),
    }


def formatted(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + '\n').encode()


def support_files():
    rules = json.loads(ROSTER.read_text(encoding='utf-8'))
    if rules['schema'] != 1 or set(rules['fighters']) != set(NAMES):
        raise ValueError('人形首领目录与造型不一致')
    translations = {'entity.yuanxian.human_boss.bossbar': '%1$s · %2$s · %3$s'}
    index = RESOURCES / 'data/yuanxian/beast/index.json'
    catalog = json.loads(index.read_text(encoding='utf-8'))
    for name, row in rules['fighters'].items():
        key = 'yuanxian:' + name
        if key not in catalog['beasts']:
            catalog['beasts'].append(key)
        translations[f'entity.yuanxian.{name}'] = row['name']
        translations[f'item.yuanxian.{name}_spawn_egg'] = row['name'] + '生成蛋'
        translations[f'entity.yuanxian.{name}.role'] = row['role']
        moves = row['moves']
        yield RESOURCES / f'data/yuanxian/beast/{name}.json', formatted({
            'schema': 1, 'entity': key, 'attributes': row['attributes'], 'chase': row['chase'],
            'stagger': {'animation': 'stagger'},
            'moves': [combat_move(art, rules['body']['max_targets']) for art in moves],
        })
        yield RESOURCES / f'data/yuanxian/loot_table/entities/{name}.json', formatted({
            'type': 'minecraft:entity', 'pools': [],
        })
        yield RESOURCES / f'assets/yuanxian/models/item/{name}_spawn_egg.json', formatted({
            'parent': 'minecraft:item/template_spawn_egg',
        })
        details = {}
        for art in moves:
            translations['move.yuanxian.' + art['id']] = art['name']
            details[art['id']] = {
                'kind': art['id'].upper(),
                'beats': art['beats'], 'steps': art.get('steps', []), 'offset': art.get('offset', 0),
                'followups': art['damage'][1:],
                'cues': {tick: sound for tick, sound in zip([0, *art['beats']], art['cues'], strict=True) if sound},
            }
        rules['fighters'][name] = {
            'realm': row['realm'], 'stage': row['stage'], 'egg': [int(c, 16) for c in row['egg']],
            'spacing': row['spacing'], 'sidestep': row['sidestep'],
            'arts': details,
        }
    yield index, formatted(catalog)
    yield RESOURCES / 'data/yuanxian/beast/human_bosses.json', formatted(rules)
    yield RESOURCES / 'assets/yuanxian/textures/entity/human_bosses/art.png', encode_png([[(255, 255, 255, 255)]])
    language = RESOURCES / 'assets/yuanxian/lang/zh_cn.json'
    old = load_language(language.read_text(encoding='utf-8'))
    yield language, language_text(old, old | translations).encode()


def coordinates(position):
    return tuple(v * sign / 2 for v, sign in zip(position, AXES, strict=True))


def rotation(angles):
    return tuple(v * sign for v, sign in zip(angles, AXES, strict=True))


@lru_cache(maxsize=1)
def source(name):
    raw = subprocess.check_output(['node', str(RIG), str(ROSTER), name], cwd=REPO)
    result = json.loads(raw)
    # A face, braid or seam fixed to its parent is baked into that parent's mesh.
    # Retain joints with any local motion, their ancestors and explicit sockets.
    nodes = result['bind']
    bones = {}
    poses = [frame for clip in result['clips'].values() for frame in clip['frames']]
    for i, node in enumerate(nodes):
        if 'label' not in node and all(pose[i] == poses[0][i] for pose in poses):
            continue
        j = i
        while j >= 0 and j not in bones:
            bones[j] = nodes[j].get('label', f'joint_{j}')
            j = nodes[j]['parent']
    result['bones'] = dict(sorted(bones.items()))
    return result


def model(name):
    data = source(name)
    bones = [cuboid.Bone('root', None, (0, 24, 0))]
    names = data['bones']
    for i, key in names.items():
        node = data['bind'][i]
        bone = cuboid.Bone(key, names.get(node['parent'], 'root'), coordinates(node['position']),
                           rotation(node['rotation']))
        if key in ('boot_r', 'boot_l'):
            # Native gait sampling needs the planted sole in addition to its visible triangle mesh.
            bone.cubes.append(cuboid.Cube(key + '_sole', (-1.5, -1, -2), (3, 1, 4)))
        bones.append(bone)
    body = json.loads(ROSTER.read_text(encoding='utf-8'))['body']
    return cuboid.Model('yuanxian:' + name, bones, {'bone': 'head', 'max_yaw': 40, 'max_pitch': 25}, body['shadow'])


def clip_tracks(data, frame):
    for i, label in data['bones'].items():
        bind = data['bind'][i]
        local = frame[i]
        x, y, z = coordinates(value - base for value, base in zip(local[:3], bind['position'], strict=True))
        angles = rotation(value - base for value, base in zip(local[3:6], bind['rotation'], strict=True))
        yield label, (x, -y, z), angles, local[6:]


def clips(name):
    data = source(name)
    result = []
    for key, clip in data['clips'].items():
        previous = {}
        keys = []
        for t, frame in enumerate(clip['frames']):
            pose = {}
            for label, position, angles, scale in clip_tracks(data, frame):
                # Keep a full turn continuous when a moving forearm crosses atan2's seam.
                before = previous.get(label, (0, 0, 0))
                angles = tuple(a + (b - a + 180) % 360 - 180 for a, b in zip(before, angles))
                previous[label] = angles
                values = {'position': position, 'rotation': angles}
                if scale:
                    values['scale'] = scale
                pose[label] = values
            keys.append(anim.Key(t / TICKS, pose, 'linear'))
        result.append(anim.Clip(key, keys[-1].time, clip['loop'], keys))
    return result


def simplified(keys, tolerance):
    """Keep the release frames sharp without shipping every stationary tick."""
    def interior(left, right):
        if right <= left + 1:
            return []
        a, b = keys[left]['value'], keys[right]['value']
        def error(i):
            t = (i-left) / (right-left)
            return max(abs(x + t*(y-x) - v) for x, y, v in zip(a, b, keys[i]['value']))
        middle = max(range(left + 1, right), key=error)
        if error(middle) <= tolerance:
            return []
        return interior(left, middle) + [keys[middle]] + interior(middle, right)
    return [keys[0], *interior(0, len(keys) - 1), keys[-1]]


def atlas(nodes):
    tiles = {}
    for node in nodes:
        for face in node.get('faces', ()):
            tile = (face['width'], face['height'], face['rgba'], node['mat'])
            face['tile'] = tiles.setdefault(tile, len(tiles))
    # A one-texel duplicated gutter on all four sides protects the upright pixel faces.
    rectangles = sorted([(i, w + 2, h + 2) for (w, h, _, _), i in tiles.items()],
                        key=lambda row: (-row[2], -row[1], row[0]))
    width = 256
    offsets, used = cuboid._skyline_pack(rectangles, width)
    height = 1 << (used - 1).bit_length()
    image = [[(0, 0, 0, 0)] * width for _ in range(height)]
    light = [[(0, 0, 0, 0)] * width for _ in range(height)]
    for (w, h, rgba, material), index in tiles.items():
        u, v = offsets[index]
        pixels = base64.b64decode(rgba)
        for row in range(-1, h + 1):
            y = min(h - 1, max(0, row))
            for col in range(-1, w + 1):
                x = min(w - 1, max(0, col))
                p = (x + y * w) * 4
                r, g, b, emission = pixels[p:p+4]
                image[v + row + 1][u + col + 1] = (r, g, b, 255)
                if emission or material in ('jadeStone', 'ringCopper'):
                    strength = emission / 255 if emission else .23
                    light[v + row + 1][u + col + 1] = tuple(round(c * strength) for c in (r, g, b)) + (255,)
    return (width, height), image, light, offsets


def triangles(node, matrix, offsets, atlas_size):
    for index, face in enumerate(node['faces']):
        axis, side = index // 2, 1 if index % 2 else -1
        horizontal = 2 if axis == 0 else 0
        vertical = 2 if axis == 1 else 1
        ox, oy = offsets[face['tile']]
        vertices = []
        for u, v in ((0, 0), (1, 0), (1, 1), (0, 1)):
            point = [0., 0., 0.]
            point[axis] = side * node['size'][axis] / 2
            point[horizontal] = (u - .5) * node['size'][horizontal]
            point[vertical] = (v - .5) * node['size'][vertical]
            position = cuboid.mat_apply(matrix, coordinates(point))
            uv = ((ox + 1 + u * face['width']) / atlas_size[0], (oy + 1 + v * face['height']) / atlas_size[1])
            vertices.append([round(n, 6) for n in (*position, *uv)])
        if side != (-1, -1, 1)[axis]:
            vertices.reverse()
        yield vertices[0] + vertices[1] + vertices[2]
        yield vertices[0] + vertices[2] + vertices[3]


def finalize(built):
    data = source(built.name)
    nodes = data['bind']
    size, built.texture, built.glow, offsets = atlas(nodes)
    parts, transforms = {}, {}
    for i, node in enumerate(nodes):
        if i in data['bones']:
            bone, matrix = data['bones'][i], cuboid.mat_identity()
        else:
            bone, parent = transforms[node['parent']]
            local = cuboid.bone_matrix(coordinates(node['position']), tuple(map(math.radians, rotation(node['rotation']))))
            matrix = cuboid.mat_mul(parent, local)
        transforms[i] = bone, matrix
        if 'size' in node:
            parts.setdefault(bone, []).extend(triangles(node, matrix, offsets, size))
    built.model.texture_size = size
    built.model.surface = {'schema': 1, 'id': built.model.id, 'parts': [
        {'bone': bone, 'triangles': faces} for bone, faces in parts.items()
    ]}
    built.surface = built.model.surface
    built.model_doc = cuboid.model_json(built.model)
    built.model_doc['surface_mesh'] = f'yuanxian:beast/{built.name}_surface.json'
    for clip in built.anim_doc['clips'].values():
        for channel in clip['channels']:
            tolerance = {'rotation': .18, 'position': .018, 'scale': .002}[channel['target']]
            channel['keyframes'] = simplified(channel['keyframes'], tolerance)


def extra_outputs(built):
    path = RESOURCES / f'assets/yuanxian/beast/{built.name}_surface.json'
    return {path: (json.dumps(built.model.surface, separators=(',', ':')) + '\n').encode()}


def definition(name):
    return SimpleNamespace(build_model=lambda: model(name), clips=lambda *_: clips(name), paint=lambda _: None,
                           glow=lambda _: None, finalize=finalize, extra_outputs=extra_outputs)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    args = parser.parse_args()
    for path, content in support_files():
        if args.check:
            if not path.is_file() or path.read_bytes() != content:
                raise SystemExit(f'需要重新生成 {path.relative_to(REPO)}')
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(content)
    from .build import run
    for name in NAMES:
        if run(name, args.check):
            raise SystemExit(1)


if __name__ == '__main__':
    main()
