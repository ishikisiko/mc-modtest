"""虚空中的起始浮岛。预览省去看不到的内部岩层，游戏为整座岛写入实心山体。"""

from math import atan2, cos, floor, sin

from tools.architecture_kit import Piece
from tools.wilderness_landmarks.geometry import tree_samples

from .craft import DIRT, FLAG, GRASS, STONE, cherry, mc, rect


WIDTH = 64
DEPTH = 72


def column(x, z):
    """围着平地留出几道错开的石肩，岛底沿两条偏心石脊收拢。"""
    a, b = x-31.5, z-35.5
    theta = atan2(b, a)
    distance = ((a/44)**4 + (b/48)**4)**.25
    waves = (.065*sin(5*theta) + .042*cos(9*theta) + .023*sin(16*theta)
             + .024*cos(.46*x+.19*z) + .015*sin(.34*x-.65*z))
    edge = 1.055 + waves - distance
    if edge <= 0:
        return None
    margin = max(-x, x-WIDTH+1, -z, z-DEPTH+1, 0)
    height = 0
    if margin:
        ridge = max(0, .55 + .42*sin(.23*x+.17*z) + .24*cos(.46*x-.31*z))
        high = 1.42 if z > DEPTH or x < 0 else .5
        height = floor(min(margin*.87, 36*edge)*ridge*high) - max(0, 2-floor(32*edge))
    tooth = max(0, 1-((a-11)/18)**2-((b-5)/24)**2)
    spur = max(0, 1-((a+16)/12)**2-((b+12)/17)**2)
    flute = sin(.38*x+.17*z) + .55*cos(.82*x-.47*z) + .27*sin(1.15*z+.24*x)
    crag = max(0, 1-((a-18)/9)**2-((b+29)/12)**2)
    bottom = -5 - floor(19*edge + 17*tooth + 16*spur + 10*crag + 2.1*flute)
    return bottom, height


def island(*, solid=False):
    terrain = {}
    rock = mc("stone")
    grey = mc("andesite")
    base = mc("tuff")
    shapes = {p: column(*p) for p in rect(-22, -22, WIDTH+22, DEPTH+22)}
    shapes = {p: value for p, value in shapes.items() if value}
    for (x, z), (lo, high) in shapes.items():
        neighbours = [shapes.get(p, (high, lo)) for p in ((x-1,z), (x+1,z), (x,z-1), (x,z+1))]
        upper = min(high-1, *(t[1] for t in neighbours))
        lower = max(lo, *(t[0] for t in neighbours))
        seam = floor(1.6*sin(x*.23) + 1.9*cos(z*.16))
        for y in range(lo, high):
            if not solid and lower < y < upper:
                continue
            stone = base if y < seam-12 else grey if -7 <= y-seam <= -5 else rock
            if y == high-1:
                stone = GRASS
            elif y == high-2:
                stone = DIRT
            terrain[x, y, z] = stone
    if not all(shapes[x, z][1] == 0 for x, z in rect(0, 0, WIDTH-1, DEPTH-1)):
        raise ValueError("岛肩侵入住宅平地")
    # 迎客石坪在前缘。住处留空时从石坪走进草地。
    for x, z in rect(27, 1, 36, 8):
        if x in (27, 36) and z in (1, 8):
            continue
        terrain[x, -1, z] = STONE if x in (27, 36) or z in (1, 8) else FLAG
    for x in (27, 36):
        for z in (2, 7):
            terrain[x, 0, z] = Piece("dressed", "foot").state()
            terrain[x, 1, z] = Piece("dressed", "post").state()
            terrain[x, 2, z] = Piece("dressed", "lantern").state()
    for x, z, name in (
        (-6, 20, "lingyue_3"), (-5, 29, "donghai_1"), (-8, 46, "beiyuan_4"),
        (-6, 52, "lingyue_1"), (-5, 59, "donghuang_2"), (6, 76, "beiyuan_4"),
        (18, 78, "donghai_1"), (24, 77, "lingyue_3"), (38, 77, "donghuang_3"),
        (44, 78, "donghai_1"), (54, 76, "beiyuan_5"), (68, 59, "cherry"),
        (70, 48, "donghuang_4"), (69, 39, "lingyue_4"), (68, 33, "beiyuan_3"),
        (68, 14, "donghuang_4"), (13, -5, "donghuang_1"), (48, -5, "beiyuan_7"),
    ):
        tree = cherry() if name == "cherry" else tree_samples()[name]
        y = shapes[x, z][1]
        for (a, h, b), state in tree.items():
            point = (x+a, y+h, z+b)
            if h >= 0 and (point in terrain or y+h < shapes.get((x+a,z+b), (0,-1))[1]):
                raise ValueError(("整株树和石肩相交", point, name))
            terrain[point] = state
    return terrain
