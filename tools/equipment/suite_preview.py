"""按游戏读取的穿戴网格离线绘制整套装备。工作台图鉴和审阅图共用这里的读取。"""
from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

from .catalogue import ROOT
from .preview import TO_WORLD, bone_transforms, mannequin, rotation
from ..combat_preview import item_model as im

VIEWS = {"front": (0, .05, -1), "three-quarter": (-.7, .16, -1),
         "side": (-1, .05, 0), "back": (0, .05, 1)}
FONT = "/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc"


def designs(root=ROOT):
    return [{"id": "xuantie", "name": "玄铁"}, *json.loads((Path(root) / "equipment/immortal/sets.json").read_text())["sets"]]


def skirts(root, pose):
    """裙片挂在腰线、随大腿摆动，算法与游戏的 ImmortalSkirt 相同（这里只有不转身的姿势）。"""
    config = json.loads((Path(root) / "equipment/poses.json").read_text())
    bones = config["poses"][pose]["bones"]
    body = bone_transforms(pose, root)["body"]
    legs = [bones.get(name, {}) for name in ("right_leg", "left_leg")]
    right, left = (np.radians(leg.get("rotation", [0, 0, 0])[0]) for leg in legs)
    leg_y, leg_z = np.mean([leg.get("position", config["bones"]["right_leg"])[1:] for leg in legs], axis=0)
    waist = body[:3, :3] @ [0, 10.6, 0] + body[:3, 3]
    raised = -max(right, left)
    spread = max(0, raised * np.clip((raised - .6) / .5, 0, 1) * .9)      # 盘坐、骑乘时后片向后铺开
    out = {}
    for name, angle in (("skirt_front", min(0, right, left)), ("skirt_front_r", min(0, right)),
                        ("skirt_front_l", min(0, left)), ("skirt_back", max(spread, right, left))):
        depth = max(2.55, leg_z - waist[2] + 2.55) if name == "skirt_back" else min(-2.55, leg_z - waist[2] - 2.55)
        out[name] = im.affine(rotation([np.degrees(angle), 0, 0]),
                              [waist[0], min(waist[1], leg_y - 1.4) - 1.1 * abs(np.sin(angle)), waist[2] + depth])
    return out


def wearing(assets, set_id, profile="standard", pose="standing", root=ROOT):
    model = json.loads((assets / f"immortal_equipment/{set_id}.json").read_text())
    texture = np.asarray(Image.open(assets / model["texture"].split(":", 1)[1]).convert("RGBA"), float) / 255
    transforms = {**bone_transforms(pose, root), **skirts(root, pose)}
    quads = mannequin(profile, transforms)
    for surface in model["surfaces"]:
        if "light" in surface or surface["profile"] not in ("both", profile):
            continue
        matrix = TO_WORLD @ transforms[surface["bone"]]
        for row in surface["quads"]:
            corners = np.reshape(row[3:], (4, 5))
            quads.append(im.Quad(corners[:, :3] @ matrix[:3, :3].T + matrix[:3, 3], (corners[:, 3:] * 16).tolist(),
                                 texture, tag=surface["bone"]))
    return quads


def models(assets, out, views, pose, size=288):
    out.mkdir(parents=True, exist_ok=True)
    rows = designs()
    font = ImageFont.truetype(FONT, 18)
    contact = Image.new("RGB", (len(views)*size*2, (len(rows)+1)//2*(size+42)), "#ebe9e2")
    draw = ImageDraw.Draw(contact)
    for i, design in enumerate(rows):
        quads = wearing(assets, design["id"], pose=pose)
        x, y = (i % 2)*size*len(views), (i//2)*(size+42)
        draw.text((x+12, y+10), design["name"], font=font, fill="#242b31")
        for j, view in enumerate(views):
            contact.paste(im.render(quads, im.Camera(VIEWS[view]), size, scale=size/44, center=(0, 19, 0),
                                    bg=(199, 204, 207), ss=2, cull=False)[0], (x+j*size, y+40))
    contact.save(out/f"all16-{pose}.png")
    print(out/f"all16-{pose}.png")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--assets", type=Path, default=ROOT/"src/main/resources/assets/yuanxian")
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--views", default="front,three-quarter,side,back")
    parser.add_argument("--pose", default="standing", help="equipment/poses.json 中的姿势")
    args = parser.parse_args()
    models(args.assets, args.out, args.views.split(","), args.pose)


if __name__ == "__main__":
    main()
