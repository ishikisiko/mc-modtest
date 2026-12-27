"""把原宅地周边的街景放回模型。街铺须按整城坐标寻找页内几何。"""

from collections import defaultdict
import gzip
from pathlib import Path
from tempfile import TemporaryDirectory

from tools.province_capitals.web_review.street import INSTANCE, LETTER, UNIT, export_street, record_cell
from tools.wilderness_landmarks.preview import FACES


def box_faces(row, origin, texture):
    """与单城查看器相同的面序、1/64 格顶点和跨格招牌采样位置。"""
    x, y, z, flags, *coords = row
    tile = flags & 511
    for side, name in enumerate(("west", "east", "down", "up", "north", "south")):
        if not flags & (1024 << side):
            continue
        points, uv = [], []
        for corner in FACES[name]:
            right, high, back = corner & 1, (corner >> 1) & 1, corner >> 2
            a, b, c = coords[3*right], coords[1+3*high], coords[2+3*back]
            points.append((x-origin[0]+a/UNIT, y-origin[1]+b/UNIT, z-origin[2]+c/UNIT))
            if flags & LETTER and side not in (2, 3):
                u = coords[6+(back if side < 2 else right)]/255
                v = coords[8+high]/255
            else:
                u = (c if side < 2 else a)/UNIT
                v = (c if side == 2 else UNIT-c if side == 3 else b)/UNIT
            if side in (1, 4):
                u = 1-u
            uv.append(((40*(tile % 16)+4+32*u)/640, (40*(tile//16)+4+32*(1-v))/640))
        yield points, uv, texture, -1, False


def surrounding_scene(models, plot):
    city = plot.city
    region = city["region_id"]
    parcel, = city["player_housing"]
    left, top, right, back = parcel["bounds"]
    floor = parcel["floor_y"]
    street = "yuanxian:capital_street_"+region
    ordinary, special, addresses = {}, {}, {}
    for (x, y, z), state in plot.surroundings.items():
        kind, _, attributes = state.rstrip("]").partition("[")
        if kind != street:
            ordinary[x, y, z] = state
            continue
        block = {"Name": kind, "Properties": dict(t.split("=") for t in attributes.split(","))}
        point = x+left, y+floor, z+top
        record_cell(addresses, block, *point)
        special[point] = state
    if not addresses:
        return models.scene(ordinary)[0]

    # 复用正式街区导出器的页长和掩码检查，只读本次入画的地址。
    with TemporaryDirectory() as directory:
        out = Path(directory)
        meta = export_street(models.res, city, addresses, out, crop_name=region)
        data = gzip.decompress((out/(region+".street.gz")).read_bytes())
    if meta["slantedQuads"] or len(data) != meta["boxes"]*INSTANCE.size:
        raise ValueError(("本次街景切片包含未处理的斜面", region))
    texture = models.texture("yuanxian:block/capital_street/"+region)
    # 同一页的静态面共用一次绘制。相对地块中心存顶点，保持在有符号短整数范围内。
    center = (left+right)//2, floor, (top+back)//2
    pages = defaultdict(list)
    for row in INSTANCE.iter_unpack(data):
        pages[special[row[:3]]].extend(box_faces(row, center, texture))
    extras = []
    for state, faces in sorted(pages.items()):
        index = len(models.palette)
        models.palette.append((faces, 0))
        models.states.append([state, "原有街铺", []])
        models.glow.append(0)
        extras.append((center[0]-left, 0, center[2]-top, index, 4))
    return models.scene(ordinary, extra=extras)[0]
