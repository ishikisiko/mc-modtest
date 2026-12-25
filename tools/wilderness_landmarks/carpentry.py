"""破庙、廊桥和碑亭共用的墙体、两坡屋面与梁架。"""
from math import ceil, floor

from .joinery import PX, roll, stroke
from .pavilions import roof


def masonry(m, axis, at, a, b, y0, top, thick, mats, core, *, course=.375, unit=.75, hole=None, batter=0):
    """一道砌墙，竖缝逐皮错开。top(u) 给墙头高度，hole(u, y) 为真的砖不砌，batter 是每格高度向内收的尺寸。"""
    k = 0
    peak = max(top(a+(b-a)*i/40) for i in range(41))
    while y0+k*course < peak-.03:
        low = y0+k*course
        u = a-(unit/2 if k % 2 else 0)
        while u < b-.01:
            end = min(b, u+unit*(.82+.36*roll(u, k, a, 2)))
            if b-end < .2:
                end = b
            lo, mid = max(a, u), (max(a, u)+end)/2
            high = min(low+course, top(mid))
            u = end
            if high-low < PX or end-lo < PX or hole and hole(mid, (low+high)/2):
                continue
            half = thick/2-batter*(low-y0)
            proud = 0 if roll(lo, k, 6) < .7 else PX
            mat = mats[0] if roll(lo, k, 9) < .7 else mats[1+int(roll(lo, k, 4)*(len(mats)-1)) % (len(mats)-1)] if len(mats) > 1 else mats[0]
            faces = ((lo, end-(PX if end < b else 0), half-proud, high-(PX if high-low > .2 else 0), mat), (lo, end, half-2*PX, high, core))
            for p, q, r, h, tone in faces:
                if q-p < PX/2 or h-low < PX/2:
                    continue
                m.part(*((p, low, at-r, q, h, at+r) if axis == "x" else (at-r, low, p, at+r, h, q)), tone)
        k += 1


def coat(m, axis, at, a, b, y0, top, keep, mat, sides=(-1, 1), step=.25, reach=.2):
    """墙面上剩下的灰皮，一像素厚。keep(u, y) 为真的地方还在。reach 是墙面到墙心的距离。"""
    open_ = {}
    n = round((b-a)/step)
    for i in range(n+1):
        rows, y = [], y0
        u = a+i*step
        if i < n:
            limit = top(u+step/2)
            start = None
            while y < limit+step:
                on = y+step <= limit+.01 and keep(u+step/2, y+step/2)
                if on and start is None:
                    start = y
                elif not on and start is not None:
                    rows.append((start, y))
                    start = None
                y += step
        for span in [s for s in open_ if s not in rows]:
            first = open_.pop(span)
            for side in sides:
                p, q = sorted((at+side*reach, at+side*(reach+PX)))
                m.part(*((first, span[0], p, u, span[1], q) if axis == "x" else (p, span[0], first, q, span[1], u)), mat)
        for span in rows:
            open_.setdefault(span, u)


class Gable:
    """两坡屋面。axis 是正脊的走向，u 沿正脊，v 跨正脊。

    lost(u, v) 为真的地方瓦和望板都掉了，bare(u, v) 为真的地方还剩椽子。
    """

    def __init__(self, m, axis, span, mid, half, base, rise, palette, *, curve=1.25, lift=0, lost=None, crown=.3):
        self.m, self.axis, self.span, self.mid, self.half = m, axis, span, mid, half
        u0, u1 = span
        lost = lost or (lambda u, v: False)

        def height(u, v):
            d = min(1, abs(v-mid)/half)
            e = max(0, abs(u-(u0+u1)/2)/((u1-u0)/2)-.55)/.45
            d = max(d, crown)
            return base+rise*(1-d)**curve/(1-crown)**curve+lift*e**2*(.35+.65*d)
        self.height = height
        nu, nv = round((u1-u0)*2), round(half*4)
        self.origin = u0, mid-half
        self.full = {(i, j): round(height(u0+i*.5+.25, mid-half+j*.5+.25)*8)/8 for i in range(nu) for j in range(nv)}
        self.lost = lost
        if axis == "x":
            rows = roof(m, (u0, mid-half), (nu, nv), lambda x, z: None if lost(x, z) else height(x, z), palette, "z")
            self.rows = rows
        else:
            rows = roof(m, (mid-half, u0), (nv, nu), lambda x, z: None if lost(z, x) else height(z, x), palette, "x")
            self.rows = {(j, i): y for (i, j), y in rows.items()}

        # 瓦垄逐级落下来的立面也是瓦，只有檐口露出望板。
        for (i, j), y in self.rows.items():
            v = self.origin[1]+j*.5
            down = 1 if v+.25 > mid else -1
            below = self.rows.get((i, j+down))
            if below is not None and below < y-.18:
                a, b = (v+.5-PX, v+.5) if down > 0 else (v, v+PX)
                u = u0+i*.5
                self.part(u, below-PX, a, u+.5, y-.17, b, palette[1] if (i*7+j) % 5 else palette[0], True)

    def part(self, u0, y0, v0, u1, y1, v1, mat, cut=False):
        if self.axis == "x":
            self.m.part(u0, y0, v0, u1, y1, v1, mat, cut)
        else:
            self.m.part(v0, y0, u0, v1, y1, u1, mat, cut)

    def cell(self, u, v):
        return floor((u-self.origin[0])*2+1e-6), floor((v-self.origin[1])*2+1e-6)

    def tiled(self, u, v):
        return self.cell(u, v) in self.rows

    def top(self, u, v):
        return self.rows.get(self.cell(u, v))

    def under(self, u, v, full=False):
        """屋面这一格的底。full 时按没塌之前算。"""
        rows = self.full if full else self.rows
        i, j = self.cell(u, v)
        if (i, j) not in rows:
            return None
        return min([rows[i, j]-.3]+[rows[n]-.14 for n in ((i-1, j), (i+1, j), (i, j-1), (i, j+1)) if n in rows])

    def seat(self, u, v, r=.12):
        """檩条的顶面高度，跨着两格时取低的一边。"""
        return min(self.under(u, v-r, True), self.under(u, v+r, True))

    def purlins(self, rows, mat, *, width=.25, depth=.25, keep=None):
        u0, u1 = self.span
        for v in rows:
            u = u0+PX*2
            while u < u1-PX*2-.01:
                end = min(u1-PX*2, floor(u*2+1.001)/2)
                mid = (u+end)/2
                if not keep or keep(mid, v):
                    y = self.seat(mid, v)
                    found = [self.under(mid, v+s*.12) for s in (-1, 1)]
                    high = max([y]+[f for f in found if f is not None])
                    self.part(u, y-depth, v-width/2, end, high+.04, v+width/2, mat)
                u = end

    def rafters(self, at, mat, where, *, thick=.125):
        """露在外面的椽子，从脊檩一直搭到檐口。where(u, v) 为真的地方画出来。"""
        for u in at:
            for side in (-1, 1):
                run, v = [], 0
                while v <= self.half+.001:
                    w = self.mid+side*v
                    if where(u, w) and abs(w-self.mid) < self.half:
                        y = self.height(u, w)-.24
                        run.append((u, y, w) if self.axis == "x" else (w, y, u))
                    elif len(run) > 1:
                        stroke(self.m, run, thick, mat)
                        run = []
                    else:
                        run = []
                    v += .25
                if len(run) > 1:
                    stroke(self.m, run, thick, mat)

    def eaves(self, mat, step=.5, reach=.5):
        """檐口下的飞椽头。"""
        u0, u1 = self.span
        for side in (-1, 1):
            for i in range(1, round((u1-u0)/step)):
                u = u0+i*step
                v = self.mid+side*(self.half-.3)
                y = self.under(u, v)
                if y is not None:
                    self.part(u-PX, y-.1, v-reach/2 if side < 0 else v-reach/2+.02, u+PX, y+.03, v+reach/2-.02, mat)

    def barge(self, u, out, mat, *, depth=.42, thick=.125, boss=None):
        """山面的博风板，out 为 ±1，朝外的方向。"""
        n = round(self.half*16)
        a, b = sorted((u, u+out*thick))
        run = None
        for k in range(n):
            v = self.mid-self.half+k*.125
            y = self.top(u-out*.1, v+.06)
            span = None if y is None else (round((y-depth)*16)/16, round((y-.03)*16)/16)
            if run and run[2] == span:
                run[1] = v+.125
            else:
                if run and run[2]:
                    self.part(a, run[2][0], run[0], b, run[2][1], run[1], mat)
                run = [v, v+.125, span]
        if run and run[2]:
            self.part(a, run[2][0], run[0], b, run[2][1], run[1], mat)
        y = self.top(u-out*.1, self.mid)
        if boss and y is not None:
            c, d = sorted((u+out*thick, u+out*(thick+PX)))
            for w, p, q in ((.25, .75, .3), (.16, .95, .75), (.08, 1.08, .95)):
                self.part(c if w < .2 else min(c, a), y-p, self.mid-w, d, y-q, self.mid+w, boss)

    def ridge(self, body, cap, *, keep=None, height=.42, width=.44, ends=None):
        u0, u1 = self.span
        u = u0
        while u < u1-.01:
            end = min(u1, floor(u*2+1.001)/2)
            mid = (u+end)/2
            y = self.top(mid, self.mid-.1)
            if y is not None and self.top(mid, self.mid+.1) is not None and (not keep or keep(mid)):
                self.part(u, y-.05, self.mid-width/2, end, y+height, self.mid+width/2, body)
                self.part(u, y+height, self.mid-width/2+.09, end, y+height+.15, self.mid+width/2-.09, cap)
            u = end
        for u, out in ((u0, -1), (u1, 1)):
            y = self.top(u-out*.2, self.mid)
            if ends and y is not None and (not keep or keep(u-out*.2)):
                for k in range(4):
                    a, b = sorted((u-out*(.42-k*.05), u+out*(-.06+k*.02)))
                    self.part(a, y+height+k*.2, self.mid-.18+k*.02, b, y+height+(k+1)*.2, self.mid+.18-k*.02, cap if k < 3 else ends)

    def trusses(self, at, posts, rows, top, mat, bolster, *, keep=None):
        """每榀屋架：柱顶大梁、瓜柱、二梁。posts 为前后柱的位置，rows 为檩条位置。"""
        v0, v1 = posts
        inner = [v for v in rows if v0+.3 < v < v1-.3]
        for u in at:
            if keep and not keep(u):
                continue
            self.part(u-.16, top-.34, v0-.3, u+.16, top, v1+.3, mat)
            self.part(u-.12, top-.44, v0-.2, u+.12, top-.34, v1+.2, bolster)
            low = min((self.seat(u, v)-.25 for v in inner if abs(v-self.mid) > .1), default=None)
            for v in inner:
                y = self.seat(u, v)-.25
                if y > top:
                    self.part(u-.11, top-.02, v-.11, u+.11, y+.03, v+.11, mat)
                    self.part(u-.17, top, v-.17, u+.17, top+.12, v+.17, bolster)
            if low and low-top > .35 and len(inner) > 2:
                a, b = min(inner), max(inner)
                self.part(u-.12, low-.26, a-.2, u+.12, low-.02, b+.2, mat)
            for v in (v0, v1):
                y = self.seat(u, v)-.25
                if y > top-.02:
                    self.part(u-.14, top-.05, v-.14, u+.14, y+.03, v+.14, mat)

    def tympanum(self, u, a, b, y0, thick, mat, *, keep=None, step=.25):
        """山尖封板，从 y0 封到瓦底。"""
        n = round((b-a)/step)
        for i in range(n):
            v = a+i*step
            y = self.under(u, v+step/2)
            if y is not None and y > y0+PX and (not keep or keep(v+step/2, y)):
                self.part(u-thick/2, y0, v, u+thick/2, y+.03, v+step, mat)


def log(m, points, thick, mat, end=None):
    """歪倒的梁木，按直线走一段。"""
    stroke(m, points, thick, mat)
    if end:
        for (x, y, z) in (points[0], points[-1]):
            r = thick*.36
            m.part(x-r, y-r, z-r, x+r, y+r, z+r, end)


def shards(m, x0, z0, x1, z1, y, mats, count, seed=0, keep=None):
    """散在地上的碎瓦和碎砖，块块着地。"""
    for i in range(count):
        x, z = x0+(x1-x0)*roll(i, 3, seed), z0+(z1-z0)*roll(i, 8, seed+1)
        w, d = .16+.22*roll(i, 5, seed), .12+.2*roll(i, 6, seed)
        if x+w > m.w or z+d > m.d or keep and not keep(x+w/2, z+d/2):
            continue
        base = y(x, z) if callable(y) else y
        m.part(x, base, z, x+w, base+.07+.1*roll(i, 9, seed), z+d, mats[i % len(mats)])


def heap(m, cx, cz, rx, rz, h, mats, y=0, keep=None, step=.25):
    """塌下来的瓦砾堆：碎块大小不一，中间高。返回查高度的函数。"""
    tops = {}
    for i in range(floor((cx-rx)/step), ceil((cx+rx)/step)):
        for k in range(floor((cz-rz)/step), ceil((cz+rz)/step)):
            x, z = i*step, k*step
            d = ((x+step/2-cx)/rx)**2+((z+step/2-cz)/rz)**2
            if d >= 1 or x < 0 or z < 0 or x+step > m.w or z+step > m.d or keep and not keep(x+step/2, z+step/2):
                continue
            block = roll(i//2, k//2, 5)
            top = round(h*(1-d)**.8*(.5+.35*block+.15*roll(i, k, 3))*16)/16
            top = max(PX, top)
            tops[i, k] = top
            m.part(x, y, z, x+step, y+top, z+step, mats[int(block*97) % len(mats)] if roll(i, k, 7) < .8 else mats[0])
    return lambda x, z: y+tops.get((floor(x/step), floor(z/step)), 0)


def lattice(m, axis, at, a, b, y0, y1, frame, bars, *, gone=None, paper=None, step=.22):
    """格子窗。gone(u, y) 为真的棂条断掉了，每一根只留从边框长出来的那段。"""
    def put(u0, ya, r, u1, yb, mat):
        m.part(*((u0, ya, at-r, u1, yb, at+r) if axis == "x" else (at-r, ya, u0, at+r, yb, u1)), mat)
    put(a, y0, .08, b, y0+.12, frame)
    put(a, y1-.12, .08, b, y1, frame)
    for u in (a, b-.12):
        put(u, y0, .08, u+.12, y1, frame)
    gone = gone or (lambda u, y: False)
    n = max(2, round((b-a-.2)/step))
    for i in range(1, n):
        u = a+.06+(b-a-.12)*i/n
        y = y0+.1
        while y < y1-.1 and not gone(u, y):
            y += PX
        if y-y0 > .16:
            put(u-PX/2, y0+.1, PX/2, u+PX/2, min(y, y1-.1), bars)
        if y < y1-.1:
            top = y1-.1
            while top > y and not gone(u, top):
                top -= PX
            if y1-.1-top > .08:
                put(u-PX/2, top, PX/2, u+PX/2, y1-.1, bars)
    for j in range(1, round((y1-y0-.2)/step)):
        y = y0+.1+j*step
        u = a+.1
        while u < b-.1 and not gone(u, y):
            u += PX
        if u-a > .16:
            put(a+.1, y-PX/2, PX/2, min(u, b-.1), y+PX/2, bars)
        if u < b-.1:
            back = b-.1
            while back > u and not gone(back, y):
                back -= PX
            if b-.1-back > .08:
                put(back, y-PX/2, PX/2, b-.1, y+PX/2, bars)
    if paper:
        for i in range(n):
            for j in range(round((y1-y0-.2)/step)):
                u, y = a+.06+(b-a-.12)*i/n, y0+.1+j*step
                if paper(u, y) and not any(gone(u+p, y+q) for p in (0, step) for q in (0, step)):
                    m.part(*((u, y, at-PX, min(b-.1, u+step), min(y+step, y1-.1), at-PX/2+.001) if axis == "x"
                             else (at-PX, y, u, at-PX/2+.001, min(y+step, y1-.1), min(b-.1, u+step))), "paper")
