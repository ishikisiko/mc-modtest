"""Materials and block models for loose alchemy array components."""

from random import Random

MATERIALS = (
    "charcoal", "flue", "red_copper", "blush", "warm_gilt", "verdigris", "moss_jade", "terracotta",
    "pale_slate", "dark_slate", "ice_jade", "turquoise", "ivory", "porcelain", "moon_gilt", "shale", "lilac",
)
(
    CHARCOAL, FLUE, RED_COPPER, BLUSH, WARM_GILT, VERDIGRIS, MOSS_JADE, TERRACOTTA,
    PALE_SLATE, DARK_SLATE, ICE_JADE, TURQUOISE, IVORY, PORCELAIN, MOON_GILT, SHALE, LILAC,
) = range(16, 33)


def material_tile(index, base):
    rng = Random(8109 + index * 221)
    rows = []
    for y in range(16):
        row = []
        for x in range(16):
            value = rng.choice((-4, -3, -1, 0, 0, 1, 3, 5))
            if (x * 7 + y * 9 + index) % 27 == 0:
                value += 11
            if x <= 1 or y <= 1:
                value += 12
            if x >= 14 or y >= 14:
                value -= 15
            if index in (CHARCOAL, TERRACOTTA, DARK_SLATE, SHALE):
                if (x // 5 + y // 4) % 2:
                    value += 6
                if x in (4, 9, 11) and y > 3:
                    value -= 4
            if index in (PALE_SLATE, PORCELAIN, LILAC) and (x + y // 2 + 6) % 19 < 3:
                value += 7
            if index in (RED_COPPER, WARM_GILT, MOON_GILT) and y % 6 == 2:
                value += 4
            row.append(tuple(min(255, max(0, channel + value)) for channel in base))
        rows.append(row)
    return rows


def component_elements(kind):
    # Bounds in model pixels, with the connection facing north before rotation.
    if kind == "retort":
        boxes = [
            ((1, 0, 1), (15, 2, 15), CHARCOAL), ((2, 2, 2), (14, 4, 14), WARM_GILT),
            ((3, 4, 3), (13, 12, 13), TERRACOTTA), ((2, 12, 2), (14, 14, 14), WARM_GILT),
            ((4, 14, 4), (12, 15, 12), VERDIGRIS), ((6, 15, 6), (10, 16, 10), MOSS_JADE),
            ((4, 5, 2), (12, 11, 3), CHARCOAL), ((6, 6, 1.5), (10, 10, 2), MOSS_JADE),
        ]
    elif kind == "return_pipe":
        boxes = [
            ((3, 0, 3), (13, 2, 13), WARM_GILT), ((4.5, 2, 4.5), (11.5, 12, 11.5), RED_COPPER),
            ((4, 10, 1), (12, 14, 11.5), RED_COPPER), ((3.5, 9, 0), (12.5, 15, 2), WARM_GILT),
            ((5, 10.5, -.1), (11, 13.5, .1), CHARCOAL),
        ]
    elif kind == "condenser":
        boxes = [
            ((1, 0, 1), (15, 2, 15), DARK_SLATE), ((2, 2, 2), (14, 4, 14), MOON_GILT),
            ((4, 4, 4), (12, 10, 12), PALE_SLATE), ((3, 10, 3), (13, 12, 13), MOON_GILT),
            ((3, 12, 3), (13, 15, 13), PORCELAIN), ((4, 13, 2.5), (12, 14, 3), ICE_JADE),
            ((6, 15, 6), (10, 16, 10), ICE_JADE), ((7, 5, 3.5), (9, 9, 4), VERDIGRIS),
        ]
    elif kind == "sorting_tray":
        boxes = [
            ((1, 0, 1), (15, 2, 15), DARK_SLATE), ((4, 2, 4), (12, 4, 12), MOON_GILT),
            ((2, 4, 2), (14, 5, 14), LILAC), ((1, 5, 1), (3, 8, 15), IVORY),
            ((13, 5, 1), (15, 8, 15), IVORY), ((3, 5, 1), (13, 7, 3), IVORY),
            ((3, 5, 13), (13, 8, 15), IVORY), ((1, 6, 6), (2, 8, 10), ICE_JADE),
            ((14, 6, 6), (15, 8, 10), ICE_JADE),
        ]
    else:
        raise ValueError(kind)
    result = []
    for lo, hi, tile in boxes:
        u, v = (tile % 8) * 2, (tile // 8) * 2
        uv = [u, v, u + 2, v + 2]
        faces = {side: {"texture": "#atlas", "uv": uv} for side in ("north", "south", "east", "west", "up", "down")}
        result.append({"from": lo, "to": hi, "faces": faces})
    return result
