"""野外小结构的网页预览：用打包后的方块模型和贴图拼出每座结构。

python3 -m tools.wilderness_landmarks.preview <输出目录> --jar <含本模组其他方块的安装包，或分包目录>
加 --drafts 组名 时按 drafts.json 的机位和说明预览一组结构。
"""
import argparse
import base64
import functools
import gzip
import io
import json
import math
import re
import shutil
from array import array
from pathlib import Path
from zipfile import Path as ZipPath, ZipFile

from PIL import Image, ImageChops

from tools.runtime_resources.read import DirectoryResources

from tools.architecture_kit.catalogue import FACINGS

from . import carve, compile as landmarks, drafts

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
CLIENT = Path.home() / ".gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar"
REGIONS = dict(donghuang="东荒", lingyue="灵岳", beiyuan="北原", donghai="东海", ximo="西漠", nanjiang="南疆", moyu="魔域", zhongzhou="中州")
DIRECTIONS = dict(down=(0, -1, 0), up=(0, 1, 0), north=(0, 0, -1), south=(0, 0, 1), west=(-1, 0, 0), east=(1, 0, 0))
ORDER = list(DIRECTIONS)
DEFAULTS = dict(facing="north", half="bottom", shape="straight", type="bottom", axis="y", face="wall", open="false",
                hanging="false", lit="false", powered="false", up="true", waterlogged="false", hinge="left",
                north="none", south="none", east="none", west="none", snowy="false", layers="1")
FACES = dict(west=(0, 4, 6, 2), east=(5, 1, 3, 7), north=(1, 0, 2, 3),
             south=(4, 5, 7, 6), up=(6, 7, 3, 2), down=(0, 1, 5, 4))
GROUND = {
    "soil": "dirt", "red_soil": "coarse_dirt", "grass": "grass_block", "meadow": "grass_block", "moss": "moss_block",
    "mud": "mud", "pale_sand": "sand", "red_sand": "red_sand", "gravel": "gravel", "snow": "snow_block", "frost": "snow_block",
    "ice": "packed_ice", "slate": "stone", "cobble": "stone", "mossstone": "mossy_cobblestone", "red_rock": "terracotta",
    "sandstone": "sandstone", "chalk": "sandstone", "salt": "sand", "ash": "tuff", "basalt": "basalt", "black_brick": "tuff", "deep_ice": "packed_ice",
}
GLOW = {"minecraft:lava": 15, "minecraft:copper_bulb": 15, "minecraft:lantern": 15, "minecraft:campfire": 15, "minecraft:soul_lantern": 10}


class Resources:
    def __init__(self, jar, extra):
        self.vanilla = ZipFile(CLIENT)
        files = [jar] if jar.is_file() else sorted(p for p in jar.rglob("*") if p.suffix in (".jar", ".zip"))
        self.packs = [DirectoryResources(ZipPath(f)) for f in files]
        self.extra = extra

    def read(self, name):
        if name.startswith("assets/minecraft/"):
            return self.vanilla.read(name)
        file = self.extra / name if self.extra else None
        if file and file.is_file():
            return file.read_bytes()
        for pack in self.packs:
            try:
                return pack.read(name)
            except FileNotFoundError:
                continue
        raise FileNotFoundError(name)


def rotate(p, axis, angle, origin=(.5, .5, .5), rescale=False):
    if not angle:
        return list(p)
    out = list(p)
    a, b = {"x": (1, 2), "y": (2, 0), "z": (0, 1)}[axis]
    c, s = math.cos(math.radians(angle)), math.sin(math.radians(angle))
    u, v = p[a]-origin[a], p[b]-origin[b]
    k = 1/abs(c) if rescale else 1
    out[a], out[b] = (u*c-v*s)*k+origin[a], (u*s+v*c)*k+origin[b]
    return out


class Baker:
    def __init__(self, resources):
        self.res = resources
        self.textures, self.palette, self.index, self.glow = {}, [], {}, []
        self.lettering = {}
        self.model = functools.cache(self.model)

    @staticmethod
    def path(kind, asset, suffix):
        space, name = asset.split(":", 1) if ":" in asset else ("minecraft", asset)
        return f"assets/{space}/{kind}/{name}{suffix}"

    def load_components(self, compiled):
        """从本次切片的构件目录读取形状、表面和发光等级，分组预览使用自己的形状编号。"""
        catalog = json.loads((compiled / carve.COMPONENTS).read_text())
        self.lettering = catalog.get("lettering", {})
        self.banks = {"yuanxian:" + b["id"]: b for b in catalog["banks"]}
        self.levels = {"yuanxian:" + m["id"]: m["light_level"] for m in catalog["materials"]}
        self.levels |= {key: [p["light_level"] for p in b["profiles"]] for key, b in self.banks.items()}

    def component(self, kind, state):
        bank = self.banks[kind]
        materials = {role: dict(id=spec["texture"].rsplit("/", 1)[-1], role=role, opaque=spec["layer"] == "solid")
                     for role, spec in bank["palette"].items()}
        profile = bank["profiles"][int(state["shape"])]
        desc = carve.native_model(profile["boxes"], materials, bank["id"])
        return self.bake(desc, {"y": 90 * FACINGS.index(state["facing"])}, None)

    def level(self, kind, state):
        if kind == "minecraft:copper_bulb" and state["lit"] != "true":
            return 0
        found = self.levels.get(kind, GLOW.get(kind, 0))
        return found[int(state["shape"])] if isinstance(found, list) else found

    def model(self, asset):
        raw = json.loads(self.res.read(self.path("models", asset, ".json")))
        up = self.model(raw["parent"]) if "parent" in raw and not raw["parent"].startswith("builtin/") else {}
        return {**up, **raw, "textures": {**up.get("textures", {}), **raw.get("textures", {})}}

    def texture(self, asset, tint=None):
        key = asset, tint
        if key not in self.textures:
            tile = self.lettering.get(asset)
            resource = tile["texture"] if tile else asset
            image = Image.open(io.BytesIO(self.res.read(self.path("textures", resource, ".png")))).convert("RGBA")
            if tile:
                x, y, w, h, _, _ = tile["rect"]
                image = image.crop((x, y, x+w, y+h))
            elif image.height > image.width and not asset.endswith("surfaces"):
                image = image.crop((0, 0, image.width, image.width))
            if tint:
                alpha = image.getchannel("A")
                image = ImageChops.multiply(image, Image.new("RGBA", image.size, (*tint, 255)))
                image.putalpha(alpha)
            self.textures[key] = image
        return key

    def matches(self, rule, state):
        if "OR" in rule:
            return any(self.matches(r, state) for r in rule["OR"])
        if "AND" in rule:
            return all(self.matches(r, state) for r in rule["AND"])
        return all(state.get(k) in str(v).split("|") for k, v in rule.items())

    def specs(self, block, state):
        data = json.loads(self.res.read(self.path("blockstates", block, ".json")))
        first = lambda v: v[0] if isinstance(v, list) else v
        if "variants" not in data:
            return [first(p["apply"]) for p in data["multipart"] if self.matches(p.get("when", {}), state)]
        for key, value in data["variants"].items():
            if self.matches(dict(p.split("=") for p in key.split(",") if p), state):
                return [first(value)]
        raise ValueError((block, state))

    def bake(self, desc, spec, tint):
        out = []
        for part in (desc["children"].values() if "children" in desc else (desc,)):
            clear = part.get("render_type", "").endswith("translucent")
            names = {**desc["textures"], **part.get("textures", {})}
            for e in part.get("elements", ()):
                out += self.element(e, names, spec, clear, tint)
        return out

    def element(self, e, names, spec, clear, tint):
        a, b, c = e["from"]
        d, f, g = e["to"]
        corners = [[x/16, y/16, z/16] for z in (c, g) for y in (b, f) for x in (a, d)]
        r = e.get("rotation")
        if r:
            corners = [rotate(p, r["axis"], r["angle"], [v/16 for v in r["origin"]], r.get("rescale", False)) for p in corners]
        turn = lambda p: rotate(rotate(p, "x", -spec.get("x", 0)), "y", -spec.get("y", 0))
        corners = [turn(p) for p in corners]
        usual = dict(west=(c, 16-f, g, 16-b), east=(16-g, 16-f, 16-c, 16-b), north=(16-d, 16-f, 16-a, 16-b),
                     south=(a, 16-f, d, 16-b), up=(a, c, d, g), down=(a, 16-g, d, 16-c))
        for side, face in e["faces"].items():
            key = face["texture"]
            while key.startswith("#"):
                key = names[key[1:]]
            u0, v0, u1, v1 = face.get("uv", usual[side])
            uv = [(u0/16, v1/16), (u1/16, v1/16), (u1/16, v0/16), (u0/16, v0/16)]
            k = face.get("rotation", 0)//90
            cull = -1
            if "cullface" in face:
                n = DIRECTIONS[face["cullface"] if face["cullface"] in DIRECTIONS else side]
                q = [round(v-.5) for v in turn([.5+v for v in n])]
                cull = ORDER.index(next(name for name, v in DIRECTIONS.items() if list(v) == q))
            yield [corners[i] for i in FACES[side]], uv[k:]+uv[:k], self.texture(key, tint if "tintindex" in face else None), cull, clear

    def box(self, lo, hi, key, angle=0):
        corners = [[x, y, z] for z in (lo[2], hi[2]) for y in (lo[1], hi[1]) for x in (lo[0], hi[0])]
        return [([rotate(corners[i], "y", angle) for i in ids], [(0, 1), (1, 1), (1, 0), (0, 0)], key, -1, False) for ids in FACES.values()]

    def sign(self, block, state):
        key = self.texture("minecraft:block/" + block.split(":")[1].removesuffix("_sign") + "_planks")
        angle = -int(state.get("rotation", 0))*22.5
        return self.box((.03, .42, .45), (.97, .91, .55), key, angle) + self.box((.452, 0, .452), (.548, .44, .548), key, angle)

    def chest(self, tier, facing):
        atlas = self.texture("yuanxian:block/treasure_chest/surfaces")
        points, uv, out = [], [], []
        for line in self.res.read(f"assets/yuanxian/models/block/treasure_chest/{tier}.obj").decode().splitlines():
            kind, _, value = line.partition(" ")
            if kind == "v":
                points.append(rotate(list(map(float, value.split())), "y", -90*["north", "east", "south", "west"].index(facing)))
            elif kind == "vt":
                uv.append(tuple(map(float, value.split())))
            elif kind == "f":
                pairs = [tuple(map(int, t.split("/")[:2])) for t in value.split()]
                pairs += pairs[-1:]*(4-len(pairs))
                out.append(([points[p-1] for p, _ in pairs], [uv[t-1] for _, t in pairs], atlas, -1, False))
        return out

    def put(self, text, neighbours):
        kind, _, raw = text.rstrip("]").partition("[")
        state = {**DEFAULTS, **dict(p.split("=") for p in raw.split(",") if p)}
        if kind in self.banks and len(self.banks[kind]["profiles"]) == 1:
            state["shape"] = "0"
        if kind.endswith(("_fence", "_wall")):
            for side in ("north", "east", "south", "west"):
                joined = neighbours(side).partition("[")[0] == kind
                state[side] = ("true" if joined else "false") if kind.endswith("_fence") else ("low" if joined else "none")
        key = kind, tuple(sorted(state.items()))
        if key not in self.index:
            tint = (106, 146, 78) if "grass" in kind else (98, 134, 74) if "leaves" not in kind else \
                {"spruce": (88, 122, 88), "birch": (122, 154, 88)}.get(kind.split(":")[1].split("_")[0], (92, 138, 66))
            if kind == "minecraft:water" and state.get("level", "0") not in ("0", "8"):
                state = {**state, "deep": str((8 - int(state["level"]))/9)}
            if kind == "minecraft:water":
                water = self.texture("minecraft:block/water_still", (75, 120, 170))
                faces = [(p, uv, k, ORDER.index(side), True) for side, (p, uv, k, _, _) in
                         zip(FACES, self.box((0, 0, 0), (1, float(state.get("deep", 15/16 if state.get("top") == "1" else 1)), 1), water))]
            elif kind == "minecraft:lava":
                lava = self.texture("minecraft:block/lava_still")
                faces = [(p, uv, k, ORDER.index(side), False) for side, (p, uv, k, _, _) in
                         zip(FACES, self.box((0, 0, 0), (1, 14/16 if state.get("top") == "1" else 1, 1), lava))]
            elif kind.endswith("_treasure_chest"):
                faces = self.chest(kind.split(":")[1].split("_")[0], state["facing"])
            elif kind.endswith("_sign"):
                faces = self.sign(kind, state)
            elif kind in self.banks:
                faces = self.component(kind, state)
            else:
                faces = [f for spec in self.specs(kind, state) for f in self.bake(self.model(spec["model"]), spec, tint)]
            full = kind.startswith(("yuanxian:wayside_", "minecraft:")) and len(faces) >= 6 and \
                sum(1 for f in faces if f[3] >= 0 and not f[4]) >= 6 and all(v in (0, 1) for f in faces for p in f[0] for v in (round(q, 5) for q in p)) \
                and "leaves" not in kind and "glass" not in kind
            self.index[key] = len(self.palette)
            self.palette.append((faces, 2 if kind in ("minecraft:water", "minecraft:lava") else int(full)))
            self.glow.append(self.level(kind, state))
        return self.index[key]

    def person(self, dx, dy, dz):
        """站在入口的一个人，身高 1.8 格，用来看大小。"""
        px = 1.8/32
        paint = {"hair": (44, 36, 34), "skin": (226, 184, 150), "robe": (92, 122, 132), "sash": (150, 84, 62), "boot": (52, 48, 50)}
        for name, rgb in paint.items():
            image = Image.new("RGBA", (8, 8), (*rgb, 255))
            for i in range(64):
                if (i*7 + i//8*3) % 5 == 0:
                    image.putpixel((i % 8, i//8), tuple(round(c*.92) for c in rgb) + (255,))
            self.textures["person", name] = image
        faces = []
        for x0, y0, z0, x1, y1, z1, name in ((-4, 0, -2, 0, 3, 2, "boot"), (0, 0, -2, 4, 3, 2, "boot"), (-4, 3, -2, 4, 13, 2, "robe"), (-4, 13, -2.2, 4, 14.5, 2.2, "sash"),
                                             (-4, 14.5, -2, 4, 24, 2, "robe"), (-8, 14, -2, -4, 24, 2, "robe"), (4, 14, -2, 8, 24, 2, "robe"),
                                             (-8, 12, -2, -4, 14, 2, "skin"), (4, 12, -2, 8, 14, 2, "skin"), (-4, 24, -4, 4, 29, 4, "skin"),
                                             (-4.2, 29, -4.2, 4.2, 32, 4.2, "hair"), (-4.2, 24, -4.2, 4.2, 29, 1, "hair"), (-1.5, 32, -1.5, 1.5, 34, 1.5, "hair")):
            faces += self.box((x0*px+dx, y0*px+dy, z0*px+dz), (x1*px+dx, y1*px+dy, z1*px+dz), ("person", name))
        self.palette.append((faces, 0))
        self.glow.append(0)
        return len(self.palette)-1


def atlas(textures, size=1024, gap=2):
    """每张贴图四周多描两像素自己的边，斜着看时不会取到隔壁的图。"""
    sheet = Image.new("RGBA", (size, size))
    x = y = 0
    row, rects = 0, {}
    for key, image in sorted(textures.items(), key=lambda v: (-v[1].height, str(v[0]))):
        w, h = image.size
        wide, high = w+2*gap, h+2*gap
        if x+wide > size:
            x, y, row = 0, y+row, 0
        if y+high > size:
            return atlas(textures, size*2)
        for box, scale, at in (((0, 0, 1, h), (gap, h), (0, gap)), ((w-1, 0, w, h), (gap, h), (gap+w, gap)),
                               ((0, 0, w, 1), (w, gap), (gap, 0)), ((0, h-1, w, h), (w, gap), (gap, gap+h))):
            sheet.paste(image.crop(box).resize(scale, Image.NEAREST), (x+at[0], y+at[1]))
        sheet.paste(image, (x+gap, y+gap))
        rects[key] = x+gap, y+gap, w, h
        x += wide
        row = max(row, high)
    return sheet, rects


def pack(data):
    return base64.b64encode(gzip.compress(data, 9, mtime=0)).decode()


def scene(baker, form, model=None, dry=False):
    """dry 用于旧版：旧模板没有放溪水，陆上水湾在游戏里是干的。"""
    names = form["palette"]
    blocks = {(x, y, z): names[i] for x, y, z, i in form["blocks"]}
    ground = {}
    if model:
        for pos, role in model.earth.items():
            if pos not in blocks:
                ground[pos] = role if ":" in role else "minecraft:" + GROUND.get(role, role)
        for pos, fluid in model.pools.items():
            if not (dry and form["terrain"] == "land") and pos not in blocks and pos not in ground:
                ground[pos] = "minecraft:%s[top=%d]" % ("lava" if fluid == "lava" else "water", (pos[0], pos[1]+1, pos[2]) not in model.pools)
    everything = {**ground, **blocks}
    rows = []
    for (x, y, z), text in everything.items():
        if text == "minecraft:air":
            continue
        near = lambda side: everything.get(tuple(a+b for a, b in zip((x, y, z), DIRECTIONS[side])), "")
        if baker.banks.get(text.partition("[")[0], {}).get("waterlogged") or "waterlogged=true" in text:
            rows.append([x, y, z, baker.put("minecraft:water[top=%d]" % (y == max(-1, *(q[1] for q in model.pools))), near), 1])
        rows.append([x, y, z, baker.put(text, near), int((x, y, z) in ground)])
    return dict(id=form["id"], name=form["name"], region=REGIONS[form["region"]], size=form["size"], entry=form["entry"],
                blocks=rows)


TREE = re.compile(r"leaves|_log|_wood|vine|bamboo|mushroom_block|mushroom_stem|cocoa|bee_nest")


def field(baker, form, result):
    """实际生成的世界里截出的一块，朝向和地形都是存档里的。原生树木标成 2，页面可以收起。"""
    palette = result["scene"]["palette"]
    blocks = {(x, y, z): palette[i] for x, y, z, i, _ in result["scene"]["blocks"]}
    rows = []
    for x, y, z, i, land in result["scene"]["blocks"]:
        below = blocks.get((x, y-1, z), "")
        if land and (TREE.search(palette[i]) or palette[i].startswith("minecraft:snow[") and "leaves" in below):
            land = 2
            beside = [blocks.get((x+dx, y-1, z+dz), "") for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))]
            if "_log" in palette[i] and not below and any(b and not TREE.search(b) for b in beside):
                # 树脚下的泥土被树干遮住，没有写进实景。
                rows.append([x, y-1, z, baker.put("minecraft:dirt", lambda side: ""), 1])
        near = lambda side: blocks.get(tuple(a+b for a, b in zip((x, y, z), DIRECTIONS[side])), "")
        text = palette[i]
        if "waterlogged=true" in text or text.startswith(("minecraft:seagrass", "minecraft:kelp", "minecraft:tall_seagrass")):
            rows.append([x, y, z, baker.put("minecraft:water[top=%d]" % (near("up") == ""), near), 1])
        if text.startswith("minecraft:water[level=0"):
            text = "minecraft:water[top=%d]" % ("water" not in near("up"))
        rows.append([x, y, z, baker.put(text, near), land])
    return dict(id=form["id"], name=form["name"], region=REGIONS[form["region"]], size=result["size"], blocks=rows,
                place="坐标 %d, %d, %d" % tuple(result["entrance"]))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("out", type=Path)
    parser.add_argument("--jar", type=Path, required=True)
    parser.add_argument("--compiled", type=Path, help="compile --out 的目录；省略时现场生成")
    parser.add_argument("--only", default="")
    parser.add_argument("--drafts", choices=sorted(drafts.catalogue()["groups"]), help="按组预览结构")
    parser.add_argument("--old", type=Path, help="旧版 landmarks.json，用于对比")
    parser.add_argument("--field", type=Path, help="field_check 写出的 field.json，加入实地一栏")
    args = parser.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    compiled = args.compiled or args.out / "compiled"
    only = set(filter(None, args.only.split(",")))
    if args.drafts:
        models = {site.form["id"]: site for site in drafts.generate(compiled, args.drafts, only)}
    elif not args.compiled:
        landmarks.generate(compiled)
    baker = Baker(Resources(args.jar, compiled))
    baker.load_components(compiled)
    data = json.loads((compiled / landmarks.RESOURCE).read_text())
    title = "野外小结构"
    if args.drafts:
        title, forms = drafts.catalogue()["groups"][args.drafts], []
        for f in data["forms"]:
            site = models[f["id"]]
            row = scene(baker, f, site.model) | {k: site.form[k] for k in ("note", "views", "place", "frame")}
            x, y, z = site.model.entry
            row["blocks"].append([math.floor(x), math.floor(y), math.floor(z), baker.person(x % 1, y % 1, z % 1), 3])
            forms.append(row)
    else:
        forms = [scene(baker, f, landmarks.BUILDERS[f["id"]]()) for f in data["forms"] if not only or f["id"] in only]
    old = {}
    if args.old:
        for f in json.loads(args.old.read_text())["forms"]:
            if not only or f["id"] in only:
                old[f["id"]] = scene(baker, f, landmarks.BUILDERS[f["id"]](), dry=True)
    actual = {}
    if args.field:
        named = {f["id"]: f for f in data["forms"]}
        for result in json.loads(args.field.read_text()):
            if not only or result["structure"] in only:
                actual.setdefault(result["structure"], field(baker, named[result["structure"]], result))
    sheet, rects = atlas(baker.textures)
    stream = io.BytesIO()
    sheet.save(stream, "PNG", optimize=True)
    size = sheet.width
    offsets, xyz, uv, tag = [0], array("h"), array("H"), array("b")
    for faces, _ in baker.palette:
        for corners, pairs, key, cull, clear in faces:
            x, y, w, h = rects[key]
            for p, (u, v) in zip(corners, pairs):
                xyz.extend(round(q*512) for q in p)
                uv.extend((round((x+.02+u*(w-.04))/size*65535), round((y+.02+v*(h-.04))/size*65535)))
            tag.extend((cull, int(clear)))
        offsets.append(len(tag)//2)
    payload = dict(title=title, glow=baker.glow, forms=forms, old=old, field=actual, atlas=base64.b64encode(stream.getvalue()).decode(), offsets=offsets,
                   full=[full for _, full in baker.palette], xyz=pack(xyz.tobytes()), uv=pack(uv.tobytes()), tag=pack(tag.tobytes()))
    (args.out / "scene.js").write_text("const DATA=" + json.dumps(payload, ensure_ascii=False, separators=(",", ":")) + ";\n")
    shutil.copy(HERE / "viewer.html", args.out / "index.html")
    shutil.copy(HERE / "viewer.js", args.out / "viewer.js")
    for lib in ("three.min.js", "OrbitControls.js"):
        shutil.copy(ROOT / "tools/web" / lib, args.out / lib)
    print(len(forms), "座", len(baker.palette), "种方块状态", len(tag)//2, "面", f"{(args.out/'scene.js').stat().st_size/1e6:.1f} MB")


if __name__ == "__main__":
    main()
