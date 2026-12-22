"""32px 矿材原稿。每种材质独立配色；锭共用既有扁坯的形状和投影。"""

from tools.gen_alchemy_assets import Canvas, png
from tools.ingot_shape import draw as ingot_shape

# 从轮廓、背光面到迎光棱线。低处保留材质色，避免背包里的暗部全黑。
SILVER = '1c2030 30364c 444e69 606d86 8595ab a7bed2 c4d6e5 e3f1fb ffffff'
FROST = '101d38 1d3155 224773 246795 3896bb 67cbe5 a2e5ec ccfaff f8ffff'
GOLD = '321b20 56291d 85441d af6726 d49032 ecae3b ffd166 ffec9d fff8df'
RUBY = '3e101f 660f22 8d1423 ac201f d7301d f24d24 fc7442 ffa469 ffe0b3'
OCHRE = '49231f 6c371f a0501c c26a1c e88e17 f8b025 fbd953 fff998 ffffeb'
BLACK = '0e0e1c 191c2e 232c3c 304157 485e75 627b92 819fae b4dadd ebfffb'
TIDE = '0b2239 123e51 0e5966 087782 0aa599 42d6b5 82f7cf b8fff0 f4fffc'
AMBER = '3d171b 68251b 943218 bd4c0d de7307 f8950a fdbb29 ffe16a fff7c1'
VIOLET = '221733 3e235c 593182 6450ad 8c72d8 b39bfd e6d4ff ffe296 fffde6'


def ramp(source):
    return [tuple(bytes.fromhex(value)) for value in source.split()]


def edge(canvas, color, *points):
    for start, end in zip(points, points[1:]):
        canvas.line(*start, *end, color)


def finish(c, colors, grain=0):
    # 一像素的接触阴影和反光边。明暗关系在降采样之前固定。
    mask = [[bool(v[3]) for v in row] for row in c.rows]
    for y, row in enumerate(c.rows):
        for x, pixel in enumerate(row):
            if not pixel[3]:
                continue
            r, g, b = pixel[:3]
            noise = ((x * 7 + y * 19 + x * y * 3) % 11 - 5) * grain
            shade = .65 if y == 31 or not mask[y+1][x] else .82 if x == 31 or not mask[y][x+1] else 1
            c.put(x, y, tuple(max(0, min(255, round(value * shade + noise))) for value in (r, g, b)))
    c.outline(colors[0])
    return png(c.rows)


def bar(item, p):
    c = Canvas()
    ingot_shape(c, p[1], p[2], p[5])
    # 低矮的锭身，右端留暗，前缘反射一段窄光带。
    for y, row in enumerate(c.rows):
        for x, pixel in enumerate(row):
            if not pixel[3]:
                continue
            if pixel[:3] == p[5]:
                stripe = (x + y // 2) % 19
                c.put(x, y, p[6 if stripe in (0, 1, 2, 13) else 4 if stripe in (8, 9, 10) else 5])
            elif pixel[:3] == p[2]:
                c.put(x, y, p[1 if x >= 23 else 3 if (x // 3) % 3 == 0 else 2])
    edge(c, p[7], (3,17),(9,10),(24,8),(28,13))
    edge(c, p[8], (5,15),(9,10),(15,9))
    edge(c, p[3], (4,17),(7,20),(22,16),(27,13))
    edge(c, p[7], (4,18),(7,21),(22,17),(28,13))
    edge(c, p[4], (4,20),(7,23),(22,19))
    edge(c, p[2], (8,25),(23,22),(28,15))
    c.line(22,18,22,21,p[5])
    c.line(7,22,7,24,p[5])
    c.line(9,23,13,22,p[6])
    if item == 'silver_ingot':
        # 两道错开的银色锤痕。
        edge(c, p[2], (8,17),(12,14),(18,13),(20,11),(24,11))
        edge(c, p[8], (9,17),(13,15),(19,14),(22,12),(24,12))
        c.line(11,12,15,11,p[8])
        c.line(14,17,19,16,p[3])
        c.line(16,21,19,20,p[5])
    elif item == 'cold_iron_ingot':
        c.poly([(6,17),(11,12),(16,15),(22,10),(26,13),(21,16),(8,20)],p[3])
        for color, dy in [(p[1],1),(p[8],0)]:
            edge(c,color,(7,18+dy),(12,16+dy),(16,12+dy),(16,15+dy),(21,13+dy),(23,10+dy))
            edge(c,color,(16,15+dy),(20,16+dy))
        c.line(11,16,11,13,p[7])
        c.line(16,19,16,21,p[6])
    else:
        c.poly([(9,16),(15,11),(22,11),(19,16),(13,18)],p[2])
        edge(c,p[8],(9,17),(13,18),(19,17),(23,12))
        edge(c,p[6],(11,16),(16,12),(20,12),(17,15),(13,16))
        edge(c,p[8],(14,15),(16,13),(18,13))
        c.line(18,19,18,22,p[5])
        c.line(19,19,19,22,p[1])
        c.line(24,16,26,15,p[6])
    # 仍与其它套装锭共用同一张透明轮廓。
    silhouette = Canvas()
    ingot_shape(silhouette, p[0], p[0], p[0])
    for y, row in enumerate(silhouette.rows):
        for x, pixel in enumerate(row):
            if not pixel[3]:
                c.put(x, y, (0, 0, 0, 0))
    return finish(c, p, .8)


def shard(c, p, x, y, w, height, tilt=0):
    # 六面断晶，底部颜色加深。各枚晶片可以互相遮挡。
    apex = (x + tilt, y)
    a, b = (x-w, y+height//3), (x+w, y+height//3+1)
    foot, base = (x-w+1, y+height-2), (x+1, y+height)
    right, ridge = (x+w-1, y+height-3), (x-1, y+height//2)
    c.poly([apex,b,right,base,foot,a],p[1])
    c.poly([a,apex,ridge],p[7])
    c.poly([apex,b,ridge],p[5])
    c.poly([a,ridge,base,foot],p[4])
    c.poly([ridge,b,right,base],p[2])
    c.poly([ridge,b,(x+2,y+height-4)],p[3])
    edge(c,p[0],a,foot,base,right,b,apex)
    edge(c,p[8],a,apex)
    edge(c,p[6],a,ridge,b)
    c.line(*ridge, x, y+height-3, p[5])
    c.line(x-w+1, a[1]+1, x-w+2, foot[1]-1, p[6])
    c.put(x+2, y+height-4,p[6])


def ore_lump(item, p):
    c = Canvas()
    rock = ramp(BLACK)
    c.poly([(2,19),(7,11),(12,10),(18,5),(24,8),(29,16),(28,23),(21,27),(14,25),(8,28),(3,25)],rock[2])
    c.poly([(2,19),(7,11),(13,11),(10,18),(4,22)],rock[5])
    c.poly([(15,21),(22,15),(29,16),(24,23),(19,24)],rock[4])
    if item == 'raw_silver':
        for x,y,w,h,t in [(19,5,7,16,1),(9,11,6,14,0),(23,15,5,11,1),(14,17,5,10,2)]:
            shard(c,p,x,y,w,h,t)
        edge(c,p[1],(9,12),(14,17),(17,16),(20,18),(23,18))
        edge(c,p[2],(5,21),(10,23),(11,25))
        c.line(21,12,23,11,p[3])
        edge(c,p[7],(3,20),(7,18),(9,19),(14,15))
        edge(c,p[3],(4,24),(10,22),(14,23))
    else:
        # 一截深靛色矿脊和沿裂口生长的霜针。
        shard(c,p,19,3,7,21,4)
        shard(c,p,10,9,6,15,-3)
        shard(c,p,23,12,5,15,1)
        shard(c,p,15,13,6,16,1)
        edge(c,p[8],(6,14),(10,16),(15,15),(18,12),(23,13))
        edge(c,p[7],(14,21),(15,15),(12,11))
        edge(c,p[7],(18,22),(22,21),(24,17),(27,16))
        c.line(18,11,18,15,p[8])
    return finish(c,p,1.4)


def magnetite(c,p):
    # 交错的八面体，冷色亮棱朝左上。
    for x,y,w in [(11,13,8),(21,11,7),(18,19,9)]:
        top, left, right = (x+1,y-w), (x-w,y-1), (x+w,y+1)
        ridge, bottom = (x-2,y+2), (x,y+w)
        c.poly([left,top,ridge],p[5])
        c.poly([top,right,ridge],p[3])
        c.poly([left,ridge,bottom],p[2])
        c.poly([ridge,right,bottom],p[1])
        edge(c,p[0],left,bottom,right,top)
        edge(c,p[7],left,top)
        edge(c,p[5],left,ridge,right)
        edge(c,p[4],ridge,bottom)
        c.line(x-1,y-w+3,x-3,y,p[6])
        c.line(x+1,y+3,x+4,y+2,p[3])
        c.put(x-2,y+1,p[8])


def sand(item,c,p):
    if item == 'cinnabar':
        for x,y,w,h,t in [(11,6,5,13,2),(22,8,6,15,-2),(7,15,5,10,0),(17,11,7,16,1)]:
            shard(c,p,x,y,w,h,t)
        c.line(10,18,16,15,p[8])
        c.line(18,23,21,19,p[4])
        for x,y in [(4,11),(24,25),(8,27)]:
            c.rect(x,y,x+2,y+1,p[3])
            c.put(x,y,p[7])
        return
    if item == 'gengjin_sand':
        flakes = [(6,15,3),(13,10,3),(20,14,5),(10,19,5),(23,22,5),(8,25,3),(16,24,3),(26,7,2)]
        for x,y,w in flakes:
            c.poly([(x-w,y),(x+w,y-w),(x+w,y+1),(x-w+1,y+4)],p[1])
            c.poly([(x-w,y),(x+w,y-w),(x+w-2,y),(x-w+1,y+2)],p[5])
            c.line(x-w,y,x+w,y-w,p[8])
            c.line(x-w+1,y+2,x+w-2,y,p[3])
            c.line(x-w+1,y,x-w+2,y+1,p[7])
            c.put(x+w-1,y-w+2,p[6])
    else:
        c.poly([(2,22),(9,16),(15,11),(21,15),(29,22),(22,26),(6,26)],p[2])
        c.poly([(2,22),(15,11),(26,22),(16,25)],p[4])
        for x,y,w in [(8,17,4),(14,12,4),(20,16,4),(25,20,3),(5,22,3),(16,20,5),(11,24,3),(21,24,3)]:
            c.poly([(x-w,y),(x,y-w),(x+w,y),(x,y+3)],p[3])
            c.line(x-w,y,x,y-w,p[7])
            c.line(x,y-w,x+w-1,y,p[5])
            c.line(x-w+1,y+1,x+1,y,p[6])
            c.put(x,y+2,p[1])
        for x,y in [(4,13),(19,6),(25,10),(12,7),(10,17),(22,22),(19,25),(6,23)]:
            c.rect(x,y,x+1,y+1,p[4])
            c.put(x,y,p[8])
    for x,y in [(8,7),(25,12)]:
        c.line(x-1,y,x+1,y,p[7])
        c.line(x,y-2,x,y+2,p[8])


def wire(c,p):
    # 卷线保留中心通孔，前侧压一道黄铜束环。
    for k in range(3):
        y = 5 + 4*k
        loop = [(4,y+6),(8,y+1),(20,y),(26,y+4),(25,y+9),(19,y+12),(9,y+12),(4,y+9),(4,y+6)]
        for (x1,y1),(x2,y2) in zip(loop,loop[1:]):
            c.line(x1,y1+2,x2,y2+2,p[1])
            c.line(x1,y1+1,x2,y2+1,p[4])
            c.line(x1,y1,x2,y2,p[7] if x1 < 20 else p[5])
        c.line(8,y+1,13,y+1,p[8])
        c.line(10,y+12,14,y+12,p[8])
    edge(c,p[2],(20,26),(25,28),(28,27))
    c.line(20,25,28,26,p[7])
    gold=ramp(GOLD)
    for x,tone in [(15,1),(16,6),(17,7),(18,3),(19,1)]:
        c.line(x,17,x,26,gold[tone])
    c.line(16,20,18,20,gold[8])


def amber(item,c,p):
    c.poly([(4,15),(10,6),(20,4),(26,10),(28,20),(21,27),(12,28),(4,23)],p[1])
    c.poly([(5,16),(10,7),(20,5),(25,10),(27,19),(20,25),(12,27),(6,22)],p[3])
    c.poly([(6,15),(12,7),(20,6),(16,13),(8,21)],p[6])
    c.poly([(8,20),(13,11),(21,8),(25,18),(19,24),(12,24)],p[5])
    c.poly([(14,21),(18,11),(21,9),(23,18),(19,23)],p[4])
    edge(c,p[7],(6,16),(10,10),(13,8),(20,6))
    edge(c,p[8],(9,14),(12,10),(15,9))
    edge(c,p[6],(10,22),(13,24),(19,24),(24,19))
    edge(c,p[3],(6,18),(10,21),(15,22))
    c.line(13,26,19,26,p[5])
    c.line(24,12,25,16,p[7])
    c.line(7,17,8,17,p[8])
    for x,y in [(10,18),(15,20),(12,16),(17,10),(21,20),(20,22)]:
        c.put(x,y,p[7])
        c.put(x+1,y+1,p[3])
    if item == 'insect_amber':
        c.line(13,21,20,12,p[1],2)
        c.poly([(17,14),(13,11),(11,14),(15,17)],p[2])
        c.poly([(17,17),(21,16),(21,20),(17,18)],p[2])
        c.line(13,13,15,15,p[6])
        c.line(19,17,20,18,p[6])
        c.put(16,17,p[5])
        c.line(20,12,23,11,p[1])
        c.line(20,12,20,9,p[1])
    else:
        edge(c,p[3],(12,19),(15,18),(19,13),(22,13))
        edge(c,p[6],(12,20),(16,19),(19,16),(21,16))


def icon(item):
    if item in ('raw_silver','raw_cold_iron'):
        return ore_lump(item, ramp(SILVER if item == 'raw_silver' else FROST))
    if item.endswith('_ingot'):
        return bar(item, ramp({'silver_ingot': SILVER, 'cold_iron_ingot': FROST, 'gengjin_ingot': GOLD}[item]))
    p = ramp({'silver_wire': SILVER, 'magnetite': BLACK, 'cinnabar': RUBY, 'wood_amber': AMBER,
              'insect_amber': AMBER, 'gengjin_sand': GOLD, 'thunder_sand': OCHRE,
              'tide_crystal': TIDE, 'thunder_crystal': VIOLET, 'gengjin_core': GOLD}[item])
    c = Canvas()
    if item == 'magnetite':
        magnetite(c,p)
    elif item in ('cinnabar','thunder_sand','gengjin_sand'):
        sand(item,c,p)
    elif item == 'silver_wire':
        wire(c,p)
    elif item in ('wood_amber','insect_amber'):
        amber(item,c,p)
    elif item == 'tide_crystal':
        for x,y,w,h,t in [(9,10,5,14,-4),(22,8,5,16,4),(15,3,6,23,2),(20,16,4,12,2),(10,17,4,10,-2)]:
            shard(c,p,x,y,w,h,t)
        edge(c,p[8],(10,11),(16,5),(16,14))
        edge(c,p[6],(12,24),(17,22),(21,24))
    elif item == 'thunder_crystal':
        c.poly([(4,18),(14,5),(26,3),(20,13),(27,14),(9,29),(12,19)],p[1])
        c.poly([(5,17),(14,6),(24,4),(17,15),(24,15),(10,27),(15,17)],p[4])
        c.poly([(5,17),(14,6),(18,6),(12,15),(17,15),(10,27),(13,17)],p[5])
        edge(c,p[6],(5,17),(14,5),(25,4))
        edge(c,p[2],(25,5),(16,14),(21,15),(10,27))
        edge(c,p[8],(18,6),(11,16),(19,16),(10,27))
        edge(c,p[7],(21,6),(14,14),(17,14))
        c.line(7,14,12,9,p[8])
        c.line(21,18,23,16,p[6])
    elif item == 'gengjin_core':
        shard(c,p,16,4,12,24,3)
        c.poly([(7,12),(14,9),(24,11),(22,18),(14,23),(9,19)],p[2])
        edge(c,p[7],(6,13),(14,9),(23,11),(21,17),(14,22),(8,19))
        edge(c,p[6],(10,15),(15,11),(20,12),(18,17),(14,19),(11,17),(10,15))
        c.poly([(12,15),(16,12),(19,14),(16,18),(13,17)],p[5])
        c.line(14,15,16,13,p[8])
        c.put(16,16,p[7])
        edge(c,p[3],(8,20),(10,22),(14,24),(22,21),(24,17))
        edge(c,p[6],(7,18),(10,21),(14,23))
        edge(c,p[5],(16,24),(20,22),(22,22))
        c.line(12,24,13,26,p[2])
        c.line(17,8,22,9,p[8])
    return finish(c,p,1.2)
