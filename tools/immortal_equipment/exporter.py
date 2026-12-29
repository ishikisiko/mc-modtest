"""五境护甲的游戏资源：外观取自 tools/worn_armor，身份与数值取自 equipment/immortal。

这里只负责导出，不计算玩法或配方。
"""
from __future__ import annotations

from concurrent.futures import ProcessPoolExecutor
import hashlib
import json
import os
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[2]
SLOTS = {"head": "helmet", "chest": "chestplate", "legs": "leggings", "feet": "boots"}
SLOT_NAMES = {"head": "头盔", "chest": "胸甲", "legs": "护腿", "feet": "战靴"}
TAGS = {"head": "head_armor", "chest": "chest_armor", "legs": "leg_armor", "feet": "foot_armor"}


def json_bytes(value):
    return (json.dumps(value, ensure_ascii=False, allow_nan=False, indent=2) + "\n").encode()


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def appearance(job):
    from tools.worn_armor import bake
    identity, level, items, root = job
    return bake.assets(identity, level, items, root)


def inputs(root):
    folder = root / "equipment/immortal"
    return sorted([folder / "sets.json", folder / "balance.json", root / "equipment/display.json",
                   *(folder / "ingots").glob("*.png"), root / "tools/equipment/mesh.py", root / "tools/equipment/geometry.py",
                   *(root / "tools/worn_armor").glob("*.py"), Path(__file__)])


def outputs(root=ROOT):
    root = Path(root)
    designs = read(root / "equipment/immortal/sets.json")["sets"]
    balance = read(root / "equipment/immortal/balance.json")
    if len(designs) != 15 or {d["id"] for d in designs} != set(balance["sets"]):
        raise ValueError("sets.json 与 balance.json 的十五套身份不一致")
    resources = root / "src/main/resources"
    assets = resources / "assets/yuanxian"
    jobs = [(d["id"], d["level"], {slot: f"{d['id']}_{suffix}" for slot, suffix in SLOTS.items()}, root) for d in designs]
    out, sets, names, sources = {}, [], {}, []
    with ProcessPoolExecutor(min(4, os.cpu_count() or 1)) as pool:
        for files in pool.map(appearance, jobs):
            out.update({resources / path: data for path, data in files.items()})
    from tools.worn_armor import bake
    out.update({resources / path: data for path, data in bake.shared_assets().items()})
    for design in designs:
        identity, name = design["id"], design["name"]
        stats = balance["sets"][identity]
        texture = f"yuanxian:immortal_equipment/{identity}"
        sources.append({"type": "minecraft:single", "resource": texture, "sprite": texture})
        ingot = identity + "_ingot"
        armor = [{"id": f"yuanxian:{identity}_{suffix}", "slot": slot, "name": f"{name}·{SLOT_NAMES[slot]}",
                  "stats": stats["parts"][slot]} for slot, suffix in SLOTS.items()]
        sets.append({"id": identity, "name": name, "level": design["level"],
                     "model": f"yuanxian:immortal_equipment/{identity}.json",
                     "texture": f"yuanxian:textures/immortal_equipment/{identity}.png",
                     "ingot": {"id": "yuanxian:" + ingot, "name": design["ingot"]},
                     "bonuses": stats["bonuses"], "armor": armor})
        names.update({"item.yuanxian." + a["id"].split(":")[1]: a["name"] for a in armor})
        names["item.yuanxian." + ingot] = design["ingot"]
        out[assets / f"textures/item/{ingot}.png"] = (root / f"equipment/immortal/ingots/{ingot}.png").read_bytes()
        out[assets / f"models/item/{ingot}.json"] = json_bytes({
            "parent": "minecraft:item/generated", "textures": {"layer0": f"yuanxian:item/{ingot}"}})
    out[resources / "data/yuanxian/immortal_equipment/catalogue.json"] = json_bytes({
        "version": 1, "tiers": balance["tiers"], "armor_curve": balance["armor_curve"], "sets": sets})
    # 方块图集由 tools/forging/models.py 合并写出，这里只提供清单。
    shared = "yuanxian:immortal_equipment/xuantie"
    out[assets / "immortal_equipment/atlas_sources.json"] = json_bytes({
        "sources": [*sources, {"type": "minecraft:single", "resource": shared, "sprite": shared}]})
    for slot, tag in TAGS.items():
        path = resources / f"data/minecraft/tags/item/{tag}.json"
        current = read(path) if path.exists() else {"replace": False, "values": []}
        current["values"] += [a["id"] for s in sets for a in s["armor"] if a["slot"] == slot and a["id"] not in current["values"]]
        out[path] = json_bytes(current)
    path = resources / "data/minecraft/tags/item/trimmable_armor.json"
    current = read(path) if path.exists() else {"replace": False, "values": []}
    removed = current.setdefault("remove", [])
    removed += [a["id"] for s in sets for a in s["armor"] if a["id"] not in removed]
    out[path] = json_bytes(current)
    lang = assets / "lang/zh_cn.json"
    out[lang] = json_bytes({**read(lang), **names})
    out[assets / "immortal_equipment/provenance.json"] = json_bytes({
        "version": 1, "inputs": {str(p.relative_to(root)): hashlib.sha256(p.read_bytes()).hexdigest() for p in inputs(root)},
        "set_count": len(sets), "item_count": len(names)})
    return out


def validate_retained_ids(old_ids, new_ids, rename_namespace_from=None):
    if rename_namespace_from is not None:
        if not re.fullmatch(r"[a-z0-9_.-]+", rename_namespace_from) or rename_namespace_from == "yuanxian":
            raise ValueError("原命名空间无效")
        prefix = rename_namespace_from + ":"
        if any(not identity.startswith((prefix, "yuanxian:")) for identity in old_ids):
            raise ValueError("原装备清单含未声明的命名空间")
        old_ids = {"yuanxian:" + identity[len(prefix):] if identity.startswith(prefix) else identity for identity in old_ids}
    if old_ids - new_ids:
        raise ValueError("不得删除原注册装备 ID：" + ", ".join(sorted(old_ids-new_ids)))


def write_or_check(root=ROOT, *, check=False, rename_namespace_from=None):
    root = Path(root)
    rendered = outputs(root)
    catalogue = root / "src/main/resources/data/yuanxian/immortal_equipment/catalogue.json"
    if catalogue.exists():
        old_ids, new_ids = ({a["id"] for s in source["sets"] for a in [*s["armor"], s["ingot"]]}
                            for source in (read(catalogue), json.loads(rendered[catalogue])))
        validate_retained_ids(old_ids, new_ids, rename_namespace_from)
    changed = []
    for path, data in rendered.items():
        if not path.exists() or path.read_bytes() != data:
            changed.append(str(path.relative_to(root)))
            if not check:
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(data)
    return changed
