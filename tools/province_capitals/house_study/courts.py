"""前场和院内定点陈设。坐标与各栋房间图纸一致，门前的中线和两侧支路留给通行。"""

from tools.architecture_kit import Piece

from .briefs import LOCAL, household
from .facades import frame_point
from .roofs import cover, pitch

# 在既有街市匾字范围内取简称。柜台及铺名仍由城里原来的交易点管理。
TITLES = {
    "donghuang": {"inn": "长谷驿", "smith": "铁器坊", "warehouse": "粮庄"},
    "lingyue": {"inn": "听泉客栈", "apothecary": "药行", "market": "山货", "guide": "驿路"},
    "beiyuan": {"inn": "暖厅", "market": "市厅", "warehouse": "粮行"},
    "donghai": {"inn": "听潮栈", "market": "鱼市", "smith": "船坊", "warehouse_north": "盐行"},
    "ximo": {"inn": "泉驿", "market": "香市", "warehouse": "商栈"},
    "nanjiang": {"inn": "雨廊楼", "apothecary": "草药", "market": "百货", "warehouse": "南埠"},
    "moyu": {
        "inn": "岩关客栈",
        "apothecary": "药行",
        "smith": "锻器坊",
        "market": "百工坊",
        "warehouse": "货栈",
    },
}


def plaque(h, origin, y, q, title):
    for i, char in enumerate(title):
        x, z = frame_point(origin, i - len(title) // 2, 0, q)
        pos = x, y, z
        if pos in h.roof or (pos in h.blocks and h.blocks[pos] == h.ware("出挑托木", q)):
            h.roof.discard(pos)
            h.blocks.pop(pos)
        h.set(pos, h.ware("木匾 · " + char, q))


def door_sign(h, title):
    turn = h.face
    p = frame_point(h.front, 0, 1, turn)
    # 宽匾遇到侧墙时缩到两字。门前已有小瓦棚的，字面在瓦下。
    y = 2 if h.canopy == "门廊" else 3
    for words in (title, title[-2:]):
        places = [frame_point(p, i - len(words) // 2, 0, turn) for i in range(len(words))]
        if all(
            0 <= x < h.w
            and 0 <= z < h.d
            and (x, 0, z) not in h.blocks
            and ((x, y, z) not in h.blocks or (x, y, z) in h.roof)
            for x, z in places
        ):
            plaque(h, p, y, turn, words)
            return


def reception(h, x, z, name):
    """两翼之间的门屋，双排门柱分在三格过道两侧。"""
    # 两翼伸到门柱上方时，把这段旧连檐换成横贯门屋的斗梁。侧边其余瓦面仍压在原檩上。
    for u in (-2, 2):
        for v in range(-2, 3):
            for y in (3, 4, 5):
                pos = x + u, y, z + v
                if pos in h.roof and (y == 3 or y == 5 or v in (-1, 1, 2)):
                    h.roof.remove(pos)
                    del h.blocks[pos]
    for side in (-2, 2):
        for v in (-1, 1):
            for j, cut in enumerate(("plinth", "pier", "pier", "corbel")):
                h.set((x + side, j, z + v), Piece("pine", cut).state())
        h.set((x + side, 3, z), h.ware("檐下叠梁", 1))
        h.set((x + side, 2, z + 2), h.ware(h.style.light))
        h.set((x + side, 3, z + 2), h.ware("出挑托木"))
        for k in (-1, 1):
            h.set((x + side, 4, z + k), h.ware("十字叠斗"))
    for u in (-1, 0, 1):
        for k in (-1, 1):
            h.set((x + u, 4, z + k), h.ware("青地描金枋"))
    # 门屋檐口与左右厢房的挑檐交接，不拆原来的连檐。
    tiles = {}
    pitch(tiles, (x - 3, z - 2, x + 3, z + 2), 5, "x", hip=1)
    cover(h, tiles, 5, open_sides=True)
    plaque(h, (x, z + 2), 4, 0, name)
    for side in (-1, 1):
        h.set((x + side * 2, 0, z), Piece("pine", "rail", 1).state(), decor=True)
        h.set((x + side * 3, 0, z + 1), h.ware("矮陶盆花"), decor=True)


def rack(h, x, z, turn, goods, *, covered=False, linen=False):
    """靠院边放一张长案。成对柱子只占两端，面前可以拿取货物。"""
    r = len(goods) // 2

    def put(i, y, v, state, *, roof=False):
        a, b = frame_point((x, z), i, v, turn)
        h.set((a, y, b), state, decor=not roof, cover=roof)

    for i, name in enumerate(goods, -r):
        put(i, 0, 0, Piece(h.style.wood, "cabinet", turn).state())
        if name:
            put(i, 1, 0, h.ware(name, turn))
    if not covered:
        return
    for i in (-r - 1, r + 1):
        for level, cut in enumerate(("foot", "post", "joint")):
            put(i, level, 0, Piece(h.style.joinery, cut, turn).state())
    for i in range(-r, r + 1):
        put(i, 2, 0, h.ware("檐下叠梁", turn), roof=True)
    for i in range(-r - 1, r + 2):
        if linen:
            put(i, 3, 0, Piece("canvas", "canopy", turn).state(), roof=True)
            put(i, 3, 1, Piece("canvas", "valance", turn).state(), roof=True)
        else:
            put(i, 3, 0, Piece(h.style.tile, "roll_high", turn).state(), roof=True)
            put(i, 3, 1, Piece(h.style.tile, "drip", turn).state(), roof=True)


def plants(h, x, z, turn):
    for i in (-1, 1):
        a, b = frame_point((x, z), i, 0, turn)
        h.set((a, 0, b), h.ware("矮陶盆花", turn), decor=True)
    h.set((x, 0, z), Piece("cedar", "bench", turn).state(), decor=True)


def porch_furniture(h):
    theme = household(h)
    if h.family == "l_court":
        if theme.frontage in ("晒架", "侧窗"):
            rack(h, 12, 11, 1, [theme.display, None, theme.display], covered=True)
        elif theme.frontage == "廊凳":
            plants(h, 12, 11, 1)
        else:
            rack(h, 12, 11, 1, [theme.display, "矮陶盆花", None])
    elif h.family == "u_court":
        plants(h, 4, 15, 0)
        rack(h, 3, 16, 0, [theme.display, "茶 · 陈列", None])
    elif h.family == "terrace_house":
        rack(h, 2, 14, 0, [theme.display, None, "矮陶盆花"])
    elif h.family == "stilt_longhouse":
        # 长屋临崖一侧只有三格木台。低层留路，上层的檐口由外排通柱承托。
        for z in (1, 6, 11, 16, 19):
            for y in range(h.height + h.storey - 1):
                p = 1, y, z
                cut = "plinth" if not y else "pier"
                if y == h.height:
                    cut = "corbel"
                h.set(p, Piece("pine", cut, 1).state())
            h.set((1, h.height + h.storey - 1, z), Piece("pine", "corbel", 1).state())
        for z in range(2, 19):
            if (1, 0, z) not in h.blocks:
                h.set((1, 0, z), Piece("cedar", "rail", 1).state())
        h.set((2, 0, 3), Piece("cedar", "bench", 1).state(), decor=True)
        h.set((2, 0, 17), h.ware("矮陶盆花"), decor=True)
    elif h.family == "shop_house" and h.d - 1 - h.front[1] >= 3:
        rack(h, 9, 15, 0, [theme.display, None, "白瓷"])
    elif h.family == "lane_house" and h.d - 1 - h.front[1] >= 2 and h.front[1] > 0:
        # 门前有余地才加长凳或花盆，侧巷另开的门不占。
        x, z = h.front
        a = 1 if x > h.w // 2 else h.w - 2
        pos = a, 0, z + 1
        if pos not in h.blocks and pos not in h.stands and abs(a - x) > 1:
            state = h.ware("矮陶盆花") if theme.frontage == "花窗" else Piece("cedar", "bench").state()
            h.set(pos, state, decor=True)


def inn(h, title):
    sites = {"donghuang": (14, 19), "donghai": (13, 22), "nanjiang": (12, 19), "beiyuan": (16, 24)}
    if h.region in sites:
        x, z = sites[h.region]
        reception(h, x, z, title)
        for side in (-2, 2):
            h.set((x + side, 0, z - 3), Piece("cedar", "bench", 1).state(), decor=True)
        if h.region == "beiyuan":
            door_sign(h, title)
    else:
        door_sign(h, title)
        x, z = {"lingyue": (5, 19), "ximo": (26, 28), "moyu": (21, 20)}[h.region]
        rack(h, x, z, 0, ["茶 · 陈列", "白瓷", "酒坛"], covered=True, linen=h.region == "ximo")
        plants(h, x, z + 2, 2)


HERBS = {
    "donghuang": (18, 17, 1),
    "lingyue": (16, 16, 1),
    "beiyuan": (18, 4, 2),
    "donghai": (17, 15, 1),
    "ximo": (3, 13, 3),
    "nanjiang": (18, 5, 2),
    "moyu": (3, 18, 3),
}
YARDS = {
    "donghuang": (18, 17, 1),
    "lingyue": (4, 17, 3),
    "beiyuan": (21, 20, 1),
    "donghai": (3, 12, 3),
    "ximo": (4, 22, 0),
    "nanjiang": (19, 16, 1),
    "moyu": (19, 20, 0),
}
STORE = {
    "donghuang": (7, 15, 3),
    "beiyuan": (3, 21, 3),
    "ximo": (12, 17, 3),
    "nanjiang": (20, 15, 1),
    "moyu": (2, 17, 3),
}


def court(h):
    if h.role == "house":
        porch_furniture(h)
        return
    title = TITLES[h.region].get(h.key)
    if h.role == "inn":
        inn(h, title)
        return
    if title:
        door_sign(h, title)
    if h.role == "smith":
        x, z, q = YARDS[h.region]
        rack(
            h,
            x,
            z,
            q,
            ["矿料箱", "备料锭", "炭 · 陈列"],
            covered=h.region != "donghai",
            linen=h.region == "ximo",
        )
    elif h.role == "apothecary":
        x, z, q = HERBS[h.region]
        medicine = LOCAL[h.region].medicine
        rack(
            h,
            x,
            z,
            q,
            [medicine, "白瓷", medicine],
            covered=h.region not in ("beiyuan", "nanjiang"),
            linen=h.region == "ximo",
        )
        a, b = frame_point((x, z), -2, 2, q)
        h.set((a, 0, b), h.ware("矮陶盆花"), decor=True)
    elif h.role == "warehouse":
        if h.region == "donghai":
            x, z, q = (31, 17, 1) if h.key == "warehouse_north" else (18, 24, 0)
        else:
            x, z, q = STORE[h.region]
        local = LOCAL[h.region]
        rack(
            h, x, z, q, [local.cargo, local.pantry, local.cargo], covered=h.region not in ("donghuang", "moyu")
        )
    elif h.role == "market":
        if h.region == "ximo":
            rack(h, 26, 13, 0, ["卷毯", "彩釉小瓶", "卷毯"], covered=True, linen=True)
        elif h.region == "moyu":
            rack(h, 22, 15, 1, ["陶 · 陈列", "铁 · 陈列", "酒坛"], covered=True)
        elif h.region == "nanjiang":
            plants(h, 21, 4, 2)
        elif h.region == "beiyuan":
            rack(h, 29, 6, 1, ["卷毯", "稻谷竹篓", "卷毯"], covered=True)
