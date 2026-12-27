"""七处留地的整块铺面。局部坐标从各自留地西北角起算，所有材料都铺在同一层。"""

from .craft import GRASS, mc
from tools.province_capitals.blueprint_plan.road_surfaces import RoadSurfaces


def donghuang(x, z, paving):
    # 西、南两面接巷口与集场，东北角顺着谷底草地退进，石坪只在临草一侧收边。
    edge = min(23-x, z-9, z+4-x)
    if edge < -3:
        return GRASS
    if edge < -1:
        return mc("granite")
    if edge < 0:
        return mc("polished_granite")
    return paving.profile["main"]


def lingyue(x, z, paving):
    # 两道岩肩从西侧崖边伸进草坡，东侧的落脚石正对歇脚院。
    cliff = (4, 6, 10, 12, 12, 10, 7, 6, 5, 3, 3, 4, 7, 7, 6, 4, 3, 1)
    moss = (5, 9, 12, 14, 15, 14, 10, 9, 8, 6, 5, 8, 10, 10, 9, 7, 5, 3)
    if x < cliff[z//2]:
        return mc("stone")
    if x < moss[z//2]:
        return mc("mossy_cobblestone")
    landing = (12, 12, 12, 12, 10, 10, 8, 6, 4)
    offset = abs(z-24)
    if offset < len(landing) and x >= 32-landing[offset]:
        return paving.profile["civic"]
    return GRASS


def beiyuan(x, z, paving):
    # 北头连着墙下的雪地。南边与暖炉院相对的地方扫开一小片，背风侧积雪留得更厚。
    swept = (2, 3, 3, 4, 8, 9, 11, 12, 12, 10, 8, 7, 8, 5, 4, 2)
    depth = 35-z
    if depth >= swept[x//2]:
        return mc("snow_block")
    if depth >= swept[x//2]-2:
        return paving.profile["shoulder"]
    return paving.profile["main"]


def donghai(x, z, paving):
    # 顺着南岸折回东侧，西边给洗网池对面的石坪留出宽口。
    if z >= 32 or x >= 29 or x+z >= 56:
        return paving.profile["shore"]
    if (z >= 27 and x <= 9) or (z >= 19 and x <= 3):
        return paving.profile["shore"]
    return paving.profile["main"]


def ximo(x, z, paving):
    # 夯砂从驼棚前一直铺到汲水院一侧，东墙脚和南边的散沙顺风推入。
    drift = (3, 5, 8, 8, 6, 5, 4, 6, 8, 11, 10, 8, 9, 12, 14, 16)
    south = (2, 3, 3, 4, 5, 4, 3, 2, 2, 3, 5, 6, 8, 8, 7, 6, 6, 5)
    east_edge = 35-x-drift[z//2]
    south_edge = 31-z-south[x//2]
    edge = min(east_edge, south_edge)
    if edge < 0:
        return mc("sand")
    if edge < 2:
        return paving.oriented(paving.profile["edge"], "z" if east_edge < south_edge else "x")
    return paving.profile["main"]


def nanjiang(x, z, paving):
    # 北沿接晒药场，向东折到干栏竹梯前。草地沿西南角保留，泥砖在转折处收口。
    # 三段折角分别给出西边界、南边界和横向收边终点，内侧的砖面连成一片。
    for start, end, turn in ((4, 9, 14), (12, 14, 23), (21, 31, 32)):
        if z >= end:
            continue
        if x < start:
            return GRASS
        if x < start+2:
            return paving.oriented(paving.profile["edge"])
        if z >= end-2 and x < turn:
            return paving.oriented(paving.profile["edge"], "x")
        return mc("mud_bricks")
    return GRASS


def moyu(x, z, paving):
    # 玄岩台沿与西侧入户石阶对齐，铜线嵌在台沿和深板岩接缝里。
    if x < 4 or x > 26 or (x < 8 and 14 <= z <= 26):
        return mc("polished_blackstone_bricks")
    if x in (4, 26) or (x == 8 and 13 <= z <= 27):
        return paving.oriented(paving.profile["civic"])
    if 4 < x < 8 and z in (13, 27):
        return paving.oriented(paving.profile["civic"], "x")
    return mc("polished_deepslate")


SURFACES = {
    "donghuang": (donghuang, "暖灰石坪接到集场前，东北角保留草地，交界处用红花岗岩收边。"),
    "lingyue": (lingyue, "西边的山岩和苔石顺着崖脚伸入草地，东侧青石板对着歇脚院。"),
    "beiyuan": (beiyuan, "雪面从城墙下一直延伸到巷边，暖炉院对面露出一片寒青石。"),
    "donghai": (donghai, "船架对面铺盐白石，海青色的岸石沿南侧转角包住石坪。"),
    "ximo": (ximo, "驼棚前的夯砂地与汲水院相接，东面和南面留有风吹来的散沙。"),
    "nanjiang": (nanjiang, "晒药场旁的泥砖地转向干栏竹梯，西南角的草地和泥砖之间铺苔纹石。"),
    "moyu": (moyu, "台屋前铺深板岩，沿两侧的黑石砖嵌入暗铜线。"),
}


def reserve_floor(plan):
    left, top, width, depth = plan["reserve"]
    pattern, note = SURFACES[plan["id"]]
    paving = RoadSurfaces(plan["id"], [], {}, {})
    blocks = {(left+x, -1, top+z): pattern(x, z, paving)
              for x in range(width) for z in range(depth)}
    return blocks, note
