---
navigation:
  title: 丹炉阵与扩建
  parent: topics/crafting.md
  position: 20
  icon: yuanxian:alchemy_array_controller
item_ids:
  - yuanxian:alchemy_array_controller
  - yuanxian:alchemy_array_casing
  - yuanxian:alchemy_array_input
  - yuanxian:alchemy_array_output
  - yuanxian:alchemy_array_fuel
  - yuanxian:alchemy_array_vent
  - yuanxian:alchemy_array_retort
  - yuanxian:alchemy_array_return_pipe
  - yuanxian:alchemy_array_condenser
  - yuanxian:alchemy_array_sorting_tray
  - yuanxian:machine_chamber
  - yuanxian:array_terminal
  - yuanxian:qiankun_core
  - yuanxian:qiankun_floor
  - yuanxian:qiankun_column
  - yuanxian:qiankun_beam
  - yuanxian:qiankun_socket
---

# 丹炉阵与扩建

丹炉阵可以接漏斗补料并连续开炉。青铜、回焰与凝露三档共用已学丹方、药材、下品灵石和丹药品质规则。<ItemLink id="yuanxian:alchemy_furnace" /> 可手动炼制一阶常用丹、战备丹、开脉丹和下、中品丹方的筑基丹。

[筑基丹与补基丹](./foundation_pills.md)也在此炉炼制，使用一境凝元果与两味辅料。进药口可以补入第三味药材，已学丹方列表支持翻页。

## 先做齐组件

先准备 <ItemLink id="yuanxian:alchemy_array_casing" />、炉心和需要使用的舱室构件。阵图终端会按目标档位和现场已放方块统计用量。炉壁用铜锭和砖块制作；两个物料口用漏斗，灵石口用下品灵石，排气盖用铁栏杆。这些部件仍在工作台合成。炉心改在普通炼器鼎的「炉方 → 构件」制作，消耗四块青铜炉壁和一座原青铜丹炉；成型的高阶炼器鼎也能使用这条炉方。

<Row>
  <BlockImage id="yuanxian:alchemy_array_controller" scale="1.2" />
  <BlockImage id="yuanxian:alchemy_array_input" scale="1.2" />
  <BlockImage id="yuanxian:alchemy_array_output" scale="1.2" />
</Row>

## 按蓝图搭建炉体

**青铜丹炉阵**。拖动图中的炉体可以查看背面。

<GameScene zoom="1.7" interactive={true}>
  <ImportStructure src="./assemblies/alchemy_bronze.nbt" />
</GameScene>

把炉心放在承台正前方。用搭建终端查看各档阵图和留空位置，炉体成型后从炉心左侧打开已安装的舱室。

用石砖、铜锭和红石制作 <ItemLink id="yuanxian:machine_chamber" />。承台外沿的每个格位都可选装，炉心所在格除外。让舱门朝向外侧，右键设为进料、出料或供灵。三档依次可选 15、31 和 43 个格。供灵舱上、中、下品分格存放，丹炉从下品格补充基础燃料。

## 用终端搭建和扩建

创造模式下，手持终端右键尚未成型的炉心或阵枢，场地合适时会直接搭好一档。潜行右键可先选档；对已成型的核心右键可继续升级。创造搭建和修复都免材料，仍需要留出空间。

安装 JEI 后，悬停核心、构件或可替换的舱室并查询用途，打开「多方块搭建」。拖动阵图可以转向，滚轮可以逐层查看。下方按整座阵列统计用量，带「≤」的构件可以换入对应位置。

在普通炼器鼎的「炉方 → 构件」用 2 枚赤铜锭、1 块青纹玉和 1 个指南针做一台 <ItemLink id="yuanxian:array_terminal" />。放好炉心，手持终端对准它右键打开。终端也能搭建和扩建玄枢炼器鼎。

点档位看目标炉体。底下的物品槽显示本次待放的数量，选中一格可以核对背包库存，并在炉体旁找到对应摆位。「用料清单」还可查看整座用量。拖动空白处转动视角，右上角可查看目标炉体的成形外观。

备齐构件后点「搭建」，终端从快捷栏和主背包取用待放的普通构件。升级时保留炉心、库存和仍适配新阵图的舱。终端会返还移出阵图的构件及其库存，现场其他挡路的物品需先清理。点「拆除」可回收当前成型炉体，背包满时物品落在玩家身边。

## 用终端搭建乾坤阵

<GameScene zoom="3" interactive={true}>
  <Block id="yuanxian:qiankun_floor" pos="0 0 0" />
  <Block id="yuanxian:qiankun_core" pos="0 1 0" />
</GameScene>

在 JEI 阵图右侧点选相连的阵段，可预先计算不同布局要用的阵砖、廊柱、阵梁和预留架。

乾坤核心在普通炼器鼎的「炉方 → 构件」制作，消耗海晶碎片两份、紫水晶碎片一份、铜锭两份、指南针一个和磨制深板岩三块。把核心放在<ItemLink id="yuanxian:qiankun_floor" />上，手持搭建终端对准核心右键。1 × 1 由核心和正下方的一块阵砖组成。地基位置为空时，终端会把这块阵砖计入待放用料。

东西和南北尺寸都能在 1 到 7 段之间调整。添加第一段时，终端会把阵台铺在与地基齐平的那一层。点阵段图可勾选共边相连的阵段，「填满」会补齐所选尺寸的矩形。终端会在现场标出缺件和障碍。

已有阵段时，先手持终端潜行右键标记核心，再右键打开扩建。已完成的阵段会锁定。若整次扩建需要的构件超出背包存量，可以「搭建本段」，补料后继续。尺寸达到 7 × 7 时，阵台最大占地为 43 × 43 个方块。

## 选择丹方，授权连续开炉

先觉醒灵根，手持丹方右键永久学习。靠近炉心打开界面，选择已学丹方，补足所需药材与下品灵石，再明确启动连续炼制。启动时保存授权者当时的炼丹资质上限，每批开炉分别保存本批品质决定，旁人不能靠接手界面提高已开始批次的品质。

进药口只接收当前丹方需要的药材；灵石口只接收下品灵石标签中的物品；出丹口只允许取出成品。把漏斗从炉体外侧指向进药口和灵石口，在出丹口下方用漏斗取丹。进药口和灵石口从朝外的一面接收物品，出丹口从朝外面或下方提取。所有物品都归炉心保管，端口没有第二份库存。

输出满时当前批次暂停，腾出空间后继续。停止连续炼制只阻止下一批，已经投入的当前批次继续。拆坏炉阵会暂停当前批次，按蓝图修复后可恢复；拆掉炉心会掉落实存物品，未完成产物作废。机器区块卸载或世界关闭时停止计时，不补算离线产量；授权玩家退出但机器仍加载时可以继续生产。

## 扩建回焰丹炉和凝露丹炉

**回焰丹炉**

<GameScene zoom="1.1" interactive={true}>
  <ImportStructure src="./assemblies/alchemy_return_flame.nbt" />
</GameScene>

**凝露丹炉**

<GameScene zoom="0.85" interactive={true}>
  <ImportStructure src="./assemblies/alchemy_condensing.nbt" />
</GameScene>

| 炉体 | 方形承台 | 通用舱可选格 | 新增可连续炼制的丹方 |
|---|---|---|---|
| 青铜丹炉阵 | 7×7 | 15 | 一、二级常用丹、战备丹、全部筑基丹方、补基丹、开脉丹与拓基丹 |
| 回焰丹炉 | 11×11 | 31 | 三级常用丹、凝金丹、淬金丹 |
| 凝露丹炉 | 15×15 | 43 | 凝婴丹、续婴丹、化神丹、育婴丹与炼神丹 |

三档运行时都可以从炉腹火窗看到炉火。回焰炉运行时有一条金龙环绕，凝露炉的金龙与淡紫龙分别沿上下两层反向盘旋。

回焰炉身固定用两根回焰弯管。凝露炉身固定用两根回焰弯管和四根凝露柱。带金边的同类舱位可另装对应构件。四种专用构件都可以在炼器鼎的「炉方 → 构件」铸造。

| 扩建件 | 铸造条件 | 每批材料 |
|---|---|---|
| <ItemLink id="yuanxian:alchemy_array_retort" /> ×2 | 筑基，玄枢炼器鼎 | 赤铜锭 ×3、任意筑基套装锭 ×2、下界石英 ×2、赤炉藤 ×1 |
| <ItemLink id="yuanxian:alchemy_array_return_pipe" /> ×2 | 筑基，玄枢炼器鼎 | 玄铁锭 ×2、黑石 ×4、岩浆块 ×2 |
| <ItemLink id="yuanxian:alchemy_array_condenser" /> ×4 | 金丹，凝火炼器鼎 | 陨星铁锭 ×4、末地石 ×6、紫颂果 ×2 |
| <ItemLink id="yuanxian:alchemy_array_sorting_tray" /> ×2 | 金丹，凝火炼器鼎 | 任意金丹套装锭 ×2、青纹玉 ×2、星露草 ×2 |

## 用两只药胆轮炼

在「丹方」页分别给药胆甲与乙选择丹方，用药槽右边的加减按钮设定每轮批数。开启后，炉心炼完甲的设定批数，再炼乙，然后回到甲。轮到的药胆缺料时，炉心等待补料。把乙的批数设为零，就会连续炼甲的丹方。

站在炉前面向炉体，左边是药胆甲，右边是药胆乙。分别在它们朝外的面接漏斗。接到进药口的药材送入甲槽。两只药胆共用炉心的灵石槽。启动者需要学会参与轮炼的全部丹方。

## 用分丹盘取丹

凝露丹炉成型后，打开「分丹」，逐项选下品、中品、上品与极品的取丹口。玩家面向炉体时区分左盘和右盘，两盘下方均可接漏斗。默认四品从原总出丹口取出。改设分丹盘后，漏斗只从该品级指定的出口取丹，炉心界面仍可直接拿走任意成品。

## 不能开炉时

检查中层中心是否被堵、端口是否朝外、组件是否缺失，以及周围区块是否已加载。一个端口同时对应多个合法炉阵时也不能传输。炉火随服务器报告的运行状态点燃。炉心界面会显示缺件、材料和进度。
