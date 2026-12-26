"""九座行旅小结构共用的木作、石作、草顶和织物。"""
from math import ceil

PX = 1/16
# 匾额用的 11 像素点阵字，字形取自文泉驿点阵正黑。
GLYPHS = {
    "茶": "...#...#.../###########/...#...#.../.....#...../....#.#..../..##.#.##../##...#...##/..#######../...#.#.#.../..#..#..#../##..##...##",
    "望": "..#...####./...#..#..#./#####.####./..#...#..#./..###.####./..#..#...#./.#########./.....#...../..#######../.....#...../###########",
    "溪": ".#..#######/..#.#..#..#/.....#..##./#.....#..#./.#...####../..#...#..#./..#.#####.#/##.....#.../.#.########/.#....#.#../.#.###...##",
    "山": ".....#...../.....#...../.#...#...#./.#...#...#./.#...#...#./.#...#...#./.#...#...#./.#...#...#./.#...#...#./.#########./.#.......#.",
    "神": ".#......#../..#.....#../###########/...#.#..#.#/..#..######/..##.#..#.#/.##.##..#.#/#.#..######/..#.....#../..#.....#../..#.....#..",
    "土": ".....#...../.....#...../.....#...../.....#...../.#########./.....#...../.....#...../.....#...../.....#...../.....#...../###########",
    "地": "..#....#.../..#..#.#.../..#..#.#.#./####.#.###./..#..###.#./..#.##.#.#./..#..#.#.#./..#..#.###./..##.#.#..#/##...#....#/......#####",
    "庙": "......#..../.##########/.#........./.#....#..../.#.#######./.#.#..#..#./.#.#######./.#.#..#..#./.#.#..#..#./#..#######./#..#.....#.",
    "风": ".########../.#......#../.#....#.#../.#.#..#.#../.#..##..#../.#...#..#../.#..##..#../.#.#..#.#../.##...#.#.#/#........##/#.........#",
    "雨": "###########/.....#...../.....#...../.#########./.#...#...#./.#.#.#.#.#./.#..##..##./.##..##..#./.#.#.#.#.#./.#...#...#./.#...#..##.",
    "桥": "..#.....##./..#..###.../####...#.../..#.#######/.##...#.#../.###.#...#./#.#.#.#.#.#/#.#...#.#../..#...#.#../..#..#..#../..#.#...#..",
    "渡": ".#.....#.../..#.#######/....#.#.#../#..########/.#.##.#.#../..#.#.###../..#.#....../##..######./.#..#.#.#../.#.#...#.../.##.###.###",
    "寄": ".....#...../###########/#....#....#/#.#######.#/...#...#.../###########/........#../..####..#../..#..#..#../..####..#../......###..",
    "笺": "..#....#.../..####.####/.#.#..#.#../#...#..#.#./....######./.#####...../.....#####./.#####..#../......##..#/.....##...#/.####..####",
}

# 碑文用的 16 像素大字，同一套点阵。
BIG = {
    "东": ".....#......./.....#......./.....#......./#############/....#......../...#..#....../..#...#....../.#....#....../.###########./......#....../...#..#..#.../..#...#...#../.#....#....#./#.....#.....#/....#.#....../.....#.......",
    "荒": "....#.....#..../....#.....#..../###############/....#.#...#..../.......#......./###############/...#.........../...#.........../...##########../.............../...#...#...#.../...#...#...#.../...#...#...#.../..#....#...#..#/.#.....#...#..#/#......#....###",
    "灵": "..###########../............#../............#../...##########../............#../............#../..###########../.......#......./...#...#...#.../...#...#...#.../..#...#.#.#..../.....#...#...../....#.....#..../..##.......##../##...........##",
    "岳": ".........###.../...######....../...#.........../...#.........../...##########../...#....#....../...#....#....../...#....#....../###############/.......#......./.......#......./..#....#....#../..#....#....#../..#....#....#../..###########../............#..",
    "北": ".....#...#...../.....#...#...../.....#...#...../.....#...#...#./.....#...#..#../.#####...#.#.../.....#...##..../.....#...#...../.....#...#...../.....#...#...../.....#...#...../.....#...#....#/...###...#....#/###..#...#....#/.#...#....#####/.....#.........",
    "原": "..#############/..#.....#....../..#....#......./..#..#######.../..#..#.....#.../..#..#.....#.../..#..#######.../..#..#.....#.../..#..#.....#.../..#..#######.../..#.....#....../..#..#..#..#.../.#..#...#...#../.#.#..#.#....#./#......#.......",
    "海": ".......#......./..#....#......./...#...#######./...#..#......../#....#.######../.#.....#....#../.#..#..#.#..#../....#..#..#.#../...#.##########/...#...#....#../###...#..#..#../..#...#...#.#../..#...########./..#.........#../..#......#.#.../..........#....",
    "西": "###############/.....#...#...../.....#...#...../.....#...#...../..###########../..#..#...#..#../..#..#...#..#../..#..#...#..#../..#..#...#..#../..#.#.....###../..##........#../..#.........#../..#.........#../..###########../..#.........#..",
    "漠": ".......#...#.../..#....#...#.../...#.#########./...#...#...#.../#............../.#....#######../.#..#.#.....#../....#.#######../...#..#.....#../...#..#######../###......#...../..#..#########./..#.....#.#..../..#....#...#.../..#...#.....#../....##.......##",
    "南": ".......#......./.......#......./###############/.......#......./.......#......./.#############./.#..#.....#..#./.#...#...#...#./.#..#######..#./.#.....#.....#./.#.....#.....#./.#.#########.#./.#.....#.....#./.#.....#.....#./.#.....#...#.#./.#..........#..",
    "疆": "#####.#########/....#........../....#..#######./#####..#..#..#./#......#######./#......#..#..#./#####.#########/.#..#........../.#..#..#######./###.#..#..#..#./.#..#..#######./.##.#..#..#..#./#...#..#######./.#.#.........../..#...#########",
    "界": "...#########.../...#...#...#.../...#...#...#.../...#########.../...#...#...#.../...#...#...#.../...#########.../......#.#....../....##...##..../..##.#...#.##../##...#...#...##/.....#...#...../....#....#...../....#....#...../...#.....#.....",
}


def roll(*key):
    """与种子无关的固定散列，返回 0–1。"""
    n = 0
    for k in key:
        n = (n*31 + int(k*16) + 7) * 2654435761 % 4294967296
    return (n >> 8) % 997 / 997


def blotch(u, v, size=1.0, seed=0):
    """平滑的斑驳噪声，返回 0–1，用来剥墙皮、落积雪。"""
    u, v = u/size, v/size
    i, j = int(u//1), int(v//1)
    s, t = u-i, v-j
    s, t = s*s*(3-2*s), t*t*(3-2*t)
    near = [roll(i+a+64, j+b+64, seed) for b in (0, 1) for a in (0, 1)]
    return (near[0]*(1-s)+near[1]*s)*(1-t)+(near[2]*(1-s)+near[3]*s)*t


def boards(m, x0, z0, x1, z1, top, mat, seam, *, along="x", depth=.25, width=.5):
    """一块块铺的地板：板间留一像素缝，板头每隔三格错开。"""
    m.part(x0, top-depth, z0, x1, top-.125, z1, seam)
    lo, hi, a, b = (z0, z1, x0, x1) if along == "x" else (x0, x1, z0, z1)
    n = 0
    while lo < hi - .01:
        end = min(hi, lo+width)
        cut = a
        first = 1.5 if n % 2 else 3
        while cut < b - .01:
            stop = min(b, cut + (first if cut == a else 3))
            if b-stop < .6:
                stop = b
            tail = PX if stop < b else 0
            if along == "x":
                m.part(cut, top-.125, lo, stop-tail, top, end-PX, mat)
            else:
                m.part(lo, top-.125, cut, end-PX, top, stop-tail, mat)
            cut = stop
        lo, n = end, n+1


def pole(m, x, z, y0, y1, r, mat, foot=None, bands=()):
    """八角圆木。foot 为石础材质，bands 为箍的高度。"""
    k = max(PX, round(r*.6*16)/16)
    m.part(x-r, y0, z-k, x+r, y1, z+k, mat)
    m.part(x-k, y0, z-r, x+k, y1, z+r, mat)
    if foot:
        m.part(x-r-.1875, y0, z-r-.1875, x+r+.1875, y0+.1875, z+r+.1875, foot)
        m.part(x-r-.0625, y0+.1875, z-r-.0625, x+r+.0625, y0+.3125, z+r+.0625, foot)
    for y, height, band in bands:
        m.part(x-r-PX, y, z-k-PX, x+r+PX, y+height, z+k+PX, band)
        m.part(x-k-PX, y, z-r-PX, x+k+PX, y+height, z+r+PX, band)


def stroke(m, points, thick, mat):
    """逐像素的细斜线：沿变化最大的轴走，其余两轴取整，同一高度的连成一段。"""
    t = max(1, round(thick*16))
    runs = []
    for p, q in zip(points, points[1:]):
        p, q = [[v*16 for v in point] for point in (p, q)]
        axis = max(range(3), key=lambda i: abs(q[i]-p[i]))
        if p[axis] > q[axis]:
            p, q = q, p
        lo, hi = round(p[axis]), max(round(p[axis])+1, round(q[axis]))
        span = q[axis]-p[axis] or 1
        last = None
        for k in range(lo, hi):
            f = min(1, max(0, (k+.5-p[axis])/span))
            at = tuple(round(p[i]+(q[i]-p[i])*f-t/2) for i in range(3) if i != axis)
            if last and last[2] == at:
                last[1] = k+1
            else:
                last = [k, k+1, at]
                runs.append((axis, last))
    for axis, (lo, hi, at) in runs:
        box, others = [0]*6, [i for i in range(3) if i != axis]
        box[axis], box[axis+3] = lo-(t-1)//2, hi+t//2
        for i, v in zip(others, at):
            box[i], box[i+3] = v, v+t
        m.part(*(v/16 for v in box), mat)


def brace(m, a, b, thick, mat, across="z"):
    """斜撑。a、b 是 (横向, 高度)，across 指明构件所在平面的法向和中心。"""
    axis, c = across
    place = (lambda u, y: (u, y, c)) if axis == "z" else (lambda u, y: (c, y, u))
    stroke(m, [place(*a), place(*b)], thick, mat)


def line(m, a, b, thick, mat, sag=0, step=None):
    """绳索，可下垂。"""
    count = 1 if not sag else max(4, ceil(max(abs(q-p) for p, q in zip(a, b))/.5))
    points = []
    for i in range(count+1):
        t = i/count
        x, y, z = [p+(q-p)*t for p, q in zip(a, b)]
        points.append((x, y-sag*4*t*(1-t), z))
    stroke(m, points, thick, mat)


def seat(m, x0, z0, x1, z1, y, mat, leg, height=.4375):
    """条凳，长边方向自动判断。"""
    along = x1-x0 >= z1-z0
    for t in (.14, .86):
        if along:
            c = x0+(x1-x0)*t
            m.part(c-.09, y, z0+.06, c+.09, y+height, z1-.06, leg)
        else:
            c = z0+(z1-z0)*t
            m.part(x0+.06, y, c-.09, x1-.06, y+height, c+.09, leg)
    if along:
        m.part(x0+.2, y+.125, (z0+z1)/2-.06, x1-.2, y+.25, (z0+z1)/2+.06, leg)
    else:
        m.part((x0+x1)/2-.06, y+.125, z0+.2, (x0+x1)/2+.06, y+.25, z1-.2, leg)
    m.part(x0, y+height, z0, x1, y+height+.125, z1, mat)


def table(m, x0, z0, x1, z1, y, mat, leg, height=.75):
    for x in (x0+.12, x1-.12):
        for z in (z0+.12, z1-.12):
            m.part(x-.06, y, z-.06, x+.06, y+height-.125, z+.06, leg)
    m.part(x0+.1, y+height-.25, z0+.1, x1-.1, y+height-.125, z1-.1, leg)
    m.part(x0, y+height-.125, z0, x1, y+height, z1, mat)


def firewood(m, x0, z0, x1, z1, y, height, bark="bark", end="wood_end", along="x"):
    """劈柴垛：露出木口，层间错半根。"""
    size = .3125
    rows = int(height/size)
    lo, hi = (z0, z1) if along == "x" else (x0, x1)
    # 每根柴之间留着一像素缝，中间用一根压条串住。
    top = y+rows*size-2*PX
    if along == "x":
        m.part((x0+x1)/2-PX, y, lo+size/2, (x0+x1)/2+PX, top, hi-size/2, bark)
    else:
        m.part(lo+size/2, y, (z0+z1)/2-PX, hi-size/2, top, (z0+z1)/2+PX, bark)
    for j in range(rows):
        at = lo + (size/2 if j % 2 else 0)
        while at+size <= hi+.01:
            h = y+j*size
            inset = PX if roll(at, h, 3) < .4 else 0
            if along == "x":
                m.part(x0+inset+PX, h, at, x1-inset-PX, h+size-PX, at+size-PX, bark)
                m.part(x0+inset, h+PX, at+PX, x0+inset+PX, h+size-2*PX, at+size-2*PX, end)
                m.part(x1-inset-PX, h+PX, at+PX, x1-inset, h+size-2*PX, at+size-2*PX, end)
            else:
                m.part(at, h, z0+inset+PX, at+size-PX, h+size-PX, z1-inset-PX, bark)
                m.part(at+PX, h+PX, z0+inset, at+size-2*PX, h+size-2*PX, z0+inset+PX, end)
                m.part(at+PX, h+PX, z1-inset-PX, at+size-2*PX, h+size-2*PX, z1-inset, end)
            at += size


def coursed(m, x0, z0, x1, z1, y0, tops, mats, *, cap=None, core="slate", course=.4375):
    """干砌石墙。tops 是沿长边每半格的墙高，形成参差的墙头；石块前后错一像素。"""
    along = x1-x0 >= z1-z0
    a, b = (x0, x1) if along else (z0, z1)
    height = lambda u: tops[min(len(tops)-1, int((u-a)/.5))]

    def block(u0, u1, ya, yb, inset, mat):
        if along:
            m.part(u0, ya, z0+inset, u1, yb, z1-inset, mat)
        else:
            m.part(x0+inset, ya, u0, x1-inset, yb, u1, mat)

    peak = max(tops)
    for k in range(ceil(peak/course)):
        low = y0+k*course
        u = a
        n = 0
        while u < b-.01:
            size = (.5, .75, 1.0, .875, .625)[int(roll(u, k, a, y0)*5)]
            end = b if b-u-size < .4 else u+size
            top = min(height((u+end)/2), peak)
            if k*course < top-.05:
                high = min(low+course, y0+top)
                block(u, end, low, high, PX*2, core)
                tint = mats[0 if roll(u, k, 5) < .68 else 1+int(roll(u, k, 9)*(len(mats)-1)) % max(1, len(mats)-1)] if len(mats) > 1 else mats[0]
                block(u, end-PX if end < b else end, low, high-(PX if high-low > .3 else 0), PX if roll(u, k, 2) < .38 else 0, tint)
            u, n = end, n+1
    if cap:
        u = a
        while u < b-.01:
            end = min(b, u+1)
            top = y0+min(height(u+.1), height(min(b-.1, end-.1)))
            if along:
                m.part(u, top, z0-PX, end-(PX if end < b else 0), top+.1875, z1+PX, cap)
            else:
                m.part(x0-PX, top, u, x1+PX, top+.1875, end-(PX if end < b else 0), cap)
            u = end


def thatch(m, x0, z0, x1, z1, height, straw="straw", dark="oak"):
    """分层压的草顶，坡沿 z 方向。每三排压一道草茬，草束宽窄和长短不一。height(x,z) 给出顶面。"""
    rows = round((z1-z0)*4)
    x = x0
    while x < x1-.01:
        wide = min((.25, .3125, .375, .4375)[int(roll(x, 3, 1)*4)], x1-x)
        if x1-x-wide < .2:
            wide = x1-x
        for j in range(rows):
            z = z0+j*.25
            h = height(x+wide/2, z+.125)
            down = 1 if height(x+wide/2, z+.375) < h else -1
            course = (j if down > 0 else rows-1-j) % 3
            level = h+(PX*2 if course == 2 else PX if course == 1 else 0)-(PX if roll(x, z, 4) < .3 else 0)
            ahead = [height(x+wide/2, z+.125+k*.25) for k in (-1, 1) if 0 <= j+k < rows]
            low = min([h-.3125]+[v-.1875 for v in ahead])
            m.part(x, low, z, x+wide, level, z+.25, dark if course == 2 and roll(x, z, 9) < .1 else straw)
        x += wide


def lobes(m, groups, bound, tones, low=0):
    """几团错开的树冠。bound 是 (x0,z0,x1,z1)，树干已占的位置不放叶子。"""
    x0, z0, x1, z1 = bound
    for a, b, c, rx, ry, rz in groups:
        for x in range(max(x0, int(a-rx)), min(x1, int(a+rx)+2)):
            for z in range(max(z0, int(c-rz)), min(z1, int(c+rz)+2)):
                for y in range(max(low, int(b-ry)), int(b+ry)+2):
                    d = ((x+.5-a)/rx)**2+((y+.5-b)/ry)**2+((z+.5-c)/rz)**2
                    if d > 1.18 or d > .8 and (x*17+y*11+z*7) % 7 == 0 or (x, y, z) in m.cells or (x, y, z) in m.fixed or (x, y, z) in m.frame.pieces:
                        continue
                    if any(p[0] < x+1 and p[3] > x and p[1] < y+1 and p[4] > y and p[2] < z+1 and p[5] > z for p in m.parts):
                        continue
                    m.cell(x, y, z, tones[0] if (x*5+y*7+z*9) % 17 > 4 else tones[-1], True)


def ribbon(m, x, y, z, direction, length, width, mat, phase=0, drop=.42, joined=False):
    """被风吹起的布幡，越往末端越细，边走边起伏。joined 让每一段和上一段的侧面接住。"""
    from math import sin
    steps = round(length/.1875)
    for i in range(steps):
        t = i/steps
        dy = -drop*t*length*.5+sin(i*.62+phase)*.12*t*2
        dz = sin(i*.55+phase*1.7)*.13*t*2
        w = width*(1-.55*t)
        a, b = sorted((x+direction*i*.1875, x+direction*(i+1)*.1875+direction*PX))
        last = sin((i-1)*.55+phase*1.7)*.13*max(0, i-1)/steps*2 if joined else dz
        m.part(a, y+dy-w, z+min(dz, last)-PX/2, b, y+dy, z+max(dz, last)+PX/2, mat)


def jar(m, x, z, y, r, height, mat, lid=None):
    """带肩的陶罐。"""
    m.part(x-r*.7, y, z-r*.7, x+r*.7, y+height*.25, z+r*.7, mat)
    m.part(x-r, y+height*.2, z-r, x+r, y+height*.68, z+r, mat)
    m.part(x-r*.75, y+height*.68, z-r*.75, x+r*.75, y+height*.82, z+r*.75, mat)
    m.part(x-r*.6, y+height*.82, z-r*.6, x+r*.6, y+height, z+r*.6, lid or mat)


def lantern(m, x, y, z, hang=.4, frame="dark_oak", glow="warm", size=.1875):
    """吊着的纸灯，四角木框。y 为灯底。"""
    s = size
    m.part(x-s, y, z-s, x+s, y+.0625, z+s, frame)
    m.part(x-s+PX, y+.0625, z-s+PX, x+s-PX, y+.4375, z+s-PX, glow)
    for dx in (-s, s-PX):
        for dz in (-s, s-PX):
            m.part(x+dx, y+.0625, z+dz, x+dx+PX, y+.4375, z+dz+PX, frame)
    m.part(x-s-PX, y+.4375, z-s-PX, x+s+PX, y+.5, z+s+PX, frame)
    m.part(x-s/2, y+.5, z-s/2, x+s/2, y+.5625, z+s/2, frame)
    if hang > .5625:
        m.part(x-PX/2, y+.5625, z-PX/2, x+PX/2, y+hang, z+PX/2, frame)


def glyph(m, char, x, y, z, mat, facing="south", thick=PX, font=None):
    """点阵字。x、y、z 是字的左下角，facing 为字面朝向。"""
    rows = (font or GLYPHS)[char].split("/")
    for j, row in enumerate(reversed(rows)):
        start = None
        for i, mark in enumerate(row+"."):
            if mark == "#" and start is None:
                start = i
            elif mark != "#" and start is not None:
                a, b, h = start*PX, i*PX, y+j*PX
                if facing == "south":
                    m.part(x+a, h, z, x+b, h+PX, z+thick, mat)
                elif facing == "north":
                    m.part(x-b, h, z-thick, x-a, h+PX, z, mat)
                elif facing == "west":
                    m.part(x-thick, h, z+a, x, h+PX, z+b, mat)
                else:
                    m.part(x, h, z-b, x+thick, h+PX, z-a, mat)
                start = None
