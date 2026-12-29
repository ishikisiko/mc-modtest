"""共用城主府的可见面、方块状态、物品和掉落规则。每个构件的几何完全由形制和朝向决定。"""

import json
import math
from collections import defaultdict
from functools import lru_cache

from PIL import Image, ImageDraw, ImageFont
from province_capitals.renovation.gate_fittings import FONT
from province_capitals.renovation.landmarks import save_png, write_json

from tools.architecture_kit.catalogue import variant_state
from tools.tianheng.components import ASSETS, DATA

from .kit import DIRS

DIRECTORY = DATA / "quarters"
FULL = [0, 0, 0, 16, 16, 16]
# 不再摆放、只保留编号的构件。
RETIRED = {"chest"}


@lru_cache(None)
def font():
    return ImageFont.truetype(str(FONT), 47)


def lettering(key):
    _, ink, char = key.split(":")
    bg, fg = {"plaque": ("#2e2420", "#ffdc90"), "red": ("#913a25", "#ffedbb"), "linen": ("#e1c286", "#3f3328")}[
        ink
    ]
    pic = Image.new("RGB", (64, 64), bg)
    brush = ImageDraw.Draw(pic)
    a, b, A, B = brush.textbbox((0, 0), char, font=font())
    brush.text(((64 - a - A) / 2, (64 - b - B) / 2), char, fill=fg, font=font())
    return pic


def sign_sheet(output, keys):
    """八州店招共用字面。每格保留原始 64×64 像素，四周留同色边以隔开远景的采样。"""
    if not keys:
        return {}
    size, border = 64, 8
    stride = size + 2 * border
    columns = math.ceil(math.sqrt(len(keys)))
    rows = math.ceil(len(keys) / columns)
    image = Image.new("RGB", (columns * stride, rows * stride))
    path = "block/quarters/signs"
    result = {}
    for i, key in enumerate(sorted(keys)):
        tile = lettering(key)
        x, y = (i % columns) * stride, (i // columns) * stride
        image.paste(tile.getpixel((0, 0)), (x, y, x + stride, y + stride))
        x, y = x + border, y + border
        image.paste(tile, (x, y))
        result[key] = dict(texture="yuanxian:" + path, rect=[x, y, size, size, image.width, image.height])
    save_png(output / ASSETS / "textures" / (path + ".png"), image)
    return result


def north_profile(boxes):
    """蓝图正面朝南，游戏雕构以朝北为未旋转状态。碰撞、格心轴和正面题字一起转半周。"""
    materials = []
    profile = []
    for texture, x, y, z, X, Y, Z in boxes:
        if not (0 <= x < X <= 16 and 0 <= y < Y <= 16 and 0 <= z < Z <= 16):
            raise ValueError(("构件超出单格", texture, x, y, z, X, Y, Z))
        if texture not in materials:
            materials.append(texture)
        profile.append([16 - X, y, 16 - Z, 16 - x, Y, 16 - z, "m" + str(materials.index(texture))])
    return profile, materials


def finish(texture, references):
    # 街区原稿朝南。柜面的木纹和正面题字随柜体转向，顶面保持原作者的纹理方向。
    keys = texture if isinstance(texture, tuple) else (texture,)
    sides = {face: references[key] for face, key in zip(("up", "down", "north"), keys[1:])}
    return dict(texture=references[keys[0]], layer="solid", sides=sides, rotate_top=True)


def export_textures(w, output, keys):
    references = {}
    for key in sorted(keys):
        if key.startswith(("minecraft:", "yuanxian:", "glyph:")):
            references[key] = key
            continue
        image = w.k.textures[key]
        slug = key.split("/", 1)[-1] if key.startswith("quarter:") else key
        slug = "".join(c if c.isascii() and c.isalnum() else f"_{ord(c):x}" for c in slug).lower()
        path = f"block/quarters/{w.r}/{slug}"
        save_png(output / ASSETS / "textures" / (path + ".png"), image)
        references[key] = "yuanxian:" + path
    return references


def emit(w, output):
    """只给最终占格的构件分配形制。复用同形件，柜体是否营业独立绑定到本城铺位。"""
    used = {s[1:].rsplit("/", 1)[0] for s in w.changes.values() if s and s.startswith("@")}
    # 旧的布景矮柜已换成可打开的矮柜方块，造型留在组里，免得同组其他造型改号。
    used |= RETIRED & w.k.parts.keys()
    groups = defaultdict(list)
    keys = set()
    for code in sorted(used):
        name, boxes = w.k.parts[code]
        profile, mats = north_profile(boxes)
        keys.update(key for m in mats for key in (m if isinstance(m, tuple) else (m,)))
        full = any(b[:6] == FULL for b in profile)
        stone = (
            code.startswith(("path", "brick", "foundation", "gutter", "archy", "w."))
            or "瓦" in name
            or "脊" in name
        )
        groups["stone" if stone else "wood", full].append((code, profile, mats))
    textures = export_textures(w, output, keys)
    banks = []
    states = {}
    variants = {}
    for (sound, full), group in sorted(groups.items()):
        for offset in range(0, len(group), 32):
            ident = f"quarter_{w.r}_carved_{len(banks)}"
            parts = group[offset : offset + 32]
            for slot, (code, _, _) in enumerate(parts):
                variants[code] = (ident, slot)
                for turn, direction in enumerate(DIRS):
                    states[f"@{code}/{turn}"] = variant_state(ident, direction, slot, len(parts))
            bank = dict(
                id=ident,
                name="州城构件",
                sound=sound,
                full=full,
                profiles=[],
                palette={},
            )
            roles = {}
            for code, profile, mats in parts:
                name = w.k.parts[code][0]
                lit = (
                    code.startswith("lamp")
                    or code == "stonelantern"
                    or any(t in mats for t in (w.k.mat("light"), w.k.mat("red_lamp")))
                )
                shape = [FULL] if full else [box[:6] for box in profile]
                local = {}
                for i, mat in enumerate(mats):
                    role = roles.setdefault(mat, f"m{len(roles)}")
                    bank["palette"][role] = finish(mat, textures)
                    local[f"m{i}"] = role
                bank["profiles"].append(
                    dict(
                        name=name,
                        boxes=[[*box[:6], local[box[6]]] for box in profile],
                        outline=shape,
                        collision=shape,
                        occlusion=shape if full else [],
                        translucent={},
                        light_level=14 if lit else 0,
                    )
                )
            banks.append(bank)
    return states, banks, variants


def save_catalog(w, output, banks, trades, variants):
    shops = [
        dict(name=row["name"], menu=row["id"], counter=row["counter"], cells=[])
        for row in w.c.get("market", [])
        if "counter" in row
    ]
    for pos, number in sorted(trades.items()):
        code = w.changes[pos][1:].rsplit("/", 1)[0]
        shops[number - 1]["cells"].append([*pos, *variants[code]])
    write_json(output / DIRECTORY / f"{w.r}.json", dict(region=w.r, banks=banks, shops=shops))


def combine(output, regions):
    directory = output / DIRECTORY
    banks = []
    markets = {}
    for region in sorted(regions):
        path = directory / f"{region}.json"
        data = json.loads(path.read_bytes())
        if data["region"] != region:
            raise ValueError(("街区构件归属错误", region))
        for bank in data["banks"]:
            bank["region"] = region
            banks.append(bank)
        if data["shops"]:
            markets[region] = data["shops"]
    glyphs = {key for bank in banks for spec in bank["palette"].values()
              for key in [spec["texture"], *spec["sides"].values()] if key.startswith("glyph:")}
    write_json(directory / "catalog.json", dict(schema=1, banks=banks, markets=markets,
                                                lettering=sign_sheet(output, glyphs)))
    for region in regions:
        (directory / f"{region}.json").unlink()
