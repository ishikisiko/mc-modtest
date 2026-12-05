# 丹炉阵的三个阶段

丹炉阵用于连续炼制。三档炉体共用炉心，各档按完整蓝图搭建。升级时可复用坐标与构件均符合目标蓝图的方块。

## 结构与炉方

| 炉体 | 承台 | 舱位 | 新增连续炉方 |
|---|---|---|---|
| 青铜丹炉阵 | 7×7 | 15 | 一级常用丹、筑基丹、补基丹及战备丹 |
| 回焰丹炉 | 11×11 | 31 | 二级常用丹、凝金丹 |
| 凝露丹炉 | 15×15 | 43 | 三级常用丹、凝婴丹、续婴丹、化神丹 |

搭建终端显示分层阵图与朝向。三档承台外沿分别有 15、31、43 个可换格，炉心所在格保留。将通用功能舱朝外装上后，在炉心左侧点图标进入对应舱室。现有固定构件的位置与炉体图仍由铸件源定义。供灵舱上、中、下品各有一格，丹炉从下品格补充现行燃料。

炉体方块由 `tools/alchemy_array/castings.py` 从三个铸件源生成运行时 `data/yuanxian/alchemy/array.json`。格式 3 分档定义坐标、朝向、舱位和炉方门槛。运行时采用最高的完整档位，并检查相邻完整炉体是否共用构件。操作与材料见[游戏内指南](../../guidebook/getting_started/alchemy_array.md)。

## 搭建终端

玩家手持终端对准控制器右键，可以选目标档位、检查背包与实际摆位并搭建，也可用在玄枢炼器鼎阵枢。终端沿用两种炉阵的判定和朝向，计划只计入现场缺少的构件。服务器在放置前核对调用者、区块、占位和成本，放置成功后从快捷栏和主背包扣料。被放置事件拒绝的一批会回退。

## 轮炼与分丹

启动者在有效近距菜单明确授权，并须学会参与轮炼的丹方、具备开炉资质。回焰及以上炉体的两组药槽可分别补料。炉前左侧药胆甲与进药口共用一组药槽，右侧药胆乙有独立药槽。乙设为零时，只连续炼甲；乙参与时依次炼完甲、乙设定的批数，轮到缺料的一组就暂停等待。炉心按完成批次推进顺序，整炉失败也计入一批。

每批沿用[共用随机品质规则](crafting-normal-quality.md)，以启动者资质与天赋修正冻结结果。控制器同时持有库存、轮次和活动批次。活动组的投入与共用灵石留在其槽位，结算时一次扣除并写入产物。结构缺件、区块卸载或成品槽满时暂停，修复后按原结果续炼。停止只阻止续批；拆炉心只掉落实存物品。

凝露阶段按四档品质配置各自的取丹口。启用分流后，总口处理仍指向总口的品级，左右分丹盘只处理各自指定品级。炉心四个成品槽供三个出口读取，形成降档时总口恢复提供全部成品。接口对象固定控制器身份和具体槽位，每次调用检查当前结构与归属；模拟操作不改变库存。进药口、灵石口和药胆从外侧插入，出丹口与分丹盘从其外侧或下方抽取。

## 炉体与验证

炉心按服务端同步的档次和舱位绘制完整炉体，客户端隐藏对应方块的散件外观。实体碰撞、交互和拆卸由实际方块决定。各档均有方形承台、嵌合舱位、背部汇流和炉腹火窗。工作时火窗显示火焰，回焰外加金龙，凝露外加上下分层、反向盘旋的金龙和淡紫龙。

散件、成型外形和运行时蓝图由 `tools/gen_alchemy_array_assets.py` 生成。动态龙网格来自 `tools/alchemy_array/flight.json`，轨迹参数由对应铸件源提供。离线检查可核对坐标、资源和面片，游戏中的渲染、手感和帧率需要实机观察。

## 外部实现研究

核对的是官方仓库 `1.21` 分支固定快照，均面向 Minecraft 1.21.1，
不是将新版接口直接套到本仓库 NeoForge 21.1.233。

- **GregTech Modern**：提交 `36a6b38c580e54445e055e3ca05eecf675f2cb96`。
  [结构切片及谓词](https://github.com/GregTechCEu/GregTech-Modern/blob/36a6b38c580e54445e055e3ca05eecf675f2cb96/src/main/java/com/gregtechceu/gtceu/api/multiblock/pattern/MultiblockPatternBuilder.java#L65-L94)
  与[蓝图展示](https://github.com/GregTechCEu/GregTech-Modern/blob/36a6b38c580e54445e055e3ca05eecf675f2cb96/src/main/java/com/gregtechceu/gtceu/api/mui/MultiblockSchemaInfo.java#L65-L114)
  说明结构定义可以同时服务检测和说明。部件有加入／移除生命周期，世界方块状态变更会使相关结构复查。
  本实现采用同源蓝图，但不引入其大型机器框架或默认可共享部件规则。
- **Oritech**：提交 `225b182d0f8d2f9eb56a61220569dc32c4461f8e`。
  [核心代理](https://github.com/Rearth/Oritech/blob/225b182d0f8d2f9eb56a61220569dc32c4461f8e/common/src/main/java/rearth/oritech/block/entity/MachineCoreEntity.java#L72-L169)
  展示部件转发控制器库存的方式；
  [动画状态](https://github.com/Rearth/Oritech/blob/225b182d0f8d2f9eb56a61220569dc32c4461f8e/common/src/main/java/rearth/oritech/block/base/entity/MachineBlockEntity.java#L305-L335)
  区分组装、待机和工作。首版借鉴分工，保持全部散件可见，不复制其模型、动画或 GeckoLib 依赖。
- **NeoForge**：[1.21.1 能力失效约束](https://docs.neoforged.net/docs/1.21.1/inventories/capabilities/#block-capability-invalidation)
  要求能力变化时主动通知缓存。原版漏斗通过 ItemHandler 能力访问新端口；
  `simulate` 必须无副作用，已发出的 handler 也必须复查当前结构，不能仅依赖缓存通知。

这些是设计依据，并不替代本项目对拆炉、卸载、缓存、重复模拟和结算守恒的实际检查。

固定源、失败与实际观察范围见[交付验证记录](../testing/2026-10-21-alchemy-array.md)。
