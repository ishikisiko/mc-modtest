"""由材料目录生成物品：皮骨按境界×稀有度，妖丹再分五行；掉落概率另由统一掉落表持有。"""
from __future__ import annotations

import argparse
import io
import json
import math
from pathlib import Path

from PIL import Image, ImageDraw

from tools.language_assets import language_text, load_language

ROOT = Path(__file__).resolve().parents[2]


def encoded(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + '\n').encode()


def catalogue(root=ROOT):
    data = json.loads((root / 'tools/beast_materials/catalogue.json').read_text())
    if data['schema'] != 1 or data['realm_multiplier'] < 1:
        raise ValueError('材料目录版本或境界倍率错误')
    for key in ('materials', 'realms', 'rarities', 'elements'):
        ids = [v['id'] for v in data[key]]
        if len(set(ids)) != len(ids) or not ids:
            raise ValueError('材料目录重复或为空：' + key)
    if [v['id'] for v in data['rarities']] != ['common', 'uncommon', 'rare', 'legendary']:
        raise ValueError('材料稀有度顺序错误')
    if data['fallback_realm'] not in [v['id'] for v in data['realms']]:
        raise ValueError('缺少默认境界')
    if data['legacy_element'] not in [v['id'] for v in data['elements']]:
        raise ValueError('旧妖丹对应的五行不存在')
    for element in data['elements']:
        if len(element['tones']) != 5 or len(element['pattern']) != 12 or any(len(row) != 12 for row in element['pattern']):
            raise ValueError('妖丹纹样须为12×12，底色须为5级：' + element['id'])
    return data


def variants(data):
    realms = [v['id'] for v in data['realms']]
    for material in data['materials']:
        first = realms.index(material['minimum_realm'])
        for element in data['elements'] if material.get('elements') else [None]:
            for tier, realm in enumerate(data['realms']):
                if tier < first:
                    continue
                for rarity in data['rarities']:
                    parts = [material['id'], *([element['id']] if element else []), realm['id'], rarity['id']]
                    name = '_'.join(parts)
                    price = material['base_price'] * data['realm_multiplier'] ** tier * rarity['price_multiplier']
                    if not 1 <= price <= 100_000:
                        raise ValueError('回收单价超出交易范围：' + name)
                    yield dict(id='yuanxian:' + name, family=material['id'], element=element['id'] if element else '',
                               realm='yuanxian:' + realm['id'], rarity=rarity['id'], price=price,
                               color=int(rarity['color'], 16)), material, element, realm, rarity


def icon(shape, tint, rarity, tier):
    """32像素原画：完整轮廓、材质纹理、境界纹路与稀有度角标。"""
    im = Image.new('RGBA', (32, 32))
    d = ImageDraw.Draw(im)
    base = tuple(bytes.fromhex(tint))
    def shade(amount):
        return tuple(max(0, min(255, c + amount)) for c in base) + (255,)
    dark, mid, light = shade(-65), shade(-12), shade(42)
    if shape == 'hide':
        outline = [(8, 3), (12, 5), (20, 5), (24, 3), (28, 7), (25, 12), (26, 21),
                   (29, 26), (24, 29), (19, 26), (13, 26), (8, 29), (3, 26), (6, 21), (7, 12), (4, 7)]
        d.polygon(outline, fill=dark)
        d.polygon([(9, 6), (13, 8), (19, 8), (23, 6), (25, 8), (22, 13), (23, 22),
                   (26, 25), (24, 26), (19, 23), (12, 23), (8, 26), (6, 25), (9, 21), (10, 13), (7, 8)], fill=mid)
        d.line([(12, 10), (11, 17), (12, 22)], fill=light, width=2)
        d.line([(20, 10), (21, 17), (20, 22)], fill=shade(-35))
        for x, y in [(15, 10), (17, 13), (14, 16), (18, 18), (15, 21)]:
            d.line((x, y, x + 1, y + 1), fill=shade(15))
    elif shape == 'bone':
        d.polygon([(5, 3), (9, 3), (12, 6), (12, 10), (23, 21), (27, 20), (30, 23),
                   (30, 27), (27, 30), (23, 30), (21, 27), (10, 16), (6, 16), (3, 13), (3, 9), (5, 7)], fill=dark)
        d.polygon([(6, 5), (9, 5), (10, 8), (9, 11), (24, 25), (26, 23), (28, 24),
                   (28, 27), (26, 28), (24, 27), (11, 13), (7, 14), (5, 12), (5, 10), (7, 8)], fill=shade(30))
        d.line((10, 10, 24, 25), fill=shade(65), width=2)
        d.line((8, 12, 22, 26), fill=mid)
        d.line((16, 15, 18, 19), fill=shade(-30))
    else:
        raise ValueError('未知材料形状：' + shape)
    # 角标不覆盖物品主体；数量随境界增加，颜色取材料稀有度。
    accent = tuple(bytes.fromhex(rarity)) + (255,)
    for i in range(tier + 1):
        x = 2 + i * 3
        d.rectangle((x, 30, x + 1, 31), fill=accent)
    blob = io.BytesIO()
    im.save(blob, format='PNG')
    return blob.getvalue()


def core_icon(element, rarity, rank, tier):
    """五行妖丹：底色和丹纹看五行，大小与丹晕看境界，丹纹亮度和光点看稀有度。"""
    def rgb(value):
        return tuple(bytes.fromhex(value)) + (255,)

    def mix(a, b, amount):
        return tuple(round(x + (y - x) * amount) for x, y in zip(a[:3], b[:3])) + (255,)

    tones = [rgb(tone) for tone in element['tones']]
    ink, glow, accent = rgb(element['ink']), rgb(element['glow']), rgb(rarity)
    pattern, stage = element['pattern'], tier - 1
    radius, cx, cy = (9.2, 10.2, 11.2, 12.0)[stage], 15.5, 14.0
    im = Image.new('RGBA', (32, 32))
    px = im.load()
    for y in range(32):
        for x in range(32):
            dx, dy = x - cx, y - cy
            distance = math.hypot(dx, dy)
            if distance > radius:
                continue
            if distance > radius - 1.15:
                px[x, y] = tones[0]
                continue
            nx, ny = dx / radius, dy / radius
            light = -.55 * nx - .62 * ny + .56 * math.sqrt(max(0, 1 - nx * nx - ny * ny))
            # 右下留一道反光，丹体才像珠子。
            if light < .02 and distance > radius - 2.6 and nx + ny > .75:
                px[x, y] = tones[2]
                continue
            px[x, y] = tones[1 if light < .12 else 2 if light < .5 else 3 if light < .86 else 4]
    left, top = round(cx - 5.5), round(cy - 5.5)
    for j, row in enumerate(pattern):
        below = pattern[min(j + 1, 11)]
        for i, cell in enumerate(row):
            x, y = left + i, top + j
            if cell != '#' or math.hypot(x - cx, y - cy) > radius - 1.6:
                continue
            px[x, y] = mix(px[x, y], ink if rank < 2 or (i + j) % 3 else glow, (.42, .72, 1, 1)[rank])
            if rank >= 2 and px[x, y + 1][3] and below[i] != '#':
                px[x, y + 1] = mix(px[x, y + 1], tones[1], .45)
    hx, hy = round(cx - radius * .46), round(cy - radius * .52)
    for x, y in ((hx, hy), (hx + 1, hy), (hx, hy + 1)):
        px[x, y] = glow
    # 金丹起多一圈丹晕，元婴、化神逐级加厚。
    if stage:
        halo = mix(tones[3], tones[4], .5)[:3] + ((150, 185, 220)[stage - 1],)
        for angle in range(360):
            if not {1: 200 < angle < 290, 2: 180 < angle < 300 or 20 < angle < 90,
                    3: not (100 < angle < 130 or 310 < angle < 340)}[stage]:
                continue
            x = round(cx + (radius + 1.7) * math.cos(math.radians(angle)))
            y = round(cy + (radius + 1.7) * math.sin(math.radians(angle)))
            if 0 <= x < 32 and 0 <= y < 30 and not px[x, y][3]:
                px[x, y] = halo
    # 罕见两粒光点，传说四粒并描金边。
    for x, y in [(3, 5), (27, 22), (26, 3), (4, 23)][:(0, 0, 2, 4)[rank]]:
        for a, b in ((0, 0), (1, 0), (0, 1), (-1, 0), (0, -1)):
            px[x + a, y + b] = accent if a or b else glow
    if rank == 3:
        for y in range(32):
            for x in range(32):
                if radius - 1.15 < math.hypot(x - cx, y - cy) <= radius:
                    px[x, y] = accent if x + y < cx + cy + 4 else mix(accent, tones[0], .45)
    # 角标沿用兽皮兽骨：数量是境界，颜色是稀有度。
    for i in range(tier + 1):
        for a in (0, 1):
            for b in (0, 1):
                px[2 + i * 3 + a, 30 + b] = accent
    blob = io.BytesIO()
    im.save(blob, format='PNG')
    return blob.getvalue()


def outputs(root=ROOT):
    data = catalogue(root)
    rows = list(variants(data))
    base = root / 'src/main/resources'
    out = {}
    language = base / 'assets/yuanxian/lang/zh_cn.json'
    original = load_language(language.read_text())
    lang = dict(original)
    # 五行上线前的十六种妖丹已改名，旧名称不再保留。
    for material in data['materials']:
        if material.get('elements'):
            for realm in data['realms']:
                for rarity in data['rarities']:
                    lang.pop('_'.join(('item.yuanxian.' + material['id'], realm['id'], rarity['id'])), None)
    ranks = [v['id'] for v in data['rarities']]
    for variant, material, element, realm, rarity in rows:
        id = variant['id'].split(':')[1]
        kind = element['name'] + '行' if element else ''
        lang['item.yuanxian.' + id] = realm['name'] + '·' + rarity['name'] + kind + material['name']
        tier = data['realms'].index(realm)
        out[base / f'assets/yuanxian/models/item/{id}.json'] = encoded({
            'parent': 'minecraft:item/generated', 'textures': {'layer0': 'yuanxian:item/' + id}})
        out[base / f'assets/yuanxian/textures/item/{id}.png'] = (
            core_icon(element, rarity['color'], ranks.index(rarity['id']), tier) if element
            else icon(material['shape'], realm['tint'], rarity['color'], tier))
    lang.update({
        'tooltip.yuanxian.beast_material.recycle': '城镇铁匠持续收购：每件 %s 枚下品灵石',
        'tooltip.yuanxian.beast_material.use': '可携带到城镇铁匠处，选择“卖出”批量回收。',
        'screen.yuanxian.commerce.batch_detail_recycling': '总价 %s 枚；持续收购',
    })
    out[language] = language_text(original, lang).encode()
    out[base / 'data/yuanxian/beast_materials/materials.json'] = encoded({
        'schema': data['schema'], 'fallback_realm': 'yuanxian:' + data['fallback_realm'],
        'legacy_element': data['legacy_element'], 'elements': [e['id'] for e in data['elements']],
        'rarities': [r['id'] for r in data['rarities']], 'variants': [v for v, *_ in rows]})
    for material in data['materials']:
        out[base / f'data/yuanxian/tags/item/{material["id"]}.json'] = encoded({
            'replace': False, 'values': [v['id'] for v, *_ in rows if v['family'] == material['id']]})
    return out


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--check', action='store_true')
    args = p.parse_args()
    stale = []
    for path, blob in outputs().items():
        if args.check:
            if not path.is_file() or path.read_bytes() != blob:
                stale.append(str(path.relative_to(ROOT)))
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(blob)
    if stale:
        print('\n'.join(stale))
        return 1
    print('妖兽材料：' + ('生成结果一致' if args.check else '已生成'))
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
