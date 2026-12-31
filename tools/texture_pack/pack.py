"""把树和工作方块打成一个资源包，并对照原版检查。

叶子每种三张混用，不跟群系变色；两三块里有一块另插一对两格宽的枝叶面，柳往下挂半格、白桦挂四分之一格；原木两张混用；竹叶放大到两格宽。
模组另外提供地表包。岩石和泥土的 4×4 格大图由客户端按坐标取样。"""
import io
import json
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image

from . import paths
from .planting import MAPLE

REPO = paths.HERE.parents[1]
OUT = REPO / "build/texture_pack/yuanxian-textures.zip"
MC, YX = "assets/minecraft/", "assets/yuanxian/"
LEAVES = ("cherry", "acacia", "mangrove", "azalea", "flowering_azalea", "jungle", "oak", "dark_oak", "birch", "spruce", *MAPLE)
SINGLE = ("bamboo_stalk", "bamboo_large_leaves", "bamboo_small_leaves", "bamboo_stage0", "bamboo_singleleaf", "azalea_plant", "azalea_top", "azalea_side", "flowering_azalea_top", "flowering_azalea_side")


def minecraft_jar():
    """原版客户端 jar。先找 Gradle 构建留下的，再找 NeoForge 工具链缓存里的。"""
    from tools.combat_preview.env import vanilla_jar
    spots = [vanilla_jar(REPO), Path.home() / ".gradle/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar"]
    jar = next((p for p in spots if p.is_file()), None)
    if not jar: raise SystemExit("没找到 1.21.1 的原版客户端 jar，用 --minecraft-jar 指定。找过：" + "、".join(map(str, spots)))
    return jar


def text(value): return json.dumps(value, indent=1).encode()


def crossed_leaves(first, second, *, drop=0, diagonal=False):
    """两面交叉的枝叶。竹叶沿格子中线，树梢顺对角线。"""
    planes = []
    for flat, sides, texture in ((2, ("north", "south"), first), (0, ("west", "east"), second)):
        lo, hi = [-8, -8 - drop, -8], [24, 24 - drop, 24]
        lo[flat] = hi[flat] = 8
        faces = {side: {"uv": [0, 0, 16, 16], "texture": texture} for side in sides}
        plane = {"from": lo, "to": hi, "shade": False, "faces": faces}
        if diagonal:
            plane["rotation"] = {"origin": [8, 8, 8], "axis": "y", "angle": 45, "rescale": True}
        planes.append(plane)
    return planes


def log_models(files, log):
    # 樱木的三个方向各有锁定 UV 的父模型，其他原木的横放模型要在方块状态里转向。
    variants = {}
    for axis in "xyz":
        if log == "cherry_log":
            suffix, parent, turn = "_" + axis, "_uv_locked_" + axis, {}
        elif axis == "y":
            suffix, parent, turn = "", "", {}
        else:
            suffix = parent = "_horizontal"
            turn = {"x": 90, "y": 90} if axis == "x" else {"x": 90}
        name = log + suffix
        model = f"minecraft:block/{name}"
        files[f"{MC}models/block/{name}_yx1.json"] = text({
            "parent": "minecraft:block/cube_column" + parent,
            "textures": {"end": f"minecraft:block/{log}_top", "side": f"minecraft:block/{log}_yx1"},
        })
        variants["axis=" + axis] = [{"model": model + tail, **turn} for tail in ("", "_yx1")]
    files[f"{MC}blockstates/{log}.json"] = text({"variants": variants})


def trees(files):
    """试用包与内置包共享同一组贴图、方块状态和模型。构建服务端时也不依赖客户端 JAR。"""
    def image(source, name, root=MC):
        for tail in ("", "_n", "_s"):
            files[f"{root}textures/block/{name}{tail}.png"] = paths.file("trees", source + tail).read_bytes()

    faces = {side: {"uv": [0, 0, 16, 16], "texture": "#all", "cullface": side}
             for side in ("down", "up", "north", "south", "west", "east")}
    cube = {"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces}
    for species in LEAVES:
        leaf = species + "_leaves"
        every = 2 if species in ("mangrove", "spruce") else 3
        drop = {"mangrove": 8, "birch": 4}.get(species, 0)
        if species in MAPLE:
            space, root, folder, out = "yuanxian", YX, "dungeon/", "dungeon_" + species
        else:
            space, root, folder, out = "minecraft", MC, "", leaf
        variants = []
        for i in range(3):
            name = folder + (f"{out}_yx{i}" if i else out)
            image(f"{leaf}_{i}", name, root)
            image(f"{leaf}_bush_{i}", f"{folder}{out}_yxbush{i}", root)
            textures = {"particle": "#all", "all": f"{space}:block/{name}"}
            base = {"parent": "minecraft:block/block", "render_type": "minecraft:cutout_mipped",
                    "textures": textures, "elements": [cube]}
            files[f"{root}models/block/{out}_yxv{i}.json"] = text(base)
            if i == 0:
                # 物品模型也不染色。
                files[f"{root}models/block/{out}.json"] = text(base)
            bush = {**textures, "bush": f"{space}:block/{folder}{out}_yxbush{i}",
                    "bush2": f"{space}:block/{folder}{out}_yxbush{(i + 1) % 3}"}
            planes = crossed_leaves("#bush", "#bush2", drop=drop, diagonal=True)
            files[f"{root}models/block/{out}_yxb{i}.json"] = text({
                **base, "textures": bush, "elements": [cube, *planes]})
            variants.extend([{"model": f"{space}:block/{out}_yxv{i}", "weight": every - 1},
                             {"model": f"{space}:block/{out}_yxb{i}", "weight": 1}])
        files[f"{root}blockstates/{out}.json"] = text({"variants": {"": variants}})
        if species not in MAPLE and "azalea" not in species:
            log = species + "_log"
            image(log + "_top", log + "_top")
            image(log + "_0", log)
            image(log + "_1", log + "_yx1")
            log_models(files, log)

    for name in SINGLE:
        image(name, name)
    for name in ("bamboo_large_leaves", "bamboo_small_leaves"):
        files[f"{MC}models/block/{name}.json"] = text({
            "ambientocclusion": False,
            "textures": {"texture": "block/" + name, "particle": "block/" + name},
            "elements": crossed_leaves("#texture", "#texture"),
        })


def described(files, description, icon):
    files["pack.mcmeta"] = json.dumps({"pack": {"pack_format": 34, "description": description}},
                                     ensure_ascii=False).encode()
    buffer = io.BytesIO()
    with Image.open(icon) as image:
        image.resize((128, 128), Image.Resampling.NEAREST).save(buffer, "PNG")
    files["pack.png"] = buffer.getvalue()
    return files


def tree_pack():
    files = {}
    trees(files)
    return described(files, "树皮、枝叶和竹林，32×32，含 LabPBR", paths.file("trees", "cherry_leaves_0"))


def blocks(files):
    root = paths.ROOT / "blocks"
    for p in sorted(root.rglob("*")):
        if p.is_file():
            files[MC + "textures/" + p.relative_to(root).as_posix()] = p.read_bytes()
    # 发射器与投掷器的侧面、顶面改用石匣，避免跟着熔炉变成青砖灶。
    for name in ("dispenser", "dropper"):
        for suffix in ("", "_vertical"):
            textures = {"front": f"minecraft:block/{name}_front{suffix}",
                        "side": "minecraft:block/dispenser_top" if suffix else "minecraft:block/dispenser_side"}
            if not suffix:
                textures["top"] = "minecraft:block/dispenser_top"
            files[f"{MC}models/block/{name}{suffix}.json"] = text({
                "parent": "minecraft:block/orientable" + suffix, "textures": textures})


def work_pack():
    files = {}
    blocks(files)
    return described(files, "炉灶、箱柜和工位，32×32，含 LabPBR", paths.file("blocks", "block/crafting_table_front"))


def ground_pack():
    files = {}

    def image(source, target):
        for tail in ("", "_n", "_s"):
            files[f"{MC}textures/block/{target}{tail}.png"] = paths.file("ground", source + tail).read_bytes()

    def states(block, variants):
        files[f"{MC}blockstates/{block}.json"] = text({"variants": variants})

    def variants(name, count, parent):
        choices = []
        for i in range(count):
            model = name if i == 0 else f"{name}_yx{i}"
            image(f"{name}_{i}", model)
            key = "all" if parent == "cube_all" else "cross"
            files[f"{MC}models/block/{model}.json"] = text({
                "parent": "minecraft:block/" + parent, "textures": {key: "minecraft:block/" + model}})
            choices.append({"model": "minecraft:block/" + model})
        return choices

    for name in ("poppy", "dandelion", "red_tulip", "orange_tulip", "white_tulip", "pink_tulip",
                 "red_mushroom", "brown_mushroom", "mushroom_stem"):
        image(name, name)
    for name, count in (("short_grass", 4), ("fern", 2)):
        states(name, {"": variants(name, count, "tinted_cross")})
    states("tall_grass", {"half=lower": variants("tall_grass_bottom", 2, "tinted_cross"),
                          "half=upper": variants("tall_grass_top", 2, "tinted_cross")})
    states("gravel", {"": variants("gravel", 2, "cube_all")})

    # 大图完整进入图集，法线和材质图共用每个面的 UV。物品和破坏粒子使用同一个模型的材质。
    for name in ("stone", "andesite", "tuff", "mossy_cobblestone", "moss_block", "dirt", "coarse_dirt",
                 "red_mushroom_block", "brown_mushroom_block"):
        rock = name in ("stone", "andesite", "tuff", "mossy_cobblestone")
        mushroom = name.endswith("_mushroom_block")
        image(name + "_wall", name)
        textures = {"side": "minecraft:block/" + name, "particle": "#side"}
        if rock:
            image(name + "_top_wall", name + "_yx_top")
            textures["cap"] = f"minecraft:block/{name}_yx_top"
        block = {"parent": "minecraft:block/block", "loader": "yuanxian:terrain",
                 "textures": textures, "single_face": mushroom}
        files[f"{MC}models/block/{name}.json"] = text(block)
        if mushroom:
            # 大蘑菇保留原版 multipart，只有外皮使用跨格图，断开的内面仍显示菌肉。
            files[f"{MC}models/block/{name}_inventory.json"] = text({**block, "single_face": False})
        else:
            # 泥土和石头的原版随机旋转会打断相邻岩脊和土层。
            states(name, {"": {"model": "minecraft:block/" + name}})

    grass = {"side": "minecraft:block/dirt", "particle": "#side"}
    for slot, name, count in (("top", "grass_block_top", 4), ("edge", "grass_block_side_overlay", 3)):
        for i in range(count):
            texture = name if i == 0 else f"{name}_yx{i}"
            image(f"{name}_{i}", texture)
            grass[slot + str(i)] = "minecraft:block/" + texture
    files[f"{MC}models/block/grass_block.json"] = text({
        "parent": "minecraft:block/block", "loader": "yuanxian:terrain", "textures": grass})
    states("grass_block", {"snowy=false": {"model": "minecraft:block/grass_block"},
                           "snowy=true": {"model": "minecraft:block/grass_block_snow"}})
    return described(files, "山石、泥土、花草和菌类，含 LabPBR", paths.file("ground", "mossy_cobblestone_wall"))


def build(jar=None, out=OUT):
    files = tree_pack()
    with zipfile.ZipFile(jar or minecraft_jar()) as vanilla:
        blocks(files)
        files["pack.mcmeta"] = json.dumps({"pack": {"pack_format": 34, "description": "源仙：树和工作方块（32×32，带 LabPBR）"}}, ensure_ascii=False).encode()
        out = Path(out); out.parent.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
            for k in sorted(files): i = zipfile.ZipInfo(k, (2026, 12, 31, 0, 0, 0)); i.compress_type = zipfile.ZIP_DEFLATED; z.writestr(i, files[k])
        bad = check(out, vanilla)
    print("资源包", len(files), "个文件，", out.stat().st_size // 1024, "KB：", out)
    return bad


def check(path, vanilla):
    """引用都找得到；颜色图、法线图、材质图尺寸一致且取值合法；工作方块的尺寸和镂空对得上原版。"""
    from .workblocks import DRAWN
    bad, old = [], set(vanilla.namelist()); own = {MC + "textures/" + p + ".png" for p in DRAWN}
    with zipfile.ZipFile(path) as z:
        names = set(z.namelist()); picture = lambda n: np.array(Image.open(io.BytesIO(z.read(n))))
        def have(kind, name, tail):
            space, _, rest = name.rpartition(":"); return any(f"assets/{space or 'minecraft'}/{kind}/{rest}{tail}" in s for s in (names, old))
        for n in sorted(names):
            if "/blockstates/" in n:
                for v in json.loads(z.read(n))["variants"].values():
                    for m in v if isinstance(v, list) else [v]: have("models", m["model"], ".json") or bad.append((n, m["model"]))
            elif n.endswith(".json"):
                d = json.loads(z.read(n)); T = d.get("textures", {}); have("models", d.get("parent", "block/block"), ".json") or bad.append((n, "缺父模型"))
                for t in T.values(): t[0] == "#" and t[1:] in T or have("textures", t, ".png") or bad.append((n, t))
                for e in d.get("elements", []):
                    if min(e["from"] + e["to"]) < -16 or max(e["from"] + e["to"]) > 32: bad.append((n, "超出模型范围"))
                    for f in e["faces"].values(): f["texture"][1:] in T or bad.append((n, f["texture"]))
            elif n.endswith(".png") and n != "pack.png" and not n[:-4].endswith(("_n", "_s")):
                a = picture(n); solid = a[..., 3] > 0
                if a.shape[2] != 4 or not np.isin(a[..., 3], (0, 255)).all(): bad.append((n, "透明值"))
                if n not in own and a.shape[0] != a.shape[1]: bad.append((n, a.shape))
                if n in own and n in old:
                    o = Image.open(io.BytesIO(vanilla.read(n))).convert("RGBA"); block = "/block/" in n; frames = a.shape[0] // a.shape[1] if block else 1
                    if (a.shape[1], a.shape[0]) != (o.width * 2, (o.width * frames if block else o.height) * 2): bad.append((n, "尺寸", a.shape, o.size))
                    was = np.array(o.crop((0, 0, 16, 16)) if block else o)[..., 3].repeat(2, 0).repeat(2, 1) > 0; now = solid[:len(was)]
                    if block and was.all() and not now.all(): bad.append((n, "原版不透明，新图有洞"))
                    if "entity/chest" in n and (was & ~now).any(): bad.append((n, "箱子缺面"))
                    if frames > 1 and n + ".mcmeta" not in names: bad.append((n, "缺动画说明"))
                elif n in own and not n.endswith(("dispenser_side.png", "dispenser_top.png")): bad.append((n, "原版没有这个文件名"))
                for t in ("_n", "_s"):
                    q = n[:-4] + t + ".png"
                    if q not in names: bad.append((q, "缺")); continue
                    m = picture(q)
                    if m.shape != a.shape: bad.append((q, "尺寸不同"))
                    if n + ".mcmeta" in names and z.read(q + ".mcmeta") != z.read(n + ".mcmeta"): bad.append((q, "动画节拍不同"))
                    if t == "_n" and (m[..., 3].min() < 1 or ((m[..., 0] / 127.5 - 1) ** 2 + (m[..., 1] / 127.5 - 1) ** 2).max() > 1.001): bad.append((q, "法线或高度越界"))
                    if t == "_s" and m[..., 3].max() > (254 if n in own else 0): bad.append((q, "自发光越界"))
    return [" ".join(map(str, b)) for b in bad]
