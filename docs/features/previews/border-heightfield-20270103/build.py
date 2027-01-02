"""按 WorldPlan.java / RegionGeometry.java / OrdinaryLandRelief.java 同源公式，
生成整片大陆阴影地形对比图，以及 6 处代表性州界的 900×900 格真实高度场数据。

用法：python3 build.py <输出目录>
"""
import argparse, base64, io, json, math, shutil
from pathlib import Path
import numpy as np
from PIL import Image
np.seterr(over='ignore')

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[3]
DATA = ROOT / 'src/main/resources/data/yuanxian'
PAGES = ('index.html', 'style.css', 'app.js')

MASK64 = (1 << 64) - 1
def to_u64(v): return v & MASK64
def mix64(v):
    v = (v + 0x9E3779B97F4A7C15) & MASK64
    v = ((v ^ (v >> 30)) * 0xBF58476D1CE4E5B9) & MASK64
    v = ((v ^ (v >> 27)) * 0x94D049BB133111EB) & MASK64
    return (v ^ (v >> 31)) & MASK64
def rotl64(v, n): return ((v << n) | (v >> (64 - n))) & MASK64
def hash64(seed, x, z, stream):
    return mix64(to_u64(seed) ^ mix64(to_u64(x)) ^ rotl64(mix64(to_u64(z)), 29) ^ mix64(to_u64(stream)))
def unit(h): return (h >> 11) * (1.0 / (1 << 53))
def smooth_scalar(x):
    t = max(0.0, min(1.0, x))
    return t * t * (3.0 - 2.0 * t)
def jhash(s):
    h = 0
    for ch in s:
        h = (31 * h + ord(ch)) & 0xFFFFFFFF
    return h - 0x100000000 if h >= 0x80000000 else h

# 向量化 64 位哈希与晶格噪声（与 RegionGeometry.java 逐比特一致，但快 100 倍）
U64 = np.uint64
C1 = U64(0x9E3779B97F4A7C15)
C2 = U64(0xBF58476D1CE4E5B9)
C3 = U64(0x94D049BB133111EB)
SCALE53 = 1.0 / float(1 << 53)

def mix64_vec(v):
    v = (v + C1)
    v = (v ^ (v >> U64(30))) * C2
    v = (v ^ (v >> U64(27))) * C3
    return v ^ (v >> U64(31))

def hash64_vec(seed, ix, iz, stream=0):
    s = U64(to_u64(seed))
    st = mix64_vec(U64(to_u64(stream)))
    mx = mix64_vec(ix.astype(np.int64).view(np.uint64))
    mz = mix64_vec(iz.astype(np.int64).view(np.uint64))
    rz = (mz << U64(29)) | (mz >> U64(35))
    return mix64_vec(s ^ mx ^ rz ^ st)

def smooth_vec(x):
    t = np.clip(x, 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)

def vnoise_vec(seed, x, z):
    ix = np.floor(x).astype(np.int64)
    iz = np.floor(z).astype(np.int64)
    tx = smooth_vec(x - ix)
    tz = smooth_vec(z - iz)
    a = (hash64_vec(seed, ix, iz) >> U64(11)).astype(np.float64) * SCALE53
    b = (hash64_vec(seed, ix + 1, iz) >> U64(11)).astype(np.float64) * SCALE53
    c = (hash64_vec(seed, ix, iz + 1) >> U64(11)).astype(np.float64) * SCALE53
    d = (hash64_vec(seed, ix + 1, iz + 1) >> U64(11)).astype(np.float64) * SCALE53
    return 2.0 * ((a + (b - a) * tx) * (1.0 - tz) + (c + (d - c) * tx) * tz) - 1.0

def vnoise_scalar(seed, x, z):
    ix, iz = math.floor(x), math.floor(z)
    tx, tz = smooth_scalar(x - ix), smooth_scalar(z - iz)
    a = unit(hash64(seed, ix, iz, 0))
    b = unit(hash64(seed, ix + 1, iz, 0))
    c = unit(hash64(seed, ix, iz + 1, 0))
    d = unit(hash64(seed, ix + 1, iz + 1, 0))
    return 2.0 * ((a + (b - a) * tx) * (1.0 - tz) + (c + (d - c) * tx) * tz) - 1.0

def seg_dist_vec(qx, qz, a, b):
    dx, dz = b[0] - a[0], b[1] - a[1]
    den = dx * dx + dz * dz
    t = 0.0 if den == 0 else np.clip(((qx - a[0]) * dx + (qz - a[1]) * dz) / den, 0.0, 1.0)
    return np.hypot(qx - a[0] - t * dx, qz - a[1] - t * dz)

def clip_poly(poly, nx, nz, c):
    if not poly:
        return poly
    out, prev = [], poly[-1]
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


class WorldModel:
    def __init__(self, seed):
        self.seed = seed
        self.r1 = json.loads((ROOT / 'blueprints/worldplan/rules_v1.json').read_text())
        self.r8 = json.loads((ROOT / 'blueprints/worldplan/rules_v8.json').read_text())
        self.r11 = json.loads((ROOT / 'blueprints/worldplan/rules_v11.json').read_text())
        self.core_radius = self.r8['world']['core_radius']
        self.ring_min, self.ring_max = self.r8['planning']['ring_min'], self.r8['planning']['ring_max']
        self.warp_scale = self.r1['warp_scale']
        self.warp_amp = self.r1['warp_amplitude']
        self.terrain_blend = self.r1['terrain_blend']
        self.boundary_width = self.r1['boundary_width']
        self.ridge_lift = self.r1['ridge_lift']
        self.channel_depth = self.r1['channel_depth']
        self.pass_width = self.r1['pass_width']
        self.sea_level = self.r1['sea_level']
        self.min_h, self.max_h = self.r1['min_height'], self.r1['max_height']
        self.step_max = self.r1['tier_step'][1]
        self.extra_route_chance = self.r1['extra_route_chance']
        self.sea_sep_chance = self.r1['sea_separator_chance']
        self.terrain_scale = self.r1['terrain_scale']
        self.detail_scale = self.r1['detail_scale']
        self.detail_amp = self.r1['detail_amplitude']
        self.relief = self.r11['surface_relief']

        self.profiles = {}
        for pfile in sorted((DATA / 'worldgen/region_profile').glob('*.json')):
            d = json.loads(pfile.read_text())
            tp = self.r1['terrain_profiles'][d['id']]
            self.profiles[d['id']] = {
                'id': d['id'], 'name': d['display_name'], 'tier': d['tier'],
                'role': d['role'], 'base': tp['base'], 'amplitude': tp['amplitude'],
            }
        self.order = [rid for grp in self.r11['region_progression']['levels'] for rid in grp]
        rnd = lambda stream, n: unit(hash64(seed, n, 0, stream))

        anchor = next(p for p in self.profiles.values() if p['role'] == 'anchor')
        ring = [self.profiles[rid] for rid in self.order if self.profiles[rid]['role'] != 'anchor']
        self.regions = [{
            'profile': anchor, 'id': anchor['id'], 'tier': 20,
            'x': round((rnd(13, 0) * 2 - 1) * self.r8['world']['anchor_jitter']),
            'z': round((rnd(13, 1) * 2 - 1) * self.r8['world']['anchor_jitter']),
        }]
        rotation = rnd(14, 0) * 2 * math.pi
        radius = self.ring_min + rnd(19, 0) * (self.ring_max - self.ring_min)
        for i, prof in enumerate(ring):
            angle = rotation + i * 2 * math.pi / len(ring) + (rnd(18, i) * 2 - 1) * self.r8['world']['angular_jitter']
            self.regions.append({
                'profile': prof, 'id': prof['id'], 'tier': prof['tier'],
                'x': round(math.cos(angle) * radius), 'z': round(math.sin(angle) * radius),
            })
        self.regions.sort(key=lambda r: r['id'])
        self.reg_by_id = {r['id']: r for r in self.regions}

        geo_edges = []
        for i, r in enumerate(self.regions):
            poly = [
                ((self.core_radius - self.warp_amp) * math.cos(a * 2 * math.pi / 64),
                 (self.core_radius - self.warp_amp) * math.sin(a * 2 * math.pi / 64))
                for a in range(64)
            ]
            for j, q in enumerate(self.regions):
                if i == j: continue
                nx, nz = q['x'] - r['x'], q['z'] - r['z']
                c = (q['x'] ** 2 + q['z'] ** 2 - r['x'] ** 2 - r['z'] ** 2) / 2.0
                poly = clip_poly(poly, nx, nz, c)
            for j in range(i + 1, len(self.regions)):
                q = self.regions[j]
                nx, nz = q['x'] - r['x'], q['z'] - r['z']
                c = (q['x'] ** 2 + q['z'] ** 2 - r['x'] ** 2 - r['z'] ** 2) / 2.0
                on = [pt for pt in poly if abs(nx * pt[0] + nz * pt[1] - c) < 0.05]
                if len(on) >= 2 and math.hypot(on[0][0] - on[-1][0], on[0][1] - on[-1][1]) > 1:
                    geo_edges.append((i, j, on[0], on[-1]))

        ekey = lambda a, b: f'{a}:{b}' if a < b else f'{b}:{a}'
        backbone = {ekey(self.order[i - 1], self.order[i]) for i in range(1, len(self.order))}
        self.borders = []
        for i, j, p, q in geo_edges:
            a, b = self.regions[i], self.regions[j]
            k = ekey(a['id'], b['id'])
            walled = (a['profile']['role'] == 'walled') or (b['profile']['role'] == 'walled')
            required = k in backbone
            extra = (not required) and (not walled) and (abs(a['tier'] - b['tier']) <= self.step_max) and (rnd(24, jhash(k)) < self.extra_route_chance)
            passable = required or extra
            sep = 'ridge' if walled else ('sea' if (not passable and rnd(25, jhash(k)) < self.sea_sep_chance) else 'ridge')
            gate = walled and required
            cx, cz = (p[0] + q[0]) / 2.0, (p[1] + q[1]) / 2.0
            self.borders.append({
                'id': k, 'a': a['id'], 'b': b['id'], 'aName': a['profile']['name'], 'bName': b['profile']['name'],
                'p': p, 'q': q, 'crossing': (cx, cz), 'required': required, 'extraLeak': extra,
                'passable': passable, 'gate': gate, 'separator': sep,
            })

    def warp_scalar(self, x, z):
        return (
            x + vnoise_scalar(self.seed ^ 0x274B631C, x / self.warp_scale, z / self.warp_scale) * self.warp_amp,
            z + vnoise_scalar(self.seed ^ 0x459EA391, x / self.warp_scale, z / self.warp_scale) * self.warp_amp,
        )

    def unwarp_scalar(self, x, z):
        px, pz = float(x), float(z)
        for _ in range(24):
            qx, qz = self.warp_scalar(px, pz)
            px += x - qx
            pz += z - qz
        return (px, pz)

    def warp_vec(self, x, z):
        return (
            x + vnoise_vec(self.seed ^ 0x274B631C, x / self.warp_scale, z / self.warp_scale) * self.warp_amp,
            z + vnoise_vec(self.seed ^ 0x459EA391, x / self.warp_scale, z / self.warp_scale) * self.warp_amp,
        )

    def base_height_vec(self, x, z):
        """不含边界山脊/海峡的纯自然混合高度，以及最近州索引与 warped 坐标。"""
        qx, qz = self.warp_vec(x, z)
        dists = np.stack([np.hypot(qx - r['x'], qz - r['z']) for r in self.regions], axis=0)
        dmin = np.min(dists, axis=0)
        nearest_idx = np.argmin(dists, axis=0)
        wsum = np.zeros_like(x)
        h = np.zeros_like(x)
        det = vnoise_vec(self.seed ^ 0x13BE7489, x / self.detail_scale, z / self.detail_scale) * self.detail_amp
        for idx, r in enumerate(self.regions):
            w = 1.0 - (dists[idx] - dmin) / self.terrain_blend
            mask = w > 0
            if not np.any(mask):
                continue
            ws = smooth_vec(w)
            s = self.seed ^ mix64(to_u64(jhash(r['id'])))
            broad = vnoise_vec(s, x / self.terrain_scale, z / self.terrain_scale)
            med = vnoise_vec(s ^ 0x523ACF21, x / (self.terrain_scale / 2.0), z / (self.terrain_scale / 2.0))
            ph = r['profile']['base'] + r['profile']['amplitude'] * (broad * 0.75 + med * 0.25) + det
            wsum += ws
            h += ws * ph
        return h / wsum, nearest_idx, qx, qz

    def apply_relief_vec(self, x, z, h):
        """与 OrdinaryLandRelief.java 同源的普通地表阶梯台地与陡坎。"""
        rl = self.relief
        shore = self.sea_level + rl['shore_clearance']
        district = vnoise_vec(self.seed ^ 0x6A07F33E2, x / rl['district_scale'], z / rl['district_scale'])
        rugged = smooth_vec(0.5 + district / rl['district_blend'])
        rise = rl['plain_rise'] + (rl['rocky_rise'] - rl['plain_rise']) * rugged
        ramp_w = rl['plain_ramp'] + (rl['rocky_ramp'] - rl['plain_ramp']) * rugged
        warp = vnoise_vec(self.seed ^ 0x558697C11, x / rl['level_warp_scale'], z / rl['level_warp_scale'])
        origin = shore + warp * rl['level_warp_amplitude']
        level = (h - origin) / rise
        lower = np.floor(level)
        ramp = smooth_vec((level - lower - (1.0 - ramp_w) * 0.5) / ramp_w)
        reshaped = origin + (lower + ramp) * rise
        strength = rl['strength'] * smooth_vec((h - shore) / rl['shore_blend'])
        out = np.where(h <= shore, h, h + (reshaped - h) * strength)
        return np.clip(out, self.min_h, self.max_h)

    def apply_borders_vec(self, h, qx, qz, proposed=False, open_lift=58.0, open_pass=68.0, bw=None, ch_depth=None):
        bw = self.boundary_width if bw is None else bw
        ch_depth = self.channel_depth if ch_depth is None else ch_depth
        out = h.copy()
        for e in self.borders:
            is_open_prog = e['required'] and (not e['gate'])
            if not proposed:
                active = (not e['passable']) or e['gate']
                use_gate = e['gate']
                lift = self.ridge_lift
                sep = e['separator']
                pw = self.pass_width
            else:
                if e['extraLeak']:
                    active, use_gate, lift, sep, pw = True, False, self.ridge_lift, 'ridge', self.pass_width
                elif is_open_prog:
                    if e['id'] == 'donghai:ximo':
                        # 同档第四档保持温和低岭收束，不堵死同档互通
                        active, use_gate, lift, sep, pw = True, True, open_lift * 0.45, 'ridge', open_pass * 1.25
                    elif e['id'] == 'beiyuan:donghai':
                        active, use_gate, lift, sep, pw = True, True, open_lift, 'sea', open_pass
                    else:
                        active, use_gate, lift, sep, pw = True, True, open_lift, 'ridge', open_pass
                else:
                    active, use_gate, lift, sep, pw = (not e['passable']) or e['gate'], e['gate'], self.ridge_lift, e['separator'], self.pass_width
            if not active:
                continue
            sd = seg_dist_vec(qx, qz, e['p'], e['q'])
            inf = 1.0 - smooth_vec(sd / bw)
            if use_gate:
                pd = np.hypot(qx - e['crossing'][0], qz - e['crossing'][1])
                inf = inf * smooth_vec(pd / pw)
            if sep == 'sea':
                out = out + (self.sea_level - ch_depth - out) * inf
            else:
                out = out + lift * inf
        return np.clip(out, self.min_h, self.max_h)


# 整片大陆 440×440 阴影地形图渲染（现状 + 改后）
PALETTE_LOW = {
    'zhongzhou': np.array([104, 134, 88], dtype=np.float64),
    'donghuang': np.array([76, 118, 78], dtype=np.float64),
    'lingyue':   np.array([106, 118, 112], dtype=np.float64),
    'beiyuan':   np.array([162, 180, 178], dtype=np.float64),
    'donghai':   np.array([92, 144, 114], dtype=np.float64),
    'ximo':      np.array([186, 152, 102], dtype=np.float64),
    'nanjiang':  np.array([62, 116, 86], dtype=np.float64),
    'moyu':      np.array([116, 90, 96], dtype=np.float64),
}

def render_continent_png(wm, h, nearest_idx, radius):
    n = h.shape[0]
    sea = wm.sea_level
    # 计算光照阴影（西北光照，突出山脊走向与豁口）
    dz_y, dz_x = np.gradient(h, (2.0 * radius) / (n - 1))
    exag = 2.4
    nx, ny, nz = -dz_x * exag, -dz_y * exag, np.ones_like(h)
    norm = np.sqrt(nx * nx + ny * ny + nz * nz)
    shade = np.clip((nx * -0.58 + ny * -0.58 + nz * 0.57) / norm, 0.28, 1.18)

    img = np.zeros((n, n, 3), dtype=np.float64)
    # 陆地按州底色向高海拔岩石/雪线渐变
    high_rock = np.array([196, 198, 194], dtype=np.float64)
    snow_col = np.array([238, 243, 246], dtype=np.float64)
    for idx, r in enumerate(wm.regions):
        m = (nearest_idx == idx) & (h >= sea)
        if not np.any(m):
            continue
        low = PALETTE_LOW[r['id']]
        t_rock = np.clip((h[m] - 78.0) / 112.0, 0.0, 1.0)[:, None]
        col = low * (1.0 - t_rock) + high_rock * t_rock
        t_snow = np.clip((h[m] - 182.0) / 38.0, 0.0, 1.0)[:, None]
        col = col * (1.0 - t_snow) + snow_col * t_snow
        img[m] = col * (0.58 + 0.55 * shade[m, None])

    # 水体按水深渐变
    wm_mask = h < sea
    if np.any(wm_mask):
        t_sea = np.clip((h[wm_mask] - 26.0) / (sea - 26.0), 0.0, 1.0)[:, None]
        deep = np.array([18, 52, 76], dtype=np.float64)
        shal = np.array([62, 134, 158], dtype=np.float64)
        img[wm_mask] = deep * (1.0 - t_sea) + shal * t_sea

    # 核心圈外轻微压暗，标出 10,000 格核心边界
    coords = np.linspace(-radius, radius, n)
    gx, gz = np.meshgrid(coords, coords)
    outside = np.hypot(gx, gz) > wm.core_radius
    img[outside] *= 0.72

    out = io.BytesIO()
    Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), 'RGB').save(out, 'PNG', optimize=True)
    return 'data:image/png;base64,' + base64.b64encode(out.getvalue()).decode()


def build_continent_pack(seed, label):
    wm = WorldModel(seed)
    n = 420
    radius = 10400.0
    coords = np.linspace(-radius, radius, n)
    gx, gz = np.meshgrid(coords, coords)
    base_h, near, qx, qz = wm.base_height_vec(gx, gz)
    cur_h = wm.apply_relief_vec(gx, gz, wm.apply_borders_vec(base_h, qx, qz, proposed=False))
    prop_h = wm.apply_relief_vec(gx, gz, wm.apply_borders_vec(base_h, qx, qz, proposed=True))

    # 边界折线与州标签（归一化到 0..1）
    to_uv = lambda x, z: [round((x + radius) / (2 * radius), 4), round((z + radius) / (2 * radius), 4)]
    borders_ov = []
    for e in wm.borders:
        pts = []
        for s in range(13):
            t = s / 12.0
            wx, wz = wm.unwarp_scalar(e['p'][0] + (e['q'][0] - e['p'][0]) * t, e['p'][1] + (e['q'][1] - e['p'][1]) * t)
            pts.append(to_uv(wx, wz))
        cx, cz = wm.unwarp_scalar(*e['crossing'])
        borders_ov.append({
            'id': e['id'], 'aName': e['aName'], 'bName': e['bName'],
            'required': e['required'], 'gate': e['gate'], 'extraLeak': e['extraLeak'],
            'passable': e['passable'], 'separator': e['separator'],
            'pts': pts, 'crossing': to_uv(cx, cz),
        })
    regions_ov = []
    for r in wm.regions:
        cx, cz = wm.unwarp_scalar(r['x'], r['z'])
        regions_ov.append({'id': r['id'], 'name': r['profile']['name'], 'tier': r['tier'], 'uv': to_uv(cx, cz)})

    return {
        'seed': seed, 'label': label, 'radius': radius, 'coreRadius': wm.core_radius,
        'curImg': render_continent_png(wm, cur_h, near, radius),
        'propImg': render_continent_png(wm, prop_h, near, radius),
        'borders': borders_ov, 'regions': regions_ov,
    }


def sample_border_patch(wm, border_id, title, kind, summary, default_sep='ridge'):
    """沿选中州界中点采样 96×96 网格（覆盖 960×960 格真实地表，每格 10×10 方块）。
    u 轴垂直于州界（-480..+480 格，A 州 → B 州），v 轴沿州界（-480..+480 格，0 为山口/中点）。
    预存纯自然高度、现状高度、以及主边界的 (sd, pd)，让浏览器毫秒级实时调参重算！
    """
    e = next(b for b in wm.borders if b['id'] == border_id)
    ra, rb = wm.reg_by_id[e['a']], wm.reg_by_id[e['b']]
    # 法向 n（A -> B），切向 t（沿边界）
    dx, dz = rb['x'] - ra['x'], rb['z'] - ra['z']
    dn = math.hypot(dx, dz) or 1.0
    nx, nz = dx / dn, dz / dn
    tx, tz = e['q'][0] - e['p'][0], e['q'][1] - e['p'][1]
    dt = math.hypot(tx, tz) or 1.0
    tx, tz = tx / dt, tz / dt

    grid_n = 88
    span = 460.0  # -460..+460 => 920x920 blocks
    us = np.linspace(-span, span, grid_n)
    vs = np.linspace(-span, span, grid_n)
    U, V = np.meshgrid(us, vs)  # shape (grid_n, grid_n)

    # 先在 warped 空间排均匀采样点，再近似映射回真实坐标（保留真实高度场）
    cx, cz = e['crossing']
    wx_c, wz_c = wm.unwarp_scalar(cx, cz)
    X = wx_c + U * nx + V * tx
    Z = wz_c + U * nz + V * tz

    base_h, near, qx, qz = wm.base_height_vec(X, Z)
    # 除去本条边界外，其他相邻边界（如三州交界角）对这块区域的影响
    h_other = base_h.copy()
    for other in wm.borders:
        if other['id'] == border_id:
            continue
        if (not other['passable']) or other['gate']:
            sd_o = seg_dist_vec(qx, qz, other['p'], other['q'])
            inf_o = 1.0 - smooth_vec(sd_o / wm.boundary_width)
            if other['gate']:
                pd_o = np.hypot(qx - other['crossing'][0], qz - other['crossing'][1])
                inf_o = inf_o * smooth_vec(pd_o / wm.pass_width)
            if other['separator'] == 'sea':
                h_other = h_other + (wm.sea_level - wm.channel_depth - h_other) * inf_o
            else:
                h_other = h_other + wm.ridge_lift * inf_o

    sd_main = seg_dist_vec(qx, qz, e['p'], e['q'])
    pd_main = np.hypot(qx - cx, qz - cz)

    # 同时预存 OrdinaryLandRelief 所需的本地 district 和 warp 场，使浏览器开关台地 100% 真实！
    rl = wm.relief
    district = vnoise_vec(wm.seed ^ 0x6A07F33E2, X / rl['district_scale'], Z / rl['district_scale'])
    rugged = smooth_vec(0.5 + district / rl['district_blend'])
    origin_warp = vnoise_vec(wm.seed ^ 0x558697C11, X / rl['level_warp_scale'], Z / rl['level_warp_scale'])

    # 二进制量化压缩（int16/uint8 -> base64），体积缩小 4 倍且浏览器可直接转 TypedArray
    b_i16 = lambda arr: base64.b64encode(np.round(arr * 10).astype('<i2').tobytes()).decode()
    b_u8 = lambda arr: base64.b64encode(np.clip(np.round(arr * 100), 0, 255).astype(np.uint8).tobytes()).decode()
    b_i8 = lambda arr: base64.b64encode(np.clip(np.round(arr * 100), -127, 127).astype(np.int8).tobytes()).decode()
    reg_ids = [r['id'] for r in wm.regions]
    side_idx = [reg_ids.index(e['a']), reg_ids.index(e['b'])]
    owner = np.where(near == side_idx[0], 0, np.where(near == side_idx[1], 1, 2)).astype(np.uint8)

    return {
        'id': f'{wm.seed}:{border_id}',
        'borderId': border_id,
        'seed': wm.seed,
        'title': title,
        'kind': kind,
        'summary': summary,
        'aId': e['a'], 'bId': e['b'], 'aName': e['aName'], 'bName': e['bName'],
        'aBase': ra['profile']['base'], 'bBase': rb['profile']['base'],
        'curPassable': e['passable'], 'curGate': e['gate'], 'curLeak': e['extraLeak'], 'curSep': e['separator'],
        'propSep': default_sep,
        'n': grid_n, 'span': span,
        'hBase': b_i16(h_other),
        'sd': b_i16(sd_main),
        'pd': b_i16(pd_main),
        'rugged': b_u8(rugged),
        'owarp': b_i8(origin_warp),
        'owner': base64.b64encode(owner.tobytes()).decode(),
    }


def main():
    p = argparse.ArgumentParser()
    p.add_argument('out', type=Path)
    a = p.parse_args()
    a.out.mkdir(parents=True, exist_ok=True)

    wm_std = WorldModel(20270103)
    wm_leak = WorldModel(20270108)

    patches = [
        sample_border_patch(
            wm_std, 'donghuang:lingyue',
            '东荒 — 灵岳（开放边 → 山脊山口）', 'open_ridge',
            '现状无山脊，400 格平缓爬坡；改后两侧隆起青石山脊，官道从中点豁口穿入灵岳。',
            default_sep='ridge',
        ),
        sample_border_patch(
            wm_std, 'beiyuan:donghai',
            '北原 — 东海（开放边 → 冰崖海峡渡口）', 'open_sea',
            '现状从海拔 93 直接滑落入海；改后边界两侧切出深海海峡，中点豁口留出浅滩陆桥/渡口。',
            default_sep='sea',
        ),
        sample_border_patch(
            wm_std, 'beiyuan:lingyue',
            '灵岳 — 北原（开放边 → 雪岭垭口）', 'open_ridge',
            '高海拔山地转冻原，抬升山脊后容易触及雪线与 248 格顶高，适合用滑块观察合适抬升幅度。',
            default_sep='ridge',
        ),
        sample_border_patch(
            wm_std, 'nanjiang:ximo',
            '西漠 — 南疆（开放边 → 红岩河谷口）', 'open_ridge',
            '西漠荒原与南疆雨林交界，山脊把原本漫长平缓的边界收束为一条清晰的谷口通道。',
            default_sep='ridge',
        ),
        sample_border_patch(
            wm_leak, 'nanjiang:zhongzhou',
            '南疆 — 中州（种子 20270108：封堵 35% 漏口）', 'leak_seal',
            '该种子命中 extraRouteChance 形成平地漏口；改后去掉漏口分支，补回连续 +95 格山脊。',
            default_sep='ridge',
        ),
        sample_border_patch(
            wm_std, 'moyu:nanjiang',
            '南疆 — 魔域（现有 gate=true 关隘对照）', 'existing_gate',
            '游戏里已经生成的 +95 格山脊与 100 格半径豁口，用来对照开放边新设的山口尺度。',
            default_sep='ridge',
        ),
    ]

    continents = [
        build_continent_pack(20270103, '标准大陆 · 种子 20270103'),
        build_continent_pack(20270108, '含南疆—中州漏口 · 种子 20270108'),
    ]

    payload = {
        'seaLevel': wm_std.sea_level,
        'minY': wm_std.min_h,
        'maxY': wm_std.max_h,
        'defaultBW': wm_std.boundary_width,
        'defaultRidge': wm_std.ridge_lift,
        'defaultPass': wm_std.pass_width,
        'defaultChannel': wm_std.channel_depth,
        'relief': wm_std.relief,
        'patches': patches,
        'continents': continents,
    }

    (a.out / 'data.js').write_text('window.HF=' + json.dumps(payload, ensure_ascii=False, separators=(',', ':')) + ';\n')
    for name in PAGES:
        if (HERE / name).exists():
            shutil.copy(HERE / name, a.out / name)
    shutil.copy(ROOT / 'tools/web/three.min.js', a.out / 'three.min.js')
    print('data.js KB:', round((a.out / 'data.js').stat().st_size / 1024, 1),
          '| patches:', len(patches), '| continents:', len(continents))


if __name__ == '__main__':
    main()
