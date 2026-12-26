"""分阁的连廊。先铺桥面和屋盖，院路施工完毕再接廊柱、栏片。"""
from tools.architecture_kit import Piece
from .model import roof


def covered(model, x0, x1, z0, z1, feet, beam):
    """以两道檐枋承接坡瓦的外沿，桥面和屋脊可以分别定高。"""
    w, d = x1-x0+1, z1-z0+1
    model.floor(x0, feet, z0, w, d, "floor", "arch")
    if w > d:
        for z in (z0, z1):
            model.box(x0, beam, z, w, 1, 1, "beam", "arch")
    else:
        for x in (x0, x1):
            model.box(x, beam, z0, 1, 1, d, "minecraft:dark_oak_log[axis=z]", "arch")
    roof(model, x0, beam, z0, w, d, "sweeping_eave_roof")


def lingyue(model):
    # 西榭侧门开向短廊。主廊到上岛台阶为止，楼内仍铺四格标高的原楼板。
    model.clear(22, 1, 18, 3, 4, 3)
    model.box(23, 5, 18, 1, 1, 3, "minecraft:dark_oak_log[axis=z]", "arch")
    for z in (17, 21):
        model.clear(24, 2, z, 1, 1, 1)
    covered(model, 24, 31, 17, 21, 1, 6)
    covered(model, 32, 36, 17, 40, 2, 7)
    model.floor(32, 2, 41, 5, 2, "floor", "arch")
    # 岛东面窄水道上的联络小桥与补给楼的台面等高。
    model.floor(37, 2, 27, 2, 5, "floor", "arch")
    for x in (32, 36):
        for z in (17, 23, 32, 40):
            model.put(x, 0, z, Piece("cedar", "post").state(wet=True, flooded=True), "base")


def lingyue_piers(f):
    # 岸边五格路从短廊下横穿，不能在路上接栏片。
    for z in (17, 21):
        f.pier(24, z, 1, 5)
        f.pier(30, z, 1, 5)
    for x in (32, 36):
        for z in (17, 23, 32, 40):
            # 西面两根柱子正对短廊下檐，柱头降低一格。
            f.pier(x, z, 2, 5 if x == 32 and z in (17, 23) else 6)
        for z in (*range(24, 27), *range(37, 40)):
            f.put(x, 2, z, "cedar", "rail", 1)
    for z in (*range(18, 23), *range(33, 37)):
        f.put(36, 2, z, "cedar", "rail", 1)
    for z in range(27, 32):
        f.put(32, 2, z, "cedar", "rail", 1)
    for z in (27, 31):
        for x in (36, 37, 38):
            f.put(x, 2, z, "cedar", "rail")


def beiyuan(model):
    # 挑廊沿前楼二层出门。院中外梯占东边三格，西边仍能直走。
    model.clear(48, 9, 23, 2, 4, 3)
    model.floor(48, 9, 24, 2, 3, "floor", "arch")
    covered(model, 47, 53, 26, 56, 9, 13)
    model.clear(50, 8, 29, 3, 1, 6)
    # 后楼的一层高十一格。挑廊在半层处转入，靠东山墙下到存档层。
    model.floor(41, 9, 53, 6, 4, "floor", "upper")
    model.clear(45, 9, 53, 3, 4, 4)
    model.box(46, 13, 53, 1, 1, 4, "minecraft:dark_oak_log[axis=z]", "upper")
    for n in range(5):
        model.box(42, 4, 48+n, 2, n, 1, "floor", "arch")
        model.box(42, 4+n, 48+n, 2, 1, 1, "stairs", "arch")
    for x in (47, 53):
        for z in (28, 35, 42, 50, 56):
            base = 1 if z < 37 else 4
            model.box(x, base, z, 1, 8-base, 1, "column", "arch")


def beiyuan_piers(f):
    for x in (47, 53):
        for z in (28, 35, 42, 50, 56):
            f.pier(x, z, 9, 12)
        for z in range(27, 56):
            if z not in (28, 35, 42, 50) and not (x == 47 and z >= 53):
                f.put(x, 9, z, "pine", "rail", 1)
    for x in range(41, 47):
        f.put(x, 9, 56, "pine", "rail")
    for x in range(48, 53):
        f.put(x, 9, 56, "pine", "rail")
    for z in range(53, 56):
        f.put(41, 9, z, "pine", "rail", 1)
    for x in (42, 45):
        f.pier(x, 55, 4, 7)


def donghai(model):
    # 西接办事厅，东通外勤院。南北主路在西口升两格，第二个岔口已与东院齐平。
    model.clear(40, 1, 24, 3, 5, 5)
    model.clear(69, 3, 50, 3, 5, 5)
    model.box(41, 6, 24, 1, 1, 5, "minecraft:dark_oak_log[axis=z]", "arch")
    model.box(70, 8, 50, 1, 1, 5, "minecraft:dark_oak_log[axis=z]", "arch")
    covered(model, 42, 52, 23, 29, 1, 7)
    covered(model, 53, 59, 23, 70, 3, 8)
    model.clear(53, 2, 23, 7, 1, 7)
    model.floor(53, 1, 23, 7, 7, "floor", "arch")
    covered(model, 60, 69, 49, 55, 3, 8)
    # 高桥的木桩穿过水面，靠岸的柱子落在两院已有台基上。
    for x, ends in ((53, (35, 42, 49, 55, 62, 68)),
                    (59, (35, 42, 49, 55, 62, 68)), (65, (49, 55))):
        for z in ends:
            model.put(x, 0, z, Piece("cedar", "post").state(wet=True, flooded=True), "base")
            model.put(x, 1, z, Piece("cedar", "post").state(), "base")


def donghai_piers(f):
    # 让开两个侧门，木栏接到各处台阶的第一步为止。
    for z in (23, 29):
        for x in (44, 51):
            f.pier(x, z, 1, 6)
        for x in range(45, 51):
            f.put(x, 1, z, "greenwood", "rail")
    for x in (53, 59):
        for z in (23, 29):
            f.pier(x, z, 1, 6 if x == 53 else 7)
        for z in (35, 42, 49, 55, 62, 68):
            f.pier(x, z, 3, 7)
        for z in range(30, 69):
            if z in (35, 42, 49, 55, 62, 68) or (x == 59 and 49 < z < 55):
                continue
            f.put(x, 3, z, "greenwood", "rail", 1)
    for z in range(24, 29):
        f.put(59, 1, z, "greenwood", "rail", 1)
    for z in (49, 55):
        f.pier(65, z, 3, 7)
        f.pier(68, z, 3, 7)
        for x in (60, 61, 62, 63, 64, 66, 67):
            f.put(x, 3, z, "greenwood", "rail")


def galleries(model, region):
    if region == "lingyue":
        lingyue(model)
    elif region == "beiyuan":
        beiyuan(model)
    elif region == "donghai":
        donghai(model)
    elif model.spec.get("bridges"):
        raise ValueError(("缺少分阁连廊图纸", region))
