"""手凿矿道：断面带起伏，木棚随岩性疏密，采场沿矿脉开。

沿巷道用 (i, a) 定位，i 为离井口的进尺，a 为横向，正向为 +z 或 +x；脚面在 y，巷内不铺轨。
这里把周围当成整块岩石来凿。标成岩面、底板的格子到世界里再按实际岩层决定。
"""

from __future__ import annotations

import math

from .cavern import AIR, BEAM, DARK, FENCE, HUNG, LAMP, PLANK, POST, MineWorks, rr

CAP = "stripped_spruce_log[axis={}]"
SLAB = "spruce_slab[type=top,waterlogged=false]"
CARDINAL = ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))

SKIN, FLOOR = "skin", "floor"


def grain(x, y, z, s=0):
    v = (x * 374761393 + y * 668265263 + z * 2147483647 + s * 1274126177) & 0xFFFFFFFF
    v = ((v ^ (v >> 13)) * 1274126177) & 0xFFFFFFFF
    v = ((v ^ (v >> 15)) * 2246822519) & 0xFFFFFFFF
    return (v ^ (v >> 16)) / 0x100000000


def noise(x, y, z, scale, s=0):
    """平滑噪声，0 到 1。"""
    x, y, z = x / scale, y / scale, z / scale
    i, j, k = math.floor(x), math.floor(y), math.floor(z)
    u, v, w = (t * t * (3 - 2 * t) for t in (x - i, y - j, z - k))
    out = 0
    for a in (0, 1):
        for b in (0, 1):
            for c in (0, 1):
                out += (grain(i + a, j + b, k + c, s) * (u if a else 1 - u)
                        * (v if b else 1 - v) * (w if c else 1 - w))
    return out


class Line:
    """一条巷道的走向和逐格侧移。"""

    def __init__(self, x, z, dx, dz, y):
        self.origin, self.step, self.y = (x, z), (dx, dz), y
        self.side = abs(dz), abs(dx)
        self.off = [0]
        self.cross, self.along = ("z", "x") if dx else ("x", "z")
        self.ahead = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}[dx, dz]

    def at(self, i, a):
        return (self.origin[0] + self.step[0] * i + self.side[0] * a,
                self.origin[1] + self.step[1] * i + self.side[1] * a)

    def back(self, x, z):
        x, z = x - self.origin[0], z - self.origin[1]
        return x * self.step[0] + z * self.step[1], x * self.side[0] + z * self.side[1]

    def shift(self, i):
        return self.off[max(0, min(len(self.off) - 1, i))]

    def bracket(self, side):
        ends = ("north", "south") if self.step[0] else ("west", "east")
        return "bracket_" + ends[side > 0]


class Workings(MineWorks):
    """同一座井的横向矿道。ore 为矿脉露头密度，1 表示按各矿脉自身的密度。"""

    def __init__(self, ore=1.0):
        super().__init__()
        self.ore = ore
        self.dug, self.modes, self.veins, self.themes, self.spots = set(), {}, [], {}, {}

    def put(self, x, y, z, b, mode=None):
        self.blocks[x, y, z] = b
        self.modes.pop((x, y, z), None)
        if mode:
            self.modes[x, y, z] = mode

    def open(self, x, y, z):
        return self.blocks.get((x, y, z)) == AIR

    def solid(self, x, y, z):
        b = self.blocks.get((x, y, z))
        return b is None or not (b in (AIR, FENCE, HUNG, LAMP, "water", "chain")
                                 or "slab" in b or b.startswith(("step_", "bracket_", "pointed")))

    # ---- 开挖 ----
    def dig(self, x, y, z):
        if (x, y, z) not in self.blocks:
            self.put(x, y, z, AIR)
            self.dug.add((x, y, z))

    def adit(self, x, z, dx, dz, length, y, half=2, height=4, wander=1.7, seed=1, straight=(), tail=True, rough=.8):
        """开一条手凿巷道。straight 内的进尺保持取直，方便架密棚。"""
        line = Line(x, z, dx, dz, y)
        for i in range(1, length):
            ease = min(1, max(0, i - 2) / 4, max(0, length - 2 - i) / 4 if tail else 1)
            goal = round(wander * 2 * (noise(i, 0, 0, 6.5, seed) - .5) * ease)
            last = line.off[-1]
            if any(lo < i <= hi for lo, hi in straight):
                goal = last
            line.off.append(max(last - 1, min(last + 1, goal)))
        for i in range(length):
            wide = half + (noise(i, 9, 0, 4, seed) - .45) * 1.1
            for a in rr(-math.ceil(half) - 2, math.ceil(half) + 2):
                for dy in range(height + 2):
                    p, q = abs(a) / (wide + .6), dy / (height - .2)
                    limit = 1 + (noise(i, dy * 1.2, a, 2.3, seed + 5) - .5) * rough
                    if p ** 2.6 + q ** 3.2 < limit or abs(a) <= 1 and dy <= 2:
                        u, v = line.at(i, a + line.off[i])
                        self.dig(u, y + dy, v)
        return line

    def clear(self, line, i, a, lo, hi):
        x, z = line.at(i, a)
        for dy in rr(lo, hi):
            self.dig(x, line.y + dy, z)

    # ---- 支护 ----
    def set(self, line, i, kind="full", lamp=None, half=2, height=4):
        """一架木棚。left、right 只立一根柱，另一头的梁嵌进岩壁。"""
        y, o = line.y, line.shift(i)
        legs = {"full": (-1, 1), "left": (-1,), "right": (1,)}[kind]
        for a in rr(-half, half):
            if abs(a) < half or (1 if a > 0 else -1) in legs:
                self.clear(line, i, o + a, 0, height - 1)
        for s in legs:
            x, z = line.at(i, o + s * half)
            self.post(x, z, y, y + height - 1)
            if height > 3:
                x, z = line.at(i, o + s * (half - 1))
                self.put(x, y + height - 1, z, line.bracket(s))
        for a in rr(-half - 1, half + 1):
            x, z = line.at(i, o + a)
            self.put(x, y + height, z, CAP.format(line.cross))
        if lamp is not None:
            x, z = line.at(i, o + lamp)
            self.lamp(x, y + 2, z, y + height)

    def lagging(self, line, first, last, seed, half=2, height=4, roof=.86, wall=.62):
        """两架棚之间背上顶板和帮板，缺板处露出土石。"""
        y = line.y
        for i in rr(first, last):
            o = line.shift(i)
            for a in rr(-half, half):
                self.clear(line, i, o + a, 0, height - 1)
                x, z = line.at(i, o + a)
                if grain(i, a, 1, seed) < roof:
                    self.put(x, y + height, z, SLAB)
                else:
                    self.dig(x, y + height, z)
            for s in (-1, 1):
                x, z = line.at(i, o + s * (half + 1))
                for dy in range(height):
                    if self.blocks.get((x, y + dy, z), AIR) == AIR and noise(i, dy * 9, s * 9, 2.4, seed) < wall:
                        self.put(x, y + dy, z, DARK if dy % 2 else CAP.format(line.along))

    # ---- 地面 ----
    def path(self, line, first, last, kind, side=0, seed=4):
        """踩出来的路：dirt 土路，gravel 碎石路，board 木板道。"""
        y = line.y - 1
        for i in rr(first, last):
            o = line.shift(i)
            for a in rr(-4, 4):
                x, z = line.at(i, o + a)
                if not self.open(x, y + 1, z) or (x, y, z) in self.blocks:
                    continue
                n = noise(x, y + 1, z, 2.2, seed)
                near = abs(a - side) <= (1 if grain(i, a, 2, seed) < .85 else 0)
                b = None
                if near and kind == "dirt":
                    b = "coarse_dirt" if n < .55 else "packed_mud" if n < .8 else "gravel"
                elif near and kind == "gravel":
                    b = "gravel" if n < .42 else "cobblestone" if n < .68 else "coarse_dirt" if n > .8 else None
                elif kind == "board" and a - side in (0, 1) and grain(i // 2, a, 5, seed) < .9:
                    b = DARK
                elif n > .72:
                    b = "cobblestone"
                elif n < .2:
                    b = "gravel"
                if b:
                    self.put(x, y, z, b, FLOOR)

    def ditch(self, line, first, last, side):
        """靠帮一条排水沟，两头留石坎。"""
        y = line.y
        for i in rr(first, last):
            for o in {line.shift(i), line.shift(i - 1) if i > first else line.shift(i)}:
                x, z = line.at(i, o + side * 2)
                self.dig(x, y, z)
                self.dig(x, y + 1, z)
                if self.open(x, y, z) and self.solid(x, y - 2, z):
                    self.put(x, y - 1, z, "water")

    def rubble(self, line, first, last, rate=.16, seed=6):
        """巷道两脚的碎石堆：中间一块，前后带半砖。"""
        y = line.y
        for i in rr(first, last):
            for s in (-1, 1):
                if grain(i, s, 3, seed) > rate:
                    continue
                for k in (0, -1, 1, 2):
                    if k and grain(i, s, 9 + k, seed) > .6 or not first <= i + k <= last:
                        continue
                    for a in (4, 3, 2):
                        x, z = line.at(i + k, line.shift(i + k) + s * a)
                        if not self.open(x, y, z):
                            continue
                        if self.solid(x, y - 1, z):
                            whole = k == 0 and grain(i, s, 4, seed) < .45
                            self.put(x, y, z, "cobblestone" if whole else
                                     "cobblestone_slab[type=bottom,waterlogged=false]")
                        break

    def niche(self, line, i, side):
        """帮壁上凿出的灯龛。"""
        y = line.y + 1
        for a in (2, 3, 4, 5):
            x, z = line.at(i, line.shift(i) + side * a)
            if self.open(x, y, z):
                continue
            if (x, y, z) not in self.blocks and self.solid(x, y - 1, z) and self.solid(x, y + 1, z):
                self.put(x, y, z, LAMP)
            return

    # ---- 支洞、端头、采场 ----
    def vein(self, line, first, last, ores, where, dense=.72, high=9):
        self.veins.append((line, first, last, ores, where, dense, high))

    def side_cut(self, line, i, side, length, ores, seed):
        """顺着矿脉追出去的窄支洞：宽 3 高 3，尽头不点灯。"""
        x, z = line.at(i, line.shift(i) + side * 2)
        cut = self.adit(x, z, line.side[0] * side, line.side[1] * side, length + 1, line.y, half=1.25, height=3,
                        wander=2.6, seed=seed, straight=((0, 1),), tail=False, rough=1.5)
        self.set(cut, 1, height=3)
        self.set(cut, 1 + length // 2, "left" if seed % 2 else "right", lamp=0, height=3)
        self.path(cut, 0, length, "gravel", seed=seed)
        self.rubble(cut, 3, length, .22, seed)
        self.vein(cut, 2, length + 2, ores,
                  lambda i, a, dy, q: abs(dy - 1.3 - (i - length * .6) * .2 - (q - .5) * 3) < .62 + .5 * i / length,
                  dense=.66)

    def face(self, line, n, ores, seed, half=3):
        """巷尾开采面：扩开一圈，最里面留半人高的石台。"""
        y, o = line.y, line.shift(n)
        for i in rr(n, n + 3):
            for a in rr(-half - 1, half + 1):
                for dy in range(6):
                    p, q = abs(a) / (half + .5), dy / 4.4
                    if (p ** 2.4 + q ** 2.6 < 1.05 + (noise(i, dy, a, 2, seed) - .5) * .7
                            and not (dy == 0 and i == n + 3)):
                        self.clear(line, i, o + a, dy, dy)
        self.path(line, n, n + 3, "gravel", seed=seed)
        self.vein(line, n - 1, n + 6, ores,
                  lambda i, a, dy, q: abs(dy - 2 - a * .5 - (q - .5) * 2.4) < 1.15)
        x, z = line.at(n + 1, o - 3)
        self.bollard(x, y, z)
        for i in (n + 1, n + 2):
            x, z = line.at(i, o + 3)
            if self.open(x, y, z):
                self.put(x, y, z, "barrel")

    def coal_room(self, line, n, length, half, seed):
        """煤层采空区：低矮宽敞，留 2×2 岩柱撑顶。"""
        y, o = line.y, line.shift(n)
        corners = [(n + 3 + 4 * k, (2 - half, 2, 3 - half)[k % 3]) for k in range((length - 2) // 4)]
        pillars = {(i + u, a + v) for i, a in corners for u in (0, 1) for v in (0, 1)}
        end = n + length - 1
        for i in rr(n, end):
            edge = half + .3 - (1.6 if i in (n, end) else 0)
            for a in rr(-half - 1, half + 1):
                if (i, a) in pillars:
                    continue
                for dy in range(4):
                    if (abs(a) <= edge + (noise(i, dy, a, 2.2, seed) - .5) * 2.2
                            and dy < 2.75 + (noise(i, 0, a, 3, seed + 1) - .5) * 1.6):
                        self.clear(line, i, o + a, dy, dy)
        self.path(line, n, end, "dirt", seed=seed)
        for i in range(n + 1, end, 4):
            for a in (1 - half, -2, 2, half - 1):
                x, z = line.at(i, o + a)
                if not self.open(x, y, z) or i == n + 1 and abs(a) == 2:
                    continue
                top = next(k for k in range(1, 6) if not self.open(x, y + k, z))
                self.post(x, z, y, y + top - 1)
                for b in (-1, 0, 1):
                    u, v = line.at(i, o + a + b)
                    self.put(u, y + top, v, CAP.format(line.cross))
        self.vein(line, n - 2, end + 2, ["coal"],
                  lambda i, a, dy, q: dy == 1 and q > .3 or dy in (0, 2) and q > .76)
        for i, a in ((n + 2, 2 - half), (n + length // 2, half - 1), (end - 1, 3 - half), (end - 2, 2)):
            x, z = line.at(i, o + a)
            if self.open(x, y, z):
                self.bollard(x, y, z)
        for i in (n + 3, n + 4):
            x, z = line.at(i, o + half - 1)
            if self.open(x, y, z):
                self.put(x, y, z, "barrel")

    def stope(self, line, n, length, side, ores, high, seed):
        """沿斜矿脉挖高的采场，上部架一层木台，踏步上去。b 为朝矿脉一侧的横距。"""
        y, o = line.y, line.shift(n)

        def at(i, b):
            return line.at(i, o + side * b)

        for i in rr(n, n + length - 1):
            crown = max(6.2, high - .5 - 14 * abs((i - n + .5) / length - .55) ** 1.6)
            for b in rr(-4, 8):
                for dy in range(high + 1):
                    q = (noise(i, dy, b, 2.6, seed) - .5) * 1.7
                    if -2.4 + .42 * dy + q <= b <= 5.7 + .12 * dy + q and dy <= crown + q:
                        x, z = at(i, b)
                        self.dig(x, y + dy, z)
        start, end = n + 1, n + length - 2
        for k in range(4):
            for b in (4, 5):
                x, z = at(start + k, b)
                self.put(x, y + k, z, "step_" + line.ahead)
                for j in range(k):
                    self.put(x, y + j, z, DARK if j == k - 1 else AIR)
                for j in rr(k + 1, k + 3):
                    self.dig(x, y + j, z)
        for i in rr(start + 4, end):
            for b in rr(3, 7):
                x, z = at(i, b)
                if b > 5 and not self.open(x, y + 4, z) and not self.open(x, y + 3, z):
                    continue
                self.put(x, y + 3, z, CAP.format(line.along) if b == 3 else PLANK)
                for j in (4, 5, 6):
                    self.dig(x, y + j, z)
            x, z = at(i, 3)
            self.put(x, y + 4, z, FENCE)
        for b in (4, 5, 6, 7):
            x, z = at(end, b)
            if self.open(x, y + 4, z):
                self.put(x, y + 4, z, FENCE)
        for i in range(start + 4, end + 1, 4):
            x, z = at(i, 3)
            self.post(x, z, y, y + 3)
            if i == start + 4:
                self.bollard(x, y + 4, z)
            for b in rr(-3, 2):
                u, v = at(i, b)
                if self.open(u, y + 3, v) or b == -3:
                    self.put(u, y + 3, v, CAP.format(line.cross))
            u, v = at(i, 0)
            self.put(u, y + 2, v, HUNG)
        x, z = at(start + 5, 4)
        self.spots["bench"] = [x, y + 4, z]
        for i in range(n + 3, n + length - 2, 4):
            row = [b for b in rr(-1, 8) if self.open(*self.up(at(i, b), y + 7))]
            if len(row) < 3:
                continue
            for b in rr(row[0] - 1, row[-1] + 1):
                x, z = at(i, b)
                self.put(x, y + 7, z, CAP.format(line.cross))
            x, z = at(i, 4)
            if self.open(x, y + 6, z) and i < start + 9:
                self.put(x, y + 6, z, HUNG)
        for i in (end - 1, end - 2):
            x, z = at(i, 5)
            self.put(x, y + 4, z, "barrel")
        self.path(line, n, n + length - 1, "gravel", seed=seed)
        self.vein(line, n - 1, n + length, ores,
                  lambda i, a, dy, q: abs(dy - .6 - (i - n) * .62 - (q - .5) * 2.6) < 1.35 and side * (a - o) > 1
                  or abs(dy - 4.5 + (i - n) * .3 - (q - .5) * 2) < .8 and side * (a - o) < 1, high=high + 2)

    @staticmethod
    def up(column, y):
        return column[0], y, column[1]

    def collapse(self, line, n, seed):
        """塌方堵住的巷尾：断棚、碎石坡，扒开还能接着挖。"""
        y = line.y
        for i in rr(n - 6, n - 1):
            for a in rr(-4, 4):
                x, z = line.at(i, line.shift(i) + a)
                k = (i - n + 7) / 6 * 4.6 - abs(a) * .25 + (noise(i, 0, a, 2, seed) - .5) * 1.6
                for dy in range(int(k + .5)):
                    if self.open(x, y + dy, z):
                        q = grain(x, y + dy, z, seed)
                        self.put(x, y + dy, z, "cobblestone" if q < .5 else "gravel" if q < .72 else "tuff" if q < .9 else "coarse_dirt")
                top = y + int(k + .5)
                if 0 < k and k % 1 < .5 and self.open(x, top, z) and self.solid(x, top - 1, z):
                    self.put(x, top, z, "cobblestone_slab[type=bottom,waterlogged=false]")
        for i, a, height in ((n - 6, -2, 3), (n - 5, 2, 2)):
            x, z = line.at(i, line.shift(i) + a)
            self.post(x, z, y, y + height - 1)
        # 掉下来的梁压在碎石上。
        row = [line.at(n - 4, line.shift(n - 4) + a) for a in (-2, -1, 0, 1)]
        dy = max(next((k for k in range(5) if self.open(x, y + k, z)), 0) for x, z in row)
        for x, z in row:
            if self.open(x, y + dy, z) or "slab" in self.get(x, y + dy, z):
                self.put(x, y + dy, z, CAP.format(line.cross))

    def drip(self, line, first, last, seed, rate=.35):
        """顶板垂下的滴水石锥，避开中间走道。"""
        for i in rr(first, last):
            for a in (-2, 2, -3, 3):
                if grain(i, a, 8, seed) > rate:
                    continue
                x, z = line.at(i, line.shift(i) + a)
                y = line.y + 2
                while self.open(x, y, z) and y < line.y + 9:
                    y += 1
                if y < line.y + 4 or (x, y, z) in self.blocks or not self.open(x, y - 1, z):
                    continue
                self.put(x, y, z, "dripstone_block")
                self.put(x, y - 1, z,
                         "pointed_dripstone[thickness=tip,vertical_direction=down,waterlogged=false]")

    # ---- 岩壁 ----
    @staticmethod
    def stone(x, y, z, theme):
        a, b, c = noise(x, y * 1.5, z, 4.2, 21), noise(x, y * 1.6, z, 3.1, 22), noise(x, y, z, 2.3, 23)
        if theme == "loose":
            return ("coarse_dirt" if a > .74 else "dirt" if b > .76 else "andesite" if b < .28
                    else "cobblestone" if c > .78 else None)
        if theme == "hard":
            return "andesite" if a > .62 else "tuff" if b > .68 else "cobblestone" if c > .82 else None
        if theme == "wet":
            return ("tuff" if a > .62 else "mossy_cobblestone" if b > .72 else "andesite" if b < .25
                    else "dripstone_block" if c > .8 else None)
        return "tuff" if a > .66 else "cobblestone" if b > .62 else None

    def dress(self):
        """给凿出的岩壁配岩性和矿脉。"""
        walls = set()
        for x, y, z in self.dug:
            if (x, y, z) in self.blocks:
                walls |= {(x + u, y + v, z + w) for u, v, w in CARDINAL}
        for x, y, z in sorted(walls - self.blocks.keys()):
            level = min(self.themes, key=lambda n: abs(y - n - 2))
            ore = None
            for line, first, last, ores, where, dense, high in self.veins if y >= level else ():
                i, a = line.back(x, z)
                if line.y != level or not first <= i <= last or abs(a) > 9 or y - level > high:
                    continue
                if where(i, a, y - level, noise(x, y, z, 2.6, 31)) and grain(x, y, z, 32) < dense * self.ore:
                    n = int(noise(x, y, z, 3.4, 33) * 1.6 * len(ores) - .3 * len(ores)) % len(ores)
                    ore = ores[n] + "_ore"
                    break
            b = ore or self.stone(x, y, z, self.themes[level])
            if b:
                self.put(x, y, z, b, SKIN)
