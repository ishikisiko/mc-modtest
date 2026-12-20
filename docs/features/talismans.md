# 符箓与朱纹制符案

本页是实现与真实输入验收入口。0.96.0 已完成固定源 Colab 编译、定向测试和真实键鼠检查，确切场景与未验证项见[交付记录](../testing/2026-10-27-cultivation-demos.md)。玩家外观判断、手感和真实电脑 FPS 仍待试玩。

## 生存入口

- 工作台合成朱纹制符案：上排红石／纸／红石，中排三铜锭，下排木板／空／木板。
- 一张原版纸 + 一颗下品灵石（公共标签）得到八张素符纸。
- 红石 + 墨囊 + 一颗下品灵石得到四份朱砂灵墨。
- 觉醒灵根后，右击制符案，放入素符纸和朱砂灵墨。在符册上方切换境界，再点对应的符样。达到对应境界可绘制和使用战斗符。「通用」可选镇步、回城和闪回符。
- 鼠标左键持续按住案上的符纸。松开、移出符纸、失焦、关闭菜单、离开、死亡或断线都会暂停。40 个服务器有效脉冲完成一张，默认每 5 tick 一个脉冲，每次支付 1 点灵力。心跳每 3 客户端 tick 发送，服务器租期仅 7 tick。客户端不提交时间、成本、品质或进度。
- 第一有效脉冲消耗一纸一墨并形成归属制符者的持久符稿。冻结资质、品质上限／品质、所需脉冲和单脉冲成本。关闭后留在案内，重登／重启／换菜单不重抽、不补离线进度。只有原制符者可以续画。
- 材料不足、灵力不足或输出不兼容／满堆叠时拒绝当前脉冲，不扣原料／灵力。活动符稿锁定两输入槽与符式；产物只生成一次，完成后必须松开重新按住才能另画一张。
- 生存拆案掉落**唯一封存制符案物品**，库存和已付符稿随 `BLOCK_ENTITY_DATA` 保存；不会同时散落库存。放回后继续。方块无漏斗／管道能力；创造模式删块沿用原版不掉落语义。

所有数字与效果来自 `tools/talisman/rules.json` 经专属生成器发布的 `data/yuanxian/talisman/rules.json`；上面只是当前默认值说明。

## 拓符阵

搭建和操作见[游戏内指南](../../guidebook/getting_started/talismans.md#搭建拓符阵)。拓符阵复用制符案的符式、品质和成品；启动工单时由服务器校验操作者的境界和制符资质。

| 阶段 | 外形尺寸（宽×深×高） | 外露可换基石 | 印头 |
|---|---:|---:|---|
| 初阶 | 15×11×7 | 22 | 3 个单张印头 |
| 并行 | 21×12×7 | 30 | 3 个单张印头，2 个批量印头 |
| 分流 | 25×17×7 | 38 | 5 个共用工单队列的印头，支持 4 个编号出料路 |

`tools/talisman/array_design.json` 记录三档结构和生产参数。`python3 tools/gen_talisman_assets.py` 发布阵图、像素贴图、实景模型和构件配方。成型检查、碰撞、物料口朝向和终端坐标均从阵图读取。三档分别有 22、30、38 个外露口，可换成朝外的通用功能舱。进料供纸墨与制备原料，出料可在分流档设置编号，供灵从下品格为拓印和制备补石。终端升级时返还落到阵内的旧舱及其库存。

拓符阵在首次接单时依实际产量收取符纸、灵墨和灵石折算的灵力。已经支付的批次保存在阵枢，包含符式、品质、数量、剩余刻数和出料路。区块卸载或阵体受损会暂停相应印头。成品槽满时，该印头等货取出再投产。拆除阵枢掉落库存以及在制品已用的纸墨，已耗灵力随阵枢消失。

通用出口和编号出料路只各自接收对应的成符。物流能力仅暴露在外侧；出料口也向外侧相邻的原版箱子、木桶、漏斗自动送货。补库存工单要求同一路只有一个出料口，且外侧紧邻箱子或木桶，按同一符式与品质扣除容器库存、在制品和已缓存成品。

## 战斗符

引雷、护身、飞刃、烈火、寒霜、震退、破盾、破甲、铁衣、固身、解缚、疗伤、疗愈共十三个符式。每个符式覆盖炼气、筑基、金丹、元婴、化神，成品各有四种品质。成品境界体现在物品 ID，炼气用基础 ID，高阶加境界后缀。具体数值由 `tools/talisman/rules.json` 提供，悬停显示成品效果。

制符案产出的符箓成功激活后共用 12 刻间隔并支付 2 点灵力。生存模式另消耗一张符。引雷需对准 16 格内可见地面，预警后结算一次范围伤害。护身符不同境界共用护盾来源，再贴时替换。指向型符使用服务器视线，范围效果按服务器的敌友、PvP 与遮挡判定。未单独制定瞄准距离的寒霜、破盾、破甲共用 16 格的指向距离。疗愈从施放后一秒起每秒治疗一次，使用同符刷新整段回复。

## 传送符

- [入矿符](starter-mine.md#东荒矿洞与入矿符)（`yuanxian:talisman_mine`）只随开局物资发放，不在制符案和拓符阵的符式里。服务器只加载装卸场落点和石碑所在区块，复核手中的符和实际落点后执行单程传送。成功时只扣一张符，不收灵力、不用共用冷却、不写闪回标记。
- 回城符和闪回符沿用制符案的一纸一墨与持续注灵流程，成品 ID 为 `yuanxian:talisman_home`、`yuanxian:talisman_recall`。
- 回城符需要可选 Waystones 模组。服务器读取该玩家的激活记录，不建立另一套解锁数据；分页列表每页六处，所有已激活的普通传送石碑均可翻页选择。未安装依赖时给出提示，其余符箓仍可使用。
- 回城列表仅发送当前页的名称、维度与坐标供展示；点击只提交按钮编号，服务器使用自己的 UUID 列表并重新检查激活状态、石碑是否存在、落点和手持符。菜单打开后切换手持物会失效。未激活、已拆除和不安全的目标不能传送。
- 回城符使用 Waystones 自定义传送上下文，正常发出原生传送事件；本路线支付一张符和激活灵力，不额外收取石碑之间传送的灵石费用。既有石碑收费配置保持原有用途。
- 闪回标记属于玩家，保存维度、精确坐标与朝向，只有一个。标记不消耗符或灵力，要求站在安全地面上；失败保留旧标记。换一张符、重登、服务器重启和死亡后仍可使用该标记，传送不会清除它。使用 attachment `copyOnDeath`，不额外手动复制死亡数据。
- 两种符支持已存在且可进入的跨维度目标。传送前检查世界边界、站立空间、液体、危险方块与脚下支撑；不修改落点地形，也不把受阻标记自动改到别处。乘坐载具、载人、睡眠、死亡和旁观状态不能使用。
- Waystones 的双格石碑可能以上半块记录位置，原生到达点因此悬在地面上方。回城符会在 `home.landing_probe_blocks` 的范围内检查连续下落空间并确认支撑；途中遇到障碍、液体或危险方块就拒绝，无支撑也拒绝。闪回仍检查原标记位置。
- 回城符和闪回符在同一服务器调用内预留符与灵力；传送失败或事件取消退回本次费用，成功才应用冷却。闪回重置垂直速度与跌落距离，避免把出发前的坠落伤害带到目的地。
- 图案已由用户在本轮预览中确认：回城符为城门图案，闪回符为定位与返回图案，均沿用完整黄纸轮廓。游戏内外观、手感和真实电脑 FPS 不由离线草案代替。

引雷仅粒子／雷声表现，**不创建原版 LightningBolt**（原版 visualOnly 仍会驱动避雷针和铜块除锈）。真实伤害通过 `CombatDamageService.hurtDerived` 与 `StatsRuntime` 处理一次减伤，不触发递归进攻天命；范围内再次检查友军、同宗、PvP、创造玩家和从落点到目标的遮挡。

镇步复用 `ControlService.root`，强敌缩短、霸体／免控拒绝，重复根缠递减；自己、友军／同宗、禁 PvP 玩家不会触发。每张符至多控制一个合法目标。潜行空主手右击未触发地符附近可收回，背包满时不移除。每玩家同时最多 3 张地符（引雷与镇步共用），服务器总量有界；离线、死亡、跨维度、区块卸载或到期消散，不作为持久生产器。展示使用不可拾取的 ItemDisplay 视觉副本；重启遗留展示在加载时删除。

护身符唯一稳定来源为 **`yuanxian:talisman_ward`**，复用 `ShieldRuntime`。新增通用 `grantPaid` 在独立账簿副本上检查容量，成功付款后才安装护盾；失败付款保留所有旧盾余额和期限。雷劫可通过同一共享护盾管线吸收，符系统不导入雷劫管理器。

## 独立制符资质

`CraftingAptitudes` 保留 version 1 与旧四参数构造，新增可选 `talisman`。缺失／-1 表示仅该职业未初始化，不代表合法零资质；旧炼丹、炼器分数原样保留。新固定 seed domain 独立生成，`CultivationService` 唯一安装，既有 `copyOnDeath` 继续拥有死亡复制；无玩家刷经验系统。

H → 技艺页显示炼丹／炼器／制符三项资质与服务器计算品质上限；宽屏并列，窄屏可滚动。品质沿用 crafting 统一上限规则；本 demo 每批确定地产出其冻结上限品质，不按重开或每笔重新随机。

管理员 fixture：`/yuanxian cultivation crafting set <player> talisman 90`；读回 `/yuanxian cultivation crafting <player>`。既有 `xiulian jiyi`、`shezhi`、`zhifu` 等别名同一服务器处理器。真实路径以 `CultivationCommands` 现有根命令为准；这些指令不完成任何玩家绘制。

`CultivationSnapshotPayload` 增加制符资质与上限。0.96.0 的统一网络 protocol 已从 47 提升至 **48**，客户端与服务器须使用同一版本。

## 旧版五符键鼠验收记录

下表保留五符版本当时的键鼠记录。现行界面的输入坐标由 `tools/cultivation_demo_evidence.py` 维护。旧版屏幕逻辑尺寸为 **300 × 238**；原点 `leftPos=(GUI宽度-300)/2`、`topPos=(GUI高度-238)/2`。以下为相对左上角 GUI 坐标；实际像素需乘真实 GUI scale。

| 控件 | 范围 x,y,w,h | 中心 | 菜单按钮 ID |
|---|---|---|---|
| 引雷符 | 8,30,88,20 | 52,40 | 0 |
| 镇步符 | 8,54,88,20 | 52,64 | 1 |
| 护身符 | 8,78,88,20 | 52,88 | 2 |
| 回城符 | 8,102,88,20 | 52,112 | 3 |
| 闪回符 | 8,126,88,20 | 52,136 | 4 |
| 持续注灵 | 110,111,178,22 | 199,122 | 10 心跳；11 释放 |

| 菜单槽索引 | 用途 | 槽左上角 | 中心 |
|---|---|---|---|
| 0 | 素符纸输入 | 116,34 | 124,42 |
| 1 | 朱砂灵墨输入 | 152,34 | 160,42 |
| 2 | 成符输出（只取） | 262,34 | 270,42 |
| 3..29 | 玩家主背包 3 行，每行 9 槽 | 70+列×18,156+行×18 | 左上角+8 |
| 30..38 | 玩家快捷栏，列 0..8 | 70+列×18,214 | 左上角+8 |

菜单／物品／资源 ID：`yuanxian:talisman_desk`，`yuanxian:talisman_paper`，`yuanxian:spiritual_ink`，`yuanxian:talisman_lightning`，`yuanxian:talisman_snare`，`yuanxian:talisman_ward`，`yuanxian:talisman_home`，`yuanxian:talisman_recall`。创造栏同样可取。回城列表使用 `yuanxian:talisman_travel` 菜单。

## 只读诊断 schema 1

权限 2：

```text
/yuanxian talisman status
/yuanxian talisman status <x> <y> <z>
/yuanxian talisman status <player>
/yuanxian talisman status <player> <x> <y> <z>
```

RCON 请用显式玩家和坐标。省略坐标优先当前打开的真实制符案，其次当前视线内方块。命令不加载未知区块，不初始化资质，不推进脉冲，也不扣费。

输出严格为 **`TALISMAN_STATUS ` + 单行 JSON**，不会把展示文本当 JSON。字段：

- `schema:1`、`player` UUID、`playerName`、`dimension`、`pos:[x,y,z]`、`loaded`。
- `talismanAptitude`（未生成 -1）、`qualityCap`（未生成 0）、`currentPower`、`useCooldown`、`shieldTotal`、`shieldSource`、`activeSeals`（整数，当前玩家活动地符总量）。
- `waystonesAvailable` 表示可选石碑接口是否已接入；`recallMark` 为唯一标记的维度、坐标与朝向，无标记时为 null。
- 找到案时 `desk:true`、`recipe`（符式索引）、`recipeId`（含境界后缀的符式 ID）、`stage:idle|drawing|corrupt`、`progress`、`required`、`batch` 布尔、`frozenQuality`、`frozenAptitude`、`holding` 布尔、`owner` UUID 或 null、`viewer` UUID 或 null、`status` 整数。
- `inventory` 长度 3，每项 `slot`、`item`、`count`；非空成符另含 `quality`。无案时 `desk:false`、`stage:missing`，不输出案内字段。
- `status`：0 暂停，1 绘制，2 缺材料，3 堵输出，4 缺灵力，5 未觉醒，6 非符稿主人，7 数据异常保留，8 已完成待松开。以进度／库存判实际事务，不能仅凭状态码推断完成。

推荐验收链：真实鼠标插料 → 按住到部分进度 → 松开观察不推进 → 关界面等待再开续制 → 完成仅一张 → 保持按住不得自动第二批 → 取出右键施符；分别测试低／高资质同符式强度、缺灵力／满输出、共用施放间隔、收回地符、重启／拆放保留，以及渡劫护身符共享来源。

## 资源与检查

`tools/gen_talisman_assets.py` 拥有所有新模型、纹理、生存配方、台子空 loot 声明、规则发布及新增中文语言键（默认语言同样使用中文，保留原有英文键）。输入在 `tools/talisman/`。不手改输出。

```bash
# 已运行的轻量资源检查；当前使用仓库已有预览环境
/home/ubuntu/code/mc/mc-modtest/.venv-preview/bin/python tools/gen_talisman_assets.py --check
/home/ubuntu/code/mc/mc-modtest/.venv-preview/bin/python -m unittest tools.tests.test_talisman_assets
python3 -m unittest tools.tests.test_validate_crafting_aptitudes
python3 tools/validate_crafting_aptitudes.py
```

上述轻量检查在集成 protocol 48 后通过，纳入本次 47 项 Python 检查。`reports/talisman-preview/` 保存制符案模型和符箓物品的离线预览。工位布局可在游戏内打开制符案查看。

父代理统一固定源 Colab 执行建议：

```bash
./gradlew test --tests '*cultivation.crafting.*' --tests '*CultivationSnapshotPayloadTest' \
  --tests '*CraftingReadoutsTest' --tests '*ClientCraftingStateTest' \
  --tests '*talisman.*' --tests '*ShieldLedgerTest' --tests '*ShieldRuntimeTest' build
```

新增／扩展测试覆盖旧资质仅补新增职业、稳定独立 domain、snapshot roundtrip、客户端同一快照、hold 到期、满输出／缺料／缺灵不提交、暂停续制不补算、同 tick 仅一次支付、冻结品质上限／持久化、共用激活前置、友军／PvP、付费护盾准备失败／付款失败、资源注册闭环，已纳入 Colab 定向 JUnit。本轮实机覆盖鼠标插料、按住/松手、关闭暂停、冻结品质、完成一次、三种符使用、服务器重启续制及双人菜单排他；拆案再放、更多 PvP/队伍组合与长期平衡仍为 `not_verified`。
