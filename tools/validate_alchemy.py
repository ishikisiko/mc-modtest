#!/usr/bin/env python3
"""Validate bundled alchemy rules, survival resources, modeled furnace and optional jar."""
from __future__ import annotations

import argparse
import hashlib
import json
import math
from pathlib import Path
import re
import struct
import zipfile
import sys
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from tools import crafting_quality
from tools.runtime_resources.read import DirectoryResources

ROOT = Path(__file__).resolve().parents[1]
RESOURCES = Path('src/main/resources')
ASSETS = RESOURCES / 'assets/yuanxian'
DATA = RESOURCES / 'data/yuanxian'
RULES = DATA / 'alchemy/rules.json'
JAVA = Path('src/main/java/com/example/yuanxian')
SOURCE_FILES = tuple(JAVA / f'{name}.java' for name in (
    'alchemy/LearnedFormulas', 'alchemy/AlchemyKnowledge', 'alchemy/AlchemyAutofill',
    'item/FormulaItem', 'alchemy/AlchemyMenu', 'alchemy/AlchemyBatch', 'alchemy/PillQuality', 'alchemy/MedicineState',
    'alchemy/MedicineRuntime', 'block/entity/AlchemyFurnaceBlockEntity',
    'item/AlchemyPillItem', 'item/ModDataComponents', 'client/alchemy/AlchemyScreen',
    'item/TribulationPillItem',
))
HERBS = ('spirit_leaf', 'dew_blossom', 'sunroot', 'blood_berry', 'cloud_fungus', 'calm_lotus')
ORCHARD = json.loads((ROOT / DATA / 'orchard/rules.json').read_text())['tiers']
FRUITS = tuple(tier[key].removeprefix('yuanxian:') for tier in ORCHARD for key in ('low_item', 'high_item'))
BASE_KINDS = ('huiling', 'yangyuan', 'ningshen')
EXTRA_HERBS = {2: 'red_furnace_vine', 3: 'star_dew_grass'}
KINDS = (*BASE_KINDS, *(f'{kind}_{tier}' for tier in EXTRA_HERBS for kind in BASE_KINDS))
EXPEDITION = {m['pill_id']:m for m in json.loads((ROOT/'tools/wilderness_roster/catalogue.json').read_text())['mobs']}
FOUNDATION = ('zhuji_low','zhuji_middle','zhuji_high','buji_middle','buji_high')
NASCENT = ('ningying', 'xuying')
TRIBULATION = ('ningjin', 'huashen')
STAGE = ('stage_qi', 'stage_foundation', 'stage_golden', 'stage_nascent', 'stage_spirit')
BENCH_FORMULAS = (*BASE_KINDS, 'stage_qi')
REMOVED_RECIPES = (*HERBS, *FRUITS, 'ningyuan_sapling', *(f'formula_{kind}' for kind in
    (*KINDS, *FOUNDATION, *NASCENT, *TRIBULATION, *STAGE, *EXPEDITION) if kind not in BENCH_FORMULAS))
NEW_ITEMS = (*FRUITS,'pill_zhuji','pill_buji', *(f'formula_{k}' for k in FOUNDATION),
             *(f'{prefix}_{k}' for k in (*NASCENT, *TRIBULATION, *STAGE) for prefix in ('formula', 'pill')), 'five_color_golden_lotus')
ITEMS = ('alchemy_furnace', *HERBS, *(f'formula_{k}' for k in KINDS), *(f'pill_{k}' for k in KINDS))
ITEMS += NEW_ITEMS
PLANTS = ('fern', 'blue_orchid', 'carrot', 'sweet_berries', 'brown_mushroom', 'lily_pad')
FUEL = '#c:spirit_stones/low_grade'
BASIC_HERBS = {kind: tuple(pair) for kind, pair in zip(BASE_KINDS, zip(HERBS[::2], HERBS[1::2]))}
BASIC_HERBS.update({f'{kind}_{tier}': (*BASIC_HERBS[kind], herb)
                    for tier, herb in EXTRA_HERBS.items() for kind in BASE_KINDS})
JAR_CLASSES = tuple(f'com/example/yuanxian/{name}.class' for name in (
    'alchemy/LearnedFormulas', 'alchemy/AlchemyKnowledge', 'alchemy/AlchemyAutofill',
    'alchemy/AlchemyRules', 'alchemy/BrewingProgress', 'alchemy/AlchemyMenu', 'alchemy/AlchemyMenus',
    'block/AlchemyFurnaceBlock', 'block/entity/AlchemyFurnaceBlockEntity', 'client/alchemy/AlchemyScreen',
    'item/AlchemyPillItem', 'item/FormulaItem', 'alchemy/MedicineEffects', 'alchemy/MedicineState',
    'alchemy/MedicineRuntime', 'alchemy/AlchemyBatch', 'alchemy/PillQuality', 'item/ModDataComponents',
    'alchemy/FoundationRules','item/FoundationPillItem','item/NingyuanFruitItem','item/TribulationPillItem',
    'alchemy/AlchemyOutputs','cultivation/crafting/CraftingQualityRules',
    'cultivation/meditation/StageBreakthroughPillItem',
))


def load_json(raw: bytes):
    def unique(pairs):
        result = {}
        for key, value in pairs:
            if key in result:
                raise ValueError(f'duplicate JSON key {key!r}')
            result[key] = value
        return result
    def invalid(value):
        raise ValueError(f'nonfinite JSON number {value}')
    return json.loads(raw, object_pairs_hook=unique, parse_constant=invalid)


def check_rules(data, quality_rules=None) -> list[str]:
    """Check the authored schema without depending on runtime implementation text."""
    errors = []
    def error(code, detail):
        errors.append(f'{code}: {detail}')
    def keys(obj, expected, where):
        if not isinstance(obj, dict) or set(obj) != set(expected):
            error('ALCHEMY_SCHEMA', f'{where}: expected keys {sorted(expected)}')
            return False
        return True
    def number(obj, key, low, high, where, integer=False, exclusive=False):
        value = obj.get(key)
        valid = type(value) is int if integer else type(value) in (int, float)
        try:
            valid = valid and math.isfinite(value) and (low < value if exclusive else low <= value) and value <= high
        except OverflowError:
            valid = False
        if not valid:
            error('ALCHEMY_BOUNDS', f'{where}.{key}: invalid number {value!r}')
    if not keys(data, ('version', 'use_ticks', 'cooldown_ticks', 'recipes', 'effects', 'quality'), 'rules'):
        return errors
    if type(data['version']) is not int or data['version'] != 4:
        error('ALCHEMY_VERSION', 'rules version must be integer 4')
    quality_rules = quality_rules if quality_rules is not None else crafting_quality.load()
    number(data, 'use_ticks', 1, 72000, 'rules', True)
    number(data, 'cooldown_ticks', 1, 1200000, 'rules', True)
    quality = data['quality']
    if keys(quality, ('strength_multipliers',), 'quality'):
        multipliers = quality['strength_multipliers']
        valid = isinstance(multipliers, list) and len(multipliers) == 4
        if valid:
            try:
                valid = (all(type(value) in (int, float) and math.isfinite(value) and 1 <= value <= 16
                             for value in multipliers)
                         and multipliers[0] == 1
                         and all(a < b for a, b in zip(multipliers, multipliers[1:])))
            except OverflowError:
                valid = False
        if not valid:
            error('ALCHEMY_QUALITY_MULTIPLIERS', 'four finite strength multipliers must start at 1 and strictly increase up to 16')
    recipes = data['recipes']
    required = set((*KINDS, *FOUNDATION, *NASCENT, *TRIBULATION, *STAGE))
    if not isinstance(recipes, list) or not len(required) <= len(recipes) <= len(required) + len(EXPEDITION):
        error('ALCHEMY_RECIPES', 'base, breakthrough and repair brewing recipes required')
        recipes = recipes if isinstance(recipes, list) else []
    seen = set()
    for index, recipe in enumerate(recipes):
        where = f'recipes[{index}]'
        foundation = isinstance(recipe,dict) and recipe.get('id') in FOUNDATION
        realm_pill = isinstance(recipe,dict) and recipe.get('id') in (*NASCENT, *TRIBULATION, *STAGE)
        three_herbs = foundation or realm_pill
        expedition = isinstance(recipe,dict) and recipe.get('id') in EXPEDITION
        extra = ('ingredient_counts','minimum_aptitude','scroll_quality','quality_offset') if three_herbs else ('minimum_aptitude',) if expedition else ()
        if isinstance(recipe, dict) and recipe.get('id') in ('zhuji_low', 'zhuji_middle'):
            extra += ('quality_cap',)
        if isinstance(recipe, dict) and recipe.get('id') in STAGE:
            extra += ('stage_breakthrough',)
            if recipe.get('stage_breakthrough') is not True:
                error('ALCHEMY_REFERENCE', f'{where}: must declare stage_breakthrough')
        if not keys(recipe, ('id', 'formula', 'ingredients', 'fuel_count', 'duration_ticks', 'output', 'output_count', 'quality_tier', 'difficulty', 'minimum_furnace', *extra), where):
            continue
        kind = recipe['id']
        if not isinstance(kind, str) or (kind not in required and kind not in EXPEDITION) or kind in seen:
            error('ALCHEMY_REFERENCE', f'{where}: duplicate or unknown recipe id')
            continue
        seen.add(kind)
        if recipe['minimum_furnace'] not in ('single', 'bronze', 'return_flame', 'condensing'):
            error('ALCHEMY_REFERENCE', f'{where}: unknown minimum furnace')
        if three_herbs:
            number(recipe, 'quality_offset', -100, 100, where, True)
        if 'quality_cap' in recipe:
            number(recipe, 'quality_cap', 1, 4, where, True)
        ingredients = recipe['ingredients']
        if not isinstance(ingredients, list) or any(not isinstance(i, str) for i in ingredients):
            error('ALCHEMY_REFERENCE',f'{where}: unexpected ingredients')
        elif foundation or kind in NASCENT:
            tree = ORCHARD[0] if foundation else ORCHARD[2]
            fruit = tree['high_item' if kind.endswith('_high') or kind == 'ningying' else 'low_item']
            herb = 'yuanxian:spirit_leaf' if foundation else 'yuanxian:star_dew_grass'
            if len(ingredients) != 3 or set(ingredients) != {fruit, herb, 'yuanxian:calm_lotus'}:
                error('ALCHEMY_REFERENCE', f'{where}: unexpected fruit or herbs')
        elif kind in (*TRIBULATION, *STAGE):
            allowed_herbs = {f'yuanxian:{herb}' for herb in (*HERBS, *FRUITS, *EXTRA_HERBS.values())}
            if kind == 'stage_foundation':
                allowed_herbs.add('yuanxian:frost_plume')
            if len(ingredients) != 3 or len(set(ingredients)) != 3 or not set(ingredients) <= allowed_herbs:
                error('ALCHEMY_REFERENCE', f'{where}: expected three distinct herbs')
        elif kind in BASIC_HERBS and len(BASIC_HERBS[kind]) == 3:
            if ingredients != [f'yuanxian:{herb}' for herb in BASIC_HERBS[kind]]:
                error('ALCHEMY_REFERENCE', f'{where}: expected base ingredients followed by the otherworld herb')
        else:
            expected_herbs = ({'yuanxian:'+EXPEDITION[kind]['material_id'], *EXPEDITION[kind]['alchemy_herbs']}
                              if expedition else {f'yuanxian:{h}' for h in BASIC_HERBS[kind]})
            if len(ingredients) != len(expected_herbs) or set(ingredients) != expected_herbs:
                error('ALCHEMY_REFERENCE', f'{where}: unexpected ingredients')
        output_kind=kind.split('_')[0] if foundation else kind
        if recipe['formula']!=f'yuanxian:formula_{kind}' or recipe['output']!=f'yuanxian:pill_{output_kind}':
            error('ALCHEMY_REFERENCE',f'{where}: formula/pill identity mismatch')
        if three_herbs or expedition:
            number(recipe,'minimum_aptitude',0,crafting_quality.MAX_SCORE,where,True)
        try:
            crafting_quality.tier(quality_rules,recipe['quality_tier'])
        except ValueError:
            error('ALCHEMY_REFERENCE',f'{where}: unknown quality tier')
        number(recipe,'difficulty',0,quality_rules['maximum_difficulty'],where,True)
        if three_herbs:
            number(recipe,'scroll_quality',0,4,where,True)
            counts=recipe['ingredient_counts']
            if not isinstance(counts,list) or len(counts)!=3 or any(type(n)is not int or not 1<=n<=64 for n in counts):error('ALCHEMY_BOUNDS',f'{where}: invalid ingredient counts')
        number(recipe, 'fuel_count', 1, 64, where, True)
        # ContainerData uses a signed short for current/total progress.
        number(recipe, 'duration_ticks', 1, 32767, where, True)
        number(recipe, 'output_count', 1, 16, where, True)
    if not required <= seen or not seen <= required | set(EXPEDITION):
        error('ALCHEMY_RECIPES', 'recipe identities must cover required medicines once')
    effects = data['effects']
    if not keys(effects, BASE_KINDS, 'effects'):
        return errors
    for kind in BASE_KINDS:
        effect = effects[kind]
        timing = ('duration_ticks', 'interval_ticks') if kind == 'yangyuan' else ()
        if not keys(effect, ('amounts', *timing), f'effects.{kind}'):
            continue
        for key in timing:
            number(effect, key, 1, 1200000, f'effects.{kind}', True)
        if timing and all(type(effect[key]) is int and effect[key] > 0 for key in timing):
            if effect['duration_ticks'] % effect['interval_ticks'] != 0:
                error('ALCHEMY_BOUNDS', 'yangyuan duration must contain whole healing intervals')
        amounts = effect['amounts']
        if not isinstance(amounts, list) or len(amounts) != 3 or any(
                not isinstance(tier, list) or len(tier) != 4 for tier in amounts):
            error('ALCHEMY_SCHEMA', f'{kind}: expected three tiers with four quality amounts each')
            continue
        before = len(errors)
        for tier in amounts:
            for amount in tier:
                number({'amount': amount}, 'amount', 0, 1000000, f'effects.{kind}', kind == 'huiling', True)
        if before == len(errors):
            for axis in (*amounts, *zip(*amounts)):
                if any(a >= b for a, b in zip(axis, axis[1:])):
                    error('ALCHEMY_BOUNDS', f'{kind}: amounts must increase with quality and tier')
                    break
    return errors


def _java_code(source: str) -> str:
    """Ignore comments and literals when checking code-level authority boundaries."""
    tokens = re.compile(r'"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|//[^\n]*|/\*[\s\S]*?\*/')
    return tokens.sub(' ', source)


def check_sources(sources: dict[Path, str]) -> list[str]:
    """Guard side and transport boundaries; runtime tests prove batch transactions."""
    errors = []
    for relative, raw in sources.items():
        source = _java_code(raw)
        if 'client' not in relative.parts and re.search(r'\bimport\s+(?:static\s+)?(?:net\.minecraft|net\.neoforged\.neoforge)\.client\.', source):
            errors.append(f'ALCHEMY_SIDE: {relative}: common alchemy code imports client types')
        # BakedModel requires a RandomSource argument even when it is only
        # forwarded. Reject RNG creation/draws, not an API parameter's type.
        random_variables = re.findall(r'\bRandomSource\s+(\w+)', source)
        draws_random = any(re.search(r'\b' + re.escape(name) + r'\s*\.\s*next\w*\s*\(', source)
                           for name in random_variables)
        if 'client' in relative.parts and (draws_random or re.search(
                r'\brollQuality\s*\(|\bPillQuality\s*\.\s*apply\s*\(|\bMath\s*\.\s*random\s*\(|'
                r'\bnew\s+(?:java\.util\.)?(?:Random|SplittableRandom)\s*\(|\bRandomSource\s*\.\s*(?:create\w*)\s*\(|\bgetRandom\s*\(', source)):
            errors.append(f'ALCHEMY_CLIENT_AUTHORITY: {relative}: the client cannot choose or assign pill quality')
        if re.search(r'\bimplements\s+[^\{;]*\bCustomPacketPayload\b', source):
            errors.append(f'ALCHEMY_PAYLOAD: {relative}: alchemy uses vanilla menu start intent and synchronization')
        for match in re.finditer(r'\bnew\s+ContainerData\s*\(\s*\)\s*\{', source):
            start, depth, end = match.end(), 1, match.end()
            while end < len(source) and depth:
                depth += (source[end] == '{') - (source[end] == '}')
                end += 1
            if re.search(r'\.\s*(?:quality|rollQuality)\s*\(|\bPillQuality\b', source[start:end]):
                errors.append(f'ALCHEMY_HIDDEN_QUALITY: {relative}: menu data exposes the hidden batch outcome')
    return errors


def validate(root: Path = ROOT, jar: Path | None = None) -> dict:
    root = Path(root)
    errors = []
    checked = set()
    def error(code, detail):
        errors.append(f'{code}: {detail}')
    def read(relative):
        checked.add(relative)
        try:
            value = load_json((root / relative).read_bytes())
            if not isinstance(value, dict):
                raise ValueError('expected a JSON object')
            return value
        except (OSError, ValueError) as exc:
            error('ALCHEMY_RESOURCE', f'{relative}: {exc}')
            return {}
    rules = read(RULES)
    try:
        quality_rules = crafting_quality.parse(read(crafting_quality.RESOURCE))
    except ValueError as exc:
        error('CRAFTING_QUALITY_SCHEMA', str(exc))
        quality_rules = crafting_quality.load()
    read(DATA / 'alchemy/foundation.json')
    errors.extend(check_rules(rules,quality_rules))
    sources = {}
    source_paths = set(SOURCE_FILES)
    for directory in ('alchemy', 'client/alchemy'):
        source_paths.update(path.relative_to(root) for path in (root / JAVA / directory).rglob('*.java'))
    for relative in sorted(source_paths):
        try:
            sources[relative] = (root / relative).read_text(encoding='utf-8')
        except (OSError, UnicodeError) as exc:
            error('ALCHEMY_SOURCE', f'{relative}: {exc}')
    errors.extend(check_sources(sources))
    icons = []
    for item in ITEMS:
        model = read(ASSETS / f'models/item/{item}.json')
        if item == 'alchemy_furnace':
            if model.get('parent') != 'yuanxian:block/alchemy_furnace':
                error('ALCHEMY_ITEM_MODEL', 'furnace item must use its placed 3D model')
            continue
        texture = f'yuanxian:item/{item}'
        if model.get('parent') != 'minecraft:item/generated' or model.get('textures') != {'layer0': texture}:
            error('ALCHEMY_ITEM_MODEL', f'{item}: requires its dedicated generated item texture')
        path = ASSETS / f'textures/item/{item}.png'
        checked.add(path)
        try:
            raw = (root / path).read_bytes()
            if raw[:8] != b'\x89PNG\r\n\x1a\n' or len(raw) < 33:
                raise ValueError('not a PNG')
            width, height = struct.unpack('>II', raw[16:24])
            if not 16 <= width <= 256 or width != height:
                raise ValueError('expected square item texture, 16..256 pixels')
            icons.append(hashlib.sha256(raw).digest())
        except (OSError, ValueError) as exc:
            error('ALCHEMY_TEXTURE', f'{path}: {exc}')
    if len(set(icons)) != len(ITEMS)-1:
        error('ALCHEMY_TEXTURE_DISTINCT', 'all herb, fruit, formula and pill icons must be distinct')
    for suffix in ('', '_lit'):
        model = read(ASSETS / f'models/block/alchemy_furnace{suffix}.json')
        elements = model.get('elements')
        textures = model.get('textures', {})
        if not isinstance(elements, list) or len(elements) < 8 or model.get('parent'):
            error('ALCHEMY_FURNACE_MODEL', f'{suffix or "unlit"}: requires explicit body, legs, lid and handle geometry')
            continue
        if not isinstance(textures, dict) or not textures:
            error('ALCHEMY_TEXTURE', 'furnace model requires texture mappings')
            textures = {}
        for texture in textures.values():
            if not isinstance(texture, str) or not texture.startswith('yuanxian:block/alchemy_furnace'):
                error('ALCHEMY_TEXTURE', f'invalid dedicated furnace texture {texture!r}')
            else:
                path = ASSETS / 'textures' / (texture.split(':')[1] + '.png')
                checked.add(path)
                try:
                    if not (root / path).read_bytes().startswith(b'\x89PNG\r\n\x1a\n'):
                        raise ValueError('not a PNG')
                except (OSError, ValueError) as exc:
                    error('ALCHEMY_TEXTURE', f'{path}: {exc}')
        geometry = set()
        for element in elements:
            try:
                start, end = element['from'], element['to']
                if (len(start) != 3 or len(end) != 3 or any(type(x) not in (int, float) or not math.isfinite(x) for x in [*start, *end])
                        or any(not 0 <= a < b <= 16 for a, b in zip(start, end))):
                    raise ValueError('invalid bounds or coordinates outside block')
                geometry.add((*start, *end))
                faces = element['faces']
                if not isinstance(faces, dict) or not faces:
                    raise ValueError('no visible faces')
                for face in faces.values():
                    ref = face.get('texture', '')
                    if not isinstance(ref, str) or not ref.startswith('#') or ref[1:] not in textures:
                        raise ValueError('unresolved face texture')
            except (TypeError, KeyError, ValueError, OverflowError, AttributeError) as exc:
                error('ALCHEMY_FURNACE_MODEL', f'{suffix}: {exc}')
        if len(geometry) < 8 or (0, 0, 0, 16, 16, 16) in geometry:
            error('ALCHEMY_FURNACE_MODEL', 'furnace must have distinct modeled parts without a full cube')
    states = read(ASSETS / 'blockstates/alchemy_furnace.json')
    variants = states.get('variants', {})
    expected = {f'facing={d},lit={lit}': {'model': f'yuanxian:block/alchemy_furnace{"_lit" if lit == "true" else ""}', 'y': rotation}
                for d, rotation in (('north', 0), ('east', 90), ('south', 180), ('west', 270)) for lit in ('false', 'true')}
    if variants != expected or 'multipart' in states:
        error('ALCHEMY_BLOCKSTATE', 'all eight facing/lit variants must select matching geometry and rotation')
    for language in ('en_us', 'zh_cn'):
        lang = read(ASSETS / f'lang/{language}.json')
        for item in ITEMS:
            if language=='en_us' and item in NEW_ITEMS:continue
            key = f'{"block" if item == "alchemy_furnace" else "item"}.yuanxian.{item}'
            if not isinstance(lang.get(key), str) or not lang[key].strip():
                error('ALCHEMY_LANG', f'{language}: missing {key}')
        if language == 'zh_cn':
            for recipe in rules.get('recipes', []):
                formula=recipe.get('formula','').split(':')[-1]
                name=lang.get(f'item.yuanxian.{formula}','')
                if not name.endswith(f"（难度{recipe.get('difficulty')}）"):
                    error('ALCHEMY_DIFFICULTY_NAME',f'{formula}: name must show its configured difficulty')
    commerce = read(DATA / 'world_sim/commerce_rules.json')
    for item in REMOVED_RECIPES:
        if (root / DATA / f'recipe/{item}.json').exists():
            error('ALCHEMY_ACQUISITION', f'{item}: removed acquisition recipe is still present')
    for herb in HERBS:
        offers = [o for o in commerce.get('offers', []) if o.get('kind') == 'buy' and o.get('item') == f'yuanxian:{herb}']
        target = commerce.get('herb_restock', {}).get('stock', {}).get(f'yuanxian:{herb}', 0)
        if len(offers) != 1 or offers[0].get('role') != 'herbalist' or offers[0].get('quantity') != 1 or type(target) is not int or target <= 0:
            error('ALCHEMY_ACQUISITION', f'{herb}: missing finite shop supply and recurring restock')
    brewing_herbs = {recipe['formula']: recipe['ingredients'] for recipe in rules.get('recipes', [])
                     if isinstance(recipe, dict) and isinstance(recipe.get('formula'), str)
                     and isinstance(recipe.get('ingredients'), list)
                     and all(isinstance(i, str) for i in recipe['ingredients'])}
    for item in ('alchemy_furnace', *(f'formula_{k}' for k in BENCH_FORMULAS)):
        recipe = read(DATA / f'recipe/{item}.json')
        result = recipe.get('result', {})
        if result != {'id': f'yuanxian:{item}', 'count': 1}:
            error('ALCHEMY_ACQUISITION', f'{item}: survival recipe must yield exactly one expected item')
        if item == 'alchemy_furnace':
            if recipe.get('type') != 'minecraft:crafting_shaped':
                error('ALCHEMY_ACQUISITION', 'furnace requires shaped copper, iron and furnace recipe')
            pattern, key = recipe.get('pattern', []), recipe.get('key', {})
            if (not isinstance(pattern, list) or not 1 <= len(pattern) <= 3
                    or not all(isinstance(row, str) and 1 <= len(row) <= 3 for row in pattern)
                    or len({len(row) for row in pattern}) != 1 or not isinstance(key, dict)
                    or set(key) != {char for row in pattern for char in row if char != ' '}):
                error('ALCHEMY_ACQUISITION', 'malformed furnace crafting recipe')
                continue
            ingredients = [key.get(char) for row in pattern for char in row if char != ' ']
            required = {'minecraft:copper_ingot', 'minecraft:iron_ingot', 'minecraft:furnace'}
        else:
            if recipe.get('type') != 'minecraft:crafting_shapeless':
                error('ALCHEMY_ACQUISITION', f'{item}: expected shapeless recipe')
            ingredients = recipe.get('ingredients', [])
            required = {FUEL, 'minecraft:paper', *brewing_herbs.get(f'yuanxian:{item}', [])}
        actual = {i['item'] if set(i) == {'item'} and isinstance(i['item'], str) else
                  '#' + i['tag'] if set(i) == {'tag'} and isinstance(i['tag'], str) else None
                  for i in ingredients if isinstance(i, dict)} if isinstance(ingredients, list) else set()
        if actual != required or (item != 'alchemy_furnace' and (not isinstance(ingredients, list) or len(ingredients) != len(required))):
            error('ALCHEMY_ACQUISITION', f'{item}: wrong or duplicate survival ingredients')
    loot = read(DATA / 'loot_table/blocks/alchemy_furnace.json')
    pools = loot.get('pools', [])
    if (loot.get('type') != 'minecraft:block' or not isinstance(pools, list) or len(pools) != 1
            or not isinstance(pools[0], dict) or pools[0].get('rolls') != 1 or pools[0].get('bonus_rolls', 0) != 0
            or pools[0].get('entries') != [{'type': 'minecraft:item', 'name': 'yuanxian:alchemy_furnace'}]
            or pools[0].get('conditions', []) not in ([], [{'condition': 'minecraft:survives_explosion'}])
            or pools[0].get('functions') or loot.get('functions')):
        error('ALCHEMY_LOOT', 'furnace block must drop exactly one furnace item without count modifiers')
    tag = read(RESOURCES / 'data/minecraft/tags/block/mineable/pickaxe.json')
    values = tag.get('values', [])
    if (not isinstance(values, list) or values.count('yuanxian:alchemy_furnace') != 1
            or tag.get('replace', False) is not False):
        error('ALCHEMY_TAG', 'pickaxe tag must include furnace exactly once')
    if jar is not None:
        try:
            with zipfile.ZipFile(jar) as archive:
                logical = DirectoryResources(zipfile.Path(archive))
                physical = set(archive.namelist())
                for item in REMOVED_RECIPES:
                    name=f'data/yuanxian/recipe/{item}.json'
                    if name in physical or name in logical.entries:
                        error('ALCHEMY_JAR', f'{name}: removed acquisition recipe packaged')
                for name in JAR_CLASSES:
                    if name not in physical:
                        error('ALCHEMY_JAR', f'{name}: missing runtime class')
                for relative in sorted(checked):
                    name = relative.relative_to(RESOURCES).as_posix()
                    try:
                        if logical.read(name) != (root / relative).read_bytes():
                            error('ALCHEMY_JAR', f'{name}: stale packaged resource')
                    except (AssertionError, IndexError, KeyError, OSError, ValueError) as exc:
                        error('ALCHEMY_JAR', f'{name}: {exc}')
        except (KeyError, OSError, ValueError, zipfile.BadZipFile) as exc:
            error('ALCHEMY_JAR', str(exc))
    return {'errors': errors, 'checked_resources': sorted(str(p) for p in checked),
            'checked_sources': sorted(str(p) for p in source_paths)}


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=ROOT)
    parser.add_argument('--jar', type=Path)
    args = parser.parse_args(argv)
    report = validate(args.root, args.jar)
    for error in report['errors']:
        print(error)
    if not report['errors']:
        print(f'Alchemy foundation: PASS ({len(report["checked_resources"])} resources)')
    return int(bool(report['errors']))


if __name__ == '__main__':
    raise SystemExit(main())
