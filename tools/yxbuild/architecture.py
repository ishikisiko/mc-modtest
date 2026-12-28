"""把各导出器的构件合并为同一个目录。体积、可见面和材质分别共用。"""
from __future__ import annotations

from collections import defaultdict
import gzip
import hashlib
import json
from pathlib import Path

from tools.lord_manors.surfaces import FACES, default_uv, exposed, lengthwise


SOURCES = {
    'lord_manors': ('lord_manors', 'lord_manors/catalog.json'),
    'qianji': ('qianji', 'qianji/components/catalog.json'),
    'tianheng': ('tianheng', 'tianheng/components/catalog.json'),
    'quarters': ('province_capitals_v11', 'quarters/catalog.json'),
    'dungeon': ('province_capitals_v11', 'dungeon/components/catalog.json'),
    'sect': ('sect_blueprints', 'sect_blueprints/court_components.json.gz'),
    'wayside': ('province_capitals_v11', 'wilderness/landmark/components/catalog.json'),
}
BOOKS = 'qianji/components/bookcases.json'
OUTPUT = 'data/yuanxian/architecture/catalog.json'
SIDES = {face[0]: 1 << i for i, face in enumerate(FACES)}
PLANES = {face[0]: face for face in FACES}
# 与运行期 ArchitectureCatalog.Volume 的单格上限一致。在合并目录时保留来源。
MAX_VOLUME_BOXES = 128


def inputs():
    result = defaultdict(list)
    for owner, path in [*SOURCES.values(), ('qianji', BOOKS)]:
        result[owner].append('resources/data/yuanxian/' + path)
    return dict(result)


def source(owner, path):
    # 生成器沙箱将两个已跟踪的上游投影到 src，其他上游仍在各自的独占目录。
    root = Path('src/main/resources') if owner in ('lord_manors', 'qianji') else Path('build/generated') / owner / 'resources'
    return root / 'data/yuanxian' / path


def finish(spec, face, uv, lettering):
    """材质、柜面方向和字图取样都属于表面参数，不参与底框编号。"""
    texture = spec.get('sides', {}).get(face, spec['texture'])
    rotation = 0
    if face == 'up' and spec.get('rotate_top'):
        uv = [16-uv[2], 16-uv[3], 16-uv[0], 16-uv[1]]
        rotation = 180
    if texture in lettering:
        tile = lettering[texture]
        x, y, w, h, width, height = tile['rect']
        texture = tile['texture']
        uv = [(16*x + w*uv[0])/width, (16*y + h*uv[1])/height,
              (16*x + w*uv[2])/width, (16*y + h*uv[3])/height]
    if not texture.startswith(('yuanxian:', 'minecraft:')) or not all(0 <= v <= 16 for v in uv):
        raise ValueError(('构件材质或 UV 越界', texture, uv))
    return texture, uv, rotation


class Catalog:
    def __init__(self, books):
        self.books = books
        self.bounds = {}
        self.volumes = {}
        self.bases = {}
        self.textures = {}
        self.finishes = {}
        self.models = {}
        self.families = {}
        self.banks = set()

    def box(self, box):
        key = tuple(box[:6])
        if (len(key) != 6 or not all(isinstance(v, (int, float)) and v*8 == int(v*8) for v in key)
                or not all(0 <= key[i] < key[i+3] <= 16 for i in range(3))):
            raise ValueError(('构件体积越出单格', key))
        return self.bounds.setdefault(key, len(self.bounds))

    def volume(self, boxes):
        # 选框和碰撞只看体积。即使木料、题字、朝向不同，同一组盒子也只计算一次。
        key = tuple(sorted({self.box(b) for b in boxes}))
        if len(key) > MAX_VOLUME_BOXES:
            raise ValueError(f'单格体积含 {len(key)} 个不同的盒子，上限 {MAX_VOLUME_BOXES}')
        return self.volumes.setdefault(key, len(self.volumes))

    def texture(self, name):
        return self.textures.setdefault(name, len(self.textures))

    def model(self, boxes, palette, lettering, particle):
        # 整面默认沿用方块坐标。只有跨格图案、裁过的底面和旋转的柜顶需要单独记 UV。
        # 顺长边的木纹只多记一个 90，坐标由读取方换算。
        parts = []
        for bounds, role, faces, timber in exposed(boxes, palette):
            spec = palette[role]
            masks = defaultdict(int)
            for side, (uv, _) in faces.items():
                texture, uv, rotation = finish(spec, side, uv, lettering)
                if particle is None:
                    particle = texture
                if rotation or uv != default_uv(bounds, side):
                    custom = (*uv, rotation)
                else:
                    custom = (90,) if spec.get('grain') and lengthwise(timber, PLANES[side]) else ()
                key = (self.texture(texture), spec['layer'], spec.get('light', 0), *custom)
                skin = self.finishes.setdefault(key, len(self.finishes))
                masks[skin] |= SIDES[side]
            for skin, mask in masks.items():
                base = self.bases.setdefault((self.box(bounds), mask), len(self.bases))
                parts.extend((base, skin))
        if particle is None:
            raise ValueError('构件缺少可取样的破坏粒子材质')
        key = (self.texture(particle), *parts)
        return self.models.setdefault(key, len(self.models))

    def profile(self, profile, palette, lettering, mesh, family):
        if mesh:
            # 独立高精度家具只在这里登记物理体积；网格仍在客户端陈设目录。
            profile['boxes'] = self.volume(profile['boxes'])
        else:
            self.appearance(profile, palette, lettering, family)
        for name in ('collision', 'occlusion'):
            profile[name] = self.volume(profile[name])
        profile['translucent'] = {key: self.volume(boxes) for key, boxes in profile['translucent'].items()}

    def appearance(self, profile, palette, lettering, family):
        pieces, rows = [], []
        for b in profile['boxes']:
            if b[6] == self.books['marker_role']:
                rows.append([*b[:6], *b[7:9]])
            else:
                pieces.append(b)
        if not pieces and not rows:
            raise ValueError('构件缺少体积')
        if rows:
            profile['books'] = rows
        # 街坊的柜体、窗棂常有整块被包住的内衬，破坏粒子沿用第一个外露面的材质。
        particle = None
        if family != 'quarters':
            particle = palette[pieces[0][6]]['texture'] if pieces else self.books['textures'][0]
        profile['model'] = self.model(pieces, palette, lettering, particle)
        profile['boxes'] = self.volume(profile.pop('outline', pieces))

    def add(self, name, raw):
        family = json.loads(raw)
        if family['schema'] != 1 or not (family['banks'] or name == 'tianheng' and family['materials']):
            raise ValueError('无效的构件来源：' + name)
        family['source_sha256'] = hashlib.sha256(raw).hexdigest()
        lettering = family.pop('lettering', {})
        for bank in family['banks']:
            count = len(bank['profiles'])
            if name == 'wayside':
                if not 1 <= count <= 32 or len(bank['cuts']) != count:
                    raise ValueError('通用建材的款式和造型数量不符：' + bank['id'])
            elif 'cuts' in bank or not 1 <= count <= 32:
                raise ValueError('构件形状不齐：' + bank['id'])
            if bank['id'] in self.banks:
                raise ValueError('重复的构件组或形状不齐：' + bank['id'])
            self.banks.add(bank['id'])
            palette = bank.pop('palette', {})
            for spec in palette.values():
                spec['opaque'] = spec['layer'] == 'solid'
            for i, profile in enumerate(bank['profiles']):
                try:
                    self.profile(profile, palette, lettering, bank.get("mesh"), name)
                except ValueError as error:
                    raise ValueError(f"{name}/{bank['id']}[shape={i}]：{error}") from error
        self.families[name] = family

    def data(self):
        return dict(schema=1, bounds=list(self.bounds), volumes=list(self.volumes), bases=list(self.bases),
                    textures=list(self.textures), finishes=list(self.finishes), models=list(self.models),
                    book_textures=self.books['textures'], families=self.families)


def build():
    books = json.loads(source('qianji', BOOKS).read_bytes())
    books['textures'] = ['yuanxian:block/qianji/qianji_' + role for role in books['book_roles']]
    catalog = Catalog(books)
    for family, paths in SOURCES.items():
        path = source(*paths)
        raw = path.read_bytes()
        catalog.add(family, gzip.decompress(raw) if path.suffix == '.gz' else raw)
    dest = Path('build/generated/architecture/resources') / OUTPUT
    dest.parent.mkdir(parents=True, exist_ok=True)
    data = catalog.data()
    dest.write_text(json.dumps(data, ensure_ascii=False, separators=(',', ':')) + '\n', encoding='utf-8')
    print('建筑构件目录：', len(catalog.banks), '组，', {k: len(v) for k, v in data.items() if isinstance(v, list)})


if __name__ == '__main__':
    build()
