#!/usr/bin/env python3
"""Export the existing reachable Donghuang rubbing stones relative to the light anchor."""
import argparse
import json
from pathlib import Path

from tools.province_capitals.renovation.landmarks import FINISH, finish, voxel_data

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "src/main/resources/data/yuanxian/capital_landmark/donghuang_stations.json"


def stations():
    _, _, _, base = voxel_data("donghuang")
    slate = [pos for pos, material in base.items() if material == "slate"]
    sides = [[pos for pos in slate if pos[0] * direction > 0] for direction in (-1, 1)]
    if any(not side for side in sides):
        raise ValueError("The Donghuang platform must contain two existing slate stones")
    result = []
    for side in sides:
        center = [(min(pos[axis] for pos in side) + max(pos[axis] for pos in side) + 1) / 2
                  for axis in (0, 2)]
        surface = max(pos[1] for pos in side) + 1
        result.append({
            "center": [center[0], surface, center[1]],
            "blocks": [[x, y, z, int(finish("slate", x, y, z).removeprefix(f"{FINISH}[finish=").removesuffix("]"))]
                       for x, y, z in sorted(side)],
        })
    return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    content = json.dumps(stations(), separators=(",", ":")) + "\n"
    if args.check:
        if OUT.read_text() != content:
            raise SystemExit("东荒拓纹石坐标有变化，请重新导出")
    else:
        OUT.parent.mkdir(parents=True, exist_ok=True)
        OUT.write_text(content)
