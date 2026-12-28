"""将小于一格的构件交给与城主府、天衡殿相同的烘焙与碰撞管线。"""

from __future__ import annotations

from copy import copy
from math import ceil
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

from tools import block_relief
from tools.architecture_kit.catalogue import variant_state
from tools.language_assets import language_text, load_language
from tools.lord_manors.surfaces import bind_materials
from tools.lord_manors.geometry import FULL, canonical, cells
from tools.qianji.generate_assets import png, texture
from tools.tianheng.components import ASSETS, DATA, Output

from . import AUTHOR, trees
from .geometry import MATERIAL, PALETTE, SCENERY

ROOT = Path(__file__).resolve().parents[2]
LANGUAGE = ROOT / "src/main/resources" / ASSETS / "lang/zh_cn.json"
DIRECTIONS = ("north", "east", "south", "west")
WATER = ("water", "stream", "pond", "deepwater", "foam")
NATURAL = {
    "rock": "stone",
    "rock2": "andesite",
    "shale": "tuff",
    "slate": "deepslate",
    "crag": "diorite",
    "ocher": "dripstone_block",
    "silt": "dirt",
    "grass": "grass_block",
    "moss": "moss_block",
    "bark": "spruce_log",
    "bark_x": "spruce_log[axis=x]",
    "bark_z": "spruce_log[axis=z]",
    **dict.fromkeys(WATER, "water"),
}


# 斜撑和绳链以 1/4 格沿最长轴分段。
def boxes(scene, *, scenery=False):
    for part in scene.parts:
        if bool(part[0] & SCENERY) != scenery:
            continue
        role = PALETTE[part[0] & 255][0]
        if len(part) == 7:
            _, x, y, z, w, h, d = part
            yield x + 0.5, y + h / 2, z + 0.5, w, h, d, role, scene.key
            continue
        start, end, width, depth = part[1:4], part[4:7], part[7], part[8]
        delta = [b - a for a, b in zip(start, end)]
        grid = 4
        steps = max(1, ceil(max(map(abs, delta)) * grid))
        last = [round(v * grid) for v in start]
        for i in range(1, steps + 1):
            point = [round((v + dv * i / steps) * grid) for v, dv in zip(start, delta)]
            if last != point:
                mid = [(a + b) / (2 * grid) for a, b in zip(last, point)]
                size = [
                    abs(a - b) / grid + max(0.125, round(w * 8) / 8)
                    for a, b, w in zip(last, point, (width, depth, width))
                ]
                yield mid[0] + 0.5, mid[1], mid[2] + 0.5, *size, role, scene.key
            last = point


def profiles(scene, *, clearance=()):
    glyphs = [key for key in MATERIAL if key.startswith("glyph_")]
    pieces = cells({"boxes": boxes(scene)}, engraved_roles=glyphs)
    if any(part[0] & SCENERY for part in scene.parts):
        # 先分别切格，防止整格装饰覆盖实物。标记随体积参与去重，在输出模型前剥离。
        for pos, props in cells({"boxes": boxes(scene, scenery=True)}, engraved_roles=glyphs).items():
            pieces[pos].extend((*box, SCENERY) for box in props)
    result = {}
    # 在细部合并成整块之前排除通道和箱盖，避免梁柱重新封住已挖通的阶道。
    reserved = {(x, y + offset, z) for x, y, z in (c["pos"] for c in scene.treasure) for offset in (0, 1)}
    reserved.update(clearance)
    if scene.plantings:
        trees.plant(scene, reserved | pieces.keys())
    for pos, parts in pieces.items():
        x, y, z = pos
        if (
            pos in reserved
            or scene.get(x, y, z)
            or not (0 <= y < scene.h and scene.x0 <= x <= scene.x1 and scene.z0 <= z <= scene.z1)
        ):
            continue
        profile, turn = canonical(tuple(parts))
        if len(profile) == 1 and profile[0][:6] == FULL and len(profile[0]) == 7:
            scene.set(profile[0][6], x, y, z)
        else:
            if not 1 <= len(profile) <= 128:
                raise ValueError((scene.key, pos, "细部体积数越界", len(profile)))
            result[pos] = (profile, turn)
    return result


def lowered_standards(scene, raised):
    """单独编译落旗后的格子，连同同格的屋脊、桅杆一并保留。"""
    if not scene.standards:
        return {}
    lowered = copy(scene)
    lowered.cells = scene.cells.copy()
    lowered.parts = scene.parts.copy()
    owners = {}
    for key, (start, end, folded) in reversed(scene.standards.items()):
        group = copy(scene)
        group.parts = scene.parts[start:end] + folded
        for pos in cells({"boxes": boxes(group)}):
            owners[pos] = key
        lowered.parts[start:end] = folded
    folded_parts = profiles(lowered)
    result = {key: {} for key in scene.standards}
    for pos in sorted(raised.keys() | folded_parts.keys()):
        new = folded_parts.get(pos)
        if raised.get(pos) == new:
            continue
        if pos not in raised or pos not in owners:
            raise ValueError(("落旗超出原有构件", pos, "覆盖空位" if pos not in raised else "改动无关结构"))
        result[owners[pos]][pos] = new
    if not all(result.values()):
        raise ValueError("哨楼缺少可降下的旗帜")
    return result


def is_scenery(box):
    # 普通体积有 7 列，题字另带 24 个 UV 值。
    return len(box) in (8, 32) and box[-1] == SCENERY


def collision(profile):
    # 细绳、垂穗和一像素压线不挡路。半格踏步、檐瓦、梁柱和护栏参与碰撞。
    return [
        box[:6]
        for box in profile
        if not is_scenery(box)
        and min(box[i + 3] - box[i] for i in range(3)) >= 2
        and box[6] not in ("fern", "sprig", "foam", "aqua")
    ]


def identifier(role):
    return "dungeon_" + ("glyph_" + format(ord(role[-1]), "x") if role.startswith("glyph_") else role)


def solid_state(role):
    return "minecraft:" + NATURAL[role] if role in NATURAL else "yuanxian:" + identifier(role)


def carved_state(index, turn, total):
    group, slot = divmod(index, 32)
    return variant_state(f"dungeon_carved_{group}", DIRECTIONS[turn], slot, min(32, total-group*32))


def finish(role, kind):
    # 以秘境实际构件为准。同为旧青石纹的墓壁、地砖和整石需要不同的砌法。
    override = {
        'tomb': 'stone', 'granite': 'block', 'flag': 'paving', 'ivory': 'block', 'slab': 'paving',
        'jade': 'jade', 'jade2': 'jade', 'jade3': 'jade', 'endgrain': 'end',
        'carved': 'wood', 'red': 'wood', 'lacquer': 'wood', 'wall': 'plaster',
        'paper': 'plaster', 'iron': 'metal', 'steel': 'metal', 'aqua': 'lamp',
    }
    if role in override:
        return override[role]
    if kind in ("sail", "plank", "frost", "ice", "fruit", "pottery"):
        return {"sail": "cloth", "plank": "planks", "frost": "stone", "ice": "jade",
                "fruit": "plaster", "pottery": "block"}[kind]
    if role in WATER:
        return 'water'
    pattern = kind.removeprefix('qianji_')
    return {
        'stone': 'stone', 'brick': 'setts', 'stone_dark': 'stone', 'paving': 'paving',
        'paving_dark': 'paving', 'bark': 'wood', 'wood': 'wood', 'wood_dark': 'wood',
        'wood_red': 'wood', 'floor': 'planks', 'tile': 'tile', 'roof': 'tile', 'shingle': 'tile',
        'ridge': 'tile', 'bronze': 'metal', 'bronze_dark': 'metal', 'lamp': 'lamp',
        'cloth': 'cloth', 'carpet': 'cloth', 'earth': 'earth',
    }.get(pattern)


def surface(role, color, kind, settings, variant=0):
    if kind == "leaves":
        from tools.foliage import foliage
        return foliage(color, identifier(role))
    if role.startswith("glyph_"):
        im = Image.new("RGB", (64, 64), "#24262a")
        brush = ImageDraw.Draw(im)
        font = ImageFont.truetype(str(ROOT / settings["font"]), 58)
        brush.text((32, 32), role[-1], font=font, anchor="mm", fill="#f3ce82")
        return png(im)
    pattern = finish(role, kind)
    if pattern:
        return block_relief.png(pattern, color, 'dungeon_' + role, variant)
    name = kind.removeprefix("qianji_")
    kind = {"books": "book", "slats": "planks"}.get(name, name)
    if name in {"lattice", "frieze", "engrave", "rock", "grass"}:
        return patterned_surface(color, name, settings["texture_resolution"])
    return texture(role, {role: ("#" + color, kind)}, settings, {})


def patterned_surface(color, kind, size):
    rgb = bytes.fromhex(color)
    image = Image.new("RGB", (size, size))
    for y in range(size):
        for x in range(size):
            noise = ((x * 73 + y * 37 + x * y * 7) % 23 - 11) / 110
            shade = 1 + noise
            if kind in ("frieze", "engrave"):
                if y % 16 in (1, 14) or (x + y) % 16 == 0 or (x - y) % 16 == 0:
                    shade *= 1.5 if kind == "frieze" else 0.55
            elif kind == "lattice":
                if x % 8 < 2 or y % 8 < 2 or ((x + y) % 16 == 0 or (x - y) % 16 == 0):
                    image.putpixel((x, y), (74, 43, 33))
                    continue
                shade *= 1.14
            elif kind in ("cloth", "carpet"):
                shade *= 1.07 if (x + y) % 2 else 0.96
            else:
                shade += ((x // 5 * 7 + y // 3 * 19 + x // 2 * (y // 6)) % 9 - 4) * 0.024
            image.putpixel((x, y), tuple(min(255, round(v * shade)) for v in rgb))
    return png(image)


def signal_models(out, settings):
    """战区印石、守灯线索和哨楼旗纹；换状态不改变通道的碰撞。"""
    variants = {}
    font = ImageFont.truetype(str(ROOT / settings["font"]), 40)
    glyphs = settings["glyphs"]
    if len(glyphs) != 12 or len(set(glyphs)) != 12:
        raise ValueError("印石图案有缺失或重复")
    for index, glyph in enumerate([""] + glyphs):
        for lit in (False, True):
            name = f"dungeon_seal_{index}_{int(lit)}"
            color = "#214645" if lit else "#393e3f"
            if glyph in ("西", "东", "高") and lit:
                color = "#67251c"
            ink = "#ffdd93" if lit else "#87847b"
            im = Image.new("RGB", (64, 64), color)
            brush = ImageDraw.Draw(im)
            for r in (30, 26):
                brush.regular_polygon((32, 32, r), 8, rotation=22.5, outline=ink, width=2)
            if glyph:
                brush.text((32, 32), glyph, font=font, anchor="mm", fill=ink)
            else:
                brush.regular_polygon((32, 32, 15), 8, rotation=22.5, outline=ink, width=2)
                brush.line([(25, 34), (32, 24), (39, 34), (32, 42), (25, 34)], ink, width=3)
            out.put(ASSETS / f"textures/block/dungeon/{name}.png", png(im))
            out.json(
                ASSETS / f"models/block/{name}.json",
                {"parent": "minecraft:block/cube_all", "textures": {"all": "yuanxian:block/dungeon/" + name}},
            )
            for turn, facing in enumerate(DIRECTIONS):
                key = f"facing={facing},lit={str(lit).lower()},rune={index}"
                variants[key] = {"model": "yuanxian:block/" + name, "y": (turn * 90 + 180) % 360}
    out.json(ASSETS / "blockstates/dungeon_seal.json", {"variants": variants})


def export(out: Output, bank, roles, settings, write_language):
    names = {"block.yuanxian.dungeon_seal": settings["names"]["seal"]}
    signal_models(out, settings)
    materials = {}
    palette = PALETTE[1:]
    for role, color, kind, light in palette:
        if role not in roles:
            continue
        ident = identifier(role)
        sound = (
            "wood"
            if "wood" in kind or kind in ("bark", "slats", "books", "qianji_floor")
            else ("grass" if kind in ("grass", "leaves") else "stone")
        )
        name = "题匾·" + role[-1] if role.startswith("glyph_") else settings["names"][role]
        mat = dict(
            id=ident,
            name=name,
            role=role,
            collides=True,
            opaque=kind != "leaves",
            sound=sound,
            light_level=min(settings["max_light"], round(light * settings["max_light"])),
        )
        materials[role] = mat
        names["block.yuanxian." + ident] = name
        ref = "yuanxian:block/" + ident
        model = {"parent": "minecraft:block/cube_all", "textures": {"all": "yuanxian:block/dungeon/" + ident}}
        if kind == "leaves":
            model["render_type"] = "minecraft:cutout_mipped"
        block_relief.cube(out, ASSETS, ident, model, lambda i: surface(role, color, kind, settings, i),
                          finish(role, kind))
        out.json(ASSETS / f"models/item/{ident}.json", {"parent": ref})
        out.json(
            DATA / f"loot_table/blocks/{ident}.json",
            {
                "type": "minecraft:block",
                "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "yuanxian:" + ident}]}],
            },
        )
    # 水边蕨叶与垂藤也会和石木共用一个模型。给共享烘焙器传叶片语义，保留各自的材质名。
    surfaces = {k: mat if mat["opaque"] else dict(mat, role="leaf") for k, mat in materials.items()}
    banks = []
    for offset in range(0, len(bank), 32):
        pieces = bank[offset : offset + 32]
        group = dict(id=f"dungeon_carved_{offset // 32}", name="古迹建筑构件", profiles=pieces)
        names['block.yuanxian.' + group['id']] = group['name']
        group["profiles"] = [
            dict(
                boxes=[box[:-1] if is_scenery(box) else box for box in parts],
                collision=collision(parts),
                occlusion=[],
                translucent={},
                light_level=max(materials[p[6]]["light_level"] for p in parts),
            )
            for parts in pieces
        ]
        bind_materials(group, surfaces, 'dungeon', [role for role, _, kind, _ in palette if finish(role, kind) in ('wood', 'planks')])
        banks.append(group)
    out.json(
        DATA / "dungeon/components/catalog.json",
        dict(
            schema=1,
            materials=list(materials.values()),
            banks=banks,
            layout={},
            strength=settings["strength"],
            explosion_resistance=settings["resistance"],
        ),
    )
    original = load_language(LANGUAGE.read_text())
    wanted = {k: v for k, v in original.items() if not k.startswith("block.yuanxian.dungeon_")}
    wanted.update(names)
    if write_language:
        LANGUAGE.write_text(language_text(original, wanted))
    elif original != wanted:
        raise ValueError("古迹构件名称有变化，请执行 python3 -m tools.dungeons.compile --language")
