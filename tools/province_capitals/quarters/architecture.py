"""屋顶坡面、脊饰、门窗和挑檐。坐标以柱网和檐底为准。"""

from .kit import stair


def divisions(start, end, span=4):
    n = max(1, round((end - start) / span))
    return [start + round(i * (end - start) / n) for i in range(n + 1)]


def roof(p, rx, rz, h, hip=2, grand=0, open_top=None, steep=0, *, join=0):
    """低檐平出，内坡改台阶；端部收山。join 为曲尺两翼交接的脊端方向（±1）。"""
    k = p.k
    hip = min(hip, rz, max(0, rx - 1))
    hip = max(0, hip)

    def outside(u, v):
        # 从院角到外檐角沿 45° 分界。只让正端翼铺交线，另一翼的瓦、脊、山墙都止于线前。
        if not join:
            return False
        end, eave = rx - join * u, rz - v
        return end < eave or (end == eave and join < 0)

    def profile(d):
        if not d:
            return "drip", 0
        if d < 4 or d <= rz and d < (6 if rz > 7 else 8) - steep * 2:
            return ("high" if d % 2 else "low"), d // 2
        return "steep", d - max(2, (3 if rz > 7 else 4) - steep)

    head, offset = profile(rz-1)
    low_crest = head in ("drip", "low")
    cy = h + offset + int(not low_crest)
    for u in range(-rx, rx + 1):
        for v in range(-rz, rz + 1):
            if outside(u, v) or (open_top and abs(u) <= open_top[0] and abs(v) <= open_top[1]):
                continue
            du = rx - abs(u)
            dv = rz - abs(v)
            d = min(du, dv) if open_top or du < hip else dv
            side = 1 if u > 0 else 3
            turn = side if du < (dv if open_top else min(hip, dv)) else (0 if v >= 0 else 2)
            q = (p.q + turn) % 4
            form, j = profile(d)
            y = h + j
            if v == 0 and du >= hip and not open_top:
                if not p.get(u, cy - 1, 0):
                    p.put(u, cy - 1, 0, k.half(True), 2)
                continue
            # 翘檐以挑起的长度区分等级。坡面只拼上、下两种半坡和陡坡瓦。
            corner = du + dv
            verge = not open_top and du == hip and dv >= hip
            diagonal = (du == dv and (du < hip or open_top)) or (join == 1 and rx-u == rz-v)
            if form == "drip":
                cut = "drip"
                if not corner:
                    cut = "tip"
                elif corner <= (2 if grand else 1):
                    cut = "rise"
            elif diagonal and form == "high":
                cut = "hip_right" if u*v >= 0 else "hip_left"
            else:
                cut = ("rib_" if verge or diagonal else "roll_") + form
            p.join(u, y, v, k.tile_stock, cut, -turn, tag=2)
            if form in ("low", "steep") and not p.get(u, y-1, v):
                p.put(u, y-1, v, k.half(True), 2)
            if d == 0 and not corner == 0 and not p.get(u, h - 1, v):
                p.put(u, h - 1, v, k.soffit(q, grand > 0), 2)
            if d == 1 and not p.get(u, h - 1, v):
                p.put(u, h - 1, v, k.beamx(q, grand > 0), 2)
            if not open_top and du == hip and d > hip and abs(v) < rz:
                floor = h + profile(max(hip - 1, 0))[1]
                for jj in range(floor, y):
                    if not p.get(u, jj, v):
                        p.put(
                            u,
                            jj,
                            v,
                            k.beam
                            if v == 0 or jj == floor
                            else (k.grille((p.q + side) % 4, "长") if abs(v) < 3 else k.wall),
                            2,
                        )
            if not corner:
                p.put(u, h + 1, v, k.wing((p.q + (2 if u < 0 else 0)) % 4, grand > 0), 2)
    if not open_top:
        half = rx - hip
        for u in range(-half, half + 1):
            if outside(u, 0):
                continue
            q = (p.q + (2 if u < 0 else 0)) % 4
            p.put(u, cy, 0, k.crest(q, abs(u) == half, grand > 0, low_crest), 2)
            if abs(u) == half and (grand or rx >= 5):
                p.put(u, cy + 1, 0, k.chi(q) if grand else k.wing(q), 2)
        for u in (-half, half):
            if outside(u, 0):
                continue
            for j in range(h + profile(max(0, hip - 1))[1], cy):
                if not p.get(u, j, 0) or p.get(u, j, 0) == k.half(True):
                    p.put(u, j, 0, k.beam, 2)
    return cy + 2


def facade(p, width, height, mode="wall", span=4, grade=0, trim="方", center=0):
    """外缘在 v=0，开口回让在柱网之内。"""
    k = p.k
    posts = divisions(-width, width, span)
    for u in range(-width, width + 1):
        p.put(u, height, 0, k.beamx(p.q, grade > 0))
    for i, (left, right) in enumerate(zip(posts, posts[1:])):
        mid = (left + right) * 0.5
        if mode in ("open", "shop") or mode == "arcade" and i % 2 == 0:
            continue
        isdoor = mode in ("door", "door2", "hall") and (left < center < right or left == center or right == center)
        for u in range(left + 1, right):
            if isdoor and (mode == "hall" or abs(u - center) <= 1):
                for y in range(height):
                    p.put(u, y, 0, None)
                p.put(u, height - 1, 0, k.grille(p.q, "长", False))
                continue
            iswindow = mode not in ("solid", "fire") and (
                mode in ("gallery", "screen", "hall", "living") or abs(u - mid) < 1.1
            )
            for y in range(height):
                if y == 0:
                    state = k.panel(p.q) if mode in ("gallery", "screen") else k.st
                elif iswindow and y < height - 1:
                    state = k.grille(p.q, trim, mode != "gallery" or i % 2 == 0)
                elif y == height - 1 and mode in ("gallery", "screen", "hall"):
                    state = k.grille(p.q, "长")
                else:
                    state = k.paint if mode == "fire" or grade > 1 else k.wall
                p.put(u, y, 0, state)
    for u in posts:
        if mode in ("door", "door2", "hall") and u == center:
            for j in range(height):
                p.put(u, j, 0, None)
            p.put(u, height, 0, k.beamx(p.q, True))
            continue
        p.pillar(u, 0, 0, height, grade)
    return posts


def highwall(p, rx, rz, h, front="door", rear="wall", side="wall", grade=0, span=4, trim="方"):
    facade(p.local(-rx, 0, 0, 3), rz, h, side, span, grade, trim=trim)
    facade(p.local(rx, 0, 0, 1), rz, h, side, span, grade, trim=trim)
    facade(p.local(0, 0, -rz, 2), rx, h, rear, span, grade, trim=trim)
    posts = facade(p.local(0, 0, rz), rx, h, front, span, grade, trim=trim)
    return posts


def lip(p, extent, base, depth=2, grand=0, posts=()):
    k = p.k
    for u in range(-extent, extent + 1):
        for v in range(1, depth + 1):
            if v >= depth - 1:
                p.join(u, base, v, k.tile_stock, "drip" if v == depth else "roll_high", tag=2)
            else:
                p.put(u, base + 1, v, k.half(), 2)
        if u in posts:
            p.put(u, base - 1, 1, k.support(p.q, grand), 2)


def patio(p, posts, h, deep=2, grand=0, rails=False):
    k = p.k
    for u in range(posts[0], posts[-1] + 1):
        p.put(u, h, deep, k.beamx(p.q, grand))
        if rails:
            p.put(u, 0, deep, k.rail(p.q, grand))
    for u in posts:
        p.pillar(u, deep, 0, h, grand)
        for v in range(1, deep):
            p.put(u, h, v, k.beamx((p.q + 1) % 4))
        p.put(u, h, deep + 1, k.support(p.q, grand), 2)


def bench(p, extent, ends=True):
    k = p.k
    for u in range(-extent, extent + 1):
        p.put(u, 0, 0, stair("spruce", p.q + 2))
    if ends:
        for u in (-extent - 1, extent + 1):
            p.put(u, 0, 0, k.panel(p.q))


def guardhouse(p):
    """城门内的敞口值房。两盏灯贴边柱，案几和长凳靠后，门前留出通道。"""
    k = p.k
    p.level(-3, -2, 3, 2, k.st)
    p.fill(-2, -1, -1, 2, -1, 1, k.floor)
    highwall(p, 3, 2, 3, front="open", span=6)
    for side in (-1, 1):
        p.put(side * 3, 3, 3, k.support(p.q), 2)
        p.light(side * 2, 2, 2, "白")
    roof(p, 4, 3, 4, hip=1)
    bench(p.local(-1, 0, -1), 1, ends=False)
    for u in (1, 2):
        p.put(u, 0, -1, k.counter(p.q))
    p.put(2, 1, -1, k.goods(p.q, "书"))
