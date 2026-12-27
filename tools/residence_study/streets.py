"""七座州城的街坊图纸，按当前城的展陈名称取用实际陈设。"""

from tools.architecture_kit.catalogue import variant_state

from . import beiyuan, donghai, donghuang, lingyue, moyu, nanjiang, ximo


WARDS = {
    "donghuang": donghuang.build,
    "lingyue": lingyue.build,
    "beiyuan": beiyuan.build,
    "donghai": donghai.build,
    "ximo": ximo.build,
    "nanjiang": nanjiang.build,
    "moyu": moyu.build,
}


def wares(banks):
    items = {}
    for bank in banks:
        for index, profile in enumerate(bank["profiles"]):
            state = variant_state(bank["id"], "south", index, len(bank["profiles"]))
            items.setdefault(profile["name"], state)
    return items
