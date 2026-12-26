"""镇泉府。各座承露盘按自己的水口宽度放坡，金口只沿盘边走一周。"""


def shoulders(start, end, courses):
    """从两端向水口铺设整排玉板，宽度和抬高量由各座的剖面给出。"""
    for width, rise in courses:
        yield start, start+width, rise
        yield end-width, end, rise
        start += width
        end -= width
    if start >= end:
        raise ValueError("玉盘中央没有给水口留位置")
    yield start, end, 0


def basin(f, owner, stone, rim, base, level, sides, ends):
    left, front, right, back = rim
    for x, a, across in shoulders(left, right, sides):
        for z, b, along in shoulders(front, back, ends):
            top = level+across+along
            inner_x = x+.375 if x == left else x
            inner_z = z+.375 if z == front else z
            inner_a = a-.375 if a == right else a
            inner_b = b-.375 if b == back else b
            f.bearing(owner, (inner_x, base, inner_z, inner_a, top, inner_b), stone, "roof")
            # 金边与玉面齐平。两条长边通到角上，短边在接头前停住。
            for x0, z0, x1, z1 in ((x, z, a, inner_z), (x, inner_b, a, b),
                                   (x, inner_z, inner_x, inner_b), (inner_a, inner_z, a, inner_b)):
                if x0 < x1 and z0 < z1:
                    f.bearing(owner, (x0, base, z0, x1, top-.1875, z1), stone, "roof")
                    f.bearing(owner, (x0, top-.1875, z0, x1, top, z1), "gold_light", "roof")
            if not across and not along:
                f.bearing(owner, (x, top, z, a, top+.125, b), "spirit_water", "water")


def audience_pool(f):
    # 正殿的宽口在中轴上，正背两边各升一格。左右的玉翼比正面高两格。
    f.open_bay("main_hall", (-18, 31, 42, 18, 38, 63), "roof", "water",
               materials=("jade", "gold_light", "stone", "edge", "spirit_water"))
    basin(f, "main_hall", "jade", (-18, 42, 18, 63), 31.25, 32.875,
          ((1, 3), (1, 2.5), (1, 2), (1, 1.5), (1, 1.25), (1, 1), (2, .75), (2, .5), (2, .25)),
          ((1, 1), (1, .75), (2, .5), (3, .25)))


def gate_pools(f):
    # 两座门阙下方各有一块镇字印。短边对街，盘底落在印楼顶，台阶向里收到四格宽。
    for centre in (-13, 13):
        f.open_bay("gate", (centre-5, 25, 0, centre+5, 29, 13), "roof", "water",
                   materials=("jade_dark", "gold_light", "spirit_water"))
        basin(f, "gate", "jade_dark", (centre-4, 0, centre+4, 13), 25.75, 27.25,
              ((1, 1), (1, .5)), ((2, .5), (3, .25)))


def upper_pools(f):
    # 后寝用宽而浅的盘，留出原来的下檐和四周承板。
    f.open_bay("residence", (-7, 32.5, 82, 14, 36, 95), "roof", "water",
               materials=("jade_dark", "edge", "stone", "gold_light", "spirit_water"))
    basin(f, "residence", "jade_dark", (-6, 82, 13, 95), 32.5, 34.375,
          ((1, 1), (1, .75), (2, .5), (2, .25)), ((2, .5), (2, .25)))

    # 望台的盘横架在两根符柱上。金轮与印身仍悬在原来的位置。
    f.open_bay("lookout", (16, 46.75, 84, 33, 51, 93), "roof", "water",
               materials=("jade_dark", "gold_light", "spirit_water"))
    basin(f, "lookout", "jade_dark", (16, 84, 33, 93), 46.75, 48.375,
          ((1, 1.25), (1, .75), (2, .5), (2, .25)), ((1, .5), (2, .25)))


def draw(f):
    f.title = "西漠·镇泉城主府"
    audience_pool(f)
    gate_pools(f)
    upper_pools(f)
    # 左右凉廊各四跨，原青釉压顶下面续一道横券。柱位取整，拱腹从两头朝中间砌。
    f.rebuild("shade_gallery", "body", "structure")
    for x in (-21, 20):
        f.bearing("shade_gallery", (x, 14, 18, x+1, 14.75, 45), "stone")
        for z in (18, 24, 31, 38, 44):
            f.solid("shade_gallery", (x, 12 if z >= 38 else 10, z, x+1, 14, z+1), "stone")
        for a, b in ((18, 24), (24, 31), (31, 38), (38, 44)):
            f.put(x, 12, a+1, "dressed", "springer")
            f.put(x, 12, b-1, "dressed", "springer", 2)
            f.solid("shade_gallery", (x, 13, a+1, x+1, 14, a+2), "stone")
            f.solid("shade_gallery", (x, 13, b-1, x+1, 14, b), "stone")
            f.put(x, 13, a+2, "sandstone", "soffit")
            f.put(x, 13, b-2, "sandstone", "soffit", 2)

    # 议水厅正对廊下，两个出入口之间留一排高窗。案端朝向不同，两条通道都可直达柜前。
    f.open_bay("office", (-34, 10, 17, 34, 15, 46), "body", "detail")
    f.rebuild("office", "furniture")
    for left, right, inner, outer, centre in ((-33, -25, -25, -33, -29), (24, 32, 24, 32, 28)):
        windows = {(centre, 18), (centre, 44), (inner, 21), (inner, 34)}
        windows.update((outer, z) for z in (21, 28, 34, 41))
        f.window_band("office", (left, right, 18, 44), 10, 14, 12, windows,
                    doors={(inner, z) for z in (26, 27, 28, 29, 38, 39, 40, 41)}, lintel=14)
        f.bearing("office", (inner, 14, 18, inner+1, 14.75, 45), "wall")
        f.solid("office", (outer, 14, 18, outer+1, 15, 45), "wall")
        for z in (18, 44):
            f.solid("office", (left+1, 14, z, right, 15, z+1), "wall")
        f.shelf(centre+1, 10, 42, 3, 3, "pine", 2)
    f.desk(-30, 10, 22, 3, "pine")
    f.put(-29, 10, 23, "pine", "chair", 2)
    f.desk(28, 10, 21, 3, "pine", 1)
    f.put(29, 10, 22, "pine", "chair", 1)

    # 夹在两道檐线中的高窗不动门玉和刻纹。厅内五张议事案围出中轴。
    # 正面八格宽的玉板及中央镇泉纹贴在原退进的砂壁上。
    f.open_bay("main_hall", (-21, 22, 40, -4, 25, 65), "body", "detail")
    f.open_bay("main_hall", (4, 22, 40, 21, 25, 65), "body", "detail")
    f.open_bay("main_hall", (-4, 22, 42, 4, 25, 65), "body", "detail")
    f.window_band("main_hall", (-20, 19, 40, 63), 22, 25, 22,
                {(x, 40) for x in (-16, -10, 9, 15)}
                | {(x, 63) for x in (-16, -10, -4, 3, 9, 15)}
                | {(x, z) for x in (-20, 19) for z in (43, 49, 55)},
                retained={(x, 40) for x in range(-4, 4)})
    f.rebuild("main_hall", "furniture")
    f.floor("main_hall", -9, 56, 9, 61, 13, "stone")
    for x in range(-4, 4):
        f.put(x, 12, 55, "sandstone", "stair", 2)
    f.desk(-3, 13, 59, 6, "pine")
    f.put(-1, 13, 60, "pine", "chair", 2)
    for x in (-13, 9):
        for z in (46, 51):
            f.desk(x, 12, z, 4, "pine")
            f.put(x+2, 12, z+1, "pine", "chair", 2)
    f.rebuild("gate", "furniture")
    for x in (-12, 10):
        f.desk(x, 10, 10, 3, "pine")
        f.put(x+1, 10, 11, "pine", "chair", 2)

    # 三层窗带分别围合，西侧楼梯和临水的门洞在每层位置都不同。
    f.open_bay("ceremony", (-22, 12, 65, 22, 13, 66), "detail")
    f.open_bay("residence", (-31, 11, 64, 33, 15, 97), "body", "detail")
    f.window_band("residence", (-31, 32, 65, 96), 11, 15, 12,
                {(x, 65) for x in (-27, -15, -9, 4, 10, 16, 22, 28)}
                | {(x, 96) for x in (-27, -21, -15, -9, -3, 4, 10, 16, 22, 28)}
                | {(x, z) for x in (-31, 32) for z in (68, 80, 86, 92)} | {(32, 74)},
                doors={(x, 65) for x in (-25, -24, -23, -22, -2, -1, 0, 1)}
                | {(-31, z) for z in (70, 71, 72, 73)}, lintel=14)
    # 二层窗退到出水口背后，铜边水槽沿墙外下落。
    f.open_bay("residence", (-11, 20, 75, 32, 23, 97), "body", "detail")
    f.window_band("residence", (-11, 31, 76, 96), 20, 23, 20,
                {(x, 76) for x in (-8, 4, 10, 16, 28)} | {(x, 96) for x in (-8, -2, 4, 10, 16, 22, 28)}
                | {(x, z) for x in (-11, 31) for z in (79, 92)} | {(31, 86)},
                doors={(x, 76) for x in (-2, -1, 0, 1, 18, 19, 20, 21)} | {(-11, 84), (-11, 85)}, lintel=22)
    f.open_bay("residence", (-6, 27, 82, 13, 30, 95), "body", "detail")
    f.window_band("residence", (-6, 12, 82, 94), 27, 30, 27,
                {(-3, 82), (9, 82), (-3, 94), (3, 94), (9, 94)}
                | {(x, z) for x in (-6, 12) for z in (86, 91)},
                doors={(x, 82) for x in (0, 1, 2, 3)}, lintel=29)
    f.open_bay("lookout", (17, 27, 80, 32, 30, 97), "body", "detail")
    f.window_band("lookout", (17, 31, 80, 96), 27, 30, 27,
                {(28, 80), (21, 96), (28, 96)} | {(x, z) for x in (17, 31) for z in (85, 92)},
                doors={(x, 80) for x in (21, 22, 23, 24, 25)}, lintel=29)
    f.rebuild("residence", "furniture")
    f.desk(8, 10, 70, 5, "pine")
    f.desk(-24, 10, 91, 4, "pine")
    f.shelf(9, 10, 92, 5, 3, "pine", 2)
    for x in (-7, -3):
        f.couch(x, 18, 90, "felt", 2)
        f.put(x+1, 18, 90, "pine", "cabinet", 2)
    f.desk(4, 18, 80, 4, "pine")
    f.desk(21, 18, 91, 4, "pine")
    f.shelf(9, 18, 92, 6, 3, "pine", 2)
    f.shelf(10, 25, 92, 3, 3, "pine", 2)
    f.floor("residence", -1, 88, 6, 92, 25, "wood_floor")
