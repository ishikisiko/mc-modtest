"""檐下竹帘、商品、匾额和灯架。"""

from .architecture import roof
from .kit import TERRA, node, word


def cloud_brace(p, posts, h, grade=False):
    k = p.k
    for a, b in zip(posts, posts[1:]):
        if b - a < 3:
            continue
        for u, r in [(a + 1, False), (b - 1, True)]:
            if not p.get(u, h - 1, 0):
                p.put(u, h - 1, 0, k.haunch(p.q, r, grade))
        if grade and b - a >= 4:
            for u in range(a + 2, b - 1):
                if not p.get(u, h - 1, 0):
                    p.put(u, h - 1, 0, k.grille(p.q, "冰", False))


def bamboo_blind(p, width, drop=1):
    k = p.k
    for x in range(width):
        for h in range(drop):
            b = [(k.woodlight + "x", 0, y, 8, 16, y + 2, 10) for y in range(3, 15, 3)]
            b.extend(
                [
                    (k.frame, 2, 0, 9, 3, 16, 11),
                    (k.frame, 13, 0, 9, 14, 16, 11),
                    (k.frame + "x", 0, 0, 8, 16, 2, 11),
                ]
            )
            p.put(x, -h, 0, k.unit("bamboo", "半卷竹帘", b, p.q, joins_beam=True))


def split_banner(p, length, dye, title="", style="linen"):
    k = p.k
    for x in range(length):
        m = k.mat("trim" + dye)
        h = 0 if x in [0, length - 1] else 3
        b = [
            (m, 1, h, 8, 15, 14, 9),
            (k.frame + "x", 0, 14, 6, 16, 16, 9),
            (m, 2, 13, 9, 5, 16, 10),
            (m, 11, 13, 9, 14, 16, 10),
        ]
        if title and x < len(title):
            b.append((word(title[x], style), 4, 4, 9, 12, 12, 10))
        code = "flag" + dye + str(h) + (title[x] if x < len(title) else "")
        p.put(x, 0, 0, k.unit(code, "分幅布幌", b, p.q, joins_beam=True))


def jars(p, kind="青瓷"):
    k = p.k
    a = {"青瓷": k.accent, "白瓷": k.paper, "酱瓮": TERRA, "酒坛": k.frame, "墨釉": k.mat("metal")}.get(
        kind, k.frame
    )
    d = k.gilt if kind not in ["白瓷", "青瓷"] else k.accent if kind == "白瓷" else k.paper
    b = [
        (a, 4, 0, 4, 12, 2, 12),
        (a, 3, 2, 3, 13, 4, 13),
        (a, 2, 4, 2, 14, 10, 14),
        (d, 2, 7, 2, 14, 8, 14),
        (a, 3, 10, 3, 13, 12, 13),
        (a, 5, 12, 5, 11, 15, 11),
        (d, 4, 15, 4, 12, 16, 12),
        (k.frame, 5, 15, 5, 11, 16, 11),
    ]
    if kind in ("酱瓮", "酒坛"):
        b = b[:5] + [(k.mat("cloth朱"), 4, 12, 4, 12, 14, 12), (k.woodlight, 3, 13, 3, 13, 14, 13)]
    p.put(0, 0, 0, k.unit("jar" + kind, kind, b, p.q))


def basket(p, kind="稻谷"):
    k = p.k
    a = k.woodlight + "x"
    f = k.frame
    b = [(a, 2, 0, 2, 14, 2, 14), (a, 1, 2, 1, 15, 8, 15), (f, 0, 7, 0, 16, 9, 16), (a, 1, 9, 1, 15, 10, 15)]
    if kind == "竹器":
        for x, z, h in [(2, 3, 16), (5, 8, 14), (8, 3, 15), (11, 7, 16), (3, 11, 13)]:
            b.extend([(k.woodlight, x, 10, z, x + 2, h, z + 2), (k.accent, x, h - 2, z, x + 2, h - 1, z + 2)])
    else:
        mats = {
            "枇杷": ("orange_wool", "yellow_wool"),
            "山果": ("red_wool", "orange_wool"),
            "青菜": ("moss_block", "lime_wool"),
            "稻谷": ("hay_block_top", "sandstone_top"),
            "炭薪": ("coal_block", "deepslate"),
            "草药": ("moss_block", "green_wool"),
        }
        colours = mats[kind]
        for x in (2, 6, 10):
            for z in (2, 6, 10):
                b.append(
                    (node(colours[(x // 4 + z // 4) % 2]), x, 10, z, x + 4, 12 + (2 if (x + z) % 3 else 0), z + 4)
                )
        b.append((node(colours[0]), 6, 13, 6, 10, 16, 10))
    p.put(0, 0, 0, k.unit("basket" + kind, kind + "竹篓", b, p.q))


def cabinet(p, rx, ware, tall=3):
    k = p.k
    for u in range(-rx, rx + 1):
        p.put(u, 0, 0, k.counter(p.q))
        if abs(u) == rx:
            p.fill(u, 1, 0, u, tall, 0, k.post(8))
        else:
            for i in range(1, tall + 1):
                if i % 2 == 0:
                    p.put(u, i, 0, k.one("shelfboard", "架板", k.woodlight + "x", (0, 12, 1, 16, 16, 15), p.q))
                else:
                    row = p.local(u, i, 0)
                    if ware == "陶":
                        jars(row, ["白瓷", "青瓷", "墨釉"][(u + i) % 3])
                    elif ware in ("茶", "酒") and (u + i) % 3 == 1:
                        jars(row, "酒坛")
                    elif ware == "粮":
                        basket(row, "稻谷")
                    else:
                        p.put(u, i, 0, k.goods(p.q, "纸" if ware == "书" else ware))
        p.put(u, tall + 1, 0, k.beamx(p.q))


def tray(p, ware, no):
    k = p.k
    if ware == "陶":
        jars(p, ("白瓷", "青瓷", "墨釉", "酱瓮")[no % 4])
    elif ware in ("茶", "酒") and no % 2:
        jars(p, "白瓷" if ware == "茶" else "酒坛")
    elif ware == "面" and no % 2:
        basket(p, "青菜" if no == 1 else "草药")
    elif ware == "粮":
        basket(p, "稻谷")
    elif ware == "竹":
        basket(p, "竹器")
    elif ware == "果":
        basket(p, ("山果", "枇杷", "青菜")[no % 3])
    elif ware in ("灯", "烛") and no % 2:
        p.put(0, 0, 0, k.light("朱"))
    else:
        p.put(0, 0, 0, k.goods(p.q, ware))


def post_sign(p, txt, color="red", ht=4, projection=2, way=1):
    k = p.k
    for v in range(1, projection + 1):
        p.put(0, ht, v, k.bar((p.q + 1) % 4))
    for turn in (way,):
        pp = p.local(0, ht - 1, projection, turn)
        pp.sign(0, 0, 0, txt, color, True)
    p.put(0, ht - 1, 1, k.support(p.q))


def chimney(p, h):
    k = p.k
    p.fill(0, 0, 0, 0, h - 1, 0, k.st)
    p.put(
        0,
        h,
        0,
        k.unit(
            "flue",
            "出烟帽",
            [
                (k.footmat, 0, 0, 0, 16, 3, 16),
                (k.mat("metal"), 3, 3, 3, 13, 11, 13),
                (k.stone, 2, 3, 2, 5, 11, 14),
                (k.stone, 11, 3, 2, 14, 11, 14),
                (k.footmat, 0, 11, 0, 16, 14, 16),
                (k.footmat, 2, 14, 2, 14, 16, 14),
            ],
        ),
        2,
    )


def fish_lamp(p):
    k = p.k
    red = k.mat("cloth朱")
    sc = k.mat("red_lamp")
    gold = k.mat("gold")
    orange = k.mat("cloth赭")
    pearl = k.paper
    dark = k.mat("metal")
    p.put(
        -1,
        0,
        0,
        k.unit(
            "fin_head",
            "鲤灯 · 鱼首",
            [
                (red, 4, 3, 3, 16, 13, 13),
                (red, 2, 5, 4, 5, 12, 12),
                (sc, 6, 2, 4, 16, 14, 12),
                (gold, 1, 5, 5, 3, 7, 11),
                (gold, 0, 8, 5, 3, 10, 11),
                (orange, 4, 4, 2, 14, 11, 14),
                (pearl, 6, 7, 1, 11, 12, 15),
                (dark, 7, 8, 0, 10, 11, 16),
                (pearl, 6, 2, 4, 16, 4, 12),
                (gold, 13, 4, 2, 15, 12, 14),
            ],
            p.q,
        ),
    )
    body = [
        (red, 0, 2, 3, 14, 14, 13),
        (sc, 0, 4, 2, 15, 12, 14),
        (red, 2, 13, 6, 12, 16, 10),
        (pearl, 0, 2, 3, 14, 4, 13),
        (orange, 3, 1, 0, 11, 4, 16),
        (red, 14, 5, 5, 16, 11, 11),
        (gold, 13, 5, 2, 15, 11, 14),
    ]
    for x in (1, 6, 11):
        body.extend(
            [
                (gold, x, 9, 1, x + 1, 12, 15),
                (gold, x + 1, 8, 1, x + 4, 9, 15),
                (gold, x + 4, 9, 1, x + 5, 12, 15),
                (orange, x, 5, 1, x + 3, 7, 15),
            ]
        )
    p.put(0, 0, 0, k.unit("finbody", "鲤灯 · 金鳞", body, p.q))
    p.put(
        1,
        0,
        0,
        k.unit(
            "fin_tail",
            "鲤灯 · 双尾",
            [
                (sc, 0, 5, 5, 7, 11, 11),
                (gold, 3, 4, 4, 5, 12, 12),
                (red, 5, 3, 4, 11, 13, 12),
                (orange, 9, 1, 5, 15, 6, 11),
                (sc, 9, 10, 5, 15, 15, 11),
                (gold, 12, 14, 5, 16, 16, 11),
                (gold, 12, 0, 5, 16, 2, 11),
            ],
            p.q,
        ),
    )
    for u in (-1, 1):
        p.put(u, 1, 0, k.one("pendent", "提灯绳", k.frame, (7, 0, 7, 9, 16, 9)))
    for u in range(-1, 2):
        p.put(u, 2, 0, k.bar(p.q))
    for v in (-1, -2, -3):
        p.put(0, 2, v, k.bar((p.q + 1) % 4))
    p.put(0, 1, -2, k.support(p.q))
    p.put(0, 1, -3, k.support(p.q))


def lanterns(p, span, h=5):
    k = p.k
    # 同一串灯的杆、绳结、绳段、灯身可以分别拆下。
    for u in (-span, span):
        p.pillar(u, 0, 0, h)
        p.put(u, h + 1, 0, k.wing(p.q), 2)
    for u in range(-span + 1, span):
        near = abs(u)
        low = max(0, near - 1) * 2
        low = min(low, 12)
        b = [(k.frame + "x", 0, low, 7, 16, low + 2, 9)]
        if u % 2 == 0:
            b.append((k.frame, 7, 0, 7, 9, low + 2, 9))
            p.light(u, h - 1, 0, "朱" if abs(u) == 2 or u == 0 else "白")
        for x in ([0] if u > 0 else [14]) if abs(u) > 1 else []:
            b.append((k.frame, x, low - 2, 7, x + 2, low + 1, 9))
        p.put(u, h, 0, k.unit("cord" + str(u), "灯笼绳结", b, p.q))


def path_run(p, w, v0, v1, gutter=True):
    k = p.k
    for u in range(-w, w + 1):
        for v in range(v0, v1 + 1):
            if not p.get(u, -1, v):
                continue
            vri = ((u * 31 + v * v * 13) ^ ((v + 47) * 3)) % 3
            if abs(u) == w and gutter:
                state = k.gutter(p.q, v % 4 == 1)
            elif abs(u) == w - 1:
                state = k.foot
            else:
                state = k.flag(vri, abs(u) > w - 3)
            p.put(u, -1, v, state)


def lane_gate(p, label, wide=4, high=5, grade=0):
    k = p.k
    for u in (-wide, wide):
        p.pillar(u, 0, 0, high, grade)
        p.put(u, high, 1, k.support(p.q, grade), 2)
        p.put(u, high, -1, k.support(p.q + 2, grade), 2)
    for u in range(-wide + 1, wide):
        p.put(u, high, 0, k.beamx(p.q, True))
    cloud_brace(p, [-wide, wide], high, False)
    for u in [-wide + 2, wide - 2]:
        p.light(u, high - 1, 0, "朱", 1)
    roof(p, wide + 1, 2, high + 1, 1, grade)
    p.sign(0, high, 1, label)
    p.local(0, 0, 0, 2).sign(0, high, 1, label)
