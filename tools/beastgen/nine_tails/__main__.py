"""导出原始双权重曲面和动作，真身、幻身与法相使用同一个骨架。"""

from __future__ import annotations

import argparse
import gzip
import io
import json
import struct
from pathlib import Path

import numpy as np
from PIL import Image

from . import (
    NAME,
    actions,
    avatar,
    body,
    coat,
    crown,
    fire,
    geometry,
    mind,
    pigment,
    plumes,
    rig,
)

ROOT = Path(__file__).resolve().parents[3]
RES = ROOT / "src/main/resources"
DATA = "data/yuanxian/beast"
ASSET = "assets/yuanxian"
FRAMES = 30
ARTS = body.CLIPS | fire.CLIPS | mind.CLIPS | avatar.CLIPS


def encode(document):
    return (json.dumps(document, ensure_ascii=False, allow_nan=False, indent=2) + "\n").encode()


def utf(out, name):
    text = name.encode("ascii")
    out.write(struct.pack(">H", len(text)))
    out.write(text)


def png(array):
    data = io.BytesIO()
    Image.fromarray(array).save(data, format="PNG", compress_level=9)
    return data.getvalue()


def resources(root):
    spec = json.loads((root / "blueprints/beasts/nine_tailed_fox.json").read_text())
    index = json.loads((root / "src/main/resources" / DATA / "index.json").read_text())
    labels = json.loads((root / "src/main/resources" / ASSET / "lang/zh_cn.json").read_text())
    entity = "yuanxian:" + NAME
    if entity not in index["beasts"]:
        index["beasts"].append(entity)
    labels["entity.yuanxian." + NAME] = spec["title"]
    labels[f"item.yuanxian.{NAME}_spawn_egg"] = spec["title"] + "刷怪蛋"
    moves = []
    for key, entry in spec["moves"].items():
        labels[f"move.yuanxian.{NAME}_{key}"] = entry["title"]
        ticks = round(ARTS[key][0] * 20)
        begin, end = entry["active"]
        if not 0 <= entry["lock"] <= begin <= end < ticks:
            raise ValueError(f"{key} 出手时段和动作长度不相符")
        radius = entry["radius"]
        moves.append(
            {
                "id": f"{entity}_{key}",
                "animation": key,
                "total_ticks": ticks,
                "windup_ticks": begin,
                "turn_lock_tick": entry["lock"],
                "active_ticks": [begin, end],
                "immune_ticks": [begin, end],
                "damage_multiplier": entry["damage"],
                "maximum_targets": spec["maximumTargets"],
                "use_range": entry["use"],
                "cooldown_ticks": entry["cooldown"],
                "weight": entry["weight"],
                "lunge": {"tick": entry["lock"], "forward_min": 0, "forward_max": 0, "up": 0},
                "hit": {"forward": [0, entry["reach"]], "half_width": radius, "height": [-radius, radius]},
                "knockback": {"strength": entry["knock"][0], "lift": entry["knock"][1]},
            }
        )
    for key in ("palm", "skyTails", "ray"):
        art = spec["rules"]["avatar"][key]
        labels[f"move.yuanxian.{NAME}_{key.lower()}"] = art.pop("title")
        strength, lift = art.pop("knock")
        art["push"] = {"strength": strength, "lift": lift}
    boss = {
        "schema": 1,
        "entity": entity,
        "attributes": spec["attributes"],
        "chase": spec["chase"],
        "stagger": {"animation": "stagger"},
        "moves": moves,
    }
    return {
        f"{DATA}/index.json": encode(index),
        f"{DATA}/{NAME}.json": encode(boss),
        f"{DATA}/{NAME}/arts.json": encode(spec["rules"]),
        f"{ASSET}/lang/zh_cn.json": encode(labels),
        f"{ASSET}/models/item/{NAME}_spawn_egg.json": encode({"parent": "minecraft:item/template_spawn_egg"}),
        f"data/yuanxian/loot_table/entities/{NAME}.json": encode({"type": "minecraft:entity", "pools": []}),
    }


def sculpt():
    mesh = geometry.Mesh()
    coat.sculpt(mesh)
    crown.sculpt(mesh)
    plumes.sculpt(mesh)
    return mesh


def surfaces(mesh):
    vertices, faces, materials = mesh.export()
    if len(vertices) >= 65536 or len(materials) != len(faces):
        raise ValueError("九尾网格索引越界")
    out = io.BytesIO()
    out.write(struct.pack(">4sIIH", b"YXF1", len(vertices), len(faces), len(mesh.bones)))
    out.write(np.ascontiguousarray(vertices, dtype="<f4").tobytes())
    out.write(np.ascontiguousarray(faces, dtype="<u2").tobytes())
    out.write(np.ascontiguousarray(materials, dtype="u1").tobytes())
    # 各材质一列，纵向重复三次。跨过 v=0 或 v=1 的曲面保留连续的毛流。
    def coat_atlas(*, mirage=False):
        layers = pigment.atlas(mirage=mirage)
        return png(np.tile(np.concatenate(layers, axis=1), (3, 1, 1)))

    y, x = np.mgrid[0:64, 0:64]
    radius = np.hypot(x - 31.5, y - 31.5) / 31.5
    light = np.full((64, 64, 4), 255, dtype=np.uint8)
    light[:, :, 3] = np.rint(255 * np.interp(radius, (0, 0.22, 0.56, 1), (1, 0.63, 0.199, 0)))
    return {
        f"{ASSET}/beast/{NAME}/skin.bin": gzip.compress(out.getvalue(), compresslevel=9, mtime=0),
        f"{ASSET}/textures/entity/{NAME}/{NAME}.png": coat_atlas(),
        f"{ASSET}/textures/entity/{NAME}/mirage.png": coat_atlas(mirage=True),
        f"{ASSET}/textures/entity/{NAME}/light.png": png(light),
    }


def motion_frame(mesh, pose, t):
    value = pose(mesh, float(t))
    if isinstance(value, rig.Pose):
        frame = rig.solve(mesh, value)
        frame[:, 0, 3] -= value.travel
    else:
        frame = np.asarray(value, dtype=float)
    if frame.shape != (len(mesh.bones), 3, 4) or not np.isfinite(frame).all():
        raise ValueError(f"{pose.__name__} 第 {t:.4f} 秒姿态无效")
    return frame


def pack(samples):
    # 各矩阵分量按本轨道的实际范围量化。时间差值分高低字节存放，保留长尾末端精度。
    values = samples.reshape(len(samples), -1).T
    low = values.min(axis=1).astype("<f4")
    step = (np.ptp(values, axis=1) / 65535.0).astype("<f4")
    denom = np.where(step == 0.0, 1.0, step)
    raw = np.rint((values - low[:, None]) / denom[:, None]).clip(0, 65535).astype("<u2")
    error = np.max(np.abs(low[:, None] + step[:, None] * raw - values))
    if error > 0.0002:
        raise ValueError(f"动作量化误差过大：{error}")
    changes = np.diff(raw, axis=1, prepend=np.zeros_like(raw[:, :1])).astype("<u2")
    split = np.ascontiguousarray(changes).view("u1").reshape(*changes.shape, 2).transpose(2, 0, 1)
    return low.tobytes() + step.tobytes() + split.tobytes()


def recoil(mesh, t):
    p = actions.idle(mesh, t * 0.125)
    weight = actions.beat(t, 0, 0.13, 0.5)
    p.chest.xyz += geometry.vec([0.22, -0.15, 0.08]) * weight
    p.face.xyz += geometry.vec([0.12, 0.17, -0.12]) * weight
    p.face.angles += geometry.vec([-0.20, -0.14, 0.17]) * weight
    p.blink = weight
    p.ears = (-0.21 * weight, -0.26 * weight)
    p.stream = 0.51 * weight
    return p


def collapse(mesh, t):
    p = rig.grounded(mesh)
    fall = geometry.fade(t, 0.09, 0.94)
    p.hip.xyz[1] -= 1.24 * fall
    p.chest.xyz[1] -= 1.32 * fall
    p.waist.xyz[1] -= 1.23 * fall
    p.face.xyz += geometry.vec([-0.34, -0.76, 0.31]) * fall
    p.face.angles = geometry.vec([0.19, -1.28, 0.42 * fall])
    p.blink = geometry.fade(t, 0.04, 0.47)
    p.energy = 0.12 * (1 - fall)
    p.fold = fall * 0.66
    for leg in mesh.legs:
        p.feet[leg.prefix].xyz += geometry.vec([-0.62 if leg.front else 0.38, 0, leg.sign * 0.33]) * fall
    return p


def anchors(mesh):
    points = {
        "chest": ("chest", coat.CHEST),
        "hip": ("hip", coat.HIP),
        "mouth": ("head", [0, -0.247, 0.695]),
        "brow": ("head", [0, 0.184, 0.208]),
        "eye0": ("iris_r", [0.246, -0.029, 0.217]),
        "eye1": ("iris_l", [-0.246, -0.029, 0.217]),
    }
    for leg in mesh.legs:
        if leg.front:
            key = "near" if leg.sign > 0 else "far"
            points[key] = (leg.prefix + "_digit_0", leg.pivots[-1] + [-0.335, -0.137, 0])
    for tail in mesh.tails.values():
        for name, point in zip(tail.bones, tail.spine, strict=True):
            points[name] = (name, point)
    return points


def motion(mesh):
    out = io.BytesIO()
    points = anchors(mesh)
    out.write(struct.pack(">4sHH", b"YXA1", len(mesh.bones), len(points)))
    for key, (bone, point) in points.items():
        utf(out, key)
        out.write(struct.pack(">Hfff", mesh.bones[bone], *point))
    # 记录预览中真实缠绕轨迹的脚点。运行时按当前距离与目标身高修正同一条尾巴。
    n = round(ARTS["snare"][0] * FRAMES) + 1
    out.write(struct.pack(">H", n))
    for i in range(n):
        at = body.snare_target(i / FRAMES) - [6.5, 0, 0]
        out.write(struct.pack(">fff", *at))

    clips = ARTS | {
        "idle": (8, lambda m, t: actions.idle(m, t / 8)),
        "walk": (1.84, lambda m, t: actions.walk(m, t / 1.84)),
        "run": (0.96, lambda m, t: actions.gallop(m, t / 0.96)),
        "stagger": (0.5, recoil),
        "death": (1, collapse),
    }
    out.write(struct.pack(">H", len(clips)))
    for name, (duration, pose) in clips.items():
        rate = {"walk": 36, "run": 64}.get(name, FRAMES)
        times = np.linspace(0, duration, round(duration * rate) + 1)
        frames = np.array([motion_frame(mesh, pose, t) for t in times])
        if name in ("walk", "run", "idle") and not np.allclose(frames[0], frames[-1], atol=1e-6):
            raise ValueError(f"{name} 首尾不闭合")
        encoded = pack(frames)
        utf(out, name)
        out.write(struct.pack(">fHI", duration, len(times), len(encoded)))
        out.write(encoded)
        print(f"{name}: {len(times)} 帧", flush=True)
    return gzip.compress(out.getvalue(), compresslevel=6, mtime=0)


def run(check=False, data_only=False):
    outputs = resources(ROOT)
    if not data_only:
        mesh = sculpt()
        outputs.update(surfaces(mesh))
        outputs[f"{DATA}/{NAME}/motion.bin"] = motion(mesh)
    for path, payload in outputs.items():
        file = RES / path
        if file.is_file() and file.read_bytes() == payload:
            continue
        if check:
            print(f"九尾妖狐资源与作者输入不符：{path}")
            return 1
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_bytes(payload)
        print(path, len(payload))
    return 0


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--data-only", action="store_true")
    args = parser.parse_args()
    return run(args.check, args.data_only)


if __name__ == "__main__":
    raise SystemExit(main())
