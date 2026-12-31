"""Native pixel palettes sampled in rest space, with markings that cross UV seams."""

import numpy as np

WOLF = {
    "ink": "192634",
    "shadow": "293d51",
    "deep": "405b76",
    "dark": "597894",
    "base": "829fb5",
    "light": "a5c3cf",
    "silver": "c9dfe5",
    "pearl": "e6eff0",
    "snow": "fcf8e9",
    "inner": "796b74",
    "flesh": "c99886",
    "mask": "334963",
    "root": "357c9b",
    "crystal": "70c4dd",
    "facet": "a9edee",
    "gleam": "ecffff",
    "gold": "ffc34b",
    "amber": "fa8c25",
    "nose": "192935",
    "sole": "2b3e51",
    "brow": "d9ebec",
}
FOX = {
    "ink": "231c23",
    "shadow": "42282c",
    "deep": "833a2c",
    "dark": "b95330",
    "base": "dd6c35",
    "light": "f49247",
    "silver": "f5b268",
    "pearl": "ffe3b4",
    "snow": "fff1d6",
    "inner": "713833",
    "flesh": "df9771",
    "mask": "632d29",
    "root": "724733",
    "crystal": "ae6536",
    "facet": "ffe07f",
    "gleam": "ffffea",
    "gold": "ffce60",
    "amber": "eb8c2e",
    "nose": "2c2225",
    "sole": "423037",
    "brow": "ffbb6f",
}
ELITE = {
    "ink": "192534",
    "shadow": "28374c",
    "deep": "485c79",
    "dark": "7287a2",
    "base": "a2b7c6",
    "light": "cad8d8",
    "silver": "dfebea",
    "pearl": "f7eedc",
    "snow": "fffbf0",
    "inner": "766572",
    "flesh": "dcac9e",
    "mask": "2c4156",
    "root": "527280",
    "crystal": "97c7d5",
    "facet": "d8f2ee",
    "gleam": "ffffee",
    "gold": "ffcd5f",
    "amber": "ef9029",
    "nose": "1f2932",
    "sole": "313d50",
    "brow": "f6fbec",
}


def color(code):
    return np.array(list(bytes.fromhex(code)), float)


def noise(x, y):
    a = (x * 19349663) ^ (y * 73856093)
    a = (a ^ (a >> 13)) * 1274126177
    return ((a ^ (a >> 16)) & 255) / 255.0


def paint(fox, elite, mat, points, normals):
    colors = {k: color(v) for k, v in (ELITE if elite else FOX if fox else WOLF).items()}
    x, y, z = points.T
    nx, ny, nz = normals.T
    x = np.abs(x)
    if fox:
        if mat in (
            "skull",
            "mask",
            "cheek",
            "temple",
            "brow",
            "ear",
            "ear_in",
            "muzzle",
            "mouth",
            "nose",
            "bridge",
            "socket",
            "chin",
            "eyes",
            "pupil",
            "spark",
        ):
            x = x / 0.901
            y = 1.313 + (y - 0.991) / 0.87
            z = 1.021 + (z - 0.803) / 0.712
        else:
            x = x * 1.24
            y = y * 1.351
            z = z * 1.18
    u = np.floor((z + 0.53 * x - 0.37 * y) * 31).astype(int)
    v = np.floor((y - 0.24 * z - 0.24 * x) * 31).astype(int)
    ridges = (u + (v // 5) * 2) % 6
    vrow = v // 5
    block = noise((u + vrow * 2) // 5, vrow)
    strand = noise(u // 3, (v + (u // 4)) // 2)
    pixel = noise(u, v)
    downslope = np.abs(ridges - 3)
    fleck = (v + np.floor(4 * block) + downslope * 0.66).astype(int) % 6
    fringe = (strand - 0.5) * 0.055 + (block - 0.5) * 0.074 + (downslope - 1.6) * 0.012
    fall = (
        np.floor((block - 0.5) * 3) * 5
        + np.floor((strand - 0.5) * 3) * 4
        + np.where(fleck == 0, 9, np.where(fleck == 1, -4, 0))
        + np.where(pixel > 0.89, 4, 0)
    )
    # Put visible tuft ends on the larger patches, and keep the eyes and tiny bevels crisp.
    rgb = np.broadcast_to(colors["base"], points.shape).copy()

    def fill(name, where=None):
        if where is None:
            rgb[:] = colors[name]
        else:
            rgb[where] = colors[name]

    intensity = 1.0
    if mat == "saddle":
        line = 1.193 + 0.073 * np.cos((z - 0.20) * 5.3) - 0.154 * x + fringe
        fill("light")
        fill("base", y > line - 0.20)
        fill("dark", y > line)
        fill("deep", y > line + 0.13)
        if not fox:
            fill("shadow", (y > line + 0.184) & (x < 0.157 + fringe))
        fill("silver", y < 0.841 + 0.16 * np.cos((z + 0.286) * 5.1) + fringe)
        fill("pearl", y < 0.712 + 0.118 * np.cos((z + 0.286) * 5.1) + fringe)
        if fox:
            fill("light", (y > line + 0.105) & (x < 0.087 + fringe))
    elif mat in ("ruff", "mantle", "crest", "scruff"):
        if mat == "scruff":
            fill("dark")
            fill("base", (x < 0.143 + fringe) & (z > 0.232))
            fill("light", (x < 0.105 + fringe) & (z > 0.458))
            fill("deep", z < 0.162 + fringe)
        elif mat == "crest":
            fill("dark")
            fill("light", y > 1.38 + (z - 0.33) * 0.10 + fringe * 0.65)
            fill("silver", y > 1.425 + (z - 0.33) * 0.07 + fringe * 0.55)
            fill("crystal", z < 0.215 + fringe)
        else:
            line = 1.19 - 0.52 * (z - 0.627) - 0.32 * (x - 0.25) + fringe
            fill("light")
            fill("base", y > line - 0.065)
            fill("dark", y > line + 0.045)
            fill("silver", y < line - 0.122)
            fill("pearl", y < line - 0.268)
            if mat == "mantle":
                fill("base", y > 1.03 + 0.15 * (z - 0.51) + fringe)
                fill("light", y < 1.03 + 0.15 * (z - 0.51) + fringe)
                fill("silver", y < 0.963 + 0.12 * (z - 0.51) + fringe)
            if fox:
                fill("pearl", (z > 0.493 + fringe) & (y < 1.314))
                fill("snow", (z > 0.575 + fringe) & (y < 1.16))
    elif mat in ("bib", "whisk", "chin", "fang"):
        fill("pearl")
        if not fox:
            fill("silver", x > 0.23 + fringe)
        fill("snow", (x < 0.167 + fringe) & (ny > -0.35))
        if mat == "chin":
            fill("silver", ny < -0.46)
        if mat == "fang":
            fill("snow")
            intensity = 0.15
        if mat == "bib" and not fox:
            stripe = y - 0.64 * x
            fill("light", (stripe < 0.703 + fringe) & (stripe > 0.648 + fringe) & (x > 0.136))
            fill("silver", y < 0.681 + fringe)
    elif mat == "rime":
        fill("root")
        fill("crystal", ny > -0.06)
        fill("facet", (ny > 0.33) | (z < 0.296))
        fill("gleam", (ny > 0.54) & (z < 0.327))
        fill("gleam", z < 0.194 + fringe * 0.4)
        intensity = 0.4
    elif mat == "skull":
        fill("base")
        fill("dark", (y > 1.43 + fringe * 0.46) & (x > 0.13))
        fill("deep", (y > 1.506 + fringe * 0.6) & (x > 0.138) & (z < 0.962))
        fill("light", (x < 0.157 + fringe * 0.6) & (y > 1.418))
        fill("light", (x > 0.235 + fringe * 0.7) & (y < 1.397))
        fill("silver", (y < 1.292 + fringe * 0.5))
        fill("pearl", (y < 1.232 + fringe * 0.5))
        if not fox:
            fill("silver", (x < 0.069 + fringe * 0.59) & (z > 0.963))
            fill("pearl", (x < 0.032 + fringe * 0.34) & (z > 1.027))
            # An icy chevron runs from the crown onto the nose bridge.
            fill("dark", (x < 0.16) & (z > 1.131) & (y > 1.414) & (y < 1.562))
            fill("silver", (x < 0.087) & (z > 1.166) & (y > 1.451 + x * 0.61))
            fill("pearl", (x < 0.04) & (z > 1.16) & (y > 1.439))
            fill("facet", (x < 0.014) & (z > 1.15) & (y > 1.476))
        else:
            fill("base", y > 1.407)
            fill("light", (x < 0.141 + fringe * 0.55) & (y > 1.42))
            fill("pearl", (x < 0.044 + fringe * 0.55) & (z > 1.09))
            fill("snow", (x < 0.017 + 0.44 * np.maximum(0, y - 1.435)) & (z > 1.168) & (y > 1.366))
            fill("pearl", (y < 1.349 + fringe * 0.55) & (x > 0.159))
    elif mat in ("temple", "brow"):
        fill("dark" if mat == "temple" else "base")
        fill("deep", ny < -0.28)
        if mat == "brow":
            fill("mask", ny < -0.24)
            fill("light", ((y > 1.479 - (0.32 - x) * 0.18) & (x < 0.281)) | (ny > 0.51))
            fill("brow", (x < 0.191 + fringe * 0.35) & (nz > 0.27))
        else:
            fill("base", ny > 0.31)
    elif mat == "cheek":
        fill("pearl")
        fill("silver", y > 1.24 + fringe * 0.47)
        fill("light", y > 1.291 + fringe * 0.52)
        fill("base", y > 1.335 + fringe * 0.4)
        if fox:
            fill("snow", y < 1.299 + fringe * 0.46)
        if not fox:
            fill("pearl", (y > 1.205 + fringe * 0.51) & (y < 1.265 + fringe * 0.5) & (z > 0.836))
    elif mat == "ear":
        fill("shadow")
        fill("dark", y < 1.622 + fringe * 0.51)
        fill("ink", y > (1.92 if fox else 1.773) + fringe * 0.37)
        fill("silver" if not fox else "light", (y < 1.676 + fringe) & (nz > 0.33))
        fill("pearl" if not fox else "snow", (y > 1.653 + fringe * 0.7) & (y < 1.749 + fringe * 0.6) & (nz < -0.4))
    elif mat == "eyemark":
        fill("pearl")
    elif mat == "ear_in":
        fill("inner")
        fill("flesh", y < (1.783 if fox else 1.76) + fringe * 0.5)
        fill("pearl", y < 1.658 + fringe * 0.5)
        fill("light", y < 1.594 + fringe * 0.5)
    elif mat == "bridge":
        fill("base")
        fill("light", x < 0.121 + fringe * 0.37)
        fill("silver", x < 0.069 + fringe * 0.3)
        fill("pearl", (x < 0.046 + fringe * 0.36) & (z > 1.227))
    elif mat == "muzzle":
        fill("pearl")
        fill("snow", nz > 0.45)
        fill("silver", (ny > 0.3) & (z < 1.476))
        fill("light", (ny > 0.55) & (z < 1.39))
        fill("shadow", (x < 0.019) & (z > 1.53))
        fill("dark", (pixel > 0.91) & (z > 1.321) & (np.abs(nx) > 0.65) & (y > 1.127) & (y < 1.209))
        intensity = 0.59
    elif mat in ("pupil", "eyes", "spark", "mouth", "nose", "nostril", "socket"):
        fill(
            {
                "pupil": "ink",
                "eyes": "gold",
                "spark": "gleam",
                "mouth": "ink",
                "nose": "nose",
                "nostril": "ink",
                "socket": "ink",
            }[mat]
        )
        if mat == "eyes":
            fill("amber", y > (1.392 if fox else 1.397))
        if mat == "nose":
            fill("shadow", ny > 0.17)
            fill("deep", (ny > 0.63) & (x < 0.091))
        if mat in ("nostril", "mouth", "pupil"):
            rgb[:] = [16, 17, 23]
        intensity = 0.05
    elif mat in ("shoulder", "thigh", "shank", "foot", "toe", "claw"):
        if mat in ("shoulder", "thigh"):
            line = 0.801 + fringe * 0.83 - 0.54 * (z - (0.463 if mat == "shoulder" else -0.578))
            fill("light")
            fill("base", y > line + 0.108)
            fill("dark", y > line + 0.289)
            fill("silver", y < line - 0.162)
            if mat == "shoulder":
                if not fox:
                    fill("silver", z > (0.551 + fringe * 0.66))
                fill("dark", y < 0.599 + fringe)
            else:
                fill("base", y < 0.67 + fringe)
                fill("dark", y < 0.568 + fringe * 0.9)
            if fox:
                fill("dark", y < 0.762 + fringe)
                fill("shadow", y < 0.651 + fringe * 0.71)
        if mat == "shank":
            fill("dark")
            fill("deep", y < 0.527 + fringe)
            fill("shadow", y < 0.35 + fringe)
            fill("sole", y < 0.23 + fringe)
            if fox:
                fill("shadow", y < 0.721 + fringe)
                fill("deep", (y > 0.397 + fringe) & (nz > 0.58))
        if mat == "foot":
            fill("sole")
            fill("ink", y < 0.052)
            fill("shadow", y > 0.144)
        if mat == "toe":
            fill("shadow" if not fox else "sole")
            fill("deep" if not fox else "shadow", ny > 0.47)
        if mat == "claw":
            fill("silver")
            intensity = 0.18
    elif mat == "tail":
        if fox:
            t = -z / 1.18
            stripe = t + fringe * 0.95 + (y - 1.35) * 0.06
            fill("dark")
            fill("base", stripe > 0.806)
            fill("light", stripe > 1.164)
            fill("base", stripe > 1.361)
            fill("deep", stripe > 1.478)
            fill("shadow", stripe > 1.551)
            fill("pearl", stripe > 1.625)
            fill("snow", stripe > 1.767)
            fill("silver", (ny < -0.49) & (stripe > 1.69))
            fill("light", (ny > 0.68) & (stripe > 0.93) & (stripe < 1.4))
        else:
            h = y - 1.51 - 0.5 * z + fringe
            fill("silver")
            fill("light", h > -0.131)
            fill("base", h > -0.049)
            fill("dark", h > 0.086)
            fill("deep", h > 0.187)
            fill("shadow", (-z + fringe) > 1.608)
            fill("silver", (-z + fringe) > (1.761 - 0.31 * (y - 0.55)))
            fill("pearl", (-z + fringe) > 1.885)
    else:
        raise KeyError(mat)
    return np.clip(rgb + (fall * intensity + 1.5)[:, None], 0, 255).astype(np.uint8)
