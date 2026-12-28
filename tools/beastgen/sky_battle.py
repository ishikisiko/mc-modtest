"""化神首领的招式、召唤资源和表面模型。战斗参数只在 sky_battle.json 中编写。"""
from __future__ import annotations

import argparse
import json
import math
from functools import lru_cache
from pathlib import Path

from . import anim, build, cuboid, undead
from .builder import Builder

ROOT = Path(__file__).resolve().parents[2]
ART = ROOT / "art/entities"
ROSTER = ROOT / "blueprints/beasts/sky_battle.json"
YAN = "yan_dengzhen"
ZHU = "zhu_jiuyin"


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


@lru_cache(maxsize=2)
def source(name):
    data = read(ART / name / "model.json")
    if data["id"] != name:
        raise ValueError(f"{name} 模型身份不符")
    return data


def rig(name):
    data = source(name)
    builder = Builder("yuanxian:" + name, look={"bone": "head", "max_yaw": 0, "max_pitch": 0},
                      shadow_radius=data["shadow"])
    builder.model.scale = data["scale"]
    for joint in data["bones"]:
        pivot = joint["pivot"]
        if name == ZHU and joint["name"] == "head":
            pivot = (0, 32, 0)  # 龙头按碰撞体中心挂接，脊线和尾钟独立随行。
        builder.bone(joint["name"], joint["parent"], at_local=undead.model_axes(pivot))
    # ModelPart 的基准体仅供步态测量；可见几何走同一套 UV 四边形。
    builder.box_local("head", "head", (-8, -8, -8), (16, 16, 16))
    return builder.model


def distant_dragon(boxes):
    """远景保留骨面、角枝和灯，四种身段共用第一种的外鳞。"""
    for box in boxes:
        bone, mat = box["bone"], box["material"]
        if bone in ("seg_1", "seg_2", "seg_3"):
            continue
        if mat == "lacqd" and bone in ("head", "jaw", "seg_0") and box["size"][1] < 5:
            continue
        if mat == "lacq" and bone in ("head", "jaw", "seg_0"):
            # 鳞片的暗底和侧边被下层遮蔽，远处只保留鳞面。
            if box["uv"][3]:
                yield dict(box, uv=[None, None, None, box["uv"][3], None, None])
            continue
        if bone == "antlers" and mat == "oldgold":
            continue
        if bone == "bell" and mat == "oldgold":
            continue
        if bone.startswith("mane_") and mat != "flamelock":
            continue
        if bone in ("head", "jaw") and mat == "ivory" and max(box["size"]) < 10:
            continue
        if bone == "head" and mat in ("wax", "waxred"):
            continue
        yield box


def finalize(built):
    data = source(built.name)
    close_only = set(data["detail"])
    far = [b for i, b in enumerate(data["near"]) if i not in close_only]
    if built.name == ZHU:
        far = list(distant_dragon(far))
    undead.finish_surface(built, dict(near=data["near"], far=far),
                          undead.read_atlas(ART / built.name / "atlas.png"), data["far_distance"])
    for tier in ("parts", "far_parts"):
        if not all(part["quads"] for part in built.surface[tier]):
            raise ValueError(f"{built.name} 空表面: {tier}")
    total = sum(len(part["quads"]) for tier in ("parts", "far_parts") for part in built.surface[tier])
    if total > 4096:
        raise ValueError(f"{built.name} 两档共 {total} 个四边形，超过表面模型上限")


def paint(_texel):
    # 预览原图集的 alpha 编码了空白、漫反射和发光强度。
    return None


def extra_outputs(built):
    """FTB 的实体头像直接取本体面部和冠角，不能把整张分区图集当作头像。"""
    face = {"head", "crown", "hair"} if built.name == YAN else {
        "head", "antlers", "mane_top", "mane_left", "mane_right", "jaw", "candle"}
    angle = (.18, .11, -1) if built.name == YAN else (.64, .26, -1)
    return face_outputs(built, face, angle)


def face_outputs(built, face, angle):
    from . import preview
    mesh = preview.Mesh(built.model, preview.rows_to_array(built.texture), preview.rows_to_array(built.glow))
    mesh.polys = {bone: panels for bone, panels in mesh.polys.items() if bone in face}
    quads = mesh.world(anim.posed_matrices(built.model))
    frame = preview.fit_frame(quads, angle, 64, 64, margin=1.02, ss=1)
    pixels = preview.render(quads, frame, bg=(0, 0, 0), ground=False, cull=False).load()
    icon = [[(*pixels[x, y], 255 if any(pixels[x, y]) else 0) for x in range(64)] for y in range(64)]
    path = build.RESOURCES / f"assets/ftblibrary/textures/faces/yuanxian/{built.name}.png"
    return undead.extra_outputs(built) | {path: build.pngio.encode_png(icon)}


def pose(angles):
    result = {bone: {"rotation": undead.model_axes(v)} for bone, v in angles.items()}
    if "root" in angles:
        # 飞身时以髋关节为中心转身，位置由服务端脚底坐标给出。
        hip = (0, 51.2, 0)
        matrix = cuboid.mat_rot_zyx(*map(math.radians, angles["root"]))
        x, y, z = cuboid.mat_apply(matrix, hip)
        result["root"]["position"] = (-x, hip[1] - y, z)
    return result


def clips(model, server):
    name = model.id.split(":")[1]
    dragon = name == ZHU
    samples = read(ART / name / "poses.json")

    def clip(key, frames, loop=False):
        keys = [anim.Key(tick / 20, pose(values), "linear") for tick, values in frames]
        return anim.Clip(key, keys[-1].time, loop, keys)

    if dragon:
        rest = {"jaw": [31, 0, 0], "lid_left": [0, 93, 0], "lid_right": [0, -93, 0]}
        breath = dict(rest, jaw=[36, 0, 0], mane_top=[4, 0, 0], mane_left=[0, 6, 0], mane_right=[0, -6, 0])
        glide = {"mane_top": [8, 0, 0], "jaw": [5, 0, 0]}
        hurt = dict(rest, jaw=[48, 0, 0], head=[-9, 0, 4])
        fallen = {"head": [38, 0, 18], "jaw": [10, 0, 0]}
    else:
        rest = {"cape": [6, 0, 0], "hair": [2, 0, 0]}
        breath = {"cape": [10, 0, 2], "hair": [4, 0, 0], "hair_tip": [-4, 0, 0],
                  "forearm_left": [-5, 0, 0], "head": [2, 3, 0], "ring": [0, 0, 3]}
        glide = {"leg_right": [-12, 0, 0], "leg_left": [9, 0, 0], "cape": [24, 0, 0]}
        hurt = dict(rest, body=[-10, 0, 5], head=[-8, 0, 0])
        fallen = {"root": [-86, 0, 0], "head": [10, -20, 0], "arm_left": [0, 0, 40]}
    result = [clip("idle", [(0, rest), (31, breath), (62, rest)], True),
              clip("walk", [(0, {}), (14, glide), (28, {})], True),
              clip("run", [(0, {}), (8, glide), (16, {})], True),
              clip("stagger", [(0, rest), (3, hurt), (8, hurt), (10, rest)]),
              clip("hurt", [(0, {}), (2, {"head": [-6, 0, 4]}), (7, {})]),
              clip("death", [(0, rest), (4, hurt), (17, fallen), (20, fallen)])]
    for move in server["moves"]:
        action = move["animation"]
        frames = samples[action]
        if frames[0][0] != 0 or frames[-1][0] != move["total_ticks"]:
            raise ValueError(f"{name}/{action} 姿势时长与服务端不符")
        result.append(clip(action, frames))
    return result


def waypoints(key, move, dragon):
    path = []
    if "orbit" in move:
        start, end, radius, speed, angle, height = move["orbit"]
        for tick in range(start, end + 1, 3):
            a = angle + speed * tick / 20
            path.append([tick, radius * math.sin(a), height + 3 * math.sin(2*a + 1), radius * math.cos(a)])
    if key == "coil":
        start, end = dragon["coilRise"]
        for tick in range(start, end + 1, 2):
            k = (tick - start) / (end - start)
            a = -math.pi / 2 - .3 + k * dragon["coilTurns"] * 2 * math.pi
            r = dragon["coilRadius"]
            path.append([tick, math.sin(a)*r, dragon["coilHeight"]*(k-.5), math.cos(a)*r])
    path.extend(move["path"])
    if any(b[0] <= a[0] for a, b in zip(path, path[1:])) or path[-1][0] != move["ticks"]:
        raise ValueError(f"{key} 路径时间不连续")
    return [dict(tick=t, x=round(x, 4), y=round(y, 4), z=round(z, 4)) for t, x, y, z in path]


def data_outputs():
    spec = read(ROSTER)
    battle = spec["battle"]
    zhu = source(ZHU)
    scale = zhu["scale"] * 2
    battle["lamps"] = [[round(x * scale, 4) for x in lamp] for lamp in zhu["lamps"]]
    battle["spine"] = read(ART / ZHU / "spine.json")
    battle["actions"] = {}
    resources = build.RESOURCES
    index = read(resources / "data/yuanxian/beast/index.json")
    labels = {
        "entity.yuanxian.sky_boss.bossbar": "%1$s · %2$s · %3$s · %4$s",
        "hud.yuanxian.sky_boss.health": "%1$s/%2$s",
        "hud.yuanxian.sky_boss.open": "破绽",
        "hud.yuanxian.sky_boss.stones": "石阶 %s",
        "hud.yuanxian.sky_boss.lamps": "角灯 %s",
        "hud.yuanxian.sky_boss.air": "腾空后再按住跳跃御空，落在石阶上恢复余量。",
        "yuanxian.configuration.enemy_bars.damage_numbers": "伤害飘字",
        "yuanxian.configuration.enemy_bars.damage_numbers.tooltip": "显示自己命中敌人时实际扣掉的生命。"
    }
    docs = {}
    for name, row in spec["bosses"].items():
        entity = "yuanxian:" + name
        if entity not in index["beasts"]:
            index["beasts"].append(entity)
        labels["entity.yuanxian." + name] = row["title"]
        labels[f"item.yuanxian.{name}_spawn_egg"] = row["title"] + "刷怪蛋"
        docs[f"assets/yuanxian/models/item/{name}_spawn_egg.json"] = {"parent": "minecraft:item/template_spawn_egg"}
        docs[f"data/yuanxian/loot_table/entities/{name}.json"] = {"type": "minecraft:entity", "pools": []}
        moves = []
        for key, m in row["moves"].items():
            labels[f"move.yuanxian.{name}_{key}"] = m["name"]
            first, last = m["beats"][0][1], m["beats"][-1][2]
            if key in battle["actions"] or not all(0 <= w < a <= b < m["ticks"] for w, a, b in m["beats"]):
                raise ValueError("招式时间轴有误：" + key)
            battle["actions"][key] = dict(
                beats=[dict(warn=w, start=a, end=b) for w, a, b in m["beats"]],
                repeat=m.get("repeat", 0), opening=m.get("opening", []),
                path=waypoints(key, m, battle["dragon"]))
            moves.append(dict(
                id=f"{entity}_{key}", animation=key, total_ticks=m["ticks"], windup_ticks=first,
                turn_lock_tick=0, active_ticks=[first, last], immune_ticks=[first, first],
                damage_multiplier=m["multiplier"], maximum_targets=8,
                use_range=[0, row["attributes"]["follow_range"]], cooldown_ticks=m["ticks"] + 50, weight=1,
                lunge=dict(tick=0, forward_min=0, forward_max=0, up=0),
                hit=dict(forward=[0, m["reach"]], half_width=m["radius"], height=[-m["radius"], m["radius"]]),
                knockback=dict(strength=.48, lift=.16)))
        docs[f"data/yuanxian/beast/{name}.json"] = dict(
            schema=1, entity=entity, attributes=row["attributes"],
            chase=dict(speed_modifier=1, move_gap_ticks=12, cancelled_cooldown_ticks=36),
            stagger=dict(animation="stagger"), moves=moves)
    docs["data/yuanxian/beast/index.json"] = index
    docs["data/yuanxian/beast/sky_battle.json"] = battle
    for locale in ("zh_cn", "en_us"):
        path = f"assets/yuanxian/lang/{locale}.json"
        docs[path] = read(resources / path) | labels
    return {resources / key: (json.dumps(doc, ensure_ascii=False, indent=2) + "\n").encode()
            for key, doc in docs.items()}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    for path, payload in data_outputs().items():
        if build.same_file(path, payload):
            continue
        if args.check:
            raise SystemExit(f"需要重新生成 {path.relative_to(ROOT)}")
        path.parent.mkdir(exist_ok=True, parents=True)
        path.write_bytes(payload)
    return max(build.run(name, args.check) for name in (YAN, ZHU))


if __name__ == "__main__":
    raise SystemExit(main())
