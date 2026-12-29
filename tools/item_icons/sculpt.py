"""Small pixel sculptor: height-field parts, one light, stepped colour ramps and a dark contour.

Coordinates are pixels on a 32 by 32 icon, x right and y down. A part is sampled four times per
pixel and quantised afterwards, so edges stay hard and no pixel is translucent.
"""
from __future__ import annotations

from dataclasses import dataclass

import numpy as np

SIZE = 32
FINE = 4
_axis = (np.arange(SIZE * FINE, dtype=np.float32) + .5) / FINE
X, Y = np.meshgrid(_axis, _axis)
LIGHT = np.array([-.5, -.62, .6]) / np.linalg.norm([-.5, -.62, .6])
LEVELS = 7


@dataclass
class Shape:
    inside: np.ndarray           # signed distance, positive inside
    height: np.ndarray
    along: np.ndarray | None = None
    across: np.ndarray | None = None

    def minus(self, other):
        return Shape(np.minimum(self.inside, -other.inside), self.height, self.along, self.across)

    def within(self, other):
        return Shape(np.minimum(self.inside, other.inside), self.height, self.along, self.across)


def noise(scale, seed):
    """Smooth value noise in -1..1."""
    grid = np.random.default_rng(seed).uniform(-1, 1, (40, 40))
    u, v = X / scale, Y / scale
    i, j = u.astype(int), v.astype(int)
    a, b = u - i, v - j
    a, b = a * a * (3 - 2 * a), b * b * (3 - 2 * b)
    top = grid[j, i] * (1 - a) + grid[j, i + 1] * a
    low = grid[j + 1, i] * (1 - a) + grid[j + 1, i + 1] * a
    return top * (1 - b) + low * b


def ellipse(cx, cy, rx, ry, turn=0., dome=1.):
    c, s = np.cos(np.radians(turn)), np.sin(np.radians(turn))
    u = ((X - cx) * c + (Y - cy) * s) / rx
    v = (-(X - cx) * s + (Y - cy) * c) / ry
    q = np.hypot(u, v)
    short = min(rx, ry)
    return Shape((1 - q) * short, np.sqrt(np.clip(1 - q * q, 0, 1)) * short * dome, v, u)


def curve(points, count=44, closed=False):
    """Catmull-Rom points through the given knots."""
    p = np.asarray(points, float)
    if len(p) == 2 and not closed:
        return p[0] + (p[1] - p[0]) * np.linspace(0, 1, count)[:, None]
    p = np.vstack([p[-1], p, p[0], p[1]]) if closed else np.vstack([2 * p[0] - p[1], p, 2 * p[-1] - p[-2]])
    spans = len(p) - 3
    t = np.linspace(0, spans, count, endpoint=not closed)
    i = np.minimum(t.astype(int), spans - 1)
    f = (t - i)[:, None]
    a, b, c, d = p[i], p[i + 1], p[i + 2], p[i + 3]
    return .5 * (2 * b + (c - a) * f + (2 * a - 5 * b + 4 * c - d) * f**2 + (3 * b - a - 3 * c + d) * f**3)


def tube(points, widths, straight=False):
    """A round limb through the points; widths are radii spread evenly along it."""
    if straight:
        p = np.asarray(points, float)
        path = np.vstack([p[i] + (p[i + 1] - p[i]) * np.linspace(0, 1, 16)[:, None] for i in range(len(p) - 1)])
    else:
        path = curve(points)
    t = np.linspace(0, 1, len(path))
    r = np.interp(t, np.linspace(0, 1, len(widths)), widths).astype(np.float32)
    path = path.astype(np.float32)
    dx, dy = X[..., None] - path[:, 0], Y[..., None] - path[:, 1]
    gap = r - np.sqrt(dx * dx + dy * dy)
    k = gap.argmax(-1)
    pick = lambda a: np.take_along_axis(a, k[..., None], -1)[..., 0]
    tangent = np.gradient(path, axis=0)
    tangent /= np.maximum(np.linalg.norm(tangent, axis=1), 1e-6)[:, None]
    side = pick(dx) * tangent[k, 1] - pick(dy) * tangent[k, 0]
    radius = np.maximum(r[k], .01)
    away = radius - pick(gap)
    return Shape(pick(gap), np.sqrt(np.clip(radius**2 - away**2, 0, None)), t[k], side / radius)


def polygon(points, bevel=2., smooth=False):
    p = (curve(points, 7 * len(points), closed=True) if smooth else np.asarray(points)).astype(np.float32)
    q = np.roll(p, -1, 0)
    edge = q - p
    dx, dy = X[..., None] - p[:, 0], Y[..., None] - p[:, 1]
    f = np.clip((dx * edge[:, 0] + dy * edge[:, 1]) / np.maximum((edge**2).sum(1), 1e-9), 0, 1)
    dx, dy = dx - f * edge[:, 0], dy - f * edge[:, 1]
    gap = np.sqrt((dx * dx + dy * dy).min(-1))
    rise = np.where(np.abs(edge[:, 1]) < 1e-9, 1e-9, edge[:, 1])
    rowwise = _axis[:, None]
    crosses = (p[:, 1] > rowwise) != (q[:, 1] > rowwise)
    meets = np.where(crosses, p[:, 0] + (rowwise - p[:, 1]) * edge[:, 0] / rise, -1)
    odd = (_axis[None, :, None] < meets[:, None]).sum(-1) % 2 == 1
    inside = np.where(odd, gap, -gap)
    slope = 1 - np.clip(inside / bevel, 0, 1)
    low, high = p.min(0), p.max(0)
    middle, half = (low + high) / 2, (high - low) / 2
    return Shape(inside, bevel * np.sqrt(np.clip(1 - slope**2, 0, 1)),
                 (Y - low[1]) / (high[1] - low[1]), (X - middle[0]) / half[0])


def rough(shape, amount, scale=3., seed=1):
    n = noise(scale, seed)
    return Shape(shape.inside + n * amount, shape.height + n * amount, shape.along, shape.across)


def _lab(rgb):
    c = np.asarray(rgb, float) / 255
    c = np.where(c <= .04045, c / 12.92, ((c + .055) / 1.055)**2.4)
    m = np.cbrt(c @ np.array([[.4122214708, .2119034982, .0883024619], [.5363325363, .6806995451, .2817188376],
                              [.0514459929, .1073969566, .6299787005]]))
    return m @ np.array([[.2104542553, 1.9779984951, .0259040371], [.793617785, -2.428592205, .7827717662],
                         [-.0040720468, .4505937099, -.808675766]])


def _rgb(lab):
    m = np.asarray(lab) @ np.array([[1, 1, 1], [.3963377774, -.1055613458, -.0894841775],
                                    [.2158037573, -.0638541728, -1.291485548]])
    c = m**3 @ np.array([[4.0767416621, -1.2684380046, -.0041960863], [-3.3077115913, 2.6097574011, -.7034186147],
                         [.2309699292, -.3413193965, 1.7076147010]])
    c = np.clip(c, 0, 1)
    return np.rint(255 * np.where(c <= .0031308, 12.92 * c, 1.055 * c**(1 / 2.4) - .055)).astype(int)


def rgb(text):
    return np.array(list(bytes.fromhex(text.lstrip('#'))))


def tones(dark, middle, light):
    """Seven steps from shadow to highlight, blended in a perceptual space."""
    keys = np.array([_lab(rgb(c)) for c in (dark, middle, light)])
    at = np.linspace(0, 1, LEVELS)
    return _rgb(np.stack([np.interp(at, [0, .52, 1], keys[:, i]) for i in range(3)], 1))


def around(color, reach=1.):
    """Tones for one body colour: cool, richer shadow and warm, paler light."""
    l, a, b = _lab(rgb(color))
    dark = _rgb([max(.16, l - .3 * reach), a * .8 + .012, b * .7 - .018])
    light = _rgb([min(.97, l + .23 * reach), a * .6, b * .75 + .012])
    return tones(*(bytes(c.tolist()).hex() for c in (dark, rgb(color), light)))


def _cells(a):
    return a.reshape(SIZE, FINE, SIZE, FINE).swapaxes(1, 2).reshape(SIZE, SIZE, -1)


def _neighbours(mask):
    """Pixels directly left of, right of, above and below the mask."""
    p = np.pad(mask, 1)
    return p[1:-1, 2:], p[1:-1, :-2], p[2:, 1:-1], p[:-2, 1:-1]


class Icon:
    def __init__(self, seed=1):
        self.level = np.full((SIZE, SIZE), -1)
        self.ramp = np.zeros((SIZE, SIZE), int)
        self.fixed = np.zeros((SIZE, SIZE, 3), int)
        self.ramps = [None]
        self.loose = {}
        self.random = np.random.default_rng(seed)

    def add(self, shape, ramp, *, value=None, pattern=0., gloss=0., grain=.05, lift=0., edge=True):
        """Lay one part over the icon. `value` replaces the lighting with a 0..1 field."""
        within = shape.inside > 0
        if value is None:
            hy, hx = np.gradient(shape.height, 1 / FINE)
            size = np.sqrt(hx**2 + hy**2 + 1)
            lit = (-hx * LIGHT[0] - hy * LIGHT[1] + LIGHT[2]) / size
            half = LIGHT + [0, 0, 1]
            half = half / np.linalg.norm(half)
            shine = np.clip((-hx * half[0] - hy * half[1] + half[2]) / size, 0, 1)**26
            value = .16 + .68 * lit + gloss * shine
        value = np.broadcast_to(value + pattern + lift, within.shape)
        cover = _cells(within)
        mask = cover.mean(-1) >= .5
        tone = (_cells(value) * cover).sum(-1) / np.maximum(cover.sum(-1), 1)
        tone = tone + self.random.uniform(-grain, grain, tone.shape)
        if edge:
            left, right, above, below = _neighbours(mask)
            lower = ~mask & (self.level >= 0)
            self.level[lower & (right | below)] = 0
            soft = lower & (left | above) & ~(right | below)
            self.level[soft] = np.maximum(self.level[soft] - 2, 0)
        self.ramps.append(np.asarray(ramp))
        self.ramp[mask] = len(self.ramps) - 1
        self.level[mask] = np.clip(np.floor(tone[mask] * LEVELS), 0, LEVELS - 1)
        return self

    def flat(self, points, ramp, level, grain=.03, edge=True, smooth=False):
        shape = polygon(points, 1., smooth)
        return self.add(shape, ramp, value=np.full(X.shape, (level + .5) / LEVELS), grain=grain, edge=edge)

    def _pixels(self, points, straight=True):
        p = np.asarray(points, float)
        path = np.vstack([p[i] + (p[i + 1] - p[i]) * np.linspace(0, 1, 64)[:, None] for i in range(len(p) - 1)]) \
            if straight else curve(p, 160)
        seen = dict.fromkeys((int(x), int(y)) for x, y in path)
        return [(x, y) for x, y in seen if 0 <= x < SIZE and 0 <= y < SIZE and self.level[y, x] >= 0]

    def carve(self, points, depth=2, lip=1, straight=True):
        """Cut a one-pixel groove and light the lip below it."""
        path = self._pixels(points, straight)
        for x, y in path:
            if (x, y + 1) not in path and y + 1 < SIZE and self.level[y + 1, x] >= 0:
                self.level[y + 1, x] = min(self.level[y + 1, x] + lip, LEVELS - 1)
        for x, y in path:
            self.level[y, x] = max(self.level[y, x] - depth, 0)
        return self

    def lighten(self, points, amount=1, straight=True):
        for x, y in self._pixels(points, straight):
            self.level[y, x] = min(self.level[y, x] + amount, LEVELS - 1)
        return self

    def ink(self, points, color, straight=True):
        """Colour the pixels of a line that already lie on the icon."""
        self.ramps.append(np.repeat(rgb(color)[None], LEVELS, 0))
        for x, y in self._pixels(points, straight):
            self.ramp[y, x] = len(self.ramps) - 1
        return self

    def dots(self, points, color):
        for x, y in points:
            self.ink([(x + .5, y + .5), (x + .5, y + .5)], color)
        return self

    def spark(self, points, color):
        """Loose pixels drawn after the contour, inside or outside the silhouette."""
        for x, y in points:
            self.loose[x, y] = (*rgb(color).tolist(), 255)
        return self

    def rows(self, contour=.5):
        solid = self.level >= 0
        table = np.stack([np.zeros((LEVELS, 3), int), *self.ramps[1:]])
        color = table[self.ramp, np.maximum(self.level, 0)]
        shade = np.rint(table[self.ramp, 0] * contour).astype(int)
        out = np.zeros((SIZE, SIZE, 4), int)
        out[solid] = np.column_stack([color[solid], np.full(solid.sum(), 255)])
        for y, x in zip(*np.nonzero(~solid & np.any(_neighbours(solid), 0))):
            near = [shade[v, u] for u, v in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1))
                    if 0 <= u < SIZE and 0 <= v < SIZE and solid[v, u]]
            out[y, x] = (*min(near, key=lambda c: int(sum(c))), 255)
        for (x, y), value in self.loose.items():
            out[y, x] = value
        return [[tuple(int(v) for v in cell) for cell in row] for row in out]
