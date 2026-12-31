"""赤甲蜥的骨架与动作。外形和材质由 wild_forms/redplate_lizard.py 生成。"""

from .. import roster

ID = "yuanxian:redplate_lizard"
NAME = "redplate_lizard"
HITBOX = tuple(roster.entry(NAME)["dimensions"][k] for k in ("width", "height"))


def build_model():
    return roster.build_model(NAME)


def clips(model, server):
    return roster.clips(model, server)
