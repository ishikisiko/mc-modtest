# 洞天住宅和七城留地

玩家经常换州，建好的居所、仓储和工坊需要有一个能反复回去的地方。这份[三维设计稿](https://assets.ishiki333hhh.win/previews/residences-20261227/)用 0.245.1 的六张施工单作对照。0.246.0 已接入浮岛、六套住宅、七城街坊和枣红皮望泉枣。[游戏入口和施工规则](../features/housing-integration.md)

## 住在哪里，怎样回来

几位朋友在同一片虚空中各有一座浮岛。岛上可以自己造房，也能选择整套住宅。[浮岛预览](https://assets.ishiki333hhh.win/previews/residences-20261227/#island/water_courts)可以切换空岛与建成后的样子。样稿中央有 64×72 格平地，前沿留石坪，住宅入口接到石坪。房子以外的平地留给玩家扩建。

玩家在野外用符箓回洞天。归府符在成功入岛后消耗一张。传送前，服务器检查玩家手里的符和岛上的落点；传送失败时保留符箓和上一次的回程位置。从石坪离岛时可以直接回到出发地，无须再用一张符。服务器单独记录每个人的来处，不占用[闪回符的标记](../features/talismans.md#传送符)。若回程位置被堵，玩家留在岛上，回程位置也保留。城镇、宗门和石碑附近是否另设免费入口，留到讨论进出方式时再定。

进出洞天不改变玩家登记的[兽潮定居城](../features/beast-tide.md)。城中户籍执事负责定居登记，石坪负责选房。岛上可以用床设置重生点。离岛后工坊是否常驻运转、宠物同行和已建工坊搬迁仍待讨论。

## 六套住宅的走法与用料

| 住宅 | 主要改动 | 适合查看的地方 |
|---|---|---|
| [双院水廊宅](https://assets.ishiki333hhh.win/previews/residences-20261227/#water_courts) | 木廊从西岸伸向池心，短桥正对月洞门，竹院后方是带腰檐的二层起居楼。 | [站在茶亭里](https://assets.ishiki333hhh.win/previews/residences-20261227/#water_courts/inside)看月洞门和后楼，沿岸另有通往厨房的近路。 |
| [叠台书楼宅](https://assets.ishiki333hhh.win/previews/residences-20261227/#library_bridge) | 三段宽阶经樱树石台、晒书台通往藏书楼，高廊接卧房。 | [坐在窗下的书案前](https://assets.ishiki333hhh.win/previews/residences-20261227/#library_bridge/inside)能看到樱树，晒书台下还摆了茶桌。 |
| [曲院作坊宅](https://assets.ishiki333hhh.win/previews/residences-20261227/#workshop_courts) | 作坊前留出 15×9 格卸货场，炉上抬脊开气窗，料库旁的长廊转进后宅。 | [从卸货场看作坊气窗](https://assets.ishiki333hhh.win/previews/residences-20261227/#workshop_courts/inside)，上账房小阁看吊料盘，再沿回廊去临水书房。 |
| [杉廊双院宅](https://assets.ishiki333hhh.win/previews/residences-20261227/#shanlang) | 五开间低廊串起菜畦和浅池。廊下有茶炉、坐凳和读书的位置。 | [从西院厨房进廊](https://assets.ishiki333hhh.win/previews/residences-20261227/#shanlang/inside)，再到东院的临池木台。 |
| [赤陶桥院楼](https://assets.ishiki333hhh.win/previews/residences-20261227/#chitao) | 书房通往桥心茶厅。桥东接折梯，桥下两道拱门留出到池边的路。 | [从前院看桥心茶厅](https://assets.ishiki333hhh.win/previews/residences-20261227/#chitao/inside)，穿过桥下的双拱门到池岸。 |
| [岩台水庭居](https://assets.ishiki333hhh.win/previews/residences-20261227/#yantai) | 岩台上是主屋和挑出山脊的茶亭，两级跌水流入前池。 | [走过池边栈道](https://assets.ishiki333hhh.win/previews/residences-20261227/#yantai/inside)，沿瀑旁石阶上茶亭，或从厨房后面回到主屋。 |

原版草方块、泥土、沙砾、种植土、树木和水都按实际方块放置。花池边和池内土各占自己的格子，沙砾下有整块支撑。梁柱、隔扇、筒瓦、栏杆与家具按用途选[七府营造的共用做法](../features/runtime-resource-packing.md#建筑构件目录)，水下木桩选可含水的柱脚。木格双开门和月洞门保留整件结构。

### 为什么原来的地面会显示「院宅建筑细部」

旧图用半格砖石托住半格沙砾，花池也曾在石边上加一层薄土。[住宅生成器](../../tools/housing/materialize.py)把同一格里的这些几何合成一个住宅细部方块。按 0.245.1 施工单逐格查实际模型的面贴图，得到下表。点击房名可以直接定位一格。

| 0.245.1 住宅 | 含沙砾贴图的细部 | 含泥土贴图的细部 |
|---|---:|---:|
| [杉廊双院宅](https://assets.ishiki333hhh.win/previews/residences-20261227/#shanlang/before/ground) | 184 | 78 |
| [赤陶桥院楼](https://assets.ishiki333hhh.win/previews/residences-20261227/#chitao/before/ground) | 534 | 90 |
| [岩台水庭居](https://assets.ishiki333hhh.win/previews/residences-20261227/#yantai/before/ground) | 414 | 66 |

另外三套原来的沙砾和六套原来的草方块都使用原版方块。旧花池有些绿植用的是树叶贴图做的细部。六张新稿不使用旧住宅细部。可以在预览下方选沙砾、泥土或草方块，再切换现版与新稿，查看各自的方块名称和状态。遇到地表下的泥土，预览会自动剖开到那一层。

## 州城如何分地

[七城分区图](https://assets.ishiki333hhh.win/previews/residences-20261227/#town/donghuang)按分包里的原始地界、入口、道路和周边建筑绘制。每处给玩家留一片连续的 1,152 格空地，占原面积的四分之一，具体用途以后再定。其余 3,456 格包含民居、公共设施和巷道。中州庄园保持原样。

七处街坊共安排 15 户民居。[整城预览](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#lingyue/city)按分包里的坐标放回每一处街坊。点全景里的「原宅地」可直接看地块和两侧的街巷。「相邻街区」能看到它与街市的关系。切换「现版宅地」和「街坊新稿」会保留机位，点「留地近景」可以看清铺面和街巷的衔接。「标出留地」只画边界，便于核对地面颜色。要看室内或逐格核对建材，可打开「街坊剖切」。

七处留地都只换脚下的一层。雪地用整块雪，西漠的散沙下面有完整的地基，石坪和草地与巷边齐平。玩家仍可使用整片空地。分区图的地面颜色取自实际方块的顶面贴图。

| 整座州城 | 街坊 | 留地近景 | 从原入口看 | 民居和公共设施 |
|---|---|---|---|---|
| [东荒](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#donghuang/city) | [原宅地](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#donghuang/ward) | [暖灰街石与红花岗岩](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#donghuang/ground) | [府门前阶](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#donghuang/entry) | 巷子从两户人家和留地之间穿过，南边是折街集场、卸货坪和仓屋。 |
| [灵岳](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#lingyue/city) | [原宅地](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#lingyue/ward) | [崖边苔石与青石板](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#lingyue/ground) | [南巷口](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#lingyue/entry) | 保留东南侧的果菜摊，歇脚院正对摊间穿堂。向北经正阶或水边小梯上茶廊。 |
| [北原](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#beiyuan/city) | [原宅地](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#beiyuan/ward) | [雪地与寒青石](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#beiyuan/ground) | [宅田巷](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#beiyuan/entry) | 东面布置谷仓与理粮棚，南边用矮墙和有窗的后廊围出暖炉院。 |
| [东海](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#donghai/city) | [原宅地](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#donghai/ward) | [盐白石坪与海青岸石](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#donghai/ground) | [西宅巷](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#donghai/entry) | 北面的船架和三排补网架共用作业场，西侧两户联宅和南边的小院共用支巷。 |
| [西漠](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#ximo/city) | [原宅地](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#ximo/ward) | [夯砂与散沙](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#ximo/ground) | [西泉密巷](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#ximo/entry) | 驼棚一侧留出卸货通道，另一端通向汲水院。两户之间有石阶上屋顶。 |
| [南疆](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#nanjiang/city) | [原宅地](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#nanjiang/ward) | [泥砖与苔纹石](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#nanjiang/ground) | [南巷口](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#nanjiang/entry) | 晒药场和收药柜之间有雨廊。竹梯通到两栋干栏住宅之间的晒台，底下留出水沟。 |
| [魔域](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#moyu/city) | [原宅地](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#moyu/ward) | [深板岩与暗铜线](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#moyu/ground) | [东巷口](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#moyu/entry) | 台屋相向而建，共用两段石阶之间的小巷。钟亭与分药堂之间留出供街坊通行的石坪。 |

只有灵岳这处宅地里已经有一排铺子。分区草图最初只读了建筑清单，回读实际施工切片后，才看到了果菜摊和摊前的铺面。新稿把歇脚院移到它们西边，可直接[查看原摊位](https://assets.ishiki333hhh.win/previews/residences-20261227/city.html#lingyue/v3/before)。七处原街口的位置和标高都沿用分包数据。东荒和灵岳的街口比宅地高一格，新稿把下行石阶放在地界内，另外五城平接。检查时将整片玩家留地从通路中排除，从街口出发仍能抵达 78 个标注位置。

## 泉驿城的望泉枣

[试种页](https://assets.ishiki333hhh.win/previews/sand-tree-20261228/#well/rust)展示同一树种的三款树皮。每张贴图都按原版原木的 16 × 16 像素手绘。沙褐皮有深浅错开的竖裂纹，枣红皮有短横纹，沙白皮带深褐斑。在[树干近景](https://assets.ishiki333hhh.win/previews/sand-tree-20261228/#bark/rust)点「对照原版金合欢」，就能看到驼棚旁同一格上原来的树。

汲水院把原来的两棵金合欢换成一株望泉枣，给低枝留出伸向井台的空间。两处草床都换成了有沙基支撑的原版沙子，玩家留地的铺面和范围不变。

游戏采用枣红皮，试种页保留另外两种树皮供对照。

- 在西漠沙地找到野树，打落树苗后，可以直接种在沙子或红沙上。光照、空间充足时自然长成，骨粉可催长。整树放不下时保留树苗。驼棚旁的干沙地也能长出完整树冠。
- 每轮坐果时，检查树根水平 10 格内、高差不超过 4 格的露天水面。水源至少连成 2 × 2 格，取最近的一侧挂果；井边样树结了三串。采下的枣可作干粮。水面有变化时，下一轮结果再决定挂在哪边。驼棚的炼药锅不算水源。
- 用斧头砍树可取原木，浅蜜色木板可以做门窗、台阶和围栏。木料带有原木标签，树叶会消退并有机会掉落树苗。连锁采伐和补种沿用炼器斧规则。

## 复看图纸

[独立预览源码](../../tools/residence_study/)只向指定输出目录写网页。用包含核心包及 world、blocks、art 的分包目录和对应的客户端资源缓存重建。预览图册由网页同一相机输出，需要本机已有的 Playwright 和 Chromium。如果使用非默认安装路径，可通过 `PLAYWRIGHT_CORE` 指向模块目录，`CHROMIUM_EXECUTABLE` 指向浏览器可执行文件。

```bash
python3 -m tools.residence_study.build --bundle reports/yx-push/current/bundle --out reports/residence-study/site
node tools/residence_study/posters.cjs reports/residence-study/site
python3 -m tools.residence_study.sand_tree --bundle reports/yx-push/current/bundle --city reports/residence-study/site --out reports/sand-tree/site
node tools/residence_study/posters.cjs reports/sand-tree/site sand-tree
```

生成预览时回读方块状态和贴图，检查占地、池岸、沙砾支撑和预留区边界。按半格采样，用开启的院门检查从入口到标注站位的通路。整城预览按冻结清单逐一核对七座州城的地形、6,100 个施工切片、街铺和地标。两版共用地界以外的同一座城，宅地从地表下两层开始替换。预览范围止于州城数据的外缘，城外随种子生成的山水、NPC 和运行时活动不在图内。浏览器无法启用 WebGL 时，仍可使用相同机位的静态图切换城市、视角和新旧稿。床按原占地简化绘制，原有树木取自原版生成记录，望泉枣使用独立试种模型。光影和水流为离线展示。预览中的「现版」指 0.245.1；游戏内建造和州城生成从 0.246.0 采用新稿。
