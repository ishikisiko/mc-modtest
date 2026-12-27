"""望泉枣的像素稿。只供泉驿城试种页使用，不往游戏资源目录写入方块。"""

from PIL import Image

from tools.wilderness_landmarks.preview import ORDER

from .models import Models


def pixel_art(colors, rows):
    palette = [tuple(bytes.fromhex(c)) + (255,) for c in colors.split()]
    lines = rows.split()
    size = len(lines)
    if any(len(row) != size for row in lines):
        raise ValueError(("贴图行宽不一致", size, lines))
    tile = Image.new("RGBA", (size, size))
    tile.putdata([(0, 0, 0, 0) if ch == "." else palette[int(ch)] for ch in "".join(lines)])
    return tile


# 原木侧面以原版 16 像素为一格。主干和横枝使用同一张树皮，随原木轴向转动。
BARK = {
    "sand": ("沙褐皮", "463325 594231 71543a 83684a 9f8059 b59a71", """
3213344133431134
3213354132331234
2304323032340233
1304322331340333
0335323331152332
1233330343033352
2233430343033553
3233411333234333
4133412333234310
5132313313424310
4332314315423332
3330234312323432
3340234311333430
3151343311353231
2153343133453233
2243344133432134
"""),
    "rust": ("枣红皮", "482923 5b3025 703b28 844a30 9a603d b77545", """
3334112333443322
2343320011333322
5533322331233344
2211033333322223
2322334455311112
4341133223333444
3333311122234333
0123433310333210
1223344430012321
3333332333433343
4211122233335534
4233333454311123
3223333233223303
3421101023322344
4554332234443223
2122434333211322
"""),
    "pale": ("沙白皮", "53382b 76543b a37c57 b99c73 cfb48a ddca9f edddb9", """
3344455444554333
4433444443455544
4544335544433444
4432100345444455
4444331144434444
3554444323445533
4344455554334344
1323344544433321
2245433443555400
4444554334444433
5544444455663444
4433432213344445
3344531100045544
4554443321344454
3455344444443455
4344456544554433
"""),
}

# 细叶沿斜枝成对分开，叶尖留出空隙，几层叠起来仍能透光。
LEAVES = """
.35..22.465.24..
.354....352.353.
..241...24.24.21
65.32..241.22...
354.21221.11.53.
.242.01.12..452.
..232.0145..42..
.1..201.23121.55
.312.12..11..453
..211.1..23.342.
54..121.132.21..
354.12..21..1.21
.231.21.1.3..332
2.123..1.34.241.
31.24.1254.34..2
23....234..21.23
"""
TIPS = """
.21...214.211.2.
..21.341.11.221.
..1.231..21..1..
.21..12..21..12.
.32..21..12..23.
.43.231.21.1..34
35..32.231.12..5
5...42..32..32..
...43...41..43..
...54..21....54.
..65...32.....6.
.......43.......
.......54.......
......45........
......6.........
................
"""
SHOOT = """
.......6........
.....565...65...
..65.452..542...
..452132.431..6.
...3410221..654.
6...23170..542..
565..170..321..6
.453.180.197.654
..231.89181.452.
....079880.331..
.65...078971..5.
.3542.0780..542.
...231.89.331...
......78910.....
......7980......
......8970......
"""
LEAF_COLORS = (
    "554638 2e594d 497362 6a9076 8da988 b2c690 e7d992",
    "605334 416b60 5a8673 7c9c80 9cbd91 c7d596 eee2a4",
    "675839 4e796c 699882 8db598 a8c9a2 d4dfb3 f5e2a1",
)


def materials():
    for i, colors in enumerate(LEAF_COLORS):
        yield f"leaves{i}", pixel_art(colors, LEAVES)
    yield "tips", pixel_art(LEAF_COLORS[2], TIPS)
    yield "shoot", pixel_art(LEAF_COLORS[1]+" 7d4529 9e5835 e49252", SHOOT)
    yield "stem", pixel_art("735329 976332 c98d4c e1b266", "1210 1231 1321 1210")
    # 受光一侧留两个浅色像素，果蒂和底部收窄。
    for name, colors in (
        ("red", "5c1c28 8d1b2a b52524 de3820 f97539 ffc27e"),
        ("amber", "802422 a6331d ce531c f2881f ffbd49 fff2ae"),
    ):
        yield name, pixel_art(colors, "2431 3532 2321 1210")
        yield name+"_end", pixel_art(colors, "12 01")


def cuboid(start, end, material):
    face = {"texture": "study:"+material, "uv": [0, 0, 16, 16]}
    return {"from": start, "to": end, "faces": dict.fromkeys(ORDER, face)}


def bunch():
    # 挂钩在上方叶块底面。短枝和长枝各自接到主梗上。
    yield cuboid((7, 7, 7), (9, 16, 9), "stem")
    for x, z, top, skin in ((3, 8, 11, "amber"), (12, 11, 12, "red"), (11, 4, 12, "amber"),
                            (6, 3, 9, "red"), (6, 12, 10, "red"), (8, 8, 7, "red")):
        if x != 8:
            yield cuboid((min(8,x)-1, top+1, 7), (max(8,x), top+2, 8), "stem")
            if z != 8:
                yield cuboid((x-1, top+1, min(8,z)-1), (x, top+2, max(8,z)), "stem")
            yield cuboid((x-1, top, z-1), (x, top+1, z), "stem")
        yield cuboid((x-2, top-5, z-2), (x+2, top, z+2), skin)
        yield cuboid((x-1, top-6, z-1), (x+1, top-5, z+1), skin+"_end")


def leaf_tip(x, y, z, below):
    if (x*11 + y*7 + z*13) % 4 == 1 or below and not below.startswith("study:bunch"):
        return 0
    return 6 if y <= 5 else 12


def leaf_elements(leaf, length):
    yield cuboid((0, 0, 0), (16, 16, 16), leaf)
    if length:
        for angle, depth in ((-45, length), (45, length*2//3)):
            yield {"from": [0, -depth, 8], "to": [16, 2, 8],
                   "rotation": {"origin": [8, 0, 8], "axis": "y", "angle": angle},
                   "faces": {"south": {"texture": "study:tips", "uv": [0, 0, 16, 16]}}}


class SandTreeModels(Models):
    def __init__(self, resources):
        super().__init__(resources)
        for name, tile in materials():
            self.textures["study:"+name, None] = tile

    def bark(self, colors, rows):
        self.textures["study:bark", None] = pixel_art(colors, rows)

    def placements(self, blocks):
        # 垂梢只落在树冠外缘；摘掉枣串不改变上面的枝叶。
        styled = blocks.copy()
        for (x, y, z), state in blocks.items():
            if state.startswith("study:wangquan_leaves"):
                turn = (x*11 + y*7 + z*13) % 4
                tip = leaf_tip(x, y, z, blocks.get((x, y-1, z), ""))
                styled[x, y, z] = state[:-1]+f",turn={turn},tip={tip}]"
        return super().placements(styled)

    def specs(self, block, state):
        if block == "study:wangquan_log":
            angles = {"x": {"x": 90, "y": 90}, "y": {}, "z": {"x": 90}}
            return [{"model": block, **angles[state["axis"]]}]
        if block == "study:wangquan_leaves":
            distance = int(state["distance"])
            shade = min(2, distance-1)
            return [{"model": f"study:leaves{shade}_{state['tip']}", "y": 90*int(state["turn"])}]
        if block in ("study:shoot", "study:bunch"):
            return [{"model": block, "y": int(state.get("turn", 0))*90}]
        return super().specs(block, state)

    def model(self, asset):
        if not asset.startswith("study:"):
            return super().model(asset)
        if asset == "study:shoot":
            elements = [{"from": [1, 0, 8], "to": [15, 14, 8],
                         "rotation": {"origin": [8, 0, 8], "axis": "y", "angle": angle, "rescale": True},
                         "faces": {"south": {"texture": asset, "uv": [0, 0, 16, 16]}}}
                        for angle in (-45, 45)]
        elif asset == "study:bunch":
            elements = list(bunch())
        elif asset == "study:wangquan_log":
            faces = {side: {"texture": "study:bark", "cullface": side} for side in ORDER}
            elements = [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces}]
        else:
            leaf, raw = asset.removeprefix("study:").split("_")
            elements = list(leaf_elements(leaf, int(raw)))
        return {"textures": {}, "elements": elements}
