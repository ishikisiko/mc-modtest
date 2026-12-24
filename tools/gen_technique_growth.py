#!/usr/bin/env python3
"""生成四门功法的成长规则和提示文字。"""
from __future__ import annotations
import argparse
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = Path("tools/technique_growth/sample.json")


def outputs(root: Path = ROOT) -> dict[Path, str]:
    source = json.loads((root / SOURCE).read_text())
    rules = source["rules"]
    result = {Path("src/main/resources/data/yuanxian/cultivation/technique_growth.json"): rules}
    # New content is Chinese in either locale; existing compatibility translations are untouched.
    for locale in ("zh_cn", "en_us"):
        path = Path(f"src/main/resources/assets/yuanxian/lang/{locale}.json")
        language = json.loads((root / path).read_text())
        language.update(source["messages"])
        result[path] = language
    return {p: json.dumps(v, ensure_ascii=False, indent=2) + "\n" for p, v in result.items()}


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    stale = []
    for path, text in outputs().items():
        target = ROOT / path
        if target.exists() and target.read_text() == text:
            continue
        stale.append(str(path))
        if not args.check:
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(text)
    print("technique growth: " + ("current" if not stale else ", ".join(stale)))
    return int(args.check and bool(stale))


if __name__ == "__main__":
    raise SystemExit(main())
