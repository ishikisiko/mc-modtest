"""按格编写场地本体。仅在接坡处借用所在群系的地表，不预制树冠或远景地形。"""

from math import cos, pi, sin

from .. import craft
from .. import geometry as geo
from ..geometry import MATERIAL, PALETTE, World

REST, ACTIVE = 4096, 8192
for line in """
snow eaf5ff frost
firn c6e4f4 frost
drift d7eaf7 frost
north 677783 rock
bluewall 526476 rock
gneiss 414d5e rock
ice 8cc7df ice
glassice 75ade5 clear_ice
glacier 549cbc ice
iceblue 2d759c ice
cobalt 235173 ice
rift 143354 ice
icicle b3f4ff ice
olive 699046 leaves
young 89ad54 leaves
leaf 457333 leaves
fruit ca4931 fruit
flower e3af5e fruit
lemon f9e587 fruit
blossom f6e1cb fruit
violet 8a75ba fruit
farm 634130 earth
salt f2eacb salt
saltside d4b794 rock
clay e0a076 earth
peach e8b68c rock
ironstone b66b50 rock
terracotta 984e38 rock
oasis 39a99e water
reed bcb170 grass
charcoal 302a2a qianji_wood_dark
aged 6f4635 qianji_wood
sandwood c89563 qianji_wood
tea b47443 plank
harbor 876044 plank
deck ac764d plank
hull 582f25 plank
keel 361f1c plank
cinnabar 963728 qianji_red
verm b83922 qianji_cloth
saffron c4822b qianji_cloth
bluecloth 21525b qianji_cloth
ivorycloth ead4a5 sail
sailred a53a28 sail
sailhide c68858 sail
bluegreen 24666a qianji_wood
tealrim 489688 ridge
greentile 276d69 tile
greytile 30414e tile
slatecap 798f92 ridge
brick dbba87 qianji_brick
adobe f4d8aa qianji_plaster
sandtile d7aa77 qianji_paving
marble d6e4dd qianji_paving
pale 98aeb9 qianji_paving
yard 85939b qianji_paving
greybrick 62727d qianji_brick
paveedge 45535f qianji_stone_dark
alga 4c6452 rock
tidal 398f93 water
surf b2e0ca water
reef 5b625f rock
pot 723b2c pottery
celadon 7aada0 pottery
oldgold bf8844 qianji_bronze
brassband ebba68 qianji_bronze
darkbronze 584633 qianji_bronze_dark
patinated 276064 qianji_bronze_dark
blackiron 34303a qianji_bronze_dark
stoneink 2c414e qianji_stone_dark
golden e4a854 frieze
pattern 387977 frieze
goldchain c7944b qianji_bronze
furnace f69736 qianji_lamp 1
iceshard 80f5ff ice 1
lightice 6edfe4 ice 0.38
moonsilver dbf0e7 qianji_bronze
charrock 342f42 rock
basanite 4f4658 rock
shard 704792 ice
shard2 9265be ice
shard3 c795ec ice 0.28
ferry_silk ca4331 qianji_cloth
duskstone 515365 qianji_paving_dark
onyx 1f262f qianji_wood_dark
glint 9ddfc4 qianji_lamp 0.41
pear_bloom f2ede1 leaves
pear_shade c0d2c2 leaves
""".strip().splitlines():
    key, tint, tex, *light = line.split()
    if key not in MATERIAL:
        geo.material(key, tint, tex, float(light[0]) if light else 0)

for ch in "伏山拳场丹砂别院沉舟剑坞药房青丘祠":
    if "glyph_" + ch not in MATERIAL:
        geo.material("glyph_" + ch, "272427", "sign")
for ch in "青丘月泽":
    if "ink_" + ch not in MATERIAL:
        geo.material("ink_" + ch, "e3dac4", "sign")
assert len(PALETTE) < 256
TAU = 2 * pi


def smooth(a, b, value):
    t = min(1, max(0, (value - a) / (b - a)))
    return t * t * (3 - 2 * t)


def landscape(key, title, radius, height, seed):
    return World(key, title, (radius, radius, radius, height), seed)


def die(g, m, x, y, z, r, h, inner=-1):
    """细方块构成的八角柱，适用于器物。"""
    n = max(2, min(30, round(r * 7)))
    size = 2 * r / (2 * n + 1)
    for i in range(-n, n + 1):
        u = abs(i) * size
        half = min(r, r * 1.44 - u + size * 0.32)
        if inner < 0 or u >= inner:
            g.box(m, x, y, z + i * size, 2 * half, h, size + 0.001)
        else:
            a = min(inner, inner * 1.44 - u)
            if half > a:
                for s in (-1, 1):
                    g.box(m, x + s * (a + half) * 0.5, y, z + i * size, half - a, h, size + 0.001)


def rim(g, m, x, y, z, r, w, h, steps=8, offset=pi / 8, gap=()):
    for i in range(steps):
        if i in gap:
            continue
        a, b = offset + i * TAU / steps, offset + (i + 1) * TAU / steps
        g.beam(m, (x + r * cos(a), y + h / 2, z + r * sin(a)), (x + r * cos(b), y + h / 2, z + r * sin(b)), h, w)


def stand(g, x, y, z, scale=1):
    for m, b, s, h in [
        ("paveedge", 0, 1.34, 0.24),
        ("pale", 0.24, 1.16, 0.18),
        ("paveedge", 0.42, 0.78, 0.7),
        ("iron", 1.1, 1.13, 0.17),
        ("oldgold", 1.27, 1, 0.13),
    ]:
        g.box(m, x, y + b * scale, z, s * scale, h * scale, s * scale)


def torch(g, x, y, z, scale=1, cold=False):
    stand(g, x, y, z, scale)
    for m, off, w, h in [
        ("blackiron", 1.37, 1.12, 0.16),
        ("darkbronze", 1.52, 1.4, 0.24),
        ("oldgold", 1.75, 1.46, 0.08),
    ]:
        g.box(m, x, y + off * scale, z, w * scale, h * scale, w * scale)
    for i in range(14):
        off = g.rng.random() * 0.44
        mat = ("iceshard" if cold else "core") if off < 0.28 else ("lightice" if cold else "ember")
        g.box(
            mat,
            x + off * cos(i * 2.4) * scale,
            y + 1.82 * scale,
            z + off * sin(i * 2.4) * scale,
            0.22 * scale,
            (0.22 + g.rng.random() * (1.09 - off)) * scale,
            0.22 * scale,
        )


def lantern(g, x, y, z, size=0.75, cold=False, stem=0.5):
    craft.lamp(g, x, y, z, size, cold, stem)


def rack(g, x, y, z, width=3, herbs=True):
    for side in (-1, 1):
        for t in (-1, 1):
            g.box("cedar", x + side * width / 2, y, z + t * 0.45, 0.16, 2.2, 0.16)
    for step in (0, 1, 2):
        yy = y + 0.35 + step * 0.82
        g.box("pole", x, yy, z, width + 0.32, 0.095, 1.17)
        g.box("straw", x, yy + 0.095, z, width, 0.08, 1.0)
        for k in range(round(width * 4)):
            m = ("sage", "autumn", "young", "fruit", "flower")[(k // 3 + step * 2) % 5] if herbs else "pot"
            g.box(
                m,
                x - width / 2 + 0.14 + k * 0.24,
                yy + 0.18,
                z + g.rng.uniform(-0.23, 0.23),
                0.19,
                g.rng.uniform(0.08, 0.21),
                0.46,
            )
    for dy in (0.57, 1.39, 2.21):
        g.box("twine", x, y + dy, z - 0.53, width + 0.19, 0.085, 0.09)


def tiled_roof(g, x, y, z, rx, rz, rise, style="hall", over=1, mat=None):
    start = len(g.parts)
    craft.hip_roof(g, x, y, z, rx, rz, rise, over, style)
    if mat:
        swap = {MATERIAL[a]: MATERIAL[b] for a, b in mat.items()}
        for i in range(start, len(g.parts)):
            p = g.parts[i]
            g.parts[i] = ((p[0] & ~255) | swap.get(p[0] & 255, p[0] & 255), *p[1:])


def floor_steps(g, x, y, z, width, n, depth=0.7, dy=0.5, material="paving", trim="sandstone", d=-1):
    for i in range(n):
        wz = z + d * (i + 0.5) * depth
        hh = (n - i) * dy
        g.box(material, x, y - n * dy, wz, width, hh, depth + 0.01)
        for side in (-1, 1):
            g.box(trim, x + side * (width + 0.4) / 2, y - n * dy, wz, 0.4, hh + 0.18, depth + 0.01)


def wind_flag(g, x, y, z, h=7, sign=1, color="verm", length=3, tail=1):
    g.box("paveedge", x, y, z, 1, 0.42, 1)
    g.box("pole", x, y + 0.42, z, 0.24, h - 0.42, 0.24)
    for dy, w, ht, m in [
        (0, 0.36, 0.45, "brassband"),
        (-0.5, 0.34, 0.15, "blackiron"),
        (-2.6, 0.32, 0.08, "oldgold"),
    ]:
        g.box(m, x, y + h + dy, z, w, ht, w)
    n = round(length * 5)
    for i in range(n):
        t = (i + 0.5) / n
        u = x + sign * (0.18 + t * length)
        v = z + 0.22 * sin(5.2 * t) * t
        top = y + h - 0.35 - 0.28 * sin(t * 4) + 0.14 * t
        span = 0.9 + (1 - t) * 0.47 if tail else 1.43
        g.box(color, u, top - span, v, 0.211, span, 0.13)
        g.box("oldgold", u, top - 0.09, v, 0.21, 0.09, 0.092)
        if tail and i < n - 3:
            g.box("saffron", u, top - span - 0.11, v, 0.211, 0.13, 0.131)
