"""荆背獾的骨架与动作。外形和材质由 wild_forms/thornback_badger.py 生成。"""

from .. import roster

ID = "yuanxian:thornback_badger"
NAME = "thornback_badger"
HITBOX = tuple(roster.entry(NAME)["dimensions"][k] for k in ("width", "height"))


def build_model():
    return roster.build_model(NAME)


def clips(model, server):
    return roster.clips(model, server)
