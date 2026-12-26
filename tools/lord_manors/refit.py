"""把各府的手工施工图与保留的原稿分开。原稿的分层标签只划定拆除范围，不决定用料与落点。"""
from __future__ import annotations

from hashlib import sha256
import json

from tools.architecture_kit import Frame, ring
from tools.architecture_kit.drawing import subtract_box
from .construction import bounds, box_at


class Refit(Frame):
    def __init__(self):
        super().__init__()
        self.rebuilt = set()
        self.solids = []
        self.bedded = set()
        self.bays = []
        self.title = None
        self.views = {}

    def rebuild(self, owner, *layers):
        """整段退下的旧稿。保留题匾、挂幡、屋面接缝和原生树木的承点。"""
        self.rebuilt.update((owner, layer) for layer in layers)

    def open_bay(self, owner, extent, *layers, materials=()):
        """给新墙或新廊留出一整段空间，边界以外的柱脚、额枋和上层沿用原稿。"""
        if any(extent[k] >= extent[k+3] for k in range(3)) or not layers:
            raise ValueError(("开间范围无效", owner, extent, layers))
        self.bays.append((owner, layers, tuple(materials), tuple(round(v*16) for v in extent)))

    def floor(self, owner, left, back, right, front, level, material):
        """用现成整格面材铺到脚底标高，端点为半开区间。"""
        self.solid(owner, (left, level-1, back, right, level, front), material, "floor")

    def solid(self, owner, extent, material, layer="body"):
        if any(type(v) is not int for v in extent) or any(extent[k] >= extent[k+3] for k in range(3)):
            raise ValueError(("府内整格材料范围无效", owner, extent))
        self.bearing(owner, extent, material, layer)

    def bearing(self, owner, extent, material, layer="structure"):
        """原稿的檐底和层板有半格、十六分格标高；交接处用连续的承板收住。"""
        if any(v*16 != round(v*16) for v in extent) or any(extent[k] >= extent[k+3] for k in range(3)):
            raise ValueError(("承板必须落在原稿的像素格上", owner, extent))
        self.solids.append(box_at([v*16 for v in extent], material, owner, layer))

    def doorstep(self, x, y, z, material, turn):
        """踏步下半格吃进原庭砖。仅允许整片被踏步包住的旧铺面。"""
        self.put(x, y, z, material, "stair", turn)
        self.bedded.add((x, y, z))

    def window_band(self, owner, walls, base, top, sill, windows, doors=(), lintel=None,
                    *, stone="chalk", lights=("jade_lancet", "jade_lancet"), retained=(), wall="wall"):
        """大片石墙用府内的整材围合，窗洞逐层嵌入窗槛和窗扇。"""
        if set(doors) & set(windows) or (doors and not base < lintel <= top) or not base <= sill <= top-len(lights):
            raise ValueError(("窗洞、门和楼层高度不吻合", owner, base, walls))
        for x, z, turn, _ in ring(*walls):
            if (x, z) in retained:
                continue
            bottom = base
            if (x, z) in doors:
                bottom = lintel
            elif (x, z) in windows:
                if base < sill:
                    self.solid(owner, (x, base, z, x+1, sill, z+1), wall)
                for j, light in enumerate(lights):
                    self.put(x, sill+j, z, stone, light, turn)
                bottom = sill+len(lights)
            if bottom < top:
                self.solid(owner, (x, bottom, z, x+1, top, z+1), wall)

    def seven_bays(self, y, z, wall, wood, archive_door):
        """七开间正殿。藏档廊沿东山墙架设，两道大梁和两根纵枋承托重檐间的腰窗。"""
        # 玉础向门外展宽，正门前的四列踏面从台阶到门槛都要留出来。
        self.open_bay("main_hall", (-19, y, z-5, 19, y+1, z-2), "structure", materials=("jade",))
        for left in (-18.25, -13.25, -8.25, -3.25, 2, 7, 12, 17):
            self.bearing("main_hall", (left, y, z-4, left+1.25, y+0.75, z-2.75), "jade")
        self.open_bay("main_hall", (-19, y+3, z-1, 19, y+12, z+25), "body", "detail", "structure")
        self.rebuild("archive", "floor", "structure")
        self.open_bay("upper_gallery", (17, y+3, archive_door-1, 18, y+4, archive_door+3),
                      "floor", "structure")
        for x in range(12, 17):
            for d in range(z+4, z+23):
                self.put(x, y+3, d, wood, "deck", 1)

        # 连廊入门处的铺板穿过山墙，与两侧走道同高。
        landing = {(17, archive_door), (17, archive_door+1)}
        for x, d in landing:
            self.put(x, y, d, wall, "infill", 3)
            for level in (y+1, y+2):
                self.put(x, level, d, wall, "casement", 3)
            self.put(x, y+3, d, wood, "deck", 1)
        posts = {(x, end) for x in (-13, -8, -3, 2, 7, 12) for end in (z, z+23)}
        posts.update((x, z+step) for x in (-18, 17) for step in (5, 10, 15, 20))
        windows = {(x, end) for x in range(-17, 17) for end in (z, z+23)}
        windows.update((x, d) for x in (-18, 17) for d in range(z+1, z+23))
        self.room(-18, 17, z, z+23, y, 4, wall, clear=3, window="casement", shared=landing,
                  doors={(x, z) for x in (-2, -1, 0, 1)}, windows=windows, studs=posts)
        self.room(-18, 17, z, z+23, y+4, 4, wall, clear=3, window_rows=(2,),
                  doors=landing, studs=posts, windows=windows)

        # 下层屋瓦的底面在第十格下方一像素。四周的封檐木正好接到瓦底。
        for d in (z, z+23):
            self.bearing("main_hall", (-18, y+8, d, 18, y+9.9375, d+1), "frame")
        for x in (-18, 17):
            self.bearing("main_hall", (x, y+8, z+1, x+1, y+9.9375, z+23), "frame")
        for d in (z+3, z+20):
            self.solid("main_hall", (-17, y+8, d, 17, y+9, d+1), "frame", "structure")
        for x in (-12, 11):
            self.solid("main_hall", (x, y+8, z+4, x+1, y+9, z+20), "frame", "structure")
        # 两坡瓦口都向西偏半格。用两段长短不同的木槛接到腰窗下，保留瓦面的原坡度。
        self.bearing("main_hall", (-13.5, y+10, z+3, -12, y+10.75, z+21), "frame")
        self.bearing("main_hall", (12, y+10, z+3, 12.5, y+10.75, z+21), "frame")

    def gallery_floor(self, left, right, front, back, level):
        """后阁的两跑梯各宽三格，转台进深三格。留出整口梯井，东墙下补齐两格边廊。"""
        self.open_bay("residence", (left-1, level-1, front-1, right+1, level, back+1),
                      "body", "detail", "structure", "floor")
        for z in (front, back-1):
            self.floor("residence", left, z, right, z+1, level, "frame")
        for x in (left, right-1):
            self.floor("residence", x, front+1, x+1, back-1, level, "frame")
        self.floor("residence", left+1, front+1, right-8, back-1, level, "wood_floor")
        self.floor("residence", right-8, front+1, right-2, front+2, level, "wood_floor")
        self.floor("residence", right-8, front+12, right-2, back-1, level, "wood_floor")
        self.floor("residence", right-2, front+1, right-1, back-1, level, "wood_floor")

    def triple_gate(self, x, y, wall, side_doors=()):
        """中间四格，两边各三格。四角和柱脚保留原来的玉座与大柱。"""
        for left, right in ((x-10, x-6), (x-5, x+5), (x+6, x+10)):
            self.open_bay("gate", (left, y, 2, right, y+5, 4), "body", "detail")
        self.open_bay("gate", (x-10, y, 16, x+10, y+5, 18), "body", "detail")
        self.open_bay("gate", (x-12, y, 4, x+12, y+5, 16), "body", "detail")
        doors = {(x+i, z) for i in (-9, -8, -7, -2, -1, 0, 1, 6, 7, 8) for z in (3, 16)}
        windows = {(a, z) for a in (x-11, x+10) for z in (5, 6, 7, 12, 13, 14)}
        windows.update((x+i, z) for i in (-10, -4, 3, 9) for z in (3, 16))
        self.room(x-11, x+10, 3, 16, y, 5, wall, clear=3,
                  doors=doors | set(side_doors), windows=windows,
                  studs={(a, z) for a in (x-11, x+10) for z in (8, 11)}
                  | {(a, z) for a in (x-3, x+2) for z in (3, 16)},
                  shared={(x-11, 3), (x-11, 16), (x+10, 3), (x+10, 16), (x-6, 3), (x+5, 3)})

    def check_sites(self, raw, source):
        for pos in self.bedded:
            if any(b[4] > 8 for b in raw.get(pos, ())) or any(b[8] != "ground" for b in source.get(pos, ())):
                raise ValueError(("府前踏步压到庭砖以外的结构", pos))
            raw.pop(pos, None)
        clash = self.pieces.keys() & raw.keys()
        if clash:
            raise ValueError(("共用建材和保留的府稿重合", len(clash), sorted(clash)[:12]))

    def compose(self, scene, construction):
        original = scene["boxes"]
        layers = {(box[7], box[8]) for box in original}
        missing = self.rebuilt - layers
        if missing:
            raise ValueError(("府内改建范围已变化", scene["identity"]["city"], sorted(missing)))
        protected = {row["mount"] for row in construction["title_boards"]}
        for row in construction["hanging_panels"]:
            protected.update(row[key] for key in ("panel", "support", "peg"))
        boxes = []
        for i, b in enumerate(original):
            owner, layer = b[7:9]
            cuts = [q for name, layers, materials, q in self.bays
                    if name == owner and layer in layers and (not materials or b[6] in materials)]
            if (owner, layer) in self.rebuilt:
                parts = []
            elif cuts:
                parts = [bounds(b)]
                for q in cuts:
                    parts = [piece for part in parts for piece in subtract_box(part, q)]
                parts = [box_at(p, *b[6:9]) for p in parts]
            else:
                parts = [b]
            if i in protected and (len(parts) != 1 or bounds(parts[0]) != bounds(b)):
                raise ValueError(("手工图纸侵入匾额或挂幡", i))
            boxes.extend(parts)
        return dict(scene, boxes=boxes+self.solids)

    def manifest(self):
        rows = [[*p, obj.state()] for p, obj in sorted(self.pieces.items())]
        source = json.dumps([sorted(self.rebuilt), self.bays, self.solids, rows], separators=(",", ":")).encode()
        return {"cells": len(rows), "sha256": sha256(source).hexdigest()}


def project(city):
    from . import beiyuan, donghai, donghuang, lingyue, moyu, nanjiang, ximo
    plan = Refit()
    drawings = {"beiyuan": beiyuan, "donghai": donghai, "donghuang": donghuang,
                "lingyue": lingyue, "moyu": moyu, "nanjiang": nanjiang, "ximo": ximo}
    drawings[city].draw(plan)
    return plan
