"""街坊共用的廊棚、连户和石台。院落、设备与接街位置分别由各城安排。"""

from tools.architecture_kit import Frame

from .craft import EAST, GRASS, SOUTH, STONE, WEST, House, mc
from .reserves import reserve_floor


class Ward(House):
    def __init__(self, plan, style, idea, surface=GRASS):
        width, depth = plan["size"]
        super().__init__({"size": [width, 0, depth]}, style, plan["path"][0][0], idea)
        if surface != GRASS:
            self.pave((0, 0, width-1, depth-1), surface)
        self.reserve_floor, self.reserve_note = reserve_floor(plan)
        self.blocks.update(self.reserve_floor)

    def plinth(self, bounds, height, stone=STONE, *, start=0):
        for y in range(start, height):
            self.pave(bounds, stone, y)

    def porch(self, x, y, z, half, depth, *, turn=0, height=5, openings=()):
        """两侧檐柱按相同的开间排布，中间可贯通。turn=1 时屋脊沿南北。"""
        u, v = (z, x) if turn else (x, z)
        for side in (-1, 1):
            self.colonnade(u-half+1, u+half-1, v+side*(depth-1),
                           y, height, turn, openings)
        self.cover(x, y+height, z, half, depth, turn)

    def row(self, x, y, z, face, *, length=10, glass=False):
        """两户共一堵山墙。门朝巷道，檐下的过道与室内地面等高。"""
        turn = int(face in (WEST, EAST))
        rx, rz = (4, length) if turn else (length, 4)
        u, v = (z, x) if turn else (x, z)
        doors = (u-length//2, u+length//2)
        self.pave((x-rx-1-turn, z-rz-2+turn, x+rx+1+turn, z+rz+2-turn),
                  self.style.floor, y-1)
        self.room((x-rx, z-rz, x+rx, z+rz), y, {face: doors}, glass=glass)
        for t in range(v-3, v+4):
            a, b = (t, u) if turn else (u, t)
            for h in range(5):
                self.join(a, y+h, b, self.style.wall, "header" if h == 4 else "infill", 1-turn)
        front = 1 if face in (EAST, SOUTH) else -1
        for sign in (-1, 1):
            gates = doors if sign == front else ()
            self.colonnade(u-length, u+length, v+6*sign, y, 5, turn, gates, rail=y>1)
        self.cover(x, y+5, z, length+2, 7, turn, close=True)
        for door in doors:
            a, b = (x, door) if turn else (door, z)
            self.join(a, y+4, b, "lantern", "lamp")
        return doors

    def desk(self, x, y, z, width, turn=0):
        frame = Frame()
        frame.desk(x, y, z, width, "pine", turn)
        self.frame(frame)

    def tea(self, x, y, z, turn=0):
        self.join(x, y, z, "oak", "table", turn)
        for sign in (-1, 1):
            self.join(x+sign*turn, y, z+sign*(1-turn), "cedar", "bench", turn)

    def barrels(self, x, y, z, count, *, turn=0, height=1):
        for i in range(count):
            for j in range(height):
                self.set(x+i*(1-turn), y+j, z+i*turn, mc("barrel", facing="up", open=False))

    def rail(self, x, y, z, count, *, turn=0, material="dressed"):
        for i in range(count):
            cut = "end_post" if i in (0, count-1) else "balustrade"
            self.join(x+i*(1-turn), y, z+i*turn, material, cut, turn)
