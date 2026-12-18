"""东荒、北原、灵岳单列在铺面蓝图中的非营业陈列点。"""

from .architecture import bench
from .banks import brazier
from .furnish import carpet_booth, medicine, vessel_row
from .hall import arcade, garden, stone_lamp
from .kit import slab, stair
from .market import booth, shop
from .streetlife import basket, lane_gate, lanterns, path_run, tray

DISPLAY = {
    "tea": {"山果脯": "果", "栈前蒸笼": "馒", "田头菜行": "蔬", "溪畔果摊": "果", "芝麻酥糖": "糖"},
    "bridge": {"听泉药栈": "药", "鲜草药": "药", "山货行": "粮", "桥脚茶棚": "茶"},
    "books": {
        "药秤杂货": "药",
        "东埠粮仓": "粮",
        "参茸": "药",
        "药囊": "香",
        "山菌": "豆",
        "青瓷药罐": "陶",
        "干花": "药",
    },
    "supply": {"竹纸灯摊": "灯"},
    "rice": {"南坊米市": "粮", "栗糕摊": "馒"},
    "stove": {"毡布摊": "布", "炭薪摊": "炭"},
    "east": {"herbs": "药", "shoes": "鞋", "smith": "铁"},
}


def decorative(w):
    r = w.r
    data = w.field
    active = {row["id" if r == "donghuang" else "name"] for row in w.c["market"]}
    extra = {}
    for i, name in enumerate(data["shops"].tolist()):
        if name in active:
            continue
        x, y, z = data["targets"][i]
        u, v = data["eyes"][i]
        q = (1 if x < u else 3) if abs(x - u) > abs(z - v) else (0 if z < v else 2)
        extra[name] = (int(x), int(data["floors"][i]) if "floors" in data else 16, int(z), q)
    return extra


def fit_display(p, ware):
    k = p.k
    q = p.q
    state = k.counter(q, display=True)
    p.put(0, 0, 0, state)
    if ware == "鞋":
        b = [(k.woodlight, 1, 0, 0, 15, 2, 16)]
        for i in [1, 9]:
            b.extend(
                [
                    (k.woodlight, i, 2, 1, i + 6, 3, 14),
                    (k.mat("cloth青"), i + 1, 3, 1, i + 5, 6, 9),
                    (k.mat("cloth青"), i, 3, 9, i + 1, 6, 13),
                    (k.mat("cloth青"), i + 5, 3, 9, i + 6, 6, 13),
                    (k.mat("cloth青"), i, 3, 13, i + 6, 6, 14),
                    (k.paper, i + 1, 4, 6, i + 5, 5, 8),
                ]
            )
        p.put(0, 1, 0, k.unit("flats", "布鞋陈列", b, q))
    elif ware == "蔬":
        basket(p.local(0, 1, 0), "青菜")
    elif ware == "药":
        basket(p.local(0, 1, 0), "草药")
    else:
        tray(p.local(0, 1, 0), ware, 0)
    for x in [-2, -1, 1, 2]:
        if p.get(x, 0, 0) == k.counter(q):
            p.put(x, 0, 0, state)


def decorate(w, area):
    if area not in DISPLAY:
        return
    k = w.k
    f = w.frame
    if area == "tea":
        # 西侧临田小摊以晒架相连，田间留出挑担走的窄路。
        for x in range(118, 133):
            for z in range(473, 505):
                b = f(x, 34, z)
                b.put(0, -1, 0, k.flag((x + z) % 3, x < 127))
        for z in [474, 489, 504]:
            garden(f(121, 34, z), 2, 3)
        arcade(f(122, 34, 489, 1), 12, 4, True, True, (0,), 1)
        for z in (478, 482, 486, 496, 500):
            for x in [124, 126]:
                basket(f(x, 34, z), "山果" if z > 490 else "青菜")
        for z in (476, 485, 493, 501):
            stone_lamp(f(127, 34, z))
    if area == "books":
        path_run(f(333, 36, 448, 1), 4, -31, 31)
        for x in range(298, 357):
            for z in range(452, 464):
                e = f(x, 36, z)
                e.put(0, -1, 0, k.flag((x + z) % 3, z > 457))
                if not e.get(0, -2, 0):
                    e.put(0, -2, 0, k.st)
        for x in (300, 312, 323, 334, 347, 355):
            stone_lamp(f(x, 36, 454))
        for x in (307, 327, 347):
            arcade(f(x, 36, 462, 2), 9, 4, True, True, (0,), 1)
        for x in (311, 323, 333, 345, 355):
            for i in [-1, 0, 1]:
                f(x, 36, 458).put(i, 0, 0, k.panel(0))
            for i in (-1, 1):
                basket(f(x + i, 37, 458), "草药")
        for x in (304, 326, 348):
            bench(f(x, 36, 455, 2), 1)
        for x in (297, 354):
            garden(f(x, 36, 465), 3, 3)
        for z in (437, 466):
            garden(f(362, 36, z), 3, 3)
        lane_gate(f(357, 36, 447, 3), "药市", 5, 5)
        for x in [308, 325, 345]:
            lanterns(f(x, 36, 449, 1), 6, 5)
    if area == "bridge":
        for x, z in [(207, 473), (224, 440), (236, 428)]:
            y = int(w.ground[z, x]) + 1
            garden(f(x, y, z), 3, 3)
        # 沿山茶台悬挑出半跨，下方石墩逐级落地。
        for x in range(243, 251):
            for z in range(416, 427):
                p = f(x, 39, z)
                p.put(0, -1, 0, k.floor)
                if x in [243, 248, 250] and z in [416, 421, 426]:
                    p.fill(0, -7, 0, 0, -2, 0, k.beam)
                if x == 243 and z not in [420, 421, 422]:
                    p.put(0, 0, 0, k.rail(1))
        for z in (-1, 0, 1):
            for i in range(4):
                p = f(242 - i, 39 - i, 421 + z)
                p.put(0, -1, 0, stair("stone_brick", 1))
                p.fill(0, -5, 0, 0, -2, 0, k.st)
    if area == "rice":
        path_run(f(285, 34, 524, 1), 3, -24, 23)
        for x in (263, 282, 304):
            garden(f(x, 34, 518), 3, 3)
        for x in (267, 278, 290):
            stone_lamp(f(x, 34, 529))
        arcade(f(277, 34, 532, 2), 7, 4, True, False, (0,), 1)
        for x in (272, 279, 293):
            basket(f(x, 34, 522), "稻谷")
    locations = decorative(w)
    for name, ware in DISPLAY[area].items():
        x, y, z, q = locations[name]
        p = f(x, y, z, q)
        if area == "east":
            if name == "smith":
                p.put(-1, 0, 0, "minecraft:anvil[facing=north]")
                p.put(1, 0, 0, k.counter(q))
                p.put(1, 1, 0, k.goods(q, "铁"))
                for i in (-1, 1):
                    p.put(i, 0, -1, k.post(6))
                    p.put(i, 1, -1, k.post(6))
                    p.put(i, 2, -1, k.post(6))
                for i in [-1, 0, 1]:
                    p.put(i, 3, -1, k.beamx(q))
                    p.put(i, 3, 0, k.blind(q, "褐"))
                p.sign(0, 3, 1, "铁器", "linen")
            elif name == "shoes":
                p.put(0, 2, 0, k.grille(q, "长", False))
            elif name == "herbs":
                p.put(0, -1, 0, k.st)
        elif name in ("听泉药栈", "东埠粮仓", "南坊米市", "山货行", "桥脚茶棚", "毡布摊", "药秤杂货"):
            depth = 9 if name in ("听泉药栈", "东埠粮仓", "南坊米市") else (3 if name == "药秤杂货" else 7)
            shop(
                p.local(0, 0, -1),
                4 if name != "毡布摊" else 3,
                depth,
                name,
                ware,
                two=name in ("听泉药栈", "东埠粮仓", "南坊米市"),
                high=4,
                hip=2,
                canopy="青" if name == "毡布摊" else "",
                gable=name in ("听泉药栈", "山货行"),
            )
            if name == "毡布摊":
                carpet_booth(p.local(0, 0, -1), 2)
            if name == "药秤杂货":
                medicine(p.local(0, 0, -1))
            if name == "桥脚茶棚":
                for i in [-2, 2]:
                    p.put(i, 0, 3, k.goods(q, "案"))
                    p.put(i, 1, 3, k.goods(q, "茶"))
                    for j in [-1, 1]:
                        p.put(i + j, 0, 3, slab("spruce"))
        else:
            shade = {
                "药": "绿",
                "豆": "茶",
                "香": "朱",
                "陶": "白",
                "馒": "赭",
                "果": "赭",
                "炭": "青",
                "灯": "朱",
                "糖": "朱",
                "蔬": "茶",
            }[ware]
            for i in range(-3, 4):
                for j in range(-1, 2):
                    p.put(i, -1, j, k.flag((i + j) % 3, True))
                    if not p.get(i, -2, j):
                        p.put(i, -2, j, k.foot)
            booth(p, name, ware, shade, 3 if len(name) > 3 else 2)
            if name == "炭薪摊":
                brazier(p.local(2, 0, 1))
                basket(p.local(-2, 0, 1), "炭薪")
            if ware in ("药", "香"):
                vessel_row(p.local(-1, 1, 0), x)
            if name == "竹纸灯摊":
                for u in (-2, 2):
                    p.light(u, 2, 0, "白", 1)
        fit_display(p, ware)
        if w.info((x, y, z)) != "陈列木柜" or not w.info((x, y + 1, z)):
            raise ValueError((name, "陈列缺失", x, y, z))
