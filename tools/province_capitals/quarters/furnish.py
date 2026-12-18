"""根据各铺的货物陈列织品、药材、船具和菜筐。"""

from functools import lru_cache

import numpy as np
from PIL import Image

from .architecture import bench
from .banks import brazier
from .kit import node, qdir, slab
from .streetlife import basket, jars, lane_gate, lanterns
from .surfaces import DYES, ramp, setup


@lru_cache(None)
def cloth_image(c):
    rng, y, x, g = setup(270)
    a = ramp(DYES[c], g + np.where(x % 3 == 1, 7, -5) + np.where(y % 2 == 1, 0, 5))
    dist = np.minimum(x, 31 - x)
    band = np.minimum(y, 31 - y)
    diamond = abs(x - 15) + abs(y - 15)
    a[(dist == 2) | (dist == 5) | (band == 1) | (band == 4)] = [226, 179, 99]
    a[((dist > 1) & (dist < 6) & (y % 5 < 2)) | ((band == 2) & (x % 5 == 2))] = [128, 71, 49]
    a[((diamond == 9) | (diamond == 5)) & (dist > 4)] = [241, 196, 123]
    a[diamond <= 3] = [220, 134, 64]
    a[(diamond <= 1) | ((diamond == 13) & (dist > 7))] = [251, 218, 147]
    return Image.fromarray(a).convert("RGBA")


def textile(k, c):
    key = "silk/" + c
    k.textures[key] = cloth_image(c)
    return key


def rug(p, c):
    k = p.k
    p.put(0, 0, 0, k.unit("rug" + c, c + "色提花毯", [(textile(p.k, c), 0, 0, 0, 16, 1, 16)], p.q))


def carpet_booth(p, w=2):
    k = p.k
    for i, c in zip(range(-w, w + 1), ["朱", "青", "紫", "赭", "黛", "绿", "棕"]):
        mat = textile(p.k, c)
        parts = [
            (mat, 1, 0, 8, 15, 15, 10),
            (k.woodlight, 0, 14, 6, 16, 16, 11),
            (mat, 2, 13, 10, 5, 16, 11),
            (mat, 11, 13, 10, 14, 16, 11),
        ]
        p.put(i, 3, 1, k.unit("largecloth" + c, "织花挂毯", parts, p.q))
        p.put(
            i,
            2,
            1,
            k.unit(
                "tailedcloth" + c,
                "挂毯流苏",
                [(mat, 1, 4, 8, 15, 16, 10)] + [(k.paper, x, 2, 8, x + 1, 5, 10) for x in range(2, 15, 2)],
                p.q,
            ),
        )
        if i % 2 == 0:
            b = []
            for j, t in enumerate(("青", "朱", "黄")):
                x = 1 + 5 * j
                b.extend(
                    [
                        (textile(k, t), x, 0, 4, x + 4, 5, 14),
                        (k.gilt, x, 1, 8, x + 4, 4, 10),
                        (k.woodlight, x + 1, 1, 14, x + 3, 4, 16),
                    ]
                )
            p.put(i, 1, 1, k.unit("carpet", "卷毯", b, p.q))


def vessel_row(p, i):
    k = p.k
    sets = [("青", "白", "赭"), ("紫", "绿", "青"), ("赭", "白", "青"), ("朱", "紫", "黄")]
    b = []
    for j, c in enumerate(sets[i % 4]):
        mat = k.mat("cloth" + c)
        x = j * 5
        z = 3 + (j % 2) * 3
        h = 7 + (i + j * 2) % 5
        b.extend(
            [
                (mat, x + 1, 0, z, x + 5, h - 3, z + 4),
                (k.gilt, x + 1, 3, z, x + 5, 4, z + 4),
                (mat, x + 2, h - 3, z + 1, x + 4, h, z + 3),
                (k.gilt, x + 1, h - 1, z, x + 5, h, z + 4),
                (k.frame, x + 2, h, z + 1, x + 4, h + 1, z + 3),
            ]
        )
    p.put(0, 0, 0, k.unit("glass" + str(i % 20), "彩釉小瓶", b, p.q))


def barrow(p, ware, covered=False):
    k = p.k
    frame = k.frame
    g = k.gilt
    for u in (-1, 0, 1):
        p.put(
            u,
            0,
            0,
            k.unit(
                "casp",
                "车厢",
                [
                    (frame, 0, 4, 0, 16, 8, 16),
                    (k.woodlight, 0, 8, 0, 16, 13, 16),
                    (frame + "x", 0, 13, 0, 16, 16, 16),
                    (frame, 1, 2, 1, 3, 9, 15),
                    (frame, 13, 2, 1, 15, 9, 15),
                ],
                p.q,
            ),
        )
        if ware == "布":
            vessel_row(p.local(u, 1, 0), u)
        elif ware in ("稻谷", "山果", "枇杷", "青菜", "竹器", "炭薪", "草药"):
            basket(p.local(u, 1, 0), ware)
        else:
            p.put(u, 1, 0, k.goods(p.q, ware))
    tire = [
        (frame, 3, 0, 0, 13, 2, 3),
        (frame, 3, 13, 0, 13, 15, 3),
        (frame, 1, 2, 0, 4, 13, 3),
        (frame, 12, 2, 0, 15, 13, 3),
        (k.woodlight, 3, 7, 0, 13, 9, 3),
        (k.woodlight, 7, 1, 0, 9, 14, 3),
        (g, 6, 6, 0, 10, 10, 4),
    ]
    for s in (-1, 1):
        p.put(0, 0, s, k.unit("wheel", "木辐车轮", tire, (p.q + (2 if s < 0 else 0)) % 4))
    if covered:
        for x in (-1, 1):
            p.put(x, 1, 0, k.post(4))
            p.put(x, 2, 0, k.post(4))
        for x in (-1, 0, 1):
            p.put(
                x,
                3,
                0,
                k.unit(
                    "cartlid",
                    "轻车篷",
                    [(k.mat("cloth青"), 0, 1, 0, 16, 4, 16), (k.frame + "x", 0, 0, 4, 16, 2, 12)],
                    p.q,
                ),
            )
            p.put(x, 3, 1, k.blind(p.q, "青"))


def landing_net(p):
    k = p.k
    for u in (-2, 2):
        p.fill(u, 0, 0, u, 3, 0, k.post(6))
        p.put(u, 4, 0, k.half())
    for u in (-1, 0, 1):
        p.put(u, 3, 0, k.bar(p.q))
        for j in (2, 1):
            b = [(k.woodlight, x, 0, 7, x + 1, 16, 8) for x in range(2, 16, 4)]
            b.extend((k.woodlight, 0, y, 7, 16, y + 1, 8) for y in range(0, 16, 4))
            p.put(u, j, 0, k.unit("mesh", "渔网", b, p.q))
        p.put(u, 0, 0, k.goods(p.q, "鱼"))


def medicine(p):
    k = p.k
    for u in (-2, -1, 0, 1, 2):
        col = ["绿", "紫", "赭", "绿", "朱"][u + 2]
        b = [
            (k.frame + "x", 0, 14, 5, 16, 16, 10),
            (k.woodlight, 7, 6, 7, 9, 15, 9),
            (k.gilt, 4, 9, 5, 12, 10, 11),
            (k.mat("cloth" + col), 3, 3, 5, 7, 8, 11),
            (k.mat("cloth" + col), 8, 1, 4, 12, 9, 12),
            (k.mat("cloth茶"), 5, 0, 7, 8, 4, 10),
        ]
        p.put(u, 3, 1, k.unit("dried" + col, "干药束", b, p.q))
        if u % 2:
            vessel_row(p.local(u, 1, 1), u)


def ores(p, ore):
    k = p.k
    dark = k.mat("metal")
    m = node(ore)
    b = [(k.woodlight, 0, 0, 0, 16, 8, 16), (dark, 0, 6, 0, 16, 9, 16)]
    for x, z, h in [(1, 1, 6), (8, 0, 3), (2, 7, 4), (7, 6, 7), (12, 9, 3)]:
        b.append((m, x, 9, z, min(16, x + 6), 9 + h, min(16, z + 6)))
    p.put(0, 0, 0, k.unit("raw" + ore, "矿料箱", b, p.q))


def trade_details(w, area, rows, sel):
    r = w.r
    k = w.k
    f = w.frame
    if r == "ximo":
        from .regions import arch

        for idx in sel:
            row = rows[idx]
            x, y, z = row["position"]
            d = qdir(row["facing"])
            st = f(x, y, z, d)
            p = st.local(0, 0, -2)
            if row["id"] in ("carpet", "silk", "fur", "dye"):
                carpet_booth(p, 2)
            if row["id"] in ("pottery", "glassware", "engraving", "paper", "spice", "lamps"):
                for u in [-1, 0, 1]:
                    vessel_row(p.local(u, 1, 1), u + idx)
            if row["id"] not in ("orchard", "candy", "melon") and idx % 3 != 2:
                for u in (-2, 2):
                    tr = p.local(u, 0, 3)
                    if not tr.get(0, 0, 0):
                        if not tr.get(0, -1, 0):
                            tr.put(0, -1, 0, k.foot)
                        jars(tr, "青瓷" if u > 0 else "酱瓮")
            if row["id"] in ["carpet", "dye", "silk", "paper", "teahouse"]:
                for u in (-1, 0, 1):
                    for v in (1, 2):
                        rug(st.local(u, 0, v), "青" if u else "朱")
        if area in ("sand", "spices"):
            x, y, low, high = (247, 36, 116, 168) if area == "sand" else (263, 32, 186, 248)
            for i, z in enumerate(range(low + 2, high, 13)):
                if i == 0 or i == 2:
                    continue
                lanterns(f(x, y, z), 4, 5)
            if area == "sand":
                arch(f(247, 36, 164), 4, 6)
                f(247, 36, 164).sign(0, 5, 1, "北驿")
                for u in (-2, 2):
                    f(247, 36, 164).light(u, 5, 0, "白", 1)
                for x, z in ((246, 154), (250, 144), (245, 129)):
                    barrow(f(x, 36, z, 1 if x < 247 else 3), "枇杷")
            else:
                for x, z in ((260, 195), (267, 222), (260, 238)):
                    barrow(f(x, 32, z, 1 if x < 263 else 3), "布")
                lanterns(f(263, 32, 212), 4, 6)
        else:
            for x in (214, 225, 239):
                barrow(f(x, 28, 262), "山果")
    if r == "nanjiang":
        xs, side, lo, hi = {
            "river": (291, 1, 256, 343),
            "wharf": (219, -1, 260, 338),
            "dyeworks": (135, 1, 255, 341),
        }[area]
        dx = 11 if area != "wharf" else 7
        q = 3 if side > 0 else 1
        for i, z in enumerate(range(lo + 9, hi - 3, 18)):
            if area == "dyeworks" and z == 282:
                continue
            e = f(xs + side * dx, 18, z, q)
            for u in [-5, 5]:
                e.put(u, 0, 0, k.goods(e.q, "案"))
                e.put(u, 1, 0, k.goods(e.q, "茶"))
                e.light(u, 3, 0, "朱")
            for u in range(-3, 4):
                if i % 2 == 0 or area == "dyeworks":
                    shade = ["黛", "青", "绿", "白", "青", "黛", "紫"][u + 3]
                    e.put(
                        u,
                        3,
                        -1,
                        k.one("dyeRoll" + shade, "垂染绸", textile(k, shade), (0, 0, 6, 15, 16, 9), (e.q + 2) % 4),
                    )
                    e.put(
                        u,
                        2,
                        -1,
                        k.one(
                            "dyetail" + shade + str(u % 2),
                            "垂染绸下摆",
                            textile(k, shade),
                            (0, 4 if u % 2 else 0, 6, 15, 16, 9),
                            (e.q + 2) % 4,
                        ),
                    )
                elif u % 2 == 0:
                    e.light(u, 3, -1, "朱", 1)
            if i % 2 == 1:
                bench(e.local(0, 0, -1), 2)
        for i, z in enumerate(range(lo + 3, hi, 13)):
            if area == "wharf":
                continue
            p = f(xs + side * 2, 18, z, 1 if side > 0 else 3)
            barrow(p, ["鲜", "青菜", "竹器"][i % 3], False)
            if i % 2 == 0:
                p.put(2, 0, 0, k.pot())
        for idx in sel:
            row = rows[idx]
            x, y, z = row["position"]
            q = qdir(row["facing"])
            if row["id"] == "engraving" or row["id"] == "dye":
                carpet_booth(f(x, y, z, q).local(0, 0, -2))
        for z in range(lo + 6, hi, 24):
            for x in [xs + side * 2, xs + side * 6]:
                w.put(x, 18, z, k.pot())
    if r == "donghai" and area == "coast":
        for i, z in enumerate((253, 265, 276, 289, 302)):
            barrow(f(300, 15, z, 1), "鱼" if i % 2 else "稻谷", i == 2)
        for z in (254, 274, 289):
            for u in (0, 1):
                p = f(311 + u, 15, z)
                p.fill(0, -5, 0, 0, -2, 0, k.beam)
                p.put(0, -1, 0, k.floor)
                p.put(0, 0, 0, "minecraft:barrel[facing=up,open=false]")
                if not u:
                    p.put(0, 1, 0, k.goods(p.q, "鱼"))
        for z in [271, 283, 302]:
            p = f(310, 15, z, 3)
            p.fill(-2, -1, 0, 2, -1, 0, k.floor)
            for u in (-2, 2):
                p.fill(u, -5, 0, u, -2, 0, k.beam)
            landing_net(p)
        for z in (249, 277, 300):
            lanterns(f(303, 15, z), 4, 6)
        for i in (0, 3, 5):
            x, y, z = rows[i]["position"]
            p = f(x, y, z, 1)
            if not i:
                carpet_booth(p.local(0, 0, -2))
            for u in (-3, 3):
                p.put(u, 0, 1, k.counter(p.q))
                p.put(u, 1, 1, k.goods(p.q, "鱼" if i == 3 else "陶"))
    elif r == "donghai":
        for i, z in enumerate((258, 268, 285, 306, 316)):
            barrow(f(209 if i % 2 else 216, 36, z, 1 if i % 2 else 3), "稻谷" if i % 2 else "山果")
        for z in (278, 296, 327):
            f(210, 36, z).put(0, 0, 0, k.pot())
            f(215, 36, z).put(0, 0, 0, k.pot())
    if r == "moyu" and area == "fire":
        lane_gate(f(170, 42, 265), "炉市", 5, 5, 1)
        for j, z in enumerate((272, 282, 293, 304, 315, 326, 336, 347)):
            p = f(167 if j % 2 else 174, 42, z, 1 if j % 2 else 3)
            for u in (-1, 0, 1):
                ores(p.local(u, 0, 0), ["copper_block", "iron_ore", "coal_ore", "amethyst_block"][(u + j) % 4])
            if j % 2:
                brazier(p.local(2, 0, 0))
        for v in (296, 304, 307, 317, 327):
            w.put(165, 42, v, "minecraft:anvil[facing=east]")
        for x, z in ((204, 326), (204, 312), (204, 295)):
            barrow(f(x, 43, z, 1), "炭薪")
        for z in (305, 318, 338):
            p = f(169, 42, z)
            p.pillar(0, 0, 0, 4)
            p.put(0, 5, 0, k.light("朱"))
            p.put(0, 6, 0, k.drip(p.q))
    elif r == "moyu":
        for i in sel:
            x, y, z = rows[i]["position"]
            p = f(x, y, z, 1).local(0, 0, -2)
            if i in [26, 28, 29]:
                medicine(p)
                awning_base = p.local(0, 0, 2)
                for u in range(-2, 3):
                    awning_base.put(u, 3, 1, k.blind(p.q, "紫"))
            if i in (26, 27, 29):
                for u in (-2, 2):
                    basket(p.local(u, 0, 3), "草药")
        for z in (269, 286):
            lanterns(f(351, 66, z), 3, 6)
        lane_gate(f(351, 66, 251), "悬桥", 4, 4)
    if r == "beiyuan":
        lanterns(f(110, 21, 209), 6, 5)
        for x, z in ((109, 215), (112, 220), (142, 192), (153, 191)):
            p = f(x, 21, z)
            p.fill(0, -3, 0, 0, -1, 0, k.st)
            brazier(p)
            for u in (-1, 1):
                p.put(u, 0, 0, slab("spruce"))
        for x, z in ((116, 222), (125, 208), (160, 192), (165, 196)):
            basket(f(x, 21, z), "稻谷")
        for x in [133, 152]:
            p = f(x, 21, 190)
            p.fill(0, -3, 0, 0, -1, 0, k.st)
            p.pillar(0, 0, 0, 4)
            p.put(0, 4, -1, k.bar(2))
            p.light(0, 3, -1, "朱", 1)
