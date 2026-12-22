"""从已校验的行尸和骸弓成品生成选款图鉴与动作分解。"""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path

from PIL import Image, ImageDraw

from tools.beastgen.build import paths
from tools.beastgen.preview import Beast, CAMS, Frame, Mesh, fit_frame, render
from tools.beastgen.undead import appearance
from tools.combat_preview.sheets import font
from tools.gen_undead_roster import ROOT, variants

URL = "https://assets.ishiki333hhh.win/previews/undead-selected-20261222"


def render_views(beast, family, out):
    # Keep the same camera, zoom and lighting when switching levels.
    near = beast.quads()
    distant = Mesh(beast.model, beast.mesh.tex, beast.mesh.glow, scale=beast.model.scale, far=True)
    far = distant.world(beast.mats())
    direction = (-.28 if family == "corpse" else .29, .12, -1)
    frame = fit_frame(near + far, direction, 260, 300, margin=1.1, ss=2)
    render(near, frame).save(out / f"{beast.name}.png")
    render(far, frame).save(out / f"{beast.name}_far.png")
    views = [{"label": "远景模型放大", "file": f"{beast.name}_far.png"}]
    for camera, label, angle in [("front", "正面", CAMS["front"][0]), ("side", "侧面", CAMS["side"][0]),
                                 ("back", "背面", (0, .1, 1))]:
        filename = f"{beast.name}_{camera}.png"
        render(near, fit_frame(near, angle, 260, 300, margin=1.1, ss=2)).save(out / filename)
        views.append({"label": label, "file": filename})
    detail = Image.new("RGB", (520, 260))
    for i, angle in enumerate([CAMS["front"][0], CAMS["q_front"][0]]):
        face = Frame(angle, 260, 260, 380, (0, 1.78, 0), ss=2)
        detail.paste(render(near, face, ground=False), (i*260, 0))
    detail.save(out / f"{beast.name}_detail.png")
    return {"views": views, "near_triangles": 2*len(near), "far_triangles": 2*len(far),
            "far_distance": beast.model.surface["far_distance"]}


def render_move(beast, move, out):
    name = move["animation"]
    shooting = move["mode"] == "arrow"
    angle = (.79, .15, -.9) if shooting else (-.55, .23, -1)
    stages = [("瞄准" if shooting else "起手", move["turn_lock_tick"])]
    stages.extend(("放箭" if shooting else "出招", tick) for tick in move["strike_ticks"])
    stages.append(("收招", move["strike_ticks"][-1]+6))
    frames = []
    for stage, tick in stages:
        filename = f"{beast.name}_{name}_{tick}.png"
        posed = beast.quads(name, tick / 20)
        render(posed, fit_frame(posed, angle, 300, 300, ss=2)).save(out / filename)
        frames.append({"stage": stage, "tick": tick, "file": filename})
    return {"name": move["name"], "counter": move["counter"], "frames": frames}


def card(variant, out, stills_only):
    name = variant["id"]
    beast = Beast(name)
    if beast.stale:
        raise ValueError("请先用 beastgen 重新生成：" + ", ".join(beast.stale))
    info = {key: variant[key] for key in ("id", "name", "region_name", "region", "family", "habitat")}
    info.update(appearance()["variants"][name])
    info.update(render_views(beast, variant["family"], out))
    info["moves"] = [] if stills_only else [render_move(beast, move, out) for move in variant["moves"]]
    files = paths(name)
    files["surface"] = files["model"].with_name(name + "_surface.json")
    for key in ("surface", "animations", "model", "texture", "glow"):
        info[key.removesuffix("s") + "_sha256"] = hashlib.sha256(files[key].read_bytes()).hexdigest()
    return info


def contact_sheet(cards, out):
    sheet = Image.new("RGB", (1560, 1032), (224, 226, 222))
    draw = ImageDraw.Draw(sheet)
    for side, family in enumerate(("corpse", "archer")):
        for i, item in enumerate(c for c in cards if c["family"] == family):
            x, y = (i % 3)*260 + side*780, (i // 3)*344
            with Image.open(out / (item["id"] + ".png")) as image:
                sheet.paste(image, (x, y))
            draw.text((x+8, y+305), item["name"], font=font(17), fill=(28, 35, 31))
            label = f"{item['region_name']} · {item['slot']} {item['design']}"
            draw.text((x+8, y+326), label, font=font(12), fill=(68, 75, 70))
    sheet.save(out / "contact.png")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, default=ROOT / "reports/undead-roster/preview")
    parser.add_argument("--url", default=URL)
    parser.add_argument("--stills-only", action="store_true")
    args = parser.parse_args()
    out = args.out
    out.mkdir(parents=True, exist_ok=True)
    cards = [card(variant, out, args.stills_only) for variant in variants()]
    contact_sheet(cards, out)
    template = Path(__file__).with_name("preview.html").read_text(encoding="utf-8")
    html = template.replace("__ASSET_URL__", json.dumps(args.url.rstrip("/")))
    html = html.replace("__CARDS__", json.dumps(cards, ensure_ascii=False))
    (out / "index.html").write_text(html, encoding="utf-8")
    (out / "manifest.json").write_text(json.dumps(cards, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(out / "index.html")


if __name__ == "__main__":
    main()
