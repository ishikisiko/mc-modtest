"""把三座建筑编成按 XZ 列索引的施工数据；V11 预设只保存清单摘要。"""

from __future__ import annotations

import argparse
import gzip
import hashlib
import json
from pathlib import Path
from tempfile import TemporaryDirectory

import numpy as np

from tools.structure_variants import changes
from tools.tianheng.components import DATA, Output, encode

from . import components, fort, loot, pagoda, paired_tomb, tomb
from .geometry import PALETTE
from .navigation import bind

BASE = DATA / "dungeon"
MODELS = (pagoda, tomb, fort)


def digest(payload):
    return hashlib.sha256(payload).hexdigest()


def apron(scene, margin):
    """按地形轮廓而非矩形边界向外扩，传递相邻高程与连续的过渡权重。"""
    # 神道下首的第一阶高于水面；从这一级向外接坡，避免入口外有两格高的断坎。
    x, _, front = scene.entry
    for z in range(scene.z0, front):
        for u in range(x - 2, x + 3):
            if scene.terrain[z - scene.z0, u - scene.x0]:
                scene.terrain[z - scene.z0, u - scene.x0] = scene.surface(u, z)
    heights = np.pad(scene.terrain.astype(float), margin)
    weight = np.where(heights > 0, 255, 0).astype(np.uint8)
    for distance in range(1, margin + 1):
        known = heights > 0
        count = np.zeros_like(heights)
        total = np.zeros_like(heights)
        for axis in (0, 1):
            for delta in (-1, 1):
                count += np.roll(known, delta, axis)
                total += np.roll(heights, delta, axis)
        fresh = ~known & (count > 0)
        heights[fresh] = total[fresh] / count[fresh]
        t = 1 - distance / (margin + 1)
        weight[fresh] = round(254 * t * t * (3 - 2 * t))
    return np.rint(heights).astype(np.uint8), weight


def state_grid(scene, form, parts, standards, indices, palette):
    def code(name):
        return palette.setdefault(name, len(palette))

    mapping = np.zeros(256, dtype=">u2")
    for key in np.unique(scene.cells & 255):
        if key:
            mapping[key] = code(components.solid_state(PALETTE[key][0]))
    states = mapping[scene.cells & 255]

    def put(pos, state):
        x, y, z = pos
        states[y, z - scene.z0, x - scene.x0] = code(state)

    for pos, (profile, turn) in sorted(parts.items()):
        put(pos, components.carved_state(indices[profile], turn))
    for room in form["rooms"]:
        put(room["marker"], components.solid_state("seal"))
    for chest in form["chests"]:
        facing = components.DIRECTIONS[chest["face"]]
        put(chest["pos"], f"yuanxian:{chest['tier']}_treasure_chest[facing={facing}]")

    form["standards"] = {}
    for key, changes in standards.items():
        slots = []
        for pos, lowered in changes.items():
            x, y, z = pos
            raised = int(states[y, z - scene.z0, x - scene.x0])
            replacement = 0
            if lowered is not None:
                profile, turn = lowered
                replacement = code(components.carved_state(indices[profile], turn))
            slots.append({"pos": pos, "raised": raised, "lowered": replacement})
        form["standards"][key] = slots

    if len(palette) > 65535:
        raise ValueError("单座结构的状态表超过 16 位")
    return states


def encode_site(scene, form, states, margin, out, alt):
    height, depth, width = states.shape
    terrain, weight = apron(scene, margin)
    # 径向渐变写在列头。模板内保留从地基到屋脊之间的显式空气（地下室、天井、连廊）。
    columns = bytearray()
    cells = 0
    other = bytearray()
    for z in range(-margin, depth + margin):
        for x in range(-margin, width + margin):
            start = end = 0
            if 0 <= z < depth and 0 <= x < width:
                line = states[:, z, x]
                filled = np.flatnonzero(line)
                if filled.size:
                    start, end = int(filled[0]), int(filled[-1]) + 1
                    cells += len(filled)
            header = (terrain[z + margin, x + margin], weight[z + margin, x + margin], start, end)
            columns.extend(header)
            if alt is not None:
                other.extend(header)
                if 0 <= z < depth and 0 <= x < width:
                    patched = alt[:, z, x]
                    if patched[:start].any() or patched[end:].any():
                        raise ValueError(f"变体超出原有施工列：{x}, {z}")
                    other.extend(patched[start:end].astype(">u2", copy=False).tobytes())
            if end:
                columns.extend(line[start:end].astype(">u2", copy=False).tobytes())
    raw = bytes(columns)
    out.put(BASE / (scene.key + ".bin.gz"), gzip.compress(raw, compresslevel=6, mtime=0))
    form.update(
        size=[width, height, depth],
        origin=[scene.x0, scene.z0],
        block_count=cells,
        columns_sha256=digest(raw),
    )
    return digest(other) if alt is not None else None


def prepare(scene, form, parts, settings, pairing=None):
    walk = bind(scene, form, parts)
    for room in form["rooms"]:
        if "glyph" in room:
            room["rune"] = settings["glyphs"].index(room.pop("glyph")) + 1
    reserved = {tuple(room["marker"]) for room in form["rooms"]}
    for key, marks in form["signals"].items():
        if key not in form["objectives"] and key not in ("west_lamp", "east_lamp"):
            raise ValueError(("印记缺少对应战区", key))
        for at in marks:
            if not scene.get(*at) or tuple(at) in reserved:
                raise ValueError(("印记位置不在实体表面", key, at))
            reserved.add(tuple(at))
    standards = components.lowered_standards(scene, parts)
    if standards.keys() != {r["id"] for r in form["rooms"] if r.get("reserve")}:
        raise ValueError("楼顶令旗与增援路线未一一对应")
    paths = paired_tomb.paths(scene, form, walk, pairing) if pairing else None
    return standards, paths


def generate(directory: Path, write_language=False):
    config = json.loads((components.AUTHOR / "encounters.json").read_text())
    settings = json.loads((components.AUTHOR / "materials.json").read_text())
    out = Output(directory)
    loot.generate(config, out)
    loaded = []
    roles = set()
    bank = set()
    for module, form in zip(MODELS, config["forms"], strict=True):
        scene = module.build()
        if form["id"] != scene.key:
            raise ValueError("战区与建筑顺序不符")
        parts = components.profiles(scene)
        form["layout"] = "base"
        spec = config.pop("paired_tomb") if module is tomb else None
        twin = None
        if spec:
            other, alt, rotated = paired_tomb.exchange(scene, form, parts, spec)
            _, new_paths = prepare(other, alt, rotated, settings, spec)
            twin = other, alt, rotated, new_paths
        standards, paths = prepare(scene, form, parts, settings, spec)
        for entries in standards.values():
            bank.update(item[0] for item in entries.values() if item)
        loaded.append((scene, form, parts, standards, paths, twin))
        bank.update(p for p, turn in parts.values())
        roles.update(
            PALETTE[n][0]
            for n in np.unique(scene.cells & 255)
            if n and PALETTE[n][0] not in components.NATURAL
        )
    roles.update(b[6] for p in bank for b in p)
    bank = sorted(bank)
    indices = {p: i for i, p in enumerate(bank)}
    for scene, form, parts, standards, paths, twin in loaded:
        palette = {"minecraft:air": 0}
        states = state_grid(scene, form, parts, standards, indices, palette)
        variant = None
        if twin:
            other, alt, rotated, new_paths = twin
            variant = state_grid(other, alt, rotated, {}, indices, palette)
        form["palette"] = list(palette)
        sha = encode_site(scene, form, states, config["placement"]["skirt"], out, variant)
        if twin:
            config["paired_tomb"] = dict(
                layout=alt["layout"], objectives=alt["objectives"],
                pairs=paired_tomb.pairings(form, alt, paths, new_paths),
                signals={k: v for k, v in alt["signals"].items() if v != form["signals"][k]},
                rooms={r["id"]: r for r in alt["rooms"] if r not in form["rooms"]},
                chests={i: c for i, c in enumerate(alt["chests"], 1) if form["chests"][i-1] != c},
                changes=changes(states, variant), columns_sha256=sha, block_count=int(np.count_nonzero(variant)),
            )
    components.export(out, bank, roles, settings, write_language)
    config["components_sha256"] = digest((directory / BASE / "components/catalog.json").read_bytes())
    rules = encode(config)
    out.put(BASE / "sites.json", rules)
    print(f"三座古迹共用 {len(bank)} 种细构件，{len(roles)} 种表面")
    return digest(rules)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path)
    parser.add_argument("--language", action="store_true", help="同步中文构件名称")
    args = parser.parse_args()
    with TemporaryDirectory() as scratch:
        print(generate(args.out or Path(scratch), args.language))
