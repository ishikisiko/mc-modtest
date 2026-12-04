"""从工位操作位置裁出的像素贴片。坐标对应菜单里的逻辑像素。"""
from math import ceil
from tools.talisman.array_console import rgb


class Canvas:
    """使用二倍贴图，细边和铆钉保留半个逻辑像素。"""
    SCALE = 2

    def __init__(self, raster, width, height):
        self.image = raster(width*self.SCALE, height*self.SCALE)

    @staticmethod
    def scaled(values):
        return tuple(round(x*Canvas.SCALE) for x in values)

    def box(self, x, y, X, Y, color):
        x1, y1, x2, y2 = self.scaled((x,y,X,Y))
        self.image.rectangle((x1,y1,x2-1,y2-1),fill=rgb(color))

    def edge(self, x, y, X, Y, fill, high, low):
        self.box(x,y,X,Y,low)
        self.box(x,y,X-.5,Y-.5,high)
        self.box(x+.5,y+.5,X-.5,Y-.5,fill)

    def polygon(self, points, fill, shade=None):
        vertices = [self.scaled(point) for point in points]
        edges = list(zip(vertices, vertices[1:] + vertices[:1]))
        for y in range(min(p[1] for p in vertices), max(p[1] for p in vertices)):
            line = y + .5
            cuts = sorted(x + (line-a)*(X-x)/(b-a)
                          for ((x,a),(X,b)) in edges if min(a,b) <= line < max(a,b))
            for left, right in zip(cuts[::2], cuts[1::2]):
                for x in range(ceil(left-.5),ceil(right-.5)):
                    self.image.point((x,y),rgb(fill))
        if shade:
            for (x,y),(X,Y) in edges:
                self.image.line((x,y,X,Y),fill=rgb(shade))

    def line(self, points, color, width=.5):
        self.image.line(self.scaled(points), fill=rgb(color), width=round(width*self.SCALE))

    def oval(self, x, y, X, Y, fill, out=None):
        self.image.ellipse(self.scaled((x,y,X,Y)),fill=rgb(fill),
                           outline=rgb(out) if out else None)


def rivet(c, x, y, diameter=2.5):
    c.oval(x,y,x+diameter,y+diameter,'646362','3d3836')
    c.box(x+.5,y+.5,x+diameter*.58,y+diameter*.5,'e1c8a3')


def lever(raster, running):
    c = Canvas(raster,22,34)
    pivot=(11.5,18)
    tip=(16,5.5) if running else (5.5,27.5)
    c.oval(5.5,12.5,17.5,24.5,'5e4f45','302e2d')
    c.oval(6.5,12.5,16.5,23.5,'aa8961','674731')
    c.line((*pivot,*tip),'312e31',4)
    c.line((pivot[0]-.6,pivot[1],tip[0]-.6,tip[1]),'9e9180',2)
    c.line((pivot[0]-.6,pivot[1]-1,tip[0]-.6,tip[1]+.5),'dac9a7',.75)
    c.oval(8.75,15.25,14.25,20.75,'676a65','3a3734')
    c.oval(9.5,15.25,12.75,17.75,'c4b798')
    x,y=tip
    c.polygon(((x-4,y-2),(x+3.5,y-3),(x+5,y),(x+3.5,y+2.3),
               (x-3.4,y+2.3),(x-5,y+.2)),
              'b85d42' if running else '965446','5a382f')
    c.line((x-3.3,y-1.5,x+2.9,y-2.4,x+3.9,y-1.4),'ecc18e' if running else 'd3a47c',1)
    return c.image


def wheel(raster):
    c=Canvas(raster,24,24)
    c.edge(5,5,19,19,'57555a','9c968c','382f30')
    c.box(5,10,19,14,'404447')
    c.polygon(((8,4),(14,3),(18,6),(18,18),(14,21),(8,20),(6,17),(6,7)),
              'b47e52','5d4240')
    c.polygon(((13,4),(17,6),(17,18),(13,20),(14,16),(14,8)),
              '775242')
    c.line((8,7,9,5,13,4),'ecc291',1)
    for y in (7,10,13,16,19):
        c.line((7,y,13,y-.5),'654b42',1)
        c.line((8,y+.5,12,y+.25),'dca776',.5)
    c.box(17.5,10.5,19,13.5,'c8bb9d')
    return c.image


def slip(raster):
    c=Canvas(raster,24,24)
    c.polygon(((6,3.5),(16.5,3.5),(20,6.5),(20,21.5),(6,21.5),(3.5,18),(3.5,6)),
              'e3c697','8d694d')
    c.polygon(((5,5),(15.5,5),(18.5,7.5),(18.5,20),(6,20),(5,17.5)),
              'eddfb5')
    c.polygon(((16.5,4),(19.5,7),(16.5,8)),'b78d5b')
    c.edge(8,2,13,6,'646063','b9b6a7','554536')
    c.box(9,2.6,12,4.5,'a8754c')
    c.line((7,10,16.5,10),'b89c78')
    c.line((7,12.5,15,12.5),'c7aa82')
    c.edge(13,15,17.5,18.5,'b55b43','d18a5f','8c4935')
    return c.image


def arrow(raster, name):
    c=Canvas(raster,24,24)
    if name == 'back':
        shape=((2,12),(10,4),(10,9),(17,9),(17,5),(22,5),
               (22,13),(19,16),(10,16),(10,20))
        light=(3,11,9,5,9,9,17.5,9,17.5,6,21.5,6)
    else:
        shape=((2,12),(11,4),(11,8),(22,8),(22,16),(11,16),(11,20))
        light=(3,11.5,10,5,10,8,21.5,8)
    if name == 'right':
        shape=tuple((24-x,y) for x,y in shape)
        light=tuple(24-v if i%2==0 else v for i,v in enumerate(light))
    c.polygon(shape,'9d5d3b','4d3a34')
    c.line(light,'dfab73',1)
    return c.image


def firebox(raster, flicker):
    c=Canvas(raster,49,24)
    c.polygon(((2,4),(8,1),(41,1),(47,4),(47,22),(2,22)),
              '735147','4c3734')
    c.polygon(((3,4),(9,1.5),(40,1.5),(46,4),(41,6),(8,6)),
              'b2866d')
    c.edge(4,6,45,20,'976955','ba907a','5d4441')
    c.polygon(((8,7),(41,7),(42.5,9),(42.5,18),(6.5,18),(6.5,9)),
              '392f30','493939')
    c.line((7,18,42,18),'c69b7b',1)
    c.box(10,15,39,17,'564243')
    c.box(10.5,15,15.5,16.5,'6b5050')
    c.box(32.5,15,37.5,16,'6b5050')
    if flicker:
        for x,y,h in ((13,16,6),(19,16,9),(27,16,6+(flicker%2)*3),(33,16,5)):
            c.polygon(((x-3,y),(x-3.5,y-2),(x-1,y-h+2),
                       (x+1,y-h),(x+3,y-2),(x+3,y)),
                      'ce6438')
            c.polygon(((x-1.8,y),(x-.7,y-h*.4),(x+.4,y-h*.61),(x+1.7,y)),
                      'faca74')
        c.line((9,16.5,39,16.5),'b46846')
    rivet(c,4.5,7.5,2)
    rivet(c,42,7.5,2)
    return c.image


def drawing_sheet(raster):
    c=Canvas(raster,58,69)
    c.polygon(((2,1),(56,1),(57.5,3),(57.5,66.5),(55,68),(2,68),(1,66),(1,3)),
              '968167','736353')
    c.edge(2,3,56,67,'bca687','d6be99','8c735b')
    c.polygon(((6,4),(51,4),(54.5,7),(53.5,61),(50,64.5),(6,64.5),(4.5,62),(4.5,5.5)),
              'e5d2a9','a98b63')
    c.polygon(((6,5),(51,5),(53.5,7),(52.5,60),(49.5,63),(6.5,63),(5.5,61.5),(5.5,6)),
              'f2e5c7')
    c.polygon(((49.5,63),(49.5,60),(52.5,60)), 'c5ac86')
    for x, y, length in ((6,10,3),(8,19,2),(49,23,2),(46,37,3),(47,55,4),(8,58,4),
                         (21,53,2),(7,44,2),(37,6,3),(9,31,3),(22,62,4)):
        c.line((x,y,x+length,y),'e6d7b9')
    for x in (4.5,47.5):
        c.edge(x,2,x+6,7,'977351','f0cd9d','60493a')
        c.box(x+1,3,x+4.5,4,'c8a574')
        c.box(x+2,3.8,x+3.5,5,'675246')
    return c.image


def press_guide(raster):
    c=Canvas(raster,10,13)
    c.edge(.5,0,9.5,4,'596169','acaaa0','403a37')
    c.edge(3,3,7,13,'777475','bab9a9','444145')
    c.box(4,4,5.25,12.5,'c8c1af')
    return c.image


def press_head(raster):
    c=Canvas(raster,16,6)
    c.polygon(((.5,2),(3,0),(13,0),(15.5,2),(15.5,4.5),(13.5,5.5),(2.5,5.5),(.5,4)),
              '9f7753','614237')
    c.line((1,2,3,1,13,1,15,2),'edc48c',.75)
    c.box(2,2.5,14,4.5,'b48459')
    c.box(3,4.5,13,5.5,'684838')
    c.box(3,3,4,4.25,'ebc087')
    c.box(12,3,13,4.25,'ebc087')
    return c.image


def ticket(raster):
    c=Canvas(raster,86,15)
    c.polygon(((1,1),(83.5,1),(85.5,3),(85.5,13.5),(83.5,14.5),(2,14.5),(0,13.5),(0,2)),
              'b19975','6d5d4d')
    c.polygon(((1.5,1.5),(83.5,1.5),(84.5,3),(84.5,12.5),(82.5,13.5),(2,13.5),(1,12.5),(1,3)),
              'f0e2be')
    c.line((3,3,80,3),'f9edcf')
    c.line((3,12.5,80,12.5),'d4c099')
    c.edge(3,0,7.5,6.5,'7c674e','d7bd8b','685241')
    c.box(4.25,.5,6.25,4.5,'c4a578')
    c.polygon(((80,11),(84.5,11),(84.5,12.5),(82.5,13.5),(80,13.5)),
              'bc6147')
    return c.image


def die_bed(raster):
    c=Canvas(raster,44,55)
    c.polygon(((2,0),(41,0),(44,3),(44,51),(41,55),(3,55),(0,52),(0,3)),
              '413c3e','28272b')
    c.polygon(((3,1),(40.5,1),(43,4),(43,51),(40.5,54),(3,54),(1,51),(1,4)),
              '71737a')
    c.edge(3.5,3,40.5,52,'514a4b','9b9a92','343135')
    c.edge(6.5,8,37.5,46,'433c42','655c59','262529')
    c.edge(9,11,35,43,'665d56','332f32','a69b84')
    for x in (5,36.5):
        c.edge(x,7,x+2.5,47.5,'746a5f','bcb095','3e3b3b')
    for y in (4,45.5):
        c.edge(4,y,40,y+5.5,'a7744e','eac694','624334')
        c.box(7,y+1,37,y+2,'d49e66')
        c.box(7,y+3.5,37,y+4.75,'89563e')
        for x in (4.5,36.5):
            c.edge(x,y-.5,x+3,y+6,'707277','b6ada1','3a393a')
    for x in (1.9,40.4):
        for y in (2.6,49.5):
            rivet(c,x,y,1.5)
    return c.image


WORKSTATION = {
    'wheel_part': wheel,
    'slip_part': slip,
    'left_part': lambda raster: arrow(raster, 'left'),
    'right_part': lambda raster: arrow(raster, 'right'),
    'back_part': lambda raster: arrow(raster, 'back'),
    'firebox': lambda raster: firebox(raster, 0),
    'firebox_low': lambda raster: firebox(raster, 1),
    'firebox_high': lambda raster: firebox(raster, 2),
    'drawing_sheet': drawing_sheet,
}

TALISMAN = {
    'press_guide': press_guide,
    'press_head': press_head,
    'work_ticket': ticket,
    'die_bed': die_bed,
}
