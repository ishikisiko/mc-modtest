"""生成枪、拳和高境三式的修士动作；同一实体中，骨架与落脚点相同的外观共用一份曲线。"""
from __future__ import annotations

import argparse
from collections import defaultdict

from .. import gen_sword_pal_anims as poses
from ..beastgen import anim
from ..beastgen.build import dumps, same_file
from . import build, combat


def rig(model):
    # 重定向使用原肢体的静止姿态、肘关节、握点和最低足点，不受衣料、脸型和发色影响。
    bones = tuple((b.name, b.parent, tuple(b.pivot), tuple(b.rotation)) for b in model.bones
                  if b.name in ('root', 'body', 'head') or b.name.startswith(('arm_', 'forearm_', 'leg_', 'grip_')))
    soles = tuple((bone.name, tuple(box.origin), tuple(box.size)) for bone, box in model.cubes()
                  if bone.name.startswith('leg_'))
    return model.scale, bones, soles


def generate():
    families = defaultdict(dict)
    for name in build.DEFINITIONS:
        definition = build.definition(name)
        model = definition.build_model()
        combat.add_grips(model)
        groups = families[definition.ENTITY]
        key = rig(model)
        if key not in groups:
            tables = (poses.BASIC_SPEAR, poses.BASIC_FIST, *poses.PROJECTED_TABLES)
            clips = [clip for table in tables for clip in combat.clips(model, table)]
            clips.extend(combat.intercepts())
            groups[key] = {'looks': [], 'animation': anim.clips_json(model.id, clips)}
        groups[key]['looks'].append(definition.LOOK)
    for entity, groups in families.items():
        path = build.RESOURCES / 'assets/yuanxian/npc' / f'{entity}_martial.json'
        data = {'groups': list(groups.values())}
        yield path, (dumps(data) + '\n').encode('utf8')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true')
    args = parser.parse_args()
    for path, data in generate():
        if not same_file(path, data):
            if args.check:
                raise SystemExit(f'修士动作需重新生成：{path}')
            path.write_bytes(data)
        print(path.name, len(data))


if __name__ == '__main__':
    main()
