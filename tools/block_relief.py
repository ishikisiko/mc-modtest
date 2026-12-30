"""城池与建筑共用的像素材质。以 16 格作画，输出 32 像素，不做插值。"""
from __future__ import annotations

import io
from zlib import crc32

import numpy as np
from PIL import Image


def seed(name, variant=0):
    return crc32(name.encode('utf-8')) + variant


def color(value):
    if isinstance(value, str):
        value = list(bytes.fromhex(value.lstrip('#')))
    return np.asarray(value, dtype=float)


def _grain(rng, low=-2, high=3):
    small = rng.integers(low, high, (16, 16))
    large = rng.integers(low, high, (8, 8)).repeat(2, 0).repeat(2, 1)
    return small * .6 + large * .45


def _masonry(rng, kind):
    """上下错缝，缝与凿边各一像素。半格踏步的立面正好容纳一皮条石。"""
    rows, cols, joint, edge, grain = {
        'stone': (2, 1, 30, 20, 5),
        'jade': (2, 1, 23, 14, 3),
        'block': (1, 1, 26, 16, 5),
        'cap': (1, 1, 18, 12, 4),
        'tread': (2, 1, 30, 20, 5.5),
        'setts': (4, 2, 21, 10, 4),
    }[kind]
    h, w = 16 // rows, 16 // cols
    y, x = np.indices((16, 16))
    course = y // h
    u = (x + (course % 2) * (w // 2)) % 16
    a, b = u % w, y % h
    tone = rng.integers(-1, 2, (rows, cols)) * 5
    d = _grain(rng) * grain + tone[course, u // w]
    if kind == 'jade':
        d[(x + 2 * y + y // 4) % 13 == 0] += 7
    shadow = (b == h - 2) | (a == w - 2)
    light = (b == 0) | (a == 0)
    joint_mask = (b == h - 1) | (a == w - 1)
    d[shadow] = -edge * .62 + d[shadow] * .5
    d[light] = edge + d[light] * .35
    d[joint_mask] = -joint - 3 * ((x + y) % 3 == 0)[joint_mask]
    if kind in ('tread', 'stone', 'block'):
        for row in range(rows):
            d[row * h, 1 + (row % 2) * 8] = -joint * .5
    return d


def _paving(rng):
    """长短石板的接缝在所有变体中同位，单块的石斑与色差各自变化。"""
    d = _grain(rng) * 4
    for y, x, width in ((0, 0, 10), (0, 10, 6), (8, 6, 10), (8, 0, 6)):
        slab = d[y:y + 8, x:x + width]
        tone = rng.integers(-1, 2) * 5
        slab += tone
        slab[-2, :] -= 5
        slab[:, -2] -= 5
        slab[0, :] = slab[:, 0] = 11 + tone
        slab[-1, :] = slab[:, -1] = -24
    return d


def _stroke(rng, h, w):
    # 预留一圈底色。换图交界处不截断石屑、雪棱或抹痕。
    return rng.integers(1, 16 - h), rng.integers(1, 16 - w)


def _ground(rng, kind):
    if kind == 'snow':
        d = _grain(rng, -1, 2) * 3 - 5
        for _ in range(3):
            width = rng.integers(4, 9)
            y, x = _stroke(rng, 3, width)
            d[y, x:x + width] = 3
            d[y + 1, x + 1:x + width] = -14
            d[y + 2, x + 3:x + max(4, width - 2)] = -10
        return d
    if kind == 'plaster':
        d = _grain(rng, -1, 2) * 2.5
        for _ in range(2):
            width = rng.integers(2, 5)
            y, x = _stroke(rng, 2, width)
            d[y, x:x + width] = -6
            d[y + 1, x:x + width] = 4
        return d
    rock = kind == 'rock'
    d = _grain(rng) * (6 if rock else 4)
    for _ in range(4):
        width = rng.integers(3, 9 if rock else 7)
        y, x = _stroke(rng, 2, width)
        d[y, x:x + width] = -21 if rock else -15
        d[y + 1, x + 1:x + width - 1] = 14 if rock else 9
    for _ in range(3):
        y, x = _stroke(rng, 3, 2)
        d[y:y + 3, x:x + 2] = np.array([17, 6, -17])[:, None]
    return d


def _streaks(rng, d, columns, low, high, value, *, add=True):
    """沿木纹画长短不一的细线。首尾绕回，上下两格接得上。"""
    for x in columns:
        rows = (rng.integers(16) + np.arange(rng.integers(low, high))) % 16
        d[rows, x] = d[rows, x] + value if add else value


def _timber(rng, kind):
    """刨光的素面木料：宽窄色带打底，再加细长纹。截成窄条也不会出现成块的深浅。"""
    if kind == 'end':
        y, x = np.indices((16, 16))
        rings = np.maximum(abs(x - 7), abs(y - 8))
        return _grain(rng) * 3 + np.where(rings % 3 == 1, -14, 5)
    d = np.zeros((16, 16))
    if kind == 'planks':
        # 两块宽板错开接头，板心只留淡纹。
        for x, tone in ((0, -3), (8, 3)):
            d[:, x:x + 8] = tone
            for value in (5, -6):
                _streaks(rng, d, x + 1 + rng.choice(6, 3, replace=False), 5, 10, value)
            d[:, x], d[:, x + 7] = 13, -30
            joint = (rng.integers(2, 7) + x) % 16
            d[joint, x:x + 7] = -24
            d[(joint + 1) % 16, x:x + 7] = 9
        return d
    x = tone = 0
    while x < 16:
        width = rng.integers(2, 5)
        tone = rng.choice([v for v in (-4, 0, 4) if v != tone])
        d[:, x:x + width] = tone
        x += width
    for value in (5, -6):
        _streaks(rng, d, rng.choice(16, 6, replace=False), 7, 13, value)
    first = rng.integers(16)
    _streaks(rng, d, (first, (first + rng.integers(6, 11)) % 16), 7, 12, -12, add=False)
    return d


def _tiles(rng):
    d = _grain(rng, -1, 2) * 3
    for x in (0, 8):
        d[:, x:x + 8] += [-3, 13, 21, 11, -6, -24, -19, -24]
        for y in (0, 8):
            d[y, x:x + 5] += 9
            d[y + 7, x:x + 5] -= 19
            d[y + 3, x + 5:x + 8] -= 9
            d[y + 4, x + 5:x + 8] += 10
    return d


def _detail(rng, kind):
    y, x = np.indices((16, 16))
    if kind == 'relief':
        # 天衡殿浮雕石沿用原来的四枚菱花。上侧受光，内缘背光。
        a, b = x % 8 - 3.5, y % 8 - 3.5
        distance = abs(a) + abs(b)
        d = _grain(rng) * 3
        d[distance == 3] += np.where(b[distance == 3] < 0, 22, -18)
        d[distance == 1] += 9
        return d
    if kind == 'paper':
        # 窗纸保留透光的底色和细斜纹，不画成墙砖。
        d = _grain(rng, -1, 2) * 2
        d[(x + y) % 8 == 0] += 6
        d[(x - y) % 8 == 0] -= 5
        return d
    if kind == 'metal':
        # 金属只留锤痕和窄反光，布料只画经纬、褶子和下摆。
        d = _grain(rng) * 2
        d += np.array([5, 13, 7, 3, 0, -1, -4, -4, 0, 1, 3, 0, -3, -6, -9, -12])[x]
        return d
    if kind == 'cloth':
        d = np.array([-8, -3, 3, 5, 4, 0, -5, -10, -6, -2, 3, 7, 4, 1, -3, -6])[x]
        return d + ((x + y) % 2) * 3 - np.where(y == 15, 8, 0)
    if kind == 'lamp':
        return (5 - np.maximum(abs(x - 7.5), abs(y - 7.5))) * 4 + _grain(rng, -1, 2) * 2
    if kind == 'water':
        d = _grain(rng, -1, 2) * 2
        for _ in range(5):
            v, u = _stroke(rng, 2, 5)
            d[v, u:u + 4] += 8
            d[v + 1, u + 2:u + 5] -= 6
        return d
    raise ValueError(f'未知的材质画法：{kind}')


def pixels(kind, base, ident, variant=0, *, accent=None):
    """输出 RGB 数组。保持材料底色，深色面适当减小绝对明暗差。"""
    base = color(base)
    rng = np.random.default_rng(seed(ident, variant))
    if kind in ('earth', 'snow', 'rock', 'plaster', 'worn'):
        d = _ground(rng, kind)
    elif kind in ('stone', 'jade', 'block', 'cap', 'tread', 'setts'):
        d = _masonry(rng, kind)
    elif kind in ('paving', 'inlay', 'sand_edge', 'stepping'):
        d = _paving(rng)
    elif kind in ('planks', 'wood', 'end'):
        d = _timber(rng, kind)
    elif kind == 'tile':
        d = _tiles(rng)
    else:
        d = _detail(rng, kind)

    strength = min(1, max(.55, base.mean() / 86))
    if accent is not None:
        y, x = np.indices((16, 16))
        if kind == 'worn':
            blend = np.clip(1 - np.minimum(abs(x - 4), abs(x - 11)) / 2, 0, 1) * .34
        elif kind == 'sand_edge':
            blend = np.clip(1 - x / 7, 0, 1) * .8
            d = d * (1 - blend) + _ground(rng, 'earth') * blend
        elif kind == 'stepping':
            inside = (x > 1) & (x < 14) & (y > 0) & (y < 15) & (abs(x - 7.5) + abs(y - 7.5) < 12)
            blend = inside.astype(float)
            d = np.where(inside, _masonry(rng, 'block'), _ground(rng, 'earth'))
            d[inside & ((x == 2) | (y == 1))] = 13
            d[inside & ((x == 13) | (y == 14))] = -17
        elif kind == 'inlay':
            blend = ((x == 2) | (x == 13)).astype(float)
            d[blend > 0] *= .35
        else:
            raise ValueError(f'材质没有镶边或磨痕：{kind}')
        base = base + (color(accent) - base) * blend[..., None]
    shift = d[..., None] * strength
    dark = [1.25, 1, .55] if kind == 'snow' else [.97, .97, .95]
    rgb = np.clip(base + shift * np.where(shift > 0, [1.04, 1, .93], dark), 0, 255)
    return rgb.astype(np.uint8).repeat(2, 0).repeat(2, 1)


def png(kind, base, ident, variant=0, *, accent=None):
    image = Image.fromarray(pixels(kind, base, ident, variant, accent=accent)).convert('RGBA')
    stream = io.BytesIO()
    image.save(stream, format='PNG')
    return stream.getvalue()


def cube(writer, assets, ident, model, texture, kind=None, *, directional=False):
    """保持原注册名、物品模型和朝向；只有完整方块在同一状态中随机选图。"""
    count = {'earth': 4, 'snow': 4, 'worn': 4, 'sand_edge': 4, 'stepping': 3,
             'paving': 3, 'setts': 3, 'inlay': 3, 'rock': 3, 'clear_ice': 8}.get(kind, 1)
    reference = model['textures']['all']
    models = []
    for index in range(count):
        suffix = f'_v{index + 1}' if index else ''
        key = reference.split(':', 1)[1] + suffix
        writer.put(assets / f'textures/{key}.png', texture(index))
        part = model if not index else {**model, 'textures': {'all': reference + suffix}}
        writer.json(assets / f'models/block/{ident}{suffix}.json', part)
        models.append({'model': 'yuanxian:block/' + ident + suffix})
    variants = {}
    for turn, face in enumerate(('north', 'east', 'south', 'west') if directional else ('',)):
        choices = [{**part, 'y': turn * 90} for part in models] if face else models
        variants['facing=' + face if face else ''] = choices[0] if count == 1 else choices
    writer.json(assets / f'blockstates/{ident}.json', {'variants': variants})
