"""各州街市：沿原商铺的朝向排店，柜前保留原有的顾客站位。"""

from .architecture import bench
from .banks import brazier, sail, skiff, winch
from .extras import decorate
from .furnish import trade_details
from .hall import (
    arcade,
    court_floor,
    framed_pond,
    garden,
    perimeter,
    plaque,
    stone_lamp,
)
from .kit import DIRS, SKY, WATER, qdir, slab, stair, vec, vmat
from .market import booth, shop
from .streetlife import (
    bamboo_blind,
    basket,
    chimney,
    jars,
    lane_gate,
    lanterns,
    path_run,
)

# 索引为当前城铺位表中的序号。只有有 counter 的条目才用交易柜，其他条目只是陈列。
AREAS = {
    "lingyue": [
        ("stream", "南关下市", (203, 481, 262, 551), range(6)),
        ("tea", "泉边驿道", (111, 439, 205, 543), range(6, 9)),
        ("bridge", "桥脚茶棚", (195, 403, 267, 492), []),
        ("rice", "南坊米市", (253, 494, 317, 549), []),
        ("books", "本草书铺", (290, 414, 390, 476), [9]),
        ("supply", "行旅杂货", (318, 477, 370, 531), [10]),
    ],
    "beiyuan": [("stove", "汤铺与冬粮摊", (87, 179, 176, 235), range(6))],
    "donghai": [
        ("coast", "海边下埠", (269, 228, 341, 326), range(8)),
        ("upper", "高街商行", (185, 235, 242, 344), range(8, 26)),
    ],
    "nanjiang": [
        ("river", "长洲水廊", (268, 244, 336, 354), range(10)),
        ("wharf", "古渡百货", (185, 246, 239, 350), range(10, 19)),
        ("dyeworks", "百结绣坊", (112, 244, 177, 349), range(19, 28)),
    ],
    "ximo": [
        ("sand", "驼队货栈", (218, 104, 276, 181), range(12)),
        ("spices", "泉边香行", (235, 176, 293, 261), range(12, 25)),
        ("fruit", "绿洲果摊", (195, 238, 262, 278), range(25, 30)),
    ],
    "moyu": [
        ("fire", "百炼铸坊", (143, 252, 226, 364), range(26)),
        ("herbal", "悬桥药铺", (325, 235, 370, 314), range(26, 32)),
    ],
}
GOODS = {
    "noodles": "面",
    "tea": "茶",
    "candy": "糖",
    "lamps": "灯",
    "paper": "纸",
    "grain": "粮",
    "array": "竹",
    "diner": "面",
    "teahouse": "茶",
    "engraving": "书",
    "general": "豆",
    "baker": "馒",
    "dried_fish": "鱼",
    "seafood": "鲜",
    "fresh_fish": "鱼",
    "salted": "盐",
    "tackle": "竹",
    "pottery": "陶",
    "cloth": "布",
    "orchard": "果",
    "soup": "面",
    "bamboo": "竹",
    "dye": "布",
    "fungi": "药",
    "herbs": "药",
    "garden": "药",
    "carpet": "布",
    "fur": "布",
    "skewer": "馒",
    "silk": "布",
    "melon": "果",
    "glassware": "陶",
    "spice": "香",
    "ironwork": "铁",
    "forge": "铁",
    "stone": "陶",
    "metalware": "铁",
    "wood": "炭",
    "copper": "铁",
    "crystal": "陶",
}
SPECIAL = {
    "山茶铺": "茶",
    "鲛绡行": "布",
    "珠贝坊": "陶",
    "赶海蒸笼": "馒",
    "舟帆杂货": "布",
    "夜光杯": "陶",
    "沙葱汤": "面",
    "松烟纸墨": "纸",
    "青梅酿": "酒",
    "赤焰铁行": "铁",
    "黑陶温酒": "酒",
    "陶灯摊": "灯",
    "药王香": "香",
    "百结绣坊": "布",
    "红绫铺": "布",
    "驿口铜铃": "灯",
    "金砂琉璃": "陶",
    "西口香行": "香",
    "锻铺百货": "铁",
    "火塘夜食": "馒",
}
UPPER = "山茶铺 泉边茶楼 本草书铺 锦灯坊 羊汤铺 冬粮摊 鲛绡行 渔家小馆 小满茶楼 海味南货 晚潮酒家 赤桅布行 舟帆杂货 春潮米铺 长洲茶社 临水粉馆 靛蓝染坊 古渡百货 沅水药茶 长洲米号 百结绣坊 半篙药行 药香酒家 驼铃茶肆 驼队货栈 胡商锦铺 泉香饭庄 松烟点茶 水烟酒馆 百炼铸坊 铜壶客舍 紫晶行 铜灯作 锻铺百货 采石客栈 青露茶馆".split()
OPEN = "糖画摊 行旅摊 桂蜜糖画 盐担小铺 头网鲜鱼 青橘摊 藤篮竹器 雨后鲜菇 青藤花铺 采莲船食 山栗糖糕 竹筒甜饭 林间野果 裹枣糖 干果摊 陶灯摊 绿洲果子 金枣小摊 泉边陶器 酪饼铺 铁炉糖 火塘夜食 炭薪铺 崖边炙肉 悬桥糖铺".split()
HALLS = "百炼铸坊 赤焰铁行 玄铁锭 红炉铜器 采石客栈 磨金石".split()


def canopy_skin_index(r, i):
    return {
        "donghai": ("青", "白", "黛"),
        "lingyue": ("茶", "青", "白"),
        "beiyuan": ("朱", "赭", "棕"),
        "nanjiang": ("绿", "黛", "青"),
        "moyu": ("褐", "赭", "朱"),
        "ximo": ("青", "朱", "白"),
    }[r][i % 3]


def hook(p):
    k = p.k
    g = k.gilt
    f = k.frame
    p.put(
        0,
        0,
        0,
        k.unit(
            "fishline",
            "挂晒咸鱼",
            [
                (f, 0, 13, 7, 16, 16, 10),
                (g, 4, 9, 7, 5, 14, 9),
                (g, 11, 7, 7, 12, 14, 9),
                (SKY, 2, 3, 6, 7, 10, 10),
                (k.paper, 2, 5, 9, 7, 7, 11),
                (SKY, 3, 0, 7, 6, 3, 9),
                (SKY, 9, 2, 6, 14, 8, 10),
                (k.paper, 9, 3, 9, 14, 5, 11),
                (SKY, 10, 0, 7, 13, 2, 9),
            ],
            p.q,
        ),
    )


def on_drying_rack(p, w=2):
    k = p.k
    for x in (-w, w):
        p.pillar(x, 0, 0, 3)
    for u in range(-w + 1, w):
        p.put(u, 3, 0, k.beamx(p.q))
        hook(p.local(u, 2, 0))
    for u in (-w + 1, w - 1):
        p.put(u, 0, 0, k.goods(p.q, "鱼"))


def woven(p, w=3):
    k = p.k
    for i, q in enumerate(("黛", "朱", "青", "黄", "紫", "白", "棕")):
        if i >= w:
            break
        b = k.mat("trim" + q)
        for h in (0, -1):
            p.put(
                i,
                h,
                0,
                k.unit("panel" + q, "晾晒染布", [(b, 1, 0, 6, 15, 16, 8), (k.woodlight, 1, 1, 7, 15, 2, 9)], p.q),
            )


def arch(p, w=3, h=5):
    # 西漠廊的拱肩每侧缩进一格。楔石和拱顶的材质与墙面同源。
    k = p.k
    for sign in (-1, 1):
        p.fill(sign * w, 0, 0, sign * w, h - 1, 0, k.wall)
        p.put(sign * w, 0, 0, k.st)
        p.put(sign * w, h - 1, 0, k.foot)
        for u in range(1, w):
            rise = 1 if u < w - 1 else 2
            left = sign < 0
            b = [
                (k.mat("wall"), 0, 10, 0, 16, 16, 16),
                (k.mat("wall"), 0, 5, 0, 11, 10, 16),
                (k.mat("wall"), 0, 0, 0, 5, 5, 16),
            ]
            if not left:
                b = [(t, 16 - X, y, z, 16 - x, Y, Z) for t, x, y, z, X, Y, Z in b]
            p.put(sign * u, h - rise, 0, k.unit("archy" + str(left), "砂岩拱肩", b, p.q))
            if rise > 1:
                p.put(sign * u, h - 1, 0, k.wall)
    for x in range(-w, w + 1):
        p.put(x, h, 0, k.wall)
    for x in [-w, w]:
        p.put(x, h + 1, 0, k.foot)


def desert_house(p, name, ware, rx, idx):
    k = p.k
    shop(p, rx, 7, name, ware, high=4, overhang=0, front=2, canopy="", sign=False)
    for x in range(-rx, rx + 1):
        for z in range(-7, 4):
            for y in range(4, 15):
                if p.w.tags.get(p.at(x, y, z)) == 2:
                    p.put(x, y, z, None)
            if -6 <= z <= 2:
                p.put(x, 4, z, k.floor, 4)
                if z in (-6, 2) or abs(x) == rx:
                    p.put(x, 5, z, k.wall)
                    p.put(x, 6, z, k.drip(p.q), 2)
                if z in (2, -6) and abs(x) == rx:
                    p.put(x, 6, z, k.foot)
    arch(p.local(0, 0, 2), rx, 5)
    plaque(p.local(0, 5, 3), name)
    if idx % 2 == 0:
        for x in (-rx + 1, rx - 1):
            p.light(x, 3, 2, "白")
        p.put(1, 5, -3, k.pot())
        jars(p.local(-1, 5, -2), "青瓷")
    else:
        for x in range(-rx, rx + 1):
            p.put(x, 5, 3, k.blind(p.q, "青"), 2)
        p.sign(0, 4, 3, name, "linen")
    if ware == "布":
        woven(p.local(-rx + 1, 3, 1), max(2, rx))


def fish_deck(p, rx, title, ware, idx):
    shop(
        p,
        rx,
        7,
        title,
        ware,
        high=4,
        front=2,
        canopy="青" if idx % 2 else "白",
        stilt=True,
        hip=1,
        gable=idx % 3 == 0,
    )
    for x in (-rx + 1, rx - 1):
        hook(p.local(x, 3, 0))
    if ware == "鱼":
        p.put(-rx + 1, 0, 2, "minecraft:barrel[facing=up,open=false]")


def blacksmith(p, rx, title, ware, idx):
    k = p.k
    shop(p, rx, 9, title, ware, high=5, front=2, two=False, gable=idx % 2 == 0, hip=2, openend=False)
    for x in (-rx, rx):
        p.fill(x, 0, 2, x, 2, 2, vmat("polished_blackstone_bricks"))
        p.put(x, 3, 2, k.footpost())
    for x in (-rx + 1, rx - 1):
        for z in (-4, -3, -2):
            p.fill(x, 0, z, x, 2, z, vmat("polished_blackstone_bricks"))
        p.fill(x, 3, -4, x, 4, -2, k.st)
        chimney(p.local(x, 5, -3), 10 if x > 0 else 7)
        p.put(x, 1, -2, vmat("blast_furnace[facing=" + DIRS[p.q] + ",lit=true]"))
        p.put(
            x,
            2,
            -2,
            k.unit(
                "lavaForge",
                "燃炭炉口",
                [
                    (k.mat("metal"), 0, 0, 0, 16, 16, 16),
                    (k.mat("red_lamp"), 2, 2, 15, 14, 11, 16),
                    (k.mat("light"), 4, 2, 15, 9, 6, 16),
                ],
                p.q,
            ),
        )
        p.put(x, 0, 2, vmat("anvil[facing=north]"))
        p.put(x, 1, 2, None)
    p.put(0, 4, 0, k.beamx(p.q, True))
    for u in (-1, 1):
        p.put(u, 4, 0, "minecraft:chain[axis=y,waterlogged=false]")
        p.put(u, 3, 0, k.light("朱"))


def weatherproof(p, rx, rz, idx):
    k = p.k
    for u in (-rx, rx):
        for v in (0, 2):
            p.fill(u, 0, v, u, 1, v, k.st)
            p.put(u, 2, v, k.footpost())
    for u in range(-rx + 1, rx):
        if u not in (-1, 0, 1):
            p.put(u, 2, 0, k.grille(p.q, "长"))
    for v in range(-rz * 2, 0):
        p.put(-rx, 0, v, k.st)
        p.put(rx, 0, v, k.st)
    chimney(p.local(rx - 1, 0, -2), 11 if idx else 15)
    p.put(rx - 1, 0, -1, vmat("smoker[facing=" + DIRS[p.q] + ",lit=true]"))


def build_shop(w, idx, rows):
    r = w.r
    k = w.k
    row = rows[idx]
    name = row["name"]
    role = row["id"]
    x, y, z = row["position"]
    q = qdir(row["facing"])
    if "counter" in row:
        X, H, Z = row["counter"]
    else:
        a, b = vec(0, 1, q)
        X = x - a
        Z = z - b
    p = w.frame(X, y, Z, q).local(0, 0, -1)
    distances = []
    for b in rows:
        if b is row:
            continue
        bx, by, bz = b["position"]
        u, v = vec(bx - x, bz - z, -q)
        if abs(v) <= 7:
            distances.append(abs(u))
    dist = min(distances, default=12)
    rx = 4 if dist >= 10 else (3 if dist >= 7 else 2)
    if name == "夜光杯":
        rx = 2  # 山墙内退一格，让出城主府石阶。
    awning = canopy_skin_index(r, idx)
    ware = SPECIAL.get(name, GOODS[role])
    stilt = r == "nanjiang"
    if name in OPEN:
        if r == "beiyuan":
            bench(p.local(0, 0, -2), 1)
        booth(p.local(0, 0, 1), name, ware, awning, 2 if len(name) <= 3 else 3)
        if r in ("nanjiang", "donghai", "ximo"):
            for x0 in (-2, 2):
                if not p.get(x0, 0, -1):
                    basket(p.local(x0, 0, -1), "山果" if ware == "果" else "竹器")
        elif r == "moyu":
            brazier(p.local(-3, 0, 0))
    elif r == "ximo" and name not in UPPER:
        desert_house(p, name, ware, rx, idx)
    elif r == "moyu" and name in HALLS:
        blacksmith(p, rx, name, ware, idx)
    elif r == "donghai" and name not in UPPER and ware in ("鱼", "盐", "鲜", "馒"):
        fish_deck(p, rx, name, ware, idx)
    else:
        two = name in UPPER
        ht = 5 if two or name in ("驿路粮行", "铜灯作", "沪上铁行") else 4
        textile = ware in ["布", "药", "香", "纸"]
        # 收进背面的檐口，避开半篙药行的老树和沿河民居。临街的柜面保持原址。
        depth = {"蒸鱼廊": 5, "半篙药行": 7, "鲛绡行": 7, "百结绣坊": 7}.get(name, 9 if two else 7)
        shop(
            p,
            rx,
            depth,
            name,
            ware,
            two=two,
            high=ht,
            roof_shift=1 if name == "鲛绡行" else 0,
            hip=2 if two or rx > 3 else 1,
            canopy=awning if not two and idx % 3 != 1 else "",
            gable=idx % 3 == 0 and name not in ("羊汤铺", "山茶铺", "长洲茶社"),
            overhang=1 if dist >= 2 * rx + 2 else 0,
            stilt=stilt,
        )
        if r == "beiyuan":
            weatherproof(p, rx, 4 if two else 3, idx)
        if r == "lingyue" and two:
            for u in (-rx + 1, rx - 1):
                p.put(u, ht + 1, 1, k.pot())
        if textile:
            woven(p.local(-rx + 1, 3, 1), 2)
        if ware == "灯":
            for a in range(-rx + 1, rx):
                p.light(a, ht - 1, 1, "朱" if a % 2 else "白", 0 if a % 2 else 1)
        if ware in ("茶", "酒", "面", "馒") and two:
            for u in (-rx + 1, rx - 1):
                p.put(u, 0, -2, k.goods(p.q, "案"))
                p.put(u, 1, -2, k.goods(p.q, "茶"))
        if stilt:
            for u in (-rx, rx):
                p.put(u, 2, 2, k.post(10))
            bamboo_blind(p.local(-rx + 1, ht - 1, 1), 2)
        if r == "ximo" and two:
            arch(p.local(0, 0, 2), rx, ht)
            plaque(p.local(0, ht, 3), name)
        if r == "moyu":
            for u in (-rx, rx):
                p.fill(u, 0, 2, u, 1, 2, k.st)
        if r == "donghai" and two:
            for x1 in (-2, 2):
                p.light(x1, ht + 3, 1, "白", 1)
    # 原有有效柜台绑定，纯陈列铺使用同样的柜体造型，但没有交易功能。
    if "counter" not in row:
        proto = k.counter(q)
        for u in range(-rx, rx + 1):
            if p.get(u, 0, 1) == proto:
                p.put(u, 0, 1, k.counter(q, display=True))
    return p


def moor(p, cover):
    # 只在真实水域安放篷船；原有木栈桥或岸地占用的泊位留空。
    for du in (0, 2, -2, 3, -3):
        for dv in (0, 3, -3):
            b = p.local(du, 0, dv)
            if all(
                b.get(u, -1, v) == WATER and not b.get(u, j, v)
                for u in (-1, 0, 1)
                for v in range(-5, 6)
                for j in (0, 1, 2, 3)
            ):
                skiff(b, cover)
                return


def streets(w, r, area):
    k = w.k

    def f(x, y, z, q=0):
        return w.frame(x, y, z, q)

    if r == "lingyue":
        if area == "stream":
            path_run(f(234, 34, 517), 5, -10, 21)
            for u in (222, 244):
                for z in (520, 541):
                    garden(f(u, 34, z), 2, 2)
            for i, z in enumerate([535, 522]):
                p = f(230, 34, z)
                for x in range(7):
                    p.put(x, 0, 0, k.floor)
                    for v in (-1, 1):
                        p.put(x, 0, v, k.floor)
                for x in (0, 6):
                    for v in (-1, 1):
                        p.put(x, 0, v, stair("spruce", 1 if x == 0 else 3))
                    p.put(x, 0, 0, stair("spruce", 1 if x == 0 else 3))
            for z in range(513, 540):
                for x in (232, 233, 234):
                    if not w.tags.get((x, 34, z)) and w.info((x, 34, z)) == "":
                        w.put(x, 32, z, k.foot)
                        w.put(x, 33, z, WATER)
            for x in [231, 235]:
                for z in range(513, 540):
                    if not (521 <= z <= 523 or 534 <= z <= 536):
                        w.put(x, 34, z, k.rail(1) if z % 5 else k.footpost())
            lane_gate(f(234, 34, 543), "下市", 4, 5)
            for x, z in ((227, 525), (240, 526), (230, 510), (237, 537)):
                stone_lamp(f(x, 34, z))
            # 柜台之间以临溪双廊收住空地。前面是高低不同的挡檐，内侧留出绕店的小巷。
            arcade(f(222, 34, 522, 1), 4, 4, True, False, (0,), 1)
            arcade(f(246, 34, 521, 3), 4, 4, True, False, (0,), 1)
            for x, z, q in ((227, 533, 1), (242, 531, 3), (226, 513, 1), (239, 516, 3)):
                bench(f(x, 34, z, q), 1)
                f(x, 34, z, q).put(2, 0, 0, k.pot())
            for x, z in [(237, 514), (228, 529), (238, 536)]:
                p = f(x, 34, z)
                p.put(0, 0, 0, k.goods(0, "案"))
                p.put(0, 1, 0, k.goods(0, "茶"))
                for d in [-1, 1]:
                    p.put(d, 0, 0, slab("spruce"))
            perimeter(f(211, 34, 540, 1), 43, 3, True)
            # 东墙在南坊巷和民居接巷留口。
            for end, span in ((540, 16), (520, 18), (499, 2)):
                perimeter(f(256, 34, end, 1), span, 3, True)
            lane_gate(f(232, 34, 510), "松泉街", 4, 5)
        elif area == "tea":
            framed_pond(f(162, 34, 506), 6, 5)
            garden(f(151, 34, 505), 3, 4)
            path_run(f(161, 34, 512, 1), 3, -23, 16)
            lane_gate(f(195, 34, 470, 2), "泉市", 4, 4)
            arcade(f(181, 34, 470), 7, 4, True, False)
            arcade(f(180, 34, 515, 3), 5, 5, True, False, (0,), 1)
            for x in (145, 156, 171, 185):
                garden(f(x, 34, 528), 3, 3)
            for z in (503, 508):
                stone_lamp(f(154, 34, z))
            for x in (159, 165):
                bench(f(x, 34, 513, 2), 1)
        elif area == "books":
            arcade(f(350, 36, 439, 3), 6, 4, False, False)
            court_floor(f(340, 36, 439), -5, -3, 5, 5)
            for i in (-5, 5):
                stone_lamp(f(340 + i, 36, 441))
            bench(f(336, 36, 440, 1), 1)
            perimeter(f(347, 36, 425, 2), 18, 3, True)
        elif area == "supply":
            for x in (330, 345):
                garden(f(x, 34, 508), 2, 2)
            lane_gate(f(337, 34, 518, 2), "山驿", 4, 5)
    elif r == "beiyuan":
        path_run(f(110, 21, 213), 3, -11, 13)
        path_run(f(149, 21, 189, 1), 3, -20, 17)
        for x, z in ((107, 218), (115, 207), (129, 194), (154, 195)):
            brazier(f(x, 21, z))
        for x, z in ((106, 217), (113, 207), (142, 194)):
            bench(f(x, 21, z, 1), 1)
        for i in range(18):
            p = f(99, 21, 205 + i)
            p.put(0, 0, 0, "minecraft:snow_block")
            p.put(0, 1, 0, "minecraft:snow[layers=2]")
        lane_gate(f(110, 21, 228), "暖市", 4, 4)
        for x, z in [(112, 222), (112, 211), (126, 201), (143, 195)]:
            p = f(x, 21, z)
            p.fill(0, -3, 0, 0, -1, 0, k.foot)
            basket(p, "炭薪")
        for x in range(115, 123):
            f(x, 21, 224).put(0, 0, 0, k.rail(0))
        routes = {(x, z) for road in w.c["roads"] for x, _, z in road["points"]}
        for x in range(105, 116):
            for z in range(202, 224):
                if abs(x - 110) > 3 and (x, z) not in routes and not w.get((x, 21, z)) and w.get((x, 20, z)):
                    w.put(x, 21, z, "minecraft:snow[layers=1]")
    elif r == "donghai":
        if area == "coast":
            path_run(f(303, 15, 272), 4, -34, 38)
            for z in (247, 268, 286, 305):
                for x in range(307, 320):
                    y = 14 - min(2, max(0, x - 307))
                    for dz in (-1, 0, 1):
                        w.put(x, y, z + dz, k.floor if x >= 310 else k.st)
                    if x in (308, 309):
                        for dz in (-1, 0, 1):
                            w.put(x, y + 1, z + dz, stair("spruce", 3))
                    if x in (312, 318):
                        for v in (-2, 2):
                            f(x, 13, z + v).fill(0, -5, 0, 0, 0, 0, k.beam)
                            w.put(x, 14, z + v, k.light("白", False))
                moor(f(322, 12, z), "canvas" if z % 2 else "black_mat")
            for z in (249, 278, 297):
                winch(f(311, 13, z, 1), 7)
            for z in (258, 266, 290, 301):
                on_drying_rack(f(307, 15, z, 3))
            for z in (262, 270, 294):
                w.put(306, 15, z, "minecraft:barrel[facing=up,open=false]")
            lane_gate(f(302, 15, 311), "鱼市", 4, 5)
        else:
            path_run(f(212, 36, 290), 4, -43, 44)
            for z in (256, 274, 294, 314):
                lanterns(f(212, 36, z), 4, 5)
            for z in (266, 304, 323):
                on_drying_rack(f(216, 36, z, 3))
            lane_gate(f(212, 36, 334), "潮港高街", 5, 5)
    elif r == "nanjiang":
        xs, side, lo, hi = {
            "river": (291, 1, 256, 343),
            "wharf": (219, -1, 260, 338),
            "dyeworks": (135, 1, 255, 341),
        }[area]
        dx = 11 if area != "wharf" else 7
        for z in range(lo, hi + 1):
            for i in range(0, dx + 1):
                x = xs + side * i
                w.put(x, 17, z, k.floor if i not in (3, dx) else k.plank)
                if (z - lo) % 5 == 0 and i in (2, dx):
                    f(x, 18, z).fill(0, -7, 0, 0, -1, 0, k.beam)
            if (z - lo) % 19 > 4:
                w.put(xs + side * dx, 18, z, k.rail(1))
        for z in range(lo + 9, hi - 3, 18):
            # 这里原有的树冠覆盖一跨。保留树和通道，把这一跨让作露天晒台。
            if area == "dyeworks" and z == 282:
                for edge in (277, 289):
                    bench(f(145, 18, edge, 3), 1, False)
                continue
            p = f(xs + side * dx, 18, z, 3 if side > 0 else 1)
            arcade(p, 6, 4, False, True, (-2, 2), 1)
            if area == "dyeworks":
                woven(p.local(-4, 3, 1), 6)
            else:
                bamboo_blind(p.local(-3, 3, 1), 2)
        for z in range(lo + 2, hi, 19):
            for u in range(dx + 1, dx + 16):
                x = xs + u * side
                height = max(14, 17 - max(0, u - dx - 2))
                for v in (-1, 0, 1):
                    w.put(x, height, z + v, k.floor)
                    if dx + 2 < u < dx + 6:
                        w.put(x, height + 1, z + v, stair("spruce", 3 if side == 1 else 1))
                if u % 5 == 0:
                    for v in (-1, 1):
                        f(x, height, z + v).fill(0, -4, 0, 0, 1, 0, k.beam)
                        w.put(x, height + 2, z + v, k.light("白", False))
            moor(f(xs + (dx + 18) * side, 14, z), "black_mat")
        for z in range(lo + 13, hi, 24):
            lanterns(f(xs + side * 5, 18, z), 3, 5)
    elif r == "ximo":
        if area != "fruit":
            x, y, a, b = (247, 36, 117, 168) if area == "sand" else (263, 32, 188, 246)
            path_run(f(x, y, b), 4, a - b, 2)
            for i, z in enumerate(range(a + 5, b - 1, 16)):
                if i % 2 == 0:
                    sail(f(x - 3, y, z, 1), 7, "indigo" if z % 3 else "canvas")
            for z in (a + 10, b - 5):
                for u in [-3, 3]:
                    jars(f(x + u, y, z), "青瓷" if u < 0 else "酱瓮")
            lane_gate(f(x, y, b + 4), "泉驿" if area == "sand" else "香市", 4, 5)
        else:
            framed_pond(f(233, 28, 267), 6, 2)
            arcade(f(229, 28, 254), 14, 4, True, False)
    else:
        if area == "fire":
            path_run(f(170, 42, 305), 4, -42, 48)
            for z in (279, 305, 332):
                for x in (167, 174):
                    brazier(f(x, 42, z))
            for z in (276, 314, 343):
                lanterns(f(170, 42, z), 4, 6)
            for z in (292, 316, 338):
                winch(f(211, 43, z, 1), 8)
                for dz in (-3, 3):
                    brazier(f(208, 43, z + dz))
            for z in range(275, 348):
                w.put(212, 42, z, k.st)
                if z % 6 and min(abs(z - 286), abs(z - 330)) > 2:
                    w.put(212, 43, z, k.rail(1))
            lane_gate(f(170, 42, 354), "百炼街", 5, 6, 1)
        else:
            path_run(f(351, 66, 270), 4, -20, 31)
            for z in (261, 274, 289):
                garden(f(356, 66, z), 2, 2)
                bask = f(349, 66, z)
                basket(bask, "草药")
            lane_gate(f(350, 66, 302), "药市", 3, 5)


def market_patch(w, area, sel):
    rows = w.c["market"]
    streets(w, w.r, area)
    for i in sel:
        build_shop(w, i, rows)
    trade_details(w, area, rows, sel)
    decorate(w, area)
    verify_markets(w, sel)


def verify_markets(w, sel):
    for i in sel:
        row = w.c["market"][i]
        x, y, z = row["position"]
        # 柜前原有操作位保留净高，脚下补同材质踏面。
        if not w.get((x, y - 1, z)):
            w.put(x, y - 1, z, w.k.pave)
        for j in (y, y + 1):
            if w.get((x, j, z)):
                w.put(x, j, z, None)
        if "counter" in row:
            a, b, c = row["counter"]
            if w.info((a, y, c)) != "交易柜台" or not w.info((a, b, c)):
                raise ValueError((w.r, "铺面不在柜台原址", row["name"], (a, y, c)))
