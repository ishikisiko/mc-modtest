#!/usr/bin/env python3
"""从五境绝技设计生成游戏数据、PAL 动作和世界特效。"""
from __future__ import annotations

import argparse
import json
import math
from pathlib import Path
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[2]
PREVIEW = ROOT / "tools/realm_arts_preview"
sys.path.insert(0, str(PREVIEW))
sys.path.insert(0, str(ROOT / "tools"))

from build import GRADES, REALMS, ROUTES, catalogue
from damage import NON_ATTACK_MODES
from language_assets import language_text, load_language

RESOURCES = ROOT / "src/main/resources"
DATA = Path("data/yuanxian")
ASSETS = Path("assets/yuanxian")
WEAPONS = {"sword", "spear", "fist"}
LEFT_FIRST = {"yijing_fenliu", "luopan_yin", "hetu_cangfeng", "tayun_zhuiyue", "dimai_helong"}
TWO_TRACKS = {"shuangchao_jiaohui", "liangyue_jiaguan"}
CONTACT = {"jieshi_huan": "projectile", "wanmu_tongxian": "air_net", "fuyue_hengdu": "moving_wall"}
MOBILE = {"sidestep", "shoulder", "retreat", "lunge", "leap", "slam", "gateRun", "sailJump", "waterRide", "orbitStep"}
# 高倍率的条件是可执行的几何或入射规则。上限和倍率仍直接取逐招伤害表。
PEAK = {
    "juma_qiang": "charging", "tafeng_huanwei": "tip", "huiying_bozhen": "rim",
    "huichun_zhi": "near_line", "chuanyun_yijian": "axis", "jiaofeng_jianzhen": "axis",
    "pocheng_yiqiang": "axis", "huima_qiang": "charging", "kaibei_cunjin": "axis",
    "suishuang_ci": "axis", "rongxin_jian": "axis", "yuemen_li": "rim", "luopan_yin": "center",
    "duifeng_qiang": "crossing", "hushen_jinying": "flanks", "geshan_toujin": "axis",
    "yuanshen_zhaiyue": "center", "suijia_feixing": "axis", "qianteng_jiuren": "head",
    "daoxuan_yancheng": "center", "yiqiang_pingguan": "axis", "guanchen_longji": "high_tip",
    "tayun_zhuiyue": "center", "liejia_tianqian": "axis", "fentian_yizhu": "near_pillar",
    "daoyue_zhenjiuzhou": "center",
}


def dump(value):
    return json.dumps(value, ensure_ascii=False, indent=2) + "\n"


def game_tick(t):
    return math.floor(t * 20 + .5)


def write(root, relative, value, check=False):
    path = root / relative
    text = value if isinstance(value, str) else dump(value)
    if check:
        if not path.is_file() or path.read_text(encoding="utf-8") != text:
            raise ValueError(f"绝技生成资源待更新 {path}")
        return
    path.parent.mkdir(parents=True, exist_ok=True)
    if not path.is_file() or path.read_text(encoding="utf-8") != text:
        path.write_text(text, encoding="utf-8")


def load(relative):
    return json.loads((ROOT / relative).read_text(encoding="utf-8"))


def strikes(art):
    identifier = art["id"]
    events = art["events"]
    rows = []
    for g, step in enumerate(art["damage"]["steps"]):
        for n, t in enumerate(step["times"] or [None]):
            if t is None:
                mode = CONTACT[identifier]
                event = next(i for i, e in enumerate(events)
                             if e["fx"] in {"shield", "woodHarp", "movingMountain"})
            else:
                mode = "timed"
                choices = [i for i, e in enumerate(events)
                           if e["mode"] not in NON_ATTACK_MODES and e["t"] <= t <= e["t"]+e["d"]+1e-9]
                event = choices[-1]
                if identifier in LEFT_FIRST and g == 0 or identifier == "qiyun_luozhen":
                    event = choices[0]
                if identifier in TWO_TRACKS and g == 0:
                    event = n
                if identifier == "jiuyao_zhuitian" and g == 0:
                    event = 1
            rows.append(dict(tick=-1 if t is None else game_tick(t), event=event, group=g, wave=n,
                             label=step["label"], mode=mode, targets=step["targets"],
                             per_enemy=step["perEnemy"], base=step["base"], peak=step.get("peak", 0),
                             peak_targets=step.get("peakTargets", 0),
                             condition=PEAK[identifier] if "peak" in step else "none"))
    return rows


def movement(art, poses):
    if art["motion"] not in MOBILE:
        return []
    # 起手动画中的小幅重心变化保留在姿态线上。只有这些招式有服务端位移。
    return [[x, y, z] for _, _, _, _, _, _, _, _, x, y, z, _ in poses]


def animation(art, poses):
    channels = {name: {} for name in ("body", "head", "torso", "right_arm", "left_arm", "right_leg", "left_leg")}
    for tick, pose in enumerate(poses):
        r, l, rr, lr, lean, crouch, rl, ll, _, _, _, twist = pose
        # PAL 的 Bedrock 肢体坐标以向下为正。根随服务端玩家实体移动。
        values = {
            "body": ((0, -twist, 0), (0, -.066*crouch, 0)),
            "head": ((-lean*.42, 0, -twist*.046), None),
            "torso": ((lean*.62, 0, 0), (0, -.02*crouch, 0)),
            "right_arm": ((r+lean*.52, -rr*.14, -rr), None),
            "left_arm": ((l+lean*.52, -lr*.14, -lr), None),
            "right_leg": ((rl, 0, rr*.08), None),
            "left_leg": ((ll, 0, lr*.08), None),
        }
        ts = str(tick / 20)
        for name, (rotation, position) in values.items():
            channels[name].setdefault("rotation", {})[ts] = [round(n, 2) for n in rotation]
            if position is not None:
                channels[name].setdefault("position", {})[ts] = [round(n, 2) for n in position]
    return {"animation_length": (len(poses)-1)/20, "bones": channels}


def airborne_animation(art, poses):
    """在地面原动作上派生空中姿势。枪的俯仰由运行时按本次施放轴线叠加。"""
    landing = art["id"] == "tayun_zhuiyue"
    contact = strikes(art)[0]["tick"]
    if landing:
        def palm(tick):
            if tick < contact - 5:
                return poses[min(tick, 18)]
            if tick < contact:
                a, b = 18, 36
                amount = ((tick - contact + 5) / 5) ** 2
            else:
                sample = min(36 + (tick - contact) * .875, len(poses) - 1)
                a, b = math.floor(sample), math.ceil(sample)
                amount = sample - a
            return [x + (y - x) * amount for x, y in zip(poses[a], poses[b])]

        poses = [palm(tick) for tick in range(len(poses))]
    clip = animation(art, poses)
    bones = clip["bones"]
    for tick in range(len(poses)):
        time = str(tick / 20)
        if landing:
            weight = max(0, min(1, (tick - 8) / 6, (contact + 2 - tick) / 5))
            bones["body"]["rotation"][time][0] = round(42 * weight, 2)
            bones["head"]["rotation"][time][0] -= round(30 * weight, 2)
            continue
        # PAL 右手握杆的 Y 轴经 Z、Y、X 旋转后与水平面的夹角为零。
        # 先保持枪杆水平，整个人再绕胸口转向锁定目标。
        weight = max(0, min(1, tick / 5, (44 - tick) / 8))
        x, y, z = map(math.radians, bones["right_arm"]["rotation"][time])
        grip = math.degrees(math.atan2(math.sin(z) * math.sin(y), math.cos(z)) - x)
        bones.setdefault("right_item", {}).setdefault("rotation", {})[time] = [round(grip * weight, 2), 0, 0]
        arm = bones["left_arm"]["rotation"][time]
        arm[0] = round(arm[0] + (-62 - arm[0]) * weight * .85, 2)
        arm[1] = round(arm[1] + (34 - arm[1]) * weight * .85, 2)
    return clip


def metadata(art, route, poses, color, shape_parts):
    identifier = art["id"]
    for strike in (current := strikes(art)):
        strike["parts"] = shape_parts[strike["event"]].get(str(strike["wave"]), [])
        strike["exclude"] = shape_parts[strike["event"]].get("gaps", [])
    events = [dict(e, index=i) for i, e in enumerate(art["events"])]
    damage = art["damage"]
    return dict(id=identifier, route=art["route"], grade=GRADES.index(art["grade"])+1, realm=art["realmIndex"],
                template=route["move"], qi=art["qi"], cooldown=art["cooldown"]*20, color=color,
                length=len(poses)-1, events=events, strikes=current, targets=damage["targets"],
                per_enemy=damage["perEnemy"], dot=damage.get("dot") is not None,
                role=damage["role"], single=damage["single"], movement=movement(art, poses))


def source_data(arts, check):
    rules = load("tools/technique_catalogue/rules.json")
    routes = load("tools/golden_core_arts/arts.json")["routes"]
    lang_path = ASSETS / "lang/zh_cn.json"
    before = load_language((RESOURCES / lang_path).read_text("utf-8"))
    names = dict(before)
    guide = {key: [] for key, _, _, _ in REALMS}
    commands = ["# 发放五境绝技秘籍。玩家按各自条件研读。"]
    for art in arts:
        identifier, route = art["id"], art["route"]
        key = f"cultivation.technique.yuanxian.{identifier}"
        names[key] = art["name"]
        grade = GRADES.index(art["grade"])+1
        label = f"{art['damage']['role']}，{art['damage']['count']} 段。"
        deadline = f"耗灵 {art['qi']}，冷却 {art['cooldown']} 秒。"
        names[f"combat.yuanxian.art.{identifier}.description"] = f"{label}{art['gameplay']}"
        element = route not in WEAPONS
        full_id = f"yuanxian:{identifier}"
        technique = {
            "translation_key": key, "category": "active", "grade": grade,
            "elements": [f"yuanxian:{route}"] if element else [],
            "school": f"yuanxian:{route}_arts" if element else f"yuanxian:{route}",
            "requirements": {"minimum_realm": f"yuanxian:{REALMS[art['realmIndex']][2]}"},
            "effects": {"active": {"skill": full_id, "qi_cost": art["qi"], "slots": 1}},
            "study": rules["study_by_grade"][str(grade)],
        }
        previous = routes[route]["previous"]
        # 炼气黄阶是入门招，前置若是更高品阶就不挂，枪和拳掌才有第一本能读的书。
        if art["realm"] != "qi" or grade >= json.loads((RESOURCES / DATA / f"yuanxian/technique/{previous}.json").read_text())["grade"]:
            technique["lineage"] = {"previous": f"yuanxian:{previous}"}
        write(RESOURCES, DATA / f"yuanxian/technique/{identifier}.json", technique, check)
        rows = []
        for step in art["damage"]["steps"]:
            rate = f"{step['base']/100:g}X"
            if step.get("peak"):
                rate += f"／{step['peak']/100:g}X"
            rows.append(f"{step['label']} {rate}" + (f" × {step['count']} 段" if step["count"] > 1 else ""))
        guide[art["realm"]].append(f"| {ROUTES[route]} | {art['name']} | {art['grade']} | {'，'.join(rows)} | {deadline}{art['gameplay']} |")
        commands.append(f"yuanxian cultivation manual @s {full_id}")

    reserved = rules["hand_written_techniques"]
    existing = set(reserved)
    reserved += [art["id"] for art in arts if art["id"] not in existing]
    write(ROOT, Path("tools/technique_catalogue/rules.json"), rules, check)
    write(RESOURCES, lang_path, language_text(before, names), check)
    write(RESOURCES, DATA / "function/realm_arts_books.mcfunction", "\n".join(commands)+"\n", check)
    guides = [
        ("early_realm_arts.md", "炼气与筑基绝技", 20, ["qi", "foundation"],
         "炼气黄阶绝技在东荒天衡殿的琳琅阁常年有货，其中《拒马枪》和《铁肩靠》没有前置，可以直接读。拍卖厅会从玄、地、天阶炼气秘籍中随机选书上拍。"
         "筑基秘籍可到灵岳、北原的天衡殿购买或竞拍。"),
        ("golden_core_arts.md", "金丹绝技", 60, ["golden"],
         "金丹秘籍可在东海、西漠的天衡殿购买或竞拍。"),
        ("ascendant_arts.md", "元婴与化神绝技", 70, ["nascent", "spirit"],
         "元婴秘籍可在南疆、魔域的天衡殿购买或竞拍。参加中州远征后可在报酬中选择化神秘籍。"),
    ]
    for filename, title, order, tiers, shop in guides:
        lines = [f"---\nnavigation:\n  title: {title}\n  parent: topics/combat.md\n  position: {order}"
                 "\n  icon: yuanxian:manual_active_xuan\n---",
                 f"# {title}", shop,
                 "研读秘籍之前先学会对应路线的入门功法。境界决定何时可以学习，黄、玄、地、天品决定研读要求。"
                 '学成后打开修仙面板 <KeyBind id="key.yuanxian.open_cultivation_profile" />，在「功法」页分配按键。',
                 "武器与拳掌的 1X 对应角色的一倍物理攻击，五行的 1X 对应各自的一倍法术伤害基准。"
                 "每段会分别判定命中，较高倍率需满足该招的额外条件。"]
        for tier in tiers:
            title = next(name for key, name, _, _ in REALMS if key == tier)
            lines += [f"## {title}", "| 路线 | 名称 | 品级 | 各段倍率 | 使用方法 |\n"
                      "|---|---|---|---|---|\n" + "\n".join(guide[tier])]
        write(ROOT, Path("guidebook/getting_started") / filename, "\n\n".join(lines)+"\n", check)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path)
    parser.add_argument("--data", action="store_true", help="更新已跟踪的功法、语言和指南")
    parser.add_argument("--check", action="store_true", help="核对已跟踪的生成资源")
    args = parser.parse_args()
    if not (args.out or args.data or args.check):
        parser.error("需要 --out、--data 或 --check")
    data = catalogue()
    if args.data or args.check:
        source_data(data["arts"], args.check)
    if not args.out:
        return
    fx_path = args.out / ASSETS / "realm_art_fx"
    command = ["node", str(Path(__file__).with_name("bake.cjs")), str(PREVIEW), str(fx_path)]
    captured = subprocess.run(command, input=json.dumps(data, ensure_ascii=False), encoding="utf-8",
                              stdout=subprocess.PIPE, check=True)
    subprocess.run(["node", str(Path(__file__).with_name("scenes") / "bake.cjs"), str(args.out)], check=True)
    baked = json.loads(captured.stdout)
    poses, colors = baked["poses"], baked["colors"]
    routes = load("tools/golden_core_arts/arts.json")["routes"]
    records = []
    for art in data["arts"]:
        identifier, route = art["id"], art["route"]
        records.append(metadata(art, routes[route], poses[identifier], colors[route][0], baked["areas"][identifier]))
    write(args.out, DATA / "combat/realm_art_timelines.json", {"schema": 1, "arts": records})
    clips = {art["id"]: animation(art, poses[art["id"]]) for art in data["arts"]}
    for art in data["arts"]:
        if art["id"] in {"tayun_zhuiyue", "yiqiang_pingguan"}:
            clips["air_" + art["id"]] = airborne_animation(art, poses[art["id"]])
    write(args.out, ASSETS / "player_animations/realm_arts.json", {
        "format_version": "1.8.0",
        "animations": clips,
    })
    write(args.out, ASSETS / "realm_art_poses.json", poses)


if __name__ == "__main__":
    main()
