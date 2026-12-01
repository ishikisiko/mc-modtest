"""Adapt the approved preview meshes to the existing item and workshop axes."""
from functools import lru_cache
from io import BytesIO
import json
from PIL import Image
from tools.equipment import mesh
from tools.forged_arms import assets as armed
from tools.gen_xuantie_gauntlet_model import build_display, geometry_contract
from . import content, fists
from .designs import DESIGNS
from .materials import textures
from .meshes import face_normal, make

ASSETS = "assets/yuanxian/"
DATA = "data/yuanxian/"
TEXTURE = "item/immortal_implements/"
RIGS = {"sword": "qingfeng", "spear": "lingxiao_spear", "fist": "xuantie_gauntlet"}

def encode(value):
    return (json.dumps(value, ensure_ascii=False, indent=2) + "\n").encode()

def png(image):
    w, h = image.size
    image = image.resize((1 << (w-1).bit_length(), 1 << (h-1).bit_length()), Image.Resampling.NEAREST)
    file = BytesIO()
    image.save(file, format="PNG")
    return file.getvalue()

def reference(kind):
    family = "fist" if kind == "gauntlet" else kind
    return family, RIGS[family]

def point(p, offset=0, multiplier=1):
    x,y,z = (a*multiplier for a in p)
    return [8-z, y+offset, 8+x]

def mesh_faces(source, kind, d):
    fists = kind == "gauntlet"
    offset = 8 if fists else -16 if kind == "spear" else 0
    scale = 2 if fists else 1
    if kind == "spear":
        head_min = d.spear[0] - d.spear[1] + .63
    elif kind == "sword":
        head_min = d.sword[0]*.311-.12
    elif kind in content.TOOLS:
        head_min = d.tools[-1]-8.1
    else:
        head_min = -100
    faces = []
    for coords, uv, surface, _ in source:
        metal = surface.rsplit("/",1)[-1] not in ("wood","wrap","stamp")
        is_head = min(p[1] for p in coords) >= head_min-.001 and metal
        sections = [list(range(4))] if len(coords) == 4 else [[0,k,k+1,k+1] for k in range(1,len(coords)-1)]
        for indices in sections:
            pts = [point(coords[j],offset,scale) for j in indices]
            if face_normal(*pts[:3]) is None:
                continue
            faces.append({
                "part": "刃身" if is_head else "器身",
                "points": pts, "uv": [uv[j] for j in indices],
                "texture": "yuanxian:" + TEXTURE + surface, "metal": metal,
            })
    return faces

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
        design=DESIGNS[suite]
        if kind=="gauntlet":
            authored,tiles,_=fists.candidate(suite,design)
            images.update(tiles)
        else:
            authored=make(suite,kind,design).faces
        if kind=="sword":
            blade=design.sword[0]*.311-.12
            grip=(8,blade*.30,8)
            hint={"id":rid,"family":kind,"guard":blade-.6}
            shift=0
        elif kind=="spear":
            blade=design.spear[0]-design.spear[1]+.63
            grip=(8,(blade-.63)*.56-16,8)
            hint={"id":rid,"family":kind,"guard":blade-.6}
            shift=-16
        else:
            grip=(8,8 if kind=="gauntlet" else design.tools[-1]*.28,8)
        faces=mesh_faces(authored,kind,design)
        display=mesh.item_display(faces,grip=grip,root=root)
        geo=None
        heads=[f for f in faces if f["part"] == "刃身"]
        if kind in ("sword","spear"):
            geo=armed.geometry(hint,faces,grip,shift)
            geo["generator"]="tools/gen_forging_assets.py"
            if kind == "spear":
                geo["trail"]["tip"] = [float(grip[0]), geo["head_tip"][1], float(grip[2])]
            display=armed.display(hint,faces,grip,root)
        elif kind=="gauntlet":
            geo={**geometry_contract(), "generator":"tools/gen_forging_assets.py", "model":"yuanxian:item/"+rid}
            shares=build_display()
            display.update({k:shares[k] for k in shares if k.endswith("hand")})
            heads=gauntlet_plates(faces)
        assert heads, rid
        models[rid]=(spec,faces,heads,display,geo)
    for suite,design in DESIGNS.items():
        images.update(textures(suite,design))
    return models,{ASSETS+"textures/"+TEXTURE+key+".png":png(im) for key,im in images.items()}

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
