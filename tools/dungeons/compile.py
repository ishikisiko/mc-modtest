"""把三座古迹和通天之阶编成按 XZ 列索引的施工数据；V11 预设只保存清单摘要。"""

from __future__ import annotations

import argparse
import gzip
import hashlib
import json
from pathlib import Path
from tempfile import TemporaryDirectory

import numpy as np

from tools.tianheng.components import DATA, Output, encode
from tools.wonders import compile as wonders

from . import components, fort, pagoda, tomb, tomb_layouts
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

    for pos, state in scene.tree_states.items():
        put(pos, state)
    for pos, (profile, turn) in sorted(parts.items()):
        put(pos, components.carved_state(indices[profile], turn, len(indices)))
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
                replacement = code(components.carved_state(indices[profile], turn, len(indices)))
            slots.append({"pos": pos, "raised": raised, "lowered": replacement})
        form["standards"][key] = slots

    if len(palette) > 65535:
        raise ValueError("单座结构的状态表超过 16 位")
    return states


def encode_site(layers, grids, margin, out):
    """同一座山使用完全相同的列边界，包括某个布局需挖空、另一个布局需填实的位置。"""
    scene, form, *_ = layers[0]
    height, depth, width = grids[0].shape
    if not all(
        np.array_equal(scene.terrain, other.terrain) and scene.entry == other.entry
        for other, *_ in layers
    ):
        raise ValueError("同族古迹的接坡与山门不一致")
    terrain, weight = apron(scene, margin)
    occupied = np.logical_or.reduce(grids)
    columns = [bytearray() for _ in grids]
    for z in range(-margin, depth + margin):
        for x in range(-margin, width + margin):
            start = end = 0
            if 0 <= z < depth and 0 <= x < width:
                filled = np.flatnonzero(occupied[:, z, x])
                if filled.size:
                    start, end = int(filled[0]), int(filled[-1]) + 1
                # 古陵开天井时会挖掉原来的山顶。井口到原地表仍属于模板，
                # 否则临海落点会在最后一块桥板上方保留天然水源。
                if scene.key == "tomb":
                    end = max(end, int(scene.terrain[z, x]))
            header = (
                terrain[z + margin, x + margin],
                weight[z + margin, x + margin],
                start,
                end,
            )
            for data, grid in zip(columns, grids):
                data.extend(header)
                if end:
                    data.extend(
                        grid[start:end, z, x].astype(">u2", copy=False).tobytes()
                    )
    form.update(size=[width, height, depth], origin=[scene.x0, scene.z0])
    variants = []
    for (_, layout, *_), grid, data in zip(layers, grids, columns, strict=True):
        layout.update(
            block_count=int(np.count_nonzero(grid)), columns_sha256=digest(data)
        )
        if layout is form:
            name = scene.key + ".bin.gz"
            payload = bytes(data)
        else:
            # 共享列头和材质编号，相同字节归零；加载时还原并核对完整施工列的摘要。
            name = f"{scene.key}_{layout['layout']}.xor.gz"
            payload = np.bitwise_xor(
                np.frombuffer(columns[0], np.uint8), np.frombuffer(data, np.uint8)
            ).tobytes()
            variants.append(
                {
                    key: layout[key]
                    for key in (
                        "layout",
                        "layout_name",
                        "expansion",
                        "objectives",
                        "routes",
                        "signals",
                        "rooms",
                        "chests",
                        "columns_sha256",
                        "block_count",
                    )
                }
            )
        out.put(BASE / name, gzip.compress(payload, compresslevel=6, mtime=0))
    return variants


def prepare(scene, form, parts, settings):
    walk = bind(scene, form, parts)
    if scene.key == "tomb":
        form["routes"] = tomb_layouts.lamp_routes(scene, form, walk)
    else:
        form["routes"] = []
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
    return standards


def generate(directory: Path, write_language=False, *, include_loot=True):
    config = json.loads((components.AUTHOR / "encounters.json").read_text())
    settings = json.loads((components.AUTHOR / "materials.json").read_text())
    out = Output(directory)
    if include_loot:
        from . import loot
        loot.generate(config, out)
    loaded = []
    roles = set()
    bank = set()
    for module, form in zip(MODELS, config["forms"], strict=True):
        scene = module.build()
        if form["id"] != scene.key:
            raise ValueError("战区与建筑顺序不符")
        if module is tomb:
            layouts = tomb_layouts.layouts(scene, form)
        else:
            form.update(layout="base", layout_name=scene.title)
            layouts = [(scene, form, components.profiles(scene))]
        layers = []
        for model, layout, parts in layouts:
            standards = prepare(model, layout, parts, settings)
            for entries in standards.values():
                bank.update(item[0] for item in entries.values() if item)
            layers.append((model, layout, parts, standards))
            bank.update(p for p, turn in parts.values())
            roles.update(
                PALETTE[n][0]
                for n in np.unique(model.cells & 255)
                if n and PALETTE[n][0] not in components.NATURAL
            )
        loaded.append(layers)
    roles.update(b[6] for p in bank for b in p)
    stair = wonders.load()
    roles.update(stair.roles, (b[6] for p in stair.bank for b in p))
    # 通天之阶的构件接在后面，三座古迹原有的编号不动。
    bank = sorted(bank) + sorted(stair.bank - bank)
    # 场地使用同一条构件烘焙路径，只追加新造型。不要让场外地形或树木进入模板。
    from .arenas import compile as grounds
    additions = set()
    drawings = grounds.compile_sites(additions, roles)
    roles.update(box[6] for profile in additions for box in profile)
    bank.extend(sorted(additions.difference(bank)))
    indices = {p: i for i, p in enumerate(bank)}
    config["boss_grounds_sha256"] = grounds.write(out, drawings, indices)
    config["forms"] = []
    for layers in loaded:
        palette = {"minecraft:air": 0}
        grids = [state_grid(*layer, indices, palette) for layer in layers]
        form = layers[0][1]
        form["palette"] = list(palette)
        config["forms"].append(form)
        variants = encode_site(layers, grids, config["placement"]["skirt"], out)
        if variants:
            config["tomb_layouts"] = variants
    components.export(out, bank, roles, settings, write_language)
    config["components_sha256"] = digest(
        (directory / BASE / "components/catalog.json").read_bytes()
    )
    wonders.write(out, stair, indices)
    rules = encode(config)
    out.put(BASE / "sites.json", rules)
    print(f"古迹、通天之阶和首领场地共用 {len(bank)} 种细构件，{len(roles)} 种表面")
    return digest(rules)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path)
    parser.add_argument("--language", action="store_true", help="同步中文构件名称")
    args = parser.parse_args()
    with TemporaryDirectory() as scratch:
        print(generate(args.out or Path(scratch), args.language))
