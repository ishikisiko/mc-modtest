#!/usr/bin/env python3
"""Bundle the phase designs and the 3D viewer into a standalone HTML preview."""
import argparse
from collections import Counter
import json
import math
from pathlib import Path
import re

if __package__:
    from .damage import DAMAGE_ROLES, check_damage_timing, load_damage
else:
    from damage import DAMAGE_ROLES, check_damage_timing, load_damage

ROOT = Path(__file__).resolve().parent
REPO = ROOT.parents[1]
REALMS = (
    ("qi", "炼气", "qi_refining", 16),
    ("foundation", "筑基", "foundation_establishment", 20),
    ("golden", "金丹", "golden_core", 32),
    ("nascent", "元婴", "nascent_soul", 32),
    ("spirit", "化神", "spirit_transformation", 32),
)
ROUTES = dict(sword="剑", spear="枪", fist="拳掌", metal="金", wood="木",
              water="水", fire="火", earth="土")
GRADES = "黄玄地天"
FORMS = {"line", "fan", "disc", "ring"}
MODES = {
    "hit", "push", "pull", "lift", "slow", "burn", "heal", "guard", "mark", "break",
    "parry", "leash", "air", "silence",
}
SOURCE_PACKS = ("early_realm_arts", "golden_core_arts", "ascendant_arts")


def existing_arts(repo=REPO):
    baseline = {}
    for pack in SOURCE_PACKS:
        path = repo / "tools" / pack / "arts.json"
        for art in json.loads(path.read_text())["arts"]:
            baseline[art["id"]] = {
                "name": art["name"],
                "route": art["route"],
                "realm": art.get("tier", "golden_core"),
                "description": art["description"],
            }
    return baseline


def event_from(text):
    start, duration, form, x, z, a, b, turn, effect, height, mode, *extra = text.split()
    start, duration, x, z, a, b, turn, height = map(float, (start, duration, x, z, a, b, turn, height))
    if not all(map(math.isfinite, (start, duration, x, z, a, b, turn, height))):
        raise ValueError(f"非有限事件参数：{text}")
    if form not in FORMS or mode not in MODES or start < 0 or min(duration, a, height) <= 0:
        raise ValueError(f"无效事件：{text}")
    if ((form == "disc" and b != 0) or (form == "line" and b <= 0)
            or (form == "fan" and not 0 < b < 360) or (form == "ring" and not 0 < b < a)):
        raise ValueError(f"无效范围：{text}")
    event = dict(t=start, d=duration, form=form, x=x, z=z, a=a, b=b,
                 turn=turn, fx=effect, h=height, mode=mode)
    if extra:
        if form != "ring" or extra != ["2"]:
            raise ValueError(f"无效环形缺口：{text}")
        event["gaps"] = 2
    return event


def registered_art(folder, art_id):
    path = folder / f"{art_id}.json"
    return path.is_file() and json.loads(path.read_text()).get("effects", {}).get("active", {}).get("skill") == f"yuanxian:{art_id}"


def catalogue(repo=REPO, *, verbose=True):
    baseline = existing_arts(repo)
    sources = repo / "tools/realm_arts_preview/arts"
    elemental = json.loads((repo / "tools/elemental_arts/arts.json").read_text())
    damage = load_damage(sources / "damage.txt", elemental["rules"])
    technique_folder = repo / "src/main/resources/data/yuanxian/yuanxian/technique"
    used_ids = set()
    arts = []
    for index, (key, name, realm, expected) in enumerate(REALMS):
        source = (sources / f"{key}.txt").read_text().strip()
        _, *groups = re.split(r"^\[([a-z]+)\]$", source, flags=re.MULTILINE)
        if groups[::2] != list(ROUTES):
            raise ValueError(f"{name}的路线清单不完整")
        realm_arts = []
        for route, content in zip(groups[::2], groups[1::2]):
            for entry in re.split(r"\n\s*\n", content.strip()):
                header, *events, descriptions = entry.splitlines()
                grade, title, identity, motion, qi, cooldown, *revision = header.split("|")
                if revision and revision != ["调整"]:
                    raise ValueError(f"无效的评审标记：{header}")
                state = "new" if identity.startswith("+") else "kept" if identity.startswith("=") else "redone"
                art_id = identity.lstrip("+=")
                if not re.fullmatch(r"[a-z0-9_]+", art_id) or art_id in used_ids or grade not in tuple(GRADES):
                    raise ValueError(f"无效招式 ID 或品级：{header}")
                used_ids.add(art_id)
                if state == "new":
                    if ((technique_folder / f"{art_id}.json").exists()
                            and not registered_art(technique_folder, art_id)):
                        raise ValueError(f"新增招式 ID 已存在：{title}")
                else:
                    known = baseline.get(art_id)
                    if known is None or (known["realm"], known["route"]) != (realm, route):
                        raise ValueError(f"缺少同境界同路线的现有招式：{title}")
                sequence = [event_from(event) for event in events]
                if (not any(e["mode"] != "mark" for e in sequence)
                        or sorted(e["t"] for e in sequence) != [e["t"] for e in sequence]):
                    raise ValueError(f"缺少事件或时间轴乱序：{title}")
                profile = damage.pop(art_id, None)
                if profile is None:
                    raise ValueError(f"缺少攻击倍率和段数：{title}")
                check_damage_timing(art_id, profile, sequence)
                action, visual, gameplay = descriptions.split("|")
                if not all((action, visual, gameplay)):
                    raise ValueError(f"缺少逐招说明：{title}")
                realm_arts.append(dict(
                    id=art_id, name=title, realm=key, realmIndex=index, route=route,
                    grade=grade, state=state, revised=bool(revision), motion=motion, qi=int(qi), cooldown=int(cooldown),
                    old=baseline.get(art_id), events=sequence, damage=profile, action=action, visual=visual,
                    gameplay=gameplay, length=round(max(e["t"] + e["d"] for e in sequence) + .48, 2),
                ))
        route_counts = Counter(art["route"] for art in realm_arts)
        grade_counts = Counter(art["grade"] for art in realm_arts)
        if len(realm_arts) != expected or min(route_counts.values()) < 2 or set(grade_counts) != set(GRADES):
            raise ValueError(f"{name}招式数量、路线或品级配置不完整")
        if index >= 2:
            for route in ROUTES:
                if Counter(art["grade"] for art in realm_arts if art["route"] == route) != Counter(GRADES):
                    raise ValueError(f"{name}的{ROUTES[route]}路线缺少独立品级")
        arts.extend(realm_arts)
        if verbose:
            print(f"{name} {len(realm_arts)} 招，" + "、".join(f"{g}阶 {grade_counts[g]}" for g in GRADES))
    if damage:
        raise ValueError(f"多余的伤害定义：{', '.join(sorted(damage))}")
    states = Counter(art["state"] for art in arts)
    if set(baseline) != {art["id"] for art in arts if art["old"]} or len(baseline) != 66:
        raise ValueError("现有境界绝技的改版映射不完整")
    if len({art["name"] for art in arts}) != len(arts) or states != {"new": 66, "redone": 60, "kept": 6}:
        raise ValueError("重名或增补数量有误")
    return dict(
        realms=[dict(id=k, name=n, count=c) for k, n, _, c in REALMS],
        routes=ROUTES, grades=list(GRADES), states=states, damageRoles=DAMAGE_ROLES, arts=arts,
    )


def build():
    data = json.dumps(catalogue(), ensure_ascii=False, separators=(",", ":")).replace("<", "\\u003c")
    page = (ROOT / "index.html").read_text()
    for marker, content in [
        ("STYLES", (ROOT / "style.css").read_text()),
        ("DATA", data),
        ("STAGE", (ROOT / "stage.js").read_text()),
        ("REVISED", (ROOT / "revised.js").read_text()),
        ("APP", (ROOT / "app.js").read_text()),
    ]:
        page = page.replace(f"/*__{marker}__*/", content.replace("</script", "<\\/script"))
    if "/*__" in page:
        raise ValueError("网页仍有未填充的资源")
    return page


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(build(), encoding="utf-8")
    print(args.out)
