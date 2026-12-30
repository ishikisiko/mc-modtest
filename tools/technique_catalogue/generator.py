"""Build every technique, school and heritage output from the catalogue source tables.

``plan(root)`` computes the full set of outputs without touching the tree; ``write(root)`` applies it and
``check(root)`` lists every output that differs. Owned outputs:

- ``data/yuanxian/yuanxian/technique/<id>.json`` for every catalogue row (hand-written techniques named
  in ``rules.json`` ``hand_written_techniques`` are never written or removed); any other JSON file in that
  directory is stale and removed. Each file ends with the manual ``study`` block of its grade
  (``rules.json`` ``study_by_grade``). Its ``effects`` are the ``rules.json`` default for the category,
  overridden per effect kind (core/active/movement/body) by the row's optional ``effects`` object; a
  ``movement`` block is validated like the Java ``TechniqueEffects.Movement``.
- ``data/yuanxian/yuanxian/school/<id>.json`` and ``heritage/<id>.json``: the whole directories.
- ``data/yuanxian/world_sim/techniques.json`` and ``heritages.json``.
- In ``assets/yuanxian/lang/{en_us,zh_cn}.json``: the keys ``cultivation.technique.yuanxian.<id>``,
  ``cultivation.school.yuanxian.<id>`` and ``cultivation.heritage.yuanxian.<id>``. Existing keys are
  updated in place, new keys appended as a group at the end, stale ones removed; every other key and the
  file's order stay as they are. Both languages carry the Chinese name.
"""

from __future__ import annotations

import json
import math
import re
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

SOURCE_DIR = Path(__file__).resolve().parent
ROOT = SOURCE_DIR.parents[1]

DATAPACK_REL = Path("src/main/resources/data/yuanxian/yuanxian")
TECHNIQUE_REL = DATAPACK_REL / "technique"
SCHOOL_REL = DATAPACK_REL / "school"
HERITAGE_REL = DATAPACK_REL / "heritage"
REALM_REL = DATAPACK_REL / "realm"
WORLD_SIM_REL = Path("src/main/resources/data/yuanxian/world_sim")
LANG_REL = Path("src/main/resources/assets/yuanxian/lang")
LANGS = ("en_us", "zh_cn")

SCHEMA = 1
CATEGORIES = ("core", "active", "movement", "body")
ELEMENTS = ("metal", "wood", "water", "fire", "earth")
ELEMENTS_OR_NONE = ELEMENTS + ("none",)
SCHOOL_KINDS = ("weapon", "special")
SCHOOL_RUNTIMES = ("flying_sword", "spell", "talisman")
GRADE_RANGE = range(1, 5)
HERITAGE_LENGTH = range(2, 7)
ID = re.compile(r"[a-z0-9_]+")
LANG_SECTIONS = ("technique", "school", "heritage")
STUDY_FIELDS = ("points", "gates", "gate_stability_cost")
CATALOGUE_FIELDS = ("id", "zh", "category", "grade", "element", "school", "previous", "learning", "effects",
                    "manual_materials", "description")
COMBAT_REL = Path("src/main/resources/data/yuanxian/combat")
ACTIVE_FIELDS = ("skill", "qi_cost", "slots")
MOVEMENT_FIELDS = ("dash_distance", "invulnerable_ticks", "qi_cost", "cooldown_ticks")
JAVA_INT_MAX = 2**31 - 1


class CatalogueError(Exception):
    """The source tables (or a file the generator must merge into) are not usable; lists every problem."""

    def __init__(self, problems: list[str]) -> None:
        super().__init__("\n".join(problems))
        self.problems = problems


@dataclass
class Sources:
    rules: dict
    techniques: list[dict]
    schools: list[dict]
    heritages: list[dict]
    aptitudes: dict = field(default_factory=lambda: _read_json(ROOT / "src/main/resources/data/yuanxian/aptitudes/rules.json"))

    @property
    def namespace(self) -> str:
        return self.rules["namespace"]

    def rid(self, path: str) -> str:
        return f"{self.namespace}:{path}"


@dataclass
class Plan:
    files: dict[Path, str] = field(default_factory=dict)  # repo-relative path -> full text
    deletions: list[Path] = field(default_factory=list)   # repo-relative stale outputs


# ---------------------------------------------------------------------------------------------- sources

def _unique_pairs(pairs: list[tuple[str, Any]]) -> dict:
    out: dict = {}
    for key, value in pairs:
        if key in out:
            raise ValueError(f"duplicate key {key!r}")
        out[key] = value
    return out


def _read_json(path: Path) -> Any:
    return json.loads(path.read_text(encoding="utf-8"), object_pairs_hook=_unique_pairs)


def load_sources(source_dir: Path = SOURCE_DIR) -> Sources:
    problems: list[str] = []
    docs: dict[str, Any] = {}
    for name in ("rules.json", "catalogue.json", "schools.json", "heritages.json"):
        try:
            doc = _read_json(source_dir / name)
        except (OSError, ValueError) as exc:
            problems.append(f"{name}: cannot be read ({exc})")
            continue
        if not isinstance(doc, dict) or doc.get("schema") != SCHEMA:
            problems.append(f"{name}: schema must be {SCHEMA}")
            continue
        docs[name] = doc
    if problems:
        raise CatalogueError(problems)
    sources = Sources(
        rules=docs["rules.json"],
        techniques=docs["catalogue.json"].get("techniques") or [],
        schools=docs["schools.json"].get("schools") or [],
        heritages=docs["heritages.json"].get("heritages") or [],
    )
    problems.extend(validate_sources(sources))
    if problems:
        raise CatalogueError(problems)
    return sources


def _check_ids(rows: list[dict], file: str, problems: list[str]) -> dict[str, dict]:
    by_id: dict[str, dict] = {}
    for i, row in enumerate(rows):
        rid = row.get("id") if isinstance(row, dict) else None
        if not isinstance(rid, str) or not ID.fullmatch(rid):
            problems.append(f"{file}: row {i} needs an id of [a-z0-9_]+")
            continue
        if rid in by_id:
            problems.append(f"{file}: duplicate id {rid!r}")
            continue
        if not isinstance(row.get("zh"), str) or not row["zh"]:
            problems.append(f"{file}: {rid}: zh must be a non-empty string")
        by_id[rid] = row
    names = [r.get("zh") for r in by_id.values()]
    for name in sorted({n for n in names if isinstance(n, str) and names.count(n) > 1}):
        problems.append(f"{file}: duplicate name {name!r}")
    return by_id


def validate_sources(s: Sources) -> list[str]:
    problems: list[str] = []
    rules = s.rules
    if not isinstance(rules.get("namespace"), str) or not ID.fullmatch(rules["namespace"]):
        problems.append("rules.json: namespace must be [a-z0-9_]+")
    grades = rules.get("grades")
    if not isinstance(grades, dict) or sorted(grades.values()) != list(GRADE_RANGE):
        problems.append("rules.json: grades must map four sim grades onto 1..4")
    by_grade = (rules.get("requirements") or {}).get("by_grade")
    if not isinstance(by_grade, dict) or sorted(by_grade) != [str(g) for g in GRADE_RANGE]:
        problems.append("rules.json: requirements.by_grade needs exactly the grades 1..4")
    affinity = (rules.get("requirements") or {}).get("element_affinity")
    if not isinstance(affinity, dict) or not isinstance(affinity.get("minimum_grade"), int):
        problems.append("rules.json: requirements.element_affinity needs minimum_grade")
    study = rules.get("study_by_grade")
    if not isinstance(study, dict) or sorted(study) != [str(g) for g in GRADE_RANGE]:
        problems.append("rules.json: study_by_grade needs exactly the grades 1..4")
    else:
        for grade_key, block in sorted(study.items()):
            if not isinstance(block, dict) or set(block) != set(STUDY_FIELDS) \
                    or not all(isinstance(block[k], int) and not isinstance(block[k], bool) for k in STUDY_FIELDS) \
                    or block["points"] <= 0 or block["gates"] < 0 or block["gate_stability_cost"] < 0:
                problems.append(f"rules.json: study_by_grade.{grade_key} needs integer points > 0, gates >= 0 "
                                "and gate_stability_cost >= 0")
    if not isinstance(rules.get("effects"), dict) or any(k not in CATEGORIES for k in rules["effects"]):
        problems.append(f"rules.json: effects keys must be categories {list(CATEGORIES)}")
    else:
        for category, effects in sorted(rules["effects"].items()):
            problems.extend(effects_problems(effects, category, f"rules.json: effects.{category}"))
    hand_written = rules.get("hand_written_techniques")
    if not isinstance(hand_written, list) or not all(isinstance(h, str) for h in hand_written):
        problems.append("rules.json: hand_written_techniques must be a list of ids")
        hand_written = []
    if problems:
        return problems

    schools = _check_ids(s.schools, "schools.json", problems)
    for sid, row in schools.items():
        kind = row.get("kind")
        if kind not in SCHOOL_KINDS:
            problems.append(f"schools.json: {sid}: kind must be one of {list(SCHOOL_KINDS)}")
        if kind == "weapon" and (not isinstance(row.get("weapon_family"), str) or not row["weapon_family"]):
            problems.append(f"schools.json: {sid}: a weapon school needs a weapon_family")
        if kind == "special" and row.get("runtime") not in SCHOOL_RUNTIMES:
            problems.append(f"schools.json: {sid}: a special school needs a runtime in {list(SCHOOL_RUNTIMES)}")
        lean = row.get("element_lean")
        if not isinstance(lean, list) or any(e not in ELEMENTS for e in lean) or len(set(lean)) != len(lean):
            problems.append(f"schools.json: {sid}: element_lean must be a list of distinct elements")

    techniques = _check_ids(s.techniques, "catalogue.json", problems)
    for tid, row in techniques.items():
        where = f"catalogue.json: {tid}"
        if tid in hand_written:
            problems.append(f"{where}: is hand-written (rules.json hand_written_techniques); keep it out of the catalogue")
        if row.get("category") not in CATEGORIES:
            problems.append(f"{where}: category must be one of {list(CATEGORIES)}")
        grade = row.get("grade")
        if not isinstance(grade, int) or isinstance(grade, bool) or grade not in GRADE_RANGE:
            problems.append(f"{where}: grade must be an integer 1..4")
        if row.get("element") not in ELEMENTS_OR_NONE:
            problems.append(f"{where}: element must be one of {list(ELEMENTS_OR_NONE)}")
        if row.get("school") is not None and row.get("school") not in schools:
            problems.append(f"{where}: school {row.get('school')!r} is not in schools.json")
        prev = row.get("previous")
        if prev is not None and (prev not in techniques or prev == tid):
            problems.append(f"{where}: previous {prev!r} is not another catalogue technique")
        unknown = set(row) - set(CATALOGUE_FIELDS)
        if unknown:
            problems.append(f"{where}: unknown fields {sorted(unknown)}")
        if "effects" in row and row.get("category") in CATEGORIES:
            problems.extend(effects_problems(row["effects"], row["category"], f"{where}: effects"))
        if "manual_materials" in row:
            materials = row["manual_materials"]
            if not isinstance(grades, dict) or grade != grades.get("huang"):
                problems.append(f"{where}: 只有黄阶秘籍可以配置合成材料")
            if row["category"] != "movement" or not isinstance(materials, list) or not 1 <= len(materials) <= 7 \
                    or not all(isinstance(v, str) and re.fullmatch(r"#?[a-z0-9_]+:[a-z0-9_/]+", v) for v in materials):
                problems.append(f"{where}: 身法秘籍材料无效")
        if "learning" in row:
            learning = row["learning"]
            if (not isinstance(learning, dict) or "realm" not in learning
                    or learning.keys() - {"realm", "stage", "affinity"}
                    or not isinstance(learning["realm"], str)
                    or re.fullmatch(rf"{s.namespace}:[a-z0-9_]+", learning["realm"]) is None):
                problems.append(f"{where}: learning needs a major realm and may specify a stage or affinity")
            elif "stage" in learning and (not isinstance(learning["stage"], str)
                    or re.fullmatch(rf"{s.namespace}:[a-z0-9_]+", learning["stage"]) is None):
                problems.append(f"{where}: learning.stage needs a namespaced stage id")
            elif "affinity" in learning and (not _is_int(learning["affinity"])
                    or learning["affinity"] < 0 or learning["affinity"] > JAVA_INT_MAX
                    or row["element"] == "none"):
                problems.append(f"{where}: learning.affinity needs an element and a non-negative integer")
    problems.extend(lineage_cycles({t: r.get("previous") for t, r in techniques.items()}, "catalogue.json"))

    heritages = _check_ids(s.heritages, "heritages.json", problems)
    owner: dict[str, str] = {}
    for hid, row in heritages.items():
        where = f"heritages.json: {hid}"
        school = row.get("school")
        if school is not None and school not in schools:
            problems.append(f"{where}: school {school!r} is not in schools.json")
        if not isinstance(row.get("exclusive"), bool):
            problems.append(f"{where}: exclusive must be true or false")
        chain = row.get("techniques")
        if not isinstance(chain, list) or len(chain) not in HERITAGE_LENGTH:
            problems.append(f"{where}: techniques must list 2 to 6 ids")
            continue
        missing = [t for t in chain if t not in techniques]
        if missing:
            problems.append(f"{where}: unknown techniques {missing}")
            continue
        for t in chain:
            if t in owner:
                problems.append(f"{where}: {t} already belongs to heritage {owner[t]}")
            owner[t] = hid
        if len({techniques[t]["element"] for t in chain}) != 1:
            problems.append(f"{where}: techniques do not share one element")
        for t in chain:
            if techniques[t].get("school") != school:
                problems.append(f"{where}: {t} has school {techniques[t].get('school')!r}, the heritage {school!r}")
        expected = [None] + chain[:-1]
        for t, prev in zip(chain, expected):
            if techniques[t].get("previous") != prev:
                problems.append(f"{where}: {t} must have previous {prev!r}, has {techniques[t].get('previous')!r}")
    return problems


def effects_problems(effects: Any, category: str, where: str) -> list[str]:
    """An effects object keyed by effect kind; Java accepts only the kind matching ``category``."""
    if not isinstance(effects, dict):
        return [f"{where} must be an object keyed by effect kind"]
    problems: list[str] = []
    for kind, block in effects.items():
        if kind == "guard" and category == "movement":
            if "movement" in effects or not isinstance(block, dict) or not guard_valid(block):
                problems.append(f"{where}: 护身参数无效，或同一功法同时声明了闪身")
        elif kind not in CATEGORIES:
            problems.append(f"{where}: unknown effect kind {kind!r} (one of {list(CATEGORIES)})")
        elif kind != category:
            problems.append(f"{where}: a {kind} block is only accepted on a {kind} technique, not {category}")
        elif not isinstance(block, dict):
            problems.append(f"{where}.{kind} must be an object")
        elif kind == "core" and "heart" in block:
            problems.extend(heart_problems(block["heart"], f"{where}.core.heart"))
        elif kind == "active":
            problems.extend(active_problems(block, f"{where}.active"))
        elif kind == "movement":
            problems.extend(movement_problems(block, f"{where}.movement"))
    return problems


def guard_valid(block: dict) -> bool:
    fractions = {"reduction", "ranged", "speed"}
    optional = {"cost_scale", "casting", "all_around", "weapon"}
    if not fractions <= block.keys() <= fractions | optional:
        return False
    return (all(type(block[k]) in (float, int) and 0 < block[k] <= 1 for k in fractions | (block.keys() & {"cost_scale"}))
            and all(isinstance(block[k], bool) for k in ("casting", "all_around") if k in block)
            and block.get("weapon", "") in ("", "sword", "spear", "fist"))


def _is_int(value: Any) -> bool:
    return isinstance(value, int) and not isinstance(value, bool)


def heart_problems(heart: Any, where: str) -> list[str]:
    if not isinstance(heart, dict) or heart.get("slot") not in ("attack", "defense", "spirit"):
        return [f"{where}: expected an attack, defense or spirit heart"]
    if heart.get("direction") not in ("general", "sword", "spear", "fist", "spell"):
        return [f"{where}: unknown direction"]

    slot = heart["slot"]
    required = {
        "attack": {"attack": 2048, "flat_penetration": 1024},
        "defense": {"defense": 1024, "max_health": 1024},
        "spirit": {"capacity": 1_000_000, "recovery_quarters": 1_000_000, "cultivation": 1_000_000},
    }[slot]
    optional = {
        "attack": {"extra"},
        "defense": {"extra", "attributes", "shield"},
        "spirit": {"stone_extra"},
    }[slot]
    if heart.keys() - (required.keys() | {"slot", "direction"} | optional) or required.keys() - heart.keys():
        return [f"{where}: invalid {slot} fields"]

    numeric = (int,) if slot == "spirit" else (int, float)
    for key, limit in required.items():
        if type(heart[key]) not in numeric or not 0 <= heart[key] <= limit:
            return [f"{where}.{key}: expected a value from 0 to {limit}"]
    if slot == "spirit":
        additional = heart.get("stone_extra", 0)
        return [] if _is_int(additional) and 0 <= additional <= 1_000_000 else [f"{where}: invalid stone_extra"]
    if slot == "defense":
        limits = {"armor": 30, "armor_toughness": 20, "knockback_resistance": 1, "physical_resistance": 0.8}
        attributes = heart.get("attributes", {})
        if not isinstance(attributes, dict):
            return [f"{where}.attributes: expected an object"]
        for key, value in attributes.items():
            if key not in limits or type(value) not in (int, float) or not 0 <= value <= limits[key]:
                return [f"{where}.attributes.{key}: invalid defense attribute"]
        if "shield" in heart:
            shield = heart["shield"]
            if (not isinstance(shield, dict)
                    or shield.keys() != {"health_threshold", "amount", "duration_ticks", "cooldown_ticks"}
                    or type(shield["health_threshold"]) not in (int, float)
                    or not 0.0001 <= shield["health_threshold"] <= 0.9999
                    or type(shield["amount"]) not in (int, float) or not 0.01 <= shield["amount"] <= 2048
                    or not _is_int(shield["duration_ticks"]) or not 1 <= shield["duration_ticks"] <= 12000
                    or not _is_int(shield["cooldown_ticks"]) or not 1 <= shield["cooldown_ticks"] <= JAVA_INT_MAX):
                return [f"{where}.shield: invalid health threshold, amount, duration or cooldown"]
    if "extra" not in heart:
        return []

    extra = heart["extra"]
    if not isinstance(extra, dict) or type(extra.get("amount")) not in (int, float):
        return [f"{where}.extra: expected a numeric amount"]
    if not 0 < extra["amount"] <= (2048 if slot == "attack" else 1024):
        return [f"{where}.extra: amount is out of range"]
    if slot == "attack":
        if extra.keys() - {"amount", "art_only", "paid_only"} or any(
                type(extra.get(key, False)) is not bool for key in ("art_only", "paid_only")):
            return [f"{where}.extra: invalid attack trigger"]
    elif extra.keys() - {"amount", "guard"} or extra.get("guard", "none") not in ("none", "melee", "ranged"):
        return [f"{where}.extra: invalid defense trigger"]
    return []


def active_problems(block: dict, where: str) -> list[str]:
    problems: list[str] = []
    unknown = set(block) - set(ACTIVE_FIELDS)
    if unknown:
        problems.append(f"{where}: unknown fields {sorted(unknown)}")
    missing = [k for k in ACTIVE_FIELDS if k not in block]
    if missing:
        problems.append(f"{where}: missing fields {missing}")
    if "skill" in block and (not isinstance(block["skill"], str)
            or not re.fullmatch(r"[a-z0-9_.-]+:[a-z0-9_./-]+", block["skill"])):
        problems.append(f"{where}.skill must be a namespaced resource id")
    for key, minimum in (("qi_cost", 0), ("slots", 1)):
        if key in block and not (_is_int(block[key]) and minimum <= block[key] <= JAVA_INT_MAX):
            problems.append(f"{where}.{key} must be an integer >= {minimum}")
    return problems


def validate_skill_references(root: Path, s: Sources) -> set[str]:
    """Only populated active blocks need a runtime; future catalogue rows may remain data-only."""
    active = [(row["id"], technique_effects(row, s).get("active")) for row in s.techniques]
    active = [(tid, block) for tid, block in active if block is not None]
    if not active:
        return set()
    try:
        index = _read_json(root / COMBAT_REL / "index.json")
    except (OSError, ValueError) as exc:
        raise CatalogueError([f"combat/index.json: cannot read skill references ({exc})"]) from exc
    if not isinstance(index, dict) or not isinstance(index.get("skills"), list):
        raise CatalogueError(["combat/index.json: skills must be a list"])
    problems = []
    locked_path = root / COMBAT_REL / "locked_sword_arts.json"
    locked = {}
    if locked_path.is_file():
        try:
            rows = _read_json(locked_path)["arts"]
            locked = {r["id"]: r for r in rows}
            if len(locked) != len(rows):
                raise ValueError("duplicate locked sword ID")
        except (OSError, ValueError, KeyError, TypeError) as exc:
            raise CatalogueError([f"locked_sword_arts.json: invalid references ({exc})"]) from exc
    private_path = root / COMBAT_REL / "mentorship_sword_arts.json"
    private = set(_read_json(private_path)) if private_path.is_file() else set()
    for tid, block in active:
        skill = block["skill"]
        if skill in private:
            row = next(t for t in s.techniques if t["id"] == tid)
            if skill != s.rid(tid) or row.get("school") != "sword" or not row.get("previous"):
                problems.append(f"catalogue.json: {tid}: invalid mentorship sword lineage or skill")
            continue
        if skill in locked:
            row = next(t for t in s.techniques if t["id"] == tid)
            if locked[skill].get("school") != s.rid(row.get("school", "")) or "lock" not in locked[skill]:
                problems.append(f"catalogue.json: {tid}: locked sword school/runtime mismatch")
            continue
        namespace, path = skill.split(":", 1)
        rel = Path("src/main/resources/data") / namespace / "combat/skill" / f"{path}.json"
        if skill not in index.get("skills", []) or not (root / rel).is_file():
            problems.append(f"catalogue.json: {tid}: effects.active.skill {skill!r} is not a registered skill")
        else:
            try:
                definition = _read_json(root / rel)
                row = next(t for t in s.techniques if t["id"] == tid)
                school = s.rid(row["school"]) if row.get("school") else None
                if not isinstance(definition, dict) or definition.get("school") != school:
                    problems.append(f"catalogue.json: {tid}: active skill school does not match technique school")
            except (OSError, ValueError) as exc:
                problems.append(f"{rel}: cannot read skill definition ({exc})")
    if problems:
        raise CatalogueError(problems)
    return private


def movement_problems(block: dict, where: str) -> list[str]:
    """The Java ``TechniqueEffects.Movement`` shape: every field present, nothing else."""
    problems: list[str] = []
    unknown = set(block) - set(MOVEMENT_FIELDS)
    if unknown:
        problems.append(f"{where}: unknown fields {sorted(unknown)}")
    missing = [k for k in MOVEMENT_FIELDS if k not in block]
    if missing:
        problems.append(f"{where}: missing fields {missing}")
    if "dash_distance" in block:
        dash = block["dash_distance"]
        if isinstance(dash, bool) or not isinstance(dash, (int, float)) or not math.isfinite(dash) or dash <= 0:
            problems.append(f"{where}.dash_distance must be a finite number > 0, got {dash!r}")
    for key in MOVEMENT_FIELDS[1:]:
        if key in block and not (_is_int(block[key]) and 0 <= block[key] <= JAVA_INT_MAX):
            problems.append(f"{where}.{key} must be an integer >= 0, got {block[key]!r}")
    return problems


def technique_effects(row: dict, s: Sources) -> dict:
    """The category default from ``rules.json`` with the row's blocks laid over it, kinds in canonical order."""
    merged = {**(s.rules["effects"].get(row["category"]) or {}), **(row.get("effects") or {})}
    if "guard" in merged:
        return {"guard": merged["guard"]}
    out: dict[str, Any] = {}
    for kind in CATEGORIES:
        if kind not in merged:
            continue
        block = merged[kind]
        out[kind] = {k: block[k] for k in MOVEMENT_FIELDS} if kind == "movement" else block
    return out


def lineage_cycles(previous: dict[str, str | None], file: str) -> list[str]:
    """Every ``previous`` chain must end; names each cycle once, by its smallest id."""
    problems: list[str] = []
    reported: set[frozenset[str]] = set()
    for start in sorted(previous):
        seen: list[str] = []
        node: str | None = start
        while node is not None and node in previous and node not in seen:
            seen.append(node)
            node = previous[node]
        if node is not None and node in seen:
            cycle = frozenset(seen[seen.index(node):])
            if cycle not in reported:
                reported.add(cycle)
                problems.append(f"{file}: lineage.previous cycle through {sorted(cycle)}")
    return problems


# ---------------------------------------------------------------------------------------------- outputs

def dump(doc: Any) -> str:
    return json.dumps(doc, ensure_ascii=False, indent=2) + "\n"


def resolve_requirements(root: Path, s: Sources) -> dict[int, str]:
    """Resolve default realms and check the realm or stage of each authored override."""
    realms = {s.rid(path.stem): path for path in (root / REALM_REL).glob("*.json")}
    out: dict[int, str] = {}
    problems: list[str] = []
    for grade, spec in sorted(s.rules["requirements"]["by_grade"].items()):
        if not isinstance(spec, dict) or set(spec) != {"realm"} or s.rid(spec["realm"]) not in realms:
            problems.append(f"rules.json: requirements.by_grade.{grade}: expected a registered major realm")
        else:
            out[int(grade)] = s.rid(spec["realm"])
    for row in s.techniques:
        if (learning := row.get("learning")) is None:
            continue
        if learning["realm"] not in realms:
            problems.append(f"catalogue.json: {row['id']}: unknown realm {learning['realm']}")
        elif "stage" in learning:
            realm = json.loads(realms[learning["realm"]].read_text(encoding="utf-8"))
            if not any(stage["id"] == learning["stage"] for stage in realm["stages"]):
                problems.append(f"catalogue.json: {row['id']}: unknown stage {learning['stage']} in {learning['realm']}")
    if problems:
        raise CatalogueError(problems)
    return out


def technique_doc(row: dict, s: Sources, requirements: dict[int, str]) -> dict:
    grade = row["grade"]
    element = row["element"]
    learning = row.get("learning")
    realm = learning["realm"] if learning else requirements[grade]
    req: dict[str, Any] = {"minimum_realm": realm}
    if learning and "stage" in learning:
        req["minimum_stage"] = learning["stage"]
    affinity = s.rules["requirements"]["element_affinity"]
    if learning and "affinity" in learning:
        req["minimum_element_aptitude"] = {s.rid(element): learning["affinity"]}
    elif element != "none" and grade >= affinity["minimum_grade"]:
        req["minimum_element_aptitude"] = {s.rid(element): s.aptitudes["learning_requirements"][str(grade)]}
    doc: dict[str, Any] = {
        "translation_key": f"cultivation.technique.{s.namespace}.{row['id']}",
        "category": row["category"],
        "grade": grade,
        "elements": [] if element == "none" else [s.rid(element)],
    }
    if row.get("school") is not None:
        doc["school"] = s.rid(row["school"])
    doc["requirements"] = req
    if row.get("previous") is not None:
        doc["lineage"] = {"previous": s.rid(row["previous"])}
    effects = technique_effects(row, s)
    if effects:
        doc["effects"] = effects
    study = s.rules["study_by_grade"][str(grade)]
    doc["study"] = {k: study[k] for k in STUDY_FIELDS}
    return doc


def school_doc(row: dict, s: Sources) -> dict:
    return {
        "translation_key": f"cultivation.school.{s.namespace}.{row['id']}",
        "kind": row["kind"],
        "weapon_family": row.get("weapon_family"),
        "runtime": row.get("runtime"),
        "element_lean": [s.rid(e) for e in row["element_lean"]],
    }


def heritage_doc(row: dict, s: Sources) -> dict:
    doc: dict[str, Any] = {"translation_key": f"cultivation.heritage.{s.namespace}.{row['id']}"}
    if row.get("school") is not None:
        doc["school"] = s.rid(row["school"])
    doc["techniques"] = [s.rid(t) for t in row["techniques"]]
    doc["exclusive"] = row["exclusive"]
    return doc


def _listing(key: str, items: list[dict]) -> str:
    """The ledger's house style: one compact object per line."""
    lines = ",\n".join("    " + json.dumps(item, ensure_ascii=False) for item in items)
    return f'{{\n  "schema": {SCHEMA},\n  "{key}": [\n{lines}\n  ]\n}}\n'


def world_sim_techniques(s: Sources, excluded: set[str]) -> str:
    sim_grade = {v: k for k, v in s.rules["grades"].items()}
    return _listing("techniques", [
        {"id": t["id"], "name": t["zh"], "grade": sim_grade[t["grade"]], "element": t["element"]}
        for t in s.techniques if s.rid(t["id"]) not in excluded
    ])


def world_sim_heritages(s: Sources) -> str:
    return _listing("heritages", [
        {"id": h["id"], "name": h["zh"], "school": h["school"] if h.get("school") is not None else "none",
         "techniques": list(h["techniques"])}
        for h in s.heritages
    ])


def lang_entries(s: Sources) -> dict[str, str]:
    out: dict[str, str] = {}
    for section, rows in (("technique", s.techniques), ("school", s.schools), ("heritage", s.heritages)):
        for row in rows:
            out[f"cultivation.{section}.{s.namespace}.{row['id']}"] = row["zh"]
            if section == "technique" and "description" in row:
                out[f"combat.{s.namespace}.art.{row['id']}.description"] = row["description"]
    return out


def managed_key(key: str, namespace: str) -> bool:
    """``cultivation.<technique|school|heritage>.<namespace>.<id>``: the keys this generator owns."""
    sections = "|".join(LANG_SECTIONS)
    return re.fullmatch(rf"cultivation\.(?:{sections})\.{re.escape(namespace)}\.[a-z0-9_]+", key) is not None


def merge_lang(text: str, entries: dict[str, str], namespace: str, preserved: set[str], file: str) -> str:
    """Update ``entries`` in place, append the new ones at the end, drop stale managed keys.

    Refuses a file that is not exactly 2-space-indented JSON with unique keys, so no other key is ever
    reformatted, reordered or lost.
    """
    try:
        doc = json.loads(text, object_pairs_hook=_unique_pairs)
    except ValueError as exc:
        raise CatalogueError([f"{file}: cannot be read ({exc})"]) from exc
    if dump(doc) != text:
        raise CatalogueError([f"{file}: is not 2-space-indented JSON as written by json.dumps; refusing to rewrite"])
    merged: dict[str, str] = {}
    for key, value in doc.items():
        if key in entries:
            merged[key] = entries[key]
        elif managed_key(key, namespace) and key not in preserved:
            continue
        else:
            merged[key] = value
    for key, value in entries.items():
        if key not in merged:
            merged[key] = value
    return dump(merged)


def plan(root: Path = ROOT, source_dir: Path = SOURCE_DIR) -> Plan:
    s = load_sources(source_dir)
    private = validate_skill_references(root, s)
    requirements = resolve_requirements(root, s)
    result = Plan()
    hand_written = set(s.rules["hand_written_techniques"])
    owned = (
        (TECHNIQUE_REL, {t["id"]: technique_doc(t, s, requirements) for t in s.techniques}, hand_written),
        (SCHOOL_REL, {r["id"]: school_doc(r, s) for r in s.schools}, set()),
        (HERITAGE_REL, {r["id"]: heritage_doc(r, s) for r in s.heritages}, set()),
    )
    for rel_dir, docs, keep in owned:
        for rid, doc in docs.items():
            result.files[rel_dir / f"{rid}.json"] = dump(doc)
        directory = root / rel_dir
        if directory.is_dir():
            for path in sorted(directory.rglob("*.json")):
                stem = path.relative_to(directory).with_suffix("").as_posix()
                if stem not in docs and stem not in keep:
                    result.deletions.append(path.relative_to(root))
    basic_rules = root / DATAPACK_REL.parent / "combat" / "basic_combat.json"
    scripted_manuals = set(_read_json(basic_rules)["manuals"]) if basic_rules.is_file() else set()
    result.files[WORLD_SIM_REL / "techniques.json"] = world_sim_techniques(s, scripted_manuals | private)
    for row in s.techniques:
        if "manual_materials" not in row:
            continue
        materials = ["minecraft:book", "minecraft:ink_sac", *row["manual_materials"]]
        grade = next(name for name, value in s.rules["grades"].items() if value == row["grade"])
        result.files[DATAPACK_REL.parent / "recipe" / f"manual_{row['id']}.json"] = dump({
            "type": "minecraft:crafting_shapeless", "category": "misc",
            "ingredients": [{"tag": item[1:]} if item.startswith("#") else {"item": item} for item in materials],
            "result": {"id": s.rid("manual_movement_" + grade), "count": 1,
                       "components": {s.rid("technique"): s.rid(row["id"])}},
        })
        recipe_id = s.rid("manual_" + row["id"])
        result.files[DATAPACK_REL.parent / "advancement/recipes" / f"manual_{row['id']}.json"] = dump({
            "parent": "minecraft:recipes/root",
            "criteria": {
                "has_book": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": "minecraft:book"}]}},
                "has_the_recipe": {"trigger": "minecraft:recipe_unlocked", "conditions": {"recipe": recipe_id}},
            },
            "requirements": [["has_book", "has_the_recipe"]],
            "rewards": {"recipes": [recipe_id]},
        })
    result.files[WORLD_SIM_REL / "heritages.json"] = world_sim_heritages(s)
    entries = lang_entries(s)
    preserved = {f"cultivation.technique.{s.namespace}.{h}" for h in hand_written}
    for code in LANGS:
        rel = LANG_REL / f"{code}.json"
        try:
            text = (root / rel).read_text(encoding="utf-8")
        except OSError as exc:
            raise CatalogueError([f"{rel}: cannot be read ({exc})"]) from exc
        result.files[rel] = merge_lang(text, entries, s.namespace, preserved, rel.as_posix())
    return result


def check(root: Path = ROOT, source_dir: Path = SOURCE_DIR) -> list[str]:
    """Every output that differs from what ``write`` would produce, as ``<path>: <reason>``."""
    p = plan(root, source_dir)
    out: list[str] = []
    for rel, text in sorted(p.files.items()):
        path = root / rel
        if not path.is_file():
            out.append(f"{rel.as_posix()}: missing")
        elif path.read_text(encoding="utf-8") != text:
            out.append(f"{rel.as_posix()}: differs from the generated content")
    for rel in p.deletions:
        out.append(f"{rel.as_posix()}: stale (not in the catalogue)")
    return out


def write(root: Path = ROOT, source_dir: Path = SOURCE_DIR) -> list[str]:
    """Apply the plan; returns the changed paths (empty when everything was current)."""
    p = plan(root, source_dir)
    changed: list[str] = []
    for rel, text in sorted(p.files.items()):
        path = root / rel
        if path.is_file() and path.read_text(encoding="utf-8") == text:
            continue
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")
        changed.append(rel.as_posix())
    for rel in p.deletions:
        (root / rel).unlink()
        changed.append(f"{rel.as_posix()} (removed)")
    return changed
