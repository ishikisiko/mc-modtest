# 州城改造归档 · 2026 年 12 月 8 日

**实施进度。** 0.196.0 先将东荒、灵岳的地形、街区、闭合城墙和三座绞盘城门接入新世界。两座地标随整城落下外形。其余城镇与地标交互、特效仍按设计稿推进。归档保留可继续修改的整城研究稿和八件地标样件。

工作台「城镇预览」默认打开含新门楼的整城大图，可在同一机位对照游戏现版。东荒含南、北两门，灵岳含南门。[整城大图](https://assets.ishiki333hhh.win/previews/city-gate-full-20261209/whole.html)

[东荒和灵岳的游戏生成预览](https://assets.ishiki333hhh.win/previews/capital-generated-0.196.1/index.html)直接从发行包读取高度场和 NBT 切片，可切换整城、城门和街市视角。[导出方法](../../../../tools/province_capitals/web_review/README.md)

## 当前改造进度（2026-12-09）

东荒三驿长谷城、灵岳错台山城已接入 0.196.0，整城、闭合城墙及三座机关城门已完成新档服务端检查。两城正式生成预览已接入[源仙工作台的「城镇预览」](https://assets.ishiki333hhh.win/drop-workbench/#towns)。下一步继续细化这两座城，调整后用对应版本的正式生成数据更新预览。

北原、东海、西漠、南疆、魔域五城的本轮改造暂缓，现有设计稿保留。各城改造完成后再加入工作台。

城门与城主府共用的木、石、瓦和铁件按[营造方块规划](building-materials.md)推进。

## 设计与源文件

| 归档 | 保存内容 | 预览 |
|---|---|---|
| [八州地标设计包](landmarks.zip) | 八件新稿及原稿对照、逐格蓝图、核心坐标、组成部件、材质变体、动效时序、八段动图和作者脚本。每座的逐格数据在包根目录的 `<州域 ID>.plan.json`，动效在 `effects.js`，造型源在 `author/`。 | [三维预览](https://assets.ishiki333hhh.win/previews/provincial-landmarks-20261208/index.html) · [八城动图](https://assets.ishiki333hhh.win/previews/provincial-landmarks-20261208/gallery.html) |
| [城镇改造研究包](town-studies.zip) | `towns/` 存中州以外七城的总平面、地形剖面、道路和地块，`art/` 存对应概念图。`lingyue/` 存最新灵岳整城、地形与建筑脚本、街铺陈设和截图，`reference/` 存重建所需的建筑与地形输入。`donghuang/` 存东荒折街整城的布局源包、马厩结构样件及整体视图。 | [七城总图](https://assets.ishiki333hhh.win/previews/seven-markets-20261207/towns/index.html) · [灵岳整城](https://assets.ishiki333hhh.win/previews/seven-markets-20261207/lingyue/index.html#whole) · [东荒折街](https://assets.ishiki333hhh.win/previews/seven-markets-20261207/city/index.html) |

灵岳以南关下市、断崖浮岛、上下双桥和北岸上城为一座完整城镇，东崖有另一条上山路。本次归档包含扩街后的 25 处铺摊和药廊 5 个柜台，以及加大后的面馆、客栈和药廊。整城预览内的镇岳玄璧是此前在上城原址审阅的造型，八州地标包保存的是随后按整格多方块重做的版本。

东荒改造稿已撤去东岸粮道旁的旧折街主市前场。原址随河岸放坡，近水处露出碎石，草坡接回粮道。[河岸近景](https://assets.ishiki333hhh.win/previews/seven-markets-20261207/city/index.html#riverbank)

东荒七家店与三匹马在 0.196.0 随折街搬迁，柜台、马栏和原生经营设施一起落位。[商铺构造](../../../../blueprints/province_capitals/market/donghuang.json) · [两城落位参数](../../../../blueprints/province_capitals/renovation/cities.json)。

## 城防补充 · 东荒走线讨论

**本轮七州改造要求整个城周有完整闭合的城防兜底。** 走线由各城的新地形和地块决定。墙段、山楼、陆关、水关与山体的衔接要能首尾合拢。V10 城墙记录属于此前版本，本轮走线以当前改造稿为底。

东荒以正在评审的 272 × 448 格三驿长谷城建模。现稿的西山侧缘可沿地表进入西坡坊巷，东侧也可接入粮道。贴崖合围稿在西侧商院后和东侧府台后嵌墙，在缓坡设墙和山楼；双翼登山稿将两翼外推到高脊。两稿均接南北关，溪流的两次穿界均留水关。三格宽走线包住除两座陆关外的 77 处既有地块。0.196.0 的游戏世界采用贴崖合围路线，双翼登山稿留作造型对照。[走线和高度场归档](donghuang-enclosure.zip) · [两案平面](https://assets.ishiki333hhh.win/previews/seven-markets-20261207/donghuang-walls/index.html) · [城内三维试放](https://assets.ishiki333hhh.win/previews/seven-markets-20261207/donghuang-walls/model.html)

## 七州城门

本轮七城总图标出的九处对外陆门已换成大门台。门洞正对进城道路，值房放到城墙内侧的路边。每处陆门都有一套内侧绞盘，带动两扇包铁木门横移启闭。东荒南北两关和灵岳石阶南关已放入现有整城模型；北原、东海、西漠、南疆和魔域可从总图打开各门的独立体素样件。东荒和灵岳已进入正式生成，其余城门随所属城镇实施。[城门样件](https://assets.ishiki333hhh.win/previews/seven-markets-20261207/gates/index.html) · [全部实景图](https://assets.ishiki333hhh.win/previews/seven-markets-20261207/gates/gallery.html) · [造型源和落位说明](gates/README.md)

## 八州地标

下表给出本批的造型和表现方向。地标在城中的职责沿用[八州地标与生活环境设计](../../../province-capitals-environment-design.md)及[原设计目录](../../../../blueprints/province_capitals/environment_design/catalog.json)。

| 州域 | 地标 | 本稿特效 |
|---|---|---|
| 灵岳 | 镇岳玄璧 | 光自铜托分行，沿青玉山纹上行，再在璧孔边缘合拢。 |
| 东海 | 镇海巨盘 | 水纹自潮槽进入盘心，长针偏转，潮尺逐级亮起。 |
| 西漠 | 承露天瓶 | 瓶口聚露，露水沿瓶肩汇至侧嘴，落入承露池。 |
| 北原 | 负雪玄武 | 侧炉透红，暖光沿甲缝传到背炉，炉口散出热汽。 |
| 南疆 | 护城灵木 | 板根向树心传光，枝冠依次亮起，金叶落向祭庭。 |
| 东荒 | 镇谷古剑 | 左拓纹石引光，光沿剑脊往返，由右拓纹石接收。 |
| 魔域 | 地火玄鼎 | 地火沿三足上行，鼎腹升温，炉口迸出火星。前庭已有炼器用途。 |
| 中州 | 天枢浑仪 | 游环绕承轴转动，观测球前的星点逐个亮起并连成星宿。 |

## 已确定的玩法

- **西漠承露天瓶**。瓶口凝露后，玩家用空瓶接取。一瓶天露浇在一株灵植上，使它生长一个阶段。
- **东荒镇谷古剑**。玩家在剑坪选择两门已学功法，将熟练度从旧功法转给新功法，适用范围包括剑法、拳法、术法、身法和心法。旧功法按实际转入量等额扣除，目标达到圆满即停止，多余点数留在原功法。原始学习境界和品阶相同才可跨类型互转，是**待确认的配对条件**。预览用 30 点展示光效。
- 其余六城保留上述地方用途和特效设计，新增的玩家收益待定。身法达到相应修习要求后的免摔归身法设计。

## 归档核对

地标包与此前交付的下载件字节一致。七城总图和灵岳模型可从城镇研究包的输入重建。灵岳构建步骤见包内《使用说明》。设计包里的材质编号为拟注册方案；此次归档不代表已经完成游戏注册、世界生成或实机验收。

| 文件 | SHA-256 |
|---|---|
| `landmarks.zip` | `49b5de4568c90a6b262438bccab0fdf84faa143497eec557f95df235e851e209` |
| `town-studies.zip` | `c6305f2d3c07c4260ec0b5918f2115e17b022c3eeafbcf94cab4b78eb7700227` |
