"""比试院各座门楼、看棚和观礼台的屋面。局部原点是比试台中心，+v 朝院门。"""
from __future__ import annotations

from functools import cache
import json
from pathlib import Path

from tools.architecture_kit import Frame, Piece
from tools.architecture_kit.pitched import BROAD, GALLERY, HALL, HIGH, NARROW, PORCH, pitched

SOURCE = Path(__file__).resolve().parents[2] / "blueprints/sects/court_roofs.json"
PITCHES = dict(porch=PORCH, narrow=NARROW, hall=HALL, gallery=GALLERY, broad=BROAD, high=HIGH)
FRONTS = ((0, 1), (-1, 0), (0, -1), (1, 0))


@cache
def plans():
    return json.loads(SOURCE.read_bytes())


class Canopies:
    def __init__(self, spec):
        name = spec["id"].split(":")[1]
        plan = plans()[name]
        court = spec["arena"]
        x, y, z = court["center"]
        dx, dz = court["direction"]
        rotation = FRONTS.index((-dx, -dz))
        rx, rz = court["extent"]
        self.name = name
        self.work = {}
        self.tiles = {}

        def at(u, h, v):
            a, c = x - dz*u - dx*v, z + dx*u - dz*v
            if abs(a-x) > rx or abs(c-z) > rz or not 3 <= h <= spec["max_y"] - y:
                raise ValueError((name, "院顶越过施工范围", u, h, v))
            return a, y + h, c

        for left, bottom, back, right, top, front in plan["zones"]:
            if not (left <= right and back <= front and 3 <= bottom <= top and y+top <= spec["max_y"]):
                raise ValueError((name, "院顶施工范围错误", left, bottom, back, right, top, front))
            for u in range(left, right+1):
                for v in range(back, front+1):
                    a, _, c = at(u, bottom, v)
                    self.work.setdefault((c, a), set()).update(range(y+bottom, y+top+1))
        frame = Frame()
        if "ties" in plan:
            # 灯纸、铜框沿用各宗原件。挑梁底面接灯，其侧面咬住旧柱头。
            posts, level, bays = plan["ties"]
            for u in posts:
                for v in bays:
                    a, b, c = at(u, level, v)
                    self.work.setdefault((c, a), set()).add(b)
                    frame.put(u, level, v, "pine", "deck")
        for u, h, v, half, pitch, turn, *decor in plan["roofs"]:
            if len(decor) > 2 or half < 1 or turn not in range(4):
                raise ValueError((name, "屋脊尺寸或方向错误", u, h, v))
            ends = decor[0] if decor else None
            upper = None
            if len(decor) == 2:
                span, section, cap = decor[1]
                upper = span, PITCHES[section], cap
            pitched(frame, (u, h, v), half, PITCHES[pitch], turn, plan["tile"], ends=ends, top=upper)
        for local, piece in frame.pieces.items():
            a, b, c = at(*local)
            if b not in self.work.get((c, a), ()):
                raise ValueError((name, "屋盖超出指定开间", local, piece))
            self.tiles[a, b, c] = Piece(piece.material, piece.cut, (piece.turn + rotation) % 4).state()

    def install(self, columns, materials, material, air):
        # 只在图纸标明的开间、标高内重新架顶。山体、柜台和台阶均不能作为屋面拆下。
        for column, levels in self.work.items():
            data = columns[column]
            for y in levels:
                if y not in data:
                    continue
                item = materials[data[y]]
                state = item["state"]
                if state == air:
                    continue
                if item["landform"] or not (state.startswith("yuanxian:sect_detail_") or
                                            state in ("detail:lacquer", "minecraft:dark_oak_planks",
                                                      "minecraft:spruce_planks", "minecraft:stripped_mangrove_wood",
                                                      "minecraft:dark_oak_wood", "minecraft:stripped_spruce_wood")):
                    raise ValueError((self.name, "院顶与原有设施相交", column, y, state))
                data[y] = material(air)
        for (x, y, z), state in self.tiles.items():
            columns[z, x][y] = material(state)
