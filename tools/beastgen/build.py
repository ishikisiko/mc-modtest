"""生成和核对妖兽的骨架、动作、表面网格及各状态图集。"""
from __future__ import annotations

import importlib
import json
from pathlib import Path

from .. import gen_qingfeng_sword_model as pngio
from . import anim, cuboid, mobility, nine_tails, paint, wild_forms

REPO = Path(__file__).resolve().parents[2]
RESOURCES = REPO / "src/main/resources"
DEFINITIONS = ("demon_wolf", "thunder_tiger", "tomb_corpse_king", "yan_dengzhen", "zhu_jiuyin",
               "pei_shoudeng", "zhaopo_peacock",
               "lotus_guard", "lantern_carrier", "cliff_ray", "ash_talismanist", "thornback_badger",
               "redplate_lizard", "frostplume_pheasant", "lantern_sporeling")


def definition(name):
    from . import human
    if name in human.NAMES:
        return human.definition(name)
    from . import field
    if name in field.NAMES:
        return field.definition(name)
    from . import legacy
    if name in legacy.names():
        return legacy.definition(name)
    from . import undead
    if name in undead.names():
        return undead.definition(name)
    if name not in DEFINITIONS:
        raise SystemExit(f"unknown beast {name!r}; known: {', '.join(DEFINITIONS)}")
    return importlib.import_module(f"{__package__}.defs.{name}")


def server_data(name):
    return json.loads((RESOURCES / f"data/yuanxian/beast/{name}.json").read_text(encoding="utf-8"))


def paths(name):
    return {
        "model": RESOURCES / f"assets/yuanxian/beast/{name}_model.json",
        "animations": RESOURCES / f"assets/yuanxian/beast/{name}_animations.json",
        "texture": RESOURCES / f"assets/yuanxian/textures/entity/{name}/{name}.png",
        "glow": RESOURCES / f"assets/yuanxian/textures/entity/{name}/{name}_eyes.png",
    }


def dumps(obj, indent=0):
    """JSON with numbers and short objects kept on one line (stable, diff-friendly)."""
    flat = json.dumps(obj, ensure_ascii=False, separators=(", ", ": "))
    if not isinstance(obj, (dict, list)) or (len(flat) <= 96 and not _has_container_list(obj)):
        return flat
    pad = "  " * (indent + 1)
    end = "  " * indent
    if isinstance(obj, list):
        if all(not isinstance(v, (dict, list)) for v in obj):
            return flat
        return "[\n" + ",\n".join(pad + dumps(v, indent + 1) for v in obj) + "\n" + end + "]"
    items = [pad + json.dumps(k, ensure_ascii=False) + ": " + dumps(v, indent + 1) for k, v in obj.items()]
    return "{\n" + ",\n".join(items) + "\n" + end + "}"


def _has_container_list(obj):
    vals = obj.values() if isinstance(obj, dict) else obj
    return any(isinstance(v, list) and any(isinstance(x, (dict, list)) for x in v) for v in vals)


class Built:
    """Everything a definition produces, in memory."""

    def __init__(self, name):
        self.name = name
        self.d = definition(name)
        self.server = server_data(name)
        self.model = self.d.build_model()
        problems = self.model.problems()
        if problems:
            raise SystemExit("model problems:\n  " + "\n  ".join(problems))
        cuboid.pack(self.model)
        self.clips = list(self.d.clips(self.model, self.server))
        self.clips.extend(mobility.clips(self.server))
        self.model_doc = cuboid.model_json(self.model)
        self.anim_doc = anim.clips_json(self.model.id, self.clips)
        if name in wild_forms.NAMES:
            # 保留接地、动作与头部目标使用的参考盒。可见表面只绘制一次。
            wild_forms.build_surface(self)
            return

        self.texels = paint.texels(self.model, getattr(self.d, "SKIP_CREASE", ()))
        self.texture = paint.image(self.model, self.d.paint, self.texels)
        # Definitions with an authored, reviewed atlas retain geometry/UV ownership here.
        if hasattr(self.d, "authored_texture"):
            self.texture = self.d.authored_texture(self.model, self.texture)
        self.glow = paint.image(self.model, self.d.glow, self.texels)
        if hasattr(self.d, "finalize"):
            self.d.finalize(self)

    def outputs(self):
        p = paths(self.name)
        outputs = {
            p["model"]: (dumps(self.model_doc) + "\n").encode("utf-8"),
            p["animations"]: (dumps(self.anim_doc) + "\n").encode("utf-8"),
            p["texture"]: pngio.encode_png(self.texture),
            p["glow"]: pngio.encode_png(self.glow),
        }
        if self.name in wild_forms.NAMES:
            mesh = p["model"].with_name(f"{self.name}_surface.json")
            outputs[mesh] = (json.dumps(self.surface, separators=(",", ":"), allow_nan=False) + "\n").encode()
            for suffix, image in self.variants.items():
                outputs[p["texture"].with_stem(f"{self.name}_{suffix}")] = pngio.encode_png(image)
            if self.name == "thunder_tiger":
                outputs[self.d.ART / "source_texture.png"] = outputs[p["texture"]]
        elif hasattr(self.d, "extra_outputs"):
            outputs.update(self.d.extra_outputs(self))
        return outputs


def same_file(path, data):
    if not path.is_file():
        return False
    current = path.read_bytes()
    if path.suffix == ".png":
        try:
            return pngio.decode_png_rgba(current) == pngio.decode_png_rgba(data)
        except Exception:  # noqa: BLE001 - an unreadable PNG simply differs
            return False
    return current == data


def run(name, check=False):
    if name == nine_tails.NAME:
        from .nine_tails.__main__ import run as build_fox
        return build_fox(check=check)
    built = Built(name)
    outs = built.outputs()
    if check:
        stale = [p for p, data in outs.items() if not same_file(p, data)]
        for p in stale:
            print(f"STALE {p.relative_to(REPO)}")
        if stale:
            print(f"run: python3 -m tools.beastgen build {name}")
            return 1
        print(f"{name}: {len(outs)} files up to date")
        return 0
    for p, data in outs.items():
        p.parent.mkdir(parents=True, exist_ok=True)
        if not same_file(p, data):
            p.write_bytes(data)
        print(f"wrote {p.relative_to(REPO)}")
    w, h = built.model.texture_size
    print(f"{name}: {len(built.model.bones)} bones, {len(built.model.cubes())} cubes, atlas {w}x{h}, "
          f"{len(built.clips)} clips")
    return 0
