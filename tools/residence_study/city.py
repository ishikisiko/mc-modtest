"""在整座州城里替换宅地。城市只导出一份，两个版本的宅地共用同一坐标系。"""

import numpy as np

from tools.buildgen.nbtread import state_string
from tools.province_capitals.web_review.export import export_city
from tools.province_capitals.gate_study.fittings import Fittings, SIDES
from tools.wilderness_landmarks.preview import ORDER

from .models import Models


class CityFittings(Fittings):
    """保留州城查看器的切片、地标、街铺及普通方块管线，补上营造目录里的构件。"""

    def __init__(self, resources, plot):
        super().__init__(resources.vanilla, {}, resources)
        self.kit = Models(resources)
        self.parcel = plot.parcel
        self.components = {}

    def detailed_states(self, palette):
        result = {}
        ordinary = {}
        for index, block in enumerate(palette):
            kind = block["Name"]
            if kind not in self.kit.banks and not kind.endswith("_bed"):
                ordinary[index] = block
                continue
            state = state_string(block)
            if state not in self.components:
                self.components[state] = self.kit.register(state, lambda side: "")
            result[index] = state
        indices = list(ordinary)
        for i, state in super().detailed_states(ordinary.values()).items():
            result[indices[i]] = state
        return result

    def faces(self, index):
        # 住宅查看器的顺序是下上北南西东；州城查看器用西东下上北南。
        faces = self.kit.palette[index][0]
        if not faces:
            return []
        points = np.array([face[0] for face in faces])
        normals = np.cross(points[:, 1] - points[:, 0], points[:, 2] - points[:, 0])
        normals /= np.maximum(np.linalg.norm(normals, axis=1, keepdims=True), 1e-8)
        lights = .79 + normals @ [.08, .20, .06]
        out = []
        for pos, light, (_, uv, key, side, clear) in zip(points, lights, faces):
            cull = SIDES.index(ORDER[side]) if side >= 0 and not clear else len(SIDES)
            ref = str(key)
            self.assets.textures[ref] = self.kit.textures[key]
            out.append((pos, uv, light, (ref, False), cull))
        return out

    def export(self, volume, origin, out, slug):
        left, top, right, back = self.parcel["bounds"]
        bottom = self.parcel["floor_y"] - 2
        # 只去掉地块自身的表层与建筑；原街口、路肩及地下山体始终使用分包里的方块。
        volume[left:right, bottom:, top:back] = 0
        self.cells = {pos: state for pos, state in self.cells.items()
                      if not (left <= pos[0] < right and top <= pos[2] < back and pos[1] >= bottom)}
        self.kit.trim_sign_sheet()
        for state, index in self.components.items():
            self.models[state] = self.faces(index)
        return super().export(volume, origin, out, slug)

    def ward(self, blocks, out, slug):
        left, top, right, back = self.parcel["bounds"]
        width, depth = right-left, back-top
        height = max(y for x, y, z in blocks) + 3
        self.cells = {(x, y, z): i for x, y, z, i in self.kit.placements(blocks)}
        if any(not (0 <= x < width and 0 <= z < depth and y >= -2) for x, y, z in self.cells):
            raise ValueError(("整城合成时宅地越界", slug))
        self.kit.trim_sign_sheet()
        self.models = {i: self.faces(i) for i in set(self.cells.values())}
        return super().export(np.zeros((width, height, depth), np.uint8), (0, -2, 0), out, slug)


def whole_town(resources, plan, plot, draft, out):
    shapes = CityFittings(resources, plot)
    city = export_city(resources, resources.vanilla, plot.binding, out, tile_size=64, fittings=shapes)
    if not (city["street"] and city["landmarkCells"] and city["gates"] and city["fittings"]):
        raise ValueError(("整城预览缺少街市、地标、城门或构件", plan["id"]))
    left, top, right, back = shapes.parcel["bounds"]
    if [left, top] != list(plan["origin"]) or [right-left, back-top] != list(plan["size"]):
        raise ValueError(("宅地坐标与整城不符", plan["id"]))
    city.update(name=plan["city"], region=plan["name"], origin=[left, shapes.parcel["floor_y"], top],
                lot=plan["size"], reserve=plan["reserve"], reserveNote=draft.reserve_note,
                views=draft.views, idea=draft.idea)
    for side, blocks in (("after", draft.blocks), ("before", plot.original)):
        city[side] = shapes.ward(blocks, out, plan["id"]+"-"+side)
    return city
