"""Read the authored review multipliers and calculate their per-cast ceilings."""
from decimal import Decimal
import re


DAMAGE_ROLES = ("单体", "主击带余波", "群攻")
NON_ATTACK_MODES = {"mark", "guard", "heal"}


def multiplier(raw):
    if not re.fullmatch(r"(?:\d+(?:\.\d{1,2})?|\.\d{1,2})", raw):
        raise ValueError(f"无效攻击倍率 {raw!r}")
    value = Decimal(raw)
    if not 0 < value <= 6:
        raise ValueError(f"攻击倍率超出 0–6X {raw!r}")
    return int(value * 100)


def seconds(raw):
    if not re.fullmatch(r"(?:\d+(?:\.\d{1,2})?|\.\d{1,2})", raw):
        raise ValueError(f"无效时间 {raw!r}")
    return float(raw)


def parse_step(raw, target_cap):
    timing, label, targets, rates, *notes = raw.split(maxsplit=4)
    times_text, _, limit_text = timing.partition("@")
    times = [] if times_text == "?" else list(map(seconds, times_text.split(",")))
    count = len(times) or 1
    limit = int(limit_text) if limit_text else count
    targets = int(targets)
    rate, *variant = rates.split(":")
    base = multiplier(rate)
    note = notes[0] if notes else ""
    if not 1 <= targets <= target_cap or not 1 <= limit <= count or times != sorted(set(times)):
        raise ValueError(f"无效段数、时间或段目标 {raw}")
    step = dict(label=label, times=times, count=count, perEnemy=limit, targets=targets, base=base, note=note)
    if variant:
        peak, peak_targets = variant
        peak, peak_targets = multiplier(peak), int(peak_targets)
        if not base < peak or not 1 <= peak_targets <= targets or not note:
            raise ValueError(f"另档倍率需要较高倍率、人数和触发条件 {raw}")
        step.update(peak=peak, peakTargets=peak_targets)
    if not times and not note:
        raise ValueError(f"需说明何时触发 {raw}")
    return step


def parse_dot(raw, rules):
    name, condition = raw.split(maxsplit=1)
    if name != "灼痕":
        raise ValueError(f"未知持续伤害 {name}")
    interval = rules["dot_interval_ticks"]
    ticks = rules["dot_lifetime_ticks"] // interval
    m = multiplier(str(rules["dot_multiplier"]))
    return dict(name=name, multiplier=m, ticks=ticks, interval=interval / 20, total=m * ticks, note=condition)


def ceilings(steps, targets, per_enemy):
    single_values = []
    ordinary_values = []
    crowd_slots = []
    for step in steps:
        base = step["base"]
        peak = step.get("peak", base)
        high_targets = step.get("peakTargets", step["targets"])
        one_wave = [peak] * high_targets + [base] * (step["targets"] - high_targets)
        slots = sorted(one_wave * step["count"], reverse=True)
        crowd_slots.extend(slots[:targets * step["perEnemy"]])
        single_values.extend([peak] * step["perEnemy"])
        ordinary_values.extend([base] * step["perEnemy"])
    single = sum(sorted(single_values, reverse=True)[:per_enemy])
    ordinary = sum(sorted(ordinary_values, reverse=True)[:per_enemy])
    crowd = sum(sorted(crowd_slots, reverse=True)[:targets * per_enemy])
    return single, ordinary, crowd


def load_damage(path, elemental_rules):
    result = {}
    for n, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        try:
            art_id, role, targets, per_enemy, sequence, *status = line.split("|")
            targets, per_enemy = int(targets), int(per_enemy)
            if art_id in result or role not in DAMAGE_ROLES:
                raise ValueError(f"招式重复或定位无效 {art_id}")
            if not 1 <= targets <= 12 or (role == "单体") != (targets == 1):
                raise ValueError(f"整招人数与定位不相符 {art_id}")
            steps = [parse_step(raw, targets) for raw in sequence.split(";")]
            if not 1 <= per_enemy <= sum(s["perEnemy"] for s in steps):
                raise ValueError(f"每敌段数大于招式能给该敌结算的次数 {art_id}")
            if targets > sum(s["targets"] * s["count"] for s in steps):
                raise ValueError(f"各段目标数不足以覆盖整招人数 {art_id}")
            single, ordinary, crowd = ceilings(steps, targets, per_enemy)
            profile = dict(role=role, targets=targets, perEnemy=per_enemy,
                           count=sum(s["count"] for s in steps), steps=steps,
                           single=single, ordinary=ordinary, crowd=crowd)
            if status:
                dot, = status
                profile["dot"] = parse_dot(dot, elemental_rules)
            result[art_id] = profile
        except (ValueError, ArithmeticError) as e:
            raise ValueError(f"{path.name}:{n} {e}") from e
    return result


def check_damage_timing(art_id, profile, events):
    for step in profile["steps"]:
        for t in step["times"]:
            if not any(e["mode"] not in NON_ATTACK_MODES and e["t"] <= t <= e["t"] + e["d"] + 1e-9 for e in events):
                raise ValueError(f"{art_id} 的伤害时刻 {t:g} 秒找不到对应的攻击演出")
