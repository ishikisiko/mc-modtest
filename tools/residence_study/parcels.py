"""七城的用地草图。坐标相对现有宅田西北角，矩形为 x、z、宽、深。"""

import json

# 接街口与周边原建筑直接来自分包。三格巷道和场院均从可改造区域内划。
SKETCHES = {
    "donghuang": (
        "东荒", "把靠折街市厅的西南角留作赶集的场子。北边沿用府门前阶的路口，巷子从留地西侧穿过。",
        (32, 6, 32, 36),
        [("巷宅", 2, 7, 24, 30), ("折街集场", 2, 48, 35, 22), ("卸货院", 41, 48, 21, 22)],
        [(32, 3), (29, 3), (29, 45), (51, 45)]),
    "lingyue": (
        "灵岳", "从南边入口沿巷上行，东边保留现有的果菜摊。摊后设歇脚院，北面的石阶上是茶廊和台地民居。",
        (0, 30, 32, 36),
        [("台地民居", 3, 3, 29, 21), ("临崖茶廊", 39, 5, 23, 32),
         ("歇脚院", 39, 40, 11, 26), ("原果菜摊", 51, 39, 13, 32)],
        [(32, 69), (35, 69), (35, 27), (18, 27)]),
    "beiyuan": (
        "北原", "原来的宅田巷从西边接进来。南面围起挡风的炉院，东边靠粮坊安排理粮棚。",
        (5, 0, 32, 36),
        [("理粮棚", 41, 3, 21, 32), ("暖炉院", 6, 42, 26, 26), ("仓边巷宅", 36, 42, 25, 26)],
        [(2, 33), (2, 39), (39, 39)]),
    "donghai": (
        "东海", "东边的巷口接西宅巷。北面的补网棚朝向船架，西侧两户坊屋和一座小院共用一条支巷。",
        (27, 36, 32, 36),
        [("坊屋", 2, 4, 20, 26), ("补网棚", 26, 4, 32, 26), ("居住小院", 2, 37, 20, 31)],
        [(61, 36), (61, 33), (24, 33), (24, 55)]),
    "ximo": (
        "西漠", "西泉密巷沿原地块外缘转弯。沿街设连片的深檐遮阳棚，饮水处和民居放在巷内。",
        (36, 26, 36, 32),
        [("泉边民居", 3, 2, 26, 19), ("饮水院", 36, 2, 32, 19), ("歇驼棚", 4, 29, 26, 29)],
        [(36, 61), (33, 61), (33, 23), (54, 23)]),
    "nanjiang": (
        "南疆", "采药小径旁留出晒药场。雨廊顺着场边转向南面的巷口，东侧安置干栏民居。",
        (2, 24, 32, 36),
        [("晒药场", 2, 2, 31, 17), ("收药雨廊", 40, 2, 29, 17), ("干栏民居", 42, 25, 25, 35)],
        [(36, 62), (37, 62), (37, 21), (12, 21)]),
    "moyu": (
        "魔域", "南段靠高岸药街，布置分药小院；北面接原来的坊屋。中间的石坪留给街坊通行和歇脚。",
        (26, 0, 32, 36),
        [("高台民居", 2, 4, 19, 30), ("坊间石坪", 3, 43, 27, 26), ("分药院", 33, 43, 27, 26)],
        [(61, 36), (61, 39), (23, 39), (23, 20)]),
}


def cells(box):
    x, z, w, d = box
    return {(a, b) for a in range(x, x+w) for b in range(z, z+d)}


def lane_cells(path):
    road = set()
    for (x, z), (a, b) in zip(path, path[1:]):
        if x != a and z != b:
            raise ValueError(("巷道斜穿", path))
        road.update(cells((min(x,a)-1, min(z,b)-1, abs(a-x)+3, abs(b-z)+3)))
    return road


def verify(width, depth, reserve, uses, path):
    lot = cells((0, 0, width, depth))
    private = cells(reserve)
    if not private <= lot or 4*len(private) != len(lot):
        raise ValueError("预留地范围或比例不对")
    occupied = set(private)
    for name, *box in uses:
        area = cells(box)
        if not area <= lot or area & occupied:
            raise ValueError(("场院出界或重叠", name))
        occupied.update(area)
    road = lane_cells(path)
    if road & occupied:
        raise ValueError(("巷道侵入场院", sorted(road & occupied)[:4]))
    if not any((x+dx, z+dz) in private for x, z in road for dx, dz in ((2,0),(-2,0),(0,2),(0,-2))):
        raise ValueError("预留地没有接巷")


def local_plan(region, plot):
    name, idea, reserve, uses, lane = SKETCHES[region]
    x, z, right, back = plot["bounds"]
    width, depth = right-x, back-z
    a, entrance_y, b = plot["entry"]
    path = [(a-x, b-z), *lane]
    verify(width, depth, reserve, uses, path)
    return dict(id=region, name=name, idea=idea, size=[width, depth], origin=[x,z],
                step=entrance_y-plot["floor_y"], reserve=reserve, uses=uses, path=path)


def proposals(resources):
    towns = []
    for region in SKETCHES:
        city = json.loads(resources.read(f"data/yuanxian/capitals/v4/capital_{region}/city.json"))
        plot, = city["player_housing"]
        plan = local_plan(region, plot)
        x, z, right, back = plot["bounds"]
        width, depth = plan["size"]
        outlines = []
        for item in city["buildings"]:
            i, _, j = item["bounds"]["min"]
            u, _, v = item["bounds"]["max"]
            if i < right+17 and j < back+17 and u >= x-17 and v >= z-17:
                outlines.append([i-x, j-z, u-i+1, v-j+1])
        roads = []
        for item in city["roads"] + city["access_paths"]:
            pts = [(i-x, j-z) for i, _, j in item["points"]]
            if any(-19 <= u <= width+19 and -19 <= v <= depth+19 for u, v in pts):
                roads.append([item.get("width", 2), pts])
        towns.append(dict(plan, city=city["display_name"], buildings=outlines, roads=roads))
    return towns
