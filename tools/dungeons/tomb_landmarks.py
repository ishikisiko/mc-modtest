"""三座新地宫的入口、挑空大厅和主墓内部构件，使用古陵原有材质与雕件。"""

from . import tomb
from .craft import arch, casket, hip_roof, lamp, stone_lamp, suspended


def burial_floor(vault, layout):
    """按祭台的朝向先建主墓，再旋转整组殉器室和机关。"""
    if layout == "rift":
        # 入场即能看到悬棺；两道裂沟内低一格，走到尽头可以重新登上祭台。
        for side in (-1, 1):
            for z in (-15, -25, -37):
                x = side * 13
                vault.fill(None, x - 2, 3, z - 3, x + 2, 3, z + 3)
                vault.floor("dark", x - 2, 3, z - 3, x + 2, z + 3)
                for t in (-1, 1):
                    vault.box("brass", x + t * 2, 3, z, 0.34, 0.55, 7)
                    vault.box("iron", x + t * 1.32, 10, z, 0.37, 6.5, 0.37)
                vault.box("tomb", x, 9.5, z, 3.25, 0.56, 5.6)
                casket(vault, x, 10, z, 1.62, True)
            # 把两处殉器室的门移到主殿两端，横廊穿过悬棺下方。
            vault.fill("basalt", side * 20, 3, -31, side * 24, 11, -25)
    elif layout == "tide":
        # 主台环水；十字石桥把落脚点接到两座殉器室。
        for x in range(-17, 18):
            for z in range(-33, -9):
                if x * x + (z + 26) ** 2 <= 70 or abs(x) <= 2 or abs(z + 28) <= 2:
                    continue
                vault.set("pond", x, 3, z)
        for x in (-14, 14):
            for z in (-18, -32):
                vault.oct("jade2", x, 3, z, 2)
                tomb.column(vault, x, 4, z, 12, 1.6)
                lamp(vault, x, 8, z + 1.6, 1.18, True, 2.5)
        for z in (-30, -26):
            vault.floor("brass", -17, 4, z, -9, z)
            vault.floor("brass", 9, 4, z, 17, z)
    elif layout == "spire":
        # 两条高廊在主殿入口上方相接，形成一条能绕过祭台的路线。
        for side in (-1, 1):
            x = side * 14
            vault.floor("wood", x - 2, 11, -30, x + 2, -12)
            for z in (-29, -22, -15):
                for dx in (-2, 2):
                    tomb.column(vault, x + dx, 4, z, 6, 1.05, True)
                vault.box("wine", x, 9.6, z, 5.5, 0.85, 0.88)
                lamp(vault, x, 8, z, 0.91, False, 1.8)
        vault.floor("wood", -14, 11, -15, 14, -11)
        for z in (-15, -11):
            vault.floor("brass", -14, 11, z, 14, z)
            vault.box("wine", 0, 9.5, z, 29, 0.61, 0.97)


def deck(g, x, y, z, rx, rz, open_air=False, octagon=False):
    if open_air:
        if octagon:
            g.oct("basalt", x, y - 3, z, rx - 1, height=2)
            for mat, rad in (
                ("flag", rx),
                ("dark", rx - 1),
                ("jade2", rx - 2),
                ("flag", rx - 3),
            ):
                g.oct(mat, x, y - 1, z, rad)
        else:
            g.fill(
                "basalt", x - rx + 1, y - 3, z - rz + 1, x + rx - 1, y - 2, z + rz - 1
            )
            g.floor("flag", x - rx, y, z - rz, x + rx, z + rz)
            for j in (-1, 1):
                g.floor(
                    "jade2",
                    x - rx + 1,
                    y,
                    z + j * (rz - 1),
                    x + rx - 1,
                    z + j * (rz - 1),
                )
                g.floor(
                    "jade2",
                    x + j * (rx - 1),
                    y,
                    z - rz + 1,
                    x + j * (rx - 1),
                    z + rz - 1,
                )
    else:
        tomb.chamber(g, x, y, z, rx, rz, 10, octagon)
    for sx in (-1, 1):
        for sz in (-1, 1):
            xx, zz = x + sx * (rx - 3), z + sz * (rz - 3)
            tomb.column(g, xx, y, zz, 7 if open_air else 10, 1.37, True)
            lamp(g, xx - sx * 1.2, y + 4.4, zz, 1.08, sz < 0, 2)
    g.oct("patina", x, y - 1, z, 4, 3)
    g.oct("brass", x, y - 1, z, 2, 1)


def shaft(g, x, z, rx, rz, bottom, top):
    # 只移除开口内的原有山体与植被，崖壁、水脉和地面建筑仍由同一座山提供。
    g.fill(None, x - rx, bottom, z - rz, x + rx, top, z + rz)
    g.parts = [
        p
        for p in g.parts
        if not (
            x - rx <= p[1] <= x + rx
            and bottom <= p[2] <= top
            and z - rz <= p[3] <= z + rz
        )
    ]


def rift(g):
    # 两排石阙之间悬着第一具铜棺，祭殿外沿也露出同样的锁链。
    for s in (-1, 1):
        for z in (-61, -57):
            tomb.column(g, s * 6, 70, z, 16, 1.47)
            g.box("granite", 0, 85, z, 16.5, 0.95, 1.49)
            g.box("brass", 0, 86, z, 16.75, 0.38, 1.6)
            g.beam("iron", (s * 3, 80, z), (s * 5.5, 85, z), 0.36)
            lamp(g, s * 4, 82.27, z, 1.25, False, 2.73)
        g.box("iron", s * 3, 77.83, -59, 0.63, 2.91, 5)
        for z in (-12, -6):
            g.box("iron", s * 5, 62, z, 0.44, 7, 0.44)
            lamp(g, s * 5, 62, z, 1.38, True)
    for m, y, w, h, d in (
        ("bronze", 78, 8, 1, 4.1),
        ("cedar", 79, 7.5, 1.5, 4),
        ("patina", 80.5, 8.2, 0.53, 4.2),
        ("dark", 81, 6, 0.5, 3),
    ):
        g.box(m, 0, y, -59, w, h, d)
    shaft(g, 0, 19, 26, 13, 20, g.h - 1)
    g.floor("deepwater", -26, 20, 6, 26, 32)
    for side in (-1, 1):
        for i in range(4):
            x = side * (25 - i)
            for z in (7, 30):
                g.fill("basalt", x - 1, 20, z - 1, x + 1, 56 + i * 3, z + 1)
                g.floor("jade2", x - 1, 57 + i * 3, z - 1, x + 1, z + 1)
        for z in (11, 25):
            for y in (24, 34, 52):
                g.box("granite", side * 25, y, z, 3, 1.4, 7)
                for off in (-2, 0, 2):
                    casket(g, side * 25, y + 1.4, z + off, 1.12)
        for level in (28, 47, 60):
            for z in (6, 32):
                g.box("granite", side * 13, level, z, 25, 0.75, 1.6)
                g.box("patina", side * 13, level + 0.72, z, 25, 0.26, 1.72)
                g.box("brass", 0, level, z, 1.6, 1, 1.87)
                for x in (5, 17):
                    g.beam(
                        "granite",
                        (side * x, level, z),
                        (side * (x + 5), level - 4, z),
                        0.92,
                    )
                    if level == 60:
                        g.box("basalt", side * (x + 5), 20, z, 1.83, 42, 1.73)
        # 断谷的两具悬棺落在横桥下方，压在下层台阶视线之上。
        cx = side * 12
        for i in (-1, 1):
            for z in (14, 22):
                x = cx + i * 2
                g.beam("iron", (x, 35, z), (side * 20, 63, z + i * 3), 0.39)
                g.box("brass", x, 34.4, z, 1.04, 0.85, 1.2)
            g.beam(
                "dark", (side * 22, 63, 18 + i * 7), (side * 20, 63, 18 + i * 7), 0.85
            )
        g.box("dark", side * 20, 62.5, 18, 1.31, 1.1, 25)
        for y, w, d, h, mat in (
            (32, 5, 13, 1, "dark"),
            (33, 4.5, 12, 2, "wood"),
            (35, 5.2, 13, 0.5, "brass"),
            (35.5, 4.6, 12, 1.5, "patina"),
            (37, 3.2, 10, 0.5, "bronze"),
        ):
            g.box(mat, cx, y, 18, w, h, d)
        for z in (14, 18, 22):
            g.box("bronze", cx, 31.9, z, 5.5, 5.4, 0.58)
            for i in (-1, 1):
                g.box("ember", cx + i * 2.83, 33.9, z, 0.32, 1.15, 0.91)
        for z in (14, 22):
            # 铜桩分列桥头，给五格宽的长阶留出正面出口。
            suspended(g, (side * 20, 63, z), (side * 3, 50, z), 3.2, "iron", 0.35)
            g.box("bronze", side * 3, 45, z, 1.15, 5.64, 1.15)
        g.fill("basalt", side * 24 - 2, 20, 16, side * 24 + 2, 37, 20)
        tomb.column(g, side * 21, 38, 13, 23, 1.67)
        g.fill("granite", side * 6, 20, 12, side * 7, 23, 22)
    deck(g, 0, 46, 19, 11, 5, True)
    deck(g, 0, 25, 17, 8, 8, True, True)
    deck(g, 0, 25, -23, 11, 9)
    for x in (-7, 7):
        for z in (-26, -20):
            tomb.guardian(g, x, 25, z, 1 if x < 0 else -1)
    for z in (9, 28):
        arch(g, 0, 48, z, 20, 11, "patina", 1.58)
        arch(g, 0, 47.8, z, 20, 11, "brass", 0.42)
    for s in (-1, 1):
        for z in (15, 22):
            g.beam("iron", (8 * s, 43, z), (20 * s, 63, z), 0.36)
            lamp(g, 8 * s, 41, z, 1.32, False, 3.2)


def tide(g):
    # 神道由穿水的堤桥引向山门，外闸的双轮与地宫水闸相呼应。
    for s in (-1, 1):
        g.floor("water", s * 8, 70, -61, s * 15, -57)
        tomb.waterwheel(g, s * 10, 75, -59, 4.83, -s)
        g.box("dark", s * 10, 74.48, -59, 6.4, 1.04, 1.35)
        for x in (7, 13):
            g.fill("granite", x * s, 69, -60, x * s, 75, -58)
            g.box("brass", x * s, 75, -59, 1.3, 0.62, 3.22)
            stone_lamp(g, x * s, 76, -59, True)
        for z in (-11, -5):
            g.floor("pond", s * 3, 57, z, s * 7, z + 2)
        g.floor("jade2", s * 3, 57, -13, s * 3, -3)
    shaft(g, 0, 30, 48, 23, 20, 54)
    shaft(g, -7, 24, 8, 8, 55, g.h - 1)
    g.floor("pond", -48, 20, 7, 48, 53)
    for x in (-22, 7, 24):
        for z in (15, 27, 47):
            g.oct("basalt", x, 19, z, 2, height=5)
            g.oct("jade2", x, 24, z, 2)
            tomb.column(g, x, 25, z, 29, 2.1)
            lamp(g, x - 1.34, 32.4, z, 1.38, True, 4)
    # 闸门由成对的轴轮和竖直铜框组成，木栈道从轮组中央穿过。
    for x in (7, 21):
        tomb.waterwheel(g, x, 27, 42, 6)
        for a in (-3, 3):
            g.fill("log", x + a, 19, 41, x + a, 30, 43)
            g.box("brass", x + a, 28.7, 42, 1.38, 0.51, 3.4)
        g.box("dark", x, 30, 42, 8, 0.83, 2)
        for z in (35, 49):
            g.fill("granite", x + 1, 20, z, x + 2, 53, z + 1)
            g.fill("aqua", x, 20, z, x, 53, z + 1)
    deck(g, 33, 35, 7, 10, 7)
    deck(g, -7, 27, 25, 9, 8, True)
    deck(g, 14, 24, 42, 8, 8, True)
    for s in (-1, 1):
        for k in (-1, 1):
            tomb.column(g, -7 + s * 7, 19, 25 + k * 6, 8, 1.82)
            tomb.column(g, -7 + s * 7, 27, 25 + k * 6, 9, 1.45)
            g.box("brass", -7 + s * 7, 33.1, 25 + k * 6, 1.91, 0.52, 1.91)
            lamp(g, -7 + s * 5, 34, 25 + k * 6, 1.4, True, 2)
        for z in (15, 28, 45):
            g.box("granite", s * 43, 22, z, 1.5, 0.73, 8.5)
        g.fill("basalt", s * 46, 20, 17, s * 48, 54, 26)
        for off in range(4):
            g.fill("aqua", s * 45, 20, 19 + off, s * 45, 54, 19 + off)
    for z in (19, 31):
        g.box("lacquer", -7, 35, z, 18, 1.15, 1.36)
        g.box("brass", -7, 34.7, z, 18, 0.26, 1.4)
    hip_roof(g, -7, 36, 25, 9, 8, 5, style="tomb")
    g.oct("patina", -7, 27, 25, 2)
    tomb.censer(g, -7, 28, 25, 1.25, True)
    for x in (-16, -1):
        for z in (17, 33):
            g.fill("jade2", x, 19, z, x, 27, z)
            stone_lamp(g, x, 28, z, True)
    for z in (10, 22, 34, 46):
        for x in (-25, 25):
            g.box("cedar", x, 20.2, z, 3.75, 0.39, 1.6)
            g.box("wood", x, 20.5, z, 2.55, 0.24, 1.1)
            lamp(g, x + 1.45, 21.55, z, 0.62, True, 0, False)


def spire(g):
    for s in (-1, 1):
        for z in (-61, -56):
            tomb.column(g, s * 6, 70, z, 12, 1.6, True)
            g.box("wine", s * 6, 71.4, z, 1.7, 7.9, 1.7)
            lamp(g, s * 4, 79.3, z, 1.6, False, 2.5)
            g.box("brass", s * 6, 79.4, z, 2.65, 0.44, 2.65)
        for z in (-14, -4):
            g.box("wine", s * 9, 58, z, 1.98, 8.6, 1.98)
        g.box("lacquer", s * 9, 66.5, -9, 2.2, 0.75, 13)
    for level, xr, zr in ((82, 10, 5), (88, 7, 4)):
        g.box("wine", 0, level - 1, -58.5, xr * 2 - 2, 1, 2 * zr - 2)
        hip_roof(g, 0, level, -58.5, xr, zr, 4, style="tomb")
    g.box("lacquer", 0, 84, -58.5, 9, 3.5, 3.6)
    g.box("brass", 0, 87, -58.5, 10, 0.55, 3.8)
    for x in (-4, 0, 4):
        lamp(g, x, 85.77, -61, 1.38, False, 1.5)
    shaft(g, 0, 24, 15, 18, 20, g.h - 1)
    g.floor("granite", -15, 21, 6, 15, 42)
    deck(g, -35, 42, 10, 10, 8)
    deck(g, 30, 42, -20, 10, 10)
    deck(g, -34, 22, 36, 11, 10)
    for x in (-41, -28):
        for z in (30, 36, 42):
            tomb.guardian(g, x, 22, z, 1 if x < -34 else -1)
    for dy, r, mat in (
        (0, 3, "bronze"),
        (1, 3, "patina"),
        (3, 2, "brass"),
        (4, 2, "dark"),
    ):
        g.oct(mat, 30, 45 + dy, -20, r, height=2)
    g.box("iron", 30, 49, -20, 1.7, 3, 1.7)
    # 由地底一直可见的楼阁。三重檐不封闭中央竖井，保留外绕梯。
    for y in (22, 32, 42):
        g.oct("basalt", 0, y - 2, 20, 10, 4 if y > 22 else -1)
        g.oct("wood", 0, y - 1, 20, 10, 4 if y > 22 else -1)
        g.oct("brass", 0, y - 1, 20, 10, 9)
        for sx in (-1, 1):
            for sz in (-1, 1):
                x, z = sx * 6, 20 + sz * 6
                tomb.column(g, x, y, z, 10, 1.6)
                lamp(g, x, y + 7.5, z - sz * 1.45, 1.24, False, 2.7)
            for r in (0, 1):
                g.box("lacquer", sx * (8 + r), y + 7 + r * 0.6, 20, 1.7, 0.92, 15)
                g.box("patina", 0, y + 7 + r * 0.6, 20 + sx * (8 + r), 15, 0.92, 1.7)
        for j in (-1, 1):
            for k in (-1, 1):
                g.box("red", j * 7.5, y + 2, 20 + k * 7.5, 0.52, 5.0, 0.52)
        for z in (16, 24):
            g.box("bronze", 0, y + 9, z, 14, 0.71, 0.64)
    hip_roof(g, 0, 52, 20, 10, 10, 7, style="tomb")
    for y in (53, 60):
        g.oct("granite", 0, y, 20, 3)
    for y, r in ((59, 3), (60, 2), (62, 1)):
        g.oct("brass", 0, y, 20, r, height=2)
    g.box("jade", 0, 63.9, 20, 1.18, 4, 1.18)
    for x in (-14, 14):
        for z in (6, 31, 40):
            tomb.column(g, x, 20, z, 32, 2.3)
        for z in (15, 26):
            g.box("lacquer", x, 46, z, 1.2, 1.8, 19)
    for i in range(4):
        cx = -8 if i % 2 else 8
        z = 34 + i * 2
        g.box("tomb", cx, 21, z, 10, 1.74, 1.8)
        g.box("brass", cx, 22.71, z, 10, 0.23, 1.8)


THEMES = {"rift": rift, "tide": tide, "spire": spire}
