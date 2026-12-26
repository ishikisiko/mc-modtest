"""图纸以完整一格为落点。以北向模型为基准，turn 是顺时针直角数。"""

from .catalogue import Piece


def subtract_box(box, opening):
    """在实体中开一个长方形的洞；留下的各面沿用原有材质和用途。"""
    if any(min(box[i+3], opening[i+3]) <= max(box[i], opening[i]) for i in range(3)):
        return [box]
    core = list(box)
    result = []
    for axis in range(3):
        if core[axis] < opening[axis]:
            side = core.copy()
            side[axis+3] = opening[axis]
            result.append(side)
            core[axis] = opening[axis]
        if core[axis+3] > opening[axis+3]:
            side = core.copy()
            side[axis] = opening[axis+3]
            result.append(side)
            core[axis+3] = opening[axis+3]
    return result


def ring(x0, x1, z0, z1, *, mitred=False):
    """围合一圈，给出每段的外向和角点。四角各归一个檐面。"""
    corners = {(x1, z1): 0, (x0, z1): 1, (x0, z0): 2, (x1, z0): 3} if mitred else {}
    for z, turn in ((z0, 2), (z1, 0)):
        for x in range(x0, x1+1):
            yield x, z, corners.get((x, z), turn), x in (x0, x1)
    for x, turn in ((x0, 1), (x1, 3)):
        for z in range(z0+1, z1):
            yield x, z, turn, False


def eave_ring(frame, x0, x1, z0, z1, y, tile):
    for x, z, turn, corner in ring(x0, x1, z0, z1, mitred=True):
        frame.put(x, y, z, tile, "hip" if corner else "eave", turn)


def skirt(frame, x0, x1, z0, z1, y, tile):
    """围合两进的重檐，内侧的楼板和腰窗按各层用途留设。"""
    eave_ring(frame, x0, x1, z0, z1, y, tile)
    for x, z, turn, _ in ring(x0+1, x1-1, z0+1, z1-1):
        frame.put(x, y, z, tile, "upper", turn)


class Frame:
    def __init__(self):
        self.pieces: dict[tuple[int, int, int], Piece] = {}

    def put(self, x, y, z, material, cut, turn=0):
        pos = x, y, z
        if not all(type(n) is int for n in pos) or pos in self.pieces:
            raise ValueError(("建材落点不是空的整数格", pos, material, cut, self.pieces.get(pos)))
        self.pieces[pos] = Piece(material, cut, turn)

    def column(self, x, z, base, cap, wood="cedar", *, cross=None):
        """柱头可以直接承接两侧的梁。cross 是柱身另有穿枋的高度。"""
        self.put(x, base, z, wood, "foot")
        for y in range(base+1, cap):
            if y == cross:
                self.put(x, y, z, wood, "through", 1)
            else:
                self.put(x, y, z, wood, "post")
        self.put(x, cap, z, wood, "joint")

    def pier(self, x, z, base, cap, wood="pine", turn=0):
        """较粗的檐柱，柱头可随檐口方向转动。"""
        self.put(x, base, z, wood, "plinth", turn)
        for y in range(base+1, cap):
            self.put(x, y, z, wood, "pier", turn)
        self.put(x, cap, z, wood, "corbel", turn)

    def flight(self, x, y, z, rise, width, material, turn=0):
        """从第一步的左侧开始，沿朝向逐格上升。相邻踏步之间用倒台阶托住。"""
        dx, dz = ((1, 0), (0, 1), (-1, 0), (0, -1))[turn]
        for n in range(rise):
            for w in range(width):
                a, c = x+dx*w+dz*n, z+dz*w-dx*n
                self.put(a, y+n, c, material, "stair", turn)
                if n:
                    self.put(a, y+n-1, c, material, "inverted", turn)

    def desk(self, x, y, z, width, wood, turn=0):
        """两端立案脚，案面可以向左右续接。起点和朝向与屋脊一致。"""
        dx, dz = ((1, 0), (0, 1), (-1, 0), (0, -1))[turn]
        for i in range(width):
            cut = "trestle" if i in (0, width-1) else "counter"
            self.put(x+dx*i, y, z+dz*i, wood, cut, turn)

    def shelf(self, x, y, z, width, height, wood, turn=0):
        """下层存物，上层放书。书脊朝向 +Z，turn 沿水平方向旋转。"""
        dx, dz = ((1, 0), (0, 1), (-1, 0), (0, -1))[turn]
        for i in range(width):
            self.put(x+dx*i, y, z+dz*i, wood, "cabinet", turn)
            for j in range(1, height):
                self.put(x+dx*i, y+j, z+dz*i, wood, "shelf", turn)

    def couch(self, x, y, z, fabric, turn=0):
        """从榻头向外铺两格，供室内陈设使用。"""
        dx, dz = ((0, 1), (-1, 0), (0, -1), (1, 0))[turn]
        self.put(x, y, z, fabric, "bolster", turn)
        self.put(x+dx, y, z+dz, fabric, "blanket", turn)

    def room(self, x0, x1, z0, z1, floor, height, material, *, doors, windows=(), studs=(), shared=(),
             clear=None, window_rows=(1, 2), window="shutter"):
        """围一间木骨墙。门窗和共墙用实际平面位置给出，不占室内格。"""
        for x, z, turn, corner in ring(x0, x1, z0, z1, mitred=True):
            if (x, z) in shared:
                continue
            for h in range(height):
                if corner:
                    cut = "corner"
                elif (x, z) in doors and h < (height-1 if clear is None else clear):
                    continue
                elif h == height-1:
                    cut = "header"
                elif (x, z) in studs:
                    cut = "stud"
                elif (x, z) in windows and h in window_rows:
                    cut = window
                else:
                    cut = "infill"
                self.put(x, floor+h, z, material, cut, turn)

    def gable(self, x, z, width, ridge, back, front, tile, turn=0, *, wood="cedar",
              supports=(), snow=(), masts=(), openings=(), bare=()):
        """从正脊的起点沿宽度拼双坡。坡长含檐口，长短坡可独立设置。"""
        if width < 2 or back < 1 or back % 2 != 1 or front < 0 or (front and front % 2 != 1):
            raise ValueError(("坡瓦必须成对连接到檐口", width, back, front))
        dx, dz = ((1, 0), (0, 1), (-1, 0), (0, -1))[turn]
        for i in range(width):
            rx, rz = x+dx*i, z+dz*i
            end = i in (0, width-1)
            cap = "end" if end else "ridge"
            if (rx, rz) not in openings:
                self.put(rx, ridge, rz, tile, "mast" if i in masts else cap, (turn+2) % 4 if i == 0 else turn)
            for side, rows in ((-1, back), (1, front)):
                angle = (turn+2) % 4 if side < 0 else turn
                for d in range(1, rows+1):
                    a, c = rx-dz*side*d, rz+dx*side*d
                    if (a, c) in openings:
                        continue
                    h = ridge-d//2
                    if d == rows:
                        self.put(a, h, c, tile, "wing" if end else "eave", angle)
                        continue
                    cut = "lower" if d % 2 else "upper"
                    if (a, c) in bare:
                        self.put(a, h, c, wood, "rafter_" + cut, angle)
                    else:
                        self.put(a, h, c, tile, "snow_" + cut if (a, c) in snow else cut, angle)
                    if d % 2 and (a, c) not in supports:
                        self.put(a, h-1, c, wood, "purlin", angle)
