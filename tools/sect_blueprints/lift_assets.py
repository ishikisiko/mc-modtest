"""Deterministic pixel-art textures, block models and blockstates for the 3 elevator themes."""
from __future__ import annotations

import io
from pathlib import Path
from PIL import Image

from province_capitals.regional.v2.common import write_json

TILE = 32
GRID = 4
THEMES = ('pavilion', 'cloud', 'gear')
ROTATIONS = {'north': 0, 'east': 90, 'south': 180, 'west': 270}

PALETTE = {
    'iron': (37, 39, 46),
    'wood': (52, 36, 27),
    'slate': (66, 72, 78),
    'gold': (201, 154, 61),
    'bronze': (94, 73, 45),
    'copper': (156, 101, 60),
    'teal': (31, 78, 84),
    'jade': (90, 220, 192),
    'ember': (240, 150, 56),
}


def _clamp(v: int) -> int:
    return 0 if v < 0 else (255 if v > 255 else v)


def _shade(rgb: tuple[int, int, int], delta: int) -> tuple[int, int, int, int]:
    return (_clamp(rgb[0] + delta), _clamp(rgb[1] + delta), _clamp(rgb[2] + delta), 255)


def _hash(x: int, y: int, seed: int) -> int:
    n = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return (n ^ (n >> 16)) & 0xFF


def _base_tile(base_key: str, seed: int, bevel: bool = True, grain: int = 8) -> Image.Image:
    rgb = PALETTE[base_key]
    img = Image.new('RGBA', (TILE, TILE))
    px = img.load()
    for y in range(TILE):
        for x in range(TILE):
            d = ((_hash(x, y, seed) / 255.0) - 0.5) * grain
            if bevel:
                if x == 0 or y == 0:
                    d += 14
                elif x == TILE - 1 or y == TILE - 1:
                    d -= 16
                elif x == 1 or y == 1:
                    d += 5
                elif x == TILE - 2 or y == TILE - 2:
                    d -= 6
            px[x, y] = _shade(rgb, int(round(d)))
    return img


def _put(px, x: int, y: int, col: tuple[int, int, int, int]) -> None:
    if 0 <= x < TILE and 0 <= y < TILE:
        px[x, y] = col


def _rect(px, x0: int, y0: int, x1: int, y1: int, col: tuple[int, int, int, int]) -> None:
    for y in range(y0, y1):
        for x in range(x0, x1):
            _put(px, x, y, col)


def _add_fret(img: Image.Image, trim_key: str) -> Image.Image:
    px = img.load()
    hi = _shade(PALETTE[trim_key], 12)
    lo = _shade(PALETTE[trim_key], -24)
    # 顶部与底部双细金边线
    _rect(px, 0, 2, TILE, 4, hi)
    _rect(px, 0, 4, TILE, 5, lo)
    _rect(px, 0, TILE - 4, TILE, TILE - 2, hi)
    _rect(px, 0, TILE - 5, TILE, TILE - 4, lo)
    # 两个 16px 周期的像素回纹
    for ox in (2, 18):
        _rect(px, ox, 8, ox + 12, 10, hi)
        _rect(px, ox + 10, 8, ox + 12, 24, hi)
        _rect(px, ox + 2, 22, ox + 12, 24, hi)
        _rect(px, ox + 2, 12, ox + 4, 24, hi)
        _rect(px, ox + 2, 12, ox + 8, 14, hi)
        _rect(px, ox + 6, 12, ox + 8, 19, hi)
        _rect(px, ox + 5, 17, ox + 8, 19, lo)
    return img


def _add_edged(img: Image.Image, trim_key: str) -> Image.Image:
    px = img.load()
    hi = _shade(PALETTE[trim_key], 14)
    lo = _shade(PALETTE[trim_key], -22)
    # 内收梯形回角金框（留出 5px 边，保证 2..14 格方柱也能完整显出金边）
    _rect(px, 5, 5, TILE - 5, 7, hi)
    _rect(px, 5, TILE - 7, TILE - 5, TILE - 5, hi)
    _rect(px, 5, 5, 7, TILE - 5, hi)
    _rect(px, TILE - 7, 5, TILE - 5, TILE - 5, hi)
    # 四角凹耳
    for cx, cy in ((7, 7), (TILE - 10, 7), (7, TILE - 10), (TILE - 10, TILE - 10)):
        _rect(px, cx, cy, cx + 3, cy + 3, hi)
        _rect(px, cx + 1, cy + 1, cx + 2, cy + 2, lo)
    return img


def _add_studs(img: Image.Image, trim_key: str) -> Image.Image:
    px = img.load()
    hi = _shade(PALETTE[trim_key], 18)
    mid = _shade(PALETTE[trim_key], 0)
    lo = _shade(PALETTE[trim_key], -30)
    # 竖向铆接压条与成对铜铆钉
    _rect(px, 1, 0, 3, TILE, lo)
    _rect(px, TILE - 3, 0, TILE - 1, TILE, lo)
    for ry in (4, 12, 20, 28):
        for rx in (6, 16, 26):
            _rect(px, rx - 2, ry - 2, rx + 2, ry + 2, lo)
            _rect(px, rx - 1, ry - 1, rx + 1, ry + 1, mid)
            _put(px, rx - 1, ry - 1, hi)
    return img


def _add_ticks(img: Image.Image, trim_key: str) -> Image.Image:
    px = img.load()
    hi = _shade(PALETTE[trim_key], 12)
    lo = _shade(PALETTE[trim_key], -24)
    _rect(px, 0, 2, TILE, 4, hi)
    _rect(px, 0, TILE - 4, TILE, TILE - 2, hi)
    for x in range(4, TILE - 2, 5):
        _rect(px, x, 6, x + 2, TILE - 6, hi)
        _rect(px, x + 2, 6, x + 3, TILE - 6, lo)
    return img


def _add_cloud(img: Image.Image, trim_key: str) -> Image.Image:
    px = img.load()
    hi = _shade(PALETTE[trim_key], 14)
    lo = _shade(PALETTE[trim_key], -24)
    _rect(px, 0, 2, TILE, 4, hi)
    _rect(px, 0, TILE - 4, TILE, TILE - 2, hi)
    # 如意云头像素纹
    _rect(px, 4, 18, 28, 20, hi)
    _rect(px, 6, 14, 12, 18, hi)
    _rect(px, 20, 14, 26, 18, hi)
    _rect(px, 11, 10, 21, 12, hi)
    _rect(px, 11, 10, 13, 18, hi)
    _rect(px, 19, 10, 21, 18, hi)
    _rect(px, 14, 14, 18, 16, lo)
    _rect(px, 7, 16, 10, 17, lo)
    _rect(px, 22, 16, 25, 17, lo)
    return img


def _slate_roof() -> Image.Image:
    img = _base_tile('slate', seed=61, bevel=False, grain=10)
    px = img.load()
    dark = _shade(PALETTE['slate'], -24)
    light = _shade(PALETTE['slate'], 14)
    for row in range(0, TILE, 8):
        _rect(px, 0, row, TILE, row + 1, light)
        _rect(px, 0, row + 7, TILE, row + 8, dark)
        offset = 4 if (row // 8) % 2 else 0
        for col in range(offset, TILE, 8):
            _rect(px, col, row, col + 1, row + 8, dark)
    return img


def _jade_array() -> Image.Image:
    img = _base_tile('iron', seed=131, bevel=True, grain=6)
    px = img.load()
    jade_hi = _shade(PALETTE['jade'], 24)
    jade_mid = _shade(PALETTE['jade'], -10)
    jade_dim = _shade((28, 96, 86), 0)
    cx = cy = 15.5
    for y in range(TILE):
        for x in range(TILE):
            dx, dy = x - cx, y - cy
            r = (dx * dx + dy * dy) ** 0.5
            if 12.2 <= r <= 14.2 or 6.6 <= r <= 8.2:
                px[x, y] = jade_hi
            elif 10.6 <= r < 12.2 or 4.8 <= r < 6.6:
                px[x, y] = jade_dim
            elif r <= 3.0:
                px[x, y] = jade_hi if r <= 1.8 else jade_mid
            elif (abs(dx) <= 1.0 or abs(dy) <= 1.0) and 3.0 < r < 12.5:
                px[x, y] = jade_mid
            elif abs(abs(dx) - abs(dy)) <= 0.9 and 8.2 < r < 12.4:
                px[x, y] = jade_hi
    return img


def _glow_gem(key: str, seed: int) -> Image.Image:
    img = _base_tile(key, seed=seed, bevel=True, grain=6)
    px = img.load()
    hi = _shade(PALETTE[key], 44)
    mid = _shade(PALETTE[key], 18)
    _rect(px, 5, 5, TILE - 5, TILE - 5, mid)
    _rect(px, 8, 8, 16, 15, hi)
    return img


def build_swatches() -> list[tuple[str, Image.Image]]:
    """Return the 16 ordered 32x32 tiles packed into the 4x4 elevator atlas."""
    return [
        ('iron_plain', _base_tile('iron', 11)),
        ('iron_fret_gold', _add_fret(_base_tile('iron', 23), 'gold')),
        ('iron_edged_gold', _add_edged(_base_tile('iron', 37), 'gold')),
        ('iron_studs_copper', _add_studs(_base_tile('iron', 43), 'copper')),
        ('iron_ticks_gold', _add_ticks(_base_tile('iron', 53), 'gold')),
        ('wood_plain', _base_tile('wood', 59, grain=12)),
        ('slate_roof', _slate_roof()),
        ('gold_plain', _base_tile('gold', 71, grain=6)),
        ('bronze_plain', _base_tile('bronze', 79, grain=8)),
        ('bronze_fret_gold', _add_fret(_base_tile('bronze', 83), 'gold')),
        ('copper_plain', _base_tile('copper', 97, grain=8)),
        ('teal_cloud_gold', _add_cloud(_base_tile('teal', 101), 'gold')),
        ('teal_ticks_gold', _add_ticks(_base_tile('teal', 107), 'gold')),
        ('jade_array', _jade_array()),
        ('jade_plain', _glow_gem('jade', 137)),
        ('ember_plain', _glow_gem('ember', 149)),
    ]


def _save_png(path: Path, image: Image.Image) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    buf = io.BytesIO()
    image.save(buf, format='PNG', optimize=True)
    path.write_bytes(buf.getvalue())


def write_lift_assets(assets: Path, surface_model) -> None:
    """Write atlas, block textures, 3-theme block models and blockstates under assets/yuanxian."""
    tex_dir = assets / 'textures/block/sect_lift'
    swatches = build_swatches()
    atlas = Image.new('RGBA', (TILE * GRID, TILE * GRID))
    for idx, (name, tile) in enumerate(swatches):
        atlas.paste(tile, ((idx % GRID) * TILE, (idx // GRID) * TILE))
        _save_png(tex_dir / f'{name}.png', tile)
    _save_png(tex_dir / 'atlas.png', atlas)

    tex = lambda name: f'yuanxian:block/sect_lift/{name}'
    materials = {
        'iron': {'side': tex('iron_plain'), 'opaque': True},
        'iron_fret': {'side': tex('iron_fret_gold'), 'opaque': True},
        'iron_edged': {'side': tex('iron_edged_gold'), 'opaque': True},
        'iron_studs': {'side': tex('iron_studs_copper'), 'opaque': True},
        'bronze': {'side': tex('bronze_plain'), 'opaque': True},
        'bronze_fret': {'side': tex('bronze_fret_gold'), 'opaque': True},
        'gold': {'side': tex('gold_plain'), 'opaque': True},
        'copper': {'side': tex('copper_plain'), 'opaque': True},
        'teal_cloud': {'side': tex('teal_cloud_gold'), 'opaque': True},
        'teal_ticks': {'side': tex('teal_ticks_gold'), 'opaque': True},
        'jade': {'side': tex('jade_plain'), 'opaque': True, 'face_light': 12},
        'ember': {'side': tex('ember_plain'), 'opaque': True, 'face_light': 12},
    }

    # 三套呼梯仪碑（底层青铜基座 + 主题碑身 + 金顶沿 + 顶珠发光块）
    terminal_specs = {
        'pavilion': ('bronze', 'iron_edged', 'gold', 'jade'),
        'cloud': ('bronze', 'teal_ticks', 'gold', 'jade'),
        'gear': ('bronze', 'iron_studs', 'gold', 'ember'),
    }
    for theme, (base, body, cap, gem) in terminal_specs.items():
        boxes = [
            (1, 0, 1, 15, 3, 15, base),
            (2, 3, 2, 14, 13, 14, body),
            (1, 13, 1, 15, 14, 15, cap),
            (5, 14, 5, 11, 16, 11, gem),
        ]
        write_json(assets / f'models/block/sect_lift_terminal_{theme}.json',
                   surface_model(boxes, materials))

    # 三套站台护门（关闭态模型）
    gate_shapes = {
        # 玄铁双扇回纹平推门
        'pavilion': [
            (0, 0, 7, 8, 16, 9, 'iron_edged'),
            (8, 0, 7, 16, 16, 9, 'iron_edged'),
            (0, 6, 6, 16, 10, 10, 'bronze_fret'),
            (0, 14, 6, 16, 16, 10, 'gold'),
        ],
        # 青铜云台下沉式如意云纹玉栏
        'cloud': [
            (0, 0, 6, 16, 2, 10, 'bronze'),
            (0, 2, 7, 16, 10, 9, 'teal_cloud'),
            (0, 10, 6, 16, 12, 10, 'gold'),
            (0, 0, 6, 3, 13, 10, 'bronze'),
            (13, 0, 6, 16, 13, 10, 'bronze'),
            (0, 13, 6, 3, 15, 10, 'jade'),
            (13, 13, 6, 16, 15, 10, 'jade'),
        ],
        # 玄枢机楼铸铁竖栅升降闸门
        'gear': [
            (0, 13, 6, 16, 16, 10, 'iron_studs'),
            (0, 6, 6, 16, 8, 10, 'copper'),
            (1, 0, 7, 3, 14, 9, 'iron'),
            (5, 0, 7, 7, 14, 9, 'iron'),
            (9, 0, 7, 11, 14, 9, 'iron'),
            (13, 0, 7, 15, 14, 9, 'iron'),
        ],
    }
    for theme, boxes in gate_shapes.items():
        write_json(assets / f'models/block/sect_lift_gate_{theme}.json',
                   surface_model(boxes, materials))

    write_json(assets / 'models/block/sect_lift_gate_open.json',
               {'parent': 'minecraft:block/block', 'textures': {'particle': tex('iron_plain')}})

    terminal_variants = {}
    for theme in THEMES:
        for face, turn in ROTATIONS.items():
            terminal_variants[f'facing={face},theme={theme}'] = {
                'model': f'yuanxian:block/sect_lift_terminal_{theme}',
                'y': turn,
            }
    write_json(assets / 'blockstates/sect_lift_terminal.json', {'variants': terminal_variants})

    gate_variants = {'open=true': {'model': 'yuanxian:block/sect_lift_gate_open'}}
    for theme in THEMES:
        for face, turn in ROTATIONS.items():
            gate_variants[f'facing={face},open=false,theme={theme}'] = {
                'model': f'yuanxian:block/sect_lift_gate_{theme}',
                'y': turn,
            }
    write_json(assets / 'blockstates/sect_lift_gate.json', {'variants': gate_variants})
