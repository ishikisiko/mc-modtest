"""闪身和护身的小图沿用原六招 64 像素画稿、32 像素导出的方式。"""

DODGES = ("liuyun_bu", "taxue_wuhen", "youlong_shen", "jinghong_bu", "zhaoying_shen", "taixu_shen")
GUARDS = ("jingang_zhang", "qingmu_yi", "liushui_zhang", "huiyan_zhang", "houshi_zhang",
          "jiefeng_shi", "lanmen_shi", "baoshan_shi", "shouzhuo_shi",
          "chenyue_shen", "zhoutian_gangqi", "jinchan_shen", "buhuai_shen")
DEFENSE_ICONS = DODGES + GUARDS


def draw_defense(d, kind):
    light, jade, pine, deep = "#f1fffa", "#afffe1", "#4ab59c", "#2d6c68"
    gold, ochre, copper = "#ffe098", "#dba255", "#945939"
    ice, sky, sea = "#a6eeff", "#42b4db", "#326eaa"
    mauve, violet = "#d4b8ff", "#845bbb"

    def line(color, width, *points):
        d.line(points, fill=color, width=width, joint="curve")

    def fill(color, *points):
        d.polygon(points, fill=color)

    def glint(x, y, color, size=6):
        fill(color, (x, y-size), (x+2, y-2), (x+size, y), (x+2, y+2),
             (x, y+size), (x-2, y+2), (x-size, y), (x-2, y-2))

    def body(x, y, color):
        d.ellipse((x-5, y-5, x+5, y+5), fill=color)
        fill(color, (x-6, y+7), (x+5, y+7), (x+8, y+22), (x+12, y+32),
             (x-12, y+32), (x-7, y+20))

    if kind == "liuyun_bu":
        # 低身前掠，脚下和身后两道卷云。
        d.ellipse((39, 7, 50, 18), fill=light)
        line(jade, 8, (39, 21), (30, 34), (44, 43), (38, 55))
        line(light, 6, (31, 33), (20, 45), (8, 46))
        line(pine, 5, (41, 22), (25, 20), (17, 28))
        line(light, 4, (38, 24), (49, 30), (58, 22))
        d.arc((3, 11, 19, 27), 0, 283, fill=sky, width=4)
        line(ice, 3, (11, 11), (30, 11))
        d.arc((44, 43, 59, 58), 220, 467, fill=ice, width=4)
        line(ice, 3, (18, 58), (51, 58))
    elif kind == "taxue_wuhen":
        for a, b, c in ((6, 32, 58), (32, 6, 32)):
            line(sky, 5, (a, b), (c, 64-b))
        for x, y in ((1, 1), (1, -1), (-1, 1), (-1, -1)):
            line(ice, 4, (32+19*x, 32+19*y), (32+7*x, 32+7*y))
            line(light, 3, (32+16*x, 32+6*y), (32+22*x, 32), (32+16*x, 32-6*y))
            line(light, 3, (32+6*x, 32+16*y), (32, 32+22*y), (32-6*x, 32+16*y))
        fill(ice, (32, 16), (46, 32), (32, 48), (18, 32))
        fill(sea, (32, 23), (40, 32), (32, 41), (24, 32))
        glint(32, 32, light)
    elif kind == "youlong_shen":
        d.arc((7, 13, 48, 54), 50, 310, fill=deep, width=10)
        d.arc((7, 13, 48, 54), 50, 310, fill=jade, width=4)
        line(pine, 8, (30, 57), (49, 48), (46, 36), (32, 36), (25, 30), (31, 23), (44, 20))
        line(light, 3, (31, 58), (51, 49), (49, 34), (33, 33))
        fill(jade, (27, 22), (42, 11), (50, 15), (61, 15), (56, 25), (44, 24), (37, 29))
        fill(gold, (43, 14), (27, 3), (32, 13), (23, 10), (33, 20))
        line(deep, 3, (43, 18), (48, 19))
        glint(15, 42, gold)
    elif kind == "jinghong_bu":
        # 鸿雁收翅，从断开的两道箭痕之间穿出。
        fill(copper, (4, 48), (30, 39), (60, 52), (40, 51), (30, 46))
        line(gold, 3, (8, 49), (20, 45))
        fill(ice, (7, 12), (25, 18), (34, 33), (46, 25), (60, 24), (47, 32),
             (32, 44), (23, 33), (11, 30), (20, 27), (6, 21), (17, 22))
        fill(light, (28, 36), (34, 28), (40, 8), (55, 4), (45, 12), (51, 11), (41, 22),
             (49, 19), (39, 33), (26, 47), (11, 56))
        fill(gold, (52, 23), (62, 25), (51, 28))
        glint(22, 11, gold, 5)
    elif kind == "zhaoying_shen":
        body(17, 21, sea)
        body(45, 15, mauve)
        body(31, 19, light)
        line(violet, 3, (19, 52), (31, 32), (43, 52))
        d.arc((3, 37, 60, 59), 5, 172, fill=ice, width=4)
        glint(25, 8, ice)
    elif kind == "taixu_shen":
        d.arc((4, 4, 58, 58), 110, 330, fill=violet, width=6)
        d.arc((12, 8, 59, 59), 300, 455, fill=mauve, width=5)
        fill(mauve, (38, 7), (24, 18), (18, 34), (26, 47), (46, 51), (32, 41), (29, 27))
        line(light, 3, (32, 12), (23, 27), (23, 37), (31, 45))
        glint(44, 25, light, 10)
        glint(10, 49, gold)
    elif kind == "jingang_zhang":
        fill(ochre, (32, 3), (55, 13), (53, 37), (43, 50), (32, 60), (12, 43), (8, 13))
        fill(copper, (32, 10), (49, 17), (46, 36), (32, 53), (18, 36), (15, 17))
        fill(gold, (32, 10), (32, 53), (18, 36), (15, 17))
        line(light, 3, (10, 14), (32, 5), (53, 14))
        glint(33, 29, light, 14)
        line(gold, 4, (50, 29), (59, 24))
    elif kind == "qingmu_yi":
        fill(pine, (31, 55), (16, 36), (22, 16), (49, 5), (47, 33))
        fill(jade, (21, 41), (15, 27), (23, 15), (51, 4))
        line(light, 3, (15, 58), (27, 35), (46, 11))
        line(jade, 3, (30, 31), (43, 27))
        d.arc((5, 8, 57, 57), 335, 450, fill=pine, width=5)
        line(gold, 5, (47, 38), (47, 54))
        line(gold, 5, (39, 46), (55, 46))
    elif kind == "liushui_zhang":
        fill(sea, (3, 40), (15, 36), (26, 14), (43, 8), (57, 21), (39, 19),
             (32, 32), (47, 44), (60, 41), (47, 55), (17, 53))
        line(ice, 5, (4, 40), (17, 33), (29, 13), (43, 10), (54, 19))
        d.arc((31, 18, 57, 43), 65, 311, fill=light, width=4)
        line(sky, 4, (14, 44), (25, 34), (36, 47), (52, 49))
        line(ice, 3, (7, 50), (27, 57), (47, 55))
        glint(12, 21, light)
    elif kind == "huiyan_zhang":
        fill("#d65037", (17, 53), (7, 34), (14, 22), (15, 33), (27, 15), (23, 4),
             (40, 17), (45, 30), (52, 17), (57, 38), (48, 53), (31, 60))
        fill("#ff914d", (15, 37), (25, 40), (34, 17), (43, 38), (51, 34), (43, 52), (29, 57))
        fill(gold, (22, 44), (30, 39), (34, 31), (40, 45), (31, 56))
        glint(33, 46, light)
    elif kind == "houshi_zhang":
        fill(copper, (6, 18), (57, 18), (56, 47), (32, 59), (6, 46))
        for x, y, w in ((6, 14, 14), (24, 14, 15), (43, 14, 14), (6, 26, 23),
                        (33, 26, 24), (10, 38, 13), (27, 38, 12), (43, 38, 11)):
            d.rectangle((x, y, x+w, y+8), fill=ochre)
            line(gold, 3, (x, y), (x+w, y))
        fill(gold, (17, 49), (47, 49), (32, 58))
    elif kind == "jiefeng_shi":
        fill(sea, (3, 8), (16, 12), (46, 44), (40, 50))
        fill(light, (4, 8), (45, 45), (41, 49))
        line(ochre, 6, (44, 48), (55, 58))
        line(gold, 4, (32, 54), (51, 36))
        fill(pine, (15, 45), (46, 11), (59, 6), (54, 19), (21, 50))
        fill(jade, (14, 45), (47, 10), (59, 6), (18, 48))
        line(ochre, 6, (5, 57), (18, 45))
        line(gold, 4, (9, 35), (30, 54))
        glint(31, 29, gold, 13)
        glint(31, 29, light)
    elif kind == "lanmen_shi":
        d.arc((9, 5, 52, 55), 194, 348, fill=sky, width=6)
        line(gold, 6, (5, 40), (44, 27))
        line(light, 2, (5, 37), (44, 24))
        fill(ice, (36, 23), (61, 19), (45, 33), (39, 31))
        fill("#e26c48", (34, 30), (34, 45), (19, 54), (28, 41), (17, 45), (29, 31))
        line(light, 3, (41, 44), (52, 36))
        glint(15, 20, light)
    elif kind == "baoshan_shi":
        for x, sign in ((6, 1), (57, -1)):
            fill(copper, (x, 17), (x+19*sign, 12), (x+24*sign, 28),
                 (x+19*sign, 51), (x+3*sign, 47))
            line(gold, 8, (x+4*sign, 19), (x+16*sign, 16), (x+20*sign, 27))
            for k in range(3):
                line(light, 3, (x+(3+6*k)*sign, 19), (x+(6+6*k)*sign, 28))
            line(ochre, 6, (x+8*sign, 30), (x+18*sign, 29), (x+17*sign, 38))
            line(gold, 4, (x+3*sign, 45), (x+19*sign, 49))
        glint(32, 9, jade)
    elif kind == "shouzhuo_shi":
        d.ellipse((7, 7, 56, 56), fill="#875739", outline=gold, width=4)
        for x in (17, 25, 33, 41, 49):
            line(ochre, 3, (x, 13+abs(x-32)//2), (x, 50-abs(x-32)//2))
        d.ellipse((21, 21, 43, 43), fill=deep, outline=gold, width=3)
        d.ellipse((27, 27, 36, 36), fill=jade)
    elif kind == "chenyue_shen":
        fill(deep, (3, 53), (16, 23), (20, 29), (33, 5), (47, 31), (53, 21), (61, 53))
        fill(jade, (3, 53), (16, 22), (19, 29), (12, 48), (33, 5), (30, 29), (23, 50))
        fill(pine, (32, 16), (45, 39), (53, 21), (60, 53), (40, 49))
        line(gold, 4, (4, 54), (31, 58), (60, 54))
        glint(35, 36, light)
    elif kind == "zhoutian_gangqi":
        d.ellipse((10, 10, 53, 53), outline=sky, width=5)
        d.ellipse((21, 4, 42, 59), outline=ice, width=3)
        d.ellipse((3, 23, 60, 40), outline=gold, width=3)
        glint(32, 32, light, 11)
        glint(49, 17, light)
    elif kind == "jinchan_shen":
        for sign in (-1, 1):
            x = 32+sign*26
            fill(ochre, (32, 15), (x, 9), (x-sign*2, 29), (32+sign*9, 43))
            fill(gold, (32, 19), (x-sign*3, 11), (x-sign*7, 25), (32+sign*9, 35))
            line(copper, 3, (32, 17), (x-sign*6, 24))
            fill(gold, (32+9*sign, 36), (x-6*sign, 33), (x-11*sign, 53))
        fill(copper, (25, 22), (32, 11), (39, 22), (32, 60))
        line(light, 4, (32, 22), (32, 50))
        d.ellipse((26, 9, 38, 20), fill=light)
    elif kind == "buhuai_shen":
        fill(copper, (32, 3), (54, 19), (46, 43), (32, 58), (18, 43), (10, 19))
        fill(gold, (32, 3), (50, 19), (40, 42), (32, 52), (19, 23))
        fill(ochre, (32, 11), (43, 22), (32, 46), (21, 22))
        line(light, 4, (10, 19), (31, 23), (53, 19))
        glint(32, 25, light, 13)
        for x in (5, 59):
            fill(jade, (x, 31), (32, 57), (x+(4 if x<32 else -4), 50))
    else:
        raise ValueError(kind)
