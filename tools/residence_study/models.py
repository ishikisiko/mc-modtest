"""从同一组分包读取旧宅、营造图集和中文名。所有格子都可反查到方块状态。"""

from array import array
from collections import Counter
from io import BytesIO
import base64
import hashlib
import json

from tools.architecture_kit.catalogue import FACINGS, variant_state
from tools.lord_manors.surfaces import FACES, default_uv
from tools.wilderness_landmarks.preview import Baker, CLIENT, DIRECTIONS, ORDER, atlas, pack

GROUND = {"gravel", "dirt", "grass_block_top", "grass_block_side", "dirt_path_top", "farmland"}
DETAIL = "yuanxian:housing_details_"


def original(res, info):
    raw = res.read(info["resource"].replace("yuanxian:", "data/yuanxian/"))
    if hashlib.sha256(raw).hexdigest() != info["sha256"]:
        raise ValueError(("施工单与目录不符", info["id"]))
    data = json.loads(raw)
    return {(x, y, z): data["palette"][i] for x, y, z, i in data["blocks"]}


class Models(Baker):
    def __init__(self, resources):
        super().__init__(resources)
        self.catalog = json.loads(resources.read("data/yuanxian/architecture/catalog.json"))
        families = self.catalog["families"]
        self.banks = {"yuanxian:"+b["id"]: b for family in ("wayside", "quarters", "lord_manors")
                      for b in families[family]["banks"]}
        self.levels = {k: [p.get("light_level", 0) for p in b["profiles"]] for k, b in self.banks.items()}
        assets = CLIENT.parents[1] / "assets"
        entry = json.loads((assets / "indexes/17.json").read_text())["objects"]["minecraft/lang/zh_cn.json"]
        locale = assets / "objects" / entry["hash"][:2] / entry["hash"]
        self.names = json.loads(locale.read_bytes())
        self.names.update(json.loads(resources.read("assets/yuanxian/lang/zh_cn.json")))
        self.states = []
        self.suspect = {}
        self.variants = {}

    def wares(self, region):
        """从本城已收录的街市陈设中按用途取样，不固定分包的页号和形制编号。"""
        items = {}
        for bank in self.catalog["families"]["quarters"]["banks"]:
            if bank["region"] != region:
                continue
            for index, profile in enumerate(bank["profiles"]):
                state = variant_state(bank["id"], "south", index, len(bank["profiles"]))
                items.setdefault(profile["name"], state)
        return items

    def texture(self, asset, tint=None):
        if asset.endswith(("cherry_leaves", "azalea_leaves", "flowering_azalea_leaves")):
            tint = None
        elif tint and "grass_block" in asset:
            tint = (145, 187, 103)
        return super().texture(asset, tint)

    def specs(self, block, state):
        if not block.startswith(("yuanxian:courtyard_", DETAIL)):
            return super().specs(block, state)
        if block not in self.variants:
            variants = json.loads(self.res.read(self.path("blockstates", block, ".json")))["variants"]
            keys = [v.split("=")[0] for v in next(iter(variants)).split(",")]
            self.variants[block] = keys, variants
        keys, variants = self.variants[block]
        return [variants[",".join(f"{key}={state[key]}" for key in keys)]]

    def component(self, kind, state):
        # 从发行目录还原方块的可见面和贴图，保留原有裁面、局部 UV 和转向。
        book = self.catalog
        profile = self.banks[kind]["profiles"][int(state["shape"])]
        model = book["models"][profile["model"]]
        turn = {"y": 90 * FACINGS.index(state["facing"])}
        out = []
        for base, finish in zip(model[1::2], model[2::2]):
            index, mask = book["bases"][base]
            bounds = book["bounds"][index]
            tile, layer, _, *extra = book["finishes"][finish]
            clear = layer == "translucent"
            faces = {}
            for i, (side, axis, high, *_) in enumerate(FACES):
                if mask & (1 << i):
                    face = {"texture": book["textures"][tile],
                            "uv": extra[:4] if extra else default_uv(bounds, side),
                            "rotation": extra[4] if extra else 0}
                    if not clear and bounds[axis + 3*int(high)] == 16*int(high):
                        face["cullface"] = side
                    faces[side] = face
            element = {"from": bounds[:3], "to": bounds[3:], "faces": faces}
            out.extend(self.element(element, {}, turn, clear, None))
        return out

    def bed(self, kind, state):
        # 原版床使用方块实体渲染。这里只画床架、床单与枕头，保留两格占地和床高。
        def box(bottom, top, material):
            return self.box(bottom, top, self.texture("minecraft:block/"+material), angle)

        angle = -90 * (FACINGS.index(state["facing"]) - 2)
        head = state["part"] == "head"
        cloth = kind.split(":")[1].replace("_bed", "_wool")
        end = .8125 if head else .0625
        faces = box((0, .1875, 0), (1, .25, 1), "oak_planks")
        for x in (.0625, .8125):
            faces.extend(box((x, 0, end), (x+.125, .1875, end+.125), "oak_planks"))
        faces.extend(box((0, .25, 0), (1, .5625, .5625 if head else 1), cloth))
        if head:
            faces.extend(box((0, .25, .5625), (1, .5625, 1), "white_wool"))
        return faces

    def register(self, text, near):
        kind, _, fields = text.rstrip("]").partition("[")
        props = dict(v.split("=") for v in fields.split(",") if v)
        # 蓄水状态的柱脚补水，水面仍是该方块的一部分，取样返回柱脚。
        before = len(self.palette)
        index = self.put(text, near)
        if len(self.palette) == before:
            return index
        faces, full = self.palette[index]
        if kind.endswith("_bed"):
            faces = self.bed(kind, props)
        if props.get("waterlogged") == "true":
            water = self.texture("minecraft:block/water_still", (75, 120, 170))
            faces += [(p, uv, t, -1, True) for p, uv, t, _, _ in
                      self.box((0, 0, 0), (1, .93, 1), water)]
        if kind == "minecraft:water" and props.get("level", "0") == "0":
            faces = [([(x, y*.93, z) for x, y, z in p], uv, t, c, a) for p, uv, t, c, a in faces]
        if not faces and not kind.startswith("yuanxian:courtyard_"):
            raise ValueError(("方块缺少模型", text))
        self.palette[index] = (faces, full)
        title = self.names.get("block."+kind.replace(":", "."), kind.split(":")[1])
        if kind in self.banks:
            bank = self.banks[kind]
            slot = int(props.get("shape", 0))
            title = bank["cuts"][slot] if "cuts" in bank else bank["profiles"][slot].get("name", title)
        # 统计见于实际模型面的贴图，不将同一格的不同面重复计数。
        textures = {key[0].rsplit("/", 1)[-1] for _, _, key, _, _ in faces}
        soil = sorted(textures & GROUND) if kind.startswith("yuanxian:") else []
        if soil:
            self.suspect[index] = soil
        self.states.append([text, title, soil])
        return index

    def placements(self, blocks):
        indices = {}
        for (x, y, z), state in sorted(blocks.items()):
            def near(side):
                dx, dy, dz = DIRECTIONS[side]
                return blocks.get((x+dx, y+dy, z+dz), "")

            kind = state.partition("[")[0]
            if state not in indices or kind.endswith(("_wall", "_fence")):
                indices[state] = self.register(state, near)
            yield x, y, z, indices[state]

    def scene(self, blocks, roof=(), trees=()):
        records = array("h")
        counts = Counter()
        for x, y, z, m in self.placements(blocks):
            counts[m] += 1
            flags = int((x, y, z) in roof) | 2*int((x, y, z) in trees)
            records.extend((x, y, z, m, flags))
        return pack(records.tobytes()), counts

    def floor_map(self, blocks):
        """分区图用实际顶面贴图的平均色，逐种检查脚下是一整格的实面。"""
        colors = {}
        groups = {}
        full_top = {(0, 1, 0), (0, 1, 1), (1, 1, 0), (1, 1, 1)}
        for x, _, z, index in self.placements(blocks):
            if index not in colors:
                faces, _ = self.palette[index]
                tiles = [tile for points, _, tile, side, clear in faces
                         if side == ORDER.index("up") and not clear
                         and {tuple(round(v, 6) for v in p) for p in points} == full_top]
                if len(tiles) != 1:
                    raise ValueError(("玩家留地需要平整的顶面", self.states[index][0]))
                rgb = self.textures[tiles[0]].resize((1, 1)).getpixel((0, 0))[:3]
                colors[index] = "#" + bytes(rgb).hex()
            groups.setdefault(colors[index], []).append((x, z))
        return groups

    def audit(self, counts):
        by_kind = Counter()
        for index, n in counts.items():
            name = self.states[index][0].partition("[")[0]
            by_kind[name] += n
        detail = sum(n for k, n in by_kind.items() if k.startswith(DETAIL))
        soil = Counter()
        for index, n in counts.items():
            for t in self.suspect.get(index, ()):
                soil[t] += n
        return dict(total=sum(counts.values()), detail=detail, soil=soil,
                    mixed=sum(n for index, n in counts.items() if index in self.suspect),
                    native=sum(n for k, n in by_kind.items() if k.startswith("minecraft:")),
                    shared=sum(n for k, n in by_kind.items() if k in self.banks),
                    actual={k: by_kind["minecraft:"+k] for k in ("gravel", "dirt", "grass_block")})

    def trim_sign_sheet(self):
        # 街区只用到少数字面，按实际 UV 打包，避免为几块木匾把整套贴图扩到 4096²。
        signs = ("yuanxian:block/quarters/signs", None)
        sheet = self.textures.pop(signs, None)
        if sheet is None:
            return
        for faces, _ in self.palette:
            for index, (points, uv, key, cull, clear) in enumerate(faces):
                if key != signs:
                    continue
                pixels = [(round(u*sheet.width), round(v*sheet.height)) for u, v in uv]
                xs, ys = zip(*pixels)
                left, top, right, bottom = min(xs), min(ys), max(xs), max(ys)
                tile = (f"{signs[0]}/{left}-{top}-{right}-{bottom}", None)
                if tile not in self.textures:
                    self.textures[tile] = sheet.crop((left, top, right, bottom))
                local = [((x-left)/(right-left), (y-top)/(bottom-top)) for x, y in pixels]
                faces[index] = points, local, tile, cull, clear

    def encode(self):
        self.trim_sign_sheet()
        sheet, tiles = atlas(self.textures, gap=4)
        png = BytesIO()
        sheet.save(png, "PNG")
        coords, uv, meta = array("h"), array("H"), array("b")
        offsets = [0]
        for faces, _ in self.palette:
            for points, pairs, key, cull, clear in faces:
                x, y, w, h = tiles[key]
                for p, (u, v) in zip(points, pairs):
                    coords.extend(round(a*512) for a in p)
                    uv.extend((round((x+.02+u*(w-.04))*65535/sheet.width),
                               round((y+.02+v*(h-.04))*65535/sheet.height)))
                meta.extend((cull, int(clear)))
            offsets.append(len(meta)//2)
        return dict(states=self.states, offsets=offsets, atlas=base64.b64encode(png.getvalue()).decode(),
                    xyz=pack(coords.tobytes()), uv=pack(uv.tobytes()), tags=pack(meta.tobytes()),
                    full=[f for _, f in self.palette], glow=self.glow)
