"""色阶画布：先画明暗编号，导出时再配颜色。坐标以左上角为原点，不做像素抖动。"""
import numpy as np
from PIL import Image, ImageDraw

from . import paths

SEED = 20261231


def export(name, art, ramp, *, tile=True, border=None, group="ground"):
    if isinstance(ramp, str):
        rgb = [tuple(bytes.fromhex(code)) for code in ramp.split()]
    else:
        rgb = [(v, v, v) for v in ramp[1:]]
    palette = np.array([(0, 0, 0, 0)] + [(*c, 255) for c in rgb], np.uint8)
    pixels = np.array(art)
    if tile:
        # 31×31 环面上画好后，采样共享的第 32 个端点。
        pixels = np.pad(pixels, ((0, 1), (0, 1)), mode="wrap")
    if border is not None:
        rim = np.ones_like(pixels, bool)
        rim[2:-2, 2:-2] = False
        pixels[rim] = border[rim]
    path = paths.file(group, name)
    colors = palette[pixels]
    if not path.exists() or not np.array_equal(np.asarray(Image.open(path)), colors):
        Image.fromarray(colors).save(path)
    return pixels


def field(base=0):
    return Image.new("L", (31, 31), base)


def polygon(art, ink, *points):
    """跨越任意边的笔触同时落在对边。"""
    pen = ImageDraw.Draw(art)
    w, h = art.size
    for dx in (-w, 0, w):
        for dy in (-h, 0, h):
            pen.polygon([(x+dx, y+dy) for x, y in points], fill=ink)


def stamp(art, x, y, glyph, ink, flip=False, wrap=True):
    for j, row in enumerate(glyph):
        for i, c in enumerate(row[::-1] if flip else row):
            if c == ".":
                continue
            u, v = x+i, y+j
            if wrap:
                u, v = u % art.width, v % art.height
            elif not (0 <= u < art.width and 0 <= v < art.height):
                continue
            art.putpixel((u, v), max(1, ink + int(c)-2))


def close_pinholes(art):
    pixels = np.array(art)
    empty = pixels==0
    isolated = empty.copy()
    for axis in (0,1):
        for sign in (1,-1):
            isolated &= ~np.roll(empty,sign,axis)
    pixels[isolated] = 2
    return Image.fromarray(pixels)


def facet(art, ink, trail):
    """用 (高度, 左端, 右端) 几个截面勾出一块劈面或一片树皮。"""
    left = [(a,y) for y,a,b in trail]
    right = [(b,y) for y,a,b in reversed(trail)]
    polygon(art,ink,*left,*right)


# 4×4 格的整幅原画，末端共享一个采样点。坐标不随材质和方块切片改变。
SPAN = 127


def stroke(art,tone,points,width=1):
    pen = ImageDraw.Draw(art)
    for dx in (-SPAN,0,SPAN):
        for dy in (-SPAN,0,SPAN):
            pen.line([(x+dx,y+dy) for x,y in points],fill=tone,width=width)


def shift(art,dx,dy):
    return Image.fromarray(np.roll(np.asarray(art),(dy,dx),axis=(0,1)))


def wall(name,art,palette):
    # 对边共享像素，内部的 32 像素分格只发生在场景打包时。
    export(name+"_wall",art,palette)


def series(name,arts,base,contrast,*,tile=True,calibrate=None):
    # 所有变体共用一张色阶表。在整组上标定平均值，避免边缘出现色差。
    levels = np.concatenate([np.asarray(art).ravel() for art in (calibrate or arts)])
    levels = levels[levels>0]
    target = np.array(base)
    lum = float(target) if target.ndim==0 else target @ [0.2126,0.7152,0.0722]
    step = contrast/100*lum/levels.std()
    tones = (np.arange(1,levels.max()+1)-levels.mean())*step
    if target.ndim==0:
        ramp = [0]+np.clip(np.rint(target+tones),10,250).astype(int).tolist()
    else:
        rgb = np.clip(np.rint(target+tones[:,None]),10,250).astype(np.uint8)
        ramp = " ".join(bytes(c).hex() for c in rgb)
    border = None
    for i,art in enumerate(arts):
        key = name if len(arts)==1 else f"{name}_{i}"
        border = export(key,art,ramp,tile=tile,border=border)
