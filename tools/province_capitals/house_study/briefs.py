"""住户按邻近街巷分配陈设。用途只决定室内布置，不增加营业柜台、任务或职业。"""

from dataclasses import dataclass


@dataclass(frozen=True)
class Household:
    note: str
    display: str
    furnish: str
    frontage: str


HOMES = {
    "letter": Household("案边备了纸，方便替街坊代写家书。", "纸 · 陈列", "desk", "堂窗"),
    "book": Household("窗下留了读书的位置，书册就放在手边。", "书 · 陈列", "library", "侧窗"),
    "herbs": Household("屋里摆着分拣药材用的竹篓。", "草药竹篓", "dispensary", "晒架"),
    "basket": Household("编好的竹器收在篓里，腾出空地来劈篾。", "竹器竹篓", "supply", "晒架"),
    "potter": Household("柜上摆了几件陶器，旁边留出取放的空当。", "陶 · 陈列", "supply", "花窗"),
    "tea": Household("屋里留了茶座，主人可以在这里烹茶待客。", "茶 · 陈列", "tea", "廊凳"),
    "cooking": Household("做好的面食摆在桌案上，旁边可以坐下吃饭。", "面 · 陈列", "tea", "堂窗"),
    "vegetables": Household("时蔬装在竹篓里，放在柜面上。", "青菜竹篓", "supply", "晒架"),
    "fruit": Household("收来的山果装在竹篓里，摆在手边。", "山果竹篓", "supply", "廊凳"),
    "cloth": Household("裁衣用的布料摊在案上，靠窗处便于看清针脚。", "布 · 陈列", "desk", "花窗"),
    "wine": Household("酒坛放在座位旁，来客可以围桌温酒。", "酒坛", "tea", "花窗"),
    "grain": Household("屋里放了从粮仓取来的稻谷样品。", "稻谷竹篓", "supply", "侧窗"),
    "iron": Household("修理工具用的金属锭搁在案上。", "备料锭", "tools", "侧窗"),
    "wood": Household("炭炉旁备了劈好的冬柴。", "炭 · 陈列", "stove", "廊凳"),
    "caravan": Household("这户替驿站记账，案上放着往来账簿。", "书 · 陈列", "desk", "堂窗"),
    "sweets": Household("做好的饴糖就摆在桌案上。", "糖 · 陈列", "tea", "花窗"),
    "tea_ware": Household("屋里用白瓷作茶器，留了坐下喝茶的位置。", "白瓷", "tea", "晒架"),
    "sword": Household("靠墙的柜子用来收存和养护佩剑。", "剑 · 陈列", "tools", "堂窗"),
    "winter": Household("炭炉旁留出座位，缝好的冬毯卷起来收放。", "卷毯", "stove", "花窗"),
}


# 反复使用同一宅型的街段也逐户指定。灵岳的复用台地按落位编号单独安排。
EAST = {
    5: "caravan",
    7: "cooking",
    11: "cloth",
    13: "book",
    16: "letter",
    17: "wood",
    18: "basket",
    19: "potter",
    20: "fruit",
    21: "tea_ware",
    22: "fruit",
    23: "caravan",
    26: "cloth",
    32: "potter",
    35: "sweets",
    36: "tea",
    39: "basket",
    40: "cloth",
    43: "wine",
    44: "sweets",
    47: "herbs",
    48: "herbs",
    49: "letter",
    50: "caravan",
    51: "wood",
    52: "sword",
    53: "iron",
    54: "tea",
    55: "vegetables",
    56: "tea_ware",
    57: "fruit",
    58: "basket",
    61: "grain",
    62: "wood",
    63: "cooking",
    64: "sword",
    65: "iron",
    66: "grain",
    67: "sword",
    68: "wine",
    69: "letter",
    70: "grain",
}
MOUNTAIN = {3: "tea", 25: "iron", 26: "sword", 28: "cooking", 44: "book", 51: "tea_ware", 57: "fruit"}
TERRACES = {
    19: "herbs",
    21: "book",
    22: "letter",
    23: "sword",
    24: "basket",
    25: "potter",
    26: "cooking",
    27: "iron",
    28: "vegetables",
    29: "tea",
    30: "tea_ware",
    31: "herbs",
    32: "tea",
    33: "fruit",
    34: "letter",
    35: "potter",
    36: "sword",
    37: "sweets",
    38: "wine",
    39: "book",
}
NORTH = {
    "granary_n_01": "grain",
    "granary_n_02": "caravan",
    "herb_n_01": "tea",
    "herb_n_02": "book",
    "se_bottom_04": "iron",
    "southwall_01": "winter",
    "southwall_02": "wood",
    "southwall_03": "wine",
    "southwall_04": "cooking",
    "southwall_05": "letter",
    "wall_upper_01": "sweets",
    "wall_upper_02": "tea_ware",
    "wall_upper_04": "potter",
    "west_ms_01": "cloth",
    "west_ms_02": "winter",
    "west_mse_01": "sword",
}


def household(h):
    if h.region == "beiyuan":
        return HOMES[NORTH[h.key]]
    number = int(h.key.split("_")[-1])
    if h.region == "donghuang":
        return HOMES[EAST[number]]
    return HOMES[(TERRACES if "_terrace_" in h.key else MOUNTAIN)[number]]


@dataclass(frozen=True)
class Wares:
    pantry: str
    cargo: str
    counter: str
    medicine: str
    shade: str


LOCAL = {
    "donghuang": Wares("稻谷竹篓", "竹器竹篓", "青瓷", "草药竹篓", "朱色布帘"),
    "lingyue": Wares("山果竹篓", "竹器竹篓", "陶 · 陈列", "草药竹篓", "绿色布帘"),
    "beiyuan": Wares("面 · 陈列", "稻谷竹篓", "卷毯", "白瓷", "赭色布帘"),
    "donghai": Wares("青菜竹篓", "酒坛", "青瓷", "白瓷", "黛色布帘"),
    "ximo": Wares("枇杷竹篓", "卷毯", "彩釉小瓶", "彩釉小瓶", "青色布帘"),
    "nanjiang": Wares("稻谷竹篓", "竹器竹篓", "卷毯", "青瓷", "绿色布帘"),
    "moyu": Wares("面 · 陈列", "矿料箱", "备料锭", "草药竹篓", "褐色布帘"),
}
