"""生成奇观的网页三维预览：python3 -m tools.wonders.preview <输出目录>。

截图与缩略图由 capture.cjs 写入同一目录的 views/。
"""

import base64
import gzip
import json
import shutil
import sys
from pathlib import Path

from tools.dungeons.geometry import PALETTE
from . import heaven_stair as design

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
TEXTURES = ROOT / "src/main/resources/assets/yuanxian/textures/block/qianji"
LIGHTS = {"lamp": (6.5, 1.0), "core": (6.5, 1.1), "ember": (7, 1.1), "blue": (6, -1.0)}
G = design.G
# 远看时原色的水太艳，只在预览里压淡。
TINTS = {"stream": "a9cfcd", "foam": "e4f0ec", "water": "4d8f93", "pond": "2f676b"}


def views():
    def v(key, name, meta, note, eye, target, fov=48):
        return dict(key=key, name=name, meta=meta, note=note, eye=[eye[0], eye[1] + G, eye[2]], target=[target[0], target[1] + G, target[2]], fov=fov)

    return [
        v("all", "全景", "山脚到峰顶 190 格", "登云关以下是宽阶，过断桥后在主峰正面来回折返。五座战台由低到高排开。", (-352, 122, -340), (-84, 78, -148), 40),
        v("foot", "山脚仰望", "牌坊下", "第一座战台就在宽阶尽头，抬头能望见峰顶。", (0, 3.4, -232.5), (0, 56, -132), 58),
        v("side", "侧影", "", "山脊在断桥处断开，峰顶石阶继续伸向空中。", (-490, 100, -40), (0, 92, -36), 40),
        v("town", "登阶镇", "山脚", "镇子靠登阶人过活，有茶楼、客栈和路边摊。", (8, 25, -326), (-1, 6, -254), 50),
        v("gate", "牌坊", "山脚", "牌坊两边的架子上，放着登阶人留下的竹杖。", (2.5, 3, -254), (0, 11.5, -222), 58),
        v("steps", "登山宽阶", "山脚到碑亭　宽 21 格", "中间每级高一格、深两格，要一级一级跳上去。两边步道每半格一级，可以直接走。", (8.6, 4.6, -224.5), (-1.5, 11, -198), 62),
        v("stele", "碑亭", "第一座战台　离地 18 格", "碑亭和碑林退到两边，中间是一整块战坪。", (-33, 41, -205), (3, 18, -163), 56),
        v("rest", "歇脚廊", "只路过　离地 36 格", "长廊里有茶桌，对面是一眼山泉。", (25, 50, -130), (-6, 38, -102), 56),
        v("pass", "登云关", "第二座战台　离地 54 格", "关楼前铺开一片广场，过了守关人才进得了门洞。", (-29, 78, -83), (2, 55, -34), 58),
        v("heart", "问心台", "第三座战台　离地 72 格", "圆台往外扩了一圈，八根石柱围在台边，断了三根。", (-20, 99, -14), (2, 70, 30), 54),
        v("bridge", "断桥", "只路过　离地 88 格", "石桥中段早已塌了，两头用铁索和木板接上。右边崖上伸出来的石坪就是钟台。", (-37, 103, 56), (6, 90, 92), 58),
        v("bell", "钟台", "第四座战台　离地 114 格", "石坪从崖上伸出来，三面临空，钟亭退在后面靠山处。", (22, 142, 66), (52, 113, 108), 58),
        v("hang", "悬阁", "只路过　离地 140 格", "楼阁前半悬空，脚下落着一道泉水，后面岩壁上有三处坐关洞。", (-66, 149, 82), (-26, 143, 114), 50),
        v("thunder", "雷松台", "只路过　离地 166 格", "老松被雷劈过，只剩几枝还活着。", (44, 178, 102), (21, 171, 131), 54),
        v("top", "问天观", "第五座战台　离地 190 格", "观往后退到峰下，观前整片空出来。", (-34, 219, 118), (4, 190, 165), 56),
        v("end", "断阶", "峰顶以外", "石阶出了峰顶还往上修，走上十二级后断开，对面双阙之间有一座悬空石台。", (22, 206, 118), (50, 203, 151), 52),
    ]


def pack(data):
    return base64.b64encode(gzip.compress(data, 9, mtime=0)).decode()


def main(out):
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    g = design.build()
    names = [p and p[0] for p in PALETTE]
    lights = []
    for p in g.parts:
        key = names[p[0] & 255]
        if len(p) == 7 and key in LIGHTS and p[4] > 0.3:
            radius, power = LIGHTS[key]
            lights.append([p[1], p[2] + p[5] / 2, p[3], radius, power])
    textures = {}
    for tex in sorted({p[2] for p in PALETTE[1:]}):
        file = TEXTURES / f"{tex}.png"
        if file.exists():
            textures[tex] = "data:image/png;base64," + base64.b64encode(file.read_bytes()).decode()
    terraces = {t["n"]: t for t in design.TERRACES}
    data = dict(
        palette=[p and [p[0], TINTS.get(p[0], p[1]), *p[2:]] for p in PALETTE],
        textures=textures,
        scene=dict(
            origin=[g.x0, g.z0], size=[g.cells.shape[2], g.cells.shape[0], g.cells.shape[1]], ground=G,
            vox=pack(g.cells.astype("<u2").tobytes()),
            parts=pack(json.dumps(g.parts, separators=(",", ":")).encode()),
            lights=lights, route=g.route,
            marks=[dict(m, name=terraces[m["n"]]["name"], realm=terraces[m["n"]]["realm"]) for m in g.marks],
            views=views(),
        ),
    )
    (out / "scene.js").write_text("const DATA=" + json.dumps(data, ensure_ascii=False, separators=(",", ":")) + ";\n")
    shutil.copy(HERE / "viewer.html", out / "index.html")
    shutil.copy(HERE / "viewer.js", out / "viewer.js")
    for lib in ("three.min.js", "OrbitControls.js"):
        shutil.copy(ROOT / "tools/web" / lib, out / lib)
    print(out / "index.html", f"{(out / 'scene.js').stat().st_size / 1e6:.1f} MB", len(g.parts), "构件", len(lights), "灯")


if __name__ == "__main__":
    main(sys.argv[1])
