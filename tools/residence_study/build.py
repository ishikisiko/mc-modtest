"""把六套住宅和七处街坊的改稿与分包里的现状放在同一位置对照。"""

import argparse
import hashlib
import json
from pathlib import Path
import shutil

from tools.wilderness_landmarks.preview import Resources
from tools.province_capitals.web_review.export import texture

from . import chitao, library_bridge, shanlang, water_courts, workshop_courts, yantai
from . import beiyuan, donghai, donghuang, lingyue, moyu, nanjiang, ximo
from .craft import DIRT, GRASS
from .city import whole_town
from .island import island
from .models import Models, original
from .parcels import proposals
from .plots import read_plot
from .review import CUBE, Review


HERE = Path(__file__).resolve().parent
PLANS = {
    "water_courts": water_courts.build,
    "library_bridge": library_bridge.build,
    "workshop_courts": workshop_courts.build,
    "shanlang": shanlang.build,
    "chitao": chitao.build,
    "yantai": yantai.build,
}
WARDS = {
    "donghuang": donghuang.build,
    "lingyue": lingyue.build,
    "beiyuan": beiyuan.build,
    "donghai": donghai.build,
    "ximo": ximo.build,
    "nanjiang": nanjiang.build,
    "moyu": moyu.build,
}


def check_pack(folder):
    manifest, = folder.rglob("bundle.json")
    data = json.loads(manifest.read_bytes())
    for part in ("core", "blocks", "art", "world"):
        resource = "yuanxian-"+data["version"]+".jar" if part == "core" else part+".zip"
        path, = folder.rglob(resource)
        if hashlib.sha256(path.read_bytes()).hexdigest() != data["parts"][part]["sha256"]:
            raise ValueError(("输入分包摘要不符", path))
    return data["version"]


def drawing(models, review, name, ident, new, *, plot=None):
    # 铺在整块台基和室内地板下面的是底土，避免草面被埋在房子里。
    for (x, y, z), state in new.blocks.items():
        if state == GRASS:
            cover = new.blocks.get((x, y+1, z))
            if cover and review.boxes(cover) == [CUBE]:
                new.blocks[x, y, z] = DIRT
    stops = review.check(new, plot=plot)
    blocks = new.blocks if plot is None else new.blocks | plot.approach
    after, counts = models.scene(blocks, new.roof, new.trees)
    audit = models.audit(counts)
    if audit["mixed"] or audit["detail"] or not audit["shared"]:
        raise ValueError(("有不合适的用料", name, audit))
    return dict(id=ident, name=name, size=[new.width, new.depth], entry=new.entry,
                idea=new.idea, views=new.views, stops=stops, after=after, design=audit)


def study(resources, version, out):
    models = Models(resources)
    review = Review(models)
    houses = []
    catalog = json.loads(resources.read("data/yuanxian/housing/catalog.json"))
    for info in catalog["houses"]:
        if info["role"] != "player":
            continue
        old = original(resources, info)
        draft = PLANS[info["id"]](info)
        home = drawing(models, review, info["name"], info["id"], draft)
        before, old_counts = models.scene(old)
        home.update(before=before, current=models.audit(old_counts))
        houses.append(home)
        print(home["name"], "标注站位", len(home["stops"]), "原稿", home["current"]["mixed"],
              "格地表贴图细部，新稿", home["design"]["mixed"], flush=True)
    if {h["id"] for h in houses} != set(PLANS):
        raise ValueError("与选房目录不一致")
    terrain, _ = models.scene(island())
    towns = proposals(resources)
    cities = {}
    for plan in towns:
        region = plan["id"]
        plot = read_plot(resources, plan)
        draft = WARDS[region](plan, models.wares(region))
        plot.finish(draft)
        ward = drawing(models, review, plan["city"], region, draft, plot=plot)
        ward["before"], _ = models.scene(plot.original | plot.approach)
        ward["homes"] = sum("_bed[" in state and "part=foot" in state for state in draft.blocks.values())
        plan["roof"] = sorted({(x, z) for x, _, z in draft.roof})
        plan["floorMap"] = models.floor_map(draft.reserve_floor)
        plan["reserveNote"] = draft.reserve_note
        plan["ward"] = ward
        cities[region] = whole_town(resources, plan, plot, draft, out)
        print(plan["name"], "民居", ward["homes"], "标注站位", len(ward["stops"]),
              "预留", len(plot.reserved), "整城切片", cities[region]["tiles"], flush=True)
    for block, name in (("manor_town_forged_iron", "iron"), ("manor_town_chestnut_frame", "plank")):
        texture("yuanxian:"+block, resources, resources.vanilla, 64).save(out/f"current-{name}.png")
    catalog = dict(version=version, cities=cities)
    (out / "cities.js").write_text("const CAPITALS = "+json.dumps(catalog, ensure_ascii=False)+";\n",
                                   encoding="utf-8")
    return dict(version=version, houses=houses, island=terrain, towns=towns, **models.encode())


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--bundle", type=Path, required=True)
    ap.add_argument("--out", type=Path, required=True)
    args = ap.parse_args()
    version = check_pack(args.bundle)
    args.out.mkdir(exist_ok=True, parents=True)
    data = study(Resources(args.bundle, None), version, args.out)
    script = "const STUDY = " + json.dumps(data, separators=(",", ":"), ensure_ascii=False) + ";\n"
    (args.out / "model.js").write_text(script, encoding="utf-8")
    for name in ("index.html", "view.js", "layout.css", "city.html", "city.js", "city.css", "sun.js"):
        shutil.copyfile(HERE / name, args.out / name)
    capitals = HERE.parent / "province_capitals"
    shutil.copyfile(capitals / "web_review/viewer.js", args.out / "viewer.js")
    shutil.copyfile(capitals / "gate_study/doors.js", args.out / "doors.js")
    for name in ("three.min.js", "OrbitControls.js"):
        shutil.copyfile(HERE.parent / "web" / name, args.out / name)


if __name__ == "__main__":
    main()
