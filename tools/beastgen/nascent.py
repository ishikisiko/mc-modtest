"""悬棺渡和落翎洲。招式与场内特效共用一份时钟，模型使用两套已审阅的方块原型。"""
from __future__ import annotations

import argparse
import json
import math
from pathlib import Path

from . import build

ROOT = Path(__file__).resolve().parents[2]
ROSTER = ROOT / "blueprints/beasts/nascent_bosses.json"
PEI = "pei_shoudeng"
BIRD = "zhaopo_peacock"


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def validate_timing(spec):
    soul = spec["battle"]["soul"]
    moves = spec["bosses"][PEI]["moves"]
    first, last = moves["order"]["active"]
    if first + math.ceil(soul["chargeRange"] / soul["chargeSpeed"]) - 1 != last:
        raise ValueError("尸王冲阵时长与距离不符")
    if moves["paper"]["active"][1] - moves["paper"]["active"][0] != 2 * soul["paperInterval"]:
        raise ValueError("封路符的三个落点与招式时钟不符")
    plume = spec["battle"]["plume"]
    fan = spec["bosses"][BIRD]["moves"]["fan"]
    fall = fan["lock"] + plume["fallTicks"]
    slide = fall + (plume["count"] - 1) * plume["interval"] + plume["slideDelay"]
    rain = slide + plume["slideTicks"] + plume["rainWarning"]
    recall = rain + plume["rainCount"] * plume["rainInterval"]
    last = recall + (plume["count"] - 1) * plume["recallInterval"] + plume["recallWarning"] + plume["recallTravel"] - 1
    if not (fan["active"] == [fall, last] and last < fan["ticks"] and plume["fallTicks"] < plume["interval"]):
        raise ValueError("金翎的落点、转向、羽雨或收翎时长与招式不符")
    plume.update(slideAt=slide, rainAt=rain, recallAt=recall)


def data_outputs():
    spec = read(ROSTER)
    validate_timing(spec)
    resources = build.RESOURCES
    index_path = "data/yuanxian/beast/index.json"
    lang_path = "assets/yuanxian/lang/zh_cn.json"
    index = read(resources / index_path)
    labels = read(resources / lang_path)
    docs = {index_path: index, lang_path: labels, "data/yuanxian/beast/nascent_battle.json": spec["battle"]}
    for name, row in spec["bosses"].items():
        entity = "yuanxian:" + name
        if entity not in index["beasts"]:
            index["beasts"].append(entity)
        labels["entity.yuanxian." + name] = row["title"]
        labels[f"item.yuanxian.{name}_spawn_egg"] = row["title"] + "刷怪蛋"
        docs[f"assets/yuanxian/models/item/{name}_spawn_egg.json"] = {"parent": "minecraft:item/template_spawn_egg"}
        docs[f"data/yuanxian/loot_table/entities/{name}.json"] = {"type": "minecraft:entity", "pools": []}
        moves = []
        for key, m in row["moves"].items():
            labels[f"move.yuanxian.{name}_{key}"] = m["name"]
            first, last = m["active"]
            lock = m["lock"]
            if not 0 <= lock <= first <= last < m["ticks"]:
                raise ValueError("招式时间轴有误：" + key)
            # 系命索允许在整个起手期间被打断。羽雨和冲阵锁定后可用各自的场内解法打断。
            moves.append(dict(
                id=f"{entity}_{key}", animation=key, total_ticks=m["ticks"], windup_ticks=first,
                turn_lock_tick=lock, active_ticks=m["active"], immune_ticks=[first, last],
                damage_multiplier=m["power"], maximum_targets=8, use_range=[0, m["range"]],
                cooldown_ticks=m["cooldown"], weight=m["weight"],
                lunge=dict(tick=lock, forward_min=0, forward_max=0, up=0),
                hit=dict(forward=[-m["radius"] if key == "sweep" else 0, m["range"]],
                         half_width=m["radius"], height=[-1, 5.3]),
                knockback=dict(strength=.65 if key == "sweep" else .38, lift=.12)))
        docs[f"data/yuanxian/beast/{name}.json"] = dict(
            schema=1, entity=entity, attributes=row["attributes"],
            chase=dict(speed_modifier=1, move_gap_ticks=13, cancelled_cooldown_ticks=36),
            stagger=dict(animation="stagger"), moves=moves)
    return {resources / key: (json.dumps(doc, ensure_ascii=False, indent=2) + "\n").encode()
            for key, doc in docs.items()}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    for path, payload in data_outputs().items():
        if build.same_file(path, payload):
            continue
        if args.check:
            raise SystemExit(f"需要重新生成 {path.relative_to(ROOT)}")
        path.parent.mkdir(exist_ok=True, parents=True)
        path.write_bytes(payload)
    return max(build.run(name, args.check) for name in (PEI, BIRD))


if __name__ == "__main__":
    raise SystemExit(main())
