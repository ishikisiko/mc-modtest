"""把真实 WorldPlan 州界数据、方块贴图、角色与妖兽模型打包成州界专题预览页。

用法：python3 build.py <输出目录> [--client minecraft_1.21.1_client.jar]
"""
import argparse, base64, io, json, math, shutil, struct, zipfile
from pathlib import Path
from PIL import Image

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
ASSETS = ROOT / 'src/main/resources/assets/yuanxian'
DATA = ROOT / 'src/main/resources/data/yuanxian'
CLIENT = Path.home() / '.local/share/myvillage-drop-workbench/minecraft/artifacts/minecraft_1.21.1_client.jar'
PAGES = ('index.html', 'style.css', 'stage.js', 'scenes.js', 'app.js')

BLOCKS = (
    'grass_block_top grass_block_side dirt stone andesite cobble_fix cobblestone mossy_cobblestone '
    'stone_bricks mossy_stone_bricks cracked_stone_bricks chiseled_stone_bricks smooth_stone '
    'polished_andesite tuff tuff_bricks polished_tuff chiseled_tuff_bricks chiseled_tuff_bricks_top '
    'deepslate deepslate_bricks deepslate_tiles polished_deepslate smooth_basalt basalt_side basalt_top '
    'blackstone polished_blackstone_bricks magma netherrack '
    'oak_log oak_log_top oak_leaves dark_oak_log dark_oak_log_top dark_oak_leaves '
    'spruce_log spruce_log_top spruce_leaves oak_planks dark_oak_planks '
    'snow packed_ice blue_ice sand red_sand red_sandstone red_sandstone_top terracotta gravel clay mud '
    'lantern soul_lantern'
).replace('cobble_fix ', '').split()

LEAVES = {
    'oak_leaves': (90, 140, 58),
    'dark_oak_leaves': (66, 108, 44),
    'spruce_leaves': (78, 122, 82),
}
TINTS = {'grass_block_top': (112, 164, 78)}

BEASTS = {
    'cascade_armor_salamander': {'idle', 'walk', 'run', 'strike', 'stagger'},
}
FIGURE = 'cultivator_m_03_01_a'
FIGURE_CLIPS = {'idle', 'walk', 'sword_ready', 'basic_sword_02_horizontal_cut'}

# ---------------------------------------------------------------- WorldPlan 真实算法（与 WorldPlan.java / RegionGeometry.java 一致）
MASK64 = (1 << 64) - 1

def to_u64(v):
    return v & MASK64

def mix64(v):
    v = (v + 0x9E3779B97F4A7C15) & MASK64
    v = ((v ^ (v >> 30)) * 0xBF58476D1CE4E5B9) & MASK64
    v = ((v ^ (v >> 27)) * 0x94D049BB133111EB) & MASK64
    return (v ^ (v >> 31)) & MASK64

def rotl64(v, n):
    return ((v << n) | (v >> (64 - n))) & MASK64

def hash64(seed, x, z, stream):
    return mix64(to_u64(seed) ^ mix64(to_u64(x)) ^ rotl64(mix64(to_u64(z)), 29) ^ mix64(to_u64(stream)))

def unit(h):
    return (h >> 11) * (1.0 / (1 << 53))

def smooth(x):
    t = max(0.0, min(1.0, x))
    return t * t * (3.0 - 2.0 * t)

def jhash(s):
    h = 0
    for ch in s:
        h = (31 * h + ord(ch)) & 0xFFFFFFFF
    if h >= 0x80000000:
        h -= 0x100000000
    return h

def vnoise(seed, x, z):
    ix, iz = math.floor(x), math.floor(z)
    tx, tz = smooth(x - ix), smooth(z - iz)
    a = unit(hash64(seed, ix, iz, 0))
    b = unit(hash64(seed, ix + 1, iz, 0))
    c = unit(hash64(seed, ix, iz + 1, 0))
    d = unit(hash64(seed, ix + 1, iz + 1, 0))
    return 2.0 * ((a + (b - a) * tx) * (1.0 - tz) + (c + (d - c) * tx) * tz) - 1.0

def segment_distance(x, z, a, b):
    dx, dz = b[0] - a[0], b[1] - a[1]
    den = dx * dx + dz * dz
    t = 0.0 if den == 0 else max(0.0, min(1.0, ((x - a[0]) * dx + (z - a[1]) * dz) / den))
    return math.hypot(x - a[0] - t * dx, z - a[1] - t * dz)

def clip_poly(poly, nx, nz, c):
    if not poly:
        return poly
    out = []
    prev = poly[-1]
    vp = nx * prev[0] + nz * prev[1] - c
    for nxt in poly:
        vn = nx * nxt[0] + nz * nxt[1] - c
        if (vp <= 0) != (vn <= 0):
            t = vp / (vp - vn)
            out.append((prev[0] + t * (nxt[0] - prev[0]), prev[1] + t * (nxt[1] - prev[1])))
        if vn <= 0:
            out.append(nxt)
        prev, vp = nxt, vn
    return out


def compute_worldplan(seed, size_mode='large'):
    r1 = json.loads((ROOT / 'blueprints/worldplan/rules_v1.json').read_text())
    r8 = json.loads((ROOT / 'blueprints/worldplan/rules_v8.json').read_text())
    r11 = json.loads((ROOT / 'blueprints/worldplan/rules_v11.json').read_text())

    core_radius = r8['world']['core_radius']
    ring_min, ring_max = r8['planning']['ring_min'], r8['planning']['ring_max']
    if size_mode == 'medium':
        core_radius = r11['medium_map']['core_radius']
        ring_min, ring_max = r11['medium_map']['ring_min'], r11['medium_map']['ring_max']
    elif size_mode == 'small':
        core_radius = r11['small_map']['core_radius']
        ring_min, ring_max = r11['small_map']['ring_min'], r11['small_map']['ring_max']

    anchor_jitter = r8['world']['anchor_jitter']
    angular_jitter = r8['world']['angular_jitter']
    warp_scale = r1['warp_scale']
    warp_amp = r1['warp_amplitude']
    terrain_blend = r1['terrain_blend']
    boundary_width = r1['boundary_width']
    ridge_lift = r1['ridge_lift']
    channel_depth = r1['channel_depth']
    pass_width = r1['pass_width']
    sea_level = r1['sea_level']
    step_max = r1['tier_step'][1]
    extra_route_chance = r1['extra_route_chance']
    sea_sep_chance = r1['sea_separator_chance']
    terrain_scale = r1['terrain_scale']
    detail_scale = r1['detail_scale']
    detail_amp = r1['detail_amplitude']

    profiles = {}
    for pfile in sorted((DATA / 'worldgen/region_profile').glob('*.json')):
        d = json.loads(pfile.read_text())
        tp = r1['terrain_profiles'][d['id']]
        profiles[d['id']] = {
            'id': d['id'], 'name': d['display_name'], 'tier': d['tier'],
            'role': d['role'], 'qi': sum(d['qi']) / 2.0, 'danger': sum(d['danger']) / 2.0,
            'base': tp['base'], 'amplitude': tp['amplitude'], 'biomes': tp['biomes'],
        }

    order = [rid for grp in r11['region_progression']['levels'] for rid in grp]
    rnd = lambda stream, n: unit(hash64(seed, n, 0, stream))

    def warp(x, z):
        return (
            x + vnoise(seed ^ 0x274B631C, x / warp_scale, z / warp_scale) * warp_amp,
            z + vnoise(seed ^ 0x459EA391, x / warp_scale, z / warp_scale) * warp_amp,
        )

    def unwarp(x, z):
        px, pz = float(x), float(z)
        for _ in range(24):
            qx, qz = warp(px, pz)
            px += x - qx
            pz += z - qz
        return (px, pz)

    anchor = next(p for p in profiles.values() if p['role'] == 'anchor')
    ring = [profiles[rid] for rid in order if profiles[rid]['role'] != 'anchor']
    regions = [{
        'profile': anchor,
        'id': anchor['id'],
        'x': round((rnd(13, 0) * 2 - 1) * anchor_jitter),
        'z': round((rnd(13, 1) * 2 - 1) * anchor_jitter),
        'tier': 20,
    }]
    rotation = rnd(14, 0) * 2 * math.pi
    radius = ring_min + rnd(19, 0) * (ring_max - ring_min)
    for i, prof in enumerate(ring):
        angle = rotation + i * 2 * math.pi / len(ring) + (rnd(18, i) * 2 - 1) * angular_jitter
        regions.append({
            'profile': prof,
            'id': prof['id'],
            'x': round(math.cos(angle) * radius),
            'z': round(math.sin(angle) * radius),
            'tier': prof['tier'],
        })
    regions.sort(key=lambda r: r['id'])

    # 半平面裁剪多边形与邻接边
    polys = {}
    geo_edges = []
    for i, r in enumerate(regions):
        poly = [
            ((core_radius - warp_amp) * math.cos(a * 2 * math.pi / 64),
             (core_radius - warp_amp) * math.sin(a * 2 * math.pi / 64))
            for a in range(64)
        ]
        for j, q in enumerate(regions):
            if i == j:
                continue
            nx, nz = q['x'] - r['x'], q['z'] - r['z']
            c = (q['x'] ** 2 + q['z'] ** 2 - r['x'] ** 2 - r['z'] ** 2) / 2.0
            poly = clip_poly(poly, nx, nz, c)
        polys[r['id']] = poly
        for j in range(i + 1, len(regions)):
            q = regions[j]
            nx, nz = q['x'] - r['x'], q['z'] - r['z']
            c = (q['x'] ** 2 + q['z'] ** 2 - r['x'] ** 2 - r['z'] ** 2) / 2.0
            on = [pt for pt in poly if abs(nx * pt[0] + nz * pt[1] - c) < 0.05]
            if len(on) >= 2 and math.hypot(on[0][0] - on[-1][0], on[0][1] - on[-1][1]) > 1:
                geo_edges.append((i, j, on[0], on[-1]))

    edge_key = lambda a, b: f'{a}:{b}' if a < b else f'{b}:{a}'
    backbone = {edge_key(order[i - 1], order[i]) for i in range(1, len(order))}

    borders = []
    for i, j, p, q in geo_edges:
        a, b = regions[i], regions[j]
        k = edge_key(a['id'], b['id'])
        walled = (a['profile']['role'] == 'walled') or (b['profile']['role'] == 'walled')
        required = k in backbone
        extra = (not required) and (not walled) and (abs(a['tier'] - b['tier']) <= step_max) and (rnd(24, jhash(k)) < extra_route_chance)
        passable = required or extra
        sep = 'ridge' if walled else ('sea' if (not passable and rnd(25, jhash(k)) < sea_sep_chance) else 'ridge')
        gate = walled and required
        cx, cz = (p[0] + q[0]) / 2.0, (p[1] + q[1]) / 2.0
        # 在真实世界坐标下采样边界折线（20段）与真实长度
        pts_world = []
        for s in range(21):
            t = s / 20.0
            wx, wz = unwarp(p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t)
            pts_world.append([round(wx), round(wz)])
        length = sum(math.hypot(pts_world[s + 1][0] - pts_world[s][0], pts_world[s + 1][1] - pts_world[s][1]) for s in range(20))
        cross_w = unwarp(cx, cz)
        borders.append({
            'id': k, 'a': a['id'], 'b': b['id'],
            'aName': a['profile']['name'], 'bName': b['profile']['name'],
            'aTier': a['tier'], 'bTier': b['tier'],
            'aBase': a['profile']['base'], 'bBase': b['profile']['base'],
            'p': p, 'q': q, 'crossing': (cx, cz),
            'crossingWorld': [round(cross_w[0]), round(cross_w[1])],
            'path': pts_world,
            'length': round(length),
            'required': required,
            'extraLeak': extra,
            'passable': passable,
            'gate': gate,
            'separator': sep,
        })

    def profile_height(prof, x, z):
        s = seed ^ mix64(to_u64(jhash(prof['id'])))
        broad = vnoise(s, x / terrain_scale, z / terrain_scale)
        med = vnoise(s ^ 0x523ACF21, x / (terrain_scale / 2.0), z / (terrain_scale / 2.0))
        det = vnoise(seed ^ 0x13BE7489, x / detail_scale, z / detail_scale)
        return prof['base'] + prof['amplitude'] * (broad * 0.75 + med * 0.25) + det * detail_amp

    def core_height(x, z, proposed=False):
        qx, qz = warp(x, z)
        dists = [math.hypot(qx - r['x'], qz - r['z']) for r in regions]
        dmin = min(dists)
        wsum, h = 0.0, 0.0
        for r, d in zip(regions, dists):
            w = 1.0 - (d - dmin) / terrain_blend
            if w <= 0:
                continue
            w = smooth(w)
            wsum += w
            h += w * profile_height(r['profile'], x, z)
        h /= wsum
        for e in borders:
            # 提案模式下：南疆-中州不漏口；开放递进边也加温和收束山脊（+48格，中点留山口豁口）
            is_open_prog = e['required'] and (not e['gate'])
            if not proposed:
                active = (not e['passable']) or e['gate']
                use_gate = e['gate']
                lift = ridge_lift
                sep = e['separator']
            else:
                if e['extraLeak']:
                    active, use_gate, lift, sep = True, False, ridge_lift, 'ridge'
                elif is_open_prog:
                    active, use_gate, lift, sep = True, True, 48.0, ('sea' if e['id'] == 'beiyuan:donghai' else 'ridge')
                else:
                    active, use_gate, lift, sep = (not e['passable']) or e['gate'], e['gate'], ridge_lift, e['separator']
            if active:
                inf = 1.0 - smooth(segment_distance(qx, qz, e['p'], e['q']) / boundary_width)
                if use_gate:
                    inf *= smooth(math.hypot(qx - e['crossing'][0], qz - e['crossing'][1]) / pass_width)
                if sep == 'sea':
                    h = h + (sea_level - channel_depth - h) * inf
                else:
                    h += lift * inf
        return round(max(26.0, min(248.0, h)), 1)

    # 为每条边界采样两条横截面：中点处（山口/官道断面）与偏移 260 格处（非山口侧翼断面）
    reg_by_id = {r['id']: r for r in regions}
    for e in borders:
        ra, rb = reg_by_id[e['a']], reg_by_id[e['b']]
        dx, dz = rb['x'] - ra['x'], rb['z'] - ra['z']
        norm = math.hypot(dx, dz) or 1.0
        nx, nz = dx / norm, dz / norm
        # 切线方向（沿边界）
        tx, tz = e['q'][0] - e['p'][0], e['q'][1] - e['p'][1]
        tlen = math.hypot(tx, tz) or 1.0
        tx, tz = tx / tlen, tz / tlen
        samples = list(range(-320, 321, 20))
        cur_mid, cur_side, prop_mid, prop_side = [], [], [], []
        cx, cz = e['crossing']
        for off in samples:
            mx, mz = unwarp(cx + nx * off, cz + nz * off)
            sx, sz = unwarp(cx + tx * 240 + nx * off, cz + tz * 240 + nz * off)
            cur_mid.append(core_height(mx, mz, False))
            cur_side.append(core_height(sx, sz, False))
            prop_mid.append(core_height(mx, mz, True))
            prop_side.append(core_height(sx, sz, True))
        e['profile'] = {
            'offsets': samples,
            'curMid': cur_mid,
            'curSide': cur_side,
            'propMid': prop_mid,
            'propSide': prop_side,
        }
    # 去掉内部浮点坐标，减小 JSON
    for e in borders:
        del e['p'], e['q'], e['crossing']

    # 采样每州真实 warped 轮廓多边形（世界坐标，供 SVG 直接绘制）
    region_out = []
    for r in regions:
        raw_poly = polys[r['id']]
        dense = []
        n = len(raw_poly)
        for i in range(n):
            p0, p1 = raw_poly[i], raw_poly[(i + 1) % n]
            steps = max(2, min(14, int(math.hypot(p1[0] - p0[0], p1[1] - p0[1]) // 450)))
            for s in range(steps):
                t = s / steps
                wx, wz = unwarp(p0[0] + (p1[0] - p0[0]) * t, p0[1] + (p1[1] - p0[1]) * t)
                dense.append([round(wx), round(wz)])
        cx, cz = unwarp(r['x'], r['z'])
        region_out.append({
            'id': r['id'], 'name': r['profile']['name'], 'tier': r['tier'],
            'role': r['profile']['role'], 'base': r['profile']['base'],
            'center': [round(cx), round(cz)],
            'poly': dense,
        })

    return {
        'seed': seed, 'sizeMode': size_mode, 'coreRadius': core_radius,
        'seaLevel': sea_level, 'boundaryWidth': boundary_width, 'passWidth': pass_width,
        'ridgeLift': ridge_lift, 'channelDepth': channel_depth,
        'order': order, 'regions': region_out, 'borders': borders,
    }


def find_leak_seed(start=20270103):
    for s in range(start, start + 200):
        wp = compute_worldplan(s, 'large')
        if any(b['extraLeak'] for b in wp['borders']):
            return s
    return start


# ---------------------------------------------------------------- 资源打包
def png(image):
    out = io.BytesIO()
    image.save(out, 'PNG', optimize=True)
    return 'data:image/png;base64,' + base64.b64encode(out.getvalue()).decode()

def b64(raw):
    return base64.b64encode(raw).decode()

def load(path):
    return json.loads(Path(path).read_text())

def first_frame(image):
    return image.crop((0, 0, image.width, min(image.width, image.height)))

class Pack:
    def __init__(self, client):
        self.jar = zipfile.ZipFile(client)
    def vanilla(self, path):
        return Image.open(io.BytesIO(self.jar.read('assets/minecraft/textures/' + path + '.png'))).convert('RGBA')
    def project(self, path):
        return Image.open(ASSETS / 'textures' / (path + '.png')).convert('RGBA')

def tinted(image, tint, solid=False):
    image = image.copy()
    px = image.load()
    for y in range(image.height):
        for x in range(image.width):
            r, g, b, a = px[x, y]
            if solid and a < 128:
                r, g, b = (52, 62, 48)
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

def quantised(quads):
    head = b''.join(struct.pack('<h', max(-32768, min(32767, round(q[k * 5 + i] * 256)))) for q in quads for k in range(4) for i in range(3))
    tail = b''.join(struct.pack('<H', min(65535, round(q[k * 5 + 3 + i] * 65535))) for q in quads for k in range(4) for i in range(2))
    return b64(head), b64(tail)

def obj(path):
    v, t, quads = [], [], []
    for line in path.read_text().splitlines():
        part = line.split()
        if not part:
            continue
        if part[0] == 'v':
            v.append([float(x) * 16 for x in part[1:4]])
        elif part[0] == 'vt':
            t.append([float(x) for x in part[1:3]])
        elif part[0] == 'f':
            at = [[int(x or 0) for x in p.split('/')[:2]] for p in part[1:]]
            if len(at) == 3:
                at.append(at[2])
            quads.append([x for a, b in at for x in (*v[a - 1], *t[b - 1])])
    return quantised(quads)

def creature(model_path, animation_path, clips, texture, surface=None):
    doc = load(model_path)
    bones = [{'n': b['name'], 'p': b['parent'], 'o': b['pivot'], 'r': b['rotation'], 'c': [] if surface else b['cubes']} for b in doc['bones']]
    motion = {}
    for name, clip in load(animation_path)['clips'].items():
        if name in clips:
            motion[name] = {'n': clip['length'], 'l': clip['loop'], 'c': [
                [c['bone'], c['target'][0], [[k['time'], *k['value'], 1 if k['interp'] == 'catmullrom' else 0] for k in c['keyframes']]]
                for c in clip['channels']]}
    out = {'scale': doc.get('scale', 1), 'size': [doc['texture']['width'], doc['texture']['height']],
           'bones': bones, 'clips': motion, 'skin': png(texture)}
    if surface:
        out['parts'] = [[p['bone'], *quantised(p['quads']), p['glow']] for p in load(surface)['parts']]
    return out


def main():
    p = argparse.ArgumentParser()
    p.add_argument('out', type=Path)
    p.add_argument('--client', type=Path, default=CLIENT)
    a = p.parse_args()
    a.out.mkdir(parents=True, exist_ok=True)
    pack = Pack(a.client)
    skins = ASSETS / 'textures/entity'

    poise_doc = load(DATA / 'combat/poise.json')
    sword_doc = load(DATA / 'flying_sword/rules.json')
    atlas_doc = load(DATA / 'worldplan/atlas_city_travel.json')

    normal_seed = 20270103
    wp_normal = compute_worldplan(normal_seed, 'large')
    # 确保 normal_seed 没有南疆-中州漏口，便于对照
    while any(b['extraLeak'] for b in wp_normal['borders']):
        normal_seed += 1
        wp_normal = compute_worldplan(normal_seed, 'large')
    leak_seed = find_leak_seed(normal_seed + 1)
    wp_leak = compute_worldplan(leak_seed, 'large')
    wp_small = compute_worldplan(normal_seed, 'small')

    folder = ASSETS / 'models/equipment/forging'
    blades = {
        'flying': [*obj(folder / 'bench_flying_sword_5.obj'), 'rideable_flying_sword_model'],
        'qi_chixia': [*obj(folder / 'bench_qi_chixia_sword_5.obj'), 'qi_chixia_sword'],
    }
    textures = {
        'water': tinted(first_frame(pack.vanilla('block/water_still')), (76, 146, 204)),
        'rideable_flying_sword_model': pack.project('item/rideable_flying_sword_model'),
        'qi_chixia_sword': pack.project('item/immortal_implements/qi_chixia_sword'),
    }

    beasts = {
        n: creature(
            ASSETS / f'beast/{n}_model.json',
            ASSETS / f'beast/{n}_animations.json',
            clips,
            Image.open(skins / n / f'{n}.png').convert('RGBA'),
            ASSETS / f'beast/{n}_surface.json',
        )
        for n, clips in BEASTS.items()
    }
    beasts['figure'] = creature(
        ASSETS / f'npc/{FIGURE}_model.json',
        ASSETS / f'npc/{FIGURE}_animations.json',
        FIGURE_CLIPS,
        Image.open(skins / 'cultivator' / f'{FIGURE}.png').convert('RGBA'),
    )

    game = {
        'blocks': block_atlas(pack),
        'blades': blades,
        'textures': {n: png(first_frame(t)) for n, t in textures.items()},
        'beasts': beasts,
        'poise': {'player': poise_doc['player'], 'growth': poise_doc['growth']},
        'swords': sword_doc['swords'],
        'atlasTravelEnabled': atlas_doc['enabled'],
        'worlds': [
            {'key': 'large_normal', 'label': f'大图 · 种子 {normal_seed}（标准）', 'data': wp_normal},
            {'key': 'large_leak', 'label': f'大图 · 种子 {leak_seed}（含南疆—中州漏口）', 'data': wp_leak},
            {'key': 'small_normal', 'label': f'小图 · 种子 {normal_seed}（半径 6,000 格）', 'data': wp_small},
        ],
    }

    (a.out / 'data.js').write_text('window.GAME=' + json.dumps(game, ensure_ascii=False, separators=(',', ':')) + ';\n')
    for name in PAGES:
        if (HERE / name).exists():
            shutil.copy(HERE / name, a.out / name)
    shutil.copy(ROOT / 'tools/web/three.min.js', a.out / 'three.min.js')
    print('seeds:', normal_seed, leak_seed, '| size KB:', {k: len(json.dumps(v, ensure_ascii=False)) // 1024 for k, v in game.items()})


if __name__ == '__main__':
    main()
