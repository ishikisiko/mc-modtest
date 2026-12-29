"""The compositions: one function per item, grouped by the generator that ships them."""
from __future__ import annotations

import numpy as np

from tools import gen_alchemy_assets
from tools.item_icons.sculpt import (LEVELS, X, Y, Icon, around, curve, ellipse, noise, polygon, rgb,
                                     rough, tones, tube)

DESIGNS = {}
BONE = tones('6d5a45', 'cdb68e', 'fbf3d8')
GOLD = tones('6b431c', 'c58d3a', 'fbe59b')
STEEL = tones('27333f', '7f96a3', 'eef6f5')
WOOD = tones('3a261b', '85593a', 'd3a273')
PAPER = tones('8d7650', 'dcc897', 'fdf4d6')


def icon(*names):
    def keep(draw):
        for name in names or (draw.__name__,):
            DESIGNS[name] = draw
        return draw
    return keep


def rows(name):
    """The finished icon as 32 rows of RGBA tuples."""
    draw = DESIGNS[name]
    result = draw() if draw.__code__.co_argcount == 0 else draw(name)
    return result.rows()


def png(name):
    return gen_alchemy_assets.png(rows(name))


# --- shared motifs -------------------------------------------------------------------------

def wave(shape, turns, lean=0., sharp=1.):
    """Bands across a limb or plate, -1..1."""
    s = np.sin(2 * np.pi * (shape.along * turns + np.abs(shape.across) * lean))
    return np.sign(s) * np.abs(s)**sharp


def crystal(ic, foot, tip, width, ramp, light=5, dark=2):
    """A six-sided prism seen from the front: bright left face, shaded right face, lit ridge."""
    foot, tip = np.array(foot, float), np.array(tip, float)
    along = tip - foot
    side = np.array([-along[1], along[0]]) / np.linalg.norm(along) * width
    if side[0] > 0:
        side = -side
    neck = foot + along * .7
    ridge = -side * .15
    ic.flat([foot + side * .8, foot - side * .8, neck - side, tip, neck + side], ramp, light, .05)
    ic.flat([foot + ridge, foot - side * .8, neck - side, tip, neck + ridge], ramp, dark, .05, edge=False)
    ic.flat([neck + side, neck + ridge, tip], ramp, light + 1, .02, edge=False)
    ic.lighten([foot + ridge, neck + ridge], 1)
    return ic


def feather(ic, spine, widths, ramp, shaft, bars=None, notches=(), lean=.9):
    vane = tube(spine, widths)
    for x, y, r, turn in notches:
        vane = vane.minus(ellipse(x, y, r * 2.4, r * .55, turn))
    barbs = .09 * np.sin(2 * np.pi * (vane.along * 15 - np.abs(vane.across) * lean * 2))
    tone = .56 - .17 * vane.across + barbs
    if bars is not None:
        tone = tone + bars(vane)
    ic.add(vane, ramp, value=tone, grain=.03)
    ic.add(tube(spine, [.75, .7, .5, .2]), shaft, value=np.full(X.shape, .8), edge=False)
    return ic


def tuft(ic, root, tips, ramp, width=2.2, bend=2., seed=3, spread=.12):
    """Locks of fur from one root, back locks first and darker."""
    draw = np.random.default_rng(seed)
    root = np.array(root, float)
    for i, tip in enumerate(tips):
        tip = np.array(tip, float)
        side = np.array([-(tip - root)[1], (tip - root)[0]])
        side = side / max(np.linalg.norm(side), 1) * bend * draw.uniform(-1, 1)
        start = root + draw.uniform(-1.3, 1.3, 2)
        lock = tube([start, (start + tip) / 2 + side, tip], [width * .75, width, width * .6, .3])
        tone = .3 + .45 * i / max(len(tips) - 1, 1) - .2 * lock.across + spread * lock.along
        ic.add(lock, ramp, value=tone, grain=.05)
    return ic


def plate(ic, points, ramp, bevel=3., smooth=True, **kwargs):
    return ic.add(polygon(points, bevel, smooth), ramp, **kwargs)


# --- field encounter drops -----------------------------------------------------------------

@icon()
def lotus_guard_plate():
    ic = Icon(3)
    slate, stone = tones('26333c', '6f8089', 'd3dcd6'), tones('2b3a42', '5d7078', 'a9b8b4')
    rose = tones('6b3a4e', 'bd7f8f', 'f6d2cd')
    plate(ic, [(22, 5), (28, 12), (28, 21), (22, 28), (17, 24), (17, 12)], stone, 4, lift=-.12)
    petal = polygon([(12.5, 2.5), (19, 8), (22, 16), (20, 24), (14, 29), (7, 26), (3.5, 18), (6, 9)], 5, True)
    ic.add(petal, slate, pattern=.06 * noise(2.2, 5), gloss=.12)
    rim = petal.minus(polygon([(14.5, 5.5), (19.5, 11), (21.5, 17), (19.5, 24), (14, 27.5), (9.5, 25), (7, 18), (9, 10)], 2, True))
    ic.add(rim.within(ellipse(8, 11, 9, 14, 20)), rose, value=.72 - .02 * Y + .1 * noise(2, 8), edge=False)
    for vein in ([(13, 6), (13.5, 16), (13, 26)], [(13.5, 13), (17, 16), (19, 20)], [(13.5, 13), (10.5, 17), (9, 21)]):
        ic.carve(vein, 2, 1, straight=False)
    ic.carve([(23, 9), (25, 14), (24, 19)], 2)
    return ic


@icon()
def tide_crab_calcium():
    ic = Icon(4)
    shell = tones('6b4636', 'd2a57d', 'fdeed2')
    bands = lambda s: -.26 * (np.sin(s.along * 26 + 3 * np.abs(s.across)) > .5)
    finger = tube([(12, 14), (15, 6.5), (25, 4.5)], [4.6, 3.6, 2.4, .5])
    ic.add(finger, shell, pattern=bands(finger), gloss=.15)
    thumb = tube([(17, 19), (24, 17), (28.5, 10)], [4, 3.2, 2, .5])
    ic.add(thumb, shell, pattern=bands(thumb), gloss=.15)
    palm = rough(ellipse(11.5, 20, 9, 7.6, -30), .5, 3, 4)
    ic.add(palm, shell, pattern=-.26 * (np.sin((X * .5 + Y) * 1.15 + noise(5, 2)) > .6), gloss=.2)
    ic.add(ellipse(5.5, 27, 3.4, 2.4, -35), tones('4a3029', '8d6047', 'd0a27c'))
    ic.dots([(16, 11), (19, 9), (21, 15), (23, 13)], 'fff6e0')
    return ic


@icon()
def tide_salt_sac():
    ic = Icon(5)
    skin = tones('4a405f', '9a8fb0', 'e9e2f0')
    salt = tones('8a8fa8', 'd8dbe6', 'ffffff')
    ic.add(tube([(17, 9), (17, 5), (20.5, 2.5)], [2.4, 1.8, 2.6]), skin)
    sac = rough(ellipse(15.5, 19, 11, 10, 8), .5, 4, 6)
    ic.add(sac, skin, pattern=.09 * noise(3, 9) + .1 * (np.hypot(X - 19, Y - 23) < 6), gloss=.45)
    for x, y, size in ((9.5, 20, 3.2), (15, 23, 3.8), (20.5, 19.5, 2.8)):
        ic.flat([(x, y - size), (x + size, y - size / 2), (x + size, y + size / 2), (x, y + size), (x - size, y + size / 2), (x - size, y - size / 2)], salt, 4)
        ic.flat([(x, y), (x + size, y - size / 2), (x + size, y + size / 2), (x, y + size)], salt, 2, edge=False)
        ic.flat([(x, y - size), (x + size, y - size / 2), (x, y), (x - size, y - size / 2)], salt, 6, edge=False)
    ic.add(tube([(13, 9.5), (17, 10.6), (21.5, 9)], [1.1, 1.1]), tones('5c4433', 'a78360', 'e2c79b'))
    return ic


@icon()
def hook_jaw_shell():
    ic = Icon(6)
    shell = tones('17131a', '54403c', 'c99a6b')
    hook = tube([(8, 25), (5.5, 14), (13, 5), (26, 6.5)], [5.6, 5, 3.6, 2.2, .4])
    ic.add(hook, shell, pattern=-.09 * (np.sin(hook.along * 30) > .6), gloss=.55)
    for x, y in ((12, 12.6), (16.2, 9.8), (20.6, 9)):
        ic.flat([(x - 1.8, y - 1.4), (x + 1.8, y - 2.4), (x + 1.4, y + 2.6)], shell, 4, edge=False)
    lower = tube([(12, 26), (20, 25), (27, 18)], [4.4, 3.4, 2.4, .4])
    ic.add(lower, shell, pattern=-.09 * (np.sin(lower.along * 24) > .6), gloss=.55)
    ic.add(ellipse(9.5, 25, 5.2, 4.4, -15), tones('2b1f20', '7b5a44', 'e0b27c'), gloss=.4)
    return ic


@icon()
def packed_sand_stinger():
    ic = Icon(7)
    sand = tones('5c3527', 'bb8250', 'f8dca8')
    grit = .1 * noise(1.2, 3)
    for x, y, rx, ry, turn in ((6.5, 25, 4.6, 4, 20), (13, 23.5, 4.6, 4.4, -10), (18.6, 19, 4.4, 4.6, -45)):
        ic.add(ellipse(x, y, rx, ry, turn), sand, pattern=grit)
        ic.carve([(x - 2, y + 1.5), (x + 1.5, y + 2)], 1)
    ic.add(ellipse(20.5, 12, 5.4, 6, 10), sand, pattern=grit, gloss=.25)
    ic.add(tube([(20, 8), (15.5, 3.2), (8.5, 5), (6.5, 10.5)], [3, 2.4, 1.5, .3]), tones('2e1a19', '6d3a2c', 'd98f5a'), gloss=.4)
    ic.dots([(18, 14), (23, 10), (21, 15), (12, 21), (6, 23)], 'ffeec4')
    return ic


@icon()
def tide_dragon_scale():
    ic = Icon(8)
    back, front = tones('12343f', '2f7175', '86c0ae'), tones('15414a', '4a9c92', 'd5f3d5')
    plate(ic, [(20, 4), (28.5, 9), (28, 19), (21, 25), (14, 18), (14, 8)], back, 4)
    scale = polygon([(8, 4.5), (17, 4), (22, 11), (21.5, 20), (13, 29), (4.5, 21), (3.5, 11)], 6, True)
    rings = np.hypot((X - 12.5) * 1.05, Y - 6)
    ic.add(scale, front, pattern=-.2 * (np.sin(rings * 1.5) > .62) + .1 * (np.sin(rings * 1.5) < -.8), gloss=.3)
    ic.lighten([(12.5, 7), (13, 26)], 1)
    ic.carve([(13.6, 7), (14, 26)], 1, 0)
    ic.add(polygon([(8, 4.5), (17, 4), (18.5, 7.2), (12.5, 9), (6.5, 7.6)], 2, True), tones('3c4a45', '91a58c', 'e6efc6'))
    ic.spark([(26, 26), (25, 27), (26, 27), (27, 27), (26, 28)], 'c9f2e4')
    return ic


def seal(ic, stone, glyph, inlay, chipped=False):
    """A stamp block with a carved face; returns after the block, before its knob."""
    front = [(4.5, 15), (20.5, 15), (20.5, 28.5), (4.5, 28.5)]
    ic.flat([(4.5, 15), (11, 10.5), (27.5, 10.5), (20.5, 15)], stone, 5, .07)
    ic.flat([(20.5, 15), (27.5, 10.5), (27.5, 23.5), (20.5, 28.5)], stone, 1, .07, edge=False)
    ic.flat(front if not chipped else [(4.5, 15), (20.5, 15), (20.5, 23), (18.5, 25), (18, 28.5), (4.5, 28.5)], stone, 3, .09, edge=False)
    ic.lighten([(4.5, 15.4), (20, 15.4)], 2)
    ic.carve([(6.5, 17.5), (18.5, 17.5), (18.5, 26.5), (6.5, 26.5), (6.5, 17.5)], 1, 0)
    for line in glyph:
        ic.ink(line, inlay)
    return ic


@icon()
def tidal_gorge_seal():
    ic = Icon(9)
    stone = tones('22333d', '64879a', 'd9e6df')
    glyph = ([(8.5, 24.5), (16.5, 24.5)], [(8.5, 22.5), (9.5, 20.5), (11.5, 19.5), (14.5, 19.5), (15.5, 20.5), (15.5, 21.5), (14.5, 22.5), (12.5, 21.5)])
    seal(ic, stone, glyph, 'e8dfae')
    curl = tube([(10.5, 12), (9.5, 5.5), (16.5, 3), (21.5, 7), (17.5, 9.5), (15.5, 7.5)], [2.6, 2.6, 2.2, 1.8, 1.2, .8])
    ic.add(curl, stone, pattern=-.1 * (np.sin(curl.along * 40) > .5), gloss=.2)
    ic.add(tube([(15, 12.6), (20.5, 11.5), (23, 8)], [1.8, 1.4, .4]), stone)
    return ic


@icon()
def old_pass_seal():
    ic = Icon(10)
    stone = tones('4a3226', 'a87e58', 'f0d7a2')
    glyph = ([(8.5, 19.5), (16.5, 19.5)], [(9.5, 19.5), (9.5, 25.5)], [(15.5, 19.5), (15.5, 25.5)],
             [(12.5, 21.5), (12.5, 25.5)], [(11.5, 22.5), (13.5, 22.5)])
    seal(ic, stone, glyph, '5d2c22', chipped=True)
    ic.flat([(11, 12), (11, 7), (15, 5.8), (21, 5.8), (21, 11), (17, 12.8)], stone, 3, .08)
    ic.flat([(17, 7.4), (21, 5.8), (21, 11), (17, 12.8)], stone, 1, .06, edge=False)
    ic.flat([(8.5, 7.5), (13, 3), (20.5, 3), (24, 6), (18, 8.4)], tones('3b2b2b', '7b5a52', 'c9a084'), 4, .08)
    ic.carve([(24, 14), (23.5, 18), (25.5, 21)], 2)
    ic.carve([(7, 24), (9, 22)], 2)
    return ic


@icon()
def stele_ape_marrow():
    ic = Icon(11)
    rock = tones('3d2e29', '8f6c50', 'dfbb8d')
    glow = tones('b14a17', 'f7a534', 'fff3b4')
    limb = rough(tube([(8, 25), (14, 17), (20, 11)], [7, 5.6, 6.6]), .7, 2.6, 5)
    ic.add(limb, rock, pattern=.08 * noise(2, 6))
    ic.carve([(6, 19), (10, 21), (11, 26)], 2)
    ic.carve([(13, 13), (16, 16), (19, 20)], 2)
    ic.add(rough(ellipse(22, 9.5, 6.4, 5, 45), .4, 2, 7), tones('5a4331', 'b18a62', 'f2d7a6'), value=.62 - .02 * (Y - 9))
    marrow = ellipse(22, 9.5, 4, 2.9, 45)
    ic.add(marrow, glow, value=.35 + .65 * np.clip(marrow.inside / 2.4, 0, 1), edge=False)
    ic.dots([(9, 22), (10, 23), (15, 17), (16, 18)], 'f29a3a')
    ic.spark([(28, 4), (26, 2), (29, 9)], 'ffd674')
    return ic


# --- provincial fauna ----------------------------------------------------------------------

@icon()
def ochre_claw():
    ic = Icon(12)
    horn = tones('3f231c', 'a4623f', 'f4c596')
    claw = tube([(8, 23), (11, 11), (20, 5), (28, 9)], [5.6, 5, 3.4, .4])
    ic.add(claw, horn, pattern=-.08 * (np.sin(claw.across * 9) > .6), gloss=.45)
    tuft(ic, (9, 23), [(2.5, 20), (3, 26), (15, 21), (6, 29), (14, 27), (10, 29.5)], around('8f5b40'), 2.4, 1)
    return ic


@icon()
def sandy_bristle():
    ic = Icon(13)
    hair = tones('4a2c22', 'a96d4a', 'efc797')
    for i, (x, y) in enumerate([(5, 8), (27, 9), (8.5, 4), (24, 4.5), (12, 3.5), (20.5, 2.8), (16, 2.5)]):
        stem = tube([(16 + (x - 16) * .18, 24), (16 + (x - 16) * .55, 14), (x, y)], [1.7, 1.6, 1.2, .3])
        ic.add(stem, hair, value=.42 + .05 * i - .22 * stem.across + .12 * (stem.along > .72))
    tuft(ic, (16, 24), [(10, 29), (22, 29), (13, 29.5), (19, 29.5), (16, 30)], hair, 1.8, .4)
    band = tube([(11.5, 21.5), (16, 23), (20.5, 21.5)], [1.9, 1.9])
    ic.add(band, tones('3b2f2a', '8c7355', 'd9c08e'), pattern=-.14 * (np.sin(band.along * 30) > 0))
    ic.dots([(8, 11), (22, 9), (15, 8), (18, 13), (11, 15), (25, 11)], 'ffe7b0')
    return ic


@icon()
def leaf_pattern_velvet():
    ic = Icon(14)
    velvet = tones('4a2f1d', 'a07a48', 'f0dca8')
    fuzz = .1 * noise(1.1, 12)
    for limb, r in ((((13, 28), (13, 18), (17, 9), (15, 3.5)), (4, 3.4, 3.1, 2.4)),
                    (((14, 20), (21, 17), (25, 10)), (2.8, 2.7, 2.1)), (((13.5, 15), (8, 12), (6, 7)), (2.4, 2.4, 1.9))):
        ic.add(rough(tube(limb, r), .35, 1.2, 4), velvet, pattern=fuzz)
    leaf = lambda x, y, turn: ic.add(ellipse(x, y, 2.4, 1.3, turn), tones('4d5a26', '7f9640', 'c8d984'), value=.55 - .03 * (Y - y), edge=False)
    for spot in ((14.2, 22, -60), (17, 11, -70), (22, 15, -50), (8.6, 11.4, 50)):
        leaf(*spot)
    ic.add(ellipse(13, 27.6, 4, 1.7), tones('5b2a22', 'a84f3c', 'eaa07c'), value=.55 - .06 * (X - 13))
    return ic


@icon()
def oak_scent_gland():
    ic = Icon(15)
    skin = tones('3d3a1c', '8c8a43', 'e6dd95')
    ic.add(tube([(16, 9), (15, 5), (18.5, 2.5)], [2, 1.6, 1.3]), WOOD)
    ic.add(rough(ellipse(10.5, 18.5, 7.4, 8.8, 12), .4, 3, 3), skin, pattern=.07 * noise(2.4, 2), gloss=.35)
    ic.add(rough(ellipse(20.5, 19, 7.6, 9, -10), .4, 3, 8), skin, pattern=.07 * noise(2.4, 7), gloss=.35)
    cap = polygon([(7, 11.5), (11, 7.5), (16, 6.6), (22, 7.6), (26, 12), (21, 14.2), (16, 12.6), (10.5, 14)], 3, True)
    ic.add(cap, WOOD, pattern=.12 * np.sin(X * 2.1) * np.sin(Y * 2.1))
    ic.carve([(20, 18), (22, 22), (21, 26)], 1)
    amber = ellipse(15.5, 26.2, 2.4, 3)
    ic.add(amber, tones('8a4a14', 'e09a2e', 'fff0ac'), gloss=.5)
    return ic


@icon()
def parawing_membrane():
    ic = Icon(16)
    skin, bone = tones('4d3826', 'b08a58', 'f3dcaa'), tones('38251a', '7a5836', 'd9b57c')
    tips = [(3, 27), (2.5, 15), (8.5, 5), (18.5, 2.5), (28.5, 5)]
    root = np.array([27, 27])
    outline = [tuple(root)]
    for left, right in zip(tips[::-1], [*tips[::-1][1:], None]):
        outline.append(left)
        if right:
            middle = (np.array(left) + right) / 2
            outline.append(tuple(middle + (root - middle) * .26))
    web = polygon(outline, 4)
    radial = np.arctan2(Y - 27, X - 27)
    reach = np.hypot(X - 27, Y - 27)
    ic.add(web, skin, value=.66 - .011 * reach + .1 * np.sin(radial * 13 + reach * .5) + .06 * noise(2.4, 3))
    for x, y in tips:
        ic.add(tube([root, ((27 + x) / 2 + 1.5, (27 + y) / 2 - 1.5), (x, y)], [1.7, 1.1, .8]), bone, edge=False)
    ic.add(ellipse(26, 26, 3.2, 3), bone, gloss=.3)
    ic.flat([(26, 24), (29.5, 21), (28.5, 25)], BONE, 5)
    return ic


@icon()
def marten_grip_pad():
    ic = Icon(17)
    fur, pad = tones('4a3524', '9f7c50', 'ebcd99'), tones('38242a', '845a56', 'dca394')
    ic.add(rough(ellipse(16, 18, 12.4, 11), .9, 1.4, 3), fur, pattern=.1 * noise(1.2, 4))
    for x, y, turn in ((6.5, 12, -30), (12.4, 7, -8), (20, 7, 8), (25.8, 12, 30)):
        ic.add(ellipse(x, y, 3.3, 4.2, turn), fur, pattern=.08 * noise(1.2, 9))
        ic.add(ellipse(x, y + .4, 1.9, 2.6, turn), pad, gloss=.35)
    heel = polygon([(16, 13), (21.5, 16.5), (24, 22), (19.5, 25.5), (16, 23.8), (12.5, 25.5), (8, 22), (10.5, 16.5)], 4, True)
    ic.add(heel, pad, pattern=-.1 * (np.sin(Y * 2.4 + np.abs(X - 16) * .8) > .6), gloss=.3)
    for x, y in ((6, 6.4), (12, 1.8), (20.4, 1.8), (26.6, 6.4)):
        ic.flat([(x - 1, y + 2.6), (x + 1.2, y + 2.6), (x, y - 1)], BONE, 5)
    return ic


@icon()
def springcup_shell():
    ic = Icon(18)
    shell, mouth = tones('69451f', 'd0a35b', 'fdf0c0'), tones('5b3a2e', 'b98462', 'f4d3aa')
    body = ellipse(15, 18.5, 12, 10.4, -12)
    turn = np.arctan2(Y - 14.5, X - 13) / (2 * np.pi)
    reach = np.hypot(X - 13, Y - 14.5)
    spiral = np.sin(2 * np.pi * (reach / 4.6 - turn))
    ic.add(body, shell, pattern=-.2 * (spiral > .72) + .1 * (spiral < -.6), gloss=.3)
    ic.carve([(6, 23), (4.5, 17), (8, 10.5), (15, 9), (20, 12), (19.5, 17.5), (14.5, 19.5), (10.5, 17), (11.5, 13.5), (15, 13.6)], 3, 1, straight=False)
    ic.add(ellipse(23.5, 21.5, 4, 7, -18), mouth, value=.72 - .05 * (X - 20))
    ic.add(ellipse(24.2, 22, 2.5, 5.2, -18), tones('38211f', '6e4438', 'a87558'), value=.2 + .08 * (X - 23), edge=False)
    ic.add(ellipse(13, 14.5, 1.6, 1.4), shell, value=.9, edge=False)
    ic.dots([(7, 22), (11, 25), (17, 24), (18, 11)], '9a6a35')
    return ic


@icon()
def spring_calcium_bead():
    ic = Icon(19)
    pearl = tones('7a5a37', 'dcbf86', 'fffbe6')
    for x, y, r, seed in ((20.5, 11, 7.6, 2), (10, 14, 6.6, 5), (17, 22.5, 6.8, 8)):
        bead = ellipse(x, y, r, r)
        rings = np.hypot(X - x + r * .3, Y - y + r * .35)
        ic.add(bead, pearl, pattern=-.12 * (np.sin(rings * 2.3) > .55), gloss=.6)
    ic.spark([(5, 25), (4, 26), (5, 26), (6, 26), (5, 27)], 'fff6d0')
    return ic


@icon()
def moss_horn():
    ic = Icon(20)
    horn, moss = tones('48412f', 'a59d74', 'f0ead0'), tones('26361c', '64833a', 'bfd377')
    beam = tube([(10, 27), (7, 16), (13, 7), (25, 4)], [4.8, 4.4, 3.1, .5])
    ic.add(beam, horn, pattern=-.17 * (np.sin(beam.along * 48) > .45), gloss=.2)
    for x, y, rx, ry, turn in ((8.5, 24.5, 5.4, 3.4, 20), (6.2, 16.5, 2.6, 3.8, 0), (11.6, 9, 3, 2, -40)):
        ic.add(rough(ellipse(x, y, rx, ry, turn), .9, 1.3, int(x)), moss, pattern=.16 * noise(1.1, 5))
    ic.add(tube([(12, 27), (17, 26), (19, 22)], [1, .8, .5]), moss)
    ic.add(ellipse(19.5, 21, 1.8, 1.8), tones('6d5a2a', 'cdb45a', 'fff3b8'))
    return ic


@icon()
def winter_underfur():
    ic = Icon(21)
    wool = tones('8d8872', 'e0dccb', 'ffffff')
    fluff(ic, [(6, 9), (12, 4.5), (20, 5), (26.5, 10), (28, 18), (24, 25.5), (16, 28), (8, 26), (4, 18)], wool, 4)
    for curl in ([(9, 13), (12, 10), (16, 12), (15, 15.5)], [(18, 20), (22, 18), (24, 14), (21, 11)], [(8, 21), (12, 23.5), (16, 21)]):
        ic.carve(curl, 2, 1, straight=False)
    for wisp in ([(5, 11), (2.5, 7.5)], [(26, 9), (28.5, 5)], [(23, 26), (26.5, 29)], [(9, 26), (6.5, 29)]):
        ic.add(tube(wisp, [1.3, .4]), wool)
    return ic


@icon()
def waterproof_otter_fur():
    ic = Icon(22)
    fur = tones('1d3340', '5b7f8e', 'cfe6e8')
    pelt = rough(polygon([(6, 5), (13, 7), (21, 4), (27, 7), (25, 15), (28, 24), (20, 26.5), (14, 28), (5, 25.5), (7, 16)], 4, True), 1.3, 1.1, 3)
    strands = np.sin(X * 2.6 + 1.6 * np.sin(Y * .5) + noise(4, 2))
    ic.add(pelt, fur, value=.5 + .12 * strands + .24 * np.exp(-((X - 12 - Y * .12) / 2.6)**2) - .012 * (X - 16) - .008 * (Y - 16))
    ic.flat([(20, 26.5), (25, 24), (28, 24), (24.5, 28)], tones('5a4338', 'a97f66', 'ecc7a4'), 4)
    for x, y in ((20, 11), (23, 18), (17, 21)):
        ic.add(ellipse(x, y, 1.9, 2.3), tones('3f7f9b', '9ad4e0', 'ffffff'), gloss=.8)
    return ic


@icon()
def ice_boring_tooth():
    ic = Icon(23)
    tooth = tones('4a6b7d', 'b5d2d8', 'ffffff')
    long = tube([(21, 4.5), (13, 9), (8, 17), (7, 28)], [4.2, 4, 3.2, .6])
    ic.add(long, tooth, pattern=-.07 * (np.sin(long.along * 26) > .7), gloss=.6)
    short = tube([(26, 9), (20.5, 14), (17.5, 20), (17.5, 27)], [3.6, 3.4, 2.6, .6])
    ic.add(short, tooth, pattern=-.07 * (np.sin(short.along * 22) > .7), gloss=.6)
    gum = polygon([(17, 3), (23, 2), (29, 6), (29, 12), (24, 13), (18, 8)], 3, True)
    ic.add(gum, tones('4b2c38', '9a5d68', 'eab0a8'), pattern=.08 * noise(1.6, 3), gloss=.2)
    ic.spark([(12, 27), (11, 25), (23, 26)], 'd5f4f8')
    return ic


@icon()
def combspine_bone():
    ic = Icon(24)
    bone = tones('2f4d50', '86b0a9', 'eefbe8')
    spine = np.array([(6.5, 27), (6, 17), (12, 8), (24, 4.5)])
    path = curve(spine, 80)
    for k in (10, 21, 32, 43, 54, 65):
        x, y = path[k]
        ic.add(tube([(x, y), (x + 6.5, y + 3.5), (x + 9.5, y + 9.5 - k * .035)], [1.9, 1.5, .4]), bone, gloss=.2)
    beam = tube(spine, [2.6, 3.4, 3.2, 1.4])
    ic.add(beam, bone, pattern=-.15 * (np.sin(beam.along * 44) > .5), gloss=.2)
    return ic


@icon()
def reef_glow_gel():
    ic = Icon(25)
    gel = tones('1b5058', '56b3a8', 'defff0')
    ic.add(tube([(15, 8), (13, 4.5), (17, 2)], [2.2, 1.4, .8]), tones('1b4048', '3f8487', 'a2dccb'))
    drop = polygon([(16, 5.5), (22, 12), (26, 20), (22, 27.5), (15, 29), (8, 26.5), (5.5, 19), (10, 11.5)], 8, True)
    core = np.exp(-(((X - 16.5)**2 + (Y - 20)**2) / 26))
    ic.add(drop, gel, pattern=.42 * core - .1, gloss=.6)
    ic.add(ellipse(16.5, 20, 2.6, 2.6), tones('9fe6c8', 'eaffd8', 'ffffff'), value=.8, edge=False)
    ic.dots([(11, 23), (21, 23), (20, 15), (12, 17), (17, 26)], 'eafff2')
    ic.spark([(3, 12), (28, 13), (27, 28), (4, 28)], '9ff0d8')
    return ic


@icon()
def saltbill_crystal():
    ic = Icon(26)
    salt, beak = tones('8b775c', 'dccdab', 'fffef2'), tones('4d3723', 'a67d49', 'eccb87')
    ic.add(tube([(4, 25), (14, 25), (27, 21)], [4.4, 4.2, 2.6, .5]), beak, gloss=.35)
    ic.carve([(5, 26), (15, 26), (25, 22)], 2)
    for x, y, s in ((21, 15, 4.4), (8.5, 17, 4.2), (14.5, 11, 6)):
        ic.flat([(x - s, y - s * .5), (x, y), (x, y + s), (x - s, y + s * .5)], salt, 4, .05)
        ic.flat([(x, y), (x + s, y - s * .5), (x + s, y + s * .5), (x, y + s)], salt, 2, .05, edge=False)
        ic.flat([(x - s, y - s * .5), (x, y - s), (x + s, y - s * .5), (x, y)], salt, 6, .02, edge=False)
        ic.lighten([(x, y), (x, y + s - 1)], 2)
    ic.spark([(26, 5), (25, 6), (26, 6), (27, 6), (26, 7)], 'fffbe0')
    return ic


@icon()
def runner_toe_sheath():
    ic = Icon(27)
    horn, hollow = tones('43352a', '9d8562', 'f1ddb0'), tones('2a1d1a', '5d4334', '9a7757')
    ic.add(tube([(20, 9.5), (13, 13), (7.5, 20), (4.5, 28)], [7, 6.4, 4, .5]), horn,
           pattern=-.12 * (np.sin(np.hypot(X - 23, Y - 6) * 1.55) > .6), gloss=.4)
    ic.add(ellipse(21.5, 8.6, 5.2, 7, -48), horn, value=.8 - .02 * (X - 16))
    ic.add(ellipse(22, 8.6, 3.5, 5.2, -48), hollow, value=.12 + .05 * (Y - 5), edge=False)
    ic.carve([(12, 15), (8, 21), (6, 26)], 1)
    return ic


@icon()
def green_spotted_pad():
    ic = Icon(28)
    skin, toe = tones('26401f', '7a9a4a', 'e2eda0'), tones('3a5526', '9dba5f', 'f4f8c0')
    web = polygon([(16, 28), (8, 23), (3.5, 15), (9.5, 13.5), (11, 6), (16, 11), (21, 6), (22.5, 13.5), (28.5, 15), (24, 23)], 4)
    ic.add(web, skin, value=.5 - .012 * (X - 16) + .06 * noise(2, 3))
    for x, y in ((4.8, 14.5), (11.2, 6), (20.8, 6), (27.2, 14.5)):
        ic.add(tube([(16, 24), ((16 + x) / 2, (24 + y) / 2), (x, y)], [2.4, 1.6, 1.4]), toe)
        ic.add(ellipse(x, y, 3.4, 3.2), toe, pattern=-.1 * (np.sin(Y * 3.2) > .5), gloss=.25)
    ic.add(ellipse(16, 24, 5.4, 5), toe, gloss=.2)
    ic.dots([(14, 22), (18, 24), (15, 26), (17, 20), (13, 15), (19, 15), (8, 18), (23, 18), (4, 15), (11, 7), (21, 7), (27, 15), (13, 26)], '2c6a33')
    return ic


@icon()
def tree_gecko_scale():
    ic = Icon(29)
    skin = polygon([(4, 9), (10, 4.5), (18, 6), (26, 3.5), (28.5, 10), (26, 17), (28, 25), (20, 28.5), (13, 26), (6, 28), (3.5, 19)], 3, True)
    u, v = (X + Y) / 7.4, (X - Y) / 7.4 + .5
    du, dv = u - np.floor(u) - .5, v - np.floor(v) - .5
    rim = np.maximum(np.abs(du), np.abs(dv))
    tone = .64 - .5 * (du * .9 + dv * .25) - .34 * (rim > .4) + .1 * (np.floor(u) + np.floor(v)) % .2
    spots = noise(4.5, 6) > .38
    ic.add(rough(skin, .5, 1.6, 3), tones('22381d', '78a04e', 'e6f0ac'), value=tone, grain=.03)
    ic.add(rough(skin, .5, 1.6, 3).within(ellipse(9, 13, 3.8, 3)), tones('1d3f3a', '3f8a72', 'b4ecc4'), value=tone, grain=.03, edge=False)
    ic.add(rough(skin, .5, 1.6, 3).within(ellipse(21.5, 20, 4.2, 3.4)), tones('1d3f3a', '3f8a72', 'b4ecc4'), value=tone, grain=.03, edge=False)
    ic.add(polygon([(20, 28.5), (22, 22.5), (28, 25), (25, 28.4)], 2, True), tones('6c6a4c', 'c2bd92', 'f6f2d2'))
    return ic


@icon()
def reed_parasol_membrane():
    ic = Icon(30)
    skin = tones('27472f', '78a564', 'e3f0b0')
    ic.add(tube([(16, 17), (17, 24), (14.5, 29.5)], [1.4, 1.1, .8]), tones('4d4a24', '938b47', 'dcd28a'))
    angle = np.arctan2(Y - 14.5, X - 16)
    rim = 1 + .06 * np.cos(angle * 9)
    disc = ellipse(16, 14.5, 13.2, 10.4)
    disc.inside = (rim - np.hypot((X - 16) / 13.2, (Y - 14.5) / 10.4)) * 10.4
    ribs = np.cos(angle * 9)
    ic.add(disc, skin, value=.52 + .16 * np.clip(ribs, -1, 1) - .014 * (X - 16) - .02 * (Y - 14) + .05 * noise(2, 2))
    for k in range(9):
        a = 2 * np.pi * (k + .5) / 9
        ic.carve([(16 + 2 * np.cos(a), 14.5 + 1.6 * np.sin(a)), (16 + 12 * np.cos(a), 14.5 + 9.4 * np.sin(a))], 1, 0)
    ic.add(ellipse(16, 14, 2.4, 1.9), tones('6b6a2c', 'bdb65a', 'fdf6b6'), gloss=.3)
    for x, y in ((9.5, 11), (22, 17)):
        ic.add(ellipse(x, y, 1.7, 1.5), tones('4e93a0', 'a8dde0', 'ffffff'), gloss=.8)
    return ic


@icon()
def fen_frog_gel():
    ic = Icon(31)
    leaf, gel = tones('1f3a22', '4f7d3f', 'a9cf77'), tones('35602f', '8fbc6c', 'f8ffd6')
    ic.add(polygon([(2.5, 24), (9, 19.5), (21, 19), (29.5, 23), (24, 28), (12, 29)], 3, True), leaf)
    ic.carve([(4, 24), (16, 26.5), (28, 23.5)], 2)
    lump = polygon([(11, 6), (17, 4), (22.5, 7), (25.5, 13), (27, 20), (23, 24.5), (19.5, 23.5), (17, 27), (13.5, 24), (8, 24.5), (4.5, 19), (6, 11)], 6, True)
    ic.add(lump, gel, value=.4 + .1 * noise(4, 2) + .3 * np.exp(-((X - 20)**2 + (Y - 19)**2) / 34) + .34 * np.exp(-((X - 10.5)**2 + (Y - 10.5)**2) / 9) - .1 * (lump.inside < 1.3))
    for x, y, r in ((13, 18, 2.6), (19.5, 11.5, 2), (21, 19, 1.7)):
        ic.add(ellipse(x, y, r, r), gel, value=np.where(np.hypot(X - x, Y - y) > r - 1, .84, .3), edge=False, grain=0)
        ic.dots([(int(x - r * .4), int(y - r * .4))], 'ffffff')
    return ic


@icon()
def ember_elytron():
    ic = Icon(32)
    shell, fire = tones('2b1418', '8e3f36', 'f0a681'), tones('b5360f', 'f98f2b', 'fff0a4')
    wing = tube([(19, 7.5), (19.5, 14), (15.5, 21.5), (8, 29)], [4.4, 7.4, 6.4, .6])
    ic.add(wing, shell, pattern=.05 * noise(2, 2), gloss=.5)
    ic.carve([(22.5, 9), (24, 15), (19.5, 22), (12.5, 27)], 2, straight=False)
    for crack in ([(17, 9), (15.5, 12), (18, 15), (15, 18), (15.5, 21), (11.5, 25)], [(18, 15), (21.5, 17), (20.5, 20)], [(15.5, 12), (13.5, 14.5)]):
        ic.add(tube(crack, [.7, .75, .6], straight=True), fire, value=.72 + .1 * noise(2, 4), grain=.12)
    ic.add(ellipse(19.5, 5.8, 4.6, 2.7, 8), tones('1d1013', '55282a', 'b8685a'), gloss=.4)
    ic.spark([(27, 24), (5, 17), (23, 27)], 'ffae4d')
    return ic


@icon()
def cooled_ember_core():
    ic = Icon(33)
    crust, fire = tones('1b1517', '4c3a38', 'a3857a'), tones('a82c0c', 'f58124', 'fff2a8')
    lump = polygon([(12, 4), (21, 3.5), (27.5, 10), (28, 20), (21, 28), (11, 28), (4, 21), (4.5, 11)], 7)
    ic.add(rough(lump, .5, 2.5, 2), crust, pattern=.08 * noise(2.4, 5))
    hollow = rough(polygon([(16, 8.5), (21.5, 13), (20.5, 20), (14.5, 23), (10, 18.5), (10.5, 12)], 3), .5, 2, 6)
    ic.add(hollow, fire, value=.15 + .24 * np.clip(hollow.inside, 0, 4), edge=True)
    for crack in ([(21, 13), (25, 11)], [(20, 20), (23, 25)], [(11, 12), (8, 7)], [(10, 18), (6, 20)], [(14, 23), (13, 27)]):
        ic.ink(crack, 'f07a2a')
    return ic


@icon()
def rift_echo_bone():
    ic = Icon(34)
    bone, gem = tones('4a3a5a', 'b59fc4', 'f8effa'), tones('45207a', 'a064df', 'f5dcff')
    ring = ellipse(13, 19.5, 9.6, 8.6, -20).minus(ellipse(13.5, 20, 5, 4.2, -20))
    ring.height = np.sqrt(np.clip(6 - (np.abs(np.hypot((X - 13) / 7.3, (Y - 19.7) / 6.4) - 1) * 6.6)**2, 0, None))
    ic.add(ring, bone, gloss=.25)
    ic.add(tube([(18.5, 14), (22, 9), (26, 5)], [2.9, 2, 2.4]), bone, gloss=.25)
    ic.add(ellipse(26, 5, 3.2, 2.6, 40), bone, gloss=.3)
    crystal(ic, (10, 27), (4, 19), 2.4, gem)
    crystal(ic, (11, 27.5), (11, 15), 2.6, gem)
    crystal(ic, (14, 28), (19.5, 21), 2.2, gem)
    ic.spark([(16, 4), (15, 5), (16, 5), (17, 5), (16, 6)], 'd9b4ff')
    return ic


@icon()
def crystal_belly_down():
    ic = Icon(35)
    down, gem = tones('58436e', 'bfa5d2', 'fdf6ff'), tones('3f1c70', '9b5fe0', 'f6e4ff')
    fluff(ic, [(5, 11), (12, 6), (20, 5.5), (26.5, 10), (28, 18), (23, 26), (15, 28), (7, 25), (3.5, 18)], down, 7)
    for curl in ([(7, 13), (10, 9.5), (14, 11), (13, 14.5)], [(8, 19), (11, 23), (15, 22)], [(17, 9), (21, 9.5), (22.5, 13)]):
        ic.carve(curl, 2, 1, straight=False)
    for foot, tip in (((21, 26), (18, 17)), ((23, 25), (24.5, 14.5)), ((25, 26), (29.5, 19.5))):
        crystal(ic, foot, tip, 2, gem)
    for wisp in ([(5, 23), (2.5, 27)], [(7, 9), (4, 5.5)], [(12, 27), (10.5, 30)]):
        ic.add(tube(wisp, [1.3, .4]), down)
    ic.spark([(26, 4), (25, 5), (26, 5), (27, 5), (26, 6)], 'ecd2ff')
    return ic


@icon()
def stonebank_plume():
    white, grey = tones('6a7c86', 'cfdadd', 'ffffff'), tones('5b5340', 'a99a78', 'efe4c0')
    dark = lambda v: -.45 * (v.along > .8) - .2 * ((v.along > .7) & (v.along <= .8))
    return feather(Icon(36), [(5, 28), (11, 20), (19, 11), (27.5, 3.5)], [.5, 2, 4.6, 5, 4, .5], white, grey, dark,
                   [(10, 13, 1.2, -78), (22, 17, 1.1, 5)])


@icon()
def heron_sinew():
    ic = Icon(37)
    sinew = tones('6d6253', 'd3cab6', 'ffffff')
    for i, start in enumerate((4.5, 8.2, 12)):
        sway = (-1.8, 1.2, 2)[i]
        strand = tube([(start, 3 + i), (start + 4 + sway, 10), (14 + i * 2, 16), (18.5 + i * 2.4 - sway, 22), (20 + i * 3.6, 29 - i * 1.6)], [1, 2.1, 1.8, 2.1, .9])
        ic.add(strand, sinew, pattern=.1 * np.sin(strand.across * 5 + strand.along * 16), gloss=.35)
    loop = tube([(17, 14.5), (23, 8), (28, 11), (25, 16.5), (18, 17)], [1.6, 1.9, 1.9, 1.8, 1.5])
    ic.add(loop, sinew, gloss=.35)
    band = tube([(11.6, 18.6), (15.8, 17), (19.6, 13)], [2.1, 2.3, 2.1])
    ic.add(band, tones('4d3524', '96693f', 'e0b77c'), pattern=-.16 * (np.sin(band.along * 24) > 0), gloss=.2)
    return ic


@icon()
def pine_crested_plume():
    ic = Icon(38)
    green, shaft = tones('143a30', '3f9268', 'cdf2a8'), tones('5a3a1e', 'c08a44', 'ffe6a0')
    gold = tones('5c3514', 'c98434', 'ffe49a')
    spine = [(4.5, 28.5), (8, 20), (14, 12.5), (24.5, 6.5)]
    widths = [.5, 2.8, 4.6, 5.8, 3.4]
    feather(ic, spine, widths, green, shaft)
    vane = tube(spine, widths)
    for at in (.24, .4, .56, .72):
        stripe = tube(spine, widths)
        stripe.inside = np.minimum(vane.inside, .8 - np.abs(vane.along - at - .035 * np.abs(vane.across)) * 34)
        ic.add(stripe, gold, value=.62 - .16 * vane.across, edge=False)
    ic.add(tube(spine, [.75, .7, .5, .2]), shaft, value=np.full(X.shape, .85), edge=False)
    ic.add(ellipse(24.4, 7, 3.6, 3.2, -30), gold, value=.78 - .03 * (X - 24), edge=False)
    ic.add(ellipse(24.6, 7, 2, 1.8, -30), tones('142a52', '2f66a5', '9fd8f0'), value=.62 - .12 * (X - 24), edge=False)
    for stray in ([(8.5, 23), (12.5, 25)], [(11, 21), (15.5, 22)]):
        ic.add(tube(stray, [1.1, .4]), green)
    return ic


@icon()
def resin_gizzard_grit():
    ic = Icon(39)
    resin = tones('5a3410', 'c58729', 'fff0a0')
    ic.add(polygon([(3.5, 22), (8, 15), (16, 11.5), (24, 15), (29, 22), (24, 27.5), (8, 27.5)], 5, True), resin, gloss=.3)
    for x, y, r, color in ((10, 19, 3.8, '7f9b74'), (21.5, 19.5, 4, '8f8f86'), (15.5, 13, 4.3, '5f8c6c'),
                           (15.8, 21.6, 3.8, 'a98a62'), (24.6, 24.2, 2.6, '6c9b78'), (6.8, 24.4, 2.6, '9a9384')):
        ic.add(rough(ellipse(x, y, r, r * .86, x * 9), .5, 2, int(y)), around(color, 1.1), pattern=.06 * noise(1.5, int(x)), gloss=.25)
    ic.add(tube([(19, 9), (22, 7), (23, 4)], [1.3, 1, .4]), resin, gloss=.5)
    ic.dots([(12, 25), (18, 26), (20, 14)], 'fff6c0')
    return ic


# --- folded ridge --------------------------------------------------------------------------

@icon()
def moss_lantern_wick():
    ic = Icon(40)
    moss, flame = tones('27361d', '6f8a45', 'd3e08c'), tones('d98a2c', 'ffe07a', 'fffdf0')
    ic.add(tube([(8, 29), (10, 23), (15, 17)], [1.6, 2.2, 2.6]), WOOD)
    for tip, width in (((5, 17), 2.2), ((8, 11), 2.4), ((25, 20), 2.2), ((26, 13), 2.2), ((13, 24), 1.8)):
        limb = tube([(15, 20), ((15 + tip[0]) / 2, (20 + tip[1]) / 2 + 1), tip], [width, width, .4])
        ic.add(limb, moss, pattern=.12 * np.sin(limb.along * 30))
    bud = polygon([(17.5, 2.5), (22, 9), (21.5, 16), (16.5, 19.5), (12, 15.5), (13, 9)], 4, True)
    ic.add(bud, flame, value=.36 + .16 * np.clip(bud.inside, 0, 4))
    for blade in ([(12, 20), (10.5, 14), (13, 9)], [(21, 20), (23.5, 14), (21, 9.5)], [(16.5, 22), (16.5, 18), (17, 14.5)]):
        limb = tube(blade, [2.4, 1.9, .4])
        ic.add(limb, moss, pattern=.1 * np.sin(limb.along * 24))
    ic.spark([(26, 5), (8, 5), (27, 9), (10, 8)], 'ffe9a0')
    return ic


@icon()
def layered_rock_fin():
    ic = Icon(41)
    rock, seam = tones('26343a', '6d8186', 'c9d6d0'), tones('6b4f2c', 'b89a62', 'f0dca0')
    fin = polygon([(3.5, 27.5), (6, 19), (13, 12), (21, 6.5), (28, 2.5), (28.5, 9), (25, 13), (26, 17), (20, 19), (20.5, 23), (13, 24), (11, 28)], 3)
    layer = (X * .62 + Y) / 3.1 + .28 * noise(4, 3)
    ic.add(rough(fin, .4, 1.6, 4), rock, pattern=.2 * (np.mod(layer, 1) - .5))
    for offset in (22.5, 28.8):
        ic.ink([(4, offset + 1), (16, offset - 9), (28, offset - 17)], 'b89a62')
    for ray in ([(6, 25), (16, 15), (27, 5)], [(10, 26), (18, 20), (25, 14)]):
        ic.carve(ray, 1, 1)
    ic.add(ellipse(6, 26, 3.4, 2.6, -40), seam, pattern=.08 * noise(1.4, 6))
    return ic


# --- wilderness and legacy roster ----------------------------------------------------------

@icon()
def redplate_scale():
    ic = Icon(42)
    red, iron = tones('4a1a18', 'b9573b', 'fbcaa0'), tones('1b1e24', '4b5058', 'a9b2b4')
    for y, half in ((19, 8.4), (11.5, 11), (4.5, 12.4)):
        tip = y + 10.5
        ic.add(polygon([(16 - half - 1.2, y - 1), (16 + half + 1.2, y - 1), (16 + half, y + 5.4), (16, tip + 1.4), (16 - half, y + 5.4)], 2), iron)
        band = polygon([(16 - half, y - .6), (16 + half, y - .6), (16 + half - 1.2, y + 4.4), (16, tip - .8), (16 - half + 1.2, y + 4.4)], 3.4)
        ic.add(band, red, gloss=.35, pattern=.05 * noise(2, int(y)))
        ic.lighten([(16, y + 1), (16, tip - 2)], 1)
        ic.carve([(17, y + 1), (17, tip - 2.6)], 1, 0)
        ic.dots([(int(16 - half + 2), int(y + 1)), (int(16 + half - 3), int(y + 1))], 'e8c78e')
    return ic


@icon()
def thorn_bone():
    ic = Icon(43)
    vine = tones('27301b', '66773f', 'c9d58c')
    for x, y, dx, dy in ((12, 17, -6, -5), (17, 21, 6, 4), (18, 11, -4, -6), (22, 15, 6, 3), (13, 23, 3, 6)):
        ic.add(tube([(x, y), (x + dx * .6, y + dy * .5), (x + dx, y + dy)], [2, 1.3, .3]), vine, gloss=.2)
    shaft = tube([(7, 25), (15.5, 17), (25, 7)], [3, 2.5, 3])
    for x, y, r in ((4.8, 23.5, 3), (8.6, 27.4, 3), (23.4, 4.4, 3), (27.4, 8.4, 3)):
        ic.add(ellipse(x, y, r, r), BONE, gloss=.3)
    ic.add(shaft, BONE, gloss=.2)
    wrap = tube([(10, 19), (14, 21.5), (15, 15), (20, 16), (20, 10), (24, 12)], [1.1, 1.2, 1.1])
    ic.add(wrap, vine, pattern=.1 * np.sin(wrap.along * 40))
    return ic


@icon()
def frost_plume():
    ic = Icon(44)
    ice, shaft, gem = tones('2c4a78', '7fb0d0', 'f2ffff'), tones('54708c', 'c3dbe8', 'ffffff'), tones('3f86b0', 'aee6f2', 'ffffff')
    bars = lambda v: -.22 * (np.sin(v.along * 27 + np.abs(v.across) * 1.6) > .5) + .12 * (np.abs(v.across) > .8)
    feather(ic, [(4, 28.5), (9, 20), (17, 11.5), (26, 4)], [.5, 2.8, 5.4, 5.2, 3.2, .4], ice, shaft, bars,
            [(8.6, 15.6, 1.4, -75), (20, 18, 1.3, 15), (14.5, 9, 1.1, -70)])
    for foot, tip in (((23, 10), (28.5, 12.5)), ((11, 21), (15, 25)), ((13, 13), (8.5, 10))):
        crystal(ic, foot, tip, 1.5, gem)
    ic.spark([(5, 7), (4, 8), (5, 8), (6, 8), (5, 9), (26, 24), (25, 25), (26, 25), (27, 25), (26, 26)], 'dcf8ff')
    return ic


@icon()
def lantern_spore():
    ic = Icon(45)
    cap, glow = tones('10322f', '2f7168', 'a5dcb9'), tones('9a4d14', 'f5a93c', 'fff6bd')
    ic.add(tube([(16, 8), (17, 4), (21, 2.5)], [1.7, 1.2, 1]), cap)
    sac = polygon([(16, 9), (23.5, 13), (25, 20), (21, 26.5), (16, 28), (11, 26.5), (7, 20), (8.5, 13)], 8, True)
    ribs = np.abs(np.sin((X - 16) / np.maximum(np.sqrt(np.clip(1 - ((Y - 19) / 10)**2, .05, 1)) * 9.5, 1) * 4.6))
    ic.add(sac, glow, value=.92 - .05 * np.hypot((X - 15) * .8, Y - 19) - .24 * (ribs > .94))
    hood = polygon([(3.5, 14.5), (6.5, 9), (12, 5.8), (20, 5.8), (25.5, 9), (28.5, 14.5), (24, 13.6), (20.5, 15.6), (16, 13.8), (11.5, 15.6), (8, 13.6)], 4, True)
    ic.add(hood, cap, pattern=.06 * noise(2, 2), gloss=.3)
    ic.dots([(9, 10), (14, 8), (20, 9), (23, 11)], 'd8f0a8')
    ic.add(ellipse(16, 28, 3.2, 1.6), cap)
    ic.spark([(3, 21), (28, 20), (4, 27), (27, 27), (29, 24)], 'ffd36a')
    return ic


def heap(ic, ramp, seed, grain=.13):
    pile = polygon([(2.5, 25.5), (8, 19), (13, 13.5), (17, 12), (22, 17), (29.5, 25.5), (24, 29), (8, 29)], 6, True)
    return ic.add(rough(pile, .6, 1.4, seed), ramp, pattern=.12 * noise(1.1, seed), grain=grain)


@icon()
def reaver_grit():
    ic = Icon(46)
    heap(ic, tones('141d2f', '3f5674', 'a9c1cf'), 3)
    blade = tones('3a4a5a', '9fb2bd', 'ffffff')
    for foot, tip, width in (((10, 23), (6, 12), 1.8), ((18, 21), (21, 4), 2.3), ((23, 24), (28, 15), 1.7)):
        crystal(ic, foot, tip, width, blade, 6, 2)
    ic.dots([(12, 20), (15, 25), (20, 26), (8, 26)], 'd4573a')
    ic.dots([(17, 17), (14, 22), (24, 26), (6, 25)], 'd6b063')
    ic.spark([(12, 5), (11, 6), (12, 6), (13, 6), (12, 7)], 'f4e2a8')
    return ic


@icon()
def talisman_ash():
    ic = Icon(47)
    slip = polygon([(15, 3), (24.5, 5), (21.5, 20), (11.5, 18), (13.5, 11), (12.5, 8.5)], 1)
    ic.add(slip, PAPER, value=.74 + .06 * noise(2, 3) - .01 * (Y - 5))
    for line in ([(18, 6.5), (17, 11)], [(15.5, 8.5), (20.5, 9.5)], [(18, 11), (15, 14)], [(18.5, 12), (20.5, 14)]):
        ic.ink(line, 'b03a26')
    ic.ink([(15.5, 3.5), (13.8, 7), (14.4, 11), (12.6, 15)], '3b2a24')
    heap(ic, tones('3a3634', '9c9184', 'efe6d2'), 5)
    ic.dots([(9, 24), (14, 20), (19, 25), (23, 23), (12, 27)], 'f0722c')
    ic.dots([(10, 24), (18, 21), (22, 26)], '2c2826')
    ic.spark([(27, 13), (8, 11), (26, 9), (6, 15)], 'f79a45')
    return ic


def gem_chunk(ic, ramp, seed=2):
    ring = np.array([(16, 2.5), (24.5, 6.5), (28.5, 15), (24, 25), (15.5, 29.5), (7, 25), (3.5, 15.5), (8, 6.5)])
    core = np.array([(16, 9), (21, 11), (22.5, 16), (20.5, 21), (16, 23.5), (11.5, 21), (9.5, 16), (11, 11)])
    ic.flat(ring, ramp, 3)
    for k, tone in enumerate((4, 3, 1, 0, 1, 2, 4, 6)):
        j = (k + 1) % 8
        ic.flat([ring[k], ring[j], core[j], core[k]], ramp, tone, .07, edge=False)
    return core


@icon()
def sword_spirit_core():
    ic = Icon(48)
    core = gem_chunk(ic, tones('3a5a66', '93b9b6', 'f0fff2'))
    ic.flat(core, tones('0f3a40', '2f7d78', '9fe6c8'), 1, .08)
    glow = tones('58c0a0', 'c8ffe0', 'ffffff')
    ic.flat([(16, 5.5), (17.9, 9), (17.4, 18.5), (14.6, 18.5), (14.1, 9)], glow, 6, .02)
    ic.flat([(16, 7), (17.9, 9), (17.4, 18.5), (16, 18.5)], glow, 3, .03, edge=False)
    ic.add(tube([(11.6, 19), (16, 20), (20.4, 19)], [1, 1.2, 1]), GOLD, edge=False)
    ic.add(tube([(16, 20.5), (16, 25)], [1, 1]), GOLD, edge=False)
    ic.spark([(27, 4), (26, 5), (27, 5), (28, 5), (27, 6)], 'd6ffec')
    return ic


@icon()
def stele_stone_heart():
    ic = Icon(49)
    stone, rune = tones('313a37', '7e8a7b', 'dfe5c8'), 'dff58e'
    lump = polygon([(10, 4.5), (15.5, 7.5), (21.5, 4), (28, 9), (28, 17), (22, 24), (15.5, 29.5), (8.5, 23.5), (3.5, 16), (4.5, 8)], 6)
    ic.add(rough(lump, .5, 2, 4), stone, pattern=.09 * noise(1.8, 6))
    ic.add(rough(ellipse(16, 16, 7.4, 7.6), .3, 2, 3), tones('1d2a26', '4d6350', '9fb482'), value=.3 + .05 * noise(2, 5))
    for line in ([(11.5, 13.5), (20.5, 13.5)], [(15.5, 10.5), (15.5, 21.5)], [(11.5, 17.5), (11.5, 21.5), (20.5, 21.5), (20.5, 17.5)]):
        ic.ink(line, rune)
    ic.carve([(24, 8), (22.5, 11), (25.5, 15)], 2)
    ic.carve([(6, 10), (8, 12)], 2)
    ic.add(rough(ellipse(7.4, 21.4, 3, 1.8, 40), .5, 1.2, 2), tones('2a3a1f', '6d8c44', 'c4d884'))
    ic.spark([(29, 25), (3, 26), (28, 28)], 'e6f7a8')
    return ic


@icon()
def ember_cinnabar():
    ic = Icon(50)
    red, hot = tones('5a1210', 'd9432a', 'ffc58a'), tones('b8430f', 'ffab3d', 'fffbd2')
    ic.add(rough(polygon([(3, 24), (9, 20), (23, 20), (29, 24), (23, 29), (9, 29)], 3, True), .5, 1.6, 2), tones('241a1b', '574644', 'a8938a'))
    for foot, tip, width, ramp in (((9, 24), (4.5, 13), 2.8, red), ((23.5, 24), (28, 11.5), 2.8, red), ((12.5, 25), (11, 6), 3.4, red),
                                   ((20.5, 25), (22, 7.5), 3.1, red), ((16.5, 26.5), (16.5, 11), 3.2, hot)):
        crystal(ic, foot, tip, width, ramp)
    ic.dots([(7, 26), (12, 27), (22, 27), (26, 25)], 'ff9a3a')
    ic.spark([(16, 4), (8, 5), (25, 5), (28, 7), (5, 9)], 'ffc25a')
    return ic


def scroll(ic, face, rod, trim, unroll=22.5):
    # A hanging sheet between two rolled ends.
    ic.flat([(6.5, 6), (25.5, 6), (25.5, unroll + 3), (6.5, unroll + 3)], face, 4, .05)
    for y in (5.5, unroll + 3.5):
        ic.add(tube([(5, y), (27, y)], [2.5, 2.5]), face)
        for x in (3.8, 28.2):
            ic.add(ellipse(x, y, 1.8, 2.3), rod, gloss=.4)
        ic.ink([(7.5, y), (7.5, y + 1)], trim)
        ic.ink([(24.5, y), (24.5, y + 1)], trim)
    return ic


@icon()
def sword_rubbing():
    ic = scroll(Icon(51), PAPER, WOOD, '9c3a2c')
    ic.flat([(8.6, 9), (23.4, 9), (23.4, 23), (8.6, 23)], tones('15181c', '2e353b', '6d7a80'), 2, .12)
    for start, end, r in (((11, 21), (21.5, 10.5), 1.1), ((10.5, 15), (15.5, 10.5), .7), ((16, 21.5), (22, 16), .7)):
        ic.add(tube([start, end], [.2, r, .2]), PAPER, value=.95, edge=False)
    ic.flat([(20, 20), (22.4, 20), (22.4, 22.4), (20, 22.4)], tones('7a1f18', 'bd3a2a', 'e88a6a'), 4, edge=False)
    return ic


@icon()
def mountain_rubbing():
    ic = scroll(Icon(52), PAPER, STEEL, '4b5d53')
    dark = tones('15181c', '323a39', '77837b')
    ic.flat([(8.6, 9), (23.4, 9), (23.4, 23), (8.6, 23)], dark, 2, .12)
    ic.flat([(9.5, 20.5), (13, 13.5), (15, 16.5), (18, 10), (22.6, 20.5)], PAPER, 5, .06, edge=False)
    ic.flat([(18, 10), (22.6, 20.5), (18.6, 20.5), (17.4, 15)], PAPER, 2, .06, edge=False)
    ic.flat([(13, 13.5), (15, 16.5), (14.4, 20.5), (13, 17)], PAPER, 2, .06, edge=False)
    ic.ink([(10.5, 22), (21.5, 22)], 'd8caa0')
    ic.flat([(20.6, 10), (22.6, 10), (22.6, 12), (20.6, 12)], tones('7a1f18', 'bd3a2a', 'e88a6a'), 4, edge=False)
    return ic


@icon()
def watermarked_silk():
    ic = Icon(53)
    silk, rod = tones('2d6270', '8cc6cb', 'f3fffa'), tones('16303f', '3d6a7d', 'a5d0d2')
    sheet = polygon([(8, 5.5), (27, 8.5), (25.5, 15), (28, 22), (25, 28), (17, 26), (8, 27.5), (9.5, 17)], 2, True)
    folds = np.sin(X * .62 + 1.1 * np.sin(Y * .3))
    ic.add(sheet, silk, value=.62 + .13 * folds)
    for y in (12, 16.5, 21):
        ic.ink([(10.5, y), (13.5, y - 1.4), (17, y + .4), (20.5, y - 1), (24.5, y + .6)], '3f8b98', straight=False)
        ic.ink([(11.5, y + 1.2), (14.5, y), (17.5, y + 1.6), (21, y + .4), (23.5, y + 1.6)], 'f7fffb', straight=False)
    roll = tube([(6.5, 6), (6.8, 27)], [3.4, 3.4])
    ic.add(roll, silk, pattern=-.12 * (np.abs(roll.across - .35) < .12), gloss=.3)
    for y in (3.6, 28.6):
        ic.add(ellipse(6.6, y, 2.4, 1.6), rod, gloss=.4)
    ic.add(tube([(3.6, 16.5), (10, 16.8)], [1.1, 1.1]), tones('6b2a2a', 'b85a4a', 'f0b090'))
    return ic


# --- spirit fires --------------------------------------------------------------------------

def flame(ic, ramp, outline, heart=(16, 22), size=1.):
    body = polygon(outline, 6, True)
    core = np.hypot((X - heart[0]) * 1.15, (Y - heart[1]) * .72)
    tongue = .09 * np.sin(X * .9 + Y * .55 + noise(5, 4) * 2)
    ic.add(body, ramp, value=np.clip(.98 - core * .078 / size + tongue, .02, .99) * np.clip(.35 + body.inside * .4, 0, 1), grain=.03)
    return ic


FLAME = [(17, 2.5), (19, 9), (22, 12), (25, 7.5), (27.5, 15), (27, 22), (22.5, 28), (16, 29.5), (9.5, 28), (5, 22), (5, 14.5), (8.5, 8.5), (10.5, 14), (13.5, 10)]


@icon()
def beast_fire_seed():
    ic = flame(Icon(54), tones('6e0f14', 'e8492c', 'ffd58a'), FLAME)
    for side in (-1, 1):
        ic.add(tube([(16 + side * 5, 17), (16 + side * 9.5, 14), (16 + side * 10, 8)], [1.7, 1.3, .3]), tones('2b0a10', '7a1c1c', 'ff9a5a'), edge=False)
        ic.flat([(16 + side * 2, 21.5), (16 + side * 5.4, 19), (16 + side * 5, 22.6)], tones('fff0b0', 'fffbe0', 'ffffff'), 5)
    for x in (13.5, 16, 18.5):
        ic.flat([(x - 1, 25), (x + 1, 25), (x, 27.6)], tones('fff0b0', 'fffbe0', 'ffffff'), 5)
    ic.spark([(3, 9), (28, 4), (12, 4), (29, 11)], 'ff8a4a')
    return ic


@icon()
def earth_fire_seed():
    ic = flame(Icon(55), tones('8a2408', 'f58322', 'fff3a6'), [(x, y - 1.5) for x, y in FLAME], (16, 19.5))
    rock = tones('1f1715', '574239', 'ab8a72')
    for x, y, rx, ry in ((7, 26.5, 4.4, 3), (25, 26.5, 4.4, 3), (16, 27.6, 6, 2.6)):
        ic.add(rough(ellipse(x, y, rx, ry), .6, 1.6, int(x)), rock, pattern=.07 * noise(1.4, 3))
    ic.dots([(6, 27), (12, 28), (15, 27), (19, 28), (25, 27)], 'ff9a30')
    ic.spark([(4, 7), (29, 5), (12, 4)], 'ffc060')
    return ic


@icon()
def cold_fire_seed():
    ic = flame(Icon(56), tones('123f63', '3fb2cc', 'f4ffff'), FLAME)
    ice = tones('2f7fa6', 'a5e6f2', 'ffffff')
    for foot, tip in (((7, 28), (3, 20)), ((25, 28), (29, 20)), ((11, 29), (10, 22)), ((21.5, 29), (22.5, 22.5))):
        crystal(ic, foot, tip, 1.8, ice)
    ic.spark([(4, 6), (3, 7), (4, 7), (5, 7), (4, 8), (29, 3), (12, 4)], 'c9f6ff')
    return ic


@icon()
def samadhi_fire_seed():
    ic = Icon(57)
    gold = tones('a03e08', 'f9b233', 'fffde0')
    for outline, heart in (([(6.5, 8), (9.5, 14), (12, 20), (10, 27), (5, 24), (3, 17)], (8, 22)),
                           ([(25.5, 8), (29, 17), (27, 24), (22, 27), (20, 20), (22.5, 14)], (24, 22))):
        flame(ic, gold, outline, heart, .8)
    flame(ic, gold, [(16, 2.5), (19, 9), (22.5, 15), (23, 22), (19.5, 27.5), (16, 29), (12.5, 27.5), (9, 22), (9.5, 15), (13, 9)], (16, 22))
    ic.add(ellipse(16, 21.5, 2.6, 3.4), tones('e8641c', 'ffd05a', 'ffffff'), value=.28 + .1 * np.hypot(X - 16, Y - 21.5), edge=False)
    ic.spark([(3, 5), (2, 6), (3, 6), (4, 6), (3, 7), (28, 4), (27, 5), (28, 5), (29, 5), (28, 6)], 'fff0b0')
    return ic


@icon()
def thunder_fire_seed():
    ic = flame(Icon(58), tones('2c1a6e', '7f78f0', 'f2f0ff'), FLAME)
    bolt = tones('d8c860', 'fff6a8', 'ffffff')
    ic.flat([(18.5, 11), (11, 20.5), (15, 20.5), (12.5, 28), (21, 17.8), (16.8, 17.8), (20.5, 11)], bolt, 5)
    ic.spark([(4, 4), (3, 5), (4, 6), (3, 7), (2, 8), (28, 3), (29, 4), (28, 5), (29, 6), (30, 7), (29, 25), (30, 26), (29, 27)], 'cfc8ff')
    return ic


def fluff(ic, points, ramp, seed, streak=20):
    """A loose ball of down: soft light, short radial streaks and a ragged rim."""
    ball = polygon(points, 9, True)
    ball = rough(rough(ball, 1.5, 1.05, seed), .8, 2.6, seed + 1)
    angle, reach = np.arctan2(Y - 22, X - 16), np.hypot(X - 16, Y - 22)
    curl = np.sin(angle * streak + 2.2 * np.sin(reach * .55) + noise(3, seed))
    clump = noise(3.6, seed + 2)
    ic.add(ball, ramp, value=.66 + .1 * curl + .15 * clump - .012 * (X - 16) - .014 * (Y - 14) - .12 * (ball.inside < 1.2), grain=.04)
    return ic


# --- workshop parts ------------------------------------------------------------------------

def core(ic, frame, gem, stud):
    """A cut crystal held in a metal ring by four claws."""
    ring = polygon([(11, 3), (21, 3), (29, 11), (29, 21), (21, 29), (11, 29), (3, 21), (3, 11)], 3)
    ic.add(ring, frame, gloss=.3)
    outer = np.array([(12.4, 6.6), (19.6, 6.6), (25.4, 12.4), (25.4, 19.6), (19.6, 25.4), (12.4, 25.4), (6.6, 19.6), (6.6, 12.4)])
    inner = 16 + (outer - 16) * .48
    ic.flat(outer, gem, 3)
    for k, tone in enumerate((5, 3, 2, 1, 1, 2, 4, 5)):
        j = (k + 1) % 8
        ic.flat([outer[k], outer[j], inner[j], inner[k]], gem, tone, .05, edge=False)
    ic.flat(inner, gem, 5, .04, edge=False)
    ic.flat([inner[7], inner[0], inner[1], (16, 16)], gem, 6, 0, edge=False)
    for x, y in ((6.6, 6.6), (25.4, 6.6), (6.6, 25.4), (25.4, 25.4)):
        ic.add(ellipse(x, y, 2.5, 2.5), stud, gloss=.5)
    return ic


@icon()
def condensation_core():
    return core(Icon(60), tones('3f2a1c', '8b5f3a', 'e0b57c'), tones('9a4f16', 'eda246', 'fff4c0'), GOLD)


@icon()
def jade_condensation_core():
    return core(Icon(61), tones('20353a', '4d7678', 'b5d8d0'), tones('1b6d68', '6fd2c0', 'f4fffa'), tones('3c5a55', '9cc7b4', 'f5fff0'))


@icon()
def dormant_golem():
    ic = Icon(62)
    red, dark, jade = tones('4d1c1a', 'a34d3a', 'eba482'), tones('231a18', '4f3b31', '8f7058'), tones('1d3b34', '4b8a74', 'b4e6c4')
    wood = tones('55341f', 'ad8156', 'f0d09a')
    for side in (-1, 1):
        ic.add(tube([(16 + side * 3.4, 24), (16 + side * 4.6, 28.6)], [2.4, 2.6]), dark)
        ic.add(tube([(16 + side * 7.6, 16.5), (16 + side * 10.6, 21), (16 + side * 10, 25.4)], [2.4, 2, 2.6]), wood)
        ic.add(ellipse(16 + side * 7.8, 16.4, 3.2, 3), red, gloss=.2)
    ic.add(polygon([(9.5, 15), (22.5, 15), (23.5, 22), (20.5, 26), (11.5, 26), (8.5, 22)], 3.4), tones('3f2519', '86573c', 'd2a071'))
    ic.add(ellipse(16, 20, 3.4, 3.4), GOLD)
    ic.add(ellipse(16, 20, 2.1, 2.1), tones('14231f', '2c4c43', '6da38c'), value=.4, edge=False)
    ic.add(polygon([(8.5, 6), (23.5, 6), (24, 13), (21, 15.6), (11, 15.6), (8, 13)], 3), wood)
    ic.add(polygon([(6.5, 6.6), (10, 3), (16, 1.8), (22, 3), (25.5, 6.6), (22, 7.8), (10, 7.8)], 2.6), red, gloss=.2)
    for x in (11, 18):
        ic.flat([(x, 10), (x + 3.4, 10), (x + 3.4, 12.4), (x, 12.4)], dark, 0, 0, edge=False)
        ic.ink([(x + .4, 12.2), (x + 3, 12.2)], '5d9c86')
    ic.carve([(14, 14), (18, 14)], 2)
    ic.carve([(16, 8.4), (16, 9.6)], 1)
    return ic


@icon()
def golem_wand():
    ic = Icon(63)
    ic.add(tube([(4.5, 28), (13, 18.5), (19, 11.5)], [2.2, 1.7, 1.9]), WOOD, gloss=.2)
    for at in ((7.5, 24.6), (10.4, 21.4), (15.4, 15.8)):
        ic.add(tube([(at[0] - 1.6, at[1] - 1.5), (at[0] + 1.6, at[1] + 1.5)], [1, 1]), GOLD)
    for claw in ([(18, 13), (15.4, 7.5), (19.6, 2.6)], [(19, 13.4), (25.5, 15), (29.4, 10.4)]):
        ic.add(tube(claw, [2.2, 1.9, .5]), GOLD, gloss=.4)
    orb = ellipse(22.4, 8.6, 5, 5)
    ic.add(orb, tones('1c5a4c', '62b796', 'effff0'), gloss=.8)
    ic.add(ellipse(23.4, 9.8, 1.8, 1.8), tones('8be0b4', 'd8ffdf', 'ffffff'), value=.7, edge=False)
    ic.add(ellipse(4.6, 28, 2.2, 2.2), GOLD, gloss=.5)
    ic.spark([(28, 3), (27, 4), (28, 4), (29, 4), (28, 5), (13, 4)], 'c8ffd8')
    return ic


@icon()
def ningyuan_fertilizer():
    ic = Icon(64)
    cloth, jade = tones('54432a', 'b19a68', 'f2e2b0'), tones('163f35', '3f8a6c', 'b4eabc')
    ic.add(polygon([(10, 8), (8.5, 3.5), (13, 5), (16, 2.8), (19, 5), (23.5, 3.5), (22, 8)], 2.4, True), cloth)
    sack = polygon([(11, 9), (21, 9), (26.5, 16), (27, 24), (23, 28.6), (9, 28.6), (5, 24), (5.5, 16)], 8, True)
    ic.add(sack, cloth, pattern=.05 * np.sin(X * 2.6) * np.sin(Y * 2.6) + .06 * noise(3, 4))
    for fold in ([(12, 11), (9.5, 14), (8.5, 17)], [(20, 11), (22.5, 14), (23.6, 17)], [(16, 11), (16, 13.4)]):
        ic.carve(fold, 1, 1, straight=False)
    ic.add(tube([(10.5, 9), (16, 10), (21.5, 9)], [1.2, 1.2]), tones('5a2c1c', 'aa5b38', 'f0b080'))
    ic.add(ellipse(12.4, 20.4, 4.4, 2.5, 42), jade, gloss=.2)
    ic.add(ellipse(19.6, 19.4, 4.6, 2.6, -48), jade, gloss=.2)
    ic.add(tube([(16, 26.4), (16, 21), (17.4, 17.4)], [.8, .8, .5]), jade)
    return ic


@icon()
def sword_qi_pedestal():
    ic = Icon(65)
    stone, light = tones('1d3b39', '4f8076', 'c5e6cf'), tones('2fa9a4', 'a4f4e6', 'ffffff')
    ic.flat([(6, 26), (16, 23), (26, 26), (16, 29)], stone, 5, .05)
    ic.flat([(6, 26), (16, 29), (16, 31), (6, 28)], stone, 3, .05, edge=False)
    ic.flat([(16, 29), (26, 26), (26, 28), (16, 31)], stone, 1, .05, edge=False)
    ic.flat([(10, 24), (16, 22.2), (22, 24), (16, 25.8)], stone, 6, .03)
    ic.flat([(10, 24), (16, 25.8), (16, 27), (10, 25.2)], stone, 3, .03, edge=False)
    ic.flat([(16, 25.8), (22, 24), (22, 25.2), (16, 27)], stone, 1, .03, edge=False)
    back = tube([(10, 15), (16, 12.4), (22.4, 14), (22, 17)], [.9, .9])
    ic.add(back, GOLD, lift=-.15)
    ic.flat([(16, 1.6), (18.4, 5), (17.8, 16.4), (14.2, 16.4), (13.6, 5)], light, 5, .02)
    ic.flat([(16, 1.6), (18.4, 5), (17.8, 16.4), (16, 16.4)], light, 2, .03, edge=False)
    ic.add(tube([(11.4, 15.6), (13.4, 17.4), (18.6, 17.4), (20.6, 15.6)], [.8, 1.2, .8]), GOLD, gloss=.3)
    ic.add(tube([(16, 18), (16, 22)], [1, 1]), tones('16423f', '3f8c80', 'b8f0dc'))
    ic.add(ellipse(16, 22.4, 1.4, 1.2), GOLD)
    ic.add(tube([(10, 15), (9, 18.6), (15, 20.6), (22.6, 19.4), (25, 22)], [.9, 1, 1, .9, .4]), GOLD, gloss=.3)
    ic.spark([(8, 6), (7, 7), (8, 7), (9, 7), (8, 8), (25, 9), (24, 3), (6, 12)], 'c6fff0')
    return ic


# --- arrays and seals ----------------------------------------------------------------------

def array_stone(tone, tier):
    """A dressed stone with a lit diamond; each grade adds inlay."""
    ic = Icon(70 + tier)
    glow = '%02x%02x%02x' % ((197, 222, 174), (236, 214, 255), (255, 214, 178))[tier]
    body = around('%02x%02x%02x' % tuple(tone), 1.15)
    stone = polygon([(14, 2.5), (24, 6.5), (29, 18), (20, 29), (7, 26), (3, 13)], 5)
    ic.add(rough(stone, .35, 2.2, 3 + tier), body, pattern=.06 * noise(2.2, 5 + tier))
    if tier:
        for x, y in ((14, 4.6), (26.4, 18), (19, 27), (5, 13.4)):
            ic.add(ellipse(x, y, 2, 2), GOLD, gloss=.5)
    if tier == 2:
        for a, b in (((14, 4.6), (26.4, 18)), ((26.4, 18), (19, 27)), ((19, 27), (5, 13.4)), ((5, 13.4), (14, 4.6))):
            ic.ink([a, b], 'dca24a')
    face = polygon([(15.6, 7.6), (23.6, 15.4), (16.4, 23.6), (8.4, 15.8)], 2)
    ic.add(face, body, value=.17 + .04 * noise(2, 4))
    ic.ink([(15.6, 9), (22, 15.4), (16.4, 22), (10, 15.8), (15.6, 9)], glow)
    ic.ink([(16, 12.6), (18.8, 15.6), (16, 18.6), (13.2, 15.6), (16, 12.6)], glow)
    if tier:
        ic.ink([(16, 14.5), (16, 16.5)], 'ffffff')
    return ic


def loadout_slip():
    ic = Icon(74)
    jade = tones('1c4038', '4f9680', 'd2f5d4')
    ic.add(tube([(22, 25), (25, 26.5), (25.6, 29.4)], [.9, .8, 1.4]), tones('5c1f1c', 'b84a3c', 'f5a58a'))
    slip = polygon([(9, 3), (26.5, 6), (22.6, 27.5), (5, 24.4)], 2)
    ic.add(slip, jade, pattern=.05 * noise(3, 2), gloss=.2)
    for a, b in (((9, 3.4), (26.4, 6.4)), ((5.2, 23.8), (22.8, 27))):
        ic.add(tube([a, b], [1.7, 1.7]), GOLD, gloss=.3)
    for i in range(4):
        x = 11.6 + i * 3.4
        ic.ink([(x, 8.4 + i * .6), (x - 2.2, 20.6 + i * .6)], ('e9ffd8', '2f6a59')[i % 2])
    ic.dots([(11, 11), (17, 13), (16, 18)], 'ffffff')
    return ic


def seal_disc(color, paths):
    """A slate tablet with the disc's own mark raised in its colour."""
    ic = Icon(80)
    trim = around(color, 1.2)
    ic.add(tube([(16, 6), (13.6, 2.6), (18.4, 2.6), (16, 6)], [1, .9, .9, 1]), trim)
    tablet = [(10, 4.5), (22, 4.5), (26, 8.5), (26, 25.5), (22, 29.5), (10, 29.5), (6, 25.5), (6, 8.5)]
    ic.add(polygon(tablet, 2.4), trim, gloss=.25)
    slate = tones('161d1a', '39463f', '8a9a8c')
    inner = polygon([(11, 7), (21, 7), (23.6, 9.6), (23.6, 24.4), (21, 27), (11, 27), (8.4, 24.4), (8.4, 9.6)], 1)
    ic.add(inner, slate, value=.34 - .012 * (X - 16) - .008 * (Y - 16) + .05 * noise(2, 3), edge=False)
    scale = lambda p: (16 + (p[0] - 50) * .2, 17 + (p[1] - 50) * .21)
    for near, far in paths:
        near, far = scale(near), scale(far)
        if np.hypot(far[0] - near[0], far[1] - near[1]) > .1:
            ic.add(tube([near, far], [.95, .95], straight=True), trim, lift=.14, edge=False, grain=0)
    return ic


# --- ningyuan carpentry --------------------------------------------------------------------

NINGYUAN = tones('55432a', 'ae9763', 'f0dfa8')
NINGYUAN_JADE = tones('1d4238', '4d8370', 'b2dcc0')


def hull(ic):
    ic.add(tube([(25, 13), (28, 21), (29.6, 27)], [.9, .8, 1.7]), NINGYUAN)
    ic.add(polygon([(1.5, 13), (30.5, 13), (28.4, 20), (24, 25.4), (8, 25.4), (3.6, 20)], 4), NINGYUAN)
    ic.carve([(3, 17.5), (29, 17.5)], 2)
    ic.carve([(5, 21.5), (27, 21.5)], 2)
    ic.add(tube([(2.4, 15), (29.6, 15)], [1, 1]), NINGYUAN_JADE, edge=False)
    ic.add(polygon([(1, 11), (6, 8.4), (26, 8.4), (31, 11), (26, 14.2), (6, 14.2)], 1.6), NINGYUAN)
    ic.add(polygon([(4.6, 11.2), (8, 9.8), (24, 9.8), (27.4, 11.2), (24, 13), (8, 13)], 1), tones('2b2116', '58452b', '8a6f45'), value=.2 + .06 * (Y - 9), edge=False)
    return ic


@icon()
def ningyuan_boat():
    ic = hull(Icon(90))
    for x in (11, 20.5):
        ic.flat([(x - 1.6, 9.4), (x + 1.6, 9.4), (x + 1.6, 13.4), (x - 1.6, 13.4)], NINGYUAN, 5)
    ic.add(tube([(17, 5), (8.6, 16), (4.6, 23)], [.9, .9, .9]), NINGYUAN)
    ic.add(ellipse(4.4, 24.6, 2.2, 3.8, 30), NINGYUAN, gloss=.2)
    return ic


@icon()
def ningyuan_chest_boat():
    ic = hull(Icon(91))
    chest = tones('3b2716', '87602f', 'dcb06c')
    ic.flat([(9, 8), (21, 8), (21, 15), (9, 15)], chest, 3, .06)
    ic.flat([(21, 8), (24.6, 5.6), (24.6, 12.4), (21, 15)], chest, 1, .05, edge=False)
    ic.flat([(9, 8), (12.6, 3.4), (24.6, 3.4), (21, 8)], chest, 5, .06, edge=False)
    ic.flat([(21, 8), (24.6, 3.4), (24.6, 5.8)], chest, 2, 0, edge=False)
    ic.carve([(9.5, 9.8), (20.5, 9.8)], 2)
    ic.ink([(9.5, 14.4), (20.5, 14.4)], '4a3018')
    ic.flat([(13.6, 8.6), (16.4, 8.6), (16.4, 12), (13.6, 12)], GOLD, 5, edge=False)
    ic.ink([(15, 10.6), (15, 11.4)], '4a3018')
    return ic


def board(ic, top):
    ic.add(polygon([(2.5, top), (29.5, top), (29.5, top + 15), (2.5, top + 15)], 1.6), NINGYUAN,
           pattern=.07 * np.sin(Y * 1.1 + 1.4 * np.sin(X * .35)) + .05 * noise(3, 4))
    for y in (top + 5, top + 10):
        ic.carve([(3.5, y), (28.5, y)], 2)
    ic.add(tube([(3, top + 1.4), (29, top + 1.4)], [1.2, 1.2]), NINGYUAN_JADE, edge=False)
    for x in (5, 27):
        ic.add(ellipse(x, top + 7.6, 1.1, 1.1), GOLD, gloss=.4)
    return ic


@icon()
def ningyuan_sign():
    ic = Icon(92)
    ic.add(tube([(16, 17), (16, 29.6)], [2.2, 2.2]), tones('3f3120', '86704a', 'cdb67e'))
    return board(ic, 3.5)


@icon()
def ningyuan_hanging_sign():
    ic = Icon(93)
    iron = tones('4a4438', '9a8f74', 'ece2c2')
    ic.add(tube([(2, 3), (30, 3)], [1.7, 1.7]), tones('3f3120', '86704a', 'cdb67e'))
    for x in (7, 25):
        for y in (6.4, 9.6):
            link = ellipse(x, y, 1.9, 2.4)
            ic.add(link, iron)
            ic.ink([(x, y - .4), (x, y + .4)], '2d2820')
    return board(ic, 12.5)
