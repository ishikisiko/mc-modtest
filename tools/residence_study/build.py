"""把六张独立院宅图纸与分包中的旧宅放在同一个可取样的查看器里。"""

import argparse
import hashlib
import json
from pathlib import Path
import shutil

from tools.wilderness_landmarks.preview import Resources

from . import chitao, donghuang, library_bridge, shanlang, water_courts, workshop_courts, yantai
from .craft import DIRT, GRASS
from .island import island
from .models import Models, original
from .parcels import proposals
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


def check_pack(folder):
    manifest, = folder.rglob("bundle.json")
    data = json.loads(manifest.read_bytes())
    for part in ("core", "blocks", "art", "world"):
        resource = "yuanxian-"+data["version"]+".jar" if part == "core" else part+".zip"
        path, = folder.rglob(resource)
        if hashlib.sha256(path.read_bytes()).hexdigest() != data["parts"][part]["sha256"]:
            raise ValueError(("输入分包摘要不符", path))
    return data["version"]


def drawing(models, review, name, ident, new, entry_y=0):
    # 铺在整块台基和室内地板下面的是底土，避免草面被埋在房子里。
    for (x, y, z), state in new.blocks.items():
        if state == GRASS:
            cover = new.blocks.get((x, y+1, z))
            if cover and review.boxes(cover) == [CUBE]:
                new.blocks[x, y, z] = DIRT
    stops = review.check(new, entry_y)
    after, counts = models.scene(new.blocks, new.roof, new.trees)
    audit = models.audit(counts)
    if audit["mixed"] or audit["detail"] or not audit["shared"]:
        raise ValueError(("有不合适的用料", name, audit))
    return dict(id=ident, name=name, size=[new.width, new.depth], entry=new.entry,
                idea=new.idea, views=new.views, stops=stops, after=after, design=audit)


def study(resources, version):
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
    plan = next(t for t in towns if t["id"] == "donghuang")
    ward = drawing(models, review, "东荒宅地试排", "donghuang", donghuang.build(plan), plan["step"])
    print(ward["name"], "标注站位", len(ward["stops"]))
    return dict(version=version, houses=houses, island=terrain, towns=towns, ward=ward, **models.encode())


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--bundle", type=Path, required=True)
    ap.add_argument("--out", type=Path, required=True)
    args = ap.parse_args()
    version = check_pack(args.bundle)
    data = study(Resources(args.bundle, None), version)
    args.out.mkdir(exist_ok=True, parents=True)
    script = "const STUDY = " + json.dumps(data, separators=(",", ":"), ensure_ascii=False) + ";\n"
    (args.out / "model.js").write_text(script, encoding="utf-8")
    for name in ("index.html", "view.js", "layout.css"):
        shutil.copyfile(HERE / name, args.out / name)
    for name in ("three.min.js", "OrbitControls.js"):
        shutil.copyfile(HERE.parent / "web" / name, args.out / name)


if __name__ == "__main__":
    main()
