"""七城围院的室内图纸，坐标沿用各院的本地平面和楼层标高。"""
from tools.architecture_kit import Frame
from tools.architecture_kit.drawing import ALONG
from . import branch_walks
from .model import AIR


class Rooms(Frame):
    def __init__(self):
        super().__init__()
        self.fixtures = {}

    def fixture(self, x, y, z, block):
        """保留制图台、木桶等可操作的原版方块。"""
        pos = x, y, z
        if pos in self.fixtures:
            raise ValueError(("分阁工位重复", pos, block))
        self.fixtures[pos] = block

    def writing(self, x, y, z, width, turn=0, wood="pine"):
        """案后设一把椅子。起点在案脚，转向时座位跟着案面走。"""
        self.desk(x, y, z, width, wood, turn)
        dx, dz = ALONG[turn]
        self.put(x + dx*(width//2) - dz, y, z + dz*(width//2) + dx, wood, "chair", (turn+2) % 4)

    def bench(self, x, y, z, width, turn=0, wood="cedar"):
        dx, dz = ALONG[turn]
        for i in range(width):
            self.put(x+dx*i, y, z+dz*i, wood, "bench", turn)

    def screen(self, x, y, z, width, wood, turn=0):
        dx, dz = ALONG[turn]
        for i in range(width):
            self.put(x+dx*i, y, z+dz*i, wood, "panel", turn)
            self.put(x+dx*i, y+1, z+dz*i, wood, "lattice", turn)

    def install(self, model):
        if self.fixtures.keys() & self.pieces.keys():
            raise ValueError(("分阁工位与家具重叠", model.spec["name"]))
        cells = {pos: piece.state() for pos, piece in self.pieces.items()}
        cells.update(self.fixtures)
        passage = set()
        for target in model.targets:
            x, y, z = target["position"]
            passage.update(((x, y, z), (x, y+1, z)))
        for pos, state in cells.items():
            x, y, z = pos
            if model.blocks.get(pos, AIR) != AIR or pos in passage:
                raise ValueError(("家具压到楼体或通路", model.spec["name"], pos, model.blocks.get(pos)))
            foot = (x, y-1, z)
            if foot not in cells and model.blocks.get(foot, AIR) in (AIR, model.material["water"]):
                raise ValueError(("家具缺少落脚楼板", model.spec["name"], pos))
            piece = self.pieces.get(pos)
            framing = piece is not None and piece.cut in ("plinth", "pier", "corbel", "rail")
            model.put(*pos, state, "arch" if framing else "furniture")


def donghuang(f):
    # 委托榜紧贴首段楼梯。靠西的长案顺着人流，东面候客，后门前留横向通道。
    f.writing(8, 1, 20, 7, 1)
    f.shelf(6, 1, 34, 5, 2, "pine", 3)
    f.bench(19, 1, 22, 4, 1)
    f.bench(19, 1, 29, 3, 1)
    # 外勤准备间：中间验装，靠墙存放包裹。
    f.desk(10, 8, 26, 6, "pine")
    f.shelf(6, 8, 30, 8, 1, "pine", 3)
    for x in (16, 17, 18):
        f.fixture(x, 8, 34, "storage")
    f.bench(10, 8, 28, 6)
    # 后院藏卷楼。书柜贴两侧，楼梯往南留一条横廊。
    for z in (51, 59):
        f.shelf(19, 3, z, 6, 3, "pine", 3)
    f.shelf(46, 3, 46, 9, 3, "pine", 1)
    f.writing(26, 3, 52, 6, 1)
    f.writing(38, 3, 57, 6)
    f.fixture(24, 3, 58, "cartography")
    # 二层从挑窗看院子，图桌不能堵住窗口。
    f.shelf(21, 13, 57, 8, 2, "pine", 3)
    f.fixture(26, 13, 56, "cartography")
    f.desk(27, 13, 56, 6, "pine")
    f.bench(28, 13, 54, 4)
    f.shelf(43, 13, 59, 7, 1, "pine", 2)
    # 顶层正案向着楼梯出口，靠西设一对客座。
    f.writing(29, 21, 55, 6)
    f.shelf(23, 21, 47, 6, 3, "pine")
    for z in (52, 54):
        f.put(23, 21, z, "pine", "chair", 3)
    f.put(23, 21, 53, "oak", "table")


def lingyue(f):
    branch_walks.lingyue_piers(f)
    # 委托榭东侧有上桥的门。案台靠里，进门看榜后可以直接右转。
    f.writing(9, 1, 21, 5, 1, "greenwood")
    f.bench(18, 1, 23, 4)
    f.shelf(7, 1, 15, 4, 1, "greenwood", 1)
    # 小楼的西墙紧贴楼梯，取货架分放两头。外勤桌靠二层南窗。
    for z in (22, 23, 31, 32, 33):
        f.fixture(43, 2, z, "storage")
    f.shelf(56, 2, 27, 8, 1, "pine", 1)
    f.writing(47, 2, 33, 4, 1)
    f.desk(47, 10, 34, 6, "pine")
    f.bench(48, 10, 32, 4)
    f.shelf(44, 10, 29, 6, 1, "pine", 3)
    # 八角阁避开斜角。图桌朝水，二层的档柜沿两边直墙放。
    f.shelf(22, 4, 59, 8, 2, "greenwood", 3)
    f.fixture(27, 4, 61, "cartography")
    f.desk(28, 4, 61, 6, "greenwood")
    f.bench(29, 4, 59, 4)
    f.writing(40, 4, 53, 5, 1, "greenwood")
    f.shelf(23, 15, 61, 11, 3, "pine", 3)
    f.shelf(42, 15, 51, 9, 3, "pine", 1)
    f.writing(26, 15, 58, 5)
    f.fixture(28, 15, 60, "cartography")
    # 议事案与梯井平行，尽头的横栏把桌边和回梯分开。
    f.desk(28, 24, 54, 6, "greenwood", 1)
    for z in (55, 58):
        f.put(26, 24, z, "greenwood", "chair", 3)
        f.put(30, 24, z, "greenwood", "chair", 1)
    for x in range(34, 40):
        f.put(x, 24, 60, "greenwood", "rail")
    f.shelf(29, 24, 49, 6, 1, "greenwood")


def beiyuan(f):
    branch_walks.beiyuan_piers(f)
    # 两个办事口都在榜后，院中主路贯穿前后门，东翼兼作候客室。
    for x in (12, 21):
        f.writing(x, 1, 18, 6)
    f.shelf(9, 1, 23, 9, 2, "pine", 3)
    f.bench(11, 1, 23, 6)
    f.bench(35, 1, 19, 6)
    f.bench(35, 1, 23, 6)
    f.shelf(47, 1, 24, 5, 1, "pine", 2)
    # 东端接外廊，西边两组值事案。会客椅分列长案两侧。
    for x in (12, 22):
        f.writing(x, 9, 19, 6)
        f.shelf(x, 9, 13, 6, 2, "pine")
    f.desk(33, 9, 18, 6, "pine")
    for x in (34, 37):
        f.put(x, 9, 16, "pine", "chair")
        f.put(x, 9, 20, "pine", "chair", 2)
    # 统筹楼东侧的两道楼梯之间留出通道，出勤人从西侧领卷。
    f.shelf(20, 4, 58, 12, 3, "pine", 3)
    f.writing(26, 4, 49, 6, 1)
    f.fixture(25, 4, 57, "cartography")
    for x in (35, 36, 37):
        f.fixture(x, 4, 59, "storage")
    f.shelf(21, 15, 57, 9, 2, "pine", 3)
    f.fixture(26, 15, 56, "cartography")
    f.desk(27, 15, 56, 6, "pine")
    f.bench(28, 15, 54, 4)
    f.shelf(43, 15, 59, 8, 1, "pine", 2)
    # 顶层是小议事厅，案头朝向铜盘下的主墙。
    f.desk(30, 25, 50, 5, "pine", 1)
    for z in (50, 52, 54):
        f.put(28, 25, z, "pine", "chair", 3)
        f.put(32, 25, z, "pine", "chair", 1)
    f.put(30, 25, 48, "pine", "chair")
    f.shelf(24, 25, 57, 7, 2, "pine", 3)


def donghai(f):
    branch_walks.donghai_piers(f)
    # 来客从南北两门或水廊上岸，三处入口在厅心会合。长案都在委托榜左侧。
    f.writing(16, 1, 22, 7, 0, "greenwood")
    f.writing(16, 1, 30, 7, 0, "greenwood")
    f.shelf(13, 1, 32, 12, 2, "greenwood", 3)
    f.bench(32, 1, 21, 6)
    f.bench(32, 1, 31, 6)
    # 东院侧门对着两组发货柜，木桶的开口不压在上层木桶底下。
    for z in (43, 44, 45, 46, 57, 58, 59, 60):
        f.fixture(72, 3, z, "storage")
    for z in (44, 55):
        f.desk(79, 3, z, 6, "pine", 1)
        f.shelf(86, 3, z+7, 8, 1, "pine", 3)
    f.shelf(96, 3, 44, 16, 1, "pine", 1)
    # 二层水路联络席：中间留出送件过道，两侧各有函柜。
    for z in (48, 56):
        f.writing(77, 13, z, 7, 0, "greenwood")
    f.shelf(72, 13, 59, 13, 2, "greenwood", 3)
    f.shelf(95, 13, 62, 11, 2, "greenwood", 2)
    f.writing(92, 13, 54, 6, 1, "greenwood")
    # 水路总阁：西端在制图台边拼长桌，东端两侧摆卷柜，正门到后门留通路。
    for z in (96, 109):
        f.shelf(34, 7, z, 10, 2, "pine", 3)
    f.shelf(78, 7, 88, 19, 2, "pine", 1)
    f.shelf(75, 7, 111, 13, 2, "pine", 2)
    f.fixture(39, 7, 108, "cartography")
    f.desk(40, 7, 108, 10, "pine")
    f.bench(42, 7, 106, 6)
    f.writing(43, 7, 94, 6, 0, "greenwood")
    f.writing(62, 7, 97, 8, 1, "greenwood")
    # 二层按左右两组收发，挑窗前不摆坐具。
    for z in (94, 101):
        f.writing(42, 22, z, 8)
        f.shelf(36, 22, z+3, 6, 2, "pine", 3)
    f.writing(63, 22, 104, 8)
    f.shelf(74, 22, 109, 12, 2, "pine", 2)
    f.bench(74, 22, 93, 6, 1)
    # 顶层两张长案并成会席，周围留出进出座位的空幅。
    for z in (97, 98):
        f.desk(49, 34, z, 12, "greenwood")
    for x in (50, 53, 56, 59):
        f.put(x, 34, 95, "greenwood", "chair")
        f.put(x, 34, 100, "greenwood", "chair", 2)
    f.put(47, 34, 98, "greenwood", "chair", 3)
    f.shelf(39, 34, 103, 10, 1, "greenwood", 3)
    f.shelf(65, 34, 107, 16, 1, "greenwood", 2)


def ximo(f):
    # 边关来客从前后两面进厅。榜旁留出两列等候位，另一边校验通行文书。
    f.writing(35, 1, 23, 7)
    f.writing(46, 1, 20, 8, 1)
    f.shelf(31, 1, 29, 10, 2, "pine", 3)
    for z in (20, 26):
        f.writing(68, 1, z, 8)
    for z in (19, 26):
        f.bench(51, 1, z, 4, 1, "sandstone")
        f.bench(61, 1, z, 4, 1, "sandstone")
    # 器物院分箱柜与核发两边，楼上给轮值人留两处卧榻、一道屏风。
    for z in (56, 57, 58, 61, 62, 63, 71, 72, 73, 74):
        f.fixture(10, 5, z, "storage")
    f.shelf(31, 5, 61, 14, 1, "pine", 1)
    f.writing(15, 5, 61, 7, 1)
    f.desk(25, 5, 68, 7, "pine", 1)
    f.writing(12, 16, 60, 6)
    f.shelf(10, 16, 66, 9, 2, "pine", 3)
    for x in (13, 17):
        f.couch(x, 16, 77, "felt", 2)
    f.screen(11, 16, 73, 9, "pine")
    f.put(15, 16, 77, "oak", "table")
    f.bench(27, 16, 69, 6, 1)
    # 勘图楼的案子沿长边排。二层值房给楼梯口留出送件通道。
    f.shelf(82, 5, 65, 14, 3, "pine", 3)
    f.shelf(101, 5, 57, 19, 2, "pine", 1)
    f.desk(87, 5, 61, 9, "pine", 1)
    f.fixture(87, 5, 70, "cartography")
    f.bench(89, 5, 63, 5, 1)
    f.writing(98, 5, 75, 6, 2)
    f.writing(85, 17, 59, 6)
    f.writing(85, 17, 67, 6)
    f.shelf(83, 17, 74, 13, 2, "pine", 3)
    f.shelf(100, 17, 62, 11, 2, "pine", 1)
    f.bench(95, 17, 76, 5)
    # 总阁首层是两组值案，二层合议，顶层的总档与掌事席隔着阅卷台。
    for x in (40, 62):
        f.writing(x, 9, 97, 8)
        f.writing(x, 9, 105, 8)
    f.shelf(35, 9, 107, 16, 2, "pine", 3)
    f.shelf(78, 9, 93, 14, 2, "pine", 1)
    for x in (47, 58):
        f.desk(x, 24, 94, 9, "pine", 1)
        for z in (95, 98, 101):
            f.put(x-1 if x == 47 else x+1, 24, z, "pine", "chair", 3 if x == 47 else 1)
    f.writing(50, 24, 105, 6)
    f.shelf(37, 24, 101, 11, 2, "pine", 3)
    f.shelf(40, 37, 104, 13, 3, "pine", 3)
    f.shelf(49, 37, 91, 14, 3, "pine")
    f.fixture(44, 37, 103, "cartography")
    f.desk(45, 37, 103, 6, "pine")
    f.bench(46, 37, 101, 4)
    f.writing(61, 37, 95, 7, 1)


def nanjiang(f):
    # 南疆门厅的两个接待口相向，榜后留出核验位置，东墙下连排候客。
    f.writing(45, 1, 20, 7, 1)
    f.writing(65, 1, 26, 7, 3)
    f.shelf(32, 1, 27, 10, 2, "pine", 3)
    f.desk(36, 1, 27, 6, "pine")
    for z in (20, 26):
        f.bench(71, 1, z, 6, 0, "oak")
    # 西院沿纵向排取用柜。二层的两张拼桌供外勤整装。
    for x in (13, 27):
        f.shelf(x, 4, 65, 10, 1, "greenwood", 1)
    for z in (57, 58, 59, 74, 75, 76):
        f.fixture(11, 4, z, "storage")
    f.writing(17, 4, 63, 6, 1, "greenwood")
    f.shelf(31, 4, 63, 12, 2, "greenwood", 1)
    for z in (68, 72):
        f.desk(16, 13, z, 10, "pine")
    f.bench(17, 13, 66, 8)
    f.bench(17, 13, 74, 8)
    f.shelf(11, 13, 69, 12, 1, "pine", 3)
    # 州务卷宗楼：一层按开间留出横向的取卷道，楼上只有半高的图柜。
    for z in (62, 73):
        f.shelf(78, 4, z, 7, 3, "pine", 3)
        f.shelf(96, 4, z, 7, 3, "pine", 3)
    f.writing(84, 4, 62, 6, 1)
    f.fixture(82, 4, 77, "cartography")
    f.shelf(78, 14, 74, 16, 2, "pine", 3)
    f.shelf(96, 14, 64, 13, 2, "pine", 1)
    f.fixture(83, 14, 76, "cartography")
    f.desk(83, 14, 68, 8, "pine", 1)
    f.bench(85, 14, 69, 6, 1)
    # 统筹层两侧都能办事。二层屏风只隔开收发座，厅心直通勘图窗。
    for x in (40, 59):
        f.writing(x, 8, 95, 7)
        f.writing(x, 8, 102, 7)
    f.shelf(35, 8, 105, 15, 2, "pine", 3)
    f.bench(74, 8, 95, 8, 1)
    f.screen(50, 22, 91, 10, "lacquer", 1)
    f.writing(40, 22, 97, 7)
    f.writing(40, 22, 104, 7)
    f.shelf(37, 22, 97, 9, 2, "pine", 3)
    f.desk(60, 22, 97, 7, "pine", 1)
    f.shelf(71, 22, 107, 10, 2, "pine", 2)
    # 议事层的主案和两列座椅围成三面，向楼梯一侧敞开。
    f.writing(54, 34, 91, 9, 2)
    for x, side in ((44, 3), (56, 1)):
        for z in (95, 98, 101):
            f.put(x, 34, z, "pine", "chair", side)
    f.shelf(40, 34, 103, 11, 1, "pine", 3)
    f.shelf(70, 34, 105, 8, 1, "pine", 2)


def moyu(f):
    # 魔域与西漠共用石院轮廓。此处由两道短屏划出核验位，背靠侧墙收卷。
    f.writing(40, 1, 21, 8)
    f.writing(72, 1, 21, 8, 2)
    f.screen(50, 1, 18, 6, "lacquer", 1)
    f.screen(62, 1, 18, 6, "lacquer", 1)
    f.shelf(31, 1, 26, 10, 2, "pine", 3)
    f.shelf(80, 1, 16, 10, 2, "pine", 1)
    for x in (41, 66):
        f.bench(x, 1, 29, 6, 0, "dressed")
    # 取用柜在器物院中央背靠背放，木桶沿两边墙，北侧由值守人收发。
    for x in (10, 30):
        for z in (60, 61, 62, 71, 72, 73):
            f.fixture(x, 5, z, "storage")
    f.shelf(19, 5, 63, 10, 1, "pine", 1)
    f.shelf(20, 5, 72, 10, 1, "pine", 3)
    f.writing(13, 5, 58, 6)
    f.writing(14, 16, 63, 6)
    f.shelf(10, 16, 74, 14, 2, "pine", 3)
    f.screen(21, 16, 69, 9, "lacquer")
    for z in (72, 76):
        f.couch(29, 16, z, "felt", 1)
    f.put(29, 16, 74, "dressed", "table")
    # 边情档案分成向内开门的两列。二层一侧是联络案，另一侧为短会席。
    for z in (61, 67, 73):
        f.shelf(83, 5, z, 6, 3, "pine")
        f.shelf(99, 5, z, 5, 3, "pine", 2)
    f.writing(85, 5, 56, 6)
    f.fixture(96, 5, 77, "cartography")
    f.desk(89, 17, 65, 8, "pine", 1)
    for z in (66, 69, 72):
        f.put(87, 17, z, "pine", "chair", 3)
        f.put(91, 17, z, "pine", "chair", 1)
    f.writing(98, 17, 73, 6, 2)
    f.shelf(82, 17, 76, 18, 2, "pine", 3)
    # 后阁首层按东西两侧核验，机要层由三扇短屏合围，顶层保留外窗和检索过道。
    f.writing(43, 9, 94, 10, 1)
    f.writing(64, 9, 103, 10, 3)
    for z in (89, 106):
        f.shelf(37, 9, z, 10, 2, "pine")
    f.shelf(77, 9, 94, 14, 2, "pine", 1)
    f.screen(43, 24, 94, 9, "lacquer", 1)
    f.screen(61, 24, 94, 9, "lacquer", 1)
    f.screen(47, 24, 106, 11, "lacquer")
    f.desk(48, 24, 98, 9, "pine")
    for x in (49, 52, 55):
        f.put(x, 24, 96, "pine", "chair")
        f.put(x, 24, 100, "pine", "chair", 2)
    for z in (91, 97):
        f.shelf(40, 37, z, 11, 3, "pine")
    f.fixture(44, 37, 103, "cartography")
    f.desk(45, 37, 103, 5, "pine")
    f.writing(55, 37, 99, 7)
    f.shelf(64, 37, 105, 9, 2, "pine", 2)


def furnish(model, region):
    draft = Rooms()
    if region == "donghuang":
        donghuang(draft)
    elif region == "lingyue":
        lingyue(draft)
    elif region == "beiyuan":
        beiyuan(draft)
    elif region == "donghai":
        donghai(draft)
    elif region == "ximo":
        ximo(draft)
    elif region == "nanjiang":
        nanjiang(draft)
    elif region == "moyu":
        moyu(draft)
    else:
        raise ValueError(("找不到分阁室内图纸", region))
    draft.install(model)
