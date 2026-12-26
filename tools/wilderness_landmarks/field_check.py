"""起一台专用服务器生成野外小结构，把存档里的方块与模板逐格核对。

python3 -m tools.wilderness_landmarks.field_check 工作目录 --server 已安装的 NeoForge 目录 --bundle 分包目录 --mods 依赖.jar ...
"""
import argparse
from collections import Counter
import json
from math import floor
from pathlib import Path
import re
import shutil
import subprocess
import threading
import time

from tools.yunshan.natural_terrain import decode_section, read_region, section_state

from tools.architecture_kit.catalogue import FACINGS

MARGIN = 12
ROTATIONS = {"NONE": 0, "CLOCKWISE_90": 1, "CLOCKWISE_180": 2, "COUNTERCLOCKWISE_90": 3}
SOFT = re.compile(r"air|water|lava|grass$|fern|flower|kelp|seagrass|vine|_sapling|snow\[|snow$|torch|leaves")


class Server:
    def __init__(self, root, java, memory):
        self.lines, self.seen = [], threading.Condition()
        self.process = subprocess.Popen(
            [java, f"-Xmx{memory}", f"@{next((root / 'libraries').rglob('unix_args.txt')).relative_to(root)}", "nogui"],
            cwd=root, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors="replace")
        threading.Thread(target=self.read, daemon=True).start()

    def read(self):
        for line in self.process.stdout:
            with self.seen:
                self.lines.append(line.rstrip())
                self.seen.notify_all()
        with self.seen:
            self.seen.notify_all()

    def say(self, command):
        self.process.stdin.write(command + "\n")
        self.process.stdin.flush()

    def wait(self, pattern, seconds, start=0):
        until = time.time() + seconds
        with self.seen:
            while True:
                for n in range(start, len(self.lines)):
                    if found := re.search(pattern, self.lines[n]):
                        return n, found
                start = len(self.lines)
                left = until - time.time()
                if left <= 0 or self.process.poll() is not None:
                    raise RuntimeError(f"服务器没有给出预期输出：{pattern}\n" + "\n".join(self.lines[-25:]))
                self.seen.wait(min(left, 5))


def prepare(args):
    root = args.work / "server"
    shutil.rmtree(root, ignore_errors=True)
    shutil.copytree(args.server, root, symlinks=True)
    shutil.copytree(args.bundle, root, dirs_exist_ok=True)
    (root / "mods").mkdir(exist_ok=True)
    for mod in args.mods:
        shutil.copy(mod, root / "mods")
    (root / "eula.txt").write_text("eula=true\n")
    (root / "server.properties").write_text(
        f"level-seed={args.seed}\nlevel-type={args.preset.replace(':', chr(92) + ':')}\nonline-mode=false\nspawn-protection=0\n"
        "view-distance=2\nsimulation-distance=2\nmax-tick-time=-1\nspawn-monsters=false\nserver-port=25599\n")
    if args.world:
        # 选址冻结在 level.dat 里，区块留给新版本重新生成。
        (root / "world").mkdir()
        shutil.copy(args.world / "level.dat", root / "world")
        shutil.copytree(args.world / "data", root / "world/data")
    return root


def generate(args, root):
    """加载每座结构连同四周的区块并存盘，返回规划清单。"""
    begin = time.time()
    server = Server(root, args.java, args.memory)
    try:
        server.wait(r"Done \(", 1500)
        print(f"服务器就绪 {time.time()-begin:.0f} 秒", flush=True)
        server.say("yuanxian worldplan landmarks")
        _, found = server.wait(r'(\{"seed".*\})\s*$', 300)
        plan = json.loads(found.group(1))
        sites = [s for s in plan["sites"] if not args.only or s["structure"] in args.only]
        if not args.all:
            first = {}
            for site in sites:
                first.setdefault(site["structure"], site)
            sites = list(first.values())
        plan["checked"] = sites
        for site in sites:
            x, _, z = site["origin"]
            box = f"{x-MARGIN} {z-MARGIN} {x+15+MARGIN} {z+15+MARGIN}"
            mark = len(server.lines)
            server.say(f"forceload add {box}")
            server.wait(r"force loaded|No chunks were marked|to be force", 60, mark)
            for _ in range(180):
                mark = len(server.lines)
                corners = " ".join(f"if loaded {a} 64 {b}" for a in (x-MARGIN, x+15+MARGIN) for b in (z-MARGIN, z+15+MARGIN))
                server.say(f"execute {corners} run say READY {site['id']}")
                server.say("say PING")
                server.wait(r"PING", 300, mark)
                if any("READY " + site["id"] in line for line in server.lines[mark:]):
                    break
                time.sleep(1)
            else:
                raise RuntimeError("区块没有加载完 " + site["id"])
            server.say(f"forceload remove {box}")
        print(f"{len(sites)} 处已生成 {time.time()-begin:.0f} 秒", flush=True)
        mark = len(server.lines)
        server.say("save-all flush")
        server.wait(r"Saved the game", 600, mark)
        server.say("stop")
        server.process.wait(300)
    finally:
        if server.process.poll() is None:
            server.process.kill()
        (args.work / "server.log").write_text("\n".join(server.lines))
    return plan


class World:
    def __init__(self, folder):
        self.folder, self.regions, self.sections = folder, {}, {}

    def __call__(self, x, y, z):
        key = x >> 4, y >> 4, z >> 4
        if key not in self.sections:
            region = key[0] >> 5, key[2] >> 5
            if region not in self.regions:
                self.regions[region] = read_region(self.folder / f"r.{region[0]}.{region[1]}.mca")[0]
            chunk = self.regions[region][key[0] & 31, key[2] & 31]
            if chunk["Status"] != "minecraft:full":
                raise ValueError(("区块未完成", key))
            section = next((s for s in chunk["sections"] if s["Y"] == key[1]), None)
            self.sections[key] = section and decode_section(section)
        return section_state(self.sections[key], x & 15, y & 15, z & 15)


def parse(state):
    name, _, raw = state.rstrip("]").partition("[")
    return name, dict(p.split("=") for p in raw.split(",") if p)


def turned(state, quarter):
    name, values = parse(state)
    if values.get("facing") in FACINGS:
        values["facing"] = FACINGS[(FACINGS.index(values["facing"]) + quarter) % 4]
    if name.endswith("_sign"):
        values["rotation"] = str((int(values["rotation"]) + 4*quarter) % 16)
    if quarter % 2 and values.get("axis") in ("x", "z"):
        values["axis"] = "z" if values["axis"] == "x" else "x"
    if name == "minecraft:vine":
        rotated = {FACINGS[(i + quarter) % 4]: values[side] for i, side in enumerate(FACINGS)}
        values.update(rotated)
    return name, values


def compare(site, form, world, inscriptions=None):
    """返回不一致的格子、水下构件的含水统计和四周实景。"""
    w, d = form["size"]
    quarter = ROTATIONS[site["rotation"]]
    ox, oy, oz = site["origin"]
    place = [lambda x, z: (x, z), lambda x, z: (d-1-z, x), lambda x, z: (w-1-x, d-1-z), lambda x, z: (z, w-1-x)][quarter]
    wrong, wet, own = [], Counter(), set()
    edits = {(x, y, z): s for x, y, z, s in inscriptions[site["inscription"]]} if "inscription" in site else {}
    for x, y, z, index in form["blocks"]:
        a, b = place(x, z)
        own.add((a, y, b))
        expected = edits.get((x, y, z), form["palette"][index])
        name, values = turned(expected, quarter)
        actual, now = parse(world(ox+a, oy+y, oz+b))
        if "_wet_" in name:
            if actual != name:
                # 桩脚插在岸土里的部分沿用原有泥土。
                wet["埋在土里" if not SOFT.search(actual) else "缺失"] += 1
                if SOFT.search(actual):
                    wrong.append([x, y, z, name, actual])
                continue
            wet["含水" if now["waterlogged"] == "true" else "不含水"] += 1
        same = actual == name or name == "minecraft:air" and actual == "minecraft:cave_air"
        if not same or any(now.get(k) != v for k, v in values.items()):
            wrong.append([x, y, z, expected, world(ox+a, oy+y, oz+b)])
    hanging = []
    for x, y, z, _ in form["footings"]:
        a, b = place(x, z)
        # 沿桩身往下走，离开桩身后的第一格须是河床或岸土。
        low = next(n for n in range(1, 32) if not world(ox+a, oy+y-n, oz+b).startswith(("yuanxian:wayside_", "yuanxian:building_")))
        bed = world(ox+a, oy+y-low, oz+b)
        if SOFT.search(parse(bed)[0]):
            hanging.append([x, y-low, z, bed])
    # 陆上占地的地面须是实的，天然洞口要补平。
    pits = [[x, z] for z, row in enumerate(form["surface"]) for x, s in enumerate(row) if form["terrain"] == "land"
            for a, b in [place(x, z)] if (a, s-1, b) not in own and SOFT.search(parse(world(ox+a, oy+s-1, oz+b))[0])]
    # 索道两站门外两格须是平地，脚下实、身前空。
    for x0, z0, x1, z1, y in form["landings"]:
        for x in ((-2, -1) if x0 == 0 else (x1+1, x1+2)):
            for z in range(z0, z1+1):
                a, b = place(x, z)
                ground, *room = [SOFT.search(parse(world(ox+a, oy+y+h, oz+b))[0]) for h in (-1, 0, 1)]
                if ground or not all(room):
                    pits.append([x, z])
    # 载台从下站滑到上站，途中除了自家构件不能有别的方块。
    if "lift_low_center" in form["markers"]:
        low, high = (form["markers"][k] for k in ("lift_low_center", "lift_high_center"))
        steps, swept = 8*(high[1]-low[1]), set()
        for n in range(steps+1):
            x, y, z = (a+(b-a)*n/steps for a, b in zip(low, high))
            swept |= {(u, h, v) for u in range(floor(x-.99), floor(x+1.99)+1) for v in range(floor(z-.99), floor(z+1.99)+1)
                      for h in range(floor(y-.25), floor(y+2.05)+1)}
        for x, y, z in sorted(swept):
            a, b = place(x, z)
            state = world(ox+a, oy+y, oz+b)
            if (a, y, b) not in own and parse(state)[0] not in ("minecraft:air", "minecraft:cave_air"):
                wrong.append([x, y, z, "载台行程", state])
    around = {}
    sx, sz = (d, w) if quarter % 2 else (w, d)
    top = max(b[1] for b in form["blocks"]) + 2
    names = {}
    rows = []
    for u in range(-MARGIN, sx+MARGIN):
        for v in range(-MARGIN, sz+MARGIN):
            for h in range(-12, top+1):
                state = world(ox+u, oy+h, oz+v)
                if state != "minecraft:air":
                    around[u, h, v] = state
    for (u, h, v), state in around.items():
        # 被整块包住的泥土看不见，不进实景。
        near = [around.get(p, "minecraft:air") for p in ((u+1, h, v), (u-1, h, v), (u, h, v+1), (u, h, v-1), (u, h+1, v))]
        if any(n == "minecraft:air" or SOFT.search(parse(n)[0]) or n.startswith(("yuanxian:wayside_", "yuanxian:building_")) for n in near):
            rows.append([u, h, v, names.setdefault(state, len(names)), int((u, h, v) not in own)])
    return dict(id=site["id"], structure=site["structure"], cells=len(form["blocks"]), wrong=wrong, wet=dict(wet), hanging=hanging, pits=pits,
                size=[sx, sz], entrance=site["entrance"], origin=site["origin"], rotation=site["rotation"],
                scene=dict(palette=list(names), blocks=rows))


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("work", type=Path)
    parser.add_argument("--server", type=Path)
    parser.add_argument("--bundle", type=Path)
    parser.add_argument("--mods", type=Path, nargs="*", default=[])
    parser.add_argument("--templates", type=Path, required=True, help="构建产出的 landmarks.json")
    parser.add_argument("--java", default="java")
    parser.add_argument("--memory", default="4g")
    parser.add_argument("--seed", default="0")
    parser.add_argument("--preset", default="yuanxian:cultivation_small")
    parser.add_argument("--only", nargs="*", default=[])
    parser.add_argument("--all", action="store_true", help="核对规划里的全部落点，默认每种一处")
    parser.add_argument("--world", type=Path, help="沿用另一份存档的选址，只重新生成区块；造型模板没变时可用")
    parser.add_argument("--reuse", action="store_true", help="只重读已有存档")
    args = parser.parse_args()
    args.work.mkdir(parents=True, exist_ok=True)
    saved = args.work / "plan.json"
    if not args.reuse:
        saved.write_text(json.dumps(generate(args, prepare(args)), ensure_ascii=False))
    plan = json.loads(saved.read_text())
    templates = json.loads(args.templates.read_text())
    forms = {f["id"]: f for f in templates["forms"]}
    world = World(args.work / "server/world/region")
    results = [compare(site, forms[site["structure"]], world, templates["inscriptions"]) for site in plan["checked"]]
    (args.work / "field.json").write_text(json.dumps(results, ensure_ascii=False, separators=(",", ":")))
    for r in results:
        print(r["id"], r["origin"], r["rotation"], f"{r['cells']} 格", f"不符 {len(r['wrong'])}", r["wet"], f"悬空桩脚 {len(r['hanging'])}", f"地面缺口 {len(r['pits'])}", r["wrong"][:3])
    print("规划", len(plan["sites"]), "处，缺位", plan["shortfalls"], "，核对", len(results), "处")
    return int(any(r["wrong"] or r["hanging"] or r["pits"] for r in results))


if __name__ == "__main__":
    raise SystemExit(main())
