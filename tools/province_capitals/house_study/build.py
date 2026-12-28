"""把七城旧屋图纸与 0.246.0 分包里的原件放到同一机位。仅向指定的预览目录写文件。"""

import argparse
import json
import shutil
from collections import Counter
from pathlib import Path

from tools.province_capitals.gate_study.fittings import Fittings
from tools.province_capitals.web_review.export import export_city, texture
from tools.residence_study.build import check_pack
from tools.residence_study.city import CityFittings
from tools.wilderness_landmarks.preview import Resources

from ..renovation.houses.construction import design
from ..renovation.houses.sites import REGIONS
from . import TOOLS
from .review import Survey
from .sights import town_sites
from .views import HouseModels, halls, sheet

HERE = Path(__file__).resolve().parent


class Town(CityFittings):
    """同一份城市底图，单独保留本轮实际变化的原格和新格。"""

    def __init__(self, resources, edits):
        Fittings.__init__(self, resources.vanilla, {}, resources)
        self.kit = HouseModels(resources)
        self.components = {}
        self.edits = edits
        self.layers = {}

    def export(self, volume, origin, out, slug):
        for pos in self.edits:
            self.cells.pop(pos, None)
            volume[pos] = 0
        self.kit.trim_sign_sheet()
        for state, index in self.components.items():
            self.models[state] = self.faces(index)
        base = Fittings.export(self, volume, origin, out, slug)
        for key, column in (("before", 0), ("after", 1)):
            blocks = {p: pair[column] for p, pair in self.edits.items() if pair[column]}
            self.cells = {(x, y, z): m for x, y, z, m in self.kit.placements(blocks)}
            self.kit.trim_sign_sheet()
            self.models = {m: self.faces(m) for m in set(self.cells.values())}
            self.layers[key] = Fittings.export(self, volume, origin, out, slug + "-" + key)
        return base


def town(resources, source, edits, out):
    fittings = Town(resources, edits)
    info = export_city(resources, resources.vanilla, source.binding, out, tile_size=64, fittings=fittings)
    if not all(info[k] for k in ("street", "landmarkCells", "gates", "fittings")):
        raise ValueError(("整城缺少街市、地标、门或街坊构件", source.city["region_id"]))
    return {**info, **fittings.layers}


def save(out, file, data, variable=None):
    raw = json.dumps(data, ensure_ascii=False, separators=(",", ":"))
    if variable:
        raw = "const " + variable + " = " + raw + ";"
    (out / file).write_text(raw + "\n", encoding="utf-8")


def assets(out, whole):
    for pattern in ("*.html", "*.js", "*.css"):
        for path in HERE.glob(pattern):
            if whole or path.stem != "town":
                shutil.copyfile(path, out / path.name)
    shared = [TOOLS / "web/three.min.js", TOOLS / "web/OrbitControls.js"]
    if whole:
        shared.extend([HERE.parent / "web_review/viewer.js", HERE.parent / "gate_study/doors.js"])
    for path in shared:
        shutil.copyfile(path, out / path.name)


def build(bundle, out, regions, *, whole=True):
    version = check_pack(bundle)
    resources = Resources(bundle, None)
    refs = json.loads(resources.read("data/yuanxian/worldplan/frozen_v11.json"))["capitals"]["bundles"]
    bindings = {row["region_id"]: row for row in refs}
    models = HouseModels(resources)
    out.mkdir(parents=True, exist_ok=True)
    cities = {}
    review = {}
    views = {}
    for region in regions:
        source = Survey(resources, bindings[region])
        drafts, writes = design(source.city, source.read, models.wares(region), resources)
        edits = {
            pos: (source.read(*pos), state if state != "minecraft:air" else None)
            for pos, state in writes.items()
        }
        targets = source.routes(writes, drafts)
        rows = [sheet(models, h) for h in drafts]
        # 分阁的庭院和各楼层取自同一张施工图；统计占地和方块时只计整院。
        (compound,) = (h for h in drafts if h.key == "qianji")
        for hall in halls(compound):
            rows.append({**sheet(models, hall), "partOf": compound.key})
        cities[region] = {"name": source.city["display_name"], "size": source.city["size"], "buildings": rows}
        review[region] = {
            "version": version,
            "source": source.binding["bundle_sha256"],
            "tiles": len(source.city["tiles"]),
            "routes": targets,
            "edits": len(edits),
            "byRole": Counter(h.role for h in drafts),
            "branchHalls": len(compound.rooms),
            "branchStoreys": sum(len(room["levels"]) for room in compound.rooms),
            "replacedBranchRoofCells": len(compound.before_roof),
            "replacedCourtyardRoofCells": sum(len(h.before_roof) for h in drafts if h.role == "courtyard"),
            "furnishingCells": sum(len(h.furnishings) for h in drafts),
            "replacedRoofStairs": sum("_stairs[" in h.original[p] for h in drafts for p in h.before_roof),
        }
        print(region, len(rows), "个视图，改动", len(edits), "格，通路目标", targets, flush=True)
        if whole:
            info = town(resources, source, edits, out)
            info["buildings"] = town_sites(rows, source, edits)
            views[region] = info
        del source
    save(out, "models.js", {"version": version, "cities": cities, "towns": whole, **models.encode()}, "BOOK")
    save(out, "review.json", review)
    if whole:
        save(out, "towns.js", {"version": version, "cities": views}, "TOWNS")
        for block, name in (("manor_town_forged_iron", "iron"), ("manor_town_chestnut_frame", "plank")):
            texture("yuanxian:" + block, resources, resources.vanilla, 64).save(out / f"current-{name}.png")
    assets(out, whole)


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--bundle", type=Path, required=True)
    ap.add_argument("--out", type=Path, required=True)
    ap.add_argument("--regions", nargs="+", choices=REGIONS, default=REGIONS)
    ap.add_argument("--houses-only", action="store_true", help="只检查和导出单体，不导出周围城镇")
    args = ap.parse_args()
    build(args.bundle, args.out, args.regions, whole=not args.houses_only)


if __name__ == "__main__":
    main()
