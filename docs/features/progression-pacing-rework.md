# 修行节奏、破境丹与资质成长

> 0.258.0 已实装。第一节记录 0.257.0 的问题，其余章节列出当前规则。炼气和筑基的整体游玩时长是平衡目标，仍需在正常生存流程中计时。

这次调整保留了开局至炼气三层的修为需求。之后，玩家可以自己种药炼丹，也可以通过工坊交单或讨伐积累信誉、声望和灵石，购买所需的破境丹。跨州舆图传送未改动。

游戏内可查[修行路线](../../guidebook/getting_started/route.md)、[丹方和炉体](../../guidebook/getting_started/alchemy.md)、[购丹价格与限额](../../guidebook/getting_started/commerce.md#破境丹怎么买)、[资质培养](../../guidebook/getting_started/fates_and_skills.md#提高资质)和[渡劫操作](../../guidebook/getting_started/tribulation.md)。

---

## 一、0.257.0 的修行节奏

### 1. 纯打坐时间短且修为总量倒挂
- 在 [BasicBreathingSettlement.java](../../src/main/java/com/example/yuanxian/cultivation/meditation/BasicBreathingSettlement.java) 中，打坐每 `10 ticks`（0.5 秒）结算一次，默认灵性 `10`：普通打坐每秒涨 `20` 修为，灵石打坐每秒涨 `100` 修为，固本每秒涨 `20` 稳定度。
- 按 [mortal.json](../../src/main/resources/data/yuanxian/yuanxian/realm/mortal.json)、[qi_refining.json](../../src/main/resources/data/yuanxian/yuanxian/realm/qi_refining.json) 与 [foundation_establishment.json](../../src/main/resources/data/yuanxian/yuanxian/realm/foundation_establishment.json) 统计（扣除每次突破保留的一半稳定度）：
  - 感气至炼气九层圆满（10 阶段）：总修为 `14,500`，净需固本 `4,100`。无任何加成纯挂机约 **15.5 分钟**；投入 430 颗下品灵石加速不到 **6 分钟**。
  - 筑基初期至后期圆满（3 阶段）：总修为 `10,800`（反而低于炼气总和），净需固本 `3,275`。无加成纯挂机约 **11.7 分钟**；灵石加速约 **4.5 分钟**。
- 两段合计，零加成纯挂机仅需 **27.2 分钟**即可准备结丹，且炼气境内无需服丹的普通晋层会在打坐中自动连续突破。

### 2. 常规药铺 0 档全境直售破境丹
- [CommerceRules.java](../../src/main/java/com/example/yuanxian/sim/commerce/CommerceRules.java) 会将 [production_orders.json](../../src/main/resources/data/yuanxian/world_sim/production_orders.json) 中的全部丹药自动生成 0 档下品零售条目，且 [CommerceEngine.java](../../src/main/java/com/example/yuanxian/sim/commerce/CommerceEngine.java) 不按州域过滤。
- [player_economy.json](../../src/main/resources/data/yuanxian/world_sim/player_economy.json) 仅对筑基丹设置了 `80` 声望门槛。玩家在出生城东荒即可零声望直接购入下品开脉丹（27 灵石）、拓基丹（60 灵石）、凝金丹（159 灵石）及更高阶破境丹。小阶段破境丹与凝金丹在服用或起劫时不限品质，导致 [supply-reputation-unlocks.md](supply-reputation-unlocks.md) 的 20 档商行信誉、宗门供货及整个炼丹种植链路在破境环节被绕开。

### 3. 自炼丹道线存在五处速通漏洞
1. **资质书与研究手记可由廉价原版矿石无限瞬发合成**：[tools/aptitudes/content.json](../../tools/aptitudes/content.json) 中，一至三阶资质通论、资质灵果与研究手记分别用下品灵石、下界石英、钻石合成。[AptitudeCultivation.java](../../src/main/java/com/example/yuanxian/aptitude/AptitudeCultivation.java) 使用资质书无冷却、无研读耗时，每本直接加 `10` 点，挖 8 块下界石英即可在数秒内从 30 点拉到 180 点，越过筑基丹（120）与凝金丹（175）门槛。
2. **NPC 名师授业无冷却和次数限制**：花 10 下品灵石在高资质 NPC 旁站立 10 秒即可加 `5` 点，可连续点击直到老师上限。
3. **凝元果枝与灵植支持原版骨粉瞬间催熟**：[NingyuanFruitBlock.java](../../src/main/java/com/example/yuanxian/orchard/NingyuanFruitBlock.java) 的 `isBonemealSuccess` 恒为 `true`，[SpiritCropBlock.java](../../src/main/java/com/example/yuanxian/block/SpiritCropBlock.java) 仅三阶且每次骨粉必涨一阶，施培元肥后拍两下骨粉即可当场收获二境上品凝元果，赤炉藤和星露草同理。同时 [orchard/rules.json](../../src/main/resources/data/yuanxian/orchard/rules.json) 的野生树成熟果概率为 `0.6`，野外可直接摘熟果。
4. **高阶破境丹方在工作台直接合成**：筑基丹、拓基丹、凝金丹及更高阶丹方均可在工作台用纸/书、原料与 1 灵石直接合成，架空了商行特供丹方与炼丹研究手记的复原机制。
5. **开局青铜单炉可手炼全五境丹药且成丹偏易**：[alchemy/rules.json](../../src/main/resources/data/yuanxian/alchemy/rules.json) 中拓基丹 26 秒、筑基丹 30 秒、凝金丹 50 秒，普通青铜单炉均可直接手炼，自炼破境无需搭建丹炉阵；按 [crafting/quality.json](../../src/main/resources/data/yuanxian/crafting/quality.json) 计算，达到最低资质后拓基丹单颗成丹率约 95%，凝金丹更是大概率直接出上品。

### 4. 天道筑基零消耗且雷伤随自身最大生命缩放
- 按 [tools/tribulation/rules.json](../../tools/tribulation/rules.json) 与 [TribulationManager.java](../../src/main/java/com/example/yuanxian/cultivation/tribulation/TribulationManager.java)，天道筑基不消耗任何丹药或物品，点击面板即可启动；四档雷劫单道原始伤害统一为 `起劫最大生命 × 0.26`。
- 炼气九层基础生命 `46`，单道原始伤约 `11.96`，经肉身防御与普通铁甲减免后每道仅掉 4～6 点血，原地站 24 秒即可无战备通过，直接拿到最高 4 档天道根基，与地道筑基的投入形成倒挂。同时血量越高雷伤越高，形成反向激励。

---

## 二、游玩目标和三条推进路线

1. **阶段游玩时长参考**（正常生存节奏，含探索、生产、战斗与修炼）：
   - **炼气期（东荒）**：约 **1.5～2.5 小时**。
   - **筑基期（灵岳、北原、下界）**：约 **3～5 小时**。
   - **金丹、元婴、化神**：按大境界递增拉长，依次衔接东海西漠、南疆魔域与中州内容。
2. **三条可交替使用的推进路径**：
   - **炼丹种植线**：以自炼破境丹为主，投入时间经营灵田、凝元果园、多方块丹炉阵与炼丹资质，单颗灵石成本最低，并可通过高品质成丹获利。
   - **商贸工坊线**：允许玩家跳过炼丹，通过炼器工坊交付州城订单或宗门月度采购单积累商行信誉与灵石，在对应州城特供或宗门琳琅阁高价限购破境丹。
   - **探索战斗线**：通过江湖榜远征、城镇讨伐、古迹与首领战积累江湖声望与妖丹战利品，以高江湖声望加灵石（大境丹另附对应妖丹）购入破境丹。

---

## 三、境界修为曲线与打坐提速机制

**涉及配置**：`data/yuanxian/yuanxian/realm/*.json`、[gathering/rules.json](../../src/main/resources/data/yuanxian/gathering/rules.json)

### 1. 重排五境修为上限
保持开局到炼气三层的轻快手感，修正筑基低于炼气的倒挂，并按大境界拉开跨度（稳定度上限继续维持 `cultivation_cap / 2`）：

| 大境界 | 0.257.0 修为合计 | 0.258.0 修为合计 | 各阶段修为 |
|---|---:|---:|---|
| 凡人感气 + 炼气 1～3 层 | 4,600 | **4,600** | 1000 / 1100 / 1200 / 1300 |
| 炼气 4～9 层 | 9,900 | **19,400** | 2000 / 2400 / 2800 / 3400 / 4000 / 4800（含感气合计 **24,000**） |
| 筑基（初 / 中 / 后） | 10,800 | **42,000** | 10,000 / 14,000 / 18,000 |
| 金丹（初 / 中 / 后） | 21,840 | **90,000** | 24,000 / 30,000 / 36,000 |
| 元婴（初 / 中 / 后） | 37,880 | **190,000** | 50,000 / 64,000 / 76,000 |
| 化神（初 / 中 / 后） | 39,600（初+中） | **400,000**（初+中） | 170,000 / 230,000（后期固本上限 138,000） |

### 2. 打坐时间与聚灵阵

按灵性 10、20 TPS、每次突破保留一半稳定度、无额外加成计算。感气至炼气九层圆满需补 7,200 点稳定度，筑基初期至后期圆满需再补 13,800 点。两段普通打坐分别需要 26 和 46.5 分钟；全程灵石打坐分别需要 10 和 18.5 分钟，消耗 780 和 4,360 枚下品灵石。计算只含修为和固本，不计获取丹药、探索、突破动作和失败重试。

- **聚灵阵倍率调整**（`gathering/rules.json`）：
  - 四方聚灵阵（低级，下品燃料）：`+25%` → **`+35%`**；
  - 中品玉阶聚灵阵（中级，中品燃料）：`+40%` → **`+80%`**（推动筑基期采灵岳青纹玉与下界石英升级阵台）；
  - 上品金梁聚灵阵（高级，上品燃料）：`+60%` → **`+140%`**。
- 聚灵阵和主修心法加快修为增长。修为满后转入固本，固本增益独立结算。

---

## 四、破境丹获取重整（撤销 0 档直售，保留商贸兜底）

**涉及模块**：[CommerceRules.java](../../src/main/java/com/example/yuanxian/sim/commerce/CommerceRules.java)、[CommerceEngine.java](../../src/main/java/com/example/yuanxian/sim/commerce/CommerceEngine.java)、[supply_unlocks.json](../../src/main/resources/data/yuanxian/world_sim/supply_unlocks.json)、[player_economy.json](../../src/main/resources/data/yuanxian/world_sim/player_economy.json)

### 1. 常规药铺（0 档）货架收口
- 常规货架保留回灵丹、养元丹、回春丹与六味基础药材。六味药材每份零售 4 枚下品灵石，订单给 3 枚，直接卖给药铺得 2 枚。
- 常规药铺出售的日常丹按**所在州城境界**过滤（东荒只卖一阶，灵岳/北原卖一至二阶，东海/西漠及以上卖一至三阶）。
- 全部破境丹移出 0 档常规货架。

### 2. 州城和宗门的购丹门槛

在指定州城药铺打开「特供」。商行信誉与江湖声望满足一项即可购买下品丹；两项都够时优先使用商行信誉，免交妖丹。下表单价按下品灵石计。州城同种丹药跨州、跨品质共用个人额度，每七个游戏日开脉丹限两颗，其他每种限一颗。

| 丹药 | 自炼最低资质和炉体 | 州城及商行信誉 | 江湖声望及材料 | 下品单价 | 本宗弟子供货起始档 |
|---|---|---|---|---:|---|
| 开脉丹 | 0，青铜单炉 | 东荒 1 档 | 40 | 54 | 分宗 1 档 |
| 筑基丹 | 90，青铜单炉 | 东荒 3 档，灵岳、北原 4 档 | 120 | 210 | 分宗 3 档 |
| 拓基丹 | 50，青铜丹炉阵 | 灵岳、北原 4 档 | 180 | 165 | 总舵 1 档 |
| 凝金丹 | 175，回焰丹炉阵 | 灵岳、北原 7 档，东海、西漠 8 档 | 320 和筑基妖丹 1 枚 | 540 | 总舵 7 档 |
| 淬金丹 | 120，回焰丹炉阵 | 东海、西漠 8 档 | 420 | 198 | 总舵 4 档 |
| 凝婴丹 | 210，凝露丹炉阵 | 南疆、魔域 12 档 | 700 和金丹妖丹 1 枚 | 660 | 主宗 4 档 |
| 育婴丹 | 200，凝露丹炉阵 | 南疆、魔域 12 档 | 700 | 264 | 主宗 4 档 |
| 化神丹 | 220，凝露丹炉阵 | 中州 16 档 | 1,100 和元婴妖丹 1 枚 | 880 | 主宗 8 档 |
| 炼神丹 | 300，凝露丹炉阵 | 中州 16 档 | 1,100 | 495 | 主宗 8 档 |

准备天道筑基时，东荒 5 档可用 315 枚下品灵石购买中品筑基丹。若本期在州城买过下品筑基丹，就要等额度恢复。宗门琳琅阁按各宗独立结算，同一宗门同种丹药的不同品质共用额度。本宗弟子用贡献兑换，外宗访客需交情不低于 0，分宗、总舵和主宗的供货档位至少分别达到 3、6、9 档，并满足货品自身档位，以灵石付款。

---

## 五、自炼丹道线五项收紧

**涉及模块**：[alchemy/rules.json](../../src/main/resources/data/yuanxian/alchemy/rules.json)、[alchemy/array.json](../../src/main/resources/data/yuanxian/alchemy/array.json)、[AlchemyFurnaceBlockEntity.java](../../src/main/java/com/example/yuanxian/block/entity/AlchemyFurnaceBlockEntity.java)、[NingyuanFruitBlock.java](../../src/main/java/com/example/yuanxian/orchard/NingyuanFruitBlock.java)、[SpiritCropBlock.java](../../src/main/java/com/example/yuanxian/block/SpiritCropBlock.java)、[orchard/rules.json](../../src/main/resources/data/yuanxian/orchard/rules.json)、`tools/gen_alchemy_assets.py`

### 1. 丹炉档位与丹药境界硬绑定
为每条丹方声明最低炉体档位，并在普通青铜单炉与多方块丹炉阵开炉前由服务端强制校验：
- **普通青铜单炉**：仅可炼制 **炼气期** 丹药（一阶常用丹、六种炼气战备丹、开脉丹、下/中品筑基丹）。
- **青铜丹炉阵（7×7）**：解锁 **筑基期** 丹药（二阶常用丹、拓基丹、上品筑基丹、补基丹）。
- **回焰丹炉阵（11×11）**：解锁 **金丹期** 丹药（三阶常用丹、凝金丹、淬金丹）。
- **凝露丹炉阵**：解锁 **元婴与化神期** 丹药（凝婴丹、续婴丹、育婴丹、化神丹、炼神丹）。
- 同步拉长筑基及以上破境丹的单炉耗时至 **2～4 分钟**（2400～4800 ticks），使多方块丹炉阵在后台持续炼丹，玩家期间可出门探索或处理工坊。

### 2. 高阶破境丹方退出工作台合成
- 工作台仅保留**开脉丹、一阶回灵丹、养元丹和回春丹**的入门丹方配方。
- **筑基丹、拓基丹、补基丹、凝金丹、淬金丹、凝婴丹、续婴丹、育婴丹、化神丹、炼神丹**全部移除工作台合成配方，统一通过以下三个已有渠道获取：
  1. **炼丹研究手记复原**（开启课题后亲手炼出中品及以上丹药，从资质达标的未知丹方里复原一张）；
  2. **州城商行特供 / 宗门琳琅阁购买**（对应 `supply_unlocks.json` 中已配置的丹方条目）；
  3. **丹霞废墟与八州古迹宝箱掉落**。

### 3. 限制凝元果枝与灵植的原版骨粉催熟
- **凝元果枝**（`NingyuanFruitBlock`）：禁用原版骨粉催熟（`isValidBonemealTarget` 返回 `false`）。培元肥仍只决定本轮品级，果枝成熟完全走区块随机刻自然生长，在光照充足、区块持续随机刻且随机刻速度为默认值的条件下，从花芽到成熟平均约 29.6 分钟。树苗阶段保留原有低概率骨粉（`0.45 / 0.30 / 0.20`）。
- **灵植**（`SpiritCropBlock`）：
  - 六味基础药材每次使用骨粉有 `25%` 概率推进一阶；
  - 下界**赤炉藤**与末地**星露草**禁用原版骨粉，在对应异界灵土上自然生长。

### 4. 控制高境野生凝元树成熟果
- [orchard/rules.json](../../src/main/resources/data/yuanxian/orchard/rules.json) 按树境区分 `mature_fruit_chance`：
  - 一境野生树生成时每根果枝有 30% 概率挂熟果；
  - 二境、三境野生树不生成熟果。守兽存活时果枝停止生长，不能施肥、采收或补枝，打掉果枝也不会掉果实。击败守兽后原树恢复生长，也可取芽育苗或嫁接；和平难度可直接取芽解锁。

### 5. 补厚高阶破境丹辅材与成丹率曲线
- 拓基丹用一境下品果、寒翎和清心莲，凝金丹用二境上品果、赤炉藤和聚灵叶，淬金丹用二境下品果、赤炉藤和赤阳根。
- [品质计算](crafting-normal-quality.md)同时读取丹方难度、丹方修正与实际炉体加成。使用最低合格炉体、刚达到各方资质门槛且无天赋修正时，14 张破境及补益丹方的理论单颗成丹率约为 **63%～75%**。前两张筑基丹方的成品最高分别为下品、中品，升级炉体也不能突破该上限。

---

## 六、资质成长体系重构

**涉及模块**：[tools/aptitudes/content.json](../../tools/aptitudes/content.json)、[aptitudes/rules.json](../../src/main/resources/data/yuanxian/aptitudes/rules.json)、[AptitudeCultivation.java](../../src/main/java/com/example/yuanxian/aptitude/AptitudeCultivation.java)、[AptitudeRuntime.java](../../src/main/java/com/example/yuanxian/aptitude/AptitudeRuntime.java)、[loot.json](../../blueprints/wilderness/dungeons/loot.json)、[personal_treasure.json](../../src/main/resources/data/yuanxian/exploration/personal_treasure.json)、[supply_unlocks.json](../../src/main/resources/data/yuanxian/world_sim/supply_unlocks.json)

### 1. 同步取消三类资质道具的工作台合成
移除 `tools/gen_aptitude_resources.py` 导出的以下全部工作台配方：
- **资质通论（`aptitude_treatise`）** 1～4 阶（剑、枪、拳、炼丹、炼器、制符）；
- **资质灵果（`aptitude_fruit`）** 1～4 阶（金、木、水、火、土）；
- **研究手记（`research_notes`）** 1～4 阶（炼丹、炼器、制符）。

### 2. 接入五类世界产出渠道
按州域境界、宗门级别和商行档位严格划分 1～4 阶（对应上限 `100 / 200 / 300 / 400`）：

| 获取渠道 | 产出类别 | 阶数与投放位置 |
|---|---|---|
| **八州古迹与丹霞废墟**（[provincial-dungeons.md](provincial-dungeons.md)） | 技艺通论、研究手记、兵器通论、五行灵果 | 东荒 1 阶、灵岳/北原 2 阶、东海/西漠 3 阶、南疆/魔域/中州 4 阶。沉渊古陵丹室/校书堂/锻坊箱与青玉匣偏出技艺通论与研究手记；浮屠塔院与黑风大寨青玉匣/内库箱偏出兵器通论与五行灵果；丹霞废墟定点投放 1～2 阶炼丹通论与研究手记。 |
| **29 种野外行旅小结构**（[wilderness-landmarks.md](wilderness-landmarks.md)） | 零散通论、五行灵果 | 个人奖励箱小概率追加对应州境界的 1～2 阶资质通论或灵果。 |
| **首领与野外邪修 / 灵地伴生** | 兵器通论、职业手札、五行灵果 | 7 位地图邀战首领首胜与月度复战按流派产出对应兵器通论；野外邪修按自身职业与境界低概率掉落对应阶通论或研究手记；成熟凝元果收获与灵地炼化完成时小概率伴生对应系五行灵果。 |
| **三级宗门琳琅阁与晋升** | 通论、灵果、研究手记 | 分宗（2～4 档）换 1 阶、总舵（3～8 档）换 2～3 阶、主宗（5～12 档）换 3～4 阶（本宗用贡献、外宗用高档信誉和溢价灵石，7 日限购）；外门升内门、内门升长老与宗门大比发放流派匹配的资质通论。 |
| **州城特供、拍卖与特别订单** | 全类通论、灵果、研究手记 | 挂入各州地阶特供（东荒 3 档 1 阶、筑基州 7 档 2 阶、金丹州 11 档 3 阶、元婴/中州 15/19 档 4 阶，高价且 7 日限 1）；天衡殿拍卖厅定期上架 2～4 阶；交付特别丹药单、套装单或特别武器单时，整单达到中品及以上，有机会附赠对应技艺的通论或研究手记。 |

### 3. 收口 NPC 名师授业与优化实践领悟
- **NPC 名师授业**：成功受教后，换老师或换项目都要等 7 个修行日。选定资质每满 50 点，学费在 10 枚下品灵石的基础上增加 20 枚。要求与老师所在宗门的交情达到 10 或江湖声望达到 40，散修只看声望。
- **实践领悟**：保留基础公式，将单次完成炉次/锻打/制符的实践经验改为按**配方境界档次与实际成品品质**加权（炼制高阶与中/上/极品成品给更高经验），持续制作也能提高技艺资质。

---

## 七、雷劫校准、碎丹引劫与移除冲关键

**涉及模块**：[tools/tribulation/rules.json](../../tools/tribulation/rules.json)、[TribulationManager.java](../../src/main/java/com/example/yuanxian/cultivation/tribulation/TribulationManager.java)、[TribulationDamage.java](../../src/main/java/com/example/yuanxian/cultivation/tribulation/TribulationDamage.java)、[FoundationPillItem.java](../../src/main/java/com/example/yuanxian/item/FoundationPillItem.java)、[TribulationPillItem.java](../../src/main/java/com/example/yuanxian/item/TribulationPillItem.java)、[MeditationManager.java](../../src/main/java/com/example/yuanxian/cultivation/meditation/MeditationManager.java)、[NascentTrial.java](../../src/main/java/com/example/yuanxian/cultivation/nascent/NascentTrial.java)、[SpiritTrial.java](../../src/main/java/com/example/yuanxian/cultivation/tribulation/SpiritTrial.java)、`client/cultivation/ClientCultivationKeyMappings.java`、`client/hmenu/Breakthrough.java`

### 1. 雷劫伤害改为固定境界基准值
取消“按起劫时玩家最大生命 × 0.26”的缩放方式，改为在 `tools/tribulation/rules.json` 中为四档试炼分别声明**固定原始雷伤基准值**（仍完整经过一次肉身防御、原版护甲、附魔、护盾、战备丹与回血减免）：
- **天道筑基（6 道）**：单道原始伤害为 `24`，按捏碎的丹药品质修正。
- **金丹雷劫（下 6 / 中 9 / 上 12 道）**：按选定的金丹品级，单道原始伤害分别为 `34 / 44 / 55`，再按凝金丹品质修正。
- 改为固定基准后，淬体、防守心法与加血防具均直接提升渡劫容错，脱装压血不再降低雷伤。

### 2. 筑基丹一丹两用与四品差异化
- **普通长按右键（地道筑基）**：维持现有规则（下品 40% 地道下品、中品 75% 地道中品、上品与极品 92% 地道上品）。
- **露天平地潜行 + 长按右键约 1 秒（捏碎引动天道筑基雷劫）**：
  - 按下与完成蓄力时均由服务端先校验炼气九层修为/稳定度圆满、未在修炼或调息、处于露天平地等全部条件，全部满足才捏碎并消耗 1 颗筑基丹，不满足条件直接提示原因且不耗丹；碎丹开劫后取消准备、出界或渡劫失败均不退还已碎丹药。
  - **四品分工**（赋予极品筑基丹独立实战价值）：
    - **下品筑基丹**：灵气不足，不可捏碎引劫（提示需中品及以上筑基丹），用于地道筑基或交单；
    - **中品筑基丹**：可引天道雷劫，承受 **100%** 固定基准雷伤，失败扣 `10%` 稳定度；
    - **上品筑基丹**：丹气护体，天道雷劫原始伤害 **-10%**，失败扣 `8%` 稳定度；
    - **极品筑基丹**：丹韵护持，天道雷劫原始伤害 **-20%**，失败扣 `5%` 稳定度。
- **凝金丹与化神丹同步接入品质收益**：取消“优先消耗背包里品质最低的一颗”，优先扣主手中的对应丹药，否则按背包顺序取用一颗，中/上/极品在对应雷劫中提供原始雷伤减免（下品 `0%`、中品 `-5%`、上品 `-10%`、极品 `-15%`）。天道筑基和金丹保留非致命保护，化神仍可能死亡。

### 3. 彻底移除冲关键（`key.yuanxian.start_advancement`）
移除全局冲关键绑定与网络入口，原冲关键承担的各项功能按如下方式衔接：
- **炼气九层天道筑基**：仅由露天潜行长按右键捏碎中品以上筑基丹触发；H 面板突破页移除天道引劫启动按钮，改为简短文字指引。
- **死亡掉境复境**：补满当前阶段修为后，在打坐结算时自动完成复境（与炼气普通晋层一致），并在 H 面板「自身」页保留手动点击恢复按钮。
- **金丹雷劫 / 元婴结婴 / 化神试炼起始**：统一从 H 面板突破页发起。
- **元婴「自行碎丹」与化神「挡雷 / 散婴 / 合神」试炼中途动作**：按试炼 HUD 提示，空出双手后对空按一次使用键。

---

## 八、实现范围与检查入口

下表列出各模块的复查入口。完整生存流程的计时、不同装备的渡劫难度和实际按键手感仍待玩家验收。

| 批次 | 实施范围 | 同步文档与最小检查 |
|---|---|---|
| **第 1 批：修为曲线与破境丹商贸收口** | `realm/*.json`、`gathering/rules.json`、`CommerceRules.java`、`CommerceEngine.java`、`supply_unlocks.json`、`player_economy.json` | 对应 `yxLogicTest` / `yxRulesTest` / `yxTuningTest`（含反套利与限购断言）、`tools/cultivation_progression_contract.py` |
| **第 2 批：自炼丹道线五项收紧** | `alchemy/rules.json`、`alchemy/array.json`、`AlchemyFurnaceBlockEntity.java`、`tools/gen_alchemy_assets.py`、`NingyuanFruitBlock.java`、`SpiritCropBlock.java`、`orchard/rules.json` | 炼丹与果树生成器 `--check`、丹炉档位限制测试、骨粉禁用与成丹率测试、`yxRulesTest` |
| **第 3 批：资质成长体系重构** | `tools/aptitudes/content.json`、`tools/gen_aptitude_resources.py`、`aptitudes/rules.json`、`AptitudeCultivation.java`、`AptitudeRuntime.java`、`loot.json`、`personal_treasure.json`、`supply_unlocks.json`、宗门/首领/订单投放代码 | 资质资源与掉落表生成器 `--check`、授业冷却与实践加权单测、古迹/订单奖励投放测试、`validate_language_assets.py` |
| **第 4 批：雷劫校准、碎丹引劫、去冲关键与指南同步** | `tools/tribulation/rules.json`、`tools/gen_tribulation.py`、`TribulationManager.java`、`TribulationDamage.java`、`FoundationPillItem.java`、`TribulationPillItem.java`、`MeditationManager.java`、`NascentTrial.java`、`SpiritTrial.java`、H 面板与按键映射、[route.md](../../guidebook/getting_started/route.md)、[journey.txt](../../tools/drop_workbench/journey.txt) | `tools/gen_tribulation.py --check`、`test_tribulation`、`test_quest_journey`、碎丹校验与防误触测试、元婴/化神试炼交互回归、实机手感与平衡验收（交付前保持 `not_verified`） |
