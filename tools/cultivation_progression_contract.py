"""Read-only release contract for the shipped player progression graph.

Realm JSON owns tuning. This helper owns stage identity, adjacency, the release boundary and
retained first-four regression anchors; it never synthesizes runtime progression rules.
"""
from __future__ import annotations

import json
import re
from pathlib import Path
from typing import Any

REALMS = Path('src/main/resources/data/yuanxian/yuanxian/realm')
STATS = Path('src/main/resources/data/yuanxian/stats/rules.json')
SIM_REALMS = Path('src/main/resources/data/yuanxian/world_sim/realms.json')
MAX_INT = 2 ** 31 - 1
REALM_LIFESPANS = {'yuanxian:mortal': 80, 'yuanxian:qi_refining': 120,
                   'yuanxian:foundation_establishment': 240, 'yuanxian:golden_core': 500,
                   'yuanxian:nascent_soul': 1000, 'yuanxian:spirit_transformation': 2000}
REALM_STAGE_IDS = {
    'yuanxian:mortal': ('yuanxian:mortal_unawakened', 'yuanxian:mortal_qi_sensed'),
    'yuanxian:qi_refining': tuple(f'yuanxian:qi_refining_{i}' for i in range(1, 10)),
    'yuanxian:foundation_establishment': ('yuanxian:foundation_early', 'yuanxian:foundation_middle', 'yuanxian:foundation_late'),
    'yuanxian:golden_core': ('yuanxian:golden_early', 'yuanxian:golden_middle', 'yuanxian:golden_late'),
    'yuanxian:nascent_soul': ('yuanxian:nascent_early', 'yuanxian:nascent_middle', 'yuanxian:nascent_late'),
    'yuanxian:spirit_transformation': ('yuanxian:spirit_early', 'yuanxian:spirit_middle', 'yuanxian:spirit_late'),
}
STAGE_OWNERS = {stage: realm for realm, stages in REALM_STAGE_IDS.items() for stage in stages}
UNAWAKENED = 'yuanxian:mortal_unawakened'
PLAYABLE_CHAIN = tuple(stage for stage in STAGE_OWNERS if stage != UNAWAKENED)
TERMINAL = PLAYABLE_CHAIN[-1]
TARGETS = dict(zip(PLAYABLE_CHAIN, PLAYABLE_CHAIN[1:]))
BOTTLENECKS = frozenset({'yuanxian:qi_refining_3', 'yuanxian:qi_refining_6',
                         'yuanxian:qi_refining_9', 'yuanxian:foundation_late', 'yuanxian:nascent_late'})
STAGE_PILLS = {
    **{stage: 'yuanxian:pill_stage_qi' for stage in ('yuanxian:qi_refining_3', 'yuanxian:qi_refining_6')},
    **{f'yuanxian:{stage}_{phase}': f'yuanxian:pill_stage_{stage}'
       for stage in ('foundation', 'golden', 'nascent', 'spirit') for phase in ('early', 'middle')},
}
# Accepted legacy tuning only. New stage tuning is read from authored realm JSON.
BASELINE_ROWS = (
    ('yuanxian:mortal_qi_sensed', 1000, 1, 'ordinary', 100, 0),
    ('yuanxian:qi_refining_1', 1100, 1, 'ordinary', 100, 0),
    ('yuanxian:qi_refining_2', 1200, 1, 'ordinary', 120, 0),
    ('yuanxian:qi_refining_3', 1300, 1, 'bottleneck', 200, 5),
)
BASELINE_CAPS = {row[0]: row[1] for row in BASELINE_ROWS}
BASELINE_COSTS = {row[0]: row[2] for row in BASELINE_ROWS}
BASELINE_ADVANCEMENTS = {
    stage: {'target_realm': STAGE_OWNERS[TARGETS[stage]], 'target_stage': TARGETS[stage],
            'kind': kind, 'duration_ticks': duration, 'required_stability': cap // 2,
            'stability_cost': cap // 2 - (cap // 2) // 2, 'interruption_stability_loss': loss}
    for stage, cap, _cost, kind, duration, loss in BASELINE_ROWS
}
ADVANCEMENT_FIELDS = frozenset(next(iter(BASELINE_ADVANCEMENTS.values())))


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f'duplicate JSON key {key!r}')
        result[key] = value
    return result


def integer(value: Any, lo: int, hi: int) -> bool:
    return type(value) is int and lo <= value <= hi


def without_foundation_roll(source: str) -> str:
    """筑基丹在受理时单独掷点，普通吐纳和自动晋层仍须确定性结算。"""
    return re.sub(
        r"session\.foundationSuccess\s*=\s*(?:com\.example\.yuanxian\.alchemy\.)?"
        r"FoundationRules\.get\(\)\.succeeds\(pillQuality,\s*player\.getRandom\(\)\.nextInt\(100\)\)",
        "", source, count=1,
    )


def validate_progression(root: Path, *, cross_files: bool = False) -> tuple[list[tuple[Path, str]], set[Path]]:
    """Return actionable errors and inspected paths; shared by the three focused gates."""
    errors: list[tuple[Path, str]] = []
    checked: set[Path] = set()

    def error(path, code, message):
        errors.append((path, f'{code}: {message}'))

    def load(path):
        checked.add(root / path)
        try:
            obj = json.loads((root / path).read_text(encoding='utf-8'), object_pairs_hook=unique_object)
            if not isinstance(obj, dict):
                raise ValueError('expected JSON object')
            return obj
        except (OSError, UnicodeError, ValueError) as exc:
            error(path, 'PROGRESSION_FILE', str(exc))
            return {}

    realm_values: dict[str, dict] = {}
    stage_values: dict[str, tuple[Path, dict]] = {}
    paths = sorted((root / REALMS).glob('*.json'))
    if not paths:
        error(REALMS, 'PROGRESSION_REALM', 'missing realm definitions')
    for absolute in paths:
        path = absolute.relative_to(root)
        realm_id = f'{path.parent.parent.name}:{path.stem}'
        obj = load(path)
        realm_values[realm_id] = obj
        stages = obj.get('stages')
        if not isinstance(stages, list):
            error(path, 'PROGRESSION_STAGE', 'stages must be a list')
            continue
        ids = []
        for index, stage in enumerate(stages):
            if not isinstance(stage, dict) or not isinstance(stage.get('id'), str):
                error(path, 'PROGRESSION_STAGE', 'stage must have a string id')
                continue
            sid = stage['id']
            ids.append(sid)
            if sid in stage_values:
                error(path, 'PROGRESSION_STAGE', f'duplicate stage {sid}')
            stage_values[sid] = (path, stage)
            if STAGE_OWNERS.get(sid) != realm_id:
                error(path, 'PROGRESSION_OWNER', f'{sid} must belong to {STAGE_OWNERS.get(sid)}, not {realm_id}')
            if not integer(stage.get('sort_order'), 0, MAX_INT) or stage['sort_order'] != index:
                error(path, 'PROGRESSION_ORDER', f'{sid} sort_order must equal its zero-based release position {index}')
        if tuple(ids) != REALM_STAGE_IDS.get(realm_id):
            error(path, 'PROGRESSION_STAGE', f'{realm_id} stages must exactly match the complete ordered release ladder')
    if set(realm_values) != set(REALM_STAGE_IDS):
        error(REALMS, 'PROGRESSION_REALM', f'missing={sorted(set(REALM_STAGE_IDS)-set(realm_values))}, unknown={sorted(set(realm_values)-set(REALM_STAGE_IDS))}')
    ordered_realms = tuple(REALM_STAGE_IDS)
    for index, realm_id in enumerate(ordered_realms):
        path = REALMS / (realm_id.split(':')[1] + '.json')
        realm = realm_values.get(realm_id)
        if realm is None:
            continue
        if not integer(realm.get('sort_order'), 0, MAX_INT) or realm['sort_order'] != index:
            error(path, 'PROGRESSION_ORDER', f'{realm_id} must have realm sort_order {index}')
        expected_next = ordered_realms[index + 1] if index + 1 < len(ordered_realms) else None
        if realm.get('next_realm') != expected_next:
            error(path, 'PROGRESSION_NEXT_REALM', f'{realm_id} next_realm must be {expected_next}')
        if not integer(realm.get('maximum_lifespan_years'), 1, MAX_INT) or realm['maximum_lifespan_years'] != REALM_LIFESPANS[realm_id]:
            error(path, 'PROGRESSION_LIFESPAN', f'{realm_id} maximum_lifespan_years must be {REALM_LIFESPANS[realm_id]}')

    edges: dict[str, str] = {}
    sinks = []
    for sid in (UNAWAKENED, *PLAYABLE_CHAIN):
        entry = stage_values.get(sid)
        if entry is None:
            error(REALMS, 'PROGRESSION_STAGE', f'missing required stage {sid}')
            continue
        path, stage = entry
        if 'spiritual_power_cap' in stage:
            error(path, 'PROGRESSION_POWER', f'{sid} spiritual_power_cap belongs only in the shared additive stats table')
        if sid == TERMINAL and not integer(stage.get('consolidation_cap'), 1, MAX_INT):
            error(path, 'PROGRESSION_STABILITY', f'{sid} must allow terminal consolidation for later study')
        if sid != TERMINAL and 'consolidation_cap' in stage:
            error(path, 'PROGRESSION_STABILITY', f'{sid} derives stability from cultivation_cap')
        rule = stage.get('advancement')
        cap = stage.get('cultivation_cap')
        if sid in {UNAWAKENED, TERMINAL}:
            if 'cultivation_cap' in stage or 'advancement' in stage:
                error(path, 'PROGRESSION_TERMINAL', f'{sid} must omit cultivation_cap and advancement')
            if sid == TERMINAL:
                sinks.append(sid)
            continue
        if rule is None:
            sinks.append(sid)
        if not integer(cap, 2, 2 * MAX_INT + 1):
            error(path, 'PROGRESSION_CAP', f'{sid} cultivation_cap must be >=2 with cap/2 in Java integer range')
        cost = stage.get('spirit_stone_cost')
        if not integer(cost, 1, MAX_INT):
            error(path, 'PROGRESSION_COST', f'cultivatable stage {sid} must declare positive spirit_stone_cost within Java integer range')
        if sid in BASELINE_CAPS and cap != BASELINE_CAPS[sid]:
            error(path, 'PROGRESSION_BASELINE', f'{sid} cultivation_cap must be integer {BASELINE_CAPS[sid]}, got {cap!r}')
        if sid in BASELINE_COSTS and cost != BASELINE_COSTS[sid]:
            error(path, 'PROGRESSION_BASELINE', f'stage {sid} spirit_stone_cost must be {BASELINE_COSTS[sid]}, got {cost!r}')
        if not isinstance(rule, dict):
            error(path, 'PROGRESSION_RULE', f'{sid} must declare advancement metadata')
            continue
        expected_pill = STAGE_PILLS.get(sid)
        expected_fields = ADVANCEMENT_FIELDS | ({'breakthrough_pill'} if expected_pill else set())
        if set(rule) != expected_fields:
            error(path, 'PROGRESSION_RULE', f'{sid} advancement fields must be exactly {sorted(expected_fields)}')
        if rule.get('breakthrough_pill') != expected_pill:
            error(path, 'PROGRESSION_PILL', f'{sid} breakthrough_pill must be {expected_pill!r}')
        target = rule.get('target_stage')
        expected_target = TARGETS[sid]
        if (rule.get('target_realm'), target) != (STAGE_OWNERS[expected_target], expected_target):
            error(path, 'PROGRESSION_ADJACENCY', f'{sid} must target immediate next stage {STAGE_OWNERS[expected_target]}/{expected_target}; no skipped or reversed stages')
        if isinstance(target, str):
            edges[sid] = target
        expected_kind = 'bottleneck' if sid in BOTTLENECKS else 'ordinary'
        if rule.get('kind') != expected_kind:
            error(path, 'PROGRESSION_KIND', f'{sid} kind must be {expected_kind}')
        loss = rule.get('interruption_stability_loss')
        penalized = expected_kind == 'bottleneck' and sid != 'yuanxian:nascent_late'
        minimum, maximum = (1, MAX_INT) if penalized else (0, 0)
        if not integer(loss, minimum, maximum):
            error(path, 'PROGRESSION_LOSS', f'{sid} interruption loss must be in [{minimum},{maximum}]')
        for key, lo in (('duration_ticks', 1), ('required_stability', 0), ('stability_cost', 0)):
            if not integer(rule.get(key), lo, MAX_INT):
                error(path, 'PROGRESSION_RULE', f'{sid} {key} must be an integer in [{lo},{MAX_INT}]')
        if integer(cap, 2, 2 * MAX_INT + 1):
            required = cap // 2
            if rule.get('required_stability') != required:
                error(path, 'PROGRESSION_STABILITY', f'{sid} required_stability must equal half of cultivation_cap')
            if rule.get('stability_cost') != required - required // 2:
                error(path, 'PROGRESSION_RETENTION', f'{sid} stability_cost must retain half of required stability')
        if sid in BASELINE_ADVANCEMENTS:
            expected = BASELINE_ADVANCEMENTS[sid]
            timing = {key: value for key, value in rule.items() if key != 'breakthrough_pill'}
            if timing != expected:
                error(path, 'PROGRESSION_BASELINE', f'{sid} advancement must be {expected!r}, got {timing!r}')
    if sinks != [TERMINAL]:
        error(REALMS, 'PROGRESSION_TERMINAL', f'only {TERMINAL} may terminate the playable chain; found {sinks}')
    visited: set[str] = set()
    current = PLAYABLE_CHAIN[0]
    while current in stage_values:
        if current in visited:
            error(REALMS, 'PROGRESSION_CYCLE', f'cycle at {current}')
            break
        visited.add(current)
        if current not in edges:
            break
        current = edges[current]
    if visited != set(PLAYABLE_CHAIN):
        error(REALMS, 'PROGRESSION_REACHABILITY', f'missing={sorted(set(PLAYABLE_CHAIN)-visited)}, unknown={sorted(visited-set(PLAYABLE_CHAIN))}')

    if cross_files:
        stats = load(STATS)
        aliases = stats.get('player_stage_aliases')
        expected = {sid: (rid, i) for rid, ids in REALM_STAGE_IDS.items() for i, sid in enumerate(ids)}
        actual = {}
        if not isinstance(aliases, list):
            error(STATS, 'PROGRESSION_ALIAS', 'player_stage_aliases must be a list')
            aliases = []
        for alias in aliases:
            if not isinstance(alias, dict) or not isinstance(alias.get('id'), str):
                error(STATS, 'PROGRESSION_ALIAS', 'invalid player alias')
                continue
            sid = alias['id']
            if sid in actual:
                error(STATS, 'PROGRESSION_ALIAS', f'duplicate player alias {sid}')
            actual[sid] = (alias.get('realm'), alias.get('stage'))
            if not integer(alias.get('stage'), 0, MAX_INT) or actual[sid] != expected.get(sid):
                error(STATS, 'PROGRESSION_ALIAS', f'{sid} alias must match its exact realm and zero-based stage')
        if set(actual) != set(expected):
            error(STATS, 'PROGRESSION_ALIAS', f'exact stage coverage required; missing={sorted(set(expected)-set(actual))}, unknown={sorted(set(actual)-set(expected))}')
        sim = load(SIM_REALMS)
        sim_rows = sim.get('realms', [])
        sim_by_id = {row['id']: row for row in sim_rows if isinstance(row, dict) and isinstance(row.get('id'), str)} if isinstance(sim_rows, list) else {}
        for rid in ordered_realms[1:]:
            row = sim_by_id.get(rid.split(':')[1])
            if row is None or row.get('lifespan_years') != realm_values.get(rid, {}).get('maximum_lifespan_years'):
                error(SIM_REALMS, 'PROGRESSION_LIFESPAN', f'{rid} lifespan must agree with the ledger')
            if row is None or not isinstance(row.get('stages'), list) or len(row['stages']) != len(REALM_STAGE_IDS[rid]):
                error(SIM_REALMS, 'PROGRESSION_STAGE_MAPPING', f'{rid} player and ledger stage counts must agree')
    return errors, checked
