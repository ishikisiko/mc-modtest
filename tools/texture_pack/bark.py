"""树皮和竹竿的明暗画稿，颜色由各树种自己配。"""
from random import Random

import numpy as np
from PIL import Image, ImageDraw

from .ink import SEED, facet, field, polygon

MARK = 1231


def trunk(k, dark):
    art = field(2)
    rng = Random(SEED + 94 + dark + 33*k)
    starts = [0,8,15,24,31] if dark else [0,6,11,18,23,31]
    # 每列共享两个跨界鳞片的尖端。沟底保留深浅变化。
    for i,(a,b) in enumerate(zip(starts,starts[1:])):
        b -= 2 + int(dark)
        shift = [1,-1,-2,1,0][i]
        level = [4,5,4,5,4][i] if k==0 else [5,4,4,4,5][i]
        facet(art,1,[(-6,a-1,a-1),(0,a-1,a-1),(6,a+shift-1,a+shift-1)])
        facet(art,level,[(-8,a+1,b-1),(-5,a,b-1),(1,a,b),(7,a+shift,b+shift),
                         (11,a+shift,b+shift-2)])
        facet(art,level+1,[(-4,a+1,a+2),(0,a+1,b-1),(4,a+shift,a+shift+1),(7,a+shift,a+shift)])
        facet(art,3,[(-6,b-1,b-1),(0,b,b),(2,b,b),(6,b+shift,b+shift)])
        top = rng.randint(5,10)
        end = rng.randint(22,26)
        skew = rng.choice([-1,0,1])
        mid = (top+end)//2
        facet(art,1,[(top+1,a+shift-1,a+shift-1),(mid,a+skew-1,a+skew-1),
                     (end,a-1,a-1),(end+3,a-1,a-1)])
        facet(art,level,[(top,a+shift,b+shift-2),(mid,a+skew,b+skew),
                          (end,a,b),(end+3,a+1,b-2)])
        facet(art,level-1,[(mid-3,b+skew-1,b+skew-1),(mid+2,b+skew-1,b+skew),
                            (end,b-1,b),(end+3,b,b)])
        rng2=Random(SEED+100*i+5*k+dark)
        d=rng2.choice([-1,0,1])
        facet(art,level+1,[(top+1,a+shift,a+shift+1),(mid-1,a+skew,a+skew+2),
                            (mid+3,a+skew+d,a+skew+d+1),(end-1,a+1,a+1)])
        facet(art,2,[(top+3,b+shift-1,b+shift-1),(mid+1,b+skew-2+d,b+skew-2+d),
                      (mid+4,b+skew-3+d,b+skew-3+d)])
    # 被旧沟截断的鳞片。在同一树干各高度错开，不横切整面。
    flakes = [
        [(3,13,4,4),(8,20,3,3),(14,5,5,5),(19,17,4,4),(26,9,4,4)],
        [(3,5,4,4),(9,14,4,5),(12,23,4,4),(19,9,3,4),(25,16,5,4)]
    ] if not dark else [
        [(4,7,4,4),(10,17,4,4),(18,12,5,4),(25,19,4,4)],
        [(3,17,4,4),(9,5,4,5),(16,6,4,4),(26,12,4,4)]
    ]
    for x,y,w,v in flakes[k]:
        facet(art,2,[(y,x+w-2,x+w-2),(y+3,x+1,x+w-2),(y+5,x,x+1),(y+8,x,x)])
        facet(art,v,[(y+2,x+w-1,x+w-1),(y+5,x+2,x+w-1),(y+8,x+1,x+w-2)])
        facet(art,v+1,[(y+4,x+w-2,x+w-2),(y+6,x+1,x+2),(y+8,x+1,x+1)])
    # 老栎有宽沟，鳞片前端被晒浅，暗部中断处露出下一层。
    if dark:
        strokes = [
            [(2,[(2,8,8),(6,7,9),(12,7,8),(16,6,6)]),
             (4,[(9,13,13),(14,11,14),(23,12,13)]),
             (3,[(2,20,21),(9,17,20),(14,17,18)]),
             (5,[(12,18,18),(16,16,18),(22,17,18),(26,18,18)])],
            [(3,[(5,5,6),(11,4,6),(16,5,7),(21,6,6)]),
             (2,[(5,14,14),(12,12,14),(20,13,14),(26,14,14)]),
             (4,[(9,23,24),(14,21,25),(20,19,23),(25,20,21)]),
             (5,[(9,24,24),(12,22,23),(18,21,21)])]
        ]
        for ink,stroke in strokes[k]:
            facet(art,ink,stroke)
    else:
        facet(art,3,[(3,9,9),(6,7,9),(12,8,9),(16,9,9)])
        facet(art,4,[(12,26,27),(16,24,27),(23,25,25)])
        facet(art,5,[(11,27,27),(16,25,26),(19,25,25)])
    return art


def pine_bark(k):
    art = trunk(k,True)
    for x,y in [[(2,6),(9,19),(15,8),(24,14)],[(6,15),(13,4),(21,18),(23,6)]][k]:
        facet(art,2,[(y,x+3,x+4),(y+3,x,x+4),(y+8,x+1,x+3),(y+11,x+3,x+3)])
        facet(art,5,[(y+1,x+3,x+4),(y+4,x+1,x+4),(y+7,x+1,x+3),(y+9,x+3,x+3)])
        facet(art,6,[(y+2,x+3,x+3),(y+5,x+1,x+2),(y+7,x+1,x+1)])
    return art


# ---------------------------------------------------------------- 柳、榕的树皮，竹竿和笋
def cross_bark(k):
    """柳：深裂的粗皮，棱脊拉长、上下收尖，互相斜着接上。"""
    art, r = field(2), Random(MARK + 40 + k)
    for j in range(2):
        for i in range(4):
            g = Random(MARK + 40 + i + 7 * j) if i == 0 or j == 0 else r
            x = round((i + j % 2 * .5) * 31 / 4); y = round(j * 15.5) + g.randint(-2, 2) + (i % 2) * 4; h = g.choice((9, 10, 11)); d = g.choice((-2, -1, 1, 2)); m = g.randint(-2, 2)
            facet(art, 1, [(y - h, x + d + 1, x + d + 1), (y - 4, x + 1, x + 3), (y + m, x, x + 3), (y + 5, x, x + 2), (y + h, x - d + 1, x - d + 1)])
            facet(art, 4 + i % 2, [(y - h, x + d, x + d), (y - 4, x - 2, x + 2), (y + m, x - 3, x + 2), (y + 5, x - 2, x + 1), (y + h, x - d, x - d)])
            facet(art, 3, [(y - 4, x + 2, x + 2), (y + m, x + 1, x + 2), (y + 5, x + 1, x + 1), (y + h - 1, x - d, x - d)])
            facet(art, 6, [(y - h + 3, x + d, x + d), (y - 3, x - 2, x - 1), (y + m, x - 3, x - 3)])
            if g.random() < .6: facet(art, 3, [(y + m + 2, x - 2, x + 1)])
    return art


def root_bark(k):
    """榕：光滑的灰褐干，几股气根贴着树干往下长，合在一起。"""
    art = field(4)
    for x, w, t, path in [(1, 4, 5, (0, 2, 1, 0)), (8, 3, 5, (0, -2, 1, 0)), (13, 5, 4, (0, 1, 3, 0)), (21, 3, 6, (0, 1, -2, 0)), (26, 4, 5, (0, -2, 1, 0))]:
        p = [path[(i + (k if 0 < i < 3 else 0)) % 4] if 0 < i < 3 else path[i] for i in range(4)]
        q = [(-3, 0), (6 + x % 5, 1), (17 + x % 7, 2), (30, 3)]
        facet(art, 2, [(y, x + p[i] + w, x + p[i] + w) for y, i in q]); facet(art, 1, [(8 + 3 * k, x + p[1] + w, x + p[1] + w), (17 + k, x + p[2] + w, x + p[2] + w)])
        facet(art, t, [(y, x + p[i], x + p[i] + w - 1) for y, i in q]); facet(art, t + 1, [(y, x + p[i], x + p[i]) for y, i in q]); facet(art, 3, [(y, x + p[i] + w - 1, x + p[i] + w - 1) for y, i in q])
    for x, y, w in [[(3, 6, 3), (14, 20, 4), (22, 12, 2), (27, 25, 3), (9, 27, 2)], [(2, 18, 3), (15, 7, 4), (27, 10, 3), (22, 24, 2), (9, 13, 2)]][k]: polygon(art, 3, (x, y), (x + w, y)); polygon(art, 6, (x, y + 1), (x + w - 1, y + 1))
    return art


def stalk():
    """四根竹竿并排，每根六像素宽；竹节高低各不相同，节下有一圈白粉。右上角是横断面。"""
    art = Image.new("L", (32, 32)); a = np.zeros((32, 32), np.uint8)
    shade = [3, 5, 6, 5, 4, 2]; joints = [(5, 21), (11, 27), (8, 24), (3, 18)]
    for c in range(4):
        x = c * 6; w = 4 if c == 0 else 6; row = [3, 6, 5, 3, 3, 3] if c == 0 else shade
        a[:, x:x + 6] = row
        r = Random(MARK + c)
        for y0 in (r.randint(8, 12), r.randint(22, 26)):               # 竿上的浅纵纹
            u = x + r.randint(1, 3); a[y0:y0 + 5, u] = np.minimum(a[y0:y0 + 5, u] + 1, 7)
        for y in joints[c]:
            for i in range(6):
                k = row[i]; a[(y - 1) % 32, x + i] = min(8, k + 1); a[y, x + i] = max(1, k - 3); a[(y + 1) % 32, x + i] = min(8, k + 2); a[(y + 2) % 32, x + i] = min(8, k + 1 + (i in (1, 2)))
            a[(y - 2) % 32, x + (2 if c % 2 else 4) - (c == 0)] = 9                                              # 节上的芽痕
    for oy, dark in ((0, 0), (8, 1)):
        for y in range(6):
            for x in range(6):
                d = max(abs(x - 2.5), abs(y - 2.5)); a[oy + y, 26 + x] = [1 + dark, 5 - dark, 3][0 if d < 1 else 1 if d < 2 else 2] if d >= 1 else 1
    return Image.fromarray(a)


def shoot():
    """笋：褐色笋箨一层压一层，尖上露一点绿。"""
    art = Image.new("L", (32, 32)); pen = ImageDraw.Draw(art)
    for i, (y, w) in enumerate([(31, 6), (26, 6), (21, 5), (16, 4), (11, 3)]):
        s = 1 if i % 2 else -1
        pen.polygon([(16 - w, y), (15 + w, y), (15 + w - 1, y - 4), (16 + s * 2, y - 9), (16 - w + 1, y - 4)], fill=3); pen.polygon([(16 - w, y), (15, y), (15 + s, y - 7), (16 - w + 1, y - 4)], fill=4); pen.line([(16 - w, y), (15 + w, y)], fill=2)
        pen.line([(16 - w + 1, y - 3), (16 + s * 2, y - 8)], fill=5); pen.line([(16 + s * 2, y - 9), (16 + s * 4, y - 11)], fill=7)
    pen.line([(15, 4), (16, 1)], fill=6); pen.line([(16, 5), (16, 2)], fill=7)
    return art
