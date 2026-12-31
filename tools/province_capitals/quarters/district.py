"""在现有城址上施工；只提交实际动过的格子，保留城外地形和未改动的方块实体。"""

from .kit import Frame, Kit
from .trees import SOIL, base

AIR = "minecraft:air"


class District:
    """平面坐标为城内 x、z，标高与原有铺位、天衡殿的本地坐标相同。"""

    def __init__(self, city, ground, height, lookup, original, field=None, ornaments=()):
        self.c = city
        self.r = city["region_id"]
        self.k = Kit(self.r)
        self.ground = ground
        self.height = height
        self.lookup = lookup
        self.ornaments = ornaments
        self.protect_trees(original)
        self.field = field
        self.beds = {}
        self.changes = {}
        self.tags = {}
        self.entrance = {}

    def protect_trees(self, original):
        self.original = original
        self.original_roots = {
            (x, z)
            for (x, y, z) in original
            if base(self.lookup((x, y, z))).endswith(("_log", ":bamboo")) and (x, y - 1, z) not in original
        }
        self.tree_roots = self.original_roots.copy()

    def frame(self, x, y, z, q=0):
        return Frame(self, x, y, z, q)

    def bed(self, frame, rx, rz):
        self.beds[frame.at(0, 0, 0)] = (rz, rx) if frame.q % 2 else (rx, rz)

    def get(self, pos, default=None):
        if pos in self.changes:
            return self.changes[pos] or default
        x, y, z = pos
        state = self.lookup(pos)
        if state == AIR:
            return default
        if state:
            return state
        top = int(self.ground[z, x])
        if y > top:
            return default
        terrain = self.c["terrain"]
        if y == top:
            return terrain["top_block"]
        if y >= top - terrain["subsurface_depth"]:
            return terrain["subsurface_block"]
        return terrain["fill_block"]

    def info(self, pos):
        state = self.get(pos, "")
        if state.startswith("@"):
            return self.k.parts[state[1:].rsplit("/", 1)[0]][0]
        return base(state)

    def put(self, x, y, z, state, tag=1):
        if not (0 <= y < self.height and 0 <= x < self.ground.shape[1] and 0 <= z < self.ground.shape[0]):
            raise ValueError((self.r, "营造越界", x, y, z))
        pos = (x, y, z)
        if state:
            self.changes[pos] = state
            self.tags[pos] = tag
        else:
            if pos in self.original:
                return
            self.changes[pos] = None
            self.tags.pop(pos, None)

    def top(self, x, z, ignore=()):
        for y in range(self.height - 1, -1, -1):
            state = self.get((x, y, z))
            if state and base(state) not in ignore:
                return y
        return -1

    def clear_column(self, x, y, z, high=None):
        for j in range(y, self.height if high is None else min(high, self.height)):
            if self.get((x, j, z)):
                self.put(x, j, z, None)

    def clear(self, x, z, end_x, end_z, y, high=None):
        for a in range(x, end_x):
            for b in range(z, end_z):
                self.clear_column(a, y, b, high)

    def is_floor(self, pos):
        if self.tags.get(pos) in (2, 4):
            return False
        state = self.get(pos)
        k = self.k
        return (
            base(state) in SOIL
            or state in (k.pave, k.st, k.floor, k.foot, k.plank)
            or (state and state.startswith("@path"))
            or (
                base(state).startswith("yuanxian:manor_")
                and base(state).endswith(
                    ("_flagstone", "_paving", "_setts", "_ashlar", "_bricks", "_snow", "_stone", "_floor")
                )
            )
            or base(state)
            in (
                "minecraft:spruce_planks",
                "minecraft:smooth_stone",
                "minecraft:stone",
                "minecraft:dirt_path",
                "minecraft:sandstone",
            )
        )

    def seat_lintels(self):
        # 重檐的两道梁可能上下相接。先按最终墙窗、柱头和吊件选定连接处，再一起补垫木。
        seats = {
            (x, y, z): self.k.seated(state)
            for (x, y, z), state in self.changes.items()
            if state in self.k.lintels and self.changes.get((x, y - 1, z)) in self.k.lintel_contacts
        }
        self.changes.update(seats)

    def check(self):
        conflict = self.original.intersection(self.changes)
        if conflict:
            raise ValueError((self.r, "营造占用原树", sorted(conflict)[:6]))
        for place in self.c["life"]["places"]:
            block = place.get("block")
            pos = tuple(place["block_pos"])
            if block and not place["id"].startswith("street_") and pos in self.changes and self.info(pos) != block:
                raise ValueError((self.r, "营造覆盖岗位", place["id"], pos, block, self.info(pos)))

    def trades(self):
        """原柜台锚有的在柜面，有的在商品层。同一截连续柜身、上面的货品都能打开本铺。"""
        occupied = {}
        for number, row in enumerate((item for item in self.c.get("market", []) if "counter" in item), 1):
            x, h, z = row["counter"]
            y = row["position"][1]
            pos = x, y, z
            # 以实际店面为准，不能用顾客斜向看柜的方向推断柜台的长度。
            state = self.get(pos, "")
            if not state.startswith("@trade/"):
                raise ValueError((self.r, row["name"], "缺少柜身", pos, state))
            step = int(state.rsplit("/", 1)[1]) % 2
            for sign in (-1, 1):
                for i in range(0, 8):
                    a = x + (1 - step) * sign * i
                    b = z + step * sign * i
                    if self.get((a, y, b)) != state:
                        break
                    for j in (y, y + 1):
                        cell = a, j, b
                        if not self.get(cell, "").startswith("@"):
                            continue
                        if occupied.setdefault(cell, number) != number:
                            raise ValueError(("柜面重叠", cell, row["name"]))
            if occupied.get((x, h, z)) != number:
                raise ValueError((self.r, row["name"], "交易原址缺少柜面或货品", row["counter"]))
        return occupied
