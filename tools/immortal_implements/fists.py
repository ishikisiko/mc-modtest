"""Open-palm gauntlets adapted from the three accepted right-hand GLBs."""
from dataclasses import dataclass
from functools import lru_cache
from io import BytesIO

import numpy as np
from PIL import Image

from .materials import mix, rgb
from tools.gen_xuantie_gauntlet_model import source_mesh

IRON = "xuantie_gauntlet"
JADE = "zhuji_baiqing_lingyun_gauntlet"
SUN = "jindan_jinwu_gauntlet"
REFERENCE_NOTES = {
    IRON: "玄铁范例用一块手背至拳峰的折甲，外侧是窄甲和后掠长翼。",
    JADE: "白青灵金范例用榫扣把透空主翼架在外侧，主翼下方还有一片尾翼。",
    SUN: "日魄乌金范例保留宽拳锋、手背凹座和向前伸出的双峰外翼。",
}
WING_PARTS = {
    IRON: ("窄版外侧护甲", "修长后掠翼"), JADE: ("透空主翼", "下叠尾翼"),
    SUN: ("前伸双峰外翼",),
}
ROLES = {
    IRON: ("metal", "edge", "dark"),
    JADE: ("metal", "flash", "cut", "edge", "gem", "dark", "trim", "wash"),
    SUN: ("metal", "flash", "cut", "edge", "wash", "dark", "gem", "gem_light", "trim", "recess", "gem_light"),
}

@dataclass(frozen=True)
class Wing:
    template: str
    tail: float
    flare: float
    tilt: float
    peak: float
    note: str

WINGS = {
    "qi_moqing": Wing(IRON, .99,.23,.69,.11, "墨钢后掠翼收成方折尖端，折甲的内壁压成深色。"),
    "qi_tingyu": Wing(JADE, .67,-.18,.12,-.35, "缩短主翼和尾翼，像青铜窗框一样从侧面看得见皮肤。"),
    "qi_chixia": Wing(IRON, .79,.32,-.45,.43, "赤铜外翼向前收紧，拳峰保留一条亮铜刃线。"),
    "zhuji_yuheng_yizhuang": Wing(JADE, .90,-.16,.27,-.39, "青璧主翼靠近方臂，金属榫扣和后段尾翼在侧面可见。"),
    "zhuji_wuyao_yeque": Wing(IRON, .92,.68,-.65,.54, "乌曜外侧甲加宽，向腕后压低，掌内仍能看到手掌。"),
    "jindan_taiyin": Wing(JADE, 1.11,.28,-1.23,-.47, "霜华外翼向后弯折，浅银刃线沿着月牙形窗口收束。"),
    "jindan_zixiao": Wing(SUN, .88,.26,.63,1.58, "双峰外翼的前端错开，紫钢折面围住浅紫色的手背镶件。"),
    "yuanying_xinghe": Wing(JADE, 1.21,.42,.47,-.09, "主翼延长，尾翼稍向外张，内侧留下狭长的透空窗。"),
    "yuanying_jiuse": Wing(JADE, .97,.65,1.38,.42, "主翼和尾翼在侧面错开，浅青削边包住手背的小块嵌色。"),
    "yuanying_qingdi": Wing(IRON, 1.31,.43,-1.37,.61, "神木长生锭用修长后掠翼，尾端向下探出，内侧是短榫。"),
    "huashen_taixu": Wing(JADE, 1.15,.90,-.91,.64, "凝虚主翼向外展，冷灰内壁和叠翼之间留出更宽的空隙。"),
    "huashen_xuanji": Wing(SUN, .76,.84,-.58,-1.51, "沉曜的宽拳锋接着一片短厚的外翼，凹进去的手背保留沉金镶件。"),
    "huashen_dari": Wing(SUN, 1.13,.57,1.35,1.92, "日珀外翼的双峰伸向拳前，手背嵌珀与刃边能同时看到。"),
}

@lru_cache(maxsize=3)
def template(item):
    primitives, png = source_mesh(item)
    atlas = Image.open(BytesIO(png)).convert("RGB")
    assert atlas.size == (320, 240), item
    return primitives, atlas

def palette(design):
    metal,edge,dark,trim,gem,_,_=map(rgb,design.colors)
    return {
        "metal": metal, "edge": mix(metal,edge,.75), "dark": dark,
        "flash": mix(metal,edge,.45), "cut": mix(metal,dark,.31),
        "recess": mix(dark,metal,.20), "trim": trim, "wash": mix(metal,trim,.32),
        "gem": gem, "gem_light": mix(gem,edge,.42),
    }

def color_tile(source, tint):
    # Retain each original tile's painted pixel pattern and weathered relief.
    raw = np.asarray(source.resize((48,48),Image.Resampling.NEAREST), dtype=float)
    lum = raw @ np.array((.25,.60,.15))
    mid = max(20.,np.median(lum))
    rel = np.clip((lum/mid - 1)*.91, -.31, .34)
    gain = np.round(rel*36)/36
    a = np.array(tint,dtype=float)
    exposure = np.where(gain[:,:,None]>=0, (251-a)*.88, a)
    return Image.fromarray(np.clip(a+gain[:,:,None]*exposure,0,255).astype("uint8")).convert("RGBA")

def fitted_point(point, wing, deform):
    x,y,z=point
    if deform and x>4.05:
        # Leave the region spanned by the verified cuffs and mounts at its authored fit.
        tail=max(0.,-y-4.85)
        front=max(0.,y-1.80)
        t=min(1.,tail/13)
        s=min(1.,front/6.1)
        weight=max(t,s)
        x += wing.flare*(x-4.05)*weight
        y += -(wing.tail-1.)*tail + wing.peak*s*s
        z += wing.tilt*weight + (0.25*wing.flare*weight*z)
    return x*.5,y*.5,z*.5

def candidate(family, design):
    wing=WINGS[family]
    parts, source=template(wing.template)
    tones=palette(design)
    names=ROLES[wing.template]
    local={}
    for slot, role in enumerate(names):
        x=slot%4*80
        y=slot//4*80
        region=source.crop((x,y,x+80,y+80))
        local[f"fist/{family}/{slot}"]=color_tile(region,tones[role])
    faces=[]
    for part in parts:
        wing_part=part["part"] in WING_PARTS[wing.template]
        xyz=[fitted_point(p,wing,wing_part) for p in part["vertices"]]
        uv_global=np.array(part["uvs"])*(320,240)
        cells=np.floor(uv_global/80).astype(int)
        assert (cells==cells[0]).all(), part["part"]
        a,b=map(int,cells[0])
        slot=a+4*b
        mat=f"fist/{family}/{slot}"
        assert mat in local, (part["material"],slot)
        uv=(uv_global-cells[0]*80-.5)/79.
        ids=part["indices"]
        for i in range(0,len(ids),3):
            tri=ids[i:i+3]
            shine=.34 if names[slot] in ("dark","recess") else .52
            faces.append((tuple(xyz[n] for n in tri),tuple(tuple(uv[n]) for n in tri),mat,shine))
    check_open_palm(faces)
    return faces,local,wing

def check_open_palm(faces):
    """Clip triangles to the clear center of the vanilla hand's palm face."""
    halfspaces=((0,-.997,True),(0,.997,False),(1,-1.99,True),(1,1.94,False),(2,-1.974,False))
    for points, *_ in faces:
        if min(p[2] for p in points)>-1.974:
            continue
        poly=list(points)
        for axis, cutoff, upper in halfspaces:
            trimmed=[]
            for a,b in zip(poly,poly[1:]+poly[:1]):
                lo=(a[axis]>=cutoff) if upper else (a[axis]<=cutoff)
                hi=(b[axis]>=cutoff) if upper else (b[axis]<=cutoff)
                if lo:
                    trimmed.append(a)
                if lo!=hi:
                    fraction=(cutoff-a[axis])/(b[axis]-a[axis])
                    trimmed.append(tuple(i+fraction*(j-i) for i,j in zip(a,b)))
            poly=trimmed
            if not poly:
                break
        if len(poly)>=3:
            raise ValueError(f"Gauntlet crosses the clear palm face: {poly}")
