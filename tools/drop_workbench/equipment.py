"""从实际器谱、材阶、物品注册和穿戴模型生成工作台装备图鉴。"""
from __future__ import annotations

import argparse
import base64
from functools import lru_cache
import gzip
import hashlib
import io
import json
from pathlib import Path
import re

import numpy as np
from PIL import Image

from tools.combat_preview import item_model
from tools.equipment.suite_preview import wearing
from tools.forging.armor_sets import SLOT_KIND
from tools.validate_mod_items import registration_body
from .item_render import Renderer, Resources
from .quest_sets import PICK_NAMES, RANK_LABELS, REALMS, four_description, two_description

ROOT = Path(__file__).resolve().parents[2]
SLOTS = {"helmet": "头盔", "chestplate": "胸甲", "leggings": "护腿", "boots": "战靴"}
TOOLS = {"pickaxe": "镐", "axe": "斧", "shovel": "锹", "hoe": "锄"}
WEAPONS = {"sword": "剑", "spear": "枪", "gauntlet": "拳套"}
# 1.21.1 原版 Tiers 的攻击加值、耐久和采掘速度。源仙套装使用材阶表覆盖这些数值。
TIERS = {"iron": (2, 250, 6), "diamond": (3, 1561, 8), "netherite": (4, 2031, 9)}
IRON_ARMOR = {"helmet": 2, "chestplate": 6, "leggings": 5, "boots": 2}


def read(path):
    return json.loads(path.read_bytes())


def individual_weapons(root, data):
    """非套装兵器分别由 ModItems、ForgedArmsContent 和 LegacyContent 注册。"""
    result = {}

    def add(key, tier, bonus, rate):
        damage, uses, _ = TIERS[tier.lower()]
        result[key] = dict(attack=1 + damage + bonus, speed=round(4 + rate, 2), durability=uses)

    for row in read(data / 'combat/forged_arms.json'):
        if row['id'] in ('xuantie_sword', 'xuantie_spear'):
            add(row['id'], row['item_tier'], row['attack'], -2.4 if row['family'] == 'sword' else -2.8)
    for row in read(data / 'legacy/encounters.json')['items']:
        if 'attack_damage' in row:
            add(row['id'], row['tier'], row['attack_damage'], row['attack_speed'])
    source = (root / 'src/main/java/com/example/yuanxian/item/ModItems.java').read_text()
    for file in (data / 'combat/weapon').glob('*.json'):
        body = registration_body(source, file.stem)
        if not body:
            continue
        hit = re.search(r'SwordItem\.createAttributes\(\s*Tiers\.(\w+),\s*([\d.]+)F?,\s*(-?[\d.]+)F?\)', body)
        if hit:
            add(file.stem, hit[1], float(hit[2]), float(hit[3]))
            if 'DataComponents.UNBREAKABLE' in body:
                result[file.stem]['durability'] = None
    return result


def catalogue(root):
    data = root / 'src/main/resources/data/yuanxian'
    forge = data / 'forging'
    grades = read(forge / 'material_grades.json')
    rules = read(forge / 'rules.json')
    names = read(root / 'src/main/resources/assets/yuanxian/lang/zh_cn.json')
    recipes = {r['output']: r for r in rules['recipes']}
    crafts = {c['recipe']: c for c in read(forge / 'workshop.json')['crafts']}
    innate = read(forge / 'innate_gear.json')
    realm_names = {key: label for key, label, _ in REALMS}
    realms = read(forge / 'industry.json')['classes']
    tiers = {t['set']: t for t in grades['tiers']}
    sets = {'xuantie': dict(name='玄铁')}
    armor = {}
    for entry in read(data / 'equipment/catalogue.json')['items']:
        kind = SLOT_KIND[entry['slot']]
        armor[entry['id']] = dict(armor=IRON_ARMOR[kind], toughness=0, body_defense=0,
                                  durability=grades['armorWear'][kind] * entry['durability_multiplier'])
    for entry in read(data / 'immortal_equipment/catalogue.json')['sets']:
        key = entry['id']
        bonuses = entry['bonuses']
        sets[key] = dict(name=entry['name'], two=two_description(key, bonuses['two']),
                         four=four_description(key, bonuses['four']))
        for part in entry['armor']:
            armor[part['id']] = part['stats']
    standalone = individual_weapons(root, data)
    weapons = {doc['item']: ('gauntlet' if doc['family'] == 'fist' else doc['family'])
               for doc in (read(p) for p in sorted((data / 'combat/weapon').glob('*.json')))}
    kinds = {key: crafts[r['id']]['kind'] for key, r in recipes.items()}
    kinds = {key: kind for key, kind in kinds.items() if kind != 'flying_sword'}
    kinds.update(weapons)
    items = []
    for item, kind in kinds.items():
        key = item.split(':')[1]
        recipe = recipes.get(item)
        group = key.removesuffix('_' + kind)
        if group == 'forged':
            group = 'xuantie'
        grade = tiers.get(grades['aliases'].get(key, key).removesuffix('_' + kind))
        category = 'armor' if kind in SLOTS else 'tool' if kind in TOOLS else 'weapon'
        realm = realms[grade['realm']] if grade else (recipe or {}).get('quality_tier')
        if category == 'armor':
            stats = dict(armor[item])
            if grade:
                wear = grades['armorWear'][kind] * grade['armorFactor']
                stats['durability'] = (wear * (9 + grade['rank']) + 9) // 10
            primary = 'body_defense'
        elif category == 'tool':
            _, uses, speed = TIERS['iron']
            stats = dict(mine=grade['mine'] if grade else speed, durability=grade['uses'] if grade else uses)
            if kind == 'pickaxe':
                stats['pick'] = PICK_NAMES[grade['pick'] if grade else 'iron']
            primary = 'mine'
        else:
            stats = (dict(attack=grade['sword'] + grades['attack'][kind], speed=grades['speed'][kind],
                          durability=grade['uses']) if grade else standalone[key])
            primary = 'attack'
        field = 'body_defense' if category == 'armor' else 'attack_and_mining'
        step = rules['quality_steps'][realm][field] if recipe else 0
        values = [stats.pop(primary)]
        if step:
            values += [values[0] + n * step for n in range(1, 4)]
        label = (SLOTS | TOOLS | WEAPONS)[kind]
        if key == 'zhenyue_ruler':
            label = '尺'
        display_realm = '入门' if group == 'xuantie' else realm_names.get(realm, '其他')
        rows = [dict(name=t['name'], text=t['text']) for t in innate.get(item, [])]
        traits = [names['forging.yuanxian.trait.' + t] for t in recipe['traits']] if recipe else []
        items.append(dict(id=key, name=names['item.yuanxian.' + key], category=category, kind=label,
                          realm=display_realm, group=group if group in sets else '', values=values,
                          rank=RANK_LABELS[grade['rank']] if grade else '', stats=stats,
                          innate=rows, traits=traits))
    for key, group in sets.items():
        pieces = [i for i in items if i['group'] == key and i['category'] == 'armor']
        if len(pieces) != 4:
            raise ValueError('缺少护甲部位：' + key)
        group['defense'] = [sum(p['values'][q] for p in pieces) for q in range(4)]
        group['armor'] = sum(p['stats']['armor'] for p in pieces)
        group['toughness'] = sum(p['stats']['toughness'] for p in pieces)
    version = re.search(r'^mod_version=(\S+)$', (root / 'gradle.properties').read_text(), re.M)[1]
    return dict(version=version, sets=sets, items=items,
                qualities=[names[f'forging.yuanxian.quality.{q}'] for q in range(1, 5)])


def mesh(quads):
    """将实际模型按材质分批，保留贴图坐标。三角面在原查看器中以重复尾点表示。"""
    batches = {}
    for q in quads:
        key = id(q.tex) if q.tex is not None else tuple(q.color)
        if key not in batches:
            batch = dict(points=[], uv=[])
            if q.tex is None:
                batch['color'] = list(q.color)
            else:
                buf = io.BytesIO()
                Image.fromarray(np.rint(q.tex * 255).astype('uint8')).save(buf, 'PNG')
                batch['texture'] = base64.b64encode(buf.getvalue()).decode('ascii')
            batches[key] = batch
        batch = batches[key]
        for i in ((0, 1, 2) if np.array_equal(q.pos[2], q.pos[3]) else (0, 1, 2, 0, 2, 3)):
            batch['points'].extend(q.pos[i])
            if q.uv is not None:
                batch['uv'].extend(q.uv[i])
    for batch in batches.values():
        batch['points'] = np.round(batch['points'], 5).tolist()
        batch['uv'] = np.round(np.asarray(batch['uv']) / 16, 6).tolist()
    return list(batches.values())


def write_blob(out, key, suffix, raw):
    name = key + '-' + hashlib.sha256(raw).hexdigest()[:12] + suffix
    (out / name).write_bytes(raw)
    return name


def write_mesh(out, key, quads):
    raw = json.dumps(mesh(quads), separators=(',', ':'), allow_nan=False).encode()
    return write_blob(out, key, '.json.gz', gzip.compress(raw, compresslevel=5, mtime=0))


def build(root, out, client):
    out.mkdir(parents=True, exist_ok=True)
    data = catalogue(root)
    resources = root / 'src/main/resources'
    assets = item_model.Assets([resources], client)
    assets.texture = lru_cache(maxsize=256)(assets.texture)
    renderer = Renderer(Resources([resources], client))
    for item in data['items']:
        key = item['id']
        model = item_model.ItemModel(assets, 'yuanxian:item/' + key)
        if model.base.res.errors or model.base.res.warnings or not model.base.quads:
            raise ValueError((key, model.messages()))
        item['model'] = write_mesh(out, key, model.base.quads)
        image = renderer.icon('yuanxian:' + key, 64)
        if not image.getbbox():
            raise ValueError('空的装备图标：' + key)
        buf = io.BytesIO()
        image.save(buf, 'PNG')
        item['icon'] = write_blob(out, key, '.png', buf.getvalue())
    for key, group in data['sets'].items():
        group['model'] = write_mesh(out, key, wearing(resources / 'assets/yuanxian', key, root=root))
    (out / 'index.json').write_text(json.dumps(data, ensure_ascii=False, separators=(',', ':')) + '\n')
    print(f"装备图鉴：{len(data['items'])} 件，{len(data['sets'])} 套，版本 {data['version']}")


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--client', type=Path, required=True)
    parser.add_argument('--out', type=Path, default=ROOT / 'reports/drop-workbench/site/equipment')
    args = parser.parse_args()
    build(ROOT, args.out, args.client)
