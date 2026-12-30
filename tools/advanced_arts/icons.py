"""战斗栏专属图、通用操作图和按兵器、招式区分的小图标。"""
from io import BytesIO
from PIL import Image, ImageDraw
from .defense_icons import DEFENSE_ICONS, draw_defense
from .martial_icons import MARTIAL_ICONS, draw_martial

ICONS = {'qinglian_jiange':'lotus', 'huifeng_jianzhen':'wind', 'canglong_chushui':'dragon',
         'hengsao_qianjun':'sweep', 'bengshan_jin':'mountain', 'jingang_zhen':'ward', 'wave':'wave', 'dodge':'dodge', 'unavailable':'empty'}

WEAPON_ICONS = {f'{family}_{form}' for family in ('sword', 'spear', 'fist')
                for form in ('direct', 'finish', 'field')}
WEAPON_ICONS.update({'hengjiang_jianjue', 'canglang_jianzhen', 'huti_jianzhen', 'hushan_jianzhen'})


def weapon_icon(draw, kind):
    # 与青莲剑歌、苍龙出水和崩山劲共用 64 像素底稿，缩成 32 像素的小图。
    jade, pine, dark = '#b5ffe0', '#55bdaf', '#396d68'
    ice, sky, deep = '#87dce9', '#399ec4', '#3c739c'
    gold, ochre, bronze = '#ffdc89', '#dca65e', '#87623e'
    white = '#effff7'

    def line(points, color, width=3):
        draw.line(points, fill=color, width=width, joint='curve')

    def fill(color, *points):
        draw.polygon(points, fill=color)

    def glint(x, y, color, r):
        fill(color, (x, y-r), (x+2, y-2), (x+r, y), (x+2, y+2),
             (x, y+r), (x-2, y+2), (x-r, y), (x-2, y-2))

    if kind == 'hengjiang_jianjue':
        fill(deep, (2, 40), (16, 23), (34, 16), (51, 18), (62, 27), (38, 24), (18, 30))
        fill(ice, (2, 40), (22, 20), (42, 17), (62, 27), (43, 23), (26, 26))
        line([(7, 34), (24, 20), (42, 18), (56, 23)], white, 3)
        fill(pine, (5, 49), (20, 35), (40, 29), (58, 34), (37, 35), (17, 41))
        line([(9, 54), (25, 46), (42, 45)], jade, 3)
        glint(48, 16, gold, 7)
    elif kind == 'canglang_jianzhen':
        for x, y in ((12, 14), (51, 10), (32, 4)):
            line([(x, y), (x, y+11)], ochre, 4)
            fill(sky, (x-5, y+9), (x+5, y+9), (x+4, y+27), (x, y+38), (x-4, y+27))
            fill(white, (x-4, y+9), (x, y+9), (x, y+36), (x-4, y+25))
            line([(x-8, y+7), (x, y+10), (x+8, y+7)], gold, 3)
        line([(3, 54), (17, 51), (27, 43), (35, 48), (51, 43), (61, 35)], deep, 7)
        line([(4, 53), (18, 48), (27, 41), (36, 46), (50, 41), (60, 33)], ice, 3)
        line([(16, 60), (33, 55), (44, 56), (56, 48)], sky, 3)
    elif kind == 'huti_jianzhen':
        draw.ellipse((21, 7, 41, 27), fill=jade)
        fill(pine, (15, 35), (22, 29), (40, 29), (47, 35), (42, 57), (20, 57))
        draw.arc((3, 20, 60, 52), 180, 351, fill=gold, width=3)
        draw.arc((3, 20, 60, 52), 0, 171, fill=white, width=5)
        for x, y in ((7, 19), (56, 10)):
            fill(jade, (x-4, y+6), (x+4, y+6), (x, y+27))
            line([(x, y), (x, y+7)], ochre, 3)
            line([(x-6, y+5), (x+6, y+5)], gold, 3)
        glint(36, 51, gold, 7)
    elif kind == 'hushan_jianzhen':
        draw.arc((4, 11, 59, 79), 181, 359, fill=gold, width=4)
        draw.ellipse((3, 39, 60, 58), outline=ochre, width=4)
        fill(dark, (8, 46), (22, 29), (29, 39), (40, 25), (57, 46), (32, 52))
        line([(9, 44), (22, 29), (28, 37), (40, 25), (54, 43)], jade, 3)
        fill(white, (28, 14), (36, 14), (32, 48))
        line([(32, 2), (32, 14)], ochre, 4)
        line([(22, 12), (32, 16), (42, 12)], gold, 4)
    elif kind == 'sword_direct':
        # 照尘剑：平出的剑锋下压着一道贴地的剑光。
        fill(dark, (4, 51), (30, 42), (61, 39), (46, 47), (21, 51))
        fill(jade, (6, 50), (33, 43), (60, 40), (38, 46))
        line([(17, 55), (34, 51), (45, 51)], pine, 2)
        line([(4, 40), (21, 34)], ochre, 5)
        fill(pine, (16, 30), (49, 18), (61, 18), (51, 27), (20, 39))
        fill(white, (17, 31), (48, 18), (60, 18), (19, 35))
        line([(12, 23), (19, 33), (20, 43)], gold, 4)
        glint(44, 14, jade, 7)
        glint(51, 51, gold, 4)
    elif kind == 'sword_finish':
        # 反手劈落，三道剑弧沿斩下的方向展开。
        draw.arc((6, 4, 59, 55), 249, 393, fill=dark, width=5)
        draw.arc((1, 8, 53, 62), 274, 406, fill=pine, width=4)
        fill(jade, (38, 17), (46, 32), (43, 45), (33, 58), (39, 39))
        line([(7, 11), (26, 27)], ochre, 5)
        fill(dark, (18, 27), (27, 17), (52, 47), (57, 60), (43, 53))
        fill(white, (19, 27), (23, 23), (56, 59), (43, 52))
        fill(jade, (23, 23), (27, 19), (50, 46), (55, 57))
        line([(13, 32), (22, 22), (33, 13)], gold, 4)
        glint(22, 46, white, 5)
    elif kind == 'sword_field':
        # 三柄下落的剑与阵眼。两翼留缝，缩到快捷栏也能看清剑数。
        fill(dark, (3, 48), (30, 35), (61, 48), (32, 60))
        fill(pine, (5, 48), (32, 52), (60, 48), (32, 58))
        for x, tilt in ((10, 7), (54, -7)):
            fill(pine, (x-4, 17), (x+4, 17), (x+tilt, 44))
            line([(x, 19), (x+tilt, 39)], jade, 2)
            line([(x-6, 19), (x+6, 17)], gold)
        line([(32, 3), (32, 16)], ochre, 5)
        fill(pine, (25, 13), (39, 13), (37, 38), (32, 51), (27, 38))
        fill(white, (27, 14), (32, 14), (32, 49), (28, 37))
        line([(21, 11), (32, 15), (43, 11)], gold, 4)
    elif kind == 'spear_direct':
        # 枪缨向后扬，枪头两侧的蓝光收拢在锋尖。
        line([(5, 51), (42, 22)], ochre, 5)
        line([(6, 49), (40, 22)], gold, 2)
        fill(deep, (5, 29), (25, 16), (41, 13), (23, 23))
        fill(ice, (9, 26), (30, 14), (19, 22))
        fill(sky, (29, 44), (51, 27), (43, 42), (17, 57))
        fill(ice, (34, 44), (50, 29), (40, 43), (27, 49))
        fill(sky, (37, 23), (24, 23), (13, 36), (25, 31))
        fill(ice, (32, 20), (47, 9), (61, 5), (51, 24), (40, 29))
        fill(white, (33, 20), (46, 12), (60, 6), (40, 24))
        line([(30, 20), (39, 31)], gold, 4)
    elif kind == 'spear_finish':
        draw.arc((4, 6, 53, 53), 102, 245, fill=deep, width=5)
        draw.arc((10, 2, 59, 49), 120, 232, fill=ice, width=3)
        line([(15, 4), (39, 39)], gold, 5)
        fill(sky, (36, 26), (44, 17), (43, 9), (50, 19), (43, 32))
        fill(ice, (29, 38), (43, 28), (50, 55), (35, 46))
        fill(white, (30, 38), (37, 34), (50, 55), (37, 46))
        line([(28, 37), (42, 27)], ochre, 4)
        fill(sky, (12, 55), (42, 51), (51, 58), (28, 58))
        fill(ice, (51, 55), (58, 35), (59, 48))
        glint(49, 54, white, 6)
    elif kind == 'spear_field':
        draw.arc((7, 6, 57, 59), 12, 166, fill=deep, width=5)
        fill(sky, (31, 5), (40, 15), (32, 33), (24, 15))
        fill(ice, (31, 7), (31, 27), (26, 15))
        for sign in (-1, 1):
            def point(dx, y):
                return 32 + sign*dx, y
            line([point(-15, 56), point(13, 23)], gold, 4)
            fill(sky, point(16, 23), point(24, 26), point(29, 37), point(19, 31))
            fill(ice, point(7, 19), point(26, 8), point(21, 29), point(13, 26))
            fill(white, point(8, 19), point(25, 9), point(14, 23))
        glint(32, 38, white, 6)
    elif kind == 'fist_direct':
        fill(bronze, (5, 49), (19, 34), (30, 44), (17, 57))
        line([(6, 30), (21, 18)], gold)
        line([(27, 57), (43, 45)], ochre)
        fill(ochre, (13, 29), (22, 13), (32, 9), (48, 26), (48, 36),
             (33, 46), (22, 41))
        for i in range(4):
            x, y = 23 + 7*i, 13 + 7*i
            fill(gold, (x, y), (x+9, y-9), (x+15, y-3), (x+6, y+6))
            line([(x+8, y-8), (x+13, y-3)], white, 3)
            line([(x+1, y+1), (x+6, y-4)], bronze, 2)
        fill(white, (16, 22), (23, 17), (34, 28), (29, 33))
        line([(11, 33), (28, 50)], gold, 5)
    elif kind == 'fist_finish':
        line([(9, 6), (16, 22)], gold, 3)
        line([(49, 3), (47, 18)], ochre, 4)
        fill(bronze, (17, 4), (37, 4), (42, 17), (19, 17))
        line([(15, 16), (42, 12)], white, 5)
        fill(ochre, (15, 22), (40, 16), (51, 26), (50, 36), (44, 44), (17, 43), (12, 36))
        fill(gold, (14, 22), (23, 21), (34, 28), (30, 33), (15, 31))
        for x in (18, 26, 34, 42):
            line([(x, 34), (x+2, 43)], gold, 6)
            line([(x, 43), (x+4, 42)], white, 3)
        fill(bronze, (4, 58), (17, 48), (34, 45), (28, 54), (43, 49), (58, 57))
        line([(5, 38), (13, 49), (24, 52)], gold)
        fill(gold, (48, 48), (60, 34), (56, 46))
    elif kind == 'fist_field':
        draw.arc((3, 7, 60, 59), 116, 208, fill=ochre, width=4)
        draw.arc((3, 7, 60, 59), 315, 426, fill=gold, width=4)
        fill(ochre, (17, 25), (43, 22), (47, 33), (39, 47), (23, 50), (16, 39))
        for i, y in enumerate((13, 6, 4, 9)):
            x = 16 + 8*i
            line([(x, y), (x+3, 30)], gold, 6)
            line([(x-1, y), (x+1, y+5)], white, 2)
        fill(gold, (39, 35), (53, 21), (56, 28), (42, 43))
        fill(bronze, (20, 52), (40, 48), (40, 58), (20, 59))
        line([(18, 51), (41, 47)], gold, 4)
        glint(31, 34, white, 9)
    else:
        raise ValueError(kind)


def icon(kind):
    im=Image.new('RGBA',(64,64));d=ImageDraw.Draw(im)
    jade='#b5ffe0';blue='#87dce9';gold='#ffdc89';white='#effff7';shadow='#396d68'
    def line(points,color,width=3):d.line(points,fill=color,width=width,joint='curve')
    def blade():
        d.polygon([(17,49),(22,49),(47,17),(48,7),(39,13)],fill=shadow)
        d.polygon([(21,47),(25,45),(47,10),(41,14)],fill=white)
        line([(16,40),(29,50)],gold,4);line([(21,47),(13,58)],'#c6a36c',5)
    if kind in MARTIAL_ICONS:
        draw_martial(d, kind)
    elif kind in DEFENSE_ICONS:
        draw_defense(d, kind)
    elif kind in WEAPON_ICONS:
        weapon_icon(d,kind)
    elif kind=='lotus':
        for pts in [[(28,36),(21,18),(30,23),(34,34)],[(27,37),(8,27),(11,39),(26,45)],[(34,36),(40,23),(48,23),(41,41)]]:
            d.polygon(pts,fill='#55bb99')
        d.polygon([(16,35),(19,48),(31,52),(44,44),(47,34),(32,44)],fill=jade)
        blade()
    elif kind=='wind':
        d.arc((5,8,56,53),175,335,fill=jade,width=5);d.arc((11,3,61,46),0,140,fill='#629e9d',width=4)
        d.polygon([(5,30),(3,44),(17,39)],fill=jade)
        blade()
    elif kind=='dragon':
        line([(9,51),(21,39),(15,29),(27,20),(43,20),(48,11)],'#399ec4',7)
        line([(12,53),(25,40),(20,30),(31,25),(47,25),(56,14)],blue,3)
        line([(22,56),(45,17)],gold,4)
        d.polygon([(39,21),(49,6),(50,22),(44,28)],fill=white)
        d.polygon([(9,25),(11,18),(18,25)],fill=blue)
    elif kind=='sweep':
        d.arc((5,12,58,56),190,355,fill=blue,width=5);d.arc((9,20,61,62),185,335,fill='#3c839c',width=3)
        line([(9,50),(46,18)],gold,4)
        d.polygon([(39,19),(57,8),(49,27),(43,25)],fill=white)
        d.polygon([(49,44),(59,40),(56,53)],fill=blue)
    elif kind=='mountain':
        d.polygon([(6,54),(20,31),(29,43),(38,30),(59,55)],fill='#77634c')
        line([(9,55),(21,37),(29,48),(39,37),(55,55)],gold,3)
        d.polygon([(19,10),(26,7),(32,9),(38,7),(45,10),(47,24),(40,34),(25,33),(18,24)],fill='#dca65e')
        line([(23,12),(23,22),(42,22),(42,13)],white,3)
        line([(28,11),(28,18)],gold,2);line([(35,11),(35,18)],gold,2)
        line([(32,37),(29,44),(36,47),(32,59)],white,3)
    elif kind=='ward':
        d.ellipse((4,4,59,59),outline=gold,width=4);d.ellipse((9,9,54,54),outline='#86764b',width=2)
        d.polygon([(17,24),(22,18),(29,20),(30,14),(36,14),(38,20),(44,19),(48,26),(45,39),(36,48),(25,43)],fill='#e8c684')
        line([(24,23),(24,32),(41,32),(41,24)],white,3)
        line([(29,22),(29,28)],'#8c6441',2);line([(35,21),(35,28)],'#8c6441',2)
    elif kind=='wave':
        for offset in [0,10,20]:
            line([(8+offset//2,51-offset),(35,26-offset//2),(58,17-offset//2)],'#55bdaf',4)
        d.polygon([(10,46),(19,48),(51,17),(53,7),(43,10)],fill=white)
        line([(10,39),(25,51)],gold,4)
    elif kind=='dodge':
        d.ellipse((37,7,47,17),fill=white)
        line([(39,21),(31,36),(45,48)],jade,7)
        line([(33,31),(20,42),(13,56)],white,5)
        line([(38,23),(49,29),(57,21)],jade,4)
        for y,x in [(15,9),(24,4),(33,7)]:line([(x,y),(25,y)],'#6199a4',3)
    elif kind=='empty':
        d.rectangle((14,12,48,52),outline='#718378',width=3)
        line([(22,20),(39,20)],'#718378',3);line([(22,29),(39,29)],'#718378',3)
    else:raise ValueError(kind)
    im=im.resize((32,32),Image.Resampling.LANCZOS)
    out=BytesIO();im.save(out,format='PNG');return out.getvalue()
