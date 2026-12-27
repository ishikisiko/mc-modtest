"""洞天住宅的独立样稿。地面以脚下为零，矩形两端都计入，+z 朝后院。"""

from dataclasses import dataclass
from functools import cache

from tools.architecture_kit import Frame, Piece
from tools.architecture_kit.pitched import BROAD, GALLERY, HALL, NARROW, PORCH, pitched
from tools.house_choices.model import KIT, mc
from tools.province_capitals.quarters.trees import read_shapes
from tools.reference_courtyard.assembly_scene import Site
from tools.wilderness_landmarks.geometry import tree_samples


# 檐深包含瓦当。保留各段坡度，宽厅只在脊下加陡坡。
PITCHES = {2: PORCH, 3: NARROW, 4: HALL, 5: GALLERY,
           6: (*GALLERY, (3, "steep")), 7: BROAD, 8: (*BROAD, (4, "steep"))}
NORTH, EAST, SOUTH, WEST = range(4)
DIRECTIONS = ((0, -1), (1, 0), (0, 1), (-1, 0))
GRASS = mc("grass_block", snowy=False)
DIRT = mc("dirt")
STONE = mc("stone_bricks")
FLAG = mc("smooth_stone")
WOOD = mc("spruce_planks")
WATER = mc("water", level=0)
GRAVEL = mc("gravel")


def rect(a, b, c, d):
    for x in range(a, c + 1):
        for z in range(b, d + 1):
            yield x, z


@cache
def cherry():
    group = read_shapes()[1]["lingyue"]
    roots = [t["root"] for t in group["trees"]]
    target = next(t["root"] for t in group["trees"] if t["species"] == "cherry")
    tree = {}
    for (x, y, z), state in group["blocks"]:
        root = min(roots, key=lambda p: (x - p[0]) ** 2 + (z - p[2]) ** 2)
        if root == target:
            tree[x - root[0], y - root[1], z - root[2]] = state
    return tree


@dataclass(frozen=True)
class Style:
    tile: str
    timber: str
    wall: str = "whitewash"
    footing: str = STONE
    floor: str = WOOD


class House:
    def __init__(self, info, style, entry, idea):
        self.width, _, self.depth = info["size"]
        self.style = style
        self.entry = entry
        self.idea = idea
        self.views = []
        self.blocks = {}
        self.assemblies = []
        self.roof = set()
        self.trees = set()
        self.stops = {}
        self.pave((0, 0, self.width-1, self.depth-1), DIRT, -2)
        self.pave((0, 0, self.width-1, self.depth-1), GRASS)

    def set(self, x, y, z, block):
        point = (x, y, z)
        if point in self.blocks:
            raise ValueError(("同格重复", point, self.blocks[point], block))
        self.blocks[point] = block

    def join(self, x, y, z, material, form, turn=0):
        self.set(x, y, z, Piece(material, form, turn).state())

    def finish_soil(self):
        # 草坪上加了室内地板、实心台基或种下竹子时，底层使用泥土。
        covers = {mc(name) for name in ("spruce_planks", "dark_oak_planks", "stone_bricks", "bricks",
                                        "tuff_bricks", "deepslate_bricks", "bamboo", "composter", "barrel")}
        for (x, y, z), state in self.blocks.items():
            if state == GRASS and self.blocks.get((x, y+1, z), "").partition("[")[0] in covers:
                self.blocks[x, y, z] = DIRT

    def frame(self, frame, *, cover=False):
        for p, piece in frame.pieces.items():
            self.set(*p, piece.state())
            if cover:
                self.roof.add(p)

    def pave(self, bounds, block=FLAG, y=-1):
        for x, z in rect(*bounds):
            if y < 0:
                self.blocks[x, y, z] = block
            else:
                self.set(x, y, z, block)

    def path(self, points, radius=1, block=GRAVEL):
        for (x, z), (a, b) in zip(points, points[1:]):
            if x != a and z != b:
                raise ValueError(("斜巷", points))
            self.pave((min(x, a)-radius, min(z, b)-radius, max(x, a)+radius, max(z, b)+radius), block)

    def pond(self, strips):
        for z, end, x, right in strips:
            self.pave((x, z, right, end), mc("clay"), -2)
            self.pave((x, z, right, end), WATER)

    def tree(self, x, z, sample, y=0):
        tree = cherry() if sample == "cherry" else tree_samples()[sample]
        for (a, h, b), state in tree.items():
            p = (x+a, y+h, z+b)
            if h < 0 and self.blocks.get(p) in (DIRT, GRASS):
                self.blocks[p] = state
            else:
                self.set(*p, state)
                self.trees.add(p)

    def garden(self, trees, shrubs=(), bamboo=()):
        for tree in trees:
            self.tree(*tree)
        for i, (x, z) in enumerate(shrubs):
            self.set(x, 0, z, mc(("flowering_azalea", "fern", "azalea", "oxeye_daisy")[i % 4]))
        for x, z, height in bamboo:
            for j in range(height):
                leaves = "none" if j < height-3 else "small" if j == height-3 else "large"
                self.set(x, j, z, mc("bamboo", age=1, leaves=leaves, stage=int(j == height-1)))
                self.trees.add((x, j, z))

    def steps_up(self, x, z, bottom, rise, width=3, face=SOUTH, block="stone_brick", *, indoor=False):
        dx, dz = DIRECTIONS[face]
        for i in range(rise):
            for side in range(width):
                u, v = x+i*dx+side*abs(dz), z+i*dz+side*abs(dx)
                for y in range(bottom, bottom+i):
                    if not indoor:
                        self.set(u, y, v, self.style.footing)
                    elif y == bottom+i-1:
                        self.set(u, y, v, WOOD)
                facing = ("north", "east", "south", "west")[face]
                self.set(u, bottom+i, v, mc(block+"_stairs", facing=facing, half="bottom",
                                             shape="straight", waterlogged=False))

    def lanterns(self, *points):
        for x, y, z in points:
            self.join(x, y, z, "dressed", "foot")
            self.join(x, y+1, z, "dressed", "lantern")

    def bed(self, x, y, z, color):
        for j, part in enumerate(("foot", "head")):
            self.set(x, y, z+j, mc(color+"_bed", facing="south", part=part, occupied=False))
        self.join(x+1, y, z+1, "pine", "cabinet")
        self.set(x+1, y+1, z+1, mc("lantern", hanging=False, waterlogged=False))

    def kitchen(self, x, y, z, facing="north"):
        for i, item in enumerate(("barrel", "crafting_table", "furnace", "smoker", "barrel")):
            props = {}
            if item == "barrel":
                props = dict(facing="up", open=False)
            if item in ("furnace", "smoker"):
                props = dict(facing=facing, lit=False)
            self.set(x+i, y, z, mc(item, **props))

    def table(self, x, y, z, wood="pine"):
        frame = Frame()
        frame.desk(x-1, y, z, 3, wood)
        self.frame(frame)
        for dx in (-1, 1):
            for dz in (-1, 1):
                self.join(x+dx, y, z+dz, wood, "chair", 2 if dz > 0 else 0)

    def shelves(self, x, y, z, count, turn=2, wood="pine"):
        frame = Frame()
        frame.shelf(x, y, z, count, 3, wood, turn)
        self.frame(frame)

    def cover(self, cx, y, cz, half, depth, turn=0, *, close=False):
        """瓦面、承檩、外挑的脊头取自同一套坡谱。封闭房间在两端补齐山墙。"""
        frame = Frame()
        courses = PITCHES[depth]
        pitched(frame, (cx, y, cz), half, courses, turn, self.style.tile)
        if close:
            for sign in (-1, 1):
                for v in range(1-depth, depth):
                    u = sign * (half-1)
                    x, z = (cx-v, cz+u) if turn else (cx+u, cz+v)
                    top = courses[-1][0] if not v else courses[depth-abs(v)-1][0]
                    for j in range(1, top+1):
                        if (x, y+j, z) not in frame.pieces:
                            frame.put(x, y+j, z, self.style.wall, "infill", 1-turn)
        self.frame(frame, cover=True)

    def colonnade(self, a, b, fixed, y, height, along_z, openings=(), rail=False):
        """按厅宽等分开间，柱子给门与桥头留出三格。"""
        timber = self.style.timber
        spans = max(1, round((b-a)/5))
        posts = [a+round((b-a)*i/spans) for i in range(spans+1)]
        posts = [i for i in posts if all(abs(i-t) > 1 for t in openings)]
        if not posts or posts[0] != a or posts[-1] != b:
            raise ValueError(("门或桥头占住角柱", a, b, openings))
        lamps = {(posts[0]+posts[1])//2, (posts[-1]+posts[-2]+1)//2}
        frame = Frame()
        for i in range(a, b+1):
            x, z = (fixed, i) if along_z else (i, fixed)
            if i in posts:
                frame.column(x, z, y, y+height-1, timber)
                continue
            cut = "lintel" if i in lamps else "beam"
            frame.put(x, y+height-1, z, timber, cut, int(along_z))
            if i in lamps:
                frame.put(x, y+height-2, z, "lantern", "lamp")
            if rail and all(abs(i-t) > 1 for t in openings):
                frame.put(x, y, z, timber, "rail", int(along_z))
        self.frame(frame)

    def room(self, bounds, y, exits, *, height=5, glass=False):
        a, b, c, d = bounds
        doors, windows, studs = set(), set(), set()
        for side, fixed, lo, hi in ((NORTH, b, a, c), (EAST, c, b, d), (SOUTH, d, a, c), (WEST, a, b, d)):
            centers = exits.get(side, ())
            for i in range(lo+1, hi):
                point = (fixed, i) if side % 2 else (i, fixed)
                gap = min((abs(i-k) for k in centers), default=100)
                if gap <= 1:
                    doors.add(point)
                elif gap == 2 or (i-lo) % 5 == 0:
                    studs.add(point)
                elif 2 <= i-lo <= hi-lo-2 and (i-lo) % 5 in (2, 3, 4):
                    windows.add(point)
        frame = Frame()
        frame.room(a, c, b, d, y, height, self.style.wall, doors=doors, windows=windows,
                   studs=studs, window_rows=range(1, height-1))
        for (x, h, z), piece in list(frame.pieces.items()):
            if (x, z) in windows and 0 < h-y < height-1:
                if glass:
                    frame.pieces[x, h, z] = Piece("pine", "crosslight" if h == y+height-2 else "glazed", piece.turn)
                elif h == y+height-2:
                    frame.pieces[x, h, z] = Piece(self.style.wall, "casement", piece.turn)
        self.frame(frame)

    def hall(self, title, center, radii, y, doors, *, glass=False):
        """厢房两侧各留一段檐廊，开间与屋脊取相同方向。"""
        cx, cz = center
        rx, rz = radii
        turn = int(rz > rx)
        a, b, c, d = cx-rx, cz-rz, cx+rx, cz+rz
        x0, z0, x1, z1 = a-1-turn, b-2+turn, c+1+turn, d+2-turn
        self.pave((x0, z0, x1, z1), self.style.floor, y-1)
        self.stops[title] = (cx, y, cz)
        self.room((a, b, c, d), y, doors, glass=glass)
        sides = ((WEST, x0), (EAST, x1)) if turn else ((NORTH, z0), (SOUTH, z1))
        lo, hi = (b, d) if turn else (a, c)
        for side, fixed in sides:
            self.colonnade(lo, hi, fixed, y, 5, turn, doors.get(side, ()))
        self.cover(cx, y+5, cz, max(rx, rz)+2, min(rx, rz)+3, turn, close=True)

    def screen(self, x, z, radius, *, gate=False):
        """木门按整扇的开合范围占格，月洞按五格石券占格。"""
        site = Site({**KIT, "size": [self.width, 32, self.depth]})
        if gate:
            site.place((x-2, 0, z), "double_door", "lattice")
            self.cover(x, 5, z+1, 4, 2)
        else:
            site.place((x-2, 0, z), "gate", "stone")
        self.assemblies.extend(site.assemblies)
        for p, block in site.blocks.items():
            self.set(*p, block.replace("open=false", "open=true"))
        for i in range(3, radius+1):
            for sign in (-1, 1):
                u = x+i*sign
                self.set(u, 0, z, self.style.footing)
                for h in range(1, 4):
                    form = "stud" if i == radius else "lattice" if h == 2 and i % 5 in (0, 1, 2) else "infill"
                    material = self.style.timber if form == "lattice" else self.style.wall
                    self.join(u, h, z, material, form)
                self.join(u, 4, z, self.style.tile, "ridge")
        self.lanterns((x-3, 0, z-1), (x+3, 0, z-1))
