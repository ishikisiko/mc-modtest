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
        v("all", "全景", "山脚到峰顶 190 格", "登云关以下是宽阶，越往上越窄越陡，过断桥后在主峰正面来回折返。", (-340, 112, -300), (-84, 76, -134), 41),
        v("foot", "山脚仰望", "牌坊下", "视距开到 24 区块，站在牌坊下能一直看到峰顶外的断阶。", (0, 3.4, -172.5), (0, 62, -72), 58),
        v("side", "侧影", "", "山脊在断桥处断开，峰顶石阶继续伸向空中。", (-440, 100, -16), (0, 92, -12), 40),
        v("town", "登阶镇", "山脚", "镇子靠登阶人过活，有茶楼、客栈和路边摊。", (8, 25, -266), (-1, 6, -194), 50),
        v("gate", "牌坊", "山脚", "牌坊两边的架子上，放着登阶人留下的竹杖。", (2.5, 3, -194), (0, 11.5, -162), 58),
        v("steps", "登山宽阶", "山脚到碑亭　宽 21 格", "中间每级高一格、深两格，要一级一级跳上去。两边步道每半格一级，可以直接走。", (8.6, 4.6, -164.5), (-1.5, 11, -138), 62),
        v("stele", "碑亭", "第一台　离地 18 格　炼气", "右边碑亭记着历代登阶人的名字，左边是旧碑林。", (-25, 32, -147), (3, 21, -113), 56),
        v("rest", "歇脚廊", "第二台　离地 36 格　炼气", "长廊里有茶桌，对面是一眼山泉。", (25, 50, -88), (-6, 38, -60), 56),
        v("pass", "登云关", "第三台　离地 54 格　筑基", "关楼骑在路上，门洞是唯一的通道。", (-21, 60, -55), (0, 63, -11), 58),
        v("heart", "问心台", "第四台　离地 72 格　筑基", "过不去的人留在台上打坐。八根石柱断了三根。", (-23, 92, 2), (1, 72, 33), 52),
        v("bridge", "断桥", "第五台　离地 88 格　金丹", "石桥中段早已塌了，两头用铁索和木板接上。", (-33, 97, 60), (0, 84, 90), 56),
        v("bell", "钟台", "第六台　离地 114 格　金丹", "有人登上这一台，山下能听到钟声。", (56, 126, 88), (36, 119, 113), 54),
        v("hang", "悬阁", "第七台　离地 140 格　元婴", "楼阁前半悬空，脚下落着一道泉水，后面岩壁上有三处坐关洞。", (-66, 149, 82), (-26, 143, 114), 50),
        v("thunder", "雷松台", "第八台　离地 166 格　元婴", "老松被雷劈过，只剩几枝还活着。", (39, 176, 104), (15, 171, 131), 54),
        v("top", "问天观", "第九台　离地 190 格　化神", "峰顶是一座小观。", (-32, 206, 116), (3, 195, 158), 54),
        v("end", "断阶", "峰顶以外", "石阶出了峰顶还往上修，在一对石阙前断开。", (22, 206, 118), (50, 203, 151), 52),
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
