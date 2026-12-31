"""九尾双权重文件的独立回读检查。不依赖生成器或 NumPy。"""
import gzip
import io
import math
import struct
from pathlib import Path


def read_skin(path: Path) -> tuple[int, int, int]:
    with gzip.open(path, "rb") as source:
        header, vertices, triangles, bones = struct.unpack(">4sIIH", source.read(14))
        if header != b"YXF1" or not (0 < vertices < 65536 and 0 < triangles <= 200000 and 0 < bones <= 512):
            raise ValueError("非法曲面头")
        for v in struct.iter_unpack("<11f", source.read(vertices * 44)):
            if not all(math.isfinite(x) for x in v) or not (0 <= v[3] <= 1 and -1 <= v[4] <= 2):
                raise ValueError("顶点或纹理坐标超出图集")
            if not all(0 <= x < bones and x.is_integer() for x in v[8:10]) or not 0 <= v[10] <= 1:
                raise ValueError("骨骼索引或蒙皮权重无效")
        indices = source.read(triangles * 6)
        if len(indices) != triangles * 6 or any(i >= vertices for (i,) in struct.iter_unpack("<H", indices)):
            raise ValueError("三角面索引越界")
        materials = source.read(triangles)
        if len(materials) != triangles or set(materials) != set(range(7)) or source.read(1):
            raise ValueError("面材质与七层图集不一致")
    return vertices, triangles, bones


def read_motion(path: Path, bones: int) -> dict[str, float]:
    buf = io.BytesIO(gzip.decompress(path.read_bytes()))

    def number(fmt):
        return struct.unpack(fmt, buf.read(struct.calcsize(fmt)))

    def utf():
        return buf.read(number(">H")[0]).decode("ascii")

    header, count, sockets = number(">4sHH")
    if header != b"YXA1" or count != bones:
        raise ValueError("运动文件与蒙皮骨架不一致")
    names = set()
    for _ in range(sockets):
        name = utf()
        bone, *point = number(">Hfff")
        if name in names or bone >= bones or not all(math.isfinite(x) for x in point):
            raise ValueError(f"挂点无效：{name}")
        names.add(name)
    required = {"chest", "hip", "mouth", "brow", "eye0", "eye1", "near", "far"}
    required.update(f"tail_{i}_{j}" for i in range(9) for j in range(17))
    if names != required:
        raise ValueError(f"挂点不一致：{sorted(required ^ names)}")
    carry = number(">H")[0]
    if carry < 2 or not all(math.isfinite(x) for x in number(f">{3 * carry}f")):
        raise ValueError("缺少抓取路径")
    clips = {}
    for _ in range(number(">H")[0]):
        name = utf()
        seconds, frames, size = number(">fHI")
        if not 0 < seconds < 60 or not 2 <= frames <= 2000 or name in clips:
            raise ValueError(f"无效动作：{name}")
        if size != 12 * bones * (8 + frames * 2) or len(buf.read(size)) != size:
            raise ValueError(f"动作矩阵长度无效：{name}")
        if name == "snare" and frames != carry:
            raise ValueError("目标轨迹与缠绕动作长度不同")
        clips[name] = seconds
    if buf.read(1):
        raise ValueError("动作文件尾部多余字节")
    return clips
