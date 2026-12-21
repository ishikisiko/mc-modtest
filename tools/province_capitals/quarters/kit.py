"""本地 +z 朝街面，格内采用十六分之一格整数坐标。"""

from __future__ import annotations

from functools import lru_cache
from typing import TYPE_CHECKING

if TYPE_CHECKING:
    from .district import District
from collections import defaultdict
from dataclasses import dataclass

from .surfaces import approach_stone, palette


def vec(u, v, q):
    return ((u, v), (v, -u), (-u, -v), (-v, u))[q % 4]


DIRS = ("south", "east", "north", "west")
HANGING_CHAIN = "minecraft:chain[axis=y,waterlogged=false]"


def qdir(facing):
    return DIRS.index(facing)


def node(texture):
    return "minecraft:block/" + texture


def yx(texture):
    return "yuanxian:block/" + texture


def timber(role):
    return yx("lord_manors/manor_town_" + role)


def th(role):
    return yx("tianheng/tianheng_" + role)


def vmat(id):
    return "minecraft:" + id


def facing(p, q):
    return "minecraft:" + p + "[facing=" + DIRS[q % 4] + "]"


def slab(name, half="bottom"):
    return f"minecraft:{name}_slab[type={half},waterlogged=false]"


def stair(name, q):
    return f"minecraft:{name}_stairs[facing={DIRS[q % 4]},half=bottom,shape=straight,waterlogged=false]"


FLAG = "yuanxian:manor_town_grey_flagstone"
STONE = "yuanxian:manor_town_grey_ashlar"
STREET = "yuanxian:manor_town_warm_setts"
DARK = node("dark_oak_planks")
PINE = node("spruce_planks")
SAND = node("birch_planks")
BRASS = th("gold")
PAPER = th("grille")
GREEN = th("ink_jade")
BLACK = timber("forged_iron")
TERRA = node("red_terracotta")
SKY = node("cyan_terracotta")
WATER = "minecraft:water[level=0]"
GRASS = "minecraft:grass_block[snowy=false]"
lamps = {"朱": node("red_wool"), "白": th("lamp"), "黄": node("orange_wool"), "青": node("cyan_wool")}
cloth = {
    "朱": node("red_wool"),
    "青": node("cyan_wool"),
    "白": node("white_wool"),
    "黄": node("yellow_wool"),
    "黛": node("blue_wool"),
    "赭": node("orange_wool"),
    "绿": node("green_wool"),
    "紫": node("purple_wool"),
    "棕": node("brown_wool"),
}


def word(char, ink):
    return f"glyph:{ink}:{char}"


def full(tex):
    return (tex, 0, 0, 0, 16, 16, 16)


class Kit:
    def __init__(self, r):
        self.r = r
        self.fabric = {
            "donghuang": "朱",
            "beiyuan": "赭",
            "lingyue": "青",
            "donghai": "黛",
            "ximo": "黛",
            "nanjiang": "绿",
            "moyu": "朱",
            "zhongzhou": "朱",
        }[r]
        self.plinth = STONE
        self.textures = {}
        self.parts = {}
        t, f, l, g, s, h, red = palette(r, self.textures)
        self.tile = t
        self.frame = f
        self.woodlight = l
        self.stone = s
        self.wood = f
        self.finish = red
        self.gilt = self.mat("gold")
        self.paper = self.mat("silk")
        self.accent = self.mat("bronze")
        self.edge = self.mat("fascia")
        self.chip = self.mat("engrave")
        self.footmat = h
        self.roofmat = (self.mat("edge"), self.tile, f + "x")
        self.beam = self.unit("frame", "栗木方柱", [full((f, self.mat("end"), self.mat("end")))])
        self.roof = self.unit("course", "整格青瓦", [full(self.roofmat)])
        self.floor = self.unit("deck", "杉木楼板", [full(l + "x")])
        self.st = self.unit("brick", "青砖墙脚", [full(s)])
        self.wall = self.unit("lime", "细砂粉墙", [full(g)])
        self.paint = self.unit("red", "漆木板壁", [full(red)])
        self.foot = self.unit("foundation", "条石基座", [full(h)])
        self.approach = approach_stone(r, self.textures)
        self.pave = self.flag()
        self.plank = self.unit("floorbeam", "栗木梁", [full(f + "x")])
        self.lintel_contacts = {self.wall, self.paint, self.beam, self.plank, self.st, HANGING_CHAIN}
        self.lintels = set()

    def mat(self, code):
        return "quarter:" + self.r + "/" + code

    def coping(self, q):
        # 垂带两侧各收进一分，压顶保持整格宽，灯座与通行面标高不变。
        return self.unit("foundationCap", "垂带压顶石", [
            (self.mat("cheek"), 1, 0, 0, 15, 13, 16),
            (self.mat("cap"), 0, 13, 0, 16, 16, 16),
        ], q)

    def step(self, q):
        from province_capitals.renovation.steps import tread
        return tread(self.approach, vec(0, 1, q) if q is not None else None)

    @lru_cache(None)
    def flag(self, no=0, tiny=False):
        return self.unit(
            "path" + str(no) + str(tiny),
            "街面小砖" if tiny else "条石地坪",
            [full(self.mat(("setts" if tiny else "pave") + str(no)))],
        )

    def unit(self, code, title, boxes, q=0, *, joins_beam=False):
        # 一套形状只有一个定义，四个水平朝向共用。编号在城市完工后按用到的形状分组。
        if code in self.parts and self.parts[code] != (title, boxes):
            raise ValueError(("构件编号重复", self.r, code, title))
        self.parts[code] = (title, boxes)
        state = f"@{code}/{q % 4}"
        if joins_beam:
            self.lintel_contacts.add(state)
        return state

    def one(self, code, title, tex, box, q=0):
        return self.unit(code, title, [(tex, *box)], q)

    @lru_cache(None)
    def seated(self, state):
        """瓦坡、翘角和叠梁保留原轮廓，底面用同一格内的垫木接到墙头。"""
        code, turn = state[1:].rsplit("/", 1)
        title, boxes = self.parts[code]
        bottom = min(box[2] for box in boxes)
        if not bottom:
            return state
        base = [box for box in boxes if box[2] == bottom]
        board = (self.frame + "x", 0, 0, min(box[3] for box in base), 16, bottom, max(box[6] for box in base))
        return self.unit(code + "_seated", title, [board, *boxes], int(turn))

    @lru_cache(None)
    def half(self, upper=False, snow=False):
        if snow and not upper:
            return self.unit(
                "snowtile", "覆雪半瓦", [(self.roofmat, 0, 0, 0, 16, 8, 16), (node("snow"), 0, 8, 0, 16, 10, 16)]
            )
        return self.one(
            "tileTop" if upper else "tileLower",
            "上半瓦" if upper else "下半瓦",
            self.roofmat,
            (0, 8 if upper else 0, 0, 16, 16 if upper else 8, 16),
        )

    @lru_cache(None)
    def ridge(self, q, tip=0):
        t = self.mat("ridge")
        head = self.mat("roll")
        pieces = [
            (t, 0, 0, 2, 16, 3, 14),
            (t, 0, 3, 4, 16, 7, 12),
            (head, 0, 7, 5, 16, 10, 11),
            (head, 0, 10, 6, 16, 11, 10),
        ]
        if tip:
            pieces += [(t, 7, 3, 2, 16, 11, 14), (t, 10, 11, 3, 16, 14, 13), (head, 12, 14, 4, 16, 16, 12)]
            if tip == 2:
                pieces.extend([(self.gilt, 7, 5, 1, 10, 8, 15), (self.gilt, 11, 10, 2, 14, 12, 14)])
        return self.unit("ridge" + str(tip), ("通脊", "起翘脊头", "包铜脊头")[tip], pieces, q)

    @lru_cache(None)
    def chi(self, q):
        t = self.mat("ridge")
        sl = self.mat("roll")
        return self.unit(
            "dragon",
            "螭吻脊饰",
            [
                (t, 6, 0, 3, 16, 3, 13),
                (sl, 9, 3, 4, 15, 8, 12),
                (t, 11, 8, 5, 16, 12, 11),
                (sl, 13, 12, 6, 16, 15, 10),
                (self.gilt, 8, 1, 2, 11, 4, 14),
                (t, 2, 3, 5, 10, 6, 11),
                (t, 0, 1, 6, 5, 4, 10),
                (self.gilt, 7, 5, 4, 9, 7, 12),
                (self.gilt, 10, 7, 4, 12, 9, 12),
            ],
            q,
        )

    @lru_cache(None)
    def crest(self, q, tip, grand, half=False):
        # 脊座落在两坡交点，端部顺着正脊挑起。屋面不再压一排整格厚的脊墙。
        d = 6 if half else 0
        side = self.mat("ridge")
        top = self.mat("roll")
        border = self.gilt if grand else self.stone
        b = [
            (side, 0, 0, 0, 16, d + 2, 16),
            (side, 0, d + 2, 2, 16, d + 4, 14),
            (border, 0, d + 4, 3, 16, d + 5, 13),
            (side, 0, d + 5, 4, 16, d + 8, 12),
            (top, 0, d + 8, 5, 16, d + 10, 11),
        ]
        if tip:
            b.extend([(side, 6, d + 2, 2, 16, min(16, d + 9), 14), (side, 10, d + 9, 2, 16, 16, 14)])
        return self.unit("cr" + str(tip) + str(grand) + str(half), "垫花脊头" if tip else "压顶通脊", b, q)

    @lru_cache(None)
    def wing(self, q, high=False):
        tile = self.mat("ridge")
        shine = self.mat("roll")
        colour = self.gilt if high else self.footmat
        return self.unit(
            "fin" + str(high),
            "翘角勾头",
            [
                (tile, 0, 0, 2, 16, 4, 14),
                (shine, 5, 4, 4, 16, 7, 12),
                (tile, 9, 7, 4, 16, 9, 12),
                (shine, 12, 9, 5, 16, 12, 11),
                (colour, 7, 2, 1, 9, 4, 15),
            ],
            q,
        )

    @lru_cache(None)
    def soffit(self, q, grade=False):
        mat = self.frame + "x"
        mid = self.edge if grade else self.frame + "x"
        b = [(mat, 0, 12, 0, 16, 16, 14), (mid, 0, 9, 3, 16, 13, 12), (self.woodlight + "x", 0, 8, 3, 16, 9, 13)]
        for x in (2, 10):
            b.extend([(self.frame, x, 10, 0, x + 4, 15, 15), (self.mat("end"), x, 10, 14, x + 4, 14, 16)])
            if grade:
                b.append((self.gilt, x + 1, 11, 15, x + 3, 13, 16))
        return self.unit("soffit" + str(grade), "飞椽与连檐", b, q)

    @lru_cache(None)
    def bar(self, q):
        return self.unit(
            "bar",
            "榫接吊架",
            [(self.frame + "x", 0, 1, 5, 16, 6, 11), (self.woodlight + "x", 0, 5, 5, 16, 6, 11)],
            q,
        )

    @lru_cache(None)
    def gutter(self, q, drain=False):
        d = self.footmat
        pieces = [(self.mat("metal"), 0, 0, 0, 16, 12, 16), (d, 0, 11, 0, 5, 16, 16), (d, 11, 11, 0, 16, 16, 16)]
        if drain:
            pieces.extend((self.mat("metal"), 5, 13, z, 11, 16, z + 1) for z in [0, 4, 8, 12, 15])
        return self.unit("gutter" + str(drain), "沟盖" if drain else "凹石水槽", pieces, q)

    @lru_cache(None)
    def drip(self, q, level=0):
        return dict(self.shingle(q, 0, 0, 0, 0, False, level))[0]

    @lru_cache(None)
    def shingle(self, q, step, lift, side, cover, snow, grade, variant=0):
        # 不同瓦口、勾头和垂脊都在单格边界内收住。上层的垄瓦始终先落在下方的望板上。
        state = "w" + ".".join(map(str, (step, lift, side, cover, int(snow), int(grade), variant)))
        t = self.mat("course" + str(variant))
        e = self.mat("edge")
        f = self.frame + "x"
        field = (e, t, f)
        roll = (e, self.mat("roll"), f)
        ridge = self.mat("ridge")
        recipes = defaultdict(list)

        def box(mat, x, y, z, X, Y, Z):
            for layer in range(y // 16, (Y - 1) // 16 + 1):
                recipes[layer].append((mat, x, max(0, y - layer * 16), z, X, min(16, Y - layer * 16), Z))

        if step == 0:
            levels = [(0, 8, 7), (8, 16, 5)]
        elif step == 1:
            levels = [(0, 8, 14), (8, 16, 10)]
        elif step == 2:
            levels = [(0, 8, 6), (8, 16, 2)]
        elif step == 3:
            levels = [(0, 8, 14), (8, 16, 10)]
        else:
            levels = [(0, 4, 14), (4, 8, 10), (8, 12, 6), (12, 16, 2)]
        base = lift - 5 if step == 0 else lift - 6 if step == 2 else lift - 8 if step == 4 else lift
        for a, b, h in levels:
            z = h + lift
            box(field, 0, base, a, 16, z, b)
            for x in (2, 10):
                box(roll, x, z, a, x + 4, z + 2, b)
            if snow:
                box(node("snow"), 0, z + 1, a, 16, z + 3, b)
            if side:
                l = 0 if side < 0 else 10
                box(ridge, l, z, a, l + 6, z + 4, b)
                box(roll, l + 1, z + 4, a, l + 5, z + 6, b)
            if cover:
                m = 12 - b // 2 if cover > 0 else b // 2 - 2
                m = max(0, min(m, 8))
                box(ridge, m, z, a, m + 8, z + 3, b)
                box(roll, m + 1, z + 3, a, m + 7, z + 5, b)
        if step == 0:
            box(f, 0, lift - 2, 1, 16, lift + 2, 13)
            box(self.edge if grade else self.frame + "x", 0, lift - 1, 12, 16, lift + 3, 16)
            for x in (2, 10):
                box(self.mat("ridge"), x - 1, lift + 2, 14, x + 5, lift + 6, 16)
                box(roll, x, lift + 1, 14, x + 4, lift + 7, 16)
                box(self.mat("roll"), x + 1, lift + 3, 15, x + 3, lift + 5, 16)
        name = (
            "覆雪瓦"
            if snow
            else ("翘角" if lift else "垂脊" if side or cover else "滴水瓦当" if step == 0 else "筒瓦坡")
        )
        return tuple((i, self.unit(state + "/" + str(i), name, b, q)) for i, b in sorted(recipes.items()))

    @lru_cache(None)
    def post(self, size=12, paint=False):
        m = (16 - size) // 2
        return self.unit(
            "post" + str(size) + str(paint),
            "漆木柱" if paint else "栗木柱",
            [(self.finish if paint else self.frame, m, 0, m, 16 - m, 16, 16 - m)],
            joins_beam=True,
        )

    @lru_cache(None)
    def footpost(self, paint=False):
        t = self.footmat
        f = self.finish if paint else self.frame
        return self.unit(
            "foot" + str(paint),
            "须弥石础" if paint else "柱础与抱箍",
            [
                (t, 0, 0, 0, 16, 2, 16),
                (t, 1, 2, 1, 15, 4, 15),
                (self.stone, 2, 4, 2, 14, 6, 14),
                (t, 1, 6, 1, 15, 7, 15),
                (f, 2 if paint else 3, 7, 2 if paint else 3, 14 if paint else 13, 16, 14 if paint else 13),
                (self.gilt if paint else self.mat("metal"), 2, 8, 2, 14, 10, 14),
            ],
            joins_beam=True,
        )

    @lru_cache(None)
    def collar(self, q):
        f = self.finish
        return self.unit(
            "collar",
            "柱头束带",
            [
                (f, 2, 0, 2, 14, 16, 14),
                (self.gilt, 1, 6, 1, 15, 7, 15),
                (self.mat("painted"), 1, 8, 1, 15, 13, 15),
                (self.gilt, 1, 13, 1, 15, 14, 15),
            ],
            q,
            joins_beam=True,
        )

    @lru_cache(None)
    def beamx(self, q, grand=False):
        f = self.frame + "x"
        kind = 1 if grand else 0
        boards = [
            (f, 0, 6, 3, 16, 15, 13),
            (f, 0, 14, 1, 16, 16, 15),
            (self.mat("painted") if grand else f, 0, 4, 2, 16, 6, 14),
        ]
        if grand:
            boards.extend(
                [
                    (self.edge, 0, 6, 1, 16, 13, 15),
                    (self.gilt, 0, 12, 1, 16, 13, 15),
                    (self.gilt, 0, 5, 1, 16, 6, 15),
                ]
            )
        state = self.unit("beams" + str(kind), "青地描金枋" if grand else "檐下叠梁", boards, q, joins_beam=True)
        self.lintels.add(state)
        return state

    @lru_cache(None)
    def bracket(self, q, grade=0):
        f = self.frame
        head = self.accent if grade else self.frame + "x"
        boxes = [
            (self.finish if grade else f, 3, 0, 3, 13, 5, 13),
            (f, 1, 3, 1, 15, 6, 15),
            (head, 0, 6, 4, 16, 9, 12),
            (f, 4, 6, 0, 12, 9, 16),
            (f, 0, 12, 1, 16, 16, 15),
            (f, 3, 9, 1, 13, 12, 15),
            (self.chip, 1, 9, 3, 15, 12, 13),
        ]
        if grade:
            boxes.extend([(self.gilt, 6, 7, 15, 10, 9, 16), (self.edge, 0, 12, 0, 16, 15, 16)])
        return self.unit("bracket" + str(grade), "十字叠斗" if grade else "柱头坐斗", boxes, q, joins_beam=True)

    @lru_cache(None)
    def support(self, q, fine=0):
        f = self.frame
        boxes = [
            (f, 1, 13, 0, 15, 16, 16),
            (f, 4, 9, 0, 12, 13, 14),
            (f, 5, 5, 0, 11, 9, 10),
            (f, 5, 1, 0, 11, 5, 5),
            (f, 3, 3, 0, 13, 6, 7),
            (self.chip, 2, 8, 9, 14, 11, 12),
            (self.mat("end"), 5, 9, 13, 11, 13, 15),
        ]
        if fine:
            boxes.extend([(self.accent, 1, 11, 1, 15, 14, 15), (self.gilt, 4, 14, 15, 12, 15, 16)])
        return self.unit("corbel" + str(fine), "出挑托木", boxes, q, joins_beam=True)

    @lru_cache(None)
    def haunch(self, q, mirror=False, grand=False):
        f = self.frame + "x"
        pieces = [
            (f, 0, 13, 3, 16, 16, 13),
            (f, 0, 10, 4, 12, 13, 12),
            (f, 0, 7, 5, 8, 10, 11),
            (f, 0, 3, 5, 5, 7, 11),
            (self.chip, 1, 7, 4, 7, 13, 12),
            (f, 0, 1, 6, 3, 3, 10),
        ]
        if grand:
            pieces.extend([(self.gilt, 8, 11, 3, 12, 12, 13), (self.accent, 0, 4, 4, 3, 9, 12)])
        if mirror:
            pieces = [(t, 16 - X, y, z, 16 - x, Y, Z) for t, x, y, z, X, Y, Z in pieces]
        return self.unit("haunch" + str(mirror) + str(grand), "镂花雀替", pieces, q, joins_beam=True)

    @lru_cache(None)
    def grille(self, q, style="方", light=True):
        f = self.frame
        p = [
            (f, 0, 0, 7, 16, 1, 12),
            (f, 0, 15, 7, 16, 16, 12),
            (f, 0, 1, 7, 1, 15, 12),
            (f, 15, 1, 7, 16, 15, 12),
        ]
        if light:
            p.append((self.paper, 1, 1, 7, 15, 15, 8))
        if style == "长":
            for i in (4, 8, 12):
                p.append((f, i, 1, 8, i + 1, 15, 10))
            p.extend([(f, 1, 11, 8, 15, 12, 10), (f, 1, 4, 8, 15, 5, 10)])
        elif style == "回":
            p.extend(
                [
                    (f, 1, 4, 8, 15, 5, 10),
                    (f, 1, 11, 8, 15, 12, 10),
                    (f, 4, 1, 8, 5, 15, 10),
                    (f, 11, 1, 8, 12, 15, 10),
                ]
            )
            for i, j in ((1, 1), (12, 12)):
                p.append((f, i, j, 8, i + 3, j + 3, 10))
        elif style == "冰":
            p.extend(
                [
                    (f, 1, 7, 8, 5, 8, 10),
                    (f, 11, 7, 8, 15, 8, 10),
                    (f, 7, 11, 8, 8, 15, 10),
                    (f, 7, 1, 8, 8, 5, 10),
                ]
            )
            for i in range(4):
                for sign in (-1, 1):
                    x = 7 + (3 - i) * sign
                    p.extend([(f, x, 7 + i, 8, x + 2, 9 + i, 10), (f, x, 6 - i, 8, x + 2, 8 - i, 10)])
        else:
            p.extend([(f, 7, 1, 8, 8, 15, 10), (f, 1, 7, 8, 15, 8, 10)])
        return self.unit("window" + style + str(light), style + "格糊纸窗" if light else "透空木窗", p, q, joins_beam=True)

    @lru_cache(None)
    def rail(self, q, special=0):
        f = self.frame
        p = [(f, 0, 1, 6, 16, 3, 10), (f, 0, 12, 5, 16, 14, 11), (self.woodlight, 0, 14, 5, 16, 15, 11)]
        for m in [1, 13]:
            p.append((self.finish if special else f, m, 3, 7, m + 2, 12, 9))
        if special:
            p.extend(
                [(f, 3, 5, 7, 13, 6, 9), (f, 3, 9, 7, 13, 10, 9), (f, 5, 3, 7, 6, 12, 9), (f, 10, 3, 7, 11, 12, 9)]
            )
        else:
            p.append((f, 7, 3, 7, 9, 12, 9))
        return self.unit("railing" + str(special), "木栏杆", p, q)

    @lru_cache(None)
    def panel(self, q):
        return self.unit(
            "panel",
            "板窗下槛",
            [
                (self.wood, 0, 0, 5, 16, 14, 11),
                (self.frame, 0, 0, 3, 16, 3, 13),
                (self.frame, 0, 12, 2, 16, 16, 14),
                (self.frame, 0, 3, 4, 2, 12, 12),
            ],
            q,
            joins_beam=True,
        )

    @lru_cache(None)
    def fascia(self, q):
        return self.unit(
            "fascia",
            "木额枋",
            [
                (self.wood, 0, 2, 3, 16, 14, 13),
                (self.frame, 0, 13, 0, 16, 16, 16),
                (self.frame, 0, 0, 1, 16, 3, 15),
            ],
            q,
            joins_beam=True,
        )

    @lru_cache(None)
    def blind(self, q, c, tail=False):
        t = self.mat("cloth" + c)
        if tail:
            pieces = [
                (self.mat("trim" + c), 0, 6, 12, 16, 16, 14),
                (self.frame + "x", 0, 14, 10, 16, 16, 15),
                (t, 1, 4, 12, 15, 7, 14),
            ]
        else:
            pieces = [
                (t, 0, 8, 0, 16, 10, 4),
                (t, 0, 6, 4, 16, 9, 8),
                (t, 0, 4, 8, 16, 7, 12),
                (t, 0, 2, 12, 16, 5, 16),
                (self.mat("trim" + c), 0, 0, 14, 16, 4, 16),
                (self.woodlight, 0, 6, 0, 16, 8, 2),
            ]
        return self.unit("cloth" + c + str(tail), c + "色布帘" if tail else c + "色布棚", pieces, q)

    @lru_cache(None)
    def plaque(self, q, text, ink="plaque"):
        return self.unit(
            "letter" + ink + text,
            "木匾 · " + text,
            [
                ((self.frame + "x", self.frame + "x", self.frame + "x", word(text, ink)), 0, 0, 6, 16, 16, 10),
                (self.woodlight, 0, 0, 3, 16, 1, 13),
                (self.woodlight, 0, 15, 3, 16, 16, 13),
            ],
            q,
            joins_beam=True,
        )

    @lru_cache(None)
    def light(self, c="朱", round=True):
        t = self.mat("red_lamp" if c == "朱" else "light") if c in ("朱", "白") else lamps[c]
        f = self.frame
        g = self.gilt
        p = [
            (f, 7, 13, 7, 9, 16, 9),
            (f, 4, 12, 4, 12, 14, 12),
            (t, 3, 4, 3, 13, 12, 13),
            (f, 4, 3, 4, 12, 4, 12),
            (g, 5, 2, 5, 11, 3, 11),
            (self.finish, 7, 0, 7, 9, 2, 9),
        ]
        if round:
            p.extend(
                [
                    (t, 2, 5, 4, 14, 11, 12),
                    (t, 4, 5, 2, 12, 11, 14),
                    (g, 4, 11, 3, 12, 12, 13),
                    (g, 4, 4, 3, 12, 5, 13),
                ]
            )
        else:
            for x in (3, 12):
                for z in (3, 12):
                    p.append((f, x, 4, z, x + 1, 12, z + 1))
        return self.unit("lamp" + c + str(round), c + "纱笼灯" if round else "纸灯", p, joins_beam=True)

    @lru_cache(None)
    def counter(self, q, display=False):
        return self.unit(
            "display" if display else "trade",
            "陈列木柜" if display else "交易柜台",
            [
                (self.frame, 0, 0, 1, 16, 13, 15),
                (self.frame + "x", 0, 1, 1, 16, 3, 16),
                (self.woodlight + "x", 0, 13, 0, 16, 16, 16),
                (self.frame, 0, 3, 14, 2, 13, 16),
                (self.frame, 14, 3, 14, 16, 13, 16),
                (self.chip, 3, 4, 15, 13, 11, 16),
                (self.frame + "x", 0, 11, 14, 16, 13, 16),
                (self.gilt, 7, 8, 15, 9, 9, 16),
            ],
            q,
        )

    @lru_cache(None)
    def goods(self, q, kind="茶"):
        p = []
        if kind in ("米", "粮", "盐", "豆", "香", "药", "炭", "果"):
            col = {
                "米": "end_stone",
                "粮": "hay_block_side",
                "盐": "calcite",
                "豆": "brown_mushroom_block",
                "香": "orange_wool",
                "药": "moss_block",
                "炭": "coal_block",
                "果": "red_wool",
            }[kind]
            p.extend(
                [
                    (PINE, 1, 0, 1, 15, 7, 15),
                    (self.frame, 0, 5, 0, 16, 8, 16),
                    (node(col), 1, 8, 1, 15, 10, 15),
                    (node(col), 4, 10, 4, 12, 12, 12),
                ]
            )
        elif kind in ("布", "书", "纸"):
            for i, m in enumerate([TERRA, GREEN, self.woodlight]):
                p.extend(
                    [
                        (PAPER, 1, 1 + i * 3, 3, 15, 3 + i * 3, 13),
                        (m, 1, i * 3, 2, 15, 1 + i * 3, 14),
                        (m, 6, i * 3, 13, 8, 3 + i * 3, 14),
                    ]
                )
        elif kind == "糖":
            p.extend([(PINE, 1, 0, 1, 15, 3, 15), (self.frame, 0, 2, 1, 16, 4, 15)])
            for i, (x, z, h) in enumerate(((3, 4, 12), (7, 9, 9), (11, 5, 10))):
                p.extend(
                    [
                        (SAND, x, 4, z, x + 1, h, z + 1),
                        (cloth[("赭", "朱", "黄")[i]], x - 1, h - 2, z - 1, x + 2, h + 1, z + 2),
                    ]
                )
        elif kind == "面":
            ivory = self.mat("silk")
            blue = self.accent
            p.extend(
                [
                    (self.woodlight, 0, 0, 2, 16, 2, 14),
                    (blue, 4, 2, 4, 12, 4, 12),
                    (ivory, 3, 4, 3, 13, 7, 13),
                    (blue, 2, 7, 2, 14, 8, 14),
                    (node("orange_terracotta"), 3, 8, 3, 13, 9, 13),
                    (node("yellow_wool"), 4, 9, 4, 10, 10, 10),
                    (node("moss_block"), 8, 9, 7, 12, 10, 11),
                    (self.frame, 10, 8, 2, 11, 15, 3),
                    (self.frame, 12, 8, 2, 13, 15, 3),
                ]
            )
        elif kind == "馒":
            p.extend([(PINE, 1, 0, 1, 15, 4, 15), (self.woodlight, 0, 4, 0, 16, 6, 16)])
            for x in [2, 8]:
                for z in [2, 8]:
                    p.extend(
                        [
                            (node("white_wool"), x, 6, z, x + 5, 9, z + 5),
                            (node("white_wool"), x + 1, 9, z + 1, x + 4, 10, z + 4),
                        ]
                    )
        elif kind in ("铁", "剑", "刀"):
            for i in (2, 7, 12):
                p.extend(
                    [
                        (node("iron_block"), i, 2, 1, i + 2, 4, 12),
                        (DARK, i, 2, 12, i + 2, 4, 16),
                        (BRASS, i - 1, 1, 11, i + 3, 5, 12),
                    ]
                )
            p.extend([(DARK, 0, 0, 3, 16, 2, 5), (DARK, 0, 0, 9, 16, 2, 11)])
        elif kind in ("灯", "烛"):
            return self.light("白", False)
        elif kind == "案":
            p.extend(
                [
                    (self.woodlight + "x", 0, 14, 0, 16, 16, 16),
                    (self.frame + "x", 1, 11, 1, 15, 14, 15),
                    (self.frame + "x", 2, 4, 7, 14, 6, 9),
                ]
            )
            for u in [1, 12]:
                for v in [1, 12]:
                    p.append((self.frame, u, 0, v, u + 3, 12, v + 3))
        elif kind in ("鱼", "鲜"):
            p.append((PINE, 0, 0, 1, 16, 3, 15))
            for z in [3, 9]:
                p.extend(
                    [
                        (SKY, 2, 3, z, 12, 6, z + 4),
                        (node("light_gray_wool"), 4, 3, z + 3, 11, 6, z + 5),
                        (SKY, 12, 3, z + 1, 15, 6, z + 4),
                    ]
                )
        else:
            jad = self.accent if kind != "陶" else TERRA
            china = self.mat("silk")
            p.extend(
                [
                    (jad, 2, 0, 4, 8, 1, 10),
                    (jad, 1, 1, 3, 9, 7, 11),
                    (jad, 2, 7, 4, 8, 9, 10),
                    (jad, 3, 9, 5, 7, 10, 9),
                    (self.gilt, 2, 9, 4, 8, 10, 10),
                    (jad, 4, 10, 6, 6, 11, 8),
                    (jad, 8, 4, 5, 11, 7, 8),
                    (jad, 10, 6, 5, 13, 9, 8),
                    (jad, 12, 8, 5, 14, 10, 8),
                    (self.frame, 0, 3, 5, 2, 8, 9),
                ]
            )
            for x, z in ((10, 10), (11, 0)):
                p.extend(
                    [
                        (china, x, 0, z, x + 4, 3, z + 4),
                        (jad, x, 2, z, x + 4, 3, z + 4),
                        (china, x, 3, z, x + 4, 4, z + 4),
                        (DARK, x + 1, 4, z + 1, x + 3, 5, z + 3),
                    ]
                )
        return self.unit("ware" + kind, kind + " · 陈列", p, q)

    @lru_cache(None)
    def pot(self, shade="oak"):
        a = self.accent if shade == "blue" else TERRA
        b = [
            (a, 4, 0, 4, 12, 2, 12),
            (a, 3, 2, 3, 13, 6, 13),
            (self.woodlight, 2, 6, 2, 14, 7, 14),
            (self.frame, 3, 7, 3, 13, 8, 13),
            (node("moss_block"), 2, 8, 4, 13, 13, 12),
        ]
        for i, (x, z, h) in enumerate([(1, 2, 11), (5, 6, 16), (9, 3, 14), (4, 9, 14), (10, 9, 11), (0, 7, 13)]):
            b.append((node("moss_block"), x, 8, z, x + 5, h, z + 5))
            if i % 2 == 0:
                b.append(
                    (self.mat("cloth" + ("白" if i == 0 else "朱")), x + 1, h - 1, z + 1, x + 4, h + 2, z + 4)
                )
        return self.unit("pot" + shade, "矮陶盆花", b)

    def sign(self, p, u, h, v, words, style="plaque", vertical=False):
        for i, c in enumerate(words):
            p.put(
                u if vertical else u + i - len(words) // 2, h - i if vertical else h, v, self.plaque(p.q, c, style)
            )


@dataclass
class Frame:
    w: District
    x: int
    y: int
    z: int
    q: int = 0

    @property
    def k(self):
        return self.w.k

    def at(self, u, h, v):
        x, z = vec(u, v, self.q)
        return self.x + x, self.y + h, self.z + z

    def put(self, u, h, v, s, tag=1):
        self.w.put(*self.at(u, h, v), s, tag)

    def get(self, u, h, v):
        return self.w.get(self.at(u, h, v))

    def fill(self, u, h, v, U, H, V, s, tag=1):
        for a in range(u, U + 1):
            for b in range(v, V + 1):
                for y in range(h, H + 1):
                    self.put(a, y, b, s, tag)

    def local(self, u, h, v, q=0):
        return Frame(self.w, *self.at(u, h, v), (self.q + q) % 4)

    def level(self, u, v, U, V, top, foundation=None):
        for i in range(u, U + 1):
            for j in range(v, V + 1):
                self.w.clear_column(*self.at(i, 0, j))
                self.put(i, -1, j, top)
                for h in range(-2, -13, -1):
                    if self.y + h < 0:
                        break
                    if self.get(i, h, j) not in (None, WATER):
                        break
                    self.put(i, h, j, foundation or self.k.foot)

    def pillar(self, u, v, y, h, grand=0):
        k = self.k
        self.put(u, y, v, k.footpost(grand > 0))
        self.fill(u, y + 1, v, u, h - 1, v, k.post(12 if grand else 10, grand > 0))
        if grand and h - y >= 4:
            self.put(u, h - 1, v, k.collar(self.q))
        self.put(u, h, v, k.bracket(self.q, grand))

    def light(self, u, h, v, c="朱", drop=0):
        for i in range(drop):
            self.put(u, h - i, v, HANGING_CHAIN)
        self.put(u, h - drop, v, self.k.light(c, c != "白"))

    def sign(self, u, h, v, text, ink="plaque", vertical=False):
        self.k.sign(self, u, h, v, text, ink, vertical)
