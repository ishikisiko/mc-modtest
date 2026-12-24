"""让宗门落在地面上：抬平谷底、收圆外圈、把悬空引道换成山脊石阶，并给地块外的过渡留出权重。

原始形制从 grounding.json 的 base_revision 读取，结果写回 blueprints/sects/forms/。
各布局的外部地面高度、加长方向和石阶折向都在 grounding.json 里，重跑得到相同文件。
"""
from __future__ import annotations

import argparse
from concurrent.futures import ProcessPoolExecutor
import gzip
import hashlib
import json
import math
from pathlib import Path
import subprocess
import sys
import tempfile

import numpy as np

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / 'tools'))
from sect_blueprints import roads
FORMS = 'blueprints/sects/forms'
FIELD = np.dtype([('height', '<i2'), ('weight', 'u1'), ('surface', 'u1')])
EARTH = {'minecraft:' + k for k in ('stone', 'sandstone', 'andesite', 'deepslate', 'grass_block', 'dirt', 'moss_block')}
SOIL = {'minecraft:grass_block', 'minecraft:dirt', 'minecraft:moss_block'}
AIR, WATER = 'minecraft:air', 'minecraft:water'
POINTS = ('position', 'reader', 'entrance', 'center', 'lower', 'upper')
PATHS = ('path', 'from_entry', 'door_path')
SLOPE = .78         # 山脊两侧每格下降
CUT = 1.0           # 引道穿山处两侧每格抬升
LANDING = 3         # 转角平台半宽
RIM = 32            # 原始形制外圈收边的宽度，里面才是作者的地形
FADE = 30           # 从新地形过渡回作者地形的宽度
FOOT = 5            # 山门外先留的平地
FIN = 14            # 收边后窄脊允许高出两侧的格数
EDGE_WEIGHT = .6    # 地块边缘的地形权重，低处用


def noise(x, z, scale, seed):
    x, z = np.asarray(x) / scale, np.asarray(z) / scale
    ix, iz = np.floor(x).astype(np.int64), np.floor(z).astype(np.int64)
    a, b = x - ix, z - iz
    a, b = a * a * (3 - 2 * a), b * b * (3 - 2 * b)

    def at(i, j):
        n = ((i + seed * 5) * 374761393 + j * 668265263) & 0xFFFFFFFF
        n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
        return ((n ^ (n >> 16)) & 0xFFFF) / 32767.5 - 1
    return (1 - b) * ((1 - a) * at(ix, iz) + a * at(ix + 1, iz)) + b * ((1 - a) * at(ix, iz + 1) + a * at(ix + 1, iz + 1))


def smooth(t):
    t = np.clip(t, 0, 1)
    return t * t * (3 - 2 * t)


def shifted(a, dz, dx, fill):
    out = np.full_like(a, fill)
    n, m = a.shape
    out[max(0, dz):n + min(0, dz), max(0, dx):m + min(0, dx)] = a[max(0, -dz):n + min(0, -dz), max(0, -dx):m + min(0, -dx)]
    return out


def distance(mask, reach):
    """到掩码的近似欧氏距离，超过 reach 的记为 reach。"""
    d = np.where(mask, 0., float(reach))
    for _ in range(int(reach)):
        old = d
        for dz, dx, step in ((0, 1, 1), (1, 0, 1), (1, 1, math.sqrt(2)), (1, -1, math.sqrt(2))):
            d = np.minimum(d, shifted(d, dz, dx, reach) + step)
            d = np.minimum(d, shifted(d, -dz, -dx, reach) + step)
        if np.array_equal(old, d):
            break
    return np.minimum(d, reach)


def relax(want, fixed):
    """自由区按四周定死的高度平滑过渡，由粗到细。"""
    guess = None
    for k in (16, 8, 4, 2, 1):
        n, m = want.shape[0] // k, want.shape[1] // k
        hold = fixed[:n*k, :m*k].reshape(n, k, m, k).sum((1, 3))
        value = (want * fixed)[:n*k, :m*k].reshape(n, k, m, k).sum((1, 3)) / np.maximum(hold, 1)
        hold = hold > k * k / 2
        if guess is None:
            a = np.where(hold, value, value[hold].mean())
        else:
            a = np.repeat(np.repeat(guess, 2, 0), 2, 1)
            a = np.pad(a, ((0, max(0, n - a.shape[0])), (0, max(0, m - a.shape[1]))), 'edge')[:n, :m]
            a = np.where(hold, value, a)
        for _ in range(500 if k > 2 else 60):
            p = np.pad(a, 1, 'edge')
            a = np.where(hold, value, (p[:-2, 1:-1] + p[2:, 1:-1] + p[1:-1, :-2] + p[1:-1, 2:]) / 4)
        guess = a
    return guess


def pieces(solid):
    """实心体素按六向相连分块。返回每个竖段的 [行, 列, 底, 顶) 和所属块号。"""
    n, m, top = solid.shape
    spans, pairs, offset, before = [], [], 0, None
    for i in range(n):
        row = solid[i]
        edge = np.diff(np.pad(row, ((0, 0), (1, 1))).astype(np.int8), axis=1)
        b, low = np.nonzero(edge == 1)
        high = np.nonzero(edge == -1)[1]
        spans.append(np.stack([np.full(len(b), i), b, low, high], 1))
        ids = np.where(row, np.cumsum(edge[:, :-1] == 1).reshape(m, top) - 1 + offset, -1)
        near = [(ids[1:], ids[:-1])] + ([(ids, before)] if i else [])
        for one, two in near:
            hit = (one >= 0) & (two >= 0)
            pairs.append(np.unique(np.stack([one[hit], two[hit]], 1), axis=0))
        before = ids
        offset += len(b)
    spans, pairs = np.concatenate(spans), np.concatenate(pairs)
    root = np.arange(len(spans))
    while True:
        least = np.minimum(root[pairs[:, 0]], root[pairs[:, 1]])
        new = root.copy()
        np.minimum.at(new, root[pairs[:, 0]], least)
        np.minimum.at(new, root[pairs[:, 1]], least)
        new = new[new]
        if np.array_equal(new, root):
            return spans, root
        root = new


def window(a, best, reach=1):
    """方形邻域的最小或最大值。"""
    for _ in range(reach):
        p = np.pad(a, 1, 'edge')
        a = best.reduce([p[i:i + a.shape[0], j:j + a.shape[1]] for i in range(3) for j in range(3)])
    return a


def saddles(a, reach):
    """沿四个方向看两侧 reach 格内各能降到多低，取较高的一侧。单边陡坡不算低，两边都空的薄脊才低。"""
    for dz, dx in ((0, 1), (1, 0), (1, 1), (1, -1)):
        yield np.maximum(*(np.minimum.reduce([shifted(a, side * k * dz, side * k * dx, 9999) for k in range(1, reach + 1)]) for side in (1, -1)))


class Form:
    """一套原始形制。山门统一转成朝第一维的零端，处理完再转回。"""

    def __init__(self, name, revision, rule, apron):
        self.name, self.rule, self.apron = name, rule, apron

        def read(kind):
            return subprocess.check_output(['git', 'show', f'{revision}:{FORMS}/{name}/{kind}'], cwd=ROOT)
        self.spec = json.loads(read('form.json'))
        W, _, D = self.spec['size']
        self.field = np.frombuffer(gzip.decompress(read('terrain.bin.gz')), FIELD).reshape(D, W)
        self.runs = np.frombuffer(gzip.decompress(read('form.bin.gz')), '<u2').reshape(-1, 5).astype(np.int64)
        self.west = self.spec['road_port']['facing'] == 'west'
        if self.spec['road_port']['facing'] not in ('west', 'north'):
            raise ValueError(f'未支持的山门朝向 {name}')
        pad = rule.get('pad', {})
        self.pad = [pad.get(k, 0) for k in ('north', 'south', 'west', 'east')]
        if any(p % 16 or p < 0 for p in self.pad):
            raise ValueError(f'地块加长须为 16 的倍数 {name}')
        self.widen()

    def widen(self):
        north, south, west, east = self.pad
        W, height, D = self.spec['size']
        self.spec['size'] = [W + west + east, height, D + north + south]
        blank = np.zeros((D + north + south, W + west + east), FIELD)
        blank[north:north + D, west:west + W] = self.field
        self.field = blank
        self.runs[:, 0] += west
        self.runs[:, 1] += north

        def move(node):
            if isinstance(node, dict):
                for key, value in node.items():
                    if key in POINTS or key in ('entry_anchor', 'steward'):
                        node[key] = [value[0] + west, value[1], value[2] + north]
                    elif key in PATHS or key == 'courtyard_cells':
                        node[key] = [[x + west, y, z + north] for x, y, z in value]
                    elif key == 'approaches':
                        node[key] = [[[x + west, y, z + north] for x, y, z in row] for row in value]
                    elif key == 'room':
                        node[key] = [value[0] + west, value[1] + north, value[2] + west, value[3] + north]
                    else:
                        move(value)
            elif isinstance(node, list):
                for value in node:
                    move(value)
        form = self.spec.pop('form')
        move(self.spec)
        self.spec['form'] = form

    def frame(self, x, z):
        return (x, z) if self.west else (z, x)

    def compass(self, da, db):
        dx, dz = (da, db) if self.west else (db, da)
        return {(0, -1): 'north', (0, 1): 'south', (1, 0): 'east', (-1, 0): 'west'}[dx, dz]

    def code(self, state, land):
        for i, row in enumerate(self.spec['form']['materials']):
            if row == {'state': state, 'landform': land}:
                return i
        self.spec['form']['materials'].append({'state': state, 'landform': land})
        return len(self.spec['form']['materials']) - 1

    def route(self, gate, level):
        """从山门外第一格走到地块边：每格的中线位置、脚下高度、行进方向，以及落差。"""
        a, b, feet = gate
        cells = []
        a -= 1
        legs = [('out', FOOT), *self.rule['route']] if 'route' in self.rule else [('out', a + 1)]
        # 山门朝零端，面朝外时左手一侧：朝北为西，朝西为南。
        left = 1 if self.west else -1
        step = {'out': (-1, 0), 'left': (0, left), 'right': (0, -left)}
        for i, (way, count) in enumerate(legs):
            da, db = step[way]
            for k in range(count):
                level_cell = i == 0 or k < LANDING + (i > 1) or k >= count - LANDING
                cells.append((a, b, da, db, 'route' in self.rule and not level_cell))
                a += da
                b += db
        if a != -1:
            raise ValueError(f'石阶没有走到地块边 {self.name} {a}')
        drop = feet - 1 - level
        free = sum(c[4] for c in cells)
        rate = drop / free if free else 0
        if rate > .72:
            raise ValueError(f'石阶过陡 {self.name} {drop}/{free}')
        path, k = [], 0
        for a, b, da, db, go in cells:
            fall = 0
            if go:
                fall = math.floor((k + 1) * rate + 1e-9) - math.floor(k * rate + 1e-9)
                k += 1
            path.append((a, b, feet, da, db, fall))
            feet -= fall
        if feet - 1 != level and 'route' in self.rule:
            raise ValueError(f'石阶落点标高不符 {self.name} {feet} {level}')
        return path

    def build(self):
        name, spec, apron = self.name, self.spec, self.apron
        T = np.transpose if self.west else (lambda a: a)
        height = T(self.field['height']).astype(int)
        weight = T(self.field['weight']).astype(int)
        surface = T(self.field['surface']).astype(int).copy()
        n, m = height.shape
        runs = self.runs.copy()
        if not self.west:
            runs[:, [0, 1]] = runs[:, [1, 0]]     # 第一、二列依次为外向轴和横向轴
        ex, ey, ez = spec['entry_anchor']
        ga, gb = self.frame(ex, ez)
        level = self.rule['level']
        stairs = 'route' in self.rule

        mats = spec['form']['materials']
        state = np.array([r['state'] for r in mats])
        land = np.array([r['landform'] for r in mats])
        earth = np.isin(state, sorted(EARTH))
        k = runs[:, 4]
        end = runs[:, 2] + runs[:, 3]
        is_air, is_water = (land & (state == AIR))[k], (land & (state == WATER))[k]
        is_built = (~land & ~earth)[k]
        at = runs[:, 0], runs[:, 1]

        strip = np.zeros((n, m), bool)
        strip[:ga, gb - 2:gb + 3] = True
        wet_top = np.full((n, m), -1)
        np.maximum.at(wet_top, (at[0][is_water], at[1][is_water]), end[is_water])
        wet = wet_top > 0
        slab = strip[at] & (end <= ey)              # 悬空引道：石垫、石面和它下面挖空的一段

        ground, under = height.copy(), height + 1
        gap = is_air & (end <= height[at])
        np.minimum.at(ground, (at[0][gap], at[1][gap]), runs[gap, 2] - 1)
        first = gap & (runs[:, 2] - 1 == ground[at])
        under[at[0][first], at[1][first]] = end[first]
        dry_strip = strip & ~wet
        under[dry_strip] = height[dry_strip] + 1
        floating = under <= height

        built = np.zeros((n, m), bool)
        real = is_built & ~slab
        built[at[0][real], at[1][real]] = True
        low = np.full((n, m), 9999)
        np.minimum.at(low, (at[0][real], at[1][real]), runs[real, 2])
        # 有些步道直接铺在岩土上，按站位认定为建筑。
        court = spec['arena']
        ways = [court[key] for key in PATHS] + [row for lift in court['lifts'] for row in lift['approaches']]
        for x, y, z in [cell for way in ways for cell in way] + spec['courtyard_cells']:
            pa, pb = self.frame(x, z)
            near = slice(pa - 1, pa + 2), slice(pb - 1, pb + 2)
            built[near] |= ~strip[near]
            low[near] = np.where(strip[near], low[near], np.minimum(low[near], y - 1))

        # 作者画过的范围到边缘有一圈往零收的坡，只信里面的高度。
        reach = 130
        authored = distance(np.pad(weight == 0, 1, constant_values=True), reach)[1:-1, 1:-1]
        near_built = distance(built, 28)
        rise = np.where(weight == 255, ground - level, 0)
        ca, cb = np.mgrid[:n, :m]
        shore = RIM + 11 * (1 + noise(ca, cb, 37, 5)) + 4 * (1 + noise(ca, cb, 13, 6))
        band = shore + np.clip((rise - 25) * .45, 0, 70)
        # 保留程度：从外圈往里渐渐恢复作者的地形，建筑脚下原样不动。
        hold = smooth((authored - band) / FADE)
        hold = np.where(authored >= RIM, np.maximum(hold, smooth((26 - near_built) / 16)), 0)
        core = (hold >= 1) & ~dry_strip
        kept_wet = wet & ((authored >= RIM - 10 + .6 * (shore - RIM)) | (near_built <= 10))
        contact = built & ~core & ~kept_wet & (low - 1 <= ground + 1)     # 落地或嵌进山里的建筑，脚下不动

        # 地块外再放一圈，外沿定在外部地面。
        P = apron
        za, zb = np.mgrid[-P:n + P, -P:m + P]
        inner = (slice(P, P + n), slice(P, P + m))
        out = np.hypot(np.maximum(np.maximum(-za, za - n + 1), 0), np.maximum(np.maximum(-zb, zb - m + 1), 0))
        want = np.full(out.shape, float(level))
        fixed = out >= P * (.86 + .14 * noise(za, zb, 41, 3))
        fixed[inner] = core | contact | kept_wet
        want[inner] = np.where(kept_wet, wet_top, np.where(core | contact, ground, level))
        full = relax(want, fixed)
        rough = 1.7 * noise(za, zb, 21, 13) + .5 * noise(za, zb, 9, 14)
        full += np.where(fixed, 0, rough) * np.clip(out / -20 + 1.6, 0, 1)
        top = full[inner].copy()
        partial = (hold > 0) & ~core & ~contact & ~kept_wet & ~dry_strip & ~wet
        top = np.where(partial, top + hold * (ground - top), top)

        # 高坡做成一级级岩台。
        free = ~(core | contact | kept_wet)
        a, b = za[inner], zb[inner]
        t = top / 7 + .6 * noise(a, b, 31, 23)
        f = t - np.floor(t)
        ledge = 7 * (smooth((f - .3) / .6) - f) * np.clip((top - level - 14) / 12, 0, 1) * (1 - hold)
        top += np.where(free, ledge, 0)

        # 留住的水面外圈必须有岸。
        bank = np.where(kept_wet, wet_top, -99).astype(float)
        for step in range(1, 9):
            spread = bank
            for da, db in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)):
                spread = np.maximum(spread, shifted(bank, da, db, -99.) - (.9 if step > 3 else 0))
            bank = np.where(kept_wet, wet_top, spread)
        top = np.where(free, np.maximum(top, bank), top)

        # 比外面低的空地抬到接近外面，免得谷底落到海平面以下。浮岛底下也一样。
        landed = built & (low - 1 <= ground + 3) & (low < 9999)
        room = smooth((distance(landed, 16) - 3) / 12) * smooth((distance(kept_wet, 16) - 5) / 10)
        dip = level - 3
        top = np.where(top < dip, top + (dip - top) * .85 * room, top)

        path = self.route((ga, gb, ey), level)
        ridge, cut = np.full((n, m), -999.), np.full((n, m), 999.)
        away = np.full((n, m), 999.)
        # 折返的上下两段挨得近时，记下各自的高度和距离，中间按比例收坡。
        upper = np.full((3, n, m), [[[-999.]], [[0.]], [[999.]]])
        lower = np.full((3, n, m), [[[999.]], [[0.]], [[999.]]])
        wave = 9 * noise(a, b, 27, 21) + 3 * noise(a, b, 10, 22)
        span = 110
        for pa, pb, feet, *_ in path:
            if wet[pa, pb]:
                continue
            s = (slice(max(0, pa - span), pa + span + 1), slice(max(0, pb - span), pb + span + 1))
            d = np.hypot(a[s] - pa, b[s] - pb)
            e = np.maximum(0, d - 5 + np.clip(d - 5, 0, 14) / 14 * wave[s])
            np.maximum(ridge[s], feet - 1 - e * SLOPE, out=ridge[s])
            np.minimum(cut[s], feet - 1 + np.maximum(0, d - 4 + np.clip(d - 4, 0, 14) / 22 * wave[s]) * CUT, out=cut[s])
            np.minimum(away[s], d, out=away[s])
            far = np.maximum(0, d - 4)
            for keep, value, better in ((upper, feet - 1 - far * SLOPE * 1.3, np.greater), (lower, feet - 1 + far * CUT, np.less)):
                view = keep[(slice(None), *s)]
                hit = better(value, view[0])
                view[0][hit], view[1][hit], view[2][hit] = value[hit], feet - 1, far[hit]
        t = ridge / 6 + .6 * noise(a, b, 31, 23)
        f = t - np.floor(t)
        ridge += 6 * (smooth((f - .3) / .6) - f) * np.clip((away - 7) / 5, 0, 1) * .8
        # 山脊不能顶穿建筑，也不能填进留住的水面；建筑脚下和水岸不削。
        ridge = np.where(contact, -999, np.where(built, np.minimum(ridge, low - 1), ridge))
        ridge = np.where(distance(kept_wet, 4) < 3, -999, ridge)
        firm = (near_built <= 3) & ~strip | floating | (distance(kept_wet, 8) < 6)
        top = np.maximum(top, ridge)
        between = lower[1] + (upper[1] - lower[1]) * lower[2] / np.maximum(lower[2] + upper[2], 1)
        cut = np.where((upper[0] > lower[0]) & (upper[1] > lower[1]), np.maximum(cut, between), cut)
        top = np.where(firm, top, np.minimum(top, np.maximum(cut, level)))
        top = np.where(kept_wet, ground, top)
        result = np.floor(top + .5).astype(int)
        result = np.where((core | contact) & (np.abs(top - ground) < .5), ground, result)

        floor = {}
        for i, (pa, pb, feet, da, db, fall) in enumerate(path):
            for u in range(-2, 3):
                floor[pa + u * abs(db), pb + u * abs(da)] = (feet, da, db, fall, abs(u) == 2)
        lamps = []
        for one, two in zip(path, path[1:]):
            if one[3:5] != two[3:5]:
                pa, pb, feet = two[:3]
                for da in range(-LANDING, LANDING + 1):
                    for db in range(-LANDING, LANDING + 1):
                        corner = abs(da) == abs(db) == LANDING
                        floor[pa + da, pb + db] = (feet, 0, 0, 0, max(abs(da), abs(db)) == LANDING)
                        if corner:
                            lamps.append((pa + da, pb + db, feet))
        if not stairs:
            floor = {c: v for c, v in floor.items() if not wet[c]}
        paved = np.zeros((n, m), bool)
        for (pa, pb), (feet, _, _, fall, _) in floor.items():
            if built[pa, pb] and low[pa, pb] < feet + 3 and stairs:
                raise ValueError(f'石阶撞上建筑 {name} {(pa, pb, feet, low[pa, pb])}')
            paved[pa, pb] = True
            result[pa, pb] = feet - 1 - (1 if fall else 0)
        under[paved] = 9999
        floating &= ~paved
        result = np.maximum(result, 1)

        # 施工权重：留下来的部分全权，外缘低处减到 EDGE_WEIGHT，再由世界规划接到自然地面。
        must = core | contact | kept_wet | (near_built <= 8) | (distance(paved, 6) <= 4) | (distance(kept_wet, 8) <= 6)
        gap_to = distance(must, 90)
        edge = np.minimum(np.minimum(a, n - 1 - a), np.minimum(b, m - 1 - b))
        lowland = np.clip(1 - (result - level - 10) / 30, 0, 1)
        blend = 1 - (1 - EDGE_WEIGHT) * smooth(gap_to / np.maximum(gap_to + edge, 1)) * lowland
        newweight = np.where(must, 255, np.floor(blend * 255 + .5)).astype(int)

        changed = (result != ground) | ~(core | contact)
        changed &= ~kept_wet
        rock = np.zeros((n, m), int)
        slope = np.hypot(*np.gradient(result.astype(float)))
        grain = noise(a, b, 11, 31) + .5 * noise(a, b, 4, 32)
        steep = changed & ~floating & ~built & ~paved & (newweight == 255) & (slope > .55)
        # 越陡露岩越多，峭壁上不留土。
        bare = .22 - np.clip(slope - .9, 0, 2) * .8
        rock[steep & (grain > bare)] = 1
        rock[steep & (grain > bare) & ((grain > .55) | ((noise(a, b, 60, 33) * 2 + result / 4) % 5 < 1.3))] = 2

        # 旧分段：土层交给群系地表，移动过的列只留悬空段和建筑。
        overhead = floating[at] & (runs[:, 2] >= under[at])
        soil = np.isin(state, sorted(SOIL))[k] & land[k]
        loose = (~land & earth)[k]
        keep = is_built & ~slab
        keep |= overhead
        still = ~changed[at] & ~slab
        keep |= still & ~(soil & ~floating[at] & (end >= height[at] - 2))
        keep |= slab & wet[at]
        keep |= loose & core[at] & ~slab & ~paved[at] & (end - 1 > result[at])
        keep &= ~(paved[at] & (runs[:, 2] < ey) & ~(is_built & ~slab))
        keep &= ~(floating[at] & ~wet[at] & land[k] & earth[k] & (end - 1 <= ground[at]))
        rows = [runs[keep]]

        def add(cells):
            if cells:
                rows.append(np.array(cells, dtype=np.int64))
        air = self.code(AIR, True)
        moved = floating & changed & (under > result + 1) & (weight == 255)
        # 悬空段底下补挖到新地面，已经有分段的高度留给原来的构件。
        taken = {}
        for pa, pb, bottom, count, _ in rows[0][floating[rows[0][:, 0], rows[0][:, 1]]].tolist():
            taken.setdefault((pa, pb), []).append((bottom, bottom + count))
        hollow = []
        for pa, pb in zip(*np.nonzero(moved)):
            y, stop = int(result[pa, pb]) + 1, int(under[pa, pb])
            for bottom, above in [*sorted(taken.get((pa, pb), ())), (stop, stop)]:
                if min(bottom, stop) > y:
                    hollow.append((pa, pb, y, min(bottom, stop) - y, air))
                y = max(y, above)
        add(hollow)
        # 悬空段底下的地面补上土层，世界生成时再换成当地地表。
        cover = floating & ~wet & (result >= 4) & (under > result + 1) & (weight == 255)
        for depth, thick, code in ((3, 3, self.code('minecraft:dirt', True)), (0, 1, self.code('minecraft:grass_block', True))):
            add([(pa, pb, result[pa, pb] - depth, thick, code) for pa, pb in zip(*np.nonzero(cover))
                 if not any(bottom <= result[pa, pb] and above > result[pa, pb] - 3 for bottom, above in taken.get((pa, pb), ()))])
        solid = {1: self.code('minecraft:stone', True), 2: self.code('minecraft:andesite', True)}
        add([(pa, pb, max(0, result[pa, pb] - 4), min(5, result[pa, pb] + 1), solid[rock[pa, pb]]) for pa, pb in zip(*np.nonzero(rock))])
        brick, flag = self.code('minecraft:stone_bricks', False), self.code('minecraft:smooth_stone', False)
        paving = []
        for (pa, pb), (feet, da, db, fall, side) in floor.items():
            index = flag if side and stairs else brick
            if fall:
                index = self.code(f'minecraft:stone_brick_stairs[facing={self.compass(-da, -db)},half=bottom,shape=straight,waterlogged=false]', False)
            paving.append((pa, pb, feet - 1, 1, index))
        if lamps:
            wall = self.code('minecraft:stone_brick_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]', False)
            lamp = self.code('minecraft:lantern[hanging=false,waterlogged=false]', False)
            for pa, pb, feet in sorted(set(lamps)):
                paving += [(pa, pb, feet, 1, wall), (pa, pb, feet + 1, 1, lamp)]
        add(paving)
        runs = np.concatenate(rows)
        runs = runs[np.lexsort((runs[:, 2], runs[:, 1], runs[:, 0]))]

        newheight = np.where(floating, height, result)
        roof = np.where(built, low, -9)
        np.maximum.at(roof, (at[0][real], at[1][real]), end[real])
        runs, newheight, trimmed = self.tidy(runs, newheight, height, changed | (hold < 1), roof, paved | window(kept_wet, np.logical_or, 5))
        floating &= newheight > result
        grass = 'minecraft:grass_block'
        if grass not in spec['surfaces']:
            spec['surfaces'].append(grass)
        skin = np.where(rock == 1, spec['surfaces'].index('minecraft:stone'), spec['surfaces'].index(grass))
        plain = (changed | trimmed) & ~floating
        surface[plain] = skin[plain]
        surface[~built & ~(core & ~changed)] &= 127
        surface[distance(paved, 4) <= 3] |= 128
        surface[built] |= 128

        # 转回蓝图坐标并写出。
        field = np.zeros((n, m), FIELD)
        field['height'], field['weight'], field['surface'] = newheight, newweight, surface
        field = np.ascontiguousarray(T(field))
        if not self.west:
            runs[:, [0, 1]] = runs[:, [1, 0]]
        runs = runs[np.lexsort((runs[:, 2], runs[:, 0], runs[:, 1]))]
        same = (runs[1:, 0] == runs[:-1, 0]) & (runs[1:, 1] == runs[:-1, 1])
        clash = same & (runs[1:, 2] < runs[:-1, 2] + runs[:-1, 3])
        if clash.any():
            raise ValueError(f'分段重叠 {name} {runs[:-1][clash][:4].tolist()} {runs[1:][clash][:4].tolist()}')
        used, compact = np.unique(runs[:, 4], return_inverse=True)
        spec['form']['materials'] = [mats[i] for i in used]
        runs[:, 4] = compact.reshape(-1)

        def back(pa, pb, y):
            return [int(pa), int(y), int(pb)] if self.west else [int(pb), int(y), int(pa)]
        spec['approach'] = [back(ga, gb, ey), *(back(pa, pb, feet) for pa, pb, feet, *_ in path)]
        spec['road_port'] = {**spec['road_port'], 'position': spec['approach'][-1]}
        spec['apron'] = apron
        # 山门外的地面至少高出海平面这么多，空地才不会积水。
        open_air = ~built & ~kept_wet & (newweight == 255)
        spec['dry_gate_margin'] = self.rule.get('dry') or max(3, 0 if stairs else spec['dry_gate_margin'], int(np.ceil(level - np.percentile(result[open_air], 3))) + 3)
        spec['terrain'] = {'bounds': [0, 0, spec['size'][0], spec['size'][2]]}
        spec['max_y'] = int(max(newheight.max(), (runs[:, 2] + runs[:, 3]).max() - 1))
        self.stats = dict(size=spec['size'], drop=ey - 1 - level, dry=spec['dry_gate_margin'], path=len(path), runs=len(runs), cleared=self.cleared, floating=float(floating.mean()),
                          edge=[int(v) for v in np.percentile(np.r_[result[0], result[-1], result[:, 0], result[:, -1]], (5, 50, 95))])
        return field, runs.astype('<u2')

    def tidy(self, runs, top, before, touched, roof, firm):
        """收边会留下脱离山体的碎块和单薄的高石片，都清掉。返回新的分段、列高和动过的列。"""
        n, m = top.shape
        mats = self.spec['form']['materials']
        void = np.array([r['state'] in (AIR, WATER) for r in mats])
        earth = np.array([r['state'] in EARTH for r in mats])
        near = window(touched, np.logical_or)
        flat = window(window(top, np.minimum), np.maximum)
        flat = np.where(top - flat > 5, flat, top)
        # 窄脊最多高出两侧 FIN 格，原作本来更突出的照旧。
        for now, old in zip(saddles(top, 7), saddles(before, 7)):
            flat = np.minimum(flat, now + np.maximum(FIN, before - old + 2))
        # 嵌在崖里的栈道和房舍，顶上至少留四格。
        flat = np.maximum(flat, window(roof, np.maximum, 2) + 4)
        blade = window(touched, np.logical_or, 6) & ~firm & (top > flat)
        solid = np.arange(max(int(top.max()), int((runs[:, 2] + runs[:, 3]).max())) + 2) <= top[..., None]
        built = np.zeros_like(solid)
        for a, b, y, count, k in runs.tolist():
            solid[a, b, y:y + count] = earth[k]
            built[a, b, y:y + count] = not (void[k] or earth[k])
        cut = {(a, b): [(int(flat[a, b]) + 1, solid.shape[2])] for a, b in np.argwhere(blade).tolist()}
        for (a, b), ((low, _),) in cut.items():
            solid[a, b, low:] = False
        spans, root = pieces(solid)
        beside = np.pad(built, 1)
        beside = np.logical_or.reduce([beside[1 + i:n + 1 + i, 1 + j:m + 1 + j, 1 + k:beside.shape[2] - 1 + k]
                                       for i, j, k in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))])
        count = len(spans)
        carries = np.array([beside[a, b, low:high].any() for a, b, low, high in spans.tolist()])
        rooted = np.bincount(root, spans[:, 2] == 0, count) > 0
        held = np.bincount(root, carries, count) > 0
        mine = np.bincount(root, near[spans[:, 0], spans[:, 1]], count) > 0
        for a, b, low, high in spans[(~rooted & ~held & mine)[root]].tolist():
            cut.setdefault((a, b), []).append((low, high))
        code, dug = np.full(solid.shape[2], -1), self.code(AIR, True)
        void, earth = np.append(void, True), np.append(earth, False)
        loose = np.array([(a, b) in cut for a, b in runs[:, :2].tolist()], dtype=bool)
        mine, rows = {}, []
        for a, b, y, count, k in runs[loose].tolist():
            mine.setdefault((a, b), []).append((y, count, k))
        top = top.copy()
        for (a, b), holes in cut.items():
            code[:] = -1
            code[:top[a, b] + 1] = -2
            for y, count, k in mine.get((a, b), ()):
                code[y:y + count] = k
            for low, high in holes:
                part = code[low:high]
                part[(part == -2) | ((part >= 0) & earth[part])] = -1
            whole = np.nonzero(code == -2)[0]
            high = int(whole[-1])
            # 露天的新地表交给群系铺，上面不再需要挖空的分段。
            while code[high + 1] >= 0 and earth[code[high + 1]]:
                code[high + 1] = -2
                high += 1
            top[a, b] = high
            code[:high + 1][code[:high + 1] == -1] = dug
            code[high + 1:][code[high + 1:] == dug] = -1
            edge = np.nonzero(np.diff(code))[0] + 1
            for low, stop in zip([0, *edge.tolist()], [*edge.tolist(), len(code)]):
                if code[low] >= 0:
                    rows.append((a, b, low, stop - low, int(code[low])))
        changed = np.zeros((n, m), bool)
        if cut:
            changed[tuple(np.array(list(cut)).T)] = True
        self.cleared = len(cut)
        return np.concatenate([runs[~loose], np.array(rows, dtype=np.int64).reshape(-1, 5)]), top, changed

    def write(self, target):
        field, runs = self.build()
        target.mkdir(parents=True, exist_ok=True)

        def pack(kind, raw):
            data = gzip.compress(raw, mtime=0)
            (target / kind).write_bytes(data)
            return hashlib.sha256(data).hexdigest()
        self.spec['terrain']['sha256'] = pack('terrain.bin.gz', field.tobytes())
        self.spec['form'].update(sha256=pack('form.bin.gz', runs.tobytes()), runs=len(runs))
        (target / 'form.json').write_text(json.dumps(self.spec, ensure_ascii=False, indent=2) + '\n')
        return self.stats


def work(job):
    name, config, target = job
    form = Form(name, config['base_revision'], config['layouts'][name], config['apron'])
    with tempfile.TemporaryDirectory() as folder:
        source = Path(folder)
        stats = form.write(source / name)
        roads.build(name, source, target)
    return name, stats


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('names', nargs='*')
    parser.add_argument('--jobs', type=int, default=3)
    parser.add_argument('--out', type=Path, default=ROOT / FORMS)
    args = parser.parse_args()
    config = json.loads((ROOT / 'blueprints/sects/grounding.json').read_text())
    names = args.names or list(config['layouts'])
    with ProcessPoolExecutor(args.jobs) as pool:
        for name, stats in pool.map(work, [(n, config, args.out) for n in names]):
            print(name, json.dumps(stats, ensure_ascii=False), flush=True)


if __name__ == '__main__':
    sys.exit(main())
