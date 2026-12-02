"""Build and check the logistics construction and array previews."""
from __future__ import annotations

import argparse
import json
from collections import Counter, defaultdict, deque
from pathlib import Path

HERE = Path(__file__).resolve().parent
DATA = HERE.parents[1] / "src/main/resources/data/yuanxian"
ARRAY_ART = json.loads((HERE.parents[1] / "tools/logistics/space_array_shapes.json").read_text())
ARRAY_PATTERN = json.loads((DATA / "space_array/pattern.json").read_text())
ARRAY_SHEET_PARTS = {key: "array_fuel" if key == "fuel" else key for key in ARRAY_ART["parts"]}
VECTORS = {"E": (1, 0, 0), "W": (-1, 0, 0), "U": (0, 1, 0),
           "D": (0, -1, 0), "S": (0, 0, 1), "N": (0, 0, -1)}
OPPOSITE = {"E": "W", "W": "E", "U": "D", "D": "U", "N": "S", "S": "N"}

# Each catalogue entry gives its Chinese name, diagram symbol, family and block ID.
# New parts are design proposals and have no registered block ID.
PARTS = {
    "air": ("空气", "", "empty", "minecraft:air"),
    "clear": ("预留净空", "·", "clear", "minecraft:air"),
    "floor": ("石砖地基", "砖", "base", "minecraft:stone_bricks"),
    "stand": ("石砖墙管架", "架", "base", "minecraft:stone_brick_wall"),
    "barrel": ("木桶", "桶", "store", "minecraft:barrel"),
    "furnace": ("高炉", "炉", "machine", "minecraft:blast_furnace"),
    "torch": ("火把", "灯", "farm", "minecraft:torch"),
    "soil": ("灵土", "土", "farm", "yuanxian:spirit_soil"),
    "leaf": ("聚灵叶植株", "叶", "farm", "yuanxian:spirit_leaf_crop"),
    "flower": ("凝露花植株", "花", "farm", "yuanxian:dew_blossom_crop"),
    "pipe": ("传输管", "", "pipe", ""),
    "interface": ("物流接口", "接", "pipe", ""),
    "eye": ("天然铁矿眼", "眼", "mine", "yuanxian:iron_mine_eye"),
}
for role, part in ARRAY_ART["parts"].items():
    PARTS[ARRAY_SHEET_PARTS[role]] = part["name"], part["glyph"], "array", "yuanxian:" + part["id"]
for part, name, glyph in (
    ("mine_station", "矿站控制器", "控"), ("mine_column", "采掘立柱", "柱"),
    ("mine_head", "采掘头", "钻"), ("mine_intake", "引脉座", "引"),
    ("mine_outlet", "出矿口", "矿"), ("mine_beam", "采掘横梁", "梁")
):
    PARTS[part] = name, glyph, "mine", "yuanxian:" + part
for role, name, glyph in (
    ("controller", "青铜炉心", "心"), ("casing", "青铜炉壁", "壁"),
    ("input", "进药口", "药"), ("fuel", "灵石口", "灵"),
    ("output", "出丹口", "丹"), ("vent", "排气盖", "盖")
):
    PARTS[role] = name, glyph, "alchemy", "yuanxian:alchemy_array_" + role


def offset(p, delta):
    return tuple(a + b for a, b in zip(p, delta, strict=True))


def array_cells():
    return {
        (x - 1, layer["y"], z - 1): ARRAY_PATTERN["legend"][symbol]
        for layer in ARRAY_PATTERN["layers"]
        for z, row in enumerate(layer["rows"])
        for x, symbol in enumerate(row)
        if symbol != "."
    }


def direction(a, b):
    delta = tuple(y - x for x, y in zip(a, b, strict=True))
    return next(d for d, v in VECTORS.items() if delta == v)


def line(start, end):
    changed = [i for i in range(3) if start[i] != end[i]]
    if len(changed) != 1:
        raise ValueError(f"Expected an axis-aligned run: {start} -> {end}")
    axis, = changed
    step = 1 if end[axis] > start[axis] else -1
    for n in range(start[axis], end[axis] + step, step):
        p = list(start)
        p[axis] = n
        yield tuple(p)


class Sheet:
    def __init__(self, key, name, size, origin):
        self.key, self.name, self.size, self.origin = key, name, size, origin
        self.cells, self.nets, self.endpoints = {}, {}, {}
        self.planned_edges = defaultdict(set)
        self.routes, self.walk, self.beds = [], [], []
        self.array = None

    def check_bounds(self, p):
        if not all(0 <= v < dim for v, dim in zip(p, self.size, strict=True)):
            raise ValueError(f"{self.key}: outside {self.size} at {p}")

    def put(self, p, part, *, label="", face="", note=""):
        self.check_bounds(p)
        if p in self.cells or part not in PARTS:
            raise ValueError(f"{self.key}: duplicate or unknown cell {p} {part}")
        c = {"t": part}
        if label:
            c["name"] = label
        if face:
            assert face in VECTORS
            c["face"] = face
        if note:
            c["note"] = note
        self.cells[p] = c

    def clear(self, p, note):
        self.put(p, "clear", note=note)

    def aisle(self, p, note):
        self.clear(p, note + "，脚部留空。")
        self.clear(offset(p, VECTORS["U"]), note + "，头部留空。")

    def array_pad(self, x, z, face):
        self.array = (x, 2, z)
        deck = (x, 1, z)
        mouth = offset(deck, VECTORS[face])
        stone_input = offset(deck, VECTORS["E"]) if self.key == "mine" else None
        for local, allowed in array_cells().items():
            pos = offset(self.array, local)
            if pos == mouth:
                assert "port" in allowed
                self.put(pos, "port", label="发阵进货口" if self.key == "mine" else "收阵出货口", face=face)
            elif pos == stone_input:
                assert "fuel" in allowed
                self.put(pos, "array_fuel", label="发阵灵石接口", face="E")
            else:
                self.put(pos, allowed[0], note="可换成货物接口或灵石接口。" if len(allowed) > 1 else "")
        self.clear((x, 4, z), "定向晶上方留空。")

    def garden(self, z, aisle_z, barrel, light):
        self.beds = [(x, 1, z) for x in (2, 3, 4)]
        for i, p in enumerate(self.beds):
            self.put(p, "flower" if i == 2 else "leaf")
            self.put((p[0], 0, p[2]), "soil")
        self.walk = list(line((2, 1, aisle_z), (5, 1, aisle_z)))
        for p in self.walk:
            self.aisle(p, "机关傀儡沿这条田埂步行")
        self.put(barrel, "barrel", label="田边药桶", face="S", note="傀儡在相邻田埂交药，另一面的物流接口设为抽取。")
        self.field_barrel = barrel
        self.put(light, "torch", note="立在石砖上的火把给这三株灵药提供光照。")

    def pipe_run(self, net, *turns):
        for a, b in zip(turns, turns[1:]):
            run = list(line(a, b))
            for p in run:
                if p not in self.nets:
                    self.put(p, "pipe")
                    self.nets[p] = net
                elif self.nets[p] != net:
                    raise ValueError(f"Unplanned crossing at {p}")
            for u, v in zip(run, run[1:]):
                self.planned_edges[u].add(v)
                self.planned_edges[v].add(u)

    def pipe_neighbors(self, p):
        return {d: q for d, v in VECTORS.items() if (q := offset(p, v)) in self.nets}

    def endpoint(self, key, machine, side, mode):
        device = self.cells[machine]
        head = offset(machine, VECTORS[side])
        assert head in self.nets and self.cells[head]["t"] == "pipe", (key, head)
        assert mode in ("extract", "store"), mode
        assert self.nets.get(machine) is None and device["t"] not in ("air", "clear")
        if device["t"] in ("input", "fuel", "output", "mine_outlet", "port", "array_fuel"):
            assert side == device["face"], (key, side, device)
        if device["t"] == "furnace":
            assert (side, mode) == {"smelt":("U","store"),"coal":("E","store"),"ingots":("D","extract")}[key]
        self.cells[head].update(t="interface", mode=mode, face=OPPOSITE[side], machine=machine, machineSide=side)
        self.endpoints[key] = machine, head, side

    def route(self, name, source, dest, goods):
        a, start, _ = self.endpoints[source]
        b, end, _ = self.endpoints[dest]
        assert self.cells[start]["mode"] == "extract" and self.cells[end]["mode"] == "store"
        queue, parent = deque([start]), {start: None}
        while queue and end not in parent:
            current = queue.popleft()
            for n in sorted(self.pipe_neighbors(current).values()):
                if n not in parent:
                    parent[n] = current
                    queue.append(n)
        if end not in parent:
            raise ValueError(f"Disconnected delivery {name}")
        path = [end]
        while path[-1] != start:
            path.append(parent[path[-1]])
        path.reverse()
        self.routes.append({"name": name, "goods": goods, "path": [a, *path, b]})

    def finish(self):
        # Ordinary cells in layer zero are solid flooring. All other unlisted cells are air.
        for x in range(self.size[0]):
            for z in range(self.size[2]):
                if (x, 0, z) not in self.cells:
                    self.put((x, 0, z), "floor")
        used = set()
        for r in self.routes:
            for a, b in zip(r["path"], r["path"][1:]):
                direction(a, b)
            used.update(r["path"][1:-1])
        assert used == set(self.nets), ("orphan pipes", set(self.nets) - used)
        for p, net in self.nets.items():
            neighbors = self.pipe_neighbors(p)
            assert self.planned_edges[p] == set(neighbors.values()), ("unplanned pipe adjacency", p, neighbors)
            faces = list(neighbors)
            c = self.cells[p]
            if "machine" in c:
                faces.append(c["face"])
            assert len(faces) >= 2, (p, faces)
            c.update(links=faces, net=net)
        for p in self.walk:
            assert self.cells[p]["t"] == self.cells[offset(p, VECTORS["U"])]["t"] == "clear"
            assert self.cells[offset(p, VECTORS["D"])]["t"] == "floor"
        for a, b in zip(self.walk, self.walk[1:]):
            direction(a, b)
        for crop in self.beds:
            assert any(offset(crop,v) in self.walk for v in (VECTORS["N"],VECTORS["S"]))
            assert self.cells[offset(crop,VECTORS["D"])]["t"] == "soil"
        direction(self.walk[-1],self.field_barrel)
        allowed_floor = {"floor", "eye", "soil", "ring", "port", "array_fuel"}
        assert not any(p[1] == 0 and c["t"] not in allowed_floor for p,c in self.cells.items())
        return {"name":self.name, "size":self.size, "origin":self.origin, "center":self.array,
                "cells":[[list(p),c] for p,c in sorted(self.cells.items()) if c["t"] != "floor"],
                "walk":self.walk, "beds":self.beds, "barrel":self.field_barrel, "routes":self.routes}


def workshop():
    s = Sheet("home", "洞府工坊", (17, 5, 12), (265, 20, 2))
    s.array_pad(2, 2, "S")
    s.aisle((2,1,0), "收阵检修位")
    core = (13,2,5)
    cells = json.loads((DATA/"alchemy/array.json").read_text())["cells"]
    assert Counter(c["role"] for c in cells) == dict(casing=21, controller=1, input=1, output=1, fuel=1, vent=1, air=1)
    # For a north-facing controller the game's local +X is east and +Z is south.
    for c in cells:
        role = c["role"]
        p = offset(core, (c["x"],c["y"],c["z"]))
        if role == "air":
            s.clear(p, "青铜丹炉的中层空腔，成型时必须为空气。")
        else:
            s.put(p, role, face={"controller":"N","input":"W","output":"E","fuel":"S"}.get(role,""))
    s.clear((13,4,6), "本图为排气盖上方预留一格，炉体成型按下方三层判定。")
    s.aisle((13,1,4), "炉心操作位")
    s.put((8,2,3), "furnace", face="W", note="抬高一格，上面进粗铁，东面进木炭，下方取铁锭。")
    s.aisle((7,1,3), "高炉操作位")
    s.garden(10, 9, (5,1,8), (3,1,11))
    s.put((7,1,8), "barrel", label="燃料桶", face="S", note="分别存放下品灵石和木炭，管端按物品分流。")
    s.put((11,1,1), "barrel", label="铁锭桶", face="S")
    s.put((15,1,9), "barrel", label="成丹桶", face="S")
    for x in (4,6,10):
        s.put((x,1,6), "stand")
    feed = "工坊供料管网"
    s.pipe_run(feed, (2,1,4),(2,1,6),(2,2,6),(11,2,6))
    s.pipe_run(feed, (5,1,7),(5,2,7),(5,2,6))
    s.pipe_run(feed, (7,1,7),(7,2,7),(7,2,6))
    s.pipe_run(feed, (8,2,6),(8,2,4),(8,3,4),(8,3,3))
    s.pipe_run(feed, (10,2,6),(10,2,3),(9,2,3))
    s.pipe_run(feed, (9,2,6),(9,2,9),(13,2,9),(13,2,8))
    s.pipe_run("铁锭回收管", (8,1,3),(8,1,1),(10,1,1))
    s.pipe_run("丹药回收管", (15,1,6),(15,1,8))
    s.endpoint("receiver",(2,1,3),"S","extract")
    s.endpoint("garden",(5,1,8),"N","extract")
    s.endpoint("fuelstock",(7,1,8),"N","extract")
    s.endpoint("smelt",(8,2,3),"U","store")
    s.endpoint("coal",(8,2,3),"E","store")
    s.endpoint("drug",(12,2,6),"W","store")
    s.endpoint("stone",(13,2,7),"S","store")
    s.endpoint("ingots",(8,2,3),"D","extract")
    s.endpoint("metalbin",(11,1,1),"W","store")
    s.endpoint("pills",(14,1,6),"E","extract")
    s.endpoint("pillbin",(15,1,9),"N","store")
    s.route("田边药桶 → 丹炉进药口", "garden", "drug", "聚灵叶、凝露花")
    s.route("收阵 → 高炉顶面", "receiver", "smelt", "粗铁")
    s.route("收阵 → 丹炉进药口", "receiver", "drug", "聚灵叶、凝露花")
    s.route("燃料桶 → 高炉东面", "fuelstock", "coal", "木炭")
    s.route("燃料桶 → 丹炉灵石口", "fuelstock", "stone", "下品灵石")
    s.route("高炉底面 → 铁锭桶", "ingots", "metalbin", "铁锭")
    s.route("出丹口 → 成丹桶", "pills", "pillbin", "四档品质的成丹")
    return s


def mine():
    s = Sheet("mine", "矿场", (17, 5, 10), (0,20,0))
    s.array_pad(11,4,"W")
    s.aisle((11,1,2), "发阵检修与补充灵石的位置")
    eye = (3,0,4)
    s.put(eye,"eye",note="在天然铁矿眼上定位机架。这里的世界坐标用来演示相对摆位。")
    layout = json.loads((DATA/"production/rules.json").read_text())["layouts"]["mine"]
    for x,y,z,part in layout:
        p = offset(eye,(x,y,z))
        s.put(p,part,face="N" if part in ("mine_station","mine_head","mine_outlet","mine_beam") else "")
        assert p[0]//16 == eye[0]//16 and p[2]//16 == eye[2]//16
    s.aisle((2,1,2), "矿站控制器操作位")
    s.aisle((3,1,3),"门架中央通道")
    s.clear((4,1,3),"出矿口下方留空，本图从它的北面取货。")
    s.garden(7,8,(5,1,7),(3,1,6))
    s.put((6,1,2),"stand")
    net = "矿场装运管网"
    s.pipe_run(net,(4,2,2),(7,2,2),(7,1,2),(8,1,2),(8,1,4),(9,1,4))
    s.pipe_run(net,(6,1,7),(8,1,7),(8,1,4))
    s.endpoint("ore",(4,2,3),"N","extract")
    s.endpoint("herb",(5,1,7),"E","extract")
    s.endpoint("sender",(10,1,4),"W","store")
    s.route("出矿口 → 托运匣", "ore","sender","粗铁")
    s.route("田边药桶 → 托运匣", "herb","sender","聚灵叶、凝露花")
    s.put((16, 1, 4), "barrel", label="灵石补给桶")
    s.pipe_run("发阵灵石补给管网", (13, 1, 4), (15, 1, 4))
    s.endpoint("stone_stock", (16, 1, 4), "W", "extract")
    s.endpoint("array_fuel", (12, 1, 4), "E", "store")
    s.route("灵石补给桶 → 发阵灵石接口", "stone_stock", "array_fuel", "灵石")
    return s


def build():
    home, quarry = workshop(), mine()
    start, end = offset(quarry.origin,quarry.array), offset(home.origin,home.array)
    assert offset(start,(256,0,0)) == end
    return {"parts":PARTS, "sheets":{"home":home.finish(),"mine":quarry.finish()}, "link":{"start":start,"end":end}}


def array_layout(data):
    parts = {key: value["name"] for key, value in ARRAY_ART["parts"].items()}
    drawing_roles = {value: key for key, value in ARRAY_SHEET_PARTS.items()}
    ends = {}
    rules = array_cells()
    for role, name in (("send", "mine"), ("receive", "home")):
        sheet = data["sheets"][name]
        center = sheet["center"]
        cells = []
        for pos, cell in sheet["cells"]:
            if cell["t"] in drawing_roles:
                part = drawing_roles[cell["t"]]
                local = [value - origin for value, origin in zip(pos, center, strict=True)]
                allowed = rules[tuple(local)]
                assert part in allowed
                cells.append({"pos": local, "part": part, "face": cell.get("face", ""), "allowed": allowed})
        assert {tuple(cell["pos"]) for cell in cells} == set(rules)
        ends[role] = {"cells": cells, "world": offset(sheet["origin"], center)}
    return {"parts": parts, "ends": ends}


def script_bounds(html, marker):
    start = html.index(marker) + len(marker)
    return start, html.index("</script>", start)


def json_payload(data):
    return json.dumps(data, ensure_ascii=False, separators=(",", ":")).replace("<", "\\u003c")


def update_page(path, scripts, check):
    html = updated = path.read_text()
    for marker, content in scripts.items():
        start, end = script_bounds(updated, marker)
        updated = updated[:start] + content + updated[end:]
    if check and html != updated:
        raise SystemExit(f"{path.name} differs from its inputs. Run blueprint.py.")
    if not check and html != updated:
        path.write_text(updated)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check",action="store_true")
    args=parser.parse_args()
    data=build()
    update_page(HERE / "index.html", {
        '<script type="application/json" id="blueprint-data">': json_payload(data),
    }, args.check)
    scripts = {
        '<script type="application/json" id="array-layout">': json_payload(array_layout(data)),
        '<script type="application/json" id="array-models">': json_payload({
            key: part["boxes"] for key, part in ARRAY_ART["parts"].items()
        }),
    }
    update_page(HERE / "models.html", scripts, args.check)
    models = (HERE / "models.html").read_text()
    for script_id in ("model-geometry", "model-renderer"):
        marker = f'<script id="{script_id}">'
        start, end = script_bounds(models, marker)
        scripts[marker] = models[start:end]
    update_page(HERE / "array.html", scripts, args.check)
    for key,s in data["sheets"].items():
        pipes=sum(c["t"] == "pipe" for _,c in s["cells"])
        interfaces=sum(c["t"] == "interface" for _,c in s["cells"])
        print(f"{key}: {pipes} pipes, {interfaces} configurable interfaces, {len(s['routes'])} local deliveries")
    print(f"Long-distance link {data['link']['start']} -> {data['link']['end']}")


if __name__=="__main__":
    main()
