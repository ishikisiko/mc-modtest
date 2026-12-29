"""铺位登记以后统一换柜。能开货单的柜身挂朱锦桌帷，布景改用闭门矮柜、长案或地摊。"""

from collections import Counter

from tools.architecture_kit.catalogue import cabinet_state

from .furnish import textile
from .kit import DIRS

# 布景矮柜换成可打开的矮柜方块，木料与本城屋内家具相同（见 renovation/houses/sites.py 的 STYLES）。
CABINET_WOOD = {"lingyue": "greenwood", "donghai": "greenwood", "nanjiang": "greenwood", "moyu": "lacquer"}


def serving(k):
    """营业柜台：台面压着朱锦桌帷，帷口滚边，挂四枚铜扣。"""
    boxes = [
        (k.frame, 0, 0, 1, 16, 13, 14),
        (k.woodlight + "x", 0, 13, 0, 16, 16, 16),
        (textile(k, "朱"), 0, 1, 14, 16, 13, 15),
        (k.mat("trim朱"), 0, 9, 15, 16, 13, 16),
    ]
    boxes += [(k.gilt, x, 8, 15, x + 2, 9, 16) for x in (1, 5, 9, 13)]
    return "serving", "营业柜台", boxes


def chest(k):
    """旧的布景矮柜。不再摆放，只在构件组里占住原编号，后面的造型编号不变。"""
    return "chest", "矮柜", [
        (k.frame, 0, 0, 1, 16, 13, 14),
        (k.frame + "x", 0, 13, 0, 16, 16, 16),
        (k.woodlight, 1, 2, 14, 7, 12, 15),
        (k.woodlight, 9, 2, 14, 15, 12, 15),
        (k.accent, 5, 6, 15, 6, 8, 16),
        (k.accent, 10, 6, 15, 11, 8, 16),
    ]


def rows(cells):
    """水平相连的柜身是一处陈设，整处换成同一种。"""
    left = set(cells)
    for start in sorted(cells):
        if start not in left:
            continue
        left.remove(start)
        group = [start]
        for x, y, z in group:
            for near in ((x + 1, y, z), (x - 1, y, z), (x, y, z + 1), (x, y, z - 1)):
                if near in left:
                    left.remove(near)
                    group.append(near)
        yield group


def dress(w, trades, rooms):
    """rooms 是天衡殿和铁匠铺占用的格子，屋里的布景柜不改成地摊。"""
    k = w.k
    cells = {p: int(s[-1]) for p, s in w.changes.items() if s and s.startswith(("@trade/", "@display/"))}
    done = Counter()
    k.unit(*chest(k))
    cabinet = CABINET_WOOD.get(w.r, "pine")

    def title(p, dy):
        state = w.get((p[0], p[1] + dy, p[2]), "") or ""
        return k.parts[state[1:].rsplit("/", 1)[0]][0] if state.startswith("@") else state

    for p in cells.keys() & trades.keys():
        w.changes[p] = k.unit(*serving(k), cells[p])
        done["营业柜台"] += 1
    for group in rows(cells.keys() - trades.keys()):
        tops = [title(p, 1) for p in group]
        if any("柱" in name for name in tops) or any(title(p, 2) for p in group):
            # 上面还立着架子或压着别的陈设，柜身高度不能动。
            kind = "矮柜"
        elif not any(tops) or any(name.startswith(("书", "纸 ")) for name in tops):
            kind = "长案"
        elif not rooms.isdisjoint(group):
            kind = "矮柜"
        else:
            kind = "地摊"
        for p in group:
            if kind == "地摊":
                lower(w, p, cells[p])
            else:
                w.changes[p] = k.goods(cells[p], "案") if kind == "长案" else cabinet_state(cabinet, DIRS[cells[p] % 4])
        done[kind] += len(group)
    print(w.r, "柜台", dict(sorted(done.items())), flush=True)


def lower(w, p, q):
    """撤掉柜身，把货品连同垫布落到地上。"""
    k = w.k
    mat = (k.paper, 0, 0, 0, 16, 1, 16)
    above = p[0], p[1] + 1, p[2]
    state = w.changes.get(above)
    if not state or not state.startswith("@"):
        w.changes[p] = k.unit("stallmat", "摊布", [mat], q)
        return
    code, turn = state[1:].rsplit("/", 1)
    name, boxes = k.parts[code]
    goods = [(t, x, y + 1, z, X, min(16, Y + 1), Z) for t, x, y, z, X, Y, Z in boxes if y < 15]
    w.changes[p] = k.unit(code + "_low", name, [mat, *goods], int(turn))
    w.changes[above] = None
    w.tags.pop(above, None)
