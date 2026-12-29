"""从发行包的建筑构件目录还原单栋住宅和整城预览共用的可见面。"""

from tools.lord_manors.surfaces import FACES, default_uv, turned_uv

SIGN_SHEET = "yuanxian:block/quarters/signs"


def sign_region(sheet, uv):
    """只把店招本身的像素放进预览图集，避免整张字表缩进一格。"""
    pixels = [(round(u*sheet.width), round(v*sheet.height)) for u, v in uv]
    xs, ys = zip(*pixels)
    left, top, right, bottom = min(xs), min(ys), max(xs), max(ys)
    name = f"{SIGN_SHEET}/{left}-{top}-{right}-{bottom}"
    local = [((x-left)/(right-left), (y-top)/(bottom-top)) for x, y in pixels]
    return name, (left, top, right, bottom), local


def component_elements(book, model_id):
    model = book["models"][model_id]
    for base, finish in zip(model[1::2], model[2::2]):
        index, mask = book["bases"][base]
        bounds = book["bounds"][index]
        tile, layer, _, *extra = book["finishes"][finish]
        clear = layer == "translucent"
        faces = {}
        for i, (side, axis, high, *_) in enumerate(FACES):
            if mask & (1 << i):
                *uv, rotation = extra or [0]
                if not uv:
                    uv = default_uv(bounds, side)
                    uv = turned_uv(uv) if rotation else uv
                face = {"texture": book["textures"][tile], "uv": uv, "rotation": rotation}
                if not clear and bounds[axis + 3*int(high)] == 16*int(high):
                    face["cullface"] = side
                faces[side] = face
        element = {"from": bounds[:3], "to": bounds[3:], "faces": faces}
        yield element, clear
