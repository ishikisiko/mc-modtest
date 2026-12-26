"""Compile and validate phase targeting rules against the live combat catalogues."""
from __future__ import annotations

import argparse
import contextlib
import io
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools" / "realm_arts_runtime"))
from generate import catalogue

MODES = set("manual self ally contact recall inherit aim place track reaim split guide lock".split())
GEOMETRY = set("tilt melee inherit reflection volume ground space endpoint landing native".split())


def compile_rules():
    source = json.loads(Path(__file__).with_name("targeting.json").read_text())
    with contextlib.redirect_stdout(io.StringIO()):
        arts = catalogue()["arts"]
    phases = {row["id"]: len(row["events"]) for row in arts}
    resources = ROOT / "src/main/resources/data/yuanxian"
    combat = resources / "combat"
    unlock_manuals = {
        manual.split(":", 1)[1]
        for manual in json.loads((combat / "basic_combat.json").read_text())["manuals"]
    }
    techniques = {
        file.stem for file in (resources / "yuanxian/technique").glob("*.json")
        if file.stem not in unlock_manuals and json.loads(file.read_text())["category"] == "active"
    }
    styles = (style.split(":", 1) for style in json.loads((combat / "index.json").read_text())["styles"])
    basics = {
        move["id"].split(":", 1)[1]
        for namespace, style in styles
        for move in json.loads((resources.parent / namespace / "combat/style" / f"{style}.json").read_text())["moves"]
    }
    configured = source["techniques"]
    if configured.keys() != techniques | basics:
        raise ValueError(f"Targeting coverage mismatch: {configured.keys() ^ (techniques | basics)}")
    for name, rules in configured.items():
        if len(rules) != phases.get(name, len(rules)) or not 1 <= len(rules) <= 6:
            raise ValueError(f"Invalid targeting phase count: {name}")
        for rule in rules:
            if not set(rule["modes"]) <= MODES or not rule["modes"] or rule["geometry"] not in GEOMETRY:
                raise ValueError(f"Invalid targeting phase for {name}: {rule}")
            if "height" in rule and not 0 < rule["height"] <= 64:
                raise ValueError(f"Invalid targeting height: {name}")
    return source


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    source = compile_rules()
    if args.out:
        out = args.out / "data/yuanxian/combat/targeting.json"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_text(json.dumps(source, ensure_ascii=False, separators=(",", ":")) + "\n")
    print(f"Targeting rules: {len(source['techniques'])} techniques and basic moves")


if __name__ == "__main__":
    main()
