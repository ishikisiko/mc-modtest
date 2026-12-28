"""传送亭、城墙角楼、关顶木廊和马厩。门、石碑、栏门、驿马及台身沿用实景。"""

from tools.architecture_kit import Piece
from tools.province_capitals.regional.v2.common import rotate

from .roofs import cover, pitch, rect
from .sites import waystations


def post(h, x, z, top, *, great=False):
    cuts = ("plinth", "pier", "corbel") if great else ("foot", "post", "joint")
    for y in range(top + 1):
        cut = cuts[0] if y == 0 else cuts[2] if y == top else cuts[1]
        h.set((x, y, z), Piece("pine" if great else h.style.joinery, cut).state())


# 每处石碑边的陈设按它所接的街道指定。两个位置都在线内的长凳旁，不占进亭中线。
STATIONS = {
    "donghuang_01": ("书 · 陈列", "纸 · 陈列", "验货簿和待填的单子分放在两边的柜面上。"),
    "donghuang_03": ("茶 · 陈列", "枇杷竹篓", "回车坪旁加了一排长凳，茶水和枇杷放在两头。"),
    "lingyue_01": ("馒 · 陈列", "茶 · 陈列", "登上南关石阶就能在亭里坐下吃些干粮。"),
    "lingyue_03": ("草药竹篓", "彩釉小瓶", "一侧放药篓，另一侧的小柜摆着药瓶。"),
    "beiyuan_01": ("炉火", "茶 · 陈列", "南关风大，炉子和茶水都放在长凳旁。"),
    "beiyuan_02": ("稻谷竹篓", "书 · 陈列", "东仓用的粮样和账册分别放在两边，长凳留给等候卸车的人。"),
    "donghai_01": ("白瓷", "山果竹篓", "进南坊的行人可以在檐下歇脚，凳旁有白瓷和一篓山果。"),
    "donghai_02": ("茶 · 陈列", "书 · 陈列", "候船的长凳朝向亭内，凳旁设茶柜和登记处。"),
    "ximo_01": ("彩釉小瓶", "香 · 陈列", "工市的彩釉瓶和香料收在两排长凳的尽头。"),
    "ximo_02": ("卷毯", "枇杷竹篓", "两张长凳分别靠着卷毯和枇杷篓，留出中间的驿路。"),
    "nanjiang_01": ("山果竹篓", "茶 · 陈列", "南埠驿亭在两侧留座，摆上茶叶和一篓山果。"),
    "nanjiang_02": ("竹器竹篓", "青菜竹篓", "桥市的竹器和菜篓靠柱放，挑担的人可以从中间穿过。"),
    "moyu_01": ("陶 · 陈列", "茶 · 陈列", "两侧漆木柜上摆着南市的陶器和茶叶。"),
    "moyu_03": ("炉火", "白瓷", "高岸亭里靠长凳放了一只炭炉，对面柜上摆着白瓷。"),
}


def station(h):
    mid, _ = h.ctr
    # 原台子最外圈不一定完整。实有柱列以内保留石刻，候船亭退进一格落柱。
    columns = mid - 1
    left, right, note = STATIONS[h.key]
    for pos, state in h.original.items():
        x, y, z = pos
        if y < 0 or state.startswith("yuanxian:"):
            continue
        if y >= 5 or max(abs(x - mid), abs(z - mid)) <= columns:
            h.remove(pos, cover=y >= 4)
    for i in (1, h.w - 2):
        for j in (1, h.d - 2):
            post(h, i, j, 4, great=True)
        for n in range(2, h.w - 2):
            h.set((n, 4, i), h.ware("檐下叠梁"))
            h.set((i, 4, n), h.ware("檐下叠梁", 1))
        for j in (-1, 0, 1):
            h.set((i, 0, mid + j), Piece("cedar", "bench", 1).state(), decor=True)
        for j in (2, h.d - 3):
            h.set((j, 3, i), h.ware(h.style.light))
        # 两侧错开陈设，给长凳各留一端进出。宽亭的另一端添一张茶案。
        west = i == 1
        facing = 3 if west else 1
        dz = -2 if west else 2
        goods = left if west else right
        if goods == "炉火":
            h.set((i, 0, mid + dz), Piece("stove", "stove", facing).state(), decor=True)
            h.set((i, 0, mid - dz), Piece("logs", "logs", facing).state(), decor=True)
        else:
            h.set((i, 0, mid + dz), Piece(h.style.wood, "cabinet", facing).state(), decor=True)
            h.set((i, 1, mid + dz), h.ware(goods, facing), decor=True)
            if columns >= 4:
                h.set((i, 0, mid - dz), Piece(h.style.wood, "low", facing).state(), decor=True)
    tiles = {}
    rim = (
        0
        if all(
            (x, 4, z) not in h.blocks and (x, 5, z) not in h.blocks
            for x, z in rect(0, 0, h.w - 1, h.d - 1)
            if x in (0, h.w - 1) or z in (0, h.d - 1)
        )
        else 1
    )
    pitch(tiles, (rim, rim, h.w - 1 - rim, h.d - 1 - rim), 5, "x", hip=mid - 1)
    cover(h, tiles, 5, open_sides=True)
    h.details = [note, "石碑四周留出五格见方的落脚区。"]
    if h.w < waystations()[h.key]["size"]:
        h.details[0] = "四根柱子退到码头的石台内，" + note


# 按城墙施工图中的塔位编号，靠仓院的留粮样和账册，关口以换防和验单为主。
DUTIES = {
    "donghuang": (
        "arms",
        "fire",
        "desk",
        "ledger",
        "repair",
        "dispatch",
        "saber",
        "herbs",
        "fire",
        "grain",
        "ledger",
        "rice",
        "tea",
    ),
    "lingyue": ("tea", "arms", "desk", "fire", "dispatch", "herbs", "ledger", "saber", "repair", "rice"),
    "beiyuan": (
        "dispatch",
        "tea",
        "ledger",
        "arms",
        "desk",
        "repair",
        "saber",
        "winter",
        "grain",
        "ledger",
        "fuel",
        "rice",
        "arms",
    ),
}
EQUIPMENT = {
    "arms": ("剑 · 陈列", "换防时用的长剑摆在矮柜上，旁边留了一张长凳。"),
    "saber": ("刀 · 陈列", "值守用的刀放在栏边的柜子上，旁边可以坐下整装。"),
    "ledger": ("书 · 陈列", "交班的簿册放在栏边的矮柜上。"),
    "dispatch": ("纸 · 陈列", "传递关文用的纸张摊在案上，案前留座。"),
    "herbs": ("草药竹篓", "守军用的草药分装在竹篓里，搁在值班的矮柜上。"),
    "repair": ("备料锭", "靠栏的桌上放着修整兵器要用的金属锭。"),
    "grain": ("稻谷竹篓", "守仓的值班柜上留了一篓稻谷样品。"),
    "rice": ("面 · 陈列", "值夜的干粮放在矮柜上，旁边留了坐凳。"),
    "tea": ("茶 · 陈列", "歇脚的长凳旁摆着茶案。"),
    "winter": ("卷毯", "换岗用的毛毯卷好后搁在矮柜上。"),
    "fuel": ("炭薪竹篓", "火炉对面放了备用的炭篓。"),
}
DUTY_NOTES = {
    "desk": "记事的书案和坐垫放在后栏下。",
    "fire": "靠栏的炭炉旁堆着劈好的柴，旁边留了坐凳。",
    **{key: description for key, (_, description) in EQUIPMENT.items()},
}


def study_at(h, x, z, turn, kind):
    """值夜用具靠栏，留出贯通两侧的巡道。"""

    def set_at(i, v, height, state):
        dx, dz = rotate(i, v, turn)
        h.set((x + dx, height, z + dz), state, decor=True)

    if kind == "fire":
        set_at(-1, 0, 0, Piece("logs", "logs", turn).state())
        set_at(0, 0, 0, Piece("stove", "stove", turn).state())
        set_at(1, 0, 0, Piece("cedar", "bench", (turn + 1) % 4).state())
    elif kind == "desk":
        set_at(0, 0, 0, Piece(h.style.wood, "reading", turn).state())
        set_at(-1, 0, 0, Piece("indigo", "pad", turn).state())
    else:
        workbench = kind in ("repair", "dispatch", "tea")
        surface = h.ware("案 · 陈列", turn) if workbench else Piece(h.style.wood, "cabinet", turn).state()
        set_at(0, 0, 0, surface)
        set_at(0, 0, 1, h.ware(EQUIPMENT[kind][0], turn))
        set_at(1, 0, 0, Piece("cedar", "bench", turn).state())


def railing(h, x, z, y, state):
    """柱脚和栏片沿用原来各自的朝向，梯口、门和照明不变。"""
    base = state.partition("[")[0]
    if base.endswith("_fence"):
        return Piece(h.style.joinery, "rail", int("north=true" in state)).state()
    if base.endswith("_log"):
        if "axis=y" in state:
            if y == 0:
                return Piece("pine", "plinth").state()
            if "axis=y" not in h.original.get((x, y + 1, z), ""):
                return Piece("pine", "corbel").state()
            return Piece("pine", "pier").state()
        return h.ware("檐下叠梁", int("axis=z" in state))
    if base == "yuanxian:manor_town_warm_plaster":
        if y in (1, 2) and (x - h.ctr[0]) % 4 == 2:
            return h.ware("回格糊纸窗", 2 if z < h.ctr[1] else 0)
        return Piece(h.style.wall, "header" if y >= 3 else "infill", int(z == h.ctr[1])).state()
    if base.endswith(("_trapdoor", "_slab", "_stairs")) and ("oak" in state or "spruce" in state):
        return h.ware("出挑托木", 2 if z < h.ctr[1] else 0)
    return state


def watch(h):
    mx, mz = h.ctr
    roofs = []
    if h.role == "tower":
        snow = h.region == "beiyuan"
        roofs.append(((0, 0, h.w - 1, h.d - 1), 4, 2 if snow else 4))
    elif h.key == "gate_donghuang-south":
        roofs.append(((0, 1, 22, 12), 4, 3))
    elif h.key == "gate_donghuang-north":
        roofs.extend(((x - 5, 0, x + 5, 8), 4, 2) for x in (5, 23))
    elif h.region == "lingyue":
        roofs.extend([((0, 1, 12, 9), 5, 2), ((22, 1, 34, 9), 5, 2), ((13, 2, 21, 8), 3, 1)])
    else:
        roofs.append(((0, 0, 22, 10), 5, 2))

    # 两楼间的矮廊有一截旧瓦伸到侧楼檐下，单独按旧范围去除。
    for pos, state in h.original.items():
        x, y, z = pos
        if y < 0:
            continue
        if any(y >= eave and a <= x <= c and b <= z <= d for (a, b, c, d), eave, _ in roofs) or (
            h.region == "lingyue" and h.role == "gate" and 12 <= x <= 22 and 2 <= z <= 8 and y >= 3
        ):
            if state.startswith("minecraft:") and any(
                s in state for s in ("deepslate_tile", "polished_diorite", "stone_brick", "stripped_")
            ):
                h.remove(pos, cover=True)
        else:
            h.blocks[pos] = railing(h, x, z, y, state)
    for bounds, eave, hip in roofs:
        tiles = {}
        pitch(tiles, bounds, eave, "x", hip=hip, steep=h.region == "beiyuan")
        cover(h, tiles, eave, open_sides=True)
    if h.role == "tower":
        number = int(h.key[-2:])
        duty = DUTIES[h.region][number - 1]
        if h.region == "beiyuan":
            # 朔仓的雪楼宽些，炉子与值守桌分居巡道两侧。位置跟着城墙转角走。
            shift = -2 if h.plan["position"][0] < h.city_center[0] else 2
            side = 1 if h.plan["position"][2] < h.city_center[1] else -1
            # 转角石墙可能伸进雪楼，沿后栏把桌子和炉子都往中间收。
            if any(
                (mx + sign * shift + i, y, mz + sign * side * 2) in h.blocks
                for sign in (-1, 1)
                for i in (-1, 0, 1)
                for y in (0, 1)
            ):
                shift = 0
            study_at(h, mx + shift, mz + side * 2, 2 if side > 0 else 0, "fire")
            study_at(h, mx - shift, mz - side * 2, 0 if side > 0 else 2, duty)
            h.details = ["雪楼里放了炭炉和柴捆，巡道从两排座位之间穿过。", DUTY_NOTES[duty]]
        else:
            # 从围栏留口往里看，案几在后栏下，正中仍能站人。
            (q,) = (
                q for q in range(4) for dx, dz in [rotate(0, 2, q)] if (mx + dx, 0, mz + dz) not in h.blocks
            )
            dx, dz = rotate(0, -1, q)
            study_at(h, mx + dx, mz + dz, q, duty)
            h.details = [DUTY_NOTES[duty], "栏杆朝城内留口，通往墙上的巡道。"]
    elif h.region == "lingyue":
        for x in (6, 28):
            study_at(h, x, mz - 1, 0, "desk" if x < mx else "arms")
            for dx in (-2, -1, 0, 1, 2):
                h.set((x + dx, 4, mz), Piece("pine", "lintel" if dx == 0 else "beam").state(), cover=True)
            h.set((x, 3, mz), h.ware("纸灯"), decor=True)
        h.details = [
            "两座望楼用较陡的墨瓦屋面，中间的矮廊单独起脊。",
            "朝巡道的开口保持畅通，一边记事，另一边放兵器。",
        ]
    elif h.region == "beiyuan":
        study_at(h, mx - 4, mz - 2, 0, "fire")
        study_at(h, mx + 4, mz - 2, 0, "arms")
        study_at(h, mx, mz + 2, 2, "desk")
        h.details = ["雪楼保留檐下的双面外廊，室内以窗格挡风。", "屋里加了炭炉、柴捆、记事案和兵器柜。"]
    elif h.key == "gate_donghuang-south":
        study_at(h, mx - 5, mz - 3, 0, "desk")
        study_at(h, mx + 5, mz - 3, 0, "arms")
        h.details = [
            "南关的长廊以青灰瓦收山，两排柱子仍落在门台上。",
            "书案和刀剑柜放在廊后，前沿留给守卫观望。",
        ]
    else:
        study_at(h, 5, mz - 1, 0, "desk")
        study_at(h, 23, mz + 1, 2, "arms")
        h.details = ["北关两座望亭隔着巡台相望。", "东亭和西亭分别摆下书案和兵器柜，中间留路。"]


def stable(h):
    for (x, y, z), state in h.original.items():
        if 4 <= y <= 6 and z <= 7:
            h.remove((x, y, z), cover=True)
        elif 0 <= y <= 3 and state.endswith("chestnut_frame") and z in (1, 5) and x in (1, 6, 11, 17):
            h.blocks[x, y, z] = Piece("pine", ("plinth", "pier", "pier", "corbel")[y]).state()
    tiles = {}
    pitch(tiles, (0, 0, 18, 7), 4, "x", hip=1)
    cover(h, tiles, 4, open_sides=True)
    for x in (12, 14):
        h.set((x, 1, 6), h.ware("稻谷竹篓"), decor=True)
    h.details = ["三间马栏共用一条青瓦正脊。", "放草料的竹篓搁在桶上，水槽、栏门和马匹原位保留。"]


EXTRAS = {"waystone": station, "tower": watch, "gate": watch, "stable": stable}
