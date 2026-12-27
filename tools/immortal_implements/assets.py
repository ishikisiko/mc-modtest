"""Adapt the approved preview meshes to the existing item and workshop axes."""
from functools import lru_cache
import json
from tools.equipment import mesh
from tools.forged_arms import assets as armed
from tools.gen_xuantie_gauntlet_model import build_display, geometry_contract
from tools.held_gear.gloves import gauntlet
from tools.held_gear.tools import tool
from tools.held_gear.weapons import suite_weapon
from . import content
from .designs import DESIGNS

ASSETS = "assets/yuanxian/"
DATA = "data/yuanxian/"
TEXTURE = "item/immortal_implements/"
RIGS = {"sword": "qingfeng", "spear": "lingxiao_spear", "fist": "xuantie_gauntlet"}

def encode(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode()

def reference(kind):
    family = "fist" if kind == "gauntlet" else kind
    return family, RIGS[family]

def gauntlet_plates(faces):
    # Unground open-palm armor is a pair of plates. Only the assembled fist uses the finished facets.
    from tools.forging.models import box
    lo,hi=mesh.bounds(faces)
    return (
        box("护背料片",[lo[0],0,lo[2]],[lo[0]+2.3,hi[1]*.74,hi[2]-2],"yuanxian:equipment/forging/formed")
        + box("外翼料片",[hi[0]-2.2,lo[1],hi[2]-3.8],[hi[0]-.4,hi[1]*.56,hi[2]],"yuanxian:equipment/forging/formed")
    )

@lru_cache(maxsize=1)
def models(root):
    models = {}
    images = {}
    for spec in content.items(root):
        rid, suite, kind = (spec[k] for k in ("id", "set", "kind"))
        design = DESIGNS[suite]
        ref = "yuanxian:" + TEXTURE + rid
        geo = None
        if kind in ("sword", "spear"):
            if kind == "sword":
                blade = design.sword[0] * .311 - .12
                grip = (8, blade * .30, 8)
                shift = 0
            else:
                blade = design.spear[0] - design.spear[1] + .63
                shift = -16
                grip = armed.spear_grip(blade - .6, shift)
            hint = {"id": rid, "family": kind, "guard": blade - .6}
            faces, image = suite_weapon(suite, kind, design, grip[1], blade + shift, ref)
            geo = armed.geometry(hint, faces, grip, shift)
            geo["generator"] = "tools/gen_forging_assets.py"
            if kind == "spear":
                geo["trail"]["tip"] = [float(grip[0]), geo["head_tip"][1], float(grip[2])]
            display = armed.display(hint, faces, grip, root)
            heads = [f for f in faces if f["metal"]]
        elif kind == "gauntlet":
            faces, image = gauntlet(suite, ref, design)
            geo = {**geometry_contract(), "generator": "tools/gen_forging_assets.py", "model": "yuanxian:item/" + rid}
            display = mesh.item_display(faces, grip=(8, 8, 8), root=root)
            display.update({k: v for k, v in build_display().items() if k.endswith("hand")})
            heads = gauntlet_plates(faces)
        else:
            grip = (8, design.tools[-1] * .28, 8)
            faces, image = tool(suite, kind, grip[1], ref, design)
            heads = [f for f in faces if f["metal"]]
            display = mesh.item_display(faces, grip=grip, root=root, tool_kind=kind)
        assert heads, rid
        models[rid] = spec, faces, heads, display, geo
        images[ASSETS + "textures/" + TEXTURE + rid + ".png"] = image
    return models, images


def combat(root, catalogue):
    result={}
    for rid,(spec,_,_,_,geo) in catalogue.items():
        if geo is None:
            continue
        family,rig=reference(spec["kind"])
        path=f"combat/{rid}_geometry.json"
        result[ASSETS+path]=encode(geo)
        result[DATA+f"combat/weapon/{rid}.json"]=encode({
            "schema":1,"item":"yuanxian:"+rid,"family":family,
            "style":"yuanxian:basic_"+family,
            "first_person_rig":f"yuanxian:combat/{rig}_first_person.json",
            "geometry":"yuanxian:"+path,
            **({"paired":True} if family=="fist" else {}),
        })
    return result
